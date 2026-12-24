package com.decoapps.mealieapp.wear.ui.common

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
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Swipe right anywhere to go back, for the first page of a pager.
 *
 * On that page Wear's pager leaves only the left 15% of the screen to "swipe to
 * go back" and takes every other swipe, even one to the right that has no page
 * to show. And from the edge, up to Wear OS 5.1, a slow swipe must cross half of
 * the screen. Here any drag that starts towards the right while [enabled] is
 * taken before the pager and the library see it, edge included. Drags in any
 * other direction go to the content as usual.
 *
 * On Wear OS 6 the window also looks for swipes to the right and takes them
 * from the app halfway when a move is long enough, as in a quick flick: which
 * of the two won was a matter of luck. It leaves alone what says it can scroll
 * that way, so this says so.
 */
@Composable
fun SwipeBackBox(enabled: () -> Boolean, onBack: () -> Unit, content: @Composable () -> Unit) {
    val isEnabled by rememberUpdatedState(enabled)
    val goBack by rememberUpdatedState(onBack)
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    Box(
        Modifier.fillMaxSize().semantics { horizontalScrollAxisRange = CAN_SCROLL_LEFT }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (!isEnabled()) return@awaitEachGesture

                val velocity = VelocityTracker().apply { addPointerInputChange(down) }
                var claimed = false
                var goesBack = false
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    val drag = change.position - down.position
                    velocity.addPointerInputChange(change)
                    if (!claimed && drag.getDistance() >= viewConfiguration.touchSlop) {
                        // A thumb moves in an arc: well slanted drags count too.
                        if (drag.x <= abs(drag.y) * MIN_SLOPE) return@awaitEachGesture
                        claimed = true
                    }
                    if (!change.pressed) {
                        // A cancelled gesture (taken by the system) arrives as an "up" already consumed.
                        // When frames are dropped a flick may come with hardly any move in between,
                        // too few to track its speed: its average speed is known anyway.
                        val seconds = (change.uptimeMillis - down.uptimeMillis).coerceAtLeast(1) / 1000f
                        val speed = maxOf(velocity.calculateVelocity().x, drag.x / seconds)
                        val fast = speed > FLING.toPx() && drag.x > size.width * MIN_FLING_FRACTION
                        goesBack = claimed && !change.isConsumed && (fast || drag.x > size.width * BACK_FRACTION)
                        if (claimed) change.consume()
                        break
                    }
                    if (!claimed) continue
                    change.consume()
                    scope.launch { offset.snapTo(drag.x.coerceAtLeast(0f)) }
                }
                if (claimed) {
                    scope.launch {
                        offset.animateTo(if (goesBack) size.width.toFloat() else 0f, tween(SETTLE_MS))
                        if (goesBack) {
                            goBack()
                            // When this stays (the app went to the background), it must be in place on return;
                            // when it does not, this is cancelled with it.
                            delay(RETURN_MS)
                            offset.snapTo(0f)
                        }
                    }
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = offset.value }) { content() }
    }
}

/** Any position but the first: "there is something to the left". */
private val CAN_SCROLL_LEFT = ScrollAxisRange(value = { 1f }, maxValue = { 1f })

/** How much of the screen a slow drag must cross. */
private const val BACK_FRACTION = 0.25f

/** Horizontal movement needed for each unit of vertical movement (about 55° from the horizontal). */
private const val MIN_SLOPE = 0.7f

/** A quick flick is enough after this much. */
private const val MIN_FLING_FRACTION = 0.1f
private val FLING = 300.dp
private const val SETTLE_MS = 150

/** Longer than the animation that takes the screen away. */
private const val RETURN_MS = 1000L
