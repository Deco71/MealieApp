package com.decoapps.mealieapp.mobile.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.mealplan.EditorState
import com.decoapps.mealieapp.mobile.ui.mealplan.EntryEditorContent
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeFilter
import com.decoapps.mealieapp.shared.api.OrganizerKind
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Categories and tags beside the meal editor's recipe search. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "it-w411dp-h891dp-xxhdpi")
class EntryEditorFilterTest {

    @get:Rule
    val compose = createComposeRule()

    private val summer = buildJsonObject { put("id", "t1"); put("name", "Estate") }
    private val firsts = buildJsonObject { put("id", "c1"); put("name", "Primi") }
    private val filter = RecipeFilter().toggled(OrganizerKind.CATEGORY, firsts).toggled(OrganizerKind.TAG, summer)
    private var state by mutableStateOf(EditorState.forNew(LocalDate(2026, 12, 23)))

    private fun show(onOrganizers: (OrganizerKind) -> Unit = {}) = compose.setContent {
        AppTheme {
            Surface {
                Box {
                    EntryEditorContent(state, { null }, {}, {}, {}, {}, onFilter = { state = state.copy(filter = it) }, onOrganizers = onOrganizers)
                }
            }
        }
    }

    @Test
    fun `active filters are shown, and a tap takes one away`() {
        state = state.copy(filter = filter, results = List(4) { RecipeSummary("$it", "Pasta $it", "p$it", "Fredda, per l'estate.") })
        show()
        compose.onNodeWithText("Scala della ricetta").assertDoesNotExist()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/meal-editor-filters.png")
        compose.onNodeWithText("Estate").performClick()
        compose.onNodeWithText("Estate").assertDoesNotExist()
        assertEquals(filter.toggled(OrganizerKind.TAG, summer), state.filter)
    }

    @Test
    fun `the sheet offers categories and tags, not tools`() {
        var asked: OrganizerKind? = null
        show { asked = it }
        compose.onNodeWithContentDescription("Filtri").performClick()
        compose.onNodeWithText("Categorie").assertExists()
        compose.onNodeWithText("Tag").assertExists()
        compose.onNodeWithText("Utensili").assertDoesNotExist()
        compose.onNodeWithText("Strumenti").assertDoesNotExist()
        compose.onAllNodesWithText("Scegli")[1].performClick()
        assertEquals(OrganizerKind.TAG, asked)
    }

    @Test
    fun `says when no recipe matches`() {
        state = state.copy(filter = filter)
        show()
        compose.onNodeWithText("Nessuna ricetta corrisponde alla ricerca").assertExists()
    }
}
