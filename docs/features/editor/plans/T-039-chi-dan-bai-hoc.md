---
ticket: T-039
title: Chỉ dẫn bài học trên màn vẽ
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 15.2M        # trung vị cỡ M của scripts/token-usage.py estimate (33 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-039: CHỈ DẪN BÀI HỌC TRÊN MÀN VẼ

## 1. Tóm tắt

Khi dự án đang mở là dự án bài học, màn vẽ hiện thẻ của bước đang làm (tên, "3 / 6", lời, "Show me", "Next step"), nét dẫn màu đỏ trên canvas, tiêu đề "Step 3 of 6", nút đóng, không có "Export". "Next step" ghi bước vào kho tiến độ của `:core:lessons` và vào dự án; bước cuối báo cho vỏ app. Kiểm bằng test JVM và ảnh chuẩn. Chưa có lối mở bài học (T-052), nên chưa chạy được trên emulator hay máy thật. **Code của plan chưa được chạy thử** (mục 4.1).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-18, tiêu chí 1 | Tiêu đề hiện tên bài và bước ("Lesson 1 · Bouncing ball", "Step 3 of 6"), nút đóng thay nút quay lại, không có "Export" | Dòng trên là tên của dự án bài học, do T-052 đặt khi dựng dự án (câu hỏi 1). Khi phát thử hay chọn nhiều khung, dòng dưới vẫn hiện như dự án thường |
| KB-18, tiêu chí 2 | Thẻ có tên bước, "3 / 6", lời, "Show me", "Next step"; nét dẫn đỏ trên canvas | Lời của bài chỉ có tiếng Anh (spec lessons, câu hỏi 5). Nét dẫn hiện ở khung của bước, không vào layer, ảnh thu nhỏ hay file xuất |
| KB-18, tiêu chí 3 | "Next step" sang bước sau; ở bước cuối thì sang màn Hoàn thành | Màn Hoàn thành là T-053. Plan này lưu xong rồi gọi `onLessonDone`; vỏ app tạm đưa về màn trước (câu hỏi 2) |
| KB-18, tiêu chí 4 | "Show me" phát đoạn mẫu trên canvas, xong trả về khung đang vẽ | Phát một lượt theo tốc độ khung của gói bài, không có âm |
| KB-18, tiêu chí 5 | Mọi công cụ dùng được; bài không vào danh sách và không tính số dự án | Phần sau đã có ở `:core:project` (`isUserProject`), test cũ giữ. Phần đầu: không khóa công cụ nào, thẻ không che công cụ |
| KB-18, tiêu chí 6 | Nút đóng hay back: tự lưu xong rồi về màn Bài học, giữ bước | Dùng `onBackClick` có sẵn: vỏ app bỏ màn vẽ khỏi ngăn xếp nên về màn đã mở nó, là màn Bài học khi T-052 mở. Quảng cáo xen giữa là T-041 |

Thiết kế tham chiếu: `features/editor/design/README.md`, `design/screens/EditorScreen_lesson-step_light.png`, `EditorScreen_lesson-step_dark.png` (số liệu ở `design/context/` cùng tên).

ADR liên quan: ADR-0001 (feature chỉ phụ thuộc core), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0031 (test có sẵn).

Quyết định đã có: kho tiến độ là nguồn chính của bước, màn vẽ ghi cả kho lẫn `ProjectKind.Lesson.step` (plan T-048, câu hỏi 5).

## 3. Giải pháp

### 3.1. Cách làm

**Nguồn chỉ dẫn** (`LessonGuides`, mẫu `ReferenceStore`: `EditorRepository` kế thừa, `DefaultEditorRepository` ủy quyền, nên `EditorViewModel` không thêm tham số):

- `lessonAttempt(project): Flow<LessonAttempt?>`: lượt đang làm của `project.kind.lessonId` trong `LessonProgressStore.progress`, chỉ khi `attempt.projectId` là dự án này. Kho đọc lỗi thì phát tiến độ rỗng rồi tự đọc lại (`DataStoreLessonProgressStore`), nên ViewModel theo dõi luồng này tới khi có lượt đầu tiên, không đọc một lần.
- `loadLesson(lessonId, contentVersion): LessonPack?`: `LessonContent.loadPack`, `null` khi `Unavailable`. Gói đã có trên máy thì không cần mạng.
- `guideImage(pack, step): Bitmap?`, `demoImage(pack, step, index): Bitmap?`: giải mã ở `Dispatchers.IO`; không có, hỏng hay hết bộ nhớ thì `null` kèm một dòng log không có đường dẫn.
- `setLessonStep(lessonId, step): Boolean`: `LessonProgressStore.setStep`, ném `IOException`. Trả `false` là không còn lượt đang làm: coi như xong, không ghi lại.
- `EditorRepository.saveLessonStep(id, step)`: ghi `kind.step` vào `project.json` dưới `projectJsonLock`, như `saveCamera`; dự án không phải bài học thì trả `SAVED` mà không ghi.

**Trạng thái:** `EditorUiState.Ready.lesson: LessonUi?`, `null` với dự án thường. `LessonUi(step, stepCount, title, instruction, hasDemo, guide: Bitmap?, frameId: FrameId?, demo: Bitmap?, demoRunning, failed)`; `title` rỗng khi gói chưa tải xong.

**ViewModel:**

- `open()`, dự án bài học: mở như dự án thường (khung đã lưu trong `SavedStateHandle`, không có thì khung đầu), không có "Export". Rồi theo dõi `lessonAttempt`; có lượt thì bước là `attempt.step`, kẹp theo số nhỏ hơn giữa `attempt.stepCount` và số bước của gói (`setStep` ném `IllegalArgumentException` khi vượt), và tải gói trong một job riêng, canvas không chờ. Chưa có lượt thì `lesson = null`, màn vẽ dùng như thường.
- Gói tới: khung và layer của bước chỉ có trong gói. Nhảy tới đó khi lần mở này chưa có khung lưu trong `SavedStateHandle` và người dùng chưa vẽ, chưa hoàn tác, chưa chọn khung hay layer; không thì giữ nguyên chỗ đang vẽ, chỉ hiện thẻ và nét dẫn (câu hỏi 6). "Try again" theo cùng luật.
- `open()` lần nữa ("Try again" của màn lỗi) hủy các job gói, nét dẫn và đoạn mẫu, như `frameJob`.
- Gói không tải được: `failed = true`, thẻ hiện "The steps didn't load" và "Try again" (`onLessonRetry`); vẽ vẫn được.
- `exportEnabled` của `uiState` là `false` khi `project.kind` là bài học.
- `onLessonNext()`: bỏ qua khi gói chưa có, khi `exporting` hay `leaving`, khi một lần sang bước còn chờ, và trong 500 ms sau lần sang bước trước (đồng hồ `elapsedMillis`), để chạm đúp không nhảy hai bước hay kết thúc bài. Dừng đoạn mẫu và phát thử, kết thúc vùng chọn trên canvas và chọn nhiều khung, đóng bảng, chờ hoàn tác đang chạy (`afterHistory`). Chưa phải bước cuối: tăng bước, mở khung của bước mới (cùng khung thì không đọc lại khung), chọn layer, nạp nét dẫn. Chỉ số khung và layer kẹp trong phạm vi hiện có; layer đang ẩn thì bật lên (câu hỏi 5).
- Bước cuối: lưu như "Export" (`SaveTrigger.EXPORT`, cùng cờ `exporting`, nên Back và "Finish" chồng nhau chỉ có một kết quả), rồi gửi `EditorEffect.LessonDone(lessonId, projectId)`; lưu lỗi thì ở lại và báo như "Export". Không gọi `LessonProgressStore.complete`: đánh dấu xong và sự kiện `lesson_complete` là của T-053.
- Ghi bước vào kho **ngay khi bấm "Next step"**, trên `workScope`, các lần ghi nối tiếp nhau như `pressureWriteJob`: app bị tắt đột ngột vẫn mở lại đúng bước (spec lessons KB-4; plan T-048, câu hỏi 5). Lỗi thì giữ cờ `lessonStepPending`, lượt lưu sau ghi lại. Back và "Finish" chờ lần ghi này.
- `saveLessonStep` (bước trong `project.json`) đi theo tự lưu với cờ `lessonStepStale`, trong `saveRound` sau camera. Kết quả của cả hai vào `layersOk`, hai cờ vào `settingsStale` của `updateSaveStatus`, để Back không rời màn như đã lưu xong khi ghi lỗi.
- `onLessonDemo()`: đang phát thì dừng; không thì dừng phát thử và phát một lượt. Ảnh thứ i tới hạn ở `begin + i × 1000 / frameRate` ms tính từ lúc ảnh đầu hiện, nên thời gian giải mã không cộng dồn; ảnh tới muộn thì hiện ngay khi có, quá hạn ảnh sau thì bỏ. Nạp trước một ảnh, giải mã vào ba bitmap dùng xoay vòng (`inBitmap`), vì một ảnh 1080p chiếm khoảng 8 MB và gói cho tới 120 ảnh mỗi bước. Hết thì `demo = null`. Ảnh `null` thì bỏ qua; mọi ảnh `null` thì báo "The example can't be shown".
- Đoạn mẫu dừng trong `stopPlayback()`, trước chỗ hàm trả về sớm khi không phát thử: nhờ vậy dừng theo mọi lối đã gọi hàm đó (hoàn tác, làm lại, chọn, thêm, nhân bản, dán, xóa, nhấn giữ khung, xem lại hướng dẫn, ra nền, `ON_PAUSE`, Back). Thêm lời gọi ở `onToolClick`, `onToolAgain`, `onSheetOpen` và khi sang bước, là những chỗ chưa gọi.
- Nạp nét dẫn hay đoạn mẫu của bước cũ xong sau khi đã sang bước thì bỏ kết quả.
- Log: "Lesson: step 3 of 6", "Lesson: done", "Lesson: demo", "Lesson: guide not read"; không ghi mã dự án hay chữ của bài.

**Canvas** (`EditorCanvas`): khi khung đang mở là `lesson.frameId` và không phát thử, `guide` vẽ phủ kín canvas, trên mọi layer, dưới thước và trục đối xứng. Khi `demo` khác `null`, canvas vẽ màu nền rồi ảnh đó, như khung phát thử, và một ngón không vẽ.

**Khung của bước:** `lesson.frameId` tính lại mỗi khi danh sách khung đổi, luôn theo số thứ tự kẹp vào khung cuối, để trong cùng lần mở và sau khi mở lại cho cùng kết quả.

**Thẻ** (`EditorLessonCard`, tệp `EditorLesson.kt`), trong vùng vẽ, ngay trên dòng thời gian: cách mép 12 dp, cách đáy 8 dp, rộng tối đa 387 dp và ở giữa trên màn rộng, `surfaceContainerHigh`, bo 14 dp, lề 14/16/12/16, cách dòng 12 dp. Hàng đầu: icon `school` 20 dp màu `primary`, tên bước `titleMedium`, "3 / 6" `labelMedium` (dùng lại `editor_frame_counter`). Lời `bodyMedium`. Hàng nút căn phải: "Show me" (icon `play_circle`, chữ `primary`; đang phát thì "Stop"), "Next step" (nền `primary`; bước cuối là "Finish").

- Bước không có đoạn mẫu thì không có nút "Show me" (câu hỏi 4).
- Canvas nằm dưới thẻ như thiết kế. Thanh công cụ, cột bên phải, chip thước, thanh vùng chọn và thông báo ngắn chỉ dùng phần phía trên thẻ, nên không nút nào bị che (câu hỏi 3). `EditorScreen` giữ chiều cao thẻ (`onSizeChanged`), truyền cho `EditorWorkspace` và làm lề đáy của `SnackbarHost`, vì thông báo nằm ở `EditorScreen`. Thanh công cụ vốn cuộn được khi thiếu chỗ.
- Thẻ cao tối đa nửa vùng vẽ; dài hơn thì lời chỉ dẫn cuộn, hai nút luôn thấy.
- Thẻ ẩn khi phát thử. Bảng mở ở đáy nằm đè lên thẻ. Thẻ nhận mọi chạm trong vùng của nó.
- Phần chữ là vùng thông báo cho trình đọc màn hình, tên bước là heading.

**Thanh tiêu đề:** dự án bài học thì icon `ic_editor_close` với mô tả "Close lesson"; dòng dưới là "Step 3 of 6" thay dòng lưu, trừ khi phát thử hay chọn khung. Không có `lesson` (không có lượt đang làm) thì dòng lưu như cũ. Lưu lỗi vẫn báo bằng thông báo ngắn.

**Nút back của máy:** đang phát đoạn mẫu thì dừng nó; còn lại theo thứ tự có sẵn, cuối cùng là `onBackClick`.

**Vỏ app:** `editorScreen(...)` và `EditorCallbacks` thêm `onLessonDone: (lessonId: String, projectId: ProjectId) -> Unit`. `EditorRoute` nhận nó với mặc định rỗng, nên các test khác dựng `EditorRoute` không phải sửa. `AppNavHost` kiểm đích hiện tại là màn vẽ như `onExport`, rồi tạm bỏ màn vẽ khỏi ngăn xếp như `onBack`; T-053 đổi thành mở màn Hoàn thành.

**Hướng dẫn 9 bước** (T-038) không tự hiện ở bài học; "Replay tour" vẫn mở được và lớp phủ của nó nằm trên thẻ bài học. Bước 9 khi đó không có chỗ khoanh (không có "Export") và hiện thẻ ở giữa, đã có sẵn.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/build.gradle.kts` | Phụ thuộc `:core:lessons` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/LessonGuides.kt` | Giao diện ở mục 3.1 |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultLessonGuides.kt` | Cài đặt trên `LessonContent`, `LessonProgressStore` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | Kế thừa `LessonGuides`; `saveLessonStep` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Ủy quyền `LessonGuides`; `saveLessonStep` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/di/EditorModule.kt` | Gắn `DefaultLessonGuides` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorLesson.kt` | `LessonUi`, `EditorLessonCard` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `lesson`; `EditorEffect.LessonDone`, `LessonDemoFailed` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Các hàm ở mục 3.1 |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối ViewModel, back, thanh tiêu đề, thẻ test, thông báo |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | `onLessonNext`, `onLessonDemo`, `onLessonRetry` của `EditorSheetActions` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Thẻ, phần chừa chỗ phía trên thẻ |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Nét dẫn, đoạn mẫu |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/navigation/EditorNavigation.kt` | `onLessonDone` |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_school.xml` | Chép từ `feature/projects/src/main/res/drawable/ic_school.xml` |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_play_circle.xml` | Material Symbols Rounded `play_circle` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | Chuỗi mới, bảng dưới |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Như trên |
| Sửa | `app/src/main/kotlin/com/vgl/draw/animation/navigation/AppNavHost.kt` | `EditorCallbacks.onLessonDone` |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/navigation/AppNavHostTest.kt` | Một test mới |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultLessonGuidesTest.kt` | Test nguồn chỉ dẫn |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorLessonTest.kt` | Test ViewModel |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorLessonScreenTest.kt` | Test thẻ, thanh tiêu đề, canvas |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository` cài `LessonGuides`; `sampleLesson()` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Tham số mới của hàm dựng; hai test `saveLessonStep` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultReferenceStoreTest.kt` | Tham số mới của hàm dựng |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Hai test mới |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Ba screenshot test |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_lesson-step_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_lesson-step_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_lesson-step_small.png` | Ảnh chuẩn mới, khung thấp |
| Tạo | `docs/features/editor/design/review/EditorScreen_lesson-step_light_compare.png` | Do `scripts/design-compare.sh editor` sinh |
| Tạo | `docs/features/editor/design/review/EditorScreen_lesson-step_dark_compare.png` | Do `scripts/design-compare.sh editor` sinh |
| Sửa | `docs/features/editor/design/review/summary.md` | Hai dòng `lesson-step` do script ghi |

Chuỗi mới (tiếng Anh; tiếng Việt):

| Tên | Tiếng Anh | Tiếng Việt |
| --- | --- | --- |
| `editor_lesson_close` | Close lesson | Đóng bài học |
| `editor_lesson_step` | Step %1$d of %2$d | Bước %1$d / %2$d |
| `editor_lesson_demo` | Show me | Xem mẫu |
| `editor_lesson_demo_stop` | Stop | Dừng |
| `editor_lesson_next` | Next step | Bước tiếp |
| `editor_lesson_finish` | Finish | Hoàn thành |
| `editor_lesson_failed` | The steps didn't load. You can still draw. | Chưa tải được các bước. Bạn vẫn vẽ được. |
| `editor_lesson_demo_failed` | The example can't be shown | Không hiện được đoạn mẫu |

"Try again" dùng lại `editor_retry`.

Nơi khác nhắc tới `docs/features/editor/design/review/summary.md` (`.github/workflows/device-session.yml`, `scripts/design-compare/DesignCompare.java`, `scripts/device-session.sh`, `scripts/tests/run.sh`) không bị ảnh hưởng: chúng dùng tên chung `summary.md`, không đọc hai dòng `lesson-step`.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: không thêm; nằm trong cờ `EDITOR`. Cờ bài học chặn ở lối vào (T-050, T-052).
- Quảng cáo: Không chạm. Dải `editor_top_native` là T-040, `editor_exit_inter` là T-041.
- Sự kiện phân tích: Không chạm. `lesson_start` là T-052, `lesson_complete` là T-053.
- File R2: Không chạm. Đọc gói bài qua `LessonContent` có sẵn.
- Dữ liệu trên máy: không thêm khóa; ghi `step` của kho tiến độ và của `project.json`, cả hai trường đã có.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `:feature:editor` thêm phụ thuộc module `:core:lessons` đã có.

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Dự án bài học mở như dự án thường, có "Export" khi cờ bật | Không có "Export", dòng "Step n of m" | `EditorTourTest.seen_orLesson_noTour`, các test dùng `ProjectKind.Lesson` của `EditorViewModelTest` | Giữ: chúng kiểm hướng dẫn và sự kiện `project_open`, không kiểm "Export" hay dòng lưu; `lessonAttempt` của bản giả mặc định `null` |
| Thanh công cụ, cột phải, chip, thanh vùng chọn dùng cả vùng vẽ | Chừa phần của thẻ, chỉ khi có `lesson` | `EditorScreenTest`, `EditorSelectionBarTest`, ảnh chuẩn của mọi trạng thái khác | Giữ, không ảnh nào đổi: phần chừa là 0 khi không có `lesson` |
| `EditorCallbacks`, `EditorRoute`, `editorScreen` không có `onLessonDone` | Thêm tham số | `AppNavHostTest`, `EditorRouteTest` | Giữ mọi câu khẳng định; `EditorRoute` có mặc định, chỉ bản giả của `AppNavHostTest` nhận thêm hàm gọi lại |
| `DefaultEditorRepository` nhận tám tham số | Thêm `lessons: LessonGuides` | `DefaultEditorRepositoryTest`, `DefaultReferenceStoreTest` | Giữ mọi câu khẳng định; chỉ thêm tham số ở chỗ dựng |

## 4. Kiểm thử

Dữ liệu chung: `sampleLesson()` là gói 6 bước, bước 3 (chỉ số 2) "Squash on impact" với lời của thiết kế, khung 12, layer 0, có nét dẫn, đoạn mẫu 3 ảnh, 12 fps.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-18, tiêu chí 1: bước mở lại, không "Export" | Unit test | `EditorLessonTest.open_atTheStepOfTheAttempt_noExport`: gói có sẵn, kho ở bước 2, `kind.step` là 0, cờ Export bật: `lesson.step == 2`, đúng khung và layer, `exportEnabled` là `false`; đối chứng dự án thường có `exportEnabled` và `lesson == null` |
| KB-18, tiêu chí 1: thanh tiêu đề | Compose UI test | `EditorLessonScreenTest.topBar_nameStepClose`: "Lesson 1 · Bouncing ball", "Step 3 of 6", nút "Close lesson" gọi `onBack`, không có nút "Export"; đối chứng dự án thường có dòng lưu và mô tả "Back" |
| KB-18, tiêu chí 2: thẻ | Compose UI test | `EditorLessonScreenTest.card_showsStep_buttonsReport`: đủ năm phần, mỗi nút gọi hàm của nó một lần; `card_atTheDesignsPlace`: rộng 387 dp ở khung 411 dp, cách mép 12 dp, cách dòng thời gian 8 dp |
| KB-18, tiêu chí 2: nét dẫn | Compose UI test | `EditorLessonScreenTest.guide_overTheStepsFrame_only`: ảnh dẫn một màu đỏ, đọc điểm ảnh giữa canvas: đỏ ở khung của bước, màu nền ở khung khác và khi phát thử |
| Gói tới muộn | Unit test | `EditorLessonTest.packLate_untouched_jumps`: giữ `loadLesson`, thả khi chưa làm gì: nhảy tới khung và layer của bước; `packLate_afterStrokeOrFrameOrLayer_stays`: ba ca, thả sau một nét, sau khi chọn khung, sau khi chọn layer: khung và nét giữ nguyên, thẻ hiện |
| Nét dẫn không vào bản vẽ | Unit test | `EditorLessonTest.guide_neverSaved`: sang bước có nét dẫn, lưu: `saveCells` không được gọi; đối chứng một nét vẽ thì được gọi |
| KB-18, tiêu chí 3: sang bước | Unit test | `EditorLessonTest.next_opensFrameAndLayer`: bước, khung, layer, nét dẫn mới; cùng khung thì `loadFrame` không được gọi lại |
| Bước vào kho ngay (spec lessons KB-4) | Unit test | `EditorLessonTest.next_writesStepAtOnce`: bấm, không tua thời gian: kho đã có bước mới, `saveLessonStep` chưa được gọi; tua 25 giây thì được gọi với cùng bước |
| Layer của bước bị ẩn, đổi chỗ, hay thiếu khung | Unit test | `EditorLessonTest.next_hiddenLayer_shown`, `next_missingFrameOrLayer_clamped` |
| Chạm hai lần liền | Unit test | `EditorLessonTest.next_twiceAtOnce_oneStep`: không có hoàn tác, hai lần chạm cách nhau 100 ms ở bước 5 của 6: ở bước 6, không có `LessonDone`; lần thứ ba sau 500 ms thì có; `next_twiceWhileUndoRuns_oneStep`: giữ `patchGate` của một lần hoàn tác, chạm hai lần, thả: chỉ tăng một bước. Phiên chạy tay một lần đối chứng: bỏ từng điều kiện chặn thì test của nó đỏ |
| KB-18, tiêu chí 3: bước cuối | Unit test | `EditorLessonTest.lastStep_savesThenDone`: `LessonDone` chỉ có sau khi lượt lưu xong (giữ `saveCells`); lưu lỗi thì không có `LessonDone`, có `SaveFailed`; `lastStep_thenBack_oneEffect` và chiều ngược lại: chỉ thao tác đầu có kết quả |
| KB-18, tiêu chí 3: vỏ app | Compose UI test (Robolectric) | `EditorRouteTest.lesson_finish_callsOnLessonDone`; `AppNavHostTest.lessonDone_leavesTheEditor` |
| KB-18, tiêu chí 4: đoạn mẫu | Unit test | `EditorLessonTest.demo_playsOnce_backToTheFrame`: thời gian ảo, ba ảnh đúng thứ tự, rồi `demo == null`, khung và nét vẽ không đổi; `demo_slowImages_keepTheBeat`: `demoImage` mất 40 ms, ảnh vẫn đổi mỗi 83 ms; `demo_again_stops` |
| Đoạn mẫu dừng ở mọi đường | Unit test | `EditorLessonTest.demo_stopsOn`: mỗi ca một đường: "Next step", phát thử, chọn khung, chọn công cụ, chạm lại công cụ, mở bảng, hoàn tác, làm lại, thêm, nhân bản, dán, xóa khung, nhấn giữ khung, xem lại hướng dẫn, `onBackground`, `onBackClick`; `demoOfTheStepLeft_neverShows`: giữ `demoImage`, sang bước, thả |
| Không vẽ khi đang phát mẫu | Compose UI test | `EditorLessonScreenTest.demo_showsImage_fingerDrawsNothing`; đối chứng không có mẫu thì `onStroke` được gọi |
| KB-18, tiêu chí 5: mọi công cụ dùng được | Compose UI test | `EditorLessonScreenTest.everyTool_reachable_offTheCard`: ở 411 × 891, 360 × 640 và 673 × 841, cuộn tới từng công cụ, nút "thêm" và bốn ô cột phải: nằm trọn phía trên thẻ, chạm thì gọi đúng hàm; thêm ca có chip thước, chip đối xứng và thanh vùng chọn. `snackbar_offTheCard`: có thông báo thì hai nút của thẻ không bị che |
| Thẻ trên màn thấp, chữ lớn | Compose UI test | `EditorLessonScreenTest.small_largeFont_buttonsShow`: 360 × 640, cỡ chữ 1,5: hai nút hiện trọn, lời cuộn được |
| KB-18, tiêu chí 6: đóng giữa chừng | Unit test | `EditorLessonTest.back_savesStepBeforeLeave`: giữ `setLessonStep`, sang bước rồi `onBackClick`: chưa có `Leave` tới khi thả |
| Back khi đang phát mẫu | Compose UI test | `EditorRouteTest.lesson_back_stopsDemoFirst`: lần đầu dừng mẫu, lần sau rời màn |
| Bước còn nguyên khi app bị dừng | Unit test | `EditorLessonTest.appStopped_comesBackAtTheStep`: ViewModel mới cùng `SavedStateHandle` và kho: đúng bước, giữ khung người dùng đã chọn |
| Ghi bước lỗi | Unit test | `EditorLessonTest.stepNotWritten_triedAgain`: `setLessonStep` ném `IOException` lần đầu: bước trên màn vẫn mới, trạng thái lưu không phải `SAVED`, lượt lưu sau ghi được; lỗi tiếp ở Back thì có `SaveFailed` và ở lại màn; `stepNotWritten_attemptGone_notTriedAgain`: `setLessonStep` trả `false` thì không ghi lại |
| Gói không tải được | Unit test, Compose UI test | `EditorLessonTest.packUnavailable_retry`: `failed`, vẽ vẫn được lưu, `onLessonRetry` tải được thì hiện bước; `EditorLessonScreenTest.failedCard_retry` |
| Không có lượt đang làm | Unit test | `EditorLessonTest.noAttempt_opensWithoutCard`: `lesson == null`, vẽ được, không "Export"; `attemptReadLate_cardShows`: luồng phát `null` rồi phát lượt đúng thì thẻ hiện |
| Nguồn chỉ dẫn | Unit test (Robolectric) | `DefaultLessonGuidesTest.attempt_onlyOfThisProject`, `loadLesson_unavailable_null`, `images_decoded_brokenIsNull`, `setStep_passesOn` |
| `project.json` | Unit test | `DefaultEditorRepositoryTest.saveLessonStep_onlyTheStep` (ghi rồi đọc lại, phần khác giữ nguyên), `saveLessonStep_regularProject_writesNothing` |
| Đúng thiết kế | Screenshot test cùng tên với từng ảnh thiết kế, `scripts/design-compare.sh editor` | `EditorScreen_lesson-step_light.png`, `EditorScreen_lesson-step_dark.png`. Ảnh thiết kế của ticket khác (T-018, T-019, T-022, T-023, T-024, T-025, T-026, T-027, T-028, T-029, T-030, T-031, T-032, T-033, T-034, T-035, T-036, T-037, T-038, T-041, T-060, T-062): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_light`, `EditorScreen_tour_dark` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `EditorScreen_lesson-step_small.png` |
| So ảnh với thiết kế | Kiểm tra thủ công (người: xem ảnh chuẩn) | Xem hai ảnh `_compare.png` |
| Làm một bài từ đầu tới cuối | Kiểm tra thủ công (máy thật: khác, chưa có lối mở bài học tới khi T-052 merge) | Sau T-052: mở bài, vẽ theo nét đỏ, "Show me", "Next step", đóng rồi mở lại đúng bước |

Ghi ảnh chuẩn: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --tests '*EditorScreenScreenshotTest.lesson*' --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có ba ảnh của mục 3.2.

**Ngoại lệ viết test trước:** chuỗi hiển thị, hai icon.

### 4.1. Chạy thử

Không bắt buộc (E dưới 2) và chưa chạy: chưa có dòng code nào của plan được biên dịch. Số đo ở mục 4 lấy từ thiết kế; phần chừa chỗ cho thanh công cụ trên màn 360 × 640 là tính từ code; tốc độ giải mã đoạn mẫu trên máy yếu chưa đo. Plan T-037, T-038 đã chạy thử đủ trước khi duyệt; người duyệt có thể yêu cầu làm vậy với plan này (câu hỏi 7).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Đã xét điểm 4 (không thêm sự kiện), 7 (chỉ dùng `:core:lessons`, không sửa), 9 (không thêm khóa).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | `:feature:editor` và vỏ app; đổi `EditorRepository`, `EditorCallbacks`, `EditorUiState.Ready` |
| B. Độ rõ của yêu cầu | 2 | Spec và thiết kế đã chốt, nhưng câu hỏi 1, 5, 6 còn mở và ảnh hưởng tới cách làm. Trả lời xong ba câu đó thì có thể chấm lại 1 |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM; chạy thật phải chờ T-052 |
| D. Ảnh hưởng chéo | 2 | T-040, T-041 sửa cùng các file; T-052, T-053 dựa vào `onLessonDone` và tên dự án |
| E. Độ mới của kỹ thuật | 1 | Nét dẫn vẽ như lớp vẽ theo của T-036, đoạn mẫu vẽ như khung phát thử của T-035 |
| **Tổng** | 9 | **Mức: Cao** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `AppNavHost.kt` của `:app`, cũng bị T-052, T-053 sửa.
- T-052 phải: đặt tên dự án "Lesson <số> · <tên bài>", dựng khung và layer đúng thứ tự của gói, gọi `LessonProgressStore.start` với mã dự án trước khi mở màn vẽ.
- KB-18 chưa xong hẳn sau ticket này: màn Hoàn thành ở T-053, quảng cáo xen giữa ở T-041.
- T-053 phải: nối `onLessonDone` tới màn Hoàn thành, gọi `complete` và ghi `lesson_complete`.
- T-040 (dải quảng cáo) làm vùng vẽ thấp đi khoảng 72 dp: thanh công cụ của bài học cuộn sớm hơn.
- Đề xuất thứ tự chạy: trước T-052.

## 7. Điều kiện dừng riêng

- Ảnh chuẩn nào ngoài ba ảnh `lesson-step` đổi: dừng.

## 8. Câu hỏi cho người duyệt

1. **Dòng "Lesson 1 · Bouncing ball" lấy từ đâu?** Plan T-048 (mục 6) dự tính màn vẽ đọc danh sách bài để lấy số và tên.
   - Đề xuất của AI: T-052 đặt nó làm tên dự án bài học, màn vẽ chỉ hiện tên dự án. Màn vẽ không phải tải danh sách, và số bài không đổi giữa chừng khi thư viện có bản mới. Đổi lại: số bài và chữ "Lesson" giữ theo lúc bắt đầu bài, đổi ngôn ngữ máy không đổi theo; tên dự án tối đa 40 ký tự (`ProjectNames`), nên tên bài dài hơn khoảng 28 ký tự bị cắt. Chọn cách này là đổi dự tính của plan T-048.
2. **Bấm nút ở bước cuối khi T-053 chưa có thì đi đâu?**
   - Đề xuất của AI: lưu xong rồi về màn trước (màn Bài học), bài vẫn ở trạng thái đang làm. Người dùng chưa gặp vì lối mở bài là T-052, và cờ bài học đang tắt.
3. **Thẻ che đáy thanh công cụ trong thiết kế** (nút "thêm" khuất sau thẻ), trong khi spec nói mọi công cụ dùng được.
   - Đề xuất của AI: theo spec. Thanh công cụ và cột phải nằm trọn phía trên thẻ, nên cao hơn trong thiết kế một chút; canvas vẫn chạy xuống dưới thẻ như thiết kế.
4. **Bước không có đoạn mẫu hay ở bước cuối thì nút hiện thế nào?** Spec và thiết kế không nói.
   - Đề xuất của AI: không có đoạn mẫu thì ẩn "Show me"; đang phát mẫu thì nút thành "Stop"; bước cuối thì "Next step" thành "Finish".
5. **Người dùng thêm, xóa khung, hay đổi thứ tự, ẩn layer trước khi tới một bước**, mà gói bài chỉ ghi số thứ tự.
   - Đề xuất của AI: bước vẫn theo số thứ tự, kẹp vào khung hay layer cuối khi thiếu; layer của bước đang ẩn thì bật lên, vì vẽ vào layer ẩn không ra gì. Nét dẫn có thể hiện ở khung khác khung dự định. Giữ đúng khung theo mã cần thêm dữ liệu vào dự án, nên để sau khi có người gặp.
6. **Gói bài tải xong muộn, khi người dùng đã vẽ hay đã chọn khung khác, thì có nhảy tới khung của bước không?** Thường không gặp, vì T-052 tải gói trước khi mở màn vẽ.
   - Đề xuất của AI: không, để không bỏ mất nét đang vẽ; thẻ và nét dẫn hiện, người dùng tự chọn khung.
7. **Có cần chạy thử cả plan trước khi duyệt không?**
   - Đề xuất của AI: có, trong một phiên có người theo dõi. Hai plan gần nhất làm vậy đều qua CI ngay vòng đầu; plan này chạm nhiều file nhất trong ba plan. Cần thử nhất: gói tới muộn, bố cục 360 × 640, nhịp đoạn mẫu.

**Rà soát độc lập (2026-12-24, agent mới, chỉ đọc):** 2 chặn, 9 nên sửa, 9 ghi chú. Đã sửa trong plan cả 2 điểm chặn (khung và layer của bước chưa biết khi gói chưa tới; bước phải vào kho ngay khi bấm "Next step") và cả 9 điểm nên sửa (chạm đúp, các lối dừng đoạn mẫu, nhịp và bộ nhớ của đoạn mẫu, đọc kho lỗi, chỗ gọi `EditorRoute`, hệ quả của câu hỏi 1, layer ẩn, cờ dùng chung với Back và "Export", thông báo ngắn đè thẻ). Điểm rủi ro nâng từ 8 lên 9 theo rà soát. **Phần sửa chưa được rà soát lại.** Còn lại: ảnh so sánh sẽ lệch dọc tới khi có dải quảng cáo (T-040).

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <...>

## 10. Nhật ký thực hiện
