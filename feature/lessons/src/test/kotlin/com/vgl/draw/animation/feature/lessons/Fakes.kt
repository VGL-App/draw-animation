package com.vgl.draw.animation.feature.lessons

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import com.vgl.draw.animation.core.lessons.content.LessonEntry
import com.vgl.draw.animation.core.lessons.content.LessonGroup
import com.vgl.draw.animation.core.lessons.content.LessonIndex
import com.vgl.draw.animation.core.lessons.content.LessonLibraryState
import com.vgl.draw.animation.core.lessons.progress.LessonAttempt
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.feature.lessons.data.LessonsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull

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
