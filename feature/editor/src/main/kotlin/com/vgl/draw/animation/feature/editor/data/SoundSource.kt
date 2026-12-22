package com.vgl.draw.animation.feature.editor.data

/**
 * Reads the music the system picker gave (spec editor, KB-13; plan T-032). Needs no permission: the picker grants
 * reading the one file it returns. Never logs the name or the address of the file (ADR-0019). Also gives the basic
 * set of sound effects on R2 (plan T-033), so the view model has one source of sounds.
 */
interface SoundSource : SoundEffectLibrary {
    /** The file at [uri], read whole; never throws. */
    suspend fun readMusic(uri: String): MusicFile
}

/** What [SoundSource.readMusic] found. */
sealed interface MusicFile {
    /** A sound [durationMillis] long: [title] is the name of the file, [extension] the one its copy gets. */
    class Ok(val title: String, val extension: String, val durationMillis: Long, val bytes: ByteArray) : MusicFile

    /** Larger than [MAX_BYTES], or no memory to hold it: nothing was read past the limit. */
    data object TooLarge : MusicFile

    /** No duration could be read from it: not a sound. */
    data object NotAudio : MusicFile

    /** The file could not be opened or read. */
    data object Unreadable : MusicFile

    companion object {
        /**
         * 32 MB: the whole file is held in memory once to be copied into the project, on phones whose app heap may
         * be 128 MB, and stays under the 64 MB a backup keeps of one file (`BackupFormat.MEDIA_MAX_BYTES`). About
         * half an hour of MP3 at 128 kbps, three minutes of WAV (plan T-032, question 4).
         */
        const val MAX_BYTES: Long = 32L * 1024 * 1024
    }
}
