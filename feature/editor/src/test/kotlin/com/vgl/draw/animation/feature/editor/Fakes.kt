package com.vgl.draw.animation.feature.editor

import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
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
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.editor.data.EditorRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/** The id of [sampleProject]. */
val SAMPLE_PROJECT_ID = ProjectId("00000000-0000-0000-0000-000000000001")

/** A fixed frame id; [n] from 1. */
fun sampleFrameId(n: Int): FrameId = FrameId("00000000-0000-0000-0001-%012d".format(n))

/**
 * The project of the design: "Bouncing ball", 48 frames, one layer, 12 fps, white background. The tests stand on
 * frame 12 (index [SAMPLE_FRAME_INDEX]).
 */
fun sampleProject(
    aspectRatio: AspectRatio = AspectRatio.PORTRAIT_9_16,
    frameCount: Int = 48,
    kind: ProjectKind = ProjectKind.Regular,
    onionEnabled: Boolean = true,
    background: Background = Background.Solid(BackgroundColor.WHITE),
): Project = Project(
    id = SAMPLE_PROJECT_ID,
    kind = kind,
    name = "Bouncing ball",
    aspectRatio = aspectRatio,
    resolution = Resolution.P1080,
    frameRate = FrameRate.FPS_12,
    background = background,
    layers = listOf(Layer(LayerId("00000000-0000-0000-0002-000000000001"), "Layer 1", visible = true)),
    frames = (1..frameCount).map { Frame(sampleFrameId(it)) },
    sounds = emptyList(),
    camera = CameraSettings(),
    onionSkin = OnionSkinSettings(enabled = onionEnabled),
    reference = null,
    extraLayersUnlocked = false,
    createdAtMillis = 0L,
    updatedAtMillis = 0L,
)

/** Frame 12 of the design. */
const val SAMPLE_FRAME_INDEX = 11

/** The drawing screen of the design: [sampleProject] at frame 12 with the brush. */
fun readyState(
    project: Project = sampleProject(),
    frameIndex: Int = SAMPLE_FRAME_INDEX,
    tool: EditorTool = EditorTool.BRUSH,
    frameImage: ImageBitmap? = null,
    exportEnabled: Boolean = true,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
): EditorUiState.Ready = EditorUiState.Ready(
    project = project,
    frameIndex = frameIndex,
    tool = tool,
    frameImage = frameImage,
    exportEnabled = exportEnabled,
    canUndo = canUndo,
    canRedo = canRedo,
)

/**
 * [EditorRepository] in memory. [project] is the one saved project (null: none). [opens] counts the reads and
 * [rendered] lists the frames asked for, in order. A frame in [failFrames] throws an [IOException]. A frame held with
 * [hold] waits until [release], even when its caller was cancelled meanwhile: the image then still comes back, late,
 * as a slow file read would.
 */
class FakeEditorRepository(var project: Project? = sampleProject()) : EditorRepository {
    var opens = 0
        private set
    val rendered = mutableListOf<Int>()
    var failFrames: Set<Int> = emptySet()
    private val gates = mutableMapOf<Int, CompletableDeferred<Unit>>()
    private val images = mutableMapOf<Int, ImageBitmap>()

    /** The image of frame [frameIndex]; the same object each time, so tests compare by identity. */
    fun imageOf(frameIndex: Int): ImageBitmap = images.getOrPut(frameIndex) { ImageBitmap(4, 4) }

    fun hold(vararg frames: Int) {
        frames.forEach { gates[it] = CompletableDeferred() }
    }

    fun release(frameIndex: Int) {
        gates.remove(frameIndex)?.complete(Unit)
    }

    override suspend fun open(id: ProjectId): Project? {
        opens++
        return project?.takeIf { it.id == id }
    }

    override suspend fun frameImage(project: Project, frameIndex: Int): ImageBitmap {
        rendered += frameIndex
        gates[frameIndex]?.let { gate -> withContext(NonCancellable) { gate.await() } }
        if (frameIndex in failFrames) throw IOException("unreadable frame")
        return imageOf(frameIndex)
    }
}

/** Every flag on, except [off]; [finished]: each flag is a flow that completes after one value, as on staging. */
class FakeFeatureFlags(vararg off: FeatureFlag, private val finished: Boolean = false) : FeatureFlags {
    private val values: Map<FeatureFlag, MutableStateFlow<Boolean>> =
        FeatureFlag.entries.associateWith { MutableStateFlow(it !in off) }

    operator fun set(flag: FeatureFlag, enabled: Boolean) {
        values.getValue(flag).value = enabled
    }

    override fun enabled(flag: FeatureFlag): Flow<Boolean> =
        if (finished) flowOf(values.getValue(flag).value) else values.getValue(flag)
}

/** Records every analytics event. */
class RecordingAnalytics : Analytics {
    private val recorded = mutableListOf<AnalyticsEvent>()

    val events: List<AnalyticsEvent> get() = synchronized(recorded) { recorded.toList() }

    override fun log(event: AnalyticsEvent) {
        synchronized(recorded) { recorded += event }
    }
}
