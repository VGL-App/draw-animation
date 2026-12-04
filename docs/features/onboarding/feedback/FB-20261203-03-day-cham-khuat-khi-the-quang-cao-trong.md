---
id: FB-20261203-03
title: Màn nhỏ, thẻ quảng cáo trống: dãy chấm của trang 4 bị khuất dù bên dưới còn chỗ trống
reporter: AI (phiên RUN-20261203-03)
source: staging              # staging | nghiem-thu | store | crash
build: 0.1.0-staging (bản build của `device-session` lần chạy 47182734348, commit a56d054)
feature: onboarding
ticket: T-058                # nếu biết
severity: nhe                # chan | nang | nhe | gop-y
status: planned                  # new | triaged | planned | fixed | wontfix
created: 2026-12-03
---

# FB-20261203-03: DÃY CHẤM CỦA TRANG 4 BỊ KHUẤT KHI THẺ QUẢNG CÁO TRỐNG

## Điều đã xảy ra

Trên emulator 320 × 640 dp của `device-session` (thư mục phiên `TS-20261203-03`), ảnh `onboarding_page4.png` của kịch bản `T-015-onboarding.txt` cho thấy trang 4 có mô tả ba dòng và không thấy dãy chấm; ảnh trang 1 (mô tả hai dòng) có dãy chấm ngay dưới mô tả. Giữa mô tả và nút "Start drawing" là một khoảng trống lớn: vị trí quảng cáo được phép nên màn giữ chỗ cho thẻ, nhưng quảng cáo thử không tải được nên chỗ đó trống.

Kết luận từ ảnh: dãy chấm của trang 4 không hiện trong vùng nhìn thấy. Giả thuyết (đọc code, chưa đo trên máy): vùng trang chỉ cao bằng phần phía trên chỗ giữ cho thẻ, mô tả ba dòng đẩy dãy chấm xuống dưới mép vùng đó, phải cuộn mới thấy. Rà soát độc lập của T-015 đã ghi cùng hiện tượng ở ảnh chuẩn `OnboardingScreen_page-2_small` và `OnboardingScreen_page-4_fontscale2_small`.

Không trái tiêu chí nào: KB-6 cho phép cuộn ở màn nhỏ, và kịch bản đạt. Đây là điểm về trải nghiệm: người dùng thấy khoảng trống lớn mà dãy chấm lại khuất, không có dấu hiệu cuộn được.

## Các bước làm lại

1. Cài bản staging lên máy 320 × 640 dp (hay 360 × 640 dp), mở app lần đầu, từ chối hay chưa có quảng cáo.
2. Bấm "Next" ba lần tới trang 4.

## Mong đợi

Dãy chấm hiện ở mọi trang khi còn chỗ trống trên màn (đề xuất, không phải tiêu chí của spec).

## Ảnh chụp, video

- `FB-20261203-03-1.png`: `onboarding_page4.png` của kịch bản.

## Thiết bị

- Máy: Google sdk_gphone64_x86_64 (emulator của CI), 320 × 640 dp
- Phiên bản Android: 14 (API 34)
- Ngôn ngữ, chế độ tối: tiếng Anh, sáng

## Phân loại

<!-- Chủ feature điền, có thể nhờ AI đề xuất. -->

- **Loại:** thay đổi yêu cầu nhỏ (KB-6)
- **Xử lý:** T-058, đợt 20261204-01
- **Lý do:** chữ bị khuất ở lần mở đầu trên màn nhỏ
- **Liên kết:** plan `docs/features/onboarding/plans/T-015-onboarding.md`, báo cáo phiên `docs/runs/RUN-20261203-03.md`
