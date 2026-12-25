package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap

/**
 * The step of the lesson being done (spec editor, KB-18; plan T-039): [step] of [stepCount], from 0. Until the steps
 * are loaded ([loaded]) the texts are empty; [failed] when they could not be, and "Try again" shows,
 * which waits while they load again ([retrying]).
 *
 * [guide] is the red guide of the step, drawn over the frame at [frameIndex] of the timeline. [hasDemo] is whether the
 * step has a "Show me"; while it plays [demoRunning] is true and [demo] is the image to show, null until the first.
 */
data class LessonUi(
    val step: Int,
    val stepCount: Int,
    val title: String = "",
    val instruction: String = "",
    val frameIndex: Int = 0,
    val loaded: Boolean = false,
    val failed: Boolean = false,
    val retrying: Boolean = false,
    val hasDemo: Boolean = false,
    val guide: Bitmap? = null,
    val demoRunning: Boolean = false,
    val demo: Bitmap? = null,
) {
    /** The button of the card says "Finish" there. */
    val isLastStep: Boolean get() = step == stepCount - 1
}
