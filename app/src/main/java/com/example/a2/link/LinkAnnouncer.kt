package com.example.a2.link

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

// Tells the PC "I'm here" (2026-11-27; the message itself is in LinkHello). Pure JVM — the Android parts (when to tell, the Wi-Fi watching) are in DesktopLinkHost, DesktopLinkService and LinkCheckIn — so
// every rule below is unit-tested on the development machine.

/** One IPv4 network the phone is on: its own [address] and how many leading bits are the network ([prefix]). */
class PhoneSubnet(val address: String, val prefix: Int) {
    private val own = ipv4ToInt(address)
    private val mask = if (prefix in 1..32) -1 shl (32 - prefix) else 0

    /** True if [host] (an IPv4 address) is on this network. */
    fun contains(host: String): Boolean {
        val other = ipv4ToInt(host) ?: return false
        val mine = own ?: return false
        return mask != 0 && (other and mask) == (mine and mask)
    }

    /** The address that reaches every device on this network at once ("192.168.0.255" for 192.168.0.16/24). */
    val broadcast: String get() = intToIpv4((own ?: 0) or mask.inv())
}

/** "192.168.0.16" as a number, or null if it is not four numbers from 0 to 255. */
internal fun ipv4ToInt(text: String): Int? {
    val parts = text.split('.')
    if (parts.size != 4) return null
    var value = 0
    for (part in parts) {
        val octet = part.toIntOrNull()?.takeIf { it in 0..255 && part.length <= 3 } ?: return null
        value = (value shl 8) or octet
    }
    return value
}

internal fun intToIpv4(value: Int) = "${value ushr 24 and 255}.${value ushr 16 and 255}.${value ushr 8 and 255}.${value and 255}"

/** True for a home-network IPv4 address (192.168/16, 10/8, 172.16/12): the only kind this phone ever tells or remembers. */
fun isHomeNetworkAddress(text: String): Boolean {
    val value = ipv4ToInt(text) ?: return false
    val first = value ushr 24
    val second = value ushr 16 and 255
    return first == 10 || (first == 172 && second in 16..31) || (first == 192 && second == 168)
}

/**
 * The PCs that have asked this phone for its data, remembered so the phone knows who to tell it is here: the home-network addresses, the most
 * recent first, at most [MAX]. [read] and [write] are where the list is kept (a fake in the tests).
 */
class KnownPcs(private val read: () -> String?, private val write: (String?) -> Unit) {
    fun addresses(): List<String> = read().orEmpty().split(',').map { it.trim() }.filter(::isHomeNetworkAddress).distinct().take(MAX)

    fun remember(address: String) {
        if (!isHomeNetworkAddress(address)) return
        val updated = (listOf(address) + addresses().filter { it != address }).take(MAX)
        if (updated != addresses()) write(updated.joinToString(","))
    }

    fun clear() = write(null)

    companion object {
        const val MAX = 3
    }
}

/**
 * Tells the PC the phone is here: one signed [LinkHello] to each PC this phone has talked to and to everything on the network that PC is on.
 * Nothing is sent when the phone has never talked to a PC, when the link server is not running (the PC would find nobody home), or when the phone
 * is on some other network (the office, a café), so a stranger's Wi-Fi never hears of it. [send] says whether a datagram went out.
 */
class LinkAnnouncer(
    private val pairingKey: () -> String,
    /** The port the link server is listening on now, or null when it is not running. */
    private val serverPort: () -> Int?,
    private val knownPcs: () -> List<String>,
    private val networks: () -> List<PhoneSubnet> = ::phoneSubnets,
    private val send: (host: String, data: ByteArray) -> Boolean = { host, data -> sendHello(host, data) },
    private val clock: () -> Long = System::currentTimeMillis,
    /** Hellos closer together than this are one (the screen turns on and the Wi-Fi changes in the same second): only the first goes, unless forced. */
    private val minGapMillis: Long = 4_000,
) {
    private var lastSentAt = 0L

    /** When the last hello went out, or null if none has yet. */
    @Volatile var lastAnnouncedAtMillis: Long? = null
        private set

    /** Sends the hello now; returns how many datagrams went out (0: nothing was due, or there was nobody to tell or nothing to tell them). */
    @Synchronized
    fun announce(force: Boolean = false): Int {
        val now = clock()
        if (!force && now - lastSentAt < minGapMillis) return 0
        val keys = LinkCrypto.normalizePairingKey(pairingKey())?.let(LinkCrypto::deriveKeys) ?: return 0
        val port = serverPort() ?: return 0
        val pcs = knownPcs()
        if (pcs.isEmpty()) return 0
        val home = networks().filter { network -> pcs.any(network::contains) }
        if (home.isEmpty()) return 0
        val targets = LinkedHashSet<String>()
        pcs.filter { pc -> home.any { it.contains(pc) } }.forEach(targets::add)
        home.forEach { targets += it.broadcast }
        val data = LinkHello.encode(keys, port, now)
        val sent = targets.count { send(it, data) }
        if (sent > 0) {
            lastSentAt = now
            lastAnnouncedAtMillis = now
        }
        return sent
    }
}

/** The IPv4 networks the phone is on right now (home-network addresses only: Wi-Fi, a USB tether…; not the mobile network's own). */
fun phoneSubnets(): List<PhoneSubnet> = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        .flatMap { iface ->
            iface.interfaceAddresses
                .filter { it.address is Inet4Address && isHomeNetworkAddress(it.address.hostAddress.orEmpty()) }
                .map { PhoneSubnet(it.address.hostAddress!!, it.networkPrefixLength.toInt()) }
        }
}.getOrDefault(emptyList())

/** Sends one datagram of [data] to [host] on the PC's hello [port]. False if it could not be sent (no network just now). Call it off the main thread. */
fun sendHello(host: String, data: ByteArray, port: Int = LINK_HELLO_PORT): Boolean = try {
    DatagramSocket().use { socket ->
        socket.broadcast = true
        socket.send(DatagramPacket(data, data.size, InetAddress.getByName(host), port)) // host is always a numeric address: no lookup
    }
    true
} catch (_: Exception) {
    false
}
