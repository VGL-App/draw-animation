package com.vgl.draw.animation.feature.export.encode

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.io.IOException
import java.nio.BufferOverflowException
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import kotlin.coroutines.cancellation.CancellationException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.ShadowMediaCodec
import org.robolectric.shadows.ShadowMediaCodecList

@RunWith(AndroidJUnit4::class)
class CodecPortsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @After
    fun forgetCodecs() {
        ShadowMediaCodec.clearCodecs()
        ShadowMediaCodecList.reset()
    }

    @Test
    fun androidErrors_areIOException() {
        for (error in listOf(IllegalStateException("codec"), IllegalArgumentException("format"))) {
            val thrown = assertThrows(IOException::class.java) { codecCall { throw error } }
            assertEquals(error, thrown.cause)
        }
        assertThrows(CancellationException::class.java) { codecCall { throw CancellationException("stop") } }
        assertEquals(3, codecCall { 3 })
    }

    /** A codec whose buffers are not laid out as expected: an export that failed, not a crash. */
    @Test
    fun bufferErrors_areIOException() {
        for (error in listOf(BufferOverflowException(), BufferUnderflowException())) {
            val thrown = assertThrows(IOException::class.java) { codecCall { throw error } }
            assertEquals(error, thrown.cause)
        }
    }

    @Test
    fun sizeNotSupported_isItsOwnError() {
        val error = assertThrows(VideoSizeNotSupportedException::class.java) {
            AndroidEncoder.requireVideo(1080, 1920, 12)
        }
        assertEquals(1080 to 1920, error.width to error.height)
    }

    /** Apart from the test above: Android reads the list of encoders only once. */
    @Test
    fun landscapeEncoder_takesPortraitToo() {
        addVideoEncoder()

        AndroidEncoder.requireVideo(1080, 1920, 12)
    }

    @Test
    fun encoderFails_sizeIsTheErrorOnlyWhenTurned() {
        val failure = IOException("configure")

        val turned = assertThrows(VideoSizeNotSupportedException::class.java) {
            AndroidEncoder.sizeCall(turned = true, 1080, 1920) { throw failure }
        }
        val other = assertThrows(IOException::class.java) {
            AndroidEncoder.sizeCall(turned = false, 1080, 1920) { throw failure }
        }

        assertEquals(1080 to 1920, turned.width to turned.height)
        assertEquals(failure, turned.cause)
        assertEquals(failure, other)
    }

    @Test
    fun soundEncoder_formatSamplesEnd() {
        ShadowMediaCodec.addEncoder(MediaFormat.MIMETYPE_AUDIO_AAC, copyingCodec())

        AndroidEncoder.sound().use { encoder ->
            val times = mutableListOf<Long>()
            val sizes = mutableListOf<Int>()
            var formats = 0
            var flags = 0

            fun poll() {
                while (flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM == 0) {
                    when (val output = encoder.poll(0L) ?: return) {
                        is EncoderOutput.Format -> formats++
                        is EncoderOutput.Sample -> {
                            flags = output.info.flags
                            assertEquals(output.info.size, output.data.remaining())
                            if (output.info.size > 0) {
                                times += output.info.presentationTimeUs
                                sizes += output.info.size
                            }
                        }
                    }
                }
            }
            for (i in 0 until 3) {
                assertTrue(encoder.offerPcm(i * 1_000L, ShortArray(2 * 1_024) { 7 }, 1_024))
                poll()
            }
            assertTrue(encoder.offerEnd(3_000L))
            poll()

            assertEquals(1, formats)
            assertEquals(listOf(0L, 1_000L, 2_000L), times)
            assertEquals(List(3) { 4_096 }, sizes)
            assertTrue(flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0)
        }
    }

    /** Robolectric has no input images, which is this very case. */
    @Test
    fun noInputImage_isIOException() {
        addVideoEncoder()
        ShadowMediaCodec.addEncoder(MediaFormat.MIMETYPE_VIDEO_AVC, copyingCodec())

        AndroidEncoder.video(720, 720, 12).use { encoder ->
            assertThrows(IOException::class.java) { encoder.offerImage(0L) {} }
        }
    }

    @Test
    fun soundReader_noAudioTrack_isIOException() {
        val file = File(tmp.root, "sound.src").apply { writeText("not a sound") }

        assertThrows(IOException::class.java) { AndroidSoundReader.open(file) }
    }

    @Test
    @Config(shadows = [MuxerThatCannotStop::class])
    fun muxerClose_stopThrows_releasedAnyway() {
        MuxerThatCannotStop.releases = 0
        val muxer = MediaMuxer(File(tmp.root, "out.mp4").path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        AndroidMuxer(muxer).close()

        assertEquals(2, MuxerThatCannotStop.releases)
    }

    private fun addVideoEncoder() {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 1920, 1080)
        val capabilities = MediaCodecInfoBuilder.CodecCapabilitiesBuilder.newBuilder()
            .setMediaFormat(format)
            .setIsEncoder(true)
            .setProfileLevels(
                arrayOf(
                    MediaCodecInfo.CodecProfileLevel().apply {
                        profile = MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline
                        level = MediaCodecInfo.CodecProfileLevel.AVCLevel4
                    },
                ),
            )
            .setColorFormats(intArrayOf(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible))
            .build()
        ShadowMediaCodecList.addCodec(
            MediaCodecInfoBuilder.newBuilder().setName("test.avc.encoder").setIsEncoder(true)
                .setCapabilities(capabilities).build(),
        )
    }

    private fun copyingCodec() = ShadowMediaCodec.CodecConfig(8_192, 8_192) { input: ByteBuffer, output: ByteBuffer ->
        output.put(input)
    }

    /** `release()` of a started muxer that cannot stop: throws once, as Android does. */
    @Implements(MediaMuxer::class)
    class MuxerThatCannotStop {
        @Implementation
        fun release() {
            releases++
            if (releases == 1) throw IllegalStateException("Failed to stop the muxer")
        }

        companion object {
            var releases = 0
        }
    }
}
