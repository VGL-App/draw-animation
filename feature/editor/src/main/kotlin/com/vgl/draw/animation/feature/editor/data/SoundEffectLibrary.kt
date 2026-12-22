package com.vgl.draw.animation.feature.editor.data

/** One effect of the basic set (spec editor, KB-13): [id] names its file `<id>.<fileExtension>` on R2. */
data class BasicEffect(val id: String, val title: String, val fileExtension: String, val durationMillis: Long)

/** The basic set, or why it is not on the device. */
sealed interface EffectSetResult {
    /** Every file of the set is on the device. */
    data class Ready(val effects: List<BasicEffect>) : EffectSetResult

    /** The index or a file could not be loaded; asking again may work. */
    data class Unavailable(val reason: EffectSetFailure) : EffectSetResult
}

/** Why the set did not load, for the log: the screen shows one message for all of them. */
enum class EffectSetFailure {
    /** The device could not reach R2. */
    NETWORK,

    /** R2 has no such file (plan T-033: until T-055 puts the files on R2). */
    MISSING,

    /** The index breaks a rule of plan T-033, section 3.1, or a file is too large. */
    BROKEN,

    /** Any other failure. */
    OTHER,
}

/**
 * The basic set of sound effects on R2 (spec editor, section 7; plan T-033, section 3.1). Files are loaded through
 * `RemoteAssets` and kept on the device, so the set is downloaded once.
 */
interface SoundEffectLibrary {
    /** The basic set with every file on the device, loading what is missing. Never throws. */
    suspend fun basicSet(): EffectSetResult

    /** The bytes of [effect] once [basicSet] was ready, null when they cannot be read. Never throws. */
    suspend fun bytesOf(effect: BasicEffect): ByteArray?
}

/** Folder of the basic set on R2. A new set goes to a new folder (ADR-0015). */
const val BASIC_EFFECTS_FOLDER = "sounds/basic/v1"

/** The pack id kept in `EffectSource` for an effect of the basic set. */
const val BASIC_EFFECTS_PACK = "basic"

/** Largest file of one effect the app copies into a project. */
const val MAX_EFFECT_BYTES = 1_048_576L
