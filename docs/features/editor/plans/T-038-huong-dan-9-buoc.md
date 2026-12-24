---
ticket: T-038
title: Hướng dẫn 9 bước trên màn vẽ
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 8                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 15.5M        # trung vị cỡ M của scripts/token-usage.py estimate (32 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at: 2026-12-25
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-038: HƯỚNG DẪN 9 BƯỚC TRÊN MÀN VẼ

## 1. Tóm tắt

Lần đầu mở một dự án thường, màn vẽ tối đi dưới thanh tiêu đề, một chỗ được khoanh sáng và một thẻ chỉ dẫn đi qua 9 bước, có "Skip tour" và "Next". Xong hay bỏ qua thì không tự hiện lại; dòng "Replay tour" của menu "thêm" mở lại từ bước 1. Chỉ sửa `:feature:editor` và bốn kịch bản emulator. Chữ của bước 2 tới 9 chưa có trong spec hay thiết kế, cần người duyệt (câu hỏi 1). Code đủ đã chạy thử trên JVM (mục 4.1).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-17, tiêu chí 1 | Lần đầu vào một dự án thường thì hướng dẫn 9 bước hiện: thẻ có "1 / 9", tiêu đề, lời chỉ dẫn, "Skip tour", "Next"; lớp tối phủ phần màn vẽ dưới dải quảng cáo, không phủ thanh tiêu đề và dải quảng cáo | "Lần đầu" tính theo máy, không theo dự án. Bài học không tự hiện. Dải quảng cáo chưa có (T-040), nên bây giờ lớp tối bắt đầu ngay dưới thanh tiêu đề |
| KB-17, tiêu chí 2 | Bấm "Skip tour" ở bất kỳ bước nào thì đóng ngay và không tự hiện lại | Nút back của máy làm như "Skip tour" (câu hỏi 2) |
| KB-17, tiêu chí 3 | Qua hết 9 bước thì đóng và không tự hiện lại | Nút của bước 9 là "Done" |
| KB-17, tiêu chí 4 | Chọn mục xem lại trong menu "thêm" thì hiện lại từ bước 1 | Dòng "Replay tour" có sẵn, đang báo "Coming soon" |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_tour_light.png`, `EditorScreen_tour_dark.png` (số liệu ở `design/context/` cùng tên). Thiết kế chỉ vẽ bước 1.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0031 (test có sẵn).

## 3. Giải pháp

### 3.1. Cách làm

**Cách lấy code từ nhánh thử.** Code, test và kịch bản đủ của plan nằm ở nhánh `trial/T-038-huong-dan-9-buoc` trên GitHub, tách từ `origin/main` ở `5fb2243`, bốn commit: test và khung rỗng (`0813bbe`), code và kịch bản (`15af8e0`), ảnh (`f1ff9a4`), phần sửa theo rà soát lần hai (`39297e2`). Mục mô tả bên dưới là nghĩa của code đó; lệch nhau thì dừng và báo.

1. `git fetch origin +refs/heads/trial/T-038-huong-dan-9-buoc:refs/remotes/origin/trial/T-038-huong-dan-9-buoc`, rồi `git rev-parse origin/trial/T-038-huong-dan-9-buoc` phải là `39297e2e6a278d184c6d89cb9cab302159f3a686`. Khác thì dừng và báo, không chép. Không đọc `FETCH_HEAD`.
2. **Commit test:** với mỗi tệp của `git diff --name-only 5fb2243 origin/trial/T-038-huong-dan-9-buoc -- feature/editor/src/test/kotlin`, áp `git diff 5fb2243 origin/trial/T-038-huong-dan-9-buoc -- <tệp> | git apply --3way`; main và chuỗi thì với mỗi tệp của `git diff --name-only 5fb2243 0813bbe -- feature/editor/src/main`, áp `git diff 5fb2243 0813bbe -- <tệp> | git apply --3way`. Chạy test, thấy đỏ như mục 4.1, rồi commit.
3. **Commit code:** với mỗi tệp của `git diff --name-only 0813bbe origin/trial/T-038-huong-dan-9-buoc -- feature/editor/src/main app/src/deviceScenarios`: `git diff 0813bbe origin/trial/T-038-huong-dan-9-buoc -- <tệp> | git apply --3way`. Xung đột thì giữ phần đã có trên nhánh chính và phần của nhánh thử, không giữ thân rỗng của khung.
4. Không chép ảnh chuẩn, ảnh `_compare.png` và `summary.md`: phiên tự ghi theo mục 4.

**Chín bước** (`TourStep`, `TourTarget` trong `EditorTour.kt`), theo thứ tự làm một hoạt hình:

| Bước | Chỗ khoanh | Tiêu đề, lời (tiếng Anh) | Tiếng Việt |
| --- | --- | --- | --- |
| 1 | Thanh công cụ | Draw on the canvas. Pick a brush on the left, then draw with one finger. Two fingers move and zoom. (theo thiết kế) | Vẽ trên tranh. Chọn cọ ở bên trái rồi vẽ bằng một ngón. Hai ngón để di chuyển và thu phóng. |
| 2 | Cột bên phải | Color and size. Change the color, size and opacity of your brush here. | Màu và cỡ. Đổi màu, cỡ và độ đậm của cọ ở đây. |
| 3 | Ô layer | Work in layers. Keep parts of a drawing apart, such as lines and color. | Vẽ theo lớp. Tách riêng từng phần của bức vẽ, ví dụ nét và màu. |
| 4 | Hàng khung và nút "+" | Add frames. Tap + for a new frame, then draw a small change. Touch and hold a frame to select several. | Thêm khung. Chạm + để thêm khung mới rồi vẽ khác đi một chút. Nhấn giữ một khung để chọn nhiều khung. |
| 5 | Chip onion skin | See other frames. Turn on onion skin here to see the frames before and after while you draw. | Xem khung trước và sau. Bật onion skin ở đây để thấy mờ khung trước và khung sau khi vẽ. |
| 6 | Nút phát | Play it. Watch your animation. Tap again to stop. | Phát thử. Xem hoạt hình của bạn. Chạm lần nữa để dừng. |
| 7 | Chip tốc độ | Set the speed. A higher number plays your frames faster. | Chỉnh tốc độ. Số càng lớn, các khung phát càng nhanh. |
| 8 | Nút "thêm" | More tools. The eyedropper, ruler, symmetry, sounds and photo import are here. | Thêm công cụ. Hút màu, thước, đối xứng, âm thanh và nhập ảnh nằm ở đây. |
| 9 | Nút "Export" | Export your animation. Turn your frames into a file to save or share. | Xuất hoạt hình. Biến các khung thành một tệp để lưu hoặc chia sẻ. |

Nút: "Skip tour", "Next", "Done" (tiếng Việt "Bỏ qua", "Tiếp", "Xong"). Số bước dùng lại chuỗi `editor_frame_counter`. Mỗi bước hai chuỗi `editor_tour_<tên>_title` và `_body`, tên là `draw`, `color`, `layers`, `frames`, `onion`, `play`, `speed`, `more`, `export`; cộng `editor_tour_skip`, `editor_tour_next`, `editor_tour_done`: 21 chuỗi, cùng tên ở `values` và `values-vi`.

**Trạng thái:** `EditorUiState.Ready.tour: TourStep?`, null khi không hiện.

**ViewModel:**

- `open()` gọi `tourAtOpen(project)`: bước đang dở trong `SavedStateHandle` (khóa `tour`) nếu có; không thì bước 1 khi dự án là dự án thường (`project.isUserProject`) và máy chưa xem. Có hướng dẫn thì không bảng nào mở lại dưới nó.
- `onTourNext()` sang bước sau, sau bước 9 thì kết thúc. `onTourSkip()` kết thúc ngay.
- Kết thúc: đóng, rồi ghi dấu "đã xem" trong `workScope`, để rời màn ngay sau đó vẫn ghi xong. Ghi lỗi (`IOException`) thì chỉ ghi log: lần mở này không hiện lại, kể cả khi hệ thống dừng app rồi mở lại (khóa `tourEnded` trong `SavedStateHandle`), lần mở sau hiện thêm một lần. Rời màn hay tắt app giữa chừng mà chưa bấm gì thì chưa tính là đã xem.
- `onReplayTour()` thay `onMoreComingSoon()`: dừng phát, kết thúc vùng chọn và phần chọn khung, đóng menu, hiện bước 1.
- Log: "Tour: replay", "Tour: finished", "Tour: skipped at <n>"; không thêm sự kiện phân tích (spec mục 6 không có).

**Kho:** khóa `editor_tour_seen` (boolean) của DataStore dùng chung, khai báo và đọc riêng trong module editor như `editor_brush_pressure_*` (ticket ghi "DataStore riêng của module editor": hiểu là khóa riêng, không tạo tệp DataStore thứ hai). `tourSeen()` trả `true` khi không đọc được, để người đã xem không bị chặn lại vì một lỗi đọc; `markTourSeen()` ném `IOException`.

**Chỗ khoanh:** `Modifier.tourTarget(...)` đặt ở chín chỗ của bảng trên. Không có hướng dẫn, hay không phải chỗ của bước hiện tại, thì nó trả lại nguyên `Modifier`, nên màn vẽ thường không tốn thêm gì. Đúng chỗ thì nó cuộn chỗ đó vào vùng thấy được (thanh công cụ cuộn trên màn thấp) và báo vị trí qua `LocalTourFocus`.

**Lớp phủ** (`EditorTour`), nằm trong `Box` ngay dưới thanh tiêu đề của `EditorScreen`:

- Lớp tối `scrim` 55%, khoét đúng chỗ khoanh; viền `primary` 2 dp, mép ngoài cách 4 dp. Bước 9 nằm ở thanh tiêu đề: thanh không bị tối, chỉ có viền quanh "Export".
- Nhận mọi chạm trong vùng của nó, kể cả trong chỗ khoanh, nên không vẽ hay bấm nhầm. Trình đọc màn hình và bàn phím không đi qua lớp này, nên `EditorScreen` còn thay mọi hành động của màn vẽ và dòng thời gian bằng hàm rỗng khi hướng dẫn hiện. Thanh tiêu đề vẫn dùng được.
- `coachMarkPlace` (hàm thuần) đặt thẻ: bên phải chỗ khoanh, không đủ bề ngang thì bên trái; không đủ chiều cao thì phía trên; cả hai đều không vừa (máy nằm ngang) thì ở bên cạnh và dời lên, vẫn không che chỗ khoanh; chỗ khoanh ở thanh tiêu đề thì ngay dưới thanh; không có chỗ khoanh (cờ Export tắt) thì giữa vùng. Luôn cách mép 8 dp.
- Thẻ rộng 260 dp, `inverseSurface`, bo 14 dp. Màn quá thấp hay chữ lớn thì phần chữ cuộn, hai nút luôn hiện.
- Trình đọc màn hình: thẻ được đọc trước phần nó che, phần chữ là vùng thông báo, tiêu đề là heading.

**Nút back của máy:** một `BackHandler` đăng ký sau các cái khác, gọi `onTourSkip()`.

**Việc của task sau:** T-040 đặt dải quảng cáo giữa thanh tiêu đề và `Box` này thì lớp tối tự nằm dưới dải. T-039 (bài học) có thể dùng lại thẻ `CoachMark`; hiện nó `private` trong `EditorTour.kt`.

**Sang bước không nháy:** chỗ khoanh chỉ biết vị trí sau khi được dựng, trễ một khung hình. Trong lúc đó bước trước vẫn hiện nguyên (bước đầu tiên thì chỉ có lớp tối), rồi thẻ và viền sang thẳng chỗ mới. Sau hai khung hình mà không có chỗ khoanh nào báo vị trí (cờ Export tắt), hay sau thêm 500 ms mà chỗ đó vẫn chưa cuộn vào màn, thì thẻ hiện ở giữa: hướng dẫn không bao giờ kẹt không có nút.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTour.kt` | Bước, chỗ khoanh, lớp phủ, thẻ, `coachMarkPlace` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối ViewModel, back, lớp phủ, chỗ khoanh "Export", thẻ test |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorWorkspace.kt` | Bốn chỗ khoanh |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimeline.kt` | Bốn chỗ khoanh |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | `onReplayTour`, `onTourNext`, `onTourSkip` của `EditorSheetActions` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `tour` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Các hàm ở mục 3.1 |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `tourSeen`, `markTourSeen` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Khóa `editor_tour_seen` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 21 chuỗi mới |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | 21 chuỗi mới |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorTourTest.kt` | Test ViewModel |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorTourScreenTest.kt` | Test lớp phủ, thẻ, chạm, vị trí |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `tourSeen` của `FakeEditorRepository`, mặc định đã xem |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Hai test mới |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Một test mới, mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorGuidesTest.kt` | Mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorMoreMenuTest.kt` | Mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Ba screenshot test |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tour_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tour_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_tour_small.png` | Ảnh chuẩn mới, khung thấp, bước 8 |
| Sửa | `app/src/deviceScenarios/T-011-tao-du-an.txt` | Hướng dẫn hiện ở lần mở đầu, bỏ qua, mở lại dự án không hiện |
| Sửa | `app/src/deviceScenarios/T-022-bang-co.txt` | Bỏ qua hướng dẫn trước khi chạm màn vẽ |
| Sửa | `app/src/deviceScenarios/T-024-to-mau.txt` | Như trên |
| Sửa | `app/src/deviceScenarios/T-025-hinh-va-chu.txt` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_tour_light_compare.png` | Do `scripts/design-compare.sh editor` sinh |
| Tạo | `docs/features/editor/design/review/EditorScreen_tour_dark_compare.png` | Do `scripts/design-compare.sh editor` sinh |
| Sửa | `docs/features/editor/design/review/summary.md` | Hai dòng `tour` do script ghi |

Bốn kịch bản emulator phải sửa cùng lúc: chúng mở màn vẽ trên app vừa cài lại, nên không bỏ qua hướng dẫn thì mọi bước chạm sau đó đều đỏ ở `device-session`.

Nơi khác nhắc tới `docs/features/editor/design/review/summary.md` (`.github/workflows/device-session.yml`, `scripts/design-compare/DesignCompare.java`, `scripts/device-session.sh`, `scripts/tests/run.sh`) không bị ảnh hưởng: chúng dùng tên chung `summary.md`, không đọc hai dòng `tour`.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: không thêm; nằm trong cờ `EDITOR` đã có.
- Quảng cáo: Không chạm. Dải `editor_top_native` là việc của T-040.
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- Dữ liệu trên máy: thêm khóa mới `editor_tour_seen`, đã có trong bảng dữ liệu ở mục 6 của spec; không chuyển đổi dữ liệu cũ (điểm chặn 9 không chạm). Người đã dùng bản staging trước đó sẽ thấy hướng dẫn một lần.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm.

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Dòng "Replay tour" đóng menu và báo "Coming soon" | `onReplayTour()` đóng menu, hiện bước 1 | `EditorGuidesTest.moreComingSoon_closesMenu_emitsEffect` | Đổi tên thành `replayTour_closesMenu_showsFirstStep`. Câu mới: trước đó `tour` là null (đối chứng); sau `onReplayTour()` thì `sheet` null, `tour == TourStep.DRAW`, `effects` rỗng |
| Như trên, ở màn hình | Dòng gọi `onReplayTour` | `EditorMoreMenuTest.moreMenu_unbuiltRows_callComingSoon`, `moreMenu_soundRow_callsSoundOpen` và test cuộn menu ở khung thấp | Biến đếm `comingSoon` thành `replays`, nối vào `onReplayTour`; test đầu đổi tên thành `moreMenu_replaySoundImport_callTheirs`; mọi con số giữ nguyên |
| Như trên, qua cả màn hình | Như trên; "Coming soon" chỉ còn ở lần thêm layer thứ 11 | `EditorRouteTest.comingSoon_showsMessage` | Giữ tên và câu "Coming soon"; đổi cách gây ra: dự án 10 layer đã mở khóa, chạm "Add layer" |
| Lần đầu mở dự án thì vẽ được ngay | Hướng dẫn che màn vẽ tới khi xong hay bỏ qua | Mọi test dựng `EditorViewModel` | Giữ: `FakeEditorRepository.tourSeen` mặc định `true` |
| `ExportButton`, `OptionCell`, `Chip` không nhận `modifier` | Nhận thêm, mặc định rỗng | `EditorScreenTest`, ảnh chuẩn của mọi trạng thái | Giữ, không ảnh nào đổi (kể cả `EditorScreenScreenshotTest.guides_small`) |

Sau plan này `EditorEffect.ComingSoon` chỉ còn một chỗ dùng (thêm layer quá 10).

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-17, tiêu chí 1: tự hiện lần đầu, 9 bước | Unit test | `EditorTourTest.firstOpen_nineSteps_thenClosed_neverAgain`: đủ chín bước đúng thứ tự, chỉ ghi dấu ở cuối; `seen_orLesson_noTour`: đối chứng dự án thường có hiện, bài học và máy đã xem thì không |
| KB-17, tiêu chí 1: thẻ | Compose UI test | `EditorTourScreenTest.firstStep_countTitleText_nextAndSkipReport`; `firstStep_cardAtTheDesignsPlace`: 260 × 194 dp, cách thanh công cụ 12 dp, thấp hơn mép trên 10 dp |
| KB-17, tiêu chí 1: lớp tối | Compose UI test | `EditorTourScreenTest.scrim_notOnTheTopBar_norOnTheTarget`: điểm ảnh của thanh tiêu đề và chỗ khoanh không đổi, dòng thời gian còn 45% độ sáng |
| Mọi bước hiện trọn, không che chỗ khoanh | Compose UI test | `EditorTourScreenTest.everyStep_cardInside_offTheTarget`, `everyStep_small` (360 × 640), `everyStep_unfolded`, `everyStep_landscape` (640 × 360), `everyStep_landscapeLarge` (891 × 411), `exportHidden_lastStepInTheMiddle`, `place_beside_over_under_middle`. `landscape_largeFont_buttonsShow` (cỡ chữ 1,5) chỉ kiểm hai nút hiện trọn |
| Mỗi bước khoanh đúng chỗ của nó | Compose UI test | `EditorTourScreenTest.everyStep_ringsItsOwnPart_andLeavesItLight`: chín bước, đọc điểm ảnh của viền 3 dp phía trên chỗ khoanh và của phần trong chỗ khoanh, đối chứng với ảnh không có hướng dẫn |
| Thẻ sang thẳng chỗ mới | Compose UI test | `EditorTourScreenTest.nextStep_cardGoesStraightToItsPlace`: dừng đồng hồ, xem sáu khung hình sau mỗi lần sang bước |
| Không vẽ hay bấm nhầm khi hướng dẫn hiện | Compose UI test | `EditorTourScreenTest.touches_underTheTour_doNothing_topBarWorks`: đối chứng không có hướng dẫn thì bốn chỗ đều nhận chạm; `actionsWithoutATouch_underTheTour_doNothing`: chín chỗ, gọi hành động thẳng như trình đọc màn hình |
| KB-17, tiêu chí 2: bỏ qua ở mọi bước | Unit test | `EditorTourTest.skip_atAnyStep_closesAtOnce_neverAgain` |
| KB-17, tiêu chí 2: nút back của máy | Compose UI test | `EditorRouteTest.tour_firstOpen_recreate_back_thenReplay`: giữ bước qua xoay máy, back đóng hướng dẫn mà không rời màn, "Replay tour" về bước 1 |
| KB-17, tiêu chí 3: qua hết thì không hiện lại | Unit test | `EditorTourTest.firstOpen_nineSteps_thenClosed_neverAgain`; `DefaultEditorRepositoryTest.tourSeen_readsBackInNewRepository`, `tourSeen_readError_countsAsSeen` |
| KB-17, tiêu chí 4: xem lại | Unit test | `EditorTourTest.replay_closesMenu_fromStepOne_noMessage`, `replay_whileFramesSelected_endsTheSelection`; các test ở mục 3.5 |
| Hệ thống dừng app giữa chừng; ghi dấu lỗi | Unit test | `EditorTourTest.appStopped_comesBackAtItsStep_notAfterTheEnd`, `markFails_closedForThisOpening_kindLogged`, `appStopped_noSheetComesBackUnderTheTour` (đối chứng: không có hướng dẫn thì bảng mở lại), `screenLeftWhileMarking_stillMarked` (rời màn khi dấu còn đang ghi) |
| Đúng thiết kế | Screenshot test cùng tên với từng ảnh thiết kế, `scripts/design-compare.sh editor` | `EditorScreen_tour_light.png`, `EditorScreen_tour_dark.png`. Ảnh thiết kế của ticket khác (T-018, T-019, T-022, T-023, T-024, T-025, T-026, T-027, T-028, T-029, T-030, T-031, T-032, T-033, T-034, T-035, T-036, T-037, T-039, T-041, T-060, T-062): `EditorScreen_drawing_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_brush-locked_dark`, `EditorScreen_reference_light`, `EditorScreen_reference_dark`, `EditorScreen_color-picker_light`, `EditorScreen_color-picker_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_frame-rate_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layers_light`, `EditorScreen_layers_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_more-menu_light`, `EditorScreen_more-menu_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_playing_light`, `EditorScreen_playing_dark`, `EditorScreen_ruler_light`, `EditorScreen_ruler_dark`, `EditorScreen_sound_light`, `EditorScreen_sound_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_symmetry_light`, `EditorScreen_symmetry_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tool-text_dark`, `EditorScreen_camera_light`, `EditorScreen_camera_dark` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `EditorScreen_tour_small.png`: bước 8, nút "thêm" phải cuộn mới thấy |
| Hiện ở lần cài mới, không hiện lại | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-011-tao-du-an.txt`) | Cài lại, tạo dự án: "1 / 9" hiện, "Skip tour" đóng; rời màn, mở lại dự án thì không hiện |
| Lời chỉ dẫn dễ hiểu | Kiểm tra thủ công (người: đọc và thử) | Cài mới bản staging, đi qua 9 bước bằng tiếng Anh rồi tiếng Việt; "Replay tour" từ menu |
| Trình đọc màn hình | Kiểm tra thủ công (máy thật: TalkBack) | Bật TalkBack: bước mới được đọc lên, bấm được "Next" và "Skip tour"; vuốt qua các nút phía sau và bấm đúp thì không có gì xảy ra |
| So ảnh với thiết kế | Kiểm tra thủ công (người: xem ảnh chuẩn) | Xem hai ảnh `_compare.png` |

Ghi ảnh chuẩn: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --tests '*EditorScreenScreenshotTest.tour*' --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có ba ảnh của mục 3.2.

**Ngoại lệ viết test trước:** chuỗi hiển thị; bốn tệp kịch bản emulator (chỉ chạy ở `device-session` cuối phiên).

### 4.1. Chạy thử

- **Đã chạy thử:** 2026-12-24, code, test và kịch bản đủ trên `origin/main` `5fb2243`, trong phiên cloud (Linux), gồm phần sửa theo rà soát. Sửa thêm trên máy dev cùng ngày (rà soát lần hai). Code ở nhánh `trial/T-038-huong-dan-9-buoc`, `39297e2e6a278d184c6d89cb9cab302159f3a686`.
- **Đỏ trên khung rỗng:** lệnh `./gradlew :feature:editor:testDebugUnitTest --tests '*EditorTour*' --tests '*EditorRouteTest' --tests '*EditorGuidesTest' --tests '*EditorMoreMenuTest' --tests '*DefaultEditorRepositoryTest' --max-workers=2`: 159 test, 28 đỏ (chạy lại trên máy dev với test cuối): `EditorTourScreenTest` 15 (cả lớp), `EditorTourTest` 9 (cả lớp), `DefaultEditorRepositoryTest` 2, `EditorRouteTest` 1, `EditorGuidesTest` 1. Qua sẵn: các test của `EditorMoreMenuTest` (khung rỗng đã đổi tên hàm nối) và `EditorRouteTest.comingSoon_showsMessage` (hành vi đó không đổi).
- **Qua với code:** mọi test trên.
- **Đối chứng của hai test mới:** `nextStep_cardGoesStraightToItsPlace` đỏ trên code trước khi sửa (`f1ff9a4`); `everyStep_ringsItsOwnPart_andLeavesItLight` đỏ khi bỏ chỗ khoanh "Export", và đỏ khi đổi chéo chỗ khoanh onion skin với tốc độ.
- **Ảnh chuẩn:** ghi ba ảnh `tour`, đã mở cả ba: thẻ, viền, độ tối khớp thiết kế; ở khung thấp nút "thêm" được cuộn vào và khoanh đúng.
- **`scripts/design-compare.sh editor`:** `EditorScreen_tour_light` lệch 18,7%, `EditorScreen_tour_dark` 16,9%. Lệch chủ yếu vì chưa có dải quảng cáo: canvas, thanh công cụ và thẻ nằm cao hơn, lớp tối bắt đầu sớm hơn.
- **Kịch bản:** `scripts/device-scenario.py check` trả mã 0 cho cả bốn tệp; chưa chạy trên emulator.
- **`scripts/check.sh`:** qua trên bản cuối ("Test JVM: 4689 test, 0 lỗi. Ảnh screenshot: 256", "Cổng chất lượng: QUA"), 13 phút, phiên cloud. Cổng chất lượng của `check.sh` chạy lại trên máy dev, macOS: qua trên bản cuối `39297e2` ("Test JVM: 4691 test, 0 lỗi. Ảnh screenshot: 256").
- **Chưa chứng minh được:** TalkBack trên máy thật; bốn kịch bản trên emulator.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Đã xét điểm 1 (không thêm hay dời quảng cáo), 4 (không thêm sự kiện), 9 (khóa mới, không chuyển đổi dữ liệu cũ).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Nhiều phần của một module; đổi `EditorRepository`, `EditorSheetActions`, `EditorUiState.Ready` |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế của bước 1 đã chốt; nội dung bước 2 tới 9 do AI đề xuất (câu hỏi 1) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test; lời chỉ dẫn và TalkBack cần người |
| D. Ảnh hưởng chéo | 2 | T-039 và T-040 sửa cùng các file; bốn kịch bản emulator đổi theo |
| E. Độ mới của kỹ thuật | 2 | Lớp phủ khoét lỗ và báo vị trí thành phần chưa có trong dự án, nhưng là phép vẽ và API Compose thông dụng; đã chạy thử (mục 4.1) |
| **Tổng** | 8 | **Mức: Trung bình** |

Ticket ghi rủi ro sơ bộ `low`; điểm ở đây là mức Trung bình.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: bốn kịch bản emulator của `:app`. Mọi kịch bản sau này mở màn vẽ sau lệnh `fresh` phải có `tap id=editor_tour_skip`. `T-025-hinh-va-chu.txt` dùng 244 trong 290 giây ở phiên RUN-20261224-01; bốn bước mới thêm khoảng 5 tới 8 giây.
- Task khác trong sprint có thể xung đột: T-039 (chỉ dẫn bài học, dùng cùng kiểu thẻ), T-040 (dải quảng cáo trên lớp tối).
- Đề xuất thứ tự chạy: T-038 trước T-039 và T-040.

## 7. Điều kiện dừng riêng

- Ảnh chuẩn nào ngoài ba ảnh `tour` đổi: dừng.

## 8. Câu hỏi cho người duyệt

1. **Nội dung chín bước** (bảng ở mục 3.1): spec và thiết kế chỉ có chữ của bước 1.
   - Đề xuất của AI: dùng bảng đó. Thứ tự theo cách làm một hoạt hình: vẽ, màu, layer, khung, onion skin, phát, tốc độ, công cụ khác, xuất. Lời ngắn, mỗi bước chỉ một chỗ trên màn. Onion skin mặc định tắt ở dự án mới, nên bước 5 nói "bật".
2. **Nút back của máy khi hướng dẫn đang hiện?** Spec không nói.
   - Đề xuất của AI: như "Skip tour", đóng hướng dẫn và ở lại màn vẽ. Mũi tên quay lại trên thanh tiêu đề thì vẫn rời màn; chưa bấm "Skip tour" thì lần sau hướng dẫn hiện lại. Bấm "Export" ngay ở bước 9 cũng vậy: đóng màn Xuất thì vẫn ở "9 / 9", bấm "Done" mới tính là xong.
3. **Bấm vào chỗ đang khoanh sáng thì sao?**
   - Đề xuất của AI: không làm gì; chỉ hai nút của thẻ và thanh tiêu đề nhận chạm. Cho bấm thật thì bảng hay phát thử sẽ mở giữa chừng.
4. **Bước 9 chỉ vào "Export" trên thanh tiêu đề**, mà spec nói lớp tối không phủ thanh này.
   - Đề xuất của AI: giữ thanh sáng, chỉ vẽ viền quanh nút. Cờ Export tắt thì thẻ hiện ở giữa, không khoanh gì.
5. **Phiên tự chạy lấy code từ đâu?** Đã xong ngày 2026-12-24: code ở nhánh `trial/T-038-huong-dan-9-buoc`, cách chép ở mục 3.1. Không còn gì phải quyết.

**Rà soát độc lập (2026-12-24, trên bản nháp đầu):** 0 chặn, 5 nên sửa, 9 ghi chú; tìm ra bằng đọc code. Đã sửa cả năm trong plan và code thử: thẻ che chỗ khoanh khi máy nằm ngang; lời bước 5 sai vì onion skin mặc định tắt; trình đọc màn hình vẫn bấm được phần bị che; hai lời hứa chưa có test; KDoc sai chỗ. Phần sửa này chưa được rà soát lại. Đã sửa thêm ba ghi chú (dấu "đã kết thúc" giữ qua lần hệ thống dừng app, test bước 4 so hàng khung (viền không gồm nút "+", nút này nằm ngay cạnh), thời gian kịch bản). Còn lại, chấp nhận:

- xem lại hướng dẫn trên màn thấp khi thanh công cụ đang cuộn xuống: bước 1 không cuộn thanh về đầu, nút cọ có thể khuất;
- thông báo lưu lỗi (khi bấm mũi tên hay "Export" lúc hướng dẫn hiện) nằm dưới lớp tối;
- chữ "on the left" sẽ sai ở ngôn ngữ viết từ phải sang trái; app hiện chỉ có tiếng Anh và tiếng Việt.

**Rà soát lần hai (2026-12-24, agent mới, đọc plan và code cuối của phiên cloud):** 0 chặn, 2 nên sửa, 5 ghi chú. Đã sửa cả hai điểm nên sửa: thẻ nháy ra giữa màn một khung hình khi sang bước (test mới đỏ trên code trước khi sửa); không test nào kiểm chỗ khoanh ở bảy trong chín bước. Đã sửa KDoc của `ComingSoon`, dòng `criterion` của `T-011-tao-du-an.txt` và câu về bước 4 ở trên. Lời bước 8 nói "photo import" trong khi menu ghi "Import photo or video": giữ cho ngắn, thuộc câu hỏi 1. Phần sửa đã được rà soát lại: 0 chặn, 0 nên sửa trong code. Hai ghi chú, chấp nhận: trên màn thấp, thẻ và viền của bước 8 có thể trôi theo lúc cuộn, vị trí cuối đúng; nhánh chờ 500 ms chưa có test riêng.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt, với mọi đề xuất ở mục 8 (lời chín bước của bảng ở mục 3.1, câu 2, 3, 4).
- **Người duyệt:** Nhật, 2026-12-25.
- **Ghi chú:** AI ghi theo lời Nhật trong phiên, nguyên văn: "Duyệt.", trả lời câu hỏi của AI: "Anh có duyệt plan T-038 với lời chín bước và ba đề xuất ở tin nhắn trước (nút back đóng hướng dẫn và ở lại màn vẽ; chạm chỗ khoanh sáng không làm gì; bước 9 chỉ vẽ viền quanh "Export"), và đồng ý để em ghi lời duyệt rồi merge PR #153 vào `main` khi CI xanh không? Merge plan này chưa làm phiên tự chạy bắt đầu."

## 10. Nhật ký thực hiện

### RUN-20261225-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #156, commit merge `a3de185`, 2026-12-24 18:34 UTC).
- **Nhánh, PR:** `claude/T-038-huong-dan-9-buoc`, PR #156. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** phiên chính làm bước 3 tới 5 trong worktree riêng, lấy code từ nhánh thử `39297e2` theo mục 3.1: test và khung rỗng `b48a717`, code và kịch bản `896db6c`, ảnh chuẩn và ảnh so sánh `0325a67`. Áp sạch; code, test và kịch bản trùng nhánh thử, ba ảnh chuẩn trùng từng byte.
- **Test viết trước:** test JVM mọi module trên khung rỗng: 4691 test, 28 đỏ, đúng phân bổ ở mục 4.1, không test nào của module khác đỏ.
- **Đột biến:** phiên không chạy lại; kết quả ở mục 4.1 là của lần chạy thử trên cùng code.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 3 ghi chú (một ghi chú về ảnh chưa commit, đã có trong PR). Hai ghi chú còn lại ở báo cáo phiên, mục Cần người kiểm tra.
- **Kết quả CI:**
  - `scripts/check.sh`: "Test JVM: 4691 test, 0 lỗi. Ảnh screenshot: 256", "Cổng chất lượng: QUA".
  - `pr-check` 51642216282 xanh, một vòng.
  - `main-guard`: 51644855255 xanh (guard, ui-test).
- **Lệch so với plan:**
  - Không có tệp ngoài mục 3.2. Tệp test không đổi sau commit test.
  - ADR-0032/L5: `ktlintFormat` đổi định dạng `EditorTour.kt` của khung rỗng ở commit test, không còn trong kết quả cuối.
  - Test cũ viết lại đúng câu ở mục 3.5.
- **Kịch bản emulator:** `device-session` 51644900553: 8/8 đạt, gồm bốn tệp plan sửa. Emulator chỉ đi qua bước 1 và "Skip tour".
- **Cần người xem:** lời chín bước bằng hai ngôn ngữ; TalkBack trên máy thật; ảnh chuẩn và hai ảnh so sánh.
