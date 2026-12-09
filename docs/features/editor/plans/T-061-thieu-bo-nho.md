---
ticket: T-061
title: Màn vẽ khi thiếu bộ nhớ: lưu, nén ảnh, bước hoàn tác
status: done                   # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 5                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 6.6M         # trung vị cỡ S của scripts/token-usage.py estimate (7 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at: 2026-12-09
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-061: MÀN VẼ KHI THIẾU BỘ NHỚ: LƯU, NÉN ẢNH, BƯỚC HOÀN TÁC

## 1. Tóm tắt

Sửa bốn điểm mà rà soát độc lập của T-020 và T-021 nêu (RUN-20261208-01, mục Cần người kiểm tra: T-020 ghi chú 1 và 5, T-021 ghi chú 2 và 3), đều trong `:feature:editor`, không chạm `:core:project`, không thêm chuỗi: (1) không chép được ô thì vòng lưu tính là lỗi, quay lại và Export ở lại màn và báo bằng thông báo lưu lỗi có sẵn; (2) `Bitmap.compress` trả `false` thì kho ném `IOException`, không bao giờ trả PNG thiếu, ViewModel bắt lỗi, tính vòng lưu là lỗi và giữ nét trong bộ nhớ để thử lại (ô của khung đang mở được đánh dấu lại, khung đã rời được giữ nguyên trong bộ nhớ và mở lại từ đó); vòng lưu không còn gì chờ ghi và không lỗi thì xóa trạng thái lỗi cũ, nên không có trạng thái "lỗi mãi" khi người dùng đã hoàn tác hết phần không lưu được; (3) chép vùng cho bước hoàn tác hết bộ nhớ thì nét vẫn vẽ, app không dừng, lịch sử hoàn tác bị xóa; (4) hoàn tác nét đầu trên ô chưa từng có ảnh ngoài bộ nhớ thì ô về "không có ảnh", không ghi PNG trong suốt. Test thiếu bộ nhớ dựng bằng điểm nối (`copyImage` có sẵn, `copyArea` và `compressPng` mới), không cấp phát thật. Code đã chạy thử trong worktree riêng và qua `scripts/check.sh` (mục 4.1); mục 3.1 dán nguyên phần code chính.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-16, trường hợp đặc biệt | Khi bộ nhớ máy đầy và không lưu được thì báo cho người dùng, app không dừng đột ngột, phần đang vẽ vẫn còn trên màn | "Không lưu được" gồm cả hai trường hợp ticket nêu: không chép được ô (`Bitmap.copy` trả `null`, thiếu RAM) và không nén được PNG (`Bitmap.compress` trả `false`). Cả hai đi cùng đường với lần ghi lỗi `FAILED` của T-020: dòng phụ "unsaved", thông báo "Couldn't save your drawing. Trying again soon." (chuỗi `editor_save_failed` có sẵn), quay lại lần đầu ở lại màn với "Couldn't save. Press back again to leave without saving." (`editor_save_leave_again`), Export không mở, đồng hồ 25 giây thử lại. Nét còn trên màn và ô vẫn mang dấu `edited` để thử lại; nét của khung đã rời mà không nén được vẫn giữ trong bộ nhớ, không mất. Khi không còn gì chờ ghi (ví dụ người dùng đã hoàn tác nét không lưu được) thì lỗi không còn: dòng phụ về "saved", quay lại và Export chạy bình thường |
| KB-16, tiêu chí 3 | Khi rời màn vẽ, bấm Xuất hay chuyển app sang nền thì app lưu xong trước | Không đổi luồng của T-020; chỉ thêm: vòng lưu bỏ sót ô (chép hay nén hỏng) không được coi là "lưu xong" |
| KB-16, tiêu chí 1 | Dòng phụ hiện "saved" khi đã lưu xong | Hoàn tác nét đầu trên ô chưa có tệp: ô trở lại đúng như lúc đọc, không còn gì phải ghi, dòng phụ về "saved" ngay |
| KB-11, tiêu chí 1 | Khi bấm hoàn tác thì thao tác gần nhất bị bỏ | Hoàn tác nét đầu trên ô chưa có tệp: ô về "không có ảnh" (`bitmap == null`, giải phóng 8 MB ở 1080p), tự lưu không ghi PNG trong suốt. Ô đã có ảnh ngoài bộ nhớ (đọc từ tệp, PNG đang chờ ghi, hay đã lấy ra để lưu) thì giữ cách cũ: xóa vùng, ghi đè, vì tệp hay PNG chờ ghi đang giữ nét đó |
| KB-11 (ticket, điểm 3) | Nét vẫn vẽ khi thiếu bộ nhớ, app không dừng, bước đó không hoàn tác được | `CellPatch.capture` bắt `OutOfMemoryError`, trả mảnh "mất" (`lost`). ViewModel không đẩy bước đó vào lịch sử và xóa cả lịch sử: bước cũ hơn mà hoàn tác sẽ đặt lại điểm ảnh của nó lên nét không ghi được (câu hỏi 1). Nút hoàn tác và làm lại mờ đi, không có thông báo (câu hỏi 2). Chỉ lần chép vùng cho bước hoàn tác được bắt `OutOfMemoryError`; lần tạo ảnh cả canvas cho nét đầu trên ô trống trong `FrameContent.commit` (8 MB ở 1080p) không được che, ngoài phạm vi ticket (câu hỏi 6) |

Không làm: ghi chú 2, 3, 4, 6 của rà soát T-020 và ghi chú 1, 4 của T-021 (ticket, mục Không bao gồm).

Thiết kế tham chiếu: Không có thiết kế riêng (docs/ops/design-workflow.md); không đổi giao diện, không ảnh chuẩn nào đổi.

ADR liên quan: ADR-0019 (log không có id, không có nội dung), ADR-0029, ADR-0031 (test có sẵn, mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

Đường dẫn viết tắt: `…/editor/` cho `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/`.

**Điểm 1, không chép được ô.** `saveRound` ghi lại `copyFailed = frame.layers.any { it.edited && it.bitmap != null }` ngay sau `takeEdited()` và trước `startPacking` (cùng luồng chính, không có điểm dừng giữa hai câu, nên nét mới không lọt vào; tính trước `startPacking` để một lần nén hỏng chạy ngay trên `Dispatchers.Main.immediate`, đánh dấu lại ô, không bị tính nhầm là `NO_MEMORY`). Sau `saveCells` (hay khi không có gì để ghi), nếu `copyFailed` và lần ghi không tự lỗi (`outcome` là `null` hay `SAVED`) thì gọi `onFailed(SaveOutcome.FAILED, "NO_MEMORY", trigger)`. `onFailed` là phần chung tách từ nhánh `NO_SPACE, FAILED` của `onSaveOutcome`: bật `lastSaveFailed`, log `warn("Save: <lý do> trigger=<trigger>")`, báo theo luật của T-020 (`reportsEveryFailure` hay chưa báo từ lần ghi được gần nhất), `armTimer()`. Nhờ `lastSaveFailed`, `onBackClick` bật `leaveUnsavedArmed` và ở lại, `onExportClick` không phát `Export`, ảnh thu nhỏ không vẽ. Ô khác (khung đã rời) vẫn được ghi trong cùng vòng; vòng vẫn tính là lỗi. Lần ghi đã lỗi (`NO_SPACE`, `FAILED`, `GONE`) thì không báo thêm lần thứ hai.

**Không có trạng thái "lỗi mãi".** `lastSaveFailed` trước đây chỉ tắt khi một lần ghi được (`SAVED`). Sau ticket này một vòng có thể lỗi mà không có gì để ghi, rồi phần lỗi biến mất (người dùng hoàn tác nét đầu mà ô không chép được: ô về `null`); vòng sau không có gì để ghi nên `lastSaveFailed` sẽ bật mãi: dòng phụ "unsaved" mãi, Export không làm gì, lần quay lại đầu bị nuốt. Vì vậy `saveRound`: vòng không có `copyFailed`, không có `notPacked` và không có gì để ghi (`outcome == null`) thì tắt `lastSaveFailed`, `failureReported`, `leaveUnsavedArmed`. Đồng hồ do `onFailed` bật chạy vòng đó trong 25 giây; quay lại hay Export chạy nó ngay.

**Điểm 2, không nén được PNG.** `DefaultEditorRepository.encode` ném `IOException("PNG not made")` khi hàm nén trả `false`, nên `pack`, `packEdited`, `packPatch` không bao giờ trả mảng byte thiếu (`pack` vẫn `recycle` ảnh nhờ `finally` có sẵn). Hàm nén là tham số `compressPng` của constructor chính; Hilt dùng constructor phụ `@Inject` năm tham số như cũ, truyền `PNG_COMPRESS` (gọi `Bitmap.compress` như trước). Trong ViewModel:

- `startPacking` bắt `IOException` quanh `pack()`: không thêm gì vào `editedCells`, log `warn("Pack failed: IOException")`, gọi `onFailure`.
- Đường nén ảnh của khung đang mở (`takeEdited` rồi `pack`): `onFailure` bật `packFailed` và bật lại `edited` của các ô vừa lấy, nên vòng sau chép và nén lại. Ảnh trên màn vẫn giữ nét. Nếu lúc đó khung không còn là khung đang mở (người dùng chuyển khung trong lúc nén: khi rời, khung không còn ô nào mang dấu nên `keepStrokes` không giữ gì), `onFailure` giữ khung đó bằng `keepUnpacked` như đường dưới; khung còn mở thì không giữ, để khỏi nén hai lần.
- Đường nén khung đã rời (`keepStrokes` rồi `packEdited`): `onFailure` gọi `keepUnpacked(frame)`: giữ đối tượng khung trong `unpackedFrames` (dấu `edited` của nó còn nguyên vì `packEdited` không tắt dấu) và log `warn("Frames kept unpacked: <số khung>")`, không có id. Bản đồ không có giới hạn: nét không bao giờ bị bỏ (câu hỏi 3). Đầu mỗi vòng lưu, các khung trong `unpackedFrames` được nén lại qua `keepStrokes` (lỗi nữa thì quay lại bản đồ). `showFrame` của khung đó, sau khi chờ job nén, lấy đúng đối tượng trong bộ nhớ thay vì đọc lại (`unpackedFrames[id] ?: repository.loadFrame(...)`), bỏ nó khỏi bản đồ sau `ensureActive()` và gọi `armTimer()`: nét của nó vẫn chưa lưu, mà vòng vừa lỗi có thể đã xong trước khi khung mở lại (khi đó vòng sau không còn thấy lỗi, xóa trạng thái lỗi, và không có đồng hồ nào chạy). `updateSaveStatus` coi `unpackedFrames` không rỗng là chưa lưu. Giá phải trả: mỗi khung giữ lại tốn 8 MB một layer đã vẽ ở 1080p cho tới khi nén được; chỉ xảy ra khi `compress` hỏng (câu hỏi 3).
- Vòng lưu tính `notPacked = packFailed || unpackedFrames.isNotEmpty()` sau `joinAll()`, xóa `packFailed`, và báo `onFailed(FAILED, "NOT_PACKED", trigger)` như điểm 1. Khung giữ lại được mở lại thì không còn trong bản đồ, nên không còn tính là lỗi: vòng sau lấy ô của nó như mọi khung đang mở.
- `packLater` (mảnh của bước hoàn tác) bắt `IOException`, log `warn("Undo: patch not packed")`; ảnh thô ở lại trong `CellPatch` (lệnh `raw = null` nằm sau lời gọi nén), nên bước vẫn hoàn tác được. Không có việc này thì `IOException` mới của `packPatch` làm app dừng.

**Điểm 3, chép vùng hết bộ nhớ.** `CellPatch.capture(cell, rect, copy)` nhận hàm chép (mặc định `CellPatch.copyForUndo`, đúng lệnh `Bitmap.createBitmap` cũ) và bắt `OutOfMemoryError`, trả mảnh `lost = true` không có điểm ảnh (`prepare` trả `false`, `restore` trả `false`, `pack` không làm gì). `FrameContent` thêm tham số `copyArea` (mặc định `CellPatch.copyForUndo`), `commitStep` truyền nó cho `capture`; chữ ký `commitStep` giữ nguyên (T-022 và `commitEraseAll` của T-060 dựa vào điều này). `commitStroke`: `step.before.lost` thì `history.clear()` và log `warn("Undo: history cleared (no memory)")`, không đẩy bước; nét vẫn vẽ, `revision` tăng, tự lưu như mọi nét. Nét đầu trên ô trống không chép gì nên không bao giờ "mất".

**Điểm 4, hoàn tác về ô trống.** `LayerCell` thêm `stored`: `true` khi ô được đọc có ảnh (từ tệp hay từ PNG chờ ghi), khi `takeEdited` lấy ảnh của ô để lưu, và khi `keepStrokes` sắp nén ô của khung rời đi (PNG chờ ghi; kho thật đọc lại khung thành đối tượng mới có ảnh nên đã `stored`, kho giả của test dùng lại cùng đối tượng). `CellPatch.restore` của mảnh "empty": ô không có ảnh thì trả `true` mà không đổi gì, không đánh dấu (trước đây bật `edited` dù không có ảnh để lấy, nên `copyFailed` mới sẽ đúng mãi); ô có ảnh mà `stored == false` thì `bitmap = null`, `edited = false`, trả `true`. Đúng vì mảnh "empty" chỉ được hoàn tác khi mọi bước sau nó trên cùng ô đã được hoàn tác (lịch sử theo thứ tự, giới hạn 50 bỏ bước cũ nhất, điểm 3 xóa cả lịch sử). `applyStep`: sau khi áp bước, khung còn ô `edited` thì `markUnsaved()` như cũ, không thì `updateSaveStatus()` (dòng phụ về "saved" khi không còn gì chờ ghi). Ô `stored` giữ cách của T-021: xóa vùng, `edited = true`, tự lưu ghi đè.

**Mọi đường tới việc lưu bị bỏ sót** (docs/CLAUDE.md, mục Khi viết plan): vòng lưu là đường duy nhất tới `saveCells` (`requestSave`), nên kiểm `copyFailed` và `packFailed` trong `saveRound` phủ mọi trigger: đồng hồ (`copyFails_timerTriesAgain`), quay lại (`copyFails_back_staysAndReports`, `packFails_reportsAndTriesAgain`, `packFailsForFrameLeft_reported`), Export (`copyFails_export_noExportEffect`, `packFailsForFrameLeft_exportNotSilent`), ra nền (`packFailsForFrameLeft_thenRetries`) và `onCleared` (cùng hàm, trigger `BACKGROUND`, không có người xem thông báo nên không test riêng). Nén lỗi đến từ hai đường (`takeEdited` của vòng lưu, `keepStrokes` khi đổi khung), mỗi đường có test. Trạng thái lỗi mở rồi đóng lại (cổng mở rồi đóng): hoàn tác hết phần lỗi (`copyFails_thenUndoFirstStroke_statusSaved_exportOpens`), nén lại được (`packFailsForFrameLeft_thenRetries`), mở lại khung giữ trong bộ nhớ (`packFailsForFrameLeft_frameOpenedAgain_keepsStrokes`); lỗi chép cùng lần ghi lỗi chỉ báo một lần (`copyFailsAndWriteFails_back_reportedOnce`).

**Code đã chạy thử** (worktree `draw-animation-t061trial` từ `origin/main` a2abd95; diff đầy đủ cả test: `git diff origin/main origin/trial/T-061-thieu-bo-nho`, nhánh tham khảo chỉ để đọc, không merge). Phần code chính, nguyên văn:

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
            // No image: the cell is empty already, nothing changes and nothing is marked (plan T-061).
            val image = cell.bitmap ?: return true
            if (!cell.stored) {
                // The cell had no image when the step began, and none of it ever left this memory: back to no image,
                // with nothing to write (plan T-061). The steps after this one on the cell were all undone before it.
                cell.bitmap = null
                cell.edited = false
                return true
            }
            val canvas = Canvas(image)
            canvas.clipRect(rect)
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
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
    /** A PNG of the open frame could not be made since the latest round began: the next round fails (plan T-061). */
    private var packFailed = false

    /**
     * Frames left behind whose strokes could not be packed, kept in memory with their marks (8 MB a drawn layer at
     * 1080p): every round packs them again, and opening one of them shows it from here (plan T-061).
     */
    private val unpackedFrames = mutableMapOf<FrameId, FrameContent>()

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
        // A PNG that cannot be made keeps the frame in memory: nothing of it is lost, the next round tries again.
        startPacking(
            frame.frameId,
            onFailure = { keepUnpacked(frame) },
            pack = { repository.packEdited(frame) },
        )
    }

    /** Keeps [frame], left behind with strokes that could not be packed, in memory until a round packs them. */
    private fun keepUnpacked(frame: FrameContent) {
        unpackedFrames[frame.frameId] = frame
        // No cap: the strokes are never dropped. The count tells a crash report how much memory they hold.
        logger.warn(LOG_TAG, "Frames kept unpacked: ${unpackedFrames.size}")
    }

    /**
     * Packs on [workScope] and adds the PNG to [editedCells]; after the packing of [frameId] already running. When a
     * PNG cannot be made, nothing is added and [onFailure] runs.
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
                onFailure()
                return@launch
            }
            editedCells[frameId] = editedCells[frameId].orEmpty() + packed
        }
        packJobs[frameId] = job
        job.invokeOnCompletion { packJobs.remove(frameId, job) }
    }

    // saveRound, từ sau `if (projectGone) return` tới `updateSaveStatus()`:
        // The frames left behind whose packing failed are packed again; one that fails again comes back.
        val retried = unpackedFrames.values.toList()
        unpackedFrames.clear()
        retried.forEach { keepStrokes(it) }
        var copyFailed = false
        current.frame?.let { frame ->
            val images = frame.takeEdited()
            // A cell that could not be copied (no memory) is still marked: the round failed, the timer tries again.
            copyFailed = frame.layers.any { it.edited && it.bitmap != null }
            if (images.isNotEmpty()) {
                // A PNG that cannot be made leaves its cell marked again, so the next round tries it again.
                val marked = images.keys
                startPacking(
                    frame.frameId,
                    onFailure = {
                        packFailed = true
                        frame.layers.filter { it.layerId in marked }.forEach { it.edited = true }
                        // Left meanwhile, the frame had no mark then, so leaving it kept nothing: it is kept now.
                        if ((state.value as? EditorUiState.Ready)?.frame !== frame) keepUnpacked(frame)
                    },
                    pack = { repository.pack(images) },
                )
            }
        }
        packJobs.values.toList().joinAll()
        val notPacked = packFailed || unpackedFrames.isNotEmpty()
        packFailed = false
        val cells = editedCells.toMap()
        val outcome = if (cells.isEmpty()) null else repository.saveCells(current.project.id, cells)
        if (outcome != null) onSaveOutcome(outcome, cells, trigger)
        // Strokes left out of the write are a failed save too, unless the write already failed (plan T-061).
        if ((copyFailed || notPacked) && (outcome == null || outcome == SaveOutcome.SAVED)) {
            onFailed(SaveOutcome.FAILED, if (copyFailed) "NO_MEMORY" else "NOT_PACKED", trigger)
        } else if (outcome == null) {
            // Nothing was waiting to be written, and nothing failed: no failure is left (an undo may have taken back
            // the only strokes that could not be saved). Back and Export work again, the status says saved.
            lastSaveFailed = false
            failureReported = false
            leaveUnsavedArmed = false
        }
        updateSaveStatus()

    // updateSaveStatus, thay dòng `val unsaved = ...`:
        val inMemory = editedCells.isNotEmpty() || packJobs.isNotEmpty() || unpackedFrames.isNotEmpty()
        val unsaved = inMemory || frame?.layers?.any { it.edited } == true

    // showFrame, trong `try`, thay dòng `repository.loadFrame(...)`:
                packJobs[id]?.join()
                // Strokes that could not be packed are only in the frame kept in memory: it is shown again as it is.
                unpackedFrames[id] ?: repository.loadFrame(project, index, editedCells[id].orEmpty())
    // showFrame, sau `ensureActive()` và trước `state.update`:
            // Open again, the frame is packed when it is left or saved, as any open frame; its strokes are still not
            // saved, so the timer has to run even when the round that failed is over.
            if (unpackedFrames[frame.frameId] === frame) {
                unpackedFrames.remove(frame.frameId)
                armTimer()
            }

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

Dòng `if (frame.layers.any { it.edited }) armTimer()` cũ của `saveRound` bỏ: `onFailed` đã gọi `armTimer()`. Log mới (`Save: NO_MEMORY`, `Save: NOT_PACKED`, `Pack failed: IOException`, `Frames kept unpacked: <số>`, `Undo: patch not packed`, `Undo: history cleared (no memory)`) không có id, tên hay nội dung (ADR-0019).

**Kho giả và test** (`Fakes.kt`): `sampleFrameContent` nhận thêm `copyArea`; `FakeEditorRepository` thêm `packFails` (`pack`, `packEdited` ném `IOException` sau khi `recycle`), `packEditedCalls` (đếm lời gọi `packEdited`), `patchPackFails` (`packPatch` ném `IOException`), `areaCopyFails` (khung của kho ném `OutOfMemoryError("no memory in this test")` khi chép vùng, ngoài ra gọi `CellPatch.copyForUndo`). KDoc của lớp ghi ba cờ.

Test để một cờ lỗi bật ở cuối thì đồng hồ thử lại mãi mỗi 25 giây ảo và `runTest` không bao giờ rảnh: lần chạy thử đầu treo 13 giờ (mục 4.1). Mọi test bật `copyFails` hay `packFails` phải tắt lại trong `finally`, kể cả khi câu khẳng định đỏ: `EditorAutosaveTest` thêm hai hàm `whileCopyFails { ... }` và `whilePackFails { ... }` (bật cờ, chạy khối, tắt trong `finally`); mọi test của mục 4 bật hai cờ đó chỉ trong hai khối này. Hai cờ của kho giả `areaCopyFails`, `patchPackFails` không làm đồng hồ chạy lại nên không cần.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `packFailed`, `unpackedFrames`, `keepUnpacked`, `onFailed`; `saveRound` (gồm nhánh xóa trạng thái lỗi), `startPacking`, `keepStrokes`, `showFrame`, `updateSaveStatus`, `packLater`, `commitStroke`, `applyStep` theo mục 3.1 |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CellPatch.kt` | `lost`, `copyForUndo`, `capture(cell, rect, copy)` bắt `OutOfMemoryError`; `restore` của mảnh "empty": ô không ảnh thì không đánh dấu, ô có ảnh theo `stored` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | `LayerCell.stored`; tham số `copyArea`; `takeEdited` bật `stored`; KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeStep.kt` | `commitStep` truyền `copyArea` cho `capture`; chữ ký giữ nguyên |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Tham số `compressPng`, constructor phụ `@Inject`, `PNG_COMPRESS`; `encode` ném `IOException` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | KDoc của `packEdited`, `pack`: ném `IOException` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `sampleFrameContent(copyArea)`; `packFails`, `packEditedCalls`, `patchPackFails`, `areaCopyFails`; KDoc |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorAutosaveTest.kt` | `whileCopyFails`, `whilePackFails`; 11 test mới của mục 4; viết lại `copyFails_timerTriesAgain` (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorUndoTest.kt` | 4 test mới của mục 4; viết lại ba test của mục 3.5; bỏ hàm phụ `emptyCanvas()` không còn dùng |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeStepTest.kt` | 4 test mới của mục 4; phần dựng của `undo_emptyCell_clearsStroke_marksEdited` (mục 3.5) |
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

Năm dòng viết lại ở trên (bốn câu khẳng định và một phần dựng của test) đều có câu mới viết sẵn ở đây, nên phiên làm theo plan, không phải tự viết lại theo ADR-0031. Ba dòng cuối của bảng giữ nguyên.

## 4. Kiểm thử

Dữ liệu chung: `EditorAutosaveTest`, `EditorUndoTest` như T-020, T-021 (`MainDispatcherRule`, `runTest`, kho giả, canvas 1080 x 1920, một layer; `stroke()` của `EditorAutosaveTest` vẽ qua (200, 200); `line()` của `EditorUndoTest` từ (100, 100) tới (300, 300), `horizontal(y)` từ x = 100 tới 900). `StrokeStepTest`: khung 200 x 400 hai layer, `line()` ngang ở y = 100. Thông báo "đỏ trên code hiện tại" hay "đỏ trên khung rỗng" là kết quả thật của lần chạy thử trên khung rỗng (mục 4.1). Bảy test thêm sau hai vòng rà soát độc lập của plan ghi "đỏ trên bb0ccd7" hay "đỏ trên b5472dd": đó là kết quả thật trên code của lần thử tương ứng (đã có điểm 1 tới 4, chưa có sửa của vòng rà soát đó), chưa chạy trên khung rỗng. Trên khung rỗng của phiên chúng dự kiến cũng đỏ, ở câu khẳng định đầu tiên về lỗi lưu; phiên xác nhận ở bước 3. Test qua ngay trên khung rỗng (`copyFailsAndWriteFails_back_reportedOnce`, câu `packEditedCalls` của `packFailsForFrameLeft_frameOpenedAgain_keepsStrokes`, và hai test giữ hành vi ở mục Ngoại lệ) dựa vào đối chứng C1 tới C10.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-16 đặc biệt, điểm 1, quay lại | Unit test | `EditorAutosaveTest.copyFails_back_staysAndReports`: trong `whileCopyFails`: vẽ, `onBackClick()`: `saves` rỗng, `effects == [SaveFailed(FAILED, leaving = true)]`, `FAILED`, log warn `["Save: NO_MEMORY trigger=BACK"]`, ô còn mực tại (200, 200) và `edited`; quay lại lần nữa: thêm `Leave`, `calls` rỗng. Đỏ trên code hiện tại: `expected:<[SaveFailed(outcome=FAILED, leaving=true)]> but was:<[Leave]>` |
| KB-16 đặc biệt, điểm 1, Export | Unit test | `copyFails_export_noExportEffect`: trong `whileCopyFails`: vẽ, `onExportClick()`: không ghi, `effects == [SaveFailed(FAILED)]`; đối chứng sau khối: `onExportClick()` ghi 1 lần, hiệu ứng cuối là `Export(SAMPLE_PROJECT_ID)`. Đỏ: `expected:<[SaveFailed(outcome=FAILED, leaving=false)]> but was:<[Export(...)]>` |
| KB-16 đặc biệt, điểm 1, đồng hồ | Unit test | `copyFails_timerTriesAgain` (viết lại, mục 3.5). Đỏ: `expected:<FAILED> but was:<UNSAVED>` |
| KB-16 đặc biệt, điểm 1, có ô khác ghi được | Unit test | `copyFailsAfterOtherFrameWritten_roundFails`: vẽ khung 1, mở khung 5 (index 4); trong `whileCopyFails`: vẽ khung 5, `onBackClick()`: ghi 1 lần đúng `firstCell`, `effects == [SaveFailed(FAILED, leaving = true)]`, `FAILED`, log info `["Save: ok cells=1 trigger=BACK"]`, `thumbnailUpdates == 0`. Đỏ: `... but was:<[Leave]>` |
| KB-16 đặc biệt, điểm 1, lỗi chép cùng lần ghi lỗi | Unit test | `copyFailsAndWriteFails_back_reportedOnce`: vẽ khung 1, mở khung 5, `outcomes += FAILED`; trong `whileCopyFails`: vẽ khung 5, `onBackClick()`: ghi 1 lần, `effects == [SaveFailed(FAILED, leaving = true)]` (đúng một), log warn đúng `["Save: FAILED trigger=BACK"]` (không có `NO_MEMORY`). Qua trên code của lần thử thứ nhất (luật này có từ đầu); đối chứng C5 |
| KB-16 đặc biệt, không còn gì chờ ghi thì hết lỗi | Unit test | `copyFails_thenUndoFirstStroke_statusSaved_exportOpens`: trong `whileCopyFails`: vẽ, `onExportClick()`: `effects == [SaveFailed(FAILED)]`; hoàn tác: ô `bitmap == null`; `onExportClick()`: hiệu ứng cuối là `Export(SAMPLE_PROJECT_ID)`, `SAVED`, không có lần ghi nào. Đỏ trên code lần thử thứ nhất (bb0ccd7): `expected:<Export(...)> but was:<SaveFailed(...)>` |
| KB-16 đặc biệt, điểm 2, PNG của khung đang mở | Unit test | `packFails_reportsAndTriesAgain`: trong `whilePackFails`: vẽ, `onBackClick()`: không ghi, `effects == [SaveFailed(FAILED, leaving = true)]`, `FAILED`, log warn `["Save: NOT_PACKED trigger=BACK"]`, ô `edited` lại; sau khối, `advanceTo(25_001)`: ghi 1 lần `firstCell`, `SAVED`. Đỏ: `... but was:<[Leave]>` (và `IOException` không bắt trong `workScope`) |
| KB-16 đặc biệt, điểm 2, PNG của khung đã rời | Unit test | `packFailsForFrameLeft_reported`: vẽ; trong `whilePackFails`: `onFrameClick(4)`: `frameIndex == 4` (app chạy tiếp); `onBackClick()`: không ghi, `effects == [SaveFailed(FAILED, leaving = true)]`, `FAILED`. Đỏ trên khung rỗng: `... but was:<[Leave]>` |
| Điểm 2, khung đã rời được nén lại | Unit test | `packFailsForFrameLeft_thenRetries`: vẽ; trong `whilePackFails`: `onFrameClick(4)`, `onBackground()`: không ghi, `FAILED`; sau khối, `advanceTimeBy(25_001)`: ghi 1 lần đúng `firstCell`, `SAVED`. Đỏ trên bb0ccd7: `expected:<1> but was:<0>` |
| Điểm 2, lỗi tiếp theo không im lặng | Unit test | `packFailsForFrameLeft_exportNotSilent`: vẽ; trong `whilePackFails`: `onFrameClick(4)`, `onBackClick()`: `[SaveFailed(FAILED, leaving = true)]`; `onExportClick()`: `effects == [SaveFailed(FAILED, leaving = true), SaveFailed(FAILED)]`. Đỏ trên bb0ccd7: Export không phát gì |
| Điểm 2, mở lại khung giữ trong bộ nhớ | Unit test | `packFailsForFrameLeft_frameOpenedAgain_keepsStrokes`: vẽ; trong `whilePackFails`: `onFrameClick(4)`, `onFrameClick(0)`: `rendered == [0, 4]` (không đọc lại), mực tại (200, 200) trên khung đang mở; ghi lại `packEditedCalls`; sau khối, `onBackground()`: ghi đúng `firstCell`, `SAVED`, `packEditedCalls` không tăng (khung mở lại được lưu như khung đang mở, không bị nén lại như khung đã rời). Đỏ trên bb0ccd7: `expected:<[0, 4]> but was:<[0, 4, 0]>`; câu `packEditedCalls` có đối chứng C9 |
| Điểm 2, khung rời đi đúng lúc ô của nó đang nén | Unit test | `packFailsWhileFrameLeft_frameKept`: vẽ; `holdPack()`; `advanceTo(25_001)` (vòng của đồng hồ lấy ô, việc nén chờ); `onFrameClick(4)` (khung 1 không còn dấu nên rời đi không giữ gì); trong `whilePackFails`: `releasePack()`: `effects == [SaveFailed(FAILED)]`; `onFrameClick(0)`: `rendered == [0, 4]` (khung mở từ bộ nhớ, không đọc lại), mực tại (200, 200); sau khối, `onBackground()`: ghi đúng `firstCell`, `SAVED`. Đỏ trên b5472dd: `expected:<[0, 4]> but was:<[0, 4, 0]>` (nét mất khi đọc lại) |
| KB-16 đặc biệt, điểm 2, kho không trả PNG thiếu | Unit test Robolectric `NATIVE` | `DefaultEditorRepositoryTest.pngNotMade_throwsIOException_neverPartBytes`: kho dựng bằng constructor sáu tham số với hàm nén ghi `[1, 2, 3]` rồi trả `false`; khung đọc thật, `commit` một nét: `packEdited(frame)` ném `IOException` (đối chứng: kho thật trả PNG khác rỗng cho cùng khung); `pack(takeEdited())` ném `IOException` và ảnh đã `recycle`; `packPatch(ảnh 8 x 8)` ném `IOException` (đối chứng: kho thật trả PNG khác rỗng). So loại lỗi bằng `exceptionOrNull() is IOException`. Đỏ: `AssertionError` ở câu `packEdited` (code hiện tại trả 3 byte) |
| Điểm 2, mảnh của bước hoàn tác | Unit test | `EditorUndoTest.patchPackFails_stepStillUndone`: `patchPackFails = true`; vẽ `line()` rồi `horizontal(600f)`: `patchPacks == 1`, log warn `["Undo: patch not packed"]`; hoàn tác: (500, 600) trong, (200, 200) còn mực, `patchUnpacks == 0` (dùng ảnh thô). Đỏ: `expected:<[Undo: patch not packed]> but was:<[]>` |
| KB-11, điểm 3, ViewModel | Unit test | `EditorUndoTest.strokeWithoutMemoryForUndo_drawnNotUndoable`: vẽ `line()` (`canUndo`); `areaCopyFails = true`; vẽ `horizontal(600f)`: mực tại (500, 600), `revision == 2`, `UNSAVED`, `canUndo` và `canRedo` sai, log warn đúng `["Undo: history cleared (no memory)"]`; `onUndoClick()`: hai nét còn, không hiệu ứng; `onBackground()`: ghi 1 lần. Đỏ: `java.lang.OutOfMemoryError: no memory in this test` từ `onStroke` |
| KB-11, điểm 3, mảnh | Unit test Robolectric `NATIVE` | `StrokeStepTest.commitStep_noMemoryForPatch_drawsStepThatCannotUndo`: khung một layer có ảnh, `copyArea` ném `OutOfMemoryError`: `commitStep` trả bước, mực tại (100, 100), `edited`, `before.lost`; `pack` không gọi codec (`packs == 0`), `prepare` sai, `undo` sai, mực còn. Đối chứng: ô trống với cùng `copyArea` cho bước không `lost`. Đỏ: `OutOfMemoryError` |
| KB-11 và KB-16, điểm 4, ViewModel | Unit test | `EditorUndoTest.undoFirstStroke_cellWithoutFile_nothingWritten`: vẽ (`UNSAVED`), hoàn tác: `bitmap == null`, `edited` sai, `SAVED`, `canRedo`; `advanceTimeBy(25_001)`, `onBackground()`: `calls` rỗng. Đối chứng: làm lại: mực tại (200, 200), `onBackground()` ghi 1 lần. Đỏ: `expected null, but was:<android.graphics.Bitmap@...>` |
| Điểm 4, ô có PNG chờ ghi vẫn được ghi đè | Unit test | `EditorUndoTest.undoFirstStroke_afterFrameLeft_writesClearedCell`: vẽ, mở khung 5 rồi khung 1 (PNG chờ ghi `packed = editedGiven[0][layer]`); hoàn tác: (200, 200) trong, ảnh khác `null`, `edited`; `onBackground()`: ô ghi ra khác đối tượng `packed`. Qua trên code hiện tại (hành vi giữ); đối chứng ở dưới |
| Điểm 4, `stored` | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_emptyCell_neverStored_dropsImage`: khung mới, `commitStep`: `edited`, `stored` sai; `undo`: `true`, `bitmap == null`, `edited` sai; `redo`: mực tại (100, 100), `edited`. Đỏ: `expected null, but was:<android.graphics.Bitmap@...>`. `cellReadWithImage_isStored_takenCellIsStored`: ô đọc có ảnh thì `stored`; ô trống vẽ một nét vẫn không `stored`; sau `takeEdited()` thì `stored`. Đỏ: `AssertionError` ở câu sau `takeEdited()` |
| Mảnh "empty" trên ô không ảnh | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_emptyPatch_cellWithoutImage_staysUnmarked`: khung mới, `commitStep`; giả khung đọc lại không ảnh (`bitmap = null`, `edited = false`); `undo`: `true`, `bitmap == null`, `edited` sai. Đỏ trên bb0ccd7: `AssertionError` ở câu `edited` |

Bước đối chứng sau khi code qua và đã commit code (đã chạy thật trong lần chạy thử, 2026-12-09, trên 3dd1187 của nhánh `trial/T-061-thieu-bo-nho`, đúng các lệnh dưới đây). Mỗi bước, làm lần lượt:

1. Đổi tạm một dòng bằng lệnh `perl -pi -e` ghi ở bước đó.
2. `git diff --stat -- <tệp>`: phải thấy tệp đổi 1 dòng (mẫu không khớp thì perl vẫn thoát 0).
3. `timeout 20m ./gradlew :feature:editor:testDebugUnitTest --tests '*EditorAutosaveTest' --tests '*EditorUndoTest' --tests '*StrokeStepTest' --continue`, đọc tên test đỏ trong `feature/editor/build/test-results/testDebugUnitTest/*.xml`.
4. `git checkout -- <tệp>`.

Ở mỗi bước dưới đây, chỉ đỏ đúng các test ghi ở bước đó, mọi test khác của ba lớp qua (số test của ba lớp tùy nhánh, không dùng để đối chiếu).

Viết tắt: `VM` = `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt`, `CP` = `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CellPatch.kt`, `UT` = `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorUndoTest.kt` (trong lệnh, ghi đường dẫn đầy đủ).

- C1, `VM`, bỏ dấu `stored` ở `keepStrokes`: `perl -pi -e '$_ = "" if /\Qframe.layers.filter { it.edited }.forEach { it.stored = true }\E/' <VM>`. Đỏ: `EditorUndoTest.undoFirstStroke_afterFrameLeft_writesClearedCell`.
- C2, `VM`, lỗi chép không tính khi ô khác ghi được: `perl -pi -e 's/\Q(outcome == null || outcome == SaveOutcome.SAVED)\E/outcome == null/' <VM>`. Đỏ: `EditorAutosaveTest.copyFailsAfterOtherFrameWritten_roundFails`.
- C3, `VM`, không đánh dấu lại ô khi nén hỏng: `perl -pi -e '$_ = "" if /\Qframe.layers.filter { it.layerId in marked }.forEach { it.edited = true }\E/' <VM>`. Đỏ: `EditorAutosaveTest.packFails_reportsAndTriesAgain` và `EditorAutosaveTest.packFailsWhileFrameLeft_frameKept` (khung giữ lại không mang dấu, nên vòng sau không ghi gì).
- C4, `UT`, bỏ nét thứ hai của bản viết lại: `perl -pi -e 'if (/strokeThenUndo_oneSaveAfter25Seconds/) { $in = 1 } if ($in && /\Qhorizontal(600f))\E/) { $_ = ""; $in = 0 }' <UT>`. Đỏ: `EditorUndoTest.strokeThenUndo_oneSaveAfter25Seconds`, ở câu `assertInk("the first stroke", 200, 200)` (`expected:<ff2f6fe0> but was:<0>`).
- C5, `VM`, báo lỗi chép cả khi lần ghi đã lỗi: `perl -pi -e 's/\Q(outcome == null || outcome == SaveOutcome.SAVED)\E/true/' <VM>`. Đỏ: `EditorAutosaveTest.copyFailsAndWriteFails_back_reportedOnce`.
- C6, `VM`, bỏ nhánh xóa trạng thái lỗi: `perl -pi -e 's/\Q} else if (outcome == null) {\E/} else if (outcome == null && copyFailed) {/' <VM>`. Đỏ: `EditorAutosaveTest.copyFails_thenUndoFirstStroke_statusSaved_exportOpens`.
- C7, `VM`, mở lại khung bằng cách đọc lại: `perl -pi -e 's/\QunpackedFrames[id] ?: \E//' <VM>`. Đỏ: `EditorAutosaveTest.packFailsForFrameLeft_frameOpenedAgain_keepsStrokes` và `EditorAutosaveTest.packFailsWhileFrameLeft_frameKept`.
- C8, `CP`, đánh dấu ô không ảnh: `perl -pi -e 's/\Qval image = cell.bitmap ?: return true\E/val image = cell.bitmap ?: run { cell.edited = true; return true }/' <CP>`. Đỏ: `StrokeStepTest.undo_emptyPatch_cellWithoutImage_staysUnmarked`.
- C9, `VM`, khung mở lại vẫn nằm trong `unpackedFrames`: `perl -pi -e '$_ = "" if /^\s*\QunpackedFrames.remove(frame.frameId)\E\s*$/' <VM>`. Đỏ: `EditorAutosaveTest.packFailsForFrameLeft_frameOpenedAgain_keepsStrokes`, ở câu `packEditedCalls` (khung đang mở bị nén lại như khung đã rời).
- C10, `VM`, không giữ khung rời đi khi nén hỏng: `perl -pi -e '$_ = "" if /\Q?.frame !== frame) keepUnpacked(frame)\E/' <VM>`. Đỏ: `EditorAutosaveTest.packFailsWhileFrameLeft_frameKept`.

`armTimer()` khi mở lại khung giữ trong bộ nhớ không có test riêng: tình huống cần (vòng lỗi xong trước khi khung mở lại, rồi không còn đồng hồ nào) không dựng được chắc chắn bằng kho giả, vì đồng hồ của nét và của `onFailed` thường vẫn còn chạy; dòng này chỉ bật đồng hồ khi chưa chạy, nên không đổi hành vi nào mà test khác kiểm.

**Giới hạn thời gian.** Mọi lệnh Gradle chạy test của module trong phiên đặt trong `timeout 20m` (môi trường cloud có `timeout`; máy dev macOS thì `perl -e 'alarm shift; exec @ARGV' 1200 ./gradlew ...`). Hết giờ: kiểm mọi test vừa thêm hay vừa sửa có bật `copyFails` hay `packFails` ngoài `whileCopyFails`/`whilePackFails` không (cờ còn bật thì đồng hồ thử lại mãi và `runTest` không dừng), sửa test cho đúng mẫu đó rồi chạy lại một lần; hết giờ lần nữa thì dừng task (mục 7).

Không có kiểm tra thủ công: thiếu RAM và `compress` hỏng không tái hiện được có chủ ý trên máy thật; mọi đường đều có test JVM. Phần kiểm tay "máy đầy" của T-020 vẫn còn ở báo cáo RUN-20261208-01.

**Ngoại lệ viết test trước:** Không có. `undoFirstStroke_afterFrameLeft_writesClearedCell` và bản viết lại của `strokeThenUndo_oneSaveAfter25Seconds` qua ngay trên khung rỗng vì chúng giữ hành vi cũ; mỗi cái có đối chứng đỏ (C1 và C4 ở trên); `copyFailsAndWriteFails_back_reportedOnce` cũng qua ngay (luật "chỉ báo một lần" có từ đầu), đối chứng C5.

### 4.1. Chạy thử

- **Đã chạy thử:** toàn bộ code của mục 3.1 và mọi test của mục 4, ngày 2026-12-08 tới 2026-12-09, trong worktree `/Users/khacnhat/Projects/draw-animation-t061trial` tạo từ `origin/main` a2abd95 (`git worktree add`), nay là nhánh tham khảo `trial/T-061-thieu-bo-nho` (không để merge): bb0ccd7 (lần thử thứ nhất), a09c0a4 (sửa theo rà soát độc lập của plan), b5472dd (tách một điều kiện cho ktlint), 3dd1187 (sửa theo vòng rà soát lại thứ nhất); diff so với nhánh chính ở scratchpad `t061-trial.diff`.
- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests ...` trên khung rỗng; `./gradlew :feature:editor:testDebugUnitTest` sau khi viết code; `scripts/check.sh`.
- **Kết quả:**
  - Vòng đầu, khung rỗng (mục 3.2) với 13 test mới đầu tiên (`EditorAutosaveTest` 5, `EditorUndoTest` 4, `StrokeStepTest` 3, `DefaultEditorRepositoryTest` 1; nay tổng là 20, xem hai dòng cuối) và các bản viết lại của mục 3.5: 101 test của bốn lớp, đúng 13 đỏ (12 test mới và bản viết lại `copyFails_timerTriesAgain`), mỗi test đỏ đúng lý do ghi ở bảng trên. `undoFirstStroke_afterFrameLeft_writesClearedCell` và bản viết lại của `strokeThenUndo_oneSaveAfter25Seconds` qua (hành vi giữ, có đối chứng). Bản viết lại `copyFails_timerTriesAgain` đỏ đúng câu mới.
  - Lần chạy đầu treo khoảng 13 giờ, log rỗng (người điều phối dừng tiến trình): khi câu khẳng định đỏ lúc `copyFails` còn bật, đồng hồ 25 giây ảo thử lại mãi và `runTest` không bao giờ rảnh. Sửa bằng `whileCopyFails` và `try`/`finally` (mục 3.1); từ đó mọi lần chạy xong trong vài chục giây. Phiên chạy mọi lệnh Gradle của module trong `timeout 20m` (mục 4, Giới hạn thời gian).
  - Sau khi viết code: cả module 201 test, 2 test có sẵn đỏ ngoài dự đoán ban đầu (`fiftyStrokes_allUndone`, `undoTwiceQuickly_inOrder`, vì ô trở về `null` thay cho ảnh trống); đã đưa vào mục 3.5 với câu mới viết sẵn. Bốn bước đối chứng đầu (C1 tới C4) cho đúng tên test đỏ.
  - `scripts/check.sh` lần 1: đỏ vì ktlint (dòng dài ở `StrokeStepTest`, đã tách biến `image`) và `LessonsViewModelTest` của `:feature:lessons` (lỗi mockk "Could not initialize class io.mockk.impl.JvmMockKGateway", lỗi chập chờn đã biết, không liên quan). Lần 2 (2026-12-09 01:50 tới 01:58 UTC): qua, "Test JVM: 3642 test, 0 lỗi. Ảnh screenshot: 182", `:feature:editor` 201 test, "Cổng chất lượng: QUA". Không ảnh chuẩn nào đổi.
  - Sau rà soát độc lập của plan (2 chặn, 6 nên sửa, 5 ghi chú): thêm 6 test (`copyFailsAndWriteFails_back_reportedOnce`, `copyFails_thenUndoFirstStroke_statusSaved_exportOpens`, `packFailsForFrameLeft_thenRetries`, `packFailsForFrameLeft_exportNotSilent`, `packFailsForFrameLeft_frameOpenedAgain_keepsStrokes`, `StrokeStepTest.undo_emptyPatch_cellWithoutImage_staysUnmarked`) trên bb0ccd7 trước khi sửa code: 63 test của `EditorAutosaveTest` và `StrokeStepTest`, đúng 5 đỏ (tất cả trừ `copyFailsAndWriteFails_back_reportedOnce`), lý do ghi ở bảng mục 4. Sau khi sửa (a09c0a4): cả module 207 test, 0 lỗi. Tám bước đối chứng C1 tới C8 chạy bằng đúng các lệnh `perl -pi -e` của mục 4: mỗi bước đúng một test đỏ trong 91, đúng tên ghi ở đó.
  - `scripts/check.sh` lần 3: đỏ vì ktlint ("Newline expected before operand in multiline condition" ở `updateSaveStatus`, đã tách biến `inMemory`). Lần 4 (2026-12-09 02:30 tới 02:38 UTC, b5472dd): qua, "Test JVM: 3648 test, 0 lỗi. Ảnh screenshot: 182", `:feature:editor` 207 test, "Cổng chất lượng: QUA". Mọi lệnh Gradle chạy với `perl -e 'alarm shift; exec @ARGV' <giây>`, không lần nào treo.
  - Sau vòng rà soát lại thứ nhất (1 chặn: khung rời đi đúng lúc ô của nó đang nén thì nét mất im lặng): thêm `packFailsWhileFrameLeft_frameKept` và câu `packEditedCalls` vào `packFailsForFrameLeft_frameOpenedAgain_keepsStrokes`, chạy trên b5472dd trước khi sửa code: 50 test của `EditorAutosaveTest`, đúng 1 đỏ (`packFailsWhileFrameLeft_frameKept`, `expected:<[0, 4]> but was:<[0, 4, 0]>`); câu `packEditedCalls` qua (giữ hành vi, đối chứng C9). Sửa ở 3dd1187: `keepUnpacked` (log số khung giữ lại), giữ khung rời đi trong `onFailure` của đường `takeEdited`, `armTimer()` khi mở lại khung giữ trong bộ nhớ. Mười bước đối chứng C1 tới C10 chạy lại trên 3dd1187 bằng đúng các lệnh của mục 4: mỗi bước đỏ đúng các test ghi ở đó (C3 và C7 mỗi bước hai test, các bước khác một). `scripts/check.sh` lần 5 (2026-12-09 02:46 tới 02:54 UTC, 3dd1187): qua, "Test JVM: 3649 test, 0 lỗi. Ảnh screenshot: 182", `:feature:editor` 208 test, "Cổng chất lượng: QUA".

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không sửa `:core:*` (điểm chặn 7), không thêm quyền, thư viện, sự kiện, chuỗi hay khóa lưu trữ.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | 6 file code và 5 file test, đều trong `:feature:editor`, nhưng có đổi giao diện công khai: thêm `LayerCell.stored`, `CellPatch.lost`, `CellPatch.copyForUndo`, tham số `copy` của `capture`, `FrameContent.copyArea`, constructor chính mới của `DefaultEditorRepository`; hợp đồng của `EditorRepository.pack`, `packEdited` (và `packPatch`) nay ném `IOException` |
| B. Độ rõ của yêu cầu | 1 | Ticket nêu rõ bốn điểm và spec KB-16, KB-11; AI tự quyết vài chi tiết: xóa cả lịch sử khi mảnh mất, không thông báo riêng, giữ khung đã rời trong bộ nhớ khi nén hỏng (câu hỏi 1 tới 3) |
| C. Khả năng kiểm chứng tự động | 0 | Mọi điểm có test JVM viết trước, dựng bằng điểm nối; không cần máy thật |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt`, `FrameContent.kt`, `StrokeStep.kt`, `DefaultEditorRepository.kt`, `EditorRepository.kt`, `Fakes.kt`, `DefaultEditorRepositoryTest.kt` mà T-022 cũng sửa, và `EditorViewModel.kt` (`commitStroke`), `FrameContent.kt`, `Fakes.kt` mà T-060 cũng sửa; cả hai cùng phiên, chạy sau (mục 6) |
| E. Độ mới của kỹ thuật | 0 | Lặp lại mẫu điểm nối `copyImage` của T-020 và đường báo lỗi lưu có sẵn |
| **Tổng** | **5** | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có file ngoài `:feature:editor`. Không đổi chuỗi, ảnh chuẩn hay hành vi mà feature khác dựa vào.
- Task khác trong sprint có thể xung đột:
  - T-022 (cùng phiên, chạy ngay sau) sửa `EditorViewModel.kt` (`commitStroke` nhận tẩy), `FrameContent.kt` (tẩy trên ô trống, `draw`, `colorAt`), `StrokeStep.kt` (`bounds`), `EditorRepository.kt` và `DefaultEditorRepository.kt` (lực bút, thêm `DataStore<Preferences>` vào constructor), `Fakes.kt`, `DefaultEditorRepositoryTest.kt`. Điều T-022 phải nối sau ticket này: (a) `DefaultEditorRepository` có hai constructor: tham số `DataStore` thêm vào cả hai, constructor phụ `@Inject` vẫn là cái Hilt dùng; (b) test `DefaultEditorRepositoryTest.pngNotMade_throwsIOException_neverPartBytes` dựng kho bằng constructor sáu tham số, nên cũng nhận thêm `DataStore` như `newRepository()`; (c) `FrameContent` có thêm tham số cuối `copyArea`: tham số mới (nếu có) đặt trước nó hoặc gọi bằng tên; (d) `LayerCell` có thêm `stored`: tẩy trên ô trống không tạo ảnh (đúng plan T-022) nên không cần đổi; (e) `commitStroke` đã có nhánh `step.before.lost`: nét tẩy qua `commitStep` dùng được ngay. Nét cỡ tới 100 và mép mờ của T-022 làm vùng chép lớn hơn, nên điểm 3 dễ gặp hơn sau T-022.
  - T-060 (cùng phiên, chạy sau T-022) thêm `drawing/EraseAllStep.kt` (`EraseAllStep`, `FrameContent.commitEraseAll`, gọi `commitStep` cho từng layer) và sửa `EditorViewModel.kt` (`commitStroke` gọi `commitEraseAll`), `FrameContent.kt`, `Fakes.kt`. Điều T-060 phải làm: `commitStroke` xóa lịch sử khi một bước con của `EraseAllStep` có `before.lost` (`step.steps.any { it.before.lost }`), như nhánh của `StrokeStep`, kèm một test (câu hỏi 4).
- Đề xuất thứ tự chạy: T-061 trước T-022 và T-060 (đúng thứ tự của phiên).

## 7. Điều kiện dừng riêng

- Một test của T-020 hay T-021 ngoài mục 3.5 đỏ vì hành vi tự lưu hay hoàn tác đổi (không phải vì dữ liệu của kho giả) thì dừng.
- Phải sửa `:core:project` (ví dụ để xóa tệp ô) thì dừng: ticket loại trừ.
- Phải thêm chuỗi hiển thị mới thì dừng (câu hỏi 2 trả lời khác đề xuất thì plan sửa trước).
- Lệnh Gradle chạy test của module hết `timeout 20m` hai lần liền, sau khi đã kiểm cờ lỗi của kho giả được tắt trong `finally` (mục 4, Giới hạn thời gian), thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Thiếu bộ nhớ khi chép vùng cho bước hoàn tác (điểm 3): xóa cả lịch sử hay chỉ bỏ bước đó?** Đề xuất của AI: xóa cả lịch sử. Lý do: bước cũ hơn mà hoàn tác sẽ đặt lại điểm ảnh của vùng nó giữ, có thể xóa một phần nét không ghi được; xóa lịch sử cũng trả bộ nhớ đúng lúc máy đang thiếu. Phương án khác: chỉ bỏ bước đó, giữ 49 bước cũ (người dùng có thể thấy một phần nét mới biến mất khi hoàn tác bước cũ chồng lên).
2. **Có báo người dùng khi lịch sử bị xóa vì thiếu bộ nhớ không?** Đề xuất: không; nút hoàn tác và làm lại mờ đi là đủ, và ticket không đòi. Báo thì cần một chuỗi mới hai ngôn ngữ (ticket muốn tránh chuỗi mới).
3. **Nén PNG hỏng cho khung đã rời (`keepStrokes`): giữ khung trong bộ nhớ?** Plan làm vậy (`unpackedFrames`): nét không mất, mỗi vòng lưu nén lại, mở lại khung thì hiện đúng khung đó, dòng phụ "unsaved" và thông báo lưu lỗi tới khi nén được. Giá: 8 MB một layer đã vẽ ở 1080p cho mỗi khung giữ lại, chỉ khi `compress` hỏng (rà soát T-020 chưa thấy đường nào làm nó hỏng). Phương án khác: không giữ, báo người dùng là nét của khung đó đã mất; cần một chuỗi mới hai ngôn ngữ, và mất tranh. Đề xuất: giữ như plan. Khe "khung rời đi đúng lúc ô của nó đang nén" mà bản trước của plan nêu nay đã đóng: `onFailure` của đường `takeEdited` giữ khung khi nó không còn mở (`packFailsWhileFrameLeft_frameKept`, đối chứng C10). Bản đồ `unpackedFrames` không có giới hạn: nét không bao giờ bị bỏ, đổi lại bộ nhớ tăng theo số khung giữ lại (khi bộ nhớ cạn thì các lần chép ô cũng hỏng và được báo như điểm 1); mỗi lần giữ thêm một khung, log `warn("Frames kept unpacked: <số>")` cho báo cáo lỗi biết.
4. **T-060 (`EraseAllStep`, tẩy mọi layer) có phải xử lý mảnh mất không?** Đề xuất: có; đã sửa plan T-060 trong cùng đợt (mục 6 và mục 4 của T-060: hàm `patchLost()`, test `EditorEraserColorTest.eraseAll_noMemoryForPatch_clearsHistory`, chạy thử trên nhánh `trial/T-060-tren-T-061`). Nội dung: một dòng ở mục 3.1 của T-060 (`commitStroke` xóa lịch sử và log `Undo: history cleared (no memory)` khi `step.steps.any { it.before.lost }`), kèm một test ở lớp test ViewModel của T-060 (`areaCopyFails = true` rồi tẩy mọi layer: nét tẩy áp, `canUndo` sai). Không sửa thì khi thiếu bộ nhớ, bước tẩy mọi layer có bước con không hoàn tác được vẫn vào lịch sử; bấm hoàn tác thì `prepare` sai và bước bị bỏ (`Undo: erase-all dropped`), các bước cũ hơn vẫn có thể đặt lại điểm ảnh lên nét tẩy. App không dừng.
5. **Log:** sáu dòng log mới ở mục 3.1 (mức `warn`). Đề xuất giữ; chúng chỉ ghi khi có lỗi.
6. **Thiếu RAM khi tạo ảnh cả canvas cho nét đầu trên ô trống** (`FrameContent.commit`, 8 MB ở 1080p) không được che trong ticket này (ticket chỉ nêu lần chép vùng). Đề xuất: để ticket riêng nếu cần; nó cũng xảy ra ở mọi chỗ khác tạo ảnh cả canvas (đọc khung, `restore`).

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** không cần (rủi ro trung bình)
- **Ghi chú:** Duyệt cả đợt 20261208-02 ngày 2026-12-09, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261208-02: plan T-061, T-022, T-060 và danh sách RUN-20261208-02, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #84. Tôi vừa duyệt vừa duyệt chéo T-022 vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ. -->

### RUN-20261208-02, phiên bản plan 1

- **Kết quả:** đã merge (PR #87, commit merge 948f465, 2026-12-09 08:26 UTC)
- **Nhánh, PR:** `claude/T-061-thieu-bo-nho`, PR #87; commit test 05ab8f7, commit code a52fe8e, commit test thêm sau rà soát 2fbc24f
- **Đã làm:** đủ mục 3.1 trên đúng 11 file của mục 3.2, tất cả trong `feature/editor`: `packFailed`, `unpackedFrames`, `keepUnpacked`, `onFailed` và các hàm tự lưu của `EditorViewModel`; `CellPatch.lost`, `copyForUndo`, `capture` bắt `OutOfMemoryError`; `LayerCell.stored`, tham số `copyArea` của `FrameContent`; `compressPng`, constructor phụ `@Inject` và `encode` ném `IOException` của kho. Code nguyên văn của mục 3.1 dùng được như viết; code trên nhánh giống hệt nhánh thử `trial/T-061-thieu-bo-nho` ở `feature/`. Phiên con làm bước 3 đến 5 trong worktree riêng.
- **Test viết trước:** 20 test mới (`EditorAutosaveTest` 11, `EditorUndoTest` 4, `StrokeStepTest` 4, `DefaultEditorRepositoryTest` 1), 4 test viết lại và 1 phần dựng theo mục 3.5. Trên khung rỗng `:feature:editor` 208 test, 21 đỏ ở câu khẳng định (18 test mới và 3 bản viết lại), khớp bảng mục 4; 4 test qua ngay đúng như plan ghi (`copyFailsAndWriteFails_back_reportedOnce`, `undoFirstStroke_afterFrameLeft_writesClearedCell`, `strokeThenUndo_oneSaveAfter25Seconds`, `undo_emptyCell_clearsStroke_marksEdited`), mỗi test có đối chứng của plan. Số test viết chặt thêm: 0. Test JVM mọi module trên khung rỗng: chỉ 21 test trên đỏ. Đối chứng C1 tới C10 sau commit code: mỗi bước chỉ đỏ đúng test plan ghi.
- **Rà soát độc lập:** vòng đầu 0 chặn, 2 nên sửa, 3 ghi chú. Hai điểm nên sửa đều chỉ đòi thêm test cho hành vi đã đúng; đã thêm ba test vào `EditorAutosaveTest.kt` (commit 2fbc24f, không đổi code): `copyFails_backThenUndo_failureGone_nextBackSavesBeforeLeaving` (bỏ `leaveUnsavedArmed = false` của nhánh xóa lỗi trong `saveRound`: đỏ `expected:<1> but was:<0>`), `copyFails_undoThenFailsAgain_reportedAgain` (bỏ `failureReported = false`: đỏ, chỉ một `SaveFailed`), `packFailsForFrameLeft_undoOnOpenFrame_statusStaysUnsaved` (bỏ vế `|| unpackedFrames.isNotEmpty()` của `updateSaveStatus`: đỏ `expected:<UNSAVED> but was:<SAVED>`). Mỗi đột biến chỉ làm đỏ đúng test của nó. Rà soát lại (vòng 1): 0 chặn, 0 nên sửa, 0 ghi chú. Ba ghi chú vòng đầu để người xem: `armTimer()` khi mở lại khung giữ trong bộ nhớ chưa có test (mục 4 đã nêu); khe hẹp chưa tái hiện: việc nén của `keepStrokes` bắt đầu trong lúc vòng lưu đang chờ ghi mà hỏng thì vòng đó không tính là lỗi (cần `compress` hỏng cùng lúc người dùng đổi khung trong vài chục ms); chuỗi hỏng kép hiếm báo `NOT_PACKED` thừa một lần, không mất nét.
- **Kết quả CI:** `scripts/check.sh` cục bộ qua trên a52fe8e (3649 test, 182 ảnh) và trên 2fbc24f (3652 test, 0 lỗi, 182 ảnh). `pr-check` xanh ở vòng đầu (lần chạy 48258044723). `main-guard` của commit merge: ghi ở Dòng thời gian của báo cáo phiên.
- **Lệch so với plan:** không có. Không file ngoài mục 3.2, không ảnh chuẩn đổi, không test cũ nào bị xóa. Sau commit test, file test chỉ đổi ở ba test thêm theo rà soát (ADR-0032/L9). `ktlintFormat` không đổi file test. Phương án dự phòng 3.4 không cần.
- **Việc còn lại:** không có.
- **Cần người xem:** ba ghi chú của rà soát, nhất là ghi chú 2 (khe hẹp khi nén hỏng trong lúc vòng lưu đang ghi), có thể thành ticket sau.
