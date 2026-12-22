package com.vgl.draw.animation.feature.editor.data

/**
 * The microphone of the "Record" button (spec editor, KB-13; plan T-032). The caller checks the permission first.
 * One recording at a time; main thread only.
 */
interface VoiceRecorder {
    /**
     * Starts recording; false when the microphone could not be opened (busy, no permission after all). [onLimit] is
     * called on the main thread once the recording reaches [MAX_MILLIS]; the recording then waits for [stop].
     */
    fun start(onLimit: () -> Unit): Boolean

    /** Stops the recording: what was recorded, null when it was too short or could not be read. Never throws. */
    suspend fun stop(): RecordedVoice?

    /** Stops the recording, if any, and drops what was recorded. Never throws. */
    fun cancel()

    companion object {
        /** The longest recording, 5 minutes (plan T-032, question 4). */
        const val MAX_MILLIS: Int = 5 * 60 * 1000
    }
}

/** A recording: the bytes of its `.m4a` file and how long it lasts. */
class RecordedVoice(val bytes: ByteArray, val durationMillis: Long)
