---
ticket: T-032
title: Âm thanh: nhạc và ghi âm
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 16.9M        # trung vị cỡ M của scripts/token-usage.py estimate (28 task)
blocking_points: [permission] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-032: ÂM THANH: NHẠC VÀ GHI ÂM

## 1. Tóm tắt

Dòng "Sound" của menu "thêm" mở bảng "Sound" của màn vẽ: danh sách âm thanh của dự án và ba nút "Music", "Record", "Effects". "Music" mở bộ chọn file của hệ thống, chép bài vào thư mục dự án (`sounds/<id>.<đuôi>`) và thêm một `SoundClip` loại `MUSIC`; "Record" hỏi quyền `RECORD_AUDIO` khi bấm lần đầu, ghi giọng bằng `MediaRecorder` thành `.m4a` và đặt giọng từ khung hiện tại; từ chối hẳn thì bảng hiện lời giải thích và nút mở cài đặt quyền của app. "Effects" còn hiện "Coming soon" (T-033). Kiểm chứng bằng unit test của ViewModel với bộ ghi âm, bộ chọn và kho giả, test giao diện Robolectric của bảng, screenshot test cùng tên hai ảnh thiết kế `sound`, một kịch bản emulator mở và đóng bảng (không ghi âm, vì emulator của CI không có micro), và bước tay ghi âm trên máy thật.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-13 | Mở bảng "Sound" thì thấy danh sách âm thanh của dự án (nhạc, giọng, hiệu ứng; mỗi dòng có tên và chỗ đặt) và ba nút "Music", "Record", "Effects" | Bảng mở từ dòng "Sound" của menu "thêm" (câu hỏi 1 của spec). Danh sách đọc `Project.sounds`, theo thứ tự thêm. Dòng nhạc: "Music · from m:ss · x.x s"; dòng giọng: "Recorded · frames a to b" (một khung: "Recorded · frame a"); dòng hiệu ứng: "Sound effect · frame n". Ticket này hiện cả dòng hiệu ứng có sẵn trong dự án (đọc được từ file sao lưu), T-033 mới thêm được hiệu ứng |
| KB-13 | Bấm "Music" thì bộ chọn file của hệ thống mở; chọn một bài thì bài được thêm vào dự án, miễn phí | `ActivityResultContracts.OpenDocument` với `audio/*`, không cần quyền. Bài được chép vào dự án, không giữ đường dẫn ngoài, để dự án mở lại và sao lưu được khi file gốc bị xóa. Nhạc đặt từ đầu dự án (`startFrameId = null`, "from 0:00") như thiết kế (câu hỏi 2) |
| KB-13 | Bấm "Record" lần đầu thì app hỏi quyền ghi âm; cho phép thì ghi được giọng, giọng được đặt từ khung hiện tại | `ActivityResultContracts.RequestPermission` khi bấm "Record" mà chưa có quyền. Có quyền thì ghi ngay. Đang ghi: nút "Record" thành "Stop", có đồng hồ "Recording · m:ss" (thiết kế không có trạng thái này, câu hỏi 3). "Stop" lưu giọng tên "Voice n" (n là số giọng đã có cộng 1), `startFrameId` là khung đang mở lúc bấm "Record" |
| KB-13 | Bấm "Effects" thì chọn được hiệu ứng trong bộ cơ bản | Không thuộc ticket này (T-033). Nút có mặt như thiết kế, bấm thì hiện "Coming soon" như các dòng chưa làm của menu "thêm" |
| KB-13 | Từ chối quyền thì app báo cần quyền; nhạc và hiệu ứng vẫn dùng được; từ chối hẳn thì bấm "Record" hiện lời giải thích ngắn và nút mở cài đặt quyền của app (câu hỏi 13 của spec) | Từ chối lần đầu: snackbar "Microphone access is needed to record." Từ chối hẳn (hệ thống không hiện hộp hỏi nữa: kết quả từ chối và `shouldShowRequestPermissionRationale` trả `false`): bấm "Record" hiện trong bảng một thẻ giải thích và nút "Open settings" (`Settings.ACTION_APPLICATION_DETAILS_SETTINGS`). Trở lại app mà đã có quyền thì thẻ ẩn. "Music" luôn bấm được |
| KB-13, trường hợp đặc biệt | Bộ hiệu ứng chưa tải được thì báo lỗi, nhạc và ghi âm vẫn dùng được | Thuộc T-033 |

Ngoài tiêu chí: chép nhạc hay lưu giọng lỗi (`IOException`, hết chỗ) thì snackbar báo lỗi, dự án không đổi, app không dừng. Máy không có ứng dụng chọn file thì báo "No app can open files" như `:feature:projects`.

Thiết kế tham chiếu: `features/editor/design/README.md`, các ảnh trong `design/screens/`: `EditorScreen_sound_light.png`, `EditorScreen_sound_dark.png` (số liệu ở `design/context/EditorScreen_sound_light.md`, `EditorScreen_sound_dark.md`). `sound-locked` thuộc T-034.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0019 (log), ADR-0020 (thiết kế), ADR-0029, ADR-0031 (test có sẵn), ADR-0043 (test emulator), ADR-0045 (giữ quảng cáo khi rời app sang bộ chọn và cài đặt).

## 3. Giải pháp

### 3.1. Cách làm

**Mô hình đã có.** `SoundClip` (`id`, `type`, `title`, `fileExtension`, `startFrameId`, `durationMillis`, `effectSource`) và `ProjectFile.Sound` đã có trong `:core:project`, định dạng `project.json` v1 đã có trường `sounds`, sao lưu đã chép file `sounds/` (giới hạn 64 MB mỗi file, `BackupFormat.MEDIA_MAX_BYTES`). Plan không sửa `:core:project`.

**Kho của màn vẽ.** Thêm vào `EditorRepository`:

```kotlin
/** Copies [bytes] to `sounds/<id>.<ext>` of project [id], then adds [clip] to `project.json`. Never throws. */
suspend fun addSound(id: ProjectId, clip: SoundClip, bytes: ByteArray): SoundSaveResult
```

`DefaultEditorRepository.addSound` làm như `saveLayers`: đọc dự án bằng `store.read`, `store.writeFile(id, ProjectFile.Sound(clip.id, clip.fileExtension), bytes)`, rồi `projects.save(stored.copy(sounds = stored.sounds + clip))`. Mọi hàm của kho đọc rồi ghi `project.json` (`addSound`, `saveLayers`, `saveFrames`, `saveOnionSkin`, `saveFrameRate`) chạy trong cùng một `Mutex` của `DefaultEditorRepository` (`mutex.withLock { ... }` bọc từ `store.read` tới `projects.save`), để lần thêm âm thanh và vòng tự lưu chạy cùng lúc không ghi đè nhau. Lưu `project.json` lỗi thì xóa file vừa ghi (`store.deleteFile`), để thư mục không giữ file thừa. `SoundSaveResult` là `Saved(project)` hoặc `Failed(outcome: SaveOutcome)` (dùng lại `SaveOutcome` có sẵn: `NO_SPACE`, `FAILED`, `GONE`).

**Đọc nhạc.** Interface mới `SoundSource` trong `data/`, cài đặt `internal class AndroidSoundSource @Inject constructor(@ApplicationContext context)`:

- `suspend fun readMusic(uri: String): MusicFile?`: tên hiển thị qua `ContentResolver.query` với `OpenableColumns.DISPLAY_NAME`, đuôi file lấy từ tên (chỉ chữ và số, tối đa 8 ký tự, theo `ProjectFormat.isValidFileExtension`; không có thì suy từ kiểu MIME bằng `MimeTypeMap`, cuối cùng `m4a`), byte đọc qua `openInputStream` có giới hạn 64 MB (vượt thì trả `MusicFile.TooLarge`), thời lượng qua `MediaMetadataRetriever.METADATA_KEY_DURATION`. Không đọc được thời lượng (file không phải âm thanh) thì trả `MusicFile.NotAudio`. Chạy trên `Dispatchers.IO`.
- Không ghi tên bài hay đường dẫn vào log (dữ liệu người dùng).

**Ghi âm.** Interface mới `VoiceRecorder` trong `data/`, cài đặt `internal class AndroidVoiceRecorder`:

- `fun start(): Boolean` tạo `MediaRecorder` (API 31 trở lên dùng `MediaRecorder(context)`, dưới 31 dùng hàm dựng cũ), nguồn `MIC`, `MPEG_4`, `AAC`, 44,1 kHz, 96 kbps, ghi vào `cacheDir/voice/<uuid>.m4a`. Lỗi `IOException`, `IllegalStateException` hay `RuntimeException` của `prepare()`, `start()` (micro đang bận) thì trả `false`.
- `fun stop(): RecordedVoice?` dừng, trả byte và thời lượng (ms, đo bằng `SystemClock.elapsedRealtime`), xóa file tạm. `stop()` ném `RuntimeException` khi ghi quá ngắn: trả `null`.
- `fun cancel()` dừng và xóa file tạm, không ném.
- Giới hạn 5 phút mỗi lần ghi (`setMaxDuration`); tới hạn thì ViewModel tự gọi dừng và lưu (câu hỏi 4).

**ViewModel.** `EditorViewModel` nhận thêm `SoundSource` và `VoiceRecorder`. `EditorUiState.Ready` thêm:

- `recording: VoiceRecording?` (`startFrameId`, `elapsedMillis`), đồng hồ cập nhật mỗi 250 ms bằng một job trên `viewModelScope`.
- `micAccess: MicAccess` (`UNKNOWN`, `DENIED`, `BLOCKED`) và `showMicSettings: Boolean`.
- `soundBusy: Boolean` khi đang chép nhạc hay lưu giọng (nút "Music" và "Record" tắt).

Hàm mới: `onSoundOpen()` (dòng "Sound" của menu: đóng menu, mở `EditorSheet.SOUND`), `onMusicPicked(uri: String?)`, `onRecordClick(hasPermission: Boolean)`, `onMicPermissionResult(granted: Boolean, canAskAgain: Boolean)`, `onStopRecording()`, `onMicSettingsReturn(hasPermission: Boolean)`, `onEffectsClick()` (gửi `EditorEffect.ComingSoon`). `EditorEffect` thêm `PickMusic`, `RequestMicPermission`, `OpenAppSettings`, `MicNeeded`, `SoundSaveFailed`, `NoFilePicker`. Màn hình (`EditorRoute`) nhận các effect này và gọi bộ chọn thật qua `EditorSoundLaunchers` (tham số của `EditorRoute`, test truyền bản giả, như `ProjectsFilePickers` của `:feature:projects`).

Đặt giọng: `startFrameId` là `frames[currentFrameIndex].id` lúc bấm "Record". Giọng dài hơn phần còn lại của dự án vẫn lưu đủ (phát và xuất cắt theo T-035, export). Dòng "Recorded · frames a to b": a là số thứ tự khung bắt đầu, b là khung cuối mà giọng còn kêu, tính bằng hàm thuần `SoundPlacement.lastFrame(frames, startIndex, durationMillis, fps)` theo thời lượng từng khung (`FrameTiming`, giữ khung có `hold`), không quá khung cuối của dự án. Dòng nhạc: "from m:ss" là thời điểm của khung bắt đầu (nhạc luôn `0:00`), "x.x s" là thời lượng làm tròn một chữ số. Hiệu ứng: "frame n".

Xóa khung mà giọng đặt ở đó: `ProjectFormat` từ chối dự án có `startFrameId` không trỏ tới khung nào ("sound starts at no frame"). `saveFrames` vì vậy phải dời `startFrameId` của âm thanh đặt ở khung bị xóa sang khung còn lại gần nhất phía trước (không có thì khung đầu mới). Làm trong `DefaultEditorRepository.saveFrames` bằng hàm thuần `SoundPlacement.reattach(sounds, frames)`, để mọi đường xóa khung (xóa một khung, xóa nhiều khung của T-030) đi qua cùng một chỗ. ViewModel cũng gọi `SoundPlacement.reattach` trên `project.sounds` ngay khi danh sách khung đổi (trong `applyFrames`, chỗ mọi đường xóa khung đi qua), để dòng âm thanh trên màn hình khớp với file trên đĩa. Giọng ở khung đã xóa vì vậy hiện theo khung mới của nó, không có quy ước "như đặt từ khung 1".

**Vòng đời.** Ghi âm dừng và lưu khi màn vẽ ra nền (`Lifecycle.Event.ON_STOP`, `EditorRoute` gọi `onStopRecording()`), khi đóng bảng, khi rời màn vẽ (`onCleared` gọi `cancel()` nếu còn đang ghi, vì không còn chỗ lưu). Hộp hỏi quyền không đưa app ra nền (chỉ `ON_PAUSE`), nên không dừng gì. Bộ chọn nhạc và màn cài đặt đưa app ra nền: giữ quảng cáo tự hiện bằng `rememberAdSuppression()` (`hold` ngay trước khi mở, `release` ở dòng đầu của kết quả, hay khi trở lại từ cài đặt ở `ON_RESUME`), như `rememberSystemFilePickers`. Đang ghi thì không mở bộ chọn nhạc (nút "Music" tắt).

**Tự lưu và hoàn tác.** Thêm âm thanh lưu ngay vào `project.json` qua `addSound`, không chờ vòng tự lưu, không vào lịch sử hoàn tác (câu hỏi 5). Sau khi lưu, `project` của `Ready` thay bằng bản trả về, để lần lưu khung sau không ghi đè danh sách `sounds`: các hàm lưu khác của kho (`saveLayers`, `saveFrames`) đọc `store.read` mới nhất nên giữ được `sounds`; plan kiểm điều này bằng test.

**Giao diện.** `EditorSoundSheet.kt` mới: `SoundSheet(state, actions)` trong `SheetFrame(stringResource(R.string.editor_sheet_sound))` như các bảng khác; dòng âm thanh 58 dp, nền `surfaceContainer`, bo góc 14 dp (làm tròn về `MaterialTheme.shapes` gần nhất có sẵn hoặc giá trị bo của thẻ của bảng "Layers", theo cách T-027 đã làm), biểu tượng `music_note`, `mic`, `graphic_eq` màu `secondary`, hình sóng tĩnh 10 vạch như thiết kế (vạch cố định, không đọc dữ liệu âm thanh). Danh sách cuộn được khi dài. Ba nút ở đáy theo thiết kế. Thẻ giải thích quyền dùng màu và chữ của thẻ mời có sẵn (`EditorProBrushes.kt`, thẻ trong bảng), nút "Open settings" là `Button` có `colors` rõ. Biểu tượng `ic_editor_mic.xml`, `ic_editor_graphic_eq.xml`, `ic_editor_stop.xml` mới (Material Symbols, vector, như các biểu tượng có sẵn của module); `ic_editor_music_note.xml` đã có.

Mẫu làm theo: bảng `LAYERS` và `FRAME_RATE` (`EditorSheets.kt`), bộ chọn `FilePickers.kt` của `:feature:projects`, effect một lần `EditorEffect.ComingSoon`.

**Nội dung tệp kịch bản** `app/src/deviceScenarios/T-032-am-thanh.txt` (soạn cùng plan; `device-scenario.py check` không báo lỗi; phiên tạo tệp với đúng nội dung này):

```text
ticket: T-032
criterion: Menu "thêm" có "Sound" mở bảng "Sound" với "Music", "Record", "Effects" (ảnh `sound-empty`); Back đóng bảng mà không rời màn vẽ
timeout: 240
# Same entry as T-025: through onboarding to a new project.
fresh
consent decline 30
wait id=onboarding_screen | text="Continue to app" | desc="Continue to app" | id=loading_retry 60
tap_if id=loading_retry
wait id=onboarding_screen | text="Continue to app" | desc="Continue to app" 60
tap_if text="Continue to app" | desc="Continue to app"
wait id=onboarding_screen 30
tap id=onboarding_button
wait text="2 / 4" 10
tap id=onboarding_button
wait text="3 / 4" 10
tap id=onboarding_button
wait text="4 / 4" 10
tap id=onboarding_button
wait id=projects_screen 30
tap id=projects_new
wait id=new_project_screen 15
wait id=new_project_create enabled=true 15
tap id=new_project_create
wait id=editor_canvas 30
# The "Sound" row of the menu opens the sheet instead of "Coming soon".
tap id=editor_more
wait id=editor_more_menu 10
tap id=editor_sound
wait id=editor_sheet 10
expect_no text="Coming soon"
expect text="Sound"
expect text="Music"
expect text="Record"
expect text="Effects"
shot sound-empty
# CI emulators run without audio, so recording is checked by hand on a real device.
back
wait id=editor_canvas 10
expect_no id=editor_sheet
```

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/AndroidManifest.xml` | `<uses-permission android:name="android.permission.RECORD_AUDIO" />`; module chưa có manifest |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `addSound`, `SoundSaveResult` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Cài đặt `addSound` (xóa file khi lưu `project.json` lỗi); `saveFrames` gọi `SoundPlacement.reattach`; một `Mutex` bọc mọi lần đọc rồi ghi `project.json` (`addSound`, `saveLayers`, `saveFrames`, `saveOnionSkin`, `saveFrameRate`) |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/SoundSource.kt` | Interface `SoundSource`, `MusicFile` (sealed: `Ok`, `TooLarge`, `NotAudio`, `Unreadable`) |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/AndroidSoundSource.kt` | `ContentResolver`, `OpenableColumns`, `MediaMetadataRetriever`, giới hạn 64 MB |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/VoiceRecorder.kt` | Interface `VoiceRecorder`, `RecordedVoice` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/AndroidVoiceRecorder.kt` | `MediaRecorder`, file tạm trong `cacheDir/voice/`, giới hạn 5 phút |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/di/EditorModule.kt` | Gắn `SoundSource`, `VoiceRecorder` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/drawing/SoundPlacement.kt` | Hàm thuần `lastFrame`, `startTimeMillis`, `reattach`, `nextVoiceNumber` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `recording`, `micAccess`, `showMicSettings`, `soundBusy`; `VoiceRecording`, `MicAccess`; effect mới |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorToolSettings.kt` | `EditorSheet.SOUND` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Hàm âm thanh của mục 3.1, đồng hồ ghi, dừng khi đóng bảng, `onCleared`; `applyFrames` gọi `SoundPlacement.reattach` trên `project.sounds`; KDoc của `onMoreComingSoon` bỏ "Sound"; khôi phục `SOUND` từ `SavedStateHandle` như các bảng khác (không khôi phục trạng thái đang ghi) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | `EditorSheetActions` thêm hành động âm thanh; `EditorSheetHost` nhánh `SOUND`; dòng "Sound" của `MoreMenu` gọi `onSoundOpen` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundSheet.kt` | `SoundSheet`, dòng âm thanh, hình sóng, thẻ quyền, nút đáy |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundLaunchers.kt` | Interface `EditorSoundLaunchers` (`pickMusic`, `requestMic`, `openAppSettings`, `hasMicPermission`, `canAskMicAgain`) và `rememberEditorSoundLaunchers()` thật, có `rememberAdSuppression` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | `EditorRoute` nhận `soundLaunchers`, xử lý effect mới, `ON_STOP` dừng ghi, `ON_RESUME` sau cài đặt; `EditorTestTags` thêm `SOUND_SHEET`, `SOUND_ROW_PREFIX`, `SOUND_MUSIC`, `SOUND_RECORD`, `SOUND_EFFECTS`, `SOUND_TIMER`, `MIC_SETTINGS_CARD`, `MIC_SETTINGS_OPEN` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | `editor_sheet_sound` ("Sound"), `editor_sound_music`, `editor_sound_record`, `editor_sound_stop`, `editor_sound_effects`, `editor_sound_row_music` ("Music · from %1$s · %2$s s"), `editor_sound_row_voice_one` ("Recorded · frame %1$d"), `editor_sound_row_voice` ("Recorded · frames %1$d to %2$d"), `editor_sound_row_effect` ("Sound effect · frame %1$d"), `editor_sound_voice_name` ("Voice %1$d"), `editor_sound_recording` ("Recording · %1$s"), `editor_mic_needed`, `editor_mic_blocked_title`, `editor_mic_blocked_body`, `editor_mic_open_settings`, `editor_sound_save_failed`, `editor_sound_too_large`, `editor_sound_not_audio`, `editor_sound_no_picker`, `editor_sound_record_failed` |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Bản tiếng Việt cùng tên |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_mic.xml` | Biểu tượng `mic` |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_graphic_eq.xml` | Biểu tượng `graphic_eq` |
| Tạo | `feature/editor/src/main/res/drawable/ic_editor_stop.xml` | Biểu tượng `stop` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository.addSound` (ghi lại lời gọi, kết quả đặt được); `FakeSoundSource`, `FakeVoiceRecorder`, `FakeSoundLaunchers`; `sampleProject` có tham số `sounds` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundTest.kt` | Unit test ViewModel (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundSheetTest.kt` | Test giao diện Robolectric của bảng (có `createComposeRule()`) và ảnh `sound-recording` chụp bằng `runComposeUiTest { mainClock.autoAdvance = false ... }` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundScreenshotTest.kt` | Screenshot test tĩnh bằng `captureRoboImage("src/test/screenshots/<Tên>.png") { ... }`, không có `createComposeRule()`: `sound_light`, `sound_dark`, `sound_small`, `micBlocked_light` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/drawing/SoundPlacementTest.kt` | Test hàm thuần |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Test `addSound`, `saveFrames` dời `startFrameId`, `addSound` chạy cùng lúc `saveFrames` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorMoreMenuTest.kt` | `moreMenu_unbuiltRows_callComingSoon` viết lại (mục 3.5); test dòng "Sound" mở bảng |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorRouteTest.kt` | Test effect mới qua `FakeSoundLaunchers`, `ON_STOP` dừng ghi, ra nền rồi trở lại |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModelTest.kt` | Chỉ phần dựng: hàm dựng ViewModel nhận thêm `FakeSoundSource`, `FakeVoiceRecorder` (nếu dựng ViewModel ở đây) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Chỉ khi `EditorScreen` hay `EditorSheetActions` đổi chữ ký làm file không biên dịch; ảnh chuẩn không đổi |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound_light.png` | Ảnh chuẩn cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound_dark.png` | Ảnh chuẩn cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound_small.png` | Khung thấp, bốn dòng âm thanh |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-recording_light.png` | Đang ghi, đồng hồ dừng ở thời điểm cố định |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-mic-blocked_light.png` | Thẻ quyền bị từ chối hẳn |
| Tạo | `docs/features/editor/design/review/EditorScreen_sound_light_compare.png` | Ảnh so sánh của `scripts/design-compare.sh editor` |
| Tạo | `docs/features/editor/design/review/EditorScreen_sound_dark_compare.png` | Ảnh so sánh của `scripts/design-compare.sh editor` |
| Tạo | `app/src/deviceScenarios/T-032-am-thanh.txt` | Kịch bản emulator (mục 4) |
| Sửa | `app/src/test/kotlin/com/vgl/draw/animation/MergedManifestTest.kt` | `mergedManifest_permissionsAreExactlyTheAllowedSet`: thêm `"android.permission.RECORD_AUDIO"` vào danh sách, đúng chỗ theo thứ tự chữ cái; test vẫn so đúng cả tập (ADR-0029, dữ liệu của phần plan thêm) |

Các file test khác của module dựng `EditorViewModel` qua một hàm chung trong `Fakes.kt` (nếu có): phiên sửa phần dựng theo ADR-0033/L11, không đổi câu khẳng định. Ngoài `:feature:editor` chỉ có kịch bản và `MergedManifestTest` của `:app`; `:app` không đổi code vì `EditorRoute` có giá trị mặc định cho `soundLaunchers`. Manifest mới của `:feature:editor` được đọc bởi `MergedManifestTest` (đã tìm bằng lần chạy thử, mục 4.1); `grep -rn "uses-permission\|RECORD_AUDIO" scripts/ .github/` chỉ thấy dữ liệu test của `scripts/tests/run.sh` (một quyền giả) và danh sách tên quyền của `scripts/plan-check.py` (đọc plan, không đọc manifest): không file nào khác phải đổi.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới; đi chung `feature_editor_enabled`.
- Quảng cáo: Không chạm vị trí nào. Bộ chọn nhạc và màn cài đặt giữ quảng cáo tự hiện bằng `rememberAdSuppression()` của `:core:ads` (chỉ dùng, không sửa).
- Sự kiện phân tích: Không chạm (spec mục 6 không có sự kiện cho nhạc hay ghi âm).
- File R2: Không chạm.
- Dữ liệu trên máy: file âm thanh trong thư mục dự án và trường `sounds` của `project.json` đã có trong định dạng v1, không đổi lược đồ, không khóa DataStore mới. File tạm của bản ghi trong `cacheDir/voice/`, xóa sau khi lưu.
- **Quyền truy cập:** thêm `android.permission.RECORD_AUDIO` (không `maxSdkVersion`, quyền runtime từ API 23, cần trên mọi bản từ minSdk 26 tới targetSdk 36), spec editor mục 6 cho phép (KB-13, câu hỏi 13). Không thêm: `READ_MEDIA_AUDIO`, `READ_EXTERNAL_STORAGE` (bộ chọn file của hệ thống trả quyền đọc theo uri, spec mục 6), `FOREGROUND_SERVICE_MICROPHONE` (chỉ ghi khi màn vẽ ở trước, dừng ở `ON_STOP`), `WRITE_EXTERNAL_STORAGE` (file ghi trong bộ nhớ riêng của app). `MediaMetadataRetriever`, `ContentResolver`, `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` không cần quyền.
- **Thư viện và SDK:** Không thêm. `MediaRecorder`, `MediaMetadataRetriever`, `OpenableColumns`, `MimeTypeMap` thuộc nền tảng Android; `ActivityResultContracts.OpenDocument`, `RequestPermission` thuộc `androidx-activity-compose` mà plugin `template.android.feature` đã thêm; `LocalLifecycleOwner` từ lifecycle có sẵn; `ContextCompat.checkSelfPermission`, `ActivityCompat.shouldShowRequestPermissionRationale` thuộc `androidx.core` đã có trên classpath biên dịch của feature (phiên kiểm bằng `./gradlew :feature:editor:dependencies --configuration releaseCompileClasspath`, thiếu thì dừng task vì đó là thư viện chưa nêu).

### 3.4. Phương án dự phòng

- **Điểm chưa chắc:** `MediaRecorder` trên Robolectric. Plan không gọi `MediaRecorder` trong test JVM (ViewModel dùng `FakeVoiceRecorder`), nhưng `AndroidVoiceRecorder` không có test JVM nào; nếu phiên muốn thêm test cho nó bằng `ShadowMediaRecorder` mà shadow không hỗ trợ `MediaRecorder(Context)` của API 31.
- **Điều kiện chuyển:** test của `AndroidVoiceRecorder` trên Robolectric thất bại vì shadow (không phải vì code) sau 2 lần sửa.
- **Cách làm thay:** bỏ test JVM riêng của `AndroidVoiceRecorder`, giữ lớp mỏng (chỉ gọi API nền tảng), kiểm nó bằng bước tay trên máy thật (emulator của CI không có micro). Tiêu chí và test của ViewModel ở mục 4 giữ nguyên.

### 3.5. Hành vi đã có bị đổi

`python3 scripts/existing-tests.py docs/features/editor/plans/T-032-am-thanh-nhac-ghi-am.md` (chạy ngày 2026-12-20 trên `origin/main` bb88ac6): 1353 test dùng tên hay tag của các file plan sửa; "Cần xem trước" 72, "Nên xem" 290. Gần như mọi test được liệt kê vì dùng `EditorTestTags`, `EditorScreen` hay `hold`, không vì hành vi plan đổi. Plan không đổi bố cục của màn vẽ khi bảng "Sound" đóng, nên các test đo vị trí và kích thước của chúng giữ nguyên. Các test dưới đây kiểm đúng hành vi plan đổi hay chạm tới.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Dòng "Sound" của menu "thêm" gọi `onMoreComingSoon` như "Import" và "Replay tour" | Dòng "Sound" gọi `onSoundOpen` và mở bảng `EditorSheet.SOUND` | `EditorMoreMenuTest.moreMenu_unbuiltRows_callComingSoon` (vòng `IMPORT`, `SOUND`, `REPLAY_TOUR`, đếm `comingSoon` tới 3) | Câu mới, viết lại tại chỗ: vòng chỉ còn `IMPORT`, `REPLAY_TOUR`, `comingSoon` tới 2; chạm `SOUND` thì `soundOpens == 1` và `comingSoon` vẫn 2; không công tắc nào đổi |
| Menu có sáu dòng theo thứ tự thiết kế, có dòng "Sound" | Không đổi | `EditorMoreMenuTest.moreMenu_sixRows_inDesignOrder_withText` | Giữ |
| `onMoreComingSoon` đóng menu, gửi `ComingSoon` | Không đổi; chỉ KDoc bỏ "Sound" | `EditorGuidesTest.moreComingSoon_closesMenu_emitsEffect` | Giữ |
| `saveFrames` ghi `frames`, các phần khác của dự án không đổi | `saveFrames` dời `startFrameId` của âm thanh đặt ở khung bị xóa | `DefaultEditorRepositoryTest.saveFrames_writesFrames_keepsLayersAndName`, `saveFrames_removedThenRestored_loadFrameReadsOldCells`, `saveFrames_projectGone_isGone_failuresMapped` | Giữ: dự án mẫu của các test đó không có âm thanh, `sounds` vẫn rỗng; thêm test mới ở mục 4 |
| Manifest gộp có đúng 11 quyền | Thêm `RECORD_AUDIO`, 12 quyền | `MergedManifestTest.mergedManifest_permissionsAreExactlyTheAllowedSet` (đã thất bại đúng lý do này ở lần chạy thử, mục 4.1) | Câu mới: danh sách mong đợi có thêm `"android.permission.RECORD_AUDIO"`, vẫn `assertEquals` cả tập đã sắp |
| `EditorSheet` có 11 phần tử | Thêm `SOUND`, `atBottom` đúng | Test khôi phục bảng từ `SavedStateHandle` (`EditorGuidesTest.savedState_*`, `EditorRouteTest.recreate_*`) | Giữ; không test nào liệt kê đủ `EditorSheet` (đã grep `EditorSheet.entries`, `EditorSheet.values`) |

## 4. Kiểm thử

Dữ liệu chung: `sampleProject(frameCount = 48)` của `Fakes.kt` (tốc độ khung cố định `FPS_12`; plan thêm tham số `sounds`), khung đang mở là 12 (chỉ số 11) như thiết kế, trừ khi ghi khác.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-13, mở bảng từ menu | Unit test | `EditorSoundTest.soundRow_opensSoundSheet_closesMenu`: `onSoundOpen()` thì `sheet == SOUND`, không có effect `ComingSoon` |
| KB-13, mở bảng từ menu | Compose UI test | `EditorMoreMenuTest.moreMenu_soundRow_callsSoundOpen` và câu mới của mục 3.5 |
| KB-13, danh sách và ba nút | Compose UI test | `EditorSoundSheetTest.sheet_showsRowsInOrder_andThreeButtons`: dự án có nhạc "Lofi beat.mp3" (null, 4000 ms), giọng "Voice 1" (khung 8, 1080 ms), hiệu ứng "Boing" (khung 12): ba dòng theo thứ tự với "Music · from 0:00 · 4.0 s", "Recorded · frames 8 to 20", "Sound effect · frame 12"; có "Music", "Record", "Effects", mỗi nút cao ít nhất 48 dp |
| KB-13, chữ của dòng | Unit test | `SoundPlacementTest`: `lastFrame` với 12 fps, bắt đầu khung 8 (chỉ số 7), 1080 ms thì khung cuối 20; 1 ms thì 8 (một khung, chuỗi "frame 8"); vượt cuối dự án thì 48; khung có `hold = 3` ở giữa được tính 3 lần thời lượng; `startTimeMillis` khung 1 là 0, khung 13 ở 12 fps là 1000 (chuỗi "0:01"); làm tròn 4049 ms thành "4.0", 4050 thành "4.1" |
| KB-13, "Music" mở bộ chọn | Unit test | `EditorSoundTest.music_click_sendsPickMusic`: `onMusicClick()` gửi `EditorEffect.PickMusic` |
| KB-13, "Music" mở bộ chọn | Compose UI test | `EditorRouteTest.pickMusic_effect_launchesPicker_withAudioType`: `FakeSoundLaunchers.pickMusicCalls == 1`, kiểu `audio/*`; bộ chọn không có ứng dụng (bản giả ném `ActivityNotFoundException`) thì snackbar `editor_sound_no_picker` và quảng cáo được thả (`release` gọi một lần) |
| KB-13, chọn bài thì thêm vào dự án | Unit test | `EditorSoundTest.musicPicked_copiesAndAddsClip`: `FakeSoundSource` trả `Ok("Lofi beat.mp3", "mp3", 4000, bytes)`; `addSound` được gọi một lần với `type = MUSIC`, `title = "Lofi beat.mp3"`, `fileExtension = "mp3"`, `startFrameId = null`, `durationMillis = 4000`, `effectSource = null`, đúng byte; `Ready.project.sounds` có clip đó |
| KB-13, chọn bài thì thêm vào dự án | Unit test | `EditorSoundTest.musicPicked_null_changesNothing`: `onMusicPicked(null)` (đóng bộ chọn) không gọi `readMusic` hay `addSound` |
| Lỗi khi thêm nhạc | Unit test | `EditorSoundTest.musicPicked_tooLarge_showsError`, `_notAudio_showsError`, `_saveFailed_showsError_projectUnchanged` (`addSound` trả `Failed(NO_SPACE)`): effect đúng loại, `project.sounds` không đổi, `soundBusy` về `false` |
| Lưu nhạc trong kho | Unit test (Robolectric) | `DefaultEditorRepositoryTest.addSound_writesFile_thenProjectJson`: đọc lại bằng `store.read` có clip, `store.readFile(ProjectFile.Sound)` trả đúng byte. Đối chứng: `addSound_projectSaveFails_deletesFile` (kho có `projects.save` trả `WRITE_FAILED`): file `sounds/<id>.mp3` không còn, `project.json` không có clip. `addSound_missingProject_returnsGone` |
| Âm thanh không mất khi lưu phần khác | Unit test (Robolectric) | `DefaultEditorRepositoryTest.saveLayers_afterAddSound_keepsSounds` và `saveFrames_afterAddSound_keepsSounds` |
| Xóa khung có giọng | Unit test | `SoundPlacementTest.reattach_movesToPreviousFrame` (giọng ở khung 8, xóa khung 8 thì về khung 7), `reattach_firstFrameDeleted_movesToNewFirst`, `reattach_keepsMusicNull`; `DefaultEditorRepositoryTest.saveFrames_deletedStartFrame_projectStillReadable`: sau `saveFrames` bỏ khung có giọng, `store.read` trả `Ok` (không phải lỗi "sound starts at no frame") |
| Xóa khung có giọng, màn hình khớp đĩa | Unit test | `EditorSoundTest.deleteVoiceStartFrame_rowMovesToPreviousFrame`: "Voice 1" đặt ở khung 8 (1080 ms), xóa khung 8: `Ready.project.sounds` có `startFrameId` của khung 7, dòng ghi "Recorded · frames 7 to …" (khung cuối theo `lastFrame` trên danh sách khung mới), không cần mở lại dự án |
| Thêm âm thanh cùng lúc vòng tự lưu | Unit test (Robolectric) | `DefaultEditorRepositoryTest.addSound_concurrentWithSaveFrames_keepsClip`: chạy `addSound` và `saveFrames` cùng lúc (`async` trên hai coroutine, lặp nhiều lần); sau đó `store.read` có clip và có danh sách khung mới |
| KB-13, "Record" lần đầu hỏi quyền | Unit test | `EditorSoundTest.record_noPermission_requestsPermission`: `onRecordClick(hasPermission = false)` với `micAccess = UNKNOWN` gửi `RequestMicPermission`, không gọi `recorder.start()` |
| KB-13, cho phép thì ghi | Unit test | `EditorSoundTest.permissionGranted_startsRecording_atCurrentFrame`: `onMicPermissionResult(granted = true, canAskAgain = true)` gọi `start()`, `recording.startFrameId` là id khung 12; `record_withPermission_startsAtOnce` |
| KB-13, giọng đặt từ khung hiện tại | Unit test | `EditorSoundTest.stop_savesVoice_fromStartFrame`: bắt đầu ở khung 12, đổi sang khung 20 trong lúc ghi, `onStopRecording()` với `FakeVoiceRecorder` trả 1500 ms: `addSound` với `type = VOICE`, `title = "Voice 1"`, `fileExtension = "m4a"`, `startFrameId` khung 12; lần ghi thứ hai tên "Voice 2" (`nextVoiceNumber` đếm giọng đã có, kể cả trong dự án mở lại) |
| Đồng hồ ghi | Unit test | `EditorSoundTest.recording_clockAdvances`: `advanceTimeBy(2_000)` thì `elapsedMillis` từ 1750 tới 2000; sau khi dừng không còn job chạy (`advanceUntilIdle` kết thúc) |
| Ghi lỗi | Unit test | `EditorSoundTest.recorderStartFails_showsRecordFailed` (`start()` trả `false`): effect `editor_sound_record_failed`, `recording == null`; `stopReturnsNull_savesNothing` |
| KB-13, từ chối quyền thì báo | Unit test | `EditorSoundTest.permissionDenied_showsMicNeeded_musicStillEnabled`: `granted = false, canAskAgain = true` gửi `MicNeeded`, `micAccess = DENIED`, `soundBusy == false` |
| KB-13, từ chối hẳn thì giải thích và mở cài đặt | Unit test | `EditorSoundTest.permissionBlocked_recordShowsSettingsCard`: `granted = false, canAskAgain = false` đặt `micAccess = BLOCKED`; `onRecordClick(false)` lần sau đặt `showMicSettings = true`, không gửi `RequestMicPermission`; `onOpenMicSettings()` gửi `OpenAppSettings`; `onMicSettingsReturn(true)` ẩn thẻ và đặt `micAccess = UNKNOWN`; `onMicSettingsReturn(false)` giữ thẻ |
| KB-13, từ chối hẳn thì giải thích và mở cài đặt | Compose UI test | `EditorSoundSheetTest.micBlocked_showsCard_andOpenSettingsButton`: thẻ `MIC_SETTINGS_CARD` có `editor_mic_blocked_title`, `editor_mic_blocked_body`, nút `MIC_SETTINGS_OPEN` gọi `onOpenMicSettings`; "Music" vẫn bấm được. `micBlocked_settingsButton_textColor`: vẽ `decorView` ra `Bitmap`, màu điểm giữa chữ của nút gần `onPrimary` hơn `primary` (CLAUDE.md, nút trên nền khác màu) |
| Cổng quyền mở rồi đóng | Unit test | `EditorSoundTest.permissionRevokedAfterGrant_asksAgain`: đã ghi một lần, rồi `onRecordClick(hasPermission = false)` gửi `RequestMicPermission` chứ không gọi `start()` (quyền kiểm ngay trước mỗi lần ghi, không nhớ lần cho phép trước) |
| Ra nền khi đang ghi | Compose UI test | `EditorRouteTest.recording_activityStopped_savesVoice`: `ActivityScenario` đang ghi, `moveToState(CREATED)` gọi `stop()` một lần và lưu giọng; `moveToState(RESUMED)` không tự ghi tiếp, nút là "Record" |
| Ra nền khi chờ cài đặt | Compose UI test | `EditorRouteTest.openSettings_holdsAds_releasesOnResume`: effect `OpenAppSettings` gọi `hold` rồi mở; `moveToState(CREATED)` rồi `RESUMED` gọi `release` một lần và `onMicSettingsReturn` với quyền của bản giả |
| Đóng bảng hay rời màn khi đang ghi | Unit test | `EditorSoundTest.closeSheetWhileRecording_savesVoice`, `onCleared_whileRecording_cancels` (`cancel()` gọi một lần, không gọi `addSound`) |
| Dựng lại activity | Compose UI test | `EditorRouteTest.recreate_withSoundSheet_reopensSheet_notRecording`: bảng `SOUND` mở lại sau `recreate()`, `recording == null` |
| KB-13, "Effects" | Unit test | `EditorSoundTest.effects_click_showsComingSoon` (tạm, T-033 thay) |
| Không ghi dữ liệu người dùng vào log | Unit test | `EditorSoundTest.musicPicked_logsNoTitle`: `RecordingAppLogger` không có dòng chứa "Lofi" hay chuỗi uri |
| Giao diện màn hình X | Screenshot test | `EditorSoundSheetTest.soundRecording_light` (`EditorScreen_sound-recording_light.png`, đồng hồ `0:02`, `runComposeUiTest { mainClock.autoAdvance = false ... }`, `advanceTimeBy(500)` vì nút ghi không có hiệu ứng chạy mãi nhưng giữ cố định cho chắc), `EditorSoundScreenshotTest.micBlocked_light` (`EditorScreen_sound-mic-blocked_light.png`). Mỗi `captureRoboImage` ghi thẳng `"src/test/screenshots/<Tên>.png"` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorSoundScreenshotTest.sound_small` (`EditorScreen_sound_small.png`): bốn dòng (thêm "Voice 2"), danh sách cuộn được (`performScrollToNode` tới dòng cuối), ba nút không bị cắt: đáy nút nằm trong khung |
| Đúng thiết kế (khi có `design/screens/`) | Screenshot test cùng tên với từng ảnh thiết kế (`qualifiers = "en-w411dp-h891dp-xxhdpi"`), ảnh so sánh `scripts/design-compare.sh editor`, rà soát độc lập theo mục 7 của mẫu thiết kế. Ảnh thiết kế của ticket khác (T-018, T-022 đến T-031, T-033 đến T-041, T-060, T-062): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` | `EditorScreen_sound_light.png`, `EditorScreen_sound_dark.png` |
| Ảnh thiết kế `sound` (dữ liệu) | Screenshot test | `EditorSoundScreenshotTest.sound_light`, `EditorSoundScreenshotTest.sound_dark`: dự án "Bouncing ball", 48 khung, khung 12, ba dòng như thiết kế, phần quảng cáo đầu màn là thẻ giả như các ảnh thiết kế khác của module |
| Chữ đúng bảng chữ của thiết kế | Compose UI test | `EditorSoundSheetTest.sheet_textsMatchDesignTable`: "Sound" (`titleLarge`), "Lofi beat.mp3", "Music · from 0:00 · 4.0 s", "Voice 1", "Recorded · frames 8 to 20", "Boing", "Sound effect · frame 12", "Music", "Record", "Effects" như bảng chữ ở `design/README.md`; chữ của dòng không bị cắt ba chấm (`isLineEllipsized` false qua `GetTextLayoutResult`) |
| KB-13, mở bảng, ba nút, Back đóng bảng | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-032-am-thanh.txt`) | Tệp kịch bản: menu "thêm", "Sound", không có "Coming soon", có "Music", "Record", "Effects", ảnh `sound-empty`; Back đóng bảng. Không ghi âm, vì emulator của CI chạy `-noaudio`. Đã kiểm cú pháp bằng `python3 scripts/device-scenario.py check` |
| KB-13, ghi giọng thật | Kiểm tra thủ công (máy thật: emulator của CI chạy `-noaudio`, không có micro) | Đã cho quyền ghi âm: mở bảng "Sound", bấm "Record", nút thành "Stop" và đồng hồ chạy; chờ khoảng 2 giây, bấm "Stop": dòng "Voice 1" hiện với "Recorded · frame n" hoặc "Recorded · frames n to m", n là khung đang mở lúc bấm "Record"; mở lại dự án vẫn còn |
| KB-13, hộp hỏi quyền, từ chối, từ chối hẳn, nút mở cài đặt | Kiểm tra thủ công (máy thật: khác, `fresh` của trình chạy kịch bản cấp sẵn mọi quyền runtime nên không tái hiện được hộp hỏi và lần từ chối) | Trên bản staging mới cài: bấm "Record", hộp hỏi hiện; "Don't allow" thì snackbar cần quyền, "Music" vẫn chọn được bài; bấm "Record" và từ chối lần hai; bấm "Record" lần ba thì thẻ giải thích và "Open settings" hiện; mở cài đặt, cho quyền, trở lại: thẻ ẩn, "Record" ghi được |
| KB-13, nhạc từ bộ chọn thật | Kiểm tra thủ công (máy thật: khác, emulator CI không có sẵn file âm thanh và trình chạy không điều khiển được bộ chọn của hệ thống) | Chọn một file mp3 trong Downloads: dòng "Music · from 0:00 · <thời lượng> s" hiện, tên đúng; mở lại dự án vẫn còn; sao lưu `.frameloop` rồi khôi phục vẫn còn |
| Chất lượng giọng ghi | Kiểm tra thủ công (máy thật: khác, chất lượng micro thật) | Ghi khoảng 5 giây, kiểm thời lượng trên dòng gần đúng; phát thử chờ T-035 |

**Bước đối chứng.** `musicPicked_null_changesNothing` và `stopReturnsNull_savesNothing` dễ qua trên khung rỗng: viết cạnh `musicPicked_copiesAndAddsClip` và `stop_savesVoice_fromStartFrame` (dữ liệu đúng cạnh dữ liệu sai), và test của kho đặt `addSound_projectSaveFails_deletesFile` cạnh `addSound_writesFile_thenProjectJson`.

**Mọi đường tới lời ghi âm** (`recorder.start()`): bấm "Record" khi có quyền, kết quả cho phép của hộp hỏi, trở lại từ cài đặt rồi bấm "Record". Cả ba đi qua một hàm riêng `startRecordingIfAllowed(hasPermission)`, có test cho từng đường ở trên. Mọi đường tới lời dừng (`stop()`): "Stop", đóng bảng, `ON_STOP`, hết 5 phút (`FakeVoiceRecorder.reachMaxDuration()`, test `recording_maxDuration_savesVoice`); `onCleared` gọi `cancel()`.

**Ngoại lệ viết test trước:** `AndroidVoiceRecorder` và `AndroidSoundSource` (lớp mỏng gọi API nền tảng, không có test JVM; kiểm bằng bước tay trên máy thật, phương án dự phòng mục 3.4), `rememberEditorSoundLaunchers` thật (như `rememberSystemFilePickers`, có `FilePickersTest` ở `:feature:projects`; phiên viết một test tương tự nếu kịp, không bắt buộc), biểu tượng vector, chuỗi `values-vi`, tệp kịch bản emulator (chạy ở `device-session` cuối phiên, không thất bại trước được).

### 4.1. Chạy thử

- **Đã chạy thử:** 2026-12-20, nhánh thử `trial/T-032-am-thanh` từ `origin/main` bb88ac6, commit 539d6ea (chỉ trên máy của phiên viết plan, chưa đẩy). Nhánh có `feature/editor/src/main/AndroidManifest.xml` với `RECORD_AUDIO` và một file tạm `data/TrialAudioApis.kt` gọi mọi API mà plan dùng: `ContextCompat.checkSelfPermission`, `ActivityCompat.shouldShowRequestPermissionRationale`, `ActivityResultContracts.RequestPermission`, `OpenDocument`, `MediaRecorder(Context)` (API 31) và hàm dựng cũ, `setMaxDuration`, `MediaMetadataRetriever`, `OpenableColumns`, `MimeTypeMap`. Kỹ thuật lần đầu dùng trong dự án: quyền runtime, `MediaRecorder`, `MediaMetadataRetriever`, manifest riêng của `:feature:editor`. Cũng đã chạy `python3 scripts/device-scenario.py check` cho nội dung tệp kịch bản của mục 4 (không lỗi) và `python3 scripts/existing-tests.py` cho mục 3.5.
- **Lệnh:** `./gradlew --max-workers=2 :feature:editor:compileDebugKotlin :app:processStagingDebugMainManifest`; rồi cùng lệnh manifest khi bỏ tạm manifest của `:feature:editor`, so danh sách `uses-permission` của `app/build/intermediates/merged_manifest/stagingDebug/processStagingDebugMainManifest/AndroidManifest.xml`; `timeout 40m scripts/check.sh` trên nhánh thử.
- **Kết quả:** Biên dịch qua: mọi lớp trên có trên classpath biên dịch của `:feature:editor` (`androidx.core` và `androidx-activity-compose` đã có), không thư viện mới. Manifest gộp trước và sau chỉ khác một dòng: thêm `android.permission.RECORD_AUDIO`; không quyền nào khác bị kéo vào. `timeout 40m scripts/check.sh` (2026-12-20, 3 phút 37 giây, `BUILD FAILED`) thất bại ở hai chỗ: (1) `:feature:editor:ktlintMainSourceSetCheck` vì file tạm `TrialAudioApis.kt` có dòng 121 ký tự (lỗi của file tạm, code thật phải ngắt dòng); (2) `:app:testStagingDebugUnitTest`, `MergedManifestTest.mergedManifest_permissionsAreExactlyTheAllowedSet`: danh sách quyền mong đợi không có `RECORD_AUDIO`. Lỗi (2) là lý do test này có, nên plan thêm file đó vào mục 3.2 và câu mới vào mục 3.5. Chưa chạy lại `check.sh` sau khi sửa hai lỗi này (hết giờ của phiên viết plan); không thấy lỗi nào khác trong log trước khi build dừng, nhưng Gradle dừng ở lỗi đầu của mỗi nhánh task nên chưa chắc các task còn lại qua. Chưa có test Robolectric tạm nào cho `ShadowMediaRecorder` hay hộp hỏi quyền (chạy thử: chưa chạy xong, hết giờ của phiên viết plan; phương án dự phòng mục 3.4 không cần thử trước vì nó chỉ bỏ test JVM của lớp mỏng). Không thêm thư viện hay module, nên không cần `assembleStagingRelease`.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 3 (quyền mới `RECORD_AUDIO` trong `AndroidManifest.xml`; spec editor mục 6 đã cho phép). Mức Cao, cần duyệt chéo.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module feature cộng một tệp kịch bản và `MergedManifestTest` của `:app`, khoảng 39 file (gồm 5 ảnh chuẩn, 2 ảnh so sánh, 3 biểu tượng); đổi giao diện công khai `EditorRepository`, `EditorRoute`, `EditorSheetActions`, `EditorUiState.Ready` |
| B. Độ rõ của yêu cầu | 2 | Spec và thiết kế bảng đã duyệt, nhưng thiết kế không có trạng thái đang ghi và thẻ từ chối hẳn; chỗ đặt nhạc, giới hạn thời lượng, hoàn tác chưa chốt (câu hỏi 2 đến 5) |
| C. Khả năng kiểm chứng tự động | 2 | Logic có test JVM với bản giả; hộp hỏi quyền, từ chối hẳn, bộ chọn file thật và micro thật chỉ kiểm trên máy thật; ghi âm thật không có kiểm tra tự động nào trên máy (emulator của CI không có micro), kịch bản emulator chỉ mở và đóng bảng |
| D. Ảnh hưởng chéo | 2 | Sửa `EditorViewModel.kt`, `EditorSheets.kt`, `EditorScreen.kt`, `EditorUiState.kt`, `DefaultEditorRepository.kt`, `Fakes.kt` mà mọi ticket của màn vẽ cùng sửa (T-033 đến T-039) |
| E. Độ mới của kỹ thuật | 2 | Quyền runtime và `MediaRecorder` chưa có trong dự án nhưng phổ biến, có tài liệu |
| **Tổng** | 10 (tham khảo) | **Mức: Cao** (chạm điểm chặn 3) |

Điểm chặn không chạm: 2 (không thêm SDK hay thư viện), 7 (không sửa `:core:*`; `:core:project`, `:core:ads` chỉ được dùng), 9 (trường `sounds` và `ProjectFile.Sound` đã có trong định dạng v1, không chuyển đổi dữ liệu cũ), 4 (không sự kiện mới).

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: các file chung của màn vẽ (mục 5, D); manifest gộp của `:app` có thêm `RECORD_AUDIO`; mục quyền trên trang Data safety của Play đổi theo (việc của người, câu hỏi 7).
- Task khác trong sprint có thể xung đột: T-033 (hiệu ứng cơ bản) dùng lại bảng và `addSound`, thay `onEffectsClick`; T-034 (gói hiệu ứng) thêm mục "Effect packs" và thẻ mời vào `EditorSoundSheet.kt`; T-035 (phát thử) đọc `sounds`; T-030, T-031 đã merge và đổi `saveFrames`, plan này sửa tiếp hàm đó.
- Đề xuất thứ tự chạy: chạy trước T-033, T-034, T-035; không chạy cùng danh sách với plan khác sửa `saveFrames` hay `EditorSheets.kt` trừ khi xếp nối tiếp.

## 7. Điều kiện dừng riêng

- Manifest gộp của `:app` có thêm quyền nào khác ngoài `RECORD_AUDIO` thì dừng.
- Cần sửa `:core:project` (ví dụ `ProjectFormat` từ chối `m4a`, hay `ProjectRepository.save` xóa file `sounds/`) thì dừng: đó là điểm chặn 7 chưa duyệt.
- Cần dịch vụ chạy nền hay quyền `FOREGROUND_SERVICE_MICROPHONE` để ghi tiếp khi ra nền thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Lối vào bảng "Sound":** spec câu 1 chọn menu "thêm"; plan đổi dòng "Sound" của menu từ "Coming soon" thành mở bảng. Không thêm lối vào khác (thiết kế `drawing` không có nút riêng).
   - Đề xuất của AI: giữ đúng như vậy.
2. **Nhạc đặt ở đâu:** ticket ghi "đặt từ khung hiện tại" cho cả bảng, KB-13 chỉ nói giọng đặt từ khung hiện tại, thiết kế ghi nhạc "from 0:00" khi đang ở khung 12.
   - Đề xuất của AI: nhạc luôn đặt từ đầu dự án (`startFrameId = null`), giọng đặt từ khung hiện tại. Dời chỗ đặt hay cắt nhạc để bản sau.
3. **Trạng thái đang ghi và thẻ từ chối hẳn không có trên thiết kế.**
   - Đề xuất của AI: đang ghi thì nút "Record" thành "Stop" (biểu tượng `stop`, cùng kiểu nút) và một dòng "Recording · 0:02" phía trên ba nút; thẻ từ chối hẳn dùng kiểu thẻ mời có sẵn trong bảng cọ, nằm trên ba nút. Hai ảnh chuẩn `sound-recording`, `sound-mic-blocked` để người xem; không dựng thêm trên Figma, trừ khi anh muốn.
4. **Giới hạn bản ghi:** spec không nói.
   - Đề xuất của AI: tối đa 5 phút mỗi lần ghi, tới hạn tự dừng và lưu; nhạc tối đa 64 MB (bằng giới hạn file của bản sao lưu), lớn hơn thì báo "This file is too large". Không giới hạn số âm thanh ngoài `BackupFormat.MAX_SOUNDS = 1000`.
5. **Hoàn tác:** KB-11 không nhắc âm thanh.
   - Đề xuất của AI: thêm nhạc hay giọng lưu ngay, không vào lịch sử hoàn tác; xóa âm thanh không có ở bản này (spec không có tiêu chí xóa). Nếu cần xóa, thêm vào T-033 hay một ticket riêng.
6. **Chạy thử chưa xong** (mục 4.1): đã biên dịch các API và so manifest gộp; `scripts/check.sh` trên nhánh thử thất bại vì ktlint của file tạm và vì `MergedManifestTest` (đã đưa vào mục 3.2), chưa chạy lại sau khi sửa; chưa có test Robolectric tạm cho `ShadowMediaRecorder` và hộp hỏi quyền; nhánh thử chưa đẩy.
   - Đề xuất của AI: trước khi duyệt, một phiên ngắn sửa hai lỗi trên nhánh thử (ngắt dòng, thêm `RECORD_AUDIO` vào `MergedManifestTest`) rồi chạy lại `timeout 40m scripts/check.sh` và ghi kết quả vào mục 4.1. Test tạm cho `ShadowMediaRecorder` không bắt buộc, vì ViewModel chỉ dùng bản giả và lớp gọi `MediaRecorder` là ngoại lệ viết test trước có kịch bản emulator.
7. **Quyền mới và Play:** `RECORD_AUDIO` đổi khai báo Data safety (âm thanh, ghi âm giọng, chỉ trên máy, không gửi đi) của bản phát hành.
   - Đề xuất của AI: người phụ trách sản phẩm biết trước khi duyệt (risk-scoring mục 3) và cập nhật khai báo trên Play Console trước lần phát hành có T-032.
8. **Xóa khung có giọng:** plan dời giọng về khung còn lại gần nhất phía trước, vì định dạng dự án từ chối âm thanh trỏ tới khung không còn. Cách khác là xóa luôn giọng đó.
   - Đề xuất của AI: dời, không xóa, vì người dùng không mất bản ghi.
9. **Hoàn tác lần xóa khung không trả giọng về chỗ cũ:** lần dời `startFrameId` khi xóa khung không nằm trong lịch sử hoàn tác, nên hoàn tác lần xóa thì khung trở lại nhưng giọng vẫn ở khung trước đó.
   - Đề xuất của AI: bước xóa khung trong lịch sử giữ `startFrameId` cũ của các âm thanh bị dời, hoàn tác thì trả lại. Nếu muốn giữ plan nhỏ thì chấp nhận hành vi này ở bản đầu và ghi vào ticket sau.
10. **Ghi chú:** nút "Effects" của KB-13 vẫn hiện "Coming soon" trong ticket này (làm ở T-033), nên KB-13 chưa chấp nhận đủ khi chỉ có T-032.
   - Đề xuất của AI: chấp nhận KB-13 sau khi T-033 merge.

Rà soát độc lập lúc soạn (RUN-20261220-01): 1 chặn, 6 nên sửa, 5 ghi chú; đã sửa: kịch bản emulator không cần micro, ghi âm thật thành bước tay trên máy thật (chặn); tách `EditorSoundScreenshotTest`; ViewModel gọi `reattach` khi xóa khung, có test; `Mutex` trong kho, có test chạy cùng lúc; dữ liệu `sampleProject(frameCount = 48)`; dòng `EditorSheet` ở mục 3.5. Thành câu hỏi: hoàn tác lần xóa khung (câu 9), "Effects" của KB-13 thuộc T-033 (câu 10).

## 9. Quyết định duyệt

- **Quyết định:** Duyệt / Dừng / Duyệt có điều kiện
- **Người duyệt:** <tên>, **duyệt chéo:** <tên, nếu rủi ro cao>
- **Ghi chú:** <điều kiện, yêu cầu sửa, trả lời câu hỏi ở mục 8>

## 10. Nhật ký thực hiện
