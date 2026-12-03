---
ticket: T-014
title: Danh sách dự án trên điện thoại gập khi mở ra
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 5.0M         # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer: Nhật         # bắt buộc khi risk_level là high
approved_at: 2026-12-03
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-014: DANH SÁCH DỰ ÁN TRÊN ĐIỆN THOẠI GẬP KHI MỞ RA

## 1. Tóm tắt

Cửa sổ rộng từ 600 dp và cao từ 480 dp thì vỏ app đổi thanh điều hướng đáy thành cột bên trái (`NavigationRail`), màn danh sách dự án đưa nút "New animation" lên thanh trên và vẽ lưới ba cột, theo ảnh `ProjectsScreen_list_*_unfolded`. Ô quảng cáo vẫn sau mỗi 6 dự án. Gập hay mở máy làm Activity dựng lại: màn đang đứng, dự án đang xem, menu và hộp thoại phải còn. Kiểm chứng bằng test Robolectric đo vị trí và gập mở máy thật sự (đổi cỡ màn rồi dựng lại Activity), cùng screenshot test cùng tên ảnh thiết kế. Bố cục này đã dựng thử và đo (mục 4.1).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/projects/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-12 | Màn rộng như điện thoại gập mở ra (673 × 841) thì thanh điều hướng thành cột bên trái, nút "New animation" nằm trên thanh trên cạnh nút nhập file và nút cài đặt, lưới có ba cột, đúng thiết kế | "Màn rộng" là cửa sổ rộng từ 600 dp và cao từ 480 dp, nên điện thoại xoay ngang giữ bố cục hiện nay (câu hỏi 1). Cột bên theo đúng điều kiện của thanh đáy: chỉ ở danh sách dự án và chỉ khi cờ Bài học bật (KB-1). Cờ tắt thì không có cột, lưới vẫn ba cột. Tiêu đề không có nhãn "Recent" (câu hỏi 6 của spec) |
| KB-12 | Gập hay mở máy trong lúc dùng thì màn đổi bố cục, giữ dự án đang xem, menu hay hộp thoại đang mở, việc khôi phục đang chạy | `MainActivity` không khai báo `configChanges` nên Activity dựng lại. Giữ: màn đang đứng (back stack), chỗ đang cuộn, menu và hộp thoại (trạng thái ở ViewModel). Việc khôi phục là của T-013, có test ở plan đó (`restoring_recreate_keepsDialogAndJob`) |
| KB-12 | Xoay hay gập mở máy ở màn Tạo dự án thì lựa chọn giữ nguyên | Đã có từ T-011 (`NewProjectRouteTest.recreate_keepsChoices`). Ở đây kiểm thêm vỏ app không đưa người dùng rời màn Tạo dự án khi đổi bố cục |
| Câu hỏi 15 | Ba cột vẫn một ô quảng cáo sau mỗi 6 dự án | Chỉ truyền số cột mới cho hàm chèn có sẵn |
| Câu hỏi 21 | Trạng thái trống giữ một cột, căn giữa, rộng tối đa bằng bố cục điện thoại; menu, hộp thoại như trên điện thoại | Nội dung màn trống rộng tối đa 411 dp (khung điện thoại của thiết kế); hiện nay hai nút kéo dài hết bề rộng. Menu và hộp thoại không đổi. Màn Tạo dự án đã xong ở T-011 (câu hỏi 3) |

Thiết kế tham chiếu: `features/projects/design/README.md`, các ảnh trong `design/screens/`: `ProjectsScreen_list_light_unfolded`, `ProjectsScreen_list_dark_unfolded`; số liệu ở `design/context/` cùng tên.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0008 (màu, chữ từ hệ thống thiết kế), ADR-0020 (ảnh `_unfolded`), ADR-0029, ADR-0031, ADR-0045 (quảng cáo qua `:core:ads`).

Phản hồi: hai phản hồi của feature đều `fixed`, không liên quan tới bố cục.

## 3. Giải pháp

### 3.1. Cách làm

1. **Một chỗ quyết "màn rộng"**: tệp mới `WideWindow.kt` của `:feature:projects`, hàm công khai để `:app` dùng chung, nên cột bên và lưới luôn đổi cùng lúc. Đọc bề rộng cửa sổ, không đọc chỗ còn lại của màn (577 dp khi có cột bên):

   ```kotlin
   @Composable
   @ReadOnlyComposable
   fun isWideWindow(): Boolean =
       // 600 and 480. A landscape phone is wide but low; on a small one, three columns push the ad media under 120 dp.
       LocalConfiguration.current.run { screenWidthDp >= WIDE_MIN_WIDTH_DP && screenHeightDp >= WIDE_MIN_HEIGHT_DP }
   ```

   Cách đọc giống `AdSlot.kt` và `nativeScreenSize()` của `:core:ads`; lint có một cảnh báo `ConfigurationScreenWidthHeight` như ở hai chỗ đó, không phải lỗi. Ở Android cũ hai số này có thể không gồm thanh hệ thống (chưa kiểm); khung 673 × 841 còn cách cả hai mốc hơn 70 dp.
2. **Cột bên** (`AppNavigationBar.kt`): `AppNavigationRail(selected, onSelect, modifier)`, tag `APP_NAVIGATION_RAIL_TAG = "app_navigation_rail"`, dùng `NavigationRail` của Material 3 (bảng ánh xạ của README thiết kế), cùng hai mục, biểu tượng, chữ và vai trò màu như `AppNavigationBar`. Nền `surfaceContainer`; `header` là chấm 16 dp màu `primary`, lề trên 20 dp; mỗi mục `Modifier.width(96.dp).heightIn(min = 72.dp)`; `windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)`.
3. **Vỏ app** (`AppNavHost.kt`): một `Row(modifier)` bọc `Scaffold` ở cả hai bố cục, để `NavHost` đứng nguyên một chỗ trong cây giao diện; không viết thành hai nhánh, mỗi nhánh một `NavHost`.

   ```kotlin
   val showsNavigation = showsNavigationBar(route, lessonsEnabled)
   val wide = isWideWindow()
   val showsRail = showsNavigation && wide
   Row(modifier) {
       if (showsRail) AppNavigationRail(selected = TopLevelTab.Projects, onSelect = onSelectTab)
       Scaffold(
           // The rail already takes the start inset.
           modifier = Modifier.weight(1f).then(
               if (showsRail) {
                   Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
               } else {
                   Modifier
               },
           ),
           bottomBar = { if (showsNavigation && !wide) AppNavigationBar(TopLevelTab.Projects, onSelectTab) },
           // contentWindowInsets, snackbarHost and the NavHost stay as they are
       )
   }
   ```

   `onSelectTab` là lambda "Coming soon" hiện có, tách ra để hai thanh dùng chung. `showsNavigationBar` không đổi.
4. **Lưới** (`ProjectCard.kt`): `ProjectGrid` nhận `wide: Boolean`. Khi rộng: `PROJECT_GRID_WIDE_COLUMNS = 3` cho `GridCells.Fixed` và `gridAds.cards(...)`, lề hai bên `Spacing.lg`, ảnh thu nhỏ theo tỷ lệ 152 : 94 của thiết kế (`ProjectCard` nhận `thumbnailAspect`, mặc định tỷ lệ hiện nay), tiêu đề không có "Recent" và lề dưới `Spacing.xs`. Nút "New animation" rời lưới, nên phải giữ chỉ số của mọi dự án như bố cục điện thoại bằng một ô trống nằm cùng hàng với tiêu đề:

   ```kotlin
   if (wide) {
       // An empty cell beside the header keeps every project at the same index in both layouts, so the saved scroll
       // position stays on the same project when the phone folds.
       item(key = "header", span = { GridItemSpan(maxLineSpan - 1) }) { SectionHeader(showRecent = false, ...) }
       item(key = "new") {}
   } else {
       // "new" then "header", as today
   }
   ```

   Thiếu ô trống thì mở máy làm mất dự án đang xem (đo ở mục 4.1).
5. **Màn danh sách** (`ProjectsScreen.kt`): `val wide = isWideWindow()` trong `ProjectsScreen`, không thêm tham số công khai. `ProjectsTopBar` nhận `wide` và `onNewProject: (() -> Unit)? = null` (chỉ trạng thái `List` ở màn rộng truyền). Khi rộng: lề trái `Spacing.lg`, lề phải `Spacing.sm`, không có chấm (chấm ở cột bên), chữ "Frameloop" lấy `weight(1f)`, một dòng, cắt "…", lề phải `Spacing.sm`: chữ lớn thì tên app nhường chỗ, các nút không bị ép. `EmptyContent` nhận `wide`; chỉ khi rộng mới thêm `wrapContentWidth().widthIn(max = 411.dp)` sau `verticalScroll`. Cửa sổ không rộng giữ nguyên bố cục, kể cả màn trống.
6. Không có chữ mới, không có log mới (không có trạng thái hay hành động mới), không đổi ViewModel.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/WideWindow.kt` | `isWideWindow()` |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreen.kt` | Thanh trên ở màn rộng, màn trống rộng tối đa 411 dp khi rộng, truyền `wide` cho lưới |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectCard.kt` | Ba cột, tiêu đề và ô trống ở màn rộng, tỷ lệ ảnh thu nhỏ |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavigationBar.kt` | `AppNavigationRail`, tag |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavHost.kt` | `Row` có cột bên hay `Scaffold` có thanh đáy |
| Tạo | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectsUnfoldedTest.kt` | Test đo bố cục rộng, menu còn khi mở máy |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreenScreenshotTest.kt` | Ba test ảnh khung 673 × 841 |
| Tạo | `feature/projects/src/test/screenshots/ProjectsScreen_list_light_unfolded.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/projects/src/test/screenshots/ProjectsScreen_list_dark_unfolded.png` | Ảnh chuẩn, cùng tên ảnh thiết kế |
| Tạo | `feature/projects/src/test/screenshots/ProjectsScreen_listGridAd_unfolded.png` | Ảnh chuẩn: 8 dự án, ô quảng cáo trong lưới ba cột |
| Tạo | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavHostFoldTest.kt` | Test vỏ app khi gập, mở máy |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavigationBarTest.kt` | Test cột bên |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavigationBarScreenshotTest.kt` | Hai test ảnh cột bên |
| Tạo | `app/src/test/screenshots/AppNavigationRail_light.png` | Ảnh chuẩn |
| Tạo | `app/src/test/screenshots/AppNavigationRail_dark.png` | Ảnh chuẩn |
| Sửa | `app/src/deviceScenarios/T-011-tao-du-an.txt` | Thêm bước mở máy, gập lại sau khi tạo dự án; `timeout` 120 thành 150 |
| Tạo | `docs/features/projects/design/review/ProjectsScreen_list_light_unfolded_compare.png` | Do `scripts/design-compare.sh projects` sinh |
| Tạo | `docs/features/projects/design/review/ProjectsScreen_list_dark_unfolded_compare.png` | Do `scripts/design-compare.sh projects` sinh |
| Sửa | `docs/features/projects/design/review/summary.md` | Do `scripts/design-compare.sh projects` sinh lại |

Nơi nhắc tên `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` là nơi sinh tệp; `.github/workflows/device-session.yml` và `scripts/device-session.sh` nói tới `summary.md` của phiên thử; `scripts/tests/run.sh` dùng thư mục tạm riêng.

Không ghi lại ảnh chuẩn nào đã có (đã kiểm ở lần chạy thử). Không sửa `:core:ads`, `ProjectsAds.kt`, `FakeProjectsAdSlots.kt`, `ProjectsRouteTest.kt`, `ProjectMenuTest.kt`.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới. Cột bên theo `feature_lessons_enabled` như thanh đáy.
- Quảng cáo: không thêm, bớt vị trí, không đổi định dạng hay nhịp. `projects_grid` vẫn sau mỗi 6 dự án (câu hỏi 15 của spec), `projects_bottom` vẫn ở đáy màn danh sách; cỡ của chúng theo bề rộng mới (câu hỏi 2).
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `NavigationRail` nằm trong `androidx-compose-material3`, đã có ở `:app`.

### 3.4. Phương án dự phòng

Không có. Bố cục đã dựng thử và đo (mục 4.1).

### 3.5. Hành vi đã có bị đổi

Bố cục mới chỉ áp dụng ở màn rộng (mục 3.1, ý 1). Không test có sẵn nào dựng `ProjectsScreen` hay `AppNavHost` ở cửa sổ rộng như vậy, nên không câu khẳng định nào phải đổi.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Lưới luôn hai cột, "New animation" là mục đầu của lưới | Màn rộng: ba cột, nút ở thanh trên (ý 4, 5) | `ProjectsAdsTest.gridAd_usesGridColumns`, `gridAd_afterSixthProject`, `ProjectsAdsTest.gridAd_heightKeepsMediaFloor`, `list_lastCardScrollsAboveBottomBar`; `ProjectsScreenTest.scrollGrid_topBarStays`, `scrollPosition_survivesRestore`; `ProjectMenuTest.scrollToTop_scrollsGridToFirstCard` | Giữ: khung 411 dp trở xuống, chỉ số mục không đổi |
| Thanh trên có chấm, tên app, nút nhập, nút cài đặt | Màn rộng: không có chấm, có "New animation" (ý 5) | `ProjectsScreenTest.privacyButton_fitsTopBar_small`, `privacyButton_largeFont_notClipped`, `settingsOff_showsPrivacyButtonInPlaceOfSettings` | Giữ: khung hẹp |
| Nội dung màn trống rộng hết màn | Màn rộng: tối đa 411 dp, căn giữa (ý 5) | `ProjectsAdsTest.emptyAd_belowLessonButton_36dp` (ô rộng 363 dp ở khung 411), `emptyAd_withoutLessonButton_belowNewButton`, `small_emptyAdReachable`; `ProjectsScreenTest.small_emptyButtonsReachable` | Giữ: khung của test không rộng |
| Cờ Bài học bật thì có thanh đáy ở danh sách | Màn rộng: cột bên thay thanh đáy (ý 3) | `AppNavHostTest.barShown_contentEndsAtBarTop`, `barHidden_contentEndsAboveSystemBar`, `lessonsFlagTurnsOff_barDisappearsAndContentExtends`, `lessonsEnabled_showsBarOnProjects`, `newProject_hasNoNavigationBar` | Giữ: khung 411 dp |
| `NavHost` nằm trong `Scaffold` ở gốc | `Scaffold` nằm trong một `Row` (ý 3) | `AppNavHostTest.recreate_keepsProjectsScreen`, `recreate_keepsNewProjectScreen` | Giữ |

`scripts/existing-tests.py` (2026-12-03, trên `cd4f561`): 197 test dùng tên hay tag của bốn file sửa; "Cần xem trước" 4, "Nên xem" 28 (script bỏ test mà plan đã nhắc). Bốn test "Cần xem trước" là `ProjectMenuTest.menuContent_bottomInsetAddedOnce`, `menuSheet_isAtBottom`, `small_menuFits` (đo menu, plan không đổi menu) và `ProjectsAdsTest.defaultSlots_withoutController_noAdNodes` (kiểm khe quảng cáo mặc định, plan không đổi): giữ nguyên. Các test "Nên xem" chỉ dùng tag để chạm và kiểm có node; tag không đổi. Lần chạy thử đã chạy cả bộ test của hai module trên code mới, mọi test có sẵn qua (mục 4.1).

## 4. Kiểm thử

Khung của test là `en-w673dp-h841dp-xxhdpi`, `@GraphicsMode(GraphicsMode.Mode.NATIVE)`, trừ khi ghi khác. Cột bên thuộc `:app`, nên test và ảnh của feature bọc `ProjectsScreen` trong một `Box` nền `surfaceContainer`, lề trái 96 dp: nội dung nằm đúng chỗ của thiết kế. Số đo "hiện nay" lấy trên `cd4f561`, số đo "mới" lấy trên code dựng thử (mục 4.1). Trục dọc của thiết kế trừ 28 dp thanh trạng thái. Sai số 1 dp.

"Gập, mở máy" trong test: `RuntimeEnvironment.setQualifiers(...)`, `activityRule.scenario.recreate()`, rồi `setContent` lại cùng một lambda giữ trong biến của test (như `NewProjectRouteTest.recreate()`).

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-12: lưới ba cột đúng thiết kế | Compose UI test | `ProjectsUnfoldedTest.list_threeColumnsLikeDesign`: 8 dự án; thẻ 1, 2, 3 cùng hàng, mép trái 120, 300, 481 dp, đỉnh 116 dp, cỡ 168 × 166 dp; thẻ 4 ở hàng dưới, mép trái 120 dp. Hiện nay thẻ 3 ở hàng hai (không có lề 96 dp: thẻ 1 trái 16, thẻ 2 trái 342,7, thẻ 3 đỉnh 443 so với 192) |
| KB-12: nút "New animation" trên thanh trên, cạnh nút nhập và cài đặt | Compose UI test | `ProjectsUnfoldedTest.newButton_inTopBar`: có đúng một node `NEW`; đáy `NEW` ≤ đỉnh `GRID`; phải `NEW` ≤ trái `IMPORT`; phải `IMPORT` ≤ trái `SETTINGS`; bấm thì `onNewProject` được gọi một lần; cuộn lưới tới cuối thì `NEW` vẫn `assertIsDisplayed`; không có chữ "Recent". Hiện nay `NEW` ở trong lưới (đỉnh 72 dp, đỉnh lưới 64 dp). Đối chứng là test có sẵn `ProjectsScreenTest.list_showsDesignTexts` (có "Recent" ở màn hẹp) |
| KB-12: chữ lớn không ép các nút | Compose UI test, `en-w600dp-h841dp-xxhdpi`, `fontScale = 2f` | `ProjectsUnfoldedTest.largeFont_buttonsKeepSize`: chữ "New animation" một dòng (`lineCount == 1`, không `isLineEllipsized`), `SETTINGS` rộng 40 dp, phải `SETTINGS` ≤ bề rộng gốc, đáy `NEW` ≤ đỉnh `GRID` (câu này đỏ hiện nay: 125,3 so với 64 dp). Đối chứng đã chạy: bỏ `weight(1f)` của chữ "Frameloop" thì `SETTINGS` rộng 0 dp. Số đo mới: `NEW` 235 tới 496, `IMPORT` 500 tới 540, `SETTINGS` 548 tới 588 trên gốc 600 dp |
| Câu hỏi 15: ô quảng cáo sau 6 dự án, ba cột | Compose UI test | `ProjectsUnfoldedTest.gridAd_afterSixthProject_threeColumns`: 8 dự án, `FakeProjectsAdSlots`: `receivedColumns == 3`; có đúng một ô; trái ô = trái thẻ 1; đỉnh ô = đỉnh thẻ 7 và > đáy thẻ 6. Media của ô từ 120 × 120 dp (số đo mới 152,3 × 122) |
| Ô quảng cáo ở cửa sổ rộng hẹp nhất | Compose UI test, `en-w600dp-h841dp-xxhdpi` | `ProjectsUnfoldedTest.gridAd_mediaFloor_at600dp`: `receivedColumns == 3` (đỏ hiện nay: 2), media từ 120 × 120 dp (số đo mới 128 × 122) |
| Dự án cuối cuộn lên trên thanh đáy | Compose UI test | `ProjectsUnfoldedTest.lastCardScrollsAboveBottomBar`: 8 dự án ở khung `en-w673dp-h500dp-xxhdpi`, thẻ 1 và thẻ 3 cùng hàng (đỏ hiện nay); cuộn tới mục cuối: đáy thẻ 8 ≤ đỉnh `FAKE_BOTTOM_BAR_TAG` (số đo mới 300,3 so với 378) |
| Câu hỏi 21: màn trống một cột, căn giữa | Compose UI test | `ProjectsUnfoldedTest.empty_oneColumnCentered`: `NEW`, `LESSON`, `EMPTY_AD` rộng 363 dp; lề trái (tính từ 96 dp) bằng lề phải, 107 dp; chỉ có một node `NEW` (không có nút trên thanh trên). Đối chứng trong cùng lớp, `empty_landscapePhone_keepsFullWidth` ở `en-w891dp-h411dp-land-xxhdpi`: `NEW` rộng hơn 411 dp. Test canh: qua ngay ở bước 3, vì hiện nay màn trống rộng hết màn; nó đỏ khi `EmptyContent` giới hạn bề rộng mà không xét `wide` |
| KB-12: menu, hộp thoại còn khi gập mở máy | Compose UI test, bắt đầu ở `en-w411dp-h891dp-xxhdpi` | `ProjectsUnfoldedTest.fold_keepsMenuAndDialog`: ViewModel dựng ngoài composition, `ProjectsScreen` đọc `uiState`, `menuState` của nó (không qua `ProjectsRoute`, mục 6). Nhấn giữ thẻ 1: có `MENU`; mở máy: còn `MENU`; bấm `MENU_DELETE`; gập lại: có `DELETE_DIALOG`, không có `MENU`. Test canh: qua ngay ở bước 3 vì trạng thái đã ở ViewModel; trước mỗi lần gập có câu kiểm `MENU` đang hiện. Không dùng hộp thoại đổi tên: con trỏ nhấp nháy làm màn không bao giờ rảnh (đã thử, hết 60 giây). Chữ đang gõ có `ProjectMenuTest.renameText_survivesRestore` |
| KB-12: giữ dự án đang xem | Compose UI test, bắt đầu ở `en-w411dp-h891dp-xxhdpi` | `AppNavHostFoldTest.unfold_keepsProjectInView_index8` và `unfold_keepsProjectInView_index4`: `AppNavHost` với `AppScreens` giả có `ProjectsScreen` thật, 30 dự án, `performScrollToIndex(8)` hay `(4)`: thẻ đầu tiên thấy được là thẻ 7 hay thẻ 3. Mở máy: thẻ đó vẫn `assertIsDisplayed` và hàng đầu có ba thẻ (câu này đỏ hiện nay: hai thẻ). Gập lại: thẻ đó vẫn thấy được. Cần cả hai chỉ số, vì mỗi cách làm sai chỉ đỏ ở một; hai đối chứng đã chạy: bỏ ô trống, tiêu đề rộng hai cột thì chỉ số 8 đỏ (thẻ đầu là thẻ 8), chỉ số 4 qua; bỏ ô trống, tiêu đề rộng hết hàng thì chỉ số 4 đỏ (thẻ đầu là thẻ 4), chỉ số 8 qua |
| KB-12: không rời màn đang đứng | Compose UI test, bắt đầu ở `en-w411dp-h891dp-xxhdpi` | `AppNavHostFoldTest.unfold_keepsNewProjectScreen`: ở màn Tạo dự án, mở máy: màn còn, màn loading không chạy lại (đếm = 1), không có cột bên; bấm nút quay lại: về danh sách, có cột bên (câu này đỏ hiện nay) |
| Điện thoại xoay ngang giữ bố cục hiện nay | Compose UI test | `AppNavHostFoldTest.landscapePhone_keepsBottomBar`: ở 673 × 841 có cột bên (câu này đỏ hiện nay); chuyển sang `en-w841dp-h673dp-land-xxhdpi` (máy gập mở ra, xoay ngang): vẫn có cột bên, để điều kiện không bị viết theo hướng màn hình; chuyển sang `en-w891dp-h411dp-land-xxhdpi`: có thanh đáy, không có cột bên, thẻ 1 và thẻ 2 cùng hàng, mỗi thẻ rộng hơn 400 dp (thẻ 3 chưa được dựng ở khung này nên không tìm nó). Đối chứng đã chạy: bỏ điều kiện chiều cao thì có cột bên, test đỏ |
| Cột bên vừa cửa sổ thấp nhất của bố cục rộng | Compose UI test, `en-w600dp-h480dp-xxhdpi`, `fontScale = 2f` | `AppNavHostFoldTest.rail_fitsLowestWindow`: có cột bên (đỏ hiện nay), đáy mục "Lessons" ≤ đáy cửa sổ (số đo mới 204 trên 480 dp) |
| KB-12: thanh điều hướng thành cột bên trái | Compose UI test | `AppNavHostFoldTest.unfolded_railBesideContent`: cờ Bài học bật: có `APP_NAVIGATION_RAIL_TAG`, không có `APP_NAVIGATION_BAR_TAG`; cột 0 tới 96 dp, cao 841 dp; nội dung 96 tới 673 dp. Gập lại: có thanh đáy, không có cột. Hiện nay có thanh đáy |
| Cờ Bài học tắt giữa chừng | Compose UI test | `AppNavHostFoldTest.lessonsFlagTurnsOff_railDisappears`: cột mất, nội dung bắt đầu ở 0 dp, `firstVisibleItemIndex` của lưới không đổi |
| Lề hệ thống không cộng hai lần | Compose UI test | `AppNavHostFoldTest.unfolded_insetsAddedOnce`: lề trên 28, dưới 24, tai thỏ trái 30 dp: cột 0 tới 126 dp; nội dung trái 126, đỉnh 28, đáy 817 dp (số đo mới). Đối chứng do lần rà soát độc lập chạy: bỏ `consumeWindowInsets` của `Scaffold` thì nội dung bắt đầu ở 156 dp, test đỏ. Hàm gửi lề viết trong `AppNavHostFoldTest.kt`: `dispatchNavigationBarInsets` của `NavigationBarInsets.kt` chỉ gửi lề đáy |
| Cột bên: mục đang chọn, bấm "Lessons" | Compose UI test | `AppNavigationBarTest.rail_showsSelectedTabAndReportsTaps` (cùng câu kiểm như `bar_showsSelectedTabAndReportsTaps`); `AppNavHostFoldTest.railLessonsTab_showsComingSoon` |
| Giao diện cột bên | Screenshot test | `AppNavigationBarScreenshotTest.rail_light`, `rail_dark`: `captureRoboImage("src/test/screenshots/AppNavigationRail_light.png")`, `captureRoboImage("src/test/screenshots/AppNavigationRail_dark.png")` |
| Đúng thiết kế (khi có `design/screens/`) | Screenshot test cùng tên ảnh thiết kế, `scripts/design-compare.sh projects`, rà soát độc lập | `ProjectsScreen_list_light_unfolded.png`, `ProjectsScreen_list_dark_unfolded.png`: sáu dự án của bảng chữ (bốn của `designCards()`, thêm "Rain loop" 32 khung 12 fps, "Jump" 20 khung 12 fps), `FakeProjectsAdSlots`. Khác biệt đã biết: cột bên trống (ảnh riêng ở `:app`); nút 175 × 52 dp của `PrimaryButton` so với 173 × 48; thanh đáy quảng cáo theo `:core:ads` |
| Ô quảng cáo trong lưới ba cột | Screenshot test | `ProjectsScreen_listGridAd_unfolded.png`: 8 dự án của `eightCards()` |
| Màn hình thấp | Screenshot test có sẵn | `ProjectsScreen_list_small.png`, `ProjectsScreen_empty_small.png` không đổi: cửa sổ không rộng giữ nguyên bố cục |
| Ảnh thiết kế của ticket khác (T-009, T-010, T-011, T-012, T-013): `ProjectsScreen_empty_light`, `ProjectsScreen_empty_dark`, `ProjectsScreen_list_light`, `ProjectsScreen_list_dark`, `ProjectsScreen_menu_light`, `ProjectsScreen_menu_dark`, `ProjectsScreen_restoring_light`, `ProjectsScreen_restoring_dark`, `ProjectsScreen_restore-error_light`, `ProjectsScreen_restore-error_dark`, `NewProjectScreen_default_light`, `NewProjectScreen_default_dark` | | Không đổi |
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `ProjectsUnfoldedTest.list_showsDesignTexts`: "Frameloop", "New animation", "Your projects", sáu tên và sáu dòng số khung của bảng chữ; không có chữ "Recent" (đỏ hiện nay) |
| Mở máy, gập lại trên bản staging đã R8 | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-011-tao-du-an.txt`) | Thêm vào cuối tệp, sau khi có một dự án: `device unfold`, `wait idp=project_card_ 20`, `expect id=projects_new`, `shot projects_unfolded`, `device fold`, `wait idp=project_card_ 20`, `count idp=project_card_ 1`. `projects_new` có ở cả hai bố cục, nên các bước này chỉ chứng minh app không đóng và dự án còn; bố cục xem ở ảnh `projects_unfolded`. Thêm vào tệp có sẵn thay vì tệp mới: tổng thời gian là 750 giây (180 + 180 + 150, cộng 80 mỗi tệp), dưới ngân sách 800; một tệp mới sẽ vượt |
| Cột bên trên máy gập thật | Kiểm tra thủ công (máy thật: gập có bản lề) | Cờ Bài học không bật sẵn ở `StagingFeatureFlagsModule`: bật `feature_lessons_enabled` trên Firebase staging, mở app ở danh sách dự án, mở rồi gập máy: cột bên đổi với thanh đáy, danh sách đứng nguyên chỗ |

**Ngoại lệ viết test trước:** Tệp kịch bản emulator (chạy ở `device-session` cuối phiên). `fold_keepsMenuAndDialog` là test canh (lý do ở bảng).

### 4.1. Chạy thử

E dưới 2 nên không bắt buộc; đã chạy vì plan đổi vỏ app.

- **Đã chạy thử:** 2026-12-03, trên `cd4f561`: dựng tạm đúng mục 3.1 và các test tạm, không commit, đã xóa. Sau rà soát độc lập, chạy lại ở worktree tạm riêng: các câu "đỏ hiện nay" ở bảng trên trên code chưa sửa, rồi trên code mới có điều kiện chiều cao, cùng các đối chứng ghi "đã chạy".
- **Lệnh:** `./gradlew :feature:projects:verifyRoborazziDebug :app:verifyRoborazziStagingDebug --continue`; `./gradlew ktlintCheck checkModuleDependencies :feature:projects:lintDebug :app:lintStagingDebug --continue`. Không chạy `scripts/check.sh` (máy đang chạy một lượt khác).
- **Kết quả:**
  - Test có sẵn: 263 của `:feature:projects` và 193 của `:app` qua, mọi ảnh chuẩn có sẵn khớp.
  - ktlint của code chính và kiểm tra phụ thuộc module qua, lint không có lỗi (một cảnh báo, mục 3.1). ktlint chỉ đỏ ở chính test tạm.
  - Thẻ ở 673 dp: trái 120,0, 300,3, 480,7; đỉnh 116,0; 168,3 × 166,3 dp; hàng hai đỉnh 294,3. Thiết kế: 120, 300, 481; 116; 168 × 166; 294.
  - Cột bên: mục "Projects" ở 56 tới 128 dp, "Lessons" ở 132 tới 204 dp; thiết kế 52 tới 124 và 136 tới 208 (khoảng cách của `NavigationRail`).
  - Gập, mở máy: dự án đang xem còn thấy (hai chỉ số và đối chứng ở bảng trên). Menu và hộp thoại xóa còn nguyên, đo qua `ProjectsRoute`.
  - Điện thoại xoay ngang, nếu dùng bố cục rộng: media của ô quảng cáo còn 115,3 × 122 dp ở 640 × 360 có tai thỏ 30 dp và thanh ba nút 48 dp (hiện nay 243 × 122), dưới sàn 120 dp. Vì vậy có điều kiện chiều cao. Máy gập mở ra xoay ngang (841 × 673) với cùng các lề: 182,3 × 122 dp.
  - Đã mở ảnh vẽ ra: không phần tử nào đè nhau. Ở cửa sổ 600 dp với cỡ chữ 2,0 thì chữ "Frameloop" bị nhường hết chỗ, các nút đủ chữ; thêm nút quyền riêng tư (cờ Cài đặt tắt) thì chữ nút đó xuống hai dòng, thanh trên cao 91 dp.
- **Thanh quảng cáo đè hàng thẻ thứ ba** ở `ProjectsScreen_list_small.png`, `ProjectsScreen_privacy_small.png`: không phải lỗi lề. Khung 360 × 640, 8 dự án: lúc mở, hàng ba (518,7 tới 670,0 dp) nằm dưới thanh (518,0 tới 624,0); cuộn hết thì thẻ cuối kết thúc ở 502,0, trên thanh 16 dp. Lưới cuộn phía dưới thanh, đúng cách dùng `BottomAdBarScaffold` (`docs/ops/ads-guide.md`). Plan không đổi gì ở đây.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Quảng cáo chỉ đổi cỡ theo bề rộng màn, theo điều spec đã trả lời ở câu hỏi 15 (câu hỏi 2 ở mục 8).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | Hai module: `:feature:projects` và vỏ `:app` |
| B. Độ rõ của yêu cầu | 2 | Spec và thiết kế rõ cho khung 673 × 841, nhưng câu hỏi 1 (mốc "màn rộng") và câu hỏi 3 (màn trống) còn mở và đổi cách làm |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM; bản lề thật và cột bên trên máy chỉ kiểm bằng tay |
| D. Ảnh hưởng chéo | 2 | `ProjectsScreen.kt`, `AppNavHost.kt` cũng do T-013 sửa |
| E. Độ mới của kỹ thuật | 1 | `NavigationRail` là biến thể của `NavigationBar` đang dùng; đọc bề rộng cửa sổ như `:core:ads` |
| **Tổng** | 9 | **Mức: Cao** (từ 9 điểm, cần duyệt chéo) |

Ticket ghi rủi ro sơ bộ thấp; điểm cao hơn vì plan sửa cả vỏ app và còn hai câu hỏi mở. Không tách nhỏ: cột bên và lưới phải đổi cùng lúc thì mới đúng thiết kế.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `AppNavHost.kt`, `AppNavigationBar.kt` (vỏ app, mọi màn đi qua); không sửa module core.
- Task khác trong sprint có thể xung đột:
  - **T-013** (sao lưu, khôi phục; plan nháp cùng đợt). Hai plan cùng sửa:
    - `ProjectsScreen.kt`: T-013 sửa `ProjectsRoute`, tham số và hộp thoại của `ProjectsScreen`, `ProjectsSnackbars`; T-014 sửa `ProjectsTopBar`, `EmptyContent` và hai lời gọi trong `ProjectsScreen`.
    - `AppNavHost.kt`: T-013 bỏ dòng `onImport = null` trong `AppScreens`; T-014 sửa thân hàm `AppNavHost`.
    - `docs/features/projects/design/review/summary.md`: tệp sinh, T-013 chạy `scripts/design-compare.sh` thì sinh lại, không gộp tay.
    - T-013 bỏ tham số `onImport` của `ProjectsRoute`, nên test mới của T-014 gọi `ProjectsScreen`, không gọi `ProjectsRoute`: task chạy sau không phải sửa test của task trước.
  - **T-050** (danh sách bài học): cột bên cần chọn được mục "Lessons", và lưới bài học ba cột cần cùng mốc "màn rộng" (câu hỏi 4). T-016, T-017, T-018 cũng sửa `AppNavHost.kt`.
- Đề xuất thứ tự chạy: **T-014 trước T-013**, tuần tự. Plan T-013 đề nghị chạy sau mọi plan sửa `ProjectsScreen.kt`; T-014 nhỏ hơn, và T-013 không phụ thuộc nó, nên T-014 dừng thì T-013 vẫn chạy được.

## 7. Điều kiện dừng riêng

- Bố cục của cửa sổ không rộng đổi: một ảnh chuẩn có sẵn lệch (trừ nhiễu vẽ, trả bằng `git checkout -- <ảnh>`).
- Cần thêm, bớt vị trí quảng cáo hay đổi nhịp của `projects_grid`.

## 8. Câu hỏi cho người duyệt

1. **Cửa sổ cỡ nào thì dùng bố cục rộng?** Spec chỉ nêu khung 673 × 841. Đề xuất: rộng từ 600 dp và cao từ 480 dp. Điện thoại xoay ngang khi đó giữ bố cục hiện nay. Phương án khác: chỉ xét bề rộng, điện thoại xoay ngang cũng có cột bên và ba cột. Số đo ngay khi mở màn, cờ Bài học bật, có thanh đáy quảng cáo, trừ 48 dp thanh hệ thống:

   | Điện thoại xoay ngang | Đề xuất (như hiện nay, thanh điều hướng ở đáy) | Phương án khác (cột bên, ba cột) |
   | --- | --- | --- |
   | 891 × 411 | Lưới còn 97 dp, không thấy thẻ dự án nào; thẻ cao 300 dp | Lưới còn 177 dp, thấy 125 dp của thẻ đầu; thẻ cao 211 dp |
   | 640 × 360 | Lưới còn 46 dp, không thấy thẻ dự án nào; thẻ cao 230 dp | Lưới còn 126 dp, thấy 74 dp của thẻ đầu; thẻ cao 159 dp |

   Phương án khác dùng được hơn hẳn khi xoay ngang. Đổi lại, trên máy 640 × 360 có cả tai thỏ và thanh ba nút, media của ô quảng cáo xuống 115 dp, dưới sàn 120 dp (mục 4.1); ở 891 × 411 với cùng các lề thì khoảng 199 dp (rà soát độc lập tính, chưa đo). Chọn phương án khác thì plan phải bỏ điều kiện chiều cao và `landscapePhone_keepsBottomBar`, sửa `rail_fitsLowestWindow`, và xử lý sàn 120 dp trước khi duyệt. Ở cả hai, không thẻ nào thấy trọn khi mở màn và ô quảng cáo 228 dp không bao giờ vừa phía trên thanh đáy; điều này có từ trước plan, nên sửa bằng ticket riêng nếu anh muốn hỗ trợ xoay ngang. Máy tính bảng: cả hai phương án đều cho bố cục rộng; thiết kế không có khung cho máy tính bảng, app không hỗ trợ thì loại bằng danh mục thiết bị trên Play Console (`docs/ops/design-workflow.md`).
2. **Hai quảng cáo cùng thấy trên một màn, và plan có tính là chạm điểm chặn quảng cáo không?** Ở 673 × 841, từ 7 dự án trở lên, ô quảng cáo trong lưới và thanh đáy cùng hiện ngay khi mở màn, cách nhau 18 dp trên khung test; trên máy thật có thanh hệ thống nên thấp hơn, thanh đáy có thể che một phần ô lưới tới khi cuộn. Trên điện thoại phải cuộn mới thấy cả hai. Đề xuất: giữ như spec câu hỏi 15 và không tính là điểm chặn, vì không vị trí, định dạng hay nhịp nào đổi. Anh coi đây là di chuyển vị trí quảng cáo thì plan ghi thêm điểm chặn `ads`.
3. **Màn trống có nằm trong ticket này không?** Ticket chỉ nói tới danh sách, nhưng spec câu hỏi 21 yêu cầu màn trống một cột, căn giữa, và không ticket nào khác làm. Đề xuất: làm luôn, rộng tối đa 411 dp; phạm vi của ticket đã ghi thêm dòng này, chờ câu trả lời. Không làm thì bỏ `EmptyContent` khỏi mục 3.1 và test `empty_oneColumnCentered`. Màn Tạo dự án của T-011 đang để tối đa 600 dp theo cùng câu trả lời; giữ nguyên.
4. **Đặt `isWideWindow()` ở đâu?** Đề xuất: ở `:feature:projects`, vì hiện chỉ màn này và vỏ app dùng; T-050 hay T-041 cần thì chuyển vào `:core:designsystem` bằng plan của ticket đó. Phương án khác: đặt ở `:core:designsystem` ngay, plan chạm thêm điểm chặn 7.
5. **Cờ Bài học tắt ở màn rộng:** không có cột bên, mà chấm màu của tên app lại nằm ở cột bên trên thiết kế. Đề xuất: khi đó thanh trên chỉ có chữ "Frameloop", không có chấm.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev, theo risk-scoring.md mục 3)
- **Ghi chú:** Duyệt cả đợt 20261203-01 ngày 2026-12-03, trong phiên, lời đồng ý nguyên văn: "Duyệt đợt 20261203-01: plan T-014, T-013 và danh sách RUN-20261203-01, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của hai plan. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev." Câu trả lời cho mục 8: đồng ý mọi đề xuất (câu 1 tới 5).

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ. -->

### RUN-20261203-01, phiên bản plan 1

- **Kết quả:** đã merge (commit `11ab792`, 2026-12-03 04:38 UTC).
- **Nhánh, PR:** `claude/T-014-danh-sach-gap-mo`, PR #53.
- **Đã làm:** `isWideWindow()` (600 × 480 dp), `AppNavigationRail` và `Row` bọc một `Scaffold` trong `AppNavHost`; lưới ba cột, nút "New animation" trên thanh trên, ô trống giữ chỉ số, màn trống tối đa 411 dp ở màn rộng; 5 ảnh chuẩn mới; kịch bản emulator `T-011-tao-du-an.txt` thêm bước mở, gập máy (`timeout` 150); ảnh so sánh thiết kế `_unfolded` và `summary.md`. Bước 3 đến 5 do phiên con làm.
- **Test viết trước:** 26 test (commit `722b481`, kèm khung rỗng ở `WideWindow.kt`, `AppNavigationBar.kt`): 18 đỏ đúng lý do (thẻ 3 xuống hàng dưới, `NEW` trong lưới, `receivedColumns` 2, màn trống 529 dp, còn "Recent", hàng đầu 2 thẻ, không có cột bên); `fold_keepsMenuAndDialog` (test canh) và `empty_landscapePhone_keepsFullWidth` (đối chứng) qua ngay như plan nêu; test ảnh chưa có bước so ảnh. Viết chặt thêm bằng đối chứng: 0. Test JVM mọi module trên khung rỗng: chỉ 18 test mới đỏ.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 7 ghi chú (đột biến bỏ ô trống làm đỏ một trong hai `unfold_keepsProjectInView_*`; trước lần gập thứ hai `fold_keepsMenuAndDialog` kiểm `DELETE_DIALOG` vì menu đã đóng; khung ảnh cột bên 673 × 841; nền ảnh thu nhỏ ở chế độ tối khác thiết kế, có từ trước; sàn media so với 119,5 dp trong sai số 1 dp).
- **Kết quả CI:** `scripts/check.sh` cục bộ QUA (3077 test JVM, 133 ảnh); `pr-check` xanh vòng đầu (lần chạy 47034951648).
- **Lệch so với plan:** một thay đổi ở file test sau commit test, loại bước 4 (chi tiết test): `ProjectsUnfoldedTest.newButton_inTopBar` đổi `list(8)` thành `list(20)`, vì 8 dự án vừa hết màn 673 × 841 nên bước "cuộn tới cuối" không làm lưới di chuyển (câu "lưới đã cuộn" của phiên con đỏ "scrolled: 0, 0"); mọi câu khẳng định của mục 4 giữ nguyên; trên khung rỗng `722b481` test đã sửa vẫn đỏ ở câu "new above the grid" (phiên chính chạy lại). Hai ảnh cột bên chụp ở khung `en-w673dp-h841dp-xxhdpi` (plan không ghi khung). Phần ngoài mục 3.2: không có.
- **Việc còn lại:** kịch bản emulator mới chạy ở `device-session` cuối phiên; kiểm tay trên máy gập thật.
- **Cần người xem:** 5 ảnh chuẩn mới (`ProjectsScreen_list_{light,dark}_unfolded`, `ProjectsScreen_listGridAd_unfolded`, `AppNavigationRail_{light,dark}`); ảnh so sánh `design/review/ProjectsScreen_list_*_unfolded_compare.png` (5,7% và 17,3%); kiểm tay cột bên trên máy gập thật với `feature_lessons_enabled` bật; nhánh `claude/T-014-danh-sach-gap-mo` chưa xóa được sau merge, người xóa tay.
