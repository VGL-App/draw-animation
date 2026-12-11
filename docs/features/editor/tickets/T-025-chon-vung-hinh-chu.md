---
id: T-025
title: Hình và chữ
feature: editor
spec: features/editor/spec.md
scenarios: [KB-5]
owner: Nhật
status: on-staging
risk: high
size: M
depends_on: [T-021]
sprint:
plan: features/editor/plans/T-025-hinh-va-chu.md
auto_run:
created: 2026-11-22
---

# T-025: HÌNH VÀ CHỮ

## Mô tả

Phần hình và chữ của KB-5: công cụ hình vẽ "Line", "Rectangle", "Ellipse", "Arrow" bằng một lần kéo; chạm lại công cụ hình mở bảng "Shape" (bốn loại, thanh "Stroke", công tắc "Fill shape"); công cụ chữ mở bảng "Text" (ô nhập chữ, ba phông "Space Grotesk", "Inter", "Marker", thanh "Size", nút "Done"), chữ hiện trên canvas và kéo đặt được chỗ. Mỗi hình, mỗi lần "Done" là một bước hoàn tác.

## Phạm vi

- Trạng thái `tool-shape`, `tool-text`.
- Tiêu chí của KB-5 thuộc ticket này: 2 (vẽ hình bằng một lần kéo), 3 (bảng "Shape" và "Fill shape"), 4 (bảng "Text", chữ hiện và kéo đặt được chỗ).
- Phông "Marker" đóng gói trong app (tệp phông và giấy phép).

**Không bao gồm:**

- Chọn vùng và thanh thao tác (KB-5, tiêu chí 1; trạng thái `tool-select`): T-062 (tách khỏi ticket này ngày 2026-12-11 theo rà soát của plan T-025 phiên bản 1, PR #97). Công cụ chọn vùng vẫn báo "Coming soon" tới T-062.
- Thước và vẽ đối xứng (KB-5, tiêu chí 5, 6): T-026.

## Rủi ro sơ bộ

Không chạm điểm chặn nếu phông "Marker" nằm ở `:feature:editor`; đặt phông ở `:core:designsystem` thì chạm điểm chặn 7 (module core). Lần đầu vẽ chữ bằng phông tài nguyên vào ảnh của layer và ô nhập chữ trên bảng đáy (tiêu chí E).

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
