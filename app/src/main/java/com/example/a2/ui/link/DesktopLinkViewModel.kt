package com.example.a2.ui.link

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.a2.data.DesktopLinkSettingsRepository
import com.example.a2.link.DesktopLinkHost
import com.example.a2.link.DesktopLinkService
import com.example.a2.link.DesktopLinkUiState
import com.example.a2.link.LinkCheckIn
import com.example.a2.link.QrPairing
import kotlinx.coroutines.flow.StateFlow

/**
 * The Desktop link page's window onto [DesktopLinkHost]. The server itself no longer belongs to this
 * page: it runs in the background through [DesktopLinkService] whenever the always-on switch is on.
 * Opening the page also asks for it (so the page works with the switch off), and leaving the page
 * lets go of it again.
 */
class DesktopLinkViewModel(application: Application) : AndroidViewModel(application) {
    private val settings = DesktopLinkSettingsRepository.getInstance(application)

    val pairingKey: StateFlow<String> = settings.pairingKey
    val alwaysOn: StateFlow<Boolean> = settings.alwaysOn
    val state: StateFlow<DesktopLinkUiState> = DesktopLinkHost.state

    fun startServer() = DesktopLinkHost.acquire(getApplication(), DesktopLinkHost.SCREEN_OWNER)

    fun stopServer() = DesktopLinkHost.release(DesktopLinkHost.SCREEN_OWNER)

    /** Re-reads the Wi-Fi address (it can change while the page is open). */
    fun refreshAddresses() = DesktopLinkHost.refreshAddresses()

    fun createNewKey() = settings.regenerate()

    val pairedPcName: StateFlow<String?> = settings.pairedPcName

    /** The PC's pairing code was scanned: its key becomes this phone's key. False if the code held no usable key. */
    fun adoptKey(pairing: QrPairing.Pairing): Boolean = settings.adoptKey(pairing.key, pairing.pcName)

    /** The "Keep Desktop link on in the background" switch. */
    fun setAlwaysOn(on: Boolean) {
        settings.setAlwaysOn(on)
        if (on) DesktopLinkService.start(getApplication()) else DesktopLinkService.stop(getApplication())
    }

    /** The "Check in by itself" switch: the phone tells the PC it is here every ~15 minutes while on Wi-Fi, and when it joins one (see LinkCheckIn). */
    val checkIn: StateFlow<Boolean> = settings.checkIn

    fun setCheckIn(on: Boolean) {
        settings.setCheckIn(on)
        if (on) LinkCheckIn.schedule(getApplication()) else LinkCheckIn.cancel(getApplication())
    }

    override fun onCleared() {
        stopServer()
    }
}
