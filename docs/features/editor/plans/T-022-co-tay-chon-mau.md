---
ticket: T-022
title: Cọ và tẩy: mô hình nét, bảng Brush, lực bút
status: done                   # draft | approved | stopped | done
version: 2                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 26.8M        # trung vị cỡ M của scripts/token-usage.py estimate (18 task); ticket sau khi tách là cỡ M
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer: Nhật # bắt buộc khi risk_level là high
approved_at: 2026-12-09
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-022: CỌ VÀ TẨY: MÔ HÌNH NÉT, BẢNG BRUSH, LỰC BÚT

## 1. Tóm tắt

Màn vẽ có 8 cọ ("Pencil", "Ink", "Marker", "Airbrush", "Soft", "Pixel", "Calligraphy", "Chalk") với cỡ, độ đậm, chống rung, lực bút, chọn trong bảng "Brush" mở khi chạm lại công cụ cọ; công cụ tẩy xóa nét trên layer đang chọn với cài đặt mặc định của thiết kế (24 px, mép cứng, chỉ layer đang chọn); công tắc "Pressure from stylus" lưu riêng từng cọ bằng khóa của module editor trong DataStore dùng chung. Nét và tẩy đi qua `StrokeRasterizer` và `commitStep` có sẵn, nên tự lưu (T-020) và hoàn tác (T-021) dùng được ngay. Kiểm bằng 52 test mới (vẽ trên ảnh thật bằng Robolectric `NATIVE`, ViewModel, giao diện, màn thật qua `EditorRoute`), 3 ảnh chuẩn mới và một kịch bản emulator; toàn bộ code và test đã chạy thử qua `scripts/check.sh` (mục 4.1).

Phiên bản 2 (2026-12-08): ticket T-022 được tách làm hai theo câu hỏi 10 của phiên bản 1 (PR #84). Bảng "Eraser", bảng "Color", ô cỡ và ô độ mờ ở cột phải mở bảng, menu "thêm" với dòng "Eyedropper" và hút màu chuyển sang T-060; plan của T-060 viết sau, trên code của plan này (điểm nối ở mục 6). Cách tiếp tục: làm từ đầu (phiên bản 1 chưa chạy).

Plan viết trên `origin/main` a2abd95 (đã có T-019, T-020, T-021). T-061 chạy trước trong cùng phiên và cùng sửa ba file (mục 6).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-2, tiêu chí 1 | Khi chạm công cụ cọ lần nữa (lúc cọ đang được chọn) thì bảng "Brush" mở với 8 cọ cơ bản: "Pencil", "Ink", "Marker", "Airbrush", "Soft", "Pixel", "Calligraphy", "Chalk", cùng thanh "Size", "Opacity", "Stabilizer" và công tắc "Pressure from stylus" | Bảng là một lớp nằm trong màn vẽ, neo ở đáy, che dòng thời gian như thiết kế `tool-brush`. Đóng bằng nút "close", nút Back của máy, hay chạm công cụ khác. Cọ đang chọn có nền `primaryContainer`, viền `primary`. Chạm lại công cụ khác đang chọn (tẩy, tô, ...) vẫn báo "Coming soon" tới ticket của nó (tẩy: T-060). Gói 4 cọ nâng cao và thẻ mời là T-023 |
| KB-2, tiêu chí 2 | Khi vẽ bằng một ngón trên canvas thì nét theo cọ, cỡ, độ mờ, màu đang chọn hiện ngay trên khung và layer đang chọn | T-019 đã vẽ bằng Pencil cố định. Plan này cho nét đọc cọ, cỡ, độ đậm từ trạng thái; màu vẫn là mực của T-019 tới khi bảng "Color" có (T-060). Hình dáng từng cọ spec không tả: AI đề xuất ở mục 3.1 (câu hỏi 2). "Layer đang chọn" vẫn là layer trên cùng tới T-027 |
| KB-2, tiêu chí 3 | Khi kéo hai ngón trên canvas thì canvas di chuyển, thu phóng, xoay; không có nét nào được vẽ | T-019 đã làm cho cọ. Plan này giữ điều đó cho tẩy: hai ngón không tẩy |
| KB-2, tiêu chí 4 | Khi bật "Pressure from stylus" và vẽ bằng bút cảm ứng lực thì nét dày mỏng theo lực nhấn; tắt thì nét đều; công tắc này chỉnh riêng cọ đang chọn và thắng giá trị mặc định "Stylus pressure" của Cài đặt (câu hỏi 22) | Chỉ con trỏ kiểu bút (`PointerType.Stylus`) đổi độ dày; ngón tay luôn cho nét đều, vì nhiều máy báo "lực" của ngón theo diện tích chạm. Giá trị chỉnh riêng lưu trên máy theo từng cọ, còn sau khi đóng app |
| KB-2, tiêu chí 5 | Khi cọ đang chọn chưa được chỉnh riêng lực bút thì công tắc "Pressure from stylus" hiện theo giá trị "Stylus pressure" của Cài đặt (câu hỏi 22) | Đọc `DeviceSettingsRepository.stylusPressure` (có sẵn ở `:core:data`, mặc định bật) như một luồng. Cọ chưa có khóa riêng thì theo giá trị đó, kể cả khi Cài đặt đổi lúc màn đang mở |
| KB-2, tiêu chí 6 | Khi tăng "Stabilizer" thì nét mượt hơn, bớt rung tay | Điểm của nét được làm mượt trước khi vẽ; 0% là giữ nguyên điểm. Đo bằng tổng góc gãy của một nét zíc zắc: giảm dần khi tăng phần trăm |
| KB-2, tiêu chí 7 | Khi chọn tẩy và vẽ thì phần nét dưới tẩy bị xóa trên layer đang chọn, các layer khác không đổi | Ticket: tẩy với cài đặt mặc định của thiết kế (Size 24 px, Softness 0%, Erase on all layers tắt). Tẩy làm điểm ảnh của ô thành trong suốt, không tô màu nền; lúc đang kéo, nền và layer dưới hiện ra dưới tẩy. Tẩy là một bước của lịch sử, hoàn tác được. Tẩy trên ô chưa có nét thì không làm gì, không tạo ảnh |
| KB-2, tiêu chí 11 | Khi người dùng vẽ nét đầu tiên trên máy thì app nhớ mốc "nét vẽ đầu tiên" trên máy | T-019 đã làm (`markFirstStrokeOnce`). Giữ: nét của cọ nào cũng tính; nét tẩy không tính |
| KB-1, tiêu chí 5 (phần bảng công cụ) | Khi máy có màn 360 × 640 thì ... các bảng công cụ cuộn được khi nội dung dài hơn màn | Bảng cao tối đa bằng vùng dưới thanh tiêu đề, phần thân cuộn dọc, nút "close" luôn thấy. Ở 360 × 640 bảng "Brush" (508 dp) vừa vùng 584 dp; khung thấp hơn (máy nằm ngang 640 × 360) thì thân bảng cuộn |
| KB-1, trường hợp đặc biệt | Khi xoay máy hay ứng dụng bị hệ thống dừng tạm rồi quay lại thì khung, layer, công cụ đang chọn giữ nguyên | Cọ, cỡ, độ đậm, chống rung và bảng đang mở giữ trong `SavedStateHandle` |

Ticket (đã sửa 2026-12-08): chọn cọ hay tẩy ở thanh công cụ như thiết kế (có từ T-018); ô cỡ ở cột phải hiện cỡ của công cụ đang chọn (cỡ cọ, hay 24 khi là tẩy). Thiết kế `tool-eraser` vẫn vẽ ô cỡ là "8" khi chọn tẩy: câu hỏi 1.

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_tool-brush_light`, `EditorScreen_tool-brush_dark`. Số liệu lấy từ `design/context/EditorScreen_tool-brush_light.md` và bản tối.

ADR liên quan: ADR-0001 (chỉ `:feature:editor`), ADR-0003 (theo dõi luồng), ADR-0019 (log), ADR-0020 (thiết kế, ảnh chuẩn), ADR-0029, ADR-0031 (test có sẵn), ADR-0046 (không thêm khóa Remote Config).

## 3. Giải pháp

### 3.1. Cách làm

**Tổng quan.** Mọi thứ nằm trong `:feature:editor`. Ba phần: (a) mô hình cọ, cách vẽ và tẩy ở `drawing/`; (b) trạng thái công cụ trong `EditorUiState`, `EditorViewModel` và kho lực bút; (c) giao diện bảng "Brush" và nối vào màn. Code đầy đủ đã chạy thử ở cuối mục này (khối "Mã đã chạy thử"); phiên làm theo đúng khối đó, chỉ đổi khi T-061 đã sửa cùng chỗ (mục 6).

**(a) Mô hình cọ.**

- `Stroke.kt`: `BrushKind` đủ 8 giá trị theo thứ tự thiết kế. `BrushSpec` thêm ba trường có mặc định, để code và test có sẵn không đổi: `stabilizerPercent: Int = 0`, `pressure: Boolean = false`, `erase: Boolean = false`. `Stroke.touches` dùng `reachPx()` thay cho `sizePx / 2`. `EditorBrushDefaults` thêm `ERASER_SIZE_PX = 24f` và `eraser(sizePx)`: `BrushSpec(PENCIL, sizePx, argb đen, 100, erase = true)`; màu của tẩy không được đọc.
- File mới `Brushes.kt`: `enum class Nib { ROUND, SQUARE, FLAT }`, `data class BrushProfile(blurFraction, alphaFactor, nib, antiAlias, minPressureWidth, grain)`, `BrushKind.profile()`, `BrushSpec.profile()` (tẩy luôn là hồ sơ cứng, tròn, không theo lực), `BrushSpec.reachPx()`, `stabilize(points, percent)`, `pointerPressure(stylus, pressure)`. Bảng hồ sơ (câu hỏi 2):

| Cọ | Mép | Độ đậm nhân thêm | Đầu nét | Bề rộng nhỏ nhất khi lực 0 (phần của cỡ) | Đo khi chạy thử (cỡ 24, alpha tại tâm, mép danh nghĩa 11 px, ngoài mép 18 px) |
| --- | --- | --- | --- | --- | --- |
| Pencil | cứng | 1 | tròn | 0,5 | 255, 255, 0 (đúng nét của T-019) |
| Ink | cứng | 1 | tròn | 0,15 | 255, 255, 0; nhọn theo lực rõ nhất |
| Marker | cứng | 0,6 | vuông | 1 (không theo lực) | 153, 153, 0 |
| Airbrush | mờ, bán kính 0,5 × cỡ | 0,35 | tròn | 0,5 | 80, 46, 17 |
| Soft | mờ, bán kính 0,25 × cỡ | 1 | tròn | 0,5 | 255, 141, 7 |
| Pixel | cứng, không khử răng cưa, điểm về giữa điểm ảnh | 1 | vuông | 1 | 255, 255, 0; mọi điểm ảnh alpha 0 hay 255 |
| Calligraphy | cứng | 1 | ngòi dẹt nghiêng 45 độ | 0,5 | 231, 0, 0; nét theo "\\" rộng 1 điểm ảnh trên hàng y = 100, theo "/" rộng 35 |
| Chalk | cứng | 0,85, mỗi đoạn nhân 0,55 tới 1 theo hàm băm của số thứ tự đoạn | tròn | 0,5 | 187, 185, 0; 4 mức alpha khác nhau dọc nét |

- Vẽ lại phải cho đúng điểm ảnh cũ (`StrokeStep.redo` dựa vào điều này): không có số ngẫu nhiên; "hạt" của Chalk tính từ số thứ tự đoạn.
- `reachPx() = sizePx / 2 × (1,42 cho đầu vuông và ngòi dẹt, 1 cho đầu tròn) + 2 × blurFraction × sizePx`. Mép mờ còn thấy tới khoảng một bán kính mờ ngoài nửa bề rộng (đo: Soft 24 có alpha 7 ở 18 px), nên cộng hai lần bán kính. `StrokeStep.kt`: `Stroke.bounds` dùng `reachPx() + PATCH_MARGIN_PX` thay cho `sizePx / 2 + PATCH_MARGIN_PX` (ghi chú bàn giao ở mục 6 của plan T-021). Với Pencil và tẩy cứng `reachPx()` bằng `sizePx / 2`, nên `StrokeStepTest.patch_coversStrokeOnly` và `FrameContentTest.commit_besideCanvas_nothing` giữ số (mục 3.5).
- `stabilize`: trung bình trượt mũ, điểm thứ i là `trước + k × (p[i] − trước)` với `k = 1 − 0,9 × percent / 100`; điểm đầu và cuối giữ nguyên chỗ (nét kết thúc dưới ngón), lực của điểm giữ nguyên; `percent = 0` hay ít hơn 3 điểm thì trả đúng danh sách vào. Điểm thẳng hàng vẫn thẳng hàng, nên nét kéo thẳng của các test có sẵn không dời.
- `pointerPressure`: bút thì `pressure.coerceIn(0f, 1f)`, không phải bút thì `1f`. `CanvasGestures.kt` gọi nó qua `pressureOf(change)` với `change.type == PointerType.Stylus`.

**`StrokeRasterizer.draw`.**

- Nét có bề rộng không đổi dọc nét, đầu không dẹt, không hạt: một `Path` qua trung điểm như T-019, cùng `Paint` (`ANTI_ALIAS_FLAG`, alpha `Color.alpha × opacity / 100`, nét `ROUND`). Nét mặc định của màn sau ticket này (Pencil 8, chống rung 30%, lực bật, ngón tay lực 1) trên đường thẳng cho đúng từng điểm ảnh như nét của T-019 (`BrushesTest.defaultStroke_straightLine_samePixelsAsPencilBefore`). Bề rộng theo lực tính `if (lực >= 1) sizePx else sizePx × (min + (1 − min) × lực)`, để lực 1 cho đúng `sizePx` không sai số dấu phẩy động.
- Chấm tròn (`drawCircle` khi mọi điểm thô trùng nhau) giữ cho mọi cọ và cho tẩy.
- Bề rộng đổi dọc nét, ngòi dẹt, hay Chalk: vẽ từng đoạn (`drawLine` với bề rộng trung bình hai đầu; ngòi dẹt là tứ giác tô đặc cộng một đường 1 điểm ảnh). Nét không đặc vẽ trong `saveLayerAlpha(bounds, alpha)` với đoạn đặc, để chỗ hai đoạn chồng nhau không đậm gấp đôi.
- Mép mờ: `paint.maskFilter = BlurMaskFilter(blurFraction × sizePx, NORMAL)`.
- Tẩy: cùng đường đi, `paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)`, alpha đầy, không lớp riêng.

**`FrameContent`.**

- `commit`: nét tẩy trên ô `bitmap == null` trả `false`, không tạo ảnh; `commitStep` khi đó trả `null`.
- `draw(canvas, activeLayer, live)`: khi `live` là nét tẩy, các layer dưới vẽ như cũ, layer đang chọn vẽ trong một lớp riêng cỡ khung (`saveLayer`) rồi nét tẩy vẽ vào lớp đó, rồi các layer trên. Nền và layer dưới hiện ra dưới tẩy lúc đang kéo, không thành lỗ đen hay trong suốt.

**(b) Trạng thái và ViewModel.**

- File mới `EditorToolSettings.kt`: `BrushSettings(kind = PENCIL, sizePx = 8, opacityPercent = 100, stabilizerPercent = 30)`, `EraserSettings(sizePx = 24)`, `enum class EditorSheet { BRUSH }`, `object ToolLimits` (cỡ 1 tới 100 điểm ảnh của canvas, độ đậm 1 tới 100, chống rung 0 tới 100).
- `EditorUiState.Ready` thêm (đều có mặc định): `brush`, `eraser`, `pressureOn: Boolean = true` (giá trị có hiệu lực của cọ đang chọn), `sheet: EditorSheet? = null`; hàm `strokeSpec(): BrushSpec?` là nơi duy nhất nét lấy thông số: cọ thì `BrushSpec(brush.kind, brush.sizePx, mực của T-019, brush.opacityPercent, brush.stabilizerPercent, pressure = pressureOn)`; tẩy thì `EditorBrushDefaults.eraser(eraser.sizePx)`; công cụ khác `null`. `EditorEffect` thêm `ComingSoon`, `SettingNotSaved`.
- `EditorRepository` thêm `stylusPressureDefault: Flow<Boolean>`, `brushPressure: Flow<Map<BrushKind, Boolean>>`, `suspend fun setBrushPressure(kind, on)` (ném `IOException`). `DefaultEditorRepository` nhận thêm `DataStore<Preferences>` dùng chung (do `DataStoreModule` của `:core:data` cấp, không sửa `EditorModule.kt`): khóa `editor_brush_pressure_<tên cọ viết thường>` (`booleanPreferencesKey`); đọc lỗi `IOException` thì phát map rỗng, chờ, đọc lại như `DataStoreOnboardingRepository`, log `warn` chỉ tên lớp lỗi.
- `EditorViewModel`:
  - `uiState` kết hợp thêm `repository.stylusPressureDefault`, `repository.brushPressure` và `pressureInSession`: `pressureOn = trongPhiên[cọ] ?: đãLưu[cọ] ?: mặcĐịnh`. Giá trị trong phiên thắng giá trị đã lưu, để lần ghi lỗi không làm công tắc bật ngược; cọ rời `pressureInSession` khi lần ghi mới nhất ghi xong. "Mới nhất" đếm bằng `pressureWrites`, không so `Job`: `Dispatchers.Main.immediate` có thể chạy hết khối ghi trước khi `launch` trả về.
  - Hàm mới, bỏ qua khi không `Ready`: `onToolAgain(tool)` (cọ mở `BRUSH`; công cụ khác gửi `ComingSoon`), `onSheetDismiss()`, `onBrushClick(kind)`, `onBrushSizeChange(px)`, `onOpacityChange(percent)`, `onStabilizerChange(percent)` (đều kẹp vào `ToolLimits`), `onPressureChange(on)` (đổi ngay trong phiên, rồi ghi; các lần ghi nối tiếp nhau; `IOException` thì giữ giá trị trong phiên, `warn("Pressure: not saved")`, gửi `SettingNotSaved`).
  - `onToolClick` thêm: đóng bảng đang mở.
  - `commitStroke`: nhận nét khi công cụ là `BRUSH` hay `ERASER` và `stroke.brush.erase == (tool == ERASER)`. Chỉ nét cọ gọi `markFirstStrokeOnce()`. Log `debug("Stroke: points=N")` như cũ cho cọ, `debug("Erase: points=N")` cho tẩy.
  - `SavedStateHandle`: khóa `brush`, `size`, `opacity`, `stabilizer`, `sheet`; đọc lại trong `open()`, giá trị lạ hay ngoài giới hạn thì về mặc định.
  - Log mức `info`: `Brush: <KIND>`, `Sheet: <BRUSH|closed>`, `Pressure: saved`. Kéo thanh trượt không ghi log.

**(c) Giao diện.**

- `EditorCanvas`: `brush` là `state.strokeSpec()`; `drawEnabled = frame != null && state.strokeSpec() != null`; nét đang kéo và nét xong dùng thông số đó.
- `EditorWorkspace`: tham số mới `onToolAgain` (mặc định rỗng); chạm lại công cụ đang chọn gọi `onToolAgain(tool)` thay cho `onComingSoon`. Ô cỡ ở cột phải hiện cỡ của công cụ đang chọn (`eraser.sizePx` khi là tẩy, còn lại `brush.sizePx`). Ô màu, ô cỡ, ô độ mờ, ô layer vẫn "Coming soon" (T-060, T-027); nút "thêm" vẫn "Coming soon" (T-060, T-026).
- File mới `EditorSheets.kt`: `EditorSheetActions` (các callback, mặc định rỗng), `EditorSheetHost(state, actions)` (bảng của `state.sheet`, không có gì khi `null`), `SheetFrame` (tay nắm, tiêu đề, nút đóng, thân cuộn), `BrushSheetBody`, `BrushTile`, `EditorSlider`, `SwitchRow`, biểu tượng và tên của từng cọ. Không dùng `ModalBottomSheet`: nó mở cửa sổ riêng, Roborazzi khi đó chụp cả màn và ảnh khác lệch (`CLAUDE.md`, bước 10). Không có lớp mờ che canvas (thiết kế không có). Bảng nhận mọi lần chạm trên nó (`pointerInput { detectTapGestures {} }`), nên kéo trên bảng không vẽ xuống canvas dưới. Số liệu theo `design/context/EditorScreen_tool-brush_light.md`:
  - Khung: rộng cả màn, nền `surfaceContainerHigh`, các phần cách nhau 12, lề dưới 24 (`Spacing.lg`); tay nắm cao 24 với vạch 32 × 4 màu `outline`, bo 2; tiêu đề cao 48, lề trái 24, lề phải 12, chữ `titleLarge`, nút đóng 48 × 48 với biểu tượng 24; thân lề hai bên 24, các khối cách nhau 16 (`Spacing.md`), cuộn dọc.
  - Lưới cọ: hai hàng bốn ô cách nhau 8; ô cao 62, rộng chia đều (84,75 ở 411 dp; thiết kế 84 tới 85), bo 14, nền `surfaceContainer`, lề trên 10, dưới 8, biểu tượng 24 màu `onSurface`, chữ `labelSmall` màu `onSurfaceVariant`; ô đang chọn nền `primaryContainer`, viền `primary` dày 2, chữ và biểu tượng `onPrimaryContainer`. Thiết kế vẽ ô đang chọn 88 × 66; plan giữ mọi ô cùng cỡ (câu hỏi 4).
  - `EditorSlider`: khối cao 48: hàng nhãn 20 (nhãn `labelLarge` `onSurface`, số `labelLarge` `onSurfaceVariant`), cách 8, vùng rãnh 20 với rãnh 4 dp bo 2 màu `surfaceContainerHighest`, phần đã chọn `primary`, núm tròn 20 `primary`; tâm núm đi từ 10 dp tới bề rộng trừ 10 dp. Tự vẽ bằng `drawBehind`, nhận chạm và kéo ngang trên cả khối 48 dp; ngữ nghĩa gộp con (`mergeDescendants`): nhãn đọc từ chữ, một lần, không đặt `contentDescription` lặp nhãn; `stateDescription` (số), `progressBarRangeInfo`, `setProgress`.
  - Hàng công tắc: chữ `bodyLarge`, cách công tắc 12, `Switch` Material 3 với `onCheckedChange = null`, cả hàng `toggleable(role = Switch)`, cao 48 (thiết kế 32; câu hỏi 4).
  - Ở khung 411 × 891 bảng "Brush" cao 508 dp (thiết kế 496: trừ 4 vì ô cọ đang chọn không cao hơn, cộng 16 vì hàng công tắc 48).
- `EditorScreen`: tham số mới có mặc định `onToolAgain`, `sheetActions`. Vùng dưới thanh tiêu đề là một `Box`: cột (vùng làm việc, dòng thời gian) như cũ, rồi `EditorSheetHost` căn đáy. `SnackbarHost` ở đáy vùng làm việc khi không có bảng; khi có bảng thì ở đỉnh vùng dưới thanh tiêu đề, để bảng không che thông báo. `EditorTestTags` thêm `SHEET`, `SHEET_CLOSE`, `SLIDER_SIZE`, `SLIDER_OPACITY`, `SLIDER_STABILIZER`, `PRESSURE`, `brush(kind)`.
- `EditorRoute`: nối các hàm mới; `BackHandler` thứ hai (đăng ký sau nên thắng) đóng bảng khi có bảng mở; `ComingSoon` và `SettingNotSaved` hiện qua `show(...)` có sẵn.
- Chuỗi (`values/strings.xml`, `values-vi/strings.xml`): `editor_sheet_brush` "Brush" / "Cọ"; `editor_brush_pencil` tới `editor_brush_chalk` (tên cọ, `translatable="false"`, giữ tiếng Anh như thiết kế); `editor_slider_size` "Size" / "Cỡ"; `editor_size_px` "%1$d px" (`translatable="false"`); `editor_slider_opacity` "Opacity" / "Độ đậm" (100% là đặc nhất); `editor_slider_stabilizer` "Stabilizer" / "Chống rung" (100% là mượt nhất); `editor_percent` "%1$d%%" (`translatable="false"`); `editor_pressure` "Pressure from stylus" / "Lực nhấn của bút"; `editor_sheet_close` "Close" / "Đóng"; `editor_setting_not_saved` "Couldn't save this setting." / "Không lưu được cài đặt này." (không có trên thiết kế).
- Biểu tượng: thiết kế ghi tên glyph Material Symbols, và `design/README.md` của editor (bảng thành phần, dòng Icon) chọn bộ Rounded; 18 biểu tượng `ic_editor_*` của T-018 là Rounded (`ic_editor_add.xml`). Phiên bản 1 ghi Outlined là sai; plan này dùng Rounded. Bảy vector mới cùng khuôn `ic_editor_add.xml` (24 dp, viewport 960, `<group android:translateY="960">`, `fillColor="@android:color/white"`); cọ "Soft" dùng `ic_editor_brush` có sẵn (glyph `brush` của thiết kế). `pathData` của Material Symbols Rounded (Apache 2.0), tải 2026-12-08 từ github.com/google/material-design-icons, nhánh master, `symbols/web/<tên>/materialsymbolsrounded/<tên>_24px.svg` (viewBox `0 -960 960 960`), dán nguyên văn; khi chạy thử đã so từng chuỗi trong tệp vector với tệp tải về, khớp cả bảy:
  - `ic_editor_edit.xml` ("Pencil", glyph `edit`): `M200-200h57l391-391-57-57-391 391v57Zm-40 80q-17 0-28.5-11.5T120-160v-97q0-16 6-30.5t17-25.5l505-504q12-11 26.5-17t30.5-6q16 0 31 6t26 18l55 56q12 11 17.5 26t5.5 30q0 16-5.5 30.5T817-647L313-143q-11 11-25.5 17t-30.5 6h-97Zm600-584-56-56 56 56Zm-141 85-28-29 57 57-29-28Z`
  - `ic_editor_ink_pen.xml` ("Ink", glyph `ink_pen`): `m490-527 37 37 217-217-37-37-217 217ZM200-200h37l233-233-37-37-233 233v37Zm355-205L405-555l167-167-29-29-191 191q-12 12-28 12t-28-12q-12-12-12-28.5t12-28.5l190-190q24-24 56.5-24t56.5 24l29 29 50-50q12-12 28.5-12t28.5 12l93 93q12 12 12 28.5T828-678L555-405ZM160-120q-17 0-28.5-11.5T120-160v-77q0-16 6-30.5t17-25.5l262-262 150 150-262 262q-11 11-25.5 17t-30.5 6h-77Z`
  - `ic_editor_ink_marker.xml` ("Marker", glyph `ink_marker`): `m272-104-38-38-42 42q-19 19-46.5 19.5T100-100q-19-19-19-46t19-46l42-42-38-40 554-554q12-12 29-12t29 12l112 112q12 12 12 29t-12 29L272-104Zm172-396L216-274l58 58 226-228-56-56Z`
  - `ic_editor_blur_on.xml` ("Airbrush", glyph `blur_on`): `M120-380q-8 0-14-6t-6-14q0-8 6-14t14-6q8 0 14 6t6 14q0 8-6 14t-14 6Zm0-160q-8 0-14-6t-6-14q0-8 6-14t14-6q8 0 14 6t6 14q0 8-6 14t-14 6Zm120 340q-17 0-28.5-11.5T200-240q0-17 11.5-28.5T240-280q17 0 28.5 11.5T280-240q0 17-11.5 28.5T240-200Zm0-160q-17 0-28.5-11.5T200-400q0-17 11.5-28.5T240-440q17 0 28.5 11.5T280-400q0 17-11.5 28.5T240-360Zm0-160q-17 0-28.5-11.5T200-560q0-17 11.5-28.5T240-600q17 0 28.5 11.5T280-560q0 17-11.5 28.5T240-520Zm0-160q-17 0-28.5-11.5T200-720q0-17 11.5-28.5T240-760q17 0 28.5 11.5T280-720q0 17-11.5 28.5T240-680Zm160 340q-25 0-42.5-17.5T340-400q0-25 17.5-42.5T400-460q25 0 42.5 17.5T460-400q0 25-17.5 42.5T400-340Zm0-160q-25 0-42.5-17.5T340-560q0-25 17.5-42.5T400-620q25 0 42.5 17.5T460-560q0 25-17.5 42.5T400-500Zm0 300q-17 0-28.5-11.5T360-240q0-17 11.5-28.5T400-280q17 0 28.5 11.5T440-240q0 17-11.5 28.5T400-200Zm0-480q-17 0-28.5-11.5T360-720q0-17 11.5-28.5T400-760q17 0 28.5 11.5T440-720q0 17-11.5 28.5T400-680Zm0 580q-8 0-14-6t-6-14q0-8 6-14t14-6q8 0 14 6t6 14q0 8-6 14t-14 6Zm0-720q-8 0-14-6t-6-14q0-8 6-14t14-6q8 0 14 6t6 14q0 8-6 14t-14 6Zm160 480q-25 0-42.5-17.5T500-400q0-25 17.5-42.5T560-460q25 0 42.5 17.5T620-400q0 25-17.5 42.5T560-340Zm0-160q-25 0-42.5-17.5T500-560q0-25 17.5-42.5T560-620q25 0 42.5 17.5T620-560q0 25-17.5 42.5T560-500Zm0 300q-17 0-28.5-11.5T520-240q0-17 11.5-28.5T560-280q17 0 28.5 11.5T600-240q0 17-11.5 28.5T560-200Zm0-480q-17 0-28.5-11.5T520-720q0-17 11.5-28.5T560-760q17 0 28.5 11.5T600-720q0 17-11.5 28.5T560-680Zm0 580q-8 0-14-6t-6-14q0-8 6-14t14-6q8 0 14 6t6 14q0 8-6 14t-14 6Zm0-720q-8 0-14-6t-6-14q0-8 6-14t14-6q8 0 14 6t6 14q0 8-6 14t-14 6Zm160 620q-17 0-28.5-11.5T680-240q0-17 11.5-28.5T720-280q17 0 28.5 11.5T760-240q0 17-11.5 28.5T720-200Zm0-160q-17 0-28.5-11.5T680-400q0-17 11.5-28.5T720-440q17 0 28.5 11.5T760-400q0 17-11.5 28.5T720-360Zm0-160q-17 0-28.5-11.5T680-560q0-17 11.5-28.5T720-600q17 0 28.5 11.5T760-560q0 17-11.5 28.5T720-520Zm0-160q-17 0-28.5-11.5T680-720q0-17 11.5-28.5T720-760q17 0 28.5 11.5T760-720q0 17-11.5 28.5T720-680Zm120 300q-8 0-14-6t-6-14q0-8 6-14t14-6q8 0 14 6t6 14q0 8-6 14t-14 6Zm0-160q-8 0-14-6t-6-14q0-8 6-14t14-6q8 0 14 6t6 14q0 8-6 14t-14 6Z`
  - `ic_editor_grid_on.xml` ("Pixel", glyph `grid_on`): `M200-120q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h560q33 0 56.5 23.5T840-760v560q0 33-23.5 56.5T760-120H200Zm0-80h133v-133H200v133Zm213 0h134v-133H413v133Zm214 0h133v-133H627v133ZM200-413h133v-134H200v134Zm213 0h134v-134H413v134Zm214 0h133v-134H627v134ZM200-627h133v-133H200v133Zm213 0h134v-133H413v133Zm214 0h133v-133H627v133Z`
  - `ic_editor_history_edu.xml` ("Calligraphy", glyph `history_edu`): `M320-160q-33 0-56.5-23.5T240-240v-80q0-17 11.5-28.5T280-360h80v-90q-30-2-59.5-12.5T249-494q-6-6-9.5-13.5T236-523v-27h-29q-8 0-15.5-3t-13.5-9l-90-90q-12-12-12-28t12-28q29-29 78-42.5t90-13.5q27 0 52.5 4t51.5 15q0-23 16-39t39-16h345q33 0 56.5 23.5T840-720v440q0 50-35 85t-85 35H320Zm120-200h200q17 0 28.5 11.5T680-320v40q0 17 11.5 28.5T720-240q17 0 28.5-11.5T760-280v-440H440v24l229 229q9 9 11 20.5t-3 22.5q-5 11-14 17.5t-23 6.5q-8 0-15.5-3.5T612-412L510-514l-8 8q-14 14-29.5 25T440-464v104ZM224-630h52q17 0 28.5 11.5T316-590v46q12 8 25 11t27 3q23 0 41.5-7t36.5-25l8-8-56-56q-29-29-65-43.5T256-684q-20 0-38 3t-36 9l42 42Zm376 350H320v40h286q-3-9-4.5-19t-1.5-21Zm-280 40v-40 40Z`
  - `ic_editor_gesture.xml` ("Chalk", glyph `gesture`): `M554-120q-54 0-91-37t-37-89q0-76 61.5-137.5T641-460q-3-36-18-54.5T582-533q-30 0-65 25t-83 82q-78 93-114.5 121T241-277q-51 0-86-38t-35-92q0-54 23.5-110.5T223-653q19-26 28-44t9-29q0-7-2.5-10.5T250-740q-5 0-12 3t-15 11q-15 14-34.5 15T155-724q-15-16-15.5-37.5T155-797q24-21 48-32t47-11q46 0 78 32t32 80q0 29-15 64t-50 84q-38 54-56.5 95T220-413q0 17 5.5 26.5T241-377q10 0 17.5-5.5T286-409q13-14 31-34.5t44-50.5q63-75 114-107t107-32q67 0 110 45t49 123h49q21 0 35.5 14.5T840-415q0 21-14.5 35.5T790-365h-49q-8 112-58.5 178.5T554-120Zm2-100q32 0 54-36.5T640-358q-46 11-80 43.5T526-250q0 14 8 22t22 8Z`
  - `ic_editor_close.xml` (nút đóng, glyph `close`): chép nguyên `ic_export_close.xml` của `:feature:export` (viewport 960, tọa độ dương nên không có `<group>`), vì feature không dùng tài nguyên của feature khác.
  - Glyph `colorize` (dòng "Eyedropper") không dùng ở đây: biểu tượng của dòng đó do T-060 thêm.

**Mã đã chạy thử** (2026-12-08, trên a2abd95, qua `scripts/check.sh`, mục 4.1). Tệp mới dán đủ trừ dòng `import` (thêm import theo tên lớp dùng, `ktlintFormat` xếp lại); tệp sửa dán phần đổi. Phần không dán (chuỗi, biểu tượng, `EditorRepository.kt`, `EditorToolSettings.kt`, `CanvasGestures.kt`, `EditorCanvas.kt`, `EditorWorkspace.kt`, dây nối của `EditorRoute`) đã tả đủ ở trên. Toàn bộ code và test chạy thử (52 test mới, các test sửa, ảnh chuẩn) có ở nhánh tham chiếu `trial/T-022-co-tay` trên origin (không PR, không merge): khi lời tả ở đây chưa đủ, phiên đọc bằng `git show origin/trial/T-022-co-tay:<file>`; test và code của task vẫn theo plan này, plan thắng khi hai bên khác nhau.

`drawing/Brushes.kt` (tệp mới):

```kotlin
package com.vgl.draw.animation.feature.editor.drawing

/** The shape of the tip of a brush. */
internal enum class Nib {
    ROUND,
    SQUARE,

    /** A flat pen held at 45 degrees: thick across that angle, thin along it. */
    FLAT,
}

/**
 * How a kind of brush draws (plan T-022, section 3.1). [blurFraction] times the size is the radius of the soft edge,
 * 0 for a hard edge. [alphaFactor] multiplies the opacity of the whole stroke. [minPressureWidth] is the part of the
 * size drawn at no pressure, 1 when the brush does not follow pressure. [grain] changes the opacity from one segment to
 * the next, always the same way for the same points, so a redo gives the same pixels.
 */
internal data class BrushProfile(
    val blurFraction: Float = 0f,
    val alphaFactor: Float = 1f,
    val nib: Nib = Nib.ROUND,
    val antiAlias: Boolean = true,
    val minPressureWidth: Float = 0.5f,
    val grain: Boolean = false,
)

internal fun BrushKind.profile(): BrushProfile = when (this) {
    BrushKind.PENCIL -> BrushProfile()
    BrushKind.INK -> BrushProfile(minPressureWidth = 0.15f)
    BrushKind.MARKER -> BrushProfile(alphaFactor = 0.6f, nib = Nib.SQUARE, minPressureWidth = 1f)
    BrushKind.AIRBRUSH -> BrushProfile(blurFraction = 0.5f, alphaFactor = 0.35f)
    BrushKind.SOFT -> BrushProfile(blurFraction = 0.25f)
    BrushKind.PIXEL -> BrushProfile(nib = Nib.SQUARE, antiAlias = false, minPressureWidth = 1f)
    BrushKind.CALLIGRAPHY -> BrushProfile(nib = Nib.FLAT)
    BrushKind.CHALK -> BrushProfile(alphaFactor = 0.85f, grain = true)
}

/** The eraser of this version: hard and round, whatever its kind says. */
internal val EraserProfile = BrushProfile(minPressureWidth = 1f)

internal fun BrushSpec.profile(): BrushProfile = if (erase) EraserProfile else kind.profile()

/** How much farther than half the size a square or flat tip reaches: its corner, at most the diagonal. */
private const val CORNER_REACH = 1.42f

/**
 * How far from its points the stroke can change pixels: half the size, to the corner of a square or flat tip, plus
 * twice the radius of the soft edge (a blur still shows faintly that far out, plan T-022, section 4.1).
 */
fun BrushSpec.reachPx(): Float {
    val profile = profile()
    val half = sizePx / 2f * (if (profile.nib == Nib.ROUND) 1f else CORNER_REACH)
    return half + 2f * profile.blurFraction * sizePx
}

/** The most the stabilizer pulls a point back toward the line drawn so far, at 100 %. */
private const val MAX_SMOOTHING = 0.9f

/**
 * The points of a stroke smoothed by [percent] (0 to 100): each point moves toward the one before it, already
 * smoothed, by `1 - 0.9 * percent / 100` of the way. The first and last points stay where they are, so a stroke ends
 * under the finger, and every point keeps its pressure. At 0 the same list comes back.
 */
fun stabilize(points: List<StrokePoint>, percent: Int): List<StrokePoint> {
    if (percent <= 0 || points.size < 3) return points
    val follow = 1f - MAX_SMOOTHING * percent.coerceAtMost(100) / 100f
    val smoothed = ArrayList<StrokePoint>(points.size)
    var previous = points.first()
    smoothed += previous
    for (index in 1 until points.lastIndex) {
        val point = points[index]
        previous = StrokePoint(
            x = previous.x + follow * (point.x - previous.x),
            y = previous.y + follow * (point.y - previous.y),
            pressure = point.pressure,
        )
        smoothed += previous
    }
    smoothed += points.last()
    return smoothed
}

/**
 * The pressure a point keeps: a stylus gives its own, from 0 to 1; a finger or a mouse always 1, as many devices report
 * the "pressure" of a finger from how much of it touches.
 */
fun pointerPressure(stylus: Boolean, pressure: Float): Float = if (stylus) pressure.coerceIn(0f, 1f) else 1f
```

`drawing/StrokeRasterizer.kt` (thay cả tệp):

```kotlin
/**
 * Draws a stroke with its brush (plan T-022, section 3.1). The stroke under the finger and the finished one go through
 * the same steps, and the same stroke always gives the same pixels: a redo draws it again.
 *
 * A stroke of one width all along is one path through the middle of each pair of points, as the pencil of T-019 drew
 * it; a width that follows the pressure, a flat tip or a grain draws segment by segment, inside a layer of its own when
 * the stroke is not opaque, so the segments do not darken where they overlap. The eraser clears pixels the same way.
 */
object StrokeRasterizer {
    private const val FULL_OPACITY = 100
    private const val OPAQUE = 255

    /** Half the width of the flat tip, across and along x and y: the tip is held at 45 degrees. */
    private const val FLAT_NIB = 0.7071f

    /** The thinnest a flat tip draws, along its own angle. */
    private const val HAIRLINE = 1f

    /** The grain: the opacity of a segment of chalk goes from this part to the whole of the stroke's. */
    private const val GRAIN_MIN = 0.55f

    fun draw(canvas: Canvas, stroke: Stroke) {
        val brush = stroke.brush
        val profile = brush.profile()
        val paint = paintFor(brush, profile)
        val raw = stroke.points
        val first = raw.first()
        // A tap often gives a few points at the same place: a path without length draws nothing.
        if (raw.all { it.x == first.x && it.y == first.y }) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(first.x, first.y, widthAt(brush, profile, first.pressure) / 2f, paint)
            return
        }
        paint.style = Paint.Style.STROKE
        val points = stabilize(raw, brush.stabilizerPercent).let { smoothed ->
            if (profile.antiAlias) smoothed else smoothed.map { it.copy(x = snap(it.x), y = snap(it.y)) }
        }
        val widths = points.map { widthAt(brush, profile, it.pressure) }
        val sameWidth = widths.all { it == widths.first() }
        if (sameWidth && profile.nib != Nib.FLAT && !profile.grain) {
            paint.strokeWidth = widths.first()
            canvas.drawPath(smoothPath(points), paint)
            return
        }
        drawSegments(canvas, stroke, points, widths, profile, paint)
    }

    private fun paintFor(brush: BrushSpec, profile: BrushProfile): Paint =
        Paint(if (profile.antiAlias) Paint.ANTI_ALIAS_FLAG else 0).apply {
            color = brush.argb
            alpha = if (brush.erase) {
                OPAQUE
            } else {
                val opacity = brush.opacityPercent.coerceIn(0, FULL_OPACITY)
                (Color.alpha(brush.argb) * opacity / FULL_OPACITY * profile.alphaFactor).roundToInt()
            }
            strokeWidth = brush.sizePx
            strokeCap = if (profile.nib == Nib.ROUND) Paint.Cap.ROUND else Paint.Cap.SQUARE
            strokeJoin = Paint.Join.ROUND
            if (brush.erase) xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            if (profile.blurFraction > 0f) {
                maskFilter = BlurMaskFilter(profile.blurFraction * brush.sizePx, BlurMaskFilter.Blur.NORMAL)
            }
        }

    /** The width at a point: the size, or a part of it down to `minPressureWidth` when the brush follows pressure. */
    private fun widthAt(brush: BrushSpec, profile: BrushProfile, pressure: Float): Float {
        if (!brush.pressure || pressure >= 1f || profile.minPressureWidth >= 1f) return brush.sizePx
        val part = profile.minPressureWidth + (1f - profile.minPressureWidth) * pressure.coerceIn(0f, 1f)
        return brush.sizePx * part
    }

    /** The middle of a pixel: a brush without smoothing of its edge then covers whole pixels. */
    private fun snap(value: Float): Float = value.roundToInt() + 0.5f

    /** Through the middle of each pair of points, bent at the points themselves: no corner shows at a point. */
    private fun smoothPath(points: List<StrokePoint>): Path = Path().apply {
        val first = points.first()
        moveTo(first.x, first.y)
        points.zipWithNext { previous, next ->
            quadTo(previous.x, previous.y, (previous.x + next.x) / 2f, (previous.y + next.y) / 2f)
        }
        lineTo(points.last().x, points.last().y)
    }

    private fun drawSegments(
        canvas: Canvas,
        stroke: Stroke,
        points: List<StrokePoint>,
        widths: List<Float>,
        profile: BrushProfile,
        paint: Paint,
    ) {
        val strokeAlpha = paint.alpha
        val layered = !stroke.brush.erase && strokeAlpha < OPAQUE
        val saved = if (layered) {
            val box = stroke.bounds(Int.MAX_VALUE, Int.MAX_VALUE)
            canvas.saveLayerAlpha(RectF(box), strokeAlpha)
        } else {
            -1
        }
        val segmentAlpha = if (layered) OPAQUE else strokeAlpha
        for (index in 0 until points.lastIndex) {
            val from = points[index]
            val to = points[index + 1]
            val width = (widths[index] + widths[index + 1]) / 2f
            paint.alpha = if (profile.grain) (segmentAlpha * grain(index)).roundToInt() else segmentAlpha
            if (profile.nib == Nib.FLAT) {
                drawFlatSegment(canvas, from, to, width, paint)
            } else {
                paint.strokeWidth = width
                canvas.drawLine(from.x, from.y, to.x, to.y, paint)
            }
        }
        paint.alpha = strokeAlpha
        if (saved >= 0) canvas.restoreToCount(saved)
    }

    /** The four corners the flat tip sweeps from [from] to [to], filled, and a hairline where they meet. */
    private fun drawFlatSegment(canvas: Canvas, from: StrokePoint, to: StrokePoint, width: Float, paint: Paint) {
        val dx = width / 2f * FLAT_NIB
        val dy = width / 2f * FLAT_NIB
        val sweep = Path().apply {
            moveTo(from.x + dx, from.y + dy)
            lineTo(to.x + dx, to.y + dy)
            lineTo(to.x - dx, to.y - dy)
            lineTo(from.x - dx, from.y - dy)
            close()
        }
        paint.style = Paint.Style.FILL
        canvas.drawPath(sweep, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = HAIRLINE
        canvas.drawLine(from.x, from.y, to.x, to.y, paint)
    }

    /** A part from [GRAIN_MIN] to 1 that only depends on the number of the segment: the same stroke, the same grain. */
    private fun grain(index: Int): Float {
        var hash = index * -0x61c88647
        hash = hash xor (hash ushr 15)
        hash *= 0x2c1b3c6d
        hash = hash xor (hash ushr 12)
        val unit = (hash and 0xFFFF) / 65535f
        return GRAIN_MIN + (1f - GRAIN_MIN) * unit
    }
}
```

`drawing/FrameContent.kt` (hai chỗ sửa, thêm `import android.graphics.RectF`):

```kotlin
    fun commit(layerId: LayerId, stroke: Stroke): Boolean {
        val cell = layers.firstOrNull { it.layerId == layerId } ?: return false
        if (!stroke.touches(width, height)) return false
        // Nothing to erase on an empty cell: no image is made for it.
        if (stroke.brush.erase && cell.bitmap == null) return false
        // ... unchanged from here
    }

    fun draw(canvas: Canvas, activeLayer: LayerId, live: Stroke?) {
        val saved = canvas.save()
        try {
            // The background fills the whole clip, so the clip has to be the frame.
            canvas.clipRect(0, 0, width, height)
            val activeIndex = layers.indexOfFirst { it.layerId == activeLayer }
            val upTo = if (activeIndex < 0) layers.size else activeIndex + 1
            val liveShows = live != null && activeIndex >= 0 && layers[activeIndex].visible
            if (live != null && liveShows && live.brush.erase) {
                compose(canvas, background, layers.subList(0, activeIndex))
                drawErasing(canvas, layers[activeIndex], live)
            } else {
                compose(canvas, background, layers.subList(0, upTo))
                if (live != null && liveShows) StrokeRasterizer.draw(canvas, live)
            }
            compose(canvas, background = null, layers.subList(upTo, layers.size))
        } finally {
            canvas.restoreToCount(saved)
        }
    }

    /** [cell] with the eraser [live] over it, in a layer of the canvas of its own as large as the frame. */
    private fun drawErasing(canvas: Canvas, cell: LayerCell, live: Stroke) {
        val layer = canvas.saveLayer(RectF(0f, 0f, width.toFloat(), height.toFloat()), null)
        compose(canvas, background = null, listOf(cell))
        StrokeRasterizer.draw(canvas, live)
        canvas.restoreToCount(layer)
    }
```

`drawing/CanvasGestures.kt`: ba chỗ `down.pressure`, `change.pressure` (hai lần) thành `pressureOf(down)`, `pressureOf(change)`, và ở cuối tệp:

```kotlin
/** Only a stylus gives its pressure; a finger always 1 ([pointerPressure]). */
private fun pressureOf(change: PointerInputChange): Float =
    pointerPressure(stylus = change.type == PointerType.Stylus, pressure = change.pressure)
```

`data/DefaultEditorRepository.kt` (tham số mới cuối hàm dựng, ba thành phần sau `palette`, hai hàm trong `companion`):

```kotlin
    private val dataStore: DataStore<Preferences>,
) : EditorRepository {
    private val palette = BackgroundPalette.Default

    override val stylusPressureDefault: Flow<Boolean> get() = settings.stylusPressure

    override val brushPressure: Flow<Map<BrushKind, Boolean>> = dataStore.data
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            // Not the message: it may hold a path.
            logger.warn(TAG, "Brush pressure not read: ${cause.javaClass.simpleName}")
            emit(emptyPreferences())
            delay(retryDelayMillis(attempt))
            true
        }
        .map { preferences ->
            BrushKind.entries.mapNotNull { kind -> preferences[pressureKey(kind)]?.let { kind to it } }.toMap()
        }
        .distinctUntilChanged()

    override suspend fun setBrushPressure(kind: BrushKind, on: Boolean) {
        dataStore.edit { it[pressureKey(kind)] = on }
    }

    // in the companion object:
        const val MAX_RETRY_DELAY_MILLIS = 30_000L
        const val MAX_RETRY_SHIFT = 5

        /** `editor_brush_pressure_ink`, and so on: the name of the brush never changes once on a device. */
        fun pressureKey(kind: BrushKind) =
            booleanPreferencesKey("editor_brush_pressure_" + kind.name.lowercase(Locale.ROOT))

        fun retryDelayMillis(attempt: Long): Long =
            min(1_000L shl attempt.coerceAtMost(MAX_RETRY_SHIFT.toLong()).toInt(), MAX_RETRY_DELAY_MILLIS)
```

`EditorUiState.kt` (`Ready` thêm `brush`, `eraser`, `pressureOn`, `sheet` như mục (b); hàm mới trong `Ready`; hai hiệu ứng mới `data object ComingSoon`, `data object SettingNotSaved`):

```kotlin
        fun strokeSpec(): BrushSpec? = when (tool) {
            EditorTool.BRUSH -> BrushSpec(
                kind = brush.kind,
                sizePx = brush.sizePx.toFloat(),
                argb = EditorBrushDefaults.pencil(project.background).argb,
                opacityPercent = brush.opacityPercent,
                stabilizerPercent = brush.stabilizerPercent,
                pressure = pressureOn,
            )
            EditorTool.ERASER -> EditorBrushDefaults.eraser(eraser.sizePx.toFloat())
            else -> null
        }
```

`EditorViewModel.kt` (phần đổi; `open()` thêm `brush = savedBrush()`, `sheet = EditorSheet.entries.firstOrNull { it.name == savedState.get<String>(KEY_SHEET) }` vào `Ready`; `onToolClick` thêm `setSheet(null)` ở cuối; `companion` thêm `KEY_BRUSH = "brush"`, `KEY_SIZE = "size"`, `KEY_OPACITY = "opacity"`, `KEY_STABILIZER = "stabilizer"`, `KEY_SHEET = "sheet"`):

```kotlin
    private val pressureInSession = MutableStateFlow<Map<BrushKind, Boolean>>(emptyMap())
    private var pressureWriteJob: Job? = null
    private var pressureWrites = 0

    val uiState: StateFlow<EditorUiState> =
        combine(
            state,
            featureFlags.enabled(FeatureFlag.EXPORT),
            repository.stylusPressureDefault,
            repository.brushPressure,
            pressureInSession,
        ) { current, exportEnabled, stylusDefault, kept, inSession ->
            if (current is EditorUiState.Ready) {
                val kind = current.brush.kind
                current.copy(
                    exportEnabled = exportEnabled,
                    pressureOn = inSession[kind] ?: kept[kind] ?: stylusDefault,
                )
            } else {
                current
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), EditorUiState.Loading)

    private fun commitStroke(frameId: FrameId, stroke: Stroke) {
        val current = state.value as? EditorUiState.Ready ?: return
        val frame = current.frame?.takeIf { it.frameId == frameId } ?: return
        val erasing = when (current.tool) {
            EditorTool.BRUSH -> false
            EditorTool.ERASER -> true
            else -> return
        }
        if (stroke.brush.erase != erasing) return
        val step = frame.commitStep(current.activeLayerId, stroke) ?: return
        history.push(step)
        state.value = current.copy(
            revision = current.revision + 1,
            canUndo = history.canUndo,
            canRedo = history.canRedo,
        )
        // For developers only: at the info level the strokes would push everything else out of a crash report.
        logger.debug(LOG_TAG, "${if (erasing) "Erase" else "Stroke"}: points=${stroke.points.size}")
        if (!erasing) markFirstStrokeOnce()
        markUnsaved()
        packLater(step)
    }

    fun onToolAgain(tool: EditorTool) {
        if (state.value !is EditorUiState.Ready) return
        when (tool) {
            EditorTool.BRUSH -> setSheet(EditorSheet.BRUSH)
            else -> effectChannel.trySend(EditorEffect.ComingSoon)
        }
    }

    fun onSheetDismiss() {
        setSheet(null)
    }

    fun onBrushClick(kind: BrushKind) {
        if (state.value !is EditorUiState.Ready) return
        updateBrush { it.copy(kind = kind) }
        logger.info(LOG_TAG, "Brush: ${kind.name}")
    }

    /** Sliders are not logged: one drag is dozens of values. */
    fun onBrushSizeChange(sizePx: Int) {
        updateBrush { it.copy(sizePx = sizePx.coerceIn(ToolLimits.sizes)) }
    }

    fun onOpacityChange(percent: Int) {
        updateBrush { it.copy(opacityPercent = percent.coerceIn(ToolLimits.opacities)) }
    }

    fun onStabilizerChange(percent: Int) {
        updateBrush { it.copy(stabilizerPercent = percent.coerceIn(ToolLimits.percents)) }
    }

    fun onPressureChange(on: Boolean) {
        val kind = (state.value as? EditorUiState.Ready)?.brush?.kind ?: return
        pressureInSession.update { it + (kind to on) }
        val before = pressureWriteJob
        val ticket = ++pressureWrites
        pressureWriteJob = viewModelScope.launch {
            before?.join()
            try {
                repository.setBrushPressure(kind, on)
                logger.info(LOG_TAG, "Pressure: saved")
            } catch (e: IOException) {
                logger.warn(LOG_TAG, "Pressure: not saved")
                effectChannel.trySend(EditorEffect.SettingNotSaved)
                return@launch
            }
            // The value kept on the device now says the same, unless a newer switch waits behind this write.
            if (ticket == pressureWrites) pressureInSession.update { it - kind }
        }
    }

    private fun updateBrush(change: (BrushSettings) -> BrushSettings) {
        val current = state.value as? EditorUiState.Ready ?: return
        val brush = change(current.brush)
        savedState[KEY_BRUSH] = brush.kind.name
        savedState[KEY_SIZE] = brush.sizePx
        savedState[KEY_OPACITY] = brush.opacityPercent
        savedState[KEY_STABILIZER] = brush.stabilizerPercent
        state.update { if (it is EditorUiState.Ready) it.copy(brush = brush) else it }
    }

    private fun setSheet(sheet: EditorSheet?) {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.sheet == sheet) return
        savedState[KEY_SHEET] = sheet?.name
        state.update { if (it is EditorUiState.Ready) it.copy(sheet = sheet) else it }
        logger.info(LOG_TAG, "Sheet: ${sheet?.name ?: "closed"}")
    }

    private fun savedBrush(): BrushSettings {
        val defaults = BrushSettings()
        val savedKind = savedState.get<String>(KEY_BRUSH)
        return BrushSettings(
            kind = BrushKind.entries.firstOrNull { it.name == savedKind } ?: defaults.kind,
            sizePx = savedState.get<Int>(KEY_SIZE)?.takeIf { it in ToolLimits.sizes } ?: defaults.sizePx,
            opacityPercent = savedState.get<Int>(KEY_OPACITY)?.takeIf { it in ToolLimits.opacities }
                ?: defaults.opacityPercent,
            stabilizerPercent = savedState.get<Int>(KEY_STABILIZER)?.takeIf { it in ToolLimits.percents }
                ?: defaults.stabilizerPercent,
        )
    }
```

`EditorScreen.kt` (vùng dưới thanh tiêu đề của `EditorScreen`; `val sheetOpen = (uiState as? EditorUiState.Ready)?.sheet != null` ở đầu hàm):

```kotlin
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            when (uiState) {
                                is EditorUiState.Ready -> EditorWorkspace(
                                    state = uiState,
                                    onToolClick = onToolClick,
                                    onStroke = onStroke,
                                    onComingSoon = onComingSoon,
                                    modifier = Modifier.fillMaxSize(),
                                    onToolAgain = onToolAgain,
                                )
                                EditorUiState.Failed -> OpenFailed(onRetry, Modifier.align(Alignment.Center))
                                EditorUiState.Loading, EditorUiState.Disabled -> Unit
                            }
                            if (!sheetOpen) SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
                        }
                        if (uiState is EditorUiState.Ready) {
                            EditorTimeline(uiState, oneRowTimeline, onFrameClick, onComingSoon)
                        }
                    }
                    if (uiState is EditorUiState.Ready) {
                        EditorSheetHost(uiState, sheetActions, Modifier.align(Alignment.BottomCenter))
                    }
                    if (sheetOpen) SnackbarHost(snackbarHostState, Modifier.align(Alignment.TopCenter))
                }
```

`EditorSheets.kt` (tệp mới, trừ `import` và hằng số dp đã kể ở mục (c); `BrushKind.icon`, `BrushKind.label` là hai `when` theo bảng biểu tượng và chuỗi ở trên):

```kotlin
/** What the sheets report; every action has a default that does nothing, as the tests of other screens need. */
class EditorSheetActions(
    val onDismiss: () -> Unit = {},
    val onBrushClick: (BrushKind) -> Unit = {},
    val onBrushSizeChange: (Int) -> Unit = {},
    val onOpacityChange: (Int) -> Unit = {},
    val onStabilizerChange: (Int) -> Unit = {},
    val onPressureChange: (Boolean) -> Unit = {},
)

@Composable
internal fun EditorSheetHost(state: EditorUiState.Ready, actions: EditorSheetActions, modifier: Modifier = Modifier) {
    when (state.sheet) {
        EditorSheet.BRUSH -> SheetFrame(stringResource(R.string.editor_sheet_brush), actions.onDismiss, modifier) {
            BrushSheetBody(state, actions)
        }
        null -> Unit
    }
}

@Composable
private fun SheetFrame(title: String, onDismiss: () -> Unit, modifier: Modifier, body: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(EditorTestTags.SHEET)
            .background(colors.surfaceContainerHigh)
            // Touches on the sheet stay on it: none reaches the canvas under it.
            .pointerInput(Unit) { detectTapGestures {} }
            .padding(bottom = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(SheetGap),
    ) {
        Box(Modifier.fillMaxWidth().height(HandleHeight), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(HandleBarWidth, HandleBarHeight)
                    .clip(RoundedCornerShape(HandleBarCorner))
                    .background(colors.outline),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HeaderHeight)
                .padding(start = Spacing.lg, end = HeaderEndPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                color = colors.onSurface,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(TouchTarget).testTag(EditorTestTags.SHEET_CLOSE)) {
                Icon(
                    painter = painterResource(R.drawable.ic_editor_close),
                    contentDescription = stringResource(R.string.editor_sheet_close),
                    tint = colors.onSurface,
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            body()
        }
    }
}

@Composable
private fun BrushSheetBody(state: EditorUiState.Ready, actions: EditorSheetActions) {
    val brush = state.brush
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        BrushKind.entries.chunked(BRUSHES_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                row.forEach { kind ->
                    BrushTile(kind, selected = kind == brush.kind, onClick = { actions.onBrushClick(kind) })
                }
            }
        }
    }
    EditorSlider(
        label = stringResource(R.string.editor_slider_size),
        valueText = stringResource(R.string.editor_size_px, brush.sizePx),
        value = brush.sizePx,
        range = ToolLimits.sizes,
        onChange = actions.onBrushSizeChange,
        tag = EditorTestTags.SLIDER_SIZE,
    )
    EditorSlider(
        label = stringResource(R.string.editor_slider_opacity),
        valueText = stringResource(R.string.editor_percent, brush.opacityPercent),
        value = brush.opacityPercent,
        range = ToolLimits.opacities,
        onChange = actions.onOpacityChange,
        tag = EditorTestTags.SLIDER_OPACITY,
    )
    EditorSlider(
        label = stringResource(R.string.editor_slider_stabilizer),
        valueText = stringResource(R.string.editor_percent, brush.stabilizerPercent),
        value = brush.stabilizerPercent,
        range = ToolLimits.percents,
        onChange = actions.onStabilizerChange,
        tag = EditorTestTags.SLIDER_STABILIZER,
    )
    SwitchRow(
        text = stringResource(R.string.editor_pressure),
        checked = state.pressureOn,
        onChange = actions.onPressureChange,
        tag = EditorTestTags.PRESSURE,
    )
}

@Composable
private fun RowScope.BrushTile(kind: BrushKind, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(TileCorner)
    val content = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
    Column(
        modifier = Modifier
            .weight(1f)
            .height(TileHeight)
            .testTag(EditorTestTags.brush(kind))
            .clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
            .then(if (selected) Modifier.border(TileBorder, colors.primary, shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(top = TileTopPadding, bottom = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(kind.icon),
            contentDescription = null,
            modifier = Modifier.size(TileIconSize),
            tint = if (selected) colors.onPrimaryContainer else colors.onSurface,
        )
        // No textAlign: the column centers the text, and getLineRight then stays within the node (section 4).
        Text(text = stringResource(kind.label), color = content, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
internal fun EditorSlider(
    label: String,
    valueText: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    tag: String,
) {
    val colors = MaterialTheme.colorScheme
    val currentOnChange by rememberUpdatedState(onChange)
    val currentValue by rememberUpdatedState(value)
    val span = (range.last - range.first).coerceAtLeast(1)
    val fraction = (value - range.first).toFloat() / span
    val change: (Int) -> Unit = { target ->
        val clamped = target.coerceIn(range)
        if (clamped != currentValue) currentOnChange(clamped)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(SliderHeight)
            .testTag(tag)
            // The label is read from the text below, once; no description repeats it.
            .semantics(mergeDescendants = true) {
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value.toFloat(),
                    range = range.first.toFloat()..range.last.toFloat(),
                )
                setProgress { target ->
                    change(target.roundToInt())
                    true
                }
            }
            .pointerInput(range) {
                val thumb = ThumbSize.toPx()
                detectTapGestures { change(valueAt(it.x, size.width.toFloat(), thumb, range)) }
            }
            .pointerInput(range) {
                val thumb = ThumbSize.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { change(valueAt(it.x, size.width.toFloat(), thumb, range)) },
                ) { pointer, _ ->
                    pointer.consume()
                    change(valueAt(pointer.position.x, size.width.toFloat(), thumb, range))
                }
            },
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(Modifier.fillMaxWidth().height(SliderRowHeight), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                color = colors.onSurface,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
            Text(text = valueText, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(ThumbSize)
                .drawBehind {
                    val thumb = ThumbSize.toPx()
                    val track = TrackHeight.toPx()
                    val corner = CornerRadius(track / 2f)
                    val top = (size.height - track) / 2f
                    val center = thumb / 2f + fraction * (size.width - thumb)
                    drawRoundRect(colors.surfaceContainerHighest, Offset(0f, top), Size(size.width, track), corner)
                    drawRoundRect(colors.primary, Offset(0f, top), Size(center, track), corner)
                    drawCircle(colors.primary, radius = thumb / 2f, center = Offset(center, size.height / 2f))
                },
        )
    }
}

/** The value under [x] on a block [width] wide: the thumb's center goes from half the thumb to the other end. */
private fun valueAt(x: Float, width: Float, thumb: Float, range: IntRange): Int {
    val travel = (width - thumb).coerceAtLeast(1f)
    val fraction = ((x - thumb / 2f) / travel).coerceIn(0f, 1f)
    return range.first + (fraction * (range.last - range.first)).roundToInt()
}

@Composable
private fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit, tag: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TouchTarget)
            .testTag(tag)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(SwitchGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}
```

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Stroke.kt` | 8 `BrushKind`; `BrushSpec` thêm `stabilizerPercent`, `pressure`, `erase`; `touches` dùng `reachPx()`; `EditorBrushDefaults.eraser` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Brushes.kt` | `Nib`, `BrushProfile`, `profile()`, `reachPx()`, `stabilize`, `pointerPressure` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeRasterizer.kt` | Vẽ theo cọ, lực bút, chống rung, tẩy |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeStep.kt` | `bounds` dùng `reachPx()` (một dòng và chú thích) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | Tẩy trên ô trống không tạo ảnh; nét tẩy đang kéo vẽ trong lớp riêng |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CanvasGestures.kt` | Lực chỉ lấy từ con trỏ kiểu bút (`pressureOf`) |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `BrushSettings`, `EraserSettings`, `EditorSheet`, `ToolLimits` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | Trường mới của `Ready`, `strokeSpec()`, `ComingSoon`, `SettingNotSaved` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `uiState` có lực bút; hàm bảng, cọ, thanh trượt, lực bút; `commitStroke` nhận tẩy; khóa `SavedStateHandle` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `stylusPressureDefault`, `brushPressure`, `setBrushPressure` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Nhận `DataStore<Preferences>`; cài ba thành phần trên |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Thông số nét từ `strokeSpec()`; tẩy vẽ được |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | `onToolAgain`; ô cỡ theo công cụ |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Bảng "Brush", `EditorSheetHost`, `EditorSlider`, hàng công tắc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Tham số mới, `EditorSheetHost`, thông báo khi có bảng, Back đóng bảng, thẻ test mới |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | Chuỗi mới |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Chuỗi mới, bản tiếng Việt |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_edit.xml` | Biểu tượng "Pencil" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_ink_pen.xml` | Biểu tượng "Ink" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_ink_marker.xml` | Biểu tượng "Marker" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_blur_on.xml` | Biểu tượng "Airbrush" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_grid_on.xml` | Biểu tượng "Pixel" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_history_edu.xml` | Biểu tượng "Calligraphy" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_gesture.xml` | Biểu tượng "Chalk" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_close.xml` | Nút đóng bảng |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/BrushesTest.kt` | 10 test: hình từng cọ, vẽ lại, tầm với, vùng nét, chống rung, lực bút, nét mặc định |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/EraserTest.kt` | 4 test: tẩy, hoàn tác, ô trống, nét tẩy đang kéo |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorToolsTest.kt` | 11 test ViewModel |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSheetsTest.kt` | 14 test giao diện bảng "Brush" |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `readyState` nhận `brush`, `pressureOn`, `sheet`; kho giả có lực bút (`stylusDefault`, `pressureOverrides`, `pressureWriteFails`, `pressureWrites`, `pressureWritesStarted`, `holdPressureWrite()`, `releasePressureWrite()` thả từng lần ghi, cũ nhất trước) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Mục 3.5 (`notBuiltControls_callComingSoon`) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvasGestureTest.kt` | Mục 3.5 (`otherTool_movesButDoesNotDraw`); 2 test mới (tẩy, lực của bút và ngón) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | 6 test mới trên màn thật |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Dựng kho với DataStore thật trong thư mục tạm, đóng bằng `cancelAndJoin`; `MemorySettings.stylusPressure` thành luồng thật; 2 test mới |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | 3 test ảnh mới; `Screen` nhận `sheet`, `brush` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-brush_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-brush_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-brush_small.png` | Ảnh chuẩn mới, khung 360 × 640 |
| Tạo | `app/src/deviceScenarios/T-022-bang-co.txt` | Kịch bản emulator: mở bảng "Brush", chọn "Ink", Back đóng bảng, chạm lại tẩy không mở bảng; `timeout: 180`. T-060 nối các bước của nó vào cuối tệp này (không tạo tệp riêng) |
| Sửa | `scripts/device-scenario.py` | Ngân sách kịch bản mặc định 1300 thành 1600 (dòng "Deadlines" của docstring đầu tệp và `env_seconds("DEVICE_SCENARIOS_BUDGET", ...)`), ADR-0032/L1 |
| Sửa | `scripts/device-session.sh` | Như trên: chú thích `DEVICE_SCENARIOS_BUDGET` ở đầu tệp và `${DEVICE_SCENARIOS_BUDGET:-...}` của lệnh `timeout` |
| Sửa | `docs/ops/test-sessions.md` | Như trên: "(mặc định 1300)" thành "(mặc định 1600)" ở đoạn **Hạn chót** của mục 5 |
| Sửa | `docs/features/editor/design/review/summary.md` | `scripts/design-compare.sh editor` sinh lại (2 ảnh mới được so) |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-brush_light_compare.png` | Ảnh so sánh do `design-compare.sh` sinh |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-brush_dark_compare.png` | Như trên |

Ngân sách kịch bản (ADR-0032/L1, `docs/ops/test-sessions.md` mục 5): mọi tệp ở `app/src/deviceScenarios/` chạy ở mỗi `device-session`. Năm tệp có sẵn, mỗi tệp `timeout: 180`, dùng đúng 5 × (180 + 80) = 1300 giây. Tệp của plan này thêm 180 + 80: tổng 1560, làm tròn lên hàng trăm là 1600; T-060 (cùng đợt, chạy sau) nối bước của nó vào tệp này và nâng `timeout:` lên 220, tổng 5 × 260 + 300 = 1600, không đổi ngân sách nữa. Trần của ADR-0032/L1: (`timeout-minutes: 50` của `.github/workflows/device-session.yml` − 20) × 60 − 120 = 1680, làm tròn xuống 1600; 1600 không vượt trần nên không sửa workflow, `timeout-minutes` giữ 50 (`device-session.sh` chạy trình chạy trong `timeout -k 30` 1720 giây, 28,7 phút, cộng 20 phút dựng emulator và build còn trong 50 phút). Ba file ngân sách là file của dự án mẫu; theo ADR-0032/L1, ở app mô tả PR ghi "giá trị chỉ app cần, không đề xuất về dự án mẫu" (con số phụ thuộc số tệp kịch bản của riêng app; câu hỏi 8). Nơi khác nhắc tên ba file này: `.github/workflows/device-session.yml`, `app/src/main/kotlin/com/vgl/draw/animation/ui/UiAutomatorTags.kt`, `app/src/test/kotlin/com/vgl/draw/animation/network/NetworkDialogHostTest.kt`, `app/src/test/kotlin/com/vgl/draw/animation/ui/UiAutomatorTagsTest.kt`, `scripts/tests/fake-adb`, `scripts/plan-check.py` (nạp `device-scenario.py` cho lệnh `check`) chỉ nhắc tên hay dùng hàm khác, không đọc con số; `scripts/tests/run.sh` đặt ngân sách riêng trong từng test. Không ảnh hưởng (đã chạy `scripts/tests/run.sh`, mục 4.1).

Bảy ảnh chuẩn có sẵn của `feature/editor/src/test/screenshots/` không đổi (đã kiểm khi chạy thử, mục 4.1). Nơi đọc ảnh chuẩn: `scripts/check.sh` (theo đường dẫn trong test) và `scripts/design-compare.sh`; không script nào khác đọc tên các ảnh mới.

`docs/features/editor/design/review/summary.md` do `scripts/design-compare.sh editor` ghi lại (khi chạy thử: hai dòng `tool-brush` đổi từ "thiếu ảnh chuẩn screenshot" thành 6.9% và 10.1%). Bốn nơi khác có chữ `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` là chương trình ghi ra chính tệp này (plan không sửa, chỉ chạy); `scripts/device-session.sh` và `.github/workflows/device-session.yml` nói tới `summary.md` của thư mục phiên thử, một tệp khác cùng tên; `scripts/tests/run.sh` kiểm các script đó trên dữ liệu thử của riêng nó.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới. Màn vẽ đi sau `feature_editor_enabled` có sẵn.
- Quảng cáo: Không chạm. Bảng công cụ không có quảng cáo (spec mục 5).
- Sự kiện phân tích: Không chạm. Không thêm sự kiện nào.
- File R2: Không chạm.
- Dữ liệu trên máy: 8 khóa mới `editor_brush_pressure_<cọ>` (bật, tắt, hay không có khi chưa chỉnh) trong DataStore `app_preferences`, đúng dòng "Lực bút chỉnh riêng của từng cọ" ở spec mục 6. Khóa mới, không đổi khóa cũ, không chuyển dữ liệu (không chạm điểm chặn 9). Khóa do module editor khai báo, chỉ module editor đọc và ghi (câu hỏi 3). Cọ, cỡ, độ đậm, chống rung chỉ nằm trong `SavedStateHandle`.
- **Quyền truy cập:** Không thêm. Đã tra từ API 26 tới 36: `android.graphics.Canvas`, `Paint`, `Path`, `BlurMaskFilter`, `PorterDuffXfermode`, `Canvas.saveLayer(RectF, Paint)` và `saveLayerAlpha(RectF, Int)` (có từ API 21) không cần quyền; đọc lực và kiểu con trỏ qua `PointerInputChange.pressure`, `PointerInputChange.type` của Compose không cần quyền; DataStore ghi vào thư mục riêng của app, không cần quyền. Không thêm: `WRITE_EXTERNAL_STORAGE`, `RECORD_AUDIO` (của feature khác, plan không dùng).
- **Thư viện và SDK:** Không thêm. Lớp mới dùng: `androidx.datastore.core.DataStore`, `androidx.datastore.preferences.core.*` từ `androidx-datastore-preferences` (đã có trong `gradle/libs.versions.toml`; `:core:data` khai `api`, `:feature:editor` đã `implementation(project(":core:data"))`, nên có trên classpath biên dịch của main và test; đã chạy thử, mục 4.1); `androidx.compose.material3.Switch`, `androidx.compose.ui.input.pointer.PointerType`, `androidx.compose.foundation.selection.toggleable` từ BOM Compose có sẵn qua plugin `template.android.compose`; `android.graphics.*` của nền tảng. Không sửa `build.gradle.kts` của module.

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** mép mờ bằng `BlurMaskFilter` (Airbrush, Soft) cho điểm ảnh khác nhau giữa máy dev macOS và CI Linux, như bóng mờ ở `CLAUDE.md`, mục Lệnh. Lần chạy thử trên macOS qua; CI Linux chưa chạy code này.
- **Điều kiện chuyển:** một test của cọ mờ (`BrushesTest.everyBrush_drawsItsOwnShape`, `softStroke_nothingOutsideBounds`, `everyBrush_undoRestores_redoRepeats`) đỏ trên máy phiên hay ở `pr-check` vì số đo của `BlurMaskFilter` (alpha ở mép, điểm ảnh ngoài `bounds`, hay vẽ lại không ra đúng điểm ảnh cũ), sau hai lần sửa số trong `profile()` mà vẫn đỏ cùng điểm đo.
- **Cách làm thay:** bỏ `BlurMaskFilter`; mép mờ vẽ bằng các dấu tròn dùng `RadialGradient` (đặc ở tâm, trong suốt ở mép) đặt cách nhau `sizePx / 4` dọc nét, cùng `reachPx()`. Chỉ chạm `StrokeRasterizer.kt` và `Brushes.kt` (đã có trong mục 3.2). Tiêu chí và test ở mục 4 giữ nguyên, vì các test đó so khoảng (alpha ở mép trong 1 tới 254, tâm Airbrush trong 40 tới 100) chứ không so đúng giá trị. Ba ảnh chuẩn mới không có nét mờ nào (canvas trống), nên không đổi.

### 3.5. Hành vi đã có bị đổi

`python3 scripts/existing-tests.py docs/features/editor/plans/T-022-co-tay-chon-mau.md` (2026-12-08, trên a2abd95, chạy lại sau vòng sửa theo rà soát) báo 917 test dùng tên của các file trong mục 3.2: 209 ở nhóm "Cần xem trước", 524 ở nhóm "Nên xem"; plan nhắc 12 test trong số đó. Phần lớn là test của module khác khớp vì tên chung (`bounds`, `frame`, `open`, `tag`); plan không sửa module nào ngoài `:feature:editor` nên các test đó không đổi (chạy thử: mọi module qua). Đã đọc các test của `feature/editor` trong hai nhóm: `EditorScreenTest` (19), `EditorRouteTest` (11), `EditorViewModelTest` (20), `EditorAutosaveTest` (39), `EditorUndoTest` (24), `EditorCanvasGestureTest` (1), `EditorScreenScreenshotTest` (4), `DefaultEditorRepositoryTest` (8), `FrameContentTest` (7), `StrokeStepTest` (8), `UndoHistoryTest` (2). Khi chạy thử, mọi test có sẵn của `feature/editor` qua mà không đổi câu khẳng định nào, trừ hai test ở hai dòng đầu bảng dưới. Hành vi bị đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm lại công cụ cọ đang chọn gọi `onComingSoon` | "chạm lại công cụ đang chọn gọi `onToolAgain(tool)` thay cho `onComingSoon`" | `EditorScreenTest.notBuiltControls_callComingSoon` (dòng "The tool already chosen has nothing more to show yet either", vòng lặp qua `notBuilt + tool(BRUSH)`) | Viết lại tại chỗ, cùng tên (ADR-0031, câu 1 của tối đa 3). Ý định: điều khiển chưa làm thì báo "Coming soon", không gọi gì khác. Câu mới: vòng lặp chỉ qua 10 thẻ `notBuilt` (danh sách không đổi: `MORE`, `COLOR`, `SIZE`, `OPACITY`, `LAYERS`, `ONION`, `PLAY`, `FPS`, `DUPLICATE`, `ADD_FRAME`), sau lần chạm thứ `index` thì `comingSoonCalls == index + 1`; rồi chạm `tool(BRUSH)`: `comingSoonCalls` vẫn 10 và `toolAgain == [BRUSH]`; cuối test `tools`, `frames` rỗng, `backClicks == 0`. Phần "công cụ chưa có bảng báo Coming soon" chuyển sang ViewModel và màn thật, không bị nới: `EditorToolsTest.toolAgain_opensBrushSheet_otherToolsComingSoon` (tẩy và tô gửi đúng hai `ComingSoon`), `EditorRouteTest.toolAgain_notBuiltTool_showsComingSoon` (chữ "Coming soon" hiện; đối chứng: chưa có trước lần chạm). Đối chứng đỏ khi ý định bị phá: một thẻ `notBuilt` gọi gì khác `onComingSoon` thì `comingSoonCalls` lệch |
| Kéo một ngón khi công cụ là tẩy không sinh nét | "`drawEnabled = frame != null && state.strokeSpec() != null`": tẩy sinh nét | `EditorCanvasGestureTest.otherTool_movesButDoesNotDraw` (dùng `EditorTool.ERASER` làm "công cụ khác") | Cập nhật dữ liệu (ADR-0029, quyết định 2): `EditorTool.ERASER` thành `EditorTool.FILL`, mọi câu khẳng định giữ nguyên (một ngón với công cụ không vẽ thì không sinh nét, hai ngón vẫn dời canvas hơn 50 px). Tẩy sinh nét kiểm ở test mới `EditorCanvasGestureTest.eraser_dragErasesUnderFinger_twoFingersNothing` |
| `commitStroke` bỏ nét khi công cụ không phải cọ | "nhận nét khi công cụ là `BRUSH` hay `ERASER` và `stroke.brush.erase == (tool == ERASER)`" | `EditorViewModelTest.strokeIgnored_changesNothing` (dùng `EditorTool.FILL`) | Giữ nguyên: `FILL` vẫn không vẽ. Thêm `EditorToolsTest.strokeOfOtherTool_dropped`: nét cọ khi công cụ là tẩy, và nét tẩy khi công cụ là cọ, đều bị bỏ |
| Nét vẽ qua màn hình là `EditorBrushDefaults.pencil(background)` | "`brush` là `state.strokeSpec()`": Pencil 8, 100%, chống rung 30%, lực theo Cài đặt | `EditorCanvasGestureTest.drag_drawsInkUnderFinger`, `rotatedViewport_strokeLandsUnderFinger`, `areaChangesSize_strokeStillUnderFinger`, `EditorRouteTest.undoRedo_onCanvas`, `recreate_keepsStrokeAndViewport_dropsUnfinished`, `EditorScreenScreenshotTest.drawingStrokes_light` | Giữ nguyên mọi câu (đã chạy, qua): `stabilize` giữ điểm đầu, cuối và giữ điểm thẳng hàng trên đường thẳng; ngón tay lực 1 cho đúng `sizePx`; `drawingStrokes_light` dựng nét bằng `EditorBrushDefaults.pencil` (chống rung 0) nên ảnh không đổi. Một câu trong các test này đỏ vì làm mượt thì sửa `stabilize`, không sửa test |
| `Stroke.touches`, `Stroke.bounds` tính theo `sizePx / 2` | "`touches` dùng `reachPx()`", "`bounds` dùng `reachPx() + PATCH_MARGIN_PX`" | `FrameContentTest.commit_besideCanvas_nothing`, `StrokeStepTest.patch_coversStrokeOnly`, `StrokeStepTest.patch_wholeCanvas_isCopy` | Giữ nguyên số: với Pencil `reachPx()` bằng `sizePx / 2` (đã chạy, qua) |
| `StrokePoint.pressure` là lực Compose báo, kể cả của ngón | "`StrokePoint.pressure` của ngón luôn là 1" | Không test nào khẳng định lực của điểm (`assertPoint` chỉ so x, y) | Test mới `BrushesTest.pointerPressure_onlyStylus` |
| Ô cỡ ở cột phải hiện số 8 cố định | "Ô cỡ hiện cỡ của công cụ đang chọn" | `EditorScreenScreenshotTest` (ảnh có số 8); không test nào so chữ của ô | Giữ: trạng thái mặc định là 8 nên các ảnh chuẩn có sẵn không đổi (đã chạy). Test mới `EditorSheetsTest.optionsColumn_sizeFollowsTool` |
| `DefaultEditorRepository(store, projects, thumbnails, settings, logger)`; `MemorySettings.stylusPressure` ném lỗi | Thêm tham số `DataStore<Preferences>`; kho đọc `settings.stylusPressure` | `DefaultEditorRepositoryTest.newRepository()`, `MemorySettings` | Cập nhật phần dựng (ADR-0029, quyết định 2): DataStore thật trong `TemporaryFolder`, `repository` thành `by lazy`, `newRepository()` và `@After` đóng DataStore trước bằng `runBlocking { scope.coroutineContext.job.cancelAndJoin() }`, không chỉ `cancel()` (DataStore 1.1.7 chỉ gỡ tệp khỏi `FileStorage.activeFiles` khi job đã xong; mở DataStore thứ hai trên tệp còn giữ ném "multiple DataStores active for the same file"), rồi mới mở lại cùng tệp; `MemorySettings.stylusPressure` là `MutableStateFlow(true)` và `setStylusPressure` ghi vào nó. Không đổi câu khẳng định nào của test có sẵn. Test `pngNotMade_throwsIOException_neverPartBytes` của T-061 (chạy trước trong phiên) cũng nhận DataStore riêng trong `TemporaryFolder`, đặt trước lambda nén; không đổi câu khẳng định |
| `EditorRepository` có 9 thành phần | Thêm 3 | `Fakes.kt` (`FakeEditorRepository` cài interface) | Cập nhật dữ liệu: kho giả cài ba thành phần mới (mục 3.2) |
| `readyState(...)` và `EditorScreen(...)` trong test | Thêm tham số có mặc định | Mọi test dùng chúng | Không đổi: tham số mới có mặc định |

## 4. Kiểm thử

Khung rỗng của bước 3 (đã dựng và chạy khi viết plan, kết quả ở mục 4.1): lớp, hàm và tham số mới có chữ ký đúng; `BrushKind` đủ 8 giá trị; `profile()` trả hồ sơ của Pencil cho mọi cọ; `reachPx()` trả `sizePx / 2`; `stabilize` trả danh sách vào; `pointerPressure` trả `pressure`; `StrokeRasterizer`, `FrameContent`, `CanvasGestures` như trên `origin/main`; `strokeSpec()` trả `EditorBrushDefaults.pencil` cho cọ, `null` cho tẩy; hàm mới của ViewModel rỗng; `brushPressure` của kho thật phát map rỗng, `stylusPressureDefault` phát `true`, `setBrushPressure` không làm gì; `EditorSheetHost` không vẽ gì; chạm lại công cụ vẫn gọi `onComingSoon`; ô cỡ vẫn là 8; chuỗi và biểu tượng đã có.

Dữ liệu chung. `BrushesTest`, `EraserTest`: `@GraphicsMode(NATIVE)`, khung 200 × 400 hai layer như `StrokeStepTest`, mực `INK = 0xFF2F6FE0`; `across(spec)` là nét từ (20, 100) tới (180, 100) qua (100, 100), lực 1; `inked()` là khung mà cả hai layer có nét Pencil 8 dọc x = 60 từ y = 20 tới 380, `edited` đã xóa. `EditorToolsTest`: dựng ViewModel như `EditorUndoTest` (`MainDispatcherRule`, `runTest`, canvas 1080 × 1920, một layer), `line(spec)` từ (100, 100) tới (300, 300) qua (200, 200). `EditorSheetsTest`: `EditorScreen` không trạng thái, khung `en-w411dp-h891dp-xxhdpi`, `@GraphicsMode(NATIVE)`, ghi mọi callback vào danh sách.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-2, tiêu chí 1: bảng "Brush" đủ phần | Compose UI test | `EditorSheetsTest.brushSheet_hasEightBrushesThreeSlidersAndSwitch`: `readyState(sheet = BRUSH)`: 8 node `editor_brush_<cọ>` với chữ "Pencil", "Ink", "Marker", "Airbrush", "Soft", "Pixel", "Calligraphy", "Chalk", bốn ô một hàng từ trái sang phải, hàng sau dưới hàng trước; `editor_brush_pencil` `selected`; `editor_slider_size` có "Size" và "8 px", `editor_slider_opacity` "Opacity" và "100%", `editor_slider_stabilizer` "Stabilizer" và "30%"; `editor_pressure` có "Pressure from stylus" và bật. Đối chứng: `readyState()` không có node `editor_sheet` hay `editor_slider_size` |
| KB-2, tiêu chí 1: chạm lại công cụ | Compose UI test | `EditorSheetsTest.toolAgain_callsOnToolAgain`: `readyState()`, chạm `editor_tool_brush`: `toolAgain == [BRUSH]`; với `tool = ERASER` chạm `editor_tool_eraser`, với `tool = FILL` chạm `editor_tool_fill`: `toolAgain == [BRUSH, ERASER, FILL]`; `tools` rỗng, `comingSoonCalls == 0` (màn không trạng thái chỉ báo lên) |
| KB-2, tiêu chí 1: bảng báo hành động | Compose UI test | `EditorSheetsTest.brushSheet_reportsActions`: `brush.kind = INK`, `pressureOn = false`: `editor_brush_ink` `selected`, `editor_pressure` tắt; chạm `editor_brush_chalk`, `editor_pressure`, `editor_sheet_close`: `brushes == [CHALK]`, `pressures == [true]`, `dismissCalls == 1`, `comingSoonCalls == 0` |
| KB-2, tiêu chí 1: ViewModel mở và đóng bảng | Unit test ViewModel | `EditorToolsTest.toolAgain_opensBrushSheet_otherToolsComingSoon`: `sheet == null`; `onToolAgain(BRUSH)`: `BRUSH`, log `info` "Sheet: BRUSH"; `onSheetDismiss()`: `null`, log "Sheet: closed"; `onToolAgain(BRUSH)`, `onToolClick(ERASER)`: `null`; `onToolAgain(ERASER)`, `onToolClick(FILL)`, `onToolAgain(FILL)`: `sheet == null`, hiệu ứng đúng `[ComingSoon, ComingSoon]` |
| KB-2, tiêu chí 1: chọn cọ, thanh trượt | Unit test ViewModel | `EditorToolsTest.brushSettings_changeAndClamp`: đối chứng `BrushSettings(PENCIL, 8, 100, 30)`; `onBrushClick(INK)`: `INK`, log "Brush: INK"; `onBrushSizeChange(40)`: 40; `(0)`: 1; `(500)`: 100; `onOpacityChange(0)`: 1; `(55)`: 55; `onStabilizerChange(101)`: 100; `(-1)`: 0; không log nào chứa "Size" hay "Opacity" |
| KB-2, tiêu chí 1: thanh trượt nhận chạm, kéo, TalkBack | Compose UI test | `EditorSheetsTest.slider_setProgressAndDrag`: `SetProgress(40f)` trên `editor_slider_size`: `sizes == [40]`; vuốt `editor_slider_opacity` từ `centerLeft` tới `center`: giá trị cuối trong 49 tới 52; chạm `editor_slider_stabilizer` ở (bề rộng − 1, giữa): 100 |
| Thanh trượt đọc nhãn một lần | Compose UI test | `EditorSheetsTest.slider_labelReadOnce`: ngữ nghĩa gộp của `editor_slider_size` không có `ContentDescription`, `Text == ["Size", "8 px"]`, `StateDescription == "8 px"`. Đỏ trước khi sửa (đã chạy): "expected null but was [Size]" vì `EditorSlider` đặt `contentDescription = label` trùng chữ nhãn |
| KB-2, tiêu chí 2: nét theo cỡ, độ đậm của trạng thái | Unit test ViewModel | `EditorToolsTest.stroke_usesChosenBrushSizeOpacity`: đối chứng `strokeSpec() == pencil.copy(stabilizerPercent = 30, pressure = true)`; `onBrushSizeChange(20)`, `onOpacityChange(50)`: `strokeSpec() == BrushSpec(PENCIL, 20f, mực, 50, 30, pressure = true)`; `onStroke` với nét đó: điểm (200, 200) có màu mực (mỗi kênh lệch tối đa 2, vì đọc lại qua alpha nhân sẵn: đo được `#2E6EE1` cho mực `#2F6FE0`) và alpha trong 126 tới 129; (200, 211) alpha khác 0 |
| KB-2, tiêu chí 2: mỗi cọ cho nét khác nhau | Unit test Robolectric `NATIVE` | `BrushesTest.everyBrush_drawsItsOwnShape`: mỗi cọ cỡ 24 vẽ `across` vào ảnh trống; alpha tại (100, 100), (100, 111), (100, 118): Pencil, Ink: 255, 255, 0; Marker tâm 153 cộng trừ 1, ngoài mép 0; Airbrush tâm trong 40 tới 100, ngoài mép trong 1 tới 60; Soft tâm 255, ngoài mép trong 1 tới 254; Pixel: mọi điểm ảnh alpha 0 hoặc 255, (100, 100) là 255; Calligraphy: nét (180, 20) tới (20, 180) có trên hàng y = 100 nhiều hơn nét (20, 20) tới (180, 180) ít nhất 8 điểm ảnh alpha khác 0 (đo: 35 và 1); Chalk: dọc y = 100 có ít nhất 2 giá trị alpha khác 0. Đối chứng: 8 ảnh của cùng nét với lực bật và điểm giữa lực 0,3 đôi một không `sameAs` (Pencil và Ink chỉ khác nhau khi lực nhẹ) |
| KB-2, tiêu chí 2: vẽ lại đúng điểm ảnh cũ | Unit test Robolectric `NATIVE` | `BrushesTest.everyBrush_undoRestores_redoRepeats`: với từng cọ (cỡ 24, độ đậm 60, lực bật, điểm lực 0,2 tới 1) trên `inked()`: chép `before`; `commitStep` không `null`; `after` khác `before`; `undo`: `sameAs(before)`; `redo`: `sameAs(after)`. Đỏ khi `bounds` thiếu mép mờ hay góc của đầu vuông |
| KB-2, tiêu chí 2: vùng nét đủ rộng | Unit test | `BrushesTest.reach_coversBlurAndCorners`: Pencil 8: 4; Soft 24: 24; Airbrush 24: 36; Calligraphy 24 và Marker 24: 12 × 1,42 (sai số 0,01); tẩy 24: 12. `BrushesTest.bounds_addsPatchMargin`: Soft 24 một điểm (100, 100): `Rect(74, 74, 126, 126)`; Pencil 8: `Rect(94, 94, 106, 106)`. `BrushesTest.softStroke_nothingOutsideBounds`: Airbrush 40 qua (60, 200), (100, 210), (140, 200): không điểm ảnh alpha khác 0 nào ngoài `bounds`; đối chứng: có điểm ảnh ngoài hộp nửa cỡ quanh các điểm |
| KB-2, tiêu chí 3: hai ngón không tẩy | Compose UI test | `EditorCanvasGestureTest.secondFinger_dropsStroke` có sẵn (cọ). Mới `eraser_dragErasesUnderFinger_twoFingersNothing`: vẽ nét cọ ngang y = 400 của canvas; chọn tẩy; một ngón xuống rồi ngón thứ hai: số nét vẫn 1, (500, 400) vẫn mực; một ngón kéo cùng đường: lúc ngón còn chạm (500, 400) là trắng (nền hiện ra), nhấc ngón: nét thứ hai có `erase` và cỡ 24, (500, 400) vẫn trắng |
| KB-2, tiêu chí 4: lực bút đổi độ dày | Unit test Robolectric `NATIVE` | `BrushesTest.pressure_changesWidthOnlyWhenOn`: Ink 24, điểm cách nhau 10 từ x = 20 tới 180 trên y = 100, x dưới 100 lực 0,2, còn lại 1: `pressure = true`: (50, 110) alpha 0, (150, 110) alpha 255; `pressure = false`: cả hai 255 |
| KB-2, tiêu chí 4: chỉ bút mới có lực | Unit test | `BrushesTest.pointerPressure_onlyStylus`: `(false, 0.3) == 1`; `(true, 0.3) == 0.3`; `(true, 1.7) == 1` |
| KB-2, tiêu chí 4: lực của bút qua màn hình | Compose UI test | `EditorCanvasGestureTest.stylusPressure_kept_fingerPressureIsOne`: gửi vào `decorView` các `MotionEvent.obtain(...)` (xuống, hai lần di, lên) có `PointerProperties.toolType = TOOL_TYPE_STYLUS`, nguồn `SOURCE_STYLUS`, lực 0,3, kéo ngang y = 400 của canvas: một nét, mọi điểm lực trong 0,3 cộng trừ 0,01; cùng các sự kiện với `TOOL_TYPE_FINGER`, `SOURCE_TOUCHSCREEN`, lực 0,3, ở y = 800: nét thứ hai, mọi điểm lực đúng 1. Đối chứng đã chạy: `pressureOf` coi mọi con trỏ là bút thì đỏ "a finger always gives 1: [0.3, 0.3, 0.3]" |
| KB-2, tiêu chí 4: công tắc riêng cọ, thắng Cài đặt | Unit test ViewModel | `EditorToolsTest.pressureSwitch_overridesDefaultForThatBrushOnly`: `stylusDefault = true`; `onBrushClick(INK)`, `onPressureChange(false)`: `pressureOn` sai, `strokeSpec().pressure` sai, `pressureWrites == [(INK, false)]`; `onBrushClick(PENCIL)`: đúng; `stylusDefault = false`: Pencil sai; `onBrushClick(INK)`, `onPressureChange(true)`: đúng, `strokeSpec().pressure` đúng |
| KB-2, tiêu chí 5: chưa chỉnh thì theo Cài đặt | Unit test ViewModel | `EditorToolsTest.pressureSwitch_followsSettingsUntilTuned`: `stylusDefault = false` từ đầu: cả 8 cọ `pressureOn` sai; đổi `true` khi màn đang mở: đúng (theo dõi luồng). Đối chứng: `pressureOverrides = mapOf(INK to false)`, chọn Ink: sai dù mặc định đúng |
| KB-2, tiêu chí 4, 5: lưu trên máy | Unit test Robolectric | `DefaultEditorRepositoryTest.brushPressure_readsBackInNewRepository`: đối chứng `brushPressure.first()` rỗng; `setBrushPressure(INK, false)`, `(CHALK, true)`: map đúng; `newRepository()` trên cùng tệp: `mapOf(INK to false, CHALK to true)`; tệp có chữ `editor_brush_pressure_ink`. `stylusPressureDefault_followsSettings`: đối chứng `true`; `settings.setStylusPressure(false)`: `false` |
| Ghi lực bút lỗi | Unit test ViewModel | `EditorToolsTest.pressureWriteFails_keepsValueAndReports`: `pressureOverrides = mapOf(INK to true)`, `pressureWriteFails = true`; chọn Ink, `onPressureChange(false)`: `pressureOn` sai và `strokeSpec().pressure` sai (giá trị trong phiên thắng giá trị đã lưu), hiệu ứng đúng `[SettingNotSaved]`, log `warn` "Pressure: not saved". Kho giả ném `IOException`, test không so đối tượng lỗi. Đối chứng: `pressureWriteFails = false`, `onPressureChange(true)`: không thêm hiệu ứng, `pressureWrites == [(INK, true)]` |
| Hai lần bật tắt lực bút liền nhau | Unit test ViewModel | `EditorToolsTest.pressureToggledTwiceQuickly_writesInOrder`: `holdPressureWrite()` (từ đó mỗi lần ghi chờ một `releasePressureWrite()` riêng, cũ nhất trước); chọn Ink, `onPressureChange(false)`, `onPressureChange(true)`: `pressureOn` đúng ngay, `pressureWritesStarted == 1` (lần ghi sau chờ lần trước); `releasePressureWrite()` lần một: `pressureWrites == [(INK, false)]`, `pressureWritesStarted == 2`, `pressureOn` vẫn đúng (giá trị trong phiên của lần sau thắng giá trị vừa lưu là tắt); lần hai: `pressureWrites == [(INK, false), (INK, true)]`, `pressureOn` đúng. Đối chứng đã chạy: bỏ `before?.join()` thì đỏ "the second write waits for the first expected 1 but was 2"; thay `ticket == pressureWrites` bằng điều kiện luôn đúng thì đỏ "the newer switch wins while its write waits" |
| Ghi lực bút lỗi báo trên màn thật | Compose UI test (`EditorRouteTest`, ViewModel thật, kho giả) | `EditorRouteTest.settingNotSaved_showsMessage`: `pressureWriteFails = true`; chạm `editor_tool_brush` (mở bảng); trước lần chạm chưa có chữ, chạm `editor_pressure`: có "Couldn't save this setting.", công tắc tắt. Đối chứng `settingSaved_noMessage`: ghi được thì không có chữ đó, `pressureWrites == [(PENCIL, false)]` |
| Công cụ chưa có bảng vẫn báo "Coming soon" trên màn thật | Compose UI test (`EditorRouteTest`) | `EditorRouteTest.toolAgain_notBuiltTool_showsComingSoon`: chạm `editor_tool_fill` (chọn), rồi chạm lại: có "Coming soon" (đối chứng: chưa có trước lần chạm thứ hai), không có node `editor_sheet` |
| KB-2, tiêu chí 6: chống rung | Unit test | `BrushesTest.stabilizer_reducesTurning`: zíc zắc 21 điểm, x 0 tới 200 cách 10, y xen kẽ 95 và 105, lực khác nhau; `stabilize(p, 0)` là chính `p`; với 30 và 100: cùng số điểm, điểm đầu và cuối bằng của `p`, lực giữ nguyên; tổng góc đổi hướng ở 30 nhỏ hơn ở 0, ở 100 nhỏ hơn ở 30 và nhỏ hơn một nửa ở 0 |
| KB-2, tiêu chí 6: chống rung vào nét | Unit test Robolectric `NATIVE` | `BrushesTest.stabilizer_changesDrawnStroke`: zíc zắc 17 điểm, x 20 tới 180 cách 10, y 70 ở điểm chẵn, 130 ở điểm lẻ, Pencil 4: 0% thì (100, 85) alpha 255 (cột x = 100 có mực từ y 83 tới 90); 100% thì (100, 85) alpha 0 (mực từ y 91 tới 95) |
| Nét mặc định không đổi so với T-019 | Unit test Robolectric `NATIVE` | `BrushesTest.defaultStroke_straightLine_samePixelsAsPencilBefore`: nét thẳng 4 điểm với Pencil 8 và với Pencil 8 chống rung 30, lực bật: `sameAs`. Đối chứng: nét gãy ở (60, 160) với chống rung 30 khác chống rung 0 |
| KB-2, tiêu chí 7: tẩy trên layer đang chọn | Unit test Robolectric `NATIVE` | `EraserTest.erase_clearsUnderStrokeOnSelectedLayerOnly`: `inked()`, `commitStep(top, across(tẩy 24))`: layer trên (60, 100) là 0, (60, 200) là `INK`; layer dưới `sameAs` bản chép trước, `edited` sai; layer trên `edited` đúng |
| KB-2, tiêu chí 7: tẩy hoàn tác được | Unit test Robolectric `NATIVE` | `EraserTest.erase_undoBringsInkBack`: `undo`: layer trên `sameAs` bản trước; `redo`: (60, 100) lại là 0 |
| KB-2, tiêu chí 7: tẩy ô trống | Unit test Robolectric `NATIVE` | `EraserTest.erase_emptyCell_nothing`: ô `bitmap == null`: `commitStep` trả `null`, `bitmap` vẫn `null`, `edited` sai. Đối chứng: cùng nét với Pencil cho một bước |
| KB-2, tiêu chí 7: nét tẩy đang kéo không khoét nền | Unit test Robolectric `NATIVE` | `EraserTest.liveErase_showsLayerBelow`: `inked()`, layer dưới thêm nét đỏ `E5484D` rộng 12 ngang y = 100; `draw(canvas, top, live = across(tẩy))`: (60, 100) và (100, 100) đỏ, (60, 200) `INK`, (10, 10) trắng. Đối chứng: `live = null` thì (60, 100) là `INK` |
| KB-2, tiêu chí 7: qua ViewModel | Unit test ViewModel | `EditorToolsTest.eraser_erasesStroke_isOneUndoStep_marksUnsaved`: nét cọ qua (200, 200), `advanceTimeBy(25_001)`: `SAVED`, (200, 200) là mực; `onToolClick(ERASER)`: `strokeSpec() == EditorBrushDefaults.eraser(24f)`; `onStroke(line(tẩy))`: (200, 200) trong suốt, `UNSAVED`, `canUndo` đúng, `markCalls` vẫn 1, log `debug` "Erase: points=3"; `onUndoClick()`: lại là mực |
| Nét của công cụ khác bị bỏ | Unit test ViewModel | `EditorToolsTest.strokeOfOtherTool_dropped`: công cụ tẩy, nét cọ: (200, 200) trong suốt, `canUndo` sai; công cụ cọ, nét cọ: mực; rồi nét tẩy: vẫn mực |
| KB-2, tiêu chí 2, 7 trên màn thật | Compose UI test (`EditorRouteTest`) | `EditorRouteTest.brushSheet_pickInk_drawThenErase`: chạm `editor_tool_brush` (bảng mở), `editor_brush_ink`, `editor_sheet_close` (bảng đóng); vẽ nét qua giữa canvas: (540, 960) là `INK`; chạm `editor_tool_eraser`, kéo cùng đường: trắng; `markCalls == 1`; log có "Brush: INK" (lần chạm "Ink" tới ViewModel) |
| Bảng nhận chạm, không vẽ xuống canvas | Compose UI test | `EditorSheetsTest.sheet_takesTouches_noStroke`: khung 1 có `frame`, `sheet = BRUSH`; tay nắm của bảng nằm trên canvas (đối chiếu `rect`); vuốt ngang 200 dp dọc tay nắm: `strokes` rỗng. Đối chứng: `sheet = null`, cùng lần vuốt: một nét |
| KB-2, tiêu chí 11: tẩy không tính là nét đầu tiên | Unit test ViewModel | `EditorToolsTest.eraserFirst_doesNotMarkFirstStroke_brushThenDoes`: ô của khung 1 đã có nét Pencil trước khi mở (như dự án đã vẽ); `onToolClick(ERASER)`, nét tẩy qua (200, 200): điểm đó trong suốt, `markCalls == 0`; `onToolClick(BRUSH)`, nét cọ: `markCalls == 1`. Đối chứng đã chạy: bỏ `if (!erasing)` trước `markFirstStrokeOnce()` thì đỏ "the eraser marks nothing expected 0 but was 1". (Câu `markCalls` vẫn 1 của `eraser_erasesStroke_isOneUndoStep_marksUnsaved` không kiểm được điều này: `firstStrokeChecked` đã bật sau nét cọ đầu.) Nét cọ: các test có sẵn của T-019 (`EditorViewModelTest`) |
| Back đóng bảng trước | Compose UI test | `EditorRouteTest.back_closesSheetFirst`: mở bảng, Back của máy: không còn `editor_sheet`, `backCalls == 0`; Back lần nữa: `backCalls == 1` |
| KB-1, trường hợp đặc biệt: giữ sau khi dựng lại | Compose UI test và unit test | `EditorRouteTest.recreate_keepsBrushAndSheet`: mở bảng, chọn Chalk, `SetProgress(42f)` cho cỡ; `scenario.recreate()`: bảng còn mở, `editor_brush_chalk` `selected`, có chữ "42 px". `EditorToolsTest.newViewModel_sameSavedState_keepsToolSettings`: ViewModel mới trên cùng `SavedStateHandle` giữ `BrushSettings(CHALK, 42, 70, 5)` và `sheet == BRUSH`. Đối chứng: `SavedStateHandle` mới (có `size = 500` ngoài giới hạn) cho `BrushSettings()` và `sheet == null` |
| KB-1, tiêu chí 5: bảng ở khung thấp | Compose UI test, khung `en-w640dp-h360dp-land-xxhdpi` | `EditorSheetsTest.lowWindow_sheetScrolls_closeVisible`: bảng bắt đầu dưới thanh tiêu đề (đỉnh ít nhất 48 dp), đáy không quá màn; `editor_sheet_close` thấy trọn 48 dp; đối chứng: trước khi cuộn `editor_pressure` thấy chưa tới 48 dp; sau `performScrollTo()` thấy trọn và chạm được (`pressures == [false]`) |
| Số liệu bảng theo thiết kế | Compose UI test `NATIVE`, khung 411 × 891 | `EditorSheetsTest.brushSheet_matchesDesignNumbers` (cộng trừ 1 dp): `editor_sheet` cao 508, đáy trùng đáy màn, rộng 411; ô Pencil cách trái 24, cách đỉnh bảng 96, cao 62, rộng 84,75; Pencil và Ink cách nhau 8; `editor_slider_size` cao 48, cách hàng cọ thứ hai 16; nút đóng 48, cách mép phải bảng 12. Vẽ cửa sổ ra `Bitmap`: điểm cách mép trái ô 6 dp, giữa chiều cao: ô Ink (đang chọn) màu `primaryContainer`, ô Pencil màu `surfaceContainer` của theme |
| Vùng chạm | Compose UI test `NATIVE` | `EditorSheetsTest.touchTargets_atLeast48dp`: `editor_sheet_close`, `editor_pressure`, 8 `editor_brush_<cọ>`, 3 `editor_slider_*`: rộng và cao ít nhất 48 dp; các ô cọ không chồng nhau |
| Chữ không bị cắt | Compose UI test `NATIVE` | `EditorSheetsTest.labels_notCut` và `labels_notCut_vi` (`vi-w411dp-h891dp-xxhdpi`): "Calligraphy" và chữ của `editor_pressure` qua `GetTextLayoutResult`: một dòng, không `isLineEllipsized`, `getLineRight(0)` không vượt bề rộng node. Chữ trong ô cọ không đặt `textAlign` (cột đã căn giữa): với `TextAlign.Center`, `getLineRight` tính trong bề rộng ràng buộc của ô (đo khi chạy thử: 216 so với node 178 dù chữ vừa) |
| KB-2, tiêu chí 1: ô cỡ ở cột phải theo công cụ | Compose UI test | `EditorSheetsTest.optionsColumn_sizeFollowsTool`: `brush.sizePx = 40`: `editor_size` có "40"; `tool = ERASER`: "24" |
| Giao diện bảng cọ | Screenshot test, khung `en-w411dp-h891dp-xxhdpi` | `EditorScreenScreenshotTest.toolBrush_light`, `toolBrush_dark`: `captureRoboImage("src/test/screenshots/EditorScreen_tool-brush_light.png")` và `captureRoboImage("src/test/screenshots/EditorScreen_tool-brush_dark.png")`; dải 28 dp thanh trạng thái như `drawingNoAd_*`; `sheet = BRUSH`, `brush = BrushSettings(kind = INK)` (8 px, 100%, 30%), lực bật |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreenScreenshotTest.toolBrush_small`: `captureRoboImage("src/test/screenshots/EditorScreen_tool-brush_small.png")`, bảng "Brush" mở, cả bảng dưới thanh tiêu đề, nút đóng thấy |
| Màn gập mở ra | Không có test | Thiết kế chỉ có ảnh `_unfolded` cho trạng thái `drawing`, thuộc T-041 |
| Đúng thiết kế | Screenshot test cùng tên với từng ảnh thiết kế, `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế | Hai ảnh `tool-brush` ở trên. Chỗ biết trước sẽ lệch (khi chạy thử: 6,9% sáng, 10,1% tối), ghi vào mô tả PR: ảnh thiết kế có dải quảng cáo và hình trên canvas, test dùng `readyState` như `drawingNoAd`; phần đã chọn của thanh trượt trên thiết kế không theo giá trị (cả ba thanh 110 dp); ô cọ đang chọn cùng cỡ ô khác; hàng công tắc cao 48; góc trên của bảng trên ảnh thiết kế bo tròn nhưng `context/` không có số (câu hỏi 4) |
| Ảnh thiết kế của ticket khác (T-018): `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark` | Screenshot test | Đã có, plan không đổi |
| Ảnh thiết kế của ticket khác (T-023): `EditorScreen_brush-locked_light`, `EditorScreen_brush-locked_dark` | Screenshot test | T-023 vẽ |
| Ảnh thiết kế của ticket khác (T-060): `EditorScreen_tool-eraser_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_color-picker_light`, `EditorScreen_color-picker_dark` | Screenshot test | T-060 vẽ |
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
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `EditorSheetsTest.texts_matchDesignTable`: "Brush", 8 tên cọ theo thứ tự, "Size", "8 px", "Opacity", "100%", "Stabilizer", "30%", "Pressure from stylus" (bảng chữ `tool-brush` của `design/README.md`) |
| Bản tiếng Việt không ngược nghĩa | Compose UI test, `@Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")` | `EditorSheetsTest.vi_sliderWordsKeepTheirDirection`: "Opacity" là "Độ đậm" (100% là đặc nhất) và không chứa "trong suốt"; "Stabilizer" là "Chống rung" (100% là mượt nhất); "Size" là "Cỡ"; tiêu đề "Cọ" |
| Bảng mở được trên máy ảo | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-022-bang-co.txt`) | Mở app như `T-011-tao-du-an.txt` tới `wait id=editor_canvas`; `tap desc="Brush"`; `wait id=editor_sheet 10`; `expect text="Pressure from stylus"`; `count idp=editor_brush_ 8`; ba `expect id=editor_slider_*`; `tap text="Ink"`; `shot brush`; `back`; `expect_no id=editor_sheet`; `tap desc="Eraser"` hai lần; `expect_no id=editor_sheet`; `shot eraser`. Thẻ của công cụ dựng trong code (`EditorTestTags.tool`), `device-scenario.py check` không thấy chúng trong mã nguồn, nên kịch bản dùng mô tả "Brush", "Eraser". `scripts/device-scenario.py check` qua khi chạy thử. Tệp thứ sáu của thư mục: ngân sách `DEVICE_SCENARIOS_BUDGET` nâng lên 1600 cùng PR (mục 3.2); không nâng thì tệp chạy cuối có thể bị `bỏ qua (hết thời gian)` |
| KB-2, tiêu chí 4 trên bút thật | Kiểm tra thủ công (máy thật: khác, cần bút cảm ứng lực thật; test gửi sự kiện kiểu bút giả lập, không đo được bút thật báo lực ra sao và độ dày nét thấy bằng mắt) | Bản staging, máy có bút: chọn Ink, bật "Pressure from stylus", vẽ nhấn nhẹ rồi mạnh: nét mỏng rồi dày; tắt: nét đều; vẽ bằng ngón khi bật: nét đều. Đóng hẳn app, mở lại: công tắc của Ink giữ giá trị, cọ khác theo Cài đặt. Tì lòng bàn tay khi vẽ bằng bút, ghi lại điều thấy (câu hỏi 5) |
| KB-2, tiêu chí 2, 6, 7 bằng mắt trên máy | Kiểm tra thủ công (máy thật: FPS, khung hình) | Dự án 1080p: vẽ nét dài bằng từng cọ ở cỡ 100; Airbrush và Soft không giật; tẩy theo kịp ngón; kéo "Stabilizer" lên 100% và vẽ vòng tròn nhanh: nét mượt, kết thúc dưới ngón; xem riêng đuôi nét ở 100%: đoạn cuối nối thẳng từ điểm đã làm mượt tới điểm nhấc ngón có thể thấy như một vạch gãy, ghi lại nếu thấy |
| Nét mờ đang kéo trên Android 8 (API 26, 27) | Kiểm tra thủ công (máy thật: khác, canvas tăng tốc phần cứng của Android 8.0 và 8.1 có thể bỏ `MaskFilter` khi vẽ path; Robolectric vẽ trên `Bitmap` nên không thấy) | Máy hay emulator API 26 hoặc 27, bản staging: kéo một nét Airbrush cỡ 60, một nét Soft cỡ 60. Trong lúc kéo mép nét phải mờ như sau khi nhấc ngón; nét không đổi hình lúc nhấc ngón. Lệch thì ghi phản hồi (câu hỏi 7) |
| Ảnh chuẩn mới đúng ý | Kiểm tra thủ công (người: xem ảnh chuẩn và ảnh so sánh) | Mở 3 ảnh mới và 2 ảnh `_compare.png` trong `design/review/`: bảng đúng chỗ, đúng chữ, không đè nút nào của thanh tiêu đề; ảnh `_small` thấy cả bảng và nút đóng |

Đường tới `commitStep`: chỉ `EditorViewModel.commitStroke` (từ `onStroke`, gồm cả nét chờ sau hoàn tác) và `StrokeStep.redo`. Đường tới thông số nét: chỉ `Ready.strokeSpec()` (nét đang kéo và nét xong của `EditorCanvas`). Đường tới giá trị lực bút hiển thị: chỉ `uiState` (kết hợp ba nguồn). Các test trên đi qua từng đường.

Ghi ảnh chuẩn: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có 3 ảnh mới; ảnh có sẵn nào đổi thì `git checkout -- <ảnh>` và xem mục 7. Rồi `scripts/design-compare.sh editor`.

**Ngoại lệ viết test trước:** chuỗi và 8 biểu tượng (tài nguyên); tệp kịch bản emulator (chạy ở `device-session` cuối phiên, không "thất bại trước" được); ảnh `_compare.png` và `summary.md` do `design-compare.sh` sinh; ba ảnh chuẩn (ghi sau khi có giao diện). Phần nối `EditorRoute` với ViewModel được `EditorRouteTest` kiểm nên không là ngoại lệ.

### 4.1. Chạy thử

- **Đã chạy thử:** toàn bộ plan, không phải test tạm: code main ở mục 3.1, 52 test mới và các test sửa ở mục 3.2, 3 ảnh chuẩn, kịch bản emulator, ảnh so sánh. Ngày 2026-12-08, trên máy dev macOS, worktree riêng tạo từ `origin/main` a2abd95 (`git worktree add ../draw-animation-t022trial origin/main`). Bản chạy thử có ở nhánh tham chiếu `trial/T-022-co-tay` trên origin (không PR, không merge; mục 3.1).
- **Lệnh:** `source ~/.local/share/draw-animation/env.sh` rồi `scripts/check.sh`; trước đó `./gradlew :feature:editor:ktlintFormat`, `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, `scripts/design-compare.sh editor`, `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-022-bang-co.txt`.
- **Kết quả:** `== Cổng chất lượng: QUA`, "Test JVM: 3681 test, 0 lỗi. Ảnh screenshot: 185" (3629 test có sẵn cộng 52 test mới; `feature/editor`: 240 test, 0 lỗi), `BUILD SUCCESSFUL`; lần chạy trước vòng sửa theo rà soát: 3678 test (49 mới), cũng qua. `git status --short -- '*/src/test/screenshots/*'` chỉ có 3 ảnh mới; bảy ảnh có sẵn không đổi. `device-scenario.py check` qua. Ngân sách kịch bản 1600 (mục 3.2) chạy thử trên nhánh chồng `trial/T-060-tren-T-061` 660dbc7 (2026-12-09): `python3 scripts/device-scenario.py check app/src/deviceScenarios/*.txt` qua, `scripts/tests/run.sh` qua (1627 test), `scripts/check.sh` qua (mục 6). Ảnh `EditorScreen_tool-brush_light.png` đã mở xem cạnh ảnh thiết kế: bảng, lưới cọ, ba thanh, công tắc đúng chỗ và đúng chữ; khác thiết kế ở những điểm của câu hỏi 4 và dải quảng cáo. `design-compare.sh`: 6,9% (sáng), 10,1% (tối).
- **Sửa trong lúc chạy thử (đã đưa vào plan):** (1) `everyBrush_drawsItsOwnShape`: đối chứng "8 ảnh khác nhau" đỏ vì Pencil và Ink giống nhau khi lực 1; đổi đối chứng sang nét có lực nhẹ ở giữa. (2) `stroke_usesChosenBrushSizeOpacity`: màu đọc lại ở alpha 128 là `#2E6EE1`, không phải `#2F6FE0` (alpha nhân sẵn); so mỗi kênh trong 2. (3) `labels_notCut`: với `TextAlign.Center` trong ô cọ, `getLineRight` của "Calligraphy" là 216 điểm ảnh trong khi node rộng 178 dù chữ vừa (đoạn văn dựng theo bề rộng ô); bỏ `textAlign` (cột đã căn giữa), test giữ nguyên câu. (4) `optionsColumn_sizeFollowsTool`: chữ của ô cỡ nằm ở cây đã gộp, không dùng `useUnmergedTree`. (5) Kịch bản emulator: `device-scenario.py check` không thấy thẻ dựng trong code (`editor_tool_brush`, `editor_brush_ink`), nên dùng `desc="Brush"`, `desc="Eraser"`, `text="Ink"`; bỏ bước chờ "Coming soon" vì thông báo tự ẩn (`CLAUDE.md`, bước 10).
- **Khung rỗng (test viết trước đỏ đúng lý do):** dựng khung rỗng như đầu mục 4 (năm tệp `StrokeRasterizer.kt`, `FrameContent.kt`, `CanvasGestures.kt`, `StrokeStep.kt`, `EditorCanvas.kt` trả về `origin/main`; `Brushes.kt`, `strokeSpec()`, hàm mới của ViewModel, kho lực bút, `EditorSheetHost`, ô cỡ, chạm lại công cụ thành rỗng), chạy `./gradlew :feature:editor:testDebugUnitTest --rerun` (trước vòng sửa theo rà soát, khi có 49 test mới): 237 test, 42 đỏ. Đỏ 41 trong 49 test mới, mỗi test ở câu khẳng định của tiêu chí: `BrushesTest` 9 (`everyBrush_drawsItsOwnShape` "marker center 255"; `reach_coversBlurAndCorners` 12 thay cho 24; `bounds_addsPatchMargin` `Rect(86, 86, 114, 114)`; `softStroke_nothingOutsideBounds` ở đối chứng; `pressure_changesWidthOnlyWhenOn` (50, 110) là 255; `pointerPressure_onlyStylus` 0,3 thay cho 1; `stabilizer_reducesTurning` góc bằng nhau; `stabilizer_changesDrawnStroke` (100, 85) là 255 ở 100%; `defaultStroke_straightLine_samePixelsAsPencilBefore` ở đối chứng nét gãy), `EraserTest` 4 (ô dưới tẩy là `ff000000`: tẩy vẽ màu đen; ô trống có bước), `EditorToolsTest` 10 (bảng không mở, cọ không đổi, `pressureOn` không theo Cài đặt, không ghi lực bút, tẩy không vẽ; `strokeOfOtherTool_dropped` đỏ "an eraser stroke with the brush chosen" khi `commitStroke` là của `origin/main`), `EditorSheetsTest` 11 (không có node `editor_sheet`, `editor_brush_*`, `editor_slider_*`; `toolAgain == []`; ô cỡ không có "40"), `EditorRouteTest` 5 ("the sheet opened"), `EditorCanvasGestureTest.eraser_dragErasesUnderFinger_twoFingersNothing` (dưới ngón vẫn mực), `DefaultEditorRepositoryTest` 2 (map rỗng; mặc định không theo Cài đặt). Cộng `EditorScreenTest.notBuiltControls_callComingSoon` viết lại (11 lần "Coming soon" thay cho 10). Qua trên khung rỗng, đúng dự kiến: `EditorRouteTest.toolAgain_notBuiltTool_showsComingSoon` (giữ hành vi cũ), `EditorSheetsTest.texts_matchDesignTable`, `vi_sliderWordsKeepTheirDirection` (tài nguyên, ngoại lệ viết test trước), ba test ảnh (ghi sau), `BrushesTest.everyBrush_undoRestores_redoRepeats` (khung rỗng vẽ mọi cọ như Pencil). Đối chứng của test cuối, chạy trên code thật với `reachPx()` đổi tạm thành `sizePx / 2`: đỏ "MARKER: undo gives the pixels before"; `softStroke_nothingOutsideBounds` cùng lần đỏ "pixels outside the bounds ... 7635". Sau mỗi lần đổi tạm, cây làm việc được trả về và so lại bằng `git diff` với bản đã qua `check.sh`: trùng.
- **Vòng sửa theo rà soát độc lập (2026-12-08):** ba test mới và hai test sửa chạy trên code đã có: chỉ `EditorSheetsTest.slider_labelReadOnce` đỏ ("expected null but was [Size]"), rồi sửa `EditorSlider` (bỏ `contentDescription`). Đối chứng, mỗi lần đổi tạm code thật rồi trả về: `pressureOf` coi mọi con trỏ là bút: `stylusPressure_kept_fingerPressureIsOne` đỏ "a finger always gives 1: [0.3, 0.3, 0.3]"; bỏ `if (!erasing)`: `eraserFirst_doesNotMarkFirstStroke_brushThenDoes` đỏ "the eraser marks nothing expected 0 but was 1"; bỏ `before?.join()`: `pressureToggledTwiceQuickly_writesInOrder` đỏ "the second write waits for the first expected 1 but was 2"; thay `ticket == pressureWrites` bằng điều kiện luôn đúng: cùng test đỏ "the newer switch wins while its write waits". `DefaultEditorRepositoryTest` đóng DataStore bằng `cancelAndJoin`: 10 test qua. Ảnh chuẩn không đổi (so từng tệp). `check.sh` chạy lại: kết quả ở trên.
- **Chưa kiểm được:** nét mờ đang kéo trên canvas tăng tốc phần cứng của API 26, 27 (câu hỏi 7); lực bút thật (test gửi sự kiện kiểu bút giả lập với lực cố định, không phải bút thật); điểm ảnh của `BlurMaskFilter` trên CI Linux với code thật (phiên bản 1 đo trên Linux bằng test tạm cùng khoảng số; mục 3.4). Phương án dự phòng ở mục 3.4 chưa thử.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Đã xét: điểm 7 không chạm (chỉ `:feature:editor`, một tệp kịch bản ở `app/src/deviceScenarios/` và con số ngân sách kịch bản mặc định ở ba file mà ADR-0032/L1 cho phép task thêm kịch bản nâng, như T-015, T-016; không sửa `:core:*`, build, workflow hay logic của script; `DeviceSettingsRepository.stylusPressure` và DataStore dùng chung chỉ được dùng qua giao diện có sẵn); điểm 9 không chạm (8 khóa DataStore mới, không khóa cũ nào đổi nghĩa, không chuyển dữ liệu); điểm 1 tới 6 không chạm (mục 3.3). Nếu người duyệt chọn đặt kho lực bút ở một module core (câu hỏi 3) thì chạm điểm 7.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module nhưng gần như mọi phần của nó: 3 file Kotlin mới và 12 file Kotlin sửa ở main, 2 tệp chuỗi, 8 biểu tượng, 4 file test mới, 6 file test sửa, 3 ảnh chuẩn; giao diện công khai `EditorRepository`, `EditorUiState.Ready`, `EditorScreen`, `BrushSpec`, `BrushKind` đều thêm thành phần |
| B. Độ rõ của yêu cầu | 2 | Spec `confirmed`, có thiết kế, ticket đã tách rõ. Còn điều ảnh hưởng cách làm mà spec không nói: hình dáng 8 cọ (câu hỏi 2), khóa riêng hay tệp DataStore riêng (câu hỏi 3), ô cỡ khi chọn tẩy theo ticket lệch thiết kế `tool-eraser` (câu hỏi 1) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test tự động; lực bút thật, độ mượt, tốc độ cọ mờ và nét mờ trên API 26, 27 cần máy thật; ảnh chuẩn cần người xem |
| D. Ảnh hưởng chéo | 2 | Không sửa ngoài module, nhưng sửa `EditorViewModel.kt`, `StrokeStep.kt`, `DefaultEditorRepository.kt` mà T-061 cùng phiên sửa trước, và `EditorScreen.kt`, `EditorWorkspace.kt`, `EditorCanvas.kt`, `StrokeRasterizer.kt`, `Fakes.kt` mà T-060, T-023 tới T-027 sẽ sửa; đọc giá trị "Stylus pressure" của feature Cài đặt |
| E. Độ mới của kỹ thuật | 2 | Lần đầu trong dự án: nhiều kiểu cọ, mép mờ `BlurMaskFilter`, tẩy bằng `PorterDuff.Mode.CLEAR` trong lớp riêng, làm mượt điểm, thanh trượt tự vẽ, bảng đáy nằm trong cây giao diện. Kỹ thuật phổ biến; toàn bộ đã chạy thử qua `check.sh` (mục 4.1) |
| **Tổng** | 9 | **Mức: Cao** |

Ticket chấm sơ bộ `low`, cỡ M. Plan ra Cao vì tổng 9 (A, B, D, E đều 2), nên cần duyệt chéo; nhóm một dev thì người duyệt ghi lý do ở mục 9 (`risk-scoring.md`, mục 3). Đã tách theo khuyến nghị "cân nhắc tách" (T-060); phần còn lại không tách thêm được mà không để một nửa mô hình cọ không có giao diện chọn.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không sửa file nào ngoài `:feature:editor`, trừ tệp kịch bản mới ở `app/src/deviceScenarios/` và con số ngân sách kịch bản mặc định (1300 thành 1600) ở `scripts/device-scenario.py`, `scripts/device-session.sh`, `docs/ops/test-sessions.md` (mục 3.2). Ba file này là file dùng chung của dự án mẫu; theo ADR-0032/L1 con số là giá trị chỉ app cần, mô tả PR ghi "giá trị chỉ app cần, không đề xuất về dự án mẫu" (`docs/ops/from-app.md`), không mở issue `from-app`. `timeout-minutes: 50` của `device-session.yml` không đổi (trần 1680 ≥ 1600). Dùng mà không sửa: `DeviceSettingsRepository.stylusPressure` (`:core:data`), `DataStore<Preferences>` dùng chung, `Spacing`, `AppTheme`. Thêm 8 khóa `editor_brush_pressure_*` vào tệp `app_preferences`; tiền tố `editor_` chưa module nào dùng cho khóa DataStore.
- **T-061 (chạy trước trong cùng phiên):** sửa `EditorViewModel.kt` (phần lưu, quay lại, `commitStroke`), `CellPatch.kt` (`lost`, `copyForUndo`, bắt `OutOfMemoryError`), `StrokeStep.kt` (`capture(..., copyArea)`), `FrameContent.kt` (tham số cuối `copyArea`, `LayerCell.stored`), `EditorRepository.kt` và `DefaultEditorRepository.kt` (`encode` ném `IOException`; tham số `compressPng` và constructor phụ `@Inject`), `Fakes.kt`, `DefaultEditorRepositoryTest.kt`. Đã chạy thử chồng code thử của T-022 và T-060 lên code thử của T-061 (nhánh tham khảo `trial/T-060-tren-T-061`, 2026-12-09): lần đầu (ce8df3d, trên code thử đầu của T-061) 4 file xung đột, giải được; rồi gộp bản T-061 mới nhất `origin/trial/T-061-thieu-bo-nho` 3dd1187 (merge 7fd3a1e, không xung đột) và thay đổi ngân sách kịch bản của mục 3.2 (660dbc7, đầu nhánh hiện nay): `check.sh` qua, 3741 test, 0 lỗi, 189 ảnh (`feature/editor` 300 test), không test nào đỏ vì thứ tự; `scripts/tests/run.sh` qua (1627 test); `device-scenario.py check app/src/deviceScenarios/*.txt` qua. Phiên áp theo ý, không áp `diff` máy móc; các điểm phải giữ:
  - `DefaultEditorRepository`: constructor chính `(store, projects, thumbnails, settings, logger, dataStore: DataStore<Preferences>, compressPng)`, `dataStore` đặt trước `compressPng`; constructor phụ `@Inject` của T-061 nhận thêm `dataStore` và gọi constructor chính với `PNG_COMPRESS`. Khi đã có T-061: `@Inject` chỉ ở constructor phụ; khối "Mã đã chạy thử" ở mục 3.1 (viết trước T-061) gắn `@Inject` ở constructor chính, không chép điều đó. `companion` giữ cả `PNG_COMPRESS` của T-061 lẫn `MAX_RETRY_*`, `pressureKey`, `retryDelayMillis`; import cả `java.io.OutputStream` và `java.util.Locale`.
  - `DefaultEditorRepositoryTest`: ngoài `newRepository()`, test `pngNotMade_throwsIOException_neverPartBytes` của T-061 (gọi constructor có lambda nén) cũng phải nhận một DataStore: tạo DataStore riêng trong `TemporaryFolder`, truyền trước lambda; chỉ đổi phần dựng (mục 3.5).
  - `commitStroke`: giữ nhánh của T-061 (bước có `before.lost` thì `history.clear()` và log warn, không `history.push`), chỉ thêm đoạn chọn `erasing`, kiểm `stroke.brush.erase`, log "Erase", `markFirstStrokeOnce` chỉ cho cọ. Nét tẩy đi qua `commitStep` nên nhánh này lo luôn.
  - `StrokeStep.kt`: plan này chỉ đổi dòng `val reach` của `Stroke.bounds`; tự gộp sạch với `capture(..., copyArea)` của T-061. Nét tẩy trên ô trống bị `commit` từ chối trước khi ghi gì, nên không gặp trường hợp "nét đầu trên ô trống" của T-061.
  - `FrameContent.kt`: plan này không thêm tham số constructor; import `Rect` của T-061 và `RectF` cùng tồn tại; `copyArea` vẫn là tham số cuối.
  - `Fakes.kt`: gộp chú thích của `FakeEditorRepository` (`patchPackFails`, `areaCopyFails` của T-061 và phần lực bút), giữ import `CellPatch` mà `sampleFrameContent(copyArea = ...)` cần.
  - `EditorViewModel.kt` ngoài `commitStroke`: plan này không chạm phần lưu (`requestSave`, `saveRound`, `onSaveOutcome`, `onBackClick`, `onExportClick`, `showFrame`, `updateSaveStatus`, `unpackedFrames`) và `CellPatch.restore` mà T-061 sửa. Các vòng sửa sau của T-061 (tới 3dd1187) chỉ đổi những hàm vừa kể; lần gộp 3dd1187 vào nhánh chồng không có xung đột và giữ cả hai hành vi.
- **T-060 (bảng "Eraser", bảng "Color", hút màu; plan viết sau trên code này). Điểm nối:**
  - `EditorSheet` (`EditorToolSettings.kt`): thêm `ERASER`, `COLOR`, `MORE`. `EditorSheetHost` (`EditorSheets.kt`) là một `when` theo `state.sheet`: thêm nhánh cho từng bảng, dùng lại `SheetFrame` (tay nắm, tiêu đề, nút đóng `editor_sheet_close`, thân cuộn), `EditorSlider`, `SwitchRow` (T-060 thêm tham số dòng phụ cho "Off erases only the selected layer."). Menu "thêm" không phải bảng đáy: cần chỗ đặt riêng (thẻ 296 dp cạnh thanh công cụ) và lớp chặn chạm ngoài thẻ; `EditorSheetHost` hiện đặt bảng ở `BottomCenter` của vùng dưới thanh tiêu đề.
  - `EditorSheetActions`: thêm callback của bảng tẩy, bảng màu, menu; mọi callback có mặc định rỗng nên test có sẵn không đổi.
  - `EraserSettings(sizePx = 24)`: thêm `softnessPercent`, `allLayers`; nhánh `ERASER` của `Ready.strokeSpec()` dùng các trường đó. `BrushSpec` thêm `softnessPercent`; `BrushSpec.profile()` (tẩy hiện luôn là `EraserProfile`) và `reachPx()` tính thêm mép mềm của tẩy; `StrokeRasterizer` dựng `paint` từ hồ sơ, nên tẩy mềm chỉ cần `blurFraction` khác 0.
  - Màu: nhánh `BRUSH` của `strokeSpec()` lấy `EditorBrushDefaults.pencil(project.background).argb`; T-060 thêm `argb: Int?` vào `BrushSettings` và lấy nó khi khác `null`. "Opacity" của bảng "Color" dùng `onOpacityChange` có sẵn.
  - `EditorViewModel.onToolAgain`: nhánh `else` gửi `ComingSoon`; T-060 thêm `ERASER -> setSheet(ERASER)`. Khi đó phải viết lại `EditorToolsTest.toolAgain_opensBrushSheet_otherToolsComingSoon` (hiện khẳng định tẩy gửi `ComingSoon`) và kịch bản `T-022-bang-co.txt` (hiện khẳng định chạm lại tẩy không mở bảng): T-060 ghi hai chỗ này ở mục 3.5 của nó.
  - Cột phải (`EditorWorkspace.OptionsColumn`): ô màu, ô cỡ, ô độ mờ đang gọi `onComingSoon`; nút "thêm" của `Toolbar` cũng vậy. T-060 đổi chúng và viết lại `EditorScreenTest.notBuiltControls_callComingSoon`: bỏ `MORE`, `COLOR`, `SIZE`, `OPACITY` khỏi danh sách `notBuilt`. T-060 đổi chữ ký `SwitchRow` (`heightIn(min = 48)`, tham số `supporting`), không đổi bảng "Brush"; kịch bản `T-022-bang-co.txt` cũng nằm trong mục 3.2 của T-060: T-060 sửa phần bảng "Eraser", nối các bước bảng "Color" và hút màu vào cuối tệp (không tạo tệp kịch bản riêng) và nâng `timeout:` lên 220, vừa đúng ngân sách 1600 mà plan này đặt.
  - "Erase on all layers": `FrameContent.draw` vẽ nét tẩy đang kéo trong lớp riêng chỉ cho layer đang chọn (`drawErasing`); T-060 thêm tập layer bị tẩy. `commitStroke` gọi `commitStep` cho tẩy; T-060 thêm nhánh nhiều layer (một bước hoàn tác cho nhiều ô).
  - Thông báo khi bảng mở hiện ở đỉnh vùng dưới thanh tiêu đề (`EditorScreen`); `BackHandler` đóng bảng đã chung cho mọi `EditorSheet`.
  - Biểu tượng `colorize` (dòng "Eyedropper") T-060 thêm; `pathData` đã tải cùng lúc với bảy biểu tượng ở mục 3.1.
  - Hút màu: chưa có gì dựng sẵn. Hai chỗ T-060 nối vào: (a) chế độ một ngón lấy màu trong `detectCanvasGestures` (`drawing/CanvasGestures.kt`): hiện một ngón chỉ sinh nét khi `drawEnabled`; hút màu cần một nhánh báo điểm nhấc ngón thay cho nét, hai ngón vẫn dời canvas; (b) một hàm của `FrameContent` đọc màu đã gộp tại một điểm (nền cộng các layer đang hiện, không có nét đang kéo), vẽ khung vào một ảnh 1 × 1 qua `canvas.translate(-x, -y)` rồi `FrameContent.draw` (phiên bản 1 đã chạy thử cách này).
  - Lệch thiết kế mà T-060 mang theo: ảnh `tool-eraser` (`design/context/EditorScreen_tool-eraser_light.md`, ô cỡ của cột phải; bảng chữ của `design/README.md`, dòng `ToolOptions | 8`) vẽ ô cỡ là "8" khi chọn tẩy, còn plan này hiện cỡ tẩy "24" (câu hỏi 1). Ảnh chuẩn `tool-eraser` của T-060 sẽ lệch ảnh thiết kế ở ô đó nếu người duyệt giữ đề xuất.
- Task khác có thể xung đột:
  - T-023 (gói cọ nâng cao, phụ thuộc ticket này): thêm 4 cọ vào `BrushKind` và `profile()`, thẻ mời vào `BrushSheetBody`. Lưới cọ viết theo `BrushKind.entries.chunked(4)`; T-023 lọc nhóm "nâng cao" riêng. Khóa lực bút theo tên cọ nên cọ mới tự có khóa. Câu trả lời câu hỏi 6 của spec (hết hạn thì lần mở sau về "Pencil") cần `savedBrush()` kiểm cọ đọc từ `SavedStateHandle`: T-023 làm.
  - T-024 (tô), T-025 (vùng chọn, hình, chữ): bảng của chúng thêm giá trị vào `EditorSheet` và dùng `SheetFrame`, `EditorSlider`, `SwitchRow`; `onToolAgain` của các công cụ đó hôm nay gửi `ComingSoon`.
  - T-027 (layer): thay `activeLayerId`; nét tẩy đang kéo và `commitStroke` đã theo `activeLayerId`.
  - T-029 (onion skin) vẽ thêm trong `FrameContent.draw`: lớp onion phải nằm ngoài lớp riêng của nét tẩy đang kéo.
  - T-041 (màn gập): bảng neo ở đáy và rộng cả màn; trên màn gập mở ra có thể cần bề rộng tối đa, T-041 quyết.
- Đề xuất thứ tự chạy: sau T-021 (đã merge) và T-061 (cùng phiên, trước); trước T-060, T-023, T-026. Không chạy cùng phiên với T-024, T-025, T-027 trước ticket này, vì cùng sửa `EditorViewModel.kt`, `EditorScreen.kt`, `Fakes.kt`.

## 7. Điều kiện dừng riêng

- Một trong bảy ảnh chuẩn có sẵn của `feature/editor` lệch thì dừng, không ghi lại: nét Pencil mặc định và bố cục màn vẽ khi không có bảng không được đổi vì ticket này.
- Một test so điểm ảnh có sẵn của T-019, T-020, T-021 (`FrameContentTest`, `StrokeStepTest`, `EditorUndoTest`, `EditorAutosaveTest`, `DefaultEditorRepositoryTest`, `EditorCanvasGestureTest`, `EditorRouteTest`) đỏ vì nhánh vẽ một `Path` của `StrokeRasterizer` đổi thì dừng.
- Phải sửa một module `:core:*` (thêm khóa vào `DeviceSettingsRepository`, thêm thành phần vào `:core:designsystem`) để một tiêu chí đạt thì dừng: đó là điểm chặn 7 mà plan chưa nêu.
- Phải thêm đường thứ hai ghi vào ô ngoài `commitStep` và các bước của lịch sử, hay đổi hành vi tự lưu (`requestSave`, `saveRound`, `takeEdited`) thì dừng.
- Phải dựng bảng "Eraser", bảng "Color", menu "thêm" hay hút màu để một test qua thì dừng: đó là T-060.
- Thay đổi của T-061 ở `commitStroke`, `commitStep` hay `Stroke.bounds` không gộp được với mục 3.1 mà giữ cả hai hành vi (mục 6) thì dừng.

## 8. Câu hỏi cho người duyệt

**Cần người quyết:**

1. **Ô cỡ ở cột phải khi chọn tẩy: "24" hay "8"?** Ticket (đã sửa) ghi ô cỡ hiện cỡ của công cụ đang chọn, nên khi chọn tẩy ô hiện 24. Thiết kế `tool-eraser` (`design/context/EditorScreen_tool-eraser_light.md`, ô cỡ của cột phải; bảng chữ `ToolOptions | 8` của `design/README.md`) vẫn vẽ "8" khi chọn tẩy. Đề xuất của AI: 24, theo ticket, vì người dùng thấy đúng cỡ sẽ tẩy. Phương án khác: ô cỡ luôn hiện cỡ cọ như thiết kế. Giữ đề xuất thì ảnh chuẩn `tool-eraser` của T-060 lệch ảnh thiết kế ở ô đó (mục 6).
2. **Hình dáng 8 cọ.** Spec và thiết kế chỉ có tên và biểu tượng. Đề xuất của AI: bảng hồ sơ ở mục 3.1 (đã chạy thử, số đo ở cột cuối). Anh muốn cọ nào khác đi thì ghi ở mục 9; chỉnh số trong `profile()` sau này không đổi cấu trúc.
3. **"DataStore riêng của module editor" là khóa riêng trong tệp dùng chung, hay một tệp DataStore riêng?** Đề xuất của AI: khóa `editor_brush_pressure_<cọ>` do module editor khai báo, trong DataStore dùng chung `app_preferences`, như `:feature:onboarding` đang làm; xử lý tệp hỏng có sẵn một chỗ ở `:core:data`. Phương án khác: tệp riêng `editor_preferences` do module editor tự tạo (cần một `@Qualifier` Hilt mới và tự xử lý tệp hỏng). Cả hai đều không chạm module core.
4. **Bốn chỗ plan lệch thiết kế có chủ ý.** (a) Ô cọ đang chọn cùng cỡ ô khác (thiết kế vẽ 88 × 66, làm hàng xô lệch); (b) hàng công tắc cao 48 dp cho đủ vùng chạm của KB-1 (thiết kế 32), nên bảng cao 508 thay cho 496; (c) phần đã chọn của thanh trượt theo giá trị thật (thiết kế vẽ cả ba thanh 110 dp); (d) ảnh thiết kế bo góc trên của bảng nhưng `context/` không ghi bán kính nào, plan để góc vuông vì không đoán số từ ảnh. Đề xuất của AI: giữ như plan, ghi vào mô tả PR; anh muốn bo góc thì cho số (ví dụ 28 dp như bảng đáy của Material 3).
5. **Bỏ qua lòng bàn tay khi vẽ bằng bút.** Plan T-019 ghi "T-022 xử lý", nhưng KB-2 không có tiêu chí nào, và sự kiện bút giả lập của test không cho biết máy thật báo lòng bàn tay ra sao. Đề xuất của AI: không làm trong ticket này; bước kiểm trên máy thật ghi lại điều thấy; máy không tự lọc thì mở ticket riêng kèm yêu cầu vào spec.
6. **Mép mờ bằng `BlurMaskFilter` có thể cho điểm ảnh khác nhau giữa macOS và Linux.** Lần chạy thử của phiên bản 1 (Linux, test tạm) và phiên bản 2 (macOS, code thật) đều qua với cùng khoảng số. Đề xuất của AI: test của cọ mờ so khoảng alpha; ba ảnh chuẩn mới không có nét mờ; gặp lệch thì chuyển phương án dự phòng ở mục 3.4.
7. **Nét mờ đang kéo trên Android 8.0, 8.1 (API 26, 27; `minSdk` 26).** Nét đang kéo vẽ trên canvas tăng tốc phần cứng; theo tài liệu Android, `Paint.setMaskFilter` không được hỗ trợ đầy đủ ở đó trước API 28, nên Airbrush và Soft có thể hiện mép cứng lúc kéo rồi đổi hình khi nhấc ngón (nét đã vẽ vào ô luôn đúng, vì ô là `Bitmap`). Đề xuất của AI: giữ cách vẽ của plan, thêm bước kiểm thủ công trên API 26, 27 (mục 4); lệch thì sửa trong ticket nối tiếp: nét đang kéo của cọ mờ vẽ vào một `Bitmap` phụ cỡ vùng nét. Phương án khác: làm `Bitmap` phụ ngay trong ticket này cho mọi phiên bản.
8. **Ngân sách thời gian kịch bản emulator của đợt 20261208-02.** Năm tệp có sẵn dùng hết 1300 giây; T-022 thêm tệp thứ sáu, T-060 trước đây thêm tệp thứ bảy: tổng 1820, vượt trần 1680 của ADR-0032/L1 (`timeout-minutes: 50`). Đã chọn (theo rà soát trước phiên): plan này nâng ngân sách mặc định lên 1600 ở ba file (mục 3.2), T-060 không tạo tệp riêng mà nối bước vào `T-022-bang-co.txt` (chung một lần vào qua onboarding) và nâng `timeout:` của tệp lên 220; tổng 5 × 260 + 300 = 1600, đúng ngân sách, dưới trần. Đã chạy thử trên nhánh chồng (mục 6): `device-scenario.py check` và `scripts/tests/run.sh` qua. Phương án khác: (a) hạ `timeout:` của các tệp có sẵn (180 xuống khoảng 150) để giữ bảy tệp: đụng tệp của task khác, và tệp T-011 đã chạy 101 giây, xấu nhất khoảng 150 giây (plan T-020), nên dễ hết giờ thật; (b) giữ bảy tệp, chấp nhận tệp chạy cuối bị `bỏ qua (hết thời gian)` khi các tệp trước dùng đủ `timeout`: mất kiểm tra của tệp đó mà báo cáo phiên chỉ ghi "bỏ qua"; (c) nâng `timeout-minutes` của workflow để nâng trần: sửa `.github/`, cần plan rủi ro cao duyệt chéo. Đề xuất của AI: giữ lựa chọn đã chạy thử.

**Lựa chọn của AI, để biết, không cần trả lời:**

- Cọ, cỡ, độ đậm, chống rung không lưu vào dự án hay DataStore (spec mục 6 chỉ liệt kê lực bút): giữ khi xoay máy và khi hệ thống dừng app, về mặc định ở lần mở dự án sau.
- Một cỡ chung cho 8 cọ, tẩy có cỡ riêng (24, chưa chỉnh được tới T-060). Cỡ tính bằng điểm ảnh của canvas như T-019; giới hạn 1 tới 100, độ đậm 1 tới 100%.
- "Stabilizer" mặc định 30% như thiết kế; nét thẳng không đổi, nét rung mượt hơn T-019 một chút. Test có sẵn dựng `Stroke` với `BrushSpec` mặc định (chống rung 0) nên không đổi.
- Lực bút chỉ áp cho con trỏ kiểu bút; ngón tay và chuột luôn cho nét đều.
- Tẩy làm trong suốt, không tô màu nền; không tính là "nét vẽ đầu tiên"; không tạo ảnh cho ô trống.
- Bảng không có lớp mờ che canvas; khi bảng mở vẫn vẽ được ở phần canvas còn thấy; chạm trên bảng không vẽ. Back đóng bảng trước khi rời màn. Thông báo hiện ở đỉnh vùng dưới thanh tiêu đề khi bảng mở.
- Ghi lực bút lỗi thì báo "Couldn't save this setting." (chuỗi mới, không có trên thiết kế) và giữ giá trị trong lần mở này.
- Tên 8 cọ giữ tiếng Anh ở mọi ngôn ngữ (`translatable="false"`); bản tiếng Việt của chuỗi khác do AI đề xuất (mục 3.1).
- Không thêm sự kiện phân tích, cờ hay khóa Remote Config. Kéo thanh trượt không ghi log.
- Chạm lại công cụ cọ khi bảng "Brush" đang mở không đóng bảng (bảng vẫn mở); đóng bằng nút đóng, Back hay chọn công cụ khác.
- Khi bật tắt lực bút, công tắc có thể nháy một khung hình: lần ghi xong thì giá trị trong phiên bị bỏ trước khi luồng DataStore phát giá trị mới, nên `uiState` thoáng đọc giá trị đã lưu trước đó. Chỉ thấy được khi DataStore chậm; không sửa trong ticket này.
- Câu hỏi 1 của bản trước ("chọn cọ hay tẩy ở cột phải") đã quyết: ticket sửa thành chọn ở thanh công cụ như thiết kế; ô cỡ theo công cụ. Câu 1 hiện tại là chỗ thiết kế `tool-eraser` lệch ticket.
- Câu hỏi của phiên bản 1: 1 (lối vào hút màu), 4 (ô cỡ và ô độ mờ mở gì), 5 (màu của thiết kế `color-picker`) nay thuộc T-060; 6 (`CellPatch` thiếu bộ nhớ, hoàn tác nét đầu trên ô trống) thuộc T-061; 10 (tách ticket) đã quyết: tách; 11 (`pathData`) đã có ở mục 3.1; 3, 7, 8, 9, 12 còn đúng và là câu 2, 4, 5, 6, 7 ở trên; 2 là câu 3.

Rà soát độc lập của phiên bản 1 (2026-12-08): 1 chặn, 9 nên sửa, 7 ghi chú; đã sửa trong phiên bản 1 tám điểm nên sửa và bốn ghi chú. Các điểm còn đúng với phạm vi mới được giữ trong phiên bản 2: điểm đo của test chống rung (nay đã chạy thử), thứ tự `pressureOn` và test hai lần bật tắt, công thức `reachPx()` một chỗ, test `ComingSoon` và `SettingNotSaved` trên màn thật, nhánh vẽ một `Path` cho nét mặc định. Các điểm về "Erase on all layers", menu "thêm", độ mềm của tẩy chuyển sang T-060.

Rà soát độc lập của phiên bản 2 (2026-12-08): 1 chặn, 6 nên sửa, 8 ghi chú. Đã sửa cả trong plan và trong bản chạy thử:
- Chặn: `DefaultEditorRepositoryTest` đóng DataStore bằng `cancelAndJoin` trong `runBlocking`, không chỉ `cancel()` (mục 3.5).
- Nên sửa 1: tiêu chí 11 có test thật `EditorToolsTest.eraserFirst_doesNotMarkFirstStroke_brushThenDoes`; đối chứng đã chạy.
- Nên sửa 2: ô cỡ khi chọn tẩy lệch thiết kế `tool-eraser`: thành câu hỏi 1, ghi ở mục 6.
- Nên sửa 3: test lực bút qua màn hình bằng sự kiện kiểu bút `EditorCanvasGestureTest.stylusPressure_kept_fingerPressureIsOne`; bỏ câu "test chỉ sinh con trỏ kiểu ngón".
- Nên sửa 4: `pressureToggledTwiceQuickly_writesInOrder` giữ riêng từng lần ghi, có câu ở giữa; hai đối chứng đã chạy.
- Nên sửa 5: mục 6 về T-061 giữ như cũ tới khi có plan T-061.
- Nên sửa 6: nhánh tham chiếu `trial/T-022-co-tay` ghi ở mục 3.1 và 4.1.
- Ghi chú đã làm: điều kiện chuyển của mục 3.4 viết lại; `brushSheet_pickInk_drawThenErase` kiểm log "Brush: INK"; `EditorSlider` bỏ `contentDescription` trùng nhãn, có test `slider_labelReadOnce` đỏ trước khi sửa, ảnh chuẩn không đổi; bước kiểm thủ công xem đuôi nét ở "Stabilizer" 100%; chạm lại cọ khi bảng mở không đóng bảng (lựa chọn của AI); hai điểm nối cho hút màu ở mục 6; số liệu `existing-tests.py` ở mục 3.5 chạy lại; ticket T-022 ghi `plan:`. Ghi chú về công tắc lực bút nháy một khung hình: ghi ở lựa chọn của AI, không sửa.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261208-02 ngày 2026-12-09, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261208-02: plan T-061, T-022, T-060 và danh sách RUN-20261208-02, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #84. Tôi vừa duyệt vừa duyệt chéo T-022 vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

### RUN-20261208-02, phiên bản plan 2

- **Kết quả:** đã merge (PR #88, commit merge a0a545d, 2026-12-09 09:25 UTC)
- **Nhánh, PR:** `claude/T-022-co-tay-chon-mau`, PR #88; commit test bf303ea, commit code e173aaa, commit ảnh so sánh thiết kế a0d9dbb
- **Đã làm:** đủ mục 3.1 trên đúng 45 file của mục 3.2: 8 cọ và hồ sơ nét (`Brushes.kt`, `StrokeRasterizer` có mép mờ), tẩy qua `commitStep` (tẩy trên ô trống không ghi gì), bảng "Brush" (`EditorSheets.kt`: lưới cọ, ba thanh trượt, công tắc lực bút), lực bút theo cọ trong DataStore dùng chung (`editor_brush_pressure_*`), cọ và bảng giữ qua `SavedStateHandle`, chuỗi `values` và `values-vi`, biểu tượng, kịch bản `app/src/deviceScenarios/T-022-bang-co.txt`, ngân sách kịch bản mặc định 1300 thành 1600 ở ba file dùng chung (ADR-0032/L1, mục 3.2), ba ảnh chuẩn mới. Áp lên code đã có T-061 theo đúng các điểm phải giữ ở mục 6: `@Inject` chỉ ở constructor phụ của `DefaultEditorRepository`, `dataStore` trước `compressPng`, companion giữ `PNG_COMPRESS`; `commitStroke` giữ nhánh `before.lost`; `StrokeStep` chỉ đổi dòng `reach`; `FrameContent` giữ `copyArea` là tham số cuối; phần lưu của ViewModel không bị chạm. 38 trên 45 file trùng từng byte với nhánh chạy thử `trial/T-022-co-tay`; 7 file còn lại chỉ khác ở phần T-061 và ngân sách kịch bản. Không có phần nào của T-060. Phiên con làm bước 3 đến 5 trong worktree riêng.
- **Test viết trước:** 52 test mới (BrushesTest 10, EraserTest 4, EditorToolsTest 11, EditorSheetsTest 14, EditorRouteTest 6, EditorCanvasGestureTest 2, DefaultEditorRepositoryTest 2, ảnh 3). Trên khung rỗng `:feature:editor` 263 test, 46 đỏ ở câu khẳng định (45 test mới và bản viết lại `EditorScreenTest.notBuiltControls_callComingSoon`, "expected 10 but was 11"). Qua ngay đúng như plan ghi: `toolAgain_notBuiltTool_showsComingSoon`, `texts_matchDesignTable`, `vi_sliderWordsKeepTheirDirection`, ba test ảnh, `everyBrush_undoRestores_redoRepeats`. Số test viết chặt thêm: 0. Test JVM mọi module trên khung rỗng: chỉ `:feature:editor` đỏ, đúng các test trên. Sáu đối chứng của plan sau commit code đều đỏ đúng câu plan ghi (`reachPx`, `pressureOf`, `if (!erasing)`, `before?.join()`, `ticket == pressureWrites`, nút MORE của mục 3.5).
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 4 ghi chú; không cần rà soát lại. Đột biến thêm của phiên rà soát: bỏ dòng chặn tẩy trên ô trống trong `FrameContent.commit` thì `EraserTest.erase_emptyCell_nothing` đỏ. Ghi chú để người xem: (1) `scripts/tests/run.sh` chạy 1625 test thay cho 1627 của lần chạy thử, vì phiên cloud chạy bằng root nên hai câu kiểm tự bỏ qua (`run.sh:100`, `run.sh:3788`), không do task; (2) ảnh ghép tối: nền canvas trên thiết kế màu kem, ảnh chuẩn trắng, lấy theo nền dự án, có từ trước; (3) `EditorViewModel.open()` đọc lại `sheet` từ `SavedStateHandle` mà không kiểm công cụ, hiện vô hại, T-060 thêm `EditorSheet.ERASER` thì để ý; (4) `BlurMaskFilter` tạo mỗi lần vẽ và lớp cỡ cả khung khi kéo tẩy: đúng plan, độ mượt kiểm tay trên máy thật.
- **Kết quả CI:** `scripts/check.sh` cục bộ qua trên a0d9dbb (3704 test, 0 lỗi, 185 ảnh; `:feature:editor` 263 test). `scripts/device-scenario.py check app/src/deviceScenarios/*.txt` qua. `design-compare.sh editor`: tool-brush sáng 6.9%, tối 10.1%, đúng số của plan; lệch là lệch có chủ ý đã duyệt ở câu hỏi 4. `pr-check` xanh ở vòng đầu (lần chạy 48267062211). `main-guard` của commit merge: ghi ở Dòng thời gian của báo cáo phiên.
- **Lệch so với plan:** không có file ngoài mục 3.2, không test cũ nào bị xóa; ba test có sẵn viết lại hay đổi phần dựng đúng mục 3.5. Sau commit test, file test chỉ đổi ở ba ảnh chuẩn mới (commit code). Bước 4 (chi tiết test): khung rỗng của `EditorRoute` thêm tạm nhánh `ComingSoon, SettingNotSaved -> Unit` để biên dịch, commit code thay bằng `show(...)` như plan. ADR-0032/L1: ngân sách 1600 đúng mục 3.2. Phương án dự phòng 3.4 không cần. Phiên con tự báo khác lời giao việc chung, không đụng nội dung repo: một đối chứng dùng `perl -0pi` (tệp đã trả về, `git diff --stat` rỗng); thông điệp commit test đưa qua heredoc vào `git commit -F -`.
- **Việc còn lại:** kiểm tay trên máy thật theo mục 4 (bút có lực, độ mượt khi kéo tẩy cỡ 100 trên dự án 1080p).
- **Cần người xem:** ba ảnh chuẩn mới `EditorScreen_tool-brush_light/dark/small.png`; ảnh so sánh thiết kế tool-brush; bốn ghi chú của rà soát.
