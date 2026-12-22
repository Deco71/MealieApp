package com.decoapps.mealieapp.wear.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.decoapps.mealieapp.wear.ui.recipe.TwoLevelPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w227dp-h227dp-small-notlong-round-watch-xhdpi-keyshidden-nonav")
class TwoLevelPagePerformanceTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a push past the end does not recompose the page on every frame`() {
        var compositions = 0
        var maxPull = 0f
        compose.setContent {
            val main = rememberLazyListState()
            val below = rememberLazyListState()
            TwoLevelPage(
                mainState = main,
                belowState = below,
                isCurrentPage = { true },
                main = { pull ->
                    SideEffect { compositions++ }
                    LazyColumn(Modifier.fillMaxSize().graphicsLayer { maxPull = maxOf(maxPull, pull()) }, main) {}
                },
                below = { _ -> LazyColumn(Modifier.fillMaxSize(), below) {} },
            )
        }
        compose.waitForIdle()
        val before = compositions
        // Below the threshold: only the hint has to follow the finger.
        compose.onRoot().performTouchInput { down(center) }
        repeat(15) {
            compose.onRoot().performTouchInput { moveBy(Offset(0f, -6f)) }
            compose.waitForIdle()
        }
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertTrue("the push was not seen", maxPull > 0.1f)
        assertEquals("extra compositions of the page", 0, compositions - before)
    }
}
