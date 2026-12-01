package com.example.a2.ui.vitality

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Gives a piece of the Vitality card its Reference-mode number (the phone's ref); the desktop's PanelRef.kt does the same with its devRef. [name] is only for the desktop's list. */
@Composable
internal fun Modifier.panelRef(id: String, @Suppress("UNUSED_PARAMETER") name: String): Modifier = this.then(ref(id))
