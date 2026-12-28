package com.vgl.draw.animation.feature.export.data

/** Names of exported files and folders. */
internal object GalleryNames {
    fun clean(projectName: String): String = projectName

    @Suppress("UNUSED_PARAMETER")
    fun free(base: String, extension: String, taken: Collection<String>): Sequence<String> = sequenceOf(base)

    @Suppress("UNUSED_PARAMETER")
    fun frame(base: String, index: Int, count: Int): String = base
}
