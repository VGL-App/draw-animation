---
ticket: T-050
title: Màn Bài học: thư viện, lọc nhóm, đang tải, lỗi
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 8                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 26.5M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order: 3 # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at: 2026-12-04
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-050: MÀN BÀI HỌC: THƯ VIỆN, LỌC NHÓM, ĐANG TẢI, LỖI

## 1. Tóm tắt

Tạo module `:feature:lessons` với màn Bài học: danh sách bài theo nhóm, hàng nút lọc, trạng thái đang tải và lỗi. Dữ liệu lấy từ `:core:lessons` (T-048). Mục "Lessons" của thanh điều hướng và nút "Try a free lesson" mở màn này. Chạm thẻ bài báo "Coming soon" tới khi có T-052. Bố cục, trạng thái và điều hướng đã chạy thử (mục 4.1).

**Khi chưa có nội dung bài (T-049).** Máy chủ chưa có danh sách bài, nên màn hiện trạng thái lỗi "Lessons didn't load" với nút "Try again". Test chỉ dùng dữ liệu giả, task không cần file nào trên R2.

**Cờ.** `feature_lessons_enabled` tắt trên production và cả trên staging (T-054 mới bật). Sau task này người dùng và bản staging chưa thấy gì mới, trừ khi bật khóa trên Firebase staging.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/lessons/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-1 | Mở từ thanh điều hướng, mục "Lessons" đang chọn; nút lọc, nhóm, thẻ, "Done", thanh tiến độ; nút quay lại về Danh sách dự án | Làm đủ. Làm lại một bài đã xong thì thẻ vẫn chỉ có "Done", vì tiêu chí của thanh tiến độ là "đã mở, chưa hoàn thành" |
| KB-1 | 360 × 640 thấy ít nhất một hàng thẻ; xoay máy, rời app rồi quay lại giữ nút lọc và vị trí cuộn, không tải lại | Làm đủ, thêm xoay ngang, chia đôi màn hình và cỡ chữ gấp đôi |
| KB-2 | Đang tải, lỗi, "Try again", lần sau dùng bản trên máy | Làm đủ. Giới hạn 15 giây là của `HttpAssetDownloader`, plan không thêm giới hạn riêng |
| KB-5 | Máy gập mở ra có 3 cột | Làm phần lưới bài học. Màn Hoàn thành là T-053 |
| KB-8 | "Try a free lesson" mở màn Bài học | Vỏ app truyền hành động thật thay cho `null` |
| KB-10 | Cờ tắt thì không có lối vào; đang ở màn Bài học thì dùng tiếp tới khi rời màn; bật lại thì tiến độ còn | Một hàm duy nhất mở màn này và kiểm cờ ngay trước khi mở. Màn chỉ đọc kho tiến độ, không xóa gì |
| KB-10 | Cờ màn vẽ tắt thì chạm thẻ báo "Coming soon" | Bản này chạm thẻ luôn báo "Coming soon". T-052 làm phần kiểm cờ |

Thiết kế tham chiếu: `features/lessons/design/README.md`; ảnh `LessonsScreen_list`, `LessonsScreen_loading`, `LessonsScreen_error`, mỗi ảnh có bản sáng và tối.

ADR liên quan: ADR-0001, ADR-0003, ADR-0015, ADR-0019, ADR-0020, ADR-0024

## 3. Giải pháp

### 3.1. Cách làm

**Module.** `:feature:lessons`, gói `com.vgl.draw.animation.feature.lessons`. `build.gradle.kts` như `:feature:sample`, chỉ thêm phụ thuộc `implementation(project(":core:lessons"))`.

**Dữ liệu.** `LessonsRepository`, lớp cài đặt `internal` nhận `LessonContent` và `LessonProgressStore` (đều đã có trong Hilt):

- `library(): Flow<LessonLibraryState>` và `progress: Flow<LessonProgress>`: chuyển thẳng từ `:core:lessons`.
- `thumbnail(version, entry): ImageBitmap?`: `LessonContent.thumbnail`, rồi đọc bằng `BitmapFactory.decodeFile` trên `Dispatchers.IO`. Đọc kích thước trước, `inSampleSize = max(1, bề rộng ảnh / 512)`. Không tải được hay tệp hỏng thì `null`.

**Trạng thái** `LessonsUiState`:

- `Starting`: đang đọc bản trên máy, màn chỉ có tiêu đề. Nhờ vậy lần mở sau không nháy khung xương.
- `Loading`, `Error`.
- `Ready(filters, selectedGroup: String?, sections)`. `selectedGroup` là `null` khi chọn "All". `sections` chỉ gồm các nhóm đang hiện. Mỗi nhóm có mã, tên, số bài đã xong, tổng số bài và các thẻ. Thẻ có mã bài, khóa ảnh `<phiên bản>/<mã bài>`, tên nhóm, số trong nhóm, tên bài, số phút, số khung, `done`, `progress: Float?`.

**`LessonsViewModel(savedState, repository, logger)`.** Không có sự kiện phân tích (spec câu 13).

```kotlin
// Started once and never stopped: coming back to the screen does not load the list again.
private val library: StateFlow<LessonLibraryState?> = attempt
    .flatMapLatest { n -> repository.library().onStart { if (n > 0) emit(LessonLibraryState.Loading) } }
    .stateIn(viewModelScope, SharingStarted.Eagerly, null)
```

- `uiState` ghép `library`, `repository.progress` và nhóm đang chọn. Nhóm nằm ở `savedState["group"]`, đọc bằng `getStateFlow`. Nhóm không còn trong danh sách mới thì coi như "All".
- `onRetry()` tăng `attempt`, chỉ khi `library` đang là `Unavailable`. Chạm nhanh hai lần chỉ tải một lần.
- `onThumbnailNeeded(card)`: mỗi ảnh tải một lần và giữ trong `thumbnails`. Ảnh lỗi được thử lại khi thẻ hiện lần sau.
- Log thẻ `Lessons`: mỗi lần `library` đổi trạng thái, và lần thử lại.

**`LessonsScreen`, không trạng thái.** `BoxWithConstraints`, nền `background`, rồi một cột:

- **Tiêu đề** `headlineSmall`: lề trái 20 dp, trên 16, dưới 6.
- **Hàng nút lọc** cuộn ngang, lề 16, cách nhau 8. Nút là vùng chạm cao 48 dp chứa hình cao ít nhất 28 dp, bo 8, đệm ngang 12, dùng `selectable`. Không dùng `FilterChip` mà README của thiết kế gợi ý, vì nó không cho chiều cao 28 dp và đệm như thiết kế. Hàng này có ở `Loading` và `Ready`. Ở `Loading` có "All" và bốn nhóm của thiết kế, không bấm được (câu hỏi 1).
- **Chiều cao dưới 360 dp** (xoay ngang, chia đôi màn hình): tiêu đề và nút lọc chung một hàng, không đệm dọc; trạng thái lỗi bỏ icon.
- **Lưới** `LazyVerticalGrid`: 3 cột khi bề rộng từ 504 dp, còn lại 2 cột. 504 dp là bề rộng còn lại sau thanh bên 96 dp ở cửa sổ 600 dp, nơi danh sách dự án chuyển sang 3 cột. Lề ngang 16, trên 6, dưới 16, khoảng cách 12. Tiêu đề nhóm chiếm cả hàng. Không dùng `isWideWindow` vì nó thuộc `:feature:projects`.
- **Thẻ:** số đo theo `design/context/LessonsScreen_list_light.md`. Tên bài tối đa 2 dòng, các dòng khác tự xuống dòng. Thanh tiến độ là `ProgressBar` nằm trong khung cao 4 dp. Nền ảnh là `AppTheme.colors.canvas`, ảnh dùng `ContentScale.Crop`.
- **Khung xương:** đứng yên, không nhấp nháy; hai nhóm, mỗi nhóm hai thẻ.
- **Lỗi:** căn giữa và cuộn được, dùng `PrimaryButton`.
- Chạm nút lọc gọi `gridState.requestScrollToItem(0)`, để nhóm mới hiện từ đầu.
- `LazyGridState` và vị trí cuộn của hàng nút lọc nhớ ở đầu `LessonsScreen`, ngoài mọi nhánh bố cục và trạng thái. Nhớ trong nhánh thì xoay máy làm mất vị trí.
- `testTag`: `lessons_screen`, `lessons_filters`, `lessons_filter_all`, `lessons_filter_group_<mã nhóm>`, `lessons_grid`, `lesson_card_<mã bài>`, `lesson_progress_<mã bài>`, `lessons_skeleton`, `lessons_error`, `lessons_retry`.

**Chỗ cho T-051.** Lưới là phần cuối của cột, nên T-051 bọc riêng nó bằng `BottomAdBarScaffold` và chèn ô quảng cáo vào từng nhóm thẻ. Plan này không khai quảng cáo nào.

**Vỏ app.** `LessonsDestination` (`data object`), `lessonsScreen(onLessonClick: (String) -> Unit)`. Trong `AppNavHost`:

```kotlin
// Read when called: the NavHost keeps one graph when the flag changes.
val currentLessonsEnabled by rememberUpdatedState(lessonsEnabled)
// Every way to the Lessons screen: only from the list, so two quick taps open it once, and never with the flag off.
val openLessons: () -> Unit = {
    if (currentLessonsEnabled && navController.currentDestination?.hasRoute<ProjectsDestination>() == true) {
        navController.navigate(LessonsDestination)
    }
}
```

- `onSelectTab`: `Lessons` gọi `openLessons()`; `Projects` gọi `popBackStack(LessonsDestination, inclusive = true)`.
- `ProjectsCallbacks` thêm `onOpenLessons`. Đích mặc định `projects` của `AppScreens` truyền nó thay cho `null`; test JVM không kiểm được dòng này nên lời giao rà soát PR nêu đích danh nó.
- `AppScreens.lessons`. Vỏ app truyền `onLessonClick = { showComingSoon() }`.
- Mục đang chọn của thanh đáy và thanh bên suy từ đích hiện tại.
- `showsNavigationBar`: thanh luôn có ở màn Bài học, kể cả khi cờ vừa tắt, để người dùng còn đường ra. Ở danh sách dự án thì như cũ.
- Sửa KDoc và chú thích còn nói chưa có màn Bài học.

**Khi T-042, T-019, T-058 đã merge hay chưa.** Plan chỉ thêm dòng, không dựa vào ba task này. T-019 (`:feature:editor`) và T-058 (`:feature:onboarding`) không sửa file nào của plan.

| File | T-042 đã merge | T-042 chưa merge |
| --- | --- | --- |
| `AppNavHost.kt` | Giữ đích và callback của màn Xuất, thêm phần Bài học bên cạnh | Chỉ thêm phần Bài học |
| `AppNavHostTest.kt` | Giữ đích giả và test của màn Xuất | Chỉ thêm đích giả Bài học |
| `app/build.gradle.kts` | Giữ dòng `:feature:export` | Chỉ thêm dòng `:feature:lessons` |

**Icon.** `Icons.Rounded.Check` và `Icons.Rounded.Refresh` có sẵn. Mây bị gạch là vector mới `ic_lessons_cloud_off.xml`: 48 dp, `viewportWidth`/`viewportHeight` 960, `<group android:translateY="960">`, `fillColor` `@android:color/white`. `pathData` từ Material Symbols Rounded (Apache 2.0, tải 2026-12-04), dán sẵn vì phiên không gọi máy chủ ngoài:

`M248-171q-88 0-148-59T40-377q0-80 50.5-134T217-577q2-14 6.5-31.5T236-640L91-785q-9-9-9-21t9-21q9-9 21-9t21 9l707 707q9 9 9 21t-9 21q-9 9-21.5 9T797-78l-94-93H248Zm0-60h397L285-591q-11 15-14.5 34t-3.5 37h-19q-62 0-105 39.5t-43 101q0 61.5 43 105T248-231Zm216-181Zm390 210-47-47q25-17 39-38t14-50q0-43-31-73.5T755-441h-67v-81q0-88-61-147.5T478.47-729q-28.47 0-60.97 9T358-691l-42-42q36-29 77.5-42.5T478-789q111 0 190.5 79T748-520v21q72-1 122 45t50 117q0 35-16.5 73.5T854-202ZM583-470Z`

**Chữ** (tiếng Anh, tiếng Việt; tên chuỗi có tiền tố `lessons_`): "Lessons" ("Bài học"), "All" ("Tất cả"), "%1$d of %2$d" ("%1$d/%2$d"), "Done" ("Đã xong"), "Lessons didn't load" (nháy thẳng như bảng chữ; "Chưa tải được bài học"), "The lesson server is not responding. Your projects still work." ("Máy chủ bài học không phản hồi. Các dự án của bạn vẫn dùng được."), "Try again" ("Thử lại"). Dòng thời lượng là `plurals` theo số khung: "%2$d min · %1$d frame", "%2$d min · %1$d frames" ("%2$d phút · %1$d khung"). `translatable="false"`: "%1$s · %2$d", và "Basics", "Motion", "Characters", "Effects" lúc đang tải.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `settings.gradle.kts` | Thêm `include(":feature:lessons")` |
| Sửa | `app/build.gradle.kts` | Thêm `implementation(project(":feature:lessons"))` |
| Tạo | `feature/lessons/build.gradle.kts` | Như mục 3.1 |
| Tạo | `feature/lessons/consumer-rules.pro` | Chép từ `:feature:sample` |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/data/LessonsRepository.kt` | Interface |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/data/DefaultLessonsRepository.kt` | Lớp cài đặt |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/di/LessonsScreenModule.kt` | Hilt module (`:core:lessons` đã có `LessonsModule`) |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsUiState.kt` | Trạng thái |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsViewModel.kt` | Mục 3.1 |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsScreen.kt` | `LessonsRoute`, `LessonsScreen`, nút lọc, lỗi, `LessonsTestTags` |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsGrid.kt` | Lưới, thẻ, khung xương |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/navigation/LessonsNavigation.kt` | `LessonsDestination`, `lessonsScreen` |
| Tạo | `feature/lessons/src/main/res/values/strings.xml` | Chữ tiếng Anh |
| Tạo | `feature/lessons/src/main/res/values-vi/strings.xml` | Chữ tiếng Việt |
| Tạo | `feature/lessons/src/main/res/drawable/ic_lessons_cloud_off.xml` | Vector (mục 3.1) |
| Tạo | `feature/lessons/src/test/resources/robolectric.properties` | Chép từ `:feature:sample` |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/MainDispatcherRule.kt` | Chép từ `:feature:sample` |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/Fakes.kt` | Kho giả, danh sách 18 bài ở 4 nhóm |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsViewModelTest.kt` | Unit test |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/DefaultLessonsRepositoryTest.kt` | Đọc ảnh nhỏ |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsScreenTest.kt` | Test bố cục |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsRouteTest.kt` | Route với ViewModel thật và kho giả |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsScreenScreenshotTest.kt` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_list_light.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_list_dark.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_loading_light.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_loading_dark.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_error_light.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_error_dark.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_list_small.png` | Ảnh chuẩn, khung 360 × 640 |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_list_landscape.png` | Ảnh chuẩn, khung 640 × 360 |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_list_light_unfolded.png` | Ảnh chuẩn, khung 673 × 841 (spec câu 16) |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavHost.kt` | Mục 3.1, Vỏ app |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavigationBar.kt` | `showsNavigationBar`, `isLessonsRoute` |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavHostTest.kt` | Đích giả Bài học, test mới, viết lại một test (mục 3.5) |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavHostFoldTest.kt` | Đích giả Bài học, viết lại một test (mục 3.5) |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavigationBarTest.kt` | Thêm dòng cho màn Bài học |
| Tạo | `docs/features/lessons/design/review/LessonsScreen_list_light_compare.png` | Do `scripts/design-compare.sh lessons` sinh |
| Tạo | `docs/features/lessons/design/review/LessonsScreen_list_dark_compare.png` | Do `scripts/design-compare.sh lessons` sinh |
| Tạo | `docs/features/lessons/design/review/LessonsScreen_loading_light_compare.png` | Do `scripts/design-compare.sh lessons` sinh |
| Tạo | `docs/features/lessons/design/review/LessonsScreen_loading_dark_compare.png` | Do `scripts/design-compare.sh lessons` sinh |
| Tạo | `docs/features/lessons/design/review/LessonsScreen_error_light_compare.png` | Do `scripts/design-compare.sh lessons` sinh |
| Tạo | `docs/features/lessons/design/review/LessonsScreen_error_dark_compare.png` | Do `scripts/design-compare.sh lessons` sinh |
| Tạo | `docs/features/lessons/design/review/summary.md` | Do `scripts/design-compare.sh lessons` sinh |

Nơi khác đọc file mà plan sửa, đều không bị ảnh hưởng:

- `settings.gradle.kts` (thêm một dòng `include`): `app/src/test/kotlin/com/vgl/draw/animation/network/NetworkDialogLanguageTest.kt`, `core/ads/src/test/kotlin/com/vgl/draw/animation/core/ads/AdsTestThemeMatchTest.kt`, `core/designsystem/src/test/kotlin/com/vgl/draw/animation/core/designsystem/BrandTaglineLanguageTest.kt`, `feature/loading/src/test/kotlin/com/vgl/draw/animation/feature/loading/LoadingScreenLanguageTest.kt` chỉ tìm thư mục gốc của repo; `.github/workflows/pr-check.yml` dùng tên file trong bộ lọc đường dẫn; `scripts/ads-plan.py` đọc tên dự án; `scripts/tests/run.sh` kiểm mọi module nằm dưới `UI_PATHS`, đã có `feature/`.
- `app/build.gradle.kts` (thêm một dòng `implementation`): `app/src/test/kotlin/com/vgl/draw/animation/ProductionPropertiesTest.kt`, `scripts/setup-check.sh`, `scripts/release.sh` (không chạm), `scripts/ui-test-verdict.sh`, `scripts/tests/run.sh` đọc phần khác của file.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: `feature_lessons_enabled` (`FeatureFlag.LESSONS`), đã có. Không có trong `StagingFeatureFlagsModule`; T-054 thêm
- Quảng cáo: Không chạm (`lessons_grid`, `lessons_bottom` thuộc T-051)
- Sự kiện phân tích: Không chạm
- File R2: Không chạm. Màn đọc đường dẫn đã khai ở T-048, không cần file nào có sẵn
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py`: "Cần xem trước" 0 test, "Nên xem" 6 test. Bốn test `AppNavHostTest.recreate_*` đi qua `fakeScreens` và giữ nguyên câu khẳng định; `ScreenNameTest` và `NetworkDialogControllerTest` chỉ nhắc `AppNavHost` trong chú thích. Đã chạy cả gói `navigation` trên bản thử: chỉ hai test ở hai dòng đầu bảng đỏ.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm "Lessons" trên thanh đáy báo "Coming soon" | Mở màn Bài học | `AppNavHostTest.lessonsTab_showsComingSoon` | Viết lại thành `lessonsTab_opensLessons_backReturnsToProjects`: màn Bài học hiện, "Lessons" đang chọn, "Projects" không chọn; Back về danh sách, activity chưa đóng |
| Chạm "Lessons" trên thanh bên báo "Coming soon" | Mở màn Bài học | `AppNavHostFoldTest.railLessonsTab_showsComingSoon` | Viết lại thành `railLessonsTab_opensLessons_foldKeepsIt`: màn Bài học nằm cạnh thanh bên (mép trái 96 dp); gập lại vẫn ở màn đó với thanh đáy; Back về danh sách |
| "Try a free lesson" báo "Coming soon" (vỏ app truyền `null`) | Mở màn Bài học | Không có test vỏ app. Test của `:feature:projects` truyền `null` trực tiếp, hành vi của `ProjectsRoute` không đổi | Giữ |
| Thanh điều hướng chỉ có ở danh sách dự án | Có thêm ở màn Bài học | `AppNavigationBarTest.showsNavigationBar_onlyWhenLessonsEnabledOnTopLevelRoute` | Giữ mọi dòng, thêm hai dòng: màn Bài học với cờ bật và cờ tắt đều có thanh |

## 4. Kiểm thử

Test đo kích thước dùng `GraphicsMode.NATIVE`. Vị trí lấy từ `positionInRoot` và `size`, không dùng `boundsInRoot` (bị cắt theo vùng cuộn). Cỡ vùng của màn dưới đây đã trừ thanh trạng thái, thanh điều hướng và thanh hệ thống. Test có `mainClock.autoAdvance = false` gọi `waitForIdle()` quanh mỗi `advanceTimeByFrame()`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-1: mở từ thanh điều hướng, Back | Test vỏ app | `AppNavHostTest.lessonsTab_opensLessons_backReturnsToProjects`; `projectsTab_onLessons_returnsToProjects` (sau đó Back đóng app); `openLessons_twiceFast_oneEntry`; `recreate_keepsLessonsScreen`; `AppNavHostFoldTest.railLessonsTab_opensLessons_foldKeepsIt` |
| KB-1: 18 bài, đúng thứ tự, mỗi bài một lần | Unit test | `LessonsViewModelTest.ready_listsEveryLessonInOrder`: kho giả trả 18 bài đảo thứ tự nhóm |
| KB-1: thẻ, "Done", thanh tiến độ, số đếm | Unit test, Compose UI test | `LessonsViewModelTest.progress_doneAndHalfway`: bài xong, bài ở bước 3 của 6 đầy 0,5, bài chưa mở, bài làm lại sau khi xong (chỉ "Done"); số đếm nhóm đổi khi tiến độ đổi. `LessonsScreenTest.card_showsTexts`: "Basics · 1", "Bouncing ball", "5 min · 12 frames", "1 of 5"; "Done" và thanh tiến độ chỉ ở thẻ có chúng; `oneFrame_singular` |
| KB-1: lọc | Unit test, Compose UI test | `LessonsViewModelTest.group_filtersThenAll`; `savedGroupGone_showsAll` (đối chứng: nhóm còn thì chỉ hiện nhóm đó). `LessonsRouteTest.filterAfterScroll_startsAtTop`: cuộn tới mục 14, chọn "Effects", thẻ đầu của nhóm ở ngay dưới tiêu đề nhóm; rồi chọn "All", tiêu đề "Basics" ở đầu lưới (thiếu `requestScrollToItem(0)` thì lưới rơi xuống nhóm "Effects") |
| KB-1: vùng chạm, 360 × 640 | Compose UI test | `LessonsScreenTest.small_oneRowVisible`, vùng 360 × 488: mỗi nút lọc cao 48 dp, hai thẻ đầu thấy trọn, cuộn tới được thẻ cuối và nút "Effects" |
| Xoay ngang, chia đôi, cỡ chữ gấp đôi | Compose UI test | `LessonsScreenTest.low_titleAndFiltersShareRow`, vùng 640 × 232 và 360 × 216: lưới bắt đầu ở 48 dp, cuộn tới được thẻ cuối. Đối chứng: vùng 360 × 488 bắt đầu ở 102 dp. `cardTexts_notCut`, vùng 360 × 488, bài "Squash and stretch": đọc `TextLayoutResult` của từng chữ trong thẻ, không dòng nào `isLineEllipsized`, chiều cao đoạn chữ không vượt node. Chạy ở cỡ chữ 1 cho mọi chữ, ở cỡ chữ 2 cho mọi chữ trừ tên bài (tên tối đa 2 dòng, có thể có dấu ba chấm) |
| KB-5: 3 cột khi mở máy gập | Compose UI test | `LessonsScreenTest.columns_followWidth`: vùng 577 dp và 504 dp có 3 thẻ hàng đầu, vùng 411 dp có 2 |
| KB-1: xoay máy, rời app | Compose UI test | `LessonsRouteTest.recreate_keepsGroupAndScroll`: `NavHost` và ViewModel thật; `ActivityScenario.recreate()` giữ nhóm và vị trí cuộn, kho giả chỉ bị thu một lần; đưa activity về `CREATED` rồi `RESUMED` cũng vậy |
| KB-1: hệ thống dừng app | Unit test, Compose UI test | `LessonsViewModelTest.newViewModel_sameSavedState_keepsGroup`. `LessonsScreenTest.restored_afterLoading_keepsScroll`: `StateRestorationTester`, đi qua `Starting` và `Loading` rồi mới `Ready` |
| KB-2: đang tải | Unit test, Compose UI test | `LessonsViewModelTest.loading_thenReady`. `LessonsScreenTest.loading_nothingToTap`: có khung xương và năm nút lọc; nút lọc không bấm được (đối chứng: ở `Ready` thì bấm được) |
| KB-2: lỗi, thử lại | Unit test, Compose UI test | `LessonsViewModelTest.eachFailure_isError` (bốn giá trị của `LessonLoadFailure`); `retry_showsLoadingThenList`; `retryTwice_loadsOnce` (kho giả treo ở lần tải lại, không báo lỗi ngay); `retry_whileReady_doesNothing` (đối chứng: ở `Error` thì tải lại). `LessonsScreenTest.error_retryFullyVisible`: vùng 360 × 488 và 640 × 232, nút thấy trọn |
| KB-2: lần sau không hiện đang tải, cập nhật ở nền | Unit test | `LessonsViewModelTest.cachedList_neverLoading`: chuỗi trạng thái là `Starting`, `Ready` (đối chứng: kho phát `Loading` thì chuỗi có `Loading`); `newerList_replacesList`. Phần đọc bản trên máy đã có `DefaultLessonContentTest.library_savedVersion_emitsReadyWithoutLoading` |
| Ảnh nhỏ | Unit test, Robolectric | `LessonsViewModelTest.thumbnail_loadsOnce`, `thumbnail_failureTriedAgain`. `DefaultLessonsRepositoryTest.thumbnail_readsAndShrinks`: ảnh WebP rộng 2000 px đọc ra 667 px (PNG và JPEG ra 666); tệp hỏng và không tải được ra `null` |
| KB-8: "Try a free lesson" | Test vỏ app | `AppNavHostTest.openLessons_twiceFast_oneEntry` gọi đúng `ProjectsCallbacks.onOpenLessons` |
| KB-10: cờ tắt | Test vỏ app, đã có | `AppNavHostTest.openLessons_flagOff_staysOnProjects`: bật rồi tắt cờ, gọi mở thì ở lại danh sách; bật lại thì mở được. `lessonsFlagTurnsOff_onLessons_staysWithBar`: ở lại màn, về danh sách thì mất thanh. Nút của màn trống: `ProjectsViewModelTest.lessonsFlagOff_hidesLessonButton` |
| Chạm thẻ bài | Test vỏ app, Compose UI test | `AppNavHostTest.lessonClick_showsComingSoon`; `LessonsScreenTest.cardClick_reportsLesson` |
| Đúng thiết kế | Screenshot test | Sáu ảnh cùng tên ảnh thiết kế, khung `en-w411dp-h891dp-xxhdpi`, chừa 28 dp phía trên. Dữ liệu cho ra đúng chữ trên ảnh: hai nhóm hai thẻ, "1 of 5", "0 of 4", thanh tiến độ 0,6. `scripts/design-compare.sh lessons` |
| Ảnh thiết kế của ticket khác (T-052): `LessonsScreen_opening_light`, `LessonsScreen_opening_dark`, `LessonsScreen_open-failed_light`, `LessonsScreen_open-failed_dark` | Screenshot test | T-052 vẽ |
| Ảnh thiết kế của ticket khác (T-053): `LessonDoneScreen_default_light`, `LessonDoneScreen_default_dark`, `LessonDoneScreen_last-lesson_light`, `LessonDoneScreen_last-lesson_dark` | Screenshot test | T-053 vẽ |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `LessonsScreen_list_small.png`, 18 bài |
| Xoay ngang, máy gập | Screenshot test khung `w640dp-h360dp-land-xxhdpi` và `w673dp-h841dp-xxhdpi` | `LessonsScreen_list_landscape.png`; `LessonsScreen_list_light_unfolded.png`, chừa 96 dp bên trái cho thanh bên |
| Màn lỗi trên máy thật | Kiểm tra thủ công (máy thật: Remote Config) | Tùy chọn, trước T-054: bật `feature_lessons_enabled` trên Firebase staging, mở tab "Lessons", thấy màn lỗi và thanh điều hướng vẫn dùng được |

Không thêm kịch bản emulator: cờ tắt trên bản staging nên emulator không vào được màn này. T-054 thêm khi bật cờ.

**Ngoại lệ viết test trước:** chuỗi, icon, file build, `consumer-rules.pro`, `robolectric.properties` (tài nguyên, cấu hình); ảnh chuẩn (ghi khi màn đã vẽ).

### 4.1. Chạy thử

E dưới 2 nên không bắt buộc. Đã chạy phần rủi ro vì nó quyết định bố cục và vì plan thêm module.

- **Đã chạy thử:** bản thử của cả module và phần nối vỏ app, trong worktree từ `a0be238`, 2026-12-04, không commit. Không chạy `scripts/check.sh`.
- **Lệnh:** `./gradlew :feature:lessons:recordRoborazziDebug :feature:lessons:testDebugUnitTest --rerun`; `./gradlew :app:testStagingDebugUnitTest --tests '*navigation*'`; `./gradlew :feature:lessons:lintDebug checkModuleDependencies`; `./gradlew :app:assembleStagingRelease`.
- **Bố cục, số đo thật (dp):**

| Vùng của màn | Cửa sổ | Cột | Thẻ | Lưới bắt đầu | Hàng thẻ đầu thấy được |
| --- | --- | --- | --- | --- | --- |
| 411 × 783 | điện thoại | 2 | 183 × 183 | 102 | trọn |
| 360 × 488 | 360 × 640 | 2 | 158 × 169 | 102 | trọn, và 148 của hàng hai |
| 577 × 793 | máy gập mở ra | 3 | 173 × 178 | 102 | trọn |
| 640 × 232 | 640 × 360 xoay ngang | 3 | 194 × 190 | 48 | 138, cuộn được |
| 891 × 283 | 891 × 411 xoay ngang | 3 | 278 × 236 | 48 | 189, cuộn được |
| 360 × 216 | chia đôi màn hình | 2 | 158 × 169 | 48 | 122, cuộn được |

- Thẻ đang làm dở cao hơn 10 dp vì có thanh tiến độ, đúng thiết kế. Vị trí nút lọc và thẻ đầu khớp `design/context/` trong 1 dp.
- **Lỗi thấy khi thử, đã sửa và ghi vào mục 3.1:** xoay ngang, nút "Try again" chỉ thấy 32 trên 52 dp (giờ bỏ icon, thấy trọn); máy gập, tiêu đề lệch lề với lưới.
- **Trạng thái:** `recreate()` giữ vị trí cuộn và không tải lại; khôi phục qua `Starting` và `Loading` vẫn về đúng chỗ; đổi nút lọc thì lưới về đầu.
- **Điều hướng:** trước khi sửa test, đúng hai test có sẵn đỏ (mục 3.5). Sau khi sửa, 57 test `navigation` qua, gồm các test vỏ app của mục 4.
- **Bản release:** `BUILD SUCCESSFUL in 3m 41s`, gồm R8; không cần luật R8 riêng.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | Module mới và vỏ app |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế đã duyệt; thiếu bố cục xoay ngang và tên nhóm lúc đang tải |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM; chưa xem được với nội dung thật |
| D. Ảnh hưởng chéo | 2 | Sửa `AppNavHost.kt` mà T-042 cũng sửa |
| E. Độ mới của kỹ thuật | 1 | Theo mẫu có sẵn; chuyển qua lại giữa hai mục của thanh điều hướng là biến thể nhỏ, đã chạy thử |
| **Tổng** | 8 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `AppNavHost.kt`, `AppNavigationBar.kt` và test của chúng, `settings.gradle.kts`, `app/build.gradle.kts`.
- Task khác có thể xung đột: T-042 (bảng cuối phần Vỏ app, mục 3.1).
- **T-051:** xoay ngang 640 × 360, lưới chỉ còn 184 dp chiều cao. Thanh quảng cáo đáy phải tính tới điều này.
- **T-052:** `openProject` của vỏ app gỡ màn Bài học khỏi back stack (`popUpTo<ProjectsDestination>`). Mở bài học cần đường riêng để Back về màn Bài học.
- Đề xuất thứ tự chạy: thứ tự nào cũng được. Không chạy cùng lúc với T-042.

## 7. Điều kiện dừng riêng

Không có.

## 8. Câu hỏi cho người duyệt

**Cần người quyết:**

1. **Tên nhóm lúc đang tải.** Thiết kế trạng thái đang tải có sẵn "Basics", "Motion", "Characters", "Effects", nhưng spec mục 4 nói tên nhóm tải từ máy chủ, không phải chữ cố định của app. Đề xuất: theo thiết kế, ghi sẵn bốn tên này trong app và chỉ dùng lúc đang tải; tải xong thì dùng tên từ máy chủ. Phương án khác: lúc đang tải chỉ hiện "All", lệch thiết kế.

**Lựa chọn của AI, chỉ để biết:**

2. Cờ bài học tắt khi người dùng đang ở màn này thì thanh điều hướng vẫn còn tới khi họ rời màn.
3. Rời màn Bài học bằng Back hay tab "Projects" thì lần sau mở lại từ đầu với "All". Xoay máy hay rời app thì giữ.
4. Điện thoại xoay ngang cũng có 3 cột, và tiêu đề nằm cùng hàng với nút lọc.
5. Khung xương đứng yên, không nhấp nháy.
6. Bản tiếng Việt do AI dịch. Tên nhóm và tên bài luôn là tiếng Anh (spec câu 5).

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật
- **Ghi chú:** Duyệt cả đợt 20261204-01 ngày 2026-12-04, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261204-01: plan T-058, T-019, T-050, T-042 và danh sách RUN-20261204-01, bắt đầu phiên khi merge; xác nhận spec onboarding; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #69. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). -->

### RUN-20261204-01, phiên bản plan 1

- **Kết quả:** đã merge (commit 4edfc71 trên nhánh chính, 2026-12-04 10:37 UTC).
- **Nhánh, PR:** `claude/T-050-man-bai-hoc`, PR #75.
- **Đã làm:** 44 file của mục 3.2: module `:feature:lessons` (kho, ViewModel, màn với nút lọc, lưới, khung xương, trạng thái lỗi), chữ `values` và `values-vi`, vỏ app (`AppNavHost`, `AppNavigationBar`: mục "Lessons" và nút "Try a free lesson" mở màn, chạm thẻ báo "Coming soon"), 9 ảnh chuẩn, `design/review/`. Phiên con làm bước 3 đến 5 trong worktree.
- **Test viết trước:** commit cf37aad: `LessonsViewModelTest` 14, `DefaultLessonsRepositoryTest` 3, `LessonsScreenTest` 11, `LessonsRouteTest` 2, screenshot 9; `:app`: `AppNavHostTest` 8, `AppNavHostFoldTest` 1, `AppNavigationBarTest` thêm hai dòng. Trên khung rỗng 40 test đỏ, tất cả vì câu khẳng định (39 `AssertionError`, 1 `TurbineAssertionError`); 9 screenshot test qua vì chưa có ảnh chuẩn (ngoại lệ của mục 4). Phiên chính chạy lại `:feature:lessons:testDebugUnitTest :app:testStagingDebugUnitTest` trên cf37aad trong worktree riêng: 270 test, 40 đỏ, cùng danh sách. Test JVM mọi module trên khung rỗng: chỉ đỏ các test mới. 0 test viết chặt thêm. Đối chứng sau code: bỏ `gridState.requestScrollToItem(0)` thì `LessonsRouteTest.filterAfterScroll_startsAtTop` đỏ.
- **Rà soát độc lập:** vòng đầu 0 chặn, 1 nên sửa, 9 ghi chú. Điểm nên sửa (chưa test nào giữ dòng gỡ cờ `retryPending`; chỉ đòi thêm test cho hành vi đã đúng): thêm `LessonsViewModelTest.retry_failsAgain_canRetryAgain` (commit 59f1202, file của mục 3.2). Đột biến: bỏ `.onEach { retryPending = false }` thì test đỏ với `expected:<3> but was:<2>`; trả lại thì 15 test của lớp qua. Vòng rà soát lại phần sửa: 0 chặn, 0 nên sửa, 2 ghi chú.
- **Kết quả CI:** `scripts/check.sh` trên 59f1202: QUA, 3466 test JVM, 0 lỗi, 174 ảnh; `./gradlew :app:assembleStagingRelease` qua (trên f07187b, commit sau chỉ thêm test). `pr-check` của 59f1202 xanh ở vòng đầu (lần chạy 47314110088). `main-guard` của commit merge: ghi ở báo cáo phiên.
- **Lệch so với plan:**
  - Bước 4 (chi tiết test), test thêm ngoài mục 4: `LessonsScreenTest.starting_onlyTitle`, `DefaultLessonsRepositoryTest.thumbnail_brokenOrMissing_isNull` (tách từ `thumbnail_readsAndShrinks`, đủ 667/666/666 và ba trường hợp `null`), `libraryAndProgress_comeFromCore`, `AppNavHostTest.lessonsTab_onLessons_staysOnLessons`. Rà soát: mọi câu của mục 4 còn đủ, không nới.
  - Bước 4 (chi tiết test), thay đổi ở file test sau commit test (trong f2d03a9): `newViewModel_sameSavedState_keepsGroup`, câu đối chứng "chưa lưu gì" đọc giá trị đã lưu thay cho tập khóa (trước: `expected:<[]> but was:<[group]>`, vì `getStateFlow` tự ghi khóa `group` với giá trị null; sau: qua); `low_titleAndFiltersShareRow` thêm `scrollGridToEnd()` trước khi đo mép dưới thẻ cuối (trước: `640 x 232: expected 216.0 dp, was 238.0 dp`, vì thẻ cao 190 dp hơn lưới 184 dp; sau: qua). Câu khẳng định chính của cả hai giữ nguyên; rà soát xếp là chi tiết.
  - Bước 4 (chi tiết test): cả 9 ảnh chụp bằng `runComposeUiTest` với đồng hồ dừng ở 500 ms; `LessonsScreen_list_landscape` chụp màn trong vùng 640 × 232 của khung 640 × 360, khớp bảng 4.1.
  - Chi tiết plan để mở: data class `LessonsCallbacks` cho `AppScreens.lessons`; cờ `retryPending` cạnh điều kiện "chỉ khi `Unavailable`". Rà soát: không trái plan hay spec.
  - Quy trình: phiên con dùng `perl -0pi` một lần để sửa `LessonsViewModelTest.kt` trước commit test, trái lời giao (chỉ dùng công cụ sửa tệp). Lệnh không bị môi trường từ chối; nội dung nằm trong commit test và đã qua rà soát.
  - Không có file ngoài mục 3.2. Test cũ viết lại đúng mục 3.5: `lessonsTab_showsComingSoon` thành `lessonsTab_opensLessons_backReturnsToProjects`; `railLessonsTab_showsComingSoon` thành `railLessonsTab_opensLessons_foldKeepsIt`.
- **Việc còn lại:** không có. Cờ `feature_lessons_enabled` vẫn tắt tới T-054.
- **Cần người xem:** 9 ảnh chuẩn mới và 6 ảnh so thiết kế (trạng thái lỗi thấp hơn thiết kế khoảng 36 tới 40 dp trong ảnh vì khung chụp không chừa thanh điều hướng; nút "Try again" 52 dp, bo 16 so với 48 dp, bo 14 của thiết kế); bản dịch tiếng Việt; dòng `onOpenLessons = it.onOpenLessons` của `AppScreens` mà test JVM không kiểm được; kiểm tay tùy chọn của plan (bật cờ trên Firebase staging, mở tab "Lessons").
