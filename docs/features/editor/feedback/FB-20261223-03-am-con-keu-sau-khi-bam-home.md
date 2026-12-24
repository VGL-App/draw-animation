---
id: FB-20261223-03
title: Âm thanh còn kêu khoảng 1,5 giây sau khi bấm Home lúc đang phát
reporter: AI (phiên thử TS-20261223-02)
source: staging
build: 0.1.0-staging.19
feature: editor
ticket: T-035
severity: nhe
status: triaged
created: 2026-12-23
---

# FB-20261223-03: ÂM THANH CÒN KÊU KHOẢNG 1,5 GIÂY SAU KHI BẤM HOME LÚC ĐANG PHÁT

## Điều đã xảy ra

Đang phát thử, bấm Home lúc 21:32:15.38 thì tới 21:32:16.91 việc phát mới dừng. Một giây sau khi bấm, hệ thống vẫn ghi hai luồng âm của app đang chạy. Sau đó không còn luồng nào.

`EditorRoute` dừng phát ở `Lifecycle.Event.ON_STOP`. Trên máy này `ON_PAUSE` tới ngay (21:32:15.57), còn `ON_STOP` chờ hết hiệu ứng về màn hình chính.

## Các bước làm lại

1. Mở dự án có nhạc, bấm phát.
2. Bấm Home trong lúc nhạc đang kêu, nghe thời gian tới lúc im.

## Mong đợi

Bước máy thật của plan T-035 (KB-10, tiêu chí 4): ra màn hình chính khi đang phát thì im. App có im, nhưng trễ.

## Ảnh chụp, video

Không có. Bằng chứng là log trong [báo cáo TS-20261223-02](../../../test-sessions/TS-20261223-02.md).

## Thiết bị

- Máy: Xiaomi 23021RAAEG (Redmi Note 12)
- Phiên bản Android: 15 (API 35)
- Ngôn ngữ, chế độ tối: tiếng Việt, sáng

## Phân loại

<!-- AI đề xuất, chủ feature quyết định. -->

- **Loại:** lỗi so với spec (mức nhẹ)
- **Xử lý:** gộp vào T-068. Nhật đồng ý trong phiên ngày 2026-12-24 ("Đồng ý thực hiện tiếp theo đề xuất của AI.")
- **Lý do:** Dừng phát ở `ON_PAUSE` thì im ngay. Cần xem trường hợp nhiều cửa sổ: app vẫn hiện trên màn khi `ON_PAUSE`.
- **Liên kết:** ticket `features/editor/tickets/T-068-phat-thu-muot-khi-nhieu-am.md`
