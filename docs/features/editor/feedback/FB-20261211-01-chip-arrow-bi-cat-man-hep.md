---
id: FB-20261211-01
title: Chip "Arrow" của bảng "Shape" bị cắt trên màn hẹp 320 dp
reporter: AI (phiên tự chạy RUN-20261211-01)
source: staging
build: nhánh chính 4bcbcfa (device-session lần chạy 48770295732)
feature: editor
ticket: T-025
severity: nhe
status: new
created: 2026-12-11
---

# FB-20261211-01: CHIP "ARROW" CỦA BẢNG "SHAPE" BỊ CẮT TRÊN MÀN HẸP 320 DP

## Điều đã xảy ra

Trên emulator của `device-session`, màn rộng 320 dp. Hàng chip loại hình của bảng "Shape" có bốn chip, nhưng chip cuối chỉ hiện "Arro", phần còn lại bị cắt ở mép phải màn hình. Hàng chip không cuộn ngang được (`Row` trong `ShapeSheetBody`, `EditorSheets.kt`), nên không thấy hết chip "Arrow". Vùng chạm của nó cũng hẹp đi.

Kịch bản `T-025-hinh-va-chu.txt` vẫn đạt, vì kịch bản chỉ kiểm chip có trong cây giao diện, không kiểm chip có hiện đủ không.

Bằng chứng: ảnh `shape` của bước mở bảng "Shape" trong artifact `device-session` (TS-20261211-01, `scenarios/T-025-hinh-va-chu/shape.png`), đính kèm ở `FB-20261211-01-1.png`.

## Các bước làm lại

1. Dùng máy hay emulator có màn rộng 320 dp.
2. Mở một dự án, chọn công cụ hình, rồi chạm lại công cụ đó để mở bảng "Shape".
3. Nhìn hàng chip "Line", "Rectangle", "Ellipse", "Arrow".

## Mong đợi

Bốn chip hiện đủ chữ, hoặc hàng chip cuộn ngang được. Spec chỉ cam kết màn 360 × 640 (KB-1, tiêu chí 5). Screenshot test `EditorScreen_tool-shape_small` ở 360 dp chưa cho thấy chip bị cắt, nên đây không phải lỗi so với tiêu chí đã ghi. Tuy vậy, màn 320 dp là khung của emulator CI và vẫn có trên vài máy nhỏ.

## Ảnh chụp, video

`FB-20261211-01-1.png`

## Thiết bị

- Máy: Google sdk_gphone64_x86_64 (emulator của `device-session.yml`), màn rộng 320 dp
- Phiên bản Android: 14 (API 34)
- Ngôn ngữ, chế độ tối: tiếng Anh, giao diện sáng

## Phân loại

<!-- Chủ feature điền, có thể nhờ AI đề xuất. -->

- **Loại:** AI đề xuất "góp ý mới", vì spec chỉ ghi màn 360 dp. Nếu nhóm muốn hỗ trợ màn 320 dp thì đây là thay đổi yêu cầu.
- **Xử lý:** AI đề xuất cho hàng chip cuộn ngang (`horizontalScroll`), cùng một screenshot test ở khung 320 dp.
- **Lý do:**
- **Liên kết:**
