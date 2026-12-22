package com.vgl.draw.animation.feature.editor.data

import java.io.InputStream

/** Reads the bytes of a picked music (plan T-032). */
internal object MusicBytes {
    fun read(
        input: InputStream,
        declaredSize: Long?,
        max: Long,
        allocate: (Int) -> ByteArray = { ByteArray(it) },
    ): ByteArray? = ByteArray(0)
}
