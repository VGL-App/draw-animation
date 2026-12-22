---
ticket: T-033
title: Hiệu ứng âm thanh cơ bản từ R2
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 16.9M        # trung vị cỡ M của scripts/token-usage.py estimate (28 task); ticket ghi S nhưng phạm vi thật cỡ M (mục 5, A)
blocking_points: [r2]        # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật                # người duyệt
cross_reviewer: Nhật          # bắt buộc khi risk_level là high
approved_at: 2026-12-22
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-033: HIỆU ỨNG ÂM THANH CƠ BẢN TỪ R2

## 1. Tóm tắt

Nút "Effects" của bảng "Sound" (T-032) mở danh sách bộ hiệu ứng cơ bản ngay trong bảng: lần đầu tải `sounds/basic/v1/index.json` rồi từng tệp âm thanh của bộ qua `RemoteAssets` của `:core:assets` (giữ trên máy, lần sau không tải lại); chạm một hiệu ứng thì nó được chép vào dự án và đặt tại khung hiện tại (`SoundClip` loại `EFFECT`, qua `EditorRepository.addSound` của T-032). Tải lỗi thì bảng báo lỗi và có "Try again"; "Music" và "Record" vẫn dùng được. Plan đặt hợp đồng tệp trên R2 (điểm chặn 8): tên thư mục, định dạng chỉ mục, luật tên tệp. Kiểm chứng bằng unit test của bộ đọc chỉ mục, của kho hiệu ứng với `RemoteAssets` giả và tệp mẫu trong `src/test/resources`, của ViewModel, test giao diện Robolectric, screenshot test và một đoạn nối vào kịch bản emulator của bảng "Sound" chỉ chờ trạng thái ổn định (danh sách hay báo lỗi, vì tệp thật chờ T-055).

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-13 | Khi bấm "Effects" thì chọn được hiệu ứng trong bộ cơ bản miễn phí; hiệu ứng được đặt tại khung hiện tại | "Effects" thay danh sách âm thanh của bảng bằng danh sách "Basic effects" (thiết kế không có trạng thái này, câu hỏi 1). Chạm một dòng: tệp của hiệu ứng được chép vào dự án (`sounds/<id>.<đuôi>`, `SoundClip.type = EFFECT`, `startFrameId` = khung đang mở lúc chạm, `effectSource = EffectSource("basic", <mã hiệu ứng>)`), bảng trở về danh sách âm thanh có dòng mới "Sound effect · frame n" (chuỗi của T-032). Không khóa, không quảng cáo (bộ cơ bản luôn miễn phí, KB-14 tiêu chí 6) |
| KB-13, trường hợp đặc biệt | Khi bộ hiệu ứng chưa tải được thì bảng báo lỗi và có nút thử lại; nhạc và ghi âm vẫn dùng được | Chỉ mục hay một tệp của bộ không tải được (mất mạng, tệp chưa có trên R2, chỉ mục sai luật, tệp quá lớn): danh sách hiệu ứng thay bằng dòng báo lỗi "Sound effects could not be loaded." và nút "Try again"; ba nút đáy của bảng không đổi, "Music" và "Record" bấm được. Mất mạng thì `:core:assets` còn báo cho popup mạng chung (ADR-0024), feature không tự đọc trạng thái mạng |
| Spec mục 7, 6 | Bộ cơ bản khoảng 10 hiệu ứng, dưới 2 MB, đường dẫn có phiên bản `sounds/basic/v1/`; tải lần đầu mở "Effects", lần sau dùng bản trên máy, giữ tới khi xóa dữ liệu app | `RemoteAssets` giữ mỗi tệp trên máy và không hỏi lại R2 (ADR-0015). Plan tải cả bộ (chỉ mục và mọi tệp) khi mở "Effects" lần đầu, không tải từng tệp lúc chạm, để lần chạm không chờ mạng và bộ đã tải dùng được ngay cả khi mạng chập chờn sau đó |

Ticket ghi "nếu T-035 (phát thử) xong trước thì kiểm thêm hiệu ứng đã đặt phát đúng khung": T-035 chưa có plan, nên phần này không thuộc plan (câu hỏi 6).

Thiết kế tham chiếu: `features/editor/design/README.md`; ảnh `EditorScreen_sound_light.png`, `EditorScreen_sound_dark.png` (bảng "Sound", nút "Effects", kiểu dòng âm thanh) và `EditorScreen_sound-locked_light.png` (kiểu tiêu đề mục "Effect packs", titleSmall). Không có ảnh thiết kế cho danh sách hiệu ứng, trạng thái tải và báo lỗi (câu hỏi 1).

ADR liên quan: ADR-0006 và ADR-0015 (file tĩnh chỉ qua `RemoteAssets`, đường dẫn có phiên bản, không ghi đè trên R2), ADR-0024 (mất mạng do vỏ app báo), ADR-0019 (log), ADR-0029, ADR-0031 (test có sẵn), ADR-0043 (test emulator).

## 3. Giải pháp

### 3.1. Cách làm

**Cách lấy code từ nhánh thử.** Plan đã chạy thử trên nhánh `trial/T-033-hieu-ung`, tách từ `origin/trial/T-032-am-thanh` ở commit `085eead` (gốc T-032, bản sau rà soát trước khi duyệt của T-032; mục 4.1). Phiên chạy T-033 sau khi T-032 đã merge, trên nhánh chính. Với mỗi tệp của mục 3.2 có trên nhánh thử, phiên lấy code theo cách chung (L-024): `git fetch origin trial/T-033-hieu-ung`, rồi `git diff 085eead origin/main -- <tệp>`: rỗng (bản T-032 đã merge giống bản trên nhánh thử T-032, hay tệp T-033 tạo mới) thì `git show FETCH_HEAD:<tệp> > <tệp>`; khác thì áp phần T-033 thêm: `git diff 085eead FETCH_HEAD -- <tệp> | git apply --3way`, xung đột thì sửa tay theo mục này (ví dụ `strings.xml`: T-032 thêm `editor_sound_no_microphone` ngay trước chuỗi của T-033, giữ cả hai). Nếu `085eead` không còn trên origin (nhánh thử T-032 bị viết lại), dùng commit cha của commit T-033 đầu tiên trên nhánh thử ("tests on the empty frame (red)"). Không `git checkout <rev> -- <thư mục>`. Ảnh chuẩn và `_compare.png` không chép từ nhánh thử (vẽ trên macOS): phiên tự ghi trên máy của phiên; tệp nhị phân khác (không có ở plan này) thì so SHA-256. Nhánh `trial/*` không xóa trước khi phiên xong. Test vẫn viết trước theo bước 3 của `auto-run.md`: lần chạy đỏ trên khung rỗng của phiên phải thấy đúng lý do ghi ở mục 4.

**Hợp đồng tệp trên R2 (điểm chặn 8).** Spec mục 7 và câu hỏi 14 chỉ chốt thư mục `sounds/basic/v1/`; tên tệp và chỉ mục chưa có, plan đề xuất (câu hỏi 2):

```text
sounds/basic/v1/index.json          chỉ mục của bộ
sounds/basic/v1/<mã>.<đuôi>         mỗi hiệu ứng một tệp, ví dụ sounds/basic/v1/boing.m4a
```

```json
{
  "formatVersion": 1,
  "sounds": [
    { "id": "boing", "title": "Boing", "file": "boing.m4a", "durationMillis": 620 }
  ]
}
```

Luật (`BasicEffectsFormat.decode`, không bao giờ ném; lý do lỗi chỉ nêu luật, trường và mã hiệu ứng đã qua luật mã, không chép tên hay giá trị khác của tệp, ADR-0019):

- `formatVersion` là số nguyên 1 (lớn hơn thì "newer format", khác thì "unknown format"); trường lạ bị bỏ qua (`ignoreUnknownKeys`), để bản sau thêm trường mà app cũ vẫn đọc.
- `sounds` có từ 1 tới 30 phần tử; `id` theo luật mã của bài học (chữ thường, số, gạch nối đơn, tối đa 40 ký tự), không trùng; `title` không trống, tối đa 40 ký tự; `file` đúng bằng `<id>.<đuôi>` với đuôi chữ thường và số, 1 tới 5 ký tự (cùng luật `isValidFileExtension` của `:core:project`, `[a-z0-9]{1,5}`, để `project.json` nhận clip; hàm đó `internal` nên feature viết lại biểu thức, test so với các đuôi `m4a`, `mp3`, `ogg`, `wav`); `durationMillis` từ 1 tới 10 000.
- Mỗi tệp âm thanh tối đa 1 MiB (`MAX_EFFECT_BYTES = 1_048_576`), kiểm trên tệp đã tải; cả bộ dưới 2 MB là việc của người chọn tệp (T-055), app không cộng.
- Không có mã băm: đường dẫn có thư mục phiên bản đã đủ theo ADR-0015, và `RemoteAssets` không có cách xóa một tệp đã giữ, nên tệp sai băm sẽ hỏng mãi trên máy đó; bản sửa đi vào `sounds/basic/v2/` (câu hỏi 2).
- Thư mục phiên bản là hằng `BASIC_EFFECTS_FOLDER = "sounds/basic/v1"` trong code, không có khóa Remote Config (câu hỏi 3). Đổi bộ thì một plan mới đổi hằng.

Tệp mẫu cho test `feature/editor/src/test/resources/sounds/basic/v1/index.json` (10 hiệu ứng, chép nguyên văn vào tệp):

```json
{
  "formatVersion": 1,
  "sounds": [
    { "id": "boing", "title": "Boing", "file": "boing.m4a", "durationMillis": 620 },
    { "id": "pop", "title": "Pop", "file": "pop.m4a", "durationMillis": 180 },
    { "id": "swoosh", "title": "Swoosh", "file": "swoosh.m4a", "durationMillis": 540 },
    { "id": "click", "title": "Click", "file": "click.m4a", "durationMillis": 90 },
    { "id": "ding", "title": "Ding", "file": "ding.m4a", "durationMillis": 1200 },
    { "id": "thud", "title": "Thud", "file": "thud.m4a", "durationMillis": 400 },
    { "id": "splash", "title": "Splash", "file": "splash.m4a", "durationMillis": 900 },
    { "id": "whistle", "title": "Whistle", "file": "whistle.m4a", "durationMillis": 1500 },
    { "id": "clap", "title": "Clap", "file": "clap.m4a", "durationMillis": 300 },
    { "id": "footsteps", "title": "Footsteps", "file": "footsteps.m4a", "durationMillis": 2000 }
  ]
}
```

Tệp âm thanh của test là vài byte bất kỳ do test ghi vào thư mục tạm (`TemporaryFolder`): app chỉ chép byte vào dự án, không giải mã âm thanh.

**Tệp bắt buộc trên R2 staging.** `docs/ops/required-assets.txt` được `scripts/setup-check.sh` kiểm trước mỗi phiên (`start-run.yml`) và mỗi sáng (`env-canary.yml`): thêm dòng khi tệp chưa có trên R2 thì kiểm tra đỏ, mở `setup-broken` và mọi phiên sau bị từ chối. Tệp thật chờ T-055 (người làm). Plan vì vậy thêm ở cuối tệp một khối chú thích (script bỏ phần sau `#`, nên không đổi kết quả kiểm):

```text
# Basic sound effects (plan T-033): sounds/basic/v1/index.json and one file per effect, named <id>.<ext> as in the
# index. Uncomment these lines in T-055, after the files are on R2 staging, and add one line per effect file.
# sounds/basic/v1/index.json
```

T-055 bỏ dấu `#` và thêm từng tệp khi đã đưa lên (câu hỏi 4).

**Kho hiệu ứng.** Trong `data/` của `:feature:editor` (không phải module core: chỉ màn vẽ dùng, T-034 dùng lại trong cùng module):

```kotlin
/** One effect of the basic set (spec editor, KB-13). */
data class BasicEffect(val id: String, val title: String, val fileExtension: String, val durationMillis: Long)

sealed interface EffectSetResult {
    data class Ready(val effects: List<BasicEffect>) : EffectSetResult
    data class Unavailable(val reason: EffectSetFailure) : EffectSetResult
}

/** Why the set did not load, for the log: the screen shows one message for all. */
enum class EffectSetFailure { NETWORK, MISSING, BROKEN, OTHER }

interface SoundEffectLibrary {
    /** The basic set with every file on the device, loading what is missing. Never throws. */
    suspend fun basicSet(): EffectSetResult

    /** The bytes of [effect] once [basicSet] was ready, null when the file cannot be read. Never throws. */
    suspend fun bytesOf(effect: BasicEffect): ByteArray?
}
```

`DefaultSoundEffectLibrary @Inject constructor(assets: RemoteAssets, logger: AppLogger)` (dispatcher IO qua hàm dựng `internal` thứ hai cho test, như `DefaultEditorRepository`):

- `basicSet()` trong một `Mutex`: đã có bộ sẵn sàng trong bộ nhớ thì trả ngay, không gọi `assets`. Không thì `assets.load(AssetPath("sounds/basic/v1/index.json"))`; `Unavailable(NETWORK)` thành `NETWORK`, `NOT_FOUND` thành `MISSING`, khác thành `OTHER`. Đọc chữ (`readText` trên IO, `IOException` thành `OTHER`), `BasicEffectsFormat.decode`; `Invalid` thành `BROKEN`. Rồi `assets.load` từng `sounds/basic/v1/<file>` theo thứ tự chỉ mục; tệp nào lỗi thì dừng và trả lỗi của tệp đó (không trả danh sách thiếu: tất cả hoặc không, câu hỏi 5); tệp lớn hơn `MAX_EFFECT_BYTES` thì `BROKEN`. Xong thì giữ danh sách và vị trí tệp trong bộ nhớ, trả `Ready`. Lỗi thì không giữ gì: lần gọi sau (nút "Try again") tải lại; tệp đã tải được `RemoteAssets` trả ngay từ máy.
- `bytesOf(effect)`: đọc tệp đã giữ (`readBytes` trên IO); không có trong bộ nhớ, tệp mất hay `IOException` thì `null`, và bỏ bộ đang giữ trong bộ nhớ, để lần `basicSet()` sau (nút "Try again") hỏi lại `RemoteAssets` (tệp đã mất thì nó tải lại) thay vì trả cùng bộ hỏng (rà soát độc lập, điểm 3).
- Giới hạn của `RemoteAssets` (ADR-0015): nó giữ mọi tệp đã tải và không hỏi lại R2, không có hàm xóa một tệp đã giữ (`RemoteAssets` chỉ có `load`; plan không sửa `:core:assets`). Vì vậy `index.json` sai luật hay một tệp quá 1 MiB đã tải về là `BROKEN` mãi trên máy đó: "Try again" không bao giờ thành, muốn sửa phải ra bản app mới đọc thư mục `v2/`. Phòng bằng luật cho T-055 ở mục 6 và câu hỏi 2, 3.
- Log thẻ `Editor`: `info("Basic effects ready: <n>")`; `warn("Basic effects not loaded: <lý do> (<luật hỏng hay đường dẫn tương đối của tệp lỗi>)")`. Không ghi nội dung tệp.
- Không có `@Binds` riêng: `SoundSource` của T-032 kế thừa `SoundEffectLibrary` (`interface SoundSource : SoundEffectLibrary`), `AndroidSoundSource` nhận thêm `effects: DefaultSoundEffectLibrary` qua hàm dựng `@Inject` và ủy quyền (`SoundEffectLibrary by effects`). Lý do: `EditorViewModel` không thêm tham số hàm dựng, nên 19 tệp test dựng ViewModel (22 chỗ) giữ nguyên như T-032 để lại (lời khuyên của plan T-032); ViewModel có một nguồn âm thanh duy nhất. `DefaultSoundEffectLibrary` không `@Singleton`: bản trong bộ nhớ chỉ là tối ưu, bản trên máy do `RemoteAssets` giữ.

**ViewModel.** `EditorViewModel` không đổi hàm dựng; gọi `soundSource.basicSet()`, `soundSource.bytesOf(...)`. `EditorUiState.Ready` thêm `effects: EffectsPanel?`, null khi bảng hiện danh sách âm thanh:

```kotlin
sealed interface EffectsPanel {
    data object Loading : EffectsPanel
    data class Ready(val effects: List<BasicEffect>) : EffectsPanel
    data object Failed : EffectsPanel
}
```

- `onEffectsClick()` (thay `EditorEffect.ComingSoon` của T-032): bỏ qua khi `effects` đang `Loading` hay `Ready`; không thì `loadEffects()`: `effects = Loading`, chạy `soundSource.basicSet()` trong một `Job` riêng (`effectsJob`, hủy lần tải cũ nếu có); `Ready` thành `EffectsPanel.Ready`, `Unavailable(reason)` thành `Failed` kèm `logger.warn("Sound: effects <reason>")`. Kết quả chỉ được đặt khi bảng vẫn là `SOUND` và `effects` vẫn là `Loading` (đóng bảng hay bấm quay lại giữa lúc tải thì bỏ kết quả). Bấm "Effects" khi đang `Failed` là thử lại.
- `onEffectsRetry()`: chỉ khi `effects == Failed`, `loadEffects()`.
- `onEffectsBack()`: `effects = null`, hủy `effectsJob`.
- `onEffectPicked(id: String)`: chỉ khi `effects` là `Ready`, có hiệu ứng đó, `soundBusy == false` và không đang ghi. Lấy `startFrameId = project.frames[frameIndex].id` và danh sách khung ngay lúc chạm; khung đó bị xóa trong lúc đọc tệp hay lưu khung thì dời về khung trước nó bằng `SoundPlacement.reattachFrame(start, khung lúc chạm, khung hiện tại)` của T-032, cùng quy tắc của mọi âm thanh; đặt `soundBusy = true` (đồng bộ, nên lần chạm thứ hai liền sau bị bỏ), rồi cả khối đọc tệp, lưu khung và `addSound` chạy trên `workScope` của T-032 (không bị hủy khi rời màn, như `onMusicPicked` và `onStopRecording`), vì rời màn giữa lúc kho ghi tệp `sounds/` và lưu `project.json` sẽ để lại tệp không dòng nào trong `project.json` nhắc tới; `soundSource.bytesOf(effect)`; `null` thì `effects = Failed`, chỉ khi bảng vẫn là `SOUND` và `effects` vẫn là `Ready` (như `loadEffects`): đóng bảng hay quay lại trong lúc đọc tệp thì không đặt, để `BackHandler` của danh sách không nuốt lần Back sau và mở lại "Sound" không thấy panel lỗi (rà soát lần 2). Có byte thì lưu khung trước như `onStopRecording` của T-032 (`if (framesStale) requestSave(SaveTrigger.TIMER).join()`, vì âm thanh chỉ được bắt đầu ở khung đã có trong `project.json`), rồi `addSound(SoundClip(id = SoundClipId.random(), type = EFFECT, title = effect.title, fileExtension = effect.fileExtension, startFrameId, durationMillis = effect.durationMillis, effectSource = EffectSource("basic", effect.id)), bytes)` (hàm riêng của T-032 gọi `EditorRepository.addSound(id, clip, bytes): SaveOutcome`; plan đổi nó trả `Boolean`: `true` khi `SAVED`). Lưu được thì `effects = null` (bảng về danh sách âm thanh, dòng mới "Sound effect · frame n" ở cuối); lỗi thì `addSound` của T-032 đã gửi `EditorEffect.SoundFailed(NO_SPACE | SAVE_FAILED)`, dự án không đổi, danh sách hiệu ứng vẫn mở. Cuối cùng `soundBusy = false`. Log của `addSound` T-032: `"Sound: effect added ms=<n>"`, không có tên. Lần lưu khung trước đó thất bại thì vẫn thêm âm thanh (kho trả `FAILED` nếu khung chưa có trong `project.json`, thành `SoundFailed(SAVE_FAILED)`), cùng mẫu `onStopRecording` của T-032.
- Back của hệ thống khi đang ở danh sách hiệu ứng: về danh sách âm thanh (`onEffectsBack`), không đóng cả bảng; Back lần nữa mới đóng bảng. `EditorRoute` đăng ký `BackHandler(enabled = ready?.effects != null) { viewModel.onEffectsBack() }` ngay sau `BackHandler` của bảng (đăng ký sau thì thắng), trước `BackHandler` của ống hút màu.
- Đóng bảng: `setSheet` (mọi đường rời `SOUND` đi qua đây, cùng chỗ T-032 dừng ghi âm) đặt `effects = null` và hủy `effectsJob`. `effects` không lưu vào `SavedStateHandle`: dựng lại activity thì bảng `SOUND` mở lại ở danh sách âm thanh.
- Thêm hiệu ứng không vào lịch sử hoàn tác, như nhạc và giọng của T-032 (câu hỏi 5 của plan T-032).

Mọi đường tới lời tải bộ (`basicSet`): bấm "Effects", bấm "Try again". Mọi đường tới lời thêm (`addSound` loại `EFFECT`): chỉ `onEffectPicked`. Mỗi đường có test ở mục 4.

**Giao diện.** Trong `EditorSoundSheet.kt` của T-032, khi `effects != null` phần danh sách âm thanh được thay bằng `EffectsPanel` (tag `EFFECTS_PANEL`); tiêu đề bảng "Sound", nút đóng và ba nút đáy không đổi:

- Dòng đầu: `IconButton` quay lại (`ic_editor_arrow_back`, mô tả "Back to sounds", tag `EFFECTS_BACK`, `Modifier.size(48.dp)`: `IconButton` tự đo 40 dp, lần chạy thử đo 120 × 120 px ở xxhdpi khi không đặt cỡ) và chữ "Basic effects" kiểu `titleSmall` như tiêu đề "Effect packs" của thiết kế `sound-locked`.
- `Loading`: `CircularProgressIndicator` giữa vùng cao 58 dp (tag `EFFECTS_LOADING`).
- `Ready`: cột các dòng (tag `EFFECTS_LIST`) cao tối đa `EffectsListMaxHeight = 232.dp` (ba dòng rưỡi) và tự cuộn (`verticalScroll`), để bảng không đẩy ba nút đáy ra khỏi màn: lần chạy thử không giới hạn thì ở khung 360 × 640 đáy nút "Music" ở 2772 px trên màn 1920 px. Mỗi dòng (tag `editor_effect_row_<id>`, hàm `EditorTestTags.effectRow(id)`) cùng kiểu dòng âm thanh của T-032 (cao tối thiểu 58 dp, nền `surfaceContainer`, bo 14 dp, biểu tượng `graphic_eq` màu `secondary`, tên `titleSmall` một dòng, dòng phụ "0.6 s" `bodySmall` từ chuỗi `editor_effect_length` "%1$s s" với `SoundPlacement.seconds` của T-032), cả dòng bấm được (`clickable`, `Role.Button`); không có hình sóng bên phải (chưa đặt vào dự án).
- `Failed`: chữ "Sound effects could not be loaded." (`bodyMedium`, tag `EFFECTS_ERROR`) và `Button` "Try again" (tag `EFFECTS_RETRY`, `colors` rõ: nền `primary`, chữ `onPrimary`).
- Ba nút đáy: "Effects" khi panel đang mở vẫn bấm được (bấm lại thì như "Try again" khi lỗi, không làm gì khi đang tải hay đã có danh sách). "Music" và "Record" không đổi theo `effects`.

Mẫu làm theo: `DefaultLessonContent` và `LessonIndexFormat` của `:core:lessons` (đọc chỉ mục qua `RemoteAssets`, luật, lý do lỗi không chép nội dung), `FakeRemoteAssets` của `core/lessons/src/test/.../TestDoubles.kt`, bảng và dòng âm thanh của T-032.

**Đoạn nối vào kịch bản emulator.** T-032 nối bước mở bảng "Sound" vào `app/src/deviceScenarios/T-025-hinh-va-chu.txt` (đoạn có dòng `shot sound-empty`). T-033 chèn ngay sau dòng `shot sound-empty`, trước `back` của T-032 (nếu T-032 đã thêm bước `scroll` trước `shot sound-empty` thì vẫn chèn sau dòng `shot`):

```text
# T-033: "Effects" loads the basic set from R2. Until T-055 puts the files on R2 staging the sheet shows the error
# with "Try again"; afterwards the list. Either is a settled state; "Music" and "Record" stay.
tap id=editor_sound_effects
wait id=editor_effects_list | id=editor_effects_error 30
expect_no text="Coming soon"
expect id=editor_sound_music
expect id=editor_sound_record
shot sound-effects
tap id=editor_effects_back
expect_no id=editor_effects_panel
expect id=editor_sound_music
```

Sau nút quay lại không có `wait`: bảng "Sound" của dự án mới không có dòng âm thanh nào, nên không có phần tử chỉ có ở danh sách âm thanh để chờ (ba nút đáy có ở cả hai); panel mất trong một khung hình, còn một lần đọc màn hình (`uiautomator dump`) mất hơn một giây, nên `expect_no` sau `tap` đủ. `back` của T-032 ngay sau đó đóng bảng.

Dòng `criterion:` thêm ở cuối: `; (T-033) chạm "Effects" thì bảng hiện danh sách hiệu ứng cơ bản hay dòng báo lỗi có "Try again" (tệp trên R2 chờ T-055), không có "Coming soon", "Music" và "Record" vẫn còn (ảnh `sound-effects`), nút quay lại trả về bảng "Sound"`.

**Thời gian và `timeout:`.** Số thật của `device-session` RUN-20261220-01 (nhánh chính `27f093d`, lần chạy 50611423196): `T-025-hinh-va-chu.txt` 194 giây với `timeout: 270`; `T-022-bang-co.txt` 149 giây (`timeout: 240`); `T-024-to-mau.txt` 154 giây (`timeout: 290`); cả lượt khoảng 855 giây trong ngân sách `DEVICE_SCENARIOS_BUDGET` 1600. Plan T-032 nâng `T-025` lên `timeout: 290` cho bước bảng "Sound" của nó. Bước T-033 thêm khoảng 10 giây thật (một `tap`, một `wait` thấy ngay dòng lỗi vì R2 trả 404 cho `index.json` chưa có, ba lần đọc màn hình, một ảnh), tối đa khoảng 45 giây nếu `wait` hết 30 giây. Ước `T-025` sau T-032 và T-033 khoảng 194 + 20 (T-032) + 10 = 225 giây, xấu nhất khoảng 260 giây: vẫn dưới 290, nên T-033 **giữ `timeout: 290`**, không nâng lên trần 300. Tổng `timeout:` của các tệp vượt 1600 (trần ADR-0032/L1 đã ghi trong quy tắc chung của đợt), thời gian thật khoảng 900 giây: câu hỏi 10. Không kiểm riêng báo lỗi hay danh sách: kết quả đổi khi T-055 xong, nên bước chỉ chờ một trong hai trạng thái ổn định (CLAUDE.md, bước 10). Không thêm tệp kịch bản mới.

Emulator của CI có mạng: `index.json` chưa có thì R2 trả 404 (`NOT_FOUND`), không bật popup mạng. Nếu CI lỗi mạng đúng lúc đó (`NETWORK`), `:core:assets` báo cho vỏ app và popup mạng chung có thể phủ bảng; `wait` khi đó hết 30 giây và bước đỏ vì môi trường, không vì code.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/SoundEffectLibrary.kt` | Interface `SoundEffectLibrary`, `BasicEffect`, `EffectSetResult`, `EffectSetFailure`, hằng `BASIC_EFFECTS_FOLDER`, `BASIC_EFFECTS_PACK` (`"basic"`), `MAX_EFFECT_BYTES` |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/BasicEffectsFormat.kt` | Đọc `index.json` theo luật mục 3.1 |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultSoundEffectLibrary.kt` | Tải chỉ mục và tệp qua `RemoteAssets`, giữ trong bộ nhớ, `bytesOf` (đọc không được thì bỏ bộ trong bộ nhớ) |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/SoundSource.kt` | `interface SoundSource : SoundEffectLibrary`, KDoc |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/AndroidSoundSource.kt` | Hàm dựng nhận `effects: DefaultSoundEffectLibrary`, `SoundEffectLibrary by effects` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.effects`, `EffectsPanel` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | `onEffectsClick` thay "Coming soon"; `onEffectsRetry`, `onEffectsBack`, `onEffectPicked`, `loadEffects`, `effectsJob`; `addSound` trả `Boolean`; `setSheet` xóa `effects` khi rời `SOUND`. Hàm dựng không đổi |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | `EditorSheetActions` thêm `onEffectsRetry`, `onEffectsBack`, `onEffectPicked` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundSheet.kt` | `SoundSheetBody` hiện `EffectsPanelBody` khi `effects != null`; `EffectsPanelBody`, `EffectsError`, `EffectRow`, `EffectsListMaxHeight` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | `EditorRoute` nối ba hành động mới và `BackHandler` của danh sách hiệu ứng; `EditorTestTags` thêm `EFFECTS_PANEL`, `EFFECTS_LIST`, `EFFECTS_LOADING`, `EFFECTS_ERROR`, `EFFECTS_RETRY`, `EFFECTS_BACK`, `effectRow(id)` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | `editor_effects_title` ("Basic effects"), `editor_effects_back` ("Back to sounds"), `editor_effects_error` ("Sound effects could not be loaded."), `editor_effects_retry` ("Try again"), `editor_effect_length` ("%1$.1f s", cùng cách viết số của `editor_sound_row_music` của T-032) |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Bản tiếng Việt cùng tên ("Hiệu ứng cơ bản", "Quay lại âm thanh", "Chưa tải được hiệu ứng âm thanh.", "Thử lại", "%1$.1f giây": in "0,6 giây" với dấu phẩy như dòng nhạc "4,0 giây") |
| Tạo | `feature/editor/src/test/resources/sounds/basic/v1/index.json` | Tệp mẫu của mục 3.1, nguyên văn |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/data/BasicEffectsFormatTest.kt` | Test luật chỉ mục |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultSoundEffectLibraryTest.kt` | Test kho với `FakeRemoteAssets` riêng của tệp (như `TestDoubles.kt` của `:core:lessons`) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `sampleBasicEffects()` (ba hiệu ứng đầu của tệp mẫu); `FakeSoundEffectLibrary` (`answer`, hàng `answers`, `loads`, `hold`/`release`, `holdBytes`/`releaseBytes` cho `bytesOf`, `bytes` theo mã: `boing` = `[7, 7]`, `pop` = `[8]`); `FakeSoundSource` nhận thêm `effects: FakeSoundEffectLibrary = FakeSoundEffectLibrary()` và `SoundEffectLibrary by effects` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorEffectsTest.kt` | Unit test ViewModel (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorEffectsSheetTest.kt` | Test giao diện Robolectric (`createAndroidComposeRule<ComponentActivity>()`), không chụp ảnh |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Bốn test `soundEffects_light`, `soundEffects_dark`, `soundEffectsError_light`, `soundEffects_small` và `tenEffects()`; tham số `effects: EffectsPanel? = null` đi qua `SoundScreen`, `OnionScreen`, `Screen` (mặc định null, ảnh có sẵn không đổi) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundTest.kt` | `effects_click_showsComingSoon` của T-032 viết lại (mục 3.5) |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundRouteTest.kt` | `effects_saysComingSoon` của T-032 viết lại (mục 3.5); thêm `effects_unavailable_showsErrorAndRetry_musicStillWorks`, `effectsPanel_systemBack_returnsToSounds_thenClosesSheet`; `source = FakeSoundSource(effects = effectLibrary)` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/AndroidSoundSourceTest.kt` | Tệp T-032 tạo. Chỉ phần dựng (ADR-0029, ADR-0033/L11): `AndroidSoundSource(context, logger, DefaultSoundEffectLibrary(FakeRemoteAssets(), logger))` cho tham số `effects` T-033 thêm; không đổi câu khẳng định |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-effects_light.png` | Danh sách 10 hiệu ứng |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-effects_dark.png` | Như trên, tối |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-effects-error_light.png` | Báo lỗi và "Try again" |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-effects_small.png` | Khung thấp, 10 hiệu ứng: ba dòng rưỡi, ba nút đáy trên màn |
| Sửa | `app/src/deviceScenarios/T-025-hinh-va-chu.txt` | Đoạn nối của mục 3.1, `criterion:`; giữ `timeout: 290` của T-032 |
| Sửa | `docs/ops/required-assets.txt` | Khối chú thích của mục 3.1 ở cuối tệp |

Không tệp nào khác phải đổi: ngoài các tệp trên, chỉ `EditorSoundSheetTest.kt` của T-032 dùng `onEffectsClick` hay `SOUND_EFFECTS` (`grep -rln "onEffectsClick\|SOUND_EFFECTS" feature/editor/src/test` trên nhánh thử), và chỉ đếm lời gọi callback trên màn không trạng thái, không khẳng định "Coming soon", nên giữ nguyên; `EditorViewModel` không đổi hàm dựng nên 19 tệp test dựng nó không đổi; `grep -rn "required-assets" scripts/ .github/` chỉ thấy `scripts/setup-check.sh` (đọc tệp, bỏ phần sau `#`; `start-run.yml`, `env-canary.yml` gọi script này).

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới; đi chung `feature_editor_enabled`.
- Quảng cáo: Không chạm. Bộ cơ bản miễn phí, không có thẻ mời (gói khóa là T-034).
- Sự kiện phân tích: Không chạm (spec mục 6 không có sự kiện cho hiệu ứng cơ bản).
- File R2: đặt hợp đồng `sounds/basic/v1/index.json` và `sounds/basic/v1/<mã>.<đuôi>` (điểm chặn 8, mục 3.1). Chỉ đọc qua `RemoteAssets`, không ghi hay xóa gì trên R2. Phiên không cần R2: mọi test dùng `RemoteAssets` giả và tệp mẫu. `required-assets.txt` chỉ thêm chú thích; dòng thật do T-055 bật.
- Dữ liệu trên máy: tệp của bộ do `RemoteAssets` giữ trong thư mục đệm của nó; hiệu ứng đã đặt được chép vào thư mục dự án (`sounds/<id>.<đuôi>`, định dạng v1 có sẵn), không khóa DataStore mới, không đổi lược đồ.
- **Quyền truy cập:** Không thêm. Tải qua `:core:assets` dùng `INTERNET` đã có của app.
- **Thư viện và SDK:** Không thêm. `:core:assets` đã có trên classpath của mọi feature qua plugin `template.android.feature`; `kotlinx-serialization-json` cũng vậy.

### 3.4. Phương án dự phòng

Không có. Mọi kỹ thuật đã có mẫu trong dự án (`RemoteAssets` của `:core:lessons`, `:feature:loading`; bảng của T-032), và đã chạy thử (mục 4.1).

### 3.5. Hành vi đã có bị đổi

`python3 scripts/existing-tests.py` cho plan này (chạy lại ngày 2026-12-21 từ worktree nhánh thử, đầu `a023943` trên nền T-032 `085eead`): 1381 test dùng tên hay tag của các file plan sửa; "Cần xem trước" 96, "Nên xem" 378. Gần như mọi test được liệt kê vì dùng `EditorTestTags`, `Loading`, `Ready`, `hold`, không vì hành vi plan đổi: plan không đổi bố cục của bảng "Sound" khi `effects == null`, không đổi hàm dựng `EditorViewModel`. Các test dưới đây kiểm đúng hành vi plan đổi hay chạm tới.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| "Effects" gửi `EditorEffect.ComingSoon`, bảng vẫn `SOUND` (T-032) | "Effects" tải bộ cơ bản trong bảng, không "Coming soon" | `EditorSoundTest.effects_click_showsComingSoon` | Viết lại tại chỗ thành `effects_click_opensBasicSet_notComingSoon`: sau `onEffectsClick()` và `advanceUntilIdle()`, `effects.none { it == EditorEffect.ComingSoon }`, `ready().effects == EffectsPanel.Ready(sampleBasicEffects())`, `ready().sheet == EditorSheet.SOUND` |
| Chạm "Effects" trên màn thật hiện "Coming soon" (T-032) | Chạm "Effects" hiện danh sách; chạm một dòng thêm hiệu ứng | `EditorSoundRouteTest.effects_saysComingSoon` | Viết lại tại chỗ thành `effects_showsBasicSet_tapAddsEffectAtOpenFrame`: chạm `SOUND_EFFECTS`, chờ tới khi có `effectRow("boing")`, không có chữ "Coming soon"; chạm dòng đó thì `repository.addedSounds.size == 1`, chữ "Sound effect · frame 1" hiện, không còn `EFFECTS_PANEL` |
| `addSound` riêng của ViewModel không trả gì | Trả `true` khi `SAVED`, `false` khi lỗi | Không có (hàm `private`; các test nhạc, giọng của `EditorSoundTest` kiểm qua `addedSounds`, effect lỗi) | Giữ: các test đó không đổi |
| Rời bảng `SOUND` dừng ghi và ẩn thẻ cài đặt | Thêm: xóa `effects`, hủy lần tải | `EditorSoundTest.closeSheetWhileRecording_savesVoice` và các test đóng bảng của T-032 | Giữ; thêm test mới ở mục 4 |
| `SoundSource` chỉ có `readMusic` | `SoundSource : SoundEffectLibrary`; `FakeSoundSource` ủy quyền cho `FakeSoundEffectLibrary` mặc định | Mọi test dựng `FakeSoundSource()` | Giữ: tham số mới có mặc định, `readMusic` không đổi |
| Bảng "Sound" có ba nút, các dòng âm thanh | Không đổi khi `effects == null` | `EditorSoundSheetTest.sheet_showsRowsInOrder_andThreeButtons`, `smallScreen_fourRows_buttonsReachable`, ảnh `EditorScreen_sound_*` | Giữ; ảnh chuẩn có sẵn không đổi (lần chạy thử: không ảnh `sound_*` nào đổi) |

## 4. Kiểm thử

Dữ liệu chung: `sampleProject` của `Fakes.kt` (48 khung, 12 fps), mở ở khung 12 (chỉ số 11) như thiết kế, trừ khi ghi khác; `FakeSoundEffectLibrary()` mặc định trả `Ready(sampleBasicEffects())` (Boing 620 ms, Pop 180 ms, Swoosh 540 ms); tệp mẫu `src/test/resources/sounds/basic/v1/index.json` của mục 3.1.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| Hợp đồng chỉ mục (mục 3.1) | Unit test | `BasicEffectsFormatTest.decode_sample_readsTenEffectsInOrder` (10 hiệu ứng theo thứ tự, đầu `BasicEffect("boing", "Boing", "m4a", 620)`, cuối `("footsteps", "Footsteps", "m4a", 2000)`); `decode_unknownFieldsAreIgnored` (thêm `"license": "CC0"` vẫn `Ok`); `decode_otherExtensions_areKept` (`mp3`, `ogg`, `wav`); `decode_limits_areInclusive` (tên 40 ký tự, 10 000 ms vẫn `Ok`) |
| Hợp đồng chỉ mục, luật hỏng | Unit test | `BasicEffectsFormatTest.decode_brokenRules_areInvalid_withReasonButNoContent`: 16 tệp sửa từ tệp mẫu (không phải JSON, `formatVersion` 2 và 0, thiếu `durationMillis`, `sounds` rỗng, 31 hiệu ứng, mã trùng, mã `Boing`, tên trống, tên 41 ký tự, `file` của mã khác, `../boing.m4a`, đuôi `toolong`, đuôi `M4A`, 0 ms, 10 001 ms) đều `Invalid`, lý do không chứa "Boing". Test này qua trên khung rỗng (khung trả `Invalid` mọi lúc); đối chứng là `decode_sample_*` và `decode_limits_*` cạnh nó |
| Tải bộ qua `RemoteAssets`, giữ trên máy | Unit test | `DefaultSoundEffectLibraryTest` với `FakeRemoteAssets` riêng của tệp (phục vụ tệp ghi trong `TemporaryFolder`): `basicSet_loadsIndexThenEveryFile_inOrder` (lời gọi đúng `index.json` rồi 10 tệp `sounds/basic/v1/<id>.m4a` theo thứ tự; log `info` "Basic effects ready: 10"); `basicSet_secondCall_usesSetInMemory` (lần hai không gọi thêm, vẫn 11 lời gọi) |
| KB-13 đặc biệt: chưa tải được | Unit test | `basicSet_indexUnavailable_mapsReason` (`NETWORK`, `NOT_FOUND`, `OTHER` thành `NETWORK`, `MISSING`, `OTHER`, chỉ một lời gọi); `basicSet_brokenIndex_isBroken_logsRuleNotContent` (log `warn` có "file is not <id>.<ext>", không có "Boing"); `basicSet_oneFileMissing_isUnavailable_noPartialList` (`ding.m4a` `NOT_FOUND` thì `MISSING`, dừng ở tệp đó, log có đường dẫn); `basicSet_fileTooLarge_isBroken_limitIsInclusive` (đúng 1 MiB qua, thêm 1 byte thì `BROKEN`) |
| Thử lại sau lỗi | Unit test | `basicSet_afterFailure_retriesAndSucceeds` (lần đầu `NETWORK`, lần sau `Ready`) |
| Hai yêu cầu chồng nhau | Unit test | `basicSet_twoCallsAtOnce_loadTheSetOnce`: hai `async { basicSet() }` khi `index.json` đang chờ; cả hai `Ready`, `index.json` và `boing.m4a` mỗi tệp chỉ được hỏi một lần |
| Đọc byte của hiệu ứng | Unit test | `bytesOf_readyEffect_returnsFileBytes`; `bytesOf_beforeReady_orFileGone_isNull` (qua trên khung rỗng; đối chứng là test trước) |
| Thử lại sau khi tệp đã mất trên máy | Unit test | `DefaultSoundEffectLibraryTest.bytesOf_fileGone_nextBasicSetLoadsAgain`: sau `Ready` (11 lời gọi), xóa `boing.m4a`, `bytesOf` trả `null`; ghi lại tệp (như `RemoteAssets` tải lại), `basicSet()` hỏi lại cả bộ (22 lời gọi), `Ready`, `bytesOf` trả đúng byte. Trên code trước khi sửa: đỏ, vẫn 11 lời gọi (trả bộ trong bộ nhớ) |
| KB-13: "Effects" mở bộ cơ bản | Unit test | `EditorEffectsTest.effectsClick_showsLoading_thenTheSet` (sau `hold` thì `effects == Loading`; sau `release` thì `Ready(sampleBasicEffects())`, `loads == 1`, không có `ComingSoon`, không thêm âm thanh); `EditorSoundTest.effects_click_opensBasicSet_notComingSoon` (mục 3.5) |
| KB-13: chọn hiệu ứng thì đặt tại khung hiện tại | Unit test | `EditorEffectsTest.effectPicked_addsEffectAtOpenFrame_backToSounds`: `onEffectPicked("boing")` thì `addedSounds` có đúng một clip `EFFECT`, "Boing", `m4a`, `startFrameId == sampleFrameId(12)`, 620 ms, `EffectSource("basic", "boing")`, byte `[7, 7]`; `project.sounds == [clip]`, `effects == null`, `soundBusy == false`, không có `SoundFailed`. `effectPicked_atAnotherFrame_startsThere` (sau `onFrameClick(29)` thì khung 30); `effectPicked_startFrameDeletedWhileReading_movesToPreviousFrame` (`holdBytes`, chạm ở khung 12, xóa khung 12, `releaseBytes`: clip bắt đầu ở khung 11; trên code trước khi sửa: đỏ, khung 12 không còn) |
| Lưu khung mới trước hiệu ứng | Unit test | `EditorEffectsTest.effectPicked_newFrameNotSavedYet_savesFramesFirst`: thêm khung 49 chưa lưu (chỉ `runCurrent`), chạm "Boing": thứ tự `["frames", "sound"]`, `startFrameId` là khung vừa thêm |
| Lỗi khi thêm | Unit test | `effectPicked_saveFails_saysSo_projectUnchanged_listStays` (`NO_SPACE`: đúng một effect `SoundFailed(NO_SPACE)`, `sounds` rỗng, danh sách vẫn mở); `effectPicked_bytesUnreadable_showsFailed_addsNothing` (`effects == Failed`); `effectPicked_bytesUnreadable_afterSheetClosed_staysClosed` (`FakeSoundEffectLibrary.holdBytes()`, chạm "Boing", `onSheetDismiss()`, `releaseBytes()`: `sheet == null`, `effects == null`, `soundBusy == false`; mở lại "Sound" thì `effects == null`. Trên code trước khi sửa: đỏ, `effects == Failed`) |
| Mọi đường tới lời thêm | Unit test | `effectPicked_unknownOrBeforeTheSet_doesNothing` (trước khi mở, lúc đang tải, mã không có: không thêm; qua trên khung rỗng, đối chứng là `effectPicked_addsEffectAtOpenFrame_*`); `effectPicked_twiceAtOnce_addsOnce` (hai lần chạm liền: chỉ "Boing"); `effectPicked_whileRecording_doesNothing` (đang ghi giọng: không thêm, `soundBusy == false`, danh sách vẫn mở; đối chứng: bỏ tạm điều kiện `recording != null` thì đỏ, đã thấy trên nhánh thử) |
| Rời màn giữa lúc thêm hiệu ứng | Unit test | `EditorEffectsTest.screenLeftWhileAddingEffect_stillAddsIt` (ViewModel trong `ViewModelStore` như `screenLeftWhileCopyingMusic_stillAddsIt` của T-032; `holdBytes`, chạm "Boing", `store.clear()`, `releaseBytes`: "Boing" vẫn được thêm. Trên `viewModelScope`: đỏ, không thêm gì) |
| KB-13 đặc biệt: báo lỗi, nhạc và ghi âm vẫn dùng được | Unit test | `EditorEffectsTest.effectsUnavailable_showsFailed_musicAndRecordStillWork` (`Failed`, log `warn` có "NETWORK"; `onMusicClick` gửi `PickMusic`; `onRecordClick(true, "Voice 1")` thì `recorder.starts == 1`) |
| KB-13 đặc biệt: nút thử lại | Unit test | `retry_afterFailure_loadsAgain_showsTheSet` (`loads == 2`, `Ready`); `effectsClick_again_whenFailed_retries_whenReady_doesNothing` |
| Mọi đường tới lời tải bộ | Unit test | "Effects" (`effectsClick_*`), "Try again" (`retry_*`), "Effects" khi `Failed` (`effectsClick_again_*`); đóng hay quay lại giữa lúc tải bỏ kết quả: `sheetClosedWhileLoading_resultDropped_reopensOnSounds`, `backWhileLoading_resultDropped` (hai test này và `back_returnsToSounds_sheetStaysOpen` qua trên khung rỗng; đối chứng là `effectsClick_showsLoading_thenTheSet`) |
| Không ghi dữ liệu vào log | Unit test | `effectAdded_logsWithoutTitle`: có `info` bắt đầu bằng "Sound: effect added", không dòng nào có "Boing" |
| Giao diện panel | Compose UI test | `EditorEffectsSheetTest.ready_showsTheSetInPlaceOfSounds_rowsWithNameAndLength` ("Basic effects"; "Boing" "0.6 s", "Pop" "0.2 s", "Swoosh" "0.5 s"; tên không bị cắt ba chấm; dòng theo thứ tự chỉ mục, mỗi dòng cao ít nhất 48 dp; không còn `soundRow(0)` và "Lofi beat.mp3"; còn "Music", "Record"); `ready_tapARow_picksThatEffect` (`["pop"]`); `loading_showsCircle_noRows` (`mainClock.autoAdvance = false`, `advanceTimeBy(500)`); `back_returnsToSounds_touchTargetIs48dp` (nút quay lại 48 × 48 dp: lần chạy thử thấy 40 dp khi không đặt cỡ); `ready_vietnamese_lengthUsesDecimalComma` (`vi-w411dp-h891dp-xxhdpi`: "0,6 giây", "0,2 giây", không có "0.6 giây"; trên chuỗi `%1$s` đỏ) |
| Back của hệ thống trên danh sách hiệu ứng | Compose UI test | `EditorSoundRouteTest.effectsPanel_systemBack_returnsToSounds_thenClosesSheet`: mở danh sách, `onBackPressedDispatcher.onBackPressed()` thì không còn `EFFECTS_PANEL`, còn `SOUND_MUSIC` (bảng vẫn mở); Back lần nữa thì bảng đóng. Trên code trước khi sửa: đỏ (Back đầu đóng cả bảng) |
| KB-13 đặc biệt trên màn | Compose UI test | `EditorEffectsSheetTest.failed_showsLineAndTryAgain_musicAndRecordStillWork` (chữ lỗi, "Try again" gọi `onEffectsRetry` một lần, cao ít nhất 48 dp; "Music", "Record" bật và gọi được); `failed_tryAgain_textColor` (vẽ `decorView` ra `Bitmap`: có điểm ảnh màu `primary` dưới chữ, điểm gần `onPrimary` nhất lệch tối đa 12) |
| Ba nút đáy luôn trên màn | Compose UI test | `EditorEffectsSheetTest.tenEffects_smallScreen_buttonsStayOnScreen_listScrolls` (khung `en-w360dp-h640dp-xxhdpi`, 10 hiệu ứng: đáy "Music", "Record", "Effects" trong màn; cuộn tới dòng 10 thì nó nằm trên các nút). Lần chạy thử trước khi giới hạn chiều cao: đỏ, đáy "Music" 2772 px trên màn 1920 px |
| Trên màn thật qua `EditorRoute` | Compose UI test | `EditorSoundRouteTest.effects_showsBasicSet_tapAddsEffectAtOpenFrame` (mục 3.5); `effects_unavailable_showsErrorAndRetry_musicStillWorks` (lần đầu `MISSING`: `EFFECTS_ERROR` và chữ lỗi hiện; "Music" gọi bộ chọn; "Try again" thì `effectRow("boing")` hiện, `loads == 2`) |
| Giao diện | Screenshot test | `EditorScreenScreenshotTest.soundEffects_light`, `soundEffects_dark` (`EditorScreen_sound-effects_light.png`, `_dark.png`, 10 hiệu ứng của tệp mẫu), `soundEffectsError_light` (`EditorScreen_sound-effects-error_light.png`). Mỗi `captureRoboImage` ghi thẳng `"src/test/screenshots/<Tên>.png"` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreenScreenshotTest.soundEffects_small` (`EditorScreen_sound-effects_small.png`): ba dòng rưỡi, ba nút đáy trọn trên màn |
| Đúng thiết kế (khi có `design/screens/`) | Không có ảnh thiết kế cho danh sách hiệu ứng (câu hỏi 1); ảnh mới để người xem. Ảnh thiết kế của ticket khác (T-018, T-022 đến T-032, T-034 đến T-041, T-060, T-062): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound-locked_dark`, `EditorScreen_sound-locked_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` | Không có ảnh cùng tên thiết kế, nên không chạy so sánh ảnh thiết kế cho ticket này |
| KB-13: "Effects" trên bản staging, trạng thái ổn định | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-025-hinh-va-chu.txt`) | Đoạn nối của mục 3.1: chạm "Effects", chờ danh sách hay dòng lỗi (tệp R2 chờ T-055), không có "Coming soon", "Music" và "Record" còn, ảnh `sound-effects`, quay lại bảng "Sound". Đã kiểm cú pháp bằng `python3 scripts/device-scenario.py check` |
| KB-13: bộ thật trên R2 staging, giữ trên máy | Kiểm tra thủ công (máy thật: khác, tệp thật chờ T-055 (người làm); trước đó R2 không có tệp) | Sau T-055: mở "Effects" trên bản staging thấy danh sách đúng chỉ mục; chạm một hiệu ứng ở khung n thì dòng "Sound effect · frame n" hiện; buộc dừng app (còn mạng; không tắt mạng, vì mất mạng thì popup chung chặn, ADR-0024), mở lại dự án và "Effects" lần hai: danh sách hiện ngay. Không kiểm "không tải lại" bằng log: `:core:assets` chỉ ghi log khi tải lỗi (`DownloadFailureLog`), tải được thì không ghi; việc giữ trên máy và không hỏi lại R2 đã có test của `:core:assets` (`DefaultRemoteAssetsTest`) và `DefaultSoundEffectLibraryTest.basicSet_secondCall_usesSetInMemory`; mở lại dự án và sao lưu `.frameloop` rồi khôi phục vẫn còn hiệu ứng |

**Bước đối chứng.** Các test qua trên khung rỗng được ghi ở từng dòng trên, mỗi test có test đối chứng cạnh nó trong cùng lớp: lần chạy đỏ của phiên phải thấy test đối chứng đỏ.

**Ngoại lệ viết test trước:** đoạn nối của tệp kịch bản emulator (chạy ở `device-session` cuối phiên, không thất bại trước được), khối chú thích của `docs/ops/required-assets.txt` (không phải code), chuỗi `values-vi`, phần nối `SoundSource : SoundEffectLibrary` và `AndroidSoundSource ... by effects` (không có test JVM cho `AndroidSoundSource`, như T-032; kiểm bằng việc app build và Hilt dựng được trong `check.sh`, cùng bước tay của máy thật).

### 4.1. Chạy thử

Không bắt buộc (E dưới 2), nhưng đã chạy thử đầy đủ theo L-024 để phiên chép code.

- **Đã chạy thử:** 2026-12-20, nhánh `trial/T-033-hieu-ung` (đã đẩy), làm trên gốc T-032 `44ba995`, rebase lên `b56809b`, `c212f97` rồi `085eead` (các vòng sửa của T-032). Mười bốn commit T-033 trên gốc `085eead`, theo thứ tự: test và khung rỗng (đỏ); chuyển phần dựng sang `SoundSource` (vẫn đỏ); code; ktlint; test của rà soát lần 1 (đỏ); sửa theo rà soát lần 1; bốn ảnh chuẩn ghi lại; test của rà soát lần 2 (đỏ); sửa theo rà soát lần 2; test của rà soát trước khi duyệt (đỏ); sửa theo rà soát đó; phần dựng của `AndroidSoundSourceTest` (T-032 thêm ở `085eead`); test rời màn giữa lúc thêm (đỏ); thêm hiệu ứng trên `workScope`. Đầu nhánh thử: `4e3fd92`.
- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests` các lớp của mục 4 (khung rỗng, hai lần); `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun` rồi `git checkout --` mọi ảnh ngoài mục 3.2; `scripts/check.sh`; `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-025-hinh-va-chu.txt`.
- **Kết quả:** khung rỗng (các lớp `BasicEffectsFormatTest`, `DefaultSoundEffectLibraryTest`, `EditorEffectsTest`, `EditorEffectsSheetTest`, `EditorSoundRouteTest`, `EditorSoundTest`): 72 test, 33 đỏ đúng lý do (giải mã trả `Invalid`, kho trả `Unavailable(OTHER)`, `effects` vẫn `null`, không có tag của panel, chờ quá 5 giây trên màn thật); các test qua trên khung rỗng đúng như mục 4 ghi. Sau khi có code: đỏ một test, `back_returnsToSounds_touchTargetIs48dp` (nút quay lại 120 × 120 px = 40 dp), sửa bằng `Modifier.size(48.dp)`. Ảnh `EditorScreen_sound-effects_*` cho thấy 10 dòng đẩy ba nút đáy ra khỏi màn; thêm test `tenEffects_smallScreen_buttonsStayOnScreen_listScrolls`, đỏ (đáy "Music" 2772 px trên màn 1920 px), rồi giới hạn danh sách 232 dp tự cuộn: qua. Cả module `:feature:editor` sau khi ghi ảnh: 946 test, 0 lỗi; lệnh ghi ảnh đổi thêm 11 ảnh ngoài plan (`frame-rate`, `hold-frame`, `layers`, `onion-settings`: nhiễu vẽ), đã trả về. `scripts/check.sh` lần 1: chỉ ktlint (thứ tự import, xuống dòng), sửa bằng `ktlintFormat`; lần 2 (785 giây, trên gốc `44ba995`): "Cổng chất lượng: QUA", 4389 test JVM, 0 lỗi (`:feature:editor` 947), 239 ảnh screenshot. Sau rà soát độc lập: ba test mới đỏ đúng lý do trên code trước khi sửa (`bytesOf_fileGone_nextBasicSetLoadsAgain`: 11 lời gọi thay vì 22; `effectPicked_whileRecording_doesNothing`: đỏ khi bỏ tạm điều kiện `recording != null` cho lần chạy đó, điều kiện vẫn giữ trong commit; `effectsPanel_systemBack_returnsToSounds_thenClosesSheet`: "the sheet stays", Back đóng cả bảng), rồi sửa. Rebase lên `b56809b`: một xung đột KDoc ở `AndroidSoundSource.kt` (T-032 thêm `MusicBytes`), gộp tay; `T-025-hinh-va-chu.txt` gộp tự động (bước `scroll` của T-032 đứng trước, đoạn T-033 sau `shot sound-empty`). `scripts/check.sh` lần 3 trên `19b3d3d`: chỉ đỏ bốn ảnh `EditorScreen_sound-effects_*` của plan này (ảnh `_compare` chỉ lệch chữ "Record" ở hàng nút đáy, do T-032 sửa nút đó sau rà soát), ghi lại bốn ảnh đó, trả mọi ảnh khác về. Lần 4 trên `f9fd94b` (760 giây): "Cổng chất lượng: QUA", 4408 test JVM, 0 lỗi (`:feature:editor` 966), 239 ảnh screenshot. Rà soát lần 2: test `effectPicked_bytesUnreadable_afterSheetClosed_staysClosed` đỏ trên code trước khi sửa (`effects == Failed` sau khi bảng đã đóng), qua sau khi chỉ đặt `Failed` khi danh sách còn mở. Rebase lên `c212f97` (T-032 sửa `AndroidSoundSource`, `AndroidVoiceRecorder`, `onStopRecording`): không xung đột. `scripts/check.sh` lần 5 trên `2ddf154` (gốc `c212f97`, 724 giây): "Cổng chất lượng: QUA", 4417 test JVM, 0 lỗi (`:feature:editor` 975), 239 ảnh screenshot; bốn ảnh của plan không phải ghi lại. Rà soát trước khi duyệt: `ready_vietnamese_lengthUsesDecimalComma` đỏ ("0,6 giây" không hiện, chuỗi `%1$s` in "0.6 giây") và `effectPicked_startFrameDeletedWhileReading_movesToPreviousFrame` đỏ (clip bắt đầu ở khung 12 đã xóa), rồi sửa; ảnh chuẩn không đổi (tiếng Anh vẫn "0.6 s"). Rebase lên `085eead` (T-032 thêm `editor_sound_no_microphone`): xung đột ở hai `strings.xml`, giữ cả hai chuỗi. `scripts/check.sh` lần 6 trên `a023943` (gốc `085eead`): không biên dịch được `AndroidSoundSourceTest.kt` mà T-032 thêm ở `085eead` (hàm dựng thiếu tham số `effects` của T-033); sửa phần dựng của test đó (ADR-0029), thêm vào mục 3.2. Lần 7 trên `2a4da8e` (730 giây): "Cổng chất lượng: QUA", 4428 test JVM, 0 lỗi (`:feature:editor` 985), 239 ảnh screenshot. Sau rà soát lại: `screenLeftWhileAddingEffect_stillAddsIt` đỏ (không thêm gì khi rời màn), rồi chuyển sang `workScope`. Lần 8 trên `4e3fd92` (738 giây): "Cổng chất lượng: QUA", 4429 test JVM, 0 lỗi (`:feature:editor` 986), 239 ảnh screenshot. Gốc T-032 vẫn `085eead`. `device-scenario.py check`: không lỗi. Ảnh chuẩn vẽ trên macOS: phiên không chép ảnh từ nhánh thử, tự ghi.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 8 (đặt cách đặt tên và đường dẫn tệp trên R2: `sounds/basic/v1/index.json`, `sounds/basic/v1/<mã>.<đuôi>`, định dạng chỉ mục). Mức Cao, cần duyệt chéo.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module feature (3 tệp `data/` mới, sửa `SoundSource`, `AndroidSoundSource`, ViewModel, trạng thái, bảng, màn hình, chuỗi), cộng một tệp kịch bản và `docs/ops/required-assets.txt`; đổi giao diện công khai `SoundSource`, `EditorUiState.Ready`, `EditorSheetActions`. Ticket ghi S nhưng phần thật cỡ M: 28 tệp trên nhánh thử so với gốc `085eead` (4 ảnh chuẩn và 1 tệp mẫu trong số đó), 1754 dòng thêm, 27 dòng bớt |
| B. Độ rõ của yêu cầu | 2 | Spec rõ tiêu chí, nhưng thiết kế không có danh sách hiệu ứng, trạng thái tải và báo lỗi (câu hỏi 1); định dạng chỉ mục là đề xuất của plan (câu hỏi 2) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM với tệp mẫu; tệp thật trên R2 chỉ kiểm được sau T-055, bằng bước tay trên bản staging |
| D. Ảnh hưởng chéo | 2 | Sửa các tệp chung của màn vẽ mà T-032 tạo hay sửa và T-034 sẽ sửa (`EditorSoundSheet.kt`, `EditorViewModel.kt`, `EditorSheets.kt`, `EditorScreen.kt`, `Fakes.kt`) |
| E. Độ mới của kỹ thuật | 1 | Biến thể nhỏ của mẫu `RemoteAssets` và chỉ mục của `:core:lessons` |
| **Tổng** | 8 (tham khảo) | **Mức: Cao** (chạm điểm chặn 8) |

Điểm chặn không chạm: 7 (không sửa `:core:*`, chỉ dùng `:core:assets`, `:core:project`), 9 (`sounds` và `EffectSource` đã có trong định dạng dự án v1, không khóa DataStore mới), 2, 3, 4 (không thư viện, quyền, sự kiện mới).

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `docs/ops/required-assets.txt` (đọc bởi `scripts/setup-check.sh`, `start-run.yml`, `env-canary.yml`; plan chỉ thêm dòng chú thích nên kết quả kiểm không đổi; `scripts/tests/run.sh` dùng danh sách riêng qua `SETUP_CHECK_ASSETS_LIST`, không đọc tệp thật). Thư mục đệm của `:core:assets` có thêm `sounds/basic/v1/` (chỉ dùng, không sửa module).
- Tệp và hàm chung với T-032 (plan `T-032-am-thanh-nhac-ghi-am.md`): T-033 sửa tiếp các tệp T-032 tạo: `data/SoundSource.kt`, `data/AndroidSoundSource.kt`, `EditorSoundSheet.kt`, `EditorSoundTest.kt`, `EditorSoundRouteTest.kt`; và các tệp T-032 sửa: `EditorViewModel.kt` (`onEffectsClick` thôi gửi `ComingSoon`; `addSound` riêng trả `Boolean`; `setSheet`), `EditorUiState.kt`, `EditorSheets.kt` (`EditorSheetActions`), `EditorScreen.kt` (`EditorRoute`, `EditorTestTags`), `Fakes.kt` (`FakeSoundSource`), `EditorScreenScreenshotTest.kt` (`SoundScreen`, `OnionScreen`, `Screen`), `strings.xml` hai thứ tiếng, `app/src/deviceScenarios/T-025-hinh-va-chu.txt`. Dùng lại không sửa: `EditorRepository.addSound(id, clip, bytes): SaveOutcome`, `EditorEffect.SoundFailed`, `SoundFailure`, `soundBusy`, `framesStale` và `requestSave`, `SoundPlacement.seconds`, chuỗi `editor_sound_row_effect`, biểu tượng `ic_editor_graphic_eq`. Không thêm tham số hàm dựng `EditorViewModel` (lời khuyên của T-032: 22 chỗ dựng trong 19 tệp test). T-033 không tạo tệp nào T-032 cũng tạo. T-032 đổi tên hay chữ ký của các hàm trên khi sửa sau rà soát thì phiên áp phần T-033 theo mục 3.1 (diff so với gốc), sửa chỗ gọi theo tên mới (ADR-0029).
- T-032 dừng hay bị bỏ khỏi danh sách: T-033 bỏ qua (phụ thuộc thật: nút "Effects", bảng "Sound", `addSound` đều của T-032). Phiên không tự làm phần của T-032 trong T-033.
- T-034 (gói hiệu ứng): dùng lại `SoundEffectLibrary` và `EffectsPanel`, thêm mục "Effect packs" vào `EditorSoundSheet.kt`; chạy sau T-033.
- T-055 (người): đưa tệp lên R2 staging đúng hợp đồng của mục 3.1 và bỏ chú thích ở `required-assets.txt`. Vì `RemoteAssets` giữ mãi mọi tệp đã tải (mục 3.1, giới hạn của `RemoteAssets`), một lần đưa sai làm hỏng bộ hiệu ứng trên mọi máy đã mở "Effects" tới khi có bản app đọc `v2/`. Luật cho T-055, đề xuất ghi vào ticket T-055:
  - Đưa mọi tệp âm thanh lên trước, `index.json` sau cùng: máy mở "Effects" giữa chừng chỉ thấy `index.json` chưa có (`MISSING`, thử lại được), không thấy chỉ mục trỏ tới tệp chưa có.
  - Không ghi đè tệp nào trong `sounds/basic/v1/` (ADR-0006); sai thì đưa cả bộ vào `v2/` và cần plan đổi hằng.
  - Kiểm `index.json` bằng đúng `BasicEffectsFormat` trước khi đưa lên: ví dụ T-055 commit bản chỉ mục vào repo (`docs/features/editor/` hay tài nguyên test) kèm một test giải mã nó ra `Ok` và kiểm mỗi tệp dưới 1 MiB.
- T-035 (phát thử): đọc `sounds` loại `EFFECT` như mọi clip, không cần gì riêng.
- Đề xuất thứ tự chạy: ngay sau T-032 trong cùng danh sách; không xếp plan khác sửa `EditorSoundSheet.kt` giữa hai task.

## 7. Điều kiện dừng riêng

- Cần sửa `:core:assets` (ví dụ thêm hàm xóa tệp đã giữ hay kiểm mã băm) hay `:core:project` thì dừng: điểm chặn 7 chưa duyệt.
- Cần thêm dòng chưa chú thích vào `docs/ops/required-assets.txt` thì dừng: tệp chưa có trên R2 thì mọi phiên sau bị chặn.
- Cần đổi hợp đồng R2 của mục 3.1 (tên thư mục, tên trường, luật tên tệp) thì dừng: đó là điểm chặn 8 đã duyệt theo đúng nội dung này.

## 8. Câu hỏi cho người duyệt

1. **Thiết kế không có danh sách hiệu ứng, trạng thái tải và báo lỗi.** Thiết kế `sound` chỉ có nút "Effects"; `sound-locked` có mục "Effect packs" nhưng là gói khóa (T-034).
   - Đề xuất của AI: "Effects" thay danh sách âm thanh của bảng bằng mục "Basic effects" (nút quay lại, tiêu đề `titleSmall` như "Effect packs"), dòng cùng kiểu dòng âm thanh; đang tải là vòng chờ; lỗi là một dòng chữ và nút "Try again". Ảnh chuẩn `sound-effects`, `sound-effects-error` để người xem; không dựng thêm trên Figma, trừ khi anh muốn. Back của hệ thống khi đang ở danh sách hiệu ứng về danh sách âm thanh (như nút quay lại), Back lần nữa mới đóng bảng.
2. **Hợp đồng tệp trên R2 (điểm chặn 8).** Spec chỉ chốt thư mục `sounds/basic/v1/`.
   - Đề xuất của AI: `index.json` như mục 3.1 (`formatVersion`, `sounds[]` với `id`, `title`, `file` = `<id>.<đuôi>`, `durationMillis`), mỗi tệp tối đa 1 MiB, tối đa 30 hiệu ứng; không có mã băm (tệp sai thì đưa bộ mới vào `v2/`). Hậu quả cần biết: `RemoteAssets` giữ mãi tệp đã tải và không có hàm xóa, nên `index.json` sai luật hay một tệp quá 1 MiB đã tải về thì bộ hiệu ứng hỏng mãi trên máy đó ("Try again" không bao giờ thành) tới khi có bản app mới đọc `v2/`; phòng bằng luật cho T-055 ở mục 6 (tệp âm thanh trước, chỉ mục sau cùng, không ghi đè, kiểm chỉ mục bằng `BasicEffectsFormat` trước khi đưa). Tên hiển thị lấy từ `title` của chỉ mục, tiếng Anh, không dịch (tên hiệu ứng như "Boing", "Pop" gần như không cần dịch); muốn dịch thì thêm trường `titles` theo ngôn ngữ ở `formatVersion` sau.
3. **Đổi bộ hiệu ứng có cần Remote Config không?**
   - Đề xuất của AI: không (spec không có khóa này). Thư mục `sounds/basic/v1` là hằng trong code; đổi bộ là việc hiếm, làm bằng plan mới. Bài học có khóa `lessons_content_version` vì nội dung bài đổi thường hơn. Hậu quả: bộ `v1` đưa lên sai thì không sửa được từ xa; mọi máy đã tải bản sai giữ lỗi tới khi người dùng cập nhật app có hằng `v2` (câu 2). Muốn sửa được từ xa thì cần sửa spec để thêm một khóa Remote Config như `lessons_content_version`, ngoài phạm vi plan này.
4. **`required-assets.txt` khi tệp chưa có.** Thêm dòng thật khi tệp chưa có trên R2 làm `setup-check.sh` đỏ và chặn mọi phiên.
   - Đề xuất của AI: T-033 chỉ thêm khối chú thích (mục 3.1); T-055 bỏ chú thích và thêm từng tệp sau khi đưa lên. Cách khác: T-055 xong trước phiên, T-033 thêm dòng thật (dev kiểm `scripts/setup-check.sh` trước phiên, như T-048).
5. **Tải cả bộ hay từng tệp.**
   - Đề xuất của AI: mở "Effects" thì tải chỉ mục và mọi tệp (dưới 2 MB), tất cả hoặc không; lỗi một tệp thì báo lỗi cả bộ và "Try again" (tệp đã tải không tải lại). Danh sách vì vậy không bao giờ có dòng chạm vào mà không thêm được. Không có nghe thử trước khi thêm (spec không có; phát thử là T-035).
6. **Kiểm hiệu ứng phát đúng khung (ticket, nếu T-035 xong trước).** T-035 chưa có plan.
   - Đề xuất của AI: không thuộc T-033; ghi vào plan T-035 một tiêu chí: hiệu ứng đặt ở khung n bắt đầu phát khi khung n hiện.
7. **Hiệu ứng có xóa được không.** Spec không có tiêu chí xóa âm thanh (câu hỏi 5 của plan T-032).
   - Đề xuất của AI: không làm ở T-033, cùng quyết định với nhạc và giọng.
8. **Bộ hiệu ứng đi qua `SoundSource` của T-032 thay vì một tham số mới của `EditorViewModel`.** Tham số mới buộc sửa 22 chỗ dựng ViewModel trong 19 tệp test (đã thử rồi bỏ trên nhánh thử).
   - Đề xuất của AI: `SoundSource : SoundEffectLibrary`, `AndroidSoundSource` ủy quyền cho `DefaultSoundEffectLibrary` (mục 3.1). T-034 (gói hiệu ứng) thêm hàm vào `SoundEffectLibrary` theo cùng đường.
9. **Danh sách hiệu ứng tự cuộn, cao tối đa ba dòng rưỡi (232 dp).** Không giới hạn thì 10 dòng đẩy "Music", "Record" ra khỏi màn (lần chạy thử), trái tinh thần "nhạc và ghi âm vẫn dùng được".
   - Đề xuất của AI: giữ giới hạn này; ảnh `sound-effects_small` để người xem.
10. **Ngân sách kịch bản emulator.** Tổng `timeout:` của các tệp kịch bản đã vượt `DEVICE_SCENARIOS_BUDGET` 1600 giây (T-032 nâng `T-025` lên 290), nhưng thời gian thật của cả lượt khoảng 855 giây ở RUN-20261220-01, ước khoảng 900 giây sau T-032 và T-033. T-033 không nâng `timeout:` (mục 3.1, Thời gian và `timeout:`).
   - Đề xuất của AI: giữ ngân sách 1600 như anh Nhật đã chọn ở đợt trước; xem lại khi thời gian thật của cả lượt vượt khoảng 1200 giây.

Rà soát độc lập (plan `5a5d0d4`, code `44ba995..b1b9ebc`): 0 chặn, 5 nên sửa, vài ghi chú; đã sửa theo rà soát:
1. `RemoteAssets` giữ mãi tệp đã tải, không có hàm xóa: ghi hậu quả vào câu 2, 3 và giới hạn ở mục 3.1; thêm luật cho T-055 ở mục 6 (tệp âm thanh trước, `index.json` sau cùng, không ghi đè, kiểm chỉ mục bằng `BasicEffectsFormat`). Không xóa được bản trên máy vì `RemoteAssets` chỉ có `load` (không sửa `:core:assets`).
2. Kịch bản: giữ `timeout: 290` (không chạm trần 300), ghi số thật của RUN-20261220-01 và ước thời gian; bỏ `wait id=editor_sheet` sau nút quay lại; ghi popup mạng khi CI lỗi mạng; câu hỏi 10 về ngân sách; bỏ câu "lệch nhỏ L1".
3. `bytesOf` không đọc được thì bỏ bộ trong bộ nhớ, "Try again" tải lại; test `bytesOf_fileGone_nextBasicSetLoadsAgain`.
4. Test `effectPicked_whileRecording_doesNothing`.
5. Câu về lý do lỗi của `BasicEffectsFormat` sửa thành "luật, trường và mã hiệu ứng đã qua luật mã".
Rà soát lần 2 (plan `215290d`, nhánh thử `f9fd94b`): mọi điểm cũ đã giải quyết, 0 chặn, 1 nên sửa, 3 ghi chú; đã sửa: `onEffectPicked` chỉ đặt `effects = Failed` khi bảng còn là `SOUND` và danh sách còn mở (test `effectPicked_bytesUnreadable_afterSheetClosed_staysClosed`); thêm tên test Back vào hàng `EditorSoundRouteTest.kt` của mục 3.2; rebase lên gốc T-032 mới `c212f97`.

Rà soát trước khi duyệt RUN-20261221-01 (2 nên sửa, 2 ghi chú); đã sửa: `editor_effect_length` thành `%1$.1f s` / `%1$.1f giây` như dòng nhạc của T-032 (test `ready_vietnamese_lengthUsesDecimalComma`, đỏ trước); bước tay "giữ trên máy" viết lại thành buộc dừng app khi còn mạng và kiểm log `VGL.` không có lần tải mới (không tắt mạng, ADR-0024); cập nhật số `existing-tests.py` ở mục 3.5; `onEffectPicked` dời khung đã xóa bằng `SoundPlacement.reattachFrame` như T-032 (test `effectPicked_startFrameDeletedWhileReading_movesToPreviousFrame`, đỏ trước).

Rà soát lại phần sửa trước khi duyệt (0 chặn, 2 nên sửa); đã sửa: bước tay "giữ trên máy" bỏ phần kiểm log (`:core:assets` chỉ ghi log khi tải lỗi, nên bước đó luôn qua), chỉ giữ "danh sách hiện ngay", việc không tải lại đã có test; `onEffectPicked` chạy trên `workScope` như nhạc và giọng của T-032 (test `screenLeftWhileAddingEffect_stillAddsIt`, đỏ trước).

Ghi chú đã làm ở lần 1: hằng `BASIC_EFFECTS_PACK` ở mục 3.2; dòng "lưu khung trước thất bại vẫn thêm âm thanh"; Back của hệ thống về danh sách âm thanh (`BackHandler`, test `effectsPanel_systemBack_returnsToSounds_thenClosesSheet`, câu 1).

## 9. Quyết định duyệt

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261221-01 ngày 2026-12-22, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261221-01: ticket T-066, plan T-032, T-033 và danh sách RUN-20261221-01, bắt đầu phiên khi merge; đồng ý mọi đề xuất ở mục 8 của các plan; đổi ticket T-032 sang cỡ L, ticket T-033 sang cỡ M; đóng PR #127. Tôi vừa duyệt vừa duyệt chéo T-032 và T-033 vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất, gồm hợp đồng R2 cố định `sounds/basic/v1/`, không qua Remote Config, chấp nhận hệ quả tệp đưa lên sai (câu 2 và 3), và giữ ngân sách kịch bản 1600 giây (câu 10). Ticket đổi sang cỡ M.

## 10. Nhật ký thực hiện

### RUN-20261221-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #131, commit merge `3542e81`, 2026-12-22 04:32 UTC).
- **Nhánh, PR:** `claude/T-033-hieu-ung-am-thanh`, PR #131. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:**
  - Phiên con làm bước 3 tới 5 trong worktree riêng: test và khung rỗng `a8d2ef5`; code, đoạn kịch bản, khối chú thích và bốn ảnh chuẩn `523d6ef`.
  - Áp phần thêm của nhánh thử (`git diff 085eead`) lên bản T-032 đã merge. Hai xung đột gộp tay: `EditorViewModel.kt`, `AndroidSoundSource.kt` (KDoc). Phần T-032 sửa sau rà soát còn đủ.
  - Phiên chính sửa theo rà soát: test `59f297a`, code `5f48334`.
  - Bốn ảnh chuẩn `EditorScreen_sound-effects*` tự ghi trên Linux; không ảnh có sẵn nào đổi.
  - `device-scenario.py check` trên `T-025-hinh-va-chu.txt` qua; giữ `timeout: 290`.
- **Test viết trước:** 49 test mới và 2 test viết lại. Test JVM mọi module trên khung rỗng: 41 đỏ đúng lý do, 10 qua ngay.
  - Qua ngay: 6 test plan đã nêu, có đối chứng đỏ; 4 screenshot test chưa có ảnh chuẩn.
  - 1 test viết chặt thêm trước khi commit test: `effectPicked_bytesUnreadable_afterSheetClosed_staysClosed`.
- **Rà soát độc lập:** vòng 1: 0 chặn, 2 nên sửa, 4 ghi chú. Rà soát lại phần sửa: 0 chặn, 0 nên sửa, 3 ghi chú.
  - Đã sửa (ADR-0032/L9):
    1. Nhạc hay giọng thêm khi danh sách hiệu ứng hoặc dòng lỗi đang mở thì bị che: thêm xong thì bảng về danh sách âm thanh. Plan không nói tới tình huống này. Test `musicAdded_whileEffectsShow_backToSounds`, `voiceAdded_whileEffectsShow_backToSounds`, đỏ trên code cũ.
    2. Không test nào giữ điều kiện `soundBusy` của `onEffectPicked`: thêm `effectPicked_secondTapWhileReading_addsOnce`. Đột biến bỏ `current.soundBusy` thì test đỏ; `effectPicked_twiceAtOnce_addsOnce` của plan vẫn qua với đột biến đó.
  - Ghi chú chưa sửa: xem báo cáo phiên, mục Cần người kiểm tra.
- **Kết quả CI:**
  - `scripts/check.sh` trên `5f48334`: "Test JVM: 4436 test, 0 lỗi. Ảnh screenshot: 239", "Cổng chất lượng: QUA".
  - `pr-check` 50970245896 xanh, một vòng.
  - `main-guard`: 50972954358 xanh (guard, ui-test).
- **Lệch so với plan:**
  - Không có phần ngoài mục 3.2 (28 tệp).
  - Test cũ viết lại theo ADR-0031, đúng câu ở mục 3.5: `effects_click_showsComingSoon` thành `effects_click_opensBasicSet_notComingSoon`; `effects_saysComingSoon` thành `effects_showsBasicSet_tapAddsEffectAtOpenFrame`.
  - Tệp test đổi sau commit test: chỉ `59f297a`, thêm 3 test và tách `source` thành trường của `EditorEffectsTest`. Không đổi câu khẳng định nào.
- **Việc còn lại:** đưa tệp thật lên R2 staging theo luật ở mục 6 (T-055, người làm). Tới lúc đó "Effects" hiện dòng lỗi và "Try again".
- **Cần người xem:** bốn ảnh chuẩn mới; bước máy thật với bộ thật, sau T-055.
