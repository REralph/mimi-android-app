package com.example.a2.link

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.PowerManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.a2.data.DesktopLinkSettingsRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

// The phone checks in with the PC by itself (2026-11-27: "once the phone is connected to the Wi-Fi it keeps checking … every 30 minutes or every hour automatically"). It needs no notification and no
// always-on service: Android's own job scheduler wakes the app every ~15 minutes while it is on Wi-Fi (the shortest it allows), and again as soon as the phone joins a Wi-Fi network. Each check-in
//   1. brings the link server up for a few seconds,
//   2. tells the PC "I'm here" (LinkHello) — the PC then asks for the data at once, however long it has been asleep or off — and
//   3. keeps the CPU awake just long enough for that sync to happen (a phone with its screen off would otherwise go back to sleep before the PC's first knock), then lets go.
// If the PC is off, nothing answers and the check-in is over in a few seconds, so it costs next to no battery.

object LinkCheckIn {
    private const val PERIODIC_NAME = "desktop_link_check_in"
    private const val NOW_NAME = "desktop_link_check_in_now"

    /** How often the regular check-in runs (WorkManager's shortest allowed period). */
    const val EVERY_MINUTES = 15L

    /** How long the link stays up waiting for the PC to answer a hello, when it does not. */
    const val WAIT_MILLIS = 15_000L

    /** After the PC has synced, the link stays up this much longer so its changes (the ones it kept while the phone was away — there were 26 waiting at one point) can come across too. */
    const val AFTER_SYNC_MILLIS = 10_000L

    /** Check-ins that start from a Wi-Fi change come no closer than this (Wi-Fi signal changes arrive in bursts while walking about the house). */
    const val MIN_GAP_MILLIS = 5 * 60_000L

    /**
     * Whether a check-in is due: the user hasn't switched them off, and — for one started by a Wi-Fi change ([byWifiChange]) — the last one is at least
     * [MIN_GAP_MILLIS] ago. The regular check-in is spaced by the job scheduler already, so it always runs.
     */
    fun isDue(switchedOn: Boolean, byWifiChange: Boolean, lastMillis: Long, nowMillis: Long): Boolean =
        switchedOn && (!byWifiChange || nowMillis - lastMillis !in 0 until MIN_GAP_MILLIS)

    /** Sets the regular check-in going (or leaves it going — it keeps one copy), and listens for the phone joining a Wi-Fi network. Safe to call as often as you like. */
    fun schedule(context: Context) {
        val settings = DesktopLinkSettingsRepository.getInstance(context)
        if (!settings.checkIn.value) {
            cancel(context)
            return
        }
        runCatching {
            val request = PeriodicWorkRequestBuilder<LinkCheckInWorker>(EVERY_MINUTES, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
        LinkWifiTrigger.register(context)
    }

    fun cancel(context: Context) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_NAME) }
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(NOW_NAME) }
        LinkWifiTrigger.unregister(context)
    }

    /** Asks for a check-in as soon as Android allows (the phone just joined a Wi-Fi network). Several asks while one is waiting or running are one. */
    fun requestNow(context: Context) {
        if (!DesktopLinkSettingsRepository.getInstance(context).checkIn.value) return
        runCatching {
            val request = OneTimeWorkRequestBuilder<LinkCheckInWorker>().setInputData(androidx.work.workDataOf(LinkCheckInWorker.BY_WIFI to true)).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }

    /**
     * One check-in: the link comes up, the PC is told, and the phone stays reachable until the PC has synced (or [WAIT_MILLIS] have passed). Returns true
     * if the PC synced. Does nothing — and costs nothing — unless the phone is on a home network with a PC it knows.
     */
    suspend fun run(context: Context): Boolean {
        if (phoneSubnets().isEmpty()) return false // not on a home network (mobile data, no Wi-Fi): nothing to do
        val settings = DesktopLinkSettingsRepository.getInstance(context)
        if (settings.knownPcs.addresses().isEmpty()) return false // never talked to a PC: nobody to tell
        settings.lastCheckInMillis = System.currentTimeMillis()

        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val lock = runCatching { power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "a2:link-check-in")?.apply { acquire(WAIT_MILLIS + AFTER_SYNC_MILLIS + 5_000) } }.getOrNull()
        DesktopLinkHost.acquire(context, DesktopLinkHost.CHECK_IN_OWNER)
        try {
            if (!DesktopLinkHost.isRunning()) return false // no free port: nothing could be answered
            val before = DesktopLinkHost.state.value.lastSync?.atMillis
            DesktopLinkHost.announce(context, force = true)
            // The PC may not have been listening for the first one (it was starting up): once more, a few seconds on.
            val synced = withTimeoutOrNull(WAIT_MILLIS) {
                delay(3_000)
                if (DesktopLinkHost.state.value.lastSync?.atMillis == before) DesktopLinkHost.announce(context, force = true)
                DesktopLinkHost.state.first { it.lastSync?.atMillis != before }
                true
            } ?: false
            if (synced) delay(AFTER_SYNC_MILLIS)
            return synced
        } finally {
            DesktopLinkHost.release(DesktopLinkHost.CHECK_IN_OWNER)
            runCatching { lock?.takeIf { it.isHeld }?.release() }
        }
    }
}

/** The regular check-in (and the one a new Wi-Fi network asks for): see [LinkCheckIn.run]. */
class LinkCheckInWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = DesktopLinkSettingsRepository.getInstance(applicationContext)
        val byWifi = inputData.getBoolean(BY_WIFI, false)
        if (LinkCheckIn.isDue(settings.checkIn.value, byWifi, settings.lastCheckInMillis, System.currentTimeMillis())) {
            try {
                LinkCheckIn.run(applicationContext)
            } catch (e: CancellationException) {
                throw e // Android asked this check-in to stop: let it
            } catch (_: Exception) {
                // a check-in that goes wrong is skipped; the next one is in 15 minutes
            }
        }
        // Android forgets the Wi-Fi listener when the phone restarts, so every REGULAR check-in puts it back. (Not the one a Wi-Fi change asked for: registering fires
        // the listener once for the network already there, which would ask for another check-in, which would register again…)
        if (!byWifi) LinkWifiTrigger.register(applicationContext)
        return Result.success()
    }

    companion object {
        const val BY_WIFI = "by_wifi"
    }
}

/**
 * Wakes the app when the phone joins (or changes) a Wi-Fi network, even if the app is not running — Android keeps the request and delivers it to
 * [LinkWifiReceiver]. [register] is safe to repeat and never throws (a phone that refuses simply has the regular check-in only).
 */
object LinkWifiTrigger {
    private const val REQUEST_CODE = 4723
    private const val ACTION = "com.example.a2.link.WIFI_CHANGED"

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, LinkWifiReceiver::class.java).setAction(ACTION)
        // Android fills in the network's details when it fires this, so the intent has to be one it may change (and is explicit: only this app's receiver).
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags)
    }

    fun register(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
            val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            manager.registerNetworkCallback(request, pendingIntent(context.applicationContext))
        }
    }

    fun unregister(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
            manager.unregisterNetworkCallback(pendingIntent(context.applicationContext))
        }
    }
}

class LinkWifiReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Only ask: the work itself (and the rule about not checking in again too soon) is in the worker.
        LinkCheckIn.requestNow(context)
    }
}
