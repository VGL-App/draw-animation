package com.vgl.draw.animation.feature.projects

import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.backup.BackupExportFailure
import com.vgl.draw.animation.core.project.backup.BackupExportResult
import com.vgl.draw.animation.core.project.backup.BackupSummary
import com.vgl.draw.animation.core.project.backup.RestoreFailure
import com.vgl.draw.animation.core.project.backup.RestoreProgress
import com.vgl.draw.animation.core.project.backup.RestoreResult
import com.vgl.draw.animation.core.project.model.ProjectId
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

/**
 * Backing up one project and restoring a file in [ProjectsViewModel] (plan T-013, section 4). State is collected in
 * `backgroundScope` and waited for with `runCurrent()`, never `advanceUntilIdle()` (L-005).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BackupRestoreViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeProjectsRepository()
    private var flags = FakeFeatureFlags()
    private val analytics = NoAnalytics()

    private val walkItem = readableItem(1, name = "Walk cycle", frames = 24)
    private val ballItem = readableItem(3, name = "Bouncing ball", frames = 48)

    private fun viewModel() = ProjectsViewModel(
        repository = repository,
        featureFlags = flags,
        analytics = analytics,
        logger = RecordingAppLogger(),
    )

    /** Collects uiState and menuState in the background, as the route does. */
    private fun TestScope.started(): ProjectsViewModel {
        val viewModel = viewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        backgroundScope.launch { viewModel.menuState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun TestScope.effectsOf(viewModel: ProjectsViewModel): MutableList<ProjectsEffect> {
        val effects = mutableListOf<ProjectsEffect>()
        backgroundScope.launch { viewModel.effects.collect { effects += it } }
        runCurrent()
        return effects
    }

    private fun ProjectsViewModel.cards(): List<ProjectCardUi> = (uiState.value as ProjectsUiState.List).cards

    private fun ProjectsViewModel.card(id: ProjectId): ProjectCardUi = cards().first { it.id == id }

    private fun ProjectsViewModel.backup(): BackupUi = menuState.value.backup

    private fun TestScope.openMenu(viewModel: ProjectsViewModel, id: ProjectId): ProjectCardUi {
        val card = viewModel.card(id)
        viewModel.onProjectLongClick(card)
        runCurrent()
        assertEquals(ProjectsOverlay.Menu(card), viewModel.menuState.value.overlay)
        return card
    }

    /** Starts the backup of Walk cycle to [URI_1] and checks it is being written (the repository is held). */
    private fun TestScope.startWalkBackup(viewModel: ProjectsViewModel): CompletableDeferred<Unit> {
        val gate = CompletableDeferred<Unit>()
        repository.backUpGate = gate
        viewModel.onBackupFileChosen(WALK, "Walk cycle", URI_1)
        runCurrent()
        assertEquals(BackupUi.Writing(WALK, "Walk cycle"), viewModel.backup())
        return gate
    }

    private fun exportEvent(count: Int) = AnalyticsEvent(
        "backup_export",
        mapOf("source" to "projects", "project_count" to "$count"),
    )

    private fun restoreEvent(source: String, count: Int) = AnalyticsEvent(
        "backup_restore",
        mapOf("source" to source, "project_count" to "$count"),
    )

    private fun summary(name: String? = "Walk cycle", count: Int = 1, frames: Int = 120) =
        BackupSummary(projectCount = count, projectName = name, totalFrames = frames)

    // --- Backup (KB-8) ---

    @Test
    fun backupChosen_success_showsSavedAndLogsEvent() = runTest {
        repository.projects.value = listOf(walkItem)
        val viewModel = started()
        val effects = effectsOf(viewModel)
        assertTrue(analytics.events.isEmpty())

        viewModel.onBackupFileChosen(WALK, "Walk cycle", URI_1)
        runCurrent()

        assertEquals(listOf(WALK to URI_1), repository.backUps)
        assertEquals(listOf<ProjectsEffect>(ProjectsEffect.ShowMessage(ProjectsMessage.BACKUP_SAVED)), effects)
        assertEquals(listOf(exportEvent(1)), analytics.events)
        assertEquals(BackupUi.None, viewModel.backup())
    }

    @Test
    fun backupChosen_failure_staysFailedNoEvent() = runTest {
        repository.projects.value = listOf(walkItem)
        val expected = mapOf(
            BackupExportFailure.NO_SPACE to BackupErrorKind.WRITE_FAILED,
            BackupExportFailure.WRITE_FAILED to BackupErrorKind.WRITE_FAILED,
            BackupExportFailure.TOO_LARGE to BackupErrorKind.TOO_LARGE,
            BackupExportFailure.NOTHING_TO_EXPORT to BackupErrorKind.UNREADABLE,
        )
        assertEquals(BackupExportFailure.entries.toSet(), expected.keys)
        for ((reason, kind) in expected) {
            repository.backUpResult = BackupExportResult.Failure(reason)
            val viewModel = started()
            val effects = effectsOf(viewModel)
            viewModel.onBackupFileChosen(WALK, "Walk cycle", URI_1)
            runCurrent()
            val backup = viewModel.backup()
            assertTrue("$reason: $backup", backup is BackupUi.Failed)
            backup as BackupUi.Failed
            assertEquals(reason.name, kind, backup.kind)
            assertEquals(WALK, backup.id)
            assertEquals(URI_1, backup.target)
            assertEquals(reason.name, emptyList<ProjectsEffect>(), effects)
        }
        assertEquals(4, repository.backUps.size)
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun backupRetry_writesSameUriAgain() = runTest {
        repository.projects.value = listOf(walkItem)
        repository.backUpResults += BackupExportResult.Failure(BackupExportFailure.WRITE_FAILED)
        val viewModel = started()
        val effects = effectsOf(viewModel)
        viewModel.onBackupFileChosen(WALK, "Walk cycle", URI_1)
        runCurrent()
        assertTrue(viewModel.backup() is BackupUi.Failed)
        assertTrue(analytics.events.isEmpty())

        viewModel.onBackupRetry()
        runCurrent()

        assertEquals(listOf(WALK to URI_1, WALK to URI_1), repository.backUps)
        assertEquals(BackupUi.None, viewModel.backup())
        assertEquals(listOf<ProjectsEffect>(ProjectsEffect.ShowMessage(ProjectsMessage.BACKUP_SAVED)), effects)
        assertEquals(listOf(exportEvent(1)), analytics.events)
    }

    @Test
    fun backupErrorDismissed_returnsToNone() = runTest {
        repository.projects.value = listOf(walkItem)
        repository.backUpResult = BackupExportResult.Failure(BackupExportFailure.NO_SPACE)
        val viewModel = started()
        viewModel.onBackupFileChosen(WALK, "Walk cycle", URI_1)
        runCurrent()
        assertTrue(viewModel.backup() is BackupUi.Failed)

        viewModel.onBackupErrorDismissed()
        runCurrent()
        assertEquals(BackupUi.None, viewModel.backup())
        assertEquals(1, repository.backUps.size)
    }

    @Test
    fun menuBackUp_whileOneOpen_noEffect() = runTest {
        repository.projects.value = listOf(walkItem, ballItem)
        repository.backUpResult = BackupExportResult.Failure(BackupExportFailure.WRITE_FAILED)
        val viewModel = started()
        val effects = effectsOf(viewModel)
        val gate = startWalkBackup(viewModel)

        openMenu(viewModel, BALL)
        viewModel.onMenuBackUp()
        runCurrent()
        assertEquals(ProjectsOverlay.None, viewModel.menuState.value.overlay)
        assertTrue("while writing: $effects", effects.none { it is ProjectsEffect.BackUpProject })

        gate.complete(Unit)
        runCurrent()
        assertTrue(viewModel.backup() is BackupUi.Failed)
        openMenu(viewModel, BALL)
        viewModel.onMenuBackUp()
        runCurrent()
        assertEquals(ProjectsOverlay.None, viewModel.menuState.value.overlay)
        assertTrue("while failed: $effects", effects.none { it is ProjectsEffect.BackUpProject })

        // Control: once the error is answered, the backup starts.
        viewModel.onBackupErrorDismissed()
        openMenu(viewModel, BALL)
        viewModel.onMenuBackUp()
        runCurrent()
        assertEquals(ProjectsEffect.BackUpProject(BALL, "Bouncing ball"), effects.last())
    }

    @Test
    fun backupChosen_whileOneOpen_tellsUser() = runTest {
        repository.projects.value = listOf(walkItem, ballItem)
        val viewModel = started()
        val effects = effectsOf(viewModel)
        startWalkBackup(viewModel)

        viewModel.onBackupFileChosen(BALL, "Bouncing ball", URI_2)
        runCurrent()
        assertEquals(1, repository.backUps.size)
        assertEquals(listOf<ProjectsEffect>(ProjectsEffect.ShowMessage(ProjectsMessage.BACKUP_NOT_SAVED)), effects)
        assertEquals(BackupUi.Writing(WALK, "Walk cycle"), viewModel.backup())
    }

    @Test
    fun delete_whileBackingUp_blocked() = runTest {
        repository.projects.value = listOf(walkItem, ballItem)
        repository.backUpResult = BackupExportResult.Failure(BackupExportFailure.WRITE_FAILED)
        val viewModel = started()
        val gate = startWalkBackup(viewModel)

        openMenu(viewModel, WALK)
        viewModel.onMenuDelete()
        runCurrent()
        assertTrue(viewModel.menuState.value.overlay !is ProjectsOverlay.ConfirmDelete)
        viewModel.onDeleteConfirm()
        runCurrent()
        assertEquals(emptyList<ProjectId>(), repository.deleteCalls)

        // Another project can be deleted meanwhile.
        openMenu(viewModel, BALL)
        viewModel.onMenuDelete()
        runCurrent()
        assertTrue(viewModel.menuState.value.overlay is ProjectsOverlay.ConfirmDelete)
        viewModel.onDeleteConfirm()
        runCurrent()
        assertEquals(listOf(BALL), repository.deleteCalls)

        // Failed and not answered yet: still blocked.
        gate.complete(Unit)
        runCurrent()
        assertTrue(viewModel.backup() is BackupUi.Failed)
        openMenu(viewModel, WALK)
        viewModel.onMenuDelete()
        runCurrent()
        assertTrue(viewModel.menuState.value.overlay !is ProjectsOverlay.ConfirmDelete)
        viewModel.onDeleteConfirm()
        runCurrent()
        assertEquals(listOf(BALL), repository.deleteCalls)

        // Control: no backup open, the delete goes through.
        viewModel.dismissOverlay()
        viewModel.onBackupErrorDismissed()
        openMenu(viewModel, WALK)
        viewModel.onMenuDelete()
        runCurrent()
        viewModel.onDeleteConfirm()
        runCurrent()
        assertEquals(listOf(BALL, WALK), repository.deleteCalls)
    }

    @Test
    fun deleteDialogOpen_backupStarts_closes() = runTest {
        repository.projects.value = listOf(walkItem)
        val viewModel = started()
        openMenu(viewModel, WALK)
        viewModel.onMenuDelete()
        runCurrent()
        assertTrue(viewModel.menuState.value.overlay is ProjectsOverlay.ConfirmDelete)

        startWalkBackup(viewModel)
        assertEquals(ProjectsOverlay.None, viewModel.menuState.value.overlay)
    }

    @Test
    fun open_whileBackingUp_showsMessage() = runTest {
        repository.projects.value = listOf(walkItem)
        val viewModel = started()
        val effects = effectsOf(viewModel)
        val gate = startWalkBackup(viewModel)

        viewModel.onProjectClick(viewModel.card(WALK))
        runCurrent()
        assertEquals(listOf<ProjectsEffect>(ProjectsEffect.ShowMessage(ProjectsMessage.BACKUP_RUNNING)), effects)

        // Control: once written, the project opens.
        gate.complete(Unit)
        runCurrent()
        effects.clear()
        viewModel.onProjectClick(viewModel.card(WALK))
        runCurrent()
        assertEquals(listOf<ProjectsEffect>(ProjectsEffect.OpenProject(WALK)), effects)
    }

    @Test
    fun rename_whileBackingUp_works() = runTest {
        repository.projects.value = listOf(walkItem)
        val viewModel = started()
        startWalkBackup(viewModel)
        openMenu(viewModel, WALK)
        viewModel.onMenuRename()
        runCurrent()
        viewModel.onRenameConfirm("Run cycle")
        runCurrent()
        assertEquals(1, repository.renameCalls.size)
    }

    @Test
    fun backupChosen_whileRunning_isWritingThenNone() = runTest {
        repository.projects.value = listOf(walkItem)
        val viewModel = started()
        assertEquals(BackupUi.None, viewModel.backup())
        val gate = startWalkBackup(viewModel)
        gate.complete(Unit)
        runCurrent()
        assertEquals(BackupUi.None, viewModel.backup())
    }

    // --- Restore (KB-9, KB-10) ---

    @Test
    fun startRestore_beforeManifest_showsUnknownSummary() = runTest {
        repository.restoreGate = CompletableDeferred()
        val viewModel = started()
        assertEquals(RestoreUi.None, viewModel.restoreState.value)

        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        val state = viewModel.restoreState.value
        assertTrue("$state", state is RestoreUi.Restoring)
        state as RestoreUi.Restoring
        assertEquals(false, state.summaryKnown)
        assertEquals(0, state.doneFrames)
        assertEquals(listOf(URI_1), repository.restores)
    }

    @Test
    fun startRestore_progress_updatesState() = runTest {
        repository.restoreProgress = listOf(RestoreProgress(summary(), 72))
        repository.restoreGate = CompletableDeferred()
        val viewModel = started()
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        assertEquals(RestoreUi.Restoring("Walk cycle", 1, 72, 120, true), viewModel.restoreState.value)
    }

    @Test
    fun restoreSuccess_closesLogsEventAndScrollsToTop() = runTest {
        repository.projects.value = listOf(walkItem)
        val gate = CompletableDeferred<Unit>()
        repository.restoreGate = gate
        repository.beforeRestoreResult = { repository.addOnTop(NEW_N) }
        repository.restoreResult = RestoreResult.Success(listOf(NEW))
        val viewModel = started()
        val effects = effectsOf(viewModel)
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        assertTrue(viewModel.restoreState.value is RestoreUi.Restoring)

        gate.complete(Unit)
        runCurrent()
        assertEquals(RestoreUi.None, viewModel.restoreState.value)
        assertEquals(listOf(restoreEvent("projects", 1)), analytics.events)
        assertEquals(listOf<ProjectsEffect>(ProjectsEffect.ScrollToTop), effects)
        assertEquals(listOf(NEW, WALK), viewModel.cards().map { it.id })
    }

    @Test
    fun restoreSuccess_returnsAtOnce_closes() = runTest {
        repository.restoreResult = RestoreResult.Success(listOf(NEW))
        repository.beforeRestoreResult = { repository.addOnTop(NEW_N) }
        val viewModel = started()
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        assertEquals(RestoreUi.None, viewModel.restoreState.value)
        assertEquals(listOf(restoreEvent("projects", 1)), analytics.events)
    }

    @Test
    fun restoreSuccess_many_logsCount() = runTest {
        repository.restoreResult =
            RestoreResult.Success(listOf(testProjectId(41), testProjectId(42), testProjectId(43)))
        repository.beforeRestoreResult = { repository.addOnTop(41, 42, 43) }
        val viewModel = started()
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        assertEquals(listOf(restoreEvent("projects", 3)), analytics.events)
    }

    @Test
    fun restoreProgress_afterCancel_staysClosed() = runTest {
        repository.restoreGate = CompletableDeferred()
        val viewModel = started()
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        val first = repository.lastOnProgress!!
        first(RestoreProgress(summary(), 72))
        // Control: progress of the running restore is shown.
        assertEquals(RestoreUi.Restoring("Walk cycle", 1, 72, 120, true), viewModel.restoreState.value)

        viewModel.onRestoreCancel()
        assertEquals(RestoreUi.None, viewModel.restoreState.value)
        assertThrowsCancellation { first(RestoreProgress(summary(), 73)) }
        assertEquals(RestoreUi.None, viewModel.restoreState.value)

        viewModel.startRestore(URI_2, RestoreSource.PROJECTS)
        runCurrent()
        val second = viewModel.restoreState.value
        assertTrue("$second", second is RestoreUi.Restoring && !second.summaryKnown)
        assertThrowsCancellation { first(RestoreProgress(summary(), 74)) }
        assertEquals(second, viewModel.restoreState.value)
    }

    @Test
    fun restoreCancel_finishedAnyway_deletesNewProjects() = runTest {
        repository.projects.value = listOf(walkItem)
        val viewModel = started()
        val effects = effectsOf(viewModel)

        // Control: not cancelled, nothing is deleted.
        repository.restoreResult = RestoreResult.Success(listOf(testProjectId(50)))
        repository.beforeRestoreResult = { repository.addOnTop(50) }
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        assertEquals(1, analytics.events.size)
        assertEquals(emptyList<ProjectId>(), repository.deleteCalls)
        val before = repository.projects.value
        effects.clear()

        val gate = CompletableDeferred<Unit>()
        repository.restoreGate = gate
        repository.restoreResult = RestoreResult.Success(listOf(NEW_1, NEW_2))
        repository.beforeRestoreResult = { repository.addOnTop(NEW_1_N, NEW_2_N) }
        viewModel.startRestore(URI_2, RestoreSource.PROJECTS)
        runCurrent()
        assertTrue(viewModel.restoreState.value is RestoreUi.Restoring)
        viewModel.onRestoreCancel()
        assertEquals(RestoreUi.None, viewModel.restoreState.value)

        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(NEW_1, NEW_2), repository.deleteCalls)
        assertEquals(before, repository.projects.value)
        assertEquals(1, analytics.events.size)
        assertTrue("$effects", effects.none { it == ProjectsEffect.ScrollToTop })
        assertEquals(RestoreUi.None, viewModel.restoreState.value)
    }

    @Test
    fun restoreCancel_deletesOnlyItsOwnProjects() = runTest {
        repository.projects.value = listOf(walkItem)
        val gateA = CompletableDeferred<Unit>()
        repository.restoreHandlers += {
            gateA.await()
            repository.addOnTop(A_1_N)
            RestoreResult.Success(listOf(A_1))
        }
        repository.restoreHandlers += {
            repository.addOnTop(B_1_N)
            RestoreResult.Success(listOf(B_1))
        }
        val viewModel = started()
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        viewModel.onRestoreCancel()

        // A copy and another restore land before A ends.
        openMenu(viewModel, WALK)
        viewModel.onMenuDuplicate()
        runCurrent()
        viewModel.startRestore(URI_2, RestoreSource.PROJECTS)
        runCurrent()
        assertEquals(RestoreUi.None, viewModel.restoreState.value)
        assertEquals(1, analytics.events.size)

        gateA.complete(Unit)
        runCurrent()
        assertEquals(listOf(A_1), repository.deleteCalls)
        val ids = repository.projects.value.map { it.id }
        assertTrue("$ids", B_1 in ids && WALK in ids && A_1 !in ids)
        assertEquals("$ids", 3, ids.size)
    }

    @Test
    fun restoreFromEmpty_endsInList() = runTest {
        repository.restoreResult = RestoreResult.Success(listOf(NEW))
        repository.beforeRestoreResult = { repository.addOnTop(NEW_N) }
        repository.restoreGate = CompletableDeferred()
        val viewModel = started()
        assertTrue(viewModel.uiState.value is ProjectsUiState.Empty)
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        repository.restoreGate!!.complete(Unit)
        runCurrent()
        assertEquals(listOf(NEW), viewModel.cards().map { it.id })
        assertEquals(RestoreUi.None, viewModel.restoreState.value)
    }

    @Test
    fun restoreSameProject_keepsBothCards() = runTest {
        repository.projects.value = listOf(walkItem)
        repository.restoreResult = RestoreResult.Success(listOf(NEW))
        repository.beforeRestoreResult = {
            val copy = walkItem.project.copy(id = NEW, updatedAtMillis = 10_000L)
            repository.projects.value = listOf(walkItem.copy(project = copy)) + repository.projects.value
        }
        val viewModel = started()
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        assertEquals(listOf(NEW, WALK), viewModel.cards().map { it.id })
        assertEquals(listOf("Walk cycle", "Walk cycle"), viewModel.cards().map { it.name })
        assertEquals(1, analytics.events.size)
    }

    @Test
    fun restoreFailure_mapsEveryReason() = runTest {
        repository.projects.value = listOf(walkItem)
        val before = repository.projects.value
        val viewModel = started()
        for (reason in RestoreFailure.entries) {
            repository.restoreResult = RestoreResult.Failure(reason)
            viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
            runCurrent()
            val expected = RestoreUi.Error(RestoreErrorKind.valueOf(reason.name), RestoreSource.PROJECTS)
            assertEquals(expected, viewModel.restoreState.value)
            viewModel.onRestoreErrorClose()
        }
        assertEquals(RestoreFailure.entries.size, repository.restores.size)
        assertTrue(analytics.events.isEmpty())
        assertEquals(before, repository.projects.value)
    }

    @Test
    fun restoreErrorClose_returnsToNone() = runTest {
        repository.restoreResult = RestoreResult.Failure(RestoreFailure.NOT_A_BACKUP)
        val viewModel = started()
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        assertTrue(viewModel.restoreState.value is RestoreUi.Error)
        viewModel.onRestoreErrorClose()
        assertEquals(RestoreUi.None, viewModel.restoreState.value)
    }

    @Test
    fun restoreChooseAnother_emitsPickWithSameSource() = runTest {
        repository.restoreResult = RestoreResult.Failure(RestoreFailure.NOT_A_BACKUP)
        val viewModel = started()
        val effects = effectsOf(viewModel)
        viewModel.startRestore(URI_1, RestoreSource.SETTINGS)
        runCurrent()
        assertEquals(
            RestoreUi.Error(RestoreErrorKind.NOT_A_BACKUP, RestoreSource.SETTINGS),
            viewModel.restoreState.value,
        )
        viewModel.onRestoreChooseAnother()
        runCurrent()
        assertEquals(RestoreUi.None, viewModel.restoreState.value)
        assertEquals(listOf<ProjectsEffect>(ProjectsEffect.PickRestoreFile(RestoreSource.SETTINGS)), effects)
    }

    @Test
    fun restore_withFinishedFlagFlows_completes() = runTest {
        flags = FakeFeatureFlags(finished = true)
        repository.restoreResult = RestoreResult.Success(listOf(NEW))
        repository.beforeRestoreResult = { repository.addOnTop(NEW_N) }
        val viewModel = started()
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        assertEquals(RestoreUi.None, viewModel.restoreState.value)
        assertEquals(listOf(restoreEvent("projects", 1)), analytics.events)
    }

    @Test
    fun restoreSuccess_listWithoutNew_noScrollAfterWait() = runTest {
        repository.projects.value = listOf(walkItem)
        repository.restoreResult = RestoreResult.Success(listOf(NEW))
        val viewModel = started()
        val effects = effectsOf(viewModel)
        viewModel.startRestore(URI_1, RestoreSource.PROJECTS)
        runCurrent()
        advanceTimeBy(ProjectsViewModel.SCROLL_WAIT_MILLIS + 1)
        runCurrent()
        assertTrue("$effects", effects.none { it == ProjectsEffect.ScrollToTop })
        assertEquals(RestoreUi.None, viewModel.restoreState.value)
        assertEquals(1, analytics.events.size)
    }

    private suspend fun assertThrowsCancellation(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            return
        }
        fail("expected a CancellationException")
    }

    private companion object {
        val WALK: ProjectId = testProjectId(1)
        val BALL: ProjectId = testProjectId(3)
        const val NEW_N = 40
        val NEW: ProjectId = testProjectId(NEW_N)
        const val NEW_1_N = 61
        const val NEW_2_N = 62
        val NEW_1: ProjectId = testProjectId(NEW_1_N)
        val NEW_2: ProjectId = testProjectId(NEW_2_N)
        const val A_1_N = 71
        const val B_1_N = 72
        val A_1: ProjectId = testProjectId(A_1_N)
        val B_1: ProjectId = testProjectId(B_1_N)
        const val URI_1 = "content://t/1"
        const val URI_2 = "content://t/2"
    }
}
