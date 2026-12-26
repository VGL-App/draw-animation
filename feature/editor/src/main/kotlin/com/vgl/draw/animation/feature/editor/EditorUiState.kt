package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.canvasSize
import com.vgl.draw.animation.core.project.render.CAMERA_ORIGIN
import com.vgl.draw.animation.core.project.render.cameraAt
import com.vgl.draw.animation.feature.editor.data.BasicEffect
import com.vgl.draw.animation.feature.editor.data.EffectPack
import com.vgl.draw.animation.feature.editor.data.ReferenceFailure
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.drawing.BrushSpec
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.OnionImages
import com.vgl.draw.animation.feature.editor.drawing.Ruler
import com.vgl.draw.animation.feature.editor.drawing.ShapeSpec
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.TextSpec
import com.vgl.draw.animation.feature.editor.drawing.cameraWhenOn
import com.vgl.draw.animation.feature.editor.drawing.mirrored
import com.vgl.draw.animation.feature.editor.drawing.snap

/** Every state of the drawing screen (spec editor, KB-1, KB-22). */
sealed interface EditorUiState {
    /** The project is being read. */
    data object Loading : EditorUiState

    /** The editor flag was off when the screen opened: the shell goes back and shows "Coming soon" (KB-22). */
    data object Disabled : EditorUiState

    /** The project cannot be opened; the screen offers "Try again". */
    data object Failed : EditorUiState

    /**
     * [project] is open at frame [frameIndex] (from 0). [frame] is that frame in memory, null while it is being read
     * and when reading failed: the canvas then shows the background only, and nothing can be drawn. The images of
     * [frame] change in place when a stroke is drawn; [revision] then goes up, so the canvas draws again.
     * [exportEnabled] follows the Export flag. [saveStatus] says whether every stroke is in the project (spec editor,
     * KB-16). [canUndo] and [canRedo] follow the history of steps (KB-11).
     *
     * [brush] and [eraser] are the settings of the two tools (KB-2), [fill] those of the fill tool (KB-4);
     * [pressureOn] is whether the brush chosen follows the pressure of a stylus: its own switch when the user set one,
     * the default of the settings otherwise. [sheet] is the sheet open (at the bottom, or the menu of "more"), null
     * when none is. [eyedropper] is true from the
     * "Eyedropper" of the menu until a color is picked on the canvas: one finger then picks, it does not draw.
     *
     * [proUnlocked] is whether the pack of pro brushes is open now (24 hours from the rewarded ad, KB-3);
     * [proInvite] is whether the "Brush" sheet shows the card that invites to watch the ad, after a tap on a locked
     * brush.
     *
     * [selection] is the part of the selected layer lifted with the selection tool, while it is (spec editor, KB-5).
     *
     * [onion] is the onion skin of [frame] once drawn, null while it is being drawn, when it is off, and when it could
     * not be drawn (spec editor, KB-8).
     *
     * [frameSelection] is the frames chosen on the timeline while it selects many (spec editor, KB-9), null
     * otherwise; [copiedFrames] how many frames "Copy" keeps in memory for "Paste frames", 0 when none.
     *
     * The "Sound" sheet (spec editor, KB-13; plan T-032): [recording] is the voice being recorded, null when none is;
     * [micAccess] what the latest answer about the microphone was; [showMicSettings] whether the sheet shows the card
     * that leads to the settings of the app, after "Record" once the permission was refused for good; [soundBusy]
     * while a sound is being copied into the project, when "Music" and "Record" do nothing. [effects] is the list of
     * the basic set of effects that "Effects" shows in place of the project's sounds, null while they show (plan
     * T-033).
     *
     * [playback] is the animation playing (spec editor, KB-10; plan T-035), null when it does not play. [frameIndex]
     * stays the frame open for drawing while it plays; [shownFrameIndex] is the one the timeline shows.
     */
    data class Ready(
        val project: Project,
        val frameIndex: Int,
        val tool: EditorTool,
        val frame: FrameContent?,
        val exportEnabled: Boolean,
        val canUndo: Boolean = false,
        val canRedo: Boolean = false,
        val revision: Int = 0,
        val saveStatus: SaveStatus = SaveStatus.SAVED,
        val brush: BrushSettings = BrushSettings(),
        val eraser: EraserSettings = EraserSettings(),
        val fill: FillSettings = FillSettings(),
        val pressureOn: Boolean = true,
        val sheet: EditorSheet? = null,
        val eyedropper: Boolean = false,
        val proUnlocked: Boolean = false,
        val proInvite: Boolean = false,
        val shape: ShapeSettings = ShapeSettings(),
        val text: TextSettings = TextSettings(),
        val draft: TextDraft? = null,
        val ruler: Ruler? = null,
        val symmetry: Boolean = false,
        val activeLayerId: LayerId = project.layers.last().id,
        val selection: SelectionUi? = null,
        val onion: OnionImages? = null,
        val frameSelection: FrameSelection? = null,
        val copiedFrames: Int = 0,
        val recording: VoiceRecording? = null,
        val micAccess: MicAccess = MicAccess.UNKNOWN,
        val showMicSettings: Boolean = false,
        val soundBusy: Boolean = false,
        val effects: EffectsPanel? = null,
        val playback: PlaybackUi? = null,
        // The set [effects] shows: null for the basic set (plan T-034).
        val openPack: EffectPack? = null,
        // Whether the effect packs are open, for 24 hours after a reward (spec editor, KB-14).
        val packsUnlocked: Boolean = false,
        // What the latest tap on a locked pack led to, while the "Sound" sheet is open.
        val packOffer: PackOffer? = null,
        // The image of the reference layer under the open frame, once read (spec editor, KB-12; plan T-036).
        val referenceImage: Bitmap? = null,
        // The photo or video being copied into the project, null when none is.
        val referenceImport: ReferenceProgress? = null,
        // The camera of the open frame while a finger or a slider changes it, not a step yet (plan T-037).
        val cameraEdit: CameraKey? = null,
        // The step of the tour that shows, null when none does (spec editor, KB-17; plan T-038).
        val tour: TourStep? = null,
        // The step of the lesson being done, null in a project that is no lesson in progress (KB-18; plan T-039).
        val lesson: LessonUi? = null,
    ) : EditorUiState {
        /** Whether the card of the lesson shows: once its steps are there or failed, not while the animation plays. */
        val lessonCardShown: Boolean
            get() = lesson != null && (lesson.loaded || lesson.failed) && playback == null

        /**
         * Whether the canvas draws the red guide of the step: only over the frame of the step, by its place on the
         * timeline (the last one when there are fewer), never while the animation plays (plan T-039).
         */
        val lessonGuideShown: Boolean
            get() = lesson?.guide != null &&
                playback == null &&
                frameIndex == lesson.frameIndex.coerceAtMost(project.frames.lastIndex)

        /** The camera of the open frame on the "Camera" sheet, also while the camera is off (spec editor, KB-15). */
        val cameraKey: CameraKey get() = cameraEdit ?: cameraWhenOn(project, frameIndex)

        /**
         * The camera the canvas draws the frame through: the frame's own while the camera tool is chosen, none for any
         * other tool, whose strokes have to land under the finger, and none for the eyedropper, which reads the color
         * at that place of the canvas. Pressing play does not change it: the open frame stays as it was until the first
         * frame playing is drawn, which comes with its camera drawn in. The only place that decides it (plans T-037,
         * T-070).
         */
        val shownCamera: CameraKey
            get() = when {
                tool != EditorTool.CAMERA || eyedropper -> CAMERA_ORIGIN
                else -> cameraEdit ?: cameraAt(project, frameIndex)
            }

        /**
         * Whether the canvas draws [referenceImage] under the frame: the only place that decides it, never while the
         * animation plays (plan T-036, question 1).
         */
        val referenceShown: Boolean
            get() = project.reference?.visible == true && referenceImage != null && playback == null

        /**
         * Whether the canvas draws [onion] under the frame: the only place that decides it (spec editor, KB-8), never
         * while the animation plays (plan T-035).
         */
        val onionShown: Boolean get() = project.onionSkin.enabled && onion != null && playback == null

        /** The frame the timeline shows: the one playing while the animation plays, the open one otherwise. */
        val shownFrameIndex: Int get() = playback?.frameIndex ?: frameIndex

        /**
         * The strokes a stroke of the finger becomes on a canvas [width] pixels wide: put on the edge of the [ruler]
         * when it is on, then with its mirror when [symmetry] is on (spec editor, KB-5, criteria 5 and 6). The canvas
         * draws the stroke under the finger this way and the view model draws the stroke done this way, so both agree.
         */
        fun guide(stroke: Stroke, width: Int): List<Stroke> {
            val placed = ruler?.let { stroke.copy(points = it.snap(stroke.points, width)) } ?: stroke
            return if (symmetry) listOf(placed, placed.mirrored(width)) else listOf(placed)
        }

        /** How many layers the project may have: 5, or 10 once layers 6 to 10 were opened for it (KB-6, KB-7). */
        val layerLimit: Int
            get() = if (project.extraLayersUnlocked) ToolLimits.EXTRA_LAYER_LIMIT else ToolLimits.FREE_LAYER_LIMIT

        /** Whether "Add layer" asks for the rewarded ad of layers 6 to 10: five free layers used, not opened (KB-7). */
        val layerUnlockNeeded: Boolean
            get() = !project.extraLayersUnlocked && project.layers.size >= ToolLimits.FREE_LAYER_LIMIT

        /** Whether the layer chosen shows: nothing is drawn into a hidden one (plan T-027, question 5). */
        val activeLayerVisible: Boolean get() = project.layers.firstOrNull { it.id == activeLayerId }?.visible == true

        /** How a drag of the shape tool is drawn: the color chosen, as a fill (spec editor, KB-5, question 23). */
        fun shapeSpec(): ShapeSpec = ShapeSpec(shape.kind, shape.strokePx.toFloat(), fillColor(), shape.filled)

        /**
         * The text being typed as it is drawn, null when none is, or it has no visible character. 1 pt is the canvas's
         * short side / 288, so a size looks the same on every resolution and ratio.
         */
        fun textSpec(): TextSpec? {
            val typed = draft?.text?.takeIf { it.isNotBlank() } ?: return null
            val size = canvasSize(project.aspectRatio, project.resolution)
            val pxPerPt = minOf(size.width, size.height) / ToolLimits.PT_PER_SHORT_SIDE
            return TextSpec(typed, text.font, text.sizePt * pxPerPt, TextPalette.colors[text.colorIndex])
        }

        /** The color of a fill: the color chosen, the ink of T-019 until the user chooses one (spec editor, KB-4). */
        fun fillColor(): Int = brush.argb ?: EditorBrushDefaults.pencil(project.background).argb

        /**
         * How a stroke of the tool chosen is drawn: the only place strokes get their brush. Null for a tool that does
         * not draw with one finger, and while the eyedropper is on. The color is the one chosen, the ink of T-019
         * until the user chooses one.
         */
        fun strokeSpec(): BrushSpec? = if (eyedropper) {
            null
        } else {
            when (tool) {
                EditorTool.BRUSH -> BrushSpec(
                    kind = brush.kind,
                    sizePx = brush.sizePx.toFloat(),
                    argb = brush.argb ?: EditorBrushDefaults.pencil(project.background).argb,
                    opacityPercent = brush.opacityPercent,
                    stabilizerPercent = brush.stabilizerPercent,
                    pressure = pressureOn,
                )
                EditorTool.ERASER -> EditorBrushDefaults.eraser(eraser.sizePx.toFloat(), eraser.softnessPercent)
                else -> null
            }
        }
    }
}

/** Whether the strokes are in the project; the status line under the project name follows it (spec editor, KB-16). */
enum class SaveStatus {
    /** Nothing is waiting to be written. */
    SAVED,

    /** Strokes were drawn since the latest write, or are being written. */
    UNSAVED,

    /** The latest write failed, or the project is gone; the strokes are still on the screen. */
    FAILED,
}

/** The tools of the toolbar, top to bottom. [CAMERA] is the virtual camera of the project, not the device's camera. */
enum class EditorTool(@DrawableRes val icon: Int, @StringRes val label: Int) {
    BRUSH(R.drawable.ic_editor_brush, R.string.editor_tool_brush),
    ERASER(R.drawable.ic_editor_ink_eraser, R.string.editor_tool_eraser),
    FILL(R.drawable.ic_editor_format_color_fill, R.string.editor_tool_fill),
    SELECT(R.drawable.ic_editor_lasso_select, R.string.editor_tool_select),
    SHAPE(R.drawable.ic_editor_shapes, R.string.editor_tool_shape),
    TEXT(R.drawable.ic_editor_title, R.string.editor_tool_text),
    CAMERA(R.drawable.ic_editor_videocam, R.string.editor_tool_camera),
}

/** One-time events of the drawing screen. */
sealed interface EditorEffect {
    /** The frame just chosen could not be drawn. */
    data object FrameFailed : EditorEffect

    /**
     * A write did not work: [outcome] is never [SaveOutcome.SAVED]. [leaving] when Back asked for that write: the
     * screen stays, and the next Back leaves without saving.
     */
    data class SaveFailed(val outcome: SaveOutcome, val leaving: Boolean) : EditorEffect

    /** Everything is written, or cannot be: the screen is left. */
    data object Leave : EditorEffect

    /** Everything is written: the Export screen of [projectId] opens. */
    data class Export(val projectId: ProjectId) : EditorEffect

    /** The last step of the lesson is done and everything is written (spec editor, KB-18). */
    data class LessonDone(val lessonId: String, val projectId: ProjectId) : EditorEffect

    /** No image of "Show me" could be shown (plan T-039). */
    data object LessonDemoFailed : EditorEffect

    /** A layer past the tenth is not built yet: the screen says "Coming soon". */
    data object ComingSoon : EditorEffect

    /** A setting kept on the device (the pressure switch of a brush) could not be written. */
    data object SettingNotSaved : EditorEffect

    /** The frames to copy, duplicate or paste could not be read: nothing changed (spec editor, KB-9). */
    data object FramesCopyFailed : EditorEffect

    /** "Music": the system picker of audio files opens (spec editor, KB-13). */
    data object PickMusic : EditorEffect

    /** "Record" without the microphone permission: the system asks for it. */
    data object RequestMicPermission : EditorEffect

    /** "Open settings" of the card: the settings of the app open, to allow the microphone there. */
    data object OpenAppSettings : EditorEffect

    /** The microphone permission was refused: the screen says recording needs it. */
    data object MicNeeded : EditorEffect

    /** A sound could not be added: nothing changed in the project. */
    data class SoundFailed(val reason: SoundFailure) : EditorEffect

    /** The frames could not be read or drawn for playback: it stopped (plan T-035). */
    data object PlaybackFailed : EditorEffect

    /** "Import photo or video": the system photo picker opens (spec editor, KB-12). */
    data object PickReference : EditorEffect

    /** The photo or video was not imported: nothing changed in the project. */
    data class ReferenceFailed(val reason: ReferenceFailure) : EditorEffect

    /** The reference layer could not be removed: it shows again. */
    data object ReferenceNotRemoved : EditorEffect
}

/** The import of a photo or video: [done] of [total] images written, [total] 0 until it is known (plan T-036). */
data class ReferenceProgress(val done: Int = 0, val total: Int = 0)

/** Why a sound was not added (plan T-032). */
enum class SoundFailure {
    /** The file picked is larger than `MusicFile.MAX_BYTES` (32 MB), or than the memory left. */
    TOO_LARGE,

    /** The file picked is no sound. */
    NOT_AUDIO,

    /** The file picked could not be read. */
    UNREADABLE,

    /** The microphone could not start, or the recording was too short to keep. */
    RECORD_FAILED,

    /** The device has no space left. */
    NO_SPACE,

    /** Any other write error, or the project is gone. */
    SAVE_FAILED,
}

/** The voice being recorded: [name] it will have, from frame [startFrameId], for [elapsedMillis] so far. */
data class VoiceRecording(val startFrameId: FrameId, val name: String, val elapsedMillis: Long = 0L)

/** What the latest answer about the microphone was (plan T-032). */
enum class MicAccess {
    /** Not asked in this opening, or allowed: "Record" checks the permission again each time. */
    UNKNOWN,

    /** Refused once: "Record" asks again. */
    DENIED,

    /** Refused for good, the system asks no more: "Record" shows the card that leads to the settings. */
    BLOCKED,
}

/** The basic set of effects in the "Sound" sheet, after "Effects" (spec editor, KB-13; plan T-033). */
sealed interface EffectsPanel {
    /** The index and the files are being loaded. */
    data object Loading : EffectsPanel

    /** Every effect of the set is on the device: a tap adds one at the open frame. */
    data class Ready(val effects: List<BasicEffect>) : EffectsPanel

    /** The set could not be loaded: the panel offers "Try again"; music and recording still work. */
    data object Failed : EffectsPanel
}

/**
 * What a tap on a locked effect pack led to (spec editor, KB-14; plan T-034, section 3.1): [pack] is the one tapped,
 * the one whose list opens after the reward.
 */
data class PackOffer(val pack: EffectPack, val step: PackOfferStep)

enum class PackOfferStep {
    /** The index of every pack is being loaded, from the device or from R2: no ad is offered yet. */
    CHECKING,

    /** Every index is there: the invite with "Watch ad" shows. */
    INVITE,

    /** An index is missing or broken: a line and "Try again", no ad. */
    UNAVAILABLE,
}

/**
 * The frames selected on the timeline (spec editor, KB-9): [ids], never empty, and [anchor], the frame a long press
 * began the range on. [kept] are the frames selected before that long press: a range adds to them, never drops them.
 */
data class FrameSelection(val ids: Set<FrameId>, val anchor: FrameId, val kept: Set<FrameId> = emptySet())

/**
 * The animation playing (spec editor, KB-10; plan T-035): frame [frameIndex] shows, drawn in [image] (null until the
 * first frame is drawn: the canvas shows the open frame meanwhile); [loop] is the "Loop" chip.
 */
data class PlaybackUi(val frameIndex: Int, val image: Bitmap?, val loop: Boolean)
