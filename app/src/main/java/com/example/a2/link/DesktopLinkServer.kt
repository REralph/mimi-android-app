package com.example.a2.link

import java.io.BufferedInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** What the server tells the UI about. */
sealed interface LinkServerEvent {
    data class Synced(val from: String, val atMillis: Long) : LinkServerEvent
    data class Rejected(val from: String, val reason: String, val atMillis: Long) : LinkServerEvent

    /** A dream saved on the desktop was accepted and written. */
    data class DreamSaved(val from: String, val dreamId: Long, val atMillis: Long) : LinkServerEvent

    /** A habit, event or task from the desktop was accepted and written ([what] says which). */
    data class EditApplied(val from: String, val what: String, val atMillis: Long) : LinkServerEvent
}

/**
 * A deliberately tiny HTTP/1.1 server (two read-only GET endpoints and one POST) so Desktop link
 * needs no server library. It only runs while the Desktop link screen is open — nothing listens in
 * the background.
 *
 *  - `GET /v1/ping` (no auth) — `{"app":"a2","protocol":1,"kid":"…"}`, so the desktop can tell "wrong address"
 *    from "wrong key" and recognise its own phone while searching the network. Says nothing about the
 *    user or their data (kid is a one-way fingerprint of the pairing key).
 *  - `GET /v1/snapshot` — signed request in, encrypted snapshot out; see [LinkCrypto].
 *  - `POST /v1/dream` — a dream saved on the desktop: signed request with an encrypted body in
 *    ([LinkDreamEdit]), encrypted [LinkDreamReply] out; [saveDream] — not the desktop — decides.
 *  - `POST /v1/habit`, `/v1/event`, `/v1/task` — record a habit on a day, add an event, add a task
 *    ([LinkHabitEdit], [LinkEventCreate], [LinkTaskCreate]); same signing and encryption, answered
 *    with an encrypted [LinkEditReply]; [applyEdit] — not the desktop — decides. These and the dream
 *    are the only things the desktop can change on the phone.
 *
 * Defence in depth on top of the pairing key: connections from outside the local network
 * (anything that isn't a private/link-local/loopback address) are dropped without an answer, every
 * request must be fresh (timestamp within [LinkCrypto.MAX_CLOCK_SKEW_MILLIS]) and use a never-seen
 * nonce, and a burst of failed attempts locks the endpoint for a minute. Pure JVM — no Android
 * APIs — so it is unit-tested on the development machine.
 *
 * [pairingKey] is read per request (so "Create new key" takes effect immediately) and must return
 * the normalized key; [snapshotJson] builds the plaintext snapshot only after a request has
 * authenticated, and [saveDream] is only called with an authenticated, verified edit.
 */
class DesktopLinkServer(
    private val pairingKey: () -> String,
    private val snapshotJson: suspend () -> String,
    private val saveDream: suspend (LinkDreamEdit) -> LinkDreamReply = { LinkDreamReply(false, "This phone can't save dreams from the desktop.") },
    /** Applies a habit/event/task request: gets the path and the plain JSON body, returns the plain
     * JSON of a [LinkEditReply], or null if it doesn't know the path. */
    private val applyEdit: suspend (path: String, body: String) -> String? = { _, _ -> null },
    private val port: Int = LINK_DEFAULT_PORT,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onEvent: (LinkServerEvent) -> Unit = {},
) {
    @Volatile private var serverSocket: ServerSocket? = null
    private val seenNonces = LinkedHashMap<String, Long>()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val failures = AtomicInteger(0)
    @Volatile private var failureWindowStart = 0L
    @Volatile private var lockedUntil = 0L

    /** Starts listening on [port] (all interfaces) and returns the port actually bound. */
    fun start(scope: CoroutineScope): Int {
        check(serverSocket == null) { "Already running" }
        val socket = ServerSocket()
        socket.reuseAddress = true
        socket.bind(InetSocketAddress(port))
        serverSocket = socket
        scope.launch(Dispatchers.IO) {
            while (!socket.isClosed) {
                val client = try { socket.accept() } catch (_: IOException) { break }
                launch(Dispatchers.IO) { runCatching { handle(client) }; runCatching { client.close() } }
            }
        }
        return socket.localPort
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private suspend fun handle(client: Socket) {
        client.soTimeout = 5_000
        val remote = client.inetAddress
        val from = remote.hostAddress ?: "unknown"
        if (!isLocalNetwork(remote)) return // not on the home network: no answer at all

        val request = readRequest(client) ?: return respond(client, 400, "Bad Request")
        val (method, path, headers, body) = request
        if (method != "GET" && !(method == "POST" && (path == DREAM_PATH || path in EDIT_PATHS))) return respond(client, 405, "Method Not Allowed")

        when (path) {
            "/v1/ping" -> {
                // "kid" is a public fingerprint of the pairing key (see LinkCrypto.keyId): the desktop uses it to recognise its own phone
                // while searching the network, without sending a wrong key to any other phone.
                val kid = LinkCrypto.normalizePairingKey(pairingKey())?.let { LinkCrypto.keyId(LinkCrypto.deriveKeys(it)) }
                val reply = if (kid != null) """{"app":"a2","protocol":$LINK_PROTOCOL_VERSION,"kid":"$kid"}""" else """{"app":"a2","protocol":$LINK_PROTOCOL_VERSION}"""
                respond(client, 200, "OK", reply.toByteArray(), "application/json")
            }
            "/v1/snapshot" -> {
                val auth = authenticate(client, from, method, path, headers) ?: return
                val reply = LinkCrypto.encryptResponse(auth.keys, path, auth.nonce, snapshotJson().toByteArray())
                respond(client, 200, "OK", reply, "application/octet-stream")
                onEvent(LinkServerEvent.Synced(from, clock()))
            }
            DREAM_PATH -> {
                if (method != "POST") return respond(client, 405, "Method Not Allowed")
                val auth = authenticate(client, from, method, path, headers) ?: return
                if (body == null) return respond(client, 400, "Bad Request")
                val plain = try {
                    LinkCrypto.decryptRequest(auth.keys, method, path, auth.time, auth.nonce, body)
                } catch (_: Exception) {
                    // Signed with the right key but the body doesn't verify: damaged or tampered with.
                    rejectUnauthorized(client, from, "the dream data couldn't be verified")
                    return
                }
                val edit = try {
                    json.decodeFromString<LinkDreamEdit>(String(plain, Charsets.UTF_8))
                } catch (_: Exception) {
                    return respond(client, 400, "Bad Request")
                }
                val reply = try {
                    saveDream(edit)
                } catch (_: Exception) {
                    LinkDreamReply(false, "The phone couldn't save the dream.")
                }
                val sealed = LinkCrypto.encryptResponse(auth.keys, path, auth.nonce, json.encodeToString(reply).toByteArray())
                respond(client, 200, "OK", sealed, "application/octet-stream")
                if (reply.ok) onEvent(LinkServerEvent.DreamSaved(from, edit.id, clock()))
            }
            in EDIT_PATHS -> {
                if (method != "POST") return respond(client, 405, "Method Not Allowed")
                val auth = authenticate(client, from, method, path, headers) ?: return
                if (body == null) return respond(client, 400, "Bad Request")
                val plain = try {
                    LinkCrypto.decryptRequest(auth.keys, method, path, auth.time, auth.nonce, body)
                } catch (_: Exception) {
                    rejectUnauthorized(client, from, "the request data couldn't be verified")
                    return
                }
                val replyJson = try {
                    applyEdit(path, String(plain, Charsets.UTF_8))
                } catch (_: Exception) {
                    json.encodeToString(LinkEditReply(ok = false, message = "The phone couldn't apply that change."))
                } ?: return respond(client, 404, "Not Found")
                val sealed = LinkCrypto.encryptResponse(auth.keys, path, auth.nonce, replyJson.toByteArray())
                respond(client, 200, "OK", sealed, "application/octet-stream")
                if (runCatching { json.decodeFromString<LinkEditReply>(replyJson).ok }.getOrDefault(false)) {
                    onEvent(LinkServerEvent.EditApplied(from, path.removePrefix("/v1/").replace('/', ' '), clock()))
                }
            }
            else -> respond(client, 404, "Not Found")
        }
    }

    private class Authenticated(val keys: LinkCrypto.Keys, val nonce: String, val time: Long)

    /** Checks the signed headers of a request. Answers 429/401 itself and returns null when the
     * request must not go any further. */
    private fun authenticate(client: Socket, from: String, method: String, path: String, headers: Map<String, String>): Authenticated? {
        val now = clock()
        if (now < lockedUntil) {
            respond(client, 429, "Too Many Requests")
            return null
        }
        val keys = LinkCrypto.normalizePairingKey(pairingKey())?.let(LinkCrypto::deriveKeys)
        val time = headers["x-a2-time"]?.toLongOrNull()
        val nonce = headers["x-a2-nonce"]
        val signature = headers["x-a2-auth"]
        val reason = when {
            keys == null || time == null || nonce == null || signature == null -> "missing or malformed credentials"
            kotlin.math.abs(now - time) > LinkCrypto.MAX_CLOCK_SKEW_MILLIS -> "request too old or the clocks differ"
            !LinkCrypto.verify(keys, method, path, time, nonce, signature) -> "wrong pairing key"
            !rememberNonce(nonce, now) -> "repeated request"
            else -> null
        }
        if (reason != null || keys == null || nonce == null || time == null) {
            rejectUnauthorized(client, from, reason ?: "rejected")
            return null
        }
        return Authenticated(keys, nonce, time)
    }

    private fun rejectUnauthorized(client: Socket, from: String, reason: String) {
        val now = clock()
        registerFailure(now)
        onEvent(LinkServerEvent.Rejected(from, reason, now))
        respond(client, 401, "Unauthorized")
    }

    @Synchronized
    private fun rememberNonce(nonce: String, now: Long): Boolean {
        val cutoff = now - 2 * LinkCrypto.MAX_CLOCK_SKEW_MILLIS
        seenNonces.entries.removeAll { it.value < cutoff }
        if (nonce in seenNonces) return false
        seenNonces[nonce] = now
        return true
    }

    private fun registerFailure(now: Long) {
        if (now - failureWindowStart > 60_000) {
            failureWindowStart = now
            failures.set(0)
        }
        if (failures.incrementAndGet() >= MAX_FAILURES_PER_MINUTE) lockedUntil = now + 60_000
    }

    private data class Request(val method: String, val path: String, val headers: Map<String, String>, val body: ByteArray?)

    private fun readRequest(client: Socket): Request? {
        val input = BufferedInputStream(client.getInputStream(), 4096)
        val head = StringBuilder()
        var last4 = 0
        while (head.length < MAX_HEAD_BYTES) {
            val b = input.read()
            if (b < 0) return null
            head.append(b.toChar())
            last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) break // \r\n\r\n
        }
        if (last4 != 0x0D0A0D0A) return null
        val lines = head.toString().split("\r\n")
        val requestLine = lines.firstOrNull()?.split(" ") ?: return null
        if (requestLine.size != 3) return null
        val headers = lines.drop(1).filter { ':' in it }.associate { line ->
            line.substringBefore(':').trim().lowercase() to line.substringAfter(':').trim()
        }
        // Only the dream POST carries a body: exactly Content-Length bytes, within a sane limit.
        val body = if (requestLine[0] == "POST") {
            val length = headers["content-length"]?.toIntOrNull()?.takeIf { it in 1..MAX_BODY_BYTES } ?: return null
            ByteArray(length).also { buffer ->
                var read = 0
                while (read < length) {
                    val n = input.read(buffer, read, length - read)
                    if (n < 0) return null
                    read += n
                }
            }
        } else null
        return Request(requestLine[0], requestLine[1].substringBefore('?'), headers, body)
    }

    private fun respond(client: Socket, code: Int, reason: String, body: ByteArray = ByteArray(0), contentType: String = "text/plain") {
        val head = "HTTP/1.1 $code $reason\r\nContent-Type: $contentType\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"
        client.getOutputStream().apply {
            write(head.toByteArray())
            write(body)
            flush()
        }
    }

    companion object {
        private const val DREAM_PATH = "/v1/dream"
        private val EDIT_PATHS = setOf(
            "/v1/habit", "/v1/event", "/v1/task",
            "/v1/event/update", "/v1/event/delete", "/v1/task/update", "/v1/task/delete",
            "/v1/care",
        )
        private const val MAX_HEAD_BYTES = 8192
        private const val MAX_BODY_BYTES = 512 * 1024
        private const val MAX_FAILURES_PER_MINUTE = 10

        /** Private (192.168/16, 10/8, 172.16/12), link-local or loopback — the home network. */
        fun isLocalNetwork(address: InetAddress): Boolean =
            address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress
    }
}
