---
ticket: T-053
title: Màn Hoàn thành bài học, sang bài tiếp, xuất hoạt hình
status: done                    # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 14.3M        # trung vị cỡ M của scripts/token-usage.py estimate (38 task)
blocking_points: [ads, analytics] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer: Nhật         # bắt buộc khi risk_level là high
approved_at: 2026-12-31
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-053: MÀN HOÀN THÀNH BÀI HỌC, SANG BÀI TIẾP, XUẤT HOẠT HÌNH

## 1. Tóm tắt

"Finish" ở bước cuối mở màn Hoàn thành thay cho màn Bài học. Màn này đánh dấu bài đã xong, ghi `lesson_complete`, hiện khung đầu của hoạt hình và dòng tóm tắt. "Next lesson" mở bài kế qua `lesson_next_inter`; "Export my animation" mở màn Xuất rồi quay về đây. Phần mở bài của T-052 được tách ra dùng chung. Kiểm bằng test JVM và ảnh chuẩn.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/lessons/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-5 | Qua bước cuối thì màn Hoàn thành hiện, đủ thành phần | Màn vẽ đã phát `LessonDone` sau khi lưu xong (T-039); vỏ app thay màn vẽ bằng màn mới |
| KB-5 | Đánh dấu đã xong; sự kiện chỉ một lần mỗi lần làm xong | `LessonProgressStore.complete` trả thời gian đúng một lần cho mỗi lượt làm, `null` ở các lần sau; chỉ ghi sự kiện khi khác `null` |
| KB-5 | Nút đóng và back về màn Bài học | Màn vẽ rời ngăn xếp ngay khi màn Hoàn thành mở |
| KB-5 | Cờ Xuất tắt thì không có nút xuất | Theo dõi cờ `EXPORT` bằng `Flow` |
| KB-6 | "Next lesson" mở bài kế, tối đa một interstitial | Cùng cách mở của KB-3 (tải, hộp thoại, lỗi, thử lại), chỉ khác vị trí `lesson_next_inter` |
| KB-6 | Bài cuối: không có "Next lesson", dòng tóm tắt không nhắc bài tiếp | Theo `LessonIndex.next`; câu "You finished every lesson" ở câu hỏi 1 |
| KB-7 | Xuất rồi quay về màn Hoàn thành | Màn Hoàn thành ở lại ngăn xếp dưới màn Xuất. Nút của màn Xuất ghi "Back" (spec export, KB-5, câu hỏi 9) |
| KB-9 | `lesson_done_native` dưới dòng tóm tắt, cách nút ít nhất 24 dp, không làm nút dời chỗ | Nút ghim đáy, vùng nút có lề trên 24 dp |

Thiết kế tham chiếu: `features/lessons/design/README.md`, bốn ảnh `LessonDoneScreen_*`.

ADR liên quan: ADR-0001 (feature chỉ phụ thuộc core), ADR-0003 (cờ), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0045 (quảng cáo).

## 3. Giải pháp

### 3.1. Cách làm

**Điều hướng.** `LessonDoneDestination(lessonId: String, projectId: String)`.

- `EditorCallbacks.onLessonDone(lessonId, projectId)`: chỉ khi đang ở `EditorDestination`, mở màn Hoàn thành và bỏ màn vẽ khỏi ngăn xếp (`popUpTo<EditorDestination> { inclusive = true }`). Ngăn xếp còn: danh sách dự án, màn Bài học, màn Hoàn thành.
- `LessonDoneCallbacks(onClose, onOpenLesson: (ProjectId) -> Boolean, onExport: (ProjectId) -> Unit, onComingSoon)`.
  - `onClose`: chỉ khi đang ở `LessonDoneDestination`, bỏ màn này khỏi ngăn xếp. Không kiểm đích hiện tại thì bấm "Export" rồi đóng ngay sẽ bỏ luôn màn Xuất vừa mở. Back của hệ thống để NavHost làm.
  - `onOpenLesson`: chỉ khi đang ở `LessonDoneDestination`, mở màn vẽ và bỏ màn Hoàn thành khỏi ngăn xếp; trả về sai khi người dùng đã rời màn.
  - `onExport`: chỉ khi đang ở `LessonDoneDestination`, mở `ExportDestination(id, fromLesson = true)`.
- Thanh điều hướng không hiện ở màn này: `showsNavigationBar` chỉ nhận hai màn cấp đầu.

**Phần mở bài dùng chung.** `LessonsViewModel` và `LessonsRoute` có phần mở bài đã qua nhiều ca khó (hủy, xoay máy, app bị tắt dưới quảng cáo, ra nền). Tách ra, không chép lại:

- `LessonOpening(savedState, opener, featureFlags, analytics, logger, scope)`: `opening`, `ready`, `comingSoon`, `open(version, index, lessonId)`, `retry(version, index)`, `cancel()`, `onOpened()`, `onNotOpened()`. Giữ nguyên khóa `SavedStateHandle`, dòng log và sự kiện `lesson_start`. `LessonsViewModel` giữ API công khai hiện có và chuyển tiếp vào lớp này; hằng `EVENT_LESSON_START` ở lại chỗ cũ.
- `rememberLessonOpenGate(...)`: quảng cáo gọi đúng một lần cho mỗi lượt mở, dấu "đã rời", dấu "đang rời màn", mở thẳng khi ở nền. Nhận `ready` và `startAd` làm tham số. Trả ra dấu "đang rời màn" để màn chặn chạm.

Đây là đổi cấu trúc, không đổi hành vi: mọi test có sẵn của `LessonsViewModelTest` và `LessonsRouteTest` phải qua mà không sửa. Làm thành một commit riêng, trước phần màn mới.

**`LessonResults`** (`data/`):

```kotlin
interface LessonResults {
    /** Null when the project is gone or cannot be read. */
    suspend fun project(id: ProjectId): Project?

    /** The first frame at thumbnail size; null when it cannot be drawn. */
    suspend fun preview(project: Project): ImageBitmap?

    /** Marks the lesson done: the time since its start, null when it was done already. Throws IOException. */
    suspend fun complete(lessonId: String): Long?
}
```

Cài đặt dùng `ProjectStore.read`, `FrameRenderer.render` với `RenderSize.thumbnail` (như màn Xuất), `LessonProgressStore.complete` và một đồng hồ truyền vào. `preview` bắt `IOException` và `OutOfMemoryError`.

**`LessonDoneViewModel`:**

- Đọc `lessonId`, `projectId` từ `SavedStateHandle` theo tên trường của đích điều hướng. Chỉ dùng mã dự án này, không dùng mã trong `completed` của kho tiến độ: mã đó có thể trỏ tới dự án đã xóa (T-052).
- Danh sách bài: giá trị đầu tiên khác `Loading` của `LessonsRepository.library()`, chờ tối đa 2 giây, rồi giữ cố định trong lần mở màn. Bản trên máy đến ngay, vì người dùng vừa mở bài từ danh sách đó.
- **Đánh dấu xong** bắt đầu ngay ở `init`, chạy hết kể cả khi người dùng đóng màn (`NonCancellable`). Kết quả khác `null` thì ghi `lesson_complete` với `lesson_id`, `group`, `duration_ms`. `group` lấy từ danh sách bài; không có danh sách hay bài đã bị bỏ khỏi danh sách thì ghi `unknown` (câu hỏi 3). Cả phần chờ danh sách bài và ghi sự kiện nằm trong khối `NonCancellable`.
- Đánh dấu lỗi (`IOException`): ghi log, `notSaved` thành đúng, màn vẫn hiện, có thông báo kèm "Try again" (câu hỏi 2). Bấm lại thì đánh dấu lại; chưa lưu được thì chưa ghi sự kiện.
- `uiState`:
  - `Loading`: chỉ có thanh trên với nút đóng, chưa có nút đáy, để nút không dời chỗ sau đó.
  - `Ready(number: Int?, name: String?, animation: AnimationUi?, next: String?, allDone, canExport, notSaved)`; `AnimationUi(preview, frameCount, seconds, aspectRatio, background)` là `null` khi dự án không đọc được. Hiện ngay với `preview` là `null`, có ảnh thì cập nhật, như màn Xuất.
- Tiêu đề: ViewModel đưa số bài và tên bài từ danh sách (`libraryNumber`, `title`), màn hình ghép bằng `stringResource(R.string.lessons_project_name, ...)`. Không có danh sách thì `number` là `null` và `name` là tên dự án. Thiếu cả hai thì thanh trên chỉ có nút đóng. Không lấy tên dự án trước, vì tên đó bị cắt còn 40 ký tự và giữ ngôn ngữ của lúc mở bài.
- Dự án không đọc được thì bỏ ảnh, số liệu và nút xuất.
- `allDone` theo dõi `LessonsRepository.progress`, chỉ đúng khi mọi bài của danh sách nằm trong `completed`, kể cả bài này. Vì vậy câu "You finished every lesson" không hiện khi dấu "đã xong" chưa lưu được.
- Số khung là `frames.size`. Thời lượng là tổng `hold` (mỗi khung giới hạn từ 1 đến 4) chia tốc độ khung, một chữ số thập phân. Màn Xuất tính như vậy trong `ExportTimeline`, nhưng feature này không gọi được lớp đó.
- Dòng tóm tắt có ba dạng: "12 frames · 1.0 s · Next: Squash and stretch"; "36 frames · 3.0 s · You finished every lesson" khi là bài cuối và `allDone`; "36 frames · 3.0 s" cho các ca còn lại (câu hỏi 1, 3).
- `onNext()`: gọi `LessonOpening.open` với bài kế. Bấm nhanh hai lần chỉ mở một bài.
- **Chặn thao tác chồng nhau.** Màn này ở lại ngăn xếp dưới màn Xuất, nên một bài đang mở dở có thể tự hiện khi quay về. Route bỏ qua mọi nút khi màn đang rời đi, và bỏ qua "Export my animation" khi một bài đang mở hay vừa mở xong (`opening` hoặc `ready` khác `null`).

**`LessonDoneScreen`** theo mẫu `ExportDoneContent`:

- `Surface` nền `background`, nội dung ở giữa, rộng tối đa 411 dp. Thanh trên cao 56 dp: nút đóng 48 dp, tiêu đề `titleMedium`, một dòng, cắt bằng "…".
- Vùng cuộn: ảnh cao 178 dp, bề rộng theo tỷ lệ khung và không quá bề rộng vùng nội dung, bo góc 8, nền là màu nền của dự án; icon chúc mừng 32 dp màu `primary`; "Lesson complete!" `headlineSmall`; tóm tắt `bodyMedium` màu `onSurfaceVariant`, được xuống dòng; rồi `lesson_done_native`. Cách nhau 12 dp.
- Vùng nút ghim đáy, lề trên 24 dp: "Next lesson" là `PrimaryButton`, "Export my animation" là `FilledTonalButton` với `colors` rõ. Bài cuối thì "Export my animation" là `PrimaryButton`. Không có nút nào thì không có vùng nút.
- Cửa sổ thấp hơn 480 dp (xoay ngang): hai nút nằm cạnh nhau trên một hàng, để còn chỗ xem nội dung.
- Quảng cáo là tham số `doneNative`, mặc định `NativeAdSlot(AdPlacement.LESSON_DONE_NATIVE, it, keepSpaceWhenEmpty = true)`. Khoảng cách 12 dp phía trên chỉ có khi ô quảng cáo có chiều cao, nên vị trí tắt thì không để khoảng trống. Gốc màn bọc `InContentAds(listOf(AdPlacement.LESSON_DONE_NATIVE))`, dùng một danh sách cố định.
- Phần giữ chỗ quảng cáo của màn Xuất (`HeldHeight`) là `internal` của feature đó, nên viết lại phần cần dùng ở đây, không sửa màn Xuất.
- Thông báo "Your progress wasn't saved": `Snackbar` ở một hàng riêng giữa vùng cuộn và vùng nút ghim. Vùng cuộn co lại, nên thông báo không đè quảng cáo ở vị trí cuộn nào, và nút không dời chỗ. Không tự ẩn khi `notSaved` còn đúng. "Try again" truyền `colors` rõ.
- Vị trí quảng cáo mặc định của `LessonDoneRoute` và `LessonDoneScreen` lấy từ hai hằng `internal` `LESSON_DONE_AD`, `LESSON_NEXT_AD`, là hai hằng mà test kiểm.
- Hộp thoại mở bài dùng lại `LessonOpenDialog`. `opening` đọc bằng `collectAsState()`, không theo vòng đời, như `LessonsRoute`: nếu không, hộp thoại còn phủ lên màn vẽ khi màn này đang mờ đi.

**Màn Xuất.** `ExportDestination` thêm `fromLesson: Boolean = false`. `ExportViewModel` đọc nó từ `SavedStateHandle`, như đang đọc mã dự án, và đưa ra cho `ExportRoute`. Khi đúng, nút rời màn ở trạng thái xong và lỗi ghi "Back" thay cho "Back to editor", đúng spec export KB-5, câu hỏi 9. Lời lỗi, quảng cáo và luồng khác không đổi.

**Log** (thẻ `Lessons`): "done: marked", "done: already marked", "done: not saved <lớp lỗi>", "done: project not read", "done: preview not read". Không ghi tên bài hay mã dự án.

**Chữ mới** (`strings.xml`, kèm `values-vi`): "Lesson complete!", ba dạng tóm tắt (`plurals` theo số khung), "Next lesson", "Export my animation", "Close", "Your progress wasn't saved"; ở `:feature:export`: "Back".

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonDoneUiState.kt` | Trạng thái của màn Hoàn thành |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonDoneViewModel.kt` | Đánh dấu xong, sự kiện, tóm tắt, mở bài tiếp |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonDoneScreen.kt` | `LessonDoneRoute`, `LessonDoneScreen`, thẻ kiểm thử |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonOpening.kt` | `LessonOpening`: phần mở bài tách từ `LessonsViewModel` |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonOpenAd.kt` | `rememberLessonOpenGate`: phần quảng cáo rồi mở, tách từ `LessonsRoute` |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/data/LessonResults.kt` | Đọc dự án, ảnh xem trước, đánh dấu xong |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/data/DefaultLessonResults.kt` | Cài đặt `internal` |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/navigation/LessonDoneNavigation.kt` | `LessonDoneDestination`, `lessonDoneScreen` |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsViewModel.kt` | Dùng `LessonOpening`, hành vi giữ nguyên |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsScreen.kt` | `LessonsRoute` dùng `rememberLessonOpenGate` |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/di/LessonsScreenModule.kt` | Gắn `LessonResults` |
| Tạo | `feature/lessons/src/main/res/drawable/ic_lessons_celebration.xml` | Icon chúc mừng |
| Tạo | `feature/lessons/src/main/res/drawable/ic_lessons_ios_share.xml` | Icon của "Export my animation" |
| Sửa | `feature/lessons/src/main/res/values/strings.xml` | Chữ của màn Hoàn thành |
| Sửa | `feature/lessons/src/main/res/values-vi/strings.xml` | Bản tiếng Việt |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/navigation/ExportNavigation.kt` | `ExportDestination.fromLesson` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportViewModel.kt` | Đọc `fromLesson` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportScreen.kt` | Truyền nhãn nút rời màn |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportDoneContent.kt` | Nhãn "Back" khi mở từ bài học |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/ExportProgressContent.kt` | Nhãn "Back" ở trạng thái lỗi |
| Sửa | `feature/export/src/main/res/values/strings.xml` | Chữ "Back" |
| Sửa | `feature/export/src/main/res/values-vi/strings.xml` | Chữ "Quay lại" |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavHost.kt` | Màn Hoàn thành, bài tiếp, màn Xuất, chú thích |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonDoneViewModelTest.kt` | Test trạng thái, đánh dấu xong, sự kiện, bài tiếp |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonDoneScreenTest.kt` | Test chữ, bố cục, nút |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonDoneRouteTest.kt` | Test quảng cáo, dựng lại, ra nền |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonDoneScreenScreenshotTest.kt` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/DefaultLessonResultsTest.kt` | Test đọc dự án, ảnh, đánh dấu xong |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/Fakes.kt` | `FakeLessonResults`; cờ `EXPORT`; `FakeLessonOpener` ghi thêm phiên bản, giữ `calls`; `complete` của kho tiến độ giả |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportRouteTest.kt` | Test `fromLesson` qua điều hướng thật |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportDoneScreenTest.kt` | Test nhãn "Back" |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/ExportProgressScreenTest.kt` | Test nhãn "Back" ở lỗi |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavHostTest.kt` | Test điều hướng |
| Tạo | `feature/lessons/src/test/screenshots/LessonDoneScreen_default_light.png` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonDoneScreen_default_dark.png` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonDoneScreen_last-lesson_light.png` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonDoneScreen_last-lesson_dark.png` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonDoneScreen_default_small.png` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonDoneScreen_default_landscape.png` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonDoneScreen_default_light_unfolded.png` | Ảnh chuẩn |
| Sửa | `docs/features/lessons/design/review/summary.md` | `scripts/design-compare.sh lessons` sinh |
| Tạo | `docs/features/lessons/design/review/LessonDoneScreen_default_light_compare.png` | Ảnh so sánh, script sinh |
| Tạo | `docs/features/lessons/design/review/LessonDoneScreen_default_dark_compare.png` | Ảnh so sánh, script sinh |
| Tạo | `docs/features/lessons/design/review/LessonDoneScreen_last-lesson_light_compare.png` | Ảnh so sánh, script sinh |
| Tạo | `docs/features/lessons/design/review/LessonDoneScreen_last-lesson_dark_compare.png` | Ảnh so sánh, script sinh |

Bốn file `.github/workflows/device-session.yml`, `scripts/design-compare/DesignCompare.java`, `scripts/device-session.sh`, `scripts/tests/run.sh` chỉ nhắc tên `summary.md`; plan chỉ đổi số đo trong bản của `lessons`, nên chúng không bị ảnh hưởng.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: đọc `FeatureFlag.EXPORT` (nút xuất) và `FeatureFlag.EDITOR` (mở bài tiếp), đều đã có. Màn chỉ tới được qua một bài học, nên vẫn sau `feature_lessons_enabled`. Không thêm cờ.
- Quảng cáo: `lesson_done_native`, `lesson_next_inter`, đã có trong spec mục 5 và `AdPlacement`, mặc định tắt. Không thêm vị trí hay khóa.
- Sự kiện phân tích: `lesson_complete` với `lesson_id`, `group`, `duration_ms` (spec mục 6, câu hỏi 13). `lesson_start` cho bài tiếp dùng lại của T-052.
- File R2: không thêm file. Bài tiếp tải gói bài như T-052.
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| "Finish" bỏ màn vẽ, về màn đã mở bài | Mở màn Hoàn thành, màn vẽ rời ngăn xếp | `AppNavHostTest.lessonDone_leavesTheEditor` | Viết lại tại chỗ thành `lessonDone_replacesTheEditor`: gọi hai lần liền thì có đúng một màn Hoàn thành với đúng mã bài và mã dự án, không còn màn vẽ; back thì về màn trước màn vẽ. Giữ nguyên phần "không mở khi màn Xuất đang ở trên" |
| Màn vẽ mở màn Xuất | Không đổi; `fromLesson` mặc định là sai | `AppNavHostTest.export_opensFromEditor` | Giữ mọi câu cũ, thêm một câu kiểm `fromLesson` là sai |
| `LessonsViewModel` tự giữ phần mở bài | Chuyển tiếp vào `LessonOpening`, API không đổi | `LessonsViewModelTest.open_showsOpening_thenReady`, `openFails_retry_opens`, `openCancelled_backToList`, `retry_lessonGoneFromList_dialogStays`, `failedCancelled_closesDialog`, `cancelAfterReady_ignored`, `secondTap_ignored`, `opened_logsLessonStart`, `readyRestored_opensAndLogs`, `editorOff_comingSoon` | Giữ, không sửa dòng nào |
| `LessonsRoute` tự giữ phần quảng cáo rồi mở | Dùng `rememberLessonOpenGate` | Mọi test của `LessonsRouteTest` | Giữ, không sửa dòng nào |
| Màn Xuất luôn ghi "Back to editor" | "Back" khi mở từ bài học | `ExportDoneScreenTest`, `ExportProgressScreenTest`, ảnh chuẩn có sẵn của `:feature:export` | Giữ: mặc định vẫn là "Back to editor", không ảnh nào đổi |

`scripts/existing-tests.py` (2026-12-30): 1053 test dùng tên hay tag của các file này. 22 test ở "Cần xem trước" chỉ khớp vì tên chung `open` hay `onExport`, không kiểm hành vi mà plan đổi: giữ. Trong đó ba test của màn Xuất (`ExportDoneScreenTest.ad_farFromButtons`, `ExportDoneScreenTest.buttons_colorsOfTheme`, `ExportScreenScreenshotTest.options_storage_small`) mở màn không từ bài học, nên vẫn thấy "Back to editor".

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-5: màn hiện sau bước cuối, đóng thì về màn Bài học | Compose UI test (vỏ app, màn giả) | `AppNavHostTest.lessonDone_replacesTheEditor`; `lessonDone_close_backToLessons`: mở bài từ màn Bài học, xong, đóng bằng nút và bằng back: về màn Bài học, không có màn vẽ |
| KB-5: tiêu đề, tóm tắt | Unit test | `LessonDoneViewModelTest.ready_fromProject`: 12 khung ở 12 khung/giây, bài 1 trên 18: tiêu đề, "Squash and stretch" là bài kế, 1,0 giây; `longTitle_notCut`: tên bài 40 ký tự còn nguyên trong `name`; `seconds_countHolds`: `hold` 1, 2, 4 ở 8 khung/giây: 3 khung, 0,875 giây; `hold` 9 tính như 4 |
| KB-5: chữ đúng bảng chữ của thiết kế | Compose UI test | `LessonDoneScreenTest.texts_matchDesign`: tiêu đề "Lesson 1 · Bouncing ball", ba dạng tóm tắt, một khung thì "1 frame"; `noTitle_closeStays`: thiếu cả số và tên |
| KB-5: đánh dấu xong, sự kiện một lần | Unit test | `LessonDoneViewModelTest.opened_marksDoneAndLogsOnce`: `complete` gọi đúng mã bài, sự kiện đúng ba tham số; ViewModel mới với cùng `SavedStateHandle` và cùng kho tiến độ giả có giữ trạng thái: không có sự kiện thứ hai |
| KB-5: làm lại rồi xong lần nữa thì ghi lần nữa | Unit test (kho tiến độ giả giữ trạng thái) | `LessonDoneViewModelTest.doneAgain_logsAgain` |
| Đóng ngay khi vừa mở vẫn đánh dấu xong | Unit test | `LessonDoneViewModelTest.closedAtOnce_stillMarked`: `complete` giả đang chờ, xóa ViewModel, thả ra: kho đã ghi, có một sự kiện |
| Đánh dấu lỗi | Unit test | `LessonDoneViewModelTest.markFails_retryMarks`: `IOException`: `notSaved` đúng, không có sự kiện; thử lại được thì hết báo, có một sự kiện; bấm hai lần chỉ thử một lần |
| Thông báo lưu lỗi | Compose UI test | `LessonDoneScreenTest.notSaved_showsRetry_buttonsStay`: khung 360 × 640, quảng cáo 250 dp, cuộn hết: thông báo và quảng cáo không giao nhau, quảng cáo cách nút ít nhất 24 dp, hai nút không dời chỗ, "Try again" gọi đúng hàm; đo màu chữ của "Try again" trên ảnh vẽ ra |
| Thao tác chồng nhau | Compose UI test | `LessonDoneRouteTest.nextThenExport_sameFrame_onlyOne`; `tapWhileLeaving_opensNothing`; `AppNavHostTest.lessonDone_exportThenClose_exportStays`; `lessonDone_closeTwice_staysOnLessons` |
| KB-5: quay về màn Bài học thì thẻ có "Done", số đếm tăng | Test có sẵn | `LessonsViewModelTest.progress_doneAndHalfway` (màn theo dõi kho tiến độ) |
| KB-5: xoay máy không ghi thêm | Compose UI test | `LessonDoneRouteTest.recreate_keepsScreen_noSecondEvent`: `ActivityScenario.recreate()` |
| KB-5, KB-10 của spec export: cờ Xuất tắt | Unit test, Compose UI test | `LessonDoneViewModelTest.exportFlag_hidesButton`: tắt, bật, tắt khi đang mở; `LessonDoneScreenTest.exportOff_noButton` |
| KB-6: bài kế qua nhóm khác | Unit test | `LessonDoneViewModelTest.next_crossesGroups`: bài cuối nhóm Basics thì bài kế là bài đầu nhóm Motion, kể cả khi bài đó đã xong; `opener` nhận đúng mã bài và phiên bản của danh sách |
| KB-6: một quảng cáo rồi mở | Compose UI test | `LessonDoneRouteTest.next_adThenOpen`: quảng cáo giả giữ `onFinished`: chưa mở; thả ra thì mở một lần, `lesson_start` ghi một lần; `next_twiceFast_oneLesson`; `lessonOpens_dialogGoneWhileFadingOut`; `nextFails_noAd_retry`; `cancel_staysHere` |
| KB-6: dựng lại, ra nền giữa lúc mở | Compose UI test | `LessonDoneRouteTest.recreate_underAd_opensOnce`; `openFinishesInBackground_noAdOnReturn` |
| KB-6: cờ màn vẽ tắt | Unit test | `LessonDoneViewModelTest.editorOff_comingSoon`: không gọi `open`, ở lại màn; `LessonDoneRouteTest.editorOff_asksForComingSoon`; `AppNavHostTest.lessonDone_comingSoon`: vỏ app hiện "Coming soon" |
| KB-6: bài cuối | Unit test, Compose UI test | `LessonDoneViewModelTest.lastLesson_allDone`: không có bài kế, 17 bài kia đã xong: `allDone` đúng sau khi đánh dấu; `lastLesson_notAllDone_noClaim`: còn một bài chưa xong thì `allDone` sai; `markFails_lastLesson_noClaim`: lưu lỗi thì `allDone` sai, thử lại được thì đúng; `LessonDoneScreenTest.lastLesson_exportIsPrimary` |
| Không có danh sách bài | Unit test | `LessonDoneViewModelTest.libraryUnavailable_stillShows`: `Unavailable`, và danh sách không trả lời sau 2 giây: màn hiện, không có bài kế, `allDone` sai, sự kiện có `group` là `unknown`; danh sách mới không còn bài này: như trên |
| Dự án không đọc được | Unit test | `LessonDoneViewModelTest.projectUnreadable_nextStillWorks`: không có ảnh, số liệu, nút xuất; bài vẫn được đánh dấu xong và bài kế vẫn mở được |
| Đọc dữ liệu | Unit test | `DefaultLessonResultsTest`: dự án đọc được, không có, hỏng; `preview` lỗi đọc thì `null`; `complete` dùng giờ của đồng hồ truyền vào, lần hai trả `null` |
| KB-6: vỏ app mở bài kế | Compose UI test | `AppNavHostTest.nextLesson_replacesLessonDone`: màn vẽ với đúng mã; back về màn Bài học; gọi hai lần thì lần sau trả về sai |
| KB-7: xuất rồi quay về | Compose UI test | `AppNavHostTest.lessonDone_export_backToLessonDone`: màn Xuất nhận đúng mã dự án và `fromLesson`; đóng thì về màn Hoàn thành; gọi hai lần chỉ một màn Xuất. `export_opensFromEditor` thêm câu kiểm `fromLesson` là sai |
| KB-7: danh sách dự án vẫn không có bài học | Test có sẵn | `DefaultProjectRepositoryTest.projects_excludesLessonProjects` |
| Nhãn "Back" ở màn Xuất | Compose UI test | `ExportRouteTest.fromLesson_labelsBack` (màn bắt đầu là `ExportDestination(id, fromLesson = true)`, ViewModel đọc từ `SavedStateHandle` do điều hướng điền, nên sai tên trường thì đỏ); `ExportDoneScreenTest.fromLesson_back`; `ExportProgressScreenTest.error_fromLesson_back`. Đối chứng: không từ bài học thì "Back to editor" |
| KB-9: quảng cáo cách nút ít nhất 24 dp ở mọi cỡ chữ | Compose UI test | `LessonDoneScreenTest.ad_keepsGapToButtons`: khung 360 × 640, cỡ chữ 1 và 2, cuộn hết: đáy quảng cáo cách đỉnh nút đầu ít nhất 24 dp |
| KB-9: tắt thì không để khoảng trống; nút không dời chỗ | Compose UI test | `LessonDoneScreenTest.adOff_noSpace`: ô quảng cáo cao 0 thì vùng cuộn kết thúc ở dòng tóm tắt; `ad_comesAndGoes_buttonsStay`: cao 0, 250 dp, rồi 0: vị trí hai nút không đổi |
| KB-9, MC-13: vị trí trong nội dung | Unit test | `LessonDoneScreenTest.placements_matchSpec`: đúng một phần tử `LESSON_DONE_NATIVE`, định dạng `NATIVE_MEDIUM`, `LESSON_DONE_AD` là vị trí đó; `LESSON_NEXT_AD` là `LESSON_NEXT_INTER`. JVM không có `AdsController`, nên bước 6 phải đọc bằng mắt hai tham số mặc định và `keepSpaceWhenEmpty = true` |
| KB-5: màn 360 × 640 | Compose UI test, screenshot test khung `w360dp-h640dp-xxhdpi` | `LessonDoneScreenTest.small_buttonsVisible_contentScrolls`; `LessonDoneScreen_default_small.png` |
| Xoay ngang | Compose UI test, screenshot test | `LessonDoneScreenTest.low_buttonsShareRow`: 640 × 336 dp: hai nút cùng hàng, chữ không bị cắt, vùng cuộn cao ít nhất 120 dp; `LessonDoneScreen_default_landscape.png` |
| KB-5: máy gập mở ra | Compose UI test, screenshot test khung `w673dp-h841dp-xxhdpi` | `LessonDoneScreenTest.unfolded_contentAtMost411`; `LessonDoneScreen_default_light_unfolded.png` |
| Hoạt hình ngang và vuông | Compose UI test | `LessonDoneScreenTest.preview_keepsAspect`: 16:9, 1:1 ở khung 360 dp: đúng tỷ lệ, không tràn |
| Màu chữ của nút | Compose UI test | `LessonDoneScreenTest.buttonColors`: đo điểm ảnh chữ của "Export my animation" ở cả hai kiểu nút, theme tối và sáng |
| Đúng thiết kế | Screenshot test, ảnh so sánh `scripts/design-compare.sh lessons` | `LessonDoneScreen_default_light`, `LessonDoneScreen_default_dark`, `LessonDoneScreen_last-lesson_light`, `LessonDoneScreen_last-lesson_dark`, với `NativeAdCard` giả |
| Ảnh thiết kế của ticket khác (T-050, T-052): `LessonsScreen_list_light`, `LessonsScreen_list_dark`, `LessonsScreen_loading_light`, `LessonsScreen_loading_dark`, `LessonsScreen_error_light`, `LessonsScreen_error_dark`, `LessonsScreen_opening_light`, `LessonsScreen_opening_dark`, `LessonsScreen_open-failed_light`, `LessonsScreen_open-failed_dark` | Screenshot test | Đã có, không đổi |
| Làm trọn một bài, xuất, sang bài kế | Kiểm tra thủ công (máy thật: khác, cần nội dung bài của T-049 trên R2 staging và cờ của T-054) | Làm xong bài 1, xem màn Hoàn thành; xuất rồi "Back"; "Next lesson"; đóng: thẻ bài 1 có "Done", số đếm nhóm tăng; làm lại bài 1 |
| Quảng cáo thật | Kiểm tra thủ công (máy thật: quảng cáo thật) | Bật `is_show_lesson_done_native`, `is_show_lesson_next_inter`, lặp lại các bước trên |

Không có kịch bản emulator: bài học đang tắt trên staging và chưa có nội dung bài.

**Ngoại lệ viết test trước:** dòng gắn Hilt ở `LessonsScreenModule`, hai icon và chuỗi tiếng Việt. Commit tách `LessonOpening` và `rememberLessonOpenGate` không có test đỏ trước, vì nó giữ nguyên hành vi và test có sẵn đã kiểm.

### 4.1. Chạy thử

Không cần (E dưới 2). Chưa có code thử của plan này.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (gọi hai vị trí quảng cáo mới trong luồng), 4 (sự kiện `lesson_complete`). Cả hai đã có trong spec `confirmed`.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | `:feature:lessons`, `:feature:export`, `:app` |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế đủ; ba câu hỏi ở mục 8 đã trả lời |
| C. Khả năng kiểm chứng tự động | 1 | Hầu hết có test JVM; nội dung thật và quảng cáo thật phải xem trên máy |
| D. Ảnh hưởng chéo | 2 | Sửa `AppNavHost.kt`, và `LessonsScreen.kt` mà T-051 cũng sửa |
| E. Độ mới của kỹ thuật | 1 | Theo mẫu T-046 và T-052; phần mới là tách code dùng chung |
| **Tổng** | 8 | **Mức: Cao** vì chạm điểm chặn |

## 6. Ảnh hưởng chéo

- File dùng chung bị chạm: `AppNavHost.kt`.
- T-051 (PR #186) cũng sửa `LessonsScreen.kt`, ở `LessonsScreen`; plan này sửa `LessonsRoute`. Chạy T-051 trước, plan này lấy nhánh chính mới nhất.
- T-054 (bật cờ trên staging) chạy sau plan này.
- **Lưu muộn của màn vẽ:** T-052 dặn chờ màn vẽ lưu hết trước khi cho làm lại bài. Nét vẽ và bước của bài đã lưu xong trước khi `LessonDone` phát. Sau đó màn vẽ còn một lần lưu khi dừng và khi đóng (`onBackground`, `onCleared`), chủ yếu để ghi ảnh thu nhỏ. Lần này không ghi nhầm vào lượt làm mới, vì lượt mới có mã dự án mới. Bước của bài lưu theo mã bài, nhưng `LessonDone` chỉ phát khi bước đó đã ghi xong, nên không còn bước nào chờ ghi.
- **Chấp nhận:**
  - Người dùng đóng màn, chạm lại thẻ bài và dự án mới dựng xong trước khi lần lưu cuối đó kết thúc: có thể còn sót thư mục hay dự án của lượt cũ trên máy. Rất khó gặp, không mất nét vẽ nào; muốn sửa thì phải sửa màn vẽ.
  - Đóng màn rồi chạm lại đúng bài khi dấu "đã xong" chưa kịp ghi: màn vẽ mở lại ở bước cuối.
  - App bị tắt sau khi kho đã ghi mà sự kiện chưa ghi (tối đa 2 giây, khi còn chờ danh sách bài): mất một `lesson_complete`. Không bao giờ ghi thừa.

## 7. Điều kiện dừng riêng

- Phải sửa một câu của `LessonsViewModelTest` hay `LessonsRouteTest` để phần tách code qua được thì dừng.
- Ảnh chuẩn có sẵn nào đổi thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Bài cuối luôn ghi "You finished every lesson", hay chỉ khi mọi bài đã xong?** Bài không khóa, nên người dùng có thể làm thẳng bài 18. Thiết kế chỉ vẽ một câu cho bài cuối.
   - Đề xuất của AI: chỉ ghi khi mọi bài đã xong; chưa xong hết thì dòng tóm tắt là "36 frames · 3.0 s". Câu thêm vào spec (KB-6): "Dòng tóm tắt của bài cuối ghi "You finished every lesson" chỉ khi mọi bài trong thư viện đã xong."
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-31, trong phiên). Câu đã thêm vào KB-6 của spec, câu hỏi 19.
2. **Không lưu được dấu "đã xong" (ví dụ máy hết chỗ) thì làm gì?** Spec chưa nói.
   - Đề xuất của AI: vẫn hiện màn Hoàn thành, kèm thông báo "Your progress wasn't saved" có nút "Try again". Đóng màn mà chưa lưu được thì bài vẫn dở ở bước cuối, bấm "Finish" lần nữa là xong. Câu thêm vào spec (KB-5): "Khi không lưu được dấu đã xong thì màn vẫn hiện, có thông báo "Your progress wasn't saved" và nút "Try again"."
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-31, trong phiên). Câu đã thêm vào KB-5 của spec, câu hỏi 20.
3. **Không đọc được danh sách bài ở màn Hoàn thành thì sao?** Hiếm gặp, vì danh sách đã có trên máy.
   - Đề xuất của AI: màn vẫn hiện sau tối đa 2 giây, không có "Next lesson" và không nhắc bài tiếp. Người dùng đóng màn để về danh sách. Sự kiện `lesson_complete` vẫn ghi, với `group` là `unknown`.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-31, trong phiên).

Ba điều plan tự quyết theo mẫu màn Xuất, người duyệt không đồng ý thì ghi lại: ảnh xem trước là ảnh tĩnh của khung đầu; dự án không đọc được thì ẩn nút xuất; xoay ngang thì hai nút nằm cạnh nhau. Hai câu thêm vào spec ở câu hỏi 1 và 2 đã ghi vào `spec.md` lúc duyệt plan, không thuộc phần việc của phiên chạy.

**Rà soát độc lập (2026-12-30, agent mới, chỉ đọc, trên bản đầu của plan):** 0 chặn, 8 nên sửa, 11 ghi chú. Đã sửa cả tám điểm nên sửa (lưu muộn của màn vẽ, thao tác chồng nhau, `onClose`, tiêu đề, `allDone`, thông báo lưu lỗi, hằng của vị trí quảng cáo, test nối dây) và các ghi chú có việc phải làm.

**Rà soát lại phần sửa (2026-12-30, agent mới, chỉ đọc):** 0 chặn, 3 nên sửa, 7 ghi chú. Đã sửa cả ba điểm nên sửa: thông báo lưu lỗi đè quảng cáo, test nhãn "Back" chưa qua phần đọc `fromLesson`, tiêu đề dựng trong ViewModel. Ba điểm sửa này nhỏ và chưa được rà soát lần nữa.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt trong phiên ngày 2026-12-31, AI ghi theo lời đồng ý nguyên văn: "Duyệt toàn bộ. Tiếp tục theo đề xuất của AI." Đó là trả lời câu hỏi: "Anh có duyệt plan T-051 và plan T-053, nhận luôn phần duyệt chéo cho cả hai, đồng ý ba đề xuất của T-053 (gồm hai câu thêm vào spec bài học), và cho tôi merge PR #186 và PR #188 vào nhánh chính khi CI xanh không?"

## 10. Nhật ký thực hiện

### RUN-20261231-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #191, commit merge `86a52cb`, 2026-12-31 04:56 UTC).
- **Nhánh, PR:** `claude/T-053-hoan-thanh-bai-hoc`, PR #191.
- **Đã làm:** phiên con làm bước 3 tới 5 trong worktree riêng. Tách `LessonOpening` và `rememberLessonOpenGate` (`7c45974`, `LessonsViewModelTest` và `LessonsRouteTest` xanh mà không sửa dòng nào); test và khung rỗng `9f4863a`; code `f2e9091`; bảy ảnh chuẩn `7c4ab58`; phần sửa theo rà soát `56613df`; ảnh so sánh `dc64ef2`.
- **Test viết trước:** 62 test đỏ trên khung rỗng (lessons 52, export 3, app 7), vì màn trống, ViewModel đứng yên, vỏ app chưa nối. Bảy test ảnh xanh ở lệnh test thường vì lệnh đó không so ảnh; `verifyRoborazziDebug` đỏ cả bảy vì chưa có ảnh chuẩn. Xanh ngay theo chủ ý: `ExportRouteTest.fromEditor_labelsBackToEditor`, `AppNavHostTest.export_opensFromEditor`.
- **Rà soát độc lập:** 0 chặn, 1 nên sửa, 6 ghi chú. Đã sửa điểm nên sửa: xoay ngang với cỡ chữ 2, "Next lesson" bị bẻ giữa từ ("Next / lesso / n", chỗ cho chữ 80,7 dp). Hai nút nay rộng bằng nhau (111,3 dp). `LessonDoneScreenTest.low_labelsBreakBetweenWords` đỏ trước, xanh sau; bản `_vi` xanh cả trên code cũ, chỉ canh giữ. Rà soát lại phần sửa: 0 chặn, 0 nên sửa, 2 ghi chú.
- **Kết quả CI:**
  - `scripts/check.sh`: "Test JVM: 5118 test, 0 lỗi. Ảnh screenshot: 286", "Cổng chất lượng: QUA".
  - `pr-check` 52900630490: lần đầu đỏ vì Maven Central trả 429 khi tải thư viện của Robolectric (PB-09), chạy lại job đỏ một lần thì xanh. `main-guard` 52904900804 xanh.
- **Lệch so với plan:**
  - không có file ngoài mục 3.2;
  - sau commit test, `ExportDoneScreenTest.fromLesson_back` chỉ cuộn ở cửa sổ thấp, vì ở cửa sổ thường nút được ghim ngoài vùng cuộn và lệnh cuộn báo lỗi; mọi câu khẳng định giữ nguyên. Thêm hai test theo điểm nên sửa;
  - dự án không đọc được thì ẩn cả dòng tóm tắt, nên không nhắc tên bài kế; "Next lesson" vẫn có.
- **Việc còn lại:**
  - làm lại một bài đã xong mà lưu lỗi thì dòng "You finished every lesson" vẫn có thể hiện, vì bài đã nằm trong `completed` từ lần trước;
  - màn thấp, chữ rất lớn, kèm thông báo lưu lỗi: vùng cuộn có thể rất thấp, chưa có test.
- **Cần người xem:** bảy ảnh chuẩn mới, bốn ảnh so sánh; nút cao 52 dp (thiết kế 48 dp) nên "Next lesson" cao hơn thiết kế khoảng 8 dp; làm trọn một bài và quảng cáo thật trên máy thật sau T-049, T-054.
