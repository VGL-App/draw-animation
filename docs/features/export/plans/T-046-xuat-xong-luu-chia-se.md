---
ticket: T-046
title: Xuất xong: lưu vào thư viện, chia sẻ, mở
status: done                 # draft | approved | stopped | done
version: 3                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 14.4M        # trung vị cỡ M của scripts/token-usage.py estimate (37 task)
blocking_points: [ads, analytics] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer: Nhật         # bắt buộc khi risk_level là high
approved_at: 2026-12-28
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-046: XUẤT XONG: LƯU VÀO THƯ VIỆN, CHIA SẺ, MỞ

## 1. Tóm tắt

Xuất xong thì chép file vào thư viện máy (MediaStore), hiện trạng thái xong với "Share", "Open in Gallery", "Back to editor", thay cho "Coming soon" của T-045. Thêm vị trí `export_done_native`, `export_interstitial` và sự kiện `export_success`. Kiểm bằng test JVM với một thư viện giả và ảnh chuẩn; lưu thật chỉ thấy trên máy. Trên Android 8, 9 phần lưu cần quyền của T-047.

**Phiên bản 3** sửa hai điều thấy khi thử trên Xiaomi 4 GB RAM: "Open in Gallery" mở video trong trình nghe nhạc, và mở thư viện làm hệ thống tắt app nên mất màn xong (câu hỏi 8, 9).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/export/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-5 | Tự lưu, sang trạng thái xong: ảnh khung đầu, dấu đã xong, "Saved to Gallery", "<đường dẫn> · <dung lượng>", ba nút | Trạng thái `Done`. Ảnh lấy từ `base.preview`, có watermark khi bật |
| KB-5 | MP4 ở "Movies/Frameloop/", GIF ở "Pictures/Frameloop/", chuỗi PNG ở "Pictures/Frameloop/<tên>/"; dòng kết quả của PNG ghi thư mục và tổng dung lượng | GIF trong suốt như GIF. Tên file theo mục 3.1 |
| KB-5 | Mở thư viện thì thấy file | `IS_PENDING` về 0 sau khi chép xong (Android 10 trở lên); `MediaScannerConnection` trên Android 8, 9 |
| KB-5 | "Share": bảng chia sẻ với file vừa xuất, mọi ảnh với PNG; đóng thì vẫn ở màn xong, không quảng cáo toàn màn hình | `rememberMarkLeavingApp()` chặn quảng cáo quay lại app, như màn Cài đặt |
| KB-5 | "Open in Gallery" (app thư viện trước, câu hỏi 8): mở file, với PNG thì ảnh đầu | `ACTION_VIEW`; không app nào mở được thì báo (câu hỏi 3) |
| KB-5 | Hệ thống tắt app lúc ở màn xong thì mở lại vẫn thấy màn xong (câu hỏi 9) | Giữ kết quả trong `SavedStateHandle` |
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

- `DefaultGallerySaver` lo tên, thứ tự, dọn dẹp và loại lỗi. Nó dùng một cổng nhỏ `GalleryStore` (tạo mục, mở luồng ghi, công bố, xóa, đọc lại tên, liệt kê tên đã có, hỏi một đường dẫn đã có chưa), có hai bản:
  - `MediaStoreGalleryStore`, Android 10 trở lên: `insert` với `RELATIVE_PATH`, `DISPLAY_NAME`, `MIME_TYPE`, `IS_PENDING = 1` vào `VOLUME_EXTERNAL_PRIMARY` (video cho MP4, ảnh cho phần còn lại). Công bố là đặt `IS_PENDING = 0`. App bị tắt giữa lúc chép thì mục còn chờ không hiện trong thư viện, và hệ thống tự xóa nó sau khoảng một tuần;
  - `LegacyGalleryStore`, Android 8, 9: ghi vào thư mục công cộng dưới tên tạm `.frameloop-<uuid>`, công bố là đổi sang tên thật rồi quét để có `content://`:
    - đổi tên bằng `Files.move` không kèm `REPLACE_EXISTING`, vì `File.renameTo` ghi đè file trùng tên;
    - `MediaScannerConnection.scanFile` trả `null` hay không trả lời sau 10 giây thì ném `IOException`, để màn không đứng mãi ở 100%;
    - xóa mục đã quét qua `contentResolver.delete(uri)`, để thư viện không còn dòng trỏ tới file đã mất; chưa có `Uri` thì xóa file rồi quét lại đường dẫn đó;
    - app bị tắt giữa lúc chép thì file tạm nằm lại: đầu mỗi lần lưu xóa mọi file `.frameloop-*` trong thư mục đích;
    - xóa dòng trong thư viện bị lỗi thì vẫn xóa file;
    - chưa có quyền thì mở file lỗi `IOException`, thành `Failed(Other)`; T-047 thêm quyền và hỏi trước khi xuất.
- **Chép hết rồi mới công bố:** với PNG, ảnh nào cũng chép xong mới công bố từng ảnh. Hủy hay lỗi ở bất cứ bước nào thì xóa mọi mục đã tạo, trong `NonCancellable`, ngoài mọi `withContext`, như `DefaultExportRunner`. Sau bước công bố cuối còn một `ensureActive()`; từ đó tới lúc trả về không có điểm dừng nào.
- `Uri` được thêm vào danh sách cần xóa ngay sau `insert`, trong cùng khối, không có điểm dừng ở giữa: `withContext` bị hủy thì bỏ kết quả của nó. Xóa một mục bị lỗi thì vẫn xóa tiếp các mục còn lại. Vòng chép gọi `ensureActive()` ở mỗi khối đọc.
- `openOutputStream` trả `null`, `update` khi công bố trả khác 1, hay đọc lại tên không có dòng nào thì ném `IOException`: `ContentResolver` không ném lỗi trong các trường hợp này, và màn sẽ báo "Saved to Gallery" khi chưa lưu.
- `insert` trả `null`, `SecurityException`, `IllegalArgumentException`, `IllegalStateException`, `SQLException` từ MediaStore đổi thành `IOException`; `SQLiteFullException` tính là hết bộ nhớ.
- **Loại lỗi:** phần xếp loại của `DefaultExportRunner.reasonOf` chuyển sang một hàm (thêm `SQLiteFullException`) `exportFailureOf(error, options, neededBytes, folder, freeBytes)` trong `ExportFailureReason.kt`, hai nơi cùng gọi. `DefaultExportRunner` vẫn đưa cỡ ước tính; `DefaultGallerySaver` đưa tổng cỡ file thật. Chỗ trống của phần lưu đo ở thư mục cache của app, sau khi đã xóa các mục trong thư viện: thư mục công cộng không đọc được thì cho 0, và lỗi thiếu quyền sẽ bị báo nhầm là hết bộ nhớ. Thư mục cache cùng phân vùng với bộ nhớ chung trên hầu hết máy.
- **Tên:** tên dự án, thay `/ \ : * ? " < > |` và ký tự điều khiển bằng `_`, bỏ dấu chấm ở đầu và dấu chấm, khoảng trắng ở cuối; rỗng thì là `Frameloop`. Tên dự án dài tối đa 40 ký tự (`ProjectNames.MAX_NAME_LENGTH`), nên không vượt 255 byte.
  - Một file: `<tên>.mp4`, `<tên>.gif`; đã có thì `<tên> (2).mp4`, `<tên> (3).mp4`, lấy số nhỏ nhất còn trống.
  - PNG: thư mục `<tên>`, đã có ảnh trong đó thì `<tên> (2)`; ảnh là `<tên dự án>_001.png`, ba chữ số, nhiều hơn khi quá 999 khung.
  - So tên không phân biệt hoa thường, vì bộ nhớ chung của Android không phân biệt. So trong Kotlin, không dùng `LIKE`: `_` và `%` trong tên dự án là ký tự đại diện ở đó.
- **Trùng với file app không thấy** (của app khác, hay của lần cài trước): MediaStore không liệt kê file đó, và tự đổi tên file mới thành " (1)". Đo trên máy ảo: Android 10 đổi ngay lúc `insert`; Android 11 trở lên chỉ đổi lúc công bố, vì mục đang chờ mang tên `.pending-…`. Vì vậy:
  - trước khi dùng một tên thì hỏi `File.exists()` ở đường dẫn thật: Android 11 trở lên trả lời đúng cả với file của app khác. Có rồi thì sang số kế. Thư mục PNG rỗng thì xóa và không tính là đã có: MediaStore xóa ảnh mà để lại thư mục, nên không xóa thì hủy một lần là lần sau thành " (2)" oan. `File.delete()` tự từ chối khi thư mục còn file, kể cả file app không thấy;
  - sau khi tạo và sau khi công bố thì đọc lại `DISPLAY_NAME`; một file bất kỳ khác tên đã xin thì xóa cả bộ và chép lại với số kế, để hai chuỗi PNG không trộn trong một thư mục;
  - tối đa 100 số cho một tên, và tối đa 5 lần chép; ở số cuối hay sau 5 lần chép thì nhận tên mà MediaStore đặt, và `path` lấy theo tên đọc lại. File mang tên lạ vẫn hơn là không có file.

**`ExportViewModel`:** nhận thêm `GallerySaver`.

- `export()`: chạy `ExportRunner`; có `Done` thì gọi `saver.save(...)`, rồi `discard()` trong `finally` dù lưu xong, lỗi hay bị hủy. Lần gọi `discard()` ngay trong khối `withProgress` của T-045 bỏ đi. Hủy đúng lúc `withProgress` đang dừng ảnh khung làm mất kết quả `Done`: `finally` bao cả khối đó, và dấu "đã có file" đặt bên trong khối, nên file vẫn được xóa.
- **Mỗi lúc một lượt:** cả thân `export()` (xuất, lưu, đổi trạng thái, `discard()`) chạy trong `ExportRunner.turn`, một `Mutex` dùng chung cho cả app (runner là `@Singleton`). Không đặt ở ViewModel: đóng màn lúc đang chép rồi mở lại thì ViewModel mới cũng phải chờ lượt cũ dọn xong. Hủy lúc đang chép rồi bấm xuất lại ngay: lượt mới hiện `Exporting` 0% ngay, nhưng chỉ gọi runner khi lượt trước đã dọn xong thư viện và file tạm. Không có `Mutex` này thì `discard()` của lượt cũ, xếp hàng sau lượt mới ở `Mutex` của runner, xóa file của lượt mới đúng lúc nó bắt đầu chép, và lượt mới thấy tên của lượt cũ chưa xóa nên thêm " (2)" oan. Không dùng `previousJob.join()`: lượt giữa bị hủy khi đang chờ thì lượt thứ ba không còn chờ lượt đầu.
- `save` trả `Saved` thì đổi sang `ExportUiState.Done` **ngay**, không có điểm dừng nào ở giữa; `discard()` chạy sau. Đảo thứ tự thì một lần hủy đúng lúc đó để lại file trong thư viện mà màn đã về trạng thái chọn.
- Trong lúc chép, trạng thái vẫn là `Exporting` ở 100%, không có thời gian còn lại; "Cancel", back và rời app dùng đường có sẵn.
- `Saved`: ghi `export_success` (`format`, `frame_count` là số khung, `duration_ms` là thời lượng theo `ExportTimeline`), log "State: Done", đặt `savedState["exporting"] = false`.
- `Failed`: như lỗi xuất: `export_fail`, trạng thái `Error`. "Try again" làm lại từ 0%, vì file tạm đã xóa.
- Không còn luồng `finished` và "Coming soon"; bỏ chuỗi `export_coming_soon` ở hai ngôn ngữ.

**Trạng thái** `Done(base: Options, saved: SavedExport)`. App bị hệ thống tắt khi đang ở màn xong thì mở lại vẫn là màn xong (câu hỏi 9, thay câu hỏi 4): `showDone` ghi `SavedExport` vào `SavedStateHandle` (`done_uris`, `done_mime_type`, `done_bytes`, `done_path`), `open()` đọc lại, không ghi `export_success` lần nữa. Giữ tối đa 501 `Uri`: trên 500 ảnh thì chỉ mở ảnh đầu, số 501 đủ để biết là quá nhiều. Màn xong chỉ rời được cùng màn Xuất, nên lần mở sau không còn dấu này. Xoay máy thì giữ nguyên, vì trạng thái ở ViewModel.

**`ExportRoute`:**

- Rời màn từ `Done` (nút đóng, "Back to editor", `BackHandler`) gọi một hàm `leaveDone()`: `rememberShowFullScreenAd(AdPlacement.EXPORT_INTERSTITIAL, onFinished)`, rồi `onClose` khi quảng cáo đóng, hoặc ngay khi không có quảng cáo. Theo mẫu `NewProjectRoute`: dấu "đang rời" giữ bằng `rememberSaveable`, activity dựng lại dưới quảng cáo thì rời ngay, không hiện quảng cáo lần hai; `onFinished` của bản composition đã rời không gọi gì; bấm hai lần chỉ rời một lần.
- Rời từ `Options`, `Error`, `Failed` như cũ, không có quảng cáo.
- "Share": `ACTION_SEND` (PNG nhiều ảnh: `ACTION_SEND_MULTIPLE`) với `content://` của thư viện, loại file, `ClipData` và `FLAG_GRANT_READ_URI_PERMISSION`, bọc trong `Intent.createChooser`. "Open in Gallery": `ACTION_VIEW` với `uris.first()`, cùng cờ quyền đọc, gửi lần lượt tới các app khai `CATEGORY_APP_GALLERY` (app thư viện mặc định của người dùng trước), không app nào mở được thì để hệ thống chọn (câu hỏi 8). Android 11 trở lên cần khai `<queries>` cho `MAIN` + `APP_GALLERY` ở manifest của module; đây không phải quyền. Hai hàm nằm ở `GalleryIntents.kt`, trả `OpenResult`: `OPENED`, `NO_APP` (không app nào nhận), `FILE_GONE` (`SecurityException`: người dùng đã xóa file trong thư viện rồi quay lại màn xong; không bắt thì app dừng đột ngột). Hai loại sau có thông báo ngắn. Gọi `rememberMarkLeavingApp()` chỉ sau khi mở thành công (G-03, cách 3).
- Bộ ảnh quá nhiều làm intent vượt giới hạn dữ liệu của hệ thống: chỉ chia sẻ khi có tối đa 500 ảnh, nhiều hơn thì mở ảnh đầu trong thư viện, vì không có cách chia sẻ cả thư mục (câu hỏi 5, số đo ở mục 4.1). `startActivity` ném lỗi có nguyên nhân `TransactionTooLargeException` thì cũng mở ảnh đầu.
- Tham số composable mới, để test truyền bản giả: `doneNative` (mặc định `NativeAdSlot(AdPlacement.EXPORT_DONE_NATIVE, it, keepSpaceWhenEmpty = true)`, như `NewProjectRoute`, để nút dưới quảng cáo không nhảy khi nạp lỗi), `leaveAd`, `onLeftApp`.
- `InContentPlacements` thêm `EXPORT_DONE_NATIVE`, vẫn là một danh sách cố định ở mọi trạng thái.

**Giao diện** (`ExportDoneContent.kt`), số đo ở `design/context/ExportScreen_done_*.md`:

- Thanh trên như trạng thái chọn. Phần giữa cuộn được, lề 24, cách nhau 12: ảnh khung đầu cao 142 dp giữ tỷ lệ dự án (dùng lại `ProjectPreview`), dấu đã xong 40 dp màu `primary`, "Saved to Gallery" (`headlineSmall`), dòng đường dẫn và dung lượng (`bodyMedium`, `onSurfaceVariant`, căn giữa, xuống dòng khi dài), rồi native medium.
- Ghim đáy, lề ngang 16, cách nhau 8, cách phần cuộn 24 dp: "Share" (`PrimaryButton`, icon `Icons.Outlined.Share`, nét viền như thiết kế), "Open in Gallery" (`FilledTonalButton`, `surfaceContainerHigh`/`onSurface`, bo góc như `PrimaryButton`), "Back to editor" (nút chữ `PlainButton` có sẵn, chuyển sang `internal`).
- Cửa sổ thấp (dưới 480 dp, ví dụ xoay ngang): chỉ "Share" ghim đáy; hai nút kia ở cuối phần cuộn, dưới quảng cáo 24 dp. Ghim cả ba thì chỉ còn khoảng 100 dp cho nội dung (câu hỏi 6). Thông báo ngắn hiện ở đáy phần cuộn, có thể đè lên quảng cáo vài giây; chấp nhận, như ở màn chọn.
- Dung lượng bằng `Formatter.formatShortFileSize`.
- Icon: `Icons.Rounded.PhotoLibrary` không có trong bộ icon lõi mà module dùng, và `Icons.Rounded.CheckCircle` là bản tô kín, khác thiết kế; hai icon này là tệp vector riêng, vẽ theo Material Symbols (Rounded, không tô).
- `testTag` mới: `export_done`, `export_share`, `export_open_gallery`, `export_done_back`, `export_done_native`.

**Chữ mới** (tiếng Anh, tiếng Việt): "Saved to Gallery" ("Đã lưu vào Thư viện"), "%1$s · %2$s" (không dịch), "Share" ("Chia sẻ"), "Open in Gallery" ("Mở trong Thư viện"), "No app on this phone can open this file." ("Máy không có ứng dụng nào mở được file này."; câu hỏi 3), "This file is no longer in the Gallery." ("File này không còn trong Thư viện."; câu hỏi 7). "Back to editor" dùng lại `export_back_to_editor`.

**Log** (thẻ `Export`): "State: Done (<số file>)", "State: Done (again)" khi dựng lại màn xong, "Save to gallery failed: <tên loại lỗi>", "Share: <OpenResult>", "Open in gallery: <OpenResult>". Không ghi tên dự án, đường dẫn hay `content://`.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/GallerySaver.kt` | `GallerySaver`, `GallerySaveResult`, `SavedExport`, hàm tạo công khai `createGallerySaver` cho test emulator, như `createMp4Exporter` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/DefaultGallerySaver.kt` | Chép, công bố, dọn, loại lỗi |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/GalleryNames.kt` | Tên file, tên thư mục, số khi trùng; hàm thuần |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/GalleryStore.kt` | Cổng `GalleryStore`, `MediaStoreGalleryStore`, `LegacyGalleryStore` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/ExportFailureReason.kt` | `exportFailureOf`, chuyển từ `DefaultExportRunner` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/GalleryIntents.kt` | Chia sẻ, mở trong thư viện |
| Tạo | `feature/export/src/main/AndroidManifest.xml` | `<queries>` để thấy app thư viện; không có quyền nào |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportDoneContent.kt` | Nội dung và nút của trạng thái xong |
| Tạo | `feature/export/src/main/res/drawable/ic_export_check_circle.xml` | Icon đã xong |
| Tạo | `feature/export/src/main/res/drawable/ic_export_photo_library.xml` | Icon thư viện |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/DefaultExportRunner.kt` | Gọi `exportFailureOf`; `turn` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/data/ExportRunner.kt` | `turn`: khóa giữ từ khung đầu tới khi lưu và dọn xong |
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
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/navigation/ExportNavigation.kt` | KDoc: back của hệ thống ở màn xong do màn Xuất xử lý |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/MergedManifestTest.kt` | Test giữ khối `<queries>` của app thư viện |
| Tạo | `app/src/androidTest/kotlin/com/vgl/draw/animation/GallerySaverTest.kt` | Test lưu thật trên emulator, chạy ở `ui-test` của `main-guard` |
| Tạo | `app/src/deviceScenarios/T-046-xuat-xong.txt` | Kịch bản xuất MP4 tới màn xong |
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
- **Quyền truy cập:** Không thêm. `<queries>` chỉ cho app thấy các app thư viện trên máy, không phải quyền và không hiện trên trang Play. Android 10 trở lên không cần quyền để ghi file của app vào MediaStore; quyền lưu trên Android 8, 9 là T-047 (KB-8). Chia sẻ và mở dùng `content://` của MediaStore kèm quyền đọc tạm, không cần `FileProvider`.
- **Thư viện và SDK:** Không thêm. `MediaStore`, `MediaScannerConnection`, `Formatter` thuộc Android; `FilledTonalButton`, `Icons.Outlined.Share` đã có trên classpath của module (mục 4.1).

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Xuất xong thì xóa file, về trạng thái chọn, báo "Coming soon" | Lưu vào thư viện rồi sang trạng thái xong | `ExportRouteTest.done_showsComingSoon` | Viết lại tại chỗ thành `done_showsSaved`: bấm nút thì runner được gọi một lần và chưa thấy "Saved to Gallery"; runner xong mà bản lưu giả chưa trả thì vẫn đang xuất; lưu xong thì thấy "Saved to Gallery", nút xuất không còn, `discard` gọi thêm đúng một lần, `closeCalls` là 0 |
| Kết quả `Done` tới sau khi hủy thì `discard` được gọi thêm một lần | Như cũ, và không gọi bản lưu | `ExportViewModelTest.cancelled_lateResultIgnored` | Giữ mọi câu; thêm câu: bản lưu giả không được gọi |
| `ExportViewModel` nhận sáu tham số | Thêm `GallerySaver` | Mọi test của `ExportViewModelTest`, `ExportRouteTest` | Giữ mọi câu khẳng định; chỉ thêm bản giả ở chỗ dựng, trừ hai dòng trên và dòng dưới |
| Lượt xuất kết thúc khi runner trả `Done` | Kết thúc khi bản lưu trả kết quả | `ExportViewModelTest.killedWhileExporting_notice` | Giữ câu khẳng định. Phần tử thứ hai của `ends` thành: runner trả `EMPTY_DONE`, rồi bản lưu giả trả `Saved`. Thêm phần tử thứ tư: runner `Done`, bản lưu trả `Failed(Other)`. Thêm đối chứng: runner `Done` mà bản lưu chưa trả thì `stoppedNotice` là đúng. ViewModel dựng lại nhận một `FakeExportRunner` mới: app bị tắt thì khóa `turn` của tiến trình cũ cũng mất |
| Loại lỗi xét trong `DefaultExportRunner` | Chuyển sang `exportFailureOf`, cùng kết quả | `DefaultExportRunnerTest.lowStorage_byErrno`, `DefaultExportRunnerTest.lowStorage_byFreeSpace`, `DefaultExportRunnerTest.rootGone_spaceOfItsParent`, `DefaultExportRunnerTest.outOfMemory_isOther`, `DefaultExportRunnerTest.sizeNotSupported_only1080p` | Giữ |
| Log của một lượt xuất | Thêm dòng của phần lưu | `ExportViewModelTest.logs_neverHoldProjectNameOrId` | Giữ nguyên: test này không có lượt nào xong. Phần lưu có test riêng `logs_saveNeverHoldNamePathOrUri` |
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
| KB-5: trùng tên | Unit test | `GalleryNamesTest`: chưa có thì không thêm số; có 1 thì " (2)"; có tên gốc và " (3)" thì " (2)"; khác hoa thường vẫn là trùng; `DefaultGallerySaverTest.sameName_oldFileKept`: file cũ còn nguyên byte; `hiddenFile_nextNumber`: file app không thấy, lộ ra ở `exists`, lúc tạo, hay lúc công bố ảnh thứ hai: lấy " (2)", với PNG là thư mục " (2)", không còn mục thừa; `alwaysRenamed_savedAnyway`: cổng luôn đổi tên thì sau 5 lần chép, hay ở số 100 khi tên bị đổi ngay lúc tạo, vẫn lưu, `path` theo tên đọc lại; `noFreeName_failed`: cả 100 số đã có thật |
| KB-5: tên lạ | Unit test | `GalleryNamesTest`, thêm: `a/b:c`, `...`, chỉ khoảng trắng, tiếng Việt có dấu và emoji giữ nguyên, 40 emoji không quá 255 byte |
| KB-5: thấy trong thư viện | Unit test | `GalleryStoreTest.mediaStore_pendingUntilPublished`: `IS_PENDING` là 1 khi đang chép, 0 sau khi công bố; `legacy_hiddenUntilPublished`: trước khi công bố chỉ có tên bắt đầu bằng dấu chấm, sau đó có tên thật và hàm quét nhận đúng đường dẫn; `mediaStore_publishNoRow_throws` (`update` trả 0, `openOutputStream` trả `null`); bản Android 8, 9: `legacy_neverOverwrites`, `legacy_scanNullOrSilent_throws` (đồng hồ ảo, 10 giây), `legacy_delete_removesRowAndFile`, `legacy_oldTempFiles_deleted` (file khác trong thư mục còn nguyên), `legacy_deleteRowFails_fileGone`; cả hai bản: `exists_fileOrFolder` (thư mục rỗng thì không tính) |
| KB-4, KB-7: hủy lúc đang chép | Unit test | `DefaultGallerySaverTest.cancel_leavesNothing`: hủy khi đang tạo mục 2 của 3, khi đang chép ảnh 2 của 3, khi đang công bố ảnh 2 của 3, và ngay sau lần công bố cuối: không còn mục nào; đối chứng: không hủy thì còn 3; `deleteFails_othersStillDeleted`; `ExportViewModelTest.cancelWhileSaving_backToOptions` cho "Cancel" và rời app: bản lưu bị hủy, `Options`, không có `export_success`, `discard` được gọi; `exportAgain_waitsForCleaning`: bản lưu giả giữ phần dọn (`NonCancellable`) bằng một cổng, hủy lúc đang lưu rồi bấm xuất lại: `runner.runs.size` vẫn 1; mở cổng: `discard` của lượt 1 gọi trước, rồi `runs.size` là 2, lượt 2 đi tới `Done`; `exportOnNewScreen_waitsForCleaning`: như vậy nhưng lượt 2 ở một ViewModel khác; `saved_doneBeforeDiscard`: `FakeExportRunner` có cổng ở `discard`, bản lưu trả `Saved` khi `discard` còn chờ thì trạng thái đã là `Done`, `onCancel()` và `onLeftApp()` lúc đó không đổi gì, có một `export_success` |
| KB-6: chép lỗi | Unit test | `DefaultGallerySaverTest.fails_leavesNothing`: tạo mục trả `null`, ghi lỗi, công bố lỗi; `lowStorage_whenSaving`: `ENOSPC` thì `LowStorage`; lỗi quyền hay lỗi khác khi đủ chỗ thì `Other`; `ExportViewModelTest.saveFails_error`: `Error`, một `export_fail`, thử lại thì chạy lại từ 0 khung |
| Sự kiện | Unit test | `ExportViewModelTest.success_event`: 48 khung ở 12 fps thì `frame_count` 48, `duration_ms` 4000; dự án có khung giữ lâu thì `duration_ms` theo số lần giữ, `frame_count` theo số khung; không ghi khi hủy hay lỗi |
| Log | Unit test | `ExportViewModelTest.logs_saveNeverHoldNamePathOrUri`: một lượt lưu xong, một lượt lưu lỗi: có dòng "State: Done", không dòng nào chứa "Bouncing", "Frameloop/" hay "content://" |
| KB-5: "Share" | Unit test | `GalleryIntentsTest.share_one`, `share_many`: hành động, loại, mọi `content://` theo thứ tự, cờ quyền đọc, `ClipData` đủ mục; `share_tooMany_opensFirst`: 501 ảnh, và khi `startActivity` ném lỗi do `TransactionTooLargeException`; 500 ảnh thì vẫn chia sẻ |
| KB-5: "Open in Gallery" | Unit test | `GalleryIntentsTest.open_first`; `open_galleryAppFirst`, `open_defaultGalleryFirst`; `open_galleryRefuses_nextThenAnyApp`: app thư viện không nhận hay từ chối thì tới app kế, cuối cùng để hệ thống chọn; `open_noApp` với `checkActivities(true)`; `deletedFile_gone`: `startActivity` ném `SecurityException` thì trả `FILE_GONE`, cho cả hai nút |
| KB-5: chia sẻ xong vẫn ở màn xong, không quảng cáo | Compose UI test | `ExportRouteTest.share_staysOnDone`: `onLeftApp` gọi một lần sau khi mở được, activity về `CREATED` rồi `RESUMED` thì vẫn `Done`, không có quảng cáo rời màn; `open_noApp_message`: có thông báo, `onLeftApp` không được gọi; `fileDeletedMeanwhile_message` cũng vậy |
| KB-5: rời màn | Compose UI test | `ExportRouteTest.leaveDone_adThenClose`: nút "Back to editor", nút đóng, back của hệ thống: quảng cáo giả gọi một lần, `closeCalls` là 0 tới khi quảng cáo đóng, rồi là 1; bấm hai lần vẫn 1; `leaveDone_noAd_closesAtOnce`; `leaveDone_recreatedUnderAd_closesOnce`; đối chứng: rời từ trạng thái chọn thì quảng cáo không được gọi |
| App thấy được app thư viện (Android 11 trở lên) | Unit test | `MergedManifestTest.mergedManifest_seesGalleryApps`: manifest gộp có đúng một `queries` cho `MAIN` + `APP_GALLERY`; đối chứng: bỏ khối này thì test đỏ (đã chạy) |
| Xoay máy ở màn xong | Compose UI test | `ExportRouteTest.recreate_keepsDone` |
| App bị hệ thống tắt ở màn xong | Unit test | `ExportViewModelTest.killedWhenDone_showsDoneAgain`: 1, 3, 501, 600 ảnh; saved state ghi ra byte rồi đọc lại, dưới 200 000 byte; đúng `SavedExport` (tối đa 501 `Uri`) và lựa chọn, không thêm sự kiện, không báo "đã dừng"; đối chứng: trạng thái lỗi không được giữ |
| Giao diện trạng thái xong | Compose UI test | `ExportDoneScreenTest.texts_andButtons`: "Movies/Frameloop/Bouncing ball.mp4 · 2.4 MB" với 2 400 000 byte, ba nút cao ít nhất 48 dp; `ad_farFromButtons`: cách nút ít nhất 24 dp ở 411 × 891, 360 × 640, 640 × 360, kể cả khi đã cuộn hết; `adOff_noSpace`; màu chữ "Back to editor" và "Open in Gallery" đo trên ảnh vẽ ra |
| KB-9: màn thấp, chữ lớn | Compose UI test | `ExportDoneScreenTest.share_visibleWithoutScrolling` ở 360 × 640 và 640 × 360; `smallScreen_largeText_everythingReachable`: cỡ chữ 2.0, tên dự án 40 ký tự, mọi nút tới được, chữ không bị cắt |
| Đúng thiết kế | Screenshot test, ảnh so sánh `scripts/design-compare.sh export` | `ExportScreen_done_light`, `ExportScreen_done_dark` |
| KB-9: màn thấp, máy gập | Screenshot test | `ExportScreen_done_small.png` (khung `w360dp-h640dp-xxhdpi`), `ExportScreen_done_unfolded.png` (khung `w673dp-h841dp-xxhdpi`), `ExportScreen_done_landscape.png` (khung `w640dp-h360dp-xxhdpi`) |
| Ảnh thiết kế của ticket khác (T-042, T-045): `ExportScreen_options_light`, `ExportScreen_options_dark`, `ExportScreen_exporting_light`, `ExportScreen_exporting_dark`, `ExportScreen_error_light`, `ExportScreen_error_dark` | Screenshot test | Đã có, không đổi |
| KB-5: lưu vào `MediaStore` thật | Test emulator (`ui-test` của `main-guard`, sau merge) | `GallerySaverTest`: lưu MP4, GIF, 3 ảnh PNG, mỗi loại hai lần; đọc lại byte, `RELATIVE_PATH`, `IS_PENDING` là 0, lần hai có " (2)"; `takenByAnotherOwner_nextNumber`: file do `shell` tạo sẵn thì lấy " (2)"; hủy giữa chừng thì không còn dòng nào, và lưu lại thì vẫn đúng tên, không có " (2)". Tên có mã ngẫu nhiên, xóa mọi mục trong `@After`. Biên dịch trong phiên bằng `./gradlew :app:compileStagingDebugAndroidTestKotlin` |
| KB-5: xuất thật tới màn xong | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-046-xuat-xong.txt`) | Vào màn vẽ như `T-011-tao-du-an.txt`, chạm một nét, `editor_export`, `export_start`, chờ `export_done` 60 giây, chụp ảnh, xoay ngang rồi dọc, chạm `export_done_back`, đóng interstitial và native nếu có, chờ `editor_canvas`; xuất lần hai, chụp ảnh (người xem tên có " (2)") |
| File trong app thư viện của máy, Android 10 và Android 8 hay 9 | Kiểm tra thủ công (máy thật: khác, emulator CI chỉ có Android 14) | Xuất mỗi định dạng hai lần, mở app thư viện, xem file và tên " (2)". Android 8, 9 làm sau T-047. Chuỗi 200 ảnh: đo thời gian màn đứng ở 100% |
| "Share" và "Open in Gallery" với app thật | Kiểm tra thủ công (máy thật: khác, cần app nhắn tin và app thư viện) | Chia sẻ MP4 và chuỗi 48 ảnh PNG sang một app nhắn tin; mở từng loại trong thư viện |

**Ngoại lệ viết test trước:** dòng nối ở `ExportEncodingModule` (trình biên dịch và Hilt kiểm); `GallerySaverTest` và kịch bản emulator, vì chúng chỉ chạy sau merge.

### 4.1. Chạy thử

**Code đủ:** đã viết và chạy ngày 2026-12-28 trên máy dev, nhánh `trial/T-046-luu-thu-vien` ở `5b29458c5c61106207742ce57faf7cf396d6f268`, tách từ `1aaf049` (đã đẩy). Phiên lấy code bằng `git fetch origin +refs/heads/trial/T-046-luu-thu-vien:refs/remotes/origin/trial/T-046-luu-thu-vien`, rồi `git checkout origin/trial/T-046-luu-thu-vien -- <tệp>` cho từng file của mục 3.2 (trừ ảnh, `_compare.png` và `summary.md`, tự sinh lại), theo thứ tự test trước, rồi tự kiểm lại. File mà task khác đã sửa sau mốc này thì áp phần thay đổi bằng tay. Không xóa nhánh thử trước khi phiên xong.

- **Điện thoại thật** (Xiaomi, 4 GB RAM, HyperOS, bản staging thử, 2026-12-28):
  - MP4 48 khung 720p có âm thanh: 4 giây; GIF 48 khung: 2 giây; MP4 200 khung, 5 lớp, 1080 × 1920: 51 giây, file 20 MB. Video có đủ 48 khung và âm thanh (ffprobe). Chép vào thư viện dưới một giây;
  - hủy và rời app giữa chừng: không để lại file nào;
  - bảng chia sẻ mở với đúng file. Với video, bảng của HyperOS hiện biểu tượng "?" và số thay cho tên; với GIF thì có ảnh. File vẫn được gửi, nên không xử lý;
  - trước bản sửa, "Open in Gallery" với MP4 mở `com.miui.player` (nghe nhạc); sau bản sửa mở Google Photos;
  - mở Google Photos thì hệ thống tắt app vì thiếu bộ nhớ (`LOW_MEMORY`), quay lại là màn chọn. Bản sửa giữ màn xong chưa chạy trên điện thoại (lần cài sau không được chấp nhận); đã chạy trên máy ảo Android 12: tắt tiến trình khi ở màn xong, mở lại vẫn là màn xong với đúng file;
  - chuỗi PNG chưa thử trên điện thoại vì cần xem quảng cáo có thưởng.
- Test của module `:feature:export`: 262 test, 0 lỗi (196 test trước plan). Chưa dựng riêng lượt "test đỏ trước": phiên tự làm ở bước 3.
- `scripts/check.sh`: chưa có lượt nào xanh trọn vẹn trên máy dev, nên các phần được chạy riêng:
  - test script: đỏ một test, "the file deadline also leaves room for the evidence". Đây là phép đo giây, và cũng không đạt trên nhánh chính ở máy này (6 trên 6 lần), không do plan. Script dừng ở đó nên phần Gradle phải chạy bằng tay;
  - phần Gradle với cùng các task, chạy ở phiên bản 2 (phiên bản 3 chạy cùng code của T-047: 5022 test, 0 lỗi): 4996 test; chỉ đỏ `LessonsViewModelTest.thumbnail_loadsOnce`, `thumbnail_failureTriedAgain` vì mockk ("Could not self-attach to current VM", T-072), chạy lại thì qua. ktlint, luật module, lint, build staging và so ảnh của 11 module: qua.
- `scripts/design-compare.sh export`: `done` 3,2% (sáng), 7,5% (tối); phần lệch là tranh trong ảnh xem trước và khung quảng cáo giả.
- `GallerySaverTest` (5 test) qua trên máy ảo Android 12 và Android 17, cùng `Mp4ExportTest`.
- Kịch bản `T-046-xuat-xong.txt`: đạt trên Android 12 (136 giây) và Android 17 (129 giây); lần xuất thứ hai ra "My animation 1 (2).mp4". Lần chạy đầu trên Android 17 lỗi ở bước đóng quảng cáo của kịch bản, đã sửa kịch bản.
- Bấm "Share" thật mở bảng chia sẻ của máy với đúng file; "Open in Gallery" mở Google Photos; quay lại vẫn ở màn xong, không có quảng cáo quay lại app. Xóa file trong thư viện rồi bấm hai nút: có thông báo, app không dừng.
- Ảnh chuẩn ở nhánh thử vẽ trên macOS: phiên ghi lại năm ảnh mới trên Linux, trả các ảnh khác.
- Ở khung xoay ngang, "Saved to Gallery" phải cuộn mới thấy (câu hỏi 6).

**Thử trước khi viết code:**

- **Đã chạy thử:** 2026-12-27, phiên cloud, test tạm `GalleryTrialTest` (4 test, không commit) trong `:feature:export` trên `origin/main` `34eadb7`. Chưa viết code của plan.
- **Lệnh:** `./gradlew :feature:export:testDebugUnitTest --tests '*GalleryTrialTest'`: qua. `scripts/check.sh` với test tạm: qua ("Test JVM: 4938 test, 0 lỗi. Ảnh screenshot: 272", "Cổng chất lượng: QUA").
- **Kết quả:**
  - `ContentProvider` giả ở `MediaStore.AUTHORITY` chạy được với `ContentResolver` thật của Robolectric SDK 35: `insert`, `openOutputStream`, `query`, `update` `IS_PENDING`, `delete`;
  - `Formatter.formatShortFileSize` cho "2.4 MB" với 2 400 000 byte, đúng chữ của thiết kế; 12 345 byte là "12 kB";
  - `ACTION_SEND_MULTIPLE` với `ClipData` cho 100, 1000, 3000 ảnh nặng 33 KB, 328 KB, 984 KB. Giới hạn của hệ thống khoảng 1 MB, dùng chung cho mọi lời gọi đang chạy, và chưa tính bản chép `ClipData` mà `Intent.createChooser` thêm (ước tính tăng thêm một nửa), nên chọn trần 500, khoảng 250 KB;
  - `startActivity` ném `ActivityNotFoundException` khi bật `checkActivities(true)`;
  - `Icons.Rounded.Share`, `CheckCircle`, `FilledTonalButton` có trên classpath; `Icons.Rounded.PhotoLibrary` không có (lỗi biên dịch), nên plan dùng tệp vector.
- **Chưa chứng minh được:** Android 10, app thật nhận nhiều ảnh cùng lúc, thời gian chép 200 ảnh: kiểm trên máy (mục 4). Phần lưu trên Android 9 thử cùng T-047. App bị tắt đúng lúc đang công bố nhiều ảnh PNG thì các ảnh đã công bố còn lại trong thư viện; khoảng này rất ngắn, không xử lý. Mục còn chờ được hệ thống xóa sau khoảng một tuần, tới lúc đó không hiện trong thư viện.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (gọi hai vị trí quảng cáo mới trong luồng), 4 (sự kiện `export_success`). Cả hai đã có trong spec `confirmed`.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Nhiều phần của `:feature:export`; ở `:app` chỉ thêm test và kịch bản, manifest gộp thêm một khối `<queries>` |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế đã duyệt; câu hỏi 1 tới 7 ở mục 8 đã trả lời, câu 8 và 9 trả lời cùng lời duyệt phiên bản 3 |
| C. Khả năng kiểm chứng tự động | 3 | Thư viện thật, app nhận chia sẻ và phiên bản Android chỉ thấy trên máy |
| D. Ảnh hưởng chéo | 2 | T-047, cùng đợt, sửa tiếp `ExportScreen.kt`, `ExportViewModel.kt` |
| E. Độ mới của kỹ thuật | 2 | `MediaStore` và chia sẻ file lần đầu dùng trong dự án |
| **Tổng** | 10 | **Mức: Cao** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: Không có module core nào.
- **T-047** hỏi quyền trước `onExport()` trên Android 8, 9. Tới lúc đó, xuất trên các máy này làm xong file rồi báo lỗi chung. Nên chạy T-046 và T-047 trong cùng một đợt.
- **T-053** mở màn Xuất từ màn Hoàn thành bài học và đổi chữ nút rời màn thành "Back".
- `ExportSizeEstimate` đã tính cả bản chép vào thư viện (T-045), nên không đổi.
- Đề xuất thứ tự chạy: trước T-047.

## 7. Điều kiện dừng riêng

- Phải thêm quyền, `FileProvider`, hay sửa `AndroidManifest.xml` ngoài khối `<queries>` ở mục 3.2 thì dừng.
- Phải sửa `:core:ads` thì dừng.

## 8. Câu hỏi cho người duyệt

Câu 1 tới 6: anh Nhật trả lời trong phiên ngày 2026-12-28, nguyên văn: "Tôi đồng ý cả sáu đề xuất. Triển khai tiếp theo đề xuất của AI." Hai câu thêm vào spec (câu 3 và 5) đã ghi ở KB-5. Câu 7 có từ lúc rà soát code thử, trả lời cùng lời duyệt phiên bản 2. Câu 8 và 9 mới ở phiên bản 3; câu 9 thay câu 4.

1. **Trên Android 8, 9, trước khi có T-047, app làm gì khi xuất xong?** Chưa có quyền nên không lưu được.
   - Đề xuất của AI: báo lỗi chung và xóa file; chỉ bản staging thấy, và duyệt T-046, T-047 trong cùng một đợt để khoảng này chỉ dài một task.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-28, trong phiên).
2. **Chuỗi PNG trùng tên thì số " (2)" nằm ở đâu?** Spec chỉ nói "file mới thêm (2)".
   - Đề xuất của AI: ở tên thư mục, "Pictures/Frameloop/Bouncing ball (2)/Bouncing ball_001.png", để hai lần xuất không trộn ảnh trong một thư mục.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-28, trong phiên).
3. **Không app nào mở được file khi bấm "Open in Gallery" thì báo gì?** Spec và thiết kế không có chữ cho trường hợp này.
   - Đề xuất của AI: thông báo ngắn "No app on this phone can open this file." Câu này đã thêm vào spec.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-28, trong phiên).
4. **App bị hệ thống tắt khi đang ở màn xong (hay gặp lúc đang chia sẻ sang app khác) thì mở lại thấy gì?**
   - Đề xuất của AI: trạng thái chọn; file đã nằm trong thư viện. Phương án khác: lưu lại đường dẫn để dựng lại màn xong, thêm khoảng một test và vài dòng.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-28, trong phiên).
   - **Đã thay bằng câu 9 (phiên bản 3).**
5. **Chuỗi PNG hơn 500 ảnh thì "Share" làm gì?** Hệ thống giới hạn dữ liệu của một lần chia sẻ khoảng 1 MB, còn spec KB-5 ghi "Share" chia sẻ mọi ảnh cùng lúc.
   - Đề xuất của AI: mở ảnh đầu trong thư viện để người dùng tự chọn. 500 khung ở 12 fps là khoảng 42 giây hoạt hình. Câu này đã thêm vào spec.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-28, trong phiên).
6. **Khi xoay ngang, chỉ ghim nút "Share" ở đáy có được không?** Spec mục 5 ghi "các nút ghim đáy", nhưng ghim cả ba nút ở cửa sổ cao 360 dp thì chỉ còn khoảng 100 dp cho nội dung.
   - Đề xuất của AI: được, chỉ ở cửa sổ thấp dưới 480 dp; hai nút kia nằm cuối phần cuộn, cách quảng cáo 24 dp. Màn dọc vẫn ghim đủ ba nút.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-28, trong phiên).
7. **Người dùng xóa file trong thư viện rồi quay lại màn xong, bấm "Share" hay "Open in Gallery" thì báo gì?** Không xử lý thì app dừng đột ngột. Spec và thiết kế không có chữ cho trường hợp này.
   - Đề xuất của AI: thông báo ngắn "This file is no longer in the Gallery." ("File này không còn trong Thư viện."), vẫn ở màn xong. Duyệt câu này là duyệt ba chỗ sửa spec, viết sẵn:
     - KB-5, tiêu chí mới: "Khi file đã bị xóa khỏi thư viện mà bấm "Share" hay "Open in Gallery" thì vẫn ở màn xong, có thông báo ngắn "This file is no longer in the Gallery."";
     - KB-5, tiêu chí chuỗi PNG: sau "Share" chia sẻ mọi ảnh cùng lúc" thêm "(hơn 500 ảnh thì theo câu hỏi 19)", để khớp câu 5;
     - mục 5, `export_done_native`: sau "các nút ghim đáy" thêm "(cửa sổ thấp dưới 480 dp chỉ ghim "Share")", để khớp câu 6.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-28, trong phiên).

8. **"Open in Gallery" ưu tiên app thư viện, có được không?** Trên máy Xiaomi, để hệ thống tự chọn thì MP4 mở trong trình nghe nhạc.
   - Đề xuất của AI: có, cho mọi định dạng. App thư viện mặc định của người dùng được thử trước. Đổi lại, người đã đặt một trình phát video làm mặc định vẫn thấy app thư viện. Câu KB-5 mới đã ghi trong spec: "Khi bấm "Open in Gallery" thì file vừa xuất mở trong ứng dụng thư viện của máy; không có ứng dụng thư viện nào mở được thì mở trong ứng dụng xem ảnh, video mà máy chọn."
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-28, trong phiên).
9. **Giữ màn xong khi hệ thống tắt app, thay câu trả lời ở câu 4?** Câu 4 chọn về trạng thái chọn vì cho là ít gặp. Trên máy 4 GB RAM, chỉ mở Google Photos là app bị tắt, nên người dùng quay lại không còn nút "Share".
   - Đề xuất của AI: giữ màn xong. Tiêu chí KB-5 mới đã ghi trong spec: "Khi hệ thống tắt app lúc đang ở màn xong thì mở lại app vẫn thấy màn xong với file đó."
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-28, trong phiên).

**Rà soát phần sửa của phiên bản 3 (2026-12-28, agent mới, chỉ đọc, trên code):** 0 chặn, 3 nên sửa, 5 ghi chú. Đã sửa: app thư viện mặc định lên trước; một app từ chối thì thử app kế; test đi qua byte thật; plan và chú thích. Không sửa: thư viện nhận file mà không phát được thì app không biết; Android 8, 9 thu hồi quyền khi đang ở màn xong thì hai nút có thể báo nhầm là file không còn.

**Rà soát cả đợt (2026-12-28, agent mới, chỉ đọc):** 0 chặn, 4 nên sửa, 7 ghi chú; các điểm nên sửa đã sửa. Cho plan này: thêm `mergedManifest_seesGalleryApps`, ghi rõ câu 9 thay câu 4, đưa câu spec mới vào PR.

**Rà soát độc lập (2026-12-27, agent mới, chỉ đọc, trên plan):** 2 chặn, 11 nên sửa, 6 ghi chú. Đã sửa cả 13 điểm chặn và nên sửa cùng các ghi chú trong plan; phần sửa chưa được rà soát lại. Hai điểm chặn: hủy lúc đang chép rồi xuất lại ngay thì lượt mới mất file; thiếu test cũ `killedWhileExporting_notice` ở mục 3.5.

**Rà soát độc lập code thử (2026-12-28, agent mới, chỉ đọc):** 2 chặn, 3 nên sửa, 4 ghi chú. Đã sửa năm điểm chặn và nên sửa, và sửa plan theo: app dừng khi file đã bị xóa; hai chuỗi PNG có thể trộn khi trùng tên với file app không thấy; `SQLException` không được bắt; khóa ở ViewModel không giữ được qua lần mở màn mới; phần dọn. Hai ghi chú không sửa: khi cuộn, quảng cáo native có thể đi sát dưới thanh trên (cách nút đóng khoảng 8 dp), như MREC ở màn chọn; log vẫn ghi "Share: OPENED" khi hơn 500 ảnh. 

**Rà soát lại phần sửa (2026-12-28, agent mới, chỉ đọc):** 0 chặn, 1 nên sửa, 1 ghi chú; đã sửa cả hai. Thư mục rỗng còn lại sau khi hủy làm lần xuất sau thêm " (2)": tái hiện được trên máy ảo Android 17 bằng `cancel_leavesNothing`, sửa xong thì qua. Trên Android 10, giới hạn số lần thử chưa dẫn tới việc nhận tên bất kỳ.

**Rà soát plan bản 2 (2026-12-28, agent mới, chỉ đọc):** 0 chặn, 4 nên sửa cho plan này, đã sửa cả bốn: cách lấy code thử, câu spec viết sẵn, điểm D, và mô tả phần xếp loại lỗi.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt (phiên bản 3)
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt trong phiên ngày 2026-12-28, AI ghi theo lời đồng ý nguyên văn: "Đồng ý. Duyệt toàn bộ." Đó là trả lời câu hỏi: "Anh có đồng ý cả hai đề xuất, xác nhận lại spec xuất, duyệt và duyệt chéo plan T-046 bản 3 và T-047 bản 2, duyệt danh sách RUN-20261228-01, và cho tôi merge PR #182 vào nhánh chính để phiên bắt đầu ngay không?"

**Phiên bản 2** đã được Nhật duyệt và duyệt chéo ngày 2026-12-28, trong phiên. Phiên bản 3 thay nó sau khi thử trên điện thoại thật.

## 10. Nhật ký thực hiện

### RUN-20261228-01, phiên bản plan 3

- **Kết quả:** đã merge (PR #183, commit merge `7d3556e`, 2026-12-28 15:49 UTC).
- **Nhánh, PR:** `claude/T-046-luu-thu-vien`, PR #183. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** phiên chính làm bước 3 tới 5 trong worktree riêng, lấy code từ nhánh thử theo danh sách chạy. Test và khung rỗng `e0ac2da`, siết test `548f39d`, code `5ccec15` (trùng nhánh thử ở mọi file chính), ảnh so sánh `39ee1f0`. Năm ảnh chuẩn mới vẽ trên Linux, không ảnh cũ nào đổi.
- **Test viết trước:** 60 trong 262 test của `:feature:export` và 1 test của `:app` đỏ đúng lý do. Hai test qua ngay (`noFreeName_failed`, `longestName_fits`) được thêm đối chứng rồi đỏ đúng lý do; `leaveOthers_noAd` là đối chứng mà mục 4 nêu, nên giữ. Năm test ảnh không đỏ vì ảnh chuẩn chưa có.
- **Rà soát độc lập:** 0 chặn, 1 nên sửa, 5 ghi chú; rà soát lại phần sửa: 0 chặn, 0 nên sửa. Điểm nên sửa: `exportAgain_waitsForCleaning`, `exportOnNewScreen_waitsForCleaning` không kiểm thứ tự "`discard` của lượt 1 trước, rồi lượt 2 mới chạy".
  - Lần siết đầu (đếm số lần `discard` khi lượt 2 bắt đầu) vẫn xanh khi đột biến, vì `discard` giả chạy một mạch.
  - Lần hai giữ `discard` bằng cổng: đột biến đưa `discardFiles()` ra ngoài `runner.turn.withLock` làm đỏ cả hai test ("the temporary files are still there expected:<1> but was:<2>"), code thật thì xanh.
- **File test đổi sau commit test:** `ExportViewModelTest.kt`, `Fakes.kt`, đúng thay đổi vừa nêu; bỏ hai câu đếm của chính phiên, không câu nào của mục 4 bị nới.
- **Kết quả CI:**
  - `scripts/check.sh`: "Test JVM: 5001 test, 0 lỗi. Ảnh screenshot: 277", "Cổng chất lượng: QUA".
  - `scripts/design-compare.sh export`: `done` 3.2% (sáng), 7.5% (tối).
  - `pr-check` 52326213347 xanh, một vòng.
  - `main-guard`: 52329910306 xanh (guard, ui-test).
- **Lệch so với plan:** Không có. Không tệp nào ngoài mục 3.2.
- **Việc còn lại:** quyền Android 8, 9 (T-047); nút "Back" khi mở từ bài học (T-053).
- **Cần người xem:** các bước máy thật và ghi chú của rà soát, ở báo cáo phiên.
