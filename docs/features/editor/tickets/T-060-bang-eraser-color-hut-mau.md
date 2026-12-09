---
id: T-060
title: Bảng Eraser, bảng Color, hút màu
feature: editor
spec: features/editor/spec.md
scenarios: [KB-2]
owner: Nhật
status: on-staging
risk: low
size: M
depends_on: [T-022]
sprint:
plan: features/editor/plans/T-060-bang-eraser-color-hut-mau.md
auto_run:
created: 2026-12-08
---

# T-060: BẢNG ERASER, BẢNG COLOR, HÚT MÀU

## Mô tả

Phần sau của KB-2, tách từ T-022: bảng "Eraser" (Size, Softness, Erase on all layers); bảng "Color" 12 ô và Opacity; ô cỡ và ô độ mờ ở cột phải mở bảng; menu "thêm" với riêng dòng "Eyedropper" và hút màu từ canvas.

## Phạm vi

- Trạng thái `tool-eraser`, `color-picker`; khung menu "thêm" theo số liệu `more-menu`, chỉ có dòng "Eyedropper" (T-026 thêm các dòng còn lại và ảnh chuẩn `more-menu`).
- Tiêu chí của KB-2 thuộc ticket này: 8 (bảng "Eraser" và "Erase on all layers"), 9, 10.

**Không bao gồm:**

- Các dòng khác của menu "thêm" (thước, đối xứng, nhập ảnh hay video, âm thanh, xem lại hướng dẫn): T-026.

## Rủi ro sơ bộ

Không chạm điểm chặn.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
