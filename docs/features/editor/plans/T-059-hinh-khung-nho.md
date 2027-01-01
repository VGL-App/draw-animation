---
ticket: T-059
title: Hình trong khung nhỏ của dòng thời gian
status: done
version: 1
risk_score: 7
risk_level: medium
token_estimate: 6.0M         # trung vị cỡ S của scripts/token-usage.py estimate (16 task)
blocking_points: []
run_order:
reviewer: Nhật
cross_reviewer: Nhật
approved_at: 2027-01-01
lane:
---

# PLAN T-059: HÌNH TRONG KHUNG NHỎ CỦA DÒNG THỜI GIAN

## 1. Tóm tắt

Mỗi khung nhỏ ở dải đáy màn vẽ hiện hình thu nhỏ của khung đó. ViewModel chỉ vẽ hình cho các khung đang thấy trong dải, mỗi lúc một hình, ngoài luồng chính, và giữ tối đa 40 hình. Nét mới, hoàn tác hay đổi layer thì hình được vẽ lại, sau khi tay nghỉ 300 ms. Kiểm bằng test ViewModel với đồng hồ giả, test kho đọc điểm ảnh, test giao diện và screenshot test.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-1 | Khi màn vẽ mở thì có dòng thời gian ở đáy, có dải 8 khung nhỏ và nút thêm khung, đúng thiết kế | Thiết kế vẽ hình của khung (quả bóng, mặt đất) trong khung nhỏ, đè lên nền giấy, dưới viền và dấu chọn. Cỡ khung nhỏ, số khung, viền giữ như hiện nay |
| KB-9 | Khi chạm một khung nhỏ thì khung đó thành khung hiện tại, viền nổi bật, canvas đổi theo | Không đổi. Hình không che viền, không nhận chạm |
| Ticket | Vẽ xong một khung thì hình nhỏ của nó đổi theo; vẽ từ ô đã lưu và nét chưa lưu; không giữ hình của mọi khung cùng lúc | Hình đổi theo mọi bước đổi điểm ảnh: nét, tẩy, tô màu, hình, chữ, vùng chọn, hoàn tác, làm lại; và theo layer hiện, ẩn, đổi thứ tự. Nét còn dưới ngón tay chưa hiện trong hình nhỏ |

Màn vẽ không có chỗ đổi nền dự án: không dòng code nào của `:feature:editor` ghi `project.background`. Nền đổi ở nơi khác thì lần mở màn vẽ sau đọc lại, vì hình không được lưu xuống máy.

Thiết kế tham chiếu: `features/editor/design/README.md`, ảnh `design/screens/EditorScreen_timeline-multiselect_light.png`, `..._dark.png`; số liệu ở `design/context/EditorScreen_timeline-multiselect_light.md`, `..._dark.md` (`FrameThumb` 36 × 64, "ball" 8 × 8 ở 11,42, "ground" 29 × 1 ở 4,50, tính từ góc khung nhỏ).

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0029, ADR-0031 (test có sẵn).

## 3. Giải pháp

### 3.1. Cách làm

**Dùng lại gì của `:core:project`.** Dùng `FrameComposer.compose` (gộp nền và layer), như canvas, onion skin và phát thử đang dùng. Không dùng `FrameRenderer`, vì ba lý do:

- nó chỉ đọc ô đã ghi trong kho, không thấy nét chưa lưu (`editedCells`, `unpackedFrames`, khung đang mở);
- nó giải mã mỗi ô ở cỡ thật, 8 MB một ô 1080p;
- nó thu thẳng xuống cỡ nhỏ nên nét mảnh bị đứt (số đo ở mục 4.1).

Không sửa `:core:project`.

**Kho vẽ hình.** `data/FrameThumbnails.kt`:

```kotlin
interface FrameThumbnails {
    suspend fun draw(
        frameId: FrameId,
        layers: List<Layer>,
        edited: Map<LayerId, ByteArray>,
        inMemory: FrameContent?,
    ): Bitmap

    companion object { const val LONG_SIDE = 256 } // 64 dp ở 4 px mỗi dp
}
```

`EditorRepository.openThumbnails(project): FrameThumbnails` đọc nền một lần, như `openPlayback`, và giữ tới khi dự án được mở lại. Nền là ảnh thì vẽ một lần vào ảnh cỡ ảnh tạm (bước 2) rồi `recycle()` ảnh gốc: ảnh gốc giải mã ra có thể tới 11 MB khi tỉ lệ của nó khác khung. `DefaultEditorRepository` cài `draw` như sau:

1. Trên luồng gọi (luồng chính), lấy danh sách ảnh của `inMemory` theo layer. Phần còn lại chạy trên `Dispatchers.Default`.
2. Tạo ảnh tạm cỡ `canvas / PlaybackFrames.sampleSize` (1080p: 540 × 960, 2 MB), vẽ nền, rồi từng layer `visible` từ dưới lên bằng `FrameComposer.compose` với `CAMERA_ORIGIN`.
3. Có `inMemory` thì mọi ô lấy từ đó, `null` là ô trống, không đọc tiếp kho (như `shadow` và phát thử). Không có thì lấy PNG của `edited`, rồi ô trong kho. PNG giải mã với `inSampleSize` của bước 2, lần lượt từng ô, vẽ xong thì `recycle()`. Trước mỗi ô kiểm `ensureActive()`. Ô hỏng thì bỏ qua kèm log. Ảnh của `inMemory` không bao giờ bị `recycle()`.
4. Thu ảnh tạm xuống mỗi lần một nửa tới khi cạnh dài là 256 px. Mỗi ảnh trung gian `recycle()` ngay; lỗi hay hủy giữa chừng cũng `recycle()` (`try`/`catch` như `shadow`).

Hàm `decodeSmall` đang nằm trong `StorePlaybackFrames` được đưa ra thành hàm chung của lớp, thêm tham số `sample`. Phát thử chạy như cũ.

**Hàng việc và bộ đệm.** `EditorThumbnails.kt`, `internal class EditorThumbnails(scope, logger, draw: suspend (FrameId) -> Bitmap?)`, chạy trên luồng chính, ViewModel sở hữu:

- `images: StateFlow<Map<FrameId, Bitmap>>`: tách khỏi `uiState`, để hình nhỏ vẽ xong không làm cả màn vẽ dựng lại.
- Mỗi khung có một số phiên bản. `changed(id)` tăng số của khung đó, `changedAll()` tăng một số chung cho mọi khung, cả hai tăng ngay lúc gọi. Lúc bắt đầu vẽ thì ghi lại phiên bản; vẽ xong mới ghi hình cùng phiên bản đó. Hình là cũ khi phiên bản của nó khác phiên bản hiện tại. Lần vẽ bị hủy hay gặp lỗi không ghi gì, nên khung vẫn cũ. Nhờ vậy thay đổi đến giữa lần vẽ, dù lần vẽ dài hơn 300 ms, không bị bỏ sót.
- `show(ids)`: các khung đang thấy. Khung chưa có hình hay có hình cũ được vẽ theo thứ tự trong dải. Hình đang vẽ của khung đã ra khỏi dải thì bị hủy.
- Mỗi lúc chỉ một hình được vẽ: một `Mutex` giữ suốt lần vẽ, như `onionLock` của `loadOnion`. Việc mới chờ khóa, vì một lần giải mã đang chạy không dừng ngay khi bị hủy. Không dùng `join` việc vừa bị hủy: cuộn hai lần liền thì việc giữa bị hủy ngay lúc đang `join`, và việc thứ ba chạy cùng việc đầu. Việc mới chọn khung sau khi có khóa; cuộn chỉ hủy việc đang vẽ khi khung của nó rời dải. `clear()` không thay khóa.
- `draw` trả `null` (state không còn `Ready`) thì ghi như lỗi theo phiên bản, không log, để không chọn lại khung đó liên tục.
- `changed(id)`: hình được vẽ lại khi đã 300 ms (`SETTLE_MILLIS`) không có thay đổi nào nữa. Hình cũ vẫn hiện cho tới khi có hình mới. Khung không ở trong dải thì vẽ lại lúc nó hiện ra. Khung đã có hình và còn trong hạn 300 ms thì bị bỏ qua khi chọn khung kế, kể cả khi `show` được gọi hay việc khác vừa xong.
- `changedAll()`: bỏ mọi hạn 300 ms, vẽ lại ngay các khung đang thấy; khung khác vẽ lại lúc hiện ra.
- `pause(on)`: không bắt đầu hình mới. Hình đang vẽ lúc bấm phát thì vẽ nốt, chỉ một hình. Hết tạm dừng thì vẽ tiếp.
- `clear()`: khi ViewModel mở lại dự án: hủy việc đang vẽ, bỏ mọi hình, phiên bản và lỗi đã ghi, bỏ danh sách khung đang thấy, hạn 300 ms đang chờ và trạng thái tạm dừng. ViewModel bỏ luôn nguồn hình (`FrameThumbnails`) của lần mở trước.
- Giữ tối đa 40 hình (`MAX_KEPT`), bỏ hình lâu không thấy nhất. Hình của khung đang thấy không bị bỏ. Hình 9:16 là 144 × 256, 147 KB, nên 40 hình khoảng 6 MB; dự án 1:1 khoảng 10,5 MB. Dự án có ảnh nền thì thêm ảnh nền giữ suốt lần mở, cỡ bằng ảnh tạm của bước 2: 2 MB (1080p 9:16, 16:9), 3,7 MB (720p), 4,7 MB (1080p 1:1). Lúc vẽ cần thêm tạm một ảnh ghép và một ô, mỗi cái cùng cỡ đó, nên 4 tới 9,3 MB. Không `recycle()` hình đã bỏ: Compose có thể còn vẽ nó.
- `IOException`, `OutOfMemoryError`: khung giữ nền giấy hay hình cũ, log cảnh báo "Thumbnails: not drawn <lớp lỗi>", không báo người dùng. Lỗi được ghi theo phiên bản, nên không thử lại liên tục; thử lại khi khung đổi, hay khi nó ra khỏi dải rồi hiện lại.
- `openThumbnails` chạy trong hàm vẽ, ở lần vẽ đầu, nên lỗi của nó (đọc hay giải mã ảnh nền) được bắt như lỗi vẽ. Chỉ giữ nguồn hình khi mở thành công; lỗi thì lần vẽ sau mở lại.

**ViewModel.** `onFramesShown(ids)` gọi `show`. Hàm vẽ của ViewModel gọi `openThumbnails` trước (nó cũng tạm dừng), chờ `packJobs` của khung xong (lặp tới khi không còn), rồi mới xét, trong cùng một lượt của luồng chính: khung đang mở thì đưa `FrameContent` trong bộ nhớ; khung khác thì đưa `unpackedFrames[id]` và `editedCells[id]`, như `loadOnion`; cùng lúc lấy `layers`. Xét trước khi chờ thì sai: trong lúc chờ, khung có thể được mở lại và bị lấy khỏi `unpackedFrames`, hình thành thiếu nét mà vẫn ghi là mới. Các chỗ gọi:

| Chỗ | Gọi | Vì sao |
| --- | --- | --- |
| `pushStep` | `changed` với id của khung đang mở (`current.frame`), vì `EditorStep.frameId` có thể null | Mọi nét, tẩy, tô, hình, chữ, thao tác vùng chọn đều đi qua đây |
| `applyStep`, khi `applied` | `changed(frame.frameId)` | Hoàn tác, làm lại một bước của khung |
| `applyLayers` | `changedAll()`, chỉ khi dãy id các layer đang hiện khác trước; gọi sau khi đặt state, cạnh `loadOnion()` | Ẩn, hiện, đổi thứ tự, thêm layer, và hoàn tác việc thêm |
| Hàm mở dự án của ViewModel | `clear()` | Mở lại dự án, kể cả "Try again" |
| `startPlayback`, `endPlayback` | `pause(true)`, `pause(false)` | Nhường máy cho việc vẽ khung phát (KB-10, 95% đúng nhịp). `pause(false)` đặt ngay sau `playback = null`, trước lệnh `return` sớm khi state không còn `Ready` |

`applyFrames` không gọi gì: thêm, xóa, dán, nhân bản không đổi điểm ảnh của khung cũ, còn khung mới có id mới nên chưa có hình. Ba chỗ đầu cùng `applyFrames` là mọi chỗ tăng `revision` trong ViewModel hiện nay.

Ví dụ của bài học (`onLessonDemo`) không tạm dừng việc vẽ, có chủ ý: nó chỉ chiếu ảnh có sẵn của bài và không có tiêu chí nhịp như KB-10.

**Không làm chậm việc vẽ.** Luồng chính không vẽ và không chép ảnh nào. Hình của khung đang mở được đọc từ chính ảnh trong bộ nhớ, ở luồng nền, trong khi luồng chính có thể đang vẽ nét vào ảnh đó. Dự án chưa có chỗ nào làm đúng như vậy: lúc phát thử không đặt được nét, còn `readFrames` cũng đọc khung đang mở ở luồng nền (`packEdited`) nhưng chạy trong `runFramesJob`, nên nét mới phải chờ nó xong. Ở đây không bắt nét chờ, vì:

- ảnh của khung không bao giờ bị `recycle()`, nên đọc luôn an toàn;
- điều xấu nhất là hình có một phần nét. Nét đó gọi `changed`, tăng phiên bản, nên hình được vẽ lại khi tay nghỉ;
- đã thử vẽ chồng nhau (mục 4.1): không lỗi, và hình cuối giống hệt hình vẽ từ bản chép.

**Giao diện.** `EditorTimelineSelection.kt` thêm `class TimelineThumbnails(val of: (FrameId) -> Bitmap? = { null }, val onShown: (List<FrameId>) -> Unit = {})`. `EditorScreen` và `EditorTimeline` nhận một tham số `thumbnails` có mặc định rỗng.

- Không đặt vào `EditorTimelineActions`: `EditorScreen` thay nó bằng bản rỗng khi có màn hướng dẫn, và hình sẽ biến mất.
- `TimelineFrames` báo khung đang thấy bằng `snapshotFlow` trên `listState.layoutInfo.visibleItemsInfo`, lấy id từ `item.key` (khóa của ô là `frame.id.value`) nên không lệch khi danh sách khung vừa đổi, bỏ danh sách rỗng, `distinctUntilChanged`.
- Khung nhỏ vẽ hình trong `drawBehind`, sau `background(paper)` và trước viền. `of(id)` được đọc trong pha vẽ, nên hình mới chỉ vẽ lại các khung nhỏ đang thấy, không dựng lại dải.
- `EditorRoute` thu `images` bằng `collectAsStateWithLifecycle` và đọc giá trị trong lambda `of`.

Sửa chú thích của `TimelineFrames` ("T-059 adds the drawing") và của `timelineMultiselect_light` cho đúng.

**Không làm:** lưu hình xuống máy; nét đang vẽ dưới ngón tay; onion skin, ảnh vẽ theo trong hình nhỏ; ảnh thu nhỏ của dự án ở danh sách.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/FrameThumbnails.kt` | Interface vẽ hình nhỏ |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorThumbnails.kt` | Hàng việc và bộ đệm |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `openThumbnails` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài `openThumbnails`; `decodeSmall` thành hàm chung |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `thumbnails`, `onFramesShown`, các chỗ gọi ở mục 3.1 |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimelineSelection.kt` | `TimelineThumbnails` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimeline.kt` | Vẽ hình, báo khung đang thấy |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối `thumbnails` ở `EditorRoute`, `EditorScreen` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository.openThumbnails`, danh sách lần vẽ, giữ và nhả, lỗi giả |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorThumbnailsTest.kt` | Test ViewModel, hàng việc, bộ đệm |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorTimelineThumbnailsTest.kt` | Test giao diện của dải |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Test vẽ hình từ kho |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Nét trên canvas đổi khung nhỏ |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Tham số hình nhỏ cho `Screen`; ảnh mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_timeline-thumbnails_small.png` | Dải có hình ở khung thấp |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_timeline-multiselect_light.png` | Ghi lại: khung nhỏ có quả bóng, như thiết kế |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_timeline-multiselect_dark.png` | Như trên |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_timeline-multiselect_small.png` | Như trên |
| Sửa | `docs/features/editor/design/review/EditorScreen_timeline-multiselect_light_compare.png` | `scripts/design-compare.sh editor` sinh lại |
| Sửa | `docs/features/editor/design/review/EditorScreen_timeline-multiselect_dark_compare.png` | Như trên |
| Sửa | `docs/features/editor/design/review/summary.md` | Như trên |

Nơi khác nhắc tới `docs/features/editor/design/review/summary.md` (`.github/workflows/device-session.yml`, `scripts/design-compare/DesignCompare.java`, `scripts/device-session.sh`, `scripts/tests/run.sh`) không bị ảnh hưởng: chúng dùng tên chung `summary.md`, không đọc hai dòng `timeline-multiselect`.

`FakeEditorRepository` là lớp test duy nhất cài đủ `EditorRepository`. `EditorReferenceTest` và `EditorSoundTest` có `object : EditorRepository by repository`, nhận hàm mới qua ủy quyền nên không phải sửa.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới; nằm trong màn vẽ, sau cờ của feature editor
- Quảng cáo: Không chạm
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có. Các phần kỹ thuật chính đã chạy thử (mục 4.1).

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` đã chạy: nhóm "Cần xem trước" không còn test nào plan chưa nhắc; 51 test nhóm "Nên xem" khớp vì dựng `EditorViewModel` hay kho, hay gọi hàm mà plan nhắc tới, tên của chúng không nói về khung nhỏ (chỉ xem tên, không đọc từng thân test). Mọi test có sẵn của module qua với code thử (mục 4.1). Các test chạm tới phần plan đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Khung nhỏ chỉ có màu giấy | Khung nhỏ hiện hình khi `thumbnails` có hình | `EditorScreenScreenshotTest.timelineMultiselect_light`, `timelineMultiselect_dark`, `timelineMultiselect_small` | Test truyền hình giả vào `Screen`; ba ảnh chuẩn ghi lại (mục 3.2). Mọi screenshot test khác không truyền, giữ nguyên ảnh |
| Dải khung: vị trí, cuộn, chọn, viền, dấu chọn | Không đổi | `EditorTimelineSelectionTest`, `EditorPlaybackScreenTest`, `EditorScreenTest`, `EditorRouteTest.longPressDrag_duplicate_doublesFrames`, `EditorScreenScreenshotTest.guides_small` | Giữ mọi câu |
| Phát thử giải mã ô bằng `decodeSmall` của lớp trong | Cùng code, thành hàm chung của kho | `DefaultEditorRepositoryTest.openPlayback_1080p_halfSize_visibleLayersOverBackground`, `openPlayback_720p_wholeSize`, `openPlayback_drawsOverWhatTheImageHeld`, `openPlayback_throughTheCamera_offAtTheOrigin`, `openPlayback_prefersEditedAndInMemory` | Giữ mọi câu |
| Mở màn vẽ không vẽ gì ngoài khung mở và onion skin | Thêm việc vẽ hình nhỏ khi dải báo khung đang thấy | Test ViewModel không gọi `onFramesShown` nên không có lần vẽ nào; `EditorRouteTest`, `EditorSoundRouteTest` có, qua kho giả | Giữ mọi câu: kho giả ghi lần vẽ hình nhỏ vào danh sách riêng, không vào `calls` hay `rendered` |

## 4. Kiểm thử

Đo trên code hiện tại (dải không có hình, khung `w411dp-h891dp-xxhdpi`): giữa khung 12 là `#FFFFFF`, viền là `#3D6A00`. Test viết trước về hình trong khung thất bại vì điểm giữa vẫn là màu giấy.

`EditorThumbnailsTest` dựng `EditorViewModel` với `FakeEditorRepository` và đồng hồ của `runTest`, như `EditorOnionTest`. Kho giả ghi mỗi lần vẽ: khung, id layer đang hiện, id layer trong `edited`, có `inMemory` hay không.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-1: dải khung nhỏ có hình; chỉ vẽ khung đang thấy | Unit test | `EditorThumbnailsTest.nothingShown_drawsNothing`; `shown_drawsThoseFramesOnly_inOrder`: `onFramesShown` khung 1 tới 8 của 48 thì đúng 8 lần vẽ, `openThumbnails` một lần, khung mở có `inMemory`, bảy khung kia không |
| Một hình mỗi lúc, kể cả khi hủy | Unit test | `oneAtATime`: giữ lần vẽ đầu thì chỉ có một lần vẽ; nhả thì có lần hai. `cancelled_nextWaitsForItToEnd`: bản giả giữ cả sau khi bị hủy (`NonCancellable`), cuộn đi thì lần vẽ mới chỉ bắt đầu sau khi nhả. `scrolledTwice_stillOneAtATime`: như trên nhưng cuộn hai lần liền khi đang giữ; số lần vẽ đang chạy không bao giờ quá 1. `openedAgainWhileDrawing_stillOneAtATime`: mở lại dự án khi đang giữ một lần vẽ; đây là test bắt lỗi dùng `join` thay khóa. `DefaultEditorRepositoryTest.thumbnail_cancelled_stopsDecoding`: hủy giữa chừng thì không giải mã ô kế |
| Khung cuộn ra ngoài thì thôi vẽ | Unit test | `scrolledAway_drawingCancelled`: đang giữ khung 11, báo khung 21 tới 28; nhả ra thì khung 11 không có trong `images`, khung 21 tới 28 có |
| Số hình giữ có giới hạn | Unit test | `keepsAtMost40`: đi hết 48 khung, mỗi lần 8 khung, `images` có 40, khung 1 không còn, khung cuối còn; quay lại khung 1 thì vẽ lại. `shownNeverDropped`: báo 45 khung cùng lúc thì cả 45 có hình và không vẽ lặp |
| Đổi theo nét chưa lưu | Unit test | `stroke_redrawsAfterSettle`: hai nét cách nhau 200 ms: 299 ms sau nét hai chưa vẽ, 301 ms thì vẽ đúng một lần, chỉ khung đó, có `inMemory`; `repository.saves` rỗng |
| Mọi cách đổi nội dung | Unit test có tham số (danh sách tên và thao tác, mỗi thao tác một ViewModel mới) | `everyEdit_redrawsTheOpenFrame`: tẩy, tẩy mọi layer, nét có đối xứng, tô màu, hình, chữ, kéo vùng chọn, lật, chép, xóa vùng chọn. Mỗi thao tác: `revision` tăng (đối chứng: thao tác có đổi thật), quá 300 ms thì khung mở được vẽ thêm đúng một lần; hoàn tác rồi làm lại thì mỗi lần thêm một |
| Rời khung khi vừa vẽ | Unit test | `leftWithStrokes_waitsForPacking`: giữ `packEdited`, sang khung 4, quá 300 ms chưa vẽ; nhả thì vẽ với `edited` có layer vừa vẽ, `inMemory` không có. `unpackedFrame_drawnFromMemory`: `packFails` thì lần vẽ có `inMemory`. `reopenedWhilePacking_drawnFromMemory`: khung chưa đóng gói được, mở lại trong lúc đang đóng gói lại và lần đó lỗi: lần vẽ vẫn có `inMemory` |
| Đổi theo hoàn tác, làm lại | Unit test | `undoRedo_redraw`: mỗi lần một hình, đúng khung của bước; hoàn tác bước của khung khác thì khung đó được vẽ lại |
| Đổi theo layer | Unit test | `layerHidden_redrawsShown_withoutIt`; `layerOrder_redraws`; `hiddenLayerMoved_drawsNothing`: đổi chỗ layer ẩn mà thứ tự các layer hiện giữ nguyên thì không vẽ. `layerAdded_undone_redone_redrawsShown`: thêm layer, vẽ lên nó, hoàn tác cả hai bước rồi làm lại: mỗi lần dãy layer hiện đổi thì các khung đang thấy vẽ lại với đúng dãy id |
| Khung thêm, xóa, nhân bản | Unit test | `frameAdded_drawsOnlyTheNew`; `framesPasted_drawnFromEdited` và `framesDuplicated_unsavedStrokes_drawnFromEdited`: nguồn là hai khung có nét chưa lưu trên hai layer; bản sao thứ hai (không phải khung đang mở) được vẽ với `edited` có đủ hai layer, `inMemory` không có; khung cũ không vẽ lại; `deletedThenUndone_keepsItsImage`: không vẽ lại |
| Đổi trong lúc đang vẽ | Unit test | Đang giữ lần vẽ của khung 1. `changedWhileDrawing_drawnAgain`: thêm nét, nhả ngay: sau 300 ms có lần vẽ hai. `changedWhileDrawing_heldPastSettle_drawnAgain`: thêm nét, giữ thêm 1 giây rồi nhả: vẽ lại ngay. `allChangedWhileDrawing_drawnAgain`: ẩn layer rồi nhả: khung 1 vẽ lại không có layer đó. Mỗi test: `images` cuối cùng là hình mới |
| Vẽ lại dở dang rồi quay lại | Unit test | `redrawCancelled_shownAgain_isNew`: khung 1 có hình cũ, đang vẽ lại thì cuộn đi, quay lại thì vẽ và có hình mới. `redrawFailed_shownAgain_isNew`: lần vẽ lại lỗi: hình cũ còn, không tự thử lại sau 2 giây; cuộn đi rồi quay lại thì có hình mới |
| Lỗi đọc, hết bộ nhớ | Unit test | `ioError_logged_othersGoOn`, `outOfMemory_logged_othersGoOn`: mỗi khung thử một lần, log một dòng cảnh báo không có id; khung ra khỏi dải rồi hiện lại thì thử lại và có hình |
| Không vẽ được vì state không `Ready` | Unit test | `drawReturnsNull_notTriedAgain` gọi thẳng `EditorThumbnails`: `draw` trả `null` thì mỗi khung thử một lần, không log |
| Nguồn hình mở lỗi | Unit test | `openFails_logged_openedAgainWhenShownAgain` (`IOException`), `openOutOfMemory_logged_openedAgainWhenShownAgain` (`OutOfMemoryError`): `openThumbnails` giả ném lỗi: không hình, có log, app không dừng; hết lỗi, khung ra khỏi dải rồi hiện lại thì mở lần nữa và có hình; các lần vẽ sau không mở thêm |
| Phát thử không bị chen | Unit test | `playing_startsNoDrawing_thenGoesOn`: đang phát, báo khung khác thì không vẽ; dừng thì vẽ. Đường phát tự hết (tắt "Loop") và phát lỗi (`playbackFails`) cũng vẽ tiếp: `playingEndsByItself_goesOn`, `playingFails_goesOn`. `playStarted_whileDrawing_finishesThatOne`: hình đang vẽ được vẽ nốt, không có hình tiếp theo |
| Mở lại dự án | Unit test | `openAgain_dropsImages`: mở lại thì `images` rỗng, kho mở lại nguồn hình. `clear_dropsPauseAndSettle` gọi thẳng `EditorThumbnails`: đang tạm dừng và đang chờ 300 ms thì `clear()`; sau đó `show` vẽ ngay, hạn cũ không gây thêm lần vẽ |
| Hình đúng điểm ảnh | Unit test (Robolectric `NATIVE`) | `DefaultEditorRepositoryTest`: `thumbnail_size` (9:16: 144 × 256, 1:1: 256 × 256, 16:9: 256 × 144, cả 720p); `thumbnail_visibleLayersOverBackground` (layer trên đè layer dưới, layer ẩn không được đọc); `thumbnail_prefersMemoryThenEditedThenStore` (ảnh trong bộ nhớ không bị `recycle`); `thumbnail_photoReadOnce` (ảnh 4:3 trong dự án 9:16: hình đúng nền, ảnh giữ lại không lớn hơn ảnh tạm); `thumbnail_ignoresCamera`; `thumbnail_brokenCell_leftOut`; `thumbnail_storeFails_throwsIOException` |
| Nét mảnh không đứt | Unit test (Robolectric `NATIVE`) | `DefaultEditorRepositoryTest.thumbnail_thinLineWhole`: nét 4 px từ (100, 301) tới (980, 310) trên canvas 1080 × 1920, từ ô PNG và từ bộ nhớ: mọi cột 20 tới 125 của hình có điểm tối hơn 250 ở hàng 30 tới 50. Đối chứng trong test: thu thẳng bằng `FrameComposer.compose` thì có cột trắng (số đo ở mục 4.1) |
| Nét đặt xuống lúc luồng nền đang đọc | Unit test (Robolectric `NATIVE`) | `DefaultEditorRepositoryTest.thumbnail_strokesWhileDrawing_nextDrawIsRight`: 5 layer, 40 lượt: vẽ hình ở luồng nền trong khi luồng của test đặt nét liên tục; có ít nhất một nét chồng lên lần vẽ; không lỗi; vẽ lại sau cùng thì giống hệt (`sameAs`) hình vẽ từ bản chép của các ảnh. Không giữ được giữa hai layer vì đường đọc bộ nhớ không có điểm dừng; không thêm điểm nối vào code chỉ để giữ |
| KB-9, tiêu chí khung hiện tại có viền nổi bật: hình hiện trong khung, dưới viền | Compose UI test | `EditorTimelineThumbnailsTest.image_overPaper_underBorder`: đọc điểm ảnh cửa sổ: giữa khung 12 từ màu giấy thành màu của hình, viền vẫn màu `primary`; khung không có hình giữ màu giấy |
| Báo khung đang thấy | Compose UI test | `EditorTimelineThumbnailsTest.shownFrames_reported_andAfterScroll`; `framesDeleted_reportsNewIds`; `tourOpen_keepsImages` (màn hướng dẫn mở thì hình vẫn còn) |
| Nối từ canvas tới dải | Compose UI test | `EditorRouteTest.stroke_changesTheThumbnail`: mở màn, khung 1 có màu hình thứ nhất của kho giả; kéo một nét bằng `drawStroke()`; `ShadowLooper.idleMainLooper(301, MILLISECONDS)`, rồi `waitUntil(5_000)` tới khi kho giả có lần vẽ thứ hai của khung 1; giữa khung 1 có màu hình thứ hai. `mainClock` không điều khiển được khoảng chờ này: 300 ms của ViewModel chạy trên looper chính. Sau `recreate()` khung 1 vẫn có hình, không vẽ lại từ kho. Đã chạy thử (mục 4.1) |
| Đúng thiết kế | Screenshot test cùng tên với ảnh thiết kế, ảnh so sánh `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế | `EditorScreen_timeline-multiselect_light.png`, `EditorScreen_timeline-multiselect_dark.png`: hình giả vẽ "ball" và "ground" theo số liệu của `design/context/`. Ảnh thiết kế của ticket khác (T-018, T-022 đến T-029, T-031 đến T-041, T-060, T-062): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreen_timeline-multiselect_small.png` (ghi lại), `EditorScreen_timeline-thumbnails_small.png`: dự án 16:9, nền tối (`BackgroundColor.DARK`) với nét trắng, mỗi khung một hình khác nhau, khung 3 đang mở |
| Vẽ không chậm đi | Kiểm tra thủ công (máy thật: FPS, khung hình) | Bản staging, máy tầm trung, dự án 1080p có 5 layer và ít nhất 60 khung: vẽ liền nhiều nét nhanh rồi cuộn dải qua lại; nét không khựng hơn bản trước, khung nhỏ của khung đang vẽ đổi sau khi nhấc tay khoảng nửa giây. Phát thử, dừng: dòng log "Play: stopped frames=<n> onTime=<m>" (`endPlayback`) có `m / n` từ 0,95 |

Ghi lại ảnh: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ được có bốn ảnh của mục 3.2; ảnh khác trả lại bằng `git checkout -- <ảnh>`.

`scripts/design-compare.sh editor` xóa rồi sinh lại cả thư mục `docs/features/editor/design/review/`. Chạy xong thì xem `git status --short -- docs/features/editor/design/review`: chỉ giữ hai ảnh `timeline-multiselect_*_compare.png` và `summary.md`, ảnh khác trả lại bằng `git checkout -- <ảnh>`. `summary.md` có dòng nào khác hai dòng `timeline-multiselect` đổi thì trả dòng đó về như cũ.

**Ngoại lệ viết test trước:** ảnh chuẩn và ảnh so sánh thiết kế (sinh ra sau khi có code); độ mượt trên máy thật (JVM không đo được).

### 4.1. Chạy thử

E là 1 nên không bắt buộc chạy `scripts/check.sh`. Lần thử ba (2027-01-01), ở cuối mục này, là code đầy đủ và có chạy nó. Hai lần đầu thử bằng code tạm theo mục 3.1 và test tạm, không commit, ngày 2026-12-31, trên be67856, phiên cloud Linux.

- **Lệnh:** `./gradlew :feature:editor:verifyRoborazziDebug :feature:editor:testDebugUnitTest --continue --max-workers=2`
- **Kết quả:** QUA, 1324 test, 0 lỗi (gồm 7 test tạm). Không ảnh chuẩn nào lệch: tham số `thumbnails` rỗng thì màn vẽ như cũ.
- **Nét mảnh** (bút chì, 4 nét gần nằm ngang trên canvas 1080 × 1920, đo nét đầu trên hình 144 × 256; "đứt" là số cột trắng trên 106 cột):

| Cỡ nét | Thu thẳng, như `FrameRenderer` | Thu từng nửa, ảnh trong bộ nhớ | Thu từng nửa, PNG giải mã 1/2 |
| --- | --- | --- | --- |
| 2 px | đứt 50 | 0 | 0 |
| 4 px | đứt 17 | 0 | 0 |
| 8 px (mặc định) | 0 | 0 | 0 |

- **Qua kho thật** (`openThumbnails`, nét 4 px của mục 4): thu thẳng đứt 17 cột; từ bộ nhớ, từ `edited`, từ ô trong kho đều 0; ảnh trong bộ nhớ không bị `recycle`.
- **Thời gian** (JVM, trung vị 60 lần, 5 layer 1080p, mỗi PNG khoảng 340 KB): khung trong bộ nhớ 10,7 ms; từ PNG 84 ms; một layer từ PNG 17,6 ms. Máy tầm trung chưa đo. Vì vậy cả hai đường đều chạy ngoài luồng chính. Một hình 147.456 byte.
- **ViewModel, đồng hồ giả:** hai nét cách nhau 200 ms thì 299 ms sau nét hai chưa vẽ, 301 ms vẽ đúng một lần; hoàn tác vẽ lại một lần; ẩn layer vẽ lại 8 khung; đi hết 48 khung còn 40 hình; rời khung vừa vẽ thì hình vẽ từ `edited`; cuộn đi khi đang vẽ thì khung cũ bị bỏ; hết bộ nhớ giả thì mỗi khung thử một lần; đang phát không vẽ, dừng thì vẽ.
- **Giao diện:** dải ở khung 12 báo rỗng một lần (trước khi có layout) rồi báo khung 9 tới 16; hình đỏ làm giữa khung 12 thành `#FF0000`, viền vẫn `#3D6A00`; một lần vuốt báo khoảng 30 lần khi khung đổi. Vì vậy bỏ qua lần báo rỗng, và việc vẽ phải hủy được. Ảnh dải có quả bóng vẽ ra đã xem bằng mắt: hình nằm đúng trong góc bo, dưới viền.
- **Lần thử hai** (sau rà soát, cùng ngày, hàng việc dùng số phiên bản): cùng lệnh, QUA, 1322 test, 0 lỗi (gồm 5 test tạm), không ảnh chuẩn nào lệch.
- **Hình cũ không sót lại:** ẩn layer giữa lần vẽ; nét mới khi lần vẽ bị giữ quá 1 giây; cuộn đi giữa lần vẽ lại; lần vẽ lại lỗi. Cả bốn ca, khung được vẽ lại đúng một lần khi tới lượt.
- **Nét chồng lên lần vẽ:** 40 lần vẽ ở luồng nền, 1630 nét đặt trong lúc đó, không lỗi, hình cuối giống hệt hình từ bản chép.
- **Từ canvas tới dải** (`EditorRouteTest`): sau nét, `mainClock.advanceTimeBy(1_000)` không gây lần vẽ nào; `ShadowLooper.idleMainLooper(301)` thì có, khung 1 đổi màu; sau `recreate()` không vẽ thêm.
- **Lần thử ba (2027-01-01, máy dev macOS), code đầy đủ:** nhánh `trial/T-059-hinh-khung-nho`, SHA `054ac8710c378387bd4c9e8694021847fcd0bd7b`, trên code thử của T-066. Ba commit: `f12b33e` khung rỗng và test, `0dd3e0a` code, `054ac87` ảnh.
  - Khung rỗng: bốn lớp test, 167 test, 54 đỏ, đúng bằng số test mới. Có code: 0 lỗi. Các test ảnh chưa chạy trên khung rỗng.
  - `scripts/check.sh` trên SHA đó: QUA trong một lượt, "Test JVM: 5178 test, 0 lỗi. Ảnh screenshot: 287".
  - Phá code ở sáu chỗ (`join` thay khóa, bỏ số phiên bản, xét nguồn trước khi chờ `packJobs`, bỏ `pause`, bỏ giới hạn 40, thu nhỏ một bước): lần nào cũng có test đỏ.
  - Lệnh ghi ảnh làm đổi 26 ảnh ngoài mục 3.2 vì nhiễu vẽ; trả lại thì bước so ảnh vẫn qua. Không tính là điều kiện dừng ở mục 7.
  - `design-compare`: bản sáng lệch 3,4%, bản tối 9,2%. Phần lệch gần như đều ngoài dải khung.
  - Rà soát độc lập code thử: 0 chặn, 1 nên sửa (mục 4.1 này), 6 ghi chú; không thấy lỗi trong code. Khi lấy code: sửa chú thích của `TimelineThumbnails` ("chỉ vẽ lại ô" thành "các khung nhỏ đang thấy").
- **Lấy code ở phiên:** test và khung rỗng trước, thấy đỏ, commit, rồi mới lấy code chính và ảnh. T-066 phải merge trước.
- **Giới hạn đã biết, chấp nhận:** dự án ngắn không cuộn được dải mà lúc mở bị lỗi đọc hay thiếu bộ nhớ thì khung nhỏ giữ màu giấy tới khi khung được vẽ, layer đổi hay mở lại màn. Ảnh nền không đọc được thì mỗi khung đang thấy thử một lần, mỗi lần một dòng log.
- **Chưa thử:** máy thật (độ mượt, bộ nhớ, nhịp phát) và ảnh vẽ trên Linux của CI.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không sửa module core nào.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Kho, ViewModel và giao diện của một module; thêm hàm vào `EditorRepository` |
| B. Độ rõ của yêu cầu | 1 | Spec và thiết kế có khung nhỏ; vài chi tiết AI tự chọn (camera, lúc phát, thời gian chờ), ở mục 8 |
| C. Khả năng kiểm chứng tự động | 1 | Mọi hành vi có test; chỉ độ mượt cần máy thật |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorTimeline.kt`, `EditorTimelineSelection.kt` mà T-066 cũng sửa |
| E. Độ mới của kỹ thuật | 1 | Biến thể của onion skin và phát thử: vẽ khung ngoài luồng chính từ ô chưa lưu. Điểm mới là đọc ảnh trong lúc nét đang được đặt; đã chạy thử (mục 4.1) |
| **Tổng** | 7 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `EditorRepository`, `Fakes.kt`, `EditorScreenScreenshotTest.kt` của feature editor. Dùng `FrameComposer`, `PlaybackFrames.sampleSize`, không sửa.
- Task khác có thể xung đột: T-066 (TalkBack chọn nhiều khung) sửa ngữ nghĩa của khung nhỏ trong cùng khối `items` của `EditorTimeline.kt`. Hai phần độc lập: T-066 đổi `semantics`, T-059 thêm một `drawBehind`.
- Đề xuất thứ tự chạy: T-066 trước T-059, như plan T-066 đề xuất, vì T-066 nhỏ hơn và không đổi ảnh chuẩn. Không chạy song song. T-059 giữ nguyên ngữ nghĩa mà T-066 thêm; `drawBehind` không tạo node ngữ nghĩa.

## 7. Điều kiện dừng riêng

- Một ảnh chuẩn ngoài bốn ảnh của mục 3.2 đổi quá ngưỡng của `verifyRoborazziDebug`: dừng. Tham số `thumbnails` mặc định rỗng nên không ảnh nào khác được đổi.
- Cần vẽ hay chép ảnh cỡ canvas trên luồng chính để test qua: dừng.

## 8. Câu hỏi cho người duyệt

1. Hình nhỏ có đi qua camera ảo không? Canvas khi vẽ thì không, còn phát thử và ảnh thu nhỏ của dự án thì có.
   - Đề xuất của AI: không qua camera. Hình nhỏ giống khung người dùng đang vẽ, nên dễ nhận ra khung; camera phóng to có thể làm mất phần tranh, và kéo camera không phải vẽ lại hình nào.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01, trong phiên).
2. Lúc phát thử, dải chạy theo khung đang phát. Có vẽ hình cho các khung chưa có hình không?
   - Đề xuất của AI: không. Khung có sẵn hình thì hiện, khung chưa có thì để màu giấy tới khi dừng. Vẽ thêm lúc phát tranh máy với việc vẽ khung phát, và KB-10 đòi 95% khung đúng nhịp.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01, trong phiên).
3. Ghi lại ba ảnh chuẩn `EditorScreen_timeline-multiselect_*` có quả bóng như thiết kế, và để nguyên các ảnh chuẩn khác của màn vẽ (dải vẫn màu giấy) có được không?
   - Đề xuất của AI: được. Các ảnh khác kiểm phần khác của màn; ghi lại cả loạt chỉ làm khó việc rà soát.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01, trong phiên).
4. Hình của khung đang vẽ đổi sau khi tay nghỉ 300 ms, không đổi ngay khi nhấc tay. Vẽ liên tục không nghỉ thì hình chờ tới lúc nghỉ.
   - Đề xuất của AI: giữ 300 ms, để các nét nhanh chỉ tốn một lần vẽ.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2027-01-01, trong phiên).

**Rà soát độc lập plan (2026-12-31, agent mới, chỉ đọc):** 0 chặn, 5 nên sửa, 6 ghi chú. Đã sửa hết trong plan:

- Nên sửa: số phiên bản cho hình cũ và test các ca sót; lý do đọc ảnh ở luồng nền và test vẽ chồng; test cho mọi cách đổi nội dung, dán, nhân bản; cách chờ trong `EditorRouteTest`; lỗi khi mở nguồn hình.
- Khác với đề xuất của rà soát: không dẫn `readFrames` làm tiền lệ, vì nét phải chờ trong lúc nó chạy; test vẽ chồng chạy nhiều lượt thay cho giữ giữa hai layer.
- Ghi chú: `clear()`, `pause(false)`, `EditorStep.frameId` null, bộ nhớ ảnh nền, `item.key`, trả lại ảnh của `design-compare.sh`.

**Rà soát lại (2027-01-01, agent mới, chỉ đọc):** 0 chặn, 3 nên sửa, 5 ghi chú. Đã sửa hết trong plan: khóa `Mutex` thay `join`; chờ đóng gói xong rồi mới xét nguồn của khung; trần bộ nhớ của ảnh nền và số đo; `null` của `draw`; thứ tự gọi trong `applyLayers`; khung trong bộ nhớ không đọc tiếp kho; khung còn trong hạn 300 ms; câu chữ về `revision` và lớp cài `EditorRepository`.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt trong phiên ngày 2027-01-01, AI ghi theo lời đồng ý nguyên văn: "Duyệt toàn bộ." Đó là trả lời câu hỏi: "Anh có duyệt plan T-066 và plan T-059, nhận luôn phần duyệt chéo cho cả hai, cho tôi merge PR #196, #193 và #194 vào nhánh chính khi CI xanh, và viết plan cho T-072 không?"
- **Thêm sau khi duyệt:** nhãn KB-1, KB-9 ở hai dòng bảng test của mục 4. Anh Nhật duyệt ngày 2027-01-01, nguyên văn: "Duyệt toàn bộ.", trả lời câu hỏi: "Anh có duyệt plan T-072, phần thêm nhãn ở plan T-059 và danh sách RUN-20270101-01 (T-072, T-066, T-059), cho tôi merge PR #198 vào nhánh chính để phiên tự chạy bắt đầu ngay, và đóng PR #197 vì nội dung đã nằm trong #198 không?"

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối, trên nhánh báo cáo của phiên (auto-run.md, bước 10). -->

### RUN-20270101-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #201, commit merge `ed41aae`, 2027-01-01 14:00 UTC).
- **Nhánh, PR:** `claude/T-059-hinh-khung-nho`, PR #201. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:** áp code thử `054ac87` lên nhánh chính đã có T-066, không xung đột: khung rỗng và test `88152e0`, code `769c424`, ảnh `55ecd9e`. Khác nhánh thử: chú thích của `TimelineThumbnails` (mục 4.1) và ảnh ghi lại trên Linux.
- **Test viết trước:** test JVM mọi module trên khung rỗng: 54 đỏ, đúng bằng số test mới. File test không đổi sau commit test. Có code: 1377 test của `:feature:editor`, 0 lỗi.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 4 ghi chú (báo cáo phiên, mục Cần người kiểm tra).
- **Kết quả CI:** `scripts/check.sh` trên `55ecd9e`: QUA, 5178 test, 0 lỗi, 287 ảnh. `pr-check` 53146207505 xanh, một vòng. `main-guard`: 53148672531 xanh.
- **Ảnh:** lệnh ghi ảnh chỉ đổi đúng bốn ảnh của mục 3.2. `design-compare`: sáng 3,4%, tối 9,2%; phần lệch gần như đều ngoài dải khung.
- **Lệch so với plan:** Không có.
- **Cần người xem:** độ mượt khi vẽ, cuộn dải và nhịp phát trên máy thật (dòng cuối bảng mục 4).
