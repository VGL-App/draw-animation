---
ticket: T-027
title: Layer 1 đến 5
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 25.8M        # trung vị cỡ M của scripts/token-usage.py estimate (21 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-027: LAYER 1 ĐẾN 5

## 1. Tóm tắt

Thêm bảng "Layers" mở từ ô layer của cột phải: số layer trên giới hạn, danh sách layer (trên cùng ở đầu) có tay kéo, ảnh nhỏ, tên, nút ẩn hiện, nút thêm layer và dòng "5 layers are free...". ViewModel giữ layer đang chọn (thay cho "layer trên cùng" hiện nay), thêm layer (một bước hoàn tác), đổi thứ tự, ẩn hiện; danh sách layer ghi vào `project.json` trong vòng lưu sẵn có của T-020 qua hàm mới `EditorRepository.saveLayers`. Kiểm bằng unit test ViewModel và `FrameContent`, test giao diện Robolectric cho bảng, screenshot test cùng tên ảnh thiết kế `layers` và các bước nối vào một kịch bản emulator.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-6 | Khi chạm biểu tượng layer ở cột phải thì bảng "Layers" mở, hiện số layer đang dùng trên giới hạn ("3 / 5"), danh sách layer có tay kéo, tên, nút ẩn hiện, và dòng "5 layers are free. Layers 6 to 10 unlock for this project with one ad." | Bảng đáy như các bảng của T-022, T-060 (`SheetFrame` với `trailing` là số đếm và nút thêm, thay nút đóng, như thiết kế). Số đếm là `số layer / giới hạn`, giới hạn 5, hoặc 10 khi `project.extraLayersUnlocked`. Danh sách theo thiết kế: layer trên cùng ở đầu, layer đang chọn nền `primaryContainer`, layer ẩn có ảnh nhỏ mờ 40% và tên màu `onSurfaceVariant`. Ảnh nhỏ của dòng vẽ ô của layer đó ở khung đang mở. Đóng bảng bằng Back hay chạm lại ô layer (thiết kế không có nút đóng, câu hỏi 2) |
| KB-6 | Khi bấm thêm layer và dự án có dưới 5 layer (hay dưới 10 khi đã mở) thì layer mới được thêm và chọn | Layer mới rỗng, hiện, tên "Layer N" (N là số layer sau khi thêm, có thể trùng tên cũ), đặt ngay trên layer đang chọn (câu hỏi 3), thành layer đang chọn. Thêm layer là một bước của lịch sử hoàn tác (KB-11; ticket T-021 ghi bước thêm layer do T-027 đăng ký). Đã đủ giới hạn: lời mời mở layer 6 là T-028; ticket này chỉ báo "Coming soon" như các nút chưa làm (T-018) và không thêm gì |
| KB-6 | Khi kéo tay kéo thì thứ tự layer đổi và canvas vẽ theo thứ tự mới; khi bấm ẩn thì layer không hiện trên canvas và lúc phát | Kéo tay kéo của một dòng lên hay xuống, thả ra thì layer chuyển tới vị trí dưới ngón (bước 60 dp, là cao dòng 56 cộng khoảng cách 4). Ẩn hiện đổi `Layer.visible`. Canvas vẽ theo `FrameContent.layers`, sắp lại tại chỗ. "Lúc phát" (T-035 chưa có), xuất và ảnh nhỏ dùng `StoreFrameRenderer` của `:core:project`, đã vẽ theo thứ tự `project.layers` và bỏ layer ẩn: ticket này chỉ cần ghi danh sách layer vào `project.json`. Đổi thứ tự và ẩn hiện không là bước hoàn tác (KB-11 chỉ kể thêm, xóa layer; câu hỏi 4). Vẽ vào layer đang ẩn thì thao tác bị bỏ (câu hỏi 5) |
| KB-6 | Khi dự án có 200 khung và 5 layer thì người dùng không gặp màn khóa hay lời mời nào | Giới hạn chỉ tính số layer, không tính số khung: dự án 200 khung, 4 layer thêm được layer thứ 5, không có hiệu ứng nào (không `ComingSoon`, không lời mời). Ticket này không có màn khóa nào khác |
| KB-1 (phần layer) | Khi xoay máy hay ứng dụng bị hệ thống dừng tạm rồi quay lại thì khung, layer, công cụ đang chọn giữ nguyên | Layer đang chọn giữ trong `SavedStateHandle` (khóa `layer`, giá trị là mã layer). Mở lại mà mã không còn trong dự án thì chọn layer trên cùng |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_layers_light`, `EditorScreen_layers_dark`; số liệu ở `design/context/EditorScreen_layers_light.md` và `_dark.md`.

ADR liên quan: ADR-0001 (chỉ sửa `:feature:editor`), ADR-0019 (log), ADR-0020 (screenshot cùng tên thiết kế), ADR-0029, ADR-0031 (mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

Làm theo mẫu bảng đáy của T-022, T-060, T-025 (`EditorSheet`, `EditorSheetHost`, `SheetFrame`, `EditorSheetActions`) và mẫu bước hoàn tác của T-021 (`EditorStep`, `UndoHistory`).

**Mô hình trong màn vẽ.**

- `EditorUiState.Ready`: bỏ thuộc tính tính sẵn `activeLayerId` (layer trên cùng), thay bằng trường `activeLayerId: LayerId` có trong constructor; thêm `val layerLimit: Int get() = if (project.extraLayersUnlocked) ToolLimits.EXTRA_LAYER_LIMIT else ToolLimits.FREE_LAYER_LIMIT` (10 và 5) và `val activeLayerVisible: Boolean` (đọc từ `project.layers`). Mọi chỗ đang đọc `current.activeLayerId` giữ nguyên tên.
- `EditorSheet.LAYERS` (ở đáy, `atBottom` đúng).
- `FrameContent.kt`: `LayerCell.visible` thành `var` với `internal set`; `FrameContent.layers` thành `var` với `internal set` (tham số constructor giữ tên và vị trí, `copyArea` và `findFillArea` không đổi). Hàm mới `fun arrange(layers: List<Layer>)`: dựng lại danh sách ô theo đúng thứ tự `layers` (dưới lên trên), ô cùng mã giữ nguyên đối tượng và ảnh, `visible` lấy theo `Layer`; mã chưa có thì thêm `LayerCell(id, visible, null)` (ô rỗng, không cấp ảnh); ô có mã không còn trong `layers` bị bỏ khỏi danh sách, ảnh không `recycle` (Compose có thể còn vẽ khung cũ một lần, như chú thích của lớp).
- Tệp mới `drawing/LayerStep.kt`: `class AddLayerStep(val layer: Layer, val index: Int, val previousActive: LayerId) : EditorStep`, `frameId = null` (bước của cả dự án; `frameFor` có sẵn trả khung đang mở), `label = "layer_add"`. `undo(frame)` và `redo(frame)` luôn trả `true` (không có điểm ảnh nào để trả; khung có thể `null`). Thêm vào `EditorStep` hàm mặc định `fun projectAfter(project: Project, undo: Boolean): Project = project`; `AddLayerStep` trả dự án bỏ layer (undo) hay chèn lại `layer` ở `index` (redo; `index` lớn hơn cỡ danh sách thì chèn cuối).

**ViewModel (`EditorViewModel.kt`).**

- `open()`: đọc `savedState[KEY_LAYER]` (chuỗi mã layer), dùng nếu có trong `project.layers`, nếu không lấy layer trên cùng; ghi lại khóa mỗi khi đổi layer đang chọn.
- `onLayerSelect(id)`: chỉ đổi `activeLayerId` và khóa; log `info` `"Layer: select index=<i>"` (chỉ số, không tên).
- `onLayerAdd(name: String)`: tên do màn hình đưa vào từ chuỗi (ViewModel không giữ `Context`, như `firstLayerName` của `Project.create`). Khi `project.layers.size >= layerLimit`: gửi `EditorEffect.ComingSoon`, log `info` `"Layer add: limit"`, không đổi gì (T-028 thay bằng lời mời). Còn lại: chờ `historyJob` như `afterHistory`, tạo `Layer(LayerId.random(), name, visible = true)`, chèn ngay trên layer đang chọn, `applyLayers(newLayers, active = layer mới)`, đẩy `AddLayerStep` vào lịch sử (`pushStep`), log `info` `"Layer add: count=<n>"`.
- `onLayerMove(id, toIndex)`: `toIndex` là chỉ số trong `project.layers` (dưới lên trên); bỏ qua khi mã không có hay vị trí không đổi; `applyLayers`, log `info` `"Layer move: from=<a> to=<b>"`. Không vào lịch sử.
- `onLayerVisibilityToggle(id)`: đảo `visible`, `applyLayers`, log `info` `"Layer visibility: index=<i> visible=<b>"`. Không vào lịch sử.
- `applyLayers(layers, active)` (riêng): `state.update` với `project.copy(layers = layers)` và `activeLayerId`, gọi `frame?.arrange(layers)`, tăng `revision` để canvas vẽ lại, đặt `layersStale = true`, `thumbnailStale = true`, rồi `markUnsaved()`.
- `applyStep`: sau khi `step.undo`/`step.redo` trả `true`, nếu `step.projectAfter(...)` khác dự án hiện có thì `applyLayers` với dự án mới; layer đang chọn: undo thêm layer mà layer bị bỏ là layer đang chọn thì về `previousActive` (nếu còn trong dự án) hay layer trên cùng; redo chọn lại `layer.id`.
- `showFrame`: khung lấy từ bộ nhớ (`unpackedFrames`, khung giữ vì nén lỗi) được `arrange(project.layers)` trước khi hiện, vì nó có thể mang thứ tự cũ; khung đọc mới đã theo `project.layers` (`loadFrame`).
- Vẽ vào layer ẩn: `commitStroke`, `commitFill`, `commitShape`, `commitText` bỏ thao tác khi `!current.activeLayerVisible` (trả sớm, không bước, không `markUnsaved`), log `debug` `"<tool>: layer hidden"`. "Erase on all layers" giữ như T-060 (chỉ layer đang hiện).
- Lưu: trường `layersStale`. `saveRound` sau phần ghi ô (hay khi không có ô nào): nếu `layersStale` thì đặt `false` rồi gọi `repository.saveLayers(project.id, <project.layers của state lúc gọi>)`; kết quả đi qua cùng nhánh như ô (`SAVED` xóa cờ lỗi, `NO_SPACE`/`FAILED` đặt lại `layersStale = true` rồi `onFailed`, `GONE` như ô). Nhánh "không có gì để ghi" chỉ chạy khi cả ô lẫn layer đều không có. `updateSaveStatus` coi `layersStale` là chưa lưu. Mọi lần ghi đi qua `requestSave` (một vòng tại một lúc), nên lần ghi `project.json` của `saveCells` (giữ danh sách layer cũ trên đĩa) luôn xong trước `saveLayers` và không đè danh sách mới.

**Kho (`data/`).** `EditorRepository.saveLayers(id: ProjectId, layers: List<Layer>): SaveOutcome`, không ném lỗi. `DefaultEditorRepository`: đọc dự án đã lưu (`store.read`; không `Ok` thì `GONE`), gọi `projects.save(stored.copy(layers = layers))` (`ProjectRepository.save` có sẵn, không sửa `:core:project`), đổi `ProjectFailure` sang `SaveOutcome` như `saveCells`; bắt `IOException` thành `FAILED` và log `warn` chỉ tên lớp lỗi. Ô của layer bị bỏ (hoàn tác thêm layer sau khi đã lưu ô) ở lại trên đĩa như tệp không ai dùng; câu hỏi 6.

**Giao diện.**

- `EditorWorkspace.kt`: ô layer gọi `onSheetOpen(LAYERS)` thay cho `onComingSoon`; khi bảng `LAYERS` đang mở thì gọi `onDismiss` (chạm lại để đóng).
- `EditorSheets.kt`: nhánh `EditorSheet.LAYERS -> SheetFrame(title "Layers", trailing = { số đếm; nút thêm })`. Số đếm `labelLarge`, màu `onSurfaceVariant`, chuỗi `editor_layers_count` (`%1$d / %2$d`, `translatable="false"`); nút thêm `IconButton` 48 dp, `ic_editor_add`, mô tả `editor_layer_add`, gọi `actions.onLayerAdd(<chuỗi editor_layer_default_name với số layer + 1>)`. Thân: `Column` cách nhau `Spacing.xs` gồm các dòng `LayerRow` theo thứ tự đảo của `project.layers`, rồi dòng `editor_layers_free` (`bodySmall`, `onSurfaceVariant`). `LayerRow`: cao 56, bo 8, lề trái 12, phải 4, các phần cách nhau 12; nền `primaryContainer` khi là layer đang chọn, trong suốt khi không; tay kéo `ic_editor_drag_indicator` 20 dp `onSurfaceVariant` trong vùng chạm 48 dp; ảnh nhỏ 40 × 40 bo 8 nền `canvas` của `AppTheme`, vẽ ô của layer ở khung đang mở thu vừa khung (giữ tỉ lệ), mờ 40% khi ẩn; tên `bodyLarge` một dòng, cắt ba chấm, màu `onPrimaryContainer` (đang chọn), `onSurface` (hiện), `onSurfaceVariant` (ẩn); nút ẩn hiện 48 dp, `ic_editor_visibility` hay `ic_editor_visibility_off` 22 dp `onSurfaceVariant`, mô tả `editor_layer_hide` hay `editor_layer_show`. Chạm vào dòng (ngoài các nút) gọi `onLayerSelect`. Số liệu theo `design/context/EditorScreen_layers_light.md`, mục 3.
- Kéo: tay kéo có `pointerInput` dùng `awaitEachGesture { val down = awaitFirstDown(requireUnconsumed = false); down.consume(); drag(down.id) { change -> dy += change.position.y - change.previousPosition.y; change.consume() } }`, giống mẫu `CanvasGestures.kt`; mọi thay đổi bị `consume()` ngay từ lúc chạm để cột cuộn của `SheetFrame` không cuộn (đã chạy thử, mục 4.1). Trong lúc kéo, dòng dịch theo ngón (`offset`, `zIndex(1f)`); khi nhấc (`drag` trả `true`): vị trí hiển thị mới là `layerDropIndex(from, dy, 60 dp, size)` rồi đổi sang chỉ số `project.layers` (`size - 1 - hiển thị`) và gọi `onLayerMove`. Cử chỉ bị hủy (`drag` trả `false`) thì dòng về chỗ cũ, không gọi gì. Hàm thuần `layerDropIndex(fromDisplay, dyPx, pitchPx, size): Int` (`(from + round(dy / pitch)).coerceIn(0, size - 1)`) trong `EditorSheets.kt` để unit test.
- `EditorSheetActions`: thêm `onLayerAdd: (String) -> Unit`, `onLayerSelect: (LayerId) -> Unit`, `onLayerMove: (LayerId, Int) -> Unit`, `onLayerVisibilityToggle: (LayerId) -> Unit`, đều có mặc định rỗng. `EditorScreen.kt` nối vào ViewModel, thêm thẻ test vào `EditorTestTags`: `LAYERS_COUNT = "editor_layers_count"`, `LAYER_ADD = "editor_layer_add"`, `LAYERS_FREE = "editor_layers_free"`, `fun layerRow(i)`, `layerHandle(i)`, `layerVisibility(i)`, `layerThumb(i)` (`editor_layer_row_<i>` và tương tự, `i` là vị trí hiển thị, 0 là trên cùng).
- Chuỗi mới (`values/` và `values-vi/`): `editor_layers_free` "5 layers are free. Layers 6 to 10 unlock for this project with one ad." / "5 layer miễn phí. Layer 6 đến 10 mở cho dự án này bằng một quảng cáo."; `editor_layer_default_name` "Layer %1$d" / "Layer %1$d"; `editor_layer_add` "Add layer" / "Thêm layer"; `editor_layer_hide` "Hide layer" / "Ẩn layer"; `editor_layer_show` "Show layer" / "Hiện layer"; `editor_layer_drag` "Drag to reorder" / "Kéo để đổi thứ tự" (mô tả của tay kéo); `editor_layers_count` chỉ ở `values/`, `translatable="false"`. Tên bảng dùng chuỗi có sẵn `editor_layers`.
- Biểu tượng mới (vector Material Symbols Rounded, cùng nguồn và kiểu như các `ic_editor_*` có sẵn): `ic_editor_drag_indicator.xml`, `ic_editor_visibility.xml`, `ic_editor_visibility_off.xml`.

**Bộ nhớ.** Năm layer ở 1080p là tối đa 40 MB ảnh cho khung đang mở; ticket này vẫn giải mã ô của mọi layer, kể cả layer ẩn (bật hiện không phải đọc lại). T-028 (tới 10 layer) xét lại; câu hỏi 7.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `activeLayerId` thành trường; `layerLimit`, `activeLayerVisible` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `EditorSheet.LAYERS`; `ToolLimits.FREE_LAYER_LIMIT = 5`, `EXTRA_LAYER_LIMIT = 10` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `onLayerSelect`, `onLayerAdd`, `onLayerMove`, `onLayerVisibilityToggle`, `applyLayers`, khóa `KEY_LAYER`, `layersStale` trong `saveRound` và `updateSaveStatus`, `projectAfter` trong `applyStep`, `arrange` trong `showFrame`, bỏ thao tác vẽ vào layer ẩn |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Nhánh `LAYERS`, `LayersSheetBody`, `LayerRow`, kéo trên tay kéo, `layerDropIndex`, 4 callback mới của `EditorSheetActions`; tham số `scrollable` của `SheetFrame` (dự phòng) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Ô layer mở và đóng bảng `LAYERS` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối 4 callback vào ViewModel; thẻ test mới trong `EditorTestTags` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | `layers` và `LayerCell.visible` đổi được trong module; `arrange(layers)` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/EditorStep.kt` | Hàm mặc định `projectAfter(project, undo)` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/LayerStep.kt` | `AddLayerStep` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `saveLayers(id, layers): SaveOutcome` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài `saveLayers` qua `ProjectRepository.save` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 7 chuỗi mới (mục 3.1) |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | 6 chuỗi tiếng Việt |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_drag_indicator.xml` | Biểu tượng tay kéo |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_visibility.xml` | Biểu tượng đang hiện |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_visibility_off.xml` | Biểu tượng đang ẩn |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository.saveLayers` (ghi các lần gọi vào `savedLayers` và thứ tự gọi vào `calls`, kết quả đặt được qua `saveLayersOutcome`); `sampleLayersProject(frames = 48)`: 4 layer như thiết kế (dưới lên: Background, Sketch ẩn, Shadow, Ball) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorLayersTest.kt` | Unit test ViewModel (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorLayersSheetTest.kt` | Test giao diện Robolectric của bảng (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/LayerStepTest.kt` | `FrameContent.arrange`, `AddLayerStep`, `layerDropIndex` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Test `saveLayers` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | `layers_light`, `layers_dark`, `layers_small` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | `notBuiltControls_callComingSoon` bỏ ô layer; test mới `layersCell_opensLayersSheet` (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorEraserColorSheetsTest.kt` | Câu "layers: still Coming soon (T-027)" của `optionsColumn_opensSheets_showsColor` viết lại (mục 3.5) |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_layers_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_layers_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_layers_small.png` | Ảnh chuẩn mới |
| Tạo | `docs/features/editor/design/review/EditorScreen_layers_light_compare.png` | Ảnh so sánh của `scripts/design-compare.sh editor` |
| Tạo | `docs/features/editor/design/review/EditorScreen_layers_dark_compare.png` | Ảnh so sánh |
| Sửa | `docs/features/editor/design/review/summary.md` | Hai dòng mới do `design-compare.sh` ghi |
| Sửa | `app/src/deviceScenarios/T-025-hinh-va-chu.txt` | Nối các bước bảng "Layers" vào cuối, `timeout` 200 thành 260 (mục 6: ngân sách kịch bản) |

`docs/features/editor/design/review/summary.md` và hai ảnh `_compare.png` do `scripts/design-compare.sh editor` ghi lại. Script vẽ lại cả thư mục `review/`: phiên trả mọi ảnh `_compare.png` khác đã đổi vì nhiễu bằng `git checkout -- <ảnh>`, và giữ trong `summary.md` chỉ hai dòng `layers` đổi (dòng phần trăm nào khác đổi vì nhiễu thì giữ bản của nhánh chính). Các nơi khác có chữ `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` là chương trình ghi ra chính tệp này (plan không sửa, chỉ chạy); `scripts/device-session.sh` và `.github/workflows/device-session.yml` nói tới `summary.md` của thư mục phiên thử, một tệp khác cùng tên; `scripts/tests/run.sh` kiểm các script đó trên dữ liệu thử của riêng nó.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có. Bảng nằm sau cờ `EDITOR` có sẵn của màn vẽ.
- Quảng cáo: Không chạm. `editor_rw_layer` (layer 6 đến 10) là T-028; ticket này báo "Coming soon" khi đủ giới hạn.
- Sự kiện phân tích: Không chạm. `project_open` vẫn gửi `layer_count` như cũ.
- File R2: Không chạm.
- Dữ liệu: `project.json` ghi lại danh sách layer (thứ tự, `visible`, layer mới) qua `ProjectRepository.save` có sẵn; định dạng không đổi (`Layer` đã có `visible`), không tăng phiên bản định dạng. Không khóa DataStore mới. `SavedStateHandle` thêm khóa `layer`.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `awaitEachGesture`, `awaitFirstDown`, `drag` (Compose Foundation), `offset`, `zIndex` (Compose UI và Foundation) đã có trên classpath biên dịch của `:feature:editor` (dùng ở `CanvasGestures.kt`; `drag` đã gọi trong lần chạy thử ở mục 4.1).

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** kéo trên tay kéo nằm trong cột cuộn của `SheetFrame`. Lần chạy thử (mục 4.1) cho thấy tay kéo nhận cử chỉ và cột không cuộn trên Robolectric, nhưng bảng thật còn có `detectTapGestures` của `SheetFrame` và `clickable` của dòng.
- **Điều kiện chuyển:** test `EditorLayersSheetTest.dragHandle_upOneRow_reportsMove` vẫn đỏ vì không có lời gọi `onLayerMove` hay vì cột cuộn dịch, sau 2 lần sửa phần cử chỉ.
- **Cách làm thay:** bỏ cuộn khỏi thân bảng `LAYERS`: thêm tham số `scrollable: Boolean = true` cho `SheetFrame`, bảng này truyền `false` (5 dòng và dòng chữ vừa 272 dp của thiết kế); trên khung thấp bảng giới hạn cao bằng vùng dưới thanh tiêu đề. Chỉ sửa `EditorSheets.kt` (đã có ở mục 3.2), test và tiêu chí giữ nguyên; `smallScreen_layersSheet_allRowsReachable` vẫn phải qua, nếu khung 360 × 640 không chứa đủ 5 dòng và nút thêm khi không cuộn thì không dùng phương án này mà dừng task.

### 3.5. Hành vi đã có bị đổi

Bắt đầu từ `scripts/existing-tests.py` (mục 4.1). Các hành vi đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Ô layer của cột phải báo "Coming soon" | Ô layer mở bảng `LAYERS` (`onSheetOpen(LAYERS)`) | `EditorScreenTest.notBuiltControls_callComingSoon` (danh sách 6 nút có `EditorTestTags.LAYERS`) | Viết lại tại chỗ: bỏ `LAYERS` khỏi danh sách, `assertEquals(5, notBuilt.size)`, các nút còn lại giữ câu cũ. Thêm `EditorScreenTest.layersCell_opensLayersSheet`: chạm `editor_layers` gọi `onSheetOpen(EditorSheet.LAYERS)` đúng 1 lần, `onComingSoon` 0 lần |
| Như trên | Như trên | `EditorEraserColorSheetsTest.optionsColumn_opensSheets_showsColor`: `assertEquals("layers: still Coming soon (T-027)", 1, comingSoonCalls)` | Câu mới: sau chạm `SIZE` (công cụ tẩy) rồi `LAYERS`, `sheets` kết thúc bằng `ERASER, LAYERS` và `comingSoonCalls == 0`, thông điệp `"layers: opens the Layers sheet"` |
| Nét, tô, hình, chữ vào layer trên cùng (`activeLayerId` tính từ `project.layers.last()`) | Vào trường `activeLayerId` của `Ready`, mặc định layer trên cùng khi mở | `EditorViewModelTest.stroke_bumpsRevisionOnTopLayer`; các test tô, hình, chữ, tẩy đọc ô layer trên cùng | Giữ: khi mở, mặc định vẫn là layer trên cùng. Test dựng `EditorUiState.Ready(...)` trực tiếp (như `readyState()` trong các test giao diện) phải truyền `activeLayerId` (dữ liệu thiếu phần plan thêm, ADR-0029): truyền `project.layers.last().id`, câu khẳng định không đổi |
| `FrameContent.layers` và `LayerCell.visible` cố định sau khi dựng | Đổi được trong module qua `arrange` | `FrameContentTest`, `EraseAllTest`, `FillStepTest` (đọc `layers`, `visible`) | Giữ: chỉ thêm khả năng đổi |
| Bố cục màn vẽ khi không mở bảng nào (thanh tiêu đề, thanh công cụ, cột phải, canvas, dòng thời gian) | Không đổi: ô layer giữ chỗ, cỡ và biểu tượng; chỉ đổi việc khi chạm | Nhóm "Cần xem trước" của `existing-tests.py`: `EditorScreenTest.everyControl_reachable`, `canvasRatio_kept`, `canvas916_atLeastHalfHeight`, `small_canvasAtLeastHalfHeight`, các test `matchesDesignNumbers` của các bảng khác | Giữ: không câu nào đổi; các bảng khác không chạm |
| `saveRound` không có ô thì không ghi gì | Không có ô nhưng `layersStale` thì gọi `saveLayers` | `EditorAutosaveTest` (không có nét thì không ghi, trạng thái `SAVED`) | Giữ: các test đó không đổi layer nên `layersStale` sai và vẫn không ghi gì |

## 4. Kiểm thử

Dữ liệu chung: `sampleLayersProject()` của `Fakes.kt` là dự án 48 khung, 4 layer (dưới lên trên) Background, Sketch (ẩn), Shadow, Ball. ViewModel dựng như `EditorViewModelTest` (`MainDispatcherRule`, `runTest`, `FakeEditorRepository`, `RecordingAppLogger`), canvas 1080 × 1920; `line()` như `EditorUndoTest`. "Vị trí hiển thị" 0 là dòng trên cùng của bảng (layer trên cùng). Test giao diện dựng `EditorScreen` không trạng thái với `Ready` của dự án này, bảng `LAYERS` mở, layer đang chọn là Ball, qualifiers `en-w411dp-h891dp-xxhdpi` trừ khi ghi khác.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-6, tiêu chí 1: mở, đóng bảng | Compose UI test | `EditorScreenTest.layersCell_opensLayersSheet` (mục 3.5); `EditorLayersSheetTest.layersCellAgain_closesSheet`: bảng đang mở, chạm `editor_layers` gọi `onDismiss` 1 lần, không gọi `onSheetOpen` |
| KB-6, tiêu chí 1: nội dung bảng | Compose UI test | `EditorLayersSheetTest.sheet_showsCountRowsAndFreeLine`: có chữ "Layers", `editor_layers_count` là "4 / 5"; 4 dòng `editor_layer_row_0..3` theo thứ tự tên "Ball", "Shadow", "Sketch", "Background"; mỗi dòng có `editor_layer_handle_i` và `editor_layer_visibility_i`; nút ẩn hiện dòng 2 (Sketch) có mô tả "Show layer", các dòng khác "Hide layer"; `editor_layers_free` đúng câu của spec. Đối chứng: cùng dự án với `extraLayersUnlocked = true` cho "4 / 10" |
| KB-6, tiêu chí 1: số liệu thiết kế | Compose UI test `@GraphicsMode(NATIVE)` | `EditorLayersSheetTest.sheet_matchesDesignNumbers`: dòng cao 56 dp; khoảng cách đỉnh dòng 1 trừ đáy dòng 0 là 4 dp; dòng rộng 363 dp ở khung 411; ảnh nhỏ 40 × 40 dp; nút ẩn hiện và nút thêm 48 × 48 dp; dung sai 1 dp |
| KB-6, tiêu chí 1: dòng đang chọn và dòng ẩn | Compose UI test `@GraphicsMode(NATIVE)` | `EditorLayersSheetTest.selectedRow_isPrimaryContainer_onDrawnWindow`: vẽ `decorView` ra `Bitmap`, điểm giữa khoảng trống giữa ảnh nhỏ và tên của dòng 0 (cách mép phải ảnh nhỏ 6 dp, giữa chiều cao dòng) có màu `primaryContainer` của theme sáng (dung sai 2 mỗi kênh); cùng điểm ở dòng 1 có màu `surfaceContainerHigh`. `hiddenRow_thumbnailFaded`: điểm giữa ảnh nhỏ (ô rỗng, nền `canvas` trắng) của dòng 2 khác trắng và khác cùng điểm ở dòng 1 (trắng), vì mờ 40% trên nền bảng |
| KB-6, tiêu chí 1: chữ không bị cắt | Compose UI test | `EditorLayersSheetTest.freeLine_notCut_en_vi`: ở `en` và `vi` (khung 411 và 360), dòng `editor_layers_free` không có dòng nào `isLineEllipsized`, `getLineRight` của mọi dòng không quá bề rộng node (qua `GetTextLayoutResult`) |
| KB-6, tiêu chí 1: chữ đúng bảng chữ thiết kế | Compose UI test | `EditorLayersSheetTest.texts_matchDesignTable`: "Layers" và "5 layers are free. Layers 6 to 10 unlock for this project with one ad." đúng từng ký tự như bảng chữ ở `design/README.md`, các dòng của trạng thái `layers` |
| KB-6, tiêu chí 1: vùng chạm | Compose UI test | `EditorLayersSheetTest.touchTargets_atLeast48dp`: nút thêm, mỗi nút ẩn hiện, mỗi tay kéo (thẻ đặt trên vùng chạm 48 dp, biểu tượng 20 dp bên trong) ít nhất 48 × 48 dp |
| KB-6, tiêu chí 2: thêm layer | Unit test ViewModel | `EditorLayersTest.add_belowLimit_addsAboveActiveAndSelects`: mở `sampleLayersProject()`, `onLayerSelect(Shadow)`, `onLayerAdd("Layer 5")`: `project.layers` dưới lên là Background, Sketch, Shadow, Layer 5, Ball; layer mới `visible`, `activeLayerId` là layer mới; `frame.layers` cùng thứ tự, ô mới `bitmap == null`; `revision` tăng; `saveStatus` là `UNSAVED`; `canUndo` đúng; log có `"Layer add: count=5"` |
| KB-6, tiêu chí 2: đủ giới hạn | Unit test ViewModel | `EditorLayersTest.add_atFive_comingSoonNothingAdded`: dự án 5 layer chưa mở thêm: `onLayerAdd` gửi `ComingSoon` đúng 1 lần, `project.layers` giữ 5, `canUndo` không đổi, log `"Layer add: limit"`. `add_unlocked_upToTen`: `extraLayersUnlocked = true` và 5 layer: thêm thành 6, không hiệu ứng nào; 10 layer thì `ComingSoon` |
| KB-6, tiêu chí 2: nét vào layer mới | Unit test ViewModel | `EditorLayersTest.strokeAfterAdd_drawsIntoNewLayer`: thêm layer, `onStroke(line())`: ô layer mới có mực ở (200, 200), ô Ball không có ảnh. Đối chứng: trước khi thêm, cùng nét vào Ball |
| KB-6, tiêu chí 2 và KB-11: hoàn tác thêm layer | Unit test ViewModel | `EditorLayersTest.undoAdd_removesLayerRestoresActive_redoAddsBack`: chọn Shadow, thêm, `onUndoClick()`: 4 layer như cũ, `activeLayerId` là Shadow, `frame.layers` 4 ô, `canRedo` đúng; `onRedoClick()`: layer cùng mã trở lại đúng chỗ và được chọn. `undoAdd_afterStroke_strokeUndoneFirst`: thêm, vẽ một nét vào layer mới, hoàn tác 1 lần: layer còn, (200, 200) trong suốt; lần 2: layer mất |
| KB-6, tiêu chí 2: chọn layer | Unit test ViewModel | `EditorLayersTest.select_strokeGoesToSelected`: `onLayerSelect(Background)`, vẽ: ô Background có mực, ô Ball không; log `"Layer: select index=0"` |
| KB-6, tiêu chí 3: đổi thứ tự | Unit test ViewModel | `EditorLayersTest.move_reordersProjectAndFrame`: `onLayerMove(Ball, 0)`: `project.layers` dưới lên là Ball, Background, Sketch, Shadow; `frame.layers` cùng thứ tự và cùng đối tượng `LayerCell` (so `===`); `revision` tăng; `canUndo` không đổi. `move_sameIndex_nothing`: `onLayerMove(Ball, 3)` không đổi `revision`, giữ `SAVED` |
| KB-6, tiêu chí 3: canvas vẽ theo thứ tự mới | Unit test Robolectric `NATIVE` | `LayerStepTest.arrange_drawsInNewOrder`: khung 200 × 400 hai layer, dưới đỏ đặc, trên xanh đặc cùng chỗ; `draw` lên `Bitmap`: (100, 100) xanh; `arrange([trên, dưới])` rồi vẽ lại: đỏ. `arrange_hidden_notDrawn`: layer trên `visible = false`: đỏ; cả hai ẩn: màu nền |
| KB-6, tiêu chí 3: `arrange` thêm, bỏ ô | Unit test Robolectric `NATIVE` | `LayerStepTest.arrange_addsEmptyCell_dropsMissing`: mã mới thành ô `bitmap == null`, `visible` theo `Layer`; mã không còn bị bỏ; ô giữ lại là cùng đối tượng, ảnh cùng đối tượng |
| KB-6, tiêu chí 3: ẩn hiện | Unit test ViewModel | `EditorLayersTest.toggleVisibility_hidesOnCanvas`: `onLayerVisibilityToggle(Ball)`: Ball trong `project.layers` có `visible == false`, ô Ball của `frame` `visible == false`, `revision` tăng, `UNSAVED`; gọi lần nữa thì `true` |
| KB-6, tiêu chí 3: lúc phát và xuất theo `project.json` | Unit test ViewModel | `EditorLayersTest.layerChanges_savedWithAutosave`: `onLayerMove(Ball, 0)` rồi ẩn Ball, `advanceTimeBy(25_001)`: `repository.savedLayers` có đúng 1 lần gọi, danh sách là thứ tự mới với Ball ẩn; `SAVED`. Đối chứng: không đổi gì thì 0 lần gọi. Phần vẽ theo `visible` và thứ tự của `StoreFrameRenderer` đã có test ở `:core:project` |
| Lưu layer: kho | Unit test | `DefaultEditorRepositoryTest.saveLayers_writesOnlyLayers`: dự án lưu thật như các test có sẵn của tệp; `saveLayers` với thứ tự mới và một layer ẩn: `SAVED`, đọc lại (`open`) có danh sách mới, tên dự án và khung giữ nguyên (ghi rồi đọc lại, không dựa vào giá trị mặc định). `saveLayers_missingProject_gone`: dự án đã xóa: `GONE`, không tạo lại thư mục |
| Lưu layer: lỗi ghi | Unit test ViewModel | `EditorLayersTest.saveLayersFails_retriedNextRound`: `saveLayersOutcome = FAILED`, đổi thứ tự, 25 001 ms: `FAILED`, hiệu ứng `SaveFailed`; đặt lại `SAVED`, chờ vòng hẹn giờ kế: lần gọi thứ hai cùng danh sách, `SAVED` |
| Lưu layer: chồng với ô | Unit test ViewModel | `EditorLayersTest.strokeAndLayerChange_cellsThenLayersInOneRound`: thêm layer, vẽ vào nó, 25 001 ms: `calls` là `saveCells` (có ô của layer mới) rồi `saveLayers` (có layer mới). `layerChangeDuringRound_savedInNextRound`: `holdPack()`, vẽ, 25 001 ms (vòng đang chờ nén), `onLayerMove(Ball, 0)`, `releasePack()`: có hai lần `saveLayers` hoặc một lần mang thứ tự mới nhất; lần `saveLayers` cuối mang thứ tự mới; `SAVED` |
| Vẽ vào layer ẩn | Unit test ViewModel | `EditorLayersTest.hiddenActive_strokeFillShapeTextDropped`: ẩn Ball (đang chọn); nét, tô, hình, chữ: không ô nào đổi, `canUndo` sai, giữ `SAVED`. Đối chứng: hiện lại Ball thì nét vào được |
| KB-6, tiêu chí 4 | Unit test ViewModel và Compose UI test | `EditorLayersTest.twoHundredFrames_fifthLayerNoInvite`: `sampleLayersProject(frames = 200)`: `onLayerAdd` thêm layer thứ 5, không hiệu ứng nào trong các hiệu ứng thu được (cách thu như `EditorViewModelTest`). `EditorLayersSheetTest.fiveLayers_countFiveOfFive`: dự án 5 layer hiện "5 / 5" và không có chữ "Unlock" nào |
| KB-1, phần layer | Unit test ViewModel | `EditorLayersTest.activeLayer_keptInSavedState`: chọn Shadow, dựng ViewModel mới với cùng `SavedStateHandle`: `activeLayerId` là Shadow. `activeLayer_missing_fallsBackToTop`: khóa `layer` là mã không có: layer trên cùng (Ball) |
| Khung giữ trong bộ nhớ theo thứ tự mới | Unit test ViewModel | `EditorLayersTest.keptFrame_reshown_followsNewOrder`: nét ở khung 1, nén lỗi để khung nằm trong bộ nhớ (cách của `EditorViewModelTest` cho nén lỗi), sang khung 2, `onLayerMove(Ball, 0)`, về khung 1: `frame.layers` theo thứ tự mới |
| Bước thêm layer | Unit test | `LayerStepTest.addLayerStep_projectAfter`: `projectAfter(p, undo = true)` bỏ đúng mã; `undo = false` chèn ở `index`, `index` quá cỡ thì chèn cuối; `undo(null)` và `redo(null)` trả `true` |
| Kéo tay kéo: phép tính | Unit test | `LayerStepTest.layerDropIndex`: pitch 60: từ 0, +60 thành 1; +29 giữ 0; +31 thành 1; từ 3, -200 thành 0; từ 0, +500 thành `size - 1` (size 4) |
| Kéo tay kéo trên màn | Compose UI test | `EditorLayersSheetTest.dragHandle_upOneRow_reportsMove`: `performTouchInput` trên `editor_layer_handle_1` (Shadow): `down(center)`, 6 lần `moveBy(y = -10 dp)`, `up()`: `onLayerMove(Shadow, 3)` đúng 1 lần (lên trên cùng); đỉnh `editor_layer_row_0` không đổi (cột không cuộn). `dragHandle_cancel_noMove`: `down`, `moveBy`, `cancel()`: không gọi |
| Chạm dòng, chạm mắt, thêm | Compose UI test | `EditorLayersSheetTest.rowTap_selects_eyeTap_toggles`: chạm `editor_layer_row_3` gọi `onLayerSelect(Background)`; chạm `editor_layer_visibility_0` gọi `onLayerVisibilityToggle(Ball)` và không gọi `onLayerSelect`; chạm `editor_layer_add` gọi `onLayerAdd("Layer 5")` |
| Màn hình thấp | Compose UI test và screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất (5 layer) | `EditorLayersSheetTest.smallScreen_layersSheet_allRowsReachable` (`@Config(qualifiers = "en-w360dp-h640dp-xxhdpi")`): nút thêm nằm trọn trong màn; `performScrollTo` tới `editor_layers_free` được và nó nằm trọn trong màn. `EditorScreenScreenshotTest.layers_small`: `captureRoboImage("src/test/screenshots/EditorScreen_layers_small.png") { ... }` |
| Đúng thiết kế | Screenshot test cùng tên với từng ảnh thiết kế, `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế | `EditorScreenScreenshotTest.layers_light`, `layers_dark`: `captureRoboImage("src/test/screenshots/EditorScreen_layers_light.png") { ... }` và `"src/test/screenshots/EditorScreen_layers_dark.png"`, qualifiers `en-w411dp-h891dp-xxhdpi` (chữ thiết kế là tiếng Anh), màn như các ảnh `drawing` có sẵn với `sampleLayersProject()` khung 12, Ball đang chọn, quảng cáo giả như các ảnh có sẵn |
| Ảnh thiết kế của ticket khác | Screenshot test | Ảnh thiết kế của ticket khác (T-018, T-022, T-023, T-024, T-025, T-060, T-062, T-026, T-028 và sau): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` |
| Kéo, ẩn, thêm trên máy | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-025-hinh-va-chu.txt`) | Phần nối vào cuối tệp: `tap desc="Layers"`, `wait id=editor_sheet 10`, `expect text="1 / 5"`, `expect text="Layer 1"`, `tap id=editor_layer_add`, `expect text="2 / 5"`, `expect text="Layer 2"`, `tap id=editor_layer_visibility_0`, `expect desc="Show layer"`, `shot layers`, `back`, `wait id=editor_canvas 10`, `expect_no id=editor_sheet`; chạy `scripts/device-scenario.py check` sau khi nối |
| Kéo bằng ngón thật, dòng theo ngón | Kiểm tra thủ công (máy thật: khác, cử chỉ kéo bằng ngón thật trong cột cuộn; Robolectric không mô phỏng độ nhạy và độ trễ của chạm thật) | Bản staging: dự án 4 layer, kéo dòng dưới cùng lên trên cùng: dòng đi theo ngón, thả ra đúng chỗ, canvas đổi thứ tự; bảng không cuộn theo khi kéo tay kéo; ẩn một layer, rời màn vẽ: ảnh nhỏ của dự án ở danh sách dự án không có layer ẩn |
| Ảnh chuẩn mới | Kiểm tra thủ công (người: xem ảnh chuẩn và ảnh so sánh thiết kế) | Xem 3 ảnh `EditorScreen_layers_*.png` và hai ảnh `_compare.png` trong `design/review/` |

Commit test của bước 3 gồm phần mới của `Fakes.kt` (`saveLayers` giả, `sampleLayersProject()`), các tệp test mới và các câu viết lại của mục 3.5. Khung thân rỗng của bước 3: `saveLayers` của `DefaultEditorRepository` trả `FAILED`, `arrange` và `layerDropIndex` không làm gì (trả `from`), `projectAfter` của `AddLayerStep` trả dự án như cũ, các hàm layer của ViewModel và các callback mới không làm gì, bảng `LAYERS` chưa vẽ gì; để test đỏ đúng lý do.

Ghi ảnh chuẩn trên máy của phiên: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có ba ảnh `EditorScreen_layers_*` mới; ảnh khác đổi vì nhiễu thì trả bằng `git checkout -- <ảnh>`. Sau đó `scripts/design-compare.sh editor`, giữ hai ảnh `layers` và hai dòng của `summary.md`, trả các ảnh so sánh khác.

**Ngoại lệ viết test trước:** chuỗi và ba biểu tượng vector (tài nguyên; test giao diện dùng chúng chỉ chạy được sau khi có); phần nối vào tệp kịch bản emulator (chạy ở `device-session` cuối phiên, không "thất bại trước" được).

### 4.1. Chạy thử

Chạy thử: chưa chạy xong (phiên viết plan có giới hạn 40 phút; không đủ thời gian dựng code thử đầy đủ rồi chạy `scripts/check.sh`, mất trên 20 phút một lần). Đã chạy thử phần chưa chắc nhất bằng một test tạm, không commit:

- **Đã chạy thử:** cử chỉ kéo trên tay kéo nằm trong `Column` có `verticalScroll` (cách của mục 3.1: `awaitEachGesture`, `awaitFirstDown(requireUnconsumed = false)`, `consume()`, `drag`), test tạm `TrialLayerDragTest` trong worktree tạm tách từ 7aa9de4, 2026-12-11, khung `en-w360dp-h640dp-xxhdpi`, Robolectric `NATIVE`, 6 ô cao 56 dp cách 4 dp trong cột cao 200 dp, kéo ô thứ 3 lên 60 dp bằng 6 lần `moveBy`.
- **Lệnh:** `timeout 20m ./gradlew :feature:editor:testDebugUnitTest --tests '*TrialLayerDragTest*' --max-workers=2`. `scripts/check.sh` chưa chạy. Ngoài ra: `scripts/existing-tests.py docs/features/editor/plans/T-027-layer-1-den-5.md` (104 test "Cần xem trước", 597 "Nên xem", phần lớn khớp vì tên chung như `open`, `frame`; các test thật sự liên quan ghi ở mục 3.5) và `scripts/device-scenario.py check app/src/deviceScenarios/T-025-hinh-va-chu.txt` trên tệp hiện có (qua; phiên chạy lại sau khi nối).
- **Kết quả:** qua. Tay kéo nhận đúng một lần kết thúc (`drag` trả `true`), tổng `dy = -180` điểm ảnh (đúng 60 dp ở xxhdpi), cột không cuộn (`scroll.value == 0`), test chạy 6,3 giây. Đối chứng: bỏ hai lệnh `consume()` (đổi tạm trong tệp test tạm) thì tay kéo vẫn nhận `dy = -180` nhưng cột cuộn 390 điểm ảnh, test đỏ ở câu `scroll == 0`; nên `consume()` ngay từ lúc chạm là phần bắt buộc của mục 3.1. Phương án dự phòng ở mục 3.4 chưa thử.

Phần chưa chạy thử: bước hoàn tác của cả dự án (`projectAfter`) qua `applyStep`, và bảng thật với `detectTapGestures` của `SheetFrame`; câu hỏi 8.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không quảng cáo, không quyền, không SDK, không sửa `:core:*`, build hay CI; `project.json` không đổi định dạng (chỉ ghi lại trường `layers` có sẵn qua `ProjectRepository.save`).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module nhưng nhiều phần: 1 file Kotlin mới, 10 file Kotlin sửa ở main, 2 tệp chuỗi, 3 biểu tượng, 3 file test mới, 5 file test sửa, 3 ảnh chuẩn; giao diện công khai `EditorUiState.Ready`, `EditorRepository`, `EditorStep`, `FrameContent`, `EditorSheetActions` đổi |
| B. Độ rõ của yêu cầu | 2 | Spec `confirmed`, có thiết kế đã duyệt. Còn điều ảnh hưởng cách làm: thiết kế ghi "3 / 5" mà có 4 dòng (câu hỏi 1), không có nút đóng (câu hỏi 2), chỗ chèn layer mới (câu hỏi 3), đổi thứ tự và ẩn hiện có hoàn tác không (câu hỏi 4), vẽ vào layer ẩn (câu hỏi 5) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test tự động; cảm giác kéo bằng ngón thật cần máy; ảnh chuẩn cần người xem |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt` (phần lưu của T-020, T-061 và `applyStep` của T-021), `FrameContent.kt`, `EditorSheets.kt`, `EditorWorkspace.kt`, `Fakes.kt` mà T-026, T-028 đến T-030 cũng sửa; nối vào tệp kịch bản của T-025 |
| E. Độ mới của kỹ thuật | 2 | Bảng đáy, bước hoàn tác, vòng lưu là mẫu có sẵn, nhưng hai phần chưa có trong dự án: danh sách kéo để đổi thứ tự trong cột cuộn, và bước hoàn tác của cả dự án (`frameId = null`) đổi `Project` qua `projectAfter`. Đã chạy thử phần kéo bằng test tạm của module, chưa qua `scripts/check.sh` (mục 4.1, câu hỏi 8) |
| **Tổng** | 9 | **Mức: Cao** |

Ticket chấm sơ bộ `low`. Plan ra Cao vì A, B, D, E đều 2: cần dev còn lại duyệt chéo (`risk-scoring.md`, mục 3). Trả lời xong câu hỏi 1 đến 5 thì B có thể về 1 (tổng 8, Trung bình); không hạ E chỉ để dễ duyệt.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: chỉ `:feature:editor` và tệp kịch bản `app/src/deviceScenarios/T-025-hinh-va-chu.txt`. Không tạo tệp kịch bản riêng: tổng `timeout` của 8 tệp hiện có là 1520 giây trên ngân sách 1600 của `DEVICE_SCENARIOS_BUDGET` (`scripts/device-scenario.py`); tệp mới phải đi lại cả đường onboarding (khoảng 200 giây) và sẽ bị bỏ vì hết giờ. Nối vào tệp của T-025 (đã ở màn vẽ) thêm 60 giây, tổng 1580. Dùng mà không sửa: `ProjectRepository.save`, `StoreFrameRenderer`, `Spacing`, `AppTheme`.
- Task khác có thể xung đột:
  - T-026 (menu "thêm", thước, đối xứng; plan đang viết cùng lúc): cùng sửa `EditorSheets.kt`, `EditorViewModel.kt`, `EditorScreen.kt`, `strings.xml`, có thể cả `EditorScreenScreenshotTest.kt`, `Fakes.kt` và một tệp kịch bản. Phần thêm không chồng nhau (nhánh `LAYERS`, hàm layer mới) nhưng task sau phải gộp trên cùng file; nếu T-026 cũng nối vào `T-025-hinh-va-chu.txt` thì hai plan phải thống nhất tổng `timeout` dưới 1600.
  - T-028 (layer 6 đến 10): thay nhánh `ComingSoon` của `onLayerAdd` bằng lời mời; dùng `layerLimit` và `ToolLimits.EXTRA_LAYER_LIMIT` của ticket này.
  - T-029 (onion skin) vẽ thêm trong `FrameContent.draw`; T-030 (thêm, xóa khung) dùng cùng cách ghi `project.json` và bước của cả dự án `projectAfter`.
  - T-035 (phát thử) đọc `project.layers` từ trạng thái hay từ `project.json`; cả hai đã theo thứ tự và `visible` mới sau ticket này.
- Đề xuất thứ tự chạy: sau T-026 nếu cùng phiên (T-026 sửa ít phần `EditorViewModel.kt` hơn), trước T-028, T-029, T-030.

## 7. Điều kiện dừng riêng

- Phải sửa `:core:project` (ví dụ `ProjectRepository.save` không ghi được danh sách layer như mô tả) thì dừng: ticket này chỉ sửa `:feature:editor`.
- Test có sẵn của `EditorAutosaveTest` hay `EditorUndoTest` đỏ vì thứ tự ghi `saveCells` và `saveLayers` (không phải vì dữ liệu thiếu phần plan thêm) thì dừng: vòng lưu của T-020, T-061 phải giữ nguyên hành vi.

## 8. Câu hỏi cho người duyệt

1. **Thiết kế `layers` ghi "3 / 5" nhưng có 4 dòng layer** (Ball, Shadow, Sketch, Background); spec nói "số layer đang dùng trên giới hạn". Đây là chỗ thiết kế và spec lệch nhau. Đề xuất của AI: hiện số layer thật ("4 / 5" với dữ liệu của thiết kế); screenshot test cùng tên thiết kế dùng 4 layer nên lệch thiết kế ở đúng chữ này, ảnh so sánh sẽ thấy. Phương án khác: số đếm không tính layer ẩn ("3 / 5" khớp thiết kế vì Sketch đang ẩn), nhưng khi đó "5 / 5" không còn nghĩa là đủ giới hạn.
2. **Thiết kế không có nút đóng bảng.** Đề xuất của AI: đóng bằng Back hay chạm lại ô layer ở cột phải (ô vẫn thấy trên bảng ở khung 411 × 891). Phương án khác: thêm nút đóng cạnh nút thêm (lệch thiết kế).
3. **Layer mới đặt ở đâu?** Đề xuất của AI: ngay trên layer đang chọn. Phương án khác: luôn trên cùng.
4. **Đổi thứ tự và ẩn hiện có vào lịch sử hoàn tác không?** KB-11 chỉ kể thêm, xóa layer. Đề xuất của AI: không. Phương án khác: có, mỗi lần một bước (thêm hai loại bước và test).
5. **Vẽ vào layer đang ẩn.** Đề xuất của AI: nét, tô, hình, chữ bị bỏ, không báo gì (như plan T-019 đã ghi trước cho ticket này). Phương án khác: vẫn vẽ vào ảnh (không thấy), hoặc báo một dòng "Layer is hidden" (thêm chuỗi và hiệu ứng).
6. **Ô của layer bị bỏ khi hoàn tác thêm layer đã lưu** ở lại trên đĩa, không ai dùng. Đề xuất của AI: chấp nhận trong ticket này (chỉ xảy ra khi hoàn tác sau một lần lưu); dọn tệp thừa khi có xóa layer, xóa khung (T-030). Phương án khác: `saveLayers` xóa ô của layer không còn (phải sửa `:core:project`, ngoài phạm vi).
7. **Bộ nhớ:** ticket này vẫn giải mã ô của layer ẩn (5 layer, tối đa 40 MB ở 1080p). Plan T-019 đề nghị không giải mã ô ẩn khi có nhiều layer. Đề xuất của AI: để T-028 (10 layer, 80 MB) quyết.
8. **Chạy thử chưa đủ.** E chấm 2, nên `docs/CLAUDE.md` đòi chạy thử bằng `scripts/check.sh` trước khi duyệt. Phiên viết plan chỉ chạy được test tạm của phần kéo bằng lệnh Gradle của module (mục 4.1). Đề xuất của AI: trước khi duyệt, một phiên chạy thử trên code thử `EditorLayersSheetTest.dragHandle_upOneRow_reportsMove` và `EditorLayersTest.undoAdd_removesLayerRestoresActive_redoAddsBack` qua `scripts/check.sh`, ghi vào mục 4.1; hoặc anh chấp nhận kết quả chạy thử hiện có cùng phương án dự phòng ở mục 3.4.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ.
Đường làm nhanh (ADR-0048): tiêu đề "Làm nhanh YYYY-MM-DD, phiên bản plan N", ghi trong lần đẩy cuối của PR, sau rà soát độc lập và trước CI; Kết quả ghi "merge bằng PR này", Kết quả CI ghi "CI của PR này", bỏ dòng Cần người xem sáng nay, ghi việc cần người kiểm. -->
