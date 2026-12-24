---
id: FB-20261223-01
title: Phát thử khựng ở mỗi lần vòng lại khi dự án có nhiều âm thanh
reporter: AI (phiên thử TS-20261223-02)
source: staging
build: 0.1.0-staging.19
feature: editor
ticket: T-035
severity: nang
status: triaged
created: 2026-12-23
---

# FB-20261223-01: PHÁT THỬ KHỰNG Ở MỖI LẦN VÒNG LẠI KHI DỰ ÁN CÓ NHIỀU ÂM THANH

## Điều đã xảy ra

Dự án 48 khung, một layer, 12 fps, có 8 âm thanh. Phát trong một vòng thì mọi khung đúng nhịp; phát nhiều vòng thì mỗi lần vòng lại khung 1 có 3 tới 6 khung trễ hay bị bỏ qua (khoảng 0,25 tới 0,5 giây):

| Lượt phát | Số lần vòng lại | Đúng nhịp / đến hạn | Tỷ lệ |
| --- | --- | --- | --- |
| Từ khung 1, dừng ở khung 40 | 0 | 40/40 | 100% |
| Từ khung 40 | 1 | 30/30 | 100% |
| Người thử phát rồi rời màn | 1 | 54/60 | 90% |
| 24 giây | 6 | 264/288 | 91,7% |
| 16 giây | 4 | 180/192 | 93,8% |

Lượt có một lần vòng lại mà vẫn 30/30 bắt đầu từ khung 40, nên trước lúc vòng lại ít âm đã phát. Cùng dự án khi có 4 âm, chỉ một âm ở khung 1: 109/110 (2 lần vòng lại) và 171/171 (4 lần). Hai dự án 200 khung × 5 layer không có âm: 100%.

Log hệ thống của lần vòng lại lúc 21:43:55 (đo ở phía dịch vụ âm thanh):

- Dừng và tua cả 8 bộ phát (`stopAll`): khoảng 13 ms, từ `.118` tới `.131`.
- Phát lại 5 âm đặt ở khung 1 (`play`): khoảng 240 ms, từ `.143` tới `.383`, có hai quãng chờ hơn 100 ms. Lúc mới bấm phát, cũng 5 âm này chỉ mất khoảng 13 ms.

Nguyên nhân có thể (giả thuyết, đã bị số đo ngày 2026-12-24 bác, xem mục 4.1 của plan T-068): lệnh `seekTo(0)` mà `AndroidSoundPlayer.stopAll()` vừa gửi còn chạy dở, nên `seekTo` và `start` trong `AndroidSoundPlayer.play()` ngay sau đó phải chờ, và chúng chạy trên luồng chính. 240 ms chỉ ứng với khoảng 3 khung, trong khi lượt đó mất 6 khung, nên phần còn lại chưa giải thích được.

## Các bước làm lại

1. Mở một dự án khoảng 48 khung, thêm khoảng 8 âm (nhạc, giọng, hiệu ứng, một âm dài như mưa 8 giây).
2. Bật "Loop", bấm phát, để chạy ít nhất 4 vòng rồi bấm dừng.
3. Xem dòng log "Play: stopped frames=<n> onTime=<m>".

## Mong đợi

KB-10: phát mượt, ít nhất 95% khung đúng nhịp. Tiêu chí này đo trên dự án 200 khung × 5 layer (đạt), nên dự án có nhiều âm chưa được nêu riêng; nhưng người dùng thấy khựng ở mỗi vòng, và âm của vòng mới cũng vào trễ.

## Ảnh chụp, video

Không có. Bằng chứng là log trong [báo cáo TS-20261223-02](../../../test-sessions/TS-20261223-02.md).

## Thiết bị

- Máy: Xiaomi 23021RAAEG (Redmi Note 12)
- Phiên bản Android: 15 (API 35)
- Ngôn ngữ, chế độ tối: tiếng Việt, sáng

## Phân loại

<!-- AI đề xuất, chủ feature quyết định. -->

- **Loại:** lỗi so với spec (KB-10)
- **Xử lý:** gộp vào T-068. Nhật đồng ý trong phiên ngày 2026-12-24 ("Đồng ý thực hiện tiếp theo đề xuất của AI.")
- **Lý do:** Hoạt hình ngắn, lặp, có nhiều hiệu ứng là cách dùng thường gặp. Hướng sửa: đưa `play` và `start` của `MediaPlayer` ra khỏi luồng chính, hoặc không gửi `seekTo` hai lần liền cho âm phát lại ngay. Đo lại trên máy trước khi chọn.
- **Liên kết:** ticket `features/editor/tickets/T-068-phat-thu-muot-khi-nhieu-am.md`
