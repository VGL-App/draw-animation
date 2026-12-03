package com.vgl.draw.animation.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The stateless Settings screen (spec settings, KB-1 to KB-4, KB-7 to KB-9), with a fake bottom bar. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val calls = mutableListOf<String>()

    private fun ready(
        frameRate: Int = 12,
        aspectRatio: String = "9:16",
        stylusPressure: Boolean = true,
        picker: SettingsPicker? = null,
        backup: BackupRow = BackupRow.AVAILABLE,
    ) = SettingsUiState.Ready(frameRate, aspectRatio, stylusPressure, picker, backup)

    private fun show(
        state: SettingsUiState = ready(),
        adPrivacy: Boolean = true,
        fontScale: Float = 1f,
        bottomBar: @Composable (@Composable (PaddingValues) -> Unit) -> Unit = fakeBottomBar(),
        scrollState: (@Composable () -> ScrollState)? = null,
        stateHolder: MutableState<SettingsUiState>? = null,
    ) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                AppTheme(darkTheme = false) {
                    Screen(
                        stateHolder?.value ?: state,
                        adPrivacy,
                        bottomBar,
                        scrollState?.invoke() ?: rememberScrollState(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Composable
    private fun Screen(
        state: SettingsUiState,
        adPrivacy: Boolean,
        bottomBar: @Composable (@Composable (PaddingValues) -> Unit) -> Unit,
        scrollState: ScrollState,
    ) {
        SettingsScreen(
            uiState = state,
            versionName = "1.0.0",
            snackbarHostState = remember { SnackbarHostState() },
            onBack = { calls += "back" },
            onFrameRateClick = { calls += "frameRate" },
            onCanvasClick = { calls += "canvas" },
            onStylusPressureChange = { calls += "stylus=$it" },
            onBackupClick = { calls += "backup" },
            onRestoreClick = { calls += "restore" },
            onAdPrivacyClick = if (adPrivacy) ({ calls += "adPrivacy" }) else null,
            onPrivacyPolicyClick = { calls += "policy" },
            onRateClick = { calls += "rate" },
            onFrameRateSelected = { calls += "frameRate=$it" },
            onAspectRatioSelected = { calls += "aspectRatio=$it" },
            onPickerDismiss = { calls += "dismiss" },
            bottomBar = bottomBar,
            scrollState = scrollState,
        )
    }

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun node(tag: String): SemanticsNode = composeRule.onNodeWithTag(tag).fetchSemanticsNode()

    /** For a node merged into its row, such as the backup progress indicator. */
    private fun existsUnmerged(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** The texts of the row [tag], in order. */
    private fun rowTexts(tag: String): List<String> =
        node(tag).config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    /** Where the icon of the backup row is drawn: 24 dp, 16 dp from the row's start, centred in its height. */
    private fun backupIconArea(): Rect {
        val row = node(SettingsTestTags.BACKUP).boundsInWindow
        val left = row.left + px(16.dp)
        val top = row.top + (row.height - px(24.dp)) / 2f
        return Rect(left, top, left + px(24.dp), top + px(24.dp))
    }

    private fun px(dp: Dp): Float = dp.value * composeRule.activity.resources.displayMetrics.density

    /** Top and bottom in the root, not clipped by the scrolling column (boundsInWindow is). */
    private fun topOf(node: SemanticsNode): Float = node.positionInRoot.y

    private fun bottomOf(node: SemanticsNode): Float = node.positionInRoot.y + node.size.height

    @Test
    fun rows_inDesignOrder() {
        show()
        val headers = listOf("Drawing", "Your projects", "About")
        headers.forEach { text ->
            val header = composeRule.onNodeWithText(text).fetchSemanticsNode()
            assertTrue("$text is a heading", header.config.contains(SemanticsProperties.Heading))
        }
        val order = listOf(
            "Drawing" to null,
            SettingsTestTags.FRAME_RATE to listOf("Default frame rate", "12 fps"),
            SettingsTestTags.CANVAS to listOf("Default canvas", "9:16"),
            SettingsTestTags.STYLUS to listOf("Stylus pressure", "On"),
            "Your projects" to null,
            SettingsTestTags.BACKUP to listOf("Back up all projects", "To a file"),
            SettingsTestTags.RESTORE to listOf("Restore from a file"),
            SettingsTestTags.AUTOSAVE to listOf("Autosave", "Every 30 s"),
            "About" to null,
            SettingsTestTags.AD_PRIVACY to listOf("Ad privacy choices"),
            SettingsTestTags.PRIVACY_POLICY to listOf("Privacy policy"),
            SettingsTestTags.RATE to listOf("Rate Frameloop"),
            SettingsTestTags.VERSION to listOf("Version", "1.0.0"),
        )
        val tops = order.map { (key, texts) ->
            if (texts == null) {
                topOf(composeRule.onNodeWithText(key).fetchSemanticsNode())
            } else {
                val row = node(key)
                val rowTexts = row.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                assertEquals(key, texts, rowTexts)
                topOf(row)
            }
        }
        assertEquals(13, tops.size)
        tops.zipWithNext().forEachIndexed { i, (a, b) ->
            assertTrue(
                "${order[i + 1].first} below ${order[i].first}",
                b > a,
            )
        }
        composeRule.onNodeWithText("Settings").assertExists()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun tappableRows_atLeast48dp() {
        show()
        val tappable = listOf(
            SettingsTestTags.BACK,
            SettingsTestTags.FRAME_RATE,
            SettingsTestTags.CANVAS,
            SettingsTestTags.STYLUS,
            SettingsTestTags.BACKUP,
            SettingsTestTags.RESTORE,
            SettingsTestTags.AD_PRIVACY,
            SettingsTestTags.PRIVACY_POLICY,
            SettingsTestTags.RATE,
        )
        tappable.forEach { tag ->
            val size = node(tag).size
            assertTrue("$tag height ${size.height}", size.height >= px(48.dp) - 1f)
            assertTrue("$tag width ${size.width}", size.width >= px(48.dp) - 1f)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun small_lastRowAboveBar() {
        show()
        composeRule.onNodeWithTag(SettingsTestTags.VERSION).performScrollTo()
        composeRule.waitForIdle()
        val version = node(SettingsTestTags.VERSION)
        val barTop = node(FAKE_BOTTOM_BAR_TAG).boundsInWindow.top
        assertTrue("Version bottom ${bottomOf(version)} above bar $barTop", bottomOf(version) <= barTop + 1f)
        val content = node(SettingsTestTags.CONTENT)
        assertTrue("Version inside the scrolling area", topOf(version) >= topOf(content) - 1f)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun small_largeText_nothingCut() {
        show(fontScale = 2f)
        val rows = listOf(
            SettingsTestTags.FRAME_RATE,
            SettingsTestTags.CANVAS,
            SettingsTestTags.STYLUS,
            SettingsTestTags.BACKUP,
            SettingsTestTags.RESTORE,
            SettingsTestTags.AUTOSAVE,
            SettingsTestTags.AD_PRIVACY,
            SettingsTestTags.PRIVACY_POLICY,
            SettingsTestTags.RATE,
            SettingsTestTags.VERSION,
        )
        rows.forEach { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo()
            composeRule.waitForIdle()
            val row = node(tag)
            val content = node(SettingsTestTags.CONTENT)
            assertTrue("$tag top in the scrolling area", topOf(row) >= topOf(content) - 1f)
            assertTrue("$tag bottom in the scrolling area", bottomOf(row) <= bottomOf(content) + 1f)
            val texts = composeRule.onAllNodes(
                hasAnyAncestor(hasTestTag(tag)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
            assertTrue("$tag has texts", texts.isNotEmpty())
            texts.forEach { text ->
                val layout = layoutOf(text)
                val name = layout.layoutInput.text.text
                for (line in 0 until layout.lineCount) {
                    assertFalse("$name line $line cut", layout.isLineEllipsized(line))
                    assertTrue("$name line $line fits", layout.getLineRight(line) <= text.size.width + 1f)
                }
                assertTrue("$name height fits", layout.size.height <= text.size.height + 1)
                assertTrue("$name inside $tag", topOf(text) >= topOf(row) - 1f && bottomOf(text) <= bottomOf(row) + 1f)
                if (name == "Version") assertEquals("Version on one line", 1, layout.lineCount)
            }
        }
    }

    @Test
    fun frameRatePicker_listsChoices_marksCurrent() {
        val state = mutableStateOf<SettingsUiState>(ready(frameRate = 15))
        show(stateHolder = state)
        // Control: no picker before it is opened.
        assertFalse(exists(SettingsTestTags.PICKER))

        state.value = ready(frameRate = 15, picker = SettingsPicker.FRAME_RATE)
        composeRule.waitForIdle()
        assertTrue(exists(SettingsTestTags.PICKER))
        val values = listOf(6, 8, 12, 15, 24, 30)
        val tops = values.map { value ->
            val option = composeRule.onNodeWithTag(SettingsTestTags.option("$value"))
            option.assert(hasText("$value fps"))
            if (value == 15) option.assertIsSelected() else option.assertIsNotSelected()
            topOf(option.fetchSemanticsNode())
        }
        assertEquals(tops.sorted(), tops)
        composeRule.onNodeWithTag(SettingsTestTags.option("24")).performClick()
        assertTrue(calls.contains("frameRate=24"))
    }

    @Test
    fun canvasPicker_listsChoices_marksCurrent() {
        show(ready(aspectRatio = "9:16", picker = SettingsPicker.CANVAS))
        val values = listOf("16:9", "9:16", "1:1")
        val tops = values.map { value ->
            val option = composeRule.onNodeWithTag(SettingsTestTags.option(value))
            option.assert(hasText(value))
            if (value == "9:16") option.assertIsSelected() else option.assertIsNotSelected()
            topOf(option.fetchSemanticsNode())
        }
        assertEquals(tops.sorted(), tops)
        assertFalse(exists(SettingsTestTags.option("12")))
        composeRule.onNodeWithTag(SettingsTestTags.option("16:9")).performClick()
        assertTrue(calls.contains("aspectRatio=16:9"))
        composeRule.onNodeWithTag(SettingsTestTags.PICKER_CANCEL).performClick()
        assertTrue(calls.contains("dismiss"))
    }

    @Test
    fun stylusRow_isSwitch() {
        val state = mutableStateOf<SettingsUiState>(ready(stylusPressure = true))
        show(stateHolder = state)
        val on = node(SettingsTestTags.STYLUS)
        assertEquals(Role.Switch, on.config.getOrNull(SemanticsProperties.Role))
        assertEquals(ToggleableState.On, on.config.getOrNull(SemanticsProperties.ToggleableState))
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).performClick()
        assertEquals(listOf("stylus=false"), calls)

        state.value = ready(stylusPressure = false)
        composeRule.waitForIdle()
        val off = node(SettingsTestTags.STYLUS)
        assertEquals(ToggleableState.Off, off.config.getOrNull(SemanticsProperties.ToggleableState))
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("Off"))
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).performClick()
        assertEquals(listOf("stylus=false", "stylus=true"), calls)
    }

    @Test
    fun adPrivacyRow_onlyWhenAvailable() {
        val available = mutableStateOf(false)
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                Screen(ready(), available.value, fakeBottomBar(), rememberScrollState())
            }
        }
        composeRule.waitForIdle()
        assertFalse(exists(SettingsTestTags.AD_PRIVACY))
        // The other rows of "About" stay.
        assertTrue(exists(SettingsTestTags.PRIVACY_POLICY))

        available.value = true
        composeRule.waitForIdle()
        assertTrue(exists(SettingsTestTags.AD_PRIVACY))
        composeRule.onNodeWithTag(SettingsTestTags.AD_PRIVACY).performClick()
        assertEquals(listOf("adPrivacy"), calls)
    }

    @Test
    fun viewOnlyRows_notClickable() {
        show()
        listOf(SettingsTestTags.AUTOSAVE, SettingsTestTags.VERSION).forEach { tag ->
            assertTrue("$tag shown", exists(tag))
            assertFalse("$tag not clickable", node(tag).config.contains(SemanticsActions.OnClick))
        }
        // Control: a row that opens something is clickable.
        assertTrue(node(SettingsTestTags.FRAME_RATE).config.contains(SemanticsActions.OnClick))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun barOff_contentUsesFullHeight() {
        val barOn = mutableStateOf(false)
        val bar = fakeBottomBar()
        show(bottomBar = { content -> if (barOn.value) bar(content) else noBottomBar(content) })
        val screen = node(SettingsTestTags.SCREEN)
        val fullHeight = node(SettingsTestTags.CONTENT).size.height
        assertNear("content ends at the screen bottom", bottomOf(screen), bottomOf(node(SettingsTestTags.CONTENT)))
        assertFalse(exists(FAKE_BOTTOM_BAR_TAG))

        // Control: with the bar the scrolling area is shorter by the bar's space, and ends at its top.
        barOn.value = true
        composeRule.waitForIdle()
        assertNear("shorter by the bar", fullHeight - px(122.dp), node(SettingsTestTags.CONTENT).size.height.toFloat())
        assertTrue(
            "content ends above the bar",
            bottomOf(node(SettingsTestTags.CONTENT)) <= node(FAKE_BOTTOM_BAR_TAG).boundsInWindow.top + 1f,
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun adFails_rowsStay() {
        val reservation = mutableStateOf<Dp?>(122.dp)
        show(bottomBar = fakeBottomBar(reservation))
        composeRule.onNodeWithTag(SettingsTestTags.CONTENT).performScrollToNode(hasTestTag(SettingsTestTags.VERSION))
        composeRule.waitForIdle()
        val before = topOf(node(SettingsTestTags.VERSION))

        reservation.value = 0.dp
        composeRule.waitForIdle()
        assertNear("Version after the ad failed", before, topOf(node(SettingsTestTags.VERSION)))

        reservation.value = 122.dp
        composeRule.waitForIdle()
        assertNear("Version after the ad came back", before, topOf(node(SettingsTestTags.VERSION)))
    }

    @Test
    fun backupRunning_showsProgressAndIsDisabled() {
        val state = mutableStateOf<SettingsUiState>(ready(backup = BackupRow.RUNNING))
        show(stateHolder = state)
        assertTrue("progress shown", existsUnmerged(SettingsTestTags.BACKUP_PROGRESS))
        assertEquals(listOf("Back up all projects"), rowTexts(SettingsTestTags.BACKUP))
        composeRule.onNodeWithTag(SettingsTestTags.BACKUP).assertIsNotEnabled()
        composeRule.onNodeWithTag(SettingsTestTags.BACKUP).performClick()
        composeRule.waitForIdle()
        assertEquals(emptyList<String>(), calls)

        // Control: the available row has its value, no progress, and takes the tap.
        state.value = ready(backup = BackupRow.AVAILABLE)
        composeRule.waitForIdle()
        assertFalse("no progress", existsUnmerged(SettingsTestTags.BACKUP_PROGRESS))
        assertEquals(listOf("Back up all projects", "To a file"), rowTexts(SettingsTestTags.BACKUP))
        composeRule.onNodeWithTag(SettingsTestTags.BACKUP).assertIsEnabled()
        composeRule.onNodeWithTag(SettingsTestTags.BACKUP).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("backup"), calls)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun noProjects_dimmedAndDisabled() {
        val state = mutableStateOf<SettingsUiState>(ready(backup = BackupRow.NO_PROJECTS))
        lateinit var colors: ColorScheme
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                colors = MaterialTheme.colorScheme
                Screen(state.value, adPrivacy = true, fakeBottomBar(), rememberScrollState())
            }
        }
        composeRule.waitForIdle()
        assertEquals(listOf("Back up all projects", "No projects yet"), rowTexts(SettingsTestTags.BACKUP))
        composeRule.onNodeWithTag(SettingsTestTags.BACKUP).assertIsNotEnabled()
        composeRule.onNodeWithTag(SettingsTestTags.BACKUP).performClick()
        composeRule.waitForIdle()
        assertEquals(emptyList<String>(), calls)

        // The whole row at 0.38: measured on its icon, 24 dp at 16 dp from the start, centred in the row.
        val background = colors.background.toArgb()
        val full = colors.onSurface.toArgb()
        val dimmed = colors.onSurface.copy(alpha = 0.38f).compositeOver(colors.background).toArgb()
        val dimmedInk = inkColorsIn(windowBitmap(), backupIconArea(), background)
        assertTrue("icon pixels: ${dimmedInk.size}", dimmedInk.size >= MIN_INK)
        assertTrue("icon closer to onSurface at 0.38", shareCloser(dimmedInk, dimmed, full) > CLOSER_SHARE)

        // Control: the available row draws the same icon at full onSurface.
        state.value = ready(backup = BackupRow.AVAILABLE)
        composeRule.waitForIdle()
        val fullInk = inkColorsIn(windowBitmap(), backupIconArea(), background)
        assertTrue("icon pixels: ${fullInk.size}", fullInk.size >= MIN_INK)
        assertTrue("icon closer to onSurface", shareCloser(fullInk, full, dimmed) > CLOSER_SHARE)
    }

    // Text buttons on a dialog's surface take the colors given to them (CLAUDE.md, step 10).
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun pickerCancel_usesPrimary() {
        lateinit var colors: ColorScheme
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                colors = MaterialTheme.colorScheme
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    PickerDialogCard(
                        title = "Default frame rate",
                        options = listOf(PickerOption("12", "12 fps", selected = true)),
                        onSelect = {},
                        onDismiss = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertTrue(exists(SettingsTestTags.PICKER_CANCEL))
        val bitmap = windowBitmap()
        val cancel =
            inkColorsIn(
                bitmap,
                node(SettingsTestTags.PICKER_CANCEL).boundsInWindow,
                colors.surfaceContainerHigh.toArgb(),
            )
        assertTrue("cancel pixels: ${cancel.size}", cancel.size >= MIN_INK)
        assertTrue(
            "Cancel closer to primary than to onSurface",
            shareCloser(cancel, colors.primary.toArgb(), colors.onSurface.toArgb()) > CLOSER_SHARE,
        )
    }

    private fun layoutOf(node: SemanticsNode): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
        assertNotNull("text layout of ${node.config}", action)
        action!!.action!!.invoke(results)
        return results.single()
    }

    private fun assertNear(message: String, expected: Float, actual: Float) {
        assertTrue("$message: expected $expected, was $actual", abs(expected - actual) <= 1f)
    }

    private fun windowBitmap(): Bitmap {
        val view = (composeRule as AndroidComposeTestRule<*, *>).activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /** Every pixel of [area] that differs from [background] by more than 24 over the three channels. */
    private fun inkColorsIn(bitmap: Bitmap, area: Rect, background: Int): List<Int> {
        val pixels = mutableListOf<Int>()
        for (y in area.top.toInt().coerceAtLeast(0) until area.bottom.toInt().coerceAtMost(bitmap.height)) {
            for (x in area.left.toInt().coerceAtLeast(0) until area.right.toInt().coerceAtMost(bitmap.width)) {
                val pixel = bitmap.getPixel(x, y)
                if (distance(pixel, background) > INK_THRESHOLD) pixels += pixel
            }
        }
        return pixels
    }

    private fun shareCloser(pixels: List<Int>, target: Int, other: Int): Float =
        pixels.count { distance(it, target) < distance(it, other) }.toFloat() / pixels.size

    private fun distance(a: Int, b: Int): Int {
        val ca = Color(a)
        val cb = Color(b)
        return abs(channel(ca.red) - channel(cb.red)) + abs(channel(ca.green) - channel(cb.green)) +
            abs(channel(ca.blue) - channel(cb.blue))
    }

    private fun channel(value: Float): Int = (value * 255f + 0.5f).toInt()

    private companion object {
        const val INK_THRESHOLD = 24
        const val MIN_INK = 20
        const val CLOSER_SHARE = 0.8f
    }
}
