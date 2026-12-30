package com.decoapps.mealieapp.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.decoapps.mealieapp.mobile.data.SettingsStore
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.settings.SettingsContent
import com.decoapps.mealieapp.shared.settings.WatchSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Hybrid mode in the settings: the token goes to the watch only after a yes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class WatchDirectAccessTest {

    @get:Rule
    val compose = createComposeRule()

    private val changes = mutableListOf<Boolean>()

    private fun show(watch: WatchSettings, plainHttp: Boolean = false) = compose.setContent {
        AppTheme { Content(watch, plainHttp) }
    }

    @Composable
    private fun Content(watch: WatchSettings, plainHttp: Boolean) =
        SettingsContent(watch, onBack = {}, onWatchStepImages = {}, onWatchDirectAccess = { changes += it }, plainHttp = plainHttp)

    private val option get() = compose.onNodeWithText("Direct access to the server")

    @Test
    fun `turning it on is asked first`() {
        show(WatchSettings())
        option.performClick()
        assertEquals(emptyList<Boolean>(), changes)
        compose.onNodeWithText("Your server uses HTTP", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<Boolean>(), changes)

        option.performClick()
        compose.onNodeWithText("Turn on").performClick()
        assertEquals(listOf(true), changes)
    }

    @Test
    fun `plain HTTP gets a warning of its own`() {
        show(WatchSettings(), plainHttp = true)
        option.performClick()
        compose.onNodeWithText("Your server uses HTTP", substring = true).assertExists()
    }

    @Test
    fun `turning it off is done at once`() {
        show(WatchSettings(directAccess = "id"))
        option.performClick()
        assertEquals(listOf(false), changes)
    }

    @Test
    fun `every yes is a new consent`() = runBlocking {
        val store = SettingsStore(RuntimeEnvironment.getApplication())
        store.setWatchDirectAccess(true)
        val first = store.watch.first().directAccess
        assertNotNull(first)
        store.setWatchDirectAccess(false)
        assertNull(store.watch.first().directAccess)
        store.setWatchDirectAccess(true)
        assertNotEquals(first, store.watch.first().directAccess)
    }
}
