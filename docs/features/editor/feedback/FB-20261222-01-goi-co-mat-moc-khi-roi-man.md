---
id: FB-20261222-01
title: Xem hết quảng cáo mở gói cọ nâng cao mà cọ vẫn khóa, khi đã rời màn vẽ lúc chờ quảng cáo
reporter: AI (rà soát plan T-034, RUN-20261221-01)
source: nghiem-thu
build: nhánh chính 558b84d
feature: editor
ticket: T-023
severity: nang
status: triaged
created: 2026-12-22
---

# FB-20261222-01: XEM HẾT QUẢNG CÁO MỞ GÓI CỌ NÂNG CAO MÀ CỌ VẪN KHÓA, KHI ĐÃ RỜI MÀN VẼ LÚC CHỜ QUẢNG CÁO

## Điều đã xảy ra

Khi rà soát plan T-034 (câu hỏi 9 của plan, PR #133, phiên RUN-20261221-01), AI đọc code và thấy `EditorViewModel.onProBrushesGranted` ghi mốc 24 giờ của gói cọ bằng `viewModelScope.launch { repository.setBrushPackUnlockedAt(now) }`. Lỗi suy từ code, chưa gặp trên máy.

Đường đi của lỗi, đã đối chiếu với code ở `558b84d`:

- "Watch ad" gọi `AdsController.showRewarded`. Lượt quảng cáo chạy trên scope của controller, không trên màn hình: chờ quyết định tối đa 5 giây (`RewardedTurns.DECISION_WAIT_MILLIS = 5_000L`), rồi hiện quảng cáo trên activity duy nhất của app.
- Trong lúc chờ, người dùng đóng được hộp thoại (`RewardedAction.dismiss` ở pha `WATCHING` chỉ đóng hộp thoại, lượt vẫn chạy) rồi bấm Back rời màn vẽ. Mục của màn vẽ bị gỡ khỏi back stack nên `EditorViewModel` bị cleared và `viewModelScope` bị hủy.
- Thưởng vẫn tới, qua `callbacks.value.onGranted` của lần vẽ cuối, tức `onProBrushesGranted` của ViewModel đã cleared. `:core:ads` có test cho hành vi này: `RewardedActionTest.compositionDisposedBeforeReward_actionStillRuns`.
- Trong `onProBrushesGranted`, sự kiện `brush_pack_unlock_rewarded` ghi ngay, nhưng `viewModelScope.launch` trên scope đã hủy không chạy thân hàm, nên mốc không được lưu. Lệnh ghi đang chạy dở khi rời màn cũng bị hủy theo.

Tái hiện bằng test tạm trên `558b84d` (nhánh `trial/T-067-goi-co-mat-moc`, commit `e20ca38`): ViewModel nằm trong `ViewModelStore`, chạm cọ "Glow" có khóa, `store.clear()`, rồi `onProBrushesGranted(true)`. Kết quả: `unlockWrites` rỗng (mong `[5000000]`), sự kiện vẫn ghi một lần, lần mở màn vẽ sau gói vẫn khóa. 5 test của plan T-067 (thêm một test ở commit `fdc8003`) đỏ đúng lý do này.

## Các bước làm lại

1. Bản staging, gói cọ chưa mở, có mạng. Mở một dự án, chạm công cụ cọ, chạm "Glow" (có khóa).
2. Chạm "Watch ad" trên thẻ mời. Hộp thoại chỉ còn mở trong lúc chờ quyết định (tối đa 5 giây). Nếu quảng cáo đã nạp sẵn thì nó phủ màn ngay và không có lúc nào để rời màn. Để có khoảng chờ, chạm ngay sau khi mở app (trước khi quảng cáo kịp nạp sẵn), hoặc ngay sau khi vừa xem xong một lượt có thưởng ở một vị trí rewarded khác, ví dụ mở layer thứ 6 của một dự án khác (khe rewarded dùng chung mọi vị trí, nạp lại sau 2 giây). Không dùng lượt của chính gói cọ: xem nó thì gói mở 24 giờ, không còn cọ khóa để chạm. Quảng cáo hiện ngay thì lần đó không tính; đợi gói hết hạn 24 giờ hay xóa dữ liệu app rồi thử lại.
3. Trong lúc hộp thoại còn chờ, bấm Back để đóng hộp thoại, rồi bấm Back lần nữa để rời màn vẽ về danh sách dự án.
4. Quảng cáo hiện trên danh sách dự án. Xem hết tới khi được thưởng rồi đóng quảng cáo.
5. Mở lại dự án, mở bảng "Brush": 4 cọ nâng cao vẫn có dấu khóa. Bằng chứng là dấu khóa này. Dòng log "ad watched: true" không cho biết mốc đã lưu hay chưa.

## Mong đợi

KB-3, tiêu chí 3: "Khi bấm "Watch ad" và xem hết quảng cáo thì cả 4 cọ mở trong 24 giờ kể từ lúc đó". Người dùng đã xem hết quảng cáo nên lần mở màn vẽ sau 4 cọ phải mở, tính 24 giờ từ lúc được thưởng. Lỗi cũng làm sai tiêu chí 7 ("cần đúng 1 lượt xem"), vì người dùng phải xem thêm một quảng cáo nữa. Cọ vừa chạm không cần được chọn, vì người dùng đã rời màn đó (plan T-067, câu hỏi 1).

## Ảnh chụp, video

Không có: lỗi suy từ code và tái hiện bằng unit test.

## Thiết bị

- Máy: không áp dụng (unit test Robolectric).
- Phiên bản Android: không áp dụng.
- Ngôn ngữ, chế độ tối: không áp dụng.

## Phân loại

- **Loại:** lỗi so với spec (KB-3, tiêu chí 3 và 7).
- **Xử lý:** sửa trong sprint này, ticket riêng như câu hỏi 9 của plan T-034 đề xuất, không gộp vào T-034.
- **Lý do:** người dùng xem hết quảng cáo có thưởng mà không nhận được thưởng. Sửa nhỏ, nằm gọn trong `:feature:editor`.
- **Liên kết:** ticket `features/editor/tickets/T-067-goi-co-mat-moc-khi-roi-man.md`, plan `features/editor/plans/T-067-goi-co-mat-moc.md`.
