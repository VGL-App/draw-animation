package com.vgl.draw.animation.feature.editor.data

import com.vgl.draw.animation.core.assets.AssetFailureReason
import com.vgl.draw.animation.core.assets.AssetPath
import com.vgl.draw.animation.core.assets.AssetResult
import com.vgl.draw.animation.core.assets.RemoteAssets
import com.vgl.draw.animation.core.logging.AppLogger
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Loads `index.json` of a set and every file it lists through [assets] (plan T-033, section 3.1): all or nothing, so
 * the list never shows an effect that cannot be added. The basic set lives in `sounds/basic/v1`, each effect pack in
 * its own folder (plan T-034). A set ready once is kept in memory; the files stay on the device through [assets], so a
 * later opening of the app finds them without the network. Each set loads under its own lock: a pack of 5 MB on a
 * slow network never keeps the free basic set waiting.
 */
internal class DefaultSoundEffectLibrary(
    private val assets: RemoteAssets,
    private val logger: AppLogger,
    private val ioDispatcher: CoroutineDispatcher,
) : SoundEffectLibrary {
    @Inject constructor(assets: RemoteAssets, logger: AppLogger) : this(assets, logger, Dispatchers.IO)

    private val basic = EffectSet(BASIC_EFFECTS_FOLDER, BASIC_EFFECTS_PACK, "Basic effects", "Basic effect")
    private val packs = EffectPack.entries.associateWith { pack ->
        EffectSet(pack.folder, pack.id, "Effect pack ${pack.id}", "Effect pack ${pack.id}: effect")
    }

    override suspend fun basicSet(): EffectSetResult = basic.get()

    override suspend fun packSet(pack: EffectPack): EffectSetResult = packs.getValue(pack).get()

    override suspend fun bytesOf(effect: BasicEffect): ByteArray? {
        val set = if (effect.packId == BASIC_EFFECTS_PACK) {
            basic
        } else {
            packs.entries.firstOrNull { it.key.id == effect.packId }?.value ?: return null
        }
        return set.bytesOf(effect)
    }

    override suspend fun packsFailure(): EffectSetFailure? {
        for (pack in EffectPack.entries) {
            val index = readIndex(pack.folder, pack.id)
            if (index is Loaded.Failed) {
                logger.warn(TAG, "Effect packs not offered: ${index.reason} (${index.detail})")
                return index.reason
            }
        }
        return null
    }

    /** The index of the set in [folder], its effects marked with [packId]; no sound file. */
    private suspend fun readIndex(folder: String, packId: String): Loaded {
        val indexPath = "$folder/index.json"
        val indexFile = when (val index = assets.load(AssetPath(indexPath))) {
            is AssetResult.Ready -> index.file
            is AssetResult.Unavailable -> return Loaded.Failed(index.reason.toFailure(), indexPath)
        }
        val text = withContext(ioDispatcher) {
            try {
                indexFile.readText()
            } catch (e: IOException) {
                null
            }
        } ?: return Loaded.Failed(EffectSetFailure.OTHER, "$indexPath not read")
        return when (val result = BasicEffectsFormat.decode(text)) {
            is EffectsDecodeResult.Ok -> Loaded.Ok(result.effects.map { it.copy(packId = packId) }, emptyMap())
            is EffectsDecodeResult.Invalid -> Loaded.Failed(EffectSetFailure.BROKEN, result.reason)
        }
    }

    /**
     * One set in [folder]: [label] starts the lines of its log ("Basic effects ready: 10"), [effectLabel] the line of
     * a file not read.
     */
    private inner class EffectSet(
        private val folder: String,
        private val packId: String,
        private val label: String,
        private val effectLabel: String,
    ) {
        private val mutex = Mutex()
        private var ready: Map<String, File>? = null
        private var effects: List<BasicEffect> = emptyList()

        suspend fun get(): EffectSetResult = mutex.withLock {
            if (ready != null) return@withLock EffectSetResult.Ready(effects)
            when (val result = load()) {
                is Loaded.Ok -> {
                    ready = result.files
                    effects = result.effects
                    logger.info(TAG, "$label ready: ${result.effects.size}")
                    EffectSetResult.Ready(result.effects)
                }
                is Loaded.Failed -> {
                    logger.warn(TAG, "$label not loaded: ${result.reason} (${result.detail})")
                    EffectSetResult.Unavailable(result.reason)
                }
            }
        }

        suspend fun bytesOf(effect: BasicEffect): ByteArray? {
            val file = mutex.withLock { ready?.get(effect.id) } ?: return null
            val bytes = withContext(ioDispatcher) {
                try {
                    file.readBytes()
                } catch (e: IOException) {
                    logger.warn(TAG, "$effectLabel ${effect.id} not read", e)
                    null
                }
            }
            // The set in memory no longer matches the device: the next get() asks RemoteAssets again, which
            // downloads a file it no longer holds, instead of answering the same broken set.
            if (bytes == null) mutex.withLock { ready = null }
            return bytes
        }

        private suspend fun load(): Loaded {
            val decoded = when (val index = readIndex(folder, packId)) {
                is Loaded.Ok -> index.effects
                is Loaded.Failed -> return index
            }
            val files = LinkedHashMap<String, File>()
            for (effect in decoded) {
                val path = "$folder/${effect.id}.${effect.fileExtension}"
                val file = when (val loaded = assets.load(AssetPath(path))) {
                    is AssetResult.Ready -> loaded.file
                    is AssetResult.Unavailable -> return Loaded.Failed(loaded.reason.toFailure(), path)
                }
                val size = withContext(ioDispatcher) { file.length() }
                if (size > MAX_EFFECT_BYTES) return Loaded.Failed(EffectSetFailure.BROKEN, "$path larger than 1 MiB")
                files[effect.id] = file
            }
            return Loaded.Ok(decoded, files)
        }
    }

    private fun AssetFailureReason.toFailure(): EffectSetFailure = when (this) {
        AssetFailureReason.NETWORK -> EffectSetFailure.NETWORK
        AssetFailureReason.NOT_FOUND -> EffectSetFailure.MISSING
        AssetFailureReason.OTHER -> EffectSetFailure.OTHER
    }

    private sealed interface Loaded {
        data class Ok(val effects: List<BasicEffect>, val files: Map<String, File>) : Loaded

        /** [detail] is a relative path on R2 or a broken rule, never the content of a file. */
        data class Failed(val reason: EffectSetFailure, val detail: String) : Loaded
    }

    private companion object {
        const val TAG = "Editor"
    }
}
