package com.vgl.draw.animation.feature.export.data

/** Names of exported files and folders. */
internal object GalleryNames {
    private const val DEFAULT_NAME = "Frameloop"
    private const val FRAME_DIGITS = 3
    private const val FORBIDDEN = "/\\:*?\"<>|"

    /** How many numbers are tried for one name. */
    const val MAX_TRIES = 100

    /** The name of a project as a file name: no character a file system refuses, never hidden, never empty. */
    fun clean(projectName: String): String = projectName
        .map { if (it in FORBIDDEN || it.isISOControl()) '_' else it }
        .joinToString("")
        .trimStart { it == '.' || it.isWhitespace() }
        .trimEnd { it == '.' || it.isWhitespace() }
        .ifEmpty { DEFAULT_NAME }

    /**
     * [base], then "[base] (2)", "[base] (3)" and so on, each with [extension], without those in [taken]. The shared
     * storage does not tell upper from lower case, so neither does this.
     */
    fun free(base: String, extension: String, taken: Collection<String>): Sequence<String> {
        val used = taken.mapTo(HashSet()) { it.lowercase() }
        return generateSequence(1) { it + 1 }
            .map { number -> if (number == 1) base + extension else "$base ($number)$extension" }
            .filter { it.lowercase() !in used }
            .take(MAX_TRIES)
    }

    /** "Bouncing ball_001.png" for [index] 0; more digits when there are more than 999 frames. */
    fun frame(base: String, index: Int, count: Int): String {
        val digits = maxOf(FRAME_DIGITS, count.toString().length)
        return "${base}_${(index + 1).toString().padStart(digits, '0')}.png"
    }
}
