---
ticket: T-060
title: Bảng Eraser, bảng Color, hút màu
status: done                   # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 8                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 26.8M        # trung vị cỡ M của scripts/token-usage.py estimate (18 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at: 2026-12-09
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-060: BẢNG ERASER, BẢNG COLOR, HÚT MÀU

## 1. Tóm tắt

Phần sau của KB-2, tách từ T-022: chạm lại công cụ tẩy mở bảng "Eraser" ("Size", "Softness", "Erase on all layers"); ô màu và ô độ mờ ở cột phải mở bảng "Color" (12 ô màu, "Opacity", dòng mẹo), ô cỡ mở bảng của công cụ đang chọn; nút "thêm" mở menu có riêng dòng "Eyedropper", chọn dòng đó rồi nhấc ngón trên canvas thì màu tại đó thành màu đang chọn. Tẩy mềm là mép mờ của nét tẩy (cùng cơ chế mép mờ của cọ ở T-022); "Erase on all layers" tẩy mọi layer đang hiện trong một bước hoàn tác. Kiểm bằng 40 test mới (ảnh thật bằng Robolectric `NATIVE`, ViewModel, giao diện, màn thật qua `EditorRoute`), 4 ảnh chuẩn mới, 2 câu khẳng định viết lại theo ADR-0031 và kịch bản emulator; toàn bộ code và test đã chạy thử trên code của T-022 qua `scripts/check.sh` (mục 4.1).

Plan viết trên code tham chiếu của T-022: nhánh `origin/trial/T-022-co-tay`, commit 481c9ee (T-022 sau vòng sửa theo rà soát, trên `origin/main` a2abd95; plan T-022 phiên bản 2, mục 6 "Điểm nối cho T-060"). Code chạy thử của plan này nằm ở nhánh tham chiếu `origin/trial/T-060-bang-eraser` (481c9ee cộng phần T-060, không để merge). T-061 và T-022 chạy trước trong cùng phiên (mục 6).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-2, tiêu chí 8 | Khi chạm công cụ tẩy lần nữa thì bảng "Eraser" mở với "Size" (thiết kế: 24 px), "Softness" (0%) và công tắc "Erase on all layers" (tắt); bật công tắc thì tẩy xóa nét ở mọi layer tại chỗ tẩy (câu hỏi 23) | Bảng neo đáy như bảng "Brush" của T-022, dùng lại khung bảng, thanh trượt, hàng công tắc (thêm dòng phụ "Off erases only the selected layer."). "Softness" là bán kính mép mờ của nét tẩy: 0% mép cứng (như T-022), 100% bán kính 0,25 × cỡ (như cọ "Soft"). "Mọi layer" là mọi layer đang hiện của khung đang mở; layer ẩn không bị tẩy (người dùng không thấy thì không mất). Một nét tẩy trên nhiều layer là một bước hoàn tác; nét đang kéo hiện đúng như sau khi nhấc ngón |
| KB-2, tiêu chí 9 | Khi chạm ô màu ở cột phải thì bảng "Color" mở với 12 ô màu và thanh "Opacity"; chạm một ô thì màu đó thành màu đang chọn, ô có viền chọn | 12 màu theo thứ tự của `design/context/EditorScreen_color-picker_light.md`, là màu của tranh nên cùng một giá trị ở giao diện sáng và tối. Chạm ô: màu đổi, bảng vẫn mở. "Opacity" của bảng "Color" là độ đậm của cọ, chung với thanh "Opacity" của bảng "Brush". Ô màu ở cột phải hiện màu đang chọn; chưa chọn màu nào thì giữ màu `secondary` như T-018 (câu hỏi 3) và không ô nào có viền chọn |
| KB-2, tiêu chí 10 | Khi chạm ô màu ở cột phải thì chọn được màu mới; khi dùng hút màu và chạm canvas thì màu tại điểm chạm thành màu đang chọn | Hút màu chọn từ menu "thêm" (spec mục 4, câu trả lời câu hỏi 1): T-060 dựng menu với riêng dòng "Eyedropper" (ticket; T-026 thêm các dòng khác). Chạm "Eyedropper": menu đóng, nút "thêm" hiện dạng được chọn, một ngón trên canvas không vẽ; nhấc ngón thì màu thấy tại điểm nhấc (nền và các layer đang hiện) thành màu đang chọn, luôn đặc, và thoát chế độ hút. Nhấc ngón ngoài canvas thì vẫn ở chế độ hút. Thoát không hút: chạm lại "thêm", Back, chọn công cụ khác, mở bảng khác |
| KB-2, tiêu chí 2 (phần màu) | Khi vẽ bằng một ngón trên canvas thì nét theo cọ, cỡ, độ mờ, màu đang chọn | T-022 để màu là mực của T-019; T-060 cho nét lấy màu đang chọn (`BrushSettings.argb`), chưa chọn thì vẫn mực của T-019 |
| KB-2, tiêu chí 3 | Khi kéo hai ngón trên canvas thì canvas di chuyển...; không có nét nào được vẽ | Giữ cho chế độ hút: hai ngón không hút màu |
| KB-2, tiêu chí 11 | Nét vẽ đầu tiên | Giữ như T-022: tẩy, kể cả tẩy mọi layer, và hút màu không tính là nét vẽ |
| KB-1, tiêu chí 5 (phần bảng) | Khi máy có màn 360 × 640 ... các bảng công cụ cuộn được khi nội dung dài hơn màn | Bảng "Eraser" (296 dp) và "Color" (328 dp) vừa vùng 584 dp dưới thanh tiêu đề ở 360 × 640, và vừa 304 dp khi máy nằm ngang 640 × 360 (12 ô màu một hàng); khung thân cuộn của T-022 vẫn có |
| KB-1, trường hợp đặc biệt | Xoay máy hay hệ thống dừng app thì công cụ đang chọn giữ nguyên | Màu, cỡ tẩy, độ mềm, "Erase on all layers" và bảng đang mở giữ trong `SavedStateHandle` như các cài đặt cọ của T-022. Chế độ hút không giữ (một thao tác đang dở) |

Ticket ghi "ô cỡ và ô độ mờ ở cột phải mở bảng" mà thiết kế không có bảng riêng cho hai ô này: AI đề xuất ô cỡ mở bảng của công cụ đang chọn ("Eraser" khi là tẩy, "Brush" khi khác), ô độ mờ mở bảng "Color" (có thanh "Opacity"); câu hỏi 2.

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_tool-eraser_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_color-picker_light`, `EditorScreen_color-picker_dark`; dòng "Eyedropper" và khung menu theo `design/context/EditorScreen_more-menu_light.md` và bản tối (ảnh chuẩn `more-menu` là của T-026). Số liệu lấy từ `design/context/` của từng ảnh.

ADR liên quan: ADR-0001 (chỉ `:feature:editor` và một kịch bản ở `app/src/deviceScenarios/`), ADR-0003, ADR-0019 (log không ghi mã màu), ADR-0020 (thiết kế, ảnh chuẩn), ADR-0029, ADR-0031 (test có sẵn), ADR-0046 (không thêm khóa Remote Config).

## 3. Giải pháp

### 3.1. Cách làm

**Tổng quan.** Mọi thứ nằm trong `:feature:editor`, nối vào các điểm T-022 để sẵn (plan T-022, mục 6). Ba phần: (a) tẩy mềm, tẩy mọi layer, đọc màu tại một điểm ở `drawing/`; (b) trạng thái và hàm mới của `EditorUiState`, `EditorViewModel`; (c) giao diện hai bảng, menu "thêm", cột phải, chế độ hút ở canvas. Code đầy đủ đã chạy thử ở cuối mục này (khối "Mã đã chạy thử"), và nguyên tệp ở nhánh tham chiếu `origin/trial/T-060-bang-eraser`: phiên đọc bằng `git show origin/trial/T-060-bang-eraser:<đường dẫn>` (phần của T-060: `git diff 481c9ee origin/trial/T-060-bang-eraser`), không merge nhánh đó. Phiên làm theo đúng khối đó, chỉ đổi khi T-022 hay T-061 đã sửa cùng chỗ khác với bản chạy thử (mục 6).

**(a) Vẽ.**

- `Stroke.kt`: `BrushSpec` thêm `softnessPercent: Int = 0` (chỉ đọc khi `erase`); `EditorBrushDefaults.eraser(sizePx, softnessPercent = 0)`.
- `Brushes.kt`: `BrushSpec.profile()` của tẩy là `EraserProfile.copy(blurFraction = 0,25 × softnessPercent / 100)`. `StrokeRasterizer` của T-022 đã dựng `BlurMaskFilter` từ `blurFraction` và tẩy bằng `PorterDuff.Mode.CLEAR`, nên tẩy mềm không cần sửa `StrokeRasterizer.kt`; `reachPx()` (cộng hai lần bán kính mờ) và `Stroke.bounds` tự tính đủ mép mờ, nên hoàn tác tẩy mềm trả đúng từng điểm ảnh. Tẩy 24: tầm với 12 (0%), 18 (50%), 24 (100%). Chạy thử 0,5 × cỡ trước: tâm nét tẩy 100% chỉ còn alpha 18 (không tẩy sạch), nên chọn 0,25 như cọ "Soft" (tâm tẩy sạch).
- File mới `drawing/EraseAllStep.kt`: `class EraseAllStep(frameId, steps: List<StrokeStep>) : EditorStep`, nhãn log `erase-all`; `prepare` gọi mọi bước con (một bước sai thì `false`); `undo` gọi mọi bước con theo thứ tự ngược, `redo` theo thứ tự xuôi, mỗi bước con đều được gọi dù bước khác trả `false`, trả `true` khi ít nhất một bước con áp được; `pack` gọi mọi bước con. `fun FrameContent.commitEraseAll(stroke): EraseAllStep?` gọi `commitStep` có sẵn cho từng layer `visible`; layer trống (`bitmap == null`) bị `commit` của T-022 từ chối nên không tạo ảnh; không layer nào đổi thì `null`.
- `FrameContent.kt`: `draw(canvas, activeLayer, live, eraseAll: Boolean = false)`: khi `live` là nét tẩy và `eraseAll`, vẽ nền rồi từng layer đang hiện có ảnh trong lớp riêng của nó với nét tẩy (dùng lại `drawErasing` của T-022), nên lúc kéo thấy đúng như sau khi nhấc ngón. `fun colorAt(x: Int, y: Int): Int?`: `null` ngoài canvas; còn lại vẽ nền và các layer đang hiện (qua `compose` có sẵn, không có nét đang kéo) vào một ảnh 1 × 1 với `translate(-x, -y)`, đọc `getPixel(0, 0)`, đặt alpha 255.

**(b) Trạng thái và ViewModel.**

- `EditorToolSettings.kt`: `BrushSettings` thêm `argb: Int? = null` (null: mực của T-019); `EraserSettings` thêm `softnessPercent = 0`, `allLayers = false`; `EditorSheet` thêm `ERASER`, `COLOR`, `MORE` và `atBottom` (mọi giá trị trừ `MORE`); `object EditorPalette { colors }` 12 màu ARGB đặc.
- `EditorUiState.Ready` thêm `eyedropper: Boolean = false`. `strokeSpec()`: `null` khi `eyedropper`; nhánh cọ lấy `brush.argb ?: EditorBrushDefaults.pencil(background).argb`; nhánh tẩy `eraser(eraser.sizePx, eraser.softnessPercent)`.
- `EditorViewModel`:
  - `onToolAgain`: `ERASER` mở `EditorSheet.ERASER` (T-022: `ComingSoon`). Cọ và tẩy đi qua `onSheetOpen`.
  - Hàm mới, bỏ qua khi không `Ready`: `onSheetOpen(sheet)` (tắt hút màu, mở bảng thay bảng đang mở), `onEraserSizeChange`, `onSoftnessChange` (kẹp vào `ToolLimits`, không log), `onEraseAllChange(on)` (log `info` "Erase all layers: on|off"), `onColorClick(argb)` (đặt alpha 255; log "Color: chosen", không ghi mã màu), `onEyedropperClick()` (đóng menu, `eyedropper = true`, log "Eyedropper: on"), `onEyedropperCancel()` (log "Eyedropper: off" khi đang hút), `onColorPick(frameId, x, y)` (không hút, khung khác khung đang mở, hay ngoài canvas thì không làm gì; có màu thì `brush.argb = màu`, `eyedropper = false`, log "Color: picked").
  - `onToolClick` thêm `onEyedropperCancel()`.
  - `commitStroke`: bỏ nét khi `eyedropper`; tẩy với `eraser.allLayers` gọi `commitEraseAll`, còn lại `commitStep` như T-022. Log `debug` "Erase all: points=N layers=M" cho tẩy mọi layer; "Erase: points=N", "Stroke: points=N" giữ như T-022.
  - `SavedStateHandle`: khóa mới `color` (không có khi chưa chọn), `eraserSize`, `softness`, `eraseAll`; đọc lại trong `open()` (`savedEraser()`), màu không đặc hay số ngoài giới hạn thì về mặc định; `eyedropper` không lưu.

**(c) Giao diện.**

- `EditorSheets.kt`:
  - `EditorSheetActions` thêm `onSheetOpen`, `onEraserSizeChange`, `onSoftnessChange`, `onEraseAllChange`, `onColorClick`, `onEyedropperClick`, `onEyedropperCancel`, `onColorPick: (FrameId, Float, Float)`; mọi hàm có mặc định rỗng.
  - `EditorSheetHost` thêm nhánh `ERASER` ("Eraser", `EraserSheetBody`), `COLOR` ("Color", `ColorSheetBody`); `MORE` không vẽ gì ở đây.
  - `SwitchRow` thêm tham số `supporting: String? = null` (dòng `bodySmall` `onSurfaceVariant`, cách 2 dp) và `heightIn(min = 48 dp)` thay `height(48 dp)` (không có dòng phụ thì vẫn cao 48; bảng "Brush" không đổi, đã kiểm bằng ảnh chuẩn `tool-brush`).
  - Bảng "Eraser" (`design/context/EditorScreen_tool-eraser_light.md`): thanh "Size" (cỡ tẩy, 1 tới 100, thẻ `editor_slider_size` như bảng cọ), thanh "Softness" (0 tới 100%, `editor_slider_softness`), hàng "Erase on all layers" có dòng phụ (`editor_erase_all`). Cao 296 dp ở 411 × 891 (thiết kế 290: hàng công tắc 48 thay 42 cho đủ vùng chạm).
  - Bảng "Color" (`design/context/EditorScreen_color-picker_light.md`): ô màu hiện 36 dp trong vùng chạm 48 × 48 đặt sát nhau (hai ô cạnh nhau cách 12 dp như thiết kế); hàng lệch trái 6 dp để ô đầu thẳng mép chữ (24 dp); số ô mỗi hàng `(bề rộng + 12) / 48` (7 ở 411 dp, 12 ở 640 dp nằm ngang); ô thường: đĩa 32 viền 1 `outlineVariant`; ô đang chọn: đĩa 28 trong vòng 36 dày 2 `onSurface`, `selected`; mô tả TalkBack "Color N". Dưới là thanh "Opacity" (độ đậm cọ) và dòng mẹo `bodySmall`. Cao 328 dp (thiết kế 316: hai hàng ô 48 thay 36 vì vùng chạm).
  - `MoreMenu` (`design/context/EditorScreen_more-menu_light.md`): thẻ rộng 296, bo 16, nền `surfaceContainerHigh`, lề trên dưới 8; dòng "Eyedropper" cao ít nhất 58, bo 14, nền `surfaceContainer`, lề 12/10, biểu tượng `colorize` 24 màu `secondary`, chữ `titleSmall`, dòng phụ `bodySmall`, cách 12; thẻ `editor_more_menu`, dòng `editor_eyedropper`.
- `EditorWorkspace.kt`: tham số mới `actions: EditorSheetActions`. Cột phải: ô màu hiện `brush.argb` (chưa chọn: `secondary`), ô màu và ô độ mờ gọi `onSheetOpen(COLOR)`, ô cỡ `onSheetOpen(ERASER)` khi công cụ là tẩy, `onSheetOpen(BRUSH)` khi khác; ô layer vẫn `onComingSoon` (T-027). Nút "thêm": menu đang mở thì `onDismiss`, đang hút thì `onEyedropperCancel`, còn lại `onSheetOpen(MORE)`; hiện dạng được chọn (nền `primary`) khi menu mở hay đang hút, như thiết kế `more-menu`. Thanh công cụ và menu nằm chung một `Row` căn như thanh công cụ của T-018 (menu cách thanh 6 dp, thấp hơn đỉnh thanh 6 dp: 64, 228 trên thiết kế); hàng cao bằng thanh công cụ nên thanh không dời. Khi menu mở, một lớp trong suốt `editor_more_scrim` phủ vùng làm việc dưới thanh công cụ và menu: chạm vào canvas hay cột phải chỉ đóng menu, không vẽ, không mở gì. Thứ tự vẽ: canvas, cột phải, lớp phủ, hàng thanh công cụ (cột phải và thanh công cụ không chồng nhau, các ảnh chuẩn có sẵn không đổi).
- `EditorCanvas.kt`: tham số `onColorPick`; khi `eyedropper` thì một ngón không vẽ nét đang kéo (`strokeSpec()` là `null`) và lúc nhấc ngón gọi `onColorPick(frameId, x, y)` với điểm cuối, tính bằng điểm ảnh của canvas qua `viewport.toBox` như nét; `drawEnabled = frame != null && (eyedropper || strokeSpec() != null)`; khóa `pointerInput` thêm `eyedropper`. `detectCanvasGestures` không đổi: hai ngón vẫn hủy nét (`onStrokeCancel`), nên hai ngón không hút. Nét tẩy đang kéo truyền `eraseAll = tool == ERASER && eraser.allLayers`.
- `EditorScreen.kt`: truyền `sheetActions` cho `EditorWorkspace`; thông báo chuyển lên đỉnh khi bảng ở đáy mở (`sheet?.atBottom`), menu "thêm" không đổi chỗ thông báo; `BackHandler` thứ ba (đăng ký sau, thắng) tắt hút màu; `EditorRoute` nối tám hàm mới; `EditorTestTags` thêm `SLIDER_SOFTNESS`, `ERASE_ALL`, `MORE_MENU`, `EYEDROPPER`, `MORE_SCRIM`, `swatch(index)`.
- Chuỗi (`values/`, `values-vi/`): `editor_sheet_eraser` "Eraser" / "Tẩy"; `editor_slider_softness` "Softness" / "Độ mềm" (100% là mép mềm nhất); `editor_erase_all` "Erase on all layers" / "Tẩy trên mọi lớp"; `editor_erase_all_off` "Off erases only the selected layer." / "Khi tắt, chỉ tẩy lớp đang chọn."; `editor_sheet_color` "Color" / "Màu"; `editor_color_tip` "Tip: use the eyedropper in the More menu to pick a color from the canvas." / "Mẹo: dùng Hút màu trong menu Công cụ khác để lấy màu từ tranh." (nút "thêm" có tên tiếng Việt "Công cụ khác" từ T-018); `editor_swatch` "Color %1$d" / "Màu %1$d" (TalkBack, không có trên thiết kế); `editor_eyedropper` "Eyedropper" / "Hút màu"; `editor_eyedropper_hint` "Pick a color from the canvas" / "Lấy màu từ tranh". Từ "lớp" theo `editor_layers` có sẵn ("Lớp").
- Biểu tượng `ic_editor_colorize.xml` cùng khuôn `ic_editor_add.xml` (24 dp, viewport 960, `<group android:translateY="960">`, `fillColor="@android:color/white"`). `pathData` của Material Symbols Rounded (Apache 2.0), glyph `colorize`, tải 2026-12-08 từ github.com/google/material-design-icons, nhánh master, `symbols/web/colorize/materialsymbolsrounded/colorize_24px.svg`, dán nguyên văn: `M120-160v-117q0-16 6-30.5t17-25.5l335-335-58-56 58-56 76 76 124-124q5-5 12.5-8t15.5-3q8 0 15 3t13 8l94 94q5 6 8 13t3 15q0 8-3 15.5t-8 12.5L705-555l76 78-57 57-56-58-335 335q-11 11-25.5 17t-30.5 6H160q-17 0-28.5-11.5T120-160Zm80-40h78l332-334-76-76-334 332v78Zm447-410 96-96-37-37-96 96 37 37Zm0 0-37-37 37 37Z`

**Mã đã chạy thử** (2026-12-08, trên 481c9ee của `origin/trial/T-022-co-tay`, qua `scripts/check.sh`, mục 4.1; nguyên tệp ở `origin/trial/T-060-bang-eraser`). `EditorSheets.kt` cần `import androidx.compose.ui.semantics.contentDescription` cho `Swatch` (vòng sửa của T-022 bỏ import đó khỏi `EditorSlider`). Tệp mới dán đủ trừ `import`; tệp sửa dán phần đổi. `ktlintFormat` xếp lại dòng. Phần không dán (chuỗi, biểu tượng, `EditorTestTags`, dây nối `EditorRoute`, hằng dp) đã tả đủ ở trên.

`drawing/EraseAllStep.kt` (tệp mới):

```kotlin
class EraseAllStep(override val frameId: FrameId, val steps: List<StrokeStep>) : EditorStep {
    override val label: String = "erase-all"

    override suspend fun prepare(codec: PatchCodec): Boolean {
        for (step in steps) {
            if (!step.prepare(codec)) return false
        }
        return true
    }

    override fun undo(frame: FrameContent?): Boolean = steps.asReversed().map { it.undo(frame) }.any { it }

    override fun redo(frame: FrameContent?): Boolean = steps.map { it.redo(frame) }.any { it }

    override suspend fun pack(codec: PatchCodec) {
        steps.forEach { it.pack(codec) }
    }
}

fun FrameContent.commitEraseAll(stroke: Stroke): EraseAllStep? {
    require(stroke.brush.erase) { "Only the eraser erases on all layers" }
    val steps = layers.filter { it.visible }.mapNotNull { commitStep(it.layerId, stroke) }
    return if (steps.isEmpty()) null else EraseAllStep(frameId, steps)
}
```

`drawing/Brushes.kt`:

```kotlin
/** The radius of the soft edge of the eraser at 100 % softness, as a part of its size (plan T-060, section 3.1). */
private const val MAX_ERASER_BLUR = 0.25f

internal fun BrushSpec.profile(): BrushProfile = if (erase) {
    EraserProfile.copy(blurFraction = MAX_ERASER_BLUR * softnessPercent.coerceIn(0, 100) / 100f)
} else {
    kind.profile()
}
```

`drawing/FrameContent.kt` (đầu `draw`, sau `clipRect`; hàm mới; `OPAQUE = 0xFF000000.toInt()` trong `companion`):

```kotlin
    fun draw(canvas: Canvas, activeLayer: LayerId, live: Stroke?, eraseAll: Boolean = false) {
        // ...
            if (live != null && live.brush.erase && eraseAll) {
                compose(canvas, background, emptyList())
                layers.filter { it.visible && it.bitmap != null }.forEach { drawErasing(canvas, it, live) }
                return
            }
        // ... unchanged from here

    fun colorAt(x: Int, y: Int): Int? {
        if (x !in 0 until width || y !in 0 until height) return null
        val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(pixel)
        canvas.translate(-x.toFloat(), -y.toFloat())
        canvas.clipRect(0, 0, width, height)
        compose(canvas, background, layers)
        val color = pixel.getPixel(0, 0)
        pixel.recycle()
        return color or OPAQUE
    }
```

`EditorUiState.kt` (`Ready` thêm `val eyedropper: Boolean = false`):

```kotlin
        fun strokeSpec(): BrushSpec? = if (eyedropper) {
            null
        } else {
            when (tool) {
                EditorTool.BRUSH -> BrushSpec(
                    kind = brush.kind,
                    sizePx = brush.sizePx.toFloat(),
                    argb = brush.argb ?: EditorBrushDefaults.pencil(project.background).argb,
                    opacityPercent = brush.opacityPercent,
                    stabilizerPercent = brush.stabilizerPercent,
                    pressure = pressureOn,
                )
                EditorTool.ERASER -> EditorBrushDefaults.eraser(eraser.sizePx.toFloat(), eraser.softnessPercent)
                else -> null
            }
        }
```

`EditorViewModel.kt` (phần đổi; `open()` thêm `eraser = savedEraser()`; `onToolClick` thêm `onEyedropperCancel()` ở cuối; `updateBrush` thêm `savedState[KEY_COLOR] = brush.argb`; `savedBrush()` thêm `argb = savedState.get<Int>(KEY_COLOR)?.takeIf { it ushr 24 == 0xFF }`; `companion` thêm `KEY_COLOR = "color"`, `KEY_ERASER_SIZE = "eraserSize"`, `KEY_SOFTNESS = "softness"`, `KEY_ERASE_ALL = "eraseAll"`, `OPAQUE`):

```kotlin
    // commitStroke, after `val frame = ...`:
        if (current.eyedropper) return
        // ... erasing, as T-022
        val committed: EditorStep? = if (erasing && current.eraser.allLayers) {
            frame.commitEraseAll(stroke)
        } else {
            frame.commitStep(current.activeLayerId, stroke)
        }
        val step = committed ?: return
        // ... history, state, as T-022
        val points = stroke.points.size
        logger.debug(
            LOG_TAG,
            when {
                step is EraseAllStep -> "Erase all: points=$points layers=${step.steps.size}"
                erasing -> "Erase: points=$points"
                else -> "Stroke: points=$points"
            },
        )

    fun onToolAgain(tool: EditorTool) {
        if (state.value !is EditorUiState.Ready) return
        when (tool) {
            EditorTool.BRUSH -> onSheetOpen(EditorSheet.BRUSH)
            EditorTool.ERASER -> onSheetOpen(EditorSheet.ERASER)
            else -> effectChannel.trySend(EditorEffect.ComingSoon)
        }
    }

    fun onSheetOpen(sheet: EditorSheet) {
        if (state.value !is EditorUiState.Ready) return
        onEyedropperCancel()
        setSheet(sheet)
    }

    fun onEraserSizeChange(sizePx: Int) {
        updateEraser { it.copy(sizePx = sizePx.coerceIn(ToolLimits.sizes)) }
    }

    fun onSoftnessChange(percent: Int) {
        updateEraser { it.copy(softnessPercent = percent.coerceIn(ToolLimits.percents)) }
    }

    fun onEraseAllChange(on: Boolean) {
        if (state.value !is EditorUiState.Ready) return
        updateEraser { it.copy(allLayers = on) }
        logger.info(LOG_TAG, "Erase all layers: ${if (on) "on" else "off"}")
    }

    fun onColorClick(argb: Int) {
        if (state.value !is EditorUiState.Ready) return
        updateBrush { it.copy(argb = argb or OPAQUE) }
        logger.info(LOG_TAG, "Color: chosen")
    }

    fun onEyedropperClick() {
        if (state.value !is EditorUiState.Ready) return
        setSheet(null)
        state.update { if (it is EditorUiState.Ready) it.copy(eyedropper = true) else it }
        logger.info(LOG_TAG, "Eyedropper: on")
    }

    fun onEyedropperCancel() {
        val current = state.value as? EditorUiState.Ready ?: return
        if (!current.eyedropper) return
        state.update { if (it is EditorUiState.Ready) it.copy(eyedropper = false) else it }
        logger.info(LOG_TAG, "Eyedropper: off")
    }

    fun onColorPick(frameId: FrameId, x: Float, y: Float) {
        val current = state.value as? EditorUiState.Ready ?: return
        if (!current.eyedropper) return
        val frame = current.frame?.takeIf { it.frameId == frameId } ?: return
        // floor, not toInt: -0.5 is outside the canvas, not on its first pixel.
        val color = frame.colorAt(floor(x).toInt(), floor(y).toInt()) ?: return
        val brush = current.brush.copy(argb = color)
        savedState[KEY_COLOR] = color
        state.update { if (it is EditorUiState.Ready) it.copy(brush = brush, eyedropper = false) else it }
        logger.info(LOG_TAG, "Color: picked")
    }

    private fun updateEraser(change: (EraserSettings) -> EraserSettings) {
        val current = state.value as? EditorUiState.Ready ?: return
        val eraser = change(current.eraser)
        savedState[KEY_ERASER_SIZE] = eraser.sizePx
        savedState[KEY_SOFTNESS] = eraser.softnessPercent
        savedState[KEY_ERASE_ALL] = eraser.allLayers
        state.update { if (it is EditorUiState.Ready) it.copy(eraser = eraser) else it }
    }

    private fun savedEraser(): EraserSettings {
        val defaults = EraserSettings()
        return EraserSettings(
            sizePx = savedState.get<Int>(KEY_ERASER_SIZE)?.takeIf { it in ToolLimits.sizes } ?: defaults.sizePx,
            softnessPercent = savedState.get<Int>(KEY_SOFTNESS)?.takeIf { it in ToolLimits.percents }
                ?: defaults.softnessPercent,
            allLayers = savedState.get<Boolean>(KEY_ERASE_ALL) ?: defaults.allLayers,
        )
    }
```

`EditorCanvas.kt` (tham số `onColorPick: (FrameId, Float, Float) -> Unit = { _, _, _ -> }`, `val picking = state.eyedropper`, khóa `pointerInput(frame, state.tool, picking, canvasSize)`):

```kotlin
                    override fun onStrokeEnd() {
                        val spec = brush
                        val last = livePoints.lastOrNull()
                        if (frame != null && picking && last != null) {
                            currentOnColorPick(frame.frameId, last.x, last.y)
                        } else if (frame != null && spec != null && livePoints.isNotEmpty()) {
                            currentOnStroke(frame.frameId, Stroke(spec, livePoints))
                        }
                        livePoints = emptyList()
                    }
                // ...
                detectCanvasGestures(drawEnabled = frame != null && (picking || state.strokeSpec() != null), listener)

// drawFrame:
        val eraseAll = state.tool == EditorTool.ERASER && state.eraser.allLayers
        frame.draw(canvas, state.activeLayerId, live, eraseAll)
```

`EditorWorkspace.kt` (thân `EditorWorkspace` sau `EditorCanvas(..., onColorPick = actions.onColorPick)`; `Toolbar` nhận `moreSelected`, `onMoreClick` thay `onComingSoon` và vẽ "thêm" bằng `ToolShape(..., moreSelected)`; `OptionsColumn(state, actions, onComingSoon)` như mục (c); `MenuGap = 6.dp`):

```kotlin
        OptionsColumn(
            state = state,
            actions = actions,
            onComingSoon = onComingSoon,
            modifier = Modifier
                .align(BiasAlignment(1f, OPTIONS_VERTICAL_BIAS))
                .padding(end = Spacing.xs),
        )
        val menuOpen = state.sheet == EditorSheet.MORE
        // The latest actions: the block of pointerInput(Unit) lives as long as the layer under the menu.
        val currentActions by rememberUpdatedState(actions)
        if (menuOpen) {
            // Takes every touch under the menu and the toolbar: a tap closes the menu, nothing draws.
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag(EditorTestTags.MORE_SCRIM)
                    .pointerInput(Unit) { detectTapGestures { currentActions.onDismiss() } },
            )
        }
        Row(
            modifier = Modifier
                .align(BiasAlignment(-1f, TOOLBAR_VERTICAL_BIAS))
                .padding(start = ToolbarStartMargin),
            horizontalArrangement = Arrangement.spacedBy(MenuGap),
        ) {
            Toolbar(
                selected = state.tool,
                moreSelected = menuOpen || state.eyedropper,
                onToolClick = onToolClick,
                onToolAgain = onToolAgain,
                onMoreClick = {
                    when {
                        menuOpen -> actions.onDismiss()
                        state.eyedropper -> actions.onEyedropperCancel()
                        else -> actions.onSheetOpen(EditorSheet.MORE)
                    }
                },
            )
            if (menuOpen) MoreMenu(actions, Modifier.padding(top = MenuGap))
        }

// OptionsColumn:
    val erasing = state.tool == EditorTool.ERASER
    val sizePx = if (erasing) state.eraser.sizePx else state.brush.sizePx
    val swatch = state.brush.argb?.let { Color(it) } ?: colors.secondary
    val openColor = { actions.onSheetOpen(EditorSheet.COLOR) }
    val openSize = { actions.onSheetOpen(if (erasing) EditorSheet.ERASER else EditorSheet.BRUSH) }
    // COLOR cell: openColor, background(swatch); SIZE cell: openSize; OPACITY cell: openColor; LAYERS: onComingSoon
```

`EditorSheets.kt` (nhánh mới của `EditorSheetHost`; `SwitchRow` thay cả hàm; bốn composable mới):

```kotlin
        EditorSheet.ERASER -> SheetFrame(stringResource(R.string.editor_sheet_eraser), actions.onDismiss, modifier) {
            EraserSheetBody(state.eraser, actions)
        }
        EditorSheet.COLOR -> SheetFrame(stringResource(R.string.editor_sheet_color), actions.onDismiss, modifier) {
            ColorSheetBody(state.brush, actions)
        }
        EditorSheet.MORE, null -> Unit

@Composable
private fun SwitchRow(
    text: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    tag: String,
    supporting: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget)
            .testTag(tag)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(SwitchGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SupportingGap)) {
            Text(text = text, color = colors.onSurface, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) {
                Text(text = supporting, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun EraserSheetBody(eraser: EraserSettings, actions: EditorSheetActions) {
    EditorSlider(
        label = stringResource(R.string.editor_slider_size),
        valueText = stringResource(R.string.editor_size_px, eraser.sizePx),
        value = eraser.sizePx,
        range = ToolLimits.sizes,
        onChange = actions.onEraserSizeChange,
        tag = EditorTestTags.SLIDER_SIZE,
    )
    EditorSlider(
        label = stringResource(R.string.editor_slider_softness),
        valueText = stringResource(R.string.editor_percent, eraser.softnessPercent),
        value = eraser.softnessPercent,
        range = ToolLimits.percents,
        onChange = actions.onSoftnessChange,
        tag = EditorTestTags.SLIDER_SOFTNESS,
    )
    SwitchRow(
        text = stringResource(R.string.editor_erase_all),
        checked = eraser.allLayers,
        onChange = actions.onEraseAllChange,
        tag = EditorTestTags.ERASE_ALL,
        supporting = stringResource(R.string.editor_erase_all_off),
    )
}

@Composable
private fun ColorSheetBody(brush: BrushSettings, actions: EditorSheetActions) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Each swatch shows 36 dp inside a 48 dp touch target, so two swatches side by side are 12 dp apart as on the
        // design; the row starts 6 dp to the left, so the first swatch lines up with the text below.
        val perRow = ((maxWidth + SwatchInset * 2) / TouchTarget).toInt().coerceAtLeast(1)
        Column(Modifier.offset(x = -SwatchInset).selectableGroup()) {
            EditorPalette.colors.chunked(perRow).forEachIndexed { row, colors ->
                Row {
                    colors.forEachIndexed { column, argb ->
                        val index = row * perRow + column
                        Swatch(index, argb, selected = argb == brush.argb, onClick = { actions.onColorClick(argb) })
                    }
                }
            }
        }
    }
    EditorSlider(
        label = stringResource(R.string.editor_slider_opacity),
        valueText = stringResource(R.string.editor_percent, brush.opacityPercent),
        value = brush.opacityPercent,
        range = ToolLimits.opacities,
        onChange = actions.onOpacityChange,
        tag = EditorTestTags.SLIDER_OPACITY,
    )
    Text(
        text = stringResource(R.string.editor_color_tip),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun Swatch(index: Int, argb: Int, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(R.string.editor_swatch, index + 1)
    Box(
        modifier = Modifier
            .size(TouchTarget)
            .testTag(EditorTestTags.swatch(index))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(Modifier.size(SwatchSize).border(SwatchRingWidth, colors.onSurface, CircleShape))
        }
        Box(
            Modifier
                .size(if (selected) SwatchChosenDisc else SwatchDisc)
                .clip(CircleShape)
                .background(Color(argb))
                .border(SwatchOutlineWidth, colors.outlineVariant, CircleShape),
        )
    }
}

@Composable
internal fun MoreMenu(actions: EditorSheetActions, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .width(MenuWidth)
            .testTag(EditorTestTags.MORE_MENU)
            .clip(RoundedCornerShape(MenuCorner))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(vertical = Spacing.sm),
    ) {
        MenuRow(
            icon = R.drawable.ic_editor_colorize,
            title = stringResource(R.string.editor_eyedropper),
            subtitle = stringResource(R.string.editor_eyedropper_hint),
            tag = EditorTestTags.EYEDROPPER,
            onClick = actions.onEyedropperClick,
        )
    }
}

@Composable
private fun MenuRow(@DrawableRes icon: Int, title: String, subtitle: String, tag: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MenuRowHeight)
            .testTag(tag)
            .clip(RoundedCornerShape(MenuRowCorner))
            .background(colors.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = HeaderEndPadding, vertical = MenuRowVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(SwitchGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(TileIconSize),
            tint = colors.secondary,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SupportingGap)) {
            Text(text = title, color = colors.onSurface, style = MaterialTheme.typography.titleSmall)
            Text(text = subtitle, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}
```

Hằng dp mới của `EditorSheets.kt`: `SupportingGap = 2`, `SwatchSize = 36`, `SwatchDisc = 32`, `SwatchChosenDisc = 28`, `SwatchRingWidth = 2`, `SwatchOutlineWidth = 1`, `SwatchInset = 6`, `MenuWidth = 296`, `MenuCorner = 16`, `MenuRowHeight = 58`, `MenuRowCorner = 14`, `MenuRowVerticalPadding = 10`.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Stroke.kt` | `BrushSpec.softnessPercent`; `EditorBrushDefaults.eraser(sizePx, softnessPercent)` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Brushes.kt` | Hồ sơ tẩy theo độ mềm; (dự phòng) hồ sơ tẩy mềm theo cách vẽ mép mờ thay thế của mục 3.4 |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeRasterizer.kt` | (dự phòng) Mục 3.4: tẩy mềm bằng dấu `RadialGradient` với `DST_OUT`; phương án chính không sửa tệp này |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/EraseAllStep.kt` | `EraseAllStep`, `FrameContent.commitEraseAll` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | `draw(..., eraseAll)`; `colorAt` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `BrushSettings.argb`; `EraserSettings.softnessPercent`, `allLayers`; `EditorSheet.ERASER`, `COLOR`, `MORE`, `atBottom`; `EditorPalette` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.eyedropper`; `strokeSpec()` theo màu, độ mềm, hút màu |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `onToolAgain(ERASER)`; tám hàm mới; `commitStroke` tẩy mọi layer, bỏ nét khi hút; khóa `SavedStateHandle` mới |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Chế độ hút màu; nét tẩy mọi layer đang kéo |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | `actions`; cột phải mở bảng, ô màu theo màu chọn; nút "thêm", menu, lớp phủ |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | `EditorSheetActions` mới; bảng "Eraser", "Color"; `MoreMenu`; `SwitchRow` có dòng phụ |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Truyền `actions`; chỗ thông báo theo `atBottom`; Back tắt hút màu; nối `EditorRoute`; thẻ test mới |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 9 chuỗi mới |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | 9 chuỗi mới, bản tiếng Việt |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_colorize.xml` | Biểu tượng dòng "Eyedropper" |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/EraseAllTest.kt` | 8 test: độ mềm, tầm với, hoàn tác tẩy mềm, tẩy mọi layer, nét đang kéo, `colorAt` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorEraserColorTest.kt` | 7 test ViewModel (một test cho nhánh thiếu bộ nhớ của T-061, mục 6) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorEraserColorSheetsTest.kt` | 14 test giao diện hai bảng, cột phải, nút "thêm", menu |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `readyState` nhận `eraser`, `eyedropper` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorToolsTest.kt` | Mục 3.5 (`toolAgain_opensBrushSheet_otherToolsComingSoon`, test của T-022) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Mục 3.5 (`notBuiltControls_callComingSoon`) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvasGestureTest.kt` | `show()` truyền `onColorPick`; 1 test hút màu qua cử chỉ, đặt trước `eraser_dragErasesUnderFinger_twoFingersNothing`, sau `stylusPressure_kept_fingerPressureIsOne` của T-022 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | 6 test trên màn thật; hàm phụ `centerOf` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | 4 test ảnh mới; `Screen` nhận `tool` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-eraser_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-eraser_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_color-picker_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_color-picker_dark.png` | Ảnh chuẩn mới |
| Sửa | `app/src/deviceScenarios/T-022-bang-co.txt` | Mục 3.5: chạm lại tẩy nay mở bảng "Eraser", Back đóng; nối vào cuối tệp các bước của T-060 (bảng "Color", menu "thêm", hút màu) trên cùng dự án, không qua onboarding lần hai; `criterion` nối câu của T-060; `timeout: 180` thành `220`. Không tạo tệp kịch bản riêng: tệp thứ bảy làm tổng ngân sách 1820 giây, vượt trần 1680 (mục 4) |
| Sửa | `docs/features/editor/design/review/summary.md` | `scripts/design-compare.sh editor` sinh lại (4 ảnh mới được so) |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-eraser_light_compare.png` | Ảnh so sánh do `design-compare.sh` sinh |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-eraser_dark_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_color-picker_light_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_color-picker_dark_compare.png` | Như trên |

Mười ảnh chuẩn có sẵn của `feature/editor/src/test/screenshots/` (bảy của T-018 tới T-021, ba `tool-brush` của T-022) không đổi (đã kiểm khi chạy thử, mục 4.1). Nơi đọc ảnh chuẩn: `scripts/check.sh` (theo đường dẫn trong test) và `scripts/design-compare.sh`. `summary.md` do `scripts/design-compare.sh editor` ghi lại; các nơi khác có chữ `summary.md` (`scripts/design-compare/DesignCompare.java` ghi ra chính tệp này; `scripts/device-session.sh`, `.github/workflows/device-session.yml` nói tới `summary.md` của thư mục phiên thử; `scripts/tests/run.sh` dùng dữ liệu thử riêng) không bị ảnh hưởng, như plan T-022 đã tra.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới. Màn vẽ đi sau `feature_editor_enabled` có sẵn.
- Quảng cáo: Không chạm. Bảng công cụ và menu "thêm" không có quảng cáo (spec mục 5).
- Sự kiện phân tích: Không chạm. Không thêm sự kiện nào.
- File R2: Không chạm.
- Dữ liệu trên máy: Không thêm khóa DataStore. Màu, cài đặt tẩy, bảng đang mở chỉ nằm trong `SavedStateHandle` (4 khóa mới `color`, `eraserSize`, `softness`, `eraseAll`); về mặc định ở lần mở dự án sau, như cài đặt cọ của T-022. Tẩy chỉ đổi điểm ảnh của ô đã có, không thêm trường nào vào `project.json`.
- **Quyền truy cập:** Không thêm. Đã tra từ API 26 tới 36: `android.graphics.Bitmap.createBitmap`, `getPixel`, `Canvas.translate`, `clipRect`, `saveLayer`, `BlurMaskFilter`, `PorterDuffXfermode` không cần quyền; hút màu đọc ảnh trong bộ nhớ của app, không chụp màn hình. Không thêm: `READ_MEDIA_IMAGES`, `WRITE_EXTERNAL_STORAGE` (nhập ảnh là T-036).
- **Thư viện và SDK:** Không thêm. Lớp mới dùng: `androidx.compose.foundation.layout.BoxWithConstraints`, `offset`, `heightIn`, `androidx.compose.foundation.gestures.detectTapGestures`, `androidx.compose.foundation.shape.CircleShape` từ BOM Compose có sẵn qua plugin `template.android.compose` (đã có trên classpath của module, T-018 dùng); `android.graphics.*` của nền tảng. Không sửa `build.gradle.kts` của module.

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** tẩy mềm dùng `BlurMaskFilter` với `PorterDuff.Mode.CLEAR`, như cọ "Soft"/"Airbrush" của T-022; điểm ảnh mép mờ có thể khác nhau giữa macOS và CI Linux (plan T-022, mục 3.4).
- **Điều kiện chuyển:** `EraseAllTest.softness_softensEdge` hay `softErase_undoRestoresExactly` qua trên máy phiên nhưng đỏ ở `pr-check`, hay ngược lại, hai lần liên tiếp với cùng điểm đo; hoặc đỏ trên máy phiên ở cùng điểm đo sau hai lần chỉnh số (máy phiên chạy Linux như CI, còn số của plan đo trên macOS); hoặc T-022 đã chuyển sang phương án dự phòng của nó (mép mờ bằng `RadialGradient`).
- **Cách làm thay:** dùng đúng cách vẽ mép mờ mà T-022 đang dùng sau khi chuyển (dấu tròn `RadialGradient`, đặc ở tâm, trong suốt ở mép) cho tẩy, với `xfermode` `DST_OUT` thay `CLEAR` để độ trong của dấu thành độ tẩy; chỉ chạm `Brushes.kt` và `StrokeRasterizer.kt` (cả hai có trong mục 3.2, ghi "(dự phòng)"). Tiêu chí và test ở mục 4 giữ nguyên: các test so khoảng alpha (mép trong 1 tới 254, tâm 0, xa nét 255) và so ảnh trước, sau khi hoàn tác chứ không so đúng giá trị mép.

### 3.5. Hành vi đã có bị đổi

`EXISTING_TESTS_ROOT=<worktree chạy thử> python3 scripts/existing-tests.py docs/features/editor/plans/T-060-bang-eraser-color-hut-mau.md` (2026-12-08, chạy trên worktree chạy thử dựng từ 481c9ee, để thấy test của T-022) báo 847 test dùng tên của các file trong mục 3.2: 72 ở nhóm "Cần xem trước", 305 ở nhóm "Nên xem". Phần lớn là test của module khác khớp vì tên chung (`frame`, `draw`, `Ready`, `commit`); plan không sửa module nào ngoài `:feature:editor` nên các test đó không đổi (chạy thử: mọi module qua). Đã đọc các test của `feature/editor` trong hai nhóm (số trong ngoặc là số test script liệt kê, không phải số test của lớp): `EditorScreenTest` (19), `EditorRouteTest` (19), `EditorViewModelTest` (21), `EditorAutosaveTest` (39), `EditorUndoTest` (24), `EditorScreenScreenshotTest` (7), `EditorCanvasGestureTest` (4), `DefaultEditorRepositoryTest` (9), `FrameContentTest` (8), `StrokeStepTest` (10), và của T-022 ở 481c9ee: `BrushesTest` (9 trong 10 test của lớp), `EditorSheetsTest` (7 trong 14), `EditorToolsTest` (7 trong 11), `EraserTest` (3 trong 4); đã đọc đủ cả bốn lớp của T-022. Test của T-022 (chưa có trên `origin/main`, có ở 481c9ee) được ghi "(test của T-022)". Khi chạy thử, mọi test có sẵn qua mà không đổi câu khẳng định nào, trừ hai test ở hai dòng đầu bảng dưới.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm lại công cụ tẩy đang chọn gửi `ComingSoon` | "`onToolAgain`: `ERASER` mở `EditorSheet.ERASER`" | `EditorToolsTest.toolAgain_opensBrushSheet_otherToolsComingSoon` (test của T-022; dòng `onToolAgain(ERASER)` rồi hiệu ứng đúng `[ComingSoon, ComingSoon]`) | Viết lại tại chỗ, cùng tên (ADR-0031, câu 1 của tối đa 3). Ý định: công cụ có bảng mở bảng của nó, công cụ chưa có bảng báo "Coming soon" đúng một lần mỗi lần chạm lại. Câu mới: sau `onToolAgain(ERASER)`: `sheet == ERASER`, log có "Sheet: ERASER"; `onToolClick(FILL)`: `sheet == null`; `onToolAgain(FILL)`: `sheet == null`; hiệu ứng đúng `[ComingSoon]`. Phần cọ của test giữ nguyên. Đối chứng đỏ khi ý định bị phá: `FILL` mở bảng thì `sheet` khác `null`; `FILL` không báo thì danh sách hiệu ứng rỗng; tẩy vẫn báo thì danh sách có hai phần tử |
| Nút "thêm", ô màu, ô cỡ, ô độ mờ gọi `onComingSoon` | "Cột phải: ô màu và ô độ mờ gọi `onSheetOpen(COLOR)`, ô cỡ ...; nút "thêm" ... `onSheetOpen(MORE)`" | `EditorScreenTest.notBuiltControls_callComingSoon` (bản đã sửa ở T-022: vòng lặp 10 thẻ `notBuilt`, rồi `comingSoonCalls == 10`) | Viết lại tại chỗ, cùng tên (ADR-0031, câu 2). Ý định: điều khiển chưa làm thì báo "Coming soon", không gọi gì khác. Câu mới: vòng lặp qua 6 thẻ `notBuilt` (`LAYERS`, `ONION`, `PLAY`, `FPS`, `DUPLICATE`, `ADD_FRAME`), sau lần chạm thứ `index` thì `comingSoonCalls == index + 1`; rồi chạm `MORE`, `COLOR`, `SIZE`, `OPACITY` lần lượt: `comingSoonCalls` vẫn 6 sau mỗi lần; rồi chạm `tool(BRUSH)`: vẫn 6, `toolAgain == [BRUSH]`; cuối test `tools`, `frames` rỗng, `backClicks == 0`. Bốn điều khiển đã làm được kiểm ở test mới (`EditorEraserColorSheetsTest.optionsColumn_opensSheets_showsColor`, `moreButton_opensClosesAndCancels`), không bị nới. Đối chứng: một thẻ `notBuilt` gọi gì khác `onComingSoon` thì số đếm lệch; một trong bốn điều khiển mới còn gọi `onComingSoon` thì số đếm lớn hơn 6 |
| Kịch bản emulator: chạm lại tẩy không mở bảng | Như dòng đầu | `app/src/deviceScenarios/T-022-bang-co.txt` (tệp của T-022: `tap desc="Eraser"` hai lần, `expect_no id=editor_sheet`, `shot eraser`) | Viết lại cuối tệp và dòng `criterion`: chạm "Eraser" hai lần, `wait text="Erase on all layers" 10`, `shot eraser`, `back`, `wait id=editor_canvas 10`, `expect_no id=editor_sheet` (Back đóng bảng mà không rời màn); các bước bảng "Color" và hút màu nối tiếp sau đó (mục 4). Đây là kịch bản, không phải test JVM, không tính vào ba câu ADR-0031 |
| `EditorSheet` có một giá trị; thông báo chuyển lên đỉnh khi `sheet != null` | "thông báo chuyển lên đỉnh khi bảng ở đáy mở (`sheet?.atBottom`)" | `EditorRouteTest.settingNotSaved_showsMessage` (test của T-022, bảng "Brush" mở) | Giữ nguyên: `BRUSH.atBottom` đúng. Menu "thêm" giữ thông báo ở đáy; không test nào có sẵn kiểm chỗ thông báo khi menu mở |
| Thanh công cụ là con trực tiếp của vùng làm việc, vẽ trước cột phải | "Thanh công cụ và menu nằm chung một `Row` căn như thanh công cụ của T-018 ... hàng cao bằng thanh công cụ nên thanh không dời" | `EditorScreenTest` (các test đo `editor_toolbar`), `EditorScreenScreenshotTest` (mọi ảnh) | Giữ nguyên số và ảnh: đã chạy, các test đo thanh công cụ và 10 ảnh chuẩn có sẵn qua không đổi |
| Ô màu ở cột phải luôn màu `secondary` | "ô màu hiện `brush.argb` (chưa chọn: `secondary`)" | `EditorScreenScreenshotTest` (ảnh có ô màu) | Giữ: `readyState()` không có màu chọn, ảnh có sẵn không đổi (đã chạy). Test mới `optionsColumn_opensSheets_showsColor` |
| `strokeSpec()` của cọ luôn mực T-019; tẩy luôn cứng | "nhánh cọ lấy `brush.argb ?: pencil(...).argb`; nhánh tẩy `eraser(sizePx, softnessPercent)`" | `EditorToolsTest.stroke_usesChosenBrushSizeOpacity`, `eraser_erasesStroke_isOneUndoStep_marksUnsaved` (test của T-022), `EditorCanvasGestureTest.eraser_dragErasesUnderFinger_twoFingersNothing` (test của T-022) | Giữ nguyên: chưa chọn màu thì `argb == null`, độ mềm mặc định 0 cho `eraser(24f)` bằng nhau (data class, tham số mới có mặc định 0). Đã chạy, qua |
| `BrushSpec.profile()` của tẩy là `EraserProfile` | "hồ sơ tẩy `EraserProfile.copy(blurFraction = 0,25 × softnessPercent / 100)`" | `BrushesTest.reach_coversBlurAndCorners` (test của T-022, "tẩy 24: 12"), `EraserTest` (4 test của T-022) | Giữ nguyên: độ mềm 0 cho đúng `EraserProfile`. Đã chạy, qua |
| `FrameContent.draw(canvas, activeLayer, live)` | Thêm `eraseAll: Boolean = false` | `FrameContentTest`, `EraserTest.liveErase_showsLayerBelow` (test của T-022) | Giữ nguyên: mặc định `false` đi đúng nhánh cũ |
| `commitStroke` gọi `commitStep` cho mọi nét được nhận | "tẩy với `eraser.allLayers` gọi `commitEraseAll`"; "bỏ nét khi `eyedropper`" | `EditorViewModelTest`, `EditorUndoTest`, `EditorAutosaveTest`, `EditorToolsTest.strokeOfOtherTool_dropped` (test của T-022) | Giữ nguyên: `allLayers` mặc định tắt, `eyedropper` mặc định tắt; log "Erase: points=N" và "Stroke: points=N" không đổi |
| `onToolClick` chỉ đổi công cụ và đóng bảng | Thêm tắt hút màu | `EditorViewModelTest` (các test `onToolClick`), `EditorToolsTest` | Giữ nguyên: không hút thì `onEyedropperCancel` không làm gì, không log |
| `SwitchRow` cao đúng 48 | `heightIn(min = 48)` | `EditorSheetsTest.brushSheet_matchesDesignNumbers` (test của T-022, bảng cao 508), `touchTargets_atLeast48dp`, `lowWindow_sheetScrolls_closeVisible`, ảnh `tool-brush_*` | Giữ nguyên số và ảnh: không có dòng phụ thì hàng vẫn 48 (đã chạy) |
| `EditorSheetActions`, `readyState`, `EditorWorkspace`, `EditorCanvas` | Thêm tham số có mặc định | Mọi test dựng chúng | Không đổi |

## 4. Kiểm thử

Khung rỗng của bước 3 (đã dựng và chạy khi viết plan, kết quả ở mục 4.1): trên code của T-022, lớp, hàm, tham số, thẻ test, chuỗi và biểu tượng mới có chữ ký đúng; `profile()` của tẩy bỏ qua độ mềm; `commitEraseAll` trả `null`; `colorAt` trả `null`; `draw` bỏ qua `eraseAll`; `strokeSpec()` như T-022 (bỏ qua `argb`, độ mềm, hút màu); `commitStroke` như T-022; tám hàm mới của ViewModel rỗng, `onToolAgain(ERASER)` vẫn gửi `ComingSoon`; `EditorSheetHost` không vẽ gì cho `ERASER`, `COLOR`; không có `MoreMenu` hay lớp phủ; nút "thêm" và ba ô cột phải gọi `onComingSoon`; ô màu luôn `secondary`; canvas không có chế độ hút.

Dữ liệu chung. `EraseAllTest`: `@GraphicsMode(NATIVE)`, khung 200 × 400 trên nền trắng, mực `INK = 0xFF2F6FE0`, đỏ `RED = 0xFFE5484D`; `inked()` có ba layer dưới, ẩn, trên, mỗi layer có nét Pencil 8 dọc x = 60 từ y = 20 tới 380, `edited` đã xóa; `filled()` một layer tô đặc `INK`; `across(spec)` từ (20, 100) tới (180, 100) qua (100, 100). `EditorEraserColorTest`: dựng ViewModel như `EditorToolsTest` của T-022 (`MainDispatcherRule`, `runTest`, canvas 1080 × 1920), `line(spec)` từ (100, 100) tới (300, 300) qua (200, 200), `RED`, `GREEN = 0xFF30A46C`. `EditorEraserColorSheetsTest`: `EditorScreen` không trạng thái, khung `en-w411dp-h891dp-xxhdpi`, `@GraphicsMode(NATIVE)`, ghi mọi callback vào danh sách, màu theme đọc trong `setContent`, `BLUE = 0xFF3E9BF5`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-2, tiêu chí 8: chạm lại tẩy mở bảng | Unit test ViewModel | `EditorToolsTest.toolAgain_opensBrushSheet_otherToolsComingSoon` viết lại (mục 3.5) |
| KB-2, tiêu chí 8: bảng "Eraser" đủ phần, báo hành động | Compose UI test | `EditorEraserColorSheetsTest.eraserSheet_hasSizeSoftnessAndAllLayers`: `readyState(tool = ERASER, sheet = ERASER)`: có chữ "Eraser"; `editor_slider_size` có "Size", "24 px"; `editor_slider_softness` có "Softness", "0%"; `editor_erase_all` có "Erase on all layers", "Off erases only the selected layer." và tắt; đối chứng: không có `editor_slider_stabilizer`, `editor_pressure`. `SetProgress(40f)` cỡ, `SetProgress(30f)` độ mềm, chạm công tắc, chạm `editor_sheet_close`: `eraserSizes == [40]`, `softnesses == [30]`, `eraseAllChanges == [true]`, `dismissCalls == 1`, `comingSoonCalls == 0` |
| KB-2, tiêu chí 8: số liệu bảng "Eraser" | Compose UI test `NATIVE`, khung 411 × 891 | `eraserSheet_matchesDesignNumbers` (cộng trừ 1 dp): `editor_sheet` cao 296, đáy trùng đáy màn; `editor_slider_size` cách đỉnh bảng 96, cách trái 24, rộng 363; độ mềm cách thanh cỡ 16; hàng công tắc cách độ mềm 16, cao 48 |
| KB-2, tiêu chí 8: cài đặt tẩy trong ViewModel | Unit test ViewModel | `EditorEraserColorTest.eraserSettings_changeAndClamp`: đối chứng `EraserSettings(24, 0, false)`; `onEraserSizeChange(40)`: 40; `(0)`: 1; `(500)`: 100; `onSoftnessChange(101)`: 100; `(-1)`: 0; `(30)`; `onEraseAllChange(true)`: đúng, log `info` "Erase all layers: on"; `onToolClick(ERASER)`: `strokeSpec() == eraser(100f, softnessPercent = 30)`; `brush == BrushSettings()`; không log nào chứa "Softness" hay "Size" |
| KB-2, tiêu chí 8: độ mềm làm mép mờ | Unit test Robolectric `NATIVE` | `EraseAllTest.softness_softensEdge`: `filled()`, tẩy 24 độ mềm 100 theo `across`: (100, 100) alpha 0; (100, 114) alpha trong 1 tới 254; (100, 140) alpha 255. Đối chứng: độ mềm 0 thì (100, 114) alpha 255 |
| KB-2, tiêu chí 8: tầm với và vùng hoàn tác tính mép mềm | Unit test | `EraseAllTest.softness_reachesFartherAndAddsToBounds`: `eraser(24f, 0).reachPx() == 12`, `(24f, 50)` 18, `(24f, 100)` 24 (sai số 0,01); nét một điểm (100, 100) tẩy 24 độ mềm 100: `bounds == Rect(74, 74, 126, 126)` |
| KB-2, tiêu chí 8: hoàn tác tẩy mềm đúng điểm ảnh | Unit test Robolectric `NATIVE` | `EraseAllTest.softErase_undoRestoresExactly`: `filled()`, chép `before`; tẩy 100 độ mềm 100 từ (60, 200) tới (140, 200): (100, 200) alpha 0; (100, 256), 6 điểm ảnh ngoài mép cứng, alpha trong 1 tới 254 (mép mềm có thật); không điểm ảnh nào ngoài `stroke.bounds(200, 400)` khác `before`; `undo`: `sameAs(before)`. Khung rỗng (tẩy cứng) đỏ ở câu mép mềm ("soft edge: 255"); đối chứng trên code thật với `reachPx()` bỏ qua độ mềm: đỏ "pixels changed outside the bounds" (mục 4.1) |
| KB-2, tiêu chí 8: tẩy mọi layer, một bước | Unit test Robolectric `NATIVE` | `EraseAllTest.eraseAll_clearsEveryVisibleLayer_oneStep`: `inked()`; `commitEraseAll(across(tẩy 24))`: `steps` là `[dưới, trên]`; (60, 100) của hai layer là 0; (60, 200) của layer trên là `INK`; layer ẩn `sameAs` bản trước, `edited` sai; hai layer hiện `edited` đúng; `undo`: cả hai `sameAs` bản trước; `redo`: lại 0. `eraseOne_control_bottomKept` (đối chứng): `commitStep(top, ...)` để layer dưới (60, 100) là `INK` |
| KB-2, tiêu chí 8: không có gì để tẩy | Unit test Robolectric `NATIVE` | `EraseAllTest.eraseAll_nothingToErase_null`: hai ô trống: `commitEraseAll` trả `null`, không ô nào có ảnh hay `edited`. Đối chứng: vẽ Pencil vào layer trên thì `commitEraseAll` cho đúng `[trên]` |
| KB-2, tiêu chí 8: nét tẩy mọi layer đang kéo | Unit test Robolectric `NATIVE` | `EraseAllTest.liveEraseAll_showsBackground`: `inked()`; `draw(canvas, top, live = across(tẩy), eraseAll = true)`: (60, 100) trắng (nền hiện ra), (60, 200) `INK`. Đối chứng: `eraseAll = false` thì (60, 100) là `INK` của layer dưới |
| KB-16 (của T-061) khi tẩy mọi layer | Unit test ViewModel | `EditorEraserColorTest.eraseAll_noMemoryForPatch_clearsHistory`: dự án hai layer, nét cọ lên layer trên, chọn tẩy, bật "Erase on all layers". Đối chứng: tẩy mọi layer thì `canUndo` đúng, `onUndoClick()` trả lại mực ở (200, 200). `repository.areaCopyFails = true` (tắt lại trong `finally`), tẩy mọi layer: (200, 200) của layer trên trong suốt (nét vẫn tẩy), `canUndo` sai, log "Undo: history cleared (no memory)". Chỉ chạy được sau T-061 (`areaCopyFails`, `CellPatch.lost`); T-061 không có trên nhánh chính thì bỏ test này cùng nhánh `patchLost()` (mục 7) |
| KB-2, tiêu chí 8: qua ViewModel, tự lưu | Unit test ViewModel | `EditorEraserColorTest.eraseAllLayers_oneStepOverBothLayers_savesBoth`: dự án hai layer, layer dưới có sẵn nét Pencil qua (200, 200) (`edited` đã xóa); vẽ nét cọ lên layer trên, `advanceTimeBy(25_001)`: `SAVED`; đối chứng: tẩy với công tắc tắt: dưới vẫn mực, trên trong suốt, `onUndoClick()`. `onEraseAllChange(true)`, nét tẩy: (200, 200) của hai layer trong suốt; log `debug` "Erase all: points=3 layers=2"; `advanceTimeBy(25_001)`: lần ghi cuối của khung 1 có đúng hai `LayerId`, `SAVED`; một `onUndoClick()`: cả hai layer lại là mực; `onUndoClick()` lần nữa lấy lại nét cọ (layer trên trong suốt, layer dưới vẫn mực), `canUndo` sai: tẩy hai layer đúng một bước |
| KB-2, tiêu chí 9: bảng "Color" đủ phần, ô đang chọn | Compose UI test `NATIVE` | `colorSheet_twelveSwatchesAndOpacity`: `readyState(sheet = COLOR, brush = BrushSettings(argb = BLUE))`: có chữ "Color"; đúng 12 node `editor_swatch_0` tới `_11`, không có `_12`; chỉ `editor_swatch_8` `selected`; `editor_slider_opacity` "Opacity", "100%"; có dòng mẹo. Vẽ cửa sổ ra `Bitmap`: tâm ô 2 màu `RED`, tâm ô 8 màu `BLUE`; 17 dp phải tâm ô 8 là `onSurface` (vòng), cùng chỗ ở ô 2 là `surfaceContainerHigh`. Chạm ô 2: `colors == [RED]`. Đối chứng: `argb = null` thì không ô nào `selected` |
| KB-2, tiêu chí 9: số liệu bảng "Color" | Compose UI test `NATIVE`, khung 411 × 891 | `colorSheet_matchesDesignNumbers` (cộng trừ 1 dp): mép trái phần thấy của ô 0 (tâm trừ 18) cách trái 24; vùng chạm 48; tâm ô 0 và ô 1 cách 48 (khoảng thấy 12); ô 6 cùng hàng ô 0; ô 7 thấp hơn ô 0 48 và thẳng cột ô 0; đỉnh phần thấy của ô 0 cách đỉnh bảng 102; thanh "Opacity" cách hàng ô thứ hai 16; bảng cao 328 |
| KB-2, tiêu chí 9: chọn màu và độ đậm trong ViewModel | Unit test ViewModel | `EditorEraserColorTest.colorClick_setsColor_opacityShared`: đối chứng `argb == null`, `strokeSpec().argb == mực`; `onSheetOpen(COLOR)`, `onColorClick(GREEN)`: `argb == GREEN`, bảng vẫn `COLOR`, log "Color: chosen", không log nào chứa "30a46c"; `onOpacityChange(40)`: `opacityPercent == 40`; `(100)`; vẽ nét: (200, 200) là `GREEN` |
| KB-2, tiêu chí 9, 10: ô cột phải mở bảng, hiện màu | Compose UI test `NATIVE` | `optionsColumn_opensSheets_showsColor`: `brush.argb = RED`: tâm `editor_color` màu `RED`; chạm `editor_color`, `editor_size`, `editor_opacity`: `sheets == [COLOR, BRUSH, COLOR]`; `tool = ERASER`, chạm `editor_size`: thêm `ERASER`; chạm `editor_layers`: `comingSoonCalls == 1`. Đối chứng: không màu chọn thì tâm `editor_color` là `secondary` |
| KB-2, tiêu chí 2 (màu) và 9 trên màn thật | Compose UI test (`EditorRouteTest`) | `colorSheet_pickRed_drawsRed`: chạm `editor_color` (bảng mở), `editor_swatch_2`, `editor_sheet_close`: tâm `editor_color` là `RED`; kéo nét qua (540, 960) của canvas: điểm đó `RED` |
| KB-2, tiêu chí 10: menu "thêm" theo thiết kế | Compose UI test `NATIVE`, khung 411 × 891 | `moreMenu_hasEyedropper_matchesDesign` (cộng trừ 1 dp): `sheet = MORE`: `MORE.atBottom` sai và không có node `editor_sheet` (menu không phải bảng đáy, thông báo giữ ở đáy); `editor_more_menu` rộng 296, cách trái 64, thấp hơn đỉnh `editor_toolbar` 6, cao 74; `editor_eyedropper` 296 × 58, cách đỉnh thẻ 8, có "Eyedropper" và "Pick a color from the canvas". Vẽ cửa sổ: 6 dp trong mép trái dòng, giữa chiều cao: `surfaceContainer`; 4 dp dưới đỉnh thẻ, giữa bề rộng: `surfaceContainerHigh`; 16 dp phải tâm `editor_more`: `primary` (nút "thêm" hiện dạng được chọn). Chạm dòng: `eyedropperClicks == 1`. Đối chứng: `sheet = null` thì không có `editor_more_menu` |
| KB-2, tiêu chí 10: nút "thêm" mở, đóng, hủy hút | Compose UI test `NATIVE` | `moreButton_opensClosesAndCancels`: không bảng: chạm `editor_more`: `sheets == [MORE]`; `sheet = MORE`: chạm: `dismissCalls == 1`; `eyedropper = true`: nút hiện `primary`, chạm: `eyedropperCancels == 1`; `sheets` vẫn `[MORE]`, `comingSoonCalls == 0` |
| KB-2, tiêu chí 10: chạm ra ngoài menu | Compose UI test | `moreMenu_tapOutside_dismisses_noStroke`: khung có `frame`, `sheet = MORE`: vuốt 80 dp ngang trên canvas, chạm lớp phủ, chạm `editor_color`: `strokes` rỗng, `sheets` rỗng, `dismissCalls == 3` (lần vuốt cũng đóng menu: không ai tiêu thụ nó nên `detectTapGestures` coi là một lần chạm). Đối chứng: `sheet = null`, cùng lần vuốt: một nét |
| KB-2, tiêu chí 10: một ngón hút, không vẽ; hai ngón không hút | Compose UI test | `EditorCanvasGestureTest.eyedropper_fingerPicksWhereItLeaves_noStroke`: `eyedropper = true`; một ngón từ (200, 400) qua (350, 400) tới (500, 400) của canvas: lúc còn chạm (500, 400) vẫn trắng; nhấc: `strokes` rỗng, đúng một lần hút, khung 1, điểm cách (500, 400) dưới 1 điểm ảnh. Hai ngón: vẫn một lần hút. Đối chứng: `eyedropper = false`, cùng lần kéo: một nét, không thêm lần hút |
| KB-2, tiêu chí 10: màu tại điểm | Unit test Robolectric `NATIVE` | `EraseAllTest.colorAt_seesBackgroundAndVisibleLayers`: `inked()`: `colorAt(60, 200) == INK`; `(10, 10) == WHITE`; chấm đỏ trên layer ẩn tại (150, 300): vẫn `WHITE`; chấm đỏ độ đậm 50 trên layer trên tại (150, 350): alpha 255, xanh lá trong 0x60 tới 0xC0, đỏ trên 0xF0 (trộn với nền trắng); `colorAt(-1, 5)`, `(200, 5)`, `(5, 400)` là `null` |
| KB-2, tiêu chí 10: hút màu trong ViewModel | Unit test ViewModel | `EditorEraserColorTest.eyedropper_picksColorThenLeavesMode`: nét `RED` qua (200, 200); `onColorClick(GREEN)`; `onSheetOpen(MORE)`, `onEyedropperClick()`; nét cọ khi đang hút bị bỏ ((200, 200) vẫn `RED`, `canUndo` không đổi); `onColorPick(khung 1, 1500, 5000)`: vẫn hút, màu `GREEN`; `onColorPick(khung 2, 200, 200)`: không đổi; `onColorPick(khung 1, 200, 200)`: `argb == RED`, hết hút, log "Color: picked", không log nào chứa "e5484d"; hút lại tại (900, 1800): `WHITE`; hút rồi `onToolClick(ERASER)`: hết hút; hút rồi `onEyedropperCancel()`: hết hút, rồi `onColorPick` không đổi màu |
| KB-2, tiêu chí 10: mở bảng, menu và hút trong ViewModel | Unit test ViewModel | `EditorEraserColorTest.sheetOpen_fromOptionsAndMore_eyedropperOff`: `onSheetOpen(COLOR)`: `COLOR`, log "Sheet: COLOR"; `(MORE)`: `MORE`; `onEyedropperClick()`: `sheet == null`, `eyedropper`, `strokeSpec() == null`, log "Eyedropper: on"; `onSheetOpen(COLOR)`: hết hút, log "Eyedropper: off"; không hiệu ứng nào |
| KB-2, tiêu chí 10 trên màn thật | Compose UI test (`EditorRouteTest`) | `eyedropper_fromMoreMenu_setsColor`: vẽ nét mực qua (540, 960); chọn ô 2 trong bảng "Color" (ô cột phải `RED`); chạm `editor_more` (có `editor_more_menu`), `editor_eyedropper` (menu đóng); chạm canvas tại (540, 960): ô cột phải là `INK`, điểm đó vẫn `INK`; chạm `editor_undo` một lần: (540, 960) trắng và `editor_undo` tắt (lần hút không phải bước hoàn tác); kéo nét mới qua (540, 1400): `INK` |
| Back đóng menu "thêm" trước | Compose UI test (`EditorRouteTest`) | `back_closesMoreMenuFirst`: chạm `editor_more` (có `editor_more_menu`); Back của máy: không còn `editor_more_menu`, `backCalls == 0`; Back lần nữa: `backCalls == 1`. Đối chứng (đã chạy, mục 4.1): `BackHandler` của bảng chỉ bật khi `sheet?.atBottom` thì đỏ "the menu closed" |
| Back tắt hút màu trước | Compose UI test (`EditorRouteTest`) | `back_turnsEyedropperOff`: menu, "Eyedropper", Back của máy: `backCalls == 0`; vẽ nét được (mực); Back lần nữa: `backCalls == 1` |
| KB-2, tiêu chí 8 trên màn thật | Compose UI test (`EditorRouteTest`) | `toolAgain_eraser_opensEraserSheet_backCloses`: chạm `editor_tool_eraser` (chọn): không có `editor_sheet`; chạm lại: có, có "Erase on all layers"; Back: không còn bảng, `backCalls == 0` |
| KB-1, trường hợp đặc biệt: giữ sau khi dựng lại | Compose UI test và unit test | `EditorRouteTest.recreate_keepsColorAndEraser`: chọn ô 2, đóng; chọn tẩy, chạm lại (bảng "Eraser"), `SetProgress(30f)` độ mềm, bật công tắc; `scenario.recreate()`: bảng còn mở, có "30%", `editor_erase_all` bật, ô cột phải `RED`. `EditorEraserColorTest.newViewModel_sameSavedState_keepsEraserAndColor`: ViewModel mới trên cùng `SavedStateHandle` giữ `argb == RED`, `EraserSettings(42, 30, true)`, `sheet == ERASER`; hút màu không giữ. Đối chứng: `SavedStateHandle` có `color = 0x00E5484D`, `eraserSize = 500`, `softness = 101`: `argb == null`, `EraserSettings()` |
| KB-1, tiêu chí 5: khung thấp | Compose UI test, khung `en-w640dp-h360dp-land-xxhdpi` | `lowWindow_colorAndEraserSheetsFit`: bảng "Color" bắt đầu dưới thanh tiêu đề (đỉnh ít nhất 48 dp), đáy không quá màn; 12 ô một hàng; nút đóng và thanh "Opacity" thấy trọn 48 dp. Bảng "Eraser": đỉnh ít nhất 48 dp, hàng công tắc thấy trọn 48 dp |
| Vùng chạm | Compose UI test `NATIVE` | `touchTargets_atLeast48dp`: 12 `editor_swatch_*` (không ô nào chồng nhau), `editor_slider_opacity`, `editor_eyedropper`, `editor_slider_size`, `editor_slider_softness`, `editor_erase_all` rộng và cao ít nhất 48 dp |
| Chữ không bị cắt | Compose UI test `NATIVE` | `labels_notCut` và `labels_notCut_vi` (`vi-w411dp-h891dp-xxhdpi`): qua `GetTextLayoutResult`, "Erase on all layers", "Off erases only the selected layer.", "Eyedropper", "Pick a color from the canvas" (và bản tiếng Việt): một dòng, không `isLineEllipsized`, `getLineRight(0)` không vượt bề rộng node; dòng mẹo: không dòng nào bị cắt ba chấm |
| Giao diện bảng tẩy | Screenshot test, khung `en-w411dp-h891dp-xxhdpi` | `EditorScreenScreenshotTest.toolEraser_light`, `toolEraser_dark`: `captureRoboImage("src/test/screenshots/EditorScreen_tool-eraser_light.png")` và `captureRoboImage("src/test/screenshots/EditorScreen_tool-eraser_dark.png")`; dải 28 dp thanh trạng thái; `tool = ERASER`, `sheet = ERASER`, mặc định |
| Giao diện bảng màu | Screenshot test, khung `en-w411dp-h891dp-xxhdpi` | `colorPicker_light`, `colorPicker_dark`: `captureRoboImage("src/test/screenshots/EditorScreen_color-picker_light.png")` và `captureRoboImage("src/test/screenshots/EditorScreen_color-picker_dark.png")`; `sheet = COLOR`, `argb = 0xFF3E9BF5` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | Đã có `EditorScreen_tool-brush_small.png` của T-022: bảng "Brush" (508 dp) là bảng cao nhất; bảng "Color" (328) và "Eraser" (296) thấp hơn và vừa khung đó, kiểm bằng `lowWindow_colorAndEraserSheetsFit` ở khung còn thấp hơn (304 dp). Không thêm ảnh |
| Màn gập mở ra | Không có test | Thiết kế chỉ có ảnh `_unfolded` cho trạng thái `drawing`, thuộc T-041 |
| Đúng thiết kế | Screenshot test cùng tên với từng ảnh thiết kế, `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế | Bốn ảnh ở hai dòng trên. Chỗ biết trước sẽ lệch (khi chạy thử: `tool-eraser` 4,8% sáng, 8,1% tối; `color-picker` 6,0% sáng, 10,0% tối), ghi vào mô tả PR: ảnh thiết kế có dải quảng cáo và hình trên canvas, test dùng `readyState` như `drawingNoAd`; ô cỡ cột phải hiện "24" khi là tẩy, thiết kế vẽ "8" (T-022, câu hỏi 1); ô màu cột phải của `color-picker` là `#3E9BF5`, thiết kế `#2F6FE0` (câu hỏi 3); hàng công tắc 48 thay 42; hai hàng ô màu 48 thay 36 (bảng thấp hơn đường đáy thiết kế 12 dp); góc trên của bảng trên ảnh thiết kế bo tròn nhưng `context/` không có số (plan T-022, câu hỏi 4d) |
| Ảnh thiết kế của ticket khác (T-018): `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark` | Screenshot test | Đã có, plan không đổi |
| Ảnh thiết kế của ticket khác (T-022): `EditorScreen_tool-brush_light`, `EditorScreen_tool-brush_dark` | Screenshot test | T-022 vẽ, plan không đổi |
| Ảnh thiết kế của ticket khác (T-023): `EditorScreen_brush-locked_light`, `EditorScreen_brush-locked_dark` | Screenshot test | T-023 vẽ |
| Ảnh thiết kế của ticket khác (T-024): `EditorScreen_tool-fill_light`, `EditorScreen_tool-fill_dark` | Screenshot test | T-024 vẽ |
| Ảnh thiết kế của ticket khác (T-025): `EditorScreen_tool-select_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tool-text_dark` | Screenshot test | T-025 vẽ |
| Ảnh thiết kế của ticket khác (T-026): `EditorScreen_more-menu_light`, `EditorScreen_more-menu_dark`, `EditorScreen_ruler_light`, `EditorScreen_ruler_dark`, `EditorScreen_symmetry_light`, `EditorScreen_symmetry_dark` | Screenshot test | T-026 vẽ. Khung menu và dòng "Eyedropper" của ticket này kiểm bằng test số liệu menu ở trên |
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
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `texts_matchDesignTable`: "Eraser", "Size", "24 px", "Softness", "0%", "Erase on all layers", "Off erases only the selected layer.", "Color", "Opacity", "Tip: use the eyedropper in the More menu to pick a color from the canvas.", "Eyedropper", "Pick a color from the canvas" (bảng chữ `tool-eraser`, `color-picker`, `more-menu` của `design/README.md`); 12 màu của `EditorPalette` đúng thứ tự thiết kế |
| Bản tiếng Việt không ngược nghĩa | Compose UI test, `vi-w411dp-h891dp-xxhdpi` | `vi_sliderWordsKeepTheirDirection`: "Softness" là "Độ mềm" (100% là mép mềm nhất) và không chứa "cứng"; "Tẩy", "Màu"; dòng mẹo chứa đúng tên nút "thêm" ("Công cụ khác") và tên dòng ("Hút màu") |
| Bảng, menu mở được trên máy ảo | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-022-bang-co.txt`) | Nối vào cuối tệp của T-022, sau bước bảng "Eraser" (`back`, `wait id=editor_canvas 10`, `expect_no id=editor_sheet`), trên cùng dự án, một dòng chú thích `#` mở đầu; không có lối vào thứ hai qua onboarding. `timeout:` của tệp nâng từ 180 lên 220 cho 21 bước mới (mỗi lần chờ tối đa 10 giây, thường dưới 2 giây). Ngân sách: sáu tệp kịch bản, tổng 5 × (180 + 80) + (220 + 80) = 1600 giây, đúng `DEVICE_SCENARIOS_BUDGET` 1600 mà T-022 đặt; T-060 không sửa ba file ngân sách. Một tệp riêng như bản trước của plan làm tổng 1820, vượt trần 1680 của ADR-0032/L1 (`timeout-minutes: 50` của `device-session.yml`). Các bước nối thêm: `tap id=editor_color`; `wait id=editor_sheet 10`; `count idp=editor_swatch_ 12`; `expect id=editor_slider_opacity`; `expect text=` dòng mẹo; `tap desc="Color 3"`; `shot color`; `tap id=editor_sheet_close`; `expect_no id=editor_sheet`; `tap id=editor_more`; `wait id=editor_more_menu 10`; `expect text="Eyedropper"`; `shot more`; `tap id=editor_eyedropper`; `expect_no id=editor_more_menu`; `tap id=editor_canvas`; `expect_no id=editor_sheet`; `shot picked`. Thẻ ô màu dựng trong code, nên chạm qua mô tả "Color 3". Bảng "Eraser" ở cùng tệp đã sửa (mục 3.5). `python3 scripts/device-scenario.py check app/src/deviceScenarios/*.txt` qua khi chạy thử (lượt 3, mục 4.1) |
| KB-2, tiêu chí 8, 10 bằng mắt trên máy | Kiểm tra thủ công (máy thật: FPS, khung hình) | Bản staging, dự án 1080p có 2 layer (khi T-027 có; trước đó 1 layer): tẩy cỡ 100 độ mềm 100 theo kịp ngón, mép mềm lúc kéo giống sau khi nhấc; bật "Erase on all layers" rồi tẩy: cả hai layer mất nét, một lần hoàn tác trả cả hai; hút màu trên nét và trên nền: ô cột phải đổi đúng màu thấy |
| Tẩy mềm đang kéo trên Android 8 (API 26, 27) | Kiểm tra thủ công (máy thật: khác, canvas tăng tốc phần cứng của Android 8.0 và 8.1 có thể bỏ `MaskFilter` khi vẽ path; Robolectric vẽ trên `Bitmap`) | Máy hay emulator API 26 hoặc 27, bản staging: tẩy cỡ 60 độ mềm 100 trên nét dày; lúc kéo mép phải mềm như sau khi nhấc ngón. Lệch thì ghi phản hồi, xử lý chung với câu hỏi 7 của plan T-022 |
| Ảnh chuẩn mới đúng ý | Kiểm tra thủ công (người: xem ảnh chuẩn và ảnh so sánh) | Mở 4 ảnh mới và 4 ảnh `_compare.png` trong `design/review/`: bảng đúng chỗ, đúng chữ, ô màu đúng thứ tự, ô đang chọn có vòng |

Đường tới `commitStep` và `commitEraseAll`: chỉ `EditorViewModel.commitStroke` (từ `onStroke`, gồm nét chờ sau hoàn tác), `StrokeStep.redo` và `EraseAllStep.redo`; mỗi đường có test ở trên (`eraseAllLayers_oneStepOverBothLayers_savesBoth`, `eraseAll_clearsEveryVisibleLayer_oneStep`). Đường tới màu của nét: chỉ `Ready.strokeSpec()`; màu vào `brush.argb` chỉ qua `onColorClick`, `onColorPick` và `savedBrush()`, mỗi đường một test. Đường tới chế độ hút: bật chỉ qua `onEyedropperClick`; tắt qua `onColorPick` (có màu), `onEyedropperCancel` (nút "thêm", Back), `onToolClick`, `onSheetOpen`; mỗi đường có test ở trên.

Ghi ảnh chuẩn: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có 4 ảnh mới; ảnh có sẵn nào đổi thì `git checkout -- <ảnh>` và xem mục 7. Rồi `scripts/design-compare.sh editor`.

**Ngoại lệ viết test trước:** chuỗi và biểu tượng (tài nguyên); phần sửa và phần nối thêm của tệp kịch bản `T-022-bang-co.txt` (chạy ở `device-session` cuối phiên, không "thất bại trước" được); ảnh `_compare.png` và `summary.md` do `design-compare.sh` sinh; bốn ảnh chuẩn (ghi sau khi có giao diện). Phần nối `EditorRoute` với ViewModel được `EditorRouteTest` kiểm nên không là ngoại lệ. Hàm phụ trong file test (`readyState` của `Fakes.kt`, `centerOf` của `EditorRouteTest`, `show()` của `EditorCanvasGestureTest`) vào commit test của bước 3.

### 4.1. Chạy thử

- **Đã chạy thử:** toàn bộ plan, không phải test tạm: code main ở mục 3.1, 39 test mới, 2 test viết lại, 4 ảnh chuẩn, kịch bản emulator, ảnh so sánh. Ngày 2026-12-08, trên máy dev macOS, hai lượt. Lượt 1: worktree từ `origin/main` a2abd95 cộng diff chạy thử đầu của T-022 (khung rỗng và các đối chứng ở dưới chạy ở lượt này). Lượt 2 (bản cuối): worktree từ 481c9ee (`origin/trial/T-022-co-tay`, T-022 sau vòng sửa theo rà soát) cộng phần T-060 áp bằng `git apply --3way`; kết quả lượt này được commit thành nhánh tham chiếu `origin/trial/T-060-bang-eraser` (phiên đọc bằng `git show origin/trial/T-060-bang-eraser:<tệp>`, phần của T-060 là `git diff 481c9ee origin/trial/T-060-bang-eraser`). Khi áp lên 481c9ee: một xung đột ở `EditorCanvasGestureTest.kt` (T-022 đã thêm `stylusPressure_kept_fingerPressureIsOne` ở đúng chỗ T-060 chèn test), gộp tay giữ cả hai, khối test của T-060 dời xuống sau test đó; và một lỗi biên dịch `EditorSheets.kt` "Unresolved reference 'contentDescription'" (vòng sửa của T-022 bỏ `contentDescription` khỏi `EditorSlider` cùng import; `Swatch` của T-060 vẫn dùng): thêm lại import.
- **Lệnh:** `source ~/.local/share/draw-animation/env.sh` rồi `scripts/check.sh`; trước đó `./gradlew :feature:editor:ktlintFormat`, `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, `scripts/design-compare.sh editor`, `python3 scripts/device-scenario.py check` (lượt 2: trên tệp riêng `T-060-mau-hut-mau.txt` của bản trước và `T-022-bang-co.txt`; lượt 3: `app/src/deviceScenarios/*.txt`, sau khi gộp các bước vào `T-022-bang-co.txt`).
- **Kết quả (lượt 2, trên 481c9ee):** `== Cổng chất lượng: QUA`, "Test JVM: 3720 test, 0 lỗi. Ảnh screenshot: 189" (3681 test ở 481c9ee cộng 39 test mới; `feature/editor`: 279 test, 0 lỗi, tức 240 của 481c9ee cộng 39), `BUILD SUCCESSFUL`. `git status --short -- '*/src/test/screenshots/*'` chỉ có 4 ảnh mới; mười ảnh có sẵn (bảy của T-018 tới T-021, ba `tool-brush` ở 481c9ee) không đổi. Lượt 1 cũng qua (3716 test, 0 lỗi, với 38 test mới; test thứ 39 `back_closesMoreMenuFirst` thêm ở lượt 2). `device-scenario.py check` qua cả hai tệp. Ảnh `EditorScreen_tool-eraser_light.png` và `EditorScreen_color-picker_dark.png` đã mở xem cạnh ảnh thiết kế: bảng, thanh trượt, công tắc có dòng phụ, 12 ô (7 rồi 5), vòng ở ô `#3E9BF5`, dòng mẹo hai dòng đúng chỗ và đúng chữ; khác thiết kế ở những điểm của câu hỏi 3, 6 và dải quảng cáo. `design-compare.sh`: `tool-eraser` 4,8% (sáng), 8,1% (tối); `color-picker` 6,0% (sáng), 10,0% (tối).
- **Sửa trong lúc chạy thử (đã đưa vào plan):** (1) Độ mềm 100% với bán kính 0,5 × cỡ để tâm nét tẩy 100 còn alpha 18 (`softErase_undoRestoresExactly` đỏ "erased expected 0 but was 18"): đổi thành 0,25 × cỡ như cọ "Soft", tâm tẩy sạch; điểm đo mép chuyển sang (100, 114). (2) Khung 640 × 360 nằm ngang: 12 ô màu một hàng nên bảng "Color" vừa 304 dp dưới thanh tiêu đề, không cuộn (test cuộn đầu tiên đỏ ở đối chứng "trước khi cuộn thanh Opacity chưa thấy trọn"); test thấp đổi thành `lowWindow_colorAndEraserSheetsFit`. (3) Kho giả ghi byte giả cho ô (`packEdited` trả `ByteArray(1)`), không giải mã PNG được: test tự lưu so tập `LayerId` của lần ghi, không đọc điểm ảnh của byte ghi.
- **Khung rỗng (test viết trước đỏ đúng lý do), lượt 1:** dựng khung rỗng như đầu mục 4 trên chính cây đã qua `check.sh` (`Brushes.kt`, `EditorCanvas.kt`, `EditorWorkspace.kt` trả về bản T-022, thêm tham số mới không dùng; `commitEraseAll` trả `null`; `colorAt` trả `null`; nhánh `eraseAll` của `draw` bỏ; `strokeSpec()`, `commitStroke`, `onToolAgain` như T-022; tám hàm mới của ViewModel rỗng; `EditorSheetHost` không vẽ `ERASER`, `COLOR`), chạy `./gradlew :feature:editor:testDebugUnitTest --rerun`: 275 test, 32 đỏ. Đỏ 30 trong 38 test mới, mỗi test ở câu khẳng định của tiêu chí: `EraseAllTest` 6 (`softness_softensEdge` "soft edge: 255"; `softness_reachesFartherAndAddsToBounds` 12 thay cho 18; `eraseAll_clearsEveryVisibleLayer_oneStep`, `eraseAll_nothingToErase_null`, `colorAt_seesBackgroundAndVisibleLayers` "Required value was null"; `liveEraseAll_showsBackground` `2f6fe0` thay cho trắng), `EditorEraserColorTest` 6 (bảng không mở, cỡ tẩy 24 thay cho 40, màu `null`, hút ra `30a46c` thay cho `e5484d`, layer dưới không bị tẩy, `sheet` không giữ), `EditorEraserColorSheetsTest` 12 (không có node `editor_slider_softness`, `editor_more_menu`, chữ "Eraser", "Color"; ô cột phải `2f6fe0` thay cho `e5484d`; `sheets == []`), `EditorRouteTest` 5 ("the sheet opened", không có `editor_swatch_2`, `editor_eyedropper`), `EditorCanvasGestureTest.eyedropper_fingerPicksWhereItLeaves_noStroke` ("nothing drawn under the finger": khung rỗng vẽ nét). Cộng hai câu viết lại: `EditorScreenTest.notBuiltControls_callComingSoon` ("calls after editor_more expected 6 but was 7"), `EditorToolsTest.toolAgain_opensBrushSheet_otherToolsComingSoon` (`ERASER` thay cho `null`). Qua trên khung rỗng, đúng dự kiến: `EditorEraserColorSheetsTest.texts_matchDesignTable`, `vi_sliderWordsKeepTheirDirection` (tài nguyên, ngoại lệ viết test trước), bốn test ảnh (ghi sau), `EraseAllTest.eraseOne_control_bottomKept` (đối chứng, giữ hành vi của T-022), `EraseAllTest.softErase_undoRestoresExactly` (khung rỗng bỏ qua độ mềm nên tẩy cứng, hoàn tác vẫn đúng). Đối chứng của test cuối, chạy trên code thật với `reachPx()` đổi tạm để bỏ qua độ mềm của tẩy (`val profile = if (erase) EraserProfile else profile()`): đỏ "pixels changed outside the bounds Rect(8, 148 - 192, 252) expected 0 but was 13594"; `softness_reachesFartherAndAddsToBounds` cùng lần đỏ (12 thay cho 18). Sau mỗi lần đổi tạm, cây làm việc được trả về và so lại bằng `git diff --binary` với bản đã qua `check.sh`: trùng.
- **Lượt 3, chồng lên T-061 (2026-12-09):** nhánh tham khảo `origin/trial/T-060-tren-T-061` (ce8df3d gộp T-022 và T-060 lên code thử đầu của T-061; 44276b3 thêm test `eraseAll_noMemoryForPatch_clearsHistory`; 7fd3a1e gộp bản T-061 mới nhất `origin/trial/T-061-thieu-bo-nho` 3dd1187, không xung đột, giữ cả hai hành vi; 660dbc7, đầu nhánh, gộp các bước kịch bản của T-060 vào `T-022-bang-co.txt` với `timeout: 220`, xóa `T-060-mau-hut-mau.txt`, nâng ngân sách kịch bản lên 1600 như mục 3.2 của plan T-022). Ở 660dbc7: `check.sh` qua, "Test JVM: 3741 test, 0 lỗi. Ảnh screenshot: 189" (`feature/editor` 300 test, 0 lỗi); `scripts/tests/run.sh` qua (1627 test); `python3 scripts/device-scenario.py check app/src/deviceScenarios/*.txt` qua. Test mới: `EditorEraserColorTest` 7 test, 0 lỗi. Đối chứng: `perl -pi -e 's/\Qis EraseAllStep -> steps.any { it.before.lost }\E/is EraseAllStep -> false/' EditorViewModel.kt`, `git diff --stat` một dòng, chạy lại `--tests '*EditorEraserColorTest'`: đỏ đúng test mới "no step before it can be undone", rồi `git checkout --` tệp. Bản plan T-061 có thể đổi sau vòng sửa theo rà soát; phiên áp theo ý của mục 6.
- **Đối chứng thêm ở lượt 2 (theo rà soát độc lập):** (1) `softErase_undoRestoresExactly` nay có câu mép mềm (100, 256) alpha 1 tới 254: với `profile()` của tẩy đổi tạm để bỏ qua độ mềm (như khung rỗng), test đỏ "soft edge: 255", nên test này không còn qua trên khung rỗng (31 trong 39 test mới đỏ trên khung rỗng, tính cả test dưới). (2) `EditorRouteTest.back_closesMoreMenuFirst`: với `BackHandler` của bảng đổi tạm thành chỉ bật khi `sheet?.atBottom` (bỏ nhánh Back của menu), test đỏ "the menu closed". Sau hai lần đổi tạm, tệp được chép lại từ bản lưu và `git diff --stat` của hai tệp đó về rỗng, rồi chạy `check.sh` ở trên.
- **Chưa kiểm được:** tẩy mềm đang kéo trên canvas tăng tốc phần cứng của API 26, 27; "Erase on all layers" với nhiều layer trên máy thật (trước T-027 dự án chỉ có 1 layer, test dùng dự án 2 layer trong bộ nhớ); điểm ảnh mép mềm trên CI Linux (mục 3.4). Phương án dự phòng ở mục 3.4 chưa thử.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Đã xét: điểm 7 không chạm (chỉ `:feature:editor` và tệp kịch bản `app/src/deviceScenarios/T-022-bang-co.txt` của T-022; không sửa ba file ngân sách kịch bản; không sửa `:core:*`, build hay CI; 12 màu tranh đặt trong module editor, không vào `tokens.json`); điểm 9 không chạm (không khóa DataStore nào, không đổi `project.json`); điểm 1 tới 6, 8 không chạm (mục 3.3).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module nhưng nhiều phần của nó: 1 file Kotlin mới và 10 file Kotlin sửa ở main, 2 tệp chuỗi, 1 biểu tượng, 3 file test mới, 6 file test sửa, 4 ảnh chuẩn; giao diện công khai `EditorUiState.Ready`, `BrushSettings`, `EraserSettings`, `EditorSheet`, `BrushSpec`, `FrameContent`, `EditorSheetActions`, `EditorViewModel` đều thêm thành phần |
| B. Độ rõ của yêu cầu | 2 | Spec `confirmed`, có thiết kế, ticket rõ phạm vi. Còn điều ảnh hưởng cách làm mà spec không nói: ô cỡ và ô độ mờ mở bảng nào (câu hỏi 2), thiết kế `color-picker` tự lệch về màu ô cột phải (câu hỏi 3), "mọi layer" có gồm layer ẩn không (câu hỏi 4), độ mềm 100% là bao nhiêu (câu hỏi 5) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test tự động; tẩy mềm trên API 26, 27, độ mượt trên máy thật và tẩy nhiều layer với layer thật (sau T-027) cần máy; ảnh chuẩn cần người xem |
| D. Ảnh hưởng chéo | 2 | Không sửa ngoài module, nhưng sửa `EditorViewModel.kt`, `EditorScreen.kt`, `EditorWorkspace.kt`, `EditorCanvas.kt`, `EditorSheets.kt`, `FrameContent.kt`, `Fakes.kt` và hai test của T-022 mà T-022, T-061 cùng phiên sửa trước, và T-023 tới T-027 sẽ sửa |
| E. Độ mới của kỹ thuật | 1 | Biến thể của mẫu T-022 vừa làm: bảng đáy, thanh trượt, công tắc, mép mờ `BlurMaskFilter`, tẩy `CLEAR` trong lớp riêng, bước hoàn tác. Mới ở mức nhỏ: bước hoàn tác gộp nhiều bước con, đọc màu một điểm qua ảnh 1 × 1, lớp phủ chặn chạm cho menu; đều đã chạy thử qua `check.sh` |
| **Tổng** | 8 | **Mức: Trung bình** |

Ticket chấm sơ bộ `low`, cỡ M. Plan ra Trung bình vì A, B, D đều 2: chủ feature duyệt, dev còn lại được quyền yêu cầu duyệt chéo (`risk-scoring.md`, mục 3). E chấm 1 chứ không 2 vì mọi kỹ thuật chính (bảng đáy trong cây giao diện, thanh trượt tự vẽ, `BlurMaskFilter`, tẩy `CLEAR` trong lớp riêng, bước hoàn tác của nét) đã có trong dự án từ T-022, chạy trước trong cùng phiên; nếu T-022 dừng thì T-060 không chạy (phụ thuộc), nên không có trường hợp T-060 làm các kỹ thuật đó lần đầu. C và E sát ngưỡng: chấm 2 cho một trong hai thì tổng 9, mức Cao (câu hỏi 7).

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không sửa file nào ngoài `:feature:editor`, trừ tệp kịch bản `app/src/deviceScenarios/T-022-bang-co.txt` của T-022 (sửa phần bảng "Eraser", nối các bước bảng "Color" và hút màu, `timeout: 220`). Không tạo tệp kịch bản riêng: sáu tệp dùng đúng 1600 giây của `DEVICE_SCENARIOS_BUDGET` mà T-022 nâng; T-022 không chạy hay bị dừng thì T-060 cũng không chạy (phụ thuộc), nên không có trường hợp T-060 chạy với ngân sách cũ 1300. Dùng mà không sửa: `Spacing`, `AppTheme`, `FrameComposer` của `:core:project`.
- **T-022 (chạy trước trong cùng phiên; plan T-060 viết trên code chạy thử của nó).** Mọi file "Sửa" của mục 3.2 đều do T-022 tạo hay sửa trước (ở 481c9ee), kể cả các file test, `strings.xml` và `T-022-bang-co.txt`. Điểm nối dùng đúng như mục 6 của plan T-022: `EditorSheet` thêm giá trị; `EditorSheetHost` thêm nhánh; `SheetFrame`, `EditorSlider`, `SwitchRow` dùng lại (`SwitchRow` thêm dòng phụ); `EditorSheetActions` thêm callback có mặc định; `EraserSettings`, `BrushSettings.argb`; `BrushSpec.profile()` của tẩy; `onToolAgain(ERASER)`; cột phải và nút "thêm"; `drawErasing`. Hai chỗ T-060 thêm mà mục 6 của T-022 chưa kể: (1) chế độ một ngón lấy màu ở canvas: làm ở `EditorCanvas` (`drawEnabled` và `onStrokeEnd`), không sửa `CanvasGestures.kt` (`detectCanvasGestures` của T-022 giữ nguyên; hai ngón vẫn hủy nét nên không hút); (2) đọc màu đã gộp tại một điểm: `FrameContent.colorAt` (nền và layer đang hiện). Nếu T-022 khi chạy thật đổi khác bản chạy thử ở những chỗ này (tên hàm, chữ ký, test của T-022 mà mục 3.5 viết lại), phiên áp theo ý của mục 3.1, không áp `diff` máy móc; câu khẳng định mới của mục 3.5 giữ nguyên ý.
- **T-061 (chạy trước T-022 trong cùng phiên).** T-061 sửa `CellPatch.kt` (`lost`), `StrokeStep.kt`, `FrameContent.kt` (tham số cuối `copyArea`, `LayerCell.stored`), `DefaultEditorRepository.kt` và `EditorViewModel.kt` (lưu khi chép hay nén ô lỗi; `commitStroke` xóa lịch sử khi bước có `before.lost`). Đã chạy thử chồng code thử của T-022 và T-060 lên code thử của T-061 (nhánh tham khảo `trial/T-060-tren-T-061`, 2026-12-09; đầu nhánh 660dbc7 trên T-061 3dd1187, mục 4.1 lượt 3): `check.sh` qua, 3741 test, 0 lỗi, 189 ảnh. T-060 không sửa `CellPatch.kt`, `StrokeStep.kt` hay `DefaultEditorRepository.kt` (constructor của kho do T-022 chỉnh, mục 6 của plan T-022). Điểm phải giữ:
  - `commitStroke`: sau khi chọn `commitEraseAll` hay `commitStep`, nếu bất kỳ bước con nào có `before.lost` thì `history.clear()` và log warn như T-061, không `history.push` bước đó. Cách đã chạy thử: hàm private cuối `EditorViewModel.kt` `EditorStep.patchLost()` (`StrokeStep -> before.lost`, `EraseAllStep -> steps.any { it.before.lost }`, `else -> false`; `EditorStep` không sealed). Không có nhánh này thì hoàn tác một bước cũ hơn đặt lại điểm ảnh lên nét tẩy, đúng điều T-061 tránh.
  - Thêm 1 test cho nhánh trên (tính vào số test mới của mục 4): `EditorEraserColorTest.eraseAll_noMemoryForPatch_clearsHistory`: đối chứng tẩy mọi layer với `sampleFrameContent()` thường thì `canUndo == true`; rồi `repository.areaCopyFails = true` (tắt lại trong `finally`), tẩy mọi layer: `canUndo == false` và log có "Undo: history cleared (no memory)" (như mục 4). Đối chứng trên code: đổi `patchLost()` nhánh `EraseAllStep` thành `false` thì test đỏ.
  - `commitEraseAll` gọi `commitStep` có sẵn cho từng layer và chỉ gom các bước khác `null`; giữ chữ ký `commitStep` của T-061.
  - `FrameContent.kt`: T-060 chỉ thêm import `RectF` và phần vẽ, không thêm tham số constructor; `copyArea` vẫn là tham số cuối, `colorAt` không chạm `copyArea`.
  - Ở `EditorViewModel.kt`, T-060 chỉ sửa `open()` (một tham số), `commitStroke`, `onToolClick`, `onToolAgain`, thêm hàm sau các hàm của T-022 và khóa trong `companion`; không chạm phần lưu mà T-061 sửa (`saveRound`, `showFrame`, `updateSaveStatus`, `unpackedFrames`, `CellPatch.restore`). Các vòng sửa sau của T-061 (tới 3dd1187) chỉ đổi những hàm vừa kể; lần gộp 3dd1187 vào nhánh chồng không có xung đột.
- Task khác có thể xung đột:
  - T-026 (menu "thêm", phụ thuộc T-060): thêm 5 dòng vào `MoreMenu` (dùng `MenuRow`; dòng có công tắc thì thêm tham số), ảnh chuẩn `more-menu`. Menu cao 364 dp thì `Row` của thanh công cụ vẫn cao bằng thanh (392 ở 411 × 891); ở khung thấp, thanh cuộn được còn menu không: T-026 quyết cuộn menu. Lớp phủ `editor_more_scrim` chỉ phủ vùng làm việc; T-026 xem lại nếu cần chặn cả dòng thời gian.
  - T-023 (gói cọ nâng cao): không chạm phần của T-060.
  - T-024 (tô màu): đọc màu và độ đậm từ `Ready.brush` (`argb ?: mực`); hút màu không đổi công cụ nên dùng được cho tô.
  - T-025 (hình, chữ): cùng đọc `brush.argb`.
  - T-027 (layer): `colorAt` và "Erase on all layers" đã lọc theo `visible`; bảng "Layers" mở từ ô layer của cột phải (hiện "Coming soon").
  - T-029 (onion skin): `colorAt` không được hút màu của onion skin (vẽ onion ngoài `compose` của `colorAt`); lớp onion nằm ngoài lớp riêng của nét tẩy đang kéo, cả khi tẩy mọi layer.
- Đề xuất thứ tự chạy: sau T-061 và T-022 trong cùng phiên; trước T-026. Không chạy cùng phiên với T-023 tới T-027 trước ticket này, vì cùng sửa `EditorViewModel.kt`, `EditorWorkspace.kt`, `EditorSheets.kt`, `Fakes.kt`.

## 7. Điều kiện dừng riêng

- Một trong mười ảnh chuẩn có sẵn của `feature/editor` (bảy của T-018 tới T-021, ba `tool-brush` của T-022) lệch thì dừng, không ghi lại: bố cục màn vẽ khi không có bảng, thanh công cụ, cột phải chưa chọn màu và bảng "Brush" không được đổi vì ticket này.
- Phải sửa `StrokeRasterizer.kt` hay `CanvasGestures.kt` để tẩy mềm hay hút màu đạt thì dừng, trừ phương án dự phòng ở mục 3.4: plan dựa vào điểm nối của T-022 để không đổi cách vẽ nét cọ.
- Phải sửa một module `:core:*` (thêm 12 màu vào `:core:designsystem`, đổi `FrameComposer`) để một tiêu chí đạt thì dừng: điểm chặn 7 mà plan chưa nêu.
- Phải thêm đường thứ hai ghi vào ô ngoài `commitStep` và các bước của lịch sử, hay đổi hành vi tự lưu, thì dừng.
- Phải thêm dòng nào khác "Eyedropper" vào menu "thêm" để một test qua thì dừng: đó là T-026.
- T-022 khi chạy thật không có một điểm nối mà mục 3.1 dựa vào (`EditorSheetHost`, `SheetFrame`, `EditorSlider`, `SwitchRow`, `drawErasing`, `BrushSpec.profile()`, `EditorSheetActions`) thì dừng.
- **Không phải điều kiện dừng: T-061 không có trên nhánh chính** (bị dừng hay đã hoàn tác; T-060 chỉ phụ thuộc T-022). Khi đó bỏ nhánh `patchLost()` của mục 6: `commitStroke` chỉ `history.push` bước (của `commitStep` hay `commitEraseAll`) như bản chạy thử trên 481c9ee (`origin/trial/T-060-bang-eraser`), không thêm hàm `EditorStep.patchLost()`; bỏ test `EditorEraserColorTest.eraseAll_noMemoryForPatch_clearsHistory` (nó cần `areaCopyFails`, `CellPatch.lost` của T-061), số test mới của mục 4 bớt 1. Ghi vào nhật ký (mục 10, dòng "Lệch so với plan") kèm lý do "T-061 không có trên nhánh chính, làm theo mục 7". Mọi phần khác của plan giữ nguyên.

## 8. Câu hỏi cho người duyệt

**Cần người quyết:**

1. **Lối vào hút màu khi menu "thêm" đầy đủ là T-026.** Ticket đã quyết: T-060 dựng menu với riêng dòng "Eyedropper" theo số liệu `more-menu`, T-026 thêm các dòng khác (ticket T-026 đã ghi phụ thuộc T-060). Đề xuất của AI: giữ như ticket. Menu mở cạnh thanh công cụ (64, 228 trên thiết kế), nút "thêm" hiện dạng được chọn khi menu mở hay đang hút (thiết kế `more-menu` vẽ nút này nền `primary`); chạm ra ngoài trên vùng làm việc, chạm lại "thêm" hay Back thì đóng; chạm canvas khi menu mở chỉ đóng menu, không vẽ. Ghi lại từ lần rà soát độc lập plan T-022 phiên bản 1: phần menu không trái thiết kế hay ticket T-026.
2. **Ô cỡ và ô độ mờ ở cột phải mở bảng nào?** Thiết kế không có bảng riêng cho hai ô này. Đề xuất của AI: ô cỡ mở bảng của công cụ đang chọn ("Eraser" khi là tẩy, "Brush" khi khác, kể cả khi công cụ là tô, hình...); ô độ mờ mở bảng "Color" (có thanh "Opacity", cùng giá trị với "Opacity" của bảng "Brush"). Phương án khác: cả hai mở "Brush"; ô độ mờ mở "Brush" khi là cọ.
3. **Thiết kế `color-picker` tự lệch: ô đang chọn trong bảng là `#3E9BF5`, ô màu ở cột phải là `#2F6FE0` (không có trong 12 ô).** Mực mặc định của T-019 cũng là `#2F6FE0`, và ô cột phải các trạng thái khác của thiết kế là `secondary` (`#2F6FE0` sáng, `#6EA8FF` tối). Đề xuất của AI: giữ mực mặc định `#2F6FE0` và ô cột phải `secondary` tới khi người dùng chọn màu (không ô nào có viền chọn lúc đó); khi đã chọn, ô cột phải hiện màu chọn; ảnh chuẩn `color-picker` dùng màu chọn `#3E9BF5`, nên ô cột phải trên ảnh là `#3E9BF5`, lệch ảnh thiết kế ở đúng ô đó. Phương án khác: đổi mực mặc định sang `#3E9BF5` (đổi ảnh chuẩn `drawing-strokes` và các test so mực của T-019 tới T-022; plan phải sửa lại), hay sửa thiết kế. 12 màu của bảng đặt trong module editor, không vào `tokens.json`, vì là màu của tranh; anh muốn chúng thành token thì đó là thay đổi ở `:core:designsystem` (điểm chặn 7). Kèm theo: trên dự án nền xanh, mực T-019 là trắng nhưng ô cột phải vẫn `secondary` khi chưa chọn màu (như T-018 tới T-022); sửa cho khớp thì đổi ảnh chuẩn, AI đề xuất để T-024 hay một ticket nhỏ.
4. **"Erase on all layers" có tẩy layer ẩn không?** Spec: "tẩy xóa nét ở mọi layer tại chỗ tẩy". Đề xuất của AI: chỉ layer đang hiện (người dùng không thấy thì không mất nét); layer ẩn có từ T-027. Phương án khác: mọi layer kể cả ẩn.
5. **Độ mềm 100% là bao nhiêu?** Thiết kế chỉ có "Softness 0%". Đề xuất của AI: bán kính mép mờ 0,25 × cỡ ở 100% (như cọ "Soft" của T-022), tâm nét vẫn tẩy sạch; đã thử 0,5 × cỡ: nét tẩy 100% không tẩy sạch tâm (còn alpha 18/255), nên bỏ. Anh muốn mềm hơn thì cho số; đổi số chỉ đổi một hằng.
6. **Bốn chỗ plan lệch số của thiết kế có chủ ý.** (a) Hàng "Erase on all layers" cao 48 thay 42 cho đủ vùng chạm (bảng "Eraser" 296 thay 290); (b) ô màu thấy 36 dp nhưng vùng chạm 48 × 48, nên hai hàng ô cao 96 thay 84 (bảng "Color" 328 thay 316), khoảng cách thấy giữa các ô giữ 12 dp; (c) ô cỡ cột phải hiện "24" khi là tẩy (thiết kế `tool-eraser` vẽ "8"; theo câu hỏi 1 của plan T-022); (d) góc trên của bảng như T-022 (câu hỏi 4d của plan T-022). Đề xuất của AI: giữ như plan, ghi vào mô tả PR.
7. **Mức rủi ro sát ngưỡng Cao.** Tổng 8 (Trung bình); C = 1 và E = 1 đều sát ngưỡng 2 (mục 5): chấm 2 cho một trong hai thì tổng 9, phải duyệt chéo. Đề xuất của AI: giữ điểm như mục 5 (lý do E = 1 ghi ở đó). Người duyệt có thể yêu cầu duyệt chéo dù mức là Trung bình (`risk-scoring.md`, mục 3).

**Lựa chọn của AI, để biết, không cần trả lời:**

- Màu, cỡ tẩy, độ mềm, "Erase on all layers" không lưu vào dự án hay DataStore (spec mục 6 không liệt kê): giữ khi xoay máy và khi hệ thống dừng app, về mặc định ở lần mở dự án sau. Chế độ hút không giữ khi xoay máy.
- Một màu cho cọ (và các công cụ sau dùng màu); một "Opacity" chung cho bảng "Brush" và "Color".
- Hút màu lấy màu thấy tại điểm nhấc ngón (nền và layer đang hiện, không gồm nét đang kéo), luôn đặc; nhấc ngoài canvas thì vẫn hút; hai ngón không hút. Không có chỉ báo nào khác nút "thêm" được chọn vì thiết kế không có.
- Một nét tẩy mọi layer là một bước hoàn tác; một nét tẩy không tính là nét vẽ đầu tiên.
- Log không ghi mã màu ("Color: chosen", "Color: picked"); kéo thanh trượt không log.
- Mô tả TalkBack của ô màu là "Color N" / "Màu N" (chuỗi mới, không có trên thiết kế); không đặt tên màu.
- Không thêm sự kiện phân tích, cờ hay khóa Remote Config.

Lấy ý từ plan T-022 phiên bản 1 (nhánh `origin/claude/plan-T-022-co-tay-chon-mau`): câu hỏi 1, 4, 5 cũ nay là câu 1, 2, 3; điểm rà soát độc lập của bản đó còn đúng cho phần này đã giữ: test tự lưu và nét đang kéo của "Erase on all layers", hoàn tác tẩy mềm đúng điểm ảnh (`softErase_undoRestoresExactly`), số liệu và cách đóng menu "thêm", `EraseAllStep` khi bước con trả `false`. Khác bản đó: bước nhiều layer tên `EraseAllStep` ở tệp riêng (bớt chồng với T-061 ở `StrokeStep.kt`); bán kính mềm 0,25 thay 0,5 (câu hỏi 5); bảng "Color" cao 328 vì vùng chạm.

Rà soát độc lập của phiên bản 1 (2026-12-08): 0 chặn, 4 nên sửa, 9 ghi chú. Đã sửa cả 4 điểm nên sửa: (1) mục 1 và 4.1 theo base 481c9ee (số test mới của `check.sh`, khối test dời trong `EditorCanvasGestureTest`, lỗi biên dịch `contentDescription` đã sửa), số test của T-022 ở mục 3.5 ghi rõ là số test script liệt kê trên tổng số của lớp; (2) nhánh tham chiếu `origin/trial/T-060-bang-eraser` ghi ở mục 1, 3.1, 4.1; (3) mục 3.2 thêm `StrokeRasterizer.kt` (dự phòng) và ghi `Brushes.kt` cũng là tệp của phương án dự phòng; (4) test mới `EditorRouteTest.back_closesMoreMenuFirst`, có đối chứng đỏ khi bỏ nhánh Back của menu. Ghi chú đã áp dụng: bỏ hai câu `markCalls == 1` có nhãn gây hiểu lầm, thay bằng câu kiểm số bước hoàn tác (lần hút không phải một bước; tẩy hai layer đúng một bước); `moreMenu_tapOutside_dismisses_noStroke` so đúng `dismissCalls == 3` (lần vuốt cũng là một lần chạm của lớp phủ); thêm câu `MORE.atBottom` sai và không có bảng đáy khi `sheet = MORE`; sửa câu sai ở mục 6 thành "mọi file Sửa đều do T-022 tạo hay sửa trước"; lớp phủ dùng `rememberUpdatedState(actions)`; `onColorPick` làm tròn bằng `floor`; `softErase_undoRestoresExactly` thêm câu mép mềm, nay đỏ trên khung rỗng; mục 5 thêm lý do E = 1 và câu hỏi 7 về duyệt chéo. Các ghi chú còn lại không đổi plan.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** không cần (rủi ro trung bình)
- **Ghi chú:** Duyệt cả đợt 20261208-02 ngày 2026-12-09, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261208-02: plan T-061, T-022, T-060 và danh sách RUN-20261208-02, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #84. Tôi vừa duyệt vừa duyệt chéo T-022 vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

### RUN-20261208-02, phiên bản plan 1

- **Kết quả:** đã merge (PR #89, commit merge 5f6dae0, 2026-12-09 10:17 UTC)
- **Nhánh, PR:** `claude/T-060-bang-eraser-color`, PR #89; commit test 3b0815c (test, khung rỗng, chuỗi, biểu tượng), commit code 1712c63 (code, bốn ảnh chuẩn, ảnh so sánh thiết kế)
- **Đã làm:** đủ mục 3.1 trên đúng 33 file của mục 3.2: bảng "Eraser" (cỡ, độ mềm, "Erase on all layers" có dòng phụ), bảng "Color" (12 màu của tranh, độ đậm), menu "thêm" chỉ có "Eyedropper", hút màu (`FrameContent.colorAt` qua `FrameComposer`), `EraseAllStep` và `commitEraseAll` (mỗi layer đang hiện qua `commitStep` có sẵn), kịch bản `T-022-bang-co.txt` (sửa phần bảng Eraser, nối bước bảng Color và hút màu, `timeout: 220`; ngân sách 5 × (180 + 80) + (220 + 80) = 1600). Nối T-061 theo lối có T-061 (mục 6): `EditorStep.patchLost()`, `commitStroke` xóa lịch sử khi một bước con có `before.lost`. Nối T-022 đúng các điểm của mục 3.1 (`EditorSheetHost`, `SheetFrame`, `EditorSlider`, `SwitchRow`, `drawErasing`, `BrushSpec.profile()`, `EditorSheetActions`). `StrokeRasterizer.kt`, `CanvasGestures.kt` không chạm. Code chính, chuỗi, biểu tượng, kịch bản và test trùng nhánh chạy thử `trial/T-060-tren-T-061`, trừ câu viết chặt dưới đây. Phiên con làm bước 3 đến 5 trong worktree riêng.
- **Test viết trước:** 40 test mới (EraseAllTest 8, EditorEraserColorTest 7, EditorEraserColorSheetsTest 14, EditorCanvasGestureTest 1, EditorRouteTest 6, ảnh 4) và 2 câu viết lại theo mục 3.5. Trên khung rỗng `:feature:editor` 303 test, 35 đỏ ở câu khẳng định (33 test mới và 2 câu viết lại). Qua ngay đúng như plan ghi: `texts_matchDesignTable`, `vi_sliderWordsKeepTheirDirection`, 4 test ảnh, `eraseOne_control_bottomKept`. 1 test viết chặt ở bước 3, trước commit test: `EditorEraserColorTest.eraseAll_noMemoryForPatch_clearsHistory` qua trên khung rỗng vì nét tẩy một layer đã đi nhánh thiếu bộ nhớ của T-061; thêm câu đối chứng log "Erase all: points=3 layers=1", test đỏ "control: the eraser went over all layers". Test JVM mọi module trên khung rỗng: chỉ `:feature:editor` đỏ (35). Đối chứng của plan sau commit code đỏ đúng: `patchLost()` nhánh `EraseAllStep` thành `false`; `reachPx()` bỏ độ mềm (13594 điểm ảnh ngoài hộp, 12 thay 18); `BackHandler` của bảng chỉ bật khi `atBottom`.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 6 ghi chú; không cần rà soát lại. Đột biến thêm của phiên rà soát: nhánh `EraseAllStep` của `patchLost()` thành `false` thì `eraseAll_noMemoryForPatch_clearsHistory` đỏ. Ghi chú để người xem: (1) câu viết chặt không nới; dự án test có layer dưới trống nên đột biến `any` thành `all` không bị bắt; (2) 12 màu viết hex trong module editor, đã duyệt (màu của tranh, mục 5 và câu hỏi 3); (3) công tắc "Erase on all layers" khi tắt là `Switch` mặc định Material 3 (rãnh có viền, núm 16 dp), thiết kế vẽ rãnh không viền, núm 24 dp màu `onSurfaceVariant`; (4) ảnh `color-picker`: công cụ cọ hiện dạng được chọn, thiết kế không tô công cụ nào; (5) lớp phủ khi menu "thêm" mở chỉ phủ vùng làm việc, chạm dòng thời gian vẫn đổi khung (mục 6, để T-026); (6) nét chờ một lần hoàn tác rồi mới vào `commitStroke` mà người dùng bật hút màu trong lúc chờ thì bị bỏ (rất hiếm, đúng plan). Ghi chú từ rà soát T-022 (`open()` đọc lại `sheet` không kiểm công cụ): phiên viết code và phiên rà soát cùng xét là vô hại, vì công cụ cũng giữ trong `SavedStateHandle` và `onToolClick` luôn đóng bảng.
- **Kết quả CI:** `scripts/check.sh` cục bộ qua trên 1712c63 (3744 test, 0 lỗi, 189 ảnh; `:feature:editor` 303 test). `scripts/device-scenario.py check app/src/deviceScenarios/*.txt` qua. `design-compare.sh editor`: tool-eraser 4,8% (sáng), 8,1% (tối); color-picker 6,0% (sáng), 10,0% (tối), trùng số của plan. `pr-check` xanh ở vòng đầu (lần chạy 48276472747). `main-guard` của commit merge: ghi ở Dòng thời gian của báo cáo phiên.
- **Lệch so với plan:** không có lệch mã L, không file ngoài mục 3.2, không test cũ nào bị xóa; hai câu viết lại đúng mục 3.5. Bước 4 (chi tiết test): câu viết chặt của `eraseAll_noMemoryForPatch_clearsHistory` (thêm vào phần đối chứng ở bước 3, không bớt câu nào của mục 4). Sau commit test, file test chỉ đổi ở bốn ảnh chuẩn mới. Khung rỗng nối sẵn `EditorRoute` vào các hàm rỗng của ViewModel (plan không nói; test vẫn đỏ đúng lý do). Phương án dự phòng 3.4 không cần (`BlurMaskFilter` qua trên máy phiên).
- **Việc còn lại:** kiểm tay trên máy thật theo mục 4 (tẩy mềm cỡ lớn, hút màu trên ảnh nền).
- **Cần người xem:** bốn ảnh chuẩn mới `EditorScreen_tool-eraser_light/dark.png`, `EditorScreen_color-picker_light/dark.png`; ảnh so sánh thiết kế; ghi chú 3 (công tắc khi tắt khác thiết kế) và 5 (lớp phủ menu).
