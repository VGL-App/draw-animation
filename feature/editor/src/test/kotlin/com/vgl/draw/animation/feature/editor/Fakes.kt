package com.vgl.draw.animation.feature.editor

import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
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
import com.vgl.draw.animation.core.project.model.canvasSize
import com.vgl.draw.animation.core.project.render.FrameBackground
import com.vgl.draw.animation.feature.editor.data.EditorRepository
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.LayerCell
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

/** A fixed layer id; [n] from 1, bottom to top. */
fun sampleLayerId(n: Int): LayerId = LayerId("00000000-0000-0000-0002-%012d".format(n))

/**
 * The project of the design: "Bouncing ball", 48 frames, one layer, 12 fps, white background. The tests stand on
 * frame 12 (index [SAMPLE_FRAME_INDEX]). [layerCount] visible layers, bottom to top.
 */
fun sampleProject(
    aspectRatio: AspectRatio = AspectRatio.PORTRAIT_9_16,
    frameCount: Int = 48,
    kind: ProjectKind = ProjectKind.Regular,
    onionEnabled: Boolean = true,
    background: Background = Background.Solid(BackgroundColor.WHITE),
    layerCount: Int = 1,
): Project = Project(
    id = SAMPLE_PROJECT_ID,
    kind = kind,
    name = "Bouncing ball",
    aspectRatio = aspectRatio,
    resolution = Resolution.P1080,
    frameRate = FrameRate.FPS_12,
    background = background,
    layers = (1..layerCount).map { Layer(sampleLayerId(it), "Layer $it", visible = true) },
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

/** Frame [frameIndex] of [project] with nothing drawn: every cell empty, at the size of the project's canvas. */
fun sampleFrameContent(project: Project = sampleProject(), frameIndex: Int = SAMPLE_FRAME_INDEX): FrameContent {
    val size = canvasSize(project.aspectRatio, project.resolution)
    return FrameContent(
        frameId = project.frames[frameIndex].id,
        width = size.width,
        height = size.height,
        background = FrameBackground.Solid(ProjectBackgroundColors.WHITE),
        layers = project.layers.map { LayerCell(it.id, it.visible, bitmap = null) },
    )
}

/** The drawing screen of the design: [sampleProject] at frame 12 with the brush. */
fun readyState(
    project: Project = sampleProject(),
    frameIndex: Int = SAMPLE_FRAME_INDEX,
    tool: EditorTool = EditorTool.BRUSH,
    frame: FrameContent? = null,
    exportEnabled: Boolean = true,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
): EditorUiState.Ready = EditorUiState.Ready(
    project = project,
    frameIndex = frameIndex,
    tool = tool,
    frame = frame,
    exportEnabled = exportEnabled,
    canUndo = canUndo,
    canRedo = canRedo,
)

/**
 * [EditorRepository] in memory. [project] is the one saved project (null: none). [opens] counts the reads and
 * [rendered] lists the frames asked for, in order. A frame in [failFrames] throws an [IOException]. A frame held with
 * [hold] waits until [release], even when its caller was cancelled meanwhile: the frame then still comes back, late,
 * as a slow file read would.
 *
 * [editedGiven] is, for each frame index, the `edited` of its latest read. Between [holdPack] and [releasePack] every
 * [packEdited] waits. [firstStrokeDrawn] is the mark of the device; [markCalls] counts the tries to write it, which
 * fail while [markSucceeds] is false.
 */
class FakeEditorRepository(var project: Project? = sampleProject()) : EditorRepository {
    var opens = 0
        private set
    val rendered = mutableListOf<Int>()
    var failFrames: Set<Int> = emptySet()
    val editedGiven = mutableMapOf<Int, Map<LayerId, ByteArray>>()
    var firstStrokeDrawn = false
    var markSucceeds = true
    var markCalls = 0
        private set
    private val gates = mutableMapOf<Int, CompletableDeferred<Unit>>()
    private val contents = mutableMapOf<Int, FrameContent>()
    private var packGate: CompletableDeferred<Unit>? = null

    /** Frame [frameIndex] in memory; the same object each time, so tests compare by identity and strokes stay. */
    fun contentOf(frameIndex: Int): FrameContent =
        contents.getOrPut(frameIndex) { sampleFrameContent(checkNotNull(project), frameIndex) }

    fun hold(vararg frames: Int) {
        frames.forEach { gates[it] = CompletableDeferred() }
    }

    fun release(frameIndex: Int) {
        gates.remove(frameIndex)?.complete(Unit)
    }

    fun holdPack() {
        packGate = CompletableDeferred()
    }

    fun releasePack() {
        val gate = packGate
        packGate = null
        gate?.complete(Unit)
    }

    override suspend fun open(id: ProjectId): Project? {
        opens++
        return project?.takeIf { it.id == id }
    }

    override suspend fun loadFrame(project: Project, frameIndex: Int, edited: Map<LayerId, ByteArray>): FrameContent {
        rendered += frameIndex
        editedGiven[frameIndex] = edited
        gates[frameIndex]?.let { gate -> withContext(NonCancellable) { gate.await() } }
        if (frameIndex in failFrames) throw IOException("unreadable frame")
        return contentOf(frameIndex)
    }

    override suspend fun packEdited(frame: FrameContent): Map<LayerId, ByteArray> {
        val packed = frame.layers.filter { it.edited }.associate { it.layerId to ByteArray(1) }
        packGate?.await()
        return packed
    }

    override suspend fun firstStrokeDrawn(): Boolean = firstStrokeDrawn

    override suspend fun markFirstStrokeDrawn(): Boolean {
        markCalls++
        if (markSucceeds) firstStrokeDrawn = true
        return markSucceeds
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
