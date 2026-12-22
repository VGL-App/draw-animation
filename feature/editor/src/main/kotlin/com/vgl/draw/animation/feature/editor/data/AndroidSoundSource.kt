package com.vgl.draw.animation.feature.editor.data

import android.content.Context
import android.database.Cursor
import com.vgl.draw.animation.core.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The [SoundSource] of the device. */
internal class AndroidSoundSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val logger: AppLogger,
) : SoundSource {
    override suspend fun readMusic(uri: String): MusicFile = MusicFile.Unreadable
}

/** The extension the copy of a picked file gets (plan T-032). */
internal fun musicExtension(name: String, mimeType: String?): String = ""

/** The name and the size of a picked file, null when its provider does not give them. */
internal data class OpenableInfo(val name: String?, val size: Long?)

/** [OpenableInfo] of the first row of [cursor]. */
internal fun openableInfo(cursor: Cursor): OpenableInfo = OpenableInfo(null, null)
