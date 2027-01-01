---
id: T-072
title: Ảnh giả trong test không dùng mockk
feature: lessons
spec: features/lessons/spec.md
scenarios: [KB-1]
owner: Nhật
status: on-staging
risk: low
size: S
depends_on: [T-050]
sprint:
plan: features/lessons/plans/T-072-anh-gia-khong-mockk.md
auto_run:
created: 2026-12-26
---

# T-072: ẢNH GIẢ TRONG TEST KHÔNG DÙNG MOCKK

## Mô tả

Nguồn: chạy thử T-052 ngày 2026-12-26. Hai test `LessonsViewModelTest.thumbnail_loadsOnce` và `thumbnail_failureTriedAgain` lúc đỏ lúc xanh trên máy dev: mockk không tự gắn được vào JVM ("Could not self-attach to current VM using external process"). Chạy cả `:feature:lessons` 4 lần thì nhánh chính `e232bcc` đỏ 2 lần; chạy riêng lớp test này 4 lần thì xanh cả 4. Hai trong bốn lượt `scripts/check.sh` của T-052 đỏ vì lỗi này. Chưa rõ nguyên nhân gốc, chưa thấy trên CI.

Sau khi xong: các test này không còn cần mockk để có một ảnh giả, nên không đỏ vì lỗi trên.

## Phạm vi

- Thay `mockk` của ảnh (`ImageBitmap`) bằng một lớp giả viết tay trong `LessonsViewModelTest`, và trong ba test của `:feature:projects`: `ProjectsViewModelTest`, `NewProjectRouteTest`, `NewProjectViewModelTest`. Giữ mọi câu khẳng định.
- Chạy cả hai module nhiều lần liên tiếp và ghi số lần đỏ.

**Không bao gồm:**

- Các test khác còn dùng mockk: sáu file ở `:core:ads`, một file ở `:core:config`. Chúng giả lớp của SDK, khó thay bằng lớp viết tay; nếu cũng đỏ kiểu này thì phải tìm nguyên nhân gốc.
- Bỏ thư viện mockk hay sửa `build-logic/`.

## Rủi ro sơ bộ

Chỉ sửa phần dựng của test, không chạm điểm chặn.

## Định nghĩa hoàn thành

- [ ] Mọi tiêu chí chấp nhận của các kịch bản liệt kê ở trên đạt.
- [ ] Có test tự động cho phần logic và giao diện chính.
- [ ] CI qua toàn bộ, đã merge vào nhánh chính.
- [ ] Có trong bản staging, đúng với thiết kế đã duyệt.
- [ ] Đã được nghiệm thu chéo và nghiệm thu cuối.
