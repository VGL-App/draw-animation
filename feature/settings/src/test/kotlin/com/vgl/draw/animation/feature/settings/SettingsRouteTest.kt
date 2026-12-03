package com.vgl.draw.animation.feature.settings

import android.content.Intent
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.backup.BackupExportFailure
import com.vgl.draw.animation.core.project.backup.BackupExportResult
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * [SettingsRoute] with the real view model and a fake repository: what a tap writes and shows, the links, the
 * messages, and the Settings flag. The privacy options action and the leaving-app mark are fakes.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = FakeDeviceSettingsRepository()
    private val backupRepository = FakeSettingsBackupRepository()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private val pickers = FakeSettingsFilePickers()
    private var backCalls = 0
    private var leftCalls = 0
    private var privacyCalls = 0

    /** The uris handed to `onRestoreFile`, which answers [restoreAccepted]. */
    private val restoreUris = mutableListOf<String>()
    private var restoreAccepted = true
    private var currentViewModel: SettingsViewModel? = null

    @Composable
    private fun Content() {
        val viewModel = viewModel { SettingsViewModel(repository, backupRepository, flags, analytics, logger) }
        currentViewModel = viewModel
        AppTheme(darkTheme = false) {
            SettingsRoute(
                onBack = { backCalls++ },
                onRestoreFile = { uri ->
                    restoreUris += uri
                    restoreAccepted
                },
                viewModel = viewModel,
                privacyOptions = { { privacyCalls++ } },
                bottomBar = fakeBottomBar(),
                onLeftApp = { leftCalls++ },
                filePickers = pickers.factory,
            )
        }
    }

    /**
     * The one content lambda of the test, set on the activity at start and after each recreation, as the app sets one
     * content in `onCreate`.
     */
    private val content: @Composable () -> Unit = { Content() }

    private fun show() {
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
    }

    private fun recreate() {
        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
    }

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun hasMessage(text: String): Boolean =
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** The message shows a short time after [action]; the clock is stopped so it does not hide by itself. */
    private fun assertMessageAfter(text: String, action: () -> Unit) {
        composeRule.mainClock.autoAdvance = false
        assertFalse("no message before", hasMessage(text))
        action()
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue("message \"$text\" shown", hasMessage(text))
        composeRule.mainClock.autoAdvance = true
    }

    private fun startedActivity(): Intent? =
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).nextStartedActivity

    private fun onUi(block: () -> Unit) {
        composeRule.runOnUiThread(block)
        composeRule.waitForIdle()
    }

    /** Answers the create picker as the system would: [uri], or null when it was closed. */
    private fun chooseBackupFile(uri: String?) = onUi { pickers.completeCreate(uri) }

    /** Answers the open picker as the system would: [uri], or null when it was closed. */
    private fun chooseRestoreFile(uri: String?) = onUi { pickers.completeOpen(uri) }

    private fun systemBack() = onUi { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

    /** The progress indicator is merged into its row: looked up in the unmerged tree. */
    private fun progressShown(): Boolean = composeRule
        .onAllNodesWithTag(SettingsTestTags.BACKUP_PROGRESS, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .isNotEmpty()

    /** Snackbars on screen, of any host: each is a live region. */
    private fun snackbarCount(): Int = composeRule
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        .fetchSemanticsNodes()
        .size

    private fun failBackupWith(reason: BackupExportFailure) {
        backupRepository.result = BackupExportResult.Failure(reason)
    }

    @Test
    fun recreate_keepsValues() {
        repository.frameRate.value = 24
        repository.aspectRatio.value = "16:9"
        repository.stylus.value = false
        show()
        composeRule.onNodeWithTag(SettingsTestTags.FRAME_RATE).assert(hasText("24 fps"))
        composeRule.onNodeWithTag(SettingsTestTags.CANVAS).assert(hasText("16:9"))
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("Off"))
        tap(SettingsTestTags.FRAME_RATE)
        assertTrue(exists(SettingsTestTags.PICKER))

        recreate()
        assertTrue("picker still open", exists(SettingsTestTags.PICKER))
        composeRule.onNodeWithTag(SettingsTestTags.FRAME_RATE).assert(hasText("24 fps"))
        composeRule.onNodeWithTag(SettingsTestTags.CANVAS).assert(hasText("16:9"))
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("Off"))
    }

    @Test
    fun selectFrameRate_rowShowsNewValue() {
        show()
        composeRule.onNodeWithTag(SettingsTestTags.FRAME_RATE).assert(hasText("12 fps"))
        tap(SettingsTestTags.FRAME_RATE)
        composeRule.onNodeWithTag(SettingsTestTags.option("24")).performClick()
        composeRule.waitForIdle()
        assertFalse(exists(SettingsTestTags.PICKER))
        composeRule.onNodeWithTag(SettingsTestTags.FRAME_RATE).assert(hasText("24 fps"))
        assertEquals(24, repository.frameRate.value)
    }

    @Test
    fun stylusRow_togglesOffThenOn() {
        show()
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("On"))
        tap(SettingsTestTags.STYLUS)
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("Off"))
        assertEquals(false, repository.stylus.value)
        tap(SettingsTestTags.STYLUS)
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("On"))
        assertEquals(true, repository.stylus.value)
    }

    @Test
    fun adPrivacyRow_callsAction() {
        show()
        assertEquals(0, privacyCalls)
        tap(SettingsTestTags.AD_PRIVACY)
        assertEquals(1, privacyCalls)
    }

    @Test
    fun links_openTheirOwnAddress() {
        show()
        tap(SettingsTestTags.PRIVACY_POLICY)
        val policy = startedActivity()!!
        assertEquals(Intent.ACTION_VIEW, policy.action)
        assertEquals("https://studio.vgl.io.vn/privacy-policy", policy.dataString)

        tap(SettingsTestTags.RATE)
        val rate = startedActivity()!!
        assertEquals(Intent.ACTION_VIEW, rate.action)
        assertEquals("https://play.google.com/store/apps/details?id=com.vgl.draw.animation", rate.dataString)
        assertEquals("com.android.vending", rate.`package`)
        assertNull(startedActivity())
    }

    @Test
    fun linkOpened_marksLeavingApp() {
        show()
        assertEquals(0, leftCalls)
        tap(SettingsTestTags.PRIVACY_POLICY)
        assertEquals(1, leftCalls)
        tap(SettingsTestTags.RATE)
        assertEquals(2, leftCalls)
    }

    @Test
    fun noBrowser_showsMessage() {
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).checkActivities(true)
        show()
        assertMessageAfter("Couldn't open the page.") { tap(SettingsTestTags.PRIVACY_POLICY) }
        assertEquals(0, leftCalls)
        tap(SettingsTestTags.RATE)
        assertEquals(0, leftCalls)
        assertNull(startedActivity())
    }

    @Test
    fun flagTurnsOff_callsOnBack() {
        show()
        assertEquals(0, backCalls)
        flags[FeatureFlag.SETTINGS] = false
        composeRule.waitForIdle()
        assertEquals(1, backCalls)
    }

    @Test
    fun backupRows_openPickers() {
        show()
        composeRule.mainClock.autoAdvance = false
        tap(SettingsTestTags.BACKUP)
        assertEquals(listOf(SUGGESTED_NAME), pickers.created)
        // Answered, or the open picker would make the next tap do nothing.
        chooseBackupFile(null)
        tap(SettingsTestTags.RESTORE)
        assertEquals(1, pickers.opened)
        assertEquals(listOf(SUGGESTED_NAME), pickers.created)
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertFalse(hasMessage("Coming soon"))
        assertEquals(emptyList<String>(), repository.writes)
    }

    @Test
    fun backButton_callsOnBack() {
        show()
        assertEquals(0, backCalls)
        // The top bar does not scroll: a plain click.
        composeRule.onNodeWithTag(SettingsTestTags.BACK).performClick()
        composeRule.waitForIdle()
        assertEquals(1, backCalls)
    }

    @Test
    fun saveFails_showsMessage() {
        repository.failWrites = true
        show()
        assertMessageAfter("Couldn't save. Try again.") { tap(SettingsTestTags.STYLUS) }
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("On"))
    }

    @Test
    fun backupDone_showsCount() {
        show()
        tap(SettingsTestTags.BACKUP)
        assertMessageAfter("Backed up 4 projects") { chooseBackupFile(TARGET) }
        assertEquals(listOf(TARGET), backupRepository.targets)

        backupRepository.result = BackupExportResult.Success(1)
        tap(SettingsTestTags.BACKUP)
        assertMessageAfter("Backed up 1 project") { chooseBackupFile(TARGET) }
        assertFalse(hasMessage("Backed up 4 projects"))
    }

    @Test
    fun backupFails_showsRetry() {
        failBackupWith(BackupExportFailure.WRITE_FAILED)
        show()
        tap(SettingsTestTags.BACKUP)
        // Control: no message before the write.
        assertFalse(hasMessage(BACKUP_FAILED))
        chooseBackupFile(TARGET)
        assertTrue(hasMessage(BACKUP_FAILED))
        assertTrue(hasMessage(RETRY))
        assertEquals(listOf(TARGET), backupRepository.targets)

        composeRule.onNodeWithText(RETRY).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(TARGET, TARGET), backupRepository.targets)
        // The retry failed at once: the message shows again.
        assertTrue(hasMessage(BACKUP_FAILED))
        assertTrue(hasMessage(RETRY))
    }

    @Test
    fun recreate_keepsBackupError() {
        failBackupWith(BackupExportFailure.WRITE_FAILED)
        show()
        tap(SettingsTestTags.BACKUP)
        chooseBackupFile(TARGET)
        assertTrue(hasMessage(BACKUP_FAILED))

        recreate()
        assertTrue(hasMessage(BACKUP_FAILED))
        assertTrue(hasMessage(RETRY))
        assertEquals(listOf(TARGET), backupRepository.targets)
        composeRule.onNodeWithText(RETRY).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(TARGET, TARGET), backupRepository.targets)
    }

    @Test
    fun backupTooLarge_noRetry() {
        failBackupWith(BackupExportFailure.TOO_LARGE)
        show()
        tap(SettingsTestTags.BACKUP)
        chooseBackupFile(TARGET)
        assertTrue(hasMessage("Your projects are too large to back up."))
        assertFalse(hasMessage(RETRY))
        assertFalse(hasMessage(BACKUP_FAILED))
    }

    @Test
    fun backupPickerClosed_noMessage() {
        show()
        composeRule.mainClock.autoAdvance = false
        tap(SettingsTestTags.BACKUP)
        chooseBackupFile(null)
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertEquals(0, snackbarCount())
        assertEquals(emptyList<String>(), backupRepository.targets)

        // Control (the first part passes on an empty screen too): with a file, the same wait shows the result.
        tap(SettingsTestTags.BACKUP)
        chooseBackupFile(TARGET)
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue(hasMessage("Backed up 4 projects"))
        assertEquals(1, snackbarCount())
        assertEquals(listOf(TARGET), backupRepository.targets)
    }

    @Test
    fun restoreFileChosen_callsOnRestoreFile() {
        show()
        tap(SettingsTestTags.RESTORE)
        assertEquals(1, pickers.opened)
        assertEquals(emptyList<String>(), restoreUris)

        chooseRestoreFile(RESTORE_SOURCE)
        assertEquals(listOf(RESTORE_SOURCE), restoreUris)
    }

    @Test
    fun restoreFileChosen_listGone_showsMessage() {
        restoreAccepted = false
        show()
        tap(SettingsTestTags.RESTORE)
        assertMessageAfter("Couldn't restore the backup. Try again.") { chooseRestoreFile(RESTORE_SOURCE) }
        assertEquals(listOf(RESTORE_SOURCE), restoreUris)
        assertTrue(exists(SettingsTestTags.SCREEN))
    }

    @Test
    fun restorePickerClosed_staysOnSettings() {
        show()
        tap(SettingsTestTags.RESTORE)
        chooseRestoreFile(null)
        assertEquals(emptyList<String>(), restoreUris)
        assertTrue(exists(SettingsTestTags.SCREEN))
        assertEquals(0, backCalls)

        // Control: with a file, one call.
        tap(SettingsTestTags.RESTORE)
        assertEquals(2, pickers.opened)
        chooseRestoreFile(RESTORE_SOURCE)
        assertEquals(listOf(RESTORE_SOURCE), restoreUris)
    }

    @Test
    fun restoreWhileWriting_showsWait() {
        backupRepository.holdWrites()
        show()
        tap(SettingsTestTags.BACKUP)
        chooseBackupFile(TARGET)
        assertEquals(1, backupRepository.writing)

        assertMessageAfter(BACKUP_RUNNING) { tap(SettingsTestTags.RESTORE) }
        assertEquals(0, pickers.opened)
        assertEquals(1, backupRepository.writing)
    }

    @Test
    fun systemBackWhileWriting_staysAndShowsWait() {
        backupRepository.holdWrites()
        show()
        val activity = composeRule.activity
        tap(SettingsTestTags.BACKUP)
        chooseBackupFile(TARGET)
        assertEquals(1, backupRepository.writing)

        assertMessageAfter(BACKUP_RUNNING) { systemBack() }
        assertFalse(activity.isFinishing)
        assertEquals(0, backCalls)
        assertEquals("still writing", 1, backupRepository.writing)
        assertEquals(0, backupRepository.cancelled)

        // Control: once written, Back leaves.
        onUi { backupRepository.finishWrite() }
        assertEquals(0, backupRepository.writing)
        systemBack()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun topBarBackWhileWriting_staysAndShowsWait() {
        backupRepository.holdWrites()
        show()
        tap(SettingsTestTags.BACKUP)
        chooseBackupFile(TARGET)
        assertEquals(1, backupRepository.writing)

        assertMessageAfter(BACKUP_RUNNING) {
            composeRule.onNodeWithTag(SettingsTestTags.BACK).performClick()
            composeRule.waitForIdle()
        }
        assertEquals(0, backCalls)
        assertEquals("still writing", 1, backupRepository.writing)
        assertEquals(0, backupRepository.cancelled)

        // Control: once written, the button leaves.
        onUi { backupRepository.finishWrite() }
        composeRule.onNodeWithTag(SettingsTestTags.BACK).performClick()
        composeRule.waitForIdle()
        assertEquals(1, backCalls)
    }

    @Test
    fun backWhileWriting_afterBackground_stays() {
        backupRepository.holdWrites()
        show()
        val activity = composeRule.activity
        tap(SettingsTestTags.BACKUP)
        chooseBackupFile(TARGET)
        assertEquals(1, backupRepository.writing)

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        systemBack()
        assertFalse(activity.isFinishing)
        assertEquals(0, backCalls)
        assertEquals("still writing", 1, backupRepository.writing)
        assertEquals(0, backupRepository.cancelled)
    }

    @Test
    fun backRightAfterFileChosen_stays() {
        // The project list is still read again when the screen comes back: no new state from it.
        backupRepository.replaysToLaterCollectors = false
        backupRepository.holdWrites()
        show()
        val activity = composeRule.activity
        tap(SettingsTestTags.BACKUP)
        assertEquals(1, pickers.created.size)

        // The picker covers the screen for longer than the state stays shared (5 s).
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(PICKER_OPEN_SECONDS))
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        chooseBackupFile(TARGET)
        assertEquals(1, backupRepository.writing)

        systemBack()
        assertFalse(activity.isFinishing)
        assertEquals(0, backCalls)
        assertEquals("still writing", 1, backupRepository.writing)
        assertEquals(0, backupRepository.cancelled)

        // Control: a picker closed without a file lets Back leave.
        onUi { backupRepository.finishWrite() }
        tap(SettingsTestTags.BACKUP)
        assertEquals(2, pickers.created.size)
        chooseBackupFile(null)
        systemBack()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun backupError_survivesOtherMessage() {
        failBackupWith(BackupExportFailure.WRITE_FAILED)
        show()
        tap(SettingsTestTags.BACKUP)
        chooseBackupFile(TARGET)
        assertTrue(hasMessage(BACKUP_FAILED))
        assertTrue(hasMessage(RETRY))

        repository.failWrites = true
        assertMessageAfter("Couldn't save. Try again.") { tap(SettingsTestTags.STYLUS) }

        // The other message hides by itself: the backup error is back, with "Retry".
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(SNACKBAR_HIDE_MILLIS)
        composeRule.waitForIdle()
        assertFalse(hasMessage("Couldn't save. Try again."))
        assertTrue(hasMessage(BACKUP_FAILED))
        assertTrue(hasMessage(RETRY))
        assertEquals(BackupErrorKind.WRITE_FAILED, currentViewModel!!.backupState.value.error?.kind)
    }

    @Test
    fun pickerUnavailable_showsMessage() {
        pickers.unavailable = true
        show()
        assertMessageAfter("Couldn't open the file picker.") { tap(SettingsTestTags.BACKUP) }
        assertEquals(emptyList<String>(), pickers.created)
        assertEquals(emptyList<String>(), backupRepository.targets)
    }

    @Test
    fun recreate_whileWriting_keepsProgress() {
        backupRepository.holdWrites()
        show()
        // Control: no progress before the write.
        assertFalse(progressShown())
        tap(SettingsTestTags.BACKUP)
        chooseBackupFile(TARGET)
        assertTrue(progressShown())

        recreate()
        assertTrue("progress after the activity was recreated", progressShown())
        assertMessageAfter("Backed up 4 projects") { onUi { backupRepository.finishWrite() } }
        assertFalse(progressShown())
        assertEquals(1, composeRule.onAllNodesWithText("Backed up 4 projects").fetchSemanticsNodes().size)
        assertEquals(listOf(TARGET), backupRepository.targets)
    }

    private companion object {
        const val SNACKBAR_WAIT_MILLIS = 500L

        // Longer than a short Snackbar (4 s), so the first message is gone.
        const val SNACKBAR_HIDE_MILLIS = 5_000L

        // Longer than the 5 s the view model keeps its state shared without a collector.
        const val PICKER_OPEN_SECONDS = 6L
        const val SUGGESTED_NAME = "Frameloop-backup-2026-11-21.frameloop"
        const val TARGET = "content://t/1"
        const val RESTORE_SOURCE = "content://t/9"
        const val BACKUP_FAILED = "Couldn't save the backup. Try again."
        const val BACKUP_RUNNING = "Wait for the backup to finish."
        const val RETRY = "Retry"
    }
}
