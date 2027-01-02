package com.vgl.draw.animation.feature.lessons.data

import com.vgl.draw.animation.core.lessons.content.LessonContent
import com.vgl.draw.animation.core.lessons.content.LessonIndex
import com.vgl.draw.animation.core.lessons.content.LessonPack
import com.vgl.draw.animation.core.lessons.content.LessonPackResult
import com.vgl.draw.animation.core.lessons.progress.LessonAttempt
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.core.lessons.progress.LessonProgressStore
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Layer
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.ProjectKind
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.core.project.repository.ProjectNames
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import com.vgl.draw.animation.core.project.repository.ProjectResult
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "Lessons"

/**
 * [LessonOpener] over the lesson and project stores (plan T-052, section 3.1).
 *
 * [lock] is held from reading the progress to the end of the start, so two openings never build at the same time. The
 * download is outside: an opening the user cancelled may wait for the network for up to 30 seconds, and must not hold
 * back the next one. Use one instance for the app.
 *
 * [projectName] makes the project's name from the lesson's number in the library and its title.
 */
internal class DefaultLessonOpener(
    private val content: LessonContent,
    private val progressStore: LessonProgressStore,
    private val projectStore: ProjectStore,
    private val projects: ProjectRepository,
    private val logger: AppLogger,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long,
    private val projectName: (number: Int, title: String) -> String,
) : LessonOpener {
    private val lock = Mutex()

    override suspend fun open(
        version: String,
        index: LessonIndex,
        lessonId: String,
        startOver: Boolean,
    ): LessonOpenResult = try {
        lock.withLock { resume(lessonId, progressStore.progress.first()) } ?: startNew(version, index, lessonId)
    } catch (e: IOException) {
        failed(e)
    } catch (e: IllegalArgumentException) {
        // Content or progress that breaks a rule of the stores.
        failed(e)
    }

    /** The class only: the message may hold a path with the project's id. */
    private fun failed(e: Exception) = LessonOpenResult.Failed(e::class.simpleName ?: "error")

    /**
     * The attempt in progress; null when there is none or its project is gone. An unreadable project is a failure
     * that changes nothing: a passing read error looks the same as a broken file, and the drawing may be intact.
     */
    private suspend fun resume(lessonId: String, progress: LessonProgress): LessonOpenResult? {
        val attempt = progress.inProgress[lessonId] ?: return null
        val id = ProjectId.parseOrNull(attempt.projectId) ?: return null
        return when (projectStore.read(id)) {
            is ProjectReadResult.Ok -> LessonOpenResult.Ready(id, resumed = true)
            ProjectReadResult.NotFound -> null
            is ProjectReadResult.Corrupt -> LessonOpenResult.Failed("project unreadable")
            is ProjectReadResult.NewerVersion -> LessonOpenResult.Failed("project of a newer version")
        }
    }

    private suspend fun startNew(version: String, index: LessonIndex, lessonId: String): LessonOpenResult {
        val entry = index.entry(lessonId)
        val number = index.libraryNumber(lessonId)
        if (entry == null || number == null) return LessonOpenResult.Failed("lesson not listed")
        val pack = when (val result = content.loadPack(version, lessonId)) {
            is LessonPackResult.Ready -> result.pack
            is LessonPackResult.Unavailable -> return LessonOpenResult.Failed("pack ${result.failure}")
        }
        val name = ProjectNames.normalize(projectName(number, entry.title))
        return lock.withLock {
            // A free lock does not check: an opening cancelled during the download stops here.
            currentCoroutineContext().ensureActive()
            // The same lesson may have been started by another opening during the download.
            resume(lessonId, progressStore.progress.first()) ?: build(pack, name)
        }
    }

    private suspend fun build(pack: LessonPack, name: String): LessonOpenResult {
        // The first read of the list in this process deletes folders without project.json: let it end before writing.
        projects.projects.first()
        val project = projectOf(pack, name) ?: return LessonOpenResult.Failed("pack values unknown")
        var started = false
        try {
            writeProject(pack, project)
            // The progress store reads as empty while its file cannot be read, so the first look may have missed an
            // attempt: it wins, and the project just built goes.
            val progress = progressStore.progress.first()
            resume(pack.lessonId, progress)?.let { return it }
            currentCoroutineContext().ensureActive()
            withContext(NonCancellable) {
                progressStore.start(
                    pack.lessonId,
                    LessonAttempt(
                        contentVersion = pack.contentVersion,
                        step = 0,
                        stepCount = pack.steps.size,
                        projectId = project.id.value,
                        startedAtMillis = clock(),
                    ),
                )
                started = true
                deletePrevious(pack.lessonId, progress)
            }
            return LessonOpenResult.Ready(project.id, resumed = false)
        } finally {
            if (!started) withContext(NonCancellable) { discard(project.id) }
        }
    }

    /** The cells first, one image in memory at a time, then `project.json` (contract of [ProjectStore]). */
    private suspend fun writeProject(pack: LessonPack, project: Project) {
        project.frames.forEachIndexed { frameIndex, frame ->
            project.layers.forEachIndexed { layerIndex, layer ->
                val bytes = withContext(ioDispatcher) { pack.cellFile(frameIndex, layerIndex)?.readBytes() }
                if (bytes != null) projectStore.writeFile(project.id, ProjectFile.Cell(frame.id, layer.id), bytes)
            }
        }
        projectStore.write(project)
    }

    /** The project of the last completion, replaced by the attempt just started (spec lessons, KB-5). */
    private suspend fun deletePrevious(lessonId: String, progress: LessonProgress) {
        val id = progress.completed[lessonId]?.let { ProjectId.parseOrNull(it.projectId) } ?: return
        // Through the repository, whose lock keeps cells saved late (saveCells) from bringing the project back. Not
        // its other saves: a screen that reads the project, then calls save, would write the deleted project again.
        val result = projects.delete(id)
        if (result is ProjectResult.Failure) logger.warn(TAG, "open: previous project not deleted ${result.reason}")
    }

    /** Nobody knows this project yet. What cannot be deleted has no way in; the list leaves lesson projects out. */
    private suspend fun discard(id: ProjectId) {
        try {
            projectStore.delete(id)
        } catch (e: IOException) {
            logger.warn(TAG, "open: unfinished project not deleted (${e::class.simpleName})")
        }
    }

    /** Null when the pack holds a value this app does not know. */
    private fun projectOf(pack: LessonPack, name: String): Project? {
        val firstLayer = pack.layers.firstOrNull() ?: return null
        return Project.create(
            id = ProjectId.random(),
            name = name,
            aspectRatio = when (pack.aspectRatio) {
                "9:16" -> AspectRatio.PORTRAIT_9_16
                "16:9" -> AspectRatio.LANDSCAPE_16_9
                "1:1" -> AspectRatio.SQUARE_1_1
                else -> return null
            },
            resolution = when (pack.resolution) {
                "720p" -> Resolution.P720
                "1080p" -> Resolution.P1080
                else -> return null
            },
            frameRate = FrameRate.fromFpsOrNull(pack.frameRate) ?: return null,
            background = Background.Solid(
                when (pack.background) {
                    "white" -> BackgroundColor.WHITE
                    "dark" -> BackgroundColor.DARK
                    "blue" -> BackgroundColor.BLUE
                    else -> return null
                },
            ),
            firstLayerName = firstLayer.name,
            nowMillis = clock(),
            kind = ProjectKind.Lesson(pack.lessonId, step = 0),
        ).copy(
            layers = pack.layers.map { Layer(LayerId.random(), it.name, visible = true) },
            frames = pack.frames.map { Frame(FrameId.random(), hold = it.hold) },
        )
    }
}
