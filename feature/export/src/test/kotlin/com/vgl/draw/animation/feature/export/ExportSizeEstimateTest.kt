package com.vgl.draw.animation.feature.export

import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.model.SoundClipId
import com.vgl.draw.animation.core.project.model.SoundType
import com.vgl.draw.animation.feature.export.data.ExportSizeEstimate
import com.vgl.draw.animation.feature.export.model.ExportFormat
import org.junit.Assert.assertEquals
import org.junit.Test

/** The files count twice: they are copied into the gallery before the temporary ones go (plan T-045). */
class ExportSizeEstimateTest {
    private val project = sampleProject()

    private fun bytes(format: ExportFormat, resolution: Resolution = Resolution.P1080, frames: Int = 48): Long =
        ExportSizeEstimate.bytes(
            sampleProject(frames),
            defaultOptions().copy(format = format, resolution = resolution),
        )

    @Test
    fun mp4_fromBitRateAndDuration() {
        // 4 s of 8 Mbit/s and 128 kbit/s.
        assertEquals(2 * 4_064_000L, bytes(ExportFormat.MP4))
        assertEquals(2 * 2_564_000L, bytes(ExportFormat.MP4, Resolution.P720))
        assertEquals(4 * 4_064_000L, bytes(ExportFormat.MP4, frames = 96))
        // A frame held twice lasts twice as long.
        val held = sampleProject(holds = List(24) { 2 })
        assertEquals(2 * 4_064_000L, ExportSizeEstimate.bytes(held, defaultOptions()))
    }

    @Test
    fun mp4_withDecodedSounds() {
        val clip = SoundClip(
            id = SoundClipId("00000000-0000-0000-0003-000000000001"),
            type = SoundType.MUSIC,
            title = "Pop",
            fileExtension = "m4a",
            startFrameId = null,
            durationMillis = 2_000L,
            effectSource = null,
        )
        // 2 s of 44 100 samples of 4 bytes, only for the MP4.
        val withSound = project.copy(sounds = listOf(clip))
        assertEquals(2 * 4_064_000L + 352_800L, ExportSizeEstimate.bytes(withSound, defaultOptions()))
        val gif = defaultOptions().copy(format = ExportFormat.GIF)
        assertEquals(ExportSizeEstimate.bytes(project, gif), ExportSizeEstimate.bytes(withSound, gif))
    }

    @Test
    fun images_fromPixels() {
        val pixels = 1_080L * 1_920 * 48
        assertEquals(2 * pixels / 10, bytes(ExportFormat.GIF))
        assertEquals(2 * pixels / 10, bytes(ExportFormat.TRANSPARENT_GIF))
        assertEquals(2 * pixels / 4, bytes(ExportFormat.PNG_SEQUENCE))
        assertEquals(2 * 720L * 1_280 * 48 / 4, bytes(ExportFormat.PNG_SEQUENCE, Resolution.P720))
        assertEquals(4 * pixels / 4, bytes(ExportFormat.PNG_SEQUENCE, frames = 96))
    }
}
