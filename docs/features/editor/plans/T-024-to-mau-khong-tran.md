---
ticket: T-024
title: Tô màu không tràn
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 26.8M        # trung vị cỡ M của scripts/token-usage.py estimate (18 task); chạy thử 28 file, 52 test mới, gần T-060 (33 file, 40 test, 28.7M thật) và hai vòng sửa sau rà soát
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-024: TÔ MÀU KHÔNG TRÀN

## 1. Tóm tắt

Công cụ tô của thanh công cụ: chạm canvas thì vùng tại đó được tô bằng màu đang chọn, trong một bước hoàn tác; chạm lại công cụ tô thì bảng "Fill" mở với "Close gaps" (thanh trượt bốn nấc "Off", "Small · 2 px", "Medium · 4 px" mặc định, "Large · 8 px"), dòng giải thích, "Tolerance" (20%) và công tắc "Fill under lines" (bật). Thuật toán mới, thuần Kotlin trên mảng điểm ảnh (`drawing/GapFill.kt`): so màu theo dung sai, đóng khe bằng khoảng cách chamfer 3-4 tới nét theo một quy tắc chia vùng: "lõi" là giấy cách nét hơn nửa khe, mỗi mảng lõi liền là một nhóm, mỗi điểm giấy trong nửa khe thuộc nhóm gần nhất theo đường đi; chạm vào điểm của một nhóm thì tô nhóm đó, chạm vào điểm không thuộc nhóm nào thì tô phần không nhóm liền với điểm chạm; và tô lấn 2 px dưới nét; vùng giữ dưới dạng các đoạn theo hàng (vùng vụn thì nén cùng bước) nên bước hoàn tác không cần ảnh "sau". Kiểm bằng 52 test mới (thuật toán trên bộ ảnh thử nét cứng: vòng vuông, tam giác, hình nhọn hẹp, vòng tròn có khe chéo, hai vòng lồng nhau có khe giữa cạnh và sát góc, vòng nhỏ cạnh kênh hẹp, chạm giữa, chạm góc, chạm góc cạnh khe, chạm mũi, chạm trong dải; bộ ảnh thử vẽ bằng cọ "Pencil" có mép mịn với khe 1 tới 12 px; ViewModel, bảng, cử chỉ, 3 ảnh chuẩn), 2 test có sẵn viết lại theo ADR-0031 và một kịch bản emulator. Đã chạy thử toàn bộ trên code thử của T-023 qua `scripts/check.sh` (mục 4.1): khe 1, 2, 4 px ở mức mặc định tràn 0 điểm ảnh, kể cả khi chạm sát góc hay mũi; tô cả khung 1080 × 1920 mất khoảng 20 tới 26 ms trên JVM khi đã khởi động (chưa đo trên ART), đỉnh bộ nhớ khoảng 21 MB cộng ngăn xếp tô loang. Quy tắc đã chạy trên bản chép Python với mọi bộ ảnh của ba lần rà soát trước khi viết Kotlin (mục 4.1).

Plan viết trên code của nhánh chính (c0a7b16). Trong phiên RUN-20261210-01, T-024 chạy sau T-023: mục 6 ghi các điểm nối. Code chạy thử nằm ở nhánh tham chiếu `origin/trial/T-024-to-mau` (trên code thử của T-023, không để merge). Rủi ro Cao vì tổng điểm 9 (mục 5): cần duyệt chéo.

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

Màu tô là màu đang chọn (`BrushSettings.argb`), chưa chọn thì mực của T-019 như nét cọ; luôn đặc (độ mờ của cọ không áp cho tô, câu hỏi 3). Chạm trúng một nét thì cả nét nối với điểm chạm (theo dung sai) đổi màu, không đóng khe (câu hỏi 8). Vùng tô tìm trên những gì các layer đang hiện cho thấy, không tính nền của dự án (nền là giấy: tô lên giấy trắng hay ảnh nền không tách vùng theo ảnh nền), và màu ghi vào layer đang vẽ (`activeLayerId`, layer trên cùng tới T-027), kể cả khi layer đó đang ẩn (như nét cọ hôm nay; T-027 quyết có chặn vẽ trên layer ẩn không); câu hỏi 4.

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_tool-fill_light`, `EditorScreen_tool-fill_dark`. Số liệu lấy từ `design/context/EditorScreen_tool-fill_light.md` và bản tối.

ADR liên quan: ADR-0001 (chỉ `:feature:editor` và một kịch bản ở `app/src/deviceScenarios/`), ADR-0019 (log không ghi màu hay tọa độ), ADR-0020 (thiết kế, ảnh chuẩn), ADR-0029, ADR-0031 (test có sẵn), ADR-0046 (không thêm khóa Remote Config).

## 3. Giải pháp

### 3.1. Cách làm

**Tổng quan.** Mọi thứ nằm trong `:feature:editor`. Ba phần: (a) thuật toán và bước hoàn tác ở `drawing/`; (b) trạng thái và hàm mới của `EditorUiState`, `EditorViewModel`; (c) bảng "Fill" và cử chỉ tô ở canvas. Nguyên tệp đã chạy thử ở nhánh tham chiếu `origin/trial/T-024-to-mau`: phiên đọc bằng `git show origin/trial/T-024-to-mau:<đường dẫn>` (phần của T-024: `git diff cee4f79 origin/trial/T-024-to-mau`; 2af8e16 là commit test và khung rỗng), không merge nhánh đó. Nhánh thử đứng trên code thử của T-023: phiên làm theo đúng các tệp đó, chỉ giữ thêm phần của T-023 ở những chỗ mục 6 ghi.

**(a) Vẽ.**

- File mới `drawing/GapFill.kt`, thuần Kotlin, không có `Bitmap` (test chạy không cần canvas):
  - `data class FillSpec(closeGapsPx: Int, tolerancePercent: Int, underLines: Boolean)`.
  - `class FillArea(width, runs: IntArray, left, top, right, bottom)`: vùng tô là các đoạn liền theo hàng, mỗi đoạn ba số (chỉ số điểm ảnh đầu `y * width + x`, độ dài, loại `INSIDE` hay `UNDER`); `count(kind)`, `forEachPixel { index, kind -> }`. Khung 1080 × 1920 tô cả vùng trong vòng: khoảng 15 400 số (60 KB) mỗi bước. Vùng vụn (ví dụ quanh các chấm của "Chalk", "Spray", "Grain") có nhiều đoạn hơn: trường hợp xấu nhất đo được (chấm cách một điểm ảnh trên cả khung) là 1 037 760 đoạn, 12 MB; `FillStep.pack` nén các đoạn quá `PACK_RUNS_ABOVE` (65 536 số, 256 KB) bằng `Deflater` sau khi đổi điểm đầu mỗi đoạn thành bước so với đoạn trước: 12 MB còn 75 KB trong 16 ms.
  - `typealias FillAreaFinder = (IntArray, Int, Int, Int, Int, FillSpec) -> FillArea?` (điểm nối cho test hết bộ nhớ).
  - `object GapFill { const val UNDER_LINES_PX = 2; fun area(pixels: IntArray, width, height, x, y, spec): FillArea? }`, `null` khi điểm chạm ngoài khung. Một quy tắc chia vùng, không ngoại lệ theo ca:
    1. Điểm ảnh "mở" là điểm có alpha và từng kênh đã nhân alpha cách điểm chạm không quá `round(tolerancePercent × 255 / 100)` (20% là 51). Các điểm còn lại là nét. Chạm vào thứ đã vẽ (alpha của điểm chạm lớn hơn ngưỡng) là chạm trúng nét: mọi điểm mở nối với nó (bốn hướng) đổi màu, không đóng khe. Mức "Off" cũng không đóng khe: các điểm mở nối với điểm chạm.
    2. Đóng khe `g` px, `r = ceil(g / 2)` (1, 2, 4): khoảng cách chamfer 3-4 (hai lượt quét, `ShortArray`) từ mỗi điểm tới nét gần nhất; "lõi" là điểm mở cách nét hơn `3r` (hơn `r` px), nên khe rộng tới `g` px không có lõi bên trong. Mỗi mảng lõi liền (bốn hướng) là một "nhóm": một khoảng rộng hơn khe đóng.
    3. Mỗi điểm mở cách lõi không quá `r` bước (tám hướng, bước chéo chỉ giữa hai điểm mở, không cắt qua góc nét) thuộc nhóm ít bước nhất; cách đều hai nhóm thì không thuộc nhóm nào (giữa một khe). Tường thẳng và điểm góc của góc vuông đều cách lõi đúng `r` bước, nên thân hình tô đủ tới sát nét, kể cả góc.
    4. Chạm vào điểm của một nhóm: tô nhóm đó (lõi và mọi điểm thuộc riêng nó). Chạm vào điểm không thuộc nhóm nào (dải, đầu nhọn hẹp hơn khe đóng, giữa khe): tô các điểm không thuộc nhóm nào liền với điểm chạm (bốn hướng). Vùng tô luôn chứa điểm chạm.
    5. "Fill under lines": điểm của nét cách vùng không quá `3 × UNDER_LINES_PX` (chamfer) là loại `UNDER`.
    - Vì sao không tràn: khe rộng tới `g` px không có lõi; điểm trong khe thuộc nhóm gần hơn hay không thuộc nhóm nào; bên kia nét cách lõi bên này hơn `r` bước (phải đi qua cả bề dày nét), nên không thuộc nhóm bên này. Giới hạn tự nhiên: nét chỉ 2 px với khe đúng `2r` ở mức "Large" (đường đi qua khe ngắn), hình mà bề trong hẹp hơn khe đóng (thành dải), đầu nhọn và góc rất hẹp, chỗ dải gặp khe phình ra thành một nhóm nhỏ (câu hỏi 6).
    - Cách tính: chỉ cần nhóm của điểm chạm so với mọi nhóm khác. Tìm lõi gần điểm chạm nhất bằng duyệt theo chiều rộng tám hướng trong `r` bước (`walk`, ô vuông riêng `(2r + 1)²`); nhóm của lõi đầu tiên tô loang vào `inside`; có lõi khác nhóm cùng số bước thì điểm chạm ở giữa khe. Một byte mỗi điểm (`owner`): bốn bit số bước (15 là xa hơn `r`), hai bit chủ (nhóm chạm, nhóm khác); lõi bước 0; `r` lượt quét cả khung, điểm chưa có bước nhận bước kế và mọi chủ của các điểm bên cạnh ở bước trước (`stepFromCore`).
    - Bộ nhớ, `n` điểm ảnh (`n` = 2 073 600 ở 1080p): mảng vào `4n` byte, ba mảng cờ (`open`, `core`, `inside`) `3n`, `owner` `n`, khoảng cách `2n` (dùng lại cho lúc tìm lõi và lúc lấn dưới nét): khoảng 21 MB, cộng ngăn xếp tô loang (một số mỗi đoạn hàng đang chờ). Không cấp gì theo cỡ một mảnh.
- File mới `drawing/FillStep.kt`:
  - `class FillStep(frameId, layerId, area: FillArea, argb: Int, before: CellPatch) : EditorStep`, nhãn log `fill`. `prepare`, `pack` của `before`; `undo` trả `before` (như `StrokeStep`); `redo` vẽ lại `area` bằng `argb` (`paintFill`), cho đúng các điểm ảnh cũ vì sau hoàn tác ô đã về đúng trạng thái trước lần tô. Không giữ ảnh "sau": `applyStep` chỉ gọi `prepare` trước hoàn tác, nên ảnh sau bị nén sẽ không mở lại được khi làm lại.
  - `FrameContent.kt`: tham số cuối mới của constructor `internal val findFillArea: FillAreaFinder = GapFill::area` (như `copyArea`: test thay bằng một hàm ném `OutOfMemoryError`).
  - `FillStep` giữ `runCount`, `runsKept`, `packedBytes` (cho test), khung của vùng; `pack` nén các đoạn khi quá `PACK_RUNS_ABOVE` và bỏ mảng gốc; `redo` giải nén tạm cho lần làm lại đó (không giữ lại).
  - `fun FrameContent.commitFill(layerId, x: Int, y: Int, spec, argb): FillStep?`: `null` khi không có layer đó, điểm ngoài khung, vùng rỗng, hay tô không đổi điểm ảnh nào (tô lại cùng màu). Điểm ảnh để tìm vùng là các layer đang hiện gộp lại, không nền: không layer nào có ảnh thì mảng toàn 0, một layer thì `getPixels` của nó, nhiều layer thì vẽ chồng vào một ảnh tạm rồi `getPixels` (ảnh tạm thả ra trước khi tìm vùng). Vùng do `findFillArea`. Màu đặt alpha 255. Đọc khung của vùng của ô một lần (`getPixels`, ô trống thì mảng 0), tô trên mảng đó và biết có điểm nào đổi; không đổi thì `null`. Có đổi thì `before = CellPatch.capture(cell, Rect(area.left, area.top, area.right, area.bottom), copyArea)` (ô trống thì bản vá rỗng: hoàn tác về không ảnh, như T-061), rồi `setPixels` (ô chưa có ảnh thì tạo), `cell.edited = true`. `OutOfMemoryError` khi tìm vùng thì chưa có gì đổi.
  - `internal fun FrameContent.paintFill(layerId, area, argb): Boolean` (làm lại): cùng cách đọc, tô, ghi khung. Điểm `INSIDE` thành `argb`, điểm `UNDER` có alpha từ 1 tới 254 thành "điểm cũ trên màu" (`c × a + màu × (255 − a)`, alpha 255); điểm `UNDER` trong suốt hay đặc giữ nguyên (không phủ nét của layer khác, nét đặc không đổi).

**(b) Trạng thái và ViewModel.**

- `EditorToolSettings.kt`: `data class FillSettings(gaps: GapLevel = MEDIUM, tolerancePercent = 20, underLines = true)` với `fun spec(): FillSpec`; `enum class GapLevel(px, @StringRes label) { OFF(0), SMALL(2), MEDIUM(4), LARGE(8) }`; `EditorSheet` thêm `FILL` (trước `MORE`; `atBottom` đúng).
- `EditorUiState.Ready` thêm `fill: FillSettings = FillSettings()` (sau `eraser`) và `fun fillColor(): Int = brush.argb ?: EditorBrushDefaults.pencil(project.background).argb`. `strokeSpec()` không đổi (công cụ tô vào nhánh `else`, `null`).
- `EditorViewModel`:
  - `onToolAgain`: thêm `EditorTool.FILL -> onSheetOpen(EditorSheet.FILL)`.
  - Hàm mới, bỏ qua khi không `Ready`: `onGapsChange(level)` (log `info` "Fill gaps: <LEVEL>"), `onToleranceChange(percent)` (kẹp vào `ToolLimits.percents`, không log), `onUnderLinesChange(on)` (log "Fill under lines: on|off"), cùng đi qua `updateFill` (ghi ba khóa `fillGaps`, `tolerance`, `underLines` của `SavedStateHandle`). `open()` đọc lại qua `savedFill()`; tên nấc lạ hay dung sai ngoài 0..100 thì về mặc định.
  - `onFill(frameId, x: Float, y: Float)`: như `onStroke`, chờ `historyJob` đang chạy (hoàn tác đang mở nén) rồi mới `commitFill`, kiểm `historyGeneration`. `commitFill` riêng: bỏ qua khi không `Ready`, khung khác khung đang mở, công cụ khác `FILL`, hay đang hút màu; tọa độ `floor`; gọi `frame.commitFill(activeLayerId, x, y, fill.spec(), fillColor())` trong `try`, `OutOfMemoryError` thì log `warn` "Fill: no memory", không tô, lịch sử và `revision` không đổi (tìm vùng cần khoảng 10 byte mỗi điểm ảnh của khung, 21 MB ở 1080p). Có bước thì `pushStep`, log `debug` "Fill: gaps=<px>", `markUnsaved()`, `packLater(step)`. Không gọi `markFirstStrokeOnce`.
  - Tách đoạn cuối của `commitStroke` (đẩy bước vào lịch sử, xóa lịch sử khi `patchLost`, tăng `revision`, `canUndo`, `canRedo`) thành `private fun pushStep(current, step)`, dùng cho cả nét và tô; `patchLost()` thêm `is FillStep -> before.lost`.
- Không thêm sự kiện phân tích, khóa DataStore, khóa Remote Config.

**(c) Giao diện.**

- `EditorSheets.kt`: `EditorSheetActions` thêm `onGapsChange: (GapLevel) -> Unit`, `onToleranceChange: (Int) -> Unit`, `onUnderLinesChange: (Boolean) -> Unit`, `onFill: (FrameId, Float, Float) -> Unit`, mặc định rỗng. `EditorSheetHost` thêm nhánh `FILL -> SheetFrame("Fill") { FillSheetBody(state.fill, actions) }`. `FillSheetBody`: `EditorSlider("Close gaps", tên nấc, value = gaps.ordinal, range = GapLevel.entries.indices, tag SLIDER_GAPS)`, dòng giải thích `bodySmall` `onSurfaceVariant` (tag `GAPS_HINT`), `EditorSlider("Tolerance", "20%", 0..100, tag SLIDER_TOLERANCE)`, `SwitchRow("Fill under lines", supporting = "No white edge between the line and the color", tag UNDER_LINES)`. Khoảng cách 16 dp của thân bảng có sẵn; bảng cao 344 dp (thiết kế 338: hàng công tắc 48 thay 42 vì vùng chạm, như bảng "Eraser").
- `EditorCanvas.kt`: tham số `onFill`; `filling = !eyedropper && tool == FILL`; khi nhấc ngón, hút màu thắng, rồi tô: `onFill(frameId, điểm cuối)` theo điểm ảnh của canvas (như hút màu); không vẽ nét đang kéo (`strokeSpec()` là `null`); `drawEnabled` thêm `filling`. Hai ngón vẫn hủy (`onStrokeCancel`), nên không tô.
- `EditorWorkspace.kt`: truyền `onFill = actions.onFill` cho `EditorCanvas`.
- `EditorScreen.kt`: `EditorRoute` nối bốn hàm mới vào `EditorSheetActions`; `EditorTestTags` thêm `SLIDER_GAPS`, `GAPS_HINT`, `SLIDER_TOLERANCE`, `UNDER_LINES`. `BackHandler` đóng bảng và chỗ thông báo khi bảng đáy mở đã chung cho mọi `EditorSheet`.
- Chuỗi (`values/`, `values-vi/`): `editor_sheet_fill` "Fill" / "Tô màu"; `editor_slider_gaps` "Close gaps" / "Khép khe hở"; `editor_gaps_off` "Off" / "Tắt"; `editor_gaps_small` "Small · 2 px" / "Nhỏ · 2 px"; `editor_gaps_medium` "Medium · 4 px" / "Vừa · 4 px"; `editor_gaps_large` "Large · 8 px" / "Lớn · 8 px"; `editor_gaps_hint` "Small gaps in your lines close automatically, so the color stays inside." / "Khe hở nhỏ trên nét tự khép lại, nên màu không tràn ra ngoài."; `editor_slider_tolerance` "Tolerance" / "Độ chênh màu" (100% tô được nhiều nhất: chữ nói màu được phép khác bao nhiêu, không phải độ chính xác); `editor_under_lines` "Fill under lines" / "Tô lấn dưới nét"; `editor_under_lines_hint` "No white edge between the line and the color" / "Không còn viền trắng giữa nét và màu". Biểu tượng `format_color_fill` của nút tô đã có từ T-018.

**Đoạn chính đã chạy thử** (`drawing/GapFill.kt`, `closedArea`; nguyên tệp ở nhánh tham chiếu, gồm `nearestCores`, `stepFromCore`, `walk`, `floodInto`, `distanceTo`):

```kotlin
distanceTo(distance, width, height) { !open[it] }
val core = BooleanArray(size)
for (i in 0 until size) core[i] = open[i] && distance[i] > reach
val seed = y * width + x
val nearest = nearestCores(open, core, width, height, x, y, radius)
if (nearest.isNotEmpty()) floodInto(width, height, nearest[0], inside) { core[it] }
val tie = nearest.any { !inside[it] }
val owner = ByteArray(size)
for (i in 0 until size) {
    owner[i] = when {
        core[i] && inside[i] -> TAPPED
        core[i] -> OTHER
        else -> NO_STEP
    }.toByte()
}
stepFromCore(open, owner, width, height, radius)
if (nearest.isNotEmpty() && !tie) {
    for (i in 0 until size) {
        val o = owner[i].toInt()
        inside[i] = open[i] && o and STEP_MASK != NO_STEP && o and OWNERS == TAPPED
    }
    return
}
inside.fill(false)
floodInto(width, height, seed, inside) {
    val o = owner[it].toInt()
    open[it] && (o and STEP_MASK == NO_STEP || o and OWNERS == OWNERS)
}
```

Lịch sử: bốn vòng trước vá từng ca cạnh trên cách "lõi gần điểm chạm, nở lại, lấy túi" (thiếu góc; túi qua dải sát nét; tìm điểm bắt đầu quanh bán kính `r`; tìm bốn hướng; dải giữa hai viền bị coi là túi; vùng không chứa điểm chạm; ngoại lệ "lõi nhỏ" làm tô cả kênh hẹp cạnh vòng nhỏ). Vòng này thay hẳn bằng quy tắc chia vùng ở trên, chạy trước trên bản chép Python với mọi bộ ảnh của các lần rà soát (mục 4.1), rồi mới viết Kotlin.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/GapFill.kt` | `FillSpec`, `FillArea`, `GapFill.area` (mục 3.1 a) |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FillStep.kt` | `FillStep`, `commitFill`, `paintFill` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | Tham số cuối `findFillArea: FillAreaFinder = GapFill::area` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `FillSettings`, `GapLevel`, `EditorSheet.FILL` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.fill`, `Ready.fillColor()` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `onToolAgain(FILL)`, ba hàm của bảng, `onFill`, `commitFill`, `pushStep`, `updateFill`, `savedFill`, ba khóa, `patchLost` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Bốn hàm của `EditorSheetActions`, nhánh `FILL`, `FillSheetBody` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Tham số `onFill`, nhánh tô khi nhấc ngón |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Truyền `onFill` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối bốn hàm trong `EditorRoute`, bốn tag |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 10 chuỗi (mục 3.1 c) |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | 10 chuỗi dịch |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/GapFillTest.kt` | Thuật toán trên ảnh thử nét cứng (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FillStepTest.kt` | Tô trên khung với vòng vẽ bằng "Pencil", hoàn tác, lấn dưới nét (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorFillTest.kt` | ViewModel (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorFillSheetTest.kt` | Bảng "Fill" trên `EditorScreen` (mục 4) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository.fillAreaFails` (khung của `contentOf` ném `OutOfMemoryError` khi tìm vùng), tham số `findFillArea` của `sampleFrameContent` |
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

Không sửa `CellPatch.kt`, `CanvasGestures.kt`, `EditorStep.kt`, `EditorRepository.kt`, `DefaultEditorRepository.kt`; `readyState()` của `Fakes.kt` không cần tham số `fill` (test dùng `.copy(fill = ...)`).

`docs/features/editor/design/review/summary.md` và hai ảnh `_compare.png` do `scripts/design-compare.sh editor` ghi lại (khi chạy thử: `tool-fill` sáng 5,9%, tối 9,2%; các dòng khác không đổi; script xóa và vẽ lại cả thư mục `review/`, nên phiên trả mọi ảnh `_compare.png` khác đã đổi vì nhiễu bằng `git checkout -- <ảnh>`; `summary.md` cũng được viết lại: dòng phần trăm nào khác hai dòng `tool-fill` mà đổi (ví dụ chạy trên Linux vẽ lệch chút ít) thì phiên sửa tay `summary.md` để chỉ hai dòng `tool-fill` đổi so với nhánh chính). Bốn nơi khác có chữ `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` là chương trình ghi ra chính tệp này (plan không sửa, chỉ chạy); `scripts/device-session.sh` và `.github/workflows/device-session.yml` nói tới `summary.md` của thư mục phiên thử, một tệp khác cùng tên; `scripts/tests/run.sh` kiểm các script đó trên dữ liệu thử của riêng nó.

Nơi khác đọc các file bị đổi: `grep -rn "EditorScreen_tool-fill" scripts/ .github/ */src/test` chỉ thấy `EditorScreenScreenshotTest.kt`; `scripts/design-compare.sh editor` so ảnh cùng tên với ảnh thiết kế. Tệp kịch bản mới được `scripts/device-session.sh` đọc ở cuối phiên (mọi tệp trong `src/deviceScenarios/`); `timeout: 200` nằm trong ngân sách mặc định của T-022. Tên tệp `T-024-to-mau.txt` khác tệp có sẵn `T-024-mo-app-tu-choi-dong-y.txt` (mã T-024 của dự án mẫu, cùng số khác ticket); hai tệp cùng chạy.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ riêng; đi chung `feature_editor_enabled` (spec mục 8).
- Quảng cáo: Không chạm (bảng "Fill" thuộc nhóm "màn hình không có quảng cáo" của spec mục 5).
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `android.graphics.Bitmap.getPixels`, `setPixels`, `Canvas.drawBitmap` (khung Android), Compose có sẵn trong `:feature:editor`.

### 3.4. Phương án dự phòng

Không có phương án dự phòng trong phiên cho thuật toán: phiên làm đúng mục 3.1, không chuyển hướng.

- **Kịch bản emulator:** `app/src/deviceScenarios/T-024-to-mau.txt` chỉ chạy ở `device-session` cuối phiên, sau merge. Tệp sai (bước không khớp màn thật) thì phiên ghi phản hồi mức `nang` kèm ảnh và dòng `- [ ]` ở mục Cần người kiểm tra của báo cáo, sửa tệp ở phiên sau; đó không phải điều kiện dừng (như T-023, mục 3.4).

- **Điểm chưa chắc (để ticket sau, không phải dự phòng của phiên):** thời gian tô trên máy thật. Trên JVM HotSpot (máy dev, Robolectric `NATIVE`) cả lần tô khung 1080 × 1920 mất 20 tới 26 ms khi đã khởi động (lần đầu tới khoảng 80 ms; vùng gạch chéo mau ở mức 8 tới 112 ms, vùng vụn xấu nhất 140 ms); chưa đo trên ART, máy tầm trung có thể chậm hơn vài lần, mà tô chạy trên luồng chính (như nét vẽ), và cấp khoảng 21 MB mỗi lần chạm (cộng ngăn xếp tô loang). Nếu người kiểm trên bản staging báo màn khựng rõ (dòng máy thật ở mục 4) hay thấy "Fill: no memory" trong phiên thử máy, mở ticket mới: tìm vùng trên `Dispatchers.Default` qua kho (như `packPatch`), giữ `onFill` trong chuỗi `historyJob`, dùng lại bộ đệm giữa các lần chạm.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` (xem cuối mục) liệt kê test có sẵn. Các hành vi đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm lại công cụ tô gửi `ComingSoon` | Chạm lại công cụ tô mở bảng "Fill" (`onToolAgain`: `FILL -> onSheetOpen(FILL)`) | `EditorToolsTest.toolAgain_opensBrushSheet_otherToolsComingSoon` (đoạn cuối dùng `FILL` làm công cụ chưa có bảng) | Viết lại tại chỗ (ADR-0031; ý định: "công cụ chưa có bảng gửi Coming soon, chọn công cụ khác đóng bảng"): thay `EditorTool.FILL` bằng `EditorTool.SELECT` trong ba dòng cuối (`onToolClick(SELECT)`, `assertNull(sheet)`, `onToolAgain(SELECT)`, `assertNull(sheet)`), giữ `assertEquals(listOf(EditorEffect.ComingSoon), effects)`; chú thích "the fill tool too (T-024); the other tools have none yet (T-025)". Đối chứng: `EditorFillTest.toolAgain_fill_opensFillSheet` khẳng định `FILL` mở bảng và không có `ComingSoon` |
| Như trên, qua màn thật | Như trên | `EditorRouteTest.toolAgain_notBuiltTool_showsComingSoon` (chạm `FILL` hai lần, chờ "Coming soon") | Viết lại tại chỗ, cùng tên: chạm `EditorTool.SELECT` hai lần, `assertMessageAfter("Coming soon")`, `assertTrue(!exists(SHEET))` giữ nguyên |
| Một ngón với công cụ tô không làm gì | Nhấc ngón gọi `onFill`, vẫn không có nét | `EditorCanvasGestureTest.otherTool_movesButDoesNotDraw` (tô là "công cụ khác", câu "one finger with another tool draws nothing" đếm `strokes`) | Giữ: câu chỉ đếm nét, vẫn đúng (`onFill` mặc định rỗng trong test đó). Hành vi mới kiểm ở `fill_fingerFillsWhereItLeaves_...` |
| Nét với công cụ tô bị bỏ | Giữ | `EditorViewModelTest.strokeIgnored_changesNothing` (`onToolClick(FILL)` rồi `onStroke`) | Giữ: `commitStroke` vẫn bỏ nét khi công cụ là tô |
| `commitStroke` tự đẩy bước vào lịch sử | Đoạn đó tách thành `pushStep`, cùng hành vi | `EditorUndoTest`, `EditorEraserColorTest.eraseAll_noMemoryForPatch_clearsHistory`, các test T-061 về `history cleared (no memory)` | Giữ nguyên (đổi cấu trúc, không đổi hành vi; log "Undo: history cleared (no memory)" giữ chữ) |
| `FrameContent` có 7 tham số constructor | Thêm tham số cuối `findFillArea` có mặc định | Mọi test dựng `FrameContent(...)` hay `sampleFrameContent(...)` | Giữ: tham số mới ở cuối, có mặc định |
| `EditorSheetActions`, `EditorSheet`, `EditorUiState.Ready` có thêm trường | Trường mới có mặc định | Mọi test dựng `EditorSheetActions(...)`, `readyState(...)`, `EditorSheet.entries` | Giữ: tham số mới có mặc định; không test nào duyệt `EditorSheet.entries` mà khẳng định số giá trị |

Kết quả `scripts/existing-tests.py` (sau khi thêm `FrameContent.kt` vào mục 3.2): 859 test dùng tên hay tag của các file plan sửa; 68 ở nhóm "Cần xem trước" (42 trong số đó của module khác, `:core:ads`, `:feature:export`, `:feature:loading` và các module khác, chỉ trùng chữ chung như `width`, `height`, `Ready`, `open`, `frame`). Các test editor mới vào nhóm vì `FrameContent`: `DefaultEditorRepositoryTest.loadFrame_*`, `pack_encodesPngAndRecycles`, `EraseAllTest.softErase_undoRestoresExactly`, `FrameContentTest.commit_onlyActiveLayer`: dựng hay đọc `FrameContent` qua constructor có sẵn, tham số mới có mặc định, giữ nguyên. Đã đọc các test "Cần xem trước" của editor: `EditorEraserColorSheetsTest` (`colorSheet_matchesDesignNumbers`, `eraserSheet_matchesDesignNumbers`, `lowWindow_colorAndEraserSheetsFit`, `moreMenu_hasEyedropper_matchesDesign`, `moreMenu_tapOutside_dismisses_noStroke`, `touchTargets_atLeast48dp`), `EditorSheetsTest` (`brushSheet_hasEightBrushesThreeSlidersAndSwitch`, `brushSheet_matchesDesignNumbers`, `lowWindow_sheetScrolls_closeVisible`, `sheet_takesTouches_noStroke`, `touchTargets_atLeast48dp`), `EditorRouteTest.recreate_keepsBrushAndSheet`, `recreate_keepsStrokeAndViewport_dropsUnfinished`, `EditorScreenScreenshotTest.colorPicker_dark` và năm test bố cục của `EditorScreenTest`: chúng đo bảng "Brush", "Eraser", "Color", menu "thêm" và bố cục màn, mà plan này không đổi (bảng "Fill" là nhánh mới của `EditorSheetHost`, `SheetFrame`, `EditorSlider`, `SwitchRow` không sửa); giữ nguyên. Sáu test `SampleScreenTest.*` của `:feature:sample` chỉ trùng chữ `Ready`. Chạy thử: cả các test đó qua trên code mới (mục 4.1).

## 4. Kiểm thử

Mọi test dưới đây đã viết và chạy thử (mục 4.1); tên và câu khẳng định lấy từ nhánh tham chiếu (`git show origin/trial/T-024-to-mau:<tệp>`), phiên chép nguyên. Bộ ảnh thử của `GapFillTest`: khung 200 × 200 trong suốt, vòng vuông nét `0xFF1E1E24` dày 4 px, trong 100 × 100 từ (44, 44), khe cắt ở giữa cạnh phải; "tràn" là điểm của vùng ngoài mép ngoài vòng (40..147). Bộ ảnh thử của `FillStepTest`: khung 200 × 400 nền trắng, hai layer, vòng vẽ bằng `BrushSpec(PENCIL, 4f, 0xFF1E1E24, 100)` qua tâm nét (40.5, 100.5)–(160.5, 300.5) (nửa điểm ảnh để có mép mịn), cạnh phải cắt bằng hai nét cách nhau `gap + 4` giữa hai điểm cuối (đầu tròn); "tràn" là điểm màu tô ngoài mép ngoài + 1 px.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-4, tiêu chí 2: khe 1, 2, 4 px ở mức mặc định không tràn | Unit test (thuần) | `GapFillTest.mediumGaps_gapsOf1To4_doNotSpill_andFillTheWholeInside`: khe 0, 1, 2, 4, `FillSpec(4, 20, false)`, chạm (94, 94): tràn 0 và đủ 10 000 điểm trong vòng là `INSIDE` |
| KB-4, tiêu chí 2, đối chứng | Unit test (thuần) | `GapFillTest.gapsOff_control_spillsThroughOnePixel`: khe 1, `closeGapsPx = 0`: tràn hơn nửa khung |
| KB-4, tiêu chí 2, nét cọ thật | Unit test (Robolectric `NATIVE`) | `FillStepTest.pencilRing_gapsOf1To4_medium_doNotSpill`: khe 1, 2, 4, `commitFill(top, 100, 200, FillSpec(4, 20, true), GREEN)`: tâm là `GREEN`, tràn 0 |
| KB-4, tiêu chí 2, đối chứng nét cọ | Unit test (Robolectric) | `FillStepTest.gapsOff_control_spills`: khe 4, `closeGapsPx = 0`: tràn hơn nửa khung |
| KB-4, tiêu chí 2: chạm sát góc | Unit test (thuần) | `GapFillTest.cornerTap_gapsOf1To4_doNotSpill_andFillTheWholeInside`: bốn điểm góc trong (44, 44), (143, 44), (44, 143), (143, 143); (mức, khe) = (4, 1), (4, 2), (4, 4), (2, 1), (2, 2), (8, 4): tràn 0 và đủ 10 000 điểm |
| KB-4, tiêu chí 2: hai vòng lồng nhau | Unit test (thuần) | `GapFillTest.nestedRings_stripBetween_doesNotSpill`: khung 120, vòng ngoài kín, vòng trong 27..93 có khe giữa cạnh phải, dải giữa hai vòng; nét 2 và 4 px, dải 1, 2, 3 px, khe 1, 2, 4 mức 4; nét 4 px dải 6 khe 8 mức 8; chạm (60, 60): không điểm nào ngoài 27..93, đủ `(66 − 2 × nét)²` điểm trong. Hạn chế đã biết: nét 2 px dải 6 khe 8 mức 8: tràn ≤ 10. Chạm trong dải ((93 + dải / 2, 40) và (…, 60); nét 2 dải 2 khe 1 mức 4, nét 4 dải 3 khe 4 mức 4, nét 2 dải 6 khe 8 mức 8): vòng trong không nhận màu (≤ 10 ở ca nét 2 px mức 8), không gì ra ngoài vòng ngoài; chạm ở y 40 tô cả dải trừ nhóm nhỏ chỗ dải gặp khe (0, 18, 60 điểm), chạm ở y 60 (trên nhóm đó) tô riêng nhóm đó (18, 54 điểm; ca dải 2 khe 1 không có nhóm này, tô cả dải). Đối chứng: dải 10 px (có lõi riêng), khe 6 mức 4: hơn `66²` điểm |
| KB-4, tiêu chí 2: khe sát góc vòng trong | Unit test (thuần) | `GapFillTest.nestedRings_gapAtTheCorner_tapOnTheInnerCorner_fillsTheInnerRing`: khe của vòng trong ngay dưới nét trên; nét 2 dải 2 khe 1, 2 mức 4, nét 2 dải 6 khe 4 mức 8; chạm (89, 29), (90, 29), (90, 30): tràn 0, đủ 3 844 điểm trong |
| KB-4, tiêu chí 2: vòng nhỏ cạnh kênh hẹp | Unit test (thuần) | `GapFillTest.smallRingBesideChannel_tapInTheRing_leavesTheChannel`: khung 160 × 120, vòng tròn nét 2 px tâm (80, 70), khe ở đỉnh thông ra một kênh kín cao 2 tới 4 px chạy dọc trên vòng; bán kính 5, 6 khe 1, 2 kênh 2, 3 mức 4; bán kính 7, 9 khe 1, 4 kênh 2, 4 mức 8; chạm tâm: kênh 0 điểm, đủ điểm trong vòng |
| KB-4, tiêu chí 2: chạm góc cạnh khe | Unit test (thuần) | `GapFillTest.cornerBesideGap_tapOnTheCorner_doesNotSpill`: vòng 20..70 nét 2 px, khe ở cạnh phải ngay dưới nét trên; (mức, khe) = (4, 1), (4, 2), (8, 4); chạm (67, 22), (66, 22), (67, 23): tràn 0, đủ `46²` điểm trong. Hạn chế đã biết: khe 8 mức 8, chạm (67, 22): vùng chứa điểm chạm, tràn đúng 5 599 điểm (câu hỏi 6) |
| Hình nhọn hẹp | Unit test (thuần) | `GapFillTest.narrowWedge_tipLeftOut_recordsTheLimit`: hình nhọn nét 2 px, đỉnh (10, 60), đóng ở x 188, chạm (150, 60): không gì ra ngoài; thiếu ≤ 36 điểm ở 15° mức 4, ≤ 82 ở 20° mức 8, ≤ 14 ở 30° mức 4, ≤ 54 ở 30° mức 8 (đầu nhọn và hai góc nhọn ở nét đóng; câu hỏi 6) |
| KB-4, tiêu chí 2: chạm sát mũi nhọn | Unit test (thuần) | `GapFillTest.triangleTipTap_doesNotSpill` (viết lại theo quy tắc mới: chạm (100, 28) ở mũi trên, phần mũi hẹp hơn khe đóng, tô riêng mũi đó, 1 tới 20 điểm, chứa điểm chạm; các điểm chạm khác tô cả tam giác): tam giác (100, 20), (30, 180), (170, 180), nét là điểm cách cạnh ≤ 2 px, khe 4 px ở giữa đáy (x 98..101, y ≥ 170); chạm (100, 28), (100, 29), (35, 176), (36, 175), (164, 176), (163, 175) (mỗi điểm phải là điểm mở): không điểm nào ngoài tam giác cách cạnh hơn 3 px, hơn 8000 điểm `INSIDE`; đối chứng: chạm (100, 28) không đóng khe thì hơn nửa khung |
| KB-4, tiêu chí 2: khe chéo | Unit test (thuần) | `GapFillTest.roundRing_angledGaps_doNotSpill`: vòng tròn tâm (100, 100), nét 40..44 px, khe 1, 2, 4 px cắt ngang tia 0°, 22,5°, 45°: không điểm nào xa tâm hơn 45 px, hơn 4900 điểm `INSIDE`; đối chứng: khe 6 px ở mỗi góc thì tràn |
| KB-4, tiêu chí 2: chạm sát góc, nét cọ thật | Unit test (Robolectric) | `FillStepTest.pencilRing_cornerTaps_doNotSpill`: khe 1, 2, 4, chạm (43, 103), (157, 103), (43, 297), (157, 297) (điểm mở đầu tiên trong mỗi góc): tâm `GREEN`, tràn 0 |
| Chạm trúng nét | Unit test (thuần, Robolectric) | `GapFillTest.tapOnLine_takesTheConnectedLineOnly` (chạm (41, 94) trên vòng kín: đúng `108² − 100²` = 1664 điểm, toàn điểm nét); `FillStepTest.tapOnLine_recolorsTheLine_notTheInside` (chạm (40, 200): (40, 200) và (100, 100) `GREEN`, (100, 200) trong suốt) |
| Vùng vụn nén cùng bước | Unit test (Robolectric) | `FillStepTest.speckledArea_packsItsRuns_redoGivesTheSame`: ô có chấm mực ở mọi điểm (lẻ, lẻ), chạm (0, 0): số đoạn × 3 > `PACK_RUNS_ABOVE`, `runsKept`; hoàn tác, `pack`: không còn `runsKept`, `packedBytes` trong 1..(số byte gốc / 20); làm lại cho `sameAs` ảnh sau lần tô; đối chứng: vùng trong vòng thường vẫn `runsKept` sau `pack` |
| Hết bộ nhớ khi tìm vùng | Unit test | `EditorFillTest.fill_noMemoryFindingTheArea_nothingFilled`: một nét, `fillAreaFails` (trả lại trong `finally`), `onFill(10, 10)`: (10, 10) trong suốt, `canUndo` vẫn đúng, `revision` không đổi, log `warn` "Fill: no memory"; đối chứng: lần chạm sau tô |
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
| Màu tô mặc định; KB-2, tiêu chí 11 | Unit test | `EditorFillTest.fill_noColorChosen_inkOfT019`: chưa chọn màu, tô ô trống: (1000, 1900) là mực của T-019; sau `runCurrent()`, `repository.firstStrokeDrawn` sai và `repository.markCalls == 0` (tô không là nét vẽ đầu tiên) |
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
| Tô mượt và không tràn trên nét vẽ tay thật | Kiểm tra thủ công (máy thật: FPS, khung hình) | Trên bản staging, dự án 1080p trên máy tầm trung: vẽ một vòng tay có khe nhỏ, tô bên trong ở mức mặc định, chạm cả sát góc; xem màu không ra ngoài và màn không khựng rõ khi chạm (chưa đo trên ART, mục 3.4); tô vào khung trống; một lần hoàn tác; vẽ bằng "Chalk" rồi tô quanh nét, hoàn tác và làm lại 10 lần, xem không có "Fill: no memory" trong log (`adb logcat -v threadtime \| grep ' VGL\.'`) |
| Tô lại vùng đã tô | Kiểm tra thủ công (người: xem ảnh, câu hỏi 9) | Trên bản staging: tô một vòng màu xanh rồi tô lại màu đỏ; xem viền màu cũ khoảng 1 px sát nét (hạn chế đã biết) có chấp nhận được không |

Mỗi dòng "Kiểm tra thủ công" ghi nơi chạy.

**Ngoại lệ viết test trước:** chuỗi tiếng Anh và tiếng Việt, enum `GapLevel` và các lớp dữ liệu là tài nguyên và khung, có ngay ở commit test nên `texts_matchDesignTable`, `vi_wordsKeepTheirDirection` và ba test ảnh qua ngay (ảnh chuẩn mới chỉ có sau lệnh ghi ảnh); 47 test còn lại đỏ trên khung rỗng. Tệp kịch bản emulator chạy ở `device-session` cuối phiên. Hai test viết lại ở mục 3.5 qua cả trước lẫn sau code (công cụ chọn vùng chưa có bảng). Các test khác đỏ trên khung rỗng (mục 4.1).

Vòng sửa sau rà soát (nhánh thử 3a2b0c1 test, code sau đó): trên code cũ (là khung của phần sửa, cộng điểm nối `findFillArea` chưa dùng và `runsKept` luôn đúng, `packedBytes` luôn 0), 5 test mới đỏ đúng lý do (`cornerTap_...` tràn 28 336, `triangleTipTap_...` tràn 27 308, `pencilRing_cornerTaps_...` tràn 54 044, `speckledArea_...` "packed: the runs no longer kept", `fill_noMemoryFindingTheArea_...` "nothing filled"); `roundRing_angledGaps_...`, hai test chạm trúng nét và câu nét vẽ đầu tiên qua ngay trên code cũ (chúng khóa hành vi đã đúng: chạm ở tâm, chạm nét, tô không đánh dấu). Vòng sửa lần hai (2e2cd97 test, code sau đó): trên b77bb33, `nestedRings_...` đỏ "spilled expected 0 but was 268" và `cornerBesideGap_...` đỏ "spilled expected 0 but was 5600"; sau khi sửa và đo, hai chỗ của `nestedRings_...` đổi trước khi qua: trường hợp nét 2 px mức 8 tách ra thành câu hạn chế (≤ 10), đối chứng đổi sang dải 10 px (dải 3 px hẹp hơn khe đóng nên đúng là không nhận màu, kể cả qua khe 6 px); `cornerBesideGap_...` cho phép thiếu 3 điểm góc. Vòng sửa lần ba (fad804c test, code sau đó): trên 3e45c8b, câu chạm trong dải của `nestedRings_...` đỏ "the whole strip expected 544 but was 0"; `narrowWedge_...` qua ngay (ghi lại giới hạn đã có). Sau khi sửa, ca nét 2 px mức 8 của câu chạm trong dải được nới thành ≤ 10 điểm vòng trong (cùng giới hạn đã biết), `cornerBesideGap_...` thêm ca mức 8 và câu giới hạn khe 8, `narrowWedge_...` siết theo số đo. Vòng thay quy tắc (c6be7c6 test, 1d93f21 code): trên 3546d9b, `smallRingBesideChannel_...` đỏ "the channel expected 0 but was 240" và `nestedRings_gapAtTheCorner_...` đỏ "spilled expected 0 but was 544". Sau khi viết code theo quy tắc mới, bốn test có sẵn của các vòng trước đổi kỳ vọng vì quy tắc nói khác (như ADR-0031: cùng ý định, câu mới theo quy tắc, không nới chỗ quy tắc không đổi): `triangleTipTap_...` (chạm ở mũi trên tô riêng mũi), `nestedRings_stripBetween_...` (chạm dải: cả dải trừ nhóm nhỏ chỗ dải gặp khe; chạm trên nhóm đó: riêng nhóm), `cornerBesideGap_...` (siết: đủ `46²` thay vì thiếu 3 hay 7; số giới hạn 5 599 thay 5 600), `narrowWedge_...` (số mới theo đo: 36, 82, 14, 54). Phiên viết cả 52 test trước code, như một lượt: đã chạy đủ một lượt trên khung rỗng (mục 4.1): 47 đỏ, 5 qua.

Khung rỗng của commit test (như nhánh thử 2af8e16, cộng điểm nối của 3a2b0c1: `FillAreaFinder`, tham số `findFillArea` của `FrameContent`, `fillAreaFails` của `Fakes.kt`, `FillStep.runCount`, `runsKept` luôn đúng, `packedBytes` luôn 0, `PACK_RUNS_ABOVE`): `GapFill.area` trả `null`, `commitFill` trả `null`, `paintFill` trả `false`, `onFill` và ba hàm của bảng rỗng, `onToolAgain` chưa có nhánh `FILL`, `EditorSheetHost` gộp `FILL` vào nhánh không vẽ, `EditorCanvas` chưa gọi `onFill`; các lớp, tag, chuỗi, tham số của `EditorSheetActions` đã có để test biên dịch.

Ghi ảnh chuẩn: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có ba ảnh `tool-fill` mới; ảnh khác đổi vì nhiễu thì trả bằng `git checkout -- <ảnh>`. Sau đó `scripts/design-compare.sh editor`, giữ hai ảnh `tool-fill` và `summary.md`, trả các ảnh so sánh khác.

### 4.1. Chạy thử

- **Đã chạy thử:** Có, ngày 2026-12-10, trên nhánh tham khảo `trial/T-024-to-mau` tạo từ `origin/trial/T-023-goi-co` (cee4f79, code thử của T-023 trên nhánh chính c0a7b16) để thử luôn chồng hai task: 2af8e16 test và khung rỗng, 95777e4 code, ảnh chuẩn, ảnh so sánh và kịch bản; sau rà soát độc lập: 3a2b0c1 test mới (đỏ trên code cũ) và điểm nối, b77bb33 sửa code; sau rà soát trước khi duyệt cả đợt: 2e2cd97 test mới (đỏ trên b77bb33), 3e45c8b sửa code; sau rà soát lần ba: fad804c test mới (đỏ trên 3e45c8b), 3546d9b sửa code; sau rà soát lần bốn, thay quy tắc: c6be7c6 test mới (đỏ trên 3546d9b), 1d93f21 code (28 file so với cee4f79). Không PR, không merge. Chỗ của các bản nháp sai, đã sửa trong plan: thiếu bước lấy túi; thước "tràn" tính cả điểm trong khe; `outside_null`, `outsideOrNoLayer_null` qua ngay trên khung rỗng (thêm đối chứng); tìm điểm bắt đầu chỉ quanh điểm chạm bán kính `r`; tìm bốn hướng (chạm góc cạnh khe ra lõi ngoài); mọi mảnh không lõi đều là túi (dải giữa hai viền bị tô); kết quả không chứa điểm chạm (chạm trong dải cạnh khe); bộ nhớ theo cỡ túi; khoảng 19 `n` byte bộ nhớ (nay 10 `n`); đọc từng điểm ảnh bằng `getPixel` (nay đọc khung một lần); đoạn của vùng vụn không nén (nay nén).
- **Lệnh:** `scripts/check.sh` (năm lần, sau mỗi vòng); `./gradlew :feature:editor:testDebugUnitTest --tests '*GapFillTest' --tests '*FillStepTest' --tests '*EditorFillTest' --tests '*EditorFillSheetTest' --tests '*EditorCanvasGestureTest.fill_*' --tests '*EditorScreenScreenshotTest.toolFill*'` trên khung rỗng (đổi tạm code về khung, không commit) và trên code cũ trước mỗi vòng sửa; `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`; `scripts/design-compare.sh editor`; `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-024-to-mau.txt` (qua); test đo tạm không commit (`T024Probe`, `T024Probe2`, `T024Probe5`, `T024Probe6`, `T024Dbg`, `GapFillTimingProbe`). Quy tắc mới chạy trước trên bản chép Python (`rv024/gf6.py` trong thư mục làm việc của phiên viết plan, cùng các bản chép `gf2.py` = b77bb33, `gf4.py` = 3546d9b của người rà soát) với bộ so `rv024/cmp6.py`, gồm mọi bộ ảnh của ba lần rà soát (`t1`, `t2`, `p3`, `p4`, `p6`, `t_basic`, `t_ring`, `t_strip`, `t_face`, `t_many`, `t_wedge`, `t_block`, `t_small`, `t_cornerscan`); kết quả Kotlin trùng bản Python ở mọi ca đo lại.
- **Kết quả:** `scripts/check.sh` qua (lần cuối trên 1d93f21, khoảng 8 phút): 3837 test JVM, 0 lỗi (editor 396; trên code thử T-023 là 3785 và 344: thêm 52), 195 ảnh (192 cộng ba ảnh `tool-fill`), lint, bản staging, test script, cổng chất lượng qua. Lệnh ghi ảnh chỉ tạo ba ảnh `tool-fill`; `design-compare.sh` chỉ đổi hai dòng `tool-fill` của `summary.md`. Một lượt đủ 52 test mới trên khung rỗng (code đổi tạm về khung như 2af8e16, cộng điểm nối): 47 đỏ đúng lý do ("Required value was null", tô không đổi điểm ảnh, bảng không có node, `onFill` không được gọi, đoạn không nén, vẫn tô khi hết bộ nhớ), 5 qua (`texts_matchDesignTable`, `vi_wordsKeepTheirDirection`, ba test ảnh). Số đo:
  - Tràn (điểm ảnh ngoài mép ngoài, vòng "Pencil" trong khung 200 × 400, chạm ở giữa) theo bề dày nét 2/4/8 px, mức đóng khe và bề rộng khe: "Off" tràn ở mọi khe (54 704 / 54 044 / 52 700); "Small · 2 px" tràn 0 ở khe 1, 2, tràn cả khung từ khe 3; "Medium · 4 px" tràn 0 ở khe 1 tới 4, tràn cả khung từ khe 5; "Large · 8 px" tràn 0 ở khe 1 tới 8 với mọi bề dày (bản trước: nét 2 px khe 8 tràn 1 điểm ảnh); khe 10, 12 tràn cả khung ở mọi mức.
  - Bảng so ba bản trên bản chép Python (số ca sai / tổng ca; "sai" là tràn ra ngoài hình kín, vùng không chứa điểm chạm, hay thân hình thiếu quá 10 điểm, trừ khi ghi khác):

    | Nhóm ca | b77bb33 | 3546d9b | Quy tắc mới |
    | --- | --- | --- | --- |
    | Vòng vuông nét 4, khe giữa cạnh và sát góc, chạm giữa và 5 điểm góc, mức 4 | 2/42 | 2/42 | 0/42 |
    | Như trên, mức 2 / mức 8 | 1/28, 1/28 | 1/28, 1/28 | 0/28, 0/28 |
    | Vòng tròn khe chéo 0° tới 60°, mức 4 / mức 8 | 0/15, 0/5 | 0/15, 0/5 | 0/15, 0/5 |
    | Tam giác, chạm sát ba mũi (tràn, chứa điểm chạm) | 0/7 | 0/7 | 0/7 |
    | Hai vòng lồng nhau, khe giữa cạnh, sát góc, xuyên nét trên, mất góc; chạm trong vòng trong, mức 2 và 4 | 456/1024 | 96/1024 | 0/1024 |
    | Như trên, mức 8 | 360/512 | 144/512 | 78/512 (đều nét 2 px khe 8: tràn ≤ 20 vào dải; 7 điểm chạm ở góc cạnh khe sát góc với dải 6 tô dải) |
    | Chạm trong dải giữa hai vòng, mức 2 và 4 | 39/149 | 4/149 | 58/149 (đều chỗ dải 3 px gặp khe 4 px: tràn 0, chứa điểm chạm, dải thiếu đúng 18 điểm của nhóm nhỏ hay chỉ tô nhóm đó) |
    | Như trên, mức 8 | 82/160 | 82/160 | 160/160 (cùng lý do với dải 6 khe 8: thiếu 60 hay chỉ 54; vòng trong ≤ 2) |
    | Quét điểm chạm 8 × 8 ở góc vòng trong cạnh khe, mức 4 | 384/640 | 18/640 | 0/640 |
    | Như trên, mức 8 | 384/384 | 156/384 | 8/384 (đều nét 2 px khe 8) |
    | Mặt cười (mắt có khe, miệng có khe), mức 2, 4 / mức 8 | 0/24, 0/4 | 0/24, 0/4 | 0/24, 0/4 |
    | Mười vòng nhỏ và chữ U trong một khung, mức 4 (màu vào bề trong vòng nhỏ) | 0 | 0 | 0 (chỉ điểm trong khe của vòng, như hai bản trước) |
    | Hình nhọn 10° tới 45° (tràn) | 0/8 | 0/8 | 0/8 |
    | Vòng nhỏ cạnh kênh hẹp, mức 4 | 34/54 | 19/54 | 5/54 (đều bán kính 4: bề trong hẹp hơn khe đóng, thành dải nối kênh) |
    | Như trên, mức 2 / mức 8 | 0/36, 54/54 | 0/36, 48/54 | 0/36, 30/54 (bán kính 4 tới 6 ở mức 8; bán kính 12 khe 8: 8 điểm) |

  - Các số tràn của vòng "Pencil" khi chạm giữa (dòng dưới): như trước, và nay nét 2 px khe 8 mức 8 cũng 0 (trước: 1).
  - Khe sát góc vòng đơn nét 2 px: mức 4 khe 1, 2 và mức 8 khe 4: đủ 2 116 điểm trong (trước: thiếu 3 và 7); mức 8 khe 8, chạm (67, 22): tràn 5 599, chạm (66, 22), (67, 23): chỉ 1 điểm (giữa khe), chạm giữa: thiếu 4. Hai vòng, khe 8 sát góc, nét 2 dải 6, mức 8, chạm (90, 29): tràn 57, vùng trong 1; (89, 29), (90, 30): 1 điểm; chạm giữa: thiếu 4.
  - Hình nhọn nét 2 px: 10° mức 4 thiếu 64, 15° mức 4 thiếu 36 (x 29..41), 20° mức 4 thiếu 28, 20° mức 8 thiếu 82, 25° mức 8 thiếu 70, 30° mức 4 thiếu 14 (x 20..24), 30° mức 8 thiếu 54 (đầu nhọn và hai góc ở nét đóng x 187).
  - Tam giác: chạm (100, 28) tô riêng mũi 8 điểm; chạm cách mũi thêm 1 px trở đi tô cả tam giác 10 240 điểm (thiếu 8 điểm mũi).
  - Chạm trong dải (khung 120): nét 2 dải 2 khe 1 mức 4: cả dải 544 điểm, vòng trong 0 (3546d9b: như vậy; 3e45c8b: 0); nét 4 dải 3 khe 4 mức 4: chạm (94, 40) tô 810 trên 828 (thiếu 18 của nhóm nhỏ), chạm (94, 60) tô riêng nhóm đó 18 (3546d9b: 834); nét 2 dải 6 khe 8 mức 8: chạm (96, 40) 1 668 trên 1 728, chạm (96, 60) 54, vòng trong ≤ 2 (3546d9b: 1 744, vòng trong 10).
  - Chạm sát góc (điểm mở đầu tiên trong mỗi góc, vòng "Pencil" 2/4/8 px, khe 1, 2, 4, 8, lấy số lớn nhất của 4 điểm chạm): như chạm ở giữa, tràn 0 ở mọi khe mà mức đóng được, kể cả nét 2 px khe 8 mức "Large" (trước: 1 điểm). Bản trước vòng sửa: 28 336 (vòng nét cứng, chạm (44, 44), khe 1, 2, 4) và 54 044 (vòng "Pencil"). Mũi tam giác (chạm cách mũi trong 2, 3 px ở cả ba mũi, khe 4): tràn 0 (trước: 27 308). Vòng tròn khe 1, 2, 4 ở 0°, 22,5°, 45°: tràn 0; khe 6: tràn.
  - Viền trắng (kênh đỏ từ x = 38 tới 50 ở y = 200, tô `0xFF3E63DD` có đỏ 62): bật "Fill under lines" `[142, 30, 30, 30, 46, 62, …]` (điểm mép trong 46), tắt `[142, 30, 30, 30, 142, 62, …]`; 142 ở x = 38 là mép ngoài nét trên nền trắng, ngoài vùng.
  - Thời gian trên JVM HotSpot (Robolectric `NATIVE`, máy dev; chưa đo trên ART, không có emulator hay máy thật trong lần chạy thử), khung 1080 × 1920, vòng nét 8 px khe 4 px: cả `commitFill` theo quy tắc mới 20 tới 26 ms ở mức 4 khi đã khởi động (10 lần: 46, 54, 82, 20, 21, 22, 22, 23, 23, 26 ms), 19 tới 26 ms ở mức 8; khung trống 35 tới 36 ms. Vùng gạch chéo mau (hai họ đường chéo nét 2 px, cách 12 px, cả khung 1080p, nhiều ô nhỏ có nhóm riêng): 49 tới 54 ms ở mức 4, 110 tới 112 ms ở mức 8 (nhiều điểm sát nét phải quét đủ 4 lượt), 28 đoạn. Vùng 5 137 đoạn (60 KB). Vùng vụn xấu nhất (chấm mực ở mọi điểm (lẻ, lẻ) cả khung 1080 × 1920): tô 140 ms, 1 037 760 đoạn (12 MB), `pack` nén còn 75 KB trong 16 ms; khung 200 × 400 cùng mẫu: 482 400 byte còn 4 968. Vết "Chalk" cỡ 60 (5 và 40 nét ngang khung 1080p): 37 tới 28 nghìn đoạn, 110 tới 147 KB, dưới ngưỡng nén.
  - Bộ nhớ khi tìm vùng (đếm theo mảng, `n` = 2 073 600): mảng vào 4 `n`, cờ 3 `n`, `owner` `n`, khoảng cách 2 `n`: khoảng 21 MB, cộng ngăn xếp tô loang (theo số đoạn hàng chờ) và ô duyệt `(2r + 1)²`; sau đó mảng khung tô tới 4 `n` (8 MB) khi mảng vào đã thả. Bản đầu: khoảng 19 `n` (39 MB); bản 3e45c8b: tới 45 tới 50 MB khi có một túi lớn.
  - Bảng (411 × 891): cao 344 dp, các hàng cách đỉnh bảng 96, 160, 208, 272 dp, khớp thiết kế (338 dp với hàng công tắc 42). 360 × 640: hàng công tắc 58 dp (dòng phụ hai dòng), cuộn tới được.
  - `design-compare`: `tool-fill` sáng 5,9%, tối 9,2% (dải quảng cáo native 72 dp của thiết kế, ba quả bóng trên canvas thiết kế, vị trí con trượt; câu hỏi 5).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không quảng cáo, sự kiện, khóa DataStore, quyền hay thư viện; cài đặt tô chỉ ở `SavedStateHandle`.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module feature, 28 file khi chạy thử (gồm ảnh chuẩn, ảnh so sánh, kịch bản), đổi giao diện công khai của `EditorUiState.Ready`, `EditorSheetActions`, `EditorSheet`, `EditorViewModel`, constructor của `FrameContent` |
| B. Độ rõ của yêu cầu | 2 | Spec đã chốt, có thiết kế, câu 8 đã trả lời; nhưng các câu hỏi 1, 3, 4, 8 của mục 8 (thước "tràn" và bộ ảnh thử, màu tô đặc hay theo "Opacity", vùng tìm trên những layer nào và tô vào đâu, chạm trúng nét) còn mở và đổi cách làm hay test nếu người duyệt chọn phương án khác |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM với ảnh thật; độ mượt trên máy và nét vẽ tay thật chỉ kiểm tay |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt`, `EditorScreen.kt`, `EditorSheets.kt`, `EditorUiState.kt`, `EditorScreenScreenshotTest.kt`, `EditorRouteTest.kt` mà T-023 (cùng phiên, trước) và T-025 tới T-028 cũng sửa |
| E. Độ mới của kỹ thuật | 2 | Thuật toán tô loang có đóng khe (biến đổi khoảng cách chamfer, chia vùng theo nhóm lõi và đường đi trắc địa) chưa có trong dự án nhưng là kỹ thuật phổ biến của xử lý ảnh; không API Android mới |
| **Tổng** | 9 | **Mức: Cao** (tổng từ 9, không chạm điểm chặn): bắt buộc duyệt chéo; nhóm một dev thì người duyệt ghi lý do ở mục 9 (`risk-scoring.md`, mục 3) |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: chỉ trong `:feature:editor`, trừ tệp kịch bản mới ở `app/src/deviceScenarios/` (dữ liệu). Dùng mà không sửa: `CellPatch`, `EditorStep`, `FrameContent.copyArea`, `UndoHistory`, `SheetFrame`, `EditorSlider`, `SwitchRow`, `Spacing`. Không có gì đề xuất về dự án mẫu.
- **T-023 (chạy trước trong cùng phiên RUN-20261210-01). Điểm nối** (đã chạy thử chồng: nhánh thử của plan này đứng trên cee4f79 của `trial/T-023-goi-co`, không xung đột về hành vi):
  - `EditorUiState.Ready`: T-023 thêm `proUnlocked`, `proInvite` sau `eyedropper`; plan này thêm `fill` sau `eraser` và hàm `fillColor()`. Giữ cả, chú thích KDoc của `Ready` gồm câu của cả hai.
  - `uiState` (`combine` năm nguồn): T-023 đổi nguồn thứ năm thành `combine(pressureInSession, proOpen, ::Pair)` và đặt `proUnlocked`; plan này không đổi `combine` (cài đặt tô nằm trong `state`). Giữ nguyên bản của T-023.
  - Constructor `EditorViewModel`: không plan nào đổi (T-023 dùng `repository.nowMillis()`, `brushPackUnlockedAt` qua `EditorRepository`; plan này không đổi `EditorRepository.kt`, `DefaultEditorRepository.kt`; `Fakes.kt` thì cả hai cùng sửa, xem dòng `Fakes.kt` dưới).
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
  - `Fakes.kt`: T-023 thêm `unlockedAt`, `now`, `failUnlockWrite`, `unlockWrites`, `brushPackUnlockedAt`, `setBrushPackUnlockedAt`, `nowMillis` và chú thích "The pack of pro brushes (plan T-023)"; plan này thêm `fillAreaFails` cạnh `areaCopyFails`, câu chú thích về nó, lambda `findFillArea` trong `contentOf`, tham số `findFillArea` của `sampleFrameContent` và import `FillAreaFinder`, `GapFill`. Giữ cả.
  - Không file nào T-023 xóa nằm trong mục 3.2 này.
- **T-023 dừng hay chưa merge khi tới lượt T-024.** Plan này không phụ thuộc T-023 về tính năng; code của nhánh thử đứng trên code thử của T-023, nên khi chép từ `git show origin/trial/T-024-to-mau:<tệp>` lên nhánh chính phải bỏ phần của T-023, theo từng tệp:
  - `EditorUiState.kt`: bỏ `proUnlocked`, `proInvite` và câu KDoc về chúng.
  - `EditorViewModel.kt`: bỏ `proUnlockedInSession`, `proKeptAt`, `proOpen`, nguồn thứ năm `combine(pressureInSession, proOpen, ::Pair)` (giữ `pressureInSession` như nhánh chính), `proUnlocked = ...` trong `uiState`; trong `open()` bỏ `unlockedAt`, `proOpenNow`, `pendingProBrush`, `proInvite = ...`, giữ `brush = savedBrush()` của nhánh chính; bỏ `onLockedBrushClick`, `onProBrushesGranted`, `pendingProBrush`; `setSheet` giữ bản nhánh chính (không có `KEY_PRO_INVITE`); `savedBrush()` không tham số; companion bỏ `PRO_UNLOCK_MILLIS`, `EVENT_BRUSH_PACK_UNLOCK_REWARDED`, `KEY_PRO_PENDING`, `KEY_PRO_INVITE`, `proBrushesOpen`, `latestOf`; import bỏ `pro`, `ExperimentalCoroutinesApi`, `distinctUntilChanged`, `onEach`, `transformLatest` nếu không còn dùng.
  - `EditorSheets.kt`: `EditorSheetHost(state, actions, modifier)` không có `unlock`; `BrushSheetBody(state, actions)`; bỏ `onLockedBrushClick`, `onProBrushesGranted` khỏi `EditorSheetActions` (bốn hàm của plan này đứng sau `onColorPick`); bỏ `BrushTile(..., locked)`, `ProBrushInvite`, biểu tượng và nhãn 4 cọ nâng cao và các hằng của chúng.
  - `EditorScreen.kt`: bỏ tham số `proBrushUnlock` của `EditorRoute` và `EditorScreen`, biến `proUnlock`, điều kiện `proUnlock != null` (vẽ `EditorSheetHost(uiState, sheetActions, Modifier.align(...))` như nhánh chính), hai dòng nối `onLockedBrushClick`, `onProBrushesGranted`, tag `PRO_INVITE`, `PRO_WATCH`, `brushLock`.
  - `strings.xml` hai thứ tiếng: chỉ thêm khối "Fill" của plan này.
  - `Fakes.kt`: chỉ thêm phần của plan này (mục trên), không có phần gói cọ.
  - `EditorScreenScreenshotTest.kt`: `Screen(...)` không có `proInvite`, `.copy(proUnlocked = false, proInvite = ...)`, `proBrushUnlock = ...`; không có ba test `brush-locked`. Ba test `tool-fill` gọi `Screen(darkTheme, statusBar, sheet = FILL, tool = FILL)` như nhau.
  - `EditorRouteTest.kt`: không có test thưởng của T-023 và `ProBrushUnlock` giả trong `show()`; chỉ viết lại `toolAgain_notBuiltTool_showsComingSoon`.
  - Ảnh chuẩn `tool-fill` không chứa lưới cọ nên giống nhau trên hai nền; `summary.md` khi đó có dòng `tool-brush` của nhánh chính (6,9%, 10,1%), không có dòng `brush-locked`; phiên giữ đúng các dòng đó và chỉ đổi hai dòng `tool-fill`.
- Task khác có thể xung đột: T-025 (vùng chọn, hình, chữ) thêm bảng vào `EditorSheet`, `EditorSheetHost` và sẽ đổi `EditorToolsTest`, `EditorRouteTest` đã viết lại ở đây (công cụ chọn vùng hết "Coming soon": T-025 đổi sang công cụ camera); T-027 (layer) đổi `activeLayerId`: tô ghi vào layer đang chọn, vùng vẫn tìm trên mọi layer đang hiện (câu hỏi 4); T-028 (layer 6 tới 10) không chạm tô.
- Đề xuất thứ tự chạy: sau T-023 trong cùng phiên (như danh sách RUN-20261210-01 dự kiến); trước T-025.

## 7. Điều kiện dừng riêng

- Thước đo tràn của `FillStepTest` hay `GapFillTest` đỏ ở khe 1, 2, 4 px mức mặc định sau khi đã làm đúng mục 3.1: dừng, không nới thước (tiêu chí 2 của KB-4).
- Phải sửa `CellPatch.kt`, `EditorStep.kt` hay cách `applyStep` gọi `prepare`, `pack` để làm lại một lần tô: dừng, vì đổi hành vi hoàn tác của mọi bước (T-021, T-061).
- Phải đổi ảnh chuẩn ngoài ba ảnh `tool-fill` (ngoài nhiễu vẽ đã trả bằng `git checkout`).

## 8. Câu hỏi cho người duyệt

1. **Thước "tràn" và bộ ảnh thử.** Spec chỉ ghi "bộ ảnh thử" và "không tràn ra ngoài vùng". Đề xuất của AI: các bộ ở mục 4 (vòng vuông, tam giác, vòng tròn có khe chéo, nét cứng 4 px trong mảng điểm ảnh; vòng vẽ bằng "Pencil" dày 2, 4, 8 px có mép mịn), chạm ở giữa, sát góc, sát mũi; "tràn" là điểm được tô ra ngoài mép ngoài của hình; điểm ảnh nằm trong chính khe được tô thì tính là lấp khe, không phải tràn. Phương án khác: thêm ảnh vẽ tay thật (tệp PNG trong `src/test/resources`) do nhóm vẽ.
2. **"Fill under lines" mặc định bật.** Thiết kế vẽ công tắc bật, spec không ghi mặc định. Đề xuất của AI: bật, như thiết kế; tắt thì người dùng thấy viền sáng ở mép mịn.
3. **Màu tô luôn đặc.** Thanh "Opacity" của bảng "Color" là độ đậm của cọ (T-060). Đề xuất của AI: tô luôn dùng màu đặc, không theo "Opacity", vì tô mờ chồng nhiều lần cho kết quả khó đoán và làm lộ viền ở mép mịn. Phương án khác: tô theo "Opacity" của cọ.
4. **Vùng tìm trên những gì, tô vào đâu.** Đề xuất của AI: vùng tìm trên mọi layer đang hiện gộp lại (người dùng thấy gì thì vùng theo đó), không tính nền dự án (nền ảnh không chia vùng); màu ghi vào layer đang vẽ, kể cả khi layer đó ẩn (như nét cọ), lấn dưới nét chỉ của chính layer đó (không phủ nét của layer khác). Khi có chọn layer (T-027), tô vào layer dưới nét vẫn đúng; tô ở layer trên nét thì "Fill under lines" không lấn được dưới nét của layer dưới (không có viền trắng mà có viền mép mịn của nét). Phương án khác: chỉ tìm vùng trên layer đang vẽ.
5. **Ảnh `tool-fill` lệch thiết kế 5,9% và 9,2%.** Phần lớn vì thiết kế có dải quảng cáo native 72 dp và ba quả bóng trên canvas, còn ảnh chuẩn không có (như các ảnh `tool-brush`, `tool-eraser` đã duyệt); bảng cao hơn 6 dp vì hàng công tắc 48 dp. Riêng con trượt "Close gaps": thiết kế đặt núm ở khoảng 30% (cùng chỗ với "Tolerance" 20%, có lẽ chép từ thanh kia), còn bốn nấc thì "Medium" là nấc thứ ba, núm ở 2/3. Đề xuất của AI: giữ 2/3 (núm khớp nấc), chấp nhận lệch; không sửa thiết kế.
6. **Quy tắc chia vùng và giới hạn đã biết.** Sau bốn lần rà soát, vòng này thay cách "lõi gần điểm chạm, nở lại, lấy túi" bằng một quy tắc (mục 3.1): lõi là giấy cách nét hơn nửa khe; mỗi mảng lõi liền là một nhóm; điểm giấy trong nửa khe thuộc nhóm gần nhất theo đường đi tám hướng, cách đều thì không thuộc nhóm nào; chạm vào nhóm thì tô nhóm, chạm vào phần không nhóm thì tô phần không nhóm liền với điểm chạm. Kết quả (mục 4.1, bảng so ba bản): ở mức mặc định, không ca nào tràn ra ngoài hình kín, vùng luôn chứa điểm chạm, thân hình tô đủ tới sát nét kể cả góc vuông và góc cạnh khe; dải giữa hai viền và kênh hẹp cạnh vòng nhỏ không bị tô theo. Giới hạn tự nhiên của quy tắc, đề xuất của AI là chấp nhận và ghi để xét nếu người dùng báo:
   - Đầu nhọn và góc nhọn hẹp hơn khe đóng không thuộc nhóm của thân: tô thân thì thiếu chúng (nét 2 px: hình nhọn 15° ở "Medium" thiếu 36 điểm, đầu khoảng 13 px; 30° thiếu 14; 20° ở "Large" thiếu 82; tam giác 47° thiếu 8 điểm ở mũi); chạm vào đầu nhọn thì tô riêng nó. "Fill under lines" phủ một phần mép.
   - Hình mà bề trong hẹp hơn khe đóng là một dải: vòng nét 2 px bán kính 4 ở "Medium" (bán kính tới 6 ở "Large") có khe thông ra một kênh thì chạm trong vòng tô cả vòng và kênh.
   - Chỗ một dải hẹp gặp khe của hình bên cạnh phình ra rộng hơn khe đóng, thành một nhóm nhỏ: chạm trong dải tô cả dải trừ nhóm đó (18 điểm với dải 3 px khe 4 px ở "Medium"; 60 với dải 6 khe 8 ở "Large"), chạm vào nhóm đó tô riêng nó. Không tràn vào hình bên cạnh.
   - Nét chỉ dày 2 px với khe đúng 8 px ở "Large": đường qua khe ngắn hơn nửa khe, nên vài điểm lọt qua (tới 20 điểm vào dải giữa hai viền khi chạm vòng trong); khe đó nằm sát góc thì chạm đúng điểm góc trong tô ra ngoài (vòng đơn: tràn 5 599 điểm; hai vòng: 57), còn chạm hai điểm góc cạnh đó chỉ tô 1 điểm (giữa khe). Chạm giữa vùng thì đủ. Nét 4, 8 px: 0; mọi bề dày ở khe 1, 2, 4 mức mặc định: 0.
   - Các câu khẳng định ghi lại giới hạn: `nestedRings_...` (≤ 10, nhóm nhỏ 18 và 60), `cornerBesideGap_...` (5 599), `narrowWedge_...`, `triangleTipTap_...` (mũi 1 tới 20 điểm).
7. **Thời gian và bộ nhớ trên máy thật.** Tô chạy trên luồng chính như nét vẽ; JVM đo 20 tới 26 ms cho cả khung 1080p khi đã khởi động (lần đầu tới khoảng 80 ms), vùng gạch chéo mau 49 tới 54 ms ở "Medium" và tới 112 ms ở "Large", vùng vụn xấu nhất 140 ms; chưa đo trên ART. Tìm vùng cấp khoảng 21 MB mỗi lần chạm (10 byte mỗi điểm ảnh, cộng ngăn xếp tô loang), hết bộ nhớ thì không tô và ghi log. Đề xuất của AI: giữ trên luồng chính, kiểm trên bản staging (mục 4, dòng máy thật); thấy khựng hay "Fill: no memory" thì mở ticket chuyển tìm vùng sang luồng nền và dùng lại bộ đệm (mục 3.4), không làm trong phiên.
8. **Chạm trúng nét.** Điểm chạm là thứ đã vẽ (alpha lớn hơn ngưỡng dung sai) mà không có lõi gần thì cả nét nối với nó đổi màu, không đóng khe; dung sai cao (ví dụ 100%) thì mọi thứ đã vẽ nối nhau đều đổi màu. Đề xuất của AI: giữ (đổi màu nét bằng công cụ tô là thói quen của app vẽ); có test `tapOnLine_...`. Phương án khác: chạm trúng nét không làm gì.
9. **Tô lại vùng đã tô để lại viền màu cũ khoảng 1 px.** Lần tô đầu trộn màu dưới mép mịn của nét (điểm "Fill under lines" thành đặc); lần tô lại màu khác coi các điểm đó là nét (khác màu cũ quá dung sai) và không đổi chúng, nên sát nét còn một viền mảnh màu cũ. Sửa cần nhớ màu tô cũ của từng điểm, không gọn. Đề xuất của AI: chấp nhận là hạn chế đã biết, có dòng kiểm tay ở mục 4; người dùng hoàn tác rồi tô lại thì không có viền.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện
