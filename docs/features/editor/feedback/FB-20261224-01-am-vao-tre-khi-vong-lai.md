---
id: FB-20261224-01
title: Âm của vòng mới vào trễ tới khoảng 270 ms khi phát lặp có nhiều âm
reporter: AI (đo trên máy thật cho T-068)
source: staging
build: bản thử của T-068, cài riêng
feature: editor
ticket: T-035
severity: nhe
status: new
created: 2026-12-24
---

# FB-20261224-01: ÂM CỦA VÒNG MỚI VÀO TRỄ TỚI KHOẢNG 270 MS KHI PHÁT LẶP CÓ NHIỀU ÂM

## Điều đã xảy ra

Dự án 48 khung, 12 fps, 8 âm, trong đó 5 âm ở khung 1. Mỗi lần vòng lại, từ lúc dừng các âm cũ tới khi âm cuối của khung 1 bắt đầu mất 30 tới 266 ms (11 lần vòng lại, code của T-068), trước T-068 là 44 tới 253 ms (10 lần). T-068 làm cho hình không phải chờ, còn âm vẫn trễ.

Các quãng chờ dài nằm giữa lệnh `seekTo` và `start` của cùng một `MediaPlayer`, mỗi quãng khoảng 100 tới 200 ms. Chưa rõ nguyên nhân: bỏ lệnh tua về đầu lúc dừng thì vẫn còn.

Đo lại trên bản 0.1.0-staging.22 ngày 2026-12-25 ([TS-20261225-01](../../../test-sessions/TS-20261225-01.md)): 15 lần vòng lại, 44 tới 310 ms, 4 lần trên 200 ms.

## Các bước làm lại

1. Dự án khoảng 48 khung có 5 âm ở khung 1, một âm dài hơn cả vòng. Bật "Loop", phát ít nhất 5 vòng.
2. Xem log hệ thống `MediaPlayerService`: từ `pause` đầu tiên tới `start` của âm thứ năm ở mỗi lần vòng lại.

## Mong đợi

KB-10, tiêu chí 4: âm phát khớp với khung.

## Ảnh chụp, video

Không có. Số đo ở mục 4.1 của [plan T-068](../plans/T-068-phat-thu-muot.md).

## Thiết bị

- Máy: Xiaomi 23021RAAEG (Redmi Note 12)
- Phiên bản Android: 15 (API 35)

## Phân loại

<!-- AI đề xuất, chủ feature quyết định. -->

- **Loại:** lỗi so với spec (mức nhẹ) (AI đề xuất)
- **Xử lý:** chờ chủ feature phân loại
- **Lý do:** Chỉ ảnh hưởng khi xem thử, video xuất ra không đi qua đường phát này. Hướng tìm hiểu: `SoundPool` cho hiệu ứng ngắn, hoặc trộn sẵn âm của cả vòng thành một luồng. Chưa thử cách nào.
- **Liên kết:** chưa có ticket
