---
ticket: T-057
title: Không mất khung khi xóa dự án đang được nhân bản hay sao lưu
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 10.4M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: [core]      # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-057: KHÔNG MẤT KHUNG KHI XÓA DỰ ÁN ĐANG ĐƯỢC NHÂN BẢN HAY SAO LƯU

## 1. Tóm tắt

Trong `:core:project`, `delete` lấy cùng khóa theo dự án mà `duplicate` đang giữ, nên xóa chờ nhân bản xong. `DefaultProjectBackup` đọc lại dự án sau khi ghi các tệp của nó: dự án không còn thì việc sao lưu báo lỗi, không báo xong với file thiếu khung. Code và test đã chạy thử, ghi nguyên văn trong plan.

## 2. Hiểu yêu cầu

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-6 | Bản sao có cùng khung, layer, âm thanh với dự án gốc | Đúng cả khi người dùng xóa dự án gốc giữa lúc nhân bản: bản sao đủ, rồi dự án gốc mới bị xóa (FB-20261203-01) |
| KB-8 | Khôi phục file vừa sao lưu thì được dự án giống hệt | App chỉ báo "đã sao lưu" khi file có đủ dự án. Dự án bị xóa giữa lúc ghi thì báo lỗi ghi (`WRITE_FAILED`) |

Thiết kế tham chiếu: Không có thiết kế riêng (không đổi giao diện; docs/ops/design-workflow.md)

ADR liên quan: ADR-0001, ADR-0019.

## 3. Giải pháp

### 3.1. Cách làm

Ô vẽ trống không có tệp, nên kho bỏ qua tệp thiếu là đúng và giữ nguyên. Lỗi nằm ở chỗ dự án bị xóa trong lúc đang chép:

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
index 7c66796..3f47022 100644
--- a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt
+++ b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt
@@ -131,13 +131,16 @@ internal class DefaultProjectRepository(
         withProjectLock(id) { duplicateLocked(id, existingNames) }
     }
 
-    override suspend fun delete(id: ProjectId): ProjectResult<Unit> = try {
-        store.delete(id)
-        logger.info(TAG, "Project deleted")
-        changed()
-        ProjectResult.Success(Unit)
-    } catch (e: IOException) {
-        writeFailure("Project not deleted", e, removeOnFailure = null)
+    // Waits for a duplicate, save or rename of the same project: a copy never loses files it has not read yet.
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
```

`ProjectsViewModel.deleteBlocked` giữ nguyên hành vi, chỉ sửa KDoc không còn đúng: "Core skips files that are gone and still reports success: no project file may go while its backup is open." thành "Deleting a project makes its running backup fail, and a failed one could not be retried."

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt` | `delete` chờ khóa theo dự án |
| Sửa | `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/backup/DefaultProjectBackup.kt` | Báo lỗi khi dự án bị xóa giữa lúc ghi |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsViewModel.kt` | Chỉ KDoc của `deleteBlocked` |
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
| Sao lưu thành công dù dự án bị xóa giữa lúc ghi | Trả `Failure(WRITE_FAILED)` | Không có: các test `export_*` không xóa dự án giữa lúc ghi | Giữ, mọi test `export_*` qua trong lần chạy thử |

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-6: xóa dự án gốc giữa lúc nhân bản, bản sao đủ khung, dự án gốc bị xóa sau đó | Unit test | `DefaultProjectRepositoryTest.delete_whileDuplicating_copyKeepsEveryFile`. Trên code hiện tại đỏ: bản sao không có ô nào trong 5 ô có hình |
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
```

**Ngoại lệ viết test trước:** KDoc của `deleteBlocked`. Test đối chứng `export_projectDeletedAfterItsFiles_succeeds` qua ngay từ đầu.

### 4.1. Chạy thử

Không bắt buộc (E bằng 0). Đã chạy ngày 2026-12-03 trên `244c4b1`, code tạm đã gỡ:

- **Trước khi sửa:** `./gradlew :core:project:testDebugUnitTest --tests '*DefaultProjectRepositoryTest*' --tests '*DefaultProjectBackupTest*'`: 81 test, 2 đỏ đúng lý do ở bảng trên.
- **Sau khi sửa:** `./gradlew :core:project:ktlintCheck :core:project:testDebugUnitTest :feature:projects:testDebugUnitTest`: qua. Chưa chạy `scripts/check.sh`.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 7 (module core dùng chung).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 1 | Hai lớp nội bộ của một module, không đổi giao diện công khai; một KDoc ở feature |
| B. Độ rõ của yêu cầu | 0 | Spec đã xác nhận, lỗi đã tái hiện |
| C. Khả năng kiểm chứng tự động | 0 | Mọi tiêu chí có test |
| D. Ảnh hưởng chéo | 1 | Màn danh sách dùng kho này; chỉ khác ở chỗ xóa có thể phải chờ |
| E. Độ mới của kỹ thuật | 0 | Dùng khóa có sẵn |
| **Tổng** | 2 | **Mức: Cao** (điểm chặn 7) |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: kho dự án của `:core:project`.
- Task khác trong sprint có thể xung đột: không task nào khác của đợt 20261203-02 sửa các file này.
- T-017 (sao lưu mọi dự án từ Cài đặt) cần ticket này: người dùng có thể về danh sách và xóa một dự án trong lúc đang sao lưu tất cả.
- Đề xuất thứ tự chạy: đầu tiên, vì nhỏ và sửa lỗi mất bài.

## 7. Điều kiện dừng riêng

Không có.

## 8. Câu hỏi cho người duyệt

1. Xóa một dự án đang nhân bản thì hộp thoại xóa đứng chờ, nút tắt, tới khi nhân bản xong; dự án lớn có thể mất vài giây. Đề xuất: chấp nhận, vì hiếm gặp. Phương án khác: tắt mục "Delete" của dự án đang nhân bản, như T-013 làm khi đang sao lưu; phải sửa thêm màn danh sách.

## 9. Quyết định duyệt

- **Quyết định:**
- **Người duyệt:**
- **Ghi chú:**

## 10. Nhật ký thực hiện
