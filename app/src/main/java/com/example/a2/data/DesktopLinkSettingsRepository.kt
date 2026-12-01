package com.example.a2.data

import android.content.Context
import com.example.a2.link.KnownPcs
import com.example.a2.link.LinkCrypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val PREFS_NAME = "desktop_link"
private const val KEY_PAIRING_KEY = "pairing_key"
private const val KEY_ALWAYS_ON = "always_on"
private const val KEY_PC_NAME = "paired_pc_name"
private const val KEY_KNOWN_PCS = "known_pcs"
private const val KEY_CHECK_IN = "check_in_on"
private const val KEY_LAST_CHECK_IN = "last_check_in_millis"

/** Holds the Desktop link pairing key (see LinkCrypto): generated on first use, kept until the user
 * taps "Create new key". The prefs file is excluded from Android backups (backup_rules.xml and
 * data_extraction_rules.xml) so the key never leaves the phone that created it. */
class DesktopLinkSettingsRepository private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _pairingKey = MutableStateFlow(
        prefs.getString(KEY_PAIRING_KEY, null)?.takeIf { LinkCrypto.normalizePairingKey(it) != null } ?: createAndStoreKey(),
    )

    /** "ABCD-EFGH-JKLM-NPQR-STUV". */
    val pairingKey: StateFlow<String> = _pairingKey

    private val _alwaysOn = MutableStateFlow(prefs.getBoolean(KEY_ALWAYS_ON, true))

    /** Whether Desktop link stays available in the background (see DesktopLinkService), not only
     * while its page is open. On unless the user turns it off. */
    val alwaysOn: StateFlow<Boolean> = _alwaysOn

    fun setAlwaysOn(on: Boolean) {
        prefs.edit().putBoolean(KEY_ALWAYS_ON, on).apply()
        _alwaysOn.value = on
    }

    private val _checkIn = MutableStateFlow(prefs.getBoolean(KEY_CHECK_IN, true))

    /**
     * Whether the phone checks in with the PC by itself while on Wi-Fi (see LinkCheckIn): every ~15 minutes, and when it joins the Wi-Fi, it tells the
     * PC it is here and stays reachable for a few seconds. Needs no notification. On unless the user turns it off.
     */
    val checkIn: StateFlow<Boolean> = _checkIn

    fun setCheckIn(on: Boolean) {
        prefs.edit().putBoolean(KEY_CHECK_IN, on).apply()
        _checkIn.value = on
    }

    /** When the phone last checked in on its own (0 = never), so a burst of Wi-Fi changes doesn't turn into a burst of check-ins. */
    var lastCheckInMillis: Long
        get() = prefs.getLong(KEY_LAST_CHECK_IN, 0L)
        set(value) { prefs.edit().putLong(KEY_LAST_CHECK_IN, value).apply() }

    /** The PCs that have asked this phone for its data — who it tells when it is here (see LinkAnnouncer). Forgotten when the key changes. */
    val knownPcs = KnownPcs(
        read = { prefs.getString(KEY_KNOWN_PCS, null) },
        write = { value -> prefs.edit().apply { if (value == null) remove(KEY_KNOWN_PCS) else putString(KEY_KNOWN_PCS, value) }.apply() },
    )

    /** Invalidates every desktop that was paired with the old key. */
    fun regenerate() {
        _pairingKey.value = createAndStoreKey()
        setPairedPcName(null)
        knownPcs.clear()
    }

    private val _pairedPcName = MutableStateFlow(prefs.getString(KEY_PC_NAME, null))

    /** The name of the PC whose code was scanned, or null when the key was made here (or not scanned yet). */
    val pairedPcName: StateFlow<String?> = _pairedPcName

    private fun setPairedPcName(name: String?) {
        prefs.edit().apply { if (name == null) remove(KEY_PC_NAME) else putString(KEY_PC_NAME, name) }.apply()
        _pairedPcName.value = name
    }

    /**
     * Takes the key a PC showed as a QR code as this phone's pairing key (the PC made it; scanning it is how the phone learns it).
     * Returns false, changing nothing, if [key] isn't a well-formed key.
     */
    fun adoptKey(key: String, pcName: String?): Boolean {
        val normalized = LinkCrypto.normalizePairingKey(key) ?: return false
        val formatted = LinkCrypto.formatPairingKey(normalized)
        prefs.edit().putString(KEY_PAIRING_KEY, formatted).apply()
        _pairingKey.value = formatted
        setPairedPcName(pcName?.trim()?.takeIf { it.isNotEmpty() }?.take(60))
        knownPcs.clear()
        return true
    }

    private fun createAndStoreKey(): String =
        LinkCrypto.generatePairingKey().also { prefs.edit().putString(KEY_PAIRING_KEY, it).apply() }

    companion object {
        @Volatile
        private var instance: DesktopLinkSettingsRepository? = null

        fun getInstance(context: Context): DesktopLinkSettingsRepository =
            instance ?: synchronized(this) {
                instance ?: DesktopLinkSettingsRepository(context.applicationContext).also { instance = it }
            }
    }
}
