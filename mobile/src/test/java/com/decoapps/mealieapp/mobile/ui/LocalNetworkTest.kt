package com.decoapps.mealieapp.mobile.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.common.LocalNetworkGate
import com.decoapps.mealieapp.mobile.ui.common.LocalNetworkHint
import com.decoapps.mealieapp.mobile.ui.common.UiMessage
import com.decoapps.mealieapp.mobile.ui.common.mayBeLocalNetwork
import com.decoapps.mealieapp.mobile.ui.common.missesLocalNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Robolectric has no Android 17 yet: the rule is tested alone, and the question with Android's answer played by the test. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalNetworkTest {

    @get:Rule
    val compose = createComposeRule()

    private val requests = mutableListOf<Any?>()
    private var answerLast: (granted: Boolean) -> Unit = {}

    private val android = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                requests += input
                answerLast = { granted -> dispatchResult(requestCode, granted) }
            }
        }
    }

    private var asked = 0

    private var toAsk by mutableStateOf(false)

    private fun open(ask: Boolean) {
        toAsk = ask
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides android) {
                LocalNetworkGate(ask = toAsk, onAsked = { asked++; toAsk = false }) { Text("The app") }
            }
        }
    }

    @Test
    fun `the permission exists from Android 17 on`() {
        assertFalse(missesLocalNetwork(sdk = 35, granted = false))
        assertFalse(missesLocalNetwork(sdk = 36, granted = false))
        assertTrue(missesLocalNetwork(sdk = 37, granted = false))
        assertFalse(missesLocalNetwork(sdk = 37, granted = true))
    }

    @Test
    fun `when it is missing the app asks once, and opens also after a no`() {
        open(ask = true)
        compose.waitForIdle()
        assertEquals(listOf<Any?>(Manifest.permission.ACCESS_LOCAL_NETWORK), requests)
        compose.onNodeWithText("The app").assertDoesNotExist()
        compose.runOnIdle { answerLast(false) }
        compose.onNodeWithText("The app").assertIsDisplayed()
        assertEquals(1, requests.size)
        assertEquals(1, asked)
    }

    @Test
    fun `when nothing is missing the app opens without asking`() {
        open(ask = false)
        compose.onNodeWithText("The app").assertIsDisplayed()
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `the hint goes with connection errors only and opens the app's settings`() {
        assertTrue(UiMessage(R.string.error_timeout).mayBeLocalNetwork())
        assertFalse(UiMessage(R.string.error_unauthorized).mayBeLocalNetwork())
        compose.setContent { AppTheme { LocalNetworkHint() } }
        compose.onNodeWithText("Open app settings").performClick()
        val intent: Intent = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
    }
}
