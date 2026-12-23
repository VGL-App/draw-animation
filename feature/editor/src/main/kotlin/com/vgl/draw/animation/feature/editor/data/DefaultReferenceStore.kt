package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.ReferenceLayer
import com.vgl.draw.animation.core.project.model.ReferenceType
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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
    ): ReferenceImport = referenceLock(id).withLock {
        val stored = read(id)
        if (stored == null || stored.reference != null) return@withLock failed(ReferenceFailure.SAVE_FAILED)
        val caller = currentCoroutineContext().job
        var started = 0
        var added = false
        try {
            val media = reader.read(uri, fps) { index, total, jpeg ->
                started = index + 1
                store.writeFile(id, ProjectFile.ReferenceImage(index, EXTENSION), jpeg)
                onProgress(index + 1, total)
            } ?: return@withLock failed(ReferenceFailure.NOT_USABLE)
            val layer = ReferenceLayer(
                type = if (media.video) ReferenceType.VIDEO else ReferenceType.IMAGE,
                fileExtension = EXTENSION,
                frameCount = media.imageCount,
            )
            // Not cut by a cancellation: the files are kept or deleted by what project.json says in the end.
            val outcome = withContext(NonCancellable) {
                change(id) { it.copy(reference = layer) }.also {
                    added = it == SaveOutcome.SAVED
                    // Given up during that write: the screen shows no layer, so the project must not have one, or
                    // every later import would be refused. When it cannot be taken back, its files stay with it.
                    if (added && !caller.isActive) added = !takeBack(id)
                }
            }
            currentCoroutineContext().ensureActive()
            when (outcome) {
                SaveOutcome.SAVED -> ReferenceImport.Added(layer)
                SaveOutcome.NO_SPACE -> failed(ReferenceFailure.NO_SPACE)
                SaveOutcome.FAILED, SaveOutcome.GONE -> failed(ReferenceFailure.SAVE_FAILED)
            }
        } catch (e: IOException) {
            // Not the message: it may hold a path with the id of the project.
            logger.warn(TAG, "Reference not written: ${e.javaClass.simpleName}")
            failed(if (saysDeviceFull(e)) ReferenceFailure.NO_SPACE else ReferenceFailure.SAVE_FAILED)
        } finally {
            if (!added) withContext(NonCancellable) { deleteImages(id, started, EXTENSION) }
        }
    }

    private suspend fun takeBack(id: ProjectId): Boolean = when (change(id) { it.copy(reference = null) }) {
        SaveOutcome.SAVED, SaveOutcome.GONE -> true
        SaveOutcome.NO_SPACE, SaveOutcome.FAILED -> false
    }

    override suspend fun removeReference(id: ProjectId): SaveOutcome = referenceLock(id).withLock {
        val reference = read(id)?.reference ?: return@withLock SaveOutcome.SAVED
        val outcome = change(id) { it.copy(reference = null) }
        if (outcome == SaveOutcome.SAVED) deleteImages(id, reference.frameCount, reference.fileExtension)
        outcome
    }

    override suspend fun saveReference(id: ProjectId, reference: ReferenceLayer): SaveOutcome = change(id) { stored ->
        stored.copy(
            reference = stored.reference?.copy(
                opacityPercent = reference.opacityPercent,
                visible = reference.visible,
            ),
        )
    }

    override suspend fun referenceImage(id: ProjectId, reference: ReferenceLayer, index: Int): Bitmap? =
        withContext(Dispatchers.Default) {
            val bytes = store.readFile(id, ProjectFile.ReferenceImage(index, reference.fileExtension))
            bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }.also {
                if (it == null) logger.warn(TAG, "Reference image unreadable")
            }
        }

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
