---
ticket: T-016
title: Màn Cài đặt
status: done             # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 20.1M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: [ads, consent, external-links, core] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order: 3                 # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer: Nhật         # bắt buộc khi risk_level là high
approved_at: 2026-12-03
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-016: MÀN CÀI ĐẶT

## 1. Tóm tắt

Tạo module `:feature:settings` với màn Cài đặt theo thiết kế `SettingsScreen_default`: ba nhóm dòng, hai hộp thoại chọn (tốc độ khung, khung hình), bật tắt lực bút, lựa chọn quyền riêng tư quảng cáo, hai liên kết ra ngoài, phiên bản, thanh đáy `settings_bottom`. Giá trị đọc và ghi qua `DeviceSettingsRepository` có sẵn (T-005). `AppNavHost` nối nút cài đặt của danh sách dự án vào màn này. Hai dòng sao lưu và khôi phục hiện đủ theo thiết kế, bấm thì báo "Coming soon" tới khi có T-017. Kiểm chứng bằng unit test, test giao diện Robolectric, ảnh chuẩn, test vỏ app và một kịch bản emulator.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/settings/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-1 | Mở từ nút cài đặt; đủ dòng, đúng thứ tự; quay lại về danh sách; vùng chạm 48 dp; khung 360 × 640 cuộn tới "Version", không dòng nào bị thanh quảng cáo đáy che; xoay máy giữ giá trị; lần mở đầu hiện 12 fps, 9:16, On | Làm đủ. Hai dòng "Back up all projects", "Restore from a file" có mặt, chức năng thuộc T-017 (câu hỏi 2) |
| KB-2 | Danh sách 6, 8, 12, 15, 24, 30, đánh dấu lựa chọn hiện tại; chọn 24 thì dòng hiện "24 fps" và màn Tạo dự án chọn sẵn 24; đóng thì không đổi; còn sau khi mở lại app | Hộp thoại chọn, chọn là lưu và đóng. Màn Tạo dự án đã đọc cùng kho (T-011) |
| KB-3 | Như KB-2 với 16:9, 9:16, 1:1 | Như trên |
| KB-4 | Chạm dòng đổi On, Off; còn sau khi mở lại app | Làm phần lưu và hiển thị. Tác dụng lên nét vẽ thuộc T-022 (ticket ghi) |
| KB-7 | Dòng chỉ hiện khi bắt buộc; bấm mở lại hộp thoại; khi hộp thoại mở không quảng cáo nào tự hiện; rút hay cho lại đồng ý có tác dụng ngay | Feature chỉ hiện dòng và mở hộp thoại. Chặn quảng cáo, đóng mở cổng đồng ý là của `:core:ads`, đã có test (mục 4) |
| KB-8 | Mở chính sách, mở Google Play, phiên bản đúng, "Autosave" chỉ xem; không có ứng dụng để mở thì báo, không đóng app | Làm đủ |
| KB-9 | Thanh native nhỏ ở đáy khi được phép; tắt thì không có; tải chưa xong hay lỗi thì dòng không dịch chỗ | Vùng cuộn kết thúc ở mép trên thanh; khoảng thanh từng chiếm được giữ ở cuối vùng cuộn nên không dòng nào dịch chỗ (mục 3.1) |
| KB-10 | Cờ tắt: không có nút cài đặt, màn Tạo dự án dùng 12 fps, 9:16; giá trị đã lưu vẫn giữ | Đã có từ T-009, T-011. Plan thêm: cờ tắt lúc đang ở màn Cài đặt thì màn đóng (câu hỏi 4) |

Thiết kế tham chiếu: `features/settings/design/README.md`, ảnh `SettingsScreen_default_light`, `SettingsScreen_default_dark` và số liệu cùng tên trong `design/context/`.

ADR liên quan: ADR-0001, ADR-0003, ADR-0019, ADR-0020, ADR-0024, ADR-0045

## 3. Giải pháp

### 3.1. Cách làm

**Module.** `:feature:settings`, gói `com.vgl.draw.animation.feature.settings`; `build.gradle.kts` như `:feature:sample`: plugin `template.android.feature`, `namespace`, `implementation(project(":core:data"))`.

**Dữ liệu.** ViewModel nhận thẳng `DeviceSettingsRepository` của `:core:data` (interface, có sẵn Hilt, luồng đọc tự thử lại). Không thêm kho trong feature vì không có gì để bọc.

**Trạng thái.** `SettingsUiState`: `Loading`, `Ready(frameRate: Int, aspectRatio: String, stylusPressure: Boolean, picker: SettingsPicker?)`. `SettingsPicker`: `FRAME_RATE`, `CANVAS`. `SettingsEffect`: `SaveFailed`, `Close`.

**`SettingsViewModel(repository, featureFlags, logger)`.** Không nhận `Analytics`: ticket không có sự kiện nào.

- `uiState = combine(defaultFrameRate, defaultAspectRatio, stylusPressure, picker, ::Ready).stateIn(viewModelScope, WhileSubscribed(5_000), Loading)`. `picker` nằm ở ViewModel nên hộp thoại còn sau khi xoay máy.
- `onFrameRateClick()`, `onCanvasClick()` mở hộp thoại; `onPickerDismiss()` đóng, không ghi.
- `onFrameRateSelected(Int)`, `onAspectRatioSelected(String)`: đóng hộp thoại ngay rồi ghi. `onStylusPressureChange(Boolean)`: ghi. Cả ba bắt `IOException`: ghi log cảnh báo, gửi `SaveFailed`; giá trị hiển thị vẫn là giá trị trong kho.
- Cờ `FeatureFlag.SETTINGS`: `featureFlags.enabled(SETTINGS).firstOrNull { !it } ?: return@launch`, rồi gửi `Close`, giống `NewProjectViewModel`. Không dùng `first { !it }`: cờ bật tại chỗ trên staging là luồng kết thúc sau một giá trị, `first` ném lỗi và đóng app.
- Log thẻ `Settings`: giá trị đã đổi, lỗi ghi, đóng vì cờ tắt.

**`SettingsRoute(onBack, viewModel, privacyOptions, bottomBar, onLeftApp, snackbarHostState)`.**

- `privacyOptions: @Composable () -> (() -> Unit)? = { rememberPrivacyOptions() }`: `null` thì không có dòng "Ad privacy choices".
- Phiên bản: `appVersionName(context)` đọc `packageManager.getPackageInfo(packageName, 0).versionName`.
- Liên kết: `openLink(context, url, packageName = null): Boolean` gọi `startActivity(ACTION_VIEW)`, trả `false` khi `ActivityNotFoundException`. Chính sách: `https://studio.vgl.io.vn/privacy-policy`. Đánh giá: `https://play.google.com/store/apps/details?id=com.vgl.draw.animation` với gói `com.android.vending`, không có thì mở lại không kèm gói. Mã app là hằng, không lấy `packageName`, vì bản staging có đuôi `.staging`. Mở được thì gọi `onLeftApp` (mặc định `rememberMarkLeavingApp()`), để lần quay lại không có quảng cáo. Không mở được thì Snackbar.
- `SaveFailed` và hai dòng của T-017 hiện Snackbar; thông báo mới thay thông báo đang hiện, như danh sách dự án. `Close` gọi `onBack`.

**`SettingsScreen`, không trạng thái.** Thanh trên 64 dp (nút quay lại 48 dp, "Settings" `titleLarge`) đứng yên; dưới là `bottomBar { padding -> ... }` (mặc định `BottomAdBarScaffold(AdPlacement.SETTINGS_BOTTOM)`).

- Tiêu đề nhóm: cao ít nhất 40 dp, lề 16, 16, 4, `labelLarge`, `primary`, `semantics { heading() }`. Dòng: cao ít nhất 56 dp, lề ngang 16 dp, dọc 8 dp, icon 24 dp, cách 16 dp, tên `bodyLarge` chiếm phần còn lại, giá trị `bodyMedium` `onSurfaceVariant` rộng tối đa 132 dp, căn phải. Không dùng `ListItem` của Material 3 vì khoảng cách và chiều cao của nó khác số liệu thiết kế. Giới hạn 132 dp để ở cỡ chữ gấp đôi tên "Version" không bị giá trị dài ép gãy chữ (mục 4.1).
- Dòng bấm được dùng `clickable(role = Role.Button)`; "Stylus pressure" dùng `toggleable(role = Role.Switch)`; "Autosave", "Version" không bấm được.
- **Dòng không dịch chỗ (KB-9).** `bar = padding.calculateBottomPadding()`. Vùng cuộn có `padding(bottom = bar)` đặt **trước** `verticalScroll`, nên không dòng nào nằm dưới thanh. Màn nhớ khoảng lớn nhất thanh từng chiếm (`kept`), và thêm `Spacer(kept - bar)` cuối nội dung. Quãng cuộn tối đa vì thế không đổi khi quảng cáo lỗi và thanh co về 0.
- Snackbar đặt trên thanh đáy.
- Trạng thái `Loading` chỉ vẽ thanh trên và nền.
- `testTag`: `settings_screen`, `settings_back`, `settings_content`, `settings_frame_rate`, `settings_canvas`, `settings_stylus`, `settings_backup`, `settings_restore`, `settings_autosave`, `settings_ad_privacy`, `settings_privacy_policy`, `settings_rate`, `settings_version`, `settings_picker`, `settings_option_<giá trị>`.

**Hộp thoại chọn** (`SettingsPickerDialog.kt`): `BasicAlertDialog` bọc `PickerDialogCard`, tách thân khỏi cửa sổ như `ProjectDialogs.kt` để chụp ảnh được. Thân: tiêu đề, cột `selectableGroup` gồm các dòng `RadioButton` cao 48 dp cuộn được, nút "Cancel" có màu `primary` truyền rõ. Lựa chọn tốc độ khung ghi "6 fps" tới "30 fps". Gốc nội dung của `BasicAlertDialog` có `Modifier.semantics { testTagsAsResourceId = true }` (kèm `@OptIn(ExperimentalComposeUiApi::class)`): mỗi hộp thoại là một cửa sổ riêng, thiếu cờ này thì kịch bản emulator không tìm được lựa chọn. Feature không gọi được `exposeTestTagsForUiAutomator()` vì hàm đó ở `:app`.

**`:core:ads`.**

- Thêm `rememberPrivacyOptions(): (() -> Unit)?` (tệp mới `PrivacyOptions.kt`): hành động mở lại hộp thoại, `null` khi không bắt buộc hay không có `AdsController`. Cần vì feature không được gọi thẳng `AdsController`, còn `PrivacyOptionsButton` là nút chữ, không phải dòng của danh sách. Phần trong là hàm `internal` nhận `StateFlow<Boolean>` và hàm mở, để test được. `PrivacyOptionsButton` giữ nguyên.
- `AdPlacement.SETTINGS_BOTTOM` khai thêm `collapsibleLayer = false`: lớp nổi cao khoảng 299 dp của thanh đáy sẽ che các dòng của nhóm "About", trái KB-1 và KB-9 (câu hỏi 1).

**Vỏ app.** `ProjectsCallbacks` thêm `onOpenSettings`; trong `AppScreens.projects` mặc định, đổi `onOpenSettings = null` thành `onOpenSettings = it.onOpenSettings` và bỏ "settings T-016" trong chú thích cạnh đó (test dùng đích giả nên không bắt được nếu quên; kịch bản emulator bắt được); `AppScreens` thêm `settings: NavGraphBuilder.(SettingsCallbacks) -> Unit = { settingsScreen(onBack = it.onBack) }`; `SettingsCallbacks(val onBack: () -> Unit)`. Mở bằng `navigate(SettingsDestination) { launchSingleTop = true }`; `onBack` là `popBackStack(SettingsDestination, inclusive = true)` nên gọi hai lần không thoát quá một màn. Thanh điều hướng đáy và cột bên chỉ hiện ở danh sách dự án, không phải sửa.

**Icon.** Vector trong `res/drawable/`, `viewportWidth`/`viewportHeight` 960, `<group android:translateY="960">`, `fillColor` `@android:color/white`. `pathData` từ Material Symbols Rounded (Apache 2.0, tải 2026-12-03), dán sẵn vì phiên không gọi máy chủ ngoài. Không dùng `Icons.Rounded` của `star`: bản đó tô đặc, thiết kế vẽ viền. `arrow_back` đặt `android:autoMirrored="true"`.

- `ic_arrow_back.xml`:
  `m313-440 196 196q12 12 11.5 28T508-188q-12 11-28 11.5T452-188L188-452q-6-6-8.5-13t-2.5-15q0-8 2.5-15t8.5-13l264-264q11-11 27.5-11t28.5 11q12 12 12 28.5T508-715L313-520h447q17 0 28.5 11.5T800-480q0 17-11.5 28.5T760-440H313Z`
- `ic_speed.xml`:
  `M480-316.5q38-.5 56-27.5l169-253q9-14-2.5-25.5T677-625L424-456q-27 18-28.5 55t22.5 61q24 24 62 23.5Zm0-483.5q36 0 71 6t68 19q16 6 34 22.5t10 31.5q-8 15-36 20t-45-1q-25-9-50.5-13.5T480-720q-133 0-226.5 93.5T160-400q0 42 11.5 83t32.5 77h552q23-38 33.5-79t10.5-85q0-26-4.5-51T782-504q-6-17-2-33t18-27q13-10 28.5-6t21.5 18q15 35 23 71.5t9 74.5q1 57-13 109t-41 99q-11 18-30 28t-40 10H204q-21 0-40-10t-30-28q-26-45-40-95.5T80-400q0-83 31.5-155.5t86-127Q252-737 325-768.5T480-800Zm7 313Z`
- `ic_aspect_ratio.xml`:
  `M680-360h-80q-17 0-28.5 11.5T560-320q0 17 11.5 28.5T600-280h120q17 0 28.5-11.5T760-320v-120q0-17-11.5-28.5T720-480q-17 0-28.5 11.5T680-440v80ZM280-600h80q17 0 28.5-11.5T400-640q0-17-11.5-28.5T360-680H240q-17 0-28.5 11.5T200-640v120q0 17 11.5 28.5T240-480q17 0 28.5-11.5T280-520v-80ZM160-160q-33 0-56.5-23.5T80-240v-480q0-33 23.5-56.5T160-800h640q33 0 56.5 23.5T880-720v480q0 33-23.5 56.5T800-160H160Zm0-80h640v-480H160v480Zm0 0v-480 480Z`
- `ic_stylus.xml`:
  `M167-120q-21 5-36.5-10.5T120-167l40-191 198 198-191 40Zm191-40L160-358l458-458q23-23 57-23t57 23l84 84q23 23 23 57t-23 57L358-160Zm317-600L261-346l85 85 414-414-85-85Z`
- `ic_save_alt.xml`:
  `M465-339.5q-7-2.5-13-8.5L308-492q-12-12-11.5-28t11.5-28q12-12 28.5-12.5T365-549l75 75v-286q0-17 11.5-28.5T480-800q17 0 28.5 11.5T520-760v286l75-75q12-12 28.5-11.5T652-548q11 12 11.5 28T652-492L508-348q-6 6-13 8.5t-15 2.5q-8 0-15-2.5ZM240-160q-33 0-56.5-23.5T160-240v-80q0-17 11.5-28.5T200-360q17 0 28.5 11.5T240-320v80h480v-80q0-17 11.5-28.5T760-360q17 0 28.5 11.5T800-320v80q0 33-23.5 56.5T720-160H240Z`
- `ic_settings_upload_file.xml`:
  `M440-367v127q0 17 11.5 28.5T480-200q17 0 28.5-11.5T520-240v-127l36 36q6 6 13.5 9t15 2.5q7.5-.5 14.5-3.5t13-9q11-12 11.5-28T612-388L508-492q-6-6-13-8.5t-15-2.5q-8 0-15 2.5t-13 8.5L348-388q-12 12-11.5 28t12.5 28q12 11 28 11.5t28-11.5l35-35ZM240-80q-33 0-56.5-23.5T160-160v-640q0-33 23.5-56.5T240-880h287q16 0 30.5 6t25.5 17l194 194q11 11 17 25.5t6 30.5v447q0 33-23.5 56.5T720-80H240Zm280-560v-160H240v640h480v-440H560q-17 0-28.5-11.5T520-640ZM240-800v200-200 640-640Z`
- `ic_history.xml`:
  `M480-120q-126 0-223-76.5T131-392q-4-15 6-27.5t27-14.5q16-2 29 6t18 24q24 90 99 147t170 57q117 0 198.5-81.5T760-480q0-117-81.5-198.5T480-760q-69 0-129 32t-101 88h70q17 0 28.5 11.5T360-600q0 17-11.5 28.5T320-560H160q-17 0-28.5-11.5T120-600v-160q0-17 11.5-28.5T160-800q17 0 28.5 11.5T200-760v54q51-64 124.5-99T480-840q75 0 140.5 28.5t114 77q48.5 48.5 77 114T840-480q0 75-28.5 140.5t-77 114q-48.5 48.5-114 77T480-120Zm40-376 100 100q11 11 11 28t-11 28q-11 11-28 11t-28-11L452-452q-6-6-9-13.5t-3-15.5v-159q0-17 11.5-28.5T480-680q17 0 28.5 11.5T520-640v144Z`
- `ic_shield_person.xml`:
  `M380.5-480.5Q340-521 340-580t40.5-99.5Q421-720 480-720t99.5 40.5Q620-639 620-580t-40.5 99.5Q539-440 480-440t-99.5-40.5ZM523-537q17-17 17-43t-17-43q-17-17-43-17t-43 17q-17 17-17 43t17 43q17 17 43 17t43-17Zm-43 57Zm0-315-240 90v189q0 54 15 105t41 96q42-21 88-33t96-12q50 0 96 12t88 33q26-45 41-96t15-105v-189l-240-90Zm-70 523q-34 8-65 22 29 30 63 52t72 34q38-12 72-34t63-52q-31-14-65-22t-70-8q-36 0-70 8Zm57 187q-6-1-12-3-135-45-215-166.5T160-516v-189q0-25 14.5-45t37.5-29l240-90q14-5 28-5t28 5l240 90q23 9 37.5 29t14.5 45v189q0 140-80 261.5T505-88q-6 2-12 3t-13 1q-7 0-13-1Z`
- `ic_policy.xml`:
  `M467-85q-6-1-12-3-135-45-215-166.5T160-516v-189q0-25 14.5-45t37.5-29l240-90q14-5 28-5t28 5l240 90q23 9 37.5 29t14.5 45v189q0 75-23.5 146.5T709-240q-8 11-21.5 11.5T664-238L560-342q-18 11-38.5 16.5T480-320q-66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 22-5.5 42.5T618-398l60 60q20-41 31-86t11-92v-189l-240-90-240 90v189q0 121 68 220t172 132q16-5 31.5-12t30.5-16q14-8 30.5-6t26.5 16q10 14 6.5 30T588-127q-20 12-40 21.5T505-88q-6 2-12 3t-13 1q-7 0-13-1Zm69.5-338.5Q560-447 560-480t-23.5-56.5Q513-560 480-560t-56.5 23.5Q400-513 400-480t23.5 56.5Q447-400 480-400t56.5-23.5ZM488-477Z`
- `ic_star.xml`:
  `m354-287 126-76 126 77-33-144 111-96-146-13-58-136-58 135-146 13 111 97-33 143Zm126 18L314-169q-11 7-23 6t-21-8q-9-7-14-17.5t-2-23.5l44-189-147-127q-10-9-12.5-20.5T140-571q4-11 12-18t22-9l194-17 75-178q5-12 15.5-18t21.5-6q11 0 21.5 6t15.5 18l75 178 194 17q14 2 22 9t12 18q4 11 1.5 22.5T809-528L662-401l44 189q3 13-2 23.5T690-171q-9 7-21 8t-23-6L480-269Zm0-201Z`
- `ic_info.xml`:
  `M508.5-291.5Q520-303 520-320v-160q0-17-11.5-28.5T480-520q-17 0-28.5 11.5T440-480v160q0 17 11.5 28.5T480-280q17 0 28.5-11.5Zm0-320Q520-623 520-640t-11.5-28.5Q497-680 480-680t-28.5 11.5Q440-657 440-640t11.5 28.5Q463-600 480-600t28.5-11.5ZM480-80q-83 0-156-31.5T197-197q-54-54-85.5-127T80-480q0-83 31.5-156T197-763q54-54 127-85.5T480-880q83 0 156 31.5T763-763q54 54 85.5 127T880-480q0 83-31.5 156T763-197q-54 54-127 85.5T480-80Zm0-80q134 0 227-93t93-227q0-134-93-227t-227-93q-134 0-227 93t-93 227q0 134 93 227t227 93Zm0-320Z`

**Chữ.** Theo bảng chữ của thiết kế; bản tiếng Việt cùng tên ở `values-vi`. Chữ không có trên thiết kế, AI đề xuất (câu hỏi 3): "Off", "Cancel", "Coming soon", "Couldn't save. Try again.", "Couldn't open the page.", mô tả nút quay lại "Back".

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `settings.gradle.kts` | Thêm `include(":feature:settings")` |
| Sửa | `app/build.gradle.kts` | Thêm `implementation(project(":feature:settings"))` |
| Tạo | `feature/settings/build.gradle.kts` | Như mục 3.1 |
| Tạo | `feature/settings/consumer-rules.pro` | Chép từ `:feature:sample` |
| Tạo | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/SettingsUiState.kt` | `SettingsUiState`, `SettingsPicker`, `SettingsEffect` |
| Tạo | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/SettingsViewModel.kt` | Mục 3.1 |
| Tạo | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/SettingsScreen.kt` | `SettingsRoute`, `SettingsScreen`, `SettingsTestTags` |
| Tạo | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/SettingsPickerDialog.kt` | Hộp thoại chọn |
| Tạo | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/ExternalLinks.kt` | `openLink`, hai địa chỉ, `appVersionName` |
| Tạo | `feature/settings/src/main/kotlin/com/vgl/draw/animation/feature/settings/navigation/SettingsNavigation.kt` | `SettingsDestination`, `settingsScreen(onBack)` |
| Tạo | `feature/settings/src/main/res/values/strings.xml` | Chữ tiếng Anh |
| Tạo | `feature/settings/src/main/res/values-vi/strings.xml` | Chữ tiếng Việt cùng tên |
| Tạo | `feature/settings/src/main/res/drawable/ic_arrow_back.xml` | Vector `arrow_back` (mục 3.1) |
| Tạo | `feature/settings/src/main/res/drawable/ic_speed.xml` | Vector `speed` (mục 3.1) |
| Tạo | `feature/settings/src/main/res/drawable/ic_aspect_ratio.xml` | Vector `aspect_ratio` (mục 3.1) |
| Tạo | `feature/settings/src/main/res/drawable/ic_stylus.xml` | Vector `stylus` (mục 3.1) |
| Tạo | `feature/settings/src/main/res/drawable/ic_save_alt.xml` | Vector `save_alt` (mục 3.1) |
| Tạo | `feature/settings/src/main/res/drawable/ic_settings_upload_file.xml` | Vector `upload_file` (mục 3.1) |
| Tạo | `feature/settings/src/main/res/drawable/ic_history.xml` | Vector `history` (mục 3.1) |
| Tạo | `feature/settings/src/main/res/drawable/ic_shield_person.xml` | Vector `shield_person` (mục 3.1) |
| Tạo | `feature/settings/src/main/res/drawable/ic_policy.xml` | Vector `policy` (mục 3.1) |
| Tạo | `feature/settings/src/main/res/drawable/ic_star.xml` | Vector `star` (mục 3.1) |
| Tạo | `feature/settings/src/main/res/drawable/ic_info.xml` | Vector `info` (mục 3.1) |
| Tạo | `feature/settings/src/test/resources/robolectric.properties` | Chép từ `:feature:sample` |
| Tạo | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/MainDispatcherRule.kt` | Chép từ `:feature:sample` |
| Tạo | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/Fakes.kt` | `FakeDeviceSettingsRepository` (giá trị đổi được, ném `IOException` khi ghi), `FakeFeatureFlags`, thanh đáy giả có khoảng chừa đổi được |
| Tạo | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/SettingsViewModelTest.kt` | Unit test |
| Tạo | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/SettingsScreenTest.kt` | Test giao diện |
| Tạo | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/SettingsRouteTest.kt` | Route với ViewModel thật và kho giả |
| Tạo | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/ExternalLinksTest.kt` | Liên kết và phiên bản |
| Tạo | `feature/settings/src/test/kotlin/com/vgl/draw/animation/feature/settings/SettingsScreenScreenshotTest.kt` | Ảnh chuẩn |
| Tạo | `feature/settings/src/test/screenshots/SettingsScreen_default_light.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/settings/src/test/screenshots/SettingsScreen_default_dark.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/settings/src/test/screenshots/SettingsScreen_default_small.png` | Ảnh chuẩn, khung 360 × 640 |
| Tạo | `feature/settings/src/test/screenshots/SettingsScreen_frameRatePicker_light.png` | Ảnh chuẩn thân hộp thoại |
| Tạo | `feature/settings/src/test/screenshots/SettingsScreen_frameRatePicker_dark.png` | Ảnh chuẩn thân hộp thoại |
| Tạo | `core/ads/src/main/kotlin/com/vgl/draw/animation/core/ads/PrivacyOptions.kt` | `rememberPrivacyOptions` |
| Tạo | `core/ads/src/test/kotlin/com/vgl/draw/animation/core/ads/PrivacyOptionsTest.kt` | Test của hàm trên |
| Sửa | `core/ads/src/main/kotlin/com/vgl/draw/animation/core/ads/AdPlacement.kt` | `SETTINGS_BOTTOM`: `collapsibleLayer = false` |
| Sửa | `core/ads/src/test/kotlin/com/vgl/draw/animation/core/ads/FrameloopPlacementsTest.kt` | Thêm `settingsBottom_hasNoFloatingLayer` |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavHost.kt` | `onOpenSettings`, `SettingsCallbacks`, `AppScreens.settings`, KDoc |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavHostTest.kt` | Đích giả Cài đặt và test mới |
| Tạo | `app/src/deviceScenarios/T-016-cai-dat.txt` | Kịch bản emulator |
| Sửa | `scripts/device-scenario.py` | Ngân sách mặc định của kịch bản emulator thành 1300 giây (tổng các tệp: 1300 giây) |
| Sửa | `scripts/device-session.sh` | Ngân sách mặc định của kịch bản emulator thành 1300 giây (tổng các tệp: 1300 giây) |
| Sửa | `docs/ops/test-sessions.md` | Ngân sách mặc định của kịch bản emulator thành 1300 giây (tổng các tệp: 1300 giây) |
| Tạo | `docs/features/settings/design/review/SettingsScreen_default_light_compare.png` | Do `scripts/design-compare.sh settings` sinh |
| Tạo | `docs/features/settings/design/review/SettingsScreen_default_dark_compare.png` | Do `scripts/design-compare.sh settings` sinh |
| Tạo | `docs/features/settings/design/review/summary.md` | Do `scripts/design-compare.sh settings` sinh |

Nơi khác đọc file mà plan sửa, đều không bị ảnh hưởng:

- `settings.gradle.kts` (thêm một dòng `include`): `app/src/test/kotlin/com/vgl/draw/animation/network/NetworkDialogLanguageTest.kt`, `core/ads/src/test/kotlin/com/vgl/draw/animation/core/ads/AdsTestThemeMatchTest.kt`, `core/designsystem/src/test/kotlin/com/vgl/draw/animation/core/designsystem/BrandTaglineLanguageTest.kt`, `feature/loading/src/test/kotlin/com/vgl/draw/animation/feature/loading/LoadingScreenLanguageTest.kt` chỉ tìm thư mục gốc của repo; `.github/workflows/pr-check.yml` dùng tên file trong bộ lọc đường dẫn; `scripts/ads-plan.py` đọc tên dự án; `scripts/tests/run.sh` kiểm mọi module nằm dưới `UI_PATHS`, đã có `feature/`.
- `app/build.gradle.kts` (thêm một dòng `implementation`): `app/src/test/kotlin/com/vgl/draw/animation/ProductionPropertiesTest.kt`, `scripts/setup-check.sh`, `scripts/release.sh` (không chạm), `scripts/ui-test-verdict.sh`, `scripts/tests/run.sh` đọc phần khác của file.
- `scripts/device-scenario.py`, `scripts/device-session.sh`, `docs/ops/test-sessions.md` (chỉ đổi con số mặc định của `DEVICE_SCENARIOS_BUDGET` ở chú thích, code và tài liệu): `.github/workflows/device-session.yml`, `app/src/test/kotlin/com/vgl/draw/animation/network/NetworkDialogHostTest.kt`, `app/src/test/kotlin/com/vgl/draw/animation/ui/UiAutomatorTagsTest.kt`, `scripts/tests/fake-adb` chỉ nhắc tên file; `scripts/tests/run.sh` đặt ngân sách riêng trong từng test. Job của `device-session.yml` có 50 phút, trần ngân sách là 1600 giây (ADR-0032/L1). Không ảnh hưởng.
- `core/ads/src/main/kotlin/com/vgl/draw/animation/core/ads/AdPlacement.kt`: `scripts/ads-plan.py` đọc khai báo một dòng, đã chạy với dòng mới và vẫn thấy `settings_bottom`; `scripts/release.sh` đọc cùng quy tắc, có `AdPlacementSourceTest` kiểm; `scripts/tests/run.sh` dùng file mẫu riêng.

`AppNavHostFoldTest` không phải sửa: nó không mở màn Cài đặt, và đích mặc định chỉ dựng khi được mở.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: `feature_settings_enabled` (`FeatureFlag.SETTINGS`), đã có, bật sẵn trên staging
- Quảng cáo: `settings_bottom`, đã có trong `AdPlacement` và spec; khai thêm `collapsibleLayer = false`
- Sự kiện phân tích: Không chạm (`backup_export`, `backup_restore` thuộc T-017)
- File R2: Không chạm
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` liệt kê 12 test ở nhóm "Cần xem trước" và 413 ở nhóm "Nên xem"; gần như tất cả chỉ vì dùng tên `AdPlacement`. Thay vì suy từ từng test, đã sửa thử dòng `SETTINGS_BOTTOM` và chạy cả bộ test của `:core:ads` và `:app` (2009 và 205 test, không test nào đỏ).

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Nút cài đặt của danh sách báo "Coming soon" trong app (vỏ app truyền `null`) | Mở màn Cài đặt | Không có: `ProjectsRouteTest` truyền `null` trực tiếp, hành vi của `ProjectsRoute` không đổi | Giữ |
| `settings_bottom` có lớp nổi khi `is_show_native_collap` bật | Không có lớp nổi | Không có | Test mới `settingsBottom_hasNoFloatingLayer` |
| `AppScreens` giả của `AppNavHostTest` không có đích Cài đặt | Có đích giả | `AppNavHostTest` (mọi test dùng `fakeScreens`) | Giữ mọi câu khẳng định; chỉ thêm dữ liệu (ADR-0029) |

## 4. Kiểm thử

Test giao diện có đo kích thước dùng `GraphicsMode.NATIVE`. Thanh đáy giả là `BottomAdBarLayout` với `BottomAdBarDefaults.nativeReservation()`, trừ chỗ ghi khác.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-1: mở từ nút cài đặt | Test vỏ app | `AppNavHostTest.settings_opensFromProjects`; `settings_twiceFast_oneEntry` (hai lần gọi, một lần Back về danh sách) |
| KB-1: quay lại | Test vỏ app | `AppNavHostTest.settings_closeReturnsToProjects`, `settings_backReturnsToProjects` (`isFinishing` là `false`), `settings_hasNoNavigationBar` (đối chứng: danh sách có thanh) |
| KB-1: hệ thống dựng lại | Test vỏ app | `AppNavHostTest.recreate_keepsSettingsScreen`, theo `recreate_keepsNewProjectScreen` |
| KB-1: đủ dòng, đúng thứ tự, đúng chữ | Compose UI test | `SettingsScreenTest.rows_inDesignOrder`: 3 tiêu đề và 10 dòng, mép trên tăng dần, chữ và giá trị như bảng chữ |
| KB-1: vùng chạm 48 dp | Compose UI test | `SettingsScreenTest.tappableRows_atLeast48dp` (cả nút quay lại) |
| KB-1: khung thấp, không bị che | Compose UI test | `SettingsScreenTest.small_lastRowAboveBar`, khung 360 × 640: cuộn tới "Version", mép dưới dòng (`positionInRoot().y` cộng `size.height`, không dùng `boundsInWindow` vì đã bị cắt theo vùng cuộn) không quá mép trên thanh (chạy thử: dòng ở 462 tới 518 dp, thanh từ 518 dp). `small_largeText_nothingCut`, `fontScale = 2`: cuộn tới từng dòng, tên và giá trị không bị cắt ba chấm, dòng nằm trọn trong vùng cuộn theo cùng cách đo, "Version" một dòng |
| KB-1: xoay máy, lần mở đầu | Compose UI test | `SettingsRouteTest.recreate_keepsValues` (`ActivityScenario.recreate()`, giá trị 24, 16:9, Off, hộp thoại đang mở vẫn mở); `SettingsViewModelTest.nothingStored_showsDefaults`, đối chứng: đặt 24 thì trạng thái có 24 |
| KB-2: danh sách, đánh dấu | Compose UI test | `SettingsScreenTest.frameRatePicker_listsChoices_marksCurrent`: 6 lựa chọn đúng thứ tự, chỉ giá trị hiện tại được chọn |
| KB-2: chọn 24 | Unit test, Compose UI test | `SettingsViewModelTest.frameRateSelected_savesAndCloses`; `SettingsRouteTest.selectFrameRate_rowShowsNewValue` ("24 fps"). Màn Tạo dự án đọc giá trị: `NewProjectViewModelTest.defaults_followSettings`, đã có |
| KB-2: đóng không chọn | Unit test | `SettingsViewModelTest.pickerDismissed_writesNothing`, đối chứng: chọn thì có một lần ghi |
| KB-2, KB-3, KB-4: còn sau khi mở lại app | Đã có | `DataStoreDeviceSettingsRepositoryTest` |
| KB-2, KB-3: dự án cũ không đổi | Unit test | Đúng theo cách làm: ViewModel chỉ ghi `DeviceSettingsRepository`; mỗi dự án giữ tốc độ khung và khung hình riêng trong `project.json` |
| KB-3: danh sách, chọn 16:9 | Unit test, Compose UI test | `SettingsScreenTest.canvasPicker_listsChoices_marksCurrent`, `SettingsViewModelTest.aspectRatioSelected_savesAndCloses` |
| KB-4: bật tắt | Unit test, Compose UI test | `SettingsRouteTest.stylusRow_togglesOffThenOn`; `SettingsScreenTest.stylusRow_isSwitch` |
| Ghi thất bại | Unit test | `SettingsViewModelTest.writeFails_keepsValueAndReports`, cho cả ba loại ghi |
| KB-7: chỉ hiện khi bắt buộc, bấm mở hộp thoại | Unit test, Compose UI test | `PrivacyOptionsTest.notRequired_null_thenRequired_opensForm` (trạng thái đổi cả hai chiều), `PrivacyOptionsTest.noController_null`; `SettingsScreenTest.adPrivacyRow_onlyWhenAvailable`; `SettingsRouteTest.adPrivacyRow_callsAction`: bấm dòng thì hành động giả chạy 1 lần. |
| KB-7: rút, cho lại đồng ý, chặn quảng cáo tự hiện | Đã có | `ConsentCoordinatorTest.privacyForm_alwaysHoldsSuppression`, `privacyFormWithdrawn_closesEveryGate`, `privacyFormRegranted_initsOrPreloads` |
| KB-8: chính sách, Google Play | Robolectric | `ExternalLinksTest.privacyPolicy_opensAddress`, `rate_opensPlayPage`, `rate_withoutPlay_opensBrowser`; `SettingsRouteTest.links_openTheirOwnAddress`: bấm từng dòng, so địa chỉ trong Intent; `SettingsRouteTest.linkOpened_marksLeavingApp` |
| KB-8: không có ứng dụng để mở | Robolectric | `SettingsRouteTest.noBrowser_showsMessage` (`shadowOf(application).checkActivities(true)`): có thông báo, không gọi `onLeftApp` |
| KB-8: phiên bản, "Autosave" chỉ xem | Robolectric, Compose UI test | `ExternalLinksTest.version_isInstalledVersion` (đặt `versionName` khác trong `PackageManager`); `SettingsScreenTest.viewOnlyRows_notClickable` |
| KB-9: có thanh, tắt thanh | Compose UI test | `SettingsScreenTest.barOff_contentUsesFullHeight`, đối chứng: có thanh thì vùng cuộn ngắn hơn đúng khoảng thanh |
| KB-9: dòng không dịch chỗ | Compose UI test | `SettingsScreenTest.adFails_rowsStay`, khung 360 × 640: cuộn tới cuối, khoảng thanh đổi 122, 0, 122 dp, mép trên "Version" (`positionInRoot`) không đổi. Đối chứng đã đo: không có phần giữ chỗ thì dòng nhảy từ 462 xuống 584 dp |
| KB-9: không có lớp nổi | Unit test | `FrameloopPlacementsTest.settingsBottom_hasNoFloatingLayer`, đối chứng: `PROJECTS_BOTTOM` vẫn có |
| KB-10: cờ tắt | Đã có | `ProjectsViewModelTest.settingsFlagOff_hidesSettings`, `NewProjectViewModelTest.settingsFlagOff_uses916And12` |
| KB-10: cờ tắt lúc đang ở màn | Unit test, Compose UI test | `SettingsViewModelTest.flagTurnsOff_closes`; `flagFlowEnds_staysOpen` (luồng `flowOf(true)` như staging); `SettingsRouteTest.flagTurnsOff_callsOnBack`: `onBack` gọi 1 lần |
| Hai dòng của T-017 | Compose UI test | `SettingsRouteTest.backupRows_showComingSoon` |
| Màu nút trên nền hộp thoại | Compose UI test | `SettingsScreenTest.pickerCancel_usesPrimary`: dựng thẳng `PickerDialogCard` (cửa sổ hộp thoại không nằm trong `decorView` của activity), đọc điểm ảnh của `decorView` |
| Đúng thiết kế | Screenshot test | `SettingsScreen_default_light.png`, `SettingsScreen_default_dark.png`, khung `en-w411dp-h891dp-xxhdpi`, phiên bản "1.0.0", có dòng "Ad privacy choices", thanh đáy vẽ `NativeAdCard(..., NativeAdSize.SMALL)` giả như `FakeProjectsAdSlots.kt`; `scripts/design-compare.sh settings` |
| Ảnh thiết kế của ticket khác (T-017): `SettingsScreen_backing-up_light`, `SettingsScreen_backing-up_dark`, `SettingsScreen_no-projects_light`, `SettingsScreen_no-projects_dark` | Screenshot test | T-017 vẽ |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `SettingsScreen_default_small.png` |
| Hộp thoại chọn | Screenshot test | `SettingsScreen_frameRatePicker_light.png`, `SettingsScreen_frameRatePicker_dark.png` |
| Mở màn, đổi tốc độ khung, Back, mở lại vẫn giữ | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-016-cai-dat.txt`) | Kịch bản dưới |
| Hộp thoại quyền riêng tư mở lại, rút đồng ý thì thanh đáy mất | Kiểm tra thủ công (máy thật: quảng cáo thật) | Trên máy ở vùng bắt buộc, không có khóa nào trên Firebase staging tắt `is_show_settings_bottom` (bản staging bật sẵn), bấm "Ad privacy choices" |
| Hai liên kết mở đúng trang | Kiểm tra thủ công (máy thật: khác, cần trình duyệt và Google Play) | Bấm "Privacy policy", "Rate Frameloop". Trang Google Play báo không tìm thấy tới khi app được phát hành |

Kịch bản emulator (phiên chép nguyên). Kịch bản dựa trên T-015 đã merge. T-015 chưa merge thì bỏ mọi dòng `onboarding_button`, các dòng chờ số trang, và `id=onboarding_screen` ở các dòng chờ, vì `device-scenario.py check` từ chối tag không có trong mã nguồn:

```text
ticket: T-016
criterion: Mở Cài đặt từ danh sách dự án, chọn 24 fps, Back về danh sách; mở lại Cài đặt vẫn là 24 fps
timeout: 180
fresh
consent decline 30
wait id=onboarding_screen | id=projects_screen | text="Continue to app" | desc="Continue to app" | id=loading_retry 60
tap_if id=loading_retry
wait id=onboarding_screen | id=projects_screen | text="Continue to app" | desc="Continue to app" 60
tap_if text="Continue to app" | desc="Continue to app"
wait id=onboarding_screen | id=projects_screen 30
tap_if id=onboarding_button
wait text="2 / 4" | id=projects_screen 10
tap_if id=onboarding_button
wait text="3 / 4" | id=projects_screen 10
tap_if id=onboarding_button
wait text="4 / 4" | id=projects_screen 10
tap_if id=onboarding_button
wait id=projects_screen 30
tap id=projects_settings
wait id=settings_screen 15
wait text="12 fps" 10
shot settings
tap id=settings_frame_rate
wait idp=settings_option_ 10
# The fifth choice of 6, 8, 12, 15, 24, 30.
tap idp=settings_option_ index=5
wait id=settings_frame_rate 10
wait text="24 fps" 10
back
wait id=projects_screen 15
tap id=projects_settings
wait text="24 fps" 15
```

**Ngoại lệ viết test trước:** chuỗi, icon, file build, `consumer-rules.pro`, `robolectric.properties` (tài nguyên, cấu hình); ảnh chuẩn (ghi khi màn đã vẽ); kịch bản emulator (chạy ở `device-session` cuối phiên).

### 4.1. Chạy thử

- **Đã chạy thử:** bản thử của màn (đủ dòng, icon, vùng cuộn theo mục 3.1), `rememberPrivacyOptions` và đích điều hướng nối vào `AppNavHost`, trong worktree từ `244c4b1`, 2026-12-03, không commit, đã xóa.
- **Lệnh:** `./gradlew :feature:settings:recordRoborazziDebug :feature:settings:testDebugUnitTest --rerun`; `./gradlew :app:assembleStagingRelease`. Không chạy `scripts/check.sh`: E dưới 2.
- **Kết quả bố cục, khung 360 × 640, thanh 122 dp:** vùng cuộn 64 tới 518 dp; cuộn tới cuối thì "Version" ở 462 tới 518 dp. Thanh co về 0 rồi trở lại: có phần giữ chỗ thì dòng đứng yên ở 462 dp, không có thì nhảy xuống 584 dp. Đã mở ảnh cỡ chữ 1 và 2: không dòng nào chồng nhau.
- **Kết quả cỡ chữ gấp đôi:** với giá trị rộng tối đa 132 dp, "Version" còn một dòng; "0.1.0-staging.8" xuống hai dòng, chỉ bản staging có số dài như vậy.
- **Kết quả liên kết:** `startActivity` ghi đúng `ACTION_VIEW`; với `checkActivities(true)` thì ném `ActivityNotFoundException` và hàm trả `false`.
- **Bản release:** `BUILD SUCCESSFUL in 3m 8s`, gồm R8, có màn thử nối vào `AppNavHost`; không cần luật R8 riêng.
- **Kịch bản emulator:** `scripts/device-scenario.py check` trên bản nháp: cú pháp qua, chỉ báo các tag mà T-015 và T-016 sẽ tạo.
- **Không chạy thử:** hộp thoại chọn, hộp thoại đồng ý thật, kịch bản emulator trên máy ảo.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (quảng cáo: đặt `settings_bottom` lên màn, tắt lớp nổi của vị trí này), 5 (lối mở lại hộp thoại đồng ý), 6 (liên kết ra ngoài), 7 (`:core:ads`)

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | Module mới, `:core:ads`, vỏ app |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế đã duyệt; thiếu chữ của vài thông báo và thiết kế hộp thoại chọn |
| C. Khả năng kiểm chứng tự động | 1 | Phần lớn có test; hộp thoại đồng ý thật và liên kết cần máy thật |
| D. Ảnh hưởng chéo | 2 | Sửa `AppNavHost.kt` mà T-015, T-018, T-050 cũng sửa |
| E. Độ mới của kỹ thuật | 1 | Theo mẫu có sẵn; phần giữ quãng cuộn là biến thể nhỏ, đã chạy thử |
| **Tổng** | 8 | **Mức: Cao** (chạm điểm chặn) |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `AppNavHost.kt`, `AppNavHostTest.kt`, `settings.gradle.kts`, `app/build.gradle.kts`, `:core:ads` (`AdPlacement.kt`, hàm mới). `rememberPrivacyOptions` có ích cho mọi app: đề xuất về dự án mẫu sau khi merge (`docs/ops/from-app.md`), ghi trong mô tả PR.
- Task khác có thể xung đột: T-015 cùng sửa bốn file vỏ app ở trên. Phần gộp: T-015 thêm `AppScreens.onboarding`, `OnboardingCallbacks` và đổi đích sau Loading; T-016 thêm `AppScreens.settings`, `SettingsCallbacks`, `ProjectsCallbacks.onOpenSettings`. Giữ cả hai; trong `AppNavHostTest`, `fakeScreens` có cả hai đích giả. Mỗi file build giữ cả hai dòng mới. Hai plan không tạo chung file nào.
- T-017 thay "Coming soon" của hai dòng sao lưu, và vẽ các trạng thái còn lại của `SettingsScreen`.
- Đề xuất thứ tự chạy: sau T-015.

## 7. Điều kiện dừng riêng

- Phải đổi cách `:core:ads` xử lý đồng ý hay thanh đáy (ngoài hàm mới và `collapsibleLayer` của `SETTINGS_BOTTOM`) thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Lớp quảng cáo nổi của thanh đáy ở màn Cài đặt.** `is_show_native_collap` mặc định bật, nên khi `settings_bottom` được bật, một lớp cao khoảng 299 dp sẽ tự mở và che các dòng của nhóm "About". Đề xuất: tắt lớp này riêng cho `settings_bottom`, vì spec yêu cầu không dòng nào bị che; đổi lại mất lượt hiển thị `native_collap` ở màn này. Phương án khác: giữ lớp nổi như danh sách dự án (người dùng tự thu gọn), khi đó bỏ dòng sửa `AdPlacement.kt` và cần sửa spec KB-1, KB-9.
2. **Hai dòng "Back up all projects", "Restore from a file" trước khi có T-017.** Đề xuất: hiện đủ như thiết kế, bấm thì báo "Coming soon", như các nút khác trước đây. Cần làm T-017 trước khi phát hành production.
3. **Chữ không có trên thiết kế.** Đề xuất: "Off", "Cancel", "Coming soon", "Couldn't save. Try again.", "Couldn't open the page.", "Back"; bản tiếng Việt do AI dịch, người duyệt xem trong PR.
4. **Cờ Cài đặt bị tắt lúc người dùng đang ở màn này.** Spec không nói. Đề xuất: màn đóng, về danh sách dự án, như màn Tạo dự án.
5. **Dòng giữ chỗ sau khi quảng cáo lỗi.** Để dòng không nhảy, cuối nội dung còn một khoảng trống (khoảng 122 dp) tới khi rời màn, chỉ thấy khi cuộn tới cuối. Đề xuất: chấp nhận.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261203-02 ngày 2026-12-03, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261203-02: plan T-057, T-015, T-016 và danh sách RUN-20261203-02, bắt đầu phiên khi merge; xác nhận spec onboarding; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #56. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

### RUN-20261203-02, phiên bản plan 1

- **Kết quả:** đã merge (commit f5b1463, 2026-12-03 10:13 UTC)
- **Nhánh, PR:** `claude/T-016-man-cai-dat`, PR #60
- **Đã làm:** module `:feature:settings` theo mục 3.1 (màn, ViewModel, liên kết ngoài, hộp thoại chọn, thanh đáy `settings_bottom`), `rememberPrivacyOptions` và `collapsibleLayer = false` của `SETTINGS_BOTTOM` ở `:core:ads`, nối nút cài đặt trong `AppNavHost`, kịch bản emulator `T-016-cai-dat.txt`, ngân sách kịch bản 1300 giây ở ba file. T-015 không merge trong phiên: kịch bản theo nhánh "T-015 chưa merge" của mục 4 (bỏ dòng onboarding); `AppNavHost` không có đích onboarding. Đúng 49 file của mục 3.2.
- **Test viết trước:** 43 test (commit a1eb3c1), đều thất bại đúng lý do trước code (`:feature:settings` 34, `:core:ads` 3, `:app` 6; trạng thái đứng ở `Loading`, thiếu tag và dòng, không có hiệu ứng `Close`/`SaveFailed`, `rememberPrivacyOptions` trả `null`, `collapsibleLayer` còn `true`, vỏ app không điều hướng). 5 screenshot test qua trên khung rỗng vì chưa có ảnh chuẩn. 0 test viết chặt thêm. Test JVM mọi module: chỉ đỏ đúng 43 test mới.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 6 ghi chú (xem báo cáo phiên, mục Cần người kiểm tra). Không sửa gì.
- **Kết quả CI:** `scripts/check.sh` cục bộ qua (3207 test JVM, 0 lỗi, 143 ảnh); `pr-check` xanh ở vòng đầu (lần chạy 47079083096).
- **Lệch so với plan:**
  - Bước 4 (chi tiết test): `SettingsRouteTest.backButton_callsOnBack` đổi hàm phụ `tap()` (có `performScrollTo()`) thành `performClick()` vì nút back nằm ở thanh trên, ngoài cột cuộn (lỗi "Semantic Node has no parent layout with a Scroll SemanticsAction"); điều test kiểm (nút back gọi `onBack` một lần) giữ nguyên; trước sửa đỏ, sau sửa qua. Đây là test thêm ngoài mục 4, cùng `saveFails_showsMessage`; mọi câu khẳng định của mục 4 còn đủ ở các test cùng tên.
  - Code: `IconButton` đặt 48 dp (Material 3 đo 40 dp, test 48 dp theo thiết kế); bỏ `TextAlign.End` ở chữ giá trị (ở cỡ chữ gấp đôi mép phải dòng vượt node).
  - Chữ tiếng Việt do AI dịch; "Coming soon" dùng lại "Sắp ra mắt" của danh sách dự án.
- **Việc còn lại:** bốn ảnh thiết kế `backing-up`, `no-projects` thuộc T-017. Plan T-015 khi chạy lại phải giữ ngân sách 1300 giây (plan hiện ghi 1100).
- **Cần người xem:** 5 ảnh chuẩn mới; chữ tiếng Việt; ảnh so sánh thiết kế; đề xuất `rememberPrivacyOptions` về dự án mẫu; xóa tay nhánh `claude/T-016-man-cai-dat`.
