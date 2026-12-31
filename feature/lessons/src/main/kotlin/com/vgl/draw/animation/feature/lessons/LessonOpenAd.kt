package com.vgl.draw.animation.feature.lessons

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.vgl.draw.animation.core.project.model.ProjectId
import kotlinx.coroutines.flow.StateFlow

/** What the screen around [rememberLessonOpenGate] may still do. */
internal interface LessonOpenGate {
    /**
     * True while the screen is on its way out, to another screen or the background: its buttons still take taps while
     * it animates away, and must open nothing then. Not state: read it when a tap arrives.
     */
    val leaving: Boolean
}

/**
 * Shows the ad of [startAd], then the lesson of [ready] in the drawing screen (spec lessons, KB-3, KB-6; plans T-052,
 * T-053). [onOpenLesson] opens it and returns false when it did not (the user left meanwhile); [onOpened] or
 * [onNotOpened] follows. [startAd] gives the function that shows the ad, which calls `onFinished` once the ad closed
 * (at once when nothing shows).
 *
 * The ad is asked for once per opening: the id it was asked for is saved, so a recreation while the ad still covers
 * the screen opens the lesson at once; an `onFinished` of the composition left behind then opens nothing.
 */
@Composable
internal fun rememberLessonOpenGate(
    ready: StateFlow<LessonToOpen?>,
    onOpenLesson: (ProjectId) -> Boolean,
    onOpened: () -> Unit,
    onNotOpened: () -> Unit,
    startAd: @Composable (onFinished: () -> Unit) -> () -> Unit,
): LessonOpenGate {
    val currentOnOpenLesson by rememberUpdatedState(onOpenLesson)
    val currentOnOpened by rememberUpdatedState(onOpened)
    val currentOnNotOpened by rememberUpdatedState(onNotOpened)
    var adAskedFor by rememberSaveable { mutableStateOf<String?>(null) }
    // Set when this composition leaves: an onFinished it handed to the ad must not open a lesson then.
    val left = remember { Mark() }
    DisposableEffect(Unit) { onDispose { left.value = true } }
    val openReady: () -> Unit = {
        val lesson = ready.value
        if (lesson != null && !left.value) {
            adAskedFor = null
            if (currentOnOpenLesson(lesson.projectId)) currentOnOpened() else currentOnNotOpened()
        }
    }
    val currentShowAd by rememberUpdatedState(startAd(openReady))
    // On its way out, to another screen or the background. Not merely "below RESUMED", which is also true for the 0.7 s
    // the screen fades in, when it must take taps. A screen left while it fades in stops without a pause.
    val gate = remember { Gate() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { gate.leaving = false }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { gate.leaving = false }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { gate.leaving = true }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { gate.leaving = true }
    LaunchedEffect(ready) {
        // Plain collect: a lesson ready while the app is in the background opens then, so no ad meets the user who
        // comes back.
        ready.collect { lesson ->
            if (lesson == null) return@collect
            val underAd = adAskedFor == lesson.projectId.value
            if (!underAd && !gate.leaving) {
                adAskedFor = lesson.projectId.value
                currentShowAd()
            } else {
                openReady()
            }
        }
    }
    return gate
}

/** A plain field, not state: nothing is drawn from it. */
private class Mark {
    var value = false
}

private class Gate : LessonOpenGate {
    override var leaving = false
}
