package com.decoapps.mealieapp.mobile.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.mealplan.ShoppingListPickerDialog
import com.decoapps.mealieapp.shared.api.model.ShoppingListSummary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ShoppingListPickerTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the last of many lists can be reached and picked`() {
        var picked: String? = null
        compose.setContent {
            AppTheme {
                ShoppingListPickerDialog(List(25) { ShoppingListSummary(id = "$it", name = "List $it") }, false, { picked = it.id }, {})
            }
        }
        compose.onNodeWithText("List 24").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("24", picked)
    }
}
