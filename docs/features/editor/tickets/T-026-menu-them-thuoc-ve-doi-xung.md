---
id: T-026
title: Menu "thêm", thước, vẽ đối xứng
feature: editor
spec: features/editor/spec.md
scenarios: [KB-5, KB-17]
owner: Nhật
status: on-staging
risk: medium
size: M
depends_on: [T-019, T-060]
sprint:
plan: features/editor/plans/T-026-menu-them-thuoc-doi-xung.md
auto_run:
created: 2026-11-22
---

# T-026: MENU "THÊM", THƯỚC, VẼ ĐỐI XỨNG

## Mô tả

Menu "thêm" (hút màu, thước, đối xứng, nhập ảnh hay video, âm thanh, xem lại hướng dẫn); thước, đối xứng với chip tắt dưới canvas.

## Phạm vi

- Trạng thái `more-menu`, `ruler`, `symmetry`. Khung menu "thêm" và dòng "Eyedropper" đã có từ T-060; ticket này thêm các dòng còn lại và ảnh chuẩn `more-menu`.
- Tiêu chí của KB-5 thuộc ticket này: 5 (thước), 6 (vẽ đối xứng). Tiêu chí 1 thuộc T-062, tiêu chí 2, 3, 4 thuộc T-025.

**Không bao gồm:**

- Không có.

## Rủi ro sơ bộ

Không chạm điểm chặn.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
