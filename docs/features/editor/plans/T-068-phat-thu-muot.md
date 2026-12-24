---
ticket: T-068
title: Phát thử không khựng khi lặp có nhiều âm, im ngay khi rời màn, giữ màn hình sáng
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 8                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 6.2M         # trung vị cỡ S của scripts/token-usage.py estimate (11 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at: 2026-12-24
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-068: PHÁT THỬ KHÔNG KHỰNG KHI LẶP CÓ NHIỀU ÂM, IM NGAY KHI RỜI MÀN, GIỮ MÀN HÌNH SÁNG

## 1. Tóm tắt

Sửa ba điều thấy ở phiên thử máy thật TS-20261223-02. Các lời gọi `MediaPlayer` rời luồng chính, sang một hàng đợi chạy lần lượt, và lúc dừng không còn tua về đầu; phát thử dừng ở `ON_PAUSE` thay vì chờ `ON_STOP`; màn hình được giữ sáng khi đang phát. Chỉ sửa `:feature:editor`. Phần thứ tự và luồng kiểm bằng test JVM. Đã đo trên máy thật (mục 4.1): nhịp khung đạt ở cả hai lượt đo (dự án 48 khung), âm im sớm hơn hẳn khi rời màn; âm của vòng mới vẫn có thể vào trễ tới khoảng 270 ms như trước (câu hỏi 3).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-10, tiêu chí 3 | Dự án 200 khung × 5 layer phát ở 12 khung/giây, ít nhất 95% khung đúng nhịp trong 3 vòng | Ngưỡng này cũng phải giữ khi dự án có nhiều âm (FB-20261223-01): âm không được làm chậm luồng chọn khung |
| KB-10, tiêu chí 4 | Khi dự án có âm thanh thì âm thanh phát khớp với khung | Rời màn thì im ngay (FB-20261223-03). Độ trễ của âm lúc vòng lại không tệ hơn trước, chưa được chữa (câu hỏi 3) |
| Ngoài tiêu chí | Góp ý FB-20261223-04 | Đang phát thì màn hình không tự tắt; dừng thì trả lại như cũ (câu hỏi 2) |

Thiết kế tham chiếu: Không có thiết kế riêng, giao diện không đổi.

ADR liên quan: ADR-0019 (log), ADR-0031 (test có sẵn).

## 3. Giải pháp

### 3.1. Cách làm

**Số đo trên máy thật** (Redmi Note 12, Android 15, 48 khung, 8 âm, log hệ thống): ở lần vòng lại, dừng và tua 8 bộ phát mất khoảng 13 ms, rồi phát lại 5 âm của khung 1 mất khoảng 240 ms, có hai quãng chờ hơn 100 ms. Lúc mới bấm phát, 5 âm đó chỉ mất 13 ms. Mọi lời gọi này nằm trên luồng chính, cũng là luồng chọn khung, nên khung phải chờ âm. Các quãng chờ nằm giữa `seekTo` và `start` của cùng một âm, chưa rõ vì sao. Giả thuyết ban đầu (chờ lệnh `seekTo(0)` mà `stopAll` vừa gửi) đã bị số đo bác: bỏ lệnh đó thì quãng chờ vẫn còn. Vì vậy phần chữa được khựng là đưa lời gọi ra khỏi luồng chính.

**`AndroidSoundPlayer`:**

- Nhận thêm `worker: Executor`, mặc định `Dispatchers.IO.limitedParallelism(1).asExecutor()`: chạy lần lượt, đúng thứ tự gọi, không giữ riêng luồng nào nên không có gì phải đóng.
- `play`, `stopAll` và việc nhả bộ phát (`letGo`) lấy danh sách bộ phát ngay lúc gọi, rồi giao phần gọi `MediaPlayer` cho `worker`. Luồng chính không chờ `MediaPlayer` nào.
- `stopAll` chỉ `pause`, không `seekTo(0)`: `play` luôn tự tua tới chỗ cần phát, nên lần tua kia thừa.
- Lệnh `play` còn chờ trong hàng đợi khi có lần dừng, tải hay nhả mới thì bị bỏ qua (số đếm `turn`). Hoạt hình vài khung có thể vòng lại nhanh hơn thời gian hệ thống phát các âm; không bỏ thì hàng dài dần, âm trễ dần và còn kêu sau khi dừng. Cái giá: vòng ngắn hơn thời gian phát hết các âm (30 tới 270 ms cho 5 âm) thì vài âm cuối danh sách có thể không kêu (câu hỏi 4).
- `load`: bước giữ hay nhả bộ phát vừa tạo chuyển vào trong khối `withContext(Dispatchers.IO + NonCancellable)`. Trước đây nó nằm sau khối, nên bấm dừng khi âm còn đang tải thì coroutine đã hủy không quay lại đó và các bộ phát không được nhả (lỗi có từ T-035, thấy khi rà soát).

**`EditorRoute`:** `LifecycleEventEffect(ON_PAUSE)` gọi `onPlayStop()`. `ON_STOP` giữ nguyên phần lưu và dừng ghi âm; phần dừng phát của nó khi đó không còn gì để làm. `KeepScreenOn()` có sẵn (T-032) đổi từ `private` sang `internal` và được gọi khi `playback != null`.

**Trường hợp chồng nhau:** bấm dừng ngay sau khi vòng lại thì các `play` chưa tới lượt bị bỏ qua, `play` đang chạy dở xong trước, rồi `pause` và `release` chạy, nên âm không sót lại. Bấm phát lại trong lúc các bộ phát cũ còn đang nhả: bộ phát mới được tạo riêng, lệnh `play` của nó xếp sau. `play` gọi sau `release` thì không còn bộ phát nên không làm gì.

**Cách lấy code từ nhánh thử.** Code và test đủ của plan nằm ở nhánh `trial/T-068-phat-thu-muot` trên GitHub, một commit trên `e15e27b`. Mô tả ở trên là nghĩa của code đó; lệch nhau thì dừng và báo.

1. `git fetch origin +refs/heads/trial/T-068-phat-thu-muot:refs/remotes/origin/trial/T-068-phat-thu-muot`, rồi `git rev-parse origin/trial/T-068-phat-thu-muot` phải là `bd33db853117993915586a31ec14b97b2da241c7`. Khác thì dừng và báo, không chép.
2. **Commit test:** áp `git diff e15e27b origin/trial/T-068-phat-thu-muot -- feature/editor/src/test/kotlin | git apply --3way`. Khung rỗng: `AndroidSoundPlayer` chỉ thêm tham số `worker: Executor` vào constructor và giá trị cho constructor có `@Inject`, chưa dùng. Trong bảy test mới hay viết lại, sáu phải đỏ như mục 4.1; `soundEndedByItself_playsAgain` qua sẵn, rồi commit.
3. **Commit code:** trả `AndroidSoundPlayer.kt` về bản nhánh chính (`git checkout origin/main -- <tệp>`), rồi áp `git diff e15e27b origin/trial/T-068-phat-thu-muot -- feature/editor/src/main | git apply --3way`.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/AndroidSoundPlayer.kt` | `worker`, `turn`, không tua khi dừng |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/SoundPlayer.kt` | KDoc của `stopAll` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | KDoc của `onPlayStop` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Dừng phát ở `ON_PAUSE`, giữ màn hình sáng khi phát |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundSheet.kt` | `KeepScreenOn` thành `internal`, KDoc |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/AndroidSoundPlayerTest.kt` | Bốn test mới, một test viết lại (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorPlaybackScreenTest.kt` | Hai test mới |

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có
- Quảng cáo: Không chạm
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** Không thêm. `View.keepScreenOn` không cần quyền; không thêm: `WAKE_LOCK`
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| `stopAll` dừng và tua về 0 | `stopAll` chỉ dừng; `play` tự tua | `AndroidSoundPlayerTest.stopAll_pausesAndRewinds_playAgainFromStart` | Đổi tên thành `stopAll_pauses_playAgainFromWhereAsked`. Câu mới: sau `stopAll` vị trí vẫn là 1000; sau `play(music, 0)` thì bộ phát chạy và vị trí là 0 |
| Lời gọi `MediaPlayer` chạy ngay trên luồng gọi | Chạy trên `worker` | Các test khác của `AndroidSoundPlayerTest` | Giữ mọi câu; phần dựng truyền `worker` chạy ngay (`{ it.run() }`) |
| Phát dừng ở `ON_STOP` | Dừng ở `ON_PAUSE`, trước `ON_STOP` | `EditorPlaybackScreenTest.route_appToBackground_stopsPlayback` | Giữ |
| Màn hình chỉ giữ sáng khi ghi âm | Cả khi phát thử | `EditorSoundSheetTest.recording_keepsTheScreenOn_onlyWhileRecording` | Giữ: test đó không phát thử |

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-10, tiêu chí 3: âm không giữ luồng chọn khung | Unit test (Robolectric) | `AndroidSoundPlayerTest.playStopRelease_runOnTheWorker_inTheOrderAsked`: mỗi lời gọi `play`, `stopAll`, `play`, `release` chưa đổi trạng thái bộ phát nào cho tới khi việc của nó trong hàng đợi được chạy |
| Vòng ngắn: lệnh phát không dồn hàng | Unit test | `AndroidSoundPlayerTest.playStillWaiting_whenStoppedOrReleased_isLeftOut` |
| KB-10, tiêu chí 4: vòng mới phát từ đúng chỗ | Unit test | `AndroidSoundPlayerTest.stopAll_pauses_playAgainFromWhereAsked`; có sẵn: `EditorPlaybackTest.sounds_restartWhenLoopWraps` |
| Bấm dừng khi âm còn đang tải | Unit test | `AndroidSoundPlayerTest.cancelledAndReleasedWhileLoading_letsGoOfWhatItMade`: hủy job gọi rồi mới cho đọc xong; bộ phát đã tạo phải được nhả |
| Âm đã phát hết thì vòng sau phát lại | Unit test | `AndroidSoundPlayerTest.soundEndedByItself_playsAgain` (qua sẵn trên code cũ: canh việc bỏ lệnh tua) |
| Rời màn thì dừng ngay | Compose UI test | `EditorPlaybackScreenTest.route_paused_stopsPlaybackAtOnce`: activity về `STARTED` (chỉ `ON_PAUSE`) thì phát dừng, âm được nhả; trở lại thì không tự phát |
| Giữ màn hình sáng | Compose UI test | `EditorPlaybackScreenTest.route_keepsTheScreenOn_onlyWhilePlaying` |
| KB-10, tiêu chí 3 và 4 trên máy | Kiểm tra thủ công (máy thật: FPS, khung hình) | Dự án 48 khung, 8 âm, trong đó khoảng 5 âm ở khung 1, và một âm dài hơn cả vòng, "Loop" bật: ba lượt, mỗi lượt ít nhất 5 vòng rồi dừng, ghi số của từng lượt; log "Play: stopped frames=<n> onTime=<m>" có `m / n` từ 0,95 ở cả ba lượt (trước khi sửa thay đổi từ 91,7% tới 97,9%, nên một lượt đạt chưa nói lên gì). Ghi thêm độ trễ của âm bằng log hệ thống (`MediaPlayerService`), từ `pause` đầu tiên tới `start` cuối cùng của các âm ở khung 1 mỗi lần vòng lại: không tệ hơn trước khi sửa (tới khoảng 270 ms). Bấm phát rồi dừng liên tiếp 5 lần: không lỗi, không còn âm nào kêu |
| Vòng ngắn trên máy | Kiểm tra thủ công (máy thật: khác, emulator CI chạy `-noaudio`) | Dự án 2 khung có 5 âm ở khung 1, "Loop" bật, phát 20 giây rồi dừng: im ngay, `onTime / frames` từ 0,95. Vài âm không kêu ở một số vòng là đúng thiết kế (câu hỏi 4) |
| Rời màn trên máy | Kiểm tra thủ công (máy thật: khác, emulator CI chạy `-noaudio`) | Đang phát có nhạc, bấm Home: im trong khoảng nửa giây (trước khi sửa: 1,2 tới 1,5 giây) |
| Màn hình không tắt | Kiểm tra thủ công (máy thật: khác, chờ hết thời gian tắt màn hình của máy) | Đặt tắt màn hình 30 giây, phát lặp hơn một phút: màn hình vẫn sáng; bấm dừng, không chạm 30 giây: màn hình tắt |

**Ngoại lệ viết test trước:** Không có. Nhịp thật và âm thanh thật không đo được trên JVM, nên nằm ở các bước máy thật.

### 4.1. Chạy thử

Không bắt buộc (E dưới 2), vẫn chạy thử:

- **Đã chạy thử:** 2026-12-24, code và test đủ, nhánh `trial/T-068-phat-thu-muot` `bd33db8` trên `origin/main` e15e27b, máy macOS.
- **Đỏ trên khung rỗng:** làm đúng bước 2 của mục 3.1 trên `origin/main` `da9a11c`, 25 test chạy, 6 đỏ. Năm test đỏ ở câu khẳng định: `playStopRelease_runOnTheWorker_inTheOrderAsked`, `stopAll_pauses_playAgainFromWhereAsked`, `cancelledAndReleasedWhileLoading_letsGoOfWhatItMade`, `route_paused_stopsPlaybackAtOnce`, `route_keepsTheScreenOn_onlyWhilePlaying`. `playStillWaiting_whenStoppedOrReleased_isLeftOut` đỏ bằng `NoSuchElementException`, vì khung rỗng chưa xếp việc nào vào hàng đợi; trên bản có hàng đợi mà chưa có `turn` thì nó đỏ ở câu khẳng định.
- **Bước 3** áp sạch, kết quả trùng nhánh thử.
- **Qua với code:** mọi test của `*AndroidSoundPlayerTest`, `*EditorPlayback*`, `*EditorSound*`.
- **`scripts/check.sh` trên bản cuối:** phần cổng chất lượng qua ("Test JVM: 4625 test, 0 lỗi. Ảnh screenshot: 250", "Cổng chất lượng: QUA"), chạy riêng bằng đúng các lệnh của script. Phần test script chưa qua trên máy này: hai lượt đỏ ở một rồi hai test `device-scenario: the file deadline ...`, là test đòi đúng số giây, khi máy đang quá tải (tải trung bình 40 tới 70 trên 12 nhân). Nhánh thử không sửa script nào.
- **Rà soát độc lập (2026-12-24), hai lần:** không lỗi chặn trong code. Đã sửa: bộ phát không được nhả khi dừng lúc đang tải; lệnh phát dồn hàng khi vòng ngắn (cả hai có test); số đo và câu chữ của plan. Phần sửa sau lần hai đã được chính người rà soát đó xem lại: không còn gì chặn.
- **Đo trên máy thật (2026-12-24, Redmi Note 12, Android 15):** hai bản build cùng cách, một từ `e15e27b`, một từ code thử, cài bằng tên gói riêng. Cùng dự án 48 khung, 12 fps, 8 âm (5 âm ở khung 1, có một âm 8 giây dài hơn vòng), mỗi lượt khoảng 24 giây. Code đo chưa có `turn` (thêm sau khi rà soát); phần còn lại chỉ khác bản cuối ở chú thích.

  | Đo | Code cũ | Code mới |
  | --- | --- | --- |
  | Khung đúng nhịp, lượt 1 | 273/288 (94,8%) | 280/283 (98,9%) |
  | Khung đúng nhịp, lượt 2 | 282/288 (97,9%) | 289/289 (100%) |
  | Từ `pause` đầu tới `start` cuối lúc vòng lại, lượt 1 | 68 tới 253 ms | 149 tới 266 ms |
  | Như trên, lượt 2 | 44 tới 247 ms | 30 tới 154 ms |
  | Bấm Home tới khi im (một lượt) | 1,15 giây | 0,27 giây |
  | Cờ giữ màn hình sáng khi phát | không | có, dừng thì hết |
  | Phát rồi dừng liên tiếp 5 lần | không đo | không lỗi, không âm nào sót |

  Một dự án 8 âm khác, chỉ có một âm còn kêu lúc vòng lại (dự án ở bảng có ba), đạt 281/284 trên code cũ, một lượt.
- **Chưa chứng minh được:** nghe bằng tai; hoạt hình vài khung; dự án 200 khung × 5 layer có nhiều âm; màn hình không tắt khi hết giờ của máy (mới thấy cờ được bật); máy khác. Mỗi số chỉ có một hay hai lượt.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 1 | Ba file code trong một module |
| B. Độ rõ của yêu cầu | 1 | Ngưỡng của KB-10 không nói riêng về dự án nhiều âm; giữ sáng màn hình là góp ý |
| C. Khả năng kiểm chứng tự động | 3 | Thứ tự và luồng có test; nhịp thật, vòng đời và âm chỉ đo được trên máy |
| D. Ảnh hưởng chéo | 2 | `EditorScreen.kt` cũng được T-037 và T-038 sửa |
| E. Độ mới của kỹ thuật | 1 | Hàng đợi một luồng là biến thể nhỏ của cách dùng `Dispatchers.IO` đã có |
| **Tổng** | 8 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có ngoài `:feature:editor`.
- Task khác trong sprint có thể xung đột: T-037 sửa `EditorScreen.kt` ở chỗ khác (nối ViewModel, thẻ test).
- Đề xuất thứ tự chạy: T-068 trước T-037, vì nhỏ hơn.

## 7. Điều kiện dừng riêng

Không có.

## 8. Câu hỏi cho người duyệt

1. **Chia đôi màn hình trên Android 8 và 9:** chạm sang app bên cạnh thì app nhận `ON_PAUSE` dù vẫn hiện, nên phát thử dừng. Đề xuất của AI: chấp nhận; từ Android 10 hai app cùng hoạt động nên không gặp.
2. **Giữ màn hình sáng không giới hạn thời gian** khi "Loop" bật và người dùng bỏ máy đó. Đề xuất của AI: chấp nhận, như app xem video; dừng phát hay rời màn là trả lại.
3. **Âm của vòng mới vẫn có thể vào trễ tới khoảng 270 ms**, như trước khi sửa. Chưa rõ nguyên nhân; plan này chỉ làm cho hình không phải chờ theo. Đề xuất của AI: chấp nhận cho T-068, và ghi độ trễ của âm thành phản hồi riêng để tìm cách khác (ví dụ `SoundPool` cho hiệu ứng ngắn). Video xuất ra không đi qua đường phát này.
4. **Hoạt hình rất ngắn (1 tới 3 khung) có nhiều âm:** vòng quay lại trước khi máy kịp phát hết các âm, nên vài âm có thể không kêu khi xem thử. Đề xuất của AI: chấp nhận, vì cách kia là âm dồn lại, trễ dần và còn kêu sau khi dừng.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, 2026-12-24. AI ghi theo lời Nhật trong phiên, nguyên văn: "Duyệt. Đồng ý triển khai tiếp theo theo đề xuất của AI.", trả lời câu hỏi của AI: "Anh có duyệt plan T-068 với cả bốn đề xuất trên, và đồng ý để em ghi lời duyệt rồi merge PR #148 vào `main` khi CI xanh không?"
- **Ghi chú:** cả bốn câu hỏi ở mục 8 theo đề xuất của AI. Độ trễ của âm lúc vòng lại ghi ở FB-20261224-01.

## 10. Nhật ký thực hiện

### RUN-20261224-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #150, commit merge `e24e154`, 2026-12-24 06:22 UTC).
- **Nhánh, PR:** `claude/T-068-phat-thu-muot`, PR #150. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** phiên chính làm bước 3 tới 5 trong worktree riêng, lấy code từ nhánh thử `bd33db8` theo mục 3.1: test và khung rỗng `66d5a22`, code `147cbee`. Áp sạch; kết quả trùng nhánh thử.
- **Test viết trước:** test JVM mọi module trên khung rỗng: 4625 test, 6 đỏ, đúng sáu test ở mục 4.1, không test nào của module khác đỏ.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 4 ghi chú (báo cáo phiên, mục Cần người kiểm tra).
- **Kết quả CI:**
  - `scripts/check.sh` trên `147cbee`: "Test JVM: 4625 test, 0 lỗi. Ảnh screenshot: 250", "Cổng chất lượng: QUA". Phần test script, chưa qua trên máy macOS lúc chạy thử, qua ở đây.
  - `pr-check` 51522969023 xanh, một vòng.
  - `main-guard`: 51525870600 xanh (guard, ui-test).
- **Lệch so với plan:** Không có tệp ngoài mục 3.2, tệp test không đổi sau commit test. Test cũ viết lại đúng câu ở mục 3.5: `AndroidSoundPlayerTest.stopAll_pauses_playAgainFromWhereAsked`.
- **Cần người xem:** các bước máy thật ở mục 4 (nhịp khung và âm, vòng ngắn, rời màn, màn hình không tắt).
