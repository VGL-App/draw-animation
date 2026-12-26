---
id: FB-20261225-01
title: Bấm phát ở công cụ camera thì cảnh về gốc 0,42 giây
reporter: AI (thử trên máy thật, TS-20261225-01)
source: staging
build: 0.1.0-staging.22
feature: editor
ticket: T-037
severity: nhe
status: fixed
created: 2026-12-25
---

# FB-20261225-01: BẤM PHÁT Ở CÔNG CỤ CAMERA THÌ CẢNH VỀ GỐC 0,42 GIÂY

## Điều đã xảy ra

Đang ở công cụ camera, khung 7 được phóng 203% và xoay 89°. Bấm phát thì canvas hiện cảnh ở 100%, không xoay trong 0,42 giây, rồi mới hiện khung 7 theo camera và chạy tiếp. Dự án có 8 âm.

## Các bước làm lại

1. Dự án có vài âm. Chọn công cụ camera, phóng và xoay cảnh ở một khung.
2. Bấm phát, nhìn canvas ngay sau khi bấm.

## Mong đợi

Cảnh giữ nguyên camera của khung đang mở cho tới khi khung phát đầu tiên hiện.

## Ảnh chụp, video

Không đưa vào repo. Mốc thời gian ở P-1 của [TS-20261225-01](../../../test-sessions/TS-20261225-01.md).

## Thiết bị

- Máy: Xiaomi 23021RAAEG (Redmi Note 12)
- Phiên bản Android: 15 (API 35)
- Ngôn ngữ, chế độ tối: tiếng Việt, chế độ sáng

## Phân loại

<!-- AI đề xuất, chủ feature quyết định. -->

- **Loại:** lỗi so với spec (KB-15), mức nhẹ
- **Xử lý:** T-070, đường làm nhanh. Nhật đồng ý trong phiên ngày 2026-12-25 ("Đồng ý triển khai tiếp theo các đề xuất của AI."). Đề xuất sửa: chưa có khung phát nào và công cụ là camera thì giữ camera của khung đang mở; viết lại một câu của `EditorCameraTest.playback_getsTheKeys`.
- **Lý do:** Mục 3.1 của plan T-037 ghi "gốc khi phát", nên phiên tự chạy không tự sửa. Trên máy thật nháy thấy rõ bằng mắt.
- **Liên kết:** ticket `features/editor/tickets/T-070-camera-khi-bam-phat.md`
- **Kiểm lại:** 2026-12-26, bản 0.1.0-staging.23, cùng máy: không còn lỗi (nhật ký plan T-070).
