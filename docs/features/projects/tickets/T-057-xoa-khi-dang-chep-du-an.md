---
id: T-057
title: Không mất khung khi xóa dự án đang được nhân bản hay sao lưu
feature: projects
spec: features/projects/spec.md
scenarios: [KB-6, KB-8]
owner: Nhật
status: on-staging
risk: high
size: S
depends_on: [T-002, T-003, T-013]
sprint:
plan: features/projects/plans/T-057-xoa-khi-dang-chep-du-an.md
auto_run:
created: 2026-12-03
---

# T-057: KHÔNG MẤT KHUNG KHI XÓA DỰ ÁN ĐANG ĐƯỢC NHÂN BẢN HAY SAO LƯU

## Mô tả

Kho dự án cho xóa một dự án khi đang chép nó. Bản sao hay file sao lưu khi đó thiếu khung mà app vẫn báo xong. Sau ticket này, không xóa được dự án đang nhân bản; sao lưu một dự án vừa bị xóa thì báo lỗi.

## Phạm vi

- `:feature:projects`: mục "Delete" tắt với dự án đang nhân bản, như khi đang sao lưu.
- `:core:project`: `delete` chờ khóa của dự án; `ProjectBackup` báo lỗi khi dự án bị xóa giữa lúc ghi (FB-20261203-01 và ghi chú của danh sách RUN-20261203-01).

**Không bao gồm:**

- Sửa hình trong lúc đang nhân bản hay sao lưu: màn vẽ chưa có, để plan của màn vẽ (T-018 trở đi) xét.

## Rủi ro sơ bộ

Sửa module core (điểm chặn 7).

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
