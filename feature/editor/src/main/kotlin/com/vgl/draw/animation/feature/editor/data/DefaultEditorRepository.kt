package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import com.vgl.draw.animation.core.data.settings.DeviceSettingsRepository
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Layer
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.OnionSkinSettings
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.ProjectKind
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.model.canvasSize
import com.vgl.draw.animation.core.project.render.BackgroundDecoder
import com.vgl.draw.animation.core.project.render.BackgroundPalette
import com.vgl.draw.animation.core.project.render.CAMERA_ORIGIN
import com.vgl.draw.animation.core.project.render.FrameBackground
import com.vgl.draw.animation.core.project.render.FrameComposer
import com.vgl.draw.animation.core.project.render.ProjectThumbnails
import com.vgl.draw.animation.core.project.render.cameraAt
import com.vgl.draw.animation.core.project.repository.ProjectFailure
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import com.vgl.draw.animation.core.project.repository.ProjectResult
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.LayerCell
import com.vgl.draw.animation.feature.editor.drawing.OnionFrames
import com.vgl.draw.animation.feature.editor.drawing.OnionImages
import com.vgl.draw.animation.feature.editor.drawing.SoundPlacement
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Reads through [ProjectStore] and writes cells only through [ProjectRepository.saveCells], never into the store
 * itself: writing into a project that was deleted meanwhile would bring it back without its drawings (plan T-018,
 * section 6), and the repository checks under its lock that the project is still there. The one file written into the
 * store is the copy of a sound ([addSound], plan T-032: `ProjectRepository` has no call for it), right after reading
 * that the project is there, then `project.json` through [ProjectRepository.save], as [saveLayers] does. The thumbnail is drawn by
 * [ProjectThumbnails]. The "first stroke" mark is the one of [DeviceSettingsRepository]. Logs never hold project, frame
 * or layer ids, names or file contents (ADR-0019).
 *
 * The patches of the history ([packPatch], [unpackPatch]) are PNG in memory, made off the main thread; none is ever
 * written into a project.
 *
 * The pressure switch of each brush is one key `editor_brush_pressure_<brush>` of the app's shared DataStore, declared
 * and read by this module only (plan T-022, question 3); a corrupted file is handled once in :core:data.
 */
internal class DefaultEditorRepository(
    private val store: ProjectStore,
    private val projects: ProjectRepository,
    private val thumbnails: ProjectThumbnails,
    private val settings: DeviceSettingsRepository,
    private val logger: AppLogger,
    private val dataStore: DataStore<Preferences>,
    references: ReferenceStore,
    lessons: LessonGuides,
    private val compressPng: (Bitmap, OutputStream) -> Boolean,
) : EditorRepository,
    ReferenceStore by references,
    LessonGuides by lessons {
    @Inject constructor(
        store: ProjectStore,
        projects: ProjectRepository,
        thumbnails: ProjectThumbnails,
        settings: DeviceSettingsRepository,
        logger: AppLogger,
        dataStore: DataStore<Preferences>,
        references: ReferenceStore,
        lessons: LessonGuides,
    ) : this(store, projects, thumbnails, settings, logger, dataStore, references, lessons, PNG_COMPRESS)

    private val palette = BackgroundPalette.Default

    override val stylusPressureDefault: Flow<Boolean> get() = settings.stylusPressure

    override val brushPressure: Flow<Map<BrushKind, Boolean>> = dataStore.data
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            // Not the message: it may hold a path.
            logger.warn(TAG, "Brush pressure not read: ${cause.javaClass.simpleName}")
            emit(emptyPreferences())
            delay(retryDelayMillis(attempt))
            true
        }
        .map { preferences ->
            BrushKind.entries.mapNotNull { kind -> preferences[pressureKey(kind)]?.let { kind to it } }.toMap()
        }
        .distinctUntilChanged()

    override suspend fun setBrushPressure(kind: BrushKind, on: Boolean) {
        dataStore.edit { it[pressureKey(kind)] = on }
    }

    override val brushPackUnlockedAt: Flow<Long?> = unlockedAt(BRUSH_PACK_KEY, "Brush pack")

    override suspend fun setBrushPackUnlockedAt(epochMillis: Long) {
        dataStore.edit { it[BRUSH_PACK_KEY] = epochMillis }
    }

    override val soundPacksUnlockedAt: Flow<Long?> = unlockedAt(SOUND_PACKS_KEY, "Sound packs")

    override suspend fun setSoundPacksUnlockedAt(epochMillis: Long) {
        dataStore.edit { it[SOUND_PACKS_KEY] = epochMillis }
    }

    /** The time kept under [key]; a read that fails gives null, says so as [name], then is tried again. */
    private fun unlockedAt(key: Preferences.Key<Long>, name: String): Flow<Long?> = dataStore.data
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            // Not the message: it may hold a path.
            logger.warn(TAG, "$name not read: ${cause.javaClass.simpleName}")
            emit(emptyPreferences())
            delay(retryDelayMillis(attempt))
            true
        }
        .map { it[key] }
        .distinctUntilChanged()

    override fun nowMillis(): Long = System.currentTimeMillis()

    override suspend fun open(id: ProjectId): Project? = (store.read(id) as? ProjectReadResult.Ok)?.project

    override suspend fun loadFrame(project: Project, frameIndex: Int, edited: Map<LayerId, ByteArray>): FrameContent =
        withContext(Dispatchers.Default) {
            val size = canvasSize(project.aspectRatio, project.resolution)
            val frame = project.frames[frameIndex]
            val cells = project.layers.map { layer ->
                val bytes = edited[layer.id] ?: store.readFile(project.id, ProjectFile.Cell(frame.id, layer.id))
                LayerCell(layer.id, layer.visible, bytes?.let { decodeCell(it, size.width, size.height) })
            }
            FrameContent(
                frameId = frame.id,
                width = size.width,
                height = size.height,
                background = background(project, size.width, size.height),
                layers = cells,
            )
        }

    override suspend fun packEdited(frame: FrameContent): Map<LayerId, ByteArray> = withContext(Dispatchers.Default) {
        buildMap {
            frame.cells.forEach { cell ->
                val image = cell.bitmap
                if (cell.edited && image != null) put(cell.layerId, encode(image))
            }
        }
    }

    override suspend fun pack(images: Map<LayerId, Bitmap>): Map<LayerId, ByteArray> =
        withContext(Dispatchers.Default) {
            try {
                images.mapValues { (_, image) -> encode(image) }
            } finally {
                images.values.forEach { it.recycle() }
            }
        }

    override suspend fun saveCells(id: ProjectId, cells: Map<FrameId, Map<LayerId, ByteArray>>): SaveOutcome {
        val files: Map<ProjectFile.Cell, ByteArray> = buildMap {
            cells.forEach { (frameId, layers) ->
                layers.forEach { (layerId, bytes) -> put(ProjectFile.Cell(frameId, layerId), bytes) }
            }
        }
        val result = try {
            projects.saveCells(id, files)
        } catch (e: IOException) {
            // The repository answers with a failure; this is for a layer below that throws all the same. The exception
            // is not logged: its message may hold a path with the id of the project.
            logger.warn(TAG, "Cells not saved: ${e.javaClass.simpleName}")
            return SaveOutcome.FAILED
        }
        return when (result) {
            is ProjectResult.Success -> SaveOutcome.SAVED
            is ProjectResult.Failure -> when (result.reason) {
                ProjectFailure.NO_SPACE -> SaveOutcome.NO_SPACE
                ProjectFailure.WRITE_FAILED -> SaveOutcome.FAILED
                ProjectFailure.NOT_FOUND, ProjectFailure.UNREADABLE -> SaveOutcome.GONE
            }
        }
    }

    override suspend fun saveLayers(id: ProjectId, layers: List<Layer>, extraLayersUnlocked: Boolean): SaveOutcome {
        val result = try {
            projectJsonLock(id).withLock {
                val stored = (store.read(id) as? ProjectReadResult.Ok)?.project ?: return SaveOutcome.GONE
                // The mark only opens: a round with an older copy never locks a project opened already.
                projects.save(
                    stored.copy(
                        layers = layers,
                        extraLayersUnlocked = stored.extraLayersUnlocked || extraLayersUnlocked,
                    ),
                )
            }
        } catch (e: IOException) {
            // Not the message: it may hold a path with the id of the project.
            logger.warn(TAG, "Layers not saved: ${e.javaClass.simpleName}")
            return SaveOutcome.FAILED
        }
        return when (result) {
            is ProjectResult.Success -> SaveOutcome.SAVED
            is ProjectResult.Failure -> when (result.reason) {
                ProjectFailure.NO_SPACE -> SaveOutcome.NO_SPACE
                ProjectFailure.WRITE_FAILED -> SaveOutcome.FAILED
                ProjectFailure.NOT_FOUND, ProjectFailure.UNREADABLE -> SaveOutcome.GONE
            }
        }
    }

    override suspend fun saveFrames(id: ProjectId, frames: List<Frame>): SaveOutcome {
        val result = try {
            projectJsonLock(id).withLock {
                val stored = (store.read(id) as? ProjectReadResult.Ok)?.project ?: return SaveOutcome.GONE
                // A sound whose frame is gone starts at the frame before it (plan T-032, question 8).
                val sounds = SoundPlacement.reattach(stored.sounds, stored.frames, frames)
                projects.save(stored.copy(frames = frames, sounds = sounds))
            }
        } catch (e: IOException) {
            // Not the message: it may hold a path with the id of the project.
            logger.warn(TAG, "Frames not saved: ${e.javaClass.simpleName}")
            return SaveOutcome.FAILED
        }
        return when (result) {
            is ProjectResult.Success -> SaveOutcome.SAVED
            is ProjectResult.Failure -> when (result.reason) {
                ProjectFailure.NO_SPACE -> SaveOutcome.NO_SPACE
                ProjectFailure.WRITE_FAILED -> SaveOutcome.FAILED
                ProjectFailure.NOT_FOUND, ProjectFailure.UNREADABLE -> SaveOutcome.GONE
            }
        }
    }

    override suspend fun readCells(
        project: Project,
        frameIds: List<FrameId>,
        edited: Map<FrameId, Map<LayerId, ByteArray>>,
    ): Map<FrameId, Map<LayerId, ByteArray>> = withContext(Dispatchers.IO) {
        buildMap {
            for (frameId in frameIds) {
                val cells = buildMap {
                    for (layer in project.layers) {
                        val bytes = edited[frameId]?.get(layer.id)
                            ?: store.readFile(project.id, ProjectFile.Cell(frameId, layer.id))
                            ?: continue
                        put(layer.id, bytes)
                    }
                }
                if (cells.isNotEmpty()) put(frameId, cells)
            }
        }
    }

    override suspend fun loadOnionSkin(
        project: Project,
        frames: OnionFrames,
        edited: Map<FrameId, Map<LayerId, ByteArray>>,
        inMemory: Map<FrameId, FrameContent>,
    ): OnionImages = withContext(Dispatchers.Default) {
        val size = canvasSize(project.aspectRatio, project.resolution)
        val shown = project.layers.filter { it.visible }.map { it.id }
        val before = shadow(project, frames.before, shown, size.width, size.height, edited, inMemory)
        val after = try {
            shadow(project, frames.after, shown, size.width, size.height, edited, inMemory)
        } catch (e: Throwable) {
            // Cancelled, unreadable or out of memory: the image before is nobody's.
            before?.recycle()
            throw e
        }
        OnionImages(before, after)
    }

    /**
     * The layers [shown] of the frames at [indexes] drawn into one image of [width] x [height], null when there is no
     * frame. The image keeps the alpha only (`ALPHA_8`, a quarter of a cell): the color comes when it is drawn. Each
     * cell is decoded, drawn and recycled before the next, so at most one cell is in memory besides the image; the job
     * is checked before each cell. The image is recycled when anything stops it.
     */
    private suspend fun shadow(
        project: Project,
        indexes: List<Int>,
        shown: List<LayerId>,
        width: Int,
        height: Int,
        edited: Map<FrameId, Map<LayerId, ByteArray>>,
        inMemory: Map<FrameId, FrameContent>,
    ): Bitmap? {
        if (indexes.isEmpty()) return null
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        try {
            val canvas = Canvas(image)
            for (index in indexes) {
                val frame = project.frames.getOrNull(index) ?: continue
                val kept = inMemory[frame.id]
                for (layerId in shown) {
                    currentCoroutineContext().ensureActive()
                    if (kept != null) {
                        // Strokes not packed (plan T-061): the frame left behind is drawn as it is in memory.
                        val cell = kept.cells.firstOrNull { it.layerId == layerId }?.bitmap
                        if (cell != null) canvas.drawBitmap(cell, 0f, 0f, null)
                        continue
                    }
                    val bytes = edited[frame.id]?.get(layerId)
                        ?: store.readFile(project.id, ProjectFile.Cell(frame.id, layerId))
                        ?: continue
                    val cell = decodeCell(bytes, width, height) ?: continue
                    canvas.drawBitmap(cell, 0f, 0f, null)
                    cell.recycle()
                }
            }
        } catch (e: Throwable) {
            image.recycle()
            throw e
        }
        return image
    }

    override suspend fun openPlayback(
        project: Project,
        edited: Map<FrameId, Map<LayerId, ByteArray>>,
        inMemory: Map<FrameId, FrameContent>,
    ): PlaybackFrames = withContext(Dispatchers.Default) {
        val canvas = canvasSize(project.aspectRatio, project.resolution)
        val sample = PlaybackFrames.sampleSize(max(canvas.width, canvas.height))
        val width = canvas.width / sample
        val height = canvas.height / sample
        StorePlaybackFrames(project, width, height, sample, background(project, width, height), edited, inMemory)
    }

    /**
     * [PlaybackFrames] of [openPlayback]: the cells of a frame are decoded at a [sample] of their size, all at once on
     * [Dispatchers.Default] (5 cells of 540 x 960 are 10 MB), drawn as [FrameComposer] draws them, then recycled. A cell
     * of a frame in memory is drawn from its image, scaled down, never recycled. Through the camera of the frame,
     * as the exported file (spec editor, KB-15).
     */
    private inner class StorePlaybackFrames(
        private val project: Project,
        override val width: Int,
        override val height: Int,
        private val sample: Int,
        private val background: FrameBackground,
        private val edited: Map<FrameId, Map<LayerId, ByteArray>>,
        private val inMemory: Map<FrameId, FrameContent>,
    ) : PlaybackFrames {
        override suspend fun drawInto(target: Bitmap, frameIndex: Int) = withContext(Dispatchers.Default) {
            val frame = project.frames[frameIndex]
            val kept = inMemory[frame.id]
            val shown = project.layers.filter { it.visible }.map { it.id }
            val decoded = mutableListOf<Bitmap>()
            try {
                val cells = coroutineScope {
                    shown.map { layerId ->
                        async {
                            if (kept != null) {
                                kept.cells.firstOrNull { it.layerId == layerId }?.bitmap
                            } else {
                                val bytes = edited[frame.id]?.get(layerId)
                                    ?: store.readFile(project.id, ProjectFile.Cell(frame.id, layerId))
                                bytes?.let { decodeSmall(it, sample) }
                            }
                        }
                    }.awaitAll()
                }
                if (kept == null) decoded += cells.filterNotNull()
                FrameComposer.compose(Canvas(target), width, height, background, cells, cameraAt(project, frameIndex))
            } finally {
                decoded.forEach { it.recycle() }
            }
        }
    }

    override suspend fun openThumbnails(project: Project): FrameThumbnails = withContext(Dispatchers.Default) {
        val canvas = canvasSize(project.aspectRatio, project.resolution)
        val sample = PlaybackFrames.sampleSize(max(canvas.width, canvas.height))
        val width = canvas.width / sample
        val height = canvas.height / sample
        val background = fitted(background(project, width, height), width, height)
        StoreFrameThumbnails(project.id, width, height, sample, background)
    }

    /**
     * [background] with its photo, if any, already cropped to [width] x [height]: a photo of another shape than the
     * frame is decoded larger than that (4:3 for 9:16: 11 MB), and the thumbnails keep theirs as long as the project is
     * open. The photo decoded is recycled.
     */
    private fun fitted(background: FrameBackground, width: Int, height: Int): FrameBackground {
        if (background !is FrameBackground.Photo) return background
        try {
            val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            FrameComposer.compose(Canvas(image), width, height, background, emptyList(), CAMERA_ORIGIN)
            return FrameBackground.Photo(image, background.gapArgb)
        } finally {
            background.photo.recycle()
        }
    }

    /**
     * [FrameThumbnails] of [openThumbnails]. A frame is drawn at [width] x [height], where the cells are decoded at a
     * [sample] of their size, one after the other, then made half as large again and again: in one step a thin line
     * would have gaps (plan T-059, section 4.1). Nothing but the [background] is kept.
     */
    internal inner class StoreFrameThumbnails(
        private val projectId: ProjectId,
        private val width: Int,
        private val height: Int,
        private val sample: Int,
        internal val background: FrameBackground,
    ) : FrameThumbnails {
        override suspend fun draw(
            frameId: FrameId,
            layers: List<Layer>,
            edited: Map<LayerId, ByteArray>,
            inMemory: FrameContent?,
        ): Bitmap {
            val shown = layers.filter { it.visible }.map { it.id }
            // On the thread of the caller, which also changes the cells of the frame: their images, not the cells, are
            // what the other thread reads.
            val kept = inMemory?.cells?.associate { it.layerId to it.bitmap }
            return withContext(Dispatchers.Default) {
                val frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(frame)
                    FrameComposer.compose(canvas, width, height, background, emptyList(), CAMERA_ORIGIN)
                    for (layerId in shown) {
                        ensureActive()
                        if (kept != null) {
                            drawCell(canvas, kept[layerId])
                            continue
                        }
                        val bytes = edited[layerId]
                            ?: store.readFile(projectId, ProjectFile.Cell(frameId, layerId))
                            ?: continue
                        val cell = decodeSmall(bytes, sample) ?: continue
                        try {
                            drawCell(canvas, cell)
                        } finally {
                            cell.recycle()
                        }
                    }
                } catch (e: Throwable) {
                    // Cancelled, unreadable or out of memory: the image is nobody's.
                    frame.recycle()
                    throw e
                }
                shrink(frame)
            }
        }

        private fun drawCell(canvas: Canvas, cell: Bitmap?) {
            FrameComposer.compose(canvas, width, height, background = null, listOf(cell), CAMERA_ORIGIN)
        }
    }

    /**
     * [image] made half as large until its long side is [FrameThumbnails.LONG_SIDE], the last step by less than half.
     * [image] and every image between are recycled, also when one cannot be made.
     */
    private fun shrink(image: Bitmap): Bitmap {
        val long = max(image.width, image.height)
        val targetWidth = image.width * FrameThumbnails.LONG_SIDE / long
        val targetHeight = image.height * FrameThumbnails.LONG_SIDE / long
        var current = image
        while (current.width != targetWidth || current.height != targetHeight) {
            val width = max(targetWidth, current.width / 2)
            val height = max(targetHeight, current.height / 2)
            val smaller = try {
                Bitmap.createScaledBitmap(current, width, height, true)
            } finally {
                current.recycle()
            }
            current = smaller
        }
        return current
    }

    /** The cell decoded at a [sample] of its size; null, with a warning, when [bytes] are no image. */
    private fun decodeSmall(bytes: ByteArray, sample: Int): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options).also {
            if (it == null) logger.warn(TAG, "Cell image unreadable")
        }
    }

    override suspend fun saveOnionSkin(id: ProjectId, settings: OnionSkinSettings): SaveOutcome {
        val result = try {
            projectJsonLock(id).withLock {
                val stored = (store.read(id) as? ProjectReadResult.Ok)?.project ?: return SaveOutcome.GONE
                projects.save(stored.copy(onionSkin = settings))
            }
        } catch (e: IOException) {
            // Not the message: it may hold a path with the id of the project.
            logger.warn(TAG, "Onion skin not saved: ${e.javaClass.simpleName}")
            return SaveOutcome.FAILED
        }
        return when (result) {
            is ProjectResult.Success -> SaveOutcome.SAVED
            is ProjectResult.Failure -> when (result.reason) {
                ProjectFailure.NO_SPACE -> SaveOutcome.NO_SPACE
                ProjectFailure.WRITE_FAILED -> SaveOutcome.FAILED
                ProjectFailure.NOT_FOUND, ProjectFailure.UNREADABLE -> SaveOutcome.GONE
            }
        }
    }

    override suspend fun saveFrameRate(id: ProjectId, frameRate: FrameRate): SaveOutcome {
        val result = try {
            projectJsonLock(id).withLock {
                val stored = (store.read(id) as? ProjectReadResult.Ok)?.project ?: return SaveOutcome.GONE
                projects.save(stored.copy(frameRate = frameRate))
            }
        } catch (e: IOException) {
            // Not the message: it may hold a path with the id of the project.
            logger.warn(TAG, "Frame rate not saved: ${e.javaClass.simpleName}")
            return SaveOutcome.FAILED
        }
        return when (result) {
            is ProjectResult.Success -> SaveOutcome.SAVED
            is ProjectResult.Failure -> when (result.reason) {
                ProjectFailure.NO_SPACE -> SaveOutcome.NO_SPACE
                ProjectFailure.WRITE_FAILED -> SaveOutcome.FAILED
                ProjectFailure.NOT_FOUND, ProjectFailure.UNREADABLE -> SaveOutcome.GONE
            }
        }
    }

    override suspend fun saveCamera(id: ProjectId, camera: CameraSettings): SaveOutcome = try {
        projectJsonLock(id).withLock {
            val stored = (store.read(id) as? ProjectReadResult.Ok)?.project ?: return SaveOutcome.GONE
            projects.save(stored.copy(camera = camera)).toSaveOutcome()
        }
    } catch (e: IOException) {
        // Not the message: it may hold a path with the id of the project.
        logger.warn(TAG, "Camera not saved: ${e.javaClass.simpleName}")
        SaveOutcome.FAILED
    }

    override suspend fun saveLessonStep(id: ProjectId, step: Int): SaveOutcome = try {
        projectJsonLock(id).withLock {
            val stored = (store.read(id) as? ProjectReadResult.Ok)?.project ?: return SaveOutcome.GONE
            val kind = stored.kind as? ProjectKind.Lesson ?: return SaveOutcome.SAVED
            projects.save(stored.copy(kind = kind.copy(step = step))).toSaveOutcome()
        }
    } catch (e: IOException) {
        logger.warn(TAG, "Lesson step not saved: ${e.javaClass.simpleName}")
        SaveOutcome.FAILED
    }

    override suspend fun addSound(id: ProjectId, clip: SoundClip, bytes: ByteArray): SaveOutcome {
        val file = ProjectFile.Sound(clip.id, clip.fileExtension)
        val result = projectJsonLock(id).withLock {
            try {
                val stored = (store.read(id) as? ProjectReadResult.Ok)?.project ?: return SaveOutcome.GONE
                val start = clip.startFrameId
                if (start != null && stored.frames.none { it.id == start }) {
                    // Its frame is not written yet: `project.json` would no longer be readable (plan T-032).
                    logger.warn(TAG, "Sound not saved: frame not saved")
                    return SaveOutcome.FAILED
                }
                // The file first, `project.json` last, as ProjectStore asks.
                store.writeFile(id, file, bytes)
                val saved = projects.save(stored.copy(sounds = stored.sounds + clip))
                if (saved is ProjectResult.Failure) deleteQuietly(id, file)
                saved
            } catch (e: IOException) {
                // Not the message: it may hold a path with the id of the project.
                logger.warn(TAG, "Sound not saved: ${e.javaClass.simpleName}")
                deleteQuietly(id, file)
                return if (saysDeviceFull(e)) SaveOutcome.NO_SPACE else SaveOutcome.FAILED
            }
        }
        return when (result) {
            is ProjectResult.Success -> SaveOutcome.SAVED
            is ProjectResult.Failure -> when (result.reason) {
                ProjectFailure.NO_SPACE -> SaveOutcome.NO_SPACE
                ProjectFailure.WRITE_FAILED -> SaveOutcome.FAILED
                ProjectFailure.NOT_FOUND, ProjectFailure.UNREADABLE -> SaveOutcome.GONE
            }
        }
    }

    /** Deletes a sound copied for nothing; a failure leaves a file no project names, which reading ignores. */
    private suspend fun deleteQuietly(id: ProjectId, file: ProjectFile) {
        try {
            store.deleteFile(id, file)
        } catch (e: IOException) {
            logger.warn(TAG, "Sound file not deleted: ${e.javaClass.simpleName}")
        }
    }

    override suspend fun updateThumbnail(id: ProjectId) {
        thumbnails.update(id)
    }

    override suspend fun firstStrokeDrawn(): Boolean = settings.firstStrokeDrawn.first()

    override suspend fun markFirstStrokeDrawn(): Boolean = settings.markFirstStrokeDrawn()

    override suspend fun tourSeen(): Boolean = try {
        dataStore.data.first()[TOUR_SEEN_KEY] ?: false
    } catch (e: IOException) {
        // Not the message: it may hold a path.
        logger.warn(TAG, "Tour not read: ${e.javaClass.simpleName}")
        true
    }

    override suspend fun markTourSeen() {
        dataStore.edit { it[TOUR_SEEN_KEY] = true }
    }

    override suspend fun packPatch(image: Bitmap): ByteArray = withContext(Dispatchers.Default) { encode(image) }

    override suspend fun unpackPatch(bytes: ByteArray): Bitmap? = withContext(Dispatchers.Default) {
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    /** The PNG of [image]; throws [IOException] when it could not be made, never hands back part of a PNG (plan T-061). */
    private fun encode(image: Bitmap): ByteArray {
        val png = ByteArrayOutputStream()
        if (!compressPng(image, png)) throw IOException("PNG not made")
        return png.toByteArray()
    }

    /** The cell as an image strokes can be drawn into, at the size of the canvas; null when [bytes] are no image. */
    private fun decodeCell(bytes: ByteArray, width: Int, height: Int): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (decoded == null) {
            logger.warn(TAG, "Cell image unreadable")
            return null
        }
        if (decoded.width == width && decoded.height == height && decoded.config == Bitmap.Config.ARGB_8888) {
            return decoded
        }
        // Cells are saved at the size of the canvas; one of another size is shown as an export shows it.
        val fitted = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(fitted).drawBitmap(
            decoded,
            null,
            RectF(0f, 0f, width.toFloat(), height.toFloat()),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        decoded.recycle()
        return fitted
    }

    /** As an export draws it: the color of the palette, or the photo, or white when the photo cannot be shown. */
    private suspend fun background(project: Project, width: Int, height: Int): FrameBackground =
        when (val background = project.background) {
            is Background.Solid -> FrameBackground.Solid(palette.colorOf(background.color))
            is Background.Photo -> {
                val bytes = store.readFile(project.id, ProjectFile.Background(background.fileExtension))
                val photo = bytes?.let { BackgroundDecoder.decode(it, width, height) }
                if (photo == null) {
                    logger.warn(TAG, "Background image unreadable")
                    FrameBackground.Solid(palette.white)
                } else {
                    FrameBackground.Photo(photo, palette.white)
                }
            }
        }

    private companion object {
        const val TAG = "Editor"
        const val PNG_QUALITY = 100
        const val MAX_RETRY_DELAY_MILLIS = 30_000L
        const val MAX_RETRY_SHIFT = 5

        /** How a cell or a patch is turned into PNG unless told otherwise; false when it could not be. */
        val PNG_COMPRESS: (Bitmap, OutputStream) -> Boolean = { image, out ->
            image.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, out)
        }

        /** `editor_brush_pressure_ink`, and so on: the name of the brush never changes once on a device. */
        fun pressureKey(kind: BrushKind) = booleanPreferencesKey(
            "editor_brush_pressure_" + kind.name.lowercase(Locale.ROOT),
        )

        /** The tour was finished or skipped (plan T-038). */
        val TOUR_SEEN_KEY = booleanPreferencesKey("editor_tour_seen")

        /** When the pack of pro brushes was opened, in milliseconds of the wall clock (plan T-023). */
        val BRUSH_PACK_KEY = longPreferencesKey("editor_brush_pack_unlocked_at")
        val SOUND_PACKS_KEY = longPreferencesKey("editor_sound_packs_unlocked_at")

        fun retryDelayMillis(attempt: Long): Long =
            min(1_000L shl attempt.coerceAtMost(MAX_RETRY_SHIFT.toLong()).toInt(), MAX_RETRY_DELAY_MILLIS)
    }
}
