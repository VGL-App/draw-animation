---
ticket: T-070
title: Bấm phát thì cảnh giữ camera của khung đang mở
status: done
version: 1
risk_score: 1
risk_level: low
token_estimate: 6.0M         # trung vị cỡ S của scripts/token-usage.py estimate (12 task)
blocking_points: []
run_order:
reviewer: Nhật
cross_reviewer:
approved_at: 2026-12-25
lane: quick
---

# PLAN T-070: BẤM PHÁT THÌ CẢNH GIỮ CAMERA CỦA KHUNG ĐANG MỞ

## 1. Tóm tắt

Ở công cụ camera, bấm phát thì canvas vẫn vẽ khung đang mở qua camera của nó cho tới khi khung phát đầu tiên có hình. Bỏ một điều kiện trong `shownCamera`. Kiểm bằng một test đo màu điểm ảnh trên canvas và một câu của test có sẵn, rồi xem lại trên máy thật.

## 2. Hiểu yêu cầu

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-15 | Khi phát thì cảnh chuyển động theo camera ảo đã đặt. | Từ lúc bấm phát, cảnh không được về gốc khi camera đang bật |

Yêu cầu: [2026-12-25-camera-khi-bam-phat.md](../requests/2026-12-25-camera-khi-bam-phat.md). Phản hồi: FB-20261225-01.

Thiết kế tham chiếu: Không có thiết kế riêng; không đổi giao diện đứng yên nào.

ADR liên quan: ADR-0048.

## 3. Giải pháp

### 3.1. Cách làm

`EditorUiState.Ready.shownCamera` trả gốc khi `playback != null`. Khi bấm phát, `playback` có ngay còn `playback.image` thì chưa: `EditorPlayback` phải nạp dự án, vẽ khung đầu và tải âm. Trong lúc đó canvas vẽ khung đang mở (`drawFrame`) qua `shownCamera`, tức ở gốc.

Bỏ điều kiện `playback != null`. Khi khung phát đã có hình, canvas chỉ vẽ hình đó rồi dừng, không đọc `shownCamera`, nên camera không bị áp hai lần. Công cụ khác camera và lúc hút màu vẫn ở gốc như cũ: với chúng cảnh đã ở gốc từ trước khi bấm phát, nên không nháy về gốc.

Câu "gốc khi phát" ở mục 3.1 của plan T-037 được thay bằng plan này; không sửa plan cũ.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | Bỏ `playback != null` trong `shownCamera`, sửa chú thích |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorCameraTest.kt` | `playback_getsTheKeys`: câu mới ở mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorPlaybackScreenTest.kt` | Test mới ở mục 4 |
| Tạo | `docs/features/editor/requests/2026-12-25-camera-khi-bam-phat.md` | Yêu cầu |
| Tạo | `docs/features/editor/tickets/T-070-camera-khi-bam-phat.md` | Ticket |
| Tạo | `docs/features/editor/plans/T-070-camera-khi-bam-phat.md` | Plan này |
| Sửa | `docs/features/editor/feedback/FB-20261225-01-canh-ve-goc-khi-bam-phat.md` | Phân loại, liên kết T-070 |

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có
- Quảng cáo: Không chạm
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** không thêm: `CAMERA` (camera ảo của cảnh, không dùng camera của máy)
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Đang phát thì `shownCamera` là gốc | Giữ camera của khung đang mở cho tới khi khung phát có hình | `EditorCameraTest.playback_getsTheKeys` | Kho giả giữ lại khung phát đầu (`holdPlaybackOpen`), nhả sau khi dừng. Câu mới: `playing.playback?.image` là null và `playing.shownCamera` bằng `zoomed`, thay cho `CAMERA_ORIGIN`. Các câu khác giữ |

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-15, tiêu chí 2: bấm phát không về gốc | Unit test | `EditorCameraTest.playback_getsTheKeys` với câu mới ở mục 3.5 |
| Như trên, trên canvas | Compose UI test, đo điểm ảnh | `EditorPlaybackScreenTest.canvas_playStarts_keepsTheCameraOfTheOpenFrame`: camera đưa một dải đỏ vào giữa canvas; giữa canvas đỏ trước và ngay sau khi bấm phát; khung phát xanh hiện thì giữa canvas xanh. Đối chứng: với cọ thì giữa canvas trắng cả hai lúc |
| Như trên, trên máy | Kiểm tra thủ công (máy thật: FPS, khung hình) | Dự án có vài âm, công cụ camera, phóng và xoay một khung rồi bấm phát: cảnh không nháy về gốc. Làm lại với cọ: cảnh ở gốc rồi chạy theo camera, như cũ |

**Ngoại lệ viết test trước:** Không có.

### 4.1. Chạy thử

Không cần (E dưới 2), nhưng đã chạy thử trên máy dev ngày 2026-12-25, code không commit:

- **Code hiện tại:** hai test đỏ đúng lý do, 23 test còn lại của hai lớp qua. `playback_getsTheKeys`: mong `CameraKey(panX=0.1, zoom=1.2)` nhưng là gốc. `canvas_playStarts_...`: "play pressed, no frame yet: expected #ffe53935, was #ffffffff".
- **Sau khi sửa:** 25 trên 25 test của hai lớp qua, `ktlintCheck` qua. Chưa chạy `scripts/check.sh`.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 0 | Một dòng code trong một file, không đổi giao diện công khai |
| B. Độ rõ của yêu cầu | 0 | Lỗi đo được trên máy, KB-15 đã chốt |
| C. Khả năng kiểm chứng tự động | 1 | Có test điểm ảnh; độ nháy thật xem lại bằng mắt |
| D. Ảnh hưởng chéo | 0 | Chỉ `:feature:editor` |
| E. Độ mới của kỹ thuật | 0 | Không có kỹ thuật mới |
| **Tổng** | 1 | **Mức: Thấp** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có.
- Task khác có thể xung đột: T-039 (plan `draft`, PR #158) cũng sửa `EditorUiState.kt`, ở chỗ khác.
- Đề xuất thứ tự chạy: T-070 trước.

## 7. Điều kiện dừng riêng

Không có.

## 8. Câu hỏi cho người duyệt

1. **Dùng cọ hay công cụ khác rồi bấm phát:** cảnh đang ở gốc (để nét đúng chỗ ngón tay) và chuyển sang camera khi khung phát đầu tiên hiện. Đề xuất của AI: giữ như vậy, vì không có lúc nào nháy về gốc rồi trở lại.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật (chủ ticket)
- **Ghi chú:** Duyệt trong phiên làm nhanh ngày 2026-12-25, lời đồng ý nguyên văn: "Duyệt. Đồng ý triển khai theo các đề xuất của AI." Câu trả lời cho mục 8: đồng ý đề xuất ở câu 1. Đồng ý merge PR khi CI xanh.

## 10. Nhật ký thực hiện

### Làm nhanh 2026-12-25, phiên bản plan 1

- **Kết quả:** merge bằng PR này.
- **Nhánh, PR:** `claude/quick-T-070-camera-khi-bam-phat`, PR này. Commit: `ddce868` (plan, duyệt trong phiên), `a1d7406` (test), `250ec35` (code), `5990502` (sửa theo rà soát).
- **Đã làm:** `shownCamera` không về gốc khi bắt đầu phát.
- **Test viết trước:** 2 test, đỏ đúng lý do trên code cũ (mục 4.1), qua sau khi sửa.
- **Rà soát độc lập:** lần 1: 0 chặn, 1 nên sửa, 4 ghi chú. Nên sửa: khung phát giả xanh đều nên test không bắt được việc áp camera hai lần; nay chỉ xanh ở dải giữa, đột biến dời ảnh phát theo `shownCamera` làm test đỏ (mong `#ff1e88e5`, nhận trắng). Đã sửa thêm hai chú thích trong code theo ghi chú. Rà soát lại vòng 1: 0 chặn, 1 nên sửa (ghi rõ commit đã chạy `check.sh`, đã sửa), 3 ghi chú.
- **Test cũ viết lại (ADR-0031):** `EditorCameraTest.playback_getsTheKeys`. Câu cũ: `shownCamera` bằng `CAMERA_ORIGIN` khi đang phát. Câu mới: bằng `zoomed` khi khung phát đầu chưa có hình. Câu của plan: mục 3.1, "Bỏ điều kiện `playback != null`". Ý định giữ nguyên: khi phát, dự án được đưa đi cùng các điểm đặt và camera của khung không mất. Đối chứng: trên code cũ câu mới đỏ, nhận gốc.
- **Kết quả CI:** `scripts/check.sh` trên máy, commit `f25ddad` (sau đó chỉ sửa nhật ký này): QUA, 4692 test JVM, 0 lỗi, 256 ảnh, không ảnh nào đổi. CI của PR này.
- **Lệch so với plan:** Không có; câu của test cũ viết lại theo plan ở dòng trên. Làm rõ mục 3.1: khi đang hút màu ở công cụ camera, bấm phát thì thôi hút màu nên cảnh chuyển từ gốc sang camera ngay, sớm hơn trước.
- **Kiểm trên máy thật (2026-12-26):** đạt, bản 0.1.0-staging.23, Redmi Note 12, dự án có 8 âm. Ở công cụ camera, bấm phát ba lần ở khung 7, 38 và 11: canvas giữ camera của khung đang mở rồi sang khung phát, không về gốc (xem từng khung hình của bản quay). Khung 7 có camera phóng 203%, xoay 89° (FB-20261225-01), nên là lần chứng minh rõ nhất; mức phóng của khung 38 và 11 không ghi lại. Với cọ ở khung 32: cảnh ở gốc rồi chạy theo camera, như câu 1 của mục 8. Không crash.
- **Việc còn lại:** Không có.
