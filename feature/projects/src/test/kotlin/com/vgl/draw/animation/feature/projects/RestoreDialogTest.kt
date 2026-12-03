package com.vgl.draw.animation.feature.projects

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.backup.BackupExportFailure
import com.vgl.draw.animation.core.project.backup.BackupExportResult
import com.vgl.draw.animation.core.project.backup.BackupSummary
import com.vgl.draw.animation.core.project.backup.RestoreFailure
import com.vgl.draw.animation.core.project.backup.RestoreProgress
import com.vgl.draw.animation.core.project.backup.RestoreResult
import com.vgl.draw.animation.core.project.model.ProjectId
import kotlin.math.abs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * JVM UI tests of backing up and restoring (plan T-013, section 4): the route with a real [ProjectsViewModel] over
 * fakes and [FakeFilePickers], and [ProjectsScreen] with the restore dialogs. The dialogs open windows of their own:
 * texts are looked for in every window. Messages hide by themselves, so tests that look for one stop the clock and
 * move it by hand.
 */
@RunWith(AndroidJUnit4::class)
class RestoreDialogTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = FakeProjectsRepository()
    private val analytics = NoAnalytics()
    private val pickers = FakeFilePickers()

    private var cancelCalls = 0
    private var closeCalls = 0
    private var chooseCalls = 0

    private fun viewModel() = ProjectsViewModel(
        repository = repository,
        featureFlags = FakeFeatureFlags(),
        analytics = analytics,
        logger = RecordingAppLogger(),
    )

    // --- Route helpers ---

    @Composable
    private fun Route(
        viewModel: ProjectsViewModel,
        restoreRequest: String? = null,
        onRestoreRequestConsumed: () -> Unit = {},
        filePickers: @Composable ((String?) -> Unit, (String?) -> Unit, () -> Unit) -> ProjectsFilePickers =
            pickers.factory,
    ) {
        ProjectsRoute(
            viewModel = viewModel,
            onNewProject = null,
            onOpenProject = null,
            onOpenLessons = null,
            onOpenSettings = null,
            onFeatureDisabled = {},
            filePickers = filePickers,
            restoreRequest = restoreRequest,
            onRestoreRequestConsumed = onRestoreRequestConsumed,
        )
    }

    private fun showRoute(viewModel: ProjectsViewModel = viewModel()): ProjectsViewModel {
        composeRule.setContent { AppTheme(darkTheme = false) { Route(viewModel) } }
        composeRule.waitForIdle()
        return viewModel
    }

    /**
     * Sets [content] on the activity, as the app does in `onCreate`. The same lambda is set again after each
     * recreation, so `rememberSaveable` finds its saved state.
     */
    private fun setActivityContent(content: @Composable () -> Unit) {
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
    }

    private fun recreate(content: @Composable () -> Unit) {
        composeRule.activityRule.scenario.recreate()
        setActivityContent(content)
    }

    private fun twoProjects() {
        repository.projects.value = listOf(
            readableItem(1, name = "Walk cycle", frames = 24, updatedAtMillis = 2_000L),
            readableItem(3, name = "Bouncing ball", frames = 48, updatedAtMillis = 1_000L),
        )
    }

    private fun waitForMenu() {
        composeRule.waitUntil(WAIT_MILLIS) {
            composeRule.onAllNodesWithTag(ProjectsTestTags.MENU, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun openMenu(id: ProjectId) {
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithTag(ProjectsTestTags.card(id)).performTouchInput { longClick() }
        waitForMenu()
    }

    private fun closeMenu() {
        composeRule.mainClock.autoAdvance = true
        Espresso.pressBack()
        composeRule.waitUntil(WAIT_MILLIS) {
            composeRule.onAllNodesWithTag(ProjectsTestTags.MENU, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        }
    }

    /** "Back up to a file" from the menu of [id], then the clock stops and moves 500 ms. */
    private fun tapBackUp(id: ProjectId = WALK) {
        openMenu(id)
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag(ProjectsTestTags.MENU_BACKUP).performClick()
        composeRule.mainClock.advanceTimeBy(STEP_MILLIS)
    }

    private fun step() {
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(STEP_MILLIS)
    }

    private fun textCount(text: String, substring: Boolean = false): Int =
        composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().size

    // --- Screen helpers ---

    private fun showScreen(
        restore: MutableState<RestoreUi>,
        adSlots: ProjectsAdSlots = FakeProjectsAdSlots(),
        menuState: ProjectsMenuState = ProjectsMenuState(),
    ) {
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                val restoreState by restore
                ProjectsScreen(
                    uiState = ProjectsUiState.List(designCards(), showSettingsButton = true),
                    thumbnails = emptyMap(),
                    snackbarHostState = remember { SnackbarHostState() },
                    onNewProject = {},
                    onProjectClick = {},
                    onOpenLessons = {},
                    onOpenSettings = {},
                    onImport = {},
                    adSlots = adSlots,
                    menuState = menuState,
                    restoreState = restoreState,
                    onRestoreCancel = { cancelCalls++ },
                    onRestoreErrorClose = { closeCalls++ },
                    onRestoreChooseAnother = { chooseCalls++ },
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun px(dp: Dp): Float = with(composeRule.density) { dp.toPx() }

    private fun toDp(px: Float): Dp = with(composeRule.density) { px.toDp() }

    private fun bounds(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow

    private fun bounds(node: SemanticsNodeInteraction): Rect = node.fetchSemanticsNode().boundsInWindow

    /** The bounds of the root of the window that holds [tag]: the dialog's window. */
    private fun windowBoundsOf(tag: String): Rect {
        val roots = composeRule.onAllNodes(isRoot(), useUnmergedTree = true)
        val count = roots.fetchSemanticsNodes().size
        val index = (0 until count).first { hasTag(roots[it].fetchSemanticsNode(), tag) }
        return roots[index].fetchSemanticsNode().boundsInWindow
    }

    private fun hasTag(node: SemanticsNode, tag: String): Boolean =
        node.config.getOrNull(SemanticsProperties.TestTag) == tag || node.children.any { hasTag(it, tag) }

    private fun assertDp(message: String, expected: Float, actual: Float, tolerance: Dp = 0.5.dp) {
        assertTrue(
            "$message: expected ${toDp(expected)}, was ${toDp(actual)}",
            abs(expected - actual) <= px(tolerance),
        )
    }

    private fun walkRestoring() = RestoreUi.Restoring("Walk cycle", 1, 72, 120, true)

    private fun summary(frames: Int = 120) = BackupSummary(1, "Walk cycle", frames)

    // --- Backup (KB-8) ---

    @Test
    fun backupSaved_noAction() {
        repository.projects.value = listOf(readableItem(1, name = "Walk cycle", frames = 24))
        showRoute()
        tapBackUp()
        assertEquals(listOf("Walk cycle.frameloop"), pickers.createdNames)
        pickers.completeCreate(URI_1)
        step()
        composeRule.onNodeWithText(SAVED).assertExists()
        assertEquals(0, textCount(RETRY))
    }

    @Test
    fun backupPickerCancelled_noMessage() {
        repository.projects.value = listOf(readableItem(1, name = "Walk cycle", frames = 24))
        showRoute()
        tapBackUp()
        assertEquals(1, pickers.createdNames.size)
        pickers.completeCreate(null)
        step()
        assertEquals(emptyList<Pair<ProjectId, String>>(), repository.backUps)
        assertTrue(analytics.events.isEmpty())
        assertEquals(0, textCount(SAVED))
        assertEquals(0, textCount(FAILED))

        // Control: a file chosen this time.
        tapBackUp()
        pickers.completeCreate(URI_1)
        step()
        assertEquals(listOf(WALK to URI_1), repository.backUps)
    }

    @Test
    fun pickerUnavailable_showsMessage() {
        repository.projects.value = listOf(readableItem(1, name = "Walk cycle", frames = 24))
        pickers.unavailable = true
        showRoute()
        assertEquals(0, textCount(PICKER_UNAVAILABLE))
        tapBackUp()
        step()
        composeRule.onNodeWithText(PICKER_UNAVAILABLE).assertExists()
        assertTrue(repository.backUps.isEmpty())
    }

    @Test
    fun backupFailed_showsRetry_andRetryCallsAgain() {
        repository.projects.value = listOf(readableItem(1, name = "Walk cycle", frames = 24))
        repository.backUpResults += BackupExportResult.Failure(BackupExportFailure.NO_SPACE)
        showRoute()
        tapBackUp()
        pickers.completeCreate(URI_1)
        step()
        composeRule.onNodeWithText(FAILED).assertExists()
        composeRule.onNodeWithText(RETRY).performClick()
        step()
        assertEquals(2, repository.backUps.size)
        composeRule.onNodeWithText(SAVED).assertExists()
    }

    @Test
    fun backupFailed_retryFailsAtOnce_showsAgain() {
        repository.projects.value = listOf(readableItem(1, name = "Walk cycle", frames = 24))
        repository.backUpResult = BackupExportResult.Failure(BackupExportFailure.WRITE_FAILED)
        showRoute()
        tapBackUp()
        pickers.completeCreate(URI_1)
        step()
        composeRule.onNodeWithText(RETRY).performClick()
        step()
        assertEquals(2, repository.backUps.size)
        composeRule.onNodeWithText(FAILED).assertExists()
        composeRule.onNodeWithText(RETRY).performClick()
        step()
        assertEquals(3, repository.backUps.size)
        composeRule.onNodeWithText(FAILED).assertExists()
        composeRule.onNodeWithText(RETRY).assertExists()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun backupFailed_retryColorIsInversePrimary() {
        repository.projects.value = listOf(readableItem(1, name = "Walk cycle", frames = 24))
        repository.backUpResult = BackupExportResult.Failure(BackupExportFailure.WRITE_FAILED)
        val viewModel = viewModel()
        lateinit var colors: ColorScheme
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                colors = MaterialTheme.colorScheme
                Route(viewModel)
            }
        }
        composeRule.waitForIdle()
        tapBackUp()
        pickers.completeCreate(URI_1)
        step()
        step()
        val bitmap = windowBitmap()
        val ink = inkColorsIn(bitmap, bounds(composeRule.onNodeWithText(RETRY)), colors.inverseSurface.toArgb())
        assertTrue("retry pixels: ${ink.size}", ink.size >= MIN_INK)
        val share = shareCloser(ink, colors.inversePrimary.toArgb(), colors.primary.toArgb())
        assertTrue("retry closer to inversePrimary: $share", share > CLOSER_SHARE)
    }

    @Test
    fun backupFailed_staysUntilAnswered() {
        twoProjects()
        repository.backUpResult = BackupExportResult.Failure(BackupExportFailure.WRITE_FAILED)
        showRoute()
        tapBackUp(WALK)
        pickers.completeCreate(URI_1)
        step()
        composeRule.onNodeWithText(FAILED).assertExists()

        composeRule.mainClock.advanceTimeBy(60_000)
        composeRule.onNodeWithText(FAILED).assertExists()
        composeRule.onNodeWithText(RETRY).assertExists()

        // A short message covers it, then it shows again.
        composeRule.onNodeWithTag(ProjectsTestTags.card(BALL)).performClick()
        step()
        composeRule.onNodeWithText(COMING_SOON).assertExists()
        assertEquals(0, textCount(FAILED))
        composeRule.mainClock.advanceTimeBy(5_000)
        assertEquals(0, textCount(COMING_SOON))
        composeRule.onNodeWithText(FAILED).assertExists()

        openMenu(BALL)
        composeRule.onNodeWithTag(ProjectsTestTags.MENU_BACKUP).assertIsNotEnabled()
        composeRule.onNodeWithTag(ProjectsTestTags.MENU_BACKUP).performClick()
        closeMenu()
        assertEquals(1, pickers.createdNames.size)
        assertEquals(0, textCount(SAVED))

        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("Dismiss", substring = true).performClick()
        step()
        assertEquals(0, textCount(FAILED))
        openMenu(BALL)
        composeRule.onNodeWithTag(ProjectsTestTags.MENU_BACKUP).assertIsEnabled()
    }

    @Test
    fun backupFailed_tooLarge_noRetry() {
        repository.projects.value = listOf(readableItem(1, name = "Walk cycle", frames = 24))
        repository.backUpResults += BackupExportResult.Failure(BackupExportFailure.TOO_LARGE)
        repository.backUpResults += BackupExportResult.Failure(BackupExportFailure.NOTHING_TO_EXPORT)
        showRoute()
        tapBackUp()
        pickers.completeCreate(URI_1)
        step()
        composeRule.onNodeWithText(TOO_LARGE).assertExists()
        assertEquals(0, textCount(RETRY))

        composeRule.onNodeWithContentDescription("Dismiss", substring = true).performClick()
        step()
        tapBackUp()
        pickers.completeCreate(URI_1)
        step()
        composeRule.onNodeWithText(CANNOT_OPEN_PROJECT).assertExists()
        assertEquals(0, textCount(RETRY))
        assertEquals(2, repository.backUps.size)
    }

    @Test
    fun backUp_whileOneRuns_pickerNotOpened() {
        twoProjects()
        val gate = CompletableDeferred<Unit>()
        repository.backUpGate = gate
        showRoute()
        tapBackUp(WALK)
        pickers.completeCreate(URI_1)
        step()
        assertEquals(listOf("Walk cycle.frameloop"), pickers.createdNames)

        openMenu(BALL)
        composeRule.onNodeWithTag(ProjectsTestTags.MENU_BACKUP).assertIsNotEnabled()
        composeRule.onNodeWithTag(ProjectsTestTags.MENU_BACKUP).performClick()
        closeMenu()
        assertEquals(1, pickers.createdNames.size)

        gate.complete(Unit)
        composeRule.waitForIdle()
        tapBackUp(BALL)
        assertEquals(listOf("Walk cycle.frameloop", "Bouncing ball.frameloop"), pickers.createdNames)
    }

    @Test
    fun backUp_whilePickerOpen_secondIgnored() {
        twoProjects()
        showRoute()
        tapBackUp(WALK)
        assertEquals(1, pickers.createdNames.size)
        tapBackUp(BALL)
        assertEquals(listOf("Walk cycle.frameloop"), pickers.createdNames)
        pickers.completeCreate(URI_1)
        step()
        assertEquals(listOf(WALK to URI_1), repository.backUps)
    }

    @Test
    fun backingUp_deleteItemDisabled() {
        twoProjects()
        repository.backUpGate = CompletableDeferred()
        showRoute()
        tapBackUp(WALK)
        pickers.completeCreate(URI_1)
        step()
        openMenu(WALK)
        composeRule.onNodeWithTag(ProjectsTestTags.MENU_DELETE).assertIsNotEnabled()
        closeMenu()
        openMenu(BALL)
        composeRule.onNodeWithTag(ProjectsTestTags.MENU_DELETE).assertIsEnabled()
    }

    @Test
    fun backingUp_showsMessageUntilDone() {
        repository.projects.value = listOf(readableItem(1, name = "Walk cycle", frames = 24))
        val gate = CompletableDeferred<Unit>()
        repository.backUpGate = gate
        showRoute()
        tapBackUp()
        pickers.completeCreate(URI_1)
        step()
        composeRule.onNodeWithText(BACKING_UP_WALK).assertExists()
        composeRule.onNodeWithTag(ProjectsTestTags.card(WALK)).assertExists()

        gate.complete(Unit)
        step()
        assertEquals(0, textCount(BACKING_UP_WALK))
        composeRule.onNodeWithText(SAVED).assertExists()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun backingUp_aboveBottomBar() {
        composeRule.mainClock.autoAdvance = false
        showScreen(
            mutableStateOf(RestoreUi.None),
            menuState = ProjectsMenuState(backup = BackupUi.Writing(WALK, "A")),
        )
        composeRule.mainClock.advanceTimeBy(STEP_MILLIS)
        val text = bounds(composeRule.onNodeWithText("Backing up “A”…"))
        val bar = bounds(FAKE_BOTTOM_BAR_TAG)
        assertTrue("message $text above the bar $bar", text.bottom <= bar.top + px(0.5.dp))
    }

    // --- Restoring dialog (KB-9) ---

    @Test
    fun restoring_showsTitleBodyFramesPercentCancel() {
        showScreen(mutableStateOf(walkRestoring()))
        composeRule.onNodeWithText("Restoring “Walk cycle”").assertExists()
        composeRule.onNodeWithText("Keep the app open. This takes a few seconds.").assertExists()
        composeRule.onNodeWithText("72 of 120 frames").assertExists()
        composeRule.onNodeWithText("60%").assertExists()
        composeRule.onNodeWithText("Cancel").assertExists()
    }

    @Test
    fun restoring_unknownSummary_showsGenericTitleNoFrames() {
        showScreen(mutableStateOf(RestoreUi.Restoring(null, 0, 0, 0, false)))
        composeRule.onNodeWithText("Restoring…").assertExists()
        composeRule.onNodeWithTag(RestoreTestTags.CANCEL).assertExists()
        // Inside the dialog only: the cards of the list behind it read "<n> frames · <fps> fps".
        val framesInDialog = hasText(" frames", substring = true) and hasAnyAncestor(hasTestTag(RestoreTestTags.DIALOG))
        assertEquals(0, composeRule.onAllNodes(framesInDialog).fetchSemanticsNodes().size)
    }

    @Test
    fun restoring_manyProjects_showsCount() {
        showScreen(mutableStateOf(RestoreUi.Restoring(null, 3, 10, 40, true)))
        composeRule.onNodeWithText("Restoring 3 projects").assertExists()
        composeRule.onNodeWithText("10 of 40 frames").assertExists()
        composeRule.onNodeWithText("25%").assertExists()
    }

    @Test
    fun restoring_cancelClick_callsCancel() {
        showScreen(mutableStateOf(walkRestoring()))
        assertEquals(0, cancelCalls)
        composeRule.onNodeWithTag(RestoreTestTags.CANCEL).performClick()
        composeRule.waitForIdle()
        assertEquals(1, cancelCalls)
    }

    @Test
    fun restorePickerCancelled_noDialog() {
        showRoute()
        composeRule.onNodeWithTag(ProjectsTestTags.IMPORT).performClick()
        composeRule.waitForIdle()
        assertEquals(1, pickers.openCount)
        pickers.completeOpen(null)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(RestoreTestTags.DIALOG).assertCountEquals(0)
        assertTrue(repository.restores.isEmpty())

        // Control: a file chosen this time opens the dialog.
        repository.restoreGate = CompletableDeferred()
        composeRule.onNodeWithTag(ProjectsTestTags.IMPORT).performClick()
        composeRule.waitForIdle()
        pickers.completeOpen(URI_1)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(RestoreTestTags.DIALOG).assertExists()
        assertEquals(listOf(URI_1), repository.restores)
    }

    // Guard: the content covers the whole window, so Compose takes every touch as inside; the test also passes with
    // dismissOnClickOutside = true. It keeps the behaviour, not the property.
    @Test
    fun restoring_tapOutside_staysOpen() {
        showScreen(mutableStateOf(walkRestoring()))
        val card = bounds(RestoreTestTags.DIALOG)
        tapDialogWindow(card.center.x, card.top - 30f)
        composeRule.onNodeWithTag(RestoreTestTags.DIALOG).assertExists()
        assertEquals(0, cancelCalls)
    }

    @Test
    fun tapOutside_control_plainDialogDismisses() {
        var dismissCalls = 0
        composeRule.setContent {
            Dialog(
                onDismissRequest = { dismissCalls++ },
                properties = DialogProperties(dismissOnClickOutside = true, usePlatformDefaultWidth = false),
            ) {
                Box(Modifier.size(200.dp).testTag(PLAIN_DIALOG))
            }
        }
        composeRule.waitForIdle()
        val box = bounds(PLAIN_DIALOG)
        tapDialogWindow(box.center.x, box.top - 30f)
        assertEquals(1, dismissCalls)
    }

    @Test
    fun restoring_back_callsCancel() {
        showScreen(mutableStateOf(walkRestoring()))
        Espresso.pressBack()
        composeRule.waitForIdle()
        assertEquals(1, cancelCalls)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun restoringSmall_cancelVisibleAndAdGap() {
        showScreen(mutableStateOf(walkRestoring().copy(projectName = "W".repeat(40))))
        val range = composeRule.onNodeWithTag(RestoreTestTags.SCROLL).fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue("scrolls: ${range.maxValue()}", range.maxValue() > 0f)

        val window = windowBoundsOf(RestoreTestTags.DIALOG)
        val cancel = bounds(RestoreTestTags.CANCEL)
        assertTrue("cancel $cancel inside the window $window", cancel.bottom <= window.bottom + px(0.5.dp))
        val gapBefore = cancel.top - bounds(FAKE_RESTORE_MREC_TAG).bottom
        assertTrue("gap before scrolling: ${toDp(gapBefore)}", gapBefore >= px(24.dp) - px(0.5.dp))

        composeRule.onNodeWithTag(FAKE_RESTORE_MREC_TAG).performScrollTo()
        composeRule.waitForIdle()
        val cancelAfter = bounds(RestoreTestTags.CANCEL)
        val gapAfter = cancelAfter.top - bounds(FAKE_RESTORE_MREC_TAG).bottom
        assertTrue("gap after scrolling: ${toDp(gapAfter)}", gapAfter >= px(24.dp) - px(0.5.dp))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun restoreDialog_at360dp_adSlotGets300dp() {
        showScreen(mutableStateOf(walkRestoring()))
        assertDp("ad width", px(300.dp), bounds(FAKE_RESTORE_MREC_TAG).width)
        assertDp("card width", px(348.dp), bounds(RestoreTestTags.DIALOG).width)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun cancel_staysInPlace() = assertCancelStaysInPlace()

    @Test
    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun cancel_staysInPlace_small() = assertCancelStaysInPlace()

    private fun assertCancelStaysInPlace() {
        val adHeight = mutableStateOf(250.dp)
        val state = mutableStateOf<RestoreUi>(RestoreUi.Restoring(null, 0, 0, 0, false))
        showScreen(state, adSlots = SizedAdSlots(adHeight))
        val first = bounds(RestoreTestTags.CANCEL).top

        state.value = RestoreUi.Restoring("W".repeat(40), 1, 72, 120, true)
        composeRule.waitForIdle()
        assertDp("summary known, long name", first, bounds(RestoreTestTags.CANCEL).top)

        adHeight.value = 0.dp
        composeRule.waitForIdle()
        assertDp("ad gone", first, bounds(RestoreTestTags.CANCEL).top)

        adHeight.value = 250.dp
        composeRule.waitForIdle()
        assertDp("ad back", first, bounds(RestoreTestTags.CANCEL).top)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun restoring_noAd_centred() {
        val state = mutableStateOf<RestoreUi>(walkRestoring())
        showScreen(state, adSlots = SizedAdSlots(mutableStateOf(0.dp)))
        val window = windowBoundsOf(RestoreTestTags.DIALOG)
        val card = bounds(RestoreTestTags.DIALOG)
        val above = card.top - window.top
        val below = window.bottom - card.bottom
        assertTrue("above ${toDp(above)}, below ${toDp(below)}", abs(above - below) <= px(1.dp))

        val cancel = bounds(RestoreTestTags.CANCEL).top
        state.value = walkRestoring().copy(projectName = "W".repeat(40))
        composeRule.waitForIdle()
        assertDp("long name", cancel, bounds(RestoreTestTags.CANCEL).top)
    }

    @Test
    fun restoring_backgroundAndBack_keepsRunning() {
        repository.restoreGate = CompletableDeferred()
        val viewModel = viewModel()
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        showRoute(viewModel)
        composeRule.onNodeWithTag(RestoreTestTags.DIALOG).assertExists()

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertFalse(repository.restoreCancelled)
        composeRule.onNodeWithTag(RestoreTestTags.DIALOG).assertExists()

        runBlocking { repository.lastOnProgress!!(RestoreProgress(summary(), 120)) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("120 of 120 frames").assertExists()
    }

    @Test
    fun restoring_recreate_keepsDialogAndJob() {
        repository.restoreProgress = listOf(RestoreProgress(summary(), 72))
        repository.restoreGate = CompletableDeferred()
        val viewModel = viewModel()
        val content: @Composable () -> Unit = { AppTheme(darkTheme = false) { Route(viewModel) } }
        setActivityContent(content)
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("72 of 120 frames").assertExists()

        recreate(content)
        composeRule.onNodeWithText("72 of 120 frames").assertExists()
        assertFalse(repository.restoreCancelled)
        assertEquals(1, repository.restores.size)
    }

    @Test
    fun backupPending_recreate_stillBacksUpRightProject() {
        twoProjects()
        val registry = FakeResultRegistry()
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry: ActivityResultRegistry = registry
        }
        val viewModel = viewModel()
        val content: @Composable () -> Unit = {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                AppTheme(darkTheme = false) {
                    Route(
                        viewModel,
                        filePickers = { created, opened, unavailable ->
                            rememberSystemFilePickers(created, opened, unavailable)
                        },
                    )
                }
            }
        }
        setActivityContent(content)
        openMenu(WALK)
        composeRule.onNodeWithTag(ProjectsTestTags.MENU_BACKUP).performClick()
        composeRule.waitForIdle()
        assertEquals(1, registry.requestCodes.size)

        recreate(content)
        registry.answerWith(registry.requestCodes.single(), Uri.parse(URI_1))
        composeRule.waitForIdle()
        assertEquals(listOf(WALK to URI_1), repository.backUps)
    }

    @Test
    fun restoreAd_onlyWhileRestoring() {
        val state = mutableStateOf<RestoreUi>(RestoreUi.None)
        showScreen(state)
        composeRule.onAllNodesWithTag(FAKE_RESTORE_MREC_TAG).assertCountEquals(0)
        state.value = walkRestoring()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(FAKE_RESTORE_MREC_TAG).assertCountEquals(1)
        state.value = RestoreUi.Error(RestoreErrorKind.NOT_A_BACKUP, RestoreSource.PROJECTS)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(FAKE_RESTORE_MREC_TAG).assertCountEquals(0)
        composeRule.onNodeWithTag(RestoreTestTags.ERROR_DIALOG).assertExists()
        state.value = RestoreUi.None
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(FAKE_RESTORE_MREC_TAG).assertCountEquals(0)
    }

    // --- Restore errors (KB-9, KB-10) ---

    private fun showError(kind: RestoreErrorKind) =
        showScreen(mutableStateOf(RestoreUi.Error(kind, RestoreSource.PROJECTS)))

    @Test
    fun restoreError_noSpace_showsSpaceMessage() {
        showError(RestoreErrorKind.NO_SPACE)
        composeRule.onNodeWithText("Can't open this file").assertExists()
        composeRule.onNodeWithText("Not enough space on your phone. Free up some space and try again.").assertExists()
        composeRule.onAllNodesWithTag(FAKE_RESTORE_MREC_TAG).assertCountEquals(0)
    }

    @Test
    fun restoreError_damaged_showsTitleBodyButtons() {
        showError(RestoreErrorKind.NOT_A_BACKUP)
        composeRule.onNodeWithText("Can't open this file").assertExists()
        composeRule.onNodeWithText(
            "This file is not a Frameloop backup, or it is damaged. Your other projects are safe.",
        ).assertExists()
        composeRule.onNodeWithText("Close").assertExists()
        composeRule.onNodeWithText("Choose another file").assertExists()
        composeRule.onAllNodesWithTag(FAKE_RESTORE_MREC_TAG).assertCountEquals(0)
    }

    @Test
    fun restoreError_newer_showsNewerMessage() {
        showError(RestoreErrorKind.NEWER_VERSION)
        composeRule.onNodeWithText("Can't open this file").assertExists()
        composeRule.onNodeWithText(
            "This backup was made with a newer version of Frameloop. Update the app and try again.",
        ).assertExists()
        composeRule.onNodeWithText("Choose another file").assertExists()
        composeRule.onAllNodesWithTag(FAKE_RESTORE_MREC_TAG).assertCountEquals(0)
    }

    @Test
    fun restoreError_writeFailed_showsFailedMessage() {
        showError(RestoreErrorKind.WRITE_FAILED)
        composeRule.onNodeWithText("Can't open this file").assertExists()
        composeRule.onNodeWithText("Couldn't restore the backup. Try again.").assertExists()
        composeRule.onAllNodesWithTag(FAKE_RESTORE_MREC_TAG).assertCountEquals(0)
    }

    @Test
    fun restoreError_close_callsClose() {
        showError(RestoreErrorKind.NOT_A_BACKUP)
        composeRule.onNodeWithTag(RestoreTestTags.ERROR_CLOSE).performClick()
        composeRule.waitForIdle()
        assertEquals(1, closeCalls)
        assertEquals(0, chooseCalls)
    }

    @Test
    fun restoreError_chooseAnother_opensPickerAgain() {
        repository.restoreResult = RestoreResult.Failure(RestoreFailure.NOT_A_BACKUP)
        showRoute()
        composeRule.onNodeWithTag(ProjectsTestTags.IMPORT).performClick()
        composeRule.waitForIdle()
        pickers.completeOpen(URI_1)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(RestoreTestTags.ERROR_DIALOG).assertExists()
        assertEquals(1, pickers.openCount)

        composeRule.onNodeWithText("Choose another file").performClick()
        composeRule.waitForIdle()
        assertEquals(2, pickers.openCount)
        composeRule.onAllNodesWithTag(RestoreTestTags.ERROR_DIALOG).assertCountEquals(0)
    }

    // --- Restore requested from Settings (T-017) ---

    @Test
    fun settingsRequest_startsRestoreOnceWithSettingsSource() {
        val gate = CompletableDeferred<Unit>()
        repository.restoreGate = gate
        repository.restoreResult = RestoreResult.Success(listOf(NEW))
        repository.beforeRestoreResult = { repository.addOnTop(NEW_N) }
        val viewModel = viewModel()
        val request = mutableStateOf<String?>(null)
        var consumed = 0
        val content: @Composable () -> Unit = {
            AppTheme(darkTheme = false) {
                Route(
                    viewModel,
                    restoreRequest = request.value,
                    onRestoreRequestConsumed = {
                        consumed++
                        request.value = null
                    },
                )
            }
        }
        setActivityContent(content)
        // Control: no request, no restore.
        assertTrue(repository.restores.isEmpty())

        request.value = URI_9
        composeRule.waitForIdle()
        assertEquals(listOf(URI_9), repository.restores)
        assertEquals(1, consumed)
        assertEquals(null, request.value)

        recreate(content)
        assertEquals(1, repository.restores.size)

        gate.complete(Unit)
        composeRule.waitForIdle()
        assertEquals(
            listOf(AnalyticsEvent("backup_restore", mapOf("source" to "settings", "project_count" to "1"))),
            analytics.events,
        )
    }

    // --- Shared helpers ---

    /** A down then an up at ([x], [y]) of the latest dialog's window, as a finger would. */
    private fun tapDialogWindow(x: Float, y: Float) {
        val dialog = ShadowDialog.getLatestDialog()
        val down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(0L, 50L, MotionEvent.ACTION_UP, x, y, 0)
        composeRule.runOnIdle {
            dialog.dispatchTouchEvent(down)
            dialog.dispatchTouchEvent(up)
        }
        down.recycle()
        up.recycle()
        composeRule.waitForIdle()
    }

    private fun windowBitmap(): Bitmap {
        val view = composeRule.activity.window.decorView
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

    /** Share of [pixels] closer to [target] than to [other]. */
    private fun shareCloser(pixels: List<Int>, target: Int, other: Int): Float =
        pixels.count { distance(it, target) < distance(it, other) }.toFloat() / pixels.size

    private fun distance(a: Int, b: Int): Int {
        val ca = Color(a)
        val cb = Color(b)
        return abs(channel(ca.red) - channel(cb.red)) + abs(channel(ca.green) - channel(cb.green)) +
            abs(channel(ca.blue) - channel(cb.blue))
    }

    private fun channel(value: Float): Int = (value * 255f + 0.5f).toInt()

    /** [FakeProjectsAdSlots] whose restore ad is a box of [height], changed by the test. */
    private class SizedAdSlots(private val height: MutableState<Dp>) : ProjectsAdSlots {
        private val fake = FakeProjectsAdSlots()

        @Composable
        override fun EmptyAd(modifier: Modifier) = fake.EmptyAd(modifier)

        @Composable
        override fun BottomBar(content: @Composable (PaddingValues) -> Unit) = fake.BottomBar(content)

        @Composable
        override fun rememberGridAds(): ProjectsGridAds = fake.rememberGridAds()

        @Composable
        override fun RestoreAd(modifier: Modifier) {
            Box(modifier.fillMaxWidth().height(height.value).testTag(FAKE_RESTORE_MREC_TAG))
        }
    }

    private companion object {
        val WALK: ProjectId = testProjectId(1)
        val BALL: ProjectId = testProjectId(3)
        const val NEW_N = 40
        val NEW: ProjectId = testProjectId(NEW_N)
        const val URI_1 = "content://t/1"
        const val URI_9 = "content://t/9"
        const val WAIT_MILLIS = 3_000L
        const val STEP_MILLIS = 500L
        const val SAVED = "Backup saved"
        const val FAILED = "Couldn't save the backup. Try again."
        const val RETRY = "Retry"
        const val TOO_LARGE = "This project is too large to back up."
        const val CANNOT_OPEN_PROJECT = "Can't open this project."
        const val PICKER_UNAVAILABLE = "Couldn't open the file picker."
        const val COMING_SOON = "Coming soon"
        const val BACKING_UP_WALK = "Backing up “Walk cycle”…"
        const val PLAIN_DIALOG = "plain_dialog"
        const val MIN_INK = 20
        const val CLOSER_SHARE = 0.7f
        const val INK_THRESHOLD = 24
    }
}
