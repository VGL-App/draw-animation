---
ticket: T-069
title: Nhập video làm lớp vẽ theo nhanh hơn
status: done
version: 1
risk_score: 7
risk_level: medium
token_estimate: 14.4M        # trung vị cỡ M của scripts/token-usage.py estimate (39 task)
blocking_points: []
run_order: 3
reviewer: Nhật
cross_reviewer:
approved_at: 2027-01-01
lane:
---

# PLAN T-069: NHẬP VIDEO LÀM LỚP VẼ THEO NHANH HƠN

## 1. Tóm tắt

Video được giải mã một lượt từ đầu bằng `MediaCodec`, thay cho tua lại từ khung gốc cho mỗi ảnh. Mỗi nhịp của dự án vẫn lấy đúng khung gần mốc thời gian nhất như hiện nay. Máy hay video mà cách mới không đọc được, kể cả khi lỗi giữa chừng, thì các ảnh còn lại lấy bằng cách cũ. Phần logic kiểm bằng test JVM với bộ giải mã giả, phần giải mã thật bằng test trên emulator của CI; thời gian 30 giây chỉ đo được trên máy thật.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-12, tiêu chí 3 | Khi chọn một video thì video được chia theo tốc độ khung của dự án và hiện làm nền theo từng khung; video dài hơn 10 giây thì chỉ lấy 10 giây đầu | Kết quả không đổi, chỉ nhanh hơn: cùng số ảnh, cùng mốc thời gian, cùng cỡ (cạnh dài tối đa 1280 px), đúng chiều, đúng màu |
| KB-12, trường hợp đặc biệt | Khi file không đọc được thì báo lỗi ngắn trên màn vẽ, dự án không đổi | Cách mới lỗi thì thử cách cũ; chỉ báo lỗi khi cách cũ cũng không đọc được, như hiện nay |
| Ticket | Cùng video đó nhập xong trong 30 giây trên cùng máy; đo thêm video có khung gốc thưa | Đo trên Redmi Note 12 (phản hồi FB-20261225-02: 42,3 giây). Phiên tự chạy không đo được |

Thiết kế tham chiếu: Không có thiết kế riêng. Giao diện không đổi.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0019 (log), ADR-0043 (test trên emulator chạy sau merge).

## 3. Giải pháp

### 3.1. Cách làm

Chỉ bộ đọc video trong `:feature:editor` đổi. `ReferenceReader`, `DefaultReferenceStore`, tiến độ, hủy và giao diện giữ nguyên. `:feature:export` đã dùng `MediaCodec` qua một cổng nhỏ có bản giả (`SoundReader`, `MediaCodecPcmDecoder`); plan theo cùng mẫu nhưng không dùng chung code, vì feature không phụ thuộc feature khác, và phần trùng chỉ là vài dòng nạp dữ liệu.

**1. Cổng `VideoFrames`** (`VideoFrames.kt`): `degrees`, `times(untilMicros)`, `read()` trả `Frame(timeMicros)`, `NotYet` hay `End`, `image(maxSide)` cho khung vừa đọc, `close()`. Bản thật là `AndroidVideoFrames`, trên `MediaExtractor` và `MediaCodec`:

- `times` đọc thời gian của mọi mẫu mà không giải mã, tới 1 giây quá mốc cuối (mẫu nằm theo thứ tự giải mã, khung hiện trước có thể tới sau), xếp lại, rồi `seekTo(0)`. Sau đó `sampleTime` khác thời gian của mẫu đầu đã ghi thì ném `IOException` (tệp không tua chính xác được), để cách cũ làm. Hết tệp nhận ra bằng `advance()` hay `sampleTrackIndex`, không bằng thời gian âm, vì mẫu đầu có thể âm. Vòng này cũng kiểm hủy.
- Bộ giải mã lấy bằng `createDecoderByType`, không dùng `Surface`, màu `COLOR_FormatYUV420Flexible`. Mỗi lần `read()` trả vùng đệm của khung trước, nạp mọi vùng đệm vào đang trống, chờ kết quả tối đa 10 ms. Khung cuối có thể mang luôn cờ hết: trả khung đó trước, lần sau mới `End`.
- Khung không cần thì trả vùng đệm ngay, không đổi màu, không nén.
- `isPlain()` nhận video 8 bit, điểm ảnh vuông. Video HDR (`COLOR_TRANSFER_HLG`, `COLOR_TRANSFER_ST2084`), BT.2020 hay điểm ảnh không vuông (`sar-width` khác `sar-height`) thì báo lỗi ngay lúc mở, để cách cũ làm như hiện nay. `image.format` khác `YUV_420_888` (ví dụ 10 bit mà tệp không khai) cũng là lỗi. `image()` gọi lại `isPlain()` trên định dạng đầu ra của chính vùng đệm đó: video 10 bit HLG chỉ khai trong luồng bit mà bộ giải mã tự hạ xuống 8 bit thì qua được phép kiểm lúc mở, và ảnh sẽ bạc màu.

**2. Chọn khung** (`VideoBeats.kt`): `nearestTimes(times, fps, total)` cho mỗi nhịp thời gian của khung gần mốc `nhịp × 1 giây / fps` nhất, trước hay sau mốc đều được; hai khung cách đều thì lấy khung trước. Tài liệu của `OPTION_CLOSEST` không nói về trường hợp cách đều, nên ở đó ảnh có thể khác cách cũ một khung của video. Video 30 fps trong dự án 12 fps gặp trường hợp này ở mọi nhịp lẻ; đo thật thì 20 trên 120 ảnh lệch 33 ms so với hiện nay (câu hỏi 5).

`readBeats` đọc một lượt: gặp khung có thời gian từ mốc đang chờ trở lên (cho phép sớm 1 ms, vì có bộ giải mã làm tròn thời gian) thì nén JPEG một lần và đưa cho mọi nhịp cần khung đó. Khung chờ mãi không có thì khung ngay sau thay, nhưng chỉ khi nó cách khung cần không quá một nhịp; xa hơn thì dừng cách mới, để một khung sai chỗ không thành mọi ảnh. Đủ ảnh thì dừng, không giải mã phần sau 10 giây.

**3. Đổi màu** (`YuvImage.kt`): đổi YUV sang `Bitmap` bằng số nguyên, theo `rowStride`, `pixelStride` của từng mặt và `cropRect`; hàng cuối của một mặt có thể ngắn hơn `rowStride`. Ma trận theo `KEY_COLOR_STANDARD` (BT.601, BT.709) và `KEY_COLOR_RANGE` của định dạng đầu ra; không khai (thiếu khóa, hay hệ thống ghi 0) thì cạnh ngắn từ 720 là BT.709, dưới là BT.601, dải hẹp. Chuẩn khác BT.601 và BT.709 thì `isPlain` trả sai, để cách cũ làm. Cạnh dài từ hai lần 1280 trở lên thì gộp trung bình từng ô sáng theo bước nguyên (4K: bước 3, ra 1280 × 720). Phần thu nhỏ còn lại, xoay (`KEY_ROTATION`) và nén do hàm `jpeg` có sẵn làm, cùng chất lượng 80.

**4. Nối và quay về cách cũ** (`AndroidReferenceReader.readVideo`): `MediaMetadataRetriever` vẫn mở trước, để số ảnh và cạnh dài tính như hiện nay. Rồi `readInOrder` thử cách mới và trả số ảnh đã đưa. Vòng lặp cũ chạy tiếp từ số đó, nên không ảnh nào bị đưa hai lần hay bỏ số, và ảnh cuối của cách mới vẫn là ảnh thay thế cho khung hỏng kế tiếp. Cách mới dừng sớm khi:

- mở hay cấu hình lỗi, `IOException`, `RuntimeException` (gồm `MediaCodec.CodecException`), `OutOfMemoryError` ở bất kỳ bước nào, kể cả lúc mở: `DefaultReferenceStore` chỉ bắt `IOException`, nên lỗi lọt ra là app dừng;
- bộ giải mã báo hết trước ảnh cuối (video bị cắt);
- 5 giây chờ bộ giải mã mà không ra khung nào (`nanoTime` truyền vào để test). Đồng hồ đặt lại sau khi đưa xong ảnh, nên thời gian nén và ghi không tính.

Lỗi do `onImage` ném (đầy bộ nhớ khi ghi dự án) không phải lỗi giải mã: ném lại ngay, không thử cách cũ. Hủy được kiểm trước mỗi lần đọc và trước mỗi ảnh; `CancellationException` không bị nuốt. `close()` luôn chạy trong `finally`, lỗi khi đóng bị bỏ qua.

**Điểm nối cho test.** Hàm dựng mà Hilt và test có sẵn dùng giữ hai tham số:

```kotlin
internal class AndroidReferenceReader(
    private val context: Context,
    private val logger: AppLogger,
    private val openVideo: (Uri) -> VideoFrames,
    private val nanoTime: () -> Long = System::nanoTime,
) : ReferenceReader {
    @Inject
    constructor(@ApplicationContext context: Context, logger: AppLogger) :
        this(context, logger, { AndroidVideoFrames.open(context, it) })
}

/** How many images were given. */
internal suspend fun readBeats(
    frames: VideoFrames,
    fps: Int,
    total: Int,
    nanoTime: () -> Long,
    toJpeg: (VideoFrames) -> ByteArray,
    onFailure: (Throwable) -> Unit,
    onImage: suspend (index: Int, jpeg: ByteArray) -> Unit,
): Int
```

Khung rỗng của bước 3: `readInOrder` trả 0, `nearestTimes` trả danh sách toàn 0, `isPlain` trả `true`, hàm đổi YUV trả ảnh trắng đúng cỡ gốc; không dùng `TODO()`.

**Log:** "Reference decoder: <n> of <total> images" mức info; lỗi là cảnh báo "Reference decoder: stopped (<lý do>)", lý do là câu cố định của app (`VideoNotRead`) hay tên lớp lỗi. Không ghi địa chỉ hay tên tệp.

**5. Cửa cho test trên emulator:** hàm công khai `createReferenceReader(context, logger)`, như `createMp4Exporter` và `createGallerySaver` của `:feature:export`.

**Không làm:** giải mã vào `Surface` và đổi màu bằng GPU (phải thêm OpenGL, chỉ đáng khi đo thấy bước đổi màu chậm); giải mã nhiều ảnh song song; đổi giao diện.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/VideoFrames.kt` | Cổng và bản thật trên `MediaExtractor`, `MediaCodec`; `isPlain` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/VideoBeats.kt` | `nearestTimes`, `readBeats` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/YuvImage.kt` | Đổi YUV sang `Bitmap` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/AndroidReferenceReader.kt` | Thử cách mới trước, `createReferenceReader`, KDoc |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/ReferenceVideoReaderTest.kt` | Test bộ đọc với bộ giải mã giả |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/YuvImageTest.kt` | Test đổi màu |
| Tạo | `app/src/androidTest/kotlin/com/vgl/draw/animation/ReferenceVideoTest.kt` | Test giải mã thật trên emulator |

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới
- Quảng cáo: Không chạm
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm (`android.media` của hệ thống, mọi lệnh gọi có từ API 24 trở xuống)

### 3.4. Phương án dự phòng

Không có phương án khác cho code: cách cũ vẫn nằm trong code và tự chạy khi cách mới lỗi. Bộ giải mã thật đã chạy trên máy ảo Android 12, Android 17 và Redmi (mục 4.1); máy ảo của CI (API 34) chưa thử, mục 7 nói cách xử lý.

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` đã chạy: hầu hết test nó liệt kê chỉ khớp vì từ "read" trong tên hàm, ở feature và module khác (chỉ xem tên). Các test chạm tới phần plan đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Mọi ảnh của video lấy bằng `MediaMetadataRetriever` | "`readInOrder` thử cách mới", "Vòng lặp cũ chạy tiếp từ số đó" | `AndroidReferenceReaderTest`: `video_oneImageABeat_atTheirTimes`, `video_larger_longSide1280`, `video_frameMissing_keepsTheOneBefore_noFirstFrame_isNull`, `video_cancelled_stopsBeforeTheNextFrame`, `video_noDuration_orUnreadable_isNull`, `video_releaseFails_keepsTheResult` | Giữ mọi câu. Trên Robolectric bộ giải mã thật báo "No video track", nên các test này kiểm đúng cách cũ, với thêm một dòng cảnh báo trong log |
| Đọc ảnh chụp | Không đổi | `AndroidReferenceReaderTest`: các test `photo_*`, `notAnImage_isNull_withoutTheAddressInTheLog`, `turn_ofEveryOrientation`, `sample_neverUnderTheKeptSide` | Giữ |
| Số ảnh của video | Không đổi: "để số ảnh và cạnh dài tính như hiện nay" | `AndroidReferenceReaderTest.imageCount_tenSecondsAtMost` | Giữ |
| Ghi ảnh, hủy, lỗi ghi ở kho | Không đổi | `DefaultReferenceStoreTest` (bộ đọc giả) | Giữ |

## 4. Kiểm thử

Test bộ đọc dùng `VideoFrames` giả (danh sách thời gian, lỗi hay đứng ở khung thứ n, màu theo số khung) cùng bộ đọc cũ của Robolectric trả ảnh xanh dương, nên màu của từng ảnh cho biết nó đến từ cách nào. Video giả dài 500 ms, dự án 12 fps: 6 ảnh.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-12, tiêu chí 3: đúng khung, một lượt | Unit test | `ReferenceVideoReaderTest.inOrder_nearestFrames_inOnePass`: video 30 fps thì 6 ảnh là khung 0, 2, 5, 8, 10, 12; `onImage` nhận số 0 tới 5, mỗi số một lần, tổng 6; `image()` gọi 6 lần; `close()` một lần |
| Như trên: chọn khung | Unit test | `ReferenceVideoReaderTest.nearestTimes_beforeOrAfter_tieIsTheEarlier`: khung trước, khung sau, cách đều; video chỉ có một khung; khung đầu không ở mốc 0 |
| Như trên: video thưa khung hơn dự án | Unit test | `ReferenceVideoReaderTest.fewerFramesThanBeats_imageRepeats_encodedOnce`: video 6 fps thì một khung đưa cho nhiều nhịp, `image()` chỉ gọi một lần cho mỗi khung |
| Như trên: khung chờ không tới | Unit test | `ReferenceVideoReaderTest.wantedFrameNeverComes_nextOneTakesItsPlace`: `times` có khung mà `read` không trả |
| Như trên: lỗi giữa chừng | Unit test có tham số | `ReferenceVideoReaderTest.failsPartWay_slowWayGoesOn`: `read` ném `IllegalStateException`, `image` ném `IOException`, `image` ném `OutOfMemoryError`: số ảnh vẫn 0 tới 5 không lặp, ảnh trước chỗ lỗi từ bộ giải mã, phần sau từ cách cũ; đã đóng; log một cảnh báo |
| Như trên: không mở được, hết sớm, đứng | Unit test | `ReferenceVideoReaderTest.openFails_allFromTheSlowWay` (ba loại lỗi: `IOException`, `IllegalStateException`, `OutOfMemoryError`), `timesFail_allFromTheSlowWay`, `endsEarly_slowWayGoesOn`, `stuck_slowWayGoesOn` (đồng hồ giả qua 5 giây) |
| Như trên: cách cũ cũng lỗi sau đó | Unit test | `ReferenceVideoReaderTest.bothFail_lastImageStays`: bộ giải mã dừng sau ảnh 2, cách cũ không có khung: các ảnh sau lặp ảnh 2 |
| Như trên: đúng chiều, đúng cỡ | Unit test | `ReferenceVideoReaderTest.turned_standsUpright`: khung 64 × 36 có góc trên trái đen, `degrees` 90: ảnh 36 × 64, góc đen ở trên phải; 180 và 270 cũng kiểm góc |
| Như trên: đúng màu | Unit test | `YuvImageTest.colors_ofBothStandards`: đỏ, xanh lá, xanh dương theo BT.601, BT.709, dải hẹp và dải đủ, lệch tối đa 4 mỗi kênh. `noStandardGiven_bySize`: thiếu khóa và giá trị 0: 720 dòng là BT.709, 480 dòng là BT.601 |
| Như trên: cách xếp dữ liệu | Unit test | `YuvImageTest.stridesAndCrop`: `pixelStride` 1 và 2, `rowStride` lớn hơn bề rộng, phần hiện bắt đầu ở (2, 2), viền ngoài đen: bốn góc ảnh đúng màu. `lastRow_shorterThanTheOthers`: không cắt, hàng cuối ngắn hơn `rowStride` vẫn đọc đủ. `large_broughtDown`: 3840 × 2160 thành 1280 × 720, ô bàn cờ 1 px thành xám (các điểm ảnh lệch nhau tối đa 30); 1920 × 1080 giữ nguyên |
| Như trên: HDR, điểm ảnh không vuông | Unit test | `ReferenceVideoReaderTest.onlyPlainVideos`: `isPlain` sai với HLG, ST2084, BT.2020, `sar` 4:3; và chuẩn 7; đúng với video không khai gì, chuẩn 0 và BT.709 |
| Như trên: cỡ ảnh, thời gian bị làm tròn | Unit test | `ReferenceVideoReaderTest.large_longSide1280`: khung 1920 × 1080 ra 1280 × 720. `roundedTimes_sameFrames`: thời gian của bộ giải mã sớm 1 µs vẫn ra đúng các khung |
| KB-12, trường hợp đặc biệt: ghi lỗi không bị coi là lỗi giải mã | Unit test | `ReferenceVideoReaderTest.writeFails_isRethrown`: `onImage` ném `IOException` ở ảnh 2: lỗi ra ngoài, không có ảnh 3, đã đóng |
| KB-12, tiêu chí 3: khung sai chỗ | Unit test | `ReferenceVideoReaderTest.firstFrameFarTooLate_slowWay`: `times` từ 0 nhưng `read` trả khung đầu ở giây 11: không ảnh nào từ bộ giải mã, đủ 6 ảnh từ cách cũ |
| Ghi chậm không bị coi là đứng | Unit test | `ReferenceVideoReaderTest.slowWriting_isNotStuck`: `onImage` làm đồng hồ giả qua 6 giây, rồi một lần `NotYet`: đủ 6 ảnh từ bộ giải mã |
| Hủy nhập | Unit test | `ReferenceVideoReaderTest.cancelled_closes_slowWayDoesNotStart`: hủy trong ảnh 2: đúng hai ảnh, đã đóng. `cancelled_whileNothingComes`: bộ giải mã chỉ trả `NotYet`, hủy thì dừng. Cả hai: không có log "Reference decoder", vì hủy không phải lỗi giải mã |
| Test qua ngay trên khung rỗng | Đối chứng | Khung rỗng của bước 3 (`readInOrder` trả 0) làm mọi ảnh đến từ cách cũ, nên `openFails_allFromTheSlowWay`, `timesFail_allFromTheSlowWay`, `firstFrameFarTooLate_slowWay` đọc một video giả tốt trước và khẳng định ảnh của nó từ bộ giải mã |
| Cách cũ không đổi | Unit test có sẵn | Mọi test của `AndroidReferenceReaderTest` qua, không sửa: trên Robolectric bộ giải mã thật không mở được nên chúng đi cách cũ |
| KB-12, tiêu chí 3: bộ giải mã thật | Test trên emulator, job `ui-test` của `main-guard` | `ReferenceVideoTest.video_readInOrder_timesAndColors`: video 720p sáu màu do `createMp4Exporter` tạo, góc trên trái đen; sáu ảnh đúng màu, đúng góc, và log "Reference decoder: 6 of 6 images" chứng minh không ảnh nào từ cách cũ. `turnedVideo_standsUpright`: cùng dữ liệu, tệp khai xoay 90 độ |
| Ticket: 30 giây | Kiểm tra thủ công (máy thật: khác, tốc độ bộ giải mã của máy) | Redmi Note 12, bản staging, dự án 12 fps: nhập video dọc 1080p 30 fps dài hơn 10 giây (như TS-20261225-01), đo từ log "Reference: import" tới "Reference: added": dưới 30 giây, log "Reference decoder: 120 of 120 images". Làm lại với video có khung gốc cách nhau 250 khung, ghi số |
| Ticket: khớp giây, đúng chiều, đúng màu | Kiểm tra thủ công (máy thật: khác, video quay bằng máy) | Cùng lần nhập: khung 1, 13, 25 khớp giây 0, 1, 2 của video, đứng thẳng, màu như khi xem trong thư viện. Quay thêm một video HDR nếu máy có: vẫn nhập được, màu như bản trước. Bấm "Cancel import" giữa chừng rồi nhập lại |

**Ngoại lệ viết test trước:** `AndroidVideoFrames` (bộ giải mã thật, Robolectric không có) và `ReferenceVideoTest`: test emulator không chạy được trong phiên, chỉ biên dịch được; nó chạy lần đầu ở `main-guard` sau merge.

### 4.1. Chạy thử

- **Code thử:** nhánh `trial/T-069-nhap-video-nhanh`, commit `bfa3ef5`, trên `ae706bf`, đủ theo mục 3.1, gồm `ReferenceVideoReaderTest`, `YuvImageTest`, `ReferenceVideoTest`. Khung rỗng ở nhánh `trial/T-069-khung-rong`, commit `29b8668`. So với `f429470` (bản đo trên Redmi), `bfa3ef5` sửa phép kiểm sau `seekTo`: bản cũ bọc thừa một lớp ngoặc nên phép kiểm không chạy.
- **Cổng chất lượng** trên đúng commit đó, máy dev macOS, hai phần của `scripts/check.sh` chạy riêng: `scripts/tests/run.sh` qua; phần Gradle qua, "Test JVM: 5202 test, 0 lỗi. Ảnh screenshot: 287". Mọi test của `AndroidReferenceReaderTest` qua, không sửa.
- **Trên khung rỗng** (`29b8668`): cả 24 test mới đỏ đúng lý do (19 của `ReferenceVideoReaderTest`, 5 của `YuvImageTest`), 13 test của `AndroidReferenceReaderTest` xanh, `ReferenceVideoTest` biên dịch được.
- **Robolectric:** `AndroidVideoFrames.open` ném `IOException` "no video track", nên test JVM không chạm bộ giải mã thật.
- **Bộ giải mã thật:** `ReferenceVideoTest` đạt 2/2 trên máy ảo Android 12 (API 31) và Android 17 (API 37), với `bfa3ef5`.
- **Đo trên Redmi**, với `f429470` (video tự tạo: 1080p dọc khai xoay, 30 fps, 17 Mbit/s, dài 12 giây; dự án 12 fps, 120 ảnh; mỗi ô hai lần liên tiếp; cách cũ đo một lần trên bản debug):

| Video | Cách mới, bản không debug | Cách mới, bản debug | Cách cũ |
| --- | --- | --- | --- |
| Khung gốc mỗi 30 khung | **15,3 và 14,3 giây**, 120/120 ảnh | 33,5 và 28,7 giây, 120/120 ảnh; đo lại 32,1 và 28,6 giây | 65,9 giây |
| Khung gốc mỗi 250 khung | **15,0 và 14,3 giây**, 120/120 ảnh | 29,9 và 28,1 giây, 120/120 ảnh | 5,3 giây cho 12 ảnh đầu |

- Ảnh hai cách cùng cỡ 720 × 1280, cùng chiều, lệch trung bình 0,2 đến 0,3 mỗi kênh màu. 20 trên 120 ảnh lệch 3,9 đến 7,3: các nhịp nằm giữa hai khung (câu hỏi 5).
- **Đo lại trên Redmi với `bfa3ef5`** (2027-01-02, bản không debug, cùng hai video, mỗi video hai lần): khung gốc cách 30 khung 15,5 và 14,5 giây; cách 250 khung 14,6 và 14,3 giây; lần nào cũng "120 of 120 images", không lần nào rơi về cách cũ. Phép kiểm sau `seekTo` đã chạy thật và không làm chậm.
- **Video HD không khai chuẩn màu:** trên Redmi ảnh đầu của hai cách cùng màu (BT.709). Trên máy ảo Android 12 cách cũ dùng BT.601, nên lệch khoảng 9 mỗi kênh. Theo máy thật.
- **Mốc 30 giây:** đạt với hai video thử, khi đo riêng bộ đọc (chưa gồm ghi ảnh vào dự án). Bản staging không phải debug nên lấy số của bản không debug; đo bản debug sẽ ra chậm gấp đôi.
- **Chưa thử:** nhập qua giao diện trên bản staging, video quay bằng máy, HDR, máy ảo API 34 của CI.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không sửa module core, quyền hay thư viện.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 1 | Bốn file code trong phần đọc ảnh của một module, thêm một hàm công khai cho test và một test của `:app` |
| B. Độ rõ của yêu cầu | 1 | Ticket rõ; cách xử lý HDR và lỗi giữa chừng do AI chọn |
| C. Khả năng kiểm chứng tự động | 2 | Logic có test JVM, giải mã thật có test emulator; tốc độ và màu của video quay thật phải đo trên máy |
| D. Ảnh hưởng chéo | 1 | Hàm `createReferenceReader` và test của `:app`; không task nào đang chờ sửa các file này |
| E. Độ mới của kỹ thuật | 2 | `MediaCodec` đã có cho âm thanh và ghi video, nhưng giải mã video ra ảnh YUV là mới trong dự án |
| **Tổng** | 7 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có.
- Task khác có thể xung đột: không thấy ticket nào đang chờ sửa `AndroidReferenceReader.kt`.
- `ReferenceVideoTest` dùng `createMp4Exporter` của `:feature:export`; task đổi chữ ký hàm đó phải sửa cả test này.
- Đề xuất thứ tự chạy: độc lập, xếp đâu cũng được.

## 7. Điều kiện dừng riêng

- Phải sửa một câu khẳng định của `AndroidReferenceReaderTest` hay `DefaultReferenceStoreTest` để test qua: dừng.
- Sau merge, `ReferenceVideoTest` đỏ vì câu "Reference decoder: 6 of 6 images" (bộ giải mã của emulator không trả ảnh, app đã quay về cách cũ): phiên vẫn hoàn tác theo quy trình và không nới câu đó. Báo cáo ghi rõ app không sai và dòng cảnh báo "Reference decoder", để người quyết giữ hay đổi test.
- Sau merge, `ReferenceVideoTest` đỏ vì màu, chiều hay thứ tự ảnh thì là lỗi thật của task: làm theo `auto-run.md`, mục Khi nhánh chính đỏ vì task của phiên. Không nới phép so màu.

## 8. Câu hỏi cho người duyệt

1. **Chạy bộ giải mã thật lần đầu ở đâu?** Test trên emulator chỉ chạy sau merge, nên đỏ thì task bị hoàn tác, kể cả khi chỉ vì emulator.
   - Trả lời: chạy thử trên máy ảo và Redmi trước khi duyệt. Anh Nhật đồng ý trong phiên ngày 2027-01-01 ("Đồng ý cả ba việc, triển khai theo đề xuất"). Đã làm, kết quả ở mục 4.1. Đây chưa phải lời duyệt plan. Rủi ro còn lại: máy ảo API 34 của CI chưa thử.
2. **Video HDR thì đi cách nào?**
   - Đề xuất của AI: giữ cách cũ. Hệ thống tự đổi màu HDR, còn tự viết phần đó dễ sai màu; video HDR vẫn chậm như hiện nay. Nhiều máy mới quay HDR sẵn, nên nếu muốn nhanh cho cả loại này thì mở ticket riêng sau khi đo.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01).
3. **Đo trên máy thật vẫn quá 30 giây thì sao?** Lần thử ra 14 đến 15 giây (mục 4.1), nên câu này chỉ còn cho video nặng hơn.
   - Đề xuất của AI: vẫn giữ thay đổi nếu nhanh hơn bản trước, và mở ticket đổi màu bằng GPU hoặc nén ảnh song song. Ticket không chặn phát hành.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01).
4. **Ai cung cấp video có khung gốc thưa để đo?**
   - Tệp cũ đã mất; AI đã tạo lại và đo (mục 4.1). Không cần trả lời.

5. **Ở nhịp nằm đúng giữa hai khung, lấy khung trước có được không?** So với hiện nay, 20 trên 120 ảnh của video 30 fps lệch một khung (33 ms).
   - Đề xuất của AI: được. Cả hai khung đều cách mốc như nhau, nên không ảnh nào kém đúng hơn.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01).

**Rà soát độc lập (2027-01-01, agent mới, chỉ đọc, cả code thử):** 0 chặn, 6 nên sửa, 9 ghi chú. Đã sửa trong plan cả sáu: tệp không tua về đầu được; kiểm HDR ở đầu ra; đồng hồ 5 giây; hết bộ nhớ lúc mở; test emulator đỏ vì emulator; chữ ký các điểm nối. Ghi chú đã xử lý: khung cách đều, thời gian âm, hủy khi đọc thời gian, khung rỗng. Ghi chú còn lại: khung cách nhau hơn 1 giây có thể chọn khác cách cũ; `createDecoderByType` lấy bộ giải mã đầu tiên, không nhận được video thì quay về cách cũ (an toàn nhưng chậm). Phần sửa chưa được rà soát lại.

**Rà soát độc lập code thử (2027-01-01, agent mới, chỉ đọc):** 0 chặn, 3 nên sửa, 8 ghi chú. Đã sửa trong code thử và plan cả ba (chuẩn màu 0 và chuẩn lạ; test hàng cuối ngắn; test hủy) và sáu ghi chú. Hai ghi chú còn lại: video khai tỉ lệ hiển thị bằng `display-width` thay cho `sar` có thể méo, chưa gặp; test emulator không thử vùng cắt 1088 thành 1080, nhưng lần đo 1080p trên Redmi có đi qua. Phần sửa chưa được rà soát lại.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật
- **Ghi chú:** Duyệt ngày 2027-01-01, trong phiên, AI ghi theo lời anh Nhật: "Đồng ý duyệt toàn bộ", trả lời câu hỏi: "Anh có đồng ý cả 7 đề xuất và duyệt ba plan T-075 (#206), T-073 (#203), T-069 (#204) không?"

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối, trên nhánh báo cáo của phiên (auto-run.md, bước 10). -->

### RUN-20270101-02, phiên bản plan 1

- **Kết quả:** đã merge (PR #210, commit merge `26cd82c`, 2027-01-02 03:07 UTC).
- **Nhánh, PR:** `claude/T-069-nhap-video-nhanh`, PR #210. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** lấy test và khung rỗng từ `29b8668` (`76b9561`), code từ `bfa3ef5` (`eb420c2`). Hai nhánh thử đúng SHA của danh sách chạy; bảy file trùng nguyên với `bfa3ef5`. Lượt đỏ và cổng chất lượng chạy trong lúc chờ CI của task trước, trên cây file trùng với nhánh đã đẩy.
- **Test viết trước:** test JVM mọi module trên khung rỗng: 5229 test, 24 đỏ (19 của `ReferenceVideoReaderTest`, 5 của `YuvImageTest`), đúng lý do. `:app:compileStagingDebugAndroidTestKotlin` qua trên cả hai commit.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 3 ghi chú (báo cáo phiên, mục Cần người kiểm tra).
- **Kết quả CI:** hai phần của `scripts/check.sh` chạy cùng lúc trong hai worktree, đều qua; 5229 test, 0 lỗi, 290 ảnh, không ảnh nào đổi. `pr-check` 53237744584 xanh, một vòng. `main-guard` 53239963636 xanh; job `ui-test` chạy 12 test trên máy ảo API 34, 0 lỗi, gồm hai test của `ReferenceVideoTest`.
- **Lệch so với plan:** Không có.
- **Cần người xem:** hai dòng kiểm tra thủ công trên Redmi ở cuối bảng mục 4.
