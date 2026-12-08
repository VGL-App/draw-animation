package com.vgl.draw.animation.feature.settings

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.backup.BackupExportResult
import com.vgl.draw.animation.core.project.backup.ProjectBackup
import com.vgl.draw.animation.core.project.backup.RestoreProgress
import com.vgl.draw.animation.core.project.backup.RestoreResult
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.core.project.repository.NewProject
import com.vgl.draw.animation.core.project.repository.ProjectListItem
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import com.vgl.draw.animation.core.project.repository.ProjectResult
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.feature.settings.data.DefaultSettingsBackupRepository
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * [DefaultSettingsBackupRepository] over a fake [ProjectBackup] and a fake [ProjectRepository] (plan T-017, section
 * 4). Robolectric, because the target is parsed to a [Uri].
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DefaultSettingsBackupRepositoryTest {
    private val backup = RecordingProjectBackup()
    private val projects = ListProjectRepository()
    private val repository = DefaultSettingsBackupRepository(backup, projects, today = { LocalDate.of(2026, 11, 21) })

    @Test
    fun suggestedFileName_hasAppAndDate() {
        assertEquals("Frameloop-backup-2026-11-21.frameloop", repository.suggestedFileName())
    }

    @Test
    fun backUpAll_passesParsedUri() = runTest {
        backup.result = BackupExportResult.Success(3)
        val result = repository.backUpAll("content://t/1")
        assertEquals(listOf(Uri.parse("content://t/1")), backup.targets)
        assertEquals(BackupExportResult.Success(3), result)
    }

    @Test
    fun hasProjects_onlyReadableCount() = runTest {
        val seen = mutableListOf<Boolean>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repository.hasProjects.toList(seen) }
        assertEquals(listOf(false), seen)

        projects.items.value = listOf(ProjectListItem.Unreadable(projectId(1), name = "Broken", newerVersion = false))
        assertEquals(listOf(false), seen)

        // Control: one readable project next to the unreadable one.
        projects.items.value = projects.items.value + ProjectListItem.Readable(project(2))
        assertEquals(listOf(false, true), seen)
    }

    private fun projectId(n: Int): ProjectId = ProjectId("00000000-0000-4000-8000-%012d".format(n))

    private fun project(n: Int): Project = Project.create(
        id = projectId(n),
        name = "Project $n",
        aspectRatio = AspectRatio.PORTRAIT_9_16,
        resolution = Resolution.P720,
        frameRate = FrameRate.FPS_12,
        background = Background.Solid(BackgroundColor.WHITE),
        firstLayerName = "Layer 1",
        nowMillis = 1_000L + n,
    )

    /** Records the target of each `exportAll` and returns [result]. */
    private class RecordingProjectBackup : ProjectBackup {
        val targets = mutableListOf<Uri>()
        var result: BackupExportResult = BackupExportResult.Success(1)

        override suspend fun export(target: Uri, ids: List<ProjectId>): BackupExportResult = error("not used")

        override suspend fun exportAll(target: Uri): BackupExportResult {
            targets += target
            return result
        }

        override suspend fun restore(source: Uri, onProgress: suspend (RestoreProgress) -> Unit): RestoreResult =
            error("not used")
    }

    /** Only [projects] is used: it emits [items]. */
    private class ListProjectRepository : ProjectRepository {
        val items = MutableStateFlow<List<ProjectListItem>>(emptyList())

        override val projects: Flow<List<ProjectListItem>> = items
        override val createdCount: Flow<Int> = flowOf(0)

        override suspend fun create(request: NewProject): ProjectResult<Project> = error("not used")

        override suspend fun save(project: Project): ProjectResult<Project> = error("not used")

        override suspend fun rename(id: ProjectId, name: String): ProjectResult<Project> = error("not used")

        override suspend fun duplicate(id: ProjectId): ProjectResult<Project> = error("not used")

        override suspend fun delete(id: ProjectId): ProjectResult<Unit> = error("not used")

        override suspend fun saveCells(
            id: ProjectId,
            cells: Map<ProjectFile.Cell, ByteArray>,
        ): ProjectResult<Project> = error("not used")

        override fun refresh() = Unit
    }
}
