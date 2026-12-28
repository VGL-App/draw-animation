package com.vgl.draw.animation.feature.export

import com.vgl.draw.animation.feature.export.data.GalleryNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryNamesTest {
    private fun first(vararg taken: String) = GalleryNames.free("Ball", ".mp4", taken.toList()).first()

    @Test
    fun taken_nextNumber() {
        assertEquals("Ball.mp4", first())
        assertEquals("Ball.mp4", first("Ball.gif", "Ball 2.mp4"))
        assertEquals("Ball (2).mp4", first("Ball.mp4"))
        assertEquals("Ball (3).mp4", first("Ball.mp4", "Ball (2).mp4"))
        // The smallest number free.
        assertEquals("Ball (2).mp4", first("Ball.mp4", "Ball (3).mp4"))
        // The shared storage does not tell upper from lower case.
        assertEquals("Ball (2).mp4", first("BALL.MP4"))
        assertEquals("Ball", GalleryNames.free("Ball", "", listOf("Ball.gif")).first())
    }

    @Test
    fun tries_end() {
        val names = GalleryNames.free("Ball", ".mp4", listOf("Ball (4).mp4")).toList()
        assertEquals(100, names.size)
        assertEquals(listOf("Ball.mp4", "Ball (2).mp4", "Ball (3).mp4", "Ball (5).mp4"), names.take(4))
    }

    @Test
    fun strangeNames_becomeFileNames() {
        assertEquals("a_b_c", GalleryNames.clean("a/b:c"))
        assertEquals("a________b", GalleryNames.clean("a\\*?\"<>|\nb"))
        assertEquals("Frameloop", GalleryNames.clean("..."))
        assertEquals("Frameloop", GalleryNames.clean("   "))
        assertEquals("hidden", GalleryNames.clean(".hidden. "))
        assertEquals("v1.2", GalleryNames.clean("v1.2"))
        assertEquals("Quả bóng nảy 🏀", GalleryNames.clean("Quả bóng nảy 🏀"))
    }

    @Test
    fun longestName_fits() {
        // 40 characters is the longest name of a project; an emoji is two of them.
        val longest = GalleryNames.clean("🏀".repeat(20))
        val name = GalleryNames.frame("$longest (100)", 0, 3)
        assertEquals("🏀".repeat(20) + " (100)_001.png", name)
        assertTrue(name.toByteArray().size <= 255)
        // Also when they were counted as one each.
        assertTrue(GalleryNames.frame("🏀".repeat(40), 9_999, 10_000).toByteArray().size <= 255)
    }

    @Test
    fun frames_countFromOne() {
        assertEquals("Ball_001.png", GalleryNames.frame("Ball", 0, 48))
        assertEquals("Ball_999.png", GalleryNames.frame("Ball", 998, 999))
        assertEquals("Ball_0001.png", GalleryNames.frame("Ball", 0, 1_000))
        assertEquals("Ball_1000.png", GalleryNames.frame("Ball", 999, 1_000))
    }
}
