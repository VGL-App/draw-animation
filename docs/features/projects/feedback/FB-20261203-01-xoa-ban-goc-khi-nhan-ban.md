---
id: FB-20261203-01
title: Xóa dự án gốc trong lúc đang nhân bản có thể cho bản sao thiếu khung
reporter: AI (rà soát độc lập của RUN-20261203-01)
source: staging              # staging | nghiem-thu | store | crash
build: 0.1.0-staging.6 (6); tìm thấy khi đọc code, chưa làm lại trên máy
feature: projects
ticket: T-057                # nếu biết
severity: nang               # chan | nang | nhe | gop-y
status: planned              # new | triaged | planned | fixed | wontfix
created: 2026-12-03
---

# FB-20261203-01: XÓA DỰ ÁN GỐC TRONG LÚC ĐANG NHÂN BẢN CÓ THỂ CHO BẢN SAO THIẾU KHUNG

## Điều đã xảy ra

Tìm thấy khi đọc code ở `cd4f561`, chưa làm lại trên máy. `DefaultProjectRepository.duplicate` chép từng tệp của dự án gốc; tệp không còn thì bỏ qua (`store.readFile(...) ?: continue`) và vẫn báo thành công. `delete` không giữ khóa mà `duplicate` đang giữ, và `ProjectsViewModel.onDeleteConfirm` chỉ kiểm `busy`, không kiểm `duplicatingName`, nên người dùng xóa được dự án gốc giữa lúc nhân bản. Khi đó bản sao thiếu khung, còn bản gốc đã mất.

## Các bước làm lại

1. Tạo dự án lớn (nhiều khung, nhiều layer) để việc nhân bản kéo dài.
2. Nhấn giữ thẻ, chọn "Duplicate".
3. Ngay khi hiện "Duplicating…", nhấn giữ thẻ gốc, chọn "Delete" và xác nhận.
4. Mở bản sao khi nhân bản xong.

## Mong đợi

Bản sao đầy đủ, hoặc không xóa được dự án gốc tới khi nhân bản xong.

## Ảnh chụp, video

Không có.

## Thiết bị

- Chưa thử trên máy.

## Phân loại

<!-- Chủ feature điền, có thể nhờ AI đề xuất. -->

- **Loại:** lỗi so với spec (đề xuất của AI)
- **Xử lý:** sửa trong sprint này, bằng ticket mới T-057 ở `:feature:projects` và `:core:project` (không xóa được dự án đang nhân bản). Plan còn chờ duyệt
- **Lý do:** có thể mất bài của người dùng, dù cần bấm xóa đúng lúc đang nhân bản
- **Liên kết:** `features/projects/plans/T-057-xoa-khi-dang-chep-du-an.md`; `features/projects/plans/T-013-sao-luu-khoi-phuc.md` (cùng kiểu lỗi ở phần sao lưu)
