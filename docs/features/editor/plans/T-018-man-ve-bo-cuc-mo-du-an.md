---
ticket: T-018
title: Màn vẽ: bố cục, mở dự án, cờ
status: done                    # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 20.1M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: [analytics] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order: 3 # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer: Nhật # bắt buộc khi risk_level là high
approved_at: 2026-12-03
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-018: MÀN VẼ: BỐ CỤC, MỞ DỰ ÁN, CỜ

## 1. Tóm tắt

Tạo module `:feature:editor` với bố cục màn vẽ theo thiết kế `EditorScreen_drawing-no-ad`. Chạm thẻ dự án, "Open" trong menu và "Create" đều mở màn này qua một hàm của `AppNavHost`. Màn vẽ bản này chỉ đọc dự án, chưa vẽ và chưa lưu; nút của các ticket sau báo "Coming soon". Bố cục, trạng thái và điều hướng đã chạy thử (mục 4.1).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-1 | Thanh tiêu đề, thanh công cụ 8 nút, cột tùy chọn, dòng thời gian đúng thiết kế | Làm đủ phần nhìn. Bản này không ghi gì nên dòng phụ luôn là "saved"; T-020 nối trạng thái lưu thật |
| KB-1 | Canvas 9:16 ít nhất 50% chiều cao ở 411 × 891, cả khi có dải quảng cáo | Đo được 288 × 512 dp. Dải và khoảng cách của T-040 lấy 72 dp: vùng làm việc còn 595 dp, canvas không đổi cỡ |
| KB-1 | 16:9, 1:1 giữ tỷ lệ; sáng và tối | Làm đủ |
| KB-1 | Vùng chạm 48 dp ở thanh công cụ và cột tùy chọn; 360 × 640 không che, không cắt, cuộn được | Làm đủ, thêm xoay ngang và chia đôi màn hình |
| KB-1 | Cờ Xuất tắt thì không có nút "Export" | Theo dõi `FeatureFlag.EXPORT`. Cờ bật thì nút hiện, bấm báo "Coming soon" tới T-040 |
| KB-1 | Mất mạng hiện popup chung | Vỏ app làm sẵn. Phần tự lưu thuộc T-020 |
| KB-1 | Xoay máy, bị hệ thống dừng rồi quay lại: khung, layer, công cụ giữ nguyên | Khung và công cụ lưu trong `SavedStateHandle`. Chưa chọn được layer (T-027) |
| KB-22 | Cờ tắt: mọi lối mở hiện "Coming soon", ở lại màn, không tạo dự án | Ba lối hiện có đã kiểm cờ lúc bấm (T-009, T-011, T-012). Plan thêm một lần kiểm khi màn vẽ mở, cho trường hợp cờ tắt sau lúc bấm. Lối bài học thuộc T-050 trở đi |

Thiết kế tham chiếu: `features/editor/design/README.md`, ảnh `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark` và số liệu cùng tên trong `design/context/`.

ADR liên quan: ADR-0001, ADR-0003, ADR-0019, ADR-0020, ADR-0024

## 3. Giải pháp

### 3.1. Cách làm

**Module.** `:feature:editor`, gói `com.vgl.draw.animation.feature.editor`; `build.gradle.kts` như `:feature:sample`, thay `:core:data` bằng `:core:project`.

**Dữ liệu.** `EditorRepository`, lớp cài đặt `internal` nhận `ProjectStore` và `FrameRenderer` (đều đã có trong Hilt):

- `open(id): Project?`: `ProjectStore.read`, mọi kết quả khác `Ok` là `null`.
- `frameImage(project, frameIndex): ImageBitmap`: `FrameRenderer.render` ở `RenderSize.forExport(project, project.resolution)`, có nền. Có thể ném `IOException`.
- **Không gọi `ProjectRepository.save` hay ghi tệp nào.** `save` không kiểm dự án còn tồn tại, nên lưu sau khi dự án bị xóa làm nó hiện lại mà không có hình (mục 6).

**Trạng thái.** `EditorUiState`: `Loading`, `Disabled`, `Failed`, `Ready(project, frameIndex, tool, frameImage: ImageBitmap?, exportEnabled, canUndo = false, canRedo = false)`. `EditorTool`: `BRUSH`, `ERASER`, `FILL`, `SELECT`, `SHAPE`, `TEXT`, `CAMERA`, mỗi giá trị có icon và nhãn.

**`EditorViewModel(savedState, repository, featureFlags, analytics, logger)`.**

- `open()` chạy lúc tạo và khi bấm "Try again". Thứ tự: `featureFlags.enabled(EDITOR).first()` là `false` thì `Disabled`, dừng; đọc mã dự án từ `savedState["projectId"]` (tên trường của `EditorDestination`); `repository.open`, `null` thì `Failed`; ghi `project_open`; `Ready`.
- Cờ `EDITOR` chỉ xét trong `open()`. Cờ tắt lúc đang ở màn vẽ thì màn không đóng (câu hỏi 2).
- `project_open`: tham số `frame_count`, `layer_count`, chỉ với `project.isUserProject`. Ghi một lần cho mỗi lần mở: đặt `savedState["opened"] = true` trước khi ghi, nên xoay máy hay hệ thống dựng lại không ghi thêm. Hằng `EVENT_PROJECT_OPEN = "project_open"`.
- `onFrameClick(index)`: lưu mã khung vào `savedState["frame"]`, đặt `frameImage = null`, hủy lần vẽ trước, vẽ khung mới. Lỗi `IOException`: ghi log cảnh báo, gửi hiệu ứng `FrameFailed`; canvas còn màu nền, không giữ hình của khung cũ. Mở lại mà khung đó không còn thì về khung đầu.
- `onToolClick(tool)`: lưu vào `savedState["tool"]`.
- `uiState` ghép trạng thái với `enabled(EXPORT)`, `stateIn(WhileSubscribed(5_000))`.
- Log thẻ `Editor`: mở được, không mở được, cờ tắt, đổi công cụ, lỗi vẽ khung. Không ghi mã hay tên dự án.

**`EditorRoute(onBack, onDisabled, viewModel)`.** `Disabled` gọi `onDisabled` trong `LaunchedEffect(Unit)`. `FrameFailed` và "Coming soon" hiện Snackbar ở đáy vùng làm việc, thông báo mới thay thông báo cũ. Back của máy do `NavHost` xử lý.

**Nút làm gì ở bản này** (câu hỏi 1):

| Nút | Bản này | Ticket làm thật |
| --- | --- | --- |
| Quay lại | Về danh sách dự án | T-040 thêm quảng cáo |
| 7 công cụ | Chạm thì được chọn (chưa vẽ gì); chạm lại công cụ đang chọn thì "Coming soon" | T-019, T-022, T-024, T-025, T-037 |
| Khung nhỏ | Thành khung hiện tại, canvas và số khung đổi theo | T-030 |
| Hoàn tác, làm lại | Mờ, không bấm được (`canUndo`, `canRedo` là `false`) | T-021 |
| "Export", ba chấm, màu, cỡ cọ, độ đậm, layer, chip onion, phát, chip fps, nhân bản khung, thêm khung | "Coming soon" | T-040, T-026, T-022, T-027, T-029, T-035, T-031, T-030 |

**`EditorScreen`, không trạng thái.** Nhận `uiState`, `snackbarHostState`, `onBack`, `onRetry`, `onToolClick`, `onFrameClick`, `onComingSoon`. Gốc là `Surface(color = surface)`: thiếu nó thì icon và tên dự án đen trên nền tối. Trong `Surface` là `BoxWithConstraints`, rồi một cột:

- **Thanh tiêu đề**: cao ít nhất 56 dp (`heightIn`, để cỡ chữ gấp đôi không cắt dòng phụ), lề 4 và 12 dp, cách nhau 2 dp. Nút icon 48 dp. Cột chữ chiếm phần còn lại, mỗi dòng một dòng chữ, dài thì "…". "Export" cao 48 dp, bo 14, icon 20 dp; cửa sổ hẹp hơn 400 dp thì chỉ còn icon, có mô tả "Export".
- **Vùng làm việc** chiếm phần còn lại:
  - Canvas ở giữa, rộng `min(W - 123, (H - 16) × tỷ lệ)` dp, nền là màu nền của dự án (`ProjectBackgroundColors`; nền ảnh thì trắng), trên đó là `frameImage`.
  - Thanh công cụ: rộng 52 dp, lề trái 6, bo 14, `surfaceContainerHigh`, `BiasAlignment(-1f, -0.258f)`, `verticalScroll`, đệm dọc 4. Mỗi nút là ô 48 × 48 dp, hình 44 dp bo 8 bên trong. Nút chọn dùng `selectable`.
  - Cột tùy chọn: rộng 48 dp, lề phải 4, bo 14, `BiasAlignment(1f, -0.39f)`, `verticalScroll`, đệm dọc 4, bốn ô 48 × 48 dp. Ô màu 36 dp màu `secondary`, cỡ cọ 8 (hằng số, chữ từ chuỗi `%d`): giá trị tĩnh tới T-022.
- **Dòng thời gian**, `surfaceContainer`. Hàng nút cao 52 dp: ba nhóm (chip onion và số khung; phát; chip fps và nhân bản) với `SpaceBetween`, `horizontalScroll` kèm `widthIn(min = bề rộng)`, nên chữ lớn hay màn 320 dp thì cuộn ngang. Chip là ô bấm cao 48 dp. Hàng khung cao 64 dp:
  - Khung nhỏ rộng `min(64, 64 × tỷ lệ)` dp, cách nhau 6, bo 8, khung hiện tại viền `primary` 2 dp. Khung nhỏ chỉ vẽ màu nền; hình trong khung nhỏ do T-019 thêm.
  - Dải là `LazyRow` rộng đúng một số nguyên khung (`shown`), sau nó là nút thêm khung 36 × 64 dp, viền nét đứt. Nút này luôn thấy.
  - Vị trí cuộn: `remember(shown) { LazyListState(max(0, frameIndex - min(3, shown - 1))) }`. Không dùng `rememberLazyListState`: nó giữ vị trí cũ sau khi xoay, và khung hiện tại có thể nằm ngoài dải.
- **Cửa sổ rộng từ 560 dp và thấp hơn 480 dp** (điện thoại xoay ngang, kể cả máy 360 × 640 có thanh 3 nút ở cạnh bên, còn 592 × 336): dòng thời gian còn một hàng cao 72 dp, dải khung bên trái, hàng nút rộng 343 dp bên phải.
- `Loading`: thanh tiêu đề chỉ có nút quay lại. `Failed`: thêm "Can't open this project." và nút chữ "Try again" ở giữa.
- `testTag`: `editor_screen`, `editor_back`, `editor_status`, `editor_undo`, `editor_redo`, `editor_export`, `editor_canvas`, `editor_toolbar`, `editor_tool_<tên thường>`, `editor_more`, `editor_options`, `editor_color`, `editor_size`, `editor_opacity`, `editor_layers`, `editor_timeline`, `editor_onion`, `editor_play`, `editor_fps`, `editor_duplicate`, `editor_frames`, `editor_frame_<chỉ số>`, `editor_add_frame`, `editor_retry`.

**Vỏ app.** `EditorDestination(val projectId: String)`; `editorScreen(onBack, onDisabled)`. Trong `AppNavHost`:

```kotlin
// The first project wins: the list still receives taps while it animates away. Create leaves the back stack.
val openProject: (ProjectId) -> Unit = { id ->
    if (navController.currentDestination?.hasRoute<EditorDestination>() != true) {
        navController.navigate(EditorDestination(id.value)) { popUpTo<ProjectsDestination>() }
    }
}
```

- `ProjectsCallbacks` và `NewProjectCallbacks` thêm `onOpenProject: (ProjectId) -> Unit`, đều nhận `openProject`. Hai đích mặc định của `AppScreens` truyền `it.onOpenProject` thay cho `null` (quên thì test vỏ app không bắt được, kịch bản emulator bắt được).
- `EditorCallbacks(onBack, onDisabled)`, `AppScreens.editor`. `onBack`: `popBackStack<EditorDestination>(inclusive = true)`. `onDisabled`: như vậy, trả `true` thì hiện "Coming soon" bằng Snackbar của vỏ app (tách phần có sẵn trong `onSelectTab` thành `showComingSoon`). Lời giao rà soát PR nêu đích danh hai đích mặc định `projects` và `newProject` của `AppScreens`, vì test JVM không kiểm được chúng.
- Sửa KDoc và chú thích còn nói chưa có màn vẽ.

**Khi T-015 hay T-017 đã merge hay chưa.** Plan chỉ thêm dòng, không dựa vào hai task này.

| File | T-015 đã merge | T-017 đã merge | Chưa merge |
| --- | --- | --- | --- |
| `AppNavHost.kt` | Giữ `AppScreens.onboarding`, `OnboardingCallbacks` | Giữ `SettingsCallbacks.onRestoreFile` | Không thêm gì của hai task |
| `AppNavHostTest.kt` | Giữ đích giả Onboarding, thêm đích giả màn vẽ | Giữ đích giả Cài đặt của T-017 | Chỉ thêm đích giả màn vẽ |
| `settings.gradle.kts`, `app/build.gradle.kts` | Giữ dòng `:feature:onboarding` | Không đổi | Thêm một dòng `:feature:editor` |
| `T-011-tao-du-an.txt` | Giữ các dòng onboarding và `timeout` 180 | Không đổi | `timeout` 150 thành 180 |

**Icon.** Vector trong `res/drawable/`, tên có tiền tố `ic_editor_` vì `:feature:settings` và `:feature:onboarding` đã có `ic_arrow_back`, `ic_brush`, và khi build app bản này đè bản kia mà không báo; `viewportWidth`/`viewportHeight` 960, `<group android:translateY="960">`, `fillColor` `@android:color/white`; `ic_editor_arrow_back` đặt `android:autoMirrored="true"`. `pathData` từ Material Symbols Rounded (Apache 2.0, tải 2026-12-03), dán sẵn vì phiên không gọi máy chủ ngoài:

- `ic_editor_add.xml`:
  `M440-440H240q-17 0-28.5-11.5T200-480q0-17 11.5-28.5T240-520h200v-200q0-17 11.5-28.5T480-760q17 0 28.5 11.5T520-720v200h200q17 0 28.5 11.5T760-480q0 17-11.5 28.5T720-440H520v200q0 17-11.5 28.5T480-200q-17 0-28.5-11.5T440-240v-200Z`
- `ic_editor_animation.xml`:
  `M360-80q-58 0-109-22t-89-60q-38-38-60-89T80-360q0-81 42-148t110-102q20-39 49.5-68.5T350-728q33-68 101-110t149-42q58 0 109 22t89 60q38 38 60 89t22 109q0 85-42 150T728-350q-20 39-49.5 68.5T610-232q-35 68-102 110T360-80Zm0-80q33 0 63.5-10t56.5-30q-58 0-109-22t-89-60q-38-38-60-89t-22-109q-20 26-30 56.5T160-360q0 42 16 78t43 63q27 27 63 43t78 16Zm120-120q33 0 64.5-10t57.5-30q-59 0-110-22.5T403-403q-38-38-60.5-89T320-602q-20 26-30 57.5T280-480q0 42 15.5 78t43.5 63q27 28 63 43.5t78 15.5Zm120-120q18 0 34.5-3t33.5-9q22-60 6.5-115.5T621-621q-38-38-93.5-53.5T412-668q-6 17-9 33.5t-3 34.5q0 42 15.5 78t43.5 63q27 28 63 43.5t78 15.5Zm160-78q20-26 30-57.5t10-64.5q0-42-15.5-78T741-741q-27-28-63-43.5T600-800q-35 0-65.5 10T478-760q59 0 110 22.5t89 60.5q38 38 60.5 89T760-478Z`
- `ic_editor_arrow_back.xml`:
  `m313-440 196 196q12 12 11.5 28T508-188q-12 11-28 11.5T452-188L188-452q-6-6-8.5-13t-2.5-15q0-8 2.5-15t8.5-13l264-264q11-11 27.5-11t28.5 11q12 12 12 28.5T508-715L313-520h447q17 0 28.5 11.5T800-480q0 17-11.5 28.5T760-440H313Z`
- `ic_editor_brush.xml`:
  `M240-120q-45 0-89-22t-71-58q26 0 53-20.5t27-59.5q0-50 35-85t85-35q50 0 85 35t35 85q0 66-47 113t-113 47Zm0-80q33 0 56.5-23.5T320-280q0-17-11.5-28.5T280-320q-17 0-28.5 11.5T240-280q0 23-5.5 42T220-202q5 2 10 2h10Zm230-160L360-470l358-358q11-11 27.5-11.5T774-828l54 54q12 12 12 28t-12 28L470-360Zm-190 80Z`
- `ic_editor_format_color_fill.xml`:
  `m332-932 315 315q23 23 23 57t-23 57L457-313q-23 23-57 23t-57-23L153-503q-23-23-23-57t23-57l190-191-68-68q-12-12-11.5-28t12.5-28q12-11 28-11.5t28 11.5Zm68 181L209-560h382L400-751Zm360 471q-33 0-56.5-23.5T680-360q0-21 12.5-45t27.5-45q9-12 19-25t21-25q11 12 21 25t19 25q15 21 27.5 45t12.5 45q0 33-23.5 56.5T760-280ZM160 0q-33 0-56.5-23.5T80-80q0-33 23.5-56.5T160-160h640q33 0 56.5 23.5T880-80q0 33-23.5 56.5T800 0H160Z`
- `ic_editor_ink_eraser.xml`:
  `M690-240h150q17 0 28.5 11.5T880-200q0 17-11.5 28.5T840-160H610l80-80Zm-483 80q-8 0-15.5-3t-13.5-9l-73-73q-23-23-23.5-57t22.5-58l440-456q23-24 56.5-24t56.5 23l199 199q23 23 23 57t-23 57L532-172q-6 6-13.5 9t-15.5 3H207Zm279-80 314-322-198-198-442 456 64 64h262Zm-6-240Z`
- `ic_editor_ios_share.xml`:
  `M240-40q-33 0-56.5-23.5T160-120v-440q0-33 23.5-56.5T240-640h80q17 0 28.5 11.5T360-600q0 17-11.5 28.5T320-560h-80v440h480v-440h-80q-17 0-28.5-11.5T600-600q0-17 11.5-28.5T640-640h80q33 0 56.5 23.5T800-560v440q0 33-23.5 56.5T720-40H240Zm200-727-36 36q-12 12-28 11.5T348-732q-11-12-11.5-28t11.5-28l104-104q12-12 28-12t28 12l104 104q11 11 11 27.5T612-732q-12 12-28.5 12T555-732l-35-35v407q0 17-11.5 28.5T480-320q-17 0-28.5-11.5T440-360v-407Z`
- `ic_editor_lasso_select.xml`:
  `M479-82q-35 0-69.5-5.5T343-106q-12-4-19.5-14t-7.5-24q0-17 11.5-28.5T356-184l14 2q27 9 53.5 14.5T479-162q17 0 28.5 11.5T519-122q0 17-11.5 28.5T479-82Zm160-40q-17 0-28.5-11.5T599-162v-160q0-17 11.5-28.5T639-362h160q17 0 28.5 11.5T839-322q0 17-11.5 28.5T799-282h-64l84 84q11 11 11.5 27.5T819-142q-11 11-28 11t-28-11l-84-84v64q0 17-11.5 28.5T639-122Zm-414-66q-8 0-15.5-3.5T197-200q-33-32-57-70t-39-81q-2-4-2-14 0-17 11.5-28.5T139-405q14 0 24 8t14 20q12 35 31 65t45 56q5 5 8.5 12.5T265-228q0 17-11.5 28.5T225-188Zm614-254q-17 0-28.5-11.5T799-482q0-29-5.5-55.5T779-591q-2-4-2-14 0-17 11.5-28.5T817-645q14 0 24 7.5t14 19.5q13 32 18.5 66.5T879-482q0 17-11.5 28.5T839-442Zm-718-38q-17 0-28.5-11.5T81-520v-7q6-45 21-88t39-81q5-8 14-13.5t20-5.5q17 0 28.5 11.5T215-675q0 6-2 12t-5 11q-20 31-31 65.5T161-516q-2 15-13 25.5T121-480Zm612-216q-8 0-15.5-3.5T705-708q-26-26-56-45t-65-31q-12-4-20-14t-8-24q0-17 11.5-28.5T596-862l14 2q43 15 81 39t70 57q5 5 8.5 12.5T773-736q0 17-11.5 28.5T733-696Zm-447-50q-17 0-28.5-11.5T246-786q0-11 5.5-20t13.5-14q38-24 81-39t88-21h7q17 0 28.5 11.5T481-840q0 16-10.5 27T445-800q-36 5-70.5 16T309-753q-5 3-11 5t-12 2Z`
- `ic_editor_layers.xml`:
  `M161-366q-16-12-15.5-31.5T162-429q11-8 24-8t24 8l270 209 270-209q11-8 24-8t24 8q16 12 16.5 31.5T799-366L529-156q-22 17-49 17t-49-17L161-366Zm270 8L201-537q-31-24-31-63t31-63l230-179q22-17 49-17t49 17l230 179q31 24 31 63t-31 63L529-358q-22 17-49 17t-49-17Zm49-64 230-178-230-178-230 178 230 178Zm0-178Z`
- `ic_editor_library_add.xml`:
  `M560-400q17 0 28.5-11.5T600-440v-80h80q17 0 28.5-11.5T720-560q0-17-11.5-28.5T680-600h-80v-80q0-17-11.5-28.5T560-720q-17 0-28.5 11.5T520-680v80h-80q-17 0-28.5 11.5T400-560q0 17 11.5 28.5T440-520h80v80q0 17 11.5 28.5T560-400ZM320-240q-33 0-56.5-23.5T240-320v-480q0-33 23.5-56.5T320-880h480q33 0 56.5 23.5T880-800v480q0 33-23.5 56.5T800-240H320Zm0-80h480v-480H320v480ZM160-80q-33 0-56.5-23.5T80-160v-520q0-17 11.5-28.5T120-720q17 0 28.5 11.5T160-680v520h520q17 0 28.5 11.5T720-120q0 17-11.5 28.5T680-80H160Zm160-720v480-480Z`
- `ic_editor_more_horiz.xml`:
  `M240-400q-33 0-56.5-23.5T160-480q0-33 23.5-56.5T240-560q33 0 56.5 23.5T320-480q0 33-23.5 56.5T240-400Zm240 0q-33 0-56.5-23.5T400-480q0-33 23.5-56.5T480-560q33 0 56.5 23.5T560-480q0 33-23.5 56.5T480-400Zm240 0q-33 0-56.5-23.5T640-480q0-33 23.5-56.5T720-560q33 0 56.5 23.5T800-480q0 33-23.5 56.5T720-400Z`
- `ic_editor_opacity.xml`:
  `M480-120q-133 0-226.5-92T160-436q0-65 25-121.5T254-658l184-181q9-8 20-12.5t22-4.5q11 0 22 4.5t20 12.5l184 181q44 44 69 100.5T800-436q0 132-93.5 224T480-120ZM242-400h474q12-72-13.5-123T650-600L480-768 310-600q-27 26-53 77t-15 123Z`
- `ic_editor_play_arrow.xml`:
  `M320-273v-414q0-17 12-28.5t28-11.5q5 0 10.5 1.5T381-721l326 207q9 6 13.5 15t4.5 19q0 10-4.5 19T707-446L381-239q-5 3-10.5 4.5T360-233q-16 0-28-11.5T320-273Zm80-207Zm0 134 210-134-210-134v268Z`
- `ic_editor_redo.xml`:
  `M648-560H396q-63 0-109.5 40T240-420q0 60 46.5 100T396-280h244q17 0 28.5 11.5T680-240q0 17-11.5 28.5T640-200H396q-97 0-166.5-63T160-420q0-94 69.5-157T396-640h252l-76-76q-11-11-11-28t11-28q11-11 28-11t28 11l144 144q6 6 8.5 13t2.5 15q0 8-2.5 15t-8.5 13L628-428q-11 11-28 11t-28-11q-11-11-11-28t11-28l76-76Z`
- `ic_editor_shapes.xml`:
  `M600-360ZM400-80q-33 0-56.5-23.5T320-160v-40q0-17 11.5-28.5T360-240q17 0 28.5 11.5T400-200v40h400v-400h-40q-17 0-28.5-11.5T720-600q0-17 11.5-28.5T760-640h40q33 0 56.5 23.5T880-560v400q0 33-23.5 56.5T800-80H400Zm-40-240q-117 0-198.5-81.5T80-600q0-117 81.5-198.5T360-880q117 0 198.5 81.5T640-600q0 117-81.5 198.5T360-320Zm0-80q83 0 141.5-58.5T560-600q0-83-58.5-141.5T360-800q-83 0-141.5 58.5T160-600q0 83 58.5 141.5T360-400Zm0-200Z`
- `ic_editor_title.xml`:
  `M420-680H260q-25 0-42.5-17.5T200-740q0-25 17.5-42.5T260-800h440q25 0 42.5 17.5T760-740q0 25-17.5 42.5T700-680H540v460q0 25-17.5 42.5T480-160q-25 0-42.5-17.5T420-220v-460Z`
- `ic_editor_undo.xml`:
  `M320-200q-17 0-28.5-11.5T280-240q0-17 11.5-28.5T320-280h244q63 0 109.5-40T720-420q0-60-46.5-100T564-560H312l76 76q11 11 11 28t-11 28q-11 11-28 11t-28-11L188-572q-6-6-8.5-13t-2.5-15q0-8 2.5-15t8.5-13l144-144q11-11 28-11t28 11q11 11 11 28t-11 28l-76 76h252q97 0 166.5 63T800-420q0 94-69.5 157T564-200H320Z`
- `ic_editor_videocam.xml`:
  `M160-160q-33 0-56.5-23.5T80-240v-480q0-33 23.5-56.5T160-800h480q33 0 56.5 23.5T720-720v180l126-126q10-10 22-5t12 19v344q0 14-12 19t-22-5L720-420v180q0 33-23.5 56.5T640-160H160Zm0-80h480v-480H160v480Zm0 0v-480 480Z`

**Chữ** (tiếng Anh, tiếng Việt; tên chuỗi có tiền tố `editor_`). Trên thiết kế: "Frame %d / %d · saved" ("Khung %d / %d · đã lưu"), "Export" ("Xuất"), "Onion %d · %d" (giữ nguyên), "%d fps" (giữ nguyên). Mô tả cho trình đọc màn hình: "Back" ("Quay lại"), "Undo" ("Hoàn tác"), "Redo" ("Làm lại"), "Brush" ("Cọ"), "Eraser" ("Tẩy"), "Fill" ("Tô màu"), "Select" ("Chọn vùng"), "Shape" ("Hình"), "Text" ("Chữ"), "Camera" ("Camera"), "More tools" ("Công cụ khác"), "Color" ("Màu"), "Brush size" ("Cỡ cọ"), "Opacity" ("Độ đậm"), "Layers" ("Lớp"), "Play" ("Phát"), "Duplicate frame" ("Nhân bản khung"), "Add frame" ("Thêm khung"), "Frame %d" ("Khung %d"). Thông báo: "Coming soon" ("Sắp ra mắt"), "Can't open this project." ("Không mở được dự án này."), "Try again" ("Thử lại"), "Couldn't show this frame." ("Không hiện được khung này."). "%d / %d" và cỡ cọ "%d" là chuỗi `translatable="false"`.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `settings.gradle.kts` | Thêm `include(":feature:editor")` |
| Sửa | `app/build.gradle.kts` | Thêm `implementation(project(":feature:editor"))` |
| Tạo | `feature/editor/build.gradle.kts` | Như mục 3.1 |
| Tạo | `feature/editor/consumer-rules.pro` | Chép từ `:feature:sample` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | Interface |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Lớp cài đặt |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/di/EditorModule.kt` | Hilt module |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `EditorUiState`, `EditorTool` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Mục 3.1 |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | `EditorRoute`, `EditorScreen`, thanh tiêu đề, `EditorTestTags` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Canvas, thanh công cụ, cột tùy chọn |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimeline.kt` | Dòng thời gian |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/navigation/EditorNavigation.kt` | `EditorDestination`, `editorScreen` |
| Tạo | `feature/editor/src/main/res/values/strings.xml` | Chữ tiếng Anh |
| Tạo | `feature/editor/src/main/res/values-vi/strings.xml` | Chữ tiếng Việt |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_add.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_animation.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_arrow_back.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_brush.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_format_color_fill.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_ink_eraser.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_ios_share.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_lasso_select.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_layers.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_library_add.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_more_horiz.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_opacity.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_play_arrow.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_redo.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_shapes.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_title.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_undo.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_videocam.xml` | Vector (mục 3.1) |
| Tạo | `feature/editor/src/test/resources/robolectric.properties` | Chép từ `:feature:sample` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/MainDispatcherRule.kt` | Chép từ `:feature:sample` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository`, `FakeFeatureFlags`, `RecordingAnalytics`, dự án mẫu 48 khung |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModelTest.kt` | Unit test |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Test kho |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Test bố cục |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Route với ViewModel thật và kho giả |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Ảnh chuẩn |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_drawing-no-ad_light.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_drawing-no-ad_dark.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_drawing-no-ad_small.png` | Ảnh chuẩn, khung 360 × 640 |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_drawing-no-ad_landscape.png` | Ảnh chuẩn, khung 640 × 360 |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavHost.kt` | Mục 3.1, Vỏ app |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavHostTest.kt` | Đích giả màn vẽ và test mới |
| Sửa | `app/src/deviceScenarios/T-011-tao-du-an.txt` | Sau "Create" là màn vẽ (mục 4) |
| Tạo | `docs/features/editor/design/review/EditorScreen_drawing-no-ad_light_compare.png` | Do `scripts/design-compare.sh editor` sinh |
| Tạo | `docs/features/editor/design/review/EditorScreen_drawing-no-ad_dark_compare.png` | Do `scripts/design-compare.sh editor` sinh |
| Tạo | `docs/features/editor/design/review/summary.md` | Do `scripts/design-compare.sh editor` sinh |

Nơi khác đọc file mà plan sửa, đều không bị ảnh hưởng:

- `settings.gradle.kts` (thêm một dòng `include`): `app/src/test/kotlin/com/vgl/draw/animation/network/NetworkDialogLanguageTest.kt`, `core/ads/src/test/kotlin/com/vgl/draw/animation/core/ads/AdsTestThemeMatchTest.kt`, `core/designsystem/src/test/kotlin/com/vgl/draw/animation/core/designsystem/BrandTaglineLanguageTest.kt`, `feature/loading/src/test/kotlin/com/vgl/draw/animation/feature/loading/LoadingScreenLanguageTest.kt` chỉ tìm thư mục gốc của repo; `.github/workflows/pr-check.yml` dùng tên file trong bộ lọc đường dẫn; `scripts/ads-plan.py` đọc tên dự án; `scripts/tests/run.sh` kiểm mọi module nằm dưới `UI_PATHS`, đã có `feature/`.
- `app/build.gradle.kts` (thêm một dòng `implementation`): `app/src/test/kotlin/com/vgl/draw/animation/ProductionPropertiesTest.kt`, `scripts/setup-check.sh`, `scripts/release.sh` (không chạm), `scripts/ui-test-verdict.sh`, `scripts/tests/run.sh` đọc phần khác của file.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: `feature_editor_enabled` (`FeatureFlag.EDITOR`), `feature_export_enabled` (`FeatureFlag.EXPORT`), đã có, bật sẵn trên staging
- Quảng cáo: Không chạm (`editor_top_native`, `editor_exit_inter` thuộc T-040)
- Sự kiện phân tích: `project_open` với `frame_count`, `layer_count` (spec mục 6, đã duyệt)
- File R2: Không chạm
- **Quyền truy cập:** Không thêm quyền nào; không thêm: `CAMERA` (`EditorTool.CAMERA` là tên công cụ camera ảo, không dùng camera của máy)
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py`: "Cần xem trước" 0 test, "Nên xem" 5 test. Ba test `AppNavHostTest.recreate_*` đi qua `fakeScreens` và giữ nguyên câu khẳng định; `ScreenNameTest` và `NetworkDialogControllerTest` chỉ nhắc `AppNavHost` trong chú thích. Đã chạy cả gói `navigation` trên bản thử (mục 4.1): không test có sẵn nào đỏ.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Trong app, chạm thẻ báo "Coming soon" (vỏ app truyền `null`) | Mở màn vẽ | Không có: `ProjectsRouteTest.openProject_withoutDestination_showsComingSoon` truyền `null` trực tiếp, hành vi của `ProjectsRoute` không đổi | Giữ |
| Trong app, "Create" xong về danh sách | Mở màn vẽ | Không có test JVM: `NewProjectRouteTest.created_noEditorDestination_closes` truyền `null` trực tiếp. Kịch bản emulator `T-011-tao-du-an.txt` chờ danh sách ngay sau "Create" | Giữ test; sửa kịch bản theo mục 4 |
| `AppScreens` giả không có đích màn vẽ | Có đích giả | `AppNavHostTest` (mọi test dùng `fakeScreens`) | Giữ mọi câu khẳng định, chỉ thêm dữ liệu (ADR-0029). `AppNavHostFoldTest` không mở màn vẽ nên không sửa |

## 4. Kiểm thử

Test đo kích thước dùng `GraphicsMode.NATIVE`, dự án mẫu 48 khung, đứng ở khung 12. Vị trí lấy từ `positionInRoot` và `size`, không dùng `boundsInRoot` (bị cắt theo vùng cuộn). Test có `mainClock.autoAdvance = false` gọi `waitForIdle()` quanh mỗi `advanceTimeByFrame()`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-1: đủ thành phần, đúng chữ | Compose UI test | `EditorScreenTest.allControls_present`: mọi tag của mục 3.1; chữ "Bouncing ball", "Frame 12 / 48 · saved", "Export", "Onion 2 · 1", "12 / 48", "12 fps"; 8 khung nhỏ nằm trong dải, khung 12 được chọn |
| KB-1: canvas 9:16 từ 50% chiều cao | Compose UI test | `EditorScreenTest.canvas916_atLeastHalfHeight`, 411 × 891: cao ít nhất 446 dp (đo được 512). `canvas916_withStripSpace_sameSize`: bọc màn trong khung thấp hơn 72 dp, canvas vẫn 288 × 512 |
| KB-1: 16:9, 1:1 | Compose UI test | `EditorScreenTest.canvasRatio_kept`: 288 × 162 và 288 × 288 dp (sai số 1 dp), nằm trọn giữa thanh công cụ và cột tùy chọn |
| KB-1: vùng chạm 48 dp | Compose UI test | `EditorScreenTest.toolsAndOptions_48dp_noOverlap`: 8 nút trái và 4 mục phải, mỗi mục ít nhất 48 × 48 dp, mép trên của mục sau không nằm trên mép dưới của mục trước |
| KB-1: không che, không cắt | Compose UI test | `EditorScreenTest.everyControl_reachable`, chạy ở 360 × 640, 360 × 568 (trừ thanh hệ thống), 640 × 312, 592 × 336 và 360 × 320: 8 nút trái, 4 mục phải và các nút của hàng nút dòng thời gian thì `performScrollTo()` trước; nút quay lại, hoàn tác, làm lại, "Export" và thêm khung nằm ngoài vùng cuộn nên kiểm thẳng (`performScrollTo()` ở đó ném lỗi). Mỗi nút thấy đủ 48 dp, riêng thêm khung thấy đủ 36 × 64 dp; canvas không chồng thanh công cụ, cột tùy chọn, dòng thời gian; cao ít nhất 300, 300, 160, 180 và 100 dp theo thứ tự |
| KB-1: màn 360 × 640 | Compose UI test | `EditorScreenTest.small_canvasAtLeastHalfHeight` (đo được 421 dp); `small_exportIsIconWithLabel`: không có chữ "Export", có mô tả "Export"; đối chứng 411 dp có chữ |
| Cỡ chữ gấp đôi | Compose UI test | `EditorScreenTest.largeText_statusNotCut`, 360 × 640, `fontScale = 2`: mép dưới dòng phụ không quá mép trên canvas, cao đủ 32 dp |
| Khung hiện tại luôn thấy | Compose UI test | `EditorScreenTest.currentFrame_visible`: dự án 16:9 ở 640 × 312, khung 12 nằm trọn trong dải |
| KB-1: sáng, tối | Compose UI test | `EditorScreenTest.dark_titleUsesOnSurface`: đọc màu từ `TextLayoutResult` của tên dự án; nút quay lại đo điểm ảnh của `decorView`. Đối chứng đã thấy: thiếu `Surface` thì chữ đen trên nền tối |
| KB-1: cờ Xuất | Unit test, Compose UI test | `EditorViewModelTest.exportFlag_followsFlow` (bật, tắt, bật); `EditorScreenTest.exportOff_noButton`; đối chứng trong cùng test: cờ bật thì có nút |
| KB-1: xoay máy | Compose UI test | `EditorRouteTest.recreate_keepsFrameAndTool`: `NavHost` với `EditorDestination` thật, `viewModel { EditorViewModel(createSavedStateHandle(), ...) }`; chọn khung 2 và công cụ tô, `ActivityScenario.recreate()`, vẫn chọn. Test này cũng kiểm khóa `projectId` |
| KB-1: hệ thống dừng app | Unit test | `EditorViewModelTest.newViewModel_sameSavedState_keepsFrameAndTool`; `savedFrameGone_opensFirstFrame` |
| Chọn khung | Unit test | `EditorViewModelTest.frameClick_showsThatFrame`; `twoQuickFrames_lastWins` (kho giả trả khung đầu sau khung hai); `frameFails_dropsOldImageAndReports`, đối chứng: khung vẽ được thì có hình |
| Nút chưa có | Compose UI test | `EditorScreenTest.notBuiltControls_callComingSoon`: 11 nút của bảng mục 3.1 và công cụ đang chọn, mỗi nút một lần gọi; `undoRedo_disabled` (đối chứng: `canUndo`, `canRedo` là `true` thì hai nút bấm được); `otherTool_selects`. `EditorRouteTest.comingSoon_showsMessage` |
| `project_open` | Unit test | `EditorViewModelTest.open_logsOnce` (48 khung, 1 layer, tham số `"48"`, `"1"`); `restored_doesNotLogAgain` (trạng thái tới `Ready`, và lần mở đầu tiên ghi đúng một sự kiện); `openedAgain_logsAgain` (`SavedStateHandle` mới); `failedThenRetry_logsOnce`; `lesson_doesNotLog` (trạng thái tới `Ready`; đối chứng: dự án thường ghi đúng một sự kiện) |
| Không mở được | Unit test, Compose UI test | `EditorViewModelTest.missingProject_failed_retryOpens`; `EditorScreenTest.failed_showsMessageAndRetry`, nút quay lại vẫn bấm được |
| Kho | Robolectric | `DefaultEditorRepositoryTest.open_onlyReadable`: `Ok` trả dự án; `NotFound`, `Corrupt`, `NewerVersion` trả `null`. `frameImage_projectSizeWithBackground`: 1080 × 1920, `includeBackground = true` |
| KB-22: ba lối mở | Đã có | `ProjectsViewModelTest.clickReadable_editorOff_emitsComingSoon`, `ProjectMenuViewModelTest.menuOpen_editorOff_emitsComingSoon`, `NewProjectViewModelTest.editorOff_comingSoonNoCreate` |
| KB-22: cờ tắt sau lúc bấm | Unit test, test vỏ app | `EditorViewModelTest.flagOff_disabled`: không đọc kho, không có sự kiện; `retry_flagOffMeanwhile_disabled`; `flagTurnsOffWhileOpen_staysOpen`. `EditorRouteTest.disabled_callsOnDisabledOnce`. `AppNavHostTest.editorDisabled_backToListWithMessage` |
| Mở từ danh sách và màn Tạo dự án | Test vỏ app | `AppNavHostTest.editor_opensFromProjects` (đúng mã dự án); `editor_twoQuickOpens_firstWins`; `editor_fromNewProject_backReturnsToProjects`; `editor_backTwice_staysInApp`; `editor_hasNoNavigationBar` (đối chứng: danh sách có thanh); `recreate_keepsEditorScreen` |
| Đúng thiết kế | Screenshot test | `EditorScreen_drawing-no-ad_light.png`, `EditorScreen_drawing-no-ad_dark.png`, khung `en-w411dp-h891dp-xxhdpi`, chừa 28 dp phía trên cho thanh trạng thái, onion bật, `canUndo`, `canRedo` là `true`, canvas trắng; `scripts/design-compare.sh editor` |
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
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `EditorScreen_drawing-no-ad_small.png` |
| Xoay ngang | Screenshot test khung `w640dp-h360dp-land-xxhdpi` | `EditorScreen_drawing-no-ad_landscape.png` |
| Tạo dự án mở màn vẽ, xoay ngang, Back, mở lại từ thẻ | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-011-tao-du-an.txt`) | Sửa kịch bản như dưới |
| Dự án nền ảnh hiện đúng ảnh trên canvas | Kiểm tra thủ công (người: xem trên bản staging) | Tạo dự án với nền "Photo" |

Kịch bản `T-011-tao-du-an.txt`: `criterion` đổi thành `Từ danh sách trống bấm "New animation" rồi "Create" thì mở màn vẽ; Back về danh sách có một dự án mới; chạm thẻ mở lại màn vẽ`; `timeout` là 180 (T-015 đã đặt thì giữ). Kịch bản chạy thật 68 giây ở RUN-20261203-02; các bước mới ước thêm khoảng 60 giây, chưa đo. Ngay sau `tap id=new_project_create`, thêm:

```text
wait id=editor_canvas 30
expect idp=editor_tool_
shot editor
device rotate landscape
wait id=editor_canvas 20
expect idp=editor_tool_
expect id=editor_add_frame
shot editor_landscape
device rotate portrait
wait id=editor_canvas 20
back
```

Cuối tệp, thêm:

```text
tap idp=project_card_
wait id=editor_canvas 20
back
wait id=projects_screen 20
```

**Ngoại lệ viết test trước:** chuỗi, icon, file build, `consumer-rules.pro`, `robolectric.properties` (tài nguyên, cấu hình); ảnh chuẩn (ghi khi màn đã vẽ); kịch bản emulator (chạy ở `device-session` cuối phiên).

### 4.1. Chạy thử

E dưới 2 nên không bắt buộc; đã chạy phần rủi ro vì nó quyết định bố cục và vì plan thêm module.

- **Đã chạy thử:** bản thử của cả module và phần nối `AppNavHost`, trong worktree từ `676593d`, 2026-12-03, không commit, đã xóa. Không chạy `scripts/check.sh`.
- **Lệnh:** `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`; `./gradlew :app:testStagingDebugUnitTest --tests '*navigation*'`; `./gradlew :app:assembleStagingRelease`.
- **Bố cục, số đo thật (dp):**

| Cửa sổ | Canvas | Phần chiều cao | Thanh công cụ thấy được / cần 392 |
| --- | --- | --- | --- |
| 411 × 891, 9:16 | 288 × 512 | 57% | 392 |
| 411 × 891, 16:9 | 288 × 162 | | 392 |
| 360 × 640, 9:16 | 237 × 421 | 66% | 392 |
| 360 × 568 (640 trừ thanh hệ thống), 9:16 | 200 × 356 | 56% của 640 | 372, cuộn được |
| 320 × 640, 9:16 | 197 × 350 | 55% | 392 |
| 640 × 360, 9:16 | 122 × 216 | 60% | 232, cuộn được |
| 592 × 336, 9:16 | 108 × 192 | 57% | 208, cuộn được |
| 560 × 336, 16:9 | 341 × 192 | 57% | 208, cuộn được |
| 640 × 312, 16:9 | 299 × 168 | 54% | 184, cuộn được |
| 891 × 411, 16:9 | 475 × 267 | 65% | 283, cuộn được |
| 360 × 320 (chia đôi), 9:16 | 61 × 108 | 34% | 124, cuộn được |
| 673 × 841, 9:16 | 354 × 629 | 75% | 392 |

- Mọi nút trái và mục phải là 48 × 48 dp, không chồng nhau. Ở mọi cửa sổ trên, cuộn tới nút ba chấm, layer và nhân bản thì nút thấy đủ 48 × 48 dp.
- **Lỗi thấy khi mở ảnh, đã sửa và ghi vào mục 3.1:** chữ và icon đen ở chế độ tối (thiếu `Surface`); dòng phụ bị cắt ở cỡ chữ gấp đôi (thanh tiêu đề cao cố định); khung hiện tại nằm ngoài dải khi xoay ngang.
- **Trạng thái:** ViewModel thật trong `NavHost` đọc đúng `projectId`; `recreate()` và ViewModel mới với cùng `SavedStateHandle` đều giữ khung và công cụ, `project_open` ghi một lần.
- **Điều hướng:** hai lần mở liền nhau chỉ mở dự án đầu; Back từ màn vẽ mở qua "Create" về danh sách; cờ tắt thì về danh sách và có "Coming soon"; dựng lại giữ màn vẽ. 39 test `navigation` qua, gồm mọi test có sẵn.
- **Bản release:** `BUILD SUCCESSFUL in 2m 3s`, gồm R8; không cần luật R8 riêng.
- **Kịch bản emulator:** `scripts/device-scenario.py check` qua. Chưa chạy trên máy ảo.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 4 (sự kiện mới `project_open`)

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | Module mới và vỏ app |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế đã duyệt; thiếu hành vi của nút chưa có và bố cục xoay ngang |
| C. Khả năng kiểm chứng tự động | 1 | Phần lớn có test; xoay thật cần emulator |
| D. Ảnh hưởng chéo | 2 | Sửa `AppNavHost.kt` mà T-015, T-017, T-050 cũng sửa |
| E. Độ mới của kỹ thuật | 1 | Theo mẫu có sẵn; đích điều hướng có tham số là biến thể nhỏ, đã chạy thử |
| **Tổng** | 8 | **Mức: Cao** (chạm điểm chặn) |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `AppNavHost.kt`, `AppNavHostTest.kt`, `settings.gradle.kts`, `app/build.gradle.kts`, `T-011-tao-du-an.txt`.
- Task khác có thể xung đột: T-015 và T-017 (bảng cuối phần Vỏ app, mục 3.1). Ngân sách kịch bản emulator là 1300 giây và không đổi: có T-015 thì tổng đúng 1300, T-017 không thêm tệp, plan này không tăng `timeout` quá 180.
- **T-020 (tự lưu):** dự án có thể bị xóa khi đang mở. Người dùng hủy khôi phục đúng lúc dự án vừa vào danh sách, chạm mở nó, rồi `removeAfterCancel` xóa nó ở nền. T-020 phải làm `save` trả `NOT_FOUND` khi dự án không còn (kiểm trong cùng khóa dự án ở `:core:project`), và màn vẽ phải báo lỗi. Danh sách cũng chưa chặn mở dự án đang nhân bản: sửa lúc đó có thể làm bản sao thiếu khung.
- T-019 thay `frameImage` bằng hình vẽ trong bộ nhớ, chỉ vẽ khi công cụ là `BRUSH`, và thêm hình vào khung nhỏ.
- T-041 thay bố cục khi màn gập mở ra; tới lúc đó màn gập dùng bố cục điện thoại.
- Đề xuất thứ tự chạy: sau T-015 và T-017, trước T-019.

## 7. Điều kiện dừng riêng

- Phải ghi vào dự án (`save`, ghi tệp) để màn vẽ chạy được thì dừng.

## 8. Câu hỏi cho người duyệt

Câu 3 và 6 cần người quyết. Các câu còn lại là lựa chọn của AI, ghi để người duyệt biết.

1. **Nút của các công cụ chưa có.** Spec không nói. Đề xuất: như bảng "Nút làm gì ở bản này": công cụ chọn được nhưng chưa vẽ, hoàn tác và làm lại mờ, các nút khác báo "Coming soon". Phương án khác: chỉ cọ chọn được, sáu công cụ còn lại cũng báo "Coming soon".
2. **Cờ màn vẽ tắt lúc người dùng đang ở màn vẽ.** KB-22 chỉ nói các lối mở. Đề xuất: để họ ở lại tới khi rời màn, vì đóng màn giữa lúc vẽ dễ mất công. Các màn Tạo dự án và Cài đặt thì đóng ngay.
3. **Bố cục lệch thiết kế.** Đề xuất chấp nhận: cột tùy chọn cao 200 dp thay vì 174 (bốn mục 48 dp không vừa 174); dưới 400 dp bề rộng, "Export" chỉ còn icon; xoay ngang thì dòng thời gian còn một hàng; khung nhỏ vẫn rộng 36 dp như thiết kế, hẹp hơn 48 dp, để thấy được 8 khung.
4. **Màu giấy ở chế độ tối.** Thiết kế vẽ `#FAFAF7`; plan T-004 đã chốt nền dự án giống nhau ở sáng và tối (`#FFFFFF`) để giống file xuất. Đề xuất: theo T-004.
5. **Chip onion khi tắt.** Dự án mới tắt onion, thiết kế chỉ có trạng thái bật. Đề xuất: giữ chữ "Onion 2 · 1", màu như chip thường.
6. **Cách đếm `project_open`.** Đề xuất: mỗi lần mở từ danh sách hay sau khi tạo là một lần; xoay máy hay hệ thống dựng lại màn không đếm thêm.
7. **Chữ không có trên thiết kế** (mục 3.1, Chữ). Đề xuất: dùng như đã ghi; bản tiếng Việt do AI dịch.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261203-03 ngày 2026-12-03, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261203-03: plan T-017, T-018 và danh sách RUN-20261203-03, làm tiếp T-015 với cùng plan, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #62. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). -->

### RUN-20261203-03, phiên bản plan 1

- **Kết quả:** đã merge (commit a56d054 trên nhánh chính, 2026-12-03 19:08 UTC).
- **Nhánh, PR:** `claude/T-018-man-ve-bo-cuc`, PR #67.
- **Đã làm:** mọi file của mục 3.2 (51 file): module `:feature:editor` (kho chỉ đọc, ViewModel, màn vẽ với thanh tiêu đề, 8 công cụ, cột tùy chọn, canvas, chip onion, dòng thời gian), 18 icon, chữ `values` và `values-vi`, `AppNavHost` mở màn vẽ từ thẻ dự án và từ "Create", kịch bản `T-011-tao-du-an.txt`, 4 ảnh chuẩn, `design/review/`. Cả hai cột "đã merge" của bảng T-015, T-017 ở mục 3.1 áp dụng.
- **Test viết trước:** commit 78d7332: `EditorViewModelTest` 15, `DefaultEditorRepositoryTest` 2, `EditorScreenTest` 16, `EditorRouteTest` 5, screenshot 4, `AppNavHostTest` thêm 7. 45 test thất bại đúng lý do trên khung rỗng; 4 screenshot test qua vì chưa có ảnh chuẩn (ngoại lệ ảnh chuẩn của mục 4). Một lần thất bại sai lý do được sửa trước commit test: `frameFails_dropsOldImageAndReports` ném `NullPointerException` vì `ImageBitmap(4, 4)` không tạo được ở đồ họa mặc định của Robolectric; thêm `@GraphicsMode(NATIVE)` thì thất bại với "expected Ready, was Loading". Test JVM mọi module lúc đó: chỉ đỏ đúng 45 test mới. 0 test viết chặt thêm. Không file test nào đổi sau commit test. Đối chứng sau code: bỏ `ensureActive()` và điều kiện `frameIndex == index` thì `twoQuickFrames_lastWins` đỏ; bỏ dấu `opened` thì `restored_doesNotLogAgain` đỏ; bỏ kiểm `hasRoute<EditorDestination>()` thì `editor_twoQuickOpens_firstWins` đỏ.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 9 ghi chú (mô tả PR #67 và báo cáo phiên). Không sửa gì sau rà soát.
- **Kết quả CI:** `scripts/check.sh` trên cây cuối: QUA, 3376 test JVM, 0 lỗi, 164 ảnh; `./gradlew :app:assembleStagingRelease` qua. `pr-check` của 260f836 xanh ở vòng đầu. `main-guard` của commit merge: ghi ở báo cáo phiên.
- **Lệch so với plan:**
  - Bước 4 (chi tiết test): `everyControl_reachable`, `canvas916_withStripSpace_sameSize`, `currentFrame_visible`, `small_exportIsIconWithLabel` đo trong một `Box` cỡ cửa sổ thay cho nhiều `@Config` (màn chỉ đọc `BoxWithConstraints`); thêm `EditorRouteTest.frameFailed_showsMessage`, `back_callsOnBack` và vài câu chặt hơn. Rà soát: mọi câu của mục 4 còn đủ, không nới.
  - ADR-0032/L5: `EditorViewModelTest` và `EditorRouteTest` chạy bằng Robolectric với đồ họa `NATIVE`, vì kho giả phát `ImageBitmap` thật.
  - Chi tiết plan để mở, rà soát xét không phải lệch: `savedState["frame"]` giữ mã khung; log lỗi vẽ khung chỉ ghi tên lớp ngoại lệ; ô màu là vòng 36 dp với chấm 28 dp theo `design/context`.
  - Quy trình: phiên con hai lần sửa file code (`AppNavHost.kt` lúc dựng khung rỗng, một dòng log của `EditorViewModel.kt`) bằng `perl -pi` trong shell thay cho công cụ sửa tệp, trái ý 4 của mục Làm tiếp T-015 trong danh sách chạy. Lệnh không bị môi trường từ chối; nội dung đã xem lại bằng `git diff` và qua rà soát.
  - Không có file ngoài mục 3.2; không test cũ nào bỏ hay viết lại.
- **Việc còn lại:** không có.
- **Cần người xem:** 4 ảnh chuẩn mới; bản dịch tiếng Việt ("Opacity" là "Độ đậm"); dòng kiểm tay của mục 4 (dự án nền "Photo"); chú thích cũ ở `feature/projects` còn nói "no drawing screen yet (T-018)"; chạm "New animation" hay Cài đặt trong lúc danh sách mờ dần đặt màn đó lên trên màn vẽ (ghi chú 1 của rà soát).
