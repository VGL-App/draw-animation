---
ticket: T-043
title: Làm ra file MP4 có âm thanh
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 8                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 15.2M        # trung vị cỡ M của scripts/token-usage.py estimate (33 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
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

**Giao diện** (`Mp4Exporter.kt`), cùng chữ ký và cùng lời hứa với `GifPngExporter`:

```kotlin
interface Mp4Exporter {
    suspend fun export(project: Project, options: ExportOptions, workDir: File, onFrameDone: (Int, Int) -> Unit): ExportedFiles
}
```

`require(options.format == ExportFormat.MP4)`. File tên `animation.mp4`. Hủy hay lỗi thì đóng mọi thứ, xóa mọi file của lần gọi, ném lại. Lỗi của bộ nén, bộ ghi (`IllegalStateException`, gồm `MediaCodec.CodecException`) đổi thành `IOException`, để T-045 bắt một loại; `CancellationException` ném nguyên (nó cũng là `IllegalStateException`, nên bắt trước).

**Ba phần tách nhau**, để phần nhiều logic nhất không cần `MediaCodec`:

1. `DefaultMp4Exporter`: vòng lặp chính, nhận `FrameRenderer`, `WatermarkPainter`, `SoundFiles`, `Mp4Writer.Factory`, `PcmDecoder.Factory`, dispatcher, logger.
2. `Mp4Writer` (interface) và `MediaCodecMp4Writer`: hai bộ nén và `MediaMuxer`.
3. `PcmDecoder` (interface) và `MediaCodecPcmDecoder`: giải mã một file âm thành PCM; `SoundMixer`: trộn, không biết Android.

**Khung hình.**

- Kích thước `RenderSize.forExport`. Một `Bitmap` ARGB_8888 và một mảng `IntArray` dùng lại cho mọi khung, vẽ như `DefaultGifPngExporter.drawFrame` (nền có, `opaquePill = false`).
- Tốc độ khung cố định: khung giữ `hold` nhịp thì đưa vào bộ nén `hold` lần, mỗi nhịp một ảnh, mốc `u × 1 000 000 / fps` micro giây (`ExportTimeline.unitStartMicros(u)`, hàm mới). Không dùng một mẫu dài cho khung giữ lâu, vì trình phát và app chỉnh video hay hiểu sai video có nhịp không đều. Khung giữ nhiều nhịp chỉ vẽ và đổi màu một lần.
- Đổi ARGB sang YUV 4:2:0 theo BT.709, dải giới hạn (`Yuv420.kt`, hàm thuần, ghi vào ba mặt phẳng với `rowStride`, `pixelStride` bất kỳ). Ghi vào ảnh của `MediaCodec.getInputImage`, là dạng `COLOR_FormatYUV420Flexible` mà mọi bộ nén H.264 của Android phải nhận. Chọn cách này thay cho Surface với OpenGL: mốc thời gian đặt được trực tiếp, không cần viết phần OpenGL, và phần đổi màu kiểm được trên JVM. Đổi lại, đổi màu bằng CPU (số đo ở mục 4.1).
- Bộ nén: `video/avc`, 5 Mbps ở 720p, 8 Mbps ở 1080p, khung chính mỗi giây, ghi rõ chuẩn màu BT.709, dải giới hạn.

**Âm thanh.**

- Đặt âm như phát thử (`PlaybackSounds` của màn vẽ, `:feature:export` không gọi được vì ADR-0001): bắt đầu ở đầu khung `startFrameId`, `null` là đầu dự án; khung không còn thì bỏ âm đó; kêu tới hết `durationMillis` hay hết dự án, cái nào tới trước. Hàm thuần `soundSchedule(project, timeline): List<ScheduledSound>` trong `SoundMixer.kt`.
- File âm không có, không đọc được hay máy không giải mã được: bỏ âm đó, ghi một dòng log, video vẫn làm ra, như phát thử (câu hỏi 1).
- Đọc file âm qua `SoundFiles` (`suspend fun read(projectId, clip): ByteArray?`, cài đặt bằng `ProjectStore.readFile`), chép ra `sound-<số>.tmp` trong `workDir`, rồi giải mã từ file. Nhờ vậy bộ nhớ giữ tối đa một file âm (tới 32 MB) mỗi lúc. File tạm xóa khi âm đó xong, và luôn xóa ở `finally`.
- `SoundMixer` cho ra PCM 16 bit, 44 100 Hz, hai kênh, từng khối 1024 mẫu: một kênh thì nhân đôi, hơn hai kênh thì lấy hai kênh đầu, tần số khác thì nội suy tuyến tính, cộng các âm bằng `Int` rồi kẹp vào khoảng của `Short`. Bộ giải mã chỉ mở khi khối tới chỗ bắt đầu của âm và đóng ngay khi âm hết. Tần số và số kênh lấy từ `INFO_OUTPUT_FORMAT_CHANGED`, không từ file; PCM dạng `float` (`KEY_PCM_ENCODING`) thì đổi sang 16 bit.
- Nén AAC-LC 128 kbps. Dự án không có âm nào nghe được thì không tạo track âm. Âm dài bằng video, phần trống là im lặng.

**Ghi file** (`MediaCodecMp4Writer`):

- `MediaMuxer` chỉ bắt đầu khi đã có định dạng của mọi track; mẫu tới trước đó được giữ trong một hàng đợi.
- Vòng chính đưa một nhịp hình, rồi âm tới mốc của nhịp kế, để hai track xen kẽ và hàng đợi luôn ngắn.
- Mỗi lần chờ bộ nén tối đa 10 ms, giữa hai lần chờ kiểm coroutine còn chạy (`ensureActive`). Bộ nén không trả gì trong 10 giây thì ném `IOException`, để máy treo bộ nén không giữ màn chờ mãi.
- Xong: gửi hết dòng cho cả hai bộ nén, rút hết mẫu, ghi mẫu rỗng cuối của track hình với mốc bằng thời lượng dự án để nhịp cuối đủ dài, `muxer.stop()`. Hủy hay lỗi: chỉ `release()`, không `stop()`, vì `stop()` ném lỗi khi chưa có mẫu.
- `onFrameDone` gọi sau khi mọi nhịp của khung đã vào bộ nén, trên luồng nén, như `GifPngExporter`.

**Log** (thẻ `Export`): "Export finished: format=MP4, frames=…, size=…, sounds=…, bytes=…", "Export cancelled", "Export failed", "Sound left out: <loại lỗi>". Không ghi tên, mã dự án, tên âm, đường dẫn.

**Cho test emulator:** `:app` không thấy lớp `internal` của feature, nên `Mp4Exporter` có một hàm dựng công khai `createMp4Exporter(renderer, watermark, sounds, logger)`; `ExportEncodingModule` cũng gọi hàm này.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/Mp4Exporter.kt` | `Mp4Exporter`, `DefaultMp4Exporter`, `SoundFiles`, `createMp4Exporter` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/Mp4Writer.kt` | `Mp4Writer`, `MediaCodecMp4Writer` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/PcmDecoder.kt` | `PcmDecoder`, `MediaCodecPcmDecoder` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/SoundMixer.kt` | `soundSchedule`, `SoundMixer` |
| Tạo | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/Yuv420.kt` | Đổi ARGB sang YUV 4:2:0 |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/encode/ExportTimeline.kt` | Thêm `unitCount`, `unitStartMicros` |
| Sửa | `feature/export/src/main/kotlin/com/vgl/draw/animation/feature/export/di/ExportEncodingModule.kt` | Cung cấp `Mp4Exporter` |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/encode/Mp4ExporterTest.kt` | Test vòng chính với bản giả |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/encode/MediaCodecMp4WriterTest.kt` | Test vòng nén và ghi trên Robolectric |
| Tạo | `feature/export/src/test/kotlin/com/vgl/draw/animation/feature/export/encode/MediaCodecPcmDecoderTest.kt` | Test vòng giải mã trên Robolectric |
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

Không có. Đổi sang nén qua Surface với OpenGL là một cách làm khác hẳn, cần plan riêng nếu số đo trên máy thật cho thấy đổi màu bằng CPU quá chậm (câu hỏi 3).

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
| KB-4: hủy | Unit test (Robolectric) | `Mp4ExporterTest.cancel_deletesEverything`: ba ca, hủy ở khung thứ hai, hủy khi bộ ghi đang chờ, hủy khi đang đọc âm: `workDir` trống, bộ ghi và mọi bộ giải mã đã đóng, `CancellationException` ra ngoài; đối chứng: không hủy thì có đúng `animation.mp4` |
| Lỗi thì không để lại file | Unit test (Robolectric) | `Mp4ExporterTest.failure_deletesEverything_isIOException`: khung ném `IOException`, bộ ghi ném `IllegalStateException`: `workDir` trống, ném `IOException` |
| KB-4: watermark | Unit test (Robolectric) | `Mp4ExporterTest.watermark_everyFrameOrNone`: đọc màu tại `pillPoint` của mọi nhịp, bật và tắt |
| KB-4: dự án không đổi | Unit test (Robolectric) | `Mp4ExporterTest.project_onlyRead`: đối số của `renderInto` là đúng dự án đưa vào; hàm dựng không nhận lớp nào ghi được dự án |
| KB-4: âm đúng chỗ | Unit test | `SoundMixerTest.schedule_asPlayback`: âm từ đầu, âm ở khung thứ ba sau một khung giữ ba nhịp, âm của khung không còn, âm dài hơn dự án |
| KB-4: âm đúng chỗ | Unit test | `SoundMixerTest.mix_startsAtItsSample`: âm bắt đầu ở 250 ms: mẫu 11 024 là 0, mẫu 11 025 khác 0; hết đúng `durationMillis` |
| Trộn âm | Unit test | `SoundMixerTest.mix_addsAndClamps`, `mono_bothSides`, `sixChannels_firstTwo`, `otherRate_sameLength` (22 050 và 48 000 Hz: độ dài lệch không quá một mẫu, tần số âm giữ nguyên, đếm số lần đổi dấu) |
| Bộ giải mã mở muộn, đóng sớm | Unit test | `SoundMixerTest.decoders_openOnlyWhileHeard`: ba âm nối nhau: không lúc nào có hai bộ giải mã cùng mở |
| Âm hỏng | Unit test (Robolectric) | `Mp4ExporterTest.brokenSound_leftOut`: file không có, đọc lỗi, giải mã lỗi, cạnh một âm tốt: video đủ nhịp, chỉ còn âm tốt, mỗi âm hỏng một dòng log không có tên âm; `noSound_noAudioTrack` |
| File âm tạm | Unit test (Robolectric) | `Mp4ExporterTest.soundFiles_oneAtATime`: lúc âm thứ hai mở thì file tạm của âm thứ nhất đã xóa |
| Vòng nén và ghi | Unit test (Robolectric, `ShadowMediaCodec`) | `MediaCodecMp4WriterTest.samples_inOrder_bothTracks`: bộ nén giả chép byte: mọi mẫu ra đúng thứ tự và mốc, bộ ghi chỉ bắt đầu sau khi có hai định dạng; `noAudio_oneTrack`; `close_withoutFinish_noThrow` |
| Vòng nén không treo | Unit test (Robolectric) | `MediaCodecMp4WriterTest.stuckEncoder_throws`: bộ nén giả không trả mẫu nào, đồng hồ giả: ném `IOException` sau 10 giây |
| Vòng giải mã | Unit test (Robolectric, `ShadowMediaExtractor`) | `MediaCodecPcmDecoderTest.reads_allSamples`, `formatChange_ratesFollow`, `noAudioTrack_isIOException`, `floatPcm_converted` |
| Màu đúng | Unit test | `Yuv420Test.bt709_knownColors`: trắng 235/128/128, đen 16/128/128, đỏ 63/102/240, xanh lá 173/42/26, xanh dương 32/240/118 (sai số 1); `strides_respected`: `rowStride` lớn hơn bề rộng, `pixelStride` 1 và 2, byte ngoài ảnh không đổi |
| File thật mở được, đúng số nhịp, có âm | Test emulator (`main-guard`, job `ui-test`) | `Mp4ExportTest.mp4_readsBack`: 5 khung 720 × 720 ở 12 fps, một âm WAV tự tạo: `MediaExtractor` thấy một track `video/avc` đúng kích thước, đúng số mẫu, và một track `audio/mp4a-latm`; thời lượng lệch không quá một nhịp; `MediaMetadataRetriever` lấy khung giữa có màu lệch không quá 16 mỗi kênh. Chỉ kiểm trạng thái cuối, chờ có giới hạn 60 giây |
| Dự án một khung một nhịp | Test emulator | `Mp4ExportTest.oneBeat_hasLength`: thời lượng lớn hơn 0 |
| Hình khớp tiếng, xem trong thư viện ảnh và app khác | Kiểm tra thủ công (máy thật: khác, chưa có nút xuất MP4 tới khi T-045 merge) | Sau T-045, T-046: xuất dự án có tiếng gõ ở một khung, xem tiếng rơi đúng khung đó; mở file bằng thư viện ảnh và gửi qua một app nhắn tin |
| Thời gian xuất trên máy yếu | Kiểm tra thủ công (máy thật: FPS, khung hình) | Sau T-045: xuất 48 khung ở 1080p, ghi thời gian |

**Ngoại lệ viết test trước:** dòng nối ở `ExportEncodingModule` (Hilt kiểm lúc biên dịch); `Mp4ExportTest` chạy sau merge nên không thấy đỏ trước được.

### 4.1. Chạy thử

- **Chạy thử:** chưa chạy xong (đang chạy trong phiên).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Đã xét điểm 2 (không thêm SDK), 3 (không quyền), 7 (không sửa module core).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Năm lớp mới trong `:feature:export`, một test ở `:app`; không đổi giao diện công khai cũ |
| B. Độ rõ của yêu cầu | 1 | Spec đã chốt; âm hỏng, tốc độ bit và chuẩn màu do plan quyết (câu hỏi 1, 2) |
| C. Khả năng kiểm chứng tự động | 2 | Phần tính toán có test JVM; file thật chỉ kiểm được trên emulator sau merge, bộ nén của từng hãng chỉ thấy trên máy thật |
| D. Ảnh hưởng chéo | 1 | T-045 gọi `Mp4Exporter`; không sửa file mà task khác đang sửa |
| E. Độ mới của kỹ thuật | 2 | `MediaCodec`, `MediaMuxer` lần đầu dùng trong dự án, nhưng phổ biến |
| **Tổng** | 8 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `ExportTimeline`, `ExportEncodingModule`; thêm một test vào job `ui-test` của `main-guard`, dài thêm khoảng vài giây.
- T-045 phải: gọi `Mp4Exporter` hay `GifPngExporter` theo định dạng; tự xếp loại lỗi thiếu bộ nhớ bằng dung lượng trống của `workDir`, vì `MediaMuxer` không báo riêng lỗi hết chỗ; dọn `workDir` khi app mở lại (KB-7).
- `main-guard` đỏ vì `Mp4ExportTest` thì phiên revert T-043 theo `docs/auto-run.md`.
- Đề xuất thứ tự chạy: trước T-045.

## 7. Điều kiện dừng riêng

- Phải thêm thư viện ngoài (ví dụ Media3) để nén hay trộn: dừng.
- Ảnh chuẩn nào đổi: dừng, vì plan không có giao diện.

## 8. Câu hỏi cho người duyệt

1. **Một âm của dự án bị hỏng hay máy không giải mã được thì sao?** Spec không nói.
   - Đề xuất của AI: bỏ âm đó, video vẫn làm ra, giống lúc phát thử. Phương án khác: báo xuất lỗi. Đổi lại: người dùng có thể chỉ thấy thiếu tiếng khi xem file.
2. **Chất lượng nén: 5 Mbps ở 720p, 8 Mbps ở 1080p, AAC 128 kbps có được không?** Spec chỉ nói độ phân giải.
   - Đề xuất của AI: dùng các số này. Video 4 giây ở 1080p tối đa khoảng 4 MB; tranh nhiều mảng màu phẳng thường nhỏ hơn. Ví dụ của thiết kế là 2.4 MB.
3. **Đổi màu bằng CPU hay OpenGL?** Xem mục 3.1.
   - Đề xuất của AI: CPU, đơn giản và kiểm được trên JVM. Đo thời gian xuất trên máy yếu sau T-045 rồi mới quyết có cần OpenGL.
4. **Test emulator ở `:app` có được không?** Đây là chỗ duy nhất phiên kiểm được file MP4 thật, nhưng nó chạy sau merge, nên lỗi ở đây làm nhánh chính đỏ rồi bị revert.
   - Đề xuất của AI: có. `MediaCodec` trên JVM chỉ là bản giả, không chứng minh được file mở được.
5. **Có cần chạy thử cả plan trước khi duyệt không?** Phiên mới chạy thử các điểm chưa chắc (mục 4.1), chưa viết code của plan.
   - Đề xuất của AI: có, trong một phiên có người theo dõi, như T-038 và T-039, và chạy thêm `Mp4ExportTest` trên máy thật hay emulator của dev.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện
