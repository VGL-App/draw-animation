---
ticket: T-021
title: Hoàn tác, làm lại
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 8                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 26.8M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-021: HOÀN TÁC, LÀM LẠI

## 1. Tóm tắt

Thêm lịch sử thao tác của màn vẽ: mỗi nét vẽ xong thành một bước, nút hoàn tác bỏ bước gần nhất, nút làm lại vẽ lại bước vừa bỏ, giữ 50 bước trong một lần mở dự án. Lịch sử là một khung chung (`UndoHistory`, `EditorStep`) để các công cụ sau (tô, vùng chọn, khung, layer) đăng ký bước của mình; ticket này đăng ký bước của nét cọ. Mỗi bước nét giữ ảnh vùng bị nét phủ trước khi vẽ, nén PNG ở nền để 50 bước không tốn nhiều bộ nhớ. Kiểm bằng unit test so từng điểm ảnh trước và sau, test ViewModel, test màn hình với cử chỉ thật và một ảnh chuẩn mới.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-11, tiêu chí 1 | Khi bấm hoàn tác thì thao tác gần nhất bị bỏ, kể cả nét vẽ, tô màu, biến đổi vùng chọn, thêm hay xóa khung, thêm hay xóa layer; bấm liên tiếp thì lùi được ít nhất 50 bước trong một lần mở dự án (câu hỏi 11) | Hôm nay màn vẽ chỉ có một thao tác đổi tranh: nét cọ Pencil (T-019). Ticket này làm khung và bước của nét; tô (T-024), vùng chọn (T-025), layer (T-027), khung (T-030) đăng ký bước của mình vào khung này trong ticket của chúng (phạm vi ticket: "Khung thao tác để các công cụ sau đăng ký bước"). Lịch sử giữ đúng 50 bước; bước thứ 51 đẩy bước cũ nhất ra. Lịch sử sống theo ViewModel: còn sau khi xoay máy, mất khi rời màn vẽ hay khi hệ thống dừng app (câu hỏi 11: "không giữ sau khi rời màn vẽ"). Bước gần nhất có thể thuộc một khung khác khung đang mở: câu hỏi 1 ở mục 8 |
| KB-11, tiêu chí 2 | Khi bấm làm lại thì thao tác vừa hoàn tác được làm lại; khi đã có thao tác mới sau hoàn tác thì làm lại không còn | Bước vừa hoàn tác sang ngăn làm lại; một nét mới xóa cả ngăn làm lại |
| KB-11, tiêu chí 3 | Khi không còn gì để hoàn tác hay làm lại thì nút tương ứng mờ đi và không làm gì | `canUndo`, `canRedo` của `EditorUiState.Ready` (đã có từ T-018, hôm nay luôn `false`) theo lịch sử; nút tắt của Material mờ đi và không nhận bấm |

Thiết kế tham chiếu: `features/editor/design/README.md`; mọi ảnh trong `design/screens/` vẽ hai nút ở trạng thái bật, không có ảnh nào vẽ nút mờ. Plan không đổi bố cục, chỉ nối hai nút đã có.

ADR liên quan: ADR-0001 (chỉ `:feature:editor`), ADR-0019 (log), ADR-0029, ADR-0031.

## 3. Giải pháp

### 3.1. Cách làm

Mọi code mới nằm trong `:feature:editor`. Không ghi gì vào dự án, không thêm sự kiện phân tích, không thêm chuỗi (mô tả "Undo", "Redo" đã có).

**Khung lịch sử (gói `drawing/`).**

- `UndoHistory<T>(limit)`: Kotlin thuần, hai ngăn. `push(step)` thêm vào ngăn hoàn tác, xóa ngăn làm lại, và bỏ bước cũ nhất khi vượt `limit`. `peekUndo()`, `peekRedo()` trả bước trên cùng mà chưa chuyển; `undone()` chuyển bước trên cùng của ngăn hoàn tác sang ngăn làm lại, `redone()` chuyển ngược lại. `canUndo`, `canRedo`, `clear()`. Bước chỉ được chuyển ngăn sau khi đã áp xong, nên một bước không áp được thì lịch sử không đổi.
- `EditorStep`: giao diện mà mỗi công cụ cài cho thao tác của mình.
  - `frameId: FrameId?`: khung phải đang mở để áp bước; `null` cho bước của cả dự án (thêm, xóa khung hay layer của T-027, T-030).
  - `label: String`: tên ngắn cho log, ví dụ `stroke`. Không chứa mã khung, layer hay nội dung.
  - `suspend fun undo(frame: FrameContent?, codec: PatchCodec): Boolean` và `redo(...)`: áp lên khung đang mở; `false` khi khung không còn layer của bước, khi đó ViewModel bỏ bước khỏi lịch sử.
  - `suspend fun pack(codec: PatchCodec)`: nén phần ảnh bước đang giữ; mặc định không làm gì.
- `CellPatch`: ảnh một hình chữ nhật của một ô (`LayerCell`) ở một thời điểm, giữ ở một trong ba dạng: trống (ô chưa có ảnh), `Bitmap` thô, hay PNG `ByteArray`. `CellPatch.capture(cell, rect)` chép vùng bằng `Bitmap.createBitmap(source, x, y, w, h)`. `restore(cell, width, height, codec)` vẽ lại vùng bằng `Paint` có `PorterDuff.Mode.SRC` (thay điểm ảnh, không trộn); dạng trống thì xóa vùng bằng `clipRect` và `drawColor(TRANSPARENT, PorterDuff.Mode.CLEAR)`; ô chưa có ảnh thì tạo ảnh như `commit`. Sau `restore`, `cell.edited = true`: tranh đã khác bản đã cất, kể cả khi hoàn tác đưa ô về đúng như lúc đọc. `CellPatch` dùng lại được cho tô và vùng chọn.
- `PatchCodec`: `suspend fun packPatch(image: Bitmap): ByteArray`, `suspend fun unpackPatch(bytes: ByteArray): Bitmap?`. `EditorRepository` kế thừa giao diện này; `DefaultEditorRepository` nén và giải nén PNG trên `Dispatchers.Default`, như `packEdited` và `decodeCell` đang làm. Đi qua kho để test của ViewModel thay được bằng bản giả chạy trên đồng hồ ảo.
- `StrokeStep(frameId, layerId, stroke, before: CellPatch)`: bước của một nét.
  - Tạo bằng `FrameContent.commitStep(layerId, stroke): StrokeStep?` (hàm mở rộng trong `StrokeStep.kt`, đây là chỗ "bọc `FrameContent.commit`" mà plan T-019 ghi): tìm ô, tính vùng của nét, `CellPatch.capture`, rồi gọi `commit`; `commit` trả `false` thì trả `null`. `FrameContent.commit` không đổi.
  - Vùng của nét: hộp bao các điểm, nới mỗi phía `brush.sizePx / 2 + PATCH_MARGIN_PX` (2 điểm ảnh cho viền khử răng cưa), làm tròn ra ngoài, cắt theo canvas. Đường cong của `StrokeRasterizer` đi qua trung điểm các cặp điểm nên nằm trong hộp bao.
  - `undo`: `before.restore(...)`. `redo`: `frame.commit(layerId, stroke)` lần nữa; cùng nét trên cùng điểm ảnh cho cùng kết quả (mục 4.1 đã đo), nên không cần giữ ảnh sau nét.
  - `pack`: đổi `before` từ `Bitmap` thô sang PNG.

**Bộ nhớ.** Một vùng thô tốn 4 byte mỗi điểm ảnh: nét phủ cả canvas 1080 x 1920 là 8,3 MB, 50 bước như vậy là 415 MB. Vì thế mỗi bước được nén PNG ở nền ngay sau khi tạo: mục 4.1 đo được 141 KB cho một nét nguệch ngoạc phủ cả canvas, 31 KB cho một nét dài thường. Trong lúc chờ nén, bước giữ ảnh thô; hoàn tác lúc đó dùng luôn ảnh thô. Lựa chọn khác ở câu hỏi 2, mục 8.

**ViewModel.**

- `private val history = UndoHistory<EditorStep>(MAX_UNDO_STEPS)`, `MAX_UNDO_STEPS = 50`. `open()` gọi `history.clear()`.
- `onStroke`: thay `frame.commit(...)` bằng `frame.commitStep(...)`; có bước thì `history.push(step)`, cập nhật `canUndo`, `canRedo` cùng lúc tăng `revision`, rồi `viewModelScope.launch { step.pack(repository) }`. Điều kiện bỏ nét (công cụ khác cọ, khung khác, nét ngoài canvas) giữ nguyên.
- `onUndoClick()`, `onRedoClick()`: hàm thường. Không có gì để làm thì thoát ngay, không log. Có thì nối vào `historyJob`: job mới chờ job trước xong rồi mới chạy, nên hai lần bấm nhanh áp đúng thứ tự.
- Một lần áp bước (`applyStep`), với hoàn tác (làm lại tương tự):
  1. `step = history.peekUndo()`; không có thì thôi.
  2. `step.frameId` khác khung đang mở: chuyển sang khung đó như `onFrameClick` (ghi `KEY_FRAME`, `keepStrokes` khung đang rời, `showFrame`), chờ `frameJob` xong. Phần chung với `onFrameClick` tách thành một hàm riêng.
  3. Đọc lại trạng thái. Khung đang mở không phải khung của bước, hay `frame == null` (đọc lỗi, hay người dùng vừa chọn khung khác): dừng, lịch sử không đổi. Lỗi đọc đã phát `FrameFailed` như thường.
  4. `step.undo(frame, repository)`; `true` thì `history.undone()`, `false` thì bỏ bước khỏi ngăn. Tăng `revision`, cập nhật `canUndo`, `canRedo`.
  5. Log `info`: `Undo: <label>` hay `Redo: <label>`.
- Nét xong trong lúc `historyJob` còn chạy (ngón đang vẽ khi ngón khác bấm hoàn tác, và bước cần giải nén): nét được ghi sau khi job đó xong, bằng cách nối vào cùng chuỗi, để ảnh vùng cũ không đè lên nét mới. Không có job nào đang chạy thì `onStroke` chạy ngay như hôm nay.
- Bước của khung khác chạy được vì ảnh vùng gắn với mã khung và mã layer, không gắn với đối tượng `Bitmap`: khung đọc lại từ `editedCells` là đối tượng mới. Sau khi áp, ô mang `edited = true`, nên rời khung lần nữa thì `keepStrokes` nén lại ô và `editedCells` không giữ bản cũ.
- KDoc của `EditorViewModel` và `EditorUiState.Ready` ("Nothing can be undone yet") sửa theo.

**Màn hình.** `EditorScreen` thêm hai tham số `onUndo`, `onRedo` (mặc định `{}`, đặt cạnh `onExport`), truyền xuống `EditorTopBar`; hai nút gọi chúng thay cho `onComingSoon`. `EditorRoute` nối `viewModel::onUndoClick`, `viewModel::onRedoClick`. Bố cục, kích thước, tag không đổi. Chữ ký `EditorRoute` không đổi, nên `:app` không sửa.

**Lựa chọn của AI trong phạm vi plan:**

- Hoàn tác bấm được khi đang chọn công cụ nào cũng được.
- Chuyển khung, chọn công cụ, di chuyển và thu phóng canvas không phải là bước.
- Hệ thống dừng app rồi mở lại: ViewModel mới, lịch sử trống (khi có T-020 thì tranh còn, nhưng không lùi được các nét trước đó).

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/UndoHistory.kt` | `UndoHistory<T>` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/EditorStep.kt` | `EditorStep`, `PatchCodec` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CellPatch.kt` | `CellPatch`: chép, nén, vẽ lại một vùng của ô |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeStep.kt` | `StrokeStep`, `FrameContent.commitStep`, `PATCH_MARGIN_PX` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | Kế thừa `PatchCodec`; KDoc của hai hàm |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài `packPatch`, `unpackPatch` trên `Dispatchers.Default` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `history`, `historyJob`, `onUndoClick`, `onRedoClick`, `applyStep`; `onStroke` dùng `commitStep`; tách hàm chuyển khung; `open()` xóa lịch sử; KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | Chỉ KDoc của `Ready` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Tham số `onUndo`, `onRedo`; hai nút gọi chúng; `EditorRoute` nối ViewModel; bỏ chú thích "Nothing to undo yet" |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/UndoHistoryTest.kt` | Test JUnit thuần của mục 4 |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeStepTest.kt` | Test Robolectric `NATIVE` của mục 4 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository` cài `packPatch`, `unpackPatch` bằng PNG thật, chạy ngay trên luồng gọi; `holdPatch()`, `releasePatch()` giữ mọi lời gọi của hai hàm như `holdPack()`; `patchPacks` đếm lần nén. Vào commit test của bước 3 cùng khung rỗng của giao diện |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModelTest.kt` | Test mới của mục 4 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Test `patch_roundTrip`, `unpackPatch_notAnImage_null` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Phần dựng truyền `onUndo`, `onRedo` và đếm; test mới; `undoRedo_disabled` thêm câu (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Test mới của mục 4 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | `Screen()` nhận `canUndo`, `canRedo` (mặc định `true` như hôm nay); test `drawingNothingToUndo_light` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_drawing-nothing-to-undo_light.png` | Ảnh chuẩn mới: hai nút mờ |

Năm ảnh chuẩn có sẵn của `feature/editor/src/test/screenshots/` không được đổi: chúng dựng với `canUndo = true, canRedo = true` và plan không đổi bố cục. `FrameContent.kt`, `strings.xml` và `app/` không sửa. Nơi đọc tag `editor_undo`, `editor_redo`: chỉ `EditorScreenTest` (`grep -rn "editor_undo\|editor_redo" app scripts` không ra gì). Nơi cài `EditorRepository`: `DefaultEditorRepository` và `FakeEditorRepository`.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới; màn vẽ vẫn sau `feature_editor_enabled`.
- Quảng cáo: Không chạm.
- Sự kiện phân tích: Không chạm. Spec mục 6 không có sự kiện cho hoàn tác.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. `Bitmap`, `Canvas`, `BitmapFactory`, `PorterDuffXfermode` chỉ làm việc trong bộ nhớ, không cần quyền ở phiên bản nào từ 26 tới 36.
- **Thư viện và SDK:** Không thêm. Các lớp trên thuộc Android SDK; coroutine đã có trên classpath của module qua plugin `template.android.feature` (ViewModel hôm nay đã dùng).

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** ảnh vùng đi qua PNG rồi vẽ lại có đúng từng điểm ảnh trên CI không (mực nửa trong suốt được lưu dạng nhân sẵn alpha). Mục 4.1 đã đo trong phiên cloud: đúng từng điểm ảnh.
- **Điều kiện chuyển:** `StrokeStepTest.undo_afterPack_restoresExactPixels` hay `DefaultEditorRepositoryTest.patch_roundTrip` vẫn đỏ vì lệch điểm ảnh sau 2 lần sửa, trong khi `StrokeStepTest.undo_restoresExactPixels_redoRepeats` (ảnh thô) qua.
- **Cách làm thay:** `packPatch` không nén PNG mà chép nguyên điểm ảnh (`copyPixelsToBuffer` vào `ByteArray` có 8 byte đầu ghi rộng, cao), `unpackPatch` dựng lại bằng `copyPixelsFromBuffer`. Cùng file của mục 3.2, cùng test, cùng tiêu chí. Bộ nhớ khi đó là 4 byte mỗi điểm ảnh của vùng; ghi điều này vào nhật ký và mục Cần người xem, vì 50 nét phủ cả canvas 1080p sẽ tốn khoảng 415 MB.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Nút hoàn tác, làm lại khi bật thì gọi `onComingSoon` | Hai nút gọi `onUndo`, `onRedo` | Không test nào khẳng định hai nút bật gọi `onComingSoon`: `EditorScreenTest.notBuiltControls_callComingSoon` liệt kê 10 tag, không có `UNDO`, `REDO` | Giữ nguyên test đó. Test mới `undoRedo_callTheirCallbacks` (mục 4) |
| Nút tắt không nhận bấm | Không đổi | `EditorScreenTest.undoRedo_disabled` | Giữ mọi câu; thêm hai câu sau hai lần bấm lúc tắt: `assertEquals(0, undoCalls)`, `assertEquals(0, redoCalls)` |
| `canUndo`, `canRedo` luôn `false` trong ViewModel | Theo lịch sử | Không test nào của `EditorViewModelTest` đọc hai trường này | Test mới ở mục 4 |
| `onStroke` vẽ vào layer trên cùng, tăng `revision` thêm 1 ngay trong lời gọi, log `debug` đúng một dòng `Stroke: points=2`, bỏ nét của công cụ khác, khung khác, ngoài canvas | Không đổi: `commitStep` gọi `commit`, nén chạy ở job riêng và không log; `Undo`, `Redo` log ở mức `info` | `EditorViewModelTest.stroke_bumpsRevisionOnTopLayer`, `strokeIgnored_changesNothing`, `firstStroke_marksOnce`, `markAlreadySet_neverWritten`, `markFails_triedAgainOnlyOnNextOpening`, `lessonProject_marksToo` | Giữ |
| Rời khung thì nét được cất; mở lại khung chờ job nén của chính nó | Không đổi; hàm chuyển khung tách ra dùng chung, cùng thứ tự lệnh | `EditorViewModelTest.strokeThenTwoQuickFrames_keepsStroke`, `packingOneFrame_doesNotHoldAnother`, `layersEditedInTurn_allKept`, `frameClick_showsThatFrame`, `twoQuickFrames_lastWins`, `frameFails_dropsOldImageAndReports`, `failedFrame_clickedAgain_readsAgain` | Giữ |
| Mở dự án, cờ, `project_open`, khôi phục khung và công cụ | Không đổi; `open()` thêm `history.clear()` | `EditorViewModelTest.open_logsOnce`, `newViewModel_sameSavedState_keepsFrameAndTool`, `savedFrameGone_opensFirstFrame`, `flagTurnsOffWhileOpen_staysOpen` | Giữ |
| `FrameContent.commit` và cách vẽ nét | Không đổi, file không sửa | `FrameContentTest` (6 test), `EditorScreenScreenshotTest.drawingStrokes_light` | Giữ |
| Kho đọc khung, nén ô | Không đổi; thêm hai hàm | `DefaultEditorRepositoryTest.loadFrame_*`, `packThenLoad_roundTrips` | Giữ |
| Bố cục thanh tiêu đề, vùng chạm 48 dp của hai nút | Không đổi | `EditorScreenTest.everyControl_reachable`, `allControls_present`; bốn ảnh chuẩn `drawing-no-ad` | Giữ, ảnh không ghi lại |
| Nét, khung nhìn sau khi xoay máy; thông báo lỗi khung | Không đổi | `EditorRouteTest.recreate_keepsStrokeAndViewport_dropsUnfinished`, `recreate_keepsFrameAndTool`, `frameFailed_showsMessage`; `EditorCanvasGestureTest.frameChangesMidStroke_dropsStroke` | Giữ |

`scripts/existing-tests.py` liệt kê 55 test "Cần xem trước" và 186 test "Nên xem". Phần lớn khớp chỉ vì các từ chung `frame`, `Ready`, `Loading`, `Failed`, `open` và thuộc module khác (`core/ads`, `feature/export`, `feature/onboarding`, `feature/projects`, `feature/sample`, `feature/settings`, `app`); plan không sửa file nào của các module đó. 38 test của `feature/editor` trong hai nhóm đã đọc và nằm trong bảng trên (các test không nêu tên thuộc cùng dòng với lớp của chúng: không câu nào đổi).

## 4. Kiểm thử

Khung rỗng của bước 3: các lớp và hàm mới có chữ ký đúng, `UndoHistory` không giữ gì, `commitStep` gọi `commit` rồi trả `null`, `onUndoClick` và `onRedoClick` rỗng, hai nút gọi `onComingSoon` như cũ, `packPatch` trả mảng rỗng, `unpackPatch` trả `null`.

Dữ liệu chung: `StrokeStepTest` dùng khung 200 x 400 hai layer và cọ rộng 8 như `FrameContentTest`; nét `line()` từ (20, 100) tới (180, 100). `EditorViewModelTest` dùng `line()` có sẵn, từ (100, 100) tới (300, 300), trên canvas 1080 x 1920. "Đúng từng điểm ảnh" nghĩa là `Bitmap.sameAs` với bản chép lấy trước.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-11, tiêu chí 1 và 2: khung lịch sử | Unit test (JUnit thuần) | `UndoHistoryTest.pushUndoRedo_movesStepBetweenSides`: push a, b; `peekUndo()` là b; sau `undone()` thì `peekUndo()` là a, `peekRedo()` là b; sau `redone()` thì trở lại |
| KB-11, tiêu chí 2: thao tác mới xóa làm lại | Unit test | `UndoHistoryTest.pushAfterUndo_dropsRedo`: push a, b, `undone()`, push c: `canRedo` sai, `peekUndo()` là c, rồi a. Đối chứng trong test: ngay trước push c, `canRedo` đúng |
| KB-11, tiêu chí 1: 50 bước | Unit test | `UndoHistoryTest.limit_dropsOldest`: `limit = 50`, push 1 tới 51; lùi được đúng 50 lần, lần lượt 51 về 2; sau đó `canUndo` sai |
| KB-11, tiêu chí 3 | Unit test | `UndoHistoryTest.empty_nothingToUndoOrRedo`: `peekUndo()`, `peekRedo()` là `null`, `canUndo`, `canRedo` sai. Đối chứng: sau một push thì `canUndo` đúng |
| KB-11, tiêu chí 1 và 2: nét, ảnh thô | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_restoresExactPixels_redoRepeats`: layer trên đã có một nét mực 50% và một nét mực đặc; chép `before`; `commitStep(line cắt qua hai nét đó, mực 37%)` trả bước; chép `after`; ảnh khác `before`; `undo` trả `true`, ảnh đúng từng điểm ảnh như `before`; `redo` trả `true`, ảnh đúng từng điểm ảnh như `after` |
| KB-11, tiêu chí 1: nét, sau khi nén | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_afterPack_restoresExactPixels`: như trên, gọi `step.pack(codec)` với codec PNG thật trước `undo`; codec đếm được 1 lần nén và 1 lần giải nén; ảnh đúng từng điểm ảnh như `before` |
| KB-11, tiêu chí 1: ô chưa có ảnh | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_emptyCell_clearsStroke_marksEdited`: ô `bitmap = null`; `commitStep(line())`; test đặt `edited = false`; `undo`: mọi điểm ảnh của ô trong suốt (`sameAs` ảnh trống cùng cỡ), `edited` đúng. Đối chứng: trước `undo`, điểm (100, 100) là mực |
| Vùng giữ đúng cỡ nét | Unit test Robolectric `NATIVE` | `StrokeStepTest.patch_coversStrokeOnly`: `commitStep(line())` giữ vùng trái 14, trên 94, phải 186, dưới 106; nét sát mép (điểm (-10, 5) tới (30, 5)) thì vùng cắt về 0 ở trái và trên |
| Nét không vào tranh thì không thành bước | Unit test Robolectric `NATIVE` | `StrokeStepTest.commitStep_nothingDrawn_noStep`: nét ngoài canvas, và layer không có trong khung: trả `null`, ô không đổi. Đối chứng: `line()` trên layer có thật trả bước |
| Layer khác không bị chạm | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_otherLayerUntouched`: layer dưới tô đỏ; vẽ và hoàn tác trên layer trên; layer dưới đúng từng điểm ảnh như trước, `edited` của nó sai |
| Bước mà khung không còn layer | Unit test Robolectric `NATIVE` | `StrokeStepTest.undo_layerGone_false`: `undo` trên một khung không có layer của bước trả `false`, không ném lỗi |
| Nén và giải nén của kho | Unit test Robolectric `NATIVE` | `DefaultEditorRepositoryTest.patch_roundTrip`: ảnh 64 x 48 có điểm đặc, điểm nửa trong suốt, điểm trống; `unpackPatch(packPatch(ảnh))` `sameAs` ảnh gốc. `unpackPatch_notAnImage_null`: `byteArrayOf(1, 2, 3)` trả `null`; đối chứng là test trên |
| KB-11, tiêu chí 3: nút theo lịch sử | Unit test ViewModel | `EditorViewModelTest.stroke_enablesUndo`: mới mở thì `canUndo`, `canRedo` sai; sau `onStroke` thì `canUndo` đúng, `canRedo` sai |
| KB-11, tiêu chí 1 | Unit test ViewModel | `EditorViewModelTest.undo_removesStroke_enablesRedo`: `onStroke(line())`, điểm (200, 200) của ô là mực; `onUndoClick()`, chạy hết việc: điểm đó trong suốt, `revision` là 2, `canUndo` sai, `canRedo` đúng, log `info` có `Undo: stroke` |
| KB-11, tiêu chí 2 | Unit test ViewModel | `EditorViewModelTest.redo_bringsStrokeBack`: tiếp sau hoàn tác, `onRedoClick()`: điểm (200, 200) là mực, `canUndo` đúng, `canRedo` sai, log có `Redo: stroke` |
| KB-11, tiêu chí 2 | Unit test ViewModel | `EditorViewModelTest.strokeAfterUndo_dropsRedo`: nét A, hoàn tác (đối chứng: `canRedo` đúng), nét B: `canRedo` sai; `onRedoClick()` không đổi `revision` |
| KB-11, tiêu chí 1: 50 bước | Unit test ViewModel | `EditorViewModelTest.fiftyStrokes_allUndone`: 50 nét ngang ở y = 100, 120, ...; 50 lần `onUndoClick()`: ô `sameAs` ảnh trống, `canUndo` sai, `canRedo` đúng. `fiftyOneStrokes_oldestStays`: 51 nét, 50 lần hoàn tác: `canUndo` sai, điểm của nét đầu vẫn là mực, điểm của nét thứ hai trong suốt |
| KB-11, tiêu chí 3: không làm gì | Unit test ViewModel | `EditorViewModelTest.nothingToUndo_changesNothing`: mới mở, `onUndoClick()`, `onRedoClick()`: `revision` 0, không dòng log `Undo` hay `Redo`, kho không được gọi đọc khung thêm. Đối chứng: sau một nét, `onUndoClick()` đổi `revision` |
| Bước của khung khác (câu hỏi 1) | Unit test ViewModel | `EditorViewModelTest.undo_strokeOfAnotherFrame_opensItAndUndoes`: nét ở khung 1, `onFrameClick(4)`, `onUndoClick()`: `frameIndex` 0, `frame` là `contentOf(0)`, điểm (200, 200) trong suốt, `canRedo` đúng. Rồi `onFrameClick(4)`, `onRedoClick()`: về khung 1, điểm đó là mực |
| Khung của bước đọc lỗi | Unit test ViewModel | `EditorViewModelTest.undo_frameFails_keepsStep`: nét ở khung 1, sang khung 5, `failFrames = setOf(0)`, `onUndoClick()`: có `FrameFailed`, `canUndo` vẫn đúng, `canRedo` sai. Bỏ lỗi, `onUndoClick()` lần nữa thì nét mất |
| Người dùng chọn khung khác giữa chừng | Unit test ViewModel | `EditorViewModelTest.undo_otherFramePickedMeanwhile_keepsStep`: nét ở khung 1, sang khung 5, `hold(0)`, `onUndoClick()`, `onFrameClick(7)`, `release(0)`: `frameIndex` 7, `canUndo` đúng, nét ở `contentOf(0)` còn |
| Hai lần bấm nhanh | Unit test ViewModel | `EditorViewModelTest.undoTwiceQuickly_inOrder`: nét A, nét B, chạy hết việc (đã nén: `patchPacks` là 2); `holdPatch()`; hai lần `onUndoClick()`; `releasePatch()`: cả hai nét mất, `canUndo` sai; hai lần `onRedoClick()`: ô `sameAs` bản chép sau nét B |
| Nét xong khi đang hoàn tác | Unit test ViewModel | `EditorViewModelTest.strokeWhileUndoRuns_committedAfter`: nét A, nét B, chạy hết việc; `holdPatch()`; `onUndoClick()`; `onStroke(nét C cắt qua B)`; `releasePatch()`: điểm riêng của B trong suốt, điểm của C (cả chỗ cắt B) là mực, `canRedo` sai, lùi được đúng 2 lần nữa |
| Hoàn tác trước khi nén xong | Unit test ViewModel | `EditorViewModelTest.undoBeforePacked_usesRawPatch`: `holdPatch()` trước nét; nét; `onUndoClick()`, chạy hết việc khi cổng còn giữ: nét mất. `releasePatch()` sau đó không đổi tranh |
| Hoàn tác ở khung đã cất | Unit test ViewModel | `EditorViewModelTest.undo_marksCellEdited`: nét ở khung 1, sang khung 5, chạy hết việc; test đặt `edited = false` cho ô của `contentOf(0)` (kho thật trả ô mới chưa có dấu); `onUndoClick()`: ô đó `edited` đúng |
| Mở lại xóa lịch sử | Unit test ViewModel | `EditorViewModelTest.openAgain_clearsHistory`: nét (đối chứng: `canUndo` đúng), `open()`, chạy hết việc: `canUndo`, `canRedo` sai |
| KB-11, tiêu chí 3: nút mờ không nhận bấm | Compose UI test | `EditorScreenTest.undoRedo_disabled` (có sẵn, thêm câu ở mục 3.5) |
| KB-11: nút bật gọi đúng hàm | Compose UI test | `EditorScreenTest.undoRedo_callTheirCallbacks`: `canUndo = true, canRedo = true`; bấm `editor_undo`: `undoCalls` 1, `redoCalls` 0; bấm `editor_redo`: `redoCalls` 1; `comingSoonCalls` 0 |
| KB-11, cả ba tiêu chí trên màn thật | Compose UI test (`EditorRouteTest`, ViewModel thật, kho giả) | `EditorRouteTest.undoRedo_onCanvas`: mới mở, hai nút tắt; kéo một nét qua giữa canvas (`dragTo`, `up`): màu tại `onScreen(540, 960)` là `INK`, `editor_undo` bật, `editor_redo` tắt; bấm `editor_undo`: màu là `WHITE`, `editor_undo` tắt, `editor_redo` bật; bấm `editor_redo`: màu là `INK` |
| Lịch sử còn sau khi xoay máy | Compose UI test | `EditorRouteTest.recreate_keepsHistory`: một nét, `scenario.recreate()` và đặt lại nội dung như test có sẵn: `editor_undo` bật; bấm: màu tại giữa nét là `WHITE` |
| KB-11, tiêu chí 3: nút mờ | Screenshot test, khung `en-w411dp-h891dp-xxhdpi` | `EditorScreenScreenshotTest.drawingNothingToUndo_light` ghi `"src/test/screenshots/EditorScreen_drawing-nothing-to-undo_light.png"`: `canUndo = false, canRedo = false` |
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
| Bộ nhớ thật khi lịch sử đầy | Kiểm tra thủ công (máy thật: khác, giới hạn bộ nhớ của app chỉ có trên máy; Robolectric không có) | Trên bản staging, dự án 1080p: vẽ 50 nét nguệch ngoạc phủ gần cả canvas, liên tục; bấm hoàn tác 50 lần, rồi làm lại 50 lần. App không dừng, tranh về trống rồi đủ lại |
| Ảnh chuẩn mới đúng ý | Kiểm tra thủ công (người: xem ảnh chuẩn) | Mở `EditorScreen_drawing-nothing-to-undo_light.png`: hai nút hoàn tác, làm lại mờ hơn nút quay lại, các phần khác như `EditorScreen_drawing-no-ad_light.png` |

Không viết tệp kịch bản emulator: mọi tiêu chí đã có test tự động trên JVM với cử chỉ thật, và năm tệp kịch bản hiện có đã dùng hết ngân sách thời gian của `device-session` (bản nháp plan T-020 ghi 1300 giây).

Hai lời gọi song song lên cùng lịch sử (hai lần bấm, nét trong lúc hoàn tác) có test riêng ở bảng trên.

**Ngoại lệ viết test trước:**

- `drawingNothingToUndo_light` qua ngay trên khung rỗng vì chưa có ảnh chuẩn và `canUndo` đã nối với nút từ T-018; ảnh được ghi ở bước 4 và người xem (dòng cuối của bảng).
- `EditorScreenTest.undoRedo_disabled` qua ngay cả sau khi thêm câu, vì nút tắt không gọi gì; đối chứng của nó là `undoRedo_callTheirCallbacks`.
- `UndoHistoryTest.empty_nothingToUndoOrRedo`, `StrokeStepTest.undo_layerGone_false` và `EditorViewModelTest.nothingToUndo_changesNothing` có phần qua trên khung rỗng; mỗi test có câu đối chứng ghi trong bảng để đỏ đúng lý do.
- KDoc và chú thích: không có test.

### 4.1. Chạy thử

- **Đã chạy thử:** chép vùng bằng `Bitmap.createBitmap(source, x, y, w, h)`, nén PNG, giải nén, vẽ lại bằng `PorterDuff.Mode.SRC`, xóa vùng bằng `PorterDuff.Mode.CLEAR`, vẽ lại nét bằng `StrokeRasterizer`; test tạm `PatchTrialTest` (3 test, Robolectric `NATIVE`, không commit) trong `feature/editor`, ngày 2026-12-04, trên c2fad56, trong phiên cloud.
- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests '*PatchTrialTest*'`. `scripts/check.sh` với test tạm trong cây: chưa có kết quả.
- **Kết quả:** Chạy thử: chưa chạy xong (chưa có lần `scripts/check.sh` nào chạy xong với test tạm trong giới hạn thời gian của phiên soạn plan; câu hỏi 5 ở mục 8). Phần đã thấy:
  - Lệnh Gradle riêng: 3 test qua, 0 lỗi (phiên chính đã đọc tệp kết quả `TEST-...PatchTrialTest.xml` của lần chạy lúc 13:01 UTC: 3 test, 0 lỗi, hai dòng số đo dưới đây). Canvas 1080 x 1920 đã có ba nét (mực 50%, mực đặc, mực có alpha riêng 0x80 ở 37%), vẽ thêm một nét mực 37% rộng 30 cắt qua: vẽ lại vùng bằng ảnh thô đúng từng điểm ảnh (`sameAs`); vẽ lại nét lần nữa đúng từng điểm ảnh như lần đầu; vẽ lại vùng bằng ảnh đã qua PNG cũng đúng từng điểm ảnh. Ô trống: xóa vùng đưa ảnh về đúng ảnh trống.
  - Số đo: vùng 834 x 684 của nét trên là 2 281 824 byte thô, 31 169 byte PNG. Cả canvas có một nét nguệch ngoạc 40 đoạn, rộng 24: 8 294 400 byte thô, 140 736 byte PNG, nén mất 84 ms trên máy của phiên (không phải máy thật).
  - Phương án dự phòng ở mục 3.4 chưa thử.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module, nhưng nhiều phần: bốn file mới ở `drawing/`, kho, ViewModel, màn hình; giao diện `EditorRepository` và chữ ký `EditorScreen` thêm hàm, tham số |
| B. Độ rõ của yêu cầu | 1 | Spec `confirmed`, câu hỏi 11 đã trả lời. AI phải tự đề xuất hai điều spec không nói: bước của khung khác, và giới hạn đúng 50 (mục 8) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test tự động; còn bộ nhớ trên máy thật và một ảnh chuẩn cần người xem |
| D. Ảnh hưởng chéo | 2 | Không chạm ngoài module, nhưng sửa `EditorViewModel.kt`, `EditorScreen.kt`, `EditorRepository.kt`, `Fakes.kt` mà plan T-020 (nháp, PR #70) cũng sửa |
| E. Độ mới của kỹ thuật | 2 | Lịch sử thao tác và chép, vẽ lại vùng ảnh chưa có trong dự án; kỹ thuật phổ biến. Đã chạy thử ở mục 4.1 |
| **Tổng** | 8 | **Mức: Trung bình** |

Ticket chấm sơ bộ `low`; plan ra Trung bình vì D và E.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: Không có ngoài `:feature:editor`.
- Task khác có thể xung đột:
  - **T-020 (tự lưu, plan nháp ở PR #70, chưa merge).** Plan này không dựa vào code nào của T-020. Các điểm hai plan chạm nhau:
    - Cùng sửa `EditorViewModel.kt`, `EditorUiState.kt`, `EditorScreen.kt`, `EditorRepository.kt`, `DefaultEditorRepository.kt`, `Fakes.kt`, `EditorViewModelTest.kt`, `EditorRouteTest.kt`, `EditorScreenTest.kt`, `EditorScreenScreenshotTest.kt`, `DefaultEditorRepositoryTest.kt`. Không cùng tạo file nào. Hai plan không chạy cùng danh sách mà không xếp thứ tự; task sau gộp trên code của task trước.
    - Bản nháp T-020 ghi "T-021 bọc `commit`, cần gọi `markUnsaved()` khi hoàn tác". Trên nhánh chính chưa có hàm đó. Plan này để lại đúng một chỗ cho nó: cuối `applyStep`, sau khi bước đã áp, cùng chỗ tăng `revision`; ô vừa đổi mang `edited = true`. T-020 chạy sau thì nối lời gọi đánh dấu chưa lưu vào chỗ đó và vào `onStroke` như nó đã định. T-020 chạy trước thì phiên của T-021 nối lời gọi đó theo ADR-0029 và ghi vào nhật ký; plan này khi đó cần đọc lại trước khi duyệt.
    - Bản nháp T-020 thêm `FrameContent.snapshotDirty()` và viết trên bản nháp cũ của T-019 (plan T-019, mục 6). Plan này không sửa `FrameContent.kt`, và chỉ đọc, ghi `LayerCell.edited`, `LayerCell.bitmap` như code thật.
    - Hoàn tác có thể tự chuyển khung (câu hỏi 1). T-020 lưu khi rời khung thì đường chuyển khung của `applyStep` đi qua cùng hàm chuyển khung với `onFrameClick`, nên T-020 chỉ cần nối một chỗ.
    - Kho của T-020 thêm `pack`; plan này thêm `packPatch`, `unpackPatch`. Tên không trùng.
    - Dòng trạng thái "saved" của thanh tiêu đề là việc của T-020; plan này không chạm.
  - T-022 (cọ, tẩy): tẩy và cọ mới đi qua `commitStep` thì tự có bước; cọ có nét rộng hơn hộp bao (bóng, vệt) phải tính lại vùng của `StrokeStep`.
  - T-024 (tô), T-025 (vùng chọn): cài `EditorStep` bằng `CellPatch` trước và sau, đẩy vào `history` qua cùng đường với `onStroke`.
  - T-027 (layer), T-030 (khung): cài `EditorStep` với `frameId = null`; xóa khung hay layer phải giữ các ô của nó trong bước để lấy lại được (KB-9: "xóa khung thì có thể lấy lại bằng hoàn tác"), và bước nét của khung đã xóa chỉ được áp sau khi bước xóa đã hoàn tác, điều mà thứ tự của lịch sử bảo đảm. T-027 đổi `activeLayerId`: `StrokeStep` đã giữ mã layer của riêng nó.
  - T-059 (hình trong khung nhỏ): hoàn tác đổi tranh, nên nó vẽ lại khung nhỏ theo `revision`.
- Đề xuất thứ tự chạy: sau T-019 (đã merge). Với T-020: chạy T-020 trước, rồi T-021, vì T-020 đang sửa lỗi mất tranh (plan T-019, câu hỏi 1) và có trước sẽ cho T-021 nối luôn việc đánh dấu chưa lưu. Chạy T-021 trước cũng được; khi đó plan T-020 đọc lại theo code của T-021.

## 7. Điều kiện dừng riêng

- Một trong năm ảnh chuẩn có sẵn của `feature/editor` lệch thì dừng, không ghi lại.
- Phải ghi vào thư mục dự án hay sửa một module `:core:*` để một tiêu chí đạt thì dừng.
- Phải đổi `FrameContent.commit` hay `StrokeRasterizer` để hoàn tác đúng từng điểm ảnh thì dừng: nét đã vẽ của người dùng không được đổi hình vì ticket này.

## 8. Câu hỏi cho người duyệt

**Cần người quyết:**

1. **Bấm hoàn tác khi bước gần nhất nằm ở khung khác khung đang mở thì sao?** Spec không nói. Ví dụ: vẽ ở khung 3, sang khung 7, bấm hoàn tác. Đề xuất của AI: app tự mở khung 3 và bỏ nét đó ngay trong một lần bấm, để người dùng thấy cái vừa mất. Phương án khác: (b) lần bấm đầu chỉ mở khung 3, lần sau mới bỏ nét; (c) lịch sử riêng cho từng khung, nút chỉ lùi các bước của khung đang mở. Plan viết theo đề xuất; chọn (b) hay (c) thì plan cần phiên bản mới.
2. **Giữ ảnh vùng nén PNG ở nền, hay giữ thô với trần bộ nhớ?** Đề xuất của AI: nén PNG (mục 3.1), luôn đủ 50 bước; đổi lại có thêm việc nền và bước giải nén khi hoàn tác. Phương án khác: giữ ảnh thô, đặt trần (ví dụ 64 MB) và bỏ bước cũ nhất khi vượt; code gọn hơn, nhưng khi người dùng vẽ nhiều nét phủ cả canvas thì lùi được ít hơn 50 bước, trái tiêu chí 1 của KB-11 nếu spec không sửa.
3. **Giới hạn đúng 50 bước?** Spec ghi "ít nhất 50". Đề xuất của AI: giữ đúng 50, bước cũ nhất tự rơi; muốn nhiều hơn thì đổi một hằng số.
4. **Thứ tự với T-020:** đề xuất chạy T-020 trước, rồi T-021 (mục 6). Khi đó plan này cần đọc lại theo code của T-020 trước khi duyệt. Anh chọn thứ tự.
5. **Chạy thử bằng `scripts/check.sh` chưa xong (mục 4.1).** Tiêu chí E là 2, nên quy tắc đòi chạy thử bằng đúng `scripts/check.sh`; phiên soạn plan chỉ kịp chạy xong lệnh Gradle riêng của test tạm (3 test qua). Đề xuất: trước khi duyệt, một phiên chạy lại test tạm của mục 4.1 bằng `scripts/check.sh` trên nhánh chính và ghi kết quả vào mục 4.1; chưa có kết quả đó thì chưa duyệt.

**Điểm của rà soát độc lập (2026-12-04) chưa sửa vào plan vì hết 45 phút soạn plan; cần sửa trong plan trước khi duyệt:**

6. **Chặn: mục 4.1 chưa có kết quả `scripts/check.sh`** (cùng câu hỏi 5; `docs/ops/pre-run-review.md`, mục 2.3).
7. **Nên sửa: `applyStep` bước 2 và 3 mâu thuẫn với test `undo_frameFails_keepsStep`.** Sau lần đọc lỗi, trạng thái đã là khung của bước với `frame == null`; lần bấm sau thấy "cùng khung" nên không đọc lại, và câu "bấm lần nữa thì nét mất" không đạt được. Đề xuất: bước 2 chuyển hay đọc lại khi khác khung hoặc `frame == null` (như điều kiện của `onFrameClick`), và chờ `frameJob` khi khung của bước đang được đọc.
8. **Nên sửa: mục 4 thiếu test "hoàn tác khi khung của bước đang đọc".** Nét ở khung 1, sang khung 5, quay lại khung 1 với `hold(0)`, bấm hoàn tác; sau `release(0)` nét phải mất.
9. **Nên sửa: mục 4 thiếu test hoàn tác khi job nén của `keepStrokes` đang chạy** (`holdPack()` có sẵn). Đề xuất `undo_whileFramePacking_waitsThenUndoes`: nét ở khung 1, `holdPack()`, sang khung 5, `onUndoClick()`, `releasePack()`: về khung 1, nét mất.
10. **Nên sửa: `UndoHistory` thiếu hàm bỏ bước.** `applyStep` bước 4 ghi "`false` thì bỏ bước khỏi ngăn", nhưng API chỉ có `push`, `peek*`, `undone`, `redone`, `clear`. Đề xuất: thêm `dropUndo()`, `dropRedo()` kèm test ở `UndoHistoryTest`.
11. **Nên sửa: `open()` không nói gì về `historyJob`.** Một `applyStep` đang chờ giải nén sẽ gọi `history.undone()` trên lịch sử vừa `clear()`. Đề xuất: `open()` hủy `historyJob`; mở rộng `openAgain_clearsHistory` với `holdPatch()`.
12. **Nên sửa: log `Undo`, `Redo` ở mức `info`.** `EditorViewModel.onStroke` ghi nét ở `debug` để không đẩy log khác khỏi báo cáo crash; 50 lần hoàn tác gặp đúng vấn đề đó. Đề xuất: dùng `debug`, sửa câu của `undo_removesStroke_enablesRedo` theo.
13. **Nên sửa: khung rỗng của bước 3 chưa nói `onStroke` xử lý `commitStep` trả `null` thế nào.** Đề xuất: khung rỗng giữ `onStroke` gọi `commit` như hôm nay, để `stroke_bumpsRevisionOnTopLayer`, `firstStroke_marksOnce` không đỏ ở commit test.
14. **Nên sửa: nét xong khi `historyJob` còn chạy chưa nói kiểm lại khung.** Hoàn tác có thể tự chuyển khung, nên nét bị hoãn phải kiểm lại `frameId` và công cụ lúc chạy. Đề xuất: thêm test nét hoãn trong lúc hoàn tác chuyển khung thì bị bỏ; mục 3.5 dòng `onStroke` thêm "khi không có `historyJob`".
15. **Câu hỏi thêm của rà soát:** trong lúc hoàn tác phải tự mở khung khác (câu hỏi 1) mà khung đọc chậm hay lỗi, nút vẫn bật và lần bấm không có phản hồi; có cần thông báo ngoài `FrameFailed` không?
16. **Ghi chú của rà soát:** test bước của khung khác chỉ chạy trên kho giả (`loadFrame` trả cùng một đối tượng), nên thêm một test đường thật `packEdited`, `loadFrame`, `undo`, `sameAs`; thêm test nét phủ cả canvas để chặn `Bitmap.createBitmap` trả chính ảnh nguồn; KB-11 chưa đạt đủ sau ticket này (tô, vùng chọn, khung, layer thuộc ticket sau).

**Lựa chọn của AI, để biết, không cần trả lời:**

- Lịch sử mất khi hệ thống dừng app ở nền rồi mở lại, không chỉ khi rời màn vẽ.
- Chuyển khung, đổi công cụ, di chuyển và thu phóng canvas không tính là bước.
- Không thêm sự kiện phân tích và không thêm chuỗi.
- Ảnh chuẩn mới cho nút mờ không có ảnh thiết kế tương ứng; dùng màu nút tắt mặc định của Material.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:**
- **Người duyệt:**
- **Ghi chú:**

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ.
Đường làm nhanh (ADR-0048): tiêu đề "Làm nhanh YYYY-MM-DD, phiên bản plan N", ghi trong lần đẩy cuối của PR, sau rà soát độc lập và trước CI; Kết quả ghi "merge bằng PR này", Kết quả CI ghi "CI của PR này", bỏ dòng Cần người xem sáng nay, ghi việc cần người kiểm. -->
