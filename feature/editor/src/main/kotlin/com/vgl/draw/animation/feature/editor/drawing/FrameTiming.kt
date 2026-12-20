package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate

// Empty skeleton of plan T-031, step 3: the tests compile and fail at their assertions.

/** The holds of the "Hold frame" sheet: 1× to 4×, as `project.json` allows (plan T-031). */
val HoldRange: IntRange = 1..4

/** How long [frames] play at [rate], in seconds (plan T-031). */
fun playSeconds(frames: List<Frame>, rate: FrameRate): Double = 0.0

/** The hold shared by every frame of [ids], null when they differ or none is given (plan T-031). */
fun commonHold(frames: List<Frame>, ids: Set<FrameId>): Int? = null

/** [frames] with the frames of [ids] held [hold] times (plan T-031). */
fun withHold(frames: List<Frame>, ids: Set<FrameId>, hold: Int): List<Frame> = frames
