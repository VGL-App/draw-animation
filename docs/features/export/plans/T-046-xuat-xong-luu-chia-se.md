---
ticket: T-046
title: Xuất xong: lưu vào thư viện, chia sẻ, mở
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 14.4M        # trung vị cỡ M của scripts/token-usage.py estimate (37 task)
blocking_points: [ads, analytics] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-046: XUẤT XONG: LƯU VÀO THƯ VIỆN, CHIA SẺ, MỞ

## 1. Tóm tắt

Xuất xong thì chép file vào thư viện máy (MediaStore), hiện trạng thái xong với "Share", "Open in Gallery", "Back to editor", thay cho "Coming soon" của T-045. Thêm vị trí `export_done_native`, `export_interstitial` và sự kiện `export_success`. Kiểm bằng test JVM với một thư viện giả và ảnh chuẩn; lưu thật chỉ thấy trên máy. Trên Android 8, 9 phần lưu cần quyền của T-047.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/export/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-5 | Tự lưu, sang trạng thái xong: ảnh khung đầu, dấu đã xong, "Saved to Gallery", "<đường dẫn> · <dung lượng>", ba nút | Trạng thái `Done`. Ảnh lấy từ `base.preview`, có watermark khi bật |
| KB-5 | MP4 ở "Movies/Frameloop/", GIF ở "Pictures/Frameloop/", chuỗi PNG ở "Pictures/Frameloop/<tên>/"; dòng kết quả của PNG ghi thư mục và tổng dung lượng | GIF trong suốt như GIF. Tên file theo mục 3.1 |
| KB-5 | Mở thư viện thì thấy file | `IS_PENDING` về 0 sau khi chép xong (Android 10 trở lên); `MediaScannerConnection` trên Android 8, 9 |
| KB-5 | "Share": bảng chia sẻ với file vừa xuất, mọi ảnh với PNG; đóng thì vẫn ở màn xong, không quảng cáo toàn màn hình | `rememberMarkLeavingApp()` chặn quảng cáo quay lại app, như màn Cài đặt |
| KB-5 | "Open in Gallery": mở file, với PNG thì ảnh đầu | `ACTION_VIEW`; không app nào mở được thì báo (câu hỏi 3) |
| KB-5 | "Back to editor", nút đóng, back của hệ thống: rời màn, có thể kèm quảng cáo toàn màn hình | Ba đường cùng đi qua một hàm |
| KB-5 | Trùng tên thì thêm " (2)", " (3)", không ghi đè | Với PNG, số nằm ở tên thư mục (câu hỏi 2) |
| KB-4, KB-7 | Hủy hay rời app lúc đang chép: không file nào trong thư viện | Xóa cả phần đã chép |
| KB-6 | Chép lỗi: trạng thái lỗi, thiếu chỗ thì nêu số MB, không file dở | Dùng chung cách xếp loại lỗi của T-045 |

Nút ghi "Back" khi mở từ màn Hoàn thành bài học là việc của T-053: chưa có lối vào đó.

Thiết kế tham chiếu: `features/export/design/README.md`, ảnh `ExportScreen_done_light`, `ExportScreen_done_dark`.

ADR liên quan: ADR-0001 (feature chỉ phụ thuộc core), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0045 (quảng cáo).

## 3. Giải pháp

### 3.1. Cách làm

**Lưu vào thư viện** (`GallerySaver`, trong `data/`):

```kotlin
interface GallerySaver {
    /** Copies [files] into the gallery. Cancelled or failed, it leaves nothing there. Throws only cancellation. */
    suspend fun save(project: Project, options: ExportOptions, files: ExportedFiles): GallerySaveResult
}

sealed interface GallerySaveResult {
    data class Saved(val export: SavedExport) : GallerySaveResult
    data class Failed(val reason: ExportFailure) : GallerySaveResult
}

/** [uris] in frame order; [path] is what the screen shows: the file, or the folder of a PNG sequence. */
data class SavedExport(val uris: List<Uri>, val mimeType: String, val path: String, val totalBytes: Long)
```

- `DefaultGallerySaver` lo tên, thứ tự, dọn dẹp và loại lỗi. Nó dùng một cổng nhỏ `GalleryStore` (tạo mục, mở luồng ghi, công bố, xóa, đọc lại tên, liệt kê tên đã có), có hai bản:
  - `MediaStoreGalleryStore`, Android 10 trở lên: `insert` với `RELATIVE_PATH`, `DISPLAY_NAME`, `MIME_TYPE`, `IS_PENDING = 1` vào `VOLUME_EXTERNAL_PRIMARY` (video cho MP4, ảnh cho phần còn lại). Công bố là đặt `IS_PENDING = 0`. App bị tắt giữa lúc chép thì mục còn chờ không hiện trong thư viện, và hệ thống tự xóa nó;
  - `LegacyGalleryStore`, Android 8, 9: ghi vào thư mục công cộng dưới tên tạm có dấu chấm đầu, công bố là đổi sang tên thật rồi gọi `MediaScannerConnection.scanFile` để có `content://`. Chưa có quyền thì mở file lỗi `IOException`, thành `Failed(Other)`; T-047 thêm quyền và hỏi trước khi xuất.
- **Chép hết rồi mới công bố:** với PNG, ảnh nào cũng chép xong mới công bố từng ảnh. Hủy hay lỗi ở bất cứ bước nào thì xóa mọi mục đã tạo, trong `NonCancellable`, ngoài mọi `withContext`, như `DefaultExportRunner`. Sau bước công bố cuối còn một `ensureActive()`; từ đó tới lúc trả về không có điểm dừng nào.
- `insert` trả `null`, `SecurityException`, `IllegalArgumentException`, `IllegalStateException` từ MediaStore đổi thành `IOException`.
- **Loại lỗi:** phần xếp loại của `DefaultExportRunner.reasonOf` chuyển nguyên sang một hàm `exportFailureOf(error, options, neededBytes, folder, freeBytes)` trong `ExportFailureReason.kt`, hai nơi cùng gọi. `DefaultExportRunner` vẫn đưa cỡ ước tính; `DefaultGallerySaver` đưa tổng cỡ file thật.
- **Tên:** tên dự án, thay `/ \ : * ? " < > |` và ký tự điều khiển bằng `_`, bỏ dấu chấm ở đầu và dấu chấm, khoảng trắng ở cuối; rỗng thì là `Frameloop`. Tên dự án dài tối đa 40 ký tự (`ProjectNames.MAX_NAME_LENGTH`), nên không vượt 255 byte.
  - Một file: `<tên>.mp4`, `<tên>.gif`; đã có thì `<tên> (2).mp4`, `<tên> (3).mp4`, lấy số nhỏ nhất còn trống.
  - PNG: thư mục `<tên>`, đã có ảnh trong đó thì `<tên> (2)`; ảnh là `<tên dự án>_001.png`, ba chữ số, nhiều hơn khi quá 999 khung.
  - So tên không phân biệt hoa thường, vì bộ nhớ chung của Android không phân biệt.
- Android 10 trở lên không cho app thấy file mà app khác, hay lần cài trước, đã tạo. Trùng với file đó thì MediaStore tự thêm " (1)", không ghi đè. Vì vậy `path` lấy từ `DISPLAY_NAME` đọc lại sau khi công bố, không lấy tên đã xin.

**`ExportViewModel`:** nhận thêm `GallerySaver`.

- `export()`: chạy `ExportRunner`; có `Done` thì gọi `saver.save(...)`, rồi `discard()` trong `finally` dù lưu xong, lỗi hay bị hủy. Lần gọi `discard()` ngay trong khối `withProgress` của T-045 bỏ đi. Hủy đúng lúc `withProgress` đang dừng ảnh khung làm mất kết quả `Done`: `finally` bao cả khối đó, và dấu "đã có file" đặt bên trong khối, nên file vẫn được xóa.
- `save` trả `Saved` thì đổi sang `ExportUiState.Done` **ngay**, không có điểm dừng nào ở giữa; `discard()` chạy sau. Đảo thứ tự thì một lần hủy đúng lúc đó để lại file trong thư viện mà màn đã về trạng thái chọn.
- Trong lúc chép, trạng thái vẫn là `Exporting` ở 100%, không có thời gian còn lại; "Cancel", back và rời app dùng đường có sẵn.
- `Saved`: ghi `export_success` (`format`, `frame_count` là số khung, `duration_ms` là thời lượng theo `ExportTimeline`), log "State: Done", đặt `savedState["exporting"] = false`.
- `Failed`: như lỗi xuất: `export_fail`, trạng thái `Error`. "Try again" làm lại từ 0%, vì file tạm đã xóa.
- Không còn luồng `finished` và "Coming soon"; bỏ chuỗi `export_coming_soon` ở hai ngôn ngữ.

**Trạng thái** `Done(base: Options, saved: SavedExport)`. App bị hệ thống tắt khi đang ở màn xong (ví dụ lúc đang chia sẻ) thì mở lại là trạng thái chọn; file đã nằm trong thư viện (câu hỏi 4). Xoay máy thì giữ nguyên, vì trạng thái ở ViewModel.

**`ExportRoute`:**

- Rời màn từ `Done` (nút đóng, "Back to editor", `BackHandler`) gọi một hàm `leaveDone()`: `rememberShowFullScreenAd(AdPlacement.EXPORT_INTERSTITIAL, onFinished)`, rồi `onClose` khi quảng cáo đóng, hoặc ngay khi không có quảng cáo. Theo mẫu `NewProjectRoute`: dấu "đang rời" giữ bằng `rememberSaveable`, activity dựng lại dưới quảng cáo thì rời ngay, không hiện quảng cáo lần hai; `onFinished` của bản composition đã rời không gọi gì; bấm hai lần chỉ rời một lần.
- Rời từ `Options`, `Error`, `Failed` như cũ, không có quảng cáo.
- "Share": `ACTION_SEND` (PNG nhiều ảnh: `ACTION_SEND_MULTIPLE`) với `content://` của thư viện, loại file, `ClipData` và `FLAG_GRANT_READ_URI_PERMISSION`, bọc trong `Intent.createChooser`. "Open in Gallery": `ACTION_VIEW` với `uris.first()`, cùng cờ quyền đọc. Hai hàm nằm ở `GalleryIntents.kt`, trả `false` khi không app nào nhận; gọi `rememberMarkLeavingApp()` chỉ sau khi mở thành công (G-03, cách 3).
- Bộ ảnh quá nhiều làm intent vượt giới hạn 1 MB của hệ thống: chỉ chia sẻ khi có tối đa 1000 ảnh, nhiều hơn thì mở thư viện ở ảnh đầu, vì không có cách chia sẻ cả thư mục (câu hỏi 5, số đo ở mục 4.1).
- Tham số composable mới, để test truyền bản giả: `doneNative` (mặc định `NativeAdSlot(AdPlacement.EXPORT_DONE_NATIVE, it)`), `leaveAd`, `onLeftApp`.
- `InContentPlacements` thêm `EXPORT_DONE_NATIVE`, vẫn là một danh sách cố định ở mọi trạng thái.

**Giao diện** (`ExportDoneContent.kt`), số đo ở `design/context/ExportScreen_done_*.md`:

- Thanh trên như trạng thái chọn. Phần giữa cuộn được, lề 24, cách nhau 12: ảnh khung đầu cao 142 dp giữ tỷ lệ dự án (dùng lại `ProjectPreview`), dấu đã xong 40 dp màu `primary`, "Saved to Gallery" (`headlineSmall`), dòng đường dẫn và dung lượng (`bodyMedium`, `onSurfaceVariant`, căn giữa, xuống dòng khi dài), rồi native medium.
- Ghim đáy, lề ngang 16, cách nhau 8, cách phần cuộn 24 dp: "Share" (`PrimaryButton`, icon `Icons.Rounded.Share`), "Open in Gallery" (`FilledTonalButton`, `surfaceContainerHigh`/`onSurface`, bo góc như `PrimaryButton`), "Back to editor" (nút chữ `PlainButton` có sẵn, chuyển sang `internal`).
- Cửa sổ thấp (dưới 480 dp, ví dụ xoay ngang): chỉ "Share" ghim đáy; hai nút kia ở cuối phần cuộn, dưới quảng cáo 24 dp. Ghim cả ba thì chỉ còn khoảng 100 dp cho nội dung.
- Dung lượng bằng `Formatter.formatShortFileSize`.
- Icon: `Icons.Rounded.PhotoLibrary` không có trong bộ icon lõi mà module dùng, và `Icons.Rounded.CheckCircle` là bản tô kín, khác thiết kế; hai icon này là tệp vector riêng, vẽ theo Material Symbols (Rounded, không tô).
- `testTag` mới: `export_done`, `export_share`, `export_open_gallery`, `export_done_back`, `export_done_native`.

**Chữ mới** (tiếng Anh, tiếng Việt): "Saved to Gallery" ("Đã lưu vào Thư viện"), "%1$s · %2$s" (không dịch), "Share" ("Chia sẻ"), "Open in Gallery" ("Mở trong Thư viện"), "No app on this phone can open this file." ("Máy không có ứng dụng nào mở được file này."; câu hỏi 3). "Back to editor" dùng lại `export_back_to_editor`.

**Log** (thẻ `Export`): "State: Done (<số file>)", "Save to gallery failed: <tên loại lỗi>", "Share opened", "Open in gallery opened" hay "... no app". Không ghi tên dự án, đường dẫn hay `content://`.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/GallerySaver.kt` | `GallerySaver`, `GallerySaveResult`, `SavedExport` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/DefaultGallerySaver.kt` | Chép, công bố, dọn, loại lỗi |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/GalleryNames.kt` | Tên file, tên thư mục, số khi trùng; hàm thuần |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/GalleryStore.kt` | Cổng `GalleryStore`, `MediaStoreGalleryStore`, `LegacyGalleryStore` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/ExportFailureReason.kt` | `exportFailureOf`, chuyển từ `DefaultExportRunner` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/GalleryIntents.kt` | Chia sẻ, mở trong thư viện |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportDoneContent.kt` | Nội dung và nút của trạng thái xong |
| Tạo | `feature/export/src/main/res/drawable/ic_export_check_circle.xml` | Icon đã xong |
| Tạo | `feature/export/src/main/res/drawable/ic_export_photo_library.xml` | Icon thư viện |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/DefaultExportRunner.kt` | Gọi `exportFailureOf` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportUiState.kt` | `Done`, `choices`, `withChoices` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportViewModel.kt` | Lưu, `export_success`, bỏ `finished` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportScreen.kt` | Trạng thái xong, rời màn có quảng cáo, chia sẻ, mở |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportProgressContent.kt` | `PlainButton` thành `internal` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/di/ExportEncodingModule.kt` | Cung cấp `GallerySaver`, chọn `GalleryStore` theo phiên bản Android |
| Sửa | `feature/export/src/main/res/values/strings.xml` | Chữ mới, bỏ `export_coming_soon` |
| Sửa | `feature/export/src/main/res/values-vi/strings.xml` | Bản tiếng Việt |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/DefaultGallerySaverTest.kt` | Test chép, dọn, lỗi, trên cổng giả |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/GalleryStoreTest.kt` | Test hai bản cổng |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/GalleryNamesTest.kt` | Test tên |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/GalleryIntentsTest.kt` | Test intent |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportDoneScreenTest.kt` | Test trạng thái xong |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportViewModelTest.kt` | Test lưu, hủy lúc lưu, sự kiện |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportRouteTest.kt` | Test rời màn, quảng cáo, chia sẻ, mở |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportScreenScreenshotTest.kt` | Ảnh trạng thái xong |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/Fakes.kt` | `FakeGallerySaver`, `doneState()`, native giả |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_done_light.png` | Ảnh chuẩn |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_done_dark.png` | Ảnh chuẩn |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_done_small.png` | Ảnh chuẩn khung thấp |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_done_unfolded.png` | Ảnh chuẩn máy gập mở |
| Tạo | `feature/export/src/test/screenshots/ExportScreen_done_landscape.png` | Ảnh chuẩn xoay ngang |
| Sửa | `docs/features/export/design/review/summary.md` | `scripts/design-compare.sh export` sinh |
| Tạo | `docs/features/export/design/review/ExportScreen_done_light_compare.png` | Ảnh so sánh, script sinh |
| Tạo | `docs/features/export/design/review/ExportScreen_done_dark_compare.png` | Ảnh so sánh, script sinh |

Các file khác chỉ nhắc tên `summary.md` (`.github/workflows/device-session.yml`, `scripts/design-compare/DesignCompare.java`, `scripts/device-session.sh`, `scripts/tests/run.sh`) không bị ảnh hưởng: plan chỉ đổi số đo trong bản của `export`.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có. Cờ xuất chỉ chặn lối vào ở màn vẽ (KB-10).
- Quảng cáo: gọi hai vị trí đã có trong `AdPlacement` và spec mục 5: `EXPORT_DONE_NATIVE`, `EXPORT_INTERSTITIAL`; mặc định tắt.
- Sự kiện phân tích: `export_success` (`format`, `frame_count`, `duration_ms`), theo spec mục 6.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. Android 10 trở lên không cần quyền để ghi file của app vào MediaStore; quyền lưu trên Android 8, 9 là T-047 (KB-8). Chia sẻ và mở dùng `content://` của MediaStore kèm quyền đọc tạm, không cần `FileProvider`.
- **Thư viện và SDK:** Không thêm. `MediaStore`, `MediaScannerConnection`, `Formatter` thuộc Android; `FilledTonalButton`, `Icons.Rounded.Share` đã có trên classpath của module (mục 4.1).

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Xuất xong thì xóa file, về trạng thái chọn, báo "Coming soon" | Lưu vào thư viện rồi sang trạng thái xong | `ExportRouteTest.done_showsComingSoon` | Viết lại tại chỗ thành `done_showsSaved`: bấm nút thì runner được gọi một lần và chưa thấy "Saved to Gallery"; runner xong mà bản lưu giả chưa trả thì vẫn đang xuất; lưu xong thì thấy "Saved to Gallery", nút xuất không còn, `discard` gọi thêm đúng một lần, `closeCalls` là 0 |
| Kết quả `Done` tới sau khi hủy thì `discard` được gọi thêm một lần | Như cũ, và không gọi bản lưu | `ExportViewModelTest.cancelled_lateResultIgnored` | Giữ mọi câu; thêm câu: bản lưu giả không được gọi |
| `ExportViewModel` nhận sáu tham số | Thêm `GallerySaver` | Mọi test của `ExportViewModelTest`, `ExportRouteTest` | Giữ mọi câu khẳng định; chỉ thêm bản giả ở chỗ dựng |
| Loại lỗi xét trong `DefaultExportRunner` | Chuyển sang `exportFailureOf`, cùng kết quả | `DefaultExportRunnerTest.lowStorage_byErrno`, `DefaultExportRunnerTest.lowStorage_byFreeSpace`, `DefaultExportRunnerTest.rootGone_spaceOfItsParent`, `DefaultExportRunnerTest.outOfMemory_isOther`, `DefaultExportRunnerTest.sizeNotSupported_only1080p` | Giữ |
| Log của một lượt xuất | Thêm dòng của phần lưu | `ExportViewModelTest.logs_neverHoldProjectNameOrId` | Giữ; lượt chạy trong test đi hết tới trạng thái xong |
| Back của hệ thống để cho vỏ app, trừ khi đang xuất | Trạng thái xong cũng bắt back để hiện quảng cáo | `ExportRouteTest.back_whileExporting_cancels`, `ExportRouteTest.error_backToEditor_closes` | Giữ: hai test này không tới trạng thái xong |
| `ExportScreen` có năm trạng thái | Thêm một trạng thái, tham số mới có giá trị mặc định | `ExportScreenTest.summary_showsProject`, `ExportProgressScreenTest.ad_neverCloseToCancel` và các test giao diện khác của module | Giữ, không ảnh cũ nào đổi |

Các test khác mà `scripts/existing-tests.py` liệt kê (`AdPlacementTest`, `LoadingScreenTest`, `EditorEffectsSheetTest`, `LessonsScreenTest`...) chỉ trùng tên `format`, `open`, `Failed`, `Error`.

## 4. Kiểm thử

Bản giả: `FakeGallerySaver` giữ lượt lưu tới khi test cho xong và ghi lại số lần gọi, số lần bị hủy. `DefaultGallerySaverTest` dùng một `GalleryStore` giả trong bộ nhớ, có thể lỗi ở lần thứ n của từng thao tác và chờ ở một thao tác. `GalleryStoreTest` đăng ký một `ContentProvider` giả ở `MediaStore.AUTHORITY` bằng `Robolectric.buildContentProvider` (đã thử, mục 4.1); bản Android 8, 9 nhận thư mục gốc và hàm quét từ ngoài, nên chạy được ở SDK 35 của test.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-5: tự lưu, sang trạng thái xong | Unit test | `ExportViewModelTest.done_savesThenShows`: runner xong thì bản lưu nhận đúng file, dự án, tùy chọn; chưa trả thì vẫn `Exporting`; trả rồi thì `Done` với đúng `SavedExport`, `discard` gọi thêm một lần |
| KB-5: nơi lưu theo định dạng | Unit test | `DefaultGallerySaverTest.folders_byFormat`: bốn định dạng, thư mục, loại file, video hay ảnh, nội dung byte bằng file gốc |
| KB-5: chuỗi PNG | Unit test | `DefaultGallerySaverTest.png_folderAndNumbers`: 3 khung: `<tên>_001.png` tới `_003.png` đúng thứ tự khung, `path` là thư mục, `totalBytes` là tổng |
| KB-5: trùng tên | Unit test | `GalleryNamesTest`: chưa có thì không thêm số; có 1 thì " (2)"; có tên gốc và " (3)" thì " (2)"; khác hoa thường vẫn là trùng; `DefaultGallerySaverTest.sameName_oldFileKept`: file cũ còn nguyên byte; `path_isTheNameGiven`: cổng giả đổi tên thành " (1)" thì `path` theo tên đó |
| KB-5: tên lạ | Unit test | `GalleryNamesTest`: `a/b:c`, `...`, chỉ khoảng trắng, tiếng Việt có dấu và emoji giữ nguyên, 40 emoji không quá 255 byte |
| KB-5: thấy trong thư viện | Unit test | `GalleryStoreTest.mediaStore_pendingUntilPublished`: `IS_PENDING` là 1 khi đang chép, 0 sau khi công bố; `legacy_hiddenUntilPublished`: trước khi công bố chỉ có tên bắt đầu bằng dấu chấm, sau đó có tên thật và hàm quét nhận đúng đường dẫn |
| KB-4, KB-7: hủy lúc đang chép | Unit test | `DefaultGallerySaverTest.cancel_leavesNothing`: hủy khi đang chép ảnh 2 của 3, khi đang công bố ảnh 2 của 3, và ngay sau lần công bố cuối: không còn mục nào; đối chứng: không hủy thì còn 3; `ExportViewModelTest.cancelWhileSaving_backToOptions` cho "Cancel" và rời app: bản lưu bị hủy, `Options`, không có `export_success`, `discard` được gọi |
| KB-6: chép lỗi | Unit test | `DefaultGallerySaverTest.fails_leavesNothing`: tạo mục trả `null`, ghi lỗi, công bố lỗi; `lowStorage_whenSaving`: `ENOSPC` thì `LowStorage`, đủ chỗ thì `Other`; `ExportViewModelTest.saveFails_error`: `Error`, một `export_fail`, thử lại thì chạy lại từ 0 khung |
| Sự kiện | Unit test | `ExportViewModelTest.success_event`: 48 khung ở 12 fps thì `frame_count` 48, `duration_ms` 4000; dự án có khung giữ lâu thì `duration_ms` theo số lần giữ, `frame_count` theo số khung; không ghi khi hủy hay lỗi |
| KB-5: "Share" | Unit test | `GalleryIntentsTest.share_one`, `share_many`: hành động, loại, mọi `content://` theo thứ tự, cờ quyền đọc, `ClipData` đủ mục; `share_tooMany_opensFirst`: 1001 ảnh |
| KB-5: "Open in Gallery" | Unit test | `GalleryIntentsTest.open_first`; `open_noApp_false` với `checkActivities(true)` |
| KB-5: chia sẻ xong vẫn ở màn xong, không quảng cáo | Compose UI test | `ExportRouteTest.share_staysOnDone`: `onLeftApp` gọi một lần sau khi mở được, activity về `CREATED` rồi `RESUMED` thì vẫn `Done`, không có quảng cáo rời màn; `open_noApp_message`: có thông báo, `onLeftApp` không được gọi |
| KB-5: rời màn | Compose UI test | `ExportRouteTest.leaveDone_adThenClose`: nút "Back to editor", nút đóng, back của hệ thống: quảng cáo giả gọi một lần, `closeCalls` là 0 tới khi quảng cáo đóng, rồi là 1; bấm hai lần vẫn 1; `leaveDone_noAd_closesAtOnce`; `leaveDone_recreatedUnderAd_closesOnce`; đối chứng: rời từ trạng thái chọn thì quảng cáo không được gọi |
| Xoay máy ở màn xong | Compose UI test | `ExportRouteTest.recreate_keepsDone` |
| Giao diện trạng thái xong | Compose UI test | `ExportDoneScreenTest.texts_andButtons`: "Movies/Frameloop/Bouncing ball.mp4 · 2.4 MB" với 2 400 000 byte, ba nút cao ít nhất 48 dp; `ad_farFromButtons`: cách nút ít nhất 24 dp ở 411 × 891, 360 × 640, 640 × 360, kể cả khi đã cuộn hết; `adOff_noSpace`; màu chữ "Back to editor" và "Open in Gallery" đo trên ảnh vẽ ra |
| KB-9: màn thấp, chữ lớn | Compose UI test | `ExportDoneScreenTest.share_visibleWithoutScrolling` ở 360 × 640 và 640 × 360; `smallScreen_largeText_everythingReachable`: cỡ chữ 2.0, tên dự án 40 ký tự, mọi nút tới được, chữ không bị cắt |
| Đúng thiết kế | Screenshot test, ảnh so sánh `scripts/design-compare.sh export` | `ExportScreen_done_light`, `ExportScreen_done_dark` |
| KB-9: màn thấp, máy gập | Screenshot test | `ExportScreen_done_small.png` (khung `w360dp-h640dp-xxhdpi`), `ExportScreen_done_unfolded.png` (khung `w673dp-h841dp-xxhdpi`), `ExportScreen_done_landscape.png` (khung `w640dp-h360dp-xxhdpi`) |
| Ảnh thiết kế của ticket khác (T-042, T-045): `ExportScreen_options_light`, `ExportScreen_options_dark`, `ExportScreen_exporting_light`, `ExportScreen_exporting_dark`, `ExportScreen_error_light`, `ExportScreen_error_dark` | Screenshot test | Đã có, không đổi |
| File thật trong thư viện, bốn định dạng, tên trùng | Kiểm tra thủ công (máy thật: khác, `MediaStore` thật không có trong test JVM) | Android 10 trở lên: xuất mỗi định dạng hai lần, mở app thư viện của máy, xem file và tên " (2)" |
| "Share" và "Open in Gallery" với app thật | Kiểm tra thủ công (máy thật: khác, cần app nhắn tin và app thư viện) | Chia sẻ MP4 và chuỗi 48 ảnh PNG sang một app nhắn tin; mở từng loại trong thư viện |

**Ngoại lệ viết test trước:** dòng nối ở `ExportEncodingModule` (trình biên dịch và Hilt kiểm).

### 4.1. Chạy thử

- **Đã chạy thử:** 2026-12-27, phiên cloud, test tạm `GalleryTrialTest` (4 test, không commit) trong `:feature:export` trên `origin/main` `34eadb7`. Chưa viết code của plan.
- **Lệnh:** `./gradlew :feature:export:testDebugUnitTest --tests '*GalleryTrialTest'`: qua. `scripts/check.sh` với test tạm: chưa chạy xong lúc ghi dòng này.
- **Kết quả:**
  - `ContentProvider` giả ở `MediaStore.AUTHORITY` chạy được với `ContentResolver` thật của Robolectric SDK 35: `insert`, `openOutputStream`, `query`, `update` `IS_PENDING`, `delete`;
  - `Formatter.formatShortFileSize` cho "2.4 MB" với 2 400 000 byte, đúng chữ của thiết kế; 12 345 byte là "12 kB";
  - `ACTION_SEND_MULTIPLE` với `ClipData` cho 100, 1000, 3000 ảnh nặng 33 KB, 328 KB, 984 KB. Giới hạn của hệ thống khoảng 1 MB, dùng chung cho mọi lời gọi đang chạy, nên chọn trần 1000;
  - `startActivity` ném `ActivityNotFoundException` khi bật `checkActivities(true)`;
  - `Icons.Rounded.Share`, `CheckCircle`, `FilledTonalButton` có trên classpath; `Icons.Rounded.PhotoLibrary` không có (lỗi biên dịch), nên plan dùng tệp vector.
- **Chưa chứng minh được:** hành vi của `MediaStore` thật (tự đổi tên khi trùng, xóa mục còn chờ), quét file trên Android 8, 9, app thật nhận nhiều ảnh cùng lúc. Các điểm này kiểm trên máy (mục 4).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (gọi hai vị trí quảng cáo mới trong luồng), 4 (sự kiện `export_success`). Cả hai đã có trong spec `confirmed`.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Nhiều phần của `:feature:export`, không chạm module khác |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế đã duyệt; sáu câu hỏi nhỏ ở mục 8 |
| C. Khả năng kiểm chứng tự động | 3 | Thư viện thật, app nhận chia sẻ và phiên bản Android chỉ thấy trên máy |
| D. Ảnh hưởng chéo | 1 | T-047 sửa tiếp luồng xuất |
| E. Độ mới của kỹ thuật | 2 | `MediaStore` và chia sẻ file lần đầu dùng trong dự án |
| **Tổng** | 9 | **Mức: Cao** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: Không có module core nào.
- **T-047** hỏi quyền trước `onExport()` trên Android 8, 9. Tới lúc đó, xuất trên các máy này làm xong file rồi báo lỗi chung. Nên chạy T-046 và T-047 trong cùng một đợt.
- **T-053** mở màn Xuất từ màn Hoàn thành bài học và đổi chữ nút rời màn thành "Back".
- `ExportSizeEstimate` đã tính cả bản chép vào thư viện (T-045), nên không đổi.
- Đề xuất thứ tự chạy: trước T-047.

## 7. Điều kiện dừng riêng

- Phải thêm quyền, `FileProvider` hay sửa `AndroidManifest.xml` thì dừng.
- Phải sửa `:core:ads` thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Trên Android 8, 9, trước khi có T-047, app làm gì khi xuất xong?** Chưa có quyền nên không lưu được.
   - Đề xuất của AI: báo lỗi chung và xóa file; chỉ bản staging thấy, và duyệt T-046, T-047 trong cùng một đợt để khoảng này chỉ dài một task.
2. **Chuỗi PNG trùng tên thì số " (2)" nằm ở đâu?** Spec chỉ nói "file mới thêm (2)".
   - Đề xuất của AI: ở tên thư mục, "Pictures/Frameloop/Bouncing ball (2)/Bouncing ball_001.png", để hai lần xuất không trộn ảnh trong một thư mục.
3. **Không app nào mở được file khi bấm "Open in Gallery" thì báo gì?** Spec và thiết kế không có chữ cho trường hợp này.
   - Đề xuất của AI: thông báo ngắn "No app on this phone can open this file." Câu này cần thêm vào spec khi duyệt.
4. **App bị hệ thống tắt khi đang ở màn xong (hay gặp lúc đang chia sẻ sang app khác) thì mở lại thấy gì?**
   - Đề xuất của AI: trạng thái chọn; file đã nằm trong thư viện. Phương án khác: lưu lại đường dẫn để dựng lại màn xong, thêm khoảng một test và vài dòng.
5. **Chuỗi PNG hơn 1000 ảnh thì "Share" làm gì?** Hệ thống giới hạn dữ liệu của một lần chia sẻ khoảng 1 MB.
   - Đề xuất của AI: mở ảnh đầu trong thư viện để người dùng tự chọn. 1000 khung ở 12 fps là khoảng 83 giây hoạt hình, nên rất hiếm.
6. **Trùng tên với file mà app không thấy** (tạo bởi app khác, hay bởi lần cài trước): Android tự thêm " (1)" thay vì " (2)". Chấp nhận không?
   - Đề xuất của AI: chấp nhận; file cũ vẫn không bị ghi đè, và màn xong ghi đúng tên thật. Muốn biết trước thì phải xin quyền đọc ảnh và video.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện
