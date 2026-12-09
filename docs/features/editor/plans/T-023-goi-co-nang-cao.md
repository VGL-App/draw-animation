---
ticket: T-023
title: Gói cọ nâng cao mở bằng quảng cáo có thưởng
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 13M          # cỡ S của scripts/token-usage.py estimate là 6.6M (7 task); nâng vì phạm vi gần cỡ M (mục 5, tiêu chí A)
blocking_points: [ads, analytics] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-023: GÓI CỌ NÂNG CAO MỞ BẰNG QUẢNG CÁO CÓ THƯỞNG

## 1. Tóm tắt

Thêm 4 cọ nâng cao "Watercolor", "Glow", "Grain", "Spray" vào bảng "Brush" (hàng thứ ba của lưới), có dấu khóa khi gói chưa mở; chạm cọ khóa hiện thẻ mời "Pro brushes" trong bảng, nút "Watch ad" gọi hành động có thưởng `editor_rw_brushes` của `:core:ads` (`rememberRewardedAction` và `RewardedAdDialog`, như `ExportUnlock` của T-042). Được thưởng thì ghi mốc mở vào DataStore dùng chung (khóa `editor_brush_pack_unlocked_at` của module editor), 4 cọ mở 24 giờ, cọ vừa chạm được chọn, ghi sự kiện `brush_pack_unlock_rewarded` khi thật sự đã xem quảng cáo. Hết hạn khi đang mở màn: khóa hiện lại, cọ đang chọn giữ tới khi rời màn; lần mở sau (`open()` đọc cọ từ `SavedStateHandle`) cọ nâng cao hết hạn về "Pencil". Kiểm bằng unit test ViewModel với đồng hồ giả, test Robolectric của bảng và màn có cổng quảng cáo giả, test kho DataStore, test nét vẽ, ba ảnh chuẩn mới cùng tên thiết kế.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-3, tiêu chí 1 | Khi bảng "Brush" mở mà gói chưa mở thì 4 cọ "Watercolor", "Glow", "Grain", "Spray" có dấu khóa | Lưới cọ 3 hàng × 4 (`BrushKind.entries.chunked(4)`, 4 cọ mới cuối enum). Dấu khóa (biểu tượng `lock` 12 dp cạnh biểu tượng cọ, như `design/context`) hiện khi gói chưa mở **và** lần chạm sẽ mở hộp thoại quảng cáo (`rememberRewardedAdRequired(EDITOR_RW_BRUSHES) == true`). Khóa `is_show_editor_rw_brushes` tắt hay cổng đồng ý đóng thì không có dấu và chạm là chọn luôn, theo spec mục 5 ("Khóa `is_show_<mã>` tắt thì hành động làm thẳng, không mời", MC-05) và R-08 ("dấu không bao giờ hiện khi bấm vào sẽ không có quảng cáo") |
| KB-3, tiêu chí 2 | Khi chạm một cọ có khóa thì trong bảng hiện thẻ mời "Pro brushes", "Watch one ad to unlock the 4 pro brushes for 24 hours.", nút "Watch ad"; không có màn toàn màn hình nào tự mở | Chạm cọ khóa: cọ đang dùng không đổi, thẻ mời hiện đầu thân bảng (trên lưới cọ, như ảnh `brush-locked`), ViewModel nhớ cọ vừa chạm (giữ qua `SavedStateHandle`). Thẻ ẩn khi bảng đóng, khi gói mở, hay khi cổng quảng cáo đóng giữa chừng. Không gọi gì của quảng cáo cho tới khi bấm "Watch ad" |
| KB-3, tiêu chí 3 | Khi bấm "Watch ad" và xem hết quảng cáo thì cả 4 cọ mở trong 24 giờ kể từ lúc đó, cọ vừa chạm được chọn | "Watch ad" gọi `start()` của `rememberRewardedAction`; `:core:ads` mở hộp thoại rewarded của nó (thiết kế README mục 5: "bấm nút mới mở hộp thoại rewarded của `:core:ads`"), rồi quảng cáo. `onGranted` gọi `EditorViewModel.onProBrushesGranted(adWatched)`: mốc mở = `repository.nowMillis()`, ghi DataStore, chọn cọ vừa chạm, ẩn thẻ. Sự kiện chỉ khi `adWatched` (như `ExportViewModel.onExtrasGranted`): `allow_after_2` hay khóa tắt cũng mở gói nhưng không ghi sự kiện, vì spec mục 6 ghi "Khi xem hết quảng cáo và mở gói cọ" |
| KB-3, tiêu chí 4 | Khi đóng quảng cáo trước khi được thưởng thì cọ vẫn khóa, cọ đang dùng không đổi | `:core:ads` không gọi `onGranted` (R-04). Phía feature: không có lời gọi nào đổi cọ hay gói ngoài `onProBrushesGranted`; test bảng và màn khẳng định "Watch ad" không có kết quả thì không đổi gì |
| KB-3, tiêu chí 5 | Khi hết 24 giờ thì 4 cọ khóa lại; nét đã vẽ bằng cọ nâng cao giữ nguyên | Mở khi `0 <= now - mốc < 24 giờ` (đồng hồ giờ hệ thống, câu hỏi 2). ViewModel tính lại khi mốc đổi và hẹn một lần tính lại đúng lúc hết hạn (`delay`), nên khóa hiện lại cả khi bảng đang mở. Nét đã vẽ là điểm ảnh trong ô của layer: hết hạn không chạm khung, lịch sử hoàn tác hay ô chưa lưu |
| KB-3, tiêu chí 6 | Khi hết 24 giờ lúc đang chọn một cọ nâng cao thì người dùng vẽ tiếp được bằng cọ đó tới khi rời màn vẽ; lần mở sau cọ đang chọn về "Pencil" (câu hỏi 6) | Hết hạn không đổi `brush.kind`; `strokeSpec()` vẫn dùng cọ đó. "Lần mở sau": `open()` (màn mở lại sau khi hệ thống dừng app, dựng lại activity khi ViewModel mất, hay "Try again") đọc cọ từ `SavedStateHandle`; cọ nâng cao mà gói không mở lúc đó thì về "Pencil" và ghi lại `KEY_BRUSH`. Mở dự án mới từ danh sách vốn bắt đầu ở "Pencil" (T-022: cọ chỉ giữ trong `SavedStateHandle`) |
| KB-3, tiêu chí 7 | Khi mở gói cọ nâng cao thì cần đúng 1 lượt xem; khi dùng 8 cọ cơ bản thì không cọ nào bị khóa, kể cả lúc gói chưa mở hay đã hết hạn | Một lần `onProBrushesGranted` mở cả 4 cọ. `BrushKind.pro` chỉ đúng cho 4 cọ mới; 8 cọ cơ bản không bao giờ có dấu khóa, chạm luôn gọi `onBrushClick` |

Thiết kế tham chiếu: `features/editor/design/README.md` (mục 4, mục 5), các ảnh trong `design/screens/`: `EditorScreen_brush-locked_light`, `EditorScreen_brush-locked_dark`. Số liệu lấy từ `design/context/EditorScreen_brush-locked_light.md` và bản tối: thẻ `RewardedInvite` 363 × 90 dp, nền `primaryContainer`, bo 14, lề 10/12/10/12, cách 12; biểu tượng `lock_open` 24 dp `onPrimaryContainer`; "Pro brushes" `titleSmall`, câu mời `bodySmall`, cùng `onPrimaryContainer`; nút "Watch ad" cao 48, bo 14, nền `primary`, biểu tượng `smart_display` 20 dp, lề 12/24/12/20, chữ `labelLarge`; ô cọ khóa nền `surfaceContainer`, biểu tượng cọ 24 dp và `lock` 12 dp `onSurfaceVariant`, cách 2, căn đáy; biểu tượng cọ: `water_drop`, `flare`, `texture`, `format_paint`. Thân bảng cách 16 giữa thẻ và lưới.

ADR liên quan: ADR-0045 (quảng cáo theo AdsKit PARTNER: MC-05, R-01 tới R-08), ADR-0027 (sự kiện phân tích), ADR-0046 (khóa Remote Config: `is_show_editor_rw_brushes` đã có từ T-007), ADR-0019 (log), ADR-0020 (ảnh thiết kế), ADR-0029, ADR-0031 (mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

**Mô hình cọ.** `drawing/Stroke.kt`: thêm `WATERCOLOR`, `GLOW`, `GRAIN`, `SPRAY` vào cuối `BrushKind` (thứ tự hiển thị của thiết kế); thêm `val BrushKind.pro: Boolean get() = this in ProBrushes` với `internal val ProBrushes = setOf(WATERCOLOR, GLOW, GRAIN, SPRAY)`. `drawing/Brushes.kt`: `profile()` cho 4 cọ, chỉ dùng tham số sẵn có của `BrushProfile` (không thêm kỹ thuật vẽ mới; câu hỏi 3):

- `WATERCOLOR -> BrushProfile(blurFraction = 0.15f, alphaFactor = 0.45f)`
- `GLOW -> BrushProfile(blurFraction = 0.6f, alphaFactor = 0.9f, minPressureWidth = 1f)`
- `GRAIN -> BrushProfile(alphaFactor = 0.7f, grain = true, minPressureWidth = 0.3f)`
- `SPRAY -> BrushProfile(blurFraction = 0.35f, alphaFactor = 0.5f, grain = true, minPressureWidth = 1f)`

Khóa lực bút `editor_brush_pressure_<cọ>` tự có cho 4 cọ (theo tên enum, T-022).

**Kho.** `data/EditorRepository.kt` thêm:

- `val brushPackUnlockedAt: Flow<Long?>`: mốc mở gói (mili giây giờ hệ thống), `null` khi chưa mở bao giờ. Đọc lỗi `IOException` thì phát `null`, chờ, đọc lại, như `brushPressure` (log `warn` chỉ tên lớp lỗi).
- `suspend fun setBrushPackUnlockedAt(epochMillis: Long)`: ném `IOException` khi không ghi được.
- `fun nowMillis(): Long`: giờ hệ thống (`System.currentTimeMillis()` trong `DefaultEditorRepository`), để test thay bằng đồng hồ giả mà không đổi constructor của ViewModel.

`DefaultEditorRepository`: khóa `longPreferencesKey("editor_brush_pack_unlocked_at")` trong DataStore dùng chung `app_preferences` (cùng cách khóa lực bút, plan T-022 câu hỏi 3; đúng dòng "Thời điểm mở gói cọ nâng cao" của spec mục 6). Khóa mới, không chuyển dữ liệu cũ (không chạm điểm chặn 9). Giữ thứ tự tham số và `@Inject` chỉ ở constructor phụ như T-022/T-061.

**ViewModel** (`EditorViewModel.kt`):

- Hằng: `PRO_UNLOCK_MILLIS = 24 * 60 * 60 * 1000L`; `EVENT_BRUSH_PACK_UNLOCK_REWARDED = "brush_pack_unlock_rewarded"` (không tham số, spec mục 6; `scripts/ads-plan.py` đọc hằng `EVENT_`); `KEY_PRO_PENDING = "proPending"`, `KEY_PRO_INVITE = "proInvite"`.
- Hàm thuần `internal fun proBrushesOpen(unlockedAt: Long?, now: Long): Boolean = unlockedAt != null && now - unlockedAt in 0 until PRO_UNLOCK_MILLIS` (companion), mọi đường cùng gọi.
- `private val proUnlockedInSession = MutableStateFlow<Long?>(null)`: mốc của lần thưởng trong phiên này, thắng giá trị đọc từ máy (ghi lỗi thì gói vẫn mở tới khi rời màn, như `pressureInSession`).
- `private val proOpen: Flow<Boolean>` = `combine(repository.brushPackUnlockedAt, proUnlockedInSession) { kept, session -> maxOfNotNull(kept, session) }.distinctUntilChanged().transformLatest { at -> while (true) { val now = repository.nowMillis(); val open = proBrushesOpen(at, now); emit(open); if (!open) break; delay(at!! + PRO_UNLOCK_MILLIS - now) } }.distinctUntilChanged()`. Vòng lặp tính lại sau `delay` (không tin `delay` khớp giờ hệ thống). Gộp vào `combine` của `uiState` (đổi `combine` 5 luồng sang dạng mảng hay gộp `proOpen` với `pressureInSession` trước): `Ready.copy(proUnlocked = open)`.
- `EditorUiState.Ready` thêm `proUnlocked: Boolean = false` (giữ chỗ trong `state`, `uiState` điền như `pressureOn`) và `proInvite: Boolean = false`.
- `onBrushClick(kind)` giữ nguyên (đường cổng đóng: chọn cọ nâng cao thẳng, không ghi mốc, không sự kiện). Thêm `onLockedBrushClick(kind)`: chỉ nhận `kind.pro`, chỉ khi `Ready`; ghi `KEY_PRO_PENDING = kind.name`, `KEY_PRO_INVITE = true`, `state.copy(proInvite = true)`; cọ đang dùng không đổi; log `info` "Pro brush locked: <KIND>".
- `onProBrushesGranted(adWatched: Boolean)`: `now = repository.nowMillis()`; `proUnlockedInSession.value = now`; chọn cọ trong `KEY_PRO_PENDING` nếu có (qua `updateBrush`), xóa `KEY_PRO_PENDING`, `KEY_PRO_INVITE`, `proInvite = false`; `if (adWatched) analytics.logEvent(EVENT_BRUSH_PACK_UNLOCK_REWARDED)` (đúng chữ ký của `Analytics` như `EVENT_PROJECT_OPEN`, không tham số); log `info` "Pro brushes unlocked, ad watched: <bool>"; ghi `setBrushPackUnlockedAt(now)` trong `viewModelScope.launch`, bắt `IOException`: log `warn` tên lớp lỗi, `effectChannel.trySend(EditorEffect.SettingNotSaved)` (thông báo sẵn có). Nhận cả khi state chưa `Ready` (thưởng tới sau khi dựng lại): vẫn ghi mốc, cọ chờ trong `KEY_PRO_PENDING` được chọn khi `open()` dựng `Ready`.
- `setSheet(null)` (đóng bảng) và `onSheetOpen` sang bảng khác: xóa `KEY_PRO_INVITE`, `proInvite = false` (giữ `KEY_PRO_PENDING`, để thưởng tới muộn vẫn chọn cọ đó).
- `open()`: trước khi dựng `Ready`, đọc `val at = maxOfNotNull(repository.brushPackUnlockedAt.first(), proUnlockedInSession.value)` và `now`; `savedBrush(proOpen = proBrushesOpen(at, now))`. `savedBrush` kiểm cọ đọc từ `SavedStateHandle`: `kind.pro && !proOpen` thì `BrushKind.PENCIL` và ghi `savedState[KEY_BRUSH] = PENCIL.name` (mục 6 của plan T-022). Cọ chờ trong `KEY_PRO_PENDING` mà gói đã mở thì chọn nó và xóa khóa. `proInvite` lấy từ `KEY_PRO_INVITE` khi bảng `BRUSH` đang mở.
- Hết hạn trong phiên không đổi `brush.kind` (chỉ `proUnlocked` thành `false`); `strokeSpec()`, `commitStroke`, lịch sử hoàn tác, khung không đổi.

**Cổng quảng cáo ở màn** (tạo `EditorProBrushes.kt`, theo `ExportUnlock.kt`):

- `internal class ProBrushUnlock(val adRequired: Boolean, val start: () -> Unit)`.
- `@Composable internal fun rememberProBrushUnlock(onGranted: (adWatched: Boolean) -> Unit): ProBrushUnlock`: `rememberRewardedAction(AdPlacement.EDITOR_RW_BRUSHES, onGranted = { onGranted(ads?.fullScreenAdShowing?.value == true) })`, `rememberRewardedAdRequired(AdPlacement.EDITOR_RW_BRUSHES) == true`, vẽ `RewardedAdDialog(action, title = stringResource(R.string.editor_pro_title)) { Text(stringResource(R.string.editor_pro_body), ...) }` (câu hỏi 1).
- `EditorScreen` thêm tham số `proBrushUnlock: @Composable (onGranted: (Boolean) -> Unit) -> ProBrushUnlock = { rememberProBrushUnlock(it) }`, gọi một lần ở mức màn khi `uiState is Ready` (luôn trong cây khi màn mở, kể cả bảng đóng, để thưởng tới sau khi hộp thoại đóng vẫn tới ViewModel), truyền xuống `EditorSheetHost` → `BrushSheetBody`. `EditorRoute` truyền `sheetActions.onProBrushesGranted = viewModel::onProBrushesGranted`, `onLockedBrushClick = viewModel::onLockedBrushClick`. Test truyền `ProBrushUnlock` giả (như `ExportRouteTest`).
- `EditorSheetActions` thêm `onLockedBrushClick: (BrushKind) -> Unit = {}`, `onProBrushesGranted: (Boolean) -> Unit = {}`.

**Bảng** (`EditorSheets.kt`, `BrushSheetBody`): `locked = kind.pro && !state.proUnlocked && unlock.adRequired`. Ô khóa vẽ thêm biểu tượng `ic_editor_lock` 12 dp (tag `EditorTestTags.brushLock(kind)` = `"editor_lock_" + tên viết thường`, không bắt đầu bằng `editor_brush_` để không đổi đếm `idp=editor_brush_` của kịch bản) và đọc là "Watercolor, locked" (`stateDescription` = `R.string.editor_brush_locked`); chạm ô khóa gọi `actions.onLockedBrushClick(kind)`, ô không khóa gọi `onBrushClick(kind)`. Cọ đang chọn mà hết hạn: vẫn khung `primary` (đang chọn) và có dấu khóa. Thẻ mời `ProBrushInvite` (tag `EditorTestTags.PRO_INVITE = "editor_pro_invite"`, nút tag `EditorTestTags.PRO_WATCH = "editor_pro_watch"`) hiện đầu thân bảng khi `state.proInvite && !state.proUnlocked && unlock.adRequired`; nút gọi `unlock.start()`. Nút dùng `Button` với `colors` rõ (`primary`/`onPrimary`) vì nằm trên thẻ màu (CLAUDE.md, bước 10). Biểu tượng và nhãn: thêm 4 nhánh vào `BrushKind.icon`, `BrushKind.label`.

**Tài nguyên.** Chuỗi (`values/strings.xml`, `values-vi/strings.xml`): `editor_brush_watercolor`, `editor_brush_glow`, `editor_brush_grain`, `editor_brush_spray` (`translatable="false"`, như 8 tên cọ cũ); `editor_pro_title` "Pro brushes" / "Cọ nâng cao"; `editor_pro_body` "Watch one ad to unlock the 4 pro brushes for 24 hours." / "Xem một quảng cáo để mở 4 cọ nâng cao trong 24 giờ."; `editor_pro_watch` "Watch ad" / "Xem quảng cáo"; `editor_brush_locked` "Locked" / "Đã khóa". Bảy vector mới cùng khuôn `ic_editor_add.xml` (24 dp, viewport 960, `fillColor` trắng, không `tint`), `pathData` chép nguyên từ bộ Material Symbols Rounded (Apache 2.0), tệp `https://raw.githubusercontent.com/google/material-design-icons/master/symbols/android/<glyph>/materialsymbolsrounded/<glyph>_24px.xml` (đã tải được ngày 2026-12-09; tọa độ dương nên không cần `<group android:translateY>`): `water_drop`, `flare`, `texture`, `format_paint`, `lock`, `lock_open`, `smart_display`.

**Kịch bản emulator có sẵn.** `app/src/deviceScenarios/T-022-bang-co.txt` đếm `count idp=editor_brush_ 8`: lưới thành 12 ô, cập nhật thành 12 và câu `criterion` "8 cọ" thành "12 cọ" (dữ liệu của kịch bản cũ theo enum plan thêm, ADR-0029). Không thêm bước, `timeout: 220` và ngân sách 1600 giữ nguyên.

Mẫu làm theo: `ExportUnlock.kt` và `ExportViewModel.onExtrasGranted` (T-042), `brushPressure`/`pressureInSession` (T-022).

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Stroke.kt` | 4 dòng `BrushKind`, `ProBrushes`, `BrushKind.pro` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Brushes.kt` | `profile()` cho 4 cọ |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `brushPackUnlockedAt`, `setBrushPackUnlockedAt`, `nowMillis` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Khóa `editor_brush_pack_unlocked_at`, đọc có thử lại, ghi, giờ hệ thống |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.proUnlocked`, `Ready.proInvite` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `proOpen`, `proUnlockedInSession`, `onLockedBrushClick`, `onProBrushesGranted`, `savedBrush(proOpen)`, hằng, sự kiện |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorProBrushes.kt` | `ProBrushUnlock`, `rememberProBrushUnlock` (rewarded `editor_rw_brushes` và hộp thoại của `:core:ads`) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Tham số `proBrushUnlock`, nối `EditorRoute`, tag `PRO_INVITE`, `PRO_WATCH`, `brushLock(kind)` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Chỉ khi `EditorSheetHost` nằm ở đây: truyền `ProBrushUnlock` xuống bảng (phiên kiểm nơi khai báo `EditorSheetHost`) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Dấu khóa, `ProBrushInvite`, `EditorSheetActions` thêm hai hàm, biểu tượng và nhãn 4 cọ |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 8 chuỗi mới (mục 3.1) |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | 4 chuỗi dịch (tên cọ không dịch) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_water_drop.xml` | Biểu tượng "Watercolor" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_flare.xml` | Biểu tượng "Glow" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_texture.xml` | Biểu tượng "Grain" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_format_paint.xml` | Biểu tượng "Spray" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_lock.xml` | Dấu khóa của ô cọ |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_lock_open.xml` | Biểu tượng thẻ mời |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_smart_display.xml` | Biểu tượng nút "Watch ad" |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository`: `unlockedAt: MutableStateFlow<Long?>`, `now: Long` đặt được, `failUnlockWrite`, ghi lại các lần `setBrushPackUnlockedAt` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorProBrushesTest.kt` | Unit test ViewModel (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorProBrushSheetTest.kt` | Test Robolectric của bảng và màn với `ProBrushUnlock` giả (mục 4) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Thưởng sau khi dựng lại activity; truyền `ProBrushUnlock` giả |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSheetsTest.kt` | Dữ liệu 8 cọ thành 12 (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Đọc, ghi, đọc lại mốc mở gói |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/BrushesTest.kt` | Câu khẳng định cho 4 cọ mới (mục 3.5, mục 4) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Ảnh `brush-locked` sáng, tối, khung thấp; `tool-brush` vẽ lưới 12 ô |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_brush-locked_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_brush-locked_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_brush-locked_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_tool-brush_light.png` | Ghi lại: lưới 12 ô có 4 dấu khóa (câu hỏi 4) |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_tool-brush_dark.png` | Ghi lại, như trên |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_tool-brush_small.png` | Ghi lại, như trên |
| Sửa | `app/src/deviceScenarios/T-022-bang-co.txt` | `count idp=editor_brush_ 12`, câu `criterion` "12 cọ" |

Không sửa `EditorModule.kt` (kho nhận `DataStore<Preferences>` sẵn có), `build.gradle.kts` của editor (`:core:ads` có sẵn qua plugin `template.android.feature`), `AdPlacement.kt` (vị trí đã có từ T-007), `docs/remote-config-keys.md` (khóa `is_show_editor_rw_brushes` sinh từ khai báo vị trí, đã có).

Nơi khác đọc các file bị đổi: `grep -rn "EditorScreen_tool-brush" scripts/ .github/ */src/test` chỉ thấy `EditorScreenScreenshotTest.kt`; `scripts/design-compare.sh editor` so ảnh cùng tên với ảnh thiết kế (câu hỏi 4). Hằng `EVENT_` mới được `scripts/ads-plan.py` đọc khi chạy tay, không phải test.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới; đi chung `feature_editor_enabled` (spec mục 8). Bật tắt gói do khóa quảng cáo `is_show_editor_rw_brushes` của `:core:ads`.
- Quảng cáo: dùng vị trí `editor_rw_brushes` (rewarded, `allow_after_2`, không qua `ads_interval`) đã có trong spec mục 5 và `AdPlacement` (T-007), qua `rememberRewardedAction`, `RewardedAdDialog`, `rememberRewardedAdRequired` của `:core:ads`. Không thêm vị trí, không gọi SDK.
- Sự kiện phân tích: `brush_pack_unlock_rewarded`, không tham số, có trong spec mục 6 (anh Nhật đã duyệt, câu hỏi 5 của spec); hằng `EVENT_BRUSH_PACK_UNLOCK_REWARDED` trong `EditorViewModel`.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. Dùng `androidx.datastore:datastore-preferences` (`longPreferencesKey`, đã có trên classpath của editor qua `:core:data`, T-022) và `:core:ads` (có sẵn qua plugin feature).

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** kịch bản `T-022-bang-co.txt` đếm 12 ô bằng `count idp=editor_brush_`: hàng thứ ba của lưới có thể nằm dưới mép màn của emulator nếu bảng phải cuộn, và uiautomator có thể không đếm ô ngoài màn.
- **Điều kiện chuyển:** `device-session` cuối phiên báo dòng `count idp=editor_brush_ 12` sai với số nhỏ hơn 12.
- **Cách làm thay:** trong cùng tệp, đổi dòng đếm thành `count idp=editor_brush_ 8` (hai hàng đầu luôn thấy) và thêm ngay sau nó `expect text="Watercolor"`; nếu dòng `expect` đó cũng sai thì bỏ nó, giữ dòng đếm 8 và ghi vào nhật ký để người kiểm trên máy. Không thêm bước khác, ngân sách giữ nguyên. Tiêu chí và test JVM ở mục 4 giữ nguyên.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` (xem cuối mục) liệt kê test có sẵn. Các hành vi đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Bảng "Brush" có 8 cọ, 2 hàng | 12 cọ, 3 hàng, 4 cọ nâng cao cuối | `EditorSheetsTest.brushSheet_hasEightBrushesThreeSlidersAndSwitch` | Viết lại tại chỗ, đổi tên `brushSheet_hasTwelveBrushesThreeSlidersAndSwitch`: `names` thêm "Watercolor", "Glow", "Grain", "Spray"; thêm `assertTrue(tiles[4].bottom <= tiles[8].top)`; các câu khác giữ (cập nhật dữ liệu theo enum, ADR-0029) |
| Bảng "Brush" cao 508 dp, thanh "Size" cách hàng cọ cuối ("Soft", hàng 2) 16 dp | Thêm một hàng 62 dp và khoảng 8 dp: bảng cao 578 dp khi không có thẻ mời; hàng cọ cuối là hàng 3 | `EditorSheetsTest.brushSheet_matchesDesignNumbers` | Viết lại tại chỗ (ADR-0031: ý định "bảng và lưới theo số liệu thiết kế, thanh Size cách hàng cọ cuối 16 dp"): `assertNear("sheet height", 578.dp, sheet.height)` với chú thích "508 of T-022 plus a row of 62 and a gap of 8"; `assertNear("size slider below the brushes", 16.dp, size.top - rect(EditorTestTags.brush(BrushKind.WATERCOLOR)).bottom)`; mọi câu khác giữ. Đối chứng: lưới bỏ hàng 3 thì câu chiều cao đỏ |
| Nhãn 8 cọ | Nhãn 12 cọ | `EditorSheetsTest.texts_matchDesignTable` | Danh sách thêm 4 tên cuối; câu khác giữ |
| Vùng chạm, không chồng nhau của 8 ô | 12 ô | `EditorSheetsTest.touchTargets_atLeast48dp` | Giữ nguyên (đi theo `BrushKind.entries`), tự kiểm 12 ô |
| 8 cọ vẽ 8 ảnh khác nhau | 12 cọ vẽ 12 ảnh khác nhau | `BrushesTest.everyBrush_drawsItsOwnShape` (vòng đối chứng theo `BrushKind.entries`) | Giữ nguyên các câu, vòng tự gồm 4 cọ mới; thêm câu cho 4 cọ ở test mới (mục 4) |
| Hoàn tác, làm lại với 8 cọ | 12 cọ | `BrushesTest.everyBrush_undoRestores_redoRepeats` | Giữ nguyên (theo `BrushKind.entries`) |
| Lực bút theo cài đặt với 8 cọ | 12 cọ | `EditorToolsTest.pressureSwitch_followsSettingsUntilTuned` | Giữ nguyên (theo `BrushKind.entries`; `onBrushClick` vẫn chọn cọ nâng cao thẳng) |
| `savedBrush()` nhận mọi tên cọ hợp lệ | Cọ nâng cao khi gói không mở thì về "Pencil" | Test giữ cọ qua `SavedStateHandle` của T-022 trong `EditorToolsTest`/`EditorViewModelTest` (dùng cọ cơ bản) | Giữ: các test đó dùng cọ cơ bản, không đổi |
| Ảnh `tool-brush` 8 ô | 12 ô có dấu khóa | `EditorScreenScreenshotTest` (`EditorScreen_tool-brush_light/dark/small.png`) | Ghi lại ba ảnh (mục 3.2, câu hỏi 4) |
| Kịch bản đếm 8 ô | 12 ô | `app/src/deviceScenarios/T-022-bang-co.txt` | `count idp=editor_brush_ 12` |

Kết quả `scripts/existing-tests.py`: xem mục 4.1 (dòng "existing-tests").

## 4. Kiểm thử

Đồng hồ giả: `FakeEditorRepository.now` (mili giây) do test đặt; `nowMillis()` trả nó. Mốc đặt sẵn qua `repository.unlockedAt.value`. Thời gian ảo của `runTest` (`advanceTimeBy`) điều khiển `delay` trong `proOpen`; test dời `now` cùng lúc. `ProBrushUnlock` giả: `ProBrushUnlock(adRequired = <bool hay mutableStateOf>, start = { starts++ })`, tham số `proBrushUnlock = { onGranted -> grant = onGranted; fake }` để test tự gọi thưởng.

Mọi đường tới "mở gói" và "chọn cọ nâng cao": (1) thưởng sau "Watch ad" (`onProBrushesGranted(true)`); (2) `allow_after_2` hay khóa tắt lúc bấm (`onProBrushesGranted(false)`); (3) cổng đóng trước khi chạm, chạm ô chọn thẳng (`onBrushClick`); (4) thưởng tới sau khi activity dựng lại; (5) `open()` đọc cọ từ `SavedStateHandle`. Cổng mở rồi đóng: (a) 24 giờ hết khi màn đang mở, bảng đang mở; (b) khóa `is_show_editor_rw_brushes` (hay cổng đồng ý) tắt khi thẻ mời đang hiện; (c) hết hạn trước lần mở sau. Mỗi đường có một test dưới.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| Hàm thuần của cổng 24 giờ | Unit test | `EditorProBrushesTest.proBrushesOpen_window`: `proBrushesOpen(null, 0)` false; `(1_000, 1_000)` true; `(1_000, 1_000 + PRO_UNLOCK_MILLIS - 1)` true; `(1_000, 1_000 + PRO_UNLOCK_MILLIS)` false; `(1_000, 999)` false (câu hỏi 2) |
| KB-3, tiêu chí 1: chưa mở thì khóa | Unit test | `EditorProBrushesTest.neverUnlocked_proLocked`: `unlockedAt = null`: `ready().proUnlocked == false`. Đối chứng: đặt `unlockedAt = now - 1_000`: `proUnlocked == true` (test thất bại đúng lý do trên khung rỗng trả mặc định) |
| KB-3, tiêu chí 1: dấu khóa | Compose UI test | `EditorProBrushSheetTest.locked_fourProTilesHaveLock`: bảng `BRUSH`, `proUnlocked = false`, giả `adRequired = true`: 4 node `EditorTestTags.brushLock(WATERCOLOR..SPRAY)` tồn tại; không node `brushLock` nào cho 8 cọ cơ bản; ô `brush(GLOW)` có `stateDescription` "Locked". Đối chứng: `proUnlocked = true`: không node `brushLock` nào |
| KB-3, tiêu chí 1: cổng tắt thì không dấu (R-08) | Compose UI test | `EditorProBrushSheetTest.gateOff_noLock_tapSelects`: giả `adRequired = false`, `proUnlocked = false`: không node `brushLock`; chạm `brush(SPRAY)` gọi `onBrushClick(SPRAY)` một lần, `onLockedBrushClick` không lần nào |
| KB-3, tiêu chí 2: chạm cọ khóa hiện thẻ | Compose UI test | `EditorProBrushSheetTest.lockedTap_reportsLocked_noAdStarted`: chạm `brush(WATERCOLOR)` gọi `onLockedBrushClick(WATERCOLOR)`, không gọi `onBrushClick`, `starts == 0` (không quảng cáo nào tự mở). `inviteShown_textsAndWatch`: state `proInvite = true`: node `PRO_INVITE` có chữ "Pro brushes" và "Watch one ad to unlock the 4 pro brushes for 24 hours.", node `PRO_WATCH` có "Watch ad"; chạm `PRO_WATCH`: `starts == 1`. Đối chứng: `proInvite = false`: không node `PRO_INVITE` |
| KB-3, tiêu chí 2: ViewModel | Unit test | `EditorProBrushesTest.lockedClick_showsInvite_keepsBrush`: chọn `INK`, `onLockedBrushClick(GLOW)`: `proInvite == true`, `brush.kind == INK`, `savedState["proPending"] == "GLOW"`. `onLockedBrushClick(MARKER)` (cọ cơ bản) không đổi gì. `sheetClosed_hidesInvite`: sau đó `onSheetDismiss()`: `proInvite == false` |
| KB-3, tiêu chí 2: thẻ đúng vị trí, nút không đè chữ | Compose UI test `@GraphicsMode(NATIVE)` | `EditorProBrushSheetTest.invite_aboveGrid_buttonBesideText`: khung `w411dp-h891dp-xxhdpi`, bảng mở, `proInvite = true`: đáy `PRO_INVITE` + 16 dp ≤ đỉnh `brush(PENCIL)` (sai số 1 dp); `PRO_WATCH` nằm trong `PRO_INVITE`, mép trái `PRO_WATCH` ≥ mép phải dòng chữ dài nhất của câu mời (`getLineRight` qua `GetTextLayoutResult`, cộng mép trái node); câu mời không bị cắt ba chấm (`isLineEllipsized` false mọi dòng); `PRO_WATCH` cao ≥ 48 dp |
| KB-3, tiêu chí 2: màu nút trên thẻ màu | Compose UI test `@GraphicsMode(NATIVE)` | `EditorProBrushSheetTest.watchButton_colors`: vẽ `decorView` vào `Bitmap`, điểm giữa nền thẻ cách mép trái thẻ 4 dp, giữa chiều cao: màu `primaryContainer`; điểm trong nút cách mép phải nút 6 dp, giữa chiều cao (ngoài chữ): màu `primary` (sai số 2 mỗi kênh) |
| KB-3, tiêu chí 3: thưởng mở 4 cọ, chọn cọ vừa chạm | Unit test | `EditorProBrushesTest.granted_unlocksAll_selectsTapped_writesTime`: `now = 5_000_000`, chọn `INK`, `onLockedBrushClick(GRAIN)`, `onProBrushesGranted(true)`: `brush.kind == GRAIN`, `proUnlocked == true`, `proInvite == false`, `repository.unlockWrites == listOf(5_000_000L)`, `savedState["proPending"] == null`. Đối chứng của "kể từ lúc đó": dời `now` tới `5_000_000 + PRO_UNLOCK_MILLIS - 1`, `advanceTimeBy(PRO_UNLOCK_MILLIS - 1)`: vẫn `true` |
| KB-3, tiêu chí 3: sự kiện chỉ khi xem quảng cáo | Unit test | `EditorProBrushesTest.event_onlyWhenAdWatched`: `onProBrushesGranted(false)`: không sự kiện `brush_pack_unlock_rewarded` (đường 2), gói vẫn mở; `onProBrushesGranted(true)`: đúng một sự kiện tên `brush_pack_unlock_rewarded`, không tham số; `EVENT_BRUSH_PACK_UNLOCK_REWARDED == "brush_pack_unlock_rewarded"` |
| KB-3, tiêu chí 3: ghi lỗi | Unit test | `EditorProBrushesTest.writeFails_staysUnlockedInSession_reports`: `failUnlockWrite = true`, `onProBrushesGranted(true)`: `proUnlocked == true`, một `EditorEffect.SettingNotSaved`, log `warn` có `IOException` không có đường dẫn (`RecordingAppLogger`) |
| KB-3, tiêu chí 3: màn nối thưởng tới ViewModel | Compose UI test | `EditorRouteTest.proGranted_selectsTapped`: route với ViewModel thật và `FakeEditorRepository`, `proBrushUnlock` giả `adRequired = true`: mở bảng cọ, chạm `brush(SPRAY)`, thẻ hiện, chạm `PRO_WATCH` (`starts == 1`), gọi `grant(true)`: ô `brush(SPRAY)` `assertIsSelected()`, không node `brushLock` |
| KB-3, đường 4: thưởng sau khi dựng lại | Compose UI test | `EditorRouteTest.proGrantAfterRecreate_selectsTapped`: như trên tới `starts == 1`, `ActivityScenario.recreate()`, rồi `grant(true)` qua callback mới: `brush(SPRAY)` được chọn (cọ chờ giữ trong `SavedStateHandle`) |
| KB-3, tiêu chí 4: đóng sớm thì không đổi | Compose UI test | `EditorRouteTest.proNotGranted_nothingChanges`: chạm `brush(GLOW)`, chạm `PRO_WATCH`, không gọi `grant`: ô `brush(PENCIL)` vẫn được chọn, 4 node `brushLock` còn, `repository.unlockWrites` rỗng |
| KB-3, tiêu chí 5: hết 24 giờ thì khóa lại khi đang mở màn (cổng a) | Unit test | `EditorProBrushesTest.expiresWhileOpen_relocks`: `unlockedAt = 0`, `now = 1_000`, `proUnlocked == true`; dời `now = PRO_UNLOCK_MILLIS`, `advanceTimeBy(PRO_UNLOCK_MILLIS - 1_000)`, `runCurrent()`: `proUnlocked == false` mà không có lời gọi nào khác. Đối chứng: trước khi tới hạn (`now = PRO_UNLOCK_MILLIS - 1`, tiến thời gian tới đó): vẫn `true` |
| KB-3, tiêu chí 5: nét đã vẽ giữ nguyên | Unit test | `EditorProBrushesTest.expiry_keepsStrokesAndHistory`: gói mở, chọn `WATERCOLOR`, `onStroke(...)` một nét, ghi `canUndo` và `revision`, ô layer chưa lưu (`frame` pixel tại điểm giữa nét); hết hạn như trên: `canUndo`, `revision`, pixel tại điểm giữa nét không đổi; `repository.savedCells` không bị xóa |
| KB-3, tiêu chí 6: vẽ tiếp tới khi rời màn | Unit test | `EditorProBrushesTest.expiredWhileChosen_keepsDrawing`: gói mở, `onBrushClick(GLOW)`, hết hạn: `brush.kind == GLOW`, `strokeSpec()!!.kind == GLOW`; `onStroke` một nét mới được nhận (`canUndo` tăng lịch sử thêm 1) |
| KB-3, tiêu chí 6: lần mở sau về "Pencil" (cổng c) | Unit test | `EditorProBrushesTest.reopenAfterExpiry_backToPencil`: `SavedStateHandle` có `brush = "SPRAY"`, `unlockedAt = 0`, `now = PRO_UNLOCK_MILLIS`: ViewModel mới, `brush.kind == PENCIL`, `savedState["brush"] == "PENCIL"`. Đối chứng cạnh nó: cùng handle, `now = PRO_UNLOCK_MILLIS - 1`: `brush.kind == SPRAY`. Thêm: handle có `brush = "INK"` khi hết hạn: vẫn `INK` |
| KB-3, tiêu chí 6: "Try again" cũng kiểm | Unit test | `EditorProBrushesTest.retryOpen_checksPro`: ViewModel mở với gói mở và `GLOW`; hết hạn; `open()`: `brush.kind == PENCIL` |
| KB-3, tiêu chí 7: một lượt mở cả 4, 8 cọ cơ bản không khóa | Unit test | `EditorProBrushesTest.proFlags`: `BrushKind.entries.filter { it.pro } == listOf(WATERCOLOR, GLOW, GRAIN, SPRAY)`; 8 cọ còn lại `pro == false`. `oneGrant_opensAllFour`: một `onProBrushesGranted(true)`, rồi `onBrushClick` từng cọ trong 4 cọ: mỗi lần `brush.kind` đúng cọ đó, `proUnlocked` vẫn `true`, `unlockWrites.size == 1` |
| KB-3, tiêu chí 7: cơ bản không khóa kể cả hết hạn | Compose UI test | `EditorProBrushSheetTest.basicTiles_neverLocked`: `adRequired = true`, `proUnlocked = false` (chưa mở và trường hợp hết hạn là cùng giá trị trạng thái): chạm lần lượt 8 ô cơ bản, mỗi lần `onBrushClick(kind)`, `onLockedBrushClick` không lần nào; cọ đang chọn là `GLOW` (đã hết hạn): ô `brush(GLOW)` vừa được chọn vừa có `brushLock(GLOW)` |
| Cổng b: khóa quảng cáo tắt khi thẻ đang hiện | Compose UI test | `EditorProBrushSheetTest.gateClosesWhileInviteShown_inviteAndLocksGo`: `adRequired` là `mutableStateOf(true)`, `proInvite = true`: thẻ hiện; đặt `false`: không node `PRO_INVITE`, không node `brushLock`; chạm `brush(GRAIN)` gọi `onBrushClick(GRAIN)` (không `onLockedBrushClick`, không `start`). Đặt lại `true`: dấu khóa hiện lại |
| Cổng b ở hộp thoại: lần bấm sau khi khóa tắt | Ghi chú | `RewardedAction.start()` của `:core:ads` đọc khóa ngay trước mỗi lần (R-08, test của `:core:ads` có sẵn); feature không giữ kết quả cũ của cổng: `ProBrushUnlock.adRequired` đọc mỗi lần vẽ (test trên) |
| Kho: đọc, ghi, đọc lại | Unit test Robolectric | `DefaultEditorRepositoryTest.brushPackUnlockedAt_readsBackInNewRepository`: đối chứng `brushPackUnlockedAt.first() == null`; `setBrushPackUnlockedAt(1_234L)`: `1_234L`; `newRepository()` trên cùng tệp: `1_234L`; tệp có chữ `editor_brush_pack_unlocked_at`. `nowMillis_isWallClock`: `abs(nowMillis() - System.currentTimeMillis()) < 5_000` |
| Kho: đọc lỗi thì thử lại | Unit test Robolectric | `DefaultEditorRepositoryTest.brushPackUnlockedAt_readError_nullThenRetries`: DataStore giả ném `IOException` lần đầu rồi trả `1_000`: phát `null` rồi `1_000`; log `warn` chỉ tên lớp lỗi (cùng khung với test thử lại của `brushPressure`) |
| 4 cọ vẽ đúng hồ sơ | Unit test | `BrushesTest.proBrushes_drawTheirOwnShape`: cùng nét ngang của `everyBrush_drawsItsOwnShape`: watercolor tâm alpha trong 90..130 (0.45 × 255 ≈ 115) và có mép mờ (`at(118)` trong 1..254); glow tâm trong 200..235 và vẫn có điểm ảnh ở `y = 125` (mép mờ rộng); grain có ít nhất 2 giá trị alpha khác nhau dọc nét; spray tâm < 140 và có ít nhất 2 giá trị alpha. Vòng đối chứng 12 ảnh khác nhau của test có sẵn tự gồm 4 cọ mới. Số đo tâm chạy thử khi viết test (bước 3); khác khoảng trên thì ghi số đo vào nhật ký và giữ ý định (tâm thấp hơn pencil, có mép mờ hay hạt) |
| Giao diện `brush-locked` | Screenshot test | `EditorScreenScreenshotTest.brushLocked_light`: `@Config(qualifiers = "w411dp-h891dp-xxhdpi")`, state như ảnh thiết kế (dự án "Bouncing ball", khung 12 / 48, cọ `INK`, cỡ 8, bảng `BRUSH`, `proInvite = true`, `proUnlocked = false`), `proBrushUnlock` giả `adRequired = true`, `captureRoboImage("src/test/screenshots/EditorScreen_brush-locked_light.png")`. `brushLocked_dark`: như trên, `night`, `captureRoboImage("src/test/screenshots/EditorScreen_brush-locked_dark.png")` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `brushLocked_small`: như trên ở `w360dp-h640dp-xxhdpi`, `captureRoboImage("src/test/screenshots/EditorScreen_brush-locked_small.png")`; cùng khung có test `EditorProBrushSheetTest.small_watchButtonReachable`: cuộn tới `PRO_WATCH` (`performScrollTo`), nút nằm trọn trong màn, không bị thanh tiêu đề che |
| Bảng `tool-brush` ghi lại | Screenshot test | Ba test có sẵn của `EditorScreen_tool-brush_light/dark/small.png` truyền `proBrushUnlock` giả `adRequired = true`, `proUnlocked = false`, `proInvite = false`: lưới 12 ô có 4 dấu khóa, không thẻ. Ghi lại: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được thấy 6 ảnh của mục 3.2; ảnh khác trả bằng `git checkout -- <ảnh>` |
| Đúng thiết kế (khi có `design/screens/`) | Screenshot test cùng tên với từng ảnh thiết kế, ảnh so sánh `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế | `EditorScreen_brush-locked_light.png`, `EditorScreen_brush-locked_dark.png` (hai test trên). Ảnh `tool-brush` cùng tên thiết kế lệch ở lưới cọ (câu hỏi 4) |
| Ảnh thiết kế của ticket khác | Screenshot test | Ảnh thiết kế của ticket khác (T-018, T-022, T-060, T-024 tới T-028, T-034 và sau): `EditorScreen_drawing_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_color-picker_light`, `EditorScreen_color-picker_dark`, `EditorScreen_more-menu_light`, `EditorScreen_more-menu_dark`, `EditorScreen_tour_light`, `EditorScreen_tour_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_layers_light`, `EditorScreen_layers_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_playing_light`, `EditorScreen_playing_dark`, `EditorScreen_sound_light`, `EditorScreen_sound_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_camera_light`, `EditorScreen_camera_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_frame-rate_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_reference_light`, `EditorScreen_reference_dark`, `EditorScreen_ruler_light`, `EditorScreen_ruler_dark`, `EditorScreen_symmetry_light`, `EditorScreen_symmetry_dark` |
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `EditorProBrushSheetTest.texts_matchDesignTable`: `string(editor_pro_title) == "Pro brushes"`, `editor_pro_body == "Watch one ad to unlock the 4 pro brushes for 24 hours."`, `editor_pro_watch == "Watch ad"`, nhãn 4 cọ "Watercolor", "Glow", "Grain", "Spray" |
| Bản tiếng Việt không đổi nghĩa "24 giờ", "4 cọ" | Compose UI test | `EditorProBrushSheetTest.vietnamese_body` với `@Config(qualifiers = "vi")`: `editor_pro_body` chứa "4" và "24 giờ" |
| Bảng 12 cọ mở được trên máy ảo | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-022-bang-co.txt`) | Kịch bản có sẵn, `consent decline` nên cổng đóng: 12 ô, không dấu khóa; chỉ đổi dòng đếm thành 12 |
| Luồng khóa, thẻ mời, xem quảng cáo thử, mở 24 giờ | Kiểm tra thủ công (máy thật: Remote Config, quảng cáo thật) | Trên bản staging, bật `is_show_editor_rw_brushes` ở Firebase staging (không có trong `StagingFeatureFlagsModule`, Firebase ghi đè được), đồng ý quảng cáo: mở bảng cọ, thấy 4 dấu khóa; chạm "Glow" thấy thẻ; "Watch ad" mở hộp thoại của `:core:ads`, xem hết quảng cáo thử: "Glow" được chọn, hết dấu khóa; log `adb logcat -v threadtime \| grep ' VGL\.'` có dòng `Pro brushes unlocked, ad watched: true` (ghi trong `onProBrushesGranted`) và sự kiện; đóng sớm một lần khác: không đổi |
| Hết hạn sau 24 giờ trên máy | Kiểm tra thủ công (máy thật: khác, chờ 24 giờ thật hay đổi giờ máy) | Không bắt buộc: phần này kiểm bằng unit test với đồng hồ giả; dev có thể đổi giờ máy thêm 24 giờ và mở lại dự án để thấy dấu khóa và cọ về "Pencil" |

**Ngoại lệ viết test trước:** bảy vector biểu tượng và chuỗi tài nguyên (chỉ là tài nguyên; ảnh chuẩn và `texts_matchDesignTable` kiểm sau); dòng đếm của tệp kịch bản `T-022-bang-co.txt` (chạy ở `device-session` cuối phiên, không thất bại trước được).

### 4.1. Chạy thử

- **Đã chạy thử:** Không cần (E dưới 2): rewarded qua `rememberRewardedAction`/`rememberRewardedAdRequired` lặp mẫu `ExportUnlock` của T-042; DataStore và `delay` theo thời gian ảo là mẫu sẵn có. Chạy thử: chưa chạy xong (không chạy `scripts/check.sh` trong phiên soạn plan vì giới hạn khoảng 30 phút của bước soạn plan cuối phiên; không có kỹ thuật lần đầu cần đo). Đã kiểm trong phiên soạn: 7 tệp biểu tượng tải được từ địa chỉ ở mục 3.1 (ngày 2026-12-09).
- **Lệnh:** `scripts/check.sh` (phiên chạy ở bước 5); `python3 scripts/existing-tests.py docs/features/editor/plans/T-023-goi-co-nang-cao.md` (existing-tests, kết quả ở mục 3.5).
- **Kết quả:** Không có số đo. Các khoảng alpha của `BrushesTest.proBrushes_drawTheirOwnShape` là ước tính từ hồ sơ, phiên đo khi viết test (mục 4, câu hỏi 3).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (quảng cáo: đưa vị trí rewarded `editor_rw_brushes` lên màn lần đầu, gắn với hành động mở gói), 4 (sự kiện phân tích mới `brush_pack_unlock_rewarded`). Mức Cao, cần duyệt chéo và người phụ trách sản phẩm biết trước khi duyệt.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module feature, khoảng 33 file, đổi giao diện công khai của `EditorRepository`, `EditorUiState.Ready`, `EditorSheetActions`, `EditorScreen`; thêm một tệp kịch bản đã có ở `:app` (chỉ dữ liệu) |
| B. Độ rõ của yêu cầu | 1 | Spec đã chốt, có thiết kế, câu 6 đã trả lời; AI tự quyết vài chi tiết: hồ sơ vẽ 4 cọ, đồng hồ khi giờ máy lùi, nội dung hộp thoại của `:core:ads` sau thẻ mời, ảnh `tool-brush` lệch thiết kế (mục 8) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM với đồng hồ giả và cổng giả; quảng cáo thật và 24 giờ thật chỉ kiểm tay trên máy thật |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt`, `EditorScreen.kt`, `EditorSheets.kt`, `Fakes.kt`, `EditorScreenScreenshotTest.kt` mà T-024 tới T-028, T-034 cũng sửa; sửa kịch bản của T-022 |
| E. Độ mới của kỹ thuật | 1 | Biến thể nhỏ của mẫu `ExportUnlock` (T-042) và `brushPressure` (T-022); hẹn giờ hết hạn bằng `transformLatest` + `delay` là mới với editor nhưng phổ biến |
| **Tổng** | 7 (tham khảo) | **Mức: Cao** (chạm điểm chặn 1, 4) |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: chỉ trong `:feature:editor`, trừ `app/src/deviceScenarios/T-022-bang-co.txt` (dữ liệu đếm). Dùng mà không sửa: `rememberRewardedAction`, `RewardedAdDialog`, `rememberRewardedAdRequired`, `LocalAdsController`, `AdPlacement.EDITOR_RW_BRUSHES` (`:core:ads`); `Analytics` (`:core:analytics`); `DataStore<Preferences>` dùng chung (`:core:data`). Khóa DataStore mới `editor_brush_pack_unlocked_at` (tiền tố `editor_` của T-022). Không có gì cần đề xuất về dự án mẫu.
- Task khác trong sprint có thể xung đột: T-024 tới T-028, T-034 (cùng sửa `EditorViewModel.kt`, `EditorScreen.kt`, `EditorSheets.kt`, `Fakes.kt`, `EditorScreenScreenshotTest.kt`, có thể ghi lại ảnh `tool-brush`). T-034 (gói hiệu ứng âm thanh) làm cùng mẫu 24 giờ: nên dùng lại cách của plan này (hàm thuần `proBrushesOpen` có thể tổng quát hóa khi đó, không làm ở đây). T-028 (layer) dùng `editor_rw_layer` cùng mẫu `rememberRewardedAction`.
- Đề xuất thứ tự chạy: sau T-022 và T-060 (đã merge); trước T-034. Không chạy cùng phiên trước một task khác sửa `EditorSheets.kt` hay ghi lại ảnh `tool-brush`, hoặc xếp task đó sau.

## 7. Điều kiện dừng riêng

- `:core:ads` không cho feature biết lần thưởng có kèm quảng cáo thật không (`fullScreenAdShowing` không còn trên `AdsController`): dừng, vì sự kiện phải chỉ ghi khi xem hết quảng cáo.
- Cần sửa `:core:ads` (ví dụ để bỏ hộp thoại sau thẻ mời): dừng, ngoài phạm vi và chạm điểm chặn 7.
- Phải đổi ảnh chuẩn ngoài sáu ảnh của mục 3.2 (ngoài nhiễu vẽ đã trả bằng `git checkout`).

## 8. Câu hỏi cho người duyệt

1. **Hộp thoại của `:core:ads` sau thẻ mời.** Thiết kế README mục 5 ghi "bấm nút mới mở hộp thoại rewarded của `:core:ads`", và `:core:ads` không có cách mở quảng cáo rewarded mà không qua hộp thoại (R-01, `RewardedAction.watch()` chỉ chạy khi hộp thoại đang hiện), nên người dùng hỏi hai lần (thẻ, rồi hộp thoại). Đề xuất của AI: giữ như thiết kế và R-01, hộp thoại tiêu đề "Pro brushes", nội dung là câu mời "Watch one ad to unlock the 4 pro brushes for 24 hours." (chuỗi `editor_pro_title`, `editor_pro_body` dùng chung với thẻ). Phương án khác: đề xuất về dự án mẫu một hàm của `:core:ads` mở quảng cáo thẳng khi feature đã có lời mời riêng (ticket riêng, rủi ro cao, `from-app`).
2. **Đồng hồ của 24 giờ.** `ads-business-rules.md` đo mọi khoảng bằng đồng hồ đơn điệu, nhưng đồng hồ đó về 0 khi máy khởi động lại, nên 24 giờ qua nhiều lần mở app phải dùng giờ hệ thống. Đề xuất của AI: giờ hệ thống; gói mở khi `0 <= bây giờ - mốc < 24 giờ`; giờ máy lùi về trước mốc thì coi như hết hạn (người dùng xem lại một quảng cáo), không cho mở mãi. Phương án khác: lùi giờ thì vẫn mở tới mốc + 24 giờ.
3. **Hồ sơ vẽ của 4 cọ.** Spec và thiết kế chỉ có tên và biểu tượng. Đề xuất của AI: chỉ dùng tham số sẵn có (mục 3.1: watercolor mờ nhẹ và trong, glow mép mờ rộng, grain có hạt, spray mờ có hạt), không thêm kỹ thuật vẽ mới (rắc chấm, cộng sáng), để giữ rủi ro E thấp; cọ đẹp hơn làm ở ticket sau nếu cần.
4. **Ảnh `tool-brush` lệch thiết kế.** Ảnh thiết kế `EditorScreen_tool-brush_*` (T-022) có 8 cọ; sau ticket này bảng luôn có 12. Đề xuất của AI: ghi lại ba ảnh chuẩn `tool-brush` với 12 ô, 4 dấu khóa, không thẻ (trạng thái thường gặp khi gói chưa mở), chấp nhận `design-compare.sh` lệch ở hàng thứ ba; không sửa ảnh thiết kế. Phương án khác: dựng lại `tool-brush` trên Figma với 12 ô trước khi chạy.
5. **Cổng tắt thì chọn cọ nâng cao không cần quảng cáo.** Theo spec mục 5 và MC-05, khóa `is_show_editor_rw_brushes` tắt (mặc định, tới khi nhóm A bật) hay chưa có đồng ý thì 4 cọ không có dấu khóa và chọn được ngay, không ghi mốc 24 giờ, không sự kiện; lần mở sau (`open()`) cọ nâng cao vẫn về "Pencil" vì gói không mở. Đề xuất của AI: làm như vậy. Xác nhận anh đồng ý rằng trước khi bật khóa, mọi người dùng có 12 cọ miễn phí.
6. **Chưa chạy thử bằng `scripts/check.sh`.** Phiên soạn plan cuối phiên có giới hạn khoảng 30 phút nên chưa chạy test tạm nào (mục 4.1); E dưới 2 nên quy tắc không bắt buộc. Các khoảng alpha của `BrushesTest.proBrushes_drawTheirOwnShape` và chiều cao bảng 578 dp là số tính, chưa đo. Đề xuất của AI: duyệt không cần chạy thử; phiên đo khi viết test ở bước 3 và giữ ý định như mục 4 ghi. Phương án khác: một phiên có người chạy test tạm đo hai số này trước khi duyệt.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện
