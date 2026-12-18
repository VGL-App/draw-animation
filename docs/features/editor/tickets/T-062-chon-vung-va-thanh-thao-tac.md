---
id: T-062
title: Chọn vùng và thanh thao tác
feature: editor
spec: features/editor/spec.md
scenarios: [KB-5, KB-11]
owner: Nhật
status: on-staging
risk: high
size: M
depends_on: [T-021, T-025]
sprint:
plan: features/editor/plans/T-062-chon-vung-va-thanh-thao-tac.md
auto_run:
created: 2026-12-11
---

# T-062: CHỌN VÙNG VÀ THANH THAO TÁC

## Mô tả

Phần chọn vùng của KB-5, tách từ T-025: chọn công cụ chọn vùng và khoanh một vùng của layer đang vẽ; thanh thao tác nổi hiện với di chuyển, đổi cỡ, xoay, lật, chép, xóa; mỗi thao tác chỉ đổi phần trong vùng chọn và là một bước hoàn tác.

## Phạm vi

- Trạng thái `tool-select`; công cụ chọn vùng hết "Coming soon".
- Tiêu chí của KB-5 thuộc ticket này: 1 (khoanh vùng, thanh thao tác, mỗi thao tác chỉ đổi phần trong vùng chọn). Cùng với KB-11, tiêu chí 1 (hoàn tác bỏ cả biến đổi vùng chọn): plan của ticket này có test cho phần đó thì thêm KB-11 vào `scenarios`.
- Plan phải trả lời điểm chặn của rà soát plan T-025 phiên bản 1 (PR #97, mục 8): vùng nổi sống ở đâu để bước hoàn tác đọc và ghi được; hoàn tác, làm lại khi vùng nổi đang mở và sau khi đã thả; lưu theo giờ khi đang có vùng nổi không ghi ô có lỗ.
- Dùng lại bước hoàn tác theo ảnh trước, ảnh sau của một khung chữ nhật mà T-025 thêm.

**Không bao gồm:**

- Hình và chữ: T-025.

## Rủi ro sơ bộ

Không chạm điểm chặn. Kỹ thuật mới (nhấc điểm ảnh theo đường khoanh, vẽ lại qua phép biến đổi) và mô hình hoàn tác của vùng nổi chen vào đổi khung, Back, lưu (tiêu chí D, E).

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
