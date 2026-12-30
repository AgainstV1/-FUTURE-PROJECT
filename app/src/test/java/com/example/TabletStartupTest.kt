package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.KelvinPrefsState
import com.example.data.model.KelvinDestination
import com.example.data.remote.HfModelSummary
import com.example.data.remote.NetworkModule
import com.example.data.sync.currentFirebaseEmailOrNull
import com.example.data.sync.currentFirebaseUserOrNull
import com.example.data.sync.isFirebaseInitialized
import com.example.ui.KelvinAppContainer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-land-xhdpi")
class TabletStartupTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `firebase guards stay safe without google-services json`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(isFirebaseInitialized(context))
        assertNull(currentFirebaseUserOrNull(context))
        assertNull(currentFirebaseEmailOrNull(context))

        val container = KelvinAppContainer(context)
        val pushResult = container.cloudSyncRepository.pushSnapshot(KelvinPrefsState())
        val pullResult = container.cloudSyncRepository.pullSnapshot()
        assertTrue(pushResult.isFailure)
        assertTrue(pullResult.isFailure)
    }

    @Test
    fun `tablet layout renders and navigates through all destinations`() {
        composeRule.waitForIdle()
        // Expanded tablet shows persistent sidebar and device adaptation button
        composeRule.onNodeWithTag("device_adaptation_button").performClick()
        composeRule.waitForIdle()

        KelvinDestination.entries.forEach { dest ->
            composeRule.onNodeWithTag("nav_${dest.route}")
                .performScrollTo()
                .performClick()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun `huggingface moshi adapter handles gated boolean and string`() {
        val adapter = NetworkModule.moshi.adapter(HfModelSummary::class.java)
        val boolGated = adapter.fromJson("""{"id":"org/model-a","gated":false,"siblings":[{"rfilename":"model-Q4_K_M.gguf","size":1024}]}""")
        val strGated = adapter.fromJson("""{"id":"org/model-b","gated":"auto","siblings":[]}""")
        assertEquals(false, boolGated?.isGatedRepo)
        assertEquals(true, strGated?.isGatedRepo)
    }
}
