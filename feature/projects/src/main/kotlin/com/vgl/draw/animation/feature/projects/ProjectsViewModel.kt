package com.vgl.draw.animation.feature.projects

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.backup.BackupExportFailure
import com.vgl.draw.animation.core.project.backup.BackupExportResult
import com.vgl.draw.animation.core.project.backup.RestoreFailure
import com.vgl.draw.animation.core.project.backup.RestoreProgress
import com.vgl.draw.animation.core.project.backup.RestoreResult
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.repository.ProjectFailure
import com.vgl.draw.animation.core.project.repository.ProjectListItem
import com.vgl.draw.animation.core.project.repository.ProjectNames
import com.vgl.draw.animation.core.project.repository.ProjectResult
import com.vgl.draw.animation.feature.projects.data.ProjectsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The project list (spec projects, KB-1, KB-2, KB-11, KB-13). Flags are observed, never read once (ADR-0003).
 * Analytics: `backup_export` and `backup_restore` on success only (spec section 6), never a name or a uri.
 *
 * Thumbnails are kept here, not in the repository: at most [THUMBNAIL_CACHE_SIZE] images, least recently used dropped
 * first, keyed by (id, updatedAtMillis) so an edited project loads its new image. Images of projects no longer in the
 * list are dropped each time the list changes, on the same collection as [uiState] (no second collector).
 *
 * The project menu (spec projects, KB-4 to KB-7) lives here too, so it survives a configuration change (KB-12). The
 * list is read once for [uiState] and [menuState] through a shared flow.
 *
 * Backing up one project (KB-8) and restoring a file (KB-9, KB-10) live here too, in [ProjectsMenuState.backup] and
 * [restoreState]: one backup at a time for the screen, so a result never covers another project's error. A running
 * restore is not saved: when the process dies, the store drops its staging folder on the next start.
 */
@HiltViewModel
class ProjectsViewModel @Inject constructor(
    private val repository: ProjectsRepository,
    private val featureFlags: FeatureFlags,
    private val analytics: Analytics,
    private val logger: AppLogger,
) : ViewModel() {
    // The editor flag at this moment, read when a card is tapped. Set inside the combine of uiState.
    @Volatile
    private var editorEnabled = false

    private val lock = Any()
    private val cache = LinkedHashMap<ThumbnailKey, ImageBitmap?>(16, 0.75f, true)
    private val loading = mutableMapOf<ThumbnailKey, Job>()
    private val _thumbnails = MutableStateFlow<Map<ProjectId, ImageBitmap?>>(emptyMap())
    val thumbnails: StateFlow<Map<ProjectId, ImageBitmap?>> = _thumbnails.asStateFlow()

    private val effectChannel = Channel<ProjectsEffect>(Channel.BUFFERED)
    val effects: Flow<ProjectsEffect> = effectChannel.receiveAsFlow()

    private var lastLogged: String? = null

    // One read of the repository for the list and the menu; stops as soon as nobody collects (the 5 s wait is in the
    // stateIn of uiState and menuState).
    private val items = repository.items
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(), replay = 1)

    // The source of truth of the menu: the functions below read and write it, also when nobody collects menuState.
    private val _menuState = MutableStateFlow(ProjectsMenuState())

    /** The menu and its dialogs. Collecting it also closes a menu whose project left the list. */
    val menuState: StateFlow<ProjectsMenuState> = _menuState
        .combine(items.onEach(::closeOverlayIfCardMissing)) { menu, _ -> menu }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ProjectsMenuState(),
        )

    val uiState: StateFlow<ProjectsUiState> = combine(
        items.onEach(::retainThumbnails),
        featureFlags.enabled(FeatureFlag.PROJECTS),
        featureFlags.enabled(FeatureFlag.LESSONS),
        featureFlags.enabled(FeatureFlag.SETTINGS),
        featureFlags.enabled(FeatureFlag.EDITOR),
    ) { items, projectsOn, lessonsOn, settingsOn, editorOn ->
        editorEnabled = editorOn
        when {
            !projectsOn -> ProjectsUiState.Disabled
            items.isEmpty() -> ProjectsUiState.Empty(showLessonButton = lessonsOn, showSettingsButton = settingsOn)
            else -> ProjectsUiState.List(items.map(::toCard), showSettingsButton = settingsOn)
        }.also(::logState)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = ProjectsUiState.Loading,
    )

    fun onProjectClick(card: ProjectCardUi) {
        val effect = when {
            !card.readable -> {
                logger.info(LOG_TAG, "Unreadable project tapped")
                ProjectsEffect.ShowCannotOpen
            }
            // Editing could remove frames the backup has not read yet.
            (_menuState.value.backup as? BackupUi.Writing)?.id == card.id -> {
                logger.info(LOG_TAG, "Open blocked: backup running")
                ProjectsEffect.ShowMessage(ProjectsMessage.BACKUP_RUNNING)
            }
            editorEnabled -> ProjectsEffect.OpenProject(card.id)
            else -> ProjectsEffect.ShowComingSoon
        }
        effectChannel.trySend(effect)
    }

    /** Opens the project menu (KB-4). Ignored while a menu or dialog is open. */
    fun onProjectLongClick(card: ProjectCardUi) {
        if (_menuState.value.overlay != ProjectsOverlay.None) return
        _menuState.update { it.copy(overlay = ProjectsOverlay.Menu(card)) }
        logger.info(LOG_TAG, "Menu opened")
    }

    /** "Open": the same way as a tap on the card, with the editor flag of this moment. */
    fun onMenuOpen() {
        val card = menuCard() ?: return
        _menuState.update { it.copy(overlay = ProjectsOverlay.None) }
        onProjectClick(card)
    }

    fun onMenuRename() {
        val card = menuCard() ?: return
        if (!card.readable) return
        _menuState.update { it.copy(overlay = ProjectsOverlay.Rename(card)) }
    }

    /** Saves the new name (KB-5). A blank name is ignored; the same name closes the dialog without writing. */
    fun onRenameConfirm(name: String) {
        val state = _menuState.value
        val card = (state.overlay as? ProjectsOverlay.Rename)?.card ?: return
        if (name.isBlank() || state.busy) return
        if (ProjectNames.normalize(name) == card.name) {
            _menuState.update { it.copy(overlay = ProjectsOverlay.None) }
            return
        }
        _menuState.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                val result = repository.rename(card.id, name)
                _menuState.update { it.copy(overlay = ProjectsOverlay.None) }
                when (result) {
                    is ProjectResult.Success -> logger.info(LOG_TAG, "Rename done")
                    is ProjectResult.Failure -> {
                        logger.warn(LOG_TAG, "Rename failed: ${result.reason}")
                        val message = if (result.reason == ProjectFailure.NO_SPACE) {
                            ProjectsMessage.NO_SPACE
                        } else {
                            ProjectsMessage.RENAME_FAILED
                        }
                        effectChannel.trySend(ProjectsEffect.ShowMessage(message))
                    }
                }
            } finally {
                _menuState.update { it.copy(busy = false) }
            }
        }
    }

    /**
     * Copies the project of the open menu (KB-6). One copy at a time: while one runs, another is ignored. The copy
     * comes first in the list; once the list shows it, the grid scrolls to the top.
     */
    fun onMenuDuplicate() {
        val card = menuCard() ?: return
        _menuState.update { it.copy(overlay = ProjectsOverlay.None) }
        if (_menuState.value.duplicatingName != null || !card.readable) return
        _menuState.update { it.copy(duplicatingId = card.id, duplicatingName = card.name.orEmpty()) }
        logger.info(LOG_TAG, "Duplicate started")
        viewModelScope.launch {
            try {
                val result = repository.duplicate(card.id)
                // The "Duplicating…" message goes away before any result message shows.
                _menuState.update { it.copy(duplicatingId = null, duplicatingName = null) }
                when (result) {
                    is ProjectResult.Success -> {
                        logger.info(LOG_TAG, "Duplicate done")
                        // The repository sends the new list after duplicate returns: wait for the copy on top.
                        val shown = withTimeoutOrNull(SCROLL_WAIT_MILLIS) {
                            items.first { it.firstOrNull()?.id == result.value.id }
                        }
                        if (shown != null) effectChannel.trySend(ProjectsEffect.ScrollToTop)
                    }
                    is ProjectResult.Failure -> {
                        logger.warn(LOG_TAG, "Duplicate failed: ${result.reason}")
                        val message = if (result.reason == ProjectFailure.NO_SPACE) {
                            ProjectsMessage.NO_SPACE
                        } else {
                            ProjectsMessage.DUPLICATE_FAILED
                        }
                        effectChannel.trySend(ProjectsEffect.ShowMessage(message))
                    }
                }
            } finally {
                _menuState.update { it.copy(duplicatingId = null, duplicatingName = null) }
            }
        }
    }

    /**
     * Asks before deleting (KB-7), also for an unreadable project. While this project is copied or its backup is open the item is off;
     * a call anyway only closes the menu, as "Back up to a file" does when a backup is open.
     */
    fun onMenuDelete() {
        val card = menuCard() ?: return
        if (deleteBlocked(card.id)) {
            _menuState.update { it.copy(overlay = ProjectsOverlay.None) }
            return
        }
        _menuState.update { it.copy(overlay = ProjectsOverlay.ConfirmDelete(card)) }
    }

    fun onDeleteConfirm() {
        val state = _menuState.value
        val card = (state.overlay as? ProjectsOverlay.ConfirmDelete)?.card ?: return
        if (state.busy || deleteBlocked(card.id)) return
        _menuState.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                val result = repository.delete(card.id)
                _menuState.update { it.copy(overlay = ProjectsOverlay.None) }
                when (result) {
                    is ProjectResult.Success -> logger.info(LOG_TAG, "Delete done")
                    is ProjectResult.Failure -> {
                        logger.warn(LOG_TAG, "Delete failed: ${result.reason}")
                        effectChannel.trySend(ProjectsEffect.ShowMessage(ProjectsMessage.DELETE_FAILED))
                    }
                }
            } finally {
                _menuState.update { it.copy(busy = false) }
            }
        }
    }

    /**
     * "Back up to a file": the route opens the system picker to create the file. Only while no backup is open: the
     * picker creates an empty file as soon as a place is chosen, so a request must never be dropped after that.
     */
    fun onMenuBackUp() {
        val card = menuCard() ?: return
        val name = card.name ?: return
        _menuState.update { it.copy(overlay = ProjectsOverlay.None) }
        if (_menuState.value.backup != BackupUi.None) {
            logger.info(LOG_TAG, "Backup not started: one is open")
            return
        }
        effectChannel.trySend(ProjectsEffect.BackUpProject(card.id, name))
    }

    /**
     * The user chose where to write the backup of [id] (KB-8). A delete dialog of that project closes. When another
     * backup is open (it should not be: the menu item is off), the user is told this one was not saved.
     */
    fun onBackupFileChosen(id: ProjectId, name: String, uri: String) {
        if (_menuState.value.backup != BackupUi.None) {
            logger.warn(LOG_TAG, "Backup not started: one is open")
            effectChannel.trySend(ProjectsEffect.ShowMessage(ProjectsMessage.BACKUP_NOT_SAVED))
            return
        }
        _menuState.update { state ->
            val deleteOpen = (state.overlay as? ProjectsOverlay.ConfirmDelete)?.card?.id == id
            if (deleteOpen && !state.busy) state.copy(overlay = ProjectsOverlay.None) else state
        }
        writeBackup(id, name, uri)
    }

    /** "Retry" of a failed backup: writes the same file again (the picker's grant lasts while the process lives). */
    fun onBackupRetry() {
        val failed = _menuState.value.backup as? BackupUi.Failed ?: return
        if (failed.kind != BackupErrorKind.WRITE_FAILED) return
        logger.info(LOG_TAG, "Backup retried")
        writeBackup(failed.id, failed.name, failed.target)
    }

    /** The close button of a failed backup's message. */
    fun onBackupErrorDismissed() {
        if (_menuState.value.backup !is BackupUi.Failed) return
        _menuState.update { it.copy(backup = BackupUi.None) }
    }

    /** The system file picker could not be opened. */
    fun onPickerUnavailable() {
        logger.warn(LOG_TAG, "File picker unavailable")
        effectChannel.trySend(ProjectsEffect.ShowMessage(ProjectsMessage.PICKER_UNAVAILABLE))
    }

    private fun writeBackup(id: ProjectId, name: String, target: String) {
        _menuState.update { it.copy(backup = BackupUi.Writing(id, name)) }
        logger.info(LOG_TAG, "Backup started")
        viewModelScope.launch {
            when (val result = repository.backUp(id, target)) {
                is BackupExportResult.Success -> {
                    _menuState.update { it.copy(backup = BackupUi.None) }
                    logger.info(LOG_TAG, "Backup done")
                    analytics.log(
                        AnalyticsEvent(
                            EVENT_BACKUP_EXPORT,
                            mapOf(PARAM_SOURCE to SOURCE_PROJECTS, PARAM_PROJECT_COUNT to "${result.projectCount}"),
                        ),
                    )
                    effectChannel.trySend(ProjectsEffect.ShowMessage(ProjectsMessage.BACKUP_SAVED))
                }
                is BackupExportResult.Failure -> {
                    logger.warn(LOG_TAG, "Backup failed: ${result.reason}")
                    backupFailures++
                    val failed = BackupUi.Failed(id, name, target, errorKindOf(result.reason), backupFailures)
                    _menuState.update { it.copy(backup = failed) }
                }
            }
        }
    }

    // Grows with each failed write, so a retry that fails at once is a new state (BackupUi.Failed.attempt).
    private var backupFailures = 0

    /**
     * A project being copied stays: if the duplicate or the backup then fails, the original is all the user has.
     */
    private fun deleteBlocked(id: ProjectId): Boolean {
        val state = _menuState.value
        val backingUp = when (val backup = state.backup) {
            BackupUi.None -> false
            is BackupUi.Writing -> backup.id == id
            is BackupUi.Failed -> backup.id == id
        }
        val blocked = backingUp || state.duplicatingId == id
        if (blocked) logger.info(LOG_TAG, "Delete blocked: ${if (backingUp) "backup open" else "duplicate running"}")
        return blocked
    }

    private fun errorKindOf(reason: BackupExportFailure): BackupErrorKind = when (reason) {
        BackupExportFailure.NO_SPACE, BackupExportFailure.WRITE_FAILED -> BackupErrorKind.WRITE_FAILED
        BackupExportFailure.TOO_LARGE -> BackupErrorKind.TOO_LARGE
        BackupExportFailure.NOTHING_TO_EXPORT -> BackupErrorKind.UNREADABLE
    }

    private val _restoreState = MutableStateFlow<RestoreUi>(RestoreUi.None)

    /** The restore dialogs (KB-9, KB-10). Not saved: a running restore does not survive the process. */
    val restoreState: StateFlow<RestoreUi> = _restoreState.asStateFlow()

    // The number of the current restore. Raised by each start and each "Cancel"; a progress or a result of another
    // number belongs to a cancelled restore. Written on the main thread, read on the IO thread of the progress.
    @Volatile
    private var restoreRun = 0

    /**
     * Restores the file at [source] (a picker uri) as new projects (KB-9). The dialog shows at once, before the file's
     * summary is read. Ignored while a restore runs.
     */
    fun startRestore(source: String, origin: RestoreSource) {
        if (_restoreState.value is RestoreUi.Restoring) {
            logger.info(LOG_TAG, "Restore not started: one is running")
            return
        }
        val run = ++restoreRun
        _restoreState.value = RestoreUi.Restoring(
            projectName = null,
            projectCount = 0,
            doneFrames = 0,
            totalFrames = 0,
            summaryKnown = false,
        )
        logger.info(LOG_TAG, "Restore started")
        viewModelScope.launch {
            val result = repository.restore(source) { progress -> onRestoreProgress(run, progress) }
            if (run != restoreRun) {
                removeAfterCancel(result)
                return@launch
            }
            when (result) {
                is RestoreResult.Success -> onRestored(result.projectIds, origin)
                is RestoreResult.Failure -> {
                    logger.warn(LOG_TAG, "Restore failed: ${result.reason}")
                    _restoreState.value = RestoreUi.Error(errorKindOf(result.reason), origin)
                }
            }
        }
    }

    /** Runs on the IO dispatcher. A cancelled restore stops here: core then drops what it staged. */
    private fun onRestoreProgress(run: Int, progress: RestoreProgress) {
        if (run != restoreRun) throw CancellationException("Restore cancelled")
        _restoreState.update { state ->
            if (run == restoreRun && state is RestoreUi.Restoring) {
                RestoreUi.Restoring(
                    projectName = progress.summary.projectName,
                    projectCount = progress.summary.projectCount,
                    doneFrames = progress.doneFrames,
                    totalFrames = progress.summary.totalFrames,
                    summaryKnown = true,
                )
            } else {
                state
            }
        }
    }

    private suspend fun onRestored(ids: List<ProjectId>, origin: RestoreSource) {
        _restoreState.value = RestoreUi.None
        logger.info(LOG_TAG, "Restore done: ${ids.size} projects")
        val source = if (origin == RestoreSource.SETTINGS) SOURCE_SETTINGS else SOURCE_PROJECTS
        analytics.log(
            AnalyticsEvent(EVENT_BACKUP_RESTORE, mapOf(PARAM_SOURCE to source, PARAM_PROJECT_COUNT to "${ids.size}")),
        )
        // The new projects come first in the list (core dates them now); the list may arrive after the result.
        val restored = ids.toSet()
        val shown = withTimeoutOrNull(SCROLL_WAIT_MILLIS) {
            items.firstOrNull { it.firstOrNull()?.id in restored }
        }
        if (shown != null) effectChannel.trySend(ProjectsEffect.ScrollToTop)
    }

    /**
     * A cancelled restore that got past its last progress call finished anyway: its own projects are deleted, so the
     * list is as before "Cancel".
     */
    private suspend fun removeAfterCancel(result: RestoreResult) {
        val ids = (result as? RestoreResult.Success)?.projectIds ?: return
        for (id in ids) {
            val removed = repository.delete(id)
            if (removed is ProjectResult.Failure) {
                logger.warn(
                    LOG_TAG,
                    "Restored project not removed: ${removed.reason}",
                )
            }
        }
        logger.info(LOG_TAG, "Restored projects removed after cancel")
    }

    private fun errorKindOf(reason: RestoreFailure): RestoreErrorKind = when (reason) {
        RestoreFailure.NOT_A_BACKUP -> RestoreErrorKind.NOT_A_BACKUP
        RestoreFailure.NEWER_VERSION -> RestoreErrorKind.NEWER_VERSION
        RestoreFailure.NO_SPACE -> RestoreErrorKind.NO_SPACE
        RestoreFailure.WRITE_FAILED -> RestoreErrorKind.WRITE_FAILED
    }

    /**
     * "Cancel" or Back of the restoring dialog: closes it at once. The coroutine is not cancelled (core writes the
     * projects in a part that cannot be cancelled, and cancelling there would lose their ids): the restore stops at
     * its next progress call, or [removeAfterCancel] deletes what it made.
     */
    fun onRestoreCancel() {
        if (_restoreState.value !is RestoreUi.Restoring) return
        restoreRun++
        _restoreState.value = RestoreUi.None
        logger.info(LOG_TAG, "Restore cancelled")
    }

    /** "Close" of the restore error. */
    fun onRestoreErrorClose() {
        if (_restoreState.value !is RestoreUi.Error) return
        _restoreState.value = RestoreUi.None
    }

    /** "Choose another file" of the restore error: the picker opens again for the same source. */
    fun onRestoreChooseAnother() {
        val error = _restoreState.value as? RestoreUi.Error ?: return
        _restoreState.value = RestoreUi.None
        effectChannel.trySend(ProjectsEffect.PickRestoreFile(error.source))
    }

    /** Back, a tap outside, a swipe down or "Cancel". Ignored while a rename or delete is written. */
    fun dismissOverlay() {
        if (_menuState.value.busy) return
        _menuState.update { it.copy(overlay = ProjectsOverlay.None) }
    }

    private fun menuCard(): ProjectCardUi? = (_menuState.value.overlay as? ProjectsOverlay.Menu)?.card

    /** The project of the open menu or dialog left the list (deleted elsewhere): close it. */
    private fun closeOverlayIfCardMissing(items: List<ProjectListItem>) {
        _menuState.update { state ->
            val card = when (val overlay = state.overlay) {
                ProjectsOverlay.None -> return@update state
                is ProjectsOverlay.Menu -> overlay.card
                is ProjectsOverlay.Rename -> overlay.card
                is ProjectsOverlay.ConfirmDelete -> overlay.card
            }
            if (state.busy || items.any { it.id == card.id }) state else state.copy(overlay = ProjectsOverlay.None)
        }
    }

    /** The card is on screen: loads its thumbnail unless it is in memory or loading. Unreadable cards get none. */
    fun onThumbnailNeeded(card: ProjectCardUi, maxWidthPx: Int) {
        if (!card.readable) return
        val key = ThumbnailKey(card.id, card.updatedAtMillis)
        synchronized(lock) {
            if (cache.containsKey(key)) {
                cache[key] // Marks the image as recently used.
                return
            }
            if (loading.containsKey(key)) return
            // A load of an older version of this project must not finish later and replace the newer image.
            loading.entries.removeAll { (other, job) ->
                (other.id == key.id && other != key).also { older -> if (older) job.cancel() }
            }
            // Lazy: on an immediate dispatcher the body could finish before the job is stored, leaving a stale entry.
            val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
                val image = repository.thumbnail(card.id, maxWidthPx)
                if (image == null) logger.warn(LOG_TAG, "Thumbnail not loaded")
                synchronized(lock) {
                    // Removed from loading: replaced by a newer version or the project left the list.
                    if (loading.remove(key) == null) return@launch
                    cache.keys.removeAll { it.id == key.id && it != key }
                    cache[key] = image
                    while (cache.size > THUMBNAIL_CACHE_SIZE) cache.remove(cache.keys.first())
                    publishThumbnails()
                }
            }
            loading[key] = job
            job.start()
        }
    }

    /** Drops images and loads of projects that left the list (deleted projects keep no image). */
    private fun retainThumbnails(items: List<ProjectListItem>) {
        val ids = items.mapTo(HashSet()) { it.id }
        synchronized(lock) {
            cache.keys.removeAll { it.id !in ids }
            loading.entries.removeAll { (key, job) ->
                (key.id !in ids).also { gone -> if (gone) job.cancel() }
            }
            publishThumbnails()
        }
    }

    // Called under [lock]. Iterating does not change the access order.
    private fun publishThumbnails() {
        _thumbnails.value = cache.entries.associate { it.key.id to it.value }
    }

    private fun toCard(item: ProjectListItem): ProjectCardUi = when (item) {
        is ProjectListItem.Readable -> ProjectCardUi(
            id = item.id,
            name = item.project.name,
            frameCount = item.project.frames.size,
            fps = item.project.frameRate.fps,
            updatedAtMillis = item.project.updatedAtMillis,
            readable = true,
        )
        is ProjectListItem.Unreadable -> ProjectCardUi(
            id = item.id,
            name = item.name,
            frameCount = 0,
            fps = 0,
            updatedAtMillis = 0L,
            readable = false,
        )
    }

    private fun logState(state: ProjectsUiState) {
        val description = when (state) {
            ProjectsUiState.Loading -> return
            ProjectsUiState.Disabled -> "Disabled"
            is ProjectsUiState.Empty -> "Empty"
            is ProjectsUiState.List -> "List with ${state.cards.size} cards"
        }
        if (description == lastLogged) return
        lastLogged = description
        logger.info(LOG_TAG, "State: $description")
    }

    private data class ThumbnailKey(val id: ProjectId, val updatedAtMillis: Long)

    internal companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val THUMBNAIL_CACHE_SIZE = 40
        const val LOG_TAG = "Projects"
        const val SCROLL_WAIT_MILLIS = 2_000L
        const val EVENT_BACKUP_EXPORT = "backup_export"
        const val EVENT_BACKUP_RESTORE = "backup_restore"
        const val PARAM_SOURCE = "source"
        const val PARAM_PROJECT_COUNT = "project_count"
        const val SOURCE_PROJECTS = "projects"
        const val SOURCE_SETTINGS = "settings"
    }
}
