---
id: FB-20261225-02
title: Nhập video dài 10 giây mất 42 giây
reporter: AI (thử trên máy thật, TS-20261225-01)
source: staging
build: 0.1.0-staging.22
feature: editor
ticket: T-036
severity: gop-y
status: triaged
created: 2026-12-25
---

# FB-20261225-02: NHẬP VIDEO DÀI 10 GIÂY MẤT 42 GIÂY

## Điều đã xảy ra

Nhập một video dọc 1080p, 12 giây, 30 khung mỗi giây vào dự án 12 fps: 120 khung mất 42,3 giây, khoảng 0,35 giây mỗi khung. Có tiến độ, hủy được, đóng bảng thì vẫn chạy nền, app không treo.

## Các bước làm lại

1. Dự án 12 fps. Menu "Công cụ khác", "Nhập ảnh hoặc video", chọn video 1080p dài hơn 10 giây.
2. Đo từ log "Reference: import" tới "Reference: added".

## Mong đợi

Plan T-036, câu 6 ở mục 8: quá 30 giây thì mở ticket giải mã tuần tự bằng `MediaCodec`.

## Ảnh chụp, video

Không có.

## Thiết bị

- Máy: Xiaomi 23021RAAEG (Redmi Note 12)
- Phiên bản Android: 15 (API 35)
- Ngôn ngữ, chế độ tối: tiếng Việt, chế độ sáng

## Phân loại

<!-- AI đề xuất, chủ feature quyết định. -->

- **Loại:** góp ý về hiệu năng
- **Xử lý:** T-069, để ở hàng chờ, không chặn phát hành. Nhật đồng ý trong phiên ngày 2026-12-25 ("Đồng ý triển khai tiếp theo các đề xuất của AI.")
- **Lý do:** Có thể vì `MediaMetadataRetriever` giải mã lại từ khung gốc cho mỗi khung cần lấy. Video đo do AI tạo theo kiểu máy quay điện thoại; chưa đo bằng video quay thật.
- **Liên kết:** ticket `features/editor/tickets/T-069-nhap-video-nhanh-hon.md`
