package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.project.model.ReferenceLayer
import com.vgl.draw.animation.core.project.model.ReferenceType
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The "Reference" sheet, the layer on the canvas and the photo picker (plan T-036, section 4; spec editor, KB-12). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorReferenceSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val photo = ReferenceLayer(ReferenceType.IMAGE, "jpg", frameCount = 1)
    private val uiState = mutableStateOf(state())
    private val changes = mutableListOf<Pair<Int, Boolean>>()
    private var removes = 0
    private var cancels = 0

    /** A red photo of the ratio 2:1 under an empty frame, or under the [ink] of one layer. */
    private fun state(
        reference: ReferenceLayer = photo,
        sheet: EditorSheet? = null,
        ink: Boolean = false,
    ): EditorUiState.Ready {
        val frame = sampleFrameContent()
        if (ink) frame.layers.last().bitmap = filled(1080, 1920, Color.BLUE)
        return readyState(project = sampleProject().copy(reference = reference), frame = frame, sheet = sheet)
            .copy(referenceImage = filled(200, 100, Color.RED))
    }

    private fun filled(width: Int, height: Int, argb: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(argb) }

    private fun show(state: EditorUiState.Ready) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize()) {
                    EditorScreen(
                        uiState = uiState.value,
                        snackbarHostState = remember { SnackbarHostState() },
                        onBack = {},
                        onRetry = {},
                        onToolClick = {},
                        onFrameClick = {},
                        onStroke = { _, _ -> },
                        onComingSoon = {},
                        sheetActions = EditorSheetActions(
                            onReferenceChange = { opacity, visible -> changes += opacity to visible },
                            onReferenceRemove = { removes++ },
                            onReferenceCancel = { cancels++ },
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    /** The color of the window at ([x], [y]) of the 1080 x 1920 canvas. */
    private fun canvasColor(x: Float, y: Float): Int {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val window = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(window))
        val at = composeRule.onNodeWithTag(EditorTestTags.CANVAS).fetchSemanticsNode().boundsInWindow
        return window.getPixel((at.left + x * at.width / 1080f).toInt(), (at.top + y * at.height / 1920f).toInt())
    }

    private fun assertColor(message: String, expected: Int, actual: Int) {
        val far = listOf<(Int) -> Int>(Color::red, Color::green, Color::blue)
            .maxOf { abs(it(expected) - it(actual)) }
        assertTrue("$message: expected ${Integer.toHexString(expected)}, was ${Integer.toHexString(actual)}", far <= 3)
    }

    @Test
    fun canvas_showsItFaint_underTheLayers_onlyWhereItIs() {
        show(state())
        assertColor("40 % red over white", Color.rgb(255, 153, 153), canvasColor(540f, 960f))
        assertColor("beside the photo", Color.WHITE, canvasColor(540f, 300f))

        uiState.value = state(photo.copy(opacityPercent = 100))
        assertColor("100 %", Color.RED, canvasColor(540f, 960f))
        uiState.value = state(photo.copy(visible = false))
        assertColor("switched off", Color.WHITE, canvasColor(540f, 960f))
        uiState.value = state(ink = true)
        assertColor("a layer over it", Color.BLUE, canvasColor(540f, 960f))
    }

    @Test
    fun sheet_controlsReport() {
        show(state(sheet = EditorSheet.REFERENCE))
        composeRule.onNodeWithText("Reference").assertIsDisplayed()
        composeRule.onNodeWithText("40%").assertIsDisplayed()
        composeRule.onNodeWithText("Trace over a photo or video. It is not exported.").assertIsDisplayed()
        composeRule.onNodeWithTag(EditorTestTags.REFERENCE_OPACITY)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(75f) }
        composeRule.onNodeWithTag(EditorTestTags.REFERENCE_SHOW).assertIsOn().performClick()
        assertEquals(listOf(75 to true, 40 to false), changes)
        composeRule.onNodeWithTag(EditorTestTags.REFERENCE_REMOVE).performClick()
        assertEquals(1, removes)
    }

    /** design/context/EditorScreen_reference_light.md: the button 48 dp high, 24 dp from the left edge. */
    @Test
    fun sheet_removeButton_atTheDesignsPlace() {
        show(state(sheet = EditorSheet.REFERENCE))
        val button = composeRule.onNodeWithTag(EditorTestTags.REFERENCE_REMOVE).fetchSemanticsNode()
        val sheet = composeRule.onNodeWithTag(EditorTestTags.SHEET).fetchSemanticsNode()
        with(composeRule.density) {
            assertEquals(48f, button.size.height.toDp().value, 0.5f)
            assertEquals(24f, button.positionInRoot.x.toDp().value, 0.5f)
            assertEquals(290f, sheet.size.height.toDp().value, 8f)
            assertTrue(button.size.width.toDp() >= 160.dp)
        }
    }

    @Test
    fun sheet_whileImporting_progressAndCancelOnly() {
        val importing = readyState(sheet = EditorSheet.REFERENCE).copy(referenceImport = ReferenceProgress())
        show(importing)
        composeRule.onNodeWithTag(EditorTestTags.REFERENCE_PROGRESS).assertTextEquals("Importing…")
        uiState.value = importing.copy(referenceImport = ReferenceProgress(34, 120))
        composeRule.onNodeWithTag(EditorTestTags.REFERENCE_PROGRESS).assertTextEquals("Importing… 34 / 120 frames")
        assertTrue(
            composeRule.onAllNodesWithTag(EditorTestTags.REFERENCE_REMOVE).fetchSemanticsNodes().isEmpty(),
        )
        composeRule.onNodeWithTag(EditorTestTags.REFERENCE_CANCEL).performClick()
        assertEquals(1, cancels)
    }

    @Test
    fun picker_isThePhotoPicker_forPhotosAndVideos_asksNoPermission() {
        lateinit var pick: () -> Unit
        composeRule.setContent { pick = rememberReferencePicker(onPicked = {}, onUnavailable = {}) }
        composeRule.runOnIdle { pick() }
        val started = shadowOf(composeRule.activity).nextStartedActivityForResult
        assertNotNull("a picker was started", started)
        assertEquals(MediaStore.ACTION_PICK_IMAGES, started.intent.action)
        assertEquals("photos and videos: no single type", null, started.intent.type)
        assertEquals(null, shadowOf(composeRule.activity).lastRequestedPermission)
    }

    @Test
    fun picker_holdsAdsAroundIt_alsoWhenNoneOpens() {
        val order = mutableListOf<String>()
        val registry = SoundResultRegistry(order)
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry: ActivityResultRegistry = registry
        }
        lateinit var pick: () -> Unit
        composeRule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                pick = rememberReferencePicker(
                    onPicked = { order += "picked:$it" },
                    onUnavailable = { order += "unavailable" },
                    onBeforeLeaving = { order += "hold" },
                    onBack = { order += "release" },
                )
            }
        }
        registry.answer = SoundResultRegistry.Answer.Now(Uri.parse("content://t/1"))
        composeRule.runOnIdle { pick() }
        assertEquals(listOf("hold", "launch", "release", "picked:content://t/1"), order)
        order.clear()
        registry.answer = SoundResultRegistry.Answer.Fail
        composeRule.runOnIdle { pick() }
        assertEquals(listOf("hold", "launch", "release", "unavailable"), order)
    }
}
