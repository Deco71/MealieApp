package com.decoapps.mealieapp.mobile.ui.profile

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.decoapps.mealieapp.mobile.data.toForm
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.mealplan.MealPlannerScreen
import com.decoapps.mealieapp.mobile.ui.mealplan.MealPlannerViewModel
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeListContent
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeListState
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.model.UserSelf
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The picture at the top of the tabs, its menu, the profile page and "About". */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class AccountMenuTest {

    @get:Rule
    val compose = createComposeRule()

    private val user = UserSelf("u1", username = "giulia", fullName = "Giulia Rossi", email = "giulia@example.com")
    private val opened = mutableListOf<String>()
    private var hasWatch by mutableStateOf(false)

    private fun show(content: @Composable () -> Unit) = compose.setContent { AppTheme { content() } }

    @Composable
    private fun Menu(user: UserSelf? = this.user) = AccountMenu(
        user, imageUrl = null, onProfile = { opened += "profile" }, onSettings = if (hasWatch) ({ opened += "settings" }) else null,
        onAbout = { opened += "about" }, onLogout = { opened += "logout" },
    )

    private fun openMenu() = compose.onNodeWithContentDescription("Account and app").performClick()

    /** Settings are all about the watch: they are there only for those who have one. */
    @Test
    fun `the menu has the user and the app, and settings only with a watch`() {
        val client = MealieClient("https://mealie.test", { "t" }, MockEngine { respondError(HttpStatusCode.NotFound) })
        val viewModel = MealPlannerViewModel(client, LocalDate(2026, 12, 21))
        show { MealPlannerScreen(viewModel, onOpenRecipe = {}, accountMenu = { Menu() }) }
        openMenu()
        compose.onNodeWithText("Giulia Rossi").assertIsDisplayed()
        compose.onNodeWithText("Disconnect").assertIsDisplayed()
        compose.onNodeWithText("Settings").assertDoesNotExist()

        // The watch is found while the menu is open.
        hasWatch = true
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/account-menu.png")
        listOf("Settings", "Profile", "About the app", "Disconnect").forEach {
            compose.onNodeWithText(it).performClick()
            openMenu()
        }
        assertEquals(listOf("settings", "profile", "about", "logout"), opened)
    }

    @Test
    fun `without an answer from the server the menu still works`() {
        show {
            RecipeListContent(
                state = RecipeListState(), snackbar = SnackbarHostState(), imageUrl = { null }, onQuery = {}, onSort = {},
                onRefresh = {}, onLoadMore = {}, onOpen = {}, onImport = {}, onCreate = {}, accountMenu = { Menu(user = null) },
            )
        }
        openMenu()
        compose.onNodeWithText("Disconnect").performClick()
        assertEquals(listOf("logout"), opened)
    }

    @Test
    fun `the profile can be saved once it is changed and complete`() {
        var state by mutableStateOf(ProfileState(user, user.toForm()))
        var saved = 0
        show {
            ProfileContent(state, null, SnackbarHostState(), onEdit = { state = state.copy(form = it) }, onPhoto = {}, onSave = { saved++ }, onRetry = {}, onBack = {})
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/profile.png")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("giulia").performTextReplacement("")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Username").performTextReplacement("giuly")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        assertEquals(1, saved)
        assertEquals("giuly", state.form.username)
    }

    @Test
    fun `about shows the versions, and does without the server's`() {
        var fails by mutableStateOf(false)
        show {
            if (fails) AboutDialog("https://mealie.test", { error("offline") }, onDismiss = {})
            else AboutDialog("https://mealie.test", { "v3.33.0" }, onDismiss = {})
        }
        compose.onNodeWithText("Mealie v3.33.0").assertIsDisplayed()
        captureScreenRoboImage("build/outputs/roborazzi/about.png")
        fails = true
        compose.onNodeWithText("https://mealie.test").assertIsDisplayed()
        compose.onNodeWithText("Mealie v3.33.0").assertDoesNotExist()
    }
}
