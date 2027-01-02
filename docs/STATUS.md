# TIẾN ĐỘ DỰ ÁN

<!-- Sinh bởi scripts/status.py từ trạng thái trong các tài liệu. Không sửa tay: sửa tài liệu gốc rồi chạy lại script (docs/CLAUDE.md, mục Trang tiến độ). -->

## 1. Đang chờ người

- Phản hồi chờ phân loại: [FB-20261211-01-chip-arrow-bi-cat-man-hep.md](features/editor/feedback/FB-20261211-01-chip-arrow-bi-cat-man-hep.md) (Chip "Arrow" của bảng "Shape" bị cắt trên màn hẹp 320 dp)
- Phản hồi chờ phân loại: [FB-20261219-01-kich-ban-layer-gia-dinh-khoa-tat.md](features/editor/feedback/FB-20261219-01-kich-ban-layer-gia-dinh-khoa-tat.md) (Kịch bản emulator của T-028 giả định khóa editor_rw_layer tắt trên staging, nhưng staging bật mọi vị trí)
- Phản hồi chờ phân loại: [FB-20261223-02-bo-hieu-ung-tai-lan-dau-cham.md](features/editor/feedback/FB-20261223-02-bo-hieu-ung-tai-lan-dau-cham.md) (Bộ hiệu ứng âm thanh tải lần đầu mất khoảng 9 tới 10 giây)
- Phản hồi chờ phân loại: [FB-20261223-05-the-moi-goi-am-thanh-chat-man-hep.md](features/editor/feedback/FB-20261223-05-the-moi-goi-am-thanh-chat-man-hep.md) (Thẻ mời "All effect packs" bị bóp hẹp trên màn 320 dp)
- Phản hồi chờ phân loại: [FB-20261224-01-am-vao-tre-khi-vong-lai.md](features/editor/feedback/FB-20261224-01-am-vao-tre-khi-vong-lai.md) (Âm của vòng mới vào trễ tới khoảng 270 ms khi phát lặp có nhiều âm)
- Ticket đã duyệt, chưa vào danh sách chạy nào: [T-074-danh-sach-du-an-giu-cho-khi-dung-lai.md](features/projects/tickets/T-074-danh-sach-du-an-giu-cho-khi-dung-lai.md)
- Bài học `proposed` chờ retro: L-001 (Test "chạy trên dispatcher được tiêm" không dùng scheduler riêng bên trong `runTest`)
- Bài học `proposed` chờ retro: L-002 (Bảng tra lỗi chưa có dòng cho lỗi Robolectric không tải được android-all)
- Bài học `proposed` chờ retro: L-003 (Lỗi quyền GitHub App của routine chỉ lộ ra khi phiên đẩy lần đầu)
- Bài học `proposed` chờ retro: L-004 (Thêm vị trí quảng cáo làm test JVM của `:core:ads` hết bộ nhớ trên CI)
- Bài học `proposed` chờ retro: L-005 (Plan ghi `advanceUntilIdle()` cho luồng thu trong `backgroundScope`)
- Bài học `proposed` chờ retro: L-006 (Mục 3.1 của `auto-run.md` chưa nói rõ plan phiên bản mới khi task dừng nằm ở đâu)
- Bài học `proposed` chờ retro: L-007 (Commit duyệt đợt chèn lặp khối quyết định vào khắp tệp plan)
- Bài học `proposed` chờ retro: L-008 (Tên nhánh task lấy từ plan khi plan đã ghi tên)
- Bài học `proposed` chờ retro: L-009 (Test dựng lại activity kiểm `rememberSaveable` phải dùng một lambda nội dung)
- Bài học `proposed` chờ retro: L-010 (Lời giao phiên con chưa cấm đổi cơ chế của plan để test qua)
- Bài học `proposed` chờ retro: L-011 (Luồng của cờ bật tại chỗ kết thúc sau một giá trị, còn cờ giả trong test thì không)
- Bài học `proposed` chờ retro: L-012 (CI tải ktlint thẳng từ Maven Central và gặp 429)
- Bài học `proposed` chờ retro: L-013 (Lời giao phiên con chưa cấm sửa tệp bằng heredoc trong shell, và một lần từ chối làm dừng cả task)
- Bài học `proposed` chờ retro: L-014 (Phiên con vẫn sửa tệp bằng lệnh shell dù lời giao đã cấm)
- Bài học `proposed` chờ retro: L-015 (`device-session` tải thư viện thẳng từ Maven Central và gặp 429 ở cuối phiên)
- Bài học `proposed` chờ retro: L-016 (Phiên chính chạy lại commit test của phiên con để kiểm "thất bại đúng lý do")
- Bài học `proposed` chờ retro: L-017 (`check.sh` trong phiên cloud bị kernel dừng một tiến trình vì thiếu bộ nhớ)
- Bài học `proposed` chờ retro: L-018 (Phiên con lại sửa tệp bằng `perl -pi`; nhắc đích danh trong lời giao thì không lặp lại)
- Bài học `proposed` chờ retro: L-019 (Bước đối chứng ghi trong plan phải được chạy thật và nêu đúng test đỏ)
- Bài học `proposed` chờ retro: L-020 (`token-usage.py` tính token của phiên con vào dòng Chung khi transcript mở đầu bằng tin do môi trường chèn)
- Bài học `proposed` chờ retro: L-021 (Phiên con dùng heredoc để đọc kết quả test dù lời giao cấm)
- Bài học `proposed` chờ retro: L-022 (Phiên con đưa thông điệp commit qua heredoc và dùng `perl -0pi` dù lời giao cấm)
- Bài học `proposed` chờ retro: L-023 (`check.sh` đầu phiên chết vì phiên con chạy Gradle song song)
- Bài học `proposed` chờ retro: L-024 (Chạy thử cả plan trên nhánh thử trước khi duyệt làm task Cao chạy một mạch)
- Bài học `proposed` chờ retro: L-025 (Proxy của phiên cloud từ chối `repo.gradle.org` trong mọi lần `check.sh`, build vẫn qua)
- Bài học `proposed` chờ retro: L-026 (Kịch bản emulator giả định một vị trí quảng cáo tắt trên staging, nhưng staging bật mọi vị trí)
- Bài học `proposed` chờ retro: L-027 (Shell của phiên cloud để locale POSIX, một test script so chữ tiếng Việt đỏ)
- Bài học `proposed` chờ retro: L-028 (Phiên con commit test và code cùng lúc, lịch sử không cho thấy lần chạy đỏ)
- Bài học `proposed` chờ retro: L-029 (`check.sh` đầu phiên hết bộ nhớ dù chạy một mình trên máy cloud 16 GB)
- Bài học `proposed` chờ retro: L-030 (Test chặn thao tác chồng nhau vẫn qua khi bỏ điều kiện chặn, vì bản giả trả lời ngay)
- Bài học `proposed` chờ retro: L-031 (Rà soát độc lập chạy cùng lúc với `check.sh` trên worktree riêng rút ngắn mỗi task)
- Bài học `proposed` chờ retro: L-032 (Plan của một hành động mới không xét việc nền của thao tác trước còn đang chạy)
- Bài học `proposed` chờ retro: L-033 (Lệnh nền gộp nhiều bước báo mã 0 dù `check.sh` đầu phiên đỏ, phiên làm tiếp như đã qua)
- Bài học `proposed` chờ retro: L-034 (Vùng cuộn dùng lại cho nhiều nội dung giữ vị trí cuộn cũ khi nội dung đổi)
- Bài học `proposed` chờ retro: L-035 (Trạng thái đóng hộp thoại đổi ngay sau `navigate` không tới được màn cũ)
- Bài học `proposed` chờ retro: L-036 (Lệnh cuộn của test ảnh treo hết một phút khi đồng hồ test dừng)
- Bài học `proposed` chờ retro: L-037 (Hai nút chung một hàng chỉ được kiểm ở cỡ chữ mặc định, chữ lớn bẻ giữa từ)
- Bài học `proposed` chờ retro: L-038 (Test của script đỏ ngẫu nhiên vì `\| grep -q` dưới `pipefail`)
- Bài học `proposed` chờ retro: L-039 (Chạy hai phần của `check.sh` cùng lúc và làm trước task sau trong lúc chờ CI)

## 2. Yêu cầu

| Yêu cầu | Ngày | Feature | Trạng thái | Ticket xong |
| --- | --- | --- | --- | --- |
| Màn vẽ ([2026-11-21-ban-dau.md](features/editor/requests/2026-11-21-ban-dau.md)) | 2026-11-21 | editor | `specified` đã có spec | 37/40 |
| Bấm phát thì cảnh không nhảy về gốc ([2026-12-25-camera-khi-bam-phat.md](features/editor/requests/2026-12-25-camera-khi-bam-phat.md)) | 2026-12-25 | editor | `specified` đã có spec | 37/40 |
| Bỏ nét dở khi sang bước, giữ màn sáng khi xem đoạn mẫu ([2026-12-26-net-do-va-man-sang-khi-hoc-bai.md](features/editor/requests/2026-12-26-net-do-va-man-sang-khi-hoc-bai.md)) | 2026-12-26 | editor | `specified` đã có spec | 37/40 |
| Xuất hoạt hình thành video, gif, chuỗi ảnh ([2026-11-21-ban-dau.md](features/export/requests/2026-11-21-ban-dau.md)) | 2026-11-21 | export | `specified` đã có spec | 6/6 |
| Thư viện bài học ([2026-11-21-ban-dau.md](features/lessons/requests/2026-11-21-ban-dau.md)) | 2026-11-21 | lessons | `specified` đã có spec | 8/10 |
| Onboarding 4 trang ở lần mở đầu ([2026-11-21-ban-dau.md](features/onboarding/requests/2026-11-21-ban-dau.md)) | 2026-11-21 | onboarding | `specified` đã có spec | 2/2 |
| Danh sách dự án, tạo dự án, sao lưu và khôi phục ([2026-11-21-ban-dau.md](features/projects/requests/2026-11-21-ban-dau.md)) | 2026-11-21 | projects | `specified` đã có spec | 13/14 |
| Màn cài đặt của frameloop ([2026-11-21-ban-dau.md](features/settings/requests/2026-11-21-ban-dau.md)) | 2026-11-21 | settings | `specified` đã có spec | 3/3 |

## 3. Feature

### ads

Spec: [spec.md](features/ads/spec.md) `confirmed`. Ticket: chưa có.

Phản hồi: chưa có.

### editor

Spec: [spec.md](features/editor/spec.md) `confirmed`. Ticket: 37 `on-staging`, 3 `backlog`.

| Ticket | Tên | Trạng thái | Plan | Ước tính token | Phiên chạy |
| --- | --- | --- | --- | --- | --- |
| [T-007](features/editor/tickets/T-007-vi-tri-quang-cao-cua-frameloop-va.md) | Vị trí quảng cáo của Frameloop | `on-staging` | `done` (bản 2) | 15M | RUN-20261122-02, RUN-20261122-03 |
| [T-008](features/editor/tickets/T-008-dinh-dang-dai-native-gon-56-dp.md) | Định dạng dải native gọn 56 dp và vị trí editor_top_native | `backlog` | chưa có | - | - |
| [T-018](features/editor/tickets/T-018-man-ve-bo-cuc-mo-du-an.md) | Màn vẽ: bố cục, mở dự án, cờ | `on-staging` | `done` (bản 1) | 20.1M | RUN-20261203-03 |
| [T-019](features/editor/tickets/T-019-loi-net-ve-va-canvas-co-pencil.md) | Lõi nét vẽ và canvas: cọ Pencil, di chuyển, thu phóng | `on-staging` | `done` (bản 1) | 26.5M | RUN-20261204-01 |
| [T-020](features/editor/tickets/T-020-tu-luu-va-khoi-phuc-sau-khi.md) | Tự lưu và khôi phục sau khi app tắt đột ngột | `on-staging` | `done` (bản 1) | 26.8M | RUN-20261208-01 |
| [T-021](features/editor/tickets/T-021-hoan-tac-lam-lai.md) | Hoàn tác, làm lại | `on-staging` | `done` (bản 2) | 26.8M | RUN-20261208-01 |
| [T-022](features/editor/tickets/T-022-co-tay-chon-mau-hut-mau.md) | Cọ và tẩy: mô hình nét, bảng Brush, lực bút | `on-staging` | `done` (bản 2) | 26.8M | RUN-20261208-02 |
| [T-023](features/editor/tickets/T-023-goi-co-nang-cao-mo-bang-quang.md) | Gói cọ nâng cao mở bằng quảng cáo có thưởng | `on-staging` | `done` (bản 1) | 26.8M | RUN-20261210-01 |
| [T-024](features/editor/tickets/T-024-to-mau-khong-tran.md) | Tô màu không tràn | `on-staging` | `done` (bản 1) | 26.8M | RUN-20261210-01 |
| [T-025](features/editor/tickets/T-025-chon-vung-hinh-chu.md) | Hình và chữ | `on-staging` | `done` (bản 1) | 23.3M | RUN-20261211-01 |
| [T-026](features/editor/tickets/T-026-menu-them-thuoc-ve-doi-xung.md) | Menu "thêm", thước, vẽ đối xứng | `on-staging` | `done` (bản 2) | 25.8M | RUN-20261212-01 |
| [T-027](features/editor/tickets/T-027-layer-1-den-5.md) | Layer 1 đến 5 | `on-staging` | `done` (bản 1) | 25.8M | RUN-20261212-01 |
| [T-028](features/editor/tickets/T-028-mo-layer-6-den-10-bang-quang.md) | Mở layer 6 đến 10 bằng quảng cáo có thưởng | `on-staging` | `done` (bản 1) | 18.9M | RUN-20261219-01 |
| [T-029](features/editor/tickets/T-029-onion-skin.md) | Onion skin | `on-staging` | `done` (bản 1) | 18.9M | RUN-20261219-01 |
| [T-030](features/editor/tickets/T-030-dong-thoi-gian-khung-chon-nhieu-chep.md) | Dòng thời gian: khung, chọn nhiều, chép và dán dải | `on-staging` | `done` (bản 1) | 25M | RUN-20261220-01 |
| [T-031](features/editor/tickets/T-031-giu-khung-va-toc-do-khung.md) | Giữ khung và tốc độ khung | `on-staging` | `done` (bản 1) | 17.6M | RUN-20261220-01 |
| [T-032](features/editor/tickets/T-032-am-thanh-nhac-va-ghi-am.md) | Âm thanh: nhạc và ghi âm | `on-staging` | `done` (bản 1) | 16.9M | RUN-20261221-01 |
| [T-033](features/editor/tickets/T-033-hieu-ung-am-thanh-co-ban-tu.md) | Hiệu ứng âm thanh cơ bản từ R2 | `on-staging` | `done` (bản 1) | 16.9M | RUN-20261221-01 |
| [T-034](features/editor/tickets/T-034-goi-hieu-ung-am-thanh-mo-bang.md) | Gói hiệu ứng âm thanh mở bằng quảng cáo có thưởng | `on-staging` | `done` (bản 1) | 16.4M | RUN-20261222-01 |
| [T-035](features/editor/tickets/T-035-phat-thu.md) | Phát thử | `on-staging` | `done` (bản 1) | 16.4M | RUN-20261222-01 |
| [T-036](features/editor/tickets/T-036-nhap-anh-video-de-ve-theo.md) | Nhập ảnh, video để vẽ theo | `on-staging` | `done` (bản 1) | 16.0M | RUN-20261223-01 |
| [T-037](features/editor/tickets/T-037-camera-ao.md) | Camera ảo | `on-staging` | `done` (bản 1) | 15.7M | RUN-20261224-01 |
| [T-038](features/editor/tickets/T-038-huong-dan-9-buoc-tren-man-ve.md) | Hướng dẫn 9 bước trên màn vẽ | `on-staging` | `done` (bản 1) | 15.5M | RUN-20261225-01 |
| [T-039](features/editor/tickets/T-039-chi-dan-bai-hoc-tren-man-ve.md) | Chỉ dẫn bài học trên màn vẽ | `on-staging` | `done` (bản 1) | 15.2M | RUN-20261225-02 |
| [T-040](features/editor/tickets/T-040-dai-quang-cao-man-ve-roi-man.md) | Dải quảng cáo màn vẽ, rời màn vẽ, nút Xuất | `backlog` | chưa có | - | - |
| [T-041](features/editor/tickets/T-041-man-ve-tren-dien-thoai-gap-khi.md) | Màn vẽ trên điện thoại gập khi mở ra | `backlog` | chưa có | - | - |
| [T-055](features/editor/tickets/T-055-chon-va-dua-file-am-thanh-cc0.md) | Chọn và đưa file âm thanh CC0 lên R2 staging | `on-staging` | chưa có | - | - |
| [T-059](features/editor/tickets/T-059-hinh-trong-khung-nho.md) | Hình trong khung nhỏ của dòng thời gian | `on-staging` | `done` (bản 1) | 6.0M | RUN-20270101-01 |
| [T-060](features/editor/tickets/T-060-bang-eraser-color-hut-mau.md) | Bảng Eraser, bảng Color, hút màu | `on-staging` | `done` (bản 1) | 26.8M | RUN-20261208-02 |
| [T-061](features/editor/tickets/T-061-man-ve-khi-thieu-bo-nho.md) | Màn vẽ khi thiếu bộ nhớ: lưu, nén ảnh, bước hoàn tác | `on-staging` | `done` (bản 1) | 6.6M | RUN-20261208-02 |
| [T-062](features/editor/tickets/T-062-chon-vung-va-thanh-thao-tac.md) | Chọn vùng và thanh thao tác | `on-staging` | `done` (bản 1) | 25.8M | RUN-20261212-01 |
| [T-063](features/editor/tickets/T-063-to-trung-net-giu-mep-min.md) | Tô trúng nét giữ mép mịn của nét | `on-staging` | `done` (bản 1) | 6.6M | RUN-20261212-01 |
| [T-064](features/editor/tickets/T-064-nen-tay-nam-vung-chon.md) | Nền tay nắm vùng chọn theo token canvas | `on-staging` | `done` (bản 1) | 8.5M | RUN-20261219-01 |
| [T-065](features/editor/tickets/T-065-kich-ban-layer-staging.md) | Kịch bản emulator của layer theo cấu hình staging | `on-staging` | `done` (bản 1) | 6.6M | RUN-20261220-01 |
| [T-066](features/editor/tickets/T-066-talkback-chon-nhieu-khung.md) | TalkBack vào được chế độ chọn nhiều khung | `on-staging` | `done` (bản 1) | 6.0M | RUN-20270101-01 |
| [T-067](features/editor/tickets/T-067-goi-co-mat-moc-khi-roi-man.md) | Gói cọ nâng cao giữ mốc mở khi thưởng tới sau lúc rời màn vẽ | `on-staging` | `done` (bản 1) | 6.4M | RUN-20261222-01 |
| [T-068](features/editor/tickets/T-068-phat-thu-muot-khi-nhieu-am.md) | Phát thử không khựng khi lặp có nhiều âm, im ngay khi rời màn, giữ màn hình sáng | `on-staging` | `done` (bản 1) | 6.2M | RUN-20261224-01 |
| [T-069](features/editor/tickets/T-069-nhap-video-nhanh-hon.md) | Nhập video làm lớp vẽ theo nhanh hơn | `on-staging` | `done` (bản 1) | 14.4M | RUN-20270101-02 |
| [T-070](features/editor/tickets/T-070-camera-khi-bam-phat.md) | Bấm phát thì cảnh giữ camera của khung đang mở | `on-staging` | `done` (bản 1) | 6.0M | - |
| [T-071](features/editor/tickets/T-071-net-do-va-man-sang-khi-hoc-bai.md) | Bỏ nét dở khi sang bước, giữ màn sáng khi xem đoạn mẫu | `on-staging` | `done` (bản 1) | 5.9M | - |

Phản hồi: 6 `triaged`, 5 `new`, 2 `fixed`.
- Đang mở: [FB-20261211-01-chip-arrow-bi-cat-man-hep.md](features/editor/feedback/FB-20261211-01-chip-arrow-bi-cat-man-hep.md) `new`, mức `nhe`: Chip "Arrow" của bảng "Shape" bị cắt trên màn hẹp 320 dp
- Đang mở: [FB-20261219-01-kich-ban-layer-gia-dinh-khoa-tat.md](features/editor/feedback/FB-20261219-01-kich-ban-layer-gia-dinh-khoa-tat.md) `new`, mức `nang`: Kịch bản emulator của T-028 giả định khóa editor_rw_layer tắt trên staging, nhưng staging bật mọi vị trí
- Đang mở: [FB-20261220-01-talkback-chon-nhieu-khung.md](features/editor/feedback/FB-20261220-01-talkback-chon-nhieu-khung.md) `triaged`, mức `gop-y`: Người dùng TalkBack không vào được chế độ chọn nhiều khung
- Đang mở: [FB-20261222-01-goi-co-mat-moc-khi-roi-man.md](features/editor/feedback/FB-20261222-01-goi-co-mat-moc-khi-roi-man.md) `triaged`, mức `nang`: Xem hết quảng cáo mở gói cọ nâng cao mà cọ vẫn khóa, khi đã rời màn vẽ lúc chờ quảng cáo
- Đang mở: [FB-20261223-01-phat-lap-khung-khi-co-nhieu-am.md](features/editor/feedback/FB-20261223-01-phat-lap-khung-khi-co-nhieu-am.md) `triaged`, mức `nang`: Phát thử khựng ở mỗi lần vòng lại khi dự án có nhiều âm thanh
- Đang mở: [FB-20261223-02-bo-hieu-ung-tai-lan-dau-cham.md](features/editor/feedback/FB-20261223-02-bo-hieu-ung-tai-lan-dau-cham.md) `new`, mức `gop-y`: Bộ hiệu ứng âm thanh tải lần đầu mất khoảng 9 tới 10 giây
- Đang mở: [FB-20261223-03-am-con-keu-sau-khi-bam-home.md](features/editor/feedback/FB-20261223-03-am-con-keu-sau-khi-bam-home.md) `triaged`, mức `nhe`: Âm thanh còn kêu khoảng 1,5 giây sau khi bấm Home lúc đang phát
- Đang mở: [FB-20261223-04-giu-man-hinh-sang-khi-phat.md](features/editor/feedback/FB-20261223-04-giu-man-hinh-sang-khi-phat.md) `triaged`, mức `gop-y`: Giữ màn hình sáng khi đang phát thử
- Đang mở: [FB-20261223-05-the-moi-goi-am-thanh-chat-man-hep.md](features/editor/feedback/FB-20261223-05-the-moi-goi-am-thanh-chat-man-hep.md) `new`, mức `gop-y`: Thẻ mời "All effect packs" bị bóp hẹp trên màn 320 dp
- Đang mở: [FB-20261224-01-am-vao-tre-khi-vong-lai.md](features/editor/feedback/FB-20261224-01-am-vao-tre-khi-vong-lai.md) `new`, mức `nhe`: Âm của vòng mới vào trễ tới khoảng 270 ms khi phát lặp có nhiều âm
- Đang mở: [FB-20261225-02-nhap-video-cham.md](features/editor/feedback/FB-20261225-02-nhap-video-cham.md) `triaged`, mức `gop-y`: Nhập video dài 10 giây mất 42 giây

### export

Spec: [spec.md](features/export/spec.md) `confirmed`. Ticket: 6 `on-staging`.

| Ticket | Tên | Trạng thái | Plan | Ước tính token | Phiên chạy |
| --- | --- | --- | --- | --- | --- |
| [T-042](features/export/tickets/T-042-man-xuat-chon-dinh-dang-chat-luong.md) | Màn Xuất: chọn định dạng, chất lượng, watermark, tùy chọn mở bằng quảng cáo | `on-staging` | `done` (bản 1) | 26.5M | RUN-20261204-01 |
| [T-043](features/export/tickets/T-043-lam-ra-file-mp4-co-am-thanh.md) | Làm ra file MP4 có âm thanh | `on-staging` | `done` (bản 1) | 15.2M | RUN-20261227-01 |
| [T-044](features/export/tickets/T-044-lam-ra-file-gif-chuoi-png-gif.md) | Làm ra file GIF, chuỗi PNG, GIF trong suốt và watermark | `on-staging` | `done` (bản 1) | 15M | RUN-20261122-02 |
| [T-045](features/export/tickets/T-045-dang-xuat-huy-loi-roi-app.md) | Đang xuất, hủy, lỗi, rời app | `on-staging` | `done` (bản 2) | 14.6M | RUN-20261227-02 |
| [T-046](features/export/tickets/T-046-xuat-xong-luu-vao-thu-vien-chia.md) | Xuất xong: lưu vào thư viện, chia sẻ, mở | `on-staging` | `done` (bản 3) | 14.4M | RUN-20261228-01 |
| [T-047](features/export/tickets/T-047-quyen-luu-vao-thu-vien-tren-android.md) | Quyền lưu vào thư viện trên Android 9 trở xuống | `on-staging` | `done` (bản 2) | 5.6M | RUN-20261228-01 |

Phản hồi: chưa có.

### lessons

Spec: [spec.md](features/lessons/spec.md) `confirmed`. Ticket: 8 `on-staging`, 2 `backlog`.

| Ticket | Tên | Trạng thái | Plan | Ước tính token | Phiên chạy |
| --- | --- | --- | --- | --- | --- |
| [T-048](features/lessons/tickets/T-048-noi-dung-bai-hoc-tren-r2-va.md) | Nội dung bài học trên R2 và kho tiến độ bài ở core | `on-staging` | `done` (bản 1) | 15M | RUN-20261122-02 |
| [T-049](features/lessons/tickets/T-049-soan-va-ve-noi-dung-bai-hoc.md) | Soạn và vẽ nội dung bài học, đưa 2 bài mẫu lên R2 staging | `backlog` | chưa có | - | - |
| [T-050](features/lessons/tickets/T-050-man-bai-hoc-thu-vien-loc-nhom.md) | Màn Bài học: thư viện, lọc nhóm, đang tải, lỗi | `on-staging` | `done` (bản 1) | 26.5M | RUN-20261204-01 |
| [T-051](features/lessons/tickets/T-051-quang-cao-o-man-bai-hoc.md) | Quảng cáo ở màn Bài học | `on-staging` | `done` (bản 1) | 5.9M | RUN-20261231-01 |
| [T-052](features/lessons/tickets/T-052-mo-bai-hoc-lam-do-va-quay.md) | Mở bài học, làm dở và quay lại | `on-staging` | `done` (bản 1) | 15.0M | RUN-20261227-01 |
| [T-053](features/lessons/tickets/T-053-man-hoan-thanh-bai-hoc-sang-bai.md) | Màn Hoàn thành bài học, sang bài tiếp, xuất hoạt hình | `on-staging` | `done` (bản 1) | 14.3M | RUN-20261231-01 |
| [T-054](features/lessons/tickets/T-054-bat-co-bai-hoc-tren-ban-staging.md) | Bật cờ bài học trên bản staging | `backlog` | chưa có | - | - |
| [T-072](features/lessons/tickets/T-072-anh-gia-trong-test-khong-dung-mockk.md) | Ảnh giả trong test không dùng mockk | `on-staging` | `done` (bản 1) | 6.0M | RUN-20270101-01 |
| [T-073](features/lessons/tickets/T-073-du-an-bai-hoc-hong-khong-hien.md) | Dự án bài học bị hỏng không hiện trong danh sách dự án | `on-staging` | `done` (bản 1) | 5.4M | RUN-20270101-02 |
| [T-075](features/lessons/tickets/T-075-lam-lai-bai-co-du-an-hong.md) | Làm lại từ đầu bài học có dự án hỏng | `on-staging` | `done` (bản 1) | 5.4M | RUN-20270101-02 |

Phản hồi: chưa có.

### loading

Spec: [spec.md](features/loading/spec.md) `confirmed`. Ticket: chưa có.

Phản hồi: chưa có.

### network

Spec: [spec.md](features/network/spec.md) `confirmed`. Ticket: chưa có.

Phản hồi: chưa có.

### onboarding

Spec: [spec.md](features/onboarding/spec.md) `confirmed`. Ticket: 2 `on-staging`.

| Ticket | Tên | Trạng thái | Plan | Ước tính token | Phiên chạy |
| --- | --- | --- | --- | --- | --- |
| [T-015](features/onboarding/tickets/T-015-onboarding-4-trang-bat-buoc.md) | Onboarding 4 trang bắt buộc | `on-staging` | `done` (bản 1) | 20.1M | RUN-20261203-02, RUN-20261203-03 |
| [T-058](features/onboarding/tickets/T-058-chu-doc-het-tren-man-nho.md) | Onboarding đọc hết chữ trên màn nhỏ | `on-staging` | `done` (bản 1) | 8.5M | RUN-20261204-01 |

Phản hồi: 1 `planned`.
- Đang mở: [FB-20261203-03-day-cham-khuat-khi-the-quang-cao-trong.md](features/onboarding/feedback/FB-20261203-03-day-cham-khuat-khi-the-quang-cao-trong.md) `planned`, mức `nhe`: Màn nhỏ, thẻ quảng cáo trống: dãy chấm của trang 4 bị khuất dù bên dưới còn chỗ trống

### projects

Spec: [spec.md](features/projects/spec.md) `confirmed`. Ticket: 13 `on-staging`, 1 `approved`.

| Ticket | Tên | Trạng thái | Plan | Ước tính token | Phiên chạy |
| --- | --- | --- | --- | --- | --- |
| [T-001](features/projects/tickets/T-001-module-core-project-mo-hinh-du-an.md) | Module :core:project: mô hình dự án và định dạng lưu có phiên bản | `on-staging` | `done` (bản 1) | 15M | RUN-20261122-01 |
| [T-002](features/projects/tickets/T-002-kho-du-an-danh-sach-tao-doi.md) | Kho dự án: danh sách, tạo, đổi tên, nhân bản, xóa, đếm dự án | `on-staging` | `done` (bản 1) | 15M | RUN-20261122-02 |
| [T-003](features/projects/tickets/T-003-file-sao-luu-frameloop-ghi-va-doc.md) | File sao lưu .frameloop: ghi và đọc một hay nhiều dự án | `on-staging` | `done` (bản 1) | 15M | RUN-20261122-02 |
| [T-004](features/projects/tickets/T-004-ve-khung-ra-anh-gop-layer-nen.md) | Vẽ khung ra ảnh: gộp layer, nền, camera ảo, ảnh thu nhỏ | `on-staging` | `done` (bản 1) | 15M | RUN-20261122-01 |
| [T-006](features/projects/tickets/T-006-co-tinh-nang-va-khoa-remote-config.md) | Cờ tính năng và khóa Remote Config của 6 feature | `on-staging` | `done` (bản 1) | 5M | RUN-20261122-01 |
| [T-009](features/projects/tickets/T-009-man-danh-sach-du-an-thanh-dieu.md) | Màn danh sách dự án, thanh điều hướng của vỏ app, màn bắt đầu | `on-staging` | `done` (bản 1) | 15.2M | RUN-20261123-01 |
| [T-010](features/projects/tickets/T-010-quang-cao-o-danh-sach-du-an.md) | Quảng cáo ở danh sách dự án | `on-staging` | `done` (bản 1) | 5.0M | RUN-20261123-02 |
| [T-011](features/projects/tickets/T-011-man-tao-du-an.md) | Màn Tạo dự án | `on-staging` | `done` (bản 2) | 5.0M | RUN-20261123-02 |
| [T-012](features/projects/tickets/T-012-menu-du-an-mo-doi-ten-nhan.md) | Menu dự án: mở, đổi tên, nhân bản, xóa | `on-staging` | `done` (bản 2) | 5.0M | RUN-20261123-01, RUN-20261123-02 |
| [T-013](features/projects/tickets/T-013-sao-luu-mot-du-an-va-khoi.md) | Sao lưu một dự án và khôi phục từ file | `on-staging` | `done` (bản 1) | 18.7M | RUN-20261203-01 |
| [T-014](features/projects/tickets/T-014-danh-sach-du-an-tren-dien-thoai.md) | Danh sách dự án trên điện thoại gập khi mở ra | `on-staging` | `done` (bản 1) | 5.0M | RUN-20261203-01 |
| [T-056](features/projects/tickets/T-056-nut-quyen-rieng-tu-khi-co-cai-dat-tat.md) | Nút lựa chọn quyền riêng tư quảng cáo trên thanh trên khi cờ Cài đặt tắt | `on-staging` | `done` (bản 1) | 5.0M | RUN-20261123-02 |
| [T-057](features/projects/tickets/T-057-xoa-khi-dang-chep-du-an.md) | Không mất khung khi xóa dự án đang được nhân bản hay sao lưu | `on-staging` | `done` (bản 1) | 10.4M | RUN-20261203-02 |
| [T-074](features/projects/tickets/T-074-danh-sach-du-an-giu-cho-khi-dung-lai.md) | Danh sách dự án giữ đúng chỗ khi màn dựng lại | `approved` | `approved` (bản 2) | 5.9M | - |

Phản hồi: 2 `fixed`, 1 `planned`.
- Đang mở: [FB-20261203-01-xoa-ban-goc-khi-nhan-ban.md](features/projects/feedback/FB-20261203-01-xoa-ban-goc-khi-nhan-ban.md) `planned`, mức `nang`: Xóa dự án gốc trong lúc đang nhân bản có thể cho bản sao thiếu khung

### settings

Spec: [spec.md](features/settings/spec.md) `confirmed`. Ticket: 3 `on-staging`.

| Ticket | Tên | Trạng thái | Plan | Ước tính token | Phiên chạy |
| --- | --- | --- | --- | --- | --- |
| [T-005](features/settings/tickets/T-005-cai-dat-dung-chung-tren-may-mac.md) | Cài đặt dùng chung trên máy: mặc định dự án, lực bút, mốc nét vẽ đầu tiên | `on-staging` | `done` (bản 1) | 5M | RUN-20261122-01 |
| [T-016](features/settings/tickets/T-016-man-cai-dat.md) | Màn Cài đặt | `on-staging` | `done` (bản 1) | 20.1M | RUN-20261203-02 |
| [T-017](features/settings/tickets/T-017-sao-luu-tat-ca-du-an-va.md) | Sao lưu tất cả dự án và khôi phục từ Cài đặt | `on-staging` | `done` (bản 1) | 20.1M | RUN-20261203-03 |

Phản hồi: chưa có.

## 4. Phiên tự chạy

| Phiên | Trạng thái | Bắt đầu | Ticket | Bản staging |
| --- | --- | --- | --- | --- |
| [RUN-20270101-02](runs/RUN-20270101-02.md) | `finished` | 2027-01-02 01:14 UTC | T-075, T-073, T-069 | 0.1.0-staging.30 |
| [RUN-20270101-01](runs/RUN-20270101-01.md) | `finished` | 2027-01-01 11:40 UTC | T-072, T-066, T-059 | 0.1.0-staging.29 |
| [RUN-20261231-01](runs/RUN-20261231-01.md) | `finished` | 2026-12-31 02:16 | T-051, T-053 | 0.1.0-staging.28 |
| [RUN-20261228-01](runs/RUN-20261228-01.md) | `finished` | 2026-12-28 14:53 UTC | T-046, T-047 | 0.1.0-staging.27 |
| [RUN-20261227-02](runs/RUN-20261227-02.md) | `finished` | 2026-12-27 11:41 UTC | T-045 | 0.1.0-staging.26 |
| [RUN-20261227-01](runs/RUN-20261227-01.md) | `finished` | 2026-12-26 17:17 UTC | T-052, T-043 | 0.1.0-staging.25 |
| [RUN-20261225-02](runs/RUN-20261225-02.md) | `finished` | 2026-12-26 06:50 UTC | T-039 | 0.1.0-staging.24 |
| [RUN-20261225-01](runs/RUN-20261225-01.md) | `finished` | 2026-12-24 17:25 UTC | T-038 | 0.1.0-staging.22 |
| [RUN-20261224-01](runs/RUN-20261224-01.md) | `finished` | 2026-12-24 05:21 UTC | T-068, T-037 | 0.1.0-staging.21 |
| [RUN-20261223-01](runs/RUN-20261223-01.md) | `finished` | 2026-12-23 15:11 UTC | T-036 | 0.1.0-staging.20 |
| [RUN-20261222-01](runs/RUN-20261222-01.md) | `finished` | 2026-12-23 03:57 UTC | T-067, T-035, T-034 | 0.1.0-staging.19 |
| [RUN-20261221-01](runs/RUN-20261221-01.md) | `finished` | 2026-12-22 01:44 UTC | T-032, T-033 | 0.1.0-staging.18 |
| [RUN-20261220-01](runs/RUN-20261220-01.md) | `finished` | 2026-12-20T07:41Z | T-065, T-030, T-031 | 0.1.0-staging.17 |
| [RUN-20261219-01](runs/RUN-20261219-01.md) | `finished` | 2026-12-19T08:11Z | T-064, T-028, T-029 | 0.1.0-staging.16 |
| [RUN-20261212-01](runs/RUN-20261212-01.md) | `finished` | 2026-12-18T10:22Z | T-063, T-026, T-027, T-062 | 0.1.0-staging.15 |
| [RUN-20261211-01](runs/RUN-20261211-01.md) | `finished` | 2026-12-11 10:01 UTC | T-025 | 0.1.0-staging.14 |
| [RUN-20261210-01](runs/RUN-20261210-01.md) | `finished` | 2026-12-10 11:21 | T-023, T-024 | 0.1.0-staging.13 |
| [RUN-20261208-02](runs/RUN-20261208-02.md) | `finished` | 2026-12-09 07:11 UTC | T-061, T-022, T-060 | 0.1.0-staging.12 |
| [RUN-20261208-01](runs/RUN-20261208-01.md) | `finished` | 2026-12-08 05:38 UTC | T-020, T-021 | 0.1.0-staging.11 (main 3e8a135, staging.yml 48015401610) |
| [RUN-20261204-01](runs/RUN-20261204-01.md) | `finished` | 2026-12-04 06:28 UTC | T-058, T-019, T-050, T-042 | 0.1.0-staging.10 (main 9d84f64, staging.yml 47336769667) |
| [RUN-20261203-03](runs/RUN-20261203-03.md) | `finished` | 2026-12-03 15:43 UTC | T-015, T-017, T-018 | 0.1.0-staging.9 (main a56d054, staging.yml 47186728427) |
| [RUN-20261203-02](runs/RUN-20261203-02.md) | `finished` | 2026-12-03 08:13 UTC | T-057, T-015, T-016 | 0.1.0-staging.8 (main f5b1463, staging.yml 47087916392) |
| [RUN-20261203-01](runs/RUN-20261203-01.md) | `finished` | 2026-12-03T03:38Z | T-014, T-013 | 0.1.0 (main 2f3bb96, staging.yml 47046652522) |
| [RUN-20261123-02](runs/RUN-20261123-02.md) | `finished` | 2026-11-27T05:29Z | T-012, T-010, T-011, T-056 | - |
| [RUN-20261123-01](runs/RUN-20261123-01.md) | `finished` | 2026-11-23 07:22 UTC | T-009, T-012 | 0.1.0-staging.5 (5) |
| [RUN-20261122-03](runs/RUN-20261122-03.md) | `finished` | 2026-11-23 01:18 UTC | T-007 | 0.1.0-staging.4 (4) |
| [RUN-20261122-02](runs/RUN-20261122-02.md) | `finished` | 2026-11-22T15:54Z | T-007, T-048, T-044, T-002, T-003 | 0.1.0-staging.3 (3) |
| [RUN-20261122-01](runs/RUN-20261122-01.md) | `finished` | 2026-11-22T07:27Z | T-006, T-005, T-001, T-004 | 0.1.0-staging.2 (2) |

## 5. Bài học và ADR

- Bài học ([lessons.md](lessons.md)): 39 bài; 39 `proposed`.
- ADR: 34; 34 `accepted`.

## 6. Sẵn sàng phát hành

<!-- Chỉ từ tài liệu trong repo. Mã quảng cáo thật, cấu hình production và tình trạng trên Google Play
không nằm trong repo: người phát hành kiểm theo docs/ops/release.md. -->

### Quảng cáo

- Bản production cần một mã quảng cáo thật cho mỗi khóa dưới đây (docs/ops/release.md, mục 1.2): `sample_native_small` (native_small), `open_app` (app_open), `open_app_inter` (interstitial), `native_combo` (native_full_screen), `resume` (app_open), `resume_inter` (interstitial), `native_onboarding` (native_step), `projects_empty_native` (native_medium), `projects_bottom` (native_small), `projects_grid` (native_in_collection), `restore_mrec` (banner_mrec), `create_inter` (interstitial), `new_project_native` (native_medium), `settings_bottom` (native_small), `editor_exit_inter` (interstitial), `editor_rw_layer` (rewarded), `editor_rw_brushes` (rewarded), `editor_rw_sounds` (rewarded), `export_options_mrec` (banner_mrec), `export_wait_mrec` (banner_mrec), `export_done_native` (native_medium), `export_interstitial` (interstitial), `export_rw_extra` (rewarded), `lessons_grid` (native_in_collection), `lessons_bottom` (native_small), `lesson_start_inter` (interstitial), `lesson_done_native` (native_medium), `lesson_next_inter` (interstitial), `banner` (khe thanh đáy), `native_collap` (khe thanh đáy).

### Kiểm thủ công chưa đánh dấu

272 mục trong 28 phiên. Người kiểm xong thì đánh dấu [x] trong báo cáo phiên.
- [RUN-20270101-02](runs/RUN-20270101-02.md): Ảnh chuẩn screenshot mới, `feature/lessons/src/test/screenshots/`: `LessonsScreen_open-broken_light.png`, `_dark.png`, `_small.png` (hộp thoại "Couldn't open...
- [RUN-20270101-02](runs/RUN-20270101-02.md): Ảnh so sánh với thiết kế: không ảnh nào trong `docs/features/lessons/design/review/` đổi; trạng thái `open-broken` không có ảnh thiết kế (câu hỏi 2 của plan...
- [RUN-20270101-02](runs/RUN-20270101-02.md): Tiêu chí kiểm tra thủ công (máy thật, Redmi Note 12, bản staging), T-069: dự án 12 fps, nhập video dọc 1080p 30 fps dài hơn 10 giây, đo từ log "Reference:...
- [RUN-20270101-02](runs/RUN-20270101-02.md): Tiêu chí kiểm tra thủ công (máy thật), T-069: nhập video quay bằng máy: khung 1, 13, 25 khớp giây 0, 1, 2, đứng thẳng, đúng màu. Nhập một video HDR: vẫn được,...
- [RUN-20270101-02](runs/RUN-20270101-02.md): Quyết định AI đã tự làm: 4, xem mục trên.
- [RUN-20270101-02](runs/RUN-20270101-02.md): Điểm rà soát mức ghi chú, chưa sửa: (7 dòng con)
- [RUN-20270101-02](runs/RUN-20270101-02.md): Test chập chờn: issue #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator) còn mở, không lặp lại trong phiên. Test của script ở L-038 chưa có issue.
- [RUN-20270101-02](runs/RUN-20270101-02.md): Nhánh cần xóa tay (task đã merge): `claude/T-075-lam-lai-bai-hong`, `claude/T-073-du-an-bai-hoc-hong`, `claude/T-069-nhap-video-nhanh`, và hai nhánh thử...
- [RUN-20270101-01](runs/RUN-20270101-01.md): Ảnh chuẩn screenshot, `feature/editor/src/test/screenshots/`: mới `EditorScreen_timeline-thumbnails_small.png`; ghi lại...
- [RUN-20270101-01](runs/RUN-20270101-01.md): Ảnh so sánh với thiết kế, `docs/features/editor/design/review/`: `EditorScreen_timeline-multiselect` sáng 3,4%, tối 9,2%. Hình trong khung nhỏ đúng vị trí và...
- [RUN-20270101-01](runs/RUN-20270101-01.md): Tiêu chí kiểm tra thủ công (máy thật, TalkBack), T-066: mở dự án có từ 5 khung, đưa tiêu điểm vào khung 2, nhấn đúp rồi giữ: thanh chọn hiện, chỉ khung 2 được...
- [RUN-20270101-01](runs/RUN-20270101-01.md): Điểm rà soát mức ghi chú, chưa sửa (T-072 chỉ có ghi chú về nhật ký, về ảnh giả `Proxy` mà plan để nguyên, và về một test đã xanh ở CI): (4 dòng con)
- [RUN-20270101-01](runs/RUN-20270101-01.md): Test chập chờn: #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator) lặp lại trong phiên, ở lần chạy `main-guard` 53139243286 của T-072 (chỉ sửa...
- [RUN-20270101-01](runs/RUN-20270101-01.md): Nhánh cần xóa tay: `claude/T-072-anh-gia-khong-mockk`, `claude/T-066-talkback-chon-khung`, `claude/T-059-hinh-khung-nho`, và ba nhánh thử `trial/` cùng tên...
- [RUN-20261231-01](runs/RUN-20261231-01.md): Ảnh chuẩn screenshot, `feature/lessons/src/test/screenshots/`: mới `LessonsScreen_listGridAd_small.png`,...
- [RUN-20261231-01](runs/RUN-20261231-01.md): Ảnh so sánh với thiết kế, `docs/features/lessons/design/review/`: `LessonDoneScreen` 2.2% tới 7.8%, `LessonsScreen_list` sáng 2.9%, tối 7.4%. Chữ, thứ tự, vai...
- [RUN-20261231-01](runs/RUN-20261231-01.md): Tiêu chí kiểm tra thủ công (máy thật, sau T-049 và T-054), T-053: làm xong bài 1, xem màn Hoàn thành; xuất rồi "Back"; "Next lesson"; đóng: thẻ bài 1 có...
- [RUN-20261231-01](runs/RUN-20261231-01.md): Tiêu chí kiểm tra thủ công (máy thật, quảng cáo thật, sau T-054): (2 dòng con)
- [RUN-20261231-01](runs/RUN-20261231-01.md): Quyết định AI đã tự làm: 5, xem mục trên.
- [RUN-20261231-01](runs/RUN-20261231-01.md): Điểm rà soát mức ghi chú của T-051, chưa sửa (suy từ code): chỗ nhớ của danh sách có thể lệch một lần khi chiều cao đổi giữa lúc kéo rồi trở lại, hay khi bề...
- [RUN-20261231-01](runs/RUN-20261231-01.md): Điểm rà soát mức ghi chú của T-053, chưa sửa: (5 dòng con)
- [RUN-20261231-01](runs/RUN-20261231-01.md): Spec bài học mục 6 chưa ghi giá trị `unknown` của `group` (ghi chú từ lúc duyệt danh sách).
- [RUN-20261231-01](runs/RUN-20261231-01.md): Test chập chờn: #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator), có trước phiên.
- [RUN-20261231-01](runs/RUN-20261231-01.md): Nhánh cần xóa tay: `claude/T-051-quang-cao-bai-hoc`, `claude/T-053-hoan-thanh-bai-hoc`, `trial/T-051-quang-cao-bai-hoc`.
- [RUN-20261228-01](runs/RUN-20261228-01.md): Ảnh chuẩn screenshot mới, `feature/export/src/test/screenshots/`: `ExportScreen_done_{light,dark,small,unfolded,landscape}.png`,...
- [RUN-20261228-01](runs/RUN-20261228-01.md): Ảnh so sánh với thiết kế, `docs/features/export/design/review/`: `done` sáng 3.2%, tối 7.5%. Chữ, thứ tự, vai trò màu đúng; phần lệch chính là khung quảng cáo...
- [RUN-20261228-01](runs/RUN-20261228-01.md): Tiêu chí kiểm tra thủ công (máy thật), T-046: (3 dòng con)
- [RUN-20261228-01](runs/RUN-20261228-01.md): Tiêu chí kiểm tra thủ công (máy Android 8 hay 9), T-047: từ chối, "Allow", từ chối hẳn, "Open settings", cho phép, quay lại thì xuất ngay và không có quảng cáo...
- [RUN-20261228-01](runs/RUN-20261228-01.md): Trang app trên Play có thêm quyền `WRITE_EXTERNAL_STORAGE`, chỉ với Android 9 trở xuống (T-047).
- [RUN-20261228-01](runs/RUN-20261228-01.md): Quyết định AI đã tự làm: 4, xem mục trên.
- [RUN-20261228-01](runs/RUN-20261228-01.md): Điểm rà soát mức ghi chú của T-046, chưa sửa (suy từ code, chưa tái hiện): (3 dòng con)
- [RUN-20261228-01](runs/RUN-20261228-01.md): Điểm rà soát mức ghi chú của T-047, chưa sửa: (4 dòng con)
- [RUN-20261228-01](runs/RUN-20261228-01.md): Test chập chờn: #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator), có trước phiên.
- [RUN-20261228-01](runs/RUN-20261228-01.md): Nhánh cần xóa tay: `claude/T-046-luu-thu-vien`, `claude/T-047-quyen-luu`, `trial/T-046-luu-thu-vien`, `trial/T-047-quyen-luu`.
- [RUN-20261227-02](runs/RUN-20261227-02.md): Ảnh chuẩn screenshot mới, `feature/export/src/test/screenshots/`: `ExportScreen_exporting_{light,dark,small,unfolded,landscape}.png`,...
- [RUN-20261227-02](runs/RUN-20261227-02.md): Ảnh so sánh với thiết kế, `docs/features/export/design/review/`: `exporting` sáng 0.9%, tối 1.3%; `error` sáng 2.5%, tối 2.7%. Rà soát độc lập: chữ, thứ tự,...
- [RUN-20261227-02](runs/RUN-20261227-02.md): Tiêu chí kiểm tra thủ công (máy thật), T-045: (4 dòng con)
- [RUN-20261227-02](runs/RUN-20261227-02.md): Điểm rà soát mức ghi chú của T-045, chưa sửa: (5 dòng con)
- [RUN-20261227-02](runs/RUN-20261227-02.md): Test chập chờn: #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator), có trước phiên.
- [RUN-20261227-01](runs/RUN-20261227-01.md): Ảnh chuẩn screenshot mới, `feature/lessons/src/test/screenshots/`: `LessonsScreen_opening_{light,dark}.png`, `LessonsScreen_open-failed_{light,dark,small}.png`.
- [RUN-20261227-01](runs/RUN-20261227-01.md): Ảnh so sánh với thiết kế, `docs/features/lessons/design/review/`: `opening` 2.0%, `open-failed` sáng 3.0%, tối 2.7%. Rà soát độc lập: chữ, thứ tự, vai trò màu,...
- [RUN-20261227-01](runs/RUN-20261227-01.md): Tiêu chí kiểm tra thủ công (máy thật): T-052 làm trọn một bài, đóng rồi mở lại đúng bước (chờ T-049); T-043 xem file MP4, tiếng khớp hình, thời gian xuất 1080p...
- [RUN-20261227-01](runs/RUN-20261227-01.md): Quyết định AI đã tự làm: 1, xem mục trên.
- [RUN-20261227-01](runs/RUN-20261227-01.md): Điểm rà soát mức ghi chú của T-043, chưa sửa: (4 dòng con)
- [RUN-20261227-01](runs/RUN-20261227-01.md): Test chập chờn: #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator), có trước phiên.
- [RUN-20261225-02](runs/RUN-20261225-02.md): Ảnh chuẩn screenshot mới, `feature/editor/src/test/screenshots/`: `EditorScreen_lesson-step_{light,dark,small}.png`.
- [RUN-20261225-02](runs/RUN-20261225-02.md): Ảnh so sánh với thiết kế, `docs/features/editor/design/review/`: `lesson-step` sáng 5.0%, tối 7.9%. Rà soát độc lập: chữ, thứ tự, vai trò màu, số đo thẻ khớp;...
- [RUN-20261225-02](runs/RUN-20261225-02.md): Tiêu chí kiểm tra thủ công (máy thật), chờ T-052 có lối mở bài: làm trọn một bài (vẽ theo nét đỏ, "Show me", "Next step", đóng rồi mở lại đúng bước); TalkBack...
- [RUN-20261225-02](runs/RUN-20261225-02.md): Quyết định AI đã tự làm: 1, xem mục trên.
- [RUN-20261225-02](runs/RUN-20261225-02.md): Điểm rà soát mức ghi chú, chưa sửa, cần người quyết trước T-052: (2 dòng con)
- [RUN-20261225-02](runs/RUN-20261225-02.md): Test chập chờn: #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator), có trước phiên.
- [RUN-20261225-01](runs/RUN-20261225-01.md): Lời chín bước (người): cài mới bản staging, đi qua 9 bước bằng tiếng Anh rồi tiếng Việt; mở lại bằng "Replay tour" trong menu "thêm".
- [RUN-20261225-01](runs/RUN-20261225-01.md): TalkBack (máy thật): bước mới được đọc lên; bấm được "Next" và "Skip tour"; vuốt qua các nút phía sau và bấm đúp thì không có gì xảy ra.
- [RUN-20261225-01](runs/RUN-20261225-01.md): Ảnh chuẩn screenshot mới, `feature/editor/src/test/screenshots/`: `EditorScreen_tour_{light,dark,small}.png`.
- [RUN-20261225-01](runs/RUN-20261225-01.md): Ảnh so sánh với thiết kế, `docs/features/editor/design/review/`: `tour` sáng 18.7%, tối 16.9%. Rà soát độc lập: chữ, thứ tự, vai trò màu, viền và vị trí thẻ...
- [RUN-20261225-01](runs/RUN-20261225-01.md): Câu khẳng định cũ viết lại, đúng câu viết sẵn ở mục 3.5 của plan (PR #156): `EditorGuidesTest.replayTour_closesMenu_showsFirstStep` (tên cũ...
- [RUN-20261225-01](runs/RUN-20261225-01.md): Quyết định AI đã tự làm: 1, xem mục trên.
- [RUN-20261225-01](runs/RUN-20261225-01.md): Điểm rà soát mức ghi chú, chưa sửa: (2 dòng con)
- [RUN-20261225-01](runs/RUN-20261225-01.md): Test chập chờn: #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator), có trước phiên.
- [RUN-20261224-01](runs/RUN-20261224-01.md): **Quyết định cho T-037 (điểm nên sửa của rà soát, chưa sửa):** đang ở công cụ camera mà bấm phát thì canvas hiện cảnh ở gốc trong lúc chờ khung phát đầu tiên,...
- [RUN-20261224-01](runs/RUN-20261224-01.md): Ảnh chuẩn screenshot mới, `feature/editor/src/test/screenshots/`: `EditorScreen_camera_{light,dark,small}.png`.
- [RUN-20261224-01](runs/RUN-20261224-01.md): Ảnh so sánh với thiết kế, `docs/features/editor/design/review/`: `camera` sáng 3.9%, tối 6.8%. Rà soát độc lập: chữ, thứ tự, vai trò màu khớp; lệch vì không có...
- [RUN-20261224-01](runs/RUN-20261224-01.md): Tiêu chí kiểm tra thủ công trên máy thật, bản staging, T-068 (các bước đủ ở mục 4 của plan): (5 dòng con)
- [RUN-20261224-01](runs/RUN-20261224-01.md): Tiêu chí kiểm tra thủ công trên máy thật, bản staging, T-037: (2 dòng con)
- [RUN-20261224-01](runs/RUN-20261224-01.md): Bước chung cho hai task: phát dự án có camera và nhiều âm, bấm Home rồi quay lại.
- [RUN-20261224-01](runs/RUN-20261224-01.md): Câu khẳng định cũ viết lại, đúng câu viết sẵn ở mục 3.5 của hai plan: (2 dòng con)
- [RUN-20261224-01](runs/RUN-20261224-01.md): Quyết định AI đã tự làm: 1, xem mục trên.
- [RUN-20261224-01](runs/RUN-20261224-01.md): Điểm rà soát mức ghi chú, chưa sửa (tìm ra bằng đọc code, chưa chạy thử): (5 dòng con)
- [RUN-20261224-01](runs/RUN-20261224-01.md): Test chập chờn: #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator), có trước phiên.
- [RUN-20261223-01](runs/RUN-20261223-01.md): Ảnh chuẩn screenshot mới, `feature/editor/src/test/screenshots/`: `EditorScreen_reference_{light,dark,small}.png`, `EditorScreen_reference-importing_light.png`...
- [RUN-20261223-01](runs/RUN-20261223-01.md): Ảnh so sánh với thiết kế, `docs/features/editor/design/review/`: `reference` sáng 9.6%, tối 12.2%. Lệch chủ yếu do canvas dịch lên khi không có dải quảng cáo;...
- [RUN-20261223-01](runs/RUN-20261223-01.md): Tiêu chí kiểm tra thủ công trên máy thật, bản staging, T-036 (các bước đủ ở mục 4 của plan): (5 dòng con)
- [RUN-20261223-01](runs/RUN-20261223-01.md): Câu khẳng định cũ viết lại, đúng câu viết sẵn ở mục 3.5 của plan, PR #144: (2 dòng con)
- [RUN-20261223-01](runs/RUN-20261223-01.md): Quyết định AI đã tự làm: 1, xem mục trên.
- [RUN-20261223-01](runs/RUN-20261223-01.md): Điểm rà soát mức ghi chú của T-036, chưa sửa (tìm ra bằng đọc code, chưa chạy thử): (6 dòng con)
- [RUN-20261223-01](runs/RUN-20261223-01.md): Test chập chờn: #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator), có trước phiên.
- [RUN-20261223-01](runs/RUN-20261223-01.md): Phản hồi mới FB-20261223-05 (thẻ mời gói âm thanh trên màn 320 dp): chủ feature phân loại.
- [RUN-20261222-01](runs/RUN-20261222-01.md): Ảnh chuẩn screenshot mới hay ghi lại, `feature/editor/src/test/screenshots/`: (3 dòng con)
- [RUN-20261222-01](runs/RUN-20261222-01.md): Ảnh so sánh với thiết kế, `docs/features/editor/design/review/`: `playing` sáng 2.0%, tối 7.8%; `sound-locked` sáng 3.1%, tối 6.0%; `sound` sáng 5.6%, tối...
- [RUN-20261222-01](runs/RUN-20261222-01.md): Tiêu chí kiểm tra thủ công trên máy thật, bản staging: (4 dòng con)
- [RUN-20261222-01](runs/RUN-20261222-01.md): Câu khẳng định cũ viết lại, đúng câu viết sẵn ở mục 3.5 của plan T-035, PR #137: (2 dòng con)
- [RUN-20261222-01](runs/RUN-20261222-01.md): Quyết định AI đã tự làm: 2, xem mục trên.
- [RUN-20261222-01](runs/RUN-20261222-01.md): Điểm rà soát mức ghi chú, chưa sửa (suy từ code, chưa chạy thử): (17 dòng con)
- [RUN-20261222-01](runs/RUN-20261222-01.md): FB-20261222-01 còn `triaged`: T-067 đã sửa, người kiểm trên máy rồi chuyển trạng thái.
- [RUN-20261222-01](runs/RUN-20261222-01.md): Ngân sách kịch bản emulator: tổng `timeout:` của 8 tệp là 1720 giây, vượt `DEVICE_SCENARIOS_BUDGET` 1600, như phiên trước. Lần này cả lượt chạy 934 giây....
- [RUN-20261222-01](runs/RUN-20261222-01.md): Test chập chờn: #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator), có trước phiên.
- [RUN-20261221-01](runs/RUN-20261221-01.md): Ảnh chuẩn screenshot mới, `feature/editor/src/test/screenshots/`: (2 dòng con)
- [RUN-20261221-01](runs/RUN-20261221-01.md): Ảnh so sánh với thiết kế, `docs/features/editor/design/review/`: `sound` sáng 4,1 %, tối 7,0 %. Rà soát độc lập: chữ, thứ tự, biểu tượng và màu khớp; lệch chủ...
- [RUN-20261221-01](runs/RUN-20261221-01.md): Data safety trên Play Console: khai báo ghi âm trước lần phát hành có T-032 (câu 7 của plan).
- [RUN-20261221-01](runs/RUN-20261221-01.md): T-055: đưa bộ hiệu ứng lên R2 staging theo luật ở mục 6 của plan T-033: tệp âm thanh trước, `index.json` sau cùng, không ghi đè. Đưa sai thì bộ hiệu ứng hỏng...
- [RUN-20261221-01](runs/RUN-20261221-01.md): Tiêu chí kiểm tra thủ công trên máy thật, bản staging: (4 dòng con)
- [RUN-20261221-01](runs/RUN-20261221-01.md): Câu khẳng định cũ viết lại (ADR-0031). Cả bốn đúng câu viết sẵn ở mục 3.5 của plan đã duyệt: (4 dòng con)
- [RUN-20261221-01](runs/RUN-20261221-01.md): Quyết định AI đã tự làm: 7, xem mục trên.
- [RUN-20261221-01](runs/RUN-20261221-01.md): Điểm rà soát mức ghi chú, chưa sửa: (13 dòng con)
- [RUN-20261221-01](runs/RUN-20261221-01.md): `docs/ops/ads-guide.md` ghi "danh sách 11 quyền" của `MergedManifestTest`; nay là 12 (câu 13 của plan T-032). Tài liệu của dự án mẫu, phiên không sửa.
- [RUN-20261221-01](runs/RUN-20261221-01.md): Ngân sách kịch bản emulator: tổng `timeout:` của 8 tệp là 1720 giây, vượt `DEVICE_SCENARIOS_BUDGET` 1600. Phiên giữ nguyên theo câu 10 của T-033. Lần này cả...
- [RUN-20261221-01](runs/RUN-20261221-01.md): Test chập chờn: #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator), có trước phiên.
- [RUN-20261220-01](runs/RUN-20261220-01.md): Ảnh chuẩn screenshot mới: (2 dòng con)
- [RUN-20261220-01](runs/RUN-20261220-01.md): Ảnh so sánh với thiết kế, `docs/features/editor/design/review/`: (3 dòng con)
- [RUN-20261220-01](runs/RUN-20261220-01.md): Tiêu chí kiểm tra thủ công trên máy thật: (7 dòng con)
- [RUN-20261220-01](runs/RUN-20261220-01.md): Câu khẳng định cũ viết lại (ADR-0031). Cả ba đúng câu viết sẵn ở mục 3.5 của plan đã duyệt: (3 dòng con)
- [RUN-20261220-01](runs/RUN-20261220-01.md): Quyết định AI đã tự làm: 1, xem mục trên.
- [RUN-20261220-01](runs/RUN-20261220-01.md): Điểm rà soát mức ghi chú: (11 dòng con)
- [RUN-20261220-01](runs/RUN-20261220-01.md): Test chập chờn: #51 `AppLaunchTest.appStarts_andReachesStartScreen` (emulator), mở từ 2026-11-30, có trước phiên.
- [RUN-20261219-01](runs/RUN-20261219-01.md): Ảnh chuẩn screenshot mới hay ghi lại, tất cả trong `feature/editor/src/test/screenshots/`: (3 dòng con)
- [RUN-20261219-01](runs/RUN-20261219-01.md): Ảnh so sánh với thiết kế, trong `docs/features/editor/design/review/`: (2 dòng con)
- [RUN-20261219-01](runs/RUN-20261219-01.md): Tiêu chí kiểm tra thủ công: (3 dòng con)
- [RUN-20261219-01](runs/RUN-20261219-01.md): Kịch bản emulator lỗi: `T-025-hinh-va-chu.txt` lỗi ở bước 49 `expect str=editor_layers_free_short`. Phản hồi FB-20261219-01, mức `nang`: lỗi của kịch bản...
- [RUN-20261219-01](runs/RUN-20261219-01.md): `DEVICE_SCENARIOS_BUDGET` giữ 1600 giây (ADR-0032/L1, theo danh sách chạy). Sau đợt này, tổng `timeout:` của 8 tệp là 1650 giây. Tệp chạy cuối...
- [RUN-20261219-01](runs/RUN-20261219-01.md): Sửa thiết kế sau T-028: `design/README.md` mục 5 vẫn ghi "thẻ mời trong bảng công cụ" cho `editor_rw_layer`, và ảnh `layer-locked` vẫn có nút "Not now". Spec...
- [RUN-20261219-01](runs/RUN-20261219-01.md): Câu khẳng định cũ viết lại (ADR-0031), cả hai theo câu viết sẵn ở mục 3.5 của plan: (6 dòng con)
- [RUN-20261219-01](runs/RUN-20261219-01.md): Điểm rà soát mức ghi chú: (14 dòng con)
- [RUN-20261219-01](runs/RUN-20261219-01.md): Xóa tay ba nhánh đã merge mà script không xóa được: `claude/T-064-nen-tay-nam`, `claude/T-028-mo-layer`, `claude/T-029-onion-skin`. Có thể xóa các nhánh...
- [RUN-20261219-01](runs/RUN-20261219-01.md): Test chập chờn: issue #51 `flaky: AppLaunchTest > appStarts_andReachesStartScreen` (emulator) còn mở từ trước. Không lần `main-guard` nào trong phiên bị nó làm...
- [RUN-20261212-01](runs/RUN-20261212-01.md): Điểm nên sửa của T-062 chưa sửa (mâu thuẫn với plan): `EditorCanvas.kt` nền tay nắm vùng chọn viết cứng `android.graphics.Color.WHITE`; thiết kế...
- [RUN-20261212-01](runs/RUN-20261212-01.md): Ảnh chuẩn screenshot mới (14): T-026 `EditorScreen_more-menu_light`, `_dark`, `_small`, `EditorScreen_ruler_light`, `_dark`, `EditorScreen_symmetry_light`,...
- [RUN-20261212-01](runs/RUN-20261212-01.md): Ảnh so sánh với thiết kế, `docs/features/editor/design/review/`: more-menu 6,5% / 16,7%, ruler 4,7% / 10,4%, symmetry 4,3% / 10,0%, layers 3,4% / 6,3%,...
- [RUN-20261212-01](runs/RUN-20261212-01.md): Tiêu chí kiểm tra thủ công trên máy thật: T-027 kéo tay nắm đổi thứ tự layer bằng ngón tay, nét vẽ trên layer ẩn hiện tạm khi kéo rồi biến mất khi nhấc ngón...
- [RUN-20261212-01](runs/RUN-20261212-01.md): Kịch bản emulator: xem mục Kiểm thử trên máy ảo. Tổng `timeout` sau đợt vượt `DEVICE_SCENARIOS_BUDGET` 1600 (trần ADR-0032/L1), phiên giữ 1600 như danh sách...
- [RUN-20261212-01](runs/RUN-20261212-01.md): Câu khẳng định cũ viết lại (ADR-0031), đều theo câu viết sẵn ở mục 3.5: T-063 `GapFillTest.tapOnLine_takesTheConnectedLineOnly`,...
- [RUN-20261212-01](runs/RUN-20261212-01.md): Quyết định AI đã tự làm: 3, xem mục trên.
- [RUN-20261212-01](runs/RUN-20261212-01.md): Điểm rà soát mức ghi chú: T-063 nhánh `redo` sau `pack` của `FillStep` chưa có test; T-026 `ruler_dragEnd_rotates` dùng `abs(angle) > 1f` với góc trong...
- [RUN-20261212-01](runs/RUN-20261212-01.md): Bốn nhánh task (`claude/T-063-to-trung-net`, `claude/T-026-menu-them`, `claude/T-027-layer`, `claude/T-062-chon-vung`) script merge không xóa được: người xóa...
- [RUN-20261212-01](runs/RUN-20261212-01.md): Hạn mức Actions: mục Kiểm tra trước khi duyệt còn để trống số phút còn lại.
- [RUN-20261211-01](runs/RUN-20261211-01.md): Ảnh chuẩn screenshot mới (T-025): `feature/editor/src/test/screenshots/EditorScreen_tool-shape_{light,dark,small}.png`,...
- [RUN-20261211-01](runs/RUN-20261211-01.md): Ảnh so sánh với thiết kế (T-025): `docs/features/editor/design/review/EditorScreen_tool-{shape,text}_{light,dark}_compare.png`. (2 dòng con)
- [RUN-20261211-01](runs/RUN-20261211-01.md): Tiêu chí kiểm tra thủ công (máy thật, người) của T-025, theo mục 4 của plan: (3 dòng con)
- [RUN-20261211-01](runs/RUN-20261211-01.md): Điểm rà soát mức ghi chú (T-025):
- [RUN-20261211-01](runs/RUN-20261211-01.md): Câu hỏi của plan T-025 cần trả lời rõ: (3 dòng con)
- [RUN-20261211-01](runs/RUN-20261211-01.md): Nhánh `claude/T-025-hinh-va-chu`: `merge-if-green.sh` không xóa được sau khi merge (L-092), người xóa tay. Nhánh `trial/T-025-hinh-chu` giờ có thể xóa.
- [RUN-20261211-01](runs/RUN-20261211-01.md): Test chập chờn: issue #51 `flaky` vẫn mở (AppLaunchTest > appStarts_andReachesStartScreen, emulator), mở từ 2026-11-30, không do phiên này.
- [RUN-20261210-01](runs/RUN-20261210-01.md): Ảnh chuẩn screenshot mới: `feature/editor/src/test/screenshots/EditorScreen_brush-locked_light.png`, `_dark.png`, `_small.png` (T-023);...
- [RUN-20261210-01](runs/RUN-20261210-01.md): Ảnh chuẩn ghi lại theo plan: `EditorScreen_tool-brush_light.png`, `_dark.png`, `_small.png` (lưới 12 ô có 4 dấu khóa, T-023 câu hỏi 4).
- [RUN-20261210-01](runs/RUN-20261210-01.md): Ảnh so sánh với thiết kế: `docs/features/editor/design/review/`: `brush-locked` lệch 25,0% (sáng) và 23,5% (tối) vì ảnh thiết kế có dải native và bảng bị cắt...
- [RUN-20261210-01](runs/RUN-20261210-01.md): Tiêu chí kiểm tra thủ công (máy thật, người): T-023 mục 4 của plan (quảng cáo có thưởng thật mở gói 24 giờ, đóng quảng cáo trước khi thưởng thì cọ vẫn khóa);...
- [RUN-20261210-01](runs/RUN-20261210-01.md): Kịch bản emulator lỗi hay bỏ qua: xem mục Kiểm thử trên máy ảo.
- [RUN-20261210-01](runs/RUN-20261210-01.md): Quyết định AI đã tự làm: 3, xem mục trên.
- [RUN-20261210-01](runs/RUN-20261210-01.md): Điểm rà soát mức ghi chú: T-023 (6, mô tả PR #94): nhất là giả thuyết `open()` coi gói đóng khi lần đọc DataStore đầu lỗi (cọ nâng cao còn hạn về "Pencil", ngữ...
- [RUN-20261210-01](runs/RUN-20261210-01.md): Test chập chờn: issue `flaky` #51 (`AppLaunchTest.appStarts_andReachesStartScreen`, emulator) đang mở từ 2026-11-30, không do phiên; `main-guard` của hai lần...
- [RUN-20261210-01](runs/RUN-20261210-01.md): Xóa tay hai nhánh đã merge mà `merge-if-green.sh` không xóa được: `claude/T-023-goi-co-nang-cao`, `claude/T-024-to-mau-khong-tran` (L-092).
- [RUN-20261208-02](runs/RUN-20261208-02.md): Ảnh chuẩn screenshot mới, T-022: bảng "Brush" mở trên màn vẽ, `feature/editor/src/test/screenshots/EditorScreen_tool-brush_light.png`,...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Ảnh chuẩn screenshot mới, T-060: bảng "Eraser" và bảng "Color", `feature/editor/src/test/screenshots/EditorScreen_tool-eraser_light.png`,...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Ảnh so sánh với thiết kế, `docs/features/editor/design/review/`: tool-brush sáng 6,9%, tối 10,1% (T-022); tool-eraser 4,8% và 8,1%, color-picker 6,0% và 10,0%...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Tiêu chí kiểm tra thủ công (máy thật), T-022, mục 4 của plan: bút có lực (lực bút bật và tắt theo từng cọ, nét đổi độ dày theo lực; ngón tay luôn lực 1), độ...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Tiêu chí kiểm tra thủ công (máy thật), T-060, mục 4 của plan: tẩy mềm cỡ lớn kéo mượt, "Erase on all layers" chỉ tẩy layer đang hiện và hoàn tác một bước; hút...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Quyết định AI đã tự làm: 5, xem mục trên.
- [RUN-20261208-02](runs/RUN-20261208-02.md): Điểm rà soát mức ghi chú, T-061 (1): `armTimer()` khi mở lại khung giữ trong bộ nhớ chưa có test (mục 4 của plan đã nêu, người duyệt chấp nhận).
- [RUN-20261208-02](runs/RUN-20261208-02.md): Điểm rà soát mức ghi chú, T-061 (2), khe hẹp chưa tái hiện: `EditorViewModel.saveRound` tính `notPacked` ngay sau `joinAll()`; việc nén của `keepStrokes` bắt...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Điểm rà soát mức ghi chú, T-061 (3): chuỗi hỏng kép hiếm (nén ô của khung đang mở hỏng sau khi vẽ thêm và rời khung, rồi nén của `keepStrokes` lại được) báo...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Điểm rà soát mức ghi chú, T-022 (2): ảnh ghép tối, nền canvas trên thiết kế màu kem, ảnh chuẩn trắng; màu lấy theo nền dự án của dữ liệu test, có từ trước...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Điểm rà soát mức ghi chú, T-022 (3): `EditorViewModel.open()` đọc lại `sheet` từ `SavedStateHandle` mà không kiểm công cụ. Rà soát T-060 xét lại sau khi có...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Điểm rà soát mức ghi chú, T-022 (4): `StrokeRasterizer.paintFor` tạo `BlurMaskFilter` mỗi lần vẽ, `FrameContent.drawErasing` mở lớp cỡ cả khung mỗi khung hình...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Điểm rà soát mức ghi chú, T-060 (1): dự án của `eraseAll_noMemoryForPatch_clearsHistory` có layer dưới trống, nên `EraseAllStep` chỉ có một bước con; đột biến...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Điểm rà soát mức ghi chú, T-060 (3), thiết kế: công tắc "Erase on all layers" khi tắt là `Switch` mặc định Material 3 (rãnh có viền, núm 16 dp màu `outline`);...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Điểm rà soát mức ghi chú, T-060 (4), thiết kế: ảnh `color-picker`, công cụ cọ hiện dạng được chọn, thiết kế không tô công cụ nào; màn vẽ luôn có một công cụ...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Điểm rà soát mức ghi chú, T-060 (5): lớp phủ khi menu "thêm" mở chỉ phủ vùng làm việc; chạm dòng thời gian lúc menu mở vẫn đổi khung, menu vẫn mở. Plan để...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Test chập chờn: issue `flaky` #51 đang mở từ trước phiên (`AppLaunchTest > appStarts_andReachesStartScreen`, emulator; cập nhật gần nhất 2026-12-04). Phiên này...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Ba nhánh task chưa xóa sau merge: `merge-if-green.sh` in "không xóa được nhánh" cho `claude/T-061-thieu-bo-nho`, `claude/T-022-co-tay-chon-mau`,...
- [RUN-20261208-02](runs/RUN-20261208-02.md): Token của phiên chưa vào `docs/metrics/token-usage.csv` (mục Token, L-020).
- [RUN-20261208-01](runs/RUN-20261208-01.md): Ảnh chuẩn screenshot mới, T-020: màn vẽ, dòng phụ "Frame 12 / 48 · unsaved", `feature/editor/src/test/screenshots/EditorScreen_drawing-not-saved_light.png`. Rà...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Ảnh chuẩn screenshot mới, T-021: màn vẽ, hai nút hoàn tác và làm lại mờ, `feature/editor/src/test/screenshots/EditorScreen_drawing-nothing-to-undo_light.png`....
- [RUN-20261208-01](runs/RUN-20261208-01.md): Tiêu chí kiểm tra thủ công (máy thật), T-020, KB-16 tiêu chí 2: bản staging, mở một dự án, vẽ vài nét, chờ dòng phụ về "saved", vẽ thêm một nét rồi trong 5...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Tiêu chí kiểm tra thủ công (máy thật), T-020, KB-16 tiêu chí 3: vẽ một nét rồi bấm Home ngay; `adb logcat -v threadtime | grep ' VGL\.'` có dòng...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Tiêu chí kiểm tra thủ công (máy thật), T-020, máy đầy: làm đầy bộ nhớ tới khi còn dưới 1 MB, vẽ: sau nhiều nhất 25 giây có thông báo bộ nhớ đầy, dòng phụ...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Tiêu chí kiểm tra thủ công (máy thật), T-021, bộ nhớ khi lịch sử đầy: bản staging, dự án 1080p, vẽ 50 nét phủ gần cả canvas, hoàn tác 50 lần rồi làm lại 50...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Chữ mới của T-020 (người viết nội dung, plan câu hỏi 2): sáu chuỗi mới trong `feature/editor/src/main/res/values/strings.xml` và `values-vi/strings.xml`.
- [RUN-20261208-01](runs/RUN-20261208-01.md): Quyết định AI đã tự làm: 7, xem mục trên.
- [RUN-20261208-01](runs/RUN-20261208-01.md): Điểm rà soát mức ghi chú, T-020 (1): `EditorViewModel.saveRound`, `onBackClick`: khi không chép được ô (`Bitmap.copy` trả `null`, máy hết bộ nhớ) thì không có...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Điểm rà soát mức ghi chú, T-020 (2): ảnh thu nhỏ ở danh sách có thể cũ khi lần ghi chạy lúc danh sách đang hiện (lần ghi của `onCleared`): `saveCells` phát lại...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Điểm rà soát mức ghi chú, T-020 (3): `leaveUnsavedArmed` chỉ tắt khi một lần ghi được; sau một lần quay lại lỗi, vẽ tiếp lâu mà đồng hồ vẫn lỗi (im lặng) thì...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Điểm rà soát mức ghi chú, T-020 (4): `GONE` tới từ lần quay lại thì thông báo "This project no longer exists." không kịp thấy, vì màn rời ngay (đúng plan).
- [RUN-20261208-01](runs/RUN-20261208-01.md): Điểm rà soát mức ghi chú, T-020 (5): `DefaultEditorRepository.encode` bỏ qua giá trị trả về của `Bitmap.compress`; từ T-020 kết quả được ghi xuống đĩa,...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Điểm rà soát mức ghi chú, T-020 (6): plan mục 4, bước đối chứng "bỏ nhánh `saveJob?.takeIf`" nêu sai tên test đỏ (L-019).
- [RUN-20261208-01](runs/RUN-20261208-01.md): Điểm rà soát mức ghi chú, T-021 (1): `EditorViewModel.applyStep`: `dropUndo()` (khi `prepare` trả `false`) chạy trước phép so số thế hệ; một mắt của lần mở...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Điểm rà soát mức ghi chú, T-021 (2): hoàn tác nét đầu tiên trên ô trống để lại ảnh trong suốt cả canvas (8 MB ở 1080p) với `edited = true`, nên tự lưu ghi một...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Điểm rà soát mức ghi chú, T-021 (3): `CellPatch` chép ảnh vùng bằng `Bitmap.createBitmap` trên luồng chính cho mỗi nét (tới 8 MB), ném `OutOfMemoryError` khi...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Test chập chờn: issue `flaky` #51 đang mở từ trước phiên (`AppLaunchTest > appStarts_andReachesStartScreen`, emulator; cập nhật gần nhất 2026-12-04). Phiên này...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Hai nhánh task chưa xóa sau merge: `merge-if-green.sh` in "không xóa được nhánh" cho `claude/T-020-tu-luu-khoi-phuc` và `claude/T-021-hoan-tac-lam-lai`; người...
- [RUN-20261208-01](runs/RUN-20261208-01.md): Token của phiên chưa vào `docs/metrics/token-usage.csv` (mục Token, L-020).
- [RUN-20261204-01](runs/RUN-20261204-01.md): Không phát production từ lúc T-019 merge tới khi có T-020: rời màn vẽ là mất nét, dòng "saved" trên đầu màn vẫn hiện (câu hỏi 1 mục 8 của plan T-019, đã...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Ảnh chuẩn screenshot ghi lại, T-058 (2 ảnh, `feature/onboarding/src/test/screenshots/`): `OnboardingScreen_page-2_small` (hình nhỏ hơn, đọc hết mô tả),...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Ảnh chuẩn screenshot mới, T-019 (1 ảnh, `feature/editor/src/test/screenshots/`): `EditorScreen_drawing-strokes_light`
- [RUN-20261204-01](runs/RUN-20261204-01.md): Ảnh chuẩn screenshot mới, T-050 (9 ảnh, `feature/lessons/src/test/screenshots/`): `LessonsScreen_list_light`, `_dark`, `LessonsScreen_loading_light`, `_dark`,...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Ảnh chuẩn screenshot mới, T-042 (6 ảnh, `feature/export/src/test/screenshots/`): `ExportScreen_options_light`, `_dark`, `_small`, `_small_end`, `_landscape`,...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Ảnh so sánh với thiết kế: lessons, `docs/features/lessons/design/review/` (list 2,4% sáng và 2,9% tối, loading 1,0%, error 5,5%; rà soát: chữ, thứ tự, vai trò...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Tiêu chí kiểm tra thủ công (máy thật, người): các dòng "Kiểm tra thủ công" ở mục 4 của các plan. T-019: hai ngón thật, vẽ nhanh và nét dài 20 giây, bút cảm...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Quyết định AI đã tự làm: 8, xem mục trên; cần xem nhất là hai thay đổi ở file test sau commit test của T-050
- [RUN-20261204-01](runs/RUN-20261204-01.md): Điểm rà soát mức ghi chú, T-058: dư địa ở 360 × 568 chỉ khoảng 2 dp (đổi câu chữ, phông hay chiều cao thẻ thêm một dòng thì...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Điểm rà soát mức ghi chú, T-019: vùng canvas rộng 0 px (vùng làm việc cao từ 16 dp trở xuống) thì `EditorCanvas.add` chia cho 0, điểm thành NaN hay vô hạn, có...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Điểm rà soát mức ghi chú, T-050: cờ `retryPending` là lớp chặn thêm ngoài chữ của plan (không trái plan hay spec); `LessonsScreen_list_dark` dùng ảnh nhỏ giả...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Điểm rà soát mức ghi chú, T-042, về quảng cáo và sự kiện: (1) `fullScreenAdShowing` là cờ chung cho mọi quảng cáo toàn màn hình: suy từ code, chưa tái hiện, sự...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Điểm rà soát mức ghi chú, T-042, phần khác: thẻ tóm tắt ép `hold` vào 1 tới 4 còn bộ xuất `require` 1 tới 4 (T-045 quyết một chỗ kiểm); `WatermarkPainter` tạo...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Chữ tiếng Việt do AI dịch: `feature/lessons/src/main/res/values-vi/strings.xml`, `feature/export/src/main/res/values-vi/strings.xml` (rà soát kiểm nghĩa và thứ...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Đề xuất về dự án mẫu (`docs/ops/from-app.md`), theo mục 6 của plan T-042: `AdSlot` giữ chỗ khi nạp lỗi; `onGranted` của quảng cáo có thưởng cho biết có xem...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Quy trình: phiên con của T-050 dùng `perl -0pi` một lần để sửa `LessonsViewModelTest.kt` trước commit test, trái lời giao (lệnh không bị môi trường từ chối;...
- [RUN-20261204-01](runs/RUN-20261204-01.md): Xóa tay nhánh `claude/T-058-chu-doc-het`, `claude/T-019-loi-net-ve-canvas`, `claude/T-050-man-bai-hoc`, `claude/T-042-man-xuat` (script merge không xóa được)
- [RUN-20261204-01](runs/RUN-20261204-01.md): Hạn mức Actions: dòng "Số phút còn lại" ở mục Kiểm tra trước khi duyệt chưa được điền trước phiên
- [RUN-20261204-01](runs/RUN-20261204-01.md): Test chập chờn: issue #51 `flaky: AppLaunchTest > appStarts_andReachesStartScreen` (có từ 2026-11-30, trước phiên; không có issue `flaky` mới)
- [RUN-20261203-03](runs/RUN-20261203-03.md): Ảnh chuẩn screenshot mới, T-015 (13 ảnh, `feature/onboarding/src/test/screenshots/`): `OnboardingScreen_page-1..4_light`, `_dark`,...
- [RUN-20261203-03](runs/RUN-20261203-03.md): Ảnh chuẩn screenshot mới, T-017 (4 ảnh, `feature/settings/src/test/screenshots/`): `SettingsScreen_backing-up_light`, `_dark`,...
- [RUN-20261203-03](runs/RUN-20261203-03.md): Ảnh chuẩn screenshot mới, T-018 (4 ảnh, `feature/editor/src/test/screenshots/`): `EditorScreen_drawing-no-ad_light`, `_dark`, `_small`, `_landscape`
- [RUN-20261203-03](runs/RUN-20261203-03.md): Ảnh so sánh với thiết kế: onboarding, `docs/features/onboarding/design/review/` (sáng 3.1% tới 4.6%, tối 4.8% tới 11.0%; rà soát: chữ, thứ tự, vai trò màu...
- [RUN-20261203-03](runs/RUN-20261203-03.md): Nút quảng cáo của thẻ onboarding: thẻ `native_onboarding` của `:core:ads` có nút nền tím (`tertiaryContainer`), không phải "viền xanh dương" như KB-4 và ảnh...
- [RUN-20261203-03](runs/RUN-20261203-03.md): Chữ tiếng Việt do AI dịch: `feature/onboarding/src/main/res/values-vi/strings.xml` ("Onion skin" giữ tiếng Anh, "Next" là "Tiếp"); chữ mới của...
- [RUN-20261203-03](runs/RUN-20261203-03.md): Tiêu chí kiểm tra thủ công (máy thật, người): các dòng "Kiểm tra thủ công" ở mục 4 của ba plan. T-015: quảng cáo thật ở từng bước, máy gập, không chớp màn...
- [RUN-20261203-03](runs/RUN-20261203-03.md): Kịch bản emulator lỗi hay bỏ qua: `app/src/deviceScenarios/T-011-tao-du-an.txt` lỗi ở bước 4 (`tap_if id=loading_retry`,...
- [RUN-20261203-03](runs/RUN-20261203-03.md): Phần ngoài mục 3.2 đã merge (ADR-0029): T-015, `app/src/deviceScenarios/T-016-cai-dat.txt`, thêm các bước onboarding sau `fresh` theo ý 3 của danh sách chạy,...
- [RUN-20261203-03](runs/RUN-20261203-03.md): Quyết định AI đã tự làm: 12, xem mục trên; cần xem nhất là trần bề rộng hình minh họa của T-015 (không khớp mã nào của ADR-0032)
- [RUN-20261203-03](runs/RUN-20261203-03.md): Điểm rà soát mức ghi chú, T-015: kịch bản emulator có thể bấm "Start drawing" lúc trang 4 chưa trượt xong và bị bỏ qua (chữ "4 / 4" hiện trước khi pager dừng);...
- [RUN-20261203-03](runs/RUN-20261203-03.md): Điểm rà soát mức ghi chú, T-017: chú thích ở `AppNavHost.kt` ghi `onRestoreFile` được gọi "from the result of the system file picker", thật ra từ collector của...
- [RUN-20261203-03](runs/RUN-20261203-03.md): Điểm rà soát mức ghi chú, T-018: trong lúc danh sách mờ dần, chạm "New animation" hay Cài đặt vẫn đặt màn đó lên trên màn vẽ; chú thích ở `feature/projects`...
- [RUN-20261203-03](runs/RUN-20261203-03.md): Đề xuất về dự án mẫu (`docs/ops/from-app.md`): đưa bộ chọn file vào một module core khi có feature thứ ba cần (mục 6 của plan T-017; `SettingsFilePickers.kt`...
- [RUN-20261203-03](runs/RUN-20261203-03.md): Xóa tay nhánh `claude/T-015-onboarding`, `claude/T-017-sao-luu-khoi-phuc`, `claude/T-018-man-ve-bo-cuc` (script merge không xóa được)
- [RUN-20261203-03](runs/RUN-20261203-03.md): Hạn mức Actions: dòng "Số phút còn lại" ở mục Kiểm tra trước khi duyệt chưa được điền trước phiên
- [RUN-20261203-03](runs/RUN-20261203-03.md): Test chập chờn: issue #51 `flaky: AppLaunchTest > appStarts_andReachesStartScreen` (có từ 2026-11-30, trước phiên; không có issue `flaky` mới)
- [RUN-20261203-02](runs/RUN-20261203-02.md): Ảnh chuẩn screenshot mới: T-016, `feature/settings/src/test/screenshots/SettingsScreen_default_light.png`, `SettingsScreen_default_dark.png`,...
- [RUN-20261203-02](runs/RUN-20261203-02.md): Ảnh so sánh với thiết kế: settings, `docs/features/settings/design/review/` (light lệch 5.2%, dark 9.6%; rà soát độc lập: chữ, thứ tự, icon, vai trò màu khớp;...
- [RUN-20261203-02](runs/RUN-20261203-02.md): Chữ tiếng Việt của màn Cài đặt do AI dịch (`feature/settings/src/main/res/values-vi/strings.xml`); "Coming soon" dùng lại "Sắp ra mắt"
- [RUN-20261203-02](runs/RUN-20261203-02.md): Tiêu chí kiểm tra thủ công (máy thật): T-016, hộp thoại quyền riêng tư mở lại, rút đồng ý thì thanh đáy mất (máy ở vùng bắt buộc, bấm "Ad privacy choices");...
- [RUN-20261203-02](runs/RUN-20261203-02.md): Quyết định AI đã tự làm: 4, xem mục trên
- [RUN-20261203-02](runs/RUN-20261203-02.md): Lệnh bị môi trường từ chối (T-015): phiên con chạy `python3 - <<EOF ... EOF` để sửa tệp nháp `OnboardingViewModel.kt` trong thư mục tạm của phiên (ngoài...
- [RUN-20261203-02](runs/RUN-20261203-02.md): Plan T-015 ghi ngân sách kịch bản emulator 1100 giây, nhưng T-016 đã đặt 1300 giây: khi làm tiếp T-015, giữ 1300 (ghi chú 1 của rà soát T-016)
- [RUN-20261203-02](runs/RUN-20261203-02.md): Điểm rà soát mức ghi chú: T-057, KDoc ở `ProjectsViewModel.kt:227` dài hơn các dòng KDoc xung quanh; T-057, dự án vừa sao lưu vừa nhân bản thì log chỉ ghi...
- [RUN-20261203-02](runs/RUN-20261203-02.md): Đề xuất về dự án mẫu: `rememberPrivacyOptions` của `:core:ads` (T-016, PR #60), theo `docs/ops/from-app.md`
- [RUN-20261203-02](runs/RUN-20261203-02.md): Xóa tay nhánh `claude/T-057-xoa-khi-dang-chep` và `claude/T-016-man-cai-dat` (script merge không xóa được)
- [RUN-20261203-02](runs/RUN-20261203-02.md): Test chập chờn: issue #51 `flaky: AppLaunchTest > appStarts_andReachesStartScreen` (có từ 2026-11-30, trước phiên)
- [RUN-20261203-01](runs/RUN-20261203-01.md): Ảnh chuẩn screenshot mới: T-014: `feature/projects/src/test/screenshots/ProjectsScreen_list_light_unfolded.png`, `ProjectsScreen_list_dark_unfolded.png`,...
- [RUN-20261203-01](runs/RUN-20261203-01.md): Ảnh so sánh với thiết kế: projects, `docs/features/projects/design/review/`: `ProjectsScreen_list_{light,dark}_unfolded_compare.png` (5,7%, 17,3%; lệch chính...
- [RUN-20261203-01](runs/RUN-20261203-01.md): Tiêu chí kiểm tra thủ công (máy thật, người): T-014: bật `feature_lessons_enabled` trên Firebase staging, mở app ở danh sách dự án trên máy gập có bản lề, mở...
- [RUN-20261203-01](runs/RUN-20261203-01.md): Quyết định AI đã tự làm: 3, xem mục trên.
- [RUN-20261203-01](runs/RUN-20261203-01.md): Điểm rà soát mức ghi chú: T-014 (7): xem nhật ký plan và PR #53, chính là khung ảnh cột bên 673 × 841, nền ảnh thu nhỏ chế độ tối khác thiết kế, sàn media so...
- [RUN-20261203-01](runs/RUN-20261203-01.md): Test chập chờn: #51 `AppLaunchTest > appStarts_andReachesStartScreen` (emulator), mở 2026-11-30, trước phiên; không có issue `flaky` mới trong phiên.
- [RUN-20261203-01](runs/RUN-20261203-01.md): Nhánh `claude/T-014-danh-sach-gap-mo` và `claude/T-013-sao-luu-khoi-phuc` không xóa được sau merge (`merge-if-green.sh` báo CHÚ Ý, L-092): người xóa tay.
- [RUN-20261203-01](runs/RUN-20261203-01.md): Ticket riêng cho `DefaultProjectBackup` bỏ qua tệp thiếu mà vẫn báo thành công (ghi chú khi duyệt danh sách; plan T-013 chỉ chặn từ màn danh sách).
- [RUN-20261123-02](runs/RUN-20261123-02.md): Ảnh chuẩn screenshot mới hay ghi lại (`feature/projects/src/test/screenshots/`): T-010 ghi lại `ProjectsScreen_{empty,list}_{light,dark,small}.png`, mới...
- [RUN-20261123-02](runs/RUN-20261123-02.md): Ảnh so sánh với thiết kế: `docs/features/projects/design/review/` (lần đầu commit). Rà soát nêu: native medium và thanh đáy khác thiết kế (thứ tự media, tiêu...
- [RUN-20261123-02](runs/RUN-20261123-02.md): Trong `ProjectsScreen_list_small.png` (T-010) và `ProjectsScreen_privacy_small.png` (T-056), khung thanh đáy quảng cáo giả đè lên hàng thẻ thứ ba: xem có đúng...
- [RUN-20261123-02](runs/RUN-20261123-02.md): Tiêu chí kiểm tra thủ công (máy thật, người): T-012 hai thông báo liên tiếp khi đang nhân bản với TalkBack (câu hỏi 13); T-010 khóa bật, tắt trên Firebase...
- [RUN-20261123-02](runs/RUN-20261123-02.md): Kịch bản emulator lỗi hay bỏ qua: `T-011-tao-du-an.txt` lỗi ở bước 9 vì app bị đóng khi mở màn Tạo dự án (crash, FB-20261127-01, mức `chan`); bản staging không...
- [RUN-20261123-02](runs/RUN-20261123-02.md): Phần ngoài mục 3.2 đã merge (ADR-0029): T-010 `docs/features/projects/design/review/` (ảnh so sánh, theo rà soát, PR #44); T-011 cùng thư mục (PR #45).
- [RUN-20261123-02](runs/RUN-20261123-02.md): Quyết định AI đã tự làm: 7, xem mục trên.
- [RUN-20261123-02](runs/RUN-20261123-02.md): Điểm rà soát mức ghi chú: T-012 có thể chớp một khung hình "Duplicating…" khi thông báo thay nhau; T-010 đối chứng ở `Empty` của `snackbar_aboveBottomBar` chỉ...
- [RUN-20261123-02](runs/RUN-20261123-02.md): Nhánh thừa trên GitHub: `claude/T-012-snackbar-nhan-ban` (tạo nhầm tên ở bước 1 của T-012, không có commit riêng; lệnh xóa bị từ chối "remote end hung up") và...
- [RUN-20261123-02](runs/RUN-20261123-02.md): Đề xuất về dự án mẫu (`docs/ops/from-app.md`): `PrivacyOptionsButtonTest` trong `:core:ads`, biến thể biểu tượng của nút quyền riêng tư (PR #46); sàn media của...
- [RUN-20261123-01](runs/RUN-20261123-01.md): Ảnh chuẩn screenshot mới của T-009:...
- [RUN-20261123-01](runs/RUN-20261123-01.md): Ảnh chuẩn screenshot mới của T-012:...
- [RUN-20261123-01](runs/RUN-20261123-01.md): Ảnh so sánh với thiết kế: `scripts/design-compare.sh projects` không commit (`design/review/` không có trong mục 3.2 của hai plan). Lệch: empty_light 11.6%,...
- [RUN-20261123-01](runs/RUN-20261123-01.md): T-012, điểm nên sửa chưa sửa: đang nhân bản, chạm thẻ ra "Coming soon", rồi trong 4 giây có thông báo thứ hai (chạm thẻ khác, lỗi đổi tên hay xóa): thông báo...
- [RUN-20261123-01](runs/RUN-20261123-01.md): T-012: sheet góc vuông theo câu trả lời câu 10 của plan, nhưng ảnh PNG thiết kế `ProjectsScreen_menu_*` có bo hai góc trên khoảng 28 dp (`context/` không ghi...
- [RUN-20261123-01](runs/RUN-20261123-01.md): T-009: nút "New animation", "Try a free lesson" theo `PrimaryButton` chung (52 dp, bo 16) so với thiết kế 48 dp, bo 14; icon cài đặt đặc so với nét viền; hình...
- [RUN-20261123-01](runs/RUN-20261123-01.md): Tiêu chí kiểm tra thủ công: T-009 KB-2 "100 dự án mở và cuộn không giật" (máy thật); T-012 nền tối của sheet thật, bàn phím khi đổi tên, nhấn giữ trên máy (cần...
- [RUN-20261123-01](runs/RUN-20261123-01.md): Câu khẳng định cũ viết lại (ADR-0031): T-009, đúng câu mục 3.5 viết sẵn: `AppLaunchTest.appStarts_andReachesStartScreen` chờ `projects_screen` thay...
- [RUN-20261123-01](runs/RUN-20261123-01.md): Quyết định AI đã tự làm: 6, xem mục trên.
- [RUN-20261123-01](runs/RUN-20261123-01.md): Điểm rà soát mức ghi chú: T-009 `ProjectsRoute` thu hiệu ứng không theo vòng đời (xem lại ở T-018 khi có đích thật); T-012 host chung giờ chỉ ẩn thông báo...
- [RUN-20261123-01](runs/RUN-20261123-01.md): Tệp `docs/features/projects/plans/T-012-menu-du-an.md` trên nhánh chính có khối "Quyết định / Người duyệt / Ghi chú" của mục 9 bị chèn lặp sau gần như mọi đoạn...
- [RUN-20261123-01](runs/RUN-20261123-01.md): Nhánh `claude/T-009-man-danh-sach-du-an`, `claude/T-012-menu-du-an` không xóa được sau merge (`merge-if-green.sh` báo chú ý): người xóa tay.
- [RUN-20261122-03](runs/RUN-20261122-03.md): Tiêu chí kiểm tra thủ công (máy thật, người): T-007, kế hoạch bật trên Firebase (người): chạy `scripts/ads-plan.py --keep <file cũ>`, xem 22 dòng mới ở sheet...
- [RUN-20261122-03](runs/RUN-20261122-03.md): Điểm rà soát mức ghi chú: T-007, KDoc của `EXPORT_RW_EXTRA` ghi "(q. 14)" chưa nói spec export; KDoc cũ của `AdsControllerFirstOpenOnlyTest` và...
- [RUN-20261122-03](runs/RUN-20261122-03.md): T-007, `core/ads/build.gradle.kts` là file của dự án mẫu (ngoại lệ ADR-1001): người mở issue `from-app` ở repo dự án mẫu trong vòng một tuần, đề xuất nâng heap...
- [RUN-20261122-03](runs/RUN-20261122-03.md): Nhánh `claude/T-007-vi-tri-quang-cao` chưa xóa: `merge-if-green.sh` báo "không xóa được nhánh sau khi merge"; người xóa tay (L-092).
- [RUN-20261122-03](runs/RUN-20261122-03.md): Bản production cần 22 mã đơn vị quảng cáo thật cho các vị trí mới (`scripts/release.sh` đòi); MREC `restore_mrec`, `export_options_mrec`, `export_wait_mrec`...
- [RUN-20261122-03](runs/RUN-20261122-03.md): Bản staging: sau T-007, `StagingRemoteValuesModule` bật mọi vị trí mới, nên 4 khe rewarded và 5 khe interstitial nạp sẵn quảng cáo thử ngay lúc mở app dù chưa...
- [RUN-20261122-02](runs/RUN-20261122-02.md): T-007 dừng: quyết cách sửa bộ nhớ test của `:core:ads` trên CI (plan T-007 phiên bản 2, câu hỏi 2: nâng `maxHeapSize` của test JVM trong `build-logic/` bằng...
- [RUN-20261122-02](runs/RUN-20261122-02.md): Tiêu chí kiểm tra thủ công (máy thật, người): (2 dòng con)
- [RUN-20261122-02](runs/RUN-20261122-02.md): Kịch bản emulator lỗi hay bỏ qua: xem mục Kiểm thử trên máy ảo
- [RUN-20261122-02](runs/RUN-20261122-02.md): Quyết định AI đã tự làm: 6, xem mục trên (sửa test ở bước 4 của T-002 và T-003; lệch ở `PackExtractor` của T-048)
- [RUN-20261122-02](runs/RUN-20261122-02.md): Điểm rà soát mức ghi chú: (6 dòng con)
- [RUN-20261122-02](runs/RUN-20261122-02.md): Năm nhánh task (`claude/T-048-core-lessons`, `claude/T-044-xuat-gif-png-watermark`, `claude/T-002-kho-du-an`, `claude/T-003-file-sao-luu`, và...
- [RUN-20261122-01](runs/RUN-20261122-01.md): Tiêu chí kiểm tra thủ công (máy thật, người): (3 dòng con)
- [RUN-20261122-01](runs/RUN-20261122-01.md): Quyết định AI đã tự làm: 3, xem mục trên (hai lần sửa test ở bước 4 của T-001 và T-004)
- [RUN-20261122-01](runs/RUN-20261122-01.md): Điểm rà soát mức ghi chú: (5 dòng con)
- [RUN-20261122-01](runs/RUN-20261122-01.md): Bốn nhánh task (`claude/T-006-co-tinh-nang`, `claude/T-005-cai-dat-dung-chung`, `claude/T-001-core-project`, `claude/T-004-ve-khung-ra-anh`) không xóa được sau...

### Ticket chưa lên staging

6 ticket.
- editor: T-008 `backlog`, T-040 `backlog`, T-041 `backlog`
- lessons: T-049 `backlog`, T-054 `backlog`
- projects: T-074 `approved`

### Phản hồi đang mở

- FB-20261211-01 `new`, mức `nhe`: Chip "Arrow" của bảng "Shape" bị cắt trên màn hẹp 320 dp
- FB-20261219-01 `new`, mức `nang`: Kịch bản emulator của T-028 giả định khóa editor_rw_layer tắt trên staging, nhưng staging bật mọi vị trí
- FB-20261220-01 `triaged`, mức `gop-y`: Người dùng TalkBack không vào được chế độ chọn nhiều khung
- FB-20261222-01 `triaged`, mức `nang`: Xem hết quảng cáo mở gói cọ nâng cao mà cọ vẫn khóa, khi đã rời màn vẽ lúc chờ quảng cáo
- FB-20261223-01 `triaged`, mức `nang`: Phát thử khựng ở mỗi lần vòng lại khi dự án có nhiều âm thanh
- FB-20261223-02 `new`, mức `gop-y`: Bộ hiệu ứng âm thanh tải lần đầu mất khoảng 9 tới 10 giây
- FB-20261223-03 `triaged`, mức `nhe`: Âm thanh còn kêu khoảng 1,5 giây sau khi bấm Home lúc đang phát
- FB-20261223-04 `triaged`, mức `gop-y`: Giữ màn hình sáng khi đang phát thử
- FB-20261223-05 `new`, mức `gop-y`: Thẻ mời "All effect packs" bị bóp hẹp trên màn 320 dp
- FB-20261224-01 `new`, mức `nhe`: Âm của vòng mới vào trễ tới khoảng 270 ms khi phát lặp có nhiều âm
- FB-20261225-02 `triaged`, mức `gop-y`: Nhập video dài 10 giây mất 42 giây
- FB-20261203-03 `planned`, mức `nhe`: Màn nhỏ, thẻ quảng cáo trống: dãy chấm của trang 4 bị khuất dù bên dưới còn chỗ trống
- FB-20261203-01 `planned`, mức `nang`: Xóa dự án gốc trong lúc đang nhân bản có thể cho bản sao thiếu khung

### Issue đang mở

- [Mọi issue đang mở](https://github.com/VGL-App/draw-animation/issues?q=is%3Aissue+is%3Aopen), [issue main-broken](https://github.com/VGL-App/draw-animation/issues?q=is%3Aissue+is%3Aopen+label%3Amain-broken)
