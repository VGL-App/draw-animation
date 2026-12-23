package com.vgl.draw.animation.feature.editor.data

import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.repository.ProjectFailure
import com.vgl.draw.animation.core.project.repository.ProjectResult
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex

/**
 * One lock per project, held from reading `project.json` to writing it again by every write that changes one part of
 * it (layers, frames, onion skin, frame rate, sounds, reference), shared by every object of the app: the view model of
 * a screen left still writes on its own scope while the project opens again with a new view model and a new repository
 * (not a singleton), and a sound added then is not lost (plan T-032, review, point 2). `ProjectRepository.saveCells`
 * reads and writes under the lock of `:core:project` and changes only `updatedAtMillis`, which a write here may set
 * again a moment later.
 */
private val projectJsonLocks = ConcurrentHashMap<ProjectId, Mutex>()

internal fun projectJsonLock(id: ProjectId): Mutex = projectJsonLocks.getOrPut(id) { Mutex() }

private const val MAX_CAUSE_DEPTH = 8
private val DEVICE_FULL_MARKERS = listOf("ENOSPC", "No space left on device")

/** Whether [e] or one of its causes says the device is full, by the rule of `:core:project` (internal there). */
internal fun saysDeviceFull(e: IOException): Boolean = generateSequence<Throwable>(e) { it.cause }
    .take(MAX_CAUSE_DEPTH)
    .any { error -> DEVICE_FULL_MARKERS.any { it in error.message.orEmpty() } }

internal fun ProjectResult<*>.toSaveOutcome(): SaveOutcome = when (this) {
    is ProjectResult.Success -> SaveOutcome.SAVED
    is ProjectResult.Failure -> when (reason) {
        ProjectFailure.NO_SPACE -> SaveOutcome.NO_SPACE
        ProjectFailure.WRITE_FAILED -> SaveOutcome.FAILED
        ProjectFailure.NOT_FOUND, ProjectFailure.UNREADABLE -> SaveOutcome.GONE
    }
}
