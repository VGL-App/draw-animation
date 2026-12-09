---
ticket: T-061
title: Màn vẽ khi thiếu bộ nhớ: lưu, nén ảnh, bước hoàn tác
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 4                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: low              # low | medium | high
token_estimate: 6.6M         # trung vị cỡ S của scripts/token-usage.py estimate (7 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-061: MÀN VẼ KHI THIẾU BỘ NHỚ: LƯU, NÉN ẢNH, BƯỚC HOÀN TÁC

## 1. Tóm tắt

Sửa bốn điểm mà rà soát độc lập của T-020 và T-021 nêu (RUN-20261208-01, mục Cần người kiểm tra: T-020 ghi chú 1 và 5, T-021 ghi chú 2 và 3), đều trong `:feature:editor`, không chạm `:core:project`, không thêm chuỗi: (1) không chép được ô thì vòng lưu tính là lỗi, quay lại và Export ở lại màn và báo bằng thông báo lưu lỗi có sẵn; (2) `Bitmap.compress` trả `false` thì kho ném `IOException`, không bao giờ trả PNG thiếu, ViewModel bắt lỗi, tính vòng lưu là lỗi và đánh dấu lại ô để thử lại; (3) chép vùng cho bước hoàn tác hết bộ nhớ thì nét vẫn vẽ, app không dừng, lịch sử hoàn tác bị xóa; (4) hoàn tác nét đầu trên ô chưa từng có ảnh ngoài bộ nhớ thì ô về "không có ảnh", không ghi PNG trong suốt. Test thiếu bộ nhớ dựng bằng điểm nối (`copyImage` có sẵn, `copyArea` và `compressPng` mới), không cấp phát thật. Code đã chạy thử trong worktree riêng và qua `scripts/check.sh` (mục 4.1); mục 3.1 dán nguyên phần code chính.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-16, trường hợp đặc biệt | Khi bộ nhớ máy đầy và không lưu được thì báo cho người dùng, app không dừng đột ngột, phần đang vẽ vẫn còn trên màn | "Không lưu được" gồm cả hai trường hợp ticket nêu: không chép được ô (`Bitmap.copy` trả `null`, thiếu RAM) và không nén được PNG (`Bitmap.compress` trả `false`). Cả hai đi cùng đường với lần ghi lỗi `FAILED` của T-020: dòng phụ "unsaved", thông báo "Couldn't save your drawing. Trying again soon." (chuỗi `editor_save_failed` có sẵn), quay lại lần đầu ở lại màn với "Couldn't save. Press back again to leave without saving." (`editor_save_leave_again`), Export không mở, đồng hồ 25 giây thử lại. Nét còn trên màn và ô vẫn mang dấu `edited` để thử lại |
| KB-16, tiêu chí 3 | Khi rời màn vẽ, bấm Xuất hay chuyển app sang nền thì app lưu xong trước | Không đổi luồng của T-020; chỉ thêm: vòng lưu bỏ sót ô (chép hay nén hỏng) không được coi là "lưu xong" |
| KB-16, tiêu chí 1 | Dòng phụ hiện "saved" khi đã lưu xong | Hoàn tác nét đầu trên ô chưa có tệp: ô trở lại đúng như lúc đọc, không còn gì phải ghi, dòng phụ về "saved" ngay |
| KB-11, tiêu chí 1 | Khi bấm hoàn tác thì thao tác gần nhất bị bỏ | Hoàn tác nét đầu trên ô chưa có tệp: ô về "không có ảnh" (`bitmap == null`, giải phóng 8 MB ở 1080p), tự lưu không ghi PNG trong suốt. Ô đã có ảnh ngoài bộ nhớ (đọc từ tệp, PNG đang chờ ghi, hay đã lấy ra để lưu) thì giữ cách cũ: xóa vùng, ghi đè, vì tệp hay PNG chờ ghi đang giữ nét đó |
| KB-11 (ticket, điểm 3) | Nét vẫn vẽ khi thiếu bộ nhớ, app không dừng, bước đó không hoàn tác được | `CellPatch.capture` bắt `OutOfMemoryError`, trả mảnh "mất" (`lost`). ViewModel không đẩy bước đó vào lịch sử và xóa cả lịch sử: bước cũ hơn mà hoàn tác sẽ đặt lại điểm ảnh của nó lên nét không ghi được (câu hỏi 1). Nút hoàn tác và làm lại mờ đi, không có thông báo (câu hỏi 2) |

Không làm: ghi chú 2, 3, 4, 6 của rà soát T-020 và ghi chú 1, 4 của T-021 (ticket, mục Không bao gồm).

Thiết kế tham chiếu: Không có thiết kế riêng (docs/ops/design-workflow.md); không đổi giao diện, không ảnh chuẩn nào đổi.

ADR liên quan: ADR-0019 (log không có id, không có nội dung), ADR-0029, ADR-0031 (test có sẵn, mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

Đường dẫn viết tắt: `…/editor/` cho `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/`.

**Điểm 1, không chép được ô.** `saveRound` ghi lại `copyFailed = frame.layers.any { it.edited }` ngay sau `takeEdited()` (cùng luồng chính, không có điểm dừng giữa hai câu, nên nét mới không lọt vào). Sau `saveCells` (hay khi không có gì để ghi), nếu `copyFailed` và lần ghi không tự lỗi (`outcome` là `null` hay `SAVED`) thì gọi `onFailed(SaveOutcome.FAILED, "NO_MEMORY", trigger)`. `onFailed` là phần chung tách từ nhánh `NO_SPACE, FAILED` của `onSaveOutcome`: bật `lastSaveFailed`, log `warn("Save: <lý do> trigger=<trigger>")`, báo theo luật của T-020 (`reportsEveryFailure` hay chưa báo từ lần ghi được gần nhất), `armTimer()`. Nhờ `lastSaveFailed`, `onBackClick` bật `leaveUnsavedArmed` và ở lại, `onExportClick` không phát `Export`, ảnh thu nhỏ không vẽ. Ô khác (khung đã rời) vẫn được ghi trong cùng vòng; vòng vẫn tính là lỗi. Lần ghi đã lỗi (`NO_SPACE`, `FAILED`, `GONE`) thì không báo thêm lần thứ hai.

**Điểm 2, không nén được PNG.** `DefaultEditorRepository.encode` ném `IOException("PNG not made")` khi hàm nén trả `false`, nên `pack`, `packEdited`, `packPatch` không bao giờ trả mảng byte thiếu (`pack` vẫn `recycle` ảnh nhờ `finally` có sẵn). Hàm nén là tham số `compressPng` của constructor chính; Hilt dùng constructor phụ `@Inject` năm tham số như cũ, truyền `PNG_COMPRESS` (gọi `Bitmap.compress` như trước). Trong ViewModel:

- `startPacking` bắt `IOException` quanh `pack()`: không thêm gì vào `editedCells`, bật `packFailed`, gọi `onFailure`. Vòng lưu đọc rồi xóa `packFailed` sau `joinAll()`, và báo `onFailed(FAILED, "NOT_PACKED", trigger)` như điểm 1.
- Đường nén ảnh của khung đang mở (`takeEdited` rồi `pack`): `onFailure` bật lại `edited` của các ô vừa lấy, nên vòng sau chép và nén lại. Ảnh trên màn vẫn giữ nét.
- Đường nén khung đã rời (`keepStrokes` rồi `packEdited`): lỗi được báo; nét của khung đó không giữ lại được khi khung được đọc lại (giới hạn đã biết, câu hỏi 3).
- `packLater` (mảnh của bước hoàn tác) bắt `IOException`, log `warn("Undo: patch not packed")`; ảnh thô ở lại trong `CellPatch` (lệnh `raw = null` nằm sau lời gọi nén), nên bước vẫn hoàn tác được. Không có việc này thì `IOException` mới của `packPatch` làm app dừng.

**Điểm 3, chép vùng hết bộ nhớ.** `CellPatch.capture(cell, rect, copy)` nhận hàm chép (mặc định `CellPatch.copyForUndo`, đúng lệnh `Bitmap.createBitmap` cũ) và bắt `OutOfMemoryError`, trả mảnh `lost = true` không có điểm ảnh (`prepare` trả `false`, `restore` trả `false`, `pack` không làm gì). `FrameContent` thêm tham số `copyArea` (mặc định `CellPatch.copyForUndo`), `commitStep` truyền nó cho `capture`; chữ ký `commitStep` giữ nguyên (T-022 dựa vào điều này). `commitStroke`: `step.before.lost` thì `history.clear()` và log `warn("Undo: history cleared (no memory)")`, không đẩy bước; nét vẫn vẽ, `revision` tăng, tự lưu như mọi nét. Nét đầu trên ô trống không chép gì nên không bao giờ "mất".

**Điểm 4, hoàn tác về ô trống.** `LayerCell` thêm `stored`: `true` khi ô được đọc có ảnh (từ tệp hay từ PNG chờ ghi), khi `takeEdited` lấy ảnh của ô để lưu, và khi `keepStrokes` sắp nén ô của khung rời đi (PNG chờ ghi; kho thật đọc lại khung thành đối tượng mới có ảnh nên đã `stored`, kho giả của test dùng lại cùng đối tượng). `CellPatch.restore` của mảnh "empty": ô có ảnh mà `stored == false` thì `bitmap = null`, `edited = false`, trả `true`. Đúng vì mảnh "empty" chỉ được hoàn tác khi mọi bước sau nó trên cùng ô đã được hoàn tác (lịch sử theo thứ tự, giới hạn 50 bỏ bước cũ nhất, điểm 3 xóa cả lịch sử). `applyStep`: sau khi áp bước, khung còn ô `edited` thì `markUnsaved()` như cũ, không thì `updateSaveStatus()` (dòng phụ về "saved" khi không còn gì chờ ghi). Ô `stored` giữ cách của T-021: xóa vùng, `edited = true`, tự lưu ghi đè.

**Mọi đường tới việc lưu bị bỏ sót** (docs/CLAUDE.md, mục Khi viết plan): vòng lưu là đường duy nhất tới `saveCells` (`requestSave`), nên kiểm `copyFailed` và `packFailed` trong `saveRound` phủ mọi trigger: đồng hồ (`copyFails_timerTriesAgain`), quay lại (`copyFails_back_staysAndReports`, `packFails_reportsAndTriesAgain`, `packFailsForFrameLeft_reported`), Export (`copyFails_export_noExportEffect`), ra nền và `onCleared` (cùng hàm, trigger `BACKGROUND`, không có người xem thông báo nên không test riêng). Nén lỗi đến từ hai đường (`takeEdited` của vòng lưu, `keepStrokes` khi đổi khung), mỗi đường một test.

**Code đã chạy thử** (worktree `draw-animation-t061trial` từ `origin/main` a2abd95; diff đầy đủ cả test ở `/private/tmp/claude-501/-Users-khacnhat-Projects-draw-animation/647d3551-9ad2-49b2-b26f-61627ee690c5/scratchpad/t061-trial.diff`). Phần code chính, nguyên văn:

`…/editor/drawing/FrameContent.kt`:

```kotlin
class LayerCell(val layerId: LayerId, val visible: Boolean, bitmap: Bitmap?) {
    var bitmap: Bitmap? = bitmap
        internal set
    var edited: Boolean = false
        internal set

    /**
     * An image of this cell is, or may soon be, outside this memory: the cell was read with an image (from the project
     * or from strokes packed and not written yet), or its image was taken for saving since. Undoing the cell back to
     * empty drops its image only while this is false: nothing then has to be written (plan T-061).
     */
    var stored: Boolean = bitmap != null
        internal set
}

class FrameContent(
    // ... các tham số cũ ...
    private val copyImage: (Bitmap) -> Bitmap? = copyForSaving,
    internal val copyArea: (Bitmap, Rect) -> Bitmap = CellPatch.copyForUndo,
) {
    // takeEdited: sau `cell.edited = false` thêm `cell.stored = true`
```

KDoc của lớp thêm câu: "[copyArea] copies the part of a cell a stroke is about to change, for its step of the history ([commitStep]); a test replaces it with one that throws [OutOfMemoryError]."

`…/editor/drawing/StrokeStep.kt`, trong `commitStep`: `val before = CellPatch.capture(cell, stroke.bounds(width, height), copyArea)`.

`…/editor/drawing/CellPatch.kt`:

```kotlin
/**
 * ... (KDoc cũ) ...
 *
 * A patch is [lost] when memory was too short to copy the pixels: it holds nothing and can never be put back.
 */
class CellPatch private constructor(
    val rect: Rect,
    private var raw: Bitmap?,
    private val empty: Boolean,
    val lost: Boolean = false,
) {
    // pack, prepare: không đổi

    fun restore(cell: LayerCell, width: Int, height: Int): Boolean {
        if (empty) {
            val image = cell.bitmap
            if (image != null && !cell.stored) {
                // The cell had no image when the step began, and none of it ever left this memory: back to no image,
                // with nothing to write (plan T-061). The steps after this one on the cell were all undone before it.
                cell.bitmap = null
                cell.edited = false
                return true
            }
            if (image != null) {
                // ... xóa vùng như cũ ...
            }
        } else {
            // ... như cũ ...
        }
        cell.edited = true
        return true
    }

    companion object {
        private val REPLACE = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }

        /**
         * How [capture] copies the pixels unless told otherwise. A copy even for the whole canvas: the cell's image is
         * mutable, so createBitmap never hands it back.
         */
        val copyForUndo: (Bitmap, Rect) -> Bitmap = { image, rect ->
            Bitmap.createBitmap(image, rect.left, rect.top, rect.width(), rect.height())
        }

        /**
         * What [cell] shows inside [rect] right now. A [lost] patch when [copy] runs out of memory (up to 8 MB at
         * 1080p, on the main thread): the stroke can still be drawn, it only cannot be undone (plan T-061).
         */
        fun capture(cell: LayerCell, rect: Rect, copy: (Bitmap, Rect) -> Bitmap = copyForUndo): CellPatch {
            val image = cell.bitmap ?: return CellPatch(Rect(rect), raw = null, empty = true)
            val pixels = try {
                copy(image, rect)
            } catch (e: OutOfMemoryError) {
                return CellPatch(Rect(rect), raw = null, empty = false, lost = true)
            }
            return CellPatch(Rect(rect), pixels, empty = false)
        }
    }
}
```

`…/editor/data/DefaultEditorRepository.kt`:

```kotlin
internal class DefaultEditorRepository(
    private val store: ProjectStore,
    private val projects: ProjectRepository,
    private val thumbnails: ProjectThumbnails,
    private val settings: DeviceSettingsRepository,
    private val logger: AppLogger,
    private val compressPng: (Bitmap, OutputStream) -> Boolean,
) : EditorRepository {
    @Inject constructor(
        store: ProjectStore,
        projects: ProjectRepository,
        thumbnails: ProjectThumbnails,
        settings: DeviceSettingsRepository,
        logger: AppLogger,
    ) : this(store, projects, thumbnails, settings, logger, PNG_COMPRESS)

    // ...

    /** The PNG of [image]; throws [IOException] when it could not be made, never hands back part of a PNG (plan T-061). */
    private fun encode(image: Bitmap): ByteArray {
        val png = ByteArrayOutputStream()
        if (!compressPng(image, png)) throw IOException("PNG not made")
        return png.toByteArray()
    }

    private companion object {
        const val TAG = "Editor"
        const val PNG_QUALITY = 100

        /** How a cell or a patch is turned into PNG unless told otherwise; false when it could not be. */
        val PNG_COMPRESS: (Bitmap, OutputStream) -> Boolean = { image, out ->
            image.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, out)
        }
    }
}
```

`…/editor/data/EditorRepository.kt`: KDoc của `packEdited` và `pack` thêm câu "Throws [java.io.IOException] when a PNG cannot be made."

`…/editor/EditorViewModel.kt`:

```kotlin
    /** A PNG could not be made since the latest round began: the next round fails (plan T-061). */
    private var packFailed = false

    // commitStroke, thay `history.push(step)`:
        if (step.before.lost) {
            // No memory to keep what the stroke covered: undoing the steps before it would put their pixels back over
            // it, so none of them can be undone any more (plan T-061).
            history.clear()
            logger.warn(LOG_TAG, "Undo: history cleared (no memory)")
        } else {
            history.push(step)
        }

    // applyStep, thay `markUnsaved()` ở cuối:
        // An undo back to a cell that never had an image leaves nothing to write (plan T-061).
        if (frame.layers.any { it.edited }) markUnsaved() else updateSaveStatus()
        if (undo) packLater(step)

    private fun packLater(step: EditorStep) {
        viewModelScope.launch {
            try {
                step.pack(repository)
            } catch (e: IOException) {
                // The raw pixels stay: the step can still be undone, it only takes more memory.
                logger.warn(LOG_TAG, "Undo: patch not packed")
            }
        }
    }

    private fun keepStrokes(frame: FrameContent?) {
        if (frame == null || frame.layers.none { it.edited }) return
        // Their PNG will wait in memory to be written: an undo back to empty has to write over it.
        frame.layers.filter { it.edited }.forEach { it.stored = true }
        startPacking(frame.frameId, pack = { repository.packEdited(frame) })
    }

    /**
     * Packs on [workScope] and adds the PNG to [editedCells]; after the packing of [frameId] already running. When a
     * PNG cannot be made, nothing is added, [onFailure] runs, and the next round reports it ([packFailed]).
     */
    private fun startPacking(
        frameId: FrameId,
        onFailure: () -> Unit = {},
        pack: suspend () -> Map<LayerId, ByteArray>,
    ) {
        val before = packJobs[frameId]
        val job = workScope.launch {
            before?.join()
            val packed = try {
                pack()
            } catch (e: IOException) {
                logger.warn(LOG_TAG, "Pack failed: ${e.javaClass.simpleName}")
                packFailed = true
                onFailure()
                return@launch
            }
            editedCells[frameId] = editedCells[frameId].orEmpty() + packed
        }
        packJobs[frameId] = job
        job.invokeOnCompletion { packJobs.remove(frameId, job) }
    }

    // saveRound, từ sau `if (projectGone) return` tới `updateSaveStatus()`:
        var copyFailed = false
        current.frame?.let { frame ->
            val images = frame.takeEdited()
            if (images.isNotEmpty()) {
                // A PNG that cannot be made leaves its cell marked again, so the next round tries it again.
                val marked = images.keys
                startPacking(
                    frame.frameId,
                    onFailure = { frame.layers.filter { it.layerId in marked }.forEach { it.edited = true } },
                    pack = { repository.pack(images) },
                )
            }
            // A cell that could not be copied (no memory) is still marked: the round failed, the timer tries again.
            copyFailed = frame.layers.any { it.edited }
        }
        packJobs.values.toList().joinAll()
        val notPacked = packFailed
        packFailed = false
        val cells = editedCells.toMap()
        val outcome = if (cells.isEmpty()) null else repository.saveCells(current.project.id, cells)
        if (outcome != null) onSaveOutcome(outcome, cells, trigger)
        // Strokes left out of the write are a failed save too, unless the write already failed (plan T-061).
        if ((copyFailed || notPacked) && (outcome == null || outcome == SaveOutcome.SAVED)) {
            onFailed(SaveOutcome.FAILED, if (copyFailed) "NO_MEMORY" else "NOT_PACKED", trigger)
        }
        updateSaveStatus()

    // onSaveOutcome: nhánh `SaveOutcome.NO_SPACE, SaveOutcome.FAILED -> onFailed(outcome, outcome.name, trigger)`

    /**
     * A failed round: [reason] is the outcome, or `NO_MEMORY` (a cell not copied) or `NOT_PACKED` (a PNG not made),
     * reported as [SaveOutcome.FAILED] (plan T-061). The status says so, the user is told as [trigger] asks, and the
     * timer tries again.
     */
    private fun onFailed(outcome: SaveOutcome, reason: String, trigger: SaveTrigger) {
        lastSaveFailed = true
        logger.warn(LOG_TAG, "Save: $reason trigger=${trigger.name}")
        if (trigger.reportsEveryFailure || !failureReported) {
            failureReported = true
            effectChannel.trySend(EditorEffect.SaveFailed(outcome, leaving = trigger == SaveTrigger.BACK))
        }
        armTimer()
    }
```

Dòng `if (frame.layers.any { it.edited }) armTimer()` cũ của `saveRound` bỏ: `onFailed` đã gọi `armTimer()`. Log mới (`Save: NO_MEMORY`, `Save: NOT_PACKED`, `Pack failed: IOException`, `Undo: patch not packed`, `Undo: history cleared (no memory)`) không có id, tên hay nội dung (ADR-0019).

**Kho giả và test** (`Fakes.kt`): `sampleFrameContent` nhận thêm `copyArea`; `FakeEditorRepository` thêm `packFails` (`pack`, `packEdited` ném `IOException` sau khi `recycle`), `patchPackFails` (`packPatch` ném `IOException`), `areaCopyFails` (khung của kho ném `OutOfMemoryError("no memory in this test")` khi chép vùng, ngoài ra gọi `CellPatch.copyForUndo`). KDoc của lớp ghi ba cờ.

Test để một cờ lỗi bật ở cuối thì đồng hồ thử lại mãi mỗi 25 giây ảo và `runTest` không bao giờ rảnh: lần chạy thử đầu treo 13 giờ (mục 4.1). Mọi test bật `copyFails` hay `packFails` phải tắt lại trong `finally`, kể cả khi câu khẳng định đỏ: `EditorAutosaveTest` thêm hàm `whileCopyFails { ... }` (bật `copyFails`, chạy khối, tắt trong `finally`), `packFails_reportsAndTriesAgain` dùng `try`/`finally` như vậy. Hai cờ của kho giả `areaCopyFails`, `patchPackFails` không làm đồng hồ chạy lại nên không cần.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `packFailed`, `onFailed`; `saveRound`, `startPacking`, `keepStrokes`, `packLater`, `commitStroke`, `applyStep` theo mục 3.1 |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CellPatch.kt` | `lost`, `copyForUndo`, `capture(cell, rect, copy)` bắt `OutOfMemoryError`; `restore` của mảnh "empty" theo `stored` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | `LayerCell.stored`; tham số `copyArea`; `takeEdited` bật `stored`; KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeStep.kt` | `commitStep` truyền `copyArea` cho `capture`; chữ ký giữ nguyên |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Tham số `compressPng`, constructor phụ `@Inject`, `PNG_COMPRESS`; `encode` ném `IOException` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | KDoc của `packEdited`, `pack`: ném `IOException` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `sampleFrameContent(copyArea)`; `packFails`, `patchPackFails`, `areaCopyFails`; KDoc |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorAutosaveTest.kt` | `whileCopyFails`; 5 test mới của mục 4; viết lại `copyFails_timerTriesAgain` (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorUndoTest.kt` | 4 test mới của mục 4; viết lại ba test của mục 3.5; bỏ hàm phụ `emptyCanvas()` không còn dùng |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeStepTest.kt` | 3 test mới của mục 4; phần dựng của `undo_emptyCell_clearsStroke_marksEdited` (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | 1 test mới của mục 4 |

Khung rỗng của bước 3 (để test biên dịch được và đỏ ở câu khẳng định): `LayerCell.stored` như mục 3.1 nhưng `takeEdited` chưa bật nó; `CellPatch.lost` luôn `false` (`val lost: Boolean get() = false`), `copyForUndo` và tham số `copy` của `capture` (chưa bắt `OutOfMemoryError`), `FrameContent.copyArea` và lời gọi trong `commitStep`; constructor phụ và `compressPng` của kho (chưa dùng trong `encode`). Khung đi vào commit test cùng `Fakes.kt`.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có
- Quảng cáo: Không chạm
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm (chỉ API Android có sẵn: `Bitmap.compress`, `Bitmap.createBitmap`, `java.io.OutputStream`)

### 3.4. Phương án dự phòng

Không có. Code của mục 3.1 đã chạy thử và qua `scripts/check.sh` (mục 4.1).

### 3.5. Hành vi đã có bị đổi

`python3 scripts/existing-tests.py docs/features/editor/plans/T-061-thieu-bo-nho.md` (2026-12-09, trên f93dad1) báo 571 test dùng tên hay tag của các file code trong mục 3.2: 166 ở nhóm "Cần xem trước", 157 ở nhóm "Nên xem", plan đã nhắc 9. Phần lớn là test của module khác khớp vì tên chung (`bounds`, `draw`, `open`, `restore`); plan chỉ sửa `:feature:editor`; đã đọc các test của module trong hai nhóm (`EditorAutosaveTest`, `EditorUndoTest`, `StrokeStepTest`, `FrameContentTest`, `DefaultEditorRepositoryTest`, `EditorViewModelTest`, `EditorRouteTest`, `EditorScreenTest`, `EditorCanvasGestureTest`). Lần chạy thử cho thấy đúng các test dưới đây đỏ vì hành vi plan đổi; mọi test khác của module qua không sửa.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Không chép được ô khi đồng hồ chạy: không ghi, dòng phụ "chưa lưu" (`UNSAVED`), không báo | "nếu `copyFailed` và lần ghi không tự lỗi thì gọi `onFailed(SaveOutcome.FAILED, "NO_MEMORY", trigger)`" | `EditorAutosaveTest.copyFails_timerTriesAgain` | Câu mới, cùng ý định (chép hỏng thì đồng hồ thử lại và ghi được): sau `advanceTo(25_001)`: `saves` rỗng, `assertEquals(SaveStatus.FAILED, status())`, `effects == [SaveFailed(FAILED, leaving = false)]`, log warn `["Save: NO_MEMORY trigger=TIMER"]`; phần đầu nằm trong `whileCopyFails { }`; sau đó như cũ (ghi 1 lần, `firstCell`, `SAVED`) và thêm `effects.size == 1` |
| Hoàn tác nét đầu trên ô trống để lại ảnh trong suốt và đồng hồ ghi nó | "ô có ảnh mà `stored == false` thì `bitmap = null`, `edited = false`" | `EditorUndoTest.strokeThenUndo_oneSaveAfter25Seconds` | Viết lại, cùng ý định (đồng hồ tính từ nét, không từ lần hoàn tác): vẽ `line()` rồi `horizontal(600f)`, chờ 10 000 ms, hoàn tác: `assertClear` tại (500, 600), `assertInk` tại (200, 200), chưa ghi; `advanceTimeBy(15_001)`: ghi 1 lần có ô của khung 1; thêm 60 000 ms vẫn 1 lần, `SAVED` |
| Hoàn tác hết 50 nét trên ô trống: ô là ảnh trống | như trên | `EditorUndoTest.fiftyStrokes_allUndone` | Câu mới: `assertTrue(emptyCanvas().sameAs(bitmap))` thành `assertNull(repository.contentOf(0).layers.single().bitmap)` (chặt hơn: không còn ảnh nào); hai câu `canUndo`, `canRedo` giữ |
| Hoàn tác nhanh hai nét, nét đầu trên ô trống: ô là ảnh trống | như trên | `EditorUndoTest.undoTwiceQuickly_inOrder` | Câu mới: như dòng trên; phần làm lại hai lần (`both.sameAs(bitmap)`) giữ |
| `undo_emptyCell_clearsStroke_marksEdited` giả "ô đã lấy ra để lưu" bằng `edited = false` | "`takeEdited` bật `stored`" | `StrokeStepTest.undo_emptyCell_clearsStroke_marksEdited` | Chỉ đổi phần dựng: `frame.topCell().edited = false` thành `frame.takeEdited().values.forEach { it.recycle() }` rồi `assertFalse(frame.topCell().edited)`, đúng điều chú thích "As after the cell was taken for saving" nói; ba câu khẳng định cũ giữ nguyên (ảnh trong suốt cả canvas, `edited` đúng): đó là hành vi giữ cho ô đã lưu |
| Hoàn tác sau khi đã lưu: ô được ghi lại | Giữ (ô `stored`) | `EditorUndoTest.undo_afterSave_marksUnsavedAndSavesAgain` | Giữ nguyên; là đối chứng của điểm 4 |
| `DefaultEditorRepository(store, projects, thumbnails, settings, logger)` | Thêm constructor chính sáu tham số; năm tham số vẫn có | `DefaultEditorRepositoryTest.newRepository()` | Giữ nguyên |
| `CellPatch.capture(cell, rect)` | Thêm tham số `copy` có mặc định | `StrokeStepTest.patch_coversStrokeOnly`, `patch_wholeCanvas_isCopy` | Giữ nguyên |

Bốn câu khẳng định viết lại ở trên đều có câu mới viết sẵn ở đây, nên phiên làm theo plan, không phải tự viết lại theo ADR-0031.

## 4. Kiểm thử

Dữ liệu chung: `EditorAutosaveTest`, `EditorUndoTest` như T-020, T-021 (`MainDispatcherRule`, `runTest`, kho giả, canvas 1080 x 1920, một layer; `stroke()` của `EditorAutosaveTest` vẽ qua (200, 200); `line()` của `EditorUndoTest` từ (100, 100) tới (300, 300), `horizontal(y)` từ x = 100 tới 900). `StrokeStepTest`: khung 200 x 400 hai layer, `line()` ngang ở y = 100. Thông báo "đỏ trên code hiện tại" là kết quả thật của lần chạy thử trên khung rỗng (mục 4.1).

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-16 đặc biệt, điểm 1, quay lại | Unit test | `EditorAutosaveTest.copyFails_back_staysAndReports`: trong `whileCopyFails`: vẽ, `onBackClick()`: `saves` rỗng, `effects == [SaveFailed(FAILED, leaving = true)]`, `FAILED`, log warn `["Save: NO_MEMORY trigger=BACK"]`, ô còn mực tại (200, 200) và `edited`; quay lại lần nữa: thêm `Leave`, `calls` rỗng. Đỏ trên code hiện tại: `expected:<[SaveFailed(outcome=FAILED, leaving=true)]> but was:<[Leave]>` |
| KB-16 đặc biệt, điểm 1, Export | Unit test | `copyFails_export_noExportEffect`: trong `whileCopyFails`: vẽ, `onExportClick()`: không ghi, `effects == [SaveFailed(FAILED)]`; đối chứng sau khối: `onExportClick()` ghi 1 lần, hiệu ứng cuối là `Export(SAMPLE_PROJECT_ID)`. Đỏ: `expected:<[SaveFailed(outcome=FAILED, leaving=false)]> but was:<[Export(...)]>` |
| KB-16 đặc biệt, điểm 1, đồng hồ | Unit test | `copyFails_timerTriesAgain` (viết lại, mục 3.5). Đỏ: `expected:<FAILED> but was:<UNSAVED>` |
| KB-16 đặc biệt, điểm 1, có ô khác ghi được | Unit test | `copyFailsAfterOtherFrameWritten_roundFails`: vẽ khung 1, mở khung 5 (index 4); trong `whileCopyFails`: vẽ khung 5, `onBackClick()`: ghi 1 lần đúng `firstCell`, `effects == [SaveFailed(FAILED, leaving = true)]`, `FAILED`, log info `["Save: ok cells=1 trigger=BACK"]`, `thumbnailUpdates == 0`. Đỏ: `... but was:<[Leave]>` |
| KB-16 đặc biệt, điểm 2, PNG của khung đang mở | Unit test | `packFails_reportsAndTriesAgain`: `packFails = true` (tắt trong `finally`); vẽ, `onBackClick()`: không ghi, `effects == [SaveFailed(FAILED, leaving = true)]`, `FAILED`, log warn `["Save: NOT_PACKED trigger=BACK"]`, ô `edited` lại; sau `finally`, `advanceTo(25_001)`: ghi 1 lần `firstCell`, `SAVED`. Đỏ: `... but was:<[Leave]>` (và `IOException` không bắt trong `workScope`) |
| KB-16 đặc biệt, điểm 2, PNG của khung đã rời | Unit test | `packFailsForFrameLeft_reported`: vẽ, `packFails = true`, `onFrameClick(4)`: `frameIndex == 4` (app chạy tiếp); `onBackClick()`: không ghi, `effects == [SaveFailed(FAILED, leaving = true)]`, `FAILED`. Đỏ: `... but was:<[Leave]>` |
| KB-16 đặc biệt, điểm 2, kho không trả PNG thiếu | Unit test Robolectric `NATIVE` | `DefaultEditorRepositoryTest.pngNotMade_throwsIOException_neverPartBytes`: kho dựng bằng constructor sáu tham số với hàm nén ghi `[1, 2, 3]` rồi trả `false`; khung đọc thật, `commit` một nét: `packEdited(frame)` ném `IOException` (đối chứng: kho thật trả PNG khác rỗng cho cùng khung); `pack(takeEdited())` ném `IOException` và ảnh đã `recycle`; `packPatch(ảnh 8 x 8)` ném `IOException` (đối chứng: kho thật trả PNG khác rỗng). So loại lỗi bằng `exceptionOrNull() is IOException`. Đỏ: `AssertionError` ở câu `packEdited` (code hiện tại trả 3 byte) |
| Điểm 2, mảnh của bước hoàn tác | Unit test | `EditorUndoTest.patchPackFails_stepStillUndone`: `patchPackFails = true`; vẽ `line()` rồi `horizontal(600f)`: `patchPacks == 1`, log warn `["Undo: patch not packed"]`; hoàn tác: (500, 600) trong, (200, 200) còn mực, `patchUnpacks == 0` (dùng ảnh thô). Đỏ: `expected:<[Undo: patch not packed]> but was:<[]>` |
| KB-11, điểm 3, ViewModel | Unit test | `EditorUndoTest.strokeWithoutMemoryForUndo_drawnNotUndoable`: vẽ `line()` (`canUndo`); `areaCopyFails = true`; vẽ `horizontal(600f)`: mực tại (500, 600), `revision == 2`, `UNSAVED`, `canUndo` và `canRedo` sai, log warn đúng `["Undo: history cleared (no memory)"]`; `onUndoClick()`: hai nét còn, không hiệu ứng; `onBackground()`: ghi 1 lần. Đỏ: `java.lang.OutOfMemoryError: no memory in this test` từ `onStroke` |
| KB-11, điểm 3, mảnh | Unit test Robolectric `NATIVE` | `StrokeStepTest.commitStep_noMemoryForPatch_drawsStepThatCannotUndo`: khung một layer có ảnh, `copyArea` ném `OutOfMemoryError`: `commitStep` trả bước, mực tại (100, 100), `edited`, `before.lost`; `pack` không gọi codec (`packs == 0`), `prepare` sai, `undo` sai, mực còn. Đối chứng: ô trống với cùng `copyArea` cho bước không `lost`. Đỏ: `OutOfMemoryError` |
| KB-11 và KB-16, điểm 4, ViewModel | Unit test | `EditorUndoTest.undoFirstStroke_cellWithoutFile_nothingWritten`: vẽ (`UNSAVED`), hoàn tác: `bitmap == null`, `edited` sai, `SAVED`, `canRedo`; `advanceTimeBy(25_001)`, `onBackground()`: `calls` rỗng. Đối chứng: làm lại: mực tại (200, 200), `onBackground()` ghi 1 lần. Đỏ: `expected null, but was:<android.graphics.Bitmap@...>` |
| Điểm 4, ô có PNG chờ ghi vẫn được ghi đè | Unit test | `EditorUndoTest.undoFirstStroke_afterFrameLeft_writesClearedCell`: vẽ, mở khung 5 rồi khung 1 (PNG chờ ghi `packed = editedGiven[0][layer]`); hoàn tác: (200, 200) trong, ảnh khác `null`, `edited`; `onBackground()`: ô ghi ra khác đối tượng `packed`. Qua trên code hiện tại (hành vi giữ); đối chứng ở dưới |
| Điểm 4, `stored` | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_emptyCell_neverStored_dropsImage`: khung mới, `commitStep`: `edited`, `stored` sai; `undo`: `true`, `bitmap == null`, `edited` sai; `redo`: mực tại (100, 100), `edited`. Đỏ: `expected null, but was:<android.graphics.Bitmap@...>`. `cellReadWithImage_isStored_takenCellIsStored`: ô đọc có ảnh thì `stored`; ô trống vẽ một nét vẫn không `stored`; sau `takeEdited()` thì `stored`. Đỏ: `AssertionError` ở câu sau `takeEdited()` |

Bước đối chứng sau khi code qua (đã chạy thật trong lần chạy thử, 2026-12-09, mỗi lần đổi một chỗ bằng công cụ sửa tệp rồi chạy `./gradlew :feature:editor:testDebugUnitTest --tests '*EditorAutosaveTest' --tests '*EditorUndoTest'`; trong phiên, sau commit code, trả lại bằng `git checkout -- <tệp>`):

1. Bỏ dòng `frame.layers.filter { it.edited }.forEach { it.stored = true }` của `keepStrokes`: đúng một test đỏ, `EditorUndoTest.undoFirstStroke_afterFrameLeft_writesClearedCell` (72 test, 1 đỏ).
2. Đổi điều kiện `(outcome == null || outcome == SaveOutcome.SAVED)` của `saveRound` thành `outcome == null`: đúng một test đỏ, `EditorAutosaveTest.copyFailsAfterOtherFrameWritten_roundFails` (72 test, 1 đỏ).
3. Bỏ dòng `onFailure = { ... }` trong lời gọi `startPacking` của `saveRound` (ô không được đánh dấu lại): đúng một test đỏ, `EditorAutosaveTest.packFails_reportsAndTriesAgain` (72 test, 1 đỏ).
4. Bỏ nét thứ hai (`horizontal(600f)`) của bản viết lại `EditorUndoTest.strokeThenUndo_oneSaveAfter25Seconds`: test đỏ ở câu `assertInk("the first stroke", 200, 200)` (`expected:<ff2f6fe0> but was:<0>`), vì hoàn tác khi đó bỏ nét duy nhất.

Không có kiểm tra thủ công: thiếu RAM và `compress` hỏng không tái hiện được có chủ ý trên máy thật; mọi đường đều có test JVM. Phần kiểm tay "máy đầy" của T-020 vẫn còn ở báo cáo RUN-20261208-01.

**Ngoại lệ viết test trước:** Không có. `undoFirstStroke_afterFrameLeft_writesClearedCell` và bản viết lại của `strokeThenUndo_oneSaveAfter25Seconds` qua ngay trên khung rỗng vì chúng giữ hành vi cũ; mỗi cái có đối chứng đỏ (bước 1 và bước 4 ở trên).

### 4.1. Chạy thử

- **Đã chạy thử:** toàn bộ code của mục 3.1 và mọi test của mục 4, ngày 2026-12-08 tới 2026-12-09, trong worktree `/Users/khacnhat/Projects/draw-animation-t061trial` tạo từ `origin/main` a2abd95 (`git worktree add`), không commit; diff ở scratchpad `t061-trial.diff`.
- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests ...` trên khung rỗng; `./gradlew :feature:editor:testDebugUnitTest` sau khi viết code; `scripts/check.sh`.
- **Kết quả:**
  - Khung rỗng (mục 3.2) với 13 test mới (`EditorAutosaveTest` 5, `EditorUndoTest` 4, `StrokeStepTest` 3, `DefaultEditorRepositoryTest` 1) và các bản viết lại của mục 3.5: 101 test của bốn lớp, đúng 13 đỏ (12 test mới và bản viết lại `copyFails_timerTriesAgain`), mỗi test đỏ đúng lý do ghi ở bảng trên. `undoFirstStroke_afterFrameLeft_writesClearedCell` và bản viết lại của `strokeThenUndo_oneSaveAfter25Seconds` qua (hành vi giữ, có đối chứng). Bản viết lại `copyFails_timerTriesAgain` đỏ đúng câu mới.
  - Lần chạy đầu treo khoảng 13 giờ, log rỗng (người điều phối dừng tiến trình): khi câu khẳng định đỏ lúc `copyFails` còn bật, đồng hồ 25 giây ảo thử lại mãi và `runTest` không bao giờ rảnh. Sửa bằng `whileCopyFails` và `try`/`finally` (mục 3.1); từ đó mọi lần chạy xong trong vài chục giây. Phiên nên chạy Gradle có giới hạn thời gian.
  - Sau khi viết code: cả module 201 test, 2 test có sẵn đỏ ngoài dự đoán ban đầu (`fiftyStrokes_allUndone`, `undoTwiceQuickly_inOrder`, vì ô trở về `null` thay cho ảnh trống); đã đưa vào mục 3.5 với câu mới viết sẵn. Bốn bước đối chứng ở trên cho đúng tên test đỏ.
  - `scripts/check.sh` lần 1: đỏ vì ktlint (dòng dài ở `StrokeStepTest`, đã tách biến `image`) và `LessonsViewModelTest` của `:feature:lessons` (lỗi mockk "Could not initialize class io.mockk.impl.JvmMockKGateway", lỗi chập chờn đã biết, không liên quan). Lần 2 (2026-12-09 01:50 tới 01:58 UTC): qua, "Test JVM: 3642 test, 0 lỗi. Ảnh screenshot: 182", `:feature:editor` 201 test, "Cổng chất lượng: QUA". Không ảnh chuẩn nào đổi.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không sửa `:core:*` (điểm chặn 7), không thêm quyền, thư viện, sự kiện, chuỗi hay khóa lưu trữ.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 1 | 6 file code và 5 file test, đều trong `:feature:editor`; giao diện công khai của lớp chỉ thêm (tham số có mặc định `copyArea`, `copy`; thuộc tính `stored`, `lost`; constructor phụ), không đổi chữ ký nào đang dùng |
| B. Độ rõ của yêu cầu | 1 | Ticket nêu rõ bốn điểm và spec KB-16, KB-11; AI tự quyết vài chi tiết: xóa cả lịch sử khi mảnh mất, không thông báo riêng, nét của khung đã rời khi nén hỏng (câu hỏi 1 tới 3) |
| C. Khả năng kiểm chứng tự động | 0 | Mọi điểm có test JVM viết trước, dựng bằng điểm nối; không cần máy thật |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt`, `FrameContent.kt`, `StrokeStep.kt`, `DefaultEditorRepository.kt`, `Fakes.kt`, `DefaultEditorRepositoryTest.kt` mà T-022 (cùng phiên, chạy sau) cũng sửa |
| E. Độ mới của kỹ thuật | 0 | Lặp lại mẫu điểm nối `copyImage` của T-020 và đường báo lỗi lưu có sẵn |
| **Tổng** | **4** | **Mức: Thấp** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có file ngoài `:feature:editor`. Không đổi chuỗi, ảnh chuẩn hay hành vi mà feature khác dựa vào.
- Task khác trong sprint có thể xung đột: T-022 (cùng phiên, chạy ngay sau) sửa `EditorViewModel.kt` (`commitStroke` nhận tẩy), `FrameContent.kt` (tẩy, `draw`, `colorAt`), `StrokeStep.kt` (`bounds`, `MultiLayerStep`, `commitEraseAll`), `DefaultEditorRepository.kt` (thêm `DataStore<Preferences>` vào constructor), `Fakes.kt`, `DefaultEditorRepositoryTest.kt`. Điều T-022 cần biết sau ticket này: (a) `commitStroke` đã có nhánh `step.before.lost`; nét tẩy qua `commitStep` dùng được ngay, còn `commitEraseAll` trả `MultiLayerStep` thì phải xóa lịch sử khi một bước con có `before.lost` (câu hỏi 4); (b) `DefaultEditorRepository` có hai constructor: tham số `DataStore` thêm vào cả hai, constructor phụ `@Inject` vẫn là cái Hilt dùng; (c) `FrameContent` có thêm tham số cuối `copyArea`, nên tham số mới của T-022 (nếu có) nên đặt trước nó hoặc gọi bằng tên. T-060 không chạm các file này theo ticket.
- Đề xuất thứ tự chạy: T-061 trước T-022 và T-060 (đúng thứ tự của phiên), vì T-022 làm vùng chép lớn hơn (cỡ tới 100, mép mờ) nên điểm 3 dễ gặp hơn sau T-022.

## 7. Điều kiện dừng riêng

- Một test của T-020 hay T-021 ngoài mục 3.5 đỏ vì hành vi tự lưu hay hoàn tác đổi (không phải vì dữ liệu của kho giả) thì dừng.
- Phải sửa `:core:project` (ví dụ để xóa tệp ô) thì dừng: ticket loại trừ.
- Phải thêm chuỗi hiển thị mới thì dừng (câu hỏi 2 trả lời khác đề xuất thì plan sửa trước).

## 8. Câu hỏi cho người duyệt

1. **Thiếu bộ nhớ khi chép vùng cho bước hoàn tác (điểm 3): xóa cả lịch sử hay chỉ bỏ bước đó?** Đề xuất của AI: xóa cả lịch sử. Lý do: bước cũ hơn mà hoàn tác sẽ đặt lại điểm ảnh của vùng nó giữ, có thể xóa một phần nét không ghi được; xóa lịch sử cũng trả bộ nhớ đúng lúc máy đang thiếu. Phương án khác: chỉ bỏ bước đó, giữ 49 bước cũ (người dùng có thể thấy một phần nét mới biến mất khi hoàn tác bước cũ chồng lên).
2. **Có báo người dùng khi lịch sử bị xóa vì thiếu bộ nhớ không?** Đề xuất: không; nút hoàn tác và làm lại mờ đi là đủ, và ticket không đòi. Báo thì cần một chuỗi mới hai ngôn ngữ (ticket muốn tránh chuỗi mới).
3. **Nén PNG hỏng cho khung đã rời (`keepStrokes`):** nét của khung đó được báo là chưa lưu, nhưng khi đọc lại khung thì nét đó không còn (đối tượng khung cũ không được giữ). Đề xuất: chấp nhận trong ticket này, vì rà soát T-020 chưa thấy đường nào làm `compress` hỏng; giữ khung cũ lại để đọc thay là việc lớn hơn (đổi `showFrame`), để ticket riêng nếu cần. Cũng vậy: nén hỏng của khung đang mở mà người dùng rời khung đúng lúc đang nén.
4. **T-022 (`MultiLayerStep`, tẩy mọi layer) có phải xử lý mảnh mất không?** Đề xuất: có, sửa plan T-022 trước phiên (một dòng ở mục 3.1 của T-022: `commitStroke` xóa lịch sử khi `steps.any { it.before.lost }`, kèm một test ở `EditorToolsTest`). Không sửa thì khi thiếu bộ nhớ, bước tẩy mọi layer có bước con không hoàn tác được; nút hoàn tác bỏ bước đó (`Undo: erase-all dropped`), không dừng app.
5. **Log:** năm dòng log mới ở mục 3.1 (mức `warn`). Đề xuất giữ; chúng chỉ ghi khi có lỗi.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ. -->
