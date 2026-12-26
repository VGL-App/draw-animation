---
id: T-071
title: Bỏ nét dở khi sang bước, giữ màn sáng khi xem đoạn mẫu
feature: editor
spec: features/editor/spec.md
scenarios: [KB-18]
owner: Nhật
status: on-staging
risk: low
size: S
depends_on: [T-039]
sprint:
plan: features/editor/plans/T-071-net-do-va-man-sang-khi-hoc-bai.md
auto_run:
created: 2026-12-26
---

# T-071: BỎ NÉT DỞ KHI SANG BƯỚC, GIỮ MÀN SÁNG KHI XEM ĐOẠN MẪU

## Mô tả

Nguồn: hai ghi chú của rà soát T-039, yêu cầu `2026-12-26-net-do-va-man-sang-khi-hoc-bai.md`.

Sau khi xong: bấm "Next step" lúc đang kéo nét thì nét dở bị bỏ, kể cả khi bước mới ở cùng khung; đang phát đoạn mẫu "Show me" thì màn hình không tự tắt.

## Phạm vi

- `EditorCanvas`: cử chỉ đang làm kết thúc khi bước đổi.
- `EditorRoute`: giữ màn sáng khi đoạn mẫu phát.

**Không bao gồm:**

- Chỗ đặt thẻ bài ở màn thấp.

## Rủi ro sơ bộ

Không chạm điểm chặn. Vài dòng code trong một module.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
