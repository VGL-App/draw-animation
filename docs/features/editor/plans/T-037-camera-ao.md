---
ticket: T-037
title: Camera ảo
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 7                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 15.7M        # trung vị cỡ M của scripts/token-usage.py estimate (31 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at: 2026-12-24
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-037: CAMERA ẢO

## 1. Tóm tắt

Chọn công cụ camera thì ngón tay lia, phóng, xoay cảnh của khung đang mở; chạm lại công cụ thì bảng "Camera" mở. Mỗi lần nhấc tay là một điểm đặt của khung, hoàn tác được; phát thử vẽ theo camera như file xuất. Phần vẽ, nội suy và lưu điểm đặt đã có ở `:core:project` từ T-004, nên plan chỉ sửa `:feature:editor`: không chạm module core, không đổi lược đồ, không thêm quyền hay thư viện. Code đủ đã chạy thử trên JVM (mục 4.1).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-15, tiêu chí 1 | Chọn công cụ camera ảo thì lia, phóng, xoay được cả cảnh ở từng khung, không đổi nét vẽ trên các layer | Một ngón lia, hai ngón lia, phóng, xoay cảnh; khung nhìn của canvas đứng yên. Điểm đặt ghi vào `Frame.cameraKey`, tệp ô không đổi |
| KB-15, tiêu chí 2 | Khi phát thì cảnh chuyển động theo camera ảo đã đặt | Khung phát vẽ qua `cameraAt(project, khung)`: khung không có điểm đặt nội suy giữa hai điểm gần nhất, như file xuất |
| KB-15, tiêu chí 3 | Tắt camera ảo hay xóa điểm đặt thì cảnh về vị trí gốc | Tắt "Camera on": mọi khung ở gốc, điểm đặt vẫn giữ. Hoàn tác điểm đặt cuối cùng thì về gốc |
| KB-15, tiêu chí 4 | Chạm công cụ lần nữa thì bảng "Camera" mở với khung đang đặt, "Zoom" 120%, "Rotate" 0°, "Camera on", "Reset camera"; bấm "Reset camera" thì cảnh của khung đó về vị trí gốc | "Reset camera" ghi điểm gốc cho khung đó, không xóa điểm đặt (ticket, lời anh Nhật 2026-11-22). 120% là giá trị mẫu của thiết kế; khung chưa có điểm nào hiện 100% |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_camera_light.png`, `EditorScreen_camera_dark.png` (số liệu ở `design/context/` cùng tên).

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0029, ADR-0031 (test có sẵn).

## 3. Giải pháp

### 3.1. Cách làm

**Cách lấy code từ nhánh thử.** Code và test đủ của plan nằm ở nhánh `trial/T-037-camera-ao` trên GitHub, tách từ `origin/main` ở `c096ac1`, ba commit: test và khung rỗng (`c38af45`), code (`3c55412`), ảnh (`391d130`), đã gồm phần sửa theo hai lần rà soát. Mục mô tả bên dưới là nghĩa của code đó; lệch nhau thì dừng và báo.

1. `git fetch origin +refs/heads/trial/T-037-camera-ao:refs/remotes/origin/trial/T-037-camera-ao`, rồi `git rev-parse origin/trial/T-037-camera-ao` phải là `391d130b4e01e417ded4c484d76592d780cc18e9`. Khác thì dừng và báo, không chép. Không đọc `FETCH_HEAD`.
2. **Commit test:** với mỗi tệp của `git diff --name-only c096ac1 origin/trial/T-037-camera-ao -- feature/editor/src/test/kotlin`, áp `git diff c096ac1 origin/trial/T-037-camera-ao -- <tệp> | git apply --3way`; main và chuỗi thì với mỗi tệp của `git diff --name-only c096ac1 c38af45 -- feature/editor/src/main`, áp `git diff c096ac1 c38af45 -- <tệp> | git apply --3way`. Chạy test, thấy đỏ như mục 4.1, rồi commit.
3. **Commit code:** với mỗi tệp của `git diff --name-only c38af45 origin/trial/T-037-camera-ao -- feature/editor/src/main`: `git diff c38af45 origin/trial/T-037-camera-ao -- <tệp> | git apply --3way`. Xung đột thì giữ phần đã có trên nhánh chính và phần của nhánh thử, không giữ thân rỗng của khung.
4. Không chép ảnh chuẩn và ảnh `_compare.png`: phiên tự ghi theo mục 4.

**Đã có sẵn, chỉ dùng:** `CameraKey` (`panX`, `panY` là phần của bề rộng, cao khung; `zoom`; `rotationDegrees`), `Frame.cameraKey`, `Project.camera: CameraSettings(enabled = false)`, `cameraAt`, `cameraMatrix`, `CAMERA_ORIGIN`, `FrameComposer.compose(..., camera)`. File xuất và ảnh thu nhỏ đã đi qua `StoreFrameRenderer`, vốn đã vẽ theo camera. `EditorRepository.saveFrames` đã ghi điểm đặt cùng danh sách khung; nhân bản, dán khung đã giữ điểm đặt (`copyOf`).

**Phép tính.** `drawing/CameraEdit.kt`, hàm thuần:

- `CameraLimits`: phóng 50 tới 300%, xoay -180 tới 180 độ. Khoảng 50 tới 300% suy từ chỗ nút trượt của thiết kế (120% ở khoảng 27% thanh, câu hỏi 2). `CameraKey.limited(width, height)` còn giữ độ lia trong nửa cảnh đã phóng, tính theo hai cạnh của cảnh đã xoay: ở mọi góc xoay, tâm khung luôn nằm trên cảnh và góc nào của cảnh cũng kéo vào giữa được.
- `CameraKey.movedBy(centroid, pan, zoomBy, turnBy, width, height)`: điểm của cảnh nằm dưới giữa hai ngón thì vẫn ở dưới hai ngón, đúng thứ tự phép biến đổi của `cameraMatrix`. Phóng và xoay bị chặn trước, rồi mới tính độ lia.
- `cameraWhenOn(project, khung)`: camera của khung như khi công tắc bật, là chỗ một lần sửa bắt đầu. `withCameraKey` đặt điểm cho một khung.

**Trạng thái** (`EditorUiState.Ready`): `cameraEdit: CameraKey?` là camera đang được kéo, chưa là một bước. `cameraKey` là số trên bảng (cả khi camera tắt). `shownCamera` là nơi duy nhất quyết định canvas vẽ qua camera nào: camera của khung khi đang chọn công cụ camera; gốc với mọi công cụ khác, khi hút màu và khi phát, vì nét vẽ và màu hút phải đúng chỗ ngón tay.

**ViewModel** (`EditorViewModel.kt`):

- `onToolAgain(CAMERA)` mở `EditorSheet.CAMERA` (mới).
- `onCameraEdit(frameId, key)`: hiện ngay, đưa vào giới hạn. Bỏ qua khi khung không còn là khung đang mở, công cụ khác, đang hút màu hay đang phát.
- `onCameraEditEnd()`: đặt điểm cho khung, thành đúng một bước hoàn tác (`FramesStep`, nhãn `camera`), và bật "Camera on" nếu đang tắt (câu hỏi 1). Chờ hoàn tác, làm lại, nhân bản, dán còn chạy dở bằng `afterHistory`; khung mất trong lúc chờ thì bỏ. Không đi qua `applyFrames`, để khung đang mở, onion skin và lựa chọn trên dòng thời gian không bị dựng lại sau mỗi lần nhấc tay.
- Lần kéo tự bật công tắc thì bước hoàn tác nhớ điều đó (`FramesStep.turnedCameraOn`): hoàn tác tắt công tắc lại, làm lại thì bật, để phát thử và file xuất đúng như trước lần kéo (KB-11). Công tắc bấm tay vẫn không vào lịch sử; bấm tắt rồi bật giữa chừng mà hoàn tác lần kéo đó thì công tắc vẫn tắt, như trước lần kéo.
- `onCameraEditCancel()`: hệ thống lấy mất chạm thì camera như cũ. Đổi khung, đổi công cụ, phát hay hút màu giữa lúc kéo thì phần kéo dở mất. Riêng bảng "Camera" đóng khi ngón tay còn trên thanh trượt thì giữ giá trị đang hiện, vì thanh trượt khi đó không báo nhấc tay.
- `onCameraReset()`: ghi điểm gốc cho khung, một bước hoàn tác, kể cả khi chưa khung nào có điểm: đó là cách đặt chỗ bắt đầu của chuyển động (câu hỏi 8). Chỉ không làm gì khi khung đã có điểm gốc. Không bật công tắc.
- `onCameraToggle(on)`: đổi ngay, không vào lịch sử, như onion skin và tốc độ khung (câu hỏi 3).
- Lưu: điểm đặt đi cùng `framesStale` có sẵn; công tắc có `cameraStale` và `saveCameraOf`, ghi sau tốc độ khung và lớp vẽ theo, tính vào `updateSaveStatus()`. Ghi được thì ảnh thu nhỏ vẽ lại.
- Khôi phục sau khi hệ thống dừng app: công cụ và bảng mở lại như các bảng khác; điểm đặt đọc từ dự án.

**Việc nền có thể đổi khung lúc sửa camera** (L-032): `historyJob` (hoàn tác, làm lại, nhân bản, dán) thì chờ, có test; `packJobs`, tự lưu và nhập lớp vẽ theo chỉ đọc hay ghi phần khác, không cần chờ.

**Kho.** `EditorRepository.saveCamera(id, CameraSettings)` ghi đúng trường `camera` dưới `projectJsonLock`, như `saveFrameRate`. `StorePlaybackFrames` đổi `CAMERA_ORIGIN` thành `cameraAt(project, frameIndex)`. Mỗi khung phát chỉ thêm một phép nhân ma trận lúc vẽ, không thêm lần đọc hay giải mã nào; phần này chạy ngoài luồng chính nên không chạm nguyên nhân nghi ngờ của FB-20261223-01 (âm thanh lúc vòng lại).

**Canvas** (`EditorCanvas.kt`): trong `CanvasGestureListener` có sẵn, khi công cụ là camera, không hút màu và không đang phát (đang phát thì hai ngón vẫn đổi khung nhìn như mọi công cụ, plan T-035):

- Một ngón, sau khi đi quá 8 dp (`TapSlop`), lia cảnh. Hai ngón gọi `movedBy` thay cho `viewport.transformedBy`, sau khi quá 8 dp, 4% phóng hay 3° xoay, nên khung nhìn đứng yên. Chạm một hay hai ngón không tạo điểm đặt. Khi hai ngón vượt ngưỡng, phần đã chụm tính quanh điểm giữa hai ngón lúc chạm xuống (`centroid + pan - pinchPan`), không quanh `centroid` của sự kiện đầu, vì ở sự kiện đó chỉ có ngón thứ nhất được tính. Vị trí ngón đổi qua khung nhìn hiện tại, nên vẫn đúng khi canvas đang được phóng hay xoay từ trước.
- Ngón thứ hai chạm xuống: phần đã lia được dùng tiếp. Nhấc hết tay mới gọi `onCameraEnd` một lần.
- `CanvasGestureListener.onTransformEnd` nhận thêm `takenAway`: hệ thống lấy mất chạm khi đang dùng hai ngón thì gọi `onCameraCancel`, như với một ngón. Khung nhìn bỏ qua tham số này, giữ hành vi cũ.
- `FrameContent.draw` thêm tham số `camera` (mặc định gốc) cho ảnh nền, `underlay` và các layer. Onion skin và lớp vẽ theo của T-036 đi cùng cảnh (câu hỏi 4).

**Bảng** (`EditorSheets.kt`): `CameraSheetBody` dùng lại `SheetFrame`, `SwitchRow` và `EditorSlider`. `EditorSlider` thêm `onFinished` (mặc định rỗng), gọi khi chạm, nhấc tay, hủy kéo (chủ ý: trên thanh trượt thì giữ giá trị đang hiện, khác với canvas) và khi trình đọc màn hình đặt giá trị; các bảng khác không đổi. Một lần kéo thanh trượt tính từ camera lúc bắt đầu kéo, nên thu nhỏ rồi phóng lại trong một lần kéo không mất độ lia. "Reset camera" là nút chữ cao 48 dp, màu `onSurface`, lề đầu 20 dp.

Chuỗi mới, cùng tên ở `values` và `values-vi`:

| Tên | Tiếng Anh | Tiếng Việt |
| --- | --- | --- |
| `editor_camera_hint` | Frame %1$d · Drag on the canvas to pan. Pinch to zoom. | Khung %1$d · Kéo trên tranh để lia. Chụm để thu phóng. |
| `editor_camera_zoom` | Zoom | Thu phóng |
| `editor_camera_rotate` | Rotate | Xoay |
| `editor_camera_on` | Camera on | Bật camera |
| `editor_camera_on_hint` | The scene moves as the camera moves between frames. | Cảnh di chuyển theo camera giữa các khung. |
| `editor_camera_reset` | Reset camera | Đặt lại camera |
| `editor_degrees` | %1$d° | không dịch (`translatable="false"`, chỉ ở `values`) |

Nghĩa của số: "Zoom" lớn hơn 100% là cảnh to hơn; "Rotate" dương là cảnh quay theo chiều kim đồng hồ. Tiêu đề bảng dùng lại `editor_tool_camera` ("Camera").

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CameraEdit.kt` | Giới hạn và phép tính của camera |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | `draw` thêm `camera` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/CanvasGestures.kt` | `onTransformEnd(takenAway)` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FramesStep.kt` | `turnedCameraOn` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `saveCamera`, KDoc của `openPlayback` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | `saveCamera`; khung phát vẽ theo camera |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `cameraEdit`, `cameraKey`, `shownCamera` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `EditorSheet.CAMERA` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Các hàm ở mục 3.1, lưu công tắc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Cử chỉ của công cụ camera, vẽ qua `shownCamera` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Nối ba hàm của camera vào canvas |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Bảng "Camera", `onFinished` của `EditorSlider` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối ViewModel, thẻ test |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 7 chuỗi mới |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | 6 chuỗi tiếng Việt |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/CameraEditTest.kt` | Test phép tính |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContentTest.kt` | Một test mới |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCameraTest.kt` | Test ViewModel |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCameraSheetTest.kt` | Test bảng, cử chỉ, điểm ảnh |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `saveCamera` của `FakeEditorRepository` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Hai test mới |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorToolsTest.kt` | Mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorShapeTextTest.kt` | Mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Ba screenshot test |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_camera_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_camera_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_camera_small.png` | Ảnh chuẩn mới, khung thấp |
| Tạo | `docs/features/editor/design/review/EditorScreen_camera_light_compare.png` | Do `scripts/design-compare.sh editor` sinh |
| Tạo | `docs/features/editor/design/review/EditorScreen_camera_dark_compare.png` | Do `scripts/design-compare.sh editor` sinh |
| Sửa | `docs/features/editor/design/review/summary.md` | Hai dòng `camera` do script ghi |

Nơi khác nhắc tới `docs/features/editor/design/review/summary.md` (`.github/workflows/device-session.yml`, `scripts/design-compare/DesignCompare.java`, `scripts/device-session.sh`, `scripts/tests/run.sh`) không bị ảnh hưởng: chúng dùng tên chung `summary.md`, không đọc hai dòng `camera`.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: không thêm; nằm trong cờ `EDITOR` đã có (spec, câu hỏi 19).
- Quảng cáo: Không chạm.
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. Không thêm: `CAMERA` (camera ảo chỉ là phép biến đổi lúc vẽ, không dùng máy ảnh của điện thoại).
- **Thư viện và SDK:** Không thêm.

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm lại công cụ camera báo "Coming soon" | `onToolAgain(CAMERA)` mở `EditorSheet.CAMERA` | `EditorToolsTest.toolAgain_opensBrushSheet_otherToolsComingSoon` | Đổi tên thành `toolAgain_opensTheSheetOfTheTool`. Hai câu cuối mới: `sheet == EditorSheet.CAMERA`, `effects` rỗng; các câu khác giữ |
| Như trên | Như trên | `EditorShapeTextTest.toolAgain_shape_opensShapeSheet_cameraStillComingSoon` | Đổi tên thành `toolAgain_shape_opensShapeSheet_cameraOpensItsOwn`. Câu cuối mới: chọn camera thì `sheet` là null (đối chứng), chạm lại thì là `CAMERA`, `effects` rỗng |
| Như trên, qua cả màn hình | Như trên | `EditorRouteTest.toolAgain_notBuiltTool_showsComingSoon` | Đổi tên thành `toolAgain_camera_opensItsSheet`. Câu mới: chọn lần đầu không mở bảng, chạm lại thì có nút "Reset camera"; đặt "Zoom" 120 thì hiện "120%" và công tắc bật; bấm "Reset camera" thì hiện "100%" |
| Phát thử vẽ mọi khung ở gốc | Khung phát vẽ qua `cameraAt` | `DefaultEditorRepositoryTest.openPlayback_*` | Giữ: các dự án của test không bật camera nên vẫn ở gốc |
| Canvas luôn hiện cả khung, không qua camera | Chỉ công cụ camera hiện qua camera | `FrameContentTest`, `EditorCanvasGestureTest` | Giữ: không test nào ở đó dùng công cụ camera; tham số `camera` mặc định là gốc |
| Đang phát, công cụ camera: hai ngón đổi khung nhìn | Giữ nguyên | Chưa có test nào cho công cụ camera | Test mới `EditorCameraSheetTest.playing_twoFingersMoveTheView_notTheScene` |
| `FramesStep` chỉ trả lại danh sách khung | Bước camera đã tự bật công tắc thì trả lại cả công tắc | `FramesStepTest` | Giữ: tham số mới mặc định `false` |
| Thanh trượt của các bảng | Thêm `onFinished` mặc định rỗng | `EditorSheetsTest` và test của các bảng khác | Giữ |

Sau plan này không công cụ nào còn báo "Coming soon"; dòng "Replay tour" của menu và lần thêm layer quá giới hạn vẫn báo như cũ.

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-15, tiêu chí 1: lia, phóng, xoay | Unit test | `CameraEditTest.movedBy_oneFinger_onlyPans`; `movedBy_twoFingers_scenePointStaysUnderThem`: từ camera đã lia, phóng 1.3, xoay 20°, điểm của cảnh dưới (300, 700) tới đúng (340, 760), đo bằng `cameraMatrix`; `limits_zoomTurnAndPan`; `limits_turned_sceneStaysOnTheFrame_cornersReached`: 300% ở 0°, 45°, 90°, -120°, 180°, bốn góc của cảnh kéo được vào giữa khung và không đi quá |
| KB-15, tiêu chí 1: cử chỉ trên canvas | Compose UI test | `EditorCameraSheetTest.oneFinger_pansTheScene_notTheView`: ô đỏ của cảnh theo ngón tay, canvas đứng yên, không nét nào được vẽ; `twoFingers_zoomAndTurn_goOnFromThePan`: lia rồi chụm trong một lần chạm, 200% và 90°, báo kết thúc một lần; `twoFingers_noPanBefore_middleStays`: chụm ngay, không lia trước, điểm giữa đứng yên; `playing_twoFingersMoveTheView_notTheScene`; `tap_setsNothing`, `twoFingerTap_setsNothing`; `viewZoomedBefore_andSheetOpen_sceneStillUnderTheFinger`: thu khung nhìn bằng cọ trước, bảng đang mở, cảnh vẫn theo đúng ngón tay |
| KB-15, tiêu chí 1: không đổi nét | Unit test | `EditorCameraTest.edit_changesNoStroke`: ảnh của layer giống hệt trước và sau |
| KB-15, tiêu chí 2: phát theo camera | Unit test | `DefaultEditorRepositoryTest.openPlayback_throughTheCamera_offAtTheOrigin`: khung 1 ở 0, khung 3 lia 0,4; khung 2 nằm đúng giữa (0, 108, 216 điểm ảnh); tắt camera thì cả ba ở 0. `EditorCameraTest.playback_getsTheKeys` |
| KB-15, tiêu chí 2: file xuất theo camera | Test có sẵn của `:core:project` | `StoreFrameRendererTest`, `CameraTimelineTest` |
| KB-15, tiêu chí 3: tắt, hoàn tác | Unit test | `EditorCameraTest.switchOff_sceneAtOrigin_keysKept_editTurnsItOn`; `edit_shownAtOnce_oneStepAtTheEnd_undoRedo`; `undoOfTheEditThatTurnedItOn_turnsItOffAgain_saved` |
| KB-15, tiêu chí 4: bảng | Compose UI test | `EditorCameraSheetTest.sheet_showsTheFrameAndItsCamera_controlsReport` (chữ "Frame 12 · ...", 120%, 0°); `sheet_atTheDesignsPlace` (bảng cao 402 dp, vị trí hai thanh trượt và nút, sai số 2 dp); `slider_dragged_endsOnce`, `zoomSlider_downAndUpInOneDrag_keepsThePan`; `EditorRouteTest.toolAgain_camera_opensItsSheet` |
| KB-15, tiêu chí 4: "Reset camera" | Unit test | `EditorCameraTest.reset_originKeyOnThisFrameOnly_undoable`; `reset_firstKeyOfTheProject_moveStartsThere_twiceIsOnce`: khung 1 ở gốc, khung 3 phóng 200% thì khung 2 là 150% |
| Nét vẽ và màu hút đúng chỗ ngón tay | Unit test, Compose UI test | `EditorCameraTest.otherToolEyedropperPlayback_showNoCamera_editsDropped`; `EditorCameraSheetTest.canvas_throughTheCamera_onlyWithItsTool` (điểm ảnh) |
| Khung mới sửa bắt đầu từ camera đang thấy | Unit test | `CameraEditTest.keyOfFrame_startsFromTheCameraThere_alsoWhenOff` |
| Đổi khung, hủy chạm, đóng bảng giữa lúc kéo | Unit test | `EditorCameraTest.frameChangedDuringEdit_dropsIt_cancelToo`, `sheetClosedDuringEdit_keepsIt`; `EditorCameraSheetTest.touchTakenAway_cancels` (một ngón và hai ngón) |
| Onion skin, lớp vẽ theo và layer đi cùng camera, nền màu đứng yên | Unit test | `FrameContentTest.draw_camera_movesLayersAndUnderlay` |
| Sửa camera khi nhân bản còn chạy | Unit test | `EditorCameraTest.editDuringDuplicate_waits_keyOnItsFrame`: giữ lần đọc ô chưa xong (`holdReadCells`), nhấc tay, thả; điểm nằm trên đúng khung cũ, bản sao không có. Đột biến: bỏ `afterHistory` thì test đỏ |
| Lưu, lưu lỗi thì thử lại | Unit test | `EditorCameraTest.keysAndSwitch_savedByTheRound_failureTriedAgain`; `DefaultEditorRepositoryTest.saveCamera_writesOnlySwitch_failuresMapped` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `EditorScreen_camera_small.png` |
| Đúng thiết kế | Screenshot test cùng tên với từng ảnh thiết kế, `scripts/design-compare.sh editor` | `EditorScreen_camera_light.png`, `EditorScreen_camera_dark.png`. Ảnh thiết kế của ticket khác (T-018, T-019, T-022, T-023, T-024, T-025, T-026, T-027, T-028, T-029, T-030, T-031, T-032, T-033, T-034, T-035, T-036, T-038, T-039, T-041, T-060, T-062): `EditorScreen_drawing_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_brush-locked_dark`, `EditorScreen_reference_light`, `EditorScreen_reference_dark`, `EditorScreen_color-picker_light`, `EditorScreen_color-picker_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_frame-rate_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layers_light`, `EditorScreen_layers_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_more-menu_light`, `EditorScreen_more-menu_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_playing_light`, `EditorScreen_playing_dark`, `EditorScreen_ruler_light`, `EditorScreen_ruler_dark`, `EditorScreen_sound_light`, `EditorScreen_sound_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_symmetry_light`, `EditorScreen_symmetry_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tour_light`, `EditorScreen_tour_dark` |
| Cử chỉ hai ngón và độ mượt | Kiểm tra thủ công (máy thật: cử chỉ nhiều ngón) | Bản staging, dự án vài khung có nét: chọn camera, lia một ngón, chụm phóng và xoay; cảnh theo tay, không giật. Đặt khung 1 và khung 10 khác nhau rồi phát: cảnh chuyển động đều giữa hai khung. Vẽ bằng cọ sau đó: nét đúng dưới ngón tay |
| File xuất theo camera | Kiểm tra thủ công (máy thật: khác, mở file xuất bằng app khác) | Xuất dự án trên: file có cùng chuyển động như phát thử |
| So ảnh với thiết kế | Kiểm tra thủ công (người: xem ảnh chuẩn) | Xem hai ảnh `_compare.png` |

**Kịch bản emulator: không thêm.** Đường từ công cụ tới bảng, thanh trượt và "Reset camera" đã có test JVM trên ViewModel thật; phần còn lại là cử chỉ hai ngón mà `device-scenario.py` không làm được. Tổng `timeout:` của các tệp có sẵn (1720 giây) cũng đã vượt ngân sách 1600.

Ghi ảnh chuẩn: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --tests '*EditorScreenScreenshotTest.camera*' --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có ba ảnh của mục 3.2.

Test có phát thử phải dừng phát trước khi khẳng định: câu khẳng định đỏ trong lúc phát làm `runTest` chạy mãi (đã gặp khi chạy thử trên khung rỗng).

**Ngoại lệ viết test trước:** chuỗi hiển thị.

### 4.1. Chạy thử

Không bắt buộc (E dưới 2), vẫn chạy thử để đo trước:

- **Đã chạy thử:** 2026-12-23, code và test đủ theo mục 3.1, 3.2, 4 trên `origin/main` c096ac1, trong phiên cloud (Linux). Sửa thêm trên máy dev ngày 2026-12-24 (rà soát lần hai). Code ở nhánh `trial/T-037-camera-ao`, `391d130b4e01e417ded4c484d76592d780cc18e9`.
- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests '*EditorCamera*' --tests '*CameraEditTest' --tests '*FrameContentTest' --tests '*EditorRouteTest' --tests '*EditorShapeTextTest' --tests '*EditorToolsTest' --tests '*DefaultEditorRepositoryTest' --max-workers=2`.
- **Đỏ trên khung rỗng**, trước khi sửa theo rà soát: 26 đỏ trên 155 test của các lớp đó (chưa có `FrameContentTest`), đều là test mới hay test viết lại ở mục 3.5. Chỉ `tap_setsNothing` qua sẵn, vì nó kiểm "không có gì xảy ra". Các test thêm sau rà soát (`limits_turned_...`, `reset_firstKeyOfTheProject_...`, `twoFingerTap_setsNothing`, `touchTakenAway_cancels`, `viewZoomedBefore_...`, `zoomSlider_...`, `draw_camera_...`) chưa chạy trên khung rỗng: phiên làm task chạy ở bước 3; `twoFingerTap_setsNothing` cũng sẽ qua sẵn.
- **Qua với code đã sửa:** mọi test của các lớp trên qua.
- **Đột biến**, năm hành vi, mỗi cái làm đỏ đúng một test: bỏ ngưỡng của hai ngón (`twoFingerTap_setsNothing`), ghi khi hệ thống lấy chạm (`touchTakenAway_cancels`), chặn độ lia không theo góc xoay (`limits_turned_...`), bỏ `afterHistory` (`editDuringDuplicate_...`), đóng bảng không ghi (`sheetClosedDuringEdit_keepsIt`).
- **Sau rà soát lần hai:** ba test mới (`twoFingers_noPanBefore_middleStays`, `playing_twoFingersMoveTheView_notTheScene`, `undoOfTheEditThatTurnedItOn_...`) đỏ trên code trước khi sửa, đúng câu khẳng định của từng lỗi, và qua sau khi sửa. **Đỏ trên khung rỗng của nhánh thử** (`c38af45`, cùng lệnh trên): 173 test, 32 đỏ: `EditorCameraTest` 12, `EditorCameraSheetTest` 10, `CameraEditTest` 5, `DefaultEditorRepositoryTest` 2, `EditorRouteTest`, `EditorShapeTextTest`, `EditorToolsTest` mỗi lớp 1. Bốn test mới qua sẵn: `tap_setsNothing`, `twoFingerTap_setsNothing`, `playing_twoFingersMoveTheView_notTheScene` (khung rỗng chưa có cử chỉ camera) và `draw_camera_movesLayersAndUnderlay` (`FrameContent.draw` của khung đã đủ).
- **Ảnh chuẩn:** ghi ba ảnh `camera`. Đã mở cả ba ảnh: bảng khớp thiết kế, ở khung thấp mọi điều khiển hiện trọn.
- **`scripts/design-compare.sh editor`:** `EditorScreen_camera_light` lệch 3,9%, `EditorScreen_camera_dark` 6,8%. Lệch chủ yếu vì không có dải quảng cáo và vì canvas hiện cảnh ở 120%, còn thiết kế vẽ cảnh ở 100%.
- **`scripts/check.sh`:** qua trên code đã sửa ("Test JVM: 4652 test, 0 lỗi. Ảnh screenshot: 253", "Cổng chất lượng: QUA", mã thoát 0), khoảng 14 phút trong phiên cloud. Chạy lại trên máy dev, macOS: qua trên bản cuối `391d130` ("Test JVM: 4655 test, 0 lỗi. Ảnh screenshot: 253", "Cổng chất lượng: QUA").
- **Chưa chứng minh được:** cảm giác và độ mượt khi dùng hai ngón trên máy thật.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Đã xét điểm 3 (không thêm quyền), 7 (không sửa `:core:*`), 9 (`cameraKey` và `camera` đã có trong định dạng v1).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Nhiều phần của một module; đổi `EditorRepository`, `EditorSheetActions`, `EditorUiState.Ready` |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế đã chốt; còn vài chi tiết AI đề xuất (mục 8) |
| C. Khả năng kiểm chứng tự động | 1 | Phép tính, cử chỉ, điểm ảnh, lưu có test JVM; cảm giác hai ngón cần máy thật |
| D. Ảnh hưởng chéo | 2 | T-038 sửa cùng các file |
| E. Độ mới của kỹ thuật | 1 | Dùng lại cử chỉ canvas và phần vẽ camera đã có từ T-004. Ticket ghi sơ bộ là kỹ thuật mới, nhưng phần mới đó đã làm ở T-004 |
| **Tổng** | 7 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có ngoài `:feature:editor`. `EditorSlider` dùng cho mọi bảng của màn vẽ, tham số mới có giá trị mặc định.
- Task khác trong sprint có thể xung đột: T-038 (hướng dẫn) sửa `EditorViewModel.kt`, `EditorScreen.kt`, `EditorSheets.kt` và menu "thêm".
- Đề xuất thứ tự chạy: T-037 trước T-038.

## 7. Điều kiện dừng riêng

- Phải sửa `:core:project` mới làm được: dừng, vì plan này được chấm với giả định không chạm module core.
- Ảnh chuẩn nào ngoài ba ảnh `camera` đổi: dừng.

## 8. Câu hỏi cho người duyệt

1. **"Camera on" đang tắt mà người dùng kéo cảnh thì sao?** Dự án mới mặc định tắt.
   - Đề xuất của AI: tự bật khi nhấc tay, để thứ vừa đặt có tác dụng. Hoàn tác thì bỏ điểm đặt và tắt lại công tắc, nên mọi thứ như trước lần kéo.
   - Hệ quả: khung đã có điểm (ví dụ 200%) mà công tắc đang tắt thì canvas hiện 100%; vừa kéo là cảnh nhảy lên 200% rồi mới theo tay, và điểm của các khung khác cũng có hiệu lực lại. Cách kia là khóa cử chỉ và thanh trượt khi tắt, nhưng khi đó dự án mới chọn camera xong kéo không thấy gì.
2. **Khoảng của thanh trượt chưa có trong spec.**
   - Đề xuất của AI: "Zoom" 50 tới 300%, "Rotate" -180° tới 180°. Hai ngón cũng theo khoảng này: xoay tới 180° thì dừng, không vòng sang -180°, vì nội suy đi thẳng theo số độ và sẽ quay ngược cả vòng.
3. **Công tắc "Camera on" có vào hoàn tác không?** KB-11 không liệt kê.
   - Đề xuất của AI: không, như onion skin và tốc độ khung. Điểm đặt và "Reset camera" thì có.
4. **Onion skin và lớp vẽ theo có đi cùng camera không?** Plan T-036 để lại câu này cho T-037.
   - Đề xuất của AI: có, khi đang chọn công cụ camera; cả hai vẽ qua camera của khung đang mở nên vẫn khớp nét. File xuất và phát thử không có hai lớp này. Thước và trục đối xứng thì đứng yên, vì chúng là của khung nhìn.
5. **Đổi sang cọ thì canvas về không camera.**
   - Đề xuất của AI: đúng như vậy, để nét vẽ nằm đúng dưới ngón tay (theo lý do ở plan T-019, vốn để T-037 quyết). Người dùng xem chuyển động bằng phát thử.
6. **Muốn phóng khung nhìn khi đang chọn công cụ camera thì sao?** Hai ngón đã dùng cho cảnh.
   - Đề xuất của AI: đổi sang công cụ khác để phóng khung nhìn; khung nhìn đó giữ nguyên khi quay lại camera. Đang phát thử thì hai ngón vẫn phóng khung nhìn.
7. **Phiên tự chạy lấy code từ đâu?** Đã có: nhánh `trial/T-037-camera-ao` (mục 3.1).
   - Đề xuất của AI: chép từ nhánh đó như T-036.

8. **Chỉ đặt một điểm ở khung N thì cảnh nhảy tại N.** Luật của T-004: mọi khung trước điểm đầu tiên ở gốc. Muốn cảnh chuyển động dần từ khung 1 thì phải đặt một điểm ở khung 1; bấm "Reset camera" ở đó là đủ.
   - Đề xuất của AI: giữ luật này và không tự ghi điểm ở khung 1, vì đôi khi người dùng muốn cắt cảnh. Nếu dev thử thấy khó hiểu thì thêm lời nhắc ở ticket sau.

**Rà soát độc lập (2026-12-23, plan `e6abb17`, code thử trước khi sửa):** 1 chặn (mục 4.1 chưa có kết quả, nay đã điền), 7 nên sửa, 6 ghi chú; tìm ra bằng đọc code. Đã sửa cả bảy trong plan và code thử, kèm test: chạm hai ngón tạo điểm đặt; giới hạn độ lia sai khi cảnh xoay; hệ thống lấy chạm hai ngón mà vẫn ghi; "Reset camera" khi chưa có điểm nào; hệ quả của câu hỏi 1; hai lời hứa chưa có test; chữ "canvas" trong bản tiếng Việt. Đã sửa bốn ghi chú (độ lia khi kéo thanh trượt, thước và trục đối xứng, câu về "Coming soon", test của `FrameContent.draw`) và chuyển log camera sang mức `debug`. Còn lại, chấp nhận: đóng bảng bằng Back khi một ngón đang lia trên canvas thì thành hai bước hoàn tác. 

**Rà soát lần hai (2026-12-24, code `72f6b68`):** 0 chặn, 4 nên sửa, 3 ghi chú. Đã sửa trong code thử, kèm test: chụm phóng quanh ngón thứ nhất; hai ngón không đổi khung nhìn khi đang phát; hoàn tác không trả lại công tắc. Đã cập nhật chỗ lấy code và ba ghi chú trong plan. Một agent khác đã đọc lại phần sửa này: ba lỗi đã hết, không sinh lỗi mới; khung rỗng cũ không biên dịch được với test cuối nên nhánh thử đã xếp lại thành ba commit, cùng nội dung.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, 2026-12-24. AI ghi theo lời Nhật trong phiên, nguyên văn: "Duyệt. Đồng ý triển khai theo đề xuất của AI.", trả lời câu hỏi của AI: "Anh có duyệt plan T-037 với cả 8 đề xuất trên, và đồng ý để em ghi lời duyệt rồi merge PR #146 vào `main` khi CI xanh không?"
- **Ghi chú:** cả 8 câu hỏi ở mục 8 theo đề xuất của AI.

## 10. Nhật ký thực hiện

### RUN-20261224-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #151, commit merge `cfa7250`, 2026-12-24 06:58 UTC).
- **Nhánh, PR:** `claude/T-037-camera-ao`, PR #151. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** phiên chính làm bước 3 tới 5 trong worktree riêng, lấy code từ nhánh thử `391d130` theo mục 3.1: test và khung rỗng `fe58431`, code `9fe1af0`, ảnh chuẩn và ảnh so sánh `55cd424`. Áp sạch lên bản đã có T-068; ngoài 7 tệp của T-068, `feature/editor/src` trùng nhánh thử, ba ảnh chuẩn trùng từng byte.
- **Test viết trước:** test JVM mọi module trên khung rỗng: 4661 test, 32 đỏ, đúng phân bổ ở mục 4.1, không test nào của module khác đỏ.
- **Đột biến:** phiên không chạy lại; kết quả ở mục 4.1 là của lần chạy thử trên cùng code.
- **Rà soát độc lập:** 0 chặn, 1 nên sửa, 3 ghi chú. Điểm nên sửa không sửa vì trái mục 3.1 của plan và một câu của `EditorCameraTest.playback_getsTheKeys`: bấm phát ở công cụ camera thì cảnh về gốc trong lúc chờ khung phát đầu tiên. Phương án ở báo cáo phiên, mục Cần người kiểm tra.
- **Kết quả CI:**
  - `scripts/check.sh` trên `55cd424`: "Test JVM: 4661 test, 0 lỗi. Ảnh screenshot: 253", "Cổng chất lượng: QUA".
  - `pr-check` 51528772295 xanh, một vòng.
  - `main-guard`: 51531406797 xanh (guard, ui-test).
- **Lệch so với plan:**
  - Không có tệp ngoài mục 3.2. Tệp test không đổi sau commit test.
  - ADR-0032/L5: `ktlintFormat` đổi định dạng khung rỗng ở commit test, không còn trong kết quả cuối.
  - Test cũ viết lại đúng câu ở mục 3.5: `EditorToolsTest.toolAgain_opensTheSheetOfTheTool`, `EditorShapeTextTest.toolAgain_shape_opensShapeSheet_cameraOpensItsOwn`, `EditorRouteTest.toolAgain_camera_opensItsSheet`.
- **Cần người xem:** điểm nên sửa ở trên; ba ảnh chuẩn mới; cử chỉ hai ngón và file xuất trên máy thật.
