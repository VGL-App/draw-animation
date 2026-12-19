---
id: T-029
title: Onion skin
feature: editor
spec: features/editor/spec.md
scenarios: [KB-8]
owner: Nhật
status: on-staging
risk: high
size: M
depends_on: [T-019]
sprint:
plan: features/editor/plans/T-029-onion-skin.md
auto_run:
created: 2026-11-22
---

# T-029: ONION SKIN

## Mô tả

Chip onion skin và bảng chỉnh số khung trước, sau, độ mờ; màu `onionPrevious`, `onionNext`.

## Phạm vi

- Trạng thái `onion-settings`.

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
