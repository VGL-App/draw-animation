---
id: T-073
title: Dự án bài học bị hỏng không hiện trong danh sách dự án
feature: lessons
spec: features/lessons/spec.md
scenarios: [KB-3]
owner: Nhật
status: on-staging
risk: medium
size: S
depends_on: [T-052, T-075]
sprint:
plan: features/lessons/plans/T-073-du-an-bai-hoc-hong.md
auto_run:
created: 2026-12-26
---

# T-073: DỰ ÁN BÀI HỌC BỊ HỎNG KHÔNG HIỆN TRONG DANH SÁCH DỰ ÁN

## Mô tả

Nguồn: rà soát code thử T-052 ngày 2026-12-26 (đọc code, chưa tái hiện). `DefaultProjectRepository.loadAll` chỉ lọc dự án bài học khi đọc được `project.json`. Dự án bài học có tệp hỏng, hay do bản app mới hơn ghi, vẫn vào danh sách dưới dạng thẻ không đọc được. Điều này trái KB-3: mở bài học không thêm dự án nào vào danh sách. T-052 là ticket đầu tiên tạo dự án bài học trên máy, nên lỗi có thể gặp từ đó.

Sau khi xong: dự án bài học không bao giờ hiện trong danh sách dự án, kể cả khi hỏng. Dự án thường bị hỏng vẫn hiện như spec projects, KB-2.

## Phạm vi

- Cách nhận ra một dự án bài học khi `project.json` không đọc được; plan chọn cách và nêu ca không nhận ra được.
- Test cho dự án bài học hỏng, dự án bài học của bản app mới hơn, và dự án thường hỏng.

**Không bao gồm:**

- Cách làm lại từ đầu một bài đang dở mà dự án bị hỏng (T-075, chạy trước ticket này).

## Rủi ro sơ bộ

Sửa module core `:core:project` (danh sách dự án). Nhận nhầm thì dự án thật của người dùng bị ẩn, nên khi không chắc thì phải hiện.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
