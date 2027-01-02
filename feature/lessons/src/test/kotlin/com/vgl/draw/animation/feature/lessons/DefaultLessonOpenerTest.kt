package com.vgl.draw.animation.feature.lessons

import com.vgl.draw.animation.core.lessons.content.LessonLoadFailure
import com.vgl.draw.animation.core.lessons.content.LessonPack
import com.vgl.draw.animation.core.lessons.content.LessonPackResult
import com.vgl.draw.animation.core.lessons.progress.CompletedLesson
import com.vgl.draw.animation.core.lessons.progress.LessonAttempt
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.ProjectKind
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.core.project.repository.ProjectFailure
import com.vgl.draw.animation.core.project.storage.CorruptReason
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.feature.lessons.data.DefaultLessonOpener
import com.vgl.draw.animation.feature.lessons.data.LessonOpenResult
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val WALK = "stick-figure-walk"
private const val BALL = "bouncing-ball"
private const val NOW = 5_000L

/** Unit tests of [DefaultLessonOpener] over stores in memory; the cells of the pack are real files. */
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLessonOpenerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val log = CallLog()
    private val store = FakeProjectStore(log)
    private val projects = FakeProjectRepository(store, log)
    private val progress = FakeLessonProgressStore(log)
    private val logger = RecordingAppLogger()
    private val content = FakeLessonContent().apply {
        packFor = { version, id -> LessonPackResult.Ready(pack(id, version)) }
    }

    private fun pack(id: String, version: String = TEST_VERSION): LessonPack =
        testPack(folder.root.resolve("$version-$id"), id, version)

    private fun TestScope.opener() = DefaultLessonOpener(
        content = content,
        progressStore = progress,
        projectStore = store,
        projects = projects,
        logger = logger,
        ioDispatcher = UnconfinedTestDispatcher(testScheduler),
        clock = { NOW },
        projectName = { number, title -> "Lesson $number · $title" },
    )

    private suspend fun DefaultLessonOpener.open(id: String = WALK, version: String = TEST_VERSION) =
        open(version, testIndex(), id)

    private suspend fun DefaultLessonOpener.startOver() = open(TEST_VERSION, testIndex(), WALK, startOver = true)

    private fun LessonOpenResult.ready(): LessonOpenResult.Ready {
        assertTrue("opened: $this", this is LessonOpenResult.Ready)
        return this as LessonOpenResult.Ready
    }

    private fun assertFailed(result: LessonOpenResult) = assertTrue("$result", result is LessonOpenResult.Failed)

    /** A lesson project on the device with one cell drawn. */
    private fun lessonProject(n: Int, lessonId: String = WALK): Project {
        val project = Project.create(
            id = testProjectId(n),
            name = "Lesson",
            aspectRatio = AspectRatio.PORTRAIT_9_16,
            resolution = Resolution.P720,
            frameRate = FrameRate.FPS_12,
            background = Background.Solid(BackgroundColor.WHITE),
            firstLayerName = "Layer",
            nowMillis = 1L,
            kind = ProjectKind.Lesson(lessonId, 0),
        )
        store.put(project)
        store.files[project.id] = mutableMapOf(cell(project, 0, 0) to "drawn".toByteArray())
        return project
    }

    private fun cell(project: Project, frame: Int, layer: Int) =
        ProjectFile.Cell(project.frames[frame].id, project.layers[layer].id)

    private fun attemptOn(n: Int, step: Int = 2, version: String = TEST_VERSION) =
        attempt(step, version = version).copy(projectId = testProjectId(n).value)

    /** The lesson is in progress in project 3, which reads as broken for [reason]; its cell is still on the device. */
    private fun brokenAttempt(reason: CorruptReason = CorruptReason.INVALID_JSON): BrokenAttempt {
        val project = lessonProject(3)
        store.results[project.id] = ProjectReadResult.Corrupt(null, reason)
        progress.state.value = LessonProgress(inProgress = mapOf(WALK to attemptOn(3)))
        return BrokenAttempt(project, progress.state.value)
    }

    private class BrokenAttempt(val project: Project, val progress: LessonProgress)

    /** Only the project of [attempt] is on the device, with its drawing, and the progress is as it was. */
    private fun assertKept(message: String, attempt: BrokenAttempt) {
        assertEquals(message, setOf(attempt.project.id), store.onDisk)
        val drawn = store.files.getValue(attempt.project.id)[cell(attempt.project, 0, 0)]
        assertEquals(message, "drawn", drawn?.let { String(it) })
        assertEquals(message, attempt.progress, progress.state.value)
    }

    @Test
    fun newLesson_projectFromPack() = runTest {
        val result = opener().open().ready()

        assertFalse(result.resumed)
        val project = store.project(result.projectId)
        assertEquals(AspectRatio.LANDSCAPE_16_9, project.aspectRatio)
        assertEquals(Resolution.P720, project.resolution)
        assertEquals(FrameRate.FPS_8, project.frameRate)
        assertEquals(Background.Solid(BackgroundColor.BLUE), project.background)
        assertEquals(listOf("Ground", "Ball"), project.layers.map { it.name })
        assertTrue(project.layers.all { it.visible })
        assertEquals(listOf(1, 2, 1), project.frames.map { it.hold })
        val written = store.files.getValue(project.id).mapValues { String(it.value) }
        assertEquals(
            mapOf(
                cell(project, 0, 0) to "0/0",
                cell(project, 0, 1) to "0/1",
                cell(project, 1, 0) to "1/0",
                cell(project, 1, 1) to "1/1",
                cell(project, 2, 0) to "2/0",
            ),
            written,
        )
        assertEquals(List(5) { "file" } + listOf("project", "start"), log.calls - "cleaned up")
        assertEquals(
            mapOf(WALK to LessonAttempt(TEST_VERSION, 0, 4, project.id.value, NOW)),
            progress.state.value.inProgress,
        )
        assertEquals(listOf("$TEST_VERSION/$WALK"), content.packCalls)
    }

    @Test
    fun newLesson_name() = runTest {
        // The first lesson of the second group: 6 in the library.
        assertEquals("Lesson 6 · Stick figure walk", store.project(opener().open().ready().projectId).name)

        val long = testIndex(listOf(entry(BALL, "basics", "x".repeat(80), minutes = 1, frames = 1)))
        val name = store.project(opener().open(TEST_VERSION, long, BALL).ready().projectId).name
        assertEquals("Lesson 1 · " + "x".repeat(29), name)
    }

    @Test
    fun newLesson_isLessonKind() = runTest {
        val project = store.project(opener().open().ready().projectId)
        assertEquals(ProjectKind.Lesson(WALK, step = 0), project.kind)
        assertFalse(project.isUserProject)
    }

    @Test
    fun newLesson_afterCleanUp() = runTest {
        opener().open().ready()
        assertEquals("cleaned up", log.calls.first())
    }

    @Test
    fun packUnavailable_nothingWritten() = runTest {
        for (failure in LessonLoadFailure.entries) {
            content.packFor = { _, _ -> LessonPackResult.Unavailable(failure) }
            assertFailed(opener().open())
        }
        assertEquals(emptySet<ProjectId>(), store.onDisk)
        assertEquals(LessonProgress(), progress.state.value)
        assertEquals(emptyList<String>(), log.calls)
    }

    @Test
    fun packValueUnknown_nothingWritten() = runTest {
        val changes = listOf<(LessonPack) -> LessonPack>(
            { it.copy(aspectRatio = "4:3") },
            { it.copy(resolution = "4k") },
            { it.copy(frameRate = 7) },
            { it.copy(background = "red") },
            { it.copy(layers = emptyList()) },
        )
        for (change in changes) {
            content.packFor = { _, id -> LessonPackResult.Ready(change(pack(id))) }
            assertFailed(opener().open())
        }
        assertFailed(opener().open("not-listed"))
        assertEquals(emptySet<ProjectId>(), store.onDisk)
        assertEquals(LessonProgress(), progress.state.value)
    }

    @Test
    fun writeFails_projectDeleted() = runTest {
        for (call in listOf("file", "project")) {
            store.onCall = { if (it == call) throw IOException("disk") }
            assertFailed(opener().open())
            assertEquals("after $call", emptySet<ProjectId>(), store.onDisk)
        }
        store.onCall = {}
        for (error in listOf(IOException("disk"), IllegalArgumentException("attempt"))) {
            progress.onStart = { throw error }
            assertFailed(opener().open())
            assertEquals("after start", emptySet<ProjectId>(), store.onDisk)
        }
        assertEquals(LessonProgress(), progress.state.value)
    }

    @Test
    fun cancel_projectDeleted() = runTest {
        store.onCall = { if (it == "file") awaitCancellation() }
        val job = launch { opener().open() }
        runCurrent()
        assertEquals("a cell is being written", 1, store.onDisk.size)
        job.cancel()
        job.join()
        assertEquals(emptySet<ProjectId>(), store.onDisk)
        assertEquals(LessonProgress(), progress.state.value)
    }

    @Test
    fun cancelDuringStart_projectKept() = runTest {
        val gate = CompletableDeferred<Unit>()
        progress.onStart = { gate.await() }
        val job = launch { opener().open() }
        runCurrent()
        assertEquals("start", log.calls.last())
        job.cancel()
        gate.complete(Unit)
        job.join()
        val attempt = progress.state.value.inProgress.getValue(WALK)
        assertEquals(setOf(ProjectId(attempt.projectId)), store.onDisk)
        assertTrue(store.read(ProjectId(attempt.projectId)) is ProjectReadResult.Ok)
    }

    @Test
    fun cancelThenOpen_oneProject() = runTest {
        val opener = opener()
        val gate = CompletableDeferred<Unit>()
        // The first opening holds the lock in a write that cannot be interrupted.
        store.onCall = { if (it == "file") withContext(NonCancellable) { gate.await() } }
        val first = launch { opener.open() }
        runCurrent()
        first.cancel()
        val second = async { opener.open() }
        runCurrent()
        assertFalse(second.isCompleted)
        gate.complete(Unit)
        val result = second.await().ready()
        assertEquals(setOf(result.projectId), store.onDisk)
        assertEquals(result.projectId.value, progress.state.value.inProgress.getValue(WALK).projectId)
        assertEquals(1, log.calls.count { it == "start" })
    }

    @Test
    fun cancelledLoad_otherLessonOpens() = runTest {
        val opener = opener()
        val gate = CompletableDeferred<Unit>()
        content.packFor = { version, id ->
            if (id == WALK) withContext(NonCancellable) { gate.await() }
            LessonPackResult.Ready(pack(id, version))
        }
        val first = launch { opener.open(WALK) }
        runCurrent()
        first.cancel()
        val result = opener.open(BALL).ready()
        assertFalse("the first load still waits", first.isCompleted)
        gate.complete(Unit)
        first.join()
        assertEquals(setOf(result.projectId), store.onDisk)
        assertEquals(setOf(BALL), progress.state.value.inProgress.keys)
    }

    @Test
    fun startedDuringLoad_sameProject() = runTest {
        content.packFor = { version, id ->
            lessonProject(3)
            progress.state.value = LessonProgress(inProgress = mapOf(WALK to attemptOn(3)))
            LessonPackResult.Ready(pack(id, version))
        }
        assertEquals(LessonOpenResult.Ready(testProjectId(3), resumed = true), opener().open())
        assertEquals(emptyList<String>(), log.calls)
    }

    @Test
    fun inProgress_sameProject() = runTest {
        val project = lessonProject(3)
        val before = LessonProgress(inProgress = mapOf(WALK to attemptOn(3, step = 2)))
        progress.state.value = before

        assertEquals(LessonOpenResult.Ready(project.id, resumed = true), opener().open())
        assertEquals(emptyList<String>(), content.packCalls)
        assertEquals(emptyList<String>(), log.calls)
        assertEquals(before, progress.state.value)
        assertEquals("drawn", String(store.files.getValue(project.id).getValue(cell(project, 0, 0))))
    }

    @Test
    fun inProgress_keepsItsVersion() = runTest {
        lessonProject(3)
        progress.state.value = LessonProgress(inProgress = mapOf(WALK to attemptOn(3, version = "v1")))
        assertTrue(opener().open(version = "v2").ready().resumed)
        assertEquals("v1", progress.state.value.inProgress.getValue(WALK).contentVersion)
        assertEquals(emptyList<String>(), content.packCalls)
    }

    @Test
    fun inProgress_projectGone_startsAgain() = runTest {
        progress.state.value = LessonProgress(inProgress = mapOf(WALK to attemptOn(3, step = 2)))
        val result = opener().open().ready()
        assertFalse(result.resumed)
        assertNotEquals(testProjectId(3), result.projectId)
        val attempt = progress.state.value.inProgress.getValue(WALK)
        assertEquals(0, attempt.step)
        assertEquals(result.projectId.value, attempt.projectId)
    }

    @Test
    fun inProgress_unreadable_fails() = runTest {
        val before = LessonProgress(inProgress = mapOf(WALK to attemptOn(3)))
        progress.state.value = before
        for (unreadable in listOf(
            ProjectReadResult.Corrupt(null, CorruptReason.UNREADABLE_FILE),
            ProjectReadResult.NewerVersion(99, null),
        )) {
            store.results[testProjectId(3)] = unreadable
            assertFailed(opener().open())
            assertEquals(unreadable, store.results[testProjectId(3)])
        }
        assertEquals(before, progress.state.value)
        assertEquals(emptyList<String>(), log.calls)
        assertEquals(emptyList<String>(), content.packCalls)
    }

    @Test
    fun progressReadLate_attemptKept() = runTest {
        val project = lessonProject(3)
        val before = LessonProgress(inProgress = mapOf(WALK to attemptOn(3)))
        progress.state.value = before
        // The first look and the one after the download read nothing; the one before the start sees the attempt.
        progress.reads += listOf(LessonProgress(), LessonProgress())

        assertEquals(LessonOpenResult.Ready(project.id, resumed = true), opener().open())
        assertTrue("a project was built", "project" in log.calls)
        assertEquals(setOf(project.id), store.onDisk)
        assertFalse("start" in log.calls)
        assertEquals(before, progress.state.value)
    }

    @Test
    fun done_startsAgain() = runTest {
        val old = lessonProject(3)
        val done = mapOf(WALK to CompletedLesson(old.id.value))
        progress.state.value = LessonProgress(completed = done)

        // The start fails: the old animation stays.
        progress.onStart = { throw IOException("disk") }
        assertFailed(opener().open())
        assertEquals(setOf(old.id), store.onDisk)

        progress.onStart = {}
        log.calls.clear()
        val result = opener().open().ready()
        assertFalse(result.resumed)
        assertEquals(setOf(result.projectId), store.onDisk)
        assertEquals(listOf("start", "delete"), log.calls.takeLast(2))
        assertEquals(done, progress.state.value.completed)
        assertEquals(0, progress.state.value.inProgress.getValue(WALK).step)
    }

    @Test
    fun done_oldProjectNotDeleted_stillOpens() = runTest {
        lessonProject(3)
        progress.state.value = LessonProgress(completed = mapOf(WALK to CompletedLesson(testProjectId(3).value)))
        projects.deleteFailure = ProjectFailure.WRITE_FAILED
        val result = opener().open().ready()
        assertEquals(result.projectId.value, progress.state.value.inProgress.getValue(WALK).projectId)
        assertNull(progress.state.value.inProgress[BALL])
    }

    @Test
    fun inProgress_broken_toldAndKept() = runTest {
        for (reason in CorruptReason.entries - CorruptReason.UNREADABLE_FILE) {
            val before = brokenAttempt(reason)
            assertEquals("$reason", LessonOpenResult.Broken, opener().open())
            assertKept("$reason", before)
            assertEquals(ProjectReadResult.Corrupt(null, reason), store.results[testProjectId(3)])
        }
        assertEquals(emptyList<String>(), log.calls)
        assertEquals(emptyList<String>(), content.packCalls)
    }

    @Test
    fun startOver_newProject_thenOldDeleted() = runTest {
        brokenAttempt()
        val result = opener().startOver().ready()
        assertFalse(result.resumed)
        assertNotEquals(testProjectId(3), result.projectId)
        assertEquals(setOf(result.projectId), store.onDisk)
        assertEquals(
            mapOf(WALK to LessonAttempt(TEST_VERSION, 0, 4, result.projectId.value, NOW)),
            progress.state.value.inProgress,
        )
        assertEquals(listOf("start", "delete"), log.calls.takeLast(2))
    }

    /** Each case also shows that the opening got as far as its error: stopping earlier keeps the project as well. */
    @Test
    fun startOver_fails_oldKept() = runTest {
        val before = brokenAttempt()
        val opener = opener()
        val goodPack = content.packFor

        content.packFor = { _, _ -> LessonPackResult.Unavailable(LessonLoadFailure.NETWORK) }
        assertFailed(opener.startOver())
        assertEquals("the pack was asked for", 1, content.packCalls.size)
        assertKept("no pack", before)
        content.packFor = goodPack

        store.onCall = { if (it == "file") throw IOException("disk") }
        assertFailed(opener.startOver())
        assertTrue("a cell was written", "file" in log.calls)
        assertKept("cell not written", before)

        store.onCall = { if (it == "file") awaitCancellation() }
        val job = launch { opener.startOver() }
        runCurrent()
        assertEquals("the new project is being written", 2, store.onDisk.size)
        job.cancel()
        job.join()
        assertKept("cancelled", before)
        store.onCall = {}

        progress.onStart = { throw IOException("disk") }
        assertFailed(opener.startOver())
        assertTrue("the lesson was being started", "start" in log.calls)
        assertKept("not started", before)
        progress.onStart = {}

        val result = opener.startOver().ready()
        assertEquals("without an error", setOf(result.projectId), store.onDisk)
    }

    @Test
    fun startOver_readableAgain_resumes() = runTest {
        val resumed = LessonOpenResult.Ready(testProjectId(3), resumed = true)
        store.put(brokenAttempt().project)
        assertEquals("at the first look", resumed, opener().startOver())
        assertEquals(emptyList<String>(), content.packCalls)

        val before = brokenAttempt()
        content.packFor = { version, id ->
            store.put(before.project)
            LessonPackResult.Ready(pack(id, version))
        }
        assertEquals("after the download", resumed, opener().startOver())
        assertEquals(1, content.packCalls.size)
        assertKept("resumed", before)
        assertEquals("nothing started, nothing deleted", emptyList<String>(), log.calls)
    }

    @Test
    fun startOver_changesWhileBuilding_oldKept() = runTest {
        for (readable in listOf(true, false)) {
            val before = brokenAttempt()
            val change = if (readable) {
                ProjectReadResult.Ok(before.project)
            } else {
                ProjectReadResult.Corrupt(null, CorruptReason.UNREADABLE_FILE)
            }
            log.calls.clear()
            store.onCall = { if (it == "project") store.results[testProjectId(3)] = change }
            val result = opener().startOver()
            if (readable) {
                assertEquals(LessonOpenResult.Ready(testProjectId(3), resumed = true), result)
            } else {
                assertFailed(result)
            }
            assertTrue("a project was built", "project" in log.calls)
            assertFalse("start" in log.calls)
            assertKept("readable=$readable", before)
        }
    }

    @Test
    fun startOver_cancelDuringStart_newKept() = runTest {
        brokenAttempt()
        val gate = CompletableDeferred<Unit>()
        progress.onStart = { gate.await() }
        val job = launch { opener().startOver() }
        runCurrent()
        assertEquals("start", log.calls.lastOrNull())
        assertEquals("the broken project waits for the start", 2, store.onDisk.size)
        job.cancel()
        gate.complete(Unit)
        job.join()
        val started = ProjectId(progress.state.value.inProgress.getValue(WALK).projectId)
        assertNotEquals(testProjectId(3), started)
        assertEquals(setOf(started), store.onDisk)
        assertTrue(store.read(started) is ProjectReadResult.Ok)
    }

    @Test
    fun progressReadLate_broken_told() = runTest {
        val before = brokenAttempt()
        // As in progressReadLate_attemptKept: only the look before the start sees the attempt.
        progress.reads += listOf(LessonProgress(), LessonProgress())
        assertEquals(LessonOpenResult.Broken, opener().open())
        assertTrue("a project was built", "project" in log.calls)
        assertFalse("start" in log.calls)
        assertKept("told", before)
    }

    @Test
    fun startOver_unreadableOrNewer_fails() = runTest {
        val before = brokenAttempt()
        for (intact in listOf(
            ProjectReadResult.Corrupt(null, CorruptReason.UNREADABLE_FILE),
            ProjectReadResult.NewerVersion(99, null),
        )) {
            store.results[testProjectId(3)] = intact
            assertFailed(opener().startOver())
            assertKept("$intact", before)
        }
        assertEquals(emptyList<String>(), log.calls)
        assertEquals(emptyList<String>(), content.packCalls)

        // Control: the same call starts over once the file is read and broken.
        brokenAttempt()
        assertFalse(opener().startOver().ready().resumed)
    }

    @Test
    fun startOver_oldNotDeleted_stillOpens() = runTest {
        brokenAttempt()
        projects.deleteFailure = ProjectFailure.WRITE_FAILED
        val result = opener().startOver().ready()
        assertEquals(result.projectId.value, progress.state.value.inProgress.getValue(WALK).projectId)
        val warning = logger.entries.single { it.level == LogLevel.WARN }
        assertEquals("open: broken project not deleted WRITE_FAILED", warning.message)
    }

    @Test
    fun startOver_afterDone_bothOldProjectsDeleted() = runTest {
        val done = mapOf(WALK to CompletedLesson(lessonProject(4).id.value))
        val before = brokenAttempt().progress
        progress.state.value = before.copy(completed = done)
        val result = opener().startOver().ready()
        assertEquals(setOf(result.projectId), store.onDisk)
        assertEquals(done, progress.state.value.completed)
        assertEquals(result.projectId.value, progress.state.value.inProgress.getValue(WALK).projectId)
    }

    /** KB-4 from end to end: a new lesson, left at step 3 of 4 with a stroke, shows its bar and opens there again. */
    @Test
    fun leaveAtStepThree_reopensThere() = runTest {
        val first = opener().open().ready()
        val project = store.project(first.projectId)
        // What the drawing screen saves (T-020, T-039).
        store.files.getValue(project.id)[cell(project, 0, 1)] = "drawn".toByteArray()
        progress.setStep(WALK, 2)
        assertEquals(0.75f, progress.state.value.inProgress.getValue(WALK).fraction, 0.001f)

        // A new process.
        assertEquals(LessonOpenResult.Ready(project.id, resumed = true), opener().open())
        assertEquals(2, progress.state.value.inProgress.getValue(WALK).step)
        assertEquals("drawn", String(store.files.getValue(project.id).getValue(cell(project, 0, 1))))
        assertEquals(1, content.packCalls.size)
        assertEquals(setOf(project.id), store.onDisk)
    }
}
