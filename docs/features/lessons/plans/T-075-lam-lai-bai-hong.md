---
ticket: T-075
title: Làm lại từ đầu bài học có dự án hỏng
status: done
version: 1
risk_score: 5
risk_level: medium
token_estimate: 5.4M         # trung vị cỡ S của scripts/token-usage.py estimate (19 task)
blocking_points: []
run_order: 1
reviewer: Nhật
cross_reviewer:
approved_at: 2027-01-01
lane:
---

# PLAN T-075: LÀM LẠI TỪ ĐẦU BÀI HỌC CÓ DỰ ÁN HỎNG

## 1. Tóm tắt

Khi bài đang dở có dự án hỏng hẳn, hộp thoại mở bài nói rõ và có nút "Start over" thay cho "Try again". Bấm nút thì app dựng lại bài từ bước 1 như một bài mới, bắt đầu xong mới xóa dự án hỏng. Lỗi đọc nhất thời và dự án của bản app mới hơn vẫn báo lỗi như hiện nay, không cho xóa. Mọi ca kiểm bằng test JVM.

## 2. Hiểu yêu cầu

Ticket xử lý kịch bản sau trong `features/lessons/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-4, trường hợp đặc biệt (thêm vào spec ngày 2027-01-01, câu hỏi 1) | Khi chạm bài đang làm dở mà tranh của bài bị hỏng, không đọc được, thì app báo rõ và cho làm lại từ bước 1; tranh hỏng chỉ bị xóa khi người dùng chọn làm lại, và sau khi bài mới đã dựng xong và được ghi là bài đang làm | Áp cho cả thẻ bài và "Next lesson", vì hai nơi dùng chung `LessonOpening` |
| KB-4, tiêu chí 2 | Khi chạm lại thẻ của bài đang làm dở thì màn vẽ mở bài ở bước đang làm, với các nét người dùng đã vẽ, mất tối đa 30 giây công như dự án thường (câu hỏi 8) | Không đổi: dự án còn đọc được thì không bao giờ bị xóa, kể cả khi người dùng đã bấm "Start over" |
| KB-6, tiêu chí 1 | Khi bấm "Next lesson" thì app mở bài tiếp theo trong màn vẽ như KB-3, không qua màn Bài học | Bài tiếp đang dở mà tranh hỏng thì hộp thoại mới hiện ngay ở màn Hoàn thành |

Thiết kế tham chiếu: không có thiết kế riêng. Hộp thoại dùng nguyên bố cục, màu và nút của `LessonsScreen_open-failed_*` (`features/lessons/design/screens/`), chỉ đổi chữ (câu hỏi 2).

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0019 (log), ADR-0031 (mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

Chỉ sửa `:feature:lessons`.

**1. `LessonOpener`:** `open(version, index, lessonId, startOver: Boolean = false)`, và kết quả mới `LessonOpenResult.Broken`: bài đang dở, dự án của nó hỏng hẳn, chưa đổi gì.

**2. `DefaultLessonOpener.resume`** nhận thêm `startOver`, xét kết quả đọc dự án:

| Kết quả đọc | Mở thường | `startOver` |
| --- | --- | --- |
| `Ok` | `Ready(resumed = true)` | `Ready(resumed = true)`: dự án còn đọc được thì mở nó, không xóa |
| `NotFound` | dựng bài mới | dựng bài mới |
| `Corrupt`, lý do `UNREADABLE_FILE` (lỗi đọc đĩa, có thể nhất thời) | `Failed` | `Failed` |
| `Corrupt`, lý do khác (đọc được trọn tệp, nội dung sai) | `Broken` | dựng bài mới |
| `NewerVersion` | `Failed` | `Failed`: tranh còn nguyên, cập nhật app là mở được |

Lý do khác `UNREADABLE_FILE` không thể là nhất thời: `project.json` được ghi vào tệp tạm, đồng bộ rồi mới đổi tên, nên không có lúc đọc thấy nửa tệp. `UNKNOWN_VERSION` cũng là hỏng: định dạng mới có bản 1, nên số nhỏ hơn 1 chỉ có khi tệp bị hỏng; định dạng có bản 2 thì phải xét lại. `when` liệt kê đủ từng `CorruptReason`, không dùng `else`, để lý do thêm sau này buộc người viết phải chọn.

`startOver` truyền qua `startNew` và `build` tới mọi lần gọi `resume`, vì `build` kiểm lại tiến độ ngay trước khi bắt đầu.

**3. Xóa dự án hỏng:** trong khối `NonCancellable` của `build`, sau `progressStore.start`, cùng chỗ với `deletePrevious`. Chỉ khi `startOver` và lần đọc cuối cùng trong `build`, ngay trước `start`, vẫn thấy dự án của lượt dở hỏng hẳn: xóa dự án đó bằng `ProjectRepository.delete`. Lần đọc đó ra `NotFound` thì không xóa gì. Tải gói lỗi, ghi lỗi hay hủy trước `start` thì dự án hỏng và tiến độ còn nguyên. Xóa lỗi thì chỉ ghi log cảnh báo, bài mới vẫn mở.

**Giới hạn chấp nhận:** app bị tắt giữa `start` và lúc xóa, xóa lỗi, hay kho tiến độ đọc ra rỗng đúng lúc đó thì dự án hỏng nằm lại trên máy; sau T-073 nó không hiện trong danh sách nên không có lối xóa. `deletePrevious` hiện có cũng vậy ở hai ca đầu. Chỉ tốn chỗ, không ảnh hưởng bài mới.

Sửa luôn chú thích của `LessonOpener.open` và `DefaultLessonOpener.resume`, vì hai chỗ này đang nói dự án không đọc được thì không đổi gì.

**4. `LessonOpening`:** `LessonOpeningUi.Broken(lessonId, title)` khi kết quả là `Broken`; `startOver(version, index)` chỉ chạy từ `Broken`, đi qua `start` như `retry`, nên vẫn kiểm cờ màn vẽ và danh sách còn bài đó. `retry` vẫn chỉ chạy từ `Failed`. `cancel` đóng hộp thoại, không đổi gì. Tải lại bị lỗi thì hộp thoại là `Failed`; "Try again" mở thường, nên lại tới `Broken` và người dùng chọn lần nữa.

**5. Giao diện:** `LessonOpenDialog` nhận thêm `onStartOver`, vẽ `Broken` bằng cùng khối với `Failed` (tách phần chung: chữ, nút chính). `LessonsScreen`, `LessonDoneScreen` nhận `onOpenStartOver`; hai ViewModel có `onOpenStartOver()`.

| Chuỗi | Tiếng Anh | Tiếng Việt |
| --- | --- | --- |
| Tiêu đề (có sẵn `lessons_open_failed_title`) | Couldn't open the lesson | Chưa mở được bài học |
| `lessons_open_broken_message` | Your drawing in this lesson is damaged and can't be read. You can do the lesson again from step 1. The damaged drawing will be deleted. | Tranh bạn vẽ trong bài này bị hỏng, không đọc được. Bạn có thể làm lại bài từ bước 1. Tranh hỏng sẽ bị xóa. |
| `lessons_open_start_over` | Start over | Làm lại từ đầu |
| Nút phụ (có sẵn `lessons_open_cancel`) | Cancel | Hủy |

**Log** (thẻ `Lessons`): "open: broken" mức cảnh báo; "open: start over" khi bấm nút; "open: broken project not deleted <lý do>". Không ghi tên bài, mã dự án hay đường dẫn. Sự kiện `lesson_start` của bài làm lại có `resumed` là `false`, như bài bắt đầu mới.

**Không làm:** hộp hỏi lại lần hai (lời trong hộp đã nói tranh hỏng bị xóa, và tranh đó không còn đọc được); tự làm lại mà không hỏi.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/data/LessonOpener.kt` | Tham số `startOver`, kết quả `Broken` |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/data/DefaultLessonOpener.kt` | Phân biệt hỏng hẳn, dựng lại, xóa dự án hỏng |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonOpening.kt` | `startOver`, kết quả `Broken` |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsUiState.kt` | `LessonOpeningUi.Broken` |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonOpenDialogs.kt` | Hộp thoại `Broken` |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsViewModel.kt` | `onOpenStartOver` |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsScreen.kt` | Nối `onOpenStartOver`; tag của nút mới trong `LessonsTestTags` |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonDoneViewModel.kt` | `onOpenStartOver` |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonDoneScreen.kt` | Nối `onOpenStartOver` |
| Sửa | `feature/lessons/src/main/res/values/strings.xml` | Hai chuỗi mới |
| Sửa | `feature/lessons/src/main/res/values-vi/strings.xml` | Hai chuỗi mới |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/Fakes.kt` | `FakeLessonOpener` nhận và ghi lại `startOver` |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/DefaultLessonOpenerTest.kt` | Test mới; đưa `RecordingAppLogger` ra thành trường của lớp để đọc log |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsViewModelTest.kt` | Test mới |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonOpenDialogsTest.kt` | Test mới; hàm `show` truyền `onStartOver` |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsRouteTest.kt` | Test mới |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonDoneRouteTest.kt` | Test mới |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsScreenScreenshotTest.kt` | Ba ảnh mới |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_open-broken_light.png` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_open-broken_dark.png` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_open-broken_small.png` | Ảnh chuẩn, khung thấp |

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới
- Quảng cáo: Không chạm. Bài làm lại mở như bài mới, nên `lesson_start_inter` hay `lesson_next_inter` được gọi đúng một lần như hiện nay
- Sự kiện phân tích: Không thêm; `lesson_start` đã có trong spec
- File R2: Không thêm; tải lại gói bài có sẵn nếu chưa có trên máy
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` đã chạy: 56 test nhóm "Cần xem trước", 701 test nhóm "Nên xem". Hầu hết khớp vì từ chung (`open`, `retry`, `cancel`, `Ready`, `Failed`) ở feature khác, chỉ xem tên. Các test của `:feature:lessons` chạm tới phần plan đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Dự án của bài dở có lý do hỏng khác `UNREADABLE_FILE`: `Failed` | "`Corrupt`, lý do khác": `Broken` | Không có test nào: `DefaultLessonOpenerTest.inProgress_unreadable_fails` chỉ dùng `UNREADABLE_FILE` và `NewerVersion` | Giữ nguyên test đó; nó thành test chặn cho hai ca không được làm lại |
| `Failed` có "Cancel" và "Try again" | Không đổi | `LessonOpenDialogsTest.failed_textsAndButtons`, `LessonsViewModelTest.openFails_retry_opens`, `LessonDoneRouteTest.nextFails_noAd_retry` | Giữ |
| Bài đã xong làm lại thì xóa dự án lần trước sau khi bắt đầu | Không đổi: "cùng chỗ với `deletePrevious`" | `DefaultLessonOpenerTest.done_startsAgain`, `done_oldProjectNotDeleted_stillOpens` | Giữ |

## 4. Kiểm thử

Test của `DefaultLessonOpener` dùng kho giả có sẵn: `store.results[<mã>]` đặt kết quả đọc, `log.calls` ghi thứ tự gọi.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-4, tranh hỏng: báo rõ, chưa đổi gì | Unit test | `DefaultLessonOpenerTest.inProgress_broken_toldAndKept`: với mọi `CorruptReason` trừ `UNREADABLE_FILE`, `open` trả `Broken`; tiến độ, kho và số lần tải không đổi. Trên code hiện tại là `Failed` |
| KB-4, làm lại từ bước 1 | Unit test | `DefaultLessonOpenerTest.startOver_newProject_thenOldDeleted`: `Ready(resumed = false)`, mã dự án mới, bước 0, kho chỉ còn dự án mới, hai lần gọi cuối là "start" rồi "delete" |
| KB-4, chỉ xóa khi bài mới đã dựng được | Unit test | `DefaultLessonOpenerTest.startOver_fails_oldKept`: gói không tải được, ghi ô lỗi, `start` lỗi, và hủy giữa lúc ghi ô: dự án hỏng vẫn trên máy, tiến độ như cũ, không còn dự án dở dang. Khung rỗng trả `Failed` ngay cũng đạt các câu đó, nên mỗi nhánh kiểm thêm đã tới chỗ gây lỗi: có một lần tải gói; `log.calls` có "file" hay "start"; nhánh hủy có hai dự án trên máy trước khi hủy. Cuối test bỏ lỗi rồi làm lại thì `Ready` |
| KB-4, tiêu chí 2: không xóa tranh còn đọc được | Unit test | `DefaultLessonOpenerTest.startOver_readableAgain_resumes`: dự án đọc được ở lần đầu, hay từ sau khi tải gói (đổi `store.results` trong `content.packFor`): `Ready(resumed = true)`, không "start", không "delete" |
| Như trên: chốt cuối ngay trước `start` | Unit test | `DefaultLessonOpenerTest.startOver_changesWhileBuilding_oldKept`: đổi `store.results` trong `store.onCall` khi gọi "project". Thành `Ok` thì `Ready(resumed = true)`; thành `UNREADABLE_FILE` thì `Failed`; cả hai: dự án vừa dựng đã bị bỏ, không "start", dự án cũ còn trên máy |
| Hủy trong lúc `start` | Unit test | `DefaultLessonOpenerTest.startOver_cancelDuringStart_newKept`: như `cancelDuringStart_projectKept`; dự án mới còn, dự án hỏng đã xóa, tiến độ trỏ dự án mới |
| Tiến độ đọc muộn khi mở thường | Unit test | `DefaultLessonOpenerTest.progressReadLate_broken_told`: hai lần đọc đầu rỗng (`progress.reads`), lần cuối thấy lượt dở hỏng: `Broken`, dự án vừa dựng bị bỏ, dự án hỏng còn |
| Như trên: lỗi nhất thời, bản mới hơn | Unit test | `DefaultLessonOpenerTest.startOver_unreadableOrNewer_fails`: `UNREADABLE_FILE` và `NewerVersion` trả `Failed` cả khi `startOver`, không đổi gì. Đối chứng trong cùng test: `INVALID_JSON` thì `Ready` |
| Không xóa được dự án hỏng thì bài mới vẫn mở | Unit test | `DefaultLessonOpenerTest.startOver_oldNotDeleted_stillOpens`: `projects.deleteFailure`, kết quả `Ready`, có một cảnh báo trong log không chứa mã dự án |
| Nhãn "Done" của bài đã xong còn nguyên | Unit test | `DefaultLessonOpenerTest.startOver_afterDone_bothOldProjectsDeleted`: bài có cả lượt đã xong và lượt dở hỏng: xóa cả hai dự án cũ, `completed` không đổi |
| Hộp thoại và nút | Unit test | `LessonsViewModelTest.openBroken_startOver_opens`: `opening` là `Broken`; `onOpenRetry` không làm gì; `onOpenStartOver` gọi opener với `startOver = true` đúng một lần, rồi `ready`. `onOpenStartOver` từ `Failed` hay khi không có hộp thoại thì không làm gì |
| Như trên: hủy, bài không còn trong danh sách, cờ màn vẽ tắt | Unit test | `LessonsViewModelTest.openBroken_cancel_changesNothing`, `startOver_lessonGoneFromList_dialogStays`, `startOver_editorOff_comingSoon` |
| Chữ và nút của hộp thoại | Compose UI test | `LessonOpenDialogsTest.broken_textsAndButtons`: đủ chữ tiếng Anh ở mục 3.1, "Start over" và "Cancel" gọi đúng hàm, không có "Try again". `broken_backCancels_outsideDoesNot`. `broken_small_largeFont_buttonsReachable`: khung `w360dp-h640dp`, cỡ chữ 2.0: cuộn tới được cả hai nút, chữ không bị cắt; chạy cả tiếng Anh và tiếng Việt |
| Nối ở màn Bài học | Compose UI test | `LessonsRouteTest.broken_startOver_adOnce_thenOpen`: quảng cáo không gọi khi `Broken`, gọi một lần sau khi làm lại xong, rồi mở màn vẽ |
| KB-6, tiêu chí 1: nối ở màn Hoàn thành | Compose UI test | `LessonDoneRouteTest.nextBroken_startOver_opens` |
| Giao diện | Screenshot test | `LessonsScreen_open-broken_light.png`, `LessonsScreen_open-broken_dark.png`, khung `w411dp-h891dp-xxhdpi`, chụp như `openFailed_light` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `LessonsScreen_open-broken_small.png` |

Không có bước kiểm tra thủ công: tệp của app nằm trong bộ nhớ riêng, người thử không làm hỏng được trên bản staging.

Ghi ba ảnh mới bằng `./gradlew :feature:lessons:recordRoborazziDebug :feature:lessons:testDebugUnitTest --rerun`, vì `scripts/check.sh` không tự ghi ảnh của `captureScreenRoboImage`. Chỉ giữ ba ảnh mới, trả mọi ảnh khác.

**Ngoại lệ viết test trước:** ba screenshot test (ảnh chuẩn chỉ có sau khi có code).

### 4.1. Chạy thử

Không cần (E dưới 2). Chưa có code thử.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Nhiều phần của `:feature:lessons`, đổi interface `LessonOpener` |
| B. Độ rõ của yêu cầu | 2 | Spec và thiết kế chưa có ca này (câu hỏi 1, 2) |
| C. Khả năng kiểm chứng tự động | 0 | Mọi ca có test JVM |
| D. Ảnh hưởng chéo | 1 | Dùng kho dự án nhưng không sửa; T-073 chờ task này |
| E. Độ mới của kỹ thuật | 0 | Theo mẫu `Failed` và `deletePrevious` đã có |
| **Tổng** | 5 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có.
- T-073 thêm trường `isLesson` có giá trị mặc định vào `ProjectReadResult.Corrupt` và `NewerVersion`, chỉ sửa `:core:project`: không xung đột. Code ở đây xét `reason`, không dựng kết quả bằng vị trí tham số ngoài test.
- Đề xuất thứ tự chạy: trước T-073, vì T-073 ẩn thẻ hỏng, là cách gỡ duy nhất hiện nay. Cùng một danh sách chạy được; T-075 dừng thì bỏ qua T-073.

## 7. Điều kiện dừng riêng

Phải xóa hay ghi đè một dự án còn đọc được, bị lỗi đọc đĩa, hay của bản app mới hơn để test qua thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Thêm ca này vào spec bài học, KB-4, trường hợp đặc biệt?** Spec đang `confirmed` và chưa nói bài dở có tranh hỏng thì làm gì.
   - Câu hỏi 8 của spec ghi "Không có nút 'làm lại' riêng cho bài dở ở bản đầu", nên phải ghi thêm ngoại lệ để hai câu không trái nhau.
   - App chỉ mất tệp mô tả dự án (`project.json`); ảnh từng khung có thể còn nguyên trên máy, nhưng app không có cách ghép lại. "Start over" xóa cả các ảnh đó.
   - Đề xuất của AI: thêm tiêu chí ở dòng đầu bảng mục 2; thêm vào câu 8 "trừ khi tranh của bài bị hỏng, không đọc được"; thêm một dòng trạng thái `open-broken` vào bảng màn hình ở mục 4 của spec. Anh đồng ý thì AI ghi vào spec cùng lúc ghi duyệt plan này.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01).
2. **Hộp thoại chưa có thiết kế. Dùng lại bố cục của hộp thoại lỗi mở bài, chỉ đổi chữ, được không?**
   - Đề xuất của AI: được. Chữ ở mục 3.1. Không vẽ thêm trên Figma.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01).
3. **Tệp không đọc được vì lỗi đọc đĩa kéo dài thì sao?** App không biết đó là lỗi nhất thời hay vĩnh viễn, nên vẫn chỉ có "Try again".
   - Đề xuất của AI: chấp nhận. T-073 cũng không nhận ra dự án này là bài học, nên thẻ của nó vẫn hiện trong danh sách dự án và người dùng xóa được; sau đó bài mở lại từ đầu.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01).

**Rà soát độc lập (2027-01-01, agent mới, chỉ đọc):** 0 chặn, 4 nên sửa, 9 ghi chú. Đã sửa cả bốn điểm nên sửa (test của chốt cuối, đối chứng cho khung rỗng, câu thêm vào spec, câu 8 của spec) và các ghi chú. Phần sửa chưa được rà soát lại.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật
- **Ghi chú:** Duyệt ngày 2027-01-01, trong phiên, AI ghi theo lời anh Nhật: "Đồng ý duyệt toàn bộ", trả lời câu hỏi: "Anh có đồng ý cả 7 đề xuất và duyệt ba plan T-075 (#206), T-073 (#203), T-069 (#204) không?"

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối, trên nhánh báo cáo của phiên (auto-run.md, bước 10). -->

### RUN-20270101-02, phiên bản plan 1

- **Kết quả:** đã merge (PR #208, commit merge `46dcb4b`, 2027-01-02 02:14 UTC).
- **Nhánh, PR:** `claude/T-075-lam-lai-bai-hong`, PR #208. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** phiên chính làm bước 3 tới 5. Test và khung rỗng `7dd8ae5`, code `c32b85e`, ba ảnh chuẩn và định dạng của ktlint `9b5821c`.
- **Test viết trước:** test JVM mọi module trên khung rỗng: 5200 test, 22 đỏ, đúng 22 test mới, đúng lý do. Commit code được đẩy trước khi có kết quả của lượt đỏ này (thông điệp commit ghi rõ); lượt đỏ chạy trên đúng cây file của commit test.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 3 ghi chú (báo cáo phiên, mục Cần người kiểm tra).
- **Kết quả CI:** cổng chất lượng cục bộ trên `9b5821c`: hai phần của `scripts/check.sh` chạy cùng lúc trong hai worktree, đều qua; 5203 test, 0 lỗi, 290 ảnh, chỉ thêm ba ảnh mới. `pr-check` 53232050579 xanh, một vòng. `main-guard`: xem Dòng thời gian của báo cáo phiên.
- **Lệch so với plan:** chi tiết test (bước 4): `broken_small_largeFont_buttonsReachable` tách thành hai hàm, tiếng Anh và tiếng Việt; cỡ chữ 2.0 đặt bằng `RuntimeEnvironment.setFontScale` rồi dựng lại activity, không bằng `LocalDensity` như danh sách chạy ghi, vì hộp thoại là cửa sổ riêng và lấy cỡ chữ từ context. Có câu đối chứng `fontScale` bằng 2. Thêm test `startOver_fromFailed_doesNothing` cho câu "từ `Failed` thì không làm gì" của mục 4.
- **Cần người xem:** ba ảnh chuẩn mới.
