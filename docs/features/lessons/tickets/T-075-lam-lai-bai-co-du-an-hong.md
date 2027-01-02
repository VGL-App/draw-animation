---
id: T-075
title: Làm lại từ đầu bài học có dự án hỏng
feature: lessons
spec: features/lessons/spec.md
scenarios: [KB-4, KB-6]
owner: Nhật
status: on-staging
risk: medium
size: S
depends_on: [T-052, T-053]
sprint:
plan: features/lessons/plans/T-075-lam-lai-bai-hong.md
auto_run:
created: 2027-01-01
---

# T-075: LÀM LẠI TỪ ĐẦU BÀI HỌC CÓ DỰ ÁN HỎNG

## Mô tả

Nguồn: câu hỏi 2 của plan T-052 và câu hỏi 2 của plan T-073. Bài đang làm dở mà dự án của nó bị hỏng thì mở bài luôn báo "Couldn't open the lesson", bấm "Try again" bao nhiêu lần cũng vậy. Hiện nay người dùng chỉ gỡ được bằng cách xóa thẻ hỏng trong danh sách dự án; sau T-073 thẻ đó không còn hiện.

Sau khi xong: hộp thoại nói rõ tranh của bài bị hỏng và có nút làm lại bài từ bước 1. Chỉ xóa tranh hỏng khi người dùng bấm nút đó và bài mới đã dựng xong.

## Phạm vi

- Phân biệt dự án hỏng hẳn với lỗi đọc nhất thời khi mở bài đang dở.
- Hộp thoại báo hỏng có nút làm lại, ở màn Bài học và khi bấm "Next lesson".
- Dựng lại bài, rồi xóa dự án hỏng.

**Không bao gồm:**

- Ẩn dự án bài học hỏng khỏi danh sách dự án (T-073, chạy sau ticket này).
- Nút làm lại cho bài đang dở mà dự án còn đọc được (spec câu hỏi 8: bản đầu không có).
- Khôi phục nét vẽ trong dự án hỏng.

## Rủi ro sơ bộ

Chỉ sửa `:feature:lessons`. Nhầm lỗi đọc nhất thời với hỏng hẳn thì mất nét vẽ của người dùng, nên chỉ cho làm lại khi tệp đọc được trọn vẹn mà nội dung sai. Thêm một trạng thái hộp thoại chưa có trong thiết kế và spec.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
