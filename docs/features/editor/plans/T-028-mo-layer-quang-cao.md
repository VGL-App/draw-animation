---
ticket: T-028
title: Mở layer 6 đến 10 bằng quảng cáo có thưởng
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 18.9M        # trung vị cỡ M của scripts/token-usage.py estimate (24 task); ticket ghi S nhưng phạm vi gần T-023 (câu hỏi 7)
blocking_points: [ads, analytics] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-028: MỞ LAYER 6 ĐẾN 10 BẰNG QUẢNG CÁO CÓ THƯỞNG

## 1. Tóm tắt

Bấm "Add layer" khi dự án có 5 layer và chưa mở thêm thì màn vẽ gọi `start()` của hành động có thưởng `editor_rw_layer` (`rememberRewardedAction` và `RewardedAdDialog` của `:core:ads`, như `EditorProBrushes.kt` của T-023), thay cho "Coming soon" hiện nay. Được thưởng thì ViewModel ghi `extraLayersUnlocked = true` cho dự án, thêm layer thứ 6, ghi `layer_unlock_rewarded` khi có xem quảng cáo, và lưu ngay vào `project.json` qua `saveLayers` (cờ chỉ bật, không bao giờ tắt lại). Kiểm chứng bằng unit test ViewModel và kho, test giao diện Robolectric với cổng giả, một test `EditorRoute` không có `AdsController`, và hai ảnh cùng tên thiết kế `layer-locked` cộng một ảnh khung thấp.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-7 | Khi bấm thêm layer thứ 6 thì hiện lời mời "Unlock layers 6 to 10", "Watch one short ad to use up to 10 layers in this project.", nút "Not now" và "Watch ad" trong hộp thoại như thiết kế (câu hỏi 3) | Nút "Add layer" của bảng "Layers" (T-027) khi `project.layers.size >= 5` và `!project.extraLayersUnlocked` gọi `LayerUnlock.start()` thay cho `onLayerAdd`. `start()` của `:core:ads` mở `RewardedAdDialog` khi khóa `is_show_editor_rw_layer` bật và cổng đồng ý mở; khóa tắt (mặc định tới khi nhóm A bật) hay cổng đóng thì thưởng ngay, không hộp thoại (MC-05; câu hỏi 4). Hộp thoại dùng thẻ chung của `:core:ads`: tiêu đề "Unlock layers 6 to 10", nội dung là câu mời; hai nút của thẻ chung là "Watch ad" và "No, thanks" xếp dọc, không có biểu tượng đầu thẻ, khác thiết kế ("Not now", hai nút nằm ngang, biểu tượng layers): câu hỏi 1 |
| KB-7 | Khi bấm "Not now" thì lời mời đóng, dự án giữ 5 layer | Nút thứ hai của hộp thoại (`dismiss()` của `:core:ads`, R-01) không chạy `onGranted`: màn không gọi ViewModel, dự án giữ 5 layer. `:core:ads` đã có test (`RewardedActionTest.noThanks_closesDialog_runsNothing_logsShowThenDismiss`); ticket này kiểm phần của feature: chỉ `onGranted` mới đổi dự án |
| KB-7 | Khi bấm "Watch ad" và xem hết quảng cáo thì layer thứ 6 được thêm và dự án dùng được tới 10 layer mãi mãi; bảng "Layers" hiện "6 / 10" | `onGranted(adWatched)` gọi `EditorViewModel.onExtraLayersGranted(name = "Layer 6"/"Lớp 6", adWatched)`: bật `project.extraLayersUnlocked` (giới hạn `layerLimit` thành 10 qua thuộc tính sẵn có của T-027), thêm layer như `onLayerAdd` (một bước hoàn tác), ghi `layer_unlock_rewarded` khi `adWatched`, và chạy ngay một vòng lưu: `saveLayers` ghi cả cờ vào `project.json`. "Mãi mãi": cờ nằm trong dự án, không hết hạn; hoàn tác bước thêm layer không khóa lại (cờ không thuộc lịch sử) |
| KB-7 | Khi mở layer 6 đến 10 trong một dự án thì cần đúng 1 lượt xem; khi thêm layer thứ 6 ở một dự án khác thì lời mời hiện lại, cần mở riêng | Sau khi mở, thêm tới 10 layer không gọi `start()` nữa. Cờ theo dự án (`Project.extraLayersUnlocked`, `Project.create` đặt `false`), không có cờ chung của app. Lần thưởng thứ hai khi đã mở (đường hiếm: thưởng tới sau khi dự án đã mở) không ghi sự kiện, không đổi cờ |
| KB-7 | Khi đóng quảng cáo trước khi được thưởng thì không có layer nào được thêm | `:core:ads` không chạy `onGranted` khi quảng cáo đóng trước thưởng (R-04, `RewardedTurnsTest.dismissedBeforeReward_noGrant_anyPolicy`); phần feature: không có đường nào khác ngoài `onGranted` thêm layer thứ 6 hay bật cờ (test giao diện: `start()` không thưởng thì 5 layer) |

Thiết kế tham chiếu: `features/editor/design/README.md`, `design/screens/EditorScreen_layer-locked_light.png`, `EditorScreen_layer-locked_dark.png`, số liệu `design/context/EditorScreen_layer-locked_*.md` (hộp thoại 328 × 232 ở 42,300; tiêu đề `titleLarge`; câu mời `bodyMedium` màu `onSurfaceVariant`; nền `surfaceContainerHigh`, bo 20; lớp tối `#000000` 55 %; màn dưới là trạng thái vẽ, không mở bảng).

Spec mục 5: `editor_rw_layer`, rewarded, "Người dùng bấm "Watch ad"; mở layer 6 đến 10 cho cả dự án. Nhóm A", không bị `ads_interval` chặn, khóa `is_show_editor_rw_layer`; đã khai báo ở `AdPlacement.EDITOR_RW_LAYER` với `noAdPolicy = RewardedNoAdPolicy.AllowAfter(2)` (T-007, spec câu hỏi 4). Spec mục sự kiện: `layer_unlock_rewarded`, "Khi xem hết quảng cáo và mở layer 6 đến 10", không tham số.

ADR liên quan: ADR-0045 (quảng cáo qua `:core:ads`, rewarded MC-05, R-01 tới R-08), ADR-0012 và ADR-0027 (sự kiện phân tích qua `:core:analytics`), ADR-0019 (log), ADR-0020 (ảnh cùng tên thiết kế), ADR-0001 (feature chỉ phụ thuộc core), ADR-0031 (mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

Làm theo mẫu `EditorProBrushes.kt` (T-023) và `ExportUnlock.kt` (T-042).

**`EditorLayerUnlock.kt` (mới).**

- `internal class LayerUnlock(val start: () -> Unit)`.
- `@Composable internal fun rememberLayerUnlock(onGranted: (adWatched: Boolean) -> Unit): LayerUnlock`: `val ads = LocalAdsController.current`; `rememberRewardedAction(AdPlacement.EDITOR_RW_LAYER, onGranted = { onGranted(ads?.fullScreenAdShowing?.value == true) })` (như T-023: thưởng tới lúc quảng cáo còn che màn; thưởng không quảng cáo thì không); vẽ `RewardedAdDialog(action, stringResource(R.string.editor_layer_unlock_title)) { LayerUnlockBody() }`; trả `LayerUnlock(action::start)`.
- `@Composable internal fun LayerUnlockBody()`: `Text(stringResource(R.string.editor_layer_unlock_body), color = onSurfaceVariant, style = bodyMedium)`, dùng chung cho hộp thoại và screenshot test.

**`EditorUiState.Ready`.** Thêm thuộc tính tính sẵn `val layerUnlockNeeded: Boolean get() = !project.extraLayersUnlocked && project.layers.size >= ToolLimits.FREE_LAYER_LIMIT`.

**`EditorScreen.kt`.**

- `EditorRoute` và `EditorScreen` thêm tham số `layerUnlock: @Composable (onGranted: (Boolean) -> Unit) -> LayerUnlock = { rememberLayerUnlock(it) }` (như `proBrushUnlock`), `EditorRoute` chuyền xuống.
- Trong `EditorScreen`, cạnh `proUnlock`: khi `ready != null`, `val sixthName = stringResource(R.string.editor_layer_default_name, ToolLimits.FREE_LAYER_LIMIT + 1)`; `val layerUnlocker = layerUnlock { watched -> sheetActions.onExtraLayersGranted(sixthName, watched) }`. Gọi ở mọi trạng thái `Ready`, có bảng hay không, để thưởng tới sau khi bảng đóng vẫn tới ViewModel (như chú thích của `proUnlock`).
- `EditorRoute` nối `onExtraLayersGranted = viewModel::onExtraLayersGranted` vào `EditorSheetActions`.

**`EditorSheets.kt`.**

- `EditorSheetActions`: thêm `val onExtraLayersGranted: (String, Boolean) -> Unit = { _, _ -> }`.
- `EditorSheetHost(state, actions, unlock, modifier)` nhận thêm tham số cuối `layerUnlock: LayerUnlock = LayerUnlock {}` (cạnh `unlock: ProBrushUnlock`), truyền vào `LayersHeaderEnd(state, actions, layerUnlock)`; `EditorScreen` gọi `EditorSheetHost(..., layerUnlock = layerUnlocker ?: LayerUnlock {})`.
- `LayersSheetBody`: dòng `editor_layers_free` ("5 layers are free. Layers 6 to 10 unlock for this project with one ad.", thẻ `LAYERS_FREE`) chỉ vẽ khi `!state.project.extraLayersUnlocked`; sau khi mở, câu đó sai ("6 / 10" mà vẫn mời xem quảng cáo). Đề xuất ẩn, câu hỏi 10. Nút "Add layer": `onClick = { if (state.layerUnlockNeeded) layerUnlock.start() else actions.onLayerAdd(nextName) }`. Số đếm, tên và thẻ test giữ nguyên.

**`EditorViewModel.kt`.**

- `fun onExtraLayersGranted(name: String, adWatched: Boolean)`: chạy qua `afterHistory` như `onLayerAdd`. Không `Ready` thì log `info` `"Layers unlock: not ready"` và thôi. Dự án đã mở (thưởng thứ hai, đường hiếm): log `info` `"Layers already unlocked"`, không sự kiện, không đổi cờ, không thêm layer (tên màn đưa vào luôn là "Layer 6", sẽ trùng ở dự án đã có từ 6 layer; người dùng bấm thêm lại được ngay, không hỏi quảng cáo). Không `Ready` (thưởng tới trước khi dự án mở xong hay khi mở lỗi) thì thưởng mất: rủi ro chấp nhận, vì nút thêm chỉ có ở trạng thái `Ready` và `EditorViewModel` sống qua lần dựng lại activity; không giữ cờ chờ kiểu `KEY_PRO_PENDING` (câu hỏi 11). Chưa mở: `state.update { it.copy(project = it.project.copy(extraLayersUnlocked = true)) }`; `if (adWatched) analytics.log(AnalyticsEvent(EVENT_LAYER_UNLOCK_REWARDED))`; log `info` `"Layers unlocked, ad watched: $adWatched"`; `layersStale = true`; `addLayer(name)` (thêm layer thứ 6, đặt ngay trên layer đang chọn, chọn nó, đẩy `AddLayerStep`, `markUnsaved`); rồi `requestSave(SaveTrigger.TIMER)` để cờ được ghi ngay, không chờ 25 giây (người dùng vừa xem quảng cáo; app bị tắt trong lúc chờ thì mất lượt xem).
- `saveLayersOf`: gọi `repository.saveLayers(id, layers, extraLayersUnlocked = project.extraLayersUnlocked)`.
- Hằng `EVENT_LAYER_UNLOCK_REWARDED = "layer_unlock_rewarded"` cạnh `EVENT_BRUSH_PACK_UNLOCK_REWARDED`.
- KDoc của `onLayerAdd` bỏ câu "the invite to open layers 6 to 10 is T-028": nhánh giới hạn của `addLayer` giữ nguyên ("Coming soon" khi đủ 10, hay khi màn gọi `onLayerAdd` lúc đủ 5 chưa mở, đường màn không đi; câu hỏi 5).
- Hoàn tác: `AddLayerStep.projectAfter` chép dự án hiện tại (`project.copy(layers = ...)`), nên cờ giữ khi hoàn tác hay làm lại; không đổi `LayerStep.kt`.

**Kho.** `EditorRepository.saveLayers(id, layers, extraLayersUnlocked: Boolean = false)`, KDoc sửa theo (hiện ghi "nothing else of it changes": thành "and opens layers 6 to 10 when [extraLayersUnlocked]; a project already open stays open"); `DefaultEditorRepository.saveLayers` ghi `stored.copy(layers = layers, extraLayersUnlocked = stored.extraLayersUnlocked || extraLayersUnlocked)`: cờ chỉ bật, một vòng lưu với giá trị cũ không bao giờ khóa lại dự án đã mở. `Project` đã có trường `extraLayersUnlocked` trong `project.json` và tệp sao lưu (`:core:project`, `CanvasFormatTest`, `BackupFormatTest`); không đổi `:core:project`.

**Chuỗi.** `values/strings.xml`: `editor_layer_unlock_title` "Unlock layers 6 to 10", `editor_layer_unlock_body` "Watch one short ad to use up to 10 layers in this project.". `values-vi/strings.xml`: "Mở lớp 6 đến 10", "Xem một quảng cáo ngắn để dùng tới 10 lớp trong dự án này." (cùng cách gọi "lớp" với `editor_layers_free`). Nút của hộp thoại là chuỗi `ads_reward_*` của `:core:ads`, không sửa.

**Màn dựng lại, ra nền, cờ đổi giữa chừng.** Hành động có thưởng sống trong `EditorScreen`; `RewardedAction` giữ pha `ASKING` qua lần dựng lại activity, và thưởng tới sau khi composition bị bỏ vẫn chạy (`RewardedActionTest.compositionDisposedBeforeReward_actionStillRuns`). `onExtraLayersGranted` là hàm của ViewModel nên không mất khi màn dựng lại. Bước chờ tối đa 5 giây sau "Watch ad" thuộc `:core:ads` (khóa và lượt nạp); app ra nền giữa lúc chờ do `:core:ads` xử lý (không hiện quảng cáo khi app ở nền). Khóa `is_show_editor_rw_layer` tắt giữa lúc hộp thoại hiện: `start()` đã mở hộp thoại; "Watch ad" khi đó theo luật của `:core:ads` (câu hỏi 4). Feature không giữ tài nguyên theo khóa.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorLayerUnlock.kt` | `LayerUnlock`, `rememberLayerUnlock`, `LayerUnlockBody` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.layerUnlockNeeded` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `onExtraLayersGranted`, `saveLayersOf` truyền cờ, `EVENT_LAYER_UNLOCK_REWARDED`, KDoc `onLayerAdd` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Tham số `layerUnlock` của `EditorRoute` và `EditorScreen`; nối `onExtraLayersGranted` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | `EditorSheetActions.onExtraLayersGranted`; tham số `layerUnlock` của `EditorSheetHost` và `LayersHeaderEnd`; `LayersSheetBody` ẩn dòng `LAYERS_FREE` khi đã mở; nút thêm gọi `start()` khi `layerUnlockNeeded` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | Tham số `extraLayersUnlocked` của `saveLayers` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | `saveLayers` ghi cờ, chỉ bật |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | `editor_layer_unlock_title`, `editor_layer_unlock_body` |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Hai chuỗi tiếng Việt |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository.saveLayers` nhận tham số mới, ghi vào `savedExtraUnlocked` (danh sách) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorLayerUnlockTest.kt` | Unit test ViewModel (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorLayerUnlockSheetTest.kt` | Test giao diện Robolectric của nút thêm và hộp thoại (mục 4) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Hai test `saveLayers` với cờ |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Như `proFake`: trường `layerFake: LayerUnlock?`, `layerStarts`, `layerGrant`; `EditorRoute(..., layerUnlock = { onGranted -> layerGrant = onGranted; layerFake ?: rememberLayerUnlock(onGranted) })`; hàm `useLayerFake()` đặt `layerFake = LayerUnlock { layerStarts++ }`; ba test mới (mục 4) đặt `repository.project = sampleLayersProject(extraLayers = 1)` trước khi dựng; test dựng lại gọi `composeRule.activityRule.scenario.recreate()` rồi `setContent(content)` lại như `recreate_keepsHistory` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | `layerLocked_light`, `layerLocked_dark`, `layerLocked_small` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_layer-locked_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_layer-locked_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_layer-locked_small.png` | Ảnh chuẩn mới |
| Tạo | `docs/features/editor/design/review/EditorScreen_layer-locked_light_compare.png` | Ảnh so sánh của `scripts/design-compare.sh editor` |
| Tạo | `docs/features/editor/design/review/EditorScreen_layer-locked_dark_compare.png` | Ảnh so sánh |
| Sửa | `docs/features/editor/design/review/summary.md` | Hai dòng `layer-locked` do `design-compare.sh` ghi |

`summary.md` và hai ảnh `_compare.png` do `scripts/design-compare.sh editor` ghi; script vẽ lại cả thư mục `review/`: phiên trả mọi ảnh `_compare.png` khác đã đổi vì nhiễu bằng `git checkout -- <ảnh>` và giữ trong `summary.md` chỉ hai dòng `layer-locked`. Các nơi khác có chữ `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` là chương trình ghi ra chính tệp này (plan không sửa, chỉ chạy); `scripts/device-session.sh` và `.github/workflows/device-session.yml` nói tới `summary.md` của thư mục phiên thử, một tệp khác cùng tên; `scripts/tests/run.sh` kiểm các script đó trên dữ liệu thử của riêng nó. Ảnh chuẩn mới chỉ do `EditorScreenScreenshotTest` đọc. `saveLayers` đổi chữ ký: mọi chỗ gọi nằm trong `EditorViewModel.kt`, `Fakes.kt` và `DefaultEditorRepositoryTest.kt` (`grep -rn saveLayers feature/ app/`); chỗ gọi hai tham số ở test vẫn biên dịch nhờ giá trị mặc định.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có (màn vẽ đã sau cờ của T-018; không thêm cờ).
- Quảng cáo: `editor_rw_layer` (`AdPlacement.EDITOR_RW_LAYER`, rewarded, `AllowAfter(2)`, đã khai báo ở T-007 theo spec mục 5), đưa lên màn lần đầu qua `rememberRewardedAction` và `RewardedAdDialog`. Không thêm vị trí, không sửa `:core:ads`. Khóa `is_show_editor_rw_layer` mặc định tắt.
- Sự kiện phân tích: `layer_unlock_rewarded`, không tham số, có trong bảng sự kiện của spec; ghi qua `Analytics.log` của `:core:analytics` chỉ khi có xem quảng cáo. Các sự kiện quảng cáo (`reward_dialog`, `ad_reward_earned`, phễu `af_rewarded_*`) do `:core:ads` ghi.
- File R2: Không chạm.
- Dữ liệu cục bộ: trường `extraLayersUnlocked` đã có trong `project.json` (phiên bản định dạng không đổi); không khóa DataStore mới.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm (`:feature:editor` đã phụ thuộc `:core:ads` và `:core:analytics` qua plugin `template.android.feature`, dùng ở T-023).

### 3.4. Phương án dự phòng

Không có. Mọi API đã dùng trong cùng module ở T-023 (`rememberRewardedAction`, `RewardedAdDialog`, `fullScreenAdShowing`).

### 3.5. Hành vi đã có bị đổi

`python3 scripts/existing-tests.py` trên plan: 27 test "Cần xem trước", 154 "Nên xem" (phần lớn khớp vì tên chung `Loading`, `Ready`, `ComingSoon` của module khác). Các test của editor liên quan đã đọc:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| ViewModel: thêm layer khi đủ 5 chưa mở gửi `ComingSoon`, không thêm | Giữ ở ViewModel; màn không còn gọi `onLayerAdd` trong trường hợp đó mà gọi `LayerUnlock.start()` | `EditorLayersTest.add_atFive_comingSoonNothingAdded`, `add_unlocked_upToTen` | Giữ nguyên |
| Nút thêm của bảng "Layers" luôn gọi `onLayerAdd(nextName)` | Khi `layerUnlockNeeded` gọi `start()`, không gọi `onLayerAdd` | `EditorLayersSheetTest.rowTap_selects_eyeTap_toggles_addAdds` (dự án 4 layer: `added == ["Layer 5"]`, `comingSoonCalls == 0`); `fiveLayers_countFiveOfFive` (5 layer chưa mở: "5 / 5", không có chữ "Unlock" khi chưa bấm); `sheet_matchesDesignNumbers`, `touchTargets_atLeast48dp`, `smallScreen_layersSheet_allRowsReachable` (chỉ đo vị trí và cỡ nút thêm, không bấm) | Giữ nguyên cả năm: test bấm thêm dùng 4 layer (`layerUnlockNeeded` sai); hộp thoại chỉ hiện sau khi bấm, và không có `AdsController` thì `rememberLayerUnlock` không vẽ gì; nút thêm không đổi chỗ, cỡ hay thẻ |
| Dòng `LAYERS_FREE` luôn hiện dưới danh sách | Ẩn khi `extraLayersUnlocked` | `EditorLayersSheetTest.sheet_showsCountRowsAndFreeLine`, `smallScreen_layersSheet_allRowsReachable`, `sheet_matchesDesignNumbers` | Giữ nguyên: cả ba đo ở dự án chưa mở (`sampleLayersProject()` hay `extraLayers = 1`), dòng vẫn hiện. Test duy nhất dùng dự án đã mở (dòng 177, số đếm "/ 10") không kiểm dòng này: phiên đọc lại; có câu kiểm `LAYERS_FREE` thì viết lại thành "không có node `LAYERS_FREE`" |
| Đổi chữ ký `saveLayers` | Tham số thứ ba có mặc định | `EditorSelectionTest.layerChange_endsSelection_cellUnchanged`, `EditorLayersTest.*` (`onLayerAdd`, `undoAdd_*`, `strokeAndLayerChange_cellsThenLayersInOneRound`, `twoHundredFrames_fifthLayerNoInvite`) | Giữ nguyên: đọc `savedLayers` và `calls` của bản giả, không đổi nghĩa |
| `saveLayers(id, layers)` ghi `stored.copy(layers = layers)` | Ghi thêm cờ, chỉ bật | `DefaultEditorRepositoryTest` (hai test `saveLayers` của T-027), `EditorAutosaveTest` và `EditorLayersTest` đọc `savedLayers` | Giữ nguyên: tham số mới có mặc định `false`, cờ cũ `false` của dữ liệu test giữ `false`; `savedLayers` của bản giả không đổi |
| Ảnh chuẩn có sẵn | Không đổi: màn không mở bảng hay hộp thoại thì không vẽ gì mới (`rememberLayerUnlock` không có `AdsController` không vẽ gì) | `EditorScreenScreenshotTest` (mọi ảnh) | Giữ nguyên; ảnh nào đổi ngoài ba ảnh mới là lỗi (mục 7) |

## 4. Kiểm thử

Dữ liệu: dự án 5 layer chưa mở là `sampleLayersProject(extraLayers = 1)` (Background, Sketch ẩn, Shadow, Ball, "Layer 5"; layer đang chọn là "Layer 5", trên cùng); đã mở là cùng dự án với `extraLayersUnlocked = true`. ViewModel test dựng như `EditorLayersTest` (`FakeEditorRepository`, `MainDispatcherRule`, `RecordingAnalytics` của `Fakes.kt` như `EditorProBrushesTest`, `RecordingAppLogger`). Dựng lại và ra nền ở `EditorRouteTest` dùng `composeRule.activityRule.scenario.recreate()` và `moveToState(...)` như `recreate_keepsHistory` và các test đang có.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-7, tiêu chí 1: bấm thêm layer thứ 6 hiện lời mời | Compose UI test | `EditorLayerUnlockSheetTest.addAtFive_notUnlocked_startsUnlock`: bảng `LAYERS` mở với dự án 5 layer chưa mở, `LayerUnlock` giả đếm `starts`; bấm `EditorTestTags.LAYER_ADD`: `starts == 1`, `onLayerAdd` không được gọi. Đối chứng cùng lớp: `addBelowFive_addsWithoutAsking` (4 layer: `onLayerAdd("Layer 5")`, `starts == 0`) và `addAtFive_unlocked_addsWithoutAsking` (đã mở: `onLayerAdd("Layer 6")`, `starts == 0`) |
| KB-7, tiêu chí 1: chữ của lời mời | Compose UI test | `EditorLayerUnlockSheetTest.dialogCard_showsInviteText`: vẽ `RewardedAdDialogCard(title = stringResource(editor_layer_unlock_title), onWatch = {}, onNoThanks = {}) { LayerUnlockBody() }`: có chữ "Unlock layers 6 to 10", "Watch one short ad to use up to 10 layers in this project.", nút thẻ `RewardedAdDialogTestTags.WATCH` có chữ "Watch ad"; câu mời hiện đủ ở khung 411 × 891: lấy `TextLayoutResult` qua `GetTextLayoutResult` của node câu mời, `lineCount == 2` (thiết kế 280 × 40, hai dòng 20) và `getLineRight(i) <= ` bề rộng node với mọi dòng (`Text` không có `maxLines` nên không dùng `isLineEllipsized`, câu đó luôn qua) |
| KB-7, tiêu chí 1: chữ tiếng Việt | Compose UI test | `EditorLayerUnlockSheetTest.dialogCard_vietnamese` với `@Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")`: "Mở lớp 6 đến 10" và câu mời tiếng Việt |
| KB-7, tiêu chí 2: "Not now" giữ 5 layer | Compose UI test | `EditorLayerUnlockSheetTest.unlockNotGranted_keepsFive`: `LayerUnlock` giả mà `start()` không thưởng (như "No, thanks" hay đóng quảng cáo sớm): sau khi bấm thêm, `starts == 1` (lời mời đã được hỏi), `onLayerAdd` không được gọi, `onExtraLayersGranted` không được gọi, số đếm vẫn "5 / 5". Phần hộp thoại: `RewardedActionTest.noThanks_closesDialog_runsNothing_logsShowThenDismiss` của `:core:ads` (có sẵn) |
| KB-7, tiêu chí 3: xem hết thì thêm layer 6, "6 / 10" | Unit test ViewModel | `EditorLayerUnlockTest.granted_adWatched_unlocksAddsSixthAndLogs`: dự án 5 layer chưa mở; `onExtraLayersGranted("Layer 6", adWatched = true)`: `project.extraLayersUnlocked`, `layerLimit == 10`, 6 layer, layer mới tên "Layer 6" ở trên cùng và là `activeLayerId`, `canUndo`; sự kiện analytics, bỏ `project_open` ghi lúc mở dự án, đúng `[AnalyticsEvent("layer_unlock_rewarded")]` không tham số; log có `"Layers unlocked, ad watched: true"` và `"Layer add: count=6"`; không hiệu ứng `ComingSoon` |
| KB-7, tiêu chí 3: "6 / 10" trên bảng | Compose UI test | `EditorLayerUnlockSheetTest.grant_passesSixthName`: gọi `onGranted(true)` mà màn đưa cho `LayerUnlock` giả: `onExtraLayersGranted` nhận đúng `("Layer 6", true)`. `EditorRouteTest.addSixth_noAdsController_unlocksSixOfTen`: `EditorRoute` với `rememberLayerUnlock` thật, không `AdsController` (`start()` thưởng ngay): dự án 5 layer, mở bảng, bấm thêm: chữ `LAYERS_COUNT` là "6 / 10", `repository.savedExtraUnlocked.last() == true`, không sự kiện `layer_unlock_rewarded` (không có quảng cáo) |
| KB-7, tiêu chí 3: không có quảng cáo vẫn mở (`AllowAfter(2)`, khóa tắt) | Unit test ViewModel | `EditorLayerUnlockTest.granted_noAd_unlocksWithoutEvent`: `adWatched = false`: cờ bật, 6 layer, không sự kiện `layer_unlock_rewarded` (`analytics.events` chỉ có `project_open`), log `"Layers unlocked, ad watched: false"` |
| KB-7, tiêu chí 3: "mãi mãi" (lưu ngay, không khóa lại) | Unit test ViewModel | `EditorLayerUnlockTest.granted_savesFlagAtOnce`: sau `onExtraLayersGranted` và `runCurrent()` (không tiến 25 giây): `repository.savedExtraUnlocked == [true]`, `savedLayers.last().size == 6`. Đối chứng: `onLayerAdd` thường ở dự án đã mở rồi `runCurrent()` không ghi gì trước 25 giây. `granted_saveFails_flagWrittenNextRound`: `saveLayersOutcome = FAILED` cho lần đầu rồi `SAVED`: cờ vẫn bật trong `uiState`, vòng lưu kế (tiến `AUTOSAVE_DELAY_MILLIS`) ghi lại `true` |
| KB-7, tiêu chí 3: kho chỉ bật cờ | Unit test kho | `DefaultEditorRepositoryTest.saveLayers_writesExtraUnlocked`: dự án lưu chưa mở, `saveLayers(id, layers, extraLayersUnlocked = true)`: dự án ghi ra có `extraLayersUnlocked`. `saveLayers_neverLocksAgain`: dự án lưu đã mở, `saveLayers(id, layers)` (mặc định `false`): dự án ghi ra vẫn `extraLayersUnlocked` (đối chứng: cùng lời gọi trên dự án chưa mở ghi `false`) |
| KB-7, tiêu chí 3: hoàn tác không khóa lại | Unit test ViewModel | `EditorLayerUnlockTest.granted_thenUndo_keepsUnlock`: sau thưởng, `onUndo()`: 5 layer, `extraLayersUnlocked` vẫn bật, `layerLimit == 10`, `layerUnlockNeeded` sai; `onLayerAdd("Layer 6")` thêm được, không hiệu ứng |
| KB-7, tiêu chí 4: đúng một lượt xem | Unit test ViewModel | `EditorLayerUnlockTest.granted_thenAddToTen_noMoreAsk`: sau thưởng, `layerUnlockNeeded` sai ở 6 tới 10 layer; `onLayerAdd` 4 lần: 10 layer, không hiệu ứng; lần thứ 11 `[ComingSoon]`, giữ 10. `granted_whenAlreadyUnlocked_noSecondEvent`: dự án 5 layer đã mở, `onExtraLayersGranted("Layer 6", true)`: không sự kiện `layer_unlock_rewarded`, log `"Layers already unlocked"`, vẫn 5 layer, `revision` không đổi |
| KB-7, tiêu chí 4: dự án khác cần mở riêng | Unit test ViewModel | `EditorLayerUnlockTest.otherProject_stillLocked`: ViewModel thứ nhất mở dự án A và được thưởng; ViewModel thứ hai với một `FakeEditorRepository` thứ hai giữ dự án B (bản giả chỉ giữ một dự án, `open` so mã; B là `sampleLayersProject(extraLayers = 1)` chưa mở, như mọi dự án mới tạo): `layerLimit == 5`, `layerUnlockNeeded` đúng. Thêm `UiState`: `EditorLayerUnlockTest.layerUnlockNeeded_onlyAtFiveLocked` (4 layer chưa mở: sai; 5 chưa mở: đúng; 5 đã mở: sai) |
| KB-7, tiêu chí 3: bảng sau khi mở | Compose UI test | `EditorLayerUnlockSheetTest.freeLine_hiddenOnceUnlocked`: bảng `LAYERS`, dự án 6 layer đã mở (`sampleLayersProject(extraLayers = 2, extraLayersUnlocked = true)`): "6 / 10", không node nào thẻ `LAYERS_FREE`. Đối chứng cùng test: dự án 5 layer chưa mở có node `LAYERS_FREE` với chữ "5 layers are free. Layers 6 to 10 unlock for this project with one ad." |
| KB-7, tiêu chí 5: đóng quảng cáo sớm không thêm | Compose UI test và test có sẵn | `EditorLayerUnlockSheetTest.unlockNotGranted_keepsFive` (trên); `:core:ads` không gọi `onGranted` khi đóng trước thưởng (`RewardedTurnsTest.dismissedBeforeReward_noGrant_anyPolicy`, R-04, có sẵn) |
| Thưởng không ở `Ready` | Unit test ViewModel | `EditorLayerUnlockTest.granted_notReady_ignored`: `FakeEditorRepository(project = null)` (màn không vào `Ready`): `uiState` không đổi, không sự kiện, log `"Layers unlock: not ready"` |
| Thưởng tới sau khi màn dựng lại | Compose UI test | `EditorRouteTest.layerGrant_afterRecreate_unlocks`: `layerUnlock` giả ghi `onGranted` vào `layerGrant`; mở bảng ở dự án 5 layer, bấm thêm, dựng lại activity (cơ chế dựng lại sẵn có của `EditorRouteTest`), gọi `layerGrant!!(true)`: 6 layer, `extraLayersUnlocked`, một sự kiện `layer_unlock_rewarded` |
| Ra nền rồi trở lại trước khi thưởng | Compose UI test | `EditorRouteTest.layerGrant_afterBackground_unlocksOnce`: bấm thêm, `ActivityScenario.moveToState(CREATED)` rồi `RESUMED`, gọi `layerGrant!!(true)`: 6 layer, đúng một sự kiện, `savedExtraUnlocked` có `true` |
| Giao diện, đúng thiết kế | Screenshot test | `EditorScreenScreenshotTest.layerLocked_light`, `layerLocked_dark` (`@Config` mặc định của lớp, 411 × 891, `DesignStatusBar`, trạng thái vẽ như ảnh `drawing` của thiết kế, không bảng): `Box { Screen(...); lớp tối Modifier.background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)); RewardedAdDialogCard(title = editor_layer_unlock_title, onWatch = {}, onNoThanks = {}) { LayerUnlockBody() } căn giữa }`, ghi `"src/test/screenshots/EditorScreen_layer-locked_light.png"` và `"src/test/screenshots/EditorScreen_layer-locked_dark.png"`; rồi `scripts/design-compare.sh editor` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `layerLocked_small` với `@Config(qualifiers = "en-w360dp-h640dp-xxhdpi")`: cùng dựng, ghi `"src/test/screenshots/EditorScreen_layer-locked_small.png"`; hai nút của thẻ thấy đủ |
| Ảnh thiết kế của ticket khác | Screenshot test | Ảnh thiết kế của ticket khác (T-018, T-022 tới T-027, T-060, T-062 và sau): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` |
| Quảng cáo thật, khóa bật | Kiểm tra thủ công (máy thật: Remote Config, quảng cáo thật) | Bản staging, bật `is_show_editor_rw_layer` trên Firebase staging (không có trong `StagingFeatureFlagsModule`, Firebase điều khiển được): dự án 5 layer, mở "Layers", bấm thêm: hộp thoại "Unlock layers 6 to 10"; "No, thanks": vẫn "5 / 5"; bấm lại, "Watch ad", xem hết quảng cáo thử: "6 / 10", log `VGL.Editor` có `Layers unlocked, ad watched: true` (`onExtraLayersGranted`, nhánh chưa mở) rồi `Layer add: count=6`; thoát, mở lại dự án: "6 / 10", thêm tới 10 không hỏi; dự án khác đủ 5 layer: hộp thoại hiện lại; đóng quảng cáo trước khi được thưởng: vẫn "5 / 5" |
| Khóa tắt | Kiểm tra thủ công (máy thật: Remote Config) | Khóa `is_show_editor_rw_layer` tắt (mặc định): bấm thêm ở 5 layer thêm ngay layer 6, không hộp thoại, log `Layers unlocked, ad watched: false`, không sự kiện `layer_unlock_rewarded` (DebugView) |

Commit test của bước 3 gồm: phần mới của `Fakes.kt` (`saveLayers` ba tham số, `savedExtraUnlocked`), hai test của `DefaultEditorRepositoryTest.kt`, các tệp test mới, phần `layerUnlock`/`layerGrant` và ba test mới của `EditorRouteTest.kt`, ba test screenshot. Khung rỗng của bước 3: `LayerUnlock`, `rememberLayerUnlock` trả `LayerUnlock {}` và không vẽ gì, `LayerUnlockBody` rỗng; `layerUnlockNeeded` trả `false`; `onExtraLayersGranted` không làm gì; tham số `extraLayersUnlocked` của `saveLayers` bị bỏ qua; tham số `layerUnlock` có ở `EditorRoute`, `EditorScreen` và `EditorSheetHost` nhưng không dùng (nút thêm vẫn gọi `onLayerAdd`); hai chuỗi có giá trị. Test phải đỏ vì: `starts == 0` và `onLayerAdd` được gọi (`addAtFive_notUnlocked_startsUnlock`, và `unlockNotGranted_keepsFive` đỏ ở câu `starts == 1`); dòng `LAYERS_FREE` còn hiện khi đã mở (`freeLine_hiddenOnceUnlocked`); cờ không bật; không sự kiện; `savedExtraUnlocked` rỗng hay `false`; chữ của thẻ thiếu. `saveLayers_neverLocksAgain` có thể qua trên khung rỗng (khung rỗng giữ `stored.copy(layers = ...)`, cờ cũ giữ nguyên): bước đối chứng là `saveLayers_writesExtraUnlocked` cạnh nó, đỏ trên khung rỗng.

**Ngoại lệ viết test trước:** Ba ảnh chuẩn mới và hai ảnh so sánh thiết kế được ghi sau khi code xong (ảnh chuẩn không có trước code). Nối `viewModel::onExtraLayersGranted` vào `EditorSheetActions` trong `EditorRoute` có test qua `EditorRouteTest.addSixth_noAdsController_unlocksSixOfTen`, không phải ngoại lệ.

### 4.1. Chạy thử

Không cần (E dưới 2): `rememberRewardedAction`, `RewardedAdDialog`, `fullScreenAdShowing` và mẫu cổng giả đã chạy ở T-023 trong cùng module.

- **Đã chạy thử (một phần, 2026-12-18):** nhánh cục bộ `trial/T-028-layer-unlock` từ `origin/main` 95d6ff6, không đẩy: phần ViewModel và kho của mục 3.1 (`onExtraLayersGranted`, `saveLayersOf` truyền cờ, `saveLayers` ba tham số chỉ bật cờ, `EVENT_LAYER_UNLOCK_REWARDED`, bản giả `savedExtraUnlocked`) và một test tạm `EditorLayerUnlockTrialTest` với ba test theo câu của mục 4 (`granted_adWatched_unlocksAddsSixthAndLogs`, `granted_savesFlagAtOnce`, `granted_thenUndo_keepsUnlock`). Rồi phần giao diện của mục 3.1 (`EditorLayerUnlock.kt`, `layerUnlockNeeded`, hai chuỗi và bản tiếng Việt, `EditorSheetActions.onExtraLayersGranted`, tham số `layerUnlock` của `EditorRoute`, `EditorScreen`, `EditorSheetHost`, `LayersHeaderEnd`) và một test tạm `EditorLayerUnlockSheetTrialTest` với bốn test theo mục 4 (`addAtFive_notUnlocked_startsUnlock` kèm gọi `onGranted(true)` nhận `("Layer 6", true)`, `addBelowFive_addsWithoutAsking`, `addAtFive_unlocked_addsWithoutAsking`, `dialogCard_showsInviteText`). Chưa chạy thử: ba test `EditorRouteTest`, ba ảnh `layer-locked`, `design-compare.sh`.
- **Lệnh:** `timeout 20m ./gradlew :feature:editor:testDebugUnitTest --tests '*EditorLayerUnlockTrialTest*' --tests '*DefaultEditorRepositoryTest*' --tests '*EditorLayersTest*' --max-workers=2`, rồi `timeout 20m ./gradlew :feature:editor:testDebugUnitTest --max-workers=2`. Chưa chạy `scripts/check.sh` (E dưới 2, không bắt buộc; giới hạn thời gian của phiên soạn plan).
- **Kết quả:** lần đầu 57 test, 2 đỏ, cả hai do câu khẳng định của test tạm: `RecordingAnalytics.events` có sẵn `project_open` (ghi lúc mở dự án, tham số `frame_count`, `layer_count`), nên câu "đúng `[layer_unlock_rewarded]`" phải lọc bỏ `project_open` (mục 4 đã sửa theo). Sau khi sửa: cả module `:feature:editor` qua (618 test, 0 lỗi; với phần giao diện: 622 test, 0 lỗi, khoảng 1 phút), gồm các test có sẵn đọc `savedLayers` (đổi chữ ký `saveLayers` không làm đỏ test nào). `granted_savesFlagAtOnce` qua với `runCurrent()` không tiến đồng hồ: vòng lưu chạy ngay, `savedExtraUnlocked == [true]`, 6 layer. Hoàn tác giữ cờ (`AddLayerStep.projectAfter` chép dự án hiện tại) đúng như mục 3.1.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (quảng cáo: đưa vị trí rewarded `editor_rw_layer` lên màn lần đầu, gắn với hành động thêm layer), 4 (sự kiện phân tích mới `layer_unlock_rewarded`). Mức Cao, cần duyệt chéo.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module feature, khoảng 21 file (gồm 3 ảnh chuẩn, 2 ảnh so sánh); đổi chữ ký `EditorRepository.saveLayers`, `EditorRoute`, `EditorScreen`, `EditorSheetActions` |
| B. Độ rõ của yêu cầu | 1 | Spec đã chốt, có thiết kế; còn lệch giữa thẻ chung của `:core:ads` và thiết kế (câu hỏi 1), lưu ngay (câu hỏi 2) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM với cổng giả; quảng cáo thật chỉ kiểm tay |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt`, `EditorScreen.kt`, `EditorSheets.kt`, `Fakes.kt`, `EditorRouteTest.kt`, `EditorScreenScreenshotTest.kt` mà T-029, T-030 và các ticket sau của editor cũng sửa |
| E. Độ mới của kỹ thuật | 1 | Lặp lại mẫu T-023 |
| **Tổng** | 7 (tham khảo) | **Mức: Cao** (chạm điểm chặn 1, 4) |

## 6. Ảnh hưởng chéo

- `EditorViewModel.kt`, `EditorSheets.kt`, `EditorScreen.kt`, `Fakes.kt`, `EditorScreenScreenshotTest.kt`, `EditorRouteTest.kt`: các plan sau của editor (T-029, T-030, T-034 âm thanh có thưởng) cũng sửa; xếp nối tiếp, không chạy song song.
- `EditorRepository.saveLayers` đổi chữ ký (thêm tham số có mặc định): plan khác dùng bản giả phải giữ tham số thứ ba.
- `docs/features/editor/design/review/summary.md`: mọi plan có ảnh thiết kế của editor cùng ghi; chỉ giữ dòng của mình.
- Bộ nhớ với 10 layer (câu hỏi 6 của plan T-027 giao cho T-028): plan này không đổi cách giải mã ô; câu hỏi 6.
- Đề xuất thứ tự chạy: sau T-027 (đã xong), trước T-029, T-030.

## 7. Điều kiện dừng riêng

- `:core:ads` không cho feature biết lần thưởng có kèm quảng cáo không (`fullScreenAdShowing` không còn trên `AdsController`): dừng, vì sự kiện chỉ ghi khi xem hết quảng cáo.
- Cần sửa `:core:ads` (ví dụ đổi nút "No, thanks" thành "Not now" hay thêm biểu tượng đầu thẻ): dừng, ngoài phạm vi, chạm điểm chặn 7.
- Phải đổi ảnh chuẩn ngoài ba ảnh của mục 3.2 (ngoài nhiễu vẽ đã trả bằng `git checkout`).

## 8. Câu hỏi cho người duyệt

1. **Hộp thoại chung của `:core:ads` khác thiết kế.** Thiết kế `layer-locked` có biểu tượng layers trên tiêu đề, hai nút nằm ngang "Not now" (chữ `primary`) và "Watch ad" (có biểu tượng `smart_display`), tiêu đề `titleLarge`. `ads-guide.md` mục 4 buộc màn thật dùng `RewardedAdDialog`, thẻ của nó có tiêu đề `headlineSmall`, nội dung, rồi "Watch ad" (cao 56 dp) và "No, thanks" xếp dọc; chuỗi `ads_*` không sửa ở module mẫu. Các điểm lệch đo được giữa `RewardedAdDialogCard` và số liệu thiết kế: (i) bề rộng: thiết kế 328 dp, thẻ chung `widthIn(max = DialogMaxWidth)` với `DialogMaxWidth = 312.dp`; (ii) nút "Watch ad" cao 56 dp, bo 28 dp, rộng hết thẻ (thiết kế 136 × 48, bo 14, có biểu tượng); (iii) "No, thanks" màu `onSurfaceVariant` (thiết kế "Not now" màu `primary`), nằm dưới "Watch ad"; (iv) không có biểu tượng layers 28 dp trên tiêu đề; tiêu đề `headlineSmall` thay `titleLarge`; (v) lớp tối của màn thật là lớp mờ của `Dialog` hệ thống, không phải lớp `scrim` 55 % mà screenshot test tự vẽ, nên ảnh `layer-locked` và ảnh so sánh không phản ánh đúng màn thật ở phần nền; (vi) `:app` chưa có bản dịch `ads_reward_*` (`ads-guide.md`, mục 4), nên trên máy tiếng Việt tiêu đề và câu mời tiếng Việt nhưng hai nút vẫn tiếng Anh (đã có từ T-023, hộp thoại cọ nâng cao). Đề xuất của AI: dùng thẻ chung (tiêu đề và câu mời đúng thiết kế), chấp nhận các điểm lệch trên; tiêu chí "nút Not now" của KB-7 hiểu là nút từ chối của thẻ chung ("No, thanks"). Phương án khác: (a) đề xuất về dự án mẫu một tham số nhãn nút từ chối và một khe biểu tượng cho `RewardedAdDialog` (`from-app`, ticket riêng, rủi ro cao); (b) sửa thiết kế theo thẻ chung. Phải trả lời trước khi duyệt (`risk-scoring.md`, mục 4, điều kiện 3).
2. **Lưu cờ ngay sau thưởng.** Plan chạy một vòng lưu ngay (`requestSave(SaveTrigger.TIMER)`) thay vì chờ 25 giây của tự lưu, để app bị tắt sau khi xem quảng cáo không mất lượt xem. Vòng lưu ghi cả ô vẽ đang chờ (như vòng thường). Đề xuất của AI: làm như vậy.
3. **Cổng tắt thì mở không cần quảng cáo.** Theo spec mục 5 và MC-05, khóa `is_show_editor_rw_layer` tắt (mặc định tới khi nhóm A bật) hay chưa có kết quả đồng ý thì bấm thêm ở 5 layer mở ngay layer 6 đến 10 cho dự án, ghi cờ lâu dài, không sự kiện. Tương tự `AllowAfter(2)`: lần thứ hai liên tiếp không có quảng cáo thì mở không quảng cáo. Đề xuất của AI: làm như vậy (như T-023 câu hỏi 5); xác nhận anh đồng ý rằng mọi dự án tạo trước khi bật khóa mà đã chạm 5 layer sẽ được 10 layer miễn phí mãi mãi.
4. **Khóa tắt giữa lúc hộp thoại đang hiện.** Theo `RewardedAction` của `:core:ads`, "Watch ad" khi khóa vừa tắt thì hành động chạy ngay (không quảng cáo, `adWatched = false`): dự án mở, không sự kiện. Đề xuất của AI: chấp nhận (luật chung MC-05, không phải của feature).
5. **Đủ 10 layer vẫn "Coming soon".** Ticket không nói gì khi bấm thêm ở 10 layer; ViewModel hiện gửi `ComingSoon` (T-027). Đề xuất của AI: giữ nguyên trong ticket này (không có tiêu chí); một ticket sau đổi thành thông báo "10 layers is the most" hay làm mờ nút, cần thiết kế và chữ.
6. **Bộ nhớ với 10 layer.** Plan T-027 câu hỏi 7 giao cho T-028 quyết có giải mã ô của layer ẩn không (10 layer ở 1080p tới 80 MB cho khung đang mở). Đề xuất của AI: không đổi trong ticket này (giữ phạm vi S, không có tiêu chí bộ nhớ trong KB-7); T-061 (thiếu bộ nhớ) đã có đường báo lỗi khi cấp phát thất bại. Nếu anh muốn giới hạn bộ nhớ, tách ticket riêng.
7. **Cỡ ticket.** Ticket ghi S; phạm vi khoảng 21 file và khoảng 20 test mới, gần T-023 (cỡ M). Plan ghi `token_estimate` cỡ M (18.9M). Đề xuất của AI: người đổi cỡ ticket sang M khi duyệt.
8. **Nhân bản dự án.** Spec không nói dự án nhân bản (`:feature:projects`) có giữ layer 6 đến 10 đã mở không; kho dự án chép nguyên `project.json` nên cờ đi theo bản sao. Đề xuất của AI: giữ như vậy (bản sao đã có tới 10 layer, khóa lại sẽ mất layer); không sửa trong ticket này.
9. **Chạy thử chỉ một phần.** E dưới 2 nên không bắt buộc. Phần ViewModel, kho và nút thêm đã chạy thử (mục 4.1, cả module qua); `EditorRoute` với `rememberLayerUnlock` thật, ba ảnh `layer-locked`, `design-compare.sh` và `scripts/check.sh` chưa chạy do giới hạn 40 phút của phiên soạn plan. Phần đó lặp lại mẫu `EditorProBrushes.kt` đã qua ở T-023. Đề xuất của AI: duyệt như vậy; nếu anh muốn, phiên soạn plan sau chạy thử phần giao diện trước khi duyệt.
10. **Dòng "5 layers are free..." sau khi đã mở.** Bảng "Layers" (T-027) luôn hiện `editor_layers_free` ("5 layers are free. Layers 6 to 10 unlock for this project with one ad."); sau khi mở, bảng đã "6 / 10" mà câu vẫn mời xem quảng cáo. Thiết kế không có trạng thái bảng đã mở. Đề xuất của AI: ẩn dòng khi `extraLayersUnlocked` (mục 3.1, test `freeLine_hiddenOnceUnlocked`), không thêm chữ mới cần dịch và duyệt. Phương án khác: đổi thành câu khác (ví dụ "Layers 6 to 10 are open for this project."), cần chữ tiếng Việt và người duyệt chữ; hoặc giữ nguyên (câu sai sau khi mở).
11. **Thưởng tới lúc màn không ở `Ready`.** Thưởng chỉ đến sau khi người dùng bấm nút thêm ở trạng thái `Ready`, và `EditorViewModel` sống qua lần dựng lại activity, nên đường mất thưởng chỉ còn khi tiến trình bị hệ điều hành dừng lúc quảng cáo đang hiện (khi đó `onGranted` không chạy). Đề xuất của AI: chấp nhận rủi ro này, không giữ cờ chờ trong `SavedStateHandle` như `KEY_PRO_PENDING` của T-023. Phương án khác: lưu cờ chờ, cộng thêm test dựng lại tiến trình.

### Rà soát độc lập của plan này (2026-12-18)

Một agent ngữ cảnh mới, chỉ đọc, rà plan theo `docs/ops/pre-run-review.md`: 0 chặn, 3 nên sửa, 7 ghi chú. Plan đã sửa như sau.

- **Nên sửa 1:** dòng `editor_layers_free` vẫn hiện sau khi mở. Xử lý: mục 3.1 và 3.2 ẩn dòng trong `LayersSheetBody`, mục 4 thêm test `freeLine_hiddenOnceUnlocked`, mục 3.5 thêm dòng (ba test có sẵn đo ở dự án chưa mở nên giữ nguyên), câu hỏi 10.
- **Nên sửa 2:** `unlockNotGranted_keepsFive` qua được trên khung rỗng. Xử lý: test thêm câu `starts == 1` và `onLayerAdd` không được gọi; câu "Test phải đỏ vì" có nhắc tới test này.
- **Nên sửa 3:** câu hỏi 1 chưa đủ các điểm lệch. Xử lý: câu hỏi 1 liệt kê bề rộng 312 so với 328 dp, nút 56 dp, màu nút từ chối, lớp mờ của `Dialog` khác `scrim` của screenshot, và việc chưa dịch `ads_reward_*`.
- **Ghi chú, đã sửa trong plan:**
  - Nhánh "đã mở" của `onExtraLayersGranted` từng thêm một layer với tên cố định "Layer 6". Nay nhánh này không thêm layer (mục 3.1; test `granted_whenAlreadyUnlocked_noSecondEvent` viết lại). Lần chạy thử ở mục 4.1 dùng bản cũ của nhánh này, nhưng không test tạm nào đi qua nhánh đó.
  - Thưởng mất khi màn không ở `Ready`: ghi là rủi ro chấp nhận (mục 3.1, câu hỏi 11).
  - `dialogCard_showsInviteText` từng dùng `isLineEllipsized`, câu luôn qua vì `Text` không có `maxLines`. Nay kiểm `lineCount == 2` và `getLineRight` không vượt bề rộng node.
  - Mục 3.2 của `EditorRouteTest.kt` ghi rõ bản giả `layerFake ?: rememberLayerUnlock(onGranted)`, `useLayerFake()`, dữ liệu dự án và cách dựng lại.
  - KDoc của `EditorRepository.saveLayers` sửa theo tham số mới (mục 3.1).
- **Ghi chú còn lại:** các ghi chú khác không cần sửa plan.

## 9. Quyết định duyệt

<!-- Người duyệt điền. -->

## 10. Nhật ký thực hiện

<!-- Phiên tự chạy điền. -->
