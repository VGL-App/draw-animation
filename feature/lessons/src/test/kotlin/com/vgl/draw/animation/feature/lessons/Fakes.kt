package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.lessons.content.LessonContent
import com.vgl.draw.animation.core.lessons.content.LessonEntry
import com.vgl.draw.animation.core.lessons.content.LessonFrame
import com.vgl.draw.animation.core.lessons.content.LessonGroup
import com.vgl.draw.animation.core.lessons.content.LessonIndex
import com.vgl.draw.animation.core.lessons.content.LessonLayer
import com.vgl.draw.animation.core.lessons.content.LessonLibraryState
import com.vgl.draw.animation.core.lessons.content.LessonLoadFailure
import com.vgl.draw.animation.core.lessons.content.LessonPack
import com.vgl.draw.animation.core.lessons.content.LessonPackResult
import com.vgl.draw.animation.core.lessons.content.LessonStep
import com.vgl.draw.animation.core.lessons.progress.CompletedLesson
import com.vgl.draw.animation.core.lessons.progress.LessonAttempt
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.core.lessons.progress.LessonProgressStore
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.ProjectKind
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.core.project.repository.NewProject
import com.vgl.draw.animation.core.project.repository.ProjectFailure
import com.vgl.draw.animation.core.project.repository.ProjectListItem
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import com.vgl.draw.animation.core.project.repository.ProjectResult
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectImport
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import com.vgl.draw.animation.feature.lessons.data.LessonOpenResult
import com.vgl.draw.animation.feature.lessons.data.LessonOpener
import com.vgl.draw.animation.feature.lessons.data.LessonResults
import com.vgl.draw.animation.feature.lessons.data.LessonsRepository
import java.io.File
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.yield

const val TEST_VERSION = "v1"

/**
 * A fake repository. [library] counts its collections in [libraryCollects] and returns [libraryFor] of the number of
 * the collection (1 for the first); by default that is [state], which emits nothing while null.
 */
class FakeLessonsRepository : LessonsRepository {
    val state = MutableStateFlow<LessonLibraryState?>(LessonLibraryState.Ready(TEST_VERSION, testIndex()))
    var libraryFor: (Int) -> Flow<LessonLibraryState> = { state.filterNotNull() }
    var libraryCollects = 0
        private set

    val progressState = MutableStateFlow(LessonProgress())

    /** `<version>/<lesson id>` of every call of [thumbnail], in order. */
    val thumbnailCalls = mutableListOf<String>()
    var thumbnailFor: suspend (String) -> ImageBitmap? = { null }

    override fun library(): Flow<LessonLibraryState> {
        libraryCollects++
        return libraryFor(libraryCollects)
    }

    override val progress: Flow<LessonProgress> get() = progressState

    override suspend fun thumbnail(version: String, entry: LessonEntry): ImageBitmap? {
        val key = "$version/${entry.id}"
        thumbnailCalls += key
        return thumbnailFor(key)
    }
}

val testGroups = listOf(
    LessonGroup("basics", "Basics"),
    LessonGroup("motion", "Motion"),
    LessonGroup("characters", "Characters"),
    LessonGroup("effects", "Effects"),
)

/** The 18 lessons, by group then by their order in the group: 5, 4, 5 and 4 (spec lessons, question 1). */
val testLessons = listOf(
    entry("bouncing-ball", "basics", "Bouncing ball", minutes = 5, frames = 12),
    entry("squash-and-stretch", "basics", "Squash and stretch", minutes = 6, frames = 16),
    entry("pendulum", "basics", "Pendulum", minutes = 4, frames = 12),
    entry("ease-in-and-out", "basics", "Ease in and out", minutes = 5, frames = 14),
    entry("flip-book-loop", "basics", "Flip book loop", minutes = 3, frames = 8),
    entry("stick-figure-walk", "motion", "Stick figure walk", minutes = 8, frames = 24),
    entry("blink-and-look", "motion", "Blink and look", minutes = 4, frames = 10),
    entry("jump", "motion", "Jump", minutes = 7, frames = 20),
    entry("falling-leaf", "motion", "Falling leaf", minutes = 6, frames = 18),
    entry("head-turn", "characters", "Head turn", minutes = 8, frames = 12),
    entry("wave-hello", "characters", "Wave hello", minutes = 6, frames = 16),
    entry("run-cycle", "characters", "Run cycle", minutes = 10, frames = 8),
    entry("smile", "characters", "Smile", minutes = 4, frames = 10),
    entry("tail-wag", "characters", "Tail wag", minutes = 5, frames = 12),
    entry("rain", "effects", "Rain", minutes = 5, frames = 12),
    entry("smoke-puff", "effects", "Smoke puff", minutes = 7, frames = 16),
    entry("water-splash", "effects", "Water splash", minutes = 9, frames = 20),
    entry("fireworks", "effects", "Fireworks", minutes = 10, frames = 36),
)

fun entry(id: String, groupId: String, title: String, minutes: Int, frames: Int, steps: Int = 6) = LessonEntry(
    id = id,
    groupId = groupId,
    title = title,
    minutes = minutes,
    frameCount = frames,
    stepCount = steps,
    thumb = "$id/thumb.webp",
    pack = "$id/lesson.zip",
)

fun testIndex(lessons: List<LessonEntry> = testLessons): LessonIndex = LessonIndex(testGroups, lessons)

/**
 * [testLessons] with the groups mixed (one lesson of each group in turn, last group first); the lessons of a group
 * keep their order.
 */
fun mixedLessons(): List<LessonEntry> {
    val byGroup = testGroups.reversed().map { group -> testLessons.filter { it.groupId == group.id } }
    return (0 until byGroup.maxOf { it.size }).flatMap { i -> byGroup.mapNotNull { it.getOrNull(i) } }
}

fun attempt(step: Int, stepCount: Int = 6, version: String = TEST_VERSION) = LessonAttempt(
    contentVersion = version,
    step = step,
    stepCount = stepCount,
    projectId = "00000000-0000-4000-8000-000000000001",
    startedAtMillis = 1_000L,
)

fun cardOf(
    entry: LessonEntry,
    number: Int,
    groupTitle: String,
    done: Boolean = false,
    progress: Float? = null,
    version: String = TEST_VERSION,
) = LessonCardUi(
    lessonId = entry.id,
    thumbnailKey = "$version/${entry.id}",
    groupTitle = groupTitle,
    number = number,
    title = entry.title,
    minutes = entry.minutes,
    frameCount = entry.frameCount,
    done = done,
    progress = progress,
)

/**
 * The whole library as the screen shows it, nothing done: every group, or only [selectedGroup]. [edit] changes single
 * cards.
 */
fun readyState(selectedGroup: String? = null, edit: (LessonCardUi) -> LessonCardUi = { it }): LessonsUiState.Ready {
    val sections = testGroups.map { group ->
        val cards = testLessons.filter { it.groupId == group.id }
            .mapIndexed { i, entry -> edit(cardOf(entry, number = i + 1, groupTitle = group.title)) }
        LessonSectionUi(group.id, group.title, doneCount = cards.count { it.done }, lessonCount = cards.size, cards)
    }
    return LessonsUiState.Ready(
        filters = testGroups.map { LessonFilterUi(it.id, it.title) },
        selectedGroup = selectedGroup,
        sections = sections.filter { selectedGroup == null || it.id == selectedGroup },
    )
}

/**
 * The list of the design images (design/context/LessonsScreen_list_*.md): two groups of two cards, "1 of 5" and
 * "0 of 4", "Bouncing ball" done and "Squash and stretch" with a progress bar filled 100 of 168 dp.
 */
fun designState(): LessonsUiState.Ready {
    val basics = testLessons.filter { it.groupId == "basics" }.take(2)
    val motion = testLessons.filter { it.groupId == "motion" }.take(2)
    return LessonsUiState.Ready(
        filters = testGroups.map { LessonFilterUi(it.id, it.title) },
        selectedGroup = null,
        sections = listOf(
            LessonSectionUi(
                id = "basics",
                title = "Basics",
                doneCount = 1,
                lessonCount = 5,
                cards = listOf(
                    cardOf(basics[0], number = 1, groupTitle = "Basics", done = true),
                    cardOf(basics[1], number = 2, groupTitle = "Basics", progress = 0.6f),
                ),
            ),
            LessonSectionUi(
                id = "motion",
                title = "Motion",
                doneCount = 0,
                lessonCount = 4,
                cards = motion.mapIndexed { i, entry -> cardOf(entry, number = i + 1, groupTitle = "Motion") },
            ),
        ),
    )
}

/** A 168:94 thumbnail like the design's: white paper, a ground line and a ball (context/LessonsScreen_list_*). */
fun fakeThumbnail(): ImageBitmap {
    val image = ImageBitmap(336, 188)
    val canvas = Canvas(image)
    canvas.drawRect(Rect(0f, 0f, 336f, 188f), Paint().apply { color = Color.White })
    canvas.drawRect(Rect(34f, 146f, 302f, 150f), Paint().apply { color = Color(0xFF1A1C22) })
    canvas.drawCircle(Offset(121f, 127f), 21f, Paint().apply { color = Color(0xFF2F6FE0) })
    return image
}

/** Drawing screen and Export flags, on by default. Every other flag is off. */
class FakeFeatureFlags(editor: Boolean = true, export: Boolean = true) : FeatureFlags {
    val editor = MutableStateFlow(editor)
    val export = MutableStateFlow(export)

    override fun enabled(flag: FeatureFlag): Flow<Boolean> = when (flag) {
        FeatureFlag.EDITOR -> editor
        FeatureFlag.EXPORT -> export
        else -> flowOf(false)
    }
}

class RecordingAnalytics : Analytics {
    val events = mutableListOf<AnalyticsEvent>()

    override fun log(event: AnalyticsEvent) {
        events += event
    }
}

/** A fixed project id; [n] from 1. */
fun testProjectId(n: Int): ProjectId = ProjectId("00000000-0000-4000-8000-%012d".format(n))

/**
 * [openFor] answers every call; [calls] are the lesson ids asked for, [versions] their content versions and
 * [startOvers] whether each was to start over.
 */
class FakeLessonOpener : LessonOpener {
    val calls = mutableListOf<String>()
    val versions = mutableListOf<String>()
    val startOvers = mutableListOf<Boolean>()
    var openFor: suspend (String) -> LessonOpenResult = { LessonOpenResult.Ready(testProjectId(1), resumed = false) }

    override suspend fun open(
        version: String,
        index: LessonIndex,
        lessonId: String,
        startOver: Boolean,
    ): LessonOpenResult {
        calls += lessonId
        versions += version
        startOvers += startOver
        return openFor(lessonId)
    }
}

/**
 * The results of a lesson over [store], which keeps its state: a lesson completes once per start. [beforeComplete]
 * runs first in every [complete], and may throw or suspend; [now] is the time of the completion.
 */
class FakeLessonResults(private val store: FakeLessonProgressStore) : LessonResults {
    var projectFor: suspend (ProjectId) -> Project? = { doneProject() }
    var previewFor: suspend (Project) -> ImageBitmap? = { null }
    var beforeComplete: suspend () -> Unit = {}
    var now = 61_000L
    val projectCalls = mutableListOf<ProjectId>()
    val completeCalls = mutableListOf<String>()

    override suspend fun project(id: ProjectId): Project? {
        projectCalls += id
        return projectFor(id)
    }

    override suspend fun preview(project: Project): ImageBitmap? = previewFor(project)

    override suspend fun complete(lessonId: String): Long? {
        completeCalls += lessonId
        beforeComplete()
        return store.complete(lessonId, now)
    }
}

/** A finished lesson project, one frame for each of [holds]. */
fun doneProject(
    holds: List<Int> = List(12) { 1 },
    frameRate: FrameRate = FrameRate.FPS_12,
    aspectRatio: AspectRatio = AspectRatio.PORTRAIT_9_16,
    background: Background = Background.Solid(BackgroundColor.WHITE),
): Project = Project.create(
    id = testProjectId(9),
    name = "Lesson 1 · A name cut when it was made",
    aspectRatio = aspectRatio,
    resolution = Resolution.P720,
    frameRate = frameRate,
    background = background,
    firstLayerName = "Layer",
    nowMillis = 1L,
    kind = ProjectKind.Lesson("bouncing-ball", 5),
).copy(frames = holds.map { Frame(FrameId.random(), it) })

/** Tag of [FakeNative]. */
const val FAKE_NATIVE_TAG = "fake_native"

/** An ad [height] high and as wide as it is given; at 0 dp it takes no space, as a placement switched off. */
@Composable
fun FakeNative(modifier: Modifier, height: Dp = 250.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .testTag(FAKE_NATIVE_TAG),
    )
}

/** What the fakes under [LessonOpener] were asked, in order: "file", "project", "start", "delete", "projects"... */
class CallLog {
    val calls = mutableListOf<String>()
}

/** Projects in memory. [onCall] runs first in every write, and may throw or suspend. */
class FakeProjectStore(private val log: CallLog) : ProjectStore {
    val results = mutableMapOf<ProjectId, ProjectReadResult>()
    val files = mutableMapOf<ProjectId, MutableMap<ProjectFile, ByteArray>>()
    var onCall: suspend (String) -> Unit = {}

    /** Projects with anything on the disk, `project.json` or a file. */
    val onDisk: Set<ProjectId> get() = results.keys + files.keys

    fun project(id: ProjectId): Project = (results.getValue(id) as ProjectReadResult.Ok).project

    fun put(project: Project) {
        results[project.id] = ProjectReadResult.Ok(project)
    }

    private suspend fun call(name: String) {
        log.calls += name
        onCall(name)
    }

    override suspend fun ids(): List<ProjectId> = results.keys.toList()

    override suspend fun read(id: ProjectId): ProjectReadResult = results[id] ?: ProjectReadResult.NotFound

    override suspend fun write(project: Project) {
        call("project")
        put(project)
    }

    override suspend fun readFile(id: ProjectId, file: ProjectFile): ByteArray? = files[id]?.get(file)

    override suspend fun writeFile(id: ProjectId, file: ProjectFile, bytes: ByteArray) {
        files.getOrPut(id) { mutableMapOf() }[file] = bytes
        call("file")
    }

    override suspend fun deleteFile(id: ProjectId, file: ProjectFile) = error("not used")

    override suspend fun delete(id: ProjectId) {
        // As the real store: a cancelled caller cannot delete.
        currentCoroutineContext().ensureActive()
        call("delete")
        results -= id
        files -= id
    }

    override suspend fun deleteIncomplete(): Int = error("not used")

    override suspend fun beginImport(): ProjectImport = error("not used")

    override suspend fun deleteAbandonedImports(): Int = error("not used")
}

/** Only what opening a lesson uses: the list and deleting, over [store]. */
class FakeProjectRepository(private val store: FakeProjectStore, private val log: CallLog) : ProjectRepository {
    var deleteFailure: ProjectFailure? = null

    override val projects: Flow<List<ProjectListItem>> = flow {
        yield()
        log.calls += "cleaned up"
        emit(emptyList())
        awaitCancellation()
    }
    override val createdCount: Flow<Int> get() = error("not used")

    override suspend fun delete(id: ProjectId): ProjectResult<Unit> {
        deleteFailure?.let { return ProjectResult.Failure(it) }
        store.delete(id)
        return ProjectResult.Success(Unit)
    }

    override suspend fun create(request: NewProject): ProjectResult<Project> = error("not used")

    override suspend fun save(project: Project): ProjectResult<Project> = error("not used")

    override suspend fun rename(id: ProjectId, name: String): ProjectResult<Project> = error("not used")

    override suspend fun duplicate(id: ProjectId): ProjectResult<Project> = error("not used")

    override suspend fun saveCells(id: ProjectId, cells: Map<ProjectFile.Cell, ByteArray>): ProjectResult<Project> =
        error("not used")

    override fun refresh() = error("not used")
}

/** Progress in memory. [reads] replaces the first reads, one entry each; then [state] is read. */
class FakeLessonProgressStore(
    private val log: CallLog,
    val state: MutableStateFlow<LessonProgress> = MutableStateFlow(LessonProgress()),
) : LessonProgressStore {
    val reads = ArrayDeque<LessonProgress>()
    var onStart: suspend () -> Unit = {}

    override val progress: Flow<LessonProgress> = flow {
        val first = reads.removeFirstOrNull()
        if (first != null) emit(first)
        emitAll(state)
    }

    override suspend fun start(lessonId: String, attempt: LessonAttempt) {
        log.calls += "start"
        onStart()
        state.update { it.copy(inProgress = it.inProgress + (lessonId to attempt)) }
    }

    override suspend fun setStep(lessonId: String, step: Int): Boolean {
        val attempt = state.value.inProgress[lessonId] ?: return false
        state.update { it.copy(inProgress = it.inProgress + (lessonId to attempt.copy(step = step))) }
        return true
    }

    override suspend fun complete(lessonId: String, nowMillis: Long): Long? {
        val attempt = state.value.inProgress[lessonId] ?: return null
        state.update {
            LessonProgress(
                completed = it.completed + (lessonId to CompletedLesson(attempt.projectId)),
                inProgress = it.inProgress - lessonId,
            )
        }
        return nowMillis - attempt.startedAtMillis
    }
}

/** [packFor] answers [loadPack]; [packCalls] are `<version>/<lesson id>`. */
class FakeLessonContent : LessonContent {
    val packCalls = mutableListOf<String>()
    var packFor: suspend (version: String, lessonId: String) -> LessonPackResult = { _, _ ->
        LessonPackResult.Unavailable(LessonLoadFailure.NETWORK)
    }

    override fun library(): Flow<LessonLibraryState> = error("not used")

    override suspend fun thumbnail(version: String, entry: LessonEntry): File? = error("not used")

    override suspend fun loadPack(version: String, lessonId: String): LessonPackResult {
        packCalls += "$version/$lessonId"
        return packFor(version, lessonId)
    }
}

/**
 * A pack in [dir] with three frames held 1, 2 and 1 ticks, the layers "Ground" and "Ball" (bottom to top), four steps
 * and real cell files whose bytes are "<frame>/<layer>"; the ball of the last frame is an empty cell.
 */
fun testPack(dir: File, lessonId: String, version: String = TEST_VERSION): LessonPack {
    for (frame in 0..2) {
        for (layer in 0..1) {
            if (frame == 2 && layer == 1) continue
            File(dir, "cells/$frame/$layer.png").apply { parentFile!!.mkdirs() }.writeText("$frame/$layer")
        }
    }
    return LessonPack(
        lessonId = lessonId,
        contentVersion = version,
        aspectRatio = "16:9",
        resolution = "720p",
        frameRate = 8,
        background = "blue",
        layers = listOf(LessonLayer("Ground"), LessonLayer("Ball")),
        frames = listOf(LessonFrame(1), LessonFrame(2), LessonFrame(1)),
        steps = List(4) { LessonStep("Step", "Draw", frame = 0, layer = 1, hasGuide = false, demoFrameCount = 0) },
        dir = dir,
    )
}
