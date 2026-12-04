---
ticket: T-042
title: Màn Xuất: chọn định dạng, chất lượng, watermark, tùy chọn mở bằng quảng cáo
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 26.5M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: [ads, analytics] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order: 4 # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer: Nhật # bắt buộc khi risk_level là high
approved_at: 2026-12-04
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-042: MÀN XUẤT: CHỌN ĐỊNH DẠNG, CHẤT LƯỢNG, WATERMARK, TÙY CHỌN MỞ BẰNG QUẢNG CÁO

## 1. Tóm tắt

Thêm màn Xuất, trạng thái chọn tùy chọn, vào `:feature:export`. Nút "Export" của màn vẽ mở màn này. Người dùng chọn được định dạng, chất lượng và watermark; một quảng cáo có thưởng mở cả ba tùy chọn thêm. Nút "Export MP4" chưa làm ra file, chỉ báo "Coming soon" tới T-045. Bố cục, luồng mở khóa và điều hướng đã chạy thử (mục 4.1).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/export/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-1 | Mở từ màn vẽ; thẻ tóm tắt; nút đóng và Back về màn đã mở, không có quảng cáo toàn màn hình; xoay máy giữ lựa chọn | Làm đủ. Lối từ màn Hoàn thành bài học là T-053 |
| KB-1 | Những gì vừa vẽ đã được lưu | Thuộc T-020. Màn vẽ hiện chưa lưu, nên thẻ tóm tắt hiện bản đã lưu trên máy (mục 6) |
| KB-2 | Định dạng, chất lượng, watermark, nhãn "Ad", nút ghim đáy | Làm đủ |
| KB-3 | Một quảng cáo mở ba tùy chọn trong một lần mở màn | Làm đủ. Đóng sớm, không có quảng cáo, khóa tắt: `:core:ads` đã làm |
| KB-9 | Màn thấp, máy gập, chế độ tối, chữ lớn, vùng chạm 48 dp | Làm đủ cho trạng thái chọn, thêm xoay ngang |
| KB-10 | Cờ tắt thì không có lối vào; cờ đổi lúc đang ở màn thì không ngắt | Màn vẽ đã ẩn nút theo cờ và là lối vào duy nhất. Màn Xuất không đọc cờ, nên cờ đổi không ngắt việc đang làm |

Thiết kế tham chiếu: `features/export/design/README.md`, ảnh `ExportScreen_options_light`, `ExportScreen_options_dark` và số liệu cùng tên trong `design/context/`.

ADR liên quan: ADR-0001, ADR-0003, ADR-0019, ADR-0020, ADR-0024, ADR-0045

## 3. Giải pháp

### 3.1. Cách làm

**Dữ liệu.** `ExportRepository`, lớp cài đặt `internal` nhận `ProjectStore` và `FrameRenderer`, chỉ đọc:

- `open(id): Project?`: như `DefaultEditorRepository.open`.
- `preview(project): ImageBitmap`: khung đầu ở `RenderSize.thumbnail(project)`, có nền. Có thể ném `IOException`.

**Trạng thái.** `ExportUiState`: `Loading`, `Failed`, `Options(project, preview: ImageBitmap?, options: ExportOptions, extrasUnlocked: Boolean)`. `ExportOptions`, `ExportFormat` là lớp có sẵn. `enum ExportExtra(code)`: `NO_WATERMARK("no_watermark")`, `PNG_SEQUENCE("png_sequence")`, `TRANSPARENT_GIF("transparent_gif")`, có `applyTo(options)`.

**`ExportViewModel(savedState, repository, analytics, logger)`.**

- `open()` chạy lúc tạo và khi bấm "Try again". Đọc mã dự án từ `savedState["projectId"]`. Không đọc được hay dự án không có khung thì `Failed`. Mặc định: MP4, độ phân giải của dự án, watermark bật, chưa mở khóa.
- Ảnh xem trước đọc sau khi đã có `Options`. Lỗi `IOException` thì ghi log, màn vẫn dùng được.
- Mọi lần chọn đi qua một hàm `choose(extra, change): Boolean`. Tùy chọn đang khóa thì hàm không đổi gì, nhớ `extra` vào `savedState["requested"]`, trả `true`. Không khóa thì đổi và trả `false`. `onFormatClick` và `onWatermarkChange` trả lại giá trị đó; `onResolutionClick` không bao giờ khóa.
- `onExtrasGranted(adWatched)`: đã mở rồi thì bỏ qua. Chưa thì đặt `extrasUnlocked = true` và áp tùy chọn đã nhớ **trong một lần gán trạng thái**.
- Định dạng, chất lượng, watermark, `extrasUnlocked` ghi vào `savedState` mỗi lần đổi. Chúng còn khi xoay máy và khi hệ thống dừng app; đóng màn thì hết.
- Log thẻ `Export`: mở được, không mở được, đổi lựa chọn, mở khóa. Không ghi mã hay tên dự án.

**Quảng cáo có thưởng.** `ExportRoute` nhận tham số composable `unlock`, test truyền bản giả. Mặc định là `rememberExportUnlock`:

```kotlin
internal class ExportUnlock(val adRequired: Boolean, val start: () -> Unit)

@Composable
internal fun rememberExportUnlock(unlocked: Boolean, onGranted: (adWatched: Boolean) -> Unit): ExportUnlock {
    val ads = LocalAdsController.current
    val action = rememberRewardedAction(
        AdPlacement.EXPORT_RW_EXTRA,
        // The reward comes while the ad still covers the screen; a grant without an ad does not.
        onGranted = { onGranted(ads?.fullScreenAdShowing?.value == true) },
    )
    val adRequired = rememberRewardedAdRequired(AdPlacement.EXPORT_RW_EXTRA) == true
    // A dialog opened again while the ad was on its way must not ask for a second ad.
    if (!unlocked) RewardedAdDialog(action, stringResource(R.string.export_unlock_title)) { /* export_unlock_body */ }
    return ExportUnlock(adRequired, action::start)
}
```

- Màn gọi `if (viewModel.onFormatClick(it)) extras.start()`, watermark cũng vậy. `onGranted` là `viewModel::onExtrasGranted`, nên kết quả không mất khi activity được dựng lại.
- `unlocked` là `extrasUnlocked` của trạng thái. Thiếu điều kiện này thì có một khe hẹp: bấm "Watch ad", Back trước khi quảng cáo phủ màn, chạm một tùy chọn khác. Khi đó xem xong quảng cáo, hộp thoại vẫn hỏi xem tiếp (rà soát đã tái hiện với `RewardedAction` thật).
- Nhãn "Ad" và dòng "Turn off by watching one ad" hiện khi `adRequired && !extrasUnlocked`.
- Sự kiện `export_option_unlock_rewarded` chỉ ghi khi `adWatched`. `onGranted` của `:core:ads` không cho biết có quảng cáo hay không, nên dùng `fullScreenAdShowing`. Đã chạy thử với `AdsController` thật (mục 4.1). Không sửa `:core:ads`, vì module này là của dự án mẫu (`docs/ops/to-app.md`).

**`ExportScreen`, không trạng thái.** Gốc là `InContentAds(listOf(EXPORT_OPTIONS_MREC))`, rồi `Surface(color = background)`, rồi `BoxWithConstraints`. Nội dung là một cột rộng tối đa 411 dp, căn giữa:

- **Thanh trên**: cao ít nhất 64 dp; nút đóng 48 dp, "Export". Không phải `Options` thì không có nút ghim đáy. `Failed` có "Can't open this project." và "Try again".
- **Phần cuộn** (`verticalScroll`, không dùng `LazyColumn` để quảng cáo không bị dựng lại khi cuộn), lề 16, trên 4, dưới 16:
  - **Thẻ tóm tắt**: ảnh nằm gọn trong ô 96 × 96 theo tỷ lệ dự án. Nền ảnh là màu nền của dự án, như `Project.backgroundColor()` của màn vẽ. Watermark bật thì vẽ `WatermarkPainter` lên ảnh bằng `drawIntoCanvas`. Tên tối đa 2 dòng. Thời lượng từ `ExportTimeline.durationMicros`.
  - **MREC**: `Box(Modifier.fillMaxWidth().heldSpace(), TopCenter) { mrec(Modifier) }`. Không truyền `fillMaxWidth()` vào `AdSlot`: khung 300 dp bên trong sẽ dạt sang trái. `heldSpace()` là một `layout` giữ chiều cao lớn nhất mà khe từng có, cộng 16 dp phía trên; khe chưa từng có chiều cao thì không chiếm chỗ. Cần nó vì `AdSlot` co về 0 khi nạp lỗi, còn spec bắt giữ 250 dp.
  - **Định dạng**: bốn thẻ cao ít nhất 64 dp, cách nhau 8, `selectable` với `Role.RadioButton`.
  - **Chất lượng**: ô bấm 48 dp, hình chip bên trong cao 28 dp. Dự án 720p không có chip "1080p".
  - **Watermark**: cả dòng là `toggleable` với `Role.Switch`, cao ít nhất 58 dp. Mở khóa rồi thì không còn dòng phụ.
- **Nút ghim đáy**: `PrimaryButton`, cách phần cuộn 24 dp để quảng cáo không sát nút, cách đáy 20 dp.
- **Cửa sổ thấp hơn 480 dp**: thanh trên cao ít nhất 48 dp, nút cách đáy 4 dp.
- `SnackbarHost` ở đáy màn, đè nút ghim đáy, không đè quảng cáo.
- `testTag`: `export_screen`, `export_close`, `export_content`, `export_preview`, `export_mrec`, `export_format_<tên thường>`, `export_ad_badge`, `export_quality_<tên thường>`, `export_watermark`, `export_start`, `export_retry`. Đặt trong `object ExportTestTags`. Tên thường đổi bằng `lowercase(Locale.ROOT)`.

**Nút làm gì ở bản này:**

| Nút | Bản này | Ticket làm thật |
| --- | --- | --- |
| "Export" trên màn vẽ | Mở màn Xuất của dự án | T-020 lưu trước khi mở |
| Định dạng, chất lượng, watermark | Chọn được, kể cả mở khóa bằng quảng cáo | |
| "Export MP4" và ba chữ khác | "Coming soon" | T-045 |

**Vỏ app và màn vẽ** (câu hỏi 1). `ExportDestination(val projectId: String)`, `exportScreen(onClose)`. `EditorRoute`, `EditorScreen`, `editorScreen` thêm `onExport`; nút "Export" gọi nó thay cho `onComingSoon`. Ở `EditorScreen` (không phải `EditorRoute`), tham số có mặc định `onExport: () -> Unit = {}`, để test mới của T-019 (`EditorCanvasGestureTest`) vẫn biên dịch được; `EditorRouteTest.export_opensThisProject` bắt được nếu quên nối. Trong `AppNavHost`:

```kotlin
// Only from the drawing screen itself: not a second time, not while it animates away.
onExport = { id ->
    if (navController.currentDestination?.hasRoute<EditorDestination>() == true) {
        navController.navigate(ExportDestination(id.value))
    }
},
```

`ExportCallbacks(onClose)` gọi `popBackStack<ExportDestination>(inclusive = true)`. `AppScreens` thêm `export`. Lời giao rà soát PR nêu đích danh hai đích mặc định `editor` và `export` của `AppScreens`, vì test JVM không kiểm được chúng.

**Khi task cùng danh sách đã merge hay chưa.** Plan không dựa vào task nào trong ba task.

| File | T-019 đã merge | T-050 đã merge | Chưa merge |
| --- | --- | --- | --- |
| `EditorScreen.kt`, `EditorScreenTest.kt`, `EditorRouteTest.kt`, `EditorScreenScreenshotTest.kt` | Giữ `onStroke` và trạng thái mới, thêm `onExport` | Không đổi | Chỉ thêm `onExport` |
| `AppNavHost.kt`, `AppNavHostTest.kt` | Không đổi | Giữ đích và đích giả của T-050, thêm `export` | Chỉ thêm `export` |
| `app/build.gradle.kts` | Không đổi | Giữ dòng `:feature:lessons` nếu có | Thêm một dòng |

T-058 chỉ sửa `:feature:onboarding`, không chung file nào.

**Icon** trong `res/drawable/`, `viewportWidth`/`viewportHeight` 960, 24 dp, `fillColor` `@android:color/white`, từ Material Symbols Rounded (Apache 2.0, tải 2026-12-04):

- `ic_export_close.xml`:
  `M480,536L284,732Q273,743 256,743Q239,743 228,732Q217,721 217,704Q217,687 228,676L424,480L228,284Q217,273 217,256Q217,239 228,228Q239,217 256,217Q273,217 284,228L480,424L676,228Q687,217 704,217Q721,217 732,228Q743,239 743,256Q743,273 732,284L536,480L732,676Q743,687 743,704Q743,721 732,732Q721,743 704,743Q687,743 676,732L480,536Z`
- `ic_export_smart_display.xml`:
  `M411,640L634,497Q643,491 643,480Q643,469 634,463L411,320Q401,313 390.5,319Q380,325 380,337L380,623Q380,635 390.5,641Q401,647 411,640ZM160,800Q127,800 103.5,776.5Q80,753 80,720L80,240Q80,207 103.5,183.5Q127,160 160,160L800,160Q833,160 856.5,183.5Q880,207 880,240L880,720Q880,753 856.5,776.5Q833,800 800,800L160,800ZM160,720L800,720L800,240L160,240L160,720Z`
- `ic_export_ios_share.xml`: chép nguyên `feature/editor/src/main/res/drawable/ic_editor_ios_share.xml`.

**Chữ** (tiếng Anh, tiếng Việt; tên chuỗi có tiền tố `export_`):

- Trên thiết kế và spec: "Export" ("Xuất"), "Format" ("Định dạng"), "MP4 video" ("Video MP4"), "With sound · plays everywhere" ("Có âm thanh · mở được ở mọi nơi"), "GIF", "Loops, no sound · good for chats" ("Lặp lại, không âm thanh · hợp để nhắn tin"), "PNG sequence" ("Chuỗi ảnh PNG"), "One image per frame · for editing apps" ("Mỗi khung một ảnh · cho ứng dụng chỉnh sửa"), "Transparent GIF" ("GIF trong suốt"), "No background · stickers" ("Không có nền · làm nhãn dán"), "Ad" ("QC"), "Quality" ("Chất lượng"), "Frameloop watermark" ("Watermark Frameloop"), "Turn off by watching one ad" ("Xem một quảng cáo để tắt"), "Export MP4" ("Xuất MP4"), "Export GIF" ("Xuất GIF"), "Export PNGs" ("Xuất ảnh PNG"), "Export transparent GIF" ("Xuất GIF trong suốt").
- Dòng tóm tắt là `plurals`: "%1$d frame · %2$d fps · %3$.1f s", "%1$d frames · %2$d fps · %3$.1f s" ("%1$d khung · %2$d fps · %3$.1f giây").
- Không có trên thiết kế: "Close" ("Đóng"), "Coming soon" ("Sắp ra mắt"), "Can't open this project." ("Không mở được dự án này."), "Try again" ("Thử lại"), "Unlock extra options?" ("Mở thêm tùy chọn?"), "Watch one ad to use PNG sequence and Transparent GIF and to turn off the watermark for this export." ("Xem một quảng cáo để dùng Chuỗi ảnh PNG, GIF trong suốt và tắt watermark cho lần xuất này.").
- `translatable="false"`: "720p", "1080p", "9:16", "16:9", "1:1", "%1$s · %2$d × %3$d".

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/ExportRepository.kt` | Interface |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/DefaultExportRepository.kt` | Lớp cài đặt |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/di/ExportModule.kt` | Hilt module |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportUiState.kt` | `ExportUiState`, `ExportExtra` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportViewModel.kt` | Mục 3.1 |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportScreen.kt` | `ExportRoute`, `ExportScreen`, `ExportTestTags` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportOptionsContent.kt` | Phần cuộn: thẻ tóm tắt, MREC, định dạng, chất lượng, watermark |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportUnlock.kt` | `ExportUnlock`, `rememberExportUnlock` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/navigation/ExportNavigation.kt` | `ExportDestination`, `exportScreen` |
| Sửa | `feature/export/src/main/res/values/strings.xml` | Thêm chữ tiếng Anh |
| Tạo | `feature/export/src/main/res/values-vi/strings.xml` | Chữ tiếng Việt |
| Tạo | `feature/export/src/main/res/drawable/ic_export_close.xml` | Vector (mục 3.1) |
| Tạo | `feature/export/src/main/res/drawable/ic_export_smart_display.xml` | Vector (mục 3.1) |
| Tạo | `feature/export/src/main/res/drawable/ic_export_ios_share.xml` | Vector (mục 3.1) |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/MainDispatcherRule.kt` | Chép từ `:feature:sample` |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/Fakes.kt` | `FakeExportRepository`, `RecordingAnalytics`, dự án mẫu 48 khung |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportViewModelTest.kt` | Unit test |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/DefaultExportRepositoryTest.kt` | Test kho |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportScreenTest.kt` | Test bố cục |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportRouteTest.kt` | Route với ViewModel thật và quảng cáo giả |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportScreenScreenshotTest.kt` | Ảnh chuẩn |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_options_light.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_options_dark.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_options_small.png` | Ảnh chuẩn, khung 360 × 640 |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_options_small_end.png` | Ảnh chuẩn, khung 360 × 640, cuộn hết |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_options_landscape.png` | Ảnh chuẩn, khung 640 × 360 |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_options_unfolded.png` | Ảnh chuẩn, khung 673 × 841 |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | `onExport` ở `EditorRoute`, `EditorScreen`, thanh tiêu đề |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/navigation/EditorNavigation.kt` | `editorScreen` thêm `onExport` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Mục 3.5, test `export_callsOnExport` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Truyền `onExport`, test `export_opensThisProject` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Chỉ truyền `onExport = {}` |
| Sửa | `app/build.gradle.kts` | Thêm `implementation(project(":feature:export"))` |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavHost.kt` | Mục 3.1, Vỏ app; sửa KDoc |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavHostTest.kt` | Đích giả màn Xuất và test mới |
| Sửa | `app/src/deviceScenarios/T-011-tao-du-an.txt` | Thêm bước mở màn Xuất (mục 4) |
| Tạo | `docs/features/export/design/review/ExportScreen_options_light_compare.png` | Do `scripts/design-compare.sh export` sinh |
| Tạo | `docs/features/export/design/review/ExportScreen_options_dark_compare.png` | Do `scripts/design-compare.sh export` sinh |
| Tạo | `docs/features/export/design/review/summary.md` | Do `scripts/design-compare.sh export` sinh |

Nơi khác đọc `app/build.gradle.kts` (`app/src/test/kotlin/com/vgl/draw/animation/ProductionPropertiesTest.kt`, `scripts/setup-check.sh`, `scripts/release.sh`, `scripts/ui-test-verdict.sh`, `scripts/tests/run.sh`) đọc phần khác của file, không bị ảnh hưởng và không bị sửa.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: `feature_export_enabled` (`FeatureFlag.EXPORT`), đã có, bật sẵn trên staging, màn vẽ đã theo dõi
- Quảng cáo: `export_options_mrec`, `export_rw_extra` (spec mục 5, đã có trong `AdPlacement`)
- Sự kiện phân tích: `export_option_unlock_rewarded` với `option` (spec mục 6, đã duyệt); tên sự kiện là `const val EVENT_...` để `scripts/ads-plan.py` đọc được
- File R2: Không chạm
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py`: "Cần xem trước" 1 test, "Nên xem" 9 test. `EditorScreenScreenshotTest.drawingNoAd_landscape` và ba test của `EditorScreenTest` không đổi câu khẳng định: nút "Export" giữ nguyên hình. Bốn test `AppNavHostTest.recreate_*` đi qua `fakeScreens`. `ScreenNameTest` và `NetworkDialogControllerTest` chỉ nhắc `AppNavHost` trong chú thích. Đã chạy trên bản thử (mục 4.1): chỉ test ở dòng đầu của bảng đỏ.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| "Export" trên màn vẽ báo "Coming soon" | "Export" gọi `onExport` | `EditorScreenTest.notBuiltControls_callComingSoon` | Bỏ `EditorTestTags.EXPORT` khỏi danh sách, `assertEquals(10, notBuilt.size)`; mọi câu khác giữ. Phần bỏ ra thành test mới `export_callsOnExport`: bấm "Export" thì `onExport` gọi 1 lần, `comingSoonCalls` là 0 |
| `AppScreens` giả không có đích màn Xuất | Có đích giả | `AppNavHostTest` (mọi test dùng `fakeScreens`) | Giữ mọi câu khẳng định, chỉ thêm dữ liệu (ADR-0029) |

## 4. Kiểm thử

Test đo kích thước dùng `GraphicsMode.NATIVE`, dự án mẫu 48 khung, 12 fps, 1080 × 1920. Quảng cáo giả có cùng cấu trúc với `AdSlot`: `BoxWithConstraints(m) { Box(Modifier.height(h)) { Box(Modifier.size(300.dp, h)) } }`. Vị trí lấy từ `positionInRoot` và `size`. Test có `mainClock.autoAdvance = false` gọi `waitForIdle()` quanh mỗi `advanceTimeByFrame()`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-1: mở từ màn vẽ | Compose UI test, test vỏ app | `EditorScreenTest.export_callsOnExport`; `EditorRouteTest.export_opensThisProject` (đúng mã dự án); `AppNavHostTest.export_opensFromEditor` (đúng mã dự án) |
| KB-1: bấm nhanh hai lần, hay bấm lúc màn vẽ đang đóng | Test vỏ app | `AppNavHostTest.export_twiceFast_oneEntry` (hai lần gọi, một lần đóng về màn vẽ); `export_whileEditorLeaves_staysOnList` |
| KB-1: đóng và Back về màn vẽ | Test vỏ app, Compose UI test | `AppNavHostTest.export_closeTwice_backToEditor`, `export_backReturnsToEditor`, `recreate_keepsExportScreen`; `ExportRouteTest.close_callsOnClose` |
| KB-1: thẻ tóm tắt | Compose UI test | `ExportScreenTest.summary_showsProject`: "Bouncing ball", "48 frames · 12 fps · 4.0 s", "9:16 · 1080 × 1920"; một khung thì "1 frame"; khung giữ 2 lần thì thời lượng tính đủ |
| KB-1: xoay máy, hệ thống dừng app | Compose UI test, unit test | `ExportRouteTest.recreate_keepsChoicesAndUnlock`; `ExportViewModelTest.newViewModel_sameSavedState_keepsChoicesAndUnlock`, đối chứng: `SavedStateHandle` mới thì về mặc định và khóa lại |
| Không mở được dự án; ảnh xem trước lỗi | Unit test, Compose UI test | `ExportViewModelTest.missingProject_failed_retryOpens`; `previewFails_optionsStillWork`, đối chứng: đọc được thì có ảnh; `ExportScreenTest.failed_showsRetry_noExportButton` |
| Kho | Robolectric | `DefaultExportRepositoryTest.open_onlyReadable` (`Ok` trả dự án; `NotFound`, `Corrupt`, `NewerVersion` trả `null`); `preview_firstFrameWithBackground` |
| KB-2: mặc định | Unit test | `ExportViewModelTest.defaults_followProject`: MP4, 1080p, watermark bật; dự án 720p thì 720p |
| KB-2: chọn định dạng, chất lượng | Compose UI test | `ExportRouteTest.freeChoices_change`: GIF được chọn, MP4 bỏ chọn, nút thành "Export GIF"; 720p được chọn, 1080p bỏ chọn. `ExportScreenTest.button_followsFormat`: đủ bốn chữ. `project720_hasNo1080`, đối chứng: dự án 1080p có |
| KB-2: nhãn "Ad" | Compose UI test | `ExportScreenTest.locked_showsAdMarks`: 2 nhãn và "Turn off by watching one ad"; `extrasUnlocked` hay `adRequired = false` thì không có |
| KB-3: hỏi trước, chưa đổi gì | Compose UI test | `ExportRouteTest.lockedOptions_askFirst`, với từng tùy chọn trong ba: `start` gọi 1 lần, trạng thái không đổi |
| KB-3: được thưởng | Unit test | `ExportViewModelTest.granted_appliesTappedAndOpensAll`, với từng tùy chọn: tùy chọn đã chạm được áp dụng; hai tùy chọn kia sau đó trả `false` (không hỏi). Thu mọi giá trị của `uiState`: không có giá trị nào đã mở khóa mà chưa áp dụng |
| KB-3: thưởng tới khi activity đã dựng lại | Compose UI test | `ExportRouteTest.grantAfterRecreate_applied`: gọi `onGranted` của lần dựng cũ sau `recreate()`, hai lần; tùy chọn áp dụng, một sự kiện |
| KB-3: đóng sớm, từ chối | Compose UI test | `ExportRouteTest.notGranted_nothingChanges`: chạm lại thì hỏi lại; đối chứng: gọi `onGranted` thì đổi |
| KB-3: khóa tắt | Compose UI test | `ExportRouteTest.noAdNeeded_appliesAtOnce`: `unlock` mặc định không có `AdsController`; gạt watermark thì tắt ngay, không có sự kiện |
| KB-3: đóng sớm, không có quảng cáo, mất mạng, app ra nền lúc chờ | Đã có | `RewardedTurnsTest.notReady_allowAfter2_grantsOnSecondTryInARow_thenCountsAgain`, `dismissedBeforeReward_noGrant_anyPolicy`; `RewardedActionTest.noAdNetwork_closesDialog_notifiesCheckConnection`, `backgroundWhileDecisionWaits_timeout_closesOnce`, `backAfterWatch_closesDialog_resultStillOnce`; `AdsControllerHostTest.rewarded_stoppedHost_notShown_keptInSlot` |
| Sự kiện | Unit test | `ExportViewModelTest.unlock_logsOnlyWhenAdWatched`: `adWatched = true` ghi đúng một sự kiện với `option` của tùy chọn đã chạm, gọi lại không ghi thêm; `false` thì không ghi mà vẫn mở khóa |
| `export_options_mrec`: giữa màn, giữ chỗ khi lỗi | Compose UI test | `ExportScreenTest.mrec_centred_gaps`: quảng cáo căn giữa (411 dp: bắt đầu ở 55,7 dp), cách thẻ định dạng đầu ít nhất 24 dp. `mrecFails_cardsStay`: chiều cao 250 thành 0, thẻ MP4 không dời. `mrecNeverShown_noSpace`: thẻ MP4 cao hơn đúng 266 dp |
| Quảng cáo không sát nút xuất | Compose UI test | `ExportScreenTest.contentEnds24dpAboveButton`, ở 411 × 891, 360 × 640 và 640 × 312 |
| KB-9: không che, không cắt | Compose UI test | `ExportScreenTest.everyControl_reachable`, ở 360 × 640, 640 × 360, 640 × 312 và 673 × 841: cuộn tới từng thẻ, chip, dòng watermark thì thấy đủ; nút đóng và nút xuất luôn thấy đủ trong cửa sổ |
| KB-9: vùng chạm, chữ lớn | Compose UI test | `ExportScreenTest.controls_atLeast48dp`; `largeText_nothingCut`, 360 × 640, `fontScale = 2`, với GIF trong suốt được chọn (nhãn nút dài nhất): không dòng chữ nào bị cắt ba chấm |
| KB-9: chế độ tối | Compose UI test | `ExportScreenTest.dark_titleUsesOnBackground`: màu từ `TextLayoutResult` |
| KB-10: cờ tắt | Đã có | `EditorViewModelTest.exportFlag_followsFlow`, `EditorScreenTest.exportOff_noButton` |
| Nút xuất chưa có | Compose UI test | `ExportRouteTest.export_showsComingSoon` |
| Đúng thiết kế, đúng bảng chữ | Screenshot test | `ExportScreen_options_light.png`, `ExportScreen_options_dark.png`, khung `en-w411dp-h891dp-xxhdpi`, chừa 28 dp phía trên, quảng cáo giả 300 × 250, ảnh xem trước có quả bóng; `scripts/design-compare.sh export` |
| Ảnh thiết kế của ticket khác (T-045): `ExportScreen_exporting_light`, `ExportScreen_exporting_dark`, `ExportScreen_error_light`, `ExportScreen_error_dark` | Screenshot test | T-045 vẽ |
| Ảnh thiết kế của ticket khác (T-046): `ExportScreen_done_light`, `ExportScreen_done_dark` | Screenshot test | T-046 vẽ |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `ExportScreen_options_small.png`, `ExportScreen_options_small_end.png` |
| Xoay ngang, máy gập | Screenshot test khung `w640dp-h360dp-land-xxhdpi`, `w673dp-h841dp-xxhdpi` | `ExportScreen_options_landscape.png`, `ExportScreen_options_unfolded.png` |
| Mở màn Xuất từ màn vẽ, đóng về màn vẽ | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-011-tao-du-an.txt`) | Sửa kịch bản như dưới |
| Xem quảng cáo có thưởng thì mở ba tùy chọn; đóng sớm thì không | Kiểm tra thủ công (máy thật: quảng cáo thật) | Bản staging, quảng cáo thử của Google: chạm "PNG sequence", "Watch ad", đóng sớm; làm lại và xem hết. Log thẻ `VGL.Export` có dòng `Extras unlocked: png_sequence, ad watched: true` |

Kịch bản `T-011-tao-du-an.txt`: giữ `timeout` 180. Thay bốn dòng cuối bằng:

```text
tap idp=project_card_
wait id=editor_canvas 20
tap id=editor_export
wait id=export_start 20
shot export
tap id=export_close
wait id=editor_canvas 20
back
wait id=projects_screen 20
```

Thêm vào cuối `criterion`: `; "Export" mở màn Xuất, đóng thì về màn vẽ`. Kịch bản chạy thật 68 giây trước T-018. T-018 thêm khoảng 60 giây và plan này khoảng 15 giây, đều là ước tính: lần chạy gần nhất lỗi ở bước 4 vì lệnh đọc màn hình (FB-20261203-02). Không thêm tệp nên ngân sách 1300 giây không đổi.

**Ngoại lệ viết test trước:** chuỗi, icon, file build (tài nguyên, cấu hình); ảnh chuẩn (ghi khi màn đã vẽ); kịch bản emulator (chạy ở `device-session` cuối phiên); dòng đọc `fullScreenAdShowing` và điều kiện `!unlocked` của hộp thoại trong `rememberExportUnlock` (feature không dựng được `AdsController` trong test; đã chạy thử trong test của `:core:ads`, và có dòng máy thật ở trên).

### 4.1. Chạy thử

E dưới 2 nên không bắt buộc; đã chạy vì plan đưa `:feature:export` vào `:app` và vì luồng mở khóa quyết định cách làm.

- **Đã chạy thử:** bản thử của màn, ViewModel, đích điều hướng và nút "Export" của màn vẽ, trong worktree từ `a0be238`, 2026-12-04, không commit, đã xóa. Không chạy `scripts/check.sh`.
- **Lệnh:** `./gradlew :feature:export:testDebugUnitTest --tests '*Trial*' :feature:editor:testDebugUnitTest :app:testStagingDebugUnitTest --tests '*navigation*' --continue`; `./gradlew :core:ads:testDebugUnitTest --tests '*AdsControllerMaxRewardedTest.trial*'`; `./gradlew :app:assembleStagingRelease`.
- **Bố cục, số đo thật (dp):**

| Cửa sổ | Phần cuộn | Nút xuất | Quảng cáo bắt đầu ở x |
| --- | --- | --- | --- |
| 411 × 891 | 64 tới 795 | 819 tới 871 | 55,7 |
| 360 × 640 | 64 tới 544 | 568 tới 620 | 30 |
| 360 × 640, chữ gấp đôi | 64 tới 542,7 | 566,7 tới 620 | 30 |
| 640 × 360 | 48 tới 280 | 304 tới 356 | 170,3 |
| 640 × 312, chữ gấp đôi | 48 tới 230,7 | 254,7 tới 308 | 170,3 |
| 673 × 841 | 64 tới 745 | 769 tới 821 | 186,7 |

- Cuộn hết thì dòng watermark nằm trọn trên nút xuất ở mọi cửa sổ. Quảng cáo từ 250 về 0 dp: dòng watermark không dời.
- **Lỗi thấy khi mở ảnh hay đọc code, đã sửa vào mục 3.1:** xoay ngang thì quảng cáo chỉ cách nút xuất 4 dp; `AdSlot` nhận `fillMaxWidth()` thì khung 300 dp dạt sang trái.
- **Có quảng cáo hay không:** với `AdsController` thật và quảng cáo giả, `fullScreenAdShowing` lúc có kết quả: được thưởng thì `true`; mở ở lần thử thứ hai không có quảng cáo thì `false`; quảng cáo hiện lỗi mà vẫn mở thì `false`.
- **Mở khóa:** chạm "PNG sequence" thì hỏi một lần, MP4 vẫn được chọn. `recreate()` rồi gọi kết quả của lần dựng cũ hai lần: PNG được chọn, hết nhãn "Ad", watermark tắt được mà không hỏi, một sự kiện.
- **Điều hướng:** mở hai lần liền nhau, đóng hai lần liền nhau: về màn vẽ. Bấm "Export" ngay sau Back: ở lại danh sách.
- **Test có sẵn:** mọi test `navigation` và `:feature:editor` qua, trừ `EditorScreenTest.notBuiltControls_callComingSoon` (`calls after editor_export expected:<1> but was:<0>`), đúng như mục 3.5.
- **Bản release:** `BUILD SUCCESSFUL in 3m 46s`, gồm R8; không cần luật R8 riêng.
- **Chưa chạy:** hộp thoại và quảng cáo có thưởng thật, MREC thật, kịch bản emulator trên máy ảo, chữ tiếng Việt.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (quảng cáo: đặt `export_options_mrec` và `export_rw_extra` lên màn lần đầu), 4 (sự kiện mới `export_option_unlock_rewarded`)

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | `:feature:export`, `:feature:editor`, vỏ app |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế đã duyệt; thiếu chữ của hộp thoại và bố cục xoay ngang |
| C. Khả năng kiểm chứng tự động | 1 | Phần lớn có test; quảng cáo thật cần máy thật |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorScreen.kt` mà T-019 cũng sửa, `AppNavHost.kt` mà T-050 cũng sửa |
| E. Độ mới của kỹ thuật | 1 | `rememberRewardedAction` và MREC đã dùng ở màn xem thử quảng cáo; màn theo mẫu Tạo dự án |
| **Tổng** | 8 | **Mức: Cao** (chạm điểm chặn) |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `AppNavHost.kt`, `AppNavHostTest.kt`, `app/build.gradle.kts`, `EditorScreen.kt` và test của nó, `T-011-tao-du-an.txt`.
- Task khác có thể xung đột: T-019 và T-050 (bảng cuối phần Vỏ app, mục 3.1).
- **T-020 (tự lưu):** chờ lưu xong rồi mới gọi `onExport`. Từ lúc T-019 merge tới lúc T-020 merge, màn Xuất không có nét vừa vẽ; nét vẫn còn khi quay lại màn vẽ.
- **T-040:** nút "Export" đã nối, không nối lại.
- **T-045, T-046:** thêm trạng thái vào `ExportUiState`, thêm vị trí của mình vào `InContentAds`, thay "Coming soon". Giữ `extrasUnlocked` qua mọi trạng thái (KB-3).
- **T-053:** thêm lối vào từ màn Hoàn thành bài học và ẩn nút khi cờ Xuất tắt.
- Đề xuất về dự án mẫu sau khi merge (`docs/ops/from-app.md`, ghi trong mô tả PR): `AdSlot` giữ chỗ khi nạp lỗi; `onGranted` cho biết có xem quảng cáo hay không.
- Đề xuất thứ tự chạy: sau T-019 và T-050, để gộp một lần; chạy trước cũng được.

## 7. Điều kiện dừng riêng

- Phải sửa `:core:ads` thì dừng.

## 8. Câu hỏi cho người duyệt

**Cần người quyết:**

1. **Nối nút "Export" của màn vẽ ngay ở T-042?** Ticket T-042 giao việc này cho T-040 khi T-040 chưa xong, còn ticket T-040 lại giao cho T-042. T-040 đang bị chặn. Không nối thì không ai mở được màn Xuất để thử. Đề xuất: nối ngay. Người thử bản staging sẽ gặp nút "Export MP4" báo "Coming soon" tới T-045.

**Lựa chọn của AI, để biết:**

2. **Mở khóa mà không xem quảng cáo** (hai lần không có quảng cáo, hay khóa tắt) thì không ghi `export_option_unlock_rewarded`, theo đúng câu "được thưởng sau khi xem" của spec.
3. **MREC bị tắt từ xa lúc màn đang mở:** chỗ trống 250 dp giữ tới khi đóng màn. Feature không phân biệt được tắt với nạp lỗi. Lần mở sau thì không còn chỗ trống.
4. **Chữ không có trên thiết kế** (mục 3.1, Chữ), gồm hộp thoại mời xem quảng cáo, và bản tiếng Việt.
5. **Mở khóa rồi thì dòng watermark không còn dòng phụ.** Spec không có chữ cho lúc này.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261204-01 ngày 2026-12-04, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261204-01: plan T-058, T-019, T-050, T-042 và danh sách RUN-20261204-01, bắt đầu phiên khi merge; xác nhận spec onboarding; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #69. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). -->

### RUN-20261204-01, phiên bản plan 1

- **Kết quả:** đã merge (commit 9d84f64 trên nhánh chính, 2026-12-04 12:20 UTC).
- **Nhánh, PR:** `claude/T-042-man-xuat`, PR #76.
- **Đã làm:** 39 file của mục 3.2: màn Xuất ở trạng thái chọn tùy chọn trong `:feature:export` (kho, ViewModel, màn, phần cuộn, luồng mở khóa `rememberExportUnlock`, đích điều hướng), chữ `values` và `values-vi`, 3 icon, nút "Export" của màn vẽ gọi `onExport`, vỏ app nối màn Xuất (cột "đã merge" của bảng T-019 và T-050), kịch bản `T-011-tao-du-an.txt` thêm bước mở màn Xuất, 6 ảnh chuẩn, `design/review/`. Phiên con làm bước 3 đến 5 trong worktree.
- **Test viết trước:** commit 71ecd2b: `:feature:export` 36 (`ExportViewModelTest` 9, `DefaultExportRepositoryTest` 3, `ExportScreenTest` 14, `ExportRouteTest` 10), `:feature:editor` 2, `:app` 6. Cả 44 đỏ trên khung rỗng vì câu khẳng định (44 `AssertionError`); 6 screenshot test không so gì cho tới khi có ảnh chuẩn (ngoại lệ của plan). Phiên chính chạy lại ba module trên 71ecd2b trong worktree riêng: 400 test, 44 đỏ, cùng số theo lớp. Test JVM mọi module trên khung rỗng: chỉ đỏ 44 test đó. 1 test viết chặt thêm trước khi chạy: `export_whileEditorLeaves_staysOnList` có bước đối chứng mở màn Xuất từ màn vẽ. Đột biến sau code, cả 8 bị bắt: mở khóa bằng hai lần gán trạng thái (`granted_appliesTappedAndOpensAll`); không bỏ qua lần thưởng thứ hai (`unlock_logsOnlyWhenAdWatched`, `grantAfterRecreate_applied`); ghi sự kiện khi không xem quảng cáo (`unlock_logsOnlyWhenAdWatched`, `noAdNeeded_appliesAtOnce`); không lưu `unlocked` (`newViewModel_sameSavedState_keepsChoicesAndUnlock`); không giữ chỗ quảng cáo (`mrecFails_cardsStay`); khe quảng cáo `fillMaxWidth()` (`mrec_centred_gaps`, 16 dp thay cho 55,7); nút cách nội dung 8 dp (`contentEnds24dpAboveButton`, `largeText_nothingCut`); bỏ điều kiện "chỉ từ màn vẽ" ở `AppNavHost` (`export_twiceFast_oneEntry`, `export_whileEditorLeaves_staysOnList`).
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 12 ghi chú (mô tả PR #76 và báo cáo phiên). Không sửa gì sau rà soát.
- **Kết quả CI:** `scripts/check.sh` trên ba49611 (phiên chính chạy lại sau commit cuối): QUA, 3516 test JVM, 0 lỗi, 180 ảnh; `./gradlew :app:assembleStagingRelease` qua; `scripts/device-scenario.py check` của tệp kịch bản: mã 0. Lần `check.sh` đầu của phiên con đỏ ở lint (`UnusedBoxWithConstraintsScope` trong quảng cáo giả của test), sửa ở 90a022d. `pr-check` của ba49611 xanh ở vòng đầu, mất khoảng 29 phút (lần chạy 47328700164). `main-guard` của commit merge: ghi ở báo cáo phiên.
- **Lệch so với plan:**
  - Bước 4 (chi tiết test), test thêm ngoài bảng mục 4: `ExportViewModelTest.freeChoices_changeWithoutAsking`, `lockedOption_asksAndChangesNothing`, `logs_neverHoldProjectNameOrId`; `DefaultExportRepositoryTest.preview_unreadableFrame_throwsIOException`; `ExportScreenTest.taps_callBack`; `ExportRouteTest.opens_projectOfDestination`, `granted_appliesAndUnlocks`; `ExportViewModelTest` chạy bằng Robolectric vì ảnh xem trước là `ImageBitmap`. Rà soát: mọi câu của mục 4 còn đủ, không nới.
  - ADR-0032/L5, thay đổi ở file test sau commit test (90a022d): `FakeMrec` trong `Fakes.kt` đọc `maxWidth` và không vẽ khi chỗ hẹp hơn 300 dp, vì lint dừng `:app:lintStagingDebug`. Trước: lint 1 lỗi, test của `:feature:export` qua; sau: lint qua, test vẫn qua. Rà soát: chỗ hẹp nhất test dùng là 328 dp, điều test kiểm không đổi.
  - ADR-0032/L5: `ExportRoute`, `ExportScreen` nhận thêm tham số `mrec` (mặc định `AdSlot(EXPORT_OPTIONS_MREC)`); `ExportScreen` nhận `adRequired`, `scrollState`, để test truyền quảng cáo giả như mẫu của `CLAUDE.md`.
  - Chi tiết plan để mở: ô ảnh của thẻ tóm tắt rộng theo tỷ lệ dự án (54 × 96 với 9:16), khớp `design/context`; `WatermarkPainter` tạo bằng `remember` trong màn; `onExtrasGranted` khi chưa nhớ tùy chọn nào chỉ mở khóa, không ghi sự kiện (rà soát: không có đường nào tới trường hợp này).
  - Không có file ngoài mục 3.2; không sửa `:core:ads`. Test cũ viết lại đúng mục 3.5: `notBuiltControls_callComingSoon` bỏ `EXPORT` (11 thành 10), phần bỏ ra thành `export_callsOnExport`.
- **Việc còn lại:** không có. "Export MP4" báo "Coming soon" tới T-045; tới khi có T-020, màn Xuất không có nét vừa vẽ.
- **Cần người xem:** 6 ảnh chuẩn mới và 2 ảnh so thiết kế (3,0%); bản dịch tiếng Việt; dòng kiểm tay của mục 4 trên máy thật (log `VGL.Export` có `Extras unlocked: png_sequence, ad watched: true`); phần `fullScreenAdShowing` và `!unlocked` của `rememberExportUnlock` chưa có test tự động (ngoại lệ của plan); 12 ghi chú của rà soát, nhất là ghi chú 1 (sự kiện có thể ghi thừa hay thiếu vì cờ quảng cáo toàn màn hình là cờ chung), 2 (Back hai lần sau "Watch ad"), 6 (`hold` ngoài 1 tới 4), 11 (hộp thoại mời xem quảng cáo lẫn hai ngôn ngữ); hai đề xuất về dự án mẫu ở mục 6.
