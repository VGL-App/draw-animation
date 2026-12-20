package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate

/** The holds of the "Hold frame" sheet: 1× to 4×, as `project.json` allows (plan T-031). */
val HoldRange: IntRange = 1..4

/** How long [frames] play at [rate], in seconds: a frame held 3× takes three beats (plan T-031). */
fun playSeconds(frames: List<Frame>, rate: FrameRate): Double = frames.sumOf { it.hold } / rate.fps.toDouble()

/** The hold shared by every frame of [ids], null when they differ or none is given (plan T-031). */
fun commonHold(frames: List<Frame>, ids: Set<FrameId>): Int? =
    frames.filter { it.id in ids }.map { it.hold }.distinct().singleOrNull()

/** [frames] with the frames of [ids] held [hold] times, brought into [HoldRange] (plan T-031). */
fun withHold(frames: List<Frame>, ids: Set<FrameId>, hold: Int): List<Frame> {
    val limited = hold.coerceIn(HoldRange)
    return frames.map { if (it.id in ids && it.hold != limited) it.copy(hold = limited) else it }
}
