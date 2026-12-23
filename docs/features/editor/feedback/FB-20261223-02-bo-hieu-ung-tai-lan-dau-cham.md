---
id: FB-20261223-02
title: Bộ hiệu ứng âm thanh tải lần đầu mất khoảng 9 tới 10 giây
reporter: AI (phiên thử TS-20261223-02)
source: staging
build: 0.1.0-staging.19
feature: editor
ticket: T-033
severity: gop-y
status: new
created: 2026-12-23
---

# FB-20261223-02: BỘ HIỆU ỨNG ÂM THANH TẢI LẦN ĐẦU MẤT 9 TỚI 10 GIÂY

## Điều đã xảy ra

Lần đầu mở, trên Wi-Fi, vòng chờ quay lâu trước khi danh sách hiện:

- Bộ cơ bản, 10 âm: 8,6 giây từ lúc chạm "Hiệu ứng".
- Gói "Hoạt hình", 24 âm: 9,4 giây từ lúc quảng cáo đóng (11,6 giây từ lúc được thưởng, là lúc bắt đầu tải). Đây là lúc người dùng vừa xem xong quảng cáo.
- Gói "Không gian", 16 âm: khoảng 10 giây từ lúc chạm (không có log của cú chạm, tính theo log chạm của hệ thống).

`DefaultSoundEffectLibrary` tải `index.json` rồi tải từng tệp một, và chỉ hiện danh sách khi đủ mọi tệp. Mạng chậm sẽ lâu hơn nhiều. Vòng chờ không cho biết đã tải được bao nhiêu.

## Các bước làm lại

1. Bản staging, máy chưa từng mở "Hiệu ứng", có Wi-Fi.
2. Mở một dự án, ⋯ > "Âm thanh" > "Hiệu ứng", đo tới khi danh sách hiện.

## Mong đợi

KB-13 và KB-14 không đặt giới hạn thời gian, nên đây là góp ý. Danh sách nên hiện trong vài giây.

## Ảnh chụp, video

Không có. Bằng chứng là log trong [báo cáo TS-20261223-02](../../../test-sessions/TS-20261223-02.md).

## Thiết bị

- Máy: Xiaomi 23021RAAEG (Redmi Note 12)
- Phiên bản Android: 15 (API 35)
- Ngôn ngữ, chế độ tối: tiếng Việt, sáng

## Phân loại

<!-- AI đề xuất, chủ feature quyết định. -->

- **Loại:** góp ý mới (AI đề xuất)
- **Xử lý:** chờ chủ feature phân loại
- **Lý do:** Hướng sửa: tải vài tệp cùng lúc, hoặc hiện danh sách ngay khi có `index.json` và chỉ tải tệp khi chạm.
- **Liên kết:** chưa có ticket
