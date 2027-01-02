package com.vgl.draw.animation.feature.editor.data

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal const val MICROS_PER_SECOND = 1_000_000L

/** How long the decoder may give nothing before the slow way takes over. */
private const val STUCK_NANOS = 5_000_000_000L

/**
 * For each of [total] beats of [fps], the one of [times] nearest to it, before or after; of two as near, the earlier.
 * [times] is sorted and not empty.
 */
internal fun nearestTimes(times: List<Long>, fps: Int, total: Int): List<Long> {
    var at = 0
    return List(total) { beat ->
        val target = beat * MICROS_PER_SECOND / fps
        while (at < times.lastIndex && times[at + 1] - target < target - times[at]) at++
        times[at]
    }
}

/**
 * Gives [onImage] the images of the beats 0 until [total], reading [frames] once. Returns how many were given: fewer
 * than [total] when the video ends early or reading fails ([onFailure] is told), for the slow way to go on from there.
 * What [onImage] throws is thrown on: a full device is no reason to try another way.
 */
internal suspend fun readBeats(
    frames: VideoFrames,
    fps: Int,
    total: Int,
    nanoTime: () -> Long,
    toJpeg: (VideoFrames) -> ByteArray,
    onFailure: (Throwable) -> Unit,
    onImage: suspend (index: Int, jpeg: ByteArray) -> Unit,
): Int {
    val wanted = attempt(onFailure) {
        val times = frames.times((total - 1) * MICROS_PER_SECOND / fps)
        if (times.isEmpty()) throw VideoNotRead("no frames")
        nearestTimes(times, fps, total)
    } ?: return 0
    var given = 0
    while (given < total) {
        // Started again for each image: the time taken by writing the one before does not count.
        val (time, jpeg) = attempt(onFailure) {
            val time = seek(frames, wanted[given], nanoTime) ?: return@attempt null
            // A frame that never comes is replaced by the next, but one frame far off must not become every image.
            if (time - wanted[given] > MICROS_PER_SECOND / fps) throw VideoNotRead("frame missing")
            time to toJpeg(frames)
        } ?: return given
        while (given < total && wanted[given] <= time + ROUNDING_MICROS) {
            currentCoroutineContext().ensureActive()
            onImage(given, jpeg)
            given++
        }
    }
    return given
}

/** Some decoders round the time of a frame. */
private const val ROUNDING_MICROS = 1_000L

/** Reads on to the first frame at [micros] or later, and gives its time; null at the end of the video. */
private suspend fun seek(frames: VideoFrames, micros: Long, nanoTime: () -> Long): Long? {
    var lastFrame = nanoTime()
    while (true) {
        currentCoroutineContext().ensureActive()
        when (val step = frames.read()) {
            VideoStep.End -> return null
            VideoStep.NotYet -> if (nanoTime() - lastFrame > STUCK_NANOS) throw VideoNotRead("decoder stuck")
            is VideoStep.Frame -> {
                if (step.timeMicros >= micros - ROUNDING_MICROS) return step.timeMicros
                lastFrame = nanoTime()
            }
        }
    }
}

/** [block], or null after telling [onFailure] about a file, decoder or memory error. Cancelling is no failure. */
private suspend fun <T> attempt(onFailure: (Throwable) -> Unit, block: suspend () -> T?): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: IOException) {
    onFailure(e)
    null
} catch (e: RuntimeException) {
    // A decoder throws many kinds: none is worth stopping the app.
    onFailure(e)
    null
} catch (e: OutOfMemoryError) {
    onFailure(e)
    null
}
