package com.decoapps.mealieapp.mobile.ui

import com.decoapps.mealieapp.shared.plan.buildPlanLayout
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.mealplan.DayActions
import com.decoapps.mealieapp.mobile.ui.mealplan.MealActions
import com.decoapps.mealieapp.mobile.ui.mealplan.MealPlannerContent
import com.decoapps.mealieapp.mobile.ui.mealplan.PlanDrop
import com.decoapps.mealieapp.mobile.ui.mealplan.MealPlannerState
import com.decoapps.mealieapp.mobile.ui.mealplan.ShoppingTarget
import com.decoapps.mealieapp.mobile.ui.setup.CertificateDialog
import com.decoapps.mealieapp.mobile.ui.setup.SetupContent
import com.decoapps.mealieapp.mobile.ui.setup.SetupState
import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import com.decoapps.mealieapp.shared.api.tls.CertificateInfo
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders screens with sample data, to look at the UI without a device.
 * Run with: ./gradlew :mobile:testDebugUnitTest -Proborazzi.record
 * Images go to mobile/build/outputs/roborazzi.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate(2026, 12, 21)
    private val end = LocalDate(2026, 12, 27)

    private fun recipe(id: String, name: String, description: String, servings: Double) =
        RecipeSummary(id = id, name = name, slug = id, description = description, recipeServings = servings)

    private val entries = listOf(
        MealPlanEntry(
            1, today, entryType = PlanEntryType.BREAKFAST,
            recipe = recipe("r1", "Pancake allo sciroppo d'acero", "Soffici e dorati, pronti in 20 minuti.", 4.0),
        ),
        MealPlanEntry(
            2, today, entryType = PlanEntryType.DINNER, recipeScale = 1.5,
            recipe = recipe("r2", "Lasagne alla bolognese", "La ricetta della domenica, con ragù cotto a lungo e besciamella.", 6.0),
        ),
        MealPlanEntry(3, today, entryType = PlanEntryType.SIDE, title = "Insalata dell'orto", text = "Con quello che c'è in frigo"),
        MealPlanEntry(
            4, LocalDate(2026, 12, 22), entryType = PlanEntryType.LUNCH,
            recipe = recipe("r3", "Risotto ai funghi porcini", "Cremoso, con porcini secchi e brodo vegetale.", 4.0),
        ),
        MealPlanEntry(
            5, today, endDate = end, entryType = PlanEntryType.SNACK,
            recipe = recipe("r4", "Biscotti con gocce di cioccolato", "Per la merenda di tutta la settimana.", 24.0),
        ),
    )

    private val actions = object : MealActions, DayActions {
        override fun open(entry: MealPlanEntry) = Unit
        override fun edit(entry: MealPlanEntry) = Unit
        override fun delete(entry: MealPlanEntry) = Unit
        override fun changeServings(entry: MealPlanEntry, up: Boolean) = Unit
        override fun replaceWithRandom(entry: MealPlanEntry) = Unit
        override fun place(entry: MealPlanEntry, drop: PlanDrop) = Unit
        override fun add(date: LocalDate, wholeWeek: Boolean) = Unit
        override fun addAnyTime() = Unit
        override fun random(date: LocalDate, endDate: LocalDate?, type: PlanEntryType) = Unit
        override fun toShoppingList(target: ShoppingTarget) = Unit
        override fun imageUrl(recipe: RecipeSummary): String? = null
    }

    private fun planner() = MealPlannerState(
        start = today, end = end, today = today,
        entries = entries, layout = buildPlanLayout(entries, today, end),
    )

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { AppTheme(darkTheme = dark) { content() } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Composable
    private fun Planner() = MealPlannerContent(
        state = planner(), actions = actions, snackbar = SnackbarHostState(),
        onShiftRange = {}, onSetRange = { _, _ -> }, onRefresh = {}, onLogout = {},
    )

    @Test fun plannerView() = shot("planner-view") { Planner() }

    /** A range that begins in the middle of a week, as in "the next seven days". */
    @Test fun plannerWeeks() = shot("planner-weeks") {
        val start = LocalDate(2026, 12, 25)
        val last = LocalDate(2026, 12, 31)
        val meals = listOf(
            MealPlanEntry(1, today, endDate = end, entryType = PlanEntryType.SNACK, title = "Pandoro"),
            MealPlanEntry(2, LocalDate(2026, 12, 28), endDate = LocalDate(2027, 1, 3), entryType = PlanEntryType.SIDE, title = "Lenticchie"),
        )
        MealPlannerContent(
            state = MealPlannerState(start, last, start, entries = meals, layout = buildPlanLayout(meals, start, last)),
            actions = actions, snackbar = SnackbarHostState(),
            onShiftRange = {}, onSetRange = { _, _ -> }, onRefresh = {}, onLogout = {},
        )
    }

    @Test fun plannerDayMenu() {
        compose.setContent { AppTheme { Planner() } }
        // The highest one below the title bar: the menu of the first block.
        compose.onAllNodesWithContentDescription("More options")[0].performClick()
        listOf("breakfast", "lunch", "dinner", "side", "snack", "drink", "dessert")
            .forEach { compose.onNodeWithText("Random $it").assertIsDisplayed() }
        compose.onNode(isPopup()).captureRoboImage("build/outputs/roborazzi/planner-menu.png")
    }

    @Test fun plannerViewDark() = shot("planner-view-dark", dark = true) { Planner() }

    @Test fun certificate() {
        val certificate = CertificateInfo(
            sha256 = (1..32).joinToString(":") { "%02X".format(it * 7) },
            subject = "CN=mealie.casa.lan,O=Casa",
            issuer = "CN=mealie.casa.lan,O=Casa",
            validFrom = Instant.parse("2026-01-10T00:00:00Z"),
            validUntil = Instant.parse("2036-01-08T00:00:00Z"),
        )
        compose.setContent {
            AppTheme {
                SetupContent(SetupState(url = "https://192.168.1.20"), canConnect = true, {}, {}, {})
                CertificateDialog(certificate, onTrust = {}, onDismiss = {})
            }
        }
        // The dialog is its own window: capture the whole screen.
        captureScreenRoboImage("build/outputs/roborazzi/setup-certificate.png")
    }

    @Test fun setup() = shot("setup") {
        SetupContent(SetupState(url = "mealie.casa.lan"), canConnect = true, {}, {}, {})
    }
}
