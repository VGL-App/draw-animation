package com.vgl.draw.animation.feature.editor.data

internal sealed interface EffectsDecodeResult {
    data class Ok(val effects: List<BasicEffect>) : EffectsDecodeResult

    /** [reason] names the broken rule and field, never the content of the file (ADR-0019). */
    data class Invalid(val reason: String) : EffectsDecodeResult
}

/** Reads `index.json` of the basic set (plan T-033, section 3.1). Never throws. */
internal object BasicEffectsFormat {
    fun decode(text: String): EffectsDecodeResult = EffectsDecodeResult.Invalid("not built yet")
}
