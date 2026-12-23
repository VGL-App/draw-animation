---
id: T-055
title: Chọn và đưa file âm thanh CC0 lên R2 staging
feature: editor
spec: features/editor/spec.md
scenarios: [KB-13, KB-14]
owner: Nhật
status: on-staging
risk: medium
size: M
depends_on: []
sprint:
plan:
auto_run: false
created: 2026-11-22
---

# T-055: CHỌN VÀ ĐƯA FILE ÂM THANH CC0 LÊN R2 STAGING

## Mô tả

Nhóm chọn hiệu ứng âm thanh CC0 cho bộ cơ bản (khoảng 10, dưới 2 MB), gói "Cartoon" (24 âm) và "Ambience" (16 âm), ghi nguồn và giấy phép, đưa lên R2 staging theo đường dẫn của T-033, T-034 (editor câu 14).

## Phạm vi

- Danh sách file kèm nguồn và giấy phép CC0, ghi trong `docs/features/editor/`.
- Đưa file lên R2 staging (người làm).

**Không bao gồm:**

- Không có.

## Luật đưa tệp lên R2

Theo plan T-033 (mục 6) và T-034 (mục 6), vì app giữ mãi tệp đã tải (`RemoteAssets`): chỉ mục sai luật thì bộ hay gói hỏng trên máy đã tải tới khi có bản app đọc `v2/`.

- Thư mục: `sounds/basic/v1/`, `sounds/cartoon/v1/`, `sounds/ambience/v1/`. Không ghi đè tệp đã đưa; đổi nội dung thì dùng thư mục phiên bản mới.
- Đưa mọi tệp âm thanh trước, `index.json` sau cùng: app coi "có chỉ mục" là bộ hay gói dùng được, và với gói thì mời xem quảng cáo.
- Trước khi đưa `index.json`: mọi tệp nó liệt kê trả `200`; mỗi tệp không quá 1 MiB và 10 giây; bộ cơ bản dưới 2 MB, mỗi gói dưới 5 MB; chỉ mục đúng luật của plan T-033, mục 3.1 (`BasicEffectsFormat`): `formatVersion` bằng 1; `sounds[]` tối đa 30 hiệu ứng; `id` chữ thường, số, gạch nối, tối đa 40 ký tự, không trùng; `title` không trống, tối đa 40 ký tự; `file` đúng bằng `<id>.<đuôi>`, đuôi `[a-z0-9]{1,5}`; `durationMillis` từ 1 tới 10 000. Cách kiểm trước khi đưa (plan T-033, mục 6): commit chỉ mục vào repo kèm một test giải mã nó bằng `BasicEffectsFormat`.
- Đưa đủ cả hai gói: thiếu một gói thì app không mời xem quảng cáo. "Cartoon" 24 âm, "Ambience" 16 âm, đúng số ghi trên dòng gói.
- Sau khi tệp đã có trên R2 staging: bỏ chú thích các dòng tương ứng ở `docs/ops/required-assets.txt` (T-033 để sẵn dòng của bộ cơ bản; dòng của hai gói có sau khi T-034 merge) và chạy `scripts/setup-check.sh`.
- Tới khi việc này xong, KB-13 phần hiệu ứng và KB-14 tiêu chí 2, 3 không nghiệm thu được trên staging (chạm "Effects" hay gói chỉ thấy dòng lỗi). Không phát hành production bản có T-033, T-034 trước khi việc này xong: tắt `is_show_editor_rw_sounds` không giấu được gói.

## Rủi ro sơ bộ

Việc của người, phiên tự chạy không làm.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
