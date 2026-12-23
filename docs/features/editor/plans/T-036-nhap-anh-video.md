---
ticket: T-036
title: Nhập ảnh, video để vẽ theo
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 16.0M        # trung vị cỡ M của scripts/token-usage.py estimate (30 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-036: NHẬP ẢNH, VIDEO ĐỂ VẼ THEO

## 1. Tóm tắt

Dòng "Import" của menu "thêm" mở Photo Picker của hệ thống cho một ảnh hay một video, không xin quyền. App chép thứ được chọn vào dự án thành một ảnh JPEG, hoặc một dãy ảnh JPEG lấy từ video theo tốc độ khung của dự án (tối đa 10 giây), rồi vẽ mờ dưới các layer và mở bảng "Reference". Chỗ lưu (`Project.reference`, `reference/<số>.<đuôi>`), sao lưu và việc bỏ lớp này khỏi file xuất, ảnh thu nhỏ đã có sẵn trong `:core:project`, nên plan chỉ sửa `:feature:editor` và một tệp kịch bản, không đổi lược đồ, không thêm quyền hay thư viện.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-12, tiêu chí 1 | Chọn nhập ảnh hay video thì bộ chọn ảnh của hệ thống mở, không hỏi quyền nào | `PickVisualMedia` với `ImageAndVideo`, chọn một mục. Đang có lớp vẽ theo thì dòng này mở bảng "Reference" thay vì bộ chọn (tiêu chí 5) |
| KB-12, tiêu chí 2 | Chọn một ảnh thì ảnh hiện làm nền để vẽ theo, dưới các layer vẽ | Ảnh hiện ở mọi khung, trên nền dự án, dưới onion skin và layer; hiện trọn ảnh ở giữa canvas, giữ tỷ lệ (câu hỏi 2) |
| KB-12, tiêu chí 3 | Video được chia theo tốc độ khung của dự án, hiện theo từng khung; dài hơn 10 giây thì chỉ lấy 10 giây đầu | Ảnh thứ `n` lấy ở `n × 1000 / fps` ms, tối đa `10 × fps` ảnh (300 ở 30 fps). Khung của dự án hiện ảnh ở nhịp bắt đầu của nó, tính cả giữ khung. Video dài hơn dự án thì phần dư vẫn giữ, hiện khi thêm khung; ngắn hơn thì các khung sau không có ảnh (câu hỏi 3) |
| KB-12, tiêu chí 4 | Lớp này hiện mờ, có công tắc ẩn hiện, không có trong file xuất | Vẽ với `opacityPercent`; tắt "Show reference" thì không vẽ. File xuất và ảnh thu nhỏ đi qua `StoreFrameRenderer`, vốn không đọc lớp này. Phát thử không hiện (câu hỏi 1) |
| KB-12, tiêu chí 5 | Vừa chọn xong, hoặc chọn lại mục nhập khi đã có lớp vẽ theo, thì bảng "Reference" mở với "Opacity" 40%, "Show reference", "Remove reference"; bấm bỏ thì lớp này mất, nét vẽ không đổi | Bảng mở ngay khi bộ chọn trả kết quả; trong lúc nhập, bảng hiện tiến độ và nút hủy (câu hỏi 4). Muốn thay ảnh khác thì bỏ lớp cũ trước |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_reference_light.png`, `EditorScreen_reference_dark.png` (số liệu ở `design/context/` cùng tên).

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0029, ADR-0031 (test có sẵn), ADR-0045 (chặn quảng cáo tự hiện khi rời app).

## 3. Giải pháp

### 3.1. Cách làm

Đang soạn: `MediaMetadataRetriever` lấy từng khung, ghi từng ảnh một vào kho dự án, `project.json` ghi sau cùng.
