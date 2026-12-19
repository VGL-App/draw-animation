---
id: FB-20261219-01
title: Kịch bản emulator của T-028 giả định khóa editor_rw_layer tắt trên staging, nhưng staging bật mọi vị trí
reporter: AI (phiên tự chạy RUN-20261219-01)
source: staging
build: nhánh chính 0b07477 (device-session lần chạy 50476400266)
feature: editor
ticket: T-028
severity: nang
status: new
created: 2026-12-19
---

# FB-20261219-01: KỊCH BẢN EMULATOR CỦA T-028 GIẢ ĐỊNH KHÓA EDITOR_RW_LAYER TẮT TRÊN STAGING, NHƯNG STAGING BẬT MỌI VỊ TRÍ

## Điều đã xảy ra

Ở `device-session` cuối phiên RUN-20261219-01, kịch bản `app/src/deviceScenarios/T-025-hinh-va-chu.txt` lỗi ở bước 49: `expect str=editor_layers_free_short`, báo "không thấy phần tử".

Bảng "Layers" của dự án mới hiện dòng đầy đủ "5 layers are free. Layers 6 to 10 unlock for this project with one ad." (`editor_layers_free`), không hiện dòng ngắn "5 layers are free." (`editor_layers_free_short`).

Kết luận: app đúng, kịch bản sai.
- Bản staging bật mọi vị trí quảng cáo không dùng chung toàn app. `StagingRemoteValuesModule.everyAdPlacementEnabled()` trong `app/src/staging` đặt `is_show_<mã>` = `true` cho từng vị trí, theo ADR-0045, nên `is_show_editor_rw_layer` bật.
- Kịch bản vừa từ chối đồng ý, nhưng UMP vẫn cho quảng cáo không cá nhân hóa, nên cổng đồng ý mở.
- `rememberRewardedAdRequired(EDITOR_RW_LAYER)` vì vậy trả `true`. Dòng đầy đủ là đúng spec (KB-7; R-08: chỉ hứa "một quảng cáo" khi chạm sẽ hỏi quảng cáo).
- Chú thích của kịch bản ("placements are off by default and the staging Firebase config sets none") đã bỏ sót module staging này.

Hệ quả: tệp dừng ở bước 49, nên các bước sau không chạy. Phần chưa được kiểm trên emulator:
- thêm layer;
- mở layer 6 tới 10 (T-028);
- công cụ chọn vùng (T-062);
- bảng onion skin (T-029).

Không có crash hay ANR. Bảy tệp kịch bản khác đều đạt.

Bằng chứng:
- `summary.md` của TS-20261219-01, dòng `plan T-025-hinh-va-chu.txt step=49 expect str=editor_layers_free_short FAIL không thấy phần tử`.
- `scenarios/T-025-hinh-va-chu/fail.xml` có `text="5 layers are free. Layers 6 to 10 unlock for this project with one ad."`.
- Ảnh `fail.png`, đính kèm ở `FB-20261219-01-1.png`.

## Các bước làm lại

1. Cài bản staging từ nhánh chính sau PR #117, không đặt giá trị nào cho `is_show_editor_rw_layer` trên Firebase staging.
2. Mở app, từ chối đồng ý quảng cáo, tạo dự án mới.
3. Chạm ô layer để mở bảng "Layers".

## Mong đợi

Theo spec, KB-7 và R-08, khi chạm "thêm layer" sẽ hỏi quảng cáo thì dòng đầy đủ là đúng. Kịch bản cần khớp cấu hình của staging. Hai phương án đề xuất:

1. Viết lại đoạn T-028 của kịch bản theo staging bật khóa:
   - mong dòng đầy đủ `editor_layers_free`;
   - layer thứ 6 mở hộp thoại thẻ chung (`rewarded_dialog_card`), không mở ngay;
   - đóng hộp thoại bằng "No, thanks" thì vẫn "5 / 5";
   - không xem quảng cáo trong kịch bản.
2. Hoặc bỏ phần "mở ngay khi khóa tắt" khỏi kịch bản, vì phần này đã có test JVM `addSixth_noAdsController_unlocksSixOfTen`.

Sửa xong, chạy lại `device-session` để kiểm các bước sau đó của T-028, T-062 và T-029.

## Ảnh chụp, video

`FB-20261219-01-1.png`: bảng "Layers" lúc kịch bản lỗi, có dòng đầy đủ.

## Thiết bị

- Máy: Google sdk_gphone64_x86_64 (emulator của `device-session`)
- Phiên bản Android: 14 (API 34)
- Ngôn ngữ, chế độ tối: tiếng Anh, giao diện sáng

## Phân loại

<!-- Chủ feature điền, có thể nhờ AI đề xuất. -->

- **Loại:** đề xuất của AI: lỗi của kịch bản kiểm thử, không phải lỗi của app so với spec.
- **Xử lý:** đề xuất sửa kịch bản trong sprint này, vì nó đang che các bước emulator của T-028, T-062 và T-029.
- **Lý do:**
- **Liên kết:** plan T-028, PR #117; báo cáo `docs/runs/RUN-20261219-01.md`
