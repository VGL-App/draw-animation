---
ticket: T-073
title: Dự án bài học bị hỏng không hiện trong danh sách dự án
status: done
version: 1
risk_score: 6
risk_level: high
token_estimate: 5.4M         # trung vị cỡ S của scripts/token-usage.py estimate (19 task)
blocking_points: [core]
run_order: 2
reviewer: Nhật
cross_reviewer: Nhật
approved_at: 2027-01-02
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
| `features/projects/spec.md`, KB-2, trường hợp đặc biệt (câu hỏi 9) | Khi một dự án không đọc được thì thẻ của nó vẫn hiện với tên (nếu đọc được) và ảnh thu nhỏ trống; menu của thẻ chỉ còn "Delete"; app không tự xóa dự án | Áp cho dự án của người dùng, giữ nguyên. Dự án bài học theo KB-3 của spec bài học, nên hai spec không mâu thuẫn. Dự án không nhận ra được loại cũng vẫn hiện |

Thiết kế tham chiếu: Không có thiết kế riêng.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0019 (log), ADR-0031 (mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

`ProjectReadResult.Corrupt` và `NewerVersion` có thêm `isLesson`, mặc định `false`, nghĩa là "không phải, hoặc không biết". `ProjectFormat.decode` điền nó theo hai cách:

1. **Tệp còn là JSON** (sai nội dung, thiếu phiên bản, phiên bản lạ hay mới hơn): đọc `project.kind.type`, bằng `"lesson"` thì là bài học. Cùng kiểu với `readName` đang đọc tên.
2. **Tệp không còn là JSON** (ví dụ bị cắt cụt): so phần đầu tệp với đúng dạng `encode` ghi ra, `formatVersion`, `project`, `id`, `kind`. Chữ người dùng nhập không khớp được, vì dấu nháy trong chuỗi JSON luôn được escape. Mẫu neo ở đầu tệp để tệp có rác ở đầu thì không tính, và không phải quét cả tệp. Mẫu cần `kind` đứng ngay sau `id` trong `Project`; đổi thứ tự thì test có đối chứng sẽ đỏ.

`FileProjectStore.decode` (mã trong tệp khác tên thư mục) lấy loại từ dự án đã đọc được. `DefaultProjectRepository.loadAll` bỏ qua `Corrupt` và `NewerVersion` có `isLesson`.

**Ca không nhận ra được, dự án vẫn hiện trong danh sách:** tệp không đọc được (`UNREADABLE_FILE`, kể cả lỗi đọc nhất thời khi tệp còn nguyên), tệp rỗng hay toàn byte 0, tệp hỏng ngay trước hay trong phần `kind`, tệp còn là JSON nhưng mất `kind`, hay bản app sau này chuyển chỗ trường `kind`. Tệp được ghi vào tệp tạm, đồng bộ rồi mới đổi tên, nên các ca hỏng này hiếm.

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
index 37093fe..4dbdbe4 100644
--- a/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/ProjectFormat.kt
+++ b/core/project/src/main/kotlin/com/vgl/draw/animation/core/project/storage/ProjectFormat.kt
@@ -32,6 +32,16 @@ internal object ProjectFormat {
     private const val MAX_PERCENT = 100
     private const val FORMAT_VERSION_KEY = "formatVersion"
 
+    /**
+     * The start of a lesson's file as [encode] writes it, for a file that is no longer JSON (cut short, say). Text typed
+     * by the user cannot look like it: its quotes are escaped. Anchored, so only the start of a file is read.
+     * It needs `kind` to stay right after `id` in [Project].
+     */
+    private val LESSON_START = Regex(
+        """\A\s*\{\s*"formatVersion"\s*:\s*\d+\s*,\s*"project"\s*:\s*\{\s*"id"\s*:\s*"[^"]*"\s*,""" +
+            """\s*"kind"\s*:\s*\{\s*"type"\s*:\s*"lesson"""",
+    )
+
     private val json = Json {
         encodeDefaults = true
         explicitNulls = true
@@ -88,15 +98,21 @@ internal object ProjectFormat {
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
@@ -105,9 +121,9 @@ internal object ProjectFormat {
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
 
@@ -127,6 +143,13 @@ internal object ProjectFormat {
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
index 29b90a5..f420b43 100644
--- a/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt
+++ b/core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt
@@ -17,6 +17,7 @@ import com.vgl.draw.animation.core.project.model.Resolution
 import com.vgl.draw.animation.core.project.storage.CorruptReason
 import com.vgl.draw.animation.core.project.storage.FileProjectStore
 import com.vgl.draw.animation.core.project.storage.ProjectFile
+import com.vgl.draw.animation.core.project.storage.ProjectFormat
 import com.vgl.draw.animation.core.project.storage.ProjectReadResult
 import com.vgl.draw.animation.core.project.storage.ProjectStore
 import java.io.File
@@ -268,6 +269,29 @@ class DefaultProjectRepositoryTest {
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
+        val mine = List(4) { ProjectId.random() }
+        writeRaw(mine[0], text("regular"))
+        writeRaw(mine[1], text("regular", version = 99))
+        writeRaw(mine[2], text("regular", end = ""))
+        // Whole files, but each in the folder of another project.
+        writeRaw(mine[3], ProjectFormat.encode(project("Moved")))
+        writeRaw(ProjectId.random(), ProjectFormat.encode(project("Lesson", kind = ProjectKind.Lesson("walk", 0))))
+
+        val items = repo(store).projects.first()
+
+        assertEquals(mine.map { it.value }.sorted(), items.map { it.id.value })
+        assertEquals(8, store.ids().size)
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
index 0cab880..8ffb95e 100644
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
@@ -97,11 +100,36 @@ class ProjectFormatTest {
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
+        assertFalse("not at the start", isLesson("x" + ProjectFormat.encode(TestProjects.full()).dropLast(1)))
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
@@ -114,7 +142,7 @@ class ProjectFormatTest {
     fun decode_invalidContentWithName_keepsName() {
         val text = editSample { project -> project["frames"] = JsonArray(emptyList()) }
         assertEquals(
-            ProjectReadResult.Corrupt("My animation 3", CorruptReason.INVALID_CONTENT),
+            ProjectReadResult.Corrupt("My animation 3", CorruptReason.INVALID_CONTENT, isLesson = true),
             ProjectFormat.decode(text),
         )
     }
@@ -195,6 +223,7 @@ class ProjectFormatTest {
         val result = ProjectFormat.decode(editSample(version = JsonPrimitive(0)) {})
         assertTrue("$result", result is ProjectReadResult.Corrupt)
         assertEquals(CorruptReason.UNKNOWN_VERSION, (result as ProjectReadResult.Corrupt).reason)
+        assertTrue("the sample is a lesson", result.isLesson)
     }
 
     @Test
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

`scripts/existing-tests.py` đã chạy: 6 test nhóm "Cần xem trước", 116 test nhóm "Nên xem", khớp vì dùng `ProjectReadResult`, `encode` hay `duplicate`. Không đọc từng thân test; thay vào đó đã tìm mọi chỗ dựng `Corrupt(...)`, `NewerVersion(...)` trong test của mọi module, và chạy `scripts/check.sh` với code thử (mục 4.1).

Tệp mẫu `project-v1.json` và `TestProjects.full()` là dự án bài học, nên các câu so bằng kết quả hỏng phải có thêm `isLesson = true`. Các câu này so bằng như cũ, không nới. Không sửa tệp mẫu.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Kết quả hỏng chỉ có tên và lý do | "`Corrupt` và `NewerVersion` có thêm `isLesson`" | `ProjectFormatTest.decode_newerFormatVersion_returnsNewerVersion` | `NewerVersion(2, "My animation 3", isLesson = true)` |
| Như trên | Như trên | `ProjectFormatTest.decode_missingVersion_keepsName`, `decode_versionNotNumber_keepsName` | `Corrupt("My animation 3", CorruptReason.MISSING_VERSION, isLesson = true)` |
| Như trên | Như trên | `ProjectFormatTest.decode_invalidContentWithName_keepsName` | `Corrupt("My animation 3", CorruptReason.INVALID_CONTENT, isLesson = true)` |
| Như trên | "so phần đầu tệp" | `ProjectFormatTest.decode_invalidJson_returnsCorruptWithoutName` | `Corrupt(null, CorruptReason.INVALID_JSON, isLesson = lesson)`, với `lesson` là `true` cho nửa đầu tệp mẫu, `false` cho hai chuỗi kia |
| Như trên | "mã trong tệp khác tên thư mục" | `FileProjectStoreTest.read_idMismatch_returnsCorrupt` | `Corrupt("My animation 3", CorruptReason.INVALID_CONTENT, isLesson = true)` |
| Như trên | Như trên | `FileProjectStoreTest.read_corrupt_logsWarningWithoutNameOrId` | `NewerVersion(2, "Secret name", isLesson = true)`; các câu về log giữ nguyên |
| Như trên | "Tệp còn là JSON": phiên bản lạ | `ProjectFormatTest.decode_olderVersionWithoutMigration_returnsCorrupt` | Hai câu cũ giữ; thêm câu `assertTrue("the sample is a lesson", result.isLesson)` |
| Dự án thường hỏng hay mới hơn vẫn hiện | Không đổi | `DefaultProjectRepositoryTest.projects_unreadableKeepsNameAndNewerFlag`, `projects_hundredWithOneCorrupt_allListed` | Giữ |
| Dự án bài học đọc được không hiện | Không đổi | `DefaultProjectRepositoryTest.projects_excludesLessonProjects` | Giữ |

Các câu trên là việc của plan (viết sẵn ở đây), không tính vào giới hạn ba câu của ADR-0031.

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-3, tiêu chí 3: dự án bài học không đọc được không hiện; dự án thường không đọc được vẫn hiện | Unit test | `DefaultProjectRepositoryTest.projects_excludesUnreadableLessonProjects`: bốn dự án bài học (sai nội dung, phiên bản 99, bị cắt cụt, mã trong tệp khác thư mục) và bốn dự án thường cùng bốn kiểu hỏng; danh sách chỉ có bốn dự án thường; `store.ids()` vẫn đủ tám, tức không dự án nào bị xóa. Trên code hiện tại danh sách có cả tám |
| Chỉ ẩn khi tệp nói rõ là bài học | Unit test | `ProjectFormatTest.decode_unreadable_isLessonOnlyWhenTheFileSaysSo`: đối chứng một bài học bị cắt cụt thì `true`; `false` khi tên dự án thường chép đúng phần đầu của tệp bài học, khi phần đầu tệp bài học không nằm ở đầu tệp, khi tệp bị cắt trước `kind`, khi `kind` là loại lạ của bản sau, khi `kind` không phải object, khi thiếu `kind` |
| Mọi lý do hỏng, trừ `UNREADABLE_FILE`, đều mang `isLesson` | Unit test có sẵn, câu mới | Tám test ở mục 3.5 |
| KB-3, tiêu chí 3: số dự án không đổi | Unit test có sẵn | `DefaultProjectRepositoryTest.createdCount_ignoresDuplicateLessonAndExternalWrites` |

Không có bước kiểm tra thủ công: tệp của app nằm trong bộ nhớ riêng, người thử không làm hỏng được trên bản staging.

**Ngoại lệ viết test trước:** Không có.

### 4.1. Chạy thử

Không bắt buộc (E dưới 2), nhưng đã chạy thử ngày 2027-01-01 trên `ae706bf`, phiên cloud Linux, bằng code và test ở mục 3.1, không commit.

- **Khung rỗng (chỉ thêm `isLesson` mặc định) và đủ test:** `./gradlew :core:project:testDebugUnitTest --max-workers=2`: 226 test, 10 đỏ, đúng lý do: hai test mới và tám test của mục 3.5. Lỗi của ticket tái hiện được: danh sách có cả dự án bài học hỏng.
- **Code thử:** cùng lệnh, 226 test, 0 lỗi; `:core:project:ktlintFormat` không báo lỗi.
- **Phá code ở hai chỗ:** dự án lệch mã luôn tính là bài học thì `projects_excludesUnreadableLessonProjects` đỏ; bỏ neo đầu tệp thì `decode_unreadable_isLessonOnlyWhenTheFileSaysSo` đỏ.
- **`scripts/check.sh` trên code thử:** QUA trong một lượt, "Test JVM: 5180 test, 0 lỗi. Ảnh screenshot: 287", trên đúng khối code ở mục 3.1.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** điểm 7, module core dùng chung (`:core:project`). Không chạm điểm 9: không đổi định dạng lưu, không chuyển đổi dữ liệu.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Bốn file của một module, thêm trường vào kiểu công khai `ProjectReadResult` |
| B. Độ rõ của yêu cầu | 1 | Ticket rõ; cách nhận ra và ca không nhận ra do AI đề xuất (mục 8) |
| C. Khả năng kiểm chứng tự động | 0 | Mọi ca có unit test |
| D. Ảnh hưởng chéo | 3 | Đổi nội dung `ProjectRepository.projects` mà `:feature:projects` hiển thị |
| E. Độ mới của kỹ thuật | 0 | Cùng cách với `readName` |
| **Tổng** | 6 | **Mức: Cao** (vì chạm điểm chặn 7) |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `ProjectReadResult`, dùng ở `:feature:editor`, `:feature:export`, `:feature:lessons`, `:feature:projects`. Chúng chỉ kiểm loại kết quả hay dựng kết quả trong test bằng tham số sẵn có, nên không phải sửa. `ProjectRepository.projects` còn được đọc ở `DefaultSettingsBackupRepository` (chỉ đếm dự án đọc được) và `DefaultLessonOpener` (không dùng danh sách trả về): không đổi.
- Task khác trong sprint có thể xung đột: không thấy. T-069 chỉ sửa `:feature:editor`.
- Đề xuất thứ tự chạy: sau T-075 (câu hỏi 2). Cùng một danh sách chạy được; T-075 dừng thì bỏ qua T-073.

## 7. Điều kiện dừng riêng

Phải đổi định dạng `project.json`, tệp mẫu `project-v1.json`, hay làm một dự án thường bị ẩn để test qua thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Dự án bài học hỏng tới mức không còn nhận ra được thì sao?** (tệp rỗng, không mở được, hay hỏng ngay phần đầu)
   - Đề xuất của AI: vẫn hiện thành thẻ không đọc được, người dùng xóa được. Giấu nhầm một dự án thật tệ hơn, và app ghi tệp theo kiểu an toàn nên ca này hiếm.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01).
2. **Ẩn thẻ hỏng thì mất luôn cách tự gỡ một bài bị kẹt. Chấp nhận không?** Hiện nay, bài đang dở có dự án hỏng thì mở bài luôn báo lỗi; người dùng xóa thẻ hỏng ở danh sách dự án thì bài mở lại được từ đầu. Sau plan này thẻ không còn, nên bài đó báo lỗi mãi, trừ khi xóa dữ liệu app.
   - Đề xuất của AI: chấp nhận, và mở một ticket "làm lại từ đầu bài có dự án hỏng", chạy trước hay ngay sau ticket này. Hiện chưa có ticket nào cho việc đó (plan T-052, câu hỏi 2). Cách khác là chờ ticket ấy xong rồi mới chạy T-073.
   - Trả lời: làm ticket "làm lại từ đầu bài có dự án hỏng" trước, rồi mới chạy T-073. Anh Nhật đồng ý trong phiên ngày 2027-01-01 ("Đồng ý cả ba việc, triển khai theo đề xuất"). Ticket đó là T-075. Đây chưa phải lời duyệt plan này.

**Rà soát độc lập (2027-01-01, agent mới, chỉ đọc, cả code thử):** 0 chặn, 6 nên sửa, 4 ghi chú. Đã sửa: hệ quả ở câu hỏi 2; test cho dự án lệch mã, phiên bản lạ, neo đầu tệp; lý do của mẫu; trích spec projects; mục 3.5 và 4.1; điểm D; danh sách ca không nhận ra được. Phần sửa chưa được rà soát lại.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật
- **Ghi chú:** Chủ feature duyệt ngày 2027-01-01, trong phiên, AI ghi theo lời anh Nhật: "Đồng ý duyệt toàn bộ", trả lời câu hỏi: "Anh có đồng ý cả 7 đề xuất và duyệt ba plan T-075 (#206), T-073 (#203), T-069 (#204) không?"
- **Duyệt chéo:** Nhật, 2027-01-02. Nhóm chỉ có một dev nên anh Nhật vừa duyệt vừa duyệt chéo (`docs/risk-scoring.md`). AI ghi theo lời anh Nhật trong phiên: "Đồng ý duyệt toàn bộ.", trả lời câu hỏi: "Anh có đồng ý duyệt chéo plan T-073, duyệt danh sách chạy RUN-20270101-02, cho tôi merge PR #207 để phiên tự chạy bắt đầu ngay, rồi đóng ba PR plan cũ #203, #204 và #206 không?"

## 10. Nhật ký thực hiện

### RUN-20270101-02, phiên bản plan 1

- **Kết quả:** đã merge (PR #209, commit merge `5293ac7`, 2027-01-02 02:39 UTC).
- **Nhánh, PR:** `claude/T-073-du-an-bai-hoc-hong`, PR #209. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** áp khối diff ở mục 3.1, áp sạch, không khác dòng nào: test và `ProjectReadResult.kt` (`eac8ee4`), rồi ba tệp còn lại (`e076d6f`). Lượt đỏ và cổng chất lượng chạy trong lúc chờ CI của T-075, trên cây file trùng với nhánh đã đẩy.
- **Test viết trước:** test JVM mọi module: 5205 test, 10 đỏ, đúng hai test mới và tám câu của mục 3.5, đúng lý do.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 3 ghi chú (báo cáo phiên, mục Cần người kiểm tra).
- **Kết quả CI:** hai phần của `scripts/check.sh` chạy cùng lúc trong hai worktree: phần Gradle qua, 5205 test, 0 lỗi, 290 ảnh; `scripts/tests/run.sh` lần đầu đỏ một test chập chờn không liên quan (SIGPIPE, bài học L-038), chạy lại cả bộ thì qua. `pr-check` 53235066884 xanh, một vòng. `main-guard` 53237046304 xanh.
- **Lệch so với plan:** Không có.
- **Cần người xem:** Không có bước kiểm thủ công.
