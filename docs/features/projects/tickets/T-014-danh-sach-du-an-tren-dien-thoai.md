---
id: T-014
title: Danh sách dự án trên điện thoại gập khi mở ra
feature: projects
spec: features/projects/spec.md
scenarios: [KB-12]
owner: Nhật
status: on-staging
risk: high
size: S
depends_on: [T-010]
sprint:
plan: features/projects/plans/T-014-danh-sach-gap-mo.md
auto_run:
created: 2026-11-22
---

# T-014: DANH SÁCH DỰ ÁN TRÊN ĐIỆN THOẠI GẬP KHI MỞ RA

## Mô tả

Khung 673 × 841: lưới ba cột, thanh điều hướng thành thanh bên, theo ảnh `ProjectsScreen_list_*_unfolded`.

## Phạm vi

- Screenshot test cùng tên ảnh `_unfolded`; ô quảng cáo vẫn sau mỗi 6 dự án.
- Trạng thái trống một cột, căn giữa (spec câu hỏi 21), tùy câu trả lời cho câu hỏi 3 của plan.

**Không bao gồm:**

- Không có.

## Rủi ro sơ bộ

Không chạm điểm chặn. Plan chấm 9 điểm, mức Cao.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
