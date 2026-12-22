package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.SoundClip

/** Where the sounds of a project sit on its frames (spec editor, KB-13; plan T-032). */
object SoundPlacement {
    fun startMillis(frames: List<Frame>, index: Int, rate: FrameRate): Long = 0L

    fun lastFrameIndex(frames: List<Frame>, startIndex: Int, durationMillis: Long, rate: FrameRate): Int = 0

    fun reattach(sounds: List<SoundClip>, before: List<Frame>, after: List<Frame>): List<SoundClip> = sounds

    fun nextVoiceNumber(sounds: List<SoundClip>): Int = 0

    fun clock(millis: Long): String = ""

    fun seconds(millis: Long): Double = 0.0
}
