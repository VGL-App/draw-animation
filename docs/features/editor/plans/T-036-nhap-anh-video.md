---
ticket: T-036
title: Nhập ảnh, video để vẽ theo
status: done  # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 16.0M        # trung vị cỡ M của scripts/token-usage.py estimate (30 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật  # người duyệt
cross_reviewer: Nhật  # bắt buộc khi risk_level là high
approved_at: 2026-12-23
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-036: NHẬP ẢNH, VIDEO ĐỂ VẼ THEO

## 1. Tóm tắt

Dòng "Import" của menu "thêm" mở Photo Picker của hệ thống cho một ảnh hay một video, không xin quyền. App chép thứ được chọn vào dự án thành một ảnh JPEG, hoặc một dãy ảnh JPEG lấy từ video theo tốc độ khung của dự án (tối đa 10 giây), rồi vẽ mờ dưới các layer và mở bảng "Reference". Chỗ lưu (`Project.reference`, `reference/<số>.<đuôi>`), sao lưu và việc bỏ lớp này khỏi file xuất, ảnh thu nhỏ đã có sẵn trong `:core:project`, nên plan chỉ sửa `:feature:editor`: không chạm module core, không đổi lược đồ, không thêm quyền hay thư viện. Code đủ đã chạy thử trên JVM (mục 4.1); riêng tốc độ và độ đúng khi giải mã video thật chỉ kiểm được trên máy thật.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-12, tiêu chí 1 | Chọn nhập ảnh hay video thì bộ chọn ảnh của hệ thống mở, không hỏi quyền nào | `PickVisualMedia` với `ImageAndVideo`, chọn một mục. Đang có lớp vẽ theo, hay đang nhập dở, thì dòng này mở bảng "Reference" thay vì bộ chọn (tiêu chí 5) |
| KB-12, tiêu chí 2 | Chọn một ảnh thì ảnh hiện làm nền để vẽ theo, dưới các layer vẽ | Ảnh hiện ở mọi khung, trên nền dự án, dưới onion skin và layer; hiện trọn ảnh ở giữa canvas, giữ tỷ lệ (câu hỏi 2) |
| KB-12, tiêu chí 3 | Video được chia theo tốc độ khung của dự án, hiện theo từng khung; dài hơn 10 giây thì chỉ lấy 10 giây đầu | Ảnh thứ `n` lấy ở `n × 1000 / fps` ms, tối đa `10 × fps` ảnh (120 ở 12 fps, 300 ở 30 fps). Khung của dự án hiện ảnh ở nhịp bắt đầu của nó, tính cả giữ khung. Video dài hơn dự án thì phần dư vẫn giữ, hiện khi thêm khung; ngắn hơn thì các khung sau không có ảnh (câu hỏi 3) |
| KB-12, tiêu chí 4 | Lớp này hiện mờ, có công tắc ẩn hiện, không có trong file xuất | Vẽ với `opacityPercent`; tắt "Show reference" thì không vẽ. File xuất và ảnh thu nhỏ đi qua `StoreFrameRenderer`, vốn không đọc lớp này. Phát thử không hiện (câu hỏi 1) |
| KB-12, tiêu chí 5 | Vừa chọn xong, hoặc chọn lại mục nhập khi đã có lớp vẽ theo, thì bảng "Reference" mở với "Opacity" 40%, "Show reference", "Remove reference"; bấm bỏ thì lớp này mất, nét vẽ không đổi | Bảng mở ngay khi bộ chọn trả kết quả; trong lúc nhập, bảng hiện tiến độ và nút hủy (câu hỏi 4). Muốn thay ảnh khác thì bỏ lớp cũ trước |
| KB-12, tiêu chí 6 | Đóng bộ chọn mà không chọn gì thì màn vẽ không đổi | Kết quả null: không nhập, không mở bảng |
| KB-12, trường hợp đặc biệt | File không đọc được thì báo lỗi ngắn trên màn vẽ, dự án không đổi | Thông báo ngắn, bảng đóng, tệp đã ghi bị xóa, `project.json` như cũ |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_reference_light.png`, `EditorScreen_reference_dark.png` (số liệu ở `design/context/` cùng tên).

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0029, ADR-0031 (test có sẵn), ADR-0045 (chặn quảng cáo tự hiện khi rời app).

## 3. Giải pháp

### 3.1. Cách làm

**Cách lấy code từ nhánh thử.** Code và test đủ của plan nằm ở nhánh `trial/T-036-nhap-anh-video` trên GitHub, tách từ `origin/main` ở `169a9d6`, ba commit: test và khung rỗng (`e42ce2e`), code cùng ảnh chuẩn (`f71004f`), một dòng sửa cùng bốn test thêm theo rà soát lại (`d4bebcc`). Mục mô tả bên dưới là nghĩa của code đó; lệch nhau thì dừng và báo.

1. `git fetch origin +refs/heads/trial/T-036-nhap-anh-video:refs/remotes/origin/trial/T-036-nhap-anh-video`, rồi `git rev-parse origin/trial/T-036-nhap-anh-video` phải là `d4bebcc1c9c0aba48cd1f4750570d23d3a64c97e`. Khác thì dừng và báo, không chép. Không đọc `FETCH_HEAD`, vì lần fetch khác ghi đè nó.
2. **Commit test:** test lấy bản cuối ở đầu nhánh thử, phần main lấy khung rỗng.
   - Test: với mỗi tệp của `git diff --name-only 169a9d6 origin/trial/T-036-nhap-anh-video -- feature/editor/src/test/kotlin`, áp `git diff 169a9d6 origin/trial/T-036-nhap-anh-video -- <tệp> | git apply --3way`.
   - Main và chuỗi: với mỗi tệp của `git diff --name-only 169a9d6 e42ce2e -- feature/editor/src/main`, áp `git diff 169a9d6 e42ce2e -- <tệp> | git apply --3way`.
   - Chạy lệnh ở mục 4.1: đúng 50 test đỏ, phân bổ như ở đó, không lỗi biên dịch.
3. **Commit code:** với mỗi tệp của `git diff --name-only e42ce2e origin/trial/T-036-nhap-anh-video -- feature/editor/src/main`: `git diff e42ce2e origin/trial/T-036-nhap-anh-video -- <tệp> | git apply --3way`. Xung đột thì giữ phần đã có trên nhánh chính và phần của nhánh thử, không giữ thân rỗng của khung.
4. Ảnh chuẩn và `design/review/` phiên tự sinh theo mục 4, không chép từ nhánh thử.

**Đã có sẵn, chỉ dùng:** `Project.reference: ReferenceLayer?` (`type`, `fileExtension`, `frameCount`, `opacityPercent = 40`, `visible = true`), `ProjectFile.ReferenceImage`, `referencedFiles()` (sao lưu `.frameloop` và khôi phục), chép khi nhân bản dự án (`DefaultProjectRepository`), giới hạn 10.000 ảnh và 64 MB mỗi tệp của `BackupFormat`. Tất cả nằm trong định dạng v1 của `project.json`, nên không có dữ liệu cũ phải chuyển.

**Đọc ảnh, video.** `data/ReferenceReader.kt` (giao diện) và `data/AndroidReferenceReader.kt`, chạy trên `Dispatchers.IO`, đưa ra từng ảnh JPEG một qua `onImage(index, total, jpeg)`, nên mỗi lúc chỉ có một khung trong bộ nhớ:

- Loại tệp theo `ContentResolver.getType`: `video/*` là video, còn lại coi là ảnh.
- Ảnh: `BitmapFactory` hai lượt (đo, rồi giải mã với `inSampleSize` lớn nhất còn giữ cạnh dài từ 1920 px, nên bản giải mã lớn nhất dưới 3840 × 3840, khoảng 59 MB), xoay theo EXIF bằng `android.media.ExifInterface` như `PhotoPreparer` của `:feature:projects`, thu cạnh dài về tối đa 1920 px, JPEG 90, vùng trong suốt thành trắng. Phần tính hướng EXIF chép khoảng 15 dòng vì feature không được phụ thuộc feature khác (câu hỏi 8).
- Video: `MediaMetadataRetriever` của Android (đã dùng để đọc độ dài nhạc ở T-032). Số ảnh là `ceil(min(độ dài, 10 giây) × fps / 1000)`. Mỗi ảnh lấy bằng `getScaledFrameAtTime(µs, OPTION_CLOSEST, cạnh, cạnh)` từ API 27, `getFrameAtTime(µs, OPTION_CLOSEST)` rồi tự thu nhỏ ở API 26; cạnh dài tối đa 1280 px và không lớn hơn video gốc, JPEG 80. `OPTION_CLOSEST` để lấy đúng khung ở mốc đó, không phải khung khóa gần nhất. Khung lẻ không lấy được thì dùng lại ảnh trước; khung đầu không lấy được, không có độ dài, lỗi hay hết bộ nhớ thì là không dùng được.
- Trước mỗi ảnh gọi `ensureActive()`. Khi hủy, bảng đóng ngay; việc đọc dừng sau lời gọi hệ thống đang chạy (`setDataSource`, lấy một khung), và lần nhập kế tiếp chờ tới lúc đó.
- Đọc cỡ video cũng nằm trong phần bắt lỗi. Lỗi khi đóng `MediaMetadataRetriever` (từ API 29 `release()` có thể ném `IOException`) chỉ ghi log, không đổi kết quả và không che việc hủy.
- Log chỉ ghi tên lớp lỗi, không ghi địa chỉ hay tên tệp.

**Kho.** `data/ReferenceStore.kt` (giao diện: `importReference`, `removeReference`, `saveReference`, `referenceImage`; `ReferenceImport.Added`/`Failed`, `ReferenceFailure`) và `data/DefaultReferenceStore.kt`. `EditorRepository` kế thừa `ReferenceStore`, `DefaultEditorRepository` ủy quyền cho nó (như `AndroidSoundSource` với `SoundEffectLibrary` ở T-033), nên hàm dựng của `EditorViewModel` không đổi và hơn 20 tệp test dựng ViewModel không phải sửa.

- Nhập: ghi từng tệp `reference/<số>.jpg` trước, `project.json` sau cùng. Lỗi, hủy hay rời màn thì xóa các tệp đã ghi trong `NonCancellable`, dự án như cũ. Đoạn ghi `project.json` cũng nằm trong `NonCancellable`, để không có lúc `project.json` trỏ tới tệp vừa bị xóa. Ghi `project.json` xong mà việc nhập đã bị hủy (kiểm `Job` của lời gọi, không phải `NonCancellable`) thì ngay trong khối `NonCancellable` đó ghi lại `reference = null` rồi xóa tệp. Ghi lại cũng lỗi thì giữ tệp, vì `project.json` còn nhắc tới chúng: lần mở dự án sau, lớp hiện ra và bỏ được từ bảng. Giữa lần kiểm này và lúc ViewModel nhận `Added` không có điểm treo nào khác. Thiếu bước này thì hủy đúng lúc ghi để lại lớp trên đĩa mà màn hình coi như không có, và mọi lần nhập sau trong màn bị từ chối.
- App bị hệ thống dừng giữa lúc nhập: các tệp đã ghi còn lại nhưng `project.json` không nhắc tới; lần đọc bỏ qua, lần nhập sau ghi đè từ số 0, tệp dư (có thể tới hàng chục MB với video) mất khi xóa dự án (câu hỏi 10). Sao lưu và nhân bản không lấy chúng.
- Khóa `referenceLock` theo dự án giữ suốt một lần nhập hay một lần bỏ, chung cho mọi đối tượng trong app: lần nhập của màn vừa rời dọn xong tệp rồi lần nhập của màn mở lại mới ghi. Khóa này khác `projectJsonLock` (chỉ giữ lúc đọc và ghi `project.json`), nên nét vẽ vẫn tự lưu trong lúc nhập.
- Dự án đã có lớp vẽ theo thì từ chối nhập: tên tệp cố định, ghi đè dở dang sẽ trộn hai video.
- Bỏ: ghi `project.json` trước, xóa tệp sau. Đổi độ mờ hay công tắc: chỉ ghi hai trường đó, và không ghi gì khi lớp đã bị bỏ.
- `data/ProjectWrites.kt`: chuyển `projectJsonLock` và `saysDeviceFull` ra khỏi `companion object` của `DefaultEditorRepository` để hai lớp dùng chung một khóa; thêm `toSaveOutcome()`. Không đổi hành vi.

**Dung lượng.** Video 10 giây ở 12 fps là 120 ảnh, ước 12 tới 25 MB; ở 30 fps là 300 ảnh, ước 30 tới 60 MB (100 tới 200 KB mỗi ảnh, chưa đo trên video thật). Đĩa đầy thì dừng, dọn tệp và báo.

**Đặt lên canvas.** `drawing/ReferencePlacement.kt` (hàm thuần): `imageIndex(reference, frames, frameIndex)` là 0 với ảnh, là số nhịp đứng trước khung với video, null khi hết video; `place` tính khung chữ nhật chứa trọn ảnh ở giữa; `draw` vẽ với độ mờ. `EditorCanvas.kt` vẽ lớp này trong `underlay` đã có của `FrameContent.draw`, trước onion skin.

**ViewModel** (`EditorViewModel.kt`; `Ready` thêm `referenceImage`, `referenceImport: ReferenceProgress?`, `referenceShown`; `EditorEffect` thêm `PickReference`, `ReferenceFailed`, `ReferenceNotRemoved`; `EditorSheet.REFERENCE`):

- `onImportClick()`: đóng menu và mở bộ chọn, hoặc mở bảng khi đã có lớp hay đang nhập.
- `onReferencePicked(uri)`: null thì không làm gì; dự án còn đang mở thì giữ lại rồi nhập khi mở xong (như `pendingMusic`, cho trường hợp hệ thống dừng app sau bộ chọn); đang nhập hay đã có lớp thì bỏ qua. Chạy trên `viewModelScope`, nên rời màn là hủy; xoay máy hay ra nền thì vẫn chạy tiếp.
- Trong lúc nhập, mọi thao tác khác (nét vẽ, `historyJob`, `packJobs`, thêm khung, tự lưu, phát thử) chạy bình thường: việc nhập không giữ khóa nào của chúng và chỉ cập nhật `project.reference` của trạng thái mới nhất. Tốc độ khung lấy lúc bắt đầu nhập; đổi tốc độ sau đó không chia lại video (câu hỏi 3). Đóng bảng không hủy; mở lại từ menu thì thấy tiến độ.
- `onReferenceCancel()`: hủy, đóng bảng. `onReferenceChange(opacity, visible)`: đổi ngay, đánh dấu `referenceStale` (tính vào `updateSaveStatus()`, để màn không báo đã lưu khi chưa ghi), vòng tự lưu ghi qua `saveReferenceOf` như tốc độ khung. `onReferenceRemove()`: mất ngay trên màn, ghi trên `workScope`; ghi không được thì hiện lại lớp, đánh dấu lại `referenceStale` nếu trước đó còn thay đổi chưa lưu, và báo.
- Không bước nào trong số này vào lịch sử hoàn tác, như âm thanh và onion skin (câu hỏi 5).
- `loadReference()` gọi cạnh `loadOnion()` ở nơi khung mở hay danh sách khung đổi: hủy lần đọc trước, bỏ kết quả về muộn (`ensureActive()` sau khi đọc), giữ nguyên ảnh khi cùng số ảnh (ảnh chụp không đọc lại ở mỗi khung), nhả ảnh khi ẩn. Trong bộ nhớ chỉ có một ảnh, tối đa khoảng 8 MB với ảnh 9:16, 15 MB với ảnh vuông.
- Hút màu và tô màu không thấy lớp này, như onion skin.
- `referenceShown` là nơi duy nhất quyết định vẽ hay không: có lớp, đang bật, đã đọc ảnh, không phát thử.
- Khôi phục sau khi hệ thống dừng app: bảng "Reference" chỉ mở lại khi dự án có lớp vẽ theo; độ mờ, công tắc và ảnh đọc từ dự án.

**Giao diện.** `EditorReferencePicker.kt`: `rememberReferencePicker` bọc `ActivityResultContracts.PickVisualMedia`, chặn quảng cáo tự hiện trước khi mở và thả ở dòng đầu của kết quả, kể cả khi không mở được, như `rememberEditorSoundLaunchers`. `EditorRoute` nhận nó qua tham số `referencePicker` để test trả lời thay hệ thống. `EditorSheets.kt`: `ReferenceSheetBody` dùng lại `SheetFrame`, `EditorSlider`, `SwitchRow`; nút viền cao 48 dp, bo 14 dp, chữ `onSurface`, viền `outline` theo số liệu thiết kế. Khi đang nhập, thân bảng chỉ có dòng "Importing… 34 / 120 frames" và nút "Cancel import".

Chuỗi mới, cùng tên ở `values` và `values-vi`:

| Tên | Tiếng Anh | Tiếng Việt |
| --- | --- | --- |
| `editor_sheet_reference` | Reference | Lớp vẽ theo |
| `editor_reference_show` | Show reference | Hiện lớp vẽ theo |
| `editor_reference_hint` | Trace over a photo or video. It is not exported. | Vẽ theo ảnh hoặc video. Lớp này không có trong file xuất. |
| `editor_reference_remove` | Remove reference | Bỏ lớp vẽ theo |
| `editor_reference_importing` | Importing… | Đang nhập… |
| `editor_reference_importing_count` | Importing… %1$d / %2$d frames | Đang nhập… %1$d / %2$d khung |
| `editor_reference_cancel` | Cancel import | Hủy nhập |
| `editor_reference_not_usable` | This photo or video can't be used. | Không dùng được ảnh hoặc video này. |
| `editor_reference_no_space` | Storage is full. Free up space to import. | Bộ nhớ máy đã đầy. Hãy giải phóng bộ nhớ để nhập. |
| `editor_reference_failed` | Couldn't import. Try again. | Chưa nhập được. Hãy thử lại. |
| `editor_reference_not_removed` | Couldn't remove the reference. | Chưa bỏ được lớp vẽ theo. |
| `editor_reference_no_picker` | Couldn't open the photo picker. | Không mở được trình chọn ảnh. |

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/ReferenceReader.kt` | Giao diện đọc ảnh, video |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/AndroidReferenceReader.kt` | `BitmapFactory`, `ExifInterface`, `MediaMetadataRetriever` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/ReferenceStore.kt` | Giao diện kho, `ReferenceImport`, `ReferenceFailure` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultReferenceStore.kt` | Nhập, bỏ, lưu, đọc ảnh |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/ProjectWrites.kt` | `projectJsonLock`, `saysDeviceFull` chuyển ra dùng chung, `toSaveOutcome` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/ReferencePlacement.kt` | Hàm thuần: số ảnh của khung, vị trí, vẽ |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorReferencePicker.kt` | `rememberReferencePicker` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | Kế thừa `ReferenceStore`, KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Tham số `references`, ủy quyền; bỏ hai hàm đã chuyển đi |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/di/EditorModule.kt` | Hai `@Binds` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | Trường, hiệu ứng mới, `ReferenceProgress` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `EditorSheet.REFERENCE` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Các hàm ở mục 3.1 |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Vẽ lớp vẽ theo dưới onion skin |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Bảng "Reference", dòng "Import" gọi `onImportClick`, KDoc của menu |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | `EditorRoute` nối bộ chọn, thông báo, hành động; thẻ test |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 12 chuỗi mới |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Bản tiếng Việt cùng tên |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/AndroidReferenceReaderTest.kt` | Test đọc ảnh, video |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultReferenceStoreTest.kt` | Test kho |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorReferenceTest.kt` | Test ViewModel và hàm thuần |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorReferenceSheetTest.kt` | Test bảng, canvas, bộ chọn |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | Phần `ReferenceStore` của `FakeEditorRepository` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Chỉ phần dựng: tham số `references` ở bốn chỗ; hai bản giả thành `internal` để `DefaultReferenceStoreTest` dùng |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorMoreMenuTest.kt` | Mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Mục 3.5; hai test mới; bộ chọn giả |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Bốn screenshot test |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_reference_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_reference_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_reference_small.png` | Ảnh chuẩn mới, khung thấp |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_reference-importing_light.png` | Ảnh chuẩn mới, đang nhập |
| Tạo | `docs/features/editor/design/review/EditorScreen_reference_light_compare.png` | Do `scripts/design-compare.sh editor` sinh |
| Tạo | `docs/features/editor/design/review/EditorScreen_reference_dark_compare.png` | Do `scripts/design-compare.sh editor` sinh |
| Sửa | `docs/features/editor/design/review/summary.md` | Hai dòng `reference` do script ghi |

Nơi khác nhắc tới `docs/features/editor/design/review/summary.md`: `.github/workflows/device-session.yml`, `scripts/design-compare/DesignCompare.java`, `scripts/device-session.sh`, `scripts/tests/run.sh`. Không bị ảnh hưởng: chúng dùng tên chung `summary.md` (báo cáo của phiên máy, hay chính script sinh tệp này), không đọc nội dung hai dòng `reference`.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: không thêm; nằm trong cờ `EDITOR` đã có.
- Quảng cáo: không thêm vị trí. Rời app sang bộ chọn thì chặn quảng cáo tự hiện bằng `rememberAdSuppression`, như bộ chọn nhạc.
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. `PickVisualMedia` không cần quyền từ API 26 tới 36: máy có Photo Picker (Android 13 trở lên, Android 11 và 12 có bản cập nhật, hay bản qua Google Play services) thì mở nó, máy khác thì thư viện tự chuyển sang bộ chọn tài liệu `ACTION_OPEN_DOCUMENT`; cả hai cấp quyền đọc cho đúng tệp được chọn. App chép xong ngay nên không cần giữ quyền lâu dài. Không thêm: `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_EXTERNAL_STORAGE`, `CAMERA`.
- **Thư viện và SDK:** Không thêm. `PickVisualMedia` thuộc `androidx.activity`, đã dùng ở `NewProjectScreen` của `:feature:projects` và `EditorSoundLaunchers`; `MediaMetadataRetriever`, `android.media.ExifInterface` thuộc nền tảng.

### 3.4. Phương án dự phòng

Không có. Điểm chưa chắc duy nhất là tốc độ lấy khung từ video thật, mà phiên cloud không đo được, nên không có dấu hiệu nào để phiên tự chuyển hướng. Cách xử lý nếu máy thật chậm ở câu hỏi 6.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Dòng "Import" báo "Coming soon" | `onImportClick()` mở bộ chọn hoặc bảng | `EditorRouteTest.comingSoon_showsMessage` | Giữ tên, chuyển sang dòng chưa làm còn lại: mở menu, bấm `REPLAY_TOUR` (T-038), thông báo "Coming soon" hiện |
| Dòng "Import" gọi `onMoreComingSoon` | Gọi `onImportClick` | `EditorMoreMenuTest.moreMenu_unbuiltRows_callComingSoon` | Giữ tên. Câu mới: bấm `REPLAY_TOUR` thì `comingSoon == 1`; bấm `SOUND` rồi `IMPORT` thì `soundOpens == 1`, `imports == 1`, `comingSoon` vẫn 1; câu "no switch turned" giữ nguyên |
| Menu sáu dòng, thứ tự, chữ, vùng chạm | Không đổi | `EditorMoreMenuTest.moreMenu_sixRows_inDesignOrder_withText` và các test khác của menu | Giữ |
| Onion skin vẽ dưới layer | Vẫn vậy, thêm lớp vẽ theo ở dưới nó | `FrameContentTest`, `EditorOnionSheetTest`, ảnh chuẩn `onion-settings` | Giữ: không có lớp vẽ theo thì hình không đổi |
| Khóa và báo đĩa đầy của kho | Chuyển tệp, không đổi hành vi | `DefaultEditorRepositoryTest` (ghi song song hai kho, đĩa đầy khi thêm âm thanh) | Giữ mọi câu; chỉ thêm tham số `references` khi dựng (ADR-0029) |
| Lớp vẽ theo không có trong khung xuất | Không đổi | `StoreFrameRendererTest` (dự án có và không có `reference` cho cùng ảnh) của `:core:project` | Giữ, là bằng chứng của tiêu chí 4 |

Khi T-038 làm xong "Replay tour", menu không còn dòng nào chưa làm; plan T-038 xử lý tiếp hai test đầu.

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-12, tiêu chí 1: bộ chọn mở, không hỏi quyền | Compose UI test | `EditorReferenceSheetTest.picker_isThePhotoPicker_forPhotosAndVideos_asksNoPermission`: intent là `MediaStore.ACTION_PICK_IMAGES`, không có `type`, `lastRequestedPermission` là null. `picker_holdsAdsAroundIt_alsoWhenNoneOpens`: thứ tự hold, launch, release, kết quả; không mở được thì hold, launch, release, unavailable |
| KB-12, tiêu chí 1 và 5: menu tới bảng | Compose UI test | `EditorRouteTest.import_picked_opensSheet_remove_closesIt`; `EditorReferenceTest.import_noReference_opensPicker_withOne_opensSheet` |
| KB-12, tiêu chí 6: đóng bộ chọn | Unit test | `EditorReferenceTest.picker_closed_changesNothing` |
| KB-12, tiêu chí 2: ảnh dưới layer | Compose UI test | `EditorReferenceSheetTest.canvas_showsItFaint_underTheLayers_onlyWhereItIs`: đỏ 40% trên trắng là (255, 153, 153); ngoài ảnh là trắng; có layer đè thì là màu layer |
| KB-12, tiêu chí 2: đọc ảnh | Unit test | `AndroidReferenceReaderTest.photo_oneImage_longSide1920`, `photo_small_notEnlarged_transparentIsWhite`, `turn_ofEveryOrientation`, `sample_neverUnderTheKeptSide`, `notAnImage_isNull_withoutTheAddressInTheLog` |
| KB-12, tiêu chí 3: chia video, 10 giây | Unit test | `AndroidReferenceReaderTest.video_oneImageABeat_atTheirTimes` (250 ms ở 12 fps là 3 ảnh đúng mốc), `imageCount_tenSecondsAtMost` (60 giây là 120 ảnh ở 12 fps, 300 ở 30 fps), `video_frameMissing_keepsTheOneBefore_noFirstFrame_isNull` |
| KB-12, tiêu chí 3: hiện theo khung | Unit test | `EditorReferenceTest.video_imageFollowsTheBeatOfTheFrame_goneOnceOver`, `imageIndex_countsHolds`, `lateImageOfAnotherFrame_isDropped`, `photo_readOnceForEveryFrame`, `place_wholeImage_inTheMiddle` |
| KB-12, tiêu chí 4: mờ, ẩn hiện, được lưu | Unit test | `EditorReferenceTest.opacityAndSwitch_shownAtOnce_savedByTheRound_notUndoable`, `playing_doesNotShowIt`; `DefaultReferenceStoreTest.save_onlyOpacityAndSwitch_neverBringsALayerBack` |
| KB-12, tiêu chí 4: không có trong file xuất, có trong sao lưu | Test có sẵn của `:core:project` | `StoreFrameRendererTest`, `ReferencedFilesTest`, `DefaultProjectBackupTest` |
| KB-12, tiêu chí 5: bảng | Compose UI test | `EditorReferenceSheetTest.sheet_controlsReport`, `sheet_removeButton_atTheDesignsPlace` (nút cao 48 dp, cách trái 24 dp, bảng cao 290 ± 8 dp) |
| KB-12, tiêu chí 5: bỏ lớp, nét không đổi | Unit test | `EditorReferenceTest.remove_layerGoes_strokesStay_failureBringsItBack`; `DefaultReferenceStoreTest.remove_projectFirst_thenFiles_failureKeepsBoth`. Trong test đầu, đổi độ mờ thành 70% ngay trước khi bỏ: sau lần bỏ lỗi thì vòng lưu ghi 70% |
| KB-12, trường hợp đặc biệt: nhập lỗi thì dự án như cũ, có thông báo | Unit test, Compose UI test | `DefaultReferenceStoreTest.import_filesFirst_projectLast_withProgress`, `import_notUsable_afterSomeImages_leavesNothing`, `import_diskFull_orJsonNotWritten_leavesNothing`, `import_whenOneIsThere_changesNothing`; `EditorReferenceTest.importFails_saysWhy_sheetCloses`; `EditorRouteTest.importFails_showsMessage` |
| Hai lần nhập chồng nhau trong một màn, và thao tác khác khi đang nhập | Unit test | `EditorReferenceTest.importRunning_secondPickDropped_drawingGoesOn`: giữ lần đầu chưa xong (kiểm tiến độ 3/12 trước), lần hai không tới kho; vẽ nét, thêm khung, hoàn tác rồi mới thả lần đầu: lớp được thêm, nét còn, 48 khung. Đột biến: bỏ điều kiện `referenceImport != null` ở `onReferencePicked` thì test đỏ |
| Lần nhập của màn vừa rời và của màn mở lại | Unit test | `DefaultReferenceStoreTest.import_cancelled_deletesItsFiles_beforeTheNextOneWrites`: hai kho trên một dự án, lần đầu đã ghi hai ảnh và đứng chờ, lần hai chưa đọc; hủy lần đầu thì ba ảnh đều của lần hai. Đột biến: thay `referenceLock(id)` bằng khóa riêng mỗi lần thì test đỏ |
| Ảnh của khung cũ về muộn | Unit test | `EditorReferenceTest.lateImageOfAnotherFrame_isDropped`. Đột biến: bỏ `ensureActive()` sau khi đọc thì test đỏ |
| Hủy, rời màn | Unit test | `EditorReferenceTest.cancel_stopsImport_nextOneIsNotTouchedByIt`, `screenLeft_stopsImport`; `AndroidReferenceReaderTest.video_cancelled_stopsBeforeTheNextFrame` |
| Hệ thống dừng app sau bộ chọn, hay khi bảng đang mở | Unit test | `EditorReferenceTest.pickedWhileOpening_waitsForTheProject`, `appStopped_sheetComesBack_onlyWithALayer` |
| Trạng thái đang nhập | Compose UI test, screenshot test | `EditorReferenceSheetTest.sheet_whileImporting_progressAndCancelOnly`; `EditorScreen_reference-importing_light.png` (chữ tĩnh, không vòng quay nên không cần dừng đồng hồ) |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `EditorScreen_reference_small.png` |
| Đúng thiết kế | Screenshot test cùng tên với từng ảnh thiết kế, `scripts/design-compare.sh editor` | `EditorScreen_reference_light.png`, `EditorScreen_reference_dark.png`. Ảnh thiết kế của ticket khác (T-018, T-019, T-022, T-023, T-024, T-025, T-026, T-027, T-028, T-029, T-030, T-031, T-032, T-033, T-034, T-035, T-037, T-038, T-039, T-041, T-060, T-062): `EditorScreen_drawing_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_brush-locked_dark`, `EditorScreen_camera_light`, `EditorScreen_camera_dark`, `EditorScreen_color-picker_light`, `EditorScreen_color-picker_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_frame-rate_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layers_light`, `EditorScreen_layers_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_more-menu_light`, `EditorScreen_more-menu_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_playing_light`, `EditorScreen_playing_dark`, `EditorScreen_ruler_light`, `EditorScreen_ruler_dark`, `EditorScreen_sound_light`, `EditorScreen_sound_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_symmetry_light`, `EditorScreen_symmetry_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tour_light`, `EditorScreen_tour_dark` |
| Hủy đúng lúc đang ghi `project.json` | Unit test | `DefaultReferenceStoreTest.import_cancelledWhileProjectIsWritten_leavesNothing_nextOneWorks`: chặn lần ghi, hủy, thả; `reference` là null, không còn tệp, lần nhập sau là `Added`. Đột biến: bỏ bước ghi lại thì đỏ |
| Khung đứng trước đổi thì ảnh của khung mở đổi | Unit test | `EditorReferenceTest.holdOrDeleteBeforeTheOpenFrame_changesItsImage`: mở khung 2, giữ khung 1 thành 2×, ảnh đọc từ số 1 sang số 2; hoàn tác thì về số 1; xóa khung 1 thì về số 0. Đột biến: bỏ `loadReference()` ở nhánh giữ nguyên khung của `applyFrames` thì đỏ |
| Ảnh không đọc được, hết bộ nhớ | Unit test | `EditorReferenceTest.imageUnreadable_orNoMemory_nothingShown_screenGoesOn`: kho giả ném `IOException`, rồi `OutOfMemoryError`; đối chứng: lần đọc sau thì ảnh hiện |
| Lưu độ mờ không thành thì thử lại | Unit test | `EditorReferenceTest.referenceNotSaved_triedAgainNextRound`: `saveReferenceOutcome` lỗi ở vòng đầu, vòng sau ghi đúng 70% |
| Chưa ghi độ mờ thì không báo đã lưu | Unit test | `EditorReferenceTest.opacityNotSaved_undoOfTheOnlyStroke_staysUnsaved`. Đột biến: bỏ `referenceStale` khỏi `updateSaveStatus()` thì đỏ |
| Bỏ lớp: mất ngay trên màn, rời màn vẫn bỏ xong | Unit test | `EditorReferenceTest.remove_goneAtOnce_finishedAfterTheScreenIsLeft`: chặn lần ghi, rời màn rồi mới thả. Đột biến: đổi `workScope` thành `viewModelScope` thì đỏ |
| Hai kho ghi cùng `project.json` | Unit test | `DefaultReferenceStoreTest.frameRateSaved_whileTheLayerIsWritten_bothStay`: hai kho thật, tốc độ khung lưu lúc lớp vẽ theo đang ghi, cả hai còn. Đột biến: khóa riêng cho `DefaultReferenceStore` thì đỏ |
| Video lớn thu về 1280 px | Unit test | `AndroidReferenceReaderTest.video_larger_longSide1280` (3840 × 2160). Đột biến: bỏ giới hạn `VIDEO_MAX_SIDE` khi hỏi khung thì đỏ |
| Video hỏng | Unit test | `AndroidReferenceReaderTest.video_noDuration_orUnreadable_isNull` (không có độ dài; `setDataSource` ném lỗi); `video_releaseFails_keepsTheResult` |
| Xoay EXIF trên điểm ảnh | Unit test | `AndroidReferenceReaderTest.photo_turnedByExif_pixelsInPlace`: ảnh hai màu, hướng 6 và 5, so màu ở bốn góc |
| Giải mã video thật, tốc độ, xoay | Kiểm tra thủ công (máy thật: khác, bộ giải mã video của máy; Robolectric chỉ trả khung giả) | Bản staging, dự án 12 fps: quay dọc một video hơn 10 giây bằng máy, nhập; ghi thời gian từ lúc chọn tới lúc xong. Khung 1, 13, 25 phải khớp giây 0, 1, 2 của video, đúng chiều, màu không cháy (thử thêm một video HDR nếu máy quay được). Lật nhanh qua các khung: ảnh nền có nháy trắng không. Nhập lại, bấm "Cancel import" giữa chừng, rồi nhập lần nữa. Nhập rồi bấm Back khi đang chạy, mở lại dự án: không có lớp vẽ theo |
| Bộ chọn thật, ảnh chụp dọc | Kiểm tra thủ công (máy thật: khác, giao diện bộ chọn tùy bản Android và hãng) | Mở "Import": bộ chọn có cả ảnh và video, không hộp hỏi quyền. Chọn ảnh chụp dọc: ảnh đứng thẳng. Làm trên một máy Android 13 trở lên và một máy cũ hơn nếu có. Xuất dự án: file xuất không có ảnh |
| So ảnh với thiết kế | Kiểm tra thủ công (người: xem ảnh chuẩn) | Xem hai ảnh `_compare.png` |

**Kịch bản emulator: không thêm.** Bước mở bộ chọn cần chờ đúng màn hình của bộ chọn rồi mới gửi Back; nếu Back tới trước thì app rời màn vẽ và phần sau của tệp hỏng. Nội dung màn đó tùy ảnh hệ thống của CI và chưa thử được ở phiên soạn plan. Tổng `timeout:` của các tệp cũng đã vượt ngân sách (`T-024-to-mau.txt` dùng 198/290 giây, `T-025-hinh-va-chu.txt` 243/290), và emulator CI không có sẵn video để nhập. Phần đi từ menu tới bảng đã có test JVM trên ViewModel thật.

Ghi ảnh chuẩn: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --tests '*EditorScreenScreenshotTest.reference*' --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có bốn ảnh của mục 3.2.

Ngoài các test ở bảng trên, `DefaultReferenceStoreTest.import_cancelledWhileProjectIsWritten_notTakenBack_keepsItsFiles` kiểm nhánh ghi lại cũng lỗi: `project.json` còn nhắc tới lớp thì các tệp ảnh được giữ. Đột biến: vẫn xóa tệp ở nhánh này thì đỏ.

**Ngoại lệ viết test trước:** `ProjectWrites.kt` (chuyển chỗ, test có sẵn của kho giữ hành vi), chuỗi hiển thị, `EditorModule.kt`.

### 4.1. Chạy thử

- **Đã chạy thử:** 2026-12-23, code và test đủ theo mục 3.1, 3.2, 4 trên `origin/main` 169a9d6, nhánh `trial/T-036-nhap-anh-video` (mục 3.1), máy macOS. Gồm cả phần thêm sau rà soát độc lập. Dùng đúng các API của plan: `PickVisualMedia`, `MediaMetadataRetriever.getScaledFrameAtTime`, `BitmapFactory`, kho dự án giả.
- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests '*EditorReference*' --tests '*ReferenceReaderTest' --tests '*ReferenceStoreTest' --tests '*EditorMoreMenuTest' --tests '*EditorRouteTest' --max-workers=2`.
- **Đỏ trên khung rỗng** (main của `e42ce2e`, test của `d4bebcc`): 112 test, 50 đỏ: `EditorReferenceTest` 20 trên 21, `AndroidReferenceReaderTest` 11 trên 13, `DefaultReferenceStoreTest` 10 trên 10, `EditorReferenceSheetTest` 6 trên 6, `EditorMoreMenuTest.moreMenu_unbuiltRows_callComingSoon`, `EditorRouteTest.import_picked_opensSheet_remove_closesIt` và `importFails_showsMessage`. Ba test mới qua sẵn vì chúng kiểm "không có gì xảy ra": `picker_closed_changesNothing`, `notAnImage_isNull_withoutTheAddressInTheLog`, `video_noDuration_orUnreadable_isNull`.
- **Qua với code** (`d4bebcc`): mọi test của lệnh trên qua: `AndroidReferenceReaderTest` 13, `DefaultReferenceStoreTest` 10, `EditorReferenceTest` 21, `EditorReferenceSheetTest` 6, `EditorMoreMenuTest` 17, `EditorRouteTest` 45.
- **Lỗi của rà soát, tái hiện trước khi sửa:** trên code thử cũ, `import_cancelledWhileProjectIsWritten_leavesNothing_nextOneWorks`, `video_releaseFails_keepsTheResult` và `remove_layerGoes_strokesStay_failureBringsItBack` (câu mới về độ mờ) đỏ; sửa xong thì qua. Các test còn lại thêm sau rà soát qua ngay, vì code cũ đã đúng ở đó.
- **Đột biến:** ba đột biến của lần thử đầu (mục 4) làm đỏ đúng test của chúng. Năm đột biến thêm, mỗi cái làm đỏ đúng một test: bỏ bước ghi lại, xóa tệp dù ghi lại lỗi, không bắt lỗi của `release()`, không đánh dấu lại `referenceStale`, bỏ `loadReference()` trong `applyFrames`.
- **Rà soát lại:** `opacityNotSaved_undoOfTheOnlyStroke_staysUnsaved` đỏ trên `f71004f`, qua khi `updateSaveStatus()` tính cả `referenceStale`. Ba test kia qua ngay, và ba đột biến của chúng (mục 4: `viewModelScope`, khóa riêng, bỏ giới hạn 1280 px) mỗi cái làm đỏ đúng một test.
- **Ảnh chuẩn:** ghi bốn ảnh, không ảnh nào khác đổi. Đã mở cả bốn ảnh: bảng khớp thiết kế, ở khung thấp dòng giải thích xuống hai dòng và nút "Remove reference" hiện trọn.
- **`scripts/check.sh`:** qua trên code thử đầy đủ ("Cổng chất lượng: QUA", mã thoát 0), khoảng 11 phút; gồm ktlint, lint, mọi unit test và so ảnh chuẩn của mọi module.
  Tổng 4616 test, 0 lỗi (`:feature:editor` 1173), trên `d4bebcc`.
- **`scripts/design-compare.sh editor`:** `EditorScreen_reference_light` lệch 9,6%, `EditorScreen_reference_dark` 12,2%, `summary.md` chỉ đổi hai dòng `reference`. Lệch nhiều hơn các ảnh khác vì canvas có màu bị dịch lên khi không có dải quảng cáo; thiết kế còn tô xanh quả bóng và không đánh dấu công cụ đang chọn. Bảng cao hơn thiết kế khoảng 6 dp, vì `SwitchRow` dùng chung cao tối thiểu 48 dp (vùng chạm) còn thiết kế vẽ 42 dp; giữ như các bảng khác.
- **Chưa chứng minh được:** Robolectric trả khung giả, nên chưa biết tốc độ, chiều xoay và màu của video thật, và chưa đo dung lượng ảnh; nhánh API 26 (`getFrameAtTime`) chưa có test vì test chạy ở API 35.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Đã xét điểm 3 (không thêm quyền), 7 (không sửa `:core:*`, chỉ dùng API có sẵn của `:core:project`, `:core:ads`), 9 (trường `reference` và tệp `reference/` đã có trong định dạng v1).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Nhiều phần của một module; đổi `EditorRepository`, `EditorSheetActions`, `EditorUiState.Ready`, `EditorRoute` |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế đã chốt; thiếu trạng thái đang nhập và vài chi tiết (câu hỏi 1 tới 5) |
| C. Khả năng kiểm chứng tự động | 2 | Logic, kho, giao diện có test JVM; giải mã video thật và bộ chọn thật phụ thuộc máy |
| D. Ảnh hưởng chéo | 2 | Sửa các file mà T-037, T-038 cũng sửa |
| E. Độ mới của kỹ thuật | 2 | Lấy khung video lần đầu dùng trong dự án, API phổ biến; bộ chọn và ghi tệp theo mẫu đã có |
| **Tổng** | 9 | **Mức: Cao**, cần duyệt chéo |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có ngoài `:feature:editor`.
- Task khác trong sprint có thể xung đột: T-037 (camera ảo) sửa `EditorViewModel.kt`, `EditorCanvas.kt`, `EditorSheets.kt`; lớp vẽ theo phải đi cùng camera hay đứng yên là việc của plan T-037. T-038 (hướng dẫn) sửa menu "thêm" và hai test ở mục 3.5.
- Đề xuất thứ tự chạy: T-036 trước T-037 và T-038.

## 7. Điều kiện dừng riêng

- Phải sửa `:core:project` hay thêm trường vào `ReferenceLayer` mới làm được: dừng, vì plan này được chấm với giả định không chạm lược đồ.
- Ảnh chuẩn nào ngoài bốn ảnh `reference` đổi: dừng.

## 8. Câu hỏi cho người duyệt

1. **Phát thử có hiện lớp vẽ theo không?** Spec chưa nói.
   - Đề xuất của AI: không hiện. Phát thử cho xem kết quả như file xuất, và khung phát của T-035 đã gộp sẵn nền nên muốn chèn lớp này vào giữa phải đổi cách vẽ khung phát.
2. **Ảnh khác tỷ lệ canvas thì đặt thế nào?** Thiết kế chỉ vẽ ảnh cùng tỷ lệ.
   - Đề xuất của AI: hiện trọn ảnh ở giữa, chừa khoảng trống, để người vẽ thấy đủ thứ cần vẽ theo. Cách kia là phủ kín rồi cắt giữa như nền "Photo".
3. **Video và số khung của dự án:** dài hơn, ngắn hơn, hay đổi tốc độ khung sau khi nhập thì sao?
   - Đề xuất của AI: không tự thêm khung; phần dư giữ lại và hiện khi thêm khung; hết video thì khung sau không có ảnh; đổi tốc độ khung thì mỗi nhịp vẫn giữ ảnh cũ (nhập ở 12 fps rồi đổi sang 24 fps thì video nền chạy nhanh gấp đôi), muốn chia lại thì bỏ rồi nhập lại. Chia lại tự động cần giữ video gốc trong dự án và thêm trường vào lược đồ (điểm chặn 7 và 9).
4. **Trạng thái đang nhập chưa có trong thiết kế.** Video 120 tới 300 khung có thể mất nhiều giây.
   - Đề xuất của AI: bảng "Reference" mở ngay, hiện "Importing… 34 / 120 frames" và nút "Cancel import" cùng kiểu nút viền; đóng bảng thì việc nhập vẫn chạy, rời màn thì hủy. Ảnh mẫu là `EditorScreen_reference-importing_light.png` của mục 4.
5. **Hoàn tác có gồm nhập, bỏ lớp vẽ theo không?** KB-11 không liệt kê.
   - Đề xuất của AI: không, như âm thanh và onion skin; bỏ nhầm thì nhập lại.
6. **Tốc độ lấy khung video chưa đo trên máy thật.** `OPTION_CLOSEST` tua lại từ khung khóa cho mỗi ảnh, nên có thể chậm.
   - Đề xuất của AI: chấp nhận cho ticket này vì có tiến độ và nút hủy; dev đo ở bước máy thật. Quá 30 giây cho video 1080p dài 10 giây ở 12 fps thì mở ticket giải mã tuần tự bằng `MediaCodec`; chậm thì không chặn phát hành, vì hủy được và không treo màn. Dev đo trên máy Redmi đang dùng để thử, Android 15.
7. **Tách ticket?** Phần video là nguồn của gần hết rủi ro C và E; chỉ làm ảnh thì khoảng 6 điểm, mức Trung bình.
   - Đề xuất của AI: giữ một ticket, vì phần video chỉ thêm khoảng 60 dòng trong bộ đọc, còn kho và bảng dùng chung. Muốn hạ mức rủi ro thì tách "video" thành ticket sau; khi đó bộ chọn dùng `ImageOnly`.
8. **Phần xoay ảnh theo EXIF bị lặp** với `PhotoPreparer` của `:feature:projects`.
   - Đề xuất của AI: chấp nhận lặp khoảng 15 dòng ở ticket này; chuyển vào một module core là điểm chặn 7, để ticket dọn riêng.

9. **Phiên tự chạy lấy code từ nhánh thử hay viết lại từ đầu?** Code đủ đã có trên GitHub (mục 3.1).
   - Đề xuất của AI: lấy từ nhánh thử theo mục 3.1, như T-034 và T-035, vì đúng code đó đã qua `scripts/check.sh` và rà soát.
10. **Dung lượng và tệp dư:** ảnh giữ cạnh dài tối đa 1920 px (JPEG 90), ảnh của video 1280 px (JPEG 80), nên một video 10 giây thêm khoảng 12 tới 60 MB vào dự án và vào file sao lưu `.frameloop` (ước tính, chưa đo). App bị hệ thống dừng giữa lúc nhập thì các ảnh đã chép nằm lại tới khi xóa dự án.
   - Đề xuất của AI: chấp nhận cả hai; bước máy thật ghi lại dung lượng thật. Dọn tệp dư khi mở dự án thì làm ở ticket sau nếu đo thấy đáng.

**Rà soát độc lập (2026-12-23, trên `be53c34`):** 1 chặn, 5 nên sửa, 6 ghi chú; các lỗi hành vi tìm ra bằng đọc code, chưa tái hiện. Đã sửa cả plan lẫn code thử: hủy đúng lúc ghi `project.json` (điểm chặn); đủ chuỗi tiếng Việt; bỏ lớp lỗi thì giữ thay đổi độ mờ; test cho khung đứng trước; test các nhánh lỗi; lỗi khi đóng bộ đọc video. Ghi chú còn lại: ticket ghi `risk: low` trong khi plan ở mức Cao, người duyệt đổi khi duyệt; nhánh API 26 chỉ kiểm được trên máy Android 8.0, có máy thì nhập một video ở bước máy thật.

**Rà soát lại (2026-12-23, plan `90faec6`, code `f71004f`):** 0 chặn, 5 nên sửa, 8 ghi chú. Đã sửa cả năm: trạng thái lưu thiếu `referenceStale` (lỗi thật, tái hiện bằng test trước khi sửa); test cho khóa chung của hai kho; test bỏ lớp khi rời màn; test video lớn; hai tiêu chí KB-12 thiếu trong mục 2. Ghi chú còn lại, chấp nhận: khung lẻ của video lỗi thì dùng lại ảnh trước, không giới hạn số lần; hủy đúng lúc ghi mà ghi lại cũng lỗi thì phải mở lại dự án mới nhập tiếp được.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt bản `640e273` ngày 2026-12-23, trong phiên. AI ghi theo lời Nhật, nguyên văn: "Duyệt.", trả lời câu hỏi của AI: "Anh có duyệt plan T-036 ở bản `640e273` với cả 10 đề xuất trên, gồm duyệt chéo cho mức Cao và đổi rủi ro của ticket từ `low` sang `high`, để em ghi quyết định vào plan và ticket rồi merge PR #140 vào `main` không?" Mười câu ở mục 8 theo đề xuất của AI. Ngay trước câu hỏi đó AI đã nói phần sửa sau lần rà soát thứ hai chưa được rà soát lại.

## 10. Nhật ký thực hiện

### RUN-20261223-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #144, commit merge `290e08b`, 2026-12-23 16:11 UTC).
- **Nhánh, PR:** `claude/T-036-nhap-anh-video`, PR #144. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** phiên chính làm bước 3 tới 5 trong worktree riêng, lấy code từ nhánh thử `d4bebcc` theo mục 3.1: test và khung rỗng `688df87`, code `ec16d07`, ảnh chuẩn và ảnh so sánh `e4e36f6`. Áp sạch lên bản đã có T-055. Phần main và test của T-036 trùng nhánh thử.
- **Test viết trước:** test JVM mọi module trên khung rỗng: 50 đỏ, đúng phân bổ ở mục 4.1, không test nào của module khác đỏ.
- **Đột biến:** phiên không chạy lại; kết quả ở mục 4.1 là của lần chạy thử trên cùng code.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 6 ghi chú (báo cáo phiên, mục Cần người kiểm tra).
- **Kết quả CI:**
  - `scripts/check.sh` trên `e4e36f6`: "Test JVM: 4619 test, 0 lỗi. Ảnh screenshot: 250", "Cổng chất lượng: QUA".
  - `pr-check` 51374570212 xanh, một vòng.
  - `main-guard`: 51378268913 xanh (guard, ui-test).
- **Lệch so với plan:**
  - Không có tệp ngoài mục 3.2. Tệp test không đổi sau commit test.
  - ADR-0032/L5: `ktlintFormat` đổi định dạng khung rỗng ở commit test, không còn trong kết quả cuối.
  - Test cũ viết lại đúng câu ở mục 3.5: `EditorRouteTest.comingSoon_showsMessage`, `EditorMoreMenuTest.moreMenu_unbuiltRows_callComingSoon`.
- **Cần người xem:** bốn ảnh chuẩn mới; hai bước máy thật (video thật, bộ chọn thật).
