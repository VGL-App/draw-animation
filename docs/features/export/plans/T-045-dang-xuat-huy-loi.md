---
ticket: T-045
title: Đang xuất, hủy, lỗi, rời app
status: done                    # draft | approved | stopped | done
version: 2                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 14.6M        # trung vị cỡ M của scripts/token-usage.py estimate (36 task)
blocking_points: [ads, analytics] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer: Nhật         # bắt buộc khi risk_level là high
approved_at: 2026-12-27
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-045: ĐANG XUẤT, HỦY, LỖI, RỜI APP

## 1. Tóm tắt

Nút xuất của màn Xuất chạy thật: gọi `Mp4Exporter` hay `GifPngExporter`, hiện tiến độ, hủy được, báo lỗi có thử lại, dừng khi app ra nền. Thêm vị trí `export_wait_mrec`, sự kiện `export_start`, `export_fail`. Lưu vào thư viện và màn xong là T-046; tới lúc đó file làm ra bị xóa và app báo "Coming soon" (câu hỏi 1). Kiểm bằng test JVM và ảnh chuẩn. Code đủ đã viết thử ở nhánh `trial/T-045-dang-xuat` (mục 4.1).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/export/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-4 | Bấm nút xuất thì sang trạng thái đang xuất: tiêu đề, ảnh khung đang làm, dòng "Making your…", thanh tiến độ, "Frame x of y", "p% · about s s left", "Cancel" | Trạng thái `Exporting`. Phần "about … s left" chỉ hiện khi đã có số để tính (mục 3.1) |
| KB-4 | Phần trăm bằng khung đã làm chia tổng, làm tròn xuống, không lùi | `done * 100 / total`; `done` chỉ nhận giá trị lớn hơn |
| KB-4 | "Cancel" hay back: dừng ngay, không file, về trạng thái chọn với lựa chọn cũ | Hủy job, `ExportRunner` xóa thư mục tạm |
| KB-4 | Nội dung file (âm thanh, lặp, số ảnh, watermark), dự án không đổi | Đã có ở T-043, T-044; plan chỉ chọn đúng lớp và đưa đúng tùy chọn |
| KB-6 | Lỗi: biểu tượng, lời giải thích, "Try again", "Back to editor"; thiếu bộ nhớ thì nêu số MB | Trạng thái `Error(reason)` |
| KB-6 | Máy không làm được video 1080p: câu khuyên chọn 720p, "Try again" về trạng thái chọn | `ExportFailure.SizeNotSupported`; ở 720p thì là `Other` |
| KB-6 | Thử lại với lựa chọn cũ từ 0%; rời màn không có quảng cáo | `Error` giữ tùy chọn; `onClose` như nút đóng |
| KB-7 | Màn hình không tự tắt khi đang xuất | `keepScreenOn` chỉ khi `Exporting` |
| KB-7 | Ra nền, chuyển app, tắt màn hình thì dừng; quay lại thấy trạng thái chọn, có thông báo; app bị tắt hẳn không để lại file dở | `ON_STOP` không do dựng lại activity thì dừng; dấu "đang xuất" trong `SavedStateHandle` cho trường hợp app bị tắt |

Thiết kế tham chiếu: `features/export/design/README.md`, ảnh `ExportScreen_exporting_light`, `ExportScreen_exporting_dark`, `ExportScreen_error_light`, `ExportScreen_error_dark`.

ADR liên quan: ADR-0001 (feature chỉ phụ thuộc core), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0045 (quảng cáo).

## 3. Giải pháp

### 3.1. Cách làm

**Chạy một lần xuất** (`ExportRunner`, trong `data/`):

```kotlin
interface ExportRunner {
    /** Throws only cancellation. The files stay until [discard]. */
    suspend fun run(project: Project, options: ExportOptions, onFrameDone: (done: Int, total: Int) -> Unit): ExportRunResult
    suspend fun discard()
}

sealed interface ExportRunResult {
    data class Done(val files: ExportedFiles) : ExportRunResult
    data class Failed(val reason: ExportFailure) : ExportRunResult
}

sealed interface ExportFailure {
    data class LowStorage(val freeUpMegabytes: Int) : ExportFailure
    data object SizeNotSupported : ExportFailure
    data object Other : ExportFailure
}
```

- Mỗi lần chạy dùng một thư mục mới `cacheDir/export/<uuid>`. Trước khi chạy, xóa mọi thư mục khác trong `cacheDir/export`: đó là phần còn lại của lần app bị tắt giữa chừng (KB-7). Một `Mutex` giữ cả lượt, gồm bước xóa, để lần mới không xóa thư mục của lần vừa hủy còn đang dọn.
- MP4 đi qua `Mp4Exporter`, ba định dạng kia qua `GifPngExporter`.
- Lỗi hay hủy thì xóa thư mục trong `NonCancellable`; `CancellationException` ném lại. Bước dọn nằm **ngoài** mọi `withContext`, như `Mp4Exporter`: hủy đúng lúc file vừa xong chỉ lộ ra khi `withContext` trả về, và khi đó kết quả `Done` bị bỏ.
- `discard()` dùng chung `Mutex` với `run()`, xóa mọi thư mục trong `cacheDir/export`. ViewModel gọi nó trong `NonCancellable`. Màn Xuất mở ra cũng gọi `discard()` một lần, để phần còn lại của lần app bị tắt (có thể hàng trăm MB) không chờ tới lần xuất sau (T-043, mục 6).
- `IOException` và `OutOfMemoryError` (ảnh 1080p, T-043 mục 6) đổi thành `Failed`. Loại khác là lỗi lập trình, để app dừng như thường.
- **Lý do lỗi**, xét theo thứ tự: (1) `OutOfMemoryError` là `Other`; `VideoSizeNotSupportedException` là `SizeNotSupported` ở 1080p, là `Other` ở 720p vì không còn cỡ nhỏ hơn để khuyên; cả hai kể cả khi máy ít chỗ; (2) trong chuỗi nguyên nhân có `ErrnoException` với `ENOSPC` là `LowStorage`; (3) chỗ trống của thư mục (`File.usableSpace`, đo ở thư mục cha gần nhất còn tồn tại, vì thư mục không có thì chỗ trống là 0) nhỏ hơn cỡ ước tính là `LowStorage`, vì `MediaMuxer` không báo riêng lỗi hết chỗ; (4) còn lại là `Other`. Hai lớp nén đã xóa file dở trước khi ném lỗi, nên chỗ trống đọc lúc đó đã gồm phần vừa trả lại.
- **Số MB cần giải phóng:** `max(10, làm tròn lên bội của 10 (cỡ ước tính − chỗ trống))`. Cỡ ước tính nằm ở hàm thuần `ExportSizeEstimate.bytes(project, options)`, tính cho cả bản chép vào thư viện của T-046 (nhân đôi phần file kết quả):
  - MP4: `(tốc độ bit hình + 128 kbps) × thời lượng / 8` (tốc độ bit lấy từ hằng số của `CodecPorts.kt`, chuyển sang `internal`, không chép số), cộng 176 KB cho mỗi giây âm được nghe, là file PCM tạm của T-043;
  - GIF, GIF trong suốt: rộng × cao × số khung / 10; chuỗi PNG: rộng × cao × số khung / 4. Hai hệ số lấy từ số đo ở mục 4.1, có dư (câu hỏi 3).
- `codecCall` của `CodecPorts.kt` đổi thêm `BufferOverflowException` và `BufferUnderflowException` thành `IOException` (ghi chú của rà soát T-043): không có thì một bộ nén có mặt phẳng ảnh lạ làm app dừng thay vì báo lỗi. Hàm này cũng bọc phần giải mã âm: hai lỗi đó ở đấy thành "bỏ âm này", như mọi âm hỏng.

**Trạng thái** (`ExportUiState`), thêm hai trạng thái; cả hai giữ nguyên bản `Options` đã bấm xuất (`base`) để quay về mà không mất gì, kể cả ảnh khung đầu của thẻ tóm tắt:

- `Exporting(base: Options, framePreview: ImageBitmap?, framesDone: Int, frameCount: Int, secondsLeft: Int?)`, có `percent` tính từ hai số. `framePreview` là ảnh khung đang làm, chưa có thì hiện `base.preview`.
- `Error(base: Options, reason: ExportFailure)`.
- `open()` đọc xong ảnh khung đầu thì đặt vào `Options` hay `base` của hai trạng thái mới: người dùng có thể bấm xuất trước khi ảnh đầu đọc xong.

**`ExportViewModel`:**

- `onExport()`: chỉ từ `Options` hay `Error`. Xóa `stoppedNotice`, ghi `export_start`, đặt dấu `savedState["exporting"] = true`, chuyển sang `Exporting` với 0 khung, chạy `ExportRunner` trong `viewModelScope`. "Try again" gọi `onTryAgain()`: lỗi `SizeNotSupported` thì về `Options` với lựa chọn cũ, không xuất lại; lỗi khác thì gọi `onExport()`.
- `onFrameDone` đến từ luồng nén: đưa vào `ExportProgress`, một `StateFlow` riêng của mỗi lượt, bỏ qua khi `done` không lớn hơn số đang có. Lượt đó đọc nó trên luồng chính và dừng đọc khi bị hủy, nên khung cuối của lượt đã hủy không đổi lượt mới.
- Runner có thể trả `Failed` đúng lúc lượt bị hủy: ViewModel gọi `ensureActive()` trước khi dùng kết quả. Runner trả `Done` thì ViewModel gọi `discard()` ngay, trước khi chờ ảnh đang đọc dừng: hủy trong lúc chờ đó làm mất kết quả, và file sẽ sót lại. T-046 chép file cũng phải ở đúng chỗ này.
- **Thời gian còn lại:** `ceil(thời gian từ lúc khung đầu xong / (khung đã làm − 1) × khung còn lại)`, giây; `null` khi chưa đủ 2 khung hay chưa đủ 1 giây từ mốc đó. Không còn khung nào thì cũng là `null`, để không hiện "about 0 s left". Đồng hồ là `fun interface ExportClock`, cung cấp bằng `@Provides` trong `ExportEncodingModule` theo mẫu `LoadingClock` (Hilt không tự có `() -> Long`); thời gian thực là `SystemClock.elapsedRealtime`. Mốc là lúc khung đầu xong, vì trước đó MP4 còn giải mã âm (T-043) và phần đó không lặp lại ở mỗi khung.
- **Ảnh khung đang làm:** một `Flow` của khung mới nhất, có `conflate`, mỗi ảnh đọc bằng `ExportRepository.preview(project, frameIndex)` rồi `delay(500)` trước khi nhận khung kế. Không viết vòng `while (true) { delay }`, vì `advanceUntilIdle()` trong test sẽ không bao giờ xong. `IOException` và `OutOfMemoryError` thì giữ ảnh cũ: bộ vẽ giải mã cả ô 1080p song song với bộ nén. Dừng cùng lượt xuất. Ảnh vẽ có nền giấy cả với chuỗi PNG và GIF trong suốt, khác file thật; chấp nhận. Mức làm chậm việc xuất chưa đo, kiểm ở máy thật.
- `onCancel()`: chỉ từ `Exporting`. Về `Options` ngay, không chờ job dọn xong.
- `onLeftApp()`: như hủy, và đặt `stoppedNotice = true` (`StateFlow<Boolean>`, lưu ở `savedState`). `onStoppedNoticeShown()` xóa dấu.
- Lúc tạo ViewModel mà `savedState["exporting"]` còn `true` (app bị hệ thống tắt giữa lượt): xóa dấu, đặt `stoppedNotice`. Trạng thái là `Options` như thường. Trường hợp này cũng phủ Android 8, vốn lưu trạng thái trước `ON_STOP`.
- `onExtrasGranted` nhận cả khi đang `Exporting` hay `Error`: lưu `KEY_UNLOCKED`, đặt `base.extrasUnlocked`, không đổi tùy chọn của lượt đang chạy. Người dùng có thể bấm "Watch ad", Back, rồi bấm xuất trong lúc quảng cáo còn đang nạp; không nhận thì mất lượt mở.
- `Done` khi chưa có T-046: gọi `discard()`, về `Options`, phát hiệu ứng "Coming soon" (câu hỏi 1). Không ghi sự kiện nào.
- `Failed`: ghi `export_fail`, sang `Error`.
- Dấu `exporting` xóa ở mọi lối ra khỏi `Exporting`. `onCleared` hủy `viewModelScope`, và `ExportRunner` tự dọn.

**`ExportRoute`:**

- `BackHandler(enabled = uiState is Exporting) { viewModel.onCancel() }`. Trạng thái khác thì back để cho vỏ app như cũ.
- `LifecycleEventEffect(ON_STOP)`: activity không đang dựng lại (`LocalActivity.current?.isChangingConfigurations != true`) thì gọi `viewModel.onLeftApp()`, theo mẫu `EditorScreen` đang dùng. Xoay máy và gập mở không dừng việc xuất.
- Màn sáng trong lúc xuất: `view.keepScreenOn = true` khi `Exporting`, bằng `DisposableEffect` có `onDispose` trả về `false`, viết lại trong `:feature:export` theo mẫu `EditorSoundSheet` (hàm ở đó là `internal`). Không có thì máy tự tắt màn hình sau 30 giây và việc xuất dừng theo KB-7.
- `unlock` nhận `extrasUnlocked` của cả ba trạng thái (`base` với hai trạng thái mới), để hộp thoại không hỏi quảng cáo lần hai.
- Thêm tham số composable `waitMrec`, mặc định `AdSlot(AdPlacement.EXPORT_WAIT_MREC, it)`, như `mrec`; test truyền bản giả. `ExportScreen` cũng nhận nó.
- `SnackbarHost` chuyển lên trên nút xuất ghim đáy: thông báo dừng bảo bấm nút đó, mà ở chỗ cũ nó che nút khoảng 10 giây và nhận mất cú chạm (thấy khi chạy thử).
- Thông báo dừng hiện khi app đã quay lại (`repeatOnLifecycle(RESUMED)`), hiện đủ giờ rồi mới gọi `onStoppedNoticeShown()`, nên bị quảng cáo che hay xoay máy thì hiện lại. Màn thấp hay đã cuộn thì nó có thể đè `export_options_mrec` tới 10 giây; chấp nhận. Bấm xuất thì đóng thông báo đang hiện, để nó không đè MREC của màn chờ.

**Giao diện** (`ExportProgressContent.kt`), số đo ở `design/context/ExportScreen_exporting_*.md` và `ExportScreen_error_*.md`:

- **Đang xuất:** thanh trên chỉ có "Exporting" (`headlineSmall`, lề trái 20), không có nút đóng. Một cột cuộn được, lề 24, cách nhau 16: ảnh khung (cao tối đa 284 dp, giữ tỷ lệ dự án, có watermark khi bật; dùng lại `ProjectPreview`, chuyển từ `private` sang `internal`), dòng "Making your…", `LinearProgressIndicator` cao 8 dp bo tròn (truyền `progress`, không phải loại chạy mãi), hàng số liệu, "Cancel" cao 48 dp. MREC giữ chỗ bằng `heldSpace()` có sẵn (chuyển nó và `HeldHeight` sang `internal`), cách đáy 24 dp.
- **MREC đặt ở đâu** tùy phần còn lại dưới thanh trên, sau khi trừ MREC và lề của nó (274 dp):
  - còn từ 308 dp (đủ cho ảnh 96 dp, chữ, "Cancel" và 24 dp cách quảng cáo): MREC ghim đáy, ngoài phần cuộn, có 24 dp cố định ở giữa, nên "Cancel" không bao giờ trôi sát quảng cáo;
  - ít hơn (360 × 640, xoay ngang): MREC là phần tử cuối của cột cuộn, dưới "Cancel" 24 dp.
- Ảnh khung co lại theo chỗ còn trống để "Cancel" thấy trọn mà chưa phải cuộn, ở cỡ chữ 1.0. Xoay ngang thì ảnh có thể thấp dưới 96 dp, tới 56 dp thì bỏ hẳn ảnh. Cỡ chữ lớn thì cuộn được.
- Hàng số liệu không phải `liveRegion`, vì đọc lại mỗi khung làm TalkBack nói liên tục. Thanh tiến độ mang ngữ nghĩa tiến độ có sẵn của Material.
- **Lỗi:** thanh trên như trạng thái chọn; giữa màn là vòng tròn 72 dp `errorContainer` với icon lỗi 36 dp, "Export didn't finish" (`headlineSmall`), lời giải thích (`bodyLarge`), căn giữa, cuộn được. Ghim đáy: "Try again" (`PrimaryButton`, icon `Icons.Rounded.Refresh` như `LessonsScreen`) và "Back to editor" (nút chữ, truyền màu `primary` rõ). "Try again" cao 52 dp theo `PrimaryButton`, thiết kế ghi 48 dp.
- `InContentAds` nhận một danh sách cố định `[EXPORT_OPTIONS_MREC, EXPORT_WAIT_MREC]` ở mọi trạng thái, vì danh sách của một màn không được đổi (KDoc của `InContentAds`). Khai báo không làm quảng cáo hiện; trạng thái lỗi chỉ không gọi `AdSlot`.
- `testTag` mới: `export_progress`, `export_cancel`, `export_wait_mrec`, `export_error`, `export_error_retry`, `export_error_back`.

**Chữ mới** (tiếng Anh, tiếng Việt), lấy nguyên từ thiết kế và spec: "Exporting" ("Đang xuất"), "Making your video…" ("Đang làm video…"), "Making your GIF…" ("Đang làm GIF…"), "Making your images…" ("Đang làm ảnh…"), "Frame %1$d of %2$d" ("Khung %1$d trên %2$d"), "%1$d%%" (không dịch), "%1$d%% · about %2$d s left" ("%1$d%% · còn khoảng %2$d giây"), "Cancel" ("Hủy"), "Export didn't finish" ("Chưa xuất xong"), "Your project is safe. The phone is low on storage: free up about %1$d MB and try again." ("Dự án của bạn vẫn an toàn. Máy sắp hết bộ nhớ: hãy giải phóng khoảng %1$d MB rồi thử lại."), "Your project is safe. Something went wrong while making the file. Please try again." ("Dự án của bạn vẫn an toàn. Có lỗi khi làm file. Hãy thử lại."), "Your project is safe. This phone can't make a 1080p video. Go back, choose 720p and try again." ("Dự án của bạn vẫn an toàn. Máy này không làm được video 1080p. Hãy quay lại, chọn 720p rồi thử lại."), "Back to editor" ("Về màn vẽ"), "Export stopped because you left the app. Tap Export to start again." ("Đã dừng xuất vì bạn rời ứng dụng. Bấm Xuất để làm lại."). "Try again" dùng lại `export_retry`.

**Log** (thẻ `Export`): "State: Exporting", "Export cancelled by the user", "Export stopped: app left", "State: Error (<lý do>)". Lớp nén đã ghi phần của nó. Không ghi tên, mã dự án hay đường dẫn. Hai chỗ có sẵn ghi cả ngoại lệ (`GifPngExporter`, ảnh khung đầu) giữ nguyên: chỉ logcat trên máy in nội dung lỗi, Crashlytics chỉ nhận tên lớp.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/ExportRunner.kt` | `ExportRunner`, `ExportRunResult`, `ExportFailure` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/DefaultExportRunner.kt` | Thư mục tạm, chọn lớp nén, xếp loại lỗi |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/ExportSizeEstimate.kt` | Ước tính cỡ file, hàm thuần |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportProgressContent.kt` | Nội dung trạng thái đang xuất và lỗi |
| Tạo | `feature/export/src/main/res/drawable/ic_export_error.xml` | Icon lỗi, chép nguyên `feature/projects/src/main/res/drawable/ic_error.xml` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportUiState.kt` | `Exporting`, `Error` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportViewModel.kt` | Xuất, hủy, rời app, sự kiện |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportScreen.kt` | Trạng thái mới, back, vòng đời, giữ màn sáng, thông báo |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportOptionsContent.kt` | `ProjectPreview`, `heldSpace`, `HeldHeight` thành `internal` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/ExportRepository.kt` | `preview` nhận số thứ tự khung |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/DefaultExportRepository.kt` | Như trên |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/CodecPorts.kt` | `codecCall` đổi thêm hai loại lỗi đệm; hằng số tốc độ bit thành `internal` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/di/ExportEncodingModule.kt` | Cung cấp `ExportRunner` (một bản cho cả app), `ExportClock` |
| Sửa | `feature/export/src/main/res/values/strings.xml` | Chữ mới |
| Sửa | `feature/export/src/main/res/values-vi/strings.xml` | Bản tiếng Việt |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/DefaultExportRunnerTest.kt` | Test chạy, dọn, xếp loại lỗi |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportSizeEstimateTest.kt` | Test ước tính |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportProgressScreenTest.kt` | Test hai trạng thái mới |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportViewModelTest.kt` | Test xuất, hủy, rời app, sự kiện |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportRouteTest.kt` | Test nút xuất, back, vòng đời, thông báo |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportScreenScreenshotTest.kt` | Ảnh hai trạng thái mới |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/DefaultExportRepositoryTest.kt` | Test ảnh của khung bất kỳ |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/Fakes.kt` | `FakeExportRunner`, đồng hồ giả; `FakeExportRepository` trả ảnh khác nhau theo `frameIndex` |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/encode/CodecPortsTest.kt` | Test hai loại lỗi đệm |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_exporting_light.png` | Ảnh chuẩn |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_exporting_dark.png` | Ảnh chuẩn |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_exporting_small.png` | Ảnh chuẩn khung thấp |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_exporting_unfolded.png` | Ảnh chuẩn máy gập mở |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_exporting_landscape.png` | Ảnh chuẩn xoay ngang |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_error_light.png` | Ảnh chuẩn |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_error_dark.png` | Ảnh chuẩn |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_error_small.png` | Ảnh chuẩn khung thấp |
| Sửa | `docs/features/export/design/review/summary.md` | `scripts/design-compare.sh export` sinh |
| Tạo | `docs/features/export/design/review/ExportScreen_exporting_light_compare.png` | Ảnh so sánh, script sinh |
| Tạo | `docs/features/export/design/review/ExportScreen_exporting_dark_compare.png` | Ảnh so sánh, script sinh |
| Tạo | `docs/features/export/design/review/ExportScreen_error_light_compare.png` | Ảnh so sánh, script sinh |
| Tạo | `docs/features/export/design/review/ExportScreen_error_dark_compare.png` | Ảnh so sánh, script sinh |

Các file khác chỉ nhắc tên `summary.md` (`.github/workflows/device-session.yml`, `scripts/design-compare/DesignCompare.java`, `scripts/device-session.sh`, `scripts/tests/run.sh`) không bị ảnh hưởng: plan chỉ đổi số đo trong bản của `export`.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có. Cờ xuất chỉ chặn lối vào ở màn vẽ (KB-10).
- Quảng cáo: gọi vị trí đã có `AdPlacement.EXPORT_WAIT_MREC` (spec mục 5), mặc định tắt. Trạng thái lỗi không có quảng cáo.
- Sự kiện phân tích: `export_start` (`format`, `quality`, `watermark`), `export_fail` (`format`, `reason`: `low_storage`, `other`), theo spec mục 6. `format` là tên thường của `ExportFormat`, `quality` là `720p` hay `1080p`, `watermark` là `true` hay `false`.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. File tạm nằm trong `cacheDir` của app; quyền lưu vào thư viện trên Android 8, 9 là T-047.
- **Thư viện và SDK:** Không thêm. `ErrnoException` và `OsConstants` nằm trong `android.system`.

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Nút xuất chỉ báo "Coming soon", không đổi gì | Nút xuất chạy việc xuất; "Coming soon" chỉ hiện khi làm xong file | `ExportRouteTest.export_showsComingSoon` | Viết lại tại chỗ thành `done_showsComingSoon`: trước khi bấm chưa có thông báo; bấm nút thì runner được gọi một lần và chưa có thông báo; runner xong thì có "Coming soon", nút vẫn ghi "Export MP4", `closeCalls` là 0, `discard` gọi một lần |
| `ExportViewModel` nhận bốn tham số | Thêm `ExportRunner` và đồng hồ | Mọi test của `ExportViewModelTest`, `ExportRouteTest` | Giữ mọi câu khẳng định; chỉ thêm bản giả ở chỗ dựng |
| `ExportRepository.preview(project)` luôn là khung đầu | Thêm `frameIndex`, mặc định 0 | `DefaultExportRepositoryTest.preview_firstFrameWithBackground`, `DefaultExportRepositoryTest.preview_unreadableFrame_throwsIOException` | Giữ; `FakeExportRepository` thêm tham số |
| Thông báo hiện ở đáy màn, đè nút xuất | Thông báo hiện ngay trên nút xuất | Không có test kiểm vị trí | Test mới `ExportRouteTest.noticeShowing_exportAgain_noticeGone` bấm nút khi thông báo đang hiện |
| `ExportScreen` có ba trạng thái | Thêm hai trạng thái, hai callback có giá trị mặc định | `ExportScreenTest.summary_showsProject`, `ExportScreenTest.largeText_nothingCut`, `ExportScreenTest.mrec_centred_gaps`, `ExportScreenTest.mrecFails_cardsStay`, `ExportScreenTest.mrecNeverShown_noSpace`, `ExportScreenTest.failed_showsRetry_noExportButton`, `ExportScreenScreenshotTest.options_unfolded` | Giữ, không ảnh cũ nào đổi |
| `codecCall` đổi hai loại lỗi thành `IOException` | Thêm hai loại lỗi đệm | `CodecPortsTest.androidErrors_areIOException`, `CodecPortsTest.sizeNotSupported_isItsOwnError`, `CodecPortsTest.encoderFails_sizeIsTheErrorOnlyWhenTurned` | Giữ; test mới `bufferErrors_areIOException` |
| Kịch bản emulator mở màn Xuất rồi đóng | Không đổi: kịch bản không bấm nút xuất | `app/src/deviceScenarios/T-011-tao-du-an.txt` | Giữ |

Các test khác mà `scripts/existing-tests.py` liệt kê (`AdPlacementTest`, `LoadingScreenTest`, `EditorEffectsSheetTest`...) chỉ trùng tên `format`, `preview`, `Failed`.

## 4. Kiểm thử

Bản giả: `FakeExportRunner` giữ lượt chạy tới khi test cho xong, cho test gọi `onFrameDone`, ghi lại tùy chọn nhận được, số lần bị hủy và số lần `discard`; `ignoresCancel` cho nó trả kết quả sau khi bị hủy. `DefaultExportRunnerTest` dùng bản giả của `Mp4Exporter` và `GifPngExporter` ghi file thật vào thư mục tạm, và một nguồn "chỗ trống" đưa vào.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-4: sang trạng thái đang xuất | Unit test | `ExportViewModelTest.export_exportingThenProgress`: `Exporting` với 0 khung, đúng tùy chọn đưa cho runner; `(29, 48)` thì `percent` là 60 |
| KB-4: phần trăm không lùi | Unit test | `progress_neverGoesBack`: 1, 3, 2 thì giữ 3; khung của lượt đã hủy tới sau khi lượt mới bắt đầu thì lượt mới vẫn 0 |
| KB-4: thời gian còn lại | Unit test | `secondsLeft_fromFramesDone`: đồng hồ giả, khung đầu xong ở giây 5 (giải mã âm), rồi mỗi khung 0,5 giây: chưa đủ 2 khung là `null`; sau 11 khung của 48 là 19; khung cuối xong thì `null` |
| KB-4: ảnh khung đang làm | Unit test | `preview_followsLatestFrame`: 10 khung xong trong nửa giây thì đọc nhiều nhất hai ảnh, ảnh cuối là khung mới nhất; đọc lỗi (`IOException`, `OutOfMemoryError`) thì giữ ảnh cũ |
| KB-4: hủy | Unit test | `cancelled_lateResultIgnored`: kết quả tới sau khi hủy không đổi màn, và kết quả `Done` thì `discard` được gọi; `cancel_backToOptions`: runner bị hủy, `Options` với lựa chọn và mở khóa cũ, `preview` vẫn là ảnh khung 0 sau khi ảnh đang làm đã đổi sang khung khác, không có sự kiện `export_fail`; `exportBeforeFirstPreview_cancel_previewShows`: bấm xuất khi ảnh đầu chưa đọc xong, đọc xong rồi hủy thì thẻ có ảnh; `previewOutOfMemory_optionsStillWork` |
| KB-3: mở khóa tới giữa lúc xuất | Unit test | `grantedWhileExporting_kept`: `onExtrasGranted` khi đang xuất: tùy chọn của lượt không đổi, hủy xong thì `extrasUnlocked` là đúng |
| KB-4: back như "Cancel" | Compose UI test | `ExportRouteTest.back_whileExporting_cancels`: `closeCalls` là 0, về trạng thái chọn; đối chứng: back lần nữa thì `BackHandler` không nhận |
| KB-4: không để lại file dở | Unit test | `DefaultExportRunnerTest.cancel_deletesWorkFolder`; mọi test lỗi đều kiểm thư mục trống; đối chứng `done_filesStayUntilDiscard`; `cancel_asItFinishes_deletesWorkFolder`: lớp nén giả trả về xong rồi job bị hủy trước khi runner trả kết quả: thư mục trống |
| KB-4: đúng lớp nén | Unit test | `DefaultExportRunnerTest.format_picksExporter`: bốn định dạng |
| KB-7: phần còn lại của lần app bị tắt | Unit test | `DefaultExportRunnerTest.oldFolders_deletedBeforeRun`: hai thư mục cũ bị xóa trước khi lớp nén được gọi; `newRun_waitsForCancelledOne`: lần mới không xóa thư mục của lần đang dọn; `ExportViewModelTest.opens_discardsLeftovers` |
| KB-6: thiếu bộ nhớ | Unit test | `DefaultExportRunnerTest.lowStorage_byErrno`, `lowStorage_byFreeSpace`: thiếu 43 MB so với ước tính thì 50 MB, đủ chỗ thì `Other`; `rootGone_spaceOfItsParent`; `outOfMemory_isOther`: chỗ trống nhỏ hơn ước tính |
| KB-6: máy không làm được 1080p | Unit test | `DefaultExportRunnerTest.sizeNotSupported_only1080p`: 1080p là `SizeNotSupported`, 720p là `Other`, chỗ trống nhỏ hơn ước tính; `ExportViewModelTest.sizeNotSupported_backToOptions`: thử lại thì về `Options`, runner không được gọi lần hai, `reason` là `other` |
| KB-6: số MB | Unit test | `ExportSizeEstimateTest`: MP4 1080p 4 giây không âm; có một âm 2 giây; GIF; chuỗi PNG; cỡ tăng theo số khung |
| KB-6: trạng thái lỗi, thử lại | Unit test | `ExportViewModelTest.fails_error_retryFromZero`: `Error` đúng lý do; thử lại thì cùng tùy chọn, 0 khung, `export_start` ghi lần hai |
| KB-6: rời màn lỗi | Compose UI test | `ExportRouteTest.error_backToEditor_closes`: nút và nút đóng đều gọi `onClose`; nút quay lại của hệ thống không bị route chặn (`hasEnabledCallbacks` là sai), "Try again" xuất lại |
| Sự kiện | Unit test | `ExportViewModelTest.events_startAndFail`: đúng tham số cho MP4 1080p và GIF trong suốt 720p không watermark; hai lý do; hủy và rời app không ghi `export_fail`; bấm hai lần ghi một `export_start` |
| KB-7: rời app | Compose UI test | `ExportRouteTest.leaveApp_stops_noticeOnReturn`: activity về `CREATED` thì runner bị hủy; về `RESUMED` thì trạng thái chọn và thông báo hiện một lần; lần rời app sau, khi không xuất, không có thông báo; `noticeShowing_exportAgain_noticeGone`; `noticeCovered_showsAgain`: bị che quá 10 giây (quảng cáo khi quay lại app) thì hiện lại từ đầu |
| KB-7: xoay máy không dừng | Compose UI test | `ExportRouteTest.recreate_keepsExporting`: `recreate()` lúc đang xuất: runner không bị hủy, tiến độ còn |
| KB-7: app bị tắt hẳn | Unit test | `ExportViewModelTest.killedWhileExporting_notice`: ViewModel mới với `SavedStateHandle` cũ: `Options` với lựa chọn cũ, có thông báo; đối chứng: hủy trước rồi dựng lại thì không |
| Màn sáng khi đang xuất | Compose UI test | `ExportRouteTest.keepsScreenOn_onlyWhileExporting` |
| Xuất xong khi chưa có T-046 | Compose UI test | `ExportRouteTest.done_showsComingSoon`: file bị bỏ (`discard`), về trạng thái chọn, "Coming soon" |
| Lỗi đệm của bộ nén | Unit test | `CodecPortsTest.bufferErrors_areIOException` |
| Giao diện đang xuất | Compose UI test | `ExportProgressScreenTest`: chữ của bốn định dạng, không có "about" khi `secondsLeft` là `null`, không có nút đóng, "Cancel" cao ít nhất 48 dp, MREC cách "Cancel" ít nhất 24 dp ở khung 411 × 891 và 360 × 640, MREC tắt thì không chiếm chỗ |
| Giao diện lỗi | Compose UI test | `ExportProgressScreenTest`: ba lời giải thích, màu chữ "Back to editor" đo trên ảnh vẽ ra, không có MREC |
| KB-9: "Cancel" không bị cắt | Compose UI test | `ExportProgressScreenTest.cancel_visibleWithoutScrolling`: khung 360 × 640 và 640 × 360, có MREC 250 dp, cỡ chữ 1.0: "Cancel" nằm trọn trong khung nhìn khi chưa cuộn |
| KB-9: màn thấp, chữ lớn | Compose UI test | `ExportProgressScreenTest.smallScreen_largeText_everythingReachable`: khung 360 × 640, cỡ chữ 2.0: "Cancel", "Try again" tới được, chữ không bị cắt |
| Đúng thiết kế | Screenshot test, ảnh so sánh `scripts/design-compare.sh export` | `ExportScreen_exporting_light`, `ExportScreen_exporting_dark`, `ExportScreen_error_light`, `ExportScreen_error_dark` |
| KB-9: màn thấp, máy gập | Screenshot test | `ExportScreen_exporting_small.png`, `ExportScreen_error_small.png` (khung `w360dp-h640dp-xxhdpi`), `ExportScreen_exporting_unfolded.png` (khung `w673dp-h841dp-xxhdpi`), `ExportScreen_exporting_landscape.png` (khung `w640dp-h360dp-xxhdpi`) |
| Ảnh thiết kế của ticket khác (T-042): `ExportScreen_options_light`, `ExportScreen_options_dark` | Screenshot test | Đã có, không đổi |
| Ảnh thiết kế của ticket khác (T-046): `ExportScreen_done_light`, `ExportScreen_done_dark` | Screenshot test | T-046 vẽ |
| Xuất thật trên máy: thời gian, máy nóng, tắt màn hình giữa chừng | Kiểm tra thủ công (máy thật: FPS, khung hình) | Xuất 48 khung ở 1080p, ghi thời gian có và không có ảnh khung đang làm |
| Về màn hình chính khi đang xuất, quay lại xem thông báo | Kiểm tra thủ công (máy thật: khác, kịch bản emulator không có lệnh đưa app ra nền) | Xuất rồi bấm Home, mở lại app |

**Ngoại lệ viết test trước:** dòng nối ở `ExportEncodingModule`, trình biên dịch và Hilt kiểm.

### 4.1. Chạy thử

**Code đủ:** đã viết và chạy ngày 2026-12-27 trên máy dev, nhánh `trial/T-045-dang-xuat` ở `eab970da4de18609633c83a1d1f6eb5fdd71ef01`, tách từ `d6db112`. Ba mốc: `e0de0e6` test và khung rỗng (49 trong 193 test của module đỏ), `e591087` code đủ, `e1126c0` sửa theo rà soát.

- `scripts/check.sh`: phần test script qua; phần Gradle đỏ ở `LessonsViewModelTest.thumbnail_loadsOnce`, `thumbnail_failureTriedAgain` vì mockk ("Could not self-attach to current VM using external process", T-072, không do plan này). Chạy lại đúng các task Gradle của cổng thì qua: 4934 test, 0 lỗi, 272 ảnh. Chưa có một lượt `check.sh` nào xanh trọn vẹn.
- `scripts/design-compare.sh export`: `exporting` 0,9% (sáng), 1,3% (tối); `error` 2,5%, 2,7%.
- Ảnh chuẩn ở nhánh thử vẽ trên macOS: phiên ghi lại tám ảnh mới trên Linux, trả các ảnh khác.
- Chưa chạy trên máy thật hay emulator.

Không cần theo điểm E (1): mọi kỹ thuật đã có mẫu trong dự án (`BackHandler`, `LifecycleEventEffect(ON_STOP)` với `isChangingConfigurations` ở `EditorScreen`, `keepScreenOn` ở `EditorSoundSheet`, thư mục tạm ở `AndroidVoiceRecorder`). Thanh tiến độ có `progress` không chạy mãi, nên chụp ảnh được như thường.

Vẫn chạy thử các giả định của mục 3.1 bằng một test tạm (đã xóa), vì rẻ:

- **Đã chạy thử:** 2026-12-26, phiên cloud, test tạm `ExportTrialTest` trong `:feature:export` trên `origin/main` `6e740be`. Chưa viết code của plan.
- **Lệnh:** `./gradlew :feature:export:testDebugUnitTest --tests '*ExportTrialTest'`: qua. Chưa chạy `scripts/check.sh` với test tạm.
- **Kết quả:**
  - `LocalActivity`, `BackHandler`, `Icons.Rounded.Refresh`, `LinearProgressIndicator(progress = …)`, `LifecycleEventEffect` có trên classpath của module, không cần thêm phụ thuộc;
  - `ON_STOP` của `recreate()` thấy `isChangingConfigurations` là `true`, của `moveToState(CREATED)` là `false`. `LocalActivity` phải đọc trong composition rồi dùng trong hàm của `LifecycleEventEffect`;
  - `BufferOverflowException` hiện đi thẳng qua `codecCall`, nên `bufferErrors_areIOException` sẽ đỏ trước khi sửa;
  - cỡ file ở 1080 × 1920, tranh thử 40 nét cong màu và một hình tô, có watermark, ba khung: GIF 0,049 byte mỗi điểm ảnh, GIF trong suốt 0,023, chuỗi PNG 0,186.
- **Chưa chứng minh được:** lỗi hết chỗ thật của `MediaMuxer` trên máy (loại lỗi, có `ENOSPC` hay không); vì vậy có cách xếp loại thứ hai theo chỗ trống.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (gọi vị trí quảng cáo mới trong luồng), 4 (sự kiện `export_start`, `export_fail`). Cả hai đã có trong spec `confirmed`.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Nhiều phần của `:feature:export`, không chạm module khác |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế đã duyệt; năm câu hỏi ở mục 8 đã trả lời |
| C. Khả năng kiểm chứng tự động | 3 | Phụ thuộc vòng đời app và thiết bị; luồng kiểm được bằng test, thời gian xuất và hết bộ nhớ thật chỉ thấy trên máy |
| D. Ảnh hưởng chéo | 1 | T-046, T-047 sửa tiếp các file này |
| E. Độ mới của kỹ thuật | 1 | Ghép các mẫu đã có; đã viết và chạy đủ code thử |
| **Tổng** | 8 | **Mức: Cao** vì chạm điểm chặn |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: Không có module core nào.
- **T-046** thay phần "Coming soon" bằng lưu vào thư viện: nhận `ExportRunResult.Done`, chép file, rồi gọi `discard()`. Chép lâu và hủy được, nên `discard()` đặt trong `finally`, và hủy thì xóa cả phần đã chép dở trong thư viện. Lưu file là phần việc sau khung cuối, nên màn đứng ở 100% trong lúc chép.
- **T-047** hỏi quyền trước khi gọi `onExport()`.
- **T-053** mở màn Xuất từ màn Hoàn thành bài học: nút "Back to editor" khi đó phải ghi "Back" (spec câu 9). Chưa có lối vào đó nên plan chưa làm.
- Cờ `feature_export_enabled` bật sẵn ở bản staging, nên người thử thấy xuất chạy rồi báo "Coming soon" tới khi có T-046. Không bật cờ trên bản phát hành trước T-046.
- Đề xuất thứ tự chạy: trước T-046.

## 7. Điều kiện dừng riêng

- Ảnh chuẩn nào ngoài tám ảnh mới của mục 3.2 đổi: dừng.
- Phải sửa `:core:ads` thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Xuất xong khi chưa có T-046 thì app làm gì?** File đã làm xong nhưng chưa có chỗ lưu.
   - Đề xuất của AI: xóa file, về trạng thái chọn, báo "Coming soon". Chỉ bản staging thấy điều này. Phương án khác: duyệt T-045 và T-046 cùng một đợt để khoảng này chỉ dài một task.
2. **Máy không nén được 1080p thì báo gì?** Khi duyệt T-043 (câu hỏi 6), anh đã đồng ý T-045 khuyên chọn 720p, nhưng spec KB-6 chỉ có hai câu: thiếu bộ nhớ và câu chung. Với câu chung, người dùng thử lại mãi vẫn lỗi.
   - Đề xuất của AI: thêm vào spec câu "Your project is safe. This phone can't make a 1080p video. Go back, choose 720p and try again.", và nút "Try again" ở lỗi này đưa về trạng thái chọn. Spec phải được xác nhận lại trước khi duyệt plan; khi đó plan ra phiên bản mới với `ExportFailure.SizeNotSupported`, câu chữ này, và test `sizeNotSupported_backToOptions`; `reason` của `export_fail` vẫn là `other`, vì spec chỉ có hai giá trị. Phiên bản 2 đã làm theo; máy không làm được cả 720p thì vẫn dùng câu chung.
3. **Số MB cần giải phóng tính theo hệ số ước chừng cho GIF và PNG có được không?** Thiết kế chỉ có ví dụ "about 50 MB". Hệ số đo trên một tranh thử (mục 4.1); tranh có ảnh chụp làm nền sẽ lớn hơn.
   - Đề xuất của AI: được. Chữ là "about", và số chỉ hiện khi máy thật sự thiếu chỗ. Đo lại trên dự án thật sau T-046 rồi chỉnh.
4. **Giữ màn sáng trong lúc xuất có được không?** Spec không nói. Không giữ thì máy tự tắt màn hình sau 30 giây tới 2 phút, và theo KB-7 việc xuất dừng dù người dùng không làm gì.
   - Đề xuất của AI: giữ sáng, chỉ khi đang xuất.
5. **Chạm vào quảng cáo của màn chờ thì việc xuất dừng, có chấp nhận không?** Chạm `export_wait_mrec` mở trình duyệt, tức là rời app, nên theo KB-7 việc xuất dừng và người dùng phải làm lại.
   - Đề xuất của AI: chấp nhận, đúng chữ của spec. Phương án khác: tắt khóa `is_show_export_wait_mrec` cho tới khi có số liệu.
   - **Thêm ngày 2026-12-27, sau câu trả lời bên dưới; anh Nhật chấp nhận khi duyệt plan (mục 9):** rà soát code thử thấy một trường hợp cùng loại, chưa kiểm trên máy: bấm "Watch ad", quay lại rồi bấm xuất khi quảng cáo còn đang nạp; quảng cáo che kín màn (mạng AppLovin) hiện lên thì việc xuất dừng và báo rời app. Lượt mở khóa vẫn được giữ.

**Trả lời (2026-12-27):** anh Nhật đồng ý cả năm đề xuất, nguyên văn: "Đồng ý triển khai tiếp theo đề xuất của AI." Đây là lời trả lời câu hỏi, chưa phải lời duyệt plan. Spec KB-6, KB-7 và câu hỏi 16, 17 đã sửa theo.

**Rà soát độc lập code thử (2026-12-27, agent mới, chỉ đọc):** 0 chặn, 2 nên sửa, 7 ghi chú; đã sửa hai điểm nên sửa. Rà soát lại phần sửa: 0 chặn, 0 nên sửa, 3 ghi chú, đã đưa vào plan.

**Rà soát độc lập (2026-12-26, agent mới, chỉ đọc, trên plan):** 2 chặn, 9 nên sửa, 11 ghi chú. Đã sửa cả 11 điểm chặn và nên sửa cùng các ghi chú trong plan; phần sửa chưa được rà soát lại. Hai điểm chặn: hủy xong thẻ tóm tắt mất ảnh khung đầu; MREC ghim đáy làm "Cancel" bị cắt ở 360 × 640 và khi xoay ngang.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt (phiên bản 2)
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt trong phiên ngày 2026-12-27, AI ghi theo lời đồng ý nguyên văn: "Duyệt toàn bộ." Đó là trả lời câu hỏi: "Anh có duyệt và duyệt chéo plan T-045 phiên bản 2, gồm hai điểm trên, và cho tôi merge PR #173 khi CI xanh không?" Hai điểm: quảng cáo có thưởng nạp chậm có thể làm dừng việc xuất; thông báo nằm trên nút xuất có thể đè quảng cáo ở màn chọn trên màn thấp.

## 10. Nhật ký thực hiện

### RUN-20261227-02, phiên bản plan 2

- **Kết quả:** đã merge (PR #177, commit merge `31d227f`, 2026-12-27 12:36 UTC).
- **Nhánh, PR:** `claude/T-045-dang-xuat`, PR #177. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** phiên chính làm bước 3 tới 5 trong worktree riêng, lấy code từ nhánh thử theo danh sách chạy: test và khung rỗng `b268a75` (khác `e0de0e6` ở định dạng của các khung rỗng và chỗ ngắt dòng của hằng `SIZE`), code `5416e65`, trùng `e1126c0`, ảnh so sánh `3efa080`. Tám ảnh chuẩn vẽ lại trên Linux, không ảnh cũ nào đổi.
- **Test viết trước:** 49 trong 193 test của module đỏ đúng lý do, đúng số của plan. Test JVM mọi module trên khung rỗng: không test nào ngoài 49 test đó đỏ. Ba test (`previewOutOfMemory_optionsStillWork`, `noticeCovered_showsAgain`, `rootGone_spaceOfItsParent`) và một câu kiểm ở `cancelled_lateResultIgnored` vào cùng commit code, như danh sách chạy ghi; phiên không chạy lại đối chứng.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 6 ghi chú (báo cáo phiên, mục Cần người kiểm tra).
- **Kết quả CI:**
  - `scripts/check.sh`: "Test JVM: 4934 test, 0 lỗi. Ảnh screenshot: 272", "Cổng chất lượng: QUA".
  - `scripts/design-compare.sh export`: `exporting` 0.9%, 1.3%; `error` 2.5%, 2.7%.
  - `pr-check` 52107711648 xanh, một vòng.
  - `main-guard`: 52109497619 xanh (guard, ui-test).
- **Lệch so với plan:** Không có. Không tệp nào ngoài mục 3.2.
- **Việc còn lại:** lưu file vào thư viện (T-046), quyền Android 8, 9 (T-047).
- **Cần người xem:** các bước máy thật ở báo cáo phiên: thời gian xuất, rời app giữa chừng, máy hết chỗ, quảng cáo hiện khi đang xuất.
