---
id: FB-20261223-05
title: Thẻ mời "All effect packs" bị bóp hẹp trên màn 320 dp
reporter: AI (device-session của RUN-20261223-01, TS-20261223-03)
source: staging
build: main 290e08b
feature: editor
ticket: T-034
severity: gop-y
status: new
created: 2026-12-23
---

# FB-20261223-05: THẺ MỜI "ALL EFFECT PACKS" BỊ BÓP HẸP TRÊN MÀN 320 DP

## Điều đã xảy ra

Trên emulator của `device-session`, màn rộng 320 dp, chạm một gói hiệu ứng còn khóa thì thẻ mời xem quảng cáo hiện. Cột chữ của thẻ chỉ rộng bằng một, hai từ, vì nút "Watch ad" và biểu tượng khóa chiếm phần lớn bề ngang. Dòng giải thích xuống khoảng mười dòng, thẻ cao hơn một phần ba màn hình. Chữ vẫn đọc được đủ, nút vẫn bấm được.

## Các bước làm lại

1. Dùng máy hay emulator có màn rộng 320 dp.
2. Mở menu "thêm", "Sound", chạm gói "Cartoon" khi gói còn khóa.

## Mong đợi

Trên màn hẹp, nút xuống dưới phần chữ, hoặc phần chữ rộng hơn. Spec chỉ cam kết màn 360 × 640.

## Ảnh chụp, video

Ảnh `scenarios/T-024-to-mau/packs-tapped.png` trong artifact `device-session` của lần chạy 51378352220.

## Thiết bị

- Máy: emulator của `device-session.yml`, màn rộng 320 dp

## Phân loại

<!-- AI đề xuất, chủ feature quyết định. -->

- **Loại:** góp ý mới (AI đề xuất), vì spec chỉ ghi màn 360 dp
- **Xử lý:** chờ chủ feature phân loại
- **Lý do:** cùng loại với FB-20261211-01 (chip "Arrow" bị cắt trên màn 320 dp). Nên xử lý chung nếu nhóm muốn hỗ trợ màn hẹp.
- **Liên kết:** T-034
