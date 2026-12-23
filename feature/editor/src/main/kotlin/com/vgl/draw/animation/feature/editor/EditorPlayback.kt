package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.editor.data.PlaybackFrames
import com.vgl.draw.animation.feature.editor.data.SoundPlayer
import com.vgl.draw.animation.feature.editor.drawing.PlaybackSounds
import com.vgl.draw.animation.feature.editor.drawing.PlaybackTimeline
import com.vgl.draw.animation.feature.editor.drawing.SoundCue
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One playback of [project] from frame [start] (spec editor, KB-10; plan T-035), run on the main thread by the view
 * model, which owns the sounds and stops it by cancelling [run].
 *
 * The first frame is drawn while the sounds load; the clock ([SoundPlayer.elapsedMillis]) starts once both are ready,
 * so the first beat and the first sound start together. From then on the frame shown is the one the clock says
 * ([PlaybackTimeline.position]): a frame not drawn in time is shown late, within its beat, or skipped, and the frames
 * never drift from the sounds. Up to [AHEAD] frames are drawn ahead on [PlaybackFrames.drawInto] (off the main
 * thread), into a few images used again and again: an image goes back to the pool once three newer ones were shown, so
 * the screen never draws one being drawn into.
 *
 * The sounds: at the start, the ones heard there; at each tick, the ones that began since the tick before; at each
 * wrap to the first frame, all stop and the ones of the start play again. "Loop" off ends playback after the last
 * frame of the pass it was turned off in, and calls [onEnd] with the last frame.
 *
 * [due] counts the frames that were due, [onTime] those shown on their beat: the log of a stop gives both, to measure
 * the 95 % of the spec on a device (KB-10, question 10).
 */
internal class EditorPlayback(
    private val project: Project,
    private val start: Int,
    private val player: SoundPlayer,
    private val logger: AppLogger,
    loop: Boolean,
    private val onFrame: (index: Int, image: Bitmap) -> Unit,
    private val onEnd: (index: Int) -> Unit,
    private val onFailed: () -> Unit,
) {
    private val timeline = PlaybackTimeline(project.frames, project.frameRate)

    /** The pass in which "Loop" was off, the last pass that plays; null while "Loop" is on. */
    private var lastPass: Long? = if (loop) null else 0L

    /** When the clock started, null until then. */
    private var begin: Long? = null

    var due = 0L
        private set
    var onTime = 0L
        private set

    /** "Loop" turned on or off while it plays: off, the pass playing now is the last. */
    fun loopChanged(on: Boolean) {
        lastPass = if (on) null else begin?.let { timeline.position(start, player.elapsedMillis() - it).pass } ?: 0L
    }

    /** Opens the frames through [open], then plays until cancelled, ended or failed. */
    suspend fun run(open: suspend () -> PlaybackFrames) {
        try {
            val frames = open()
            // Stopped while the frames were opened: nothing of this playback shows.
            currentCoroutineContext().ensureActive()
            play(frames)
        } catch (e: IOException) {
            failed(e)
        } catch (e: OutOfMemoryError) {
            failed(e)
        }
    }

    private fun failed(e: Throwable) {
        logger.warn(EditorViewModel.LOG_TAG, "Play: failed ${e.javaClass.simpleName}")
        onFailed()
    }

    private suspend fun play(frames: PlaybackFrames) = coroutineScope {
        val pool = ArrayDeque<Bitmap>()
        val ready = HashMap<Long, Bitmap>()
        val wanted = MutableStateFlow(0L)
        val drawn = MutableStateFlow(0L)
        fun take(): Bitmap =
            pool.removeFirstOrNull() ?: Bitmap.createBitmap(frames.width, frames.height, Bitmap.Config.ARGB_8888)

        val first = take()
        val loading = async { player.load(project.id, project.sounds) }
        frames.drawInto(first, start)
        loading.await()
        currentCoroutineContext().ensureActive()

        val drawing = launch {
            var next = 1L
            while (true) {
                wanted.first { next <= it + AHEAD }
                next = maxOf(next, wanted.value)
                val image = take()
                frames.drawInto(image, timeline.indexOf(start, next))
                ready[next] = image
                drawn.value = next
                next++
            }
        }

        // The images shown last, newest last: one goes back to the pool once [KEPT_SHOWN] newer ones were shown, so a
        // late frame shown a few milliseconds after another never lets the screen draw an image being drawn into.
        val shown = ArrayDeque<Bitmap>()
        fun show(sequence: Long, image: Bitmap) {
            shown.addLast(image)
            if (shown.size > KEPT_SHOWN) pool.addLast(shown.removeFirst())
            onFrame(timeline.indexOf(start, sequence), image)
        }

        val clock = player.elapsedMillis()
        begin = clock
        show(0L, first)
        due = 1
        onTime = 1
        var sequence = 0L
        var displayed = 0L
        var pass = 0L
        var at = timeline.startMillis(start)
        playAll(PlaybackSounds.heardAt(project.sounds, project.frames, project.frameRate, at))
        while (true) {
            val position = timeline.position(start, player.elapsedMillis() - clock)
            val last = lastPass
            if (last != null && position.pass > last) {
                drawing.cancel()
                onEnd(timeline.size - 1)
                return@coroutineScope
            }
            playAll(
                if (position.pass != pass) {
                    player.stopAll()
                    PlaybackSounds.heardAt(project.sounds, project.frames, project.frameRate, position.atMillis)
                } else {
                    PlaybackSounds.begunBetween(
                        project.sounds,
                        project.frames,
                        project.frameRate,
                        at,
                        position.atMillis,
                    )
                },
            )
            pass = position.pass
            at = position.atMillis
            val now = timeline.sequence(start, position)
            if (now != sequence) {
                due += now - sequence
                sequence = now
                wanted.value = now
                val onBeat = ready.remove(now)
                if (onBeat != null) {
                    show(now, onBeat)
                    displayed = now
                    onTime++
                } else {
                    // Late: the newest frame drawn since the one shown, so the picture moves on even when every
                    // frame takes longer than its beat.
                    ready.keys.filter { it in (displayed + 1) until now }.maxOrNull()?.let { newest ->
                        show(newest, checkNotNull(ready.remove(newest)))
                        displayed = newest
                    }
                }
                ready.keys.filter { it < now }.forEach { pool.addLast(checkNotNull(ready.remove(it))) }
            }
            if (displayed != sequence) {
                // Late: shown as soon as it is drawn, unless the next frame is due first.
                val target = sequence
                val image = withTimeoutOrNull(position.untilChangeMillis) {
                    drawn.first { ready.containsKey(target) }
                    ready.remove(target)
                }
                if (image != null) {
                    show(target, image)
                    displayed = target
                }
            } else {
                delay(position.untilChangeMillis)
            }
        }
    }

    private fun playAll(cues: List<SoundCue>) {
        cues.forEach { player.play(it.clipId, it.fromMillis) }
    }

    private companion object {
        /** How many frames are drawn ahead of the one shown. */
        const val AHEAD = 3

        /** How many images shown last are kept out of the pool: the one on screen and three before it. */
        const val KEPT_SHOWN = 4
    }
}
