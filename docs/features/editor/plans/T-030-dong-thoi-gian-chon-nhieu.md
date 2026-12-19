---
ticket: T-030
title: Dòng thời gian: khung, chọn nhiều, chép và dán dải
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 17.6M        # trung vị cỡ M của scripts/token-usage.py estimate (26 task)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-030: DÒNG THỜI GIAN: KHUNG, CHỌN NHIỀU, CHÉP VÀ DÁN DẢI

## 1. Tóm tắt

Nút thêm khung, nút nhân bản của dòng thời gian và chế độ chọn nhiều khung (nhấn giữ một khung, kéo dọc dải để chọn cả dải, thanh "4 frames selected" với đóng, chép, nhân bản, giữ khung, xóa) chạy thật; chép một dải rồi dán chèn cả dải sau khung hiện tại. Mỗi thao tác đổi danh sách khung là một bước hoàn tác của cả dự án (`FramesStep`, cùng kiểu `AddLayerStep` của T-027), danh sách khung được ghi vào `project.json` trong vòng tự lưu sau các ô. Kiểm chứng bằng unit test của các hàm thuần và ViewModel, test giao diện Robolectric cho cử chỉ nhấn giữ rồi kéo (có tự cuộn ở mép dải, đã chạy thử ở mục 4.1), screenshot test cùng tên ảnh thiết kế `timeline-multiselect`.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-9 | Khi bấm thêm khung thì khung trống mới được thêm sau khung hiện tại và thành khung hiện tại; không có giới hạn số khung. | Nút "Add frame" (ô viền đứt cuối dải) chèn `Frame(FrameId.random())` ngay sau khung hiện tại, mở khung mới. Không có trần trong code; test thêm 300 khung. Khung trống không có tệp ô nào (ô trống như khung đầu của dự án mới). |
| KB-9 | Khi chạm một khung nhỏ thì khung đó thành khung hiện tại, viền nổi bật, canvas đổi theo. | Đã có từ T-018 (`onFrameClick`); giữ nguyên ở chế độ thường. Ở chế độ chọn nhiều, chạm một khung bật hay tắt dấu chọn của nó, không đổi khung hiện tại: spec, câu hỏi 9 đã trả lời "Chạm từng khung vẫn chọn thêm hay bỏ từng khung". |
| KB-9 | Khi nhấn giữ một khung thì vào chế độ chọn nhiều: thanh "4 frames selected" (theo số khung chọn) với đóng, chép, nhân bản, giữ khung, xóa; khung được chọn có dấu chọn. | Thanh chọn thay hàng nút của dòng thời gian (như thiết kế: `SelectionBar` ở chỗ hàng nút). Chữ đếm dùng `plurals`. Dấu chọn: viền 2 dp màu `secondary` và vòng 16 dp màu `secondary` có dấu `check` 12 dp ở góc trên phải (số liệu `design/context/EditorScreen_timeline-multiselect_light.md`). Nút giữ khung (`timer`) có trên thanh nhưng mở bảng "Hold frame" là việc của T-031: ở T-030 nó gọi `onComingSoon` như mọi nút chưa làm. Dòng phụ của tiêu đề thành "Frames 3 to 6 selected" khi các khung chọn liền nhau (như thiết kế), "4 frames selected" khi không liền nhau (câu hỏi 4). |
| KB-9 | Khi muốn nhân bản 10 khung liền nhau thì người dùng làm được trong tối đa 3 thao tác: nhấn giữ khung đầu rồi kéo dọc dải để chọn cả dải, rồi bấm nhân bản. | Nhấn giữ rồi kéo không nhấc ngón là một cử chỉ: chọn mọi khung từ khung nhấn giữ tới khung dưới ngón. Dải chỉ hiện 8 khung ở khung chuẩn 411 dp, nên ngón ở gần mép dải thì dải tự cuộn (đã chạy thử, mục 4.1). Nhân bản chèn bản sao của cả dải ngay sau khung cuối của dải, đúng thứ tự, đủ mọi layer. Thao tác: (1) nhấn giữ, (2) kéo, (3) bấm nhân bản. |
| KB-9 | Khi chép một dải khung rồi dán thì cả dải được chèn sau khung hiện tại, đúng thứ tự, đủ mọi layer. | "Chép" (`content_copy`) giữ bản sao byte PNG của mọi ô của các khung chọn trong bộ nhớ của ViewModel (không qua clipboard hệ thống, không ghi đĩa) và đóng chế độ chọn. Thiết kế không có nút dán: plan thêm nút "Paste frames" (`content_paste`) vào hàng nút thường, cạnh nút nhân bản, chỉ hiện khi đã chép (câu hỏi 1). Dán chèn bản sao (mã khung mới) sau khung hiện tại; khung hiện tại thành khung đầu của dải dán. Bản đã chép không đổi khi khung gốc bị vẽ thêm hay bị xóa sau đó; mất khi rời màn vẽ (câu hỏi 2). |
| KB-9 | Khi xóa khung thì có thể lấy lại bằng hoàn tác. | Xóa trên thanh chọn bỏ các khung chọn khỏi `project.frames` trong một bước hoàn tác; hoàn tác đưa chúng về đúng chỗ cũ. Tệp ô của khung bị xóa không bị xóa khỏi đĩa (cần cho hoàn tác sau khi đã lưu; `DefaultProjectRepository` không dọn tệp không còn được tham chiếu, sao lưu và nhân bản dự án chỉ chép tệp được tham chiếu). Không xóa được mọi khung: nút xóa mờ khi mọi khung đang được chọn (câu hỏi 5). |
| KB-9 (T-031) | Giữ khung, bảng "Frame rate", bảng "Hold frame" | Ngoài phạm vi; ticket T-031. Nút `timer` của thanh chọn và chip tốc độ vẫn gọi `onComingSoon`. |
| KB-11 | Hoàn tác thêm hay xóa khung | Thêm, nhân bản, dán, xóa khung: mỗi lần một bước của cả dự án (`frameId = null`). Hoàn tác, làm lại đổi `project.frames` và mở khung hợp lệ gần nhất (mục 3.1). |

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_timeline-multiselect_light.png`, `EditorScreen_timeline-multiselect_dark.png`; số liệu ở `design/context/EditorScreen_timeline-multiselect_light.md`, `..._dark.md`. Ảnh thiết kế vẽ dải có ảnh trong khung nhỏ (quả bóng): hình trong khung nhỏ là T-059, nên screenshot test của T-030 chỉ có màu nền giấy trong khung, như mọi ảnh chuẩn khác của editor.

ADR liên quan: ADR-0001 (module), ADR-0019 (log), ADR-0020 (thiết kế, screenshot cùng tên), ADR-0029, ADR-0031 (test có sẵn).

## 3. Giải pháp

### 3.1. Cách làm

Làm theo mẫu của T-027 (`AddLayerStep`, `layersStale`, `saveLayersOf`) cho phần hoàn tác và lưu, và mẫu `TimelineControls`, `TimelineFrames` có sẵn của `EditorTimeline.kt` cho giao diện.

**Hàm thuần** (`drawing/TimelineEdits.kt`, không phụ thuộc Android, test bằng JUnit thường):

- `insertBlank(frames, currentIndex, newId): List<Frame>`: khung mới ở `currentIndex + 1`.
- `insertCopies(frames, afterIndex, copies: List<Frame>): List<Frame>`: chèn sau `afterIndex`, giữ thứ tự.
- `removeFrames(frames, ids: Set<FrameId>): List<Frame>`: bỏ các khung; trả danh sách cũ khi `ids` chứa mọi khung (không bao giờ còn 0 khung).
- `copyOf(frame, newId)`: giữ `hold` và `cameraKey` của khung gốc, mã mới.
- `rangeBetween(anchor, index): IntRange` và `selectionLabel(indexes: Set<Int>): FrameSelectionLabel` (`Range(first, last)` khi liền nhau, `Count(n)` khi không).
- `indexAfterRemove(frames, removed, oldCurrentId): Int`: khung đang mở không bị xóa thì vẫn là khung hiện tại (chỉ số mới của nó); bị xóa thì khung hiện tại là khung còn lại ngay trước khung chọn đầu tiên, hoặc khung đầu khi không có khung trước. Test `TimelineEditsTest.indexAfterRemove_currentKept_movesIndex`, `indexAfterRemove_currentRemoved_takesFrameBefore`, `indexAfterRemove_firstRemoved_takesFirst`.

**Bước hoàn tác** (`drawing/FramesStep.kt`): `FramesStep(before: List<Frame>, after: List<Frame>, currentBefore: FrameId, currentAfter: FrameId, label)` với `frameId = null`, `undo`, `redo` trả `true`, `projectAfter` trả `project.copy(frames = if (undo) before else after)`. Nhãn log: `frames_add`, `frames_duplicate`, `frames_paste`, `frames_delete`. `applyProjectStep` của `EditorViewModel` được mở rộng: với `FramesStep`, sau khi đổi project thì mở `currentBefore` (hoàn tác) hay `currentAfter` (làm lại) qua `goToFrame`, và đặt `framesStale = true`. Bước nét vẽ của một khung đã bị xóa không thể nằm trên bước xóa trong ngăn hoàn tác (ngăn là LIFO: hoàn tác xóa trước, khung về rồi mới tới nét), nên `frameFor` không cần đổi; test `EditorFramesTest.undoStrokeAfterUndoDelete_drawsOnRestoredFrame` khóa điều này.

**Trạng thái** (`EditorUiState.Ready`): thêm `frameSelection: FrameSelection?` (`ids: Set<FrameId>`, `anchor: FrameId`), `copiedFrames: Int` (số khung đã chép, 0 khi chưa chép; nút dán hiện khi > 0). Vào chế độ chọn nhiều thì vùng chọn trên canvas (T-062) kết thúc như khi đổi khung (`selection = null`, vẽ ở chỗ đang đứng). Chế độ chọn nhiều không vào `SavedStateHandle` (mất khi xoay máy; câu hỏi 6).

**ViewModel** (`EditorViewModel`), hành động là hàm thường, chạy trên luồng chính, thứ tự với các bước khác qua `historyJob` như `onUndo`:

- `onAddFrame()`: `insertBlank`, bước `frames_add`, mở khung mới.
- `onDuplicateFrame()` (nút nhân bản của hàng nút thường, hiện đang gọi `onComingSoon`): nhân bản khung hiện tại, bản sao ngay sau, thành khung hiện tại.
- `onFrameLongPress(index)`, `onFrameRangeSelect(anchor, index)`, `onFrameToggle(index)` (chạm ở chế độ chọn; bỏ dấu khung chọn cuối cùng thì đóng chế độ), `onFrameSelectionClose()`.
- `onFramesDuplicate()`, `onFramesCopy()`, `onFramesPaste()`, `onFramesDelete()`.
- Nhân bản và dán cần byte PNG của các ô gốc: lấy theo thứ tự: khung đang mở và khung trong `unpackedFrames` qua `repository.packEdited(frame)` (ý bên dưới), chờ `packJobs` đang chạy, rồi `editedCells[frameId]` (chưa ghi), rồi tệp trên đĩa qua hàm mới `EditorRepository.readCells(project, frameIds, edited)`. Ô của bản sao đi vào `editedCells[newId]`, nên vòng tự lưu kế tiếp ghi chúng bằng `saveCells` có sẵn (ô trước, `project.json` sau, như `ProjectStore` yêu cầu). Đọc lỗi (`IOException`, ô không giải mã được) thì không đổi gì, `EditorEffect` báo "Couldn't copy the frames." (chuỗi mới), log `Frames: COPY_FAILED`.
- Mọi thao tác khung (và hoàn tác, làm lại của chúng) mở khung đích qua `goToFrame`, nên onion skin của khung mở được vẽ lại theo các khung kề mới (`loadOnion`), cả khi khung đích trùng khung đang mở (ví dụ hoàn tác một lần xóa không chứa khung đang mở). Test `EditorFramesTest.deleteNeighbour_reloadsOnion`: onion bật 1 trước 1 sau, 4 khung, mở khung chỉ số 2, xóa khung chỉ số 1 bằng chọn nhiều: khung mở vẫn là khung 2 cũ (nay chỉ số 1), `loadOnionSkin` được gọi lại với khung trước là khung 0 cũ (chỉ số 0).
- Byte của khung đang mở và của khung trong `unpackedFrames` lấy bằng `repository.packEdited(frame)` (không đụng dấu `edited` của ô, nên vòng lưu sau vẫn ghi nét đó); lỗi thì không đổi gì, `COPY_FAILED`. Test `EditorFramesTest.duplicate_packFails_strokesStillSavedLater`: `packEdited` ném lỗi: không có bản sao, vòng lưu sau vẫn gọi `saveCells` với nét của khung đang mở.
- Thao tác khung có phần chờ (nhân bản, dán) chạy trong `historyJob` như hoàn tác; danh sách khung và khung đích tính lúc áp (sau phần chờ), không lúc bấm; `historyGeneration` đổi (mở lại dự án) thì bỏ thao tác. Back, Export và lúc ra nền chờ `historyJob` xong rồi mới `requestSave`. Test `duplicateThenBack_savesCopiesBeforeLeave` (nhân bản rồi Back ngay: `saveCells` có ô của bản sao và `saveFrames` có danh sách mới trước khi rời màn), `openAgain_duringDuplicate_dropsIt` (`readCells` treo, mở lại dự án, thả `readCells`: `frames` không đổi).
- Vòng lưu: kết quả `saveFramesOf` gộp vào `layersOk` của `saveRound` (lỗi ghi khung là vòng lưu lỗi, Back giữ lại như lỗi layer); `framesStale` tính vào `unsaved` của `updateSaveStatus`; nhánh `FramesStep` của `applyProjectStep` không gọi `applyLayers` (không đặt `layersStale`). Test `addFrame_saveFramesFails_backStays_thenLeaves` (`saveFrames` trả `FAILED`: Back không rời màn, trạng thái `FAILED`; lần sau `SAVED`: Back rời màn), `undoDelete_doesNotSaveLayers` (hoàn tác xóa, một vòng lưu: `saveLayers` không được gọi, `saveFrames` 1 lần).
- Dải cuộn tới `frameIndex` (`listState.scrollToItem`) khi khung hiện tại không nằm trong `visibleItemsInfo` sau thao tác khung (`LaunchedEffect(state.frameIndex, frames.size)`). Test `EditorTimelineSelectionTest.addFrame_atLastVisible_stripShowsCurrent`: 8 khung hiện, khung hiện tại là khung cuối đang hiện, thêm khung: thẻ `frame(8)` hiện trong dải.
- Chỉ số dưới ngón tính theo px: lề 12 dp, khoảng cách 6 dp, mép tự cuộn 24 dp, bước tự cuộn 12 dp đều đổi bằng `toPx()` trong `pointerInput` (test tạm của mục 4.1 dùng `dp.value * 3`, chỉ đúng ở xxhdpi). Vùng của khung `i` là `[offset, offset + size + khoảng cách)`. Test `EditorTimelineSelectionTest.longPress_nearLeftEdgeOfFrame3_selectsFrame3`: nhấn giữ cách mép trái khung 3 khoảng 4 dp gọi `onFrameLongPress(3)`.
- Đoạn cử chỉ đã qua chạy thử (nhánh `trial/T-030-chon-dai` không được đẩy, nên chép ở đây làm điểm xuất phát; phiên đổi số sang `toPx()` như trên và gọi callback của màn thay cho biến cục bộ):

```kotlin
awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    val slop = viewConfiguration.touchSlop
    val longPress = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.first { it.id == down.id }
            if (!change.pressed) return@withTimeoutOrNull false
            if (abs(change.position.x - down.position.x) > slop) return@withTimeoutOrNull false
        }
        @Suppress("UNREACHABLE_CODE")
        false
    }
    if (longPress != null) return@awaitEachGesture // a tap or a scroll: left to the row and the frame
    val start = indexAt(down.position.x) ?: return@awaitEachGesture
    anchor = start; range = start..start; fingerX = down.position.x
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        change.consume()
        if (!change.pressed) break
        fingerX = change.position.x
        indexAt(change.position.x)?.let { range = minOf(anchor, it)..maxOf(anchor, it) }
    }
    fingerX = null
}
// Auto scroll while the finger is held near an edge.
LaunchedEffect(fingerX != null) {
    while (fingerX != null) {
        withFrameNanos { }
        val x = fingerX ?: break
        val delta = when { x > widthPx - edge -> step; x < edge -> -step; else -> 0f }
        if (delta != 0f) state.scrollBy(delta)
        indexAt(x)?.let { if (anchor >= 0) range = minOf(anchor, it)..maxOf(anchor, it) }
    }
}
```

- Nhân bản 10 khung × 5 layer giữ trong bộ nhớ tối đa 50 PNG đã nén (không giải nén ảnh), nên không dùng thêm bitmap.

**Lưu** (vòng `saveRound`): cờ `framesStale` và hàm `saveFramesOf` theo đúng mẫu `saveLayersOf` (ghi sau ô và layer, trước onion skin, lỗi thì giữ cờ để vòng sau ghi lại, `GONE` như layer). Hàm mới `EditorRepository.saveFrames(id, frames): SaveOutcome` của `DefaultEditorRepository` đọc bản trên đĩa rồi `projects.save(stored.copy(frames = frames))`, như `saveLayers`. Mỗi thao tác khung gọi `markUnsaved()` để hẹn vòng lưu.

**Giao diện** (`EditorTimeline.kt`, tệp mới `EditorTimelineSelection.kt`):

- Hàng nút thường: nút nhân bản gọi `onDuplicateFrame`; thêm nút "Paste frames" (`ic_editor_content_paste`) bên trái nút nhân bản khi `copiedFrames > 0`. Ô "Add frame" gọi `onAddFrame`.
- Khi `frameSelection != null`, `TimelineSelectionBar` thay `TimelineControls` (cùng cao 52 dp, cuộn ngang khi chật như hàng nút; ở bố cục một hàng cũng thay ở chỗ `OneRowControlsWidth`): nút đóng (`ic_editor_close`), chữ đếm `titleSmall`, khoảng trống co giãn, chép (`ic_editor_content_copy`), nhân bản (`ic_editor_library_add`), giữ khung (`ic_editor_timer`, mới, gọi `onComingSoon`), xóa (`ic_editor_delete`, mờ khi mọi khung được chọn). Mỗi nút 48 dp, cách nhau 4 dp (`Spacing.xs`), lề ngang 8 dp (`Spacing.sm`), theo số liệu thiết kế.
- Khung được chọn: viền 2 dp `colorScheme.secondary`, vòng 16 dp `secondary` ở cách mép trên 3 dp, mép phải 3 dp, dấu `ic_editor_check` (mới) 12 dp màu `onSecondary`. Khung hiện tại ở chế độ chọn nhiều giữ viền `primary` khi không được chọn.
- Cử chỉ (đã chạy thử): `Modifier.pointerInput` đặt trên `Box` bọc `LazyRow` của dải (không đặt trên từng khung, vì khung nhấn giữ có thể cuộn ra khỏi dải và bị bỏ khỏi cây giao diện giữa cử chỉ). Trong `awaitEachGesture`: `awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)`; chờ `viewConfiguration.longPressTimeoutMillis` bằng `withTimeoutOrNull`, nếu ngón nhấc hay đi quá `touchSlop` trước đó thì bỏ (chạm thường và vuốt cuộn vẫn tới `LazyRow` và `selectable` của khung). Hết thời gian chờ thì gọi `onFrameLongPress(index dưới ngón)`, rồi mỗi sự kiện ở lượt `Initial` được `consume()` (dải không cuộn theo ngón, khung không nhận chạm khi nhấc) và gọi `onFrameRangeSelect(anchor, index dưới ngón)`. Chỉ số dưới ngón tính từ `listState.layoutInfo.visibleItemsInfo` (vị trí x trừ lề 12 dp). Tự cuộn: một `LaunchedEffect` chạy khi ngón đang giữ, mỗi khung hình (`withFrameNanos`) `listState.scrollBy(±12 dp đổi px)` khi ngón cách mép dải dưới 24 dp, rồi tính lại chỉ số dưới ngón. Chạm giữ khi đã ở chế độ chọn nhiều thì bắt đầu dải mới từ khung đó (thay dải cũ).
- `EditorScreen.kt`: nối các callback mới vào `EditorTimeline`; dòng phụ của tiêu đề dùng `selectionLabel` khi có `frameSelection`, thay chữ trạng thái lưu; Back của hệ thống khi đang chọn nhiều đóng chế độ chọn (không rời màn vẽ), như bảng đang mở.
- Chạy thử trước khi duyệt (mục 4.1): nhánh cục bộ `trial/T-030-chon-dai`, commit `a2990a2` (test tạm `TrialRangeSelectTest` của cử chỉ nhấn giữ, kéo, tự cuộn) và `39e02f8` (sửa thứ tự import, bản nháp `app/src/deviceScenarios/T-030-dong-thoi-gian.txt`). Chỉ phần cử chỉ và tệp kịch bản được chạy thử; phần ViewModel, lưu và hoàn tác chưa chạy thử (cùng mẫu với `AddLayerStep`, `saveLayersOf` đã có). Phiên không lấy code của nhánh này: test tạm dựng một dải giả trong test, không phải `EditorTimeline`.
- Log (`AppLogger`, thẻ `Editor`): `Frames: add count=<n>`, `Frames: duplicate count=<k>`, `Frames: copy count=<k>`, `Frames: paste count=<k>`, `Frames: delete count=<k>`, `Frames: select on|off`, `Save: frames ok|FRAMES_<outcome>`; chỉ số đếm, không mã khung, không tên dự án.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/TimelineEdits.kt` | Các hàm thuần của mục 3.1 và `FrameSelectionLabel` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FramesStep.kt` | Bước hoàn tác của cả dự án đổi `project.frames` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimelineSelection.kt` | `TimelineSelectionBar`, dấu chọn của khung, `Modifier.frameRangeGesture` (nhấn giữ, kéo, tự cuộn) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimeline.kt` | Nút thêm, nhân bản, dán chạy thật; thanh chọn thay hàng nút khi chọn nhiều; dấu chọn trên khung; tham số callback mới |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `FrameSelection`, `frameSelection`, `copiedFrames`; hiệu ứng báo chép lỗi |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Các hàm của mục 3.1, `framesStale`, `saveFramesOf`, `applyProjectStep` cho `FramesStep`, bản đã chép trong bộ nhớ |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối callback, dòng phụ tiêu đề khi chọn nhiều, Back đóng chế độ chọn, thẻ test mới trong `EditorTestTags` (`FRAME_SELECTION_BAR` = `editor_frames_bar`, `FRAMES_CLOSE` = `editor_frames_close`, `FRAMES_COPY` = `editor_frames_copy`, `FRAMES_DUPLICATE` = `editor_frames_duplicate`, `FRAMES_HOLD` = `editor_frames_hold`, `FRAMES_DELETE` = `editor_frames_delete`, `PASTE_FRAMES` = `editor_paste_frames`, `FRAMES_STRIP` = `editor_frames_strip`, `frameCheck(index)` = `editor_frames_check_<i>`; không thẻ nào bắt đầu bằng `editor_frame_`, để không lẫn với `frame(index)`) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `saveFrames(id, frames)`, `readCells(project, frameIds, edited)` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài đặt hai hàm trên, theo mẫu `saveLayers` và `loadFrame` |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_timer.xml` | Biểu tượng `timer` (Material Symbols Rounded, như các biểu tượng có sẵn) |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_check.xml` | Biểu tượng `check` |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_content_paste.xml` | Biểu tượng `content_paste` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | `editor_frames_selected` (plurals: "%1$d frame selected", "%1$d frames selected"), `editor_frames_range_selected` ("Frames %1$d to %2$d selected"), `editor_frames_close` ("Close selection"), `editor_frames_copy` ("Copy frames"), `editor_frames_duplicate` ("Duplicate frames"), `editor_frames_hold` ("Hold frame"), `editor_frames_delete` ("Delete frames"), `editor_paste_frames` ("Paste frames"), `editor_frame_selected` ("Selected"), `editor_frames_copy_failed` ("Couldn't copy the frames.") |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Bản tiếng Việt: `<plurals name="editor_frames_selected">` ("Đã chọn %1$d khung" cho `one` và `other`), "Đã chọn khung %1$d đến %2$d", "Đóng chọn", "Chép khung", "Nhân bản các khung", "Giữ khung", "Xóa các khung", "Dán khung", "Đã chọn", "Không chép được các khung." |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/TimelineEditsTest.kt` | Unit test các hàm thuần |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FramesStepTest.kt` | Unit test `projectAfter` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorFramesTest.kt` | Unit test ViewModel: thêm, nhân bản, chép, dán, xóa, chọn, hoàn tác, lưu, log |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorTimelineSelectionTest.kt` | Test giao diện Robolectric: cử chỉ nhấn giữ, kéo, tự cuộn, thanh chọn, chữ, màu dấu chọn |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository`: `saveFrames` (ghi lại danh sách, đặt được kết quả), `readCells` (trả ô đặt sẵn, ném được `IOException`) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Test `saveFrames`, `readCells` với kho tệp thật trong thư mục tạm của test |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Viết lại `notBuiltControls_callComingSoon` theo mục 3.5 |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | `back_closesFrameSelectionFirst`, `longPressDrag_duplicate_doublesFrames` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | `timelineMultiselect_light`, `timelineMultiselect_dark`, `timelineMultiselect_small` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_timeline-multiselect_light.png` | Ảnh chuẩn mới, cùng tên ảnh thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_timeline-multiselect_dark.png` | Ảnh chuẩn mới, cùng tên ảnh thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_timeline-multiselect_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Tạo | `app/src/deviceScenarios/T-030-dong-thoi-gian.txt` | Kịch bản emulator: thêm khung, nhân bản khung hiện tại, hoàn tác, làm lại (các bước ở mục 4; tệp riêng, không nối vào `T-025-hinh-va-chu.txt`, bài học L-026) |

Ảnh chuẩn có sẵn: không ảnh nào phải ghi lại. Hàng nút thường chỉ đổi khi đã chép (nút dán), các ảnh có sẵn chưa chép gì; ô thêm khung và nút nhân bản giữ nguyên hình. Phiên ghi ảnh bằng lệnh của `CLAUDE.md` (mục Lệnh) rồi chỉ giữ ba ảnh mới ở trên, trả mọi ảnh khác bằng `git checkout -- <ảnh>`.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có. Màn vẽ đã có; dòng thời gian là phần của nó.
- Quảng cáo: Không chạm. Thanh chọn nằm trong dòng thời gian, không cạnh vị trí quảng cáo nào (`editor_top_native` của thiết kế chưa có trên màn vẽ).
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- Dữ liệu: `project.json` không đổi định dạng: chỉ ghi lại trường `frames` có sẵn qua `ProjectRepository.save`; ô của khung mới là tệp `Cell` có sẵn qua `saveCells`.
- **Quyền truy cập:** Không thêm. Bản đã chép nằm trong bộ nhớ của ViewModel, không dùng `ClipboardManager`.
- **Thư viện và SDK:** Không thêm. `awaitEachGesture`, `awaitFirstDown`, `PointerEventPass`, `scrollBy`, `LazyListState.layoutInfo` thuộc `androidx.compose.foundation` và `androidx.compose.ui`, đã trên classpath biên dịch của `:feature:editor` (phần chạy thử của mục 4.1 biên dịch và chạy với chúng).

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** cử chỉ trên `Box` bọc `LazyRow` ở lượt `Initial` có thể tranh với `selectable` của khung hay với cuộn của `LazyRow` trên máy thật theo cách Robolectric không thấy (ví dụ dải cuộn một đoạn trước khi hết thời gian nhấn giữ).
- **Điều kiện chuyển:** test `EditorTimelineSelectionTest.swipe_scrollsStrip_withoutSelecting` hay `longPressDrag_selectsTenFrames_withAutoScroll` vẫn thất bại vì cùng một lỗi sau 2 lần sửa.
- **Cách làm thay:** khóa cuộn của dải khi đang chọn (`LazyRow(userScrollEnabled = frameSelection == null && !holding)`) và đặt `detectDragGesturesAfterLongPress` trên `Box` bọc; tự cuộn giữ nguyên. Cùng tệp `EditorTimelineSelection.kt`, `EditorTimeline.kt` (dự phòng). Tiêu chí và test ở mục 4 giữ nguyên.

### 3.5. Hành vi đã có bị đổi

`python3 scripts/existing-tests.py` trên plan này: 1168 test có sẵn dùng tên hay thẻ của các file plan sửa, 52 ở nhóm "Cần xem trước"; nhóm "Nên xem" (186 test) cũng đã xem lướt theo tên, không thấy test nào khẳng định hành vi của nút thêm khung, nhân bản hay danh sách khung ngoài các test ghi trong bảng dưới. Gần như mọi test đó chỉ dùng `EditorTestTags` (đo bảng, thanh công cụ) hay `loadFrame`, `loadOnionSkin` của repository, mà plan không đổi; các test đụng tới dòng thời gian (`EditorScreenTest.everyControl_reachable`, `canvasRatio_kept`, `EditorSelectionBarTest.bar_onlyWithSelection_matchesDesign`, `small_barBesideToolbar_whole`, `EditorMoreMenuTest.symmetryChip_designTextAndPlace_tapTurnsOff`) đo `TIMELINE` khi không chọn nhiều và chưa chép: hàng nút và chiều cao dòng thời gian không đổi trong trạng thái đó, nên giữ. Hành vi đổi:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Ô "Add frame" và nút nhân bản của dòng thời gian gọi `onComingSoon` (hiện "Coming soon") | Ô thêm gọi `onAddFrame`, nút nhân bản gọi `onDuplicateFrame` | `EditorScreenTest.notBuiltControls_callComingSoon` (dòng 508 tới 545): danh sách `notBuilt = [PLAY, FPS, DUPLICATE, ADD_FRAME]`, `assertEquals(4, notBuilt.size)`, sau mỗi nút `comingSoonCalls == index + 1`; rồi vẫn 4 sau `ONION`, `MORE`, `COLOR`, `SIZE`, `OPACITY` và sau công cụ cọ. Ngoài ra `EditorScreenTest.everyControl_reachable` đo cỡ 48 dp và chỗ của `ADD_FRAME`; `EditorRouteTest.comingSoon_showsMessage` dùng nút phát | Viết lại tại chỗ `notBuiltControls_callComingSoon` (ADR-0031, cùng ý định: mọi nút chưa làm gọi `onComingSoon`, nút đã làm thì không): `val notBuilt = listOf(EditorTestTags.PLAY, EditorTestTags.FPS)`, `assertEquals(2, notBuilt.size)`, sau mỗi nút `assertEquals("calls after $tag", index + 1, comingSoonCalls)`; rồi `assertEquals("calls after $tag", 2, comingSoonCalls)` sau `ONION`, `MORE`, `COLOR`, `SIZE`, `OPACITY`, và `assertEquals(2, comingSoonCalls)` sau công cụ cọ; các câu còn lại (`toolAgain`, `tools`, `frames`, `backClicks`) giữ. Phần `ADD_FRAME`, `DUPLICATE` chuyển sang test mới `EditorTimelineSelectionTest.addAndDuplicate_callTheirCallbacks_notComingSoon`: chạm `ADD_FRAME` gọi `onAddFrame` đúng 1 lần, chạm `DUPLICATE` gọi `onDuplicateFrame` đúng 1 lần, `onComingSoon` 0 lần. `everyControl_reachable` giữ |
| `applyProjectStep` chỉ biết `AddLayerStep` (chọn layer sau khi đổi) | Với `FramesStep` còn đổi khung đang mở và đặt `framesStale` | `EditorLayersTest` (hoàn tác, làm lại thêm layer) | Giữ: nhánh của `AddLayerStep` không đổi |
| Vòng tự lưu ghi ô, layer, onion skin | Ghi thêm danh sách khung sau layer, trước onion skin | `EditorAutosaveTest`, `EditorOnionTest` (thứ tự và số lần ghi) | Giữ: khi không có thao tác khung thì `saveFrames` không được gọi (`framesStale` false), nên số lần gọi các hàm khác không đổi. Không thêm khẳng định `fake.savedFrames.isEmpty()` vào test có sẵn: đối chứng `EditorFramesTest.noFrameChange_doesNotSaveFrames` đã đủ |
| `FakeEditorRepository.loadFrame` và `contentOf` không dựng `frameId` theo khung của project truyền vào; `pack`, `packEdited` trả cùng byte mọi lần | `loadFrame(project, frameIndex, …)` dựng `FrameContent.frameId = project.frames[frameIndex].id` và lưu nội dung theo mã đó; `pack`, `packEdited` trả byte riêng cho mỗi lần gọi (bộ đếm ghi vào byte), để test so byte của bản sao với đúng lần đóng gói | Mọi test dùng `FakeEditorRepository` | Giữ: test có sẵn không so byte của `pack` giữa hai lần gọi (phiên kiểm bằng `grep -n "pack" feature/editor/src/test` trước khi đổi; test nào so thì đổi câu đó sang so `===` với byte của chính lần gọi, ghi ở mục 10). Phần sửa `Fakes.kt` vào commit test của bước 3 |
| `EditorRepository` có 1 cài đặt giả (`Fakes.kt`) | Thêm hai hàm vào interface | Mọi test dùng `FakeEditorRepository` | Giữ: hai hàm mới có cài đặt mặc định trong bản giả, không đổi hành vi cũ |

Hành vi không đổi: chạm khung ở chế độ thường (`onFrameClick`), onion chip, bảng layer, thanh vùng chọn của canvas (T-062).

## 4. Kiểm thử

Mọi test dưới đây viết trước code (bước 3 của `auto-run.md`) và chạy được bằng `scripts/check.sh`.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-9, thêm khung sau khung hiện tại | Unit test | `TimelineEditsTest.insertBlank_putsNewFrameAfterCurrent` (3 khung A B C, hiện tại 1, mã N: kết quả A B N C); `insertBlank_atLastFrame_appends` |
| KB-9, khung mới thành khung hiện tại | Unit test | `EditorFramesTest.addFrame_insertsAfterCurrent_andOpensIt`: dự án 3 khung, mở khung 2 (chỉ số 1), `onAddFrame()`: `frames.size == 4`, `frameIndex == 2`, `frames[2].id` khác mọi mã cũ, `repository.loadFrame` được gọi với chỉ số 2, `KEY_FRAME` của `SavedStateHandle` là mã mới |
| KB-9, không giới hạn số khung | Unit test | `EditorFramesTest.addFrame_300Times_hasNoLimit`: 300 lần `onAddFrame()`, `frames.size == 301` |
| KB-9, chạm khung nhỏ (đã có) | Compose UI test | Test có sẵn của `onFrameClick` giữ nguyên; thêm `EditorTimelineSelectionTest.tapInSelection_togglesCheck_notCurrent`: ở chế độ chọn, chạm khung 5 gọi `onFrameToggle(5)`, không gọi `onFrameClick` |
| KB-9, nhấn giữ vào chế độ chọn | Compose UI test | `EditorTimelineSelectionTest.longPress_callsOnFrameLongPress`: `performTouchInput { down(tâm khung 2); advanceEventTime(longPressTimeoutMillis + 100); up() }` gọi `onFrameLongPress(2)` đúng 1 lần và không gọi `onFrameClick` |
| KB-9, nhấn giữ vào chế độ chọn (ViewModel) | Unit test | `EditorFramesTest.longPress_entersSelection_withThatFrame`: `frameSelection.ids == {mã khung 2}`, log có `Frames: select on`; `onFrameSelectionClose()` đặt `frameSelection = null`; `toggleLastOff_closesSelection` |
| KB-9, thanh "4 frames selected" với đủ nút | Compose UI test | `EditorTimelineSelectionTest.selectionBar_showsCountAndButtons`: `frameSelection` 4 khung: chữ "4 frames selected"; có các nút mang mô tả "Close selection", "Copy frames", "Duplicate frames", "Hold frame", "Delete frames"; không có thẻ `ONION`, `PLAY` (hàng nút thường bị thay); `selectionBar_oneFrame_saysFrame` ("1 frame selected") |
| KB-9, dấu chọn trên khung chọn | Compose UI test | `EditorTimelineSelectionTest.selectedFrame_hasCheck_inSecondary`: khung 2..5 có thẻ `frameCheck(i)`, khung 0, 1, 6 không; màu điểm ảnh ở tâm vòng dấu chọn (vẽ `decorView` vào `Bitmap`, đọc `getPixel` tại tâm `frameCheck(2)` lệch 1 dp khỏi nét chữ check sang trái trên) bằng `colorScheme.secondary` sai số 2 mỗi kênh |
| KB-9, dòng phụ "Frames 3 to 6 selected" | Unit test, Compose UI test | `TimelineEditsTest.selectionLabel_contiguous_isRange` ({2,3,4,5} → `Range(3, 6)`), `selectionLabel_gaps_isCount` ({1,3} → `Count(2)`); `EditorTimelineSelectionTest.title_showsRangeSubtitle` (chữ "Frames 3 to 6 selected") |
| KB-9, nhân bản 10 khung trong 3 thao tác: cử chỉ chọn dải | Compose UI test | `EditorTimelineSelectionTest.longPressDrag_selectsTenFrames_withAutoScroll`: dự án 20 khung tỷ lệ 9:16 ở khung `w411dp-h891dp-xxhdpi` (8 khung hiện), `mainClock.autoAdvance = false`, `down(tâm khung 0)`, `advanceEventTime(longPressTimeoutMillis + 100)`, `moveTo(mép phải dải − 10 dp)`, 60 lần `mainClock.advanceTimeBy(16)` mỗi lần một `moveTo` lệch 1 px, `up()`: lần gọi `onFrameRangeSelect` cuối có `anchor == 0` và `index >= 9`; `onFrameClick` không được gọi. Màn hình dùng `uiState` do test giữ (`mutableStateOf`) và cập nhật trong callback, như test của bảng layer |
| KB-9, chạm và vuốt vẫn như cũ | Compose UI test | `EditorTimelineSelectionTest.swipe_scrollsStrip_withoutSelecting`: vuốt trái trên dải 20 khung: `firstVisibleItemIndex > 0` (đọc qua thẻ `FRAMES` bằng `SemanticsProperties.HorizontalScrollAxisRange` > 0), không gọi `onFrameLongPress`; `tap_isFrameClick_notSelection` |
| KB-9, nhân bản 10 khung trong 3 thao tác: nhân bản | Unit test | `EditorFramesTest.duplicateRange_insertsCopiesAfterRange_inOrder_allLayers`: 12 khung × 3 layer, ô đặt sẵn trong `FakeEditorRepository` với byte khác nhau theo (khung, layer); `onFrameLongPress(0)`, `onFrameRangeSelect(0, 9)`, `onFramesDuplicate()`: `frames.size == 22`; `frames[10..19]` là mã mới, `frames[20..21]` là khung 10, 11 cũ; sau `advanceUntilIdle()` và một vòng lưu, `saveCells` nhận cho mỗi bản sao `i` đúng byte của khung `i - 10` cho cả 3 layer; `hold` của bản sao bằng của khung gốc; chế độ chọn đóng |
| KB-9, nhân bản khi khung đang mở có nét chưa lưu | Unit test | `EditorFramesTest.duplicate_openFrameWithUnsavedStrokes_copiesThem`: vẽ một nét lên khung 0 đang mở rồi nhân bản ngay (chưa có vòng lưu): ô của bản sao là byte do `repository.pack` trả cho khung 0, không phải byte cũ trên đĩa |
| KB-9, nhân bản khung hiện tại (nút thường) | Unit test | `EditorFramesTest.duplicateFrame_insertsCopyAfterCurrent_andOpensIt` |
| KB-9, chép rồi dán chèn sau khung hiện tại | Unit test | `EditorFramesTest.copyThenPaste_insertsRangeAfterCurrent_inOrder_allLayers`: 6 khung × 2 layer, chọn 1..3, `onFramesCopy()` (`copiedFrames == 3`, chế độ chọn đóng), `onFrameClick(4)`, `onFramesPaste()`: thứ tự mã là 0 1 2 3 4 P1 P2 P3 5, P là mã mới; ô của P1..P3 là byte của khung 1..3 cho cả 2 layer; `frameIndex == 5` |
| KB-9, bản đã chép không đổi theo khung gốc | Unit test | `EditorFramesTest.paste_afterSourceDeleted_stillPastesCopy`: chép khung 1, xóa khung 1, dán: dải dán có ô bằng byte của khung 1 lúc chép; đối chứng: hai lần dán liên tiếp tạo hai bộ mã khác nhau |
| KB-9, nút dán chỉ hiện khi đã chép | Compose UI test | `EditorTimelineSelectionTest.pasteButton_onlyWhenCopied`: `copiedFrames = 0`: không có thẻ `PASTE_FRAMES`; `copiedFrames = 3`: có, mô tả "Paste frames", chạm gọi `onFramesPaste` đúng 1 lần |
| KB-9, chép lỗi không đổi gì | Unit test | `EditorFramesTest.copy_readFails_changesNothing_andTellsUser`: `readCells` ném `IOException`: `frames` không đổi, `copiedFrames == 0`, có hiệu ứng `FramesCopyFailed`, log `Frames: COPY_FAILED`; tương tự cho nhân bản |
| KB-9, xóa khung | Unit test | `EditorFramesTest.deleteSelected_removesThem_opensFrameBefore`: 6 khung, mở khung chỉ số 2, chọn 2..3, `onFramesDelete()`: còn 0 1 4 5, `frameIndex == 1` (khung đang mở bị xóa); `deleteOther_keepsOpenFrame` (mở khung 5, xóa 2..3: khung mở vẫn là khung 5 cũ, `frameIndex == 3`); `TimelineEditsTest.removeFrames_all_keepsList` |
| KB-9, không xóa mọi khung | Compose UI test | `EditorTimelineSelectionTest.deleteDisabled_whenEveryFrameSelected` (`assertIsNotEnabled`), đối chứng `deleteEnabled_whenSomeSelected` |
| KB-9 và KB-11, xóa khung lấy lại bằng hoàn tác | Unit test | `EditorFramesTest.undoDelete_restoresFramesInPlace_andRedoRemovesAgain`: sau xóa 2..3, `onUndo()`: thứ tự mã như ban đầu, khung mở là khung 2 cũ (`currentBefore`), `loadFrame` đọc ô cũ của nó (byte trên đĩa giả không bị xóa: `FakeEditorRepository` không có lời gọi xóa ô nào); `onRedo()`: lại còn 0 1 4 5 |
| KB-11, hoàn tác thêm, nhân bản, dán | Unit test | `EditorFramesTest.undoAdd_removesFrame_opensPrevious`, `undoDuplicate_removesCopies`, `undoPaste_removesPasted`; mỗi thao tác đúng 1 bước (`canUndo` true sau thao tác, false sau 1 lần hoàn tác khi đó là bước duy nhất) |
| KB-11, nét của khung đã xóa | Unit test | `EditorFramesTest.undoStrokeAfterUndoDelete_drawsOnRestoredFrame`: vẽ nét lên khung 2, xóa khung 2, hoàn tác 2 lần: lần 1 khung về, lần 2 bỏ nét của khung 2 (`StrokeStep.undo` chạy trên khung 2 đang mở), `canUndo` false |
| Lưu danh sách khung | Unit test | `EditorFramesTest.addFrame_savesFramesAfterCells`: sau `onAddFrame()` và một vòng lưu (`SaveTrigger.TIMER`), `saveFrames` được gọi 1 lần với danh sách 4 khung, sau `saveCells` (thứ tự lời gọi ghi trong bản giả); `saveFramesFails_keepsStale_andRetries` (`FAILED` lần 1: trạng thái lưu `FAILED`, vòng sau gọi lại với cùng danh sách); `noFrameChange_doesNotSaveFrames` (đối chứng: vẽ một nét, một vòng lưu, `saveFrames` không được gọi) |
| Lưu danh sách khung (kho thật) | Unit test | `DefaultEditorRepositoryTest.saveFrames_writesFrames_keepsLayersAndName`: tạo dự án bằng kho tệp thật trong thư mục tạm, `saveFrames` với 3 khung: đọc lại `project.json` có đúng 3 mã theo thứ tự, `layers` và `name` không đổi; `readCells_returnsEditedFirst_thenFiles` (ô có trong `edited` lấy từ `edited`, ô khác đọc tệp, ô chưa có tệp không có trong kết quả); `saveFrames_projectGone_isGone` |
| Log | Unit test | `EditorFramesTest.logs_countsOnly`: `RecordingAppLogger` có `Frames: duplicate count=10`, không dòng nào chứa mã khung hay tên dự án |
| Back khi đang chọn | Compose UI test | `EditorRouteTest.back_closesFrameSelectionFirst` theo mẫu `selection_lassoShowsBar_backEndsItFirst`: nhấn giữ khung 0 (thanh `FRAME_SELECTION_BAR` hiện), Back lần 1 đóng thanh và không gọi `onBack`; Back lần 2 gọi `onBack` |
| Nút của thanh chọn | Compose UI test | `EditorTimelineSelectionTest.selectionBar_buttonsCallTheirCallbacks`: đóng, chép, nhân bản, xóa mỗi nút gọi đúng callback 1 lần; giữ khung gọi `onComingSoon` 1 lần |
| Cả luồng 3 thao tác trên màn thật | Compose UI test | `EditorRouteTest.longPressDrag_duplicate_doublesFrames`: dự án 10 khung, nhấn giữ khung 0, kéo (đồng hồ tay như test kéo ở trên) tới khung 9, nhấc, chạm `FRAMES_DUPLICATE`: bộ đếm "11 / 20" (khung hiện tại là bản sao đầu) |
| Dải hiện khung hiện tại | Compose UI test | `EditorTimelineSelectionTest.addFrame_atLastVisible_stripShowsCurrent` (mục 3.1) |
| Nhấn giữ sát mép khung | Compose UI test | `EditorTimelineSelectionTest.longPress_nearLeftEdgeOfFrame3_selectsFrame3` (mục 3.1) |
| Kéo ngược làm dải co lại | Compose UI test | Trong `longPressDrag_selectsTenFrames_withAutoScroll`, sau khi tới mép phải: kéo ngược về tâm khung 9 (đọc vị trí qua thẻ `frame(9)` sau lần cuộn), lần gọi `onFrameRangeSelect` cuối là `(0, 9)` |
| Đóng gói lỗi, Back, mở lại, lưu lỗi | Unit test | `EditorFramesTest.duplicate_packFails_strokesStillSavedLater`, `duplicateThenBack_savesCopiesBeforeLeave`, `openAgain_duringDuplicate_dropsIt`, `addFrame_saveFramesFails_backStays_thenLeaves`, `undoDelete_doesNotSaveLayers` (mục 3.1) |
| Hoàn tác xóa sau khi đã lưu (kho thật) | Unit test | `DefaultEditorRepositoryTest.saveFrames_removedThenRestored_loadFrameReadsOldCells`: kho tệp thật, 3 khung có ô, `saveFrames` với 2 khung (bỏ khung 1), rồi `saveFrames` với 3 khung như cũ: `loadFrame` của khung 1 đọc lại đúng ô cũ (so điểm ảnh) |
| Giao diện thanh chọn | Screenshot test | `EditorScreenScreenshotTest.timelineMultiselect_light`, `timelineMultiselect_dark`: dự án "Bouncing ball" 9:16, 8 khung, khung hiện tại 2, chọn 2..5, dựng như `layers_light` (`DesignStatusBar`, không có dải quảng cáo) |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreen_timeline-multiselect_small.png` (chọn 2..5, dựng như `layers_small`, không có dải quảng cáo): thanh chọn đủ 5 nút, cuộn ngang được khi chật, không nút nào bị cắt |
| Đúng thiết kế (khi có `design/screens/`) | Screenshot test cùng tên với từng ảnh thiết kế (`qualifiers = "w411dp-h891dp-xxhdpi"`, chữ tiếng Anh như thiết kế), ảnh so sánh `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế. Ảnh thiết kế của ticket khác (T-018, T-022 đến T-029, T-031 đến T-041, T-060, T-062): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` | `EditorScreen_timeline-multiselect_light.png`, `EditorScreen_timeline-multiselect_dark.png` |
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `EditorTimelineSelectionTest.selectionBar_showsCountAndButtons` (chữ "4 frames selected") và `title_showsRangeSubtitle` ("Frames 3 to 6 selected"), chạy ở `en-US`; `selectionBar_vietnamese` ở `vi`: "Đã chọn 4 khung" |
| Chữ thanh chọn không bị cắt ở khung thấp | Compose UI test | `EditorTimelineSelectionTest.count_notEllipsized_small` (`@Config(qualifiers = "w360dp-h640dp-xxhdpi")`, `@GraphicsMode(NATIVE)`): `TextLayoutResult` của chữ đếm có 1 dòng và `isLineEllipsized(0) == false` |
| Thêm khung, nhân bản khung hiện tại, hoàn tác, làm lại trên app thật | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-030-dong-thoi-gian.txt`) | Vào màn vẽ như `T-025-hinh-va-chu.txt` (từ `fresh` tới `wait id=editor_canvas 30`), rồi: `expect text="1 / 1"`, `tap id=editor_add_frame`, `wait text="2 / 2" 10`, `tap id=editor_duplicate`, `wait text="3 / 3" 10`, `expect_no text="Coming soon"`, `shot frames`, `tap id=editor_undo`, `wait text="2 / 2" 10`, `tap id=editor_redo`, `wait text="3 / 3" 10`; `timeout: 240`. Chỉ thẻ và chữ, không vị trí trên màn (staging bật mọi vị trí quảng cáo qua `StagingRemoteValuesModule`, bài học L-026; dải `editor_top_native` có thể hiện). Tệp riêng, không nối vào `T-025-hinh-va-chu.txt`. Cú pháp của `scripts/device-scenario.py` không có lệnh nhấn giữ hay kéo, nên chọn nhiều, chép, dán, xóa không có bước emulator: kiểm bằng test JVM ở trên và bước máy thật dưới đây. Bản nháp tệp này đã qua `scripts/device-scenario.py check` (mục 4.1) |
| Cảm giác nhấn giữ rồi kéo, tự cuộn trên ngón thật; chép, dán, xóa trên app thật | Kiểm tra thủ công (máy thật: khác, cử chỉ nhấn giữ rồi kéo với tốc độ tự cuộn chỉ cảm được bằng ngón thật, và kịch bản emulator không có lệnh nhấn giữ) | Trên bản staging: dự án 20 khung, nhấn giữ khung 1, kéo tới mép phải giữ ngón, dải tự cuộn, nhấc ở khung 10, bấm nhân bản: có 30 khung, khung 11..20 là bản sao; chọn 2 khung, chép, chạm khung cuối, dán: thêm 2 khung ở cuối; chọn 2 khung, xóa, hoàn tác: 2 khung về đúng chỗ; vuốt dải bình thường vẫn cuộn, chạm khung vẫn mở khung |
| Ảnh chuẩn mới đúng ý | Kiểm tra thủ công (người: xem ảnh chuẩn và ảnh so sánh của `design-compare.sh`) | Xem ba ảnh chuẩn mới cạnh ảnh thiết kế |

Mỗi dòng "Kiểm tra thủ công" ghi nơi chạy ở trên.

**Ngoại lệ viết test trước:** biểu tượng `ic_editor_timer.xml`, `ic_editor_check.xml`, `ic_editor_content_paste.xml` và chuỗi trong `values-vi/` (tài nguyên; các test giao diện ở trên đọc chúng qua mô tả và chữ); tệp kịch bản emulator (test chạy ở `device-session` cuối phiên, không "thất bại trước" được).

### 4.1. Chạy thử

- **Đã chạy thử:** cử chỉ nhấn giữ rồi kéo chọn dải trên `LazyRow` có tự cuộn ở mép, kỹ thuật lần đầu dùng trong dự án (cử chỉ kéo của bảng layer T-027 bắt từ lúc chạm trên tay nắm, không chờ nhấn giữ, không tự cuộn). Test tạm `TrialRangeSelectTest` (không commit vào nhánh plan) dựng một dải 20 ô 36 × 64 dp cách nhau 6 dp trong `Box` rộng 8 ô, cử chỉ như mục 3.1 (lượt `Initial`, `withTimeoutOrNull(longPressTimeoutMillis)`, `consume()` sau khi giữ, `LaunchedEffect` với `withFrameNanos` và `scrollBy(12f)` khi ngón cách mép dưới 24 dp, chỉ số dưới ngón từ `layoutInfo.visibleItemsInfo`). Ngày 2026-12-19, nhánh `trial/T-030-chon-dai`, commit `a2990a2` và `39e02f8` (chỉ ở máy của phiên viết plan, không đẩy).
- **Lệnh:** `timeout 20m ./gradlew :feature:editor:testDebugUnitTest --tests '*TrialRangeSelectTest*' --max-workers=2`, rồi `timeout 40m scripts/check.sh` trên nhánh đó.
- **Kết quả:**
  - Lần 1: `longPressDrag_selectsTenFrames_withAutoScroll` lỗi `AppNotIdleException: Compose did not get idle after 138685 attempts in 60 SECONDS`: vòng tự cuộn chạy mỗi khung hình khi ngón còn giữ, nên Compose không bao giờ rảnh. Sửa bằng `composeRule.mainClock.autoAdvance = false` sau `setContent` và `waitForIdle()`, rồi tự đẩy đồng hồ (`advanceTimeBy(16)`). Test của plan (`EditorTimelineSelectionTest.longPressDrag_selectsTenFrames_withAutoScroll`) ghi sẵn điều này.
  - Lần 2: cả 2 test qua. In ra: `TRIAL range=0..19 firstVisible=11 tapped=-1` (nhấn giữ ô 0, giữ ngón ở mép phải 60 khung hình: dải tự cuộn tới cuối, dải chọn 0..19, ô nhấn giữ đã cuộn khỏi dải mà cử chỉ không mất, không có chạm); `TRIAL swipe firstVisible=12 range=null` (chạm thường tới `clickable` của ô, vuốt trái vẫn cuộn `LazyRow`, không chọn gì).
  - `timeout 40m scripts/check.sh` lần 1 (commit `a2990a2`): thất bại ở `:feature:editor:ktlintTestSourceSetCheck`, `standard:import-ordering` (dòng `import kotlin.math.abs` của test tạm đặt sau `org.*`; kiểu của `.editorconfig` đặt `kotlin.*` trước `kotlinx.*`). Các task test vẫn chạy: `TrialRangeSelectTest` 2 test, 0 lỗi. Sửa bằng `./gradlew :feature:editor:ktlintTestSourceSetFormat`, commit `39e02f8` (cùng bản nháp tệp kịch bản).
  - `timeout 24m scripts/check.sh` lần 2 (commit `39e02f8`): `== Cổng chất lượng: QUA`, `Test JVM: 4138 test, 0 lỗi. Ảnh screenshot: 221.`, `./feature/editor: 696 test, 0 lỗi`. Lần này `:feature:editor:testDebugUnitTest` là `UP-TO-DATE` (đổi thứ tự import không đổi lớp đã biên dịch), nên kết quả test của test tạm là của lần 1.
  - Bản nháp `app/src/deviceScenarios/T-030-dong-thoi-gian.txt` (các bước ở mục 4) trên nhánh chạy thử: `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-030-dong-thoi-gian.txt` lần 1 lỗi `id=editor_frame_2 không có trong mã nguồn` (thẻ `editor_frame_<n>` dựng lúc chạy, `EditorTestTags.frame`), đã bỏ bước đó; lần 2 qua (thoát 0). Chỉ kiểm cú pháp, chưa chạy trên emulator.
  - Phương án dự phòng của mục 3.4 chưa thử (phương án chính đã chạy).
  - Chạy thử cả plan (code và mọi test của mục 4 trên một nhánh `trial/`, như bài học L-024): chưa chạy xong (phiên viết plan có 40 phút ở cuối phiên tự chạy; chỉ kịp phần kỹ thuật lần đầu dùng là cử chỉ và cú pháp tệp kịch bản). Câu hỏi 10.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không quảng cáo, không quyền, không SDK, không sửa `:core:*`, build hay CI; `project.json` không đổi định dạng (chỉ ghi lại trường `frames` có sẵn qua `ProjectRepository.save`).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module nhưng nhiều phần: 3 file Kotlin mới, 6 file Kotlin sửa ở main, 2 tệp chuỗi, 3 biểu tượng, 4 file test mới, 5 file test sửa, 3 ảnh chuẩn, 1 tệp kịch bản; giao diện `EditorUiState.Ready`, `EditorRepository`, vòng tự lưu đổi |
| B. Độ rõ của yêu cầu | 2 | Spec `confirmed`, có thiết kế đã duyệt cho thanh chọn. Còn điều ảnh hưởng cách làm mà spec và thiết kế không nói: chỗ của nút dán (câu hỏi 1), bản đã chép sống bao lâu (2), dòng phụ khi chọn không liền nhau (4), xóa mọi khung (5), chỗ chèn bản sao và khung hiện tại sau nhân bản (7) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test tự động, cả cử chỉ và tự cuộn (đã chạy thử); cảm giác kéo bằng ngón thật cần máy; ảnh chuẩn cần người xem |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt` (vòng tự lưu của T-020, T-061, `applyProjectStep` của T-027), `EditorTimeline.kt` mà T-031 (giữ khung, tốc độ), T-059 (hình trong khung nhỏ) và T-033 (phát) cũng sửa; `Fakes.kt`, `EditorScreenScreenshotTest.kt` dùng chung với mọi task editor |
| E. Độ mới của kỹ thuật | 2 | Cử chỉ nhấn giữ rồi kéo ở lượt `Initial` bọc ngoài `LazyRow`, có tự cuộn theo khung hình: lần đầu trong dự án. Đã chạy thử đủ (mục 4.1); không hạ điểm vì vẫn là kỹ thuật lần đầu |
| **Tổng** | 9 | **Mức: Cao** |

Ticket chấm sơ bộ `low`. Plan ra Cao vì A, B, D, E đều 2: cần dev còn lại duyệt chéo (`risk-scoring.md`, mục 3). Trả lời xong các câu hỏi ở mục 8 thì B có thể về 1 (tổng 8, Trung bình). Có thể cân nhắc tách (thêm, nhân bản khung hiện tại, xóa; rồi chọn dải, chép, dán), nhưng phần chung (bước hoàn tác, lưu khung) nằm ở phần đầu nên tách không giảm D, E.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `EditorViewModel.kt` (vòng tự lưu, `applyProjectStep`), `EditorTimeline.kt`, `EditorScreen.kt` (`EditorTestTags`, dòng phụ của tiêu đề), `EditorRepository.kt`, `Fakes.kt`, `EditorScreenScreenshotTest.kt`, hai tệp chuỗi.
- Task khác trong sprint có thể xung đột: T-031 (giữ khung, tốc độ khung) nối nút `timer` của thanh chọn (`EditorTestTags.FRAMES_HOLD`, hiện gọi `onComingSoon`) và chip tốc độ, sửa `EditorTimelineSelection.kt` và `EditorTimeline.kt`; T-059 vẽ hình trong khung nhỏ của `TimelineFrames`, sẽ phải ghi lại ảnh `EditorScreen_timeline-multiselect_*`. Bản sao của T-030 giữ `hold` của khung gốc, nên T-031 không phải sửa phần nhân bản.
- Đề xuất thứ tự chạy: T-030 trước T-031 và T-059 (cả hai dựa vào thanh chọn và danh sách khung có thể đổi). Không chạy cùng danh sách với một plan khác sửa vòng tự lưu.

## 7. Điều kiện dừng riêng

- Cần đổi định dạng `project.json` (trường mới, phiên bản định dạng) hay sửa `:core:project` để làm được nhân bản, xóa hay hoàn tác: dừng.
- Hoàn tác xóa khung sau một vòng lưu mà ô của khung không còn đọc được (tệp ô bị xóa ở đâu đó, `DefaultEditorRepositoryTest.saveFrames_removedThenRestored_loadFrameReadsOldCells` không qua được mà không sửa `:core:project`): dừng, không thêm việc xóa hay dọn tệp ô trong task này.

## 8. Câu hỏi cho người duyệt

1. Thiết kế không có nút dán. AI đề xuất nút "Paste frames" (`content_paste`) trong hàng nút thường, bên trái nút nhân bản, chỉ hiện khi đã chép; dán chèn sau khung hiện tại và mở khung đầu của dải dán. Phương án khác: nút dán trên thanh chọn nhiều (dán sau khung chọn cuối), hay một `Snackbar` "3 frames copied" có nút "Paste". Có cần thiết kế bổ sung ảnh `timeline-copied` không?
2. Bản đã chép giữ trong bộ nhớ của ViewModel: mất khi rời màn vẽ hay khi hệ thống dừng app, không dán được sang dự án khác. AI đề xuất giữ như vậy ở T-030 (dán sang dự án khác là việc khác). Đồng ý?
3. (Đã có câu trả lời ở spec, câu hỏi 9: chạm từng khung chọn thêm hay bỏ từng khung.) Còn lại: bỏ dấu khung chọn cuối cùng thì đóng chế độ chọn. Đồng ý?
4. Thiết kế có dòng phụ "Frames 3 to 6 selected" khi chọn dải liền nhau. Khi chọn các khung không liền nhau (chạm bật từng khung), AI đề xuất dòng phụ "4 frames selected" (như chữ của thanh chọn). Đồng ý, hay giữ chữ trạng thái lưu khi không liền nhau?
5. Không cho xóa mọi khung: nút xóa mờ khi mọi khung được chọn (dự án luôn còn ít nhất 1 khung). Phương án khác: xóa mọi khung để lại một khung trống mới. Chọn phương án nào?
6. Chế độ chọn nhiều không giữ qua khi xoay máy hay gập mở màn hình (mất dấu chọn, các khung vẫn còn). Có cần giữ không? Giữ thì thêm `SavedStateHandle` và một test dựng lại activity.
7. Nhân bản một dải chèn bản sao ngay sau khung cuối của dải và mở khung đầu của bản sao; chế độ chọn đóng. Spec không nói khung hiện tại sau nhân bản. Đồng ý?
8. Tệp ô của khung bị xóa ở lại trên đĩa (để hoàn tác sau khi đã lưu); không có việc dọn tệp không còn được tham chiếu. Sao lưu `.frameloop` và nhân bản dự án chỉ chép tệp được tham chiếu nên không mang chúng theo, nhưng thư mục dự án lớn dần nếu xóa nhiều khung. Có cần ticket dọn tệp khi đóng dự án (ở `:core:project`) không?
9. `token_estimate` để trung vị cỡ M (17,6M) theo quy tắc; plan rộng hơn T-027 (cỡ M, ước tính 25,8M), dev có thể muốn nâng khi lập danh sách chạy.
10. Chạy thử mới gồm cử chỉ nhấn giữ, kéo, tự cuộn (test tạm trên dải giả) và cú pháp tệp kịch bản; phần ViewModel (đóng gói nét của khung đang mở trước khi chép, `readCells`, `saveFrames`, `FramesStep`) chưa chạy thử trên nhánh `trial/`. AI đề xuất duyệt như vậy vì phần đó theo đúng mẫu `AddLayerStep` và `saveLayersOf` đã merge; nếu người duyệt muốn chạy thử cả plan trước (bài học L-024), để plan cho phiên viết plan sau làm trên nhánh `trial/T-030-...` rồi mới duyệt.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ. -->
