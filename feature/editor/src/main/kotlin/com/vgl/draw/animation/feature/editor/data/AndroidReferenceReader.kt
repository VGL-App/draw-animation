package com.vgl.draw.animation.feature.editor.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.vgl.draw.animation.core.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * The [ReferenceReader] of the device: a photo through [BitmapFactory], turned upright by its EXIF orientation; a video
 * in one pass through [VideoFrames] (plan T-069), and from where that fails through [MediaMetadataRetriever], which
 * turns its frames itself but may decode again from a key frame for each. Every image is brought down to the longest
 * side of a reference, on white where it is transparent.
 */
internal class AndroidReferenceReader(
    private val context: Context,
    private val logger: AppLogger,
    private val openVideo: (Uri) -> VideoFrames,
    private val nanoTime: () -> Long = System::nanoTime,
) : ReferenceReader {
    @Inject
    constructor(@ApplicationContext context: Context, logger: AppLogger) :
        this(context, logger, { AndroidVideoFrames.open(context, it) })

    override suspend fun read(
        uri: String,
        fps: Int,
        onImage: suspend (index: Int, total: Int, jpeg: ByteArray) -> Unit,
    ): ReferenceMedia? = withContext(Dispatchers.IO) {
        val source = Uri.parse(uri)
        val video = usable { context.contentResolver.getType(source) }.orEmpty().startsWith("video/")
        if (video) readVideo(source, fps, onImage) else readPhoto(source, onImage)
    }

    private suspend fun readPhoto(
        source: Uri,
        onImage: suspend (index: Int, total: Int, jpeg: ByteArray) -> Unit,
    ): ReferenceMedia? {
        val jpeg = usable { photo(source) } ?: return null
        currentCoroutineContext().ensureActive()
        onImage(0, 1, jpeg)
        return ReferenceMedia(video = false, imageCount = 1)
    }

    private fun photo(source: Uri): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(source).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val degreesAndMirror = open(source).use { exifTurn(it) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = referenceSample(bounds.outWidth, bounds.outHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = open(source).use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        return jpeg(decoded, PHOTO_MAX_SIDE, PHOTO_QUALITY, degreesAndMirror)
    }

    private suspend fun readVideo(
        source: Uri,
        fps: Int,
        onImage: suspend (index: Int, total: Int, jpeg: ByteArray) -> Unit,
    ): ReferenceMedia? {
        val retriever = MediaMetadataRetriever()
        try {
            val (total, side) = usable {
                retriever.setDataSource(context, source)
                val millis = retriever.number(MediaMetadataRetriever.METADATA_KEY_DURATION)
                val longest = max(
                    retriever.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH),
                    retriever.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT),
                )
                val side = if (longest > 0) longest.coerceAtMost(VIDEO_MAX_SIDE.toLong()).toInt() else VIDEO_MAX_SIDE
                (referenceImageCount(millis, fps) to side).takeIf { it.first > 0 }
            } ?: return null
            var last: ByteArray? = null
            val given = readInOrder(source, fps, total) { index, jpeg ->
                onImage(index, total, jpeg)
                last = jpeg
            }
            for (index in given until total) {
                currentCoroutineContext().ensureActive()
                val frame = usable { retriever.frameAt(index * MICROS_PER_SECOND / fps, side) }
                // Some devices give no frame at the very end, or for one broken frame: the one before stays.
                val jpeg = frame?.let { usable { jpeg(it, VIDEO_MAX_SIDE, VIDEO_QUALITY, Turn.NONE) } } ?: last
                if (jpeg == null) {
                    logger.warn(TAG, "Reference not usable (no first frame)")
                    return null
                }
                onImage(index, total, jpeg)
                last = jpeg
            }
            return ReferenceMedia(video = true, imageCount = total)
        } finally {
            close(retriever::release)
        }
    }

    /** Gives the images it can, from the first on, and returns how many; 0 when the video cannot be read this way. */
    private suspend fun readInOrder(
        source: Uri,
        fps: Int,
        total: Int,
        onImage: suspend (index: Int, jpeg: ByteArray) -> Unit,
    ): Int {
        val frames = try {
            openVideo(source)
        } catch (e: IOException) {
            notInOrder(e)
        } catch (e: RuntimeException) {
            notInOrder(e)
        } catch (e: OutOfMemoryError) {
            notInOrder(e)
        } ?: return 0
        try {
            val given = readBeats(
                frames = frames,
                fps = fps,
                total = total,
                nanoTime = nanoTime,
                toJpeg = { jpeg(it.image(VIDEO_MAX_SIDE), VIDEO_MAX_SIDE, VIDEO_QUALITY, Turn(it.degrees, false)) },
                onFailure = { notInOrder(it) },
                onImage = onImage,
            )
            logger.info(TAG, "Reference decoder: $given of $total images")
            return given
        } finally {
            close(frames::close)
        }
    }

    /** From API 29 `release()` may throw: it changes nothing of what was read, and hides no cancellation. */
    private fun close(release: () -> Unit) {
        try {
            release()
        } catch (e: IOException) {
            logger.warn(TAG, "Reference video not closed (${e.javaClass.simpleName})")
        } catch (e: RuntimeException) {
            logger.warn(TAG, "Reference video not closed (${e.javaClass.simpleName})")
        }
    }

    /** The frame shown at [micros], not the key frame before it; brought down in the decoder where it can be. */
    private fun MediaMetadataRetriever.frameAt(micros: Long, side: Int): Bitmap? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            getScaledFrameAtTime(micros, MediaMetadataRetriever.OPTION_CLOSEST, side, side)
        } else {
            getFrameAtTime(micros, MediaMetadataRetriever.OPTION_CLOSEST)
        }

    private fun MediaMetadataRetriever.number(key: Int): Long = extractMetadata(key)?.toLongOrNull() ?: 0L

    private fun open(uri: Uri): InputStream =
        context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException("no stream")

    /** [source] turned by [turn], its long side at most [maxSide], as JPEG; [source] is recycled. */
    private fun jpeg(source: Bitmap, maxSide: Int, quality: Int, turn: Turn): ByteArray = try {
        val matrix = Matrix()
        if (turn.mirror) matrix.postScale(-1f, 1f)
        matrix.postRotate(turn.degrees.toFloat())
        val box = RectF(0f, 0f, source.width.toFloat(), source.height.toFloat()).also { matrix.mapRect(it) }
        matrix.postTranslate(-box.left, -box.top)
        val scale = (maxSide / max(box.width(), box.height())).coerceAtMost(1f)
        matrix.postScale(scale, scale)
        val target = Bitmap.createBitmap(
            (box.width() * scale).roundToInt().coerceAtLeast(1),
            (box.height() * scale).roundToInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        try {
            Canvas(target).apply {
                drawColor(Color.WHITE)
                drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
            }
            ByteArrayOutputStream().also { target.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
        } finally {
            target.recycle()
        }
    } finally {
        source.recycle()
    }

    private fun exifTurn(input: InputStream): Turn = try {
        val exif = ExifInterface(input)
        turnOf(exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL))
    } catch (e: IOException) {
        logger.warn(TAG, "Reference EXIF not readable (${e.javaClass.simpleName})")
        Turn.NONE
    }

    /** [read], or null with a warning when the file, its provider, the decoder or the memory fails. */
    private inline fun <T> usable(read: () -> T?): T? = try {
        read()
    } catch (e: IOException) {
        notUsable(e)
    } catch (e: RuntimeException) {
        // The retriever and a provider throw many kinds: none is worth stopping the app.
        notUsable(e)
    } catch (e: OutOfMemoryError) {
        notUsable(e)
    }

    /** The slow way goes on: only the speed is lost. */
    private fun notInOrder(e: Throwable): Nothing? {
        val reason = (e as? VideoNotRead)?.reason ?: e.javaClass.simpleName
        logger.warn(TAG, "Reference decoder: stopped ($reason)")
        return null
    }

    private fun notUsable(e: Throwable): Nothing? {
        logger.warn(TAG, "Reference not usable (${e.javaClass.simpleName})")
        return null
    }

    private companion object {
        const val TAG = "Editor"
        const val PHOTO_QUALITY = 90
        const val VIDEO_QUALITY = 80
    }
}

/** The reader with the decoders of the phone, for the tests on a device. */
fun createReferenceReader(context: Context, logger: AppLogger): ReferenceReader =
    AndroidReferenceReader(context, logger)

/** How to turn a photo upright: mirrored first (left to right), then turned clockwise. */
internal data class Turn(val degrees: Int, val mirror: Boolean) {
    companion object {
        val NONE = Turn(0, false)
    }
}

/** The eight EXIF orientations; any other value keeps the photo as it is. */
internal fun turnOf(orientation: Int): Turn = when (orientation) {
    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Turn(0, true)
    ExifInterface.ORIENTATION_ROTATE_180 -> Turn(180, false)
    ExifInterface.ORIENTATION_FLIP_VERTICAL -> Turn(180, true)
    ExifInterface.ORIENTATION_TRANSPOSE -> Turn(270, true)
    ExifInterface.ORIENTATION_ROTATE_90 -> Turn(90, false)
    ExifInterface.ORIENTATION_TRANSVERSE -> Turn(90, true)
    ExifInterface.ORIENTATION_ROTATE_270 -> Turn(270, false)
    else -> Turn.NONE
}

/** The longest side of a photo, and of an image of a video, kept in the project (plan T-036, section 3.1). */
internal const val PHOTO_MAX_SIDE = 1920
internal const val VIDEO_MAX_SIDE = 1280

/** The largest power of two that leaves the long side at least [PHOTO_MAX_SIDE]: less than twice it is decoded. */
internal fun referenceSample(width: Int, height: Int): Int {
    var sample = 1
    while (max(width, height) / (sample * 2) >= PHOTO_MAX_SIDE) sample *= 2
    return sample
}

/** How many images a video [millis] long gives: one a beat begun, over its first ten seconds; 0 without a duration. */
internal fun referenceImageCount(millis: Long, fps: Int): Int {
    if (millis <= 0) return 0
    val kept = millis.coerceAtMost(ReferenceStore.MAX_VIDEO_SECONDS * MILLIS_PER_SECOND)
    return ((kept * fps + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).toInt()
}

private const val MILLIS_PER_SECOND = 1_000L
