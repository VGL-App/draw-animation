package com.vgl.draw.animation.feature.editor.data

import com.vgl.draw.animation.core.assets.AssetFailureReason
import com.vgl.draw.animation.core.assets.AssetPath
import com.vgl.draw.animation.core.assets.AssetResult
import com.vgl.draw.animation.core.assets.RemoteAssets
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Loading the basic set through RemoteAssets (plan T-033, section 4). */
class DefaultSoundEffectLibraryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val logger = RecordingAppLogger()

    private val ids =
        listOf("boing", "pop", "swoosh", "click", "ding", "thud", "splash", "whistle", "clap", "footsteps")

    @Test
    fun basicSet_loadsIndexThenEveryFile_inOrder() = runTest {
        val assets = servedSet()

        val result = library(assets).basicSet()

        assertEquals(10, (result as EffectSetResult.Ready).effects.size)
        val expected = listOf("sounds/basic/v1/index.json") + ids.map { "sounds/basic/v1/$it.m4a" }
        assertEquals(expected, assets.calls)
        assertTrue(logger.entries.any { it.level == LogLevel.INFO && it.message == "Basic effects ready: 10" })
    }

    @Test
    fun basicSet_secondCall_usesSetInMemory() = runTest {
        val assets = servedSet()
        val library = library(assets)
        library.basicSet()

        val again = library.basicSet()

        assertEquals(10, (again as EffectSetResult.Ready).effects.size)
        assertEquals(11, assets.calls.size)
    }

    @Test
    fun basicSet_indexUnavailable_mapsReason() = runTest {
        val cases = mapOf(
            AssetFailureReason.NETWORK to EffectSetFailure.NETWORK,
            AssetFailureReason.NOT_FOUND to EffectSetFailure.MISSING,
            AssetFailureReason.OTHER to EffectSetFailure.OTHER,
        )
        for ((reason, expected) in cases) {
            val assets = FakeRemoteAssets()
            assets.results["sounds/basic/v1/index.json"] = AssetResult.Unavailable(reason)

            val result = library(assets).basicSet()

            assertEquals(EffectSetResult.Unavailable(expected), result)
            assertEquals(listOf("sounds/basic/v1/index.json"), assets.calls)
        }
    }

    @Test
    fun basicSet_brokenIndex_isBroken_logsRuleNotContent() = runTest {
        val assets = servedSet()
        assets.serve(folder.root, "sounds/basic/v1/index.json", sampleIndex().replace("\"boing.m4a\"", "\"x.m4a\""))

        val result = library(assets).basicSet()

        assertEquals(EffectSetResult.Unavailable(EffectSetFailure.BROKEN), result)
        val warn = logger.entries.single { it.level == LogLevel.WARN }
        assertTrue(warn.message, warn.message.contains("file is not <id>.<ext>"))
        assertTrue(warn.message, !warn.message.contains("Boing"))
    }

    @Test
    fun basicSet_oneFileMissing_isUnavailable_noPartialList() = runTest {
        val assets = servedSet()
        assets.results["sounds/basic/v1/ding.m4a"] = AssetResult.Unavailable(AssetFailureReason.NOT_FOUND)

        val result = library(assets).basicSet()

        assertEquals(EffectSetResult.Unavailable(EffectSetFailure.MISSING), result)
        assertEquals("sounds/basic/v1/ding.m4a", assets.calls.last())
        assertTrue(logger.entries.any { it.level == LogLevel.WARN && it.message.contains("sounds/basic/v1/ding.m4a") })
    }

    @Test
    fun basicSet_fileTooLarge_isBroken_limitIsInclusive() = runTest {
        val assets = servedSet()
        assets.serve(folder.root, "sounds/basic/v1/pop.m4a", ByteArray(MAX_EFFECT_BYTES.toInt()))
        assertTrue(library(assets).basicSet() is EffectSetResult.Ready)

        assets.serve(folder.root, "sounds/basic/v1/pop.m4a", ByteArray(MAX_EFFECT_BYTES.toInt() + 1))

        assertEquals(EffectSetResult.Unavailable(EffectSetFailure.BROKEN), library(assets).basicSet())
    }

    @Test
    fun basicSet_afterFailure_retriesAndSucceeds() = runTest {
        val assets = servedSet()
        val served = assets.results.getValue("sounds/basic/v1/index.json")
        assets.results["sounds/basic/v1/index.json"] = AssetResult.Unavailable(AssetFailureReason.NETWORK)
        val library = library(assets)
        assertEquals(EffectSetResult.Unavailable(EffectSetFailure.NETWORK), library.basicSet())

        assets.results["sounds/basic/v1/index.json"] = served

        assertTrue(library.basicSet() is EffectSetResult.Ready)
    }

    @Test
    fun basicSet_twoCallsAtOnce_loadTheSetOnce() = runTest {
        val assets = servedSet()
        val gate = CompletableDeferred<AssetResult>()
        val served = assets.results.getValue("sounds/basic/v1/index.json")
        assets.blocks["sounds/basic/v1/index.json"] = gate
        val library = library(assets)

        val first = async { library.basicSet() }
        val second = async { library.basicSet() }
        testScheduler.advanceUntilIdle()
        gate.complete(served)

        assertTrue(first.await() is EffectSetResult.Ready)
        assertTrue(second.await() is EffectSetResult.Ready)
        assertEquals(1, assets.calls.count { it.endsWith("index.json") })
        assertEquals(1, assets.calls.count { it.endsWith("boing.m4a") })
    }

    @Test
    fun bytesOf_readyEffect_returnsFileBytes() = runTest {
        val assets = servedSet()
        val library = library(assets)
        val effects = (library.basicSet() as EffectSetResult.Ready).effects

        assertArrayEquals(bytesOf("boing"), library.bytesOf(effects.first()))
        assertArrayEquals(bytesOf("pop"), library.bytesOf(effects[1]))
    }

    @Test
    fun bytesOf_beforeReady_orFileGone_isNull() = runTest {
        val assets = servedSet()
        val library = library(assets)
        val boing = BasicEffect("boing", "Boing", "m4a", 620)
        assertNull(library.bytesOf(boing))

        library.basicSet()
        (assets.results.getValue("sounds/basic/v1/boing.m4a") as AssetResult.Ready).file.delete()

        assertNull(library.bytesOf(boing))
    }

    /** "Try again" after a file could not be read must not answer the same set from memory (review of plan T-033). */
    @Test
    fun bytesOf_fileGone_nextBasicSetLoadsAgain() = runTest {
        val assets = servedSet()
        val library = library(assets)
        val boing = (library.basicSet() as EffectSetResult.Ready).effects.first()
        val file = (assets.results.getValue("sounds/basic/v1/boing.m4a") as AssetResult.Ready).file
        file.delete()
        assertNull(library.bytesOf(boing))
        assertEquals(11, assets.calls.size)

        // The device has it again, as RemoteAssets downloads a file it no longer holds.
        file.writeBytes(bytesOf("boing"))
        val again = library.basicSet()

        assertTrue(again is EffectSetResult.Ready)
        assertEquals(22, assets.calls.size)
        assertArrayEquals(bytesOf("boing"), library.bytesOf(boing))
    }

    /** "Cartoon" has a "boing" of its own (plan T-034, section 3.1): the pack keeps its file, the basic set its own. */
    @Test
    fun packSet_loadsItsOwnFolder_sameIdKeepsItsOwnBytes() = runTest {
        val assets = servedSet().apply { servePacks(this) }
        val library = library(assets)
        val basic = (library.basicSet() as EffectSetResult.Ready).effects.first()

        val cartoon = library.packSet(EffectPack.CARTOON)

        val effects = (cartoon as EffectSetResult.Ready).effects
        assertEquals(listOf("boing", "honk"), effects.map { it.id })
        assertTrue(effects.all { it.packId == "cartoon" })
        assertEquals("basic", basic.packId)
        val packCalls = assets.calls.drop(11)
        assertEquals(
            listOf("sounds/cartoon/v1/index.json", "sounds/cartoon/v1/boing.m4a", "sounds/cartoon/v1/honk.m4a"),
            packCalls,
        )
        assertArrayEquals("cartoon boing".toByteArray(), library.bytesOf(effects.first()))
        assertArrayEquals(bytesOf("boing"), library.bytesOf(basic))
        assertTrue(logger.entries.any { it.level == LogLevel.INFO && it.message == "Effect pack cartoon ready: 2" })
    }

    @Test
    fun packSet_missing_isUnavailable_thenLoads() = runTest {
        val assets = FakeRemoteAssets()
        val library = library(assets)

        assertEquals(EffectSetResult.Unavailable(EffectSetFailure.MISSING), library.packSet(EffectPack.AMBIENCE))
        assertTrue(logger.entries.any { it.level == LogLevel.WARN && it.message.contains("Effect pack ambience") })
        val rain = BasicEffect("rain", "Rain", "ogg", 9_000, packId = "ambience")
        assertNull("nothing before the pack is ready", library.bytesOf(rain))

        servePacks(assets)
        val ready = library.packSet(EffectPack.AMBIENCE)
        assertEquals(listOf("rain"), (ready as EffectSetResult.Ready).effects.map { it.id })
        assertArrayEquals("ambience rain".toByteArray(), library.bytesOf(rain))
    }

    @Test
    fun packsFailure_needsEveryIndex_loadsNoSound() = runTest {
        val assets = FakeRemoteAssets()
        val library = library(assets)
        assertEquals(EffectSetFailure.MISSING, library.packsFailure())

        servePacks(assets)
        assets.results.remove("sounds/ambience/v1/index.json")
        assertEquals("one pack missing is enough", EffectSetFailure.MISSING, library.packsFailure())

        servePacks(assets)
        assets.serve(folder.root, "sounds/ambience/v1/index.json", "{\"formatVersion\": 2}")
        assertEquals("a broken index", EffectSetFailure.BROKEN, library.packsFailure())

        servePacks(assets)
        val before = assets.calls.size
        assertNull(library.packsFailure())
        assertEquals(
            listOf("sounds/cartoon/v1/index.json", "sounds/ambience/v1/index.json"),
            assets.calls.drop(before),
        )
        assertTrue("no sound file asked", assets.calls.none { it.endsWith(".m4a") || it.endsWith(".ogg") })
    }

    /** A pack of 5 MB loading on a slow network does not keep the free basic set waiting (KB-14, criterion 6). */
    @Test
    fun packLoading_basicSetDoesNotWait() = runTest {
        val assets = servedSet().apply { servePacks(this) }
        val gate = CompletableDeferred<AssetResult>()
        assets.blocks["sounds/cartoon/v1/index.json"] = gate
        val library = library(assets)

        val pack = async { library.packSet(EffectPack.CARTOON) }
        testScheduler.advanceUntilIdle()
        val basic = async { library.basicSet() }
        testScheduler.advanceUntilIdle()

        assertTrue("the basic set is ready while the pack waits", basic.isCompleted)
        assertTrue(basic.await() is EffectSetResult.Ready)
        assertTrue(pack.isActive)
        gate.complete(AssetResult.Unavailable(AssetFailureReason.NETWORK))
        assertEquals(EffectSetResult.Unavailable(EffectSetFailure.NETWORK), pack.await())
    }

    /** "Cartoon": boing and honk (m4a); "Ambience": rain (ogg). */
    private fun servePacks(assets: FakeRemoteAssets) {
        assets.serve(folder.root, "sounds/cartoon/v1/index.json", packIndex("boing" to "m4a", "honk" to "m4a"))
        assets.serve(folder.root, "sounds/cartoon/v1/boing.m4a", "cartoon boing".toByteArray())
        assets.serve(folder.root, "sounds/cartoon/v1/honk.m4a", "cartoon honk".toByteArray())
        assets.serve(folder.root, "sounds/ambience/v1/index.json", packIndex("rain" to "ogg"))
        assets.serve(folder.root, "sounds/ambience/v1/rain.ogg", "ambience rain".toByteArray())
    }

    private fun packIndex(vararg sounds: Pair<String, String>): String = sounds.joinToString(
        prefix = "{\"formatVersion\": 1, \"sounds\": [",
        postfix = "]}",
    ) { (id, extension) ->
        "{\"id\": \"$id\", \"title\": \"${id.replaceFirstChar { it.uppercase() }}\", " +
            "\"file\": \"$id.$extension\", \"durationMillis\": 500}"
    }

    private fun kotlinx.coroutines.test.TestScope.library(assets: RemoteAssets) =
        DefaultSoundEffectLibrary(assets, logger, StandardTestDispatcher(testScheduler))

    private fun bytesOf(id: String) = "sample $id".toByteArray()

    private fun servedSet(): FakeRemoteAssets = FakeRemoteAssets().apply {
        serve(folder.root, "sounds/basic/v1/index.json", sampleIndex())
        for (id in ids) serve(folder.root, "sounds/basic/v1/$id.m4a", bytesOf(id))
    }
}

/**
 * RemoteAssets that serves files written in a folder, like the one of :core:lessons. [calls] lists every path asked;
 * a path in [blocks] waits for its deferred result.
 */
internal class FakeRemoteAssets : RemoteAssets {
    val results = mutableMapOf<String, AssetResult>()
    val blocks = mutableMapOf<String, CompletableDeferred<AssetResult>>()
    private val recorded = mutableListOf<String>()
    val calls: List<String> get() = synchronized(recorded) { recorded.toList() }

    override suspend fun load(path: AssetPath): AssetResult {
        synchronized(recorded) { recorded += path.value }
        blocks.remove(path.value)?.let { return it.await() }
        return results[path.value] ?: AssetResult.Unavailable(AssetFailureReason.NOT_FOUND)
    }

    fun serve(folder: File, path: String, content: String) = serve(folder, path, content.toByteArray())

    fun serve(folder: File, path: String, content: ByteArray) {
        val file = File(folder, "served/$path")
        file.parentFile?.mkdirs()
        file.writeBytes(content)
        results[path] = AssetResult.Ready(file)
    }
}
