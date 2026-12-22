package com.decoapps.mealieapp.mobile.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.mealplan.EditorState
import com.decoapps.mealieapp.mobile.ui.mealplan.EntryEditorContent
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The meal editor in the height an open keyboard leaves it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "it-w411dp-h891dp-xxhdpi")
class EntryEditorKeyboardTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the search field and the results stay visible above the keyboard`() {
        val state = EditorState(dates = listOf(LocalDate(2026, 12, 22)), type = PlanEntryType.DINNER, wholeWeek = false).copy(
            query = "lasagne",
            results = List(6) { RecipeSummary("$it", "Lasagne $it", "l$it", "Della domenica.") },
        )
        var height by mutableStateOf<Dp>(800.dp)
        compose.setContent {
            AppTheme(darkTheme = true) {
                Surface { Box(Modifier.height(height)) { EntryEditorContent(state, { null }, {}, {}, {}, {}) } }
            }
        }
        val field = compose.onNode(hasSetTextAction() and hasText("lasagne"))
        field.performScrollTo().performClick()
        height = 430.dp // the keyboard opens
        compose.waitForIdle()

        field.assertIsDisplayed().assertHeightIsAtLeast(56.dp)
        compose.onNodeWithText("Lasagne 0").assertIsDisplayed()
        compose.onNodeWithText("Lasagne 1").assertIsDisplayed()
        compose.onNodeWithText("Crea").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/meal-editor-keyboard.png")
    }
}
