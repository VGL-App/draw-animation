---
id: T-065
title: Kịch bản emulator của layer theo cấu hình staging
feature: editor
spec: features/editor/spec.md
scenarios: [KB-6, KB-7]
owner: Nhật
status: on-staging
risk: low
size: S
depends_on: [T-028]
sprint:
plan: features/editor/plans/T-065-kich-ban-layer-staging.md
auto_run:
created: 2026-12-20
---

# T-065: KỊCH BẢN EMULATOR CỦA LAYER THEO CẤU HÌNH STAGING

## Mô tả

Nguồn: phản hồi `features/editor/feedback/FB-20261219-01-kich-ban-layer-gia-dinh-khoa-tat.md` (mức `nang`) và báo cáo `runs/RUN-20261219-01.md`, mục Kiểm thử trên máy ảo. Kịch bản `app/src/deviceScenarios/T-025-hinh-va-chu.txt` lỗi ở bước 49 `expect str=editor_layers_free_short`: phần của T-028 giả định khóa `is_show_editor_rw_layer` tắt, còn bản staging bật mọi vị trí quảng cáo (`StagingRemoteValuesModule.everyAdPlacementEnabled`, ADR-0045). App đúng spec: bảng "Layers" hiện câu đầy đủ `editor_layers_free`. Vì tệp dừng ở bước 49, các bước sau đó (thêm tới layer 6 của T-028, chọn vùng của T-062, bảng onion skin của T-029) chưa được kiểm trên emulator.

Sau khi xong, `device-session` chạy hết tệp này: bảng "Layers" có câu đầy đủ, thêm tới "5 / 5", thêm lần nữa thì hộp thoại rewarded của `:core:ads` hiện, "No, thanks" đóng nó và dự án giữ 5 layer; rồi các bước của T-062 và T-029 chạy như trước.

Thuộc KB-6, tiêu chí 1 và 2 (dòng 5 layer miễn phí, thêm layer), và KB-7, tiêu chí 1 và 2 (lời mời trong hộp thoại rewarded, "No, thanks" giữ 5 layer), phần kiểm trên emulator.

## Phạm vi

- Viết lại phần T-028 của `app/src/deviceScenarios/T-025-hinh-va-chu.txt` theo staging: câu đầy đủ, hộp thoại rewarded, "No, thanks"; sửa dòng `criterion:` và `timeout:`.
- Không xem quảng cáo trong kịch bản.

**Không bao gồm:**

- Code của app: app đúng spec, không đổi.
- Đường "khóa tắt thì mở ngay layer 6": đã có test JVM `EditorRouteTest.addSixth_noAdsController_unlocksSixOfTen`.
- Đường "xem quảng cáo thì mở layer 6 tới 10": test JVM của T-028 với cổng giả; quảng cáo thật kiểm tay trên bản staging.

## Rủi ro sơ bộ

Không chạm điểm chặn. Chỉ một tệp kịch bản emulator, không có code Kotlin; tệp chỉ chạy được ở `device-session` sau merge.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
