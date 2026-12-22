---
id: FB-20261220-01
title: Người dùng TalkBack không vào được chế độ chọn nhiều khung
reporter: AI (rà soát độc lập của T-030, RUN-20261220-01)
source: nghiem-thu
build: nhánh chính d90cbfd (PR #124)
feature: editor
ticket: T-030
severity: gop-y
status: triaged
created: 2026-12-20
---

# FB-20261220-01: NGƯỜI DÙNG TALKBACK KHÔNG VÀO ĐƯỢC CHẾ ĐỘ CHỌN NHIỀU KHUNG

## Điều đã xảy ra

Rà soát độc lập của T-030 (PR #124, ghi chú 1) thấy khung nhỏ trên dòng thời gian không có hành động ngữ nghĩa nhấn giữ. Chế độ chọn nhiều chỉ mở bằng cử chỉ nhấn giữ trong `pointerInput` của dải (`EditorTimelineSelection.kt`), nên TalkBack không đọc ra và không gọi được: người dùng trình đọc màn hình không chép, nhân bản, giữ hay xóa được nhiều khung.

## Các bước làm lại

1. Bật TalkBack, mở một dự án có vài khung.
2. Chọn một khung nhỏ trên dòng thời gian, mở menu hành động của TalkBack.
3. Không có hành động "nhấn giữ" hay "chọn nhiều"; chạm hai lần chỉ mở khung.

## Mong đợi

KB-9, tiêu chí 3 (nhấn giữ một khung thì vào chế độ chọn nhiều) làm được cả với TalkBack: khung nhỏ có hành động nhấn giữ (hay hành động riêng) vào chế độ chọn nhiều; khi đang chọn, chạm khung thì thêm hay bỏ khung đó. Spec không đòi riêng trợ năng, nên đây là góp ý mới.

## Ảnh chụp, video

Không có.

## Phân loại

Đề xuất của AI: góp ý mới (spec không có tiêu chí trợ năng). Anh Nhật đồng ý mở ticket trong phiên 2026-12-20 ("làm", đề xuất 4 sau RUN-20261220-01): T-066.
