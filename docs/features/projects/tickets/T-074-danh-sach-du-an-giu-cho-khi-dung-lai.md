---
id: T-074
title: Danh sách dự án giữ đúng chỗ khi màn dựng lại
feature: projects
spec: features/projects/spec.md
scenarios: [KB-2]
owner: Nhật
status: approved
risk: low
size: S
depends_on: [T-010, T-051]
sprint:
plan: features/projects/plans/T-074-danh-sach-giu-cho.md
auto_run:
created: 2026-12-30
---

# T-074: DANH SÁCH DỰ ÁN GIỮ ĐÚNG CHỖ KHI MÀN DỰNG LẠI

## Mô tả

Nguồn: câu hỏi 4 của plan T-051, anh Nhật đồng ý mở ticket ngày 2026-12-30. Danh sách dự án lưu vị trí cuộn bằng số thứ tự, tính cả ô quảng cáo. Khi màn dựng lại (xoay máy, từ màn vẽ quay về), khung hình đầu chưa có ô quảng cáo nào, nên cùng số thứ tự đó có thể trỏ vào thẻ ở dưới và danh sách trôi xuống. Ở màn Bài học, lỗi này đã tái hiện bằng test. Ở danh sách dự án thì mới suy từ code, chưa tái hiện.

Sau khi xong: màn dựng lại thì danh sách dự án vẫn ở đúng chỗ người dùng đang xem.

## Phạm vi

- Tái hiện bằng test trước, có ô quảng cáo giả hiện chậm một khung hình. Không tái hiện được thì ghi kết quả vào ticket và đề xuất hủy ticket.
- Test thử mọi vị trí đầu hàng, ở mọi số cột, cả khi hàng đầu đang cuộn dở một phần, và ở cuối danh sách khi lề của thanh đáy đến muộn hơn ô quảng cáo. Thử một vị trí là chưa đủ: ở màn Bài học, lỗi chỉ hiện ở vài vị trí.
- Tái hiện được thì sửa theo `LessonsGridPlace.kt` của T-051: chỉ nhớ chỗ khi người dùng cuộn, áp lại mỗi khi danh sách mục, số cột hay lề dưới đổi. Nếu hai màn dùng chung được thì đề xuất chỗ đặt chung trong plan.
- Spec dự án chưa có tiêu chí nào về vị trí cuộn. Plan đề xuất câu thêm vào KB-2 để anh Nhật xác nhận: "Khi màn dựng lại (xoay máy, quay về từ màn vẽ) thì danh sách ở đúng chỗ người dùng đang xem."

**Không bao gồm:**

- Màn Bài học (T-051).
- Đổi cơ chế của `:core:ads`.

## Rủi ro sơ bộ

Chỉ sửa `:feature:projects`, không đổi vị trí hay nhịp quảng cáo.

## Định nghĩa hoàn thành

- [ ] Tiêu chí về vị trí cuộn (sau khi được thêm vào KB-2) đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
