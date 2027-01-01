---
id: T-059
title: Hình trong khung nhỏ của dòng thời gian
feature: editor
spec: features/editor/spec.md
scenarios: [KB-1, KB-9]
owner: Nhật
status: on-staging
risk: medium
size: S
depends_on: [T-020]
sprint:
plan: features/editor/plans/T-059-hinh-khung-nho.md
auto_run:
created: 2026-12-04
---

# T-059: HÌNH TRONG KHUNG NHỎ CỦA DÒNG THỜI GIAN

## Mô tả

Mỗi khung nhỏ ở dải đáy màn vẽ hiện hình thu nhỏ của khung đó, thay cho ô chỉ có màu nền. Vẽ xong một khung thì hình nhỏ của nó đổi theo. Plan T-018 giao việc này cho T-019; plan T-019 tách ra để giữ cỡ việc.

## Phạm vi

- Vẽ hình nhỏ của các khung đang thấy trong dải, từ ô đã lưu và nét chưa lưu; không giữ hình của mọi khung cùng lúc.
- Screenshot test dải khung có hình.

**Không bao gồm:**

- Thêm, xóa, chọn nhiều khung (T-030).
- Ảnh thu nhỏ của dự án ở danh sách (T-020).

## Rủi ro sơ bộ

Không chạm điểm chặn. Bộ nhớ khi dự án có nhiều khung.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
