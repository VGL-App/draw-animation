---
id: T-069
title: Nhập video làm lớp vẽ theo nhanh hơn
feature: editor
spec: features/editor/spec.md
scenarios: [KB-12]
owner: Nhật
status: on-staging
risk: medium
size: M
depends_on: [T-036]
sprint:
plan: features/editor/plans/T-069-nhap-video-nhanh.md
auto_run:
created: 2026-12-25
---

# T-069: NHẬP VIDEO LÀM LỚP VẼ THEO NHANH HƠN

## Mô tả

Nguồn: phiên thử máy thật TS-20261225-01, phản hồi FB-20261225-02. Nhập 120 khung (10 giây, 12 fps) từ một video dọc 1080p mất 42,3 giây trên Redmi Note 12, quá mốc 30 giây mà plan T-036 đặt (câu 6 ở mục 8). `AndroidReferenceReader` lấy từng khung bằng `MediaMetadataRetriever` với `OPTION_CLOSEST`, nên mỗi khung có thể phải giải mã lại từ khung gốc gần nhất.

Video có khung gốc thưa (cách nhau tới 250 khung) còn chậm hơn: hơn 130 giây chưa xong.

Sau khi xong: cùng video đó nhập xong trong 30 giây trên cùng máy, các khung vẫn khớp giây, đúng chiều, đúng màu. Đo thêm video có khung gốc thưa và ghi số.

## Phạm vi

- Giải mã video tuần tự một lượt bằng `MediaCodec` thay cho lấy từng khung.
- Giữ nguyên tiến độ, hủy nhập, giới hạn số khung và cách chọn khung theo thời gian của T-036.
- Máy hay video mà cách mới không giải mã được thì quay về cách cũ.

**Không bao gồm:**

- Giao diện của bảng "Reference", nhập ảnh.
- Video dài hơn giới hạn của T-036.

## Rủi ro sơ bộ

Không chạm điểm chặn, không thêm thư viện. `MediaCodec` chưa có trong dự án, định dạng màu và chiều xoay khác nhau giữa các máy, và Robolectric chỉ trả khung giả: phải đo trên máy thật. Không chặn phát hành, vì nhập hủy được và app không treo.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
