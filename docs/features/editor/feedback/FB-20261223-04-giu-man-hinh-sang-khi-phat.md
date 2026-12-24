---
id: FB-20261223-04
title: Giữ màn hình sáng khi đang phát thử
reporter: AI (phiên thử TS-20261223-02)
source: staging
build: 0.1.0-staging.19
feature: editor
ticket: T-035
severity: gop-y
status: triaged
created: 2026-12-23
---

# FB-20261223-04: GIỮ MÀN HÌNH SÁNG KHI ĐANG PHÁT THỬ

## Điều đã xảy ra

App không giữ màn hình sáng khi phát lặp. `keepScreenOn` chỉ dùng khi ghi âm (`EditorSoundSheet.kt`), và khi đang phát hệ thống không ghi yêu cầu giữ sáng nào của app. Máy thử đặt tắt màn hình sau 10 phút nên chưa thấy màn hình tắt trong phiên này. Báo cáo RUN-20261222-01 (mục Đề xuất cho đợt sau) đã nêu điều này nhưng chưa có phản hồi hay ticket.

## Các bước làm lại

1. Đặt thời gian tắt màn hình 30 giây.
2. Mở một dự án, bật "Loop", bấm phát, không chạm máy.

## Mong đợi

Spec không nói tới. Đang xem hoạt hình lặp thì màn hình nên sáng tới khi dừng.

## Ảnh chụp, video

Không có. Bằng chứng là log trong [báo cáo TS-20261223-02](../../../test-sessions/TS-20261223-02.md).

## Thiết bị

- Máy: Xiaomi 23021RAAEG (Redmi Note 12)
- Phiên bản Android: 15 (API 35)
- Ngôn ngữ, chế độ tối: tiếng Việt, sáng

## Phân loại

<!-- AI đề xuất, chủ feature quyết định. -->

- **Loại:** góp ý mới
- **Xử lý:** gộp vào T-068. Nhật đồng ý trong phiên ngày 2026-12-24 ("Đồng ý thực hiện tiếp theo đề xuất của AI.")
- **Lý do:** Sửa nhỏ, có thể gộp cùng FB-20261223-01 và FB-20261223-03 thành một ticket.
- **Liên kết:** ticket `features/editor/tickets/T-068-phat-thu-muot-khi-nhieu-am.md`
