---
id: T-058
title: Onboarding đọc hết chữ trên màn nhỏ
feature: onboarding
spec: features/onboarding/spec.md
scenarios: [KB-6]
owner: Nhật
status: on-staging
risk: low
size: S
depends_on: [T-015]
sprint:
plan: features/onboarding/plans/T-058-chu-doc-het-tren-man-nho.md
auto_run:
created: 2026-12-04
---

# T-058: ONBOARDING ĐỌC HẾT CHỮ TRÊN MÀN NHỎ

## Mô tả

Trên màn 360 × 640 dp, câu mô tả bị cắt ngay trên thẻ quảng cáo và phải cuộn mới đọc hết. Sau ticket này, hình minh họa nhường chỗ cho chữ.

## Phạm vi

- Hình minh họa chỉ lấy phần chiều cao mà chữ để lại; không đủ chỗ thì ẩn.
- Nội dung còn dài hơn vùng hiển thị (cỡ chữ lớn) thì có dải mờ ở đáy báo là cuộn được.
- Xử lý FB-20261203-03.

**Không bao gồm:**

- Thẻ quảng cáo và nút ở đáy: không đổi.

## Rủi ro sơ bộ

Chỉ đổi bố cục trong `:feature:onboarding`.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
