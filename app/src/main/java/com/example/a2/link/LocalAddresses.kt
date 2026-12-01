package com.example.a2.link

import java.net.Inet4Address
import java.net.NetworkInterface

/** The phone's private IPv4 addresses (192.168.x.x, 10.x.x.x, 172.16–31.x.x) — what the user types
 * into the desktop app. Wi-Fi first (wlan*), then anything else that is up. Empty if the phone isn't
 * on a local network. */
fun localNetworkAddresses(): List<String> =
    runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
            .flatMap { iface -> iface.inetAddresses.toList().filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress } }
            .mapNotNull { it.hostAddress }
            .distinct()
    }.getOrDefault(emptyList())
