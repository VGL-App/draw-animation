---
id: T-070
title: Bấm phát thì cảnh giữ camera của khung đang mở
feature: editor
spec: features/editor/spec.md
scenarios: [KB-15]
owner: Nhật
status: on-staging
risk: low
size: S
depends_on: [T-037]
sprint:
plan: features/editor/plans/T-070-camera-khi-bam-phat.md
auto_run:
created: 2026-12-25
---

# T-070: BẤM PHÁT THÌ CẢNH GIỮ CAMERA CỦA KHUNG ĐANG MỞ

## Mô tả

Nguồn: phiên thử máy thật TS-20261225-01, phản hồi FB-20261225-01. Ở công cụ camera, bấm phát thì canvas vẽ khung đang mở ở vị trí gốc trong lúc chờ khung phát đầu tiên (0,42 giây trên Redmi Note 12 với 8 âm), nên cảnh nháy.

Sau khi xong: cảnh giữ nguyên như trước khi bấm phát cho tới khi khung phát đầu tiên hiện.

## Phạm vi

- `EditorUiState.Ready.shownCamera`: không về gốc khi bắt đầu phát.

**Không bao gồm:**

- Thời gian chờ khung phát đầu tiên và chờ tải âm.
- Công cụ khác camera: cảnh ở gốc khi vẽ, theo plan T-037.

## Rủi ro sơ bộ

Không chạm điểm chặn. Một dòng code.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
