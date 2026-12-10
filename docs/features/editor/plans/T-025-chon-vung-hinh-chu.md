---
ticket: T-025
title: Chọn vùng, hình, chữ
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 10               # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 30.0M        # cỡ M theo ticket (trung vị 23.3M, 20 task của scripts/token-usage.py estimate), nâng lên mức L tạm 30.0M vì ba công cụ, ba bảng, 6 ảnh thiết kế; tách theo câu hỏi 1 thì mỗi phần khoảng 23.3M
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-025: CHỌN VÙNG, HÌNH, CHỮ

## 1. Tóm tắt

Ba công cụ còn "Coming soon" của thanh công cụ trái: chọn vùng (khoanh tự do, khung nét đứt có bốn tay nắm, thanh thao tác nổi dưới canvas với di chuyển, đổi cỡ, xoay, lật, chép, xóa), hình (một lần kéo vẽ "Line", "Rectangle", "Ellipse", "Arrow"; chạm lại mở bảng "Shape" với thanh "Stroke" và công tắc "Fill shape") và chữ (bảng "Text": ô nhập, ba phông, thanh "Size", năm ô màu, nút "Done"; chữ hiện trên canvas trong khung nét đứt và kéo đặt được chỗ). Mọi kết quả ghi thành điểm ảnh vào layer đang vẽ, mỗi thao tác một bước hoàn tác (`PatchStep` giữ ảnh trước và sau, như `CellPatch` của T-021). Kiểm bằng test thuần cho phép biến đổi vùng chọn và vẽ hình, test ViewModel, test bảng trên `EditorScreen`, 9 ảnh chuẩn (6 cùng tên thiết kế, 3 khung thấp), 2 test có sẵn viết lại theo ADR-0031 và một kịch bản emulator.

Plan viết trên nhánh chính 636667a (đã có T-023, T-024). Ticket ghi cỡ M nhưng phạm vi gần L: câu hỏi 1 đề xuất tách thành hai ticket. Rủi ro Cao vì tổng điểm 10 (mục 5): cần duyệt chéo. Chạy thử một phần (mục 4.1): vẽ chữ bằng phông tài nguyên và nhấc, xoay vùng theo `Path`, `Matrix` qua trên Robolectric `NATIVE`; phông "Marker" và ô nhập chữ chưa thử.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-5, tiêu chí 1 | Khi chọn công cụ chọn vùng và khoanh một vùng thì thanh thao tác nổi hiện cạnh vùng chọn với di chuyển, đổi cỡ, xoay, lật, chép, xóa; mỗi thao tác chỉ đổi phần trong vùng chọn | Kéo một ngón với công cụ chọn vùng vẽ đường khoanh tự do (biểu tượng `lasso_select` của T-018); nhấc ngón thì đường khép lại, điểm ảnh của layer đang vẽ nằm trong đường được nhấc lên thành "vùng nổi"; khung nét đứt `secondary` quanh khung bao, bốn tay nắm vuông ở góc (thiết kế `tool-select`). Thanh thao tác nằm dưới canvas, giữa, như thiết kế (câu hỏi 4). "Di chuyển" (mặc định), "Đổi cỡ", "Xoay" là ba chế độ kéo: kéo trong khung dời, đổi cỡ hay xoay vùng nổi quanh tâm; kéo tay nắm luôn đổi cỡ giữ tỉ lệ. "Lật" lật ngang tức thì, "Chép" thả bản hiện tại xuống layer rồi nhấc một bản chép lệch 16 px, "Xóa" bỏ vùng nổi (chỗ cũ đã trống). Chạm ngoài khung, đổi công cụ, đổi khung hay Back thì vùng nổi được thả xuống layer và vùng chọn hết. Chỉ đổi layer đang vẽ, chỉ điểm ảnh trong đường khoanh |
| KB-5, tiêu chí 2 | Khi chọn công cụ hình thì vẽ được hình cơ bản bằng một lần kéo | Kéo từ điểm A tới B: "Line" đoạn AB, "Rectangle" khung AB, "Ellipse" elip nội tiếp khung AB, "Arrow" đoạn AB có đầu mũi tên ở B (hai cánh 30°, dài 4 lần nét, ít nhất 12 px). Trong lúc kéo hình hiện tạm (như nét đang vẽ); nhấc ngón thì ghi vào layer, một bước hoàn tác. Màu là màu đang chọn (`Ready.fillColor()`, như tô), nét đặc, đầu tròn |
| KB-5, tiêu chí 3 | Khi chạm công cụ hình lần nữa thì bảng "Shape" mở với "Line", "Rectangle", "Ellipse", "Arrow", thanh "Stroke" và công tắc "Fill shape"; bật "Fill shape" thì hình được tô màu đang chọn bên trong (câu hỏi 23) | Bảng neo đáy như "Fill" (`SheetFrame`, `EditorSlider`, `SwitchRow`); bốn loại là hàng chip như hàng nấc của thiết kế (chip chọn nền `primaryContainer`). "Stroke" 1..40 px, mặc định 6 px như thiết kế; "Fill shape" mặc định tắt, dòng phụ "Use the selected color inside the shape."; mặc định "Rectangle" như thiết kế. "Fill shape" áp cho "Rectangle", "Ellipse"; "Line", "Arrow" không có bên trong nên bỏ qua công tắc (câu hỏi 5). Màu tô bên trong là màu đang chọn, cùng màu nét: hình đặc một màu (thiết kế vẽ viền đen quanh hình xanh, câu hỏi 5) |
| KB-5, tiêu chí 4 | Khi chọn công cụ chữ thì bảng "Text" mở: ô nhập chữ, ba phông "Space Grotesk", "Inter", "Marker", thanh "Size" (thiết kế: 44 pt), nút "Done"; chữ hiện trên canvas và kéo đặt được chỗ | Chọn công cụ chữ (lần đầu, không cần chạm lại) mở bảng "Text" và một khối chữ mới ở giữa canvas; chữ gõ hiện ngay trên canvas trong khung nét đứt; kéo trong khung (cả khi bảng mở) dời khối. "Size" 8..120, mặc định 44; đơn vị "pt" hiểu là điểm ảnh của canvas chia cho 1 (câu hỏi 6). Năm ô màu của thiết kế (đen `0xFF1E1E24`, xanh, đỏ, xanh lá, trắng) là màu của chữ, mặc định ô đầu (câu hỏi 7). "Done" ghi chữ vào layer (một bước hoàn tác) và đóng bảng; chữ rỗng thì không ghi gì. Đóng bảng bằng Back hay đổi công cụ: bỏ khối chữ chưa ghi (câu hỏi 8) |
| KB-1, tiêu chí 5 (phần bảng) | Máy có màn 360 × 640: các bảng công cụ cuộn được khi nội dung dài hơn màn | Bảng "Shape", "Text" cuộn trong thân bảng, "Done" và nút đóng luôn thấy; bàn phím mở thì bảng "Text" nằm trên bàn phím (`imePadding`) |
| KB-1, trường hợp đặc biệt | Xoay máy hay hệ thống dừng app thì công cụ đang chọn giữ nguyên | Cài đặt hình, phông, cỡ, màu chữ và bảng đang mở giữ trong `SavedStateHandle`; vùng nổi và khối chữ chưa ghi được thả xuống layer (vùng nổi) hay bỏ (chữ) khi màn bị hủy, như nét chưa xong của T-019 (câu hỏi 8) |
| KB-11, tiêu chí 1 | Hoàn tác bỏ thao tác gần nhất, kể cả biến đổi vùng chọn | Mỗi lần nhấc vùng, mỗi lần kéo, lật, chép, xóa, mỗi hình, mỗi lần "Done" là một bước; hoàn tác khi đang có vùng nổi thì thả vùng nổi trước rồi lùi bước |
| KB-2, tiêu chí 11 | Nét vẽ đầu tiên | Hình và chữ tính là nét vẽ đầu tiên (`markFirstStrokeOnce`); chọn vùng không tính |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_tool-select_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tool-text_dark`. Số liệu lấy từ `design/context/` cùng tên.

ADR liên quan: ADR-0001 (chỉ `:feature:editor`, dùng phông của `:core:designsystem`), ADR-0019 (log không ghi chữ người dùng nhập, màu hay tọa độ), ADR-0020 (thiết kế, ảnh chuẩn), ADR-0029, ADR-0031 (test có sẵn), ADR-0046 (không thêm khóa Remote Config).

## 3. Giải pháp

### 3.1. Cách làm

**Tổng quan.** Mọi thứ nằm trong `:feature:editor`, theo mẫu của T-024: (a) phần vẽ thuần ở `drawing/`; (b) trạng thái và hàm của `EditorUiState`, `EditorViewModel`; (c) bảng và cử chỉ ở canvas.

**(a) Vẽ.**

- File mới `drawing/PatchStep.kt`: `class PatchStep(frameId, layerId, label, before: CellPatch, after: CellPatch) : EditorStep`. `undo` trả `before`, `redo` trả `after` (vùng chọn không vẽ lại được từ dữ liệu nhỏ); `prepare`, `pack` cho cả hai. `fun FrameContent.commitPatch(layerId, rect, label, draw: (Canvas) -> Unit): PatchStep?`: chụp `before` của `rect` (cắt vào khung), vẽ, chụp `after`, `cell.edited = true`; `null` khi không có layer hay `rect` rỗng; `OutOfMemoryError` khi chụp thì không vẽ gì (như `commitFill`).
- File mới `drawing/Shapes.kt`: `enum class ShapeKind { LINE, RECTANGLE, ELLIPSE, ARROW }`, `data class ShapeSpec(kind, strokePx, filled, argb)`, `fun shapePath(spec, a: PointF, b: PointF): Path` và `fun shapeBounds(spec, a, b, width, height): Rect` (khung AB nới nửa nét và đầu mũi tên), `fun Canvas.drawShape(spec, a, b)` (`Paint` chống răng cưa, `STROKE`, đầu và góc tròn; `filled` với hình chữ nhật, elip thì vẽ thêm `FILL` trước). Hình kéo dưới 2 px theo cả hai trục thì không ghi.
- File mới `drawing/Selection.kt`:
  - `class FloatingSelection(frameId, layerId, val source: Rect, val pixels: Bitmap, val mask: Path, var transform: SelectionTransform)` với `data class SelectionTransform(dx, dy, scale, degrees, flipped)`; `fun bounds(): RectF` (khung bao sau biến đổi), `fun matrix(): Matrix`, `fun hit(x, y): SelectionHandle?` (`INSIDE`, bốn góc, `null`).
  - `fun FrameContent.liftSelection(layerId, lasso: List<PointF>): Pair<FloatingSelection, PatchStep>?`: khép đường, `Path` tô theo `EVEN_ODD`; khung bao cắt vào khung; điểm ảnh trong đường chép sang `pixels` (ảnh cỡ khung bao, ngoài đường trong suốt) và xóa khỏi ô (`PorterDuff.Mode.CLEAR` theo `Path`); bước "select" ghi ảnh trước, sau của khung bao. `null` khi đường dưới 3 điểm, khung bao dưới 2 px, hay trong đường không có điểm ảnh nào (alpha 0 hết): khi đó không có vùng chọn.
  - Khi đang nổi, ô của layer không có vùng nổi; canvas vẽ vùng nổi chồng lên ô theo `matrix()` (hiển thị, chưa ghi).
  - `fun FrameContent.dropSelection(sel): PatchStep?`: vẽ `pixels` vào ô theo `matrix()` (lọc song tuyến), bước "drop" với khung bao sau biến đổi. Mỗi thao tác của thanh (kéo xong, lật, chép, xóa) đổi `transform` hay tạo vùng nổi mới; để mỗi thao tác là một bước hoàn tác, thao tác ghi bước `SelectionStep(frameId, label, beforeTransform, afterTransform)` chỉ đổi `transform` của vùng nổi đang mở (không chạm ô); hoàn tác một `SelectionStep` khi vùng nổi đã thả thì trả `false` (như bước của khung khác). "Xóa" là bước `PatchStep` "delete" ghi lại "drop rỗng": vùng nổi hết, ô giữ chỗ trống. "Chép" là `dropSelection` (bước "drop") rồi vùng nổi mới cùng `pixels`, `transform.dx/dy + 16`. Chuỗi bước: select, (move, scale, rotate, flip)*, drop hay delete.
  - Không nhấc lại từ ô sau mỗi thao tác: xoay hay đổi cỡ nhiều lần không làm mờ dần (luôn vẽ từ `pixels` gốc).
- File mới `drawing/TextStamp.kt`: `data class TextSpec(text, font: TextFont, sizePx, argb)`, `enum class TextFont(@FontRes res) { SPACE_GROTESK(designsystem R.font.space_grotesk_bold), INTER(R.font.inter_semibold), MARKER(R.font.marker) }`, `fun textLayout(spec, typeface): StaticLayout` (một dòng mỗi dòng gõ, không ngắt tự động), `fun textBounds(spec, typeface, at: PointF, width, height): Rect`, `fun Canvas.drawText(spec, typeface, at)`. `Typeface` lấy bằng `ResourcesCompat.getFont`, cần `Context`; ViewModel không cầm `Context`, nên ghi chữ chạy qua `TextRasterizer` (interface trong `drawing/TextStamp.kt`, bản thật `AndroidTextRasterizer(context)` tạo trong `EditorRoute` bằng `remember`), ViewModel nhận `onTextDone(rasterizer)`. Câu hỏi 9 nêu phương án tiêm qua Hilt.
- File mới `feature/editor/src/main/res/font/marker.ttf`: phông "Permanent Marker" (Google Fonts, Apache License 2.0) cho "Marker" (câu hỏi 2). "Space Grotesk", "Inter" dùng tệp của `:core:designsystem`.

**(b) Trạng thái và ViewModel.**

- `EditorToolSettings.kt`: `data class ShapeSettings(kind = RECTANGLE, strokePx = 6, filled = false)`, `data class TextSettings(font = SPACE_GROTESK, sizePx = 44, colorIndex = 0)`, `object TextPalette { colors = 5 màu của thiết kế }`, `ToolLimits.strokes = 1..40`, `textSizes = 8..120`; `EditorSheet` thêm `SHAPE`, `TEXT` (trước `MORE`).
- `EditorUiState.Ready` thêm `shape: ShapeSettings`, `text: TextSettings`, `selection: SelectionUi?` (khung bao trên canvas, chế độ kéo `SelectionMode { MOVE, SCALE, ROTATE }`), `draft: TextDraft?` (chữ đang gõ, vị trí); thêm `fun shapeSpec(): ShapeSpec`, `fun textSpec(): TextSpec?`.
- `EditorViewModel`:
  - `onToolClick`: rời `SELECT` thì `dropSelection`; chọn `TEXT` mở bảng `TEXT` và `draft = TextDraft("", giữa canvas)`; rời `TEXT` thì bỏ `draft`.
  - `onToolAgain`: `SHAPE -> onSheetOpen(SHAPE)`, `TEXT -> onSheetOpen(TEXT)`, `SELECT -> ComingSoon` không còn: chạm lại chọn vùng không làm gì khi chưa có vùng, thả vùng nổi khi có (câu hỏi 4). Chỉ `CAMERA` còn `ComingSoon`.
  - Hình: `onShapeKind(kind)`, `onShapeStroke(px)` (kẹp), `onShapeFilled(on)`; `onShape(frameId, a, b)`: bỏ qua khi khác công cụ, khung, đang hút màu; chờ `historyJob` như `onFill`; `commitPatch(activeLayerId, shapeBounds, "shape") { drawShape }`; `pushStep`, `markUnsaved`, `packLater`, `markFirstStrokeOnce`; log `debug` "Shape: <KIND>".
  - Vùng chọn: `onLasso(frameId, points)` (nhấc vùng, log "Select: lifted"), `onSelectionMode(mode)`, `onSelectionDrag(handle, from, to)` trong lúc kéo chỉ đổi `transform` tạm của `selection` (không bước), `onSelectionDragEnd()` đẩy `SelectionStep` "move" / "scale" / "rotate", `onSelectionFlip()`, `onSelectionCopy()`, `onSelectionDelete()`, `onSelectionDrop()` (chạm ngoài khung). Thả khi: đổi công cụ, đổi khung (`onFrameSelect`), `onUndo` (thả rồi lùi), Back (`onBack` thả trước khi lưu), `onCleared`/`onStop` lưu (vùng nổi thả trước khi `save`). Log "Select: <op>", không tọa độ.
  - Chữ: `onTextChange(value)` (không log chữ), `onTextFont(font)`, `onTextSize(px)`, `onTextColor(index)`, `onTextMove(dx, dy)`, `onTextDone(rasterizer)`: `textSpec()` rỗng thì chỉ đóng bảng; có chữ thì `commitPatch(..., "text") { rasterizer.draw(it, spec, at) }`, `pushStep`, `markFirstStrokeOnce`, đóng bảng, `draft = null`, log "Text: placed, font=<FONT>".
  - `SavedStateHandle` thêm khóa `shapeKind`, `shapeStroke`, `shapeFilled`, `textFont`, `textSize`, `textColor`; giá trị lạ về mặc định (như `savedFill`).
  - `patchLost()` thêm `is PatchStep -> before.lost || after.lost`.
- Không thêm sự kiện phân tích, khóa DataStore, khóa Remote Config.

**(c) Giao diện.**

- `EditorSheets.kt`: `EditorSheetActions` thêm các hàm của mục (b), mặc định rỗng. `EditorSheetHost` thêm nhánh `SHAPE -> SheetFrame("Shape") { ShapeSheetBody }` (hàng 4 chip tag `SHAPE_KIND_<KIND>`, `EditorSlider("Stroke", "6 px", 1..40, SLIDER_STROKE)`, `SwitchRow("Fill shape", supporting, FILL_SHAPE)`) và `TEXT -> SheetFrame("Text", trailing = nút chữ "Done" màu `primary`, tag `TEXT_DONE`) { TextSheetBody }` (`OutlinedTextField` nhãn "Text" tag `TEXT_FIELD`, hàng 3 chip phông tag `TEXT_FONT_<FONT>`, mỗi chip viết bằng chính phông đó, `EditorSlider("Size", "44 pt", 8..120, SLIDER_TEXT_SIZE)`, hàng 5 ô màu tròn 48 dp tag `TEXT_COLOR_<i>`, ô chọn có vòng như ô màu của cột phải). `SheetFrame` nhận thêm `trailing` (mặc định là nút đóng hiện nay) nếu chưa có.
- File mới `EditorSelectionBar.kt`: thanh thao tác (nền `surfaceContainerHigh`, bo tròn, 6 nút 48 dp: `open_with`, `aspect_ratio`, `rotate_right`, `flip`, `content_copy`, `delete`, tag `SELECTION_<OP>`, mô tả từ chuỗi), đặt trong `EditorWorkspace` dưới canvas khi `selection != null`; nút chế độ đang chọn có nền `primaryContainer`.
- `EditorCanvas.kt`: theo công cụ: `SELECT` không có vùng thì kéo vẽ đường khoanh nét đứt `secondary`, nhấc gọi `onLasso`; có vùng thì chạm ngoài khung gọi `onSelectionDrop`, kéo trong khung hay tay nắm gọi `onSelectionDrag`/`DragEnd`; vẽ vùng nổi theo `matrix()`, khung nét đứt và 4 tay nắm 12 dp. `SHAPE`: kéo hiện hình tạm, nhấc gọi `onShape`. `TEXT`: vẽ khối chữ tạm và khung nét đứt; kéo trong khung gọi `onTextMove`. Hai ngón vẫn là thu phóng, hủy thao tác đang kéo.
- `EditorWorkspace.kt`: đặt `EditorSelectionBar`, truyền các hàm mới.
- `EditorScreen.kt`: `EditorRoute` nối các hàm và tạo `AndroidTextRasterizer`; `EditorTestTags` thêm các tag ở trên và `SELECTION_BAR`, `SELECTION_BOX`, `TEXT_BOX`. `BackHandler`: có vùng nổi thì Back thả vùng trước (không rời màn).
- Biểu tượng mới (Material Symbols, Apache 2.0, như các `ic_editor_*` có sẵn): `ic_editor_open_with.xml`, `ic_editor_aspect_ratio.xml`, `ic_editor_rotate_right.xml`, `ic_editor_flip.xml`, `ic_editor_content_copy.xml`, `ic_editor_delete.xml`.
- Chuỗi (`values/`, `values-vi/`): `editor_sheet_shape` "Shape" / "Hình"; `editor_shape_line` "Line" / "Đường"; `editor_shape_rectangle` "Rectangle" / "Chữ nhật"; `editor_shape_ellipse` "Ellipse" / "Elip"; `editor_shape_arrow` "Arrow" / "Mũi tên"; `editor_slider_stroke` "Stroke" / "Nét"; `editor_fill_shape` "Fill shape" / "Tô kín hình"; `editor_fill_shape_hint` "Use the selected color inside the shape." / "Tô màu đang chọn vào bên trong hình."; `editor_sheet_text` "Text" / "Chữ"; `editor_text_field` "Text" / "Chữ"; `editor_text_done` "Done" / "Xong"; `editor_font_space_grotesk` "Space Grotesk", `editor_font_inter` "Inter", `editor_font_marker` "Marker" (`translatable="false"`); `editor_slider_text_size` "Size" / "Cỡ"; `editor_value_pt` "%1$d pt" (`translatable="false"`); `editor_text_color` "Text color %1$d" / "Màu chữ %1$d"; `editor_selection_move` "Move" / "Di chuyển"; `editor_selection_resize` "Resize" / "Đổi cỡ"; `editor_selection_rotate` "Rotate" / "Xoay"; `editor_selection_flip` "Flip" / "Lật"; `editor_selection_copy` "Duplicate" / "Nhân bản"; `editor_selection_delete` "Delete" / "Xóa". Chuỗi đi cùng số: "Stroke" (px, lớn nhất 40 là nét dày nhất), "Size" (pt, lớn nhất 120 là chữ to nhất): bản Việt "Nét", "Cỡ" không ngược nghĩa.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/PatchStep.kt` | `PatchStep`, `commitPatch` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Shapes.kt` | `ShapeKind`, `ShapeSpec`, `shapePath`, `shapeBounds`, `drawShape` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Selection.kt` | `FloatingSelection`, `SelectionTransform`, `SelectionHandle`, `SelectionStep`, `liftSelection`, `dropSelection` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/TextStamp.kt` | `TextSpec`, `TextFont`, `TextRasterizer`, `AndroidTextRasterizer`, `textBounds` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSelectionBar.kt` | Thanh thao tác vùng chọn |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `ShapeSettings`, `TextSettings`, `TextPalette`, `ToolLimits.strokes`, `textSizes`, `EditorSheet.SHAPE`, `TEXT` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.shape`, `text`, `selection`, `draft`, `SelectionUi`, `SelectionMode`, `TextDraft`, `shapeSpec()`, `textSpec()` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Mục 3.1 (b) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Hàm mới của `EditorSheetActions`, nhánh `SHAPE`, `TEXT`, `ShapeSheetBody`, `TextSheetBody`, `trailing` của `SheetFrame` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Cử chỉ và lớp vẽ của ba công cụ |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Đặt thanh thao tác, truyền hàm |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối hàm trong `EditorRoute`, `AndroidTextRasterizer`, tag, `BackHandler` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 24 chuỗi (mục 3.1 c) |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | 20 chuỗi dịch (4 chuỗi `translatable="false"`) |
| Tạo | `feature/editor/src/main/res/font/marker.ttf` | Phông "Permanent Marker", Apache 2.0 (câu hỏi 2) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_open_with.xml` | Biểu tượng di chuyển |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_aspect_ratio.xml` | Biểu tượng đổi cỡ |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_rotate_right.xml` | Biểu tượng xoay |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_flip.xml` | Biểu tượng lật |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_content_copy.xml` | Biểu tượng chép |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_delete.xml` | Biểu tượng xóa |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/ShapesTest.kt` | Hình trên ảnh thật (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/SelectionTest.kt` | Nhấc, biến đổi, thả, hoàn tác (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/TextStampTest.kt` | Chữ trên ảnh thật (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorShapeTextTest.kt` | ViewModel của hình và chữ |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSelectionTest.kt` | ViewModel của vùng chọn |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorShapeTextSheetTest.kt` | Bảng "Shape", "Text", thanh thao tác trên `EditorScreen` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeTextRasterizer` (vẽ một khối đặc theo `textBounds`), `FakeEditorRepository.patchFails` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvasGestureTest.kt` | Danh sách `shapes`, `lassos`, `textMoves`; ba test cử chỉ (mục 4) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorToolsTest.kt` | Viết lại một đoạn (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Viết lại một test (mục 3.5), thêm `recreate_keepsShapeAndTextSettings`, `back_dropsSelectionFirst` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | 9 test ảnh |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-select_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-select_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-select_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-shape_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-shape_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-shape_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-text_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-text_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-text_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Tạo | `app/src/deviceScenarios/T-025-chon-vung-hinh-chu.txt` | Kịch bản emulator (mục 4) |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-select_light_compare.png` | Ảnh so sánh của `scripts/design-compare.sh editor` |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-select_dark_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-shape_light_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-shape_dark_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-text_light_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-text_dark_compare.png` | Như trên |
| Sửa | `docs/features/editor/design/review/summary.md` | Sáu dòng `tool-select`, `tool-shape`, `tool-text` |

Không sửa `CellPatch.kt`, `EditorStep.kt`, `UndoHistory.kt`, `FrameContent.kt` (hàm mới là hàm mở rộng ở tệp mới, dùng `copyArea` có sẵn), `EditorRepository.kt`. `design-compare.sh` vẽ lại cả `review/`: phiên trả mọi ảnh `_compare.png` khác bằng `git checkout -- <ảnh>` và sửa tay `summary.md` để chỉ sáu dòng trên đổi (như T-024, mục 3.2). Bốn nơi khác có chữ `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` là chương trình ghi ra chính tệp này (plan không sửa, chỉ chạy); `scripts/device-session.sh` và `.github/workflows/device-session.yml` nói tới `summary.md` của thư mục phiên thử, một tệp khác cùng tên; `scripts/tests/run.sh` kiểm các script đó trên dữ liệu thử của riêng nó.

Nơi khác đọc các file bị đổi: `grep -rn "EditorScreen_tool-select\|EditorScreen_tool-shape\|EditorScreen_tool-text" scripts/ .github/ */src/test` chỉ thấy các plan cũ ghi "ảnh của ticket khác"; `scripts/design-compare.sh editor` so ảnh cùng tên. Tệp kịch bản mới được `scripts/device-session.sh` đọc ở cuối phiên. Phông mới chỉ `TextStamp.kt` và `TextSheetBody` đọc.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ riêng; đi chung `feature_editor_enabled` (spec mục 8).
- Quảng cáo: Không chạm (bảng "Shape", "Text" thuộc nhóm "màn hình không có quảng cáo" của spec mục 5).
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm (phông đóng gói trong app, câu hỏi 2).
- **Quyền truy cập:** Không thêm. Không thêm: `CAMERA` (plan chỉ nhắc `EditorTool.CAMERA`, công cụ camera ảo của T-037, không dùng máy ảnh).
- **Thư viện và SDK:** Không thêm. `android.graphics.Path`, `Matrix`, `Canvas`, `Paint`, `PorterDuffXfermode`, `android.text.StaticLayout` (khung Android); `androidx.core.content.res.ResourcesCompat.getFont` (`androidx.core`, đã có trên classpath của `:feature:editor` qua Compose; phiên kiểm bằng `./gradlew :feature:editor:dependencies --configuration debugCompileClasspath | grep androidx.core:core`, thiếu thì dừng task); `OutlinedTextField`, `FilterChip` của Material 3 có sẵn. Phông "Permanent Marker" là tệp tài nguyên, không phải thư viện (câu hỏi 2).

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** phông "Marker" (tệp mới) trên Robolectric `NATIVE` và ảnh chuẩn có chữ của khối chữ trên canvas; Space Grotesk, Inter đã vẽ được khi chạy thử bằng Gradle (mục 4.1).
- **Điều kiện chuyển:** `TextStampTest` đo khung chữ rỗng (không điểm ảnh nào có alpha) hay `ResourcesCompat.getFont` trả `null` trên Robolectric sau 2 lần sửa.
- **Cách làm thay:** test của chữ trên ảnh dùng `FakeTextRasterizer` (khối đặc theo `textBounds` tính từ `Paint.measureText` của `Typeface.DEFAULT`), câu khẳng định giữ nguyên (khung có điểm ảnh, ngoài khung không đổi, hoàn tác trả đúng); `AndroidTextRasterizer` chỉ kiểm bằng kịch bản emulator. Tệp đã có trong mục 3.2 (`Fakes.kt`).
- **Kịch bản emulator:** chỉ chạy ở `device-session` cuối phiên; sai thì ghi phản hồi mức `nang`, không phải điều kiện dừng (như T-024).

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` (cuối mục) liệt kê test có sẵn. Các hành vi đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm lại công cụ chọn vùng gửi `ComingSoon` | Chạm lại chọn vùng không gửi gì; chỉ `CAMERA` còn `ComingSoon` | `EditorToolsTest.toolAgain_opensBrushSheet_otherToolsComingSoon` (đoạn cuối dùng `SELECT`) | Viết lại tại chỗ (ADR-0031; ý định: "công cụ chưa có bảng gửi Coming soon, chọn công cụ khác đóng bảng"): thay `EditorTool.SELECT` bằng `EditorTool.CAMERA` ở `onToolClick`, `onToolAgain`, giữ `assertNull(sheet)` và `assertEquals(listOf(EditorEffect.ComingSoon), effects)`; chú thích "the camera tool has no sheet yet (T-037)". Đối chứng: `EditorShapeTextTest.toolAgain_shape_opensShapeSheet` và `toolAgain_select_noComingSoon` |
| Như trên, qua màn thật | Như trên | `EditorRouteTest.toolAgain_notBuiltTool_showsComingSoon` (chạm `SELECT` hai lần) | Viết lại tại chỗ, cùng tên: chạm `EditorTool.CAMERA` hai lần, `assertMessageAfter("Coming soon")`, `assertTrue(!exists(SHEET))` giữ nguyên; chú thích "The camera tool has no sheet yet (T-037)" |
| Chọn công cụ chữ chỉ đổi công cụ | Chọn công cụ chữ mở bảng "Text" | Không có: `grep -n 'EditorTool\.\(TEXT\|SHAPE\|SELECT\|CAMERA\)'` trong test của editor (ngoài ảnh chuẩn) chỉ thấy hai test ở hai dòng trên | Không cần viết lại; hành vi mới kiểm ở `EditorShapeTextTest.toolClick_text_opensTextSheetWithDraft` |
| Một ngón với công cụ khác cọ, tẩy không vẽ nét | Chọn vùng, hình, chữ gọi `onLasso`, `onShape`, `onTextMove`; vẫn không có nét | `EditorCanvasGestureTest.otherTool_movesButDoesNotDraw` (dùng `EditorTool.FILL`) | Giữ: công cụ trong test là tô, không đổi; hành vi mới kiểm ở ba test cử chỉ mới |
| `commitStroke` bỏ nét khi công cụ khác cọ, tẩy | Giữ | `EditorViewModelTest.strokeIgnored_changesNothing` | Giữ |
| `EditorSheetActions`, `EditorSheet`, `EditorUiState.Ready` có thêm trường | Trường mới có mặc định | Mọi test dựng chúng | Giữ: tham số mới có mặc định |
| `onUndo`, `onFrameSelect`, `onBack` không biết vùng nổi | Thả vùng nổi trước | `EditorUndoTest`, `EditorRouteTest` | Giữ: không có vùng nổi thì hành vi như cũ |

Kết quả `scripts/existing-tests.py` (7 file Kotlin sửa của mục 3.2): 917 test dùng tên hay tag của các file đó; 28 ở nhóm "Cần xem trước", 98 ở nhóm "Nên xem". "Cần xem trước", đều của editor: `EditorEraserColorSheetsTest` (`colorSheet_matchesDesignNumbers`, `eraserSheet_matchesDesignNumbers`, `labels_notCut_vi`, `lowWindow_colorAndEraserSheetsFit`, `moreMenu_hasEyedropper_matchesDesign`, `moreMenu_tapOutside_dismisses_noStroke`, `touchTargets_atLeast48dp`), `EditorFillSheetTest` (`fillSheet_matchesDesignNumbers`, `labels_notCut_vi`, `smallScreen_bodyScrolls_closeStays`), `EditorProBrushSheetTest` (`inviteShown_textsAndWatch`, `invite_aboveGrid_buttonBesideText`, `small_watchButtonReachable`, `watchButton_colors`), `EditorRouteTest.recreate_keepsBrushAndSheet`, `recreate_keepsStrokeAndViewport_dropsUnfinished`, `EditorScreenScreenshotTest.toolFill_small`, sáu test bố cục của `EditorScreenTest` (`canvas916_atLeastHalfHeight`, `canvasRatio_kept`, `dark_titleUsesOnSurface`, `everyControl_reachable`, `largeText_statusNotCut`, `small_canvasAtLeastHalfHeight`), `EditorSheetsTest` (`brushSheet_hasTwelveBrushesThreeSlidersAndSwitch`, `brushSheet_matchesDesignNumbers`, `lowWindow_sheetScrolls_closeVisible`, `sheet_takesTouches_noStroke`, `touchTargets_atLeast48dp`). Chúng đo bảng "Brush", "Eraser", "Color", "Fill", lời mời cọ nâng cao, menu "thêm" và bố cục màn khi không có vùng chọn; plan không đổi các bảng đó (nhánh `SHAPE`, `TEXT` là nhánh mới của `EditorSheetHost`; `trailing` của `SheetFrame` mặc định là nút đóng hiện nay) và thanh thao tác chỉ hiện khi có vùng chọn: giữ nguyên. Nhóm "Nên xem" (`EditorFillTest`, `EditorEraserColorTest`, `EditorProBrushesTest`, `EditorRouteTest.back_*`, ...) dùng `onToolClick`, `onToolAgain`, `EditorSheet` với công cụ cọ, tẩy, tô, không có vùng nổi: giữ nguyên; `back_closesSheetFirst`, `back_closesMoreMenuFirst` vẫn đúng vì Back chỉ thả vùng nổi khi có.

## 4. Kiểm thử

Test viết trước code; mỗi câu khẳng định đọc từ ảnh hay trạng thái thật, không từ ảnh chuẩn.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-5, tiêu chí 1: nhấc vùng | Unit test (Robolectric `NATIVE`) | `SelectionTest.lift_takesOnlyPixelsInsideLasso`: khung 200 × 200, layer có hai ô đặc 20 × 20 tại (40, 40) và (140, 140); khoanh tam giác quanh ô thứ nhất: `pixels` có 400 điểm alpha 255, ô layer tại (50, 50) alpha 0, tại (150, 150) vẫn 255 |
| KB-5, tiêu chí 1: khoanh vùng trống | Unit test | `SelectionTest.lift_emptyArea_returnsNull` (và đối chứng: cùng đường quanh ô có màu trả khác `null`) |
| KB-5, tiêu chí 1: di chuyển | Unit test | `SelectionTest.move_thenDrop_pixelsAtNewPlace_oldPlaceEmpty`: dời (+60, 0), thả: (110, 50) alpha 255, (50, 50) alpha 0, ô thứ hai không đổi (so `getPixels` cả khung ngoài hai khung bao) |
| KB-5, tiêu chí 1: đổi cỡ | Unit test | `SelectionTest.scale2_thenDrop_boundsDouble`: khung bao điểm có alpha của ảnh sau thả là 40 × 40 (±1), tâm giữ nguyên |
| KB-5, tiêu chí 1: xoay | Unit test | `SelectionTest.rotate90_thenDrop_wideBecomesTall`: ô 40 × 10 xoay 90° thành khung bao 10 × 40 (±1) |
| KB-5, tiêu chí 1: lật | Unit test | `SelectionTest.flip_mirrorsHorizontally`: ô nửa trái đỏ nửa phải xanh, sau lật điểm trái xanh, phải đỏ |
| KB-5, tiêu chí 1: chép | Unit test | `SelectionTest.copy_keepsOriginal_addsShifted16`: sau chép và thả, có điểm ảnh ở cả chỗ cũ và chỗ lệch 16 px |
| KB-5, tiêu chí 1: xóa | Unit test | `SelectionTest.delete_removesOnlySelection`: chỗ cũ alpha 0, ô thứ hai giữ |
| KB-5, tiêu chí 1: xoay nhiều lần không mờ | Unit test | `SelectionTest.rotateFourTimes90_sameAsOriginal`: xoay 4 lần 90° rồi thả: từng điểm ảnh bằng ảnh gốc |
| KB-11 với vùng chọn | Unit test | `EditorSelectionTest.eachOperation_isOneUndoStep`: nhấc, dời, lật, thả; 4 lần hoàn tác trả ô về đúng từng điểm ảnh ban đầu; làm lại 4 lần cho ảnh như trước khi hoàn tác |
| Thả vùng nổi ở mọi đường rời | Unit test | `EditorSelectionTest.selection_dropsOn_toolChange`, `_frameSelect`, `_undo`, `_back`, `_save` (mỗi đường một test: sau đường đó `selection == null` và điểm ảnh ở chỗ mới đã ghi vào ô hay đã lưu qua `FakeEditorRepository`) |
| KB-5, tiêu chí 1: thanh thao tác | Compose UI test | `EditorShapeTextSheetTest.selectionBar_hasSixActions_belowCanvas`: có 6 nút `SELECTION_<OP>`, mỗi nút ít nhất 48 × 48 dp, khung thanh nằm dưới đáy canvas và trên dải khung, không đè cột phải; chỉ hiện khi `selection != null` |
| KB-5, tiêu chí 2 | Unit test | `ShapesTest.rectangle_dragDrawsOutline_insideEmpty`, `ellipse_insideEmpty`, `line_pixelsOnSegmentOnly`, `arrow_hasHeadAtEnd` (điểm có màu ở hai cánh cách B 12 px), `shortDrag_drawsNothing` |
| KB-5, tiêu chí 2 qua ViewModel | Unit test | `EditorShapeTextTest.shape_dragCommitsOneStep_firstStroke`: `onShape` ghi điểm ảnh, `canUndo`, một lần hoàn tác trả ô; `markFirstStroke` gọi một lần; công cụ khác hay đang hút màu thì không ghi |
| KB-5, tiêu chí 2 cử chỉ | Compose UI test | `EditorCanvasGestureTest.shape_dragCallsOnShapeOnLift_noStroke_twoFingersNothing` |
| KB-5, tiêu chí 3: bảng | Compose UI test | `EditorShapeTextSheetTest.shapeSheet_hasFourKindsStrokeAndFillSwitch`: chữ "Shape", "Line", "Rectangle", "Ellipse", "Arrow", "Stroke", "6 px", "Fill shape", "Use the selected color inside the shape."; "Rectangle" được chọn; số đo khớp `design/context/EditorScreen_tool-shape_light.md` (đỉnh hàng chip, thanh, công tắc so đỉnh bảng, ±2 dp) |
| KB-5, tiêu chí 3: chạm lại mở bảng | Unit test | `EditorShapeTextTest.toolAgain_shape_opensShapeSheet` |
| KB-5, tiêu chí 3: "Fill shape" | Unit test | `ShapesTest.filledRectangle_insideHasColor` và đối chứng `rectangle_dragDrawsOutline_insideEmpty` (cùng hình, tắt công tắc: tâm alpha 0); `filledLine_ignoresFill` |
| KB-5, tiêu chí 4: bảng | Compose UI test | `EditorShapeTextSheetTest.textSheet_hasFieldFontsSizeColorsDone`: "Text", ô nhập, "Space Grotesk", "Inter", "Marker", "Size", "44 pt", 5 ô màu, "Done" màu `primary` đo trên ảnh vẽ `decorView` (điểm giữa chữ, như `CLAUDE.md` bước 10); bàn phím mở (`imePadding`) "Done" vẫn trong cửa sổ |
| KB-5, tiêu chí 4: chọn công cụ mở bảng | Unit test | `EditorShapeTextTest.toolClick_text_opensTextSheetWithDraft` |
| KB-5, tiêu chí 4: chữ hiện và kéo | Unit test | `EditorShapeTextTest.textMove_movesDraft_doneCommitsAtNewPlace`: `onTextChange("BOING!")`, `onTextMove(30, 0)`, `onTextDone(FakeTextRasterizer)`: khối đặc ở vị trí mới, một bước hoàn tác, bảng đóng; chữ rỗng thì "Done" không ghi bước |
| KB-5, tiêu chí 4: chữ trên ảnh thật | Unit test (Robolectric `NATIVE`) | `TextStampTest.draw_marksPixelsInsideBoundsOnly` cho từng `TextFont` (khung có điểm alpha > 0, ngoài `textBounds` không đổi); `size88_widerThan44` |
| KB-5, tiêu chí 4 cử chỉ | Compose UI test | `EditorCanvasGestureTest.text_dragInsideBoxMovesDraft_outsideDoesNothing` |
| Log không ghi chữ người dùng nhập | Unit test | `EditorShapeTextTest.log_neverContainsTypedText` (`RecordingAppLogger`: không dòng nào chứa "BOING") |
| Giữ cài đặt khi dựng lại | Compose UI test | `EditorRouteTest.recreate_keepsShapeAndTextSettings` (`ActivityScenario.recreate()`: "Ellipse", 12 px, "Fill shape" bật, phông "Marker", cỡ 60 còn nguyên; bảng mở còn mở) |
| Back khi có vùng nổi | Compose UI test | `EditorRouteTest.back_dropsSelectionFirst` (Back lần đầu: thanh thao tác hết, vẫn ở màn vẽ) |
| Hết bộ nhớ khi chụp ảnh trước | Unit test | `EditorShapeTextTest.shape_noMemoryForPatch_drawsNothing` (`FakeEditorRepository.patchFails`): ô không đổi, lịch sử không đổi, log `warn` "Shape: no memory" |
| Giao diện | Screenshot test | `EditorScreen_tool-select_light.png`, `_dark.png` (`toolSelect_light/dark`, vùng nổi quanh quả bóng giữa như thiết kế), `EditorScreen_tool-shape_light.png`, `_dark.png` (`toolShape_light/dark`), `EditorScreen_tool-text_light.png`, `_dark.png` (`toolText_light/dark`, chữ "BOING!", khung chữ như thiết kế); khung `w411dp-h891dp-xxhdpi` vì chữ của thiết kế là tiếng Anh |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreen_tool-select_small.png`, `EditorScreen_tool-shape_small.png`, `EditorScreen_tool-text_small.png` (bảng cuộn, nút đóng, "Done" thấy) |
| Đúng thiết kế (khi có `design/screens/`) | Screenshot test cùng tên với từng ảnh thiết kế, ảnh so sánh `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế | `EditorScreen_tool-select_light.png`, `EditorScreen_tool-select_dark.png`, `EditorScreen_tool-shape_light.png`, `EditorScreen_tool-shape_dark.png`, `EditorScreen_tool-text_light.png`, `EditorScreen_tool-text_dark.png` |
| Ảnh thiết kế của ticket khác | Screenshot test | Ảnh thiết kế của ticket khác (T-018, T-022, T-023, T-024, T-060, T-026 tới T-028, T-034 và sau): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` |
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `EditorShapeTextSheetTest.shapeSheet_hasFourKindsStrokeAndFillSwitch`, `textSheet_hasFieldFontsSizeColorsDone` (chữ ở trên) |
| Chuỗi đi cùng số không ngược nghĩa | Unit test | `EditorShapeTextSheetTest.viStrings_strokeAndSizeNotInverted` (bản `vi`: "Nét", "Cỡ"; không chứa "mỏng", "nhỏ") |
| KB-5 trên máy | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-025-chon-vung-hinh-chu.txt`) | Chạm "Shape" hai lần: bảng có "Line", "Rectangle", "Ellipse", "Arrow", "Stroke", "Fill shape"; Back; kéo canvas: nút hoàn tác bật; chạm "Text": bảng "Text", gõ "Hi", "Done"; chạm chọn vùng, kéo khoanh: thanh thao tác hiện; ảnh `shape`, `text`, `select` |
| Kéo, xoay mượt, chữ đúng phông trên máy | Kiểm tra thủ công (máy thật: FPS, khung hình) | Trên bản staging, dự án 1080p: khoanh vùng lớn, kéo xoay và đổi cỡ, xem không khựng rõ; chữ ba phông khác nhau, "Marker" giống bút dạ; bàn phím không che "Done" |

Mỗi dòng "Kiểm tra thủ công" ghi nơi chạy.

**Ngoại lệ viết test trước:** tệp kịch bản emulator (chạy ở `device-session` cuối phiên, không "thất bại trước" được); tệp phông và biểu tượng (tài nguyên, kiểm qua test bảng và ảnh chuẩn); ảnh so sánh và `summary.md` của `design-compare.sh`.

Phần chia commit của bước 3: `FakeTextRasterizer`, `patchFails` của `Fakes.kt`, các danh sách của `EditorCanvasGestureTest` và khung rỗng (`PatchStep`, `Shapes`, `Selection`, `TextStamp` có chữ ký, thân `TODO()`) vào commit test; thân hàm vào commit code.

### 4.1. Chạy thử

- **Đã chạy thử:** 2026-12-10, trên 6481d78 (nhánh chính 636667a cộng plan), test tạm không commit `feature/editor/src/test/.../drawing/TrialT025Test.kt` (Robolectric `NATIVE`): (1) `ResourcesCompat.getFont` với `space_grotesk_bold`, `inter_semibold` của `:core:designsystem`, `Canvas.drawText` "BOING!" vào `Bitmap` 400 × 200; (2) nhấc theo `Path` (`clipPath` rồi `PorterDuff.Mode.CLEAR`) và thả qua `Matrix.setRotate(90)` với `FILTER_BITMAP_FLAG`. Phông "Marker" chưa có trong repo nên chưa thử (câu hỏi 2); `StaticLayout` nhiều dòng, ô nhập chữ trên bảng đáy và ảnh chuẩn có chữ trên canvas chưa thử.
- **Lệnh:** `timeout 20m ./gradlew --max-workers=2 :feature:editor:testDebugUnitTest --tests '*TrialT025Test*' --rerun`: qua, 2 test, 9 giây (daemon đã chạy). `timeout 20m scripts/check.sh` trên cùng nhánh tạm: lần đầu dừng ở `:feature:editor:ktlintTestSourceSetCheck` (test tạm viết nhiều lệnh trên một dòng, có `;`); sau `ktlintTestSourceSetFormat`, lần hai qua: "Cổng chất lượng: QUA", `./feature/editor: 405 test, 0 lỗi` (gồm 2 test tạm, `TEST-...TrialT025Test.xml` ghi 14:22), khoảng 10 phút.
- **Kết quả:**
  - `getFont` trả phông khác `null` cho cả hai tệp; chữ 44 px "BOING!": Space Grotesk 2 786 điểm có mực, khung `getTextBounds` 138 × 34 px; Inter 2 574 điểm, 149 × 32; `Typeface.DEFAULT` 2 057 điểm, 136 × 33; Space Grotesk 88 px 9 899 điểm, 275 × 64. Mọi điểm có mực nằm trong khung `getTextBounds` nới 2 px (ngoài khung: 0). Phông tài nguyên vẽ khác phông mặc định (số điểm, bề rộng khác), nên Robolectric `NATIVE` dùng đúng tệp phông.
  - Nhấc theo đường: ô 40 × 10 trong đường được nhấc đủ 400 điểm, ô 20 × 20 ngoài đường còn đủ 400 điểm trong layer; xoay 90° quanh tâm rồi thả: khung bao điểm có mực x 95..104, y 80..119 (10 × 40), đúng như `SelectionTest.rotate90_thenDrop_wideBecomesTall`.
  - Phương án dự phòng ở mục 3.4 chưa cần thử.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không quảng cáo, sự kiện, khóa DataStore, quyền hay thư viện; phông mới là tài nguyên (câu hỏi 2: nếu người duyệt coi tệp phông như SDK thì thêm `sdk`).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | Một module nhưng khoảng 50 file (5 tệp code mới, 7 tệp code sửa, 6 tệp test mới hay sửa nhiều, 9 ảnh chuẩn, 7 tài nguyên, kịch bản, 6 ảnh so sánh); ba công cụ, hai bảng, một thanh mới; đổi giao diện công khai của `EditorUiState.Ready`, `EditorSheetActions`, `EditorSheet`, `EditorViewModel` |
| B. Độ rõ của yêu cầu | 2 | Spec đã chốt, có thiết kế, câu 23 đã trả lời; nhưng cách khoanh (tự do hay chữ nhật), chế độ kéo của "đổi cỡ", "xoay", đơn vị "pt", năm ô màu của bảng "Text", phông "Marker", số phận chữ chưa "Done" chưa có trong spec (câu hỏi 4 tới 8) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM với ảnh thật; độ mượt khi kéo xoay và phông trên máy chỉ kiểm tay |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt`, `EditorScreen.kt`, `EditorSheets.kt`, `EditorCanvas.kt`, `EditorUiState.kt`, `EditorScreenScreenshotTest.kt`, `EditorRouteTest.kt`, `EditorToolsTest.kt` mà T-026 tới T-028 cũng sửa; thả vùng nổi chen vào `onUndo`, `onFrameSelect`, `onBack`, lưu |
| E. Độ mới của kỹ thuật | 2 | Lần đầu trong dự án: nhấc điểm ảnh theo `Path` và vẽ lại qua `Matrix`, vẽ chữ bằng phông tài nguyên vào `Bitmap` (`StaticLayout`), ô nhập chữ với bàn phím trên bảng đáy; API khung Android phổ biến, không thư viện mới |
| **Tổng** | 10 | **Mức: Cao** (tổng từ 9): bắt buộc duyệt chéo |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: chỉ trong `:feature:editor`, trừ tệp kịch bản ở `app/src/deviceScenarios/` (dữ liệu). Dùng mà không sửa: `CellPatch`, `EditorStep`, `UndoHistory`, `FrameContent.copyArea`, `EditorSlider`, `SwitchRow`, phông của `:core:designsystem`. Không có gì đề xuất về dự án mẫu.
- Plan T-024 (đã merge) ghi: T-025 đổi `EditorToolsTest`, `EditorRouteTest` đã viết lại ở T-024 (chọn vùng hết "Coming soon", đổi sang camera): mục 3.5 làm đúng như vậy.
- Task khác có thể xung đột: T-026 (menu "thêm", thước, đối xứng) sửa `EditorCanvas.kt`, `EditorViewModel.kt`, `EditorSheets.kt` và cũng vẽ chip dưới canvas, cùng chỗ với thanh thao tác vùng chọn: T-026 chạy sau thì giữ thanh thao tác (chip thước và thanh không hiện cùng lúc vì vùng chọn chỉ có ở công cụ chọn vùng; nếu cùng lúc thì chip nằm dưới thanh). T-027 (layer) đổi `activeLayerId`: vùng chọn, hình, chữ ghi vào layer đang vẽ, theo cùng hàm. T-037 (camera) lấy lại test `ComingSoon` của mục 3.5: khi đó không còn công cụ nào "Coming soon", T-037 phải bỏ hay viết lại hai test đó.
- Đề xuất thứ tự chạy: sau T-024 (đã merge); trước T-026, T-027, T-037. Không chạy cùng phiên với chúng trước ticket này.

## 7. Điều kiện dừng riêng

- Hoàn tác sau khi thả vùng nổi không trả đúng từng điểm ảnh (`EditorSelectionTest.eachOperation_isOneUndoStep` vẫn đỏ sau 2 lần sửa): dừng, vì lịch sử sai làm mất tranh của người dùng.
- Cần đổi `UndoHistory.kt` hay `CellPatch.kt` để vùng nổi chạy: dừng (plan giữ chúng nguyên).

## 8. Câu hỏi cho người duyệt

1. **Tách ticket.** Ba công cụ, ba bảng hay thanh, 6 ảnh thiết kế: khoảng 50 file, gần cỡ L, mà ticket ghi M. Đề xuất của AI: tách thành T-025 (hình và chữ: bảng "Shape", "Text", `PatchStep`, `Shapes`, `TextStamp`, 6 ảnh chuẩn `tool-shape`, `tool-text`) và một ticket mới "Chọn vùng và thanh thao tác" (`Selection`, `EditorSelectionBar`, 3 ảnh `tool-select`), cùng KB-5. Plan này viết cả hai phần để người duyệt thấy toàn bộ; duyệt tách thì AI sửa plan thành hai.
2. **Phông "Marker".** Repo chưa có phông này; `:core:designsystem` có Space Grotesk và Inter. Đề xuất: đóng gói "Permanent Marker" (Google Fonts, Apache License 2.0, khoảng 75 KB) ở `feature/editor/src/main/res/font/marker.ttf`; phiên tải từ `github.com/google/fonts` (`apache/permanentmarker/PermanentMarker-Regular.ttf`) và ghi giấy phép vào chú thích của `TextFont`. Người có muốn phông khác, hay coi tệp phông là "SDK" cần điểm chặn không? Proxy của phiên có thể chặn tải: khi đó người thêm tệp trước phiên.
3. **Chạy thử còn thiếu** (mục 4.1): đã chạy qua `scripts/check.sh` phần vẽ chữ bằng phông tài nguyên và nhấc, xoay theo `Path`, `Matrix`; còn thiếu phông "Marker", ô nhập chữ trên bảng đáy với bàn phím, ảnh chuẩn có chữ trên canvas (xem mục 4.1). Đề xuất: chạy thử phần còn thiếu bằng `scripts/check.sh` ở một phiên viết plan sau (sau khi chốt câu 1 và 2), trước khi duyệt.
4. **Cách khoanh và thanh thao tác.** Biểu tượng là lasso, spec nói "khoanh", thiết kế vẽ khung chữ nhật. Đề xuất: khoanh tự do, hiện khung bao chữ nhật như thiết kế. "Di chuyển", "Đổi cỡ", "Xoay" là ba chế độ kéo (nút chọn chế độ), "Lật" lật ngang, "Chép" lệch 16 px; thanh đặt dưới canvas như thiết kế (spec ghi "cạnh vùng chọn"). Chạm lại công cụ chọn vùng thả vùng nổi.
5. **"Fill shape".** Thiết kế vẽ hình tròn xanh có viền đen, spec nói "tô màu đang chọn bên trong". Đề xuất: nét và bên trong cùng màu đang chọn (hình đặc một màu); "Line", "Arrow" bỏ qua công tắc. Phương án khác: viền giữ màu mực mặc định, bên trong màu đang chọn.
6. **Đơn vị "pt" của "Size".** Đề xuất: 1 pt là 1 điểm ảnh của canvas (chữ 44 pt cao khoảng 44 px trên khung dự án), khoảng 8..120. Phương án khác: theo tỉ lệ cạnh ngắn của khung.
7. **Năm ô màu của bảng "Text"** có trên thiết kế mà spec không nói. Đề xuất: giữ, là màu riêng của chữ (không đổi màu cọ), mặc định đen. Phương án khác: bỏ, chữ dùng màu đang chọn như hình.
8. **Chữ chưa "Done"** khi Back, đổi công cụ hay app bị hủy: đề xuất bỏ (không ghi vào tranh); vùng nổi khi app bị hủy thì thả xuống layer rồi lưu. Phương án khác: ghi chữ như bấm "Done".
9. **`TextRasterizer` tạo ở `EditorRoute`** (cần `Context` để đọc phông) và truyền vào `onTextDone`: đề xuất như vậy để ViewModel không cầm `Context`. Phương án khác: tiêm `@ApplicationContext` qua Hilt vào một lớp trong `data/` (thêm tệp `di/`), cần thêm vào mục 3.2.
10. **Token:** ghi 30.0M (mức L tạm), cao hơn trung vị cỡ M 23.3M vì phạm vi; tách theo câu 1 thì mỗi phần 23.3M.

### Kết quả rà soát độc lập của plan (2026-12-10, chưa sửa vì hết 45 phút)

Rà soát độc lập (agent mới, chỉ đọc) trên f26c29a: 1 chặn, 9 nên sửa, 7 ghi chú. Plan chưa sửa theo rà soát: phiên soạn plan cuối RUN-20261210-01 hết giới hạn 45 phút, và điểm chặn cần thiết kế lại phần chọn vùng, nên chờ người quyết câu hỏi 1 (tách ticket) trước. Plan chưa nên duyệt.

- **Chặn 1 (mục 3.1 a, mục 4 `eachOperation_isOneUndoStep`):** mô hình hoàn tác của vùng nổi không chạy được. `SelectionStep` trả `false` khi vùng nổi đã thả nên `applyStep` bỏ bước (`dropUndo`/`dropRedo`); hoàn tác "drop" trả ô có lỗ mà không tạo lại vùng nổi; làm lại "select" chỉ ra ô có lỗ; "hoàn tác khi đang nổi thì thả trước" đẩy rồi lùi chính bước "drop". `EditorStep.undo(frame)` không thấy vùng nổi ở ViewModel, mà mục 7 cấm sửa `FrameContent.kt`, `UndoHistory.kt`. Đề xuất: bước "select" giữ `pixels`, `mask`, `source` (hoàn tác trả ô và bỏ vùng nổi, làm lại nhấc lại); bước "drop" giữ `transform` (hoàn tác tạo lại vùng nổi); ghi rõ vùng nổi sống ở đâu để bước đọc, ghi được; hoàn tác khi đang nổi thì hủy thao tác cuối, không đẩy "drop"; test thêm câu kiểm trạng thái giữa chừng (có `selection` không, tổng điểm ảnh ô cộng vùng nổi); cần sửa `UndoHistory`/`FrameContent` thì sửa mục 7.
- **Nên sửa 2 (mục 4, 3.1 c):** thanh thao tác trong `context/EditorScreen_tool-select_light.md` ở y 687 tới 735 (296 × 48, bo 999), đè đáy canvas (198 tới 710) khoảng 23 dp, không nằm dưới canvas; tay nắm 10 × 10 dp (plan ghi 12); không nút chế độ nào nền `primaryContainer`. Lấy số từ context, sửa câu khẳng định.
- **Nên sửa 3 (câu hỏi 6):** "1 pt = 1 px canvas" làm chữ 44 px chỉ cao 12 tới 18 dp trên màn, ảnh `tool-text` lệch thiết kế (khung chữ 159 × 64 dp trên canvas 288 dp). Đề xuất px = pt × cạnh ngắn / 288.
- **Nên sửa 4 (mục 3.1 a, mục 4, `Fakes.kt`):** `CellPatch.capture` không ném `OutOfMemoryError`, nó trả patch `lost` (mẫu T-061: vẫn vẽ, `patchLost`, xóa lịch sử). `areaCopyFails` đã có, `patchFails` thừa. Chọn một hành vi, sửa `shape_noMemoryForPatch_drawsNothing`.
- **Nên sửa 5 (mục 3.1 b):** lưu theo giờ (`SaveTrigger.TIMER`) khi đang nổi ghi ô có lỗ; ghi cách xử lý (lưu bản gộp hay hoãn lưu) và test `selection_timerSave_keepsFloatingPixels`.
- **Nên sửa 6 (mục 4, ảnh `tool-text`):** ô nhập focus có con trỏ nhấp nháy: chụp bằng `runComposeUiTest` với `mainClock.autoAdvance = false` hay lớp test riêng (CLAUDE.md bước 10).
- **Nên sửa 7 (mục 4):** "bàn phím mở thì Done vẫn trong cửa sổ" không kiểm được trên Robolectric (không có IME inset); API 26 tới 29 cần `adjustResize`, manifest `:app` chưa khai báo. Chuyển sang kiểm tay; cần sửa manifest thì thêm vào mục 3.2.
- **Nên sửa 8 (mục 3.2):** thiếu `feature/editor/third_party/permanent-marker/LICENSE.txt` (mẫu `core/designsystem/third_party/*`). Câu hỏi 2 hỏi thêm có đặt phông ở `:core:designsystem` không (ADR-0008). Proxy cho tải `raw.githubusercontent.com/google/fonts/main/apache/permanentmarker/PermanentMarker-Regular.ttf` (200, 74 632 byte, `APACHE2`).
- **Nên sửa 9 (mục 3.1 c, `EditorCanvas.kt`):** đọc `selection`, `draft` qua `rememberUpdatedState`, không đưa vào khóa `pointerInput` (khóa đổi thì hủy cú kéo); test một lần kéo gọi `onSelectionDragEnd` đúng một lần. Ghi canvas lấy `Typeface` ở đâu để vẽ khối chữ tạm.
- **Nên sửa 10 (câu hỏi 1):** rà soát ủng hộ tách ngay: T-025 (hình và chữ) và ticket mới (chọn vùng, thanh thao tác), phần chọn vùng chạy sau khi có lời giải cho chặn 1; khoảng 50 file và 9 ảnh vượt một lượt.
- **Ghi chú:** màu đen của bảng "Text" là `#1A1C22` (không phải `0xFF1E1E24`), bốn màu còn lại `#2F6FE0`, `#FF5A5F`, `#3D6A00`, `#FFFFFF`, ô 36 × 36 dp cách 8 (vùng chạm 48); đếm được 23 chuỗi mới (19 dịch, 4 `translatable="false"`), `editor_slider_size` đã có; bảng "Text" không có nút đóng, chỉ "Done"; hệ thống hủy tiến trình thì bảng `TEXT` khôi phục mà không có `draft`: tạo `draft` rỗng và kiểm trong `recreate_keepsShapeAndTextSettings`; vùng nổi vẽ chồng mọi layer, ghi vào mục 6 cho T-027; ghi vì sao hình, chữ gọi `markFirstStrokeOnce` còn tô thì không; chấm rủi ro hợp lý, có thể nâng E lên 3.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện
