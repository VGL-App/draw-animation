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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.feature.editor.data.EffectPack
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
 * The effect packs on the "Sound" sheet of the stateless [EditorScreen] (plan T-034, section 4; spec editor, KB-14),
 * with a [SoundPackUnlock] of the test: its gate ([adRequired]) is set by each test, and "Watch ad" only counts
 * ([starts]). Numbers are the design's (design/context/EditorScreen_sound-locked_light.md), on its 411 x 891 frame.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorSoundPacksSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(state())
    private val adRequired = mutableStateOf<Boolean?>(true)
    private var starts = 0
    private val lockedClicks = mutableListOf<EffectPack>()
    private val packClicks = mutableListOf<EffectPack>()
    private val picked = mutableListOf<String>()
    private var retries = 0
    private var primary = 0
    private var onPrimary = 0
    private var primaryContainer = 0

    private fun state(
        packsUnlocked: Boolean = false,
        packOffer: PackOffer? = null,
        sounds: List<com.vgl.draw.animation.core.project.model.SoundClip> = designSounds(),
    ): EditorUiState.Ready = readyState(project = sampleProject(sounds = sounds), sheet = EditorSheet.SOUND)
        .copy(packsUnlocked = packsUnlocked, packOffer = packOffer)

    private fun invite(pack: EffectPack = EffectPack.CARTOON) = PackOffer(pack, PackOfferStep.INVITE)

    private var shown = false

    /** Shows [state]; the content is set once, later calls change the state and the gate it reads. */
    private fun show(state: EditorUiState.Ready = uiState.value) {
        uiState.value = state
        if (shown) {
            composeRule.waitForIdle()
            return
        }
        shown = true
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                primary = MaterialTheme.colorScheme.primary.toArgb()
                onPrimary = MaterialTheme.colorScheme.onPrimary.toArgb()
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
                            onLockedPackClick = { lockedClicks += it },
                            onPackClick = { packClicks += it },
                            onEffectPicked = { picked += it },
                            onEffectsRetry = { retries++ },
                        ),
                        soundPackUnlock = { _, _ -> SoundPackUnlock(adRequired.value) { starts++ } },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun node(tag: String): SemanticsNode = composeRule.onNodeWithTag(tag).fetchSemanticsNode()

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** The lock and the circle lie inside the row, whose node merges what is inside it: the unmerged tree. */
    private fun existsInside(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun rect(tag: String): Rect = node(tag).let {
        Rect(it.positionInRoot, Size(it.size.width.toFloat(), it.size.height.toFloat()))
    }

    private fun px(dp: Dp): Float = with(composeRule.density) { dp.toPx() }

    private fun dp(px: Float): Float = px / px(1.dp)

    private fun string(id: Int): String = composeRule.activity.getString(id)

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.single()
    }

    private fun textNode(text: String): SemanticsNode =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().single()

    private fun drawWindow(): Bitmap {
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun distance(a: Int, b: Int): Int = maxOf(
        abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)),
        abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)),
        abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b)),
    )

    private val cartoon = EditorTestTags.packRow("cartoon")
    private val ambience = EditorTestTags.packRow("ambience")

    @Test
    fun locked_packsWithLocks_textsOfTheDesign() {
        show(state())

        for (text in listOf("Effect packs", "Cartoon", "24 sounds · boing, pop, swoosh", "Ambience")) {
            assertTrue("\"$text\" shows", hasText(text))
            assertFalse("\"$text\" is not cut", textLayout(textNode(text)).isLineEllipsized(0))
        }
        assertTrue(hasText("16 sounds · rain, city, forest"))
        assertTrue(existsInside(EditorTestTags.packLock("cartoon")))
        assertTrue(existsInside(EditorTestTags.packLock("ambience")))
        assertEquals("Locked", node(cartoon).config.getOrNull(SemanticsProperties.StateDescription))
        assertFalse("no card before a tap", exists(EditorTestTags.PACKS_INVITE))
        assertFalse(exists(EditorTestTags.PACKS_ERROR))
        val tops = listOf(EditorTestTags.soundRow(2), cartoon, ambience, EditorTestTags.SOUND_MUSIC)
            .map { rect(it).top }
        assertEquals("sounds, the packs, then the buttons", tops.sorted(), tops)

        // Control: once the packs are open, no lock.
        show(state(packsUnlocked = true))
        assertFalse(existsInside(EditorTestTags.packLock("cartoon")))
        assertFalse(existsInside(EditorTestTags.packLock("ambience")))
        assertEquals(null, node(cartoon).config.getOrNull(SemanticsProperties.StateDescription))
    }

    @Test
    fun tap_followsTheGate() {
        show(state())
        tap(ambience)
        assertEquals(listOf(EffectPack.AMBIENCE), lockedClicks)
        assertTrue(packClicks.isEmpty())

        // The gate not known yet: nothing, never free by guess (R-08).
        adRequired.value = null
        show(state())
        assertFalse(existsInside(EditorTestTags.packLock("ambience")))
        tap(ambience)
        assertEquals(1, lockedClicks.size)
        assertTrue(packClicks.isEmpty())

        // The placement off (MC-05): no lock, the pack opens at once.
        adRequired.value = false
        show(state())
        assertFalse(existsInside(EditorTestTags.packLock("cartoon")))
        tap(cartoon)
        assertEquals(listOf(EffectPack.CARTOON), packClicks)

        // Open packs open also while the gate asks for an ad.
        adRequired.value = true
        show(state(packsUnlocked = true))
        tap(ambience)
        assertEquals(listOf(EffectPack.CARTOON, EffectPack.AMBIENCE), packClicks)
        assertEquals(1, lockedClicks.size)
        assertEquals(0, starts)
    }

    @Test
    fun invite_texts_watchStartsOnce() {
        show(state(packOffer = invite()))

        assertTrue(exists(EditorTestTags.PACKS_INVITE))
        assertTrue(hasText("All effect packs"))
        assertTrue(hasText("Watch one ad to use every effect pack for 24 hours. Your music and voice stay free."))
        assertTrue(hasText("Watch ad"))
        assertEquals(0, starts)

        tap(EditorTestTags.PACKS_WATCH)
        assertEquals(1, starts)
        assertTrue(lockedClicks.isEmpty())
    }

    @Test
    fun packsUnavailable_errorAndRetry_noWatchAd() {
        show(state(packOffer = PackOffer(EffectPack.AMBIENCE, PackOfferStep.UNAVAILABLE)))

        assertTrue(exists(EditorTestTags.PACKS_ERROR))
        assertTrue(hasText("Effect packs could not be loaded."))
        assertFalse(exists(EditorTestTags.PACKS_INVITE))
        assertFalse(exists(EditorTestTags.PACKS_WATCH))
        assertTrue(node(EditorTestTags.PACKS_RETRY).size.height >= px(48.dp) - 0.5f)

        tap(EditorTestTags.PACKS_RETRY)
        assertEquals("\"Try again\" asks again for the pack tapped", listOf(EffectPack.AMBIENCE), lockedClicks)
        assertEquals(0, starts)
    }

    @Test
    fun invite_goesWithTheGate_theUnlock_andARecording() {
        show(state(packOffer = invite()))
        assertTrue(exists(EditorTestTags.PACKS_INVITE))

        adRequired.value = false
        show(state(packOffer = invite()))
        assertFalse("the placement off: no invite", exists(EditorTestTags.PACKS_INVITE))

        adRequired.value = null
        show(state(packOffer = invite()))
        assertFalse("the gate not known: no invite", exists(EditorTestTags.PACKS_INVITE))

        adRequired.value = true
        show(state(packsUnlocked = true, packOffer = invite()))
        assertFalse("the packs open: no invite", exists(EditorTestTags.PACKS_INVITE))

        // An ad over the screen would stop the recording: no invite, no error while one runs.
        show(state(packOffer = invite()).copy(recording = VoiceRecording(sampleFrameId(12), "Voice 2", 1_000L)))
        assertFalse("recording: no invite", exists(EditorTestTags.PACKS_INVITE))
        show(
            state(packOffer = PackOffer(EffectPack.CARTOON, PackOfferStep.UNAVAILABLE))
                .copy(recording = VoiceRecording(sampleFrameId(12), "Voice 2", 1_000L)),
        )
        assertFalse("recording: no error", exists(EditorTestTags.PACKS_ERROR))
    }

    /** Plan T-034, question 10: while recording or copying a sound, the rows of the packs fade and take no tap. */
    @Test
    fun recordingOrBusy_packRowsDimmedAndOff() {
        show(state().copy(recording = VoiceRecording(sampleFrameId(12), "Voice 2", 1_000L)))
        composeRule.onNodeWithTag(cartoon).assertIsNotEnabled()
        composeRule.onNodeWithTag(ambience).assertIsNotEnabled()
        tap(cartoon)
        assertTrue(lockedClicks.isEmpty())

        show(state(packsUnlocked = true).copy(soundBusy = true))
        composeRule.onNodeWithTag(cartoon).assertIsNotEnabled()
        tap(cartoon)
        assertTrue(packClicks.isEmpty())

        // Control: once it is over, the same rows take the tap.
        show(state())
        composeRule.onNodeWithTag(cartoon).assertIsEnabled()
        tap(cartoon)
        assertEquals(listOf(EffectPack.CARTOON), lockedClicks)
    }

    /** The dimmed row is drawn at 38 %: the card color under it shows through, as "Music" while recording. */
    @Test
    fun recording_packRowFaded() {
        show(state())
        val row = rect(cartoon)
        val opaque = drawWindow().getPixel((row.left + px(6.dp)).toInt(), row.center.y.toInt())
        show(state().copy(recording = VoiceRecording(sampleFrameId(12), "Voice 2", 1_000L)))
        val faded = drawWindow().getPixel((rect(cartoon).left + px(6.dp)).toInt(), rect(cartoon).center.y.toInt())
        assertTrue("faded #%08X differs from #%08X".format(faded, opaque), distance(faded, opaque) >= 2)
    }

    @Test
    fun realUnlock_noController_opensWithoutAd() {
        val grants = mutableListOf<Boolean>()
        var unlock: SoundPackUnlock? = null
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                unlock = rememberSoundPackUnlock(unlocked = false) { grants += it }
            }
        }
        composeRule.waitForIdle()

        assertEquals(false, checkNotNull(unlock).adRequired)
        composeRule.runOnIdle { checkNotNull(unlock).start() }
        composeRule.waitForIdle()
        assertEquals(listOf(false), grants)
    }

    @Test
    fun checking_circleOnTheTappedPackOnly() {
        composeRule.mainClock.autoAdvance = false
        show(state(packOffer = PackOffer(EffectPack.AMBIENCE, PackOfferStep.CHECKING)))
        composeRule.mainClock.advanceTimeBy(CIRCLE_FRAME_MILLIS)

        val circles = composeRule.onAllNodesWithTag(EditorTestTags.PACKS_CHECKING, useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals(1, circles.size)
        val circle = circles.single().boundsInRoot
        val row = node(ambience).boundsInRoot
        assertTrue("circle $circle inside $row", row.contains(circle.center))
        assertFalse(existsInside(EditorTestTags.packLock("ambience")))
        assertTrue(existsInside(EditorTestTags.packLock("cartoon")))
        assertFalse(exists(EditorTestTags.PACKS_INVITE))
    }

    @Test
    fun packList_titleIsThePack_tapPicks_untilTheEnd() {
        val list = state(packsUnlocked = true).copy(
            effects = EffectsPanel.Ready(samplePackEffects(EffectPack.CARTOON)),
            openPack = EffectPack.CARTOON,
        )
        show(list)
        assertTrue(hasText("Cartoon"))
        assertFalse(hasText("Basic effects"))
        assertFalse("the rows of the packs hide behind the list", exists(cartoon))
        tap(EditorTestTags.effectRow("honk"))
        assertEquals(listOf("honk"), picked)

        // The 24 hours end while the list shows: the next tap asks again, adds nothing.
        show(list.copy(packsUnlocked = false))
        tap(EditorTestTags.effectRow("honk"))
        assertEquals(listOf("honk"), picked)
        assertEquals(listOf(EffectPack.CARTOON), lockedClicks)

        // Control: the basic set is never locked.
        show(
            state(packsUnlocked = false).copy(effects = EffectsPanel.Ready(sampleBasicEffects()), openPack = null),
        )
        assertTrue(hasText("Basic effects"))
        tap(EditorTestTags.effectRow("pop"))
        assertEquals(listOf("honk", "pop"), picked)
        assertEquals(1, lockedClicks.size)
    }

    @Test
    fun retryOfPackList_followsTheGate() {
        val failed = state(packsUnlocked = true).copy(effects = EffectsPanel.Failed, openPack = EffectPack.AMBIENCE)
        show(failed)
        tap(EditorTestTags.EFFECTS_RETRY)
        assertEquals(1, retries)

        show(failed.copy(packsUnlocked = false))
        tap(EditorTestTags.EFFECTS_RETRY)
        assertEquals(1, retries)
        assertEquals(listOf(EffectPack.AMBIENCE), lockedClicks)

        adRequired.value = null
        show(failed.copy(packsUnlocked = false))
        tap(EditorTestTags.EFFECTS_RETRY)
        assertEquals(1, retries)
        assertEquals(1, lockedClicks.size)
    }

    @Test
    fun invite_matchesDesignNumbers() {
        show(state(packOffer = invite(), sounds = listOf(sampleMusic(), sampleEffect())))
        val title = textNode("Effect packs").boundsInRoot
        val first = rect(cartoon)
        val second = rect(ambience)
        val card = rect(EditorTestTags.PACKS_INVITE)
        assertEquals("row height", 58f, dp(first.height), 0.5f)
        assertEquals("row height", 58f, dp(second.height), 0.5f)
        assertEquals("row width", 363f, dp(first.width), 0.5f)
        assertEquals("title to row", 8f, dp(first.top - title.bottom), 0.5f)
        assertEquals("row gap", 8f, dp(second.top - first.bottom), 0.5f)
        assertEquals("row to card", 8f, dp(card.top - second.bottom), 0.5f)
        assertEquals("card height", 106f, dp(card.height), 0.5f)
        val lock = composeRule.onAllNodesWithTag(EditorTestTags.packLock("cartoon"), useUnmergedTree = true)
            .fetchSemanticsNodes().single().boundsInRoot
        assertEquals("lock size", 20f, dp(lock.width), 0.5f)
        assertEquals("lock to the right edge", 12f, dp(first.right - lock.right), 0.5f)
    }

    @Test
    fun watchButton_textColor() {
        show(state(packOffer = invite()))
        composeRule.onNodeWithTag(EditorTestTags.PACKS_WATCH).performScrollTo()
        composeRule.waitForIdle()
        val card = rect(EditorTestTags.PACKS_INVITE)
        val window = drawWindow()
        val cardPixel = window.getPixel((card.left + px(4.dp)).toInt(), card.center.y.toInt())
        assertTrue("card #%08X".format(cardPixel), distance(cardPixel, primaryContainer) <= 2)
        val label = textNode("Watch ad")
        val bounds = label.boundsInWindow
        val layout = textLayout(label)
        var bestToOnPrimary = Int.MAX_VALUE
        var background = 0
        for (y in bounds.top.toInt() + 2 until (bounds.top + layout.size.height).toInt() - 2) {
            for (x in bounds.left.toInt() until (bounds.left + layout.getLineRight(0)).toInt()) {
                val pixel = window.getPixel(x, y)
                bestToOnPrimary = minOf(bestToOnPrimary, distance(pixel, onPrimary))
                if (distance(pixel, primary) <= 2) background++
            }
        }
        assertTrue("the button is primary: $background pixels", background > 0)
        assertTrue("closest to onPrimary $bestToOnPrimary", bestToOnPrimary <= 12)
    }

    /** Four sounds on the low frame: the card comes into sight by itself, whole; the buttons are reached by scrolling. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun small_inviteComesIntoSight_buttonsReachable() {
        show(state(sounds = designSounds() + sampleVoice(20, 2_000L, n = 2)))
        uiState.value = state(packOffer = invite(), sounds = designSounds() + sampleVoice(20, 2_000L, n = 2))
        composeRule.waitForIdle()

        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val header = node(EditorTestTags.SHEET_CLOSE).boundsInRoot
        val card = rect(EditorTestTags.PACKS_INVITE)
        // Seen whole: the part not cut by the scrolling body is as tall as the card itself.
        val seen = node(EditorTestTags.PACKS_INVITE).boundsInRoot
        println("T-034 measure: card ${dp(card.top)}..${dp(card.bottom)}, seen ${dp(seen.height)} dp")
        assertEquals("card seen whole", card.height, seen.height, 0.5f)
        assertTrue("card bottom ${dp(card.bottom)} on the screen ${dp(root.bottom)}", card.bottom <= root.bottom + 0.5f)
        assertTrue("card top ${dp(card.top)} below the header ${dp(header.bottom)}", card.top >= header.bottom - 0.5f)

        composeRule.onNodeWithTag(EditorTestTags.SOUND_MUSIC).performScrollTo()
        composeRule.waitForIdle()
        val music = rect(EditorTestTags.SOUND_MUSIC)
        assertEquals("music seen whole", music.height, node(EditorTestTags.SOUND_MUSIC).boundsInRoot.height, 0.5f)
        assertTrue("music bottom ${dp(music.bottom)}", music.bottom <= root.bottom + 0.5f)
        assertTrue(music.height >= px(48.dp) - 0.5f)
    }

    /**
     * The window the drawing screen gets on the CI emulator: 320 x 640 dp, mdpi (`EditorMoreMenuTest`), less the status
     * bar (24 dp) and the navigation bar (48 dp) that `AppNavHost` pads it with, so 320 x 568. A new project has no
     * sound, and the scenarios of `device-session` read the three buttons and the two pack rows without scrolling, as
     * `uiautomator dump` leaves out what is off the screen: before a tap and with the line of the error, they stay
     * wholly in the window. With the invite the sheet scrolls to the card: the card is whole; the scenarios read nothing
     * else then. Places are taken before the cut of the scrolling body ([rect]) and must not be cut.
     */
    @Test
    @Config(qualifiers = "en-w320dp-h568dp-mdpi")
    fun ciEmulatorWindow_newProject_buttonsAndPacksInWindow() {
        val tags = listOf(
            EditorTestTags.SOUND_MUSIC,
            EditorTestTags.SOUND_RECORD,
            EditorTestTags.SOUND_EFFECTS,
            cartoon,
            ambience,
        )
        for (offer in listOf(null, PackOffer(EffectPack.CARTOON, PackOfferStep.UNAVAILABLE))) {
            show(state(packOffer = offer, sounds = emptyList()))
            for (tag in tags) assertWhollySeen("$offer", tag)
        }
        show(state(packOffer = invite(), sounds = emptyList()))
        for (tag in tags + EditorTestTags.PACKS_INVITE) {
            val place = rect(tag)
            println("T-034 measure (invite): $tag ${dp(place.top)}..${dp(place.bottom)}")
        }
        assertWhollySeen("invite", EditorTestTags.PACKS_INVITE)
    }

    /** [tag] lies wholly in the window and is not cut by the scrolling body. */
    private fun assertWhollySeen(case: String, tag: String) {
        val window = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val place = rect(tag)
        val seen = node(tag).boundsInRoot
        println("T-034 measure ($case): $tag ${dp(place.top)}..${dp(place.bottom)} of ${dp(window.bottom)}")
        assertEquals("$case: $tag not cut", place.height, seen.height, 0.5f)
        val inside = place.top >= window.top - 0.5f && place.bottom <= window.bottom + 0.5f
        assertTrue("$case: $tag in the window", inside)
    }

    /** The Vietnamese invite is longer: on the low frame its text shows whole, beside a whole "Watch ad". */
    @Test
    @Config(qualifiers = "vi-w360dp-h640dp-xxhdpi")
    fun vietnamese_small_inviteNotCut() {
        show(state(packOffer = invite()))
        composeRule.onNodeWithTag(EditorTestTags.PACKS_WATCH).performScrollTo()
        composeRule.waitForIdle()
        val card = rect(EditorTestTags.PACKS_INVITE)
        val watch = rect(EditorTestTags.PACKS_WATCH)
        assertTrue("watch inside the card", watch.left >= card.left && watch.right <= card.right + 0.5f)
        val body = textNode(string(R.string.editor_packs_invite_body))
        val layout = textLayout(body)
        val longest = (0 until layout.lineCount).maxOf { layout.getLineRight(it) }
        assertTrue("watch right of the text", watch.left >= body.positionInRoot.x + longest)
        for (line in 0 until layout.lineCount) assertFalse("line $line cut", layout.isLineEllipsized(line))
        val label = textLayout(textNode(string(R.string.editor_pro_watch)))
        for (line in 0 until label.lineCount) assertFalse("watch line $line cut", label.isLineEllipsized(line))
        assertTrue("Gói hiệu ứng" == string(R.string.editor_packs_title))
        assertTrue(watch.height >= px(48.dp) - 0.5f)
    }

    private companion object {
        const val CIRCLE_FRAME_MILLIS = 500L
    }
}
