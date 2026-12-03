package com.vgl.draw.animation.core.ads

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** [rememberPrivacyOptions]: the action that opens the privacy options form again, only where it is required. */
@RunWith(AndroidJUnit4::class)
class PrivacyOptionsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun notRequired_null_thenRequired_opensForm() {
        val required = MutableStateFlow(false)
        var opens = 0
        var action: (() -> Unit)? = {}
        composeRule.setContent { action = rememberPrivacyOptions(required) { opens++ } }
        composeRule.waitForIdle()
        assertNull(action)

        required.value = true
        composeRule.waitForIdle()
        assertNotNull(action)
        composeRule.runOnUiThread { action!!.invoke() }
        assertEquals(1, opens)

        // Back to not required (consent region changed): no action again.
        required.value = false
        composeRule.waitForIdle()
        assertNull(action)
        assertEquals(1, opens)
    }

    @Test
    fun noController_null() {
        var action: (() -> Unit)? = {}
        var control: (() -> Unit)? = null
        composeRule.setContent {
            action = rememberPrivacyOptions()
            // Control: the same composition gives an action when the form is required.
            control = rememberPrivacyOptions(MutableStateFlow(true)) {}
        }
        composeRule.waitForIdle()
        assertNull(action)
        assertNotNull(control)
    }
}
