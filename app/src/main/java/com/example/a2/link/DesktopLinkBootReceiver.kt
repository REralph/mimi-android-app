package com.example.a2.link

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Brings Desktop link back after the phone restarts or the app is updated — only if the user hasn't
 * turned the always-on switch off — and puts the Wi-Fi check-in (see [LinkCheckIn]) back, which Android forgets across a restart. */
class DesktopLinkBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                DesktopLinkService.startIfEnabled(context)
                LinkCheckIn.schedule(context)
            }
        }
    }
}
