package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.lessons.content.LessonFrame
import com.vgl.draw.animation.core.lessons.content.LessonLayer
import com.vgl.draw.animation.core.lessons.content.LessonPack
import com.vgl.draw.animation.core.lessons.content.LessonStep
import com.vgl.draw.animation.core.lessons.progress.LessonAttempt
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.model.EffectSource
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Layer
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.OnionSkinSettings
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.ProjectKind
import com.vgl.draw.animation.core.project.model.ReferenceLayer
import com.vgl.draw.animation.core.project.model.ReferenceType
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.model.SoundClipId
import com.vgl.draw.animation.core.project.model.SoundType
import com.vgl.draw.animation.core.project.model.canvasSize
import com.vgl.draw.animation.core.project.render.FrameBackground
import com.vgl.draw.animation.feature.editor.data.BASIC_EFFECTS_PACK
import com.vgl.draw.animation.feature.editor.data.BasicEffect
import com.vgl.draw.animation.feature.editor.data.EditorRepository
import com.vgl.draw.animation.feature.editor.data.EffectPack
import com.vgl.draw.animation.feature.editor.data.EffectSetFailure
import com.vgl.draw.animation.feature.editor.data.EffectSetResult
import com.vgl.draw.animation.feature.editor.data.FrameThumbnails
import com.vgl.draw.animation.feature.editor.data.MusicFile
import com.vgl.draw.animation.feature.editor.data.PlaybackFrames
import com.vgl.draw.animation.feature.editor.data.RecordedVoice
import com.vgl.draw.animation.feature.editor.data.ReferenceImport
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.data.SoundEffectLibrary
import com.vgl.draw.animation.feature.editor.data.SoundPlayer
import com.vgl.draw.animation.feature.editor.data.SoundSource
import com.vgl.draw.animation.feature.editor.data.VoiceRecorder
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.CellPatch
import com.vgl.draw.animation.feature.editor.drawing.FillAreaFinder
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.GapFill
import com.vgl.draw.animation.feature.editor.drawing.LayerCell
import com.vgl.draw.animation.feature.editor.drawing.OnionFrames
import com.vgl.draw.animation.feature.editor.drawing.OnionImages
import com.vgl.draw.animation.feature.editor.drawing.Ruler
import com.vgl.draw.animation.feature.editor.drawing.TextRasterizer
import com.vgl.draw.animation.feature.editor.drawing.TextSpec
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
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
    sounds: List<SoundClip> = emptyList(),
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
    sounds = sounds,
    camera = CameraSettings(),
    onionSkin = OnionSkinSettings(enabled = onionEnabled),
    reference = null,
    extraLayersUnlocked = false,
    createdAtMillis = 0L,
    updatedAtMillis = 0L,
)

/** Frame 12 of the design. */
const val SAMPLE_FRAME_INDEX = 11

/**
 * The project of the design `layers` (plan T-027): [sampleProject] with four layers, bottom to top "Background",
 * "Sketch" (hidden), "Shadow", "Ball", ids [sampleLayerId] 1 to 4. [extraLayers] adds visible layers "Layer 5" and on
 * above them; [extraLayersUnlocked] is whether layers 6 to 10 are open.
 */
fun sampleLayersProject(frames: Int = 48, extraLayers: Int = 0, extraLayersUnlocked: Boolean = false): Project {
    val names = listOf("Background", "Sketch", "Shadow", "Ball")
    val layers = names.mapIndexed { i, name -> Layer(sampleLayerId(i + 1), name, visible = name != "Sketch") } +
        (1..extraLayers).map { Layer(sampleLayerId(names.size + it), "Layer ${names.size + it}", visible = true) }
    return sampleProject(frameCount = frames).copy(layers = layers, extraLayersUnlocked = extraLayersUnlocked)
}

/** The lesson of [sampleLesson]. */
const val SAMPLE_LESSON_ID = "bouncing-ball"

/** The project of the lesson of the design; its name is set when the lesson starts (plan T-039, question 1). */
fun sampleLessonProject(layerCount: Int = 2, frameCount: Int = 48, step: Int = 0): Project = sampleProject(
    kind = ProjectKind.Lesson(SAMPLE_LESSON_ID, step),
    layerCount = layerCount,
    frameCount = frameCount,
).copy(name = "Lesson 1 · Bouncing ball")

/**
 * The lesson of the design (plan T-039): six steps, the third (index 2) "Squash on impact" on frame 12 and the bottom
 * layer, with a guide and a "Show me" of three images at 12 fps. Step 4 (index 3) is on the same frame and has
 * neither; the others are on frames 1, 6, 20 and 30, on layer 2 but for the first.
 */
fun sampleLesson(): LessonPack {
    fun step(title: String, frame: Int, layer: Int, guided: Boolean = true) =
        LessonStep(title, "Draw $title.", frame, layer, hasGuide = guided, demoFrameCount = if (guided) 3 else 0)
    return LessonPack(
        lessonId = SAMPLE_LESSON_ID,
        contentVersion = "1.0.0",
        aspectRatio = "9:16",
        resolution = "1080p",
        frameRate = 12,
        background = "white",
        layers = listOf(LessonLayer("Layer 1"), LessonLayer("Layer 2")),
        frames = List(48) { LessonFrame(hold = 1) },
        steps = listOf(
            step("The ball", frame = 0, layer = 0),
            step("The fall", frame = 5, layer = 1),
            LessonStep(
                title = "Squash on impact",
                instruction = "Draw the ball a little flatter where it hits the ground. " +
                    "Follow the red guide, then press Next.",
                frame = SAMPLE_FRAME_INDEX,
                layer = 0,
                hasGuide = true,
                demoFrameCount = 3,
            ),
            step("The ground", frame = SAMPLE_FRAME_INDEX, layer = 1, guided = false),
            step("The bounce", frame = 19, layer = 1),
            step("The rest", frame = 29, layer = 1),
        ),
        dir = File("unused"),
    )
}

/** The attempt at step [step] (from 0) of [sampleLesson] on [sampleLessonProject]. */
fun sampleAttempt(step: Int): LessonAttempt = LessonAttempt(
    contentVersion = "1.0.0",
    step = step,
    stepCount = 6,
    projectId = SAMPLE_PROJECT_ID.value,
    startedAtMillis = 0L,
)

/** Step 3 of [sampleLesson] as the screen shows it. */
fun sampleLessonUi(guide: Bitmap? = null): LessonUi {
    val step = sampleLesson().steps[2]
    return LessonUi(
        step = 2,
        stepCount = 6,
        title = step.title,
        instruction = step.instruction,
        frameIndex = step.frame,
        loaded = true,
        hasDemo = true,
        guide = guide,
    )
}

/**
 * Frame [frameIndex] of [project] with nothing drawn: every cell empty, at the size of the project's canvas.
 * [copyImage] copies a cell for saving; a test gives one that answers null, as a device without memory does.
 * [copyArea] copies the part of a cell a stroke changes, for undo; a test gives one that throws [OutOfMemoryError].
 * [findFillArea] finds the area of a fill; a test gives one that throws [OutOfMemoryError] too.
 */
fun sampleFrameContent(
    project: Project = sampleProject(),
    frameIndex: Int = SAMPLE_FRAME_INDEX,
    copyImage: (Bitmap) -> Bitmap? = FrameContent.copyForSaving,
    copyArea: (Bitmap, Rect) -> Bitmap = CellPatch.copyForUndo,
    findFillArea: FillAreaFinder = GapFill::area,
): FrameContent {
    val size = canvasSize(project.aspectRatio, project.resolution)
    return FrameContent(
        frameId = project.frames[frameIndex].id,
        width = size.width,
        height = size.height,
        background = FrameBackground.Solid(ProjectBackgroundColors.WHITE),
        layers = project.layers.map { LayerCell(it.id, it.visible, bitmap = null) },
        copyImage = copyImage,
        copyArea = copyArea,
        findFillArea = findFillArea,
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
    saveStatus: SaveStatus = SaveStatus.SAVED,
    brush: BrushSettings = BrushSettings(),
    pressureOn: Boolean = true,
    sheet: EditorSheet? = null,
    eraser: EraserSettings = EraserSettings(),
    eyedropper: Boolean = false,
    shape: ShapeSettings = ShapeSettings(),
    text: TextSettings = TextSettings(),
    draft: TextDraft? = null,
    ruler: Ruler? = null,
    symmetry: Boolean = false,
): EditorUiState.Ready = EditorUiState.Ready(
    ruler = ruler,
    symmetry = symmetry,
    shape = shape,
    text = text,
    draft = draft,
    project = project,
    frameIndex = frameIndex,
    tool = tool,
    frame = frame,
    exportEnabled = exportEnabled,
    canUndo = canUndo,
    canRedo = canRedo,
    saveStatus = saveStatus,
    brush = brush,
    pressureOn = pressureOn,
    sheet = sheet,
    eraser = eraser,
    eyedropper = eyedropper,
)

/**
 * [EditorRepository] in memory. [project] is the one saved project (null: none). [opens] counts the reads and
 * [rendered] lists the frames asked for, in order. A frame in [failFrames] throws an [IOException]. A frame held with
 * [hold] waits until [release], even when its caller was cancelled meanwhile: the frame then still comes back, late,
 * as a slow file read would.
 *
 * [editedGiven] is, for each frame index, the `edited` of its latest read. Between [holdPack] and [releasePack] every
 * [packEdited] and every [pack] waits. [firstStrokeDrawn] is the mark of the device; [markCalls] counts the tries to
 * write it, which fail while [markSucceeds] is false.
 *
 * Saving: [saves] lists the cells of every [saveCells] call, in order, as soon as it is called; [stored] holds the
 * cells of the calls that ended [SaveOutcome.SAVED]. [outcomes] is the queue of the outcomes to come; once it is empty
 * a call ends SAVED. After [holdSave] every call waits for a [releaseSave] of its own. That wait can be cancelled: a
 * call whose caller was cancelled stores nothing, and leaves the queue, so a later [releaseSave] does not release it.
 * [maxActiveSaves] is the most calls ever running at once. [thumbnailUpdates] counts [updateThumbnail]; [calls] lists
 * "save" and "thumbnail" in the order they were called. While [copyFails], the frames cannot copy a cell for saving.
 * While [packFails], [pack] and [packEdited] throw an [IOException], as when a PNG cannot be made; [pack] still
 * recycles its images. [packEditedCalls] counts the calls of [packEdited], as soon as they are made.
 *
 * The patches of the history: [packPatch] and [unpackPatch] are real PNG, made on the thread that calls. [patchPacks]
 * and [patchUnpacks] count the calls, as soon as they are made. Between [holdPatch] and [releasePatch] every call of
 * both waits, even when its caller was cancelled meanwhile, as an unpacking that cannot be stopped. While
 * [patchesUnreadable], [unpackPatch] answers null; while [patchPackFails], [packPatch] throws an [IOException]. While
 * [areaCopyFails], the frames throw [OutOfMemoryError] when they copy the part of a cell a stroke changes; while
 * [fillAreaFails], when they look for the area of a fill (plan T-024).
 *
 * The pressure switches (plan T-022): [stylusDefault] is "Stylus pressure" of the settings, [pressureOverrides] the
 * switches kept on the device. [pressureWrites] lists every [setBrushPressure] that worked, in order; while
 * [pressureWriteFails] it throws an [IOException] instead. [pressureWritesStarted] counts the calls as soon as they
 * are made. After [holdPressureWrite] every write waits for a [releasePressureWrite] of its own, oldest first.
 *
 * The pack of pro brushes (plan T-023): [unlockedAt] is the time kept on the device, [now] the wall clock a test
 * moves. [unlockWrites] lists every [setBrushPackUnlockedAt] that worked; while [failUnlockWrite] it throws an
 * [IOException] instead. [unlockWritesStarted] counts the calls as soon as they are made; between [holdUnlockWrite]
 * and [releaseUnlockWrite] every call waits, and a caller cancelled meanwhile writes nothing (plan T-067).
 */
class FakeEditorRepository(var project: Project? = sampleProject()) : EditorRepository {
    val stylusDefault = MutableStateFlow(true)
    val pressureOverrides = MutableStateFlow<Map<BrushKind, Boolean>>(emptyMap())
    var pressureWriteFails = false
    val pressureWrites = mutableListOf<Pair<BrushKind, Boolean>>()
    var pressureWritesStarted = 0
        private set
    private var holdingPressure = false
    private val pressureGates = ArrayDeque<CompletableDeferred<Unit>>()

    override val stylusPressureDefault: Flow<Boolean> = stylusDefault
    override val brushPressure: Flow<Map<BrushKind, Boolean>> = pressureOverrides

    override suspend fun setBrushPressure(kind: BrushKind, on: Boolean) {
        pressureWritesStarted++
        if (holdingPressure) CompletableDeferred<Unit>().also { pressureGates += it }.await()
        if (pressureWriteFails) throw IOException("cannot write")
        pressureWrites += kind to on
        pressureOverrides.value = pressureOverrides.value + (kind to on)
    }

    val unlockedAt = MutableStateFlow<Long?>(null)
    var now = 0L
    var failUnlockWrite = false
    val unlockWrites = mutableListOf<Long>()
    var unlockWritesStarted = 0
        private set
    private var unlockGate: CompletableDeferred<Unit>? = null

    override val brushPackUnlockedAt: Flow<Long?> = unlockedAt

    override suspend fun setBrushPackUnlockedAt(epochMillis: Long) {
        unlockWritesStarted++
        // A cancelled caller stops here, as a write to the device that is given up (plan T-067).
        unlockGate?.await()
        if (failUnlockWrite) throw IOException("cannot write")
        unlockWrites += epochMillis
        unlockedAt.value = epochMillis
    }

    /** From now on every [setBrushPackUnlockedAt] waits for [releaseUnlockWrite] (plan T-067). */
    fun holdUnlockWrite() {
        unlockGate = CompletableDeferred()
    }

    /** Lets every waiting [setBrushPackUnlockedAt] go on; the writes after it no longer wait. */
    fun releaseUnlockWrite() {
        unlockGate?.complete(Unit)
        unlockGate = null
    }

    /**
     * The effect packs (plan T-034), as the pro brushes: [packsUnlockedAt] is the time kept on the device,
     * [packUnlockWrites] every [setSoundPacksUnlockedAt] that worked; while [failPackUnlockWrite] it throws.
     */
    val packsUnlockedAt = MutableStateFlow<Long?>(null)
    var failPackUnlockWrite = false
    val packUnlockWrites = mutableListOf<Long>()

    override val soundPacksUnlockedAt: Flow<Long?> = packsUnlockedAt

    override suspend fun setSoundPacksUnlockedAt(epochMillis: Long) {
        if (failPackUnlockWrite) throw IOException("cannot write")
        packUnlockWrites += epochMillis
        packsUnlockedAt.value = epochMillis
    }

    override fun nowMillis(): Long = now

    fun holdPressureWrite() {
        holdingPressure = true
    }

    /** Lets the oldest waiting write go on; the writes after it still wait for their own release. */
    fun releasePressureWrite() {
        pressureGates.removeFirstOrNull()?.complete(Unit)
    }

    var opens = 0
        private set
    val rendered = mutableListOf<Int>()
    var failFrames: Set<Int> = emptySet()
    val editedGiven = mutableMapOf<Int, Map<LayerId, ByteArray>>()
    var firstStrokeDrawn = false

    /** The tour (plan T-038): seen unless a test says not, so it covers no other test. */
    var tourSeen = true
    var tourMarkFails = false

    /** While set, [markTourSeen] waits for it. */
    var tourMarkGate: CompletableDeferred<Unit>? = null
    var tourMarks = 0
        private set
    var markSucceeds = true
    var markCalls = 0
        private set
    val saves = mutableListOf<Map<FrameId, Map<LayerId, ByteArray>>>()
    val stored = mutableMapOf<FrameId, Map<LayerId, ByteArray>>()
    val outcomes = ArrayDeque<SaveOutcome>()
    var maxActiveSaves = 0
        private set
    var thumbnailUpdates = 0
        private set
    val calls = mutableListOf<String>()
    var copyFails = false
    var packFails = false
    var packEditedCalls = 0
        private set
    var areaCopyFails = false

    /** From this copy of a part of a cell on (counted from 1, every copy of every frame), the copies fail. */
    var areaCopyFailsFrom: Int? = null
    var areaCopies = 0
        private set

    /** A copy of the images of every [pack], in order: the cells as a save took them. */
    val packedImages = mutableListOf<Map<LayerId, Bitmap>>()
    var fillAreaFails = false
    var patchPackFails = false
    var patchPacks = 0
        private set
    var patchUnpacks = 0
        private set
    var patchesUnreadable = false
    private var patchGate: CompletableDeferred<Unit>? = null
    private val gates = mutableMapOf<Int, CompletableDeferred<Unit>>()
    private val contents = mutableMapOf<FrameId, FrameContent>()
    private var packGate: CompletableDeferred<Unit>? = null
    private var holdingSaves = false
    private val saveGates = ArrayDeque<CompletableDeferred<Unit>>()
    private var activeSaves = 0

    /**
     * Frame [frameIndex] of [project] in memory; the same object each time for the same frame, so tests compare by
     * identity and strokes stay. Kept by the id of the frame (plan T-030): a frame keeps its content when frames are
     * added or taken out before it.
     */
    fun contentOf(frameIndex: Int): FrameContent = contentFor(checkNotNull(project), frameIndex)

    private fun contentFor(project: Project, frameIndex: Int): FrameContent = contents.getOrPut(
        project.frames[frameIndex].id,
    ) {
        sampleFrameContent(
            project,
            frameIndex,
            copyImage = { if (copyFails) null else FrameContent.copyForSaving(it) },
            copyArea = { image, rect ->
                areaCopies++
                if (areaCopyFails) throw OutOfMemoryError("no memory in this test")
                if (areaCopyFailsFrom.let { it != null && areaCopies >= it }) {
                    throw OutOfMemoryError("no memory in this test")
                }
                CellPatch.copyForUndo(image, rect)
            },
            findFillArea = { pixels, width, height, x, y, spec ->
                if (fillAreaFails) throw OutOfMemoryError("no memory in this test")
                GapFill.area(pixels, width, height, x, y, spec)
            },
        )
    }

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

    /** From now on every [saveCells] waits for a [releaseSave] of its own. */
    fun holdSave() {
        holdingSaves = true
    }

    /** Lets the oldest waiting [saveCells] go on. The calls after it wait again only when [keepHolding]. */
    fun releaseSave(keepHolding: Boolean = false) {
        holdingSaves = keepHolding
        saveGates.removeFirstOrNull()?.complete(Unit)
    }

    /** From now on every [packPatch] and [unpackPatch] waits for [releasePatch]. */
    fun holdPatch() {
        patchGate = CompletableDeferred()
    }

    fun releasePatch() {
        val gate = patchGate
        patchGate = null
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
        return contentFor(project, frameIndex)
    }

    /**
     * How many PNG [packEdited] and [pack] made: each one is new bytes holding its number (plan T-030), so a test can
     * tell which packing a cell came from. [packedEdited] lists what every [packEdited] answered, in order.
     */
    var pngsMade = 0
        private set
    val packedEdited = mutableListOf<Map<LayerId, ByteArray>>()

    private fun newPng(): ByteArray = "png-${++pngsMade}".toByteArray()

    override suspend fun packEdited(frame: FrameContent): Map<LayerId, ByteArray> {
        packEditedCalls++
        val packed = frame.layers.filter { it.edited }.associate { it.layerId to newPng() }
        packGate?.await()
        if (packFails) throw IOException("PNG not made")
        packedEdited += packed
        return packed
    }

    override suspend fun pack(images: Map<LayerId, Bitmap>): Map<LayerId, ByteArray> {
        val packed = images.mapValues { newPng() }
        // What a save takes from the cells, kept for the tests that read it (plan T-062).
        packedImages += images.mapValues { (_, image) -> image.copy(Bitmap.Config.ARGB_8888, false) }
        images.values.forEach { it.recycle() }
        packGate?.await()
        if (packFails) throw IOException("PNG not made")
        return packed
    }

    override suspend fun saveCells(id: ProjectId, cells: Map<FrameId, Map<LayerId, ByteArray>>): SaveOutcome {
        saves += cells
        calls += "save"
        activeSaves++
        maxActiveSaves = maxOf(maxActiveSaves, activeSaves)
        try {
            if (holdingSaves) {
                val gate = CompletableDeferred<Unit>()
                saveGates += gate
                try {
                    gate.await()
                } finally {
                    saveGates.remove(gate)
                }
            }
            val outcome = outcomes.removeFirstOrNull() ?: SaveOutcome.SAVED
            if (outcome == SaveOutcome.SAVED) {
                cells.forEach { (frameId, layers) -> stored[frameId] = stored[frameId].orEmpty() + layers }
            }
            return outcome
        } finally {
            activeSaves--
        }
    }

    /** Every [saveLayers] call, in order; it ends with [saveLayersOutcome] (plan T-027). */
    val savedLayers = mutableListOf<List<Layer>>()
    var saveLayersOutcome = SaveOutcome.SAVED

    /** [saveLayers]'s `extraLayersUnlocked` of every call, in order (plan T-028). */
    val savedExtraUnlocked = mutableListOf<Boolean>()

    override suspend fun saveLayers(id: ProjectId, layers: List<Layer>, extraLayersUnlocked: Boolean): SaveOutcome {
        savedLayers += layers
        savedExtraUnlocked += extraLayersUnlocked
        calls += "layers"
        return saveLayersOutcome
    }

    /**
     * Every [saveFrames] call, in order, also in [calls] as "frames" (plan T-030). It ends with the first of
     * [saveFramesOutcomes], then [SaveOutcome.SAVED] once that queue is empty.
     */
    val savedFrames = mutableListOf<List<Frame>>()
    val saveFramesOutcomes = ArrayDeque<SaveOutcome>()

    override suspend fun saveFrames(id: ProjectId, frames: List<Frame>): SaveOutcome {
        savedFrames += frames
        calls += "frames"
        return saveFramesOutcomes.removeFirstOrNull() ?: SaveOutcome.SAVED
    }

    /**
     * The cells on the "disk" that [readCells] reads besides [stored] (plan T-030): set by a test, by frame and layer.
     * [readCellsCalls] lists the frames of every call, as soon as it is made; while [readCellsFails] it throws an
     * [IOException]. After [holdReadCells] every call waits for [releaseReadCells], even when its caller was cancelled.
     */
    val diskCells = mutableMapOf<FrameId, Map<LayerId, ByteArray>>()
    val readCellsCalls = mutableListOf<List<FrameId>>()
    var readCellsFails = false

    /** Thrown by [readCells] while set, after [readCellsFails]: an [OutOfMemoryError] for a range too large. */
    var readCellsError: Throwable? = null
    private var readCellsGate: CompletableDeferred<Unit>? = null

    fun holdReadCells() {
        readCellsGate = CompletableDeferred()
    }

    fun releaseReadCells() {
        val gate = readCellsGate
        readCellsGate = null
        gate?.complete(Unit)
    }

    override suspend fun readCells(
        project: Project,
        frameIds: List<FrameId>,
        edited: Map<FrameId, Map<LayerId, ByteArray>>,
    ): Map<FrameId, Map<LayerId, ByteArray>> {
        readCellsCalls += frameIds
        readCellsGate?.let { gate -> withContext(NonCancellable) { gate.await() } }
        if (readCellsFails) throw IOException("unreadable cells")
        readCellsError?.let { throw it }
        return frameIds.associateWith { frameId ->
            project.layers.mapNotNull { layer ->
                val bytes = edited[frameId]?.get(layer.id) ?: stored[frameId]?.get(layer.id)
                    ?: diskCells[frameId]?.get(layer.id)
                bytes?.let { layer.id to it }
            }.toMap()
        }.filterValues { it.isNotEmpty() }
    }

    /**
     * One [loadOnionSkin] call (plan T-029): the frames asked for, the `edited` given (frame to the layers in it), and
     * the frames given in memory.
     */
    data class OnionLoad(val frames: OnionFrames, val edited: Map<FrameId, Set<LayerId>>, val inMemory: Set<FrameId>)

    /**
     * Every [loadOnionSkin] call, in order, as soon as it is made; not in [rendered] nor [calls]. Each call answers a
     * new [OnionImages] made by [onionImages], kept in [onionAnswers] in the order of the calls; while [onionFails] is
     * set it throws that instead. After [holdOnion] each call waits for [releaseOnion] of its own number (from 0, in
     * [onionLoads]), even when its caller was cancelled meanwhile, as a read that cannot be stopped.
     */
    val onionLoads = mutableListOf<OnionLoad>()
    val onionAnswers = mutableListOf<OnionImages>()
    var onionImages: () -> OnionImages = { OnionImages(before = null, after = null) }
    var onionFails: Throwable? = null
    private var holdingOnion = false
    private val onionGates = mutableMapOf<Int, CompletableDeferred<Unit>>()

    fun holdOnion() {
        holdingOnion = true
    }

    fun releaseOnion(call: Int) {
        onionGates.getOrPut(call) { CompletableDeferred() }.complete(Unit)
    }

    override suspend fun loadOnionSkin(
        project: Project,
        frames: OnionFrames,
        edited: Map<FrameId, Map<LayerId, ByteArray>>,
        inMemory: Map<FrameId, FrameContent>,
    ): OnionImages {
        val call = onionLoads.size
        onionLoads += OnionLoad(frames, edited.mapValues { it.value.keys }, inMemory.keys)
        if (holdingOnion) {
            val gate = onionGates.getOrPut(call) { CompletableDeferred() }
            withContext(NonCancellable) { gate.await() }
        }
        onionFails?.let { throw it }
        return onionImages().also { onionAnswers += it }
    }

    /**
     * What one [openPlayback] was given: the layers of [edited] by frame, the frames of [inMemory] and the [frames] of
     * the project, in order (plan T-035).
     */
    data class PlaybackOpen(
        val edited: Map<FrameId, Set<LayerId>>,
        val inMemory: Set<FrameId>,
        val frames: List<FrameId>,
    )

    /**
     * Playback (plan T-035): every [openPlayback] is kept in [playbackOpens], as soon as it is called; after
     * [holdPlaybackOpen] each one waits for [releasePlaybackOpen] of its own number (from 0, in the order of the
     * calls), also when its caller was cancelled meanwhile, as a read that cannot be stopped. [playbackFails] makes it
     * throw. The frames are [PLAYBACK_SIZE] square; each draw lists its frame in [playbackDraws], takes
     * [playbackDrawMillis] of the test's clock and paints the image with [playbackColor] of its frame; a frame of
     * [playbackDrawFails] throws instead. [onPlaybackDraw] is told the image each draw starts drawing into, by its
     * `System.identityHashCode`, before it waits.
     */
    val playbackOpens = mutableListOf<PlaybackOpen>()
    val playbackDraws = mutableListOf<Int>()
    var onPlaybackDraw: (Int) -> Unit = {}
    var playbackDrawMillis = 0L
    var playbackFails: Throwable? = null
    var playbackDrawFails: Set<Int> = emptySet()
    private var holdingPlayback = false
    private val playbackGates = mutableMapOf<Int, CompletableDeferred<Unit>>()

    fun holdPlaybackOpen() {
        holdingPlayback = true
    }

    fun releasePlaybackOpen(call: Int) {
        playbackGates.getOrPut(call) { CompletableDeferred() }.complete(Unit)
    }

    override suspend fun openPlayback(
        project: Project,
        edited: Map<FrameId, Map<LayerId, ByteArray>>,
        inMemory: Map<FrameId, FrameContent>,
    ): PlaybackFrames {
        val call = playbackOpens.size
        playbackOpens += PlaybackOpen(edited.mapValues { it.value.keys }, inMemory.keys, project.frames.map { it.id })
        if (holdingPlayback) {
            val gate = playbackGates.getOrPut(call) { CompletableDeferred() }
            withContext(NonCancellable) { gate.await() }
        }
        playbackFails?.let { throw it }
        return object : PlaybackFrames {
            override val width: Int = PLAYBACK_SIZE
            override val height: Int = PLAYBACK_SIZE

            override suspend fun drawInto(target: Bitmap, frameIndex: Int) {
                playbackDraws += frameIndex
                onPlaybackDraw(System.identityHashCode(target))
                if (playbackDrawMillis > 0) delay(playbackDrawMillis)
                if (frameIndex in playbackDrawFails) throw IOException("unreadable frame")
                target.eraseColor(playbackColor(frameIndex))
            }
        }
    }

    /**
     * One drawing of a thumbnail (plan T-059): the frame, the visible layers in their order, the layers of `edited`, and
     * whether the frame was given in memory.
     */
    data class ThumbnailDraw(
        val frameId: FrameId,
        val visible: List<LayerId>,
        val edited: Set<LayerId>,
        val inMemory: Boolean,
    )

    /**
     * The thumbnails (plan T-059), apart from [calls] and [rendered]. [thumbnailOpens] counts the calls of
     * [openThumbnails], which throws [thumbnailOpenFails] while it is set. [thumbnailDraws] lists every drawing as soon
     * as it begins; it answers a small image in [thumbnailColor] of its number (from 0), or throws [thumbnailFails]
     * while that is set. After [holdThumbnails] each drawing waits for [releaseThumbnail] of its number or for
     * [releaseThumbnails], even when its caller was cancelled meanwhile, as a cell being decoded; what it throws is
     * read after that wait. [maxActiveThumbnails] is the most drawings ever running at once.
     */
    var thumbnailOpens = 0
        private set
    var thumbnailOpenFails: Throwable? = null
    val thumbnailDraws = mutableListOf<ThumbnailDraw>()
    var thumbnailFails: Throwable? = null
    var maxActiveThumbnails = 0
        private set
    private var activeThumbnails = 0
    private var holdingThumbnails = false
    private val thumbnailGates = mutableMapOf<Int, CompletableDeferred<Unit>>()

    fun holdThumbnails() {
        holdingThumbnails = true
    }

    fun releaseThumbnail(call: Int) {
        thumbnailGates.getOrPut(call) { CompletableDeferred() }.complete(Unit)
    }

    /** Lets every drawing go on; the ones after it no longer wait. */
    fun releaseThumbnails() {
        holdingThumbnails = false
        thumbnailGates.values.toList().forEach { it.complete(Unit) }
    }

    override suspend fun openThumbnails(project: Project): FrameThumbnails {
        thumbnailOpens++
        thumbnailOpenFails?.let { throw it }
        return object : FrameThumbnails {
            override suspend fun draw(
                frameId: FrameId,
                layers: List<Layer>,
                edited: Map<LayerId, ByteArray>,
                inMemory: FrameContent?,
            ): Bitmap {
                val call = thumbnailDraws.size
                val visible = layers.filter { it.visible }.map { it.id }
                thumbnailDraws += ThumbnailDraw(frameId, visible, edited.keys, inMemory != null)
                activeThumbnails++
                maxActiveThumbnails = maxOf(maxActiveThumbnails, activeThumbnails)
                try {
                    if (holdingThumbnails) {
                        val gate = thumbnailGates.getOrPut(call) { CompletableDeferred() }
                        withContext(NonCancellable) { gate.await() }
                    }
                    thumbnailFails?.let { throw it }
                } finally {
                    activeThumbnails--
                }
                return Bitmap.createBitmap(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT, Bitmap.Config.ARGB_8888)
                    .also { it.eraseColor(thumbnailColor(call)) }
            }
        }
    }

    /**
     * Every [saveOnionSkin] call, in order; not in [calls]. It ends with [saveOnionOutcome]; one that ends
     * [SaveOutcome.SAVED] keeps the settings in [project], as the next opening reads them.
     */
    val onionSaves = mutableListOf<OnionSkinSettings>()
    var saveOnionOutcome = SaveOutcome.SAVED

    override suspend fun saveOnionSkin(id: ProjectId, settings: OnionSkinSettings): SaveOutcome {
        onionSaves += settings
        if (saveOnionOutcome == SaveOutcome.SAVED) project = project?.copy(onionSkin = settings)
        return saveOnionOutcome
    }

    /**
     * The reference layer (plan T-036). [imports] lists the uri and the rate of every [importReference], as soon as it
     * is called. After [holdImport] each call tells [importProgress], then waits for [releaseImport] of its own number
     * (from 0); that wait can be cancelled: such a call is listed in [importsCancelled] and adds nothing. It ends with
     * [importResult]; an `Added` one keeps the layer in [project], as the next opening reads it. [removals] counts
     * [removeReference], which ends with [removeReferenceOutcome]; [referenceSaves] lists [saveReference].
     * [referenceReads] lists the images read; [referenceImageOf] makes them, and [holdReferenceImage] makes each wait
     * for [releaseReferenceImage] of its number, also when its caller was cancelled, as a read that cannot be stopped.
     */
    val imports = mutableListOf<Pair<String, Int>>()
    val importsCancelled = mutableListOf<Int>()
    var importProgress: Pair<Int, Int>? = null
    var importResult: ReferenceImport =
        ReferenceImport.Added(ReferenceLayer(ReferenceType.IMAGE, "jpg", frameCount = 1))
    private var holdingImport = false
    private val importGates = mutableMapOf<Int, CompletableDeferred<Unit>>()
    var removals = 0
        private set
    var removeReferenceOutcome = SaveOutcome.SAVED

    /** [removeReference] waits for it, and can be cancelled meanwhile: nothing is removed then. */
    var removeReferenceGate: CompletableDeferred<Unit>? = null
    val referenceSaves = mutableListOf<ReferenceLayer>()
    var saveReferenceOutcome = SaveOutcome.SAVED
    val referenceReads = mutableListOf<Int>()
    var referenceImageOf: (Int) -> Bitmap? = { Bitmap.createBitmap(1 + it, 1, Bitmap.Config.ARGB_8888) }
    private var holdingReferenceImage = false
    private val referenceImageGates = mutableMapOf<Int, CompletableDeferred<Unit>>()

    fun holdImport() {
        holdingImport = true
    }

    fun releaseImport(call: Int) {
        importGates.getOrPut(call) { CompletableDeferred() }.complete(Unit)
    }

    fun holdReferenceImage() {
        holdingReferenceImage = true
    }

    fun releaseReferenceImage(call: Int) {
        referenceImageGates.getOrPut(call) { CompletableDeferred() }.complete(Unit)
    }

    override suspend fun importReference(
        id: ProjectId,
        uri: String,
        fps: Int,
        onProgress: (done: Int, total: Int) -> Unit,
    ): ReferenceImport {
        val call = imports.size
        imports += uri to fps
        importProgress?.let { (done, total) -> onProgress(done, total) }
        if (holdingImport) {
            try {
                importGates.getOrPut(call) { CompletableDeferred() }.await()
            } catch (e: CancellationException) {
                importsCancelled += call
                throw e
            }
        }
        return importResult.also {
            if (it is ReferenceImport.Added) project = project?.copy(reference = it.reference)
        }
    }

    override suspend fun removeReference(id: ProjectId): SaveOutcome {
        removals++
        removeReferenceGate?.await()
        if (removeReferenceOutcome == SaveOutcome.SAVED) project = project?.copy(reference = null)
        return removeReferenceOutcome
    }

    override suspend fun saveReference(id: ProjectId, reference: ReferenceLayer): SaveOutcome {
        referenceSaves += reference
        if (saveReferenceOutcome == SaveOutcome.SAVED) project = project?.copy(reference = reference)
        return saveReferenceOutcome
    }

    override suspend fun referenceImage(id: ProjectId, reference: ReferenceLayer, index: Int): Bitmap? {
        val call = referenceReads.size
        referenceReads += index
        if (holdingReferenceImage) {
            val gate = referenceImageGates.getOrPut(call) { CompletableDeferred() }
            withContext(NonCancellable) { gate.await() }
        }
        return referenceImageOf(index)
    }

    /**
     * Every [saveFrameRate] call, in order; not in [calls]. It ends with [saveFrameRateOutcome]; one that ends
     * [SaveOutcome.SAVED] keeps the rate in [project], as the next opening reads it (plan T-031).
     */
    val frameRateSaves = mutableListOf<FrameRate>()
    var saveFrameRateOutcome = SaveOutcome.SAVED

    override suspend fun saveFrameRate(id: ProjectId, frameRate: FrameRate): SaveOutcome {
        frameRateSaves += frameRate
        if (saveFrameRateOutcome == SaveOutcome.SAVED) project = project?.copy(frameRate = frameRate)
        return saveFrameRateOutcome
    }

    /** Every [saveCamera] call, in order; not in [calls]. As [saveFrameRate], with [saveCameraOutcome] (plan T-037). */
    val cameraSaves = mutableListOf<CameraSettings>()
    var saveCameraOutcome = SaveOutcome.SAVED

    override suspend fun saveCamera(id: ProjectId, camera: CameraSettings): SaveOutcome {
        cameraSaves += camera
        if (saveCameraOutcome == SaveOutcome.SAVED) project = project?.copy(camera = camera)
        return saveCameraOutcome
    }

    /**
     * The lesson (plan T-039). [attempt] is the attempt being done, none until a test sets it; [lesson] what
     * [loadLesson] answers, after [lessonGate] when it is set, also when its caller was cancelled. [guides] and
     * [demos] list the images read (step, and step to image); [demoGate] holds the images of "Show me" the same way
     * and [demoMillis] makes each take that long. [demoReuse] has the bitmap each image was given to reuse.
     * [lessonSteps] lists every [setLessonStep] that was not refused, after [stepGate]; the first [stepFailures] of
     * them throw. With [attemptGone] it answers false and lists nothing. [lessonStepSaves] lists every [saveLessonStep].
     */
    val attempt = MutableStateFlow<LessonAttempt?>(null)
    var lesson: LessonPack? = sampleLesson()
    var lessonLoads = 0
        private set
    var lessonGate: CompletableDeferred<Unit>? = null
    val guides = mutableListOf<Int>()
    var guideGate: CompletableDeferred<Unit>? = null
    val demos = mutableListOf<Pair<Int, Int>>()
    val demoReuse = mutableListOf<Bitmap?>()
    var demoGate: CompletableDeferred<Unit>? = null
    var demoMillis = 0L
    var demoFails: Set<Int> = emptySet()
    val lessonSteps = mutableListOf<Int>()
    var stepGate: CompletableDeferred<Unit>? = null
    var stepFailures = 0
    var stepCalls = 0
        private set
    var attemptGone = false
    val lessonStepSaves = mutableListOf<Int>()
    var saveLessonStepOutcome = SaveOutcome.SAVED

    override fun lessonAttempt(project: Project): Flow<LessonAttempt?> = attempt

    override suspend fun loadLesson(lessonId: String, contentVersion: String): LessonPack? {
        lessonLoads++
        val answer = lesson
        lessonGate?.let { gate -> withContext(NonCancellable) { gate.await() } }
        return answer
    }

    override suspend fun guideImage(pack: LessonPack, step: Int): Bitmap? {
        guides += step
        guideGate?.let { gate -> withContext(NonCancellable) { gate.await() } }
        if (!pack.steps[step].hasGuide) return null
        return Bitmap.createBitmap(1 + step, 1, Bitmap.Config.ARGB_8888)
    }

    /** An image of "Show me" is [DEMO_WIDTH] wide, its color says which one ([demoColor]). */
    override suspend fun demoImage(pack: LessonPack, step: Int, index: Int, reuse: Bitmap?): Bitmap? {
        demos += step to index
        demoReuse += reuse
        demoGate?.let { gate -> withContext(NonCancellable) { gate.await() } }
        if (demoMillis > 0) delay(demoMillis)
        if (index in demoFails) return null
        val image = reuse ?: Bitmap.createBitmap(DEMO_WIDTH, 1, Bitmap.Config.ARGB_8888)
        return image.also { it.eraseColor(demoColor(index)) }
    }

    override suspend fun setLessonStep(lessonId: String, step: Int): Boolean {
        stepCalls++
        stepGate?.await()
        if (stepFailures > 0) {
            stepFailures--
            throw IOException("cannot write")
        }
        if (attemptGone) return false
        lessonSteps += step
        attempt.value = attempt.value?.copy(step = step)
        return true
    }

    override suspend fun saveLessonStep(id: ProjectId, step: Int): SaveOutcome {
        lessonStepSaves += step
        return saveLessonStepOutcome
    }

    /**
     * Every [addSound] call, in order, also in [calls] as "sound" (plan T-032). It ends with the first of
     * [addSoundOutcomes], then [SaveOutcome.SAVED] once that queue is empty; SAVED adds the clip to [project], as the
     * next opening reads it.
     */
    val addedSounds = mutableListOf<Pair<SoundClip, ByteArray>>()
    val addSoundOutcomes = ArrayDeque<SaveOutcome>()

    override suspend fun addSound(id: ProjectId, clip: SoundClip, bytes: ByteArray): SaveOutcome {
        addedSounds += clip to bytes
        calls += "sound"
        val outcome = addSoundOutcomes.removeFirstOrNull() ?: SaveOutcome.SAVED
        if (outcome == SaveOutcome.SAVED) project = project?.let { it.copy(sounds = it.sounds + clip) }
        return outcome
    }

    override suspend fun updateThumbnail(id: ProjectId) {
        thumbnailUpdates++
        calls += "thumbnail"
    }

    override suspend fun firstStrokeDrawn(): Boolean = firstStrokeDrawn

    override suspend fun tourSeen(): Boolean = tourSeen

    override suspend fun markTourSeen() {
        tourMarkGate?.await()
        if (tourMarkFails) throw IOException("cannot write")
        tourMarks++
        tourSeen = true
    }

    override suspend fun markFirstStrokeDrawn(): Boolean {
        markCalls++
        if (markSucceeds) firstStrokeDrawn = true
        return markSucceeds
    }

    override suspend fun packPatch(image: Bitmap): ByteArray {
        patchPacks++
        patchGate?.let { gate -> withContext(NonCancellable) { gate.await() } }
        if (patchPackFails) throw IOException("PNG not made")
        return ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }.toByteArray()
    }

    override suspend fun unpackPatch(bytes: ByteArray): Bitmap? {
        patchUnpacks++
        patchGate?.let { gate -> withContext(NonCancellable) { gate.await() } }
        if (patchesUnreadable) return null
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    companion object {
        private const val PNG_QUALITY = 100

        const val DEMO_WIDTH = 9
        const val THUMBNAIL_WIDTH = 9
        const val THUMBNAIL_HEIGHT = 16

        /** The color of the image the drawing of a thumbnail number [call] answers: no two alike for 200 drawings. */
        fun thumbnailColor(call: Int): Int = OPAQUE or 0xC00000 or ((call % 200 + 20) shl 8)

        fun demoColor(index: Int): Int = OPAQUE or ((index + 1) shl 8)

        /** The side of a frame of [openPlayback], in pixels. */
        const val PLAYBACK_SIZE = 4

        /** The color [openPlayback] paints frame [index] with: opaque, its blue holds the index plus one. */
        fun playbackColor(index: Int): Int = OPAQUE or (index + 1)

        private const val OPAQUE = 0xFF000000.toInt()
    }
}

/**
 * [SoundPlayer] by hand (plan T-035): [elapsedMillis] is [clock], the test's clock. Every call is kept in order in
 * [events] ("load", "play", "stopAll", "release"); [plays] has each [play] with the time of [clock] then. [load]
 * answers every clip but those of [unloadable]; between [holdLoad] and [releaseLoad] it waits.
 */
class FakeSoundPlayer(private val clock: () -> Long = { 0L }) : SoundPlayer {
    data class Play(val clipId: SoundClipId, val fromMillis: Long, val atMillis: Long)

    val plays = mutableListOf<Play>()
    val events = mutableListOf<String>()
    var unloadable: Set<SoundClipId> = emptySet()
    var loads = 0
        private set
    private var loadGate: CompletableDeferred<Unit>? = null

    fun holdLoad() {
        loadGate = CompletableDeferred()
    }

    fun releaseLoad() {
        val gate = loadGate
        loadGate = null
        gate?.complete(Unit)
    }

    override fun elapsedMillis(): Long = clock()

    override suspend fun load(projectId: ProjectId, clips: List<SoundClip>): Set<SoundClipId> {
        loads++
        events += "load"
        loadGate?.await()
        return clips.map { it.id }.toSet() - unloadable
    }

    override fun play(clipId: SoundClipId, fromMillis: Long) {
        events += "play"
        plays += Play(clipId, fromMillis, clock())
    }

    override fun stopAll() {
        events += "stopAll"
    }

    override fun release() {
        events += "release"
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

/**
 * A [TextRasterizer] without fonts: a text is a solid block in its color, as wide as 0.5 of its size for each
 * character of its longest line and as high as its size for each line, centered. [draws] counts the texts drawn.
 */
class FakeTextRasterizer : TextRasterizer {
    var draws = 0
        private set

    override fun bounds(spec: TextSpec, center: PointF): Rect {
        val lines = spec.text.split('\n')
        val halfWidth = lines.maxOf { it.length } * spec.sizePx * 0.5f / 2f
        val halfHeight = lines.size * spec.sizePx / 2f
        return Rect(
            (center.x - halfWidth).toInt(),
            (center.y - halfHeight).toInt(),
            (center.x + halfWidth).toInt(),
            (center.y + halfHeight).toInt(),
        )
    }

    override fun draw(canvas: Canvas, spec: TextSpec, center: PointF) {
        draws++
        canvas.drawRect(bounds(spec, center), Paint().apply { color = spec.argb })
    }
}

/** A music of the design: "Lofi beat.mp3", 4 s, from the start (design/context/EditorScreen_sound_light.md). */
fun sampleMusic(): SoundClip = SoundClip(
    id = SoundClipId("00000000-0000-0000-0003-000000000001"),
    type = SoundType.MUSIC,
    title = "Lofi beat.mp3",
    fileExtension = "mp3",
    startFrameId = null,
    durationMillis = 4_000L,
    effectSource = null,
)

/** A voice of the design: "Voice 1" from frame [startFrame] (from 1), [durationMillis] long. */
fun sampleVoice(startFrame: Int = 8, durationMillis: Long = 1_080L, n: Int = 1): SoundClip = SoundClip(
    id = SoundClipId("00000000-0000-0000-0003-%012d".format(100 + n)),
    type = SoundType.VOICE,
    title = "Voice $n",
    fileExtension = "m4a",
    startFrameId = sampleFrameId(startFrame),
    durationMillis = durationMillis,
    effectSource = null,
)

/** An effect of the design: "Boing" at frame 12. */
fun sampleEffect(): SoundClip = SoundClip(
    id = SoundClipId("00000000-0000-0000-0003-000000000201"),
    type = SoundType.EFFECT,
    title = "Boing",
    fileExtension = "m4a",
    startFrameId = sampleFrameId(12),
    durationMillis = 600L,
    effectSource = EffectSource(packId = "basic", soundId = "boing"),
)

/** The three sounds of the design `sound`, in their order. */
fun designSounds(): List<SoundClip> = listOf(sampleMusic(), sampleVoice(), sampleEffect())

/**
 * [SoundSource] in memory (plan T-032): [readMusic] answers [answer]; [reads] lists the uris read, in order.
 * After [hold] every read waits for [release]. The basic set of effects (plan T-033) is the one of [effects].
 */
class FakeSoundSource(
    var answer: MusicFile = MusicFile.Unreadable,
    val effects: FakeSoundEffectLibrary = FakeSoundEffectLibrary(),
) : SoundSource,
    SoundEffectLibrary by effects {
    val reads = mutableListOf<String>()
    private var gate: CompletableDeferred<Unit>? = null

    fun hold() {
        gate = CompletableDeferred()
    }

    fun release() {
        gate?.complete(Unit)
        gate = null
    }

    override suspend fun readMusic(uri: String): MusicFile {
        reads += uri
        gate?.await()
        return answer
    }
}

/**
 * [VoiceRecorder] in memory (plan T-032): [start] answers [startWorks]; [stop] answers [voice]. [starts], [stops] and
 * [cancels] count the calls; [recording] is whether one runs. [reachLimit] calls what [start] was given, as the
 * recorder does at 5 minutes.
 */
class FakeVoiceRecorder(
    var startWorks: Boolean = true,
    var voice: RecordedVoice? = RecordedVoice(byteArrayOf(4, 2), 1_500L),
) : VoiceRecorder {
    var starts = 0
    var stops = 0
    var cancels = 0
    var recording = false
        private set
    private var onLimit: (() -> Unit)? = null

    /** While set, [stop] waits for [releaseStop], as reading the file of a long recording does. */
    private var stopGate: CompletableDeferred<Unit>? = null

    fun holdStop() {
        stopGate = CompletableDeferred()
    }

    fun releaseStop() {
        stopGate?.complete(Unit)
        stopGate = null
    }

    override fun start(onLimit: () -> Unit): Boolean {
        starts++
        if (!startWorks) return false
        recording = true
        this.onLimit = onLimit
        return true
    }

    override suspend fun stop(): RecordedVoice? {
        stops++
        recording = false
        stopGate?.await()
        return voice
    }

    override fun cancel() {
        cancels++
        recording = false
    }

    fun reachLimit() {
        checkNotNull(onLimit) { "not recording" }.invoke()
    }
}

/**
 * [EditorSoundLaunchers] by hand (plan T-032): every call is counted; [micAllowed] is the permission of the device.
 * [pickerMissing] makes [pickMusic] report that no picker exists, as the real one does; [settingsMissing] the same
 * for [openAppSettings].
 */
class FakeSoundLaunchers(var micAllowed: Boolean = false) : EditorSoundLaunchers {
    var callbacks: EditorSoundCallbacks? = null
    var pickMusicCalls = 0
    var requestMicCalls = 0
    var openSettingsCalls = 0
    var pickerMissing = false
    var settingsMissing = false

    override fun pickMusic() {
        pickMusicCalls++
        if (pickerMissing) checkNotNull(callbacks).onUnavailable()
    }

    override fun requestMicPermission() {
        requestMicCalls++
    }

    override fun openAppSettings() {
        openSettingsCalls++
        if (settingsMissing) checkNotNull(callbacks).onSettingsUnavailable()
    }

    override fun hasMicPermission(): Boolean = micAllowed

    /** Whether the device has a microphone at all. */
    var microphone = true

    override fun hasMicrophone(): Boolean = microphone
}

/** Records every analytics event. */
class RecordingAnalytics : Analytics {
    private val recorded = mutableListOf<AnalyticsEvent>()

    val events: List<AnalyticsEvent> get() = synchronized(recorded) { recorded.toList() }

    override fun log(event: AnalyticsEvent) {
        synchronized(recorded) { recorded += event }
    }
}

/** The first three effects of the sample index of plan T-033 (src/test/resources/sounds/basic/v1/index.json). */
fun sampleBasicEffects(): List<BasicEffect> = listOf(
    BasicEffect("boing", "Boing", "m4a", 620L),
    BasicEffect("pop", "Pop", "m4a", 180L),
    BasicEffect("swoosh", "Swoosh", "m4a", 540L),
)

/**
 * [SoundEffectLibrary] in memory (plan T-033): [basicSet] answers the first of [answers], then [answer] once that queue
 * is empty, and counts its calls in [loads]; after [hold] it waits for [release]. [bytesOf] answers [bytes] of the id,
 * null when there are none.
 */
class FakeSoundEffectLibrary(var answer: EffectSetResult = EffectSetResult.Ready(sampleBasicEffects())) :
    SoundEffectLibrary {
    val answers = ArrayDeque<EffectSetResult>()
    val bytes = mutableMapOf<String, ByteArray>("boing" to byteArrayOf(7, 7), "pop" to byteArrayOf(8))
    var loads = 0
    private var gate: CompletableDeferred<Unit>? = null

    fun hold() {
        gate = CompletableDeferred()
    }

    fun release() {
        gate?.complete(Unit)
        gate = null
    }

    override suspend fun basicSet(): EffectSetResult {
        loads++
        val result = answers.removeFirstOrNull() ?: answer
        gate?.await()
        return result
    }

    private var bytesGate: CompletableDeferred<Unit>? = null

    /** From now on [bytesOf] waits for [releaseBytes], as a read of the file that takes time. */
    fun holdBytes() {
        bytesGate = CompletableDeferred()
    }

    fun releaseBytes() {
        bytesGate?.complete(Unit)
        bytesGate = null
    }

    override suspend fun bytesOf(effect: BasicEffect): ByteArray? {
        bytesGate?.await()
        return if (effect.packId == BASIC_EFFECTS_PACK) bytes[effect.id] else packBytes["${effect.packId}/${effect.id}"]
    }

    /**
     * The effect packs (plan T-034): [packSet] answers [packAnswers] of the pack and lists it in [packLoads];
     * [packsFailure] answers [packsProblem] and counts its calls in [packChecks]. [holdCheck] makes the next
     * [packsFailure] wait for the gate it returns, so each check waits for its own; [releaseCheck] opens them all.
     * [packBytes] are the files of the packs, by `<pack>/<id>`: the same id as in the basic set, other bytes.
     */
    val packAnswers = EffectPack.entries.associateWith<EffectPack, EffectSetResult> {
        EffectSetResult.Ready(samplePackEffects(it))
    }.toMutableMap()
    val packLoads = mutableListOf<EffectPack>()
    var packsProblem: EffectSetFailure? = null
    var packChecks = 0
    val packBytes = mutableMapOf<String, ByteArray>(
        "cartoon/boing" to byteArrayOf(1, 2, 3),
        "cartoon/honk" to byteArrayOf(4),
        "ambience/rain" to byteArrayOf(5, 6),
    )
    private val checkGates = ArrayDeque<CompletableDeferred<Unit>>()
    private val heldChecks = mutableListOf<CompletableDeferred<Unit>>()

    override suspend fun packSet(pack: EffectPack): EffectSetResult {
        packLoads += pack
        return packAnswers.getValue(pack)
    }

    override suspend fun packsFailure(): EffectSetFailure? {
        packChecks++
        val result = packsProblem
        checkGates.removeFirstOrNull()?.await()
        return result
    }

    fun holdCheck(): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also {
        checkGates += it
        heldChecks += it
    }

    fun releaseCheck() {
        heldChecks.forEach { it.complete(Unit) }
        heldChecks.clear()
    }
}

/** Two effects of [pack]: "Cartoon" has a "boing" of its own, as the basic set (plan T-034, section 3.1). */
fun samplePackEffects(pack: EffectPack): List<BasicEffect> = when (pack) {
    EffectPack.CARTOON -> listOf(
        BasicEffect("boing", "Big boing", "m4a", 800L, packId = "cartoon"),
        BasicEffect("honk", "Honk", "m4a", 400L, packId = "cartoon"),
    )
    EffectPack.AMBIENCE -> listOf(
        BasicEffect("rain", "Rain", "ogg", 9_000L, packId = "ambience"),
        BasicEffect("city", "City", "ogg", 8_000L, packId = "ambience"),
    )
}
