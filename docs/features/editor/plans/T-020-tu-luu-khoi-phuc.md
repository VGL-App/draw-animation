---
ticket: T-020
title: Tự lưu và khôi phục sau khi app tắt đột ngột
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 26.5M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: [core]      # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-020: TỰ LƯU VÀ KHÔI PHỤC SAU KHI APP TẮT ĐỘT NGỘT

## 1. Tóm tắt

Sau T-019, nét vẽ chỉ nằm trong bộ nhớ của màn vẽ. Plan này ghi các ô đã sửa xuống thư mục dự án: 25 giây sau nét chưa lưu đầu tiên, khi app ra nền, khi bấm quay lại và khi bấm "Export"; dòng phụ của tiêu đề theo trạng thái lưu; lỗi ghi báo trên màn và nét vẫn còn. Việc ghi đi qua một hàm mới `ProjectRepository.saveCells` của `:core:project` (không đổi định dạng file dự án), phần còn lại nằm trong `:feature:editor`. Kiểm bằng unit test có đồng hồ giả, test vòng đời trên Robolectric, test của kho thật trên thư mục tạm, một kịch bản emulator và một bước kiểm tay cho việc tắt app đột ngột.

**Plan viết trên bản nháp của T-019** (`origin/claude/plan-T-019-loi-net-ve`, chưa duyệt, code chưa có). Khi T-019 được duyệt và merge, phải đọc lại mục 3.1, 3.2 và chạy lại `scripts/plan-check.py` trước khi duyệt plan này (mục 6, câu hỏi 1).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-16 | Khi người dùng vẽ thì app tự lưu, không cần bấm lưu; dòng phụ của tiêu đề hiện "saved" khi đã lưu xong | Mỗi nét làm dự án thành "chưa lưu". App tự ghi các ô đã sửa xuống kho. Dòng phụ có ba dạng: "saved" khi không còn gì chưa lưu, "saving…" từ nét chưa lưu đầu tiên tới khi ghi xong, "not saved" khi lần ghi gần nhất lỗi. Thiết kế chỉ có chữ "saved"; hai chữ còn lại do AI đề xuất (câu hỏi 3) |
| KB-16 | Khi app tắt đột ngột giữa lúc vẽ thì mở lại dự án mất tối đa 30 giây công | Lần ghi bắt đầu chậm nhất 25 giây sau nét chưa lưu đầu tiên, để còn 5 giây cho việc nén và ghi (câu hỏi 4). Mở lại dự án đọc ô từ kho như T-019 đã làm, nên nét đã ghi hiện lại. Không có bản nháp riêng hay bước "khôi phục" nào hỏi người dùng |
| KB-16 | Khi rời màn vẽ, bấm Xuất hay chuyển app sang nền thì app lưu xong trước | Quay lại (nút trên thanh tiêu đề và nút back của máy): ghi xong rồi mới gọi `onBack`. "Export": ghi xong rồi mới làm việc của nút (hiện vẫn là "Coming soon", vì màn Xuất chưa nối với màn vẽ; ticket nối màn Xuất dùng lại đúng chỗ này). Ra nền: bắt đầu ghi ngay ở `ON_STOP`; app không chặn được hệ thống dừng tiến trình, nên "xong trước" ở đây là ghi ngay, không chờ đồng hồ |
| KB-16, trường hợp đặc biệt | Khi bộ nhớ máy đầy và không lưu được thì báo cho người dùng, app không dừng đột ngột, phần đang vẽ vẫn còn trên màn | `saveCells` trả `ProjectResult.Failure`, không ném lỗi. ViewModel đưa vào `UiState` (`saveStatus = FAILED`) và phát một thông báo; nét vẫn trong bộ nhớ, đồng hồ đặt lại để thử lại. Quay lại khi không lưu được: ở lại màn vẽ, báo; bấm quay lại lần nữa thì rời, bỏ phần chưa lưu (câu hỏi 5) |
| KB-1 | Khi mất mạng thì popup chung hiện; phần đã vẽ vẫn được tự lưu như KB-16 | Tự lưu không đọc trạng thái mạng, nên vẫn chạy dưới popup |
| KB-18, KB-21 (câu "tự lưu xong rồi về màn Bài học", "rồi về danh sách dự án") | Không thuộc ticket này | Plan chỉ bảo đảm `onBack` được gọi sau khi ghi xong. Đi về đâu và quảng cáo xen giữa là việc của ticket khác |

Câu hỏi đã trả lời của spec không có câu nào riêng về tự lưu. Spec settings KB-8 (câu hỏi 8): dòng "Autosave · Every 30 s" chỉ để xem; `DeviceSettingsRepository` (T-005) không có cài đặt chu kỳ, nên chu kỳ là hằng trong code.

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark` (đã có screenshot test từ T-018, plan không ghi lại). Dòng phụ theo `design/context/EditorScreen_drawing-no-ad_light.md`: chữ "Frame 12 / 48 · saved", kiểu `bodySmall`, màu `onSurfaceVariant`. Thiết kế không có trạng thái đang lưu hay lỗi lưu.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0003 (cờ), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0024 (app luôn cần mạng), ADR-0029, ADR-0031 (test có sẵn).

## 3. Giải pháp

### 3.1. Cách làm

Đường dẫn viết tắt: `…/editor/` cho `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/`, `…/project/` cho `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/`.

**Điều lấy từ bản nháp T-019** (phải đúng khi T-019 merge, không thì sửa plan): khung đang mở là `FrameContent` có ảnh sửa được và dấu `dirty` cho từng ô; `EditorViewModel.editedCells: MutableMap<FrameId, Map<LayerId, ByteArray>>` giữ PNG các ô đã sửa của khung đã rời; `EditorRepository.packEdited(frame)` nén các ô `dirty`; một `Mutex` trong ViewModel xếp nối tiếp việc cất và đọc khung; `loadFrame(project, index, edited)` lấy ô trong `edited` trước, không có thì đọc kho; `onStroke` là đường duy nhất ghi nét vào ảnh; T-019 không ghi gì vào dự án.

**Kho dự án, `:core:project`** (`…/project/repository/ProjectRepository.kt`, `DefaultProjectRepository.kt`). Thêm một hàm vào interface:

```kotlin
/**
 * Writes the given cells of an existing project, then `project.json` with `updatedAtMillis` set to now; nothing else
 * of `project.json` changes. NOT_FOUND when the project is gone, UNREADABLE when its `project.json` cannot be read:
 * nothing is written then, so a deleted project never comes back. An empty map writes nothing and succeeds.
 */
suspend fun saveCells(id: ProjectId, cells: Map<ProjectFile.Cell, ByteArray>): ProjectResult<Project>
```

Cài đặt làm như `rename`: trong khóa của dự án (`withProjectLock`), `store.read(id)`; `NotFound` trả `NOT_FOUND`, `Corrupt` hay `NewerVersion` trả `UNREADABLE`; đọc được thì `store.writeFile(id, cell, bytes)` cho từng ô, rồi `store.write(project.copy(updatedAtMillis = clock()))`, `changed()`, trả `Success`. `IOException` đi qua `writeFailure("Cells not saved", e, removeOnFailure = null)` có sẵn, nên máy đầy thành `NO_SPACE`, lỗi khác thành `WRITE_FAILED`. Thứ tự "tệp trước, `project.json` sau" đúng KDoc của `ProjectStore`. Mỗi tệp được ghi nguyên tử (có sẵn), nên app tắt giữa chừng để lại từng ô ở bản cũ hoặc bản mới, không có ô hỏng.

- Không đổi định dạng: đường dẫn `cells/<frameId>/<layerId>.png` và `formatVersion` giữ nguyên; `ProjectStore`, `ProjectFormat`, `FileProjectStore` không sửa.
- `save(project)` có sẵn không sửa và màn vẽ không gọi: nó không kiểm dự án còn tồn tại (ghi chú của plan T-018, mục 6; câu hỏi 6).
- Ô đã vẽ không bao giờ thành ô trống ở ticket này (chưa có tẩy), nên `saveCells` không xóa tệp.

**Kho của màn vẽ** (`…/editor/data/EditorRepository.kt`, `DefaultEditorRepository.kt`):

- `suspend fun pack(snapshots: Map<LayerId, Bitmap>): Map<LayerId, ByteArray>`: nén PNG trên `Dispatchers.Default` (dispatcher của T-019), `recycle()` từng ảnh chụp sau khi nén.
- `suspend fun saveCells(project: Project, cells: Map<FrameId, Map<LayerId, ByteArray>>): SaveOutcome`: đổi khóa thành `ProjectFile.Cell(frameId, layerId)`, gọi `ProjectRepository.saveCells(project.id, ...)`, đổi kết quả: `Success` thành `SAVED`, `NO_SPACE` thành `NO_SPACE`, `NOT_FOUND` và `UNREADABLE` thành `GONE`, còn lại `FAILED`. Bắt thêm `IOException` (phòng khi lớp dưới ném) và trả `FAILED`. `enum class SaveOutcome { SAVED, NO_SPACE, FAILED, GONE }` khai báo trong `EditorRepository.kt`.
- `suspend fun updateThumbnail(id: ProjectId)`: `ProjectThumbnails.update(id)` (không bao giờ ném) rồi `ProjectRepository.refresh()`, để thẻ ở danh sách vẽ lại (câu hỏi 2).
- `DefaultEditorRepository` nhận thêm `ProjectRepository` và `ProjectThumbnails` (đã có binding Hilt công khai của `:core:project`). Lớp vẫn không gọi `ProjectStore.write`, `writeFile`, `deleteFile`, `delete` trực tiếp: mọi lần ghi đi qua `saveCells`, có kiểm dự án còn tồn tại.

**Chụp ô trước khi nén** (`…/editor/drawing/FrameContent.kt`, T-019 tạo): thêm `fun snapshotDirty(): Map<LayerId, Bitmap>`: với mỗi ô `dirty`, trả một bản chép không sửa được (`bitmap.copy(Bitmap.Config.ARGB_8888, false)`) và xóa dấu `dirty` của ô. Gọi trên luồng chính, cùng luồng với `commit`, nên một nét không bao giờ được vẽ lên ảnh đang nén ở luồng nền. `packEdited(frame)` của T-019 vẫn dùng khi rời khung (lúc đó `frame` đã là `null` trong trạng thái, không nét nào tới được).

**Trạng thái** (`…/editor/EditorUiState.kt`): `Ready` thêm `saveStatus: SaveStatus = SaveStatus.SAVED`; `enum class SaveStatus { SAVED, SAVING, FAILED }`. `EditorEffect` thêm `SaveFailed(val reason: SaveOutcome, val leaving: Boolean)`, `Leave` và `Export`.

**ViewModel** (`…/editor/EditorViewModel.kt`). Thêm:

- `unsavedCells: MutableSet<Pair<FrameId, LayerId>>`: ô có trong `editedCells` mà chưa ghi xuống kho. Bước cất khung của T-019 (`showFrame`) thêm khóa của các ô vừa nén vào đây.
- `onStroke` (T-019), sau `commit`: `markUnsaved()`: `saveStatus` chưa phải `FAILED` thì thành `SAVING`; chưa có đồng hồ thì `armTimer()`.
- `armTimer()`: `timerJob = viewModelScope.launch { delay(AUTOSAVE_DELAY_MILLIS); requestSave(SaveTrigger.TIMER) }`, `AUTOSAVE_DELAY_MILLIS = 25_000L`. Chỉ một đồng hồ tại một lúc. Đồng hồ là `delay` của coroutine, nên unit test điều khiển bằng đồng hồ ảo của `runTest`.
- `private fun requestSave(trigger: SaveTrigger): Job`, `enum class SaveTrigger { TIMER, BACKGROUND, BACK, EXPORT }`: **đường duy nhất dẫn tới lời gọi ghi**. Đang có một lần ghi chạy thì không mở lần thứ hai: đặt `saveAgain = true` và trả job đang chạy; lần đang chạy khi xong thấy `saveAgain` thì chạy thêm đúng một vòng. Không có gì chưa lưu (`unsavedCells` rỗng và khung đang mở không có ô `dirty`) thì không gọi kho, trả job đã xong.
- Một vòng ghi, chạy trong `withContext(NonCancellable)` và trong `Mutex` của T-019 (ViewModel bị hủy giữa chừng thì vòng ghi vẫn xong; đổi khung chờ vòng ghi xong):
  1. hủy `timerJob`;
  2. `frame?.snapshotDirty()` trên luồng chính; có ảnh chụp thì `repository.pack(...)`, gộp vào `editedCells[frame.frameId]`, thêm khóa vào `unsavedCells`;
  3. lấy bản chụp `unsavedCells` kèm dữ liệu từ `editedCells`, gọi `repository.saveCells(project, ...)`;
  4. `SAVED`: bỏ các khóa đã ghi khỏi `unsavedCells` và khỏi `editedCells` (kho đã có, bộ nhớ được trả; trả lời câu hỏi 9 của plan T-019). Còn ô `dirty` mới (nét tới trong lúc ghi) thì giữ `SAVING` và `armTimer()`; không còn thì `saveStatus = SAVED`. Log `"Save: ok cells=<n> trigger=<tên>"`. Trigger là `BACK` hay `BACKGROUND` thì gọi `repository.updateThumbnail(project.id)`;
  5. `NO_SPACE`, `FAILED`: giữ nguyên `unsavedCells` và `editedCells`, `saveStatus = FAILED`, log `warn` `"Save: <kết quả> trigger=<tên>"` (không ghi đường dẫn hay mã dự án), `armTimer()` để thử lại sau 25 giây. Phát `EditorEffect.SaveFailed(reason, leaving = trigger == BACK)` khi trigger là `BACK`, `EXPORT`, hoặc khi đây là lần lỗi đầu tiên sau một lần ghi được (đồng hồ thử lại không báo mỗi 25 giây);
  6. `GONE`: `saveStatus = FAILED`, phát `SaveFailed(GONE, ...)`, không đặt lại đồng hồ, các lần `requestSave` sau không gọi kho nữa (dự án đã bị xóa; không tạo lại thư mục).
- `fun onBackground()`: `requestSave(BACKGROUND)`. Đang chờ đồng hồ mà app ra nền thì ghi ngay, đồng hồ bị hủy ở bước 1; khi quay lại không có lần ghi thứ hai nếu không có nét mới. Đồng hồ thử lại sau lỗi vẫn chạy khi app ở nền: lần thử chỉ ghi tệp, không hiện gì; thông báo của nó (nếu là lần lỗi đầu) hiện khi người dùng quay lại, vì hiệu ứng chỉ được thu khi màn hình đang hiện.
- `fun onBackClick()`: không ở `Ready` thì phát `Leave` ngay (như hiện nay). Ở `Ready`: đang có một lần rời chờ thì bỏ qua (bấm hai lần chỉ rời một lần); `leaveUnsavedArmed == true` (lần quay lại trước đã lỗi và chưa có lần ghi được nào từ đó) thì phát `Leave` ngay; còn lại `requestSave(BACK).join()` rồi: `saveStatus != FAILED` hay kết quả `GONE` thì phát `Leave`; lỗi thì đặt `leaveUnsavedArmed = true`, ở lại. Một lần ghi được đặt `leaveUnsavedArmed = false`.
- `fun onExportClick()`: `requestSave(EXPORT).join()`, ghi được (hay không có gì để ghi) thì phát `Export`; lỗi thì chỉ có `SaveFailed`.
- Cờ `feature_editor_enabled` tắt khi màn đang mở: tự lưu vẫn chạy (cờ chỉ được đọc lúc mở, như T-018), để người dùng không mất công.
- `onCleared`: không cần gì thêm; mọi đường rời màn đều qua `onBackClick` hoặc `ON_STOP`, và vòng ghi đang chạy là `NonCancellable`.

**Màn hình** (`…/editor/EditorScreen.kt`):

- `EditorRoute`: `LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onBackground() }` (`androidx.lifecycle.compose`, đã có trên classpath của module feature; chạy thử ở mục 4.1). `BackHandler(enabled = uiState is EditorUiState.Ready) { viewModel.onBackClick() }` như `:feature:settings`; nút quay lại của thanh tiêu đề cũng gọi `viewModel::onBackClick`. Hiệu ứng `Leave` gọi `onBack()` trong `LaunchedEffect` đang thu `effects` (luồng chính, đúng quy tắc điều hướng sau lời gọi `suspend`); `Export` gọi `show(comingSoon)` như nút "Export" hiện nay; `SaveFailed` gọi `show(...)` với chuỗi theo `reason` và `leaving`.
- `EditorTopBar`: dòng phụ chọn chuỗi theo `saveStatus`; `testTag` `editor_status` giữ nguyên. Nút "Export" gọi `onExportClick` thay cho `onComingSoon`. `EditorScreen` thêm tham số `onExportClick`.
- Chuỗi mới (`res/values/strings.xml`, bản dịch cùng tên ở `values-vi/`): `editor_status_saving` "Frame %1$d / %2$d · saving…" ("Khung %1$d / %2$d · đang lưu…"), `editor_status_not_saved` "Frame %1$d / %2$d · not saved" ("Khung %1$d / %2$d · chưa lưu"), `editor_save_failed` "Couldn't save your drawing. Trying again soon." ("Chưa lưu được bản vẽ. App sẽ thử lại."), `editor_save_no_space` "Storage is full. Free up space to save your drawing." ("Bộ nhớ máy đã đầy. Hãy giải phóng bộ nhớ để lưu bản vẽ."), `editor_save_leave_again` "Couldn't save. Press back again to leave without saving." ("Chưa lưu được. Bấm quay lại lần nữa để rời mà không lưu."), `editor_save_gone` "This project no longer exists." ("Dự án này không còn nữa."). Hai con số của dòng phụ là số khung đang chọn và tổng số khung, như chuỗi có sẵn; không có chuỗi nào đi với phần trăm hay giá trị lớn nhất.

**Khôi phục sau khi app tắt đột ngột:** không có code riêng. Mở lại dự án đi qua `open()` và `loadFrame` của T-019, đọc ô từ kho; ô đã ghi hiện lại, `saveStatus` là `SAVED`. Khung và công cụ đang chọn đã nằm trong `SavedStateHandle` từ T-018 (còn khi hệ thống dừng app ở nền, mất khi app crash; spec chỉ yêu cầu giữ nội dung).

**Điều plan không làm:** hình trong khung nhỏ của dòng thời gian (câu hỏi 2); lưu thứ khác ngoài ô ảnh (khung, layer, âm thanh, cài đặt onion skin do ticket của chúng ghi qua `save`); quảng cáo khi rời màn (T-007); nối màn Xuất.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/ProjectRepository.kt` | Thêm `saveCells` và KDoc (mục 3.1) |
| Sửa | `core/project/src/main/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepository.kt` | Cài `saveCells` trong khóa dự án |
| Sửa | `core/project/src/test/kotlin/com/vgl/draw/animation/core/project/repository/DefaultProjectRepositoryTest.kt` | Test `saveCells_*` của mục 4 |
| Sửa | `core/project/src/test/kotlin/com/vgl/draw/animation/core/project/backup/BackupTestDoubles.kt` | `RefreshCountingRepository` thêm `saveCells` (không dùng, `error("not used")`), để biên dịch được |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/data/DefaultProjectsRepositoryTest.kt` | `RecordingProjectRepository` thêm `saveCells`, như trên |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/data/DefaultNewProjectRepositoryTest.kt` | `CreatingProjectRepository` thêm `saveCells`, như trên |
| Sửa | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/DefaultSettingsBackupRepositoryTest.kt` | `ListProjectRepository` thêm `saveCells`, như trên |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `pack`, `saveCells`, `updateThumbnail`, `SaveOutcome`; sửa KDoc "only reads" |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài ba hàm; nhận `ProjectRepository`, `ProjectThumbnails`; sửa KDoc "never writes" |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | (T-019 tạo) thêm `snapshotDirty()` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `SaveStatus`, `Ready.saveStatus`, ba hiệu ứng mới |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `requestSave`, đồng hồ, `onBackground`, `onBackClick`, `onExportClick`, `unsavedCells`; sửa KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | `LifecycleEventEffect`, `BackHandler`, hiệu ứng mới, dòng phụ theo `saveStatus`, tham số `onExportClick` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | Sáu chuỗi mới của mục 3.1 |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Bản dịch của sáu chuỗi |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | Kho giả: ghi lại từng lời gọi `saveCells` (`saves`), kết quả đặt được (`nextOutcomes`), `holdSave()` và `releaseSave()`, đếm `thumbnailUpdates`; `pack` trả một `ByteArray` đánh dấu cho mỗi ảnh chụp. `readyState()` thêm tham số `saveStatus`. Phần này vào commit test của bước 3 |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorAutosaveTest.kt` | Unit test tự lưu của ViewModel với đồng hồ ảo (mục 4) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContentTest.kt` | (T-019 tạo) test `snapshotDirty_*` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Test `saveCells_*`, `pack_*`, `updateThumbnail_*`, khôi phục; thêm kho dự án giả trong bộ nhớ; mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModelTest.kt` | Chỉ phần dựng theo kho giả mới; không đổi câu khẳng định |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Test vòng đời và quay lại của mục 4; `back_callsOnBack` giữ (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Test dòng phụ theo `saveStatus`, chữ không bị cắt, nút "Export"; phần dựng truyền `onExportClick` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Thêm test `drawingNotSaved_light`; phần dựng |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_drawing-not-saved_light.png` | Ảnh chuẩn mới: màn vẽ với dòng phụ "not saved" |
| Tạo | `feature/editor/src/deviceScenarios/T-020-tu-luu.txt` | Kịch bản emulator của mục 4 |

Ảnh chuẩn có sẵn của `feature/editor/src/test/screenshots/` (bốn ảnh của T-018, một ảnh của T-019) không được đổi: trạng thái của chúng là `SAVED`, chữ dòng phụ giữ nguyên. Không sửa `app/`: chữ ký `EditorRoute` và `editorScreen(onBack, onDisabled)` không đổi.

Nơi khác cài `ProjectRepository`: `grep -rn "[:,] ProjectRepository {" --include=*.kt .` trên nhánh chính ra đúng năm lớp, là `DefaultProjectRepository` và bốn lớp giả đã có trong bảng. Nơi đọc tag `editor_status`: chỉ `EditorScreenTest`. `app/src/deviceScenarios/T-011-tao-du-an.txt` bấm `back` ở màn vẽ rồi chờ danh sách: vẫn đúng, vì không có nét thì `Leave` phát ngay.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không thêm. Tự lưu không có cờ riêng; `feature_editor_enabled` dùng như T-018.
- Quảng cáo: Không chạm.
- Sự kiện phân tích: Không chạm.
- Dữ liệu trên máy: ghi tệp ô `cells/<frameId>/<layerId>.png`, `project.json` (chỉ đổi `updatedAtMillis`) và `thumbnail.png` trong thư mục dự án, đúng bảng dữ liệu của spec mục 6. Không thêm khóa DataStore, không đổi `formatVersion`, không chuyển đổi dữ liệu.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. Tệp nằm trong bộ nhớ riêng của app qua `ProjectStore`; `LifecycleEventEffect`, `BackHandler`, `Bitmap.copy`, `Bitmap.compress` không cần quyền ở mọi phiên bản từ 26 tới 36.
- **Thư viện và SDK:** Không thêm. `androidx.lifecycle:lifecycle-runtime-compose` (`LifecycleEventEffect`; tên `androidx-lifecycle-runtime-compose` trong `gradle/libs.versions.toml`) và `androidx.activity.compose.BackHandler` đã có trên classpath biên dịch của module feature qua plugin `template.android.feature` (`:feature:settings` dùng `BackHandler`; test tạm ở mục 4.1 biên dịch với `LifecycleEventEffect`). `:core:project` đã là phụ thuộc của `:feature:editor`. Không đổi `gradle/libs.versions.toml`.

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** `LifecycleEventEffect(ON_STOP)` trong đích của `NavHost` có gọi đúng một lần khi activity ra nền trên Robolectric không (mục 4.1).
- **Điều kiện chuyển:** `EditorRouteTest.background_savesAtOnce` vẫn thất bại sau 2 lần sửa vì hàm của hiệu ứng không được gọi hay bị gọi hai lần cho một lần ra nền.
- **Cách làm thay:** `DisposableEffect(lifecycleOwner)` gắn một `LifecycleEventObserver` vào `LocalLifecycleOwner.current.lifecycle` và gọi `viewModel.onBackground()` ở `ON_STOP`, như `core/ads/.../AnchoredAds.kt` đang làm với `ON_DESTROY`. Chỉ sửa `EditorScreen.kt` (dự phòng), đã có trong mục 3.2. Tiêu chí và test ở mục 4 giữ nguyên.

### 3.5. Hành vi đã có bị đổi

Từ `scripts/existing-tests.py docs/features/editor/plans/T-020-tu-luu-khoi-phuc.md` (kết quả ở mục 4.1). Bảng gồm cả test mà bản nháp T-019 sẽ thêm; các dòng đó phải đối chiếu lại khi T-019 merge.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Màn vẽ không bao giờ ghi vào dự án | Màn vẽ ghi ô qua `ProjectRepository.saveCells`; vẫn không gọi `ProjectStore.write`, `writeFile`, `deleteFile`, `delete` trực tiếp | `DefaultEditorRepositoryTest.open_onlyReadable` và kho giả `ReadOnlyStore` (ném lỗi ở mọi hàm ghi) | Giữ nguyên test và kho giả: mọi test của lớp, kể cả test `saveCells_*` mới, chạy trên `ReadOnlyStore`, nên một lời gọi ghi thẳng vào kho vẫn làm test đỏ. Lần ghi đi tới kho dự án giả mới (`RecordingProjectRepository` của lớp test) |
| Bấm quay lại gọi `onBack` ngay; nút back của máy do `NavHost` xử lý | Quay lại đi qua `onBackClick`: ghi xong rồi mới gọi `onBack`; không có gì chưa lưu thì gọi ngay | `EditorRouteTest.back_callsOnBack` | Giữ nguyên câu khẳng định (`backCalls` từ 0 lên 1 sau khi chạm `editor_back`, chưa vẽ gì). Test mới của mục 4 phủ trường hợp có nét |
| Dòng phụ luôn là "Frame n / m · saved" | Dòng phụ theo `saveStatus`; `SAVED` cho đúng chữ cũ | `EditorScreenTest.allControls_present`, test đo vị trí `editor_status` (dòng 374), bốn ảnh chuẩn | Giữ: `readyState()` mặc định `saveStatus = SAVED` |
| Nút "Export" gọi `onComingSoon` | Nút gọi `onExportClick`; route ghi xong rồi hiện "Coming soon" | `EditorScreenTest.notBuiltControls_callComingSoon` (danh sách tag của test có `EditorTestTags.EXPORT`, dòng 440) | Viết lại tại chỗ, giữ ý định "nút nào bấm cũng có phản hồi": `EditorTestTags.EXPORT` rời danh sách của test đó, các tag khác giữ nguyên và vẫn phải gọi `onComingSoon`; thêm test `export_callsOnExportClick` trong cùng lớp: chạm `editor_export` thì `onExportClick` được gọi đúng một lần và `onComingSoon` không được gọi. Ở `EditorRouteTest` thêm `export_savesThenComingSoon` (mục 4): người dùng vẫn thấy "Coming soon" sau khi bấm. `exportOff_noButton`, `small_exportIsIconWithLabel` giữ nguyên |
| (Nháp T-019) `EditorViewModelTest` và `DefaultEditorRepositoryTest`: "màn vẽ không ghi vào dự án", `packThenLoad_roundTrips` | Vẫn đúng với `packEdited`; thêm đường ghi qua `saveCells` | Các test của bản nháp T-019, mục 4, dòng "Màn vẽ không ghi vào dự án" | Giữ, theo dòng đầu của bảng. Điều kiện dừng "phải ghi vào thư mục dự án thì dừng" là của plan T-019, không áp cho plan này |
| (Nháp T-019) `editedCells` giữ mọi ô đã sửa tới khi rời màn | Ô đã ghi xuống kho rời `editedCells` | `EditorViewModelTest.strokeThenOtherFrameAndBack_keepsStroke`, `strokeThenTwoQuickFrames_keepsStroke`, `strokeThenAwayAndBackBeforePackReturns_keepsStroke` (kiểm `edited` của lần `loadFrame` sau) | Giữ: các test đó không để 25 giây trôi qua và không ra nền, nên chưa có lần ghi nào. Test mới `savedCells_leaveMemory_frameReadsStore` phủ trường hợp sau khi ghi |

## 4. Kiểm thử

Unit test của ViewModel chạy trong `runTest` với `MainDispatcherRule` có sẵn (`UnconfinedTestDispatcher`), thời gian đi bằng `advanceTimeBy`; không test nào chờ thời gian thật. Lớp có `Bitmap` dùng `@GraphicsMode(GraphicsMode.Mode.NATIVE)`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-16, tiêu chí 1: vẽ thì tự lưu (đường đồng hồ) | Unit test | `EditorAutosaveTest.stroke_savesAfter25Seconds`: một nét; `advanceTimeBy(24_999)`: `saves` rỗng; `advanceTimeBy(2)`: `saves.size == 1`, lần ghi có đúng ô `(khung 0, activeLayerId)`. `noStroke_neverSaves`: `advanceTimeBy(120_000)` không có lời gọi nào; đối chứng trong cùng test: sau đó một nét và `advanceTimeBy(25_001)` cho `saves.size == 1`. `strokesWithinWindow_oneSave`: ba nét ở giây 0, 10, 20; tới giây 25 có đúng một lần ghi, và giây 50 không có lần thứ hai. `strokeAfterSave_armsTimerAgain`: nét ở giây 30, lần ghi thứ hai ở giây 55 |
| KB-16, tiêu chí 1: dòng "saved" theo trạng thái lưu | Unit test | `EditorAutosaveTest.status_followsSave`: mở xong `saveStatus == SAVED`; sau nét `SAVING`; `holdSave()`, tới giây 25 vẫn `SAVING`; `releaseSave()` thì `SAVED`. `status_failedAfterWriteError`: kho giả trả `FAILED`, `saveStatus == FAILED` |
| KB-16, tiêu chí 1: dòng phụ trên màn | Compose UI test | `EditorScreenTest.statusLine_followsSaveStatus`: `readyState(saveStatus = SAVED)` có chữ "Frame 12 / 48 · saved", `SAVING` có "Frame 12 / 48 · saving…", `FAILED` có "Frame 12 / 48 · not saved", đều ở node `editor_status`. `statusLine_longestText_notCut`: khung `w360dp-h640dp-xxhdpi`, dự án 240 khung ở khung 240, `FAILED`: lấy `TextLayoutResult` qua `GetTextLayoutResult`, `lineCount == 1` và `isLineEllipsized(0) == false`; lặp lại với `vi-w360dp-h640dp-xxhdpi`. Câu này chạy thử trên code hiện tại ở bước 3 với chuỗi có sẵn trước khi thêm chuỗi mới; nếu chuỗi dài nhất bị cắt ở 360 dp thì phiên rút chữ theo câu hỏi 3, không nới test |
| KB-16, tiêu chí 2: mất tối đa 30 giây (ghi đủ, đọc lại được sau khi tiến trình mới mở) | Unit test (`:core:project`, kho thật trên thư mục tạm) | `DefaultProjectRepositoryTest.saveCells_writesCellsThenProject`: tạo dự án, `saveCells(id, mapOf(Cell(f, l) to bytes))`; một `FileProjectStore` mới trên cùng thư mục (tiến trình mới) `readFile(id, Cell(f, l))` trả đúng `bytes`, `read(id)` có `updatedAtMillis` bằng giờ của đồng hồ giả, `name`, `frames`, `layers` không đổi. `saveCells_movesProjectFirst`: dự án vừa ghi đứng đầu `projects`. `saveCells_empty_writesNothing`: `updatedAtMillis` không đổi. `saveCells_missingProject_notFound_nothingWritten`: sau `delete(id)`, `saveCells` trả `Failure(NOT_FOUND)` và `store.ids()` không có `id`, thư mục dự án không tồn tại; đối chứng: cùng lời gọi trước `delete` trả `Success`. `saveCells_unreadableProject_unreadable`. `saveCells_diskFull_noSpace`: kho giả ném `IOException("ENOSPC")` ở `writeFile`, trả `Failure(NO_SPACE)`, `project.json` không được ghi lại. `saveCells_writeFails_writeFailed`. `saveCells_whileRename_bothKept` (hai yêu cầu chồng nhau): `rename` và `saveCells` chạy song song trên cùng dự án như `rename_concurrentWithSave_keepsBoth` có sẵn; sau cả hai, tên mới còn và ô đã ghi |
| KB-16, tiêu chí 2: mở lại thấy nét (tắt đột ngột rồi mở lại) | Unit test | `DefaultEditorRepositoryTest.savedCells_comeBackInNewRepository`: kho dự án giả trong bộ nhớ dùng chung; kho màn vẽ thứ nhất `commit` một nét, `snapshotDirty`, `pack`, `saveCells`; dựng kho màn vẽ thứ hai và `loadFrame(project, 0, emptyMap())`: điểm giữa nét là màu mực. Đối chứng: không gọi `saveCells` thì điểm đó trong suốt. `EditorAutosaveTest.newViewModelAfterSave_showsSavedCells`: sau lần ghi ở giây 25, dựng ViewModel mới với `SavedStateHandle` mới (không còn gì của tiến trình cũ); `loadFrame` của nó nhận `edited` rỗng và `saveStatus == SAVED`. `crashBeforeTimer_losesOnlyUnsaved`: nét A, giây 25 ghi; nét B ở giây 30; ViewModel mới ở giây 40: kho giả chỉ có lần ghi của A (mất 10 giây công, dưới 30) |
| KB-16, tiêu chí 2: lần ghi bắt đầu chậm nhất 25 giây sau nét chưa lưu đầu tiên, ở mọi đường | Unit test | Hàm `requestSave` là đường duy nhất gọi `repository.saveCells`. Mỗi đường một test: đồng hồ (`stroke_savesAfter25Seconds`); đổi khung giữa lúc chờ (`frameChangeDuringCountdown_savesBothFrames`: nét ở khung 0 giây 0, `onFrameClick(1)` giây 5, nét ở khung 1 giây 10; giây 25 có một lần ghi chứa ô của cả hai khung); thử lại sau lỗi (`writeFails_retriesAfter25Seconds`: lần đầu `FAILED`, giây 50 có lần ghi thứ hai với cùng các ô, kho giả trả `SAVED`, `saveStatus == SAVED`); ra nền (`background_savesAtOnce`); quay lại (`back_savesThenLeaves`); Export (`export_savesThenEffect`); nét tới trong lúc ghi (dòng "hai yêu cầu chồng nhau") |
| KB-16, tiêu chí 3: ra nền thì lưu ngay | Unit test | `EditorAutosaveTest.background_savesAtOnce`: nét ở giây 0, `onBackground()` ở giây 3: `saves.size == 1` ngay, `thumbnailUpdates == 1`; tới giây 60 không có lần ghi thứ hai (đồng hồ đã hủy). `background_nothingUnsaved_noSave`: đối chứng bằng một nét rồi `onBackground()` cho một lần ghi, `onBackground()` lần nữa không tăng |
| KB-16, tiêu chí 3: ra nền rồi trở lại (vòng đời thật) | Compose UI test (Robolectric) | `EditorRouteTest.background_savesAtOnce`: vẽ một nét bằng `performTouchInput` trên `editor_canvas_area` (T-019), `scenario.moveToState(Lifecycle.State.CREATED)`: kho giả có đúng một lần ghi; `moveToState(RESUMED)`, `waitForIdle()`: vẫn một lần ghi, node `editor_status` có chữ "· saved", nét vẫn trên màn (điểm ảnh như `recreate_keepsStroke` của T-019). `backgroundTwice_noStroke_savesOnce`: ra nền, trở lại, ra nền lần nữa không nét mới: vẫn một lần ghi. `backgroundDuringSave_noSecondWrite`: `holdSave()`, ra nền hai lần rồi `releaseSave()`: một lời gọi kho. `backgroundWhileFailedRetryPending_messageAfterResume`: kho giả trả `FAILED` rồi `SAVED`; ra nền (lần ghi lỗi), trở lại: thông báo lỗi hiện, dòng phụ "not saved", nét còn |
| Dựng lại activity (xoay máy) | Compose UI test (Robolectric) | `EditorRouteTest.recreate_savesAndKeepsStroke`: nét, `scenario.recreate()`, đặt lại nội dung: nét còn trên màn, kho giả có đúng một lần ghi chứa ô đó (dựng lại activity đi qua `ON_STOP` đúng một lần, đã đo ở mục 4.1), dòng phụ là "saved". `recreate_keepsFrameAndTool` có sẵn giữ nguyên |
| Cờ tắt giữa chừng | Unit test | `EditorAutosaveTest.editorFlagOffWhileOpen_stillSaves`: mở xong, `flags[FeatureFlag.EDITOR] = false`, một nét, giây 25: `saves.size == 1`. `EditorRouteTest`: `flagTurnsOffWhileOpen_staysOpen` có sẵn giữ nguyên |
| KB-16, tiêu chí 3: rời màn thì lưu xong trước | Unit test và Compose UI test | `EditorAutosaveTest.back_savesThenLeaves`: nét, `holdSave()`, `onBackClick()`: chưa có hiệu ứng `Leave`; `releaseSave()`: đúng một `Leave`, `thumbnailUpdates == 1`, thứ tự ghi lại của kho giả là `saveCells` rồi `updateThumbnail`. `back_nothingUnsaved_leavesAtOnce` (không lời gọi kho, `thumbnailUpdates == 0`). `backTwiceWhileSaving_leavesOnce`. `back_notReady_leavesAtOnce` (trạng thái `Failed`). `EditorRouteTest.systemBack_savesThenCallsOnBack`: nét, `activity.onBackPressedDispatcher.onBackPressed()`: `backCalls == 1` và kho giả có một lần ghi trước đó; `topBarBack_savesThenCallsOnBack` qua `editor_back` |
| KB-16, tiêu chí 3: bấm Xuất thì lưu xong trước | Unit test và Compose UI test | `EditorAutosaveTest.export_savesThenEffect`: nét, `holdSave()`, `onExportClick()`: chưa có `Export`; `releaseSave()`: một `Export`. `export_saveFails_noExportEffect`. `EditorRouteTest.export_savesThenComingSoon`: chạm `editor_export`, kho giả có một lần ghi, thông báo "Coming soon" hiện (cách dừng đồng hồ `assertMessageAfter` có sẵn). `EditorScreenTest`: câu của mục 3.5 |
| KB-16, trường hợp đặc biệt: máy đầy thì báo, không dừng app, nét còn | Unit test và Compose UI test | `EditorAutosaveTest.noSpace_reportsAndKeepsStroke`: kho giả trả `NO_SPACE`; giây 25: `saveStatus == FAILED`, một hiệu ứng `SaveFailed(NO_SPACE, leaving = false)`, `frame` vẫn là đối tượng cũ và ô vẫn có mực, `RecordingAppLogger` có một dòng `warn` thẻ `Editor` bắt đầu bằng `Save: NO_SPACE` và không chứa mã dự án. `retryFailsAgain_noSecondMessage`: giây 50 lỗi lần nữa, vẫn chỉ một hiệu ứng. `failThenSucceedThenFail_reportsAgain`. `repositoryThrowsIOException_reportedAsFailed`: `DefaultEditorRepositoryTest.saveCells_ioException_isFailed` với kho dự án giả ném `IOException`, kết quả `FAILED` (so loại, không so đối tượng). `EditorRouteTest.saveFails_showsMessageAndKeepsStroke`: thông báo `editor_save_no_space` hiện, dòng phụ "not saved", điểm ảnh của nét còn |
| Quay lại khi không lưu được | Unit test | `EditorAutosaveTest.backWhenSaveFails_staysThenSecondBackLeaves`: kho giả luôn `FAILED`; `onBackClick()`: không có `Leave`, có `SaveFailed(FAILED, leaving = true)`; `onBackClick()` lần hai: một `Leave`, không thêm lời gọi kho. `backFails_thenSaveSucceeds_nextBackSavesAgain`: sau lần lỗi, kho giả trả `SAVED` ở lần đồng hồ; nét mới; `onBackClick()` ghi rồi mới rời |
| Dự án bị xóa khi đang mở | Unit test | `EditorAutosaveTest.projectGone_reportsAndStopsSaving`: kho giả trả `GONE`: một `SaveFailed(GONE, ...)`, không đặt lại đồng hồ (giây 120 vẫn một lời gọi), `onBackClick()` phát `Leave` ngay. `DefaultEditorRepositoryTest.saveCells_notFound_isGone` |
| Hai yêu cầu chồng nhau | Unit test | `EditorAutosaveTest.strokeDuringSave_savedByNextRound`: nét A, giây 25 `holdSave()` đang giữ lần ghi; nét B; `releaseSave()`: `saveStatus` vẫn `SAVING`, giây 50 có lần ghi thứ hai chứa ô có B, rồi `SAVED`; không lúc nào hai lời gọi kho chạy cùng lúc (kho giả đếm `activeSaves`, lớn nhất là 1). `backgroundDuringTimerSave_oneExtraRoundAtMost`: lần ghi của đồng hồ đang giữ, `onBackground()` hai lần, `releaseSave()`: nhiều nhất một vòng thêm, và vòng đó không gọi kho vì không còn gì chưa lưu. `frameClickDuringSave_waitsThenShowsFrame`: lần ghi đang giữ, `onFrameClick(1)`: `loadFrame(1)` chỉ được gọi sau `releaseSave()`. `savedCells_leaveMemory_frameReadsStore`: sau lần ghi, `onFrameClick(1)` rồi `onFrameClick(0)`: `edited` của lần `loadFrame(0)` rỗng. `viewModelClearedDuringSave_writeFinishes`: `holdSave()`, hủy `viewModelScope`, `releaseSave()`: lời gọi kho trả về bình thường, không ngoại lệ |
| Chụp ô không lẫn nét đang vẽ | Unit test | `FrameContentTest.snapshotDirty_copiesAndClears`: `commit` nét A, `snapshotDirty()` trả một ảnh cho layer đang chọn, `isMutable == false`; `commit` nét B sau đó: ảnh chụp không có mực của B, ô gốc có; `snapshotDirty()` lần hai chỉ trả ô vì B. `snapshotDirty_nothingDirty_empty`: đối chứng bằng một `commit` trước đó |
| Kho màn vẽ ghi đúng ô | Unit test | `DefaultEditorRepositoryTest.saveCells_passesCellsToProjectRepository`: kho dự án giả nhận đúng `ProjectFile.Cell(frameId, layerId)` và dữ liệu; `ReadOnlyStore` không bị gọi ghi. `pack_encodesPngAndRecycles`: PNG giải mã lại có mực ở điểm giữa nét; ảnh chụp `isRecycled`. `updateThumbnail_updatesThenRefreshes`: thứ tự `update` rồi `refresh` |
| Ảnh thu nhỏ của dự án sau khi rời màn (projects KB-2; câu hỏi 2) | Unit test | `EditorAutosaveTest.back_savesThenLeaves` (trên) và `timerSave_doesNotUpdateThumbnail`: lần ghi của đồng hồ có `thumbnailUpdates == 0`; đối chứng: `onBackground()` sau một nét mới cho 1 |
| Giao diện trạng thái chưa lưu | Screenshot test | `EditorScreenScreenshotTest.drawingNotSaved_light`, khung `en-w411dp-h891dp-xxhdpi`, `captureRoboImage("src/test/screenshots/EditorScreen_drawing-not-saved_light.png")`: `readyState(saveStatus = SaveStatus.FAILED)`, không có Snackbar (trạng thái tĩnh) |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreen_drawing-no-ad_small.png` có sẵn từ T-018, không đổi; chữ dài nhất của dòng phụ kiểm bằng `statusLine_longestText_notCut` |
| Đúng thiết kế | Screenshot test cùng tên với từng ảnh thiết kế | Ticket không vẽ ảnh thiết kế mới. `scripts/design-compare.sh editor` chạy lại, kết quả không đổi |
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
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `EditorScreenTest.statusLine_followsSaveStatus` (trên): trạng thái `SAVED` cho đúng chữ "Frame 12 / 48 · saved" của bảng chữ; hai chữ mới chưa có trong thiết kế (câu hỏi 3) |
| KB-16 trên emulator: chạm canvas, dòng phụ về "saved", quay lại danh sách, mở lại dự án | Kiểm tra thủ công (emulator: `feature/editor/src/deviceScenarios/T-020-tu-luu.txt`) | Phần đầu như `app/src/deviceScenarios/T-011-tao-du-an.txt` tới `wait id=editor_canvas 30`, rồi: `tap id=editor_canvas` (một chạm là một nét một điểm theo T-019), `wait text="Frame 1 / 1 · saved" 40`, `shot drawn`, `back`, `wait id=projects_screen 30`, `count idp=project_card_ 1`, `shot list_after_draw`, `tap idp=project_card_`, `wait id=editor_canvas 30`, `wait text="Frame 1 / 1 · saved" 10`, `shot reopened`. Trình chạy không có lệnh kéo ngón và không đọc được điểm ảnh: chấm mực trên `reopened.png` và ảnh thu nhỏ trên `list_after_draw.png` do người xem ảnh. Phiên chạy `scripts/device-scenario.py check feature/editor/src/deviceScenarios/T-020-tu-luu.txt` |
| KB-16, tiêu chí 2 trên máy: tắt app đột ngột giữa lúc vẽ | Kiểm tra thủ công (máy thật: khác, trình chạy kịch bản chỉ dừng app bằng `fresh`, lệnh này xóa luôn dữ liệu, nên không viết được thành kịch bản; cần vẽ nét dài bằng ngón) | Bản staging: mở một dự án, vẽ vài nét, chờ dòng phụ về "saved", vẽ thêm một nét rồi trong 5 giây chạy `adb shell am force-stop <tên gói bản staging>` (`am kill` không dừng được app đang hiện); mở lại app và dự án: các nét trước "saved" còn đủ, chỉ nét cuối có thể mất. Lặp lại: vẽ, chờ 30 giây không làm gì, `force-stop`, mở lại: không mất nét nào |
| KB-16, tiêu chí 3 trên máy: ra nền rồi hệ thống dừng app | Kiểm tra thủ công (máy thật: khác, cần vẽ bằng ngón rồi đọc log bản staging) | Vẽ một nét rồi bấm Home ngay; `adb logcat -v threadtime \| grep ' VGL\.'` có dòng `Save: ok cells=1 trigger=BACKGROUND` (dòng `info` của vòng ghi trong `EditorViewModel.requestSave`, ghi khi `saveCells` trả `SAVED`; bấm Home đưa activity qua `ON_STOP`, khác hộp hỏi quyền). `adb shell am force-stop <tên gói>`, mở lại: nét còn |
| Máy đầy trên máy thật | Kiểm tra thủ công (máy thật: khác, cần làm đầy bộ nhớ máy) | Làm đầy bộ nhớ (chép tệp lớn tới khi còn dưới 1 MB), vẽ: sau nhiều nhất 25 giây có thông báo bộ nhớ đầy, dòng phụ "not saved", nét còn, app không đóng; xóa tệp lớn, chờ 25 giây: dòng phụ về "saved" |
| Ảnh chuẩn mới | Kiểm tra thủ công (người: xem ảnh chuẩn) | Mở `EditorScreen_drawing-not-saved_light.png`: dòng phụ "Frame 12 / 48 · not saved" không bị cắt, phần còn lại như `EditorScreen_drawing-no-ad_light.png` |

**Đường tới lời gọi ghi:** `repository.saveCells` chỉ được gọi trong vòng ghi của `requestSave`. Các đường tới `requestSave`: đồng hồ lần đầu, đồng hồ sau một lần ghi được, đồng hồ thử lại sau lỗi, `onBackground`, `onBackClick`, `onExportClick`, vòng thêm vì `saveAgain`. Mỗi đường có test ở bảng trên. Cổng "dự án còn tồn tại" có thể đóng giữa chừng (dự án bị xóa khi đang mở): được kiểm ngay trước mỗi lần ghi, trong khóa dự án của `saveCells` (`saveCells_missingProject_notFound_nothingWritten`), không chỉ lúc mở màn.

**Bước đối chứng sau code** (ghi vào nhật ký): bỏ `NonCancellable` thì `viewModelClearedDuringSave_writeFinishes` đỏ; bỏ kiểm `saveAgain` (cho hai vòng ghi chạy song song) thì `strokeDuringSave_savedByNextRound` đỏ ở `activeSaves`; đổi `25_000L` thành `35_000L` thì `stroke_savesAfter25Seconds` đỏ; bỏ `store.read` trong `saveCells` thì `saveCells_missingProject_notFound_nothingWritten` đỏ. Đổi tạm bằng `perl -pi -e 's/\Q25_000L\E/35_000L/' feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` (các lần khác tương tự), `git diff --stat -- <tệp>` để chắc tệp đã đổi, chạy test, rồi `git checkout -- <tệp>`.

**Ngoại lệ viết test trước:** ảnh chuẩn `EditorScreen_drawing-not-saved_light.png` (screenshot test qua khi chưa có ảnh chuẩn); tệp kịch bản `T-020-tu-luu.txt` (chạy ở `device-session` cuối phiên); sáu chuỗi mới và bản dịch; bốn lớp giả của module khác chỉ thêm hàm để biên dịch. Phần nối `EditorRoute` (hiệu ứng vòng đời, `BackHandler`, ba hiệu ứng mới) không phải ngoại lệ: `EditorRouteTest` kiểm từng phần.

### 4.1. Chạy thử

- **Đã chạy thử:** ghi theo vòng đời và theo đồng hồ, bằng hai test tạm trong `feature/editor/src/test/` (không commit, đã xóa cùng worktree), ngày 2026-12-03, trên `origin/main` 60bcbbc trong worktree riêng. `TrialAutosaveLifecycleTest` (1 test): `LifecycleEventEffect(Lifecycle.Event.ON_STOP)` trong đích `composable<EditorDestination>` của một `NavHost`, activity `ComponentActivity` qua `createAndroidComposeRule`, dựng như `EditorRouteTest`. `TrialAutosaveTimerTest` (2 test): một `ViewModel` có vòng `delay(30_000)` trong `viewModelScope` và một lần ghi giả trong `withContext(NonCancellable)`, dưới `MainDispatcherRule` có sẵn và `runTest`.
- **Lệnh:** `scripts/check.sh`
- **Kết quả:** một lần chạy, `== Cổng chất lượng: QUA`, "Test JVM: 3379 test, 0 lỗi. Ảnh screenshot: 164" (3376 test của nhánh chính cộng 3 test tạm). Điều đã thấy:
  - `moveToState(Lifecycle.State.CREATED)`: hàm của hiệu ứng được gọi đúng 1 lần; `moveToState(RESUMED)`: vẫn 1 (trở lại không gọi thêm).
  - `scenario.recreate()` rồi đặt lại nội dung: tổng là 2, tức dựng lại activity gọi thêm đúng 1 lần `ON_STOP`. Vì vậy xoay máy cũng làm một lần ghi (câu hỏi 8), và `recreate_savesAndKeepsStroke` khẳng định đúng một lần ghi.
  - Đồng hồ ảo: `advanceTimeBy(29_999)` chưa có nhịp nào; thêm `advanceTimeBy(2)` có nhịp ở `currentTime == 30_000`; thêm 60 000 ms có nhịp ở 60 000 và 90 000. `delay` trong `viewModelScope` đi theo `advanceTimeBy` của `runTest` với `MainDispatcherRule` hiện có, không cần đổi rule.
  - `withContext(NonCancellable)`: sau khi `viewModelScope` bị hủy, khối ghi đang chờ vẫn chạy xong khi được mở (đếm từ 0 lên 1).
  - Chưa chạy thử: `BackHandler` cùng `LifecycleEventEffect` trong `EditorRoute` thật (đã có mẫu `BackHandler` ở `:feature:settings`, `SettingsRouteTest`); vẽ nét rồi ra nền (cần code của T-019); `Bitmap.copy` trên luồng chính rồi nén ở luồng nền; ghi thật khi tiến trình bị hệ thống dừng (chỉ kiểm trên máy thật, mục 4). Phương án dự phòng ở mục 3.4 chưa thử, vì phương án chính đã chạy.
- **Test có sẵn (`scripts/existing-tests.py`, 2026-12-03, chưa tính hai file T-019 tạo):** 691 test dùng tên hay tag của các file plan sửa; "Cần xem trước" 61, "Nên xem" 304. Phần lớn khớp vì từ chung (`frame`, `Failed`, `save`, `delete`, `refresh`, `open`) ở module khác mà plan không chạm. Đã đọc các test của `:feature:editor` và `:core:project` trong hai nhóm: `DefaultEditorRepositoryTest.frameImage_projectSizeWithBackground` (T-019 viết lại; plan này không đổi thêm); `EditorScreenTest.canvasRatio_kept`, `dark_titleUsesOnSurface`, `everyControl_reachable`, `currentFrame_visible`, `otherTool_selects`, `failed_showsMessageAndRetry`, `exportOff_noButton`, `small_exportIsIconWithLabel`, `EditorScreenScreenshotTest.drawingNoAd_landscape`, `drawingNoAd_dark` (giữ, chỉ đổi phần dựng); `EditorScreenTest.notBuiltControls_callComingSoon` (mục 3.5); `EditorRouteTest.frameFailed_showsMessage`, các test của `EditorViewModelTest` (giữ); 26 test của `DefaultProjectRepositoryTest` về `save`, `rename`, `duplicate`, `delete`, `refresh` (giữ nguyên, plan không đổi các hàm đó; mục 7).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** điểm 7, module core dùng chung: thêm hàm `saveCells` vào interface `ProjectRepository` của `:core:project` và cài nó. Đã xét các điểm khác: điểm 9 không chạm (không thêm khóa DataStore, không đổi `formatVersion`, không chuyển đổi dữ liệu cũ; tệp ô dùng đúng đường dẫn đã định từ T-001); điểm 4 không chạm (không sự kiện, không dữ liệu rời máy); điểm 3 và 2 không chạm (mục 3.3).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | Hai module code (`:core:project`, `:feature:editor`) và lớp giả trong test của `:feature:projects`, `:feature:settings`; đổi interface công khai `ProjectRepository`, `EditorRepository`, `EditorUiState.Ready` |
| B. Độ rõ của yêu cầu | 2 | Spec đã xác nhận nhưng còn câu hỏi ảnh hưởng cách làm: plan dựa trên bản nháp T-019 (câu hỏi 1), phạm vi ảnh thu nhỏ (câu hỏi 2), chữ của dòng phụ khi chưa lưu và khi lỗi (câu hỏi 3), mốc 25 hay 30 giây (câu hỏi 4), rời màn khi không lưu được (câu hỏi 5) |
| C. Khả năng kiểm chứng tự động | 3 | Vòng đời app và thời gian: tắt app đột ngột, ra nền, máy đầy chỉ kiểm trọn trên máy thật; test tự động phủ logic bằng đồng hồ ảo và Robolectric. Ticket cũng nêu tiêu chí C |
| D. Ảnh hưởng chéo | 2 | Sửa các file mà T-019 sửa (`EditorViewModel.kt`, `EditorScreen.kt`, `EditorUiState.kt`, kho màn vẽ, `FrameContent.kt`) và interface mà `:feature:projects`, `:feature:settings` đang dùng (chỉ thêm hàm, hành vi cũ giữ) |
| E. Độ mới của kỹ thuật | 2 | Lần đầu một feature ghi dữ liệu người dùng theo vòng đời (`LifecycleEventEffect`) và theo đồng hồ trong ViewModel; kỹ thuật phổ biến của Android. Mục 4.1 |
| **Tổng** | 12 | **Mức: Cao** |

Mức Cao vì chạm điểm chặn 7 và tổng 12; cần duyệt chéo. Ticket chấm sơ bộ Trung bình; plan không hạ điểm vì đây là nơi đầu tiên ghi dữ liệu người dùng từ màn vẽ, lỗi ở đây là mất bản vẽ.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: interface `ProjectRepository` và `DefaultProjectRepository` của `:core:project` (thêm một hàm; `save`, `rename`, `duplicate`, `delete` không đổi). Thay đổi có ích cho mọi app dùng `:core:project` phải được đề xuất về dự án mẫu nếu module này thuộc dự án mẫu; ghi vào mô tả PR (`docs/ops/from-app.md`). Bốn lớp giả cài `ProjectRepository` trong test của ba module được thêm hàm.
- Phụ thuộc vào T-019 (chưa duyệt, chưa merge): plan dùng `FrameContent`, `editedCells`, `packEdited`, `Mutex`, `onStroke`, `loadFrame(project, index, edited)`, tag `editor_canvas_area` theo bản nháp. Bản duyệt của T-019 đổi tên hay hình dạng các phần này thì mục 3.1, 3.2, 3.5, 4 của plan này phải sửa theo và tăng `version`. `scripts/plan-check.py` phải chạy lại sau khi T-019 merge, vì hai file "Sửa" của mục 3.2 do T-019 tạo.
- Task khác có thể xung đột: T-019 (cùng file, phải merge trước); T-021 (hoàn tác) bọc `commit`, cần gọi `markUnsaved()` khi hoàn tác; T-022, T-027, T-029 sửa `EditorViewModel.kt`, `EditorScreen.kt`; T-030 (thêm, xóa khung) cần `save(project)` có kiểm dự án còn tồn tại (câu hỏi 6) và xóa tệp ô; T-007 (quảng cáo rời màn) chèn sau hiệu ứng `Leave`; ticket nối màn Xuất dùng hiệu ứng `Export`.
- Đề xuất thứ tự chạy: sau T-019, trước T-021, T-022, T-030 và ticket nối màn Xuất. Không chạy cùng phiên với plan khác sửa `ProjectRepository.kt`.

## 7. Điều kiện dừng riêng

- Phải đổi `formatVersion`, `ProjectFormat`, `ProjectStore` hay `FileProjectStore` để tiêu chí đạt thì dừng: plan được chấm là không đổi định dạng và không chuyển đổi dữ liệu.
- Phải đổi hành vi của `save`, `rename`, `duplicate`, `delete` hay một test có sẵn của `DefaultProjectRepositoryTest` đỏ thì dừng: feature khác đang dựa vào các hàm đó.
- Code của T-019 trên nhánh chính khác bản nháp tới mức một bước của vòng ghi (mục 3.1) không làm được như đã viết (ví dụ không có dấu `dirty` theo ô, không có `Mutex`) thì dừng, không tự thiết kế lại.
- Một ảnh chuẩn có sẵn của `feature/editor` lệch thì dừng (quy tắc chung), không ghi lại.
- Lần ghi phải chạy ngoài `requestSave` (một đường thứ hai tới `repository.saveCells`) thì dừng.

## 8. Câu hỏi cho người duyệt

Câu 1 tới 6 cần người quyết trước khi duyệt. Các câu còn lại là lựa chọn của AI, ghi để người duyệt biết.

1. **Plan viết trên bản nháp của T-019.** T-019 chưa duyệt, code chưa có. Đề xuất: không duyệt plan này trước khi T-019 merge; sau đó đọc lại mục 3.1 và 3.2 theo code thật, chạy lại `scripts/plan-check.py` và `scripts/existing-tests.py`, sửa plan nếu lệch. Lỗi hiện tại của `plan-check.py` (chỉ gỡ được khi T-019 merge) ghi ở cuối mục này.
2. **Phạm vi ảnh thu nhỏ.** Bản nháp T-019 (câu hỏi 1 và 2) đề xuất chuyển sang T-020: ghi nét vào dự án, gọi `ProjectThumbnails.update` khi rời màn (plan T-004 giao cho T-019, T-020), và hình trong khung nhỏ của dòng thời gian. Ticket T-020 chỉ ghi KB-16. Đề xuất: (a) ghi nét vào dự án: làm ở đây, là lõi của KB-16; (b) `ProjectThumbnails.update` sau lần ghi khi quay lại và khi ra nền: làm ở đây, một lời gọi và một hàm kho, vì không có nó thẻ ở danh sách hiện ảnh cũ sau khi vẽ (projects KB-2); (c) hình trong khung nhỏ của dòng thời gian: không làm ở đây, cần một ticket riêng (vẽ ảnh nhỏ cho từng khung, ghi lại bốn ảnh chuẩn), vì thêm vào thì ticket vượt cỡ M. Người duyệt chọn khác ở (b) thì bỏ `updateThumbnail` khỏi mục 3.1, 3.2 và hai dòng test.
3. **Chữ của dòng phụ khi chưa lưu xong và khi lỗi.** Thiết kế chỉ có "Frame 12 / 48 · saved". Đề xuất: "· saving…" từ nét chưa lưu đầu tiên tới khi ghi xong (có thể hiện tới 25 giây), "· not saved" khi lần ghi gần nhất lỗi; tiếng Việt "đang lưu…", "chưa lưu"; cùng kiểu chữ và màu. Phương án khác: giữ "saved" cả khi đang chờ đồng hồ và chỉ đổi khi lỗi (ít nhấp nháy hơn, nhưng chữ "saved" khi đó không đúng). Sáu chuỗi mới ở mục 3.1 cần người viết nội dung xem lại.
4. **25 giây hay đúng 30 giây.** Spec: mất tối đa 30 giây công; màn Cài đặt ghi "Every 30 s". Đề xuất: lần ghi bắt đầu 25 giây sau nét chưa lưu đầu tiên, để cả việc nén và ghi xong trong 30 giây; không phải vòng lặp cố định 30 giây (không vẽ thì không ghi). Phương án khác: đúng 30 giây, khớp chữ ở Cài đặt nhưng có thể mất hơn 30 giây một chút khi app tắt đúng lúc đang ghi. Hằng số trong code, không qua Remote Config.
5. **Quay lại khi không lưu được.** Spec chỉ nói báo và giữ nét trên màn. Đề xuất: lần bấm đầu ở lại màn vẽ và báo "Couldn't save. Press back again to leave without saving."; lần bấm sau rời màn, bỏ phần chưa lưu. Phương án khác: hộp thoại hỏi "Leave without saving?" (cần thiết kế), hoặc không cho rời tới khi lưu được (người dùng kẹt khi máy đầy). "Export" khi không lưu được: không mở, chỉ báo.
6. **`save(project)` có sẵn vẫn không kiểm dự án còn tồn tại.** Plan T-018 (mục 6) ghi T-020 phải làm `save` trả `NOT_FOUND`. Đề xuất: T-020 thêm hàm mới `saveCells` có kiểm đó và không gọi `save`, nên không đổi hành vi của `save` mà `:feature:projects` đang dùng; ticket đầu tiên cho màn vẽ gọi `save` (thêm khung, layer) sẽ sửa `save`. Người duyệt muốn sửa `save` ngay thì thêm vào mục 3.1, 3.5 trước khi duyệt.
7. **Chạm `:core:project`** (điểm chặn 7): chỉ thêm một hàm, không đổi định dạng. Nếu `:core:project` là module của dự án mẫu thì thay đổi phải được đề xuất về dự án mẫu (`docs/ops/from-app.md`); AI hiểu module này do app Frameloop tạo (T-001), nhờ người duyệt xác nhận.
8. **Xoay máy cũng làm một lần ghi** (dựng lại activity đi qua `ON_STOP`). Đề xuất chấp nhận: lần ghi chỉ gồm ô chưa lưu, và ảnh thu nhỏ được vẽ lại; không phân biệt xoay máy với ra nền.
9. **Vòng ghi giữ `Mutex` của T-019 trong lúc ghi tệp**, nên đổi khung trong lúc đang ghi phải chờ (thường dưới một giây; máy chậm hay ô lớn có thể lâu hơn). Đề xuất chấp nhận ở ticket này; đo trên máy thật ở bước kiểm tay.
10. **Bộ nhớ khi chụp ô:** mỗi ô `dirty` được chép một bản (8 MB ở 1080p) trong lúc nén. Đề xuất chấp nhận (hiện một layer); T-027 xét lại khi có nhiều layer.
11. **Chạy thử** (mục 4.1) đã qua `scripts/check.sh` cho hiệu ứng vòng đời, đồng hồ ảo và `NonCancellable`. Phần chưa chạy thử được vì cần code của T-019: vẽ nét rồi ra nền, chụp ô trên luồng chính rồi nén ở luồng nền. Đề xuất: chạy thử phần này khi T-019 đã merge, cùng lúc đọc lại plan (câu hỏi 1).

Kết quả `scripts/plan-check.py docs/features/editor/plans/T-020-tu-luu-khoi-phuc.md` ngày 2026-12-03 trên `origin/main` 60bcbbc (hai lỗi, chỉ gỡ được khi T-019 merge, vì hai file do T-019 tạo; không lỗi nào khác):

```text
LỖI: feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt: plan sửa hoặc xóa, nhưng file chưa có trên nhánh chính.
LỖI: feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContentTest.kt: plan sửa hoặc xóa, nhưng file chưa có trên nhánh chính.
```

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ.
Đường làm nhanh (ADR-0048): tiêu đề "Làm nhanh YYYY-MM-DD, phiên bản plan N", ghi trong lần đẩy cuối của PR, sau rà soát độc lập và trước CI; Kết quả ghi "merge bằng PR này", Kết quả CI ghi "CI của PR này", bỏ dòng Cần người xem sáng nay, ghi việc cần người kiểm. -->
