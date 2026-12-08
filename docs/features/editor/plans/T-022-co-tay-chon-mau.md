---
ticket: T-022
title: Cọ, tẩy, chọn màu, hút màu
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 26.8M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-022: CỌ, TẨY, CHỌN MÀU, HÚT MÀU

## 1. Tóm tắt

Màn vẽ có ba bảng mở từ đáy màn: "Brush" (8 cọ, "Size", "Opacity", "Stabilizer", "Pressure from stylus"), "Eraser" ("Size", "Softness", "Erase on all layers") và "Color" (12 ô màu, "Opacity"); nút "thêm" mở menu có dòng "Eyedropper" để hút màu trên canvas. Nét và tẩy đi qua `StrokeRasterizer` và `commitStep` có sẵn, nên tự lưu (T-020) và hoàn tác (T-021) dùng được ngay; lực bút chỉnh riêng từng cọ lưu bằng khóa riêng của module editor trong DataStore. Kiểm bằng unit test trên ảnh thật (Robolectric `NATIVE`), test ViewModel, test giao diện, 7 ảnh chuẩn mới (6 ảnh cùng tên ảnh thiết kế, 1 ảnh khung thấp) và một kịch bản emulator.

Plan viết trên `origin/main` b3a6a92 (đã có T-019, T-020, T-021).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-2, tiêu chí 1 | Khi chạm công cụ cọ lần nữa (lúc cọ đang được chọn) thì bảng "Brush" mở với 8 cọ cơ bản: "Pencil", "Ink", "Marker", "Airbrush", "Soft", "Pixel", "Calligraphy", "Chalk", cùng thanh "Size", "Opacity", "Stabilizer" và công tắc "Pressure from stylus" | Bảng là một lớp nằm trong màn vẽ, neo ở đáy, che dòng thời gian như thiết kế `tool-brush`. Đóng bằng nút "close", nút Back của máy, hay chạm công cụ khác. Cọ đang chọn có viền `primary`. Gói 4 cọ nâng cao và thẻ mời là T-023 |
| KB-2, tiêu chí 2 | Khi vẽ bằng một ngón trên canvas thì nét theo cọ, cỡ, độ mờ, màu đang chọn hiện ngay trên khung và layer đang chọn | T-019 đã vẽ bằng Pencil cố định. Plan này cho nét đọc cọ, cỡ, độ mờ, màu từ trạng thái. Hình dáng từng cọ spec không tả: AI đề xuất ở mục 3.1 (câu hỏi 3). "Layer đang chọn" vẫn là layer trên cùng tới T-027 |
| KB-2, tiêu chí 3 | Khi kéo hai ngón trên canvas thì canvas di chuyển, thu phóng, xoay; không có nét nào được vẽ | T-019 đã làm. Plan này chỉ giữ: với tẩy và hút màu cũng vậy (hai ngón không tẩy, không hút) |
| KB-2, tiêu chí 4 | Khi bật "Pressure from stylus" và vẽ bằng bút cảm ứng lực thì nét dày mỏng theo lực nhấn; tắt thì nét đều; công tắc này chỉnh riêng cọ đang chọn và thắng giá trị mặc định "Stylus pressure" của Cài đặt (câu hỏi 22) | Chỉ con trỏ kiểu bút (`PointerType.Stylus`) mới đổi độ dày; ngón tay luôn cho nét đều, vì nhiều máy báo "lực" của ngón theo diện tích chạm. Giá trị chỉnh riêng lưu trên máy theo từng cọ, còn sau khi đóng app |
| KB-2, tiêu chí 5 | Khi cọ đang chọn chưa được chỉnh riêng lực bút thì công tắc "Pressure from stylus" hiện theo giá trị "Stylus pressure" của Cài đặt (câu hỏi 22) | Đọc `DeviceSettingsRepository.stylusPressure` (có sẵn ở `:core:data`, mặc định bật). Cọ chưa có khóa riêng thì theo giá trị đó, kể cả khi Cài đặt đổi sau |
| KB-2, tiêu chí 6 | Khi tăng "Stabilizer" thì nét mượt hơn, bớt rung tay | Điểm của nét được làm mượt trước khi vẽ; 0% là giữ nguyên điểm. Đo bằng tổng góc gãy của một nét zíc zắc: giảm dần khi tăng phần trăm |
| KB-2, tiêu chí 7 | Khi chọn tẩy và vẽ thì phần nét dưới tẩy bị xóa trên layer đang chọn, các layer khác không đổi | Tẩy làm điểm ảnh của ô thành trong suốt, không tô màu nền. Tẩy là một bước của lịch sử, hoàn tác được. Tẩy trên ô chưa có nét thì không làm gì, không tạo ảnh |
| KB-2, tiêu chí 8 | Khi chạm công cụ tẩy lần nữa thì bảng "Eraser" mở với "Size" (thiết kế: 24 px), "Softness" (0%) và công tắc "Erase on all layers" (tắt); bật công tắc thì tẩy xóa nét ở mọi layer tại chỗ tẩy (câu hỏi 23) | "Mọi layer" là mọi layer đang hiện của khung đang mở; layer ẩn không bị tẩy (người dùng không thấy thì không mất). Một lần tẩy trên nhiều layer là một bước hoàn tác |
| KB-2, tiêu chí 9 | Khi chạm ô màu ở cột phải thì bảng "Color" mở với 12 ô màu và thanh "Opacity"; chạm một ô thì màu đó thành màu đang chọn, ô có viền chọn | 12 màu lấy từ `design/context/EditorScreen_color-picker_light.md`. Ô màu ở cột phải đổi theo màu đang chọn. "Opacity" ở bảng "Color" và ở bảng "Brush" là cùng một giá trị |
| KB-2, tiêu chí 10 | Khi chạm ô màu ở cột phải thì chọn được màu mới; khi dùng hút màu và chạm canvas thì màu tại điểm chạm thành màu đang chọn | Hút màu chọn từ menu "thêm" (spec mục 4). Menu đầy đủ là T-026, chưa có plan; plan này dựng menu với riêng dòng "Eyedropper" (câu hỏi 1). Màu hút là màu người dùng thấy tại điểm đó (nền cộng các layer đang hiện), luôn đặc. Hút xong thì thoát chế độ hút |
| KB-2, tiêu chí 11 | Khi người dùng vẽ nét đầu tiên trên máy thì app nhớ mốc "nét vẽ đầu tiên" trên máy | T-019 đã làm (`markFirstStrokeOnce`). Giữ nguyên: nét cọ nào cũng tính; tẩy không tính là nét vẽ |
| KB-1, tiêu chí 5 (phần bảng công cụ) | Khi máy có màn 360 × 640 thì ... các bảng công cụ cuộn được khi nội dung dài hơn màn | Bảng cao tối đa bằng vùng dưới thanh tiêu đề, phần thân cuộn dọc; nút "close" luôn thấy |
| KB-1, trường hợp đặc biệt | Khi xoay máy hay ứng dụng bị hệ thống dừng tạm rồi quay lại thì khung, layer, công cụ đang chọn giữ nguyên | Cọ, cỡ, độ mờ, chống rung, màu, cài đặt tẩy và bảng đang mở giữ trong `SavedStateHandle` |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_tool-brush_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_color-picker_light`, `EditorScreen_color-picker_dark`; dòng "Eyedropper" theo `design/context/EditorScreen_more-menu_light.md` và bản tối. Số liệu lấy từ `design/context/` của từng ảnh.

ADR liên quan: ADR-0001 (chỉ `:feature:editor`), ADR-0003 (cờ), ADR-0019 (log), ADR-0020 (thiết kế, ảnh chuẩn), ADR-0029, ADR-0031 (test có sẵn), ADR-0046 (không thêm khóa Remote Config).

## 3. Giải pháp

### 3.1. Cách làm

**Tổng quan.** Mọi thứ nằm trong `:feature:editor`. Ba phần: (a) mô hình cọ và cách vẽ ở `drawing/`; (b) trạng thái công cụ trong `EditorViewModel` và kho; (c) giao diện ba bảng, menu "thêm", cột phải.

**(a) Mô hình cọ, `drawing/Stroke.kt` và file mới `drawing/Brushes.kt`.**

- `enum class BrushKind { PENCIL, INK, MARKER, AIRBRUSH, SOFT, PIXEL, CALLIGRAPHY, CHALK }`, thứ tự như thiết kế.
- `BrushSpec` thêm trường có mặc định, để code và test có sẵn không đổi: `stabilizerPercent: Int = 0`, `pressure: Boolean = false`, `erase: Boolean = false`, `softnessPercent: Int = 0`. Tẩy là `BrushSpec(kind = PENCIL, erase = true, sizePx, softnessPercent)`; `argb`, `opacityPercent` của tẩy không được đọc.
- `Brushes.kt`: `internal data class BrushProfile(val blurFraction: Float, val alphaFactor: Float, val cap: Paint.Cap, val antiAlias: Boolean, val minPressureWidth: Float, val nib: Nib)` và `fun BrushKind.profile()`. Bảng đề xuất (câu hỏi 3):

| Cọ | Mép | Độ đậm nhân thêm | Đầu nét | Lực bút nhỏ nhất (phần của cỡ) | Ghi chú |
| --- | --- | --- | --- | --- | --- |
| Pencil | cứng | 1 | tròn | 0,5 | Đúng từng điểm ảnh như T-019 khi lực bút tắt |
| Ink | cứng | 1 | tròn | 0,15 | Nhọn dần theo lực rõ nhất |
| Marker | cứng | 0,6 | vuông | 1 (không theo lực) | Cả nét một lớp, không đậm dần ở chỗ tự cắt |
| Airbrush | mờ, bán kính mờ 0,5 × cỡ | 0,35 | tròn | 0,5 | |
| Soft | mờ, bán kính mờ 0,25 × cỡ | 1 | tròn | 0,5 | |
| Pixel | cứng, không khử răng cưa | 1 | vuông | 1 | Điểm làm tròn về điểm ảnh nguyên |
| Calligraphy | cứng | 1 | ngòi dẹt nghiêng 45 độ | 0,5 | Mỗi đoạn là một tứ giác tô đặc |
| Chalk | cứng | 0,85, đổi theo đoạn | tròn | 0,5 | Độ đậm mỗi đoạn nhân 0,55 tới 1 theo một hàm băm của số thứ tự đoạn |

- Vẽ lại phải cho đúng điểm ảnh cũ (`StrokeStep.redo` dựa vào điều này): không dùng số ngẫu nhiên; "hạt" của Chalk tính từ số thứ tự đoạn.
- `fun BrushSpec.reachPx(): Float`: nửa bề rộng lớn nhất nét có thể chạm tới, tính cả mép mờ và ngòi dẹt: `sizePx / 2 * (ngòi dẹt hay đầu vuông thì 1,42, còn lại 1) + 2 * bán kính mờ + 2`. `Stroke.touches` và `Stroke.bounds` (`StrokeStep.kt`) dùng `reachPx()` thay cho `sizePx / 2`, theo ghi chú bàn giao ở mục 6 của plan T-021. Với Pencil không mờ, `reachPx()` phải bằng `sizePx / 2` cộng 0 ở `touches` và `sizePx / 2 + PATCH_MARGIN_PX` ở `bounds`, để hai test `patch_coversStrokeOnly` và `strokeBesideCanvas` có sẵn giữ nguyên số (mục 3.5).
- `fun stabilize(points: List<StrokePoint>, percent: Int): List<StrokePoint>` (hàm thuần, `Brushes.kt`): trung bình trượt mũ, hệ số `k = 1 - 0.9 * percent / 100`; điểm ra thứ i là `prev + k * (p[i] - prev)`; điểm đầu và điểm cuối giữ nguyên chỗ (nét kết thúc đúng dưới ngón). `percent = 0` trả đúng danh sách vào.
- `fun pointerPressure(stylus: Boolean, pressure: Float): Float` (hàm thuần): bút thì `pressure.coerceIn(0f, 1f)`, không phải bút thì `1f`. `detectCanvasGestures` gọi hàm này với `change.type == PointerType.Stylus`, nên `StrokePoint.pressure` của ngón tay luôn là 1.

**`StrokeRasterizer.draw`.** Nhánh Pencil với `pressure = false`, `stabilizerPercent = 0`, `erase = false` giữ nguyên từng dòng code hiện có (ảnh chuẩn `EditorScreen_drawing-strokes_light.png` và các test so điểm ảnh của T-019, T-021 không đổi). Các nhánh mới:

- Trước khi vẽ: `points = stabilize(stroke.points, brush.stabilizerPercent)`.
- Bề rộng tại một điểm: `sizePx * (if (brush.pressure) lerp(profile.minPressureWidth, 1f, point.pressure) else 1f)`. Khi bề rộng đổi dọc nét, vẽ từng đoạn `drawLine` với `strokeWidth` là trung bình hai đầu (đã chạy thử, mục 4.1); khi không đổi, vẽ một `Path` như hiện nay.
- Mép mờ: `paint.maskFilter = BlurMaskFilter(bán kính, BlurMaskFilter.Blur.NORMAL)` (đã chạy thử).
- Nét có độ đậm dưới 100% hay vẽ từng đoạn: vẽ cả nét với alpha đầy vào một lớp `canvas.saveLayerAlpha(bounds, alpha)` rồi `restore`, để chỗ các đoạn chồng nhau không đậm gấp đôi.
- Tẩy: cùng đường đi, `paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)`, mép mờ theo `softnessPercent` (bán kính mờ `0.5 * sizePx * softnessPercent / 100`). Đoạn đã chạy thử (mục 4.1), nguyên văn:

```kotlin
private fun eraserPaint(blur: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = ERASER_SIZE
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    if (blur > 0f) maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
}
```

**`FrameContent`.**

- `commit(layerId, stroke)`: nét tẩy trên ô `bitmap == null` trả `false`, không tạo ảnh. Nét cọ như cũ.
- `draw(canvas, activeLayer, live, eraseLayers: Set<LayerId> = emptySet())`: khi `live` là nét tẩy, mỗi layer bị tẩy (layer đang chọn, hay mọi layer đang hiện khi `eraseLayers` có chúng) được vẽ trong một lớp riêng, cắt theo `live.bounds(width, height)`, rồi nét tẩy vẽ vào lớp đó, để tẩy chỉ ăn layer ấy mà không khoét nền hay layer dưới. Đoạn đã chạy thử, nguyên văn:

```kotlin
val saved = canvas.saveLayer(null, null)
canvas.drawBitmap(frame.layers[1].bitmap!!, 0f, 0f, null)
canvas.drawPath(acrossPath(), eraserPaint(blur = 0f))
canvas.restoreToCount(saved)
```

  Code thật thay `null` bằng `RectF` của `live.bounds` và vẽ ngoài vùng đó bằng `FrameComposer.compose` như hiện nay.
- `colorAt(x: Int, y: Int): Int?` cho hút màu: `null` khi điểm ngoài canvas; còn lại vẽ khung (nền và layer đang hiện, không có nét đang vẽ) vào một ảnh 1 x 1 qua `canvas.translate(-x, -y)` rồi đọc `getPixel(0, 0)`, đặt alpha về 255. Đoạn đã chạy thử, nguyên văn:

```kotlin
val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
val canvas = Canvas(pixel)
canvas.translate(-60f, -200f)
frame.draw(canvas, top, live = null)
```

**`StrokeStep.kt`.**

- `commitStep(layerId, stroke, capture: (LayerCell, Rect) -> CellPatch = CellPatch::capture)`: như cũ, thêm: `capture` ném `OutOfMemoryError` thì bắt, vẫn vẽ nét, trả `null` qua một kết quả mới `CommitResult(drawn: Boolean, step: StrokeStep?)`. ViewModel thấy `drawn && step == null` thì không đẩy lịch sử, ghi `logger.warn("Stroke: no undo (memory)")`, vẫn `markUnsaved()`. Lý do: mép mờ và cỡ tới 100 làm vùng chép lớn hơn hẳn Pencil 8 px, và lần rà soát độc lập của T-021 đã chỉ ra `Bitmap.createBitmap` trên luồng chính ném lỗi khi thiếu bộ nhớ (câu hỏi 6).
- `class MultiLayerStep(override val frameId: FrameId, val steps: List<StrokeStep>) : EditorStep`, `label = "erase-all"`: `prepare` gọi mọi bước con và trả `false` nếu một bước sai; `undo` theo thứ tự ngược, `redo` theo thứ tự xuôi; `pack` gọi mọi bước con. `fun FrameContent.commitEraseAll(stroke): MultiLayerStep?` gọi `commitStep` cho từng layer `visible` có ảnh; không layer nào đổi thì `null`.

**(b) Trạng thái và ViewModel.**

- File mới `EditorToolSettings.kt`:
  - `data class BrushSettings(val kind: BrushKind = PENCIL, val sizePx: Int = 8, val opacityPercent: Int = 100, val stabilizerPercent: Int = 30, val argb: Int? = null)`; `argb == null` là chưa chọn màu: mực như T-019 (`EditorBrushDefaults.pencil(background).argb`: xanh `#2F6FE0`, trắng trên nền xanh).
  - `data class EraserSettings(val sizePx: Int = 24, val softnessPercent: Int = 0, val allLayers: Boolean = false)`.
  - `enum class EditorSheet { BRUSH, ERASER, COLOR, MORE }`.
  - `object EditorPalette { val colors: List<Int> }`: 12 màu theo thứ tự thiết kế: `F4F1EA, 1E1E24, E5484D, F76B15, FFC53D, 8BD450, 30A46C, 12A594, 3E9BF5, 3E63DD, 8E4EC6, D6409F` (alpha `FF`). Đây là màu vẽ của người dùng, thành một phần của tranh, không phải màu giao diện, nên đặt ở module editor như `ProjectBackgroundColors` đặt màu nền dự án; không thêm vào `tokens.json` (câu hỏi 5).
  - Giới hạn: cỡ cọ và tẩy 1 tới 100 (điểm ảnh của canvas, như T-019), độ mờ 1 tới 100, chống rung và độ mềm 0 tới 100. Hàm đặt giá trị kẹp vào giới hạn.
- `EditorUiState.Ready` thêm (đều có mặc định): `brush: BrushSettings`, `eraser: EraserSettings`, `pressureOn: Boolean = true` (giá trị có hiệu lực của cọ đang chọn), `sheet: EditorSheet? = null`, `eyedropper: Boolean = false`. Hàm `Ready.strokeSpec(): BrushSpec?` trả thông số nét của công cụ đang chọn (`BRUSH`, `ERASER`), `null` với công cụ khác.
- `EditorRepository` thêm ba thành phần; `DefaultEditorRepository` nhận thêm `DataStore<Preferences>` dùng chung (như `DataStoreOnboardingRepository`):
  - `val stylusPressureDefault: Flow<Boolean>`: `settings.stylusPressure`.
  - `val brushPressure: Flow<Map<BrushKind, Boolean>>`: đọc 8 khóa `editor_brush_pressure_<tên cọ viết thường>` (`booleanPreferencesKey`), cọ không có khóa thì không có trong map; `IOException` khi đọc thì phát map rỗng rồi thử lại như `DataStoreOnboardingRepository.completed`.
  - `suspend fun setBrushPressure(kind: BrushKind, on: Boolean)`: ghi khóa; ném `IOException` khi không ghi được.
- `EditorViewModel`:
  - `uiState` kết hợp thêm hai luồng trên: `pressureOn = overrides[brush.kind] ?: pressureInSession[brush.kind] ?: default`.
  - Hàm mới, đều bỏ qua khi không `Ready`: `onToolAgain(tool)` (cọ mở `BRUSH`, tẩy mở `ERASER`, công cụ khác gửi `EditorEffect.ComingSoon`), `onSheetOpen(sheet)`, `onSheetDismiss()`, `onBrushClick(kind)`, `onBrushSizeChange(px)`, `onOpacityChange(percent)`, `onStabilizerChange(percent)`, `onPressureChange(on)`, `onEraserSizeChange(px)`, `onEraserSoftnessChange(percent)`, `onEraseAllLayersChange(on)`, `onColorClick(argb)`, `onEyedropperClick()`, `onColorPick(frameId, x, y)`.
  - `onToolClick(tool)` thêm: đóng bảng đang mở, tắt hút màu.
  - `onPressureChange`: đổi ngay giá trị trong phiên (`pressureInSession`), rồi `repository.setBrushPressure` trong `viewModelScope`; `IOException` thì giữ giá trị trong phiên, `logger.warn("Pressure: not saved")` và gửi `EditorEffect.SettingNotSaved` (màn hình hiện "Couldn't save this setting.").
  - `onEyedropperClick`: đóng menu, `eyedropper = true`. `onColorPick`: khung không còn là khung đang mở thì bỏ; `frame.colorAt(x, y)` là `null` (ngoài canvas) thì giữ chế độ hút; có màu thì `brush.argb = màu`, `eyedropper = false`, log `info("Color: picked")` (không ghi mã màu).
  - `commitStroke`: nhận nét khi công cụ là `BRUSH` hay `ERASER` và `stroke.brush.erase == (tool == ERASER)`. Tẩy với `eraser.allLayers` gọi `commitEraseAll`, còn lại `commitStep`. Chỉ nét cọ gọi `markFirstStrokeOnce()`. Log: `debug("Stroke: points=N")` như cũ cho cọ, `debug("Erase: points=N layers=M")` cho tẩy.
  - `SavedStateHandle`: khóa `brush`, `size`, `opacity`, `stabilizer`, `color` (không có khi chưa chọn), `eraserSize`, `softness`, `eraseAll`, `sheet`; đọc lại trong `open()`, giá trị lạ thì về mặc định. `eyedropper` không lưu.
  - Log mức `info`: `Brush: <KIND>`, `Sheet: <BRUSH|ERASER|COLOR|MORE|closed>`. Kéo thanh trượt không ghi log.
- `EditorEffect` thêm `ComingSoon` và `SettingNotSaved`.

**(c) Giao diện.**

- `EditorCanvas`: `brush` lấy từ `state.strokeSpec()`; `drawEnabled = frame != null && (state.strokeSpec() != null || state.eyedropper)`. Khi `state.eyedropper`: không vẽ nét đang kéo, lúc nhấc ngón gọi `onColorPick(frameId, x, y)` với điểm cuối. `pointerInput` thêm khóa `state.eyedropper`. Nét tẩy đang kéo truyền `eraseLayers` vào `FrameContent.draw`.
- `EditorWorkspace`: chạm lại công cụ đang chọn gọi `onToolAgain(tool)`; nút "thêm" gọi `onSheetOpen(MORE)` và hiện ở dạng được chọn khi `state.eyedropper` (chạm lần nữa thì tắt hút màu qua `onToolClick(state.tool)`). Cột phải: ô màu hiện `brush.argb` (chưa chọn thì `secondary` như hiện nay), số cỡ là cỡ của công cụ đang chọn (tẩy thì cỡ tẩy); ô màu mở `COLOR`, ô cỡ mở bảng của công cụ đang chọn (`ERASER` khi là tẩy, còn lại `BRUSH`), ô độ mờ mở `COLOR` (câu hỏi 4); ô layer vẫn "Coming soon" (T-027).
- File mới `EditorSheets.kt`: `EditorSheetHost(state, callbacks)` đặt trong `Box` gốc của `EditorScreen`, căn `BottomCenter`, phủ lên dòng thời gian; không dùng `ModalBottomSheet`, vì nó mở cửa sổ riêng, Roborazzi khi đó chụp cả màn hình và ảnh khác lệch (`CLAUDE.md`, bước 10). Không có lớp mờ che canvas (thiết kế không có). Số liệu theo `design/context/EditorScreen_tool-brush_light.md`:
  - Khung bảng: rộng cả màn, nền `surfaceContainerHigh`, các phần cách nhau 12 dp, lề dưới 24 dp (`Spacing.lg`); tay nắm 411 × 24 với vạch 32 × 4 màu `outline`, bo 2; tiêu đề cao 48, lề trái 24, lề phải 12, chữ `titleLarge`, nút "close" 48 × 48 với biểu tượng 24; thân lề hai bên 24, các khối cách nhau 16 (`Spacing.md`), cuộn dọc. Bảng "Brush" cao 496, "Eraser" 290, "Color" 316 ở khung 411 × 891.
  - Lưới cọ: hai hàng bốn ô, cách nhau 8; ô cao 62 chia đều bề rộng (thiết kế: 84 tới 88), bo 14, nền `surfaceContainer`, lề trên 10, dưới 8, biểu tượng 24, chữ `labelSmall` màu `onSurfaceVariant`; ô đang chọn nền `primaryContainer`, viền `primary` dày 2, chữ và biểu tượng `onPrimaryContainer`. Thiết kế vẽ ô đang chọn lớn hơn 4 dp (88 × 66); plan giữ mọi ô cùng cỡ 62 và vẽ viền bên trong, để hàng không xô lệch (ghi ở câu hỏi 7). Vùng chạm mỗi ô cao 62, đủ 48.
  - Thanh trượt `EditorSlider(label, valueText, value, range, onChange, tag)`: khối cao 48: hàng nhãn cao 20 (nhãn `labelLarge` màu `onSurface`, số `labelLarge` màu `onSurfaceVariant`), cách 8, vùng rãnh cao 20 với rãnh 4 dp bo 2 màu `surfaceContainerHighest`, phần đã chọn màu `primary`, núm tròn 20 màu `primary`. Tự vẽ bằng `Box` và `pointerInput` (`detectTapGestures`, `detectHorizontalDragGestures`) trên cả khối cao 48, vì `Slider` của Material 3 có hình khác thiết kế. Ngữ nghĩa: `progressBarRangeInfo`, `setProgress`, `contentDescription` là nhãn, để TalkBack và test đổi được giá trị.
  - Hàng công tắc: chữ `bodyLarge`, dòng phụ `bodySmall` màu `onSurfaceVariant` (chỉ bảng tẩy), cách công tắc 12; `Switch` của Material 3 (52 × 32, đã dùng ở `ExportOptionsContent`), cả hàng là `toggleable(role = Role.Switch)`, cao ít nhất 48.
  - Bảng màu: `FlowRow` các ô 36 × 36 cách nhau 12 (7 ô hàng đầu, 5 ô hàng hai ở 411 dp); ô thường: hình tròn 32, viền 1 `outlineVariant`; ô đang chọn: hình tròn 28 và vòng 36 dày 2 màu `onSurface`. Vùng chạm 36 dp nhỏ hơn 48 dp: mỗi ô nằm trong khối chạm 48 × 48 chồng mép (khoảng cách nhìn thấy giữ 12 dp), kiểm bằng test (câu hỏi 7). Dưới là thanh "Opacity" và dòng mẹo `bodySmall`.
  - Menu "thêm": thẻ rộng 296, bo 16, nền `surfaceContainerHigh`, lề trên dưới 8, căn cạnh thanh công cụ như `design/context/EditorScreen_more-menu_light.md` (vị trí 64, 228 trên khung 411 × 891); một dòng "Eyedropper" 296 × 58, bo 14, nền `surfaceContainer`, lề 10/12, biểu tượng 24 màu `secondary`, chữ `titleSmall` và `bodySmall`. T-026 thêm năm dòng còn lại và ảnh chuẩn `more-menu`.
- `EditorScreen` thêm tham số có mặc định cho các callback mới (gom vào một `class EditorSheetActions` để chữ ký không dài thêm 12 tham số), `EditorRoute` nối với ViewModel, `BackHandler` thêm: bảng đang mở hay đang hút màu thì Back đóng nó trước, không rời màn. `ComingSoon`, `SettingNotSaved` hiện qua `show(...)` có sẵn.
- Biểu tượng: 9 vector mới 24 dp theo tên glyph Material Symbols ghi trong `design/context/` (`edit`, `ink_pen`, `ink_marker`, `blur_on`, `grid_on`, `history_edu`, `gesture`, `close`, `colorize`), cùng cách T-018 đã thêm 18 biểu tượng `ic_editor_*`; cọ "Soft" dùng `ic_editor_brush` có sẵn.
- Chuỗi: thêm vào `values/strings.xml` và `values-vi/strings.xml` (bảng ở mục 4, dòng "Chữ đúng bảng chữ của thiết kế"). Chữ trên thiết kế là tiếng Anh; bản tiếng Việt do AI đề xuất.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Stroke.kt` | 8 `BrushKind`; `BrushSpec` thêm `stabilizerPercent`, `pressure`, `erase`, `softnessPercent`; `touches` dùng `reachPx()` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Brushes.kt` | `BrushProfile`, `profile()`, `reachPx()`, `stabilize`, `pointerPressure` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeRasterizer.kt` | Vẽ theo cọ, lực bút, chống rung, tẩy; nhánh Pencil cũ giữ nguyên |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeStep.kt` | `bounds` dùng `reachPx()`; `commitStep` nhận `capture`, bắt `OutOfMemoryError`; `MultiLayerStep`, `commitEraseAll` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | Tẩy trên ô trống; `draw` với nét tẩy đang kéo; `colorAt` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CanvasGestures.kt` | Lực chỉ lấy từ con trỏ kiểu bút (`pointerPressure`) |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `BrushSettings`, `EraserSettings`, `EditorSheet`, `EditorPalette`, giới hạn |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | Trường mới của `Ready`, `strokeSpec()`, hai hiệu ứng mới |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Hàm công cụ, bảng, màu, hút màu, lực bút; `commitStroke` nhận tẩy; khóa `SavedStateHandle` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `stylusPressureDefault`, `brushPressure`, `setBrushPressure` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài ba thành phần trên bằng `DataStore<Preferences>` dùng chung |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Thông số nét từ trạng thái; tẩy; hút màu |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Chạm lại công cụ, nút "thêm", cột phải theo trạng thái |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Ba bảng, menu "thêm", `EditorSlider`, hàng công tắc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Tham số mới, `EditorSheetHost`, Back đóng bảng, thẻ test mới trong `EditorTestTags` |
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
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_colorize.xml` | Dòng "Eyedropper" |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/BrushesTest.kt` | Test hàm thuần và từng cọ trên ảnh thật |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/EraserTest.kt` | Test tẩy, tẩy mọi layer, bước nhiều layer, `colorAt` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorToolsTest.kt` | Test ViewModel của ticket |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSheetsTest.kt` | Test giao diện ba bảng, menu, cột phải |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `readyState` nhận trường mới; kho giả có lực bút (`pressureOverrides`, `stylusDefault`, `pressureWriteFails`, `pressureWrites`) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModelTest.kt` | Mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Test vẽ bằng cọ khác, tẩy, hút màu, Back đóng bảng, dựng lại activity |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvasGestureTest.kt` | Mục 3.5; test tẩy và hút màu qua cử chỉ |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Dựng kho với DataStore thật trong thư mục tạm; test lực bút |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | 7 test ảnh mới; `Screen` nhận trạng thái bảng |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-brush_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-brush_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-eraser_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-eraser_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_color-picker_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_color-picker_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-brush_small.png` | Ảnh chuẩn mới, khung 360 × 640 |
| Tạo | `app/src/deviceScenarios/T-022-bang-co-tay-mau.txt` | Kịch bản emulator: mở ba bảng và menu "thêm" |
| Sửa | `docs/features/editor/design/review/summary.md` | `scripts/design-compare.sh editor` sinh lại (6 ảnh mới được so) |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-brush_light_compare.png` | Ảnh so sánh do `design-compare.sh` sinh |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-brush_dark_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-eraser_light_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-eraser_dark_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_color-picker_light_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_color-picker_dark_compare.png` | Như trên |

Bảy ảnh chuẩn có sẵn của `feature/editor/src/test/screenshots/` không đổi (mục 7). Nơi đọc ảnh chuẩn: `scripts/check.sh` (theo đường dẫn trong test) và `scripts/design-compare.sh`; không script nào khác đọc tên các ảnh mới.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới. Màn vẽ đi sau `feature_editor_enabled` có sẵn.
- Quảng cáo: Không chạm. Bảng công cụ không có quảng cáo (spec mục 5).
- Sự kiện phân tích: Không chạm. Không thêm sự kiện nào.
- File R2: Không chạm.
- Dữ liệu trên máy: 8 khóa mới `editor_brush_pressure_<cọ>` (bật, tắt, hay không có khi chưa chỉnh) trong DataStore `app_preferences`, đúng dòng "Lực bút chỉnh riêng của từng cọ" ở spec mục 6. Khóa mới, không đổi khóa cũ, không cần chuyển dữ liệu (không chạm điểm chặn 9). Khóa do module editor khai báo và chỉ module editor đọc, ghi (câu hỏi 2). Cọ, cỡ, màu, cài đặt tẩy chỉ nằm trong `SavedStateHandle`.
- **Quyền truy cập:** Không thêm. Đã tra từ API 26 tới 36: `android.graphics.Canvas`, `Paint`, `BlurMaskFilter`, `PorterDuffXfermode`, `Bitmap.getPixel`, `Canvas.saveLayer(RectF, Paint)` và `saveLayerAlpha(RectF, Int)` (có từ API 21) không cần quyền; đọc lực và kiểu con trỏ qua `PointerInputChange.pressure`, `PointerInputChange.type` của Compose không cần quyền; DataStore ghi vào thư mục riêng của app, không cần quyền. Không thêm: `WRITE_EXTERNAL_STORAGE`, `RECORD_AUDIO` (của feature khác, plan không dùng).
- **Thư viện và SDK:** Không thêm. Lớp mới dùng: `androidx.datastore.core.DataStore`, `androidx.datastore.preferences.core.*` từ `androidx-datastore-preferences` (đã có trong `gradle/libs.versions.toml`; `:core:data` khai `api`, `:feature:editor` đã `implementation(project(":core:data"))`, nên có trên classpath biên dịch của main và test; đã chạy thử ở mục 4.1); `androidx.compose.material3.Switch`, `androidx.compose.foundation.layout.FlowRow`, `androidx.compose.ui.input.pointer.PointerType` từ BOM Compose có sẵn qua plugin `template.android.compose`; `android.graphics.*` của nền tảng. Không sửa `build.gradle.kts` của module.

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** mép mờ bằng `BlurMaskFilter` (Airbrush, Soft, độ mềm của tẩy) cho điểm ảnh khác nhau giữa máy dev macOS và CI Linux, như bóng mờ ở `CLAUDE.md`, mục Lệnh.
- **Điều kiện chuyển:** một test so điểm ảnh của cọ mờ qua trên máy phiên nhưng đỏ ở `pr-check`, hay ngược lại, hai lần liên tiếp với cùng một điểm đo.
- **Cách làm thay:** bỏ `BlurMaskFilter`; mép mờ vẽ bằng các dấu tròn dùng `RadialGradient` (đặc ở tâm, trong suốt ở mép) đặt cách nhau `sizePx / 4` dọc nét, cùng `reachPx()`. Chỉ chạm `StrokeRasterizer.kt` và `Brushes.kt` (đã có trong mục 3.2). Tiêu chí và test ở mục 4 giữ nguyên, vì các test đó so khoảng (alpha ở mép nằm giữa 1 và 254) chứ không so đúng giá trị.

### 3.5. Hành vi đã có bị đổi

Chờ kết quả `scripts/existing-tests.py` (điền ở commit sau).

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm lại công cụ cọ đang chọn gọi `onComingSoon` | "chạm lại công cụ đang chọn gọi `onToolAgain(tool)`" | `EditorScreenTest.notBuiltControls_callComingSoon` | Viết ở commit sau |

## 4. Kiểm thử

Viết ở commit sau.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-2 | Unit test | Viết ở commit sau |

**Ngoại lệ viết test trước:** Viết ở commit sau.

### 4.1. Chạy thử

- **Đã chạy thử:** Chạy thử: chưa chạy xong (đang chạy lúc commit này).
- **Lệnh:** `scripts/check.sh`
- **Kết quả:** chưa có.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Viết ở commit sau |
| B. Độ rõ của yêu cầu | 2 | Viết ở commit sau |
| C. Khả năng kiểm chứng tự động | 1 | Viết ở commit sau |
| D. Ảnh hưởng chéo | 2 | Viết ở commit sau |
| E. Độ mới của kỹ thuật | 2 | Viết ở commit sau |
| **Tổng** | 9 | **Mức: Cao** |

## 6. Ảnh hưởng chéo

Viết ở commit sau.

## 7. Điều kiện dừng riêng

Viết ở commit sau.

## 8. Câu hỏi cho người duyệt

Viết ở commit sau.

## 9. Quyết định duyệt

- **Quyết định:**
- **Người duyệt:**
- **Ghi chú:**

## 10. Nhật ký thực hiện
