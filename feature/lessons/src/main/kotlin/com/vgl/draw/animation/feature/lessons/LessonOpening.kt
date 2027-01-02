package com.vgl.draw.animation.feature.lessons

import androidx.lifecycle.SavedStateHandle
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.lessons.content.LessonEntry
import com.vgl.draw.animation.core.lessons.content.LessonIndex
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.lessons.data.LessonOpenResult
import com.vgl.draw.animation.feature.lessons.data.LessonOpener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

private const val TAG = "Lessons"
private const val KEY_READY_PROJECT = "ready_project"
private const val KEY_READY_LESSON = "ready_lesson"
private const val KEY_READY_GROUP = "ready_group"
private const val KEY_READY_RESUMED = "ready_resumed"

/**
 * Opens lessons, one at a time (spec lessons, KB-3 to KB-6; plans T-052, T-053), for the ViewModel of every screen a
 * lesson opens from: [opening] is the dialog, and [ready] the lesson to show once its project is on the device. [ready]
 * is state, kept in [savedState], and not a one-time effect: turning the phone, or the system stopping the app under
 * the ad, loses neither the lesson nor its event. [scope] is the ViewModel's.
 */
internal class LessonOpening(
    private val savedState: SavedStateHandle,
    private val opener: LessonOpener,
    featureFlags: FeatureFlags,
    private val analytics: Analytics,
    private val logger: AppLogger,
    private val scope: CoroutineScope,
) {
    private val _opening = MutableStateFlow<LessonOpeningUi?>(null)

    /** The dialog of the lesson being opened; null without one. Stays until [onOpened]. */
    val opening: StateFlow<LessonOpeningUi?> = _opening.asStateFlow()

    private val _ready = MutableStateFlow(restoreReady())

    /** The lesson to show in the drawing screen; the screen calls [onOpened] once it did. */
    val ready: StateFlow<LessonToOpen?> = _ready.asStateFlow()

    private val comingSoonChannel = Channel<Unit>(Channel.BUFFERED)

    /** Once per lesson asked for while the drawing screen is off (spec lessons, KB-10). */
    val comingSoon: Flow<Unit> = comingSoonChannel.receiveAsFlow()

    /** The editor flag at this moment, read when a lesson is asked for. */
    private var editorEnabled = false
    private var openJob: Job? = null

    init {
        scope.launch { featureFlags.enabled(FeatureFlag.EDITOR).collect { editorEnabled = it } }
    }

    /**
     * Opens [lessonId] of the list [version], [index]. Does nothing while another one is opening, waits to show, or
     * has its error on screen, and for a lesson the list does not have.
     */
    fun open(version: String, index: LessonIndex, lessonId: String) {
        if (_opening.value != null || _ready.value != null) return
        index.entry(lessonId)?.let { start(version, index, it) }
    }

    /** "Try again" on the error dialog, which stays when a newer list no longer has the lesson. */
    fun retry(version: String, index: LessonIndex) {
        val failed = _opening.value as? LessonOpeningUi.Failed ?: return
        index.entry(failed.lessonId)?.let { start(version, index, it) }
    }

    /**
     * "Start over" on the dialog of a broken drawing, the only state it works from: the lesson starts again at its
     * first step. The dialog stays when a newer list no longer has the lesson, as for [retry].
     */
    fun startOver(version: String, index: LessonIndex) {
        val broken = _opening.value as? LessonOpeningUi.Broken ?: return
        val entry = index.entry(broken.lessonId) ?: return
        logger.info(TAG, "open: start over")
        start(version, index, entry, startOver = true)
    }

    /**
     * Back or "Cancel" on the dialog: closes it at once, without waiting for the work to stop (a network read stops
     * only when it times out). Does nothing once the lesson is ready.
     */
    fun cancel() {
        if (_ready.value != null) return
        if (_opening.value is LessonOpeningUi.Opening) logger.info(TAG, "open: cancelled")
        openJob?.cancel()
        openJob = null
        _opening.value = null
    }

    /** The drawing screen took over. Only the first call for a lesson has an effect. */
    fun onOpened() {
        val opened = _ready.value ?: return
        setReady(null)
        _opening.value = null
        analytics.log(
            AnalyticsEvent(
                LessonsViewModel.EVENT_LESSON_START,
                mapOf(
                    LessonsViewModel.PARAM_LESSON_ID to opened.lessonId,
                    LessonsViewModel.PARAM_GROUP to opened.group,
                    LessonsViewModel.PARAM_RESUMED to opened.resumed.toString(),
                ),
            ),
        )
    }

    /** The user left the screen meanwhile: the lesson stays in progress for the next tap, and nothing is logged. */
    fun onNotOpened() {
        if (_ready.value == null) return
        logger.info(TAG, "open: screen left")
        setReady(null)
        _opening.value = null
    }

    private fun start(version: String, index: LessonIndex, entry: LessonEntry, startOver: Boolean = false) {
        if (!editorEnabled) {
            logger.info(TAG, "open: editor off")
            // After "Try again" or "Start over": the dialog leaves, so the message shows.
            _opening.value = null
            comingSoonChannel.trySend(Unit)
            return
        }
        logger.info(TAG, "open: started")
        _opening.value = LessonOpeningUi.Opening(entry.id, entry.title)
        openJob = scope.launch {
            val result = opener.open(version, index, entry.id, startOver)
            // Cancelled while the opener could not stop: another lesson may be opening by now.
            ensureActive()
            when (result) {
                is LessonOpenResult.Ready -> {
                    logger.info(TAG, "open: ready resumed=${result.resumed}")
                    setReady(LessonToOpen(result.projectId, entry.id, entry.groupId, result.resumed))
                }
                LessonOpenResult.Broken -> {
                    logger.warn(TAG, "open: broken")
                    _opening.value = LessonOpeningUi.Broken(entry.id, entry.title)
                }
                is LessonOpenResult.Failed -> {
                    logger.warn(TAG, "open: failed ${result.reason}")
                    _opening.value = LessonOpeningUi.Failed(entry.id, entry.title)
                }
            }
        }
    }

    /** Field by field: [ProjectId] is a value class and cannot go into a Bundle. */
    private fun setReady(lesson: LessonToOpen?) {
        savedState[KEY_READY_PROJECT] = lesson?.projectId?.value
        savedState[KEY_READY_LESSON] = lesson?.lessonId
        savedState[KEY_READY_GROUP] = lesson?.group
        savedState[KEY_READY_RESUMED] = lesson?.resumed
        _ready.value = lesson
    }

    private fun restoreReady(): LessonToOpen? {
        val projectId = savedState.get<String>(KEY_READY_PROJECT)?.let(ProjectId::parseOrNull) ?: return null
        return LessonToOpen(
            projectId = projectId,
            lessonId = savedState[KEY_READY_LESSON] ?: return null,
            group = savedState[KEY_READY_GROUP] ?: return null,
            resumed = savedState[KEY_READY_RESUMED] ?: return null,
        )
    }
}
