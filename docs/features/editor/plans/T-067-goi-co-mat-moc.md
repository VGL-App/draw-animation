---
ticket: T-067
title: Gói cọ nâng cao giữ mốc mở khi thưởng tới sau lúc rời màn vẽ
status: done
version: 1
risk_score: 6
risk_level: medium
token_estimate: 6.4M
blocking_points: []
run_order:
reviewer: Nhật
cross_reviewer:
approved_at: 2026-12-23
lane:
---

# PLAN T-067: GÓI CỌ NÂNG CAO GIỮ MỐC MỞ KHI THƯỞNG TỚI SAU LÚC RỜI MÀN VẼ

## 1. Tóm tắt

Sửa lỗi FB-20261222-01: `EditorViewModel.onProBrushesGranted` ghi mốc 24 giờ của gói cọ trên `viewModelScope`. Thưởng tới sau khi người dùng đã rời màn vẽ (đóng hộp thoại lúc chờ quảng cáo rồi bấm Back) thì scope đã hủy, mốc không được lưu, và người dùng xem hết quảng cáo mà cọ vẫn khóa. Plan chuyển lệnh ghi sang `workScope`, scope không bị hủy khi rời màn mà ViewModel đã dùng cho lưu nét (T-020) và chép âm thanh (T-032, T-033). Năm unit test với ViewModel nằm trong `ViewModelStore` tái hiện lỗi: trên nhánh chính `558b84d` cả 5 đỏ đúng lý do, sau khi sửa 23/23 test của `EditorProBrushesTest` qua.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-3, tiêu chí 3 | Khi bấm "Watch ad" và xem hết quảng cáo thì cả 4 cọ mở trong 24 giờ kể từ lúc đó, cọ vừa chạm được chọn | Đúng cả khi thưởng tới sau lúc màn vẽ đã đóng: mốc là lúc được thưởng (`nowMillis()` khi `onProBrushesGranted` chạy), lưu xuống máy. Lần mở màn vẽ sau, hay màn vẽ đã mở lại trong lúc chờ, thấy gói mở. "Cọ vừa chạm được chọn" chỉ áp khi màn còn mở; màn đã đóng thì cọ không được chọn sẵn (câu hỏi 1) |
| KB-3, tiêu chí 7 | Khi mở gói cọ nâng cao thì cần đúng 1 lượt xem | Một lượt xem hết là đủ, không phải xem lại vì mốc bị mất. Một lượt vẫn ghi đúng một mốc và một sự kiện `brush_pack_unlock_rewarded` (giữ như T-023) |
| KB-3, tiêu chí 4 | Khi đóng quảng cáo trước khi được thưởng thì cọ vẫn khóa | Không đổi: `:core:ads` không gọi `onGranted` (R-04), không có đường nào khác ghi mốc |

Thiết kế tham chiếu: không đổi giao diện. Không có thiết kế riêng (docs/ops/design-workflow.md).

ADR liên quan: ADR-0019 (log), ADR-0045 (quảng cáo qua `:core:ads`; plan không chạm module này).

**Xác nhận lỗi trên code thật (`558b84d`):**

- `EditorProBrushes.kt`, `rememberProBrushUnlock`: `rememberRewardedAction(EDITOR_RW_BRUSHES, onGranted = { onGranted(ads?.fullScreenAdShowing?.value == true) })`, với `onGranted` là `viewModel::onProBrushesGranted` (`EditorScreen.kt`, dòng 231 và 365).
- `RewardedAction.watch` gọi `AdsController.showRewarded`. Hàm này chạy lượt trên scope của controller (`scope.launch { rewardedTurns.request(...) }`), nên "a recreated screen does not cancel it". Lượt chờ quyết định tối đa `RewardedTurns.DECISION_WAIT_MILLIS = 5_000L`.
- `RewardedAction.dismiss` ở pha `WATCHING` chỉ đóng hộp thoại: "the turn goes on, and its result still runs the action". Kết quả tới qua `callbacks.value.onGranted` của lần vẽ cuối, tức hàm của ViewModel cũ. Test có sẵn của `:core:ads`: `RewardedActionTest.compositionDisposedBeforeReward_actionStillRuns`.
- Rời màn vẽ thì mục back stack bị gỡ, `EditorViewModel.onCleared` chạy, `viewModelScope` bị hủy. `onProBrushesGranted` (dòng 1594 tới 1620) vẫn ghi sự kiện ngay (dòng 1609), nhưng `viewModelScope.launch` ở dòng 1611 không chạy thân hàm, nên `setBrushPackUnlockedAt` không được gọi. Lệnh ghi đang chờ lúc rời màn cũng bị hủy theo.
- Chính sách không có quảng cáo của `EDITOR_RW_BRUSHES` là `AllowAfter(2)` nên thưởng không kèm quảng cáo (`NoAd(granted = true)`) cũng tới sau lúc chờ, cùng đường này.

## 3. Giải pháp

### 3.1. Cách làm

Mẫu làm theo: `workScope` của `EditorViewModel` (dòng 231 ở `558b84d`): `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)`, không bao giờ bị hủy. T-020 dùng nó cho đóng gói và ghi nét, T-032 cho chép nhạc và ghi âm, T-033 cho chép hiệu ứng (`EditorEffectsTest.screenLeftWhileAddingEffect_stillAddsIt`). Plan T-034 cũng ghi mốc gói hiệu ứng trên `workScope` (mục 3.1 của plan đó).

Thay đổi trong `EditorViewModel.kt`:

- `onProBrushesGranted`: `viewModelScope.launch { try { repository.setBrushPackUnlockedAt(now) } catch (e: IOException) { ... } }` thành `workScope.launch { ... }`, thân giữ nguyên. Lỗi `IOException` vẫn ghi `logger.warn(LOG_TAG, "Pro brushes: not saved: ${e.javaClass.simpleName}")` và gửi `EditorEffect.SettingNotSaved`. Màn đã đóng thì không ai nhận hiệu ứng đó; `Channel.BUFFERED` nhận `trySend` mà không lỗi.
- KDoc của `onProBrushesGranted` thêm câu: mốc ghi trên `workScope`, vì thưởng có thể tới sau lúc rời màn và người đã xem quảng cáo vẫn được gói ở lần mở sau. KDoc của `workScope` thêm câu: mốc của gói cọ cũng ghi ở đây.
- Không đổi gì khác: sự kiện, `proUnlockedInSession`, chọn cọ đang chờ khi màn còn `Ready`, `alreadyOpen`.
- Ghi sau `onCleared` vẫn đúng chỗ: `DataStore<Preferences>` là `@Singleton` (`core/data/.../DataStoreModule.kt`, dòng 22). Mỗi ViewModel có một `DefaultEditorRepository` riêng nhưng mọi bản dùng chung một DataStore, nên mốc mà ViewModel cũ ghi được `brushPackUnlockedAt` của ViewModel mới đọc thấy.

Vì sao không sửa ở chỗ khác:

- Sửa ở `:core:ads` (không gọi `onGranted` khi màn đã đóng) thì người dùng mất thưởng đã xem, trái KB-3, và chạm điểm chặn 7. Không làm.
- Một scope của cả app (`@ApplicationScope`) chưa có trong dự án. `workScope` đã đủ cho trường hợp này: lệnh ghi DataStore ngắn, không giữ màn hình hay ảnh.

**Cách lấy code từ nhánh thử.** Plan đã chạy thử trên nhánh `trial/T-067-goi-co-mat-moc`, tách từ `origin/main` ở `558b84d` (mục 4.1). Với mỗi tệp của mục 3.2, phiên lấy code theo cách chung (L-024): `git fetch origin +refs/heads/trial/T-067-goi-co-mat-moc:refs/remotes/origin/trial/T-067-goi-co-mat-moc` (ghi rõ đích, vì bản clone một nhánh của phiên cloud có thể không có refspec phủ nhánh này), rồi `git rev-parse origin/trial/T-067-goi-co-mat-moc` phải ra commit bắt đầu bằng `fdc8003` (đầu nhánh mong đợi); khác thì dừng chép và ghi vào nhật ký. Không dùng `FETCH_HEAD`, vì một lệnh fetch khác ghi đè nó. Rồi `git diff 558b84d origin/main -- <tệp>`. Rỗng (chưa task nào của đợt sửa tệp) thì `git show origin/trial/T-067-goi-co-mat-moc:<tệp> > <tệp>`. Khác (T-034 hay T-035 đã chạy trước, mục 6) thì áp phần của T-067: `git diff 558b84d origin/trial/T-067-goi-co-mat-moc -- <tệp> | git apply --3way`, xung đột thì sửa tay theo mục này. Không `git checkout <rev> -- <thư mục>`. Plan không có ảnh chuẩn hay tệp nhị phân. Nếu có thì không chép ảnh chuẩn hay `_compare.png` từ nhánh thử (vẽ trên macOS) mà phiên tự ghi trên máy của phiên, và tệp nhị phân thì so SHA-256. Không xóa nhánh `trial/*` trước khi phiên xong. Test vẫn viết trước theo bước 3 của `auto-run.md`: commit test (`EditorProBrushesTest.kt`, `Fakes.kt`) ngay sau lần chạy đỏ, trước khi chép `EditorViewModel.kt` (L-028).

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `onProBrushesGranted` ghi mốc trên `workScope`; KDoc của hàm đó và của `workScope` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorProBrushesTest.kt` | Năm test của mục 4; `Stored`, `storedViewModel()`, `leftBeforeReward()`; import `ViewModelProvider`, `ViewModelStore`, `initializer`, `viewModelFactory`, `Job` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository`: `unlockWritesStarted`, `holdUnlockWrite()`, `releaseUnlockWrite()`; `setBrushPackUnlockedAt` chờ cổng trước khi ghi; KDoc của lớp |

Không có tệp nào khác đọc các tệp này (chỉ code Kotlin của module). Không đổi ảnh chuẩn.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có.
- Quảng cáo: Không chạm. `EDITOR_RW_BRUSHES` giữ nguyên vị trí, định dạng, chính sách; không sửa `:core:ads`.
- Sự kiện phân tích: Không chạm. `brush_pack_unlock_rewarded` vẫn ghi ở cùng chỗ, cùng điều kiện (`adWatched` và gói chưa mở), không tham số.
- File R2: Không chạm.
- DataStore: khóa `editor_brush_pack_unlocked_at` giữ nguyên, không chuyển dữ liệu cũ.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `androidx.lifecycle.ViewModelStore`, `ViewModelProvider`, `viewModelFactory` đã có trên classpath test của module (`EditorAutosaveTest`, `EditorEffectsTest` dùng sẵn).

### 3.4. Phương án dự phòng

Không có. Lệnh đổi một scope, đã chạy thử qua `check.sh` (mục 4.1).

### 3.5. Hành vi đã có bị đổi

`python3 scripts/existing-tests.py` với plan này: 583 test dùng tên của `EditorViewModel.kt`. "Cần xem trước": 0. "Nên xem": 11 ở lần chạy cuối (plan nay nhắc `onExtraLayersGranted` ở mục 8), cộng 8 test của lần chạy đầu mà plan đã nêu tên; đã đọc từng test. Không test nào gọi `onProBrushesGranted` hay đọc mốc của gói cọ, nên không test nào bị đổi:

- `EditorFramesTest.addFrame_insertsAfterCurrent_andOpensIt`, `deleteOther_keepsOpenFrame`, `EditorSelectionTest.selectionEnds_withoutChangingPixels`, `timerSave_whileLifted_writesWhatIsSeen_selectionStays`: khung và vùng chọn.
- `EditorLayerUnlockTest.grantWhileNotCollected_unlocksOnReturn` và 11 test của lần chạy cuối (10 test `EditorLayerUnlockTest.*` và `EditorOnionTest.extraLayersGranted_reloads`): `EditorLayerUnlockTest.granted_adWatched_unlocksAddsSixthAndLogs`, `granted_noAd_unlocksWithoutEvent`, `granted_notReady_ignored`, `granted_saveFails_flagWrittenNextRound`, `granted_savesFlagAtOnce`, `granted_thenAddToTen_noMoreAsk`, `granted_thenUndo_keepsUnlock`, `granted_twice_oneEventOneLayer`, `granted_whenAlreadyUnlocked_noSecondEvent`, `otherProject_stillLocked`, cùng `EditorOnionTest.extraLayersGranted_reloads`: thưởng mở layer, qua `onExtraLayersGranted`. Không gọi `onProBrushesGranted`; plan không đổi `onExtraLayersGranted`, giữ nguyên.
- `EditorProBrushesTest.expiredWhileNotCollected_relocksOnReturn`: chỉ đọc mốc, không ghi.
- `EditorSoundTest.onCleared_whileRecording_cancels`, `screenLeftWhileCopyingMusic_stillAddsIt`: `onCleared` và `workScope` của âm thanh. Plan chỉ thêm một lệnh vào `workScope`, không đổi `onCleared`.

Ngoài danh sách của script, đã đọc mọi test gọi `onProBrushesGranted` (đều trong `EditorProBrushesTest`) và chạy cả lớp sau khi sửa: 18 test cũ qua.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Ghi mốc trên `viewModelScope`: thưởng tới sau `onCleared` không ghi gì, lệnh ghi đang chờ bị hủy | Ghi trên `workScope`: vẫn ghi sau `onCleared` | Không test nào khẳng định hành vi cũ | Năm test mới của mục 4 |
| Ghi mốc một lần, sự kiện một lần khi `adWatched`, không ghi lại khi gói đang mở | Giữ | `granted_unlocksAll_selectsTapped_writesTime`, `event_onlyWhenAdWatched`, `grantWhileOpen_noSecondWriteOrEvent`, `oneGrant_opensAllFour` | Giữ nguyên câu khẳng định |
| Ghi lỗi `IOException`: gói vẫn mở trong phiên, `SettingNotSaved`, log không có nội dung lỗi | Giữ | `writeFails_staysUnlockedInSession_reports` | Giữ nguyên |
| Thưởng tới lúc màn không được thu (`WhileSubscribed` đã dừng) nhưng ViewModel còn sống | Giữ | `grantWhileNotCollected_opensOnReturn` | Giữ nguyên |
| Lưu nét khi rời màn chạy trên `workScope` | Giữ: plan chỉ thêm một lệnh vào `workScope`, không đổi chỗ khác | `EditorAutosaveTest.cleared_savesWhatIsLeft`, `clearedDuringSave_writeFinishes`, `clearedWhilePacking_strokesStillWritten` | Giữ nguyên (53/53 qua trên nhánh thử) |

## 4. Kiểm thử

Mọi test là unit test Robolectric trong `EditorProBrushesTest`, chạy trong `proTest` của lớp: `finally` đưa đồng hồ và thời gian ảo qua hết 24 giờ, nên test đỏ không treo. ViewModel của năm test mới nằm trong `ViewModelStore` như `EditorAutosaveTest.open()`. `store.clear()` gọi `onCleared` và hủy `viewModelScope` như khi navigation gỡ mục của màn vẽ. Trạng thái được thu bằng một `Job` trên `backgroundScope`; `leftBeforeReward()` hủy job đó trước `store.clear()`, như màn đã đóng. `FakeEditorRepository.setBrushPackUnlockedAt` tăng `unlockWritesStarted`, rồi chờ cổng của `holdUnlockWrite()` nếu có. Người gọi bị hủy trong lúc chờ thì không ghi gì, giống một lệnh ghi bị bỏ.

Năm test mới đọc dữ liệu từ `FakeEditorRepository` (`unlockWrites`, `unlockWritesStarted`), `RecordingAnalytics.events`, `RecordingAppLogger.entries` và `uiState` của ViewModel mới trên cùng kho. Không dùng điểm nối `...ForTest`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-3, tiêu chí 3 và 7: thưởng tới sau lúc rời màn vẫn lưu mốc, lần mở sau gói mở | Unit test | `EditorProBrushesTest.grantAfterScreenLeft_timeKept_nextOpeningUnlocked`: `now = 5_000_000`; `leftBeforeReward()` (ViewModel trong store, gói khóa, chạm "Glow", hủy thu, `store.clear()`); đối chứng `unlockWrites` rỗng; `onProBrushesGranted(true)`, `runCurrent()`; `unlockWrites == [5_000_000]`, đúng 1 sự kiện `brush_pack_unlock_rewarded`; `now = 5_000_000 + PRO_UNLOCK_MILLIS - 1`, ViewModel mới trên cùng kho có `proUnlocked == true` |
| KB-3, tiêu chí 3: màn vẽ đã mở lại trong lúc chờ quảng cáo thấy gói mở | Unit test | `EditorProBrushesTest.grantAfterScreenLeft_nextScreenAlreadyOpen_unlocks`: `leftBeforeReward()`; ViewModel mới mở và được thu, đối chứng `proUnlocked == false`; thưởng tới ViewModel cũ; ViewModel mới có `proUnlocked == true` (thông điệp "the next screen sees the pack open"), `unlockWrites.size == 1` |
| Thưởng không kèm quảng cáo (`NoAd(granted = true)`, `AllowAfter(2)`) tới sau lúc rời màn: vẫn lưu mốc, không có sự kiện | Unit test | `EditorProBrushesTest.grantWithoutAdAfterScreenLeft_timeKept_noEvent`: `now = 2_000`; `leftBeforeReward()`; `onProBrushesGranted(false)`, `runCurrent()`; `unlockWrites == [2_000]`, không có sự kiện `brush_pack_unlock_rewarded` |
| Lệnh ghi đang chạy lúc rời màn vẫn xong | Unit test, giữ thao tác đầu chưa xong (L-030) | `EditorProBrushesTest.screenLeftDuringWrite_writeFinishes`: `holdUnlockWrite()`; ViewModel trong store, `onProBrushesGranted(true)`; đối chứng `unlockWritesStarted == 1`, `unlockWrites` rỗng; hủy thu, `store.clear()`, `releaseUnlockWrite()`, `runCurrent()`; `unlockWrites == [1_000]` |
| Ghi lỗi sau lúc rời màn: có log, app không dừng, log không có nội dung lỗi | Unit test | `EditorProBrushesTest.grantAfterScreenLeft_writeFails_logged`: `failUnlockWrite = true`; `leftBeforeReward()`; thưởng; `unlockWritesStarted == 1`; có cảnh báo chứa "Pro brushes: not saved" và "IOException", không cảnh báo nào chứa "cannot write" |
| KB-3, tiêu chí 3, khi màn còn mở: 4 cọ mở, cọ vừa chạm được chọn, mốc ghi một lần | Unit test (có sẵn) | `granted_unlocksAll_selectsTapped_writesTime`, `oneGrant_opensAllFour` |
| KB-3, tiêu chí 7: một mở, một quảng cáo, một sự kiện | Unit test (có sẵn) | `grantWhileOpen_noSecondWriteOrEvent`, `event_onlyWhenAdWatched` |
| Ghi lỗi khi màn còn mở: `SettingNotSaved`, gói vẫn mở trong phiên | Unit test (có sẵn) | `writeFails_staysUnlockedInSession_reports` |
| Thưởng tới sau lúc màn đã đóng, qua `:core:ads` | Unit test (có sẵn, `:core:ads`, không sửa) | `RewardedActionTest.compositionDisposedBeforeReward_actionStillRuns` |
| Toàn luồng trên bản staging với quảng cáo thật | Kiểm tra thủ công (máy thật: quảng cáo thật) | Bản staging, gói cọ chưa mở, có mạng. Hộp thoại chỉ còn mở trong lúc chờ quyết định (tối đa 5 giây); quảng cáo đã nạp sẵn thì phủ màn ngay và không có lúc nào để rời màn. Để có khoảng chờ: chạm "Watch ad" ngay sau khi mở app, trước khi quảng cáo kịp nạp sẵn; hoặc ngay sau khi vừa xem xong một lượt có thưởng ở một vị trí rewarded khác, ví dụ mở layer thứ 6 của một dự án khác (khe rewarded dùng chung mọi vị trí, MC-02, và nạp lại sau 2 giây, F-06). Không dùng lượt của chính gói cọ: xem nó thì gói mở 24 giờ, không còn cọ khóa để chạm. Mở dự án, chạm "Glow", chạm "Watch ad". Trong lúc hộp thoại còn chờ, bấm Back đóng hộp thoại, rồi Back lần nữa về danh sách dự án. Quảng cáo hiện ngay khi chạm (không kịp rời màn) thì lần đó không tính, đợi gói hết hạn 24 giờ hay xóa dữ liệu app rồi thử lại. Quảng cáo hiện trên danh sách dự án: xem hết, đóng. Mở lại dự án, bảng "Brush". Bằng chứng chính: 4 cọ không còn khóa, và log `adb logcat -v threadtime \| grep ' VGL\.'` không có "Pro brushes: not saved". Không dựa vào dòng "ad watched: true": cờ đó đọc `fullScreenAdShowing` lúc thưởng tới, không cho biết mốc đã lưu. Dev làm, vì kịch bản emulator không xem quảng cáo được (dưới) |

**Vì sao không có kịch bản emulator.** Đường lỗi chỉ xảy ra khi thưởng tới sau lúc rời màn, tức phải chạm "Watch ad", đóng hộp thoại trong lúc chờ rồi rời màn, và xem hết một quảng cáo có thưởng thật. Kịch bản không chạm quảng cáo, và lúc chờ phụ thuộc quảng cáo đã nạp sẵn hay chưa (mục 4, bước kiểm tay), nên không viết được thành bước ổn định. (Rà soát trước khi duyệt: bản trước ghi rằng `consent decline` đóng cổng quảng cáo; điều đó sai, `T-025-hinh-va-chu.txt` qua với dòng layer đầy đủ, tức cổng vẫn bật.) Plan không thêm hay nối bước nào vào tệp kịch bản; tổng `timeout:` giữ 1720 giây.

**Lần chạy đỏ trên khung rỗng (đã đo, mục 4.1).** Khung rỗng của bước 3 là code nhánh chính không đổi: plan không thêm hàm hay tham số mới ở code chính. Commit test gồm `EditorProBrushesTest.kt` và `Fakes.kt`; chỗ giữ lần ghi của bản giả thuộc commit test. Trên `558b84d`: 23 test, 5 đỏ, đúng lý do (bốn test đầu đo ở `e20ca38`, 22 test 4 đỏ; test thứ năm thêm sau rà soát, đo lại cả lớp với `EditorViewModel.kt` của `558b84d`):

- `grantAfterScreenLeft_timeKept_nextOpeningUnlocked`: `expected:<[5000000]> but was:<[]>`.
- `grantWithoutAdAfterScreenLeft_timeKept_noEvent`: `expected:<[2000]> but was:<[]>`.
- `grantAfterScreenLeft_nextScreenAlreadyOpen_unlocks`: `AssertionError` ở câu `proUnlocked` của ViewModel mới sau thưởng. Câu đối chứng trước thưởng qua.
- `screenLeftDuringWrite_writeFinishes`: `expected:<[1000]> but was:<[]>`. Hai câu đối chứng trước `store.clear()` qua.
- `grantAfterScreenLeft_writeFails_logged`: `expected:<1> but was:<0>` ở `unlockWritesStarted`.

**Đột biến (L-030).** Trả lệnh ghi về `viewModelScope.launch` (đúng code nhánh chính): cả 5 test mới đỏ như trên, 18 test cũ qua. `screenLeftDuringWrite_writeFinishes` giữ lệnh ghi đầu chưa xong bằng `holdUnlockWrite()`, nên nó chỉ qua khi lệnh ghi đã bắt đầu sống qua được `store.clear()`.

**Ngoại lệ viết test trước:** Không có.

### 4.1. Chạy thử

- **Đã chạy thử:** toàn bộ plan, ngày 2026-12-22, trên nhánh `trial/T-067-goi-co-mat-moc` tách từ `origin/main` ở `558b84d`. Commit test `e20ca38` (4 test và bản giả, đỏ đúng lý do ở mục 4), commit code `c621355` (`EditorViewModel.kt`, 6 dòng thêm và 3 dòng bỏ), commit test thứ hai `fdc8003` (test `grantWithoutAdAfterScreenLeft_timeKept_noEvent`, thêm sau rà soát độc lập, chỉ đổi `EditorProBrushesTest.kt`).
- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests '*EditorProBrushesTest'` trên `e20ca38` (đỏ) và trên `c621355` (cùng `*EditorAutosaveTest`), rồi `scripts/check.sh` trên `c621355`. Với `fdc8003`: cùng lệnh, một lần với `EditorViewModel.kt` của `558b84d` (đỏ), một lần với code đã sửa.
- **Kết quả:** trên `e20ca38`: 22 test, 4 đỏ (mục 4). Trên `c621355`: `EditorProBrushesTest` 22/22 qua, `EditorAutosaveTest` 53/53 qua. Với `fdc8003`: code của `558b84d` 23 test, 5 đỏ; code đã sửa 23/23 qua. Không chạy lại `check.sh` sau `fdc8003`, vì commit đó chỉ thêm một test. `./gradlew :feature:editor:ktlintCheck --max-workers=2` trên `fdc8003`: BUILD SUCCESSFUL, `ktlintTestSourceSetCheck` UP-TO-DATE vì cùng tệp đã được kiểm qua ngay sau khi thêm test, trong lần chạy `EditorProBrushesTest` có kèm `ktlintCheck`. `scripts/check.sh` trên `c621355` (macOS, khoảng 9 phút): thoát 0, "Cổng chất lượng: QUA"; test JVM 4440 test, 0 lỗi (`:feature:editor` 997), 239 ảnh screenshot, không ảnh chuẩn nào đổi. Nhánh thử đã đẩy lên `origin`.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không đổi vị trí, định dạng hay nhịp quảng cáo, không sửa `:core:ads` (1, 7). Không thêm hay sửa sự kiện; `brush_pack_unlock_rewarded` giữ chỗ và điều kiện (4). Khóa DataStore giữ nguyên, không chuyển dữ liệu cũ (9).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 1 | Một hàm của `EditorViewModel.kt` và hai tệp test trong `:feature:editor`; không đổi giao diện công khai |
| B. Độ rõ của yêu cầu | 1 | KB-3 rõ và đã chốt. AI tự quyết một chi tiết nhỏ: màn đã đóng thì cọ vừa chạm không được chọn sẵn (câu hỏi 1) |
| C. Khả năng kiểm chứng tự động | 2 | Phần ViewModel kiểm được tự động bằng `ViewModelStore.clear()`, và đường của `:core:ads` có test sẵn. Nhưng lỗi thuộc vòng đời ứng dụng, và toàn luồng (hộp thoại đóng trong lúc chờ, rời màn, quảng cáo thật tới sau) chỉ kiểm được trên máy thật |
| D. Ảnh hưởng chéo | 2 | `EditorViewModel.kt` và `Fakes.kt` cũng do T-034 sửa; `EditorViewModel.kt` cũng do T-035 sửa, cùng đợt |
| E. Độ mới của kỹ thuật | 0 | Đúng mẫu `workScope` đã có (T-020, T-032, T-033) và mẫu test `ViewModelStore` của `EditorAutosaveTest` |
| **Tổng** | 6 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không. `workScope` là của riêng `EditorViewModel`.
- T-034 (gói hiệu ứng âm thanh, plan trên nhánh `origin/claude/plan-T-034-goi-hieu-ung`) sửa `EditorViewModel.kt`. Plan đó đổi chỗ `proOpen` và thêm `onSoundPacksGranted` theo mẫu `onProBrushesGranted`, ghi mốc gói hiệu ứng trên `workScope` (mục 3.1 của plan đó), cùng cách với plan này. Câu hỏi 9 của plan đó chính là nguồn của T-067. T-034 cũng sửa `Fakes.kt`, phần `FakeEditorRepository` ngay cạnh các trường `unlockedAt`, `unlockWrites` mà plan này sửa. Plan T-034 không sửa lệnh ghi mốc của gói cọ.
- T-035 (phát thử) sửa `EditorViewModel.kt`, có thể cả phần dùng `workScope`. Plan này chỉ đổi `onProBrushesGranted` và hai KDoc.
- T-034 hay T-035 chạy trước và thêm tham số vào hàm dựng `EditorViewModel`: phiên cập nhật `storedViewModel()` của `EditorProBrushesTest` (truyền bản giả như `newViewModel()` của cùng lớp), là phần nối theo ADR-0029, không đổi câu khẳng định nào.
- Đề xuất thứ tự chạy: T-067 trước T-034 và T-035, vì nó độc lập, nhỏ và sửa lỗi người dùng đang gặp. Chạy sau một trong hai task đó thì áp phần của T-067 bằng `git apply --3way` theo mục 3.1. Lệnh `onProBrushesGranted` vẫn còn (T-034 không bỏ nó), nên xung đột chỉ là dịch dòng và sửa tay được. T-034 hay T-035 dừng giữa chừng không ảnh hưởng plan này.

## 7. Điều kiện dừng riêng

- Một test cũ của `EditorProBrushesTest` hay `EditorAutosaveTest` đỏ sau khi đổi scope: dừng. Plan nói lệnh đổi không làm đổi hành vi nào khi màn còn mở.
- Cần sửa `:core:ads` để thưởng tới được ViewModel: dừng. Plan dựa vào hành vi có sẵn của `RewardedAction`, không đổi nó.

## 8. Câu hỏi cho người duyệt

1. **Thưởng tới sau lúc rời màn thì cọ vừa chạm có được chọn ở lần mở sau không?** Cọ đang chờ nằm trong `SavedStateHandle` của mục back stack đã bị gỡ, nên mất theo màn. Lần mở sau gói mở, cọ đang chọn là cọ người dùng chọn lần trước (hay "Pencil").
   - Đề xuất của AI: giữ như vậy. Người dùng đã rời màn đó, và tiêu chí 3 chỉ cần 4 cọ mở trong 24 giờ. Muốn chọn sẵn thì phải lưu cọ đang chờ xuống máy, việc lớn hơn cỡ S. Nếu cần thì tách ticket riêng.
2. **Thưởng tới hai màn trong cùng một lượt.** Người dùng rời màn, mở lại màn vẽ trong 5 giây chờ rồi chạm "Watch ad" lần nữa. Theo code `RewardedTurns`, lần chạm sau nhập vào lượt đang chờ (`Deciding.followers`), và mỗi người gọi nhận kết quả một lần, nên cả hai ViewModel có thể nhận `Granted`. Trên nhánh chính sự kiện `brush_pack_unlock_rewarded` khi đó đã có thể ghi hai lần cho một quảng cáo, vì sự kiện ghi ngay, không chờ lệnh ghi mốc. Sau plan này mốc cũng có thể ghi hai lần, cách nhau vài mili giây, và gói vẫn mở đúng 24 giờ. Chưa chạy thử trường hợp này.
   - Đề xuất của AI: không sửa trong T-067, vì sửa sẽ đụng cách đếm sự kiện (điểm chặn 4). Ghi thành phản hồi riêng nếu người duyệt thấy cần.

Ghi chú ngoài phạm vi: `onExtraLayersGranted` (mở layer 6 tới 10 bằng quảng cáo có thưởng) đi qua `afterHistory` (khoảng dòng 1131 tới 1141 ở `558b84d`). Thưởng tới sau lúc rời màn thì không mất. `onCleared` hủy `viewModelScope` và cả `historyJob`, nên `afterHistory` thấy `isActive == false` và chạy `grantExtraLayers` ngay. `requestSave` chạy trên `workScope` (dòng 2387 tới 2400). Chỗ có thể mất hẹp hơn: thưởng tới khi màn còn mở và một lần hoàn tác hay làm lại đang chạy. `afterHistory` khi đó chờ trên `viewModelScope`, và màn bị gỡ trước khi lần đó xong thì lời chờ bị hủy cùng thưởng. Suy từ code, chưa chạy thử. Đề xuất ghi phản hồi riêng, không sửa trong T-067.

## 9. Quyết định duyệt

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật
- **Ghi chú:** Duyệt cả đợt 20261222-01 ngày 2026-12-23, trong phiên. AI ghi theo lời Nhật, nguyên văn: "Duyệt.", trả lời câu hỏi của AI: "Anh có duyệt đợt 20261222-01 (T-067, T-035 cỡ L rủi ro cao, T-034 cỡ M, duyệt chéo T-035 và T-034) không, hay muốn em tóm tắt các câu hỏi ở mục 8 của ba plan trước?" Trước câu hỏi đó AI đã nói danh sách để `start: auto`, merge là phiên chạy ngay. Người duyệt không trả lời riêng từng câu ở mục 8 và không yêu cầu đổi gì, nên plan được duyệt như đã viết: mọi câu theo đề xuất của AI. Không sửa trường hợp thưởng tới hai màn trong một lượt (câu 2).

## 10. Nhật ký thực hiện

### RUN-20261222-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #136, commit merge `dc5564c`, 2026-12-23 05:16 UTC).
- **Nhánh, PR:** `claude/T-067-goi-co-mat-moc`, PR #136. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** phiên chính tự làm bước 3 tới 5 (task nhỏ). Chép ba tệp từ nhánh thử `fdc8003` theo mục 3.1: test `71a1395`, code `4b9f982`.
- **Test viết trước:** 5 test mới, 5 đỏ đúng lý do của mục 4 trên code cũ. Test JVM mọi module lúc đó: chỉ 5 test này đỏ.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 3 ghi chú, chưa sửa:
  1. KDoc của `proMark` ("Only this view model writes the time of the pack") không còn đúng hẳn, vì ViewModel của màn đã rời cũng ghi được mốc.
  2. Rời màn khi chờ quảng cáo, mở lại màn vẽ, chạm "Glow" mà không bấm "Watch ad", rồi thưởng tới ViewModel cũ: gói mở nhưng "Glow" không được chọn, và có thể được chọn muộn sau khi hệ thống khôi phục app. Suy từ code, chưa chạy thử, rất hiếm.
  3. Máy hết chỗ lưu đúng lúc thưởng tới sau khi rời màn: mốc vẫn mất, chỉ có dòng log. Plan đã chấp nhận.
- **Kết quả CI:**
  - `scripts/check.sh` trên `4b9f982`: "Test JVM: 4441 test, 0 lỗi. Ảnh screenshot: 239", "Cổng chất lượng: QUA".
  - `pr-check` 51248788835: đỏ hai lần vì `repo.maven.apache.org` trả 429 (PB-09), xanh ở lần chạy thứ ba. Không sửa code.
  - `main-guard`: 51254662759 xanh (guard, ui-test).
- **Lệch so với plan:** Không có.
- **Cần người xem:** bước máy thật với quảng cáo thật ở mục 4.
