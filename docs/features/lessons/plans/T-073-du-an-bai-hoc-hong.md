---
ticket: T-073
title: Dự án bài học bị hỏng không hiện trong danh sách dự án
status: draft
version: 1
risk_score:
risk_level: high
token_estimate: 5.4M         # trung vị cỡ S của scripts/token-usage.py estimate (19 task)
blocking_points: [core]
run_order:
reviewer:
cross_reviewer:
approved_at:
lane:
---

# PLAN T-073: DỰ ÁN BÀI HỌC BỊ HỎNG KHÔNG HIỆN TRONG DANH SÁCH DỰ ÁN

## 1. Tóm tắt

Khi `project.json` không đọc được, kho dự án vẫn xem tệp còn ghi đây là dự án bài học hay không, và danh sách bỏ qua dự án đó. Không chắc thì vẫn hiện, để không giấu dự án thật của người dùng. Không đổi định dạng lưu, không thêm tệp. Đã tái hiện lỗi và chạy thử.

## 2. Hiểu yêu cầu

Ticket xử lý kịch bản sau trong `features/lessons/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-3, tiêu chí 3 | Khi bài đã mở trong màn vẽ thì danh sách dự án không có thêm dự án nào và số dự án của người dùng không đổi | Đúng cả khi tệp của dự án bài học hỏng, hay do bản app mới hơn ghi |
| `features/projects/spec.md`, KB-2 | Khi một dự án không đọc được thì thẻ của nó vẫn hiện | Giữ nguyên với dự án thường. Dự án không nhận ra được loại cũng vẫn hiện |

Thiết kế tham chiếu: Không có thiết kế riêng.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0019 (log), ADR-0031 (mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

`ProjectReadResult.Corrupt` và `NewerVersion` có thêm `isLesson`, mặc định `false`, nghĩa là "không phải, hoặc không biết". `ProjectFormat.decode` điền nó theo hai cách:

1. **Tệp còn là JSON** (sai nội dung, thiếu phiên bản, phiên bản lạ hay mới hơn): đọc `project.kind.type`, bằng `"lesson"` thì là bài học. Cùng kiểu với `readName` đang đọc tên.
2. **Tệp không còn là JSON** (ví dụ bị cắt cụt): so phần đầu tệp với đúng dạng `encode` ghi ra, `formatVersion`, `project`, `id`, `kind`. Mẫu neo ở đầu tệp, và `kind` đứng trước `name`, nên chữ người dùng nhập không bao giờ khớp được.

`FileProjectStore.decode` (mã trong tệp khác tên thư mục) lấy loại từ dự án đã đọc được. `DefaultProjectRepository.loadAll` bỏ qua `Corrupt` và `NewerVersion` có `isLesson`.

**Ca không nhận ra được, dự án vẫn hiện trong danh sách:** tệp không mở được (`UNREADABLE_FILE`), tệp rỗng, tệp hỏng ngay trước hay trong phần `kind`, hay bản app sau này chuyển chỗ trường `kind`. Tệp được ghi vào tệp tạm, đồng bộ rồi mới đổi tên, nên ba ca đầu hiếm.

**Không làm:**

- Tệp đánh dấu riêng cho dự án bài học: thêm một tệp vào thư mục dự án, và dự án bài học đã có trên máy vẫn thiếu nó.
- Hỏi kho tiến độ bài học: `:core:project` không biết `:core:lessons`, và bài đã làm lại thì tiến độ không còn giữ mã dự án cũ.
- Xóa dự án bài học hỏng, hay cách làm lại bài đó (ngoài phạm vi ticket).

`isLesson` không đổi cách mở dự án: màn vẽ, màn Xuất, mở bài học và sao lưu xử lý `Corrupt`, `NewerVersion` như cũ. `duplicate` lấy danh sách tên đã có từ `loadAll`, nên tên của dự án bài học hỏng thôi được tính, giống dự án bài học đọc được.

**Code thử** (trên `ae706bf`; áp bằng `git apply` sau khi chép khối dưới ra một tệp tạm). Bước 3 lấy `ProjectReadResult.kt` và các tệp test, thấy đỏ, commit; bước 4 lấy ba tệp còn lại.

```diff
diff --git a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt
index 75cb6d4..ae10c35 100644
--- a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt
+++ b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt
@@ -204,8 +204,10 @@ internal class DefaultProjectRepository(
         for (id in store.ids()) {
             when (val result = store.read(id)) {
                 is ProjectReadResult.Ok -> if (result.project.isUserProject) readable += result.project
-                is ProjectReadResult.Corrupt -> unreadable += ProjectListItem.Unreadable(id, result.name, false)
-                is ProjectReadResult.NewerVersion -> unreadable += ProjectListItem.Unreadable(id, result.name, true)
+                is ProjectReadResult.Corrupt ->
+                    if (!result.isLesson) unreadable += ProjectListItem.Unreadable(id, result.name, false)
+                is ProjectReadResult.NewerVersion ->
+                    if (!result.isLesson) unreadable += ProjectListItem.Unreadable(id, result.name, true)
                 // Deleted between ids() and read().
                 ProjectReadResult.NotFound -> Unit
             }
diff --git a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/FileProjectStore.kt b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/FileProjectStore.kt
index a431844..db1686e 100644
--- a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/FileProjectStore.kt
+++ b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/FileProjectStore.kt
@@ -127,7 +127,11 @@ internal class FileProjectStore(
     private fun decode(id: ProjectId, text: String): ProjectReadResult {
         val result = ProjectFormat.decode(text)
         if (result is ProjectReadResult.Ok && result.project.id != id) {
-            return ProjectReadResult.Corrupt(name = result.project.name, reason = CorruptReason.INVALID_CONTENT)
+            return ProjectReadResult.Corrupt(
+                name = result.project.name,
+                reason = CorruptReason.INVALID_CONTENT,
+                isLesson = !result.project.isUserProject,
+            )
         }
         return result
     }
diff --git a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/ProjectFormat.kt b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/ProjectFormat.kt
index 37093fe..963c476 100644
--- a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/ProjectFormat.kt
+++ b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/ProjectFormat.kt
@@ -32,6 +32,15 @@ internal object ProjectFormat {
     private const val MAX_PERCENT = 100
     private const val FORMAT_VERSION_KEY = "formatVersion"
 
+    /**
+     * The start of a lesson's file as [encode] writes it, for a file that is no longer JSON (cut short, say). Anchored
+     * to the start, so no text typed by the user, which comes later, can look like it.
+     */
+    private val LESSON_START = Regex(
+        """\A\s*\{\s*"formatVersion"\s*:\s*\d+\s*,\s*"project"\s*:\s*\{\s*"id"\s*:\s*"[^"]*"\s*,""" +
+            """\s*"kind"\s*:\s*\{\s*"type"\s*:\s*"lesson"""",
+    )
+
     private val json = Json {
         encodeDefaults = true
         explicitNulls = true
@@ -88,15 +97,21 @@ internal object ProjectFormat {
             json.parseToJsonElement(text) as? JsonObject
         } catch (e: SerializationException) {
             null
-        } ?: return ProjectReadResult.Corrupt(name = null, reason = CorruptReason.INVALID_JSON)
+        }
+            ?: return ProjectReadResult.Corrupt(
+                name = null,
+                reason = CorruptReason.INVALID_JSON,
+                isLesson = LESSON_START.containsMatchIn(text),
+            )
 
         val name = readName(root)
+        val isLesson = readIsLesson(root)
         val versionElement = root[FORMAT_VERSION_KEY] as? JsonPrimitive
         val version = versionElement?.takeIf { !it.isString }?.intOrNull
-            ?: return ProjectReadResult.Corrupt(name, CorruptReason.MISSING_VERSION)
-        if (version > CURRENT_FORMAT_VERSION) return ProjectReadResult.NewerVersion(version, name)
+            ?: return ProjectReadResult.Corrupt(name, CorruptReason.MISSING_VERSION, isLesson)
+        if (version > CURRENT_FORMAT_VERSION) return ProjectReadResult.NewerVersion(version, name, isLesson)
         val current = if (version < CURRENT_FORMAT_VERSION) {
-            migrate(version, root) ?: return ProjectReadResult.Corrupt(name, CorruptReason.UNKNOWN_VERSION)
+            migrate(version, root) ?: return ProjectReadResult.Corrupt(name, CorruptReason.UNKNOWN_VERSION, isLesson)
         } else {
             root
         }
@@ -105,9 +120,9 @@ internal object ProjectFormat {
             json.decodeFromJsonElement(StoredProject.serializer(), current).project
         } catch (e: IllegalArgumentException) {
             // SerializationException is an IllegalArgumentException, as is a failed id check.
-            return ProjectReadResult.Corrupt(name, CorruptReason.INVALID_CONTENT)
+            return ProjectReadResult.Corrupt(name, CorruptReason.INVALID_CONTENT, isLesson)
         }
-        if (validate(project) != null) return ProjectReadResult.Corrupt(name, CorruptReason.INVALID_CONTENT)
+        if (validate(project) != null) return ProjectReadResult.Corrupt(name, CorruptReason.INVALID_CONTENT, isLesson)
         return ProjectReadResult.Ok(project)
     }
 
@@ -127,6 +142,13 @@ internal object ProjectFormat {
         return current
     }
 
+    /** Whether `project.kind.type` is "lesson". Every format version must keep it there (plan T-073). */
+    private fun readIsLesson(root: JsonObject): Boolean {
+        val kind = (root["project"] as? JsonObject)?.get("kind") as? JsonObject ?: return false
+        val type = kind["type"] as? JsonPrimitive ?: return false
+        return type.isString && type.content == "lesson"
+    }
+
     /** `project.name` when it is a non-empty string. */
     private fun readName(root: JsonObject): String? {
         val name = (root["project"] as? JsonObject)?.get("name") as? JsonPrimitive ?: return null
diff --git a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/ProjectReadResult.kt b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/ProjectReadResult.kt
index d67f05e..cc79099 100644
--- a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/ProjectReadResult.kt
+++ b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/ProjectReadResult.kt
@@ -9,11 +9,14 @@ sealed interface ProjectReadResult {
     /** The project has no `project.json`. */
     data object NotFound : ProjectReadResult
 
-    /** The project cannot be read. [name] is kept when the `name` field is still readable. */
-    data class Corrupt(val name: String?, val reason: CorruptReason) : ProjectReadResult
+    /**
+     * The project cannot be read. [name] is kept when the `name` field is still readable. [isLesson] only when the file
+     * still says it is a lesson project: false also means "not known".
+     */
+    data class Corrupt(val name: String?, val reason: CorruptReason, val isLesson: Boolean = false) : ProjectReadResult
 
-    /** Saved by a newer version of the app, with format [version]. */
-    data class NewerVersion(val version: Int, val name: String?) : ProjectReadResult
+    /** Saved by a newer version of the app, with format [version]. [isLesson] as in [Corrupt]. */
+    data class NewerVersion(val version: Int, val name: String?, val isLesson: Boolean = false) : ProjectReadResult
 }
 
 enum class CorruptReason { UNREADABLE_FILE, INVALID_JSON, MISSING_VERSION, UNKNOWN_VERSION, INVALID_CONTENT }
diff --git a/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt b/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt
index 29b90a5..c198f46 100644
--- a/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt
+++ b/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt
@@ -268,6 +268,26 @@ class DefaultProjectRepositoryTest {
         assertEquals(expected, items)
     }
 
+    /** A lesson project that cannot be read stays out of the list; a user project that cannot be read stays in it. */
+    @Test
+    fun projects_excludesUnreadableLessonProjects() = runTest {
+        val store = fileStore()
+        fun text(kind: String, version: Int = 1, end: String = "}}") =
+            """{"formatVersion":$version,"project":{"id":"x","kind":{"type":"$kind","lessonId":"walk","step":0},"name":"N"$end"""
+        listOf(text("lesson"), text("lesson", version = 99), text("lesson", end = "")).forEach {
+            writeRaw(ProjectId.random(), it)
+        }
+        val mine = List(3) { ProjectId.random() }
+        writeRaw(mine[0], text("regular"))
+        writeRaw(mine[1], text("regular", version = 99))
+        writeRaw(mine[2], text("regular", end = ""))
+
+        val items = repo(store).projects.first()
+
+        assertEquals(mine.map { it.value }.sorted(), items.map { it.id.value })
+        assertEquals(6, store.ids().size)
+    }
+
     @Test
     fun projects_excludesLessonProjects() = runTest {
         val store = fileStore()
diff --git a/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/storage/FileProjectStoreTest.kt b/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/storage/FileProjectStoreTest.kt
index 016dde2..c52e881 100644
--- a/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/storage/FileProjectStoreTest.kt
+++ b/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/storage/FileProjectStoreTest.kt
@@ -87,7 +87,10 @@ class FileProjectStoreTest {
         assertTrue(projectDir(b).mkdirs())
         File(projectDir(a.id), "project.json").copyTo(File(projectDir(b), "project.json"))
 
-        assertEquals(ProjectReadResult.Corrupt("My animation 3", CorruptReason.INVALID_CONTENT), store.read(b))
+        assertEquals(
+            ProjectReadResult.Corrupt("My animation 3", CorruptReason.INVALID_CONTENT, isLesson = true),
+            store.read(b),
+        )
     }
 
     @Test
@@ -392,7 +395,7 @@ class FileProjectStoreTest {
 
         val newer = ProjectId.random()
         writeRaw(newer, sampleWith(id = newer, name = "Secret name", version = 2, emptyFrames = false))
-        assertEquals(ProjectReadResult.NewerVersion(2, "Secret name"), store.read(newer))
+        assertEquals(ProjectReadResult.NewerVersion(2, "Secret name", isLesson = true), store.read(newer))
         val newerWarnings = logger.entries.filter { it.level == LogLevel.WARN }
         assertEquals(2, newerWarnings.size)
         val newerWarning = newerWarnings.last()
diff --git a/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/storage/ProjectFormatTest.kt b/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/storage/ProjectFormatTest.kt
index 0cab880..69eb447 100644
--- a/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/storage/ProjectFormatTest.kt
+++ b/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/storage/ProjectFormatTest.kt
@@ -5,6 +5,7 @@ import com.vgl.draw.animation.core.project.model.CameraKey
 import com.vgl.draw.animation.core.project.model.FrameRate
 import com.vgl.draw.animation.core.project.model.Layer
 import com.vgl.draw.animation.core.project.model.LayerId
+import com.vgl.draw.animation.core.project.model.ProjectKind
 import java.util.UUID
 import kotlinx.serialization.json.Json
 import kotlinx.serialization.json.JsonArray
@@ -70,15 +71,17 @@ class ProjectFormatTest {
     @Test
     fun decode_newerFormatVersion_returnsNewerVersion() {
         val text = editSample(version = JsonPrimitive(2)) { project -> project["somethingNew"] = JsonPrimitive(1) }
-        assertEquals(ProjectReadResult.NewerVersion(2, "My animation 3"), ProjectFormat.decode(text))
+        assertEquals(ProjectReadResult.NewerVersion(2, "My animation 3", isLesson = true), ProjectFormat.decode(text))
     }
 
     @Test
     fun decode_invalidJson_returnsCorruptWithoutName() {
-        listOf("{not json", "", sample.substring(0, sample.length / 2)).forEach { text ->
+        // The sample is a lesson, and the half kept still says so.
+        val half = sample.substring(0, sample.length / 2)
+        listOf("{not json" to false, "" to false, half to true).forEach { (text, lesson) ->
             assertEquals(
                 "decode(\"${text.take(20)}...\")",
-                ProjectReadResult.Corrupt(null, CorruptReason.INVALID_JSON),
+                ProjectReadResult.Corrupt(null, CorruptReason.INVALID_JSON, isLesson = lesson),
                 ProjectFormat.decode(text),
             )
         }
@@ -88,7 +91,7 @@ class ProjectFormatTest {
     fun decode_missingVersion_keepsName() {
         val text = editSample(version = null) {}
         assertEquals(
-            ProjectReadResult.Corrupt("My animation 3", CorruptReason.MISSING_VERSION),
+            ProjectReadResult.Corrupt("My animation 3", CorruptReason.MISSING_VERSION, isLesson = true),
             ProjectFormat.decode(text),
         )
     }
@@ -97,11 +100,35 @@ class ProjectFormatTest {
     fun decode_versionNotNumber_keepsName() {
         val text = editSample(version = JsonPrimitive("one")) {}
         assertEquals(
-            ProjectReadResult.Corrupt("My animation 3", CorruptReason.MISSING_VERSION),
+            ProjectReadResult.Corrupt("My animation 3", CorruptReason.MISSING_VERSION, isLesson = true),
             ProjectFormat.decode(text),
         )
     }
 
+    /** Only what the file itself says counts: text the user typed, or a kind it does not know, is no lesson. */
+    @Test
+    fun decode_unreadable_isLessonOnlyWhenTheFileSaysSo() {
+        val lessonText = """{"formatVersion":1,"project":{"id":"x","kind":{"type":"lesson""""
+        val typed = ProjectFormat.encode(
+            TestProjects.full().copy(kind = ProjectKind.Regular, name = lessonText),
+        )
+        fun isLesson(text: String) = when (val result = ProjectFormat.decode(text)) {
+            is ProjectReadResult.Corrupt -> result.isLesson
+            is ProjectReadResult.NewerVersion -> result.isLesson
+            else -> error("readable: $result")
+        }
+        assertTrue("control: a cut lesson", isLesson(ProjectFormat.encode(TestProjects.full()).dropLast(1)))
+        assertFalse("name typed like a lesson", isLesson(typed.dropLast(1)))
+        assertFalse("cut before the kind", isLesson("""{"formatVersion":1,"project":{"id":"x","ki"""))
+        val unknownKind = editSample(JsonPrimitive(2)) {
+            it["kind"] =
+                JsonObject(mapOf("type" to JsonPrimitive("class")))
+        }
+        assertFalse("kind of a later version", isLesson(unknownKind))
+        assertFalse("kind is no object", isLesson(editSample { it["kind"] = JsonPrimitive("lesson") }))
+        assertFalse("no kind", isLesson(editSample { it.remove("kind") }))
+    }
+
     @Test
     fun decode_unknownKey_returnsCorrupt() {
         val text = editSample { project -> project["extra"] = JsonPrimitive(1) }
@@ -114,7 +141,7 @@ class ProjectFormatTest {
     fun decode_invalidContentWithName_keepsName() {
         val text = editSample { project -> project["frames"] = JsonArray(emptyList()) }
         assertEquals(
-            ProjectReadResult.Corrupt("My animation 3", CorruptReason.INVALID_CONTENT),
+            ProjectReadResult.Corrupt("My animation 3", CorruptReason.INVALID_CONTENT, isLesson = true),
             ProjectFormat.decode(text),
         )
     }
```

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/ProjectReadResult.kt` | `isLesson` ở `Corrupt`, `NewerVersion` |
| Sửa | `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/ProjectFormat.kt` | Nhận ra dự án bài học khi không đọc được |
| Sửa | `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/FileProjectStore.kt` | `isLesson` khi mã trong tệp khác thư mục |
| Sửa | `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt` | Bỏ qua dự án bài học không đọc được |
| Sửa | `core/project/src/test/kotlin/com/vgl/draw/animation/core/project/storage/ProjectFormatTest.kt` | Test mới; câu mới ở mục 3.5 |
| Sửa | `core/project/src/test/kotlin/com/vgl/draw/animation/core/project/storage/FileProjectStoreTest.kt` | Câu mới ở mục 3.5 |
| Sửa | `core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt` | Test mới |

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có
- Quảng cáo: Không chạm
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có. Đã chạy thử (mục 4.1).

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` đã chạy: 6 test nhóm "Cần xem trước", 116 test nhóm "Nên xem", khớp vì dùng `ProjectReadResult`, `encode` hay `duplicate`; chỉ xem tên, không đọc từng thân test. Mọi test của `:core:project` đã chạy với code thử (mục 4.1).

Tệp mẫu `project-v1.json` và `TestProjects.full()` là dự án bài học, nên các câu so bằng kết quả hỏng phải có thêm `isLesson = true`. Các câu này so bằng như cũ, không nới. Không sửa tệp mẫu.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Kết quả hỏng chỉ có tên và lý do | "`Corrupt` và `NewerVersion` có thêm `isLesson`" | `ProjectFormatTest.decode_newerFormatVersion_returnsNewerVersion` | `NewerVersion(2, "My animation 3", isLesson = true)` |
| Như trên | Như trên | `ProjectFormatTest.decode_missingVersion_keepsName`, `decode_versionNotNumber_keepsName` | `Corrupt("My animation 3", CorruptReason.MISSING_VERSION, isLesson = true)` |
| Như trên | Như trên | `ProjectFormatTest.decode_invalidContentWithName_keepsName` | `Corrupt("My animation 3", CorruptReason.INVALID_CONTENT, isLesson = true)` |
| Như trên | "so phần đầu tệp" | `ProjectFormatTest.decode_invalidJson_returnsCorruptWithoutName` | `Corrupt(null, CorruptReason.INVALID_JSON, isLesson = lesson)`, với `lesson` là `true` cho nửa đầu tệp mẫu, `false` cho hai chuỗi kia |
| Như trên | "mã trong tệp khác tên thư mục" | `FileProjectStoreTest.read_idMismatch_returnsCorrupt` | `Corrupt("My animation 3", CorruptReason.INVALID_CONTENT, isLesson = true)` |
| Như trên | Như trên | `FileProjectStoreTest.read_corrupt_logsWarningWithoutNameOrId` | `NewerVersion(2, "Secret name", isLesson = true)`; các câu về log giữ nguyên |
| Dự án thường hỏng hay mới hơn vẫn hiện | Không đổi | `DefaultProjectRepositoryTest.projects_unreadableKeepsNameAndNewerFlag`, `projects_hundredWithOneCorrupt_allListed` | Giữ |
| Dự án bài học đọc được không hiện | Không đổi | `DefaultProjectRepositoryTest.projects_excludesLessonProjects` | Giữ |

Bảy câu trên là việc của plan (viết sẵn ở đây), không tính vào giới hạn ba câu của ADR-0031.

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-3, tiêu chí 3: dự án bài học không đọc được không hiện; dự án thường không đọc được vẫn hiện | Unit test | `DefaultProjectRepositoryTest.projects_excludesUnreadableLessonProjects`: ba dự án bài học (sai nội dung, phiên bản 99, bị cắt cụt) và ba dự án thường cùng ba kiểu hỏng; danh sách chỉ có ba dự án thường; `store.ids()` vẫn đủ sáu, tức không dự án nào bị xóa. Trên code hiện tại danh sách có cả sáu |
| Chỉ ẩn khi tệp nói rõ là bài học | Unit test | `ProjectFormatTest.decode_unreadable_isLessonOnlyWhenTheFileSaysSo`: đối chứng một bài học bị cắt cụt thì `true`; `false` khi tên dự án thường chép đúng phần đầu của tệp bài học, khi tệp bị cắt trước `kind`, khi `kind` là loại lạ của bản sau, khi `kind` không phải object, khi thiếu `kind` |
| Mọi lý do hỏng đều mang `isLesson` | Unit test có sẵn, câu mới | Bảy test ở mục 3.5 |
| KB-3, tiêu chí 3: số dự án không đổi | Unit test có sẵn | `DefaultProjectRepositoryTest.createdCount_ignoresDuplicateLessonAndExternalWrites` |

Không có bước kiểm tra thủ công: tệp của app nằm trong bộ nhớ riêng, người thử không làm hỏng được trên bản staging.

**Ngoại lệ viết test trước:** Không có.

### 4.1. Chạy thử

Không bắt buộc (E dưới 2), nhưng đã chạy thử ngày 2027-01-01 trên `ae706bf`, phiên cloud Linux, bằng code và test ở mục 3.1, không commit.

- **Code hiện tại (chỉ thêm `isLesson` mặc định):** `./gradlew :core:project:testDebugUnitTest --max-workers=2`: 225 test, một test đỏ, `projects_excludesUnreadableLessonProjects`: danh sách có sáu mã thay vì ba. Lỗi của ticket tái hiện được.
- **Code thử, test cũ chưa sửa:** đúng bảy test ở mục 3.5 đỏ, chỉ vì thiếu `isLesson = true`.
- **Code thử, test đã sửa:** `:core:project:ktlintFormat`, `:core:project:testDebugUnitTest`: qua.
- **Ở bước 3 của phiên:** chưa chạy riêng lượt có đủ test mới mà chưa có code. Dự kiến đỏ: hai test mới và bảy test của mục 3.5.
- **`scripts/check.sh` trên code thử:** đang chạy; kết quả ghi ở lần cập nhật sau.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** điểm 7, module core dùng chung (`:core:project`). Không chạm điểm 9: không đổi định dạng lưu, không chuyển đổi dữ liệu.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Bốn file của một module, thêm trường vào kiểu công khai `ProjectReadResult` |
| B. Độ rõ của yêu cầu | 1 | Ticket rõ; cách nhận ra và ca không nhận ra do AI đề xuất (mục 8) |
| C. Khả năng kiểm chứng tự động | 0 | Mọi ca có unit test |
| D. Ảnh hưởng chéo | 1 | Các feature đọc `ProjectReadResult`, nhưng giá trị mặc định giữ nguyên hành vi |
| E. Độ mới của kỹ thuật | 0 | Cùng cách với `readName` |
| **Tổng** | 4 | **Mức: Cao** (vì chạm điểm chặn 7) |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `ProjectReadResult`, dùng ở `:feature:editor`, `:feature:export`, `:feature:lessons`, `:feature:projects`. Chúng chỉ kiểm loại kết quả hay dựng kết quả trong test bằng tham số sẵn có, nên không phải sửa.
- Task khác trong sprint có thể xung đột: không thấy. T-069 chỉ sửa `:feature:editor`.
- Đề xuất thứ tự chạy: độc lập, xếp trước hay sau đều được.

## 7. Điều kiện dừng riêng

Phải đổi định dạng `project.json`, tệp mẫu `project-v1.json`, hay làm một dự án thường bị ẩn để test qua thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Dự án bài học hỏng tới mức không còn nhận ra được thì sao?** (tệp rỗng, không mở được, hay hỏng ngay phần đầu)
   - Đề xuất của AI: vẫn hiện thành thẻ không đọc được, người dùng xóa được. Giấu nhầm một dự án thật tệ hơn, và app ghi tệp theo kiểu an toàn nên ca này hiếm.
2. **Dự án bài học hỏng bị ẩn thì không xóa được từ danh sách nữa, và nằm lại trên máy.** Chấp nhận không?
   - Đề xuất của AI: chấp nhận. Việc làm lại từ đầu một bài có dự án hỏng đã nằm ngoài phạm vi ticket (plan T-052, câu hỏi 2); dọn dự án hỏng nên làm cùng ticket đó.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:**
- **Người duyệt:**
- **Ghi chú:**

## 10. Nhật ký thực hiện
