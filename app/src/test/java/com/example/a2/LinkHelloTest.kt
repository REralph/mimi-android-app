package com.example.a2

import com.example.a2.link.KnownPcs
import com.example.a2.link.LINK_HELLO_PORT
import com.example.a2.link.LinkAnnouncer
import com.example.a2.link.LinkCheckIn
import com.example.a2.link.LinkCrypto
import com.example.a2.link.LinkHello
import com.example.a2.link.LinkWatchersRules
import com.example.a2.link.PhoneSubnet
import com.example.a2.link.isHomeNetworkAddress
import com.example.a2.link.sendHello
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's "I'm here" message to the PC (LinkHello), who it is sent to (LinkAnnouncer) and when the regular check-in is due (LinkCheckIn). */
class LinkHelloTest {
    private val key = LinkCrypto.normalizePairingKey("ABCD-EFGH-JKLM-NPQR-STUV")!!
    private val keys = LinkCrypto.deriveKeys(key)
    private val otherKeys = LinkCrypto.deriveKeys(LinkCrypto.normalizePairingKey("WXYZ-2345-6789-ABCD-EFGH")!!)
    private val now = 1_800_000_000_000L

    // ---- the message ----

    @Test fun aHelloSaysThePortAndWhenItWasMadeAndOnlyTheRightKeyReadsIt() {
        val hello = LinkHello.decode(keys, LinkHello.encode(keys, 47322, now), now)
        assertNotNull(hello)
        assertEquals(47322, hello!!.port)
        assertEquals(now, hello.timeMillis)
        assertNull("another pairing key cannot make it out", LinkHello.decode(otherKeys, LinkHello.encode(keys, 47321, now), now))
    }

    @Test fun aHelloThatIsTooOldOrFromTheFutureIsIgnored() {
        val data = LinkHello.encode(keys, 47321, now)
        assertNotNull(LinkHello.decode(keys, data, now + LinkCrypto.MAX_CLOCK_SKEW_MILLIS))
        assertNotNull(LinkHello.decode(keys, data, now - LinkCrypto.MAX_CLOCK_SKEW_MILLIS))
        assertNull(LinkHello.decode(keys, data, now + LinkCrypto.MAX_CLOCK_SKEW_MILLIS + 1))
        assertNull(LinkHello.decode(keys, data, now - LinkCrypto.MAX_CLOCK_SKEW_MILLIS - 1))
    }

    @Test fun theSignatureCoversThePortSoItCannotBeChangedOnTheWay() {
        val text = String(LinkHello.encode(keys, 47321, now), Charsets.US_ASCII).split(' ').toMutableList()
        text[1] = "47399" // someone points the PC at another port
        assertNull(LinkHello.decode(keys, text.joinToString(" ").toByteArray(Charsets.US_ASCII), now))
        val moved = String(LinkHello.encode(keys, 47321, now), Charsets.US_ASCII).split(' ').toMutableList()
        moved[2] = (now + 1).toString() // or changes the time
        assertNull(LinkHello.decode(keys, moved.joinToString(" ").toByteArray(Charsets.US_ASCII), now))
    }

    @Test fun anythingThatIsNotAHelloIsIgnored() {
        assertNull(LinkHello.decode(keys, ByteArray(0), now))
        assertNull(LinkHello.decode(keys, "hello".toByteArray(), now))
        assertNull(LinkHello.decode(keys, "GET /v1/ping HTTP/1.1".toByteArray(), now))
        assertNull(LinkHello.decode(keys, ByteArray(300) { 'a'.code.toByte() }, now))
        val data = String(LinkHello.encode(keys, 47321, now), Charsets.US_ASCII)
        assertNull("wrong magic", LinkHello.decode(keys, data.replace("A2HELLO1", "A2HELLO2").toByteArray(), now))
        assertNull("a port that is not a port", LinkHello.decode(keys, data.replace(" 47321 ", " 99999 ").toByteArray(), now))
        assertNull("a signature that is not hex", LinkHello.decode(keys, (data.dropLast(4) + "zzzz").toByteArray(), now))
    }

    @Test fun aHelloHoldsNothingThatIdentifiesThePhoneFromOneMessageToTheNext() {
        val a = String(LinkHello.encode(keys, 47321, now), Charsets.US_ASCII).split(' ')
        val b = String(LinkHello.encode(keys, 47321, now), Charsets.US_ASCII).split(' ')
        assertTrue("a fresh nonce each time", a[3] != b[3])
        assertTrue("so a fresh signature too", a[4] != b[4])
        assertFalse("no key fingerprint in it", String(LinkHello.encode(keys, 47321, now)).contains(LinkCrypto.keyId(keys)))
        assertEquals(a[3], LinkHello.nonceOf(LinkHello.encode(keys, 47321, now, a[3])))
    }

    // ---- home-network addresses ----

    @Test fun onlyHomeNetworkAddressesCount() {
        assertTrue(isHomeNetworkAddress("192.168.0.16"))
        assertTrue(isHomeNetworkAddress("10.1.2.3"))
        assertTrue(isHomeNetworkAddress("172.16.0.1"))
        assertTrue(isHomeNetworkAddress("172.31.255.1"))
        assertFalse(isHomeNetworkAddress("172.32.0.1"))
        assertFalse(isHomeNetworkAddress("8.8.8.8"))
        assertFalse(isHomeNetworkAddress("100.64.0.9")) // a mobile network's own
        assertFalse(isHomeNetworkAddress("192.168.0"))
        assertFalse(isHomeNetworkAddress("192.168.0.256"))
        assertFalse(isHomeNetworkAddress("fe80::1"))
        assertFalse(isHomeNetworkAddress(""))
    }

    @Test fun aSubnetKnowsItsHostsAndItsBroadcastAddress() {
        val net = PhoneSubnet("192.168.0.16", 24)
        assertTrue(net.contains("192.168.0.15"))
        assertFalse(net.contains("192.168.1.15"))
        assertEquals("192.168.0.255", net.broadcast)
        assertEquals("10.0.255.255", PhoneSubnet("10.0.3.4", 16).broadcast)
        assertFalse("a network with no size knows nobody", PhoneSubnet("192.168.0.16", 0).contains("192.168.0.15"))
    }

    // ---- remembering the PC ----

    private class Memory(var text: String? = null) {
        val pcs = KnownPcs(read = { text }, write = { text = it })
    }

    @Test fun thePcsThatHaveSyncedAreRememberedMostRecentFirstUpToThree() {
        val m = Memory()
        assertEquals(emptyList<String>(), m.pcs.addresses())
        listOf("192.168.0.15", "192.168.0.20", "192.168.0.21", "192.168.0.22").forEach(m.pcs::remember)
        assertEquals(listOf("192.168.0.22", "192.168.0.21", "192.168.0.20"), m.pcs.addresses())
        m.pcs.remember("192.168.0.20")
        assertEquals("one that comes again moves to the front", listOf("192.168.0.20", "192.168.0.22", "192.168.0.21"), m.pcs.addresses())
    }

    @Test fun onlyHomeNetworkAddressesAreRememberedAndTheyCanBeForgotten() {
        val m = Memory()
        m.pcs.remember("8.8.8.8")
        m.pcs.remember("fe80::1%wlan0")
        assertNull(m.text)
        m.pcs.remember("192.168.0.15")
        assertEquals(listOf("192.168.0.15"), m.pcs.addresses())
        m.pcs.clear()
        assertEquals(emptyList<String>(), m.pcs.addresses())
    }

    // ---- who is told ----

    private class Wire {
        val sent = mutableListOf<Pair<String, ByteArray>>()
        val send: (String, ByteArray) -> Boolean = { host, data -> sent += host to data; true }
    }

    private fun announcer(
        wire: Wire,
        port: Int? = 47321,
        pcs: List<String> = listOf("192.168.0.15"),
        nets: List<PhoneSubnet> = listOf(PhoneSubnet("192.168.0.16", 24)),
        clock: () -> Long = { now },
    ) = LinkAnnouncer(pairingKey = { key }, serverPort = { port }, knownPcs = { pcs }, networks = { nets }, send = wire.send, clock = clock)

    @Test fun theHelloGoesToTheKnownPcAndToEveryoneOnItsNetworkAndOnlyThePcCanReadIt() {
        val wire = Wire()
        assertEquals(2, announcer(wire).announce())
        assertEquals(listOf("192.168.0.15", "192.168.0.255"), wire.sent.map { it.first })
        val hello = LinkHello.decode(keys, wire.sent[0].second, now)
        assertEquals(47321, hello?.port)
        assertNull(LinkHello.decode(otherKeys, wire.sent[0].second, now))
    }

    @Test fun aPhoneThatHasNeverTalkedToAPcTellsNobody() {
        val wire = Wire()
        assertEquals(0, announcer(wire, pcs = emptyList()).announce())
        assertTrue(wire.sent.isEmpty())
    }

    @Test fun aPhoneOnSomeOtherNetworkTellsNobody() {
        val wire = Wire()
        assertEquals("the office Wi-Fi is not where the PC lives", 0, announcer(wire, nets = listOf(PhoneSubnet("10.20.30.40", 24))).announce())
        assertEquals("nor is mobile data", 0, announcer(wire, nets = emptyList()).announce())
        assertTrue(wire.sent.isEmpty())
    }

    @Test fun nothingIsSaidWhileTheLinkIsNotRunningBecauseThePcWouldFindNobodyHome() {
        val wire = Wire()
        assertEquals(0, announcer(wire, port = null).announce())
        assertTrue(wire.sent.isEmpty())
    }

    @Test fun aPcAddressOnAnotherNetworkThanThePhonesIsNotSentTo() {
        val wire = Wire()
        announcer(wire, pcs = listOf("192.168.0.15", "192.168.7.9")).announce()
        assertEquals(listOf("192.168.0.15", "192.168.0.255"), wire.sent.map { it.first })
    }

    @Test fun helloesCloserTogetherThanAFewSecondsAreOneUnlessForced() {
        val wire = Wire()
        var t = now
        val a = announcer(wire, clock = { t })
        assertEquals(2, a.announce())
        t += 1_000
        assertEquals("the screen came on in the same second as the Wi-Fi changed", 0, a.announce())
        assertEquals("but a forced one always goes", 2, a.announce(force = true))
        t += 10_000
        assertEquals(2, a.announce())
        assertEquals(6, wire.sent.size)
    }

    @Test fun aHelloThatCouldNotBeSentDoesNotUseUpTheGap() {
        var up = false
        val sent = mutableListOf<String>()
        val a = LinkAnnouncer(pairingKey = { key }, serverPort = { 47321 }, knownPcs = { listOf("192.168.0.15") }, networks = { listOf(PhoneSubnet("192.168.0.16", 24)) }, send = { h, _ -> if (up) sent += h; up }, clock = { now })
        assertEquals(0, a.announce())
        assertNull(a.lastAnnouncedAtMillis)
        up = true
        assertEquals(2, a.announce())
        assertEquals(now, a.lastAnnouncedAtMillis)
    }

    @Test fun aRealDatagramReachesAListeningSocketAndReadsBack() {
        assertEquals("the port the PC listens on, just below the phone's own", 47320, LINK_HELLO_PORT)
        DatagramSocket(0, InetAddress.getByName("127.0.0.1")).use { listener ->
            listener.soTimeout = 3_000
            val data = LinkHello.encode(keys, 47321, now)
            // a free port of this machine stands in for the PC's, so a Mimi running here does not get in the way
            assertTrue(sendHello("127.0.0.1", data, listener.localPort))
            val packet = DatagramPacket(ByteArray(512), 512)
            listener.receive(packet)
            assertArrayEquals(data, packet.data.copyOf(packet.length))
            assertEquals(47321, LinkHello.decode(keys, packet.data.copyOf(packet.length), now)?.port)
        }
    }

    // ---- when the check-in is due ----

    @Test fun theRegularCheckInAlwaysRunsUnlessSwitchedOff() {
        assertTrue(LinkCheckIn.isDue(switchedOn = true, byWifiChange = false, lastMillis = now, nowMillis = now))
        assertFalse(LinkCheckIn.isDue(switchedOn = false, byWifiChange = false, lastMillis = 0, nowMillis = now))
    }

    @Test fun aWifiChangeAsksForACheckInOnlyIfTheLastOneWasAWhileAgo() {
        val gap = LinkCheckIn.MIN_GAP_MILLIS
        assertFalse(LinkCheckIn.isDue(true, byWifiChange = true, lastMillis = now - gap + 1, nowMillis = now))
        assertTrue(LinkCheckIn.isDue(true, byWifiChange = true, lastMillis = now - gap, nowMillis = now))
        assertTrue("never checked in", LinkCheckIn.isDue(true, byWifiChange = true, lastMillis = 0, nowMillis = now))
        assertTrue("the clock went back", LinkCheckIn.isDue(true, byWifiChange = true, lastMillis = now + 60_000, nowMillis = now))
        assertFalse(LinkCheckIn.isDue(false, byWifiChange = true, lastMillis = 0, nowMillis = now))
    }

    @Test fun theLinkHeartbeatIsAFewMinutesApartAndNeverTheSameTwice() {
        assertEquals(180_000L, LinkWatchersRules.heartbeatDelayMillis(0.0))
        assertEquals(300_000L, LinkWatchersRules.heartbeatDelayMillis(1.0))
        assertEquals(240_000L, LinkWatchersRules.heartbeatDelayMillis(0.5))
        assertEquals("out-of-range randoms are kept in range", 300_000L, LinkWatchersRules.heartbeatDelayMillis(7.0))
    }

    @Test fun thePcCountsAsQuietOnlyAfterItHasNotAskedForAWhile() {
        assertTrue("never synced", LinkWatchersRules.isQuiet(null, now))
        assertFalse(LinkWatchersRules.isQuiet(now - 15_000, now))
        assertFalse(LinkWatchersRules.isQuiet(now - LinkWatchersRules.QUIET_MILLIS, now))
        assertTrue(LinkWatchersRules.isQuiet(now - LinkWatchersRules.QUIET_MILLIS - 1, now))
        assertFalse("a sync time in the future is not quiet", LinkWatchersRules.isQuiet(now + 5_000, now))
    }
}
