---
ticket: T-020
title: Tự lưu và khôi phục sau khi app tắt đột ngột
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 26.8M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: [core]      # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order: 1 # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer: Nhật # bắt buộc khi risk_level là high
approved_at: 2026-12-08
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-020: TỰ LƯU VÀ KHÔI PHỤC SAU KHI APP TẮT ĐỘT NGỘT

## 1. Tóm tắt

Từ T-019, nét vẽ chỉ nằm trong bộ nhớ của màn vẽ: rời màn là mất tranh. Plan này ghi các ô đã vẽ xuống thư mục dự án: 25 giây sau nét chưa lưu đầu tiên, ngay khi app ra nền, khi màn vẽ bị gỡ, và xong trước khi quay lại hay mở màn Xuất. Dòng phụ của tiêu đề theo trạng thái lưu; lỗi ghi báo trên màn, nét vẫn còn. Việc ghi đi qua một hàm mới `ProjectRepository.saveCells` của `:core:project` (có kiểm dự án còn tồn tại, không đổi định dạng file), phần còn lại nằm trong `:feature:editor`. Code chính đã viết thật và chạy qua `scripts/check.sh` trong một worktree thử (mục 4.1); mục 3.1 dán nguyên phần rủi ro nhất.

Plan viết lại theo code thật của T-019 (PR #74, commit 5239219) và T-042 (màn Xuất đã nối nút "Export"). Bản nháp trước viết trên bản nháp của T-019; những chỗ lệch mà plan T-019, mục 6 nêu đã được xử lý ở mục 3.1.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-16 | Khi người dùng vẽ thì app tự lưu, không cần bấm lưu; dòng phụ của tiêu đề hiện "saved" khi đã lưu xong | Mỗi nét làm dự án thành "chưa lưu". Dòng phụ có ba dạng: "Frame n / m · saved" khi không còn gì chưa lưu; "Frame n / m" (bỏ chữ "saved") từ nét chưa lưu đầu tiên tới khi ghi xong; "Frame n / m · unsaved" khi lần ghi gần nhất lỗi. Thiết kế chỉ có chữ "saved"; hai dạng còn lại do AI đề xuất và đã đo không bị cắt (câu hỏi 2) |
| KB-16 | Khi app tắt đột ngột giữa lúc vẽ thì mở lại dự án mất tối đa 30 giây công | Lần ghi bắt đầu 25 giây sau nét chưa lưu đầu tiên, còn 5 giây cho việc nén và ghi (câu hỏi 4). Mở lại dự án đọc ô từ kho như T-019 đã làm, nên nét đã ghi hiện lại. Không có bản nháp riêng hay bước "khôi phục" nào hỏi người dùng |
| KB-16 | Khi rời màn vẽ, bấm Xuất hay chuyển app sang nền thì app lưu xong trước | Quay lại (nút trên thanh tiêu đề và nút back của máy): ghi xong rồi mới gọi `onBack`. "Export": ghi xong rồi mới gọi `onExport` (màn Xuất của T-042 đọc dự án đã lưu). Ra nền: bắt đầu ghi ngay ở `ON_STOP`; app không chặn được hệ thống dừng tiến trình, nên "xong trước" ở đây là ghi ngay, không chờ đồng hồ. Màn vẽ bị gỡ mà không qua quay lại (vỏ app chuyển đi nơi khác): ghi ở `onCleared` |
| KB-16, trường hợp đặc biệt | Khi bộ nhớ máy đầy và không lưu được thì báo cho người dùng, app không dừng đột ngột, phần đang vẽ vẫn còn trên màn | `saveCells` trả `ProjectResult.Failure`, không ném lỗi. ViewModel đặt `saveStatus = FAILED` và phát một thông báo; nét vẫn trong bộ nhớ và trên màn, 25 giây sau thử lại. Quay lại khi không lưu được: ở lại màn vẽ, báo; bấm quay lại lần nữa thì rời, bỏ phần chưa lưu (câu hỏi 3) |
| KB-20 (phần "tự lưu xong") | Khi bấm quay lại thì app tự lưu xong rồi về danh sách; khi bấm "Export" thì app tự lưu xong rồi mở màn Xuất | Plan chỉ bảo đảm `onBack` và `onExport` được gọi sau khi ghi xong. Quảng cáo xen giữa khi rời màn là việc của T-040 |
| KB-1 | Khi mất mạng thì popup chung hiện; phần đã vẽ vẫn được tự lưu như KB-16 | Tự lưu không đọc trạng thái mạng, nên vẫn chạy dưới popup |
| KB-18 (câu "tự lưu xong rồi về màn Bài học") | Không thuộc ticket này | Dự án bài học cũng lưu như dự án thường; đi về đâu là việc của T-039 |

Câu hỏi đã trả lời của spec không có câu nào riêng về tự lưu. Spec settings KB-8: dòng "Autosave · Every 30 s" chỉ để xem; chu kỳ là hằng trong code.

Thiết kế tham chiếu: `features/editor/design/README.md`, ảnh `design/screens/EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark` (đã có screenshot test từ T-018, plan không ghi lại). Dòng phụ theo `design/context/EditorScreen_drawing-no-ad_light.md`: "Frame 12 / 48 · saved", kiểu `bodySmall`, màu `onSurfaceVariant`. Thiết kế không có trạng thái chưa lưu hay lỗi lưu.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0003 (cờ), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0024 (app luôn cần mạng), ADR-0029, ADR-0031 (test có sẵn).

## 3. Giải pháp

### 3.1. Cách làm

Đường dẫn viết tắt: `…/editor/` cho `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/`, `…/project/` cho `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/`.

**Điều lấy từ code thật của T-019** (đã đọc trên nhánh chính 48c377b): `LayerCell.edited` bật khi `FrameContent.commit` vẽ vào ô và không bao giờ tắt; `packEdited(frame)` nén các ô `edited` và không tắt dấu; khung rời đi được nén trong một job riêng của khung (`packJobs`, hàm `keepStrokes`, chạy trên `viewModelScope`, không `NonCancellable`); `showFrame` chỉ chờ job nén của chính khung sắp mở rồi gọi `loadFrame(project, index, editedCells[id])`; không có `Mutex`; `DefaultEditorRepository` nhận `ProjectStore`, `DeviceSettingsRepository`, `AppLogger`; `EditorRoute` gọi thẳng `onBack` và `onExport(project.id)` (T-042).

**Ý chính:**

- `editedCells` đổi nghĩa thành "PNG đã nén mà chưa ghi": ô ghi xong thì rời bản đồ, nên khung mở lại đọc ô từ kho (trả lời câu hỏi 9 của plan T-019 về bộ nhớ).
- `LayerCell.edited` đổi nghĩa thành "vẽ từ lúc đọc khung hay từ lần lấy ảnh để lưu gần nhất". Hàm mới `FrameContent.takeEdited()` chép ảnh các ô `edited` (bản không sửa được) và tắt dấu, trên luồng chính như `commit`, nên nét sau đó không bao giờ vẽ vào ảnh đang nén ở luồng nền. T-021 đặt `edited = true` sau khi hoàn tác, nên tự lưu tự thấy thay đổi đó.
- Không thêm khóa nào giữa việc lưu và việc đổi khung (plan T-019, mục 6: không giữ khóa lúc mở khung khác). Phần nén ảnh của khung đang mở được đăng ký vào `packJobs` của khung đó, nên `showFrame` chờ nó như chờ nén của khung đã rời. Vòng ghi chờ mọi job nén (`joinAll`) rồi mới ghi.
- Mọi việc nén và ghi chạy trên `workScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)` của ViewModel, không bị hủy khi ViewModel bị xóa. Nhờ vậy `onCleared` vẫn ghi được phần còn lại, và lần ghi đã bắt đầu luôn xong. `keepStrokes` chuyển sang `workScope` cùng lý do.
- Chỉ một vòng ghi tại một lúc (`requestSave`). Yêu cầu tới giữa lúc đang ghi làm vòng đang chạy chạy thêm một lần, với trigger mạnh nhất (`BACK` > `EXPORT` > `BACKGROUND` > `TIMER`), và trả về job đang chạy, nên ai chờ job đó (quay lại, Export) chờ cả vòng thêm.
- Sau khi ghi được, chỉ bỏ khỏi `editedCells` những PNG đúng là đối tượng vừa ghi (`!==`): ô được nén lại trong lúc ghi giữ nét mới hơn và chờ vòng sau.

**Kho dự án, `:core:project`** (`…/project/repository/ProjectRepository.kt`, `DefaultProjectRepository.kt`). Thêm vào interface (nguyên văn, đã chạy thử):

```kotlin
    /**
     * Writes [cells] of an existing project, then `project.json` with `updatedAtMillis` set to now; nothing else of
     * `project.json` changes. NOT_FOUND when the project is gone and UNREADABLE when its `project.json` cannot be read:
     * nothing is written then. An empty map writes nothing and succeeds with the stored project. On NO_SPACE or
     * WRITE_FAILED some cells may already be written, each one whole, while `project.json` is still the previous one:
     * the caller keeps its cells and calls again with all of them.
     */
    suspend fun saveCells(id: ProjectId, cells: Map<ProjectFile.Cell, ByteArray>): ProjectResult<Project>
```

Cài đặt (nguyên văn):

```kotlin
    override suspend fun saveCells(id: ProjectId, cells: Map<ProjectFile.Cell, ByteArray>): ProjectResult<Project> =
        withProjectLock(id) {
            // Read under the lock: a project deleted meanwhile is not brought back by writing its cells.
            val stored = when (val result = store.read(id)) {
                ProjectReadResult.NotFound -> return@withProjectLock ProjectResult.Failure(ProjectFailure.NOT_FOUND)
                is ProjectReadResult.Corrupt, is ProjectReadResult.NewerVersion ->
                    return@withProjectLock ProjectResult.Failure(ProjectFailure.UNREADABLE)
                is ProjectReadResult.Ok -> result.project
            }
            if (cells.isEmpty()) return@withProjectLock ProjectResult.Success(stored)
            val saved = stored.copy(updatedAtMillis = clock())
            try {
                // Files first, project.json last, as ProjectStore asks.
                cells.forEach { (cell, bytes) -> store.writeFile(id, cell, bytes) }
                store.write(saved)
            } catch (e: IOException) {
                return@withProjectLock writeFailure("Cells not saved", e, removeOnFailure = null)
            }
            changed()
            ProjectResult.Success(saved)
        }
```

- KDoc của lớp thêm "saving cells" vào danh sách việc xếp theo khóa dự án. KDoc của `ProjectFailure.NO_SPACE` và `WRITE_FAILED` thêm ", except by [ProjectRepository.saveCells]".
- Không đổi định dạng: đường dẫn `cells/<frameId>/<layerId>.png` và `formatVersion` giữ nguyên; `ProjectStore`, `ProjectFormat`, `FileProjectStore` không sửa. `save`, `rename`, `duplicate`, `delete` không sửa.
- Mỗi tệp được ghi nguyên tử (có sẵn): app tắt giữa chừng để lại từng ô ở bản cũ hoặc bản mới, không có ô hỏng; `project.json` ghi cuối.
- Bốn lớp giả cài `ProjectRepository` trong test (`RefreshCountingRepository`, `ListProjectRepository`, `RecordingProjectRepository`, `CreatingProjectRepository`) thêm `saveCells` = `error("not used")` để biên dịch được. `grep -rln "override suspend fun duplicate(id: ProjectId)" --include='*.kt' .` ra đúng các lớp này, `DefaultProjectRepository`, và hai lớp của `ProjectsRepository` (interface khác, không bị ảnh hưởng).

**Kho của màn vẽ** (`…/editor/data/EditorRepository.kt`, `DefaultEditorRepository.kt`):

- `suspend fun pack(images: Map<LayerId, Bitmap>): Map<LayerId, ByteArray>`: nén PNG trên `Dispatchers.Default`, `recycle()` từng ảnh trong `finally`. `packEdited` dùng chung hàm `encode` riêng.
- `suspend fun saveCells(id: ProjectId, cells: Map<FrameId, Map<LayerId, ByteArray>>): SaveOutcome`: đổi khóa thành `ProjectFile.Cell(frameId, layerId)`, gọi `ProjectRepository.saveCells`; `Success` thành `SAVED`, `NO_SPACE` thành `NO_SPACE`, `WRITE_FAILED` thành `FAILED`, `NOT_FOUND` và `UNREADABLE` thành `GONE`. Bắt thêm `IOException` (phòng lớp dưới ném), log `warn` `"Cells not saved: <tên lớp>"`, trả `FAILED`.
- `suspend fun updateThumbnail(id: ProjectId)`: `ProjectThumbnails.update(id)` (không bao giờ ném). Không gọi `refresh()`: `saveCells` đã đổi `updatedAtMillis` và phát lại danh sách; thẻ ở danh sách hỏi ảnh theo khóa `(id, updatedAtMillis)` chỉ khi màn danh sách hiện lại, lúc đó ảnh đã ghi xong (ảnh được ghi trước khi phát `Leave`).
- `enum class SaveOutcome { SAVED, NO_SPACE, FAILED, GONE }` khai báo trong `EditorRepository.kt`.
- `DefaultEditorRepository` nhận thêm `ProjectRepository` và `ProjectThumbnails` (binding Hilt có sẵn ở `ProjectRepositoryModule`, `RenderModule` của `:core:project`). Lớp vẫn không gọi `ProjectStore.write`, `writeFile`, `deleteFile`, `delete`. KDoc của interface và lớp sửa câu "never writes" thành "writes only through `ProjectRepository.saveCells`".

**Chụp ô** (`…/editor/drawing/FrameContent.kt`), nguyên văn:

```kotlin
    /**
     * Copies of the images of the layers drawn on ([LayerCell.edited]), and clears their marks: a stroke drawn after
     * this goes into the next copy, never into one being packed. On the main thread, as [commit]. The copies cannot be
     * changed; whoever packs them recycles them. A copy that cannot be made ([Bitmap.copy] gives null when memory is
     * short, 8 MB a cell at 1080p) is left out and its cell stays marked, so the next save tries again.
     */
    fun takeEdited(copy: (Bitmap) -> Bitmap? = copyImage): Map<LayerId, Bitmap> {
        val taken = mutableMapOf<LayerId, Bitmap>()
        for (cell in layers) {
            val image = cell.bitmap
            if (!cell.edited || image == null) continue
            taken[cell.layerId] = copy(image) ?: continue
            cell.edited = false
        }
        return taken
    }

    companion object {
        /** How [takeEdited] copies a cell unless told otherwise: an image that cannot be changed, null without memory. */
        val copyForSaving: (Bitmap) -> Bitmap? = { it.copy(Bitmap.Config.ARGB_8888, false) }
    }
```

`FrameContent` thêm tham số cuối `private val copyImage: (Bitmap) -> Bitmap? = copyForSaving` (có mặc định, nơi dựng hiện có không đổi); KDoc của lớp nói nó chép ô để lưu và test thay bằng hàm hỏng. Tham số `copy` của `takeEdited` và `copyImage` chỉ để test thay `Bitmap.copy` bằng một hàm trả `null` (máy hết bộ nhớ); `sampleFrameContent` của `Fakes.kt` nhận `copyImage`, kho giả có cờ `copyFails`. Khi đó ảnh `null` không bao giờ vào bản đồ (nén nó trên `workScope` sẽ ném `NullPointerException` không ai bắt và app dừng), và dấu `edited` chỉ tắt khi chép được. KDoc của `LayerCell.edited`: "true once a stroke was drawn on it since the frame was read, or since its image was last taken for saving ([FrameContent.takeEdited])".

**Trạng thái** (`…/editor/EditorUiState.kt`): `Ready` thêm `saveStatus: SaveStatus = SaveStatus.SAVED`; `enum class SaveStatus { SAVED, UNSAVED, FAILED }`. `EditorEffect` thêm `data class SaveFailed(val outcome: SaveOutcome, val leaving: Boolean)`, `data object Leave`, `data class Export(val projectId: ProjectId)`.

**ViewModel** (`…/editor/EditorViewModel.kt`). Các phần dưới là nguyên văn đã chạy thử; phần còn lại của lớp (`open`, `onFrameClick`, `onToolClick`, `showFrame`, `logOpenOnce`, `markFirstStrokeOnce`) giữ như T-019. `onStroke` thêm `markUnsaved()` ở cuối. KDoc của lớp thay câu "Nothing is written into the project by this version..." bằng đoạn mô tả tự lưu; `AUTOSAVE_DELAY_MILLIS = 25_000L` trong `companion object`.

```kotlin
    /**
     * Packing and writing strokes not saved yet: on the main thread like [viewModelScope], but never cancelled, so
     * strokes being packed or written when the screen goes still reach the project.
     */
    private val workScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** PNG of the layers drawn on and not saved yet, by frame. A cell leaves once written. */
    private val editedCells = mutableMapOf<FrameId, Map<LayerId, ByteArray>>()

    private var timerJob: Job? = null
    private var saveJob: Job? = null

    /** The strongest trigger asked for while a round was running; that round then runs once more with it. */
    private var pendingTrigger: SaveTrigger? = null

    /** The latest round failed (not [projectGone]). */
    private var lastSaveFailed = false

    /** A failure was already reported since the latest write that worked: the retries of the timer stay quiet. */
    private var failureReported = false

    /** The project was deleted or became unreadable while open: nothing is written any more. */
    private var projectGone = false

    /** Cells were written since the thumbnail was last drawn. */
    private var thumbnailStale = false

    /** Back failed to save: the next Back leaves without saving. */
    private var leaveUnsavedArmed = false
    private var leaving = false
    private var exporting = false

    /** The app went to the background (or the activity is being built again): saves at once. */
    fun onBackground() {
        requestSave(SaveTrigger.BACKGROUND)
    }

    fun onBackClick() {
        // While Export waits for its write, Back does nothing: Leave would close the Export screen it opens.
        if (leaving || exporting) return
        if (state.value !is EditorUiState.Ready || projectGone || leaveUnsavedArmed) {
            effectChannel.trySend(EditorEffect.Leave)
            return
        }
        leaving = true
        viewModelScope.launch {
            requestSave(SaveTrigger.BACK).join()
            leaving = false
            if (lastSaveFailed) {
                leaveUnsavedArmed = true
            } else {
                logger.info(LOG_TAG, "Leave")
                effectChannel.trySend(EditorEffect.Leave)
            }
        }
    }

    fun onExportClick() {
        val current = state.value as? EditorUiState.Ready ?: return
        // Only the first of Back and Export waiting for the same write has its effect.
        if (exporting || leaving) return
        exporting = true
        viewModelScope.launch {
            requestSave(SaveTrigger.EXPORT).join()
            exporting = false
            if (!lastSaveFailed && !projectGone) effectChannel.trySend(EditorEffect.Export(current.project.id))
        }
    }

    /** The screen is gone for good, maybe without Back (the shell went elsewhere): what is left is written. */
    override fun onCleared() {
        requestSave(SaveTrigger.BACKGROUND)
    }

    private fun keepStrokes(frame: FrameContent?) {
        if (frame == null || frame.layers.none { it.edited }) return
        startPacking(frame.frameId) { repository.packEdited(frame) }
    }

    /** Packs on [workScope] and adds the PNG to [editedCells]; after the packing of [frameId] already running. */
    private fun startPacking(frameId: FrameId, pack: suspend () -> Map<LayerId, ByteArray>) {
        val before = packJobs[frameId]
        val job = workScope.launch {
            before?.join()
            val packed = pack()
            editedCells[frameId] = editedCells[frameId].orEmpty() + packed
        }
        packJobs[frameId] = job
        job.invokeOnCompletion { packJobs.remove(frameId, job) }
    }

    /** A stroke changed the open frame: the status line says so, and the timer starts unless it runs already. */
    private fun markUnsaved() {
        state.update {
            if (it is EditorUiState.Ready && it.saveStatus == SaveStatus.SAVED) {
                it.copy(saveStatus = SaveStatus.UNSAVED)
            } else {
                it
            }
        }
        armTimer()
    }

    private fun armTimer() {
        if (projectGone || timerJob?.isActive == true) return
        timerJob = viewModelScope.launch {
            delay(AUTOSAVE_DELAY_MILLIS)
            timerJob = null
            requestSave(SaveTrigger.TIMER)
        }
    }

    /**
     * The only way to a write. While a round runs, no second one starts: the running one runs once more, with the
     * strongest trigger asked for meanwhile, and its job is returned, so whoever joins it waits for that last round.
     */
    private fun requestSave(trigger: SaveTrigger): Job {
        saveJob?.takeIf { it.isActive }?.let { running ->
            pendingTrigger = maxOf(pendingTrigger ?: trigger, trigger)
            return running
        }
        val job = workScope.launch {
            var next: SaveTrigger? = trigger
            while (next != null) {
                saveRound(next)
                next = pendingTrigger
                pendingTrigger = null
            }
        }
        saveJob = job
        return job
    }

    /**
     * One round: takes the strokes of the open frame, waits for every packing, writes every cell not saved yet, then
     * the thumbnail when leaving or going to the background. On the main thread between suspensions.
     */
    private suspend fun saveRound(trigger: SaveTrigger) {
        timerJob?.cancel()
        timerJob = null
        val current = state.value as? EditorUiState.Ready ?: return
        if (projectGone) return
        current.frame?.let { frame ->
            val images = frame.takeEdited()
            if (images.isNotEmpty()) startPacking(frame.frameId) { repository.pack(images) }
            // A cell that could not be copied (no memory) is still marked: the timer tries it again.
            if (frame.layers.any { it.edited }) armTimer()
        }
        packJobs.values.toList().joinAll()
        val cells = editedCells.toMap()
        if (cells.isNotEmpty()) {
            val outcome = repository.saveCells(current.project.id, cells)
            onSaveOutcome(outcome, cells, trigger)
        }
        updateSaveStatus()
        if (thumbnailStale && !lastSaveFailed && !projectGone && trigger.drawsThumbnail) {
            thumbnailStale = false
            repository.updateThumbnail(current.project.id)
        }
    }

    private fun onSaveOutcome(
        outcome: SaveOutcome,
        cells: Map<FrameId, Map<LayerId, ByteArray>>,
        trigger: SaveTrigger,
    ) {
        when (outcome) {
            SaveOutcome.SAVED -> {
                // Only the PNG written leave: a cell packed again meanwhile holds newer strokes.
                cells.forEach { (frameId, written) ->
                    val left = editedCells[frameId].orEmpty().filter { (layerId, bytes) -> written[layerId] !== bytes }
                    if (left.isEmpty()) editedCells.remove(frameId) else editedCells[frameId] = left
                }
                lastSaveFailed = false
                failureReported = false
                leaveUnsavedArmed = false
                thumbnailStale = true
                logger.info(LOG_TAG, "Save: ok cells=${cells.values.sumOf { it.size }} trigger=${trigger.name}")
            }
            SaveOutcome.NO_SPACE, SaveOutcome.FAILED -> {
                lastSaveFailed = true
                logger.warn(LOG_TAG, "Save: ${outcome.name} trigger=${trigger.name}")
                if (trigger.reportsEveryFailure || !failureReported) {
                    failureReported = true
                    effectChannel.trySend(EditorEffect.SaveFailed(outcome, leaving = trigger == SaveTrigger.BACK))
                }
                armTimer()
            }
            SaveOutcome.GONE -> {
                projectGone = true
                logger.warn(LOG_TAG, "Save: GONE trigger=${trigger.name}")
                effectChannel.trySend(EditorEffect.SaveFailed(outcome, leaving = trigger == SaveTrigger.BACK))
            }
        }
    }

    private fun updateSaveStatus() {
        val frame = (state.value as? EditorUiState.Ready)?.frame
        val unsaved = editedCells.isNotEmpty() || packJobs.isNotEmpty() || frame?.layers?.any { it.edited } == true
        val status = when {
            projectGone || lastSaveFailed -> SaveStatus.FAILED
            unsaved -> SaveStatus.UNSAVED
            else -> SaveStatus.SAVED
        }
        state.update { if (it is EditorUiState.Ready) it.copy(saveStatus = status) else it }
    }

    /** Why a round runs, weakest first: a round asked for twice runs with the stronger one. */
    private enum class SaveTrigger(val drawsThumbnail: Boolean, val reportsEveryFailure: Boolean) {
        TIMER(drawsThumbnail = false, reportsEveryFailure = false),
        BACKGROUND(drawsThumbnail = true, reportsEveryFailure = false),
        EXPORT(drawsThumbnail = false, reportsEveryFailure = true),
        BACK(drawsThumbnail = true, reportsEveryFailure = true),
    }
```

Ghi chú về thứ tự và luồng:

- Hạn 25 giây tính từ nét chưa lưu đầu tiên sau lần chụp ô gần nhất: vòng ghi hủy đồng hồ ở đầu vòng, nét tới trong lúc ghi đặt đồng hồ mới từ lúc nét đó.
- Lỗi ghi đặt đồng hồ thử lại (nếu chưa có). Thông báo lỗi chỉ phát ở lần lỗi đầu sau một lần ghi được, hoặc khi trigger là `BACK`, `EXPORT`.
- `GONE`: không ghi nữa, không đặt đồng hồ; quay lại rời ngay.
- Quay lại và Export chờ cùng một lần ghi thì chỉ yêu cầu đến trước có hiệu ứng: bấm Export rồi quay lại khi đang ghi thì chỉ mở màn Xuất (`Leave` phát sau sẽ gỡ màn vẽ cùng màn Xuất vừa mở); bấm quay lại rồi Export thì chỉ rời màn.
- Cờ `feature_editor_enabled` tắt khi màn đang mở: tự lưu vẫn chạy (cờ chỉ đọc lúc mở, như T-018).
- Khôi phục sau khi app tắt đột ngột không có code riêng: mở lại dự án đi qua `open()` và `loadFrame` của T-019, đọc ô từ kho.

**Màn hình** (`…/editor/EditorScreen.kt`), phần nối của `EditorRoute`, nguyên văn:

```kotlin
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onBackground() }
    BackHandler(enabled = uiState is EditorUiState.Ready) { viewModel.onBackClick() }
    // On the main thread: Leave and Export navigate from here, after a write that suspended.
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                EditorEffect.FrameFailed -> show(frameFailed)
                is EditorEffect.SaveFailed -> show(
                    when {
                        effect.outcome == SaveOutcome.GONE -> saveGone
                        effect.leaving -> saveLeaveAgain
                        effect.outcome == SaveOutcome.NO_SPACE -> saveNoSpace
                        else -> saveFailed
                    },
                )
                EditorEffect.Leave -> currentOnBack()
                is EditorEffect.Export -> currentOnExport(effect.projectId)
            }
        }
    }
```

- `EditorScreen(...)` nhận `onBack = viewModel::onBackClick` và `onExport = viewModel::onExportClick`; chữ ký của `EditorScreen`, `EditorRoute` và `editorScreen(...)` không đổi, nên `app/` không sửa.
- Bốn chuỗi thông báo lấy bằng `rememberUpdatedState(stringResource(...))` như `frameFailed`; `currentOnBack`, `currentOnExport` bằng `rememberUpdatedState`.
- Dòng phụ của `EditorTopBar` chọn chuỗi theo `saveStatus`: `SAVED` `editor_status_saved`, `UNSAVED` `editor_status_unsaved`, `FAILED` `editor_status_failed`; bỏ chú thích "Nothing is written by this version". KDoc của `EditorRoute` mô tả quay lại, Export và ra nền.
- Chuỗi mới (`res/values/strings.xml`, bản dịch cùng tên ở `values-vi/`): `editor_status_unsaved` "Frame %1$d / %2$d" ("Khung %1$d / %2$d"), `editor_status_failed` "Frame %1$d / %2$d · unsaved" ("Khung %1$d / %2$d · chưa lưu"), `editor_save_failed` "Couldn't save your drawing. Trying again soon." ("Chưa lưu được bản vẽ. App sẽ thử lại."), `editor_save_no_space` "Storage is full. Free up space to save your drawing." ("Bộ nhớ máy đã đầy. Hãy giải phóng bộ nhớ để lưu bản vẽ."), `editor_save_leave_again` "Couldn't save. Press back again to leave without saving." ("Chưa lưu được. Bấm quay lại lần nữa để rời mà không lưu."), `editor_save_gone` "This project no longer exists." ("Dự án này không còn nữa."). Hai con số của dòng phụ là khung đang chọn và tổng số khung, như chuỗi có sẵn; không chuỗi nào đi với phần trăm.

**Điều plan không làm:** hình trong khung nhỏ của dòng thời gian (T-059); lưu thứ khác ngoài ô ảnh (khung, layer, âm thanh, onion skin do ticket của chúng ghi); quảng cáo khi rời màn (T-040); hiệu ứng thu theo vòng đời (câu hỏi ở mục 8, phần lựa chọn của AI).

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/ProjectRepository.kt` | Thêm `saveCells` và KDoc; KDoc của `NO_SPACE`, `WRITE_FAILED` |
| Sửa | `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt` | Cài `saveCells` trong khóa dự án; KDoc của lớp |
| Sửa | `core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt` | Chín test `saveCells_*` của mục 4; import `LayerId` |
| Sửa | `core/project/src/test/kotlin/com/vgl/draw/animation/core/project/backup/BackupTestDoubles.kt` | `RefreshCountingRepository` thêm `saveCells` = `error("not used")` |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/data/DefaultProjectsRepositoryTest.kt` | `RecordingProjectRepository` thêm `saveCells`, như trên |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/data/DefaultNewProjectRepositoryTest.kt` | `CreatingProjectRepository` thêm `saveCells`, import `ProjectFile` |
| Sửa | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/DefaultSettingsBackupRepositoryTest.kt` | `ListProjectRepository` thêm `saveCells`, import `ProjectFile` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `pack`, `saveCells`, `updateThumbnail`, `SaveOutcome`; KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài ba hàm, hàm `encode`; nhận `ProjectRepository`, `ProjectThumbnails`; KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | `takeEdited(copy)`, tham số `copyImage`, `companion object` có `copyForSaving`; KDoc của lớp và của `LayerCell.edited` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `SaveStatus`, `Ready.saveStatus`, ba hiệu ứng mới |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Tự lưu theo mục 3.1; `keepStrokes` qua `startPacking`; KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | `LifecycleEventEffect`, `BackHandler`, hiệu ứng mới, dòng phụ theo `saveStatus` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | Sáu chuỗi mới của mục 3.1 |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Bản dịch của sáu chuỗi |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | Kho giả: `pack`, `saveCells` (`saves`, `stored`, `outcomes`, `holdSave`, `releaseSave(keepHolding)` với lần chờ hủy được: người gọi bị hủy thì không lưu gì, lần chờ bị hủy thì rời hàng chờ trong `finally`, để `releaseSave()` sau đó không nhả nhầm, `maxActiveSaves`, `calls`), `updateThumbnail` (`thumbnailUpdates`), cờ `copyFails`; `sampleFrameContent` nhận `copyImage`; `pack` cũng chờ `holdPack`; `readyState()` thêm `saveStatus`. Vào commit test của bước 3 |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorAutosaveTest.kt` | 39 unit test tự lưu của ViewModel với đồng hồ ảo (mục 4) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContentTest.kt` | Test `takeEdited_copiesAndClears`, `takeEdited_copyFails_keepsMark` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Năm test mới; kho dự án giả `MemoryProjects`, `CountingThumbnails`; phần dựng truyền hai tham số mới; KDoc của lớp test |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Bảy test vòng đời, quay lại, Export của mục 4; `onBack`, `onExport` của phần dựng ghi thêm số lần ghi; `navController` và đích `ElsewhereDestination` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Ba test dòng phụ; import `assertTextEquals` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Test `drawingNotSaved_light`; `Screen` thêm tham số `saveStatus` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_drawing-not-saved_light.png` | Ảnh chuẩn mới: dòng phụ "Frame 12 / 48 · unsaved" |
| Sửa | `app/src/deviceScenarios/T-011-tao-du-an.txt` | Các bước của mục 4 và nối `criterion`; `timeout: 180` giữ nguyên (ước lượng ở mục 4) |

`EditorViewModelTest.kt` không sửa: nó dựng ViewModel trực tiếp, không bao giờ xóa, và kho giả mới vẫn giữ mọi thuộc tính cũ. Năm ảnh chuẩn có sẵn của `feature/editor/src/test/screenshots/` không đổi (trạng thái `SAVED`, chữ dòng phụ giữ nguyên; lần chạy thử ghi lại cả module và không ảnh nào đổi). Nơi đọc tag `editor_status`: chỉ `EditorScreenTest`. Nơi đọc tệp kịch bản: `scripts/device-scenario.py`; `pr-check` và `main-guard` chạy khi tệp đổi.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không thêm. `feature_editor_enabled` dùng như T-018.
- Quảng cáo: Không chạm.
- Sự kiện phân tích: Không chạm.
- Dữ liệu trên máy: ghi tệp ô `cells/<frameId>/<layerId>.png`, `project.json` (chỉ đổi `updatedAtMillis`) và `thumbnail.png` trong thư mục dự án, đúng bảng dữ liệu của spec mục 6. Không thêm khóa DataStore, không đổi `formatVersion`, không chuyển đổi dữ liệu.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. Tệp nằm trong bộ nhớ riêng của app qua `ProjectStore`; `LifecycleEventEffect`, `BackHandler`, `Bitmap.copy`, `Bitmap.compress` không cần quyền ở mọi phiên bản từ 26 tới 36.
- **Thư viện và SDK:** Không thêm. `LifecycleEventEffect` thuộc `androidx.lifecycle:lifecycle-runtime-compose` (`androidx-lifecycle-runtime-compose` trong `gradle/libs.versions.toml`), `BackHandler` thuộc `activity-compose`, `ViewModelProvider.create`, `viewModelFactory` thuộc `lifecycle-viewmodel`: đều đã có trên classpath biên dịch của `:feature:editor` qua plugin `template.android.feature` (lần chạy thử biên dịch với cả ba). `:core:project` đã là phụ thuộc của `:feature:editor`.

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** `LifecycleEventEffect(ON_STOP)` trong đích của `NavHost` trên máy thật (Robolectric đã chạy được, mục 4.1).
- **Điều kiện chuyển:** `EditorRouteTest.background_savesStroke` hay `backgroundTwice_noStroke_savesOnce` thất bại sau 2 lần sửa vì hàm của hiệu ứng không được gọi hay bị gọi hai lần cho một lần ra nền.
- **Cách làm thay:** `DisposableEffect(lifecycleOwner)` gắn một `LifecycleEventObserver` vào `LocalLifecycleOwner.current.lifecycle` và gọi `viewModel.onBackground()` ở `ON_STOP`, như `core/ads/.../AnchoredAds.kt` làm với `ON_DESTROY`. Chỉ sửa `EditorScreen.kt` (dự phòng), đã có trong mục 3.2. Tiêu chí và test ở mục 4 giữ nguyên.

### 3.5. Hành vi đã có bị đổi

Từ `python3 scripts/existing-tests.py docs/features/editor/plans/T-020-tu-luu-khoi-phuc.md` (số liệu ở mục 4.1). Đã đọc các test của `:feature:editor` và `:core:project` trong nhóm "Cần xem trước" và "Nên xem"; các test của module khác khớp vì từ chung (`save`, `delete`, `refresh`, `open`) và plan không đổi hàm chúng kiểm.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Màn vẽ không bao giờ ghi vào dự án | Màn vẽ ghi ô qua `ProjectRepository.saveCells`; vẫn không gọi hàm ghi nào của `ProjectStore` | `DefaultEditorRepositoryTest.open_onlyReadable` và kho giả `ReadOnlyStore` (lỗi ở mọi hàm ghi) | Giữ câu khẳng định và kho giả: mọi test của lớp, kể cả test mới, chạy trên `ReadOnlyStore`, nên một lời gọi ghi thẳng vào kho vẫn làm test đỏ. Chỉ đổi phần dựng: `DefaultEditorRepository(store, projects, thumbnails, settings, logger)` |
| `packEdited` không tắt dấu `edited` | Vẫn vậy; chỉ `takeEdited` (khi lưu) tắt dấu | `DefaultEditorRepositoryTest.packThenLoad_roundTrips` ("Packing leaves the mark") | Giữ nguyên |
| Bấm quay lại gọi `onBack` ngay; nút back của máy do `NavHost` xử lý | Quay lại đi qua `onBackClick`: ghi xong rồi mới gọi `onBack`; không có gì chưa lưu thì gọi ngay | `EditorRouteTest.back_callsOnBack`; `EditorScreenTest` (nút `editor_back` gọi `onBack` của màn không trạng thái) | Giữ: chưa vẽ gì thì `backCalls` vẫn từ 0 lên 1; `EditorScreen` vẫn gọi `onBack`. Test mới phủ trường hợp có nét |
| "Export" gọi `onExport(project.id)` ngay | Ghi xong rồi mới gọi | `EditorRouteTest.export_opensThisProject`, `EditorScreenTest.export_callsOnExport` | Giữ: chưa vẽ gì thì `exported == [SAMPLE_PROJECT_ID]` sau `waitForIdle`; màn không trạng thái vẫn gọi `onExport` |
| Dòng phụ luôn là "Frame n / m · saved" | Theo `saveStatus`; `SAVED` cho đúng chữ cũ | `EditorScreenTest.allControls_present`, `largeText_statusNotCut`, `EditorRouteTest.recreate_keepsFrameAndTool`, năm ảnh chuẩn | Giữ: `readyState()` mặc định `SAVED`; các test route đó không vẽ nét |
| Xoay máy không ghi gì | Dựng lại activity đi qua `ON_STOP`, ghi một lần | `EditorRouteTest.recreate_keepsStrokeAndViewport_dropsUnfinished` | Giữ mọi câu khẳng định: nét đã xong vẫn còn (khung trong bộ nhớ giữ nguyên ảnh), nét dở vẫn bỏ |
| `editedCells` giữ mọi ô đã sửa tới khi rời màn; job nén của khung rời đi chạy trên `viewModelScope` | Ô đã ghi rời `editedCells`; job nén chạy trên `workScope` | `EditorViewModelTest.strokeThenTwoQuickFrames_keepsStroke`, `packingOneFrame_doesNotHoldAnother`, `layersEditedInTurn_allKept` | Giữ: các test đó không để 25 giây trôi qua trước câu khẳng định, nên chưa có lần ghi nào. Test mới `savedCells_leaveMemory_frameReadsStore` phủ trường hợp sau khi ghi |

## 4. Kiểm thử

Unit test của ViewModel chạy trong `runTest` với `MainDispatcherRule` có sẵn (`UnconfinedTestDispatcher`); thời gian đi bằng `advanceTimeBy` (chạy việc hẹn trước `now + n`, nên mốc 25 000 ms cần `advanceTimeBy(25_001)`). ViewModel của `EditorAutosaveTest` dựng qua `ViewModelProvider.create(ViewModelStore(), viewModelFactory { ... })`, để `viewModelStore.clear()` xóa nó như điều hướng làm. Lớp có `Bitmap` dùng `@GraphicsMode(GraphicsMode.Mode.NATIVE)`. Kho giả: `outcomes` là hàng kết quả của `saveCells` (hết thì `SAVED`); sau `holdSave()` mỗi `saveCells` chờ `releaseSave()` của nó; lần chờ đó hủy được (không `NonCancellable`; lần chờ bị hủy rời hàng chờ), nên một lần ghi chạy trên scope bị hủy thì không lưu gì và test kiểm "ghi xong sau khi xóa ViewModel" đỏ đúng lý do.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-16, tiêu chí 1: vẽ thì tự lưu (đường đồng hồ) | Unit test | `EditorAutosaveTest.stroke_savesAfter25Seconds`: một nét; `advanceTimeBy(24_999)`: `saves` rỗng; `advanceTimeBy(2)`: `saves.size == 1`, ô `(khung 1, layer 1)`, log `info` đúng một dòng "Save: ok cells=1 trigger=TIMER". `noStroke_neverSaves`: 120 giây không lời gọi; đối chứng: một nét rồi 25 001 ms cho một lần ghi. `strokesWithinWindow_oneSave`: nét ở giây 0, 10, 20; giây 25 có một lần ghi, giây 55 vẫn một. `strokeAfterSave_armsTimerAgain`: nét ở giây 30, lần ghi thứ hai đúng 25 giây sau |
| KB-16, tiêu chí 1: trạng thái lưu | Unit test | `EditorAutosaveTest.status_followsSave`: mở xong `SAVED`; sau nét `UNSAVED`; `holdSave()`, giây 25 vẫn `UNSAVED`; `releaseSave()` thì `SAVED` |
| KB-16, tiêu chí 1: dòng phụ trên màn | Compose UI test | `EditorScreenTest.statusLine_followsSaveStatus`: node `editor_status` có đúng "Frame 12 / 48 · saved", rồi "Frame 12 / 48", rồi "Frame 12 / 48 · unsaved" khi đổi `saveStatus`. `statusLine_longestText_notCut` (khung `en-w360dp-h640dp-xxhdpi`) và `statusLine_longestText_notCut_vi` (`vi-w360dp-h640dp-xxhdpi`): dự án 99 khung ở khung 99 với cả ba trạng thái, và 240 khung ở khung 240 với `SAVED`, `UNSAVED`: `TextLayoutResult` qua `GetTextLayoutResult` có `lineCount == 1` và `isLineEllipsized(0) == false` |
| KB-16, tiêu chí 2: ghi đủ, đọc lại được sau khi tiến trình mới mở (kho thật) | Unit test (`:core:project`, `FileProjectStore` trên thư mục tạm) | `DefaultProjectRepositoryTest.saveCells_writesCellsThenProject`: kết quả bằng `p.copy(updatedAtMillis = 500)`; một `FileProjectStore` mới trên cùng thư mục đọc đúng byte của ô và `project.json` bằng `p.copy(updatedAtMillis = 500)`. `saveCells_movesProjectFirst`: danh sách từ "B, A" thành "A, B". `saveCells_empty_writesNothing`: trả `Success(p)`, `project.json` không đổi, không có thư mục `cells`. `saveCells_missingProject_notFound_nothingWritten`: đối chứng lời gọi trước khi xóa trả `Success`; sau `delete` trả `Failure(NOT_FOUND)`, `ids()` rỗng, thư mục dự án không tồn tại. `saveCells_unreadableProject_unreadable`: `Failure(UNREADABLE)`, `project.json` giữ nguyên byte, không có thư mục `cells`. `saveCells_noSpace_keepsProjectJson`: `FailingProjectStore` ném "ENOSPC" ở tệp thứ hai, trả `Failure(NO_SPACE)`, `project.json` cũ, ô thứ hai không có, một log `warn` bắt đầu bằng "Cells not saved: NO_SPACE" không có mã dự án. `saveCells_projectWriteFails_writeFailed`: lỗi ở `project.json`, trả `Failure(WRITE_FAILED)`, ô đã ghi nguyên vẹn, `project.json` cũ |
| KB-16, tiêu chí 2: mở lại thấy nét | Unit test | `DefaultEditorRepositoryTest.savedCells_comeBackInNewRepository`: đối chứng trước khi lưu, kho màn vẽ mới đọc ô trống; `commit`, `takeEdited`, `pack`, `saveCells`; kho màn vẽ mới `loadFrame(project, 0, emptyMap())` có màu mực ở (200, 100), tệp trong kho đúng byte đã nén. `EditorAutosaveTest.newViewModelAfterSave_readsFromStore`: sau lần ghi ở giây 25, ViewModel mới với `SavedStateHandle` và `ViewModelStore` mới: `loadFrame(0)` nhận `edited` rỗng, `saveStatus == SAVED`, kho giả có ô. `loadFrame` của kho giả không đọc `stored`, nên test này chỉ kiểm ViewModel mới đọc từ kho chứ không từ bộ nhớ; hình hiện lại thật được kiểm ở `savedCells_comeBackInNewRepository`. `crashBeforeTimer_losesOnlyUnsaved`: nét A ghi ở giây 25, nét B ở giây 30, giây 40 kho giả chỉ có một lần ghi (mất 10 giây công) |
| KB-16, tiêu chí 2: mốc 25 giây ở mọi đường | Unit test | `requestSave` là đường duy nhất tới `repository.saveCells`. Mỗi đường một test: đồng hồ (`stroke_savesAfter25Seconds`); đổi khung giữa lúc chờ (`frameChangeDuringCountdown_savesBothFrames`: nét khung 1 ở giây 0, đổi khung giây 5, nét khung 2 giây 10; giây 25 một lần ghi chứa ô của cả hai khung); thử lại sau lỗi (`writeFails_retriesAfter25Seconds`: lần đầu `FAILED`, một `SaveFailed(FAILED, false)`, `saveStatus == FAILED`; giây 49,999 vẫn một lần; giây 50 lần hai cùng các ô, `SAVED`); ra nền (`background_savesAtOnce`); quay lại (`back_savesThenLeaves`); Export (`export_savesThenEffect`); xóa ViewModel (`cleared_savesWhatIsLeft`); nét trong lúc ghi (`strokeDuringSave_savedByNextRound`) |
| KB-16, tiêu chí 3: ra nền thì lưu ngay | Unit test | `EditorAutosaveTest.background_savesAtOnce`: nét giây 0, `onBackground()` giây 3: một lần ghi ngay, `calls == ["save", "thumbnail"]`; giây 63 vẫn một (đồng hồ đã hủy). `background_nothingUnsaved_noSave`: không nét thì không gọi kho; đối chứng: nét rồi ra nền một lần ghi, ra nền lần nữa không tăng, `thumbnailUpdates == 1` |
| KB-16, tiêu chí 3: ra nền rồi trở lại (vòng đời thật) | Compose UI test (Robolectric) | `EditorRouteTest.background_savesStroke`: vẽ một nét bằng `performTouchInput`; node có chữ "Frame 1 / 48", chưa ghi; `moveToState(CREATED)`: một lần ghi, `thumbnailUpdates == 1`; `moveToState(RESUMED)`: vẫn một, có chữ "Frame 1 / 48 · saved", điểm giữa nét vẫn màu mực. `backgroundTwice_noStroke_savesOnce`: ra nền và trở lại hai lần: một lần ghi |
| Dựng lại activity (xoay máy) | Compose UI test (Robolectric) | `EditorRouteTest.recreate_keepsStrokeAndViewport_dropsUnfinished` có sẵn giữ nguyên (mục 3.5) với lần ghi mới ở `ON_STOP` |
| Cờ tắt giữa chừng | Unit test | `EditorAutosaveTest.editorFlagOffWhileOpen_stillSaves`: mở xong tắt cờ editor, một nét, giây 25: một lần ghi |
| KB-16, tiêu chí 3: rời màn thì lưu xong trước | Unit test và Compose UI test | `EditorAutosaveTest.back_savesThenLeaves`: nét, `holdSave()`, `onBackClick()`: một lời gọi, chưa có hiệu ứng; `releaseSave()`: đúng `[Leave]`, `calls == ["save", "thumbnail"]`. `backAfterTimerSave_updatesThumbnailThenLeaves`: lần ghi giây 25 chưa vẽ ảnh; giây 40 quay lại: không thêm lần ghi, `thumbnailUpdates == 1`, `[Leave]`. `back_nothingUnsaved_leavesAtOnce`: không gọi kho, `[Leave]`. `back_notReady_leavesAtOnce` (trạng thái `Failed`). `backTwiceWhileSaving_leavesOnce`. `backDuringTimerSave_waitsForExtraRound_thenLeaves`: lần ghi của đồng hồ đang giữ, nét mới, quay lại, `releaseSave(keepHolding = true)`: chưa có hiệu ứng, lần ghi thứ hai đã gọi, `maxActiveSaves == 1`; `releaseSave()`: `[Leave]`, `thumbnailUpdates == 1`. `backDuringTimerSave_failure_isLeaving`: vòng thêm `FAILED`: đúng `[SaveFailed(FAILED, leaving = true)]`. `EditorRouteTest.systemBack_savesThenCallsOnBack`: nét, `onBackPressedDispatcher.onBackPressed()`: `backCalls == 1`, lúc gọi `onBack` kho đã có 1 lần ghi, `thumbnailUpdates == 1`. `topBarBack_savesThenCallsOnBack` qua `editor_back`. `navigatedAwayWithoutBack_savesStroke`: nét, `navigate(ElsewhereDestination) { popUpTo<EditorDestination> { inclusive = true } }`: một lần ghi, `backCalls == 0`. Test này có thể qua nhờ `ON_STOP` của đích bị gỡ chứ không nhờ `onCleared`; đường `onCleared` được kiểm riêng bằng `cleared_savesWhatIsLeft`, `clearedDuringSave_writeFinishes`, `clearedWhilePacking_strokesStillWritten`. `EditorAutosaveTest.exportThenBackWhileSaving_onlyExport`: nét, `holdSave()`, `onExportClick()`, `onBackClick()`, `releaseSave()`: đúng `[Export(SAMPLE_PROJECT_ID)]`, một lần ghi. `backThenExportWhileSaving_onlyLeave`: thứ tự ngược lại: đúng `[Leave]`, một lần ghi. Trước khi sửa, cả hai cho `[Export, Leave]` hay `[Leave, Export]` (đã chạy thử) |
| KB-16, tiêu chí 3: bấm Xuất thì lưu xong trước | Unit test và Compose UI test | `EditorAutosaveTest.export_savesThenEffect`: nét, `holdSave()`, `onExportClick()`: chưa có hiệu ứng; `releaseSave()`: `[Export(SAMPLE_PROJECT_ID)]`, một lần ghi, không vẽ ảnh thu nhỏ. `export_saveFails_noExportEffect`: `NO_SPACE` cho đúng `[SaveFailed(NO_SPACE, false)]`. `EditorRouteTest.export_savesThenOpensExport`: nét, chạm `editor_export`: `exported == [SAMPLE_PROJECT_ID]`, lúc đó kho có 1 lần ghi |
| KB-16, trường hợp đặc biệt: máy đầy thì báo, không dừng app, nét còn | Unit test và Compose UI test | `EditorAutosaveTest.noSpace_reportsAndKeepsStroke`: giây 25 `NO_SPACE`: `saveStatus == FAILED`, đúng `[SaveFailed(NO_SPACE, false)]`, `frame` vẫn là đối tượng cũ và (200, 200) vẫn màu mực, một log `warn` thẻ `Editor` đúng "Save: NO_SPACE trigger=TIMER", không chứa mã dự án. `retryFailsAgain_noSecondMessage`: giây 50 lỗi lần nữa, vẫn một thông báo. `failThenSucceedThenFail_reportsAgain`: hai thông báo. `DefaultEditorRepositoryTest.saveCells_failures_mapToOutcomes`: đối chứng `SAVED`; `NO_SPACE`, `WRITE_FAILED`, `NOT_FOUND`, `UNREADABLE` thành `NO_SPACE`, `FAILED`, `GONE`, `GONE`; kho dự án ném `IOException` thành `FAILED` và log "Cells not saved: IOException". `EditorRouteTest.saveFails_staysWithMessageAndStroke_secondBackLeaves`: `NO_SPACE`, nét, chạm `editor_back`: thông báo "Couldn't save. Press back again to leave without saving." hiện (cách dừng đồng hồ `assertMessageAfter` có sẵn), `backCalls == 0`, có chữ "Frame 1 / 48 · unsaved", nét còn; chạm lần nữa: `backCalls == 1`, vẫn một lần ghi |
| Quay lại khi không lưu được | Unit test | `EditorAutosaveTest.backWhenSaveFails_staysThenSecondBackLeaves`: lần một đúng `[SaveFailed(FAILED, true)]`, `FAILED`; lần hai `Leave`, không thêm lời gọi, không vẽ ảnh thu nhỏ. `backFails_thenSaveWorks_nextBackSavesAgain`: lần thử lại của đồng hồ được, nét mới, quay lại thì ghi lần ba rồi `Leave` |
| Dự án bị xóa khi đang mở | Unit test | `EditorAutosaveTest.projectGone_reportsAndStopsSaving`: `GONE`: đúng `[SaveFailed(GONE, false)]`, `FAILED`; nét mới, 120 giây, ra nền: vẫn một lời gọi; quay lại phát `Leave` ngay |
| Hai yêu cầu chồng nhau | Unit test | `EditorAutosaveTest.strokeDuringSave_savedByNextRound`: lần ghi giây 25 đang giữ, nét B giây 27, nhả giây 29: `UNSAVED`; giây 51,999 vẫn một lần; giây 52 lần hai, `SAVED`, `maxActiveSaves == 1`. `backgroundDuringTimerSave_oneExtraRoundAtMost`: ra nền hai lần giữa lần ghi: một lần ghi, một ảnh thu nhỏ. `frameLeftDuringSave_newStrokesKept`: ra nền (lần ghi giữ), nét mới cùng khung, sang khung 2 rồi về khung 1: `loadFrame(0)` nhận ô layer 1; nhả: còn `UNSAVED`; ra nền lần nữa ghi lần hai đúng ô đó, `SAVED`. `frameOpenedWhileSavePacks_waitsForPacking`: `holdPack()`, `holdSave()`, ra nền, sang khung 2 rồi về khung 1: `rendered == [0, 1]`; `releasePack()`: `[0, 1, 0]` và `edited` có layer 1. `savedCells_leaveMemory_frameReadsStore`: sau lần ghi, sang khung 2 rồi về: `edited` của `loadFrame(0)` rỗng. `cleared_savesWhatIsLeft`: nét, `viewModelStore.clear()`: một lần ghi, một ảnh thu nhỏ. `clearedDuringSave_writeFinishes`: lần ghi đang giữ, xóa ViewModel, nhả: ô có trong kho giả, một ảnh thu nhỏ. `clearedWhilePacking_strokesStillWritten`: khung rời đi đang nén (`holdPack`), xóa ViewModel, nhả: một lần ghi đúng ô đó |
| Chụp ô không lẫn nét đang vẽ | Unit test | `FrameContentTest.takeEdited_copiesAndClears`: đối chứng chưa vẽ thì rỗng; `commit` nét A, `takeEdited()` trả ảnh của layer trên, `isMutable == false`, dấu đã tắt, ảnh có mực của A; nét B sau đó có trong ô, không có trong bản chép; lần lấy sau có B; lần sau nữa rỗng. `takeEdited_copyFails_keepsMark`: `takeEdited(copy = { null })` trả bản đồ rỗng và ô vẫn `edited`; đối chứng: lần sau với `copy` mặc định trả ô đó và tắt dấu. `EditorAutosaveTest.copyFails_timerTriesAgain`: `copyFails = true`, một nét, giây 25: không lần ghi nào, `saveStatus == UNSAVED`; `copyFails = false`, thêm 25 000 ms: một lần ghi, `SAVED`. Trước khi thêm `armTimer()` vào `saveRound`, test này đỏ (không có lần ghi thứ hai vì đồng hồ không được đặt lại; đã chạy thử) |
| Kho màn vẽ ghi đúng ô | Unit test | `DefaultEditorRepositoryTest.saveCells_passesCellsToProjectRepository`: ba ô ở hai khung, hai layer thành đúng ba `ProjectFile.Cell` với đúng byte. `pack_encodesPngAndRecycles`: ảnh `isRecycled`, PNG giải mã có mực ở (200, 100), trong suốt ở (200, 110). `updateThumbnail_drawsIt`: `ProjectThumbnails.update` được gọi với đúng mã |
| Ảnh thu nhỏ sau khi rời màn (projects KB-2) | Unit test | `back_savesThenLeaves`, `backAfterTimerSave_updatesThumbnailThenLeaves` (trên). `timerSave_thumbnailOnBackgroundOnce`: lần ghi của đồng hồ chưa vẽ ảnh; ra nền: không thêm lần ghi, một ảnh; ra nền lần nữa: vẫn một |
| Hai yêu cầu chồng nhau ở kho dự án | Unit test (`:core:project`) | `DefaultProjectRepositoryTest.saveCells_concurrentWithRename_keepsBoth`: `saveCells` dừng ở `project.json`, `rename` cùng lúc: cả hai `Success`, tên "New", `updatedAtMillis == 500`, ô còn. `saveCells_concurrentWithDelete_projectStaysGone`: `delete` chờ lần ghi; sau đó `saveCells` trả `NOT_FOUND`, thư mục không còn |
| Giao diện trạng thái lỗi lưu | Screenshot test | `EditorScreenScreenshotTest.drawingNotSaved_light`, khung `en-w411dp-h891dp-xxhdpi`, `captureRoboImage("src/test/screenshots/EditorScreen_drawing-not-saved_light.png")`: `readyState(saveStatus = SaveStatus.FAILED)`, như `drawingNoAd_light` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreen_drawing-no-ad_small.png` có sẵn từ T-018, không đổi; chữ dài nhất của dòng phụ kiểm bằng `statusLine_longestText_notCut` và `_vi` |
| Đúng thiết kế | Screenshot test cùng tên với từng ảnh thiết kế | Ticket không vẽ ảnh thiết kế mới; `scripts/design-compare.sh editor` chạy lại, kết quả không đổi |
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
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `EditorScreenTest.statusLine_followsSaveStatus` (trên): `SAVED` cho đúng "Frame 12 / 48 · saved" của bảng chữ; hai dạng mới chưa có trong thiết kế (câu hỏi 2) |
| KB-16 trên emulator: chạm canvas, dòng phụ bỏ chữ "saved", "Export" lưu xong trước, mở lại dự án vẫn "saved" | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-011-tao-du-an.txt`) | Tổng cộng 10 bước mới và 2 bước có sẵn dời chỗ (`back`, `wait id=projects_screen 20` cuối tệp, nay đứng sau các bước mới; diff thêm 12 dòng gồm hai dòng chú thích `#`). Sau bước `tap idp=project_card_` và `wait id=editor_canvas 20` có sẵn (lần mở lại từ thẻ), trước `tap id=editor_export`: `expect text="Frame 1 / 1 · saved"`, `tap id=editor_canvas` (một chạm là một nét một điểm), `wait text="Frame 1 / 1" 10` (khớp đúng chữ, không khớp dạng có "· saved"). Bốn bước Export có sẵn giữ nguyên; sau `wait id=editor_canvas 20` của lần đóng màn Xuất: `expect text="Frame 1 / 1 · saved"` (nút "Export" đã lưu xong trước khi mở màn Xuất, nên không phải chờ đồng hồ 25 giây), `shot drawn`. Cuối tệp, sau `back` và `wait id=projects_screen 20` có sẵn: `shot list_after_draw`, `tap idp=project_card_`, `wait id=editor_canvas 20`, `expect text="Frame 1 / 1 · saved"`, `shot reopened`, `back`, `wait id=projects_screen 20`. `criterion` nối thêm câu của T-020. `timeout: 180` giữ nguyên: tệp chạy 101 giây ở báo cáo phiên RUN-20261204-01 (50 bước); phần thêm là 10 bước mới, trong đó hai lần chờ thường dưới 5 giây (`wait text` sau một chạm, `wait id=editor_canvas` khi mở thẻ, như các bước mở thẻ có sẵn) và không lần chờ nào đợi đồng hồ, nên ước khoảng 20 giây, tổng khoảng 120 giây; xấu nhất (mọi lần chờ thêm hết hạn: 10 + 20 + 20 giây) là khoảng 150 giây. Ngân sách `DEVICE_SCENARIOS_BUDGET` không đổi vì `timeout` không đổi. `scripts/device-scenario.py check app/src/deviceScenarios/T-011-tao-du-an.txt` đã qua trên nhánh thử. Chấm mực trên `reopened.png` và ảnh thu nhỏ trên `list_after_draw.png` do người xem ảnh |
| KB-16, tiêu chí 2 trên máy: tắt app đột ngột giữa lúc vẽ | Kiểm tra thủ công (máy thật: khác, trình chạy kịch bản chỉ dừng app bằng `fresh`, lệnh này xóa luôn dữ liệu, nên không viết được thành kịch bản; cần vẽ nét dài bằng ngón) | Bản staging: mở một dự án, vẽ vài nét, chờ dòng phụ về "saved", vẽ thêm một nét rồi trong 5 giây chạy `adb shell am force-stop <tên gói bản staging>`; mở lại app và dự án: các nét trước "saved" còn đủ, chỉ nét cuối có thể mất. Lặp lại: vẽ, chờ 30 giây không làm gì, `force-stop`, mở lại: không mất nét nào |
| KB-16, tiêu chí 3 trên máy: ra nền rồi hệ thống dừng app | Kiểm tra thủ công (máy thật: khác, cần vẽ bằng ngón rồi đọc log bản staging) | Vẽ một nét rồi bấm Home ngay; `adb logcat -v threadtime \| grep ' VGL\.'` có dòng `Save: ok cells=1 trigger=BACKGROUND` (dòng `info` của `onSaveOutcome`, ghi khi `saveCells` trả `SAVED`; Home đưa activity qua `ON_STOP`, khác hộp hỏi quyền). `adb shell am force-stop <tên gói>`, mở lại: nét còn. Đo thời gian từ lúc bấm quay lại tới lúc về danh sách ở dự án 1080p; quá 1 giây thì ghi phản hồi |
| Máy đầy trên máy thật | Kiểm tra thủ công (máy thật: khác, cần làm đầy bộ nhớ máy) | Làm đầy bộ nhớ (chép tệp lớn tới khi còn dưới 1 MB), vẽ: sau nhiều nhất 25 giây có thông báo bộ nhớ đầy, dòng phụ "unsaved", nét còn, app không đóng; xóa tệp lớn, chờ 25 giây: dòng phụ về "saved" |
| Ảnh chuẩn mới | Kiểm tra thủ công (người: xem ảnh chuẩn) | Mở `EditorScreen_drawing-not-saved_light.png`: dòng phụ "Frame 12 / 48 · unsaved" không bị cắt, phần còn lại như `EditorScreen_drawing-no-ad_light.png` |

**Đường tới lời gọi ghi:** `repository.saveCells` chỉ được gọi trong `saveRound`, chỉ chạy qua `requestSave`. Các đường tới `requestSave`: đồng hồ lần đầu, đồng hồ sau một lần ghi được, đồng hồ thử lại sau lỗi, `onBackground`, `onBackClick`, `onExportClick`, `onCleared`, vòng thêm vì `pendingTrigger`. Mỗi đường có test ở bảng trên. Cổng "dự án còn tồn tại" có thể đóng giữa chừng (dự án bị xóa khi đang mở): được kiểm ngay trước mỗi lần ghi, trong khóa dự án của `saveCells` (`saveCells_missingProject_notFound_nothingWritten`, `saveCells_concurrentWithDelete_projectStaysGone`), không chỉ lúc mở màn; sau `GONE`, ViewModel không gọi kho nữa (`projectGone_reportsAndStopsSaving`).

**Bước đối chứng sau code** (ghi vào nhật ký): đổi `workScope.launch` của `requestSave` thành `viewModelScope.launch` thì `cleared_savesWhatIsLeft`, `clearedDuringSave_writeFinishes` và `clearedWhilePacking_strokesStillWritten` đỏ (đã chạy thử: đúng ba test này đỏ, nhờ lần chờ hủy được của kho giả); bỏ nhánh `saveJob?.takeIf { it.isActive }` thì `strokeDuringSave_savedByNextRound` đỏ ở `maxActiveSaves`; đổi `25_000L` thành `35_000L` thì `stroke_savesAfter25Seconds` đỏ; bỏ `startPacking` trong `saveRound` (nén thẳng) thì `frameOpenedWhileSavePacks_waitsForPacking` đỏ. Đổi tạm bằng `perl -pi -e 's/\Q25_000L\E/35_000L/' feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` (các lần khác tương tự), `git diff --stat -- <tệp>` để chắc tệp đã đổi, chạy test, rồi `git checkout -- <tệp>`.

**Ngoại lệ viết test trước:** ảnh chuẩn `EditorScreen_drawing-not-saved_light.png` (ghi bằng `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có ảnh này); các bước thêm vào tệp kịch bản `T-011-tao-du-an.txt` (chạy ở `device-session` cuối phiên); sáu chuỗi mới và bản dịch; bốn lớp giả của module khác chỉ thêm hàm để biên dịch. Phần nối `EditorRoute` (hiệu ứng vòng đời, `BackHandler`, ba hiệu ứng mới) không phải ngoại lệ: `EditorRouteTest` kiểm từng phần.

### 4.1. Chạy thử

- **Đã chạy thử:** toàn bộ code của mục 3.1 và mọi test của mục 4 (trừ tệp kịch bản, chỉ chạy `check`), viết thật trong worktree riêng từ `origin/main` 48c377b, ngày 2026-12-05, không commit; diff giữ ở thư mục tạm của phiên lập plan để plan T-021 dựa vào.
- **Lệnh:** `scripts/check.sh`; trước đó `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun` (ghi ảnh chuẩn mới, không ảnh có sẵn nào đổi) và `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-011-tao-du-an.txt` (qua).
- **Kết quả:** `== Cổng chất lượng: QUA`, "Test JVM: 3578 test, 0 lỗi. Ảnh screenshot: 181" (nhánh chính cùng máy, cùng ngày: 3516 test, 180 ảnh; thêm 62 test: 9 ở `:core:project` từ 215 lên 224, 53 ở `:feature:editor` từ 84 lên 137; thêm 1 ảnh). Ba lần chạy đầu trên máy dev đỏ ở `:feature:lessons` (`LessonsViewModelTest.thumbnail_loadsOnce`, `thumbnail_failureTriedAgain`, mockk "Could not self-attach to current VM"), module plan không chạm: lần một trong sandbox của công cụ (nhánh chính chạy riêng module đó trong sandbox cũng đỏ như vậy), lần hai, ba ngoài sandbox khi nhiều bộ test Robolectric chạy song song; chạy riêng module thì qua, lần bốn (`check.sh` đủ, phần đã chạy lấy từ bộ đệm) qua. Lỗi này chưa có trong `docs/ops/failure-playbook.md`; phiên gặp lại thì chạy lại `check.sh` một lần, không sửa test
- Điều đã thấy khi chạy thử, đã sửa vào plan:
  - Bản nháp cũ dùng "saving…" và "not saved". Đo trên khung `w360dp-h640dp-xxhdpi` (cột tên dự án rộng 432 px): "Frame 240 / 240 · saving…" và "· not saved" bị cắt ba chấm, cả tiếng Việt. Số đo của bộ chữ chọn: 99 khung `FAILED` dài 410,7 px (tiếng Anh "· unsaved"), 416 px (tiếng Việt "· chưa lưu"); 240 khung `SAVED` 415,6 px và 420,9 px; dạng không chữ (`UNSAVED`) 285 px. Câu hỏi 2.
  - Lớp đích phụ của test (`ElsewhereDestination`) phải là `internal`: `private object` làm kotlinx.serialization ném `IllegalAccessException` khi `NavHost` dựng đồ thị.
  - `advanceTimeBy(n)` không chạy việc hẹn đúng `now + n`: mốc của test dùng `25_001`.
  - Kho giả cần `releaseSave(keepHolding = true)` để giữ cả lần ghi của vòng thêm.
  - `LifecycleEventEffect(ON_STOP)` trong đích `NavHost` gọi đúng một lần khi `moveToState(CREATED)`, không gọi thêm khi trở lại; gỡ đích bằng `navigate(...) { popUpTo(inclusive = true) }` cũng ghi đúng một lần. Phương án dự phòng ở mục 3.4 chưa cần thử.
  - Chưa chạy thử: ghi thật khi tiến trình bị hệ thống dừng, và thời gian ghi trên máy thật (mục 4, kiểm tay).
- **Chạy lại sau rà soát độc lập (2026-12-08),** trong worktree mới từ `origin/main` 48c377b cộng diff chạy thử, trong sandbox của công cụ: ba test viết trước mới đỏ đúng lý do trước khi sửa (`takeEdited_copyFails_keepsMark` không biên dịch vì chưa có tham số `copy`; `exportThenBackWhileSaving_onlyExport`, `backThenExportWhileSaving_onlyLeave` đỏ vì có cả hai hiệu ứng); kho giả đổi sang chờ hủy được mà 137 test cũ của module vẫn qua. Sau khi sửa: `./gradlew :feature:editor:ktlintCheck :feature:editor:testDebugUnitTest` qua, 140 test, 0 lỗi (`:feature:editor` từ 84 lên 140, tổng plan thêm 65 test). Đối chứng `workScope` thành `viewModelScope` trong `requestSave`: đúng ba test `cleared*` đỏ. `device-scenario.py check` qua với tệp T-011 đã rút gọn. Vòng rà soát thứ hai (cùng ngày): kho giả bỏ lần chờ bị hủy khỏi hàng chờ; `saveRound` đặt lại đồng hồ khi còn ô chưa chép được, với test viết trước `copyFails_timerTriesAgain` đỏ trước khi sửa (không có lần ghi thứ hai) rồi qua; `./gradlew :feature:editor:ktlintCheck :feature:editor:testDebugUnitTest` qua, 141 test, 0 lỗi (tổng plan thêm 66 test). Không chạy lại `check.sh` đủ: lần sửa chỉ chạm `FrameContent.kt`, `EditorViewModel.kt` và test của `:feature:editor`, không chạm module khác.
- **Test có sẵn (`scripts/existing-tests.py`, 2026-12-05):** 784 test dùng tên hay tag của tám file Kotlin ngoài test mà plan sửa; "Cần xem trước" 74, "Nên xem" 504. Phần lớn khớp vì từ chung (`frame`, `open`, `save`, `delete`, `refresh`) ở module khác mà plan không chạm (`:core:ads`, `:feature:projects`, `:feature:settings`). Đã đọc các test của `:feature:editor` và `:core:project` trong hai nhóm: các test đo vị trí của `EditorScreenTest` (`canvasRatio_kept`, `dark_titleUsesOnSurface`, `everyControl_reachable`, `currentFrame_visible`, `small_exportIsIconWithLabel`, `exportOff_noButton`, `failed_showsMessageAndRetry`), `EditorScreenScreenshotTest` (giữ, chỉ thêm tham số mặc định cho `Screen`), `DefaultEditorRepositoryTest.loadFrame_*` (giữ, chỉ đổi phần dựng), `FrameContentTest.*` (giữ), mọi test của `EditorViewModelTest` (giữ, mục 3.5), 26 test của `DefaultProjectRepositoryTest` về `save`, `rename`, `duplicate`, `delete`, `refresh` (giữ, plan không đổi các hàm đó; mục 7). Lần chạy thử xác nhận mọi test đó vẫn qua

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** điểm 7, module core dùng chung: thêm hàm `saveCells` vào interface `ProjectRepository` của `:core:project` và cài nó. Đã xét các điểm khác: điểm 9 không chạm (không thêm khóa DataStore, không đổi `formatVersion`, không chuyển đổi dữ liệu cũ; tệp ô dùng đúng đường dẫn đã định từ T-001); điểm 4 không chạm (không sự kiện, không dữ liệu rời máy); điểm 2, 3 không chạm (mục 3.3).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | Hai module code (`:core:project`, `:feature:editor`) và lớp giả trong test của `:feature:projects`, `:feature:settings`; đổi interface công khai `ProjectRepository`, `EditorRepository`, `EditorUiState.Ready`, `EditorEffect` |
| B. Độ rõ của yêu cầu | 2 | Spec đã xác nhận, nhưng còn câu hỏi ảnh hưởng cách làm: chạm `:core:project` hay tách plan (câu 1), chữ của dòng phụ ngoài thiết kế (câu 2), rời màn khi không lưu được (câu 3), mốc 25 hay 30 giây (câu 4) |
| C. Khả năng kiểm chứng tự động | 3 | Vòng đời app và thời gian: tắt app đột ngột, ra nền rồi bị hệ thống dừng, máy đầy chỉ kiểm trọn trên máy thật; test tự động phủ logic bằng đồng hồ ảo và Robolectric. Ticket cũng nêu tiêu chí C |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt`, `EditorScreen.kt`, `EditorUiState.kt`, `EditorRepository.kt`, `Fakes.kt` mà T-021 (cùng đợt) cũng sửa; interface `ProjectRepository` mà `:feature:projects`, `:feature:settings` dùng chỉ được thêm hàm, hành vi cũ giữ; nút Export của T-042 giữ cùng callback, chỉ chờ ghi xong |
| E. Độ mới của kỹ thuật | 2 | Lần đầu dự án ghi dữ liệu theo vòng đời (`LifecycleEventEffect`), theo đồng hồ trong ViewModel, và giữ một scope không hủy để ghi xong sau `onCleared`; kỹ thuật phổ biến của Android, đã chạy thử (mục 4.1) |
| **Tổng** | 12 | **Mức: Cao** |

Mức Cao vì chạm điểm chặn 7 và tổng 12; cần duyệt chéo. Ticket chấm sơ bộ Trung bình; plan không hạ điểm vì đây là nơi đầu tiên ghi dữ liệu người dùng từ màn vẽ, lỗi ở đây là mất bản vẽ.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: interface `ProjectRepository` và `DefaultProjectRepository` của `:core:project` (thêm một hàm; `save`, `rename`, `duplicate`, `delete` không đổi). `:core:project` là module riêng của app (`docs/ops/to-app.md`), không cần đề xuất `from-app`. Bốn lớp giả cài `ProjectRepository` trong test của ba module được thêm hàm.
- **T-021 (hoàn tác, làm lại; plan nháp cùng PR của đợt này) chạy ngay sau T-020 trong cùng phiên và sửa cùng file:** theo mục 3.2 của plan T-021, hai plan cùng sửa `EditorViewModel.kt`, `EditorUiState.kt`, `EditorScreen.kt`, `EditorRepository.kt`, `DefaultEditorRepository.kt`, `strings.xml` (cả `values-vi`), `Fakes.kt`, `DefaultEditorRepositoryTest.kt`, `EditorRouteTest.kt`, `EditorScreenTest.kt`, `EditorScreenScreenshotTest.kt`; T-021 còn tạo `UndoHistory.kt`, `EditorStep.kt`, `StrokeStep.kt`, `CellPatch.kt`, `EditorUndoTest.kt`, `UndoHistoryTest.kt`, `StrokeStepTest.kt` và ảnh chuẩn `EditorScreen_drawing-nothing-to-undo_light.png`, không sửa `EditorViewModelTest.kt`. Điểm nối cho T-021, ghi sẵn để plan T-021 viết lại theo:
  - Sau khi áp một bước hoàn tác hay làm lại vào ô của khung đang mở, T-021 đặt `LayerCell.edited = true` (như plan nháp T-021 đã định) rồi gọi `markUnsaved()` của T-020, cùng chỗ tăng `revision`. Vòng ghi kế tiếp chụp ô đó qua `takeEdited()`.
  - Bước hoàn tác chuyển sang khung khác thì đi qua `onFrameClick` hay cùng đường `keepStrokes` (nay là `startPacking` trên `workScope`), không nén thẳng.
  - `takeEdited()` tắt dấu `edited`; T-021 không được dựa vào dấu đó để biết "ô đã đổi từ lúc mở".
  - Kho giả `FakeEditorRepository` của T-020 thêm `pack`, `saveCells`, `updateThumbnail`; T-021 thêm `packPatch`, `unpackPatch`, tên không trùng.
  - Diff chạy thử của T-020 (gồm các sửa sau rà soát) được giữ để plan T-021 dựa vào (mục 4.1).
- T-040 (quảng cáo rời màn) chèn sau hiệu ứng `Leave`; T-039 (bài học) rời về màn Bài học qua cùng `onBack`. Ticket nào cho màn vẽ rời đi không qua `onBackClick` (ví dụ T-039 đóng bài khi xong bước) thì phần chưa lưu chỉ còn lần ghi của `ON_STOP` hay `onCleared`; lần ghi đó lỗi thì nét mất mà không có thông báo nào, vì màn đã đi. Ticket đó nên gọi `onBackClick` (hay chờ cùng `requestSave`) trước khi rời. T-030 (thêm, xóa khung) cần `save(project)` có kiểm dự án còn tồn tại và xóa tệp ô của khung bị xóa. T-022, T-027, T-029 sửa `EditorViewModel.kt`, `EditorScreen.kt`.
- Đề xuất thứ tự chạy: T-020 trước T-021 (cùng phiên), trước T-022, T-030, T-040. Không chạy cùng phiên với plan khác sửa `ProjectRepository.kt`. Không phát bản production nào trước khi T-020 merge (plan T-019, câu hỏi 1).

## 7. Điều kiện dừng riêng

- Phải đổi `formatVersion`, `ProjectFormat`, `ProjectStore` hay `FileProjectStore` để tiêu chí đạt thì dừng: plan được chấm là không đổi định dạng và không chuyển đổi dữ liệu.
- Phải đổi hành vi của `save`, `rename`, `duplicate`, `delete`, hay một test có sẵn của `DefaultProjectRepositoryTest` đỏ thì dừng: feature khác đang dựa vào các hàm đó.
- Một đường thứ hai tới `repository.saveCells` ngoài `saveRound` thì dừng.
- Phải giữ một khóa của việc lưu trong lúc mở khung khác (đổi khung chờ cả lần ghi tệp) thì dừng: plan T-019, mục 6.
- Một ảnh chuẩn có sẵn của `feature/editor` lệch thì dừng (quy tắc chung), không ghi lại.

## 8. Câu hỏi cho người duyệt

**Cần người quyết:**

1. **Chạm `:core:project` trong cùng plan.** Ghi ô cần một hàm mới của kho dự án (`saveCells`) có kiểm dự án còn tồn tại trong khóa dự án; không làm được trong `:feature:editor` mà không ghi thẳng vào `ProjectStore` (bỏ qua khóa và lần kiểm, trái plan T-018, mục 6). Đề xuất: giữ một plan, vì phần core chỉ 2 tệp code, đã chạy thử cùng phần màn vẽ, và tách ra thì thêm một lượt chờ duyệt trong lúc staging vẫn mất tranh khi rời màn. Phương án khác: tách thành plan riêng cho `saveCells`, bốn lớp giả và chín test (7 tệp đầu của mục 3.2), chạy trước.
2. **Chữ của dòng phụ ngoài thiết kế.** Thiết kế chỉ có "Frame 12 / 48 · saved". Đề xuất (đã đo, mục 4.1): chưa lưu thì "Frame 12 / 48" (bỏ chữ "saved", không bao giờ dài hơn dạng "saved"); lỗi lưu thì "Frame 12 / 48 · unsaved" ("Khung 12 / 48 · chưa lưu"); cùng kiểu chữ và màu. Không dùng "saving…" vì dòng đó sẽ hiện tới 25 giây trong khi chưa có gì đang ghi, và cùng "not saved" bị cắt ở màn 360 dp khi dự án có 3 chữ số khung. Giới hạn: dự án từ 100 khung trở lên, dạng lỗi lưu có thể mất đuôi ở màn 360 dp. Người viết nội dung xem lại sáu chuỗi mới của mục 3.1.
3. **Quay lại khi không lưu được.** Spec chỉ nói báo và giữ nét trên màn. Đề xuất: lần bấm đầu ở lại màn vẽ và báo "Couldn't save. Press back again to leave without saving."; lần bấm sau rời màn, bỏ phần chưa lưu. Phương án khác: hộp thoại hỏi (cần thiết kế), hoặc không cho rời tới khi lưu được (người dùng kẹt khi máy đầy). "Export" khi không lưu được: không mở màn Xuất, chỉ báo.
4. **25 giây hay đúng 30 giây.** Spec: mất tối đa 30 giây công; màn Cài đặt ghi "Every 30 s". Đề xuất: lần ghi bắt đầu 25 giây sau nét chưa lưu đầu tiên, để việc nén và ghi xong trong 30 giây; không vẽ thì không ghi. Phương án khác: đúng 30 giây, khớp chữ ở Cài đặt nhưng có thể mất hơn 30 giây một chút khi app tắt đúng lúc đang ghi. Hằng số trong code, không qua Remote Config.

**Lựa chọn của AI, để biết, không cần trả lời:**

- Quay lại bị bỏ qua khi Export đang chờ lần ghi của nó; lần ghi đó lỗi thì lần bấm quay lại ấy mất, người dùng bấm lại.

- Ảnh thu nhỏ của dự án vẽ lại sau lần ghi khi quay lại, khi ra nền và khi màn bị gỡ; lần ghi của đồng hồ và của Export không vẽ (thẻ ở danh sách chỉ hiện khi rời màn vẽ). Hình trong khung nhỏ của dòng thời gian là T-059.
- `save(project)` có sẵn không sửa: màn vẽ không gọi nó. Plan T-018 (mục 6) ghi T-020 sửa `save` để trả `NOT_FOUND`; việc đó chuyển cho ticket đầu tiên của màn vẽ gọi `save` (T-030). Hủy khôi phục xóa bằng `store.delete` ngoài khóa kho (`DefaultProjectBackup`), nên về lý thuyết có thể xen vào một lần ghi; khôi phục chạy từ màn Cài đặt, khi màn vẽ đã đóng và lần ghi cuối của nó đã xong, nên plan không xử lý.
- Sau lần quay lại thứ hai (rời mà không lưu, câu hỏi 3), `onCleared` vẫn thử ghi một lần nữa: thông báo nói "leave without saving", nhưng nếu lần thử đó được thì nét vẫn vào dự án; lỗi thì không ai thấy thông báo nào. Chấp nhận: kết quả không bao giờ tệ hơn điều thông báo nói.
- `thumbnailStale` chỉ nằm trong bộ nhớ: đồng hồ ghi xong rồi tiến trình bị dừng trước khi ra nền hay quay lại (ví dụ app crash) thì ảnh thu nhỏ ở danh sách là ảnh cũ tới lần quay lại hay ra nền sau. Chấp nhận; nét vẫn đủ trong dự án.
- Nét vẽ trong lúc vòng ghi của Export đang chạy (thường dưới 1 giây) không có trên màn Xuất: màn Xuất đọc bản đã lưu, nét đó vào lần ghi sau. Chấp nhận.
- Xoay máy cũng làm một lần ghi (dựng lại activity đi qua `ON_STOP`); lần ghi chỉ gồm ô chưa lưu.
- Việc nén và ghi chạy trên một scope riêng của ViewModel không bị hủy, để lần ghi đã bắt đầu luôn xong và `onCleared` ghi được phần còn lại. Scope không giữ gì sau khi vòng ghi xong.
- Hiệu ứng vẫn được thu không theo vòng đời (như hiện nay): bấm quay lại rồi Home ngay giữa lúc ghi thì màn vẽ vẫn rời khi ghi xong, lúc app ở nền; thông báo lỗi tới lúc app ở nền có thể không được thấy, dòng phụ vẫn ghi "unsaved". Đơn giản hơn bản nháp cũ (thu từ `STARTED`), không cần chạy thử thêm.
- Đổi khung không chờ lần ghi tệp; chỉ chờ phần nén ảnh của chính khung đó, như T-019.
- Mỗi ô vừa vẽ được chép một bản (8 MB ở 1080p) trong lúc nén. Chấp nhận khi còn một layer; T-027 xét lại.
- Kịch bản emulator gộp vào cuối tệp của T-011, không tạo tệp thứ sáu, vì năm tệp hiện có đã dùng hết ngân sách thời gian của `device-session`. Tệp T-011 dài thêm khoảng 20 giây (101 giây ở phiên gần nhất, ước khoảng 120 giây), không có bước chờ đồng hồ 25 giây vì "Export" lưu xong trước; `timeout: 180` giữ nguyên; phiên ghi số đo thật ở báo cáo.
- Bản sao lưu chụp giữa một vòng ghi có thể lẫn ô cũ và ô mới của cùng lần ghi (từng ô vẫn nguyên vẹn); sao lưu chạy từ màn Cài đặt, khi màn vẽ đã đóng.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261208-01 ngày 2026-12-08, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261208-01: plan T-020, T-021 và danh sách RUN-20261208-01, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #70 và #78. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ.
Đường làm nhanh (ADR-0048): tiêu đề "Làm nhanh YYYY-MM-DD, phiên bản plan N", ghi trong lần đẩy cuối của PR, sau rà soát độc lập và trước CI; Kết quả ghi "merge bằng PR này", Kết quả CI ghi "CI của PR này", bỏ dòng Cần người xem sáng nay, ghi việc cần người kiểm. -->

### RUN-20261208-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #81, commit merge 82e2a07, 2026-12-08 06:41 UTC)
- **Nhánh, PR:** `claude/T-020-tu-luu-khoi-phuc`, PR #81; commit test e3cab01, commit code abecd25
- **Đã làm:** đủ mục 3.1 trên 24 file của mục 3.2: `ProjectRepository.saveCells` ở `:core:project`; tự lưu trong `EditorViewModel` (đồng hồ 25 giây, ra nền, `onCleared`, quay lại, Export), `FrameContent.takeEdited`, `SaveStatus`, ba hiệu ứng mới, dòng phụ theo trạng thái lưu, sáu chuỗi hai ngôn ngữ; ảnh chuẩn mới `EditorScreen_drawing-not-saved_light.png`; các bước tự lưu ở cuối tệp kịch bản T-011. Phần nguyên văn của mục 3.1 dùng được như viết, bước 4 không có vòng sửa nào. Phiên con làm bước 3 đến 5 trong worktree riêng.
- **Test viết trước:** 66 test (`EditorAutosaveTest` 39, `DefaultProjectRepositoryTest` 9, `EditorRouteTest` 7, `DefaultEditorRepositoryTest` 5, `EditorScreenTest` 3, `FrameContentTest` 2, `EditorScreenScreenshotTest` 1). 65 đỏ đúng lý do trên khung rỗng (ví dụ `stroke_savesAfter25Seconds`: `expected:<1> but was:<0>`); phiên chính chạy lại hai module trên commit test: 224 test, 9 đỏ; 141 test, 56 đỏ. `drawingNotSaved_light` qua ngay (ảnh chuẩn, ngoại lệ của plan). 1 test viết chặt lại trước commit test: `frameOpenedWhileSavePacks_waitsForPacking` qua ngay trên khung rỗng vì đường nén `packEdited` của T-019 cho cùng kết quả; thêm câu dấu `edited` đã tắt sau `onBackground()` và `saves.size == 1` với đúng ô đó sau `releasePack()`. Test JVM mọi module trên khung rỗng: 3582 test, chỉ 65 test mới đỏ.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 6 ghi chú, để người xem (nguyên văn trong PR #81 và báo cáo phiên): chép ô hỏng thì quay lại và Export vẫn rời màn không báo; ảnh thu nhỏ có thể cũ khi lần ghi chạy lúc danh sách đang hiện; `leaveUnsavedArmed` chỉ tắt khi một lần ghi được; thông báo `GONE` không kịp thấy khi tới từ lần quay lại; `encode` bỏ qua giá trị trả về của `Bitmap.compress`; bước đối chứng `saveJob?.takeIf` của mục 4 nêu sai tên test.
- **Kết quả CI:** `scripts/check.sh` cục bộ qua ngay lần đầu (3582 test, 0 lỗi, 181 ảnh; 569 giây). `pr-check` xanh ở vòng đầu (lần chạy 48002016153). `main-guard` của commit merge: ghi ở Dòng thời gian của báo cáo phiên.
- **Lệch so với plan:** không có file ngoài mục 3.2; không test cũ nào bị xóa hay đổi câu khẳng định; sau commit test, file test chỉ thêm ảnh chuẩn mới. Bước 4 (chi tiết test): câu khẳng định thêm, không nới (log `trigger=BACKGROUND` ở `background_savesAtOnce`; `!exists(CANVAS)` ở `navigatedAwayWithoutBack_savesStroke`; ảnh gốc không bị `recycle` ở `pack_encodesPngAndRecycles`; hai câu của test viết chặt lại). `backgroundTwice_noStroke_savesOnce` hiểu là: vẽ một nét, ra nền (1 lần ghi), trở lại, ra nền và trở lại lần nữa không có nét mới, vẫn 1 lần ghi và 1 ảnh thu nhỏ. Bước đối chứng "bỏ nhánh `saveJob?.takeIf { it.isActive }`": test plan nêu (`strokeDuringSave_savedByNextRound`) không đỏ, vì trong test đó hai vòng ghi không chồng nhau; ba test khác đỏ (`backDuringTimerSave_waitsForExtraRound_thenLeaves`, `clearedDuringSave_writeFinishes`, `backgroundDuringTimerSave_oneExtraRoundAtMost`). Ba bước đối chứng còn lại khớp plan. Tệp kịch bản T-011: 15 dòng thêm, 1 dòng bỏ (plan ghi 12 dòng, chưa tính hai bước dời chỗ và dòng `criterion`). Phương án dự phòng 3.4 không cần.
- **Việc còn lại:** ba tiêu chí kiểm tay trên máy thật của mục 4 (tắt app đột ngột, ra nền rồi hệ thống dừng app, máy đầy); kịch bản T-011 chạy ở `device-session` cuối phiên.
- **Cần người xem:** ảnh chuẩn mới; sáu ghi chú của rà soát, nhất là ghi chú 1 (hết bộ nhớ khi chép ô) và 5 (`Bitmap.compress`); sáu chuỗi mới (người viết nội dung, câu hỏi 2).
