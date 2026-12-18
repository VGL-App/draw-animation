---
ticket: T-062
title: Chọn vùng và thanh thao tác
status: approved               # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 25.8M        # trung vị cỡ M của scripts/token-usage.py estimate (21 task); chạy thử 34 file, 33 test mới, nhỏ hơn T-025
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer: Nhật # bắt buộc khi risk_level là high
approved_at: 2026-12-18
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-062: CHỌN VÙNG VÀ THANH THAO TÁC

## 1. Tóm tắt

Công cụ chọn vùng hết "Coming soon": kéo một ngón khoanh tự do một vùng của layer đang vẽ, nhấc ngón thì phần có nét trong đường khoanh được "nhấc" thành vùng chọn, có khung nét đứt `secondary` với bốn tay nắm 10 dp, và thanh thao tác nổi ở đáy vùng làm việc, đè đáy canvas như thiết kế: "Move", "Resize", "Rotate" (chọn việc của cú kéo), "Flip", "Duplicate", "Delete". Mỗi thao tác là một bước hoàn tác `PatchStep` (ảnh trước, ảnh sau của khung chữ nhật mà thao tác đổi, nén như T-061) và chỉ đổi phần trong vùng chọn.

Lời giải cho điểm chặn của rà soát plan T-025 phiên bản 1 (PR #97, mục 8): **ô của layer luôn giữ đúng điều người dùng thấy**. Vùng chọn nằm ngoài lịch sử và ngoài dự án, chỉ ở `EditorUiState.Ready.selection` của ViewModel: nó giữ điểm ảnh đã nhấc và "phần dưới" (ô không có điểm ảnh đó, trong khung đang phủ), để mỗi thao tác đặt lại phần dưới rồi vẽ điểm ảnh ở chỗ mới, ngay trong ô. Vì thế: nhấc và kết thúc vùng chọn không đổi điểm ảnh nào, không là bước; hoàn tác, làm lại chỉ gặp `PatchStep` như hình, chữ (kết thúc vùng chọn trước rồi chạy bước); lưu theo giờ, Back, đổi khung, hệ thống dừng app đều ghi đúng ô đang thấy, không bao giờ có lỗ. Không sửa `UndoHistory`, `EditorStep`, `CellPatch`, `PatchStep`, `applyStep`.

Plan viết trên nhánh chính 06cb2ae. Đã chạy thử toàn bộ (mục 4.1): code, test và ảnh ở nhánh tham chiếu `origin/trial/T-062-chon-vung`. Rủi ro Cao, tổng 9 (mục 5): cần duyệt chéo.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-5, tiêu chí 1 | Khi chọn công cụ chọn vùng và khoanh một vùng thì thanh thao tác nổi hiện cạnh vùng chọn với di chuyển, đổi cỡ, xoay, lật, chép, xóa; mỗi thao tác chỉ đổi phần trong vùng chọn | Chọn công cụ (biểu tượng `lasso_select`), kéo một ngón vẽ đường khoanh nét đứt; nhấc ngón thì đường tự khép, điểm ảnh của layer đang vẽ nằm trong đường (mặt nạ cứng, không khử răng cưa) được nhấc; vùng không có nét thì không có vùng chọn. Khung nét đứt là khung chữ nhật bao đường khoanh (thiết kế vẽ khung chữ nhật); đổi cỡ, xoay thì khung đổi theo. Thanh 296 × 48 dp, giữa theo chiều ngang, cách đáy vùng làm việc 16 dp (thiết kế: y 687..735, đè đáy canvas 23 dp; spec ghi "cạnh vùng chọn", thiết kế đặt cố định, plan theo thiết kế). "Move" (mặc định), "Resize", "Rotate" chọn việc của cú kéo bắt đầu trong khung: dời; đổi cỡ theo tỉ lệ khoảng cách tới tâm (giữ tỉ lệ, 0,05 tới 20 lần); xoay theo góc quanh tâm. Kéo bắt đầu ở một góc (trong 24 dp) luôn đổi cỡ. "Flip" lật trái phải, "Duplicate" để nguyên bản đang có trong tranh và nhấc một bản chép lệch 16 px xuống phải, "Delete" bỏ điểm ảnh đã nhấc khỏi tranh và kết thúc vùng chọn. Chạm (dưới 8 dp) ngoài khung (cách mép khung từ 24 dp trở ra; sát mép hơn thì tính là trong khung, mục 3.1 a), chạm lại công cụ chọn vùng, đổi công cụ, đổi khung, Back, hoàn tác, làm lại: vùng chọn kết thúc, điểm ảnh nằm nguyên chỗ đang thấy. Kéo ngoài khung: vùng cũ kết thúc, khoanh vùng mới. Mỗi thao tác chỉ đổi khung chữ nhật hợp của chỗ cũ và chỗ mới; ngoài phần điểm ảnh đã nhấc, ô giữ nguyên (kể cả nét nằm dưới chỗ vùng chọn đi qua) |
| KB-11, tiêu chí 1 | Khi bấm hoàn tác thì thao tác gần nhất bị bỏ, kể cả ... biến đổi vùng chọn | Mỗi lần dời, đổi cỡ, xoay, lật, chép, xóa là đúng một bước; hoàn tác trả đúng từng điểm ảnh, làm lại cho đúng ảnh sau. Nhấc vùng không là bước (không đổi điểm ảnh). Hoàn tác, làm lại khi vùng chọn đang mở: vùng chọn kết thúc trước (không đổi điểm ảnh), rồi bước chạy như mọi bước; làm lại không nhấc lại vùng (câu hỏi 2) |
| KB-11, tiêu chí 2 | Làm lại thao tác vừa hoàn tác; có thao tác mới thì làm lại không còn | Như mọi `PatchStep` (T-021, T-025) |
| KB-16 (lưu) | Tự lưu không mất nét | Lưu theo giờ, khi ra nền, Back, Export, `onCleared` khi vùng chọn đang mở ghi đúng ô đang thấy (điểm ảnh ở chỗ mới, chỗ cũ trống), không có lỗ; lưu không kết thúc vùng chọn |
| KB-1, tiêu chí 5 | Màn 360 × 640 | Thanh 296 dp vừa khung 360 dp, không bị cắt, nằm trên dòng thời gian |
| KB-1, trường hợp đặc biệt | Xoay máy, hệ thống dừng app | Xoay máy: ViewModel còn, vùng chọn còn. Hệ thống dừng app: vùng chọn mất (không giữ trong `SavedStateHandle`, ảnh lớn), ô đã ghi đúng điều đang thấy nên không mất gì |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_tool-select_light`, `EditorScreen_tool-select_dark`. Số liệu lấy từ `design/context/EditorScreen_tool-select_light.md` (khung "SelectionActions" 296 × 48 tại 58,687, bo 999, nền `surfaceContainerHigh`, lề trái phải 4; sáu nút 48 dp `open_with`, `aspect_ratio`, `rotate_right`, `flip`, `content_copy`, `delete` màu `onSurface`; "Selection" 84 × 84 viền `secondary` 1,5; bốn "Handle" 10 × 10 nền trắng viền `secondary` 2).

ADR liên quan: ADR-0001 (chỉ `:feature:editor`), ADR-0019 (log không ghi tọa độ, cỡ, góc), ADR-0020 (thiết kế, ảnh chuẩn), ADR-0029, ADR-0031 (test có sẵn viết lại ở mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

Mọi thứ nằm trong `:feature:editor`, theo mẫu hình và chữ của T-025. Code chép được từ đầu nhánh tham chiếu `origin/trial/T-062-chon-vung` (test viết trước ở 2f1465a; code, ảnh, kịch bản và `small_barBesideToolbar_whole` ở caa3b13; sửa theo rà soát plan: test viết trước ở 707ecab, code ở e507f92); phiên vẫn làm theo bước 3 của `auto-run.md`. Không chép ảnh chuẩn `src/test/screenshots/*` hay `_compare.png` từ nhánh thử (vẽ trên macOS): phiên tự ghi trên máy của phiên. Nhánh thử không có tệp nhị phân khác ngoài ảnh (biểu tượng là XML).

**(a) Vùng chọn (`drawing/Selection.kt`, mới).**

- `enum class SelectionMode { MOVE, RESIZE, ROTATE }`, `enum class SelectionGrip { INSIDE, CORNER }`, `data class SelectionTransform(dx, dy, scale = 1, degrees = 0, flipped = false)`.
- `class FloatingSelection(frameId, layerId, source: Rect, pixels: Bitmap, under: Bitmap?, underRect: Rect)`: `pixels` là điểm ảnh đã nhấc (cỡ `source`, ngoài đường khoanh trong suốt), không bao giờ đổi, nên xoay hay đổi cỡ nhiều lần không mờ dần; `under` là ô không có `pixels`, trong `underRect` (chỗ `pixels` đang phủ, cắt vào canvas); `transform` (đọc được, chỉ `place` đổi). `matrix(t)`: dời tâm `source` về gốc, lật (`scale` âm theo x), co giãn, xoay, dời về tâm cộng (`dx`, `dy`). `center(t)`, `corners(t)` (bốn góc khung sau biến đổi), `covered(t, w, h)` (khung bao làm tròn ra, nới 1 px cho lọc song tuyến, cắt vào canvas), `hit(x, y, slop)` (góc trong `slop`, hay trong khung theo ma trận nghịch), `drawPixels(canvas, t)` (lọc song tuyến), `drawPreview(canvas, t)` (vẽ `under` bằng `SRC` rồi `pixels` ở `t`, cho lớp xem trước khi kéo), `internal place(cell, image, to, keepOld, w, h, copyArea)`: đặt lại `under` vào ô (trừ khi `keepOld`), chép phần dưới mới bằng `copyArea` (thiếu bộ nhớ: vẽ lại `pixels` ở chỗ cũ, ô như trước, trả `false`), vẽ `pixels` ở `to`, `cell.edited = true`.
- `pixels` và `under` cố ý không `recycle`: Compose có thể còn vẽ khung hình cũ một lần (như ảnh của `FrameContent`); hết tham chiếu thì GC thu.
- `fun FrameContent.liftSelection(layerId, lasso: List<PointF>): FloatingSelection?`: khép `Path`; `source` là khung bao làm tròn ra, cắt vào canvas; `null` khi dưới 3 điểm, `source` dưới 2 × 2, ô không có ảnh, trong đường không có điểm ảnh nào alpha khác 0. Thiếu bộ nhớ (`copyArea`, `createBitmap` ném `OutOfMemoryError`, `copy` trả `null`): ném `OutOfMemoryError` cho ViewModel, để log "no memory" tách khỏi "nothing lifted". Chép `source` một lần (`copyArea`); `pixels` = đường tô đặc không khử răng cưa rồi chép vùng bằng `SRC_IN`; `under` = bản chép rồi xóa đường bằng `CLEAR` (cùng `Paint` không khử răng cưa, nên hai ảnh bù nhau đúng từng điểm). Không đổi ô.
- `sealed interface SelectionChange { data class Changed(step: PatchStep); data object NoMemory; data object Unchanged }`. `moveSelection(sel, to, label)`, `copySelection(sel, label)` (`keepOld`, `to` lệch `COPY_OFFSET_PX` = 16), `deleteSelection(sel, label)` (`to = null`) trả `SelectionChange`: hàm chung chụp `CellPatch` trước của khung hợp (chỗ cũ, trừ khi chép, và chỗ mới), gọi `place`, chụp sau, trả `Changed(PatchStep(frameId, layerId, label, before, after))` của T-025; `NoMemory` khi `place` thiếu bộ nhớ; `Unchanged` khi khung hợp rỗng (vùng chọn nằm hẳn ngoài canvas cả trước lẫn sau; `transform` vẫn theo ngón qua `internal follow(to)`, để kéo về lại được), khi khung khác hay ô không còn. Bộ nhớ thiếu khi chụp patch: patch `lost` như T-061 (`pushStep` xóa lịch sử).
- `fun dragTransform(start, center, mode, from, to)`: thuần, dùng chung cho xem trước trên canvas và ViewModel. `MOVE` cộng độ dời, rồi làm tròn `dx`, `dy` tới điểm ảnh nguyên khi `scale == 1` và `degrees == 0` (lật vẫn ở điểm ảnh nguyên), để nét cứng không nhòe mép ngay lần dời đầu; đã co giãn hay xoay thì giữ phần lẻ. `RESIZE` nhân `scale` với tỉ lệ khoảng cách tới tâm (ngón sát tâm dưới 1 px thì không đổi), kẹp 0,05..20; `ROTATE` cộng góc `atan2`.
- `hit(x, y, slop)` với `slop` 24 dp: góc trong `slop` là `CORNER`; trong khung, hay ngoài khung nhưng cách mép dưới `slop`, là `INSIDE`. Nghĩa là chạm sát ngoài khung dưới 24 dp không kết thúc vùng chọn (vùng chạm 48 dp cho cả khung nhỏ); chạm xa hơn mới kết thúc.

**(b) Vùng chọn sống ở đâu, và hoàn tác.** Đây là phần trả lời điểm chặn của rà soát PR #97.

- `EditorToolSettings.kt`: `data class SelectionUi(floating: FloatingSelection, mode: SelectionMode = MOVE)`. `EditorUiState.Ready` thêm `selection: SelectionUi? = null`. `floating` đổi tại chỗ như `FrameContent`; mỗi thao tác tăng `revision` qua `pushStep`.
- Ô luôn là điều người dùng thấy (điểm ảnh đã nhấc vẽ sẵn trong ô ở `transform` hiện tại). Hệ quả, đã chạy thử:
  - Nhấc: không đổi điểm ảnh, không bước, `cell.edited` không đổi (`EditorSelectionTest.lasso_liftsA_cellUnchanged_noStep`).
  - Kết thúc (chạm ngoài, chạm lại công cụ, đổi công cụ, đổi khung, Back, hoàn tác, làm lại, khoanh vùng mới, "Delete"): chỉ bỏ `selection`, không đổi điểm ảnh, không bước (`selectionEnds_withoutChangingPixels`).
  - Thao tác: một `PatchStep` qua `pushStep`, `markUnsaved`, `packLater` như hình (`eachOperation_isOneUndoStep_undoRedoExact`). Không gọi `markFirstStrokeOnce` (thao tác dời nét đã có, như tô không tính, plan T-024).
  - Hoàn tác, làm lại: `enqueueHistory` gọi `endSelection()` trước khi xếp việc, khi có gì để chạy; `applyStep` không đổi. Bước của vùng chọn là `PatchStep` nên hoàn tác ở khung khác, sau khi nén, sau khi đã lưu đều như hình (T-025). Vùng chọn không quay lại khi hoàn tác, làm lại (câu hỏi 2: muốn giữ vùng chọn thì bước phải mang `under` của từng chỗ, nặng hơn nhiều).
  - Lưu theo giờ, ra nền, Back, Export, `onCleared`: không cần làm gì; `takeEdited` chép ô đang thấy (`timerSave_whileLifted_writesWhatIsSeen_selectionStays`). Lưu không kết thúc vùng chọn: `under` vẫn đúng vì không thao tác nào khác đổi ô trong lúc vùng chọn mở (chỉ công cụ chọn vùng vẽ được; đổi công cụ kết thúc vùng chọn; tô, nét, hình chờ `historyJob` như cũ).
  - Đổi khung (`goToFrame`): `selection = null` trong cùng lần gán trạng thái; `keepStrokes` nén ô đúng như đang thấy.
- `EditorViewModel` (hàm mới, đều qua `afterHistory` như `onShape` để chờ hoàn tác, làm lại đang chạy): `onLasso(frameId, points)` (bỏ qua khi khác công cụ, khung, đang hút màu; kết thúc vùng cũ; `liftSelection(activeLayerId, ...)`; log info "Select: lifted" hay "Select: nothing lifted"), `onSelectionDrag(frameId, grip, from, to)` (góc thì `RESIZE`, không thì `mode`; nhãn `select_move` / `select_resize` / `select_rotate`), `onSelectionModeChange(mode)` (log info "Select mode: <MODE>"), `onSelectionFlip()` (`select_flip`), `onSelectionCopy()` (`select_copy`), `onSelectionDelete()` (`select_delete`, kết thúc vùng chọn), `onSelectionEnd()`; `endSelection()` riêng (log info "Select: ended"). Thao tác log debug "Select: <OP>"; `NoMemory` của thao tác và `OutOfMemoryError` khi nhấc log warn "Select: no memory"; `Unchanged` không bước, không log warn; "Delete" luôn kết thúc vùng chọn, kể cả khi `Unchanged`. Không log tọa độ, cỡ, góc (ADR-0019). Thêm `endSelection()` vào `onToolClick`, `onToolAgain(SELECT)` (thay `ComingSoon`; chỉ `CAMERA` còn "Coming soon"), `enqueueHistory`, `goToFrame`.
- **Điểm nối với T-027** (chạy trước; plan ở `origin/claude/plan-T-027-layer-1-den-5`). Khi T-027 đã merge, phiên thêm: `endSelection()` ở đầu `onLayerSelect`, `onLayerVisibilityToggle`, `onLayerAdd` và `onLayerMove` (đổi layer đang chọn, ẩn layer, thêm layer mới thành layer đang chọn, đổi thứ tự: vùng chọn kết thúc, không đổi điểm ảnh); `commitLasso` trả sớm khi `!current.activeLayerVisible` (như nét, tô, hình của T-027), log debug "Select: layer hidden". Hoàn tác `AddLayerStep` của T-027 đi qua `enqueueHistory` nên đã kết thúc vùng chọn. Xem trước lúc kéo vẽ vào `floating.layerId`, không vào `state.activeLayerId` (đã làm trên nhánh thử). Test (chỉ thêm khi T-027 đã merge; T-027 dừng thì bỏ cả hai test và phần nối này, ghi ở nhật ký): `EditorSelectionTest.layerChange_endsSelection_cellUnchanged` (`sampleLayersProject()` của T-027; nhấc A trên layer đang chọn, dời; với từng đường `onLayerSelect(<layer khác>)`, `onLayerVisibilityToggle(<layer đang chọn>)`, `onLayerAdd("Layer 5")`, `onLayerMove(<layer đang chọn>, 0)`: `selection` hết, điểm ảnh của ô đó như trước; `canUndo` như trước, trừ `onLayerAdd` đẩy bước của T-027) và `hiddenLayer_lassoLiftsNothing` (ẩn layer đang chọn, khoanh quanh A: `selection` rỗng, log "Select: layer hidden"; đối chứng: hiện lại thì nhấc được).
- Không thêm khóa `SavedStateHandle`, DataStore, Remote Config, sự kiện phân tích.

**(c) Giao diện.**

- `EditorCanvas.kt`: tham số `onLasso`, `onSelectionDrag`, `onSelectionEnd`; `selecting = !picking && tool == SELECT` vào `drawEnabled`. `selection` đọc qua `rememberUpdatedState`, không làm khóa `pointerInput` (nên sửa 9 của PR #97: khóa đổi thì hủy cú kéo). Nhấc ngón: hàm thuần `endSelecting(points, floating, tapSlop, handleSlop, onLasso, onDrag, onEnd)` (bắt đầu trong khung hay góc: kéo thì `onDrag`, chạm thì không làm gì; ngoài khung: chạm thì `onEnd`, kéo thì `onLasso`; chưa có vùng: kéo thì `onLasso`). Ngưỡng theo dp đổi ra điểm ảnh canvas qua `viewport.scale`: chạm dưới 8 dp, góc trong 24 dp. Trong lúc kéo: kéo vùng chọn thì `drawFrame` gọi `frame.draw(canvas, floating.layerId, live, eraseAll, activeOverlay = { floating.drawPreview(it, t) })` với `t = dragTransform(...)` (layer của vùng chọn, không phải `activeLayerId`) (điểm ảnh đi theo ngón, chỗ cũ hiện phần dưới, không đổi ô); kéo khoanh thì vẽ đường nét đứt. Khung nét đứt 1,5 dp `secondary` qua `corners(t)` (dùng lại `TextBoxLine`, `TextBoxDash` của T-025), bốn tay nắm 10 dp nền trắng, viền 2 dp `secondary` nằm trong tay nắm.
- `drawing/FrameContent.kt`: `draw(canvas, activeLayer, live, eraseAll = false, activeOverlay: ((Canvas) -> Unit)? = null)`: có `activeOverlay` và layer đang vẽ hiện thì vẽ layer đó trong một `saveLayer` riêng rồi gọi `activeOverlay` trong đó (như `drawErasing`), để `SRC` của `drawPreview` chỉ thay điểm ảnh của layer đang vẽ, các layer trên dưới vẫn hiện. Không có `activeOverlay` thì như cũ.
- `EditorSelectionBar.kt` (mới): `enum class SelectionAction(icon, label, mode?) { MOVE, RESIZE, ROTATE, FLIP, COPY, DELETE }`; `EditorSelectionBar(selection, actions, modifier)`: `Row` bo tròn, nền `surfaceContainerHigh`, lề ngang `Spacing.xs`, sáu ô `TouchTarget` (48 dp) bo tròn, tag `EditorTestTags.selectionAction(action)`; ba nút chế độ `selectable` (`Role.RadioButton`), nút đang chọn nền `primaryContainer`, biểu tượng `onPrimaryContainer` (câu hỏi 1); ba nút còn lại `clickable` (`Role.Button`); biểu tượng `onSurface`, mô tả từ chuỗi.
- `EditorWorkspace.kt`: truyền ba hàm vào `EditorCanvas`; `selection != null` thì đặt `EditorSelectionBar` sau canvas (nhận chạm riêng), `Alignment.BottomStart`, `padding(start = barStart, bottom = Spacing.md)` với `barStart = max((rộng − SelectionBarWidth) / 2, ToolbarStartMargin + ToolbarWidth)`, `SelectionBarWidth = TouchTarget × 6 + Spacing.xs × 2` (296 dp). Khung thiết kế 411 dp: 58 dp, đúng thiết kế (giữa là 57,5); khung 360 dp: 58 dp thay vì 32, để thanh công cụ (vẽ sau, nằm trên) không che nút "Move" (chạy thử, mục 4.1); mép phải 354 dp.
- `EditorSheets.kt`: `EditorSheetActions` thêm `onLasso`, `onSelectionDrag`, `onSelectionModeChange`, `onSelectionFlip`, `onSelectionCopy`, `onSelectionDelete`, `onSelectionEnd`, mặc định rỗng.
- `EditorScreen.kt`: `EditorRoute` nối bảy hàm; thêm `BackHandler(enabled = selection != null) { onSelectionEnd() }` ngay sau `BackHandler` của Back (bảng mở và ống hút màu đăng ký sau nên thắng); `EditorTestTags.SELECTION_BAR`, `selectionAction(action)`.
- Biểu tượng (Material Symbols Rounded, Apache 2.0, cùng nguồn `fonts.gstatic.com/s/i/short-term/release/materialsymbolsrounded/<tên>/default/24px.svg` và cùng dạng `<group android:translateY="960">` như các `ic_editor_*` có sẵn): `ic_editor_open_with.xml`, `ic_editor_aspect_ratio.xml`, `ic_editor_rotate_right.xml`, `ic_editor_flip.xml`, `ic_editor_content_copy.xml`, `ic_editor_delete.xml`. Phiên chép `pathData` từ nhánh thử (tệp XML, đã có trong commit code), không tải lại.
- Chuỗi (`values/`, `values-vi/`): `editor_selection_move` "Move" / "Di chuyển", `editor_selection_resize` "Resize" / "Đổi cỡ", `editor_selection_rotate` "Rotate" / "Xoay", `editor_selection_flip` "Flip" / "Lật", `editor_selection_copy` "Duplicate" / "Nhân bản", `editor_selection_delete` "Delete" / "Xóa". Không chuỗi nào đi cùng số.
- Không có cờ mới: công cụ đi chung `feature_editor_enabled`.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Selection.kt` | Mục 3.1 (a) |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSelectionBar.kt` | `SelectionAction`, `EditorSelectionBar` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | Tham số `activeOverlay` của `draw` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `SelectionUi` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.selection` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Mục 3.1 (b) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Cử chỉ, xem trước, khung và tay nắm, `endSelecting` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Đặt thanh, truyền hàm |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Bảy hàm mới của `EditorSheetActions` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối hàm, `BackHandler`, tag |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 6 chuỗi |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | 6 chuỗi dịch |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_open_with.xml` | Biểu tượng "Move" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_aspect_ratio.xml` | Biểu tượng "Resize" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_rotate_right.xml` | Biểu tượng "Rotate" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_content_copy.xml` | Biểu tượng "Duplicate" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_delete.xml` | Biểu tượng "Delete" |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/SelectionTest.kt` | Nhấc, thao tác, hoàn tác trên ảnh thật (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSelectionTest.kt` | ViewModel của vùng chọn (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSelectionBarTest.kt` | Thanh, khung, tay nắm trên `EditorScreen` (mục 4) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository.packedImages`: bản chép ảnh mỗi lần `pack` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvasGestureTest.kt` | Danh sách `lassos`, `selectionDrags`, `selectionEnds`; hai test (mục 4) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Viết lại một test (mục 3.5), thêm `selection_lassoShowsBar_backEndsItFirst` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorToolsTest.kt` | Viết lại một đoạn (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorShapeTextTest.kt` | Viết lại một test (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Ba test ảnh, tham số `selection` của `Screen` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-select_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-select_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tool-select_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Sửa | `app/src/deviceScenarios/T-025-hinh-va-chu.txt` | Nối bước công cụ chọn vùng (mục 4) |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-select_light_compare.png` | Ảnh so sánh của `scripts/design-compare.sh editor` |
| Tạo | `docs/features/editor/design/review/EditorScreen_tool-select_dark_compare.png` | Như trên |
| Sửa | `docs/features/editor/design/review/summary.md` | Hai dòng `tool-select` |

Biểu tượng "Flip" `feature/editor/src/main/res/drawable/ic_editor_flip.xml` không có trong bảng: T-026 (chạy trước) tạo tệp này, cùng biểu tượng `flip` của Material Symbols Rounded (hai bản `pathData` cùng hình, khác cách ghi đường cong); plan này dùng lại, không sửa. Điểm nối: T-026 dừng hay tệp chưa có khi T-062 bắt đầu thì phiên tạo tệp này như nhánh thử (caa3b13), phần ngoài mục 3.2 theo ADR-0029 (mục 6).

Không sửa `UndoHistory.kt`, `EditorStep.kt`, `CellPatch.kt`, `PatchStep.kt`, `EditorRepository.kt`, `DefaultEditorRepository.kt`. `design-compare.sh` vẽ lại cả `review/`: phiên trả mọi ảnh `_compare.png` khác bằng `git checkout -- <ảnh>` và chỉ giữ hai dòng `tool-select` của `summary.md` (như T-025).

Nơi khác đọc các file bị đổi: `grep -rn "EditorScreen_tool-select" scripts/ .github/ */src/test` chỉ thấy test ảnh của plan này (sau khi thêm); `scripts/design-compare.sh editor` so ảnh cùng tên. `FrameContent.draw` được gọi ở `EditorCanvas.kt` và test của nó (`FrameContentTest`, `StrokeStepTest`, `EraseAllTest`, ...) với bốn tham số đầu: tham số mới có mặc định, không đổi. Tệp kịch bản được `scripts/device-session.sh` đọc cuối phiên. Bốn nơi khác có chữ `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` là chương trình ghi ra chính tệp này (plan không sửa, chỉ chạy); `scripts/device-session.sh` và `.github/workflows/device-session.yml` nói tới `summary.md` của thư mục phiên thử, một tệp khác cùng tên; `scripts/tests/run.sh` kiểm các script đó trên dữ liệu thử của riêng nó.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ riêng; đi chung `feature_editor_enabled` (spec mục 8).
- Quảng cáo: Không chạm (thanh thao tác không có vị trí quảng cáo).
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. Không thêm: `CAMERA` (plan chỉ nhắc `EditorTool.CAMERA`, camera ảo của T-037).
- **Thư viện và SDK:** Không thêm. `android.graphics.Path`, `Matrix`, `Canvas.saveLayer`, `PorterDuffXfermode` (khung Android); Compose, Material 3 có sẵn trên classpath của `:feature:editor`. Biểu tượng là tài nguyên XML (Material Symbols, Apache 2.0, như các biểu tượng có sẵn).

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** độ mượt của xem trước bằng `saveLayer` khi kéo vùng lớn trên máy thật (1080 × 1920, mỗi khung hình vẽ lại layer của vùng chọn trong một lớp cỡ cả canvas). JVM không đo được điều này; trên JVM xem trước đã đúng (mục 4.1).
- **Điều kiện chuyển:** không có trong phiên: phiên không chuyển phương án vì độ mượt, vì không có cách đo tự động. Nếu bước kiểm tay trên máy thật (mục 4) thấy khựng rõ, người mở ticket theo sau, không sửa trong task này. Hướng cho ticket đó: kẹp `saveLayer` vào `underRect ∪ covered(shown)` thay vì cả canvas (phần ngoài khung vẽ như thường), hoặc trong lúc kéo chỉ vẽ khung nét đứt ở chỗ mới. Plan không làm sẵn kẹp `saveLayer`: không đo được lợi trên JVM, và thêm một tham số khung cho `FrameContent.draw` mà T-027 cũng sửa.
- **Cách làm thay:** Không có trong phiên (xem trên).

- **Tệp dùng chung `ic_editor_flip.xml`:** T-062 dùng tệp do T-026 tạo. Điều kiện chuyển: T-026 dừng hay chưa merge khi T-062 chạy (tệp không có trên nhánh chính). Cách làm thay: tạo `feature/editor/src/main/res/drawable/ic_editor_flip.xml` như nhánh thử `trial/T-062-chon-vung` (caa3b13, `git show`), ghi vào nhật ký là phần ngoài mục 3.2 theo plan; không phải điều kiện dừng.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` (cuối mục) liệt kê test có sẵn. Các hành vi đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm lại công cụ chọn vùng gửi `ComingSoon` | Chạm lại công cụ chọn vùng kết thúc vùng chọn (nếu có), không gửi gì; chỉ `CAMERA` còn "Coming soon" | `EditorToolsTest.toolAgain_opensBrushSheet_otherToolsComingSoon` (đoạn cuối dùng `SELECT`) | Viết lại tại chỗ (ADR-0031; ý định: "công cụ chưa có bảng gửi Coming soon, chọn công cụ khác đóng bảng"): `EditorTool.SELECT` thành `EditorTool.CAMERA` ở `onToolClick`, `onToolAgain`; giữ `assertNull(sheet)` và `assertEquals(listOf(EditorEffect.ComingSoon), effects)`; chú thích "the camera tool has none yet (T-037)". Đối chứng: `EditorSelectionTest.selectionEnds_withoutChangingPixels` khẳng định `ComingSoon !in effects` sau `onToolAgain(SELECT)` |
| Như trên | Như trên | `EditorShapeTextTest.toolAgain_shape_opensShapeSheet_selectStillComingSoon` | Viết lại dưới tên mới `toolAgain_shape_opensShapeSheet_cameraStillComingSoon`: `SELECT` thành `CAMERA` ở hai dòng cuối, giữ `assertEquals(listOf(EditorEffect.ComingSoon), effects)` |
| Như trên, qua màn thật | Như trên | `EditorRouteTest.toolAgain_notBuiltTool_showsComingSoon` (chạm `SELECT` hai lần) | Viết lại tại chỗ, cùng tên: chạm `EditorTool.CAMERA` hai lần, `assertMessageAfter("Coming soon")`, `assertTrue(!exists(SHEET))` giữ nguyên |
| Một ngón với công cụ chọn vùng không làm gì | Khoanh, kéo, chạm theo mục 3.1 (c); vẫn không có nét | `EditorCanvasGestureTest.otherTool_movesButDoesNotDraw` (dùng `EditorTool.FILL`) | Giữ: công cụ trong test là tô |
| `FrameContent.draw` bốn tham số | Thêm `activeOverlay` có mặc định `null` | `FrameContentTest`, `StrokeStepTest`, `EraseAllTest` gọi `draw` | Giữ: không truyền `activeOverlay` thì như cũ |
| `onToolClick`, `onFrameClick`, `onUndoClick`, `onRedoClick`, Back không biết vùng chọn | Kết thúc vùng chọn trước, không đổi điểm ảnh | `EditorUndoTest`, `EditorRouteTest.back_*`, `EditorToolsTest` | Giữ: không có vùng chọn thì như cũ |
| `EditorUiState.Ready`, `EditorSheetActions` có thêm trường | Trường mới có mặc định | Mọi test dựng chúng | Giữ |

Kết quả `scripts/existing-tests.py` (8 file Kotlin sửa của mục 3.2): 993 test dùng tên hay tag của các file đó; 14 ở nhóm "Cần xem trước", 130 ở nhóm "Nên xem". "Cần xem trước": 11 test ngoài editor (`CollapsibleNativeAdTest`, `NativeAdCardTest`, `RewardedActionTest`, `WatermarkPainterTest` bốn test, `OnboardingScreenTest`, `ProjectMenuTest`, `RestoreDialogTest`, `SettingsScreenTest`) khớp chỉ vì tên chung `draw`, không dùng `FrameContent.draw`: không đổi. Ba của editor: `DefaultEditorRepositoryTest.pack_encodesPngAndRecycles` (`takeEdited`, plan không sửa), `EditorScreenScreenshotTest.toolText_small` (bảng "Text", không có vùng chọn), `EditorShapeTextSheetTest.done_textIsPrimary_onDrawnWindow` (màu "Done"): giữ nguyên, đã qua trên nhánh thử. "Nên xem" của editor (`EditorUndoTest` 27, `EditorShapeTextTest` 15, `EditorViewModelTest` 12, `EditorFillTest` 8, `EditorEraserColorTest`, `EditorProBrushesTest`, `EditorToolsTest` mỗi lớp 4, `EditorAutosaveTest`, `EditorCanvasGestureTest`) dùng `onToolClick`, `onFrameClick`, `onUndoClick`, `draw` khi không có vùng chọn: `endSelection()` không làm gì khi `selection` rỗng, nên giữ nguyên; `scripts/check.sh` trên nhánh thử qua cả module (mục 4.1).

## 4. Kiểm thử

Test viết trước code; câu khẳng định đọc từ điểm ảnh hay trạng thái thật, không từ ảnh chuẩn. Test JVM chạy Robolectric `NATIVE`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-5, tiêu chí 1: nhấc chỉ phần trong đường, ô không đổi | Unit test | `SelectionTest.lift_keepsCell_takesOnlyPixelsInsideLasso`: khung 200 × 200, A đỏ 40..60, B xanh 140..160; tam giác (30,30), (100,30), (30,100): `source` = (30, 30, 100, 100); mọi điểm ảnh của ô như trước; `drawPixels` vào ảnh trống cho đúng 400 điểm có alpha, (50,50) đỏ |
| KB-5, tiêu chí 1: vùng trống | Unit test | `SelectionTest.lift_emptyArea_returnsNull_control` (vùng không nét, 2 điểm: `null`; đối chứng: cùng cỡ quanh A khác `null`) |
| KB-5, tiêu chí 1: di chuyển, chỉ phần chọn đổi, hoàn tác đúng | Unit test | `SelectionTest.move_onlySelectionMoves_undoRedoExact`: dời 60: (110,50) đỏ, (50,50) alpha 0, B giữ; `undo` cho lại đúng mọi điểm ảnh ban đầu, `redo` đúng ảnh sau |
| KB-5, tiêu chí 1: dời không nhòe mép | Unit test | `SelectionTest.fractionalDrag_move_edgesStayHard`: `dragTransform` MOVE từ (50,50) tới (110,4; 50,3) rồi `moveSelection`: (100,40) và (119,59) đúng đỏ gốc, (120,50), (99,50) alpha 0. `dragTransform_moveResizeRotate` thêm: đã co giãn thì giữ phần lẻ (10,4) |
| KB-5, tiêu chí 1: không mờ dần | Unit test | `SelectionTest.resizeThenBack_pixelsExact`: tới `scale` 0,5 (ảnh khác ảnh đầu), về `SelectionTransform()`: mọi điểm ảnh bằng ảnh đầu |
| Vùng chọn ra hẳn ngoài canvas | Unit test | `SelectionTest.besideCanvas_nothingToChange_unchanged` (dời 500: `Changed`; dời 600: `Unchanged`, `transform` theo; xóa: `Unchanged`); `EditorSelectionTest.besideCanvas_noStep_noWarning_deleteEnds` (kéo lần hai ngoài canvas: ảnh như trước, không warn; "Delete": `selection` hết, không warn) |
| KB-5, tiêu chí 1: đi qua nét khác không làm hỏng nét đó | Unit test | `SelectionTest.moveOverOtherDrawing_thenAway_otherDrawingStays`: A dời lên B: (150,150) đỏ; dời đi: (150,150) xanh lại |
| KB-5, tiêu chí 1: đổi cỡ | Unit test | `SelectionTest.resize2_boxDoubles_middleKept`: khung có mực 30..69 (±1) |
| KB-5, tiêu chí 1: xoay | Unit test | `SelectionTest.rotate90_wideBecomesTall`: 40 × 10 thành 10 × 40 (±1) |
| KB-5, tiêu chí 1: lật | Unit test | `SelectionTest.flip_mirrorsLeftToRight`: nửa trái đỏ nửa phải xanh lá, sau lật (45,50) xanh lá, (55,50) đỏ |
| KB-5, tiêu chí 1: chép | Unit test | `SelectionTest.copy_keepsOriginal_copyMovesAlone`: bản gốc (45,45) còn, bản chép (70,70); dời bản chép đi: bản gốc còn, (70,70) trống |
| KB-5, tiêu chí 1: xóa | Unit test | `SelectionTest.delete_removesOnlySelection` |
| Thiếu bộ nhớ | Unit test | `SelectionTest.noMemory_changesNothing` (`copyArea` ném `OutOfMemoryError`: `moveSelection` trả `NoMemory`, ô như trước, `transform` không đổi; nhấc ném `OutOfMemoryError`); `EditorSelectionTest.noMemory_changeDoesNothing_selectionStays` (`areaCopyFails`: ô, lịch sử không đổi, vùng chọn còn; nhấc không được; warn "Select: no memory" đúng 2 lần, không có info "Select: nothing lifted") |
| Phép biến đổi khi kéo | Unit test | `SelectionTest.dragTransform_moveResizeRotate` (dời (30,20); đổi cỡ 2; xoay 90°), `hit_insideCornerOutside` |
| KB-5, tiêu chí 1 qua ViewModel: nhấc không là bước | Unit test | `EditorSelectionTest.lasso_liftsA_cellUnchanged_noStep` (ô không đổi, không lỗ, `canUndo` sai, `edited` sai, info "Select: lifted"), `lasso_emptyArea_orOtherTool_noSelection` (đối chứng: công cụ chọn vùng quanh A thì có) |
| KB-11, tiêu chí 1 và 2 | Unit test | `EditorSelectionTest.eachOperation_isOneUndoStep_undoRedoExact`: nhấc, dời, lật, "Resize" kéo, "Rotate" kéo, chép, xóa; sáu ảnh khác nhau, xóa bản chép trả ảnh trước khi chép; 6 lần hoàn tác trả đúng từng ảnh, lần thứ 6 về ảnh ban đầu và `canUndo` sai (nhấc không là bước); 6 lần làm lại đúng từng ảnh; log debug "Select" không có chữ số |
| KB-11 khi vùng chọn đang mở | Unit test | `EditorSelectionTest.undoWhileLifted_endsSelection_thenUndoesLastChange` (đối chứng: kéo đã đổi ảnh; hoàn tác: `selection` hết ngay, ảnh về ban đầu; làm lại: ảnh dời, không nhấc lại; kéo sau đó không làm gì) |
| Kết thúc không đổi điểm ảnh, mọi đường | Unit test | `EditorSelectionTest.selectionEnds_withoutChangingPixels`: bốn đường (chạm ngoài `onSelectionEnd`, chạm lại công cụ, đổi công cụ, đổi khung), mỗi đường: `selection` hết, ảnh và `canUndo` như trước; không có `ComingSoon`. Back: `EditorRouteTest.selection_lassoShowsBar_backEndsItFirst`; hoàn tác, làm lại: dòng trên |
| Lưu khi vùng chọn đang mở | Unit test | `EditorSelectionTest.timerSave_whileLifted_writesWhatIsSeen_selectionStays`: dời rồi chờ 25 s: một lần lưu; ảnh lưu (`packedImages`) có A ở chỗ mới, chỗ cũ trống, B còn; vùng chọn còn; dời tiếp: chỗ đã lưu trống lại (phần dưới vẫn đúng) |
| KB-5, tiêu chí 1: cử chỉ khoanh | Compose UI test | `EditorCanvasGestureTest.select_dragReportsLassoOnLift_tapNothing_twoFingersNothing` |
| KB-5, tiêu chí 1: cử chỉ trên vùng chọn | Compose UI test | `EditorCanvasGestureTest.select_dragInsideOrCorner_tapBesideEnds_dragBesideNewLasso`: kéo trong khung: điểm ảnh theo ngón trong lúc kéo (đỏ ở (570,470)), nhấc ngón: đúng một `onSelectionDrag` `INSIDE` từ (400,400) tới (500,450); ngón thứ hai chạm giữa lúc kéo: xem trước mất (trắng ở (570,470)), không thêm `onSelectionDrag`; kéo từ góc: `CORNER`; chạm ngoài: một `onSelectionEnd`; kéo ngoài: một `onLasso`, không thêm kéo |
| KB-5, tiêu chí 1: thanh thao tác | Compose UI test | `EditorSelectionBarTest.bar_onlyWithSelection_matchesDesign`: không vùng chọn thì không có thanh; có thì 296 × 48 dp (±1), giữa màn (±2), đáy thanh cách đỉnh dòng thời gian 16 dp (±2); sáu nút 48 × 48 theo thứ tự thiết kế, có tên; "Move" `Selected`, "Resize" không. `bar_buttonsReport` (ba chế độ, lật, chép, xóa gọi đúng hàm) |
| KB-1, tiêu chí 5: thanh trên màn thấp | Compose UI test | `EditorSelectionBarTest.small_barBesideToolbar_whole` (`w360dp-h640dp-xxhdpi`): mép trái thanh không trước mép phải thanh công cụ (±0,5), mép phải trong màn, đáy thanh trên dòng thời gian. Chạy thử trên bản căn giữa: đỏ "bar from 32.0, toolbar to 58.0" (thanh công cụ che nút "Move", thấy ở ảnh `_small` lần đầu) |
| Khung và tay nắm | Compose UI test | `EditorSelectionBarTest.box_handlesWhiteWithSecondaryLine`: điểm ảnh của cửa sổ ở góc trên trái của khung trắng, cách 4,5 dp sang trái màu `secondary` (±8 mỗi kênh) |
| Toàn màn: khoanh hiện thanh, Back kết thúc trước | Compose UI test | `EditorRouteTest.selection_lassoShowsBar_backEndsItFirst`: chọn công cụ, khoanh quanh ô đỏ: có thanh, không "Coming soon"; Back: thanh hết, `onBack` chưa gọi, (500,900) vẫn đỏ; Back lần hai rời màn |
| Giao diện | Screenshot test | `toolSelect_light`, `toolSelect_dark`: đường đất của thiết kế ("Ground stroke", (86,25; 1575) px, 907,5 × 11,25) và quả bóng (tâm (540, 843,75) px, bán kính 105, nét 15, `#1A1C22`), quả bóng nhấc trong khung (382,5..697,5, 686,25..1001,25) px; khung `w411dp-h891dp-xxhdpi` vì chữ của thiết kế là tiếng Anh |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreen_tool-select_small.png` (thanh đủ sáu nút, trên dòng thời gian) |
| Đúng thiết kế (khi có `design/screens/`) | Screenshot test cùng tên với từng ảnh thiết kế, ảnh so sánh `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế | `EditorScreen_tool-select_light.png`, `EditorScreen_tool-select_dark.png` |
| Ảnh thiết kế của ticket khác | Screenshot test | Ảnh thiết kế của ticket khác (T-018, T-022, T-023, T-024, T-025, T-026 tới T-041, T-060): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` |
| Chữ đúng bảng chữ của thiết kế | Compose UI test | Thiết kế `tool-select` không có chữ mới (bảng chữ chỉ có thanh trên và dòng thời gian, đã kiểm ở T-018); tên nút kiểm ở `EditorSelectionBarTest.bar_onlyWithSelection_matchesDesign` |
| Chạm lại công cụ chọn vùng trên máy | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-025-hinh-va-chu.txt`) | Nối cuối tệp: chạm "Select" hai lần, không có "Coming soon", không có thanh (chưa nhấc gì), ảnh `select`. Trình chạy không có lệnh kéo, nên khoanh kiểm ở `EditorRouteTest` |
| Khoanh, kéo, xoay mượt trên máy | Kiểm tra thủ công (máy thật: FPS, khung hình) | Bản staging, dự án 1080p: vẽ vài nét, khoanh một vùng lớn, kéo dời, đổi cỡ, xoay, lật, chép, xóa; điểm ảnh theo ngón không khựng rõ; hoàn tác, làm lại từng bước đúng; ra nền rồi mở lại dự án: tranh đúng như lúc ra nền |

Mỗi dòng "Kiểm tra thủ công" ghi nơi chạy.

**Ngoại lệ viết test trước:** tệp kịch bản emulator (chạy ở `device-session` cuối phiên, không "thất bại trước" được); biểu tượng và chuỗi (tài nguyên, kiểm qua `EditorSelectionBarTest` và ảnh chuẩn); ảnh so sánh và `summary.md` của `design-compare.sh`.

Phần chia commit của bước 3: test, `Fakes.packedImages`, các danh sách của `EditorCanvasGestureTest`, ba test viết lại, khung rỗng (`Selection.kt` có đủ chữ ký, mỗi hàm trả mặc định: `liftSelection` trả `null`, ba hàm thao tác trả `SelectionChange.Unchanged`, `dragTransform` trả `start`, `hit` trả `null`, `matrix`, `center`, `corners`, `covered` trả giá trị rỗng, `drawPixels`, `drawPreview` không vẽ; không dùng `TODO()`), `SelectionUi`, `Ready.selection`, bảy hàm rỗng của ViewModel và `EditorSheetActions`, `SelectionAction` và tag) và sáu biểu tượng vào commit test; thân hàm, `EditorSelectionBar`, cử chỉ, `activeOverlay`, chuỗi vào commit code. Test dựng vùng chọn qua `liftSelection` kiểm `assertNotNull("lifted", ...)` (không `checkNotNull`), để trên khung rỗng chúng đỏ ở câu kiểm. Trên khung trả mặc định, 29 trong 30 test mới đỏ, cả 29 bằng `AssertionError` (mục 4.1); test còn lại `select_dragReportsLassoOnLift_tapNothing_twoFingersNothing` chỉ đỏ khi cử chỉ của canvas cũng chưa có (khung của phiên chưa có nhánh `selecting` trong `EditorCanvas`, nên nó đỏ ở `lassos.single()`). `undoWhileLifted_endsSelection_thenUndoesLastChange` có câu đối chứng "the drag moved A" để không qua trên khung rỗng.

### 4.1. Chạy thử

- **Đã chạy thử:** 2026-12-12, toàn bộ plan trên nhánh `trial/T-062-chon-vung` (đã đẩy, tham khảo, không PR) từ 06cb2ae: 2f1465a (test viết trước, khung rỗng), caa3b13 (code, ảnh chuẩn, kịch bản, ảnh so sánh). Gọi đúng các API của plan: `Path` khép, mặt nạ không khử răng cưa với `SRC_IN` và `CLEAR`, `Matrix` lật, co giãn, xoay, `drawBitmap` lọc song tuyến, `Canvas.saveLayer` cho xem trước, `CellPatch.capture` và `PatchStep` của T-025.
- **Lệnh:** khung rỗng: `./gradlew :feature:editor:testDebugUnitTest --tests '*drawing.SelectionTest' --tests '*EditorSelectionTest' --tests '*EditorSelectionBarTest' --tests '*EditorCanvasGestureTest.select*' --tests '*EditorRouteTest.selection*'`; sau code: cùng lệnh thêm `EditorCanvasGestureTest`, `EditorRouteTest`, `EditorToolsTest`, `EditorShapeTextTest` cả lớp; ghi ảnh: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --tests '*EditorScreenScreenshotTest.toolSelect*' --rerun`, `git status --short -- '*/src/test/screenshots/*'` chỉ ba ảnh mới; `scripts/design-compare.sh editor` (chỉ hai dòng `tool-select` của `summary.md` đổi); `scripts/check.sh` trên caa3b13.
- **Kết quả:**
  - Khung rỗng lần đầu (2f1465a, thân `TODO()`; phiên không làm như vậy, xem phần chia commit): 25 test, 24 đỏ (`NotImplementedError` của `Selection.kt` ở 12 test `SelectionTest`, 3 `EditorSelectionBarTest`, `select_dragInsideOrCorner...`; `AssertionError` "lifted", "nothing inside"... ở 6 test ViewModel vì hàm rỗng; `NoSuchElementException` của `lassos.single()`; Route: thanh không hiện). Một test qua trên khung rỗng: `undoWhileLifted_endsSelection_thenUndoesLastChange` (không đổi gì thì ảnh vẫn bằng ảnh đầu); đã thêm câu đối chứng "the drag moved A" để nó đỏ trên khung rỗng.
  - Sau code: cả 25 qua ở lần chạy đầu, cùng 18 test `EditorCanvasGestureTest`, 35 `EditorRouteTest`, `EditorToolsTest`, `EditorShapeTextTest` (ba test viết lại của mục 3.5 qua).
  - Ảnh `_small` đầu tiên cho thấy thanh công cụ che nút "Move" (thanh căn giữa bắt đầu ở 32 dp, thanh công cụ tới 58 dp). Viết `small_barBesideToolbar_whole`: đỏ "bar from 32.0, toolbar to 58.0"; sửa `barStart` (mục 3.1 c): qua; ghi lại ảnh. Ảnh light, dark, small đã mở xem: khung nét đứt, bốn tay nắm, thanh ở đúng chỗ của thiết kế (khung 411 dp, mép trái 58 dp), không đè nhau.
  - `design-compare.sh`: `tool-select_light` lệch 4,5 %, `tool-select_dark` 8,1 % (các màn công cụ khác 4,8 % tới 11,4 %; phần lệch chính là dải quảng cáo và vòng onion skin của thiết kế, không phải của ticket này, và nền `primaryContainer` của "Move", câu hỏi 1).
  - `scripts/check.sh`: "Cổng chất lượng: QUA", `./feature/editor: 485 test, 0 lỗi`, ảnh screenshot 204, toàn bộ 3927 test JVM, 467 giây (máy dev macOS, ba agent khác dùng chung).
  - `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-025-hinh-va-chu.txt`: qua. Thêm 6 dòng, ước khoảng 10 giây.
  - **Sửa theo rà soát plan (2026-12-13).** Test viết trước ở 707ecab (cùng đổi API `SelectionChange`, giữ hành vi của caa3b13): chạy 30 test của vùng chọn, 5 đỏ đúng lý do: `fractionalDrag_move_edgesStayHard` (mép nhòe khi dời 60,4), `besideCanvas_nothingToChange_unchanged` (trả `NoMemory` thay `Unchanged`), `noMemory_changesNothing` (nhấc trả `null`, không ném), `EditorSelectionTest.besideCanvas_noStep_noWarning_deleteEnds` (warn sai), `noMemory_changeDoesNothing_selectionStays` (nhấc thiếu bộ nhớ ghi "nothing lifted"). `resizeThenBack_pixelsExact` và câu ngón thứ hai của `select_dragInsideOrCorner...` qua ngay trên caa3b13: chúng khóa hành vi đã đúng.
  - Khung trả mặc định (`Selection.kt` như mục 4, phần chia commit; phần còn lại là code thật): 29 trong 30 test đỏ, cả 29 bằng `AssertionError` ở câu kiểm ("lifted", "expected a change of pixels", ...); `select_dragReportsLassoOnLift...` qua vì cử chỉ của canvas đã có (trên khung của phiên, chưa có nhánh `selecting`, nó đỏ ở `lassos.single()` như lần chạy đầu).
  - Sau sửa (e507f92): 30 test qua, cùng cả lớp `EditorCanvasGestureTest`; ghi lại ba ảnh (thêm đường đất); `design-compare.sh`: light 4,7 %, dark 8,3 % (tăng 0,2 vì đường đất của ảnh chuẩn nằm cao hơn thiết kế một dải quảng cáo).
  - `scripts/check.sh` trên e507f92: dừng ở bước test của script, trước Gradle, vì một test đo giờ của `device-scenario.py` ("a hanging am start counts as no process and is retried": mọi số đếm đúng, chỉ phần "chạy dưới 15 giây" sai). Máy dev lúc đó tải 28 tới 42 (bốn agent chạy Gradle và `check.sh` cùng lúc), cả lượt chạy 37 566 giây; plan không sửa script nào. Lượt `check.sh` đầy đủ trên caa3b13 đã qua (dòng trên); phần code đổi sau đó đã qua bằng lệnh Gradle của các lớp test liên quan. Người điều phối chạy lại `check.sh` trên e507f92 khi máy rảnh.
  - Cập nhật 2026-12-14: lượt `check.sh` trên nhánh chồng `trial/stack-20261212` (gồm e507f92) qua: 4057 test JVM, 215 ảnh.
  - Phương án dự phòng ở mục 3.4 chưa cần.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không quảng cáo, sự kiện, khóa lưu trữ, quyền hay thư viện.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module, khoảng 35 file (2 tệp code mới, 8 sửa, 6 biểu tượng, 3 test mới, 6 test sửa, 3 ảnh chuẩn, kịch bản, ảnh so sánh); đổi giao diện công khai của `EditorUiState.Ready`, `EditorSheetActions`, `EditorViewModel`, `FrameContent.draw` |
| B. Độ rõ của yêu cầu | 2 | Spec và thiết kế đã chốt, nhưng còn câu hỏi ảnh hưởng cách làm: nút chế độ đang chọn không có trên thiết kế, vùng chọn có quay lại khi hoàn tác không, thanh cố định hay "cạnh vùng chọn" (câu hỏi 1 tới 3) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM trên điểm ảnh thật; độ mượt khi kéo trên máy và khoanh trên emulator (không có lệnh kéo) kiểm tay |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt`, `EditorCanvas.kt`, `EditorScreen.kt`, `EditorSheets.kt`, `EditorUiState.kt`, `FrameContent.kt`, `Fakes.kt`, `EditorRouteTest.kt`, `EditorScreenScreenshotTest.kt` mà T-063, T-026, T-027 cùng đợt cũng sửa (mục 6); vùng chọn chen vào hoàn tác, đổi khung, đổi công cụ, Back |
| E. Độ mới của kỹ thuật | 2 | Lần đầu trong dự án: nhấc điểm ảnh theo mặt nạ `Path`, vẽ lại qua `Matrix`, xem trước bằng `saveLayer` của layer đang vẽ; API khung Android phổ biến, đã chạy thử qua `check.sh` |
| **Tổng** | 9 | **Mức: Cao** (tổng từ 9): bắt buộc duyệt chéo |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: chỉ trong `:feature:editor`, trừ tệp kịch bản ở `app/src/deviceScenarios/` (dữ liệu). Dùng mà không sửa: `PatchStep`, `CellPatch`, `UndoHistory`, `EditorStep`, `FrameContent.copyArea`, `Spacing`, `TouchTarget`. Không có gì đề xuất về dự án mẫu.
- Cùng đợt 20261212-01 (thứ tự chạy dự kiến T-063, T-026, T-027, T-062; T-062 chạy cuối):
  - T-063 (tô trùng nét): có thể sửa `EditorViewModel.kt` (`commitFill`), `drawing/FillStep.kt`, `GapFill.kt`, `Fakes.kt`, `EditorFillTest.kt`. Chung `EditorViewModel.kt`, `Fakes.kt`: chỗ sửa khác nhau.
  - T-026 (menu "thêm", thước, đối xứng): sửa `EditorCanvas.kt` (nét bám thước, nét đối xứng, đường trục), `EditorWorkspace.kt` (chip "Ruler on", "Symmetry on" dưới canvas), `EditorViewModel.kt`, `EditorSheets.kt` (`EditorSheetActions`, menu "thêm"), `EditorScreen.kt` (tag), `EditorUiState.kt`, chuỗi, `EditorScreenScreenshotTest.kt`, `EditorRouteTest.kt`. Chip của T-026 và thanh của plan này cùng nằm ở đáy vùng làm việc: thước, đối xứng chỉ hiện chip khi bật, vùng chọn chỉ có với công cụ chọn vùng; hai thứ có thể cùng lúc (bật thước rồi chọn công cụ chọn vùng). Plan đề xuất: thanh của vùng chọn đè lên chip khi cùng lúc (chip ở dưới, thanh gọi sau trong `EditorWorkspace`); người điều phối kiểm khi chạy chồng. Biểu tượng chung: T-026 tạo `ic_editor_flip.xml` (nhánh `origin/trial/T-026-menu-them`); so với nhánh thử của plan này: cùng biểu tượng `flip` của Material Symbols Rounded, `pathData` cùng hình nhưng ghi khác (bản T-026 dùng lệnh `q`, bản này dùng `Q` và `T`; SHA-256 `0a880d29…` và `aabb0cd5…`). Plan này dùng lại tệp của T-026, không sửa (mục 3.2). Điểm nối: T-026 dừng hay không có tệp này khi T-062 bắt đầu thì phiên tạo `ic_editor_flip.xml` như nhánh thử (caa3b13).
  - T-027 (layer 1 đến 5): đổi `activeLayerId`, thêm bảng layer, có thể sửa `FrameContent.draw` (ẩn, khóa layer) và `EditorUiState.kt`, `EditorViewModel.kt`, `EditorWorkspace.kt`, `EditorScreen.kt`, `EditorSheets.kt`, `Fakes.kt`. Vùng chọn nhấc từ `activeLayerId` và giữ `layerId` của nó. Điểm nối khi chạy sau T-027 (mục 3.1 b): `endSelection()` ở `onLayerSelect`, `onLayerVisibilityToggle`, `onLayerAdd`, `onLayerMove`; `commitLasso` bỏ qua khi `!activeLayerVisible`; xem trước vẽ vào `floating.layerId`; hai test `layerChange_endsSelection_cellUnchanged`, `hiddenLayer_lassoLiftsNothing` (bỏ nếu T-027 dừng). Các tệp này ngoài mục 3.2 thì không có; phần nối nằm trong `EditorViewModel.kt`, `EditorSelectionTest.kt` của mục 3.2. `activeOverlay` của `draw` phải đi cùng nhánh "layer hiện" của T-027 (layer của vùng chọn ẩn đi thì vùng chọn đã kết thúc).
  - T-037 (camera ảo, sau này) lấy lại ba test `ComingSoon` của mục 3.5: khi đó không còn công cụ nào "Coming soon".
- Đề xuất thứ tự chạy: sau T-063, T-026, T-027 như danh sách đợt (vùng chọn nhấc từ layer đang vẽ của T-027).

**Chạy thử chồng bốn task của đợt (2026-12-14, nhánh tham khảo `trial/stack-20261212`, T-063 → T-026 → T-027 → T-062 gộp trên main, `check.sh` qua 4057 test).** Phiên làm đúng các điểm nối sau khi T-026 và T-027 đã merge:

- `endSelection()` đặt sau phép kiểm trả sớm của `onLayerSelect`, `onLayerVisibilityToggle`, `onLayerMove`, và trong `addLayer` (thân của `onLayerAdd`) sau phép kiểm giới hạn layer; chạm giới hạn ("Coming soon") thì vùng chọn còn nguyên. Hai test `layerChange_endsSelection_cellUnchanged` (lần lượt bốn cách đổi layer trên `sampleLayersProject()`) và `hiddenLayer_lassoLiftsNothing` như nhánh stack.
- `commitLasso` kiểm `!activeLayerVisible` ngay sau phép kiểm công cụ, trước `endSelection()`, log debug "Select: layer hidden".
- `FrameContent.draw` có cả `mirror` (T-026) và `activeOverlay`, đều có mặc định, `mirror` đứng trước. Trong `EditorCanvas.drawFrame`, nhánh `activeOverlay` vẽ vào `floating.layerId` không kèm `mirror` (công cụ chọn vùng không có nét); nhánh còn lại giữ `state.guide(...)` của T-026.
- Trong `EditorWorkspace`, khối `state.selection?.let { EditorSelectionBar(...) }` đặt sau `GuideChips` (T-026) và trước lớp menu, để thanh vẽ đè lên chip (git không tự giữ thứ tự này). Câu hỏi 6.
- `ic_editor_flip.xml`: dùng tệp của T-026, không tạo.
- `app/src/deviceScenarios/T-025-hinh-va-chu.txt`: phần của T-062 nối sau phần của T-027; `timeout` của tệp sau T-027 là 240, thành 250; nối câu "(T-062) chạm công cụ chọn vùng hai lần thì không có "Coming soon" và không có thanh thao tác vùng chọn khi chưa nhấc gì (ảnh `select`)" vào `criterion:`. Lúc bước của T-062 chạy, layer đang chọn là "Layer 2" (đang hiện), nên bước không bị ảnh hưởng bởi phần T-027 ẩn "Layer 1".
- T-027 dừng hay chưa merge: `timeout` của tệp là 200, thành 210; phần của T-062 nối sau `shot text-closed`; bỏ phần nối với các hàm layer và hai test của chúng (như đã ghi ở mục 3.1 b).
- Khi các task trước đã merge như nhánh thử, bản gộp đúng của các tệp xung đột có ở `git show FETCH_HEAD:<tệp>` sau `git fetch origin trial/stack-20261212` (commit 2d5ab5d gộp T-062, 1f830f9 thêm ảnh so sánh của T-027) để đối chiếu.

## 7. Điều kiện dừng riêng

- Hoàn tác hay làm lại một thao tác của vùng chọn không trả đúng từng điểm ảnh (`EditorSelectionTest.eachOperation_isOneUndoStep_undoRedoExact` vẫn đỏ sau 2 lần sửa): dừng, vì lịch sử sai làm mất tranh.
- Cần đổi `UndoHistory.kt`, `EditorStep.kt`, `CellPatch.kt`, `PatchStep.kt` hay `applyStep` để vùng chọn chạy: dừng (plan giữ chúng nguyên; mô hình của mục 3.1 b dựa vào điều đó).
- Lưu khi vùng chọn đang mở ghi ra ô khác điều đang thấy (`timerSave_whileLifted_writesWhatIsSeen_selectionStays` đỏ): dừng.

## 8. Câu hỏi cho người duyệt

1. **Nút chế độ đang chọn.** Thiết kế vẽ sáu nút giống nhau, không nút nào nổi; plan làm "Move", "Resize", "Rotate" là ba chế độ của cú kéo, nên cần biết chế độ nào đang dùng. Đề xuất: nút đang chọn có nền tròn 48 dp `primaryContainer`, biểu tượng `onPrimaryContainer` (cách của chip được chọn trong hệ thống thiết kế); ảnh `tool-select` vì thế khác thiết kế ở nút "Move". Phương án khác: (a) giữ đúng thiết kế, không nền, chỉ có trạng thái `selected` cho trình đọc màn hình; (b) bỏ chế độ: kéo trong khung luôn dời, kéo góc luôn đổi cỡ, "Rotate" xoay 90° mỗi lần chạm, "Move" và "Resize" chỉ là gợi ý (không làm gì khi chạm).
2. **Hoàn tác khi vùng chọn đang mở.** Đề xuất: vùng chọn kết thúc trước (điểm ảnh nằm nguyên chỗ), rồi bỏ thao tác gần nhất; làm lại không nhấc lại vùng. Lý do: vùng chọn ở ngoài lịch sử, nên mọi bước là `PatchStep` và lưu, đổi khung, hoàn tác ở khung khác không phải biết vùng chọn. Phương án khác: giữ vùng chọn qua hoàn tác (vùng về chỗ trước): mỗi bước phải giữ thêm phần dưới của chỗ cũ (tới 8 MB một bước ở 1080p trước khi nén) và `applyStep` phải đặt lại vùng chọn; nặng và rủi ro hơn.
3. **Chỗ của thanh.** Spec ghi "cạnh vùng chọn", thiết kế đặt thanh cố định ở đáy vùng làm việc. Đề xuất theo thiết kế (thanh không đi theo vùng, không che vùng khi vùng ở giữa). Hệ quả: thanh đè đáy canvas khoảng 23 dp ở khung 411 dp (như thiết kế) và khoảng 48 dp ở khung 360 dp (ảnh `tool-select_small`); vùng chọn ở đáy canvas thì bị thanh che một phần, kéo dời lên được. Phương án khác: thanh nhảy lên trên vùng chọn khi vùng chạm đáy.
4. **Khoanh tự do, khung chữ nhật.** Biểu tượng là lasso, spec nói "khoanh", thiết kế vẽ khung chữ nhật. Đề xuất: khoanh tự do, khung hiện là khung chữ nhật bao đường khoanh (xoay theo vùng khi xoay).
5. **Ngân sách kịch bản emulator.** Plan nối khoảng 10 giây vào `T-025-hinh-va-chu.txt` (không thêm tệp). Người điều phối quyết ngân sách chung của đợt.
6. **Thanh vùng chọn và chip thước, đối xứng (T-026).** Khi thước hay đối xứng đang bật mà có vùng chọn, thanh thao tác vẽ đè lên một phần chip ở đáy vùng làm việc; chip vẫn chạm được ở phần lộ ra. Chưa có test hay ảnh cho trường hợp này. Đề xuất của AI: giữ như vậy (thanh trên, chip dưới), ghi bước kiểm tay. Phương án khác: ẩn chip khi có vùng chọn.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261212-01 ngày 2026-12-18, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261212-01: plan T-063, T-026, T-027, T-062 và danh sách RUN-20261212-01, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của các plan, T-027 hiện "4 / 5", đổi ticket T-026 sang cỡ M, rủi ro medium; đóng PR #103 và #104. Tôi vừa duyệt vừa duyệt chéo T-027 và T-062 vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện
