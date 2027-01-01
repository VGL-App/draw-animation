package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.FrameId
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The images of the thumbnails on the timeline (spec editor, KB-1; plan T-059): which frame is drawn next, and the
 * images kept. Only the frames the strip shows ([show]) are drawn, one at a time, in their order, by [draw]; null from
 * it means there is nothing to draw from now. At most [MAX_KEPT] images are kept, more only while more are shown.
 *
 * Every frame has a [Version], which goes up as soon as its pixels change ([changed], [changedAll]). An image is kept
 * with the version its drawing began with, so a change that comes while it is drawn leaves it out of date, however
 * long the drawing takes. An image out of date stays shown until the new one is there.
 *
 * Every function is called on the main thread, where [scope] runs too; only [draw] may leave it.
 */
internal class EditorThumbnails(
    private val scope: CoroutineScope,
    private val logger: AppLogger,
    private val draw: suspend (FrameId) -> Bitmap?,
) {
    /** How often frame [own] changed, and how often [all] of them did. */
    private data class Version(val all: Int, val own: Int)

    private class Kept(val image: Bitmap, val version: Version)

    private val mutableImages = MutableStateFlow<Map<FrameId, Bitmap>>(emptyMap())

    /** The images kept, by frame. Apart from the state of the screen: a new one only draws its thumbnail again. */
    val images: StateFlow<Map<FrameId, Bitmap>> = mutableImages.asStateFlow()

    /** The frames the strip shows, in its order. */
    private var shown: List<FrameId> = emptyList()

    /** The images kept, the one not seen for longest first. */
    private val kept = LinkedHashMap<FrameId, Kept>()
    private val ownChanges = mutableMapOf<FrameId, Int>()
    private var allChanges = 0

    /** The versions that could not be drawn: not tried again until the frame changes, or comes back into the strip. */
    private val failed = mutableMapOf<FrameId, Version>()

    /** The frames changed less than [SETTLE_MILLIS] ago. */
    private val settling = mutableMapOf<FrameId, Job>()
    private var paused = false

    /** The drawing of one frame after the other, and the frame it is at. */
    private var job: Job? = null
    private var drawing: FrameId? = null

    /**
     * Held for as long as anything is drawn: a drawing cancelled still ends the cell it decodes, so the next one waits
     * for it rather than doubling the memory. Not a wait for the job cancelled last: that one may itself have been
     * waiting for the one before, which still draws.
     */
    private val lock = Mutex()

    /** The strip shows the frames [ids] now. The drawing of a frame that left the strip stops. */
    fun show(ids: List<FrameId>) {
        val before = shown.toSet()
        ids.forEach { if (it !in before) failed.remove(it) }
        shown = ids
        ids.forEach { id -> kept.remove(id)?.let { kept[id] = it } }
        trim()
        publish()
        if (drawing.let { it != null && it !in ids }) stopDrawing()
        next()
    }

    /** The pixels of frame [id] changed: its image is drawn again once [SETTLE_MILLIS] pass without another change. */
    fun changed(id: FrameId) {
        ownChanges[id] = (ownChanges[id] ?: 0) + 1
        settling.remove(id)?.cancel()
        settling[id] = scope.launch {
            delay(SETTLE_MILLIS)
            settling.remove(id)
            next()
        }
    }

    /** What every frame shows changed (the layers): the images are drawn again at once. */
    fun changedAll() {
        allChanges++
        stopSettling()
        next()
    }

    /** While [on], no drawing starts; the one running ends. */
    fun pause(on: Boolean) {
        paused = on
        next()
    }

    /** Forgets everything: the project is opened again. */
    fun clear() {
        stopDrawing()
        stopSettling()
        shown = emptyList()
        kept.clear()
        ownChanges.clear()
        allChanges = 0
        failed.clear()
        paused = false
        publish()
    }

    /** Starts drawing unless it runs already, is paused, or every frame shown is up to date. */
    private fun next() {
        if (paused || job?.isActive == true || waiting() == null) return
        // Started only once it is in [job]: what it runs at once may come back here.
        val started = scope.launch(start = CoroutineStart.LAZY) {
            lock.withLock {
                while (!paused) {
                    val id = waiting() ?: break
                    drawing = id
                    drawOne(id)
                    drawing = null
                }
            }
        }
        job = started
        started.start()
    }

    /** The first frame shown whose image is missing or out of date, but for one that failed or is still changing. */
    private fun waiting(): FrameId? = shown.firstOrNull { id ->
        val version = versionOf(id)
        val image = kept[id]
        image?.version != version && failed[id] != version && (image == null || id !in settling)
    }

    private suspend fun drawOne(id: FrameId) {
        val version = versionOf(id)
        val image = try {
            draw(id)
        } catch (e: IOException) {
            notDrawn(e)
            null
        } catch (e: OutOfMemoryError) {
            notDrawn(e)
            null
        }
        // A drawing that could not be stopped may still come back after its frame left the strip.
        currentCoroutineContext().ensureActive()
        if (image == null) {
            failed[id] = version
            return
        }
        kept.remove(id)
        kept[id] = Kept(image, version)
        trim()
        publish()
    }

    /** The user is not told: the thumbnail keeps the paper, or its image before. Not the message: it may hold a path. */
    private suspend fun notDrawn(e: Throwable) {
        currentCoroutineContext().ensureActive()
        logger.warn(EditorViewModel.LOG_TAG, "Thumbnails: not drawn ${e.javaClass.simpleName}")
    }

    private fun versionOf(id: FrameId) = Version(allChanges, ownChanges[id] ?: 0)

    private fun stopDrawing() {
        job?.cancel()
        job = null
        drawing = null
    }

    private fun stopSettling() {
        settling.values.forEach { it.cancel() }
        settling.clear()
    }

    /** Lets go of the images over [MAX_KEPT] not seen for longest. Never recycled: Compose may still draw one. */
    private fun trim() {
        val over = kept.size - MAX_KEPT
        if (over <= 0) return
        val inStrip = shown.toSet()
        kept.keys.filter { it !in inStrip }.take(over).forEach { kept.remove(it) }
    }

    private fun publish() {
        mutableImages.value = kept.mapValues { it.value.image }
    }

    companion object {
        /** How long a frame has to stay as it is before its image is drawn again: quick strokes cost one drawing. */
        const val SETTLE_MILLIS = 300L

        /** The most images kept: 40 of 144 x 256 are 6 MB. */
        const val MAX_KEPT = 40
    }
}
