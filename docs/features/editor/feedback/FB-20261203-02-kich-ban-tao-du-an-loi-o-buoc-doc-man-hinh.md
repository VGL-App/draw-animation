---
id: FB-20261203-02
title: Kịch bản emulator T-011 lỗi ở bước đọc màn hình, phần màn vẽ chưa được kiểm trên máy ảo
reporter: AI (phiên RUN-20261203-03)
source: staging              # staging | nghiem-thu | store | crash
build: 0.1.0-staging (bản build của `device-session` lần chạy 47182734348, commit a56d054)
feature: editor
ticket: T-018                # nếu biết
severity: nang               # chan | nang | nhe | gop-y
status: new                  # new | triaged | planned | fixed | wontfix
created: 2026-12-03
---

# FB-20261203-02: KỊCH BẢN EMULATOR T-011 LỖI Ở BƯỚC ĐỌC MÀN HÌNH

## Điều đã xảy ra

Ở `device-session` cuối phiên RUN-20261203-03 (thư mục phiên `TS-20261203-03`), tệp kịch bản `app/src/deviceScenarios/T-011-tao-du-an.txt` có kết quả `lỗi` ở bước 4 sau 22 giây. Các bước mới của T-018 trong tệp này (bấm "Create" thì mở màn vẽ, Back về danh sách, chạm thẻ mở lại màn vẽ, xoay máy) vì vậy không chạy: màn vẽ chưa được kiểm lần nào trên máy ảo.

Bằng chứng (`scenarios.txt`):

```text
plan T-011-tao-du-an.txt note step=3 t=14.6 hộp thoại đồng ý hiện muộn, đã từ chối (chạm 160,486)
plan T-011-tao-du-an.txt step=3 wait id=onboarding_screen | text="Continue to app" | desc="Continue to app" | id=loading_retry 60 ok
plan T-011-tao-du-an.txt step=4 tap_if id=loading_retry FAIL ERROR: null root node returned by UiTestAutomationBridge.
plan T-011-tao-du-an.txt result=lỗi seconds=22
```

Log của app trong tệp này (`app-log.txt`):

```text
12-03 19:31:52.551 I VGL.Loading: Loading started
12-03 19:32:02.551 I VGL.Loading: Loading finished in 9999 ms after 0 retries
12-03 19:32:02.607 I VGL.Onboarding: Pages shown
12-03 19:32:02.608 I VGL.Onboarding: Page 1 shown
```

Kết luận: thông báo lỗi là của lệnh `uiautomator dump` (không đọc được cây giao diện), không phải của app. Ảnh `fail.png` (FB-20261203-02-1.png) cho thấy app đang hiện đúng trang 1 của onboarding; không có crash hay ANR trong tệp (0 / 0). Bốn tệp kịch bản khác đi qua cùng các bước mở đầu này và đều đạt.

Giả thuyết (chưa kiểm): lần đọc màn hình rơi đúng lúc app chuyển từ Loading sang onboarding (log ghi chuyển lúc 19:32:02.6, bước 4 chạy khoảng giây thứ 20 của tệp), khi cửa sổ chưa có cây giao diện ổn định.

## Các bước làm lại

1. Chạy `device-session.yml` trên nhánh chính (Actions > device-session > Run workflow), hoặc trên máy dev: `scripts/device-session.sh start <tên>`, `scripts/device-session.sh scenarios --yes`, `scripts/device-session.sh stop`.
2. Xem dòng `T-011-tao-du-an.txt` trong bảng "Kịch bản theo plan" của `summary.md`.

## Mong đợi

Tệp `T-011-tao-du-an.txt` đạt: từ danh sách trống bấm "New animation" rồi "Create" thì mở màn vẽ; Back về danh sách có một dự án mới; chạm thẻ mở lại màn vẽ (tiêu chí của T-018 chạy được trên emulator).

## Ảnh chụp, video

- `FB-20261203-02-1.png`: `fail.png` của bước lỗi (app ở trang 1 của onboarding).

## Thiết bị

- Máy: Google sdk_gphone64_x86_64 (emulator của CI, không GPU)
- Phiên bản Android: 14 (API 34)
- Ngôn ngữ, chế độ tối: tiếng Anh, sáng

## Phân loại

<!-- Chủ feature điền, có thể nhờ AI đề xuất. -->

- **Loại:** <chủ feature điền; AI đề xuất: lỗi của trình chạy kịch bản, không phải lỗi so với spec>
- **Xử lý:** <AI đề xuất: chạy lại `device-session` một lần để có kết quả của các bước màn vẽ; lặp lại thì cho trình chạy thử lại lần đọc màn hình khi gặp "null root node" (script của dự án mẫu, đề xuất theo `docs/ops/from-app.md`)>
- **Lý do:** <...>
- **Liên kết:** plan `docs/features/editor/plans/T-018-man-ve-bo-cuc-mo-du-an.md`, báo cáo phiên `docs/runs/RUN-20261203-03.md`
