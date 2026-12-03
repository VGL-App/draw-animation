package com.vgl.draw.animation.feature.projects

import com.vgl.draw.animation.core.project.model.ProjectId

/** Every state of the project list screen. */
sealed interface ProjectsUiState {
    /** The first frame, before the projects and the flags are known. */
    data object Loading : ProjectsUiState

    /** The projects flag is off: the app replaces this screen with the sample screen (spec projects, KB-13). */
    data object Disabled : ProjectsUiState

    /** No project yet (KB-1). */
    data class Empty(val showLessonButton: Boolean, val showSettingsButton: Boolean) : ProjectsUiState

    /** At least one project, in the order of the repository: most recently updated first (KB-2). */
    data class List(val cards: kotlin.collections.List<ProjectCardUi>, val showSettingsButton: Boolean) :
        ProjectsUiState
}

/**
 * One card of the grid. [name] is null only for an unreadable project whose name cannot be read either; the card then
 * shows "Untitled project". An unreadable card ([readable] false) has no thumbnail and cannot be opened.
 */
data class ProjectCardUi(
    val id: ProjectId,
    val name: String?,
    val frameCount: Int,
    val fps: Int,
    val updatedAtMillis: Long,
    val readable: Boolean,
)

/** One-off events of the screen, each received once. */
sealed interface ProjectsEffect {
    data class OpenProject(val id: ProjectId) : ProjectsEffect

    /** The tapped project cannot be read. */
    data object ShowCannotOpen : ProjectsEffect

    /** The drawing screen is not available yet (editor flag off). */
    data object ShowComingSoon : ProjectsEffect

    /** A short message after a rename, duplicate or delete. */
    data class ShowMessage(val message: ProjectsMessage) : ProjectsEffect

    /**
     * "Back up to a file" was chosen and no backup is open: the route opens the system picker to create the file,
     * with "<[name]>.frameloop" as the suggested name (KB-8).
     */
    data class BackUpProject(val id: ProjectId, val name: String) : ProjectsEffect

    /** "Choose another file" of the restore error: the route opens the picker again for the same [source] (KB-10). */
    data class PickRestoreFile(val source: RestoreSource) : ProjectsEffect

    /** A copy was added at the top of the list: the grid scrolls to the top so the copy is seen. */
    data object ScrollToTop : ProjectsEffect
}

/** What is open over the list: nothing, the project menu, or one of its dialogs. Holds the card as it was opened. */
sealed interface ProjectsOverlay {
    data object None : ProjectsOverlay

    data class Menu(val card: ProjectCardUi) : ProjectsOverlay

    data class Rename(val card: ProjectCardUi) : ProjectsOverlay

    data class ConfirmDelete(val card: ProjectCardUi) : ProjectsOverlay
}

/**
 * The project menu and its work (spec projects, KB-4 to KB-7). [duplicatingId] and [duplicatingName] are not null while
 * a duplicate runs; [busy] is true while a rename or a delete is being written.
 */
data class ProjectsMenuState(
    val overlay: ProjectsOverlay = ProjectsOverlay.None,
    val duplicatingId: ProjectId? = null,
    val duplicatingName: String? = null,
    val busy: Boolean = false,
    val backup: BackupUi = BackupUi.None,
)

/** The one backup of the screen (KB-8). A failed one stays until the user answers it. */
sealed interface BackupUi {
    data object None : BackupUi

    data class Writing(val id: ProjectId, val name: String) : BackupUi

    /**
     * Writing to [target] failed. [attempt] grows with each failure, so a retry that fails at once is still a new
     * state and its message shows again.
     */
    data class Failed(
        val id: ProjectId,
        val name: String,
        val target: String,
        val kind: BackupErrorKind,
        val attempt: Int,
    ) : BackupUi
}

/** WRITE_FAILED can be retried; TOO_LARGE and UNREADABLE fail again on every try. */
enum class BackupErrorKind { WRITE_FAILED, TOO_LARGE, UNREADABLE }

/** Where a restore was started: the import button of this screen, or Settings (T-017). */
enum class RestoreSource { PROJECTS, SETTINGS }

enum class RestoreErrorKind { NOT_A_BACKUP, NEWER_VERSION, NO_SPACE, WRITE_FAILED }

/** The restore dialogs (KB-9, KB-10). */
sealed interface RestoreUi {
    data object None : RestoreUi

    /** [projectName] null and [projectCount] above 1: a file of several projects. [summaryKnown] false until the manifest is read. */
    data class Restoring(
        val projectName: String?,
        val projectCount: Int,
        val doneFrames: Int,
        val totalFrames: Int,
        val summaryKnown: Boolean,
    ) : RestoreUi

    data class Error(val kind: RestoreErrorKind, val source: RestoreSource) : RestoreUi
}

/** Messages of [ProjectsEffect.ShowMessage]. */
enum class ProjectsMessage {
    RENAME_FAILED,
    DELETE_FAILED,
    DUPLICATE_FAILED,
    NO_SPACE,
    BACKUP_SAVED,
    BACKUP_NOT_SAVED,
    BACKUP_RUNNING,
    PICKER_UNAVAILABLE,
}
