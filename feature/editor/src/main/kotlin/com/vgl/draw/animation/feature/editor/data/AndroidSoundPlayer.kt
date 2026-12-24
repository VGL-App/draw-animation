package com.vgl.draw.animation.feature.editor.data

import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.os.SystemClock
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.model.SoundClipId
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectStore
import java.io.IOException
import java.util.concurrent.Executor
import javax.inject.Inject
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.withContext

/**
 * The [SoundPlayer] of the device (plan T-035): one [MediaPlayer] per sound, fed from the bytes of its file in the
 * project through a [MediaDataSource] (the store gives bytes, not paths; a sound is at most 32 MB, the limit of a
 * music). The clock is [SystemClock.uptimeMillis], as `delay` on the main thread counts. Needs no permission.
 *
 * A load reads and prepares on [Dispatchers.IO] to the end even when its caller is cancelled, then keeps its players
 * only when no [release] or other load came meanwhile: the players of a playback stopped never sound, and never stay
 * held. Logs hold the kind of error only (ADR-0019).
 *
 * Every call to a player that is ready goes through [worker], one at a time and in the order asked: a [MediaPlayer]
 * can hold its caller for more than 100 ms between a seek and a start (measured at a wrap, cause unknown), and the
 * caller is the main thread, which times the frames (plan T-068).
 */
internal class AndroidSoundPlayer(
    private val store: ProjectStore,
    private val logger: AppLogger,
    private val worker: Executor,
    private val newPlayer: () -> MediaPlayer,
) : SoundPlayer {
    @Inject constructor(store: ProjectStore, logger: AppLogger) : this(
        store,
        logger,
        Dispatchers.IO.limitedParallelism(1).asExecutor(),
        ::MediaPlayer,
    )

    private val lock = Any()

    /** The players of the latest load, by sound; guarded by [lock]. */
    private var players: Map<SoundClipId, MediaPlayer> = emptyMap()

    /** Goes up at each load and release: a load keeps its players only when it is still the latest. */
    private var generation = 0

    /**
     * Goes up at each stop, load and release; guarded by [lock]. A play still waiting for [worker] when it goes up is
     * left out: an animation of few frames wraps faster than the device starts its sounds, and they would pile up.
     */
    private var turn = 0

    override fun elapsedMillis(): Long = SystemClock.uptimeMillis()

    override suspend fun load(projectId: ProjectId, clips: List<SoundClip>): Set<SoundClipId> {
        val mine = synchronized(lock) {
            letGo()
            ++generation
        }
        return withContext(Dispatchers.IO + NonCancellable) {
            val made = buildMap { clips.forEach { clip -> prepare(projectId, clip)?.let { put(clip.id, it) } } }
            val kept = synchronized(lock) {
                (generation == mine).also { if (it) players = made }
            }
            // In here, not after: a caller cancelled meanwhile never comes back from withContext (plan T-068).
            if (kept) {
                made.keys
            } else {
                made.values.forEach { it.release() }
                emptySet()
            }
        }
    }

    override fun play(clipId: SoundClipId, fromMillis: Long) {
        val (player, mine) = synchronized(lock) { players[clipId]?.let { it to turn } } ?: return
        worker.execute {
            if (synchronized(lock) { turn } != mine) return@execute
            try {
                player.seekTo(fromMillis, MediaPlayer.SEEK_CLOSEST)
                player.start()
            } catch (e: IllegalStateException) {
                logger.warn(TAG, "Sound not played: ${e.javaClass.simpleName}")
            }
        }
    }

    override fun stopAll() {
        val stopped = synchronized(lock) {
            turn++
            players.values.toList()
        }
        worker.execute {
            stopped.forEach { player ->
                try {
                    // Not rewound: [play] says where to start.
                    if (player.isPlaying) player.pause()
                } catch (e: IllegalStateException) {
                    logger.warn(TAG, "Sound not stopped: ${e.javaClass.simpleName}")
                }
            }
        }
    }

    override fun release() {
        synchronized(lock) {
            letGo()
            generation++
        }
    }

    /** Lets go of the players of the latest load; under [lock]. */
    private fun letGo() {
        turn++
        val before = players.values.toList()
        players = emptyMap()
        if (before.isNotEmpty()) worker.execute { before.forEach { it.release() } }
    }

    /** A player ready to play [clip], null when its file is missing, unreadable or no sound the device plays. */
    private suspend fun prepare(projectId: ProjectId, clip: SoundClip): MediaPlayer? {
        val bytes = try {
            store.readFile(projectId, ProjectFile.Sound(clip.id, clip.fileExtension))
        } catch (e: IOException) {
            logger.warn(TAG, "Sound not loaded: ${e.javaClass.simpleName}")
            return null
        }
        if (bytes == null) {
            logger.warn(TAG, "Sound not loaded: missing")
            return null
        }
        val player = newPlayer()
        return try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            player.setDataSource(BytesSource(bytes))
            player.prepare()
            player
        } catch (e: IOException) {
            logger.warn(TAG, "Sound not loaded: ${e.javaClass.simpleName}")
            player.release()
            null
        } catch (e: RuntimeException) {
            // IllegalArgumentException, IllegalStateException: a file the device cannot play.
            logger.warn(TAG, "Sound not loaded: ${e.javaClass.simpleName}")
            player.release()
            null
        }
    }

    /** The bytes of a sound file, read by the player in place. */
    private class BytesSource(private val bytes: ByteArray) : MediaDataSource() {
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= bytes.size) return END
            val count = min(size.toLong(), bytes.size - position).toInt()
            System.arraycopy(bytes, position.toInt(), buffer, offset, count)
            return count
        }

        override fun getSize(): Long = bytes.size.toLong()

        override fun close() = Unit
    }

    private companion object {
        const val TAG = "Editor"
        const val END = -1
    }
}
