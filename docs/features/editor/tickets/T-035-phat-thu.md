---
id: T-035
title: Phát thử
feature: editor
spec: features/editor/spec.md
scenarios: [KB-10, KB-8]
owner: Nhật
status: on-staging
risk: high
size: L
depends_on: [T-031, T-032, T-029]
sprint:
plan: features/editor/plans/T-035-phat-thu.md
auto_run:
created: 2026-11-22
---

# T-035: PHÁT THỬ

## Mô tả

Phát lặp theo tốc độ khung và giữ khung, âm thanh khớp khung; mượt 12 khung/giây với 200 khung × 5 layer (≥ 95% khung đúng nhịp, máy đo chốt ở prototype). Sự kiện `playback_start`.

## Phạm vi

- Trạng thái `playing`.
- KB-8, tiêu chí "Khi đang phát thì onion skin không hiện": thêm điều kiện "không đang phát" vào `EditorUiState.Ready.onionShown` (điểm duy nhất quyết bóng có vẽ không, T-029) và test của tiêu chí này.

**Không bao gồm:**

- Không có.

## Rủi ro sơ bộ

Sự kiện phân tích (điểm chặn 4); hiệu năng khó kiểm tự động.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
