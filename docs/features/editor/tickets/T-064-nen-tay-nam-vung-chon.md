---
id: T-064
title: Nền tay nắm vùng chọn theo token canvas
feature: editor
spec: features/editor/spec.md
scenarios: [KB-5]
owner: Nhật
status: on-staging
risk: low
size: S
depends_on: [T-062]
sprint:
plan: features/editor/plans/T-064-nen-tay-nam-vung-chon.md
auto_run:
created: 2026-12-19
---

# T-064: NỀN TAY NẮM VÙNG CHỌN THEO TOKEN CANVAS

## Mô tả

Điểm nên sửa của rà soát độc lập T-062 (PR #110) chưa sửa vì trái chữ "nền trắng" của plan T-062; báo cáo phiên RUN-20261212-01, mục Cần người kiểm tra, dòng đầu. `EditorCanvas.kt` vẽ nền bốn tay nắm của vùng chọn bằng `android.graphics.Color.WHITE` viết cứng; thiết kế (`design/context/EditorScreen_tool-select_dark.md` và bản sáng, dòng "Handle") dùng token `canvas`: #FFFFFF ở giao diện sáng, #FAFAF7 ở giao diện tối. Anh Nhật đồng ý làm thành ticket trong đợt 20261219-01. Sau khi xong, tay nắm ở giao diện tối có nền #FAFAF7 như thiết kế; giao diện sáng không đổi.

Thuộc KB-5, tiêu chí 1 (chọn vùng): phần khung và tay nắm của vùng chọn.

## Phạm vi

- Nền tay nắm vùng chọn lấy từ `AppTheme.colors.canvas` của `:core:designsystem`, không viết cứng.
- Test đo màu nền tay nắm ở cả giao diện sáng và tối; ghi lại ảnh chuẩn `EditorScreen_tool-select_dark`.

**Không bao gồm:**

- Màu khung nét đứt, viền tay nắm, thanh thao tác (đã đúng thiết kế từ T-062).
- Màu giấy của canvas (theo nền dự án, không theo theme).

## Rủi ro sơ bộ

Không chạm điểm chặn. Một tệp code của `:feature:editor`, đổi màu một chi tiết vẽ; một câu khẳng định cũ ("trắng") viết lại theo ADR-0031.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
