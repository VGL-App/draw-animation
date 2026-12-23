---
id: T-067
title: Gói cọ nâng cao giữ mốc mở khi thưởng tới sau lúc rời màn vẽ
feature: editor
spec: features/editor/spec.md
scenarios: [KB-3]
owner: Nhật
status: on-staging
risk: medium
size: S
depends_on: [T-023]
sprint:
plan: features/editor/plans/T-067-goi-co-mat-moc.md
auto_run:
created: 2026-12-22
---

# T-067: GÓI CỌ NÂNG CAO GIỮ MỐC MỞ KHI THƯỞNG TỚI SAU LÚC RỜI MÀN VẼ

## Mô tả

Nguồn: phản hồi `features/editor/feedback/FB-20261222-01-goi-co-mat-moc-khi-roi-man.md` (lỗi so với spec, từ câu hỏi 9 của plan T-034). Người dùng bấm "Watch ad" của gói cọ nâng cao, đóng hộp thoại trong lúc chờ quảng cáo rồi rời màn vẽ. Quảng cáo vẫn hiện và thưởng vẫn tới, nhưng `EditorViewModel.onProBrushesGranted` ghi mốc 24 giờ trên `viewModelScope` đã hủy, nên mốc không được lưu: xem hết quảng cáo mà cọ vẫn khóa.

Sau khi xong: thưởng tới sau lúc rời màn vẽ vẫn lưu mốc. Lần mở màn vẽ sau, hay màn vẽ đã mở lại trong lúc chờ, thấy 4 cọ mở trong 24 giờ kể từ lúc được thưởng. Thuộc KB-3, tiêu chí 3 và 7.

## Phạm vi

- `EditorViewModel.onProBrushesGranted`: ghi mốc trên `workScope` (scope không bị hủy khi rời màn, đã dùng cho lưu nét và chép âm thanh), không trên `viewModelScope`.
- Unit test trong `EditorProBrushesTest` với ViewModel nằm trong `ViewModelStore`, và chỗ giữ lần ghi mốc của `FakeEditorRepository`.

**Không bao gồm:**

- Gói hiệu ứng âm thanh (T-034): plan T-034 tự ghi mốc trên `workScope`.
- `:core:ads` và cách lượt quảng cáo có thưởng chạy khi màn đã đóng.
- Chọn sẵn cọ vừa chạm khi thưởng tới sau lúc rời màn (plan T-067, câu hỏi 1).

## Rủi ro sơ bộ

Không chạm điểm chặn: không đổi vị trí, định dạng hay nhịp quảng cáo, không đổi sự kiện, không đổi khóa DataStore. Chỉ một hàm của `EditorViewModel.kt`, file mà T-034 và T-035 cũng sửa.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
