package com.decoapps.mealieapp.wear.ui.recipe

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onPreRotaryScrollEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.hierarchicalFocusGroup
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first

/**
 * A page with a second level under it, like a drawer: [main] on top, [below]
 * reached by pushing past the end of [main] (finger or crown), and back by
 * pushing past the top of [below].
 *
 * Reading to the end never opens it by itself: the push has to start once the
 * end is already reached and go on for a margin ([EdgePull]). [main] and
 * [below] get how far the push is (0..1), to animate their hints: read it while
 * drawing, not while composing, or the page recomposes on every frame.
 *
 * [below] is composed only once the page [isSettled]: a sideways swipe then has
 * one list to build instead of two.
 */
@Composable
fun TwoLevelPage(
    mainState: ScrollableState,
    belowState: ScrollableState,
    isCurrentPage: () -> Boolean,
    isSettled: () -> Boolean = isCurrentPage,
    initiallyOpen: Boolean = false,
    main: @Composable (pull: () -> Float) -> Unit,
    below: @Composable (pull: () -> Float) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(initiallyOpen) }
    val position = remember { Animatable(if (initiallyOpen) 1f else 0f) }
    val scope = rememberCoroutineScope()
    var height by remember { mutableFloatStateOf(1f) }
    val threshold = with(LocalDensity.current) { 56.dp.toPx() }

    LaunchedEffect(open) { position.animateTo(if (open) 1f else 0f, tween(300)) }
    // Leaving the page closes the drawer: the next visit starts on the step.
    val current by rememberUpdatedState(isCurrentPage)
    LaunchedEffect(Unit) { snapshotFlow { current() }.collect { if (!it) open = false } }

    var belowReady by remember { mutableStateOf(open) }
    val settled by rememberUpdatedState(isSettled)
    LaunchedEffect(Unit) {
        snapshotFlow { settled() }.first { it }
        belowReady = true
    }

    val down = remember(threshold) {
        EdgePull(threshold, forward = true, atEdge = { !mainState.canScrollForward }) { scope.launch { open = true } }
    }
    val up = remember(threshold) {
        EdgePull(threshold, forward = false, atEdge = { !belowState.canScrollBackward }) { scope.launch { open = false } }
    }
    val downPull = remember(down) { { down.progress } }
    val upPull = remember(up) { { up.progress } }
    val nudge = with(LocalDensity.current) { 20.dp.toPx() }

    Box(Modifier.fillMaxSize().onSizeChanged { height = it.height.toFloat() }) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = -position.value * height - down.progress * nudge }
                .hierarchicalFocusGroup(active = !open)
                .then(down.modifier),
        ) { main(downPull) }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = (1 - position.value) * height + up.progress * nudge }
                .hierarchicalFocusGroup(active = open)
                .then(up.modifier),
        ) { if (belowReady) below(upPull) }
    }
}

/**
 * Detects a push past one edge of a scrolling list: a drag that starts with the
 * list already at that edge and goes on for [threshold], or a crown turn that
 * starts after a pause at the edge and goes on for 1.5 × [threshold]. Flings
 * and the drag or turn that brought the list to the edge never count.
 */
class EdgePull(
    private val threshold: Float,
    /** true: past the end (scrolling down); false: past the top. */
    private val forward: Boolean,
    private val atEdge: () -> Boolean,
    private val onPulled: () -> Unit,
) {
    /** How far the current push is, 0..1. */
    var progress by mutableFloatStateOf(0f)
        private set

    private var pulled = 0f
    private var startedAtEdge = false

    private var rotaryPulled = 0f
    private var lastRotary = Long.MIN_VALUE / 2
    private var armed = false

    /** Scroll delta in the pull direction (positive = towards the other level). */
    private fun towards(dy: Float) = if (forward) -dy else dy

    private fun update(amount: Float) {
        progress = (amount / threshold).coerceIn(0f, 1f)
    }

    private fun reset() {
        pulled = 0f
        rotaryPulled = 0f
        progress = 0f
    }

    private val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            // Dragging back first gives back the pull, before the list scrolls.
            if (pulled <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
            val d = towards(available.y)
            if (d >= 0) return Offset.Zero
            val taken = min(-d, pulled)
            pulled -= taken
            update(pulled)
            return Offset(0f, if (forward) taken else -taken)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || !startedAtEdge) return Offset.Zero
            val d = towards(available.y)
            if (d <= 0) return Offset.Zero
            pulled += d
            update(pulled)
            return Offset(0f, available.y)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            val done = pulled >= threshold
            val hadPull = pulled > 0
            reset()
            startedAtEdge = false
            if (done) onPulled()
            // A finished push must not fling the list as well.
            return if (hadPull) available else Velocity.Zero
        }
    }

    val modifier: Modifier = Modifier
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                startedAtEdge = atEdge()
            }
        }
        .nestedScroll(connection)
        .onPreRotaryScrollEvent { event ->
            val now = event.uptimeMillis
            val gap = now - lastRotary
            lastRotary = now
            val d = if (forward) event.verticalScrollPixels else -event.verticalScrollPixels
            if (!atEdge()) {
                // Still reading: whatever turn follows must first stop at the edge.
                armed = false
                rotaryPulled = 0f
                update(0f)
                return@onPreRotaryScrollEvent false
            }
            // At the edge, only a new turn (after a pause) can push past it: the
            // turn that scrolled here keeps going for a moment and must not count.
            if (gap >= ROTARY_PAUSE_MS) {
                armed = true
                rotaryPulled = 0f
            }
            if (!armed) return@onPreRotaryScrollEvent false
            rotaryPulled = max(0f, rotaryPulled + d)
            update(rotaryPulled / ROTARY_FACTOR)
            if (rotaryPulled >= threshold * ROTARY_FACTOR) {
                reset()
                armed = false
                onPulled()
            }
            d > 0 || rotaryPulled > 0
        }

    private companion object {
        /** The crown needs a longer turn than a finger drag. */
        const val ROTARY_FACTOR = 1.5f
        /** A pause this long at the edge starts a new turn. */
        const val ROTARY_PAUSE_MS = 300L
    }
}
