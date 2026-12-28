package com.vgl.draw.animation.feature.export.data

import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.export.model.ExportOptions
import com.vgl.draw.animation.feature.export.model.ExportedFiles
import kotlinx.coroutines.sync.Mutex

/** Runs one export at a time and owns its temporary files (spec export, KB-4, KB-6, KB-7). */
interface ExportRunner {
    /**
     * Held from the first frame of an export until its files are saved or deleted. Here and not in the screen: a
     * screen closed and opened again must also wait for the one before to clean up, which [discard]s.
     */
    val turn: Mutex

    /**
     * Makes the files of [project]. [onFrameDone] is called after each frame with (done, total), on the encoding
     * thread. Throws only cancellation, and then leaves no file. The files of [ExportRunResult.Done] stay until
     * [discard] or the next run. A run waits until the one before it has cleaned up.
     */
    suspend fun run(
        project: Project,
        options: ExportOptions,
        onFrameDone: (done: Int, total: Int) -> Unit,
    ): ExportRunResult

    /** Deletes every temporary file, also those left when the system stopped the app during an export. */
    suspend fun discard()
}

sealed interface ExportRunResult {
    data class Done(val files: ExportedFiles) : ExportRunResult

    data class Failed(val reason: ExportFailure) : ExportRunResult
}

/** Why an export did not finish, as far as the user can do something about it (spec export, KB-6). */
sealed interface ExportFailure {
    /** The phone has too little space; about [freeUpMegabytes] MB more are needed. */
    data class LowStorage(val freeUpMegabytes: Int) : ExportFailure

    /** The phone cannot make a video at 1080p; 720p may work. */
    data object SizeNotSupported : ExportFailure

    data object Other : ExportFailure
}
