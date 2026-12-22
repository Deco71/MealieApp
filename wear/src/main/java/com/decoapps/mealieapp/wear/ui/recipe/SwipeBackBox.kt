package com.decoapps.mealieapp.wear.ui.recipe

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.pager.PagerDefaults
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Swipe right anywhere to go back, for the first page of a pager.
 *
 * On that page Wear's pager leaves only the left 15% of the screen to "swipe to
 * go back" and takes every other swipe, even one to the right that has no page
 * to show. Here a drag that starts towards the right while [enabled] is taken
 * before the pager sees it. The left edge is still the system's, and drags in
 * any other direction go to the content as usual.
 */
@Composable
fun SwipeBackBox(enabled: () -> Boolean, onBack: () -> Unit, content: @Composable () -> Unit) {
    val isEnabled by rememberUpdatedState(enabled)
    val goBack by rememberUpdatedState(onBack)
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (!isEnabled() || down.position.x <= size.width * PagerDefaults.LeftEdgeZoneFraction) return@awaitEachGesture

                val velocity = VelocityTracker().apply { addPointerInputChange(down) }
                var claimed = false
                var goesBack = false
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    val drag = change.position - down.position
                    velocity.addPointerInputChange(change)
                    if (!change.pressed) {
                        // A cancelled gesture (taken by the system) arrives as an "up" already consumed.
                        val fast = velocity.calculateVelocity().x > FLING.toPx() && drag.x > size.width * MIN_FLING_FRACTION
                        goesBack = claimed && !change.isConsumed && (fast || drag.x > size.width * BACK_FRACTION)
                        if (claimed) change.consume()
                        break
                    }
                    if (!claimed) {
                        if (drag.getDistance() < viewConfiguration.touchSlop) continue
                        if (drag.x <= abs(drag.y)) return@awaitEachGesture
                        claimed = true
                    }
                    change.consume()
                    scope.launch { offset.snapTo(drag.x.coerceAtLeast(0f)) }
                }
                if (claimed) {
                    scope.launch {
                        offset.animateTo(if (goesBack) size.width.toFloat() else 0f, tween(SETTLE_MS))
                        if (goesBack) goBack()
                    }
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = offset.value }) { content() }
    }
}

/** How much of the screen a slow drag must cross. */
private const val BACK_FRACTION = 0.3f

/** A quick flick is enough after this much. */
private const val MIN_FLING_FRACTION = 0.1f
private val FLING = 300.dp
private const val SETTLE_MS = 150
