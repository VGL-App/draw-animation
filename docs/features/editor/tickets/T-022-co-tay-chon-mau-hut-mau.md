---
id: T-022
title: Cọ và tẩy: mô hình nét, bảng Brush, lực bút
feature: editor
spec: features/editor/spec.md
scenarios: [KB-2]
owner: Nhật
status: on-staging
risk: low
size: M
depends_on: [T-021]
sprint:
plan: features/editor/plans/T-022-co-tay-chon-mau.md
auto_run:
created: 2026-11-22
---

# T-022: CỌ VÀ TẨY: MÔ HÌNH NÉT, BẢNG BRUSH, LỰC BÚT

## Mô tả

Phần đầu của KB-2: mô hình 8 cọ và tẩy, chọn cọ hay tẩy ở thanh công cụ như thiết kế, ô cỡ ở cột phải hiện cỡ của công cụ đang chọn, bảng "Brush" 8 cọ (Size, Opacity, Stabilizer, Pressure from stylus riêng từng cọ, mặc định theo Cài đặt). Bảng "Eraser", bảng "Color" và hút màu thuộc T-060.

## Phạm vi

- Trạng thái `tool-brush`; nét vẽ theo cọ, cỡ, độ mờ, chống rung; tẩy xóa nét trên layer đang chọn với cài đặt mặc định của thiết kế (Size 24 px, Softness 0%, Erase on all layers tắt); lực bút riêng từng cọ lưu trên máy trong DataStore riêng của module editor (editor mục 6); đặt ở module core thì nâng rủi ro lên cao.
- Tiêu chí của KB-2 thuộc ticket này: 1 (bảng "Brush"), 2, 3, 4, 5, 6, 7 (tẩy với cài đặt mặc định), 11 (mốc nét vẽ đầu tiên vẫn đúng với mọi cọ).

**Không bao gồm:**

- Bảng "Eraser", bảng "Color", menu "thêm" với dòng "Eyedropper" và hút màu: T-060 (tách khỏi ticket này ngày 2026-12-08 theo rà soát của plan T-022 phiên bản 1, PR #84).

## Rủi ro sơ bộ

Không chạm điểm chặn.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
