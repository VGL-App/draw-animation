---
id: T-063
title: Tô trúng nét giữ mép mịn của nét
feature: editor
spec: features/editor/spec.md
scenarios: [KB-4]
owner: Nhật
status: on-staging
risk: low
size: S
depends_on: [T-024]
sprint:
plan: features/editor/plans/T-063-to-trung-net-giu-mep-min.md
auto_run:
created: 2026-12-11
---

# T-063: TÔ TRÚNG NÉT GIỮ MÉP MỊN CỦA NÉT

## Mô tả

Lỗi của công cụ tô (T-024): khi "Fill under lines" bật mà chạm trúng nét, các điểm ảnh nửa trong suốt ở mép mịn của nét thành điểm đặc, nên nét đổi màu nhưng dày thêm khoảng 1 px và mất mép mịn. Sau khi sửa, chạm trúng nét đổi màu nét mà giữ độ trong suốt của từng điểm ở mép, nét không dày thêm. Nguồn: ghi chú 1 của rà soát độc lập T-024 (PR #95), báo cáo `docs/runs/RUN-20261210-01.md`, mục Đề xuất cho đợt sau, mục 3.

## Phạm vi

- Tiêu chí của KB-4 liên quan: 3 ("Fill under lines" lấn dưới nét, không còn viền trắng); tô vào vùng giấy giữ nguyên như T-024.
- Test tái hiện lỗi trước khi sửa (nét "Pencil" có mép mịn, chạm vào giữa nét, "Fill under lines" bật): đếm điểm có alpha giữa 0 và 255 trước và sau khi tô, và bề dày nét.
- Hoàn tác vẫn trả nét đúng từng điểm ảnh.

**Không bao gồm:**

- Viền màu cũ khoảng 1 px khi tô lại vùng đã tô (câu hỏi 9 của plan T-024, hạn chế đã biết).

## Rủi ro sơ bộ

Không chạm điểm chặn. Sửa trong `drawing/FillStep.kt`, `drawing/GapFill.kt` của `:feature:editor`.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
