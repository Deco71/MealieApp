package com.decoapps.mealieapp.mobile.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.mealplan.EditorState
import com.decoapps.mealieapp.mobile.ui.mealplan.EntryEditorContent
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the meal editor asks about the time, depending on where it was opened. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31, 36], qualifiers = "it-w411dp-h891dp-xxhdpi")
class EntryEditorDatesTest {

    @get:Rule
    val compose = createComposeRule()

    private val monday = LocalDate(2026, 12, 21)
    private val wednesday = LocalDate(2026, 12, 23)
    private lateinit var state: EditorState

    private fun show(name: String, start: EditorState) {
        var current by mutableStateOf(start)
        state = start
        compose.setContent {
            AppTheme {
                Surface { Box { EntryEditorContent(current, { null }, { current = it(current); state = current }, {}, {}, {}) } }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/meal-editor-$name.png")
    }

    private fun isAbsent(vararg texts: String) = texts.forEach { compose.onNodeWithText(it).assertDoesNotExist() }

    @Test
    fun `from a day, only that day`() {
        show("day", EditorState.forNew(wednesday))
        compose.onNodeWithText("Giorno").assertExists()
        compose.onNodeWithText("Mercoledì 23 dicembre").assertExists()
        isAbsent("Giorni", "Tutta la settimana", "Aggiungi giorno", "Settimana")
    }

    @Test
    fun `from a week, only that week`() {
        show("week", EditorState.forNew(monday, wholeWeek = true))
        compose.onNodeWithText("Settimana").assertExists()
        isAbsent("Giorni", "Giorno", "Tutta la settimana", "Aggiungi giorno")
    }

    @Test
    fun `from the main button, a week or several days`() {
        show("any-time", EditorState.forAnyTime(wednesday, monday))
        compose.onNodeWithText("Tutta la settimana").assertIsOn()
        isAbsent("Giorni", "Aggiungi giorno")
        compose.onNodeWithContentDescription("Settimana successiva").performClick()
        compose.waitForIdle()
        assertEquals(listOf(LocalDate(2026, 12, 28)), state.startDates)

        compose.onNodeWithText("Tutta la settimana").performClick().assertIsOff()
        compose.onNodeWithText("Giorni").assertExists()
        compose.onNodeWithText("Aggiungi giorno").assertExists()
        isAbsent("Settimana")
        assertEquals(listOf(wednesday), state.startDates)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/meal-editor-any-days.png")
    }
}
