package com.vgl.draw.animation.feature.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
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
import com.vgl.draw.animation.feature.export.data.ExportRepository
import com.vgl.draw.animation.feature.export.data.ExportRunResult
import com.vgl.draw.animation.feature.export.data.ExportRunner
import com.vgl.draw.animation.feature.export.data.GallerySaveResult
import com.vgl.draw.animation.feature.export.data.GallerySaver
import com.vgl.draw.animation.feature.export.data.SavedExport
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import com.vgl.draw.animation.feature.export.model.ExportedFiles
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/** The id of [sampleProject]. */
val SAMPLE_PROJECT_ID = ProjectId("00000000-0000-0000-0000-000000000001")

/**
 * The project of the design: "Bouncing ball", 48 frames, 12 fps, 9:16 at 1080 x 1920, white background. [holds] gives
 * the hold of each frame instead of [frameCount] frames held once.
 */
fun sampleProject(
    frameCount: Int = 48,
    holds: List<Int> = List(frameCount) { 1 },
    aspectRatio: AspectRatio = AspectRatio.PORTRAIT_9_16,
    resolution: Resolution = Resolution.P1080,
    name: String = "Bouncing ball",
): Project = Project(
    id = SAMPLE_PROJECT_ID,
    kind = ProjectKind.Regular,
    name = name,
    aspectRatio = aspectRatio,
    resolution = resolution,
    frameRate = FrameRate.FPS_12,
    background = Background.Solid(BackgroundColor.WHITE),
    layers = listOf(Layer(LayerId("00000000-0000-0000-0002-000000000001"), "Layer 1", visible = true)),
    frames = holds.mapIndexed { index, hold ->
        Frame(FrameId("00000000-0000-0000-0001-%012d".format(index + 1)), hold)
    },
    sounds = emptyList(),
    camera = CameraSettings(),
    onionSkin = OnionSkinSettings(),
    reference = null,
    extraLayersUnlocked = false,
    createdAtMillis = 0L,
    updatedAtMillis = 0L,
)

/** The options the screen opens with for [project]: MP4, the project's resolution, watermark on. */
fun defaultOptions(project: Project = sampleProject()): ExportOptions =
    ExportOptions(format = ExportFormat.MP4, resolution = project.resolution, watermark = true)

/** The Export screen of the design: [sampleProject] with its defaults, extras locked. */
fun optionsState(
    project: Project = sampleProject(),
    preview: ImageBitmap? = null,
    options: ExportOptions = defaultOptions(project),
    extrasUnlocked: Boolean = false,
): ExportUiState.Options = ExportUiState.Options(project, preview, options, extrasUnlocked)

/** The first frame of the design: a blue ball over a line, on white, 288 x 512. */
fun ballPreview(): ImageBitmap {
    val bitmap = Bitmap.createBitmap(288, 512, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(ProjectBackgroundColors.WHITE)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = 0xFF1A1C22.toInt()
    canvas.drawRect(24f, 420f, 264f, 430f, paint)
    paint.color = ProjectBackgroundColors.BLUE
    canvas.drawCircle(146f, 384f, 34f, paint)
    return bitmap.asImageBitmap()
}

/**
 * [ExportRepository] in memory. [project] is the one saved project (null: none). [opens] and [previews] count the
 * reads, [previewFrames] says of which frames; a preview throws an [IOException] while [previewFails], or
 * [previewError]. With a [previewGate] a preview waits for it. Every frame has its own image; [image] is the first.
 */
class FakeExportRepository(var project: Project? = sampleProject()) : ExportRepository {
    var opens = 0
        private set
    var openGate: CompletableDeferred<Unit>? = null
    var previews = 0
        private set
    var previewFails = false
    var previewError: Throwable? = null
    var previewGate: CompletableDeferred<Unit>? = null
    val previewFrames = mutableListOf<Int>()
    private val images = mutableMapOf<Int, ImageBitmap>()
    val image: ImageBitmap get() = image(0)

    fun image(frameIndex: Int): ImageBitmap = images.getOrPut(frameIndex) { ballPreview() }

    override suspend fun open(id: ProjectId): Project? {
        opens++
        openGate?.await()
        return project?.takeIf { it.id == id }
    }

    override suspend fun preview(project: Project, frameIndex: Int): ImageBitmap {
        previews++
        previewFrames += frameIndex
        previewGate?.await()
        if (previewFails) throw IOException("unreadable cell")
        previewError?.let { throw it }
        return image(frameIndex)
    }
}

/**
 * [ExportRunner] whose runs wait until the test ends them. [discards] counts the calls. While [ignoresCancel] a
 * cancelled run still comes back with its result, as a real one that failed at that moment.
 */
class FakeExportRunner : ExportRunner {
    override val turn = Mutex()

    class Run(val project: Project, val options: ExportOptions, val frameDone: (Int, Int) -> Unit) {
        val result = CompletableDeferred<ExportRunResult>()
        var cancelled = false
    }

    val runs = mutableListOf<Run>()
    var discards = 0
        private set
    var ignoresCancel = false

    /** With it, [discard] waits for it before it counts. */
    var discardGate: CompletableDeferred<Unit>? = null

    override suspend fun run(
        project: Project,
        options: ExportOptions,
        onFrameDone: (done: Int, total: Int) -> Unit,
    ): ExportRunResult {
        val run = Run(project, options, onFrameDone)
        runs += run
        if (ignoresCancel) return withContext(NonCancellable) { run.result.await() }
        try {
            return run.result.await()
        } catch (e: CancellationException) {
            run.cancelled = true
            throw e
        }
    }

    override suspend fun discard() {
        discardGate?.await()
        discards++
    }
}

/** An export that made no file. */
val EMPTY_DONE = ExportRunResult.Done(ExportedFiles(emptyList(), 0L))

/**
 * [GallerySaver] whose saves wait until the test ends them. With a [cleanGate] a cancelled one waits for it, as a real
 * one that is still deleting.
 */
class FakeGallerySaver : GallerySaver {
    class Save(val project: Project, val options: ExportOptions, val files: ExportedFiles) {
        val result = CompletableDeferred<GallerySaveResult>()
        var cancelled = false
    }

    val saves = mutableListOf<Save>()
    var cleanGate: CompletableDeferred<Unit>? = null

    override suspend fun save(project: Project, options: ExportOptions, files: ExportedFiles): GallerySaveResult {
        val save = Save(project, options, files)
        saves += save
        try {
            return save.result.await()
        } catch (e: CancellationException) {
            save.cancelled = true
            withContext(NonCancellable) { cleanGate?.await() }
            throw e
        }
    }
}

/** The file of the design: "Movies/Frameloop/Bouncing ball.mp4", 2.4 MB. */
fun savedExport(
    count: Int = 1,
    path: String = "Movies/Frameloop/Bouncing ball.mp4",
    mimeType: String = "video/mp4",
): SavedExport =
    SavedExport(List(count) { Uri.parse("content://media/external/file/${it + 1}") }, mimeType, path, 2_400_000L)

/** Saved as on the design. */
fun doneState(
    base: ExportUiState.Options = optionsState(preview = ballPreview()),
    saved: SavedExport = savedExport(),
): ExportUiState.Done = ExportUiState.Done(base, saved)

/** Exporting as on the design: frame 29 of 48, about 5 s left. */
fun exportingState(
    base: ExportUiState.Options = optionsState(),
    framePreview: ImageBitmap? = null,
    framesDone: Int = 29,
    secondsLeft: Int? = 5,
): ExportUiState.Exporting =
    ExportUiState.Exporting(base, framePreview, framesDone, base.project.frames.size, secondsLeft)

/** Records every analytics event. */
class RecordingAnalytics : Analytics {
    private val recorded = mutableListOf<AnalyticsEvent>()

    val events: List<AnalyticsEvent> get() = synchronized(recorded) { recorded.toList() }

    override fun log(event: AnalyticsEvent) {
        synchronized(recorded) { recorded += event }
    }
}

/** Tag of the 300 dp wide frame inside [FakeMrec]. */
const val FAKE_MREC_FRAME_TAG = "fake_mrec_frame"

/**
 * A fixed ad with the structure of `AdSlot` for an MREC: a box as wide as it is given and [height] high, holding a
 * frame of 300 dp x [height]. At 0 dp it takes no space, as the real slot whose load failed; in a place narrower than
 * 300 dp it shows nothing, as the real slot.
 */
@Composable
fun FakeMrec(modifier: Modifier, height: Dp = 250.dp) {
    BoxWithConstraints(modifier) {
        if (maxWidth >= 300.dp) {
            Box(Modifier.height(height), contentAlignment = Alignment.TopStart) {
                Box(
                    Modifier
                        .size(300.dp, height)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .testTag(FAKE_MREC_FRAME_TAG),
                )
            }
        }
    }
}

/** Tag of the card inside [FakeNative]. */
const val FAKE_NATIVE_TAG = "fake_native"

/** An ad [height] high and as wide as it is given; at 0 dp it takes no space, as a placement switched off. */
@Composable
fun FakeNative(modifier: Modifier, height: Dp = 250.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .testTag(FAKE_NATIVE_TAG),
    )
}

/** [ExportStorageAccess] whose question waits for [answer], or with [answerAtOnce] is answered at once. */
internal class FakeStorageAccess : ExportStorageAccess {
    var isGranted = true
    var asks = 0
    var settings = 0
    var callbacks: ExportStorageCallbacks? = null

    /** Not null: refused at once, with this as whether it can ask again. */
    var answerAtOnce: Boolean? = null

    override fun granted() = isGranted

    override fun ask() {
        asks++
        answerAtOnce?.let { answer(granted = false, canAskAgain = it) }
    }

    override fun openSettings() {
        settings++
    }

    fun answer(granted: Boolean, canAskAgain: Boolean) {
        isGranted = granted
        callbacks!!.onAnswer(granted, canAskAgain)
    }
}
