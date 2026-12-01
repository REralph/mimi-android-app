package com.example.a2

import com.example.a2.link.CHANGED_ON_PHONE_LATER
import com.example.a2.link.LinkChangeLog
import com.example.a2.link.LinkChangeStorage
import com.example.a2.link.LinkCrypto
import com.example.a2.link.QrPairing
import com.example.a2.link.phoneChangedLater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The PC's pairing code, and the memories that let the phone and the desktop agree after the desktop was out of reach. */
class PairingAndChangesTest {
    // ---- the pairing code ----

    private val key = LinkCrypto.normalizePairingKey(LinkCrypto.generatePairingKey())!!

    @Test fun aCodeCarriesTheKeyAndThePcName() {
        val parsed = QrPairing.parse(QrPairing.encode(key, "DESKTOP-K7EQIDF"))!!
        assertEquals(key, parsed.key)
        assertEquals("DESKTOP-K7EQIDF", parsed.pcName)
    }

    @Test fun aNameWithSpacesAndSymbolsSurvives() {
        assertEquals("Ana's PC & more", QrPairing.parse(QrPairing.encode(key, "Ana's PC & more"))!!.pcName)
    }

    @Test fun aCodeWithoutANameStillPairs() {
        val parsed = QrPairing.parse("mimi-pair://pair?v=1&k=$key")!!
        assertEquals(key, parsed.key)
        assertNull(parsed.pcName)
    }

    @Test fun textThatIsNotAMimiCodeIsRefused() {
        assertNull(QrPairing.parse("https://example.com/?k=$key"))
        assertNull(QrPairing.parse("hello"))
        assertNull(QrPairing.parse(""))
        assertNull(QrPairing.parse("mimi-pair://pair?v=2&k=$key"))
    }

    @Test fun aCodeWithAMalformedKeyIsRefused() {
        assertNull(QrPairing.parse("mimi-pair://pair?v=1&k=SHORT"))
        assertNull(QrPairing.parse("mimi-pair://pair?v=1&k=${key.dropLast(1)}0")) // 0 is not in the alphabet
        assertNull(QrPairing.parse("mimi-pair://pair?v=1"))
    }

    @Test fun aKeyIsFormattedInGroupsOfFour() {
        assertEquals("ABCD-EFGH-JKLM-NPQR-STUV", LinkCrypto.formatPairingKey("ABCDEFGHJKLMNPQRSTUV"))
        assertEquals(key, LinkCrypto.normalizePairingKey(LinkCrypto.formatPairingKey(key)))
    }

    // ---- the change log ----

    private class Memory : LinkChangeStorage {
        val longs = mutableMapOf<String, Long>()
        val texts = mutableMapOf<String, String>()
        override fun getLong(key: String) = longs[key] ?: 0L
        override fun putLong(key: String, value: Long) { longs[key] = value }
        override fun getText(key: String) = texts[key]
        override fun putText(key: String, value: String) { texts[key] = value }
    }

    @Test fun anItemNeverChangedHasNoStamp() {
        assertEquals(0L, LinkChangeLog(Memory()).stampOf(LinkChangeLog.eventKey(38)))
    }

    @Test fun aStampIsKeptPerItemAndKind() {
        val log = LinkChangeLog(Memory())
        log.touch(LinkChangeLog.eventKey(5), 1_000)
        log.touch(LinkChangeLog.taskKey(5), 2_000)
        assertEquals(1_000L, log.stampOf(LinkChangeLog.eventKey(5)))
        assertEquals(2_000L, log.stampOf(LinkChangeLog.taskKey(5)))
        assertEquals(0L, log.stampOf(LinkChangeLog.eventKey(6)))
    }

    @Test fun aStampCanBeLoweredToWhenTheDesktopMadeTheChange() {
        val log = LinkChangeLog(Memory())
        log.touch(LinkChangeLog.eventKey(5), 9_000)
        log.touch(LinkChangeLog.eventKey(5), 4_000)
        assertEquals(4_000L, log.stampOf(LinkChangeLog.eventKey(5)))
    }

    @Test fun anAddIsRememberedSoTheSameRequestIsNotMadeTwice() {
        val log = LinkChangeLog(Memory())
        assertFalse(log.alreadyHandled("req-1"))
        log.remember("req-1")
        assertTrue(log.alreadyHandled("req-1"))
        assertFalse(log.alreadyHandled("req-2"))
    }

    @Test fun onlyTheMostRecentRequestsAreRemembered() {
        val log = LinkChangeLog(Memory())
        repeat(400) { log.remember("req-$it") }
        assertTrue(log.alreadyHandled("req-399"))
        assertTrue(log.alreadyHandled("req-100"))
        assertFalse(log.alreadyHandled("req-0"))
    }

    // ---- who wins ----

    @Test fun theLaterChangeWins() {
        assertTrue("the phone changed it after the desktop did", phoneChangedLater(phoneStampMillis = 2_000, madeAtMillis = 1_000))
        assertFalse("the desktop changed it after the phone did", phoneChangedLater(phoneStampMillis = 1_000, madeAtMillis = 2_000))
        assertFalse("at the very same moment the desktop's request is applied", phoneChangedLater(1_000, 1_000))
    }

    @Test fun aPhoneThatNeverChangedItLetsTheDesktopWin() {
        assertFalse(phoneChangedLater(phoneStampMillis = 0, madeAtMillis = 1_000))
    }

    @Test fun aDesktopThatSaysNothingAboutWhenItChangedItIsTreatedAsNow() {
        assertFalse(phoneChangedLater(phoneStampMillis = 5_000, madeAtMillis = 0))
    }

    @Test fun theRefusalSaysWhichVersionWasKept() {
        val message = CHANGED_ON_PHONE_LATER.format("event")
        assertNotNull(message)
        assertTrue(message.contains("event") && message.contains("phone's version was kept"))
    }
}
