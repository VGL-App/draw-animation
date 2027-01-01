package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap
import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Layer
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.OnionSkinSettings
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.OnionFrames
import com.vgl.draw.animation.feature.editor.drawing.OnionImages
import com.vgl.draw.animation.feature.editor.drawing.PatchCodec
import kotlinx.coroutines.flow.Flow

/**
 * What the drawing screen reads of a saved project and writes into it, and the "first stroke" mark of the device (spec
 * editor, KB-1, KB-2, KB-16). The screen writes only the cells drawn on, and only through
 * `ProjectRepository.saveCells`, which checks that the project is still there.
 *
 * It also packs the pixels the steps of the history keep ([PatchCodec]; spec editor, KB-11): in memory only, never
 * into a project. The reference layer to trace over is its [ReferenceStore] part (spec editor, KB-12; plan T-036),
 * the guidance of a lesson its [LessonGuides] part (KB-18; plan T-039).
 */
interface EditorRepository :
    PatchCodec,
    ReferenceStore,
    LessonGuides {
    /** The project, or null when it cannot be opened: missing, unreadable, or saved by a newer version of the app. */
    suspend fun open(id: ProjectId): Project?

    /**
     * Frame [frameIndex] of [project] in memory, at the size of the project's canvas, with its background. The cell of
     * a layer is the PNG in [edited] when there is one, the saved cell otherwise; a cell that is no image is an empty
     * cell. Throws [java.io.IOException] when the project files cannot be read.
     */
    suspend fun loadFrame(project: Project, frameIndex: Int, edited: Map<LayerId, ByteArray>): FrameContent

    /**
     * The PNG of every layer of [frame] drawn on since it was read. The marks of [frame] stay as they are. Throws
     * [java.io.IOException] when a PNG cannot be made.
     */
    suspend fun packEdited(frame: FrameContent): Map<LayerId, ByteArray>

    /**
     * The PNG of [images], the copies [FrameContent.takeEdited] made of the open frame. Every image is recycled, also
     * when packing fails. Throws [java.io.IOException] when a PNG cannot be made.
     */
    suspend fun pack(images: Map<LayerId, Bitmap>): Map<LayerId, ByteArray>

    /**
     * Writes the PNG [cells], by frame and layer, into project [id]. Never throws. When the outcome is not
     * [SaveOutcome.SAVED] the caller keeps its cells and calls again with all of them.
     */
    suspend fun saveCells(id: ProjectId, cells: Map<FrameId, Map<LayerId, ByteArray>>): SaveOutcome

    /**
     * Writes [layers] (order, switches, names) into `project.json` of project [id], and opens layers 6 to 10 of it when
     * [extraLayersUnlocked] (plan T-028); a project already open stays open, nothing else of it changes. Never throws.
     * [SaveOutcome.GONE] when the project is missing or unreadable: nothing is written then.
     */
    suspend fun saveLayers(id: ProjectId, layers: List<Layer>, extraLayersUnlocked: Boolean = false): SaveOutcome

    /**
     * Writes [frames] (their order, holds and camera keys) into `project.json` of project [id]; nothing else of it
     * changes (plan T-030). The cells of a frame left out stay in the folder. Never throws. [SaveOutcome.GONE] when
     * the project is missing or unreadable: nothing is written then.
     */
    suspend fun saveFrames(id: ProjectId, frames: List<Frame>): SaveOutcome

    /**
     * The PNG of every cell of the frames [frameIds] of [project], for the layers of [project], by frame and layer (plan
     * T-030): the PNG of [edited] when there is one, the saved cell otherwise; a cell with neither is left out. The
     * bytes are not decoded. Throws [java.io.IOException] when the project files cannot be read.
     */
    suspend fun readCells(
        project: Project,
        frameIds: List<FrameId>,
        edited: Map<FrameId, Map<LayerId, ByteArray>>,
    ): Map<FrameId, Map<LayerId, ByteArray>>

    /**
     * The onion skin of [frames] of [project] (spec editor, KB-8): the visible layers of the frames before drawn into
     * one image, those of the frames after into another, at the size of the canvas, without the background; null for
     * a side without frames. A frame of [inMemory] is drawn from there, its strokes not packed (plan T-061); a cell
     * of [edited] from its PNG; any other cell from the project. A cell that is no image is left out. Stops at the
     * next cell once cancelled. Throws [java.io.IOException] when the project files cannot be read, and
     * [OutOfMemoryError] when an image cannot be made.
     */
    suspend fun loadOnionSkin(
        project: Project,
        frames: OnionFrames,
        edited: Map<FrameId, Map<LayerId, ByteArray>>,
        inMemory: Map<FrameId, FrameContent>,
    ): OnionImages

    /**
     * The frames of [project] as playback shows them (spec editor, KB-10; plan T-035), at the size of
     * [PlaybackFrames]: a frame of [inMemory] is drawn from there (the open frame, a frame whose strokes are not packed),
     * a cell of [edited] from its PNG, any other cell from the project; hidden layers are left out. The photo of the
     * background, if any, is read here once. Every frame goes through the camera of the project, as in the exported
     * file (spec editor, KB-15). Throws [java.io.IOException] when it cannot be read.
     */
    suspend fun openPlayback(
        project: Project,
        edited: Map<FrameId, Map<LayerId, ByteArray>>,
        inMemory: Map<FrameId, FrameContent>,
    ): PlaybackFrames

    /**
     * Draws the thumbnails of the timeline for [project] (spec editor, KB-1; plan T-059), at its canvas size and with
     * its background; the layers and the cells are given to each drawing. The photo of the background, if any, is read
     * here once. Throws [java.io.IOException] when it cannot be read, and [OutOfMemoryError] when it cannot be decoded.
     */
    suspend fun openThumbnails(project: Project): FrameThumbnails

    /**
     * Writes [settings] into `project.json` of project [id]; nothing else of it changes. Never throws.
     * [SaveOutcome.GONE] when the project is missing or unreadable: nothing is written then.
     */
    suspend fun saveOnionSkin(id: ProjectId, settings: OnionSkinSettings): SaveOutcome

    /**
     * Writes [frameRate] into `project.json` of project [id]; nothing else of it changes. Never throws.
     * [SaveOutcome.GONE] when the project is missing or unreadable: nothing is written then (plan T-031).
     */
    suspend fun saveFrameRate(id: ProjectId, frameRate: FrameRate): SaveOutcome

    /**
     * Writes the switch of the camera, [camera], into `project.json` of project [id]; nothing else of it changes: the
     * keys are in the frames ([saveFrames]). Never throws. [SaveOutcome.GONE] when the project is missing or
     * unreadable: nothing is written then (plan T-037).
     */
    suspend fun saveCamera(id: ProjectId, camera: CameraSettings): SaveOutcome

    /**
     * Writes the step (from 0) a lesson project is on into `project.json` of project [id]; nothing else of it changes,
     * and nothing is written when it is no lesson. Never throws, as [saveCamera] (plan T-039).
     */
    suspend fun saveLessonStep(id: ProjectId, step: Int): SaveOutcome

    /**
     * Copies [bytes] to `sounds/<id>.<ext>` of project [id], then adds [clip] to its `project.json`; nothing else of
     * it changes (plan T-032). Never throws. [SaveOutcome.GONE] when the project is missing or unreadable, and
     * [SaveOutcome.FAILED] when [clip] starts at a frame `project.json` does not have yet: nothing is written then. When
     * `project.json` cannot be written, the copy is deleted again.
     */
    suspend fun addSound(id: ProjectId, clip: SoundClip, bytes: ByteArray): SaveOutcome

    /** Draws the thumbnail of project [id] again from its saved cells. Never throws. */
    suspend fun updateThumbnail(id: ProjectId)

    /** Whether a first stroke was already drawn on this device. */
    suspend fun firstStrokeDrawn(): Boolean

    /** Remembers that a stroke was drawn on this device; false when that could not be written. */
    suspend fun markFirstStrokeDrawn(): Boolean

    /**
     * Whether the tour of the drawing screen was finished or skipped on this device (spec editor, KB-17, section 6).
     * True when that cannot be read: a user who saw it is not stopped again by a read that failed.
     */
    suspend fun tourSeen(): Boolean

    /** Remembers that; throws [java.io.IOException] when it cannot be written. */
    suspend fun markTourSeen()

    /** The "Stylus pressure" of the settings: what a brush not set on its own follows (spec editor, KB-2). */
    val stylusPressureDefault: Flow<Boolean>

    /**
     * The pressure switch of every brush the user set on its own, kept on the device (spec editor, section 6). A brush
     * never set is not in the map. A read that fails gives an empty map, then is tried again.
     */
    val brushPressure: Flow<Map<BrushKind, Boolean>>

    /** Keeps the pressure switch of [kind] on the device. Throws [java.io.IOException] when it cannot be written. */
    suspend fun setBrushPressure(kind: BrushKind, on: Boolean)

    /**
     * When the pack of pro brushes was last opened, in milliseconds of the wall clock; null when it never was (spec
     * editor, KB-3, section 6). A read that fails gives null, then is tried again.
     */
    val brushPackUnlockedAt: Flow<Long?>

    /** Keeps when the pack of pro brushes was opened. Throws [java.io.IOException] when it cannot be written. */
    suspend fun setBrushPackUnlockedAt(epochMillis: Long)

    /**
     * When the effect packs were last opened, in milliseconds of the wall clock; null when they never were (spec
     * editor, KB-14; plan T-034). A read that fails gives null, then is tried again.
     */
    val soundPacksUnlockedAt: Flow<Long?>

    /** Keeps when the effect packs were opened. Throws [java.io.IOException] when it cannot be written. */
    suspend fun setSoundPacksUnlockedAt(epochMillis: Long)

    /** The wall clock, in milliseconds: what the 24 hours of the pro brushes and the effect packs are counted on. */
    fun nowMillis(): Long
}

/** How [EditorRepository.saveCells] ended. */
enum class SaveOutcome {
    SAVED,

    /** The device has no space left. */
    NO_SPACE,

    /** Any other write error. */
    FAILED,

    /** The project was deleted or can no longer be read: nothing was written, and nothing will be. */
    GONE,
}
