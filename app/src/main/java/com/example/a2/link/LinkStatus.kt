package com.example.a2.link

// Whether the phone is connected to the PC (2026-11-27), for the jelly phone on the Calendar's top row: the desktop asks the phone for its data about every 30 seconds while it is running, so the link counts as
// connected while the link is running and the desktop has been heard from in the last two minutes.

/** How long after the desktop last asked for the phone's data the link still counts as connected. */
const val LINK_CONNECTED_WINDOW_MILLIS = 120_000L

/**
 * Whether the link is connected at [nowMillis]: the link [running] (listening for the PC) and the PC last asked for the data at [lastSyncMillis] no more than [windowMillis] ago. Never connected before the PC has
 * asked, or when the link isn't running, or if the clock says that moment is still to come.
 */
fun linkConnected(running: Boolean, lastSyncMillis: Long?, nowMillis: Long, windowMillis: Long = LINK_CONNECTED_WINDOW_MILLIS): Boolean =
    running && lastSyncMillis != null && nowMillis - lastSyncMillis in 0..windowMillis
