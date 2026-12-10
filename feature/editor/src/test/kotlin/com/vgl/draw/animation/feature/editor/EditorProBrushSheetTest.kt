package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The pro brushes on the "Brush" sheet of the stateless [EditorScreen] (plan T-023, section 4; spec editor, KB-3),
 * with a [ProBrushUnlock] of the test: its gate ([adRequired]) is set by each test, and "Watch ad" only counts
 * ([starts]). Numbers are the design's (design/context/EditorScreen_brush-locked_light.md), on its 411 x 891 frame.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorProBrushSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(readyState(sheet = EditorSheet.BRUSH))
    private val adRequired = mutableStateOf<Boolean?>(true)
    private var starts = 0
    private var lastUnlocked: Boolean? = null
    private val brushes = mutableListOf<BrushKind>()
    private val locked = mutableListOf<BrushKind>()
    private var primary = 0
    private var primaryContainer = 0

    private val proKinds = listOf(BrushKind.WATERCOLOR, BrushKind.GLOW, BrushKind.GRAIN, BrushKind.SPRAY)
    private val basicKinds = BrushKind.entries - proKinds.toSet()

    private fun state(proUnlocked: Boolean = false, proInvite: Boolean = false, brush: BrushKind = BrushKind.PENCIL) =
        readyState(sheet = EditorSheet.BRUSH, brush = BrushSettings(kind = brush))
            .copy(proUnlocked = proUnlocked, proInvite = proInvite)

    private fun show(state: EditorUiState.Ready = uiState.value) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                primary = MaterialTheme.colorScheme.primary.toArgb()
                primaryContainer = MaterialTheme.colorScheme.primaryContainer.toArgb()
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
                            onBrushClick = { brushes += it },
                            onLockedBrushClick = { locked += it },
                        ),
                        proBrushUnlock = { unlocked, _ ->
                            lastUnlocked = unlocked
                            ProBrushUnlock(adRequired.value) { starts++ }
                        },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun node(tag: String): SemanticsNode = composeRule.onNodeWithTag(tag).fetchSemanticsNode()

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** The lock lies inside its tile, whose node merges what is inside it: it is found in the unmerged tree. */
    private fun hasLock(kind: BrushKind): Boolean =
        composeRule.onAllNodesWithTag(EditorTestTags.brushLock(kind), useUnmergedTree = true).fetchSemanticsNodes()
            .isNotEmpty()

    private fun anyLock(): Boolean = BrushKind.entries.any { hasLock(it) }

    private fun rect(tag: String): Rect = node(tag).let {
        Rect(it.positionInRoot, Size(it.size.width.toFloat(), it.size.height.toFloat()))
    }

    private fun px(dp: Dp): Float = with(composeRule.density) { dp.toPx() }

    private fun dp(px: Float): Float = px / px(1.dp)

    private fun string(id: Int): String = composeRule.activity.getString(id)

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.single()
    }

    private fun drawWindow(): Bitmap {
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun assertColor(message: String, expected: Int, actual: Int) {
        val close = abs(android.graphics.Color.red(expected) - android.graphics.Color.red(actual)) <= 2 &&
            abs(android.graphics.Color.green(expected) - android.graphics.Color.green(actual)) <= 2 &&
            abs(android.graphics.Color.blue(expected) - android.graphics.Color.blue(actual)) <= 2
        assertTrue("$message: expected #%08X, was #%08X".format(expected, actual), close)
    }

    @Test
    fun locked_fourProTilesHaveLock() {
        show(state())
        for (kind in proKinds) assertTrue("$kind locked", hasLock(kind))
        for (kind in basicKinds) assertFalse("$kind not locked", hasLock(kind))
        assertEquals(
            "Locked",
            node(EditorTestTags.brush(BrushKind.GLOW)).config.getOrNull(SemanticsProperties.StateDescription),
        )

        // Control: the pack open, no lock.
        uiState.value = state(proUnlocked = true)
        composeRule.waitForIdle()
        assertFalse(anyLock())
    }

    @Test
    fun gateOff_noLock_tapSelects() {
        adRequired.value = false
        show(state())
        assertFalse(anyLock())
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.SPRAY)).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(BrushKind.SPRAY), brushes)
        assertTrue(locked.isEmpty())

        // Control: the gate asks for an ad, the four locks show.
        adRequired.value = true
        composeRule.waitForIdle()
        for (kind in proKinds) assertTrue("$kind locked", hasLock(kind))
    }

    @Test
    fun gateUnknown_proTapDoesNothing() {
        adRequired.value = null
        show(state(proInvite = true))
        assertFalse(anyLock())
        assertFalse(exists(EditorTestTags.PRO_INVITE))
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.GLOW)).performClick()
        composeRule.waitForIdle()
        assertTrue(brushes.isEmpty())
        assertTrue(locked.isEmpty())
        assertEquals(0, starts)
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.INK)).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(BrushKind.INK), brushes)

        // Control: once the gate is known to ask for an ad, the locks show.
        adRequired.value = true
        composeRule.waitForIdle()
        for (kind in proKinds) assertTrue("$kind locked", hasLock(kind))
    }

    @Test
    fun lockedTap_reportsLocked_noAdStarted() {
        show(state())
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.WATERCOLOR)).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(BrushKind.WATERCOLOR), locked)
        assertTrue(brushes.isEmpty())
        assertEquals(0, starts)
    }

    @Test
    fun inviteShown_textsAndWatch() {
        show(state(proInvite = true))
        val card = rect(EditorTestTags.PRO_INVITE)
        for (text in listOf("Pro brushes", "Watch one ad to unlock the 4 pro brushes for 24 hours.")) {
            val nodes = composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()
            assertEquals("\"$text\" shown once", 1, nodes.size)
            assertTrue("\"$text\" inside the card", card.contains(nodes.single().boundsInRoot.center))
        }
        assertTrue(
            node(EditorTestTags.PRO_WATCH).config.getOrNull(SemanticsProperties.Text).orEmpty()
                .any { it.text == "Watch ad" },
        )
        composeRule.onNodeWithTag(EditorTestTags.PRO_WATCH).performClick()
        composeRule.waitForIdle()
        assertEquals(1, starts)

        // Control: no invite in the state, no card.
        uiState.value = state(proInvite = false)
        composeRule.waitForIdle()
        assertFalse(exists(EditorTestTags.PRO_INVITE))
    }

    @Test
    fun invite_aboveGrid_buttonBesideText() {
        show(state(proInvite = true))
        val invite = rect(EditorTestTags.PRO_INVITE)
        val pencil = rect(EditorTestTags.brush(BrushKind.PENCIL))
        assertTrue(
            "invite bottom ${dp(invite.bottom)} + 16 <= first brush top ${dp(pencil.top)}",
            invite.bottom + px(16.dp) <= pencil.top + px(1.dp),
        )
        assertInviteFits()
    }

    /**
     * "Watch ad" lies inside the card, right of the longest line of the invite text, which no line cuts short; it is
     * at least 48 dp tall.
     */
    private fun assertInviteFits() {
        val invite = rect(EditorTestTags.PRO_INVITE)
        val watch = rect(EditorTestTags.PRO_WATCH)
        assertTrue(
            "watch inside the card: $watch in $invite",
            watch.left >= invite.left &&
                watch.top >= invite.top &&
                watch.right <= invite.right + 0.5f &&
                watch.bottom <= invite.bottom + 0.5f,
        )
        val body = composeRule.onAllNodesWithText(string(R.string.editor_pro_body), useUnmergedTree = true)
            .fetchSemanticsNodes().first()
        val layout = textLayout(body)
        val longest = (0 until layout.lineCount).maxOf { layout.getLineRight(it) }
        assertTrue(
            "watch left ${dp(watch.left)} >= text right ${dp(body.positionInRoot.x + longest)}",
            watch.left >= body.positionInRoot.x + longest,
        )
        for (line in 0 until layout.lineCount) assertFalse("line $line cut", layout.isLineEllipsized(line))
        assertTrue("watch height ${dp(watch.height)}", watch.height >= px(48.dp) - 0.5f)
    }

    @Test
    fun watchButton_colors() {
        show(state(proInvite = true))
        val invite = rect(EditorTestTags.PRO_INVITE)
        val watch = rect(EditorTestTags.PRO_WATCH)
        val window = drawWindow()
        assertColor(
            "card",
            primaryContainer,
            window.getPixel((invite.left + px(4.dp)).toInt(), invite.center.y.toInt()),
        )
        assertColor(
            "button",
            primary,
            window.getPixel((watch.right - px(6.dp)).toInt(), watch.center.y.toInt()),
        )
    }

    @Test
    fun dialogGate_skipsWhenUnlocked() {
        val unlocked = mutableStateOf(false)
        var dismissals = 0
        composeRule.setContent {
            ProBrushDialogGate(unlocked.value, onUnlocked = { dismissals++ }) {
                Box(Modifier.testTag("fake_dialog"))
            }
        }
        composeRule.waitForIdle()
        assertTrue(exists("fake_dialog"))
        assertEquals(0, dismissals)

        unlocked.value = true
        composeRule.waitForIdle()
        assertFalse(exists("fake_dialog"))
        assertEquals(1, dismissals)

        // Locked again after 24 hours, then opened once more: one call for each opening.
        unlocked.value = false
        composeRule.waitForIdle()
        unlocked.value = true
        composeRule.waitForIdle()
        assertEquals(2, dismissals)
    }

    @Test
    fun screen_passesUnlocked() {
        show(state(proUnlocked = true))
        assertEquals(true, lastUnlocked)
        // Control: the pack locked.
        uiState.value = state(proUnlocked = false)
        composeRule.waitForIdle()
        assertEquals(false, lastUnlocked)
    }

    @Test
    fun basicTiles_neverLocked() {
        // GLOW chosen while the pack was open, now over: the state of a pack never opened.
        show(state(brush = BrushKind.GLOW))
        for (kind in basicKinds) {
            composeRule.onNodeWithTag(EditorTestTags.brush(kind)).performClick()
            composeRule.waitForIdle()
        }
        assertEquals(basicKinds, brushes)
        assertTrue(locked.isEmpty())
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.GLOW)).assertIsSelected()
        assertTrue(hasLock(BrushKind.GLOW))
    }

    @Test
    fun gateClosesWhileInviteShown_inviteAndLocksGo() {
        show(state(proInvite = true))
        assertTrue(exists(EditorTestTags.PRO_INVITE))
        adRequired.value = false
        composeRule.waitForIdle()
        assertFalse(exists(EditorTestTags.PRO_INVITE))
        assertFalse(anyLock())
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.GRAIN)).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(BrushKind.GRAIN), brushes)
        assertTrue(locked.isEmpty())
        assertEquals(0, starts)

        adRequired.value = true
        composeRule.waitForIdle()
        for (kind in proKinds) assertTrue("$kind locked again", hasLock(kind))
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun small_watchButtonReachable() {
        show(state(proInvite = true))
        composeRule.onNodeWithTag(EditorTestTags.PRO_WATCH).performScrollTo()
        composeRule.waitForIdle()
        val screen = rect(EditorTestTags.SCREEN)
        val watch = node(EditorTestTags.PRO_WATCH).boundsInRoot
        val header = node(EditorTestTags.SHEET_CLOSE).boundsInRoot
        assertTrue("watch wholly seen: ${dp(watch.height)} dp", watch.height >= px(48.dp) - 0.5f)
        assertTrue("watch on the screen", watch.bottom <= screen.bottom + 0.5f && watch.right <= screen.right + 0.5f)
        assertTrue("watch below the sheet header", watch.top >= header.bottom - 0.5f)
    }

    @Test
    fun texts_matchDesignTable() {
        show(state())
        assertEquals("Pro brushes", string(R.string.editor_pro_title))
        assertEquals("Watch one ad to unlock the 4 pro brushes for 24 hours.", string(R.string.editor_pro_body))
        assertEquals("Watch ad", string(R.string.editor_pro_watch))
        assertEquals(
            listOf("Watercolor", "Glow", "Grain", "Spray"),
            listOf(BrushKind.WATERCOLOR, BrushKind.GLOW, BrushKind.GRAIN, BrushKind.SPRAY).map { string(it.label) },
        )
    }

    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun vietnamese_body() {
        show(state())
        val body = string(R.string.editor_pro_body)
        assertTrue(body, body.contains("4"))
        assertTrue(body, body.contains("24 giờ"))
    }

    /** The Vietnamese invite is longer: on the low frame its text still shows whole, beside a whole "Watch ad". */
    @Test
    @Config(qualifiers = "vi-w360dp-h640dp-xxhdpi")
    fun vietnamese_small_inviteNotCut() {
        show(state(proInvite = true))
        assertInviteFits()
    }
}
