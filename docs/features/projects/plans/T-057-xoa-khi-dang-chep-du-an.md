---
ticket: T-057
title: Không mất khung khi xóa dự án đang được nhân bản hay sao lưu
status: done             # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 10.4M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: [core]      # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order: 1                 # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer: Nhật         # bắt buộc khi risk_level là high
approved_at: 2026-12-03
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-057: KHÔNG MẤT KHUNG KHI XÓA DỰ ÁN ĐANG ĐƯỢC NHÂN BẢN HAY SAO LƯU

## 1. Tóm tắt

Màn danh sách tắt mục "Delete" của dự án đang nhân bản, như T-013 làm khi đang sao lưu. Trong `:core:project`, `delete` lấy cùng khóa theo dự án mà `duplicate` đang giữ, làm lớp bảo vệ thứ hai. `DefaultProjectBackup` đọc lại dự án sau khi ghi các tệp của nó: dự án không còn thì việc sao lưu báo lỗi, không báo xong với file thiếu khung. Code và test đã chạy thử, ghi nguyên văn trong plan.

## 2. Hiểu yêu cầu

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-6 | Bản sao có cùng khung, layer, âm thanh với dự án gốc | Không xóa được dự án gốc tới khi nhân bản xong, nên nhân bản hỏng (ví dụ hết chỗ) thì dự án gốc vẫn còn (FB-20261203-01) |
| KB-8 | Khôi phục file vừa sao lưu thì được dự án giống hệt | App chỉ báo "đã sao lưu" khi file có đủ dự án. Dự án bị xóa giữa lúc ghi thì báo lỗi ghi (`WRITE_FAILED`) |

Thiết kế tham chiếu: Không có thiết kế riêng (không đổi giao diện; docs/ops/design-workflow.md)

ADR liên quan: ADR-0001, ADR-0019.

## 3. Giải pháp

### 3.1. Cách làm

Ô vẽ trống không có tệp, nên kho bỏ qua tệp thiếu là đúng và giữ nguyên. Lỗi nằm ở chỗ dự án bị xóa trong lúc đang chép:

- `ProjectsMenuState` thêm `duplicatingId`, đặt và xóa cùng lúc với `duplicatingName`. `deleteBlocked` trả `true` cả với dự án đó, và menu tắt mục "Delete" của nó. Dự án khác vẫn xóa được. Chỉ khóa ở core thì chưa đủ: lệnh xóa đang chờ vẫn chạy sau khi nhân bản hỏng, và người dùng mất cả dự án.
- `DefaultProjectRepository.delete` bọc trong `withProjectLock(id)`. `duplicate` giữ khóa này suốt lúc chép. Không hàm nào gọi `delete` của kho khi đang giữ khóa (`writeFailure` gọi `store.delete`), nên không tự khóa.
- `DefaultProjectBackup.writeEntries`: sau khi ghi các tệp của một dự án, `store.read` trả `NotFound` thì ném `IOException`. Đường lỗi có sẵn đổi thành `Failure(WRITE_FAILED)` và bỏ file dở. `FileProjectStore.delete` đổi tên cả thư mục trước khi xóa, nên tệp chỉ mất vì xóa khi dự án cũng không còn đọc được. Xóa sau khi đã ghi hết tệp của dự án đó thì file vẫn đủ và việc sao lưu vẫn thành công.

Code đã chạy thử, áp đúng như sau:

```diff
diff --git a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/backup/DefaultProjectBackup.kt b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/backup/DefaultProjectBackup.kt
index be84299..b082b90 100644
--- a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/backup/DefaultProjectBackup.kt
+++ b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/backup/DefaultProjectBackup.kt
@@ -156,6 +156,8 @@ internal class DefaultProjectBackup(
                 entry(BackupFormat.projectEntry(index, file.relativePath), bytes)
                 count++
             }
+            // An empty cell has no file, so a missing file says nothing: a project deleted meanwhile is gone as a whole.
+            if (store.read(project.id) == ProjectReadResult.NotFound) throw IOException("Project deleted meanwhile")
             fileCounts += count
         }
         currentCoroutineContext().ensureActive()
diff --git a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt
index 7c66796..6f5d803 100644
--- a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt
+++ b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt
@@ -24,8 +24,8 @@ import kotlinx.coroutines.sync.withLock
  *
  * Locks: [writeLock] serializes create, duplicate and the one-time clean-up, so two duplicates get distinct names and
  * the clean-up never deletes the folder of a create in progress. A lock per project serializes save, rename (read
- * then write) and reading the source of a duplicate, so a rename never overwrites a save made meanwhile. [writeLock]
- * is always taken before a project lock.
+ * then write), delete and reading the source of a duplicate, so a rename never overwrites a save made meanwhile and a
+ * copy never loses files it has not read yet. [writeLock] is always taken before a project lock.
  *
  * Logs never hold a project name, id or exception message (which may hold a path with the id): only the failure kind
  * and the exception class.
@@ -131,13 +131,15 @@ internal class DefaultProjectRepository(
         withProjectLock(id) { duplicateLocked(id, existingNames) }
     }
 
-    override suspend fun delete(id: ProjectId): ProjectResult<Unit> = try {
-        store.delete(id)
-        logger.info(TAG, "Project deleted")
-        changed()
-        ProjectResult.Success(Unit)
-    } catch (e: IOException) {
-        writeFailure("Project not deleted", e, removeOnFailure = null)
+    override suspend fun delete(id: ProjectId): ProjectResult<Unit> = withProjectLock(id) {
+        try {
+            store.delete(id)
+            logger.info(TAG, "Project deleted")
+            changed()
+            ProjectResult.Success(Unit)
+        } catch (e: IOException) {
+            writeFailure("Project not deleted", e, removeOnFailure = null)
+        }
     }
 
     override fun refresh() {
diff --git a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuSheet.kt b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuSheet.kt
index 545540c..c8ebf28 100644
--- a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuSheet.kt
+++ b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuSheet.kt
@@ -65,7 +65,7 @@ private const val MENU_SCRIM_ALPHA = 0.55f
  * The menu of one project (spec projects, KB-4), without a window: handle, header (thumbnail, name, "<n> frames ·
  * <fps> fps · edited <when>") and the items. An unreadable project has only "Delete" and no meta line (KB-2). The
  * bottom padding is 16 dp plus [bottomInset], the system bar height read by the screen (the sheet adds no inset).
- * [backUpEnabled] is false while a backup is open, [deleteEnabled] while this project's backup is open (plan T-013).
+ * [backUpEnabled] is false while a backup is open, [deleteEnabled] while this project is copied or backed up.
  * No ad here (spec section 5).
  */
 @Composable
diff --git a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreen.kt b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreen.kt
index 535ceb7..1844d1d 100644
--- a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreen.kt
+++ b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreen.kt
@@ -500,7 +500,7 @@ private fun ProjectOverlay(
             zone = zone,
             duplicateEnabled = menuState.duplicatingName == null,
             backUpEnabled = menuState.backup == BackupUi.None,
-            deleteEnabled = !menuState.backup.holds(overlay.card.id),
+            deleteEnabled = !menuState.backup.holds(overlay.card.id) && menuState.duplicatingId != overlay.card.id,
             // Read on the activity window: the sheet's window adds no inset (contentWindowInsets is zero).
             bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
             onDismissRequest = onDismissOverlay,
diff --git a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsUiState.kt b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsUiState.kt
index 2be8790..5502004 100644
--- a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsUiState.kt
+++ b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsUiState.kt
@@ -69,11 +69,12 @@ sealed interface ProjectsOverlay {
 }
 
 /**
- * The project menu and its work (spec projects, KB-4 to KB-7). [duplicatingName] is not null while a duplicate runs;
- * [busy] is true while a rename or a delete is being written.
+ * The project menu and its work (spec projects, KB-4 to KB-7). [duplicatingId] and [duplicatingName] are not null while
+ * a duplicate runs; [busy] is true while a rename or a delete is being written.
  */
 data class ProjectsMenuState(
     val overlay: ProjectsOverlay = ProjectsOverlay.None,
+    val duplicatingId: ProjectId? = null,
     val duplicatingName: String? = null,
     val busy: Boolean = false,
     val backup: BackupUi = BackupUi.None,
diff --git a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsViewModel.kt b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsViewModel.kt
index 432c09a..76c4704 100644
--- a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsViewModel.kt
+++ b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsViewModel.kt
@@ -191,13 +191,13 @@ class ProjectsViewModel @Inject constructor(
         val card = menuCard() ?: return
         _menuState.update { it.copy(overlay = ProjectsOverlay.None) }
         if (_menuState.value.duplicatingName != null || !card.readable) return
-        _menuState.update { it.copy(duplicatingName = card.name.orEmpty()) }
+        _menuState.update { it.copy(duplicatingId = card.id, duplicatingName = card.name.orEmpty()) }
         logger.info(LOG_TAG, "Duplicate started")
         viewModelScope.launch {
             try {
                 val result = repository.duplicate(card.id)
                 // The "Duplicating…" message goes away before any result message shows.
-                _menuState.update { it.copy(duplicatingName = null) }
+                _menuState.update { it.copy(duplicatingId = null, duplicatingName = null) }
                 when (result) {
                     is ProjectResult.Success -> {
                         logger.info(LOG_TAG, "Duplicate done")
@@ -218,13 +218,13 @@ class ProjectsViewModel @Inject constructor(
                     }
                 }
             } finally {
-                _menuState.update { it.copy(duplicatingName = null) }
+                _menuState.update { it.copy(duplicatingId = null, duplicatingName = null) }
             }
         }
     }
 
     /**
-     * Asks before deleting (KB-7), also for an unreadable project. While this project's backup is open the item is off;
+     * Asks before deleting (KB-7), also for an unreadable project. While this project is copied or its backup is open the item is off;
      * a call anyway only closes the menu, as "Back up to a file" does when a backup is open.
      */
     fun onMenuDelete() {
@@ -339,14 +339,18 @@ class ProjectsViewModel @Inject constructor(
     // Grows with each failed write, so a retry that fails at once is a new state (BackupUi.Failed.attempt).
     private var backupFailures = 0
 
-    /** Core skips files that are gone and still reports success: no project file may go while its backup is open. */
+    /**
+     * A project being copied stays: if the duplicate or the backup then fails, the original is all the user has.
+     */
     private fun deleteBlocked(id: ProjectId): Boolean {
-        val blocked = when (val backup = _menuState.value.backup) {
+        val state = _menuState.value
+        val backingUp = when (val backup = state.backup) {
             BackupUi.None -> false
             is BackupUi.Writing -> backup.id == id
             is BackupUi.Failed -> backup.id == id
         }
-        if (blocked) logger.info(LOG_TAG, "Delete blocked: backup open")
+        val blocked = backingUp || state.duplicatingId == id
+        if (blocked) logger.info(LOG_TAG, "Delete blocked: ${if (backingUp) "backup open" else "duplicate running"}")
         return blocked
     }
 
```

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt` | `delete` chờ khóa theo dự án |
| Sửa | `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/backup/DefaultProjectBackup.kt` | Báo lỗi khi dự án bị xóa giữa lúc ghi |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsViewModel.kt` | `duplicatingId`, `deleteBlocked` |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsUiState.kt` | `ProjectsMenuState.duplicatingId` |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreen.kt` | `deleteEnabled` của menu |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuSheet.kt` | Chỉ KDoc |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuViewModelTest.kt` | Một test mới |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuTest.kt` | Một test mới |
| Sửa | `core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt` | Một test mới |
| Sửa | `core/project/src/test/kotlin/com/vgl/draw/animation/core/project/backup/DefaultProjectBackupTest.kt` | Hai test mới |

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có
- Quảng cáo: Không chạm
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| `delete` chạy ngay cả khi dự án đang được chép, lưu hay đổi tên | `delete` chờ khóa theo dự án | Không có: `delete_removesFromListAndDisk`, `delete_last_listEmpty`, `delete_ioError_returnsWriteFailed` xóa khi không có việc nào khác | Giữ, cả ba qua trong lần chạy thử |
| Mục "Delete" của dự án đang nhân bản bấm được | Mục này tắt | Không có: `ProjectMenuTest.duplicating_showsSnackbarAndDisablesItem` chỉ kiểm mục "Duplicate" | Giữ |
| Sao lưu thành công dù dự án bị xóa giữa lúc ghi | Trả `Failure(WRITE_FAILED)` | Không có: các test `export_*` không xóa dự án giữa lúc ghi | Giữ, mọi test `export_*` qua trong lần chạy thử |

`scripts/existing-tests.py` nêu 7 test ở nhóm "Cần xem trước" (menu, thông báo, hộp thoại của màn danh sách). Cả 7 test giữ nguyên và qua trong lần chạy thử; mọi test khác của hai module cũng vậy.

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-6: không xóa được dự án đang nhân bản; nhân bản hết chỗ thì dự án gốc còn; dự án khác vẫn xóa được | Unit test | `ProjectMenuViewModelTest.delete_whileDuplicating_blocked`. Bỏ phần chặn thì đỏ |
| KB-6: mục "Delete" tắt với dự án đang nhân bản | Compose UI test | `ProjectMenuTest.duplicating_disablesDeleteOfThatProject`. Bỏ phần chặn thì đỏ |
| KB-6, lớp kho: xóa dự án gốc giữa lúc nhân bản, bản sao đủ khung, dự án gốc bị xóa sau đó | Unit test | `DefaultProjectRepositoryTest.delete_whileDuplicating_copyKeepsEveryFile`. Trên code hiện tại đỏ: bản sao không có ô nào trong 5 ô có hình |
| KB-8: xóa dự án giữa lúc sao lưu, báo lỗi, file không khôi phục được | Unit test | `DefaultProjectBackupTest.export_projectDeletedMidway_fails`. Trên code hiện tại đỏ: `expected Failure(WRITE_FAILED) but was Success(projectCount=2)` |
| KB-8: xóa sau khi đã ghi hết tệp của dự án, file vẫn đủ | Unit test | `DefaultProjectBackupTest.export_projectDeletedAfterItsFiles_succeeds`: test đối chứng, qua cả trước khi sửa |

Test đã chạy thử, viết đúng như sau:

```diff
diff --git a/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/backup/DefaultProjectBackupTest.kt b/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/backup/DefaultProjectBackupTest.kt
index a819c27..dfe24cb 100644
--- a/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/backup/DefaultProjectBackupTest.kt
+++ b/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/backup/DefaultProjectBackupTest.kt
@@ -1042,6 +1042,51 @@ class DefaultProjectBackupTest {
         assertEquals(RestoreResult.Failure(RestoreFailure.NOT_A_BACKUP), backup.restore(uri("out.frameloop")) {})
     }
 
+    @Test
+    fun export_projectDeletedMidway_fails() = runTest {
+        val store = store()
+        val kept = project(name = "Dog")
+        val deleted = project(name = "Cat", frames = 3)
+        listOf(kept, deleted).forEach { writeWithCells(store, it) }
+        var reads = 0
+        val deleting = object : ProjectStore by store {
+            override suspend fun readFile(id: ProjectId, file: ProjectFile): ByteArray? {
+                if (id == deleted.id && file == deleted.cell(1, 0)) {
+                    reads++
+                    store.delete(id)
+                }
+                return store.readFile(id, file)
+            }
+        }
+
+        val result = backup(deleting).export(uri("cut.frameloop"), listOf(kept.id, deleted.id))
+
+        assertEquals(1, reads)
+        assertEquals(BackupExportResult.Failure(BackupExportFailure.WRITE_FAILED), result)
+        assertRestoreFails("cut", backup(store), uri("cut.frameloop"), RestoreFailure.NOT_A_BACKUP, store)
+    }
+
+    @Test
+    fun export_projectDeletedAfterItsFiles_succeeds() = runTest {
+        val store = store()
+        val first = project(name = "Cat", frames = 3)
+        val second = project(name = "Dog")
+        listOf(first, second).forEach { writeWithCells(store, it) }
+        val deleting = object : ProjectStore by store {
+            override suspend fun readFile(id: ProjectId, file: ProjectFile): ByteArray? {
+                if (id == second.id) store.delete(first.id)
+                return store.readFile(id, file)
+            }
+        }
+
+        val result = backup(deleting).export(uri("all.frameloop"), listOf(first.id, second.id))
+
+        assertEquals(BackupExportResult.Success(2), result)
+        val restored = backup(store).restore(uri("all.frameloop")) {} as RestoreResult.Success
+        val cat = (store.read(restored.projectIds.first()) as ProjectReadResult.Ok).project
+        assertEquals(3, cat.frames.indices.count { store.readFile(cat.id, cat.cell(it, 0)) != null })
+    }
+
     @Test
     fun export_neverWritesToProjects() = runTest {
         val store = store()
diff --git a/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt b/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt
index d125beb..67a7ee9 100644
--- a/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt
+++ b/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt
@@ -20,6 +20,7 @@ import com.vgl.draw.animation.core.project.storage.ProjectReadResult
 import com.vgl.draw.animation.core.project.storage.ProjectStore
 import java.io.File
 import java.io.IOException
+import kotlinx.coroutines.CompletableDeferred
 import kotlinx.coroutines.ExperimentalCoroutinesApi
 import kotlinx.coroutines.async
 import kotlinx.coroutines.awaitAll
@@ -29,6 +30,7 @@ import kotlinx.coroutines.launch
 import kotlinx.coroutines.test.StandardTestDispatcher
 import kotlinx.coroutines.test.TestScope
 import kotlinx.coroutines.test.UnconfinedTestDispatcher
+import kotlinx.coroutines.test.advanceUntilIdle
 import kotlinx.coroutines.test.runCurrent
 import kotlinx.coroutines.test.runTest
 import org.junit.Assert.assertArrayEquals
@@ -695,6 +697,35 @@ class DefaultProjectRepositoryTest {
         assertEquals(listOf(ProjectListItem.Readable(b)), reopened.projects.first())
     }
 
+    @Test
+    fun delete_whileDuplicating_copyKeepsEveryFile() = runTest {
+        val store = fileStore()
+        val source = fiveCellSource(store)
+        val cells = source.frames.flatMap { frame -> source.layers.map { ProjectFile.Cell(frame.id, it.id) } }
+        val before = cells.associateWith { store.readFile(source.id, it)?.toList() }
+        assertEquals(5, before.values.count { it != null })
+        val firstRead = CompletableDeferred<Unit>()
+        val release = CompletableDeferred<Unit>()
+        val pausing = object : ProjectStore by store {
+            override suspend fun readFile(id: ProjectId, file: ProjectFile): ByteArray? {
+                if (firstRead.complete(Unit)) release.await()
+                return store.readFile(id, file)
+            }
+        }
+        val repo = repo(pausing)
+
+        val copying = async { repo.duplicate(source.id) }
+        firstRead.await()
+        val deleting = async { repo.delete(source.id) }
+        advanceUntilIdle()
+        release.complete(Unit)
+
+        val copy = copying.await().successValue()
+        assertEquals(ProjectResult.Success(Unit), deleting.await())
+        assertEquals(before, cells.associateWith { store.readFile(copy.id, it)?.toList() })
+        assertEquals(listOf(copy.id), store.ids())
+    }
+
     @Test
     fun delete_last_listEmpty() = runTest {
         val store = fileStore()
diff --git a/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuTest.kt b/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuTest.kt
index 4a213c2..17122de 100644
--- a/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuTest.kt
+++ b/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuTest.kt
@@ -580,6 +580,24 @@ class ProjectMenuTest {
         composeRule.onAllNodesWithText("Duplicating", substring = true).assertCountEquals(0)
     }
 
+    @Test
+    fun duplicating_disablesDeleteOfThatProject() {
+        val state = showScreen(
+            ProjectsMenuState(
+                overlay = ProjectsOverlay.Menu(walk),
+                duplicatingId = walk.id,
+                duplicatingName = "Walk cycle",
+            ),
+        )
+        waitForMenu()
+        composeRule.onNodeWithTag(ProjectsTestTags.MENU_DELETE).assertIsNotEnabled()
+
+        // Control: another project is being copied.
+        state.value = state.value.copy(duplicatingId = BROKEN)
+        composeRule.waitForIdle()
+        composeRule.onNodeWithTag(ProjectsTestTags.MENU_DELETE).assertIsEnabled()
+    }
+
     @Test
     @Config(qualifiers = "w411dp-h891dp-xxhdpi")
     fun duplicating_twoMessagesInARow_bothShowAtOnce() {
diff --git a/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuViewModelTest.kt b/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuViewModelTest.kt
index 8544942..dbacb18 100644
--- a/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuViewModelTest.kt
+++ b/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectMenuViewModelTest.kt
@@ -395,6 +395,41 @@ class ProjectMenuViewModelTest {
         )
     }
 
+    @Test
+    fun delete_whileDuplicating_blocked() = runTest {
+        repository.projects.value = listOf(walkItem, ballItem)
+        val viewModel = started()
+        val gate = CompletableDeferred<Unit>()
+        repository.duplicateGate = gate
+        repository.duplicateResult = ProjectResult.Failure(ProjectFailure.NO_SPACE)
+        openMenu(viewModel, WALK)
+        viewModel.onMenuDuplicate()
+        runCurrent()
+
+        openMenu(viewModel, WALK)
+        viewModel.onMenuDelete()
+        runCurrent()
+        assertEquals(ProjectsOverlay.None, viewModel.overlay())
+        viewModel.onDeleteConfirm()
+        runCurrent()
+        assertEquals(emptyList<ProjectId>(), repository.deleteCalls)
+
+        // Another project can be deleted meanwhile.
+        openDelete(viewModel, BALL)
+        viewModel.onDeleteConfirm()
+        runCurrent()
+        assertEquals(listOf(BALL), repository.deleteCalls)
+
+        // The copy failed: the original is still there, and can be deleted again.
+        gate.complete(Unit)
+        runCurrent()
+        assertTrue(viewModel.cards().any { it.id == WALK })
+        openDelete(viewModel, WALK)
+        viewModel.onDeleteConfirm()
+        runCurrent()
+        assertEquals(listOf(BALL, WALK), repository.deleteCalls)
+    }
+
     @Test
     fun menuDelete_opensConfirm() = runTest {
         repository.projects.value = listOf(walkItem)
```

Commit test thêm sẵn trường `duplicatingId` (mặc định `null`, chưa ai đặt) vào `ProjectsMenuState` để test biên dịch được.

**Ngoại lệ viết test trước:** chú thích, KDoc. Test đối chứng `export_projectDeletedAfterItsFiles_succeeds` qua ngay từ đầu.

### 4.1. Chạy thử

Không bắt buộc (E bằng 0). Đã chạy ngày 2026-12-03 trên `244c4b1`, code tạm đã gỡ:

- **Trước khi sửa:** `./gradlew :core:project:testDebugUnitTest --tests '*DefaultProjectRepositoryTest*' --tests '*DefaultProjectBackupTest*'`: 81 test, 2 đỏ đúng lý do ở bảng trên.
- **Sau khi sửa:** `./gradlew :core:project:ktlintCheck :core:project:testDebugUnitTest :feature:projects:testDebugUnitTest`, thêm `:feature:projects:ktlintCheck`: qua, không ảnh chuẩn nào phải ghi lại. Bỏ riêng phần chặn ở màn danh sách: đúng hai test của màn đó đỏ. Chưa chạy `scripts/check.sh`.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 7 (module core dùng chung).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Hai lớp nội bộ của `:core:project` và màn danh sách; không đổi giao diện công khai của core |
| B. Độ rõ của yêu cầu | 0 | Spec đã xác nhận, lỗi đã tái hiện |
| C. Khả năng kiểm chứng tự động | 0 | Mọi tiêu chí có test |
| D. Ảnh hưởng chéo | 1 | Màn danh sách dùng kho này |
| E. Độ mới của kỹ thuật | 0 | Dùng khóa có sẵn |
| **Tổng** | 3 | **Mức: Cao** (điểm chặn 7) |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: kho dự án của `:core:project`.
- Task khác trong sprint có thể xung đột: không task nào khác của đợt 20261203-02 sửa các file này.
- T-017 (sao lưu mọi dự án từ Cài đặt) cần ticket này: người dùng có thể về danh sách và xóa một dự án trong lúc đang sao lưu tất cả. Khi đó cả lần sao lưu báo lỗi; plan T-017 cần nói rõ điều này.
- Màn vẽ (T-018 trở đi): `save` không kiểm dự án còn tồn tại, nên lưu sau khi xóa làm dự án hiện lại mà không có hình. Lỗi có sẵn, plan của màn vẽ cần xét.
- Đề xuất thứ tự chạy: đầu tiên, vì nhỏ và sửa lỗi mất bài.

## 7. Điều kiện dừng riêng

Không có.

## 8. Câu hỏi cho người duyệt

Không có.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261203-02 ngày 2026-12-03, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261203-02: plan T-057, T-015, T-016 và danh sách RUN-20261203-02, bắt đầu phiên khi merge; xác nhận spec onboarding; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #56. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev."

## 10. Nhật ký thực hiện

### RUN-20261203-02, phiên bản plan 1

- **Kết quả:** đã merge (commit ba7b675, 2026-12-03 08:57 UTC)
- **Nhánh, PR:** `claude/T-057-xoa-khi-dang-chep`, PR #59
- **Đã làm:** áp nguyên văn code của mục 3.1: menu tắt "Delete" của dự án đang nhân bản (`duplicatingId`, `deleteBlocked`), `delete` của kho chờ khóa theo dự án, sao lưu đọc lại dự án sau khi ghi tệp và trả `WRITE_FAILED` khi dự án đã bị xóa. Đúng 10 file của mục 3.2.
- **Test viết trước:** 5 test (commit 7e56bb3). 4 test thất bại đúng lý do trước code (`export_projectDeletedMidway_fails`: `Success(projectCount=2)` thay vì `Failure(WRITE_FAILED)`; `delete_whileDuplicating_copyKeepsEveryFile`: bản sao thiếu ô; `duplicating_disablesDeleteOfThatProject`: mục Delete còn bấm được; `delete_whileDuplicating_blocked`: lớp phủ `ConfirmDelete` thay vì `None`). `export_projectDeletedAfterItsFiles_succeeds` là test đối chứng, qua ngay như plan nêu. 0 test viết chặt thêm. Test JVM mọi module sau khi test biên dịch được: chỉ đỏ đúng 4 test trên.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 2 ghi chú (KDoc ở `ProjectsViewModel.kt:227` dài hơn các dòng KDoc xung quanh; dự án vừa sao lưu vừa nhân bản thì log chỉ ghi "backup open", chặn vẫn đúng). Không sửa gì.
- **Kết quả CI:** `scripts/check.sh` cục bộ qua (3159 test JVM, 0 lỗi); `pr-check` xanh ở vòng đầu (lần chạy 47069243512).
- **Lệch so với plan:** Không có.
- **Việc còn lại:** Không có.
- **Cần người xem:** hai ghi chú của rà soát; xóa tay nhánh `claude/T-057-xoa-khi-dang-chep` (script merge không xóa được).
