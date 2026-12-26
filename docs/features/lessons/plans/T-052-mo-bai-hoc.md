---
ticket: T-052
title: Mở bài học, làm dở và quay lại
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 15.0M        # trung vị cỡ M của scripts/token-usage.py estimate (34 task)
blocking_points: [ads, analytics] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer: Nhật         # bắt buộc khi risk_level là high
approved_at: 2026-12-26
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-052: MỞ BÀI HỌC, LÀM DỞ VÀ QUAY LẠI

## 1. Tóm tắt

Chạm một thẻ bài thì màn Bài học tải gói bài, dựng dự án bài học rồi mở màn vẽ ở đúng bước. Trong lúc đó có hộp thoại "Opening lesson…", lỗi thì hộp thoại đổi sang "Couldn't open the lesson" với "Try again". Bài dở mở lại dự án cũ, bài đã xong làm lại từ bước 1. Thêm `lesson_start_inter` và sự kiện `lesson_start`. Kiểm bằng test JVM và ảnh chuẩn.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/lessons/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-3 | Chạm bài chưa mở: tải nội dung nếu chưa có, mở màn vẽ với dự án dựng sẵn, bắt đầu ở bước 1 | Dựng dự án `ProjectKind.Lesson` từ `LessonPack`, ghi `LessonProgressStore.start`, rồi điều hướng. Màn vẽ (T-039) tự đọc bước từ kho tiến độ |
| KB-3 | Đang tải: không chạm được thẻ khác, hộp thoại có vòng chờ, chạm ngoài không đóng, back hủy; lỗi hay quá 15 giây thì báo lỗi, có thử lại | Hộp thoại Compose. `AssetDownloader` chờ kết nối 15 giây và chờ dữ liệu 15 giây, tính riêng từng lần, nên máy chủ im lặng sau khi nối được có thể tới gần 30 giây. Plan không thêm đồng hồ riêng (câu hỏi 4) |
| KB-3 | Không thêm dự án vào danh sách, số dự án không đổi | `ProjectRepository.create` với kind bài học đã không tăng `createdCount`, danh sách đã lọc `isUserProject` |
| KB-3 | Ghi nhận một lần bắt đầu bài, kèm mã bài | `lesson_start` với `lesson_id`, `group`, `resumed`, ghi lúc rời sang màn vẽ, sau quảng cáo |
| KB-3 | Vị trí quảng cáo bật và đủ khoảng cách thì có thể hiện một quảng cáo toàn màn hình trước khi màn vẽ mở | `rememberShowFullScreenAd(LESSON_START_INTER)` gọi khi bài đã sẵn sàng, như `create_inter` ở màn Tạo dự án. Mở lỗi hay hủy thì không có quảng cáo |
| KB-3 | Chạm hai thẻ rất nhanh chỉ mở một bài; xoay máy không tải lại | Việc mở nằm ở ViewModel, chỉ nhận khi chưa có bài nào đang mở |
| KB-4 | Rời ở bước 3 thì thẻ có thanh tiến độ | Đã có ở T-050, đọc kho tiến độ. Test cả vòng: `leaveAtStepThree_reopensThere` |
| KB-4 | Chạm lại bài dở thì mở đúng bước, còn các nét; cả khi app bị tắt đột ngột | Mở lại dự án của `inProgress`; nét do tự lưu của màn vẽ (T-020), bước do T-039 ghi |
| KB-4 | Bài dở vẫn dùng bản nội dung cũ | Màn vẽ tải gói theo `attempt.contentVersion`; plan không đổi số này khi mở lại |
| KB-5 | Chạm bài đã xong: mở từ bước 1, hoạt hình cũ mất, nhãn "Done" giữ | Dựng dự án mới, `start` giữ `completed`, rồi xóa dự án cũ |
| KB-10 | Cờ màn vẽ tắt: chạm thẻ báo "Coming soon", ở lại màn | Theo dõi `FeatureFlag.EDITOR` |

Thiết kế tham chiếu: `features/lessons/design/README.md`, ảnh `LessonsScreen_opening_{dark,light}`, `LessonsScreen_open-failed_{dark,light}`.

ADR liên quan: ADR-0001 (feature chỉ phụ thuộc core), ADR-0003 (theo dõi cờ), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0045 (quảng cáo).

## 3. Giải pháp

### 3.1. Cách làm

**Mở một bài** (`LessonOpener`, trong `:feature:lessons/data`):

```kotlin
interface LessonOpener {
    /** Never throws for load and write errors. */
    suspend fun open(version: String, index: LessonIndex, lessonId: String): LessonOpenResult
}

sealed interface LessonOpenResult {
    data class Ready(val projectId: ProjectId, val resumed: Boolean) : LessonOpenResult
    data class Failed(val reason: String) : LessonOpenResult
}
```

Một `Mutex` giữ từ lúc đọc tiến độ để dựng tới hết `start` và bước dọn, nên hai lượt không dựng chồng nhau. Tải gói nằm ngoài khóa: lượt đã hủy có thể còn chờ mạng gần 30 giây, và không được làm bài khác phải chờ. Lượt đã hủy không vào khóa nữa. `Mutex` của Kotlin không khóa lồng được, nên "quay lại bước 1" ở dưới không gọi lại `open()` khi đang giữ khóa.

1. Đọc tiến độ. Bài có trong `inProgress` thì đọc dự án của nó bằng `ProjectStore.read`:
   - `Ok`: trả `Ready(resumed = true)`, không tải gói. Màn vẽ tự tải gói và có thẻ thử lại (T-039), nên máy chủ lỗi không chặn người dùng xem lại nét đã vẽ (câu hỏi 1).
   - `Corrupt`, `NewerVersion`: `Failed`, không xóa, không ghi gì. Lỗi đọc đĩa nhất thời cũng ra `Corrupt`, nên nét vẽ có thể còn nguyên (câu hỏi 2).
   - `NotFound`: bắt đầu mới.
2. Bắt đầu mới (chưa mở, đã xong, hay dự án của lượt dở không còn):
   - `LessonContent.loadPack(version, lessonId)` với phiên bản của danh sách đang hiện; `Unavailable` thì `Failed`.
   - Đọc `ProjectRepository.projects.first()` một lần rồi bỏ kết quả. Lần đọc đầu của tiến trình chạy `deleteIncomplete`, xóa mọi thư mục chưa có `project.json`; đọc trước khi dựng để nó không xóa bài đang dựng (app được khôi phục thẳng vào màn Bài học, chưa ai đọc danh sách dự án). Nếu một nơi khác đang chạy đúng lượt dọn đầu tiên đó thì lần đọc này không chờ nó; khe này rất hẹp, chấp nhận.
   - Dựng `Project` trong bộ nhớ: `Project.create` với `ProjectKind.Lesson(lessonId, step = 0)`, rồi `copy` đủ layer (theo thứ tự của gói) và khung với `hold`. Giá trị lạ của gói thì `Failed`. Tên theo mẫu "Lesson <số trong thư viện> · <tên bài>", cắt bằng `ProjectNames.normalize` như T-039 đã quyết.
   - Ghi theo hợp đồng của `ProjectStore`: từng ô bằng `writeFile` trước, `write` (`project.json`) sau cùng. App bị tắt giữa chừng thì thư mục chưa có `project.json`, và `deleteIncomplete` có sẵn dọn được. Mỗi lúc chỉ một ảnh trong bộ nhớ.
   - Đọc lại tiến độ ngay trước `start`. Kho tiến độ trả bản rỗng khi đọc lỗi rồi mới thử lại, nên lần đọc đầu có thể bỏ sót một lượt dở. Thấy lượt dở có dự án còn trên máy thì bỏ dự án vừa dựng và quay lại bước 1.
   - `LessonProgressStore.start` với `step = 0`, `stepCount = pack.steps.size`, phiên bản của gói, mã dự án, giờ hiện tại.
   - Sau `start`: xóa dự án của lần xong trước, nếu có, bằng `ProjectRepository.delete` (khóa của kho chặn ô lưu muộn). Xóa lỗi thì chỉ ghi log. `completed` vẫn giữ mã dự án đã xóa tới khi lượt mới xong, như T-048 (câu hỏi 8) đã nhận; T-053 không được dùng mã đó khi chưa xong lượt mới.
3. Lỗi hay hủy trước khi `start` xong thì xóa dự án vừa dựng (`NonCancellable`). `start`, dấu "đã start" và bước xóa sau nó nằm chung một khối `NonCancellable`, nên bước dọn không bao giờ xóa dự án mà kho vừa trỏ tới.
4. `IOException` và `IllegalArgumentException` (dữ liệu sai) đổi thành `Failed`; `CancellationException` ném lại.

Hai lần đọc tiến độ cùng gặp lỗi thì lượt dở vẫn bị thay, nét cũ còn trên đĩa mà không còn lối vào. `start` ghi vào cùng kho nên gần như chắc cũng lỗi theo; plan không xử lý thêm.

**`LessonsViewModel`:**

- `opening: StateFlow<LessonOpeningUi?>`: `null`, `Opening(lessonId, title)`, `Failed(lessonId, title)`. Tách khỏi `uiState` vì danh sách vẫn hiện dưới hộp thoại.
- `onLessonClick(lessonId)`: bỏ qua khi `opening` khác `null`, khi đang chờ rời màn, hay khi danh sách chưa sẵn sàng. Cờ `EDITOR` tắt thì đóng hộp thoại nếu có và phát `LessonsEffect.ComingSoon`.
- `onOpenRetry()` chỉ từ `Failed`, kiểm lại cờ `EDITOR` như lần chạm đầu; danh sách mới không còn bài đó thì giữ hộp lỗi; `onOpenCancel()` hủy job hay đóng hộp lỗi, `opening` về `null` ngay, không chờ job dừng (lần đọc mạng đang chặn chỉ dừng khi hết giờ). Kết quả của job đã hủy bị bỏ, kể cả khi đang mở bài khác.
- Mở xong: giữ `ready = LessonToOpen(projectId, lessonId, group, resumed)` trong `SavedStateHandle` (từng trường, kiểu `String` và `Boolean`, vì `ProjectId` không vào `Bundle` được), không phải effect dùng một lần, để xoay máy hay app bị hệ thống tắt khi quảng cáo đang phủ không làm mất việc mở và sự kiện.
- `onLessonOpened()`: ghi `lesson_start`, xóa `ready` và `opening`. Chỉ lần gọi đầu có tác dụng.
- Hộp thoại "Opening lesson…" giữ tới `onLessonOpened()`, nên không có khoảng trống để chạm thẻ khác. Khi `ready` đã có thì back không còn hủy.

**`LessonsRoute`:** thấy `ready` thì gọi quảng cáo đúng một lần, `onFinished` gọi `onOpenLesson(projectId)`, trả về đúng thì mới gọi `viewModel.onLessonOpened()` (vỏ app trả về sai khi người dùng đã rời màn Bài học, khi đó gọi `viewModel.onLessonNotOpened()`: xóa `ready` và `opening`, không ghi sự kiện, để lần chạm sau vẫn mở được). Mẫu theo `NewProjectRoute`: mã dự án đã gọi quảng cáo lưu bằng `rememberSaveable` (không phải cờ bật tắt, vì màn Bài học còn ở lại ngăn xếp), xóa ngay khi mở xong để lần chạm sau, kể cả đúng bài dở đó, lại gọi được quảng cáo; một dấu "đã rời" (`left`) để `onFinished` của lần dựng cũ không mở lần hai; dựng lại khi quảng cáo còn phủ thì mở thẳng, không gọi quảng cáo lần nữa. Quảng cáo là tham số composable `startAd`, test truyền bản giả.

App ra nền giữa lúc tải: việc mở chạy tiếp, và mở xong lúc màn đã qua `ON_PAUSE` hay `ON_STOP` mà chưa `ON_START` hay `ON_RESUME` lại (đọc `ready` bằng `collect` thường; `collectAsStateWithLifecycle` chỉ trả giá trị khi app đã quay lại, nên mất dấu này) thì mở thẳng màn vẽ, không gọi quảng cáo, như màn Tạo dự án.

Chạm thẻ khi màn đang rời đi cũng bị bỏ qua, theo cùng dấu đó; cần cả `ON_STOP`, vì màn bị rời khi còn đang hiện dần thì dừng mà không qua `ON_PAUSE`. Không so với `RESUMED`: trong 0,7 giây màn hiện dần, màn chưa `RESUMED` mà vẫn phải nhận chạm.

**Hộp thoại** (`LessonOpenDialogs.kt`): một `Dialog` duy nhất đổi nội dung giữa hai trạng thái, `usePlatformDefaultWidth = false` như `RestoreDialogs.kt`, quanh một thẻ rộng tối đa 328 dp, cách mép ít nhất 16 dp, bo góc 20, lề 24/24/16/24, nền `surfaceContainerHigh`, tiêu đề `titleLarge`, lời `bodyMedium` màu `onSurfaceVariant`. "Opening": vòng chờ 40 dp nét 4 dp ở bên phải tiêu đề, `dismissOnClickOutside = false`. "Failed": hai nút xếp bên phải, "Cancel" chữ màu `primary`, "Try again" là `PrimaryButton`. Chạm ngoài hộp lỗi không đóng.

Tải lỗi vì mạng thì `RemoteAssets` cũng báo cho popup mất mạng chung (ADR-0024), nên popup hiện cùng hộp lỗi. Hộp thoại không mở cửa sổ mới khi đổi sang lỗi, nên popup hiện sau nằm trên. Đóng popup thì còn hộp lỗi với "Try again".

**Điều hướng:** `LessonsCallbacks(onOpenLesson: (ProjectId) -> Boolean, onComingSoon: () -> Unit)` thay `onLessonClick`. `AppNavHost` mở `EditorDestination` chỉ khi đang ở `LessonsDestination`, không bỏ màn Bài học khỏi ngăn xếp, nên đóng bài thì về màn Bài học.

**Log** (thẻ `Lessons`): "open: started", "open: ready resumed=…", "open: failed <lý do>", "open: cancelled". Không ghi tên bài hay mã dự án.

**Chữ mới** (`strings.xml`, kèm `values-vi`): "Opening lesson…", "Couldn't open the lesson", "Check your connection and try again. Your other lessons are safe.", "Cancel", "Try again" (dùng lại `lessons_retry`), mẫu tên "Lesson %1$d · %2$s".

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/data/LessonOpener.kt` | `LessonOpener`, `LessonOpenResult` |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/data/DefaultLessonOpener.kt` | Mở lại hay dựng dự án từ gói |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonOpenDialogs.kt` | Hai hộp thoại |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsUiState.kt` | `LessonOpeningUi`, `LessonToOpen`, `LessonsEffect` |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsViewModel.kt` | Mở, thử lại, hủy, sự kiện, cờ màn vẽ |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsScreen.kt` | Hộp thoại, quảng cáo ở `LessonsRoute`, thẻ kiểm thử |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/navigation/LessonsNavigation.kt` | Hai callback mới |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/di/LessonsScreenModule.kt` | Gắn `LessonOpener` |
| Sửa | `feature/lessons/src/main/res/values/strings.xml` | Chữ của hai hộp thoại, mẫu tên |
| Sửa | `feature/lessons/src/main/res/values-vi/strings.xml` | Bản tiếng Việt |
| Sửa | `feature/lessons/build.gradle.kts` | Phụ thuộc `:core:project` |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavHost.kt` | Mở màn vẽ từ màn Bài học, chú thích |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/DefaultLessonOpenerTest.kt` | Test dựng, mở lại, làm lại, dọn |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonOpenDialogsTest.kt` | Test hai hộp thoại |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/Fakes.kt` | `FakeLessonOpener`; bản giả trong bộ nhớ của `ProjectStore`, `ProjectRepository`, `LessonContent`, `LessonProgressStore`; gói bài mẫu trên thư mục tạm |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsViewModelTest.kt` | Test mở bài, sự kiện |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsRouteTest.kt` | Test quảng cáo, dựng lại, ra nền |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsScreenScreenshotTest.kt` | Ảnh hai trạng thái mới |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavHostTest.kt` | Mở màn vẽ từ bài học, về lại màn Bài học |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_opening_dark.png` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_opening_light.png` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_open-failed_dark.png` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_open-failed_light.png` | Ảnh chuẩn |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_open-failed_small.png` | Ảnh chuẩn khung thấp |
| Sửa | `docs/features/lessons/design/review/summary.md` | `scripts/design-compare.sh lessons` sinh |
| Tạo | `docs/features/lessons/design/review/LessonsScreen_opening_dark_compare.png` | Ảnh so sánh, script sinh |
| Tạo | `docs/features/lessons/design/review/LessonsScreen_opening_light_compare.png` | Ảnh so sánh, script sinh |
| Tạo | `docs/features/lessons/design/review/LessonsScreen_open-failed_dark_compare.png` | Ảnh so sánh, script sinh |
| Tạo | `docs/features/lessons/design/review/LessonsScreen_open-failed_light_compare.png` | Ảnh so sánh, script sinh |

Bốn file `.github/workflows/device-session.yml`, `scripts/design-compare/DesignCompare.java`, `scripts/device-session.sh`, `scripts/tests/run.sh` chỉ nhắc tên `summary.md` (file mỗi feature hay mỗi phiên thử đều có); plan chỉ đổi nội dung số đo trong bản của `lessons`, nên chúng không bị ảnh hưởng.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: đọc `FeatureFlag.EDITOR` (đã có). `FeatureFlag.LESSONS` vẫn chặn ở lối vào màn Bài học (T-050). Không thêm cờ.
- Quảng cáo: gọi vị trí đã có `AdPlacement.LESSON_START_INTER` (spec mục 5, T-007), mặc định tắt.
- Sự kiện phân tích: `lesson_start` với `lesson_id`, `group`, `resumed` (spec mục 6, câu hỏi 13).
- File R2: chỉ đọc gói bài đã khai ở spec mục 7, không thêm file.
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm thẻ bài thì vỏ app báo "Coming soon" | Mở màn vẽ; "Coming soon" chỉ khi cờ `EDITOR` tắt | `AppNavHostTest.lessonClick_showsComingSoon` | Viết lại tại chỗ thành `lesson_comingSoon`: màn Bài học giả gọi `onComingSoon`, giữ nguyên mọi câu khẳng định. Thêm `lesson_opensEditor_backToLessons` cho lối mở |
| `LessonsRoute` nhận `onLessonClick` và chuyển mã bài ra ngoài | `LessonsRoute` nhận `onOpenLesson`, `onComingSoon`; ViewModel mở bài | Các test của `LessonsRouteTest` | Giữ mọi câu khẳng định; chỉ đổi tham số ở chỗ dựng. `clicked` không được khẳng định ở test nào |
| `LessonsScreen` không có hộp thoại | Thêm tham số `opening`, mặc định `null` | `LessonsScreenTest`, ảnh chuẩn có sẵn của `LessonsScreenScreenshotTest` | Giữ, không ảnh cũ nào đổi; `LessonsScreen` vẫn nhận `onLessonClick` |
| `LessonsViewModel` nhận các tham số hiện có | Thêm `LessonOpener`, `Analytics`, `FeatureFlags` | `LessonsViewModelTest.cachedList_neverLoading`, `LessonsViewModelTest.eachFailure_isError` và các test khác của lớp | Giữ mọi câu khẳng định; chỉ thêm bản giả ở chỗ dựng |
| Xoay máy giữ màn đang mở | Không đổi | `AppNavHostTest.recreate_keepsEditorScreen`, `AppNavHostTest.recreate_keepsExportScreen`, `AppNavHostTest.recreate_keepsLessonsScreen`, `AppNavHostTest.recreate_keepsNewProjectScreen`, `AppNavHostTest.recreate_keepsProjectsScreen`, `AppNavHostTest.recreate_keepsSettingsScreen` | Giữ |
| Thanh điều hướng, tên màn, popup mất mạng | Không đổi | `AppNavigationBarTest.showsNavigationBar_onlyWhenLessonsEnabledOnTopLevelRoute`, `ScreenNameTest.reportedScreen_nullBeforeFirstEntryAndOnLoading`, `NetworkDialogControllerTest.sameScreenReportedAgain_keepsDialogAndRecordsNothing`, `EditorSoundPacksSheetTest.small_inviteComesIntoSight_buttonsReachable` | Giữ: chỉ trùng tên hay chú thích |

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-3: mở bài mới | Unit test (bản giả trong bộ nhớ của `ProjectStore`, ghi lại thứ tự lời gọi; tệp của gói là tệp thật trên thư mục tạm) | `DefaultLessonOpenerTest.newLesson_projectFromPack`: gói ba khung (`hold` 1, 2, 1), hai layer, một ô trống: tỷ lệ, độ phân giải, tốc độ, nền, thứ tự layer, `hold` đúng gói; byte từng ô đúng tệp của gói, ô trống không có tệp; mọi ô ghi trước `project.json`, `start` sau cùng; tiến độ bước 0, đúng số bước, phiên bản, mã dự án |
| KB-3: tên dự án | Unit test | `newLesson_name`: bài thứ 6 của thư viện, là bài 1 của nhóm Motion: "Lesson 6 · Stick figure walk"; tên quá dài không ném lỗi |
| KB-3: không tính vào danh sách và số dự án | Unit test | `newLesson_isLessonKind`: dự án ghi ra có `ProjectKind.Lesson` đúng mã bài. Phần lọc đã có test ở `:core:project`: `DefaultProjectRepositoryTest.projects_excludesLessonProjects`, `DefaultProjectRepositoryTest.createdCount_ignoresDuplicateLessonAndExternalWrites` |
| KB-3: tải lỗi | Unit test | `packUnavailable_nothingWritten`: không dự án nào trên đĩa, tiến độ không đổi |
| Ghi lỗi hay hủy giữa chừng không để lại dự án | Unit test | `writeFails_projectDeleted`: lỗi ở `writeFile`, `write`, `start`, mỗi ca một lần; `cancel_projectDeleted`: hủy lúc đang ghi ô; `cancelDuringStart_projectKept`: hủy khi `start` đang chạy, kho trỏ tới dự án còn trên máy; `cancelThenOpen_oneProject`: hủy rồi mở lại cùng bài khi lượt cũ chưa dừng; `cancelledLoad_otherLessonOpens`: `loadPack` của A chưa trả sau khi hủy, B vẫn mở xong |
| KB-4: bài dở | Unit test | `inProgress_sameProject`: ở bước 3, dự án có một ô đã sửa: trả mã dự án cũ, `resumed`, không gọi `loadPack`, tiến độ và ô không đổi |
| KB-4: cả vòng | Unit test | `leaveAtStepThree_reopensThere`: mở bài mới, vẽ một ô, tới bước 3 trên 4 rồi mở lại bằng opener mới: đúng dự án, đúng bước, còn nét, không tải lại gói |
| KB-4: bản nội dung cũ | Unit test | `inProgress_keepsItsVersion`: danh sách ở `v2`, lượt dở ở `v1`: vẫn `v1` |
| Dọn thư mục dở không xóa bài đang dựng | Unit test | `newLesson_afterCleanUp`: `projects` giả chạy dọn ở lần đọc đầu: lần đọc đó xong trước lời gọi `writeFile` đầu tiên |
| Dự án của lượt dở không còn | Unit test | `inProgress_projectGone_startsAgain`: dựng mới từ bước 1, `resumed` là sai |
| Dự án của lượt dở không đọc được | Unit test | `inProgress_unreadable_fails`: `Corrupt` và `NewerVersion`: `Failed`, không xóa, không ghi, tiến độ không đổi |
| Lần đọc tiến độ đầu bỏ sót lượt dở | Unit test | `progressReadLate_attemptKept`: lần đầu rỗng, trước `start` có lượt dở: trả lượt dở, dự án vừa dựng bị xóa, `start` không gọi |
| KB-5: làm lại bài đã xong | Unit test | `done_startsAgain`: dự án mới ở bước 1, nhãn xong còn, dự án cũ bị xóa sau khi `start` xong; `start` lỗi thì dự án cũ còn nguyên |
| KB-3: hộp thoại, thử lại, hủy | Unit test | `LessonsViewModelTest.open_showsOpening_thenReady`, `openFails_retry_opens`, `openCancelled_backToList` (bản giả không chịu dừng ngay; mở bài khác xong rồi job cũ mới trả kết quả: chỉ bài sau mở), `cancelAfterReady_ignored` |
| KB-3: chạm hai thẻ | Unit test | `LessonsViewModelTest.secondTap_ignored`: khi đang mở, khi đã sẵn sàng, khi hộp lỗi đang hiện |
| KB-3: xoay máy không tải lại | Compose UI test | `LessonsRouteTest.recreate_whileOpening_opensOnce`: `ActivityScenario.recreate()` lúc `open` còn chờ: `open` gọi một lần, mở một lần |
| KB-3: sự kiện | Unit test | `LessonsViewModelTest.opened_logsLessonStart`: ghi sau `onLessonOpened`, đúng ba tham số cho bài mới và bài dở; gọi hai lần chỉ ghi một; lỗi và hủy thì không ghi |
| KB-3: quảng cáo trước khi mở | Compose UI test | `LessonsRouteTest.ad_thenOpen`: quảng cáo giả giữ `onFinished`: chưa mở màn vẽ; thả ra thì mở. `openFails_noAd`, `cancel_noAd`; `secondLesson_adAgain`: mở bài A, quay về, mở bài B, quay về, mở lại B (cùng mã dự án): quảng cáo gọi ba lần |
| Chạm lúc chuyển màn | Compose UI test | `LessonsRouteTest.tapWhileEntering_opens`: màn đang hiện dần thì chạm vẫn mở bài, có quảng cáo; `tapWhileLeaving_opensNothing`; `tapAfterLeavingWhileEntering_opensNothing`: back khi màn còn đang hiện dần; `userLeftMeanwhile_noEvent`: vỏ app không mở thì không ghi sự kiện, hộp thoại đóng, lần chạm sau vẫn mở được |
| Bài không còn trong danh sách mới | Unit test | `LessonsViewModelTest.retry_lessonGoneFromList_dialogStays` |
| Gói có giá trị lạ | Unit test | `packValueUnknown_nothingWritten` |
| Dựng lại khi quảng cáo phủ | Compose UI test | `LessonsRouteTest.recreate_underAd_opensOnce`: mở một lần, quảng cáo gọi một lần; bài thứ hai đang chờ quảng cáo thì `onFinished` cũ không mở nó |
| App bị tắt khi quảng cáo phủ | Unit test | `LessonsViewModelTest.readyRestored_opensAndLogs`: ViewModel mới với `SavedStateHandle` cũ: `ready` còn, `lesson_start` ghi một lần |
| Ra nền khi đang tải | Compose UI test | `LessonsRouteTest.openFinishesInBackground_noAdOnReturn`: đưa activity về `CREATED` rồi cho `open` xong, về lại `RESUMED`: mở màn vẽ một lần, không gọi quảng cáo |
| KB-10: cờ màn vẽ tắt | Unit test | `LessonsViewModelTest.editorOff_comingSoon`: cờ tắt rồi bật lại giữa chừng; tắt lúc hộp lỗi đang hiện rồi bấm thử lại; không gọi `open` khi tắt |
| Điều hướng | Compose UI test (vỏ app, màn giả) | `AppNavHostTest.lesson_opensEditor_backToLessons`: mở màn vẽ với đúng mã; back về màn Bài học; `lesson_openedTwice_oneEditor`; `lesson_comingSoon` |
| Hộp thoại theo thiết kế | Compose UI test | `LessonOpenDialogsTest`: chữ, bề rộng 328 dp ở khung 411 dp và khung 360 dp, back gọi hủy, chạm ngoài không đóng, màu chữ "Cancel" đo trên ảnh vẽ ra |
| Đúng thiết kế | Screenshot test, ảnh so sánh `scripts/design-compare.sh lessons` | `LessonsScreen_opening_light`, `LessonsScreen_opening_dark` (dừng đồng hồ, `mainClock.advanceTimeBy`; cách chụp ở mục 4.1), `LessonsScreen_open-failed_light`, `LessonsScreen_open-failed_dark` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `LessonsScreen_open-failed_small.png` |
| Ảnh thiết kế của ticket khác (T-050): `LessonsScreen_list_light`, `LessonsScreen_list_dark`, `LessonsScreen_loading_light`, `LessonsScreen_loading_dark`, `LessonsScreen_error_light`, `LessonsScreen_error_dark` | Screenshot test | Đã có, không đổi |
| Ảnh thiết kế của ticket khác (T-053): `LessonDoneScreen_default_light`, `LessonDoneScreen_default_dark`, `LessonDoneScreen_last-lesson_light`, `LessonDoneScreen_last-lesson_dark` | Screenshot test | T-053 vẽ |
| Làm trọn một bài, đóng rồi mở lại đúng bước | Kiểm tra thủ công (máy thật: khác, cần nội dung bài mẫu của T-049 trên R2 staging) | Mở bài, vẽ, "Next step" hai lần, đóng, mở lại; tắt app giữa chừng rồi mở lại |

**Ngoại lệ viết test trước:** dòng gắn Hilt ở `LessonsScreenModule` và phụ thuộc Gradle, trình biên dịch kiểm.

### 4.1. Chạy thử

**Code mở bài** (anh Nhật đồng ý chạy thử ngày 2026-12-26): nhánh `trial/T-052-mo-bai-hoc`, commit `77285be`, tách từ `e232bcc`. Phiên thực hiện lấy code từ nhánh này. Không merge nhánh thử.

- **Kết quả:** `scripts/check.sh` qua ở `77285be` (4816 test JVM, 0 lỗi, 264 ảnh; `:feature:lessons` 93 test). Trước đó, một lượt trên cùng commit và một lượt trên `fd990bb` đỏ ở đúng hai test có từ trước, `LessonsViewModelTest.thumbnail_loadsOnce` và `thumbnail_failureTriedAgain`: mockk không tự gắn được vào JVM. Chạy cả module 4 lần thì nhánh chính `e232bcc` cũng đỏ 2 lần ở đúng hai test này, nhánh thử đỏ 2 lần. Chưa rõ nguyên nhân gốc; gặp lại thì chạy lại, không sửa test trong ticket này (T-072).
- **Thử làm hỏng:** bỏ từng chỗ xử lý quan trọng thì test tương ứng đỏ. Riêng lần kiểm hủy ngay sau khi lấy khóa không có test riêng: bỏ nó thì lần kiểm sau vẫn chặn được.
- **Rà soát độc lập code thử:** 0 chặn, 5 nên sửa, 8 ghi chú. Đã sửa cả 5 điểm nên sửa và hai ghi chú; phần còn lại ở mục 6. Rà soát lại bản sửa: 0 chặn, 2 nên sửa, 4 ghi chú; đã sửa hai điểm nên sửa, có test đỏ khi bỏ từng chỗ sửa. Phần sửa cuối này (`fd990bb..77285be`) chưa được rà soát lại.
- **Chưa thử:** máy thật và emulator (cần nội dung bài T-049).

**Cách chụp ảnh `opening`**, vì hộp thoại là cửa sổ riêng và có vòng chờ:

- **Cách làm:** test tạm trong `:feature:lessons` (đã xóa), `runComposeUiTest` với `mainClock.autoAdvance = false`, một `Dialog` có `CircularProgressIndicator`, `mainClock.advanceTimeBy(500L)`, rồi `captureScreenRoboImage(<đường dẫn>)` (`@OptIn(ExperimentalRoborazziApi::class)`).
- **Kết quả:** ảnh có cả màn nền, lớp tối của hệ thống và hộp thoại với vòng chờ. Chạy hai lần trên macOS cho hai ảnh giống nhau từng byte, mỗi lần dưới 10 giây. Chưa so với CI Linux.
- **Lưu ý:** `scripts/check.sh` chỉ dò lệnh `captureRoboImage`, nên không tự ghi ảnh thiếu của `captureScreenRoboImage`. Ghi hai ảnh `opening` bằng lệnh ghi ảnh chuẩn ở `CLAUDE.md`, rồi xem `git status` thấy đủ năm ảnh mới.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (gọi vị trí quảng cáo mới trong luồng), 4 (sự kiện `lesson_start`). Cả hai đã có trong spec `confirmed`.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Nhiều phần của `:feature:lessons`, và `AppNavHost` |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế đã duyệt; sáu câu hỏi ở mục 8, câu nào cũng có đề xuất |
| C. Khả năng kiểm chứng tự động | 2 | Test JVM phủ các tiêu chí; chạy thật phải chờ nội dung bài |
| D. Ảnh hưởng chéo | 2 | `AppNavHost.kt`, `LessonsScreen.kt` cũng bị T-051, T-053 sửa |
| E. Độ mới của kỹ thuật | 1 | Theo mẫu màn Tạo dự án |
| **Tổng** | 8 | **Mức: Cao** vì chạm điểm chặn |

## 6. Ảnh hưởng chéo

- File dùng chung: `AppNavHost.kt`. T-053 mở bài tiếp từ màn Hoàn thành, nên dùng lại `LessonOpener`.
- **Phụ thuộc nội dung:** spec câu 4 yêu cầu hai bài mẫu trên R2 staging trước ticket mở bài. Nội dung đó là T-049, chưa có. Code và test không cần nó, nhưng chưa có thì không thử được trên máy thật.
- Đề xuất thứ tự chạy: trước T-053, T-054.
- **KB-5 chỉ thấy được trên app sau T-053:** chưa code nào đánh dấu bài đã xong. Trước đó, bấm "Finish" thì về màn Bài học và bài vẫn dở ở bước cuối. Người thử staging cần biết điều này.
- **Dành cho T-053:** `saveLayers`, `saveFrames`, `saveCamera`, `saveLessonStep` và các hàm cùng kiểu của màn vẽ đọc dự án ngoài khóa của kho rồi mới lưu, nên có thể ghi lại một dự án vừa bị xóa. Khi T-053 cho làm lại bài ngay sau khi xong, phải chờ màn vẽ lưu hết trước khi xóa dự án cũ.
- **Giới hạn đã có từ trước:** dự án bài học có tệp hỏng vẫn hiện trong danh sách dự án, vì kho không đọc được nó là bài học. T-052 là ticket đầu tiên tạo dự án bài học trên máy, nên lỗi này có thể gặp từ đây. Ticket riêng: T-073.
- **Chấp nhận:** bài mở xong ở nền rồi hệ thống tắt app thì `lesson_start` đã ghi, lần mở lại ghi thêm một lần với `resumed` là đúng.

## 7. Điều kiện dừng riêng

- Ảnh chuẩn nào ngoài năm ảnh mới của mục 3.2 đổi: dừng.

## 8. Câu hỏi cho người duyệt

Anh Nhật đồng ý cả sáu đề xuất ngày 2026-12-26 trong phiên ("Đồng ý triển khai tiếp theo đề xuất của AI."). Lời duyệt plan ở mục 9.

1. **Mở lại bài đang dở có phải tải lại gói bài trước không?** Spec chỉ nói tải khi bài chưa mở lần nào.
   - Đề xuất của AI: không. Màn vẽ mở ngay với nét đã vẽ, thẻ bước tự tải và có nút thử lại. Đổi lại: khi gói trên máy đã mất và máy chủ lỗi, người dùng vào màn vẽ mà thẻ bước báo lỗi.
2. **Bài đang dở mà dự án của nó không đọc được thì làm gì?** Tệp có thể hỏng hẳn, hay chỉ lỗi đọc nhất thời; app không phân biệt được.
   - Đề xuất của AI: báo "Couldn't open the lesson" và không xóa gì, để không làm mất nét vẽ. Đổi lại: nếu tệp hỏng hẳn thì bài đó không mở lại được tới khi có cách làm lại từ đầu.
3. **Hai điểm nhỏ của màn vẽ mà rà soát T-039 nêu** (nét đang vẽ rơi vào bước mới khi bấm "Next step"; màn hình tắt giữa đoạn mẫu dài).
   - Đề xuất của AI: làm thành ticket riêng theo đường làm nhanh trước T-052, vì nằm ở `:feature:editor` và không liên quan việc mở bài.
4. **Mức chờ "15 giây" của spec tính thế nào?** Bộ tải chung chờ kết nối 15 giây, rồi chờ dữ liệu 15 giây.
   - Đề xuất của AI: giữ mức của bộ tải chung. Đặt giới hạn 15 giây cho cả lượt tải thì mạng chậm, gói 2 MB đang tải dở, cũng bị báo lỗi.
5. **Bài mở xong lúc app đang ở nền thì khi quay lại có hiện quảng cáo không?**
   - Đề xuất của AI: không, mở thẳng màn vẽ, như màn Tạo dự án. Người vừa quay lại app không gặp ngay một quảng cáo toàn màn hình.
6. **Bấm back đúng lúc bài vừa dựng xong thì sao?** Thẻ có thể hiện bài đang dở dù người dùng chưa vào; với bài đã xong thì hoạt hình cũ đã bị xóa.
   - Đề xuất của AI: chấp nhận. Khoảng này rất ngắn, và lần chạm sau mở đúng bài ở bước 1.

**Rà soát độc lập (2026-12-26, agent mới, chỉ đọc, trên plan):** lần đầu 2 chặn, 7 nên sửa, 5 ghi chú; lần hai 0 chặn, 3 nên sửa, 3 ghi chú. Mọi điểm chặn và nên sửa đã sửa; ba điểm nên sửa của lần hai chưa được rà soát lại. Hai điểm chặn: test dựa vào lớp `internal` của `:core:project`; dự án bài dở không đọc được bị xóa và dựng lại.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt trong phiên ngày 2026-12-26, AI ghi theo lời đồng ý nguyên văn: "Duyệt toàn bộ." Đó là trả lời câu hỏi: "Anh có duyệt plan T-052 (mở bài học), nhận luôn phần duyệt chéo theo ngoại lệ một dev, cho em merge PR #167 chứa plan này vào nhánh chính khi CI xanh, và tạo hai ticket nhỏ trên không?" Mọi câu hỏi ở mục 8 theo đề xuất. Hai ticket là T-072 và T-073.

## 10. Nhật ký thực hiện

### RUN-20261227-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #170, commit merge `c385f92`, 2026-12-26 18:22 UTC).
- **Nhánh, PR:** `claude/T-052-mo-bai-hoc`, PR #170. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** phiên chính làm bước 3 tới 5 trong worktree riêng, lấy code từ nhánh thử `77285be`: test và khung rỗng `6885d8e`, code `fb4bb7f`, cả hai trùng nhánh thử (trừ khung rỗng); phần sửa theo rà soát `97592a5`; ảnh chuẩn và ảnh so sánh `f0d0c5d`, ghi trên Linux.
- **Test viết trước:** test JVM mọi module trên khung rỗng: 4816 test, 55 đỏ vì `TODO("T-052")`, đúng 55 test mới; không test cũ nào đỏ. Năm test ảnh cũng đỏ, vì hộp thoại là khung rỗng.
- **Rà soát độc lập:** 0 chặn, 1 nên sửa, 2 ghi chú. Đã sửa điểm nên sửa: hộp thoại "Opening lesson…" còn phủ lên màn vẽ trong lúc chuyển màn (khoảng 0,7 giây), vì `collectAsStateWithLifecycle` ngừng đọc khi màn Bài học dừng. `opening` nay đọc bằng `collectAsState()`; test `LessonsRouteTest.editorOpens_dialogGoneWhileFadingOut` đỏ trên `fb4bb7f`, xanh sau khi sửa. Phần `fd990bb..77285be` đã được rà soát, không thấy lỗi khác. Rà soát lại phần sửa: 0 chặn, 0 nên sửa.
- **Kết quả CI:**
  - `scripts/check.sh`: "Test JVM: 4817 test, 0 lỗi. Ảnh screenshot: 264", "Cổng chất lượng: QUA".
  - `pr-check` 51985319186 xanh, một vòng.
  - `main-guard`: 51989237713 xanh (guard, ui-test).
- **Lệch so với plan:** Không có tệp ngoài mục 3.2. `LessonsRouteTest.kt` chỉ thêm một test và một biến của bản giả sau commit test, theo điểm nên sửa (ADR-0029); không câu khẳng định nào đổi. Test đỏ có từ trước của mockk (T-072) không gặp lần nào.
- **Cần người xem:** năm ảnh chuẩn mới, bốn ảnh so sánh; nút "Try again" cao 52 dp, thiết kế 48 dp; làm trọn một bài trên máy thật sau T-049.
