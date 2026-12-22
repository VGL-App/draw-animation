package com.vgl.draw.animation.feature.editor.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rules of `sounds/basic/v1/index.json` (plan T-033, section 3.1), on the sample file of src/test/resources. */
class BasicEffectsFormatTest {
    @Test
    fun decode_sample_readsTenEffectsInOrder() {
        val result = BasicEffectsFormat.decode(sampleIndex())

        assertTrue(result is EffectsDecodeResult.Ok)
        val effects = (result as EffectsDecodeResult.Ok).effects
        assertEquals(10, effects.size)
        assertEquals(BasicEffect("boing", "Boing", "m4a", 620), effects.first())
        assertEquals(BasicEffect("footsteps", "Footsteps", "m4a", 2000), effects.last())
        assertEquals(
            listOf("boing", "pop", "swoosh", "click", "ding", "thud", "splash", "whistle", "clap", "footsteps"),
            effects.map { it.id },
        )
    }

    @Test
    fun decode_unknownFieldsAreIgnored() {
        val text = editedSound(0) { it["license"] = JsonPrimitive("CC0") }

        assertTrue(BasicEffectsFormat.decode(text) is EffectsDecodeResult.Ok)
    }

    @Test
    fun decode_otherExtensions_areKept() {
        for (ext in listOf("mp3", "ogg", "wav")) {
            val text = editedSound(0) { it["file"] = JsonPrimitive("boing.$ext") }
            val result = BasicEffectsFormat.decode(text)
            assertEquals(ext, (result as EffectsDecodeResult.Ok).effects.first().fileExtension)
        }
    }

    @Test
    fun decode_brokenRules_areInvalid_withReasonButNoContent() {
        val cases = mapOf(
            "not json" to "{not json",
            "newer format" to edited { it["formatVersion"] = JsonPrimitive(2) },
            "unknown format" to edited { it["formatVersion"] = JsonPrimitive(0) },
            "missing field" to editedSound(0) { it.remove("durationMillis") },
            "no sound" to edited { it["sounds"] = JsonArray(emptyList()) },
            "too many" to edited { root ->
                val one = root.getValue("sounds").jsonArray.first().jsonObject
                root["sounds"] = JsonArray(
                    (1..31).map { n ->
                        JsonObject(
                            one + mapOf("id" to JsonPrimitive("s$n"), "file" to JsonPrimitive("s$n.m4a")),
                        )
                    },
                )
            },
            "duplicate id" to editedSound(1) {
                it["id"] = JsonPrimitive("boing")
                it["file"] = JsonPrimitive("boing.m4a")
            },
            "id rule" to editedSound(0) {
                it["id"] = JsonPrimitive("Boing")
                it["file"] = JsonPrimitive("Boing.m4a")
            },
            "blank title" to editedSound(0) { it["title"] = JsonPrimitive(" ") },
            "long title" to editedSound(0) { it["title"] = JsonPrimitive("x".repeat(41)) },
            "file not id" to editedSound(0) { it["file"] = JsonPrimitive("pop.m4a") },
            "path in file" to editedSound(0) { it["file"] = JsonPrimitive("../boing.m4a") },
            "long extension" to editedSound(0) { it["file"] = JsonPrimitive("boing.toolong") },
            "upper extension" to editedSound(0) { it["file"] = JsonPrimitive("boing.M4A") },
            "zero duration" to editedSound(0) { it["durationMillis"] = JsonPrimitive(0) },
            "long duration" to editedSound(0) { it["durationMillis"] = JsonPrimitive(10_001) },
        )
        for ((name, text) in cases) {
            val result = BasicEffectsFormat.decode(text)
            assertTrue("$name: $result", result is EffectsDecodeResult.Invalid)
            val reason = (result as EffectsDecodeResult.Invalid).reason
            assertFalse("$name quotes the file: $reason", reason.contains("Boing") || reason.contains("xxxx"))
        }
    }

    @Test
    fun decode_limits_areInclusive() {
        val text = editedSound(0) {
            it["title"] = JsonPrimitive("x".repeat(40))
            it["durationMillis"] = JsonPrimitive(10_000)
        }

        assertTrue(BasicEffectsFormat.decode(text) is EffectsDecodeResult.Ok)
    }

    private fun edited(change: (MutableMap<String, JsonElement>) -> Unit): String {
        val root = Json.parseToJsonElement(sampleIndex()).jsonObject.toMutableMap()
        change(root)
        return JsonObject(root).toString()
    }

    private fun editedSound(index: Int, change: (MutableMap<String, JsonElement>) -> Unit): String = edited { root ->
        val sounds = root.getValue("sounds").jsonArray.toMutableList()
        val sound = sounds[index].jsonObject.toMutableMap()
        change(sound)
        sounds[index] = JsonObject(sound)
        root["sounds"] = JsonArray(sounds)
    }
}

/** The sample index of plan T-033, section 3.1, word for word. */
internal fun sampleIndex(): String = checkNotNull(
    BasicEffectsFormatTest::class.java.getResource("/sounds/basic/v1/index.json"),
) { "Missing test resource sounds/basic/v1/index.json" }.readText()
