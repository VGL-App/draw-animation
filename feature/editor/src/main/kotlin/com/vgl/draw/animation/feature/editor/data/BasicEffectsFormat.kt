package com.vgl.draw.animation.feature.editor.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

internal sealed interface EffectsDecodeResult {
    data class Ok(val effects: List<BasicEffect>) : EffectsDecodeResult

    /** [reason] names the broken rule and field, never the content of the file (ADR-0019). */
    data class Invalid(val reason: String) : EffectsDecodeResult
}

/** Reads `index.json` of the basic set (plan T-033, section 3.1). Never throws. */
internal object BasicEffectsFormat {
    const val FORMAT_VERSION = 1
    const val MAX_SOUNDS = 30
    const val MAX_TITLE_LENGTH = 40
    const val MAX_DURATION_MILLIS = 10_000L
    private const val MAX_ID_LENGTH = 40

    private val ID = Regex("[a-z0-9]+(-[a-z0-9]+)*")

    // The rule of file extensions in project.json (:core:project), so the copied effect is a valid sound clip.
    private val EXTENSION = Regex("[a-z0-9]{1,5}")

    // A newer index may add fields that this app does not know.
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(text: String): EffectsDecodeResult {
        val version = formatVersionOf(text) ?: return invalid("not a JSON object with formatVersion")
        if (version > FORMAT_VERSION) return invalid("newer format $version")
        if (version != FORMAT_VERSION) return invalid("unknown format $version")
        val index = try {
            json.decodeFromString<IndexJson>(text)
        } catch (e: IllegalArgumentException) {
            // SerializationException is an IllegalArgumentException. Its message quotes the file: keep it out.
            return invalid("missing or wrong field")
        }
        val error = check(index.sounds)
        return if (error != null) invalid(error) else EffectsDecodeResult.Ok(index.sounds.map { it.toEffect() })
    }

    private fun formatVersionOf(text: String): Int? = try {
        ((Json.parseToJsonElement(text) as? JsonObject)?.get("formatVersion") as? JsonPrimitive)?.intOrNull
    } catch (e: IllegalArgumentException) {
        null
    }

    /** The first broken rule, or null. */
    private fun check(sounds: List<SoundJson>): String? {
        if (sounds.isEmpty()) return "no sound"
        if (sounds.size > MAX_SOUNDS) return "more than $MAX_SOUNDS sounds"
        val ids = sounds.map { it.id }
        if (ids.any { it.length > MAX_ID_LENGTH || !ID.matches(it) }) return "id breaks the id rule"
        if (ids.toSet().size != ids.size) return "duplicate id"
        for (sound in sounds) {
            val error = checkSound(sound)
            if (error != null) return "sound ${sound.id}: $error"
        }
        return null
    }

    private fun checkSound(sound: SoundJson): String? = when {
        sound.title.isBlank() -> "blank title"
        sound.title.length > MAX_TITLE_LENGTH -> "title longer than $MAX_TITLE_LENGTH"
        !sound.file.startsWith("${sound.id}.") -> "file is not <id>.<ext>"
        !EXTENSION.matches(sound.file.removePrefix("${sound.id}.")) -> "file extension breaks the rule"
        sound.durationMillis !in 1..MAX_DURATION_MILLIS -> "durationMillis out of range"
        else -> null
    }

    private fun SoundJson.toEffect() = BasicEffect(id, title, file.removePrefix("$id."), durationMillis)

    private fun invalid(reason: String) = EffectsDecodeResult.Invalid("basic effects index: $reason")

    @Serializable
    private data class IndexJson(val formatVersion: Int, val sounds: List<SoundJson>)

    @Serializable
    private data class SoundJson(val id: String, val title: String, val file: String, val durationMillis: Long)
}
