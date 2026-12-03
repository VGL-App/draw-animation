package com.vgl.draw.animation.feature.settings

import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.backup.BackupExportFailure
import com.vgl.draw.animation.core.project.backup.BackupExportResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Backing up every project and asking for a restore from the Settings screen (spec settings, KB-5, KB-6; plan T-017,
 * section 4). The fake repository has projects and writes `Success(4)` unless a test says otherwise.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsBackupViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDeviceSettingsRepository()
    private val backupRepository = FakeSettingsBackupRepository()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()

    private fun TestScope.newViewModel(
        backup: FakeSettingsBackupRepository = backupRepository,
        featureFlags: FakeFeatureFlags = flags,
    ): Pair<SettingsViewModel, List<SettingsEffect>> {
        val viewModel = SettingsViewModel(repository, backup, featureFlags, analytics, logger)
        val effects = mutableListOf<SettingsEffect>()
        // The state is shared while collected (WhileSubscribed), as the screen does.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return viewModel to effects
    }

    private fun SettingsViewModel.ready(): SettingsUiState.Ready = uiState.value as SettingsUiState.Ready

    private fun failWith(reason: BackupExportFailure) {
        backupRepository.result = BackupExportResult.Failure(reason)
    }

    /** Taps the row and answers the picker with [uri]. */
    private fun SettingsViewModel.backUpTo(uri: String) {
        onBackupClick()
        onBackupFileChosen(uri)
    }

    @Test
    fun backupClick_asksPickerWithDatedName() = runTest {
        val (viewModel, effects) = newViewModel()
        assertTrue(effects.isEmpty())

        viewModel.onBackupClick()
        assertEquals(listOf(SettingsEffect.PickBackupFile(SUGGESTED_NAME)), effects)
        assertEquals(emptyList<String>(), backupRepository.targets)
    }

    @Test
    fun fileChosen_writesAllAndReportsCount() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onBackupClick()
        assertEquals(emptyList<String>(), backupRepository.targets)

        viewModel.onBackupFileChosen(TARGET)
        assertEquals(listOf(TARGET), backupRepository.targets)
        assertEquals(
            listOf(SettingsEffect.PickBackupFile(SUGGESTED_NAME), SettingsEffect.BackupDone(4)),
            effects,
        )
        assertEquals(BackupRow.AVAILABLE, viewModel.ready().backup)
        assertNull(viewModel.ready().backupError)
    }

    @Test
    fun writing_rowRunning_secondClickIgnored() = runTest {
        val (viewModel, effects) = newViewModel()
        assertEquals(BackupRow.AVAILABLE, viewModel.ready().backup)
        backupRepository.holdWrites()
        viewModel.backUpTo(TARGET)
        assertEquals(BackupRow.RUNNING, viewModel.ready().backup)
        assertTrue(viewModel.backupState.value.running)
        assertEquals(1, backupRepository.writing)
        assertEquals(listOf<SettingsEffect>(SettingsEffect.PickBackupFile(SUGGESTED_NAME)), effects)

        viewModel.onBackupClick()
        assertEquals(listOf<SettingsEffect>(SettingsEffect.PickBackupFile(SUGGESTED_NAME)), effects)
        assertEquals(listOf(TARGET), backupRepository.targets)

        backupRepository.finishWrite()
        assertEquals(BackupRow.AVAILABLE, viewModel.ready().backup)
        assertFalse(viewModel.backupState.value.running)
        assertEquals(SettingsEffect.BackupDone(4), effects.last())
    }

    @Test
    fun writeFails_errorKept_retryWritesSameFile() = runTest {
        failWith(BackupExportFailure.WRITE_FAILED)
        val (viewModel, effects) = newViewModel()
        // Control: no error before the write.
        assertNull(viewModel.ready().backupError)

        viewModel.backUpTo(TARGET)
        assertEquals(BackupError(BackupErrorKind.WRITE_FAILED, attempt = 1), viewModel.ready().backupError)
        assertEquals(BackupRow.AVAILABLE, viewModel.ready().backup)

        viewModel.onBackupRetry()
        assertEquals(listOf(TARGET, TARGET), backupRepository.targets)
        assertEquals(BackupError(BackupErrorKind.WRITE_FAILED, attempt = 2), viewModel.ready().backupError)
        assertFalse(effects.any { it is SettingsEffect.BackupDone })

        viewModel.onBackupErrorDismissed()
        assertNull(viewModel.ready().backupError)
        // Without the error there is nothing to retry.
        viewModel.onBackupRetry()
        assertEquals(2, backupRepository.targets.size)
    }

    @Test
    fun noSpace_isRetryable() = runTest {
        failWith(BackupExportFailure.NO_SPACE)
        val (viewModel, _) = newViewModel()
        viewModel.backUpTo(TARGET)
        assertEquals(BackupErrorKind.WRITE_FAILED, viewModel.ready().backupError?.kind)

        viewModel.onBackupRetry()
        assertEquals(listOf(TARGET, TARGET), backupRepository.targets)
    }

    @Test
    fun nothingToExport_isRetryable() = runTest {
        failWith(BackupExportFailure.NOTHING_TO_EXPORT)
        val (viewModel, _) = newViewModel()
        viewModel.backUpTo(TARGET)
        assertEquals(BackupErrorKind.WRITE_FAILED, viewModel.ready().backupError?.kind)

        viewModel.onBackupRetry()
        assertEquals(listOf(TARGET, TARGET), backupRepository.targets)
    }

    @Test
    fun tooLarge_noRetry() = runTest {
        failWith(BackupExportFailure.TOO_LARGE)
        val (viewModel, _) = newViewModel()
        viewModel.backUpTo(TARGET)
        assertEquals(BackupErrorKind.TOO_LARGE, viewModel.ready().backupError?.kind)
        assertEquals(listOf(TARGET), backupRepository.targets)

        viewModel.onBackupRetry()
        assertEquals(listOf(TARGET), backupRepository.targets)
        assertEquals(BackupErrorKind.TOO_LARGE, viewModel.ready().backupError?.kind)
    }

    @Test
    fun pickerClosed_writesNothing() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onBackupClick()
        viewModel.onBackupFileChosen(null)
        assertEquals(emptyList<String>(), backupRepository.targets)
        assertEquals(listOf<SettingsEffect>(SettingsEffect.PickBackupFile(SUGGESTED_NAME)), effects)
        assertEquals(emptyList<AnalyticsEvent>(), analytics.events)
        assertNull(viewModel.ready().backupError)

        // Control: with a file, one write.
        viewModel.backUpTo(TARGET)
        assertEquals(listOf(TARGET), backupRepository.targets)
        assertEquals(1, analytics.events.size)
    }

    @Test
    fun noProjects_rowNoProjects_clickIgnored() = runTest {
        backupRepository.projectsExist.value = false
        val (viewModel, effects) = newViewModel()
        assertEquals(BackupRow.NO_PROJECTS, viewModel.ready().backup)

        viewModel.onBackupClick()
        assertEquals(emptyList<SettingsEffect>(), effects)

        // Control: once a project exists the row is available and a tap asks for the picker.
        backupRepository.projectsExist.value = true
        assertEquals(BackupRow.AVAILABLE, viewModel.ready().backup)
        viewModel.onBackupClick()
        assertEquals(listOf<SettingsEffect>(SettingsEffect.PickBackupFile(SUGGESTED_NAME)), effects)
    }

    @Test
    fun success_logsBackupExportOnce() = runTest {
        val (viewModel, _) = newViewModel()
        assertEquals(emptyList<AnalyticsEvent>(), analytics.events)

        viewModel.backUpTo(TARGET)
        assertEquals(
            listOf(AnalyticsEvent("backup_export", mapOf("source" to "settings", "project_count" to "4"))),
            analytics.events,
        )
    }

    @Test
    fun retrySuccess_logsOnce() = runTest {
        failWith(BackupExportFailure.WRITE_FAILED)
        val (viewModel, effects) = newViewModel()
        viewModel.backUpTo(TARGET)
        assertEquals(1, viewModel.ready().backupError?.attempt)
        assertEquals(emptyList<AnalyticsEvent>(), analytics.events)

        backupRepository.result = BackupExportResult.Success(4)
        viewModel.onBackupRetry()
        assertEquals(
            listOf(AnalyticsEvent("backup_export", mapOf("source" to "settings", "project_count" to "4"))),
            analytics.events,
        )
        assertNull(viewModel.ready().backupError)
        assertEquals(SettingsEffect.BackupDone(4), effects.last())
    }

    @Test
    fun failure_logsNothing() = runTest {
        failWith(BackupExportFailure.WRITE_FAILED)
        val (viewModel, _) = newViewModel()
        viewModel.backUpTo(TARGET)
        assertEquals(listOf(TARGET), backupRepository.targets)
        assertEquals(emptyList<AnalyticsEvent>(), analytics.events)

        // Control: the write that works after it logs one event.
        backupRepository.result = BackupExportResult.Success(4)
        viewModel.backUpTo(TARGET)
        assertEquals(
            listOf(AnalyticsEvent("backup_export", mapOf("source" to "settings", "project_count" to "4"))),
            analytics.events,
        )
    }

    @Test
    fun restoreClick_asksPicker() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onRestoreClick()
        assertEquals(listOf<SettingsEffect>(SettingsEffect.PickRestoreFile), effects)

        viewModel.onRestoreFileChosen(RESTORE_SOURCE)
        assertEquals(listOf(SettingsEffect.PickRestoreFile, SettingsEffect.RestoreFile(RESTORE_SOURCE)), effects)
        assertEquals(emptyList<String>(), backupRepository.targets)
    }

    @Test
    fun restoreWhileWriting_blocked() = runTest {
        val (viewModel, effects) = newViewModel()
        backupRepository.holdWrites()
        viewModel.backUpTo(TARGET)
        assertEquals(1, backupRepository.writing)

        viewModel.onRestoreClick()
        assertEquals(
            listOf(SettingsEffect.PickBackupFile(SUGGESTED_NAME), SettingsEffect.BackupRunning),
            effects,
        )

        // Control: once written, the tap asks for the picker.
        backupRepository.finishWrite()
        viewModel.onRestoreClick()
        assertEquals(SettingsEffect.PickRestoreFile, effects.last())
    }

    @Test
    fun restoreResultWhileWriting_blocked() = runTest {
        val (viewModel, effects) = newViewModel()
        backupRepository.holdWrites()
        viewModel.backUpTo(TARGET)
        assertEquals(1, backupRepository.writing)

        viewModel.onRestoreFileChosen(RESTORE_SOURCE)
        assertEquals(
            listOf(SettingsEffect.PickBackupFile(SUGGESTED_NAME), SettingsEffect.BackupRunning),
            effects,
        )

        // Control: once written, the same result goes to the shell.
        backupRepository.finishWrite()
        viewModel.onRestoreFileChosen(RESTORE_SOURCE)
        assertEquals(SettingsEffect.RestoreFile(RESTORE_SOURCE), effects.last())
        assertEquals(1, effects.count { it is SettingsEffect.RestoreFile })
    }

    @Test
    fun flagOffWhileWriting_closesAfterWrite() = runTest {
        val (viewModel, effects) = newViewModel()
        backupRepository.holdWrites()
        viewModel.backUpTo(TARGET)
        assertEquals(1, backupRepository.writing)

        flags[FeatureFlag.SETTINGS] = false
        assertFalse("not closed while writing", SettingsEffect.Close in effects)
        assertEquals(1, backupRepository.writing)
        assertEquals(0, backupRepository.cancelled)

        backupRepository.finishWrite()
        assertEquals(1, effects.count { it == SettingsEffect.BackupDone(4) })
        assertEquals(1, effects.count { it == SettingsEffect.Close })
        assertEquals(3, effects.size)
    }

    @Test
    fun flagOffWhileWriting_failureKeepsScreen() = runTest {
        failWith(BackupExportFailure.WRITE_FAILED)
        val (viewModel, effects) = newViewModel()
        backupRepository.holdWrites()
        viewModel.backUpTo(TARGET)
        flags[FeatureFlag.SETTINGS] = false
        backupRepository.finishWrite()
        assertEquals(BackupErrorKind.WRITE_FAILED, viewModel.ready().backupError?.kind)
        assertFalse("not closed while the error shows", SettingsEffect.Close in effects)

        viewModel.onBackupErrorDismissed()
        assertEquals(SettingsEffect.Close, effects.last())
        assertEquals(1, effects.count { it == SettingsEffect.Close })
    }

    @Test
    fun flagOffWhilePickerOpen_closesAfterWrite() = runTest {
        val (viewModel, effects) = newViewModel()
        backupRepository.holdWrites()
        viewModel.onBackupClick()
        assertTrue(viewModel.backupState.value.pickerOpen)
        flags[FeatureFlag.SETTINGS] = false
        assertFalse("not closed while the picker is open", SettingsEffect.Close in effects)

        viewModel.onBackupFileChosen(TARGET)
        assertFalse("not closed while writing", SettingsEffect.Close in effects)
        assertEquals(1, backupRepository.writing)
        assertEquals(0, backupRepository.cancelled)

        backupRepository.finishWrite()
        assertEquals(1, effects.count { it == SettingsEffect.Close })
        assertEquals(1, effects.count { it == SettingsEffect.BackupDone(4) })

        // Control: a picker closed without a file lets the screen close at once.
        val otherFlags = FakeFeatureFlags()
        val (other, otherEffects) = newViewModel(FakeSettingsBackupRepository(), otherFlags)
        other.onBackupClick()
        otherFlags[FeatureFlag.SETTINGS] = false
        assertFalse(SettingsEffect.Close in otherEffects)
        other.onBackupFileChosen(null)
        assertEquals(SettingsEffect.Close, otherEffects.last())
    }

    @Test
    fun secondClickWhilePickerOpen_ignored() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onBackupClick()
        viewModel.onBackupClick()
        viewModel.onRestoreClick()
        assertEquals(listOf<SettingsEffect>(SettingsEffect.PickBackupFile(SUGGESTED_NAME)), effects)

        viewModel.onBackupFileChosen(null)
        viewModel.onRestoreClick()
        assertEquals(
            listOf(SettingsEffect.PickBackupFile(SUGGESTED_NAME), SettingsEffect.PickRestoreFile),
            effects,
        )
        // The restore picker is open now.
        viewModel.onBackupClick()
        assertEquals(2, effects.size)

        viewModel.onPickerUnavailable()
        assertEquals(SettingsEffect.PickerUnavailable, effects.last())
        viewModel.onBackupClick()
        assertEquals(
            listOf(
                SettingsEffect.PickBackupFile(SUGGESTED_NAME),
                SettingsEffect.PickRestoreFile,
                SettingsEffect.PickerUnavailable,
                SettingsEffect.PickBackupFile(SUGGESTED_NAME),
            ),
            effects,
        )
    }

    @Test
    fun retryWhilePickerOpen_writes() = runTest {
        failWith(BackupExportFailure.WRITE_FAILED)
        val (viewModel, effects) = newViewModel()
        viewModel.backUpTo(TARGET)
        assertEquals(1, viewModel.ready().backupError?.attempt)

        viewModel.onRestoreClick()
        assertEquals(SettingsEffect.PickRestoreFile, effects.last())
        assertTrue(viewModel.backupState.value.pickerOpen)
        viewModel.onBackupRetry()
        assertEquals(listOf(TARGET, TARGET), backupRepository.targets)
        assertEquals(2, viewModel.ready().backupError?.attempt)
    }

    private companion object {
        const val SUGGESTED_NAME = "Frameloop-backup-2026-11-21.frameloop"
        const val TARGET = "content://t/1"
        const val RESTORE_SOURCE = "content://t/9"
    }
}
