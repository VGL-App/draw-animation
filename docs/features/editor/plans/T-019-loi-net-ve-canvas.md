---
ticket: T-019
title: Lõi nét vẽ và canvas: cọ Pencil, di chuyển, thu phóng
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 26.5M        # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order: 2 # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer: Nhật # bắt buộc khi risk_level là high
approved_at: 2026-12-04
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-019: LÕI NÉT VẼ VÀ CANVAS: CỌ PENCIL, DI CHUYỂN, THU PHÓNG

## 1. Tóm tắt

Màn vẽ của T-018 mới chỉ hiện khung. Plan này cho vẽ nét một ngón bằng cọ Pencil lên khung đang chọn, cho hai ngón di chuyển, thu phóng, xoay canvas, và ghi mốc "nét vẽ đầu tiên" trên máy. Nét nằm trong bộ nhớ của màn vẽ; ghi vào dự án là T-020. Mọi thay đổi nằm trong `:feature:editor`. Toàn bộ code chính đã được viết thử và chạy qua `scripts/check.sh` (mục 4.1); phần rủi ro nhất được chép nguyên văn ở mục 3.1.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-2 | Khi vẽ bằng một ngón trên canvas thì nét theo cọ, cỡ, độ mờ, màu đang chọn hiện ngay trên khung và layer đang chọn | Chỉ có cọ Pencil với giá trị cố định: cỡ 8 điểm ảnh của canvas, độ mờ 100%, màu xanh đang hiện ở ô màu. Chọn cọ, cỡ, màu là T-022. "Layer đang chọn" là layer trên cùng tới khi có bảng layer (T-027). Nét hiện theo từng điểm khi ngón đang kéo. Chỉ vẽ khi công cụ là cọ |
| KB-2 | Khi kéo hai ngón trên canvas thì canvas di chuyển, thu phóng, xoay; không có nét nào được vẽ | Hai ngón dùng được với mọi công cụ. Ngón thứ hai chạm xuống giữa nét thì nét dở bị bỏ. Canvas không bao giờ bị đẩy ra khỏi vùng làm việc |
| KB-2 | Khi người dùng vẽ nét đầu tiên trên máy (ở bất kỳ dự án hay bài học nào) thì app nhớ mốc "nét vẽ đầu tiên" trên máy. Mốc này là dữ liệu dự phòng, không luật nào đọc (câu hỏi 24) | Ghi qua `DeviceSettingsRepository.markFirstStrokeDrawn()` của T-005, đúng KDoc của nó: chỉ khi mốc còn `false`, nhiều nhất một lần mỗi lần mở màn vẽ. Dự án bài học cũng ghi |
| KB-1 | Khi xoay máy hay ứng dụng bị hệ thống dừng tạm rồi quay lại thì khung, layer, công cụ đang chọn giữ nguyên | Đã có từ T-018. Thêm: nét đã nhấc tay và khung nhìn còn sau khi xoay máy. Hệ thống dừng hẳn tiến trình thì nét chưa lưu mất, tới khi có T-020 (câu hỏi 1) |

Các tiêu chí khác của KB-2 (bảng "Brush", chống rung, lực bút, tẩy, màu, hút màu) thuộc T-022, T-023. Bố cục của KB-1 đã xong ở T-018, plan này không đổi.

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark` (đã có screenshot test từ T-018, không ghi lại). Thiết kế không có số liệu riêng cho nét vẽ hay cử chỉ.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0029, ADR-0031 (test có sẵn).

## 3. Giải pháp

### 3.1. Cách làm

Gói mới `com.vgl.draw.animation.feature.editor.drawing`. Tên lớp `Stroke` trùng một lớp của Compose; không file nào cần cả hai, nên giữ tên.

**Nét** (`drawing/Stroke.kt`, Kotlin thuần):

- `data class StrokePoint(val x: Float, val y: Float, val pressure: Float)`: điểm ảnh của canvas dự án, gốc trên trái. `pressure` ghi lại cho T-022, T-019 không dùng.
- `enum class BrushKind { PENCIL }`, `data class BrushSpec(val kind: BrushKind, val sizePx: Float, val argb: Int, val opacityPercent: Int)`.
- `data class Stroke(val brush: BrushSpec, val points: List<StrokePoint>)`: ít nhất một điểm (`require`). `fun touches(width: Int, height: Int): Boolean`: khung bao của các điểm, nới thêm nửa cỡ cọ, có chạm canvas không.
- `object EditorBrushDefaults { const val PENCIL_SIZE_PX = 8f; fun pencil(background: Background): BrushSpec }`: màu `ProjectBackgroundColors.BLUE`; nền dự án xanh thì `ProjectBackgroundColors.WHITE`. Không viết mã màu mới.

**Vẽ nét ra ảnh** (`drawing/StrokeRasterizer.kt`): `object StrokeRasterizer { fun draw(canvas: android.graphics.Canvas, stroke: Stroke) }`. `Paint` khử răng cưa, đầu và khớp tròn, `alpha` nhân `opacityPercent / 100`. Mọi điểm trùng nhau thì `drawCircle` bán kính nửa cỡ cọ (một chạm thường cho vài điểm trùng). Còn lại một `Path`: `moveTo` điểm đầu, với mỗi cặp liền nhau `quadTo(điểm trước, trung điểm)`, cuối cùng `lineTo` điểm cuối. Nét đang kéo và nét đã xong dùng chung hàm này.

**Khung trong bộ nhớ** (`drawing/FrameContent.kt`):

- `class LayerCell(val layerId: LayerId, val visible: Boolean, bitmap: Bitmap?)`: `bitmap` và `edited: Boolean` đọc được từ ngoài, chỉ ghi trong module (`internal set`). Ô trống là `null`, ảnh chỉ tạo khi có nét đầu tiên (8 MB ở 1080p).
- `class FrameContent(val frameId: FrameId, val width: Int, val height: Int, val background: FrameBackground, val layers: List<LayerCell>)`. Không phải `data class`: ảnh đổi tại chỗ trên luồng chính, so sánh theo đối tượng. Không gọi `recycle()`: Compose có thể còn vẽ khung cũ thêm một lần.
- `fun commit(layerId: LayerId, stroke: Stroke): Boolean`: vẽ nét vào ô, đặt `edited`. Trả `false` và không đổi gì khi nét nằm hẳn ngoài canvas hay không có layer đó.
- `fun draw(canvas: Canvas, activeLayer: LayerId, live: Stroke?)`: trong `save()`, `clipRect(0, 0, width, height)`, `restore`: `FrameComposer.compose` với nền và các layer tới hết layer đang chọn, rồi nét đang kéo (nếu layer đó hiện), rồi `compose(background = null)` với các layer phía trên. Phải có `clipRect`, vì `compose` tô nền kín vùng cắt. Layer ẩn bỏ qua. Camera là `CAMERA_ORIGIN` (mục 8).

**Khung nhìn** (`drawing/CanvasViewport.kt`). Không lưu độ dời theo px mà lưu điểm của canvas đang nằm ở giữa vùng làm việc, kẹp trong canvas. Nhờ vậy không kéo mất canvas được (màn không có nút đặt lại), và xoay máy hay gập máy vẫn thấy đúng chỗ. Gần góc vuông thì tự nắn thẳng khi nhấc ngón. Code đã chạy thử, bỏ phần `import`:

```kotlin
/**
 * How the canvas sits in the work area. ([focusX], [focusY]) is the point of the canvas, as a fraction of its size, at
 * the center of the work area: kept on the canvas, so the canvas can never be lost, and the same after a rotation of
 * the device. [rotationDegrees] is clockwise on screen.
 *
 * `area` is the size of the work area and `box` the size of the canvas on screen at scale 1, both in screen pixels.
 */
data class CanvasViewport(
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    val scale: Float = 1f,
    val rotationDegrees: Float = 0f,
) {
    /** Where `graphicsLayer` moves the center of the canvas, from the center of the work area. */
    fun translation(box: Size): Offset =
        Offset((0.5f - focusX) * box.width, (0.5f - focusY) * box.height).rotated(rotationDegrees) * scale

    /** The place on the canvas, in pixels of `box`, under [point] of the work area. */
    fun toBox(point: Offset, area: Size, box: Size): Offset =
        (point - area.center).rotated(-rotationDegrees) / scale + Offset(focusX * box.width, focusY * box.height)

    /** Two fingers moved: [centroid] is where their middle was, [pan] how far it went. */
    fun transformedBy(
        centroid: Offset,
        pan: Offset,
        zoom: Float,
        rotation: Float,
        area: Size,
        box: Size,
    ): CanvasViewport {
        // A window too low for any canvas: dividing by its size would lose the viewport for good.
        if (box.isEmpty()) return this
        val held = toBox(centroid, area, box)
        val newScale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val newRotation = (rotationDegrees + rotation).mod(360f)
        val focus = held - (centroid + pan - area.center).rotated(-newRotation) / newScale
        return CanvasViewport(
            focusX = (focus.x / box.width).coerceIn(0f, 1f),
            focusY = (focus.y / box.height).coerceIn(0f, 1f),
            scale = newScale,
            rotationDegrees = newRotation,
        )
    }

    /** The fingers left: a canvas almost straight becomes straight. */
    fun settled(): CanvasViewport {
        val quarter = round(rotationDegrees / 90f) * 90f
        return if (abs(rotationDegrees - quarter) <= SNAP_DEGREES) copy(rotationDegrees = quarter.mod(360f)) else this
    }

    companion object {
        const val MIN_SCALE = 0.5f
        const val MAX_SCALE = 8f
        const val SNAP_DEGREES = 5f

        val Saver: Saver<CanvasViewport, Any> = listSaver(
            save = { listOf(it.focusX, it.focusY, it.scale, it.rotationDegrees) },
            restore = { CanvasViewport(it[0], it[1], it[2], it[3]) },
        )
    }
}

private fun Offset.rotated(degrees: Float): Offset {
    val radians = Math.toRadians(degrees.toDouble())
    val cos = cos(radians).toFloat()
    val sin = sin(radians).toFloat()
    return Offset(x * cos - y * sin, x * sin + y * cos)
}
```

**Cử chỉ** (`drawing/CanvasGestures.kt`). Code đã chạy thử, bỏ phần `import`:

```kotlin
/** What the fingers do on the work area. Every [onStrokeStart] is followed by one [onStrokeEnd] or [onStrokeCancel]. */
internal interface CanvasGestureListener {
    fun onStrokeStart(position: Offset, pressure: Float)
    fun onStrokeMove(position: Offset, pressure: Float)
    fun onStrokeEnd()
    fun onStrokeCancel()
    fun onTransform(centroid: Offset, pan: Offset, zoom: Float, rotation: Float)
    fun onTransformEnd()
}

/**
 * One finger draws when [drawEnabled]; two fingers move, zoom and rotate, and drop the stroke begun by the first one.
 * After two fingers nothing is drawn until every finger is up. The system taking the touch away (a call, the back
 * gesture) and this block being cancelled (another frame or tool, the screen going away) drop the stroke too.
 */
internal suspend fun PointerInputScope.detectCanvasGestures(drawEnabled: Boolean, listener: CanvasGestureListener) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var drawing = drawEnabled
        var transformed = false
        try {
            down.consume()
            if (drawing) listener.onStrokeStart(down.position, down.pressure)
            do {
                val event = awaitPointerEvent()
                // An up already consumed here is how Compose reports a touch taken away by the system.
                val takenAway = event.changes.any { it.changedToUpIgnoreConsumed() && it.isConsumed }
                val pressedCount = event.changes.count { it.pressed }
                if (drawing && (takenAway || event.changes.size > 1)) {
                    drawing = false
                    listener.onStrokeCancel()
                }
                if (drawing) {
                    val change = event.changes.single()
                    change.historical.forEach { listener.onStrokeMove(it.position, change.pressure) }
                    if (change.pressed) {
                        listener.onStrokeMove(change.position, change.pressure)
                    } else {
                        drawing = false
                        listener.onStrokeEnd()
                    }
                }
                if (pressedCount > 1) {
                    transformed = true
                    listener.onTransform(
                        centroid = event.calculateCentroid(useCurrent = false),
                        pan = event.calculatePan(),
                        zoom = event.calculateZoom(),
                        rotation = event.calculateRotation(),
                    )
                }
                event.changes.forEach { it.consume() }
            } while (pressedCount > 0)
        } finally {
            if (drawing) listener.onStrokeCancel()
            if (transformed) listener.onTransformEnd()
        }
    }
}
```

Mọi đường làm mất nét dở đều đi qua `onStrokeCancel`:

| Việc xảy ra khi ngón còn giữ | Kết quả | Vì sao |
| --- | --- | --- |
| Ngón thứ hai chạm vùng làm việc | Bỏ nét dở; tới khi nhấc hết ngón không vẽ nữa | KB-2 |
| Cuộc gọi, cử chỉ quay lại của hệ thống, app ra nền (hệ thống gửi `ACTION_CANCEL`) | Bỏ nét dở | Cử chỉ quay lại từ mép màn cũng tới bằng đường này, giữ lại thì để vệt thừa. Compose báo bằng một lần nhấc đã `isConsumed` |
| Chọn khung hay công cụ khác bằng ngón khác | Bỏ nét dở | `pointerInput` đổi khóa, khối cũ bị hủy, `finally` dọn. Nét không rơi sang khung mới |
| Xoay máy | Bỏ nét dở; nét đã nhấc tay còn | Màn bị dựng lại; spec KB-21 chỉ giữ nét đã nhấc tay |

**Ô canvas** (`EditorCanvas.kt`). `EditorWorkspace` gọi nó thay cho khối `Box` và `Image` hiện có, với `canvasSize = DpSize(canvasWidth, canvasWidth / ratio)` và `Modifier.fillMaxSize()`, trước hai thanh để hai thanh nằm trên và nhận chạm của mình. `clipToBounds()` giữ canvas đã phóng to khỏi đè thanh tiêu đề. Code đã chạy thử, bỏ phần `import`:

```kotlin
/**
 * The canvas in the middle of the work area, [canvasSize] large before the user zooms. The gestures belong to the whole
 * work area, so two fingers may land beside the canvas; a zoomed canvas is cut at the edge of the area.
 */
@Composable
internal fun EditorCanvas(
    state: EditorUiState.Ready,
    canvasSize: DpSize,
    onStroke: (FrameId, Stroke) -> Unit,
    modifier: Modifier = Modifier,
) {
    var viewport by rememberSaveable(state.project.id.value, stateSaver = CanvasViewport.Saver) {
        mutableStateOf(CanvasViewport())
    }
    var livePoints by remember { mutableStateOf(emptyList<StrokePoint>()) }
    val currentOnStroke by rememberUpdatedState(onStroke)
    val frame = state.frame
    val brush by rememberUpdatedState(EditorBrushDefaults.pencil(state.project.background))
    Box(
        modifier
            .clipToBounds()
            .testTag(EditorTestTags.CANVAS_AREA)
            // Another frame or tool begins a new block, which drops the stroke under way.
            .pointerInput(frame, state.tool, canvasSize) {
                val box = canvasSize.toSize()
                val listener = object : CanvasGestureListener {
                    private fun add(position: Offset, pressure: Float) {
                        if (frame == null) return
                        val place = viewport.toBox(position, size.toSize(), box)
                        livePoints = livePoints + StrokePoint(
                            x = place.x * frame.width / box.width,
                            y = place.y * frame.height / box.height,
                            pressure = pressure,
                        )
                    }

                    override fun onStrokeStart(position: Offset, pressure: Float) = add(position, pressure)

                    override fun onStrokeMove(position: Offset, pressure: Float) = add(position, pressure)

                    override fun onStrokeEnd() {
                        if (frame != null) currentOnStroke(frame.frameId, Stroke(brush, livePoints))
                        livePoints = emptyList()
                    }

                    override fun onStrokeCancel() {
                        livePoints = emptyList()
                    }

                    override fun onTransform(centroid: Offset, pan: Offset, zoom: Float, rotation: Float) {
                        viewport = viewport.transformedBy(centroid, pan, zoom, rotation, size.toSize(), box)
                    }

                    override fun onTransformEnd() {
                        viewport = viewport.settled()
                    }
                }
                detectCanvasGestures(drawEnabled = frame != null && state.tool == EditorTool.BRUSH, listener)
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(canvasSize)
                .graphicsLayer {
                    val translation = viewport.translation(size)
                    translationX = translation.x
                    translationY = translation.y
                    scaleX = viewport.scale
                    scaleY = viewport.scale
                    rotationZ = viewport.rotationDegrees
                }
                .background(state.project.backgroundColor())
                .testTag(EditorTestTags.CANVAS)
                .drawBehind { drawFrame(state, livePoints.takeIf { it.isNotEmpty() }?.let { Stroke(brush, it) }) },
        )
    }
}

private fun DrawScope.drawFrame(state: EditorUiState.Ready, live: Stroke?) {
    val frame = state.frame ?: return
    drawIntoCanvas {
        val canvas = it.nativeCanvas
        val saved = canvas.save()
        canvas.scale(size.width / frame.width, size.height / frame.height)
        frame.draw(canvas, state.activeLayerId, live)
        canvas.restoreToCount(saved)
    }
}
```

Khối vẽ bắt `state`, nên `revision` đổi là vẽ lại. Nét đã xong vào ảnh trước khi `livePoints` về rỗng, trong cùng một lần gọi, nên không nháy.

**Trạng thái** (`EditorUiState.Ready`): `frameImage: ImageBitmap?` thành `frame: FrameContent?`; thêm `revision: Int = 0` ở cuối và `val activeLayerId: LayerId get() = project.layers.last().id` (dự án mở được luôn có ít nhất một layer, `ProjectFormat` kiểm).

**Kho** (`data/EditorRepository.kt`, `DefaultEditorRepository.kt`): bỏ `frameImage`. Lớp cài đặt nhận `ProjectStore`, `DeviceSettingsRepository`, `AppLogger` (không còn `FrameRenderer`); vẫn không ghi gì vào dự án. Bốn hàm mới:

- `suspend fun loadFrame(project: Project, frameIndex: Int, edited: Map<LayerId, ByteArray>): FrameContent`, chạy trong `withContext(Dispatchers.Default)`: mỗi layer lấy PNG trong `edited`, không có thì `store.readFile(project.id, ProjectFile.Cell(frame.id, layer.id))`. Giải mã với `inMutable = true`, `ARGB_8888`; khác cỡ canvas thì vẽ lại cho vừa; không giải mã được thì log `warn` và là ô trống. Nền như `StoreFrameRenderer`: màu từ `BackgroundPalette.Default`, ảnh "Photo" qua `BackgroundDecoder.decode`, thiếu hay hỏng thì nền trắng kèm log `warn`. `IOException` của kho đi ra ngoài.
- `suspend fun packEdited(frame: FrameContent): Map<LayerId, ByteArray>`: PNG của các ô `edited`, cũng ở `Dispatchers.Default`. Không đổi dấu `edited` (khung này đã bị bỏ).
- `suspend fun firstStrokeDrawn(): Boolean`, `suspend fun markFirstStrokeDrawn(): Boolean`: chuyển tới `DeviceSettingsRepository`.

**ViewModel** (`EditorViewModel`). Giữ `editedCells` (PNG các ô đã sửa của khung đã rời) và chỉ một khung giải mã tại một lúc:

```kotlin
/** PNG of the layers drawn on, for the frames left behind. Only in memory until T-020 saves them. */
private val editedCells = mutableMapOf<FrameId, Map<LayerId, ByteArray>>()

/** The frames whose strokes are still being packed. */
private val packJobs = mutableMapOf<FrameId, Job>()
private var firstStrokeChecked = false

/** A stroke done on frame [frameId]; dropped when that frame is no longer the open one. */
fun onStroke(frameId: FrameId, stroke: Stroke) {
    val current = state.value as? EditorUiState.Ready ?: return
    val frame = current.frame?.takeIf { it.frameId == frameId } ?: return
    if (current.tool != EditorTool.BRUSH || !frame.commit(current.activeLayerId, stroke)) return
    state.value = current.copy(revision = current.revision + 1)
    logger.debug(LOG_TAG, "Stroke: points=${stroke.points.size}")
    markFirstStrokeOnce()
}

/**
 * Keeps the strokes of a frame left behind, in a job of its own: choosing other frames neither stops it nor waits
 * for it. Only opening the same frame again does.
 */
private fun keepStrokes(frame: FrameContent?) {
    if (frame == null || frame.layers.none { it.edited }) return
    val id = frame.frameId
    val job = viewModelScope.launch {
        val packed = repository.packEdited(frame)
        editedCells[id] = editedCells[id].orEmpty() + packed
    }
    packJobs[id] = job
    job.invokeOnCompletion { packJobs.remove(id, job) }
}

/** At most one try each time the screen is opened, as `DeviceSettingsRepository` asks. */
private fun markFirstStrokeOnce() {
    if (firstStrokeChecked) return
    firstStrokeChecked = true
    viewModelScope.launch {
        if (repository.firstStrokeDrawn()) return@launch
        if (repository.markFirstStrokeDrawn()) {
            logger.info(LOG_TAG, "First stroke: marked")
        } else {
            logger.warn(LOG_TAG, "First stroke: not marked")
        }
    }
}
```

- `onFrameClick(index)`: chạm khung đang chọn mà `frame != null` thì không làm gì. `frame == null` (lần đọc trước lỗi) thì đọc lại: dự án mới chỉ có một khung, không cho đọc lại thì người dùng bị kẹt. Chạm khung khác: `keepStrokes(current.frame)`, đặt `frame = null`, rồi `showFrame`.
- `showFrame`: trong khối `try` có sẵn, `val id = project.frames[index].id`, `packJobs[id]?.join()`, rồi `repository.loadFrame(project, index, editedCells[id].orEmpty())`. Chỉ chờ job nén của đúng khung sắp mở: chờ khung khác thì người dùng vẽ ngay sau khi đổi khung sẽ mất cả nét, vì lúc đó `frame == null`. Phần xử lý lỗi và `ensureActive()` giữ như T-018.
- `keepStrokes` không thuộc `frameJob`, nên đổi khung liên tiếp không hủy nó. Một khung không bao giờ có hai job nén cùng lúc: muốn rời lần nữa thì phải mở lại được, mà mở lại thì đã chờ job cũ. Job xong tự ra khỏi `packJobs`.
- Log mỗi nét ở mức `debug`: mức `info` sẽ đẩy log có ích ra khỏi báo cáo Crashlytics.
- `canUndo`, `canRedo` vẫn `false` (T-021). Không thêm sự kiện phân tích.

**Nối màn:** `EditorScreen` và `EditorWorkspace` thêm tham số `onStroke: (FrameId, Stroke) -> Unit` ngay trước `onComingSoon`; `EditorRoute` truyền `viewModel::onStroke`. Thêm `EditorTestTags.CANVAS_AREA = "editor_canvas_area"`. Chữ ký `EditorRoute` và `AppNavHost.kt` không đổi.

**Để ticket sau:** ghi nét vào dự án, dòng "saved" thật, `ProjectThumbnails.update` (T-020); hoàn tác (T-021); chọn cọ, lực bút, bỏ qua lòng bàn tay (T-022); chọn layer (T-027); hình trong khung nhỏ của dòng thời gian (T-059).

**Khung rỗng của bước 3** (để test biên dịch được và đỏ đúng lý do): các kiểu dữ liệu như trên; `touches` và `commit` trả `false`; `StrokeRasterizer.draw`, `FrameContent.draw`, `detectCanvasGestures`, `onStroke` và `keepStrokes` của ViewModel để trống; `translation`, `toBox` trả `Offset.Zero`; `transformedBy`, `settled` trả `this`; `Saver.restore` trả `CanvasViewport()` (trả `null` làm test xoay máy có sẵn ném lỗi); `onFrameClick` giữ như T-018; kho trả khung không có ô, nền `FrameBackground.Solid(0)`, `packEdited` trả map rỗng, hai hàm mốc trả `false`. `EditorCanvas` chỉ vẽ nền như T-018.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/build.gradle.kts` | Thêm `implementation(project(":core:data"))`, như `:feature:projects` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/Stroke.kt` | Mô hình nét, cọ mặc định |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/StrokeRasterizer.kt` | Vẽ một nét |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | Khung trong bộ nhớ |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CanvasViewport.kt` | Khung nhìn |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CanvasGestures.kt` | Cử chỉ |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Ô canvas và vùng cử chỉ |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Gọi `EditorCanvas`; tham số `onStroke`. Bố cục không đổi |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Tham số `onStroke`, tag `CANVAS_AREA` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `frame`, `revision`, `activeLayerId`; KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Nét, cất nét khi đổi khung, mốc; KDoc "only reads" |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimeline.kt` | Chỉ chú thích "T-019 adds the drawing" thành "T-059 adds the drawing" |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | Bốn hàm mới thay `frameImage` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài bốn hàm |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/CanvasViewportTest.kt` | Mục 4 |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContentTest.kt` | Mục 4, gồm test của nét |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvasGestureTest.kt` | Mục 4 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModelTest.kt` | Test mới; sáu test đổi trường đọc (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Test mới; một test viết lại (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Thêm một test |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Chỉ truyền `onStroke = { _, _ -> }` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Truyền `onStroke`; thêm `drawingStrokes_light`; KDoc |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | Kho giả theo interface mới (mục 4). Vào commit test của bước 3 |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_drawing-strokes_light.png` | Ảnh chuẩn mới |

Bốn ảnh chuẩn có sẵn của `:feature:editor` không được đổi; lần chạy thử ghi lại cả bộ và chúng không đổi một byte nào. `app/src/deviceScenarios/T-011-tao-du-an.txt` không sửa: tag `editor_canvas` giữ nguyên. Chuỗi `frameImage` trong code chỉ có ở các file của bảng.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không thêm.
- Quảng cáo: Không chạm.
- Sự kiện phân tích: Không chạm.
- Dữ liệu trên máy: mốc "nét vẽ đầu tiên" (spec mục 6), khóa có sẵn của `:core:data`. Không ghi gì vào thư mục dự án.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. Các API dùng không cần quyền ở mọi phiên bản từ 26 tới 36.
- **Thư viện và SDK:** Không thêm. Code thử biên dịch với đúng các lớp này; `:core:data` là module có sẵn. Không đổi `gradle/libs.versions.toml`.

### 3.4. Phương án dự phòng

Không có. Cách làm chính đã chạy trọn trên Robolectric (mục 4.1). Điều còn chưa biết là tốc độ trên máy thật, phiên không đo được; người thử ở mục 4, chậm thì thành phản hồi. Hướng sửa khi nét dài bị chậm: thay `livePoints` (chép lại cả danh sách mỗi lần có điểm) bằng danh sách thêm tại chỗ kèm một bộ đếm để Compose vẽ lại, và giữ một `Path` nối dần thay vì dựng lại từ đầu mỗi khung hình. Không làm trước khi có số đo. Code ở mục 3.1 là bản đã chạy, không phải bắt buộc từng dòng: ktlint, lint hay rà soát cần đổi thì đổi, giữ hành vi và test.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Kho trả ảnh khung đã gộp, đúng cỡ dự án, có nền | Kho trả `FrameContent` đúng cỡ canvas, có nền | `DefaultEditorRepositoryTest.frameImage_projectSizeWithBackground` | Viết lại tại chỗ, tên mới `loadFrame_cellsAtCanvasSizeWithBackground`: `loadFrame(sampleProject(), frameIndex = 3, edited = emptyMap())` cho `width == 1080`, `height == 1920`, `background == FrameBackground.Solid(ProjectBackgroundColors.WHITE)`; kho chỉ đọc đúng một tệp, `ProjectFile.Cell(project.frames[3].id, layer.id)`; `store.reads` vẫn rỗng. Lớp giả `RecordingRenderer` bỏ, vì `FrameRenderer` không còn dùng. `ReadOnlyStore.readFile` trả tệp trong `files` và ghi vào `fileReads` thay vì ném lỗi; các hàm ghi vẫn ném lỗi |
| `Ready` mang `frameImage` của khung, `null` khi đang vẽ khung | `Ready` mang `frame`, `null` khi đang đọc khung | `EditorViewModelTest`: `newViewModel_sameSavedState_keepsFrameAndTool`, `savedFrameGone_opensFirstFrame`, `frameClick_showsThatFrame`, `twoQuickFrames_lastWins`, `frameFails_dropsOldImageAndReports`, `flagTurnsOffWhileOpen_staysOpen` | Giữ ý định và số câu. Chỉ đổi `.frameImage` thành `.frame` và `repository.imageOf(n)` thành `repository.contentOf(n)`. Các câu về `repository.rendered` giữ nguyên. Đổi theo câu viết sẵn ở đây nên không tính vào giới hạn 3 câu của ADR-0031. Chạy thử: sáu test qua với đúng cách đổi này |
| Khung hiện qua camera ảo của dự án | Màn vẽ hiện cả canvas, không qua camera (mục 8) | Không test nào của `:feature:editor` | Không cần câu mới: `FrameContent` không nhận camera |
| Chạm khung nào cũng đọc lại khung | Chạm khung đang chọn đã đọc được thì không làm gì | Không test nào | Test mới `failedFrame_clickedAgain_readsAgain` |
| Bố cục, chữ, các nút | Không đổi | Các test còn lại của `EditorScreenTest`, `EditorRouteTest`, `EditorViewModelTest`, bốn ảnh chuẩn | Giữ; chỉ thêm tham số `onStroke` ở phần dựng (ADR-0029) |

Kết quả `scripts/existing-tests.py`: 575 test dùng tên hay tag của các file plan sửa, "Cần xem trước" 46, "Nên xem" 145; hầu hết ở module khác và chỉ khớp vì từ chung như `frame`. Của `:feature:editor` là `EditorScreenTest.everyControl_reachable`, `allControls_present`, `currentFrame_visible`, `otherTool_selects` và `EditorRouteTest.frameFailed_showsMessage`: giữ nguyên câu khẳng định. Lần chạy thử cho thấy mọi test có sẵn của cả repo vẫn qua, ngoài các test ghi ở bảng trên.

## 4. Kiểm thử

Quy ước cho mọi test dưới đây, đều rút từ lần chạy thử:

- `@GraphicsMode(GraphicsMode.Mode.NATIVE)` ở mọi lớp có `Bitmap`. `CanvasViewportTest` là JUnit thuần.
- Đọc màu: vẽ `decorView` ra `Bitmap` bằng `draw(Canvas(bitmap))`, rồi `getPixel`. Chạy được cả khi ngón còn giữ và khi canvas đã xoay.
- Chỗ của một điểm canvas trên màn: node `editor_canvas`, `fetchSemanticsNode().layoutInfo.coordinates.localToWindow(Offset(x * rộng / 1080, y * cao / 1920))`. Phép này đã gồm thu phóng và xoay, không dùng lại công thức của `CanvasViewport`, nên test bắt được công thức sai. Không dùng `boundsInRoot`, nó bị cắt theo màn.
- Cử chỉ: `performTouchInput` trên `editor_canvas_area`, tọa độ trừ `positionInWindow` của vùng đó. Con trỏ giả có `pressure = 0`; không khẳng định `pressure`.
- Không dùng `moveWithHistory`: nó đặt sai tọa độ điểm lịch sử (lệch đúng bằng vị trí của node). Điểm gộp được kiểm bằng `MotionEvent` thật.
- Không cần dừng `mainClock`. Test nào vẫn dừng thì gọi `waitForIdle()` quanh mỗi `advanceTimeByFrame()`.

`Fakes.kt`: `sampleFrameContent(project, frameIndex)` (khung trống đúng cỡ canvas); `readyState(frame = null)`; `FakeEditorRepository` có `contentOf(n)` trả cùng một đối tượng mỗi lần, `rendered` ghi trong `loadFrame`, `editedGiven[n]` là `edited` của lần đọc gần nhất, `holdPack()` và `releasePack()` treo `packEdited`, `packEdited` trả một `ByteArray` cho mỗi ô `edited`, `firstStrokeDrawn`, `markSucceeds`, `markCalls`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-2, nét theo cọ, cỡ, màu, trên layer đang chọn | Unit test | `FrameContentTest`, khung 200 × 400 hai layer, nét ngang y = 100 từ x = 20 tới 180, cỡ 8. `commit_onlyActiveLayer`: layer dưới `bitmap == null`, không `edited`; layer trên có ảnh 200 × 400, màu mực ở (100,100), (100,102), (18,100), trong suốt ở (100,106), (14,100). `commit_besideCanvas_nothing`: nét nằm hẳn ngoài mép trái trả `false`, ô vẫn `null`; thêm một điểm bên trong thì trả `true`. `draw_liveStrokeBetweenLayers`: ô dưới đỏ kín, ô trên xanh kín; nét đang kéo ở layer trên thì thấy mực, ở layer dưới thì thấy xanh; layer trên ẩn thì nét ở layer dưới thấy mực và nét ở layer trên không hiện. `draw_backgroundStaysInside`: ảnh 300 × 500, nền trắng ở (199,399), trong suốt ở (201,399) và (199,401). `dot_opacity`: một điểm (50,50) cho mực ở đó, trong suốt ở (50,58); độ mờ 50% cho `alpha` 127 |
| KB-2, nét đang kéo và nét đã xong giống nhau | Unit test | `FrameContentTest.liveAndCommitted_samePixels`: một nét cong 60 điểm, kênh đỏ lệch tối đa 2 (đo thật: 1); đối chứng: ảnh có nét khác ảnh không nét |
| KB-2, nét hiện ngay dưới ngón | Compose UI test | `EditorCanvasGestureTest.drag_drawsInkUnderFinger`: từ điểm canvas (200,400) tới (800,400), chưa nhấc: giữa nét là màu mực, cách 72 px màn theo chiều dọc là trắng, chưa có nét nào được giao. Nhấc: đúng một nét, hai đầu lệch dưới 1 điểm ảnh canvas (đo thật: 0,625), mực vẫn còn |
| KB-2, nét nhanh không mất điểm | Compose UI test | `EditorCanvasGestureTest.batchedMotionEvent_pointsUnderFinger`: gửi `ACTION_DOWN`, một `ACTION_MOVE` có `addBatch`, `ACTION_UP` vào `decorView.dispatchTouchEvent` trong `runOnUiThread`; đúng một nét, có điểm giữa x = 500, mọi điểm có y = 400, sai số 1 |
| KB-2, hai ngón di chuyển, thu phóng, xoay; nét sau đó rơi đúng dưới ngón | Compose UI test | `EditorCanvasGestureTest.rotatedViewport_strokeLandsUnderFinger`: hai ngón cách tâm 100 px hai bên, thành cách 200 px trên và dưới, rồi dời 60 px sang phải. Tâm canvas dời (60,0), sai số 2; 100 điểm ảnh canvas sang phải nay là (0,160) px màn, sai số 1 (phóng 2 lần, xoay 90 độ); chưa có nét nào. Rồi vẽ một ngón từ (300,900) tới (800,900) của canvas: mực giữa nét, cách 72 px theo chiều ngang là trắng, hai đầu lệch dưới 1 |
| Vùng làm việc đổi cỡ (chia đôi màn hình, gập máy) | Compose UI test | `areaChangesSize_strokeStillUnderFinger`: `EditorScreen` trong `Modifier.requiredHeight` đổi được. Chạm một cái trước (khối cử chỉ chỉ chạy từ lần chạm đầu, thiếu bước này test không bắt được lỗi), đổi 891 dp thành 600 dp, canvas hẹp đi hơn 50 px, vẽ từ (200,400) tới (800,400): hai đầu lệch dưới 1 |
| Canvas gần thẳng thì tự thẳng | Compose UI test | `smallTurn_straightensWhenFingersLeave`: hai ngón cách tâm 200 px hai bên, xoay khoảng 3 độ: mép phải canvas thấp hơn mép trái hơn 30 px (đo thật: 45); nhấc cả hai: bằng nhau, sai số 0,5 |
| KB-2, hai ngón thì không có nét | Compose UI test | `secondFinger_dropsStroke`: đang kéo nét thì thấy mực; ngón hai chạm thì mực mất; nhấc ngón hai, kéo tiếp, nhấc: không nét nào được giao |
| KB-2, hai ngón dùng được với mọi công cụ; công cụ khác không vẽ | Compose UI test | `otherTool_movesButDoesNotDraw`: chạm một cái với cọ cho đúng một nét, các điểm trùng nhau; đổi sang `ERASER`, kéo một ngón: vẫn một nét; hai ngón: điểm canvas (100,100) dời hơn 50 px |
| Nét dở khi bị ngắt | Compose UI test | `touchTakenAway_dropsStroke`: kéo (thấy mực), `cancel()`: không còn mực, không nét nào được giao, nét sau vẽ bình thường. `frameChangesMidStroke_dropsStroke`: kéo (thấy mực), đổi `frame`: không còn mực, kéo tiếp và nhấc: không nét nào được giao |
| Canvas phóng to không đè thanh tiêu đề | Compose UI test | `zoomedCanvas_staysInWorkArea`: bốn lần cử chỉ hai ngón ở trên; ngay trong mép trên của vùng làm việc là trắng, ngay ngoài mép là màu `surface` |
| Khung nhìn | Unit test | `CanvasViewportTest`, vùng 1000 × 1600, canvas 400 × 800. `toBox_untouched`: tâm vùng ra (200,400), (300,400) ra (0,0). `toBox_zoomedAndRotated` (phóng 2, xoay 90): tâm + (0,40) ra (220,400), tâm + (40,0) ra (200,380). `transform_keepsPointUnderFingers`: khung nhìn (0,4; 0,6; 1,5; 20 độ), tâm hai ngón (430,700), dời (30,-20), phóng 1,3, xoay 25: điểm dưới hai ngón giữ nguyên, sai số 0,01; `scale` 1,95; góc 45. `scale_stopsAtLimits`: 8 và 0,5. `farPan_keepsCanvasInSight`: dời 9000 px sang phải thì tâm vùng ra (0,400) và `translation` là (200,0); canvas cỡ 0 (cửa sổ quá thấp) thì khung nhìn giữ nguyên. `settled_straightensOnlyNearQuarterTurns`: 356 thành 0, 94 thành 90, 30 giữ. `saver_roundTrips` |
| KB-1, xoay máy | Compose UI test | `EditorRouteTest.recreate_keepsStrokeAndViewport_dropsUnfinished`: vẽ nét qua tâm; hai ngón phóng 2 lần (`scale` đo qua tọa độ: trước 1, sau 2, sai số 0,01); kéo nét thứ hai không nhấc (thấy mực); `recreate()`: phóng vẫn 2, nét đầu còn, nét thứ hai mất. Chạm khung 2: phóng vẫn 2, không có nét. Test có sẵn `recreate_keepsFrameAndTool` giữ |
| Nét ghi vào đúng khung, đúng lúc | Unit test | `EditorViewModelTest.stroke_bumpsRevisionOnTopLayer`. `strokeIgnored_changesNothing`: nét khi công cụ là `FILL`, nét của khung khác, nét ngoài canvas: `revision` 0, `markCalls` 0; đối chứng: một nét đúng cho 1 và 1 |
| Nét còn khi đổi khung nhanh | Unit test | `EditorViewModelTest.strokeThenTwoQuickFrames_keepsStroke`: vẽ ở khung 0, `holdPack()`, chạm khung 1, 2, rồi 0, `releasePack()`: `editedGiven[0]` có layer trên cùng, `frame` là khung 0. `packingOneFrame_doesNotHoldAnother`: vẽ ở khung 0, `holdPack()`, chạm khung 1: có `frame` ngay và vẽ được (`revision` 2); chạm lại khung 0: `frame` còn `null` tới khi `releasePack()`, rồi `editedGiven[0]` có nét. `layersEditedInTurn_allKept`: dự án hai layer; vẽ layer dưới (`frame.commit`), rời và quay lại khung; đặt lại `edited = false` ở mọi ô (kho giả trả cùng một đối tượng), vẽ layer trên, rời và quay lại: `editedGiven[0]` có cả hai layer. `DefaultEditorRepositoryTest.packThenLoad_roundTrips`: vẽ, nén, đọc lại: màu mực ở (200,100), trong suốt ở (200,110), ảnh sửa được |
| Khung đọc lỗi thì chạm lại để đọc | Unit test | `EditorViewModelTest.failedFrame_clickedAgain_readsAgain`: khung 0 lỗi, hết lỗi, chạm khung 0: có `frame`; chạm lần nữa: `rendered` vẫn `[0, 0]` |
| Đọc khung từ kho | Unit test | `DefaultEditorRepositoryTest.loadFrame_editedThenStore_damagedIsEmpty_otherSizeScaled`: bốn layer, kiểm `cells.size` là 4 trước: ô của kho (đỏ), ô có trong cả kho và `edited` (lấy `edited`, xanh), ô hỏng (`null`), ô 100 × 200 (thành 1080 × 1920, sửa được). `loadFrame_photoBackground_missingIsWhite`: thiếu ảnh thì nền trắng, có ảnh thì `FrameBackground.Photo`. `loadFrame_storeFails_throwsIOException`: lần đầu đọc được, lần hai kho ném; `assertTrue(error is IOException)` |
| KB-2, mốc nét vẽ đầu tiên | Unit test | `EditorViewModelTest.firstStroke_marksOnce`: hai nét, `markCalls == 1`, một dòng `First stroke: marked`. `markAlreadySet_neverWritten`: ViewModel thứ hai trên cùng kho không ghi nữa. `markFails_triedAgainOnlyOnNextOpening`: hai nét, một lần gọi, một dòng `warn`; ViewModel mới gọi thêm một lần. `lessonProject_marksToo`. `DefaultEditorRepositoryTest.firstStroke_readAndWrittenOnDevice`: `false`, ghi, rồi `true` |
| Màn vẽ không ghi vào dự án | Unit test | Mọi test của `DefaultEditorRepositoryTest` chạy trên `ReadOnlyStore`, kho ném lỗi ở mọi hàm ghi |
| Giao diện có nét | Screenshot test | `EditorScreenScreenshotTest.drawingStrokes_light`, khung `en-w411dp-h891dp-xxhdpi`, `captureRoboImage("src/test/screenshots/EditorScreen_drawing-strokes_light.png")`: một vòng tròn 61 điểm bán kính 250 quanh (540,700), một đường sóng 41 điểm quanh y = 1300, một chấm ở (540,700) |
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
| KB-2, hai ngón trên máy thật | Kiểm tra thủ công (máy thật: cử chỉ nhiều ngón) | Bản staging: vẽ vài nét, đặt hai ngón lệch nhau một nhịp rồi kéo, phóng hết cỡ, thu hết cỡ, xoay; vẽ tiếp khi đang xoay. Nét rơi đúng dưới ngón, không có chấm thừa, không kéo mất canvas |
| KB-2, vẽ nhanh trên máy thật | Kiểm tra thủ công (máy thật: FPS, khung hình) | Dự án 1080p 9:16: vẽ vòng tròn nhanh, rồi một nét dài khoảng 20 giây không nhấc. Nét tròn, theo kịp ngón tới cuối |
| Vẽ bằng bút cảm ứng | Kiểm tra thủ công (máy thật: khác, cần bút cảm ứng thật, test chỉ sinh con trỏ kiểu ngón) | Vẽ một nét bằng bút: hiện như vẽ bằng ngón. Tì lòng bàn tay rồi vẽ, ghi lại điều thấy cho T-022 |
| Mốc trên máy | Kiểm tra thủ công (máy thật: khác, đọc log của bản staging) | `adb logcat -v threadtime \| grep ' VGL\.'`: nét đầu tiên của máy mới cài cho dòng `First stroke: marked` (`EditorViewModel.markFirstStrokeOnce`). Đóng hẳn app, mở lại, vẽ: có `Stroke: points=`, không lặp lại `First stroke: marked` |
| Kịch bản emulator có sẵn vẫn qua | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-011-tao-du-an.txt`) | Tệp có sẵn, không sửa. Trình chạy kịch bản không có lệnh kéo ngón, nên vẽ nét không thành kịch bản được |

**Đường tới lời gọi ghi mốc:** chỉ `onStroke`, sau khi nét đã vào ảnh. Nét bị bỏ không tới đó.

**Đối chứng sau code** (đã thử trên bản thử, mỗi phép đổi làm đỏ đúng test ghi cạnh; phiên làm lại hai phép đầu và ghi vào nhật ký): bỏ `takenAway ||` thì `touchTakenAway_dropsStroke`; bỏ `frame` khỏi khóa của `pointerInput` thì `frameChangesMidStroke_dropsStroke`; bỏ dòng `if (drawing) listener.onStrokeCancel()` trong `finally` thì cũng test đó; bỏ `packJobs[id]?.join()` thì `strokeThenTwoQuickFrames_keepsStroke` và `packingOneFrame_doesNotHoldAnother`; chờ mọi job trong `packJobs` thay vì đúng job của khung thì `packingOneFrame_doesNotHoldAnother`; bỏ phép gộp với `editedCells[id]` trong `keepStrokes` thì `layersEditedInTurn_allKept`; bỏ `canvasSize` khỏi khóa của `pointerInput` thì `areaChangesSize_strokeStillUnderFinger`; bỏ lời gọi `settled()` thì `smallTurn_straightensWhenFingersLeave`; bỏ `clipToBounds()` thì `zoomedCanvas_staysInWorkArea`. Đổi tạm bằng `perl -pi -e '<thay thế>' <tệp>`, xem `git diff --stat -- <tệp>`, chạy test, rồi `git checkout -- <tệp>` (file đã commit trước khi thử).

**Ngoại lệ viết test trước:** ảnh chuẩn `EditorScreen_drawing-strokes_light.png` (screenshot test qua khi chưa có ảnh chuẩn) và các bước trên máy thật.

### 4.1. Chạy thử

- **Đã chạy thử:** toàn bộ code chính của mục 3.1 và test của mục 4, ngày 2026-12-04, trên `origin/main` a0be238, trong một worktree riêng trên macOS; code thử không commit.
- **Lệnh:** `scripts/check.sh`; thêm `./gradlew :app:assembleStagingRelease` vì `:feature:editor` có thêm một module phụ thuộc.
- **Kết quả:** `scripts/check.sh`: `== Cổng chất lượng: QUA`, "Test JVM: 3416 test, 0 lỗi. Ảnh screenshot: 165" (nhánh chính: 3376 test, 164 ảnh). `assembleStagingRelease`: `BUILD SUCCESSFUL` (chạy trước lần sửa sau rà soát, lần sửa không đổi phụ thuộc nào).
  - Test viết trước: thay code chính bằng khung rỗng ở cuối mục 3.1 thì đúng 40 test mới đỏ, tất cả vì câu khẳng định, không test nào đỏ vì ngoại lệ khác; mọi test có sẵn vẫn qua.
  - Đọc điểm ảnh từ `decorView` khi ngón còn giữ: được. Khi canvas phóng 2 lần và xoay 90 độ bằng `graphicsLayer`: được, nét lệch 0,31 điểm ảnh canvas.
  - Hai ngón: tâm canvas dời (61,5; -0,5) px khi ngón dời (60; 0); 100 điểm ảnh canvas thành đúng 160 px màn ở hướng xuống. Phần 1,5 px là làm tròn nửa px của tâm ô canvas, nhân với độ phóng.
  - Bốn ảnh chuẩn của T-018: ghi lại cả bộ, `git status` không thấy ảnh nào đổi.
  - `MotionEvent` thật có điểm gộp: ba điểm đúng chỗ (200, 500, 800). Cùng thử bằng `moveWithHistory` thì điểm lịch sử lệch 197 điểm ảnh canvas: lỗi của công cụ test, không phải của code.
  - Nén một ô 1080 × 1920 có một nét: 8,3 KB, khoảng 50 ms, ở luồng nền. Vẽ một nét 3000 điểm lên ảnh 1080 × 1920: 4 ms. Số đo trên máy Mac, điện thoại chậm hơn.
  - Bộ nhớ: một ô có nét 8 MB ở 1080p, ngoài vùng nhớ Java từ Android 8. Dự án hiện có một layer; 10 layer là 80 MB, T-027 xét lại. Khung đã rời chỉ giữ PNG.
- **Chưa chạy:** máy thật (tốc độ, hai ngón thật, bút cảm ứng); môi trường Linux của phiên cloud.
- **Test có sẵn:** mục 3.5.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Đã xét: điểm 4 không chạm, mốc chỉ nằm trên máy và có trong spec; điểm 7 không chạm, plan không sửa module core hay cấu hình build chung, chỉ thêm một dòng phụ thuộc vào file build của chính feature; điểm 9 không chạm, không thêm hay đổi khóa DataStore.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Nhiều phần trong một module, đổi giao diện công khai `EditorRepository` và `EditorUiState.Ready` |
| B. Độ rõ của yêu cầu | 2 | Còn câu hỏi 1 ở mục 8 ảnh hưởng tới phạm vi (lưu ở ticket này hay T-020); AI còn tự quyết vài điều spec không ghi hay plan trước ghi khác (thu phóng, camera ảo, khung nhỏ) |
| C. Khả năng kiểm chứng tự động | 2 | Logic, cử chỉ và điểm ảnh có test; tốc độ, cử chỉ thật và bút phải thử trên máy thật |
| D. Ảnh hưởng chéo | 1 | Dùng `:core:data`, `:core:project` mà không sửa |
| E. Độ mới của kỹ thuật | 2 | Cử chỉ nhiều ngón tự viết và vẽ lên ảnh lần đầu có trong dự án; đã chạy thử |
| **Tổng** | 9 | **Mức: Cao** |

Mức Cao, cần duyệt chéo. D thành 2 nếu T-042 chạy cùng đợt (cùng sửa `EditorScreen.kt`); mức không đổi.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: Không có.
- Task khác có thể xung đột:
  - T-042 (màn Xuất) nối nút "Export" và có thể sửa callback của `EditorRoute`, `EditorScreen`. T-019 không sửa `AppNavHost.kt`, và ở `EditorScreen.kt` chỉ thêm một tham số cạnh `onComingSoon` cùng một tag. Chạy T-019 trước; task sau giữ cả hai tham số.
  - T-020 (tự lưu) đọc lại plan theo code thật, vì bản nháp của nó viết trên bản nháp cũ của T-019: dấu của ô tên `edited` (không phải `dirty`), `packEdited` không xóa dấu, không có `Mutex` mà mỗi khung một job nén trong `packJobs` (T-020 cần khóa khi ghi thì tự thêm, và không được giữ khóa đó lúc mở khung khác), `onStroke(frameId, stroke)`, cất nét ở `keepStrokes` (không có `NonCancellable`), kho nhận `ProjectStore`, `DeviceSettingsRepository`, `AppLogger`.
  - T-021 bọc `FrameContent.commit`; T-022 thay `EditorBrushDefaults`; T-027 thay `activeLayerId`, và phải: không giải mã ô của layer ẩn (10 layer là 80 MB), bắt `OutOfMemoryError` khi đọc khung thành `FrameFailed`, không cho vẽ vào layer ẩn (nét vào ảnh mà không thấy); T-029 vẽ thêm trong `FrameContent.draw`; T-037 quyết cách hiện camera.
- Đề xuất thứ tự chạy: sau T-018 (đã merge), trước mọi ticket khác của màn vẽ và trước T-042.

## 7. Điều kiện dừng riêng

- Phải ghi vào thư mục dự án để một tiêu chí đạt thì dừng: đó là T-020.
- Phải sửa một module `:core:*` để vẽ hay ghi mốc thì dừng.
- Một trong bốn ảnh chuẩn có sẵn của `feature/editor` lệch thì dừng, không ghi lại.

## 8. Câu hỏi cho người duyệt

**Cần người quyết:**

1. **Giữa T-019 và T-020, vẽ xong rời màn là mất tranh.** Dòng trên đầu màn vẫn ghi "saved", vì tự lưu là T-020. Đề xuất: chấp nhận trên bản staging, chạy T-020 ngay sau, và không phát bản production nào ở giữa. Hệ quả cho người thử staging, cần báo trước:
   - Rời màn vẽ là mất nét vừa vẽ.
   - App ra nền rồi bị hệ thống dừng thì cũng mất.
   - Màn Xuất (T-042, cùng đợt) đọc dự án đã lưu, nên video xuất ra không có nét vừa vẽ.

   Phương án khác: lưu luôn ở T-019, khi đó plan gộp việc của T-020 và quá lớn cho một lượt.

**Lựa chọn của AI, để biết, không cần trả lời:**

- Hình trong khung nhỏ của dòng thời gian làm ở ticket mới T-059 (`backlog`), sau T-020; dải khung nhỏ vẫn trắng tới lúc đó. Plan T-018 ghi T-019 làm, nhưng ticket T-019 không có việc này.
- Màn vẽ luôn hiện cả canvas, không qua camera ảo. Plan T-004 ghi màn vẽ dùng camera của khung, nhưng làm vậy thì ở dự án bật camera, nét không rơi dưới ngón, trái KB-2. Hôm nay không ai thấy khác, vì app chưa có công cụ bật camera; T-037 quyết cách hiện khung camera.
- Mực màu xanh `#2F6FE0`, đúng ô màu đang hiện ở cột phải; trên nền xanh thì mực trắng. Cỡ 8 là điểm ảnh của canvas, nên nét ở 1080p trông mảnh hơn ở 720p. T-022 thay cả hai.
- Thu phóng từ 0,5 tới 8 lần. Canvas lệch dưới 5 độ so với góc vuông thì tự thẳng khi nhấc ngón. Khung nhìn giữ khi đổi khung và xoay máy, về mặc định khi mở lại màn vẽ.
- Nét dở bị ngắt (ngón thứ hai, cuộc gọi, xoay máy) thì bỏ, không giữ nửa nét.
- Vẽ bằng bút mà lòng bàn tay chạm màn: nếu máy không tự lọc thì nét bị coi là hai ngón và bỏ. T-022 xử lý.
- Giữ một plan, không tách: 24 file, 41 test mới hay viết lại, một module (T-018 làm 51 file trong một lượt), và code chính đã có bản chạy được.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261204-01 ngày 2026-12-04, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261204-01: plan T-058, T-019, T-050, T-042 và danh sách RUN-20261204-01, bắt đầu phiên khi merge; xác nhận spec onboarding; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #69. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ.
Đường làm nhanh (ADR-0048): tiêu đề "Làm nhanh YYYY-MM-DD, phiên bản plan N", ghi trong lần đẩy cuối của PR, sau rà soát độc lập và trước CI; Kết quả ghi "merge bằng PR này", Kết quả CI ghi "CI của PR này", bỏ dòng Cần người xem sáng nay, ghi việc cần người kiểm. -->

### RUN-20261204-01, phiên bản plan 1

- **Kết quả:** đã merge (commit 5239219 trên nhánh chính, 2026-12-04 08:55 UTC).
- **Nhánh, PR:** `claude/T-019-loi-net-ve-canvas`, PR #74.
- **Đã làm:** 24 file của mục 3.2: gói `drawing` (`Stroke`, `StrokeRasterizer`, `FrameContent`, `CanvasViewport`, `CanvasGestures`), `EditorCanvas`, kho với bốn hàm mới thay `frameImage`, ViewModel giữ nét và ghi mốc nét vẽ đầu tiên, phụ thuộc `:core:data`, ảnh chuẩn `EditorScreen_drawing-strokes_light.png`. Phiên con làm bước 3 đến 5 trong worktree.
- **Test viết trước:** commit a9ee2f8: `FrameContentTest` 6, `CanvasViewportTest` 7, `EditorCanvasGestureTest` 10, `EditorViewModelTest` 10, `DefaultEditorRepositoryTest` 6 (5 mới, 1 viết lại), `EditorRouteTest` 1, `EditorScreenScreenshotTest` 1. Đúng 40 test đỏ trên khung rỗng, tất cả vì câu khẳng định (38 `AssertionError`, 2 `ComparisonFailure`), như mục 4.1 của plan; `drawingStrokes_light` qua ngay vì chưa có ảnh chuẩn (ngoại lệ của plan). Phiên chính chạy lại `:feature:editor:testDebugUnitTest` trên a9ee2f8 trong worktree riêng và thấy cùng kết quả (82 test, 40 đỏ), vì hai commit của phiên con cách nhau 3 phút. Test JVM mọi module trên khung rỗng: chỉ đỏ đúng 40 test đó. 0 test viết chặt thêm. Không file test nào đổi sau commit test. Đối chứng sau code, 6 trong 9 phép của plan đã chạy và đỏ đúng test: bỏ `takenAway ||` (`touchTakenAway_dropsStroke`, cả `recreate_keepsStrokeAndViewport_dropsUnfinished`); bỏ `frame` khỏi khóa `pointerInput` (`frameChangesMidStroke_dropsStroke`); bỏ `canvasSize` khỏi khóa (`areaChangesSize_strokeStillUnderFinger`); bỏ `packJobs[id]?.join()` (`strokeThenTwoQuickFrames_keepsStroke`, `packingOneFrame_doesNotHoldAnother`); bỏ `settled()` (`smallTurn_straightensWhenFingersLeave`); bỏ `clipToBounds()` (`zoomedCanvas_staysInWorkArea`). Ba phép chưa chạy: bỏ dòng hủy trong `finally`, chờ mọi job nén, bỏ phép gộp `editedCells`; rà soát độc lập đọc code và kết luận ba test tương ứng sẽ đỏ.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 7 ghi chú (mô tả PR #74 và báo cáo phiên). Không sửa gì sau rà soát.
- **Kết quả CI:** `scripts/check.sh` trên 0effb34: QUA, 3419 test JVM, 0 lỗi, 165 ảnh; `./gradlew :app:assembleStagingRelease` qua; `scripts/design-compare.sh editor`: `design/review/` không đổi. `pr-check` của 0effb34 xanh ở vòng đầu (lần chạy 47298127290). `main-guard` của commit merge: ghi ở báo cáo phiên.
- **Lệch so với plan:**
  - ADR-0032/L5: `CanvasViewport` có hằng `QUARTER_TURN`, `FULL_TURN` thay số 90 và 360; `StrokeRasterizer` có hằng `FULL_OPACITY` và `coerceIn(0, 100)` cho độ mờ. Rà soát: hành vi như code của plan.
  - Bước 4 (chi tiết test): `sampleProject` trong `Fakes.kt` có tham số `layerCount` và hàm `sampleLayerId(n)` để dựng dự án nhiều layer cho test của mục 4; nằm trong commit test, mặc định 1 layer.
  - Chi tiết plan để mở: thông điệp log `warn` của kho là `Cell image unreadable`, `Background image unreadable`, thẻ `Editor`.
  - Không có file ngoài mục 3.2. Test cũ viết lại đúng mục 3.5: `frameImage_projectSizeWithBackground` thành `loadFrame_cellsAtCanvasSizeWithBackground`; sáu test của `EditorViewModelTest` đổi trường đọc.
- **Việc còn lại:** không có. Tới khi có T-020, rời màn vẽ là mất nét (câu hỏi 1 mục 8).
- **Cần người xem:** ảnh chuẩn mới `EditorScreen_drawing-strokes_light.png`; các dòng kiểm tay của mục 4 (hai ngón thật, vẽ nhanh và nét dài, bút cảm ứng, log `First stroke: marked` trên staging); 7 ghi chú của rà soát, nhất là: vùng canvas rộng 0 px thì `EditorCanvas.add` chia cho 0; hai ngón đang kéo đứng lại khi khung vừa đọc xong; layer trên cùng ẩn vẫn nhận nét; `editedCells` giữ PNG của mọi khung đã vẽ suốt phiên mở màn.
