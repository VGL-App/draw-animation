---
ticket: T-021
title: Hoàn tác, làm lại
status: done                 # draft | approved | stopped | done
version: 2                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 8                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 26.8M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order: 2 # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at: 2026-12-08
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-021: HOÀN TÁC, LÀM LẠI

## 1. Tóm tắt

Thêm lịch sử thao tác của màn vẽ: mỗi nét vẽ xong thành một bước, nút hoàn tác bỏ bước gần nhất, nút làm lại vẽ lại bước vừa bỏ, giữ 50 bước trong một lần mở dự án. Lịch sử là một khung chung (`UndoHistory`, `EditorStep`) để các công cụ sau (tô, vùng chọn, khung, layer) đăng ký bước của mình; ticket này đăng ký bước của nét cọ. Mỗi bước nét giữ ảnh vùng bị nét phủ trước khi vẽ, nén PNG ở nền để 50 bước không tốn nhiều bộ nhớ.

Plan viết trên nhánh chính cộng code của T-020 (tự lưu), vì T-021 chạy ngay sau T-020 trong cùng phiên và cần T-020 đã merge. Code chính đã viết thật trên nhánh thử có code T-020 và chạy qua `scripts/check.sh` (mục 4.1); mục 3.1 dán nguyên phần rủi ro nhất.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-11, tiêu chí 1 | Khi bấm hoàn tác thì thao tác gần nhất bị bỏ, kể cả nét vẽ, tô màu, biến đổi vùng chọn, thêm hay xóa khung, thêm hay xóa layer; bấm liên tiếp thì lùi được ít nhất 50 bước trong một lần mở dự án (câu hỏi 11) | Hôm nay màn vẽ chỉ có một thao tác đổi tranh: nét cọ Pencil (T-019). Ticket này làm khung và bước của nét; tô (T-024), vùng chọn (T-025), layer (T-027), khung (T-030) đăng ký bước của mình vào khung này trong ticket của chúng (phạm vi ticket: "Khung thao tác để các công cụ sau đăng ký bước"). KB-11 chỉ đạt đủ khi các ticket đó xong. Lịch sử giữ đúng 50 bước; bước thứ 51 đẩy bước cũ nhất ra. Lịch sử sống theo ViewModel: còn sau khi xoay máy, mất khi rời màn vẽ hay khi hệ thống dừng app (câu hỏi 11: "không giữ sau khi rời màn vẽ"). Bước gần nhất có thể thuộc một khung khác khung đang mở: câu hỏi 1 ở mục 8 |
| KB-11, tiêu chí 2 | Khi bấm làm lại thì thao tác vừa hoàn tác được làm lại; khi đã có thao tác mới sau hoàn tác thì làm lại không còn | Bước vừa hoàn tác sang ngăn làm lại; một nét mới xóa cả ngăn làm lại |
| KB-11, tiêu chí 3 | Khi không còn gì để hoàn tác hay làm lại thì nút tương ứng mờ đi và không làm gì | `canUndo`, `canRedo` của `EditorUiState.Ready` (đã có từ T-018, hôm nay luôn `false`) theo lịch sử; nút tắt của Material mờ đi và không nhận bấm |

Thiết kế tham chiếu: `features/editor/design/README.md`; mọi ảnh trong `design/screens/` vẽ hai nút ở trạng thái bật, không có ảnh nào vẽ nút mờ. Plan không đổi bố cục, chỉ nối hai nút đã có.

ADR liên quan: ADR-0001 (chỉ `:feature:editor`), ADR-0019 (log), ADR-0029, ADR-0031.

## 3. Giải pháp

### 3.1. Cách làm

Đường dẫn viết tắt: `…/editor/` cho `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/`. Mọi code mới nằm trong `:feature:editor`. Không ghi gì vào dự án ngoài đường tự lưu của T-020, không thêm sự kiện phân tích, không thêm chuỗi (mô tả "Undo", "Redo" đã có).

**Điều lấy từ code của T-020** (diff chạy thử của plan T-020, áp trên 48c377b): `LayerCell.edited` là "vẽ từ lúc đọc khung hay từ lần chụp để lưu gần nhất" và bị `FrameContent.takeEdited()` tắt mỗi vòng lưu; `markUnsaved()` đặt `saveStatus = UNSAVED` và bật đồng hồ 25 giây nếu chưa chạy; khung rời đi được nén qua `keepStrokes`, gọi `startPacking` trên `workScope`; `showFrame` chờ job nén của chính khung sắp mở; `editedCells` chỉ giữ PNG chưa ghi, ô đã ghi đọc lại từ kho. Plan T-020, mục 6 ghi các điểm nối cho T-021; plan này dùng đúng các điểm đó:

- Bước áp xong thì ô mang `edited = true` (`CellPatch.restore` đặt; làm lại đi qua `FrameContent.commit`, cũng đặt), rồi `applyStep` gọi `markUnsaved()` ở cuối, cùng chỗ tăng `revision`. Vòng lưu kế tiếp chụp ô đó qua `takeEdited()`.
- Hoàn tác cần mở khung khác thì đi qua `goToFrame`, hàm chung với `onFrameClick`: `keepStrokes` (tức `startPacking`) cho khung đang rời, rồi `showFrame`. Không nén thẳng.
- Lịch sử không dựa vào `edited` để biết ô đã đổi: mỗi bước giữ ảnh vùng của chính nó.

**Khung lịch sử (gói `…/editor/drawing/`).** `UndoHistory.kt`, nguyên văn đã chạy thử (KDoc rút gọn):

```kotlin
class UndoHistory<T : Any>(private val limit: Int) {
    private val undoSide = ArrayDeque<T>()
    private val redoSide = ArrayDeque<T>()

    val canUndo: Boolean get() = undoSide.isNotEmpty()
    val canRedo: Boolean get() = redoSide.isNotEmpty()

    /** A new step: nothing can be redone any more. */
    fun push(step: T) {
        redoSide.clear()
        undoSide.addLast(step)
        if (undoSide.size > limit) undoSide.removeFirst()
    }

    fun peekUndo(): T? = undoSide.lastOrNull()
    fun peekRedo(): T? = redoSide.lastOrNull()

    /** The step on top of the undo side was undone: it goes on top of the redo side. */
    fun undone() { undoSide.removeLastOrNull()?.let { redoSide.addLast(it) } }

    /** The step on top of the redo side was redone: it goes back on top of the undo side. */
    fun redone() { redoSide.removeLastOrNull()?.let { undoSide.addLast(it) } }

    fun dropUndo() { undoSide.removeLastOrNull() }
    fun dropRedo() { redoSide.removeLastOrNull() }
    fun clear() { undoSide.clear(); redoSide.clear() }
}
```

`EditorStep.kt` (nguyên văn phần khai báo): bước chỉ đổi ngăn sau khi đã áp xong; phần chờ (giải nén) tách khỏi phần áp, để phần áp chạy trên luồng chính không ngắt quãng, sau khi ViewModel đã kiểm lại khung.

```kotlin
interface EditorStep {
    /** The frame that has to be open for the step to apply; null for a step of the whole project. */
    val frameId: FrameId?
    /** A short name for the logs, such as `stroke`; never ids, names or what was drawn. */
    val label: String
    /** Gets ready to [undo]: unpacks what was packed. False when that cannot be read any more. */
    suspend fun prepare(codec: PatchCodec): Boolean = true
    /** Takes the step back on [frame], the open one. False, and nothing changes, when [frame] has nothing of it. */
    fun undo(frame: FrameContent?): Boolean
    /** Does the step again on [frame], the open one, after [undo]. False, and nothing changes, as for [undo]. */
    fun redo(frame: FrameContent?): Boolean
    /** Packs what the step keeps in memory, off the main thread; again after each [prepare]. */
    suspend fun pack(codec: PatchCodec) {}
}

interface PatchCodec {
    suspend fun packPatch(image: Bitmap): ByteArray
    suspend fun unpackPatch(bytes: ByteArray): Bitmap?
}
```

`CellPatch.kt`: ảnh một hình chữ nhật của một ô ở một thời điểm, nguyên văn phần chính:

```kotlin
class CellPatch private constructor(val rect: Rect, private var raw: Bitmap?, private val empty: Boolean) {
    private var png: ByteArray? = null

    suspend fun pack(codec: PatchCodec) {
        val image = raw ?: return
        if (png == null) png = codec.packPatch(image)
        // An undo may have used the raw image meanwhile: it only read it.
        if (raw === image) raw = null
    }

    suspend fun prepare(codec: PatchCodec): Boolean {
        if (empty || raw != null) return true
        val bytes = png ?: return false
        raw = codec.unpackPatch(bytes) ?: return false
        return true
    }

    fun restore(cell: LayerCell, width: Int, height: Int): Boolean {
        if (empty) {
            val image = cell.bitmap
            if (image != null) {
                val canvas = Canvas(image)
                canvas.clipRect(rect)
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            }
        } else {
            val patch = raw ?: return false
            val image = cell.bitmap ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                cell.bitmap = it
            }
            Canvas(image).drawBitmap(patch, rect.left.toFloat(), rect.top.toFloat(), REPLACE)
        }
        // The cell is no longer what was read or saved, even when it is back to that: saving has to see it.
        cell.edited = true
        return true
    }

    companion object {
        private val REPLACE = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }

        fun capture(cell: LayerCell, rect: Rect): CellPatch {
            val image = cell.bitmap ?: return CellPatch(Rect(rect), raw = null, empty = true)
            // A copy even for the whole canvas: the cell's image is mutable, so createBitmap never hands it back.
            val copy = Bitmap.createBitmap(image, rect.left, rect.top, rect.width(), rect.height())
            return CellPatch(Rect(rect), copy, empty = false)
        }
    }
}
```

`StrokeStep.kt`: `StrokeStep(frameId, layerId, stroke, before: CellPatch)`, `label = "stroke"`; `prepare` và `pack` chuyển cho `before`; `undo` tìm ô của `layerId` trong khung có đúng `frameId` rồi `before.restore(...)`; `redo` là `frame.commit(layerId, stroke)` lần nữa (cùng nét trên cùng điểm ảnh cho cùng kết quả, mục 4.1). Nguyên văn phần tạo bước:

```kotlin
internal const val PATCH_MARGIN_PX = 2

fun FrameContent.commitStep(layerId: LayerId, stroke: Stroke): StrokeStep? {
    val cell = layers.firstOrNull { it.layerId == layerId } ?: return null
    if (!stroke.touches(width, height)) return null
    val before = CellPatch.capture(cell, stroke.bounds(width, height))
    if (!commit(layerId, stroke)) return null
    return StrokeStep(frameId, layerId, stroke, before)
}

internal fun Stroke.bounds(width: Int, height: Int): Rect {
    val reach = brush.sizePx / 2f + PATCH_MARGIN_PX
    return Rect(
        floor(points.minOf { it.x } - reach).toInt().coerceIn(0, width),
        floor(points.minOf { it.y } - reach).toInt().coerceIn(0, height),
        ceil(points.maxOf { it.x } + reach).toInt().coerceIn(0, width),
        ceil(points.maxOf { it.y } + reach).toInt().coerceIn(0, height),
    )
}
```

`FrameContent.commit` và `FrameContent.kt` không đổi. Đường cong của `StrokeRasterizer` đi qua trung điểm các cặp điểm nên nằm trong hộp bao các điểm; `PATCH_MARGIN_PX` giữ viền khử răng cưa.

**Kho.** `EditorRepository` kế thừa `PatchCodec`; `DefaultEditorRepository` cài (nguyên văn):

```kotlin
    override suspend fun packPatch(image: Bitmap): ByteArray = withContext(Dispatchers.Default) { encode(image) }

    override suspend fun unpackPatch(bytes: ByteArray): Bitmap? = withContext(Dispatchers.Default) {
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }
```

`encode` là hàm riêng có sẵn từ T-020. Đi qua kho để test của ViewModel thay được bằng bản giả có cổng giữ. Ảnh vùng không bao giờ được ghi vào dự án.

**Bộ nhớ.** Một vùng thô tốn 4 byte mỗi điểm ảnh: nét phủ cả canvas 1080 x 1920 là 8,3 MB, 50 bước như vậy là 415 MB. Vì thế mỗi bước được nén PNG ở nền ngay sau khi tạo: bản nháp trước đo được 141 KB cho một nét nguệch ngoạc phủ cả canvas, 31 KB cho một nét dài thường. Trong lúc chờ nén, bước giữ ảnh thô; hoàn tác lúc đó dùng luôn ảnh thô. Hoàn tác giải nén lại vào bộ nhớ, rồi nén lại ngay sau khi áp (chỉ bỏ ảnh thô, PNG giữ nguyên). Lựa chọn khác ở câu hỏi 2, mục 8.

**ViewModel** (`…/editor/EditorViewModel.kt`). Nguyên văn đã chạy thử. Thêm trường và lời gọi trong `open()`:

```kotlin
    /** What can be undone and redone since the project was opened (spec editor, KB-11). */
    private val history = UndoHistory<EditorStep>(MAX_UNDO_STEPS)

    /** The latest of the undos, redos and waiting strokes, each one after the one before. */
    private var historyJob: Job? = null

    /**
     * Goes up at each opening. Every link of [historyJob] checks it after waiting: cancelling the latest link alone
     * would leave the links before it running.
     */
    private var historyGeneration = 0

    fun open() {
        openJob?.cancel()
        frameJob?.cancel()
        // No undo, redo or stroke still waiting applies to the history of the new opening.
        historyGeneration++
        historyJob?.cancel()
        historyJob = null
        history.clear()
        // ... the rest as T-020
```

`onFrameClick` giữ hai điều kiện thoát như cũ rồi gọi `goToFrame(current, index)`. Phần mới:

```kotlin
    fun onStroke(frameId: FrameId, stroke: Stroke) {
        val running = historyJob?.takeIf { it.isActive }
        if (running == null) {
            commitStroke(frameId, stroke)
            return
        }
        val generation = historyGeneration
        historyJob = viewModelScope.launch {
            running.join()
            if (generation == historyGeneration) commitStroke(frameId, stroke)
        }
    }

    fun onUndoClick() {
        enqueueHistory(undo = true)
    }

    fun onRedoClick() {
        enqueueHistory(undo = false)
    }

    /** Leaves the open frame, its strokes kept, and opens frame [index]: from the timeline, and from an undo. */
    private fun goToFrame(current: EditorUiState.Ready, index: Int) {
        savedState[KEY_FRAME] = current.project.frames[index].id.value
        keepStrokes(current.frame)
        state.value = current.copy(frameIndex = index, frame = null)
        showFrame(current.project, index)
    }

    private fun commitStroke(frameId: FrameId, stroke: Stroke) {
        val current = state.value as? EditorUiState.Ready ?: return
        val frame = current.frame?.takeIf { it.frameId == frameId } ?: return
        if (current.tool != EditorTool.BRUSH) return
        val step = frame.commitStep(current.activeLayerId, stroke) ?: return
        history.push(step)
        state.value = current.copy(
            revision = current.revision + 1,
            canUndo = history.canUndo,
            canRedo = history.canRedo,
        )
        // For developers only: at the info level the strokes would push everything else out of a crash report.
        logger.debug(LOG_TAG, "Stroke: points=${stroke.points.size}")
        markFirstStrokeOnce()
        markUnsaved()
        packLater(step)
    }

    private fun enqueueHistory(undo: Boolean) {
        if (state.value !is EditorUiState.Ready) return
        val before = historyJob?.takeIf { it.isActive }
        // Nothing to do and nothing running that could change that: nothing happens, nothing is logged.
        if (before == null && !(if (undo) history.canUndo else history.canRedo)) return
        val generation = historyGeneration
        historyJob = viewModelScope.launch {
            before?.join()
            if (generation == historyGeneration) applyStep(undo, generation)
        }
    }

    private suspend fun applyStep(undo: Boolean, generation: Int) {
        val step = (if (undo) history.peekUndo() else history.peekRedo()) ?: return
        val frame = frameFor(step) ?: return
        if (undo && !step.prepare(repository)) {
            // The packed pixels cannot be read: the step can never be undone.
            history.dropUndo()
            logger.warn(LOG_TAG, "Undo: ${step.label} dropped")
            updateHistoryState(bumpRevision = false)
            return
        }
        // Unpacking may not be stoppable: a new opening, or another frame chosen meanwhile, wins.
        val current = state.value as? EditorUiState.Ready
        if (generation != historyGeneration || current == null || current.frame !== frame) {
            packLater(step)
            return
        }
        val applied = if (undo) step.undo(frame) else step.redo(frame)
        when {
            applied && undo -> history.undone()
            applied -> history.redone()
            undo -> history.dropUndo()
            else -> history.dropRedo()
        }
        updateHistoryState(bumpRevision = applied)
        val name = if (undo) "Undo" else "Redo"
        if (!applied) {
            logger.warn(LOG_TAG, "$name: ${step.label} dropped")
            return
        }
        // For developers only, as strokes: 50 undos at the info level would push the rest out of a crash report.
        logger.debug(LOG_TAG, "$name: ${step.label}")
        markUnsaved()
        if (undo) packLater(step)
    }

    private suspend fun frameFor(step: EditorStep): FrameContent? {
        val start = state.value as? EditorUiState.Ready ?: return null
        val frameId = step.frameId ?: return start.frame
        val index = start.project.frames.indexOfFirst { it.id == frameId }
        if (index < 0) return null
        val reading = start.frameIndex == index && start.frame == null && frameJob?.isActive == true
        if (start.frameIndex != index || (start.frame == null && !reading)) goToFrame(start, index)
        frameJob?.join()
        val current = state.value as? EditorUiState.Ready ?: return null
        return current.frame?.takeIf { current.frameIndex == index && it.frameId == frameId }
    }

    private fun updateHistoryState(bumpRevision: Boolean) {
        state.update {
            if (it is EditorUiState.Ready) {
                it.copy(
                    revision = if (bumpRevision) it.revision + 1 else it.revision,
                    canUndo = history.canUndo,
                    canRedo = history.canRedo,
                )
            } else {
                it
            }
        }
    }

    /** Packs what [step] keeps raw, so 50 steps fit in memory. */
    private fun packLater(step: EditorStep) {
        viewModelScope.launch { step.pack(repository) }
    }
```

`companion object` thêm `MAX_UNDO_STEPS = 50`. KDoc của lớp thêm KB-11 và một đoạn về lịch sử; KDoc của `onFrameClick`, `onStroke`, `applyStep`, `frameFor` như bản chạy thử.

Ghi chú về thứ tự và luồng (mọi thứ dưới đây chạy trên luồng chính, giữa các điểm dừng):

- Một chuỗi duy nhất `historyJob`: mỗi lần hoàn tác, làm lại, và mỗi nét xong trong lúc chuỗi còn chạy, là một job mới chờ job trước. Nhờ vậy hai lần bấm nhanh áp đúng thứ tự, và nét xong trong lúc hoàn tác đang giải nén được vẽ sau, nên ảnh vùng cũ không đè lên nét mới. Không có job nào đang chạy thì `onStroke` vẽ ngay như hôm nay.
- Nét bị hoãn được kiểm lại lúc chạy (`commitStroke` đọc lại khung đang mở và công cụ): hoàn tác vừa mở khung khác thì nét của khung cũ bị bỏ, như nét của khung không còn mở hôm nay.
- `applyStep` mở khung của bước khi khung đang mở là khung khác, hoặc khi đúng khung đó mà `frame == null` và không có lần đọc nào đang chạy (lần đọc trước lỗi): cùng điều kiện đọc lại của `onFrameClick`. Đúng khung đó đang được đọc thì chỉ chờ `frameJob`, không đọc lần hai. Khung đó đang được nén sau khi rời đi thì `showFrame` chờ job nén của nó (có sẵn từ T-019, T-020).
- Đọc lỗi (đã phát `FrameFailed` như thường), hay người dùng chọn khung khác trong lúc chờ: `frameFor` trả `null`, lịch sử không đổi, nút vẫn bật. Bấm lần nữa thì đọc lại.
- Mở lại dự án (`open()`) tăng `historyGeneration`. `historyJob?.cancel()` chỉ hủy mắt cuối của chuỗi; các mắt trước vẫn chạy. Vì thế mỗi mắt so số thế hệ của nó ngay sau khi chờ mắt trước, và `applyStep` so lần nữa sau `prepare`: mắt nào của lần mở trước cũng không áp gì vào lịch sử mới. Hôm nay `open()` chỉ được gọi từ `init` và từ "Try again" ở trạng thái `Failed` (lịch sử trống), nên đây là phòng xa; test `openAgain_clearsHistory`, `openAgain_twoUndosWaiting_noneApplied` vẫn kiểm nó.
- Giải nén có thể không dừng được (giống đọc tệp): sau `prepare`, phép so số thế hệ bảo đảm một lần `open()` mới thắng; rồi so `current.frame !== frame`, nên một khung khác được chọn trong lúc giải nén cũng thắng. Phần áp sau đó không có điểm dừng, nên không có lần nén khung nào (`keepStrokes`) đọc ô trong lúc nó đang bị sửa.
- Bước không áp được: ảnh nén không đọc lại được (`prepare` sai), hay khung không còn layer của bước (`undo`, `redo` sai; chỉ xảy ra khi T-027 cho xóa layer): bỏ bước khỏi ngăn, log `warn` `"Undo: stroke dropped"`, không tăng `revision`.
- Log: `Undo: stroke`, `Redo: stroke` ở mức `debug` như dòng `Stroke`, để 50 lần hoàn tác không đẩy log khác khỏi báo cáo crash. Không có gì để làm thì không log.
- Nén ảnh vùng chạy trên `viewModelScope` (`packLater`): ViewModel bị xóa thì lịch sử cũng mất, nên không cần `workScope` của T-020.
- Bước của khung khác chạy được vì ảnh vùng gắn với mã khung và mã layer, không gắn với đối tượng `Bitmap`: khung đọc lại từ `editedCells` hay từ kho là đối tượng mới (test `DefaultEditorRepositoryTest.undo_onFrameReadAgain_restoresExactly`).

**Màn hình** (`…/editor/EditorScreen.kt`). `EditorScreen` thêm hai tham số `onUndo`, `onRedo` (mặc định `{}`, đặt sau `onExport`); `EditorTopBar` nhận `onUndo`, `onRedo` thay cho `onComingSoon` (hai nút là chỗ duy nhất của nó dùng `onComingSoon`); hai nút gọi chúng. `EditorRoute` truyền `onUndo = viewModel::onUndoClick`, `onRedo = viewModel::onRedoClick`. Bỏ chú thích "Nothing to undo yet (T-021)". KDoc của `EditorScreen` thêm câu về hai nút. Bố cục, kích thước, tag không đổi. Chữ ký `EditorRoute` không đổi, nên `:app` không sửa. KDoc của `EditorUiState.Ready` thay "Nothing can be undone yet (T-021)" bằng "[canUndo] and [canRedo] follow the history of steps (KB-11)".

**Lựa chọn của AI trong phạm vi plan:**

- Hoàn tác bấm được khi đang chọn công cụ nào cũng được.
- Chuyển khung, chọn công cụ, di chuyển và thu phóng canvas không phải là bước.
- Hệ thống dừng app rồi mở lại: ViewModel mới, lịch sử trống; nhờ T-020, tranh còn nhưng không lùi được các nét trước đó.

### 3.2. Danh sách file

Danh sách tính trên nhánh chính sau khi T-020 đã merge.

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/UndoHistory.kt` | `UndoHistory<T>` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/EditorStep.kt` | `EditorStep`, `PatchCodec` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CellPatch.kt` | `CellPatch`: chép, nén, giải nén, vẽ lại một vùng của ô |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeStep.kt` | `StrokeStep`, `FrameContent.commitStep`, `Stroke.bounds`, `PATCH_MARGIN_PX` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | Kế thừa `PatchCodec`; KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài `packPatch`, `unpackPatch` trên `Dispatchers.Default` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `history`, `historyJob`, `onUndoClick`, `onRedoClick`, `goToFrame`, `commitStroke`, `enqueueHistory`, `applyStep`, `frameFor`, `updateHistoryState`, `packLater`, `MAX_UNDO_STEPS`; `onStroke`, `onFrameClick`, `open()` theo mục 3.1; KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | Chỉ KDoc của `Ready` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Tham số `onUndo`, `onRedo`; `EditorTopBar` nhận chúng thay `onComingSoon`; `EditorRoute` nối ViewModel; bỏ chú thích "Nothing to undo yet"; KDoc |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/UndoHistoryTest.kt` | 6 test JUnit thuần của mục 4 |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeStepTest.kt` | 10 test Robolectric `NATIVE` của mục 4 |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorUndoTest.kt` | 22 unit test ViewModel của mục 4 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository` cài `packPatch`, `unpackPatch` bằng PNG thật trên luồng gọi; `holdPatch()`, `releasePatch()` giữ mọi lời gọi của hai hàm (chờ trong `NonCancellable`, như một lần giải nén không dừng được); `patchPacks`, `patchUnpacks` đếm; `patchesUnreadable` cho `unpackPatch` trả `null`; KDoc. Vào commit test của bước 3, cùng khung rỗng của mục 4 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Ba test mới của mục 4; import `commitStep`, `assertNotSame` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Phần dựng truyền `onUndo`, `onRedo` và đếm (`undoCalls`, `redoCalls`); test mới; `undoRedo_disabled` thêm câu (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Hai test mới của mục 4; import `assertIsEnabled`, `assertIsNotEnabled` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | `Screen()` nhận `canUndo`, `canRedo` (mặc định `true` như hôm nay); test `drawingNothingToUndo_light` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_drawing-nothing-to-undo_light.png` | Ảnh chuẩn mới: hai nút mờ |

Sáu ảnh chuẩn có sẵn của `feature/editor/src/test/screenshots/` (năm từ T-018, T-019 và `EditorScreen_drawing-not-saved_light.png` của T-020) không được đổi: chúng dựng với `canUndo = true, canRedo = true` và plan không đổi bố cục; lần chạy thử ghi lại cả module và không ảnh nào đổi. `EditorViewModelTest.kt` không sửa: test mới nằm ở `EditorUndoTest.kt`, để không gộp chung với test của T-019. `FrameContent.kt`, `strings.xml`, `EditorAutosaveTest.kt` và `app/` không sửa. Nơi đọc tag `editor_undo`, `editor_redo`: chỉ `EditorScreenTest` và (mới) `EditorRouteTest` (`grep -rn "editor_undo\|editor_redo" app scripts` không ra gì). Nơi cài `EditorRepository`: `DefaultEditorRepository` và `FakeEditorRepository`.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới; màn vẽ vẫn sau `feature_editor_enabled`.
- Quảng cáo: Không chạm.
- Sự kiện phân tích: Không chạm. Spec mục 6 không có sự kiện cho hoàn tác.
- Dữ liệu trên máy: Không thêm. Ảnh vùng chỉ nằm trong bộ nhớ; ô sau khi hoàn tác được ghi bằng đường tự lưu của T-020, cùng tệp ô.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. `Bitmap`, `Canvas`, `BitmapFactory`, `PorterDuffXfermode`, `Rect` chỉ làm việc trong bộ nhớ, không cần quyền ở phiên bản nào từ 26 tới 36.
- **Thư viện và SDK:** Không thêm. Các lớp trên thuộc Android SDK; coroutine (`Job`, `launch`, `join`) đã có trên classpath biên dịch của module qua plugin `template.android.feature` (ViewModel hôm nay đã dùng; lần chạy thử biên dịch được).

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** ảnh vùng đi qua PNG rồi vẽ lại có đúng từng điểm ảnh trên CI Linux không (mực nửa trong suốt được lưu dạng nhân sẵn alpha). Lần chạy thử trên macOS (mục 4.1) và bản nháp trước trong phiên cloud Linux đều đúng từng điểm ảnh.
- **Điều kiện chuyển:** `StrokeStepTest.undo_afterPack_restoresExactPixels` hay `DefaultEditorRepositoryTest.patch_roundTrip` vẫn đỏ vì lệch điểm ảnh sau 2 lần sửa, trong khi `StrokeStepTest.undo_restoresExactPixels_redoRepeats` (ảnh thô) qua.
- **Cách làm thay:** `packPatch` không nén PNG mà chép nguyên điểm ảnh (`copyPixelsToBuffer` vào `ByteArray` có 8 byte đầu ghi rộng, cao), `unpackPatch` dựng lại bằng `copyPixelsFromBuffer`. Cùng file của mục 3.2, cùng test, cùng tiêu chí. Bộ nhớ khi đó là 4 byte mỗi điểm ảnh của vùng; ghi điều này vào nhật ký và mục Cần người xem, vì 50 nét phủ cả canvas 1080p sẽ tốn khoảng 415 MB.

### 3.5. Hành vi đã có bị đổi

Từ `python3 scripts/existing-tests.py docs/features/editor/plans/T-021-hoan-tac-lam-lai.md` (số liệu ở mục 4.1). Script chạy trên code của nhánh chính lúc soạn plan (chưa có T-020); các test T-020 thêm (`EditorAutosaveTest`, test mới của `EditorRouteTest`, `EditorScreenTest`, `DefaultEditorRepositoryTest`) đã đọc thêm trên nhánh thử và có trong bảng.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Nút hoàn tác, làm lại khi bật thì gọi `onComingSoon` | Hai nút gọi `onUndo`, `onRedo` | Không test nào khẳng định hai nút bật gọi `onComingSoon`: `EditorScreenTest.notBuiltControls_callComingSoon` liệt kê 10 tag, không có `UNDO`, `REDO` | Giữ nguyên test đó. Test mới `undoRedo_callTheirCallbacks` (mục 4) |
| Nút tắt không nhận bấm | Không đổi | `EditorScreenTest.undoRedo_disabled` | Giữ mọi câu; thêm hai câu sau hai lần bấm lúc tắt: `assertEquals(0, undoCalls)`, `assertEquals(0, redoCalls)` |
| `canUndo`, `canRedo` luôn `false` trong ViewModel | Theo lịch sử | Không test nào của `EditorViewModelTest`, `EditorAutosaveTest` đọc hai trường này | Test mới ở mục 4 |
| `onStroke` vẽ vào layer trên cùng, tăng `revision` thêm 1 ngay trong lời gọi, log `debug` đúng một dòng `Stroke: points=2`, bỏ nét của công cụ khác, khung khác, ngoài canvas, gọi `markUnsaved()` | Không đổi khi không có `historyJob` đang chạy: `commitStroke` làm đúng các việc đó, `commitStep` gọi `commit`; nén ảnh vùng chạy ở job riêng và không log. Khi có `historyJob`, nét chờ rồi được kiểm lại | `EditorViewModelTest.stroke_bumpsRevisionOnTopLayer`, `strokeIgnored_changesNothing`, `firstStroke_marksOnce`, `markAlreadySet_neverWritten`, `markFails_triedAgainOnlyOnNextOpening`, `lessonProject_marksToo`; `EditorAutosaveTest.stroke_savesAfter25Seconds`, `status_followsSave` | Giữ |
| Rời khung thì nét được cất qua `keepStrokes` (`startPacking`); mở lại khung chờ job nén của chính nó | Không đổi; phần chuyển khung của `onFrameClick` tách thành `goToFrame`, cùng thứ tự lệnh | `EditorViewModelTest.strokeThenTwoQuickFrames_keepsStroke`, `packingOneFrame_doesNotHoldAnother`, `layersEditedInTurn_allKept`, `frameClick_showsThatFrame`, `twoQuickFrames_lastWins`, `frameFails_dropsOldImageAndReports`, `failedFrame_clickedAgain_readsAgain`; `EditorAutosaveTest.frameChangeDuringCountdown_savesBothFrames`, `frameOpenedWhileSavePacks_waitsForPacking` | Giữ |
| Mở dự án, cờ, `project_open`, khôi phục khung và công cụ | Không đổi; `open()` thêm hủy `historyJob` và `history.clear()` | `EditorViewModelTest.open_logsOnce`, `newViewModel_sameSavedState_keepsFrameAndTool`, `savedFrameGone_opensFirstFrame`, `flagTurnsOffWhileOpen_staysOpen`, `missingProject_failed_retryOpens` | Giữ |
| `FrameContent.commit`, `takeEdited` và cách vẽ nét | Không đổi, file không sửa | `FrameContentTest` (cả lớp), `EditorScreenScreenshotTest.drawingStrokes_light` | Giữ |
| Kho đọc khung, nén ô, ghi ô | Không đổi; thêm hai hàm | `DefaultEditorRepositoryTest.loadFrame_*`, `packThenLoad_roundTrips`, `saveCells_*`, `pack_encodesPngAndRecycles`, `savedCells_comeBackInNewRepository` | Giữ |
| Bố cục thanh tiêu đề, vùng chạm 48 dp của hai nút, dòng phụ | Không đổi | `EditorScreenTest.everyControl_reachable`, `allControls_present`, `statusLine_*`; sáu ảnh chuẩn có sẵn | Giữ, ảnh không ghi lại |
| Nét, khung nhìn sau khi xoay máy; quay lại, Export, ra nền; thông báo lỗi khung | Không đổi | `EditorRouteTest.recreate_keepsStrokeAndViewport_dropsUnfinished`, `recreate_keepsFrameAndTool`, `frameFailed_showsMessage`, `background_savesStroke`, `systemBack_savesThenCallsOnBack`; `EditorCanvasGestureTest.frameChangesMidStroke_dropsStroke` | Giữ |

Các test khác mà script liệt kê thuộc module khác (`core/ads`, `feature/export`, `feature/onboarding`, `feature/projects`, `feature/sample`, `feature/settings`, `app`) và khớp chỉ vì từ chung (`frame`, `Ready`, `Loading`, `Failed`, `open`); plan không sửa file nào của các module đó. Lần chạy thử xác nhận mọi test có sẵn vẫn qua.

## 4. Kiểm thử

Khung rỗng của bước 3: các lớp và hàm mới có chữ ký đúng; `UndoHistory` không giữ gì (`push` không làm gì, `canUndo` luôn sai); `commitStep` gọi `commit` rồi trả `null`; `CellPatch.restore` trả `false`; `onUndoClick`, `onRedoClick` rỗng; `onStroke` giữ nguyên thân của T-020 (gọi `commit`, chưa qua `commitStroke`), để `stroke_bumpsRevisionOnTopLayer`, `firstStroke_marksOnce` không đỏ ở commit test; hai nút gọi `onComingSoon` như cũ; `packPatch` trả mảng rỗng, `unpackPatch` trả `null`.

Dữ liệu chung: `StrokeStepTest` dùng khung 200 x 400 hai layer và cọ rộng 8 như `FrameContentTest`; `line()` từ (20, 100) tới (180, 100); layer trên của `drawnFrame()` đã có một nét mực 50% dọc x = 60 và một nét mực đặc rộng 12 dọc x = 120; `crossing()` là nét rộng 30, mực có alpha riêng 0x80, độ đậm 37%, qua (20, 100), (100, 120), (180, 90). `EditorUndoTest` dựng ViewModel như `EditorViewModelTest` (`MainDispatcherRule`, `runTest`), canvas 1080 x 1920; `line()` từ (100, 100) tới (300, 300) qua (200, 200); `horizontal(y)` từ x = 100 tới 900; "khung 1" là chỉ số 0. "Đúng từng điểm ảnh" nghĩa là `Bitmap.sameAs` với bản chép lấy trước.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-11, tiêu chí 1 và 2: khung lịch sử | Unit test (JUnit thuần) | `UndoHistoryTest.pushUndoRedo_movesStepBetweenSides`: push a, b; `peekUndo()` là b; sau `undone()` thì `peekUndo()` là a, `peekRedo()` là b; sau `redone()` thì `peekUndo()` là b, `peekRedo()` là `null` |
| KB-11, tiêu chí 2: thao tác mới xóa làm lại | Unit test | `UndoHistoryTest.pushAfterUndo_dropsRedo`: push a, b, `undone()` (đối chứng: `canRedo` đúng), push c: `canRedo` sai, `peekUndo()` là c, sau `undone()` là a |
| KB-11, tiêu chí 1: 50 bước | Unit test | `UndoHistoryTest.limit_dropsOldest`: `limit = 50`, push 1 tới 51; lùi tới hết được đúng danh sách 51 về 2; sau đó `canUndo` sai |
| KB-11, tiêu chí 3 | Unit test | `UndoHistoryTest.empty_nothingToUndoOrRedo`: `peekUndo()`, `peekRedo()` là `null`, `canUndo`, `canRedo` sai; `undone()`, `redone()`, `dropUndo()`, `dropRedo()` trên lịch sử trống không ném lỗi, `canUndo` vẫn sai. Đối chứng: sau một push thì `canUndo` đúng |
| Bỏ bước không áp được | Unit test | `UndoHistoryTest.drop_removesTopOfOneSideOnly`: push a, b, c, `undone()` (đối chứng: `peekRedo()` là c, `peekUndo()` là b); `dropUndo()`: `peekUndo()` là a, `peekRedo()` vẫn c; `dropRedo()`: `canRedo` sai, `peekUndo()` vẫn a. `clear_emptiesBothSides`: đối chứng hai ngăn đều có bước; sau `clear()` cả hai sai |
| KB-11, tiêu chí 1 và 2: nét, ảnh thô | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_restoresExactPixels_redoRepeats`: chép `before` của layer trên của `drawnFrame()`; `commitStep(top, crossing())` trả bước; chép `after`, khác `before`; `undo` trả `true`, ô đúng từng điểm ảnh như `before`; `redo` trả `true`, ô đúng từng điểm ảnh như `after` |
| KB-11, tiêu chí 1: nét, sau khi nén | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_afterPack_restoresExactPixels`: như trên; `pack(codec)` với codec PNG thật đếm được 1 lần nén; trước `prepare`, `undo` trả `false` và ô không đổi; `prepare` trả `true`, 1 lần giải nén; `undo` cho ô đúng từng điểm ảnh như `before`; `pack` lần nữa không nén thêm (vẫn 1) |
| Ảnh nén không đọc được | Unit test Robolectric `NATIVE` | `StrokeStepTest.prepare_unreadablePng_false`: đối chứng bước nén rồi `prepare` trả `true`; codec trả `null` khi giải nén thì `prepare` trả `false`, `undo` trả `false` |
| KB-11, tiêu chí 1: ô chưa có ảnh | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_emptyCell_clearsStroke_marksEdited`: ô `bitmap = null`; `commitStep(top, line())`; đối chứng (100, 100) là mực; test đặt `edited = false`; `undo`: ô `sameAs` ảnh trống cùng cỡ, `edited` đúng |
| Đánh dấu cho tự lưu | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_marksEdited`: sau `commitStep`, test đặt `edited = false` (như sau `takeEdited`); `undo`: `edited` đúng; đặt lại `false`, `redo`: `edited` đúng |
| Vùng giữ đúng cỡ nét | Unit test Robolectric `NATIVE` | `StrokeStepTest.patch_coversStrokeOnly`: `commitStep(top, line()).before.rect == Rect(14, 94, 186, 106)`; nét (-10, 5) tới (30, 5) cho `Rect(0, 0, 36, 11)` |
| Vùng cả canvas vẫn là bản chép | Unit test Robolectric `NATIVE` | `StrokeStepTest.patch_wholeCanvas_isCopy`: nét rộng 40 từ (-30, -30) tới (230, 430) trên `drawnFrame()`: `rect == Rect(0, 0, 200, 400)`; `undo` cho ô đúng từng điểm ảnh như trước nét |
| Nét không vào tranh thì không thành bước | Unit test Robolectric `NATIVE` | `StrokeStepTest.commitStep_nothingDrawn_noStep`: nét ngoài canvas, và layer không có trong khung: trả `null`, ô đúng từng điểm ảnh như trước. Đối chứng: `line()` trên layer có thật trả bước |
| Layer khác không bị chạm | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_otherLayerUntouched`: layer dưới tô đỏ; vẽ và hoàn tác trên layer trên; layer dưới đúng từng điểm ảnh như trước, `edited` của nó sai |
| Bước mà khung không còn layer | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_layerGone_false`: khung chỉ có layer dưới: `undo`, `redo` trả `false`, không ném lỗi, ô không có ảnh. Đối chứng: `undo` trên khung có layer trả `true` |
| Nén và giải nén của kho | Unit test Robolectric `NATIVE` | `DefaultEditorRepositoryTest.patch_roundTrip`: ảnh 64 x 48 có điểm đặc, điểm alpha 0x80, điểm alpha 0x2F, còn lại trống; `unpackPatch(packPatch(ảnh))` `sameAs` ảnh gốc; ảnh gốc không bị `recycle`. `unpackPatch_notAnImage_null`: `byteArrayOf(1, 2, 3)` trả `null`; đối chứng là test trên |
| Bước áp lên khung đọc lại (đường thật) | Unit test Robolectric `NATIVE` | `DefaultEditorRepositoryTest.undo_onFrameReadAgain_restoresExactly`: kho thật; khung 0 có một nét dọc; chép `beforeStep`; `commitStep` một nét ngang; chép `afterStep`; `step.pack(repository)`. Khung đọc lại bằng `loadFrame(edited = packEdited(frame))` (đối tượng khác) và khung đọc từ dự án bởi kho mới sau `takeEdited`, `pack`, `saveCells` (trả `SAVED`): với mỗi khung, `prepare` đúng, `undo` cho ô `sameAs` `beforeStep`, `edited` đúng, `redo` cho ô `sameAs` `afterStep` |
| KB-11, tiêu chí 3: nút theo lịch sử | Unit test ViewModel | `EditorUndoTest.stroke_enablesUndo`: mới mở thì `canUndo`, `canRedo` sai; sau `onStroke` thì `canUndo` đúng, `canRedo` sai |
| KB-11, tiêu chí 1 | Unit test ViewModel | `EditorUndoTest.undo_removesStroke_enablesRedo`: `onStroke(line())`, điểm (200, 200) là mực; `onUndoClick()`: điểm đó trong suốt, `revision` là 2, `canUndo` sai, `canRedo` đúng; log có đúng một dòng bắt đầu bằng "Undo" hay "Redo": (`DEBUG`, `"Undo: stroke"`) |
| KB-11, tiêu chí 2 | Unit test ViewModel | `EditorUndoTest.redo_bringsStrokeBack`: tiếp sau hoàn tác, `onRedoClick()`: điểm (200, 200) là mực, `canUndo` đúng, `canRedo` sai, dòng log cuối là (`DEBUG`, `"Redo: stroke"`) |
| KB-11, tiêu chí 2 | Unit test ViewModel | `EditorUndoTest.strokeAfterUndo_dropsRedo`: nét A, hoàn tác (đối chứng: `canRedo` đúng), nét B: `canRedo` sai; `onRedoClick()` không đổi `revision` |
| KB-11, tiêu chí 1: 50 bước | Unit test ViewModel | `EditorUndoTest.fiftyStrokes_allUndone`: 50 nét `horizontal(100 + 20 i)`; 50 lần `onUndoClick()`: ô `sameAs` ảnh trống 1080 x 1920, `canUndo` sai, `canRedo` đúng. `fiftyOneStrokes_oldestStays`: 51 nét, 50 lần hoàn tác: `canUndo` sai, (500, 100) của nét đầu vẫn là mực, (500, 120) của nét thứ hai trong suốt |
| KB-11, tiêu chí 3: không làm gì | Unit test ViewModel | `EditorUndoTest.nothingToUndo_changesNothing`: mới mở, `onUndoClick()`, `onRedoClick()`: `revision` 0, không dòng log "Undo" hay "Redo", `rendered == [0]`. Đối chứng: sau một nét, `onUndoClick()` cho `revision` 2 |
| Bước của khung khác (câu hỏi 1) | Unit test ViewModel | `EditorUndoTest.undo_strokeOfAnotherFrame_opensItAndUndoes`: nét ở khung 1, `onFrameClick(4)`, `onUndoClick()`: `frameIndex` 0, `frame` là `contentOf(0)`, (200, 200) trong suốt, `canRedo` đúng. Rồi `onFrameClick(4)`, `onRedoClick()`: `frameIndex` 0, (200, 200) là mực |
| Khung của bước đọc lỗi | Unit test ViewModel | `EditorUndoTest.undo_frameFails_keepsStep`: nét ở khung 1, sang khung 5, `failFrames = setOf(0)`, `onUndoClick()`: hiệu ứng đúng `[FrameFailed]`, `frameIndex` 0, `frame` `null`, `canUndo` đúng, `canRedo` sai. Bỏ lỗi, `onUndoClick()` lần nữa: `rendered == [0, 4, 0, 0]` (đọc lại), (200, 200) trong suốt, `canRedo` đúng |
| Khung của bước đang được đọc | Unit test ViewModel | `EditorUndoTest.undo_whileStepFrameIsRead_waitsThenUndoes`: nét ở khung 1, sang khung 5, `hold(0)`, `onFrameClick(0)`, `onUndoClick()`: (200, 200) vẫn là mực; `release(0)`: `rendered == [0, 4, 0]` (không đọc lần hai), (200, 200) trong suốt, `canRedo` đúng |
| Khung của bước đang được nén sau khi rời | Unit test ViewModel | `EditorUndoTest.undo_whileFramePacking_waitsThenUndoes`: nét ở khung 1, `holdPack()`, sang khung 5, `onUndoClick()`: `frameIndex` 0, `frame` `null`, (200, 200) vẫn mực; `releasePack()`: `frame` là `contentOf(0)`, `editedGiven[0]` có layer 1, (200, 200) trong suốt |
| Người dùng chọn khung khác giữa chừng | Unit test ViewModel | `EditorUndoTest.undo_otherFramePickedMeanwhile_keepsStep`: nét ở khung 1, sang khung 5, `hold(0)`, `onUndoClick()`, `onFrameClick(7)`, `release(0)`: `frameIndex` 7, `frame` là `contentOf(7)`, `canUndo` đúng, `canRedo` sai, (200, 200) của `contentOf(0)` vẫn mực |
| Người dùng chọn khung khác trong lúc giải nén | Unit test ViewModel | `EditorUndoTest.undo_otherFramePickedWhileUnpacking_keepsStep`: nét A, nét `horizontal(600)` (đã nén); `holdPatch()`; `onUndoClick()`; `onFrameClick(4)`; `releasePatch()`: `frameIndex` 4, (300, 600) của `contentOf(0)` vẫn mực, `canUndo` đúng, `canRedo` sai |
| Hai lần bấm nhanh | Unit test ViewModel | `EditorUndoTest.undoTwiceQuickly_inOrder`: nét A, nét `horizontal(600)` (đã nén: `patchPacks` là 1, vùng của A là ô trống nên không nén); chép ô; `holdPatch()`; hai lần `onUndoClick()`; `releasePatch()`: ô `sameAs` ảnh trống, `canUndo` sai; hai lần `onRedoClick()`: ô `sameAs` bản chép |
| Nét xong khi đang hoàn tác | Unit test ViewModel | `EditorUndoTest.strokeWhileUndoRuns_committedAfter`: nét A, nét `horizontal(600)`; `holdPatch()`; `onUndoClick()`; `onStroke` nét dọc (500, 400) tới (500, 800); `releasePatch()`: (300, 600) trong suốt, (500, 500) và (500, 600) là mực, `canRedo` sai; thêm hai lần hoàn tác thì `canUndo` sai |
| Nét bị hoãn khi hoàn tác mở khung khác | Unit test ViewModel | `EditorUndoTest.strokeWhileUndoOpensOtherFrame_dropped`: nét ở khung 1, sang khung 5, `hold(0)`, `onUndoClick()`, `onStroke(sampleFrameId(5), line())`, `release(0)`: `frameIndex` 0, ô của `contentOf(4)` không có ảnh, `canUndo` sai, `canRedo` đúng |
| Hoàn tác trước khi nén xong | Unit test ViewModel | `EditorUndoTest.undoBeforePacked_usesRawPatch`: nét A; `holdPatch()`; nét `horizontal(600)`; `onUndoClick()`: `patchUnpacks` 0, (300, 600) trong suốt, (200, 200) mực; `releasePatch()`: (300, 600) vẫn trong suốt; `onRedoClick()`: (300, 600) là mực |
| Ảnh nén không đọc được | Unit test ViewModel | `EditorUndoTest.unreadablePatch_dropsStep`: nét A, nét `horizontal(600)`, `patchesUnreadable = true`; `onUndoClick()`: (300, 600) vẫn mực, `revision` không đổi, log đúng (`WARN`, `"Undo: stroke dropped"`), `canUndo` đúng; `onUndoClick()` lần nữa: (200, 200) trong suốt, `canRedo` đúng |
| Mở lại xóa lịch sử, hủy hoàn tác đang chờ | Unit test ViewModel | `EditorUndoTest.openAgain_clearsHistory`: nét A, nét `horizontal(600)` (đối chứng: `canUndo` đúng); `holdPatch()`; `onUndoClick()`; `open()`; `releasePatch()`: `canUndo`, `canRedo` sai, (300, 600) vẫn mực; `onUndoClick()` không đổi gì. `openAgain_twoUndosWaiting_noneApplied`: nét A, `horizontal(600)`, `horizontal(800)`; `holdPatch()`; hai lần `onUndoClick()` (mắt thứ hai chờ mắt thứ nhất); `open()`; `releasePatch()`: (300, 800) và (300, 600) vẫn mực, `canUndo`, `canRedo` sai |
| Tự lưu thấy thay đổi của hoàn tác (T-020) | Unit test ViewModel | `EditorUndoTest.undo_afterSave_marksUnsavedAndSavesAgain`: nét, `advanceTimeBy(25_001)`: một lần ghi, `SAVED`, `edited` sai; `onUndoClick()`: `UNSAVED`, `edited` đúng; `advanceTimeBy(25_001)`: hai lần ghi, lần hai có ô layer 1 của khung 1, `SAVED`. `strokeThenUndo_oneSaveAfter25Seconds`: nét, 10 giây, hoàn tác, thêm 15 001 ms: đúng một lần ghi có ô đó; thêm 60 giây vẫn một, `SAVED` |
| KB-11, tiêu chí 3: nút mờ không nhận bấm | Compose UI test | `EditorScreenTest.undoRedo_disabled` (có sẵn, thêm câu ở mục 3.5) |
| KB-11: nút bật gọi đúng hàm | Compose UI test | `EditorScreenTest.undoRedo_callTheirCallbacks`: `canUndo = true, canRedo = true`; bấm `editor_undo`: `undoCalls` 1, `redoCalls` 0; bấm `editor_redo`: `undoCalls` 1, `redoCalls` 1; `comingSoonCalls` 0 |
| KB-11, cả ba tiêu chí trên màn thật | Compose UI test (`EditorRouteTest`, ViewModel thật, kho giả) | `EditorRouteTest.undoRedo_onCanvas`: mới mở, hai nút tắt; `drawStroke()` có sẵn (màu tại `onScreen(540, 960)` là `INK`): `editor_undo` bật, `editor_redo` tắt; bấm `editor_undo`: màu là `WHITE`, `editor_undo` tắt, `editor_redo` bật; bấm `editor_redo`: màu là `INK`, `editor_undo` bật, `editor_redo` tắt |
| Lịch sử còn sau khi xoay máy | Compose UI test | `EditorRouteTest.recreate_keepsHistory`: `drawStroke()`, `scenario.recreate()` và đặt lại nội dung như test có sẵn: `editor_undo` bật; bấm: màu tại `onScreen(540, 960)` là `WHITE` |
| KB-11, tiêu chí 3: nút mờ | Screenshot test, khung `en-w411dp-h891dp-xxhdpi` | `EditorScreenScreenshotTest.drawingNothingToUndo_light` ghi `"src/test/screenshots/EditorScreen_drawing-nothing-to-undo_light.png"`: `canUndo = false, canRedo = false`, như `drawingNoAd_light` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `EditorScreen_drawing-no-ad_small.png` có sẵn, không đổi: plan không đổi bố cục |
| Đúng thiết kế | `scripts/design-compare.sh editor` | Plan không vẽ ảnh thiết kế nào; lệnh chạy xong thì `design/review/` không đổi |
| Ảnh thiết kế của ticket khác (T-018): `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark` | Screenshot test | T-018 đã vẽ; ảnh chuẩn có sẵn, plan này không đổi |
| Ảnh thiết kế của ticket khác (T-022): `EditorScreen_tool-brush_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_color-picker_light`, `EditorScreen_color-picker_dark` | Screenshot test | T-022 vẽ |
| Ảnh thiết kế của ticket khác (T-023): `EditorScreen_brush-locked_light`, `EditorScreen_brush-locked_dark` | Screenshot test | T-023 vẽ |
| Ảnh thiết kế của ticket khác (T-024): `EditorScreen_tool-fill_light`, `EditorScreen_tool-fill_dark` | Screenshot test | T-024 vẽ |
| Ảnh thiết kế của ticket khác (T-025): `EditorScreen_tool-select_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tool-text_dark` | Screenshot test | T-025 vẽ |
| Ảnh thiết kế của ticket khác (T-026): `EditorScreen_more-menu_light`, `EditorScreen_more-menu_dark`, `EditorScreen_ruler_light`, `EditorScreen_ruler_dark`, `EditorScreen_symmetry_light`, `EditorScreen_symmetry_dark` | Screenshot test | T-026 vẽ |
| Ảnh thiết kế của ticket khác (T-027): `EditorScreen_layers_light`, `EditorScreen_layers_dark` | Screenshot test | T-027 vẽ |
| Ảnh thiết kế của ticket khác (T-028): `EditorScreen_layer-locked_light`, `EditorScreen_layer-locked_dark` | Screenshot test | T-028 vẽ |
| Ảnh thiết kế của ticket khác (T-029): `EditorScreen_onion-settings_light`, `EditorScreen_onion-settings_dark` | Screenshot test | T-029 vẽ |
| Ảnh thiết kế của ticket khác (T-030): `EditorScreen_timeline-multiselect_light`, `EditorScreen_timeline-multiselect_dark` | Screenshot test | T-030 vẽ |
| Ảnh thiết kế của ticket khác (T-031): `EditorScreen_frame-rate_light`, `EditorScreen_frame-rate_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_hold-frame_dark` | Screenshot test | T-031 vẽ |
| Ảnh thiết kế của ticket khác (T-032): `EditorScreen_sound_light`, `EditorScreen_sound_dark` | Screenshot test | T-032 vẽ |
| Ảnh thiết kế của ticket khác (T-034): `EditorScreen_sound-locked_light`, `EditorScreen_sound-locked_dark` | Screenshot test | T-034 vẽ |
| Ảnh thiết kế của ticket khác (T-035): `EditorScreen_playing_light`, `EditorScreen_playing_dark` | Screenshot test | T-035 vẽ |
| Ảnh thiết kế của ticket khác (T-036): `EditorScreen_reference_light`, `EditorScreen_reference_dark` | Screenshot test | T-036 vẽ |
| Ảnh thiết kế của ticket khác (T-037): `EditorScreen_camera_light`, `EditorScreen_camera_dark` | Screenshot test | T-037 vẽ |
| Ảnh thiết kế của ticket khác (T-038): `EditorScreen_tour_light`, `EditorScreen_tour_dark` | Screenshot test | T-038 vẽ |
| Ảnh thiết kế của ticket khác (T-039): `EditorScreen_lesson-step_light`, `EditorScreen_lesson-step_dark` | Screenshot test | T-039 vẽ |
| Ảnh thiết kế của ticket khác (T-040): `EditorScreen_drawing_light`, `EditorScreen_drawing_dark` | Screenshot test | T-040 vẽ |
| Ảnh thiết kế của ticket khác (T-041): `EditorScreen_drawing_light_unfolded`, `EditorScreen_drawing_dark_unfolded` | Screenshot test | T-041 vẽ |
| Bộ nhớ thật khi lịch sử đầy | Kiểm tra thủ công (máy thật: khác, giới hạn bộ nhớ của app chỉ có trên máy; Robolectric không có) | Trên bản staging, dự án 1080p: vẽ 50 nét nguệch ngoạc phủ gần cả canvas, liên tục; bấm hoàn tác 50 lần, rồi làm lại 50 lần. App không dừng, tranh về trống rồi đủ lại; sau đó chờ dòng phụ về "saved", rời màn và mở lại: tranh như lúc rời |
| Ảnh chuẩn mới đúng ý | Kiểm tra thủ công (người: xem ảnh chuẩn) | Mở `EditorScreen_drawing-nothing-to-undo_light.png`: hai nút hoàn tác, làm lại mờ hơn nút quay lại, các phần khác như `EditorScreen_drawing-no-ad_light.png` |

Không viết tệp kịch bản emulator: mọi tiêu chí đã có test tự động trên JVM với cử chỉ thật, và các tệp kịch bản hiện có đã dùng hết ngân sách thời gian của `device-session` (plan T-020 gộp phần của nó vào tệp T-011 vì lý do đó).

**Hai yêu cầu chồng nhau** (lịch sử là trạng thái theo đối tượng, dùng bởi nhiều lời gọi song song): hai lần bấm (`undoTwiceQuickly_inOrder`), nét trong lúc hoàn tác (`strokeWhileUndoRuns_committedAfter`, `strokeWhileUndoOpensOtherFrame_dropped`), hoàn tác trong lúc nén ảnh vùng (`undoBeforePacked_usesRawPatch`), hoàn tác trong lúc đọc hay nén khung (`undo_whileStepFrameIsRead_waitsThenUndoes`, `undo_whileFramePacking_waitsThenUndoes`), chọn khung khác giữa chừng (`undo_otherFramePickedMeanwhile_keepsStep`, `undo_otherFramePickedWhileUnpacking_keepsStep`), mở lại giữa chừng (`openAgain_clearsHistory`, `openAgain_twoUndosWaiting_noneApplied`), vòng tự lưu của T-020 (`undo_afterSave_marksUnsavedAndSavesAgain`, `strokeThenUndo_oneSaveAfter25Seconds`).

**Đường tới lời áp bước:** `step.undo`, `step.redo` chỉ được gọi trong `applyStep`, chỉ chạy qua `enqueueHistory` (từ `onUndoClick`, `onRedoClick`). Mỗi lần áp đi qua ba cổng, kiểm ngay trước lời áp chứ không chỉ lúc bấm: khung của bước đang mở và đã đọc xong (`frameFor`), chưa có lần mở dự án mới (`generation == historyGeneration`, so sau khi chờ mắt trước và sau `prepare`), khung đang mở vẫn là khung vừa lấy (`current.frame !== frame`). Mỗi cổng có test đóng giữa chừng: `undo_frameFails_keepsStep`, `undo_otherFramePickedMeanwhile_keepsStep` (cổng đầu); `openAgain_clearsHistory`, `openAgain_twoUndosWaiting_noneApplied` (cổng hai); `undo_otherFramePickedWhileUnpacking_keepsStep` (cổng ba).

**Bước đối chứng sau code** (ghi vào nhật ký): đổi `val running = historyJob?.takeIf { it.isActive }` thành `val running: Job? = null` thì đúng một test đỏ, `strokeWhileUndoRuns_committedAfter`; đổi `if (generation != historyGeneration || current == null || current.frame !== frame)` thành `if (current == null || current.frame !== frame)` thì đúng hai test đỏ, `openAgain_clearsHistory` và `openAgain_twoUndosWaiting_noneApplied`; đổi `(start.frame == null && !reading)` thành `false` (cổng đầu) thì đúng một test đỏ, `undo_frameFails_keepsStep`; đổi `|| current == null || current.frame !== frame)` thành `|| current == null)` thì đúng một test đỏ, `undo_otherFramePickedWhileUnpacking_keepsStep`. Đổi tạm bằng `perl -pi -e 's/\Q<chữ cũ>\E/<chữ mới>/' feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt`, `git diff --stat -- <tệp>` để chắc tệp đã đổi, chạy `./gradlew :feature:editor:testDebugUnitTest --tests '*EditorUndoTest*'`, rồi `git checkout -- <tệp>`. Lần chạy thử đã làm đúng bốn lần đổi này, kết quả đúng như trên.

**Ngoại lệ viết test trước:**

- Ảnh chuẩn `EditorScreen_drawing-nothing-to-undo_light.png`: ghi ở bước 4 bằng `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có ảnh này; người xem (dòng cuối của bảng).
- `EditorScreenTest.undoRedo_disabled` qua ngay cả sau khi thêm câu, vì nút tắt không gọi gì; đối chứng của nó là `undoRedo_callTheirCallbacks`.
- `UndoHistoryTest.empty_nothingToUndoOrRedo`, `StrokeStepTest.undo_layerGone_false`, `EditorUndoTest.nothingToUndo_changesNothing` có phần qua trên khung rỗng; mỗi test có câu đối chứng ghi trong bảng để đỏ đúng lý do.
- KDoc và chú thích: không có test.

### 4.1. Chạy thử

- **Đã chạy thử:** toàn bộ code của mục 3.1 và mọi test của mục 4, viết thật trong worktree riêng từ `origin/main` 48c377b cộng diff chạy thử của T-020 (một commit cục bộ, không đẩy), ngày 2026-12-08, trên máy dev (macOS). Diff giữ ở thư mục tạm của phiên lập plan. Bản nháp trước còn chạy thử riêng phần chép, nén, vẽ lại vùng trong phiên cloud Linux (test tạm `PatchTrialTest`, 3 test qua, 2026-12-04).
- **Lệnh:** `scripts/check.sh`; trước đó `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun` (ghi ảnh chuẩn mới; `git status --short -- '*/src/test/screenshots/*'` chỉ có ảnh mới, không ảnh có sẵn nào đổi) và bốn lần đối chứng ở mục 4.
- **Kết quả `check.sh` (2026-12-08, trên diff T-020 trước khi T-020 sửa sau rà soát):** `== Cổng chất lượng: QUA`, "Test JVM: 3621 test, 0 lỗi. Ảnh screenshot: 182"; thêm 1 ảnh so với nhánh chỉ có T-020. Lần chạy đầu đỏ ở `:feature:editor:ktlintTestSourceSetCheck` vì một dòng test dài hơn 120 ký tự; đã tách dòng, lần hai qua. Không gặp lỗi mockk "Could not self-attach" của `:feature:lessons`. Phương án dự phòng ở mục 3.4 chưa cần thử.
- **Chạy lại sau rà soát độc lập (2026-12-08), số liệu hiện tại:** worktree mới từ 48c377b, áp diff T-020 mới nhất (chờ trong `saveCells` của kho giả hủy được, `armTimer()` trong `saveRound`, tham số `copyImage` của `FrameContent`, `copyFails` của kho giả), rồi diff T-021 có thêm số thế hệ (`historyGeneration`) và hai test `undo_otherFramePickedWhileUnpacking_keepsStep`, `openAgain_twoUndosWaiting_noneApplied`. Chỉ KDoc của `FakeEditorRepository` trong `Fakes.kt` cần gộp tay (giữ cả câu `copyFails` của T-020 và câu về `packPatch` của T-021); không phần nào của T-020 chạm code dán ở mục 3.1 hay câu kiểm ở mục 4. `./gradlew :feature:editor:ktlintCheck :feature:editor:testDebugUnitTest --rerun`: qua, 0 lỗi. `:feature:editor` từ 141 test (chỉ T-020) lên 186: thêm 45 test, gồm 6 `UndoHistoryTest`, 10 `StrokeStepTest`, 22 `EditorUndoTest`, 3 `DefaultEditorRepositoryTest`, 1 `EditorScreenTest`, 2 `EditorRouteTest`, 1 `EditorScreenScreenshotTest`. Bốn lần đối chứng ở mục 4 chạy trên diff T-020 ngay trước bản này, với cùng code T-021. Không chạy lại `check.sh` vì chỉ `:feature:editor` khác lần chạy `check.sh` trên.
- Điều đã thấy khi chạy thử, đã sửa vào plan:
  - Bản nháp trước để `undo` tự giải nén rồi áp trong cùng một hàm `suspend`: người dùng chọn khung khác trong lúc giải nén thì bước vẫn vẽ vào khung đã rời, đúng lúc khung đó đang được nén. Plan tách `prepare` (chờ) khỏi `undo`, `redo` (áp, không chờ) và kiểm lại khung giữa hai phần.
  - Kho giả giữ lần giải nén trong `NonCancellable` (như đọc tệp): không so lại sau `prepare` thì `openAgain_clearsHistory` đỏ, vì bước vẫn áp sau khi `open()` đã xóa lịch sử. `historyJob?.cancel()` chỉ hủy mắt cuối của chuỗi, nên plan dùng số thế hệ thay cho `ensureActive()` (rà soát độc lập).
  - Bước có vùng là ô trống (nét đầu tiên trên ô) không có ảnh để nén: `patchPacks` chỉ đếm các bước sau. Câu của `undoTwiceQuickly_inOrder` ghi 1, không phải 2.
  - Các số đo bộ nhớ ở mục 3.1 (141 KB, 31 KB một bước) lấy từ lần chạy thử của bản nháp trước; lần này không đo lại.
  - Chưa chạy thử: bộ nhớ thật trên máy khi lịch sử đầy (mục 4, kiểm tay).
- **Test có sẵn (`scripts/existing-tests.py`, 2026-12-08, trên nhánh chính chưa có T-020):** 573 test dùng tên hay tag của các file Kotlin ngoài test mà plan sửa; "Cần xem trước" 80, "Nên xem" 428. Phần lớn khớp vì từ chung (`frame`, `open`, `Ready`) ở module khác mà plan không chạm. Các test của `:feature:editor` trong hai nhóm, cùng test của T-020 trên nhánh thử, đã đọc và nằm trong bảng của mục 3.5; lần chạy thử xác nhận chúng vẫn qua

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Đã xét: điểm 7 không chạm (chỉ `:feature:editor`, không sửa `:core:*`, build hay CI); điểm 9 không chạm (không thêm khóa, không đổi định dạng tệp; ảnh vùng chỉ trong bộ nhớ); điểm 2, 3, 4 không chạm (mục 3.3).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module, nhưng nhiều phần: bốn file mới ở `drawing/`, kho, ViewModel, màn hình; giao diện `EditorRepository` và chữ ký `EditorScreen` thêm hàm, tham số |
| B. Độ rõ của yêu cầu | 1 | Spec `confirmed`, câu hỏi 11 đã trả lời. AI phải tự đề xuất vài điều spec không nói: bước của khung khác, giới hạn đúng 50, cách giữ ảnh vùng (mục 8) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test tự động; còn bộ nhớ trên máy thật và một ảnh chuẩn cần người xem |
| D. Ảnh hưởng chéo | 2 | Không chạm ngoài module, nhưng sửa `EditorViewModel.kt`, `EditorScreen.kt`, `EditorRepository.kt`, `Fakes.kt` mà T-020 (cùng đợt, chạy ngay trước) cũng sửa, và dựa vào hàm của T-020 (`markUnsaved`, `startPacking`) |
| E. Độ mới của kỹ thuật | 2 | Lịch sử thao tác, chép và vẽ lại vùng ảnh, chuỗi job nối tiếp chưa có trong dự án; kỹ thuật phổ biến. Đã chạy thử (mục 4.1) |
| **Tổng** | 8 | **Mức: Trung bình** |

Ticket chấm sơ bộ `low`; plan ra Trung bình vì A, D và E.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: Không có ngoài `:feature:editor`.
- **Phụ thuộc T-020 (tự lưu, cùng PR đợt với plan này).** Plan cần code của T-020 đã merge: `markUnsaved()`, `startPacking`, `workScope`, `LayerCell.edited` theo nghĩa mới, kho giả có `saveCells`, `holdPack` chờ cả `pack`. Danh sách chạy xếp T-021 ngay sau T-020; ticket ghi `depends_on: [T-019, T-020]`. **T-020 dừng hay chưa merge thì phiên bỏ qua T-021** (task phụ thuộc task vừa dừng, `risk-scoring.md`, mục 4), không tự viết lại trên nhánh chính cũ.
  - Plan T-020 còn được sửa nhỏ sau rà soát (`takeEdited` bỏ qua ô mà `Bitmap.copy` trả `null` và giữ `edited = true`; `onExportClick` bị bỏ qua khi đang rời màn, `onBackClick` khi đang Export; chờ trong `saveCells` của kho giả hủy được). Các thay đổi đó không chạm hàm mà plan này gọi hay test của plan này đọc; ô giữ `edited = true` vẫn được vòng sau chụp, nên hoàn tác vẫn được lưu.
  - Code của T-020 khác diff chạy thử ở chỗ plan này dựa vào (tên `markUnsaved`, `startPacking`, `keepStrokes`, `showFrame`, tham số của kho giả): phiên nối theo tên thật theo ADR-0029, ghi vào nhật ký; phải đổi hành vi của tự lưu thì dừng theo mục 7.
- Task khác có thể xung đột:
  - T-022 (cọ, tẩy): tẩy và cọ mới đi qua `commitStep` thì tự có bước; cọ có nét rộng hơn hộp bao (bóng, vệt) phải tính lại `Stroke.bounds`.
  - T-024 (tô), T-025 (vùng chọn): cài `EditorStep` bằng `CellPatch` trước (và sau, nếu không vẽ lại được), đẩy vào `history` qua cùng đường với `commitStroke`.
  - T-027 (layer), T-030 (khung): cài `EditorStep` với `frameId = null`; xóa khung hay layer phải giữ các ô của nó trong bước để lấy lại được (KB-9: "xóa khung thì có thể lấy lại bằng hoàn tác"), và bước nét của khung đã xóa chỉ được áp sau khi bước xóa đã hoàn tác, điều mà thứ tự của lịch sử bảo đảm. `frameFor` hôm nay trả `null` khi không thấy khung của bước (không xảy ra trong ticket này vì không xóa được khung); T-030 quyết định bỏ bước đó hay không. T-027 đổi `activeLayerId`: `StrokeStep` đã giữ mã layer của riêng nó.
  - T-059 (hình trong khung nhỏ): hoàn tác đổi tranh, nên nó vẽ lại khung nhỏ theo `revision`.
- Đề xuất thứ tự chạy: sau T-019 (đã merge) và ngay sau T-020, cùng phiên.

## 7. Điều kiện dừng riêng

- Một trong sáu ảnh chuẩn có sẵn của `feature/editor` lệch thì dừng, không ghi lại.
- Phải ghi vào thư mục dự án ngoài đường tự lưu của T-020, hay sửa một module `:core:*` để một tiêu chí đạt thì dừng.
- Phải đổi `FrameContent.commit` hay `StrokeRasterizer` để hoàn tác đúng từng điểm ảnh thì dừng: nét đã vẽ của người dùng không được đổi hình vì ticket này.
- Phải đổi hành vi của tự lưu (`requestSave`, `saveRound`, `markUnsaved`, `takeEdited`) hay một test của `EditorAutosaveTest` đỏ thì dừng: plan chỉ gọi các hàm đó.
- Một đường thứ hai tới `step.undo` hay `step.redo` ngoài `applyStep` thì dừng.

## 8. Câu hỏi cho người duyệt

**Cần người quyết:**

1. **Bấm hoàn tác khi bước gần nhất nằm ở khung khác khung đang mở thì sao?** Spec không nói. Ví dụ: vẽ ở khung 3, sang khung 7, bấm hoàn tác. Đề xuất của AI: app tự mở khung 3 và bỏ nét đó ngay trong một lần bấm, để người dùng thấy cái vừa mất. Phương án khác: (b) lần bấm đầu chỉ mở khung 3, lần sau mới bỏ nét; (c) lịch sử riêng cho từng khung, nút chỉ lùi các bước của khung đang mở. Plan viết theo đề xuất; chọn (b) hay (c) thì plan cần phiên bản mới.
2. **Giữ ảnh vùng nén PNG ở nền, hay giữ thô với trần bộ nhớ?** Đề xuất của AI: nén PNG (mục 3.1), luôn đủ 50 bước; đổi lại có thêm việc nền và bước giải nén khi hoàn tác. Phương án khác: giữ ảnh thô, đặt trần (ví dụ 64 MB) và bỏ bước cũ nhất khi vượt; code gọn hơn, nhưng khi người dùng vẽ nhiều nét phủ cả canvas thì lùi được ít hơn 50 bước, trái tiêu chí 1 của KB-11 nếu spec không sửa.
3. **Giới hạn đúng 50 bước?** Spec ghi "ít nhất 50". Đề xuất của AI: giữ đúng 50, bước cũ nhất tự rơi; muốn nhiều hơn thì đổi một hằng số.
4. **Hoàn tác phải mở khung khác mà khung đọc chậm hay lỗi.** Trong lúc chờ, nút vẫn bật và lần bấm chưa có phản hồi nào ngoài việc khung đang mở chuyển sang khung của bước (canvas trống tới khi đọc xong); đọc lỗi thì chỉ có thông báo "Couldn't show this frame." có sẵn, lịch sử giữ nguyên và bấm lần nữa thì đọc lại. Đề xuất của AI: giữ như vậy, không thêm chuỗi hay trạng thái chờ. Phương án khác: tắt hai nút trong lúc đang áp bước, hay thêm một thông báo riêng (cần chuỗi mới).

**Lựa chọn của AI, để biết, không cần trả lời:**

- Thứ tự với T-020: T-020 chạy trước, T-021 viết trên code của nó (mục 6).
- Lịch sử mất khi hệ thống dừng app ở nền rồi mở lại, không chỉ khi rời màn vẽ.
- Chuyển khung, đổi công cụ, di chuyển và thu phóng canvas không tính là bước.
- Không thêm sự kiện phân tích và không thêm chuỗi.
- Ảnh chuẩn mới cho nút mờ không có ảnh thiết kế tương ứng; dùng màu nút tắt mặc định của Material.
- Log hoàn tác, làm lại ở mức `debug` như nét; bước bị bỏ vì không áp được log `warn`.
- Bước không áp được (ảnh nén không đọc lại được, khung không còn layer) bị bỏ khỏi lịch sử, không báo người dùng; hôm nay chỉ xảy ra khi bộ nhớ hỏng.
- Test ViewModel của ticket nằm ở tệp mới `EditorUndoTest.kt`, không thêm vào `EditorViewModelTest.kt`.
- Nét vẽ xong trong lúc một lần hoàn tác còn đang giải nén chờ lần hoàn tác đó: nét biến khỏi canvas từ lúc nhấc tay tới khi được vẽ vào ô (thường vài chục mili giây, một lần nháy ngắn). Đổi lại, ảnh vùng cũ không bao giờ đè lên nét mới.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật (rủi ro trung bình, không cần duyệt chéo)
- **Ghi chú:** Duyệt cả đợt 20261208-01 ngày 2026-12-08, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261208-01: plan T-020, T-021 và danh sách RUN-20261208-01, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #70 và #78. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ.
Đường làm nhanh (ADR-0048): tiêu đề "Làm nhanh YYYY-MM-DD, phiên bản plan N", ghi trong lần đẩy cuối của PR, sau rà soát độc lập và trước CI; Kết quả ghi "merge bằng PR này", Kết quả CI ghi "CI của PR này", bỏ dòng Cần người xem sáng nay, ghi việc cần người kiểm. -->

### RUN-20261208-01, phiên bản plan 2

- **Kết quả:** đã merge (PR #82, commit merge 3e8a135, 2026-12-08 07:35 UTC)
- **Nhánh, PR:** `claude/T-021-hoan-tac-lam-lai`, PR #82; commit test 9fa512b, commit code 157fe3b, commit test thêm sau rà soát 9d54503
- **Đã làm:** đủ mục 3.1 trên 18 file của mục 3.2, tất cả trong `feature/editor`: `UndoHistory`, `EditorStep`, `PatchCodec`, `CellPatch`, `StrokeStep`; `packPatch`, `unpackPatch` của kho; `history`, `historyJob`, `onUndoClick`, `onRedoClick`, `goToFrame`, `commitStroke`, `applyStep` trong `EditorViewModel`; hai nút của thanh tiêu đề gọi `onUndo`, `onRedo`; ảnh chuẩn mới `EditorScreen_drawing-nothing-to-undo_light.png`. Code nguyên văn của mục 3.1 dùng được như viết, bước 4 không có vòng sửa nào. Mọi tên của T-020 mà plan dựa vào (`markUnsaved`, `startPacking`, `keepStrokes`, `showFrame`, tham số của kho giả) khớp code thật, không phải nối lại. Phiên con làm bước 3 đến 5 trong worktree riêng.
- **Test viết trước:** 45 test (`EditorUndoTest` 22, `StrokeStepTest` 10, `UndoHistoryTest` 6, `DefaultEditorRepositoryTest` 3, `EditorRouteTest` 2, `EditorScreenTest` 1, `EditorScreenScreenshotTest` 1) và hai câu thêm vào `EditorScreenTest.undoRedo_disabled` (mục 3.5). 44 đỏ đúng lý do trên khung rỗng (ví dụ `stroke_enablesUndo`: `AssertionError` ở câu `canUndo`); phiên chính chạy lại module trên commit test: 186 test, 44 đỏ. `drawingNothingToUndo_light` qua ngay (ảnh chuẩn, ngoại lệ của plan); `undoRedo_disabled` qua ngay như plan ghi. 1 test viết chặt lại trước commit test: `unpackPatch_notAnImage_null` (khung rỗng trả `null` nên sẽ qua ngay; thêm câu đối chứng PNG thật giải nén ra khác `null`). Test JVM mọi module trên khung rỗng: chỉ 44 test mới đỏ, `EditorAutosaveTest` qua. Bốn lần đối chứng của mục 4 sau commit code đều khớp plan.
- **Rà soát độc lập:** vòng đầu 0 chặn, 1 nên sửa, 3 ghi chú. Điểm nên sửa (chỉ đòi thêm test cho hành vi đã đúng): không test nào đỏ khi bỏ một trong hai lời gọi `packLater(step)` của `applyStep`. Đã thêm hai test vào `EditorUndoTest.kt` (commit 9d54503, không đổi code): `undoAgain_unpacksAgain`, `undoGivenUpWhileUnpacking_packsAgain`. Đột biến: code không đổi thì 24 test của `EditorUndoTest` qua; thay dòng `if (undo) packLater(step)` bằng chú thích thì đúng `undoAgain_unpacksAgain` đỏ; bỏ `packLater(step)` ở nhánh bỏ cuộc (sau `current.frame !== frame`) thì đúng `undoGivenUpWhileUnpacking_packsAgain` đỏ. Rà soát lại (vòng 1): 0 chặn, 0 nên sửa, 1 ghi chú. Ghi chú để người xem (nguyên văn trong PR #82 và báo cáo phiên): `dropUndo()` chạy trước phép so số thế hệ; hoàn tác nét đầu trên ô trống để lại ảnh trong suốt và tự lưu ghi nó thành tệp; chép ảnh vùng trên luồng chính không chịu được thiếu bộ nhớ; câu `canUndo` của test mới không phân biệt hai trường hợp.
- **Kết quả CI:** `scripts/check.sh` cục bộ qua trên 157fe3b (3627 test, 182 ảnh) và trên 9d54503 (3629 test, 0 lỗi, 182 ảnh), mỗi lần một lượt. `pr-check` xanh ở vòng đầu (lần chạy 48009214775). `main-guard` của commit merge: ghi ở Dòng thời gian của báo cáo phiên.
- **Lệch so với plan:** không có file ngoài mục 3.2; không test cũ nào bị xóa hay đổi câu khẳng định ngoài hai câu thêm của mục 3.5. Sau commit test, file test đổi ở hai chỗ: ảnh chuẩn mới (commit code) và hai test thêm theo rà soát (9d54503). Bước 4 (chi tiết test), câu khẳng định thêm, không nới: `undo_onFrameReadAgain_restoresExactly` (`assertNotSame`, câu ô đọc lại `sameAs` trước khi hoàn tác, `step.pack(repository)` giữa hai khung); `undo_otherFramePickedWhileUnpacking_keepsStep` (`patchPacks == 1`, `patchUnpacks == 1`); `commitStep_nothingDrawn_noStep` (`edited` sai); `strokeAfterUndo_dropsRedo`, `openAgain_clearsHistory` (câu điểm ảnh). ADR-0032/L5: ktlint gộp khai báo `StrokeStep` thành hai dòng, trong commit test. ADR-0032/L9: hai test thêm theo điểm nên sửa. Phương án dự phòng 3.4 không cần. Phiên con tự báo gõ nhầm một lệnh có heredoc rỗng và `perl -0pi ... /dev/null`, không đụng tệp nào của repo.
- **Việc còn lại:** kiểm tay bộ nhớ trên máy thật khi lịch sử đầy (mục 4).
- **Cần người xem:** ảnh chuẩn mới; ba ghi chú của rà soát, nhất là ghi chú 2 (PNG trong suốt cho ô trước đó không có tệp) và 3 (`OutOfMemoryError` khi chép vùng).
