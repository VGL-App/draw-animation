---
ticket: T-043
title: Làm ra file MP4 có âm thanh
status: done                  # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 15.2M        # trung vị cỡ M của scripts/token-usage.py estimate (33 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer: Nhật         # bắt buộc khi risk_level là high
approved_at: 2026-12-26
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-043: LÀM RA FILE MP4 CÓ ÂM THANH

## 1. Tóm tắt

Thêm `Mp4Exporter` vào `:feature:export`, cạnh `GifPngExporter`: vẽ từng khung, đóng watermark, nén H.264, trộn âm thanh của dự án thành một track AAC, ghi một file MP4 vào thư mục tạm, báo tiến độ theo khung, hủy được. Chưa nối vào màn Xuất (T-045). Phần tính toán và luồng điều khiển kiểm bằng test JVM; file thật kiểm bằng một test emulator nhỏ đọc lại file vừa làm.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/export/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-4 | Khi xuất MP4 thì video có âm thanh của dự án (nếu có), đúng tốc độ khung, tỷ lệ khung, độ phân giải đã chọn | Làm đủ. Âm đặt và cắt như lúc phát thử (spec editor KB-10). Dự án không có âm thì file không có track âm |
| KB-4 | Phần trăm bằng số khung đã làm chia tổng số khung, không lùi | Lớp này gọi `onFrameDone(đã làm, tổng)` sau mỗi khung; chữ và phần trăm là T-045 |
| KB-4 | Bấm "Cancel" thì dừng, không để lại file dở | Hủy coroutine thì mọi file tạm của lần gọi bị xóa; màn và thư viện là T-045, T-046 |
| KB-4 | Watermark bật thì mọi khung có, tắt thì không khung nào có | Dùng `WatermarkPainter` của T-044, viên thuốc đen mờ như GIF thường |
| KB-4 | Xuất, dù thành công, lỗi hay hủy, thì dự án không thay đổi | Lớp chỉ nhận cách đọc, không có cách ghi dự án |

Thiết kế tham chiếu: Không có thiết kế riêng (không có giao diện mới). Watermark theo `features/export/design/README.md`, đã làm ở T-044.

ADR liên quan: ADR-0001 (feature chỉ phụ thuộc core), ADR-0019 (log), ADR-0043 (test emulator chạy sau merge).

## 3. Giải pháp

### 3.1. Cách làm

**Cách lấy code từ nhánh thử.** Code và test đủ của plan nằm ở nhánh `trial/T-043-mp4-co-am-thanh` trên GitHub, tách từ `a89e0a3`. Ba mốc cần dùng: gốc `a89e0a3`, test và khung rỗng `205b9ff`, code đủ `14878a4`. Mô tả bên dưới là nghĩa của code đó; lệch nhau thì dừng và báo.

1. `git fetch origin +refs/heads/trial/T-043-mp4-co-am-thanh:refs/remotes/origin/trial/T-043-mp4-co-am-thanh`, rồi `git rev-parse origin/trial/T-043-mp4-co-am-thanh` phải là `14878a4eef16aaacf26a01cd49822da3469b0c71`. Khác thì dừng và báo, không chép. Không đọc `FETCH_HEAD`.
2. **Commit test:** với mỗi tệp của `git diff --name-only a89e0a3 205b9ff -- feature app`, áp `git diff a89e0a3 205b9ff -- <tệp> | git apply --3way`. Chạy `./gradlew :feature:export:testDebugUnitTest --tests '*encode*'`, thấy 55 trong 96 test đỏ, rồi commit. Bốn test mới của `CodecPortsTest` xanh ngay từ khung rỗng, vì lớp nối chỉ chuyển lời gọi.
3. **Commit code:** với mỗi tệp của `git diff --name-only 205b9ff 14878a4 -- feature app`, áp `git diff 205b9ff 14878a4 -- <tệp> | git apply --3way`. Xung đột thì giữ phần đã có trên nhánh chính và phần của nhánh thử, không giữ thân rỗng của khung.

**Giao diện** (`Mp4Exporter.kt`), cùng chữ ký và cùng lời hứa với `GifPngExporter`:

```kotlin
interface Mp4Exporter {
    suspend fun export(project: Project, options: ExportOptions, workDir: File, onFrameDone: (Int, Int) -> Unit): ExportedFiles
}
```

`require(options.format == ExportFormat.MP4)`. File tên `animation.mp4`. Hủy hay lỗi thì đóng mọi thứ, xóa mọi file của lần gọi, ném lại. Việc xóa và dòng log nằm ngoài `withContext`, trong `NonCancellable`: hủy đúng lúc file vừa xong chỉ lộ ra khi `withContext` trả về. Lớp nối với Android (dưới) đổi `IllegalStateException` (gồm `MediaCodec.CodecException`) và `IllegalArgumentException` (`configure` với định dạng máy không nhận, `writeSampleData`) thành `IOException`, để T-045 bắt một loại; `CancellationException` ném nguyên (nó cũng là `IllegalStateException`, nên bắt trước). Các `require` của exporter không bị đổi loại.

**Ba phần tách nhau**, để phần nhiều logic nhất không cần `MediaCodec`:

1. `DefaultMp4Exporter`: vòng lặp chính, nhận `FrameRenderer`, `WatermarkPainter`, `SoundFiles`, `Mp4Writer.Factory`, `PcmDecoder`, dispatcher, logger.
2. `Mp4Writer` (interface) và `MediaCodecMp4Writer`: hai bộ nén và `MediaMuxer`.
3. `PcmDecoder` (interface) và `MediaCodecPcmDecoder`: giải mã một file âm thành PCM trong một lời gọi, tự mở và đóng bộ giải mã; `SoundMixer`: trộn, không biết Android.

**Khung hình.**

- Kích thước `RenderSize.forExport`. Một `Bitmap` ARGB_8888 và một mảng `IntArray` dùng lại cho mọi khung, vẽ như `DefaultGifPngExporter.drawFrame` (nền có, `opaquePill = false`).
- Tốc độ khung cố định: khung giữ `hold` nhịp thì đưa vào bộ nén `hold` lần, mỗi nhịp một ảnh, mốc `u × 1 000 000 / fps` micro giây (`ExportTimeline.unitStartMicros(u)`, hàm mới). Không dùng một mẫu dài cho khung giữ lâu, vì trình phát và app chỉnh video hay hiểu sai video có nhịp không đều. Dự án chỉ có một nhịp thì đưa cùng ảnh hai lần, ở mốc 0 và ở nửa thời lượng: bộ ghi của Android cũ lấy độ dài mẫu cuối theo mẫu trước nó, nên một mẫu duy nhất có thể dài 0.
- Đổi ARGB sang YUV 4:2:0 theo BT.709, dải giới hạn (`Yuv420.kt`, hàm thuần) ra một mảng I420 liền dùng lại, một lần cho mỗi khung; rồi mỗi nhịp chép mảng đó vào ba mặt phẳng của bộ nén, theo `rowStride`, `pixelStride` bất kỳ, không ghi quá dòng cuối (dòng cuối của mặt phẳng thật có thể ngắn hơn `rowStride`). Ghi vào ảnh của `MediaCodec.getInputImage`, là dạng `COLOR_FormatYUV420Flexible` mà mọi bộ nén H.264 của Android phải nhận. Chọn cách này thay cho Surface với OpenGL: mốc thời gian đặt được trực tiếp, không cần viết phần OpenGL, và phần đổi màu kiểm được trên JVM. Đổi lại, đổi màu bằng CPU (số đo ở mục 4.1).
- Bộ nén: `video/avc`, 5 Mbps ở 720p, 8 Mbps ở 1080p, bit thay đổi (VBR, chỉ đặt khi bộ nén báo hỗ trợ), khung chính mỗi giây, ghi rõ chuẩn màu BT.709, dải giới hạn. Hỏi `MediaCodecList.findEncoderForFormat` trước khi vẽ khung nào; hỏi thêm khổ xoay ngang, vì có bộ nén chỉ khai báo 1920 × 1080 dù nén được khổ dọc. Không có cả hai, hay bộ nén chỉ khai báo khổ xoay mà không khởi động được với khổ thật, thì ném `VideoSizeNotSupportedException` (con của `IOException`), không tự hạ độ phân giải (câu hỏi 6).

**Âm thanh.**

- Đặt âm như phát thử (`PlaybackSounds` của màn vẽ, `:feature:export` không gọi được vì ADR-0001): bắt đầu ở đầu khung `startFrameId`, `null` là đầu dự án; khung không còn thì bỏ âm đó; kêu tới hết `durationMillis` hay hết dự án, cái nào tới trước. Mốc tính bằng `ExportTimeline.frameStartMicros`, lệch dưới 1 ms so với phát thử, vốn cắt cụt theo mili giây. Hàm thuần `soundSchedule(project, timeline): List<ScheduledSound>` trong `SoundMixer.kt`.
- **Giải mã trước, lần lượt từng âm**, trước khi vẽ khung nào: mỗi âm thành một file tạm `sound-<số>.pcm` trong `workDir` (PCM 16 bit, 44 100 Hz, hai kênh), chỉ phần được nghe. Nhờ vậy âm hỏng lộ ra trước khi phải chốt số track (`MediaMuxer` cần đủ track trước `start()`), và không bao giờ có hơn một bộ giải mã mở, dù dự án có nhiều âm chồng nhau. Đổi lại, cần thêm khoảng 176 KB trống cho mỗi giây âm được nghe, và phần trăm đứng ở 0% trong lúc này.
- File âm không có, không đọc được, hết bộ nhớ khi đọc (`OutOfMemoryError`), không có track âm, hay giải mã lỗi (kể cả giữa chừng): bỏ cả âm đó, ghi một dòng log, video vẫn làm ra, như phát thử (câu hỏi 1). Lỗi ghi file PCM (hết chỗ) thì không phải âm hỏng: cả lần xuất lỗi.
- Đọc file âm qua `SoundFiles` (interface công khai, `suspend fun read(projectId, clip): ByteArray?`, cài đặt bằng `ProjectStore.readFile`), chép ra `sound-<số>.src` trong `workDir`, rồi giải mã từ file, nên bộ nhớ giữ tối đa một file âm (tới 32 MB). File `.src` xóa ngay khi giải mã xong; mọi file tạm luôn xóa ở `finally`.
- `PcmDecoder` đổi về dạng trên: một kênh thì nhân đôi, hơn hai kênh thì lấy hai kênh đầu, tần số khác thì nội suy tuyến tính, PCM `float` thì đổi sang 16 bit, kiểu PCM khác thì coi là âm hỏng. Chờ liền 10 giây mà bộ giải mã không ra PCM cũng coi là âm hỏng, để một âm không làm cả lần xuất đứng ở 0%. Tần số, số kênh, kiểu mẫu lấy từ định dạng đầu ra của bộ giải mã, không từ file.
- `SoundMixer` đọc các file PCM và cho ra từng khối 1024 mẫu: cộng các âm bằng `Int` rồi kẹp vào khoảng của `Short`.
- **Bù độ trễ của bộ nén AAC.** Đo thật (mục 4.1): bộ nén AAC của Android trả tiếng trễ 2048 mẫu (46,4 ms), `MediaMuxer` không ghi độ trễ đó vào file, nên tiếng trễ so với hình. `MediaCodecMp4Writer` dời mốc mọi khung lại 2048 mẫu và bỏ khung nào có mốc âm quá một phần tư độ trễ, là hai khung đầu (bỏ theo mốc, không đếm khung); lúc kết thúc đưa thêm ba khối im lặng để bộ nén trả hết phần cuối, và bỏ khung bắt đầu từ cuối dự án trở đi (so với dung sai 1 µs, vì mốc bị làm tròn xuống). Đệm kết thúc của track âm mang mốc sau phần im lặng, vì bộ nén của Android 8 có thể trả một khung mang đúng mốc đó, và mốc lùi làm `stop()` lỗi. Số 2048 là của bộ nén Google, nên chọn `c2.android.aac.encoder`, rồi `OMX.google.aac.encoder`; máy không có cả hai mới dùng bộ nén mặc định. Đổi lại, tiếng bắt đầu đúng ở mốc 0 của dự án có khoảng 11 ms đầu nhỏ dần lên, vì bộ giải mã thiếu khung đứng trước.
- Nén AAC-LC 128 kbps, `KEY_MAX_INPUT_SIZE` 4096 byte (một khối). Không còn âm nào sau bước giải mã, kể cả khi âm duy nhất bị hỏng, thì không tạo track âm. Âm dài bằng video, dư dưới một khung AAC (23 ms); phần trống là im lặng.

**Lớp nối với Android** (`CodecPorts.kt`): ba interface mỏng, mỗi interface một cài đặt chỉ chuyển lời gọi, để vòng nén và giải mã kiểm được bằng bản giả. Cần chúng vì bản giả của Robolectric không đủ (mục 4.1): `getInputImage` trả `null`, `MediaMuxer` không giữ track hay mốc, bộ nén luôn trả lời ngay.

- `Encoder`: `offerImage(ptsMicros, fill: (YuvPlanes) -> Unit): Boolean`, `offerPcm(ptsMicros, samples, count): Boolean`, `offerEnd(ptsMicros): Boolean` (`false` là chưa có chỗ trống), `poll(waitMicros): EncoderOutput?` (định dạng, hay mẫu kèm nguyên cờ của nó), `close()`. Trong cài đặt:
  - đệm của mẫu chỉ dùng được tới lần `poll()` kế, là lúc `releaseOutputBuffer` được gọi;
  - cỡ đệm lấy bằng `getInputBuffer(i)` trước khi gọi `getInputImage(i)`, vì lời gọi sau làm đối tượng trước mất hiệu lực; không chạm `Image` sau `queueInputBuffer`. `getInputImage` trả `null` thì ném `IOException`.
- `Muxer`: `addTrack`, `start`, `write(track, sample)`, `stop`, `close`. `MediaMuxer.release()` tự gọi `stop()` khi đã bắt đầu, và lỗi của `stop()` làm nó thoát trước khi nhả phần native: `close()` bắt `IllegalStateException` rồi gọi `release()` lần nữa. Cách này nhả được từ Android 11; trước đó phần native chỉ được nhả khi đối tượng bị dọn.
- `SoundReader`: đọc mẫu nén và giải mã, trả từng khối PCM kèm tần số, số kênh, kiểu mẫu. Đệm đọc theo `KEY_MAX_INPUT_SIZE` của track, không có thì 1 MB.

**Ghi file** (`MediaCodecMp4Writer`):

- `MediaMuxer` chỉ bắt đầu khi đã có định dạng của mọi track; mẫu tới trước đó được chép ra và giữ trong một hàng đợi.
- Mẫu `BUFFER_FLAG_CODEC_CONFIG` bị bỏ, không vào bộ ghi. Cờ kết thúc có thể đi cùng một mẫu còn dữ liệu: ghi mẫu đó rồi mới coi là xong.
- Vòng chính đưa một nhịp hình, rồi âm tới mốc của nhịp kế, để hai track xen kẽ và hàng đợi luôn ngắn.
- Bộ nén chưa nhận (`offer…` trả `false`) thì rút đầu ra của **cả hai** bộ nén rồi mới thử lại (rút cả trước lần đưa đầu), để track này không chờ track kia mãi. Mỗi lần chờ tối đa 10 ms, giữa hai lần chờ kiểm coroutine còn chạy (`ensureActive`).
- Chờ liền 10 giây mà cả hai bộ nén không nhận và không trả gì thì ném `IOException`. Đồng hồ đặt lại mỗi khi có tiến triển, không tính thời gian vẽ khung.
- Xong: gửi hết dòng cho cả hai bộ nén, rút hết mẫu, ghi một mẫu rỗng mang `BUFFER_FLAG_END_OF_STREAM` cho track hình với mốc bằng thời lượng dự án, `muxer.stop()`. Android cũ có thể bỏ qua mẫu rỗng này; khi đó nhịp cuối dài bằng nhịp trước, vẫn đúng vì các nhịp đều nhau.
- Hủy hay lỗi: đóng từng bộ nén và bộ ghi riêng, lỗi khi đóng chỉ ghi log và không thay lỗi gốc, đóng hết rồi mới xóa file.
- `onFrameDone` gọi sau khi mọi nhịp của khung đã vào bộ nén, trên luồng nén, như `GifPngExporter`.

**Log** (thẻ `Export`): "Export finished: format=MP4, frames=…, size=…, sounds=…, bytes=…", "Export cancelled", "Export failed: <loại lỗi>" (loại của nguyên nhân gốc, trừ `VideoSizeNotSupportedException` ghi tên chính nó), "Sound left out: <loại lỗi>". Không ghi tên, mã dự án, tên âm, đường dẫn.

**Cho test emulator:** `:app` không thấy lớp `internal` của feature, nên `Mp4Exporter` có một hàm dựng công khai `createMp4Exporter(renderer, watermark, sounds, logger)`; `ExportEncodingModule` cũng gọi hàm này.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/Mp4Exporter.kt` | `Mp4Exporter`, `DefaultMp4Exporter`, `SoundFiles`, `createMp4Exporter` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/Mp4Writer.kt` | `Mp4Writer`, `MediaCodecMp4Writer` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/CodecPorts.kt` | `Encoder`, `Muxer`, `SoundReader` và cài đặt trên `MediaCodec`, `MediaMuxer`, `MediaExtractor` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/PcmDecoder.kt` | `PcmDecoder`, `MediaCodecPcmDecoder`: một âm thành một file PCM |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/SoundMixer.kt` | `soundSchedule`, `SoundMixer` đọc file PCM |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/Yuv420.kt` | Đổi ARGB sang YUV 4:2:0 |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/ExportTimeline.kt` | Thêm `unitCount`, `unitStartMicros` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/di/ExportEncodingModule.kt` | Cung cấp `Mp4Exporter` |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/encode/Mp4ExporterTest.kt` | Test vòng chính với bản giả |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/encode/MediaCodecMp4WriterTest.kt` | Test vòng nén và ghi |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/encode/MediaCodecPcmDecoderTest.kt` | Test vòng giải mã |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/encode/CodecPortsTest.kt` | Test lớp nối trên Robolectric |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/encode/SoundMixerTest.kt` | Test đặt âm, trộn âm |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/encode/Yuv420Test.kt` | Test đổi màu |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/encode/ExportTimelineTest.kt` | Test hai hàm mới |
| Sửa | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/encode/ExportTestSupport.kt` | Bản giả `FakeMp4Writer`, `FakePcmDecoder`, `FakeSoundFiles` |
| Tạo | `app/src/androidTest/kotlin/com/vgl/draw/animation/Mp4ExportTest.kt` | Làm một file MP4 thật trên emulator rồi đọc lại |

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có. Lớp chưa có nơi gọi tới T-045.
- Quảng cáo: Không chạm.
- Sự kiện phân tích: Không chạm (`export_start`, `export_success`, `export_fail` là T-045, T-046).
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm. `MediaCodec`, `MediaMuxer`, `MediaExtractor` đọc và ghi trong thư mục riêng của app, không cần quyền nào từ Android 8 tới 16.
- **Thư viện và SDK:** Không thêm. Mọi lớp nằm trong `android.media` của hệ điều hành.

### 3.4. Phương án dự phòng

Không có phương án để phiên tự chuyển: phiên cloud không có emulator, nên không gặp được dấu hiệu nào của các điểm chưa chắc ở mục 4.1. Thay vào đó, code đủ đã chạy thử trên emulator trước khi duyệt (câu hỏi 5, kết quả ở mục 4.1): đưa hình vào bộ nén bằng `getInputImage` dùng được ở đó. Điện thoại thật chưa thử. Đổi sang Surface với OpenGL là một plan khác (câu hỏi 3).

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| `ExportTimeline` cho mốc của khung và nhịp GIF | Thêm hai hàm, không đổi hàm cũ | `ExportTimelineTest`, `GifPngExporterTest`, các test đọc thời lượng của `ExportScreenTest` | Giữ mọi câu khẳng định |

## 4. Kiểm thử

Bản giả: `FakeMp4Writer` nhớ từng nhịp hình (mốc, màu điểm giữa), từng khối âm (mốc, số mẫu), và lần `finish`, `close`; `FakePcmDecoder` cho ra các mẫu đặt sẵn, tùy chọn ném lỗi; `FakeSoundFiles` trả byte, `null` hay ném `IOException`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-4: đúng tốc độ khung | Unit test (Robolectric) | `Mp4ExporterTest.heldFrames_oneImagePerBeat`: `hold` 1, 3, 2 ở 12 fps: sáu nhịp, mốc 0, 83 333, 166 666, 250 000, 333 333, 416 666, màu của khung 0, 1, 1, 1, 2, 2; `renderInto` chỉ gọi ba lần; `finish` nhận 500 000 |
| KB-4: đúng tốc độ khung | Unit test | `ExportTimelineTest.unitStarts_neverDrift`: 30 fps, 300 nhịp: mốc cuối đúng `299 × 1 000 000 / 30`, không cộng dồn sai số |
| KB-4: tỷ lệ khung, độ phân giải | Unit test (Robolectric) | `Mp4ExporterTest.size_followsRatioAndQuality`: ba tỷ lệ, hai chất lượng: bộ ghi nhận đúng `RenderSize.forExport` |
| KB-4: tiến độ | Unit test (Robolectric) | `Mp4ExporterTest.progress_oncePerFrame`: `(1, n)` tới `(n, n)`, tăng dần, gọi sau nhịp cuối của khung |
| KB-4: hủy | Unit test (Robolectric) | `Mp4ExporterTest.cancel_deletesEverything`: ba ca, hủy ở khung thứ hai, hủy khi bộ ghi đang chờ, hủy khi đang giải mã âm: `workDir` trống, bộ ghi và bộ giải mã đã đóng, `CancellationException` ra ngoài; đối chứng: không hủy thì có đúng `animation.mp4`. `cancel_closeThrows_stillCancelled`: bản giả ném `IllegalStateException` lúc đóng: vẫn ra `CancellationException`, `workDir` vẫn trống. `MediaCodecPcmDecoderTest.cancel_closesReader`, `MediaCodecMp4WriterTest.close_closesEverything_neverThrows`. `cancelWhileClosing_deletesFile`: hủy khi bộ ghi đang đóng, file đã xong: không còn file |
| Lỗi thì không để lại file | Unit test (Robolectric) | `Mp4ExporterTest.failure_deletesEverything_isIOException`: khung ném `IOException`, bộ ghi ném `IOException`, ghi file PCM lỗi: `workDir` trống, ném `IOException`; `CodecPortsTest.androidErrors_areIOException`: `IllegalStateException` và `IllegalArgumentException` của Android đổi loại |
| Máy không nén được cỡ đã chọn | Unit test (Robolectric, `ShadowMediaCodecList`) | `Mp4ExporterTest.sizeNotSupported_beforeAnyFrame`: ném `VideoSizeNotSupportedException` trước khi vẽ và giải mã; `CodecPortsTest.sizeNotSupported_isItsOwnError`; đối chứng `CodecPortsTest.landscapeEncoder_takesPortraitToo`; `CodecPortsTest.encoderFails_sizeIsTheErrorOnlyWhenTurned`; `Mp4ExporterTest.logs_sizeNotSupported_byItsName` |
| Khung giữ nhiều nhịp chỉ đổi màu một lần | Unit test (Robolectric) | `Mp4ExporterTest.heldFrame_convertedOnce`: đếm lần đổi màu với `hold` 4 |
| Dự án một nhịp có độ dài | Unit test (Robolectric) | `Mp4ExporterTest.oneBeat_twoImages`: 12 fps: hai ảnh giống nhau ở mốc 0 và 41 666, `finish` nhận 83 333 |
| KB-4: watermark | Unit test (Robolectric) | `Mp4ExporterTest.watermark_everyFrameOrNone`: đọc màu tại `pillPoint` của mọi nhịp, bật và tắt |
| KB-4: dự án không đổi | Unit test (Robolectric) | `Mp4ExporterTest.project_onlyRead`: đối số của `renderInto` là đúng dự án đưa vào; hàm dựng không nhận lớp nào ghi được dự án |
| KB-4: âm đúng chỗ | Unit test | `SoundMixerTest.schedule_asPlayback`: âm từ đầu, âm ở khung thứ ba sau một khung giữ ba nhịp, âm của khung không còn, âm dài hơn dự án |
| KB-4: âm đúng chỗ | Unit test | `SoundMixerTest.mix_startsAtItsSample`: âm bắt đầu ở 250 ms: mẫu 11 024 là 0, mẫu 11 025 khác 0; hết đúng `durationMillis` |
| Trộn âm | Unit test | `SoundMixerTest.mix_addsAndClamps` |
| Mỗi lúc một bộ giải mã | Unit test (Robolectric) | `Mp4ExporterTest.decoders_oneAtATime`: ba âm chồng nhau: bộ giải mã sau chỉ mở khi bộ trước đã đóng, đều xong trước khung đầu; file `.src` của âm trước đã xóa; `SoundMixerTest.overlapping_allHeard` |
| Hình và âm xen kẽ, âm đủ cả dự án | Unit test (Robolectric) | `Mp4ExporterTest.sound_betweenImages_wholeProject` |
| Âm hỏng | Unit test (Robolectric) | `Mp4ExporterTest.brokenSound_leftOut`: file không có, đọc lỗi, hết bộ nhớ khi đọc, giải mã lỗi ngay, giải mã lỗi giữa chừng, cạnh một âm tốt: video đủ nhịp, chỉ còn âm tốt, mỗi âm hỏng một dòng log không có tên âm; `onlyBrokenSound_noAudioTrack`: âm duy nhất hỏng, bắt đầu ở giữa dự án: không có track âm; `noSound_noAudioTrack` |
| Vòng nén và ghi | Unit test (bản giả của `Encoder`, `Muxer`) | `MediaCodecMp4WriterTest.samples_inOrder_bothTracks`: bộ nén giả trả định dạng của âm muộn hơn hình ba nhịp và có lúc không nhận mẫu: mọi mẫu ra đúng track, thứ tự và mốc, bộ ghi chỉ bắt đầu sau khi có hai định dạng; `noAudio_oneTrack`; `configSamples_leftOut`, `lastSampleWithData_kept`, `queuedSamples_copied` (bản giả ghi đè đệm sau khi trả) |
| Hai track không chờ nhau mãi | Unit test (bản giả) | `MediaCodecMp4WriterTest.fullEncoder_drainsBoth`: mỗi bộ nén giả chỉ nhận tiếp khi bộ kia đã bị rút: mọi mẫu vẫn ra đủ |
| Phần cuối của âm | Unit test (bản giả) | `MediaCodecMp4WriterTest.soundEnd_timesNeverGoBack`: bộ nén giả trả một mẫu ở mốc kết thúc: mốc không lùi; `soundTrack_notLongerThanVideo` |
| Đóng bộ ghi | Unit test (bản giả của `MediaMuxer`) | `CodecPortsTest.muxerClose_stopThrows_releasedAnyway`: `release()` được gọi lần hai, không lỗi nào ra ngoài |
| Vòng nén không treo | Unit test (bản giả) | `MediaCodecMp4WriterTest.stuckEncoder_throws`: bộ nén giả không nhận, không trả, đồng hồ giả: ném `IOException` sau 10 giây; `slowFrames_notStuck`: vẽ một khung mất 11 giây thì không ném |
| Vòng giải mã | Unit test (bản giả của `SoundReader`) | `MediaCodecPcmDecoderTest.reads_allSamples`, `formatChange_ratesFollow`, `floatPcm_converted`, `mono_bothSides`, `sixChannels_firstTwo`, `otherRate_sameLength` (22 050 và 48 000 Hz: độ dài lệch không quá một mẫu, số lần đổi dấu giữ nguyên), `onlyTheHeardPart`; `brokenSound_ownError`, `stuckDecoder_isBroken`; `targetNotWritable_isNotTheSound`: hết chỗ khi ghi PCM là lỗi của lần xuất, không phải âm hỏng |
| Lớp nối gọi đúng Android | Unit test (Robolectric, `ShadowMediaCodec`, `ShadowMediaExtractor`) | `CodecPortsTest.soundEncoder_formatSamplesEnd`: bộ nén giả chép byte: định dạng, ba mẫu đúng mốc, kết thúc; `soundReader_noAudioTrack_isIOException`; `noInputImage_isIOException` (Robolectric trả `null`, đúng ca này) |
| Màu đúng | Unit test | `Yuv420Test.bt709_knownColors`: trắng 235/128/128, đen 16/128/128, đỏ 63/102/240, xanh lá 173/42/26, xanh dương 32/240/118 (sai số 1); `strides_respected`: `rowStride` lớn hơn bề rộng, `pixelStride` 1 và 2, đệm có dòng cuối ngắn hơn `rowStride`: không tràn, byte ngoài ảnh không đổi |
| KB-4: file thật mở được, đúng số nhịp, có tiếng đúng chỗ | Test emulator (`main-guard`, job `ui-test`) | `Mp4ExportTest.mp4_readsBack`: 6 khung 720 × 720 ở 12 fps, một tiếng ngắn (WAV tự tạo) đặt ở khung thứ tư (250 ms). Track hình: `video/avc`, đúng kích thước, đúng 6 mẫu, `KEY_DURATION` lệch không quá 20 ms; khung giữa lấy bằng `MediaMetadataRetriever` gần màu gốc hơn mọi màu khung khác (không dùng ngưỡng tuyệt đối, vì emulator có thể đổi ngược bằng BT.601). Track âm: giải mã ra PCM, gần im lặng trước tiếng, có năng lượng sau đó, chỗ bắt đầu lệch không quá 20 ms; mốc mẫu âm đầu gần 0, mẫu cuối bắt đầu trước khi hết video. `m4aSound_heard`: dùng chính track âm của file vừa làm làm nguồn cho lần xuất thứ hai. Chờ có giới hạn 60 giây |
| 1080p khổ dọc | Test emulator | `Mp4ExportTest.portrait1080p_readsBack`: 1080 × 1920, bốn khung đúng màu |
| Dự án một khung một nhịp | Test emulator | `Mp4ExportTest.oneBeat_hasLength`: thời lượng lệch không quá 20 ms so với một nhịp |
| Hình khớp tiếng, xem trong thư viện ảnh và app khác | Kiểm tra thủ công (máy thật: khác, chưa có nút xuất MP4 tới khi T-045 merge) | Sau T-045, T-046: xuất dự án có tiếng gõ ở một khung, xem tiếng rơi đúng khung đó; mở file bằng thư viện ảnh và gửi qua một app nhắn tin |
| Thời gian xuất trên máy yếu | Kiểm tra thủ công (máy thật: FPS, khung hình) | Sau T-045: xuất 48 khung ở 1080p, ghi thời gian |

**Ngoại lệ viết test trước:** dòng nối ở `ExportEncodingModule` (Hilt kiểm lúc biên dịch); `Mp4ExportTest` chạy sau merge nên không thấy đỏ trước được.

### 4.1. Chạy thử

- **Đã chạy thử:** 2026-12-26, phiên cloud, bài thử tạm `Mp4TrialTest` (không commit) trên `origin/main` `6ce443e`: vòng `MediaCodec` với `MediaMuxer`, `MediaExtractor`, và phép đổi ARGB sang YUV. Chưa viết code của plan, chưa nén file thật nào.
- **Lệnh:** `./gradlew :feature:export:testDebugUnitTest --tests '*Mp4TrialTest'`; `scripts/check.sh` với bài thử tạm trong nhánh: qua ("Test JVM: 4761 test, 0 lỗi. Ảnh screenshot: 259", "Cổng chất lượng: QUA")
- **Kết quả trên Robolectric 4.17:**
  - vòng nén đồng bộ chạy được với `ShadowMediaCodec.addEncoder`: định dạng ra trước, ba mẫu đúng mốc 0, 83 333, 166 666, rồi cờ kết thúc. Bản giả gọi hàm nén cả với đệm rỗng của lần kết thúc, nên hàm đó phải nhận đệm rỗng;
  - `getInputImage` trả `null`: ghi ảnh vào bộ nén không kiểm được trên JVM, chỉ kiểm được trên emulator hay máy thật;
  - file mà `MediaMuxer` giả ghi ra chỉ là các mẫu nối nhau (3 byte cho ba mẫu 1 byte), không có track, không có mốc;
  - `MediaExtractor` giả trả cả track trong một mẫu (3000 byte), đệm nhỏ hơn thì ném `BufferOverflowException`. Trên máy thật, cỡ đệm lấy từ `KEY_MAX_INPUT_SIZE`;
  - vì vậy plan có lớp nối `CodecPorts.kt` và test emulator.
- **Đổi màu một khung 1080 × 1920 bằng CPU:** 7 tới 145 ms trên máy cloud, dao động lớn giữa các lần. Không suy ra được cho điện thoại.
- **Chạy thử cả plan (2026-12-26, máy dev, theo câu hỏi 5):** code đủ ở nhánh `trial/T-043-mp4-co-am-thanh`, `Mp4ExportTest` nén file thật rồi đọc lại:

  | Máy | Kết quả | Tiếng đặt ở 250 ms nghe được ở |
  | --- | --- | --- |
  | Emulator Android 12 (API 31), chưa bù độ trễ AAC | 3/4 | 296,5 ms; nguồn m4a (nén hai lần) 342,9 ms |
  | Emulator Android 12 (API 31) | 4/4 | 250,1 ms; nguồn m4a 261,0 ms |
  | Emulator Android 17 (API 37) | 4/4 | 250,1 ms; nguồn m4a 261,0 ms |

- **Sau rà soát code thử:** 0 chặn, 5 nên sửa, 7 ghi chú. Năm điểm nên sửa đã sửa, cùng các ghi chú về bộ nén Google, log, mốc âm và thứ tự rút. Chạy lại: emulator Android 12 qua 4/4, tiếng ở 250,1 ms và 261,0 ms; `scripts/check.sh` qua ("Test JVM: 4816 test, 0 lỗi. Ảnh screenshot: 259", "Cổng chất lượng: QUA"). Bỏ từng phần sửa của `Mp4Writer` (mốc kết thúc âm, bỏ khung dư, rút cả hai) thì test tương ứng đỏ. Các số này đo ở `2fdc7e7`; `14878a4` chỉ thêm việc ghi đúng loại lỗi vào log và một test, chạy lại 96 test của gói nén và emulator Android 12 đều qua, `scripts/check.sh` cũng qua ("Test JVM: 4817 test, 0 lỗi. Ảnh screenshot: 259", "Cổng chất lượng: QUA"). Android 17 chưa chạy lại sau các sửa này. Emulator Android 14 (API 34, bản mà `main-guard` dùng, ở đây là arm64): 4/4 ở `14878a4`, tiếng ở 250,1 ms và 261,0 ms; chạy bằng gói test riêng của `:feature:export`, cùng nội dung `Mp4ExportTest`.
- **Trên điện thoại thật (2026-12-26, Redmi Note 12, Android 15, `14878a4`):** 4/4, bằng gói test riêng của `:feature:export` (cùng nội dung `Mp4ExportTest`), đã gỡ sau khi đo. Hệ thống chọn bộ nén phần cứng `c2.qti.avc.encoder` cho cả hai khổ 1080p và 720p. Tiếng đặt ở 250 ms nghe được ở 250,1 ms (wav) và 261,0 ms (m4a). Thời gian làm file 48 khung có một âm và watermark, khung thử là 40 đường thẳng (chưa qua bộ vẽ khung thật của `:core:project`):

  | Khổ | Tổng | Khung đầu xong sau | Phần vẽ khung thử | Cỡ file |
  | --- | --- | --- | --- | --- |
  | 720p | 2,1 giây | 0,25 giây | 0,24 giây | 3,0 MB |
  | 1080p, hai lần | 3,6 và 3,7 giây | 0,25 giây | 0,38 giây | 4,5 MB |

  Tức khoảng 76 ms mỗi khung ở 1080p. Giữ đổi màu bằng CPU (câu hỏi 3) là đủ trên máy này; đo lại với dự án thật sau T-045.
- **Chưa chứng minh được:** bộ nén phần cứng của hãng khác Qualcomm; thời gian nén 1080p trên máy yếu hơn Redmi Note 12; Android 8 tới 11 (mốc kết thúc âm ở Android 8 suy từ mã nguồn AOSP); độ trễ AAC của bộ nén của hãng, khi máy không có bộ nén Google; 11 ms đầu nhỏ dần nghe có rõ không.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Đã xét điểm 2 (không thêm SDK), 3 (không quyền), 7 (không sửa module core).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Sáu tệp mới trong `:feature:export`, một test ở `:app`; không đổi giao diện công khai cũ |
| B. Độ rõ của yêu cầu | 1 | Spec đã chốt; âm hỏng, tốc độ bit và chuẩn màu do plan quyết (câu hỏi 1, 2) |
| C. Khả năng kiểm chứng tự động | 3 | Phụ thuộc thiết bị: bộ nén của từng hãng, hình khớp tiếng chỉ thấy trên máy thật; file thật chỉ kiểm tự động được trên emulator sau merge |
| D. Ảnh hưởng chéo | 1 | T-045 gọi `Mp4Exporter`; không sửa file mà task khác đang sửa |
| E. Độ mới của kỹ thuật | 2 | `MediaCodec`, `MediaMuxer` lần đầu dùng trong dự án, nhưng phổ biến |
| **Tổng** | 9 | **Mức: Cao**, cần duyệt chéo |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `ExportTimeline`, `ExportEncodingModule`; thêm một test vào job `ui-test` của `main-guard`, dài thêm khoảng vài giây.
- T-045 phải: bắt cả `OutOfMemoryError` (lúc tạo ảnh 1080p; file vẫn được xóa, lỗi ra nguyên loại); hiện được lúc giải mã âm (0%, chưa có khung nào xong); xử lý `VideoSizeNotSupportedException` (câu hỏi 6); gọi `Mp4Exporter` hay `GifPngExporter` theo định dạng; tự xếp loại lỗi thiếu bộ nhớ bằng dung lượng trống của `workDir`, vì `MediaMuxer` không báo riêng lỗi hết chỗ; dọn `workDir` khi app mở lại (KB-7).
- `main-guard` đỏ vì `Mp4ExportTest` thì phiên revert T-043 theo `docs/auto-run.md`.
- Đề xuất thứ tự chạy: trước T-045.

## 7. Điều kiện dừng riêng

- Phải thêm thư viện ngoài (ví dụ Media3) để nén hay trộn: dừng.
- Ảnh chuẩn nào đổi: dừng, vì plan không có giao diện.

## 8. Câu hỏi cho người duyệt

Anh Nhật đồng ý cả sáu đề xuất ngày 2026-12-26 trong phiên ("Đồng ý triển khai tiếp theo đề xuất của AI."). Đây là trả lời các câu hỏi; lời duyệt plan ở mục 9.

1. **Một âm của dự án bị hỏng hay máy không giải mã được thì sao?** Spec không nói.
   - Đề xuất của AI: bỏ âm đó, video vẫn làm ra, giống lúc phát thử. Phương án khác: báo xuất lỗi. Đổi lại: người dùng có thể chỉ thấy thiếu tiếng khi xem file.
2. **Chất lượng nén: 5 Mbps ở 720p, 8 Mbps ở 1080p, AAC 128 kbps có được không?** Spec chỉ nói độ phân giải.
   - Đề xuất của AI: dùng các số này. Video 4 giây ở 1080p tối đa khoảng 4 MB; tranh nhiều mảng màu phẳng thường nhỏ hơn. Ví dụ của thiết kế là 2.4 MB.
3. **Đổi màu bằng CPU hay OpenGL?** Xem mục 3.1.
   - Đề xuất của AI: CPU, đơn giản và kiểm được trên JVM. Đo thời gian xuất trên máy yếu sau T-045 rồi mới quyết có cần OpenGL.
4. **Test emulator ở `:app` có được không?** Đây là chỗ duy nhất phiên kiểm được file MP4 thật, nhưng nó chạy sau merge, nên lỗi ở đây làm nhánh chính đỏ rồi bị revert.
   - Đề xuất của AI: có. `MediaCodec` trên JVM chỉ là bản giả, không chứng minh được file mở được. Ngưỡng của test chốt theo lần chạy thử ở câu 5.
5. **Có cần chạy thử cả plan trước khi duyệt không?** Phiên mới chạy thử các điểm chưa chắc (mục 4.1), chưa viết code của plan.
   - Đề xuất của AI: có, và nên coi là điều kiện để duyệt: trong một phiên có người theo dõi, như T-038 và T-039, chạy cả `Mp4ExportTest` trên máy thật hay emulator của dev. Phiên tự chạy không có emulator trước khi merge.
6. **Máy không nén được 1080p thì sao?** Spec nói xuất "ở độ phân giải đã chọn", không nói trường hợp này; người dùng sẽ thấy lỗi chung và thử lại mãi.
   - Đề xuất của AI: lớp này ném một loại lỗi riêng; T-045 hiện lời khuyên chọn 720p (cần thêm một câu chữ vào spec). Phương án khác: ẩn chip "1080p" trên máy đó, cũng cần sửa spec. Không tự hạ xuống 720p.

**Rà soát độc lập (2026-12-26, agent mới, chỉ đọc, trên plan):** 3 chặn, 11 nên sửa, 5 ghi chú. Đã sửa cả 14 điểm đầu và các ghi chú trong plan; phần sửa chưa được rà soát lại. Ba điểm chặn: âm hỏng chỉ lộ ra sau khi đã chốt số track (nay giải mã trước); `MediaMuxer.release()` tự gọi `stop()` nên lúc hủy vẫn có thể ném lỗi và rò bộ nhớ; test emulator không kiểm file có tiếng. Điểm rủi ro nâng từ 8 lên 9 (Cao) theo rà soát. Không sửa điểm B thành 2: câu hỏi 3 đã có đề xuất rõ, người duyệt có thể chấm khác.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt trong phiên ngày 2026-12-26, AI ghi theo lời đồng ý nguyên văn: "Duyệt toàn bộ." Đó là trả lời câu hỏi: "Anh có duyệt plan T-043 (làm file MP4 có âm thanh), nhận luôn phần duyệt chéo theo ngoại lệ một dev, và cho em merge PR #165 chứa plan này vào nhánh chính khi CI xanh không?" Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

### RUN-20261227-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #171, commit merge `4fff3d5`, 2026-12-26 18:50 UTC).
- **Nhánh, PR:** `claude/T-043-mp4-co-am-thanh`, PR #171. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** phiên chính làm bước 3 tới 5 trong worktree riêng, lấy code theo ba mốc ở mục 3.1: test và khung rỗng `d05686c` (khác `205b9ff` ở vài dòng định dạng của ba khung rỗng, do ktlint), code `d8fed7c`, trùng `14878a4`.
- **Test viết trước:** 55 trong 96 test của gói nén đỏ, đúng số của plan. Test JVM mọi module trên khung rỗng: không test nào ngoài 55 test đó đỏ.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 4 ghi chú (báo cáo phiên, mục Cần người kiểm tra).
- **Kết quả CI:**
  - `scripts/check.sh`: "Test JVM: 4876 test, 0 lỗi. Ảnh screenshot: 264", "Cổng chất lượng: QUA". `:app:compileStagingDebugAndroidTestKotlin` qua.
  - `pr-check` 51990511611 xanh, một vòng.
  - `main-guard`: 51992578941 xanh (guard, ui-test: "Finished 5 tests" trên emulator Android 14).
- **Lệch so với plan:** Không có. Không tệp nào ngoài mục 3.2, không tệp test nào đổi sau commit test.
- **Cần người xem:** xem file MP4 trên máy thật sau T-045, T-046; đo thời gian xuất 1080p trên máy yếu.
