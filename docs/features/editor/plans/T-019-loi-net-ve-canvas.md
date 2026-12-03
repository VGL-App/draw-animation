---
ticket: T-019
title: Lõi nét vẽ và canvas: cọ Pencil, di chuyển, thu phóng
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 26.5M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-019: LÕI NÉT VẼ VÀ CANVAS: CỌ PENCIL, DI CHUYỂN, THU PHÓNG

## 1. Tóm tắt

Màn vẽ của T-018 mới chỉ hiện khung. Plan này cho vẽ nét một ngón bằng cọ Pencil lên khung đang chọn, cho kéo hai ngón để di chuyển, thu phóng, xoay canvas, và ghi mốc "nét vẽ đầu tiên" trên máy. Nét được giữ trong bộ nhớ của màn vẽ, chưa ghi vào dự án: tự lưu là T-020 (câu hỏi 1). Mọi thay đổi nằm trong `:feature:editor`; kiểm bằng unit test cho mô hình nét, phép tính khung nhìn và ViewModel, test giao diện cho cử chỉ, một ảnh chuẩn mới, và kiểm tay trên máy thật cho cử chỉ nhiều ngón và bút.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-2 | Khi vẽ bằng một ngón trên canvas thì nét theo cọ, cỡ, độ mờ, màu đang chọn hiện ngay trên khung và layer đang chọn | Ticket chỉ làm cọ Pencil với giá trị cố định: cỡ 8 px của canvas (số đang hiện ở cột phải), độ mờ 100%, một màu mực cố định (câu hỏi 3). Chọn cọ, cỡ, độ mờ, màu là T-022. "Layer đang chọn" là layer trên cùng của dự án cho tới khi có bảng layer (T-027). "Hiện ngay": nét hiện theo từng điểm khi ngón đang kéo, không chờ nhấc ngón. Chỉ vẽ khi công cụ là cọ; các công cụ khác chưa làm gì khi kéo một ngón |
| KB-2 | Khi kéo hai ngón trên canvas thì canvas di chuyển, thu phóng, xoay; không có nét nào được vẽ | Ngón thứ hai chạm xuống lúc đang kéo nét thì nét dở bị bỏ, không ghi vào layer. Hai ngón dùng được với mọi công cụ. Giới hạn thu phóng spec không ghi (câu hỏi 4) |
| KB-2 | Khi người dùng vẽ nét đầu tiên trên máy (ở bất kỳ dự án hay bài học nào) thì app nhớ mốc "nét vẽ đầu tiên" trên máy. Mốc này là dữ liệu dự phòng, không luật nào đọc (câu hỏi 24) | Ghi qua `DeviceSettingsRepository.markFirstStrokeDrawn()` của T-005, theo đúng KDoc của nó: chỉ gọi khi mốc còn `false`, nhiều nhất một lần mỗi lần mở màn vẽ, kể cả khi lần gọi trả `false`. Dự án bài học cũng ghi. Không gửi mốc đi đâu, không luật nào đọc |
| KB-1 | Khi xoay máy hay ứng dụng bị hệ thống dừng tạm rồi quay lại thì khung, layer, công cụ đang chọn giữ nguyên | Đã có từ T-018. Plan giữ nguyên, và thêm: nét đã vẽ còn sau khi xoay máy (ViewModel còn). Hệ thống dừng hẳn tiến trình thì nét chưa lưu mất, tới khi có T-020 (câu hỏi 1) |

Các tiêu chí khác của KB-2 (bảng "Brush", "Stabilizer", "Pressure from stylus", tẩy, màu, hút màu) thuộc T-022, T-023. Các tiêu chí bố cục của KB-1 đã xong ở T-018; plan này không đổi bố cục.

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark` (đã có screenshot test từ T-018, plan không ghi lại). Thiết kế không có số liệu riêng cho nét vẽ hay cử chỉ.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0003 (cờ), ADR-0019 (log), ADR-0020 (thiết kế, khung ảnh), ADR-0029, ADR-0031 (test có sẵn).

## 3. Giải pháp

### 3.1. Cách làm

Gói mới `com.vgl.draw.animation.feature.editor.drawing` trong `:feature:editor`. Đường dẫn dưới đây viết tắt `…/editor/` cho `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/`.

**Mô hình nét** (`drawing/Stroke.kt`, Kotlin thuần, không dùng lớp Android):

- `data class StrokePoint(val x: Float, val y: Float, val pressure: Float)`: tọa độ theo điểm ảnh của canvas dự án (`canvasSize(aspectRatio, resolution)`), gốc ở góc trên trái. `pressure` từ 0 đến 1, ghi lại để T-022 dùng; T-019 không đổi bề dày theo lực.
- `data class BrushSpec(val kind: BrushKind, val sizePx: Float, val argb: Int, val opacityPercent: Int)`, `enum class BrushKind { PENCIL }`.
- `data class Stroke(val brush: BrushSpec, val points: List<StrokePoint>)`. Nét phải có ít nhất một điểm (`require`). Một điểm là một chấm tròn.
- `object EditorBrushDefaults`: `PENCIL = BrushSpec(PENCIL, sizePx = 8f, argb = INK_ARGB, opacityPercent = 100)`; `fun inkFor(background: Background): Int` trả `0xFF1A1C22` (vai trò `onCanvas` của thiết kế) cho nền trắng, xanh và ảnh, `0xFFFFFFFF` cho nền xám đậm (câu hỏi 3). Hằng màu của nét là dữ liệu của bản vẽ, giống `ProjectBackgroundColors`, không theo chế độ sáng tối.

**Vẽ nét ra ảnh** (`drawing/StrokeRasterizer.kt`): `object StrokeRasterizer { fun draw(canvas: android.graphics.Canvas, stroke: Stroke) }`. Dựng `android.graphics.Path`: `moveTo` điểm đầu, `quadTo` qua trung điểm của từng cặp điểm liền nhau, `lineTo` điểm cuối; `Paint(ANTI_ALIAS_FLAG)` kiểu `STROKE`, đầu và khớp tròn, `strokeWidth = sizePx`, màu `argb` nhân độ mờ. Nét một điểm vẽ bằng `drawCircle` bán kính `sizePx / 2`. Cùng một hàm vẽ nét đang kéo (lên màn) và nét đã xong (lên ảnh layer), nên hai lúc cho cùng điểm ảnh.

**Khung trong bộ nhớ** (`drawing/FrameContent.kt`):

- `class FrameContent(val frameId: FrameId, val width: Int, val height: Int, val background: FrameBackground, val layers: List<LayerCell>)`, `class LayerCell(val layerId: LayerId, val visible: Boolean, var bitmap: Bitmap?)`. `bitmap` là ảnh `ARGB_8888` sửa được, đúng cỡ canvas; `null` là ô trống, chỉ tạo ảnh khi có nét đầu tiên trên ô đó (một ô 1080 × 1920 khoảng 8 MB). So sánh theo đối tượng, không phải `data class`, vì ảnh đổi tại chỗ.
- `fun draw(canvas: Canvas, activeLayer: LayerId, live: Stroke?)`: vẽ qua phần vẽ của T-004, chỉ dùng hàm công khai `FrameComposer.compose`: lần một với nền và các layer hiện từ dưới lên tới hết layer đang chọn, rồi `StrokeRasterizer.draw(canvas, live)` nếu có, rồi lần hai `compose(background = null, ...)` với các layer phía trên. Camera truyền vào là hằng công khai `CAMERA_ORIGIN` (`render/CameraTimeline.kt`), không phải `cameraAt(project, frameIndex)`: màn vẽ hiện cả canvas, không qua camera ảo, để nét rơi đúng chỗ ngón chạm. Đây là đổi hành vi so với T-018 và plan T-004 (mục 3.5, câu hỏi 5, cần người quyết). `FrameComposer.drawSolid` và `drawPhoto` gọi `canvas.drawColor`, tô cả vùng cắt hiện tại: `draw` bọc mọi lệnh vẽ trong `canvas.save()`, `canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())`, rồi `restore`, để nền không tràn ra ngoài ô canvas khi vẽ trong `drawBehind` dưới `graphicsLayer`. Canvas của Compose được đổi tỷ lệ từ cỡ canvas dự án về cỡ ô trên màn trước khi gọi.
- `fun commit(layerId: LayerId, stroke: Stroke)`: tạo ảnh của ô nếu chưa có, `StrokeRasterizer.draw` lên ảnh đó, đánh dấu ô `dirty`.
- Không gọi `recycle()` trên ảnh của khung: Compose có thể còn vẽ khung cũ trong một khung hình nữa; để bộ dọn rác thu.

**Khung nhìn** (`drawing/CanvasViewport.kt`, Kotlin thuần cộng `Offset`): `data class CanvasViewport(val offset: Offset = Offset.Zero, val scale: Float = 1f, val rotationDegrees: Float = 0f)`.

- `fun transformedBy(centroid: Offset, pan: Offset, zoom: Float, rotation: Float, center: Offset): CanvasViewport`: thu phóng và xoay quanh tâm hai ngón, cộng phần di chuyển; `scale` kẹp trong `MIN_SCALE = 0.5f` đến `MAX_SCALE = 8f` (câu hỏi 4).
- `fun toCanvas(point: Offset, center: Offset, baseScale: Float, canvasSize: Size): Offset` (`canvasSize` là cỡ canvas dự án theo điểm ảnh). Công thức: `d = point - center - offset`; quay `d` một góc `-rotationDegrees`; kết quả `= d / (scale * baseScale) + (canvasSize.width / 2, canvasSize.height / 2)`. Hàm này đổi một điểm trong vùng làm việc (px màn) ra điểm ảnh của canvas dự án, là phép ngược của phép vẽ (`graphicsLayer` với `translationX/Y = offset`, `scaleX/Y = scale`, `rotationZ = rotationDegrees`, gốc biến đổi ở tâm ô canvas). `center` là tâm ô canvas khi chưa biến đổi, `baseScale` là số px màn cho một điểm ảnh canvas khi `scale = 1`.
- Khung nhìn là trạng thái của giao diện: giữ bằng `rememberSaveable` (có `Saver`) trong `EditorCanvas`, khóa theo mã dự án. Còn sau khi xoay máy. Không lưu vào dự án.

**Cử chỉ** (`drawing/CanvasGestures.kt`): `fun Modifier.canvasGestures(drawEnabled: Boolean, onStrokeStart: (Offset, Float) -> Unit, onStrokeMove: (Offset, Float) -> Unit, onStrokeEnd: () -> Unit, onStrokeCancel: () -> Unit, onTransform: (centroid: Offset, pan: Offset, zoom: Float, rotation: Float) -> Unit)`, viết bằng `pointerInput` với `awaitEachGesture`, `awaitFirstDown(requireUnconsumed = false)`, vòng `awaitPointerEvent()`, đúng dạng đã chạy thử ở mục 4.1:

- Một con trỏ đang nhấn và `drawEnabled`: điểm đầu gọi `onStrokeStart`, mỗi lần di chuyển gọi `onStrokeMove` cho các điểm trong `historical` rồi điểm hiện tại, kèm `pressure`; nhấc lên gọi `onStrokeEnd`. Chạm rồi nhấc không kéo vẫn là một nét một điểm.
- Từ lúc có hai con trỏ cùng nhấn: nếu đang có nét thì `onStrokeCancel` một lần; sau đó mỗi sự kiện gọi `onTransform` với `calculateCentroid`, `calculatePan`, `calculateZoom`, `calculateRotation`. Cử chỉ đã thành hai ngón thì tới khi nhấc hết ngón không vẽ nét nào nữa, kể cả khi còn lại một ngón.
- Mọi thay đổi được `consume()`. Ngón, bút và chuột đều vẽ như nhau (`PointerType` không phân biệt ở ticket này).
- Modifier gắn vào một `Box` phủ cả vùng làm việc, nằm dưới thanh công cụ và cột tùy chọn (hai thanh này nhận chạm của mình trước), `testTag` mới `editor_canvas_area`. Nhờ vậy hai ngón đặt ngoài ô canvas vẫn điều khiển được, và tọa độ không đổi theo phép biến đổi của ô canvas. Ô canvas giữ `testTag` `editor_canvas` (kịch bản `app/src/deviceScenarios/T-011-tao-du-an.txt` chờ tag này).

**Ô canvas** (`EditorCanvas.kt`, composable `internal fun EditorCanvas(state: EditorUiState.Ready, canvasSize: DpSize, onStroke: (Stroke) -> Unit, modifier)`): thay khối `Box` có `Image` trong `EditorWorkspace`. Ô canvas vẫn có cỡ và màu nền như T-018, thêm `graphicsLayer` theo khung nhìn và `drawBehind`/`Canvas` gọi `frame.draw(nativeCanvas, activeLayer, live)`. Nét đang kéo là trạng thái trong composable (danh sách `StrokePoint` đã đổi qua `toCanvas`); `onStrokeEnd` gọi `onStroke(Stroke(...))` rồi xóa nét đang kéo trong cùng khung hình, `onStrokeCancel` chỉ xóa. Việc vẽ lại khi ảnh layer đổi tại chỗ dựa vào `state.revision`: khối vẽ (`drawBehind`) phải đọc `state.revision` ngay trong khối, không chỉ ở phần dựng composable, thì Compose mới vẽ lại. Khi `state.frame == null` thì `drawEnabled = false`, kéo một ngón không tạo nét đang kéo.

**Trạng thái** (`EditorUiState.Ready`): bỏ `frameImage: ImageBitmap?`, thêm `frame: FrameContent?` (`null` khi đang đọc hay đọc lỗi, canvas khi đó chỉ có màu nền như T-018), `activeLayerId: LayerId` (layer trên cùng của dự án) và `revision: Int` (tăng một sau mỗi nét ghi vào ảnh).

**Kho** (`data/EditorRepository.kt`, `data/DefaultEditorRepository.kt`): bỏ `frameImage`. Thêm:

- `suspend fun loadFrame(project: Project, frameIndex: Int, edited: Map<LayerId, ByteArray>): FrameContent`: với mỗi layer, lấy PNG trong `edited` nếu có, không thì `store.readFile(project.id, ProjectFile.Cell(frame.id, layer.id))`; giải mã thành ảnh sửa được đúng cỡ canvas (ảnh khác cỡ thì vẽ lại cho vừa); ô không có tệp hay không giải mã được là ô trống. Nền: `FrameBackground.Solid(BackgroundPalette.Default.colorOf(...))`, hay ảnh "Photo" qua `BackgroundDecoder.decode` theo cỡ canvas, không đọc được thì nền trắng, như `StoreFrameRenderer`. Ném `IOException` khi kho ném. Chạy trên `Dispatchers.Default` (tham số của constructor `internal`, constructor `@Inject` truyền mặc định), nên việc cấp phát và giải mã ảnh 8 MB không còn nằm trên luồng chính (ghi chú rà soát của T-018).
- `suspend fun packEdited(frame: FrameContent): Map<LayerId, ByteArray>`: nén PNG các ô `dirty`, cũng trên `Dispatchers.Default`, rồi xóa dấu `dirty` của các ô đó. Trong ViewModel, cất và đọc khung chạy nối tiếp qua một `Mutex`: lần đọc khung sau luôn chờ lần cất trước xong, nên quay lại đúng khung vừa rời trước khi `packEdited` trả về vẫn thấy nét.
- `suspend fun firstStrokeDrawn(): Boolean` (`settings.firstStrokeDrawn.first()`) và `suspend fun markFirstStrokeDrawn(): Boolean`, chuyển tới `DeviceSettingsRepository` của `:core:data`.
- `DefaultEditorRepository` không còn nhận `FrameRenderer`; nhận thêm `DeviceSettingsRepository`. Kho vẫn không ghi gì vào dự án.

**ViewModel** (`EditorViewModel`):

- Giữ `editedCells: MutableMap<FrameId, Map<LayerId, ByteArray>>`: các ô đã sửa của những khung đã rời, dạng PNG (nét mảnh thường dưới vài trăm KB mỗi ô). Chỉ một khung được giải mã trong bộ nhớ tại một lúc. Đây cũng là dữ liệu T-020 sẽ ghi xuống kho.
- `showFrame(project, index)`: trong một job, trước hết nếu khung đang giữ có ô `dirty` thì `packEdited` rồi cất vào `editedCells` trong `withContext(NonCancellable)` (đổi khung nhanh hai lần không làm mất nét), gộp kết quả vào map cũ của `editedCells[frameId]` (không thay cả map), sau đó `loadFrame(project, index, editedCells[frameId].orEmpty())` và đặt `frame`. Lỗi `IOException` xử lý như T-018 (`EditorEffect.FrameFailed`, log chỉ ghi tên lớp ngoại lệ).
- `onFrameClick(index)`: chạm đúng khung đang chọn thì không làm gì (ghi chú rà soát của T-018: trước đây vẽ lại cả khung). Chạm khung khác như T-018: `frame = null` ngay, rồi `showFrame`.
- `fun onStroke(stroke: Stroke)`: bỏ qua khi không ở `Ready`, `frame == null` hay công cụ không phải `BRUSH`; `frame.commit(activeLayerId, stroke)` ngay trên luồng gọi (một nét là vài mili giây), `revision + 1`, log `"Stroke: points=<n>"` (không ghi tọa độ), rồi `markFirstStrokeOnce()`.
- `markFirstStrokeOnce()`: lúc `open()` thành công đọc `repository.firstStrokeDrawn()` vào `firstStrokeKnown`; cờ `markTried` của ViewModel. Nét đầu tiên khi `firstStrokeKnown == false` và `markTried == false`: đặt `markTried = true` trước khi `launch`, rồi gọi `repository.markFirstStrokeDrawn()`; trả `true` thì `logger.info("Editor", "First stroke: marked")`; trả `false` thì log `warn` và không gọi lại tới lần mở màn vẽ sau. `firstStrokeKnown` được đọc trước khi đặt trạng thái `Ready`, để nét đầu không tới trước khi biết mốc. Điều kiện nằm trong một hàm `private fun shouldMarkFirstStroke(): Boolean` mà `onStroke` là đường duy nhất gọi.
- `canUndo`, `canRedo` vẫn `false` (T-021). Không thêm sự kiện phân tích.
- `EditorScreen` và `EditorRoute` thêm tham số `onStroke`, `EditorRoute` nối `viewModel::onStroke`. Chữ ký `EditorRoute` mà `AppNavHost` gọi không đổi.

**Điều T-019 không làm, để ticket sau:** ghi nét vào dự án, dòng "saved", lưu khi rời màn, gọi `ProjectThumbnails.update` khi rời màn (T-020, vì chưa có gì được lưu); hoàn tác (T-021); chọn cọ, cỡ, màu, lực bút, chống rung (T-022); chọn layer (T-027); hình trong khung nhỏ của dòng thời gian (câu hỏi 2). Rời màn vẽ hay tiến trình bị dừng thì nét của lần mở đó mất (câu hỏi 1).

**Điều kiện dừng của T-018 "màn vẽ không ghi vào dự án"** vẫn giữ ở plan này (mục 7). Thứ duy nhất T-019 ghi xuống máy là mốc nét vẽ đầu tiên trong DataStore dùng chung, qua API có sẵn của T-005.

### 3.2. Danh sách file

Đường dẫn test viết tắt `…/test/` cho `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/` chỉ trong cột Nội dung; cột Đường dẫn ghi đủ.

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/build.gradle.kts` | Thêm `implementation(project(":core:data"))`, như `:feature:settings`, `:feature:projects` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Stroke.kt` | `StrokePoint`, `BrushKind`, `BrushSpec`, `Stroke`, `EditorBrushDefaults` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeRasterizer.kt` | Vẽ một nét lên `android.graphics.Canvas` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | `FrameContent`, `LayerCell`, `draw`, `commit` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CanvasViewport.kt` | Khung nhìn và phép đổi tọa độ, `Saver` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CanvasGestures.kt` | `Modifier.canvasGestures` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Ô canvas: vẽ khung, nét đang kéo, khung nhìn |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Thay khối `Box` và `Image` của canvas bằng `EditorCanvas` và `Box` cử chỉ `editor_canvas_area`; thêm tham số `onStroke`. Bố cục, cỡ canvas, hai thanh không đổi |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | `EditorRoute` nối `viewModel::onStroke`; `EditorScreen` thêm tham số `onStroke`; `EditorTestTags.CANVAS_AREA` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready`: bỏ `frameImage`, thêm `frame`, `activeLayerId`, `revision`; sửa KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `onStroke`, `editedCells`, `showFrame` mới, chạm khung đang chọn không làm gì, mốc nét đầu tiên; sửa KDoc "only reads" |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | Bỏ `frameImage`; thêm `loadFrame`, `packEdited`, `firstStrokeDrawn`, `markFirstStrokeDrawn` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài bốn hàm mới; bỏ `FrameRenderer`, thêm `DeviceSettingsRepository` và dispatcher |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimeline.kt` | Chỉ sửa chú thích "T-019 adds the drawing" theo câu trả lời của câu hỏi 2; không đổi code |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeRasterizerTest.kt` | Mục 4 |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContentTest.kt` | Mục 4 |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/CanvasViewportTest.kt` | Mục 4 |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvasGestureTest.kt` | Test giao diện cử chỉ trên `EditorScreen`, lớp riêng |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModelTest.kt` | Test mới của mục 4; sáu test đổi trường đọc theo mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | `frameImage_projectSizeWithBackground` viết lại thành test của `loadFrame` (mục 3.5); test mới của mục 4; kho giả vẫn ném lỗi ở mọi hàm ghi |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Dựng theo trạng thái mới; thêm `recreate_keepsStroke`, `recreate_keepsViewport`, `frameClick_keepsViewport` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Chỉ phần dựng: `readyState()` theo trường mới, truyền `onStroke = {}`. Không đổi câu khẳng định nào |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Phần dựng theo trường mới; thêm test `drawingStrokes_light` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | Kho giả theo interface mới: `contentOf(n)` thay `imageOf(n)`; `rendered` giữ tên và được ghi trong `loadFrame`; đếm lời gọi `markFirstStrokeDrawn` (`markCalls`); giữ `edited` của từng lần `loadFrame`; `packEdited` trả một `ByteArray` đánh dấu cho mỗi ô `dirty`, có `holdPack()` và `releasePack()`. Thêm `sampleFrameContent()`. Phần này vào commit test của bước 3 |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_drawing-strokes_light.png` | Ảnh chuẩn mới: màn vẽ có ba nét Pencil trên canvas 9:16 |

Bốn ảnh chuẩn có sẵn của `feature/editor/src/test/screenshots/` không được đổi: trạng thái của chúng không có nét, canvas vẫn chỉ có màu nền. Không file nào ngoài `feature/editor/`. `app/src/deviceScenarios/T-011-tao-du-an.txt` không sửa: tag `editor_canvas` và các tag `editor_tool_` giữ nguyên.

Nơi khác đọc `feature/editor/build.gradle.kts`: `checkModuleDependencies` (feature phụ thuộc core là hợp lệ, ADR-0001). `grep -rn "frameImage" --include=*.kt .` trên nhánh chính chỉ ra các file của `feature/editor` đã có trong bảng.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không thêm. `feature_editor_enabled` và cờ Xuất dùng như T-018.
- Quảng cáo: Không chạm.
- Sự kiện phân tích: Không chạm. `project_open` giữ nguyên; nét vẽ không ghi sự kiện nào.
- Dữ liệu trên máy: mốc "nét vẽ đầu tiên" (spec mục 6), khóa `first_stroke_drawn` đã có của `:core:data`, không thêm khóa, không chuyển đổi dữ liệu. Không ghi gì vào thư mục dự án.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. Các API dùng (`pointerInput`, `android.graphics.Canvas`, `Path`, `Paint`, `Bitmap`, `BitmapFactory`, DataStore qua `:core:data`) không cần quyền ở mọi phiên bản từ 26 tới 36.
- **Thư viện và SDK:** Không thêm. `androidx.compose.foundation` (cử chỉ) và `androidx.compose.ui` đã có trên classpath biên dịch của module feature qua plugin `template.android.feature` (test tạm ở mục 4.1 biên dịch với đúng các lớp này); `:core:data` là module có sẵn, `feature/editor/build.gradle.kts` thêm phụ thuộc. Không đổi `gradle/libs.versions.toml`.

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** vẽ khung bằng `FrameComposer.compose` trực tiếp lên canvas của Compose ở mỗi khung hình có thể chậm với ảnh 1080 × 1920 nhiều layer; và `graphicsLayer` xoay cộng `pointerInput` ở `Box` ngoài có thể cho tọa độ lệch nếu phép ngược sai.
- **Điều kiện chuyển:** test `EditorCanvasGestureTest.drag_drawsInkUnderFinger` hay `rotatedViewport_strokeLandsUnderFinger` vẫn thất bại vì lệch tọa độ sau 2 lần sửa; hoặc test giao diện hết giờ chờ vì vẽ lại liên tục.
- **Cách làm thay:** giữ một ảnh gộp sẵn của khung (nền cộng mọi layer, vẽ lại sau mỗi nét ghi) và hiện bằng `Image` như T-018, nét đang kéo vẽ đè bằng `Canvas` của Compose; cử chỉ gắn thẳng vào ô canvas chưa biến đổi, khung nhìn áp ở `Box` con. File vẫn là các file của mục 3.2 (`FrameContent.kt`, `EditorCanvas.kt`, `CanvasGestures.kt` (dự phòng)). Tiêu chí và test ở mục 4 giữ nguyên.

### 3.5. Hành vi đã có bị đổi

Từ `scripts/existing-tests.py docs/features/editor/plans/T-019-loi-net-ve-canvas.md` (kết quả ở cuối mục này).

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Kho trả ảnh khung đã gộp qua `FrameRenderer.render`, cỡ dự án, có nền | Kho trả `FrameContent`: từng ô là ảnh sửa được đúng cỡ canvas, nền theo dự án | `DefaultEditorRepositoryTest.frameImage_projectSizeWithBackground` | Viết lại tại chỗ, tên mới `loadFrame_cellsAtCanvasSizeWithBackground`: dự án `sampleProject().copy(resolution = Resolution.P720)` (9:16), kho giả có một ô PNG 720 × 1280 cho khung 3 và ghi lại mọi `ProjectFile` được đọc. Giữ hai điều test cũ kiểm: đúng khung được hỏi (`loadFrame(project, frameIndex = 3, edited = emptyMap())` đọc đúng một lần `ProjectFile.Cell(project.frames[3].id, layer.id)` cho mỗi layer, không ô của khung khác) và `store.reads` vẫn rỗng. Thêm: `loadFrame` trả `width == 720`, `height == 1280`, `layers.single().bitmap` cỡ 720 × 1280 và `isMutable`, `background == FrameBackground.Solid(BackgroundPalette.Default.colorOf(màu nền của dự án))` |
| Kho không bao giờ ghi vào dự án | Giữ nguyên | `DefaultEditorRepositoryTest.open_onlyReadable` và kho giả `ReadOnlyStore` | Giữ |
| Trạng thái `Ready` mang `frameImage` (ảnh kho giả phát cho khung n), `null` khi đang vẽ khung | `Ready` mang `frame` (`FrameContent` kho giả phát cho khung n), `null` khi đang đọc khung | `EditorViewModelTest.newViewModel_sameSavedState_keepsFrameAndTool`, `savedFrameGone_opensFirstFrame`, `frameClick_showsThatFrame`, `twoQuickFrames_lastWins`, `frameFails_dropsOldImageAndReports`, `flagTurnsOffWhileOpen_staysOpen` (11 câu đọc `frameImage`: `EditorViewModelTest.kt` dòng 92, 107, 114, 118, 130, 133, 136, 140, 149, 155, 283) | Giữ ý định từng test, đổi đúng trường đọc, không bớt câu: mỗi câu `assertSame(repository.imageOf(n), x.frameImage)` thành `assertSame(repository.contentOf(n), x.frame)`; mỗi câu `assertNull(x.frameImage)` thành `assertNull(x.frame)`. Kho giả của `Fakes.kt` đổi `imageOf(n)` thành `contentOf(n)`, vẫn trả cùng một đối tượng cho cùng một khung. `rendered` của kho giả giữ tên, ghi trong `loadFrame`; hai câu `assertEquals(listOf(0, 5), repository.rendered)` và `assertEquals(listOf(0, 1, 2), repository.rendered)` giữ nguyên. Sáu test này đổi theo câu viết sẵn ở đây, là làm theo plan, không tính vào giới hạn 3 câu của ADR-0031 |
| Khung hiện qua camera ảo: `StoreFrameRenderer` gọi `cameraAt(project, frameIndex)` (plan T-004 cũng ghi màn vẽ dùng `cameraAt`) | Màn vẽ hiện cả canvas với `CAMERA_ORIGIN`, dù dự án bật camera (câu hỏi 5) | Không test có sẵn nào của `:feature:editor` khẳng định (kho giả của `DefaultEditorRepositoryTest` không kiểm camera) | Test mới `FrameContentTest.draw_ignoresProjectCamera`: dự án `camera.enabled = true`, khung có `cameraKey` zoom 2; một ô có chấm màu ở điểm canvas (100, 100); sau `loadFrame` và `draw` lên ảnh cỡ canvas, chấm vẫn ở (100, 100), điểm (200, 200) là nền |
| Chạm khung nào cũng đọc lại khung, kể cả khung đang chọn | Chạm khung đang chọn không làm gì | Không test nào khẳng định (đã đọc `EditorViewModelTest`, `EditorScreenTest`) | Test mới `sameFrameClick_doesNotReload` ở mục 4 |
| Các test còn lại của `EditorViewModelTest`, `EditorRouteTest`, `EditorScreenTest`, bốn ảnh chuẩn | Không đổi hành vi | Các test đó | Giữ; chỉ cập nhật phần dựng (`readyState()`, kho giả) theo trường và interface mới (ADR-0029) |

Kết quả `existing-tests.py`: xem mục 4.1, dòng "Test có sẵn".

## 4. Kiểm thử

Test dùng Robolectric với `@GraphicsMode(GraphicsMode.Mode.NATIVE)` ở mọi lớp có `Bitmap` (bài học của T-018: `ImageBitmap` và `Bitmap` không dùng được ở đồ họa mặc định). Màu đọc bằng `getPixel` trên `Bitmap` do test tự vẽ, không dùng `captureToImage()`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-2, vẽ một ngón: nét theo cọ, cỡ, màu | Unit test | `StrokeRasterizerTest.line_inkOnPathPaperAround`: ảnh 200 × 200 trong suốt, nét ngang y=100 từ x=20 tới 180, cỡ 8, màu `0xFF1A1C22`; `getPixel(100,100) == 0xFF1A1C22`, `getPixel(100,103)` cùng màu, `getPixel(100,110) == 0`, `getPixel(10,100) == 0x00` ở x=10 (ngoài đầu tròn). `singlePoint_isDot`: một điểm (50,50) cho mực ở (50,50), trong suốt ở (50,58). `opacity50_halfAlpha`: `alpha` của điểm giữa nét trong khoảng 126 đến 129. `emptyStroke_rejected`: `Stroke(brush, emptyList())` ném `IllegalArgumentException` |
| KB-2, nét hiện trên khung và layer đang chọn | Unit test | `FrameContentTest.commit_drawsOnlyOnActiveLayer`: khung hai layer, `commit(layer2, nét)`; ảnh của layer 2 có mực tại điểm giữa nét, layer 1 vẫn `bitmap == null`. `commit_createsCellAtCanvasSize`: ô trống sau `commit` có ảnh 720 × 1280. `draw_backgroundThenLayersThenLive`: nền trắng, layer 1 có ô đỏ kín, layer 2 (đang chọn) trống, `live` là nét ngang; trên ảnh ra 72 × 128: điểm trên nét là màu mực, điểm ngoài nét là đỏ; đổi layer đang chọn thành layer 1 và cho layer 2 một ô xanh kín thì điểm trên nét là xanh (nét nằm dưới layer trên). `draw_hiddenLayerNotDrawn` |
| KB-2, nét hiện ngay khi đang kéo, trên màn | Compose UI test | `EditorCanvasGestureTest.drag_drawsInkUnderFinger`: `EditorScreen` với `Ready` thật (`sampleFrameContent()` 9:16, công cụ `BRUSH`), `performTouchInput { down(a); moveTo(b) }` trên `editor_canvas_area` với a, b nằm trong ô canvas (tính từ `boundsInRoot` của `editor_canvas`), chưa `up`: vẽ `decorView` ra `Bitmap` (cách của `CLAUDE.md`, bước 10), điểm giữa a và b có màu mực, điểm cách đó 24 dp theo chiều dọc có màu nền. Sau `up()`: `onStroke` được gọi đúng một lần, `points` đầu và cuối đổi về tọa độ canvas đúng trong sai số 1 px (đối chiếu `toCanvas`) |
| KB-2, chạm không kéo | Compose UI test | `EditorCanvasGestureTest.tap_givesOnePointStroke`: `down` rồi `up`, `onStroke` nhận nét một điểm |
| KB-2, công cụ khác cọ không vẽ | Compose UI test và unit test | `EditorCanvasGestureTest.eraserTool_dragDrawsNothing`: công cụ `ERASER`, kéo một ngón, `onStroke` không được gọi. `EditorViewModelTest.strokeWithOtherTool_ignored`: `onToolClick(FILL)` rồi `onStroke`, `revision` không đổi, ô vẫn trống |
| KB-2, hai ngón: di chuyển, thu phóng, xoay, không có nét | Compose UI test | `EditorCanvasGestureTest.twoFingers_transformAndDrawNothing`: `down(0, p0); down(1, p1)` với p0, p1 đối xứng qua tâm ô `editor_canvas` (tâm lấy từ `boundsInRoot`, mỗi điểm cách tâm 100 px theo chiều ngang), `updatePointerTo` cả hai sao cho khoảng cách gấp đôi và quay 90 độ quanh cùng tâm, `move()`, rồi dời cả hai 60 px sang phải, `move()`, `up(0); up(1)`. `onStroke` không được gọi. Khung nhìn đọc từ một `SemanticsPropertyKey` tên `EditorCanvasViewportKey` (`internal`, khai báo trong `EditorCanvas.kt`, node `editor_canvas` đặt giá trị): `scale` bằng 2 sai số 0,01, trị tuyệt đối `rotationDegrees` bằng 90 sai số 0,5, `offset.x` tăng 60 sai số 0,5, `offset.y` không đổi sai số 0,5. Lần chạy thử (mục 4.1) chỉ đo `zoom`, `rotation`, `pan` của cử chỉ; số `offset` là số tính cho trường hợp tâm hai ngón trùng tâm ô canvas (thu phóng và xoay quanh tâm ô không đổi `offset`), chưa đo. Thêm một câu trên điểm ảnh: một ô đỏ kín ở layer, sau cử chỉ, điểm cách tâm ô canvas ban đầu 60 px sang phải vẫn là đỏ, và một điểm trước đó là nền ngoài ô canvas nay là đỏ (canvas đã to ra). `secondFingerMidStroke_cancelsStroke`: `down(0)`, `moveTo(0, ...)`, `down(1)`, `up(0)`, `up(1)`: `onStroke` không được gọi, ảnh vẽ ra không còn mực ở điểm giữa nét dở. `afterTwoFingers_oneFingerLeft_drawsNothing`: nhấc một ngón, kéo ngón còn lại, nhấc: không có nét |
| Nền không tràn ra ngoài ô canvas | Compose UI test | `EditorCanvasGestureTest.background_staysInsideCanvas`: dự án nền `BackgroundColor.DARK`, chế độ sáng; trên ảnh vẽ `decorView`, điểm ngoài mép ô canvas 8 dp có màu `surface` của theme, điểm trong ô có màu `#22262E`; lặp lại hai câu sau cử chỉ xoay 90 độ (điểm trong và ngoài tính theo ô đã xoay) |
| KB-2, hai ngón dùng được với mọi công cụ | Compose UI test | `EditorCanvasGestureTest.twoFingers_withCameraTool_stillTransform` |
| Khung nhìn: phép tính | Unit test | `CanvasViewportTest.toCanvas_identity`: `center = (500,800)`, `baseScale = 0.4`, canvas 720 × 1280: điểm `center` ra (360, 640), góc trên trái ô ra (0,0). `toCanvas_afterZoomAndPan`, `toCanvas_afterRotation90` (điểm ngay phải tâm 40 px màn ra điểm cách tâm 100 px canvas theo trục đã quay), `transformedBy_zoomsAroundCentroid` (điểm canvas dưới tâm hai ngón trước và sau khi thu phóng là một), `scale_clampedToLimits` (thu phóng 100 lần dừng ở 8, 0.001 dừng ở 0.5), `saver_roundTrips` |
| Khung nhìn xoay rồi vẽ: nét rơi đúng chỗ ngón | Compose UI test | `EditorCanvasGestureTest.rotatedViewport_strokeLandsUnderFinger`: sau cử chỉ hai ngón của test trên, kéo một ngón; điểm ảnh dưới ngón trên ảnh vẽ `decorView` là màu mực |
| KB-2, mốc nét vẽ đầu tiên | Unit test | `EditorViewModelTest.firstStroke_marksOnce`: kho giả có mốc `false`; hai lần `onStroke`, `markCalls == 1`, và `RecordingAppLogger` có đúng một dòng `info` thẻ `Editor` nội dung `First stroke: marked`. `markAlreadySet_neverCalls`: mốc `true` lúc mở, ba nét, `markCalls == 0`. `markFails_notRetriedInThisOpening`: `markFirstStrokeDrawn` trả `false`, nét thứ hai không gọi lại, có một dòng `warn` trong `RecordingAppLogger`. `twoStrokesBeforeMarkReturns_oneCall`: kho giả treo lời gọi đầu bằng `CompletableDeferred`, nét thứ hai tới trong lúc đó, `markCalls == 1` (hai yêu cầu chồng nhau). `lessonProject_marksToo`: dự án `ProjectKind.Lesson` vẫn ghi mốc. `reopenedScreen_triesAgain`: ViewModel mới với kho giả vẫn `false` thì nét đầu gọi lại một lần. `strokeIgnored_doesNotMark`: nét bị bỏ qua (công cụ khác, `frame == null`) không ghi mốc. Đối chứng: `firstStroke_marksOnce` phải đỏ khi kho giả mặc định mốc `true` |
| Mốc đi tới kho dùng chung | Unit test | `DefaultEditorRepositoryTest.markFirstStroke_goesToDeviceSettings`: kho cài đặt giả trong bộ nhớ; `firstStrokeDrawn()` là `false`, sau `markFirstStrokeDrawn()` là `true` (ghi rồi đọc lại) |
| Nét còn khi đổi khung rồi quay lại | Unit test | `EditorViewModelTest.strokeThenOtherFrameAndBack_keepsStroke`: nét ở khung 0, `onFrameClick(1)`, `onFrameClick(0)`; kho giả nhận `edited` có PNG của layer đang chọn cho khung 0. `strokeThenTwoQuickFrames_keepsStroke`: `onFrameClick(1)` rồi ngay `onFrameClick(2)` trước khi `packEdited` trả về; `editedCells` vẫn có khung 0 (kiểm qua `edited` của lần `loadFrame(0)` sau). `strokeThenAwayAndBackBeforePackReturns_keepsStroke` (hai yêu cầu chồng nhau): vẽ ở khung 0, `holdPack()`, `onFrameClick(1)`, `onFrameClick(0)` trước khi `packEdited` trả về, `releasePack()`; `edited` của lần `loadFrame(0)` thứ hai có dữ liệu của layer đang chọn. `DefaultEditorRepositoryTest.packThenLoad_roundTrips`: `commit` một nét, `packEdited`, `loadFrame` với `edited` đó: điểm giữa nét là màu mực; `loadFrame_editedWinsOverStore`; `loadFrame_undecodableCell_isEmpty`; `loadFrame_storeThrows_rethrowsIOException` (`assertTrue(error is IOException)`) |
| Chạm khung đang chọn không đọc lại | Unit test | `EditorViewModelTest.sameFrameClick_doesNotReload`: `rendered` của kho giả không dài thêm, `frame` không về `null` |
| Nét ghi vào ảnh làm màn vẽ lại | Unit test | `EditorViewModelTest.stroke_bumpsRevisionAndCommits`: `revision` tăng 1, ô của `activeLayerId` có mực; `activeLayerId == project.layers.last().id` |
| KB-1, xoay máy: nét, khung, công cụ còn | Compose UI test | `EditorRouteTest.recreate_keepsStroke`: vẽ một nét qua `performTouchInput`, `activityRule.scenario.recreate()`, ảnh vẽ `decorView` vẫn có mực ở chỗ nét; `recreate_keepsFrameAndTool` có sẵn giữ nguyên. `recreate_keepsViewport`: sau cử chỉ hai ngón (thu phóng 2 lần), `recreate()`, `EditorCanvasViewportKey` của `editor_canvas` vẫn có `scale` bằng 2 sai số 0,01; đối chứng: trước cử chỉ `scale` là 1. `frameClick_keepsViewport`: sau cử chỉ, chạm khung khác, `scale` vẫn bằng 2 |
| Màn vẽ không ghi vào dự án | Unit test | `DefaultEditorRepositoryTest`: kho giả `ReadOnlyStore` ném lỗi ở `write`, `writeFile`, `deleteFile`, `delete`; mọi test của lớp, gồm `packThenLoad_roundTrips`, chạy trên kho này |
| Giao diện có nét | Screenshot test | `EditorScreenScreenshotTest.drawingStrokes_light`, khung `en-w411dp-h891dp-xxhdpi`, `captureRoboImage("src/test/screenshots/EditorScreen_drawing-strokes_light.png")`: `Ready` với `sampleFrameContent()` đã `commit` ba nét cố định |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreen_drawing-no-ad_small.png` có sẵn từ T-018, không đổi: nét vẽ không thêm phần tử bố cục nào |
| Đúng thiết kế | Screenshot test cùng tên với từng ảnh thiết kế | Ticket không vẽ ảnh thiết kế mới. Hai ảnh của T-018 (dòng dưới) có sẵn, không ghi lại; `scripts/design-compare.sh editor` chạy lại, kết quả không đổi |
| Ảnh thiết kế của ticket khác (T-018): `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark` | Screenshot test | T-018 đã vẽ; ảnh chuẩn có sẵn, plan này không đổi |
| Ảnh thiết kế của ticket khác (T-022): `EditorScreen_tool-brush_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_color-picker_light`, `EditorScreen_color-picker_dark` | Screenshot test | T-022 vẽ |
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
| Chữ đúng bảng chữ của thiết kế | Compose UI test | Không thêm chữ; test chữ của T-018 giữ nguyên |
| KB-2, hai ngón trên máy thật: di chuyển, thu phóng, xoay mượt, không để lại chấm khi đặt hai ngón lệch nhau một nhịp | Kiểm tra thủ công (máy thật: cử chỉ nhiều ngón) | Bản staging: mở một dự án, vẽ vài nét, đặt hai ngón lần lượt rồi xoay, phóng to hết cỡ, thu nhỏ hết cỡ, vẽ tiếp khi đang xoay; nét rơi đúng dưới ngón, không có chấm thừa |
| KB-2, vẽ nhanh trên máy thật: nét liền, không gãy khúc, không trễ thấy rõ ở dự án 1080p | Kiểm tra thủ công (máy thật: FPS, khung hình) | Bản staging, dự án 1080p 9:16: vẽ các vòng tròn nhanh; nét tròn, theo kịp ngón |
| Vẽ bằng bút cảm ứng | Kiểm tra thủ công (máy thật: khác, cần bút cảm ứng thật; Robolectric `performTouchInput` chỉ sinh con trỏ kiểu ngón) | Máy có bút: vẽ một nét bằng bút, nét hiện như vẽ bằng ngón; đặt lòng bàn tay rồi vẽ, ghi lại điều thấy |
| Mốc nét đầu tiên trên máy | Kiểm tra thủ công (máy thật: khác, đọc log của bản staging) | `adb logcat -v threadtime \| grep ' VGL\.'`: sau nét đầu tiên của máy mới cài có dòng `First stroke: marked` (dòng `info` của `EditorViewModel.markFirstStrokeOnce`, ghi khi `markFirstStrokeDrawn()` trả `true`) và không có dòng `First-stroke mark not written`; đóng hẳn app, mở lại, vẽ thêm một nét: có dòng `Stroke: points=` nhưng không thấy lại `First stroke: marked` |
| Kịch bản emulator có sẵn vẫn qua | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-011-tao-du-an.txt`) | Tệp có sẵn, không sửa; `device-session` cuối phiên chạy nó. Trình chạy kịch bản không có lệnh kéo ngón, nên vẽ nét không viết được thành kịch bản |

**Đường tới lời gọi ghi mốc:** chỉ một đường, `onStroke` gọi `shouldMarkFirstStroke()`. Nét bị hủy (hai ngón) không tới `onStroke`. Các test ở dòng "mốc nét vẽ đầu tiên" phủ: nét đầu, nét sau, hai nét chồng nhau, mốc đã có, ghi lỗi, mở lại màn.

**Đối chứng trong chính các test phủ định** (không có thì chúng qua ngay trên khung rỗng của bước 3):

- `eraserTool_dragDrawsNothing`, `afterTwoFingers_oneFingerLeft_drawsNothing`, phần "không có nét" của `twoFingers_withCameraTool_stillTransform`: trước hết làm cùng cú kéo một ngón với công cụ `BRUSH` và khẳng định `onStroke` được gọi đúng một lần, rồi mới đổi công cụ hay làm cử chỉ hai ngón và khẳng định số lần gọi không tăng.
- `strokeWithOtherTool_ignored`: một nét với `BRUSH` làm `revision` tăng 1 trước, rồi `onToolClick(FILL)` và nét thứ hai không làm tăng nữa.
- `markAlreadySet_neverCalls`: cùng test dựng thêm một ViewModel với kho giả mốc `false`, một nét cho `markCalls == 1`.
- `strokeIgnored_doesNotMark`: sau các nét bị bỏ qua, chọn lại `BRUSH`, một nét cho `markCalls == 1`.
- `sameFrameClick_doesNotReload`: trước đó chạm một khung khác và khẳng định `rendered` dài thêm một.
- `loadFrame_undecodableCell_isEmpty`: khung có hai layer, một ô PNG đúng cạnh một ô hỏng; ô đúng có ảnh, ô hỏng `bitmap == null`.
- `background_staysInsideCanvas` (dòng mới của bảng): điểm trong ô phải có màu nền dự án, không chỉ điểm ngoài ô có màu `surface`.

**Bước đối chứng sau code** (ghi vào nhật ký): bỏ `onStrokeCancel` trong `canvasGestures` thì `secondFingerMidStroke_cancelsStroke` đỏ; bỏ `markTried` thì `twoStrokesBeforeMarkReturns_oneCall` đỏ; bỏ `NonCancellable` thì `strokeThenTwoQuickFrames_keepsStroke` đỏ. Đổi tạm bằng `perl -pi -e '<thay thế>' <tệp>`, `git diff --stat -- <tệp>`, chạy test, rồi `git checkout -- <tệp>`.

**Ngoại lệ viết test trước:** ảnh chuẩn `EditorScreen_drawing-strokes_light.png` (screenshot test qua khi chưa có ảnh chuẩn); phần nối `EditorRoute` với `viewModel::onStroke` được `EditorRouteTest.recreate_keepsStroke` kiểm, không phải ngoại lệ. Kiểm tay trên máy thật không viết trước được.

### 4.1. Chạy thử

- **Đã chạy thử:** cử chỉ bằng `pointerInput` (`awaitEachGesture`, `awaitFirstDown`, `calculatePan`, `calculateZoom`, `calculateRotation`, `calculateCentroid`, `PointerInputChange.pressure`, `historical`, `type`) do `performTouchInput` một ngón và hai ngón (`down(id, …)`, `updatePointerTo`, `move()`, `up(id)`) điều khiển, dưới `graphicsLayer`; nét bằng `android.graphics.Path` (`quadTo`, đầu tròn) lên `Bitmap` rồi gộp bằng `FrameComposer.compose` với `FrameBackground.Solid`. Test tạm `feature/editor/src/test/.../TrialStrokeGestureTest.kt` (3 test, không commit), ngày 2026-12-03, trên `origin/main` 60bcbbc trong worktree riêng.
- **Lệnh:** `scripts/check.sh`
- **Kết quả:** lần 1 đỏ ở `:feature:editor:ktlintTestSourceSetCheck` vì một lệnh `println` của test tạm xuống dòng sai kiểu (không liên quan kỹ thuật); sửa định dạng, lần 2: `== Cổng chất lượng: QUA`, "Test JVM: 3379 test, 0 lỗi. Ảnh screenshot: 164" (3376 test của nhánh chính cộng 3 test tạm). Số đo đã thấy trong `TEST-…TrialStrokeGestureTest.xml`:
  - Một ngón (`down`, hai `moveTo`, `up`): nhận đúng ba điểm `(30,30)`, `(90,30)`, `(150,90)`, một lần kết thúc nét, không lần hủy, `type = Touch`. `pressure` của con trỏ do `performTouchInput` sinh là `0.0`, không phải `1.0` như ngón thật: test của plan không khẳng định giá trị `pressure`, và code không được coi lực 0 là "không chạm".
  - Hai ngón (khoảng cách gấp đôi, quay 90 độ quanh cùng tâm, rồi dời 60 px): `zoom = 2.0`, `rotation = 90.0`, `pan = (60.0, 0.0)`, nét dở bị hủy đúng một lần, không nét nào kết thúc. Điểm duy nhất ghi được trước khi hủy là điểm chạm của ngón đầu.
  - Nét `Path` cỡ 8 màu đen trên ô 200 × 200, gộp qua `FrameComposer.compose` xuống 100 × 100 trên nền trắng: điểm trên nét `ff000000`, điểm ngoài nét `ffffffff`.
  - Chưa chạy thử: bút cảm ứng (`performTouchInput` không sinh con trỏ kiểu bút), `graphicsLayer` có xoay cộng đổi tọa độ ngược (test tạm chỉ đặt `scale = 1`), vẽ `decorView` ra ảnh khi đang giữ ngón, tốc độ vẽ ở 1080p. Bút và tốc độ kiểm trên máy thật (mục 4). Phương án dự phòng ở mục 3.4 chưa thử, và nó chỉ đổi cách vẽ và chỗ gắn cử chỉ: nó không phủ rủi ro "không đọc được điểm ảnh từ `decorView` khi ngón còn giữ hay khi canvas đã xoay". Năm test dựa vào cách đọc đó (`drag_drawsInkUnderFinger`, `secondFingerMidStroke_cancelsStroke`, `rotatedViewport_strokeLandsUnderFinger`, câu điểm ảnh của `twoFingers_transformAndDrawNothing`, `recreate_keepsStroke`) vẫn là test viết trước ở cả hai phương án; nếu cách đọc không chạy thì phiên gặp điều kiện dừng 8 (câu hỏi 8). Cũng chưa kiểm bốn ảnh chuẩn của T-018 có giữ nguyên khi ô canvas bọc `graphicsLayer` đơn vị.
- **Test có sẵn (`scripts/existing-tests.py`, 2026-12-03):** 575 test dùng tên hay tag của các file plan sửa; "Cần xem trước" 47, "Nên xem" 152. Phần lớn khớp chỉ vì từ chung `frame`, `Ready`, `Loading`, `Failed`, `open` ở module khác (`:core:ads`, `:feature:onboarding`, `:feature:sample`...), plan không chạm các module đó. Test của `:feature:editor` trong hai nhóm đã đọc: `EditorScreenTest.everyControl_reachable`, `allControls_present`, `currentFrame_visible`, `otherTool_selects` và `EditorScreenScreenshotTest.drawingNoAd_landscape`, `drawingNoAd_dark` (bố cục và tag `editor_canvas` giữ nguyên: giữ, chỉ đổi phần dựng); `EditorRouteTest.frameFailed_showsMessage` (giữ); `EditorViewModelTest.open_logsOnce` (giữ) và các test đọc `frameImage` (mục 3.5).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Đã xét: điểm 4 (thu thập dữ liệu) không chạm, vì mốc chỉ nằm trên máy, đã có trong spec mục 6 và không gửi đi; điểm 7 (module core, cấu hình build) không chạm, vì plan không sửa module core nào và chỉ thêm một dòng phụ thuộc vào `build.gradle.kts` của chính feature, như bốn feature khác (câu hỏi 7 để người duyệt xác nhận cách hiểu này); điểm 9 không chạm, vì không thêm hay đổi khóa DataStore.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Nhiều phần trong một module: 6 file mới, 8 file sửa ngoài test; đổi giao diện công khai `EditorRepository` và `EditorUiState.Ready` |
| B. Độ rõ của yêu cầu | 2 | Spec đã xác nhận, nhưng còn điều ảnh hưởng tới cách làm mà spec không nói: nét chưa lưu sống ở đâu trước T-020 (câu hỏi 1), hình ở khung nhỏ (câu hỏi 2), màu mực mặc định (câu hỏi 3), giới hạn thu phóng (câu hỏi 4), camera ảo trên màn vẽ, trái với plan T-004 đã duyệt (câu hỏi 5). Các câu được trả lời thì điểm này về 1 |
| C. Khả năng kiểm chứng tự động | 2 | Logic, cử chỉ giả lập và điểm ảnh có test; cảm giác nét, tốc độ ở 1080p, cử chỉ hai ngón thật và bút phải kiểm trên máy thật. Không viết được kịch bản emulator vì trình chạy không có lệnh kéo |
| D. Ảnh hưởng chéo | 1 | Dùng `:core:data` (mốc) và `:core:project` (`FrameComposer`, `BackgroundDecoder`, kho) mà không sửa. Không chạm file ngoài `feature/editor/` |
| E. Độ mới của kỹ thuật | 2 | Cử chỉ nhiều con trỏ tự viết và vẽ nét lên ảnh lần đầu có trong dự án; là kỹ thuật phổ biến của Compose và Android |
| **Tổng** | 9 | **Mức: Cao** |

Mức Cao vì tổng đạt 9, cần duyệt chéo. Ticket chấm sơ bộ Trung bình; plan không hạ điểm B khi các câu hỏi 1 tới 5 còn mở.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: Không có file dùng chung nào bị sửa. Dùng (không sửa) `DeviceSettingsRepository`, `FrameComposer`, `BackgroundDecoder`, `BackgroundPalette`, `ProjectStore`.
- Task khác có thể xung đột: T-020 (tự lưu) lấy `editedCells` và `packEdited` để ghi xuống kho, đổi dòng "saved"; T-021 (hoàn tác) bọc `FrameContent.commit`; T-022 thay `EditorBrushDefaults.PENCIL` bằng cọ đang chọn và dùng `StrokePoint.pressure`; T-027 thay `activeLayerId`; T-029 (onion skin) vẽ thêm trong `EditorCanvas`; T-037 (camera ảo) quyết cách hiện camera trên màn vẽ (câu hỏi 5). Mọi plan đó sửa `EditorViewModel.kt`, `EditorWorkspace.kt`: không chạy song song với T-019 trong một phiên mà không xếp sau.
- Đề xuất thứ tự chạy: sau T-018 (đã merge), trước T-020, T-021, T-026, T-029, T-039.

## 7. Điều kiện dừng riêng

- Phải ghi vào thư mục dự án (`ProjectStore.write`, `writeFile`, `ProjectRepository.save`) để tiêu chí của plan đạt thì dừng: ghi dự án là T-020.
- Phải sửa một module `:core:*` để vẽ hay để ghi mốc (ví dụ cần mở hàm `internal` của `FrameComposer`) thì dừng: plan được chấm không chạm điểm chặn 7.
- Một trong bốn ảnh chuẩn có sẵn của `feature/editor` lệch thì dừng (quy tắc chung), không ghi lại.

## 8. Câu hỏi cho người duyệt

Câu 1 tới 5 cần người quyết trước khi duyệt. Các câu còn lại là lựa chọn của AI, ghi để người duyệt biết.

1. **Nét vẽ sống ở đâu trước khi có tự lưu (T-020)?** Ticket ghi "ghi mốc nét vẽ đầu tiên (chỉ ghi dữ liệu...)" và T-018 cấm màn vẽ ghi vào dự án; spec KB-16 thuộc T-020. Đề xuất: T-019 chỉ giữ nét trong bộ nhớ của màn vẽ (còn khi đổi khung và xoay máy; mất khi rời màn vẽ hay tiến trình bị dừng), không ghi gì vào dự án. Hệ quả: bản staging giữa T-019 và T-020 vẽ được nhưng không giữ được tranh. Phương án khác: T-019 ghi luôn ô đã sửa khi rời khung và rời màn; khi đó plan chạm đúng rủi ro T-018 đã nêu (dự án bị xóa lúc đang mở) và trùng việc của T-020, nên AI không đề xuất.
2. **Hình trong khung nhỏ của dòng thời gian.** Plan T-018 ghi "hình trong khung nhỏ do T-019 thêm", ticket T-019 không nhắc. Đề xuất: không làm ở T-019 để giữ cỡ M; đưa vào T-020 (lúc đã có ô lưu để vẽ ảnh nhỏ từ kho) và sửa chú thích trong `EditorTimeline.kt` cho đúng. Phương án khác: làm ở đây, thêm khoảng 3 file và ghi lại bốn ảnh chuẩn. Nếu chọn chuyển đi thì người duyệt ghi việc "hình trong khung nhỏ" vào phạm vi ticket T-020 (hay một ticket mới) khi trả lời, vì hiện không ticket nào nhận việc này. Tương tự, plan T-004 giao việc gọi `ProjectThumbnails.update` khi rời màn vẽ cho T-019, T-020: plan này để cho T-020, vì ở T-019 chưa có gì được lưu.
3. **Màu mực mặc định của Pencil trước khi có bảng màu (T-022).** Cột phải đang hiện ô màu `secondary` của theme, không phải màu của bản vẽ. Đề xuất: mực `#1A1C22` (vai trò `onCanvas` của thiết kế) trên nền trắng, xanh, ảnh; `#FFFFFF` trên nền xám đậm để thấy được nét; ô màu ở cột phải giữ nguyên tới T-022 (không đổi ảnh chuẩn). Phương án khác: mực theo đúng ô màu đang hiện (`#2F6FE0`), không thấy được trên nền xanh. Mã `0xFF1A1C22` và `0xFFFFFFFF` khi đó là hằng viết trong `:feature:editor` (quy ước code không cho viết cứng mã màu giao diện; AI coi đây là dữ liệu của bản vẽ như `ProjectBackgroundColors`): cần người xác nhận, hay chỉ định đặt hằng ở chỗ khác.
4. **Giới hạn thu phóng và đặt lại khung nhìn.** Spec không ghi. Đề xuất: 0,5 đến 8 lần; không có nút hay cử chỉ đặt lại ở ticket này (thiết kế không có); khung nhìn giữ khi đổi khung, về mặc định khi mở lại màn vẽ.
5. **Camera ảo trên màn vẽ.** Plan T-004 viết màn vẽ hiện khung qua `cameraAt`; T-018 vẽ qua `FrameRenderer` nên đã qua camera. Đề xuất: từ T-019 màn vẽ hiện cả canvas không qua camera ảo (camera mặc định tắt, chưa có công cụ camera), để nét rơi đúng chỗ ngón; T-037 quyết cách hiện khung camera. Hệ quả: dự án khôi phục từ file có khóa camera sẽ hiện khác T-018.
6. **Cỡ cọ 8 là điểm ảnh của canvas dự án**, không đổi theo độ phân giải: nét ở dự án 1080p trông mảnh hơn ở 720p. Đề xuất giữ vậy tới T-022, vì thiết kế ghi cỡ theo "px".
7. **Thêm `implementation(project(":core:data"))` vào `feature/editor/build.gradle.kts`** có bị coi là chạm điểm chặn 7 (cấu hình build) không? AI hiểu là không (file build của chính feature, phụ thuộc vào module có sẵn, như bốn feature khác). Nếu người duyệt coi là có thì ghi `blocking_points`; mức rủi ro vẫn là Cao.
8. **Phần chưa chạy thử** (mục 4.1): đổi tọa độ khi canvas đã xoay, đọc điểm ảnh khi ngón còn giữ, bút cảm ứng. Mục 3.4 không phủ rủi ro đọc điểm ảnh, và năm test viết trước dựa vào cách đọc đó. Đề xuất: trước khi duyệt, chạy một test tạm bằng `scripts/check.sh`: một `Box` có `graphicsLayer(rotationZ = 90f, scaleX = 2f, scaleY = 2f)` vẽ nét bằng `drawIntoCanvas { it.nativeCanvas }`, `down` rồi `moveTo` chưa `up`, vẽ `decorView` ra `Bitmap`, đọc `getPixel`; cùng lần đó kiểm bốn ảnh chuẩn của T-018 không đổi khi ô canvas bọc `graphicsLayer` đơn vị. Không chạy thì phiên có thể gặp điều kiện dừng 8. Hiện trạng: chưa chạy.
9. **Bộ nhớ.** Một khung giải mã giữ mỗi ô có nét một ảnh 8 MB ở 1080p (10 layer là 80 MB trong trường hợp xấu nhất). Đề xuất chấp nhận ở T-019 (dự án hiện chỉ có một layer); T-027 xét lại khi có nhiều layer. `editedCells` cũng không có trần: PNG của một ô vẽ dày có thể 1 tới 3 MB, nên phiên vẽ dài trên nhiều khung giữ hàng chục MB tới khi T-020 ghi xuống kho; đề xuất chấp nhận tới T-020.
10. **Cỡ việc** (ghi chú rà soát): phạm vi lớn so với cỡ M. Có thể tách (a) nét một ngón, `FrameContent`, kho, mốc và (b) hai ngón, `CanvasViewport`, xoay. Đề xuất: giữ một plan, vì hai phần cùng sửa `EditorCanvas.kt` và `CanvasGestures.kt`; người duyệt muốn tách thì tách ticket trước khi duyệt.
11. **Tiêu chí D có thể là 2** (ghi chú rà soát) nếu một ticket khác cùng sửa `EditorViewModel.kt` hay `EditorWorkspace.kt` được đưa vào cùng sprint. AI chấm 1 vì chưa có plan nào như vậy; mức rủi ro vẫn là Cao ở cả hai cách chấm.
12. **Tên lớp `Stroke`** trùng `androidx.compose.ui.graphics.drawscope.Stroke`. Đề xuất: giữ tên, vì gói `drawing` không dùng lớp của Compose đó; phiên đổi thành `InkStroke` nếu trình biên dịch hay ktlint buộc (ADR-0032/L5).

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ.
Đường làm nhanh (ADR-0048): tiêu đề "Làm nhanh YYYY-MM-DD, phiên bản plan N", ghi trong lần đẩy cuối của PR, sau rà soát độc lập và trước CI; Kết quả ghi "merge bằng PR này", Kết quả CI ghi "CI của PR này", bỏ dòng Cần người xem sáng nay, ghi việc cần người kiểm. -->
