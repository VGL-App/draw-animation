---
ticket: T-025
title: Hình và chữ
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 10               # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 23.3M        # trung vị cỡ M của scripts/token-usage.py estimate (20 task); chạy thử 36 file, 45 test mới, gần T-024 (28 file, 56 test)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-025: HÌNH VÀ CHỮ

## 1. Tóm tắt

Hai công cụ còn "Coming soon" của thanh công cụ trái: hình (một lần kéo vẽ "Line", "Rectangle", "Ellipse", "Arrow" vào layer đang vẽ; chạm lại công cụ mở bảng "Shape" với bốn loại, thanh "Stroke" và công tắc "Fill shape") và chữ (chọn công cụ mở bảng "Text": ô nhập, ba phông "Space Grotesk", "Inter", "Marker", thanh "Size" theo pt, năm ô màu, nút "Done"; chữ hiện trên canvas trong khung nét đứt, kéo một ngón dời chỗ; "Done" ghi chữ vào layer). Mỗi hình, mỗi lần "Done" là một bước hoàn tác `PatchStep` giữ ảnh trước và ảnh sau của khung chữ nhật đã vẽ (ảnh nén như `CellPatch` của T-021); làm lại đặt lại ảnh sau, nên bước được đọc lại trước khi làm lại (`EditorStep.prepareRedo`, mới). Phông "Marker" là Permanent Marker (Apache 2.0) đóng gói ở `:feature:editor`. Kiểm bằng 45 test mới (vẽ hình và chữ trên ảnh thật, ViewModel, hai bảng, cử chỉ, dựng lại activity, 6 ảnh chuẩn) và một kịch bản emulator.

Plan viết trên nhánh chính f93e89d. Chọn vùng và thanh thao tác tách sang T-062 (anh Nhật quyết 2026-12-11 theo rà soát của plan T-025 phiên bản 1, PR #97); công cụ chọn vùng vẫn "Coming soon". Đã chạy thử toàn bộ (mục 4.1): code, test và ảnh chuẩn ở nhánh tham chiếu `origin/trial/T-025-hinh-chu` (không để merge). Rủi ro Cao vì tổng điểm 10 (mục 5): cần duyệt chéo. Đặt phông ở `:core:designsystem` thay vì `:feature:editor` thì chạm điểm chặn 7 (câu hỏi 1).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-5, tiêu chí 2 | Khi chọn công cụ hình thì vẽ được hình cơ bản bằng một lần kéo | Kéo một ngón từ A tới B: "Line" đoạn AB, "Rectangle" khung AB, "Ellipse" elip nội tiếp khung AB, "Arrow" đoạn AB có hai cánh ở B (30°, dài 4 lần nét, ít nhất 12 px). Trong lúc kéo hình hiện tạm trên canvas; nhấc ngón thì ghi vào layer đang vẽ, một bước hoàn tác. Màu là màu đang chọn (`Ready.fillColor()`, như tô), nét đặc, đầu và góc tròn, mép mịn. Kéo dưới 2 px theo cả hai trục thì không ghi gì. Hai ngón vẫn là thu phóng |
| KB-5, tiêu chí 3 | Khi chạm công cụ hình lần nữa thì bảng "Shape" mở với "Line", "Rectangle", "Ellipse", "Arrow", thanh "Stroke" và công tắc "Fill shape"; bật "Fill shape" thì hình được tô màu đang chọn bên trong (câu hỏi 23) | Bảng neo đáy như "Fill" (`SheetFrame`, `EditorSlider`, `SwitchRow`); bốn loại là hàng chip cao 28 dp, chip chọn nền `primaryContainer` (thiết kế). Mặc định "Rectangle", "Stroke" 6 px, "Fill shape" tắt (thiết kế). "Stroke" 1..48 px: con trượt của thiết kế đứng ở 6 px với dải này (mục 3.1). "Fill shape" áp cho "Rectangle", "Ellipse"; "Line", "Arrow" không có bên trong. Bên trong cùng màu với nét (câu hỏi 3) |
| KB-5, tiêu chí 4 | Khi chọn công cụ chữ thì bảng "Text" mở: ô nhập chữ, ba phông "Space Grotesk", "Inter", "Marker", thanh "Size" (thiết kế: 44 pt), nút "Done"; chữ hiện trên canvas và kéo đặt được chỗ | Chọn công cụ chữ mở bảng "Text" và một khối chữ rỗng ở giữa canvas theo chiều ngang, một phần năm chiều cao từ trên (trên chỗ bảng che); ô nhập nhận focus, bàn phím mở. Chữ gõ hiện ngay trên canvas trong khung nét đứt `secondary`; kéo một ngón ở đâu trên canvas cũng dời khối chữ theo độ dời của ngón (khối nhỏ khó trúng). "Size" 12..120 pt, mặc định 44; 1 pt là cạnh ngắn của canvas chia 288 (canvas của thiết kế rộng 288 dp vẽ 44 pt cao 44 dp; câu hỏi 2). Năm ô màu của thiết kế là màu của chữ, mặc định ô đầu (câu hỏi 4). "Done" ghi chữ vào layer (một bước) và đóng bảng; chữ chỉ có khoảng trắng thì chỉ đóng bảng. Bảng đóng bằng Back, đổi công cụ hay mở bảng khác: bỏ chữ chưa "Done" (câu hỏi 5). Bảng "Text" không có nút đóng, chỉ "Done" (thiết kế) |
| KB-1, tiêu chí 5 (phần bảng) | Máy có màn 360 × 640: các bảng công cụ cuộn được khi nội dung dài hơn màn | Bảng "Shape", "Text" cuộn trong thân bảng; "Done" và nút đóng luôn thấy. Bàn phím mở thì bảng "Text" nằm trên bàn phím (`imePadding`, cần `adjustResize` cho Android 8 tới 10, mục 3.1) |
| KB-1, trường hợp đặc biệt | Xoay máy hay hệ thống dừng app thì công cụ đang chọn giữ nguyên | Cài đặt hình, chữ, bảng đang mở và chữ đang gõ (chữ, vị trí) giữ trong `SavedStateHandle`; mở lại bảng "Text" thì chữ còn nguyên |
| KB-11, tiêu chí 1 | Hoàn tác bỏ thao tác gần nhất | Mỗi hình, mỗi lần "Done" có chữ là một bước; hoàn tác trả đúng từng điểm ảnh, làm lại cho đúng ảnh sau, kể cả khi ảnh đã nén |
| KB-2, tiêu chí 11 | Nét vẽ đầu tiên | Hình và chữ tính là nét vẽ đầu tiên (`markFirstStrokeOnce`): người dùng vẽ ra nội dung bằng ngón như nét cọ; tô (T-024) chỉ đổi màu vùng nên không tính |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_tool-shape_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tool-text_dark`. Số liệu lấy từ `design/context/` cùng tên.

ADR liên quan: ADR-0001 (chỉ `:feature:editor`, dùng phông của `:core:designsystem` mà không sửa), ADR-0008 (hệ thống thiết kế; phông "Marker" không vào đó, câu hỏi 1), ADR-0019 (log không ghi chữ người dùng gõ, màu hay tọa độ), ADR-0020 (thiết kế, ảnh chuẩn), ADR-0029, ADR-0031 (test có sẵn), ADR-0046 (không thêm khóa Remote Config).

## 3. Giải pháp

### 3.1. Cách làm

Mọi thứ nằm trong `:feature:editor`, theo mẫu của T-024, trừ một thuộc tính của `MainActivity` trong manifest của `:app`. Code chép được từ nhánh tham chiếu `origin/trial/T-025-hinh-chu` (commit 3bd7738 là test và khung, 77cd7b5 là code và ảnh chuẩn, 330dd90 là kịch bản và ảnh so sánh); phiên vẫn làm theo bước 3 của `auto-run.md`. Khung của nhánh thử tắt phần chưa làm bằng cờ `SKELETON` chỉ để đo nhanh; khung của phiên viết thân rỗng thật, không chép cờ này.

**(a) Vẽ (`drawing/`).**

- `PatchStep.kt` (mới): `class PatchStep(frameId, layerId, label, before: CellPatch, after: CellPatch) : EditorStep`. `undo` đặt lại `before`, `redo` đặt lại `after` (chữ cần phông mới vẽ lại được, nên bước giữ ảnh sau); `prepare` mở `before`, `prepareRedo` mở `after`, `pack` nén cả hai. `fun FrameContent.commitPatch(layerId, box: Rect, label, draw: (Canvas) -> Unit): PatchStep?`: cắt `box` vào khung (rỗng thì `null`), chụp `before` bằng `CellPatch.capture(cell, box, copyArea)`, tạo ảnh của ô khi chưa có, vẽ trong `clipRect(box)`, đánh dấu `edited`, chụp `after`. Thiếu bộ nhớ khi chụp thì `CellPatch` trả bản `lost` (không ném lỗi): hình vẫn vẽ, `pushStep` xóa lịch sử như nét cọ (T-061).
- `EditorStep.kt`: thêm `suspend fun prepareRedo(codec: PatchCodec): Boolean = true` (mặc định không làm gì). Lý do: chạy thử cho thấy làm lại một `PatchStep` sau khi `packLater` đã nén ảnh sau thì `restore` trả `false` và bước bị bỏ (`EditorShapeTextTest.shape_dragDrawsOneStep_undoRedo_firstStroke_saved` đỏ "expected ff2f6fe0 but was 0" ở câu làm lại).
- `Shapes.kt` (mới): `enum class ShapeKind { LINE, RECTANGLE, ELLIPSE, ARROW }` (`closed` cho hai hình có bên trong), `data class ShapeSpec(kind, strokePx: Float, argb, filled)`, `data class ShapeDrag(start: PointF, end: PointF)` (`tooShort`: dưới 2 px cả hai trục), `shapePath`, `arrowHead(strokePx) = max(4 × nét, 12)`, `shapeBounds(spec, drag, width, height): Rect` (khung kéo nới nửa nét, đầu mũi tên và `PATCH_MARGIN_PX`, cắt vào khung), `Canvas.drawShape(spec, drag)` (`Paint` chống răng cưa; bên trong `FILL` trước khi `filled && closed`; nét `STROKE`, đầu và góc tròn).
- `TextStamp.kt` (mới): `enum class TextFont(@FontRes res) { SPACE_GROTESK(designsystem R.font.space_grotesk_bold), INTER(designsystem R.font.inter_semibold), MARKER(R.font.marker) }`, `data class TextSpec(text, font, sizePx, argb)`, `interface TextRasterizer { bounds(spec, center): Rect; draw(canvas, spec, center) }`, `class AndroidTextRasterizer(context)`: đọc phông bằng `ResourcesCompat.getFont` một lần mỗi phông (`null` thì `Typeface.DEFAULT_BOLD`), mỗi dòng gõ một dòng, căn giữa theo `center`, cao bằng `descent - ascent`; khung nới `PATCH_MARGIN_PX` cộng 0,15 cỡ chữ (nét của Marker vượt bề rộng chữ). ViewModel không cầm `Context`: `EditorRoute` tạo `AndroidTextRasterizer` bằng `remember(context)` và truyền vào `onTextDone`; `EditorCanvas` tạo một cái của nó để vẽ khối chữ tạm (câu hỏi 6).
- `res/font/marker.ttf` (mới): Permanent Marker, `github.com/google/fonts` `apache/permanentmarker/PermanentMarker-Regular.ttf`, 74 632 byte, SHA-256 `28f82c8a7943cb8e9d599f8554da1d4fc75dbcf69b9885ad6c0611d20c6946c5`; giấy phép `feature/editor/third_party/permanent-marker/LICENSE.txt` (Apache 2.0, theo mẫu `core/designsystem/third_party/*`). Phiên tải đúng tệp đó và so mã băm; tải không được thì lấy tệp từ nhánh tham chiếu (`git show origin/trial/T-025-hinh-chu:<đường dẫn> > <đường dẫn>`, cùng mã băm). Phông này không có dấu tiếng Việt đủ: ký tự thiếu Android vẽ bằng phông dự phòng của hệ thống (câu hỏi 1).

**(b) Trạng thái và ViewModel.**

- `EditorToolSettings.kt`: `data class ShapeSettings(kind = RECTANGLE, strokePx = 6, filled = false)`, `data class TextSettings(font = SPACE_GROTESK, sizePt = 44, colorIndex = 0)`, `data class TextDraft(text, x, y)` (tâm khối chữ, điểm ảnh của canvas), `object TextPalette { colors = 0xFF1A1C22, 0xFF2F6FE0, 0xFFFF5A5F, 0xFF3D6A00, 0xFFFFFFFF }` (màu của tranh, giống ở hai giao diện, như `EditorPalette`), `ToolLimits.strokes = 1..48`, `textSizes = 12..120`, `PT_PER_SHORT_SIDE = 288f`; `EditorSheet` thêm `SHAPE`, `TEXT` trước `MORE`. Dải lấy theo con trượt của thiết kế: tâm nút "Stroke" ở 71 dp trên rãnh 24..387 (phần đi được 343 dp) là 10,8%, 6 px trên 1..48 là 10,6%; tâm nút "Size" ở 134 dp là 29,2%, 44 pt trên 12..120 là 29,6%.
- `EditorUiState.Ready` thêm `shape`, `text`, `draft: TextDraft?`; `shapeSpec()` (màu `fillColor()`), `textSpec()` (`null` khi không có chữ hay chỉ có khoảng trắng; `sizePx = sizePt × min(rộng, cao của canvas) / 288`, 44 pt là 165 px trên 1080 × 1920).
- `EditorViewModel`:
  - `onToolClick(TEXT)` mở bảng `TEXT`; `onToolAgain`: `SHAPE -> onSheetOpen(SHAPE)`, `TEXT -> onSheetOpen(TEXT)`; `SELECT`, `CAMERA` vẫn `ComingSoon`.
  - `setSheet`: khối chữ sống cùng bảng `TEXT`: mở bảng `TEXT` thì có `TextDraft("", rộng / 2, cao × 0,2)`, bảng khác hay đóng bảng thì `draft = null`; giữ `draftText`, `draftX`, `draftY` trong `SavedStateHandle`. `open()` đọc lại `draft` khi bảng lưu là `TEXT`.
  - `onShape(frameId, drag)`: chờ bước hoàn tác đang chạy như `onStroke` (hàm chung `afterHistory`), bỏ khi khác khung, khác công cụ, đang hút màu hay `tooShort`; `commitPatch(activeLayerId, shapeBounds, "shape") { drawShape }`, `pushStep`, log `debug` "Shape: <KIND>", `markFirstStrokeOnce`, `markUnsaved`, `packLater`.
  - `onTextDone(rasterizer)`: cũng qua `afterHistory`; không có `textSpec()` hay chưa có khung thì chỉ đóng bảng; có thì `commitPatch(..., rasterizer.bounds(spec, tâm), "text") { rasterizer.draw }`, `pushStep`, log `debug` "Text: placed, font=<FONT>" (không chữ), `markFirstStrokeOnce`, `markUnsaved`, `packLater`, đóng bảng.
  - `onShapeKindChange` (log "Shape kind: <KIND>"), `onShapeStrokeChange` (kẹp, không log), `onShapeFilledChange` (log "Fill shape: on/off"), `onTextChange` (không log), `onTextMove(dx, dy)` (tâm kẹp trong canvas), `onTextFontChange` (log "Text font: <FONT>"), `onTextSizeChange` (kẹp), `onTextColorChange` (bỏ chỉ số lạ). Khóa `SavedStateHandle` mới: `shapeKind`, `shapeStroke`, `shapeFilled`, `textFont`, `textSize`, `textColor`, `draftText`, `draftX`, `draftY`; giá trị lạ về mặc định (như `savedFill`).
  - `applyStep`: làm lại gọi `prepareRedo` trước (đọc không được thì bỏ bước khỏi phía làm lại, log `warn` "Redo: <label> dropped"); sau cả hoàn tác lẫn làm lại đều `packLater(step)` (trước đây chỉ sau hoàn tác). Với bước có sẵn `prepareRedo` không làm gì và `CellPatch.pack` chỉ nén một lần, nên số lần nén, mở của nét cọ không đổi (mục 3.5).
  - `patchLost()` thêm `is PatchStep -> before.lost || after.lost`.
- Không thêm sự kiện phân tích, khóa DataStore, khóa Remote Config.

**(c) Giao diện.**

- `EditorSheets.kt`: `EditorSheetActions` thêm `onShapeKindChange`, `onShapeStrokeChange`, `onShapeFilledChange`, `onShape`, `onTextChange`, `onTextFontChange`, `onTextSizeChange`, `onTextColorChange`, `onTextMove`, `onTextDone`, mặc định rỗng. `SheetFrame` nhận `trailing` (mặc định là nút đóng hiện nay). `SHAPE -> ShapeSheetBody` (hàng chip, `EditorSlider("Stroke", "6 px", strokes, SLIDER_STROKE)`, `SwitchRow("Fill shape", ..., FILL_SHAPE)`); `TEXT -> SheetFrame(trailing = DoneButton, modifier.imePadding())` với `TextSheetBody`: `BasicTextField` tối đa 3 dòng có `decorationBox` như thiết kế (viền 2 dp `primary`, bo 8, đệm 12/18 dp tính cả viền, nhãn "Text" `labelSmall` `primary`, chữ `bodyLarge`), nhận focus khi mở (`FocusRequester`); hàng chip phông; `EditorSlider("Size", "44 pt", textSizes, SLIDER_TEXT_SIZE)`; hàng 5 `Swatch` (tag, mô tả riêng; vùng chạm 48 dp như bảng "Color", lệch trái 6 dp). `DoneButton`: `TextButton` có `colors` rõ (`contentColor = primary`, vì nút chữ trên nền màu tự lấy màu khác), bo 14, đệm trái 20 phải 24, cao ít nhất 48. `ChoiceChip` 28 dp: vùng chạm 48 dp nhờ Compose nới đích chạm nhỏ (đo `touchBoundsInRoot`), hàng giữ chiều cao của thiết kế. `Swatch` nhận thêm `tag`, `description` (mặc định như cũ).
- `EditorCanvas.kt`: nhận `onShape`, `onTextMove`; `shaping` (công cụ hình, không hút màu), `texting` (công cụ chữ); `draft` đọc qua `rememberUpdatedState`, không vào khóa của `pointerInput` (khóa đổi thì hủy cú kéo đang dở). Nhấc ngón: hình gọi `onShape(frameId, ShapeDrag(điểm đầu, điểm cuối))`; chữ gọi `onTextMove(cuối - đầu)` khi có `draft`. Lớp vẽ: hình tạm theo `shapeSpec()` khi không `tooShort`; khối chữ ở `draft` cộng độ dời đang kéo, vẽ bằng `AndroidTextRasterizer` của canvas, khung nét đứt 1,5 dp `secondary` (gạch 4 dp) quanh `bounds`, chưa có chữ thì khung 48 dp quanh tâm.
- `EditorWorkspace.kt`: truyền `actions.onShape`, `actions.onTextMove` vào `EditorCanvas`.
- `EditorScreen.kt`: `EditorRoute` nối các hàm mới và tạo `AndroidTextRasterizer`; `EditorTestTags` thêm `SLIDER_STROKE`, `FILL_SHAPE`, `shapeKind(kind)`, `TEXT_FIELD`, `SLIDER_TEXT_SIZE`, `TEXT_DONE`, `textFont(font)`, `textColor(index)`. Back khi bảng "Text" mở: `BackHandler` có sẵn đóng bảng (bỏ chữ).
- `app/src/main/AndroidManifest.xml`: `MainActivity` thêm `android:windowSoftInputMode="adjustResize"`. Với `enableEdgeToEdge` (có sẵn) cửa sổ không co lại, chỉ có thêm phần lõm của bàn phím (`WindowInsets.ime`) trên Android 8 tới 10; Android 11 trở lên đã có. Màn khác có ô nhập (`NewProjectScreen`, hộp thoại của `:feature:projects`) không dùng `imePadding` nên không đổi bố cục; hộp thoại có cửa sổ riêng.
- Chuỗi (`values/`, `values-vi/`), 16 chuỗi mới (12 dịch, 4 `translatable="false"`): `editor_sheet_shape` "Shape" / "Hình"; `editor_shape_line` "Line" / "Đường"; `editor_shape_rectangle` "Rectangle" / "Chữ nhật"; `editor_shape_ellipse` "Ellipse" / "Elip"; `editor_shape_arrow` "Arrow" / "Mũi tên"; `editor_slider_stroke` "Stroke" / "Nét"; `editor_fill_shape` "Fill shape" / "Tô kín hình"; `editor_fill_shape_hint` "Use the selected color inside the shape." / "Tô màu đang chọn vào bên trong hình."; `editor_sheet_text` "Text" / "Chữ"; `editor_text_field` "Text" / "Chữ"; `editor_text_done` "Done" / "Xong"; `editor_text_color` "Text color %1$d" / "Màu chữ %1$d"; `editor_font_space_grotesk`, `editor_font_inter`, `editor_font_marker`, `editor_size_pt` "%1$d pt" (`translatable="false"`). "Size" dùng lại `editor_slider_size` ("Cỡ"). Chuỗi đi cùng số: "Stroke" (px, lớn nhất 48 là nét dày nhất) "Nét", "Size" (pt, lớn nhất 120 là chữ to nhất) "Cỡ": không ngược nghĩa, có test chặn.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/PatchStep.kt` | `PatchStep`, `commitPatch` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Shapes.kt` | `ShapeKind`, `ShapeSpec`, `ShapeDrag`, `shapePath`, `arrowHead`, `shapeBounds`, `drawShape` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/TextStamp.kt` | `TextFont`, `TextSpec`, `TextRasterizer`, `AndroidTextRasterizer` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/EditorStep.kt` | `prepareRedo` mặc định `true` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `ShapeSettings`, `TextSettings`, `TextDraft`, `TextPalette`, `ToolLimits.strokes`, `textSizes`, `PT_PER_SHORT_SIDE`, `EditorSheet.SHAPE`, `TEXT` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.shape`, `text`, `draft`, `shapeSpec()`, `textSpec()` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Mục 3.1 (b) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Hàm mới của `EditorSheetActions`, `trailing` của `SheetFrame`, `ShapeSheetBody`, `TextSheetBody`, `DoneButton`, `ChoiceChip`, tham số của `Swatch` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Kéo của hình và chữ, lớp vẽ hình tạm và khối chữ |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Truyền `onShape`, `onTextMove` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối hàm trong `EditorRoute`, `AndroidTextRasterizer`, tag |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 16 chuỗi (mục 3.1 c) |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | 12 chuỗi dịch |
| Tạo | `feature/editor/src/main/res/font/marker.ttf` | Phông Permanent Marker (câu hỏi 1) |
| Tạo | `feature/editor/third_party/permanent-marker/LICENSE.txt` | Giấy phép Apache 2.0 của phông |
| Sửa | `app/src/main/AndroidManifest.xml` | `android:windowSoftInputMode="adjustResize"` cho `MainActivity` (không thêm quyền) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/ShapesTest.kt` | Hình và `PatchStep` trên ảnh thật (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/TextStampTest.kt` | Chữ bằng tệp phông trên ảnh thật (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorShapeTextTest.kt` | ViewModel của hình và chữ |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorShapeTextSheetTest.kt` | Bảng "Shape", "Text" trên `EditorScreen` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeTextRasterizer`; `readyState` thêm `shape`, `text`, `draft` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvasGestureTest.kt` | Danh sách `shapes`, `textMoves`; hai test cử chỉ |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | `recreate_keepsShapeAndTextSettings_backClosesText` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | 6 test ảnh, `TextScreen`, `DesignDraft`, tham số `draft` của `Screen` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-shape_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-shape_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-shape_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-text_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-text_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-text_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Tạo | `app/src/deviceScenarios/T-025-hinh-va-chu.txt` | Kịch bản emulator (mục 4) |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-shape_light_compare.png` | Ảnh so sánh của `scripts/design-compare.sh editor` |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-shape_dark_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-text_light_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-text_dark_compare.png` | Như trên |
| Sửa | `docs/features/editor/design/review/summary.md` | Bốn dòng `tool-shape`, `tool-text` (thay "thiếu ảnh chuẩn screenshot") |

Không sửa `CellPatch.kt`, `UndoHistory.kt`, `FrameContent.kt`, `EditorRepository.kt`, `:core:*`.

`docs/features/editor/design/review/summary.md` và bốn ảnh `_compare.png` do `scripts/design-compare.sh editor` ghi lại. Script xóa và vẽ lại cả thư mục `review/`: phiên trả mọi ảnh `_compare.png` khác đã đổi vì nhiễu bằng `git checkout -- <ảnh>`, và sửa `summary.md` để chỉ bốn dòng `tool-shape`, `tool-text` đổi (dòng phần trăm nào khác đổi vì nhiễu thì giữ bản của nhánh chính). Các nơi khác có chữ `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` là chương trình ghi ra chính tệp này (plan không sửa, chỉ chạy); `scripts/device-session.sh` và `.github/workflows/device-session.yml` nói tới `summary.md` của thư mục phiên thử, một tệp khác cùng tên; `scripts/tests/run.sh` kiểm các script đó trên dữ liệu thử của riêng nó.

Nơi khác đọc các file bị đổi: `grep -rn "EditorScreen_tool-shape\|EditorScreen_tool-text" scripts/ .github/ */src/test` chỉ thấy `EditorScreenScreenshotTest.kt` sau khi sửa; `scripts/design-compare.sh editor` so ảnh cùng tên với ảnh thiết kế. Tệp kịch bản mới được `scripts/device-session.sh` đọc ở cuối phiên (mọi tệp trong `src/deviceScenarios/`). Phông mới chỉ `TextStamp.kt` đọc; `third_party/` không được build đọc. `app/src/main/AndroidManifest.xml`: `grep -rn "windowSoftInputMode" app/ feature/ core/` không thấy nơi nào khác đặt thuộc tính này; manifest gộp của bản staging chỉ đổi đúng thuộc tính đó (không thêm quyền).

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ riêng; đi chung `feature_editor_enabled` (spec mục 8).
- Quảng cáo: Không chạm (bảng "Shape", "Text" thuộc nhóm "màn hình không có quảng cáo" của spec mục 5).
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm (phông đóng gói trong app).
- **Quyền truy cập:** Không thêm. `windowSoftInputMode` là thuộc tính của activity, không phải quyền. Không thêm: `CAMERA` (plan chỉ nhắc `EditorTool.CAMERA`, công cụ camera ảo của T-037, không dùng máy ảnh).
- **Thư viện và SDK:** Không thêm. `android.graphics.Path`, `Paint`, `Canvas`, `DashPathEffect`, `Typeface` (khung Android); `androidx.core.content.res.ResourcesCompat.getFont` (`androidx.core`, có trên classpath biên dịch của `:feature:editor` qua Compose; chạy thử biên dịch và gọi được); `BasicTextField`, `TextButton`, `FocusRequester`, `imePadding` của Compose có sẵn. Phông Permanent Marker là tệp tài nguyên, không có code (câu hỏi 1: nếu người duyệt coi tệp phông như SDK thì thêm `sdk`).

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** độ ổn định của ảnh chuẩn có chữ (phông tệp, chữ trên canvas, con trỏ của ô nhập đang có focus) giữa macOS và CI Linux; đã chạy thử trên macOS và qua `check.sh` (mục 4.1), chưa chạy trên CI.
- **Điều kiện chuyển:** `verifyRoborazziDebug` trên CI báo lệch ở `EditorScreen_tool-text_*` mà `_compare.png` chỉ lệch ở viền chữ hay con trỏ.
- **Cách làm thay:** lấy ảnh CI vẽ trong artifact `build-and-test-reports` của `pr-check` (`feature/editor/build/outputs/roborazzi/<Tên>_actual.png`), chép về `src/test/screenshots/<Tên>.png` như `CLAUDE.md`, mục Lệnh, sau khi xem `_compare.png`. Test và tiêu chí giữ nguyên; ảnh vẫn là các ảnh của mục 3.2.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` (cuối mục) liệt kê test có sẵn. Các hành vi đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm lại công cụ hình hay chữ gửi `ComingSoon` | Chạm lại công cụ hình mở bảng "Shape", công cụ chữ mở bảng "Text"; `SELECT`, `CAMERA` vẫn `ComingSoon` | Không có: `grep -n 'EditorTool\.\(TEXT\|SHAPE\)'` trong test của editor không thấy; `EditorToolsTest.toolAgain_opensBrushSheet_otherToolsComingSoon` và `EditorRouteTest.toolAgain_notBuiltTool_showsComingSoon` dùng `SELECT` | Giữ cả hai (chọn vùng vẫn "Coming soon" tới T-062); hành vi mới kiểm ở `EditorShapeTextTest.toolAgain_shape_opensShapeSheet_selectStillComingSoon` (có đối chứng `SELECT`) |
| Chọn công cụ chữ chỉ đổi công cụ | Chọn công cụ chữ mở bảng "Text" với khối chữ rỗng | Không có test chọn `TEXT` | `EditorShapeTextTest.toolClick_text_opensTextSheetWithEmptyDraft_againKeepsIt` |
| Làm lại không đọc lại gì; chỉ hoàn tác nén lại bước sau khi chạy | Làm lại gọi `prepareRedo` (mặc định không làm gì); cả hoàn tác lẫn làm lại đều `packLater` | `EditorUndoTest` (đếm `patchPacks`, `patchUnpacks`: dòng 296, 300, 317, 323, 337, 343, 354, 421, 624, 633) | Giữ: `prepareRedo` của nét, tô, tẩy là mặc định nên `patchUnpacks` không đổi; `CellPatch.pack` chỉ gọi `packPatch` khi chưa có bản nén, nên `patchPacks` không đổi. Chạy thử: `EditorUndoTest` qua nguyên vẹn (mục 4.1) |
| Một ngón với công cụ khác cọ, tẩy, tô không gọi gì | Công cụ hình gọi `onShape`, công cụ chữ gọi `onTextMove`; vẫn không có nét | `EditorCanvasGestureTest.otherTool_movesButDoesNotDraw` (dùng `EditorTool.FILL`) | Giữ: công cụ trong test là tô; hành vi mới kiểm ở hai test cử chỉ mới |
| `EditorSheetActions`, `EditorSheet`, `EditorUiState.Ready`, `Swatch`, `SheetFrame` có thêm tham số | Tham số mới có mặc định | Mọi test dựng chúng | Giữ |
| `setSheet` chỉ đổi bảng | `setSheet` cũng tạo hay bỏ `draft` | `EditorRouteTest.back_closesSheetFirst`, các test bảng | Giữ: bảng khác `TEXT` thì `draft` luôn `null`, như trước khi có trường này |

Kết quả `scripts/existing-tests.py` (8 file Kotlin sửa của mục 3.2): 938 test dùng tên hay tag của các file đó; 68 ở nhóm "Cần xem trước", 245 ở nhóm "Nên xem". Ngoài editor, các test của `:core:ads`, `:core:lessons`, `:core:project`, `:feature:export`, `:feature:projects`, `:feature:settings` khớp chỉ vì các từ chung `tag`, `pack`, `prepare`, `open`, không dùng gì của editor: giữ. "Cần xem trước" của editor: `EditorEraserColorSheetsTest` (`colorSheet_matchesDesignNumbers`, `eraserSheet_matchesDesignNumbers`, `labels_notCut_vi`, `lowWindow_colorAndEraserSheetsFit`, `moreMenu_hasEyedropper_matchesDesign`, `moreMenu_tapOutside_dismisses_noStroke`), `EditorFillSheetTest` (`fillSheet_matchesDesignNumbers`, `labels_notCut_vi`, `smallScreen_bodyScrolls_closeStays`), `EditorProBrushSheetTest` (4 test), `EditorRouteTest.recreate_keepsBrushAndSheet`, `recreate_keepsStrokeAndViewport_dropsUnfinished`, `EditorScreenScreenshotTest.toolFill_small`, `EditorScreenTest` (7 test bố cục), `EditorSheetsTest` (4 test), `DefaultEditorRepositoryTest.pack_encodesPngAndRecycles`, `EraseAllTest.softErase_undoRestoresExactly`. Chúng đo bảng "Brush", "Eraser", "Color", "Fill", lời mời cọ nâng cao, menu "thêm", bố cục màn và nén ảnh; plan không đổi các bảng đó (nhánh `SHAPE`, `TEXT` là nhánh mới; `trailing` của `SheetFrame` mặc định là nút đóng; `Swatch` giữ tag và mô tả mặc định) và không đổi `CellPatch`: giữ. "Nên xem" của editor (`EditorFillTest`, `EditorEraserColorTest`, `EditorUndoTest`, `DefaultEditorRepositoryTest.undo_onFrameReadAgain_restoresExactly`, các test bảng): dùng `onToolClick`, `onToolAgain`, `EditorSheet`, `undo`, `redo` với cọ, tẩy, tô: giữ. Chạy thử: mọi test có sẵn của editor qua không sửa (mục 4.1).

## 4. Kiểm thử

Test viết trước code; mỗi câu khẳng định đọc từ ảnh hay trạng thái thật, không từ ảnh chuẩn. Mọi test dưới đây đã viết và chạy thử (mục 4.1); tên và câu khẳng định lấy từ nhánh tham chiếu (`git show origin/trial/T-025-hinh-chu:<tệp>`), phiên chép nguyên. Canvas của dự án mẫu là 1080 × 1920, 1 pt = 3,75 px.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-5, tiêu chí 2: bốn hình | Unit test (Robolectric `NATIVE`) | `ShapesTest` (khung 200 × 200, nét 4 px): `rectangle_dragDrawsOutline_insideEmpty` (cạnh trên, trái alpha 255; tâm alpha 0; 0 điểm có mực ngoài khung nới nửa nét), `ellipse_insideEmpty_cornersEmpty` (điểm trên đường cong có mực, tâm và góc khung trống; bật tô thì tâm có màu, góc vẫn trống), `line_pixelsOnSegmentOnly_fillIgnored` (0 điểm ngoài dải 7 px quanh đoạn, kể cả khi bật tô), `arrow_hasHeadAtEnd` (cánh trên, dưới ở (146, 93), (146, 107) có mực; đầu kia không; đối chứng: "Line" không có cánh), `shortDrag_tooShort_longDragNot`, `bounds_besideCanvas_empty` |
| KB-5, tiêu chí 2: bước hoàn tác của hình | Unit test | `ShapesTest.patchStep_undoRedo_samePixels_emptyCellBackToNone`: hoàn tác `sameAs` ảnh trước, làm lại `sameAs` ảnh sau; ô chưa có ảnh thì hoàn tác trả về không có ảnh |
| KB-5, tiêu chí 2 qua ViewModel | Unit test | `EditorShapeTextTest.shape_dragDrawsOneStep_undoRedo_firstStroke_saved` (tô kín bật: tâm có màu `fillColor()`, ngoài trống; `canUndo`, "Shape: RECTANGLE" mức debug, đánh dấu nét đầu; hoàn tác trống, làm lại có màu sau khi ảnh đã nén; lưu sau 25 s); `shape_dropped_otherToolFramePickingOrTooShort` (đối chứng cuối: cùng cú kéo với công cụ hình thì vẽ); `shape_whileUndoRuns_waitsForIt` (hai nét, `holdPatch`: hình chờ hoàn tác); `shape_noMemoryForUndo_drawsAndClearsHistory` (`areaCopyFails`: vẫn vẽ, lịch sử xóa, log "Undo: history cleared (no memory)") |
| KB-5, tiêu chí 2: cử chỉ | Compose UI test | `EditorCanvasGestureTest.shape_dragShowsShape_reportsOnLift_noStroke_twoFingersNothing`: khi ngón còn chạm, cạnh trên (300, 400) có màu `fillColor()`, tâm vẫn trắng; nhấc thì một `onShape` từ (200, 400) tới (400, 600) (±1 px), không nét; hai ngón không gọi `onShape` |
| KB-5, tiêu chí 3: bảng | Compose UI test | `EditorShapeTextSheetTest.shapeSheet_hasTheDesignControls_andReportsChanges` ("Shape", bốn loại, "Rectangle" được chọn, "Stroke" "6 px", "Fill shape" và dòng phụ, tắt; chạm "Arrow", kéo 20, bật, đóng: đúng các lời gọi); `shapeSheet_matchesDesignNumbers` (cao 276 dp = 270 của thiết kế cộng 6 của hàng công tắc 48 dp; chip ở 96 dp dưới đỉnh bảng, cách trái 24, cao 28, cách nhau 8; "Stroke" ở 140; "Fill shape" ở 204, cách đáy 24; ±1 dp) |
| KB-5, tiêu chí 3: chạm lại mở bảng | Unit test | `EditorShapeTextTest.toolAgain_shape_opensShapeSheet_selectStillComingSoon` (đối chứng: chọn công cụ hình chưa mở gì) |
| KB-5, tiêu chí 3: cài đặt | Unit test | `EditorShapeTextTest.shapeSettings_defaultsChangeClampAndLog` (mặc định của thiết kế; 0 thành 1, 99 thành 48; log loại và công tắc, không log thanh trượt) |
| KB-5, tiêu chí 3: "Fill shape" | Unit test | `ShapesTest.filledRectangle_insideHasColor` và đối chứng `rectangle_dragDrawsOutline_insideEmpty`; `line_pixelsOnSegmentOnly_fillIgnored` |
| KB-5, tiêu chí 4: bảng | Compose UI test | `EditorShapeTextSheetTest.textSheet_hasTheDesignControls_andReportsChanges` ("Text", chữ trong ô, ba phông, "Done", "Size" "44 pt", 5 ô màu, ô đầu được chọn, không có nút đóng; gõ, chọn "Marker", kéo 60, chọn màu 3, "Done": đúng các lời gọi); `textSheet_matchesDesignNumbers` (cao 358 dp = 346 cộng 12 của vùng chạm 48 dp của ô màu; "Done" ở 36 dp, mép phải 399, cao 48; ô nhập ở 96, cao 66, rộng 363; phông ở 178; "Size" ở 222; ô màu ở 286, ô đầu cách trái 18 dp) |
| KB-5, tiêu chí 4: màu "Done" | Compose UI test (vẽ `decorView`) | `EditorShapeTextSheetTest.done_textIsPrimary_onDrawnWindow`: trong khung "Done" có hơn 20 điểm gần `primary` (±12 mỗi kênh); đối chứng: tiêu đề "Text" không có điểm nào |
| KB-5, tiêu chí 4: chọn công cụ mở bảng | Unit test | `EditorShapeTextTest.toolClick_text_opensTextSheetWithEmptyDraft_againKeepsIt` (khối rỗng ở (540, 384); chạm lại giữ chữ) |
| KB-5, tiêu chí 4: chữ hiện, kéo, "Done" | Unit test | `EditorShapeTextTest.text_typeMoveDone_drawsAtNewPlace_oneStep_closesSheet` (`FakeTextRasterizer`: "BOING!", dời (100, 200), "Done": khối ở (640, 584), chỗ cũ trống, một lần vẽ, bảng và khối đóng, một bước; hoàn tác trống); `text_sizeInPt_followsShortSide` (44 pt = 165 px, 88 pt = 330 px); `text_moveKeptOnCanvas`; `text_blankDone_onlyClosesSheet` (đối chứng: bảng đang mở); `text_sheetClosedOtherwise_dropsDraft_newOneEmpty` (đóng bảng, đổi công cụ: bỏ chữ, không vẽ); `textSettings_defaultsChangeClampAndLog` |
| KB-5, tiêu chí 4: chữ bằng tệp phông | Unit test (Robolectric `NATIVE`) | `TextStampTest` ("BOING!" 165 px trên ảnh 800 × 400): `draw_marksPixelsInsideBoundsOnly_everyFont` (mỗi phông hơn 1 000 điểm có mực trong `bounds`, 0 ngoài, khung căn giữa ±2 px), `fonts_drawDifferently_fromFileNotDefault` (ba phông cho số điểm có mực khác nhau từng đôi), `size_doubled_widerBox`, `twoLines_tallerThanOne` |
| KB-5, tiêu chí 4: cử chỉ | Compose UI test | `EditorCanvasGestureTest.text_dragMovesDraft_noStroke_noDraftNothing`: kéo từ (540, 1000) tới (640, 1200) gọi một `onTextMove` (100, 200) ±1, không nét; đối chứng: không có `draft` thì không gọi |
| Vùng chạm | Compose UI test | `EditorShapeTextSheetTest.touchTargets_atLeast48dp` (`touchBoundsInRoot` của chip ít nhất 48 dp; ô màu 48 dp) |
| Log không ghi chữ người dùng gõ | Unit test | `EditorShapeTextTest.log_neverContainsTypedText` (có "Text: placed, font=SPACE_GROTESK", không dòng nào chứa "BOING" hay "secret") |
| Giữ cài đặt và chữ đang gõ khi dựng lại | Unit test, Compose UI test | `EditorShapeTextTest.newViewModel_sameSavedState_keepsSettingsAndDraft` (đối chứng: giá trị ngoài dải về mặc định); `EditorRouteTest.recreate_keepsShapeAndTextSettings_backClosesText` (`ActivityScenario.recreate()`: bảng "Text" còn mở, "Marker" được chọn, "Hi" còn; Back đóng bảng, không rời màn, nút hoàn tác tắt; "Ellipse", "12 px" còn) |
| Giao diện | Screenshot test | `EditorScreen_tool-shape_light.png`, `_dark.png` (`toolShape_light`, `_dark`); `EditorScreen_tool-text_light.png`, `_dark.png` (`toolText_light`, `_dark`: khung có thật, "BOING!" ở `DesignDraft` (508, 375), tâm khung chữ của thiết kế). Ô nhập có focus nên con trỏ nhấp nháy mãi: chụp bằng `runComposeUiTest`: `mainClock.autoAdvance = false`, `setContent`, `mainClock.advanceTimeBy(1_000)`, rồi `onRoot().captureRoboImage("src/test/screenshots/EditorScreen_tool-text_light.png")` (tương tự cho `_dark`, `_small`; `CLAUDE.md`, bước 10), không thêm `createComposeRule()` vào lớp |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreen_tool-shape_small.png`, `EditorScreen_tool-text_small.png`; `EditorShapeTextSheetTest.smallScreen_textSheet_doneAndFieldSeen` (bảng dưới thanh trên, "Done" thấy đủ 48 dp, ô nhập đủ 66 dp, canvas còn thấy trên bảng) |
| Đúng thiết kế (khi có `design/screens/`) | Screenshot test cùng tên với từng ảnh thiết kế, ảnh so sánh `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế | `EditorScreen_tool-shape_light.png`, `EditorScreen_tool-shape_dark.png`, `EditorScreen_tool-text_light.png`, `EditorScreen_tool-text_dark.png` (phần trăm lệch khi chạy thử ở mục 4.1) |
| Ảnh thiết kế của ticket khác | Screenshot test | Ảnh thiết kế của ticket khác (T-018, T-022, T-023, T-024, T-060, T-062, T-026 tới T-028, T-034 và sau): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` |
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `EditorShapeTextSheetTest.texts_matchDesignTable` và các câu chữ của hai test bảng ở trên |
| Chuỗi đi cùng số không ngược nghĩa | Compose UI test (khung `vi`) | `EditorShapeTextSheetTest.vi_wordsKeepTheirDirection` ("Nét", "Cỡ"; không chứa "mảnh", "mỏng", "nhỏ") |
| KB-5 trên máy | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-025-hinh-va-chu.txt`) | Chạm "Shape" hai lần: bảng có bốn loại, "Stroke", "6 px", "Fill shape"; Back: bảng đóng, còn màn vẽ; chạm "Text": ô nhập, ba phông, "44 pt", "Done"; "Done" khi chưa gõ: bảng đóng; ảnh `shape`, `text`, `text-closed` |
| Bàn phím không che ô nhập và "Done"; phông trên máy | Kiểm tra thủ công (máy thật: khác, bàn phím của hệ thống và phông hiển thị trên ART; Robolectric không có bàn phím) | Trên bản staging, máy Android 8 tới 10 và một máy Android 11 trở lên: chọn công cụ chữ, bàn phím mở, ô nhập và "Done" nằm trên bàn phím; gõ "Xin chào", đổi ba phông: "Marker" giống bút dạ, chữ có dấu không mất; "Done": chữ vào tranh, hoàn tác bỏ; kéo hình nhanh không khựng rõ |

Mỗi dòng "Kiểm tra thủ công" ghi nơi chạy.

**Ngoại lệ viết test trước:** khung của commit test (bước 3) gồm chuỗi, tag, enum, lớp dữ liệu, chữ ký mọi hàm mới, `FakeTextRasterizer`, tham số mới của `readyState`, và phần giao diện của hai bảng (`ShapeSheetBody`, `TextSheetBody`, `DoneButton`, `ChoiceChip`); thân phần vẽ hình, vẽ chữ, `commitPatch`, cử chỉ trên canvas, cài đặt và mở bảng của ViewModel, `prepareRedo` trong `applyStep` để vào commit code. Khi đó 9 test của `EditorShapeTextSheetTest` và hai test hàm thuần (`ShapesTest.shortDrag_tooShort_longDragNot`, `bounds_besideCanvas_empty`) qua ngay (giao diện là tài nguyên và khung, như T-024); 27 test còn lại đỏ đúng lý do (mục 4.1). Tệp kịch bản emulator (chạy ở `device-session` cuối phiên), tệp phông và giấy phép, thuộc tính của manifest, ảnh so sánh và `summary.md` của `design-compare.sh`.

Ghi ảnh chuẩn: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có sáu ảnh `tool-shape`, `tool-text` mới; ảnh khác đổi vì nhiễu thì trả bằng `git checkout -- <ảnh>`. Sau đó `scripts/design-compare.sh editor`, giữ bốn ảnh `tool-shape`, `tool-text` và bốn dòng của `summary.md`, trả các ảnh so sánh khác.

### 4.1. Chạy thử

- **Đã chạy thử:** 2026-12-11, toàn bộ plan trên nhánh `trial/T-025-hinh-chu` từ f93e89d (đẩy lên `origin/trial/T-025-hinh-chu`, tham khảo, không PR): 3bd7738 (test và khung, phần còn rỗng bật tắt bằng một cờ `SKELETON` chỉ có ở nhánh thử), sau đó code, sáu ảnh chuẩn, kịch bản emulator.
- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests '*ShapesTest' --tests '*TextStampTest' --tests '*EditorShapeTextTest' --tests '*EditorShapeTextSheetTest' --tests '*EditorCanvasGestureTest.shape*' --tests '*EditorCanvasGestureTest.text*' --tests '*EditorRouteTest.recreate_keepsShape*'` trên khung và trên code; `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --tests '*EditorScreenScreenshotTest' --rerun`; `scripts/device-scenario.py check app/src/deviceScenarios/T-025-hinh-va-chu.txt`; `scripts/check.sh`; `scripts/design-compare.sh editor`.
- **Kết quả:**
  - Trên khung (3bd7738): 39 test của lệnh đầu chạy, 27 đỏ đúng lý do (vd. `toolAgain_shape_...` "expected SHAPE but was null", `shape_dragDrawsOneStep_...` "inside, in the color chosen expected ff2f6fe0 but was 0", `TextStampTest.draw_marksPixelsInsideBoundsOnly_everyFont` "SPACE_GROTESK: ink inside its box", `shape_dragShowsShape_...` "the top edge shows under the finger ... was #ffffffff", `recreate_keepsShapeAndTextSettings_...` không thấy chip "Ellipse"); 12 qua ngay: 9 của `EditorShapeTextSheetTest` (giao diện là khung) và hai hàm thuần của `ShapesTest`, cộng `text_blankDone_onlyClosesSheet` trước khi thêm câu đối chứng "the sheet is open" (sau khi thêm thì đỏ). Sáu test ảnh chưa có ảnh chuẩn nên không đỏ trên khung (ảnh ghi ở bước code).
  - Trên code (77cd7b5): 39 test qua. Lần đầu hai test đỏ vì lỗi thật của code thử, đã sửa vào plan: làm lại `PatchStep` sau khi ảnh sau đã nén bị bỏ (thêm `prepareRedo`, mục 3.1 a); `shape_whileUndoRuns_waitsForIt` với một nét trên ô rỗng không chờ vì hoàn tác nét đầu không cần mở ảnh (test đổi sang hai nét như `EditorFillTest`). Một test bảng gọi `setContent` hai lần (sửa thành đổi `uiState`).
  - `scripts/check.sh` trên 77cd7b5 (khoảng 7 phút, 05:54 tới 06:01 UTC): "Cổng chất lượng: QUA", 3 889 test JVM, 0 lỗi (`./feature/editor` 448 = 403 của nhánh chính cộng 45), 201 ảnh (195 cộng 6), lint, bản staging, test script qua; `EditorUndoTest` và mọi test có sẵn của editor qua không sửa.
  - Đo: "BOING!" 44 pt (165 px) bằng Space Grotesk trên canvas 288 dp: khung chữ trên ảnh chuẩn khớp vị trí khung của thiết kế (ảnh so sánh); ba phông cho số điểm có mực khác nhau (dùng đúng tệp phông, kể cả Marker); 0 điểm mực ngoài `bounds` với cả ba phông. Ô nhập có focus chụp với đồng hồ dừng ở 1 000 ms: test ảnh không treo, mỗi lần ghi cho cùng ảnh.
  - Ghi ảnh chuẩn: lệnh ghi chỉ tạo sáu ảnh `tool-shape`, `tool-text` (`git status --short -- '*/src/test/screenshots/*'`). `scripts/design-compare.sh editor`: `tool-shape` sáng 5,2%, tối 7,9%; `tool-text` sáng 7,8%, tối 11,4% (dải quảng cáo native 72 dp và ba quả bóng của thiết kế không có trong ảnh chuẩn, như `tool-fill` 5,9%, 9,2%; vùng chạm 48 dp của ô màu cao hơn 36 dp); chỉ bốn dòng của `summary.md` đổi, ảnh so sánh khác không đổi (330dd90).
  - `scripts/device-scenario.py check app/src/deviceScenarios/T-025-hinh-va-chu.txt`: qua (lần đầu báo `enabled=` chỉ nhận `true`, bỏ dòng đó). Chưa chạy trên emulator.
  - Phông: tải `raw.githubusercontent.com/google/fonts/main/apache/permanentmarker/PermanentMarker-Regular.ttf` và `LICENSE.txt` được trên máy dev; `ResourcesCompat.getFont` biên dịch và chạy trên Robolectric `NATIVE`.
  - Phương án dự phòng ở mục 3.4 chưa cần dùng (chưa chạy trên CI Linux).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không quảng cáo, sự kiện, khóa DataStore, quyền hay thư viện. Phông là tệp tài nguyên trong `:feature:editor`. Câu hỏi 1: đặt phông ở `:core:designsystem` thì chạm điểm chặn 7 (module core); người duyệt coi tệp phông như SDK bên thứ ba thì chạm điểm chặn 2. Cả hai trường hợp đều giữ mức Cao, chỉ đổi `blocking_points`.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | Hai module: `:feature:editor` (3 tệp code mới, 8 tệp code sửa, 4 tệp test mới, 4 sửa, 6 ảnh chuẩn, phông, giấy phép) và một thuộc tính trong manifest của `:app`; đổi giao diện công khai của `EditorStep`, `EditorUiState.Ready`, `EditorSheetActions`, `EditorSheet`, `EditorViewModel` |
| B. Độ rõ của yêu cầu | 2 | Spec đã chốt, có thiết kế, câu 23 đã trả lời; nhưng nơi đặt phông "Marker", đơn vị "pt", màu bên trong của "Fill shape", năm ô màu của bảng "Text", số phận chữ chưa "Done" chưa có trong spec (câu hỏi 1 tới 5) và đổi cách làm hay ảnh nếu chọn phương án khác |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM trên ảnh thật; bàn phím che ô nhập và phông trên máy thật chỉ kiểm tay |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt`, `EditorSheets.kt`, `EditorCanvas.kt`, `EditorScreen.kt`, `EditorUiState.kt`, `EditorScreenScreenshotTest.kt`, `EditorRouteTest.kt`, `EditorCanvasGestureTest.kt` mà T-062, T-026 tới T-028 cũng sửa; đổi `applyStep` (làm lại đọc lại bước, nén lại sau làm lại) mà mọi bước dùng; `adjustResize` áp cho cả app |
| E. Độ mới của kỹ thuật | 2 | Lần đầu trong dự án: vẽ chữ bằng tệp phông vào ảnh của layer, ô nhập chữ trên bảng đáy với bàn phím và `imePadding`; API phổ biến, đã chạy thử, không thư viện mới (rà soát plan phiên bản 1 gợi ý có thể 3; AI giữ 2 vì không còn phần nhấc điểm ảnh theo đường khoanh, đã chuyển sang T-062) |
| **Tổng** | 10 | **Mức: Cao** (tổng từ 9): bắt buộc duyệt chéo |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `app/src/main/AndroidManifest.xml` (một thuộc tính của `MainActivity`); còn lại trong `:feature:editor`. Dùng mà không sửa: `CellPatch`, `UndoHistory`, `FrameContent.copyArea`, `EditorSlider`, `SwitchRow`, `Swatch`, phông của `:core:designsystem`. Không có gì đề xuất về dự án mẫu (dòng `adjustResize` có ích cho mọi app có ô nhập trên màn edge-to-edge: ghi vào mô tả PR để người cân nhắc đề xuất theo `docs/ops/from-app.md`).
- Plan T-024 (đã merge) ghi: T-025 đổi `EditorToolsTest`, `EditorRouteTest` (chọn vùng hết "Coming soon"). Sau khi tách, chọn vùng vẫn "Coming soon" tới T-062, nên plan này không đổi hai test đó; T-062 làm việc đó.
- Task khác có thể xung đột: T-062 (chọn vùng) dùng lại `PatchStep`, `commitPatch`, `prepareRedo`, cùng sửa `EditorViewModel.kt`, `EditorCanvas.kt`, `EditorSheets.kt`, `EditorScreen.kt`; phụ thuộc T-025 nên chạy sau. T-026 (menu "thêm", thước, đối xứng) sửa `EditorCanvas.kt`, `EditorSheets.kt`; thước và đối xứng chưa áp cho hình (hình không phải nét cọ), T-026 tự quyết. T-027 (layer) đổi `activeLayerId`: hình và chữ ghi vào layer đang vẽ qua cùng hàm. T-037 (camera) giữ dòng `ComingSoon` của `CAMERA`.
- `summary.md` và thư mục `design/review/`: plan này chỉ đổi bốn dòng `tool-shape`, `tool-text`; T-062 sẽ đổi hai dòng `tool-select`.
- Đề xuất thứ tự chạy: sau T-024 (đã merge); trước T-062, T-026, T-027, T-037. Không chạy cùng phiên với chúng trước ticket này.

## 7. Điều kiện dừng riêng

- Cần đổi `CellPatch.kt`, `UndoHistory.kt` hay `FrameContent.kt` để hoàn tác, làm lại hình và chữ chạy đúng: dừng (plan giữ chúng nguyên, chỉ thêm `prepareRedo` ở `EditorStep.kt`).
- Một test có sẵn của `EditorUndoTest` đỏ sau khi đổi `applyStep`: dừng, vì lịch sử của nét cọ đổi hành vi mà plan nói là giữ.

## 8. Câu hỏi cho người duyệt

1. **Phông "Marker" đóng gói ở đâu, có coi là SDK không.** Repo chỉ có Space Grotesk và Inter (ở `:core:designsystem`). Đề xuất của AI: Permanent Marker (Google Fonts, Apache License 2.0, 74 632 byte) ở `feature/editor/src/main/res/font/marker.ttf`, giấy phép ở `feature/editor/third_party/permanent-marker/LICENSE.txt`, không coi là SDK (tệp tài nguyên, không có code, không gửi gì ra ngoài). Phông này thiếu một số chữ có dấu tiếng Việt: Android vẽ ký tự thiếu bằng phông dự phòng của hệ thống (kiểm tay ở mục 4). Phương án khác: đặt ở `:core:designsystem` (chạm điểm chặn 7, phông thành của hệ thống thiết kế, ADR-0008), hay chọn phông bút dạ khác có đủ dấu tiếng Việt (người chọn tên phông).
2. **Đơn vị "pt" của "Size".** Spec ghi "thiết kế: 44 pt", không nói pt là gì. Đề xuất của AI: 1 pt = cạnh ngắn của canvas / 288 (canvas của thiết kế rộng 288 dp và vẽ chữ 44 pt cao 44 dp), nên chữ trông cùng cỡ ở mọi độ phân giải và tỉ lệ: 44 pt là 165 px trên 1080 × 1920; dải 12..120. Ảnh chuẩn `tool-text` khớp khung chữ của thiết kế với cách tính này. Phương án khác: 1 pt = 1 px của canvas (chữ 44 pt chỉ cao khoảng 12 dp trên màn, ảnh lệch thiết kế).
3. **"Fill shape".** Thiết kế không vẽ hình nào; spec nói "tô màu đang chọn bên trong". Đề xuất của AI: nét và bên trong cùng màu đang chọn (hình đặc một màu); "Line", "Arrow" bỏ qua công tắc. Phương án khác: nét giữ màu mực mặc định, bên trong màu đang chọn.
4. **Năm ô màu của bảng "Text"** có trên thiết kế mà spec không nói. Đề xuất của AI: giữ, là màu riêng của chữ (`#1A1C22`, `#2F6FE0`, `#FF5A5F`, `#3D6A00`, `#FFFFFF`), không đổi màu cọ, mặc định ô đầu. Phương án khác: bỏ, chữ dùng màu đang chọn như hình.
5. **Chữ chưa "Done".** Đề xuất của AI: Back, đổi công cụ hay mở bảng khác thì bỏ chữ (không ghi vào tranh); xoay máy hay hệ thống dừng app thì giữ chữ và vị trí (bảng mở lại với chữ cũ). Phương án khác: ghi chữ như bấm "Done" khi bảng đóng.
6. **Nơi tạo `TextRasterizer`.** Đề xuất của AI: `EditorRoute` tạo `AndroidTextRasterizer` bằng `remember(context)` và truyền vào `onTextDone`; canvas tạo một cái để vẽ khối chữ tạm; ViewModel không cầm `Context`, không đổi hàm tạo của ViewModel (10 test dựng nó). Phương án khác: tiêm `@ApplicationContext` qua Hilt vào một lớp cài đặt `TextRasterizer` (thêm `di/`, đổi hàm tạo của ViewModel và 10 chỗ dựng trong test).
7. **`adjustResize` cho cả app.** Không có nó, Android 8 tới 10 không báo chiều cao bàn phím cho Compose và bàn phím che ô nhập, "Done". Đề xuất của AI: thêm vào `MainActivity` (một dòng, các màn khác không dùng `imePadding` nên không đổi). Phương án khác: không thêm, chấp nhận che trên Android 8 tới 10.

Câu hỏi của plan phiên bản 1 không còn áp dụng: cách khoanh và thanh thao tác (thuộc T-062), tách ticket (đã quyết), `token_estimate` (cỡ M, 23,3M).

### Rà soát độc lập của plan phiên bản 1 (PR #97) được xử lý thế nào

- Chặn 1 (mô hình hoàn tác của vùng nổi): chuyển sang T-062; ticket T-062 ghi plan của nó phải trả lời điểm này.
- Nên sửa 2 (thanh thao tác), 5 (lưu khi đang có vùng nổi): thuộc T-062.
- Nên sửa 3 (đơn vị pt): theo đề xuất của rà soát, câu hỏi 2 còn chờ người.
- Nên sửa 4 (`CellPatch.capture` không ném lỗi): theo mẫu T-061, `pushStep` xóa lịch sử; dùng `areaCopyFails` có sẵn, bỏ `patchFails`.
- Nên sửa 6 (con trỏ nhấp nháy trong ảnh chuẩn): chụp bằng `runComposeUiTest` với đồng hồ dừng.
- Nên sửa 7 (bàn phím không kiểm được trên Robolectric, `adjustResize`): chuyển sang kiểm tay ở máy thật; manifest vào mục 3.2, câu hỏi 7.
- Nên sửa 8 (giấy phép phông): `third_party/permanent-marker/LICENSE.txt` vào mục 3.2.
- Nên sửa 9 (khóa `pointerInput`, `Typeface` của canvas): `draft` qua `rememberUpdatedState`; canvas có `AndroidTextRasterizer` riêng.
- Nên sửa 10 (tách): đã tách.
- Ghi chú: màu `#1A1C22` và bốn màu kia, ô 36 dp trong vùng chạm 48: dùng; bảng "Text" không có nút đóng: theo; khôi phục bảng `TEXT` sau khi hệ thống dừng app: giữ chữ và vị trí; vì sao hình, chữ tính nét đầu mà tô không: mục 2; điểm E: mục 5.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện
