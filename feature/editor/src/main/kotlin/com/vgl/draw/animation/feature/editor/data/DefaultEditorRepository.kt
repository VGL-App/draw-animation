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
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.Layer
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.OnionSkinSettings
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.canvasSize
import com.vgl.draw.animation.core.project.render.BackgroundDecoder
import com.vgl.draw.animation.core.project.render.BackgroundPalette
import com.vgl.draw.animation.core.project.render.FrameBackground
import com.vgl.draw.animation.core.project.render.ProjectThumbnails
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
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import javax.inject.Inject
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withContext

/**
 * Reads through [ProjectStore] and writes only through [ProjectRepository.saveCells], never into the store itself:
 * writing into a project that was deleted meanwhile would bring it back without its drawings (plan T-018, section 6),
 * and the repository checks under its lock that the project is still there. The thumbnail is drawn by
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
    private val compressPng: (Bitmap, OutputStream) -> Boolean,
) : EditorRepository {
    @Inject constructor(
        store: ProjectStore,
        projects: ProjectRepository,
        thumbnails: ProjectThumbnails,
        settings: DeviceSettingsRepository,
        logger: AppLogger,
        dataStore: DataStore<Preferences>,
    ) : this(store, projects, thumbnails, settings, logger, dataStore, PNG_COMPRESS)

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

    override val brushPackUnlockedAt: Flow<Long?> = dataStore.data
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            // Not the message: it may hold a path.
            logger.warn(TAG, "Brush pack not read: ${cause.javaClass.simpleName}")
            emit(emptyPreferences())
            delay(retryDelayMillis(attempt))
            true
        }
        .map { it[BRUSH_PACK_KEY] }
        .distinctUntilChanged()

    override suspend fun setBrushPackUnlockedAt(epochMillis: Long) {
        dataStore.edit { it[BRUSH_PACK_KEY] = epochMillis }
    }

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
            val stored = (store.read(id) as? ProjectReadResult.Ok)?.project ?: return SaveOutcome.GONE
            // The mark only opens: a round with an older copy never locks a project opened already.
            projects.save(
                stored.copy(layers = layers, extraLayersUnlocked = stored.extraLayersUnlocked || extraLayersUnlocked),
            )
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

    // Skeleton of plan T-029, step 3: nothing drawn nor written yet.
    override suspend fun loadOnionSkin(
        project: Project,
        frames: OnionFrames,
        edited: Map<FrameId, Map<LayerId, ByteArray>>,
        inMemory: Map<FrameId, FrameContent>,
    ): OnionImages = OnionImages(before = null, after = null)

    override suspend fun saveOnionSkin(id: ProjectId, settings: OnionSkinSettings): SaveOutcome = SaveOutcome.SAVED

    override suspend fun updateThumbnail(id: ProjectId) {
        thumbnails.update(id)
    }

    override suspend fun firstStrokeDrawn(): Boolean = settings.firstStrokeDrawn.first()

    override suspend fun markFirstStrokeDrawn(): Boolean = settings.markFirstStrokeDrawn()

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

        /** When the pack of pro brushes was opened, in milliseconds of the wall clock (plan T-023). */
        val BRUSH_PACK_KEY = longPreferencesKey("editor_brush_pack_unlocked_at")

        fun retryDelayMillis(attempt: Long): Long =
            min(1_000L shl attempt.coerceAtMost(MAX_RETRY_SHIFT.toLong()).toInt(), MAX_RETRY_DELAY_MILLIS)
    }
}
