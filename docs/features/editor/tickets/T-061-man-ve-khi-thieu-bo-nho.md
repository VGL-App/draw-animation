---
id: T-061
title: Màn vẽ khi thiếu bộ nhớ: lưu, nén ảnh, bước hoàn tác
feature: editor
spec: features/editor/spec.md
scenarios: [KB-16, KB-11]
owner: Nhật
status: on-staging
risk: low
size: S
depends_on: [T-020, T-021]
sprint:
plan: features/editor/plans/T-061-thieu-bo-nho.md
auto_run:
created: 2026-12-08
---

# T-061: MÀN VẼ KHI THIẾU BỘ NHỚ: LƯU, NÉN ẢNH, BƯỚC HOÀN TÁC

## Mô tả

Sửa bốn điểm mà rà soát độc lập của T-020 và T-021 nêu (báo cáo RUN-20261208-01, mục Cần người kiểm tra), cùng là trường hợp thiếu bộ nhớ hay ghi hỏng mà người dùng có thể mất tranh hay app dừng:

1. Không chép được ô để lưu (`Bitmap.copy` trả `null`) thì quay lại và Export vẫn rời màn mà không báo; phải coi như lưu lỗi (KB-16, trường hợp đặc biệt).
2. `Bitmap.compress` trả `false` thì không ghi mảng byte thiếu đè lên ô tốt; coi như lưu lỗi.
3. Chép vùng ảnh cho bước hoàn tác (`CellPatch`) ném `OutOfMemoryError` khi thiếu bộ nhớ: nét vẫn được vẽ, app không dừng, bước đó không hoàn tác được.
4. Hoàn tác nét đầu tiên trên ô trước đó không có tệp thì không ghi một PNG trong suốt cả canvas cho ô đó.

## Phạm vi

- Code của `:feature:editor`; không đổi `:core:project`, không thêm chuỗi mới nếu dùng lại được thông báo lưu lỗi có sẵn.

**Không bao gồm:**

- Ảnh thu nhỏ cũ ở danh sách (ghi chú 2 của rà soát T-020) và các ghi chú khác không gây mất tranh.

## Rủi ro sơ bộ

Không chạm điểm chặn.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
