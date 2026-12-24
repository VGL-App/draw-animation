---
id: T-068
title: Phát thử không khựng khi lặp có nhiều âm, im ngay khi rời màn, giữ màn hình sáng
feature: editor
spec: features/editor/spec.md
scenarios: [KB-10]
owner: Nhật
status: on-staging
risk: medium
size: S
depends_on: [T-035]
sprint:
plan: features/editor/plans/T-068-phat-thu-muot.md
auto_run:
created: 2026-12-24
---

# T-068: PHÁT THỬ KHÔNG KHỰNG KHI LẶP CÓ NHIỀU ÂM, IM NGAY KHI RỜI MÀN, GIỮ MÀN HÌNH SÁNG

## Mô tả

Nguồn: phiên thử máy thật TS-20261223-02, phản hồi FB-20261223-01, FB-20261223-03 và FB-20261223-04. Dự án có 8 âm phát lặp thì mỗi lần quay về khung 1 trễ hay mất 3 tới 6 khung; bấm Home khi đang phát thì khoảng 1,5 giây sau mới im; app không giữ màn hình sáng khi đang phát.

Sau khi xong: hoạt hình lặp có nhiều âm chạy đều qua chỗ vòng lại, âm im ngay khi rời màn, và màn hình không tự tắt khi đang xem.

## Phạm vi

- `AndroidSoundPlayer`: các lời gọi phát, dừng, nhả `MediaPlayer` không chạy trên luồng chính, giữ đúng thứ tự; dừng không tua về đầu nữa.
- `EditorRoute`: dừng phát ở `ON_PAUSE`; giữ màn hình sáng khi đang phát.

**Không bao gồm:**

- Bộ hiệu ứng tải lần đầu chậm (FB-20261223-02) và thẻ mời hẹp trên màn 320 dp (FB-20261223-05): chưa phân loại.
- Độ trễ của chính âm thanh khi vòng lại (tới khoảng 270 ms, chưa rõ nguyên nhân): T-068 chỉ làm cho hình không phải chờ.
- Nhịp khung khi không có âm: đã đạt 100% trên máy thật.

## Rủi ro sơ bộ

Không chạm điểm chặn. Nhịp phát và âm thanh thật chỉ đo được trên máy thật. Sửa `EditorScreen.kt`, file mà T-037 cũng sửa.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
