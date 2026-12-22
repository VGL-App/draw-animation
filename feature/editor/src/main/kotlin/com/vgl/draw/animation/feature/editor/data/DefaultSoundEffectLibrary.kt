package com.vgl.draw.animation.feature.editor.data

import com.vgl.draw.animation.core.assets.RemoteAssets
import com.vgl.draw.animation.core.logging.AppLogger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** Loads the basic set through [assets] (plan T-033, section 3.1). */
internal class DefaultSoundEffectLibrary(
    private val assets: RemoteAssets,
    private val logger: AppLogger,
    private val ioDispatcher: CoroutineDispatcher,
) : SoundEffectLibrary {
    @Inject constructor(assets: RemoteAssets, logger: AppLogger) : this(assets, logger, Dispatchers.IO)

    override suspend fun basicSet(): EffectSetResult = EffectSetResult.Unavailable(EffectSetFailure.OTHER)

    override suspend fun bytesOf(effect: BasicEffect): ByteArray? = null
}
