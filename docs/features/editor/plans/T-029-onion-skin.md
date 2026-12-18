---
ticket: T-029
title: Onion skin
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 8                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: medium           # low | medium | high
token_estimate: 18.9M        # trung vị cỡ M của scripts/token-usage.py estimate (24 task); ticket ghi S nhưng phạm vi thật cỡ M (mục 5, A)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-029: ONION SKIN

## 1. Tóm tắt

Chip onion skin của dòng thời gian mở bảng "Onion skin" (trạng thái `onion-settings` của thiết kế): công tắc hiện, số khung trước, số khung sau, độ mờ, hai ô màu, công tắc lặp ở hai đầu. Cài đặt nằm trong `Project.onionSkin` có sẵn, ghi vào `project.json` qua vòng lưu như layer của T-027. Khi bật, canvas vẽ dưới các layer của khung hiện tại hai ảnh "bóng": hình của các khung trước tô màu `onionPrevious`, của các khung sau tô màu `onionNext`, với độ mờ đã chọn. Kiểm chứng bằng unit test của hàm chọn khung, của ViewModel (đổi cài đặt, nạp bóng, lưu), của repository (dựng bóng, lưu), test giao diện của bảng và màu điểm ảnh trên canvas, hai ảnh chuẩn cùng tên thiết kế và một ảnh khung thấp.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-8 | Khi chạm chip onion skin thì bảng "Onion skin" mở: công tắc "Show onion skin", "Frames before" (mặc định 2), "Frames after" (mặc định 1), "Opacity" (mặc định 45%), màu "Before" (đỏ) và "After" (xanh), công tắc "Loop at the ends". | Bảng ở đáy như các bảng khác (`EditorSheet.ONION`, `SheetFrame`). Mặc định là mặc định của `OnionSkinSettings` (đã đúng 2, 1, 45, tắt, không lặp). Hai ô màu chỉ hiện màu (`onionPrevious`, `onionNext` của theme khi `beforeColorArgb`, `afterColorArgb` là `null`); chạm ô màu không làm gì trong plan này (câu hỏi 2). |
| KB-8 | Khi bật onion skin thì các khung trước hiện mờ màu đỏ, các khung sau hiện mờ màu xanh, đúng số khung và độ mờ đã chọn; chip hiện "Onion 2 · 1" theo số đã chọn. | Hình của mỗi khung lân cận (các layer đang hiện, không nền) thành một bóng một màu; mọi khung trước gộp vào một ảnh, mọi khung sau vào một ảnh, vẽ với độ mờ `opacityPercent` dưới các layer của khung hiện tại, trên nền. Mọi khung lân cận cùng độ mờ (câu hỏi 3). Chip đã hiện "Onion b · a" từ T-018; nay đổi theo số chọn trên bảng. |
| KB-8 | Khi bật "Loop at the ends" và đứng ở khung đầu thì khung cuối hiện như khung trước (và ngược lại). | Chỉ số khung lân cận quay vòng theo số khung khi `loop`; không bao giờ gồm khung hiện tại; một khung không hiện hai lần (đã là khung trước thì không là khung sau). Không lặp thì bỏ chỉ số ngoài `0 until frames.size`. |
| KB-8 | Khi đang phát thì onion skin không hiện. | Chưa có phát: nút phát còn "Coming soon", phát là T-035. Plan này đặt một điểm duy nhất quyết bóng có vẽ không (`EditorUiState.Ready.onionShown`), T-035 thêm điều kiện đang phát vào đó và viết test của tiêu chí này (câu hỏi 1). |

Thiết kế tham chiếu: `features/editor/design/README.md`, ảnh `design/screens/EditorScreen_onion-settings_light.png`, `EditorScreen_onion-settings_dark.png`; số liệu `design/context/EditorScreen_onion-settings_light.md`, `_dark.md` (bảng 411 x 444 nền `surfaceContainerHigh`, đầu bảng 48, thân lề 24, cách nhau 16; công tắc 52 x 32; thanh trượt dùng `EditorSlider` có sẵn; ô màu 36 với đĩa 28 và vòng 2, như `Swatch` có sẵn).

ADR liên quan: ADR-0001 (feature chỉ phụ thuộc core), ADR-0019 (log), ADR-0020 (thiết kế, screenshot cùng tên), ADR-0031 (mục 3.5), ADR-0029.

## 3. Giải pháp

### 3.1. Cách làm

Làm theo mẫu bảng "Layers" của T-027 (bảng ở đáy, cài đặt của dự án ghi lại qua vòng lưu) và cách vẽ ô của `FrameContent`.

1. **Chọn khung (hàm thuần).** Tệp mới `drawing/OnionSkin.kt`:
   - `data class OnionFrames(val before: List<Int>, val after: List<Int>)` và `fun onionFrames(settings: OnionSkinSettings, index: Int, count: Int): OnionFrames`. `before` là `index - 1, index - 2, ...` (tới `framesBefore` khung), `after` là `index + 1, ...` (tới `framesAfter`). Khi `loop`, chỉ số quay vòng (`Math.floorMod`); không lặp thì bỏ chỉ số ngoài dải. Bỏ `index`, bỏ chỉ số trùng, `after` bỏ chỉ số đã có ở `before`. `count <= 1` hay `enabled == false` cho hai danh sách rỗng.
   - `class OnionImages(val before: Bitmap?, val after: Bitmap?)`: bóng đã dựng, ARGB_8888 cỡ canvas, kênh alpha giữ hình, màu không dùng. `fun draw(canvas, beforeArgb, afterArgb, opacityPercent)`: mỗi ảnh vẽ bằng `Paint` có `colorFilter = PorterDuffColorFilter(argb, PorterDuff.Mode.SRC_IN)` và `alpha = opacityPercent * 255 / 100`. Hai ảnh thay vì một ảnh mỗi khung để bộ nhớ không tăng theo số khung (tối đa 2 ảnh cỡ canvas, câu hỏi 4).
   - `fun OnionSkinSettings.beforeColor(theme: Int)`, `afterColor(theme: Int)`: `beforeColorArgb ?: theme`.
2. **Dựng bóng (repository).** `EditorRepository` thêm:
   - `suspend fun loadOnionSkin(project: Project, frames: OnionFrames, edited: Map<FrameId, Map<LayerId, ByteArray>>, inMemory: Map<FrameId, FrameContent>): OnionImages`. Với mỗi khung: ô của layer đang hiện (`visible`), lấy theo thứ tự `inMemory` (khung chưa đóng gói được, T-061), rồi PNG trong `edited`, rồi ô đã lưu; mỗi ô giải mã một lần rồi vẽ lên ảnh bóng (`before` hay `after`) bằng `drawBitmap` thường, rồi `recycle` ô vừa giải mã (chỉ ô tự giải mã, không ô của `inMemory`). Danh sách rỗng cho ảnh `null`. Chạy trên `Dispatchers.Default`, bỏ qua ô không đọc được như `loadFrame`; ném `IOException` khi không đọc được tệp dự án. Không đi qua `FrameRenderer` của `:core:project`: nó không đọc nét chưa lưu và áp camera ảo, còn bóng phải khớp với canvas đang vẽ.
   - `suspend fun saveOnionSkin(id: ProjectId, settings: OnionSkinSettings): SaveOutcome`, cùng cách của `saveLayers`: đọc `project.json` đã lưu, `projects.save(stored.copy(onionSkin = settings))`, đổi `ProjectResult` sang `SaveOutcome`, không ghi message của `IOException` vào log.
3. **ViewModel.** `EditorUiState.Ready` thêm `onion: OnionImages? = null` và thuộc tính `onionShown: Boolean get() = project.onionSkin.enabled && onion != null` (T-035 thêm "không đang phát").
   - `onOnionChange(settings: OnionSkinSettings)`: giới hạn `framesBefore`, `framesAfter` vào `0..ToolLimits.ONION_MAX_FRAMES` (5), `opacityPercent` vào `ToolLimits.ONION_OPACITY` (`10..100`, câu hỏi 5); bằng cài đặt hiện tại thì không làm gì; khác thì `project = project.copy(onionSkin = ...)`, `onionStale = true`, `markUnsaved()`, log `Onion: enabled=.. before=.. after=.. opacity=.. loop=..` (số, không dữ liệu cá nhân). Đổi `enabled`, `framesBefore`, `framesAfter` hay `loop` thì dựng lại bóng; chỉ đổi `opacityPercent` (hay màu) thì không dựng lại, canvas vẽ lại với độ mờ mới.
   - `loadOnion()` (riêng): hủy `onionJob` cũ; tắt hay `onionFrames` rỗng thì `onion = null`; không thì `onionJob = viewModelScope.launch { repository.loadOnionSkin(project, frames, editedCells, unpackedFrames) }`, `ensureActive()` rồi đặt `onion` nếu khung và cài đặt vẫn như lúc gọi. `IOException` hay `OutOfMemoryError`: `onion = null`, log `Onion: not drawn <tên lớp>`, không báo người dùng (bóng là phụ trợ; nét vẽ vẫn đủ). Gọi ở: mở dự án xong (`open`), đổi khung (`goToFrame`, cả khi hoàn tác đổi khung), `onOnionChange` như trên, đổi ẩn hiện layer (`onLayerVisibilityToggle`, và hoàn tác, làm lại của nó qua `applyLayers` khi tập layer đang hiện đổi). Thêm, xóa khung chưa có (T-030), T-030 gọi `loadOnion()` khi số khung đổi (mục 6).
   - Lưu: `saveOnionOf(...)` cùng cách `saveLayersOf` (cờ `onionStale`, thất bại đặt lại cờ và báo một lần mỗi vòng, `GONE` như layer), gọi trong vòng lưu ngay sau `saveLayersOf`. Đổi cài đặt onion không vào lịch sử hoàn tác (câu hỏi 6).
   - `onSheetOpen(EditorSheet.ONION)` mở bảng như các bảng khác; chạm chip khi bảng đang mở thì đóng (như ô layer).
4. **Canvas.** `FrameContent.draw` thêm tham số `underlay: ((Canvas) -> Unit)? = null`, vẽ ngay sau nền, trước layer đầu, ở mọi nhánh của hàm (cả tẩy mọi layer, vùng chọn đang kéo). `EditorCanvas.drawFrame` truyền `underlay = { state.onion?.draw(it, before, after, opacity) }` khi `state.onionShown`. Màu theme lấy `AppTheme.colors.onionPrevious`, `onionNext` trong `EditorCanvas`. Bóng chỉ có trên màn hình; `takeEdited`, `colorAt` (hút màu), tô màu, vùng chọn không thấy nó (không vào ô nào).
5. **Bảng.** `EditorSheet.ONION`; `EditorSheetHost` thêm nhánh `SheetFrame(stringResource(R.string.editor_sheet_onion), ...) { OnionSheetBody(...) }`. `OnionSheetBody`: `SwitchRow` "Show onion skin", ba `EditorSlider` ("Frames before" `0..5`, giá trị là số; "Frames after" `0..5`; "Opacity" `10..100`, giá trị `"45%"` qua chuỗi `%1$d%%` có sẵn hay mới `translatable="false"`), hàng màu ("Before" + ô màu, khoảng trống, "After" + ô màu; ô màu không bấm được, có `contentDescription`), `SwitchRow` "Loop at the ends". Thân cuộn khi bảng cao hơn chỗ (có sẵn ở `SheetFrame`). `EditorSheetActions` thêm `onOnionChange: (OnionSkinSettings) -> Unit = {}`. Thẻ test mới trong `EditorTestTags`: `ONION_SHOW`, `ONION_BEFORE`, `ONION_AFTER`, `ONION_OPACITY`, `ONION_BEFORE_COLOR`, `ONION_AFTER_COLOR`, `ONION_LOOP`.
6. **Chip.** `TimelineControls` nhận `onOnionClick: () -> Unit` thay cho `onComingSoon` ở chip; `EditorTimeline` và `EditorScreen` truyền `{ actions.onSheetOpen(EditorSheet.ONION) }`. Chip giữ cách vẽ của T-018 (tắt thì như chip thường).
7. **Chuỗi** (`values/` tiếng Anh, `values-vi/`): `editor_sheet_onion` "Onion skin" / "Onion skin"; `editor_onion_show` "Show onion skin" / "Hiện onion skin"; `editor_onion_before_frames` "Frames before" / "Số khung trước"; `editor_onion_after_frames` "Frames after" / "Số khung sau"; `editor_onion_opacity` "Opacity" / "Độ đậm"; `editor_onion_before_color` "Before" / "Trước"; `editor_onion_after_color` "After" / "Sau"; `editor_onion_loop` "Loop at the ends" / "Lặp ở hai đầu". Chuỗi đi cùng số: "Opacity" với `%`, 100% là bóng đậm nhất (không trong suốt), nên tiếng Việt là "Độ đậm" như con trượt "Opacity" có sẵn của bảng màu (dùng lại chuỗi đó nếu bản Việt của nó đã là "Độ đậm"; phiên kiểm `values-vi/strings.xml`), không "Độ trong suốt".

Mẫu có sẵn: `LayersSheetBody`, `SwitchRow`, `EditorSlider`, `Swatch` (`EditorSheets.kt`); `saveLayers`, `saveLayersOf`, `layersStale` (T-027); `showFrame`, `frameJob` (T-020).

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/OnionSkin.kt` | `OnionFrames`, `onionFrames`, `OnionImages` (dựng và vẽ bóng), màu theo cài đặt |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContent.kt` | Tham số `underlay` của `draw`, vẽ sau nền ở mọi nhánh |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `loadOnionSkin`, `saveOnionSkin` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài đặt hai hàm trên |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.onion`, `Ready.onionShown` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `EditorSheet.ONION`; `ToolLimits.ONION_MAX_FRAMES`, `ONION_OPACITY` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `onOnionChange`, `loadOnion`, `onionJob`, `onionStale`, `saveOnionOf` trong vòng lưu, gọi `loadOnion` khi mở, đổi khung, đổi ẩn hiện layer |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | `EditorSheetActions.onOnionChange`, nhánh `ONION` của `EditorSheetHost`, `OnionSheetBody`, ô màu không bấm |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorCanvas.kt` | Truyền `underlay` vẽ bóng khi `onionShown` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorTimeline.kt` | Chip gọi `onOnionClick` thay `onComingSoon` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Nối `onOnionClick` và `onOnionChange` vào ViewModel; thẻ test mới trong `EditorTestTags` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | 8 chuỗi của mục 3.1, bước 7 (và `%1$d%%` `translatable="false"` nếu chưa có) |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Bản tiếng Việt của 8 chuỗi |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/OnionSkinTest.kt` | Test của `onionFrames` và `OnionImages.draw` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorOnionTest.kt` | Test ViewModel: đổi cài đặt, giới hạn, nạp bóng, lưu |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorOnionSheetTest.kt` | Test giao diện của bảng, chip, màu điểm ảnh trên canvas |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository.loadOnionSkin` (ghi lời gọi, trả ảnh đặt sẵn, mặc định cả hai `null`), `saveOnionSkin` (ghi lời gọi, `saveOnionOutcome`) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Test `loadOnionSkin`, `saveOnionSkin` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/FrameContentTest.kt` | Test `underlay` nằm giữa nền và layer |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenTest.kt` | Viết lại `notBuiltControls_callComingSoon` (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Ba test ảnh `onion-settings` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_onion-settings_light.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_onion-settings_dark.png` | Ảnh chuẩn mới |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_onion-settings_small.png` | Ảnh chuẩn mới, khung `w360dp-h640dp-xxhdpi` |
| Sửa | `app/src/deviceScenarios/T-025-hinh-va-chu.txt` | Thêm đoạn T-029 (mục 4) vào cuối và vào dòng `criterion:` như T-027, T-062 đã làm |

Không đổi `:core:project` (`OnionSkinSettings`, `ProjectFormat.validate` đã có và đúng), nên không đổi định dạng `project.json`. Không đổi `docs/design-system/tokens.json` (`onionPrevious`, `onionNext` đã có trong `AppColors`).

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có (màn vẽ đã sau cờ editor của T-018).
- Quảng cáo: Không chạm. Bảng onion skin thuộc danh sách màn không quảng cáo của spec, mục 7; plan không thêm vị trí nào.
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- Dữ liệu: `Project.onionSkin` có sẵn, ghi vào `project.json` của dự án (spec, mục 6: "cài đặt onion skin" tự lưu).
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `android.graphics.PorterDuffColorFilter`, `PorterDuff`, `Bitmap`, `Canvas`, `Paint` thuộc SDK Android; `OnionSkinSettings` của `:core:project` mà `:feature:editor` đã phụ thuộc.

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** bóng tô bằng `PorterDuffColorFilter(SRC_IN)` trên ảnh ARGB_8888 vẽ đúng màu trên Robolectric `NATIVE` (test màu điểm ảnh của mục 4).
- **Điều kiện chuyển:** test `OnionSkinTest.draw_tintsWithColorAndOpacity` vẫn thất bại ở màu (không phải ở độ mờ) sau 2 lần sửa.
- **Cách làm thay:** dựng bóng sẵn màu: `loadOnionSkin` vẽ từng ô qua `Paint` có `xfermode = PorterDuffXfermode(SRC_IN)` lên một lớp tô màu (cách `Selection.kt` đã dùng), `OnionImages` giữ màu đã tô và dựng lại khi đổi màu; độ mờ vẫn đặt lúc vẽ. Không file mới; test của mục 4 giữ nguyên.

### 3.5. Hành vi đã có bị đổi

Từ `python3 scripts/existing-tests.py docs/features/editor/plans/T-029-onion-skin.md` (kết quả và các test đã đọc ở mục 4.1).

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Chạm chip onion skin gọi `onComingSoon` | Chip mở bảng "Onion skin" (`onSheetOpen(EditorSheet.ONION)`) | `EditorScreenTest.notBuiltControls_callComingSoon` | Câu mới: `notBuilt` là `PLAY`, `FPS`, `DUPLICATE`, `ADD_FRAME`, `assertEquals(4, notBuilt.size)`, mỗi lần chạm tăng `comingSoonCalls` 1; `ONION` vào danh sách thứ hai (cùng `MORE`, `COLOR`, `SIZE`, `OPACITY`): chạm không đổi `comingSoonCalls` (vẫn 4); các câu sau đó dùng 4 thay 5. Chú thích dẫn `EditorOnionSheetTest.chip_opensOnionSheet`. |
| `FrameContent.draw` vẽ nền rồi layer | Như cũ khi `underlay == null` (mặc định); có `underlay` thì nó nằm giữa | `FrameContentTest` (các test vẽ), `EraseAllTest`, `SelectionTest` | Giữ: tham số mặc định `null` không đổi điểm ảnh nào. |
| Vòng lưu ghi ô rồi layer | Ghi ô, layer, rồi onion skin khi đổi | `EditorAutosaveTest`, `EditorLayersTest` (các test đếm lời gọi lưu như `expected:<[save, layers]>`) | Giữ: `onionStale` chỉ bật khi `onOnionChange` đổi cài đặt; test có sẵn không gọi nó nên không có lời gọi `saveOnionSkin`. Fake ghi `saveOnionSkin` vào danh sách riêng (`onionSaves`), không vào danh sách lời gọi lưu có sẵn. |
| `loadFrame` là lần đọc duy nhất khi mở, đổi khung | Thêm `loadOnionSkin` khi `onionSkin.enabled` (mẫu `sampleProject` bật sẵn) | Test đếm `rendered` của `FakeEditorRepository` (`EditorViewModelTest`, `EditorUndoTest`) | Giữ: `loadOnionSkin` của fake ghi vào `onionLoads`, không vào `rendered`; trả `OnionImages(null, null)` nên ảnh chuẩn có sẵn không đổi. |

## 4. Kiểm thử

Test viết trước code (bước 3): khung rỗng gồm `OnionSkin.kt` với `onionFrames` trả hai danh sách rỗng, `OnionImages.draw` không vẽ gì; `EditorRepository` có hai hàm mới mà `DefaultEditorRepository` chưa làm gì (`loadOnionSkin` trả `OnionImages(null, null)`, `saveOnionSkin` trả `SAVED` không ghi); `onOnionChange` rỗng; `EditorSheet.ONION` không vẽ gì; thẻ test và chuỗi đã khai báo; tham số `underlay` có nhưng không gọi. Commit test của bước 3 gồm cả phần `Fakes.kt` (fake cần để biên dịch); phần đổi `EditorScreenTest` cũng vào commit test (đỏ vì chip còn gọi `onComingSoon`).

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-8, tiêu chí 2 (đúng số khung) | Unit test | `OnionSkinTest.frames_middle_beforeAndAfter`: `onionFrames(OnionSkinSettings(enabled = true, framesBefore = 2, framesAfter = 1), index = 5, count = 10)` là `before = [4, 3]`, `after = [6]` |
| KB-8, tiêu chí 2 | Unit test | `OnionSkinTest.frames_atStart_noLoop_dropsOutside`: index 0, count 10, 2 và 1: `before = []`, `after = [1]`; `frames_atEnd_noLoop`: index 9: `before = [8, 7]`, `after = []` |
| KB-8, tiêu chí 3 (lặp) | Unit test | `OnionSkinTest.frames_atStart_loop_lastIsBefore`: `loop = true`, index 0, count 10: `before = [9, 8]`, `after = [1]`; `frames_atEnd_loop_firstIsAfter`: index 9: `before = [8, 7]`, `after = [0]` |
| KB-8, tiêu chí 3 | Unit test | `OnionSkinTest.frames_loop_fewFrames_noCurrentNoDuplicate`: `loop`, 5 trước, 5 sau, index 1, count 3: `before = [0, 2]`, `after = []` (không có 1, không trùng) |
| KB-8, tiêu chí 2 | Unit test | `OnionSkinTest.frames_offOrSingleFrame_empty`: `enabled = false` cho hai danh sách rỗng; đối chứng cùng số với `enabled = true` không rỗng; `count = 1` rỗng; `framesBefore = 0` cho `before` rỗng |
| KB-8, tiêu chí 2 (màu, độ mờ) | Unit test, Robolectric `@GraphicsMode(NATIVE)` | `OnionSkinTest.draw_tintsWithColorAndOpacity`: `before` 10 x 10 có ô (2,2) đen đục, phần còn lại trong suốt; `draw` lên bitmap trắng với `beforeArgb = 0xFFFF5A5F`, opacity 100: điểm (2,2) là `0xFFFF5A5F` (lệch mỗi kênh tối đa 2), điểm (8,8) vẫn trắng; opacity 45: điểm (2,2) mỗi kênh là `255 + (c - 255) * 0.45` (lệch tối đa 3); `after` vẽ bằng `afterArgb` tương tự |
| Bóng nằm dưới layer, trên nền | Unit test, Robolectric `NATIVE` | `FrameContentTest.draw_underlay_betweenBackgroundAndLayers`: nền trắng, layer có điểm (1,1) xanh lá đục; `underlay` tô cả khung màu đỏ: (1,1) xanh lá, (5,5) đỏ; `underlay = null`: (5,5) trắng (đối chứng) |
| KB-8, tiêu chí 2 (hình khung lân cận) | Unit test repository | `DefaultEditorRepositoryTest.loadOnionSkin_drawsVisibleLayersOfFrames`: dự án 3 khung, 2 layer; khung 0 layer A có điểm (1,1), khung 2 layer B có điểm (3,3), layer B ẩn ở dự án; `loadOnionSkin(frames = OnionFrames([0], [2]))`: `before` có alpha 255 ở (1,1); `after` có alpha 0 ở (3,3) (layer ẩn); đối chứng khi layer B hiện: `after` alpha 255 ở (3,3) |
| KB-8, tiêu chí 2 (nét chưa lưu) | Unit test repository | `DefaultEditorRepositoryTest.loadOnionSkin_prefersEditedAndInMemory`: ô đã lưu của khung 0 trống, `edited` có PNG với điểm (2,2): `before` alpha 255 ở (2,2); khung trong `inMemory` có điểm (4,4) mà ô đã lưu không có: alpha 255 ở (4,4) |
| KB-8, tiêu chí 2 | Unit test repository | `DefaultEditorRepositoryTest.loadOnionSkin_emptyLists_nullImages` |
| Cài đặt tự lưu (spec, mục 6) | Unit test repository | `DefaultEditorRepositoryTest.saveOnionSkin_writesOnlyOnionSkin`: sau lưu, đọc lại `project.json` có `onionSkin` mới, `layers` và `frames` như cũ; `saveOnionSkin_missingProject_gone` trả `GONE` |
| KB-8, tiêu chí 1 (giá trị mặc định) | Unit test ViewModel | `EditorOnionTest.newProject_defaults`: dự án `OnionSkinSettings()` mở ra có `enabled = false`, 2, 1, 45, `loop = false`, `onion == null`, không lời gọi `loadOnionSkin`; đối chứng: `onOnionChange(enabled = true)` rồi đọc lại là `true`, có một lời gọi `loadOnionSkin` |
| KB-8, tiêu chí 2 | Unit test ViewModel | `EditorOnionTest.change_updatesProjectAndChip`: `onOnionChange(framesBefore = 3, framesAfter = 2)`: `project.onionSkin` 3 và 2, `saveStatus == UNSAVED`; lời gọi `loadOnionSkin` cuối có `OnionFrames` đúng của khung đang mở |
| Giới hạn | Unit test ViewModel | `EditorOnionTest.change_clampsValues`: `framesBefore = 9` thành 5, `-1` thành 0, `opacityPercent = 0` thành 10, `120` thành 100 |
| Chỉ đổi độ mờ không dựng lại | Unit test ViewModel | `EditorOnionTest.opacityChange_noReload`: số lời gọi `loadOnionSkin` không đổi sau `onOnionChange(opacityPercent = 60)`; `revision` hay `project.onionSkin.opacityPercent` đổi |
| Đổi khung dựng lại bóng | Unit test ViewModel | `EditorOnionTest.frameChange_reloadsForNewFrame`: bật, đổi khung từ 0 sang 3: lời gọi cuối có `before = [2, 1]`, `after = [4]`; kết quả của lần nạp cũ về muộn (fake có cổng chặn) không đè `onion` của khung mới |
| Ẩn hiện layer dựng lại bóng | Unit test ViewModel | `EditorOnionTest.layerVisibility_reloads`: `onLayerVisibilityToggle` tăng số lời gọi `loadOnionSkin` 1; `onLayerSelect` không tăng |
| Tắt thì không vẽ | Unit test ViewModel | `EditorOnionTest.off_clearsImages`: bật (fake trả ảnh), rồi tắt: `onion == null`, `onionShown == false` |
| Lỗi đọc không dừng app | Unit test ViewModel | `EditorOnionTest.loadFails_noOnion_canStillDraw`: fake ném `IOException`: `onion == null`, không hiệu ứng `FrameFailed`, `onStroke` vẫn vẽ được (`canUndo == true`); log có `Onion: not drawn IOException` (`RecordingAppLogger`) |
| Tự lưu cài đặt | Unit test ViewModel | `EditorOnionTest.change_savedByRound`: sau `onOnionChange` và một vòng lưu (`advanceTimeBy` của hẹn giờ có sẵn): `onionSaves` có một phần tử bằng cài đặt mới; vòng sau không ghi lại. `change_saveFails_retriedAndReported`: `saveOnionOutcome = FAILED`: `saveStatus == FAILED`, vòng sau ghi lại; đặt lại `SAVED` ở cuối test (bài học của T-027: để `FAILED` thì hẹn giờ thử lại mãi) |
| Mở lại dự án giữ cài đặt | Unit test ViewModel | `EditorOnionTest.recreatedViewModel_keepsSaved`: sau lưu, `FakeEditorRepository.project` mang cài đặt đã lưu; ViewModel mới mở ra có đúng cài đặt đó |
| KB-8, tiêu chí 1 | Compose UI test | `EditorOnionSheetTest.chip_opensOnionSheet`: chạm `ONION` gọi `onSheetOpen(EditorSheet.ONION)`, không gọi `onComingSoon`; `EditorRouteTest`-kiểu: qua ViewModel thật, chạm chip thì `editor_sheet` có "Onion skin" |
| KB-8, tiêu chí 1 (chữ đúng bảng chữ thiết kế) | Compose UI test | `EditorOnionSheetTest.sheet_showsDesignTexts`: có "Onion skin", "Show onion skin", "Frames before", "2", "Frames after", "1", "Opacity", "45%", "Before", "After", "Loop at the ends"; công tắc "Show onion skin" `On` khi `enabled`, "Loop at the ends" `Off` |
| KB-8, tiêu chí 1 | Compose UI test | `EditorOnionSheetTest.controls_reportChange`: chạm công tắc hiện gọi `onOnionChange` với `enabled` đảo; kéo `ONION_BEFORE` tới mép phải gọi với `framesBefore = 5`; công tắc lặp gọi với `loop = true` |
| KB-8, tiêu chí 2 (chip theo số chọn) | Compose UI test | `EditorOnionSheetTest.chip_followsSettings`: trạng thái 3 và 0 hiện "Onion 3 · 0" |
| KB-8, tiêu chí 1 (màu ô) | Compose UI test, `NATIVE`, đo điểm ảnh của `decorView` | `EditorOnionSheetTest.swatches_showThemeColors`: tâm `ONION_BEFORE_COLOR` là `#FF5A5F`, tâm `ONION_AFTER_COLOR` là `#3D8BFF` (lệch mỗi kênh tối đa 2), cả theme sáng và tối |
| KB-8, tiêu chí 2 (canvas) | Compose UI test, `NATIVE`, đo điểm ảnh | `EditorOnionSheetTest.canvas_drawsOnionUnderFrame`: `Ready` với `onion = OnionImages(before = ảnh có nửa trái đục, after = null)`, `opacityPercent = 100`, khung hiện tại trống: điểm ở nửa trái của `CANVAS` là `#FF5A5F` (lệch tối đa 3), nửa phải màu nền; cùng trạng thái mà `enabled = false`: nửa trái màu nền (đối chứng) |
| Màn hình thấp | Compose UI test `w360dp-h640dp` | `EditorOnionSheetTest.smallWindow_loopReachable`: `performScrollTo` tới `ONION_LOOP` rồi nó nằm trong khung cửa sổ, nút đóng của bảng vẫn hiện |
| Đúng thiết kế | Screenshot test cùng tên ảnh thiết kế, ngôn ngữ `en`, khung `w411dp-h891dp-xxhdpi`, dự án mẫu của `EditorScreenScreenshotTest` (48 khung, khung 12, onion bật, 2 và 1, 45%) | `EditorScreen_onion-settings_light.png`, `EditorScreen_onion-settings_dark.png`; `scripts/design-compare.sh editor`; rà soát độc lập theo mục 7 của mẫu thiết kế |
| Ảnh thiết kế của ticket khác | Screenshot test | Ảnh thiết kế của ticket khác (T-018, T-022 đến T-028, T-030 đến T-041, T-060, T-062): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` |
| Ảnh chuẩn có sẵn không đổi | Screenshot test có sẵn | Ảnh vẽ màn hình chính của thiết kế có bóng onion trên canvas, nhưng ảnh chuẩn có sẵn của các ticket trên không đổi vì fake trả bóng rỗng (mục 3.5); sau khi ghi ảnh, `git status --short -- '*/src/test/screenshots/*'` chỉ có ba ảnh `onion-settings` của mục 3.2 |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `EditorScreen_onion-settings_small.png` |
| KB-8, tiêu chí 1 trên app thật | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-025-hinh-va-chu.txt`) | Đoạn thêm vào cuối: `tap id=editor_onion`, `wait id=editor_sheet 10`, `expect text="Onion skin"`, `expect text="Show onion skin"`, `expect text="Frames before"`, `expect text="Frames after"`, `expect text="45%"`, `expect text="Loop at the ends"`, `shot onion`, `back`, `wait id=editor_canvas 10`, `expect_no id=editor_sheet`; dòng `criterion:` thêm "(T-029) chạm chip onion skin thì bảng "Onion skin" mở với ... (ảnh `onion`), Back đóng bảng". Phiên chạy `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-025-hinh-va-chu.txt` |
| KB-8, tiêu chí 2, 3 trên nét vẽ thật | Kiểm tra thủ công (máy thật: khác, cần vẽ nhiều khung bằng ngón tay rồi nhìn màu bóng, mà thêm khung là T-030 chưa có; dự án mẫu của bài học hay sao lưu có sẵn nhiều khung) | Dev mở một dự án nhiều khung (khôi phục từ tệp `.frameloop`), bật onion skin: khung trước đỏ, khung sau xanh, đổi số khung và độ mờ thấy đổi theo; bật lặp ở khung đầu thấy khung cuối màu đỏ |

**Ngoại lệ viết test trước:** đoạn thêm vào tệp kịch bản `app/src/deviceScenarios/T-025-hinh-va-chu.txt` (chạy ở `device-session` cuối phiên, không "thất bại trước" được); 8 chuỗi tài nguyên (khung rỗng đã khai báo để test biên dịch).

### 4.1. Chạy thử

Không cần (E dưới 2): mọi kỹ thuật đã có trong dự án (bảng ở đáy, `EditorSlider`, `SwitchRow`, lưu cài đặt dự án như `saveLayers`, vẽ ô bằng `Canvas`, `PorterDuff` SRC_IN ở `Selection.kt`). Điểm còn chưa chắc (tô màu bằng `PorterDuffColorFilter` trên Robolectric) có phương án dự phòng ở mục 3.4.

- **Đã chạy thử:** Chạy thử: chưa chạy (không cần theo E; phiên con soạn plan có 40 phút).
- **Lệnh:** `python3 scripts/existing-tests.py docs/features/editor/plans/T-029-onion-skin.md`; `python3 scripts/plan-check.py docs/features/editor/plans/T-029-onion-skin.md`.
- **Kết quả:** xem mục 3.5 (test liên quan đã đọc); plan-check ghi ở mô tả PR.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không quảng cáo, không quyền, không SDK, không sửa `:core:*`, build hay CI; `project.json` không đổi định dạng (chỉ ghi lại trường `onionSkin` có sẵn qua `ProjectRepository.save`).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module nhưng nhiều phần: 1 tệp Kotlin mới, 11 tệp Kotlin sửa ở main, 2 tệp chuỗi, 3 tệp test mới, 5 tệp test sửa, 3 ảnh chuẩn, 1 tệp kịch bản; giao diện `EditorRepository`, `EditorUiState.Ready`, `FrameContent.draw`, `EditorSheetActions` đổi |
| B. Độ rõ của yêu cầu | 2 | Spec `confirmed`, có thiết kế. Còn điều ảnh hưởng cách làm: tiêu chí "đang phát" chưa có chỗ để làm (câu hỏi 1), ô màu có đổi được không (câu hỏi 2), độ mờ theo khoảng cách (câu hỏi 3), dải của ba thanh trượt (câu hỏi 5), hoàn tác cài đặt (câu hỏi 6) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí trừ "đang phát" có test JVM, kể cả màu điểm ảnh; nhìn bóng trên nét vẽ thật nhiều khung cần dev |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt` (vòng lưu của T-020, T-027, `goToFrame`), `FrameContent.draw` (T-027, T-062), `EditorSheets.kt`, `EditorTimeline.kt`, `EditorScreenTest.kt`, `Fakes.kt`, tệp kịch bản chung; T-030, T-031, T-035, T-059 cũng sửa dòng thời gian và `EditorScreenTest.notBuiltControls_callComingSoon` |
| E. Độ mới của kỹ thuật | 1 | Ảnh bóng dựng nền và tô màu lúc vẽ là cách mới của dự án nhưng dùng API đồ họa đã dùng (`Canvas`, `PorterDuff`); có phương án dự phòng |
| **Tổng** | 8 | **Mức: Trung bình** |

Ticket chấm sơ bộ `low`, cỡ S. Plan ra Trung bình vì phần dựng bóng, lưu cài đặt và bảng mới nằm chung một task.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `EditorRepository` (mọi fake của module sửa theo, chỉ `Fakes.kt`), `FrameContent.draw` (tham số mặc định, không đổi chỗ gọi cũ), vòng lưu của `EditorViewModel`, `EditorScreenTest.notBuiltControls_callComingSoon`, `app/src/deviceScenarios/T-025-hinh-va-chu.txt`.
- Task khác có thể xung đột: T-030 (dòng thời gian, thêm, xóa khung) sửa `EditorTimeline.kt`, `EditorViewModel.kt` và cùng câu `notBuiltControls_callComingSoon` (bỏ `ADD_FRAME`, `DUPLICATE`): task chạy sau sửa danh sách theo task trước; T-030 phải gọi `loadOnion()` khi số khung hay thứ tự khung đổi. T-035 (phát) thêm "không đang phát" vào `onionShown` và test của KB-8, tiêu chí 4. T-059 (hình trong khung nhỏ) cũng đọc ô của khung khác: có thể dùng lại cách đọc của `loadOnionSkin`. T-028 sửa `EditorSheets.kt` (bảng layer), không cùng hàm.
- Đề xuất thứ tự chạy: trước T-030 và T-035 (hai task đó nối vào `loadOnion`, `onionShown`); sau mọi task đang sửa `FrameContent.draw` trong cùng danh sách.

## 7. Điều kiện dừng riêng

- Cần đổi `OnionSkinSettings` hay `ProjectFormat` của `:core:project` (định dạng `project.json`) thì dừng.
- Test màu điểm ảnh của canvas chỉ qua được khi bóng vẽ trên các layer (không dưới) thì dừng: đó là đổi cách hiểu tiêu chí, cần người.

## 8. Câu hỏi cho người duyệt

1. KB-8, tiêu chí 4 ("Khi đang phát thì onion skin không hiện"): chưa có phát (T-035). AI đề xuất: plan này chỉ đặt `onionShown`, ghi vào ticket T-035 (khi viết plan T-035) điều kiện "không đang phát" và test của tiêu chí này. Đồng ý không, hay cần một ghi chú ngay trên ticket T-035?
2. Ô màu "Before", "After": spec, mục 3 nhắc "màu", tiêu chí chỉ nói màu mặc định. AI đề xuất: plan này chỉ hiện màu (không bấm được); đổi màu (ví dụ mở bảng "Color" có sẵn) là ticket sau nếu cần. Mô hình đã có `beforeColorArgb`, `afterColorArgb`.
3. Độ mờ: mọi khung lân cận cùng độ mờ đã chọn (gộp thành một ảnh mỗi phía), hay khung xa mờ dần? AI đề xuất cùng độ mờ (đúng câu "độ mờ đã chọn", bộ nhớ cố định 2 ảnh).
4. Bộ nhớ: hai ảnh bóng ARGB_8888 cỡ canvas (với canvas 1080 x 1920 là khoảng 16 MB) thêm khi bật. Chấp nhận được không, hay cần dựng ở nửa độ phân giải?
5. Dải thanh trượt: AI đề xuất "Frames before", "Frames after" `0..5`, "Opacity" `10..100` bước 1 (thiết kế đặt núm ở cùng vị trí cho cả ba nên không suy ra được dải).
6. Đổi cài đặt onion skin có vào hoàn tác, làm lại không? AI đề xuất không (cài đặt xem, không phải nét vẽ; T-027 đã đặt câu tương tự cho ẩn hiện layer, câu hỏi 4 của plan đó).

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). Mục mới thêm vào cuối, không sửa mục cũ. -->
