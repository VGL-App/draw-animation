---
ticket: T-024
title: Tô màu không tràn
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 8                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 26.8M        # trung vị cỡ M của scripts/token-usage.py estimate (18 task); chạy thử 26 file, 39 test mới, gần T-060 (33 file, 40 test, 28.7M thật)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-024: TÔ MÀU KHÔNG TRÀN

## 1. Tóm tắt

Công cụ tô của thanh công cụ: chạm canvas thì vùng tại đó được tô bằng màu đang chọn, trong một bước hoàn tác; chạm lại công cụ tô thì bảng "Fill" mở với "Close gaps" (thanh trượt bốn nấc "Off", "Small · 2 px", "Medium · 4 px" mặc định, "Large · 8 px"), dòng giải thích, "Tolerance" (20%) và công tắc "Fill under lines" (bật). Thuật toán mới, thuần Kotlin trên mảng điểm ảnh (`drawing/GapFill.kt`): so màu theo dung sai, đóng khe bằng khoảng cách chamfer 3-4 tới nét (làm nét dày thêm nửa khe, tô loang, rồi nở lại vùng), lấp các góc và mũi nhọn mà phép đóng bỏ sót, và tô lấn 2 px dưới nét; vùng giữ dưới dạng các đoạn theo hàng nên bước hoàn tác không cần ảnh "sau". Kiểm bằng 39 test mới (thuật toán trên bộ ảnh thử nét cứng, bộ ảnh thử vẽ bằng cọ "Pencil" có mép mịn với khe 1 tới 12 px, ViewModel, bảng, cử chỉ, 3 ảnh chuẩn), 2 test có sẵn viết lại theo ADR-0031 và một kịch bản emulator. Đã chạy thử toàn bộ trên code thử của T-023 qua `scripts/check.sh` (mục 4.1): khe 1, 2, 4 px ở mức mặc định tràn 0 điểm ảnh; tô cả khung 1080 × 1920 mất khoảng 50 ms trên JVM.

Plan viết trên code của nhánh chính (c0a7b16). Trong phiên RUN-20261210-01, T-024 chạy sau T-023: mục 6 ghi các điểm nối. Code chạy thử nằm ở nhánh tham chiếu `origin/trial/T-024-to-mau` (trên code thử của T-023, không để merge).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-4, tiêu chí 1 | Khi chạm công cụ tô lần nữa thì bảng "Fill" mở với "Close gaps" (các mức "Off", "Small · 2 px", "Medium · 4 px" là mặc định, "Large · 8 px"; câu hỏi 8), dòng giải thích "Small gaps in your lines close automatically, so the color stays inside.", "Tolerance" (mặc định 20%), công tắc "Fill under lines" | Bảng neo đáy như "Brush", "Eraser" (`SheetFrame`, `EditorSlider`, `SwitchRow` có sẵn). "Close gaps" là `EditorSlider` với khoảng 0..3, chữ giá trị là tên nấc. "Fill under lines" có dòng phụ "No white edge between the line and the color" như thiết kế; mặc định bật như thiết kế (spec không ghi, câu hỏi 2). Cài đặt tô giữ trong `SavedStateHandle` như cài đặt cọ và tẩy, không lưu trên máy (spec mục 6 không có dòng nào cho chúng) |
| KB-4, tiêu chí 2 | Khi tô vào một vùng có khe hở 1, 2 hay 4 px trên bộ ảnh thử, với "Close gaps" ở mức mặc định, thì màu không tràn ra ngoài vùng | "Bộ ảnh thử" là các vòng kín có một khe cắt ngang một cạnh, ở hai dạng: nét cứng dày 4 px vẽ thẳng vào mảng điểm ảnh (`GapFillTest`) và nét cọ "Pencil" thật dày 2, 4, 8 px, mép mịn, đầu tròn (`FillStepTest`). "Tràn" là điểm ảnh được tô nằm ngoài mép ngoài của vòng; điểm ảnh trong chính khe (trong bề dày nét) được tô thì không tính, vì màu ở đó lấp khe chứ không ra khỏi hình |
| KB-4, tiêu chí 3 | Khi bật "Fill under lines" thì màu lấn dưới nét, không còn viền trắng giữa nét và màu | Màu đi thêm 2 px vào các điểm ảnh của nét quanh vùng, nằm dưới nét (nét vẫn ở trên): điểm ảnh nửa trong của mép mịn không còn để lộ nền trắng. Chỉ lấn dưới nét của chính layer đang vẽ: không phủ lên nét của layer khác (layer đang vẽ ở trên chúng) |
| KB-4, tiêu chí 4 | Khi tô vào vùng hở thật (khe lớn hơn mức đang chọn) thì màu tô theo vùng thật, có thể hoàn tác bằng một lần bấm hoàn tác | Khe 6 px trở lên ở "Medium · 4 px" để màu ra ngoài như vùng thật; mọi lần tô là một bước của lịch sử (KB-11), một lần hoàn tác trả lại từng điểm ảnh |
| KB-1, tiêu chí 5 (phần bảng) | Khi máy có màn 360 × 640 ... các bảng công cụ cuộn được khi nội dung dài hơn màn | Bảng "Fill" cao 344 dp ở 411 × 891; ở 360 × 640 dòng phụ của công tắc xuống hai dòng, thân bảng cuộn tới công tắc, nút đóng vẫn thấy |
| KB-1, trường hợp đặc biệt | Xoay máy hay hệ thống dừng app thì công cụ đang chọn giữ nguyên | Nấc đóng khe, dung sai, công tắc và bảng đang mở giữ trong `SavedStateHandle` |
| KB-2, tiêu chí 11 | Nét vẽ đầu tiên | Tô không tính là nét vẽ đầu tiên (như tẩy, hút màu) |

Màu tô là màu đang chọn (`BrushSettings.argb`), chưa chọn thì mực của T-019 như nét cọ; luôn đặc (độ mờ của cọ không áp cho tô, câu hỏi 3). Vùng tô tìm trên những gì các layer đang hiện cho thấy, không tính nền của dự án (nền là giấy: tô lên giấy trắng hay ảnh nền không tách vùng theo ảnh nền), và màu ghi vào layer đang vẽ (`activeLayerId`, layer trên cùng tới T-027); câu hỏi 4.

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_tool-fill_light`, `EditorScreen_tool-fill_dark`. Số liệu lấy từ `design/context/EditorScreen_tool-fill_light.md` và bản tối.

ADR liên quan: ADR-0001 (chỉ `:feature:editor` và một kịch bản ở `app/src/deviceScenarios/`), ADR-0019 (log không ghi màu hay tọa độ), ADR-0020 (thiết kế, ảnh chuẩn), ADR-0029, ADR-0031 (test có sẵn), ADR-0046 (không thêm khóa Remote Config).

## 3. Giải pháp

### 3.1. Cách làm

**Tổng quan.** Mọi thứ nằm trong `:feature:editor`. Ba phần: (a) thuật toán và bước hoàn tác ở `drawing/`; (b) trạng thái và hàm mới của `EditorUiState`, `EditorViewModel`; (c) bảng "Fill" và cử chỉ tô ở canvas. Nguyên tệp đã chạy thử ở nhánh tham chiếu `origin/trial/T-024-to-mau`: phiên đọc bằng `git show origin/trial/T-024-to-mau:<đường dẫn>` (phần của T-024: `git diff cee4f79 origin/trial/T-024-to-mau`; 2af8e16 là commit test và khung rỗng), không merge nhánh đó. Nhánh thử đứng trên code thử của T-023: phiên làm theo đúng các tệp đó, chỉ giữ thêm phần của T-023 ở những chỗ mục 6 ghi.

**(a) Vẽ.**

- File mới `drawing/GapFill.kt`, thuần Kotlin, không có `Bitmap` (test chạy không cần canvas):
  - `data class FillSpec(closeGapsPx: Int, tolerancePercent: Int, underLines: Boolean)`.
  - `class FillArea(width, runs: IntArray, left, top, right, bottom)`: vùng tô là các đoạn liền theo hàng, mỗi đoạn ba số (chỉ số điểm ảnh đầu `y * width + x`, độ dài, loại `INSIDE` hay `UNDER`); `count(kind)`, `forEachPixel { index, kind -> }`. Khung 1080 × 1920 tô cả vùng trong vòng: khoảng 15 400 số (60 KB) mỗi bước, nên bước hoàn tác giữ vùng mà không cần nén.
  - `object GapFill { const val UNDER_LINES_PX = 2; fun area(pixels: IntArray, width, height, x, y, spec): FillArea? }`, `null` khi điểm chạm ngoài khung. Các bước:
    1. Điểm ảnh "mở" là điểm có alpha và từng kênh đã nhân alpha cách điểm chạm không quá `round(tolerancePercent × 255 / 100)` (20% là 51). Các điểm còn lại là nét.
    2. Không đóng khe (`closeGapsPx = 0`): vùng là các điểm mở nối với điểm chạm qua bốn hướng (tô loang theo đoạn hàng, ngăn xếp `IntArray` tự nới).
    3. Đóng khe `g` px: `r = ceil(g / 2)` (1, 2, 4). Khoảng cách chamfer 3-4 (hai lượt quét, `ShortArray`, đơn vị 3 cho một bước thẳng) từ mỗi điểm tới nét gần nhất; "lõi" là điểm mở cách nét hơn `3r`. Điểm chạm nằm trong `r` của nét thì bắt đầu từ điểm lõi gần nhất trong bán kính `r`; không có thì tô như bước 2 (dải hẹp hơn khe đóng). Tô loang lõi từ điểm đó, rồi nở lại: điểm mở cách vùng không quá `3r`. Sau đó lấy thêm các "túi": điểm mở ngoài vùng đã nở mà không nối (qua điểm mở ngoài vùng) với một điểm lõi nào; đó là góc và mũi nhọn mà phép đóng để sót, màu không thể thoát ra từ chúng. Cuối cùng tô loang lại từ điểm bắt đầu trên vùng đã nở cộng túi.
    4. "Fill under lines": điểm của nét cách vùng không quá `3 × UNDER_LINES_PX` (chamfer) là loại `UNDER`.
- File mới `drawing/FillStep.kt`:
  - `class FillStep(frameId, layerId, area: FillArea, argb: Int, before: CellPatch) : EditorStep`, nhãn log `fill`. `prepare`, `pack` của `before`; `undo` trả `before` (như `StrokeStep`); `redo` vẽ lại `area` bằng `argb` (`paintFill`), cho đúng các điểm ảnh cũ vì sau hoàn tác ô đã về đúng trạng thái trước lần tô. Không giữ ảnh "sau": `applyStep` chỉ gọi `prepare` trước hoàn tác, nên ảnh sau bị nén sẽ không mở lại được khi làm lại.
  - `fun FrameContent.commitFill(layerId, x: Int, y: Int, spec, argb): FillStep?`: `null` khi không có layer đó, điểm ngoài khung, vùng rỗng, hay tô không đổi điểm ảnh nào (tô lại cùng màu). Điểm ảnh để tìm vùng là các layer đang hiện gộp lại, không nền: không layer nào có ảnh thì mảng toàn 0, một layer thì `getPixels` của nó, nhiều layer thì vẽ chồng vào một ảnh tạm rồi `getPixels`. Màu đặt alpha 255. `before = CellPatch.capture(cell, Rect(area.left, area.top, area.right, area.bottom), copyArea)` (ô trống thì bản vá rỗng: hoàn tác về không ảnh, như T-061), rồi `paintFill`.
  - `internal fun FrameContent.paintFill(layerId, area, argb): Boolean`: ô chưa có ảnh thì tạo; đọc khung của vùng bằng `getPixels`, điểm `INSIDE` thành `argb`, điểm `UNDER` có alpha từ 1 tới 254 thành "điểm cũ trên màu" (`c × a + màu × (255 − a)`, alpha 255); điểm `UNDER` trong suốt hay đặc giữ nguyên (không phủ nét của layer khác, nét đặc không đổi); `setPixels`, `cell.edited = true`.

**(b) Trạng thái và ViewModel.**

- `EditorToolSettings.kt`: `data class FillSettings(gaps: GapLevel = MEDIUM, tolerancePercent = 20, underLines = true)` với `fun spec(): FillSpec`; `enum class GapLevel(px, @StringRes label) { OFF(0), SMALL(2), MEDIUM(4), LARGE(8) }`; `EditorSheet` thêm `FILL` (trước `MORE`; `atBottom` đúng).
- `EditorUiState.Ready` thêm `fill: FillSettings = FillSettings()` (sau `eraser`) và `fun fillColor(): Int = brush.argb ?: EditorBrushDefaults.pencil(project.background).argb`. `strokeSpec()` không đổi (công cụ tô vào nhánh `else`, `null`).
- `EditorViewModel`:
  - `onToolAgain`: thêm `EditorTool.FILL -> onSheetOpen(EditorSheet.FILL)`.
  - Hàm mới, bỏ qua khi không `Ready`: `onGapsChange(level)` (log `info` "Fill gaps: <LEVEL>"), `onToleranceChange(percent)` (kẹp vào `ToolLimits.percents`, không log), `onUnderLinesChange(on)` (log "Fill under lines: on|off"), cùng đi qua `updateFill` (ghi ba khóa `fillGaps`, `tolerance`, `underLines` của `SavedStateHandle`). `open()` đọc lại qua `savedFill()`; tên nấc lạ hay dung sai ngoài 0..100 thì về mặc định.
  - `onFill(frameId, x: Float, y: Float)`: như `onStroke`, chờ `historyJob` đang chạy (hoàn tác đang mở nén) rồi mới `commitFill`, kiểm `historyGeneration`. `commitFill` riêng: bỏ qua khi không `Ready`, khung khác khung đang mở, công cụ khác `FILL`, hay đang hút màu; tọa độ `floor`; gọi `frame.commitFill(activeLayerId, x, y, fill.spec(), fillColor())` trong `try`, `OutOfMemoryError` thì log `warn` "Fill: no memory" và không tô (vùng cần vài byte mỗi điểm ảnh của khung). Có bước thì `pushStep`, log `debug` "Fill: gaps=<px>", `markUnsaved()`, `packLater(step)`. Không gọi `markFirstStrokeOnce`.
  - Tách đoạn cuối của `commitStroke` (đẩy bước vào lịch sử, xóa lịch sử khi `patchLost`, tăng `revision`, `canUndo`, `canRedo`) thành `private fun pushStep(current, step)`, dùng cho cả nét và tô; `patchLost()` thêm `is FillStep -> before.lost`.
- Không thêm sự kiện phân tích, khóa DataStore, khóa Remote Config.

**(c) Giao diện.**

- `EditorSheets.kt`: `EditorSheetActions` thêm `onGapsChange: (GapLevel) -> Unit`, `onToleranceChange: (Int) -> Unit`, `onUnderLinesChange: (Boolean) -> Unit`, `onFill: (FrameId, Float, Float) -> Unit`, mặc định rỗng. `EditorSheetHost` thêm nhánh `FILL -> SheetFrame("Fill") { FillSheetBody(state.fill, actions) }`. `FillSheetBody`: `EditorSlider("Close gaps", tên nấc, value = gaps.ordinal, range = GapLevel.entries.indices, tag SLIDER_GAPS)`, dòng giải thích `bodySmall` `onSurfaceVariant` (tag `GAPS_HINT`), `EditorSlider("Tolerance", "20%", 0..100, tag SLIDER_TOLERANCE)`, `SwitchRow("Fill under lines", supporting = "No white edge between the line and the color", tag UNDER_LINES)`. Khoảng cách 16 dp của thân bảng có sẵn; bảng cao 344 dp (thiết kế 338: hàng công tắc 48 thay 42 vì vùng chạm, như bảng "Eraser").
- `EditorCanvas.kt`: tham số `onFill`; `filling = !eyedropper && tool == FILL`; khi nhấc ngón, hút màu thắng, rồi tô: `onFill(frameId, điểm cuối)` theo điểm ảnh của canvas (như hút màu); không vẽ nét đang kéo (`strokeSpec()` là `null`); `drawEnabled` thêm `filling`. Hai ngón vẫn hủy (`onStrokeCancel`), nên không tô.
- `EditorWorkspace.kt`: truyền `onFill = actions.onFill` cho `EditorCanvas`.
- `EditorScreen.kt`: `EditorRoute` nối bốn hàm mới vào `EditorSheetActions`; `EditorTestTags` thêm `SLIDER_GAPS`, `GAPS_HINT`, `SLIDER_TOLERANCE`, `UNDER_LINES`. `BackHandler` đóng bảng và chỗ thông báo khi bảng đáy mở đã chung cho mọi `EditorSheet`.
- Chuỗi (`values/`, `values-vi/`): `editor_sheet_fill` "Fill" / "Tô màu"; `editor_slider_gaps` "Close gaps" / "Khép khe hở"; `editor_gaps_off` "Off" / "Tắt"; `editor_gaps_small` "Small · 2 px" / "Nhỏ · 2 px"; `editor_gaps_medium` "Medium · 4 px" / "Vừa · 4 px"; `editor_gaps_large` "Large · 8 px" / "Lớn · 8 px"; `editor_gaps_hint` "Small gaps in your lines close automatically, so the color stays inside." / "Khe hở nhỏ trên nét tự khép lại, nên màu không tràn ra ngoài."; `editor_slider_tolerance` "Tolerance" / "Độ chênh màu" (100% tô được nhiều nhất: chữ nói màu được phép khác bao nhiêu, không phải độ chính xác); `editor_under_lines` "Fill under lines" / "Tô lấn dưới nét"; `editor_under_lines_hint` "No white edge between the line and the color" / "Không còn viền trắng giữa nét và màu". Biểu tượng `format_color_fill` của nút tô đã có từ T-018.

**Đoạn chính đã chạy thử** (`drawing/GapFill.kt`, bước 3; nguyên tệp ở nhánh tham chiếu):

```kotlin
private fun closedArea(open: BooleanArray, width: Int, height: Int, x: Int, y: Int, radius: Int): BooleanArray {
    val size = open.size
    val lines = BooleanArray(size)
    for (i in 0 until size) lines[i] = !open[i]
    val toLines = distanceTo(lines, width, height)
    val reach = radius * STRAIGHT
    val core = BooleanArray(size)
    for (i in 0 until size) core[i] = open[i] && toLines[i] > reach
    val start = nearestIn(core, width, height, x, y, radius) ?: return flood(open, width, height, y * width + x)
    val reached = flood(core, width, height, start)
    val toArea = distanceTo(reached, width, height)
    val grown = BooleanArray(size)
    for (i in 0 until size) grown[i] = open[i] && toArea[i] <= reach
    val rest = BooleanArray(size)
    for (i in 0 until size) rest[i] = open[i] && !grown[i]
    val away = BooleanArray(size)
    for (i in 0 until size) if (core[i] && rest[i] && !away[i]) floodInto(rest, width, height, i, away)
    for (i in 0 until size) grown[i] = grown[i] || (rest[i] && !away[i])
    return flood(grown, width, height, start)
}
```

Lần thử đầu chỉ nở lại `3r` mà không lấy túi: mỗi góc vuông của vòng thiếu 3 điểm ảnh (vùng trong 100 × 100 tô được 9988 điểm); lấy túi qua các điểm mở chưa nở (thay vì mọi điểm mở ngoài lõi) là cần, vì dải sát nét nối các góc tới khe rồi ra ngoài.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/GapFill.kt` | `FillSpec`, `FillArea`, `GapFill.area` (mục 3.1 a) |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FillStep.kt` | `FillStep`, `commitFill`, `paintFill` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `FillSettings`, `GapLevel`, `EditorSheet.FILL` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.fill`, `Ready.fillColor()` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `onToolAgain(FILL)`, ba hàm của bảng, `onFill`, `commitFill`, `pushStep`, `updateFill`, `savedFill`, ba khóa, `patchLost` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Bốn hàm của `EditorSheetActions`, nhánh `FILL`, `FillSheetBody` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Tham số `onFill`, nhánh tô khi nhấc ngón |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Truyền `onFill` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối bốn hàm trong `EditorRoute`, bốn tag |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 11 chuỗi (mục 3.1 c) |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | 11 chuỗi dịch |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/GapFillTest.kt` | Thuật toán trên ảnh thử nét cứng (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FillStepTest.kt` | Tô trên khung với vòng vẽ bằng "Pencil", hoàn tác, lấn dưới nét (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorFillTest.kt` | ViewModel (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorFillSheetTest.kt` | Bảng "Fill" trên `EditorScreen` (mục 4) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvasGestureTest.kt` | Danh sách `fills`, `onFill` trong `EditorSheetActions`, test `fill_fingerFillsWhereItLeaves_noStroke_twoFingersNothing` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorToolsTest.kt` | Viết lại một đoạn (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Viết lại một test (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Ba test ảnh `tool-fill` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-fill_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-fill_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-fill_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Tạo | `app/src/deviceScenarios/T-024-to-mau.txt` | Kịch bản emulator: bảng "Fill", Back, chạm canvas tô, nút hoàn tác bật |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-fill_light_compare.png` | Ảnh so sánh của `scripts/design-compare.sh editor` |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-fill_dark_compare.png` | Như trên |
| Sửa | `docs/features/editor/design/review/summary.md` | Hai dòng `tool-fill` (thay "thiếu ảnh chuẩn screenshot") |

Không sửa `Fakes.kt` (`FakeEditorRepository.areaCopyFails`, `holdPatch`, `contentOf` có sẵn đủ cho test; `readyState()` không cần tham số `fill`, test dùng `.copy(fill = ...)`), `CellPatch.kt`, `FrameContent.kt` (hàm mới là hàm mở rộng ở `FillStep.kt`, dùng `copyArea` `internal` có sẵn), `CanvasGestures.kt`, `EditorStep.kt`.

`docs/features/editor/design/review/summary.md` và hai ảnh `_compare.png` do `scripts/design-compare.sh editor` ghi lại (khi chạy thử: `tool-fill` sáng 5,9%, tối 9,2%; các dòng khác không đổi; script xóa và vẽ lại cả thư mục `review/`, nên phiên trả mọi ảnh `_compare.png` khác đã đổi vì nhiễu bằng `git checkout -- <ảnh>`). Bốn nơi khác có chữ `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` là chương trình ghi ra chính tệp này (plan không sửa, chỉ chạy); `scripts/device-session.sh` và `.github/workflows/device-session.yml` nói tới `summary.md` của thư mục phiên thử, một tệp khác cùng tên; `scripts/tests/run.sh` kiểm các script đó trên dữ liệu thử của riêng nó.

Nơi khác đọc các file bị đổi: `grep -rn "EditorScreen_tool-fill" scripts/ .github/ */src/test` chỉ thấy `EditorScreenScreenshotTest.kt`; `scripts/design-compare.sh editor` so ảnh cùng tên với ảnh thiết kế. Tệp kịch bản mới được `scripts/device-session.sh` đọc ở cuối phiên (mọi tệp trong `src/deviceScenarios/`); `timeout: 200` nằm trong ngân sách mặc định của T-022. Tên tệp `T-024-to-mau.txt` khác tệp có sẵn `T-024-mo-app-tu-choi-dong-y.txt` (mã T-024 của dự án mẫu, cùng số khác ticket); hai tệp cùng chạy.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ riêng; đi chung `feature_editor_enabled` (spec mục 8).
- Quảng cáo: Không chạm (bảng "Fill" thuộc nhóm "màn hình không có quảng cáo" của spec mục 5).
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `android.graphics.Bitmap.getPixels`, `setPixels`, `Canvas.drawBitmap` (khung Android), Compose có sẵn trong `:feature:editor`.

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** thời gian tô trên máy thật. Trên JVM (máy dev, Robolectric `NATIVE`) cả lần tô khung 1080 × 1920 mất 45 tới 57 ms; ART trên máy tầm trung có thể chậm hơn vài lần, mà tô chạy trên luồng chính (như nét vẽ).
- **Điều kiện chuyển:** chỉ khi người kiểm trên bản staging báo màn khựng rõ khi tô cả khung (dòng kiểm tra thủ công ở mục 4), hay dòng "Fill: no memory" xuất hiện trong phiên thử máy; phiên tự chạy không chuyển (test JVM không đo được). Khi đó mở ticket mới.
- **Cách làm thay:** tách `GapFill.area` ra `Dispatchers.Default` qua kho (như `packPatch`), giữ `onFill` trong chuỗi `historyJob` để nét và hoàn tác chờ nó. Tiêu chí và test ở mục 4 giữ nguyên. Không làm trong ticket này.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` (xem cuối mục) liệt kê test có sẵn. Các hành vi đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm lại công cụ tô gửi `ComingSoon` | Chạm lại công cụ tô mở bảng "Fill" (`onToolAgain`: `FILL -> onSheetOpen(FILL)`) | `EditorToolsTest.toolAgain_opensBrushSheet_otherToolsComingSoon` (đoạn cuối dùng `FILL` làm công cụ chưa có bảng) | Viết lại tại chỗ (ADR-0031; ý định: "công cụ chưa có bảng gửi Coming soon, chọn công cụ khác đóng bảng"): thay `EditorTool.FILL` bằng `EditorTool.SELECT` trong ba dòng cuối (`onToolClick(SELECT)`, `assertNull(sheet)`, `onToolAgain(SELECT)`, `assertNull(sheet)`), giữ `assertEquals(listOf(EditorEffect.ComingSoon), effects)`; chú thích "the fill tool too (T-024); the other tools have none yet (T-025)". Đối chứng: `EditorFillTest.toolAgain_fill_opensFillSheet` khẳng định `FILL` mở bảng và không có `ComingSoon` |
| Như trên, qua màn thật | Như trên | `EditorRouteTest.toolAgain_notBuiltTool_showsComingSoon` (chạm `FILL` hai lần, chờ "Coming soon") | Viết lại tại chỗ, cùng tên: chạm `EditorTool.SELECT` hai lần, `assertMessageAfter("Coming soon")`, `assertTrue(!exists(SHEET))` giữ nguyên |
| Một ngón với công cụ tô không làm gì | Nhấc ngón gọi `onFill`, vẫn không có nét | `EditorCanvasGestureTest.otherTool_movesButDoesNotDraw` (tô là "công cụ khác", câu "one finger with another tool draws nothing" đếm `strokes`) | Giữ: câu chỉ đếm nét, vẫn đúng (`onFill` mặc định rỗng trong test đó). Hành vi mới kiểm ở `fill_fingerFillsWhereItLeaves_...` |
| Nét với công cụ tô bị bỏ | Giữ | `EditorViewModelTest.strokeIgnored_changesNothing` (`onToolClick(FILL)` rồi `onStroke`) | Giữ: `commitStroke` vẫn bỏ nét khi công cụ là tô |
| `commitStroke` tự đẩy bước vào lịch sử | Đoạn đó tách thành `pushStep`, cùng hành vi | `EditorUndoTest`, `EditorEraserColorTest.eraseAll_noMemoryForPatch_clearsHistory`, các test T-061 về `history cleared (no memory)` | Giữ nguyên (đổi cấu trúc, không đổi hành vi; log "Undo: history cleared (no memory)" giữ chữ) |
| `EditorSheetActions`, `EditorSheet`, `EditorUiState.Ready` có thêm trường | Trường mới có mặc định | Mọi test dựng `EditorSheetActions(...)`, `readyState(...)`, `EditorSheet.entries` | Giữ: tham số mới có mặc định; không test nào duyệt `EditorSheet.entries` mà khẳng định số giá trị |

Kết quả `scripts/existing-tests.py`: 830 test dùng tên hay tag của các file plan sửa; 26 ở nhóm "Cần xem trước", 163 ở nhóm "Nên xem" (phần lớn của module khác, chỉ trùng chữ `Ready`, `open`, `frame`). Đã đọc các test "Cần xem trước" của editor: `EditorEraserColorSheetsTest` (`colorSheet_matchesDesignNumbers`, `eraserSheet_matchesDesignNumbers`, `lowWindow_colorAndEraserSheetsFit`, `moreMenu_hasEyedropper_matchesDesign`, `moreMenu_tapOutside_dismisses_noStroke`, `touchTargets_atLeast48dp`), `EditorSheetsTest` (`brushSheet_hasEightBrushesThreeSlidersAndSwitch`, `brushSheet_matchesDesignNumbers`, `lowWindow_sheetScrolls_closeVisible`, `sheet_takesTouches_noStroke`, `touchTargets_atLeast48dp`), `EditorRouteTest.recreate_keepsBrushAndSheet`, `recreate_keepsStrokeAndViewport_dropsUnfinished`, `EditorScreenScreenshotTest.colorPicker_dark` và năm test bố cục của `EditorScreenTest`: chúng đo bảng "Brush", "Eraser", "Color", menu "thêm" và bố cục màn, mà plan này không đổi (bảng "Fill" là nhánh mới của `EditorSheetHost`, `SheetFrame`, `EditorSlider`, `SwitchRow` không sửa); giữ nguyên. Sáu test `SampleScreenTest.*` của `:feature:sample` chỉ trùng chữ `Ready`. Chạy thử: cả 830 test qua trên code mới (mục 4.1).

## 4. Kiểm thử

Mọi test dưới đây đã viết và chạy thử (mục 4.1); tên và câu khẳng định lấy từ nhánh tham chiếu (`git show origin/trial/T-024-to-mau:<tệp>`), phiên chép nguyên. Bộ ảnh thử của `GapFillTest`: khung 200 × 200 trong suốt, vòng vuông nét `0xFF1E1E24` dày 4 px, trong 100 × 100 từ (44, 44), khe cắt ở giữa cạnh phải; "tràn" là điểm của vùng ngoài mép ngoài vòng (40..147). Bộ ảnh thử của `FillStepTest`: khung 200 × 400 nền trắng, hai layer, vòng vẽ bằng `BrushSpec(PENCIL, 4f, 0xFF1E1E24, 100)` qua tâm nét (40.5, 100.5)–(160.5, 300.5) (nửa điểm ảnh để có mép mịn), cạnh phải cắt bằng hai nét cách nhau `gap + 4` giữa hai điểm cuối (đầu tròn); "tràn" là điểm màu tô ngoài mép ngoài + 1 px.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-4, tiêu chí 2: khe 1, 2, 4 px ở mức mặc định không tràn | Unit test (thuần) | `GapFillTest.mediumGaps_gapsOf1To4_doNotSpill_andFillTheWholeInside`: khe 0, 1, 2, 4, `FillSpec(4, 20, false)`, chạm (94, 94): tràn 0 và đủ 10 000 điểm trong vòng là `INSIDE` |
| KB-4, tiêu chí 2, đối chứng | Unit test (thuần) | `GapFillTest.gapsOff_control_spillsThroughOnePixel`: khe 1, `closeGapsPx = 0`: tràn hơn nửa khung |
| KB-4, tiêu chí 2, nét cọ thật | Unit test (Robolectric `NATIVE`) | `FillStepTest.pencilRing_gapsOf1To4_medium_doNotSpill`: khe 1, 2, 4, `commitFill(top, 100, 200, FillSpec(4, 20, true), GREEN)`: tâm là `GREEN`, tràn 0 |
| KB-4, tiêu chí 2, đối chứng nét cọ | Unit test (Robolectric) | `FillStepTest.gapsOff_control_spills`: khe 4, `closeGapsPx = 0`: tràn hơn nửa khung |
| KB-4, tiêu chí 4: vùng hở thật | Unit test (thuần) | `GapFillTest.gapWiderThanLevel_fillsTheRealArea` (khe 6 ở mức 4: tràn hơn nửa khung); `GapFillTest.eachLevel_closesItsOwnWidthOnly` (mức 2, 4, 8 đóng khe 2, 4, 8, tràn 0; khe 4, 6, 10 thì tràn > 0) |
| KB-4, tiêu chí 4: một lần hoàn tác | Unit test (Robolectric) | `FillStepTest.realOpening_fillsTheRealArea_undoneInOneStep`: khe 12, (5, 5) thành `GREEN`; `undo` cho `sameAs` ảnh trước; `redo` cho `sameAs` ảnh sau |
| KB-4, tiêu chí 4, qua ViewModel | Unit test | `EditorFillTest.fill_closedRing_chosenColor_oneUndoOneRedo`: vòng 4 nét cọ (100..500), `onColorClick(GREEN)`, `onFill(frame 1, 300.4, 300.6)`: (300, 300) `GREEN`, (700, 700) trong suốt, nét giữ mực; `UNSAVED`, `canUndo`; log `debug` "Fill: gaps=4", không có mã màu; một `onUndoClick` trả (300, 300) trong suốt, `onRedoClick` lại `GREEN`; sau 25 001 ms `SAVED`, lần ghi cuối có đúng layer 1 |
| KB-4, tiêu chí 3: không viền trắng | Unit test (Robolectric) | `FillStepTest.underLines_noWhiteEdge`: tô `BLUE` (`0xFF3E63DD`) vào vòng kín, vẽ khung lên nền trắng, kênh đỏ lớn nhất từ x = 40 tới 100 ở y = 200: bật ≤ 62 (đỏ của màu), tắt > 62 + 40 |
| KB-4, tiêu chí 3: chỉ dưới nét | Unit test (thuần) | `GapFillTest.underLines_addsTwoPixelsOfLineOnly`: vòng kín, bật: số điểm `UNDER` là `4 × 2 × 100 + 4` (mỗi góc chỉ có điểm chéo trong 2 px chamfer), không điểm `UNDER` nào ngoài nét; tắt: 0 |
| KB-4, tiêu chí 3: không phủ nét của layer khác | Unit test (Robolectric) | `FillStepTest.underLines_neverCoverALineOfAnotherLayer`: vòng ở layer dưới, tô layer trên: (40, 200) của layer trên trong suốt, khung hiện đúng mực |
| Dung sai | Unit test (thuần) | `GapFillTest.tolerance_takesNearColorsOnly`: hai nửa `0xFF505050`, `0xFF808080` (cách 48): 20% một vùng 40 000 điểm, 10% nửa khung |
| Chạm sát nét, dải hẹp | Unit test (thuần) | `GapFillTest.tapCloseToTheLine_stillClosesTheGap` (chạm (45, 94), khe 4: tràn 0, đủ vùng); `GapFillTest.stripThinnerThanTheClosing_isFilled` (dải 3 px giữa hai nét, mức 4: đúng `3 × 200` điểm) |
| Vùng và khung | Unit test (thuần) | `GapFillTest.runs_boundTheArea` (khung 44..144, 10 000 điểm); `GapFillTest.outside_null` (−1 và `SIZE` cho `null`; đối chứng: điểm cuối khung có vùng) |
| Tô lại cùng màu, ngoài khung, màu đặc, ô trống | Unit test (Robolectric) | `FillStepTest.sameColorAgain_null` (lần hai `null`; đối chứng: màu khác thì có bước); `FillStepTest.outsideOrNoLayer_null` (−1, `HEIGHT`, layer lạ cho `null`, ô không `edited`; đối chứng: (10, 10) có bước và `edited`); `FillStepTest.colorIsMadeOpaque`; `FillStepTest.emptyCell_filledThenUndone_noImageLeft` (tô ô trống cả khung, hoàn tác thì `bitmap == null`) |
| Màu tô mặc định | Unit test | `EditorFillTest.fill_noColorChosen_inkOfT019`: chưa chọn màu, tô ô trống: (1000, 1900) là mực của T-019 |
| Tô bị bỏ đúng chỗ | Unit test | `EditorFillTest.fill_dropped_otherToolFrameOrOutside_orPicking`: công cụ cọ, khung 2, (−0.5, 10), (10, 1920), lúc hút màu: không tô, `canUndo` sai; đối chứng: tắt hút màu thì tô |
| Tô chờ hoàn tác đang chạy | Unit test | `EditorFillTest.fill_whileUndoRuns_waitsForIt`: hai nét, `holdPatch`, `onUndoClick`, `onFill(10, 10)`: (10, 10) còn trong suốt; `releasePatch`: (500, 700) (chỗ nét vừa hoàn tác) `GREEN`, (500, 300) còn mực; `onUndoClick` trả (10, 10) trong suốt |
| Hết bộ nhớ khi giữ bản vá | Unit test | `EditorFillTest.fill_noMemoryForUndo_fillsAndClearsHistory`: `areaCopyFails` (trả lại trong `finally`): vẫn tô, `canUndo` sai, log "Undo: history cleared (no memory)" |
| KB-4, tiêu chí 1: bảng mở khi chạm lại | Unit test | `EditorFillTest.toolAgain_fill_opensFillSheet`: chưa có bảng (đối chứng); `onToolAgain(FILL)`: `FILL`, log "Sheet: FILL", không hiệu ứng; công cụ khác đóng bảng |
| KB-4, tiêu chí 1: mặc định, đổi, kẹp | Unit test | `EditorFillTest.fillSettings_defaultsChangeAndClamp`: `FillSettings(MEDIUM, 20, true)`; `LARGE`, log "Fill gaps: LARGE"; 150 → 100, −5 → 0; công tắc tắt, log "Fill under lines: off"; không log "Tolerance"; cọ không đổi |
| KB-1, xoay máy | Unit test | `EditorFillTest.newViewModel_sameSavedState_keepsFillSettings`: `SMALL`, 35, tắt, bảng `FILL`, công cụ `FILL` giữ qua ViewModel mới; `fillGaps = "HUGE"`, `tolerance = 101` về mặc định |
| KB-4, tiêu chí 1: chữ và điều khiển | Compose UI test | `EditorFillSheetTest.fillSheet_hasTheDesignControls_andReportsChanges`: tiêu đề "Fill", "Close gaps" + "Medium · 4 px", dòng giải thích, "Tolerance" + "20%", "Fill under lines" + dòng phụ, bật; không có `SLIDER_SIZE`, `ERASE_ALL`; `SetProgress` 3 rồi 0 → `[LARGE, OFF]`, 35 → `[35]`, chạm công tắc → `[false]`, nút đóng → 1 |
| Bốn nấc | Compose UI test | `EditorFillSheetTest.gapsSlider_showsEveryLevel_switchFollowsState`: mỗi nấc hiện đúng tên; "45%"; công tắc tắt theo trạng thái |
| Số liệu thiết kế | Compose UI test | `EditorFillSheetTest.fillSheet_matchesDesignNumbers`: bảng cao 344 dp, sát đáy; "Close gaps" cách đỉnh bảng 96, trái 24, rộng 363, cao 48; dòng giải thích cách đỉnh 160, cao 32 (hai dòng); "Tolerance" 208; hàng công tắc 272, cao 48, cách đáy bảng 24 (sai số 1 dp) |
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `EditorFillSheetTest.texts_matchDesignTable`: 10 chuỗi tiếng Anh; `GapLevel.entries.map { it.px } == [0, 2, 4, 8]` |
| Chữ không bị cắt | Compose UI test | `EditorFillSheetTest.labels_notCut` và `labels_notCut_vi` (`vi-w411dp-h891dp-xxhdpi`): ở nấc "Large · 8 px", tên nấc và dòng phụ công tắc một dòng, không ba chấm, `getLineRight(0)` ≤ bề rộng node; dòng giải thích không dòng nào ba chấm |
| Từ tiếng Việt đúng chiều | Compose UI test | `EditorFillSheetTest.vi_wordsKeepTheirDirection`: "Tô màu", "Độ chênh màu" (100% tô nhiều nhất), "Vừa · 4 px", "Tắt" |
| Màn thấp | Compose UI test | `EditorFillSheetTest.smallScreen_bodyScrolls_closeStays` (`en-w360dp-h640dp-xxhdpi`): bảng dưới thanh tiêu đề (≥ 48 dp), nút đóng thấy đủ 48 dp; `performScrollTo` hàng công tắc: cao ≥ 48 dp (58 khi chạy thử, dòng phụ xuống hai dòng) và thấy trọn; chạm được |
| Cử chỉ tô | Compose UI test | `EditorCanvasGestureTest.fill_fingerFillsWhereItLeaves_noStroke_twoFingersNothing`: kéo một ngón (200, 400) → (500, 400): không vẽ dưới ngón, chưa tô khi ngón còn chạm; nhấc: không nét, một lần `onFill(frame 1, ≈(500, 400))` (sai số dưới 1 điểm ảnh); hai ngón không tô; hút màu bật thì chạm là hút, không tô; đối chứng: cọ thì vẽ, không tô |
| Giao diện | Screenshot test | `EditorScreen_tool-fill_light.png`, `EditorScreen_tool-fill_dark.png` (`EditorScreenScreenshotTest.toolFill_light/dark`, `Screen(statusBar = DesignStatusBar, sheet = FILL, tool = FILL)`) |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreen_tool-fill_small.png` (`toolFill_small`) |
| Đúng thiết kế (khi có `design/screens/`) | Screenshot test cùng tên với từng ảnh thiết kế, ảnh so sánh `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế | `EditorScreen_tool-fill_light.png`, `EditorScreen_tool-fill_dark.png` (5,9% và 9,2% khi chạy thử; câu hỏi 5) |
| Ảnh thiết kế của ticket khác | Screenshot test | Ảnh thiết kế của ticket khác (T-018, T-022, T-023, T-060, T-025 tới T-028, T-034 và sau): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` |
| KB-4, tiêu chí 1 và 4 trên máy | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-024-to-mau.txt`) | Chạm "Fill" hai lần: bảng có "Close gaps", "Medium · 4 px", dòng giải thích, "Tolerance", "20%", "Fill under lines"; Back đóng bảng; chạm canvas: không bảng, nút hoàn tác bật; ảnh `fill`, `filled` |
| Tô mượt và không tràn trên nét vẽ tay thật | Kiểm tra thủ công (máy thật: FPS, khung hình) | Trên bản staging: vẽ một vòng tay có khe nhỏ, tô bên trong ở mức mặc định, xem màu không ra ngoài và màn không khựng rõ khi chạm; tô vào khung trống 1080p; một lần hoàn tác (mục 3.4) |

Mỗi dòng "Kiểm tra thủ công" ghi nơi chạy.

**Ngoại lệ viết test trước:** chuỗi tiếng Anh và tiếng Việt, enum `GapLevel` và các lớp dữ liệu là tài nguyên và khung, có ngay ở commit test nên `texts_matchDesignTable`, `vi_wordsKeepTheirDirection` và ba test ảnh qua ngay (ảnh chuẩn mới chỉ có sau lệnh ghi ảnh). Tệp kịch bản emulator chạy ở `device-session` cuối phiên. Hai test viết lại ở mục 3.5 qua cả trước lẫn sau code (công cụ chọn vùng chưa có bảng). Các test khác đỏ trên khung rỗng (mục 4.1).

Khung rỗng của commit test (như nhánh thử 2af8e16): `GapFill.area` trả `null`, `commitFill` trả `null`, `paintFill` trả `false`, `onFill` và ba hàm của bảng rỗng, `onToolAgain` chưa có nhánh `FILL`, `EditorSheetHost` gộp `FILL` vào nhánh không vẽ, `EditorCanvas` chưa gọi `onFill`; các lớp, tag, chuỗi, tham số của `EditorSheetActions` đã có để test biên dịch.

Ghi ảnh chuẩn: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có ba ảnh `tool-fill` mới; ảnh khác đổi vì nhiễu thì trả bằng `git checkout -- <ảnh>`. Sau đó `scripts/design-compare.sh editor`, giữ hai ảnh `tool-fill` và `summary.md`, trả các ảnh so sánh khác.

### 4.1. Chạy thử

- **Đã chạy thử:** Có, ngày 2026-12-10, trên nhánh tham khảo `trial/T-024-to-mau` tạo từ `origin/trial/T-023-goi-co` (cee4f79, code thử của T-023 trên nhánh chính c0a7b16) để thử luôn chồng hai task: 2af8e16 test và khung rỗng, 95777e4 code, ảnh chuẩn, ảnh so sánh và kịch bản (26 file so với cee4f79). Không PR, không merge. Ba chỗ của bản nháp đầu sai, đã sửa trong plan: thiếu bước lấy túi (góc vuông thiếu 3 điểm mỗi góc, mục 3.1); thước "tràn" tính cả điểm trong khe (khe được tô là đúng); `outside_null` và `outsideOrNoLayer_null` qua ngay trên khung rỗng (thêm đối chứng).
- **Lệnh:** `scripts/check.sh`; `./gradlew :feature:editor:testDebugUnitTest --tests '*GapFillTest' --tests '*FillStepTest' --tests '*EditorFillTest' --tests '*EditorFillSheetTest' --tests '*EditorCanvasGestureTest' ...` trên commit khung rỗng; `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`; `scripts/design-compare.sh editor`; `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-024-to-mau.txt` (qua); test đo tạm không commit (`T024Probe`, `GapFillTimingProbe`).
- **Kết quả:** `scripts/check.sh` qua (8 phút): 3824 test JVM, 0 lỗi (editor 383, trên code thử T-023 là 3785 và 344), 195 ảnh (192 cộng ba ảnh `tool-fill`), lint, bản staging, test script, cổng chất lượng qua. Lệnh ghi ảnh chỉ tạo ba ảnh `tool-fill`, không đổi ảnh nào khác; `design-compare.sh` chỉ đổi hai dòng `tool-fill` của `summary.md`. Trên khung rỗng 34 test mới đỏ đúng lý do (`GapFill.area` `null`: "Required value was null"; tô không đổi điểm ảnh; bảng không có node; `onFill` không được gọi); qua ngay: `texts_matchDesignTable`, `vi_wordsKeepTheirDirection`, ba test ảnh. Số đo:
  - Tràn (điểm ảnh ngoài mép ngoài, vòng "Pencil" trong khung 200 × 400) theo bề dày nét 2/4/8 px, mức đóng khe và bề rộng khe: mức "Off" tràn ở mọi khe (54 704 / 54 044 / 52 700); "Small · 2 px" tràn 0 ở khe 1, 2, tràn cả khung từ khe 3; "Medium · 4 px" tràn 0 ở khe 1 tới 4, tràn cả khung từ khe 5; "Large · 8 px" tràn 0 ở khe 1 tới 8 với nét 4 và 8 px, nhưng nét 2 px khe 8 tràn 1 điểm ảnh (câu hỏi 6); khe 10, 12 tràn cả khung ở mọi mức.
  - Viền trắng (kênh đỏ từ x = 38 tới 50 ở y = 200, tô `0xFF3E63DD` có đỏ 62): bật "Fill under lines" `[142, 30, 30, 30, 46, 62, …]` (điểm mép trong 46), tắt `[142, 30, 30, 30, 142, 62, …]` (điểm mép trong 142, viền sáng); 142 ở x = 38 là mép ngoài nét trên nền trắng, ngoài vùng.
  - Thời gian trên JVM (Robolectric `NATIVE`, máy dev), khung 1080 × 1920, vòng nét 8 px khe 4 px, vùng 1 558 744 điểm: `GapFill.area` 8 tới 11 ms không đóng khe, 33 tới 45 ms ở mức 4 và 8 có lấn dưới nét; cả `commitFill` (đọc điểm ảnh, tìm vùng, bản vá, tô) 45 tới 57 ms; khung trống 43 ms. Vùng giữ 15 402 số (60 KB).
  - Bảng (411 × 891): cao 344 dp, các hàng cách đỉnh bảng 96, 160, 208, 272 dp, khớp thiết kế (338 dp với hàng công tắc 42). 360 × 640: hàng công tắc 58 dp (dòng phụ hai dòng), cuộn tới được.
  - `design-compare`: `tool-fill` sáng 5,9%, tối 9,2% (dải quảng cáo native 72 dp của thiết kế, ba quả bóng trên canvas thiết kế, vị trí con trượt; câu hỏi 5).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không quảng cáo, sự kiện, khóa DataStore, quyền hay thư viện; cài đặt tô chỉ ở `SavedStateHandle`.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module feature, 26 file khi chạy thử (gồm ảnh chuẩn, ảnh so sánh, kịch bản), đổi giao diện công khai của `EditorUiState.Ready`, `EditorSheetActions`, `EditorSheet`, `EditorViewModel` |
| B. Độ rõ của yêu cầu | 1 | Spec đã chốt, có thiết kế, câu 8 đã trả lời; AI tự quyết vài chi tiết: công tắc mặc định bật, màu tô đặc, vùng tìm trên các layer không tính nền, 2 px lấn dưới nét, thước "tràn" (mục 8) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM với ảnh thật; độ mượt trên máy và nét vẽ tay thật chỉ kiểm tay |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt`, `EditorScreen.kt`, `EditorSheets.kt`, `EditorUiState.kt`, `EditorScreenScreenshotTest.kt`, `EditorRouteTest.kt` mà T-023 (cùng phiên, trước) và T-025 tới T-028 cũng sửa |
| E. Độ mới của kỹ thuật | 2 | Thuật toán tô loang có đóng khe (biến đổi khoảng cách chamfer, nở lại, lấy túi) chưa có trong dự án nhưng là kỹ thuật phổ biến của xử lý ảnh; không API Android mới |
| **Tổng** | 8 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: chỉ trong `:feature:editor`, trừ tệp kịch bản mới ở `app/src/deviceScenarios/` (dữ liệu). Dùng mà không sửa: `CellPatch`, `EditorStep`, `FrameContent.copyArea`, `UndoHistory`, `SheetFrame`, `EditorSlider`, `SwitchRow`, `Spacing`. Không có gì đề xuất về dự án mẫu.
- **T-023 (chạy trước trong cùng phiên RUN-20261210-01). Điểm nối** (đã chạy thử chồng: nhánh thử của plan này đứng trên cee4f79 của `trial/T-023-goi-co`, không xung đột về hành vi):
  - `EditorUiState.Ready`: T-023 thêm `proUnlocked`, `proInvite` sau `eyedropper`; plan này thêm `fill` sau `eraser` và hàm `fillColor()`. Giữ cả, chú thích KDoc của `Ready` gồm câu của cả hai.
  - `uiState` (`combine` năm nguồn): T-023 đổi nguồn thứ năm thành `combine(pressureInSession, proOpen, ::Pair)` và đặt `proUnlocked`; plan này không đổi `combine` (cài đặt tô nằm trong `state`). Giữ nguyên bản của T-023.
  - Constructor `EditorViewModel`: không plan nào đổi (T-023 dùng `repository.nowMillis()`, `brushPackUnlockedAt` qua `EditorRepository`; plan này không đổi `EditorRepository.kt`, `DefaultEditorRepository.kt`, `Fakes.kt`).
  - `open()`: T-023 đổi `brush = savedBrush(proOpenNow)`, thêm cọ chờ (`pendingProBrush`), biến `sheet` và `proInvite = ...`; plan này chỉ thêm dòng `fill = savedFill()` sau `eraser = savedEraser()`. Giữ mọi dòng của T-023.
  - `setSheet`: T-023 xóa `KEY_PRO_INVITE` và đặt `proInvite = false`; plan này không sửa `setSheet` (mở bảng "Fill" đi qua nó, thẻ mời của cọ tắt như với mọi bảng khác). `updateFill`, `savedFill` đặt ngay trước `setSheet`, sau `updateEraser`.
  - `companion object`: T-023 thêm `PRO_UNLOCK_MILLIS`, `EVENT_BRUSH_PACK_UNLOCK_REWARDED`, `KEY_PRO_PENDING`, `KEY_PRO_INVITE`, `proBrushesOpen`, `latestOf`; plan này thêm `KEY_GAPS = "fillGaps"`, `KEY_TOLERANCE = "tolerance"`, `KEY_UNDER_LINES = "underLines"` sau `KEY_ERASE_ALL`. Không trùng tên khóa.
  - Hàm mới của T-023 (`onLockedBrushClick`, `onProBrushesGranted`, `pendingProBrush`) không chạm `commitStroke`; `pushStep` của plan này tách từ `commitStroke` bản nhánh chính, không đổi với T-023.
  - `EditorSheetActions`: T-023 thêm `onLockedBrushClick`, `onProBrushesGranted` sau `onColorPick`; plan này thêm bốn hàm sau chúng. `EditorRoute` nối cả sáu.
  - `EditorSheetHost`: T-023 thêm tham số `unlock: ProBrushUnlock` (thứ ba, trước `modifier`) và truyền cho `BrushSheetBody`; plan này thêm nhánh `FILL` không dùng `unlock`. `EditorScreen` của T-023 chỉ vẽ `EditorSheetHost` khi `proUnlock != null` (luôn khác `null` khi `Ready`); bảng "Fill" đi qua cùng lời gọi đó.
  - `EditorScreen`/`EditorRoute`: T-023 thêm tham số `proBrushUnlock` (có mặc định), tag `PRO_INVITE`, `PRO_WATCH`, `brushLock(kind)`; plan này thêm bốn tag sau `ERASE_ALL`. Test của plan này dựng `EditorScreen` không truyền `proBrushUnlock` (mặc định của T-023 chạy được khi không có `AdsController`: đã chạy thử).
  - `EditorScreenScreenshotTest`: T-023 thêm `proInvite` vào `Screen(...)`, `.copy(proUnlocked = false, proInvite = ...)` và `proBrushUnlock = { _, _ -> ProBrushUnlock(adRequired = true, start = {}) }`, ba test `brush-locked`; plan này thêm ba test `tool-fill` gọi `Screen(darkTheme, statusBar, sheet = FILL, tool = FILL)`. Ảnh `tool-fill` không chứa lưới cọ nên giống nhau trên nhánh chính và trên T-023.
  - Ảnh chuẩn: T-023 ghi lại ba ảnh `tool-brush` và tạo ba ảnh `brush-locked`; plan này chỉ tạo ba ảnh `tool-fill`, không ghi lại ảnh nào của T-023. Lệnh ghi ảnh của plan này ghi lại mọi ảnh của module: chỉ giữ ba ảnh `tool-fill`.
  - `summary.md` và thư mục `design/review/`: T-023 đổi dòng `brush-locked`, `tool-brush`; plan này đổi dòng `tool-fill`. `design-compare.sh` vẽ lại cả thư mục: phiên giữ bản của T-023 cho các ảnh `brush-locked`, `tool-brush` (trả bằng `git checkout` nếu chúng đổi vì nhiễu).
  - `EditorRouteTest.kt`: T-023 thêm test thưởng sau khi dựng lại activity và truyền `ProBrushUnlock` giả trong `show()`; plan này chỉ viết lại `toolAgain_notBuiltTool_showsComingSoon`. Giữ cả.
  - `strings.xml` hai thứ tiếng: T-023 thêm 8 và 4 chuỗi của cọ nâng cao; plan này thêm khối "Fill" trước khối "Color". Không trùng tên.
  - Không file nào T-023 xóa nằm trong mục 3.2 này.
- Task khác có thể xung đột: T-025 (vùng chọn, hình, chữ) thêm bảng vào `EditorSheet`, `EditorSheetHost` và sẽ đổi `EditorToolsTest`, `EditorRouteTest` đã viết lại ở đây (công cụ chọn vùng hết "Coming soon": T-025 đổi sang công cụ camera); T-027 (layer) đổi `activeLayerId`: tô ghi vào layer đang chọn, vùng vẫn tìm trên mọi layer đang hiện (câu hỏi 4); T-028 (layer 6 tới 10) không chạm tô.
- Đề xuất thứ tự chạy: sau T-023 trong cùng phiên (như danh sách RUN-20261210-01 dự kiến); trước T-025.

## 7. Điều kiện dừng riêng

- Thước đo tràn của `FillStepTest` hay `GapFillTest` đỏ ở khe 1, 2, 4 px mức mặc định sau khi đã làm đúng mục 3.1: dừng, không nới thước (tiêu chí 2 của KB-4).
- Phải sửa `CellPatch.kt`, `EditorStep.kt` hay cách `applyStep` gọi `prepare`, `pack` để làm lại một lần tô: dừng, vì đổi hành vi hoàn tác của mọi bước (T-021, T-061).
- Phải đổi ảnh chuẩn ngoài ba ảnh `tool-fill` (ngoài nhiễu vẽ đã trả bằng `git checkout`).

## 8. Câu hỏi cho người duyệt

1. **Thước "tràn" và bộ ảnh thử.** Spec chỉ ghi "bộ ảnh thử" và "không tràn ra ngoài vùng". Đề xuất của AI: hai bộ ở mục 4 (nét cứng 4 px trong mảng điểm ảnh, và vòng vẽ bằng "Pencil" dày 2, 4, 8 px có mép mịn); "tràn" là điểm được tô ra ngoài mép ngoài của vòng; điểm ảnh nằm trong chính khe được tô thì tính là lấp khe, không phải tràn. Phương án khác: thêm ảnh vẽ tay thật (tệp PNG trong `src/test/resources`) do nhóm vẽ.
2. **"Fill under lines" mặc định bật.** Thiết kế vẽ công tắc bật, spec không ghi mặc định. Đề xuất của AI: bật, như thiết kế; tắt thì người dùng thấy viền sáng ở mép mịn.
3. **Màu tô luôn đặc.** Thanh "Opacity" của bảng "Color" là độ đậm của cọ (T-060). Đề xuất của AI: tô luôn dùng màu đặc, không theo "Opacity", vì tô mờ chồng nhiều lần cho kết quả khó đoán và làm lộ viền ở mép mịn. Phương án khác: tô theo "Opacity" của cọ.
4. **Vùng tìm trên những gì, tô vào đâu.** Đề xuất của AI: vùng tìm trên mọi layer đang hiện gộp lại (người dùng thấy gì thì vùng theo đó), không tính nền dự án (nền ảnh không chia vùng); màu ghi vào layer đang vẽ, lấn dưới nét chỉ của chính layer đó (không phủ nét của layer khác). Khi có chọn layer (T-027), tô vào layer dưới nét vẫn đúng; tô ở layer trên nét thì "Fill under lines" không lấn được dưới nét của layer dưới (không có viền trắng mà có viền mép mịn của nét). Phương án khác: chỉ tìm vùng trên layer đang vẽ.
5. **Ảnh `tool-fill` lệch thiết kế 5,9% và 9,2%.** Phần lớn vì thiết kế có dải quảng cáo native 72 dp và ba quả bóng trên canvas, còn ảnh chuẩn không có (như các ảnh `tool-brush`, `tool-eraser` đã duyệt); bảng cao hơn 6 dp vì hàng công tắc 48 dp. Riêng con trượt "Close gaps": thiết kế đặt núm ở khoảng 30% (cùng chỗ với "Tolerance" 20%, có lẽ chép từ thanh kia), còn bốn nấc thì "Medium" là nấc thứ ba, núm ở 2/3. Đề xuất của AI: giữ 2/3 (núm khớp nấc), chấp nhận lệch; không sửa thiết kế.
6. **Nét 2 px ở mức "Large · 8 px".** Chạy thử: khe 8 px giữa hai đầu nét chỉ dày 2 px để lọt 1 điểm ảnh ra ngoài mép ngoài (nét 4 và 8 px: 0). Tiêu chí của spec chỉ đo khe 1, 2, 4 ở mức mặc định (đều 0 với mọi bề dày). Đề xuất của AI: chấp nhận, không thêm test cho trường hợp này; ghi để xét nếu người dùng báo.
7. **Thời gian trên máy thật.** Tô chạy trên luồng chính như nét vẽ; JVM đo 45 tới 57 ms cho cả khung 1080p. Đề xuất của AI: giữ trên luồng chính, kiểm trên bản staging (mục 4, dòng máy thật), chỉ chuyển sang luồng nền (mục 3.4) bằng ticket mới nếu thấy khựng.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện
