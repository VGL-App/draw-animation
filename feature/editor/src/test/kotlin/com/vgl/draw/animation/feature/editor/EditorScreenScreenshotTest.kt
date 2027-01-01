package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vgl.draw.animation.core.ads.RewardedAdDialogCard
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ReferenceLayer
import com.vgl.draw.animation.core.project.model.ReferenceType
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.feature.editor.data.BasicEffect
import com.vgl.draw.animation.feature.editor.data.EffectPack
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.OnionImages
import com.vgl.draw.animation.feature.editor.drawing.Ruler
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import com.vgl.draw.animation.feature.editor.drawing.liftSelection
import com.vgl.draw.animation.feature.editor.drawing.withCameraKey
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests (Roborazzi) of the drawing screen. The two named after the design images in
 * docs/features/editor/design/screens/ use the English texts of the design, leave the design's 28 dp for the status
 * bar at the top, and show the design's project: 48 frames at frame 12, onion skin on, something to undo and redo,
 * and a white canvas. [drawingStrokes_light] is the same screen with strokes on the canvas (plan T-019).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorScreenScreenshotTest {
    @Test
    fun drawingNoAd_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_drawing-no-ad_light.png") {
            Screen(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun drawingNoAd_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_drawing-no-ad_dark.png") {
            Screen(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame: the canvas shrinks and "Export" is an icon. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun drawingNoAd_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_drawing-no-ad_small.png") {
            Screen(darkTheme = false)
        }
    }

    /** A phone on its side: the timeline is one row. */
    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xxhdpi")
    fun drawingNoAd_landscape() {
        captureRoboImage("src/test/screenshots/EditorScreen_drawing-no-ad_landscape.png") {
            Screen(darkTheme = false)
        }
    }

    /**
     * A frame with strokes of the pencil: a circle of 61 points, a wave of 41 points under it and a dot in the middle
     * of the circle. No design image has strokes; this one keeps how they look.
     */
    @Test
    fun drawingStrokes_light() {
        val project = sampleProject()
        val frame = sampleFrameContent(project)
        val brush = EditorBrushDefaults.pencil(project.background)
        val circle = (0..60).map {
            val angle = Math.toRadians(it * 6.0)
            StrokePoint(540f + 250f * cos(angle).toFloat(), 700f + 250f * sin(angle).toFloat(), pressure = 1f)
        }
        val wave = (0..40).map {
            StrokePoint(140f + it * 20f, 1300f + 80f * sin(it * PI / 10).toFloat(), pressure = 1f)
        }
        val dot = listOf(StrokePoint(540f, 700f, pressure = 1f))
        listOf(circle, wave, dot).forEach { frame.commit(project.layers.last().id, Stroke(brush, it)) }
        captureRoboImage("src/test/screenshots/EditorScreen_drawing-strokes_light.png") {
            Screen(darkTheme = false, statusBar = DesignStatusBar, frame = frame)
        }
    }

    /** The latest write failed: the status line says "unsaved" (plan T-020). No design image has this state. */
    @Test
    fun drawingNotSaved_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_drawing-not-saved_light.png") {
            Screen(darkTheme = false, statusBar = DesignStatusBar, saveStatus = SaveStatus.FAILED)
        }
    }

    /** Nothing to undo or redo: both buttons are dimmed (plan T-021). No design image has this state. */
    @Test
    fun drawingNothingToUndo_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_drawing-nothing-to-undo_light.png") {
            Screen(darkTheme = false, statusBar = DesignStatusBar, canUndo = false, canRedo = false)
        }
    }

    /** The "Layers" sheet of the design (plan T-027): four layers, Sketch hidden, Ball chosen, nothing drawn. */
    @Test
    fun layers_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_layers_light.png") {
            Screen(darkTheme = false, statusBar = DesignStatusBar, sheet = EditorSheet.LAYERS, project = DesignLayers)
        }
    }

    @Test
    fun layers_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_layers_dark.png") {
            Screen(darkTheme = true, statusBar = DesignStatusBar, sheet = EditorSheet.LAYERS, project = DesignLayers)
        }
    }

    /**
     * Frames 3 to 6 selected on the timeline of the design (plan T-030): 8 frames, frame 3 open, the ball of the
     * design in every thumbnail (plan T-059).
     */
    @Test
    fun timelineMultiselect_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_timeline-multiselect_light.png") {
            MultiselectScreen(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun timelineMultiselect_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_timeline-multiselect_dark.png") {
            MultiselectScreen(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame: the bar keeps its five buttons whole. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun timelineMultiselect_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_timeline-multiselect_small.png") {
            MultiselectScreen(darkTheme = false)
        }
    }

    @Composable
    private fun MultiselectScreen(darkTheme: Boolean, statusBar: Dp = 0.dp) {
        val project = sampleProject(frameCount = 8)
        // The design draws the ball in the secondary color of the theme.
        val ball = MultiselectBall.getValue(darkTheme)
        Screen(
            darkTheme = darkTheme,
            statusBar = statusBar,
            project = project,
            frameIndex = 2,
            frameSelection = FrameSelection((2..5).map { project.frames[it].id }.toSet(), project.frames[2].id),
            thumbnails = remember { designThumbnail(ball).let { image -> TimelineThumbnails(of = { image }) } },
        )
    }

    /**
     * The drawing of a thumbnail of the design, 36 x 64 dp, at 4 px a dp: "ground" 29 x 1 at (4, 50) and "ball" 8 x 8
     * at (11, 42) on white (design/context/EditorScreen_timeline-multiselect_light.md).
     */
    private fun designThumbnail(ball: Int): Bitmap = Bitmap.createBitmap(144, 256, Bitmap.Config.ARGB_8888).also {
        it.eraseColor(ProjectBackgroundColors.WHITE)
        Canvas(it).drawRect(16f, 200f, 132f, 204f, Paint().apply { color = DESIGN_INK })
        Canvas(it).drawCircle(60f, 184f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ball })
    }

    /**
     * The low frame with a 16:9 project on dark paper (plan T-059): every thumbnail has a drawing of its own, the ball
     * further on and higher frame after frame; frame 3 is open. No design image has this state.
     */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun timelineThumbnails_small() {
        val project = sampleProject(
            aspectRatio = AspectRatio.LANDSCAPE_16_9,
            background = Background.Solid(BackgroundColor.DARK),
        )
        val images = project.frames.withIndex().associate { (index, frame) -> frame.id to wideThumbnail(index) }
        captureRoboImage("src/test/screenshots/EditorScreen_timeline-thumbnails_small.png") {
            Screen(
                darkTheme = false,
                project = project,
                frameIndex = 2,
                thumbnails = TimelineThumbnails(of = images::get),
            )
        }
    }

    private fun wideThumbnail(index: Int): Bitmap = Bitmap.createBitmap(256, 144, Bitmap.Config.ARGB_8888).also {
        it.eraseColor(ProjectBackgroundColors.DARK)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ProjectBackgroundColors.WHITE }
        Canvas(it).drawRect(16f, 116f, 240f, 120f, paint)
        Canvas(it).drawCircle(40f + index % 8 * 25f, 92f - index % 8 * 8f, 20f, paint)
    }

    /** The low frame with five layers, the most the sheet holds for free. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun layers_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_layers_small.png") {
            Screen(darkTheme = false, sheet = EditorSheet.LAYERS, project = sampleLayersProject(extraLayers = 1))
        }
    }

    /**
     * The "Onion skin" sheet of the design (plan T-029): on, 2 before, 1 after, 45 %; the ball of frame 12 with the
     * ball of the frames before and of the frame after under it.
     */
    @Test
    fun onionSettings_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_onion-settings_light.png") {
            OnionScreen(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun onionSettings_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_onion-settings_dark.png") {
            OnionScreen(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame: the sheet under the top bar, its body scrolling to "Loop at the ends". */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun onionSettings_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_onion-settings_small.png") {
            OnionScreen(darkTheme = false)
        }
    }

    /**
     * The "Frame rate" sheet of the design (plan T-031): 12 fps chosen, 48 frames, over the screen of the onion
     * settings (the ball of frame 12 with its onion skin).
     */
    @Test
    fun frameRate_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_frame-rate_light.png") {
            OnionScreen(darkTheme = false, statusBar = DesignStatusBar, sheet = EditorSheet.FRAME_RATE)
        }
    }

    @Test
    fun frameRate_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_frame-rate_dark.png") {
            OnionScreen(darkTheme = true, statusBar = DesignStatusBar, sheet = EditorSheet.FRAME_RATE)
        }
    }

    /** The low frame: the six rates and the line under them whole. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun frameRate_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_frame-rate_small.png") {
            OnionScreen(darkTheme = false, sheet = EditorSheet.FRAME_RATE)
        }
    }

    /**
     * The "Hold frame" sheet of the design (plan T-031): frames 2 to 5 selected, held 2×, over the screen of the onion
     * settings.
     */
    @Test
    fun holdFrame_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_hold-frame_light.png") {
            HoldScreen(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun holdFrame_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_hold-frame_dark.png") {
            HoldScreen(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame: the four holds and the two lines whole. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun holdFrame_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_hold-frame_small.png") {
            HoldScreen(darkTheme = false)
        }
    }

    /**
     * The "Sound" sheet of the design (plan T-032): "Lofi beat.mp3", "Voice 1" from frame 8, "Boing" at frame 12, over
     * the screen of the onion settings.
     */
    @Test
    fun sound_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound_light.png") {
            SoundScreen(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun sound_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound_dark.png") {
            SoundScreen(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame with four sounds: the list scrolls, the three buttons whole. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun sound_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound_small.png") {
            SoundScreen(darkTheme = false, sounds = designSounds() + sampleVoice(20, 2_000L, n = 2))
        }
    }

    /** Recording "Voice 2" for 2 s: "Stop" and the line of the clock (plan T-032, question 3). No design image. */
    @Test
    fun soundRecording_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound-recording_light.png") {
            SoundScreen(
                darkTheme = false,
                statusBar = DesignStatusBar,
                recording = VoiceRecording(sampleFrameId(12), "Voice 2", 2_250L),
            )
        }
    }

    /** The permission refused for good: the card that leads to the settings (plan T-032, question 3). No design image. */
    @Test
    fun soundMicBlocked_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound-mic-blocked_light.png") {
            SoundScreen(darkTheme = false, statusBar = DesignStatusBar, showMicSettings = true)
        }
    }

    /** "Effects": the ten effects of the sample index of plan T-033, in place of the sounds. No design image. */
    @Test
    fun soundEffects_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound-effects_light.png") {
            SoundScreen(darkTheme = false, statusBar = DesignStatusBar, effects = EffectsPanel.Ready(tenEffects()))
        }
    }

    @Test
    fun soundEffects_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound-effects_dark.png") {
            SoundScreen(darkTheme = true, statusBar = DesignStatusBar, effects = EffectsPanel.Ready(tenEffects()))
        }
    }

    /** The set could not be loaded: the line and "Try again" (plan T-033, question 1). No design image. */
    @Test
    fun soundEffectsError_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound-effects-error_light.png") {
            SoundScreen(darkTheme = false, statusBar = DesignStatusBar, effects = EffectsPanel.Failed)
        }
    }

    /** The low frame with the ten effects: the list scrolls, the three buttons whole. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun soundEffects_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound-effects_small.png") {
            SoundScreen(darkTheme = false, effects = EffectsPanel.Ready(tenEffects()))
        }
    }

    /**
     * The design `sound-locked` (plan T-034): "Lofi beat.mp3" and "Boing", the two packs locked, and the invite after
     * a tap on "Cartoon".
     */
    @Test
    fun soundLocked_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound-locked_light.png") {
            SoundScreen(
                darkTheme = false,
                statusBar = DesignStatusBar,
                sounds = listOf(sampleMusic(), sampleEffect()),
                packOffer = PackOffer(EffectPack.CARTOON, PackOfferStep.INVITE),
            )
        }
    }

    @Test
    fun soundLocked_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound-locked_dark.png") {
            SoundScreen(
                darkTheme = true,
                statusBar = DesignStatusBar,
                sounds = listOf(sampleMusic(), sampleEffect()),
                packOffer = PackOffer(EffectPack.CARTOON, PackOfferStep.INVITE),
            )
        }
    }

    /** The low frame with four sounds and the invite: the sheet scrolled so the card shows whole. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun soundLocked_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound-locked_small.png") {
            SoundScreen(
                darkTheme = false,
                sounds = designSounds() + sampleVoice(20, 2_000L, n = 2),
                packOffer = PackOffer(EffectPack.CARTOON, PackOfferStep.INVITE),
            )
        }
    }

    /** The packs are not on R2 yet (plan T-034, question 2): the line and "Try again", no ad. No design image. */
    @Test
    fun soundPacksError_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_sound-packs-error_light.png") {
            SoundScreen(
                darkTheme = false,
                statusBar = DesignStatusBar,
                sounds = listOf(sampleMusic(), sampleEffect()),
                packOffer = PackOffer(EffectPack.CARTOON, PackOfferStep.UNAVAILABLE),
            )
        }
    }

    /** The ten effects of src/test/resources/sounds/basic/v1/index.json. */
    private fun tenEffects(): List<BasicEffect> = listOf(
        BasicEffect("boing", "Boing", "m4a", 620L),
        BasicEffect("pop", "Pop", "m4a", 180L),
        BasicEffect("swoosh", "Swoosh", "m4a", 540L),
        BasicEffect("click", "Click", "m4a", 90L),
        BasicEffect("ding", "Ding", "m4a", 1_200L),
        BasicEffect("thud", "Thud", "m4a", 400L),
        BasicEffect("splash", "Splash", "m4a", 900L),
        BasicEffect("whistle", "Whistle", "m4a", 1_500L),
        BasicEffect("clap", "Clap", "m4a", 300L),
        BasicEffect("footsteps", "Footsteps", "m4a", 2_000L),
    )

    @Composable
    private fun SoundScreen(
        darkTheme: Boolean,
        statusBar: Dp = 0.dp,
        sounds: List<SoundClip> = designSounds(),
        recording: VoiceRecording? = null,
        showMicSettings: Boolean = false,
        effects: EffectsPanel? = null,
        packOffer: PackOffer? = null,
    ) {
        OnionScreen(
            darkTheme = darkTheme,
            statusBar = statusBar,
            sheet = EditorSheet.SOUND,
            project = sampleProject(sounds = sounds),
            recording = recording,
            showMicSettings = showMicSettings,
            effects = effects,
            packOffer = packOffer,
        )
    }

    /**
     * Playback of the design (plan T-035): frame 24 of 48 plays at 12 fps, "Loop" on, frame 12 open for drawing; the
     * frame playing is the ball on the ground of design/context/EditorScreen_playing_light.md, drawn at the size
     * playback draws a 1080p frame (540 x 960).
     */
    @Test
    fun playing_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_playing_light.png") {
            PlayingScreen(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun playing_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_playing_dark.png") {
            PlayingScreen(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame: the row of the timeline keeps "Loop", the counter, stop, the frame rate and duplicate. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun playing_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_playing_small.png") {
            PlayingScreen(darkTheme = false)
        }
    }

    @Composable
    private fun PlayingScreen(darkTheme: Boolean, statusBar: Dp = 0.dp) {
        val image = remember {
            Bitmap.createBitmap(PLAYING_WIDTH, PLAYING_HEIGHT, Bitmap.Config.ARGB_8888).also {
                val canvas = Canvas(it)
                canvas.drawColor(android.graphics.Color.WHITE)
                canvas.scale(PLAYING_WIDTH / 1080f, PLAYING_HEIGHT / 1920f)
                canvas.drawRect(DesignGround, Paint().apply { color = DESIGN_INK })
                canvas.drawCircle(
                    DesignPlayingBall.x,
                    DesignPlayingBall.y,
                    DESIGN_PLAYING_RADIUS,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = DESIGN_BALL_LINE
                        color = DESIGN_INK
                    },
                )
            }
        }
        Screen(
            darkTheme = darkTheme,
            statusBar = statusBar,
            playback = PlaybackUi(frameIndex = 23, image = image, loop = true),
        )
    }

    @Composable
    private fun HoldScreen(darkTheme: Boolean, statusBar: Dp = 0.dp) {
        val base = sampleProject()
        val selected = (1..4).map { base.frames[it].id }.toSet()
        val project = base.copy(frames = base.frames.map { if (it.id in selected) it.copy(hold = 2) else it })
        OnionScreen(
            darkTheme = darkTheme,
            statusBar = statusBar,
            sheet = EditorSheet.HOLD,
            project = project,
            frameSelection = FrameSelection(selected, project.frames[1].id),
        )
    }

    /**
     * The "Reference" sheet of the design (plan T-036): 40 %, shown; the photo of the design (sky, sun, hill) under
     * the ball of frame 12 and its onion skin.
     */
    @Test
    fun reference_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_reference_light.png") {
            ReferenceScreen(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun reference_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_reference_dark.png") {
            ReferenceScreen(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame: "Remove reference" whole. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun reference_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_reference_small.png") {
            ReferenceScreen(darkTheme = false)
        }
    }

    /** The first step of the tour of the design (plan T-038). */
    @Test
    fun tour_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_tour_light.png") {
            TourScreen(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun tour_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_tour_dark.png") {
            TourScreen(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame, at the step whose target has to be scrolled into view. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun tour_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_tour_small.png") {
            TourScreen(darkTheme = false, step = TourStep.MORE)
        }
    }

    @Composable
    private fun TourScreen(darkTheme: Boolean, statusBar: Dp = 0.dp, step: TourStep = TourStep.DRAW) {
        OnionScreen(darkTheme = darkTheme, statusBar = statusBar, sheet = null, tour = step)
    }

    /** Step 3 of the lesson of the design, its red guide over the canvas (plan T-039). */
    @Test
    fun lessonStep_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_lesson-step_light.png") {
            LessonScreen(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun lessonStep_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_lesson-step_dark.png") {
            LessonScreen(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame: the toolbar scrolls over the card. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun lessonStep_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_lesson-step_small.png") {
            LessonScreen(darkTheme = false)
        }
    }

    @Composable
    private fun LessonScreen(darkTheme: Boolean, statusBar: Dp = 0.dp) {
        val guide = remember { designGuide() }
        OnionScreen(
            darkTheme = darkTheme,
            statusBar = statusBar,
            sheet = null,
            project = sampleLessonProject(),
            lesson = sampleLessonUi(guide),
        )
    }

    /**
     * The three "Guide" of design/context/EditorScreen_lesson-step_light.md: 60 dp across, the lowest 42 dp high, their
     * middles at (224, 91), (224, 225) and (224, 377) dp of the canvas, a dashed line of 2 dp.
     */
    private fun designGuide(): Bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888).also {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 7.5f
            color = DESIGN_GUIDE
            pathEffect = DashPathEffect(floatArrayOf(15f, 15f), 0f)
        }
        val canvas = Canvas(it)
        canvas.drawOval(735f, 236.25f, 945f, 446.25f, paint)
        canvas.drawOval(735f, 738.75f, 945f, 948.75f, paint)
        canvas.drawOval(735f, 1335f, 945f, 1492.5f, paint)
    }

    /** The "Camera" sheet of the design: frame 12 at 120%, 0 degrees (plan T-037). */
    @Test
    fun camera_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_camera_light.png") {
            CameraScreen(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun camera_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_camera_dark.png") {
            CameraScreen(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame: the sheet scrolls, the canvas still shows above it. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun camera_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_camera_small.png") {
            CameraScreen(darkTheme = false)
        }
    }

    @Composable
    private fun CameraScreen(darkTheme: Boolean, statusBar: Dp = 0.dp) {
        val project = sampleProject().let {
            val id = it.frames[SAMPLE_FRAME_INDEX].id
            it.copy(
                camera = CameraSettings(enabled = true),
                frames = withCameraKey(it.frames, id, CameraKey(0f, 0f, 1.2f, 0f)),
            )
        }
        OnionScreen(
            darkTheme = darkTheme,
            statusBar = statusBar,
            sheet = EditorSheet.CAMERA,
            project = project,
            tool = EditorTool.CAMERA,
        )
    }

    /** A video being copied (plan T-036, question 4): no design image has it. */
    @Test
    fun referenceImporting_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_reference-importing_light.png") {
            Screen(
                darkTheme = false,
                statusBar = DesignStatusBar,
                frame = remember { sampleFrameContent() },
                sheet = EditorSheet.REFERENCE,
                referenceImport = ReferenceProgress(34, 120),
            )
        }
    }

    @Composable
    private fun ReferenceScreen(darkTheme: Boolean, statusBar: Dp = 0.dp) {
        OnionScreen(
            darkTheme = darkTheme,
            statusBar = statusBar,
            sheet = EditorSheet.REFERENCE,
            project = sampleProject().copy(reference = ReferenceLayer(ReferenceType.IMAGE, "jpg", frameCount = 1)),
            referenceImage = remember { designPhoto() },
        )
    }

    /** "Reference photo (40%)" of design/context/EditorScreen_reference_light.md, 288 x 512 dp of the canvas. */
    private fun designPhoto(): Bitmap = Bitmap.createBitmap(288, 512, Bitmap.Config.ARGB_8888).also {
        val canvas = Canvas(it)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, 512f, DESIGN_SKY, DESIGN_HORIZON, Shader.TileMode.CLAMP)
        canvas.drawPaint(paint)
        paint.shader = null
        paint.color = DESIGN_HILL
        canvas.drawOval(-60f, 380f, 360f, 600f, paint)
        paint.color = DESIGN_SUN
        canvas.drawOval(190f, 60f, 260f, 130f, paint)
    }

    @Composable
    private fun OnionScreen(
        darkTheme: Boolean,
        statusBar: Dp = 0.dp,
        referenceImage: Bitmap? = null,
        sheet: EditorSheet? = EditorSheet.ONION,
        project: Project = sampleProject(),
        tool: EditorTool = EditorTool.BRUSH,
        frameSelection: FrameSelection? = null,
        recording: VoiceRecording? = null,
        showMicSettings: Boolean = false,
        effects: EffectsPanel? = null,
        packOffer: PackOffer? = null,
        tour: TourStep? = null,
        lesson: LessonUi? = null,
    ) {
        val frame = remember {
            sampleFrameContent().also { frame ->
                frame.layers.last().bitmap = ball(frame, DesignBall.x, DesignBall.y, ground = true)
            }
        }
        val onion = remember(frame) {
            OnionImages(
                before = ball(frame, DesignBall.x, DESIGN_ONION_BEFORE_Y, config = Bitmap.Config.ALPHA_8),
                after = ball(frame, DesignBall.x, DESIGN_ONION_AFTER_Y, config = Bitmap.Config.ALPHA_8),
            )
        }
        Screen(
            darkTheme = darkTheme,
            statusBar = statusBar,
            frame = frame,
            sheet = sheet,
            tool = tool,
            onion = onion,
            referenceImage = referenceImage,
            project = project,
            tour = tour,
            lesson = lesson,
            frameSelection = frameSelection,
            recording = recording,
            showMicSettings = showMicSettings,
            effects = effects,
            packOffer = packOffer,
        )
    }

    /**
     * The ball of the design at ([x], [y]) of the canvas of [frame], and the ground when [ground]; alpha only
     * ([config] `ALPHA_8`) for the onion skin, as the repository makes it.
     */
    private fun ball(
        frame: FrameContent,
        x: Float,
        y: Float,
        ground: Boolean = false,
        config: Bitmap.Config = Bitmap.Config.ARGB_8888,
    ): Bitmap = Bitmap.createBitmap(frame.width, frame.height, config).also {
        if (ground) Canvas(it).drawRect(DesignGround, Paint().apply { color = DESIGN_INK })
        Canvas(it).drawCircle(
            x,
            y,
            DESIGN_BALL_RADIUS,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = DESIGN_BALL_LINE
                color = DESIGN_INK
            },
        )
    }

    /** The "Brush" sheet of the design: Ink chosen, 8 px, 100 %, 30 %, pressure on (plan T-022). */
    @Test
    fun toolBrush_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-brush_light.png") {
            Screen(darkTheme = false, statusBar = DesignStatusBar, sheet = EditorSheet.BRUSH, brush = DesignBrush)
        }
    }

    @Test
    fun toolBrush_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-brush_dark.png") {
            Screen(darkTheme = true, statusBar = DesignStatusBar, sheet = EditorSheet.BRUSH, brush = DesignBrush)
        }
    }

    /** The low frame with the tallest sheet: the whole sheet under the top bar, the close button seen. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun toolBrush_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-brush_small.png") {
            Screen(darkTheme = false, sheet = EditorSheet.BRUSH, brush = DesignBrush)
        }
    }

    /**
     * The "Brush" sheet after a tap on a locked pro brush (plan T-023): the invite over the twelve brushes, the four
     * pro ones locked; Ink chosen, 8 px.
     */
    @Test
    fun brushLocked_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_brush-locked_light.png") {
            Screen(
                darkTheme = false,
                statusBar = DesignStatusBar,
                sheet = EditorSheet.BRUSH,
                brush = DesignBrush,
                proInvite = true,
            )
        }
    }

    @Test
    fun brushLocked_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_brush-locked_dark.png") {
            Screen(
                darkTheme = true,
                statusBar = DesignStatusBar,
                sheet = EditorSheet.BRUSH,
                brush = DesignBrush,
                proInvite = true,
            )
        }
    }

    /** The low frame with the invite: the tallest sheet of the screen, its body scrolls under the close button. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun brushLocked_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_brush-locked_small.png") {
            Screen(darkTheme = false, sheet = EditorSheet.BRUSH, brush = DesignBrush, proInvite = true)
        }
    }

    /**
     * The rewarded dialog of layers 6 to 10 over the drawing screen (plan T-028): the card of :core:ads with the title
     * and the invite of the design, over the dim of the design.
     */
    @Test
    fun layerLocked_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_layer-locked_light.png") {
            LayerLocked(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun layerLocked_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_layer-locked_dark.png") {
            LayerLocked(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame: the whole card, both buttons in sight. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun layerLocked_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_layer-locked_small.png") {
            LayerLocked(darkTheme = false)
        }
    }

    /** The "Eraser" sheet of the design: the eraser chosen, 24 px, 0 %, off (plan T-060). */
    @Test
    fun toolEraser_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-eraser_light.png") {
            Screen(darkTheme = false, statusBar = DesignStatusBar, sheet = EditorSheet.ERASER, tool = EditorTool.ERASER)
        }
    }

    @Test
    fun toolEraser_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-eraser_dark.png") {
            Screen(darkTheme = true, statusBar = DesignStatusBar, sheet = EditorSheet.ERASER, tool = EditorTool.ERASER)
        }
    }

    /** The "Color" sheet of the design: #3E9BF5 chosen, 100 % (plan T-060, question 3). */
    @Test
    fun colorPicker_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_color-picker_light.png") {
            Screen(darkTheme = false, statusBar = DesignStatusBar, sheet = EditorSheet.COLOR, brush = DesignColor)
        }
    }

    @Test
    fun colorPicker_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_color-picker_dark.png") {
            Screen(darkTheme = true, statusBar = DesignStatusBar, sheet = EditorSheet.COLOR, brush = DesignColor)
        }
    }

    /** The "Fill" sheet of the design: "Medium · 4 px", 20 %, "Fill under lines" on (plan T-024). */
    @Test
    fun toolFill_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-fill_light.png") {
            Screen(darkTheme = false, statusBar = DesignStatusBar, sheet = EditorSheet.FILL, tool = EditorTool.FILL)
        }
    }

    @Test
    fun toolFill_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-fill_dark.png") {
            Screen(darkTheme = true, statusBar = DesignStatusBar, sheet = EditorSheet.FILL, tool = EditorTool.FILL)
        }
    }

    /** The low frame: the "Fill" sheet under the top bar, its body cut at the bottom and scrolling. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun toolFill_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-fill_small.png") {
            Screen(darkTheme = false, sheet = EditorSheet.FILL, tool = EditorTool.FILL)
        }
    }

    /** The "Shape" sheet of the design: "Rectangle", 6 px, "Fill shape" off (plan T-025). */
    @Test
    fun toolShape_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-shape_light.png") {
            Screen(darkTheme = false, statusBar = DesignStatusBar, sheet = EditorSheet.SHAPE, tool = EditorTool.SHAPE)
        }
    }

    @Test
    fun toolShape_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-shape_dark.png") {
            Screen(darkTheme = true, statusBar = DesignStatusBar, sheet = EditorSheet.SHAPE, tool = EditorTool.SHAPE)
        }
    }

    /**
     * The selection of the design: the ball lifted in its dashed box with four handles, the bar over the bottom of the
     * canvas, "Move" chosen (plan T-062).
     */
    @Test
    fun toolSelect_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-select_light.png") {
            SelectScreen(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun toolSelect_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-select_dark.png") {
            SelectScreen(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame: the bar still whole, over the bottom of the smaller canvas. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun toolSelect_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-select_small.png") {
            SelectScreen(darkTheme = false)
        }
    }

    @Composable
    private fun SelectScreen(darkTheme: Boolean, statusBar: Dp = 0.dp) {
        val frame = remember { sampleFrameContent() }
        val selection = remember(frame) {
            val cell = frame.layers.last()
            cell.bitmap = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888).also {
                // The ground of the design, outside the selection.
                Canvas(it).drawRect(DesignGround, Paint().apply { color = DESIGN_INK })
                Canvas(it).drawCircle(
                    DesignBall.x,
                    DesignBall.y,
                    DESIGN_BALL_RADIUS,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = DESIGN_BALL_LINE
                        color = DESIGN_INK
                    },
                )
            }
            SelectionUi(checkNotNull(frame.liftSelection(cell.layerId, DesignLasso)))
        }
        Screen(
            darkTheme = darkTheme,
            statusBar = statusBar,
            frame = frame,
            tool = EditorTool.SELECT,
            selection = selection,
        )
    }

    /** The low frame: the "Shape" sheet under the top bar, its body scrolling. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun toolShape_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_tool-shape_small.png") {
            Screen(darkTheme = false, sheet = EditorSheet.SHAPE, tool = EditorTool.SHAPE)
        }
    }

    /**
     * The "Text" sheet of the design: "BOING!" in its dashed box on the canvas, "Space Grotesk", 44 pt, the first
     * color (plan T-025). The field has the focus and its cursor blinks for ever: the clock stops and the image is
     * taken at a fixed time (CLAUDE.md, step 10).
     */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun toolText_light() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { TextScreen(darkTheme = false, statusBar = DesignStatusBar) }
        mainClock.advanceTimeBy(TEXT_CLOCK_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/EditorScreen_tool-text_light.png")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun toolText_dark() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { TextScreen(darkTheme = true, statusBar = DesignStatusBar) }
        mainClock.advanceTimeBy(TEXT_CLOCK_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/EditorScreen_tool-text_dark.png")
    }

    /** The low frame: "Done" and the field under the top bar, the canvas above the sheet. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun toolText_small() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { TextScreen(darkTheme = false) }
        mainClock.advanceTimeBy(TEXT_CLOCK_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/EditorScreen_tool-text_small.png")
    }

    /** The menu of "more" of the design: six rows, both switches off (plan T-026). */
    @Test
    fun moreMenu_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_more-menu_light.png") {
            Screen(darkTheme = false, statusBar = DesignStatusBar, sheet = EditorSheet.MORE)
        }
    }

    @Test
    fun moreMenu_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_more-menu_dark.png") {
            Screen(darkTheme = true, statusBar = DesignStatusBar, sheet = EditorSheet.MORE)
        }
    }

    /** The low frame: the menu is cut at the bottom of the toolbar and scrolls. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun moreMenu_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_more-menu_small.png") {
            Screen(darkTheme = false, sheet = EditorSheet.MORE)
        }
    }

    /** The ruler where it starts, with its chip under the canvas. */
    @Test
    fun ruler_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_ruler_light.png") {
            Screen(
                darkTheme = false,
                statusBar = DesignStatusBar,
                frame = remember {
                    sampleFrameContent()
                },
                ruler = DesignRuler,
            )
        }
    }

    @Test
    fun ruler_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_ruler_dark.png") {
            Screen(
                darkTheme = true,
                statusBar = DesignStatusBar,
                frame = remember {
                    sampleFrameContent()
                },
                ruler = DesignRuler,
            )
        }
    }

    /** The dashed axis in the middle of the canvas, with its chip. */
    @Test
    fun symmetry_light() {
        captureRoboImage("src/test/screenshots/EditorScreen_symmetry_light.png") {
            Screen(
                darkTheme = false,
                statusBar = DesignStatusBar,
                frame = remember {
                    sampleFrameContent()
                },
                symmetry = true,
            )
        }
    }

    @Test
    fun symmetry_dark() {
        captureRoboImage("src/test/screenshots/EditorScreen_symmetry_dark.png") {
            Screen(
                darkTheme = true,
                statusBar = DesignStatusBar,
                frame = remember {
                    sampleFrameContent()
                },
                symmetry = true,
            )
        }
    }

    /** The low frame with both on: two chips over the timeline, nothing of it hidden. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun guides_small() {
        captureRoboImage("src/test/screenshots/EditorScreen_guides_small.png") {
            Screen(darkTheme = false, frame = remember { sampleFrameContent() }, ruler = DesignRuler, symmetry = true)
        }
    }

    @Composable
    private fun TextScreen(darkTheme: Boolean, statusBar: Dp = 0.dp) {
        Screen(
            darkTheme = darkTheme,
            statusBar = statusBar,
            frame = remember { sampleFrameContent() },
            sheet = EditorSheet.TEXT,
            tool = EditorTool.TEXT,
            draft = DesignDraft,
        )
    }

    @Composable
    private fun Screen(
        darkTheme: Boolean,
        statusBar: Dp = 0.dp,
        frame: FrameContent? = null,
        saveStatus: SaveStatus = SaveStatus.SAVED,
        canUndo: Boolean = true,
        canRedo: Boolean = true,
        sheet: EditorSheet? = null,
        brush: BrushSettings = BrushSettings(),
        tool: EditorTool = EditorTool.BRUSH,
        proInvite: Boolean = false,
        draft: TextDraft? = null,
        ruler: Ruler? = null,
        symmetry: Boolean = false,
        project: Project = sampleProject(),
        selection: SelectionUi? = null,
        onion: OnionImages? = null,
        frameIndex: Int = SAMPLE_FRAME_INDEX,
        frameSelection: FrameSelection? = null,
        recording: VoiceRecording? = null,
        showMicSettings: Boolean = false,
        effects: EffectsPanel? = null,
        playback: PlaybackUi? = null,
        packOffer: PackOffer? = null,
        referenceImage: Bitmap? = null,
        referenceImport: ReferenceProgress? = null,
        tour: TourStep? = null,
        lesson: LessonUi? = null,
        thumbnails: TimelineThumbnails = TimelineThumbnails(),
    ) {
        AppTheme(darkTheme = darkTheme) {
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                Spacer(Modifier.height(statusBar))
                EditorScreen(
                    uiState = readyState(
                        project = project,
                        frameIndex = frameIndex,
                        tool = tool,
                        frame = frame,
                        // A lesson has no "Export" (spec editor, KB-18).
                        exportEnabled = lesson == null,
                        canUndo = canUndo,
                        canRedo = canRedo,
                        saveStatus = saveStatus,
                        brush = brush,
                        sheet = sheet,
                        draft = draft,
                        ruler = ruler,
                        symmetry = symmetry,
                    ).copy(
                        proUnlocked = false,
                        proInvite = proInvite,
                        selection = selection,
                        onion = onion,
                        frameSelection = frameSelection,
                        recording = recording,
                        micAccess = if (showMicSettings) MicAccess.BLOCKED else MicAccess.UNKNOWN,
                        showMicSettings = showMicSettings,
                        effects = effects,
                        playback = playback,
                        packOffer = packOffer,
                        referenceImage = referenceImage,
                        referenceImport = referenceImport,
                        tour = tour,
                        lesson = lesson,
                    ),
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onRetry = {},
                    onToolClick = {},
                    onFrameClick = {},
                    onStroke = { _, _ -> },
                    onComingSoon = {},
                    onExport = {},
                    // The gate asks for an ad, as once the placement is on: the pro brushes carry their locks.
                    proBrushUnlock = { _, _ -> ProBrushUnlock(adRequired = true, start = {}) },
                    // So does the one of layers 6 to 10: the "Layers" sheet shows the whole line of the design.
                    layerUnlock = { _, _ -> LayerUnlock(adRequired = true, start = {}) },
                    // And the one of the effect packs: the "Sound" sheet shows the packs locked (plan T-034).
                    soundPackUnlock = { _, _ -> SoundPackUnlock(adRequired = true, start = {}) },
                    thumbnails = thumbnails,
                )
            }
        }
    }

    /**
     * The drawing screen under the card of the rewarded dialog of layers 6 to 10. The dim is the design's (#000000,
     * 55 %); on a device the system dialog dims with its own (plan T-028, question 1).
     */
    @Composable
    private fun LayerLocked(darkTheme: Boolean, statusBar: Dp = 0.dp) {
        Box(Modifier.fillMaxSize()) {
            Screen(darkTheme = darkTheme, statusBar = statusBar)
            AppTheme(darkTheme = darkTheme) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = DESIGN_DIM)),
                    contentAlignment = Alignment.Center,
                ) {
                    RewardedAdDialogCard(
                        title = stringResource(R.string.editor_layer_unlock_title),
                        onWatch = {},
                        onNoThanks = {},
                    ) { LayerUnlockBody() }
                }
            }
        }
    }

    private companion object {
        /** The dim under the dialog of design/context/EditorScreen_layer-locked_light.md. */
        const val DESIGN_DIM = 0.55f

        /** Height of the status bar on the design images. */
        val DesignStatusBar = 28.dp

        /** The ball in the thumbnails of `timeline-multiselect`, in the dark theme or not. */
        val MultiselectBall = mapOf(false to 0xFF2F6FE0.toInt(), true to 0xFF6EA8FF.toInt())

        /** The layers of design/context/EditorScreen_layers_light.md. */
        val DesignLayers = sampleLayersProject()

        /** The brush of design/context/EditorScreen_tool-brush_light.md. */
        val DesignBrush = BrushSettings(kind = BrushKind.INK)

        /** The color chosen on design/context/EditorScreen_color-picker_light.md. */
        val DesignColor = BrushSettings(argb = 0xFF3E9BF5.toInt())

        /**
         * The text of design/context/EditorScreen_tool-text_light.md: its box is centered at (135.5, 100) dp of the
         * 288 x 512 dp canvas, (508, 375) pixels of the 1080 x 1920 canvas.
         */
        val DesignDraft = TextDraft("BOING!", 508f, 375f)

        /** The ruler of design/context/EditorScreen_ruler_light.md: where it starts on the 1080 x 1920 canvas. */
        val DesignRuler = Ruler.default(1080, 1920)

        /**
         * The ball and the selection box of design/context/EditorScreen_tool-select_light.md, in pixels of the
         * 1080 x 1920 canvas (3.75 px a dp of its 288 dp): the ball 60 dp across with a 4 dp line, its middle at
         * (144, 225) dp of the canvas; the box 84 dp, from (102, 183) dp.
         */
        val DesignBall = PointF(540f, 843.75f)
        const val DESIGN_BALL_RADIUS = 105f
        const val DESIGN_BALL_LINE = 15f
        const val DESIGN_INK = 0xFF1A1C22.toInt()
        const val DESIGN_GUIDE = 0xFFFF5A5F.toInt()

        /** The photo of design/context/EditorScreen_reference_light.md; the sky is read off the image (no number). */
        const val DESIGN_HILL = 0xFF5C854D.toInt()
        const val DESIGN_SUN = 0xFFFAD166.toInt()
        const val DESIGN_SKY = 0xFF8FB9E6.toInt()
        const val DESIGN_HORIZON = 0xFFE5EAD8.toInt()

        /**
         * "Onion previous" and "Onion next" of design/context/EditorScreen_onion-settings_light.md: the same ball, its
         * middle at (144, 276) and (144, 173) dp of the canvas.
         */
        const val DESIGN_ONION_BEFORE_Y = 1035f
        const val DESIGN_ONION_AFTER_Y = 648.75f

        /** "Ground stroke" of the same context: 242 x 3 dp from (23, 420) dp of the canvas. */
        val DesignGround = RectF(86.25f, 1575f, 993.75f, 1586.25f)

        /**
         * "Frame 24 ball" of design/context/EditorScreen_playing_light.md: 60 dp across with a 4 dp line, its middle
         * at (144, 390) dp of the canvas, on the ground.
         */
        val DesignPlayingBall = PointF(540f, 1462.5f)
        const val DESIGN_PLAYING_RADIUS = 105f

        /** The size playback draws a 1080p frame at (plan T-035). */
        const val PLAYING_WIDTH = 540
        const val PLAYING_HEIGHT = 960
        val DesignLasso = listOf(
            PointF(382.5f, 686.25f),
            PointF(697.5f, 686.25f),
            PointF(697.5f, 1001.25f),
            PointF(382.5f, 1001.25f),
        )

        /** When the image of the "Text" sheet is taken, the clock stopped. */
        const val TEXT_CLOCK_MILLIS = 1_000L
    }
}
