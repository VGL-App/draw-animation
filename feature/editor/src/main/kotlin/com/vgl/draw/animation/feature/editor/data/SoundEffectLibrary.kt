package com.vgl.draw.animation.feature.editor.data

/**
 * One effect of a set (spec editor, KB-13, KB-14): [id] names its file `<id>.<fileExtension>` in the folder of the set
 * on R2; [packId] is the set it comes from, kept in `EffectSource`. Ids may repeat between sets, never in one.
 */
data class BasicEffect(
    val id: String,
    val title: String,
    val fileExtension: String,
    val durationMillis: Long,
    val packId: String = BASIC_EFFECTS_PACK,
)

/**
 * The effect packs opened by the rewarded ad `editor_rw_sounds` (spec editor, KB-14; plan T-034, section 3.1): [id]
 * is kept in `EffectSource`, [folder] holds `index.json` and the files, in the format of the basic set.
 */
enum class EffectPack(val id: String, val folder: String) {
    CARTOON("cartoon", "sounds/cartoon/v1"),
    AMBIENCE("ambience", "sounds/ambience/v1"),
}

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

    /** The bytes of [effect] once its set was ready, null when they cannot be read. Never throws. */
    suspend fun bytesOf(effect: BasicEffect): ByteArray?

    /** [pack] with every file on the device, loading what is missing, as [basicSet]. Never throws. */
    suspend fun packSet(pack: EffectPack): EffectSetResult

    /**
     * Whether every pack can be offered (plan T-034, section 3.1): loads and reads the index of each pack, no sound
     * file. Null when every index is there and valid, else why the first one is not. Never throws.
     */
    suspend fun packsFailure(): EffectSetFailure?
}

/** Folder of the basic set on R2. A new set goes to a new folder (ADR-0015). */
const val BASIC_EFFECTS_FOLDER = "sounds/basic/v1"

/** The pack id kept in `EffectSource` for an effect of the basic set. */
const val BASIC_EFFECTS_PACK = "basic"

/** Largest file of one effect the app copies into a project. */
const val MAX_EFFECT_BYTES = 1_048_576L
