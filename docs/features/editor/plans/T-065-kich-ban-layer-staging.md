---
ticket: T-065
title: Kịch bản emulator của layer theo cấu hình staging
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 3                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: low              # low | medium | high
token_estimate: 6.6M         # trung vị cỡ S của scripts/token-usage.py estimate (9 task); việc nhỏ hơn trung vị, giữ số gợi ý
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at: 2026-12-20
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-065: KỊCH BẢN EMULATOR CỦA LAYER THEO CẤU HÌNH STAGING

## 1. Tóm tắt

Phần T-028 của kịch bản `app/src/deviceScenarios/T-025-hinh-va-chu.txt` giả định khóa `is_show_editor_rw_layer` tắt, nên tệp lỗi ở bước 49 trên bản staging, nơi mọi vị trí quảng cáo bật (FB-20261219-01). Plan viết lại đoạn đó theo staging: chờ câu đầy đủ `editor_layers_free`, thêm tới "5 / 5", thêm lần nữa thì hộp thoại rewarded của `:core:ads` hiện (tìm theo chuỗi, vì cửa sổ hộp thoại không đưa `testTag` thành `resource-id`), bấm "No, thanks" rồi kiểm vẫn "5 / 5", có "Layer 5", không có "Layer 6"; các bước T-062 và T-029 sau đó giữ nguyên. Chỉ một tệp kịch bản, không có code. Đã chạy cả tệp trên emulator cục bộ (API 31, bản `stagingDebug`), cả ở màn 320x640 mdpi như emulator CI: đạt, 98 bước, 194 giây (mục 4.1).

## 2. Hiểu yêu cầu

Nguồn: phản hồi `features/editor/feedback/FB-20261219-01-kich-ban-layer-gia-dinh-khoa-tat.md` (mức `nang`) và báo cáo `runs/RUN-20261219-01.md`, mục Kiểm thử trên máy ảo. App đúng spec; kịch bản sai. Các bước sau bước 49 (thêm tới layer 6 và hộp thoại của T-028, chọn vùng của T-062, bảng onion skin của T-029) chưa được kiểm trên emulator.

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-6 | Bảng "Layers" hiện "n / 5", danh sách layer và dòng "5 layers are free. Layers 6 to 10 unlock for this project with one ad." khi bấm thêm ở 5 layer sẽ hỏi quảng cáo; mở ngay hay chưa biết thì chỉ "5 layers are free." | Trên staging, vị trí `editor_rw_layer` bật (`StagingRemoteValuesModule.everyAdPlacementEnabled`) và cổng đồng ý mở sau `consent decline` (UMP vẫn cho quảng cáo không cá nhân hóa, `docs/ops/test-sessions.md`, mục 5, Hộp thoại đồng ý), nên là câu đầy đủ. Cổng chưa biết (null) thì là câu ngắn, nên kịch bản chờ câu đầy đủ, không kiểm một lần |
| KB-6 | Bấm thêm layer khi dưới 5 layer thì layer mới được thêm và chọn | Từ "2 / 5" thêm ba lần tới "5 / 5"; "Layer 5" có trong bảng |
| KB-7 | Bấm thêm layer thứ 6 khi vị trí bật và đã có đồng ý thì hộp thoại rewarded thẻ chung hiện "Unlock layers 6 to 10", lời mời, "Watch ad", "No, thanks" | Kiểm bốn chuỗi của hộp thoại (`editor_layer_unlock_title`, `editor_layer_unlock_body`, `ads_reward_watch`, `ads_reward_no_thanks`) |
| KB-7 | Bấm "No, thanks" thì lời mời đóng, dự án giữ 5 layer | Sau khi chạm: bảng "Layers" lại thấy, không còn tiêu đề hộp thoại, "5 / 5", không có "Layer 6", dòng đầy đủ vẫn hiện |

Không kiểm trên emulator: "Watch ad" xem hết quảng cáo thì mở layer 6 tới 10 (KB-7, tiêu chí 3 tới 5). Quảng cáo thử trên emulator CI có thể không có (no fill), và đóng nó cần nút trong `WebView` sau một đếm ngược; phần thưởng đã có test JVM của T-028 (`EditorLayerUnlockTest.granted_adWatched_unlocksAddsSixthAndLogs` và các test cùng lớp, `EditorRouteTest`), quảng cáo thật kiểm tay trên bản staging (câu hỏi 1).

Thiết kế tham chiếu: không đổi giao diện. Hộp thoại là thẻ chung của `:core:ads` (spec editor, câu hỏi 3).

ADR liên quan: ADR-0045 (staging bật mọi vị trí, hộp thoại đồng ý), ADR-0032 (ngân sách kịch bản emulator, lệch L1), ADR-0043 (test emulator chỉ chạy sau merge).

## 3. Giải pháp

### 3.1. Cách làm

Lấy tệp từ nhánh thử, không viết lại tay: `git fetch origin trial/T-065-kich-ban-layer` rồi `git show FETCH_HEAD:app/src/deviceScenarios/T-025-hinh-va-chu.txt > app/src/deviceScenarios/T-025-hinh-va-chu.txt` (chỉ tệp này; không `git checkout <rev> -- <thư mục>`). Trước khi chép, so cả tệp giữa mốc của plan và nhánh chính: `git diff b7f483d origin/main -- app/src/deviceScenarios/T-025-hinh-va-chu.txt`. Rỗng thì chép tệp từ nhánh thử như trên; khác (task trước trong phiên đã sửa tệp) thì sửa tay theo đúng các thay đổi dưới đây, giữ bước của task trước. Không xóa nhánh `trial/*` trước khi phiên xong.

Các thay đổi (so với nhánh chính `b7f483d`):

1. Dòng `criterion:`: phần T-027 nói câu đầy đủ của staging; phần T-028 thay "khóa tắt thì mở ngay 6 / 10 ... ảnh `layers-unlocked`" bằng "thêm lần nữa thì hộp thoại rewarded hiện ... (ảnh `layers-ad-dialog`), "No, thanks" đóng hộp thoại, giữ "5 / 5", không có "Layer 6", dòng đầy đủ vẫn hiện (ảnh `layers-declined`)". Các phần khác giữ nguyên chữ.
2. `timeout:` giữ 270 (mục 4.1, câu hỏi 2).
3. Ở "1 / 5" (bước 49, 50 cũ):

```text
# T-028, T-065: staging turns every placement on (StagingRemoteValuesModule.everyAdPlacementEnabled, ADR-0045), and a
# declined consent still lets ads load, so "Add layer" at five layers asks for an ad: the full line promises it (R-08).
# The gate is null for a moment after the editor opens (the short line), so the full line is waited for.
wait str=editor_layers_free 10
expect_no str=editor_layers_free_short
```

4. Sau `shot layers` (bảng đang "2 / 5", "Layer 2" chọn, "Layer 1" ẩn), thay khối T-028 cũ (từ chú thích tới `shot layers-unlocked`) bằng:

```text
# T-028, T-065: three more layers reach the five free ones; the sixth asks for the ad of layers 6 to 10 in the
# rewarded dialog of :core:ads. The dialog is a window of its own without testTagsAsResourceId, so its tags
# (rewarded_dialog_card) are not resource-ids: it is found by its strings. The steps on what is under it run after
# it closes, since uiautomator dumps the active window only. No ad is watched: a test ad on the CI emulator may
# not fill, and closing it needs a WebView button and a countdown; the grant is checked on the JVM (EditorLayerUnlockTest).
tap id=editor_layer_add
wait text="3 / 5" 10
tap id=editor_layer_add
wait text="4 / 5" 10
tap id=editor_layer_add
wait text="5 / 5" 10
tap id=editor_layer_add
wait str=editor_layer_unlock_title 10
expect str=editor_layer_unlock_body
expect str=ads_reward_watch
expect str=ads_reward_no_thanks
shot layers-ad-dialog
tap str=ads_reward_no_thanks
wait id=editor_sheet 10
expect_no str=editor_layer_unlock_title
expect text="5 / 5"
expect text="Layer 5"
expect_no text="Layer 6"
expect str=editor_layers_free
shot layers-declined
```

Rồi `back`, `wait id=editor_canvas 10`, `expect_no id=editor_sheet` và các bước T-062, T-029 giữ nguyên.

Vì sao từng bước đúng với code hiện tại:
- **Câu đầy đủ.** `LayersSheetBody` (`EditorSheets.kt`) chọn `editor_layers_free` khi `layerUnlock.adRequired == true`. `adRequired` là `rememberRewardedAdRequired(EDITOR_RW_LAYER)` (`EditorLayerUnlock.kt`), đọc `AdsController.rewardedSwitch` = `isEnabled(placement)` và `canRequestAds`. Trên staging, `is_show_editor_rw_layer` = `true` từ `StagingRemoteValuesModule.everyAdPlacementEnabled` (cấu hình Firebase giả của CI không ghi đè); `is_show_ads` mặc định bật; sau `consent decline`, `canRequestAds` vẫn đúng. Trước giá trị đầu, `adRequired` là null và dòng là câu ngắn, nên dùng `wait`. Bằng chứng lỗi cũ: `fail.xml` của TS-20261219-01 có câu đầy đủ.
- **Thêm tới 5.** `LayersHeaderEnd`: `state.layerUnlockNeeded` (`!extraLayersUnlocked && layers.size >= 5`) sai ở 2 tới 4 layer, nên ba lần chạm gọi `onLayerAdd`; lần thứ tư (ở 5) gọi `layerUnlock.start()`. Sau mỗi lần chạm có `wait text="n / 5" 10`: mỗi layer mới làm bảng cao thêm và đẩy nút "+" lên, nên lần chạm sau chỉ đọc vị trí nút khi bảng đã vẽ xong số mới.
- **"Không còn tiêu đề hộp thoại".** `wait id=editor_sheet 10` đã đủ cho thấy hộp thoại đóng (dump chỉ có cửa sổ đang hoạt động); `expect_no str=editor_layer_unlock_title` là câu phòng hờ, rẻ.
- **Hộp thoại.** `RewardedAction.start()` chờ giá trị đầu của cổng (bật) rồi đặt `ASKING`; `RewardedAdDialog` vẽ thẻ trong `Dialog` (cửa sổ riêng). Cửa sổ này không có `Modifier.exposeTestTagsForUiAutomator()`, nên `rewarded_dialog_card` không thành `resource-id`: bước cũ `expect_no id=rewarded_dialog_card` luôn qua, không kiểm gì. `uiautomator dump` lúc hộp thoại mở chỉ có cửa sổ hộp thoại (đã thấy khi chạy thử, mục 4.1), nên các bước về bảng chạy sau khi hộp thoại đóng.
- **"No, thanks".** `dismiss()` ở `ASKING` đặt `HIDDEN` và ghi `reward_dialog` `dismiss`; không gọi `onGranted`, không thêm layer. Bảng "Layers" vẫn mở (hộp thoại không đóng bảng). Layer đang chọn là "Layer 5" (layer mới được thêm và chọn).
- **Bước sau.** `back` đóng bảng như trước; công cụ chọn vùng và chip onion skin không phụ thuộc số layer, nên T-062 và T-029 chạy với 5 layer như với 6.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `app/src/deviceScenarios/T-025-hinh-va-chu.txt` | `criterion:` (phần T-027, T-028); bước "1 / 5" chờ `editor_layers_free`; khối T-028 sau `shot layers`: hộp thoại rewarded, "No, thanks", "5 / 5"; `timeout:` giữ 270 |

Nơi đọc tệp này: `scripts/device-scenario.py` (`check` trong `scripts/tests/run.sh` và `scripts/check.sh`; `run` ở `device-session.yml` qua `scripts/device-session.sh`). Gradle không đọc. Không tệp nào khác đọc ảnh `layers-unlocked` (chỉ là tên ảnh trong thư mục phiên thử); `grep -rn "layers-unlocked" scripts/ .github/ docs/ops/` không có kết quả.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có.
- Quảng cáo: Không chạm. Kịch bản chỉ mở và đóng hộp thoại của vị trí `editor_rw_layer` đã có, không xem quảng cáo; không đổi vị trí, định dạng hay tần suất.
- Sự kiện phân tích: Không chạm (bấm "No, thanks" ghi `reward_dialog` `dismiss` có sẵn của T-028 trên bản staging, dữ liệu của bản staging không gửi đi vì cấu hình Firebase giả, ADR-0012).
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm.

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** tệp chỉ chạy thật ở `device-session` sau merge (emulator CI API 34, màn 320x640 mdpi theo `FB-20261219-01-1.png`, bản `stagingRelease`); lần chạy thử dùng emulator cục bộ API 31, bản `stagingDebug`, ở 1080x2340 440 dpi và ở 320x640 mdpi (ép bằng `wm size`, `wm density`), đạt cả hai. uiautomator bỏ phần tử ngoài màn, nên ở 5 layer "Layer 5" và dòng đầy đủ phải cùng thấy: đã thấy ở 320x640 (mục 4.1).
- **Điều kiện chuyển:** `device-session` cuối phiên báo `T-025-hinh-va-chu.txt` lỗi hay "bỏ qua (hết thời gian)".
- **Cách làm thay:** không phải điều kiện dừng và không sửa tệp trong phiên (đã merge). Phiên đọc `fail.png`, `fail.xml` và các dòng `note` của tệp, ghi phản hồi mức `nang` vào `docs/features/editor/feedback/` (lỗi của kịch bản hay của app, kèm bằng chứng, như FB-20261219-01), ghi vào báo cáo phiên mục Kiểm thử trên máy ảo các bước chưa được kiểm, và đề xuất ticket sửa. Hết thời gian thì ghi số giây thật để chỉnh `timeout:`.

### 3.5. Hành vi đã có bị đổi

Không có: plan không sửa code Kotlin; chỉ đổi một tệp kịch bản emulator, không test JVM nào đọc nó.

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| Tệp đúng cú pháp, mọi `testTag` và tên chuỗi có thật | Script | `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-025-hinh-va-chu.txt` trả 0; `scripts/check.sh` (chạy `check` cho mọi tệp kịch bản) |
| KB-6 tiêu chí 1: staging hiện câu đầy đủ | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-025-hinh-va-chu.txt`) | `wait str=editor_layers_free 10`, `expect_no str=editor_layers_free_short` ở "1 / 5" |
| KB-6 tiêu chí 2: thêm tới 5 layer | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-025-hinh-va-chu.txt`) | Ba `tap id=editor_layer_add` từ "2 / 5", `wait text="5 / 5" 10` |
| KB-7 tiêu chí 1: layer thứ 6 mở hộp thoại rewarded | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-025-hinh-va-chu.txt`) | `wait str=editor_layer_unlock_title 10`, `expect` ba chuỗi còn lại, ảnh `layers-ad-dialog` |
| KB-7 tiêu chí 2: "No, thanks" giữ 5 layer | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-025-hinh-va-chu.txt`) | `tap str=ads_reward_no_thanks`, `wait id=editor_sheet 10`, không còn tiêu đề hộp thoại, "5 / 5", "Layer 5", không "Layer 6", câu đầy đủ, ảnh `layers-declined` |
| Các bước T-062, T-029 sau đó chạy tới cuối tệp | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-025-hinh-va-chu.txt`) | `summary.md` của `device-session` ghi tệp `đạt`; phiên mở năm ảnh `layers`, `layers-ad-dialog`, `layers-declined`, `select`, `onion` |
| KB-7 tiêu chí 3 tới 5: xem quảng cáo thật thì mở layer 6 tới 10 | Kiểm tra thủ công (máy thật: quảng cáo thật) | Trên bản staging: tạo dự án, thêm tới 5 layer, thêm lần nữa, "Watch ad", xem hết: "6 / 10", "Layer 6". Phần logic đã có test JVM của T-028 |

**Ngoại lệ viết test trước:** tệp kịch bản emulator là test chạy ở `device-session` cuối phiên, không "thất bại trước" được trong phiên; plan không có code để viết test trước. Lỗi cũ đã thấy thật ở TS-20261219-01 (bước 49), và tệp mới đã đạt khi chạy thử (mục 4.1).

### 4.1. Chạy thử

- **Đã chạy thử:** 2026-12-20, nhánh `trial/T-065-kich-ban-layer` từ `origin/main` `b7f483d`, commit `d78c442`, `c8cc971` (sửa chú thích: tên lớp test JVM) và `e7c4621` (chờ "3 / 5", "4 / 5" giữa các lần thêm, theo rà soát độc lập), đã đẩy lên origin. Chỉ đổi tệp kịch bản.
- **Lệnh:**
  - `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-025-hinh-va-chu.txt` và `check app/src/deviceScenarios/*.txt`: trả 0.
  - `scripts/check.sh` trên nhánh thử: xem dòng Kết quả.
  - Chạy thật trên emulator cục bộ: `./gradlew :app:assembleStagingDebug`, cài lên AVD API 31 (`google_apis`, arm64, tiếng Anh), rồi `DEVICE_SCENARIOS_GLOB=app/src/deviceScenarios/T-025-hinh-va-chu.txt scripts/device-scenario.py run --session <thư mục tạm> --package com.vgl.draw.animation.staging`. AVD API 36.1 không dùng được: `cmd package query-activities ... <gói>` trả "No activities found", nên `fresh` lỗi "không tìm thấy màn hình khởi động" (lỗi của máy thử, không liên quan plan; emulator CI là API 34).
- **Kết quả:**
  - `scripts/check.sh` trên nhánh thử: "Cổng chất lượng: QUA"; test JVM 4136, 0 lỗi; 221 ảnh screenshot; test script 1627 `ok`, 0 `not ok` (gồm `device-scenario.py check` mọi tệp).
  - Lần 2, màn như emulator CI: cùng AVD với `adb shell wm size 320x640` và `adb shell wm density 160` đặt trước khi chạy, tệp đã có hai bước chờ "3 / 5", "4 / 5": `đạt`, 98 bước, 194 giây. Nút "+" lên 60 px mỗi layer (chạm ở y = 488, 428, 368, 308, 248 cho layer 2 tới 6), nên bước chờ giữa các lần chạm là cần. Ảnh `layers-declined` ở 320x640: "5 / 5", năm dòng "Layer 5" tới "Layer 1" và dòng đầy đủ (hai dòng chữ, đáy khoảng y = 615) đều trong màn; bảng chiếm từ khoảng y = 188 tới đáy. Sau thay đổi này: `device-scenario.py check` mọi tệp trả 0; `scripts/tests/run.sh` "All script tests passed", 1627 `ok` (không chạy lại `check.sh`: phần Gradle không đọc tệp kịch bản).
  - Lần 1, 1080x2340 440 dpi, tệp chưa có hai bước chờ: `đạt`, 96 bước, 188 giây. Mốc: bước 49 (bước lỗi cũ) ở t=104 giây, đúng như lần CI lỗi (104 giây); hộp thoại hiện ở bước 63 (t=133); "No, thanks" ở bước 67 (t=137); hết khối T-028 ở bước 75 (t=151); T-062 và T-029 tới bước 96 (t=186).
  - Đã mở ảnh: `layers-ad-dialog` (thẻ "Unlock layers 6 to 10", lời mời, "Watch ad", "No, thanks" phủ lên bảng; dưới thấy câu đầy đủ), `layers-declined` (bảng "Layers" "5 / 5", "Layer 5" chọn, "Layer 1" ẩn, câu đầy đủ), `select`, `onion`.
  - Đối chứng bằng một tệp thử tạm (không commit) dừng ở hộp thoại với `expect id=rewarded_dialog_card`: bước đó lỗi "không thấy phần tử"; `fail.xml` chỉ có các nút của cửa sổ hộp thoại (16 nút, `resource-id` duy nhất `android:id/content`, chữ "Unlock layers 6 to 10", lời mời, "Watch ad", "No, thanks"), không có nút nào của bảng "Layers". Hai điều ghi ở chú thích của tệp là đúng: thẻ không có `resource-id`, và dump chỉ có cửa sổ đang hoạt động.
  - Một lần chạy tệp thử tạm khác lỗi ở phần mở đầu chung (bước 7 `wait id=onboarding_screen`): quảng cáo app open thử hiện sau khi bước 5 đã thấy màn onboarding, nên `tap_if text="Continue to app"` không chạm. Phần mở đầu này có sẵn từ T-011, không đổi trong plan (câu hỏi 3).
- **Ngân sách:** `timeout:` giữ 270. Đo được 188 và 194 giây; 194 cộng biên khoảng 40% là 270. Giảm về 220 chỉ còn biên 26 giây, dễ "lỗi" vì hết giờ khi máy CI chậm, làm mất đúng các bước plan này muốn kiểm.
  - Công thức của `docs/ops/test-sessions.md` mục 5 (tổng `timeout:` cộng 80 giây mỗi tệp cho trả máy và bằng chứng): 1650 + 8 × 80 = 2290 giây, so với `DEVICE_SCENARIOS_BUDGET` 1600. Trần của ADR-0032/L1 là (50 − 20) × 60 − 120 = 1680, làm tròn xuống 1600, bằng mặc định, nên không nâng được; plan không đổi tổng (vẫn 2290 như trước plan).
  - Tệp này chạy cuối theo tên, nên được min(270, thời gian còn lại − 60 − 20).
  - Số thật: RUN-20261212-01 chạy 8 tệp trong 743 giây (tệp này 133 giây); với tệp này khoảng 194 giây, cả lượt khoảng 743 + (194 − 133) ≈ 805 giây. Khi tới tệp này còn khoảng 1600 − 610 = 990 giây, trừ 80 còn 910, lớn hơn 270 nhiều: tệp được đủ 270 giây, không cần nâng ngân sách.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Kịch bản chỉ bấm "No, thanks" của hộp thoại có sẵn; không đổi vị trí, định dạng, tần suất quảng cáo, không đổi `:core:*`, CI hay quy trình.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 0 | Một tệp kịch bản, không có code |
| B. Độ rõ của yêu cầu | 0 | Spec KB-6, KB-7 đã xác nhận; phản hồi nêu rõ lỗi và hai phương án |
| C. Khả năng kiểm chứng tự động | 1 | `check` chạy trong `check.sh`; tệp chỉ chạy thật ở `device-session` sau merge (đã chạy thử đạt trên emulator cục bộ) |
| D. Ảnh hưởng chéo | 1 | Tệp của `:app` mà `device-session` chạy cho mọi đợt; không plan nào khác của đợt sửa tệp này (mục 6) |
| E. Độ mới của kỹ thuật | 1 | Lần đầu kịch bản đọc một hộp thoại Compose theo chuỗi; biến thể nhỏ của cách tìm `str=` đã có, đã chạy thử |
| **Tổng** | 3 | **Mức: Thấp** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `app/src/deviceScenarios/T-025-hinh-va-chu.txt` (tệp kịch bản chạy cuối theo tên ở `device-session`). Không sửa code nào.
- Task khác cùng đợt (thứ tự T-065, T-030, T-031, cùng `:feature:editor`): T-030 nối bước vào `app/src/deviceScenarios/T-024-to-mau.txt`, T-031 vào `T-022-bang-co.txt`; không task nào khác sửa `T-025-hinh-va-chu.txt` (chạy thử chồng `trial/stack-20261220`).
- Đề xuất thứ tự chạy: đầu đợt, vì nhỏ, không có code, và để `device-session` cuối phiên kiểm luôn các bước T-028, T-062, T-029 đang bị che.
- Task này dừng: T-030, T-031 không phụ thuộc; chạy tiếp trên nhánh chính. `device-session` cuối phiên khi đó lỗi lại ở bước 49 như FB-20261219-01: báo cáo phiên ghi rõ là lỗi đã biết của kịch bản, không ghi phản hồi mới.

## 7. Điều kiện dừng riêng

- `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-025-hinh-va-chu.txt` báo tag hay chuỗi không còn (code của `:feature:editor` hay `:core:ads` trên nhánh chính đã đổi sau plan): dừng, vì cần xem lại hành vi của app trước khi sửa kịch bản.

## 8. Câu hỏi cho người duyệt

1. **Không xem quảng cáo trong kịch bản.** Quảng cáo rewarded thử trên emulator CI có thể không có, và đóng nó cần chạm nút trong `WebView` sau đếm ngược; chính sách `AllowAfter(2)` còn cho mở khi không có quảng cáo hai lần, nên kết quả không cố định. Đề xuất của AI: chỉ kiểm hộp thoại và "No, thanks" trên emulator; đường "xem xong thì 6 / 10" giữ ở test JVM của T-028 và kiểm tay trên bản staging (dòng máy thật ở mục 4). Phương án khác: thêm bước "Watch ad" với `wait text="Close" | text="6 / 10" 60` (không đề xuất: chập chờn, và thêm khoảng 40 tới 60 giây).
2. **`timeout:` giữ 270.** Đo được 188 và 194 giây trên emulator cục bộ; lần CI lỗi tới bước 49 cũng 104 giây như máy cục bộ. Đề xuất của AI: giữ 270; tổng theo công thức vẫn 2290 so với ngân sách 1600 như trước plan, nhưng lượt thật khoảng 805 giây và tệp này được đủ 270 giây (mục 4.1). Phương án khác: 220, biên 26 giây (không đề xuất).
3. **Phần mở đầu chung có thể lỗi khi app open thử hiện muộn.** Khi chạy thử, một lần quảng cáo app open hiện sau khi `wait` đầu tiên đã thấy màn onboarding, nên `tap_if "Continue to app"` không chạm và bước `wait id=onboarding_screen 30` lỗi. Phần này có sẵn ở mọi tệp đi qua onboarding (từ T-011), không thuộc plan này và chưa thấy trên CI. Đề xuất của AI: không sửa trong plan này; nếu `device-session` gặp, ghi phản hồi riêng cho các tệp kịch bản (có thể thêm cặp chờ nút đóng như mục Quảng cáo toàn màn hình của `docs/ops/test-sessions.md`).
4. **Thẻ của hộp thoại rewarded không thấy được theo `id=`.** `RewardedAdDialog` của `:core:ads` không gắn `testTagsAsResourceId` cho cửa sổ hộp thoại, nên kịch bản tìm theo chuỗi. Đề xuất của AI: giữ cách tìm theo chuỗi. `str=` đọc tên chuỗi trong `res/values/`: từ Android 13 vẫn chạy khi máy để ngôn ngữ khác, vì `fresh` đặt ngôn ngữ riêng của app về tiếng Anh; dưới 13 trình chạy bỏ qua tệp (`bỏ qua (môi trường)`) khi máy không để tiếng Anh. Muốn tìm theo `id=` thì cần sửa `:core:ads` (điểm chặn 7, rủi ro cao), không làm trong ticket này.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật
- **Ghi chú:** Duyệt cả đợt 20261220-01 ngày 2026-12-20, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261220-01: ticket T-065, plan T-065, T-030, T-031 và danh sách RUN-20261220-01, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của các plan; đổi ticket T-030 sang rủi ro high, ticket T-031 sang cỡ M, rủi ro medium; đóng PR #120. Tôi vừa duyệt vừa duyệt chéo T-030 vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất. Ticket T-065 mới, duyệt cùng đợt.

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ. -->

### RUN-20261220-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #123, commit merge `d841440`, 2026-12-20 08:27 UTC).
- **Nhánh, PR:** `claude/T-065-kich-ban-layer`, PR #123. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:**
  - Phiên chính tự làm (một tệp, không giao phiên con).
  - `git diff b7f483d origin/main -- app/src/deviceScenarios/T-025-hinh-va-chu.txt` rỗng, nên tệp chép nguyên từ `trial/T-065-kich-ban-layer` (`e7c4621`) bằng `git show FETCH_HEAD:<tệp>`. Diff khớp đúng các thay đổi 1 tới 4 của mục 3.1; `timeout:` giữ 270.
  - Commit `405a599`.
- **Test viết trước:** ngoại lệ của mục 4 (tệp kịch bản chạy ở `device-session` cuối phiên). `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-025-hinh-va-chu.txt` trả 0.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 4 ghi chú:
  1. Kịch bản giờ giả định Firebase của bản đang chạy không tắt `is_show_editor_rw_layer`; CI dùng file Firebase giả nên đúng. Bản build từ dự án Firebase staging thật mà nhóm tắt vị trí này sẽ lỗi ở bước chờ câu đầy đủ.
  2. Một dòng chú thích dài hơn 120 ký tự (được phép).
  3. Phần mở đầu chung có thể lỗi khi quảng cáo app open hiện muộn (có sẵn, câu hỏi 3).
  4. Người rà soát không chạy được emulator; kết quả thật ở `device-session` cuối phiên.
- **Kết quả CI:**
  - Trên máy: `scripts/tests/run.sh` "All script tests passed" trên nhánh task (gồm `device-scenario.py check` mọi tệp); `scripts/check.sh` đầu phiên trên nhánh chính `aa0f079` QUA (4136 test JVM, 221 ảnh). Không chạy lại `check.sh` trên nhánh task: phần Gradle không đọc tệp kịch bản (như mục 4.1).
  - `pr-check` 50600241289 xanh, một vòng.
  - `main-guard` 50601869481 xanh (guard, ui-test).
- **Lệch so với plan:** Không có. Không có phần ngoài mục 3.2.
- **Việc còn lại:** kết quả của tệp ở `device-session` cuối phiên (mục Kiểm thử trên máy ảo của báo cáo phiên); KB-7 tiêu chí 3 tới 5 kiểm tay trên máy thật.
