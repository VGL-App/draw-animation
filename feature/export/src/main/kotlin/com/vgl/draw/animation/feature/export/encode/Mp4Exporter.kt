package com.vgl.draw.animation.feature.export.encode

import android.graphics.Bitmap
import android.graphics.Canvas
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.render.RenderSize
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import com.vgl.draw.animation.feature.export.model.ExportedFiles
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Writes the MP4 file of a project, with its sounds. The other formats have [GifPngExporter]. */
interface Mp4Exporter {
    /**
     * Writes [project] as one MP4 file into [workDir], which must be new or empty. [onFrameDone] is called after each
     * frame with (done, total), on the encoding thread; nothing is reported while the sounds are decoded, before the
     * first frame. A sound that cannot be read is left out. Cancellation or an error deletes every file written by this
     * call, then rethrows: failures are [IOException], and [VideoSizeNotSupportedException] when the phone cannot
     * encode the chosen size.
     */
    suspend fun export(
        project: Project,
        options: ExportOptions,
        workDir: File,
        onFrameDone: (Int, Int) -> Unit,
    ): ExportedFiles
}

/** Reads the sound files of projects. */
interface SoundFiles {
    /** The file of [clip], or null when there is none. Throws [IOException] when reading fails. */
    suspend fun read(projectId: ProjectId, clip: SoundClip): ByteArray?
}

/** The exporter that uses the encoders of the phone. */
fun createMp4Exporter(
    renderer: FrameRenderer,
    watermark: WatermarkPainter,
    sounds: SoundFiles,
    logger: AppLogger,
): Mp4Exporter = DefaultMp4Exporter(
    renderer = renderer,
    watermark = watermark,
    sounds = sounds,
    writers = MediaCodecMp4Writer.Factory(logger),
    decoder = MediaCodecPcmDecoder(),
    encodeDispatcher = Dispatchers.Default,
    logger = logger,
)

/**
 * Decodes the sounds one after another into temporary files, then draws, converts and encodes frame by frame with one
 * reused bitmap. Only reads the project: it has no way to write one. Logs never hold the project's name or id, names of
 * sounds, paths or file contents.
 */
internal class DefaultMp4Exporter(
    private val renderer: FrameRenderer,
    private val watermark: WatermarkPainter,
    private val sounds: SoundFiles,
    private val writers: Mp4Writer.Factory,
    private val decoder: PcmDecoder,
    private val encodeDispatcher: CoroutineDispatcher,
    private val logger: AppLogger,
    private val convert: (IntArray, Yuv420Image) -> Unit = ::argbToYuv420,
) : Mp4Exporter {
    override suspend fun export(
        project: Project,
        options: ExportOptions,
        workDir: File,
        onFrameDone: (Int, Int) -> Unit,
    ): ExportedFiles {
        require(options.format == ExportFormat.MP4) { "Only MP4 is written by this exporter" }
        val size = RenderSize.forExport(project, options.resolution)
        val output = File(workDir, FILE_NAME)
        try {
            val (soundCount, bytes) = withContext(encodeDispatcher) {
                val temporary = mutableListOf<File>()
                try {
                    if (!workDir.isDirectory && !workDir.mkdirs()) throw IOException("Cannot create the work directory")
                    writers.requireSupported(size.width, size.height, project.frameRate.fps)
                    val timeline = ExportTimeline(project.frames.map { it.hold }, project.frameRate.fps)
                    val decoded = decodeSounds(project, timeline, workDir, temporary)
                    writeVideo(project, options.watermark, size, timeline, decoded, output, onFrameDone)
                    decoded.size to output.length()
                } finally {
                    temporary.forEach { it.delete() }
                }
            }
            logger.info(
                TAG,
                "Export finished: format=MP4, frames=${project.frames.size}, size=${size.width}x${size.height}, " +
                    "sounds=$soundCount, bytes=$bytes",
            )
            return ExportedFiles(listOf(output), bytes)
        } catch (e: Throwable) {
            // Out here, because a cancellation while the file is being completed shows only as withContext returns.
            // Everything is closed by now, so the file can be deleted.
            withContext(NonCancellable + encodeDispatcher) {
                output.delete()
                if (e is CancellationException) {
                    logger.info(TAG, "Export cancelled")
                } else {
                    // Not the error itself: its message may hold a path.
                    val reason = if (e is VideoSizeNotSupportedException) e else e.cause ?: e
                    logger.warn(TAG, "Export failed: ${reason.javaClass.simpleName}")
                }
            }
            throw e
        }
    }

    /** Decodes every sound that is heard; broken ones are left out. One at a time, so one decoder is open at most. */
    private suspend fun decodeSounds(
        project: Project,
        timeline: ExportTimeline,
        workDir: File,
        temporary: MutableList<File>,
    ): List<DecodedSound> = soundSchedule(project, timeline).mapIndexedNotNull { index, sound ->
        currentCoroutineContext().ensureActive()
        val source = File(workDir, "sound-$index.src").also { temporary += it }
        val target = File(workDir, "sound-$index.pcm").also { temporary += it }
        try {
            source.writeBytes(readSound(project.id, sound.clip))
            decoder.decode(source, target, sound.sampleCount)
            DecodedSound(target, sound.startSample)
        } catch (e: BrokenSoundException) {
            target.delete()
            logger.warn(TAG, "Sound left out: ${(e.cause ?: e).javaClass.simpleName}")
            null
        } finally {
            source.delete()
        }
    }

    private suspend fun readSound(projectId: ProjectId, clip: SoundClip): ByteArray = try {
        sounds.read(projectId, clip)
    } catch (e: IOException) {
        throw BrokenSoundException("Sound cannot be read", e)
    } catch (e: OutOfMemoryError) {
        throw BrokenSoundException("Sound too large", e)
    } ?: throw BrokenSoundException("Sound file missing")

    private suspend fun writeVideo(
        project: Project,
        withWatermark: Boolean,
        size: RenderSize,
        timeline: ExportTimeline,
        decoded: List<DecodedSound>,
        output: File,
        onFrameDone: (Int, Int) -> Unit,
    ) {
        val mixer = if (decoded.isEmpty()) null else SoundMixer(decoded, samplesAt(timeline.durationMicros))
        val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        try {
            val spec = Mp4Spec(size.width, size.height, project.frameRate.fps, withSound = mixer != null)
            writers.open(output, spec).use { writer ->
                val pixels = IntArray(size.width * size.height)
                val image = Yuv420Image(size.width, size.height)
                val block = ShortArray(SoundMixer.BLOCK_SAMPLES * CHANNELS)
                var unit = 0
                project.frames.forEachIndexed { index, frame ->
                    currentCoroutineContext().ensureActive()
                    renderer.renderInto(bitmap, project, index, includeBackground = true)
                    if (withWatermark) watermark.draw(Canvas(bitmap), size.width, size.height)
                    bitmap.getPixels(pixels, 0, size.width, 0, 0, size.width, size.height)
                    convert(pixels, image)
                    // A held frame is one image per frame unit: players expect a steady rate.
                    repeat(frame.hold) {
                        writer.addImage(timeline.unitStartMicros(unit), image)
                        unit++
                        if (mixer != null) addSoundUntil(timeline.unitStartMicros(unit), mixer, writer, block)
                    }
                    if (timeline.unitCount == 1) writer.addImage(timeline.durationMicros / 2, image)
                    onFrameDone(index + 1, project.frames.size)
                }
                writer.finish(timeline.durationMicros)
            }
        } finally {
            mixer?.close()
            bitmap.recycle()
        }
    }

    private suspend fun addSoundUntil(micros: Long, mixer: SoundMixer, writer: Mp4Writer, block: ShortArray) {
        while (microsAt(mixer.position) < micros) {
            val start = microsAt(mixer.position)
            val count = mixer.next(block)
            if (count == 0) return
            writer.addSound(start, block, count)
        }
    }

    private companion object {
        const val TAG = "Export"
        const val FILE_NAME = "animation.mp4"
    }
}
