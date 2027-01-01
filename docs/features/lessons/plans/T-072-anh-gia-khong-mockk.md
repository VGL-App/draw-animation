---
ticket: T-072
title: Ảnh giả trong test không dùng mockk
status: done
version: 1
risk_score: 3
risk_level: low
token_estimate: 6.0M         # trung vị cỡ S của scripts/token-usage.py estimate (16 task)
blocking_points: []
run_order:
reviewer: Nhật
cross_reviewer:
approved_at: 2027-01-01
lane:
---

# PLAN T-072: ẢNH GIẢ TRONG TEST KHÔNG DÙNG MOCKK

## 1. Tóm tắt

Bốn lớp test của `:feature:lessons` và `:feature:projects` dùng mockk chỉ để có một `ImageBitmap`. Mockk đôi khi không gắn được vào JVM trên máy dev, làm test đỏ oan. Plan thay bằng một lớp giả viết tay `FakeImageBitmap` ở mỗi module. Chỉ sửa test, không sửa code của app. Đã chạy thử.

## 2. Hiểu yêu cầu

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-1 (spec bài học) | Ảnh bài nạp và thử lại khi lỗi, như hiện nay | Hành vi của app không đổi. Test đang kiểm nó phải chạy ổn định |
| Ticket | Các test này không còn cần mockk để có một ảnh giả | Không còn `io.mockk` trong test của hai module. Giữ mọi câu khẳng định |

Thiết kế tham chiếu: Không có thiết kế riêng.

ADR liên quan: ADR-0033 (gần nghĩa: test đỏ vì máy chạy thì sửa phần dựng, không đổi câu khẳng định).

## 3. Giải pháp

### 3.1. Cách làm

Thêm `FakeImageBitmap : ImageBitmap` vào thư mục test của mỗi module: 1 × 1, `ColorSpaces.Srgb`, `Argb8888`, `readPixels` và `prepareToDraw` không làm gì. Lớp không khai `equals`, nên mỗi ảnh chỉ bằng chính nó, đúng điều `assertSame` cần.

- Không dùng `ImageBitmap(1, 1)` thật: ba lớp ViewModel test chạy trên JVM không có Robolectric, nên không tạo được `Bitmap`.
- Mỗi module một bản: hai feature không phụ thuộc nhau, và một lớp 20 dòng chưa đáng đưa vào module core.
- `LessonDoneViewModelTest.image()` cũng giả `ImageBitmap`, bằng `Proxy.newProxyInstance`. Để nguyên: nó không dùng mockk và nằm ngoài phạm vi ticket.
- Không bỏ thư viện mockk: `:core:ads` và `:core:config` còn dùng, và nó khai trong `build-logic/`.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/FakeImageBitmap.kt` | Ảnh giả |
| Tạo | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/FakeImageBitmap.kt` | Ảnh giả |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsViewModelTest.kt` | `image()` trả `FakeImageBitmap()` |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectsViewModelTest.kt` | Như trên |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/create/NewProjectViewModelTest.kt` | Như trên |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/create/NewProjectRouteTest.kt` | Ảnh của `preparedPhoto` |

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có
- Quảng cáo: Không chạm
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

Không có. Plan không sửa code ngoài thư mục test, và không câu khẳng định nào đổi.

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-1: ảnh bài nạp một lần, lỗi thì thử lại | Unit test có sẵn | `LessonsViewModelTest.thumbnail_loadsOnce`, `LessonsViewModelTest.thumbnail_failureTriedAgain` qua, không đổi câu khẳng định |
| Test của `:feature:projects` như cũ | Unit test có sẵn | `ProjectsViewModelTest`, `NewProjectViewModelTest`, `NewProjectRouteTest` qua, không đổi câu khẳng định |
| Không còn mockk ở hai module | Lệnh tìm | `grep -rn "io.mockk" feature/lessons/src feature/projects/src` không ra dòng nào |
| Chạy ổn định | Chạy lặp | Năm lần liền `./gradlew :feature:lessons:testDebugUnitTest --rerun :feature:projects:testDebugUnitTest --rerun --continue`, ghi số lần đỏ vào nhật ký. Chỉ để xác nhận: lỗi mới thấy trên máy dev, chưa thấy trên Linux, nên bằng chứng chính là mục 4.1 và dòng trên |

**Ngoại lệ viết test trước:** toàn bộ plan. Plan chỉ đổi phần dựng của test có sẵn. Lỗi cần sửa do môi trường và lúc có lúc không, nên không có test nào đỏ chắc chắn trước khi sửa.

### 4.1. Chạy thử

Không bắt buộc (E dưới 2), nhưng đã thử ngày 2027-01-01 trên máy dev macOS, nơi lỗi xảy ra. Nhánh `trial/T-072-anh-gia-khong-mockk`, SHA `b5ff388a621d128dbe9f9f65ab245259164c7902`.

- **Trước khi sửa:** nhánh chính đỏ 2 trên 4 lần (ticket, 2026-12-26). Ngày 2027-01-01 lỗi này làm đỏ một lượt `scripts/check.sh` của code thử T-066.
- **Sau khi sửa:** `./gradlew :feature:lessons:testDebugUnitTest --rerun :feature:projects:testDebugUnitTest --rerun --continue --max-workers=4`, năm lần liền: 0 lần đỏ, mỗi lần 535 test. ktlint của hai module qua.
- **Lưu ý về lệnh:** `--rerun` chỉ áp cho task đứng ngay trước nó, nên ghi sau từng task. Ghi một lần ở cuối thì `:feature:lessons` không chạy lại. Khi mọi thứ đã biên dịch, cuối log phải có "2 executed".
- **Chưa chạy:** `scripts/check.sh`, CI.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | Hai module (thang: nhiều module). Chỉ là sáu file test, không có code của app |
| B. Độ rõ của yêu cầu | 0 | Ticket nêu đúng cách làm và bốn file |
| C. Khả năng kiểm chứng tự động | 0 | Chính các test này |
| D. Ảnh hưởng chéo | 0 | Không task nào đang chờ sửa các file này |
| E. Độ mới của kỹ thuật | 0 | Lớp giả viết tay như mọi lớp giả khác của dự án |
| **Tổng** | 3 | **Mức: Thấp** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có.
- Task khác có thể xung đột: không có. T-066 và T-059 chỉ sửa `:feature:editor`.
- Đề xuất thứ tự chạy: đầu danh sách, để các lượt `scripts/check.sh` sau đó không đỏ vì lỗi này.

## 7. Điều kiện dừng riêng

Phải sửa một câu khẳng định hay code của app để test qua thì dừng.

## 8. Câu hỏi cho người duyệt

Không có.

**Rà soát độc lập (2027-01-01, agent mới, chỉ đọc, cả code thử):** 0 chặn, 2 nên sửa (điểm A của rủi ro, ảnh giả có sẵn ở `LessonDoneViewModelTest`), 4 ghi chú. Đã sửa hết trong plan.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật
- **Ghi chú:** Duyệt trong phiên ngày 2027-01-01 cùng danh sách RUN-20270101-01, AI ghi theo lời đồng ý nguyên văn: "Duyệt toàn bộ.", trả lời câu hỏi: "Anh có duyệt plan T-072, phần thêm nhãn ở plan T-059 và danh sách RUN-20270101-01 (T-072, T-066, T-059), cho tôi merge PR #198 vào nhánh chính để phiên tự chạy bắt đầu ngay, và đóng PR #197 vì nội dung đã nằm trong #198 không?"

## 10. Nhật ký thực hiện

### RUN-20270101-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #199, commit merge `6cd50b7`, 2027-01-01 12:35 UTC).
- **Nhánh, PR:** `claude/T-072-anh-gia-khong-mockk`, PR #199. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** lấy sáu tệp của mục 3.2 từ nhánh thử `b5ff388`, không sửa gì thêm (commit `fc72019`).
- **Test viết trước:** không có, theo ngoại lệ trong plan. Chạy lặp năm lần: 0 lần đỏ, mỗi lần 535 test, không dòng "self-attach" nào. `grep -rn "io.mockk"` ở hai module không ra dòng nào.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 3 ghi chú (báo cáo phiên, mục Cần người kiểm tra).
- **Kết quả CI:** `scripts/check.sh` trên `fc72019`: QUA, 5118 test, 0 lỗi, 286 ảnh. `pr-check` 53137403409 xanh, một vòng. `main-guard`: xem báo cáo phiên.
- **Lệch so với plan:** Không có.
- **Cần người xem:** Không có việc riêng. Lỗi mockk chỉ thấy trên macOS nên lần chạy trên Linux này không chứng minh nó hết; bằng chứng là mục 4.1.
