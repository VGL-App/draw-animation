package com.vgl.draw.animation.feature.editor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The three `index.json` put on R2 (T-055), copied in src/test/resources/r2: an installed app keeps an index once it
 * has it, so a broken one must not get there.
 */
class UploadedSoundIndexesTest {
    @Test
    fun basic_hasTenEffects() = assertEffects("basic", 10)

    /** The numbers on the rows of the packs, "24 sounds" and "16 sounds" (plan T-034). */
    @Test
    fun cartoon_hasTwentyFourEffects() = assertEffects("cartoon", 24)

    @Test
    fun ambience_hasSixteenEffects() = assertEffects("ambience", 16)

    private fun assertEffects(set: String, count: Int) {
        val path = "/r2/sounds/$set/v1/index.json"
        val text = checkNotNull(javaClass.getResource(path)) { "no $path" }.readText()
        val result = BasicEffectsFormat.decode(text)
        assertTrue("$result", result is EffectsDecodeResult.Ok)
        val effects = (result as EffectsDecodeResult.Ok).effects
        assertEquals(count, effects.size)
        assertEquals(count, effects.map { it.title }.toSet().size)
        assertTrue(effects.all { it.fileExtension == "m4a" })
    }
}
