package com.example.a2.link

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.example.a2.MainActivity
import com.example.a2.R
import com.example.a2.data.DesktopLinkSettingsRepository

/**
 * Keeps Desktop link available in the background, so the desktop app can sync — and save dreams —
 * any time the phone is on the home Wi-Fi, without anyone opening the Desktop link page first.
 *
 * It is an ordinary foreground service, which is how Android lets an app keep listening. Android
 * requires such a service to post a notification, so it posts one on a channel that is created
 * switched OFF — nothing appears in the shade, the status bar or on the lock screen (see CHANNEL_ID).
 * It is switched on by default, can be turned off from the Desktop link page, and comes back after
 * the phone restarts or the app is updated only while that switch is on. The pairing key still
 * protects everything exactly as before; this only changes WHEN the phone is listening. While it
 * runs it also holds a Wi-Fi lock, so the phone's Wi-Fi doesn't drop into power-saving sleep and
 * stop answering when the screen is off.
 */
class DesktopLinkService : Service() {
    private var wifiLock: WifiManager.WifiLock? = null
    private var watchers: LinkWatchers? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            DesktopLinkSettingsRepository.getInstance(this).setAlwaysOn(false)
            stopSelf()
            return START_NOT_STICKY
        }
        // Whatever it takes to be a foreground service has to happen at once after being started.
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        holdWifiLock()
        DesktopLinkHost.acquire(this, DesktopLinkHost.SERVICE_OWNER)
        // Tell the PC "I'm here" whenever the Wi-Fi changes, the screen comes on, or the PC has gone quiet (see LinkWatchers).
        if (watchers == null) watchers = LinkWatchers(this).also { it.start() }
        DesktopLinkHost.announce(this, force = true)
        return START_STICKY // if Android ever kills it, it is started again
    }

    override fun onDestroy() {
        watchers?.stop()
        watchers = null
        DesktopLinkHost.release(DesktopLinkHost.SERVICE_OWNER)
        runCatching { wifiLock?.takeIf { it.isHeld }?.release() }
        wifiLock = null
        super.onDestroy()
    }

    @Suppress("DEPRECATION") // WIFI_MODE_FULL_HIGH_PERF still does the job on every version this app supports
    private fun holdWifiLock() {
        if (wifiLock?.isHeld == true) return
        runCatching {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wifiLock = wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "a2:desktop-link").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    // The notification Android requires of a foreground service. Its channel is switched off (see CHANNEL_ID), so nothing shows.
    private fun buildNotification(): Notification {
        createChannel(this)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Mimi")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            // Never on the lock screen. (Android won't let a running service's notification be any lower
            // than "low" or hide its status-bar icon — only the user can hide it, in Android's settings.)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .build()
    }

    companion object {
        // A channel that is created switched OFF (importance NONE), so Android shows nothing for the service in the notification
        // shade, the status bar or the lock screen. The service itself keeps running; Android only lists it under "Active apps".
        // (The earlier visible channels are removed below.)
        private const val CHANNEL_ID = "desktop_link_hidden"
        private const val NOTIFICATION_ID = 4721
        private const val ACTION_STOP = "com.example.a2.link.STOP_DESKTOP_LINK"

        private fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Desktop link (hidden)", NotificationManager.IMPORTANCE_NONE).apply {
                    description = "Keeps the link to the Mimi desktop app available. Nothing is shown."
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
            )
            manager.deleteNotificationChannel("desktop_link") // the earlier channel that showed "Desktop link is on"
            manager.deleteNotificationChannel("desktop_link_quiet") // an earlier build's channel that never did anything
        }

        /** Opens Android's own settings for the Desktop link notification, where it can be hidden
         * completely. (The link keeps working with it hidden; Android still lists the running service
         * in its "active apps".) */
        fun openSystemNotificationSettings(context: Context) {
            createChannel(context)
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }

        /** Starts the service if the user hasn't turned it off. Never throws: if Android refuses to
         * start it from here (a background start), the link simply isn't on until the app is opened. */
        fun startIfEnabled(context: Context) {
            if (DesktopLinkSettingsRepository.getInstance(context).alwaysOn.value) start(context)
        }

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context.applicationContext, DesktopLinkService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.applicationContext.startForegroundService(intent)
                else context.applicationContext.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching { context.applicationContext.stopService(Intent(context.applicationContext, DesktopLinkService::class.java)) }
        }
    }
}
