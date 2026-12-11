---
id: T-021
title: Hoàn tác, làm lại
feature: editor
spec: features/editor/spec.md
scenarios: [KB-11]
owner: Nhật
status: on-staging
risk: low
size: M
depends_on: [T-019, T-020]
sprint:
plan: features/editor/plans/T-021-hoan-tac-lam-lai.md
auto_run:
created: 2026-11-22
---

# T-021: HOÀN TÁC, LÀM LẠI

## Mô tả

Ít nhất 50 bước mỗi lần mở dự án cho nét, tô, biến đổi vùng chọn, khung, layer; không giữ sau khi rời màn.

## Phạm vi

- Khung thao tác để các công cụ sau đăng ký bước. Unit test.

**Không bao gồm:**

- Bước của tô màu (T-024), hình và chữ (T-025), vùng chọn (T-062), thêm, xóa layer (T-027), thêm, xóa khung (T-030): mỗi ticket đó đăng ký bước của mình vào khung lịch sử của ticket này. Ticket này chỉ đăng ký bước của nét cọ.

## Rủi ro sơ bộ

Không chạm điểm chặn.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
