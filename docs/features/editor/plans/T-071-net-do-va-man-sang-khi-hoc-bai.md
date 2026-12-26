---
ticket: T-071
title: Bỏ nét dở khi sang bước, giữ màn sáng khi xem đoạn mẫu
status: done
version: 1
risk_score: 1
risk_level: low
token_estimate: 5.9M         # trung vị cỡ S của scripts/token-usage.py estimate (13 task)
blocking_points: []
run_order:
reviewer: Nhật
cross_reviewer:
approved_at: 2026-12-26
lane: quick
---

# PLAN T-071: BỎ NÉT DỞ KHI SANG BƯỚC, GIỮ MÀN SÁNG KHI XEM ĐOẠN MẪU

## 1. Tóm tắt

Hai lỗi nhỏ của chỉ dẫn bài học. Bấm "Next step" bằng ngón khác lúc đang kéo nét thì nét dở bị bỏ, không rơi sang bước mới. Đang phát đoạn mẫu "Show me" thì màn hình không tự tắt, như khi phát hoạt hình.

## 2. Hiểu yêu cầu

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-18 | Khi bấm "Next step" thì sang bước sau | Bước sau bắt đầu sạch, kể cả khi ở cùng khung với bước trước |
| KB-18 | Khi bấm "Show me" thì app cho xem một đoạn mẫu phát trên canvas, xong thì trả về khung đang vẽ | Màn hình sáng tới hết đoạn mẫu |

Yêu cầu: [2026-12-26-net-do-va-man-sang-khi-hoc-bai.md](../requests/2026-12-26-net-do-va-man-sang-khi-hoc-bai.md).

Thiết kế tham chiếu: Không có thiết kế riêng; không đổi giao diện đứng yên nào.

ADR liên quan: ADR-0048.

## 3. Giải pháp

### 3.1. Cách làm

**Nét dở.** Khối cử chỉ của `EditorCanvas` bắt đầu lại, và bỏ nét đang kéo, khi khung, công cụ hay trạng thái phát đổi. Bước mới ở cùng khung thì không khóa nào đổi, nên nét dở còn lại và được ghi vào bước mới. Thêm một khóa: `LessonUi.stepsTaken`, số lần đã sang bước từ khi mở màn. `EditorViewModel` tăng số này trong `nextLessonStep`.

Không dùng thẳng số bước làm khóa: bài có thể đọc xong khi người dùng đang kéo nét, lúc đó số bước đi từ không có sang có và nét bị mất. `stepsTaken` vẫn là 0 khi bài về muộn, nên nét còn nguyên.

**Màn sáng.** `EditorRoute` gọi `KeepScreenOn()` khi đang phát hoạt hình; nay gọi cả khi đoạn mẫu chạy. Một lời gọi cho cả hai trường hợp, để trường hợp này dừng không tắt cờ mà trường hợp kia đang cần.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorLesson.kt` | `LessonUi.stepsTaken` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Đếm số lần sang bước |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Thêm khóa cho khối cử chỉ |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Giữ màn sáng khi đoạn mẫu chạy |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorLessonScreenTest.kt` | Test mới ở mục 4 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorLessonTest.kt` | Test mới ở mục 4 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorPlaybackScreenTest.kt` | Test mới ở mục 4 |
| Tạo | `docs/features/editor/requests/2026-12-26-net-do-va-man-sang-khi-hoc-bai.md` | Yêu cầu |
| Tạo | `docs/features/editor/tickets/T-071-net-do-va-man-sang-khi-hoc-bai.md` | Ticket |
| Tạo | `docs/features/editor/plans/T-071-net-do-va-man-sang-khi-hoc-bai.md` | Plan này |

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có
- Quảng cáo: Không chạm
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** không thêm (`keepScreenOn` của view không cần quyền)
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` nêu 26 test chỉ vì chúng dùng `EditorViewModel` hay `EditorRoute`; mọi test đó giữ nguyên và qua với code thử (mục 4.1).

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Nét đang kéo khi bấm "Next step" ở cùng khung được ghi vào bước mới | Nét dở bị bỏ | Không có | Test mới ở mục 4 |
| Màn hình có thể tự tắt khi đoạn mẫu chạy | "nay gọi cả khi đoạn mẫu chạy" | Không có; `EditorPlaybackScreenTest.route_keepsTheScreenOn_onlyWhilePlaying` kiểm lúc phát hoạt hình | Giữ |

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| Nét dở bị bỏ khi sang bước; bài về muộn không làm mất nét; nét sau vẽ được | Compose UI test | `EditorLessonScreenTest.nextStep_whileDrawing_dropsTheStroke` |
| Chỉ "Next step" làm `stepsTaken` tăng, bài đọc xong hay "Show me" thì không | Unit test | `EditorLessonTest.next_countsTheStepsTaken` |
| Màn sáng khi đoạn mẫu chạy, thôi khi dừng | Compose UI test | `EditorPlaybackScreenTest.route_keepsTheScreenOn_whileTheExampleOfALessonPlays` |
| Như trên, trên máy | Kiểm tra thủ công (máy thật: cảm ứng) | Sau T-052, khi app mở được bài học: kéo nét rồi bấm "Next step" bằng ngón khác; để màn hình tự tắt 15 giây rồi xem một đoạn mẫu dài |

**Ngoại lệ viết test trước:** Không có.

### 4.1. Chạy thử

Không cần (E dưới 2), nhưng đã chạy thử trên máy dev ngày 2026-12-26, code chưa commit:

- **Không có bản sửa** (trường `stepsTaken` có, hai dòng dùng nó và màn sáng bỏ đi): test nét dở nhận hai nét thay vì một; test màn sáng nhận `false` lúc đoạn mẫu chạy.
- **Khóa theo số bước thay cho `stepsTaken`:** test nét dở đỏ ở phần bài về muộn (mất nét), đúng lý do nêu ở mục 3.1.
- **Sau khi sửa:** 1317 test của `:feature:editor` qua, `verifyRoborazziDebug` qua (không ảnh nào đổi), `ktlintCheck` qua. Chưa chạy `scripts/check.sh`.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 0 | Vài dòng code trong một module, không đổi giao diện công khai |
| B. Độ rõ của yêu cầu | 0 | Hai lỗi có test tái hiện, KB-18 đã chốt |
| C. Khả năng kiểm chứng tự động | 1 | Có test cho cả hai; cảm ứng nhiều ngón thật chỉ kiểm được sau T-052 |
| D. Ảnh hưởng chéo | 0 | Chỉ `:feature:editor` |
| E. Độ mới của kỹ thuật | 0 | Không có kỹ thuật mới |
| **Tổng** | 1 | **Mức: Thấp** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có.
- Task khác có thể xung đột: T-052 (plan `draft`, PR #167) cũng có thể sửa màn vẽ.
- Đề xuất thứ tự chạy: T-071 trước T-052.

## 7. Điều kiện dừng riêng

Không có.

## 8. Câu hỏi cho người duyệt

Không có.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật (chủ ticket)
- **Ghi chú:** Duyệt trong phiên làm nhanh ngày 2026-12-26, lời đồng ý nguyên văn: "Sẵn sàng, duyệt plan T-071 và đồng ý merge khi CI xanh".

## 10. Nhật ký thực hiện

### Làm nhanh 2026-12-26, phiên bản plan 1

- **Kết quả:** merge bằng PR này.
- **Nhánh, PR:** `claude/quick-T-071-net-do-va-man-sang`, PR này. Commit: `6adc81b` (yêu cầu, ticket, plan đã duyệt trong phiên), `d793b12` (test và trường `stepsTaken` chưa dùng), `b2bd102` (code), `72980ab` (sửa theo rà soát).
- **Đã làm:** cử chỉ đang làm kết thúc khi sang bước; màn hình sáng khi đoạn mẫu chạy.
- **Test viết trước:** 3 test. Hai test đỏ khi chưa có bản sửa (mục 4.1). `EditorLessonTest.next_countsTheStepsTaken` không được chạy riêng trên commit test.
- **Rà soát độc lập:** 0 chặn, 1 nên sửa, 3 ghi chú. Nên sửa: test mới chen vào giữa chú thích và test `next_closesWhatIsOpen`; đã trả chú thích về chỗ. Ghi chú: (1) còn hai khe hẹp có từ trước để nét rơi vào bước mới, khi nhấc ngón lúc hoàn tác hay làm lại chưa xong, hoặc trong khoảng một khung hình sau khi bấm "Next step"; (2) "Finish" ở bước cuối không bỏ nét đang kéo, vì không có bước mới; (3) không có test nối đủ từ thao tác qua ViewModel tới canvas.
- **Test cũ viết lại (ADR-0031):** Không có.
- **Kết quả CI:** `scripts/check.sh` trên máy, commit `72980ab` (sau đó chỉ sửa tài liệu): QUA, 4761 test JVM, 0 lỗi, 259 ảnh, không ảnh nào đổi. CI của PR này.
- **Lệch so với plan:** Không có.
- **Việc còn lại:** kiểm trên máy thật (mục 4) sau T-052.
