package com.example.a2.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

// Closing a floating panel when the user touches anywhere else. Kept free of Android classes (only Compose UI), so the desktop project can
// compile this very file and test it with real pointer events (see its OutsideTouchDismissTest).

/**
 * Whether a touch at [point] (in the window's coordinates) landed outside every rectangle in [keepInside]. A rectangle with no size — the
 * place of a panel that isn't showing — contains nothing (`Rect.contains` is false for it), so it keeps nothing open.
 */
fun isTouchOutside(point: Offset, keepInside: List<Rect>): Boolean = keepInside.none { it.contains(point) }

/**
 * Calls [onOutside] the moment a finger goes DOWN anywhere that is not inside one of the rectangles [keepInside] gives (window coordinates, as
 * `boundsInRoot()` reports them) — while [active] says something is open. It only watches: the touch is not consumed, so whatever was touched
 * (a button, a month arrow, the menu, a date) still does its own thing at the same time. Put it on a node that covers the whole screen.
 */
@Composable
fun Modifier.onTouchOutside(active: () -> Boolean, keepInside: () -> List<Rect>, onOutside: () -> Unit): Modifier {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val isActive by rememberUpdatedState(active)
    val rectangles by rememberUpdatedState(keepInside)
    val outside by rememberUpdatedState(onOutside)
    return this
        .onGloballyPositioned { origin = it.positionInRoot() }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    // The Initial pass reaches this node before the thing that was touched, and nothing is consumed here.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Press && isActive()) {
                        val point = origin + event.changes.first().position
                        if (isTouchOutside(point, rectangles())) outside()
                    }
                }
            }
        }
}
