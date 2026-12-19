---
ticket: T-029
title: Onion skin
status: done                   # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 9                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 18.9M        # trung vị cỡ M của scripts/token-usage.py estimate (24 task); ticket ghi S nhưng phạm vi thật cỡ M (mục 5, A)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer: Nhật # bắt buộc khi risk_level là high
approved_at: 2026-12-19
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-029: ONION SKIN

## 1. Tóm tắt

Chip onion skin của dòng thời gian mở bảng "Onion skin" (trạng thái `onion-settings` của thiết kế): công tắc hiện, số khung trước, số khung sau, độ mờ, hai ô màu, công tắc lặp ở hai đầu. Cài đặt nằm trong `Project.onionSkin` có sẵn, ghi vào `project.json` qua vòng tự lưu như layer của T-027. Khi bật, canvas vẽ ngay trên nền, dưới mọi layer của khung hiện tại hai ảnh "bóng": hình các khung trước tô màu `onionPrevious`, các khung sau tô màu `onionNext`, với độ mờ đã chọn. Bóng chỉ giữ kênh alpha (`ALPHA_8`, 2 MB mỗi ảnh ở 1080p) và mỗi lúc chỉ dựng một lần. Cả plan đã chạy thử trên nhánh `trial/T-029-onion-skin` (mục 4.1), hai vòng: 43 test đỏ đúng lý do trên khung rỗng; sau rà soát độc lập, 3 test mới đỏ đúng lý do trên code vòng đầu; toàn module xanh, `scripts/check.sh` qua. Rủi ro Cao (tổng 9), cần duyệt chéo.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-8 | Khi chạm chip onion skin thì bảng "Onion skin" mở: công tắc "Show onion skin", "Frames before" (mặc định 2), "Frames after" (mặc định 1), "Opacity" (mặc định 45%), màu "Before" (đỏ) và "After" (xanh), công tắc "Loop at the ends". | Bảng ở đáy như các bảng khác (`EditorSheet.ONION`, `SheetFrame`). Mặc định là mặc định của `OnionSkinSettings` (đã đúng 2, 1, 45, tắt, không lặp). Hai ô màu chỉ hiện màu (`onionPrevious`, `onionNext` của theme khi `beforeColorArgb`, `afterColorArgb` là `null`); không bấm được trong plan này (câu hỏi 2). |
| KB-8 | Khi bật onion skin thì các khung trước hiện mờ màu đỏ, các khung sau hiện mờ màu xanh, đúng số khung và độ mờ đã chọn; chip hiện "Onion 2 · 1" theo số đã chọn. | Hình của mỗi khung lân cận (các layer đang hiện, không nền) thành một bóng một màu; mọi khung trước gộp vào một ảnh, mọi khung sau vào một ảnh, vẽ với độ mờ `opacityPercent` dưới các layer của khung hiện tại, trên nền. Mọi khung lân cận cùng độ mờ (câu hỏi 3). Chip đã hiện "Onion b · a" từ T-018; nay đổi theo số chọn trên bảng. |
| KB-8 | Khi bật "Loop at the ends" và đứng ở khung đầu thì khung cuối hiện như khung trước (và ngược lại). | Chỉ số khung lân cận quay vòng theo số khung khi `loop`; không bao giờ gồm khung hiện tại; một khung không hiện hai lần (đã là khung trước thì không là khung sau). Không lặp thì bỏ chỉ số ngoài `0 until frames.size`. |
| KB-8 | Khi đang phát thì onion skin không hiện. | Chưa có phát: nút phát còn "Coming soon", phát là T-035. Plan này đặt một điểm duy nhất quyết bóng có vẽ không (`EditorUiState.Ready.onionShown`), T-035 thêm điều kiện đang phát vào đó và viết test của tiêu chí này (câu hỏi 1). |

Thiết kế tham chiếu: `features/editor/design/README.md`, ảnh `design/screens/EditorScreen_onion-settings_light.png`, `EditorScreen_onion-settings_dark.png`; số liệu `design/context/EditorScreen_onion-settings_light.md`, `_dark.md` (bảng 411 x 444 nền `surfaceContainerHigh`, đầu bảng 48, thân lề 24, cách nhau 16; công tắc 52 x 32; thanh trượt như `EditorSlider` có sẵn; hàng màu cao 36, cách nhau 12, ô màu 36 với đĩa 28, viền đĩa 1 `outlineVariant` và vòng 2 `onSurface`; hai vòng bóng 60 x 60 dp viền 4 dp ở (176,444) và (176,341), độ mờ của lớp 0,45).

ADR liên quan: ADR-0001 (feature chỉ phụ thuộc core), ADR-0019 (log), ADR-0020 (thiết kế, screenshot cùng tên), ADR-0029, ADR-0031 (mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

Làm theo mẫu bảng "Layers" của T-027 (bảng ở đáy, cài đặt của dự án ghi lại qua vòng lưu) và cách đọc ô của `loadFrame`. Code của nhánh thử (mục 4.1) làm đúng các bước dưới; phiên lấy tệp từ đó theo mục 4.1.

1. **Chọn khung (hàm thuần).** Tệp mới `drawing/OnionSkin.kt`:
   - `data class OnionFrames(val before: List<Int>, val after: List<Int>)` (`isEmpty`, `NONE`) và `fun onionFrames(settings: OnionSkinSettings, index: Int, count: Int): OnionFrames`. `before` là `index - 1, index - 2, ...` (tới `framesBefore` khung), `after` là `index + 1, ...` (tới `framesAfter`). Khi `loop`, chỉ số quay vòng (`Math.floorMod`); không lặp thì dừng ở mép. Bỏ `index`, bỏ chỉ số trùng, `after` bỏ chỉ số đã có ở `before`. Số khung đọc từ tệp có thể lớn hơn 5 (`ProjectFormat.validate` chỉ đòi không âm): giới hạn vòng lặp ở `count`. `enabled == false` hay `count <= 1` cho `NONE`.
   - `class OnionImages(val before: Bitmap?, val after: Bitmap?)`: bóng đã dựng, `Bitmap.Config.ALPHA_8` cỡ canvas (chỉ kênh alpha; bằng 1/4 một ô ARGB). `fun draw(canvas, beforeArgb, afterArgb, opacityPercent)`: ảnh `ALPHA_8` vẽ theo màu của `Paint`, nên mỗi ảnh vẽ bằng một `Paint(FILTER_BITMAP_FLAG)` giữ sẵn trong đối tượng (không tạo mới mỗi khung hình), đặt `color = argb` rồi `alpha = opacityPercent * 255 / 100`; không cần `PorterDuffColorFilter`. Hai ảnh thay vì một ảnh mỗi khung để bộ nhớ không tăng theo số khung (đo ở mục 4.1, câu hỏi 4). Không `recycle` khi thay: Compose có thể còn vẽ bản cũ một lần (như `FrameContent`). Mọi ảnh truyền vào `OnionImages`, kể cả dữ liệu test, là `ALPHA_8`: ảnh ARGB sẽ vẽ bằng màu của chính nó (đã thấy trên nhánh thử: bóng xám đen thay vì đỏ, xanh).
   - `fun OnionSkinSettings.beforeColor(theme: Int)`, `afterColor(theme: Int)`: `beforeColorArgb ?: theme`.
2. **Dựng bóng, lưu cài đặt (repository).** `EditorRepository` thêm:
   - `suspend fun loadOnionSkin(project: Project, frames: OnionFrames, edited: Map<FrameId, Map<LayerId, ByteArray>>, inMemory: Map<FrameId, FrameContent>): OnionImages`. Trên `Dispatchers.Default`; mỗi phía (`before`, `after`) một ảnh `ALPHA_8` (`Bitmap.createBitmap(width, height, ALPHA_8)`; `drawBitmap` một ô ARGB lên `Canvas` của nó giữ alpha), danh sách rỗng cho `null`. Với mỗi khung và mỗi layer đang hiện (`visible`) của `project`: khung có trong `inMemory` (khung chưa đóng gói được, T-061) thì vẽ ô của nó từ bộ nhớ (không `recycle`); không thì PNG trong `edited`, rồi ô đã lưu (`store.readFile`), giải mã bằng `decodeCell` có sẵn, vẽ, `recycle` ngay. `currentCoroutineContext().ensureActive()` trước mỗi ô; mọi lỗi hay hủy giữa chừng `recycle` ảnh đang dựng (và ảnh `before` đã xong khi lỗi ở `after`) rồi ném tiếp. Ô không phải ảnh thì bỏ (như `loadFrame`); `IOException` của store và `OutOfMemoryError` ném cho ViewModel. Không đi qua `FrameRenderer` của `:core:project`: nó không đọc nét chưa lưu và áp camera ảo, còn bóng phải khớp với canvas đang vẽ.
   - `suspend fun saveOnionSkin(id: ProjectId, settings: OnionSkinSettings): SaveOutcome`, cùng cách của `saveLayers`: đọc `project.json` đã lưu, `projects.save(stored.copy(onionSkin = settings))`, đổi `ProjectResult` sang `SaveOutcome`, log `Onion skin not saved: <tên lớp>` không kèm message.
3. **ViewModel.** `EditorUiState.Ready` thêm `onion: OnionImages? = null` và `onionShown: Boolean get() = project.onionSkin.enabled && onion != null` (T-035 thêm "không đang phát"). `EditorViewModel` thêm `onionJob`, `onionStale`, `onionLock` (`kotlinx.coroutines.sync.Mutex`):
   - `onOnionChange(settings)`: giới hạn `framesBefore`, `framesAfter` vào `ToolLimits.onionFrameCounts` (`0..5`, `ONION_MAX_FRAMES`), `opacityPercent` vào `ToolLimits.onionOpacities` (`10..100`; câu hỏi 5); bằng cài đặt hiện tại thì không làm gì; khác thì `project.copy(onionSkin = ...)`, `onionStale = true`, `markUnsaved()`, log `Onion: enabled=.. before=.. after=.. opacity=.. loop=..` (chỉ số). Đổi `enabled`, `framesBefore`, `framesAfter` hay `loop` thì `loadOnion()` (so hai cài đặt sau khi đặt độ mờ và hai màu về cùng giá trị qua `copy(...)`; điều kiện `||` nhiều dòng bị ktlint `condition-wrapping` từ chối trên nhánh thử); chỉ đổi độ mờ (hay màu) thì không dựng lại, canvas vẽ lại với số mới. Không vào lịch sử hoàn tác (câu hỏi 6).
   - `loadOnion()` (riêng): hủy `onionJob` cũ; `onionFrames(...)` rỗng (tắt, một khung) thì `onion = null`; không thì `onionJob = viewModelScope.launch { ... }`, mọi việc dưới đây tới hết `loadOnionSkin` nằm trong `onionLock.withLock { }`: job đã hủy vẫn dựng xong ô đang giải mã, nên job mới chờ nó nhả khóa, mỗi lúc chỉ một lần dựng trong bộ nhớ (nên sửa 2 của lần rà soát thứ hai; đổi khung nhanh không chồng 2 đến 3 lần dựng). Trong khóa: lặp chờ `packJobs` của mọi khung lân cận tới khi không còn job nào (kể cả job bắt đầu trong lúc chờ, ví dụ vòng lưu đóng gói lại khung trong `unpackedFrames`), vì `goToFrame` gọi `keepStrokes` và nét của khung vừa rời chỉ vào `editedCells` khi đóng gói xong trên `workScope` (điểm chặn 1 của lần rà soát trước); rồi ngay trên luồng chính chụp `editedCells` và `unpackedFrames` của các khung lân cận thành map mới; gọi `repository.loadOnionSkin`; `IOException` hay `OutOfMemoryError`: `ensureActive()`, log `Onion: not drawn <tên lớp>`, `onion` giữ `null`, không báo người dùng (bóng là phụ trợ; vẽ vẫn được); xong thì `ensureActive()` rồi đặt `onion` nếu `frameIndex` vẫn là khung lúc gọi (`ensureActive` chặn kết quả về muộn khi đổi cài đặt hay tắt, nơi `frameIndex` không đổi). Chấp nhận: job đã hủy có thể còn đọc ảnh của một khung trong `unpackedFrames` vừa được mở lại và vẽ thêm trên luồng chính (một lệnh `drawBitmap` chạy song song); chỉ làm sai hình của ảnh bóng sẽ bị bỏ, không làm hỏng ô.
   - Gọi `loadOnion()` ở: `open` (sau `showFrame`; `open` cũng hủy `onionJob`), `goToFrame` (đặt `onion = null` cùng lúc `frame = null`, cả khi hoàn tác đưa sang khung khác), `onOnionChange` như trên, `applyLayers` khi tập id layer đang hiện đổi (ẩn hiện layer, thêm layer và hoàn tác, làm lại việc thêm; đổi thứ tự hay chọn layer không đổi hình bóng nên không dựng lại).
   - Lưu: `saveOnionOf(id, trigger, roundFailed)` cùng cách `saveLayersOf` (cờ `onionStale`; thất bại bật lại cờ và báo một lần mỗi vòng, `GONE` như layer), gọi trong `saveRound` ngay sau `saveLayersOf`; kết quả gộp với kết quả layer ở các điều kiện sau đó. `updateSaveStatus` tính `onionStale` là chưa lưu.
   - `onSheetOpen(EditorSheet.ONION)` mở bảng như các bảng khác; bảng phủ dòng thời gian nên đóng bằng nút đóng của `SheetFrame` hay Back (như bảng "Layers").
4. **Canvas.** `FrameContent.draw` thêm `underlay: ((Canvas) -> Unit)? = null`: vẽ nền trước (`compose(canvas, background, emptyList())`), gọi `underlay`, rồi mọi nhánh vẽ layer với `background = null`. Không `underlay` thì điểm ảnh như cũ (`FrameComposer.compose` vẽ nền rồi layer nối tiếp). `EditorCanvas` lấy `AppTheme.colors.onionPrevious`, `onionNext` thành ARGB, `drawFrame` truyền `underlay` khi `state.onionShown`, ở cả hai lời gọi `frame.draw` (thường và vùng chọn đang kéo). Bóng chỉ có trên màn hình; `takeEdited`, `colorAt` (hút màu), tô màu, vùng chọn không thấy nó.
5. **Bảng.** `EditorSheet.ONION` (trước `MORE`); `EditorSheetHost` nhánh `SheetFrame(stringResource(R.string.editor_sheet_onion), ...) { OnionSheetBody(state.project.onionSkin, actions) }`. `OnionSheetBody`: `SwitchRow` "Show onion skin", ba `EditorSlider` ("Frames before" `0..5` giá trị là số; "Frames after" `0..5`; "Opacity" `10..100`, nhãn `editor_slider_opacity`, giá trị `"45%"` qua `editor_percent` có sẵn), hàng màu (`Row` cách 12: "Before" `bodyMedium` `onSurfaceVariant`, ô màu, `Spacer(weight 1)`, "After", ô màu), `SwitchRow` "Loop at the ends". Ô màu `OnionSwatch` 36 dp, vòng 2 dp và đĩa 28 dp như ô đã chọn của `Swatch`, không bấm được và không có `contentDescription` (chữ "Before", "After" ngay cạnh nói nó là gì). Mỗi điều khiển gọi `actions.onOnionChange(onion.copy(<trường> = <giá trị>))`. `EditorSheetActions.onOnionChange: (OnionSkinSettings) -> Unit = {}`. Thẻ test mới trong `EditorTestTags`: `ONION_SHOW`, `ONION_BEFORE`, `ONION_AFTER`, `ONION_OPACITY`, `ONION_BEFORE_COLOR`, `ONION_AFTER_COLOR`, `ONION_LOOP`.
6. **Chip.** `EditorTimeline` thêm tham số `onOnionClick: () -> Unit = {}`, `TimelineControls` nhận nó; chip gọi `onOnionClick` thay `onComingSoon`. `EditorScreen` truyền `{ sheetActions.onSheetOpen(EditorSheet.ONION) }`. Chip giữ cách vẽ của T-018.
7. **Chuỗi** (`values/` tiếng Anh, `values-vi/`), thêm ở cuối tệp: `editor_sheet_onion` "Onion skin" / "Onion skin"; `editor_onion_show` "Show onion skin" / "Hiện onion skin"; `editor_onion_before_frames` "Frames before" / "Số khung trước"; `editor_onion_after_frames` "Frames after" / "Số khung sau"; `editor_onion_before_color` "Before" / "Trước"; `editor_onion_after_color` "After" / "Sau"; `editor_onion_loop` "Loop at the ends" / "Lặp ở hai đầu" (7 chuỗi). Dùng lại `editor_slider_opacity` ("Opacity" / "Độ đậm") và `editor_percent` (`%1$d%%`, `translatable="false"`). Chuỗi đi cùng số: "Opacity" với `%`, 100% là bóng đậm nhất; "Độ đậm" đúng nghĩa đó, không "Độ trong suốt" (đã có test của T-022 chặn từ ngược nghĩa cho chuỗi này, không đổi).
8. **Kịch bản emulator.** Nối vào cuối `app/src/deviceScenarios/T-025-hinh-va-chu.txt` (mục 4) và vào dòng `criterion:`; không tăng `timeout: 250` (tổng ngân sách đã ở trần).

Mẫu có sẵn: `LayersSheetBody`, `SwitchRow`, `EditorSlider`, `Swatch` (`EditorSheets.kt`); `saveLayers`, `saveLayersOf`, `layersStale` (T-027); `showFrame`, `frameJob`, `packJobs`, `unpackedFrames` (T-020, T-061).

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/OnionSkin.kt` | `OnionFrames`, `onionFrames`, `OnionImages` (vẽ bóng), `beforeColor`, `afterColor` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | Tham số `underlay` của `draw`: nền, `underlay`, rồi layer ở mọi nhánh |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `loadOnionSkin`, `saveOnionSkin` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài đặt hai hàm trên, hàm riêng `shadow` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.onion`, `Ready.onionShown` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `EditorSheet.ONION`; `ToolLimits.ONION_MAX_FRAMES`, `onionFrameCounts`, `onionOpacities` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `onOnionChange`, `loadOnion`, `shownLayers`, `onionJob`, `onionLock`, `onionStale`, `saveOnionOf` trong `saveRound`, `updateSaveStatus`; gọi `loadOnion` ở `open`, `goToFrame`, `applyLayers` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | `EditorSheetActions.onOnionChange`, nhánh `ONION` của `EditorSheetHost`, `OnionSheetBody`, `OnionSwatch`, `OnionColorGap` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | `OnionColors`; `drawFrame` truyền `underlay` khi `onionShown` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimeline.kt` | `onOnionClick` của `EditorTimeline`, `TimelineControls`; chip gọi nó |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối `onOnionChange` vào ViewModel, `onOnionClick` vào `onSheetOpen(ONION)`; 7 thẻ test mới trong `EditorTestTags` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 7 chuỗi mới của mục 3.1, bước 7 |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Bản tiếng Việt của 7 chuỗi mới |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/OnionSkinTest.kt` | Test của `onionFrames` và `OnionImages.draw` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorOnionTest.kt` | Test ViewModel |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorOnionSheetTest.kt` | Test giao diện của bảng, chip, màu điểm ảnh |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository.loadOnionSkin` (`OnionLoad`, `onionLoads`, `onionAnswers`, `onionImages`, `onionFails`, `holdOnion`, `releaseOnion(call)`), `saveOnionSkin` (`onionSaves`, `saveOnionOutcome`, SAVED thì ghi vào `project`) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | 7 test `loadOnionSkin`, `saveOnionSkin`; `ReadOnlyStore.onFileRead`; hàm phụ `dotImage`, `dotPng`, `alphaAt`, `onionProject` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContentTest.kt` | `draw_underlay_betweenBackgroundAndLayers` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Viết lại `notBuiltControls_callComingSoon` (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | `onionSettings_light`, `onionSettings_dark`, `onionSettings_small`, `OnionScreen`, `ball` (tham số `config`), tham số `onion` của `Screen`, `DESIGN_ONION_BEFORE_Y`, `DESIGN_ONION_AFTER_Y` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_onion-settings_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_onion-settings_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_onion-settings_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Tạo | `docs/features/editor/design/review/EditorScreen_onion-settings_light_compare.png` | Ảnh so sánh của `scripts/design-compare.sh editor` |
| Tạo | `docs/features/editor/design/review/EditorScreen_onion-settings_dark_compare.png` | Ảnh so sánh |
| Sửa | `docs/features/editor/design/review/summary.md` | Hai dòng `onion-settings` do `design-compare.sh` ghi |
| Sửa | `app/src/deviceScenarios/T-025-hinh-va-chu.txt` | Đoạn T-029 ở cuối và phần T-029 của dòng `criterion:` |

Không đổi `:core:project` (`OnionSkinSettings`, `ProjectFormat.validate` đã có), nên không đổi định dạng `project.json`. Không đổi `docs/design-system/tokens.json` (`onionPrevious`, `onionNext` đã có trong `AppColors`).

Nơi khác đọc các tệp dùng chung: `docs/features/editor/design/review/summary.md` và ảnh `_compare.png` do `scripts/design-compare.sh editor` ghi lại cả thư mục: phiên trả mọi ảnh `_compare.png` khác đã đổi vì nhiễu bằng `git checkout -- <ảnh>` và giữ trong `summary.md` chỉ hai dòng `onion-settings` mới (dòng phần trăm khác đổi vì nhiễu giữ bản của nhánh chính), như T-027. Các nơi khác có chữ `summary.md` không bị ảnh hưởng: `scripts/design-compare/DesignCompare.java` là chương trình ghi ra chính tệp này (plan không sửa, chỉ chạy); `scripts/device-session.sh` và `.github/workflows/device-session.yml` nói tới `summary.md` của thư mục phiên thử, một tệp khác cùng tên; `scripts/tests/run.sh` kiểm các script đó trên dữ liệu thử của riêng nó. Tệp kịch bản chỉ `scripts/device-scenario.py` đọc. Ba ảnh chuẩn mới chỉ `verifyRoborazziDebug` của module đọc.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có (màn vẽ đã sau cờ editor của T-018).
- Quảng cáo: Không chạm. Bảng onion skin thuộc danh sách màn không quảng cáo của spec, mục 7; plan không thêm vị trí nào.
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- Dữ liệu: `Project.onionSkin` có sẵn, ghi vào `project.json` của dự án (spec, mục 6: "cài đặt onion skin" tự lưu).
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `android.graphics.Bitmap` (`Config.ALPHA_8`), `Canvas`, `Paint` thuộc SDK Android (có từ API 1); `OnionSkinSettings` của `:core:project` mà `:feature:editor` đã phụ thuộc; `currentCoroutineContext`, `ensureActive`, `kotlinx.coroutines.sync.Mutex`, `withLock` của kotlinx.coroutines có sẵn trên classpath của module.

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** ảnh `ALPHA_8` vẽ theo màu của `Paint` đúng màu trên Robolectric `NATIVE` của máy phiên (Linux). Đã chạy thử trên macOS: đúng (mục 4.1).
- **Điều kiện chuyển:** test `OnionSkinTest.draw_tintsWithColorAndOpacity` hay `EditorOnionSheetTest.canvas_drawsOnionUnderFrame` vẫn sai ở màu (không phải ở độ mờ) sau 2 lần sửa trên máy của phiên.
- **Cách làm thay:** cách của vòng chạy thử đầu (commit 2e30a26 của nhánh thử, đã qua `check.sh`): ảnh bóng `ARGB_8888`, `Paint` có `colorFilter = PorterDuffColorFilter(argb, PorterDuff.Mode.SRC_IN)` và `alpha` như trên; chỉ đổi `OnionSkin.kt` (`draw`), `DefaultEditorRepository.shadow` (cấu hình ảnh), dữ liệu test về ARGB, và câu khẳng định `ALPHA_8`, `byteCount` của `loadOnionSkin_drawsVisibleLayersOfFrames` thành `ARGB_8888`, `1080 * 1920 * 4`. Bộ nhớ khi đó 16,6 MB (đỉnh khoảng 25 MB); không hạ tiêu chí chấp nhận nào.

### 3.5. Hành vi đã có bị đổi

Từ `python3 scripts/existing-tests.py docs/features/editor/plans/T-029-onion-skin.md` (1181 test dùng tên hay tag của các tệp; 79 ở nhóm "Cần xem trước"). Đã đọc nhóm đó: phần lớn khớp vì tên chung (`open`, `draw`, `frame`, `EditorTestTags`) ở module khác (`AppNavHostTest`, quảng cáo) hay đo bảng khác của màn vẽ; không test nào khẳng định chip onion gọi "Coming soon" ngoài dòng đầu bảng dưới, không test nào đo bảng hay canvas khi `onion` khác `null`. Trên nhánh thử toàn module `:feature:editor` (661 test) và `scripts/check.sh` xanh với đúng các câu dưới.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm chip onion skin gọi `onComingSoon` | Chip mở bảng "Onion skin" (`onSheetOpen(EditorSheet.ONION)`) | `EditorScreenTest.notBuiltControls_callComingSoon` | Ý định giữ nguyên: điều khiển chưa làm báo "Coming soon", điều khiển đã làm thì không. Câu mới (đã chạy trên nhánh thử): `notBuilt` là `PLAY`, `FPS`, `DUPLICATE`, `ADD_FRAME`, `assertEquals(4, notBuilt.size)`, mỗi lần chạm tăng `comingSoonCalls` 1; `ONION` vào danh sách thứ hai (trước `MORE`, `COLOR`, `SIZE`, `OPACITY`): chạm không đổi `comingSoonCalls` (vẫn 4); câu cuối dùng 4 thay 5. Chú thích dẫn `EditorOnionSheetTest.chip_opensOnionSheet`. Commit test của bước 3 (đỏ vì chip còn gọi `onComingSoon`: `calls after editor_onion expected:<4> but was:<5>`). |
| `FrameContent.draw` vẽ nền rồi layer trong một lời gọi `compose` | Nền, `underlay`, rồi layer | `FrameContentTest` (các test vẽ), `EraseAllTest`, `SelectionTest`, mọi ảnh chuẩn có canvas | Giữ: `underlay == null` cho cùng điểm ảnh (`FrameComposer.compose` vẽ nền rồi layer nối tiếp); trên nhánh thử mọi test và ảnh chuẩn có sẵn qua `verifyRoborazziDebug`. |
| Vòng lưu ghi ô rồi layer | Ghi ô, layer, rồi onion skin khi đổi | `EditorAutosaveTest`, `EditorLayersTest` (các test đếm lời gọi lưu như `listOf("save", "layers")`) | Giữ: `onionStale` chỉ bật khi `onOnionChange` đổi cài đặt; fake ghi `saveOnionSkin` vào `onionSaves`, không vào `calls`. |
| Mở dự án, đổi khung chỉ đọc khung (`loadFrame`) | Thêm `loadOnionSkin` khi bật (mẫu `sampleProject` bật sẵn) | Test đếm `rendered`, `calls` của `FakeEditorRepository` (`EditorViewModelTest`, `EditorUndoTest`, `EditorAutosaveTest`) | Giữ: `loadOnionSkin` của fake ghi vào `onionLoads`, không vào `rendered` hay `calls`, mặc định trả `OnionImages(null, null)`. Ảnh chuẩn có sẵn không đổi: `EditorScreenScreenshotTest` gọi thẳng `EditorScreen` với `readyState`, `onion = null` mặc định. |
| `EditorTimeline(state, oneRow, onFrameClick, onComingSoon)` | Thêm tham số `onOnionClick` có mặc định | Không test nào gọi `EditorTimeline` trực tiếp (chỉ `EditorScreen`) | Giữ. |

## 4. Kiểm thử

Test viết trước code (bước 3): khung rỗng gồm `OnionSkin.kt` với `onionFrames` trả `NONE`, `OnionImages.draw` không vẽ; `EditorRepository` có hai hàm mới mà `DefaultEditorRepository` chưa làm gì (`loadOnionSkin` trả `OnionImages(null, null)`, `saveOnionSkin` trả `SAVED` không ghi); `Ready.onion`, `onionShown` có; `onOnionChange` rỗng; `EditorSheet.ONION` không vẽ gì (nhánh `ONION, MORE, null -> Unit`); `EditorSheetActions.onOnionChange`, thẻ test, 7 chuỗi đã khai báo; tham số `underlay` có nhưng không gọi; ToolLimits mới có. Commit test gồm khung rỗng, mọi tệp test của mục 3.2 (kể cả `Fakes.kt` và câu mới của `EditorScreenTest`). Trên khung rỗng thật của nhánh thử: 43 trong 95 test của 6 lớp đỏ, mỗi test đỏ vì phần chưa làm (mục 4.1); bản này thêm 1 test và sửa 4 test so với lần chạy đó, đã chạy đỏ đúng lý do trên code vòng đầu (mục 4.1, vòng hai). Mọi test có `@RunWith(AndroidJUnit4::class)`, `@GraphicsMode(NATIVE)`; test dùng `holdOnion`, `packFails`, `saveOnionOutcome = FAILED` trả lại trong `finally` (để `FAILED` hay `packFails` thì hẹn giờ thử lại mãi và `runTest` hết bộ nhớ, đã thấy trên khung rỗng).

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-8, tiêu chí 2 (đúng số khung) | Unit test | `OnionSkinTest.frames_middle_beforeAndAfter`: 2 và 1, index 5, count 10: `before = [4, 3]`, `after = [6]` |
| KB-8, tiêu chí 2 | Unit test | `OnionSkinTest.frames_atStart_noLoop_dropsOutside` (index 0: `[]`, `[1]`), `frames_atEnd_noLoop` (index 9: `[8, 7]`, `[]`) |
| KB-8, tiêu chí 3 (lặp) | Unit test | `OnionSkinTest.frames_atStart_loop_lastIsBefore` (index 0: `[9, 8]`, `[1]`), `frames_atEnd_loop_firstIsAfter` (index 9: `[8, 7]`, `[0]`) |
| KB-8, tiêu chí 3 | Unit test | `OnionSkinTest.frames_loop_fewFrames_noCurrentNoDuplicate`: lặp, 5 và 5, index 1, count 3: `[0, 2]`, `[]` |
| KB-8, tiêu chí 2 | Unit test | `OnionSkinTest.frames_offOrSingleFrame_empty`: tắt cho `NONE`; đối chứng bật không rỗng; `count = 1` rỗng; `framesBefore = 0`: `before` rỗng, `after = [6]` |
| KB-8, tiêu chí 2 (màu, độ mờ) | Unit test, `NATIVE` | `OnionSkinTest.draw_tintsWithColorAndOpacity`: mặt nạ `ALPHA_8` 10 x 10 có (2,2) đục (vẽ bằng `drawRect(2, 2, 3, 3)`), vẽ lên ảnh trắng; `before` `#FF5A5F` 100%: (2,2) đúng màu (lệch mỗi kênh tối đa 2), (8,8) trắng; 45%: mỗi kênh `255 + (c - 255) * 0,45` (lệch tối đa 3); `after` `#3D8BFF` 45% tương tự. Thông báo lỗi ghép bằng `"%s: ...".format(message, ...)` (tên có `%` làm hỏng `format` nếu ghép thẳng) |
| Bóng nằm dưới layer, trên nền, ở mọi nhánh vẽ | Unit test, `NATIVE` | `FrameContentTest.draw_underlay_betweenBackgroundAndLayers`: layer dưới có ô xanh lá (0..10); `underlay` tô đỏ; bốn cách vẽ (thường, cục tẩy đang kéo, tẩy mọi layer, vùng chọn đang kéo `activeOverlay = {}`): (5,5) xanh lá, (100,200) đỏ, (155,350) dưới cục tẩy vẫn đỏ (cục tẩy chỉ xóa layer, không xóa bóng); đối chứng không `underlay`: (100,200) trắng |
| KB-8, tiêu chí 2 (hình khung lân cận) | Unit test repository | `DefaultEditorRepositoryTest.loadOnionSkin_drawsVisibleLayersOfFrames`: dự án 3 khung, layer A, B (B ẩn); ô khung 0 A có điểm (1,1), ô khung 2 B có điểm (3,3); `OnionFrames([0], [2])`: `before` alpha 255 ở (1,1), cỡ 1080 x 1920, cả hai ảnh `Bitmap.Config.ALPHA_8`, `before.byteCount == 1080 * 1920`; `after` alpha 0 ở (3,3), ô B không được đọc; đối chứng B hiện: `after` alpha 255 ở (3,3) |
| KB-8, tiêu chí 2 (nét chưa lưu) | Unit test repository | `loadOnionSkin_prefersEditedAndInMemory`: ô đã lưu của khung 0 và 2 chỉ có điểm (9,9); `edited` khung 0 có (2,2); `inMemory` khung 2 (`sampleFrameContent` với ảnh có (4,4)): `before` 255 ở (2,2), 0 ở (9,9); `after` 255 ở (4,4), 0 ở (9,9); `store.fileReads` rỗng; ảnh của khung trong bộ nhớ không bị `recycle` |
| KB-8, tiêu chí 2 | Unit test repository | `loadOnionSkin_emptyLists_nullImages`: `NONE` cho hai `null`, không đọc tệp; đối chứng `OnionFrames([0], [])`: `before != null`, `after == null` |
| Lỗi đọc | Unit test repository | `loadOnionSkin_storeFails_throwsIOException` |
| Hủy giữa chừng (nên sửa 2 của lần rà soát trước) | Unit test repository | `loadOnionSkin_cancelled_stopsDecoding`: dự án 3 khung, 2 layer hiện, `OnionFrames([0, 1, 2], [])`; `ReadOnlyStore.onFileRead` hủy job ở lần đọc đầu (store không treo, nên chỉ `ensureActive` của repository dừng được): job bị hủy, `fileReads.size == 1`; đối chứng không hủy: 6 lần đọc. Đã thử bỏ `ensureActive`: đỏ `expected:<1> but was:<6>` |
| Cài đặt tự lưu (spec, mục 6) | Unit test repository | `saveOnionSkin_writesOnlyOnionSkin`: đọc lại có `onionSkin` mới, phần còn lại bằng `project.copy(onionSkin = ...)`; `saveOnionSkin_missingProject_gone_failuresMapped`: `GONE`, `NO_SPACE`, `FAILED` và log `Onion skin not saved: IOException` |
| KB-8, tiêu chí 1 (mặc định) | Unit test ViewModel | `EditorOnionTest.newProject_defaults`: `sampleProject(onionEnabled = false)` mở ra có `OnionSkinSettings()` (tắt, 2, 1, 45, không lặp), `onion == null`, không lời gọi `loadOnionSkin`; đối chứng bật thì đọc lại bật và có 1 lời gọi |
| Mở dự án dựng bóng | Unit test ViewModel | `EditorOnionTest.open_drawsOnionOfOpenFrame`: lời gọi duy nhất có `OnionFrames([], [1])`, `onion` là ảnh fake trả, `onionShown` |
| KB-8, tiêu chí 2 | Unit test ViewModel | `change_updatesProjectAndChip`: khung 6 (index 5), đổi 3 và 2: `project.onionSkin` 3 và 2, `UNSAVED`, lời gọi cuối `OnionFrames([4, 3, 2], [6, 7])`, log `Onion: enabled=true before=3 after=2 opacity=45 loop=false` |
| Giới hạn | Unit test ViewModel | `change_clampsValues`: 9 thành 5, -1 thành 0, 0% thành 10, 120% thành 100 |
| Không đổi thì không làm gì | Unit test ViewModel | `sameSettings_nothingChanges`: cùng cài đặt không thêm lời gọi, vẫn `SAVED`; đối chứng `loop` đổi thì `UNSAVED` |
| Chỉ đổi độ mờ không dựng lại | Unit test ViewModel | `opacityChange_noReload`: `opacityPercent` thành 60, số lời gọi giữ nguyên, `onion` cùng đối tượng |
| KB-8, tiêu chí 3 qua ViewModel | Unit test ViewModel | `loopChange_reloads`: bật lặp ở khung 1: thêm 1 lời gọi `OnionFrames([47, 46], [1])` |
| Đổi khung dựng lại bóng, mỗi lúc một lần dựng, kết quả cũ về muộn | Unit test ViewModel | `frameChange_reloadsForNewFrame`: `holdOnion`; chạm khung 4: `onion == null`, `onionShown == false`; chạm khung 6: chỉ một lời gọi mới `([2, 1], [4])` (lời gọi cho khung 6 chờ lời gọi đã hủy nhả khóa); mở cổng lời gọi đó (về muộn): `onion` vẫn `null`, rồi mới có lời gọi `([4, 3], [6])`; mở cổng nó: `onion` là kết quả của nó, `frameIndex == 5`. Trên code vòng đầu (không khóa) đỏ `expected:<2> but was:<3>` |
| Kết quả về muộn khi đổi cài đặt (nên sửa 3 của lần rà soát thứ hai) | Unit test ViewModel | `settingsChange_lateResultIgnored`: `holdOnion`; `framesAfter` 2 rồi 3: một lời gọi; thả nó: `onion` vẫn là bóng trước đó (không phải kết quả về muộn), lời gọi sau có `([], [1, 2, 3])`; thả lời gọi sau: `onion` là kết quả của nó; đối chứng: đổi `framesBefore` rồi tắt trong lúc giữ, thả lời gọi: `onion` vẫn `null`, `onionShown == false`. Bỏ `ensureActive()` sau `loadOnionSkin`: đỏ (`expected same` bóng trước, là kết quả về muộn) |
| Bóng có nét vừa vẽ của khung vừa rời (điểm chặn 1 của lần rà soát trước) | Unit test ViewModel | `frameChange_includesStrokesOfFrameLeft`: `holdPack`, vẽ ở khung 1, chạm khung 2: chưa có lời gọi mới; `releasePack`: thêm đúng 1 lời gọi `([0], [2])`, `edited[frame 1]` có layer đã vẽ. Đã thử bỏ vòng chờ `packJobs`: đỏ `expected:<1> but was:<2>` (gọi trước khi đóng gói xong). Đối chứng `frameChange_nothingDrawn_noEditedCells`: không vẽ thì `edited` rỗng |
| Khung không đóng gói được (T-061) | Unit test ViewModel | `frameChange_unpackedFrameGivenInMemory`: `packFails`, vẽ ở khung 1, chạm khung 2: lời gọi cuối có `inMemory = {frame 1}`, `edited` rỗng |
| Layer (T-027) | Unit test ViewModel | `layerVisibility_reloads` (`sampleLayersProject`): ẩn hiện layer +1 lời gọi; chọn layer, đổi thứ tự không thêm; thêm layer +1; hoàn tác thêm layer +1 |
| Tắt thì không vẽ | Unit test ViewModel | `off_clearsImages`: trước hết `onion != null`, `onionShown`; tắt: `onion == null`, `onionShown == false`, không lời gọi mới; đổi khung khi tắt cũng không |
| Lỗi không dừng app (T-061) | Unit test ViewModel | `loadFails_noOnion_canStillDraw` (`IOException`: `onion == null`, khung vẫn mở, không hiệu ứng, vẽ được, log `Onion: not drawn IOException`); `loadOutOfMemory_noOnion_noCrash` (`OutOfMemoryError`, log `Onion: not drawn OutOfMemoryError`; đối chứng hết lỗi thì khung sau có bóng) |
| Tự lưu cài đặt | Unit test ViewModel | `change_savedByRound`: sau 25 001 ms `onionSaves == [cài đặt mới]`, `SAVED`, không ghi ô hay layer; vòng sau (do một nét) không ghi lại. `change_saveFails_retriedAndReported`: `FAILED`, một `SaveFailed(FAILED)`; trả `SAVED` thì vòng sau ghi lại cùng cài đặt, `SAVED` (trả lại trong `finally`) |
| Mở lại dự án giữ cài đặt | Unit test ViewModel | `recreatedViewModel_keepsSaved`: sau vòng lưu, ViewModel mới có 1, 4, 70% |
| KB-8, tiêu chí 1 | Compose UI test | `EditorOnionSheetTest.chip_opensOnionSheet` (`EditorScreen`: chạm chip gọi `onSheetOpen(ONION)`, không `onComingSoon`); `chip_throughViewModel_opensSheet` (`EditorRoute` với `EditorViewModel` thật và `FakeEditorRepository`: chạm chip thì trong `SHEET` có "Onion skin", "Show onion skin") |
| KB-8, tiêu chí 1 (chữ thiết kế) | Compose UI test | `sheet_showsDesignTexts`: trong `SHEET` có "Onion skin", "Show onion skin", "Frames before", "Frames after", "Opacity", "45%", "Before", "After", "Loop at the ends"; chữ gộp của `ONION_BEFORE` chứa "2", `ONION_AFTER` chứa "1"; `ONION_SHOW` `On`, `ONION_LOOP` `Off` |
| KB-8, tiêu chí 1 | Compose UI test | `controls_reportChange`: công tắc hiện gửi `enabled = false`; vuốt `ONION_BEFORE` tới mép phải gửi `framesBefore = 5`; `performScrollTo` rồi chạm `ONION_LOOP` gửi `loop = true` |
| KB-8, tiêu chí 2 (chip theo số chọn) | Compose UI test | `chip_followsSettings`: `EditorRoute` với ViewModel thật, `onOnionChange(enabled, 3, 0)`: chữ gộp của chip là "Onion 3 · 0" (khung rỗng còn "Onion 2 · 1") |
| KB-8, tiêu chí 1 (màu ô) | Compose UI test, `NATIVE`, điểm ảnh của `decorView` | `swatches_showThemeColors`: tâm `ONION_BEFORE_COLOR` `#FF5A5F`, tâm `ONION_AFTER_COLOR` `#3D8BFF` (lệch tối đa 2), sáng rồi tối (một `setContent`, đổi theme qua `mutableStateOf`) |
| KB-8, tiêu chí 2 (canvas) | Compose UI test, `NATIVE`, điểm ảnh | `canvas_drawsOnionUnderFrame`: `frame = sampleFrameContent()`, `onion = OnionImages(before = ảnh ALPHA_8 đục nửa trái, after = null)`, độ mờ 100: điểm ở 1/4 bề ngang `CANVAS` là `#FF5A5F` (lệch tối đa 3), ở 3/4 trắng; đối chứng cùng ảnh mà tắt: 1/4 trắng |
| Màn hình thấp | Compose UI test `w360dp-h640dp` | `smallWindow_loopReachable`: `performScrollTo` tới `ONION_LOOP` thì nó nằm trong `SCREEN`, `SHEET_CLOSE` cũng vậy |
| Đúng thiết kế | Screenshot test cùng tên ảnh thiết kế, `en-w411dp-h891dp-xxhdpi`, `statusBar = DesignStatusBar` | `EditorScreenScreenshotTest.onionSettings_light`, `onionSettings_dark`: `captureRoboImage("src/test/screenshots/EditorScreen_onion-settings_light.png") { OnionScreen(...) }` và `_dark.png`; `OnionScreen`: `sampleProject()` (48 khung, khung 12, bật, 2, 1, 45%), `sheet = ONION`, layer trên cùng có quả bóng ở `DesignBall` và đường đất, `onion = OnionImages(before = bóng ở y 1035, after = bóng ở y 648,75)`, hai ảnh vẽ bằng `ball(..., config = Bitmap.Config.ALPHA_8)` (tham số `config` mới của hàm phụ `ball`, mặc định `ARGB_8888` cho ô của khung) (tâm (144, 276) và (144, 173) dp của canvas 288 dp, 3,75 px mỗi dp; bán kính 105 px, nét 15 px như `DesignBall`). `scripts/design-compare.sh editor` (trên nhánh thử: sáng 7,1%, tối 12,2% điểm ảnh khác, cùng mức các bảng khác) và rà soát độc lập theo mục 7 của mẫu thiết kế. Lệch chấp nhận trước: dải ảnh quảng cáo (test không có quảng cáo, như mọi ảnh khác); núm ba thanh trượt ở 40%, 20%, 39% thay vì cùng khoảng 29% (câu hỏi 5); hai hàng công tắc cao 48 dp (vùng chạm tối thiểu, như mọi `SwitchRow`) thay vì 32 dp, nên bảng cao hơn thiết kế khoảng 32 dp |
| Ảnh thiết kế của ticket khác | Screenshot test | Ảnh thiết kế của ticket khác (T-018, T-022 đến T-028, T-030 đến T-041, T-060, T-062): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` |
| Ảnh chuẩn có sẵn không đổi | Screenshot test có sẵn | Ảnh chuẩn có sẵn không ghi lại (lý do ở mục 3.5). Lệnh ghi ảnh của module ghi lại mọi ảnh: trên nhánh thử ba ảnh `EditorScreen_layers_*` đổi vì nhiễu vẽ và `verifyRoborazziDebug` vẫn qua với ảnh cũ; phiên trả mọi ảnh ngoài ba ảnh `onion-settings` bằng `git checkout -- <ảnh>`, rồi `git status --short -- '*/src/test/screenshots/*'` chỉ còn ba ảnh mới |
| Màn hình thấp | Screenshot test `w360dp-h640dp-xxhdpi` | `onionSettings_small`: `EditorScreen_onion-settings_small.png` |
| KB-8, tiêu chí 1 trên app thật | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-025-hinh-va-chu.txt`) | Đoạn thêm vào cuối (sau `shot select`): `tap id=editor_onion`, `wait id=editor_sheet 10`, `expect str=editor_sheet_onion`, `expect str=editor_onion_show`, `expect str=editor_onion_before_frames`, `expect str=editor_onion_after_frames`, `expect text="45%"`, `expect str=editor_onion_loop`, `expect_no text="Coming soon"`, `shot onion`, `back`, `wait id=editor_canvas 10`, `expect_no id=editor_sheet`; dòng `criterion:` thêm "(T-029) chạm chip onion skin thì bảng "Onion skin" mở với ... (ảnh `onion`), Back đóng bảng mà không rời màn vẽ". 13 dòng lệnh, khoảng 10 giây; không tăng `timeout: 250`. `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-025-hinh-va-chu.txt` qua trên nhánh thử |
| KB-8, tiêu chí 2, 3 trên nét vẽ thật, tốc độ trên máy | Kiểm tra thủ công (máy thật: cần vẽ nhiều khung bằng ngón tay rồi nhìn màu bóng, thêm khung là T-030 chưa có; đo thời gian dựng bóng trên máy thật) | Dev mở một dự án nhiều khung (khôi phục từ tệp `.frameloop`), bật onion skin: khung trước đỏ, khung sau xanh, đổi số khung và độ mờ thấy đổi theo; bật lặp ở khung đầu thấy khung cuối màu đỏ; đổi khung liên tục không giật; `adb logcat -v threadtime \| grep ' VGL\.'` không có `Onion: not drawn` |

**Ngoại lệ viết test trước:** đoạn thêm vào tệp kịch bản `app/src/deviceScenarios/T-025-hinh-va-chu.txt` (chạy ở `device-session` cuối phiên, không "thất bại trước" được); 7 chuỗi tài nguyên (khung rỗng đã khai báo để test biên dịch).

### 4.1. Chạy thử

E là 2: dựng ảnh bóng từ ô của khung khác và vẽ ảnh `ALPHA_8` theo màu của `Paint` (vòng đầu: `PorterDuffColorFilter`) chưa dùng ở đâu trong `feature/`, `core/`. Chạy thử cả plan, 2026-12-19, máy dev macOS, worktree `../draw-animation-t029trial`, nhánh `trial/T-029-onion-skin` tách từ `origin/main` 15f1dd3, đã đẩy lên `origin` (tham khảo, không PR).

- **Commit test** 3768d0a (khung rỗng của mục 4 và mọi tệp test): `./gradlew :feature:editor:testDebugUnitTest --tests '*OnionSkinTest*' --tests '*EditorOnionTest*' --tests '*EditorOnionSheetTest*' --tests '*DefaultEditorRepositoryTest*' --tests '*FrameContentTest*' --tests '*EditorScreenTest*' --max-workers=2`: 95 test, 43 đỏ, đều vì phần chưa làm: 8 test `OnionSkinTest` (danh sách rỗng, không tô); 7 test repository mới (`Required value was null`, `expected:<GONE> but was:<SAVED>`, cancel không đọc gì); 18 test `EditorOnionTest` (không lời gọi `loadOnionSkin`, cài đặt không đổi, `onionSaves` rỗng); 8 test `EditorOnionSheetTest` (không có bảng, chip không mở, canvas trắng `expected #FFFF5A5F, was #FFFFFFFF`, chip còn "Onion 2 · 1"); `FrameContentTest.draw_underlay_...` (`ffffffff` thay `ffff0000`); `EditorScreenTest.notBuiltControls_callComingSoon` (`expected:<4> but was:<5>`). Hai lỗi của chính test lộ ra ở lần này và đã sửa trong commit test: chuỗi `format` có `%` trong tên, và `packFails` không trả lại làm hẹn giờ thử lại mãi tới `OutOfMemoryError: Java heap space`.
- **Commit code** 7262183: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun --max-workers=2`: 661 test (gồm test đo tạm), 0 đỏ; ba ảnh `onion-settings` mới, ba ảnh `EditorScreen_layers_*` đổi vì nhiễu và đã trả về. Ảnh `onion-settings_light` đã mở xem cạnh ảnh thiết kế: cùng bố cục, bóng xanh trên quả bóng, bóng đỏ dưới (bị bảng che phần lớn, như thiết kế), lệch như mục 4.
- **Kiểm lại hai điểm chặn của lần rà soát trước bằng test thật:** (1) bỏ vòng chờ `packJobs` trong `loadOnion`: `frameChange_includesStrokesOfFrameLeft` đỏ (`expected:<1> but was:<2>`); (2) bỏ `ensureActive` trong `shadow`: `loadOnionSkin_cancelled_stopsDecoding` đỏ (`expected:<1> but was:<6>`). Trả code về, cả hai xanh. Điểm chặn 2 cũ (E chấm sai, chưa chạy thử): E = 2, đã chạy thử cả plan và `check.sh` dưới đây.
- **`scripts/check.sh` vòng đầu** (`perl -e 'alarm shift; exec @ARGV' 3000 scripts/check.sh`): lần đầu trên 7262183 dừng ở ktlint (`condition-wrapping` ở điều kiện `||` nhiều dòng của `onOnionChange`, `class-signature` ở `OnionLoad` của `Fakes.kt`; mục 3.1 đã ghi cách viết đúng); sửa ở 2e30a26, lần hai "Cổng chất lượng: QUA": 4102 test JVM, 0 lỗi (`:feature:editor` 660), 218 ảnh.
- **Vòng hai, theo rà soát độc lập thứ hai.** Commit test 01fad75 (mặt nạ `ALPHA_8` của `OnionSkinTest`, câu `ALPHA_8` và `byteCount` của repository, `frameChange_reloadsForNewFrame` viết lại, `settingsChange_lateResultIgnored` mới, điểm dưới cục tẩy của `FrameContentTest`) chạy trên code 2e30a26: 66 test của 4 lớp, 3 đỏ đúng lý do (`expected:<ALPHA_8> but was:<ARGB_8888>`; hai test ViewModel `expected:<2> but was:<3>`, tức lời gọi mới không chờ lời gọi đã hủy). `draw_tintsWithColorAndOpacity` với mặt nạ `ALPHA_8` qua ngay cả với `PorterDuffColorFilter` cũ, và qua với cách mới (`Paint.color`). Commit code 3a27b39: toàn module 661 test, 0 đỏ; lần chạy đầu của code này đỏ `canvas_drawsOnionUnderFrame` và ảnh `onion-settings` ra bóng xám, vì dữ liệu test còn là ảnh ARGB (vẽ bằng màu của chính nó): dữ liệu bóng của hai test đó đổi sang `ALPHA_8` (mục 4), hai ảnh `onion-settings` sáng, tối ghi lại và đã mở xem: bóng xanh, đỏ như vòng đầu. Bỏ `ensureActive()` sau `loadOnionSkin`: `settingsChange_lateResultIgnored` đỏ; trả về thì xanh.
- **Số đo** (test tạm không commit trong `DefaultEditorRepositoryTest`, Robolectric `NATIVE` trên CPU của máy dev, dự án 48 khung 1080 x 1920, 2 layer, mỗi ô 20 vòng tròn, PNG khoảng 160 KB). Cách chính (`ALPHA_8`): mỗi ảnh bóng `byteCount` 2 073 600 byte, hai ảnh 4,1 MB; lúc dựng thêm một ô đang giải mã 8,3 MB, đỉnh khoảng 12,4 MB, và nhờ `onionLock` đỉnh này không chồng khi đổi khung nhanh. `loadOnionSkin` 2 trước 1 sau (6 ô): 41 đến 48 ms; 5 trước 5 sau (20 ô): 138 đến 143 ms (chạy trên `Dispatchers.Default`, không chặn luồng chính). Vẽ hai bóng lên canvas 1080 x 1920: khoảng 1,1 ms mỗi khung hình; `FrameContent.draw` một khung 1,1 ms không bóng, 2,2 ms có bóng. Vòng đầu (`ARGB_8888` và `PorterDuffColorFilter`, cách dự phòng của mục 3.4): 16,6 MB, đỉnh khoảng 25 MB một lần dựng (khoảng 50 MB nếu hai lần dựng chồng, trước khi có khóa); dựng 41 đến 60 ms và 133 đến 136 ms; vẽ hai bóng 2,7 ms, khung có bóng 3,8 ms. Đây là số của Skia CPU trên máy dev; trên máy thật canvas của Compose vẽ bằng GPU nên phần vẽ thường nhanh hơn, phần giải mã PNG thường chậm hơn: đo lại trên máy thật là bước thủ công cuối của mục 4 (câu hỏi 4).
- **`scripts/check.sh` vòng hai** trên 3a27b39: "Cổng chất lượng: QUA", 4103 test JVM, 0 lỗi (`:feature:editor` 661, `:app` 238), 218 ảnh screenshot, ktlint và lint qua; `git status` sạch sau lần chạy.
- **Lấy tệp từ nhánh thử:** phiên chạy `git fetch origin trial/T-029-onion-skin` rồi `git show FETCH_HEAD:<tệp>` từng tệp Kotlin, chuỗi và kịch bản của mục 3.2 (không `git checkout <rev> -- <thư mục>`: kéo theo bản cũ của tệp mà T-064, T-028 chạy trước đã sửa); tệp mà task trước đã sửa (mục 6) thì áp phần T-029 bằng tay, không ghi đè. Không chép ảnh chuẩn hay `_compare.png` từ nhánh thử (vẽ trên macOS): phiên tự ghi trên máy của mình; tệp nhị phân so SHA-256 nếu cần so. Không xóa nhánh `trial/*` trước khi phiên xong.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không quảng cáo, không quyền, không SDK, không sửa `:core:*`, build hay CI; `project.json` không đổi định dạng (chỉ ghi lại trường `onionSkin` có sẵn qua `ProjectRepository.save`).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module nhưng nhiều phần: 1 tệp Kotlin mới, 10 tệp Kotlin sửa ở main, 2 tệp chuỗi, 3 tệp test mới, 6 tệp test sửa, 3 ảnh chuẩn, 3 tệp của `design/review`, 1 tệp kịch bản (29 tệp); giao diện `EditorRepository`, `EditorUiState.Ready`, `FrameContent.draw`, `EditorSheetActions`, `EditorTimeline` đổi |
| B. Độ rõ của yêu cầu | 2 | Spec `confirmed`, có thiết kế. Còn điều ảnh hưởng cách làm: tiêu chí "đang phát" chưa có chỗ để làm (câu hỏi 1), ô màu có đổi được không (câu hỏi 2), độ mờ theo khoảng cách (câu hỏi 3), dải thanh trượt (câu hỏi 5), hoàn tác cài đặt (câu hỏi 6) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí trừ "đang phát" có test JVM, kể cả màu điểm ảnh; nhìn bóng trên nét vẽ thật nhiều khung và tốc độ trên máy cần dev |
| D. Ảnh hưởng chéo | 2 | Sửa tệp mà T-064 và T-028 cùng danh sách cũng sửa (mục 6), và tệp T-030, T-031, T-035, T-059 sẽ sửa (dòng thời gian, `notBuiltControls_callComingSoon`); không đổi hành vi mà feature khác dựa vào |
| E. Độ mới của kỹ thuật | 2 | Ảnh `ALPHA_8` vẽ theo màu của `Paint` và dựng ảnh bóng từ ô của khung khác dưới một `Mutex`, lần đầu trong dự án; đã chạy thử cả plan hai vòng (mục 4.1), có phương án dự phòng đã qua `check.sh`; không hạ điểm vì vẫn là kỹ thuật lần đầu |
| **Tổng** | 9 | **Mức: Cao** (`risk-scoring.md`, mục 3: tổng từ 9 là Cao, cần duyệt chéo; `cross_reviewer` để người duyệt điền) |

Ticket chấm sơ bộ `low`, cỡ S. Plan ra Cao vì phần dựng bóng, lưu cài đặt và bảng mới nằm chung một task. Đã cân nhắc tách hai task: (a) bảng "Onion skin", chip và lưu cài đặt (`EditorSheets`, `EditorTimeline`, `onOnionChange`, `saveOnionSkin`, ba ảnh chuẩn); (b) dựng và vẽ bóng (`OnionSkin.kt`, `loadOnionSkin`, `loadOnion`, `underlay`). Tách thì mỗi phần khoảng 6 và 7 điểm, nhưng (a) đứng riêng cho người dùng một công tắc "Show onion skin" không làm gì trên canvas (tiêu chí 2 chưa đạt, bản staging gây hiểu nhầm), còn (b) không có cách bật nếu thiếu (a); hai phần cùng sửa `EditorViewModel`, `EditorUiState`, `Fakes.kt`, nên tách chỉ thêm một lần ghép mà không giảm phần khó (dựng bóng, xếp lần dựng, tương tác T-061). Đề xuất giữ một task; hai vòng chạy thử đã gồm cả hai phần và qua `check.sh`. Người duyệt muốn tách thì cắt theo (a), (b) ở trên, (b) phụ thuộc (a).

## 6. Ảnh hưởng chéo

- Thứ tự chạy dự kiến của đợt: T-064, T-028, rồi T-029. Plan viết trên code của `main` (15f1dd3); phần T-029 của nhánh thử áp lên code đã có hai task trước.
- Tệp chung với T-064 (nền tay nắm vùng chọn): `EditorCanvas.kt`, hàm `drawFrame` (T-064 thêm tham số tay nắm và đổi `drawSelectionBox`; T-029 thêm tham số `onionColors` và biến `underlay` ở đầu hàm, sửa hai lời gọi `frame.draw`). Hai phần không cùng dòng, ghép bằng tay; giữ cả hai tham số.
- Tệp chung với T-028 (mở layer 6 đến 10 bằng quảng cáo): `EditorViewModel.kt` (T-028 sửa `saveLayersOf`; T-029 thêm `saveOnionOf` ngay sau nó trong `saveRound` và sửa `applyLayers`), `EditorRepository.kt`, `DefaultEditorRepository.kt` (T-028 thêm tham số của `saveLayers`; T-029 thêm hai hàm sau `saveLayers`), `EditorUiState.kt` (mỗi plan một thuộc tính của `Ready`), `EditorSheets.kt` (cùng sửa `EditorSheetActions`, `EditorSheetHost`), `EditorScreen.kt` (cùng nối hành động vào `EditorSheetActions` của `EditorRoute`), `Fakes.kt`, `DefaultEditorRepositoryTest.kt`, `EditorScreenScreenshotTest.kt` (mỗi plan thêm test và tham số của `Screen`), hai tệp `strings.xml` (cùng thêm ở cuối), `docs/features/editor/design/review/summary.md` (mỗi plan hai dòng của mình), `app/src/deviceScenarios/T-025-hinh-va-chu.txt` (cùng nối đoạn ở cuối và vào `criterion:`: đoạn T-029 đặt sau đoạn T-028). T-028 mở thêm layer: nếu nó đổi tập layer đang hiện thì đi qua `applyLayers`, nên bóng tự dựng lại; nếu T-028 đặt layer qua đường khác thì đường đó phải gọi `loadOnion()`.
- Task đã dừng: T-064 hay T-028 dừng thì T-029 không phụ thuộc chúng (không có trong `depends_on`); áp phần T-029 lên `main` như trên nhánh thử, bỏ phần ghép.
- Task sau: T-030 (dòng thời gian, thêm, xóa khung) sửa `EditorTimeline.kt`, `EditorViewModel.kt` và cùng câu `notBuiltControls_callComingSoon` (bỏ `ADD_FRAME`, `DUPLICATE`); T-030 phải gọi `loadOnion()` khi số khung hay thứ tự khung đổi. T-035 (phát) thêm "không đang phát" vào `onionShown` và test của KB-8, tiêu chí 4. T-059 (hình trong khung nhỏ) có thể dùng lại cách đọc ô của `loadOnionSkin`.
- Ngân sách kịch bản emulator: tổng `timeout:` của 8 tệp là 1630 giây, đã qua trần 1600 (ADR-0032/L1); plan không thêm tệp và không tăng `timeout`, chỉ thêm khoảng 10 giây chạy thật vào `T-025-hinh-va-chu.txt` (lần chạy gần nhất cả 8 tệp 743 giây).

**Chạy thử chồng ba task của đợt (2026-12-19, nhánh tham khảo `trial/stack-20261219`, T-064 → T-028 → T-029 gộp trên main, `check.sh` qua 4136 test).** Khi chạy sau T-064 và T-028:

- Trên code đã có T-028: layer 6 thêm qua `onExtraLayersGranted` đi qua `addLayer` → `applyLayers`, nên bóng tự dựng lại; phiên thêm test `extraLayersGranted_reloads` trong `EditorOnionTest` (thưởng ở 5 layer thì `onionLoads` tăng 1, thưởng lần hai không tăng). T-028 dừng thì bỏ test này.
- `EditorCanvas.kt`: khối khai báo màu giữ cả `handleColor` (T-064) và `onionColors`; `drawFrame` có cả `handleColor`, `onionColors`, `underlay`.
- `EditorSheets.kt`: `OnionSheetBody` và `OnionSwatch` đặt ngay trước KDoc của `LayersHeaderEnd`; giữ KDoc bản T-028 (nhắc `[layerUnlock]`). `strings.xml` (cả hai): khối T-029 sau khối T-028, cách một dòng trống.
- `app/src/deviceScenarios/T-025-hinh-va-chu.txt`: `criterion:` là câu của T-028 nối thêm câu "(T-029) …"; `timeout:` giữ 270 của T-028; đoạn T-029 sau `shot select`.
- Phiên chạy `scripts/design-compare.sh editor` và commit hai dòng `onion-settings` của `summary.md` cùng hai ảnh `_compare.png` (nhánh thử chưa có).
- Bản gộp đúng của các tệp xung đột: `git fetch origin trial/stack-20261219` rồi `git show FETCH_HEAD:<tệp>` để đối chiếu.

## 7. Điều kiện dừng riêng

- Cần đổi `OnionSkinSettings` hay `ProjectFormat` của `:core:project` (định dạng `project.json`) thì dừng.
- Test màu điểm ảnh của canvas chỉ qua được khi bóng vẽ trên các layer (không dưới) thì dừng: đó là đổi cách hiểu tiêu chí, cần người.

## 8. Câu hỏi cho người duyệt

1. KB-8, tiêu chí 4 ("Khi đang phát thì onion skin không hiện"): chưa có phát (T-035). AI đề xuất: plan này chỉ đặt `onionShown`; điều kiện "không đang phát" và test của tiêu chí này là việc của T-035, đã ghi ngay vào mục Phạm vi của `docs/features/editor/tickets/T-035-phat-thu.md` (cùng commit với plan này). Đồng ý không?
2. Ô màu "Before", "After": spec, mục 3 nhắc "màu", tiêu chí chỉ nói màu mặc định. AI đề xuất: plan này chỉ hiện màu (không bấm được); đổi màu (ví dụ mở bảng "Color" có sẵn) là ticket sau nếu cần. Mô hình đã có `beforeColorArgb`, `afterColorArgb`.
3. Độ mờ: mọi khung lân cận cùng độ mờ đã chọn (gộp thành một ảnh mỗi phía), hay khung xa mờ dần? AI đề xuất cùng độ mờ (đúng câu "độ mờ đã chọn", bộ nhớ cố định 2 ảnh).
4. Bộ nhớ và tốc độ (số đo ở mục 4.1): bật onion skin giữ thêm 4,1 MB (hai ảnh `ALPHA_8` 1080 x 1920), đỉnh khoảng 12,4 MB lúc dựng, không chồng khi đổi khung nhanh (mỗi lúc một lần dựng); dựng lại mỗi lần đổi khung mất khoảng 40 ms (2 và 1) tới 140 ms (5 và 5) trên máy dev, chạy nền; vẽ thêm khoảng 1,1 ms mỗi khung hình. AI đề xuất chấp nhận; dev đo lại trên máy thật (bước thủ công của mục 4), nhất là thời gian dựng với 5 và 5 khi đổi khung liên tục. Cách thay đã đo: ảnh ARGB với `PorterDuffColorFilter` (16,6 MB, đỉnh 25 MB, vẽ 2,7 ms), chỉ dùng nếu `ALPHA_8` sai màu trên máy của phiên (mục 3.4).
5. Dải thanh trượt: AI đề xuất "Frames before", "Frames after" `0..5`, "Opacity" `10..100` bước 1 (thiết kế đặt núm ở cùng vị trí cho cả ba nên không suy ra được dải). Với dải này núm của ảnh chuẩn nằm ở 40%, 20% và khoảng 39% chiều dài thanh, thiết kế ở khoảng 29%: AI đề xuất chấp nhận lệch này khi chạy `design-compare` và rà soát ảnh.
6. Đổi cài đặt onion skin có vào hoàn tác, làm lại không? AI đề xuất không (cài đặt xem, không phải nét vẽ; T-027 đã đặt câu tương tự cho ẩn hiện layer, câu hỏi 4 của plan đó).

### Rà soát độc lập của plan này

Lần đầu (2026-12-18): 2 điểm chặn, 8 điểm nên sửa, 5 ghi chú; đã xử lý cả 15 ở bản trước. Bản này (2026-12-19) chạy thử cả plan và kiểm lại hai điểm chặn bằng test thật (mục 4.1). Lần thứ hai (2026-12-19, sau chạy thử): 1 chặn, 3 nên sửa, 7 ghi chú; xác nhận hai điểm chặn cũ đã sửa đúng; đã xử lý cả 11:

- Chặn (tổng 9 mà ghi Trung bình): `risk_level: high`, mục 5 "Mức: Cao", ghi việc đã cân nhắc tách task và lý do giữ một task; `cross_reviewer` để trống cho người duyệt.
- Nên sửa 1 (ảnh bóng ARGB chỉ dùng alpha): ảnh `ALPHA_8` vẽ theo màu `Paint`, đã chạy đúng trên `NATIVE`; 4,1 MB thay 16,6 MB; cách cũ thành dự phòng (mục 3.4); câu hỏi 4 sửa theo số đo mới.
- Nên sửa 2 (đổi khung nhanh chồng nhiều lần dựng): `onionLock` cho mỗi lúc một lần dựng; `frameChange_reloadsForNewFrame` viết lại, đỏ trên code vòng đầu.
- Nên sửa 3 (không test nào đỏ khi bỏ `ensureActive` sau `loadOnionSkin`): `settingsChange_lateResultIgnored`, đỏ khi bỏ.
- Ghi chú: số test `EditorOnionTest` đỏ trên khung rỗng sửa thành 18; ý định của `notBuiltControls_callComingSoon` ở mục 3.5; điểm (155,350) dưới cục tẩy ở `FrameContentTest`; `Paint` giữ sẵn trong `OnionImages`; ghi chấp nhận việc job đã hủy đọc ảnh của khung vừa mở lại (mục 3.1, bước 3); dòng KB-8, tiêu chí 4 ghi vào ticket T-035 (câu hỏi 1). Ghi chú còn lại đã đúng ở bản trước.

Các mục dưới là của lần đầu.

- Chặn 1 (bóng thiếu nét của khung vừa rời vì đóng gói chạy trên `workScope`): `loadOnion` lặp chờ `packJobs` của các khung lân cận rồi mới chụp `editedCells`; `frameChange_includesStrokesOfFrameLeft` xanh, và đỏ khi bỏ vòng chờ.
- Chặn 2 (E chấm 1 sai, chưa chạy thử): E = 2, tổng 9; chạy thử cả plan và `scripts/check.sh` (mục 4.1). Câu hỏi "duyệt khi chưa chạy `check.sh`" của bản trước bỏ.
- Nên sửa 1 đến 8 và 5 ghi chú của lần đầu giữ như bản trước, nay đã chạy trên nhánh thử: map chụp trên luồng chính; `ensureActive` trước mỗi ô (test hủy đỏ khi bỏ); `goToFrame` đặt `onion = null`; các câu đối chứng để test đỏ trên khung rỗng; ảnh `onion-settings` vẽ hai vòng theo `design/context`; dùng lại `editor_slider_opacity`, `editor_percent`; lệch núm ghi trước.
- Đổi so với bản trước khi chạy thử: ô màu không có `contentDescription` (chữ cạnh nó đã nói), vẫn 7 chuỗi; `applyLayers` dựng lại khi tập layer đang hiện đổi (thêm layer và hoàn tác cũng vào); thêm test `open_drawsOnionOfOpenFrame`, `sameSettings_nothingChanges`, `loopChange_reloads`, `frameChange_nothingDrawn_noEditedCells`, `frameChange_unpackedFrameGivenInMemory`, `loadOutOfMemory_noOnion_noCrash`, `loadOnionSkin_storeFails_throwsIOException`, `chip_throughViewModel_opensSheet`; mục 3.2 thêm ba tệp `design/review`; bảng cao hơn thiết kế khoảng 32 dp vì công tắc 48 dp (mục 4).

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261219-01 ngày 2026-12-19, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261219-01: ticket T-064, plan T-064, T-028, T-029 và danh sách RUN-20261219-01, bắt đầu phiên khi merge; xác nhận phần spec editor đổi theo plan T-028; đồng ý mọi đề xuất ở mục 8 của các plan; đổi ticket T-028 sang cỡ M, ticket T-029 sang cỡ M, rủi ro high; đóng PR #112 và #113. Tôi vừa duyệt vừa duyệt chéo T-028 và T-029 vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất. Ticket đổi sang cỡ M, rủi ro high.

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ. -->

### RUN-20261219-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #118, commit merge `0b07477`, 2026-12-19 10:23 UTC).
- **Nhánh, PR:** `claude/T-029-onion-skin`, PR #118. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:**
  - Phiên con làm bước 3 tới 5 trong worktree `../task-T-029`.
  - Từng tệp lấy từ nhánh thử chồng `trial/stack-20261219` (c672425). Trước khi chép, phiên con xem diff của từng tệp: chỉ có phần T-029 thêm vào, không đảo phần của T-064 hay T-028.
  - Commit test kèm khung rỗng `57b14d3`; commit code, ảnh và kịch bản `efba639`. Sau commit code, mọi tệp Kotlin, chuỗi và kịch bản giống hệt nhánh chồng.
  - Ba ảnh chuẩn `EditorScreen_onion-settings_{light,dark,small}` do phiên tự ghi trên Linux. Không ảnh có sẵn nào đổi, không phải trả ảnh nào.
  - `design-compare.sh editor`: sáng 7,1 %, tối 12,3 %; chỉ đổi hai dòng `onion-settings`.
  - `device-scenario.py check` trên `T-025-hinh-va-chu.txt` qua; `timeout: 270` giữ nguyên.
  - Không phải chuyển sang phương án dự phòng (mục 3.4): bóng `ALPHA_8` ra đúng màu trên Robolectric `NATIVE` của Linux.
- **Test viết trước:** 99 test của 6 lớp, 45 đỏ đúng lý do:
  - `OnionSkinTest` 8, `EditorOnionTest` 20 (gồm `extraLayersGranted_reloads`), `EditorOnionSheetTest` 8;
  - `DefaultEditorRepositoryTest` 7 test mới;
  - `FrameContentTest.draw_underlay_betweenBackgroundAndLayers`;
  - `EditorScreenTest.notBuiltControls_callComingSoon` (viết lại theo mục 3.5).

  Không test nào qua ngay, nên 0 test phải viết chặt thêm. Test JVM mọi module trên khung rỗng: chỉ 45 test này đỏ.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 6 ghi chú:
  1. KB-8 tiêu chí 4 ("đang phát thì không hiện") để cho T-035, theo câu hỏi 1.
  2. Bóng cũ hiện thêm khoảng 40 tới 140 ms khi đổi cài đặt; đây là hành vi có chủ đích.
  3. `loadOnion` chỉ bắt `IOException` và `OutOfMemoryError`. Rà soát không dựng được trường hợp lỗi khác.
  4. Tên biến `layersOk` nay gồm cả kết quả lưu onion skin.
  5. `OnionColorGap = 12.dp` viết cứng vì `Spacing` không có mức 12.
  6. Các lệch thiết kế đều nằm trong danh sách đã chấp nhận trước, hoặc thuộc `SwitchRow` dùng chung.
- **Kết quả CI:**
  - `scripts/check.sh` trên máy: "Test JVM: 4136 test, 0 lỗi. Ảnh screenshot: 221", "Cổng chất lượng: QUA".
  - `pr-check` 50474263333 xanh, một vòng.
  - `main-guard` 50475864028 xanh (guard, ui-test).
- **Lệch so với plan:**
  - Không có phần ngoài mục 3.2, không có thay đổi ở tệp test sau commit test.
  - Test cũ viết lại theo ADR-0031 đúng câu viết sẵn ở mục 3.5: `EditorScreenTest.notBuiltControls_callComingSoon`.
    - Câu cũ: onion skin gọi "Coming soon".
    - Câu mới: `notBuilt` gồm `PLAY`, `FPS`, `DUPLICATE`, `ADD_FRAME`; chạm `ONION` không tăng `comingSoonCalls`, vẫn là 4.
- **Việc còn lại:** KB-8 tiêu chí 4 ở T-035.
- **Cần người xem:**
  - Ba ảnh chuẩn `onion-settings` mới.
  - Bước tay ở mục 4: xem bóng trên nét vẽ thật và tốc độ dựng bóng trên máy thật.
