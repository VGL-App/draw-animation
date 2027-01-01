---
id: T-066
title: TalkBack vào được chế độ chọn nhiều khung
feature: editor
spec: features/editor/spec.md
scenarios: [KB-9]
owner: Nhật
status: on-staging
risk: medium
size: S
depends_on: [T-030]
sprint:
plan: features/editor/plans/T-066-talkback-chon-khung.md
auto_run:
created: 2026-12-20
---

# T-066: TALKBACK VÀO ĐƯỢC CHẾ ĐỘ CHỌN NHIỀU KHUNG

## Mô tả

Nguồn: phản hồi `features/editor/feedback/FB-20261220-01-talkback-chon-nhieu-khung.md` (góp ý mới, từ ghi chú 1 của rà soát T-030). Khung nhỏ trên dòng thời gian chỉ vào chế độ chọn nhiều bằng cử chỉ nhấn giữ trong `pointerInput`, nên người dùng TalkBack không chọn nhiều khung được.

Sau khi xong: mỗi khung nhỏ có hành động ngữ nghĩa nhấn giữ (`onLongClick` trong `semantics`, nhãn "Select frames") vào chế độ chọn nhiều với khung đó được chọn; khi đang chọn, hành động chạm thêm hay bỏ khung, và trạng thái chọn được đọc ra (`selected`, "Frame 3, selected"). Thuộc KB-9, tiêu chí 3, phần trợ năng.

## Phạm vi

- Ngữ nghĩa của khung nhỏ ở `EditorTimeline.kt` / `EditorTimelineSelection.kt`, chữ mới trong `strings.xml` (cả `values-vi/`).
- Test Robolectric: `performSemanticsAction(SemanticsActions.OnLongClick)` vào chế độ chọn nhiều; `SemanticsProperties.Selected` đúng.

**Không bao gồm:**

- Kéo để chọn dải bằng TalkBack: chọn từng khung là đủ.
- Rà soát trợ năng toàn màn vẽ.

## Rủi ro sơ bộ

Không chạm điểm chặn. Chỉ ngữ nghĩa của một thành phần trong `:feature:editor`.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
