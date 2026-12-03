---
ticket: T-015
title: Onboarding 4 trang bắt buộc
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 20.1M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: [ads, analytics] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order: 2                 # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer: Nhật         # bắt buộc khi risk_level là high
approved_at: 2026-12-03
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-015: ONBOARDING 4 TRANG BẮT BUỘC

## 1. Tóm tắt

Tạo module `:feature:onboarding` theo mẫu `:feature:sample`: `OnboardingScreen` là một `HorizontalPager` 4 trang (số trang, hình minh họa vẽ bằng Compose, tiêu đề, câu mô tả, dãy chấm), thẻ `native_onboarding` (`NativeStepAd` của `:core:ads`) đặt ngoài pager trong khung cao `NativeStepAdDefaults.height()` khi vị trí được phép, nút "Next"/"Start drawing" ghim đáy. `AppNavHost` đưa Loading sang đích Onboarding; màn tự quyết bỏ qua (cờ `feature_onboarding_enabled` tắt hay đã xong) bằng cách gọi `onFinished` một lần, như danh sách dự án đã làm với màn mẫu. "Đã xong" là một khóa riêng của module trong DataStore dùng chung; lỗi ghi vẫn đi tiếp và ghi log. Kiểm chứng bằng unit test ViewModel và kho, test giao diện Robolectric, 10 screenshot test cùng tên ảnh thiết kế cộng ảnh khung thấp và máy gập mở, test vỏ app dựng `AppNavHost` với đích giả.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/onboarding/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-1 | Sau Loading (và hộp thoại đồng ý nếu có) hiện trang 1: "1 / 4", "Draw frame by frame", câu mô tả, chấm 1 nổi bật, "Next", đúng thiết kế | Loading xong thì `AppNavHost` mở `OnboardingDestination` (bỏ Loading khỏi back stack). Hộp thoại đồng ý do vỏ app và `:core:ads` vẽ phủ lên, feature không chờ nó. `OnboardingUiState.Pages(page = 0, ...)` |
| KB-1 | "Next" ở trang 1 đến 3 sang trang kế; số trang, hình, tiêu đề, mô tả, chấm đổi theo bảng chữ | `OnboardingViewModel.onNext()` tăng `page` một bậc (tối đa 3); màn cuộn pager tới `page`. Nội dung mỗi trang lấy từ bảng `OnboardingPages` (chuỗi trong `strings.xml`) |
| KB-1 | Trang 4 nút "Start drawing" có icon cây cọ; trang 1 đến 3 "Next" có icon mũi tên | Nút đọc `page == LAST_PAGE`. Context ghi "Leading icon" (icon trước chữ: trang 1 icon x=174, chữ x=202; trang 4 x=143, chữ x=171), đúng cách `PrimaryButton` vẽ (icon trước chữ, tham số `icon: Painter?`, `contentDescription = null`). Icon chọn bằng hàm thuần `onboardingButtonIcon(page): OnboardingButtonIcon` (`Arrow` ở trang 0 đến 2, `Brush` ở trang 3); màn đổi thành `rememberVectorPainter(Icons.AutoMirrored.Rounded.ArrowForward)` (bộ icon lõi) hay `painterResource(R.drawable.ic_brush)` (Material Symbols Rounded) |
| KB-1 | "Start drawing" ghi đã xong rồi mở danh sách dự án trống | `onStartDrawing()` ghi `onboarding_completed = true` rồi gửi `OnboardingEffect.Finished`; Route gọi `onFinished`; `AppNavHost` mở `ProjectsDestination` với `popUpTo<OnboardingDestination> { inclusive = true }` |
| KB-1 | Back ở danh sách dự án thoát app | Onboarding rời back stack khi mở danh sách; test vỏ app |
| KB-1 | Đúng 4 thao tác trong onboarding, tổng ≤ 7 | 3 lần "Next" và 1 lần "Start drawing"; không có màn trung gian. Test giao diện đếm 4 lần chạm từ trang 1 tới `onFinished`. Phần ngoài feature (danh sách, Tạo, nét vẽ) thuộc ticket khác, kiểm tay (mục 4) |
| KB-1 | Không có nút hay cử chỉ bỏ qua | Không có nút Skip; vuốt chỉ đổi một trang; vuốt trái ở trang 4 không làm gì (pager hết trang). Test cây ngữ nghĩa không có nút nào ngoài nút đáy |
| KB-1 (đặc biệt) | Bấm "Next" nhanh liên tiếp: mỗi lần một trang; "Start drawing" hai lần mở danh sách một lần | `page` nằm ở ViewModel, mỗi lần bấm tăng đúng 1 từ giá trị hiện tại (không từ trang đang hiện), nên 3 lần bấm nhanh ở trang 1 tới trang 4, không lần nào nhảy hai trang (chạy thử mục 4.1). `onStartDrawing` có cờ `finishing`: lần bấm thứ hai bị bỏ. Câu hỏi 2 |
| KB-1 (đặc biệt) | Xoay, gập, mở máy gập: vẫn ở trang đó | `page` ở ViewModel (sống qua dựng lại activity); `PagerState` dựng lại từ `page` mỗi lần màn vào composition (không `rememberSaveable`). Test `ActivityScenario.recreate()` |
| KB-1 (đặc biệt) | Ra nền rồi quay lại khi app chưa bị đóng: vẫn ở trang đó | Không có gì phụ thuộc vòng đời; test `moveToState(CREATED)` rồi `RESUMED` |
| KB-1 (đặc biệt) | Mất mạng: popup chung | Không làm gì trong feature (ADR-0024); `screenNameOf` tự ra `onboarding` |
| KB-1 (đặc biệt) | Ghi đã xong lỗi: vẫn mở danh sách, không dừng, không báo lỗi, ghi log | `onStartDrawing` bắt `IOException` của kho, ghi `logger.error("Onboarding", ...)`, vẫn gửi `Finished` |
| KB-2 | Back ở trang 2 đến 4 về trang trước | `BackHandler(enabled = page > 0) { viewModel.onBack() }` |
| KB-2 | Back ở trang 1 thoát app, không đánh dấu xong | `BackHandler` tắt ở trang 1, Back đi tới activity; Onboarding là mục duy nhất của back stack nên activity kết thúc. Kho không bị ghi |
| KB-2 | Về trang trước rồi "Next" sang lại | Như trên |
| KB-2 | Vuốt trái ở 1 đến 3 như "Next", vuốt phải ở 2 đến 4 như Back | `HorizontalPager` nhận vuốt; pager dừng ở trang khác `page` thì màn gọi `viewModel.onPageSettled(p)` |
| KB-2 | Vuốt trái ở trang 4 không làm gì | Pager có 4 trang, không có trang thứ 5; không có xử lý vuốt nào gọi `onStartDrawing` |
| KB-2 | Đang vuốt dở: thẻ chưa đổi; quảng cáo trang mới hiện khi trang dừng hẳn | `NativeStepAd(step = pagerState.settledPage)` (đúng cách `:core:ads` hướng dẫn) |
| KB-3 | Mở lại sau khi app bị đóng hẳn: từ trang 1 | Trang không lưu trên máy; ViewModel mới bắt đầu `page = 0`. Câu hỏi 3 về trường hợp hệ thống khôi phục back stack sau khi đóng tiến trình |
| KB-3 | Lần mở thứ hai trở đi: không thẻ, nút đúng chỗ | Luật lần mở đầu của `NATIVE_ONBOARDING` (`firstOpenOnly = true`) nằm ở `:core:ads`; feature đọc `rememberNativeStepAdAllowed`, `false` thì không có khung (như `page-1-no-ad`). Nút ghim đáy bằng bố cục, không phụ thuộc thẻ |
| KB-3 | "Start drawing" ở lần mở sau: ghi xong, mở danh sách | Như KB-1 |
| KB-3 (đặc biệt) | Back ở trang 1 rồi mở lại ngay khi tiến trình còn sống: từ trang 1, thẻ vẫn hiện | Activity mới, back stack mới, ViewModel mới (`page = 0`); dấu lần mở đầu theo tiến trình của `:core:ads` |
| KB-4 | Thẻ dưới nội dung, trên nút, cách nút ≥ 24 dp; nhãn "Ad", nút quảng cáo viền xanh | Khung thẻ `Modifier.fillMaxWidth().height(NativeStepAdDefaults.height())`, lề hai bên 16 dp, rồi `Spacer(24.dp)` (`Spacing.lg`), rồi nút. Bố cục thẻ do `:core:ads` vẽ (câu hỏi 4 của spec) |
| KB-4 | Đổi trang: thẻ hiện quảng cáo khác | `NativeStepAd` đổi quảng cáo mỗi lần `step` đổi (OB-02, đã có test ở `:core:ads`); feature kiểm truyền `settledPage` làm `step` |
| KB-4 | Next mà trang sau chưa có quảng cáo: sang ngay | `onNext` không đọc gì của quảng cáo; không dùng `rememberNativeStepNextAdReady` |
| KB-4 | Nút đứng yên ở 4 trang, có hay không có quảng cáo | Nút nằm ngoài pager, trong cột cố định; khung thẻ cao cố định khi được phép. Test đo `boundsInWindow` của nút ở 4 trang và ở hai trạng thái thẻ |
| KB-4 | Chữ lớn nhất: thẻ cao thêm, nút vẫn cách ≥ 24 dp, không bị che hay đẩy ra | Khung theo `NativeStepAdDefaults.height()`; phần nội dung trang `weight(1f)` cuộn được; test `fontScale = 2f` |
| KB-4 | Không đồng ý, khóa tắt, không phải lần đầu: không thẻ, không khung, nội dung dùng chỗ đó. Được phép mà đang nạp hay lỗi: khung giữ chỗ và khung chờ | `adAllowed = rememberNativeStepAdAllowed(NATIVE_ONBOARDING)` ở Route; `false` thì không vẽ khung. `true` thì khung cố định; khung chờ do `NativeStepAd` vẽ. Câu hỏi 5 về lúc kho quảng cáo cạn. Khung chỉ có khi cửa sổ đủ cao (mục 3.1) |
| KB-4 | Không quảng cáo nào khác | Màn chỉ gọi `NativeStepAd`; bọc gốc màn bằng `InContentAds(listOf(AdPlacement.NATIVE_ONBOARDING))` để lớp nổi không hiện (MC-13). Không `AdSlot`, không `rememberShowFullScreenAd` |
| KB-5 | Đã xong: mở thẳng danh sách mọi lần sau | ViewModel đọc `completed == true` thì `Skip`; Route gọi `onFinished` một lần; `AppNavHost` thay đích bằng danh sách |
| KB-5 | Xóa dữ liệu hay cài lại: onboarding hiện lại | Khóa nằm trong DataStore của app, mất theo dữ liệu app; kiểm tay trên emulator (`fresh`) |
| KB-6 | Chế độ tối theo bản tối | Màu lấy từ `MaterialTheme`; screenshot `_dark` |
| KB-6 | 360 × 640: không cắt, không chồng, nút không bị che; cuộn được; hình co, thấp nhất 96 dp | Phần nội dung trang (hình, tiêu đề, mô tả, chấm) nằm trong `Column(Modifier.weight(1f).verticalScroll(...))`; hình minh họa `heightIn(min = 96.dp, max = 190.dp)` với `aspectRatio(300f / 190f)` khi đủ chỗ (đo bằng `BoxWithConstraints`). Screenshot `OnboardingScreen_page-2_small` (có thẻ, trang có mô tả dài nhất) |
| KB-6 | Chữ lớn nhất: tiêu đề, mô tả xuống dòng không ba chấm; "Start drawing" không cắt | Không `maxLines` cho tiêu đề, mô tả; nút không giới hạn dòng. Test `fontScale = 2f`, `isLineEllipsized` |
| KB-6 | Nút cao ≥ 48 dp | `PrimaryButton` của `:core:designsystem` cao tối thiểu 52 dp; test đo |
| KB-6 | Máy gập mở: một cột căn giữa, rộng tối đa 411 dp, nút ghim đáy | Cột gốc `widthIn(max = 411.dp)` căn giữa; screenshot `OnboardingScreen_page-1_unfolded` khung `w673dp-h841dp` (câu hỏi 8 của spec: không có ảnh thiết kế) |
| KB-7 | Cờ tắt: mở thẳng danh sách, không ghi xong | ViewModel theo dõi `FeatureFlag.ONBOARDING`; `false` thì `Skip` mà không ghi kho |
| KB-7 | Cờ bật lại: người chưa xong thấy onboarding lần mở sau, từ trang 1, không quảng cáo | Kho không bị ghi khi cờ tắt, nên lần sau `completed == false`; quảng cáo theo luật lần mở đầu của `:core:ads` |
| KB-7 | Cờ danh sách tắt: sau "Start drawing" (hay cờ onboarding tắt) vào màn mẫu | `AppNavHost` luôn mở `ProjectsDestination`; danh sách đã tự thay bằng màn mẫu khi cờ `PROJECTS` tắt (T-009). Test vỏ app nối hai đích giả |

Thiết kế tham chiếu: `features/onboarding/design/README.md`, các ảnh trong `design/screens/`: `OnboardingScreen_page-1_light`, `OnboardingScreen_page-1_dark`, `OnboardingScreen_page-2_light`, `OnboardingScreen_page-2_dark`, `OnboardingScreen_page-3_light`, `OnboardingScreen_page-3_dark`, `OnboardingScreen_page-4_light`, `OnboardingScreen_page-4_dark`, `OnboardingScreen_page-1-no-ad_light`, `OnboardingScreen_page-1-no-ad_dark`. Số liệu lấy từ `design/context/` cùng tên.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0003 (cờ là `Flow`), ADR-0008 (hệ thống thiết kế), ADR-0019 (log), ADR-0020 (screenshot theo thiết kế, máy gập), ADR-0024 (mạng), ADR-0029 (dữ liệu test cũ), ADR-0031 (viết lại câu khẳng định cũ), ADR-0043 (test emulator chỉ sau merge), ADR-0045 (quảng cáo qua `:core:ads`).

## 3. Giải pháp

### 3.1. Cách làm

**Module.** `:feature:onboarding`, gói `com.vgl.draw.animation.feature.onboarding`, `build.gradle.kts` chỉ áp dụng `template.android.feature`, `namespace`, cộng `implementation(project(":core:data"))` (DataStore dùng chung, như `:feature:sample`; core, đúng ADR-0001). `settings.gradle.kts` thêm `include(":feature:onboarding")`. `:app` thêm `implementation(project(":feature:onboarding"))`.

**Dữ liệu.** `data/OnboardingRepository.kt` (interface): `val completed: Flow<Boolean>` và `suspend fun markCompleted()`. `data/DataStoreOnboardingRepository.kt` (lớp `internal`, theo `DataStoreCounterRepository` của `:feature:sample`): khóa `booleanPreferencesKey("onboarding_completed")` trong `DataStore<Preferences>` của `:core:data`; luồng đọc theo đúng mẫu: `retryWhen` với `IOException` phát `emptyPreferences()` (tức `completed = false`) rồi chờ và đọc lại mãi (khoảng chờ tăng tới 30 giây). Chấp nhận: khi đọc lỗi, người đã xong có thể thấy lại onboarding ở lần mở đó (lỗi đọc rất hiếm, cùng tinh thần câu hỏi 9 của spec); `markCompleted` ném `IOException` ra ngoài để ViewModel bắt. Gắn bằng `di/OnboardingModule.kt` (`@Binds`). Câu hỏi 1 về chữ "DataStore riêng" của ticket.

**Trạng thái.** `OnboardingUiState` (sealed interface): `Loading` (chưa biết cờ hay kho), `Skip` (cờ tắt hoặc đã xong: Route gọi `onFinished`), `Pages(page: Int)` (0 đến 3). `OnboardingEffect.Finished` (một lần, qua `Channel(Channel.BUFFERED).receiveAsFlow()` như `ProjectsEffect`). Hằng `PAGE_COUNT = 4`, `LAST_PAGE = 3`.

**ViewModel.** `OnboardingViewModel(repository, featureFlags, analytics, logger)`:

- `uiState = combine(featureFlags.enabled(FeatureFlag.ONBOARDING), repository.completed, page) { on, done, p -> if (!on || done) Skip else Pages(p) }.stateIn(viewModelScope, WhileSubscribed(5_000), Loading)`, với `page: MutableStateFlow<Int>(0)`. Cờ được theo dõi suốt (ADR-0003): cờ tắt giữa lúc đang xem thì `Skip`, Route rời sang danh sách, không ghi kho. Kho đổi sang `true` sau `markCompleted` cũng ra `Skip`; Route bỏ qua `Skip` khi đã nhận `Finished` (cùng một lời gọi `onFinished`, xem Route).
- `onNext()`: `page.update { min(it + 1, LAST_PAGE) }`. `onBack()`: `page.update { max(it - 1, 0) }`. `onPageSettled(p)`: `page.value = p` (vuốt).
- `onboarding_page_view`: ghi trong ViewModel mỗi lần giá trị `page` đổi khi trạng thái là `Pages` (gồm trang 1 lúc màn hiện lần đầu, và khi quay lại trang trước), tham số `page` = `p + 1`. Cài bằng một luồng riêng trong `init`: `uiState.filterIsInstance<Pages>().map { it.page }.distinctUntilChanged().onEach { log }`, thu trong `viewModelScope` (không `WhileSubscribed`, để dựng lại activity khi xoay không ghi lại trang đang xem: ViewModel sống qua xoay, `distinctUntilChanged` giữ giá trị). Hằng `EVENT_PAGE_VIEW = "onboarding_page_view"`, `PARAM_PAGE = "page"`, `EVENT_COMPLETE = "onboarding_complete"` trong `companion object` (scripts/ads-plan.py đọc hằng `EVENT_`).
- `onStartDrawing()`: chỉ chạy khi trạng thái là `Pages(LAST_PAGE)` và `finishing == false`; đặt `finishing = true`, ghi `onboarding_complete`, `viewModelScope.launch { try { repository.markCompleted(); logger.info(TAG, "Completed") } catch (e: IOException) { logger.error(TAG, "Not marked as completed", e) }; effects.send(Finished) }`. Lần bấm thứ hai bị bỏ (ghi log `ignored`).
- Ghi log (thẻ `Onboarding`): trạng thái chính (`Skip` kèm lý do cờ tắt hay đã xong, `Pages` lần đầu), trang đổi, xong, lỗi ghi, bấm bị bỏ. Không ghi gì của người dùng.

**Màn hình.** `OnboardingScreen.kt`:

- `OnboardingRoute(onFinished: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel())`: thu `uiState` bằng `collectAsStateWithLifecycle`; `Skip` thì `LaunchedEffect(Unit) { finish() }`; thu `effects` trong `LaunchedEffect(Unit)`, `Finished` thì `finish()`. `finish()` là một hàm `remember` có cờ `finished` (`rememberSaveable { mutableStateOf(false) }`), gọi `onFinished` tối đa một lần dù `Skip` và `Finished` cùng tới. `adAllowed = rememberNativeStepAdAllowed(AdPlacement.NATIVE_ONBOARDING)`. Gọi `OnboardingScreen(page, adAllowed, onNext, onBack, onPageSettled, onStartDrawing)`. `Loading` và `Skip` vẽ nền `background` trống (không có vòng chờ: thường chỉ một hai khung hình).
- `OnboardingScreen(page: Int, adAllowed: Boolean, onNext, onBack, onPageSettled: (Int) -> Unit, onStartDrawing, modifier, stepAd: @Composable (step: Int, Modifier) -> Unit = { step, m -> NativeStepAd(AdPlacement.NATIVE_ONBOARDING, step = step, modifier = m) })`, không trạng thái ngoài `PagerState`:
  - `val pagerState = remember { PagerState(currentPage = page) { PAGE_COUNT } }` (không saveable; trang thật nằm ở ViewModel). Một hiệu ứng duy nhất nối pager với `page`, đã chạy thử với mọi khoảng cách giữa hai lần bấm (mục 4.1), viết đúng như sau:

    ```kotlin
    val currentOnPageSettled by rememberUpdatedState(onPageSettled)
    LaunchedEffect(page) {
        try {
            pagerState.animateScrollToPage(page)
        } catch (e: CancellationException) {
            // A drag stopped this scroll: keep watching. A new page cancels the effect itself.
            coroutineContext.ensureActive()
        }
        // From here only the user moves the pager.
        val settled = snapshotFlow {
            val still = !pagerState.isScrollInProgress && abs(pagerState.currentPageOffsetFraction) < 0.001f
            if (still) pagerState.currentPage else page
        }.first { it != page }
        currentOnPageSettled(settled)
    }
    ```

    Không dùng `settledPage` để cập nhật `page`: pager gán `settledPage` bằng `currentPage` mỗi khi một lần cuộn mới bắt đầu, nên bấm "Next" giữa lúc trượt làm mất lần bấm.
  - Nút ở trang 4 chỉ gọi `onStartDrawing` khi `pagerState.currentPage == LAST_PAGE` (trang 4 đã hiện quá nửa); bấm sớm hơn thì bỏ qua, để bấm nhanh không xong onboarding khi trang 4 chưa hiện.
  - `BackHandler(enabled = page > 0, onBack = onBack)`.
  - Bố cục (theo `context/OnboardingScreen_page-1_light.md` và `page-1-no-ad`): `InContentAds(listOf(NATIVE_ONBOARDING)) { Box(fillMaxSize, background) { Column(Modifier.align(TopCenter).widthIn(max = 411.dp).fillMaxSize()) { TopBar 48 dp với "n / 4" (`labelLarge`); BoxWithConstraints(Modifier.weight(1f)) { Column(Modifier.align(if (showAd) TopCenter else Center).verticalScroll(scrollState)) { HorizontalPager(verticalAlignment = Alignment.Top) { trang: Column(lề trên 4, hai bên 24, cách nhau 12) { hình minh họa, tiêu đề headlineSmall, mô tả bodyLarge } }; Spacer(12.dp); dãy chấm } }; if (showAd) Box(Modifier.padding(horizontal = Spacing.md).fillMaxWidth().height(NativeStepAdDefaults.height()).testTag(AD_FRAME)) { stepAd(pagerState.settledPage, Modifier.fillMaxSize()) }; Spacer(Spacing.lg); PrimaryButton (lề 16 dp, cao tối thiểu 52 dp sẵn có, không đặt `height`; `icon` trước chữ theo `onboardingButtonIcon(page)`); Spacer(20.dp) (chân trang của thiết kế cao 96 = 24 + 48 + 24, nút thật cao 52) } } }`. Lề hệ thống do `NavHost` của vỏ app lo (`safeDrawingPadding`).
  - **Cửa sổ thấp (điện thoại xoay ngang, chia đôi màn hình):** `showAd = adAllowed && maxHeight >= NativeStepAdDefaults.height() + 240.dp`, với `maxHeight` là chiều cao của cả màn (một `BoxWithConstraints` ở gốc) và 240 dp = thanh trên 48 + nội dung tối thiểu 96 + khoảng cách 24 + nút 52 + lề đáy 20. Không đủ chỗ thì không có khung thẻ và bố cục như `page-1-no-ad`: thiếu luật này, thẻ đẩy nút ra khỏi màn và người dùng không xong được onboarding. Khung 360 × 640 dọc, kể cả cỡ chữ gấp đôi (thẻ 270 dp), vẫn có thẻ.
  - Trang đổi thì cột cuộn về đầu: `LaunchedEffect(pagerState.currentPage) { scrollState.scrollTo(0) }`, vì bốn trang dùng chung một vị trí cuộn.
  - Vùng trang theo frame "Page (pager)" của context: hình, tiêu đề, mô tả, rồi "Page dots" (62 × 8 dp, chấm cách nhau 6 dp; chấm hiện tại `primary`, chấm khác `surfaceContainerHighest`; số đo từ context) cách mô tả 12 dp, cùng một khối. Dãy chấm đứng yên khi vuốt (nằm dưới `HorizontalPager`, không trong trang), nhưng vẫn trong khối vùng trang, không sát thẻ. Có thẻ: khối căn trên (page-1: vùng trang y=76, chấm y=386, sau đó khoảng trống tới thẻ y=545). Không thẻ: khối căn giữa vùng còn lại (page-1-no-ad: vùng trang y=276, chấm y=586). Hình minh họa cao `(maxHeight − 128.dp).coerceIn(96.dp, 190.dp)` (`maxHeight` của `BoxWithConstraints`; 128 dp = 318 − 190, phần chữ, chấm và khoảng cách của thiết kế), rộng theo tỷ lệ 300 : 190; chữ dài hơn (cỡ chữ lớn) thì khối cuộn.
  - `testTag`: `onboarding_screen` (gốc), `onboarding_content` (cột cuộn), `onboarding_pager`, `onboarding_page_indicator`, `onboarding_ad_frame`, `onboarding_button`, `onboarding_title_$page`, `onboarding_illustration_$page`.
- `OnboardingIllustrations.kt`: 4 hình minh họa vẽ bằng Compose `Canvas`/`Box` theo số liệu của `context/OnboardingScreen_page-N_light.md` (khung 300 × 190, màu vai trò của bảng mục 2 của context: `surfaceContainer`, `secondary`, `primary`...). Trang 4 dùng icon `cloud_done` 48 dp và `save` 28 dp (vector `ic_cloud_done.xml`, `ic_save.xml`). Ô giấy dùng `AppTheme.colors.canvas`; vòng tròn của trang 2 dùng `onionPrevious`, `onCanvas`, `onionNext` của `AppTheme.colors`.
- Chữ: `onboarding_page_counter` (`%1$d / %2$d`, `translatable="false"`), 4 tiêu đề, 4 mô tả, `onboarding_next` "Next", `onboarding_start` "Start drawing", theo bảng chữ của thiết kế; bản tiếng Việt cùng tên ở `values-vi` (bản dịch AI đề xuất, câu hỏi 7).

**Icon.** `Icons.AutoMirrored.Rounded.ArrowForward` có trong bộ icon lõi đi kèm `material3` (dự án mới dùng `Icons.Rounded.Delete`, `Edit` của bộ này, chưa dùng bản `AutoMirrored`; lần chạy thử `assembleStagingRelease` ở mục 4.1 biên dịch đúng lời gọi này; không thêm thư viện). Icon không có mô tả trợ năng riêng (`PrimaryButton` đặt `contentDescription = null`; chữ của nút đã đủ nghĩa). `brush`, `cloud_done`, `save` không có trong bộ lõi: vector drawable trong `res/drawable/` của feature, theo cách T-009 làm (`viewportWidth/Height = 960`, `<group android:translateY="960">`, `fillColor` `@android:color/white`), `pathData` từ SVG Material Symbols Rounded (Apache 2.0, `https://fonts.gstatic.com/s/i/short-term/release/materialsymbolsrounded/<tên>/default/24px.svg`, tải ngày 2026-12-03, trả 200), dán sẵn vì phiên không gọi máy chủ ngoài:

- `brush` (`ic_brush.xml`):
  `M240-120q-45 0-89-22t-71-58q26 0 53-20.5t27-59.5q0-50 35-85t85-35q50 0 85 35t35 85q0 66-47 113t-113 47Zm0-80q33 0 56.5-23.5T320-280q0-17-11.5-28.5T280-320q-17 0-28.5 11.5T240-280q0 23-5.5 42T220-202q5 2 10 2h10Zm230-160L360-470l358-358q11-11 27.5-11.5T774-828l54 54q12 12 12 28t-12 28L470-360Zm-190 80Z`
- `cloud_done` (`ic_cloud_done.xml`):
  `m413-395-56-56q-12-12-28-12t-28 12q-12 12-12 28.5t12 28.5l85 86q12 12 28 12t28-12l169-169q12-12 12-29t-12-29q-12-12-29-12t-29 12L413-395ZM260-160q-91 0-155.5-63T40-377q0-78 47-139t123-78q25-92 100-149t170-57q117 0 198.5 81.5T760-520q69 8 114.5 59.5T920-340q0 75-52.5 127.5T740-160H260Zm0-80h480q42 0 71-29t29-71q0-42-29-71t-71-29h-60v-80q0-83-58.5-141.5T480-720q-83 0-141.5 58.5T280-520h-20q-58 0-99 41t-41 99q0 58 41 99t99 41Zm220-240Z`
- `save` (`ic_save.xml`):
  `M200-120q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h447q16 0 30.5 6t25.5 17l114 114q11 11 17 25.5t6 30.5v447q0 33-23.5 56.5T760-120H200Zm560-526L646-760H200v560h560v-446ZM565-275q35-35 35-85t-35-85q-35-35-85-35t-85 35q-35 35-35 85t35 85q35 35 85 35t85-35ZM280-560h280q17 0 28.5-11.5T600-600v-80q0-17-11.5-28.5T560-720H280q-17 0-28.5 11.5T240-680v80q0 17 11.5 28.5T280-560Zm-80-86v446-560 114Z`

**Điều hướng.** `navigation/OnboardingNavigation.kt`: `@Serializable data object OnboardingDestination`, `fun NavGraphBuilder.onboardingScreen(onFinished: () -> Unit)`, gọi `composable<OnboardingDestination>(enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None })` để người đã xong onboarding không thấy hiệu ứng chuyển cảnh qua một màn trống (câu hỏi 9). `AppNavHost`:

- Loading xong: `navigate(OnboardingDestination) { popUpTo<LoadingDestination> { inclusive = true } }` (thay cho `ProjectsDestination`).
- `screens.onboarding(this, OnboardingCallbacks(onFinished = { navController.navigate(ProjectsDestination) { popUpTo<OnboardingDestination> { inclusive = true }; launchSingleTop = true } }))`. Gọi từ `LaunchedEffect` của Route, trên luồng chính (effect thu trong `LaunchedEffect`, không qua `Dispatchers` khác).
- `AppScreens` thêm `val onboarding: NavGraphBuilder.(OnboardingCallbacks) -> Unit = { onboardingScreen(onFinished = it.onFinished) }` và `data class OnboardingCallbacks(val onFinished: () -> Unit)` cạnh `ProjectsCallbacks`. KDoc của `AppNavHost` cập nhật luồng.
- `showsNavigationBar(route, lessonsEnabled)` (`AppNavigationBar.kt`) chỉ trả `true` khi `route == ProjectsDestination::class.qualifiedName`, nên Onboarding không có thanh điều hướng hay cột bên mà không sửa file này; test `onboarding_hasNoNavigationBar` khóa điều đó.

**Test vỏ app với đích giả.** `AppNavHostTest` và `AppNavHostFoldTest` dựng `AppNavHost` với `AppScreens` giả; sau plan, `AppScreens` có thêm trường `onboarding` mà mặc định là Route thật (cần Hilt), nên `AppScreens` giả của hai lớp này (`fakeScreens` ở `AppNavHostTest`, `screens` ở `AppNavHostFoldTest`) thêm đích giả `composable<OnboardingDestination> { Box(Modifier.fillMaxSize().testTag(ONBOARDING)); if (onboardingSkips.value) LaunchedEffect(Unit) { onboardingFinishes++; callbacks.onFinished() } }`, với `onboardingSkips` mặc định `true` để các test cũ đi qua onboarding thẳng tới danh sách như hôm nay (ADR-0029: dữ liệu test cũ chưa có phần plan thêm; câu khẳng định không đổi, mục 3.5). Test mới đặt `onboardingSkips = false` và có nút giả `FAKE_START` gọi `onFinished`.

**Kịch bản emulator và test emulator có sẵn.** Bản staging bật sẵn cờ onboarding (`StagingFeatureFlagsModule`), nên sau plan mỗi lần cài mới đi qua onboarding trước danh sách. Ba tệp kịch bản có sẵn (`T-009`, `T-011`, `T-024`) chờ `projects_screen` sau `fresh`. Trong mỗi tệp: ở hai dòng `wait id=projects_screen | text="Continue to app" ...` đầu tiên, đổi `id=projects_screen` thành `id=onboarding_screen`; dòng `wait id=projects_screen 30` ngay sau `tap_if text="Continue to app" ...` thay bằng `wait id=onboarding_screen 30`, rồi ba lần cặp `tap id=onboarding_button` và `wait text="<n> / 4" 10` (n = 2, 3, 4), rồi `tap id=onboarding_button`, rồi `wait id=projects_screen 30`. Các dòng sau đó giữ nguyên (T-009 vẫn kiểm Back ở danh sách đóng app; T-024 vẫn `expect_no id=loading_screen`). `AppLaunchTest` (emulator, `main-guard`) chờ `projects_screen`: đổi điều kiện chờ thành "có `onboarding_screen` hoặc `projects_screen`" (màn bắt đầu của app bây giờ là một trong hai tùy cờ); đây là viết lại câu khẳng định theo ADR-0031 (mục 3.5).

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `settings.gradle.kts` | Thêm `include(":feature:onboarding")` |
| Tạo | `feature/onboarding/build.gradle.kts` | Plugin `template.android.feature`, `namespace = "com.vgl.draw.animation.feature.onboarding"`, `implementation(project(":core:data"))` |
| Tạo | `feature/onboarding/consumer-rules.pro` | Chép từ `:feature:sample`; không cần luật R8 riêng (`assembleStagingRelease` qua khi chạy thử, mục 4.1) |
| Tạo | `feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingUiState.kt` | `OnboardingUiState`, `OnboardingEffect`, `PAGE_COUNT`, `LAST_PAGE` |
| Tạo | `feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingViewModel.kt` | Mục 3.1, ViewModel |
| Tạo | `feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreen.kt` | `OnboardingRoute`, `OnboardingScreen`, thanh trên, dãy chấm, nút, `OnboardingTestTags` |
| Tạo | `feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingPages.kt` | Bảng 4 trang: chuỗi tiêu đề, mô tả, hình minh họa |
| Tạo | `feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingIllustrations.kt` | 4 hình minh họa vẽ bằng Compose theo context |
| Tạo | `feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/data/OnboardingRepository.kt` | Interface |
| Tạo | `feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/data/DataStoreOnboardingRepository.kt` | Lớp `internal`, khóa `onboarding_completed` |
| Tạo | `feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/di/OnboardingModule.kt` | `@Binds` repository |
| Tạo | `feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/navigation/OnboardingNavigation.kt` | `OnboardingDestination`, `onboardingScreen(onFinished)` |
| Tạo | `feature/onboarding/src/main/res/values/strings.xml` | Chữ theo bảng chữ thiết kế (không có chuỗi mô tả icon) |
| Tạo | `feature/onboarding/src/main/res/values-vi/strings.xml` | Bản tiếng Việt cùng tên (câu hỏi 7) |
| Tạo | `feature/onboarding/src/main/res/drawable/ic_brush.xml` | Vector `brush` |
| Tạo | `feature/onboarding/src/main/res/drawable/ic_cloud_done.xml` | Vector `cloud_done` |
| Tạo | `feature/onboarding/src/main/res/drawable/ic_save.xml` | Vector `save` |
| Tạo | `feature/onboarding/src/test/resources/robolectric.properties` | Như `:feature:sample` |
| Tạo | `feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/MainDispatcherRule.kt` | Chép từ `:feature:sample` |
| Tạo | `feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/FakeOnboardingRepository.kt` | Kho giả: `MutableStateFlow<Boolean>`, đếm số lần ghi, cờ ném `IOException` khi ghi |
| Tạo | `feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/Fakes.kt` | `FakeFeatureFlags` (một `MutableStateFlow<Boolean>` cho `ONBOARDING`, đổi được giữa chừng) và `RecordingAnalytics` (danh sách `AnalyticsEvent` đã ghi), `internal`, dùng chung cho `OnboardingViewModelTest` và `OnboardingRouteTest` (bản ở `:feature:sample`, `:feature:loading` là `private`, không dùng lại được) |
| Tạo | `feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingButtonIconTest.kt` | `onboardingButtonIcon` |
| Tạo | `feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingViewModelTest.kt` | Unit test mục 4 |
| Tạo | `feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreenTest.kt` | Test giao diện Robolectric mục 4 |
| Tạo | `feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingRouteTest.kt` | Route với ViewModel thật và kho giả: `onFinished` một lần, dựng lại activity, ra nền |
| Tạo | `feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreenScreenshotTest.kt` | Screenshot test mục 4 |
| Tạo | `feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/data/DataStoreOnboardingRepositoryTest.kt` | Kho thật trên DataStore tệp tạm (`TemporaryFolder`) |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-1_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-1_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-2_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-2_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-3_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-3_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-4_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-4_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-1-no-ad_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-1-no-ad_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-2_small.png` | Ảnh chuẩn mới, khung 360 × 640, có thẻ |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-4_fontscale2_small.png` | Ảnh chuẩn mới, khung 360 × 640, `fontScale = 2f`, có thẻ |
| Tạo | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-1_unfolded.png` | Ảnh chuẩn mới, khung `w673dp-h841dp` |
| Tạo | `docs/features/onboarding/design/review/OnboardingScreen_page-1_light_compare.png` | Do `scripts/design-compare.sh onboarding` sinh |
| Tạo | `docs/features/onboarding/design/review/OnboardingScreen_page-1_dark_compare.png` | Do `scripts/design-compare.sh onboarding` sinh |
| Tạo | `docs/features/onboarding/design/review/OnboardingScreen_page-2_light_compare.png` | Do `scripts/design-compare.sh onboarding` sinh |
| Tạo | `docs/features/onboarding/design/review/OnboardingScreen_page-2_dark_compare.png` | Do `scripts/design-compare.sh onboarding` sinh |
| Tạo | `docs/features/onboarding/design/review/OnboardingScreen_page-3_light_compare.png` | Do `scripts/design-compare.sh onboarding` sinh |
| Tạo | `docs/features/onboarding/design/review/OnboardingScreen_page-3_dark_compare.png` | Do `scripts/design-compare.sh onboarding` sinh |
| Tạo | `docs/features/onboarding/design/review/OnboardingScreen_page-4_light_compare.png` | Do `scripts/design-compare.sh onboarding` sinh |
| Tạo | `docs/features/onboarding/design/review/OnboardingScreen_page-4_dark_compare.png` | Do `scripts/design-compare.sh onboarding` sinh |
| Tạo | `docs/features/onboarding/design/review/OnboardingScreen_page-1-no-ad_light_compare.png` | Do `scripts/design-compare.sh onboarding` sinh |
| Tạo | `docs/features/onboarding/design/review/OnboardingScreen_page-1-no-ad_dark_compare.png` | Do `scripts/design-compare.sh onboarding` sinh |
| Tạo | `docs/features/onboarding/design/review/summary.md` | Do `scripts/design-compare.sh onboarding` sinh |
| Sửa | `app/build.gradle.kts` | `implementation(project(":feature:onboarding"))` |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavHost.kt` | Loading sang Onboarding, Onboarding sang danh sách, `AppScreens.onboarding`, `OnboardingCallbacks`, KDoc |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavHostTest.kt` | Đích giả Onboarding trong `fakeScreens` (dữ liệu, ADR-0029) và test mới mục 4 |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavHostFoldTest.kt` | Đích giả Onboarding bỏ qua thẳng trong biến `screens` của lớp này (dữ liệu, ADR-0029); không thêm câu khẳng định |
| Sửa | `app/src/androidTest/kotlin/com/vgl/draw/animation/AppLaunchTest.kt` | Điều kiện chờ: `onboarding_screen` hoặc `projects_screen` (mục 3.5) |
| Sửa | `app/src/deviceScenarios/T-009-danh-sach-du-an.txt` | Đi qua onboarding sau `fresh` trước khi chờ danh sách |
| Sửa | `app/src/deviceScenarios/T-011-tao-du-an.txt` | Như trên; `timeout` từ 150 lên 180 (thêm khoảng 8 bước, bằng T-009 và T-024) |
| Sửa | `app/src/deviceScenarios/T-024-mo-app-tu-choi-dong-y.txt` | Như trên |
| Sửa | `scripts/device-scenario.py` | Ngân sách mặc định của kịch bản emulator thành 1100 giây (tổng các tệp: 1040 giây) |
| Sửa | `scripts/device-session.sh` | Ngân sách mặc định của kịch bản emulator thành 1100 giây (tổng các tệp: 1040 giây) |
| Sửa | `docs/ops/test-sessions.md` | Ngân sách mặc định của kịch bản emulator thành 1100 giây (tổng các tệp: 1040 giây) |
| Tạo | `app/src/deviceScenarios/T-015-onboarding.txt` | Kịch bản emulator mục 4 |

Không sửa `StagingFeatureFlagsModule` (cờ đã bật sẵn), `FeatureFlag.kt` (cờ đã có), `AdPlacement.kt` (vị trí đã có), `docs/remote-config-keys.md` (khóa `is_show_native_onboarding` đã có, sinh từ `AdPlacement`). Đã tìm nơi đọc `AppScreens` (`grep -rn "AppScreens(" app/src`): chỉ `AppNavHost.kt`, `AppNavHostTest.kt`, `AppNavHostFoldTest.kt`, đều trong bảng. `MainActivity` gọi `AppNavHost` với `AppScreens()` mặc định nên không đổi.

Nơi khác đọc file mà plan sửa (`grep -rn` theo tên file trong `scripts/ .github/ */src/test`):

- `settings.gradle.kts`: `app/src/test/kotlin/com/vgl/draw/animation/network/NetworkDialogLanguageTest.kt`, `core/ads/src/test/kotlin/com/vgl/draw/animation/core/ads/AdsTestThemeMatchTest.kt`, `core/designsystem/src/test/kotlin/com/vgl/draw/animation/core/designsystem/BrandTaglineLanguageTest.kt`, `feature/loading/src/test/kotlin/com/vgl/draw/animation/feature/loading/LoadingScreenLanguageTest.kt` chỉ tìm thư mục gốc của repo bằng việc file có tồn tại; `.github/workflows/pr-check.yml` chỉ dùng tên file trong bộ lọc đường dẫn; `scripts/tests/run.sh` đọc các dòng `include("...")` để kiểm module nằm dưới `UI_PATHS` của `scripts/ui-test-needed.sh`, và `feature/` có trong `UI_PATHS`. Plan chỉ thêm một dòng `include`: không ảnh hưởng.
- `scripts/device-scenario.py`, `scripts/device-session.sh`, `docs/ops/test-sessions.md` (chỉ đổi con số mặc định của `DEVICE_SCENARIOS_BUDGET` ở chú thích, code và tài liệu): `.github/workflows/device-session.yml`, `app/src/test/kotlin/com/vgl/draw/animation/network/NetworkDialogHostTest.kt`, `app/src/test/kotlin/com/vgl/draw/animation/ui/UiAutomatorTagsTest.kt`, `scripts/tests/fake-adb` chỉ nhắc tên file; `scripts/tests/run.sh` đặt ngân sách riêng trong từng test. Job của `device-session.yml` có 50 phút, trần ngân sách là 1600 giây (ADR-0032/L1). Không ảnh hưởng.
- `app/build.gradle.kts`: `scripts/setup-check.sh` đọc `ASSETS_BASE_URL` và `applicationId`; `scripts/release.sh` (không chạm, ADR-0049) và `scripts/ui-test-verdict.sh` đọc `applicationId`, `versionCode`, `versionName`; `app/src/test/kotlin/com/vgl/draw/animation/ProductionPropertiesTest.kt` chỉ đọc khối `productFlavors`; `scripts/tests/run.sh` mô phỏng bộ lọc đường dẫn. Plan chỉ thêm một dòng `implementation` trong khối `dependencies`: không ảnh hưởng.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: `FeatureFlag.ONBOARDING` (`feature_onboarding_enabled`, đã có, mặc định tắt, staging bật sẵn). ViewModel theo dõi suốt; tắt thì rời sang danh sách, không ghi kho.
- Quảng cáo: `native_onboarding` (`AdPlacement.NATIVE_ONBOARDING`, `NATIVE_STEP`, `firstOpenOnly = true`, đã có, khóa `is_show_native_onboarding`), qua `NativeStepAd`, `rememberNativeStepAdAllowed`, `NativeStepAdDefaults.height()` và `InContentAds` của `:core:ads`. Không vị trí nào khác. Điểm chặn 1 (đặt vị trí quảng cáo lên màn).
- Sự kiện phân tích: `onboarding_page_view` (tham số `page` 1 đến 4) và `onboarding_complete` (không tham số), đúng spec mục 6. Điểm chặn 4.
- Dữ liệu trên máy: khóa DataStore mới `onboarding_completed` (Boolean) trong DataStore dùng chung; khóa mới, không chuyển đổi dữ liệu cũ (không chạm điểm chặn 9).
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. Dùng thư viện đã có trên classpath của feature qua `template.android.feature`: Compose foundation (`HorizontalPager`, `PagerState`), `activity-compose` (`BackHandler`), material3 và bộ icon lõi (`Icons.AutoMirrored.Rounded.ArrowForward`), Hilt; DataStore Preferences qua `implementation(project(":core:data"))` như `:feature:sample` (đã kiểm `PagerState(currentPage) { n }`, `BackHandler`, `HorizontalPager` biên dịch được trong test của `:feature:sample`, mục 4.1).

### 3.4. Phương án dự phòng

Không có. Cách nối pager với `page` đã chạy thử với bấm nhanh, Back, vuốt và kéo ngược (mục 4.1).

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Loading xong mở thẳng danh sách dự án | Loading xong mở Onboarding; Onboarding bỏ qua (cờ tắt, đã xong) hay xong thì mở danh sách | `AppNavHostTest.loadingFinished_opensProjects`, `backOnProjects_finishesActivity`, `recreate_keepsProjectsScreen`, `projectsFlagOff_opensSample`, `projectsFlagOnAfterDisabled_staysOnSample`, các test thanh điều hướng, lề, Tạo dự án; `AppNavHostFoldTest` | Giữ mọi câu khẳng định. Chỉ thêm đích giả Onboarding bỏ qua thẳng vào `fakeScreens` (ADR-0029, dữ liệu test chưa có trường `onboarding` mà plan thêm); test vẫn kiểm Loading > danh sách khi onboarding bỏ qua |
| `AppScreens` có 4 trường | Thêm trường `onboarding` và `OnboardingCallbacks` | Hai lớp trên | Như trên |
| Màn bắt đầu sau Loading trên emulator là danh sách | Bản staging (cờ bật) cài mới thì là onboarding | `AppLaunchTest.appStarts_andReachesStartScreen` (chờ `projects_screen`) | Câu mới (ADR-0031): chờ tới khi `onAllNodesWithTag("onboarding_screen")` hoặc `onAllNodesWithTag("projects_screen")` có node; ý định giữ nguyên "app khởi động và tới màn bắt đầu"; đối chứng: tag sai thì hết giờ chờ |
| Kịch bản emulator `T-009`, `T-011`, `T-024` sau `fresh` chờ thẳng danh sách | Đi qua 4 trang trước | Ba tệp kịch bản | Thêm bước đi qua onboarding trước dòng chờ danh sách; các dòng kiểm sau đó giữ nguyên |

`scripts/existing-tests.py` (chạy ngày 2026-12-03 trên bản plan có `AppNavHost.kt` và `AppNavigationBar.kt`): 24 test có sẵn dùng tên của các file đó; nhóm "Cần xem trước": 0; nhóm "Nên xem": 4, xét từng test:

- `AppNavHostTest.recreate_keepsNewProjectScreen`: đi Loading > danh sách > Tạo dự án qua `fakeScreens`; có đích giả Onboarding bỏ qua thẳng thì đường đi như cũ. Giữ câu khẳng định (dòng đầu của bảng).
- `AppNavigationBarTest.showsNavigationBar_onlyWhenLessonsEnabledOnTopLevelRoute`: plan không sửa `showsNavigationBar`. Giữ.
- `ScreenNameTest.reportedScreen_nullBeforeFirstEntryAndOnLoading`: kiểm `reportedScreenOf`, plan không sửa; route mới cho tên `onboarding` theo cùng luật. Giữ.
- `NetworkDialogControllerTest.sameScreenReportedAgain_keepsDialogAndRecordsNothing`: kiểm bộ điều khiển popup mạng, không đọc luồng điều hướng. Giữ.

17 test còn lại chỉ dùng tên mà plan không nêu (`--all`), không kiểm luồng sau Loading.

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-1, trang 1 hiện khi bắt đầu | Unit test | `OnboardingViewModelTest.flagOnNotCompleted_showsFirstPage`: cờ `true`, kho `false` thì `Pages(0)` |
| KB-1, Next sang đúng trang | Unit test | `OnboardingViewModelTest.next_movesOnePage_upToLast`: 4 lần `onNext` cho `Pages(1)`, `Pages(2)`, `Pages(3)`, `Pages(3)` |
| KB-1, Next nhanh mỗi lần một trang | Compose UI test | `OnboardingScreenTest.fastNextTaps_eachMovesOnePage`: màn giữ trạng thái `page` trong test như Route, `mainClock.autoAdvance = false`. Với mỗi khoảng cách 0, 48, 96, 160, 240, 400 ms: 3 lần chạm `onboarding_button`, rồi chạy thêm 1.600 ms. Mỗi ca: "4 / 4", `onNext` gọi 3 lần, và trang 4 nằm giữa pager (`positionInRoot().x` của `onboarding_illustration_3` như khi mở thẳng `page = 3`, sai số 1 px). Chạy đồng hồ từng khung hình, gọi `waitForIdle()` trước và sau mỗi `mainClock.advanceTimeByFrame()`: thiếu bước này thì thay đổi `page` không tới màn và test cho kết quả sai (mục 4.1). Đối chứng: cập nhật `page` từ `settledPage` thì đỏ |
| KB-2, Next rồi Back ngay | Compose UI test | `OnboardingScreenTest.nextThenBack_returnsToSamePage`: cùng cách chạy đồng hồ và các khoảng cách trên; chạm "Next" rồi gọi Back: "1 / 4", trang 1 nằm giữa pager |
| KB-2, kéo ngược giữa lúc trượt | Compose UI test | `OnboardingScreenTest.dragBackWhileSliding_counterMatchesPage`: cùng cách chạy đồng hồ; chạm "Next", chờ 0, 48, 96 ms, `swipeRight()` trên pager, chạy tới khi dừng: số trang trên thanh trên đúng với trang nằm giữa pager |
| KB-1, bấm nhanh không xong khi trang 4 chưa hiện | Compose UI test | `OnboardingScreenTest.startDrawing_ignoredUntilLastPageShows`: ở trang 3, chạm "Next" rồi chạm ngay lần nữa: `onStartDrawing` chưa gọi; trang dừng rồi chạm: gọi 1 lần |
| KB-1, Next nhanh với ViewModel thật | Compose UI test | `OnboardingRouteTest.fastNextTaps_reachLastPageOnePerTap`: Route với ViewModel thật, `mainClock.autoAdvance = false`, 3 lần chạm `onboarding_button` cách 160 ms (chạy đồng hồ như dòng trên), rồi chạy thêm 1.600 ms: "4 / 4", `onFinished` chưa gọi; 2 lần chạm thì "3 / 4" (đối chứng: không lần nào nhảy hai trang) |
| KB-1, chữ đổi theo trang | Compose UI test | `OnboardingScreenTest.eachPage_showsTextsOfDesign`: với `page` 0 đến 3, có "n / 4", tiêu đề và mô tả đúng bảng chữ (chuỗi tiếng Anh nguyên văn trong test), nút "Next" ở 0 đến 2 và "Start drawing" ở 3 |
| KB-1, icon nút | Unit test và screenshot test | `OnboardingButtonIconTest.arrowOnFirstThreePages_brushOnLast`: `onboardingButtonIcon(0..2) == Arrow`, `onboardingButtonIcon(3) == Brush`. Màn dùng đúng hàm này; icon và vị trí trước chữ thấy trên ảnh chuẩn `OnboardingScreen_page-1_light` (mũi tên) và `OnboardingScreen_page-4_light` (cây cọ), so với ảnh thiết kế qua `scripts/design-compare.sh onboarding` |
| KB-1, Start drawing ghi xong rồi mở danh sách | Unit test | `OnboardingViewModelTest.startDrawing_marksCompletedThenFinishes`: kho ghi một lần, rồi một `Finished`; thứ tự: `markCompleted` trả về trước khi `Finished` tới (kho giả ghi lại thứ tự) |
| KB-1, Start drawing chỉ ở trang cuối | Unit test | `OnboardingViewModelTest.startDrawing_onOtherPage_ignored`: `Pages(1)` gọi `onStartDrawing`: không ghi, không `Finished` |
| KB-1, Start drawing hai lần | Unit test | `OnboardingViewModelTest.startDrawingTwice_finishesOnce`: hai lần gọi liên tiếp: kho ghi 1 lần, đúng 1 `Finished` |
| KB-1, Start drawing hai lần ở vỏ app | Compose UI test | `AppNavHostTest.onboardingFinishedTwice_oneProjectsEntry`: nút giả gọi `onFinished` hai lần liền trong cùng một lần chạy trên luồng UI; có `PROJECTS`; một lần Back thì `activity.isFinishing` (có hai mục danh sách thì Back chỉ bỏ mục trên, activity chưa kết thúc: đó là đối chứng) |
| KB-1, Loading mở Onboarding | Compose UI test | `AppNavHostTest.loadingFinished_opensOnboarding` (`onboardingSkips = false`): có `ONBOARDING`, không có `PROJECTS` |
| KB-1, xong thì mở danh sách và Back thoát app | Compose UI test | `AppNavHostTest.onboardingFinished_opensProjects_backFinishes`: chạm `FAKE_START`, có `PROJECTS`, không `ONBOARDING`; Back thì `activity.isFinishing` |
| KB-1, onboarding không có thanh điều hướng | Compose UI test | `AppNavHostTest.onboarding_hasNoNavigationBar` (`lessonsEnabled = true`): không có tag thanh điều hướng khi ở Onboarding |
| KB-1, đúng 4 thao tác | Compose UI test | `OnboardingRouteTest.fourTaps_finish`: Route với ViewModel thật, cờ bật, kho giả: 3 lần chạm "Next" và 1 lần "Start drawing" (chờ rảnh giữa các lần) thì `onFinished` gọi 1 lần; trước lần chạm thứ 4 chưa gọi |
| KB-1, không có lối bỏ qua | Compose UI test | `OnboardingScreenTest.noSkip_onlyBottomButtonClickable`: trên mỗi trang, `onAllNodes(hasClickAction())` chỉ gồm `onboarding_button` (thẻ giả không có hành động chạm) |
| KB-1, xoay máy giữ trang | Compose UI test | `OnboardingRouteTest.recreate_keepsPage`: theo helper của `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/create/NewProjectRouteTest.kt`: `createAndroidComposeRule<ComponentActivity>()`, một lambda `content` cố định gọi `OnboardingRoute(onFinished = ..., viewModel = viewModel)` với cùng một ViewModel do test giữ (giống ViewModel sống qua dựng lại); `scenario.onActivity { it.setContent(content = content) }` lúc đầu và lại sau mỗi `scenario.recreate()`. Tới trang 3 ("3 / 4"), `recreate()`: vẫn "3 / 4", `onFinished` chưa gọi. Đối chứng: trước khi bấm là "1 / 4"; nếu `page` để trong `remember` của màn thay vì ViewModel thì sau `recreate()` về "1 / 4" và test đỏ |
| KB-1, ra nền rồi quay lại giữ trang | Compose UI test | `OnboardingRouteTest.backgroundThenResume_keepsPage`: tới trang 2, `moveToState(CREATED)` rồi `RESUMED`: vẫn "2 / 4", không `onFinished` |
| KB-1, mất mạng | Không có test riêng | Không có mã trong feature (ADR-0024); popup chung đã có test ở `:app` |
| KB-1, ghi xong lỗi vẫn đi tiếp | Unit test | `OnboardingViewModelTest.markCompletedFails_stillFinishes_logsError`: kho ném `IOException`: vẫn một `Finished`, `RecordingAppLogger` có dòng lỗi thẻ `Onboarding`, không ném ra |
| KB-2, Back về trang trước | Unit test | `OnboardingViewModelTest.back_movesOnePage_notBelowFirst` |
| KB-2, Back ở trang 2 đến 4 trên màn | Compose UI test | `OnboardingScreenTest.systemBack_onPage3_callsOnBack`: `onBackPressedDispatcher.onBackPressed()` gọi `onBack` một lần, activity không kết thúc |
| KB-2, Back ở trang 1 thoát, không ghi xong | Compose UI test | `OnboardingRouteTest.backOnFirstPage_finishesActivity_notCompleted`: `activity.isFinishing`, kho giả 0 lần ghi |
| KB-2, vuốt trái/phải | Compose UI test | `OnboardingScreenTest.swipeLeft_nextPage_swipeRight_previous`: `performTouchInput { swipeLeft() }` trên `onboarding_pager` thì `onPageSettled(1)`; `swipeRight()` thì `onPageSettled(0)` |
| KB-2, vuốt trái ở trang 4 không làm gì | Compose UI test | `OnboardingScreenTest.swipeLeftOnLastPage_nothing`: `page = 3`, vuốt trái: vẫn "4 / 4", `onStartDrawing` không gọi |
| KB-2, thẻ đổi khi trang dừng hẳn | Compose UI test | `OnboardingScreenTest.stepAd_receivesSettledPage`: `stepAd` giả ghi `step` nhận được; giữa lúc vuốt (`swipeLeft` có `durationMillis`, `mainClock.autoAdvance = false`, chạy nửa đường) `step` cuối vẫn 0; sau khi rảnh là 1 |
| KB-3, mở lại từ trang 1 | Unit test | `OnboardingViewModelTest.newViewModel_startsAtFirstPage`: ViewModel thứ hai với cùng kho (`false`) bắt đầu `Pages(0)` dù ViewModel trước đã ở `Pages(2)` |
| KB-3 (đặc biệt), Back ở trang 1 rồi mở lại ngay: từ trang 1, thẻ vẫn hiện | Kiểm tra thủ công (máy thật: quảng cáo thật) | Bản staging cài mới, đồng ý quảng cáo, không có khóa nào trên Firebase staging tắt `is_show_native_onboarding` (bản staging bật sẵn); tới trang 2, Back hai lần (app ra ngoài), mở lại ngay từ trình chạy: "1 / 4" và có thẻ. Phần trang 1 có test JVM (`OnboardingViewModelTest.newViewModel_startsAtFirstPage`); phần thẻ theo dấu lần mở đầu của `:core:ads` (OB-03), đã có test ở `:core:ads` |
| KB-3, KB-4, không thẻ khi không được phép, nút cùng chỗ | Compose UI test | `OnboardingScreenTest.adNotAllowed_noFrame_buttonSamePlace` (`@GraphicsMode(NATIVE)`): `adAllowed = false` không có `onboarding_ad_frame`; `boundsInWindow` của `onboarding_button` bằng (sai số 1 px) khi `adAllowed = true` |
| KB-4, khung thẻ cao theo `NativeStepAdDefaults.height()`, cách nút ≥ 24 dp | Compose UI test | `OnboardingScreenTest.adFrame_heightAndGapToButton` (`@GraphicsMode(NATIVE)`): cao khung = `NativeStepAdDefaults.height()` đọc trong cùng `setContent`; `button.top - frame.bottom ≥ 24 dp` (đổi px theo mật độ); lề trái phải khung 16 dp. Ca thứ hai, `stepAd = { _, _ -> }` (mọi nguồn quảng cáo đều trống): khung cao như cũ, nút không đổi chỗ |
| KB-1, KB-4, cửa sổ thấp: nút luôn bấm được | Compose UI test | `OnboardingScreenTest.landscape_buttonFullyVisible` (`@GraphicsMode(NATIVE)`, khung `w891dp-h411dp-xxhdpi` và `w640dp-h360dp-xxhdpi`, `adAllowed = true`): nút cao ≥ 48 dp (`size`), đáy nút (`positionInRoot` cộng `size`) nằm trong cửa sổ, không có `onboarding_ad_frame`. Đối chứng `portraitSmall_keepsAdFrame` (khung `w360dp-h640dp-xxhdpi`, cỡ chữ 1 và 2): có khung |
| KB-4, nút đứng yên ở 4 trang | Compose UI test | `OnboardingScreenTest.button_samePlaceOnAllPages`: với `page` 0 đến 3 (cả `adAllowed` true và false), `boundsInWindow` của nút giống nhau |
| KB-4, chữ lớn nhất | Compose UI test | `OnboardingScreenTest.fontScale2_gapAtLeast24_buttonOnScreen` (khung `w360dp-h640dp-xxhdpi`, `Density(density, fontScale = 2f)`, `@GraphicsMode(NATIVE)`): khoảng cách nút và khung ≥ 24 dp; đáy nút ≤ đáy cửa sổ; nút không giao khung |
| KB-4, sang trang không chờ quảng cáo | Compose UI test | `OnboardingScreenTest.next_doesNotWaitForAd`: `stepAd` giả không vẽ gì (như đang nạp), chạm "Next": `onNext` gọi ngay (cùng khung hình) |
| KB-4, không quảng cáo khác | Compose UI test | `OnboardingScreenTest.onlyStepAd_drawn`: `stepAd` giả đếm số lần gọi > 0 khi `adAllowed`, = 0 khi không; mã nguồn feature chỉ import `NativeStepAd`, `rememberNativeStepAdAllowed`, `NativeStepAdDefaults`, `InContentAds`, `AdPlacement` của `com.vgl.draw.animation.core.ads` (kiểm bằng rà soát, không quét chuỗi) |
| KB-4, khung chờ khi đang nạp | Không có test riêng ở feature | Khung chờ do `NativeStepAd` vẽ, đã có test ở `:core:ads` (`NativeStepAdStatesTest`); feature kiểm khung cố định ở trên |
| KB-5, đã xong thì bỏ qua | Unit test | `OnboardingViewModelTest.completed_skips`: kho `true` thì `Skip`. Đối chứng: kho `false` cùng cờ cho `Pages(0)` |
| KB-5, Route bỏ qua gọi `onFinished` một lần | Compose UI test | `OnboardingRouteTest.skip_callsOnFinishedOnce`: kho `true`, `onFinished` gọi đúng 1 lần, không có `onboarding_pager` |
| KB-5, xong rồi lưu bền | Unit test | `DataStoreOnboardingRepositoryTest.markCompleted_thenNewInstanceReadsTrue`: kho mới trên cùng tệp đọc `true`. Đối chứng: kho chưa ghi đọc `false` (trước khi ghi, cùng test) |
| KB-6, chế độ tối/sáng, đúng thiết kế | Screenshot test | `OnboardingScreenScreenshotTest`: `OnboardingScreen_page-1_light`, `_page-1_dark`, `_page-2_light`, `_page-2_dark`, `_page-3_light`, `_page-3_dark`, `_page-4_light`, `_page-4_dark` (`adAllowed = true`, `stepAd` là `NativeAdCard(assets, NativeAdSize.STEP)` giả như `bottomAd` của `:feature:sample`), `OnboardingScreen_page-1-no-ad_light`, `_page-1-no-ad_dark` (`adAllowed = false`); khung `en-w411dp-h891dp-xxhdpi` (chữ trên thiết kế là tiếng Anh); mỗi lệnh `captureRoboImage("src/test/screenshots/<Tên>.png")`; chạy `scripts/design-compare.sh onboarding` |
| KB-6, 360 × 640 | Screenshot test | `OnboardingScreen_page-2_small` (khung `w360dp-h640dp-xxhdpi`, có thẻ) và `OnboardingScreen_page-4_fontscale2_small` (cùng khung, `fontScale = 2f`) |
| KB-6, 360 × 640 không chồng, cuộn được, hình ≥ 96 dp | Compose UI test | `OnboardingScreenTest.small_contentScrolls_noOverlap` (khung `w360dp-h640dp-xxhdpi`, `@GraphicsMode(NATIVE)`, `page = 1`, `adAllowed = true`): tiêu đề, mô tả không giao nhau và không giao khung thẻ hay nút; cao `onboarding_illustration_1` ≥ 96 dp; vuốt lên trên cột cuộn (tag `onboarding_content`) rồi đáy mô tả và đáy dãy chấm nằm trên đỉnh khung thẻ. Đo bằng `positionInRoot` và `size`, vì `boundsInWindow` đã bị cắt theo vùng nhìn thấy; không dùng `performScrollTo()`, vì nó chỉ cuộn pager |
| KB-6, sang trang mới thì cuộn về đầu | Compose UI test | `OnboardingScreenTest.nextPage_startsAtTop` (khung `w360dp-h640dp-xxhdpi`, `fontScale = 2f`, `adAllowed = true`, NATIVE): cuộn xuống cuối, sang trang kế, đỉnh hình minh họa của trang mới nằm dưới thanh trên. Đối chứng: bỏ `scrollTo(0)` thì đỏ |
| KB-6, chữ lớn không ba chấm | Compose UI test | `OnboardingScreenTest.fontScale2_textsNotEllipsized`: `GetTextLayoutResult` của tiêu đề, mô tả, chữ nút ở trang 4: không dòng nào `isLineEllipsized`; `getLineRight` ≤ bề rộng node |
| KB-6, nút ≥ 48 dp | Compose UI test | `OnboardingScreenTest.button_atLeast48dp` (`@GraphicsMode(NATIVE)`) |
| KB-6, máy gập mở | Screenshot test và Compose UI test | `OnboardingScreen_page-1_unfolded` (khung `w673dp-h841dp-xxhdpi`); `OnboardingScreenTest.unfolded_columnMax411AndCentered`: bề rộng nút ≤ 411 dp − 32 dp lề, tâm ngang của cột bằng tâm cửa sổ (sai số 1 px) |
| KB-7, cờ tắt bỏ qua, không ghi | Unit test | `OnboardingViewModelTest.flagOff_skips_doesNotWrite`: cờ `false`, kho `false`: `Skip`, 0 lần ghi |
| KB-7, cờ tắt giữa chừng | Unit test | `OnboardingViewModelTest.flagTurnsOffWhileShown_skips_doesNotWrite`: `Pages(2)` rồi cờ `false`: `Skip`, 0 lần ghi, không `onboarding_complete` |
| KB-7, cờ bật lại: chưa xong thấy lại từ trang 1 | Unit test | `OnboardingViewModelTest.flagOffThenOnNewStart_showsFirstPage`: ViewModel một với cờ tắt (không ghi), ViewModel hai cùng kho, cờ bật: `Pages(0)` |
| KB-7, cờ danh sách tắt sau Start drawing | Compose UI test | `AppNavHostTest.onboardingFinished_projectsOff_opensSample`: `onboardingSkips = false`, `projectsOff = true`, chạm `FAKE_START`: có `SAMPLE`, Back thì activity kết thúc |
| Sự kiện `onboarding_page_view` | Unit test | `OnboardingViewModelTest.pageView_loggedOnEachPageShown`: bắt đầu ghi `page=1`; `onNext` ghi `page=2`; `onBack` ghi `page=1`; `onPageSettled(0)` khi đã ở 0 không ghi thêm; tổng đúng 3 sự kiện theo thứ tự |
| Sự kiện không ghi lại khi dựng lại màn | Unit test | `OnboardingViewModelTest.pageView_notRepeatedWhenUiResubscribes`: hủy người thu `uiState`, thu lại: không thêm sự kiện |
| Sự kiện không ghi khi bỏ qua | Unit test | `OnboardingViewModelTest.skip_logsNoPageView` |
| Sự kiện `onboarding_complete` | Unit test | `OnboardingViewModelTest.startDrawing_logsCompleteOnce`: hai lần gọi, đúng 1 sự kiện, không tham số |
| Hai yêu cầu chồng nhau (Skip và Finished cùng tới) | Compose UI test | `OnboardingRouteTest.finishedThenStoreTrue_callsOnFinishedOnce`: sau "Start drawing" kho thành `true` (ra `Skip`) và `Finished` cũng tới: `onFinished` gọi đúng 1 lần |
| Kho đọc lỗi thử lại | Unit test | `DataStoreOnboardingRepositoryTest.readIOException_emitsFalseThenRecovers` theo `whenStorageReadFailsOnce_thenCountRecoversAndKeepsUpdating` của `:feature:sample`: lần đọc đầu ném `IOException` thì phát `false`, lần đọc lại phát `true` đã lưu |
| KB-1, KB-3, KB-5 trên bản staging cài mới | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-015-onboarding.txt`) | Nội dung tệp ở dưới bảng; KB-5 (mở lại sau khi xong) kiểm bằng unit test vì trình chạy kịch bản không có lệnh mở lại app mà giữ dữ liệu |
| KB-1, tổng ≤ 7 thao tác tới nét vẽ đầu tiên | Kiểm tra thủ công (người: đếm thao tác qua ticket khác, màn vẽ T-018 chưa có) | Khi có màn vẽ: đếm thao tác từ trang 1 tới nét vẽ đầu tiên trên bản staging cài mới |
| KB-4, quảng cáo thật đổi mỗi trang, CTA viền xanh, chỉ lần mở đầu | Kiểm tra thủ công (máy thật: quảng cáo thật) | Bản staging cài mới, đồng ý quảng cáo, không có khóa nào trên Firebase staging tắt `is_show_native_onboarding` (bản staging bật sẵn): thẻ ở 4 trang, hai trang kề nhau khác quảng cáo; vuốt bỏ app, mở lại: không thẻ, nút cùng chỗ |
| Đã xong onboarding, mở lại: không chớp màn onboarding | Kiểm tra thủ công (người: xem bằng mắt trên emulator hay máy, chớp một hai khung hình không đo được bằng `uiautomator`) | Bản staging đã xong onboarding, đóng hẳn rồi mở lại: sau Loading vào thẳng danh sách, không thấy màn onboarding hay nền trống chớp qua (câu hỏi 9) |
| KB-6, máy gập mở trên thiết bị | Kiểm tra thủ công (máy thật: gập có bản lề) | Mở máy gập ở trang 2: vẫn trang 2, cột rộng tối đa 411 dp căn giữa |

Tệp `app/src/deviceScenarios/T-015-onboarding.txt` (phiên chép nguyên). Đã chạy `scripts/device-scenario.py check` trên bản nháp ở worktree tạm: cú pháp qua, chỉ còn lỗi tag và chuỗi chưa có trong mã nguồn (`onboarding_screen`, `onboarding_button`, `onboarding_next`, `onboarding_start`), là các tag, chuỗi mà plan tạo; phiên chạy lại lệnh này sau khi viết code:

```text
ticket: T-015
criterion: Cài mới: sau Loading hiện onboarding trang 1; 3 lần Next tới trang 4 "Start drawing"; bấm thì mở danh sách dự án; Back ở danh sách không quay lại onboarding
timeout: 180
fresh
consent decline 30
wait id=onboarding_screen | text="Continue to app" | desc="Continue to app" | id=loading_retry 60
tap_if id=loading_retry
wait id=onboarding_screen | text="Continue to app" | desc="Continue to app" 60
tap_if text="Continue to app" | desc="Continue to app"
wait id=onboarding_screen 30
expect text="1 / 4"
expect str=onboarding_next
shot onboarding_page1
tap id=onboarding_button
wait text="2 / 4" 10
tap id=onboarding_button
wait text="3 / 4" 10
back
wait text="2 / 4" 10
tap id=onboarding_button
wait text="3 / 4" 10
tap id=onboarding_button
wait text="4 / 4" 10
expect str=onboarding_start
shot onboarding_page4
tap id=onboarding_button
wait id=projects_screen 30
expect_no id=onboarding_screen
```

Mỗi screenshot test ở trạng thái tĩnh (không vòng chờ chạy mãi: thẻ giả là `NativeAdCard` có nội dung, không phải khung chờ nhấp nháy). Lớp screenshot không có `createComposeRule()`.

**Ngoại lệ viết test trước:** chuỗi `strings.xml` (cả `values-vi`), ba vector drawable, `consumer-rules.pro`, `build.gradle.kts`, `settings.gradle.kts`, `robolectric.properties` (tài nguyên, cấu hình); ảnh chuẩn mới (ghi ở bước 4 khi màn đã vẽ). Tệp kịch bản emulator `T-015-onboarding.txt` và các dòng thêm vào ba kịch bản có sẵn (chạy ở `device-session` cuối phiên, không thất bại trước được). Sửa `AppLaunchTest` (chạy trên emulator sau merge).

### 4.1. Chạy thử

- **Đã chạy thử:** Pager có `page` giữ ngoài composable, `PagerState(currentPage = page) { 4 }` không saveable, `LaunchedEffect(page) { animateScrollToPage(page) }`, theo dõi `settledPage`, `BackHandler(enabled = page > 0)`. Test tạm `PagerTrialTest` trong `feature/sample/src/test` (khung `w411dp-h891dp-xxhdpi`), worktree tạm từ `f5c4bb1`, ngày 2026-12-03, không commit.
- **Lệnh:** `./gradlew :feature:sample:testDebugUnitTest --tests '*PagerTrialTest*'`. Không chạy `scripts/check.sh`: không cần theo mục Khi viết plan vì E dưới 2 (pager đã dùng ở `AdGalleryScreen`, `NativeAdCell`; `BackHandler` ở `NetworkDialogHost`), lần chạy này chỉ để chọn cách nối trang.
- **Kết quả:** 3 test qua (BUILD SUCCESSFUL). Ba lần bấm cách 16 ms từ trang 1 tới trang 4 (`page = 3`), `settledPage` chỉ phát `[0, 3]`: pager không dừng ở trang 2, 3 khi bấm nhanh, nên sự kiện trang ghi theo `page` của ViewModel, không theo `settledPage` (câu hỏi 2). Vuốt trái từ trang 1: `settledPage` `[0, 1]`; Back: về 0; vuốt phải ở trang 1 không đổi; Back ở trang 1: `activity.isFinishing = true`. `PagerState` dựng với `page = 2` bắt đầu ở trang 3 (`settledPage` `[2]`).
- **Chạy thử lại cách nối pager (2026-12-03, sau rà soát):** test tạm trong `feature/sample/src/test` trên `244c4b1`, không commit, lệnh như trên, đồng hồ chạy từng khung hình kèm `waitForIdle()`. Mỗi ca thử 41 khoảng cách từ 0 tới 640 ms.

  | Ca thử | Cách cũ (`page` theo `settledPage`), số lần sai | Cách của mục 3.1, số lần sai |
  | --- | --- | --- |
  | Next hai lần | 22 | 0 |
  | Next ba lần | 23 | 0 |
  | Next rồi Back | 24 | 0 |
  | Next rồi kéo ngược giữa lúc trượt | 5 | 0 |
  | Vuốt trái, vuốt phải, vuốt rồi Next, vuốt rồi Back, Next rồi vuốt | 0 | 0 |

  Cách cũ qua lần thử đầu vì ba lần bấm chỉ cách nhau 16 ms. Kết quả `settledPage` ở dòng trên chỉ còn dùng cho câu hỏi 2.
- **Chưa chạy thử:** luật cửa sổ thấp của mục 3.1, tính từ số đo của thiết kế; `landscape_buttonFullyVisible` kiểm.
- **`scripts/existing-tests.py`:** đã chạy, kết quả ở mục 3.5.
- **`./gradlew :app:assembleStagingRelease`:** chạy ngày 2026-12-03 trong worktree tạm từ nhánh plan (không commit), với khung module: `feature/onboarding/build.gradle.kts` như mục 3.2 (`template.android.feature`, `implementation(project(":core:data"))`), `consumer-rules.pro` chép từ `:feature:sample`, `include(":feature:onboarding")`, `implementation(project(":feature:onboarding"))` ở `:app`, và một tệp Kotlin gọi đúng các API của plan: `HorizontalPager`, `PagerState(currentPage = 0) { 4 }`, `BackHandler`, `rememberNativeStepAdAllowed`, `NativeStepAd`, `NativeStepAdDefaults.height()`, `InContentAds`, `PrimaryButton(icon = rememberVectorPainter(Icons.AutoMirrored.Rounded.ArrowForward))`, `booleanPreferencesKey`, `composable<@Serializable data object>`. Kết quả: `BUILD SUCCESSFUL in 4m 28s` (gồm `lintVitalStagingRelease`, `minifyStagingReleaseWithR8`), không cần luật R8 riêng. Giới hạn: composable thử chưa được `:app` gọi tới nên R8 có thể đã bỏ nó; phần đó do `pr-check` kiểm lại (PR đổi file build thì build bản release).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (quảng cáo: đặt vị trí `native_onboarding` lên màn mới), 4 (thu thập dữ liệu: hai sự kiện phân tích mới). Mức Cao, không tính tổng.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | Module mới, sửa `:app` (điều hướng, test vỏ app, kịch bản emulator, test emulator) |
| B. Độ rõ của yêu cầu | 1 | Spec `confirmed`, mọi câu hỏi đã trả lời, thiết kế đã duyệt; còn vài chi tiết AI tự quyết (bấm nhanh và sự kiện trang, chữ tiếng Việt, khôi phục sau khi hệ thống đóng tiến trình) |
| C. Khả năng kiểm chứng tự động | 1 | Phần lớn có test JVM; quảng cáo thật và máy gập thật kiểm tay |
| D. Ảnh hưởng chéo | 3 | Đổi luồng mở app mà mọi màn sau Loading dựa vào; sửa `AppNavHost.kt` mà các ticket màn khác (T-016, T-018, T-050) cũng sửa; đổi ba kịch bản emulator và `AppLaunchTest` |
| E. Độ mới của kỹ thuật | 1 | Biến thể của mẫu có sẵn: pager (`AdGalleryScreen`), `NativeStepAd` (đã dùng ở thư viện quảng cáo staging), Route bỏ qua gọi callback một lần (T-009) |
| **Tổng** | 9 | **Mức: Cao** (chạm điểm chặn 1 và 4; tổng điểm cũng ở mức Cao) |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `AppNavHost.kt` (`AppScreens`, luồng sau Loading), `AppNavHostTest.kt`, `AppNavHostFoldTest.kt`, `settings.gradle.kts`, `app/build.gradle.kts`, ba kịch bản emulator, `AppLaunchTest.kt`. Dùng mà không sửa: `:core:ads` (`NativeStepAd`, `InContentAds`), `:core:data`, `:core:designsystem` (`PrimaryButton`).
- Task khác có thể xung đột: T-016 (Cài đặt), T-018 (màn vẽ), T-050 (Bài học) cùng sửa `AppNavHost.kt` và `AppNavHostTest.kt` (ticket ghi: danh sách chạy xếp tuần tự). Ticket nào thêm kịch bản emulator bắt đầu bằng `fresh` sau khi T-015 merge phải đi qua onboarding.
- Đề xuất thứ tự chạy: T-015 chạy riêng một lượt hoặc đầu danh sách trước các ticket màn khác sửa `AppNavHost.kt`, để các plan sau dựa trên `AppScreens` đã có trường `onboarding`.

## 7. Điều kiện dừng riêng

- Phải sửa `:core:ads` (ví dụ `NativeStepAd` không cho truyền khung, hay luật lần mở đầu không như spec câu hỏi 2) thì dừng: plan chỉ dùng `:core:ads`.
- Cần thêm sự kiện, tham số hay vị trí quảng cáo ngoài mục 3.3 thì dừng.
- `showsNavigationBar` hay lề hệ thống của vỏ app phải đổi hành vi với đích khác ngoài Onboarding thì dừng.

## 8. Câu hỏi cho người duyệt

1. **"DataStore riêng của module onboarding" (ticket) hay khóa riêng trong DataStore dùng chung?** `:core:data` có một DataStore dùng chung cho app (CLAUDE.md, bảng module), `:feature:sample` dùng nó với khóa riêng. Tạo tệp DataStore thứ hai trong feature cần một qualifier Hilt mới và hai bản `DataStore<Preferences>` cùng kiểu. Đề xuất: khóa riêng `onboarding_completed` trong DataStore dùng chung, kho và khóa thuộc module onboarding (plan đang viết theo cách này). Nếu muốn tệp riêng thì thêm `di/OnboardingDataStoreModule.kt` với `@OnboardingPreferences` và tệp `onboarding_preferences`.
2. **Bấm "Next" thật nhanh.** Chạy thử cho thấy ba lần bấm nhanh đưa pager thẳng tới trang 4, trang 2 và 3 lướt qua không dừng. Plan hiểu "mỗi lần bấm sang đúng một trang, không trang nào bị bỏ qua" là không lần bấm nào nhảy hai trang, và ghi `onboarding_page_view` cho trang 2, 3 (theo `page` của ViewModel). Phương án khác: bỏ qua lần bấm khi pager đang cuộn, để trang nào cũng dừng hẳn (người dùng bấm nhanh sẽ thấy vài lần bấm không có tác dụng). Đề xuất: giữ cách của plan.
3. **Hệ thống đóng tiến trình khi app ở nền rồi người dùng quay lại.** Android khôi phục back stack của Navigation, nên app quay về thẳng đích Onboarding (không qua Loading), ViewModel mới bắt đầu từ trang 1. KB-3 nói "sau Loading, onboarding hiện lại từ trang 1"; trang 1 đúng, còn qua Loading hay không là hành vi chung của vỏ app cho mọi màn. Đề xuất: chấp nhận (không đổi vỏ app trong ticket này).
4. **Cờ onboarding tắt giữa lúc người dùng đang xem.** Plan rời sang danh sách ngay, không ghi xong (cờ là nút tắt khi có sự cố, ADR-0003). Phương án khác: chỉ quyết một lần lúc mở màn. Đề xuất: rời ngay.
5. **Hết quảng cáo để hiện.** Khi mọi nguồn quảng cáo đều trống, thẻ của `:core:ads` không vẽ gì, kể cả khung chờ. Đề xuất: khung vẫn giữ chỗ nhưng để trống, nút không nhảy. Đợt này sửa spec onboarding theo đề xuất (KB-4), cần anh xác nhận lại spec. Phương án khác: thêm khung chờ vào `:core:ads`, là ticket riêng.
6. **Màu onion skin trên hình minh họa trang 2.** Đã rõ, không cần trả lời: `AppTheme.colors` có sẵn các màu này (mục 3.1).
7. **Chữ tiếng Việt.** Thiết kế chỉ có chữ tiếng Anh; `values-vi` là bản dịch AI đề xuất (ví dụ "Vẽ từng khung hình", "Tiếp", "Bắt đầu vẽ"). Đề xuất: người duyệt xem bản dịch trong PR của phiên.
8. **Chưa có ảnh thiết kế khung thấp và máy gập** (spec câu 7, 8): ảnh `_small`, `_fontscale2_small`, `_unfolded` không có ảnh thiết kế để so; người duyệt xem ảnh chuẩn trong PR.
9. **Người đã xong onboarding hay cờ tắt vẫn đi Loading > Onboarding (một hai khung hình nền trống) > danh sách.** Hiệu ứng mờ mặc định của `NavHost` có thể làm chớp, và `onScreenChanged` báo thêm màn `onboarding` cho popup mạng trong khoảnh khắc đó. Phương án: (a) chấp nhận; (b) tắt hiệu ứng chuyển cảnh cho đích này (`composable<OnboardingDestination>(enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None })` trong `onboardingScreen`) và cho lối từ Onboarding sang danh sách khi bỏ qua; (c) quyết đích ngay ở Loading (sửa `:feature:loading`, ngoài phạm vi ticket). Đề xuất: (b), đã đưa vào mục 3.1, không thêm file; kiểm bằng dòng kiểm tay "không chớp" ở mục 4.
10. **Điểm chặn 7 với `settings.gradle.kts`, `app/build.gradle.kts`.** Plan chỉ thêm một dòng `include` và một dòng `implementation` (không đổi cấu hình build); tiền lệ chấm không thống nhất. Plan đã ở mức Cao vì điểm chặn 1 và 4, nên mức không đổi; người duyệt quyết có ghi thêm `build` vào `blocking_points` không.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261203-02 ngày 2026-12-03, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261203-02: plan T-057, T-015, T-016 và danh sách RUN-20261203-02, bắt đầu phiên khi merge; xác nhận spec onboarding; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #56. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

### RUN-20261203-02, phiên bản plan 1

- **Kết quả:** dừng ở bước 3 vì lệnh của phiên con bị bộ kiểm an toàn của môi trường từ chối (`auto-run.md`, mục Giao bước 3 đến 5 cho phiên con). Plan và ticket giữ `approved`, vì không phải lỗi của plan.
- **Nhánh, PR:** `claude/T-015-onboarding`, commit 3baec5a (đã đẩy); chưa có PR.
- **Lệnh bị từ chối:** phiên con chạy `python3 - <<EOF ... EOF` để sửa tệp nháp `OnboardingViewModel.kt` của chính nó trong thư mục tạm của phiên (ngoài worktree; không xóa gì). Lý do bộ kiểm an toàn nêu: không chắc shell đọc lệnh thế nào nên không loại trừ được một lệnh xóa nguy hiểm. Lệnh không chạy. Phiên chính không chạy lại lệnh dưới dạng khác.
- **Đã làm:** khung module `:feature:onboarding` (biên dịch được), mọi test của mục 4: `OnboardingButtonIconTest` (1), `OnboardingViewModelTest` (16), `OnboardingScreenTest` (24), `OnboardingRouteTest` (7), `OnboardingScreenScreenshotTest` (13), `DataStoreOnboardingRepositoryTest` (2), 5 test mới của `AppNavHostTest`, đích giả trong `AppNavHostFoldTest`. `AppNavHost.kt` đã có `AppScreens.onboarding`, `OnboardingCallbacks` và đích Onboarding; Loading vẫn mở thẳng danh sách.
- **Test viết trước:** 63 test của module, 50 thất bại đúng lý do (thiếu code: `Loading` thay vì `Pages`/`Skip`, chưa có node của màn, dấu đã xong đọc `false`, icon `Arrow` thay vì `Brush`); 13 screenshot test qua vì chưa có ảnh chuẩn. Test JVM mọi module: ngoài module mới chỉ đỏ đúng 5 test mới của `AppNavHostTest`. 0 test viết chặt thêm.
- **Rà soát độc lập:** chưa tới bước 6.
- **Kết quả CI:** chưa tới bước 8.
- **Lệch so với plan (chi tiết test, chưa qua rà soát):** test xoay ngang tách thành `landscape_buttonFullyVisible` (891 × 411) và `landscapeSmall_buttonFullyVisible` (640 × 360) vì kích thước cửa sổ đặt theo từng test; `stepAd_receivesSettledPage` kéo bằng `down`/`moveBy`/`up` thay vì `swipeLeft(durationMillis)` để dừng giữa lúc trượt; `nextThenBack_returnsToSamePage` cho qua một khung hình sau lần bấm trước khi Back. Không file nào ngoài mục 3.2.
- **Việc còn lại:** toàn bộ bước 4 (kho thật, ViewModel, màn, hình minh họa, chữ `values` và `values-vi`, ba vector, Loading sang Onboarding, `AppLaunchTest`, bốn kịch bản emulator, ngân sách 1100 giây ở ba file, 13 ảnh chuẩn) và bước 5 đến 9.
- **Cần người xem:** lệnh bị từ chối ở trên; quyết đưa cùng phiên bản plan vào danh sách chạy nháp `RUN-20261203-03` (tiếp tục trên nhánh `claude/T-015-onboarding` từ commit 3baec5a) hay soạn phiên bản mới.

### RUN-20261203-03, phiên bản plan 1

- **Kết quả:** đã merge (commit 9580d9e trên nhánh chính, 2026-12-03 17:00 UTC).
- **Nhánh, PR:** `claude/T-015-onboarding`, PR #65. Làm tiếp từ commit 3baec5a theo mục "Làm tiếp T-015" của danh sách chạy.
- **Đã làm:** gộp `origin/main` (88e35b9) vào nhánh, ba file xung đột giữ cả hai phần (e9c8cfd); toàn bộ bước 4 (c7d0917): kho thật, ViewModel, màn, hình minh họa, chữ `values` và `values-vi`, ba vector, Loading sang Onboarding, `AppLaunchTest`, kịch bản `T-015-onboarding.txt` và các bước onboarding ở `T-009`, `T-011`, `T-024`; 13 ảnh chuẩn và `design/review/` (9a474cd); phần sửa theo rà soát (6cee4be).
- **Test viết trước:** chạy lại trên commit gộp trước khi có code: 63 test của module, 50 thất bại đúng lý do (thiếu code), 13 screenshot test qua vì chưa có ảnh chuẩn; `:app` đỏ đúng 5 test onboarding của `AppNavHostTest`; không test nào khác đỏ. 0 test viết chặt thêm. Sau code tất cả qua ở lần chạy đầu, không vòng sửa nào.
- **Rà soát độc lập:** vòng 1: 0 chặn, 1 nên sửa, 10 ghi chú. Điểm nên sửa (trần bề rộng hình minh họa không có test): thêm `OnboardingScreenTest.narrowWindow_illustrationFitsWidth_keepsRatio` (khung 320 × 891); hành vi đã đúng nên test qua ngay, đột biến thay trần bằng `1000.dp` làm test đỏ (1 trên 1), trả lại thì qua. Vòng 2 (commit 6cee4be): 0 chặn, 0 nên sửa, 2 ghi chú. Ghi chú để người xem nằm ở báo cáo phiên và mô tả PR #65.
- **Kết quả CI:** `scripts/check.sh` trên máy: QUA, 3276 test JVM, 0 lỗi, 156 ảnh. `pr-check` của 6cee4be xanh ở vòng đầu. `main-guard` (gồm `ui-test`) của commit merge: ghi ở báo cáo phiên.
- **Lệch so với plan:**
  - ADR-0032/L1: ngân sách kịch bản giữ 1300 giây (tổng theo công thức 900 + 5 × 80 = 1300); ba file ngân sách của mục 3.2 không đổi (danh sách chạy, ý 2).
  - Ngoài mục 3.2 (ADR-0029, dữ liệu kịch bản): `app/src/deviceScenarios/T-016-cai-dat.txt` thêm các bước onboarding sau `fresh`, chép từ khối ở mục 4 của plan T-016 (danh sách chạy, ý 3).
  - Bề rộng hình minh họa có thêm trần `bề rộng trang − 48 dp` để giữ tỷ lệ 300 : 190 ở cửa sổ hẹp hơn 348 dp (KB-6); plan chỉ ghi công thức chiều cao. Không thuộc mục nào từ L1 tới L12; rà soát xếp ghi chú; có test và đột biến ở trên.
  - `onPageSettled` lúc đầu có `coerceIn(0, LAST_PAGE)`; sau rà soát trả về đúng `page.value = p` của mục 3.1.
  - Bước 4 (chi tiết test), ngoài ba điểm đã ghi ở mục trước: `dragBackWhileSliding_counterMatchesPage` cũng cho qua một khung hình sau lần bấm (khoảng chờ thật 16, 64, 112 ms). Hai lần chờ thêm khung hình này chưa đo trên commit trước task, vì màn chưa tồn tại ở đó. Rà soát đã kiểm mọi câu khẳng định của mục 4 còn đủ, không nới.
  - `AppLaunchTest`: câu chờ mới đúng nguyên văn mục 3.5; chưa có lần đối chứng "tag sai thì hết giờ chờ" vì môi trường không có emulator.
- **Việc còn lại:** không có.
- **Cần người xem:** 13 ảnh chuẩn mới, nhất là `OnboardingScreen_page-2_small` và `OnboardingScreen_page-4_fontscale2_small` (mô tả bị thẻ che khi chưa cuộn); bản dịch `values-vi`; nút quảng cáo của thẻ `:core:ads` nền tím, khác "viền xanh dương" của KB-4; trần bề rộng hình minh họa; các dòng kiểm tay của mục 4.
