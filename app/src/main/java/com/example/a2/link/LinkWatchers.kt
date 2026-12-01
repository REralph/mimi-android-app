package com.example.a2.link

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.core.content.ContextCompat
import java.net.Inet4Address
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * What the always-on service keeps an eye on, so the PC hears "I'm here" (see [LinkAnnouncer]) at the moments it matters (2026-11-27):
 *  - the phone gets an address on a Wi-Fi network (it just came home, or the router gave it a new address),
 *  - the screen turns on or the phone is unlocked (somebody is about to use it, and the PC's copy should be fresh), and
 *  - now and then — every few minutes, a little differently each time — if the PC has not been seen for a while although the link is up (a "random
 *    connectivity check": one tiny message, and nothing at all while the PC keeps syncing by itself).
 * Everything is let go again in [stop]. Nothing here ever throws: a phone that refuses a watch simply has fewer of them.
 */
internal class LinkWatchers(private val context: Context) {
    private var scope: CoroutineScope? = null
    private var network: ConnectivityManager.NetworkCallback? = null
    private var screen: BroadcastReceiver? = null

    @Synchronized
    fun start() {
        if (scope != null) return
        val watching = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = watching

        runCatching {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                    if (linkProperties.linkAddresses.any { it.address is Inet4Address }) {
                        DesktopLinkHost.refreshAddresses()
                        DesktopLinkHost.announce(context)
                    }
                }
            }
            manager.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), callback)
            network = callback
        }

        runCatching {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    DesktopLinkHost.announce(context)
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            screen = receiver
        }

        watching.launch {
            while (isActive) {
                delay(LinkWatchersRules.heartbeatDelayMillis(Random.nextDouble()))
                if (LinkWatchersRules.isQuiet(DesktopLinkHost.state.value.lastSync?.atMillis, System.currentTimeMillis())) DesktopLinkHost.announce(context)
            }
        }
    }

    @Synchronized
    fun stop() {
        scope?.cancel()
        scope = null
        network?.let { callback -> runCatching { context.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(callback) } }
        network = null
        screen?.let { receiver -> runCatching { context.unregisterReceiver(receiver) } }
        screen = null
    }
}

/** The two rules behind [LinkWatchers]' regular look at whether the PC has gone quiet (plain numbers, so they are unit-tested). */
object LinkWatchersRules {
    /** The PC counts as quiet once it has not asked for the data for this long (it normally asks every 15 seconds). */
    const val QUIET_MILLIS = 150_000L

    /** The pause before the next look at whether the PC has gone quiet: 3 to 5 minutes, spread by [random] (0..1) so it never falls into step with anything. */
    fun heartbeatDelayMillis(random: Double): Long = (3 * 60_000L + (random.coerceIn(0.0, 1.0) * 2 * 60_000L)).toLong()

    /** True if the PC has never synced, or last did more than [QUIET_MILLIS] before [nowMillis]. */
    fun isQuiet(lastSyncMillis: Long?, nowMillis: Long): Boolean = lastSyncMillis == null || nowMillis - lastSyncMillis > QUIET_MILLIS
}
