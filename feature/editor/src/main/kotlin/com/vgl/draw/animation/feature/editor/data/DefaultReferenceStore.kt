package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.ReferenceLayer
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [ReferenceStore] over the project store: images first, `project.json` last, as `ProjectStore` asks. A project has one
 * reference layer and its files have fixed names, so an import starts only when the project has none, and an import
 * and a removal of one project never run together ([referenceLock]), also from two screens. That lock is another one
 * than [projectJsonLock], held only while `project.json` is read and written: strokes are saved during a long import.
 */
internal class DefaultReferenceStore @Inject constructor(
    private val store: ProjectStore,
    private val projects: ProjectRepository,
    private val reader: ReferenceReader,
    private val logger: AppLogger,
) : ReferenceStore {
    override suspend fun importReference(
        id: ProjectId,
        uri: String,
        fps: Int,
        onProgress: (done: Int, total: Int) -> Unit,
    ): ReferenceImport = referenceLock(id).withLock { ReferenceImport.Failed(ReferenceFailure.SAVE_FAILED) }

    private suspend fun takeBack(id: ProjectId): Boolean = when (change(id) { it.copy(reference = null) }) {
        SaveOutcome.SAVED, SaveOutcome.GONE -> true
        SaveOutcome.NO_SPACE, SaveOutcome.FAILED -> false
    }

    override suspend fun removeReference(id: ProjectId): SaveOutcome = referenceLock(id).withLock { SaveOutcome.FAILED }

    override suspend fun saveReference(id: ProjectId, reference: ReferenceLayer): SaveOutcome = change(id) { it }

    override suspend fun referenceImage(id: ProjectId, reference: ReferenceLayer, index: Int): Bitmap? = null

    private suspend fun read(id: ProjectId): Project? = (store.read(id) as? ProjectReadResult.Ok)?.project

    private suspend fun change(id: ProjectId, transform: (Project) -> Project): SaveOutcome = try {
        projectJsonLock(id).withLock {
            val stored = read(id) ?: return SaveOutcome.GONE
            projects.save(transform(stored)).toSaveOutcome()
        }
    } catch (e: IOException) {
        logger.warn(TAG, "Reference not saved: ${e.javaClass.simpleName}")
        SaveOutcome.FAILED
    }

    /** Deletes the first [count] images; a failure leaves files no project names, which reading ignores. */
    private suspend fun deleteImages(id: ProjectId, count: Int, extension: String) {
        try {
            repeat(count) { store.deleteFile(id, ProjectFile.ReferenceImage(it, extension)) }
        } catch (e: IOException) {
            logger.warn(TAG, "Reference files not deleted: ${e.javaClass.simpleName}")
        }
    }

    private fun failed(reason: ReferenceFailure) = ReferenceImport.Failed(reason)

    private companion object {
        const val TAG = "Editor"
        const val EXTENSION = "jpg"

        private val referenceLocks = ConcurrentHashMap<ProjectId, Mutex>()

        fun referenceLock(id: ProjectId): Mutex = referenceLocks.getOrPut(id) { Mutex() }
    }
}
