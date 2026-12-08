---
ticket: T-022
title: Cọ, tẩy, chọn màu, hút màu
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 30.0M        # số tạm của cỡ L, vì plan giữ một plan cho phần việc gần cỡ L (câu hỏi 10); tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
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
| KB-2, tiêu chí 10 | Khi chạm ô màu ở cột phải thì chọn được màu mới; khi dùng hút màu và chạm canvas thì màu tại điểm chạm thành màu đang chọn | Hút màu chọn từ menu "thêm" (spec mục 4). Menu đầy đủ là T-026, chưa có plan; plan này dựng menu với riêng dòng "Eyedropper" (câu hỏi 1). Màu hút là màu người dùng thấy tại điểm đó (nền cộng các layer đang hiện), luôn đặc. Hút xong thì thoát chế độ hút. Menu đóng khi chạm ra ngoài, chạm lại nút "thêm" hay bấm Back; chạm canvas lúc menu mở không vẽ nét |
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
- `fun BrushSpec.reachPx(): Float`: nửa bề rộng lớn nhất nét có thể chạm tới, tính cả mép mờ và ngòi dẹt. Một công thức duy nhất: `reachPx() = sizePx / 2 * hệ số + 2 * bán kính mờ`, với hệ số 1,42 cho ngòi dẹt và đầu vuông, 1 cho cọ khác; bán kính mờ của cọ là `blurFraction * sizePx`, của tẩy là `0.5 * sizePx * softnessPercent / 100`, không mờ thì 0. `Stroke.touches` dùng `reachPx()` thay cho `sizePx / 2`; `Stroke.bounds` (`StrokeStep.kt`) dùng `reachPx() + PATCH_MARGIN_PX` thay cho `sizePx / 2 + PATCH_MARGIN_PX` (ghi chú bàn giao ở mục 6 của plan T-021). Với Pencil và tẩy cứng, `reachPx()` bằng đúng `sizePx / 2`, nên `StrokeStepTest.patch_coversStrokeOnly` và `FrameContentTest.commit_besideCanvas_nothing` giữ nguyên số (mục 3.5).
- `fun stabilize(points: List<StrokePoint>, percent: Int): List<StrokePoint>` (hàm thuần, `Brushes.kt`): trung bình trượt mũ, hệ số `k = 1 - 0.9 * percent / 100`; điểm ra thứ i là `prev + k * (p[i] - prev)`; điểm đầu và điểm cuối giữ nguyên chỗ (nét kết thúc đúng dưới ngón). `percent = 0` trả đúng danh sách vào.
- `fun pointerPressure(stylus: Boolean, pressure: Float): Float` (hàm thuần): bút thì `pressure.coerceIn(0f, 1f)`, không phải bút thì `1f`. `detectCanvasGestures` gọi hàm này với `change.type == PointerType.Stylus`, nên `StrokePoint.pressure` của ngón tay luôn là 1.

**`StrokeRasterizer.draw`.** Nhánh Pencil với `pressure = false`, `stabilizerPercent = 0`, `erase = false` giữ nguyên từng dòng code hiện có (ảnh chuẩn `EditorScreen_drawing-strokes_light.png` và các test so điểm ảnh của T-019, T-021 không đổi). Các nhánh mới:

- Nét vẽ qua màn hình mang `stabilizerPercent = 30, pressure = true` nên đi qua nhánh mới, không qua nhánh cũ. Vì vậy nhánh mới, khi bề rộng không đổi dọc nét, độ đậm 100%, cọ là Pencil hay Ink và không mờ, phải vẽ đúng một `Path` với cùng `Paint` như code hiện có (không `saveLayerAlpha`, không vẽ từng đoạn), chỉ khác ở danh sách điểm đã qua `stabilize`. Nhánh chấm tròn (`drawCircle` khi mọi điểm trùng nhau) giữ cho mọi cọ và cho tẩy, xét trên điểm thô trước khi làm mượt.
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

- `commitStep(layerId, stroke)` giữ nguyên chữ ký và thân; nét tẩy đi qua nó như nét cọ, vì `commit` và `bounds` đã biết tẩy và mép mờ. Plan không sửa `CellPatch.kt`: hai điểm lần rà soát độc lập của T-021 nêu (`CellPatch.capture` ném `OutOfMemoryError` khi thiếu bộ nhớ; hoàn tác nét đầu trên ô trống để lại ảnh trong suốt cả canvas) để ticket riêng (câu hỏi 6). Cỡ tới 100 và mép mờ làm vùng chép lớn hơn Pencil 8 px, nên điểm đầu dễ gặp hơn sau ticket này.
- `class MultiLayerStep(override val frameId: FrameId, val steps: List<StrokeStep>) : EditorStep`, `label = "erase-all"`: `prepare` gọi mọi bước con và trả `false` nếu một bước sai; `undo` theo thứ tự ngược, `redo` theo thứ tự xuôi; `pack` gọi mọi bước con. `undo` và `redo` gọi mọi bước con dù một bước trả `false` (layer không còn trong khung) và trả `true` khi ít nhất một bước con trả `true`; mọi bước con đều `false` thì trả `false` và ViewModel bỏ bước khỏi lịch sử như với `StrokeStep`. `fun FrameContent.commitEraseAll(stroke): MultiLayerStep?` gọi `commitStep` cho từng layer `visible` có ảnh; không layer nào đổi thì `null`.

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
  - `uiState` kết hợp thêm hai luồng trên: `pressureOn = pressureInSession[brush.kind] ?: overrides[brush.kind] ?: default`. Giá trị trong phiên thắng giá trị đã lưu, để lần ghi lỗi không làm công tắc bật ngược lại; mục của cọ trong `pressureInSession` bị xóa khi lần ghi mới nhất của cọ đó xong. Các lần ghi của `onPressureChange` chạy nối tiếp nhau (job sau chờ job trước), để hai lần bấm nhanh được ghi đúng thứ tự.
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
  - Khung bảng: rộng cả màn, nền `surfaceContainerHigh`, các phần cách nhau 12 dp, lề dưới 24 dp (`Spacing.lg`); tay nắm 411 × 24 với vạch 32 × 4 màu `outline`, bo 2; tiêu đề cao 48, lề trái 24, lề phải 12, chữ `titleLarge`, nút "close" 48 × 48 với biểu tượng 24; thân lề hai bên 24, các khối cách nhau 16 (`Spacing.md`), cuộn dọc. Ở khung 411 × 891 thiết kế vẽ bảng "Brush" cao 496, "Eraser" 290, "Color" 316; bảng "Brush" của plan cao 492 vì ô cọ đang chọn không cao thêm 4 dp (dưới đây).
  - Lưới cọ: hai hàng bốn ô, cách nhau 8; ô cao 62 chia đều bề rộng (thiết kế: 84 tới 88), bo 14, nền `surfaceContainer`, lề trên 10, dưới 8, biểu tượng 24, chữ `labelSmall` màu `onSurfaceVariant`; ô đang chọn nền `primaryContainer`, viền `primary` dày 2, chữ và biểu tượng `onPrimaryContainer`. Thiết kế vẽ ô đang chọn lớn hơn 4 dp (88 × 66); plan giữ mọi ô cùng cỡ 62 và vẽ viền bên trong, để hàng không xô lệch (ghi ở câu hỏi 7). Vùng chạm mỗi ô cao 62, đủ 48.
  - Thanh trượt `EditorSlider(label, valueText, value, range, onChange, tag)`: khối cao 48: hàng nhãn cao 20 (nhãn `labelLarge` màu `onSurface`, số `labelLarge` màu `onSurfaceVariant`), cách 8, vùng rãnh cao 20 với rãnh 4 dp bo 2 màu `surfaceContainerHighest`, phần đã chọn màu `primary`, núm tròn 20 màu `primary`. Tự vẽ bằng `Box` và `pointerInput` (`detectTapGestures`, `detectHorizontalDragGestures`) trên cả khối cao 48, vì `Slider` của Material 3 có hình khác thiết kế. Ngữ nghĩa: `progressBarRangeInfo`, `setProgress`, `contentDescription` là nhãn, để TalkBack và test đổi được giá trị.
  - Hàng công tắc: chữ `bodyLarge`, dòng phụ `bodySmall` màu `onSurfaceVariant` (chỉ bảng tẩy), cách công tắc 12; `Switch` của Material 3 (52 × 32, đã dùng ở `ExportOptionsContent`), cả hàng là `toggleable(role = Role.Switch)`, cao ít nhất 48.
  - Bảng màu: `FlowRow` các ô 36 × 36 cách nhau 12 (7 ô hàng đầu, 5 ô hàng hai ở 411 dp); ô thường: hình tròn 32, viền 1 `outlineVariant`; ô đang chọn: hình tròn 28 và vòng 36 dày 2 màu `onSurface`. Vùng chạm 36 dp nhỏ hơn 48 dp: mỗi ô nằm trong khối chạm 48 × 48 chồng mép (khoảng cách nhìn thấy giữ 12 dp), kiểm bằng test (câu hỏi 7). Dưới là thanh "Opacity" và dòng mẹo `bodySmall`.
  - Menu "thêm": thẻ rộng 296, bo 16, nền `surfaceContainerHigh`, lề trên dưới 8, căn cạnh thanh công cụ như `design/context/EditorScreen_more-menu_light.md` (vị trí 64, 228 trên khung 411 × 891); một dòng "Eyedropper" 296 × 58, bo 14, nền `surfaceContainer`, lề 10/12, biểu tượng 24 màu `secondary`, chữ `titleSmall` và `bodySmall`. T-026 thêm năm dòng còn lại và ảnh chuẩn `more-menu`. Thẻ mang thẻ test `editor_more_menu`. Menu đóng (`onSheetDismiss`) khi: chạm ra ngoài thẻ (một lớp trong suốt phủ cả màn nằm dưới thẻ, nhận lần chạm và không chuyển xuống canvas, nên chạm canvas khi menu mở chỉ đóng menu, không vẽ nét), chạm lại nút "thêm", hay Back. Ba bảng đáy không có lớp phủ đó.
- `EditorScreen` thêm tham số có mặc định cho các callback mới (gom vào một `class EditorSheetActions` để chữ ký không dài thêm 12 tham số), `EditorRoute` nối với ViewModel, `BackHandler` thêm: bảng đang mở hay đang hút màu thì Back đóng nó trước, không rời màn. `ComingSoon`, `SettingNotSaved` hiện qua `show(...)` có sẵn.
- Biểu tượng: 9 vector mới 24 dp theo tên glyph Material Symbols ghi trong `design/context/` (`edit`, `ink_pen`, `ink_marker`, `blur_on`, `grid_on`, `history_edu`, `gesture`, `close`, `colorize`), cùng khuôn với 18 biểu tượng `ic_editor_*` của T-018 (`viewportWidth`, `viewportHeight` 960, `<group android:translateY="960">`, `fillColor="@android:color/white"`, như `ic_editor_add.xml`); cọ "Soft" dùng `ic_editor_brush` có sẵn.
  - `ic_editor_close.xml`: chép nguyên `pathData` của `feature/export/src/main/res/drawable/ic_export_close.xml` (cùng glyph `close`, viewport 960, tọa độ dương nên không có `<group>`), vì feature không dùng tài nguyên của feature khác.
  - **Điều kiện trước khi duyệt (câu hỏi 11, chặn):** `pathData` của 8 glyph còn lại (`edit`, `ink_pen`, `ink_marker`, `blur_on`, `grid_on`, `history_edu`, `gesture`, `colorize`) chưa có ở đâu trong repo, và phiên không gọi được máy chủ ngoài. Người dán `pathData` vào đây trước khi duyệt, kèm nguồn và ngày tải, như plan T-018 đã làm. Phiên không tự vẽ hình thay; thiếu `pathData` thì dừng (mục 7).
- Chuỗi: thêm vào `values/strings.xml` và `values-vi/strings.xml` (bảng ở mục 4, dòng "Chữ đúng bảng chữ của thiết kế"). Chữ trên thiết kế là tiếng Anh; bản tiếng Việt do AI đề xuất.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Stroke.kt` | 8 `BrushKind`; `BrushSpec` thêm `stabilizerPercent`, `pressure`, `erase`, `softnessPercent`; `touches` dùng `reachPx()` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Brushes.kt` | `BrushProfile`, `profile()`, `reachPx()`, `stabilize`, `pointerPressure` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeRasterizer.kt` | Vẽ theo cọ, lực bút, chống rung, tẩy; nhánh Pencil cũ giữ nguyên |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeStep.kt` | `bounds` dùng `reachPx()`; `MultiLayerStep`, `commitEraseAll`; `commitStep` giữ nguyên |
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
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `readyState` nhận trường mới; kho giả có lực bút (`pressureOverrides`, `stylusDefault`, `pressureWriteFails`, `pressureWrites`, `holdPressureWrite()`, `releasePressureWrite()`) |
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

`docs/features/editor/design/review/summary.md` do `scripts/design-compare.sh editor` ghi lại. Bốn nơi khác có chữ `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` là chương trình ghi ra chính tệp này (plan không sửa nó, chỉ chạy nó); `scripts/device-session.sh` và `.github/workflows/device-session.yml` nói tới `summary.md` của thư mục phiên thử (`test-sessions/TS-.../summary.md`), một tệp khác cùng tên; `scripts/tests/run.sh` kiểm các script đó trên dữ liệu thử của riêng nó, không đọc tệp trong `docs/features/editor/design/review/`.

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

`python3 scripts/existing-tests.py docs/features/editor/plans/T-022-co-tay-chon-mau.md` (2026-12-08, trên b3a6a92) báo 917 test dùng tên của các file trong mục 3.2: 178 ở nhóm "Cần xem trước", 158 ở nhóm "Nên xem". Phần lớn là test của module khác khớp vì tên chung (`bounds`, `draw`, `frame`, `open`, `tag`); plan không sửa module nào ngoài `:feature:editor` nên các test đó không đổi. Đã đọc các test của `feature/editor` trong hai nhóm (`EditorScreenTest`, `EditorRouteTest`, `EditorViewModelTest`, `EditorAutosaveTest`, `EditorUndoTest`, `EditorCanvasGestureTest`, `EditorScreenScreenshotTest`, `DefaultEditorRepositoryTest`, `FrameContentTest`, `StrokeStepTest`, `UndoHistoryTest`). Hành vi bị đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Nút "thêm", ô màu, ô cỡ, ô độ mờ và chạm lại công cụ cọ đang chọn đều gọi `onComingSoon` | "nút "thêm" gọi `onSheetOpen(MORE)`", "ô màu mở `COLOR`, ô cỡ mở bảng của công cụ đang chọn, ô độ mờ mở `COLOR`", "chạm lại công cụ đang chọn gọi `onToolAgain(tool)`" | `EditorScreenTest.notBuiltControls_callComingSoon` | Viết lại tại chỗ, cùng tên, cùng ý định (điều khiển chưa làm thì báo "Coming soon", không gọi gì khác). Câu mới: `notBuilt` còn sáu thẻ `LAYERS`, `ONION`, `PLAY`, `FPS`, `DUPLICATE`, `ADD_FRAME` (`assertEquals(6, notBuilt.size)`); sau lần chạm thứ `index` thì `comingSoonCalls == index + 1`; cuối test `tools`, `frames`, `sheets`, `toolAgain` rỗng, `backClicks == 0`. Đối chứng trong test: chạm `MORE` sau đó thì `comingSoonCalls` vẫn 6 và `sheets == [MORE]` |
| Chạm lại công cụ cọ gọi `onComingSoon` | "chạm lại công cụ đang chọn gọi `onToolAgain(tool)`" | Cùng test trên (dòng "The tool already chosen has nothing more to show yet either") | Câu đó chuyển sang ba test mới, để ý định cũ (công cụ chưa có gì để mở thì người dùng thấy "Coming soon") không bị nới: `EditorSheetsTest.toolAgain_callsOnToolAgain` (màn báo lên), `EditorToolsTest.toolAgain_opensSheetOfBrushAndEraser` (ViewModel gửi `ComingSoon` cho công cụ chưa làm), `EditorRouteTest.toolAgain_notBuiltTool_showsComingSoon` (màn thật hiện chữ) |
| Kéo một ngón khi công cụ là tẩy không sinh nét | "`drawEnabled = frame != null && (state.strokeSpec() != null \|\| state.eyedropper)`": tẩy sinh nét | `EditorCanvasGestureTest.otherTool_movesButDoesNotDraw` (dùng `EditorTool.ERASER` làm "công cụ khác") | Giữ ý định (công cụ không vẽ thì một ngón không sinh nét, hai ngón vẫn di chuyển canvas): đổi dữ liệu `EditorTool.ERASER` thành `EditorTool.FILL`, mọi câu khẳng định giữ nguyên. Tẩy sinh nét kiểm ở test mới `EditorCanvasGestureTest.eraser_dragGivesEraseStroke` |
| `commitStroke` bỏ nét khi công cụ không phải cọ | "nhận nét khi công cụ là `BRUSH` hay `ERASER` và `stroke.brush.erase == (tool == ERASER)`" | `EditorViewModelTest.strokeIgnored_changesNothing` (dùng `EditorTool.FILL`) | Giữ nguyên: `FILL` vẫn không vẽ. Thêm ở test mới `EditorToolsTest.strokeOfOtherTool_dropped`: nét cọ đến khi công cụ là tẩy, và nét tẩy đến khi công cụ là cọ, đều bị bỏ |
| `EditorBrushDefaults.pencil(background)` là cọ duy nhất | "`argb == null` là chưa chọn màu: mực như T-019" | `EditorCanvasGestureTest.drag_drawsInkUnderFinger`, `EditorRouteTest.undoRedo_onCanvas`, `EditorScreenScreenshotTest.drawingStrokes_light`, `DefaultEditorRepositoryTest.*` dùng `EditorBrushDefaults` | Giữ nguyên: `EditorBrushDefaults.pencil` còn đó, trạng thái mặc định cho đúng nét đó (Pencil, 8, 100%, mực xanh, lực bút không đổi nét của ngón). Nhánh Pencil của `StrokeRasterizer` không đổi nên mọi câu so điểm ảnh giữ |
| Nét vẽ qua màn hình không qua bước làm mượt | "`points = stabilize(stroke.points, brush.stabilizerPercent)`", mặc định 30% | `EditorCanvasGestureTest.drag_drawsInkUnderFinger`, `rotatedViewport_strokeLandsUnderFinger`, `areaChangesSize_strokeStillUnderFinger`, `EditorRouteTest.undoRedo_onCanvas`, `recreate_keepsStrokeAndViewport_dropsUnfinished` (đo màu dưới ngón sau một lần kéo qua màn thật) | Giữ nguyên mọi câu: `stabilize` giữ điểm đầu, điểm cuối và giữ các điểm thẳng hàng trên cùng đường thẳng, nên nét kéo thẳng của các test này không dời; điểm trao cho `onStroke` là điểm thô. Một câu trong các test này đỏ vì làm mượt thì sửa `stabilize`, không sửa test; không sửa được thì dừng |
| `Stroke.touches`, `Stroke.bounds` tính theo `sizePx / 2` | "`touches` dùng `reachPx()`", "`bounds` dùng `reachPx() + PATCH_MARGIN_PX`" | `FrameContentTest.commit_besideCanvas_nothing`, `StrokeStepTest.patch_coversStrokeOnly`, `StrokeStepTest.patch_wholeCanvas_isCopy` | Giữ nguyên số: với Pencil không mờ `reachPx()` bằng `sizePx / 2` |
| `StrokePoint.pressure` là lực Compose báo, kể cả của ngón | "`StrokePoint.pressure` của ngón tay luôn là 1" | Không test nào khẳng định lực của điểm (`assertPoint` chỉ so x, y) | Test mới `BrushesTest.pointerPressure_onlyStylus` |
| `DefaultEditorRepository(store, projects, thumbnails, settings, logger)` | Thêm tham số `DataStore<Preferences>` | `DefaultEditorRepositoryTest.newRepository()` | Cập nhật phần dựng (thêm DataStore trong thư mục tạm của test), không đổi câu khẳng định nào (ADR-0029, quyết định 2) |
| `readyState(...)` và `EditorScreen(...)` trong test | Thêm tham số có mặc định | Mọi test dùng chúng | Không đổi: tham số mới có mặc định |

## 4. Kiểm thử

Khung rỗng của bước 3: lớp, hàm và tham số mới có chữ ký đúng; `BrushKind` đủ 8 giá trị; `profile()` trả hồ sơ của Pencil cho mọi cọ; `reachPx()` trả `sizePx / 2`; `stabilize` trả danh sách vào; `pointerPressure` trả `pressure`; `StrokeRasterizer` vẽ như hiện nay và bỏ qua trường mới; `commitEraseAll` và `colorAt` trả `null`; hàm mới của ViewModel rỗng; `brushPressure` của kho thật phát map rỗng, `setBrushPressure` không làm gì; `EditorSheetHost` không vẽ gì; chuỗi và biểu tượng đã có.

Dữ liệu chung. `BrushesTest`, `EraserTest`: `@GraphicsMode(NATIVE)`, khung 200 x 400 hai layer như `StrokeStepTest`, mực `INK = 0xFF2F6FE0`; `across(spec)` là nét từ (20, 100) tới (180, 100) qua (100, 100), lực 1; `inked()` là khung mà cả hai layer đã có nét Pencil 8 dọc x = 60 từ y = 20 tới 380. `EditorToolsTest`: dựng ViewModel như `EditorUndoTest` (`MainDispatcherRule`, `runTest`, canvas 1080 x 1920), `line()` từ (100, 100) tới (300, 300) qua (200, 200).

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-2, tiêu chí 1: bảng "Brush" đủ phần | Compose UI test | `EditorSheetsTest.brushSheet_hasEightBrushesThreeSlidersAndSwitch`: `readyState(sheet = BRUSH)`; có đúng 8 node `editor_brush_<cọ>` với chữ "Pencil", "Ink", "Marker", "Airbrush", "Soft", "Pixel", "Calligraphy", "Chalk" theo thứ tự trái sang phải, trên xuống dưới; có `editor_slider_size` ("Size", "8 px"), `editor_slider_opacity` ("Opacity", "100%"), `editor_slider_stabilizer` ("Stabilizer", "30%"), `editor_pressure` ("Pressure from stylus", bật). Đối chứng trong test: `sheet = null` thì không node `editor_sheet` nào |
| KB-2, tiêu chí 1: chạm lại công cụ | Compose UI test | `EditorSheetsTest.toolAgain_callsOnToolAgain`: chạm `editor_tool_brush` đang chọn: `toolAgain == [BRUSH]`, `tools` rỗng, `comingSoonCalls == 0`; với `tool = ERASER`, chạm `editor_tool_eraser`: `toolAgain == [BRUSH, ERASER]`; với `tool = FILL`, chạm `editor_tool_fill`: `toolAgain == [BRUSH, ERASER, FILL]`, `comingSoonCalls` vẫn 0 (màn không trạng thái chỉ báo lên, ViewModel quyết) |
| Công cụ chưa làm vẫn báo "Coming soon" trên màn thật (ý định cũ của `notBuiltControls_callComingSoon`) | Compose UI test (`EditorRouteTest`) | `EditorRouteTest.toolAgain_notBuiltTool_showsComingSoon`: chạm `editor_tool_fill` hai lần: có chữ "Coming soon", không có node `editor_sheet`. Đối chứng trong test: sau lần chạm đầu chưa có chữ đó |
| Ghi lực bút lỗi báo trên màn thật | Compose UI test (`EditorRouteTest`) | `EditorRouteTest.settingNotSaved_showsMessage`: kho giả `pressureWriteFails = true`; mở bảng "Brush", chạm `editor_pressure`: có chữ "Couldn't save this setting.", công tắc ở trạng thái tắt. Đối chứng: `pressureWriteFails = false` thì không có chữ đó |
| KB-2, tiêu chí 1 và 8: ViewModel mở bảng | Unit test ViewModel | `EditorToolsTest.toolAgain_opensSheetOfBrushAndEraser`: `onToolAgain(BRUSH)`: `sheet == BRUSH`; `onSheetDismiss()`: `null`; `onToolClick(ERASER)`, `onToolAgain(ERASER)`: `sheet == ERASER`; `onToolClick(FILL)`: `sheet == null`; `onToolAgain(FILL)`: `sheet == null` và hiệu ứng đúng `[ComingSoon]` |
| KB-2, tiêu chí 1: chọn cọ, đổi cỡ | Unit test ViewModel | `EditorToolsTest.brushSettings_changeAndClamp`: `onBrushClick(INK)`: `brush.kind == INK`, log `info` "Brush: INK"; `onBrushSizeChange(40)`: 40; `onBrushSizeChange(0)`: 1; `onBrushSizeChange(500)`: 100; `onOpacityChange(0)`: 1; `onStabilizerChange(101)`: 100; `onStabilizerChange(-1)`: 0 |
| KB-2, tiêu chí 2: nét theo cọ, cỡ, độ mờ, màu | Unit test ViewModel | `EditorToolsTest.stroke_usesChosenBrushSizeOpacityColor`: `onColorClick(0xFFE5484D)`, `onBrushSizeChange(20)`, `onOpacityChange(50)`; `strokeSpec()` là `BrushSpec(PENCIL, 20f, 0xFFE5484D, 50, stabilizerPercent = 30, pressure = true)`; `onStroke` với nét dùng thông số đó: điểm (200, 200) của ô có màu đỏ `E5484D` với alpha trong khoảng 126 tới 129; điểm (200, 211) cách tâm nét 7,8 điểm ảnh (trong nửa bề rộng 10) có alpha khác 0. Đối chứng trong test: trước các lần đổi, `strokeSpec()` bằng `EditorBrushDefaults.pencil(background)` cộng `stabilizerPercent = 30, pressure = true` |
| KB-2, tiêu chí 2: mỗi cọ cho nét khác nhau | Unit test Robolectric `NATIVE` | `BrushesTest.everyBrush_drawsItsOwnShape`: với từng cọ, cỡ 24, `across(spec)` trên ô trống; đo alpha tại tâm (100, 100), tại mép danh nghĩa (100, 111) và ngoài mép (100, 118). Pencil, Ink: 255, 255, 0. Marker: tâm 153 (cộng trừ 1), ngoài mép 0. Airbrush: tâm trong 60 tới 100, ngoài mép trong 1 tới 60. Soft: tâm 255, ngoài mép trong 1 tới 254. Pixel: mọi điểm ảnh của ô có alpha 0 hoặc 255. Calligraphy (vẽ riêng hai nét chéo, vì ngòi nghiêng 45 độ cho nét ngang và nét dọc dày bằng nhau): nét từ (20, 20) tới (180, 180) mỏng hơn nét từ (180, 20) tới (20, 180) ít nhất 8 điểm ảnh, đo số điểm ảnh có alpha khác 0 trên hàng y = 100. Chalk: dọc y = 100 có ít nhất hai giá trị alpha khác nhau lớn hơn 0. Đối chứng: tám ảnh đôi một không `sameAs` nhau (trên khung rỗng mọi cọ là Pencil nên đỏ ở đây) |
| KB-2, tiêu chí 2: vẽ lại cho đúng điểm ảnh cũ | Unit test Robolectric `NATIVE` | `BrushesTest.everyBrush_undoRestores_redoRepeats`: với từng cọ (cỡ 24, độ mờ 60, lực bật, điểm có lực 0,2 tới 1) trên `inked()`: chép `before`; `commitStep`; chép `after` (khác `before`); `undo`: ô `sameAs` `before`; `redo`: ô `sameAs` `after`. Test này đỏ khi `bounds` thiếu phần mép mờ (vùng chép nhỏ hơn vùng nét chạm) |
| KB-2, tiêu chí 2: vùng nét đủ rộng | Unit test | `BrushesTest.reach_coversBlurAndNib`: Pencil 8: `reachPx() == 4f`; Soft 24: `24f` (12 cộng 2 × 6); Airbrush 24: `36f` (12 cộng 2 × 12); Calligraphy 24 và Marker 24: `12f * 1.42f` (sai số 0,01); tẩy 24 cứng: `12f`; tẩy 24 với `softnessPercent = 50`: `24f`. `bounds_addsPatchMargin`: nét Soft 24 một điểm tại (100, 100) trên khung 200 x 400 có `bounds == Rect(74, 74, 126, 126)` (24 cộng `PATCH_MARGIN_PX` 2); Pencil 8 cùng điểm: `Rect(94, 94, 106, 106)`. `BrushesTest.softStroke_nothingOutsideBounds`: vẽ Airbrush 40 vào ô trống; mọi điểm ảnh ngoài `stroke.bounds(200, 400)` có alpha 0; đối chứng: có điểm ảnh alpha lớn hơn 0 nằm ngoài hộp `sizePx / 2` quanh các điểm |
| KB-2, tiêu chí 3: hai ngón không vẽ, không tẩy, không hút | Compose UI test | `EditorCanvasGestureTest.secondFinger_dropsStroke` có sẵn (cọ). Mới: `eraser_secondFinger_dropsStroke` (công cụ tẩy: hai ngón thì `strokes` rỗng, canvas dời hơn 50 px) và `eyedropper_twoFingers_noPick` (`eyedropper = true`: `picks` rỗng). Đối chứng trong từng test: một ngón sau đó cho đúng một nét tẩy, một lần hút |
| KB-2, tiêu chí 4: lực bút đổi độ dày | Unit test Robolectric `NATIVE` | `BrushesTest.pressure_changesWidthOnlyWhenOn`: Ink 24, nét ngang y = 100, điểm cách nhau 10 từ x = 20 tới 180, các điểm x dưới 100 có lực 0,2, từ 100 trở đi lực 1, `stabilizerPercent = 0`. `pressure = true`: (50, 110) alpha 0 (bề rộng ở đó là 24 × 0,32, nửa bề rộng dưới 4) và (150, 110) alpha 255. `pressure = false`: cả hai điểm alpha 255 |
| KB-2, tiêu chí 4: chỉ bút mới có lực | Unit test | `BrushesTest.pointerPressure_onlyStylus`: `pointerPressure(stylus = false, 0.3f) == 1f`; `pointerPressure(true, 0.3f) == 0.3f`; `pointerPressure(true, 1.7f) == 1f` |
| KB-2, tiêu chí 4: công tắc chỉnh riêng cọ đang chọn và thắng Cài đặt | Unit test ViewModel | `EditorToolsTest.pressureSwitch_overridesDefaultForThatBrushOnly`: kho giả `stylusDefault = true`; `onBrushClick(INK)`, `onPressureChange(false)`: `pressureOn` sai, `pressureWrites == [(INK, false)]`; `onBrushClick(PENCIL)`: `pressureOn` đúng; đổi `stylusDefault` thành `false`: Pencil thành sai; `onBrushClick(INK)`, `onPressureChange(true)`: đúng dù mặc định sai; `strokeSpec().pressure` đi theo `pressureOn` ở từng bước |
| KB-2, tiêu chí 5: chưa chỉnh thì theo Cài đặt | Unit test ViewModel | `EditorToolsTest.pressureSwitch_followsSettingsUntilTuned`: `stylusDefault = false` từ đầu: `pressureOn` sai với cả 8 cọ; đổi thành `true` khi màn đang mở: `pressureOn` đúng (theo dõi luồng, không đọc một lần). Đối chứng: `pressureOverrides = mapOf(INK to false)` thì Ink sai trong khi mặc định đúng |
| KB-2, tiêu chí 4, 5: lưu trên máy | Unit test Robolectric | `DefaultEditorRepositoryTest.brushPressure_readsBackInNewRepository`: DataStore thật trong thư mục tạm; mới: `brushPressure.first()` rỗng; `setBrushPressure(INK, false)`, `setBrushPressure(CHALK, true)`; kho mới trên cùng tệp: `mapOf(INK to false, CHALK to true)`; tệp có khóa `editor_brush_pressure_ink`. `stylusPressureDefault_followsSettings`: `settings.setStylusPressure(false)` thì luồng phát `false`; đối chứng: trước đó `true` |
| Ghi lực bút lỗi | Unit test ViewModel | `EditorToolsTest.pressureWriteFails_keepsValueAndReports`: `pressureWriteFails = true`; `onPressureChange(false)`: `pressureOn` sai (giữ trong phiên), hiệu ứng đúng `[SettingNotSaved]`, log `warn` "Pressure: not saved". Đối chứng: lần ghi được thì không hiệu ứng nào. Câu so loại lỗi: kho giả ném `IOException`, test không so đối tượng lỗi. Thêm trường hợp cọ đã có khóa lưu: `pressureOverrides = mapOf(INK to true)`, `pressureWriteFails = true`, chọn Ink, `onPressureChange(false)`: `pressureOn` sai và `strokeSpec().pressure` sai (giá trị trong phiên thắng giá trị đã lưu) |
| Hai lần bật tắt lực bút liền nhau | Unit test ViewModel | `EditorToolsTest.pressureToggledTwiceQuickly_writesInOrder`: kho giả giữ lần ghi (`holdPressureWrite()`); chọn Ink, `onPressureChange(false)` rồi `onPressureChange(true)`: `pressureOn` đúng ngay; `releasePressureWrite()`: `pressureWrites == [(INK, false), (INK, true)]`, `pressureOn` đúng |
| KB-2, tiêu chí 6: chống rung | Unit test | `BrushesTest.stabilizer_reducesTurning`: nét zíc zắc 21 điểm, x từ 0 tới 200 cách 10, y xen kẽ 95 và 105; `turning(points)` là tổng góc đổi hướng. `stabilize(p, 0) == p`; `turning` ở 30 nhỏ hơn ở 0, ở 100 nhỏ hơn ở 30 và nhỏ hơn một nửa ở 0; điểm đầu và cuối của mọi kết quả bằng điểm đầu và cuối của `p`; số điểm không đổi; lực của từng điểm giữ nguyên |
| KB-2, tiêu chí 6: chống rung vào nét | Unit test Robolectric `NATIVE` | `BrushesTest.stabilizer_changesDrawnStroke`: nét zíc zắc 17 điểm, x từ 20 tới 180 cách 10, y là 70 ở điểm thứ tự chẵn (từ 0) và 130 ở điểm lẻ, Pencil 4, lực tắt. Nét không đi qua các điểm giữa (code hiện có vẽ `quadTo(điểm, trung điểm)`), nên đo ở đỉnh của đường cong: với `stabilizerPercent = 0`, (100, 85) có alpha 255 (điểm thứ 8 là (100, 70), hai trung điểm kề nó ở y = 100, đỉnh cong ở y = 85); với 100, (100, 85) có alpha 0 (nét đã làm mượt đi qua quanh (100, 95), cách 10 điểm ảnh). Hai số này suy từ code và công thức của `stabilize`, chưa chạy thử (mục 4.1) |
| KB-2, tiêu chí 7: tẩy xóa trên layer đang chọn | Unit test Robolectric `NATIVE` | `EraserTest.erase_clearsUnderStrokeOnSelectedLayerOnly`: `inked()`, `commitStep(top, across(tẩy 24))`: layer trên (60, 100) là 0, (60, 200) là `INK`; layer dưới `sameAs` bản chép trước đó, `edited` của nó sai; `edited` của layer trên đúng |
| KB-2, tiêu chí 7: tẩy hoàn tác được | Unit test Robolectric `NATIVE` | `EraserTest.erase_undoBringsInkBack`: như trên; `step.undo(frame)`: layer trên `sameAs` bản trước khi tẩy; `redo`: (60, 100) lại là 0 |
| KB-2, tiêu chí 7: tẩy ô trống | Unit test Robolectric `NATIVE` | `EraserTest.erase_emptyCell_nothing`: ô `bitmap == null`: `commitStep` trả `null`, `bitmap` vẫn `null`, `edited` sai. Đối chứng: cùng nét với cọ thì có bước |
| KB-2, tiêu chí 7: qua ViewModel | Unit test ViewModel | `EditorToolsTest.eraser_erasesStroke_isOneUndoStep_marksUnsaved`: `onStroke(line())` bằng cọ, `advanceTimeBy(25_001)` (đã lưu, `SAVED`); `onToolClick(ERASER)`, `onStroke` nét tẩy cỡ 24 qua (200, 200): điểm đó trong suốt, `saveStatus == UNSAVED`, `canUndo` đúng, `markCalls` vẫn 1, log `debug` "Erase: points=3 layers=1"; `onUndoClick()`: (200, 200) lại là mực |
| KB-2, tiêu chí 8: bảng "Eraser" | Compose UI test | `EditorSheetsTest.eraserSheet_hasSizeSoftnessAndAllLayers`: `readyState(tool = ERASER, sheet = ERASER)`: "Eraser", `editor_slider_size` "24 px", `editor_slider_softness` "0%", `editor_erase_all` tắt với "Erase on all layers" và "Off erases only the selected layer."; chạm công tắc: `eraseAllChanges == [true]` |
| KB-2, tiêu chí 8: tẩy mọi layer | Unit test Robolectric `NATIVE` | `EraserTest.eraseAll_clearsEveryVisibleLayer_oneStep`: `inked()` thêm layer thứ ba ẩn có mực; `commitEraseAll(across(tẩy 24))`: hai layer hiện có (60, 100) là 0; layer ẩn `sameAs` bản trước; `step.undo(frame)`: cả hai layer `sameAs` bản trước; `redo`: lại là 0. `eraseAll_nothingToErase_null`: mọi ô trống thì `null`. Đối chứng: `commitStep(top, ...)` chỉ đổi layer trên |
| KB-2, tiêu chí 8: qua ViewModel | Unit test ViewModel | `EditorToolsTest.eraseAllLayers_usesMultiLayerStep`: dự án hai layer đều có nét; `onEraseAllLayersChange(true)`; nét tẩy: cả hai ô trong suốt tại (200, 200), log "Erase: points=3 layers=2"; một lần `onUndoClick()` trả cả hai |
| KB-2, tiêu chí 8: độ mềm | Unit test Robolectric `NATIVE` | `EraserTest.softness_softensEdge`: ô tô đặc `INK`; tẩy 24, `softnessPercent = 50`: tâm (100, 100) alpha 0, ngoài mép (100, 118) alpha trong 1 tới 254, xa (100, 140) alpha 255; `softnessPercent = 0`: (100, 118) alpha 255 |
| KB-2, tiêu chí 8: tẩy mềm hoàn tác đúng điểm ảnh | Unit test Robolectric `NATIVE` | `EraserTest.softErase_undoRestoresExactly`: ô tô đặc `INK`, chép `before`; nét tẩy cỡ 100, `softnessPercent = 100`, từ (60, 200) tới (140, 200); `commitStep`; mọi điểm ảnh ngoài `stroke.bounds(200, 400)` bằng `before`; `undo`: ô `sameAs` `before`. Đỏ khi `reachPx()` quên mép mờ của tẩy. Đối chứng: sau `commitStep`, (100, 200) có alpha 0 |
| KB-2, tiêu chí 8: nét tẩy mọi layer đang kéo | Unit test Robolectric `NATIVE` | `EraserTest.liveEraseAll_showsBackground`: `inked()` trên nền trắng, thêm layer thứ ba ẩn có mực tại x = 60; `frame.draw(canvas, top, live = across(tẩy 24), eraseLayers = hai layer hiện)`: (60, 100) là trắng (cả hai layer bị tẩy, nền hiện ra, layer ẩn không hiện), (60, 200) là `INK`. Đối chứng: `eraseLayers` rỗng thì (60, 100) là `INK` của layer dưới |
| KB-2, tiêu chí 8: tự lưu ghi mọi ô bị tẩy | Unit test ViewModel | `EditorToolsTest.eraseAllLayers_autosaveWritesBothCells`: dự án hai layer đều có nét đã lưu; `onEraseAllLayersChange(true)`, nét tẩy qua (200, 200), `advanceTimeBy(25_001)`: `saves.last()` của khung 1 có đủ hai `LayerId`, PNG của từng ô giải mã ra có alpha 0 tại (200, 200); `saveStatus == SAVED` |
| KB-2, tiêu chí 7: nét tẩy đang kéo không khoét nền | Unit test Robolectric `NATIVE` | `EraserTest.liveErase_showsLayerBelow`: `inked()` trên nền trắng, layer dưới có thêm vệt đỏ ngang y = 100; `frame.draw(canvas, top, live = across(tẩy 24))`: (60, 100) là đỏ (layer dưới hiện ra), (100, 100) là đỏ, (60, 200) là `INK`, (10, 10) là trắng; không điểm nào trong suốt hay đen |
| KB-2, tiêu chí 9: bảng "Color" | Compose UI test | `EditorSheetsTest.colorSheet_twelveSwatchesAndOpacity`: `readyState(sheet = COLOR, brush = BrushSettings(argb = 0xFF3E9BF5))`: 12 node `editor_swatch_0` tới `editor_swatch_11`, đúng một node `selected` là `editor_swatch_8`; có `editor_slider_opacity` "100%" và dòng mẹo; chạm `editor_swatch_2`: `colors == [0xFFE5484D]`. Vẽ cửa sổ ra `Bitmap`: tâm ô 2 có màu `E5484D`, tâm ô 8 có màu `3E9BF5`. `colorSheet_noSwatchSelectedBeforePick`: `argb = null` thì không ô nào `selected` |
| KB-2, tiêu chí 9: ô màu cột phải | Compose UI test | `EditorSheetsTest.optionsColumn_followsState`: `argb = 0xFFE5484D`, cỡ 40: điểm ảnh giữa `editor_color` là `E5484D`, `editor_size` có chữ "40"; công cụ tẩy cỡ 24: chữ "24". Chạm `editor_color`: `sheets == [COLOR]`; `editor_size`: thêm `BRUSH` (tẩy thì `ERASER`); `editor_opacity`: thêm `COLOR`. Đối chứng: `argb = null` thì điểm ảnh là màu `secondary` của theme |
| KB-2, tiêu chí 9: ViewModel | Unit test ViewModel | `EditorToolsTest.colorClick_setsColor_opacityShared`: `onSheetOpen(COLOR)`, `onColorClick(0xFF30A46C)`: `brush.argb` đúng, bảng vẫn mở; `onOpacityChange(40)`: `brush.opacityPercent == 40` |
| KB-2, tiêu chí 10: màu tại điểm | Unit test Robolectric `NATIVE` | `EraserTest.colorAt_seesBackgroundAndVisibleLayers`: `inked()`: `colorAt(60, 200) == INK`; `colorAt(10, 10) == Color.WHITE`; layer trên có nét đỏ 50% chồng lên: màu trả về có alpha 255; layer ẩn có nét đỏ tại (150, 300): vẫn trắng; `colorAt(-1, 5)`, `colorAt(200, 5)` là `null` |
| KB-2, tiêu chí 10: hút màu qua ViewModel | Unit test ViewModel | `EditorToolsTest.eyedropper_picksColorThenLeavesMode`: vẽ nét đỏ qua (200, 200); `onColorClick(xanh lá)`; `onSheetOpen(MORE)`, `onEyedropperClick()`: `sheet == null`, `eyedropper` đúng; `onColorPick(khung 1, 1500, 5000)` (ngoài canvas): màu không đổi, `eyedropper` vẫn đúng; `onColorPick(khung 2, 200, 200)` (không phải khung đang mở): không đổi; `onColorPick(khung 1, 200, 200)`: `brush.argb == 0xFFE5484D`, `eyedropper` sai, log "Color: picked" không chứa mã màu; `onToolClick(ERASER)` khi đang hút: `eyedropper` sai |
| KB-2, tiêu chí 10: menu và canvas | Compose UI test | `EditorSheetsTest.moreMenu_hasEyedropper`: `sheet = MORE`: "Eyedropper", "Pick a color from the canvas"; chạm: `eyedropperClicks == 1`. `EditorCanvasGestureTest.eyedropper_tapPicks_noStroke`: `eyedropper = true`, chạm canvas tại (540, 960): `picks` có một phần tử cách (540, 960) dưới 1 điểm ảnh, `strokes` rỗng |
| Menu "thêm" theo số liệu thiết kế | Compose UI test `NATIVE`, khung 411 × 891 | `EditorSheetsTest.moreMenu_matchesDesignNumbers`: `sheet = MORE`: `editor_more_menu` rộng 296 dp, mép trái cách mép màn 64 dp; `editor_eyedropper` 296 × 58 dp (cộng trừ 1); vẽ cửa sổ ra `Bitmap`: điểm ảnh trong dòng, cách mép trái dòng 6 dp và giữa chiều cao, là màu `surfaceContainer` của theme; điểm ảnh ở lề trên của thẻ (4 dp dưới mép trên thẻ, giữa bề rộng) là `surfaceContainerHigh` |
| Menu "thêm" đóng đúng cách | Compose UI test | `EditorSheetsTest.moreMenu_tapOutside_dismisses_noStroke`: `sheet = MORE`, chạm giữa canvas: `dismissCalls == 1`, `strokes` rỗng, `picks` rỗng; chạm `editor_more` khi menu mở: `dismissCalls == 2`, `sheets` rỗng. `EditorRouteTest.back_closesSheetFirst` (dưới) có thêm trường hợp menu "thêm". Đối chứng: `sheet = null` thì chạm canvas cho một nét |
| KB-2, tiêu chí 2, 7, 10 trên màn thật | Compose UI test (`EditorRouteTest`, ViewModel thật, kho giả) | `EditorRouteTest.brushSheet_pickInk_drawThenErase`: chạm `editor_tool_brush` hai lần: có `editor_sheet`; chạm `editor_brush_ink`, đóng bảng; `drawStroke()`: màu tại `onScreen(540, 960)` là `INK`; chạm `editor_tool_eraser`, kéo cùng đường: màu là `WHITE`. `eyedropper_fromMoreMenu_setsSwatch`: vẽ nét, chọn ô màu đỏ trong bảng "Color", chạm `editor_more`, "Eyedropper", chạm canvas tại nét: điểm ảnh giữa `editor_color` là `INK` |
| Back đóng bảng trước | Compose UI test | `EditorRouteTest.back_closesSheetFirst`: mở bảng "Brush", Back của máy: không còn `editor_sheet`, `backCalls == 0`; Back lần nữa: `backCalls == 1`. Cùng vậy khi đang hút màu |
| KB-1, trường hợp đặc biệt: giữ sau khi dựng lại | Compose UI test và unit test | `EditorRouteTest.recreate_keepsBrushColorAndSheet`: chọn Ink, cỡ qua `setProgress`, màu đỏ, mở bảng "Color"; `scenario.recreate()`: bảng "Color" còn mở, `editor_swatch_2` `selected`. `EditorToolsTest.newViewModel_sameSavedState_keepsToolSettings`: ViewModel mới trên cùng `SavedStateHandle` giữ `brush`, `eraser`, `sheet`; `eyedropper` sai. Đối chứng: `SavedStateHandle` mới cho mặc định |
| KB-1, tiêu chí 5: bảng ở màn thấp | Compose UI test, khung 360 × 640 | `EditorSheetsTest.small_brushSheetScrollsToSwitch_closeVisible`: bảng không cao quá vùng dưới thanh tiêu đề; `editor_sheet_close` nằm trọn trong màn; `editor_pressure` sau `performScrollTo()` nằm trọn trong vùng thấy được của bảng và chạm được (`pressureChanges == [false]`) |
| Vùng chạm | Compose UI test `NATIVE` | `EditorSheetsTest.touchTargets_atLeast48dp`: `editor_sheet_close`, từng `editor_brush_<cọ>`, từng `editor_slider_*`, `editor_pressure`, `editor_erase_all`, từng `editor_swatch_<n>`, `editor_eyedropper`: rộng và cao ít nhất 48 dp; các ô cọ không chồng nhau |
| Thanh trượt | Compose UI test | `EditorSheetsTest.slider_setProgressAndDrag`: `performSemanticsAction(SetProgress) { it(40f) }` trên `editor_slider_size`: `sizeChanges == [40]`; kéo ngang từ mép trái tới giữa: giá trị cuối trong 49 tới 52; chạm mép phải: 100 |
| Số liệu bảng theo thiết kế | Compose UI test `NATIVE`, khung 411 × 891 | `EditorSheetsTest.brushSheet_matchesDesignNumbers`: `editor_sheet` cao 492 dp (cộng trừ 1; thiết kế 496, trừ 4 dp vì ô cọ đang chọn không cao hơn ô khác, câu hỏi 7), đáy trùng đáy màn; tiêu đề cách mép trái 24; lưới cọ: ô đầu cách trái 24, ô cao 62, hai ô cạnh nhau cách 8; thanh "Size" cao 48, cách lưới 16; công tắc rộng 52, cao 32. `eraserSheet_height290`, `colorSheet_height316` (cộng trừ 1) |
| Chữ không bị cắt | Compose UI test `NATIVE` | `EditorSheetsTest.labels_notCut`: qua `GetTextLayoutResult`, "Calligraphy" (ô 84 dp), "Pressure from stylus", "Off erases only the selected layer.", dòng mẹo của bảng màu: không dòng nào `isLineEllipsized`, `getLineRight` không vượt bề rộng node; lặp lại với `vi` |
| Giao diện bảng cọ | Screenshot test, khung `en-w411dp-h891dp-xxhdpi` | `EditorScreenScreenshotTest.toolBrush_light`, `toolBrush_dark`: `captureRoboImage("src/test/screenshots/EditorScreen_tool-brush_light.png")` và `captureRoboImage("src/test/screenshots/EditorScreen_tool-brush_dark.png")`; trạng thái: `sheet = BRUSH`, `brush.kind = INK`, cỡ 8, 100%, 30%, lực bật |
| Giao diện bảng tẩy | Screenshot test, khung `en-w411dp-h891dp-xxhdpi` | `toolEraser_light`, `toolEraser_dark`: `captureRoboImage("src/test/screenshots/EditorScreen_tool-eraser_light.png")` và `captureRoboImage("src/test/screenshots/EditorScreen_tool-eraser_dark.png")`; `tool = ERASER, sheet = ERASER`, mặc định |
| Giao diện bảng màu | Screenshot test, khung `en-w411dp-h891dp-xxhdpi` | `colorPicker_light`, `colorPicker_dark`: `captureRoboImage("src/test/screenshots/EditorScreen_color-picker_light.png")` và `captureRoboImage("src/test/screenshots/EditorScreen_color-picker_dark.png")`; `sheet = COLOR`, `argb = 0xFF3E9BF5` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `toolBrush_small`: `captureRoboImage("src/test/screenshots/EditorScreen_tool-brush_small.png")`, bảng "Brush" mở (bảng cao nhất) |
| Màn gập mở ra | Không có test | Thiết kế chỉ có ảnh `_unfolded` cho trạng thái `drawing`, thuộc T-041 |
| Đúng thiết kế | Screenshot test cùng tên với từng ảnh thiết kế, `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế | Sáu ảnh ở ba dòng trên. Chỗ biết trước sẽ lệch, ghi vào mô tả PR: ảnh thiết kế có dải quảng cáo, tên "Bouncing ball" và hình trên canvas, test dùng `readyState` như `drawingNoAd`; phần đã chọn của thanh trượt trên thiết kế không theo giá trị (cả ba thanh đều 110 dp); ô cọ đang chọn cùng cỡ ô khác; ô màu cột phải của bảng màu (câu hỏi 5) |
| Ảnh thiết kế của ticket khác (T-018): `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark` | Screenshot test | Đã có, plan không đổi |
| Ảnh thiết kế của ticket khác (T-023): `EditorScreen_brush-locked_light`, `EditorScreen_brush-locked_dark` | Screenshot test | T-023 vẽ |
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
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `EditorSheetsTest.texts_matchDesignTable`: so `stringResource` với chữ trong bảng chữ của `design/README.md`: "Brush", 8 tên cọ, "Size", "Opacity", "Stabilizer", "Pressure from stylus", "Eraser", "Softness", "Erase on all layers", "Off erases only the selected layer.", "Color", "Tip: use the eyedropper in the More menu to pick a color from the canvas.", "Eyedropper", "Pick a color from the canvas"; số: `"%1$d px"`, `"%1$d%%"` (`translatable="false"`) |
| Bản tiếng Việt không ngược nghĩa | Unit test Robolectric, `@Config(qualifiers = "vi")` | `EditorSheetsTest.vi_sliderWordsKeepTheirDirection`: "Opacity" là "Độ đậm" (đã có; 100% là đặc nhất) và không chứa "trong suốt"; "Softness" là "Độ mềm" (100% là mép mềm nhất) và không chứa "cứng"; "Stabilizer" là "Chống rung" (100% là mượt nhất); "Size" là "Cỡ" |
| Bảng mở được trên máy ảo | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-022-bang-co-tay-mau.txt`) | Mở app như `T-011-tao-du-an.txt` tới `wait id=editor_canvas`; `tap id=editor_tool_brush`; `wait id=editor_sheet 10`; `expect text="Pressure from stylus"`; `count idp=editor_brush_ 8`; `shot brush`; `tap id=editor_sheet_close`; `tap id=editor_tool_eraser`; `tap id=editor_tool_eraser`; `wait text="Erase on all layers" 10`; `shot eraser`; `back`; `wait id=editor_canvas 10`; `tap id=editor_color`; `wait id=editor_swatch_0 10`; `count idp=editor_swatch_ 12`; `shot color`; `tap id=editor_sheet_close`; `tap id=editor_more`; `wait id=editor_eyedropper 10`; `shot more`. Phiên chạy `scripts/device-scenario.py check app/src/deviceScenarios/T-022-bang-co-tay-mau.txt` |
| KB-2, tiêu chí 4 trên bút thật | Kiểm tra thủ công (máy thật: khác, cần bút cảm ứng lực thật; test chỉ sinh con trỏ kiểu ngón) | Bản staging, máy có bút: chọn Ink, bật "Pressure from stylus", vẽ nhấn nhẹ rồi mạnh: nét mỏng rồi dày; tắt: nét đều; vẽ bằng ngón khi bật: nét đều. Đóng hẳn app, mở lại: công tắc của Ink giữ giá trị, cọ khác theo Cài đặt. Tì lòng bàn tay khi vẽ bằng bút, ghi lại điều thấy (câu hỏi 8) |
| KB-2, tiêu chí 2, 6, 7 bằng mắt trên máy | Kiểm tra thủ công (máy thật: FPS, khung hình) | Dự án 1080p: vẽ một nét dài bằng từng cọ ở cỡ 100; Airbrush và Soft không giật; tẩy cỡ 100 với "Erase on all layers" trên 1 layer theo kịp ngón; kéo "Stabilizer" lên 100% và vẽ vòng tròn nhanh: nét mượt, kết thúc dưới ngón |
| Nét mờ đang kéo trên Android 8 (API 26, 27) | Kiểm tra thủ công (máy thật: khác, canvas tăng tốc phần cứng của Android 8.0 và 8.1 có thể bỏ `MaskFilter` khi vẽ path; Robolectric vẽ trên `Bitmap` nên không thấy) | Máy hay emulator API 26 hoặc 27, bản staging: kéo một nét Airbrush cỡ 60, một nét Soft cỡ 60, một nét tẩy cỡ 60 với "Softness" 100%. Trong lúc kéo mép nét phải mờ như sau khi nhấc ngón; nét không đổi hình lúc nhấc ngón. Lệch thì ghi phản hồi (câu hỏi 12) |
| Ảnh chuẩn mới đúng ý | Kiểm tra thủ công (người: xem ảnh chuẩn và ảnh so sánh) | Mở 7 ảnh mới và 6 ảnh `_compare.png` trong `design/review/`: bảng đúng chỗ, đúng chữ, không đè nút nào của thanh tiêu đề; ảnh `_small` thấy nút "close" |

Đường tới `commitStep` và `commitEraseAll`: chỉ `EditorViewModel.commitStroke` (từ `onStroke`, gồm cả nét chờ sau hoàn tác), `StrokeStep.redo` và `MultiLayerStep.redo`. Đường tới thông số nét: chỉ `Ready.strokeSpec()`. Các test trên đi qua từng đường.

Ghi ảnh chuẩn: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có 7 ảnh mới; ảnh có sẵn nào đổi thì `git checkout -- <ảnh>` và xem mục 7.

Chưa có lần đối chứng hay đột biến nào được chạy khi viết plan, vì code của plan chưa có; các bước đối chứng nằm trong từng test ở bảng trên. Phiên chạy từng test mới trên khung rỗng và ghi vào nhật ký test nào đỏ vì đâu.

**Ngoại lệ viết test trước:** chuỗi và 9 biểu tượng (tài nguyên); tệp kịch bản emulator (chạy ở `device-session` cuối phiên, không "thất bại trước" được); ảnh `_compare.png` và `summary.md` do `design-compare.sh` sinh; bảy ảnh chuẩn (ghi sau khi có giao diện); phần nối `EditorRoute` với ViewModel được `EditorRouteTest` kiểm nên không là ngoại lệ.

### 4.1. Chạy thử

- **Đã chạy thử:** các kỹ thuật vẽ lần đầu dùng trong dự án và khóa DataStore từ module editor, bằng một test tạm không commit `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/BrushTrialTest.kt` (7 test, `@GraphicsMode(NATIVE)`), ngày 2026-12-08, trong worktree riêng tạo từ `origin/main` b3a6a92 (`git worktree add ../trial-T-022 origin/main`), đã xóa sau khi chạy (`git worktree remove --force ../trial-T-022`). Test tạm chỉ dùng lớp có sẵn (`FrameContent`, `LayerCell`, `Stroke`) và API của nền tảng; code của mục 3.1 chưa được viết.
- **Lệnh:** `export ANDROID_HOME=$HOME/android-sdk` rồi `scripts/check.sh`
- **Kết quả:** `== Cổng chất lượng: QUA`, "Test JVM: 3636 test, 0 lỗi. Ảnh screenshot: 182" (3629 test có sẵn cộng 7 test tạm; `BrushTrialTest`: 7 test, 0 lỗi), `BUILD SUCCESSFUL in 1m 46s`, một lượt, không sửa lần nào (ktlint của bộ test qua). Số đo test tạm ghi ra, khung 200 x 400, mực `FF2F6FE0`, nét ngang y = 100 rộng 24:
  - Tẩy cứng bằng `PorterDuff.Mode.CLEAR` trên ô có nét dọc x = 60: dưới tẩy (60, 100) là `0`; cạnh tẩy (60, 200) là `FF2F6FE0`; layer dưới tại (60, 100) vẫn `FF2F6FE0`.
  - Tẩy mềm (`CLEAR` cùng `BlurMaskFilter(6f, NORMAL)`) trên ô tô đặc: tâm (100, 100) `0`; mép danh nghĩa (100, 112) alpha `8D`; ngoài mép 6 điểm ảnh (100, 118) alpha `F8`; xa (100, 140) `FF2F6FE0`.
  - Cọ mép mờ (`BlurMaskFilter(6f, NORMAL)`) trên ô trống: tâm `FF2F6FE0`; (100, 112) alpha `72`; (100, 118) alpha `07`; (100, 140) `0`. Mép mờ còn tới ít nhất 18 điểm ảnh từ tâm khi nửa bề rộng là 12, nên `reachPx()` cộng `2 * bán kính mờ + 2` (26 ở đây). Ở alpha thấp màu đọc lại lệch (`07246DFF` thay cho mực `2F6FE0`) do làm tròn khi nhân alpha: test không so màu ở điểm alpha thấp, chỉ so alpha.
  - Nét tẩy đang kéo trong `canvas.saveLayer(null, null)` trên nền trắng: (60, 100) là `FFFFFFFF` (nền hiện ra, không đen, không trong suốt); (60, 200) `FF2F6FE0`; (100, 100) `FFFFFFFF`.
  - Hút màu bằng ảnh 1 x 1 và `canvas.translate(-x, -y)` qua `FrameContent.draw`: tại nét `FF2F6FE0`, tại nền `FFFFFFFF`.
  - Bề rộng theo đoạn: đoạn rộng 6 không chạm (50, 108) (`0`), đoạn rộng 24 phủ (150, 108) (`FF2F6FE0`).
  - `PreferenceDataStoreFactory`, `booleanPreferencesKey("editor_brush_pressure_ink")`, `edit`, `data.first()` biên dịch và chạy được từ bộ test của `:feature:editor`: chưa ghi thì `null`, ghi `false` đọc lại `false`.
- **Sau rà soát độc lập (2026-12-08):** không chạy thử thêm lần nào. Chưa chạy thử: hai số của `BrushesTest.stabilizer_changesDrawnStroke` ((100, 85) alpha 255 ở 0%, alpha 0 ở 100%) và các số `reachPx()`, `bounds` mới ở mục 4 (`Rect(74, 74, 126, 126)`, `Rect(94, 94, 106, 106)`); chúng suy từ `StrokeRasterizer.kt`, `StrokeStep.kt` hiện có và công thức ở mục 3.1. Chưa kiểm được: nét mờ đang kéo trên canvas tăng tốc phần cứng của API 26, 27 (câu hỏi 12).
- **Chưa chạy thử:** hình của Marker, Airbrush (tâm nét khi bán kính mờ bằng nửa cỡ), Pixel, Calligraphy, Chalk; `saveLayerAlpha` cho độ mờ; thanh trượt tự vẽ với `setProgress`; `FlowRow`; bảng nằm trong cây giao diện trên ảnh Roborazzi; con trỏ kiểu bút. Các khoảng số của Airbrush, Marker, Chalk ở mục 4 là ước lượng, chưa đo; test viết trước lệch số thì phiên chỉnh theo số đo thật và ghi vào nhật ký (ADR-0032, L4), miễn là vẫn phân biệt được các cọ. Phương án dự phòng ở mục 3.4 chưa thử (câu hỏi 9).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Đã xét: điểm 7 không chạm (chỉ `:feature:editor` và một tệp kịch bản ở `app/src/deviceScenarios/`; không sửa `:core:*`, build hay CI; `DeviceSettingsRepository.stylusPressure` và DataStore dùng chung chỉ được đọc, ghi qua giao diện có sẵn); điểm 9 không chạm (8 khóa DataStore mới, không khóa cũ nào đổi nghĩa, không chuyển dữ liệu); điểm 1, 2, 3, 4 không chạm (mục 3.3). Nếu người duyệt chọn đặt kho lực bút ở một module core (câu hỏi 2) thì chạm điểm 7.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module nhưng gần như mọi phần của nó: 3 file mới và 12 file sửa ở main, 9 biểu tượng, 4 file test mới, 7 ảnh chuẩn; giao diện `EditorRepository`, `EditorUiState.Ready`, `EditorScreen`, `BrushSpec` đều thêm thành phần |
| B. Độ rõ của yêu cầu | 2 | Spec `confirmed` và có thiết kế, nhưng còn điều ảnh hưởng cách làm mà spec không nói: lối vào hút màu thuộc menu của ticket khác chưa có plan (câu hỏi 1), hình dáng 8 cọ (câu hỏi 3), ô cỡ và ô độ mờ mở gì (câu hỏi 4), thiết kế bảng màu tự lệch nhau (câu hỏi 5) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test tự động; lực bút thật, độ mượt và tốc độ của cọ mờ cần máy thật, ảnh chuẩn cần người xem |
| D. Ảnh hưởng chéo | 2 | Không sửa ngoài module, nhưng sửa `EditorViewModel.kt`, `EditorScreen.kt`, `EditorWorkspace.kt`, `EditorCanvas.kt`, `StrokeRasterizer.kt`, `Fakes.kt` mà T-023, T-024, T-025, T-026, T-027 cũng sẽ sửa; đọc giá trị "Stylus pressure" của feature Cài đặt |
| E. Độ mới của kỹ thuật | 2 | Lần đầu trong dự án: nhiều kiểu cọ, mép mờ `BlurMaskFilter`, tẩy bằng `PorterDuff.Mode.CLEAR` trong lớp riêng, làm mượt điểm, thanh trượt tự vẽ, bảng đáy nằm trong cây giao diện. Kỹ thuật phổ biến; phần vẽ đã chạy thử (mục 4.1), phần giao diện chưa |
| **Tổng** | 9 | **Mức: Cao** |

Ticket chấm sơ bộ `low`, cỡ M. Plan ra Cao vì tổng điểm 9 (A, B, D, E đều 2), nên cần duyệt chéo; nhóm một dev thì người duyệt ghi lý do ở mục 9 (`risk-scoring.md`, mục 3). `risk-scoring.md` cũng nhắc cân nhắc tách task nhỏ hơn trước khi duyệt: xem câu hỏi 10.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không sửa file nào ngoài `:feature:editor`, trừ tệp kịch bản mới ở `app/src/deviceScenarios/`. Dùng mà không sửa: `DeviceSettingsRepository.stylusPressure` (`:core:data`), `DataStore<Preferences>` dùng chung, `Spacing`, `AppTheme`. Thêm 8 khóa `editor_brush_pressure_*` vào tệp `app_preferences`; tiền tố `editor_` chưa module nào dùng (`grep -rn '"editor_' core feature app --include=*.kt` ngoài test không có khóa DataStore nào).
- Task khác có thể xung đột:
  - T-023 (gói cọ nâng cao, phụ thuộc ticket này): thêm 4 cọ vào `BrushKind` và `profile()`, thẻ mời vào `BrushSheet` của `EditorSheets.kt`, mốc 24 giờ vào DataStore. Lưới cọ viết theo danh sách (`BrushKind.entries` lọc theo nhóm), nên T-023 thêm nhóm "nâng cao" mà không sửa lưới. Khóa lực bút theo tên cọ nên cọ mới tự có khóa. Câu trả lời câu hỏi 6 của spec (hết hạn thì lần mở sau về "Pencil") cần `open()` kiểm cọ đọc từ `SavedStateHandle`: T-023 làm.
  - T-026 (menu "thêm", thước, đối xứng): thêm 5 dòng vào `MoreMenu` của `EditorSheets.kt` và ảnh chuẩn `more-menu`; plan này để sẵn `EditorSheet.MORE` và thẻ `editor_more_menu`. Thước và đối xứng đổi điểm của nét: chèn trước `stabilize` trong `StrokeRasterizer`, hay ở `EditorCanvas`.
  - T-024 (tô), T-025 (vùng chọn, hình, chữ): đọc màu và độ mờ từ `Ready.brush`; bảng của chúng thêm giá trị vào `EditorSheet` và dùng khung bảng, `EditorSlider`, hàng công tắc của `EditorSheets.kt`. `onToolAgain` của các công cụ đó hôm nay gửi `ComingSoon`.
  - T-027 (layer): thay `activeLayerId`; "Erase on all layers" đã lọc theo `visible`, nên layer ẩn của T-027 tự được giữ. Tẩy không tạo ảnh cho ô trống, hợp với ghi chú của plan T-019 (không giải mã ô của layer ẩn).
  - T-029 (onion skin) vẽ thêm trong `FrameContent.draw`: lớp onion phải nằm ngoài lớp riêng của nét tẩy đang kéo, và `colorAt` không được hút màu của onion skin.
  - T-041 (màn gập): bảng neo ở đáy và rộng cả màn; trên màn gập mở ra có thể cần bề rộng tối đa, T-041 quyết.
  - T-059 (hình trong khung nhỏ): tẩy đổi tranh, đi theo `revision` như nét.
- Đề xuất thứ tự chạy: sau T-021 (đã merge), trước T-023 và T-026. Không chạy cùng phiên với T-024, T-025, T-027 trước ticket này, vì cùng sửa `EditorViewModel.kt`, `EditorScreen.kt`, `Fakes.kt`; nếu cùng phiên thì ticket này chạy trước.

## 7. Điều kiện dừng riêng

- Một trong bảy ảnh chuẩn có sẵn của `feature/editor` lệch thì dừng, không ghi lại: nét Pencil mặc định và bố cục màn vẽ không được đổi vì ticket này.
- Một test so điểm ảnh có sẵn của T-019, T-020, T-021 (`FrameContentTest`, `StrokeStepTest`, `EditorUndoTest`, `EditorAutosaveTest`, `DefaultEditorRepositoryTest`) đỏ vì nhánh Pencil của `StrokeRasterizer` đổi thì dừng.
- Phải sửa một module `:core:*` (thêm khóa vào `DeviceSettingsRepository`, thêm thành phần vào `:core:designsystem`, thêm màu vào `tokens.json`) để một tiêu chí đạt thì dừng: đó là điểm chặn 7 mà plan chưa nêu.
- Phải thêm đường thứ hai ghi vào ô ngoài `commitStep`, `commitEraseAll` và các bước của lịch sử, hay đổi hành vi tự lưu (`requestSave`, `saveRound`, `takeEdited`) thì dừng.
- Phải sửa `CellPatch.kt` hay `UndoHistory.kt` thì dừng (câu hỏi 6).
- Mục 3.1 chưa có `pathData` của một trong 8 glyph (`edit`, `ink_pen`, `ink_marker`, `blur_on`, `grid_on`, `history_edu`, `gesture`, `colorize`) thì dừng trước khi viết code: phiên không tự vẽ hình, không tải từ máy chủ ngoài, không thêm thư viện biểu tượng (câu hỏi 11).
- Cần dựng hơn một dòng của menu "thêm", hay cần ảnh chuẩn `more-menu`, thì dừng: đó là T-026.
- Sau khi viết xong mô hình cọ, tẩy và ViewModel (phần a và b của mục 3.1) mà phiên con đã dùng quá nửa thời gian của một lượt thì dừng theo điều kiện 6 của `risk-scoring.md` và ghi phần còn lại, không cắt bớt test để kịp.

## 8. Câu hỏi cho người duyệt

**Cần người quyết:**

1. **Lối vào hút màu khi menu "thêm" (T-026) chưa có.** Spec mục 4 ghi hút màu chọn từ menu "thêm"; menu thuộc T-026, chưa có plan, và T-022 không phụ thuộc T-026. Đề xuất của AI: T-022 dựng menu "thêm" với riêng dòng "Eyedropper" theo số liệu `more-menu`; T-026 thêm năm dòng còn lại và ảnh chuẩn `more-menu`. Phương án khác: (b) T-022 chỉ làm phần logic hút màu (`onEyedropperClick`, `onColorPick`, `colorAt`) và test, không có lối vào trên màn; tiêu chí 10 của KB-2 chỉ kiểm được trên staging sau T-026; (c) xếp T-026 trước T-022. Ghi chú của lần rà soát độc lập: phần menu không trái thiết kế hay ticket T-026, nhưng hai ticket chồng phạm vi và T-026 chưa phụ thuộc T-022. Nếu anh chọn đề xuất này thì anh sửa ticket T-026: thêm T-022 vào `depends_on`, ghi dòng "Eyedropper" và khung menu đã có từ T-022. Plan không tự sửa ticket đó.
2. **"DataStore riêng của module editor" là khóa riêng trong tệp dùng chung, hay một tệp DataStore riêng?** Ticket ghi lực bút lưu "trong DataStore riêng của module editor". Đề xuất của AI: khóa `editor_brush_pressure_<cọ>` do module editor khai báo, trong DataStore dùng chung `app_preferences`, như `:feature:onboarding` và `:feature:sample` đang làm; xử lý tệp hỏng có sẵn một chỗ ở `:core:data`. Phương án khác: tệp riêng `editor_preferences` do module editor tự tạo (cần một `@Qualifier` Hilt mới và tự xử lý tệp hỏng). Cả hai đều không chạm module core.
3. **Hình dáng 8 cọ.** Spec và thiết kế chỉ có tên và biểu tượng. Đề xuất của AI: bảng ở mục 3.1 (Pencil như hiện nay; Ink nhọn theo lực; Marker đầu vuông, đậm 60%; Airbrush mờ rộng, đậm 35%; Soft mép mềm; Pixel không khử răng cưa; Calligraphy ngòi dẹt 45 độ; Chalk đậm nhạt theo đoạn). Anh muốn cọ nào khác đi thì ghi ở mục 9; chỉnh số trong `profile()` sau này không đổi cấu trúc.
4. **Ô cỡ và ô độ mờ ở cột phải mở gì?** Thiết kế không có bảng riêng cho hai ô này. Đề xuất của AI: ô cỡ mở bảng của công cụ đang chọn ("Eraser" khi là tẩy, còn lại "Brush"); ô độ mờ mở bảng "Color" (có thanh "Opacity"). Phương án khác: cả hai mở "Brush"; hay giữ "Coming soon" tới khi có thiết kế.
5. **Thiết kế `color-picker` tự lệch: ô đang chọn trong bảng là `#3E9BF5`, còn ô màu ở cột phải là `#2F6FE0` (không có trong 12 ô).** Mực mặc định của T-019 cũng là `#2F6FE0`. Đề xuất của AI: giữ mực mặc định `#2F6FE0` tới khi người dùng chọn màu (không ô nào có viền chọn lúc đó); ảnh chuẩn `color-picker` dùng màu đã chọn `#3E9BF5`, nên ô cột phải trên ảnh là `#3E9BF5`, lệch ảnh thiết kế ở đúng ô đó. Phương án khác: đổi mực mặc định sang `#3E9BF5` (đổi ảnh chuẩn `drawing-strokes` và các test so mực của T-019 tới T-021, plan phải sửa lại); hay sửa thiết kế. Kèm theo: 12 màu của bảng đặt trong module editor, không vào `tokens.json`, vì là màu của tranh; anh muốn chúng thành token thì đó là thay đổi ở `:core:designsystem` (điểm chặn 7).
6. **Hai điểm của lần rà soát độc lập T-021 có làm trong ticket này không?** (a) `CellPatch.capture` chép vùng bằng `Bitmap.createBitmap` trên luồng chính và ném `OutOfMemoryError` khi thiếu bộ nhớ; cỡ 100 và mép mờ của ticket này làm vùng chép lớn hơn, nên dễ gặp hơn. (b) Hoàn tác nét đầu trên ô trống để lại ảnh trong suốt cả canvas mà tự lưu ghi ra. Đề xuất của AI: không làm ở đây, mở một ticket riêng cỡ S cho cả hai (sửa `CellPatch.kt`, `StrokeStep.kt`, có test thiếu bộ nhớ), chạy trước hay ngay sau T-022; ticket này chỉ bảo đảm tẩy không tạo ảnh cho ô trống. Phương án khác: gộp (a) vào T-022 (thêm `CellPatch.kt` vào mục 3.2, nét vẫn được vẽ nhưng không hoàn tác được khi thiếu bộ nhớ).
7. **Ba chỗ plan lệch số của thiết kế có chủ ý.** Ô cọ đang chọn giữ cỡ như ô khác (thiết kế vẽ lớn hơn 4 dp, làm hàng xô lệch); ô màu 36 dp có vùng chạm 48 dp chồng mép; phần đã chọn của thanh trượt theo giá trị thật (thiết kế vẽ cả ba thanh cùng 110 dp). Đề xuất của AI: giữ như plan, ghi vào mô tả PR để người xem ảnh so sánh biết trước.
8. **Bỏ qua lòng bàn tay khi vẽ bằng bút.** Plan T-019 ghi "T-022 xử lý", nhưng KB-2 không có tiêu chí nào về việc này và test không sinh được con trỏ kiểu bút. Đề xuất của AI: không làm trong ticket này; bước kiểm trên máy thật ghi lại điều thấy; nếu máy không tự lọc thì mở ticket riêng kèm yêu cầu vào spec.
9. **Mép mờ bằng `BlurMaskFilter` có thể cho điểm ảnh khác nhau giữa macOS và Linux.** Lần chạy thử trên Linux của phiên cloud qua; chưa thử trên máy dev macOS. Đề xuất của AI: test của cọ mờ so khoảng alpha, không so đúng giá trị; sáu ảnh chuẩn cùng tên thiết kế không có nét mờ nào (bảng che canvas trống); gặp lệch thì chuyển phương án dự phòng ở mục 3.4.
10. **Ticket cỡ M nhưng phần việc gần cỡ L (rủi ro Cao, 9 điểm).** Hai phương án: (a) giữ một ticket và một plan, kèm điều kiện dừng cuối ở mục 7; (b) tách thành hai ticket nối bằng `depends_on`: T-022 còn mô hình cọ, tẩy, ViewModel, kho lực bút (phần a, b của mục 3.1) với bảng "Brush"; ticket mới làm bảng "Eraser", "Color", menu "thêm" và hút màu. **Lần rà soát độc lập khuyên chọn (b):** khoảng 45 test mới, 7 ảnh chuẩn, 15 file main trong một lượt; task dừng giữa chừng thì chuỗi T-023 tới T-027 bị bỏ qua. AI đồng ý (b) an toàn hơn; việc tách do anh quyết vì đổi ticket, và khi tách thì plan này được viết lại thành hai plan. Trong lúc plan còn là một, `token_estimate` ghi 30.0M: số tạm của cỡ L từ `scripts/token-usage.py estimate` (cỡ L chưa đủ 5 task để có trung vị; cỡ M là 26.8M, trung vị 18 task), vì phần việc gần cỡ L dù ticket ghi M.
11. **(Chặn việc duyệt) `pathData` của 8 biểu tượng chưa có.** Plan tạo 9 vector `ic_editor_*.xml`; chỉ `close` có sẵn trong repo (`feature/export/src/main/res/drawable/ic_export_close.xml`, chép nguyên). Tám glyph Material Symbols còn lại (`edit`, `ink_pen`, `ink_marker`, `blur_on`, `grid_on`, `history_edu`, `gesture`, `colorize`) không có ở đâu trong repo; `material-icons-extended` không có trong `gradle/libs.versions.toml` và plan không thêm thư viện; phiên không gọi máy chủ ngoài và AI không bịa hình. Đề xuất của AI: trước khi duyệt, người dán `pathData` của 8 glyph vào mục 3.1 (kiểu Outlined, 24 dp, viewport 960, khuôn `<group android:translateY="960">` như `ic_editor_add.xml`), kèm nguồn và ngày tải, như plan T-018. Phương án khác: dùng tạm `ic_editor_brush` có sẵn cho cả 8 ô cọ và `ic_editor_opacity` cho "Eyedropper", rồi thay sau (sáu ảnh chuẩn cùng tên thiết kế sẽ lệch thiết kế ở các biểu tượng và phải ghi lại khi thay).
12. **Nét mờ đang kéo trên Android 8.0, 8.1 (API 26, 27; `minSdk` 26).** Nét đang kéo vẽ trên canvas tăng tốc phần cứng của màn hình; theo tài liệu Android, `Paint.setMaskFilter` không được hỗ trợ đầy đủ ở đó trước API 28, nên nét Airbrush, Soft và tẩy mềm có thể hiện mép cứng lúc kéo rồi đổi hình khi nhấc ngón (nét đã vẽ vào ô thì luôn đúng, vì ô là `Bitmap`). Chưa kiểm được trong phiên: Robolectric vẽ trên `Bitmap`. Đề xuất của AI: giữ cách vẽ của plan, thêm bước kiểm thủ công trên máy hay emulator API 26, 27 (mục 4); nếu lệch thì sửa trong ticket nối tiếp: nét đang kéo của cọ mờ vẽ vào một `Bitmap` phụ cỡ vùng nét rồi `drawBitmap` lên canvas. Phương án khác: làm `Bitmap` phụ ngay trong ticket này cho mọi phiên bản (thêm việc và bộ nhớ, nhưng lúc kéo và lúc nhấc ngón luôn giống nhau).

**Lựa chọn của AI, để biết, không cần trả lời:**

- Cọ, cỡ, độ mờ, chống rung, màu và cài đặt tẩy không lưu vào dự án hay DataStore (spec mục 6 chỉ liệt kê lực bút): giữ khi xoay máy và khi hệ thống dừng app, về mặc định ở lần mở dự án sau.
- Một cỡ chung cho 8 cọ, tẩy có cỡ riêng; "Opacity" ở bảng "Brush" và "Color" là một giá trị. Cỡ tính bằng điểm ảnh của canvas như T-019; giới hạn 1 tới 100, độ mờ 1 tới 100%.
- "Stabilizer" mặc định 30% như thiết kế, nên nét mặc định sau ticket này mượt hơn nét của T-019 một chút ở chỗ rung; nét thẳng và các test có sẵn (dựng `Stroke` với `BrushSpec` mặc định, `stabilizerPercent = 0`) không đổi.
- Lực bút chỉ áp cho con trỏ kiểu bút; ngón tay và chuột luôn cho nét đều.
- "Erase on all layers" chỉ tẩy layer đang hiện. Tẩy làm trong suốt, không tô màu nền. Tẩy không tính là "nét vẽ đầu tiên".
- Màu hút là màu thấy trên màn tại điểm đó, luôn đặc; chạm ngoài canvas thì vẫn ở chế độ hút; nút "thêm" hiện dạng được chọn khi đang hút, chạm lại thì thoát. Không có chỉ báo nào khác vì thiết kế không có.
- Bảng không có lớp mờ che canvas; khi bảng mở vẫn vẽ được ở phần canvas còn thấy. Back đóng bảng trước khi rời màn.
- Ghi lực bút lỗi thì báo "Couldn't save this setting." (chuỗi mới, không có trên thiết kế) và giữ giá trị trong lần mở này.
- Bản tiếng Việt của chuỗi mới do AI đề xuất: "Cọ", "Tẩy", "Màu", "Cỡ", "Độ đậm", "Chống rung", "Lực nhấn của bút", "Độ mềm", "Tẩy trên mọi layer", "Khi tắt, chỉ tẩy layer đang chọn.", "Hút màu", "Chọn màu từ tranh"; tên 8 cọ giữ tiếng Anh.
- Không thêm sự kiện phân tích, cờ hay khóa Remote Config. Kéo thanh trượt không ghi log.
- Test ViewModel của ticket nằm ở tệp mới `EditorToolsTest.kt`; test giao diện của bảng ở `EditorSheetsTest.kt`.
- Kịch bản emulator đặt ở `app/src/deviceScenarios/` như các tệp có sẵn, vì đường vào màn vẽ đi qua vỏ app.
- Ghi chú của lần rà soát độc lập không cần sửa: chấm rủi ro được xem là trung thực, mức Cao cần `cross_reviewer`; `DataStore<Preferences>` do `DataStoreModule` của `:core:data` cấp, nên không sửa `EditorModule.kt` hay `build.gradle.kts`; hai test viết lại ở mục 3.5 giữ ý định, không nới.

Rà soát độc lập (2026-12-08): 1 chặn, 9 nên sửa, 7 ghi chú; đã sửa trong plan 8 điểm nên sửa (điểm đo của test chống rung, thứ tự `pressureOn` và test, một công thức `reachPx()`, `softErase_undoRestoresExactly`, test `ComingSoon` và `SettingNotSaved` trên màn thật, test tự lưu và nét đang kéo của "Erase on all layers", số liệu và cách đóng menu "thêm", `token_estimate` cỡ L) và 4 ghi chú (nhánh vẽ mới giữ `Path` cũ, `MultiLayerStep` khi bước con trả `false`, điểm đo (50, 110), hai lần bật tắt lực bút); biểu tượng `close` lấy từ repo; còn mở cho người: câu hỏi 11 (chặn, `pathData` của 8 glyph), câu hỏi 12 (nét mờ trên API 26, 27), câu hỏi 10 (tách ticket), ghi chú về ticket T-026 ở câu hỏi 1. Số mới của test chống rung và `bounds` chưa chạy thử (mục 4.1).

## 9. Quyết định duyệt

- **Quyết định:**
- **Người duyệt:**
- **Ghi chú:**

## 10. Nhật ký thực hiện
