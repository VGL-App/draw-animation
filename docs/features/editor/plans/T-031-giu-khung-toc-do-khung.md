---
ticket: T-031
title: Giữ khung và tốc độ khung
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 8                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 17.6M        # trung vị cỡ M của scripts/token-usage.py estimate (26 task); ticket ghi S nhưng phạm vi thật cỡ M (mục 5, A)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at: 2026-12-20
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-031: GIỮ KHUNG VÀ TỐC ĐỘ KHUNG

## 1. Tóm tắt

Chip tốc độ khung của dòng thời gian mở bảng "Frame rate" (6, 8, 12, 15, 24, 30 và dòng thời lượng); chọn một mức thì `project.frameRate` đổi ngay và được ghi vào `project.json` ở vòng tự lưu sau, như cài đặt onion skin của T-029. Nút giữ khung trên thanh chọn nhiều của T-030 mở bảng "Hold frame" (1× đến 4×) cho các khung đang chọn; chọn một mức đi qua `commitFrames` của T-030: một bước hoàn tác `FramesStep` đổi `hold` của các khung đó, chế độ chọn và bảng đóng như mọi thao tác khung của T-030, danh sách khung ghi bằng `saveFramesOf`/`saveFrames` của T-030 (không có hàm ghi riêng). Phát theo giữ khung là việc của T-035; T-031 lưu đúng `hold` và tính nó vào dòng thời lượng. Cả plan đã chạy thử trên nhánh `trial/T-031-giu-khung`, gộp nhánh thử của T-030 (mục 4.1).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-9 | Khi chạm chip tốc độ khung thì bảng "Frame rate" mở với các mức 6, 8, 12, 15, 24, 30 khung/giây và dòng thời lượng (ví dụ "12 frames per second · 48 frames play in 4.0 s"); chọn một mức thì tốc độ của dự án đổi ngay. | Bảng ở đáy (`EditorSheet.FRAME_RATE`, `SheetFrame` có nút đóng như thiết kế). Sáu mức là `FrameRate.entries` có sẵn của `:core:project`, mức đang dùng nổi (`primaryContainer`). Dòng thời lượng: số khung, và số giây = tổng `hold` của mọi khung / fps, một chữ số thập phân (câu hỏi 2); với mọi khung giữ 1× thì đúng ví dụ của spec. "Đổi ngay": `project.frameRate` trong `UiState` đổi lúc chạm, chip của dòng thời gian hiện mức mới, bảng vẫn mở; ghi đĩa ở vòng tự lưu kế tiếp hay lúc Back, Export, ra nền. Không phải một bước hoàn tác (câu hỏi 1). |
| KB-9 | Khi bấm giữ khung trên thanh chọn nhiều thì bảng "Hold frame" mở với các mức 1×, 2×, 3×, 4× cho các khung đang chọn. | Nút `timer` của thanh chọn (T-030, `EditorTestTags.FRAMES_HOLD`, đang gọi `onComingSoon`) mở `EditorSheet.HOLD`. Bảng có dòng "The 4 selected frames stay on screen for" (theo số khung chọn), bốn mức, dòng "A held frame plays longer without drawing it again.". Mức nổi là mức chung của các khung chọn; các khung chọn giữ khác nhau thì không mức nào nổi (câu hỏi 3). Chạm một mức: mọi khung chọn có `hold` đó, một bước hoàn tác; như mọi thao tác khung của T-030 (`applyFrames`), chế độ chọn kết thúc và bảng đóng theo (câu hỏi 5). |
| KB-9 | Khi đặt giữ khung cho một khung thì khung đó hiện lâu hơn đúng số nhịp đã chọn lúc phát. | Phát thử là T-035 (`depends_on: [T-031, ...]`, mô tả "phát lặp theo tốc độ khung và giữ khung"): tiêu chí kiểm đủ ở T-035. T-031 làm phần dữ liệu: `Frame.hold` đổi đúng, ghi vào `project.json` và đọc lại đúng (định dạng có sẵn, `ProjectFormat` đã kiểm 1 đến 4), dòng thời lượng tính `hold`. `CameraTimeline` của `:core:project` đã đọc `hold`. |
| KB-11 | Hoàn tác | Đổi giữ khung là một bước `FramesStep` nhãn `frames_hold`; hoàn tác trả `hold` cũ, làm lại đặt lại. Đổi tốc độ khung không là bước (câu hỏi 1). |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_frame-rate_light.png`, `EditorScreen_frame-rate_dark.png`, `EditorScreen_hold-frame_light.png`, `EditorScreen_hold-frame_dark.png`; số liệu ở `design/context/EditorScreen_frame-rate_light.md`, `..._dark.md`, `EditorScreen_hold-frame_light.md`, `..._dark.md`. Bảng: tay nắm 24 dp, tiêu đề `titleLarge` 48 dp có nút đóng, thân lề ngang 24 dp, cách nhau 16 dp, chip 28 dp bo 8 dp lề ngang 12 dp cách nhau 8 dp (`ChoiceChip` có sẵn của bảng "Shape"), chữ `labelMedium`; dòng chữ `bodySmall` màu `onSurfaceVariant`; lề dưới 24 dp. Đúng `SheetFrame` có sẵn.

Lệch biết trước so với ảnh thiết kế (câu hỏi 8, đề xuất chấp nhận): thiết kế `hold-frame` (`design/context/EditorScreen_hold-frame_light.md`, dòng phụ tiêu đề "Frame 12 / 48 · saved", dòng thời gian thường, không dấu chọn) vẽ trước luồng chọn nhiều của T-030. Trong app, bảng chỉ mở khi đang chọn nhiều, nên ảnh cùng tên có dòng phụ "Frames 2 to 5 selected" (`frameSelectionTitle` của T-030) và thanh chọn, dấu chọn trên dòng thời gian (bị bảng che ở khung chuẩn). Cả bốn ảnh cùng tên còn lệch như các ảnh bảng có sẵn (`onion-settings_*`): không có dải `editor_top_native` (chưa có trên màn vẽ), quả bóng của khung hiện tại là nét vòng (như `onion-settings`), không có chữ thanh trạng thái "9:41" (`DesignStatusBar` chỉ chừa chỗ 28 dp), góc trên của bảng vuông theo `SheetFrame` có sẵn (thiết kế bo tròn).

ADR liên quan: ADR-0001 (module), ADR-0019 (log), ADR-0020 (thiết kế, screenshot cùng tên), ADR-0029, ADR-0031 (test có sẵn).

## 3. Giải pháp

### 3.1. Cách làm

Làm theo mẫu bảng "Onion skin" của T-029 (`EditorSheet.ONION`, `onOnionChange`, `onionStale`, `saveOnionOf`, `DefaultEditorRepository.saveOnionSkin`) cho tốc độ khung, và dùng thẳng `afterHistory`, `commitFrames`, `FramesStep`, `applyFrames`, `saveFramesOf` của T-030 cho giữ khung. Phiên viết T-031 trên nhánh chính đã có T-030 (mục 6). Cách lấy code: nguồn chính là nhánh chạy thử chồng `trial/stack-20261220` (`git fetch origin trial/stack-20261220`), không phải `trial/T-031-giu-khung` (nhánh này gộp T-030 bản cũ `fd21a63` và thiếu phần nối `onHoldChange`). Với từng tệp của mục 3.2: nếu `git diff 0246cd2 origin/main -- <tệp>` rỗng (nhánh chính của phiên giống bản chồng sau khi gộp T-030) thì `git show a83e91d:<tệp> > <tệp>`; nếu khác thì áp `git diff 0246cd2 a83e91d -- <tệp>` (phần của T-031 và phần nối) lên tệp của nhánh chính bằng tay. Test viết trước, gồm `EditorHoldTest.kt`, lấy ở `a83e91d`.

**Hàm thuần** (`drawing/FrameTiming.kt`, test bằng JUnit thường):

- `HoldRange = 1..4` (như `ProjectFormat.MIN_HOLD..MAX_HOLD`, hằng `private` của `:core:project` nên khai lại, không sửa core).
- `playSeconds(frames, rate): Double = frames.sumOf { it.hold } / rate.fps.toDouble()`.
- `commonHold(frames, ids): Int?`: `hold` chung của các khung trong `ids`, `null` khi khác nhau hay `ids` rỗng.
- `withHold(frames, ids, hold): List<Frame>`: các khung trong `ids` có `hold.coerceIn(HoldRange)`, khung khác giữ nguyên, thứ tự và mã không đổi.

**Tốc độ khung:**

- `EditorSheet.FRAME_RATE` (thêm sau `ONION`, trước `MORE`; `atBottom` true). `EditorSheetActions.onFrameRateChange: (FrameRate) -> Unit = {}`.
- `EditorTimelineActions` của T-030 (`EditorTimelineSelection.kt`) có thêm `onFpsClick: () -> Unit = {}` và `onHoldClick: () -> Unit = {}`; chip `FPS` của `TimelineControls` gọi `actions.onFpsClick` thay `onComingSoon`. `EditorScreen` truyền cho `EditorTimeline` `actions = timelineActions.copy(onFpsClick = { sheetActions.onSheetOpen(EditorSheet.FRAME_RATE) }, onHoldClick = { sheetActions.onSheetOpen(EditorSheet.HOLD) })`, như chip onion mở bảng qua `sheetActions`.
- `EditorSheetHost`: `FRAME_RATE -> SheetFrame(stringResource(R.string.editor_sheet_frame_rate), actions.onDismiss, modifier) { FrameRateSheetBody(state.project, actions) }`. `FrameRateSheetBody`: `Row(Modifier.selectableGroup(), spacedBy(Spacing.sm))` sáu `ChoiceChip(text = rate.fps.toString(), selected = rate == project.frameRate, onClick = { actions.onFrameRateChange(rate) }, tag = EditorTestTags.frameRate(rate))`, rồi `Text(pluralStringResource(R.plurals.editor_frame_rate_duration, frames.size, fps, frames.size, playSeconds(...)), testTag(FRAME_RATE_DURATION), onSurfaceVariant, bodySmall)`.
- `EditorViewModel.onFrameRateChange(rate)`: không `Ready` hay cùng mức thì thôi; `project.copy(frameRate = rate)`, `frameRateStale = true`, `markUnsaved()`, log `FrameRate: fps=<n>`. Bảng vẫn mở.
- Vòng lưu: `saveFrameRateOf(id, trigger, roundFailed)` theo đúng mẫu `saveOnionOf` (ghi sau onion skin; lỗi thì giữ cờ, báo một lần mỗi vòng, log `Save: FRAME_RATE_<outcome>`; `GONE` như onion), kết quả gộp vào `layersOk` của `saveRound`; `frameRateStale` tính vào `unsaved` của `updateSaveStatus`. Hàm mới `EditorRepository.saveFrameRate(id, frameRate): SaveOutcome`, cài đặt như `saveOnionSkin` (đọc bản trên đĩa, `projects.save(stored.copy(frameRate = frameRate))`, log `Frame rate not saved: <lớp lỗi>`). Thứ tự trong `saveRound` (đã gộp với T-030): ô, layer, khung (`saveFramesOf`, chỉ khi ô đã ghi), onion skin (`roundFailed` gồm `!framesWritten`), tốc độ khung (`roundFailed = !cellsOk || !layersWritten || !framesWritten || !onionOk`); `val rateOk = …`, `val layersOk = layersWritten && framesWritten && onionOk && rateOk` (mỗi biến một dòng, để ktlint không đòi xuống dòng). Mỗi lần ghi đọc lại bản trên đĩa và chỉ đổi trường của nó, nên `saveFrameRate` không đè danh sách khung vừa ghi. `updateSaveStatus`: `val settingsStale = layersStale || onionStale || framesStale || frameRateStale` rồi `val unsaved = inMemory || settingsStale || frame?.cells?.any { it.edited } == true` (hai dòng; viết `||` qua hai dòng thì ktlint báo `condition-wrapping`).

**Giữ khung** (trên code của T-030):

- `EditorSheet.HOLD` (sau `FRAME_RATE`). `EditorSheetActions.onHoldChange: (Int) -> Unit = {}`.
- Thanh chọn của T-030 (`TimelineSelectionBar` trong `EditorTimelineSelection.kt`): nút `FRAMES_HOLD` gọi `actions.onHoldClick` thay `onComingSoon`; tham số `onComingSoon` của `TimelineSelectionBar` bỏ (không nút nào của thanh còn dùng), lời gọi trong `EditorTimeline` thành `TimelineSelectionBar(state, actions, controlsModifier)`; KDoc của thanh bỏ câu "Hold frame is T-031's".
- `EditorSheetHost`: `HOLD -> state.frameSelection?.let { selection -> SheetFrame(stringResource(R.string.editor_sheet_hold), actions.onDismiss, modifier) { HoldSheetBody(state.project, selection, actions) } }` (không có chọn nhiều thì không vẽ gì). `HoldSheetBody`: dòng `pluralStringResource(R.plurals.editor_hold_selected, n, n)` (`bodySmall`, `onSurfaceVariant`, thẻ `HOLD_SELECTED`), `Row(selectableGroup, spacedBy(Spacing.sm))` bốn `ChoiceChip(stringResource(R.string.editor_hold_value, h), selected = h == commonHold(project.frames, selection.ids), onClick = { actions.onHoldChange(h) }, tag = EditorTestTags.hold(h))` với `h` trong `HoldRange`, dòng `editor_hold_hint`.
- `EditorViewModel.onHoldChange(hold)`: trong `afterHistory { }` của T-030 (như `onFramesDelete`: chạy sau hoàn tác, làm lại hay bản sao đang chạy; các khung chọn lấy lúc chọn mức, danh sách khung tính lúc áp): không `Ready`, không `frameSelection` thì thôi; `frames = withHold(current.project.frames, selection.ids, hold)`; bằng danh sách cũ thì thôi (không bước, không ghi); ngược lại `commitFrames(current, frames, current.project.frames[current.frameIndex].id, LABEL_FRAMES_HOLD)` (hằng mới `LABEL_FRAMES_HOLD = "frames_hold"` cạnh các nhãn của T-030), log `Frames: hold=<h đã kẹp> count=<k>`. `commitFrames` đẩy `FramesStep`, `applyFrames` đặt `project.frames`, `framesStale = true`, kết thúc chế độ chọn, giữ khung mở trong bộ nhớ (cùng mã) và vẽ lại onion, `markUnsaved()`; vòng lưu ghi bằng `saveFramesOf` của T-030. Hoàn tác, làm lại đi qua nhánh `FramesStep` của `applyProjectStep` (T-030), không sửa.
- Bảng `HOLD` chỉ sống cùng chế độ chọn: hàm mới `closeHoldSheet()` (`sheet == HOLD && frameSelection == null` thì `setSheet(null)`), gọi ở cuối ba chỗ T-030 đặt `frameSelection = null`: `onFrameSelectionClose` (nút đóng, Back, bỏ dấu khung cuối qua `onFrameToggle`), `onFramesCopy`, `applyFrames` (thêm, nhân bản, dán, xóa, giữ khung, hoàn tác, làm lại). `onSheetOpen(HOLD)` khi không có chọn nhiều thì thôi. Khôi phục sau khi dựng lại: `KEY_SHEET` là `HOLD` thì `sheet = null` (`.takeIf { it != EditorSheet.HOLD }`), vì chế độ chọn không được giữ (T-030 câu hỏi 6).
- Back: BackHandler của bảng đã đăng ký sau BackHandler chọn nhiều của T-030 (`EditorRoute`), nên Back đóng bảng trước, lần hai đóng chế độ chọn, lần ba rời màn; không sửa.
- Khung giữ không có dấu riêng trên dải khung nhỏ (thiết kế không có; câu hỏi 4).

**Chuỗi** (`values/` và `values-vi/`): `editor_sheet_frame_rate` ("Frame rate", "Tốc độ khung"), `editor_frame_rate_duration` (plurals: one "%1$d frames per second · %2$d frame plays in %3$.1f s", other "%1$d frames per second · %2$d frames play in %3$.1f s"; vi other "%1$d khung mỗi giây · %2$d khung phát trong %3$.1f giây"), `editor_sheet_hold` ("Hold frame", "Giữ khung"), `editor_hold_selected` (plurals: one "The selected frame stays on screen for", other "The %1$d selected frames stay on screen for"; vi other "%1$d khung đã chọn hiện trên màn trong"), `editor_hold_value` ("%1$d×", `translatable="false"`), `editor_hold_hint` ("A held frame plays longer without drawing it again.", "Khung được giữ phát lâu hơn mà không phải vẽ lại."). Số thập phân theo ngôn ngữ của máy (`4.0` tiếng Anh, `4,0` tiếng Việt). Chuỗi đi cùng số: mức tốc độ là khung mỗi giây (lớn hơn là nhanh hơn), mức giữ là số nhịp một khung chiếm (lớn hơn là khung hiện lâu hơn); "giữ" không dịch thành "dừng" hay "lặp", test `EditorHoldSheetTest.sheet_vietnamese` kiểm nguyên câu.

**Thẻ test** (`EditorTestTags`): `FRAME_RATE_DURATION = "editor_fps_duration"`, `frameRate(rate) = "editor_fps_<fps>"`, `HOLD_SELECTED = "editor_hold_selected"`, `hold(h) = "editor_hold_<h>"`. Không thẻ nào bắt đầu bằng `editor_frame_` (quy ước của T-030).

**Log** (`AppLogger`, thẻ `Editor`): `FrameRate: fps=<n>`, `Save: frame rate ok trigger=<T>`, `Save: FRAME_RATE_<outcome> trigger=<T>`, `Frames: hold=<h> count=<k>`; không mã khung, không tên dự án.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameTiming.kt` | `HoldRange`, `playSeconds`, `commonHold`, `withHold` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `EditorSheet.FRAME_RATE`, `EditorSheet.HOLD` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | `onFrameRateChange`, `onHoldChange` trong `EditorSheetActions`; hai nhánh mới của `EditorSheetHost`; `FrameRateSheetBody`, `HoldSheetBody` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimeline.kt` | Chip tốc độ gọi `actions.onFpsClick`; lời gọi `TimelineSelectionBar` bỏ `onComingSoon` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimelineSelection.kt` | `EditorTimelineActions.onFpsClick`, `onHoldClick`; nút giữ khung gọi `onHoldClick`; `TimelineSelectionBar` bỏ tham số `onComingSoon` (tệp do T-030 tạo) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | `timelineActions.copy(onFpsClick, onHoldClick)` mở bảng; nối `onFrameRateChange`, `onHoldChange`; thẻ test mới |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `onFrameRateChange`, `frameRateStale`, `saveFrameRateOf`, `onHoldChange`, `LABEL_FRAMES_HOLD`, `closeHoldSheet`, `onSheetOpen(HOLD)` cần chọn nhiều, không khôi phục `HOLD` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `saveFrameRate(id, frameRate)` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài đặt `saveFrameRate` theo mẫu `saveOnionSkin` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | Chuỗi của mục 3.1 |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Bản tiếng Việt của mục 3.1 |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameTimingTest.kt` | Unit test hàm thuần |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorFrameRateTest.kt` | Unit test ViewModel: tốc độ khung |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorFrameRateSheetTest.kt` | Test giao diện bảng "Frame rate" và chip |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorHoldTest.kt` | Unit test ViewModel: giữ khung |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorHoldSheetTest.kt` | Test giao diện bảng "Hold frame" và nút trên thanh chọn |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository.saveFrameRate` (`frameRateSaves`, `saveFrameRateOutcome`, giữ mức vào `project` khi `SAVED`) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | `saveFrameRate_writesOnlyRate`, `saveFrameRate_missingProject_gone_failuresMapped` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Viết lại `notBuiltControls_callComingSoon` theo mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorTimelineSelectionTest.kt` | Viết lại `selectionBar_buttonsCallTheirCallbacks` theo mục 3.5 (tệp do T-030 tạo) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | `back_closesHoldSheet_thenSelection_thenLeaves` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | `frameRate_light`, `frameRate_dark`, `frameRate_small`, `holdFrame_light`, `holdFrame_dark`, `holdFrame_small`; `OnionScreen` nhận thêm `sheet` (mặc định `ONION`, ảnh onion không đổi) và `frameSelection`, `project` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_frame-rate_light.png` | Ảnh chuẩn mới, cùng tên ảnh thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_frame-rate_dark.png` | Ảnh chuẩn mới, cùng tên ảnh thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_frame-rate_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_hold-frame_light.png` | Ảnh chuẩn mới, cùng tên ảnh thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_hold-frame_dark.png` | Ảnh chuẩn mới, cùng tên ảnh thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_hold-frame_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Sửa | `app/src/deviceScenarios/T-022-bang-co.txt` | Nối các bước của bảng "Frame rate" vào cuối (mục 4), `criterion:` thêm câu của T-031, `timeout` 220 thành 240 |
| Tạo | `docs/features/editor/design/review/EditorScreen_frame-rate_light_compare.png` | Ảnh so sánh của `scripts/design-compare.sh editor` |
| Tạo | `docs/features/editor/design/review/EditorScreen_frame-rate_dark_compare.png` | Ảnh so sánh |
| Tạo | `docs/features/editor/design/review/EditorScreen_hold-frame_light_compare.png` | Ảnh so sánh |
| Tạo | `docs/features/editor/design/review/EditorScreen_hold-frame_dark_compare.png` | Ảnh so sánh |
| Sửa | `docs/features/editor/design/review/summary.md` | Bốn dòng `frame-rate_*`, `hold-frame_*` từ "thiếu ảnh chuẩn screenshot" thành phần trăm lệch |

`design-compare.sh` ghi lại mọi ảnh so sánh của feature: phiên chỉ giữ bốn ảnh trên và bốn dòng của chúng trong `summary.md`, trả mọi `_compare.png` khác đổi vì nhiễu bằng `git checkout -- <ảnh>` và mọi dòng khác của `summary.md` về bản trên nhánh chính (như T-029, T-030). `summary.md` là tệp chung với T-030 (mục 6). Các nơi khác có chữ `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` là chương trình ghi ra chính tệp này (plan không sửa, chỉ chạy); `scripts/device-session.sh` và `.github/workflows/device-session.yml` nói tới `summary.md` của thư mục phiên thử, một tệp khác cùng tên; `scripts/tests/run.sh` kiểm các script đó trên dữ liệu thử của riêng nó.

Ảnh chuẩn có sẵn: không ảnh nào phải ghi lại, kể cả ba ảnh `timeline-multiselect_*` của T-030 (thanh chọn giữ hình, nút giữ khung chỉ đổi hành động). Phiên ghi ảnh bằng lệnh của `CLAUDE.md` (mục Lệnh) rồi chỉ giữ sáu ảnh mới ở trên, trả mọi ảnh khác bằng `git checkout -- <ảnh>` (hai lần chạy thử đều ghi lại `layers_*` và hai ảnh `onion-settings_*` vì nhiễu vẽ, đã trả về).

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có. Màn vẽ đã có; hai bảng là phần của nó.
- Quảng cáo: Không chạm. Hai bảng ở đáy như các bảng có sẵn; `editor_top_native` chưa có trên màn vẽ.
- Sự kiện phân tích: Không chạm (`playback_start` có `fps` là của T-035).
- File R2: Không chạm.
- Dữ liệu: `project.json` không đổi định dạng: `frameRate` và `frames[].hold` là trường có sẵn, ghi qua `ProjectRepository.save` có sẵn.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `pluralStringResource` thuộc `androidx.compose.ui` đã trên classpath biên dịch của `:feature:editor` (lần chạy thử biên dịch và chạy với nó).

### 3.4. Phương án dự phòng

Không có. Hai bảng lặp đúng mẫu bảng "Onion skin" và `FramesStep` của T-030, đã chạy thử (mục 4.1).

### 3.5. Hành vi đã có bị đổi

`python3 scripts/existing-tests.py` trên plan này (chạy trên nhánh chính, nên `EditorTimelineSelection.kt` của T-030 bị bỏ qua; test của tệp đó là `EditorTimelineSelectionTest` của T-030, đã đọc hết trên nhánh thử: chỉ `selectionBar_buttonsCallTheirCallbacks` khẳng định nút giữ khung): 1029 test có sẵn dùng tên hay thẻ của các file plan sửa, 67 ở nhóm "Cần xem trước", 374 ở nhóm "Nên xem". Đã đọc nhóm "Cần xem trước": phần lớn là test của vỏ app và quảng cáo khớp chữ `open` (không liên quan), còn lại là test số liệu của các bảng có sẵn (`*Sheet*Test.*_matchesDesignNumbers`, `smallScreen_*`, `EditorOnionSheetTest.*`) đo bảng của chính chúng qua `EditorSheet`, `EditorTestTags.SHEET`: `SheetFrame` và `ChoiceChip` không đổi, nên giữ. Nhóm "Nên xem" đã xem lướt theo tên: `EditorAutosaveTest`, `EditorOnionTest`, `EditorLayersTest` đếm lời gọi ghi khi không đổi tốc độ hay giữ khung; `frameRateStale` false thì `saveFrameRate` không được gọi, nên số lời gọi khác không đổi. Hành vi đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chip tốc độ gọi `onComingSoon` | Chip gọi `actions.onFpsClick`, mở bảng "Frame rate" | `EditorScreenTest.notBuiltControls_callComingSoon`, bản của T-030: `val notBuilt = listOf(EditorTestTags.PLAY, EditorTestTags.FPS)`, `assertEquals(2, notBuilt.size)`, rồi 2 sau `ONION`, `MORE`, `COLOR`, `SIZE`, `OPACITY` và sau công cụ cọ | Viết lại tại chỗ (ADR-0031, cùng ý định: nút chưa làm gọi `onComingSoon`, nút đã làm thì không): `val notBuilt = listOf(EditorTestTags.PLAY)`, `assertEquals(1, notBuilt.size)`, sau mỗi nút `assertEquals("calls after $tag", index + 1, comingSoonCalls)`; danh sách nút không gọi thêm `EditorTestTags.FPS` ở đầu, mỗi nút `assertEquals("calls after $tag", 1, comingSoonCalls)`, và `assertEquals(1, comingSoonCalls)` sau công cụ cọ; chú thích dẫn `EditorFrameRateSheetTest.chip_opensFrameRateSheet_notComingSoon`. Các câu còn lại giữ. Đúng như trên nhánh thử |
| Nút giữ khung của thanh chọn gọi `onComingSoon` (T-030) | Gọi `actions.onHoldClick`, `EditorScreen` nối nó với `onSheetOpen(HOLD)` | `EditorTimelineSelectionTest.selectionBar_buttonsCallTheirCallbacks` (T-030): chạm `COPY`, `DUPLICATE`, `DELETE`, `HOLD`, `CLOSE`; `assertEquals(listOf("copy", "duplicateFrames", "delete", "close"), actions)`, `assertEquals("hold frame is T-031's", 1, comingSoon)` | Viết lại tại chỗ (cùng ý định: mỗi nút của thanh gọi đúng việc của nó): dựng màn thêm `sheetActions = EditorSheetActions(onSheetOpen = { actions += "sheet ${it.name}" })`; `assertEquals(listOf("copy", "duplicateFrames", "delete", "sheet HOLD", "close"), actions)`, `assertEquals("hold frame opens its sheet (plan T-031)", 0, comingSoon)`. Đúng như trên nhánh thử |
| `TimelineSelectionBar(state, actions, onComingSoon, modifier)` (T-030) | Bỏ `onComingSoon` | Không test nào gọi thẳng `TimelineSelectionBar` (test đi qua `EditorScreen`) | Giữ |
| Thao tác khung của T-030 kết thúc chế độ chọn | Còn đóng bảng `HOLD` nếu đang mở (`closeHoldSheet`) | `EditorFramesTest` (T-030): các câu về `frameSelection` sau thao tác | Giữ: bảng `HOLD` không mở trong các test đó, `closeHoldSheet` không làm gì |
| `EditorSheet` có 9 giá trị | Thêm `FRAME_RATE`, `HOLD` | Không test nào duyệt `EditorSheet.entries` (đã `grep`); `EditorSheetHost` dùng `when` đủ nhánh nên trình biên dịch bắt nhánh thiếu | Giữ |
| Vòng tự lưu ghi ô, layer, khung (T-030), onion skin | Ghi thêm tốc độ khung sau onion skin | `EditorAutosaveTest`, `EditorOnionTest`, `EditorLayersTest`, `EditorFramesTest` (thứ tự và số lần ghi) | Giữ: không đổi tốc độ thì `saveFrameRate` không được gọi; đối chứng `EditorFrameRateTest.change_writtenByNextRound_once` |
| `EditorRepository` có 1 cài đặt giả | Thêm `saveFrameRate` | Mọi test dùng `FakeEditorRepository` | Giữ: cài đặt giả mới mặc định `SAVED`, không đổi hành vi cũ. Phần sửa `Fakes.kt` vào commit test của bước 3 |
| `OnionScreen` của screenshot test luôn mở bảng `ONION` | Nhận `sheet`, mặc định `ONION` | `EditorScreenScreenshotTest.onionSettings_*` | Giữ: mặc định không đổi ảnh onion (lần chạy thử: `verifyRoborazzi` qua với ảnh cũ trong `check.sh`) |

Hành vi không đổi: chip onion, bảng onion, các bảng khác, chạm khung, các nút khác của thanh chọn (T-030).

Hai câu viết lại ở trên dựa trên bản thử của T-030 (`fd21a63`); T-030 còn sửa theo rà soát nên test của nó trên nhánh chính có thể khác chữ. Khi đó phiên giữ đúng ý định (chip `FPS` và nút `FRAMES_HOLD` không gọi `onComingSoon`; `FRAMES_HOLD` gọi `onSheetOpen(HOLD)`; `PLAY` vẫn gọi), viết lại câu theo chữ thật của T-030; phần lệch so với câu viết sẵn ở đây tính là viết lại trong phiên theo đủ sáu điều của ADR-0031 (tối đa 3 câu), ghi ở mục 10.

## 4. Kiểm thử

Mọi test dưới đây viết trước code (bước 3 của `auto-run.md`) và chạy được bằng `scripts/check.sh`. Bản giả `FakeEditorRepository.saveFrameRate` ghi lời gọi vào `frameRateSaves` và trả `saveFrameRateOutcome`; khi `SAVED` giữ mức vào `project` để lần mở sau đọc lại.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-9, thời lượng tính đúng | Unit test | `FrameTimingTest.playSeconds_designExample` (48 khung 1×, 12 fps: 4.0), `playSeconds_countsHolds` (1, 3, 1 ở 6 fps: 5/6; đối chứng 1, 1, 1: 0.5), `playSeconds_everyRate` (12 khung: 2.0, 1.5, 1.0, 0.8, 0.5, 0.4) |
| KB-9, mức giữ chung và đổi giữ | Unit test | `FrameTimingTest.commonHold_sameOrNull`, `withHold_onlyChosenFrames` (chỉ khung chọn đổi, mã và thứ tự giữ; 9 thành 4, 0 thành 1) |
| KB-9, chạm chip mở bảng | Compose UI test | `EditorFrameRateSheetTest.chip_opensFrameRateSheet_notComingSoon`: chạm `FPS` gọi `onSheetOpen(FRAME_RATE)` 1 lần, `onComingSoon` 0 lần |
| KB-9, bảng có 6 mức đúng thứ tự, mức đang dùng nổi, dòng thời lượng | Compose UI test | `EditorFrameRateSheetTest.sheet_showsDesignTexts_inOrder_currentSelected`: tiêu đề "Frame rate", dòng "12 frames per second · 48 frames play in 4.0 s", chữ của `frameRate(r)` là `r.fps`, mép trái tăng dần từ 6 tới 30, `FPS_12` `assertIsSelected`, năm mức kia `assertIsNotSelected` |
| KB-9, chọn một mức báo đúng mức | Compose UI test | `EditorFrameRateSheetTest.choice_reportsRate` (chạm 30 rồi 6: `onFrameRateChange` nhận `FPS_30`, `FPS_6`) |
| KB-9, dòng thời lượng theo mức, số khung và giữ khung | Compose UI test | `EditorFrameRateSheetTest.durationLine_followsRateFramesAndHolds`: 5 khung 8 fps "… 5 frames play in 0.6 s"; khung 2 giữ 4×: "… in 1.0 s"; 1 khung 6 fps: "6 frames per second · 1 frame plays in 0.2 s" |
| KB-9, tốc độ đổi ngay (ViewModel) | Unit test | `EditorFrameRateTest.change_changesProjectAtOnce_notAStep`: `onFrameRateChange(FPS_24)`: `project.frameRate == FPS_24`, `saveStatus == UNSAVED`, `canUndo` false, bảng vẫn `FRAME_RATE`, log `FrameRate: fps=24`; `sameRate_changesNothing` (cùng mức: `SAVED`, không ghi, không log; qua ngay trên khung rỗng, đối chứng là test trước) |
| KB-9, tốc độ đổi ngay trên màn thật | Compose UI test | `EditorFrameRateSheetTest.chip_throughViewModel_opensSheet_choiceChangesChip`: `EditorRoute` với ViewModel thật, chạm chip, chạm 24: `project.frameRate == FPS_24`, chữ chip "24 fps", dòng "24 frames per second · 48 frames play in 2.0 s" |
| Lưu tốc độ khung | Unit test | `EditorFrameRateTest.change_writtenByNextRound_once` (`advanceTimeBy(25_001)`: `frameRateSaves == [FPS_8]`, `SAVED`, không ghi ô hay layer; đối chứng: một nét sau đó, vòng sau không ghi lại mức), `change_saveFails_retriedAndReported` (`FAILED`: trạng thái `FAILED`, một `SaveFailed`, log `Save: FRAME_RATE_FAILED trigger=TIMER`; trả `SAVED`: vòng sau ghi lại cùng mức), `change_thenBack_writtenBeforeLeaving`, `change_saveGone_backLeaves` (`GONE`: hiệu ứng đầu `SaveFailed(GONE, leaving = true)`, `FAILED`), `recreatedViewModel_readsSavedRate` |
| Lưu tốc độ khung (kho thật) | Unit test | `DefaultEditorRepositoryTest.saveFrameRate_writesOnlyRate` (đọc lại bằng `open`: bằng `project.copy(frameRate = FPS_24)`), `saveFrameRate_missingProject_gone_failuresMapped` (`NotFound` → `GONE`, `NO_SPACE`, `IOException` → `FAILED` và log `Frame rate not saved: IOException`) |
| KB-9, nút giữ khung mở bảng | Compose UI test | `EditorHoldSheetTest.holdButton_opensHoldSheet_notComingSoon`: `frameSelection` 4 khung, chạm `FRAMES_HOLD`: `onSheetOpen(HOLD)` 1 lần, `onComingSoon` 0 lần; `EditorTimelineSelectionTest.selectionBar_buttonsCallTheirCallbacks` (mục 3.5) |
| KB-9, bảng "Hold frame" có 1× đến 4× cho các khung chọn | Compose UI test | `EditorHoldSheetTest.sheet_showsDesignTexts_commonHoldSelected`: khung 2..5 chọn, đều giữ 2×: tiêu đề "Hold frame", "The 4 selected frames stay on screen for", chữ `hold(h)` là "h×" từ trái sang phải 1 tới 4, `hold(2)` `assertIsSelected`, ba mức kia không; "A held frame plays longer without drawing it again."; `oneFrame_saysFrame` ("The selected frame stays on screen for"); `mixedHolds_noneSelected` (khung 2 giữ 1×, khung 3 giữ 3×: không mức nào `isSelected`) |
| KB-9, chọn một mức báo đúng mức | Compose UI test | `EditorHoldSheetTest.choice_reportsHold` (chạm 3× rồi 1×: `onHoldChange` nhận 3, 1) |
| KB-9, bảng không vẽ khi không chọn nhiều | Compose UI test | `EditorHoldSheetTest.noSelection_drawsNoSheet`: `sheet = HOLD`, `frameSelection = null`: không có thẻ `SHEET`; đối chứng: có `frameSelection` thì có |
| KB-9, đặt giữ khung cho các khung chọn (ViewModel) | Unit test | `EditorHoldTest` (`FakeEditorRepository(sampleProject(frameCount = 6))`, mở khung 0; chọn 1..3 bằng `onFrameLongPress(1)`, `onFrameRangeSelect(1, 3)`, `onSheetOpen(HOLD)`, `runCurrent()`): `holdChange_setsHoldOfSelected_oneStep_closesSheetAndSelection` (`onHoldChange(3)`, `runCurrent()`: `hold` là 1 3 3 3 1 1, mã và thứ tự khung giữ, `canUndo` true, `frameIndex == 0`, `frameSelection` và `sheet` null, `saveStatus == UNSAVED`, log `Frames: hold=3 count=3`); `sameHold_noStep_noWrite` (`onHoldChange(1)`: `canUndo` false, sau `advanceTimeBy(25_001)` `savedFrames` rỗng); `noSelection_ignored`; `outOfRange_coerced` (9 thành 4); `holdSheet_opensOnlyWithSelection` (`onSheetOpen(HOLD)` không chọn nhiều: `sheet` null; đối chứng có chọn: `HOLD`) |
| KB-11, hoàn tác giữ khung | Unit test | `EditorHoldTest.undoHold_restores_redoSetsAgain`: sau `onHoldChange(3)`, `onUndoClick()`: `hold` như cũ, `frameIndex == 0`, `canUndo` false; `onRedoClick()`: lại 1 3 3 3 1 1, `frameIndex == 0` |
| Lưu giữ khung | Unit test | `EditorHoldTest.holdChange_savedByNextRound`: `advanceTimeBy(25_001)`: `savedFrames` của bản giả T-030 có đúng 1 danh sách với `hold` 1 2 2 2 1 1, `SAVED`; đối chứng: một nét, vòng sau không ghi khung lại. Kho thật: `DefaultEditorRepositoryTest.saveFrames_writesFrames_keepsLayersAndName` của T-030 đã ghi và đọc lại một khung giữ 2× (giữ nguyên) |
| Giữ khung xếp hàng sau bản sao | Unit test | `EditorHoldTest.duplicateThenHold_queued_holdsFramesSelectedWhenChosen`: chọn khung 2 tới 4, bấm "Duplicate frames" khi bản giả còn giữ đọc ô, rồi chọn mức 3×; thả: các khung chọn lúc chọn mức (khung 2 tới 4) có `hold = 3`, các bản sao giữ `hold` cũ (chạy thử chồng: trước khi sửa `expected:<[1, 3, 3, 3, 1, 1, 1, 1, 1]> but was:<[1, 1, 1, 1, 1, 1, 1, 1, 1]>`) |
| KB-9, giữ khung hiện lâu hơn lúc phát | Unit test (phần dữ liệu), T-035 (phần phát) | `holdChange_savedByNextRound`, `saveFrames_writesFrames_keepsLayersAndName` và `durationLine_followsRateFramesAndHolds` ở trên; phát theo nhịp kiểm ở T-035 |
| Bảng giữ khung sống cùng chế độ chọn | Unit test | `EditorHoldTest.selectionClosed_closesHoldSheet`: mở `HOLD`, `onFrameSelectionClose()`: `frameSelection`, `sheet` null; chọn lại, `onFramesDelete()`: cùng thế; đối chứng: bảng `ONION` mở khi đóng chế độ chọn thì vẫn `ONION`; `recreated_holdSheetNotRestored` (`SavedStateHandle` có `"sheet" to "HOLD"`: ViewModel mới mở với `sheet == null`; đối chứng `"ONION"` khôi phục `ONION`) |
| Back khi bảng giữ khung mở | Compose UI test | `EditorRouteTest.back_closesHoldSheet_thenSelection_thenLeaves` theo mẫu `back_closesFrameSelectionFirst` của T-030: nhấn giữ khung 0, chạm `FRAMES_HOLD` (thẻ `SHEET` hiện), Back 1: không còn `SHEET`, thanh `FRAME_SELECTION_BAR` còn; Back 2: thanh đóng, `onBack` chưa gọi; Back 3: `onBack` |
| Giao diện bảng "Frame rate" | Screenshot test | `EditorScreenScreenshotTest.frameRate_light`, `frameRate_dark`: màn của `onionSettings_*` (quả bóng khung 12 với bóng onion, 48 khung, 12 fps), `sheet = FRAME_RATE`, chừa 28 dp thanh trạng thái (`DesignStatusBar`, không có chữ "9:41") |
| Giao diện bảng "Hold frame" | Screenshot test | `EditorScreenScreenshotTest.holdFrame_light`, `holdFrame_dark`: cùng màn, `frameSelection` khung 2..5 (chỉ số 1..4), các khung đó giữ 2×, `sheet = HOLD`. Lệch chấp nhận trước (mục 2, câu hỏi 8): dòng phụ tiêu đề "Frames 2 to 5 selected" thay "Frame 12 / 48 · saved", thanh chọn dưới bảng, không dải quảng cáo, bóng nét vòng, góc bảng vuông; phiên rà soát không chặn vì các lệch này |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreen_frame-rate_small.png`, `EditorScreen_hold-frame_small.png`: bảng dưới thanh tiêu đề, mọi mức và dòng chữ đủ |
| Chữ và mức không bị cắt ở khung thấp | Compose UI test | `EditorFrameRateSheetTest.smallWindow_everyChipAndLineWhole` (`@Config(qualifiers = "en-w360dp-h640dp-xxhdpi")`): mọi chip trong bề ngang màn, nút đóng trong màn, `TextLayoutResult` của `FRAME_RATE_DURATION` 1 dòng, `isLineEllipsized(0) == false`; `EditorHoldSheetTest.smallWindow_everyChipAndLineWhole` cùng cách với `HOLD_SELECTED` |
| Đúng thiết kế (khi có `design/screens/`) | Screenshot test cùng tên với từng ảnh thiết kế (`qualifiers = "w411dp-h891dp-xxhdpi"`, chữ tiếng Anh như thiết kế), ảnh so sánh `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế. Ảnh thiết kế của ticket khác (T-018, T-022 đến T-030, T-032 đến T-041, T-060, T-062): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` | `EditorScreen_frame-rate_light.png`, `EditorScreen_frame-rate_dark.png`, `EditorScreen_hold-frame_light.png`, `EditorScreen_hold-frame_dark.png` |
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `sheet_showsDesignTexts_inOrder_currentSelected`, `sheet_showsDesignTexts_commonHoldSelected` (en-US); `EditorFrameRateSheetTest.sheet_vietnamese` (`vi`: "Tốc độ khung", "12 khung mỗi giây · 48 khung phát trong 4,0 giây"), `EditorHoldSheetTest.sheet_vietnamese` ("Giữ khung", "4 khung đã chọn hiện trên màn trong", "2×") |
| Chip tốc độ mở bảng, chọn mức, Back trên app thật | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-022-bang-co.txt`) | Tệp kịch bản các bảng của màn vẽ; không tệp kịch bản nào khác của phiên sửa nó (T-030 sửa `T-024-to-mau.txt`, T-065 sửa `T-025-hinh-va-chu.txt`). Nối vào cuối tệp, sau bước `shot picked` (màn vẽ, không bảng nào mở): `tap id=editor_fps`, `wait id=editor_sheet 10`, `expect str=editor_sheet_frame_rate`, `expect text="6" in=editor_sheet`, `expect text="12" in=editor_sheet`, `expect text="30" in=editor_sheet`, `expect id=editor_fps_duration`, `expect_no text="Coming soon"`, `tap text="8" in=editor_sheet` (thẻ mức dựng lúc chạy, nên chạm theo chữ trong bảng: ô cỡ cọ của cột phải cũng hiện "8"; 8 fps không là mặc định của dự án mới), `shot frame-rate`, `back`, `wait id=editor_canvas 10`, `expect_no id=editor_sheet`, `wait text="8 fps" 10` (kiểm sau khi đóng bảng: dưới bảng, chip có thể không có trong cây màn hình). `timeout` 220 thành 240 (+20 giây; tổng `timeout:` của 8 tệp sau T-030 và T-031 là 1700, trên ngân sách 1600, xem câu hỏi 7). Không có bước giữ khung: bảng mở từ thanh chọn nhiều, cần nhấn giữ, mà cú pháp kịch bản không có lệnh nhấn giữ (như T-030) |
| Bảng giữ khung trên app thật | Kiểm tra thủ công (máy thật: khác, cần nhấn giữ khung để vào chế độ chọn, kịch bản emulator không có lệnh nhấn giữ) | Trên bản staging: nhấn giữ khung 1 kéo tới khung 3, chạm nút giữ khung: bảng "Hold frame" với "The 3 selected frames stay on screen for", chọn 3× (bảng và chế độ chọn đóng), chạm chip tốc độ: dòng thời lượng tăng đúng (3 khung giữ 3× thêm 6 nhịp); hoàn tác: dòng về như cũ; mở lại bảng giữ khung từ thanh chọn, Back đóng bảng, Back nữa đóng chế độ chọn |
| Ảnh chuẩn mới đúng ý | Kiểm tra thủ công (người: xem ảnh chuẩn và ảnh so sánh của `design-compare.sh`) | Xem sáu ảnh chuẩn mới cạnh ảnh thiết kế |

Mỗi dòng "Kiểm tra thủ công" ghi nơi chạy ở trên.

**Ngoại lệ viết test trước:** chuỗi trong `values-vi/` (tài nguyên; các test `*_vietnamese` đọc chúng); các bước nối vào tệp kịch bản emulator (test chạy ở `device-session` cuối phiên, không "thất bại trước" được).

### 4.1. Chạy thử

- **Đã chạy thử:** cả plan trên nhánh `trial/T-031-giu-khung` (bài học L-024), ngày 2026-12-20. Gốc: `origin/main` (`b7f483d`) cho phần tốc độ khung (commit `3bcd365`, `f1c586b`), rồi `git merge origin/trial/T-030-dong-thoi-gian` (nhánh thử T-030 tới `fd21a63`) và phần giữ khung trong commit gộp `d312bf8` (chi tiết dưới). Phiên không chép ảnh chuẩn hay `_compare.png` từ nhánh thử (vẽ trên macOS), tự ghi trên máy của phiên; lấy tệp từ nhánh thử bằng `git fetch origin trial/T-031-giu-khung` rồi `git show FETCH_HEAD:<tệp>` từng tệp (không `git checkout <rev> -- <thư mục>`: kéo theo bản cũ của tệp task trước); tệp nhị phân so SHA-256. Không xóa nhánh `trial/*` trước khi phiên xong.
- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests '*FrameTimingTest*' --tests '*EditorFrameRateTest*' --tests '*EditorFrameRateSheetTest*' --tests '*DefaultEditorRepositoryTest.saveFrameRate*' --tests '*EditorScreenTest.notBuiltControls*' --max-workers=2`, `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --tests '*EditorScreenScreenshotTest*' --rerun`, `scripts/check.sh`, `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-022-bang-co.txt`; phần giữ khung: `./gradlew :feature:editor:testDebugUnitTest --tests '*EditorHoldTest*' --tests '*EditorHoldSheetTest*' --tests '*EditorRouteTest.back_closesHoldSheet*' --tests '*EditorTimelineSelectionTest.selectionBar_buttonsCallTheirCallbacks*' --tests '*EditorScreenTest.notBuiltControls*' --tests '*EditorFrameRate*' --tests '*FrameTimingTest*' --max-workers=2`.
- **Kết quả, phần tốc độ khung (trên nhánh chính):**
  - Khung rỗng (enum, tham số, thẻ, hàm trả mặc định, `saveFrameRate` trả `FAILED`): 22 test, 21 đỏ đúng lý do: `FrameTimingTest` 5 (`expected:<4.0> but was:<0.0>`, …), `EditorFrameRateSheetTest` 7 (không có node `editor_fps_30`, `expected:<[FRAME_RATE]> but was:<[]>`), `EditorFrameRateTest` 6 (`expected:<FPS_24> but was:<FPS_12>`, `expected:<[FPS_8]> but was:<[]>`), `DefaultEditorRepositoryTest` 2 (`expected:<SAVED> but was:<FAILED>`, `expected:<GONE> but was:<FAILED>`), `EditorScreenTest.notBuiltControls_callComingSoon` 1 (`calls after editor_fps expected:<3> but was:<4>`). Qua trên khung rỗng: `EditorFrameRateTest.sameRate_changesNothing` (đối chứng của mục 4).
  - Có code: 22 test qua.
  - Ghi ảnh: ba ảnh `frame-rate_*` mới; lệnh cũng ghi lại `layers_light`, `layers_dark`, `layers_small`, `onion-settings_light`, `onion-settings_dark` vì nhiễu vẽ, đã trả về bằng `git checkout`. Ảnh `frame-rate_light` đã mở xem: sáu mức một hàng, 12 nổi, dòng "12 frames per second · 48 frames play in 4.0 s" đủ một dòng.
  - `scripts/check.sh` lần 1 (commit `3bcd365`): thất bại ở `:feature:editor:ktlintMainSourceSetCheck` (`standard:condition-wrapping` ở dòng `unsaved` nối bằng `||` qua hai dòng của `updateSaveStatus`) và `ktlintTestSourceSetCheck` (thứ tự import, một dòng dài 121 ký tự của test). Sửa: gom ba cờ vào `val settingsStale = layersStale || onionStale || frameRateStale` một dòng, chạy `ktlintTestSourceSetFormat`. Phiên viết dòng `unsaved` theo cách này ngay từ đầu.
  - `scripts/check.sh` lần 2 (commit `f1c586b`): `== Cổng chất lượng: QUA`, `Test JVM: 4160 test, 0 lỗi. Ảnh screenshot: 224.`, `./feature/editor: 718 test, 0 lỗi`. Ảnh `onion-settings_*` có sẵn qua `verifyRoborazzi` với ảnh cũ (tham số `sheet` mặc định của `OnionScreen` không đổi ảnh).
  - Bước emulator lúc đầu nối vào `T-025-hinh-va-chu.txt`; khi gộp với T-030 chuyển sang `T-022-bang-co.txt` (T-065 sửa `T-025`), `device-scenario.py check` thoát 0.
- **Kết quả, phần giữ khung (trên code thử của T-030):**
  - Gộp: xung đột ở `EditorScreen.kt`, `EditorTimeline.kt`, `EditorViewModel.kt` (khai báo cờ, `saveRound`, `updateSaveStatus`), `EditorScreenTest.kt`; giải như mục 3.1, 3.5 (`EditorTimelineActions` nhận `onFpsClick`, `onHoldClick`; `notBuilt = [PLAY]`).
  - Khung rỗng (enum `HOLD`, `onHoldChange` rỗng, thẻ, nút giữ khung vẫn gọi `onComingSoon`, `HOLD` trong `EditorSheetHost` không vẽ gì, chưa có chuỗi): 39 test, 17 đỏ đúng lý do: `EditorHoldTest` 7 (`expected:<[1, 3, 3, 3, 1, 1]> but was:<[1, 1, 1, 1, 1, 1]>`, `expected null, but was:<HOLD>` ở `holdSheet_opensOnlyWithSelection`, `selectionClosed_closesHoldSheet`, `recreated_holdSheetNotRestored`, `expected:<1> but was:<0>` ở lưu), `EditorHoldSheetTest` 8 (không có node `editor_hold_1`, `expected:<[HOLD]> but was:<[]>`, …), `EditorRouteTest.back_closesHoldSheet_thenSelection_thenLeaves` ("the sheet shows"), `EditorTimelineSelectionTest.selectionBar_buttonsCallTheirCallbacks` (`expected:<[copy, duplicateFrames, delete, sheet HOLD, close]> but was:<[copy, duplicateFrames, delete, close]>`). Qua trên khung rỗng: `EditorHoldTest.noSelection_ignored`, `sameHold_noStep_noWrite` (đối chứng; test đỏ tương ứng là `holdChange_setsHoldOfSelected_oneStep_closesSheetAndSelection`).
  - Có code: 152 test của các lớp liên quan (`EditorHold*`, `EditorRouteTest`, `EditorTimelineSelectionTest`, `EditorScreenTest`, `EditorFrameRate*`, `FrameTimingTest`, `EditorFramesTest`), 0 lỗi.
  - Ghi ảnh: ba ảnh `hold-frame_*` mới; `frame-rate_*` và `timeline-multiselect_*` không đổi; nhiễu vẽ ghi lại `layers_*`, `onion-settings_light`, `_dark`, đã trả về. Ảnh `hold-frame_light` đã mở xem: dòng phụ tiêu đề "Frames 2 to 5 selected", bảng "Hold frame", "The 4 selected frames stay on screen for", 1× đến 4× một hàng, 2× nổi, dòng gợi ý đủ.
  - `scripts/design-compare.sh editor` (commit `474709a`): `frame-rate_light` 4.4%, `frame-rate_dark` 10.1%, `hold-frame_light` 4.4%, `hold-frame_dark` 7.8%; không `_compare.png` nào khác đổi, `summary.md` chỉ đổi bốn dòng đó. Ảnh `hold-frame_light_compare.png` đã mở xem: lệch đúng như mục 2 (dải quảng cáo, dòng phụ tiêu đề, bóng nét vòng, "9:41", góc bảng); phần bảng (tiêu đề, dòng chữ, bốn mức, 2× nổi, dòng gợi ý) trùng thiết kế.
  - Kịch bản: `tap`, `expect` theo chữ trong bảng dùng `in=editor_sheet` (commit `474709a`), `device-scenario.py check` thoát 0.
  - `scripts/check.sh` (commit `d312bf8`): `== Cổng chất lượng: QUA`, `Test JVM: 4256 test, 0 lỗi. Ảnh screenshot: 230`, `./feature/editor: 814 test, 0 lỗi`.
  - Tổng test mới của T-031: 46 trên bản chồng `a83e91d` (thêm `EditorHoldTest.duplicateThenHold_queued_holdsFramesSelectedWhenChosen`, nên `EditorHoldTest` 10); trên nhánh thử riêng là 45 (`FrameTimingTest` 5, `EditorFrameRateTest` 7, `EditorFrameRateSheetTest` 7, `DefaultEditorRepositoryTest` 2, `EditorHoldTest` 9, `EditorHoldSheetTest` 8, `EditorRouteTest` 1, `EditorScreenScreenshotTest` 6), cộng 2 test viết lại; khớp 4256 so với 4211 của nhánh thử T-030.
- **`scripts/plan-check.py`:** đứng một mình trên nhánh chính báo 2 lỗi (`EditorTimelineSelection.kt`, `EditorTimelineSelectionTest.kt`: "plan sửa hoặc xóa, nhưng file chưa có trên nhánh chính"), vì hai tệp do plan T-030 tạo; qua khi plan T-030 cùng cây (đã thử bằng cách đặt tạm plan T-030 bên cạnh). Người điều phối chạy trên nhánh của đợt, nơi có cả hai plan; lúc phiên tới task này, T-030 đã merge nên hai tệp đã có.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không quảng cáo, quyền, SDK, sự kiện; không sửa `:core:*`; `project.json` không đổi định dạng.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module nhưng nhiều phần: 1 file Kotlin mới, 9 file Kotlin sửa ở main, 2 tệp chuỗi, 5 file test mới, 6 file test sửa, 6 ảnh chuẩn, 1 tệp kịch bản, 4 ảnh so sánh và `summary.md`; đổi giao diện công khai `EditorRepository`, `EditorSheet`, `EditorSheetActions`, `EditorTimelineActions`; vòng tự lưu thêm một lần ghi |
| B. Độ rõ của yêu cầu | 2 | Spec `confirmed`, có thiết kế đã duyệt cho cả hai bảng, nhưng còn câu hỏi mở mà trả lời khác thì cách làm đổi: tốc độ có là bước hoàn tác không (câu hỏi 1: thêm một bước của cả dự án), bảng giữ khung đóng sau khi chọn (5: nhánh riêng trong `applyFrames` của T-030). Các câu khác chỉ là chi tiết: thời lượng tính giữ khung (2), mức nổi khi giữ khác nhau (3), dấu giữ trên khung nhỏ (4), lệch ảnh thiết kế (8). Trả lời 1 và 5 theo đề xuất thì B về 1 (tổng 7) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí của ticket có test tự động; "hiện lâu hơn lúc phát" chỉ kiểm phần dữ liệu ở đây, phần phát ở T-035; bảng giữ khung trên app thật cần máy (nhấn giữ); ảnh chuẩn cần người xem |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt` (vòng tự lưu), `EditorSheets.kt`, `EditorTimeline.kt`, `EditorScreen.kt`, `Fakes.kt`, `EditorScreenScreenshotTest.kt` mà T-030 (và T-065) cũng sửa; sửa hai tệp T-030 tạo (`EditorTimelineSelection.kt`, `EditorTimelineSelectionTest.kt`); phụ thuộc thật vào `afterHistory`, `commitFrames`, `applyFrames`, `frameSelection`, `saveFramesOf` của T-030 |
| E. Độ mới của kỹ thuật | 1 | Biến thể nhỏ của mẫu có sẵn: bảng như bảng "Onion skin", ghi như `saveOnionSkin`, bước như `FramesStep` của T-030; `pluralStringResource` có số thập phân theo ngôn ngữ là chi tiết mới nhỏ, đã chạy thử |
| **Tổng** | 8 | **Mức: Trung bình** |

Ticket chấm sơ bộ `low`, cỡ S. Plan ra Trung bình vì A, B, D đều 2: hai bảng, vòng lưu và phụ thuộc T-030 làm phạm vi thật cỡ M, hai câu hỏi mở ảnh hưởng cách làm.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `EditorViewModel.kt` (vòng tự lưu, `setSheet`, khôi phục `KEY_SHEET`), `EditorSheets.kt` (`EditorSheetActions`, `EditorSheetHost`), `EditorToolSettings.kt` (`EditorSheet`), `EditorTimeline.kt`, `EditorScreen.kt` (`EditorTestTags`, `BackHandler`), `EditorRepository.kt`, `DefaultEditorRepository.kt`, `Fakes.kt`, `EditorScreenScreenshotTest.kt`, `EditorScreenTest.kt`, `EditorRouteTest.kt`, hai tệp chuỗi, `app/src/deviceScenarios/T-022-bang-co.txt`, `docs/features/editor/design/review/summary.md` (chung với T-030: mỗi task chỉ giữ dòng ảnh của mình, mục 3.2).
- Phụ thuộc T-030 (phụ thuộc thật, `depends_on: [T-030]`): phần giữ khung dùng `frameSelection`, `FrameSelection`, `afterHistory`, `commitFrames`, `applyFrames`, `FramesStep`, `saveFramesOf`, `EditorTimelineActions`, `TimelineSelectionBar`, `EditorTestTags.FRAMES_HOLD`, `FRAME_SELECTION_BAR` và `FakeEditorRepository.savedFrames` của T-030; sửa hai tệp T-030 tạo (`EditorTimelineSelection.kt`, `EditorTimelineSelectionTest.kt`); mục 3.5 viết lại hai test T-030 viết lại hay tạo (`notBuiltControls_callComingSoon`, `selectionBar_buttonsCallTheirCallbacks`). Đã chạy thử trên nhánh thử T-030 (`fd21a63`). Phiên viết T-031 trên nhánh chính đã có T-030. T-030 dừng thì T-031 bị bỏ qua: không làm riêng phần tốc độ khung, vì plan một lượt và mục 3.2, 3.5 nêu tệp, test T-030 tạo (người điều phối đã báo plan T-030 sửa câu của nó cho khớp). Tên hàm hay chữ test của T-030 trên nhánh chính lệch với nhánh thử của nó thì phiên dùng tên thật, cùng hành vi, ghi ở mục 10 (mục 3.5, câu cuối).
- Thứ tự trong `saveRound` sau khi gộp: ô, layer, khung (T-030), onion skin, tốc độ khung (T-031). `saveFrameRate` đọc bản trên đĩa và chỉ đổi `frameRate`, nên không đè danh sách khung `saveFramesOf` vừa ghi; giữ khung không có hàm ghi riêng (đi qua `saveFramesOf`), như plan T-030 yêu cầu.
- Kịch bản emulator: T-030 nối vào `T-024-to-mau.txt` (260 thành 290), T-065 sửa `T-025-hinh-va-chu.txt` (`timeout` 270), T-031 nối vào `T-022-bang-co.txt` (220 thành 240): không tệp nào chung. Tổng `timeout:` của 8 tệp sau cả ba là 1700 (trước phiên 1650), trên ngân sách 1600 (câu hỏi 7).
- T-065 (cùng phiên, chạy trước): chỉ sửa tệp kịch bản `app/src/deviceScenarios/T-025-hinh-va-chu.txt`; không chung tệp với T-031.
- T-035 (phát thử) dựa vào `hold` và `frameRate` mà T-031 cho đổi; không xung đột file trong phiên này.
- T-059 (hình trong khung nhỏ) sẽ ghi lại ảnh `hold-frame_*`, `frame-rate_*` nếu dải khung nhỏ hiện dưới bảng (bảng che hết dòng thời gian ở khung chuẩn: không đổi).
- Đề xuất thứ tự chạy: T-065, T-030, T-031.

**Chạy thử chồng ba task của đợt (2026-12-20, nhánh tham khảo `trial/stack-20261220`, T-065 → T-030 (87010f1) → T-031 gộp trên main, `check.sh` qua 4264 test).** Gộp không xung đột tệp; `saveRound` giữ `framesTaken` của T-030 và ghi theo thứ tự ô, layer, khung, onion, tốc độ khung; `closeHoldSheet()` ở cả ba chỗ đặt `frameSelection = null` (`onFrameSelectionClose`, `onFramesCopy`, `applyFrames`). Một điểm nối: `onHoldChange` lấy các khung chọn lúc chọn mức (`selectedIds()` trước `afterHistory`), như `onFramesDelete` của T-030 sau rà soát (87010f1): mức chọn trong lúc "Duplicate frames" hay "Copy frames" còn đọc ô được đặt cho các khung chọn khi chọn, sau các bản sao; test `EditorHoldTest.duplicateThenHold_queued_holdsFramesSelectedWhenChosen` (viết trước, đỏ trên bản chồng chưa sửa, xanh sau khi sửa; a83e91d). Bản gộp đúng của các tệp: `git fetch origin trial/stack-20261220` rồi `git show FETCH_HEAD:<tệp>` để đối chiếu.

## 7. Điều kiện dừng riêng

- Cần đổi định dạng `project.json` hay sửa `:core:project` (ví dụ đổi khoảng giữ 1 đến 4) để làm được: dừng.
- Code của T-030 trên nhánh chính không có bước hoàn tác cho danh sách khung (`FramesStep`, `commitFrames` hay tương đương) hay không có `saveFrames`: dừng (plan dựa vào chúng).

## 8. Câu hỏi cho người duyệt

1. Đổi tốc độ khung không phải một bước hoàn tác (như cài đặt onion skin, T-029 câu hỏi 6): hoàn tác không trả tốc độ cũ, người dùng chọn lại trên bảng. Đổi giữ khung là một bước (nó đổi nội dung hoạt hình của từng khung). Đồng ý? Muốn tốc độ cũng hoàn tác được thì thêm một bước `FrameRateStep` của cả dự án, cùng mẫu `FramesStep`.
2. Dòng thời lượng tính giữ khung: "48 frames play in X s" với X = tổng số nhịp / fps. Mọi khung 1× thì đúng ví dụ của spec; có khung giữ thì số giây lớn hơn số khung / fps. AI đề xuất cách này vì đó là thời gian phát thật. Phương án khác: chỉ số khung / fps.
3. Các khung chọn giữ khác nhau: bảng "Hold frame" không nổi mức nào; chạm một mức đặt mọi khung chọn về mức đó. Đồng ý?
4. Khung giữ 2× trở lên không có dấu trên dải khung nhỏ (thiết kế không có). Người dùng chỉ thấy mức khi mở lại bảng. Cần dấu (ví dụ "2×" ở góc khung nhỏ) thì cần thiết kế bổ sung, làm ở ticket sau.
5. Chọn một mức trên bảng "Hold frame" đặt giữ khung rồi kết thúc chế độ chọn và đóng bảng, như mọi thao tác khung của T-030 (nhân bản, xóa cũng kết thúc chế độ chọn). Đóng bảng bằng nút đóng hay Back (chưa chọn mức) thì về thanh chọn; Back nữa đóng chế độ chọn, rồi rời màn. Đồng ý? Phương án khác: giữ chế độ chọn và bảng sau khi chọn (cần một nhánh riêng trong `applyFrames` của T-030).
6. `token_estimate` để trung vị cỡ M (17,6M) theo quy tắc vì phạm vi thật cỡ M; ticket ghi S (6,6M).
7. Kịch bản emulator: nhánh chính đã vượt ngân sách `DEVICE_SCENARIOS_BUDGET` 1600 (ADR-0032/L1) trước đợt này (tổng `timeout:` của 8 tệp là 1650); sau T-030 (+30) và T-031 (+20) là 1700. Lần chạy thật gần nhất khoảng 750 giây. AI đề xuất người điều phối quyết khi lập danh sách: nâng ngân sách (đổi thuộc cấu hình CI, không thuộc plan này), hay bớt bước của T-031 (bước tốc độ khung có test JVM đủ, `EditorFrameRateSheetTest.chip_throughViewModel_opensSheet_choiceChangesChip`).
8. Ảnh `EditorScreen_hold-frame_light`, `_dark` lệch thiết kế ở dòng phụ tiêu đề ("Frames 2 to 5 selected" thay "Frame 12 / 48 · saved") và dòng thời gian (thanh chọn, dấu chọn), vì thiết kế vẽ trước luồng chọn nhiều của T-030 mà bảng chỉ mở khi đang chọn nhiều (mục 2); cả bốn ảnh còn các lệch nhỏ đã có ở ảnh bảng onion (dải quảng cáo, "9:41", góc bảng vuông). `design-compare.sh`: `hold-frame` 4.4% và 7.8%, `frame-rate` 4.4% và 10.1%. AI đề xuất chấp nhận lệch (ghi ở mục 4 là lệch chấp nhận trước). Phương án khác: sửa thiết kế `hold-frame` cho có thanh chọn và dòng phụ "Frames … selected" trước khi duyệt.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật
- **Ghi chú:** Duyệt cả đợt 20261220-01 ngày 2026-12-20, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261220-01: ticket T-065, plan T-065, T-030, T-031 và danh sách RUN-20261220-01, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của các plan; đổi ticket T-030 sang rủi ro high, ticket T-031 sang cỡ M, rủi ro medium; đóng PR #120. Tôi vừa duyệt vừa duyệt chéo T-030 vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất, gồm chấp nhận ảnh "Hold frame" lệch thiết kế ở câu 8. Ticket đổi sang cỡ M, rủi ro medium.

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ. -->

### RUN-20261220-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #125, commit merge `27f093d`, 2026-12-20 10:00 UTC).
- **Nhánh, PR:** `claude/T-031-giu-khung`, PR #125. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:**
  - Phiên con làm bước 3 tới 5 trong worktree `../task-T-031`.
  - `git diff 0246cd2 origin/main -- feature/ app/` rỗng (nhánh chính sau T-065, T-030 giống bản chồng), nên mọi tệp của mục 3.2 chép từ `trial/stack-20261220` (`a83e91d`) bằng `git show a83e91d:<tệp>`; phiên con kiểm lại từng tệp trước khi chép.
  - Commit test kèm khung rỗng `49d29af` (khung rỗng phiên con tự viết theo mục 4.1); commit code, chuỗi, kịch bản, sáu ảnh chuẩn, bốn ảnh so sánh và `summary.md` `a3fbf65`. `git diff a83e91d HEAD` chỉ khác ở ảnh.
  - Sáu ảnh chuẩn `EditorScreen_frame-rate_{light,dark,small}`, `EditorScreen_hold-frame_{light,dark,small}` do phiên tự ghi trên Linux; không ảnh có sẵn nào đổi, không phải trả ảnh nào.
  - `design-compare.sh editor`: `frame-rate` sáng 4,4 %, tối 10,1 %; `hold-frame` sáng 4,4 %, tối 7,8 %; `summary.md` chỉ đổi bốn dòng đó.
  - `device-scenario.py check` trên `T-022-bang-co.txt` qua; `timeout:` 220 thành 240.
- **Test viết trước:** 46 test mới (`FrameTimingTest` 5, `EditorFrameRateTest` 7, `EditorFrameRateSheetTest` 7, `DefaultEditorRepositoryTest` 2, `EditorHoldTest` 10, `EditorHoldSheetTest` 8, `EditorRouteTest` 1, `EditorScreenScreenshotTest` 6) và 2 test viết lại.
  - Test JVM mọi module trên khung rỗng: 4264 test, 39 đỏ (37 test mới, 2 test viết lại), đều ở câu khẳng định; module khác không đỏ.
  - Qua ngay: ba test đối chứng plan nêu trước (`EditorFrameRateTest.sameRate_changesNothing`, `EditorHoldTest.noSelection_ignored`, `sameHold_noStep_noWrite`) và sáu screenshot test (chưa có ảnh chuẩn). 0 test phải viết chặt thêm.
  - Người rà soát chạy lại trên `49d29af`: 42 test, 39 đỏ đúng lý do.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 5 ghi chú:
  1. Đường `onFramesCopy` của `closeHoldSheet()` chưa có test riêng (plan chỉ nêu hai đường kia); hành vi hiện đúng.
  2. Test khung thấp chỉ chạy tiếng Anh; chuỗi tiếng Việt dài hơn nhưng xuống dòng, không bị cắt.
  3. Bản dịch đúng nghĩa đi cùng số; câu "hiện trên màn trong" đọc hơi cụt ("hiện trên màn hình trong" tự nhiên hơn), đổi thì cần plan mới vì `sheet_vietnamese` kiểm nguyên câu.
  4. Thiết kế: phần bảng khớp; lệch đã chấp nhận (mục 2, câu hỏi 8) và lệch có sẵn như `onion-settings`; khoảng cách các chip lệch vài px.
  5. Vòng tự lưu, hoàn tác giữ khung, đóng bảng cùng chế độ chọn, thứ tự Back, ADR: đạt.
- **Kết quả CI:**
  - `scripts/check.sh` trên máy: "Test JVM: 4264 test, 0 lỗi. Ảnh screenshot: 230", "Cổng chất lượng: QUA".
  - `pr-check` 50608662791 xanh, một vòng.
  - `main-guard` 50610669581 xanh (guard, ui-test).
- **Lệch so với plan:**
  - Không có phần ngoài mục 3.2 (34 tệp), không có thay đổi ở tệp test sau commit test.
  - Test cũ viết lại theo ADR-0031 đúng câu viết sẵn ở mục 3.5: `EditorScreenTest.notBuiltControls_callComingSoon` (`notBuilt = [PLAY, FPS]`, 2, thành `[PLAY]`, 1) và `EditorTimelineSelectionTest.selectionBar_buttonsCallTheirCallbacks` (nút giữ khung gọi `onComingSoon` một lần, thành mở `sheet HOLD`, `comingSoon` 0).
- **Việc còn lại:** test cho đường `onFramesCopy` của `closeHoldSheet()` và câu tiếng Việt (ghi chú 1, 3), nếu nhóm muốn.
- **Cần người xem:** sáu ảnh chuẩn mới và bốn ảnh so sánh; kết quả `T-022-bang-co.txt` ở `device-session`.
