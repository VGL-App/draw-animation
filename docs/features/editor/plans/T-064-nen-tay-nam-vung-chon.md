---
ticket: T-064
title: Nền tay nắm vùng chọn theo token canvas
status: done                   # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 3                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: low              # low | medium | high
token_estimate: 8.5M         # trung vị cỡ S của scripts/token-usage.py estimate (8 task); việc nhỏ hơn trung vị, giữ số gợi ý
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at: 2026-12-19
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-064: NỀN TAY NẮM VÙNG CHỌN THEO TOKEN CANVAS

## 1. Tóm tắt

Nền bốn tay nắm của vùng chọn đang viết cứng `android.graphics.Color.WHITE` (`EditorCanvas.kt`, `drawSelectionBox`); thiết kế dùng token `canvas` (#FFFFFF sáng, #FAFAF7 tối). Plan đọc `AppTheme.colors.canvas` trong `EditorCanvas` và truyền xuống `drawFrame`, `drawSelectionBox`, như `boxColor` đang truyền `secondary`. Test `EditorSelectionBarTest.box_handlesWhiteWithSecondaryLine` viết lại thành hai test sáng, tối đo điểm ảnh của tay nắm; ảnh chuẩn `EditorScreen_tool-select_dark` ghi lại (ảnh sáng và `_small` không đổi vì `canvas` sáng là #FFFFFF). Đã chạy thử đủ trên nhánh `trial/T-064-nen-tay-nam` (mục 4.1).

## 2. Hiểu yêu cầu

Nguồn: điểm nên sửa của rà soát độc lập T-062 (PR #110), báo cáo phiên `docs/runs/RUN-20261212-01.md`, mục Cần người kiểm tra, dòng đầu; anh Nhật đồng ý làm thành ticket trong đợt 20261219-01.

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-5 | Khi chọn công cụ chọn vùng và khoanh một vùng thì thanh thao tác nổi hiện cạnh vùng chọn với di chuyển, đổi cỡ, xoay, lật, chép, xóa; mỗi thao tác chỉ đổi phần trong vùng chọn. | Chỉ phần hình của vùng chọn: bốn tay nắm có nền đúng token `canvas` của theme đang dùng, như thiết kế `tool-select`. Hành vi chọn vùng và thanh thao tác của T-062 giữ nguyên |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_tool-select_light`, `EditorScreen_tool-select_dark`. Số liệu: `design/context/EditorScreen_tool-select_dark.md` dòng 108 đến 111 (bốn "Handle" 10 × 10, "nền #FAFAF7 (canvas), viền #6EA8FF (secondary), dày 2.0"); bản sáng cùng dòng: "nền #FFFFFF (onPrimary, …, canvas), viền #2F6FE0 (secondary)". Token có sẵn: `AppColors.canvas` (`core/designsystem/.../theme/AppColors.kt`: sáng `0xFFFFFFFF`, tối `0xFFFAFAF7`), đọc qua `AppTheme.colors.canvas`.

ADR liên quan: ADR-0008 (designsystem là bản gốc; không viết cứng màu), ADR-0020 (screenshot test cùng tên ảnh thiết kế), ADR-0031 (viết lại câu khẳng định cũ trái plan).

## 3. Giải pháp

### 3.1. Cách làm

Trong `EditorCanvas.kt`:

- `EditorCanvas`: cạnh `val boxColor = MaterialTheme.colorScheme.secondary` thêm `val handleColor = AppTheme.colors.canvas` (import `com.vgl.draw.animation.core.designsystem.theme.AppTheme`; `:feature:editor` đã phụ thuộc `:core:designsystem` qua plugin feature), truyền `handleColor = handleColor` vào lời gọi `drawFrame` duy nhất.
- `drawFrame(...)`: thêm tham số `handleColor: Color` ngay sau `boxColor`; KDoc thêm câu "The handles of a selection are filled with [handleColor]."; lời gọi `drawSelectionBox(canvas, floating.corners(shown), scale, boxColor, handleColor)` (xuống dòng thành khối `if { }` vì quá 120 ký tự).
- `drawSelectionBox(canvas, corners, scale, color, fillColor: Color)`: `val fill = Paint().apply { this.color = fillColor.toArgb() }` thay `android.graphics.Color.WHITE`; KDoc ghi nền `fillColor`, viền `color`.

Không đổi gì khác: khung nét đứt, viền tay nắm (`secondary`), kích thước, giấy của canvas (theo nền dự án, `ProjectBackgroundColors`, không theo theme).

Nhánh thử có đúng bản code và test này (mục 4.1): phiên lấy từng tệp bằng `git fetch origin trial/T-064-nen-tay-nam` rồi `git show FETCH_HEAD:<tệp>` (không `git checkout <rev> -- <thư mục>`, vì kéo theo bản cũ của tệp task trước đã sửa trong cùng phiên). Phiên **không** chép ảnh chuẩn hay `_compare.png` từ nhánh thử (vẽ trên macOS): tự ghi `EditorScreen_tool-select_dark.png` trên máy của phiên. Không xóa nhánh `trial/T-064-nen-tay-nam` trước khi phiên xong. T-064 chạy đầu đợt nên tệp trên nhánh thử trùng nhánh chính ở mọi chỗ khác; phiên vẫn so `git diff origin/main FETCH_HEAD -- <tệp>` chỉ có phần của mục này trước khi chép.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | `handleColor = AppTheme.colors.canvas`; tham số mới của `drawFrame`, `drawSelectionBox`; bỏ `android.graphics.Color.WHITE` (mục 3.1) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSelectionBarTest.kt` | `show(state, darkTheme = false)`, biến `paper` đọc `AppTheme.colors.canvas`; `box_handlesWhiteWithSecondaryLine` viết lại thành `box_handlesCanvasWithSecondaryLine_light`, `_dark` qua hàm `assertHandles` (mục 3.5, 4); KDoc lớp đổi "white handles" thành token `canvas` |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_tool-select_dark.png` | Ghi lại: bốn tay nắm nền #FAFAF7 |
| Sửa | `docs/features/editor/design/review/EditorScreen_tool-select_dark_compare.png` | `scripts/design-compare.sh editor` sinh lại vì ảnh chuẩn tối đổi; ảnh `_compare.png` khác đổi vì nhiễu thì trả bằng `git checkout --` |

Không ghi lại `EditorScreen_tool-select_light.png`, `EditorScreen_tool-select_small.png` (giao diện sáng, `canvas` là #FFFFFF: ảnh không đổi; đã thấy trên nhánh thử). Không tệp nào khác đọc ảnh này ngoài `EditorScreenScreenshotTest` và `scripts/design-compare.sh` (đọc mọi ảnh trùng tên thiết kế, không cần sửa).

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có (công cụ chọn vùng không sau cờ, như T-062).
- Quảng cáo: Không chạm.
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `AppTheme` thuộc `:core:designsystem`, đã có trên classpath biên dịch của `:feature:editor` (các tệp main khác của module đã import `com.vgl.draw.animation.core.designsystem`; nhánh thử biên dịch qua).

### 3.4. Phương án dự phòng

Không có. Cách làm đã chạy đủ trên nhánh thử, `scripts/check.sh` qua.

### 3.5. Hành vi đã có bị đổi

`python3 scripts/existing-tests.py docs/features/editor/plans/T-064-nen-tay-nam-vung-chon.md` (kết quả cuối mục).

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Nền tay nắm luôn trắng `Color.WHITE`, cả giao diện tối | Nền tay nắm là `AppTheme.colors.canvas` của theme (sáng #FFFFFF, tối #FAFAF7) | `EditorSelectionBarTest.box_handlesWhiteWithSecondaryLine` (chỉ dựng giao diện sáng): `assertEquals("handle middle", Color.WHITE, image.getPixel(corner.x.toInt(), corner.y.toInt()) or OPAQUE)` | Viết lại theo ADR-0031 (câu cũ "trắng" trái thiết kế và câu "nền trắng" của plan T-062 mục 3.1, nay plan này nói rõ điều mới): hai test `box_handlesCanvasWithSecondaryLine_light` và `_dark` gọi `assertHandles(darkTheme, designFill)` với `designFill` = `0xFFFFFFFF` và `0xFFFAFAF7`; câu mới: `assertEquals("canvas token", designFill, paper)` (`paper = AppTheme.colors.canvas.toArgb()` đọc trong `AppTheme(darkTheme)`), rồi `assertEquals("handle middle", Integer.toHexString(designFill), Integer.toHexString(image.getPixel(corner.x.toInt(), corner.y.toInt()) or OPAQUE))`. Câu viền giữ nguyên (`secondary` ±8 mỗi kênh ở 4,5 dp bên trái góc), nay chạy ở cả hai theme. Ý định giữ: tay nắm ở góc khung có nền đúng màu thiết kế và viền `secondary`; phép bằng giữ là phép bằng, không thêm sai số |
| Ảnh chuẩn `EditorScreen_tool-select_dark` có tay nắm trắng | Tay nắm #FAFAF7 | `EditorScreenScreenshotTest.toolSelect_dark` | Ghi lại ảnh (mục 3.2); ảnh sáng, `_small` giữ |

Đối chứng của câu mới (ADR-0031, điều 4): trên code của nhánh chính, `_dark` đỏ "handle middle expected:<fff[afaf7]> but was:<fff[fffff]>" (mục 4.1). Câu `_light` qua cả trước và sau (đúng: giao diện sáng không đổi). Chỉ một câu khẳng định viết lại.

Kết quả `scripts/existing-tests.py` (1 tệp Kotlin sửa của mục 3.2): 20 test dùng tên hay tag của tệp; "Cần xem trước" 14, "Nên xem" 5 (script đếm cả các test dùng `EditorTestTags.CANVAS`, `CANVAS_AREA` vì câu dưới nêu tên hai tag này); plan đã nhắc 1 (`box_handlesWhiteWithSecondaryLine`). Đã đọc các test đó: chúng chỉ dùng tag để tìm canvas, plan không đổi bố cục, cỡ hay cử chỉ, nên giữ nguyên. 19 test còn lại (`--all`) chỉ dùng `EditorTestTags.CANVAS`, `CANVAS_AREA` để tìm canvas, đo vị trí, kích thước hay chạm; plan không đổi bố cục hay cử chỉ: giữ. Cả bộ `:feature:editor` đã qua trên nhánh thử (mục 4.1).

## 4. Kiểm thử

Khung `EditorSelectionBarTest` có sẵn (T-062): `@GraphicsMode(NATIVE)`, `en-w411dp-h891dp-xxhdpi`, vùng chọn của thiết kế (382..697, 686..1001 px của canvas 1080 px), góc trên trái của khung đổi ra cửa sổ, `decorView` vẽ vào `Bitmap` (cách đo màu của `CLAUDE.md`, bước 10). Giấy dưới tay nắm là nền dự án trắng (`sampleProject`), nên ở giao diện sáng nền tay nắm và giấy cùng #FFFFFF; giao diện tối phân biệt được (#FAFAF7 so với #FFFFFF).

**Số đo trên code của nhánh chính (test tạm, 2026-12-19, `origin/main` `15f1dd3`):** điểm giữa tay nắm góc trên trái ở giao diện tối là `ffffffff`; viền ở 4,5 dp bên trái là `secondary` tối (qua ±8). Giao diện sáng: `ffffffff`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-5, tiêu chí 1: tay nắm nền `canvas`, viền `secondary`, giao diện tối | Compose UI test (Robolectric `NATIVE`) | `EditorSelectionBarTest.box_handlesCanvasWithSecondaryLine_dark`: `show(selected(), darkTheme = true)`; `paper` là `0xFFFAFAF7`; điểm ảnh cửa sổ ở góc trên trái của khung là `fffafaf7`; điểm cách 4,5 dp sang trái là `secondary` tối ±8 mỗi kênh. Đỏ trên nhánh chính (mục 4.1) |
| KB-5, tiêu chí 1: giao diện sáng không đổi | Compose UI test (Robolectric `NATIVE`) | `EditorSelectionBarTest.box_handlesCanvasWithSecondaryLine_light`: như trên với `darkTheme = false`, `0xFFFFFFFF`. Viết lại từ `box_handlesWhiteWithSecondaryLine` (mục 3.5) |
| Đúng thiết kế | Screenshot test cùng tên ảnh thiết kế, `scripts/design-compare.sh editor`, rà soát độc lập | `EditorScreen_tool-select_dark.png` (ghi lại), `EditorScreen_tool-select_light.png` (giữ). Ghi lại: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'`: chỉ giữ `EditorScreen_tool-select_dark.png`, trả mọi ảnh khác bằng `git checkout -- <ảnh>` (trên nhánh thử, ba ảnh `EditorScreen_layers_*` đổi vì nhiễu vẽ và đã trả) |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `EditorScreen_tool-select_small.png` giữ (giao diện sáng, không đổi) |
| Tay nắm trên giao diện tối khớp thiết kế bằng mắt | Kiểm tra thủ công (người: xem ảnh chuẩn) | Mở `EditorScreen_tool-select_dark.png` mới cạnh `design/screens/EditorScreen_tool-select_dark.png`: tay nắm nền ngà nhạt, viền xanh, không lệch chỗ. Khác #FFFFFF 5, 5, 8/255 (R, G, B), mắt khó thấy trên máy nên không thêm bước emulator |
| Ảnh thiết kế của ticket khác | Screenshot test | Ảnh thiết kế của ticket khác (T-018, T-022 tới T-041, T-060, T-062): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light`, `EditorScreen_tool-select_light` (ảnh chuẩn của T-062, plan này không đổi: token sáng là #FFFFFF; vẫn so ở design-compare) |

Kịch bản emulator: không thêm và không nối bước (màu lệch 5, 5, 8/255 không đọc được bằng kịch bản, kịch bản chỉ kiểm thẻ và chữ); ngân sách `DEVICE_SCENARIOS_BUDGET` không đổi, 0 giây thêm.

**Khung rỗng của bước 3:** commit test gồm `EditorSelectionBarTest.kt` như nhánh thử (`git show FETCH_HEAD:feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSelectionBarTest.kt`); code chưa đổi. Kết quả mong đợi: 5 test của lớp, 1 đỏ đúng lý do (`_dark`, "handle middle expected:<fff[afaf7]> but was:<fff[fffff]>").

**Ngoại lệ viết test trước:** `box_handlesCanvasWithSecondaryLine_light` qua trên khung rỗng: giao diện sáng không đổi màu (`canvas` sáng là #FFFFFF), test giữ hành vi cũ. Ảnh chuẩn `_dark` ghi sau khi sửa code (ảnh chuẩn không "thất bại trước" được).

### 4.1. Chạy thử

- **Đã chạy thử:** nhánh `trial/T-064-nen-tay-nam` từ `origin/main` (`15f1dd3`), 2026-12-19. Không phải kỹ thuật mới (E dưới 2); chạy thử theo quy tắc của đợt (L-024, phiên chép code từ nhánh thử). Commit test `0707494`, commit code và ảnh `a297753` (đã đẩy, tham khảo, không PR).
- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests '*EditorSelectionBarTest'` (khung rỗng), `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun` (sau khi sửa), rồi `scripts/check.sh`.
- **Kết quả:**
  - Khung rỗng (test mới, code của `15f1dd3`): 5 test, 1 đỏ đúng lý do: `box_handlesCanvasWithSecondaryLine_dark` "handle middle expected:<fff[afaf7]> but was:<fff[fffff]>"; `_light` và ba test khác qua.
  - Sau khi sửa: 5 qua. Ghi ảnh: đổi `EditorScreen_tool-select_dark.png` (đã mở xem: bốn tay nắm nền ngà nhạt viền xanh ở đúng bốn góc khung, không gì khác đổi) và ba ảnh `EditorScreen_layers_light`, `_dark`, `_small` (nhiễu vẽ, không thuộc plan, đã trả bằng `git checkout`).
  - `scripts/check.sh` trên `a297753`: "Test JVM: 4058 test, 0 lỗi. Ảnh screenshot: 215", `./feature/editor: 616 test, 0 lỗi`, "Cổng chất lượng: QUA"; không ảnh chuẩn nào đổi thêm.
  - Ảnh `EditorScreen_tool-select_dark.png` trên nhánh thử vẽ trên macOS (SHA-256 `4393cd01…60e5`): chỉ để tham khảo, phiên tự ghi (mục 3.1).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 1 | Một tệp code, một tệp test, một ảnh chuẩn trong một module feature; chỉ đổi tham số của hàm `private` |
| B. Độ rõ của yêu cầu | 0 | Spec đã xác nhận, thiết kế đã duyệt ghi rõ token `canvas` và mã màu cho cả hai theme |
| C. Khả năng kiểm chứng tự động | 0 | Test đo điểm ảnh ở cả hai theme, ảnh chuẩn cùng tên thiết kế; dòng kiểm tay chỉ xem ảnh |
| D. Ảnh hưởng chéo | 2 | `EditorCanvas.kt` cũng có thể bị T-029 (onion skin, vẽ khung trước sau trong `drawFrame`) sửa trong cùng đợt |
| E. Độ mới của kỹ thuật | 0 | Đúng mẫu `boxColor` có sẵn: đọc màu theme trong composable, truyền vào hàm vẽ |
| **Tổng** | 3 | **Mức: Thấp** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không. `AppTheme.colors.canvas` chỉ đọc, không sửa `:core:designsystem`.
- Task khác cùng đợt (T-064, T-028, T-029, chạy nối tiếp, cùng sửa `:feature:editor`):
  - T-029 (onion skin) có thể sửa `EditorCanvas.kt` (`drawFrame` vẽ khung trước, sau; có thể đọc thêm màu onion của `AppTheme.colors`), có thể cùng chạm khối khai báo màu cạnh `boxColor` và chữ ký `drawFrame`. Ảnh `EditorScreen_tool-select_dark.png` không thuộc onion skin.
  - T-028 (mở layer 6 đến 10 bằng quảng cáo có thưởng) dự kiến không đụng `EditorCanvas.kt`, `EditorSelectionBarTest.kt`.
  - Người điều phối chạy thử chồng sau và bổ sung.
- Đề xuất thứ tự chạy: đầu đợt (T-064, T-028, T-029), vì nhỏ và nhánh thử dựng trên nhánh chính; T-029 viết trên `drawFrame` đã có tham số `handleColor`.
- Task này dừng: T-028, T-029 không phụ thuộc tính năng; chạy tiếp trên nhánh chính. Nếu T-029 đã soạn theo `drawFrame` có `handleColor`, phiên của T-029 bỏ phần đó (tham số chỉ là truyền màu, không có lời gọi nào khác cần nó).

**Chạy thử chồng (2026-12-19, `trial/stack-20261219`):** không xung đột với T-028; với T-029, khối màu trong `EditorCanvas.kt` giữ cả `handleColor` và `onionColors` của T-029. Phiên chạy `scripts/design-compare.sh editor` và commit `EditorScreen_tool-select_dark_compare.png` (nhánh thử chưa ghi lại); dòng `tool-select` dark của `summary.md` chỉ commit khi phần trăm đổi (trên nhánh chồng nó giữ 8,3%).

## 7. Điều kiện dừng riêng

- Test có sẵn nào khác của `:feature:editor` đỏ sau khi sửa ngoài câu của mục 3.5: dừng (plan không đổi hành vi nào khác).
- Ảnh chuẩn nào ngoài `EditorScreen_tool-select_dark.png` khác thật sự sau khi sửa (không phải nhiễu vẽ: `verifyRoborazziDebug` đỏ với ảnh cũ): dừng.

## 8. Câu hỏi cho người duyệt

1. **Lệch 5/255 khó thấy trên máy.** #FAFAF7 so với #FFFFFF chỉ khác kênh xanh dương 8 và hai kênh kia 5; trên giấy trắng của dự án, tay nắm gần như không phân biệt được với giấy ở cả hai bản. Đề xuất của AI: vẫn làm theo thiết kế (token, không viết cứng; đúng ADR-0008), không thêm bước kiểm trên máy. Phương án khác: giữ trắng và sửa thiết kế (không đề xuất).
2. **Viết lại câu khẳng định cũ.** Câu "handle middle is `Color.WHITE`" của T-062 thành hai test theo theme (mục 3.5), đổi tên test cho đúng ("Canvas" thay "White"). Đề xuất của AI: đồng ý như mục 3.5; nhật ký plan và mô tả PR ghi mục "Test cũ viết lại (ADR-0031)".

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** không cần (rủi ro thấp)
- **Ghi chú:** Duyệt cả đợt 20261219-01 ngày 2026-12-19, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261219-01: ticket T-064, plan T-064, T-028, T-029 và danh sách RUN-20261219-01, bắt đầu phiên khi merge; xác nhận phần spec editor đổi theo plan T-028; đồng ý mọi đề xuất ở mục 8 của các plan; đổi ticket T-028 sang cỡ M, ticket T-029 sang cỡ M, rủi ro high; đóng PR #112 và #113. Tôi vừa duyệt vừa duyệt chéo T-028 và T-029 vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

### RUN-20261219-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #116, commit merge `672081e`, 2026-12-19 09:00 UTC).
- **Nhánh, PR:** `claude/T-064-nen-tay-nam`, PR #116. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:**
  - Phiên chính tự làm bước 3 tới 5 trong worktree `../task-T-064`, không giao phiên con vì task nhỏ.
  - Code và test lấy từng tệp từ nhánh thử (`git show FETCH_HEAD:<tệp>`). Trước khi chép, `git diff origin/main FETCH_HEAD` của hai tệp chỉ có phần của mục 3.1.
  - Commit test `d5de991`, commit code và ảnh `83d5a7d`.
  - Ảnh chuẩn `EditorScreen_tool-select_dark.png` do phiên tự ghi trên Linux: chỉ ảnh này đổi, không ảnh nào phải trả. Đã mở xem: bốn tay nắm nền ngà nhạt, viền xanh.
  - Ảnh tự ghi trùng từng byte với ảnh của nhánh thử (SHA-256 `4393cd01…60e5`), hợp lý vì ảnh không có bóng mờ.
  - `scripts/design-compare.sh editor` chỉ đổi `EditorScreen_tool-select_dark_compare.png`. Phần trăm khác trong `summary.md` không đổi.
- **Test viết trước:** 5 test của lớp. Trên khung chưa có code, chỉ `box_handlesCanvasWithSecondaryLine_dark` đỏ, đúng lý do: "handle middle expected:<fff[afaf7]> but was:<fff[fffff]>". `_light` qua ngay, đúng ngoại lệ ở mục 4. Test JVM của mọi module (`testDebugUnitTest testStagingDebugUnitTest --continue`) không có test đỏ nào khác. Không test nào phải viết chặt thêm.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 3 ghi chú:
  1. Ảnh tự ghi trùng byte với ảnh của nhánh thử.
  2. Các lệch còn lại trong ảnh so sánh thiết kế đã có từ T-062 hoặc thuộc ticket khác.
  3. Màu #FAFAF7 khó thấy trên giấy trắng, đã chấp nhận ở câu hỏi 1, mục 8.
- **Kết quả CI:**
  - `scripts/check.sh` trên máy: "Test JVM: 4058 test, 0 lỗi. Ảnh screenshot: 215", "Cổng chất lượng: QUA".
  - `pr-check` xanh: lần chạy 50466914413.
  - `main-guard` của commit merge xanh, cả job `guard` và `ui-test`: lần chạy 50468258226.
- **Lệch so với plan:** Không có lệch về tệp hay câu test.
  - Test cũ viết lại theo ADR-0031 đúng như mục 3.5: `box_handlesWhiteWithSecondaryLine` thành `box_handlesCanvasWithSecondaryLine_light` và `_dark`.
  - Câu cũ: điểm giữa tay nắm là `Color.WHITE`.
  - Câu mới: `paper` bằng `designFill`, điểm giữa tay nắm bằng `designFill`.
  - Lần chạy đối chứng: `_dark` đỏ trên code của nhánh chính.
- **Việc còn lại:** Không có.
- **Cần người xem:** ảnh chuẩn `EditorScreen_tool-select_dark.png` mới, đặt cạnh ảnh thiết kế (dòng kiểm thủ công "người" của mục 4).
