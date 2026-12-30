package com.decoapps.mealieapp.wear.ui

import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Text
import com.decoapps.mealieapp.shared.api.model.ShoppingList
import com.decoapps.mealieapp.shared.api.model.ShoppingListItem
import com.decoapps.mealieapp.shared.api.model.ShoppingListLabel
import com.decoapps.mealieapp.shared.api.model.ShoppingListSummary
import com.decoapps.mealieapp.shared.shopping.ShoppingState
import com.decoapps.mealieapp.wear.theme.AppTheme
import com.decoapps.mealieapp.wear.ui.home.HomePage
import com.decoapps.mealieapp.wear.ui.home.HomeScreen
import com.decoapps.mealieapp.wear.ui.shopping.ShoppingContent
import com.decoapps.mealieapp.wear.ui.shopping.ShoppingListPicker
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException

/** The two pages of the watch app, swiped through the real window as on a watch. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33, 36], qualifiers = "it-w227dp-h227dp-small-notlong-round-watch-xhdpi-keyshidden-nonav")
class HomeTest {

    @get:Rule(order = 0)
    val watch = object : ExternalResource() {
        override fun before() {
            shadowOf(RuntimeEnvironment.getApplication().packageManager).setSystemFeature(PackageManager.FEATURE_WATCH, true)
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val dairy = ShoppingListLabel("d", "Latticini")
    private val fruit = ShoppingListLabel("f", "Frutta e verdura")
    private fun item(id: Int, text: String, label: ShoppingListLabel? = null, checked: Boolean = false) =
        ShoppingListItem("$id", "l", checked, id, display = text, label = label)

    private val lists = listOf(ShoppingListSummary("l", "Spesa della settimana"), ShoppingListSummary("m", "Mercato"))
    private var state by mutableStateOf(
        ShoppingState(
            lists,
            ShoppingList(
                "l", "Spesa della settimana",
                listOf(
                    item(0, "Sacchetti"), item(1, "1 l latte intero", dairy), item(2, "200 g parmigiano", dairy), item(3, "6 mele", fruit),
                    item(4, "1 kg patate a pasta gialla", fruit), item(5, "12 uova", dairy, checked = true), item(6, "Pane", checked = true),
                ),
            ),
            loaded = true,
        ),
    )

    @Composable
    private fun Shopping() = ShoppingContent(
        state,
        onCheck = { item, on -> state = state.copy(list = state.list!!.let { l -> l.copy(listItems = l.listItems.map { if (it.id == item.id) it.copy(checked = on) else it }) }) },
        onRefresh = {}, onPickList = {},
    )

    private var page: HomePage? = null
    private var exits = 0

    private fun show(start: HomePage) {
        compose.setContent {
            AppTheme {
                AppScaffold(timeText = {}) {
                    HomeScreen(start, { page = it }, { exits++ }) { page, _ ->
                        if (page == HomePage.MEAL_PLAN) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Piano") } else Shopping()
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun swipe(from: Float, to: Float, steps: Int) {
        val window = compose.activity.window.decorView
        val y = window.height / 2f
        val downAt = SystemClock.uptimeMillis()
        fun send(action: Int, x: Float, after: Long) = compose.runOnUiThread {
            val event = MotionEvent.obtain(downAt, downAt + after, action, window.width * x, y, 0)
            window.dispatchTouchEvent(event)
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, from, 0)
        for (i in 1..steps) send(MotionEvent.ACTION_MOVE, from + (to - from) * i / steps, 16L * i)
        send(MotionEvent.ACTION_UP, to, 16L * steps + 1)
        compose.waitForIdle()
    }

    @Test
    fun `swipes go from the plan to the list, back, and out of the app`() {
        show(HomePage.MEAL_PLAN)
        swipe(0.8f, 0.2f, steps = 12)
        assertEquals(HomePage.SHOPPING, page)
        for (steps in listOf(1, 12)) { // a flick with dropped frames, and a normal swipe
            if (page == HomePage.MEAL_PLAN) swipe(0.8f, 0.2f, steps = 12)
            swipe(0.2f, 0.8f, steps = 12)
            assertEquals(HomePage.MEAL_PLAN, page)
            val before = exits
            swipe(0.2f, 0.8f, steps)
            assertEquals("steps=$steps", before + 1, exits)
            // The app comes back later: the page must be in its place, not swiped away.
            compose.mainClock.advanceTimeBy(1_500)
            compose.waitForIdle()
            compose.onNodeWithText("Piano").assertIsDisplayed()
        }
    }

    @Test
    fun `it opens on the page it was left on`() {
        show(HomePage.SHOPPING)
        assertEquals(HomePage.SHOPPING, page)
        compose.onNodeWithText("Spesa della settimana").assertIsDisplayed()
    }

    @Test
    fun `a ticked item goes to the cart and the next one takes its place`() {
        show(HomePage.SHOPPING)
        compose.onAllNodes(hasScrollToIndexAction())[1].performScrollToIndex(5)
        compose.waitForIdle()
        compose.onNodeWithText("6 mele").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("1 kg patate a pasta gialla").assertIsDisplayed()
        compose.onNodeWithText("6 mele").assertIsNotDisplayed()
        assertEquals(3, state.list!!.listItems.count { it.checked })
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")

    @Test
    fun screenshots() {
        show(HomePage.SHOPPING)
        shot("watch-shopping-top")
        compose.onAllNodes(hasScrollToIndexAction())[1].performScrollToIndex(5)
        compose.waitForIdle()
        shot("watch-shopping-middle")
        repeat(6) {
            compose.onRoot().performTouchInput { swipeUp(durationMillis = 200) }
            compose.waitForIdle()
        }
        shot("watch-shopping-end")
    }

    @Test
    fun offline() {
        state = state.copy(error = IOException(), pending = 2, lists = lists.take(1))
        show(HomePage.SHOPPING)
        shot("watch-shopping-offline")
    }

    @Test
    fun picker() {
        compose.setContent { AppTheme { AppScaffold(timeText = {}) { ShoppingListPicker(state) {} } } }
        shot("watch-shopping-picker")
    }
}
