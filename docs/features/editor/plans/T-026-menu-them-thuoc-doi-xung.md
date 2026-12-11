---
ticket: T-026
title: Menu "thêm", thước, vẽ đối xứng
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 6                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 25.8M        # trung vị cỡ M của scripts/token-usage.py estimate; 42 dòng ở mục 3.2, gần T-025 (37 dòng, 23.3M) và T-060 (34 dòng, 26.8M)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-026: MENU "THÊM", THƯỚC, VẼ ĐỐI XỨNG

## 1. Tóm tắt

Menu "thêm" có đủ sáu dòng của thiết kế: "Eyedropper" (đã có), "Ruler" và "Symmetry" có công tắc, "Import photo or video", "Sound", "Replay tour" (ba dòng này báo "Coming soon" tới khi T-036, T-032, T-038 làm). Bật thước thì một thước bán trong suốt hiện trên canvas, nét cọ và tẩy bám theo cạnh thước gần điểm đặt ngón; một ngón kéo phần giữa thước thì dời thước, kéo một đầu thước thì xoay thước quanh tâm. Bật đối xứng thì trục nét đứt hiện ở giữa canvas, mỗi nét cọ hay tẩy có thêm nét đối xứng qua trục, cả hai là một bước hoàn tác. Mỗi chế độ có chip dưới canvas, chạm chip thì tắt. Kiểm bằng test hàm thuần (chiếu điểm lên cạnh thước, đối xứng nét), test ViewModel, test giao diện trên `EditorScreen`, test cử chỉ, test dựng lại activity, 8 ảnh chuẩn (6 cùng tên thiết kế, 2 khung thấp) và một kịch bản emulator.

Plan viết trên nhánh chính 84b488b (sau T-025). Không có lần chạy thử code (tiêu chí E dưới 2, không phải lỗi giao diện).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-5, tiêu chí 5 | Khi bật thước thì nét vẽ bám theo đường thẳng của thước; dưới canvas hiện chip "Ruler on · tap to turn off", chạm chip thì thước tắt | Thước là một dải dài 320/288 bề rộng canvas, dày 32/288 bề rộng canvas (tính từ khung 314 × 129 dp xoay 18° của `EditorScreen_ruler_light.md`, canvas 288 dp), tâm và góc mặc định như thiết kế: tâm (0,455; 0,77) theo tỷ lệ canvas, góc 18°. Thước chỉ tác động nét của cọ và tẩy (`commitStroke`); hình, chữ, tô, hút màu không đổi. Nét bắt đầu ngoài dải: mọi điểm chiếu vuông góc lên đường thẳng của cạnh dải gần điểm đầu nhất, giữ lực bút; nét thành một đoạn thẳng trên cạnh đó. Ngón đặt trong dải: không vẽ; đặt ở phần giữa (60% chiều dài) thì kéo dời thước, đặt ở 20% mỗi đầu thì kéo xoay thước quanh tâm theo góc của ngón so với tâm. Thước giữ khi đổi khung, đổi công cụ; tắt bằng chip hay công tắc của menu. Hai ngón vẫn là thu phóng canvas, thước đi theo canvas |
| KB-5, tiêu chí 6 | Khi bật vẽ đối xứng thì nét vẽ ở một bên hiện đối xứng ở bên kia trục dọc giữa canvas (trục hiện nét đứt); dưới canvas hiện chip "Symmetry on · tap to turn off", chạm chip thì tắt | Trục là đường `x = rộng / 2` của canvas, nét đứt 1,5 dp màu `secondary`. Mỗi nét cọ hay tẩy (kể cả "Erase on all layers") vẽ thêm nét đối xứng `x' = rộng - x`, cùng bút, ngay khi đang vẽ (nét tạm) và khi nhấc ngón; nét và nét đối xứng là một bước hoàn tác. Hình, chữ, tô không đối xứng (spec chỉ nói "nét vẽ"; câu hỏi 3). Bật cả thước và đối xứng: chiếu lên thước trước, rồi đối xứng nét đã chiếu (thước không đối xứng) |
| KB-2, tiêu chí 10 (phần menu) | Dùng hút màu và chạm canvas thì màu tại điểm chạm thành màu đang chọn | Dòng "Eyedropper" giữ nguyên hành vi; là dòng đầu của menu sáu dòng |
| KB-12, KB-13, KB-17 tiêu chí 4 (phần menu) | Chọn nhập ảnh hay video, mở âm thanh, chọn xem lại hướng dẫn trong menu của nút "thêm" | Ticket này chỉ dựng ba dòng đúng thiết kế; chạm dòng thì menu đóng và hiện "Coming soon" như các nút chưa làm. Hành vi thật thuộc T-036 (KB-12), T-032 (KB-13), T-038 (KB-17, tiêu chí 4), đều phụ thuộc T-026 (câu hỏi 1) |
| KB-1, tiêu chí 5 (phần menu) | Máy 360 × 640: bảng, menu dài hơn màn thì cuộn được | Menu cao 364 dp; ở khung thấp, menu cuộn dọc trong khung tối đa bằng chỗ còn lại từ đỉnh menu tới đáy vùng làm việc, dòng cuối "Replay tour" cuộn tới được |
| KB-1, trường hợp đặc biệt | Xoay máy hay hệ thống dừng app thì trạng thái giữ nguyên | Bật, tắt, vị trí và góc của thước, bật tắt đối xứng giữ trong `SavedStateHandle`; mở dự án khác (ViewModel mới) thì cả hai tắt (spec mục 6 không có dữ liệu này; câu hỏi 2) |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_more-menu_light`, `EditorScreen_more-menu_dark`, `EditorScreen_ruler_light`, `EditorScreen_ruler_dark`, `EditorScreen_symmetry_light`, `EditorScreen_symmetry_dark`. Số liệu lấy từ `design/context/` cùng tên.

ADR liên quan: ADR-0001 (chỉ `:feature:editor`), ADR-0008 (màu lấy từ `MaterialTheme`; màu `#3D63DE` "ngoài hệ thống" của thước và trục làm tròn về `secondary`, câu hỏi 5), ADR-0019 (log không ghi tọa độ), ADR-0020 (thiết kế, ảnh chuẩn), ADR-0029, ADR-0031 (test có sẵn).

## 3. Giải pháp

### 3.1. Cách làm

Mọi thay đổi code nằm trong `:feature:editor`, theo mẫu của T-025 (cài đặt trong `Ready`, giữ bằng `SavedStateHandle`, cử chỉ một ngón trong `EditorCanvas`, lớp vẽ tạm trong `drawFrame`).

**(a) Vẽ (`drawing/`).**

- `Ruler.kt` (mới): `data class Ruler(val cx: Float, val cy: Float, val angleDegrees: Float)` (tâm theo pixel của canvas, góc so với trục ngang, chiều kim đồng hồ dương như `Canvas.rotate`). `companion fun default(width, height) = Ruler(0.455f × width, 0.77f × height, 18f)`. Kích thước theo bề rộng canvas: `length(width) = width × 320 / 288`, `thickness(width) = width × 32 / 288`. Hàm thuần:
  - `fun Ruler.hit(x, y, width): RulerHit` với `enum class RulerHit { NONE, MOVE, ROTATE }`: đổi điểm sang hệ của thước (`u` dọc chiều dài, `v` vuông góc); `|v| > thickness / 2` hay `|u| > length / 2` thì `NONE`; `|u| > 0,3 × length` thì `ROTATE`, còn lại `MOVE`.
  - `fun Ruler.snap(points: List<StrokePoint>, width): List<StrokePoint>`: cạnh dùng là `v = +thickness / 2` hay `v = -thickness / 2`, chọn theo dấu `v` của điểm đầu (`v = 0` chọn cạnh `-`); mỗi điểm giữ `u`, đặt `v` bằng cạnh đó, đổi lại sang tọa độ canvas, giữ `pressure`.
  - `fun Ruler.moved(dx, dy)`, `fun Ruler.rotated(fromX, fromY, toX, toY)`: góc mới bằng góc cũ cộng hiệu `atan2` của hai điểm so với tâm, đưa về `[0, 360)`.
  - `fun Canvas.drawRuler(ruler, width, fillArgb, lineArgb, lineWidthPx)`: hình chữ nhật bo góc `width × 6 / 288`, nền `secondary` độ mờ 0,18, viền `secondary` 1,5 dp (theo context, màu làm tròn về `secondary`).
- `Symmetry.kt` (mới): `fun Stroke.mirrored(width: Int): Stroke` (mỗi điểm `x' = width - x`, cùng `brush`), `fun Canvas.drawSymmetryAxis(width, height, argb, lineWidthPx, dashPx, gapPx)`: đường `x = width / 2` từ trên xuống dưới, `DashPathEffect`; gạch 8 dp, khoảng 5 dp (đo trên ảnh thiết kế, context không ghi), dày 1,5 dp.
- `GroupStep.kt` (mới): `class GroupStep(frameId, steps: List<EditorStep>, label = "mirror") : EditorStep`, như `EraseAllStep` nhưng nhận mọi loại bước: `prepare` mọi bước, `prepareRedo` mọi bước (trả `false` khi một bước trả `false`; thiếu thì một `PatchStep` trong nhóm làm lại sai sau khi đã nén), `undo` theo thứ tự ngược, `redo` theo thứ tự xuôi, `pack` mọi bước. Nét thứ hai chụp `before` sau khi nét thứ nhất đã vẽ, nên hoàn tác theo thứ tự ngược trả đúng ảnh cũ ở chỗ hai nét chồng nhau (gần trục).
- `FrameContent.draw` thêm tham số cuối `mirror: Stroke? = null`: nét tạm thứ hai vẽ cùng chỗ và cùng cách với `live` (cọ: `StrokeRasterizer.draw` sau `live`; tẩy: `drawErasing` nhận danh sách nét, xóa cả hai trong cùng lớp riêng). Lời gọi có sẵn không đổi (mặc định `null`).

**(b) Trạng thái và ViewModel.**

- `EditorUiState.Ready` thêm `ruler: Ruler? = null` (`null` là tắt), `symmetry: Boolean = false`. `fun Ready.guide(stroke: Stroke, width: Int): List<Stroke>` (hàm thuần ở `EditorUiState.kt`): nét đã chiếu lên thước khi có thước, rồi thêm nét đối xứng khi bật đối xứng. Canvas dùng hàm này cho nét tạm, ViewModel dùng cho nét ghi, nên hai bên luôn như nhau.
- `EditorViewModel`:
  - `onRulerToggle(on)`: bật thì `ruler = Ruler.default(rộng, cao)` của khung (khung chưa đọc thì kích thước của dự án), tắt thì `null`; menu đóng (`setSheet(null)`); log `info` "Ruler: on/off".
  - `onSymmetryToggle(on)`: như trên với `symmetry`; log `info` "Symmetry: on/off".
  - `onRulerChange(ruler)`: đặt thước mới sau một lần kéo dời hay xoay (canvas tính bằng `moved`/`rotated`); bỏ khi thước đang tắt; không log (như con trượt).
  - `onMoreComingSoon()`: menu đóng, phát `EditorEffect.ComingSoon` (ba dòng chưa làm).
  - `commitStroke`: thay `stroke` bằng `current.guide(stroke, frame.width)`. Một nét: như hôm nay. Hai nét: mỗi nét qua `commitStep` (hay `commitEraseAll` khi tẩy mọi layer), bỏ nét trả `null`; còn một bước thì đẩy bước đó, còn hai thì đẩy `GroupStep`. Dòng log `debug` chọn theo bước của nét gốc (bước đầu của nhóm, hay chính bước khi chỉ có một): "Erase all: points=… layers=…", "Erase: points=…", "Stroke: points=…" như hôm nay, thêm hậu tố " mirrored" khi bước đẩy vào lịch sử là `GroupStep` (nhánh `step is EraseAllStep` hôm nay sẽ không khớp nếu đọc thẳng `GroupStep`). Phần còn lại (nét đầu tiên, `markUnsaved`, `packLater`) như cũ.
  - `patchLost()` thêm `is GroupStep -> steps.any { it.patchLost() }`.
  - Khóa `SavedStateHandle` mới: `rulerOn`, `rulerX`, `rulerY`, `rulerAngle`, `symmetryOn`; giá trị lạ (không phải số hữu hạn) bỏ, thước về mặc định.
- Không thêm sự kiện phân tích, khóa DataStore, khóa Remote Config.

**(c) Giao diện.**

- `EditorSheets.kt`:
  - `EditorSheetActions` thêm `onRulerToggle: (Boolean) -> Unit`, `onSymmetryToggle: (Boolean) -> Unit`, `onRulerChange: (Ruler) -> Unit`, `onMoreComingSoon: () -> Unit`, mặc định rỗng.
  - `MoreMenu(state, actions, modifier)` nhận thêm `state` (đọc `ruler != null`, `symmetry`): sáu dòng theo thứ tự thiết kế, `verticalScroll(rememberScrollState())`. `MenuRow` thêm tham số `checked: Boolean? = null`: có giá trị thì dòng là `toggleable(role = Role.Switch)` với `Switch(checked, onCheckedChange = null)` ở cuối (như `SwitchRow`; công tắc của Material 3 trùng thiết kế ở cỡ 52 × 32 dp, núm khi tắt 16 dp có viền thay vì 24 dp như thiết kế, như `SwitchRow` có sẵn), cột chữ thu lại nhờ `weight(1f)`. Biểu tượng: `ic_editor_straighten`, `ic_editor_flip`, `ic_editor_add_photo_alternate`, `ic_editor_music_note`, `ic_editor_replay`. KDoc của `MoreMenu` bỏ câu "the other rows come with T-026".
- `EditorScreen.kt`: `EditorTestTags` thêm `RULER = "editor_ruler"`, `SYMMETRY = "editor_symmetry"`, `IMPORT = "editor_import"`, `SOUND = "editor_sound"`, `REPLAY_TOUR = "editor_replay_tour"`, `RULER_CHIP = "editor_ruler_chip"`, `SYMMETRY_CHIP = "editor_symmetry_chip"`; `EditorRoute` nối `onRulerToggle`, `onSymmetryToggle`, `onRulerChange`, `onMoreComingSoon` vào `EditorSheetActions`.
- `EditorWorkspace.kt`:
  - Menu có chiều cao tối đa bằng chiều cao thanh công cụ trừ `MenuGap` (menu nằm cùng `Row` với thanh công cụ và bắt đầu thấp hơn đỉnh thanh 6 dp, nên đáy menu không vượt đáy thanh): đo chiều cao thanh bằng `onSizeChanged` của `Toolbar` lưu vào một `mutableStateOf<Dp>`, rồi `MoreMenu(..., Modifier.padding(top = MenuGap).heightIn(max = toolbarHeight - MenuGap))`, thân menu `verticalScroll`. Không tính từ `BoxWithConstraints` (vòng lặp: `Row` căn bằng `BiasAlignment` theo chính chiều cao của nó). Menu cao hơn thanh thì cuộn (ở 360 × 640 chắc chắn cuộn). Mở menu không dời thanh công cụ.
  - `GuideChips(state, actions)` (mới, `private`): `Column` căn đáy giữa của vùng làm việc, cách đáy 4 dp (`Spacing.xs`; chip của thiết kế ở y 716 dp, đáy canvas 710 dp, đỉnh dòng thời gian 750 dp), các chip cách nhau 4 dp; mỗi chip: nền `primaryContainer`, bo 8 dp, đệm 6/12/6/12 dp, biểu tượng 18 dp và chữ `labelMedium` màu `onPrimaryContainer` cách nhau 6 dp, `clickable(role = Role.Button)` gọi `onRulerToggle(false)` hay `onSymmetryToggle(false)`. Không dùng `minimumInteractiveComponentSize()` (nó nới bố cục lên 48 dp, làm sai chip 30 dp, khoảng cách và chỗ đặt); Compose tự nới đích chạm của phần tử `clickable` nhỏ lên 48 dp mà không đổi bố cục (đo bằng `touchBoundsInRoot`, như `EditorShapeTextSheetTest.touchTargets_atLeast48dp`). Bật cả hai thì chip thước trên, chip đối xứng dưới (câu hỏi 4). Chip ẩn khi một bảng ở đáy đang mở (bảng che chỗ đó). Chip vẽ trước lớp chặn chạm của menu (`MORE_SCRIM`), nên khi menu mở, chạm chip chỉ đóng menu. `EditorCanvas` nhận thêm `onRulerChange = actions.onRulerChange`.
- `EditorCanvas.kt`:
  - Nhận `onRulerChange`. Trong `onStrokeStart`, điểm đầu (pixel canvas) qua `ruler.hit`: `MOVE` hay `ROTATE` thì cú này là cú kéo thước, không thêm điểm vẽ. Thước đang kéo giữ ở mức composable như `livePoints`: `var dragRuler by remember { mutableStateOf<Ruler?>(null) }` (kèm kiểu kéo và điểm đầu); mỗi lần di ngón đặt `dragRuler = ruler.moved(...)` hay `rotated(...)`, nên `drawBehind` vẽ thước ở chỗ mới ngay trong lúc kéo; nhấc ngón gọi `onRulerChange(dragRuler)` rồi đặt `null`; `onStrokeCancel` (kể cả khi ngón thứ hai đặt xuống) đặt `null`. Lớp vẽ dùng `dragRuler ?: state.ruler`. Vị trí thước đọc qua `rememberUpdatedState`, không vào khóa của `pointerInput` (khóa đổi thì hủy nét đang dở); nhưng khóa có thêm `state.ruler != null`, vì `drawEnabled` (thêm `|| state.ruler != null`) chỉ tính một lần mỗi khối: bật thước khi công cụ không vẽ bằng ngón (ví dụ chọn vùng) phải dựng lại khối để kéo được thước. Đang hút màu thì không kéo thước.
  - `drawFrame`: nét tạm `live` thay bằng `state.guide(live, frame.width)` (nét đầu là `live`, nét thứ hai là `mirror` của `FrameContent.draw`); sau khung vẽ thước (khi có) rồi trục (khi bật đối xứng). Thước và trục không vào ảnh của layer, không có trong file xuất.
- Chuỗi (`values/`, `values-vi/`), 12 chuỗi mới, đều dịch: `editor_ruler` "Ruler" / "Thước"; `editor_ruler_hint` "Lines follow a straight edge" / "Nét bám theo cạnh thẳng"; `editor_symmetry` "Symmetry" / "Đối xứng"; `editor_symmetry_hint` "Mirror strokes left to right" / "Lặp nét từ trái sang phải"; `editor_import` "Import photo or video" / "Nhập ảnh hoặc video"; `editor_import_hint` "Trace over it, not exported" / "Vẽ theo, không có trong file xuất"; `editor_sound` "Sound" / "Âm thanh"; `editor_sound_hint` "Music, voice and effects" / "Nhạc, giọng và hiệu ứng"; `editor_replay_tour` "Replay tour" / "Xem lại hướng dẫn"; `editor_replay_tour_hint` "Show the drawing tips again" / "Hiện lại các mẹo vẽ"; `editor_ruler_chip` "Ruler on · tap to turn off" / "Đang bật thước · chạm để tắt"; `editor_symmetry_chip` "Symmetry on · tap to turn off" / "Đang vẽ đối xứng · chạm để tắt". Không chuỗi nào đi cùng số.
- Biểu tượng mới cùng khuôn `ic_editor_colorize.xml` (24 dp, viewport 960, `<group android:translateY="960">`, `fillColor="@android:color/white"`). `pathData` của Material Symbols Rounded (Apache 2.0, như các biểu tượng có sẵn), tải 2026-12-11 từ github.com/google/material-design-icons, nhánh master, `symbols/web/<glyph>/materialsymbolsrounded/<glyph>_24px.svg`; phiên không gọi được máy chủ ngoài nên dán nguyên văn:
  - `straighten`: `M160-240q-33 0-56.5-23.5T80-320v-320q0-33 23.5-56.5T160-720h640q33 0 56.5 23.5T880-640v320q0 33-23.5 56.5T800-240H160Zm0-80h640v-320H680v120q0 17-11.5 28.5T640-480q-17 0-28.5-11.5T600-520v-120h-80v120q0 17-11.5 28.5T480-480q-17 0-28.5-11.5T440-520v-120h-80v120q0 17-11.5 28.5T320-480q-17 0-28.5-11.5T280-520v-120H160v320Zm160-160Zm160 0Zm160 0Zm-160 0Z`
  - `flip`: `M640-760q-17 0-28.5-11.5T600-800q0-17 11.5-28.5T640-840q17 0 28.5 11.5T680-800q0 17-11.5 28.5T640-760Zm160 0q-17 0-28.5-11.5T760-800q0-17 11.5-28.5T800-840q17 0 28.5 11.5T840-800q0 17-11.5 28.5T800-760Zm0 160q-17 0-28.5-11.5T760-640q0-17 11.5-28.5T800-680q17 0 28.5 11.5T840-640q0 17-11.5 28.5T800-600Zm0 160q-17 0-28.5-11.5T760-480q0-17 11.5-28.5T800-520q17 0 28.5 11.5T840-480q0 17-11.5 28.5T800-440Zm0 160q-17 0-28.5-11.5T760-320q0-17 11.5-28.5T800-360q17 0 28.5 11.5T840-320q0 17-11.5 28.5T800-280ZM640-120q-17 0-28.5-11.5T600-160q0-17 11.5-28.5T640-200q17 0 28.5 11.5T680-160q0 17-11.5 28.5T640-120Zm160 0q-17 0-28.5-11.5T760-160q0-17 11.5-28.5T800-200q17 0 28.5 11.5T840-160q0 17-11.5 28.5T800-120Zm-600 0q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h120q17 0 28.5 11.5T360-800q0 17-11.5 28.5T320-760H200v560h120q17 0 28.5 11.5T360-160q0 17-11.5 28.5T320-120H200Zm240 40v-800q0-17 11.5-28.5T480-920q17 0 28.5 11.5T520-880v800q0 17-11.5 28.5T480-40q-17 0-28.5-11.5T440-80Z`
  - `add_photo_alternate`: `M200-120q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h320q17 0 28.5 11.5T560-800q0 17-11.5 28.5T520-760H200v560h560v-320q0-17 11.5-28.5T800-560q17 0 28.5 11.5T840-520v320q0 33-23.5 56.5T760-120H200Zm480-560h-40q-17 0-28.5-11.5T600-720q0-17 11.5-28.5T640-760h40v-40q0-17 11.5-28.5T720-840q17 0 28.5 11.5T760-800v40h40q17 0 28.5 11.5T840-720q0 17-11.5 28.5T800-680h-40v40q0 17-11.5 28.5T720-600q-17 0-28.5-11.5T680-640v-40ZM450-320l-74-99q-6-8-16-8t-16 8l-80 107q-8 10-2 21t18 11h400q12 0 18-11t-2-21L586-459q-6-8-16-8t-16 8L450-320Zm30-160Z`
  - `music_note`: `M400-120q-66 0-113-47t-47-113q0-66 47-113t113-47q23 0 42.5 5.5T480-418v-382q0-17 11.5-28.5T520-840h160q17 0 28.5 11.5T720-800v80q0 17-11.5 28.5T680-680H560v400q0 66-47 113t-113 47Z`
  - `replay`: `M480-80q-75 0-140.5-28.5t-114-77q-48.5-48.5-77-114T120-440q0-17 11.5-28.5T160-480q17 0 28.5 11.5T200-440q0 117 81.5 198.5T480-160q117 0 198.5-81.5T760-440q0-117-81.5-198.5T480-720h-6l34 34q12 12 11.5 28T508-630q-12 12-28.5 12.5T451-629L348-732q-12-12-12-28t12-28l103-103q12-12 28.5-11.5T508-890q11 12 11.5 28T508-834l-34 34h6q75 0 140.5 28.5t114 77q48.5 48.5 77 114T840-440q0 75-28.5 140.5t-77 114q-48.5 48.5-114 77T480-80Z`

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Ruler.kt` | `Ruler`, `RulerHit`, `hit`, `snap`, `moved`, `rotated`, `drawRuler` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Symmetry.kt` | `mirrored`, `drawSymmetryAxis` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/GroupStep.kt` | `GroupStep` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | Tham số `mirror` của `draw`, `drawErasing` nhận danh sách nét |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.ruler`, `symmetry`, `guide()` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Mục 3.1 (b) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Hàm mới của `EditorSheetActions`, `MoreMenu` sáu dòng cuộn được, `MenuRow` có công tắc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Chiều cao tối đa của menu, `GuideChips`, truyền `onRulerChange` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Kéo dời, xoay thước; nét tạm qua `guide`; vẽ thước và trục |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối hàm trong `EditorRoute`, tag mới |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 12 chuỗi (mục 3.1 c) |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | 12 chuỗi dịch |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_straighten.xml` | Biểu tượng dòng "Ruler" và chip thước |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_flip.xml` | Biểu tượng dòng "Symmetry" và chip đối xứng |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_add_photo_alternate.xml` | Biểu tượng dòng "Import photo or video" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_music_note.xml` | Biểu tượng dòng "Sound" |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_replay.xml` | Biểu tượng dòng "Replay tour" |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/RulerTest.kt` | Hàm thuần của thước, nét chiếu vẽ trên ảnh thật |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/SymmetryTest.kt` | `mirrored`, `GroupStep`, nét tạm đối xứng trên ảnh thật |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorGuidesTest.kt` | ViewModel của thước, đối xứng, ba dòng chưa làm |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorMoreMenuTest.kt` | Menu sáu dòng, chip, thước và trục trên `EditorScreen` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorEraserColorSheetsTest.kt` | `moreMenu_hasEyedropper_matchesDesign`: chiều cao thẻ (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvasGestureTest.kt` | Danh sách `rulerChanges`; sáu test cử chỉ thước, một test nét tạm đối xứng |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | `recreate_keepsRulerAndSymmetry` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `readyState` thêm `ruler`, `symmetry` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | 8 test ảnh, tham số `ruler`, `symmetry` của `Screen`, `DesignRuler` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_more-menu_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_more-menu_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_more-menu_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_ruler_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_ruler_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_symmetry_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_symmetry_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_guides_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi`, bật cả thước và đối xứng (hai chip) |
| Tạo | `app/src/deviceScenarios/T-026-menu-them-thuoc-doi-xung.txt` | Kịch bản emulator (mục 4) |
| Tạo | `docs/features/editor/design/review/EditorScreen_more-menu_light_compare.png` | Ảnh so sánh của `scripts/design-compare.sh editor` |
| Tạo | `docs/features/editor/design/review/EditorScreen_more-menu_dark_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_ruler_light_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_ruler_dark_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_symmetry_light_compare.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_symmetry_dark_compare.png` | Như trên |
| Sửa | `docs/features/editor/design/review/summary.md` | Sáu dòng `more-menu`, `ruler`, `symmetry` (thay "thiếu ảnh chuẩn screenshot") |

Nơi đọc file bị đổi: ảnh chuẩn mới chỉ do `verifyRoborazziDebug` của `:feature:editor` và `scripts/design-compare.sh` đọc; không ảnh chuẩn có sẵn nào đổi (menu chỉ hiện ở trạng thái `MORE`, chưa có ảnh chuẩn; thước và trục chỉ vẽ khi bật). `FrameContent.draw` được gọi ở `EditorCanvas.kt` và các test `FrameContentTest`, `EraserTest`, `EraseAllTest` (tham số mới có mặc định, các lời gọi đó không đổi). `docs/features/editor/design/review/summary.md` được `scripts/design-compare/DesignCompare.java` sinh ra và được `scripts/device-session.sh`, `.github/workflows/device-session.yml`, `scripts/tests/run.sh` nhắc tới: plan chỉ để `scripts/design-compare.sh editor` ghi lại sáu dòng theo đúng định dạng của script, không sửa tay, nên các file đó không bị ảnh hưởng.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có (đi chung `feature_editor_enabled`).
- Quảng cáo: Không chạm. Menu và chip nằm trong vùng làm việc, dưới dải quảng cáo; không vị trí mới.
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. Dòng "Import photo or video" và "Sound" chỉ báo "Coming soon", không mở bộ chọn nào; T-036, T-032 tự quyết phần quyền của chúng.
- **Thư viện và SDK:** Không thêm. `android.graphics.Canvas`, `Paint`, `Path`, `DashPathEffect` (khung Android, có từ API 1); `Switch`, `verticalScroll`, `toggleable`, `onSizeChanged` của Compose Material 3 và Foundation đã có trên classpath của `:feature:editor` (`Switch`, `toggleable` đang dùng ở `SwitchRow`).

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** kéo thước bằng một ngón có thể xung đột với `detectCanvasGestures` khi ngón thứ hai đặt xuống giữa cú kéo thước.
- **Điều kiện chuyển:** test `EditorCanvasGestureTest.ruler_secondFingerDuringDrag_transformsCanvas_rulerUnchanged` vẫn đỏ vì cùng một lỗi sau 2 lần sửa.
- **Cách làm thay:** khi ngón thứ hai đặt xuống, `EditorCanvas` tự bỏ cú kéo thước ngay trong `onTransform` đầu tiên (đặt `dragRuler = null` trước khi đổi viewport), không đợi `onStrokeCancel`; chỉ đổi `EditorCanvas.kt`. Tiêu chí và test ở mục 4 giữ nguyên.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` liệt kê 51 test "Cần xem trước" và 247 test "Nên xem" (phần lớn ngoài editor, chỉ trùng tên chung như `draw`, `Ready`); đã đọc các test của editor trong đó: menu "thêm" (`moreMenu_hasEyedropper_matchesDesign`, `moreMenu_tapOutside_dismisses_noStroke`, `touchTargets_atLeast48dp`), bố cục canvas (`EditorScreenTest.canvasRatio_kept`, `canvas916_atLeastHalfHeight`, `small_canvasAtLeastHalfHeight`, `everyControl_reachable`), các bảng ở đáy và ảnh chuẩn có sẵn. Chip nằm đè trong vùng làm việc, không chiếm chỗ trong bố cục, và chỉ hiện khi bật, nên cỡ và chỗ của canvas, thanh công cụ, dòng thời gian không đổi. Chỉ một câu khẳng định đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Menu "thêm" chỉ có dòng "Eyedropper", thẻ cao 74 dp | Menu sáu dòng theo thiết kế, thẻ cao 364 dp (8 + 6 × 58 + 8) | `EditorEraserColorSheetsTest.moreMenu_hasEyedropper_matchesDesign` (câu `assertNear("card height", 74.dp, menu.height)`) | Câu mới: `assertNear("card height", 364.dp, menu.height)`; các câu khác (rộng 296, cách trái 64, cách đỉnh thanh công cụ 6, dòng 296 × 58, đệm 8, chữ "Eyedropper") giữ nguyên |
| Nét cọ, tẩy ghi đúng điểm của ngón | Như cũ khi thước và đối xứng tắt (mặc định) | `EditorViewModelTest`, `EditorEraserColorTest`, `EditorUndoTest`, `EditorCanvasGestureTest` (nét một ngón) | Giữ: `readyState` mặc định `ruler = null`, `symmetry = false` |
| `FrameContent.draw(canvas, layer, live, eraseAll)` | Thêm `mirror` mặc định `null` | `FrameContentTest`, `EraserTest`, `EraseAllTest` | Giữ |
| Hút màu từ menu: menu đóng, ngón kế tiếp hút màu; Back đóng menu trước | Như cũ | `EditorRouteTest.eyedropper_fromMoreMenu_setsColor`, `back_closesMoreMenuFirst`, `EditorEraserColorSheetsTest` (dòng "Eyedropper", vùng chạm 48 dp) | Giữ |

## 4. Kiểm thử

Mọi test JVM dùng khung của các test có sẵn cùng loại (Robolectric, `@GraphicsMode(NATIVE)` cho test đo kích thước hay điểm ảnh; đo màu bằng cách vẽ `decorView` ra `Bitmap` như `EditorEraserColorSheetsTest.drawWindow`). Canvas của test ViewModel là 1080 × 1920 (`readyState`). Khung thân rỗng của bước 3: các hàm mới có thân trả giá trị rỗng (`snap` trả nguyên điểm, `mirrored` trả `this`, `hit` trả `NONE`, `guide` trả `listOf(stroke)`, `onRulerToggle` không làm gì, `MoreMenu` vẫn một dòng, `GuideChips` rỗng), để mọi test dưới đây đỏ vì thiếu hành vi, không vì lỗi biên dịch.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-5, tiêu chí 5: nét bám thước (hàm thuần) | Unit test (`RulerTest`) | `snap_pointsOnNearEdge_keepPressure`: thước `Ruler(540, 960, 0)` trên canvas rộng 1080 (dày 120, dài 1200); điểm (100, 800, 0.5), (500, 830, 1), (900, 790, 0.7) thì kết quả có `y = 900` (cạnh trên), `x` và lực bút giữ nguyên. `snap_firstPointBelow_usesBottomEdge`: điểm đầu y 1100 thì mọi `y = 1020`. `snap_angled_pointsOnLine`: thước góc 18°, mọi điểm kết quả cách đường giữa của thước theo phương vuông góc đúng 60 px (sai số 0,01) |
| KB-5, tiêu chí 5: dời, xoay thước | Unit test (`RulerTest`) | `hit_middleMoves_endsRotate_outsideNone`: thước `Ruler(540, 960, 0)`: (540, 960) là `MOVE`, (1100, 960) là `ROTATE` (u = 560 > 360), (540, 1100) là `NONE`, (1200, 960) là `NONE`. `moved_addsOffset`. `rotated_turnsAroundCenter`: kéo từ (1100, 960) tới (540, 1520) thì góc 90 (sai số 0,01), tâm giữ. `default_matchesDesign`: `Ruler.default(1080, 1920)` có tâm (491,4; 1478,4), góc 18 |
| KB-5, tiêu chí 5: nét trên ảnh thật | Unit test (`RulerTest`) | `snappedStroke_drawsOnEdgeOnly`: vẽ `Stroke(pencil 8 px, snap(ba điểm trên))` vào `FrameContent` 1080 × 1920 qua `commitStep` rồi đọc điểm ảnh: trên đường `y = 900` ở x 120, 500, 880 có mực; ở (500, 830) (điểm gốc của ngón) không có mực |
| KB-5, tiêu chí 6: đối xứng (hàm thuần, ảnh thật) | Unit test (`SymmetryTest`) | `mirrored_flipsX_keepsY_brush`: điểm (100, 50) thành (980, 50) với rộng 1080, `brush` giữ. `liveMirror_drawsBothSides`: `frame.draw(canvas, layer, live = nét ở x 200, mirror = live.mirrored(1080))` thì có mực ở x 200 và x 880 cùng y; với `mirror = null` chỉ ở x 200 (đối chứng). `liveMirror_eraser_clearsBothSides`: layer tô đầy, nét tẩy tạm và nét đối xứng xóa cả hai chỗ, giữa hai chỗ còn màu |
| KB-5, tiêu chí 6: một bước hoàn tác | Unit test (`SymmetryTest`) | `groupStep_undoRedo_bothStrokes_overlapRestored`: layer có sẵn một vệt màu ở giữa; hai nét qua `commitStep` chồng nhau gần trục (x 520 tới 560 và đối xứng) gói thành `GroupStep`; hoàn tác trả đúng mọi điểm ảnh của ảnh ban đầu (so từng điểm trong khung của hai nét), làm lại cho lại cả hai nét. `groupStep_prepareRedo_forwardsToEachStep`: nhóm gồm hai bước giả đếm lời gọi, một bước trả `false`: `prepareRedo` gọi cả hai bước (tới bước trả `false`) và trả `false`; cả hai trả `true` thì trả `true` |
| KB-5, tiêu chí 5, 6: ViewModel | Unit test (`EditorGuidesTest`, `MainDispatcherRule`, repo giả, `RecordingAppLogger`) | `rulerToggle_on_setsDefault_closesMenu_logs`: mở menu, `onRulerToggle(true)` thì `ruler == Ruler.default(1080, 1920)`, `sheet == null`, log "Ruler: on"; `onRulerToggle(false)` thì `ruler == null`, log "Ruler: off". `rulerOn_strokeCommittedOnEdge`: bật thước, `onStroke` một nét ba điểm ngoài dải: layer có mực trên cạnh, không có mực ở điểm gốc; đối chứng: cùng nét khi thước tắt có mực ở điểm gốc. Thêm câu: ở tâm thước (ngoài nét) ảnh của layer vẫn trong suốt, tức thước không vào layer (không vào file xuất); tương tự với đối xứng bật, cột `x = 540` của layer không có điểm nào có màu ngoài chỗ nét đi qua. `symmetry_noMemoryForPatch_clearsHistory`: theo mẫu `EditorEraserColorTest.eraseAll_noMemoryForPatch_clearsHistory`: có sẵn một bước trong lịch sử, đối xứng bật, chụp ảnh của nét đối xứng hết bộ nhớ (`CellPatch` bản `lost`, cùng cách giả của test mẫu): cả hai nét vẫn vẽ, lịch sử bị xóa (`canUndo == false`), log `warn` "Undo: history cleared (no memory)"; phủ nhánh `is GroupStep -> steps.any { it.patchLost() }`. `rulerOn_shapeNotSnapped`: công cụ hình, thước bật, kéo hình thì hình ở đúng chỗ kéo. `symmetryOn_strokeAndMirror_oneUndoStep`: bật đối xứng, một nét ở x 200: có mực ở x 200 và x 880; một lần `onUndo` thì cả hai mất, `canUndo == false`; `onRedo` thì cả hai lại. `symmetryOn_eraseAllLayers_mirrored`: "Erase on all layers" bật, hai layer có màu, nét tẩy xóa cả hai bên ở cả hai layer, một lần hoàn tác trả lại hết. `rulerAndSymmetry_mirrorOfSnapped`: bật cả hai, có mực trên cạnh thước và trên ảnh đối xứng của cạnh đó. `rulerChange_kept_ignoredWhenOff`: `onRulerChange(Ruler(100, 200, 45))` khi thước bật thì state có thước đó; khi thước tắt thì vẫn `null`. `moreComingSoon_closesMenu_emitsEffect`: `onMoreComingSoon()` thì `sheet == null` và có `EditorEffect.ComingSoon`. `savedState_keepsRulerAndSymmetry`: ViewModel mới trên cùng `SavedStateHandle` (sau khi bật cả hai và đổi thước) có cùng thước và `symmetry == true`; khóa `rulerX` là `Float.NaN` thì thước về mặc định |
| KB-5: menu sáu dòng đúng thiết kế | Compose UI test (`EditorMoreMenuTest`, `NATIVE`, khung `en-w411dp-h891dp-xxhdpi`) | `moreMenu_sixRows_inDesignOrder_withText`: các tag `EYEDROPPER`, `RULER`, `SYMMETRY`, `IMPORT`, `SOUND`, `REPLAY_TOUR` có đỉnh tăng dần, mỗi dòng 296 × 58 dp, liền nhau (đỉnh dòng sau bằng đáy dòng trước, sai số 1 dp); chữ đúng bảng chữ của thiết kế ("Ruler", "Lines follow a straight edge", "Symmetry", "Mirror strokes left to right", "Import photo or video", "Trace over it, not exported", "Sound", "Music, voice and effects", "Replay tour", "Show the drawing tips again"). `moreMenu_switches_reflectState_toggle`: với `ruler = null` thì `RULER` `assertIsOff()`, với thước có giá trị `assertIsOn()`; chạm `RULER` khi tắt gọi `onRulerToggle(true)`; chạm `SYMMETRY` khi bật gọi `onSymmetryToggle(false)`. `moreMenu_unbuiltRows_callComingSoon`: chạm `IMPORT`, `SOUND`, `REPLAY_TOUR`, mỗi dòng gọi `onMoreComingSoon` một lần. `moreMenu_rowsAtLeast48`: mọi dòng cao ít nhất 48 dp. `moreMenu_toolbarDoesNotMove`: đỉnh `TOOLBAR` khi menu mở bằng đỉnh khi menu đóng (sai số 0,5 dp); cùng câu ở test khung thấp dưới đây. `labels_notCut` và `labels_notCut_vi` (`@Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")` cho bản `_vi`), theo mẫu `assertOneLine` của `EditorEraserColorSheetsTest`: tên và dòng phụ của sáu dòng menu (dòng có công tắc chỉ còn khoảng 172 dp cho chữ) và chữ của hai chip (bật cả hai) mỗi chữ một dòng, không cắt ba chấm |
| KB-1, tiêu chí 5: menu ở khung thấp | Compose UI test (`EditorMoreMenuTest`, `@Config(qualifiers = "en-w360dp-h640dp-xxhdpi")`) | `moreMenu_small_scrollsToLastRow`: đỉnh `TOOLBAR` khi menu mở bằng đỉnh khi menu đóng (sai số 0,5 dp); đáy `MORE_MENU` không vượt đáy `TOOLBAR` và không vượt đáy `CANVAS_AREA`; `onNodeWithTag(REPLAY_TOUR).performScrollTo()` rồi dòng nằm trọn trong thẻ và `performClick` gọi `onMoreComingSoon` |
| KB-5, tiêu chí 5, 6: chip | Compose UI test (`EditorMoreMenuTest`, `NATIVE`) | `rulerChip_designTextAndPlace_tapTurnsOff`: thước có giá trị thì `RULER_CHIP` có chữ "Ruler on · tap to turn off", cao 30 dp (sai số 1), đỉnh dưới đáy `CANVAS`, đáy trên đỉnh dòng thời gian, giữa ngang (tâm cách tâm màn dưới 1 dp); vùng chạm ít nhất 48 dp (`touchBoundsInRoot`); chạm gọi `onRulerToggle(false)`. `symmetryChip_designTextAndPlace_tapTurnsOff`: tương tự với "Symmetry on · tap to turn off" và `onSymmetryToggle(false)`. `chips_hiddenWhenOff_andUnderBottomSheet`: tắt cả hai thì không có chip; đối chứng: thước bật, không bảng nào mở thì có `RULER_CHIP`; cùng trạng thái mà mở bảng `BRUSH` thì không còn `RULER_CHIP`. `chips_both_stacked_noOverlap`: bật cả hai thì hai chip không chồng nhau, chip thước ở trên. `chip_colors`: điểm nền chip (cách mép trái 4 dp, giữa chiều cao) là `primaryContainer`; điểm ảnh tối nhất trong khung chữ gần `onPrimaryContainer` (sai số 40 mỗi kênh, như các test màu có sẵn) |
| KB-5, tiêu chí 5, 6: thước và trục vẽ trên canvas | Compose UI test (`EditorMoreMenuTest`, `NATIVE`) | Mọi test của dòng này truyền `frame = sampleFrameContent()` vào `readyState` (với `frame = null`, `drawFrame` thoát sớm và không vẽ gì, test sẽ đỏ sai lý do hay qua sai). `ruler_drawnOverCanvas`: `ruler = Ruler.default(1080, 1920)` thì điểm ảnh ở tâm thước (đổi từ pixel canvas sang cửa sổ qua `boundsInWindow` của `CANVAS`) pha `secondary` (khác nền canvas trắng, kênh xanh lớn hơn kênh đỏ); `ruler = null` thì điểm đó trắng (đối chứng). `symmetryAxis_dashedAtMiddle`: `symmetry = true` thì trên cột giữa canvas có cả điểm pha `secondary` và điểm trắng (nét đứt) trong 40 dp đầu; `symmetry = false` thì cột đó trắng hết |
| KB-5, tiêu chí 5: cử chỉ thước | Compose UI test (`EditorCanvasGestureTest`) | Các test dùng `frame = sampleFrameContent()` (canvas cần khung để vẽ). `ruler_dragMiddle_movesRuler_noStroke`: thước tâm canvas, góc 0; một ngón kéo từ tâm thước 100 px màn sang phải: `rulerChanges` có một thước tâm dời đúng 100 px màn đổi sang pixel canvas (sai số 1), `strokes` rỗng. `ruler_midDrag_drawnAtNewPlace`: ngón đặt ở tâm thước, di 100 px sang phải mà chưa nhấc (`down`, `moveBy`), vẽ cửa sổ ra `Bitmap`: điểm ảnh ở chỗ thước mới (bên phải mép phải cũ của dải theo phương ngang, ngoài dải cũ) pha `secondary`; trước khi di, điểm đó trắng (đối chứng). Thêm câu (ghi chú 5 của rà soát): trong cùng lúc kéo một nét cọ khi đối xứng bật thì điểm đối xứng của ngón cũng có mực (test riêng `symmetry_midStroke_liveMirrorDrawn`, không có thước). `ruler_toolSelect_draggable`: công cụ `SELECT` (không vẽ bằng ngón), dựng màn với thước tắt, rồi đổi state sang thước bật (cùng composition, như khi bật từ menu); kéo phần giữa thước thì `rulerChanges` có một thước. `ruler_dragEnd_rotates`: kéo từ điểm ở 45% chiều dài bên phải tâm lên trên: góc mới khác góc cũ, tâm không đổi, `strokes` rỗng. `ruler_strokeOutside_drawsStroke`: nét bắt đầu ngoài dải vẫn tới `onStroke` với điểm thô (chiếu là việc của ViewModel), `rulerChanges` rỗng; đối chứng trong cùng test: một cú kéo một ngón bắt đầu ở tâm thước (trong dải) thì `rulerChanges` có đúng một thước và không thêm nét. `ruler_secondFingerDuringDrag_transformsCanvas_rulerUnchanged`: đặt ngón trong dải, đặt ngón thứ hai và kéo hai ngón: `rulerChanges` rỗng, canvas thu phóng (như test hai ngón có sẵn) |
| KB-1, trường hợp đặc biệt: dựng lại activity | Compose UI test (`EditorRouteTest`) | `recreate_keepsRulerAndSymmetry`: qua `EditorRoute` mở menu, chạm `RULER`, mở lại menu, chạm `SYMMETRY`; `ActivityScenario.recreate()`; còn `RULER_CHIP` và `SYMMETRY_CHIP`; chạm `RULER_CHIP` thì chip mất, `SYMMETRY_CHIP` còn |
| Giao diện menu, thước, đối xứng | Screenshot test (`EditorScreenScreenshotTest`) | `moreMenu_light`, `moreMenu_dark` (`sheet = MORE`, hai công tắc tắt như thiết kế), `ruler_light`, `ruler_dark` (`ruler = DesignRuler = Ruler.default(1080, 1920)`), `symmetry_light`, `symmetry_dark` (`symmetry = true`); bốn ảnh thước, đối xứng và `guides_small` truyền `frame = sampleFrameContent()` (không có khung thì thước và trục không vẽ); khung `en-w411dp-h891dp-xxhdpi`, `statusBar = DesignStatusBar`; `captureRoboImage("src/test/screenshots/EditorScreen_more-menu_light.png") { ... }` và tương tự cho năm ảnh kia. Không có hiệu ứng chạy mãi nên chụp bằng khối nội dung như các ảnh có sẵn, không cần dừng đồng hồ |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `moreMenu_small`: `captureRoboImage("src/test/screenshots/EditorScreen_more-menu_small.png")` (menu sáu dòng, cuộn ở đầu); `guides_small`: `captureRoboImage("src/test/screenshots/EditorScreen_guides_small.png")` (thước và đối xứng cùng bật, hai chip không che nút phát của dòng thời gian) |
| Đúng thiết kế (khi có `design/screens/`) | Screenshot test cùng tên với từng ảnh thiết kế, ảnh so sánh `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế | `EditorScreen_more-menu_light.png`, `EditorScreen_more-menu_dark.png`, `EditorScreen_ruler_light.png`, `EditorScreen_ruler_dark.png`, `EditorScreen_symmetry_light.png`, `EditorScreen_symmetry_dark.png`; sáu ảnh `_compare.png` trong `docs/features/editor/design/review/` và dòng của chúng trong `summary.md` |
| Ảnh thiết kế của ticket khác | Screenshot test | Ảnh thiết kế của ticket khác (T-018, T-022, T-023, T-024, T-025, T-027 tới T-039, T-041, T-060, T-062): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` |
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `EditorMoreMenuTest.moreMenu_sixRows_inDesignOrder_withText`, `rulerChip_designTextAndPlace_tapTurnsOff`, `symmetryChip_designTextAndPlace_tapTurnsOff` |
| Menu, bật tắt thước và đối xứng bằng chip trên app thật | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-026-menu-them-thuoc-doi-xung.txt`) | Vào dự án mới, mở menu (ảnh `menu`), bật "Ruler" (menu đóng, chip hiện, ảnh `ruler`), chạm chip (chip mất), bật "Symmetry" (ảnh `symmetry`), chạm chip. Bản nháp của tệp đã chạy `scripts/device-scenario.py check`: chỉ báo bốn tag mới chưa có trong code (`editor_ruler`, `editor_ruler_chip`, `editor_symmetry`, `editor_symmetry_chip`); phiên chạy lại lệnh này sau khi có code, phải qua |
| Cảm giác vẽ theo thước, dời và xoay thước bằng ngón | Kiểm tra thủ công (máy thật: khác, cảm giác chạm và độ chính xác của ngón thật trên màn cảm ứng; emulator chỉ có chuột) | Bật thước, vẽ vài nét dọc cạnh: nét thẳng trên cạnh; kéo giữa thước dời được; kéo đầu thước xoay được; hai ngón vẫn thu phóng canvas, thước đi theo canvas |
| Đối xứng gần trục và với cọ mờ | Kiểm tra thủ công (người: xem ảnh `symmetry` của kịch bản và ảnh so sánh, đánh giá nét chồng ở trục với cọ có độ mờ dưới 100%, câu hỏi 3) | Xem ảnh |

Mỗi dòng "Kiểm tra thủ công" ghi nơi chạy; `scripts/plan-check.py` báo lỗi dòng thiếu khi plan còn `draft` (quy tắc 11).

Nội dung tệp kịch bản (phiên chép nguyên văn vào `app/src/deviceScenarios/T-026-menu-them-thuoc-doi-xung.txt`): phần vào dự án mới chép từ `app/src/deviceScenarios/T-025-hinh-va-chu.txt` (từ `fresh` tới `wait id=editor_canvas 30`), dòng `ticket: T-026`, `timeout: 200`, `criterion:` như dòng emulator ở trên, rồi:

```
tap id=editor_more
wait id=editor_more_menu 10
expect text="Eyedropper"
expect text="Ruler"
expect text="Symmetry"
expect text="Import photo or video"
expect text="Sound"
expect text="Replay tour"
shot menu
tap id=editor_ruler
wait id=editor_ruler_chip 10
expect_no id=editor_more_menu
expect text="Ruler on · tap to turn off"
shot ruler
tap id=editor_ruler_chip
wait id=editor_canvas 10
expect_no id=editor_ruler_chip
tap id=editor_more
wait id=editor_more_menu 10
tap id=editor_symmetry
wait id=editor_symmetry_chip 10
expect text="Symmetry on · tap to turn off"
shot symmetry
tap id=editor_symmetry_chip
wait id=editor_canvas 10
expect_no id=editor_symmetry_chip
```

Thứ tự commit: commit test của bước 3 gồm mọi file test ở mục 3.2, `Fakes.kt` (tham số mới của `readyState`) và câu mới của `moreMenu_hasEyedropper_matchesDesign` (364 dp, đỏ trên code cũ 74 dp); khung thân rỗng đi cùng để biên dịch được. Ảnh chuẩn ghi ở bước 4: `timeout 20m ./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun --max-workers=2`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được thấy tám ảnh mới của mục 3.2; ảnh khác đổi thì trả bằng `git checkout -- <ảnh>`.

**Ngoại lệ viết test trước:** chuỗi trong `values/`, `values-vi/` và năm tệp biểu tượng (tài nguyên, kiểm gián tiếp qua test chữ và ảnh chuẩn); tệp kịch bản emulator (chạy ở `device-session` cuối phiên, không "thất bại trước" được); tám ảnh chuẩn mới và ảnh so sánh (sinh ra từ code ở bước 4). Test giữ hành vi, qua trước trên khung rỗng (chúng khóa điều không được đổi, không kiểm phần mới): `EditorCanvasGestureTest.ruler_secondFingerDuringDrag_transformsCanvas_rulerUnchanged` và `EditorGuidesTest.rulerOn_shapeNotSnapped`; phiên ghi chúng là test giữ hành vi ở bước 3, không coi việc chúng qua là lỗi của test viết trước.

### 4.1. Chạy thử

Không cần (E dưới 2). Plan không sửa lỗi giao diện; mọi số đo lấy từ `design/context/`. Đã chạy `scripts/device-scenario.py check` trên bản nháp của tệp kịch bản (kết quả ở dòng emulator của mục 4).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Nhiều phần trong `:feature:editor` (vẽ, ViewModel, menu, canvas, vùng làm việc), có đổi giao diện công khai của lớp (`FrameContent.draw`, `EditorSheetActions`, `MoreMenu`, `Ready`); một module |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế đã duyệt; AI tự quyết cách dời, xoay thước, cạnh nét bám, đối xứng cho tẩy, ba dòng "Coming soon" (câu hỏi 1 tới 6) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test tự động; cảm giác vẽ theo thước bằng ngón thật kiểm trên máy thật |
| D. Ảnh hưởng chéo | 1 | Chỉ trong module của feature; T-032, T-036, T-038, T-062 sau này sửa cùng `EditorSheets.kt`, `EditorViewModel.kt`, `EditorCanvas.kt`, nhưng đều chưa có plan (ba ticket đầu phụ thuộc T-026) |
| E. Độ mới của kỹ thuật | 1 | Biến thể nhỏ của mẫu có sẵn: cử chỉ một ngón và lớp vẽ tạm như khối chữ của T-025, bước gộp như `EraseAllStep`, phép chiếu điểm là hình học thường |
| **Tổng** | 6 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không file nào ngoài `:feature:editor`, ngoài kịch bản trong `app/src/deviceScenarios/` và ảnh so sánh của thiết kế. `FrameContent.draw` thêm tham số có mặc định.
- Task khác trong sprint có thể xung đột: T-036, T-032, T-038 (thay "Coming soon" của ba dòng bằng hành vi thật; giữ `onMoreComingSoon` tới khi dòng cuối được làm), T-062 (chọn vùng, sửa `EditorCanvas.kt`, `EditorViewModel.kt`).
- Đề xuất thứ tự chạy: trước T-036, T-032, T-038 (chúng phụ thuộc T-026); với T-062 thì trước hay sau đều được, task sau gộp cử chỉ của canvas.

## 7. Điều kiện dừng riêng

- Ảnh chuẩn có sẵn nào đổi sau lệnh ghi ảnh mà trả về bằng `git checkout` thì `verifyRoborazziDebug` đỏ (nghĩa là thước, trục hay menu lọt vào trạng thái khác): dừng.
- Nét cọ khi thước và đối xứng tắt khác hôm nay (test có sẵn của nét đỏ): dừng, không sửa test.

## 8. Câu hỏi cho người duyệt

1. Ba dòng "Import photo or video", "Sound", "Replay tour": ticket ghi "thêm các dòng còn lại" và kịch bản có KB-17, nhưng hành vi thật thuộc T-036, T-032, T-038 (đều phụ thuộc T-026). AI đề xuất dựng ba dòng đúng thiết kế, chạm thì báo "Coming soon"; KB-17 tiêu chí 4 kiểm ở T-038. Đồng ý không?
2. Thước và đối xứng chỉ giữ trong lúc dự án đang mở (kể cả khi xoay máy); mở dự án khác hay mở lại thì tắt, vì spec mục 6 không có dữ liệu này. Đồng ý không, hay cần nhớ theo dự án?
3. Đối xứng áp cho cọ và tẩy, không cho hình, chữ, tô (spec nói "nét vẽ"). Ảnh thiết kế vẽ nét đối xứng mờ 60%; AI ghi nét đối xứng đậm như nét gốc, vì đó là nét thật của tranh. Cọ có độ mờ dưới 100% thì chỗ hai nét chồng nhau gần trục đậm hơn. Đồng ý không?
4. Cách dùng thước: một ngón kéo phần giữa để dời, kéo 20% mỗi đầu để xoay quanh tâm; nét bám cạnh gần điểm đặt ngón; vị trí và góc mặc định như ảnh thiết kế (góc 18°). Thiết kế chỉ có ảnh tĩnh. Bật cả hai chế độ thì hai chip xếp chồng, chip thước ở trên. Đồng ý không?
5. Màu `#3D63DE` của thước và trục là "ngoài hệ thống"; AI làm tròn về `secondary` (`#2F6FE0` ở giao diện sáng), không thêm token. Đồng ý không?
6. Bật công tắc trong menu thì menu đóng (giống "Eyedropper"), để người dùng thấy ngay thước hay trục. Đồng ý không?
7. Ticket ghi rủi ro sơ bộ `low`, cỡ S; plan chấm Trung bình (6 điểm, mục 5) và `token_estimate` 25.8M (cỡ M): phạm vi gồm cử chỉ mới, 42 dòng ở mục 3.2 và 8 ảnh chuẩn, gần cỡ M nhưng vẫn vừa một lần chạy. Người duyệt có muốn tách thước và đối xứng thành hai task không? AI đề xuất giữ một task, vì chúng dùng chung `guide()`, menu và chip.

Ghi chú của rà soát độc lập, chưa sửa (người duyệt xem):

- Tiêu chí B có thể chấm 2 vì câu hỏi 1 và 4 ảnh hưởng cách làm; tổng 7 vẫn là Trung bình.
- Khi bật thước, `snap` kéo mọi nét ở bất kỳ đâu về cạnh thước: không vẽ tự do được tới khi tắt thước. Có thể thêm ngưỡng khoảng cách (chỉ bám khi điểm đầu gần cạnh); thuộc câu hỏi 4.
- Dòng log của `commitStroke` khi bọc trong `GroupStep`: đã định nghĩa ở mục 3.1 (b).
- Cọ có hạt (SPRAY, CHALK, GRAIN) có thể không đối xứng từng điểm ảnh vì hạt ngẫu nhiên; thuộc câu hỏi 3.
- Nét tạm qua `guide()` trên canvas: đã thêm `symmetry_midStroke_liveMirrorDrawn` ở `EditorCanvasGestureTest`.
- Công tắc Material 3 mặc định chỉ trùng thiết kế ở cỡ 52 × 32 dp; núm khi tắt 16 dp có viền 2 dp, thiết kế 24 dp.
- Bật cả hai chip thì cao 64 dp, hơn 41 dp trống dưới canvas: chip trên đè lên đáy canvas; thuộc câu hỏi 4. Chip nằm dưới lớp chặn chạm của menu (mục 3.1 c).
- Rủi ro của mục 3.4 thấp, vì `detectCanvasGestures` gọi `onStrokeCancel` trước `onTransform`.
- `pathData` của năm biểu tượng không kiểm được khi không có mạng; chỉ kiểm qua ảnh chuẩn và ảnh so sánh.
- Thước và trục không vào layer xuất: đã thêm câu khẳng định vào `rulerOn_strokeCommittedOnEdge`.

Phiên chính ghi thêm, sau rà soát (chưa sửa plan):

- Ngân sách kịch bản emulator: theo lần soạn plan T-027 cùng phiên, tổng `timeout` của các tệp trong `app/src/deviceScenarios/` hiện là khoảng 1520 giây. `DEVICE_SCENARIOS_BUDGET` của `scripts/device-session.sh` mặc định là 1600 giây. Thêm tệp `T-026-menu-them-thuoc-doi-xung.txt` với `timeout: 200` sẽ vượt ngân sách, và tệp có thể bị bỏ vì hết giờ.
- Plan T-027 (PR nháp cùng phiên) chọn nối bước vào cuối `T-025-hinh-va-chu.txt` thay vì tạo tệp mới.
- Người duyệt chọn một trong hai cách cho T-026: nối bước vào tệp có sẵn như T-027 (hai plan phải thống nhất tổng `timeout`), hoặc tăng ngân sách bằng một plan riêng.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ.
Đường làm nhanh (ADR-0048): tiêu đề "Làm nhanh YYYY-MM-DD, phiên bản plan N", ghi trong lần đẩy cuối của PR, sau rà soát độc lập và trước CI; Kết quả ghi "merge bằng PR này", Kết quả CI ghi "CI của PR này", bỏ dòng Cần người xem sáng nay, ghi việc cần người kiểm. -->
