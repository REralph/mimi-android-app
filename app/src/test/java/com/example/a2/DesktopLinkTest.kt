package com.example.a2

import com.example.a2.link.DesktopLinkServer
import com.example.a2.link.LinkCrypto
import com.example.a2.link.LinkDream
import com.example.a2.link.LinkDreamEdit
import com.example.a2.link.LinkDreamReply
import com.example.a2.link.LinkEditReply
import com.example.a2.link.LinkHabitEdit
import com.example.a2.link.LinkServerEvent
import com.example.a2.link.LinkSnapshot
import com.example.a2.link.LinkHabit
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class DesktopLinkTest {
    private val key = LinkCrypto.generatePairingKey()
    private val keys = LinkCrypto.deriveKeys(LinkCrypto.normalizePairingKey(key)!!)
    private val json = Json { encodeDefaults = true }
    private val snapshot = LinkSnapshot(
        generatedAtMillis = 1_700_000_000_000,
        todayEpochDay = 20_000,
        deviceName = "Test Phone",
        habits = listOf(LinkHabit(1, "🔥", "Streak", "Streak", 0, true, null, true, true, 0, listOf("STREAK"))),
    )
    private val events = CopyOnWriteArrayList<LinkServerEvent>()
    private val savedEdits = CopyOnWriteArrayList<LinkDreamEdit>()
    private var saveReply = LinkDreamReply(true, null, LinkDream(7, 20_000, "Flying over a lake", "I was gliding.", "SAVED"))
    private val appliedEdits = CopyOnWriteArrayList<Pair<String, String>>()
    private var editReply: String? = null
    private var now = 1_700_000_000_000L
    private lateinit var scope: CoroutineScope
    private lateinit var server: DesktopLinkServer
    private var port = 0

    @Before fun startServer() {
        scope = CoroutineScope(Dispatchers.IO + Job())
        server = DesktopLinkServer(
            pairingKey = { key },
            snapshotJson = { json.encodeToString(snapshot) },
            saveDream = { edit -> savedEdits += edit; saveReply },
            applyEdit = { path, body -> appliedEdits += path to body; editReply ?: json.encodeToString(LinkEditReply(ok = true, habitIds = listOf(6L))) },
            port = 0, // any free port
            clock = { now },
            onEvent = { events += it },
        )
        port = server.start(scope)
    }

    @After fun stopServer() {
        server.stop()
        scope.cancel()
    }

    private class Reply(val code: Int, val body: ByteArray)

    private fun get(path: String, headers: Map<String, String> = emptyMap()): Reply {
        val conn = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
        conn.connectTimeout = 3000
        conn.readTimeout = 5000
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.readBytes() ?: ByteArray(0)
        return Reply(code, body)
    }

    private fun post(path: String, headers: Map<String, String>, body: ByteArray, declaredLength: Int = body.size): Reply {
        // A raw socket, so the declared Content-Length can lie (the real client never does).
        java.net.Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = 5000
            val head = buildString {
                append("POST $path HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Length: $declaredLength\r\nConnection: close\r\n")
                headers.forEach { (k, v) -> append("$k: $v\r\n") }
                append("\r\n")
            }
            socket.getOutputStream().apply { write(head.toByteArray()); write(body); flush() }
            socket.shutdownOutput() // nothing more is coming: a body shorter than declared is an early EOF
            val raw = socket.getInputStream().readBytes()
            val text = String(raw, Charsets.ISO_8859_1)
            val code = text.substringBefore("\r\n").split(" ").getOrNull(1)?.toIntOrNull() ?: 0
            val bodyStart = text.indexOf("\r\n\r\n").let { if (it < 0) raw.size else it + 4 }
            return Reply(code, raw.copyOfRange(bodyStart, raw.size))
        }
    }

    private val dreamEdit = LinkDreamEdit(7, "Flying", "I was over a lake.", "Flying over a lake", "I was gliding.")

    /** A properly signed, properly sealed dream POST, as the desktop sends it. */
    private fun signedDreamPost(
        edit: LinkDreamEdit = dreamEdit,
        time: Long = now,
        nonce: String = LinkCrypto.newNonce(),
        useKeys: LinkCrypto.Keys = keys,
        tamper: Boolean = false,
    ): Triple<Map<String, String>, ByteArray, String> {
        val sealed = LinkCrypto.encryptRequest(useKeys, "POST", "/v1/dream", time, nonce, json.encodeToString(edit).toByteArray())
        if (tamper) sealed[sealed.size - 1] = (sealed[sealed.size - 1].toInt() xor 1).toByte()
        val headers = mapOf(
            "X-A2-Time" to time.toString(),
            "X-A2-Nonce" to nonce,
            "X-A2-Auth" to LinkCrypto.sign(useKeys, "POST", "/v1/dream", time, nonce),
        )
        return Triple(headers, sealed, nonce)
    }

    private fun signed(time: Long = now, nonce: String = LinkCrypto.newNonce(), useKeys: LinkCrypto.Keys = keys): Pair<Map<String, String>, String> =
        mapOf(
            "X-A2-Time" to time.toString(),
            "X-A2-Nonce" to nonce,
            "X-A2-Auth" to LinkCrypto.sign(useKeys, "GET", "/v1/snapshot", time, nonce),
        ) to nonce

    @Test fun pairingKeysAreWellFormedAndNormalise() {
        assertTrue(Regex("([A-Z2-9]{4}-){4}[A-Z2-9]{4}").matches(key))
        assertEquals(key.replace("-", ""), LinkCrypto.normalizePairingKey(key.lowercase().replace("-", " ")))
        assertNull(LinkCrypto.normalizePairingKey("TOO-SHORT"))
        assertNull(LinkCrypto.normalizePairingKey("OOOO-0000-1111-IIII-LLLL")) // ambiguous characters aren't in the alphabet
        assertTrue(LinkCrypto.generatePairingKey() != LinkCrypto.generatePairingKey())
    }

    @Test fun encryptedResponsesRoundTripAndRejectTampering() {
        val plain = "hello snapshot".repeat(50).toByteArray()
        val sealed = LinkCrypto.encryptResponse(keys, "/v1/snapshot", "nonce1", plain)
        assertArrayEquals(plain, LinkCrypto.decryptResponse(keys, "/v1/snapshot", "nonce1", sealed))
        // Wrong request nonce, wrong path, wrong key, or a flipped bit must all fail.
        listOf<() -> Unit>(
            { LinkCrypto.decryptResponse(keys, "/v1/snapshot", "nonce2", sealed) },
            { LinkCrypto.decryptResponse(keys, "/v1/other", "nonce1", sealed) },
            { LinkCrypto.decryptResponse(LinkCrypto.deriveKeys("AAAAAAAAAAAAAAAAAAAA"), "/v1/snapshot", "nonce1", sealed) },
            { LinkCrypto.decryptResponse(keys, "/v1/snapshot", "nonce1", sealed.copyOf().also { it[20] = (it[20].toInt() xor 1).toByte() }) },
        ).forEach { attempt ->
            try { attempt(); fail("should not decrypt") } catch (_: Exception) { /* expected */ }
        }
    }

    @Test fun aValidSignedRequestGetsTheEncryptedSnapshot() {
        val (headers, nonce) = signed()
        val reply = get("/v1/snapshot", headers)
        assertEquals(200, reply.code)
        val decoded = String(LinkCrypto.decryptResponse(keys, "/v1/snapshot", nonce, reply.body))
        assertEquals(snapshot, json.decodeFromString<LinkSnapshot>(decoded))
        assertFalse("ciphertext must not contain the plain data", String(reply.body, Charsets.ISO_8859_1).contains("Test Phone"))
        assertNotNull(events.filterIsInstance<LinkServerEvent.Synced>().firstOrNull())
    }

    @Test fun aWrongKeyIsRejected() {
        val other = LinkCrypto.deriveKeys(LinkCrypto.normalizePairingKey(LinkCrypto.generatePairingKey())!!)
        assertEquals(401, get("/v1/snapshot", signed(useKeys = other).first).code)
        assertTrue(events.filterIsInstance<LinkServerEvent.Rejected>().any { it.reason.contains("key") })
    }

    @Test fun missingCredentialsAreRejected() = assertEquals(401, get("/v1/snapshot").code)

    @Test fun staleOrFutureRequestsAreRejected() {
        assertEquals(401, get("/v1/snapshot", signed(time = now - 10 * 60_000).first).code)
        assertEquals(401, get("/v1/snapshot", signed(time = now + 10 * 60_000).first).code)
    }

    @Test fun aReplayedRequestIsRejected() {
        val (headers, _) = signed()
        assertEquals(200, get("/v1/snapshot", headers).code)
        assertEquals(401, get("/v1/snapshot", headers).code)
    }

    @Test fun aRequestSignedForAnotherPathCannotBeReused() {
        val time = now
        val nonce = LinkCrypto.newNonce()
        val headers = mapOf("X-A2-Time" to "$time", "X-A2-Nonce" to nonce, "X-A2-Auth" to LinkCrypto.sign(keys, "GET", "/v1/ping", time, nonce))
        assertEquals(401, get("/v1/snapshot", headers).code)
    }

    @Test fun pingNeedsNoKeyAndRevealsNothingPersonal() {
        val reply = get("/v1/ping")
        assertEquals(200, reply.code)
        // only the app, the protocol and a one-way fingerprint of the key (so the desktop can recognise its own phone)
        assertEquals("""{"app":"a2","protocol":1,"kid":"${LinkCrypto.keyId(keys)}"}""", String(reply.body))
        assertFalse(String(reply.body).contains(LinkCrypto.normalizePairingKey(key)!!))
    }

    @Test fun theKeyFingerprintIsStableDiffersPerKeyAndIsNotTheKey() {
        val other = LinkCrypto.deriveKeys(LinkCrypto.normalizePairingKey(LinkCrypto.generatePairingKey())!!)
        assertEquals(16, LinkCrypto.keyId(keys).length)
        assertEquals(LinkCrypto.keyId(keys), LinkCrypto.keyId(LinkCrypto.deriveKeys(LinkCrypto.normalizePairingKey(key)!!)))
        assertFalse(LinkCrypto.keyId(keys) == LinkCrypto.keyId(other))
    }

    @Test fun aPingCountsAsNoFailedAttemptSoSearchingTheNetworkCannotLockThePhone() {
        repeat(30) { assertEquals(200, get("/v1/ping").code) }
        assertEquals(200, get("/v1/snapshot", signed().first).code)
    }

    @Test fun unknownPathsAre404() = assertEquals(404, get("/v1/everything").code)

    @Test fun repeatedFailuresLockTheEndpointEvenForTheRightKey() {
        repeat(10) { get("/v1/snapshot") }
        assertEquals(429, get("/v1/snapshot", signed().first).code)
        now += 61_000 // a minute later it opens again
        assertEquals(200, get("/v1/snapshot", signed().first).code)
    }

    // ---- Saving a dream from the desktop ----

    @Test fun aSignedDreamSaveIsHandedToThePhoneAndTheEncryptedReplyComesBack() {
        val (headers, body, nonce) = signedDreamPost()
        val reply = post("/v1/dream", headers, body)
        assertEquals(200, reply.code)
        assertEquals(listOf(dreamEdit), savedEdits.toList())
        val answer = json.decodeFromString<LinkDreamReply>(String(LinkCrypto.decryptResponse(keys, "/v1/dream", nonce, reply.body)))
        assertTrue(answer.ok)
        assertEquals("Flying over a lake", answer.dream?.title)
        assertFalse("the reply must be encrypted", String(reply.body, Charsets.ISO_8859_1).contains("Flying"))
        assertNotNull(events.filterIsInstance<LinkServerEvent.DreamSaved>().firstOrNull { it.dreamId == 7L })
    }

    @Test fun whenThePhoneRefusesTheDesktopGetsTheReasonAndNothingIsRecordedAsSaved() {
        saveReply = LinkDreamReply(false, "This dream was changed on the phone.")
        val (headers, body, nonce) = signedDreamPost()
        val reply = post("/v1/dream", headers, body)
        assertEquals(200, reply.code)
        val answer = json.decodeFromString<LinkDreamReply>(String(LinkCrypto.decryptResponse(keys, "/v1/dream", nonce, reply.body)))
        assertFalse(answer.ok)
        assertEquals("This dream was changed on the phone.", answer.message)
        assertTrue(events.filterIsInstance<LinkServerEvent.DreamSaved>().isEmpty())
    }

    @Test fun aDreamSaveWithTheWrongKeyIsRejectedAndNeverReachesThePhone() {
        val other = LinkCrypto.deriveKeys(LinkCrypto.normalizePairingKey(LinkCrypto.generatePairingKey())!!)
        val (headers, body, _) = signedDreamPost(useKeys = other)
        assertEquals(401, post("/v1/dream", headers, body).code)
        assertTrue(savedEdits.isEmpty())
    }

    @Test fun aTamperedDreamBodyIsRejectedAndNeverReachesThePhone() {
        val (headers, body, _) = signedDreamPost(tamper = true)
        assertEquals(401, post("/v1/dream", headers, body).code)
        assertTrue(savedEdits.isEmpty())
    }

    @Test fun aSignedRequestCannotCarryABodySealedForAnotherRequest() {
        // Valid signature for this request, but the body was sealed for a different nonce.
        val (_, otherBody, _) = signedDreamPost()
        val (headers, _, _) = signedDreamPost()
        assertEquals(401, post("/v1/dream", headers, otherBody).code)
        assertTrue(savedEdits.isEmpty())
    }

    @Test fun aReplayedDreamSaveIsRejectedAndSavesOnlyOnce() {
        val (headers, body, _) = signedDreamPost()
        assertEquals(200, post("/v1/dream", headers, body).code)
        assertEquals(401, post("/v1/dream", headers, body).code)
        assertEquals(1, savedEdits.size)
    }

    @Test fun staleDreamSavesAndMissingCredentialsAreRejected() {
        val (stale, staleBody, _) = signedDreamPost(time = now - 10 * 60_000)
        assertEquals(401, post("/v1/dream", stale, staleBody).code)
        assertEquals(401, post("/v1/dream", emptyMap(), signedDreamPost().second).code)
        assertTrue(savedEdits.isEmpty())
    }

    @Test fun theSnapshotPathCannotBeUsedToWriteAndTheDreamPathCannotBeRead() {
        val (headers, body, _) = signedDreamPost()
        assertEquals(405, post("/v1/snapshot", headers, body).code)
        assertEquals(405, get("/v1/dream", signed().first).code)
        assertTrue(savedEdits.isEmpty())
    }

    @Test fun anOversizedOrLyingBodyIsRefusedWithoutBeingSaved() {
        val (headers, body, _) = signedDreamPost()
        assertEquals(400, post("/v1/dream", headers, body, declaredLength = 600 * 1024).code)
        assertEquals(400, post("/v1/dream", headers, body, declaredLength = body.size + 50).code)
        assertTrue(savedEdits.isEmpty())
    }

    @Test fun onlyLocalNetworkAddressesAreAnswered() {
        listOf("192.168.1.20", "10.0.0.5", "172.16.4.4", "127.0.0.1", "169.254.1.1")
            .forEach { assertTrue(it, DesktopLinkServer.isLocalNetwork(InetAddress.getByName(it))) }
        listOf("8.8.8.8", "203.0.113.9", "172.32.0.1")
            .forEach { assertFalse(it, DesktopLinkServer.isLocalNetwork(InetAddress.getByName(it))) }
    }

    // ---- Habits, events and tasks from the desktop ----

    /** A signed, sealed POST to [path], as the desktop sends it. */
    private fun signedEditPost(path: String, bodyJson: String, useKeys: LinkCrypto.Keys = keys, time: Long = now, nonce: String = LinkCrypto.newNonce()): Triple<Map<String, String>, ByteArray, String> {
        val sealed = LinkCrypto.encryptRequest(useKeys, "POST", path, time, nonce, bodyJson.toByteArray())
        val headers = mapOf("X-A2-Time" to "$time", "X-A2-Nonce" to nonce, "X-A2-Auth" to LinkCrypto.sign(useKeys, "POST", path, time, nonce))
        return Triple(headers, sealed, nonce)
    }

    @Test fun eachEditPathHandsItsBodyToThePhoneAndReturnsTheEncryptedReply() {
        listOf(
            "/v1/habit" to """{"habitId":6,"dateEpochDay":20753,"logged":true}""",
            "/v1/event" to """{"title":"Haircut","dateEpochDay":20753}""",
            "/v1/task" to """{"name":"Water","dueEpochDay":20753,"repeatInterval":1,"repeatUnit":"WEEKS"}""",
            "/v1/event/update" to """{"id":38,"title":"Haircut","dateEpochDay":20767,"startMinuteOfDay":-1,"repeatIntervalDays":14}""",
            "/v1/event/delete" to """{"id":39}""",
            "/v1/task/update" to """{"id":2,"name":"Water","dueEpochDay":20753,"keepRepeat":true}""",
            "/v1/task/delete" to """{"id":4}""",
            "/v1/care" to """{"commands":[{"op":"vit.setMark","date":20753,"supplement":"ZINC","flag":true}]}""",
        ).forEach { (path, body) ->
            val (headers, sealed, nonce) = signedEditPost(path, body)
            val reply = post(path, headers, sealed)
            assertEquals(path, 200, reply.code)
            val answer = json.decodeFromString<LinkEditReply>(String(LinkCrypto.decryptResponse(keys, path, nonce, reply.body)))
            assertTrue(path, answer.ok)
            assertEquals(path to body, appliedEdits.last())
        }
        assertEquals(8, appliedEdits.size)
        assertEquals(
            listOf("habit", "event", "task", "event update", "event delete", "task update", "task delete", "care"),
            events.filterIsInstance<LinkServerEvent.EditApplied>().map { it.what },
        )
    }

    @Test fun whenThePhoneRefusesAnEditTheDesktopGetsTheReason() {
        editReply = json.encodeToString(LinkEditReply(ok = false, message = "Streak can't be recorded by hand."))
        val (headers, sealed, nonce) = signedEditPost("/v1/habit", """{"habitId":2,"dateEpochDay":20753,"logged":true}""")
        val answer = json.decodeFromString<LinkEditReply>(String(LinkCrypto.decryptResponse(keys, "/v1/habit", nonce, post("/v1/habit", headers, sealed).body)))
        assertEquals(false, answer.ok)
        assertEquals("Streak can't be recorded by hand.", answer.message)
        assertTrue(events.filterIsInstance<LinkServerEvent.EditApplied>().isEmpty())
    }

    @Test fun anEditWithTheWrongKeyOrATamperedBodyNeverReachesThePhone() {
        val other = LinkCrypto.deriveKeys(LinkCrypto.normalizePairingKey(LinkCrypto.generatePairingKey())!!)
        val (h1, b1, _) = signedEditPost("/v1/event", """{"title":"x","dateEpochDay":1}""", useKeys = other)
        assertEquals(401, post("/v1/event", h1, b1).code)
        val (h2, b2, _) = signedEditPost("/v1/event", """{"title":"x","dateEpochDay":1}""")
        b2[b2.size - 1] = (b2[b2.size - 1].toInt() xor 1).toByte()
        assertEquals(401, post("/v1/event", h2, b2).code)
        assertTrue(appliedEdits.isEmpty())
    }

    @Test fun aReplayedEditAppliesOnlyOnce() {
        val (headers, sealed, _) = signedEditPost("/v1/habit", """{"habitId":6,"dateEpochDay":20753,"logged":true}""")
        assertEquals(200, post("/v1/habit", headers, sealed).code)
        assertEquals(401, post("/v1/habit", headers, sealed).code)
        assertEquals(1, appliedEdits.size)
    }

    @Test fun anEditPathCannotBeReadAndAnUnknownOneIs404() {
        assertEquals(405, get("/v1/habit", signed().first).code)
        val (headers, sealed, _) = signedEditPost("/v1/everything", "{}")
        assertEquals(405, post("/v1/everything", headers, sealed).code) // POST is only allowed on the known paths
        assertTrue(appliedEdits.isEmpty())
    }

    @Test fun anAddCannotBeReplayedAsADeleteBecauseThePathIsSigned() {
        // Signed and sealed for adding an event, sent to the path that deletes one: nothing is applied.
        val (headers, sealed, _) = signedEditPost("/v1/event", """{"id":38}""")
        assertEquals(401, post("/v1/event/delete", headers, sealed).code)
        assertEquals(401, post("/v1/task/delete", headers, sealed).code)
        assertTrue(appliedEdits.isEmpty())
    }

    @Test fun anEditSealedForAnotherPathCannotBeReused() {
        // Sealed and signed for /v1/event, but sent to /v1/task: neither the signature nor the body fits.
        val (headers, sealed, _) = signedEditPost("/v1/event", """{"title":"x","dateEpochDay":1}""")
        assertEquals(401, post("/v1/task", headers, sealed).code)
        assertTrue(appliedEdits.isEmpty())
    }
}
