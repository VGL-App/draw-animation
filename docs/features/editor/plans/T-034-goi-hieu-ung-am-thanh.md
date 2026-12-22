---
ticket: T-034
title: Gói hiệu ứng âm thanh mở bằng quảng cáo có thưởng
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 16.4M        # trung vị cỡ M của scripts/token-usage.py estimate (29 task); ticket ghi S nhưng phạm vi thật cỡ M (mục 5, A)
blocking_points: [ads, analytics, r2]   # điểm chặn 1, 4, 8
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-034: GÓI HIỆU ỨNG ÂM THANH MỞ BẰNG QUẢNG CÁO CÓ THƯỞNG

## 1. Tóm tắt

Bảng "Sound" có thêm mục "Effect packs" với hai gói "Cartoon" và "Ambience". Gói khóa thì chạm vào hiện thẻ mời, nút "Watch ad" gọi hành động có thưởng `editor_rw_sounds` của `:core:ads`, theo đúng mẫu gói cọ của T-023. Một lượt xem mở mọi gói trong 24 giờ. Danh sách hiệu ứng của gói dùng lại panel và kho của T-033. Điểm khác T-023: app chỉ hiện "Watch ad" khi đã có chỉ mục của cả hai gói (trên máy, hay vừa tải từ R2), để giảm khả năng xem quảng cáo rồi không có gì. Rủi ro còn lại ở câu hỏi 2. Kiểm bằng unit test với đồng hồ giả, test Robolectric của bảng và màn, test kho với `RemoteAssets` giả, bốn ảnh chuẩn mới.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-14, tiêu chí 1 | Khi mở bảng "Sound" mà gói chưa mở thì mục "Effect packs" hiện các gói có dấu khóa ("Cartoon", "24 sounds · boing, pop, swoosh"; "Ambience", "16 sounds · rain, city, forest") | Mục nằm ngay dưới danh sách âm thanh của dự án, luôn hiện khi bảng đang ở danh sách âm thanh. Dấu khóa chỉ hiện khi gói chưa mở **và** lần chạm sẽ hỏi quảng cáo (`rememberRewardedAdRequired(EDITOR_RW_SOUNDS) == true`, R-08). Khóa Remote Config tắt thì không có dấu, chạm là mở thẳng gói (MC-05). Số "24", "16" là chữ của thiết kế, không đếm từ tệp |
| KB-14, tiêu chí 2 | Khi chạm một gói có khóa thì trong bảng hiện thẻ mời "All effect packs", "Watch one ad to use every effect pack for 24 hours. Your music and voice stay free.", nút "Watch ad"; không có màn toàn màn hình nào tự mở | Chạm gói khóa: app lấy chỉ mục của mọi gói qua `RemoteAssets`: đã giữ trên máy thì dùng ngay, chưa có mới tải từ R2 (dấu khóa thành vòng chờ nhỏ trong lúc đó). Có đủ thì hiện thẻ. Không có thì hiện "Effect packs could not be loaded." và "Try again", không có "Watch ad" (câu hỏi 2). Không gọi gì của quảng cáo cho tới khi bấm "Watch ad" |
| KB-14, tiêu chí 3 | Khi xem hết quảng cáo thì mọi gói hiệu ứng mở trong 24 giờ | `onSoundPacksGranted(adWatched)` ghi mốc `nowMillis()` một lần cho cả hai gói, rồi mở danh sách của gói vừa chạm. Sự kiện `sound_pack_unlock_rewarded` chỉ ghi khi `adWatched`, như T-023 |
| KB-14, tiêu chí 4 | Khi đóng quảng cáo trước khi được thưởng thì các gói vẫn khóa | `:core:ads` không gọi `onGranted` (R-04). Không có đường nào khác ghi mốc |
| KB-14, tiêu chí 5 | Khi hết 24 giờ thì các hiệu ứng từ gói đã đặt vào dự án vẫn phát và có trong file xuất; chỉ không đặt thêm được hiệu ứng mới từ gói (câu hỏi 7) | Hiệu ứng đã đặt là tệp chép trong thư mục dự án (T-033), không phụ thuộc gói. Hết hạn khi danh sách của gói đang mở: chạm một hiệu ứng thì về danh sách âm thanh và mời, không thêm gì. Phát và xuất chưa có (T-035, T-041): phần kiểm được ở đây là `project.sounds` và tệp không đổi |
| KB-14, tiêu chí 6 | Khi gói hiệu ứng chưa mở hay đã hết hạn thì nhập nhạc, ghi âm và bộ hiệu ứng cơ bản vẫn dùng được, không có dấu khóa | "Music", "Record", "Effects" không đi qua cổng của gói. Gói đang tải không giữ khóa của bộ cơ bản trong kho |
| Spec mục 7 | Gói tải khi người dùng dùng gói đã mở; lỗi thì báo và có nút thử lại; quyền mở 24 giờ vẫn giữ | Trước quảng cáo chỉ tải chỉ mục (vài KB). Tệp âm thanh tải sau khi gói mở. Lỗi thì panel hiện "Try again" như T-033, gói vẫn mở |

Thiết kế tham chiếu: `features/editor/design/README.md`; ảnh `EditorScreen_sound-locked_light`, `EditorScreen_sound-locked_dark` trong `design/screens/`. Số liệu lấy từ `design/context/EditorScreen_sound-locked_light.md`: tiêu đề mục `titleSmall`; dòng gói 363 × 58 dp, nền `surfaceContainer`, bo 14, lề 10/12/10/12, cách 12; biểu tượng `library_music` 24 dp và `lock` 20 dp màu `onSurfaceVariant`; các dòng cách nhau 8; thẻ `RewardedInvite` 363 × 106 dp, cùng kiểu thẻ của T-023. Thiết kế không có trạng thái hỏi R2, trạng thái lỗi và danh sách của gói (câu hỏi 2, 3).

ADR liên quan: ADR-0045 (MC-05, R-01 tới R-08, F-08), ADR-0015 và ADR-0006 (tệp tĩnh chỉ qua `RemoteAssets`, đường dẫn có phiên bản), ADR-0012 (sự kiện), ADR-0046 (khóa `is_show_editor_rw_sounds` đã có), ADR-0019 (log), ADR-0020 (ảnh thiết kế), ADR-0024 (mất mạng do vỏ app báo), ADR-0029, ADR-0031 (mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

**Cách lấy code từ nhánh thử.** Plan đã chạy thử trên nhánh `trial/T-034-goi-hieu-ung`, tách từ nhánh chính ở `a28a7e8` (mục 4.1). Nhánh này đang ở máy của phiên soạn plan, chưa đẩy: đẩy lên thì phiên chạy lấy code bằng `git show FETCH_HEAD:<tệp>` như plan T-033. Không có nhánh thì làm theo mục này (câu hỏi 7).

**Hợp đồng tệp trên R2 (điểm chặn 8).** Dùng nguyên định dạng của plan T-033, mục 3.1 (`BasicEffectsFormat`, không sửa), thêm hai thư mục:

```text
sounds/cartoon/v1/index.json         chỉ mục của gói "Cartoon"
sounds/cartoon/v1/<mã>.<đuôi>        mỗi hiệu ứng một tệp
sounds/ambience/v1/index.json        chỉ mục của gói "Ambience"
sounds/ambience/v1/<mã>.<đuôi>
```

- Luật như bộ cơ bản: `formatVersion` 1, 1 tới 30 hiệu ứng, mỗi tệp tối đa 1 MiB, `durationMillis` tối đa 10 000. Âm nền dài hơn 10 giây thì cắt ngắn (câu hỏi 4).
- Mỗi gói dưới 5 MB (spec mục 7). App không cộng dung lượng; người đưa tệp kiểm (T-055, mục 6).
- Mã được trùng giữa các bộ ("boing" có ở cả bộ cơ bản và "Cartoon"): mỗi hiệu ứng mang `packId`, nên không lấy nhầm tệp.
- Không ghi đè tệp đã đưa lên. Sai thì đưa cả gói vào `v2/` và một plan mới đổi hằng.
- `docs/ops/required-assets.txt` chỉ thêm khối chú thích cho hai chỉ mục, như T-033: dòng thật khi tệp chưa có thì `setup-check.sh` đỏ và chặn mọi phiên.

**Khi tệp chưa có trên R2 (trước T-055).** Người dùng thấy hai gói có khóa. Chạm vào thì thấy "Effect packs could not be loaded." và "Try again". Không có đường nào tới quảng cáo. App đòi chỉ mục của **cả hai** gói, vì thẻ hứa "every effect pack". Chỉ mục được đưa lên sau cùng (luật cho T-055, mục 6), nên có chỉ mục nghĩa là lúc đó tệp âm thanh đã có trên R2.

Đây không phải lần kiểm mới mỗi khi mời. `RemoteAssets` trả ngay tệp đã giữ trên máy (`DefaultRemoteAssets.load`), nên từ lần thứ hai app không hỏi R2 nữa. Còn hai trường hợp xem xong mà chưa dùng được gói: mất mạng ngay sau quảng cáo, hay tệp âm thanh trên R2 lỗi hoặc quá 1 MiB. Khi đó panel hiện "Try again", gói vẫn mở đủ 24 giờ (câu hỏi 2).

**Kho hiệu ứng** (`data/SoundEffectLibrary.kt`, `data/DefaultSoundEffectLibrary.kt`):

- `enum class EffectPack(val id: String, val folder: String)`: `CARTOON("cartoon", "sounds/cartoon/v1")`, `AMBIENCE("ambience", "sounds/ambience/v1")`.
- `BasicEffect` thêm `packId: String = BASIC_EFFECTS_PACK` ở cuối. Mặc định giữ mọi chỗ dựng có sẵn.
- `SoundEffectLibrary` thêm `suspend fun packSet(pack: EffectPack): EffectSetResult` và `suspend fun packsFailure(): EffectSetFailure?`. Hàm sau chỉ tải và đọc chỉ mục của mọi gói, trả `null` khi đủ, trả lý do của gói lỗi đầu tiên khi thiếu.
- `DefaultSoundEffectLibrary` tách phần tải thành một lớp riêng `EffectSet` cho mỗi bộ, mỗi bộ một `Mutex`: gói 5 MB đang tải không chặn bộ cơ bản miễn phí. `basicSet()`, `bytesOf()` giữ hành vi và chữ log cũ.
- `SoundSource` không đổi: nó đã kế thừa `SoundEffectLibrary` (T-033).

**Kho mốc mở** (`EditorRepository`, `DefaultEditorRepository`): `soundPacksUnlockedAt: Flow<Long?>`, `setSoundPacksUnlockedAt(epochMillis)`, khóa `editor_sound_packs_unlocked_at` trong DataStore dùng chung, cùng cách của `editor_brush_pack_unlocked_at` (T-023). Phần đọc có thử lại tách thành một hàm riêng cho cả hai khóa. Khóa mới, không chuyển dữ liệu cũ, nên không chạm điểm chặn 9 (câu hỏi 6 về câu "DataStore riêng" của ticket).

**ViewModel** (`EditorViewModel.kt`, hàm dựng không đổi):

- Vòng hẹn giờ của `proOpen` tách thành `openFor24Hours(keptAt, inSession)`, dùng cho cọ và cho gói. `proBrushesOpen`, `proMark`, `PRO_UNLOCK_MILLIS` dùng lại. `uiState` gộp ba luồng bằng `Triple`, điền `Ready.packsUnlocked`.
- `EditorUiState.Ready` thêm `openPack: EffectPack?` (bộ mà `effects` đang hiện, `null` là bộ cơ bản), `packsUnlocked: Boolean`, `packOffer: PackOffer?`. `PackOffer(pack, step)` với `step` là `CHECKING`, `INVITE` hay `UNAVAILABLE`.
- `onLockedPackClick(pack)`: chỉ khi bảng là `SOUND`, không đang ghi âm, không `soundBusy`. Đóng danh sách đang mở, đặt `CHECKING`, gọi `packsFailure()`, rồi `INVITE` hay `UNAVAILABLE`. Lần chạm sau hủy lần hỏi trước. Kết quả chỉ được đặt khi `packOffer` vẫn là lần hỏi đó. "Try again" của lỗi cũng gọi hàm này.
- `onPackClick(pack)`: gói đang mở hay cổng tắt. Tải bằng `loadEffects(pack)`.
- `onSoundPacksGranted(adWatched)`: như `onProBrushesGranted`. Gói đang mở thì không ghi mốc, không ghi sự kiện. Không thì đặt mốc trong phiên, ghi sự kiện nếu `adWatched`, ghi DataStore, lỗi `IOException` thì `SettingNotSaved` và gói vẫn mở tới khi rời màn. Còn `packOffer` và bảng vẫn mở thì tải ngay gói vừa chạm.
- **Ghi mốc chạy trên `workScope`, không trên `viewModelScope`** (khác T-023 và khác code thử). Người dùng có thể bấm "Watch ad", đóng hộp thoại và rời màn vẽ trong lúc chờ quảng cáo. Quảng cáo vẫn hiện và thưởng vẫn gọi vào ViewModel đã hủy (`RewardedActionTest.compositionDisposedBeforeReward_actionStillRuns` của `:core:ads`). Trên `viewModelScope` lệnh ghi không chạy: người dùng xem hết mà không nhận gì, sự kiện vẫn được ghi. `workScope` không bị hủy khi rời màn, như lúc chép âm thanh (T-032, T-033).
- Giờ hệ thống bị chỉnh: theo câu hỏi 2 của plan T-023. Lùi về trước mốc thì gói coi như hết hạn, tiến quá 24 giờ thì hết hạn sớm.
- `onEffectsClick()` khi đang hiện danh sách của một gói thì chuyển sang bộ cơ bản. `onEffectsRetry()` tải lại đúng bộ đang hiện. `onEffectPicked` ghi `EffectSource(effect.packId, effect.id)`.
- `setSheet` rời `SOUND` thì xóa `packOffer`, `openPack` và hủy lần hỏi. Thưởng tới sau khi bảng đã đóng vẫn mở gói, không tự mở bảng.
- `packOffer` không lưu vào `SavedStateHandle`: hệ thống dừng app thì người dùng chạm lại gói. Dựng lại activity thì ViewModel còn, thẻ còn.

**Cổng.** Trong `EditorSoundSheet.kt` có một hàm `packGate(pack, state, actions, unlock)`. Nó trả `null` khi gói mở hay cổng tắt, trả `onLockedPackClick(pack)` khi cần quảng cáo, trả hàm rỗng khi chưa biết cổng (R-08, không cho miễn phí vì đoán). Mọi đường vào nội dung của gói qua hàm này: (a) chạm dòng gói, (b) chạm một hiệu ứng trong danh sách của gói, (c) "Try again" của danh sách đó. Nhờ vậy hết 24 giờ giữa lúc danh sách đang mở thì lần chạm sau dẫn tới lời mời. Cổng nằm ở giao diện, vì ViewModel không biết trạng thái quảng cáo: ticket sau không gọi thẳng `onPackClick` hay `onEffectPicked` mà bỏ qua `packGate`.

**Quảng cáo.** Tạo `EditorSoundPacks.kt`: `SoundPackUnlock(adRequired, start)` và `rememberSoundPackUnlock(unlocked, onGranted)`, theo `EditorProBrushes.kt`, vị trí `AdPlacement.EDITOR_RW_SOUNDS`, dùng lại `ProBrushDialogGate`. `EditorRoute` và `EditorScreen` thêm tham số `soundPackUnlock` với mặc định là bản thật; gọi một lần ở mức màn, để thưởng tới sau khi bảng đóng vẫn tới ViewModel. `:core:ads` giữ phần chờ và ra nền giữa lúc chờ (F-08): không có thưởng thì không gì đổi.

- Người dùng thấy "Watch ad" hai lần: ở thẻ mời, rồi ở hộp thoại của `:core:ads`, như gói cọ (T-023). Quảng cáo chỉ chạy sau lần thứ hai.
- `allow_after_2`: sau hai lần thử liên tiếp không có quảng cáo thì gói mở 24 giờ, `adWatched` là `false`, không ghi sự kiện.
- Đóng hộp thoại trong lúc chờ rồi bấm "Record": quảng cáo hiện lên đưa màn vẽ ra nền, bản ghi dừng ở đó và được giữ (`onBackground`, T-032). Chấp nhận, vì chỉ xảy ra trong vài giây chờ.

**Giao diện.** `EffectPacks` ngay dưới danh sách âm thanh, trên dòng ghi âm và ba nút đáy, đúng thứ tự thiết kế. Thẻ mời dùng chung một composable `RewardedInvite` tách từ `ProBrushInvite`. Dòng lỗi dùng chung `LoadError` tách từ `EffectsError`. Thẻ và dòng lỗi ẩn khi gói mở, khi cổng tắt, và khi đang ghi âm (quảng cáo che màn sẽ dừng bản ghi). Khi chúng hiện, bảng tự cuộn tới (`BringIntoViewRequester`), vì ở khung thấp chúng nằm dưới mép màn. Panel của gói mang tên gói thay cho "Basic effects".

**Chuỗi** (`values`, `values-vi`): `editor_packs_title`, `editor_pack_cartoon`, `editor_pack_cartoon_about`, `editor_pack_ambience`, `editor_pack_ambience_about`, `editor_pack_locked`, `editor_packs_invite_title`, `editor_packs_invite_body`, `editor_packs_error`. Bản Việt: "Gói hiệu ứng", "Hoạt hình", "Không gian", "Mọi gói hiệu ứng", "Xem một quảng cáo để dùng mọi gói hiệu ứng trong 24 giờ. Nhạc và giọng ghi âm của bạn vẫn miễn phí.".

**Kịch bản emulator.** Tệp mới `app/src/deviceScenarios/T-034-goi-hieu-ung.txt`, `timeout: 180`. Không nối vào `T-025-hinh-va-chu.txt`: tệp đó đã dùng 246 trong 290 giây. Staging bật mọi vị trí quảng cáo (`StagingRemoteValuesModule`), nên gói có khóa trên máy ảo. Các bước sau phần vào dự án mới (chép từ `T-025`):

```text
tap id=editor_more
wait id=editor_more_menu 10
scroll id=editor_more_menu 1
wait id=editor_sound 10
tap id=editor_sound
wait id=editor_sheet 10
wait str=editor_packs_title 10
count idp=editor_pack_row_ 2
expect_no id=editor_packs_invite
expect id=editor_sound_music
expect id=editor_sound_effects
shot packs-locked
tap idp=editor_pack_row_ index=1
wait id=editor_packs_error | id=editor_packs_invite 30
expect_no text="Coming soon"
shot packs-tapped
back
wait id=editor_canvas 10
expect_no id=editor_sheet
```

Ngân sách: lượt gần nhất (RUN-20261221-01) chạy 8 tệp trong 919 giây. Tệp mới ước khoảng 100 giây cộng phần đặt lại máy, nên cả lượt khoảng 1050 tới 1100 giây, dưới `DEVICE_SCENARIOS_BUDGET` 1600. Tổng `timeout:` thành 1900 giây, vẫn vượt 1600 như trước (câu hỏi 5). Tệp chạy cuối theo thứ tự tên: hết giờ thì chính tệp này bị bỏ qua.

Mẫu làm theo: `EditorProBrushes.kt` và `onProBrushesGranted` (T-023), `EffectsPanelBody` và `DefaultSoundEffectLibrary` (T-033).

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundPacks.kt` | `SoundPackUnlock`, `rememberSoundPackUnlock` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/SoundEffectLibrary.kt` | `EffectPack`, `BasicEffect.packId`, `packSet`, `packsFailure` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultSoundEffectLibrary.kt` | Mỗi bộ một `EffectSet` có `Mutex` riêng; hai hàm mới |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `soundPacksUnlockedAt`, `setSoundPacksUnlockedAt` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Khóa `editor_sound_packs_unlocked_at`; hàm đọc mốc dùng chung |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.openPack`, `packsUnlocked`, `packOffer`; `PackOffer` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Mục 3.1, ViewModel; hằng `EVENT_SOUND_PACK_UNLOCK_REWARDED` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Ba hành động mới của `EditorSheetActions`; `packUnlock` của `EditorSheetHost`; `RewardedInvite` tách từ `ProBrushInvite` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundSheet.kt` | `EffectPacks`, `PackRow`, `packGate`, `LoadError`, `comesIntoSight`; tên gói ở panel |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Tham số `soundPackUnlock` của `EditorRoute`, `EditorScreen`; nối ba hành động; tag `PACKS_INVITE`, `PACKS_WATCH`, `PACKS_CHECKING`, `PACKS_ERROR`, `PACKS_RETRY`, `packRow(id)`, `packLock(id)` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | Chín chuỗi của mục 3.1 |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Bản Việt |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository`: mốc và lần ghi của gói; `FakeSoundEffectLibrary`: `packAnswer`, `packLoads`, `packsProblem`, `packChecks`, `holdCheck`/`releaseCheck`; `samplePackEffects` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundPacksTest.kt` | Unit test ViewModel (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundPacksSheetTest.kt` | Test giao diện Robolectric, không chụp ảnh |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundRouteTest.kt` | `soundPackUnlock` giả; hai test luồng của gói |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultSoundEffectLibraryTest.kt` | Bốn test của gói |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Đọc, ghi, đọc lại mốc |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Bốn ảnh mới; `soundPackUnlock` giả `adRequired = true`; tham số `packOffer` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-locked_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-locked_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-locked_small.png` | Khung thấp, bốn âm thanh, thẻ mời |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-packs-error_light.png` | Tệp chưa có trên R2 |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_sound_light.png` | Ghi lại: thêm mục "Effect packs" (mục 3.5) |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_sound_dark.png` | Như trên |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_sound_small.png` | Như trên |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_sound-recording_light.png` | Như trên |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_sound-mic-blocked_light.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_sound-locked_light_compare.png` | `scripts/design-compare.sh editor` ghi |
| Tạo | `docs/features/editor/design/review/EditorScreen_sound-locked_dark_compare.png` | Như trên |
| Sửa | `docs/features/editor/design/review/EditorScreen_sound_light_compare.png` | Như trên |
| Sửa | `docs/features/editor/design/review/EditorScreen_sound_dark_compare.png` | Như trên |
| Sửa | `docs/features/editor/design/review/summary.md` | Như trên |
| Tạo | `app/src/deviceScenarios/T-034-goi-hieu-ung.txt` | Kịch bản của mục 3.1 |
| Sửa | `docs/ops/required-assets.txt` | Khối chú thích cho `sounds/cartoon/v1/index.json`, `sounds/ambience/v1/index.json` |

Nơi khác đọc các tệp này: `required-assets.txt` chỉ có `scripts/setup-check.sh` đọc, và nó bỏ phần sau `#`. `docs/features/editor/design/review/summary.md` do `scripts/design-compare/DesignCompare.java` ghi; plan chỉ chạy, không sửa chương trình đó. Ba nơi khác có chữ `summary.md` nói tới một tệp khác cùng tên nên không bị ảnh hưởng: `scripts/device-session.sh` và `.github/workflows/device-session.yml` (thư mục phiên thử), `scripts/tests/run.sh` (dữ liệu tạm của test script).

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới; đi chung `feature_editor_enabled`. Bật tắt lời mời bằng `is_show_editor_rw_sounds`.
- Quảng cáo: vị trí `editor_rw_sounds` (rewarded, `allow_after_2`, không qua `ads_interval`), đã có trong spec mục 5 và `AdPlacement` (T-007). Không thêm vị trí, không gọi SDK.
- Sự kiện phân tích: `sound_pack_unlock_rewarded`, không tham số, có trong spec mục 6. Chỉ ghi khi đã xem quảng cáo.
- File R2: `sounds/cartoon/v1/` và `sounds/ambience/v1/`, hợp đồng ở mục 3.1. Chỉ đọc qua `RemoteAssets`. Phiên không cần R2: test dùng bản giả.
- Dữ liệu trên máy: khóa DataStore mới `editor_sound_packs_unlocked_at`, không chuyển dữ liệu cũ. `EffectSource` đã có trong định dạng dự án v1.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `BringIntoViewRequester` thuộc `androidx.compose.foundation`, đã có qua plugin feature.

### 3.4. Phương án dự phòng

Không có. Mọi kỹ thuật đã có mẫu trong dự án và đã chạy thử (mục 4.1).

### 3.5. Hành vi đã có bị đổi

`python3 scripts/existing-tests.py` cho plan này (2026-12-22, trên `a28a7e8`): 1489 test dùng tên hay tag của các file plan sửa; "Cần xem trước" 12, "Nên xem" 91 (script không đếm test mà plan đã nhắc tên). Bảy test "Cần xem trước" là của `:feature:loading`, chỉ trùng chữ `Failed`. Năm test còn lại là của editor: ba test của `EditorEffectsSheetTest`, hai test của `EditorMoreMenuTest`. Hai ảnh `guides_small` và `soundEffects_small` cũng đã xem, không đổi. Chúng kiểm panel của bộ cơ bản và menu "thêm", hai phần plan không đổi, nên giữ. Nhóm "Nên xem": hơn một phần ba là test của `:core:ads`, `:feature:loading` và module khác chỉ trùng chữ; phần của editor nhiều nhất là 15 test của `EditorEffectsTest`, kiểm bộ cơ bản nên giữ, và 12 test của `EditorAutosaveTest`, kiểm phần tự lưu mà plan không đổi. Các hành vi đổi thật:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Bảng "Sound" chỉ có danh sách âm thanh và ba nút đáy | Thêm mục "Effect packs" ở giữa, bảng cao hơn | `EditorSoundSheetTest.sheet_showsRowsInOrder_andThreeButtons`, `EditorSoundSheetTest.smallScreen_fourRows_buttonsReachable`, `EditorSoundSheetTest.micBlocked_showsCard_andOpenSettingsButton` | Giữ |
| Ảnh năm trạng thái của bảng "Sound" không có gói | Có hai gói với dấu khóa | `EditorScreenScreenshotTest.sound_light`, `EditorScreenScreenshotTest.sound_dark`, `EditorScreenScreenshotTest.sound_small`, `EditorScreenScreenshotTest.soundRecording_light`, `EditorScreenScreenshotTest.soundMicBlocked_light` | Ghi lại năm ảnh (mục 3.2, câu hỏi 1) |
| Bộ cơ bản tải theo một `Mutex` chung của kho | Mỗi bộ một `Mutex`, cùng thứ tự tải, cùng chữ log | Chín test `basicSet_*`, `bytesOf_*` của `DefaultSoundEffectLibraryTest` | Giữ |
| "Effects" khi danh sách đang hiện thì không làm gì | Chỉ khi đang hiện bộ cơ bản; đang hiện gói thì chuyển sang bộ cơ bản | `EditorEffectsTest.effectsClick_again_whenFailed_retries_whenReady_doesNothing` | Giữ (bộ cơ bản) |
| `EffectSource` của hiệu ứng luôn là `"basic"` | Lấy từ `effect.packId`, mặc định `"basic"` | `EditorEffectsTest.effectPicked_addsEffectAtOpenFrame_backToSounds` | Giữ |
| `proOpen` có vòng hẹn giờ riêng | Dùng chung `openFor24Hours` | Mọi test của `EditorProBrushesTest` | Giữ |
| Thẻ mời của gói cọ là `ProBrushInvite` | Vẽ qua `RewardedInvite`, cùng số liệu | `EditorProBrushSheetTest.inviteShown_textsAndWatch`, `EditorProBrushSheetTest.watchButton_colors`, ảnh `brush-locked` | Giữ; ảnh không được đổi |

## 4. Kiểm thử

Đồng hồ giả là `FakeEditorRepository.now`. Mọi test của `EditorSoundPacksTest` chạy qua `packTest { ... }`, cuối test dời đồng hồ qua mọi hạn để vòng hẹn giờ dừng (như `proTest` của T-023). Không gọi `advanceUntilIdle()` khi gói đang mở.

Mọi đường tới nội dung của gói: chạm dòng gói, chạm hiệu ứng trong danh sách, "Try again" của danh sách, thưởng. Mọi đường tới lời mời: chạm dòng gói khóa, "Try again" của lỗi, chạm trong danh sách đã hết hạn. Mỗi đường có test dưới đây.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-14, tiêu chí 1 | Compose UI test | `EditorSoundPacksSheetTest.locked_packsWithLocks_textsOfTheDesign`: năm chữ của thiết kế hiện, không bị cắt; hai node `packLock`; `stateDescription` "Locked"; không có thẻ. Đối chứng: `packsUnlocked = true` thì không còn khóa |
| KB-14, tiêu chí 1 và R-08: cổng bật, chưa biết, tắt, gói mở | Compose UI test | `EditorSoundPacksSheetTest.tap_followsTheGate`: `true` gọi `onLockedPackClick`; `null` không gọi gì; `false` gọi `onPackClick`; gói mở thì `onPackClick` dù cổng bật |
| KB-14, tiêu chí 2 | Compose UI test | `EditorSoundPacksSheetTest.invite_texts_watchStartsOnce`: ba chữ của thẻ; chưa chạm thì `starts == 0`, chạm "Watch ad" thì `starts == 1` |
| KB-14, tiêu chí 2: hỏi R2 trước, rồi mới mời | Unit test | `EditorSoundPacksTest.lockedPack_checksR2First_thenInvites`: `holdCheck()` thì `CHECKING`; `releaseCheck()` thì `INVITE`; chưa tải tệp nào của gói |
| Tệp chưa có trên R2: không có đường tới quảng cáo | Unit test | `EditorSoundPacksTest.packsNotOnR2_noInvite_retryInvites`: `MISSING` thì `UNAVAILABLE`, log `warn`; có tệp rồi thử lại thì `INVITE` |
| Tệp chưa có trên R2, trên màn | Compose UI test | `EditorSoundPacksSheetTest.packsUnavailable_errorAndRetry_noWatchAd`; `EditorSoundRouteTest.lockedPack_filesMissing_errorNoAd_retryInvites` (ViewModel thật, `starts == 0`) |
| Hai lần chạm chồng nhau | Unit test | `EditorSoundPacksTest.secondPackTappedWhileChecking_lastOneWins`: mỗi lần hỏi một chốt riêng (`holdCheck()` trả về chốt), chạm gói kia, thả lần sau trước rồi mới thả lần đầu: vẫn là thẻ của gói sau |
| Bảng đóng giữa lúc hỏi | Unit test | `EditorSoundPacksTest.sheetClosedWhileChecking_offerDropped` |
| Đang ghi âm thì không mời | Unit test và Compose UI test | `EditorSoundPacksTest.lockedPack_whileRecording_offersNothing` (đối chứng: dừng ghi thì mời); `EditorSoundPacksSheetTest.invite_goesWithTheGate_theUnlock_andARecording` |
| KB-14, tiêu chí 3 | Unit test | `EditorSoundPacksTest.granted_opensEveryPack24Hours_showsTheOneTapped`: mốc ghi một lần `5_000_000`, danh sách "Ambience" hiện, "Cartoon" cũng mở, cọ vẫn khóa, còn mở 1 ms trước hạn |
| KB-14, tiêu chí 3, trên màn | Compose UI test | `EditorSoundRouteTest.lockedPack_watchAd_opensThePack_addsItsEffect`: khóa, thẻ, "Watch ad", thưởng, danh sách, chạm hiệu ứng thì dự án có hiệu ứng `packId == "cartoon"` |
| Sự kiện chỉ khi xem quảng cáo | Unit test | `EditorSoundPacksTest.event_onlyWhenAdWatched`: `false` không ghi, `true` ghi đúng một `sound_pack_unlock_rewarded` không tham số |
| Thưởng thứ hai khi gói đang mở | Unit test | `EditorSoundPacksTest.grantWhileOpen_noSecondWriteOrEvent` (đối chứng: qua hạn thì ghi lần hai) |
| Thưởng tới khi bảng đã đóng | Unit test | `EditorSoundPacksTest.grantAfterSheetClosed_unlocks_opensNothing` |
| Rời màn vẽ trước khi có thưởng | Unit test | `EditorSoundPacksTest.grantAfterScreenLeft_isKept_nextScreenSeesPacksOpen`: ViewModel trong `ViewModelStore`, `onLockedPackClick(CARTOON)`, `store.clear()`, rồi `onSoundPacksGranted(true)`: `packUnlockWrites` có đúng một mốc, một sự kiện; ViewModel mới trên cùng kho có `packsUnlocked == true`. Đỏ khi lệnh ghi còn ở `viewModelScope` |
| Đúng gói được nối: `unlocked` là của gói, không phải của cọ | Compose UI test | `EditorSoundRouteTest.soundPackUnlock_getsPacksUnlocked_notBrushes`: `soundPackUnlock` giả ghi lại tham số `unlocked`. Trước thưởng là `false`; `onProBrushesGranted(true)` vẫn `false`; `packGrant(true)` thì `true` |
| `rememberSoundPackUnlock` thật, không có `AdsController` | Compose UI test | `EditorSoundPacksSheetTest.realUnlock_noController_opensWithoutAd`: `adRequired == false`; `start()` gọi `onGranted(false)` một lần. Test này không phân biệt được vị trí, xem bước máy thật |
| Đang hỏi R2 (`CHECKING`) | Compose UI test | `EditorSoundPacksSheetTest.checking_circleOnTheTappedPackOnly`: `packOffer` là "Ambience", `CHECKING`, `mainClock.autoAdvance = false`: đúng một `PACKS_CHECKING`, nằm trong khung `packRow("ambience")`; "Ambience" không có dấu khóa, "Cartoon" còn dấu khóa; không có `PACKS_INVITE`. Không chụp ảnh |
| Ghi mốc lỗi | Unit test | `EditorSoundPacksTest.writeFails_staysUnlockedInSession_reports` |
| Xem xong mà tệp lỗi: giữ quyền, thử lại được | Unit test | `EditorSoundPacksTest.grantedWithFileMissing_showsRetry_staysUnlocked`: `Failed` nhưng `packsUnlocked`; "Try again" tải lại đúng gói, không tải bộ cơ bản |
| KB-14, tiêu chí 4 | Test có sẵn của `:core:ads`, và kiểm tay ở dòng máy thật bên dưới | Test của feature không mô phỏng được việc đóng quảng cáo. Phần "đóng sớm thì không thưởng" do `RewardedTurnsTest.dismissedBeforeReward_noGrant_anyPolicy` và `AdsControllerMaxRewardedTest.maxClosedBeforeReward_noGrant_reloadsAfterTwoSeconds` giữ. Feature chỉ kiểm: chưa có thưởng thì thẻ còn và `packUnlockWrites` rỗng (`EditorSoundRouteTest.lockedPack_watchAd_opensThePack_addsItsEffect`) |
| KB-14, tiêu chí 5: hết 24 giờ khi đang mở màn | Unit test | `EditorSoundPacksTest.expiresWhileOpen_locksAgain_soundsAlreadyAddedStay` |
| KB-14, tiêu chí 5: hết 24 giờ khi danh sách của gói đang mở | Compose UI test và unit test | `EditorSoundPacksSheetTest.packList_titleIsThePack_tapPicks_untilTheEnd` (đối chứng: bộ cơ bản vẫn chọn được); `EditorSoundPacksSheetTest.retryOfPackList_followsTheGate`; `EditorSoundPacksTest.lockedPackFromItsOwnList_backToSounds_offers` |
| Hết hạn khi app ở nền | Unit test | `EditorSoundPacksTest.expiredWhileNotCollected_locksOnReturn` (đối chứng: về sớm 2 ms thì còn mở) |
| KB-14, tiêu chí 6 | Unit test | `EditorSoundPacksTest.effectsAfterPack_showsBasicSet`; `DefaultSoundEffectLibraryTest.packLoading_basicSetDoesNotWait` |
| Chạm hai lần khi đang đọc tệp | Unit test | `EditorSoundPacksTest.effectOfPack_secondTapWhileReading_addsOnce`: `holdBytes()`, chạm hai lần, `releaseBytes()`: thêm một lần |
| Cọ và gói mở riêng | Unit test | `EditorSoundPacksTest.brushesAndPacks_openApart` |
| Tải gói từ thư mục riêng, trùng mã | Unit test | `DefaultSoundEffectLibraryTest.packSet_loadsItsOwnFolder_sameIdKeepsItsOwnBytes`; `DefaultSoundEffectLibraryTest.packSet_missing_isUnavailable_thenLoads`; `DefaultSoundEffectLibraryTest.packsFailure_needsEveryIndex_loadsNoSound` |
| Mốc giữ trên máy | Unit test Robolectric | `DefaultEditorRepositoryTest.soundPacksUnlockedAt_readsBackInNewRepository_apartFromBrushes` |
| Số liệu thiết kế | Compose UI test | `EditorSoundPacksSheetTest.invite_matchesDesignNumbers`: dòng 58 dp, cách 8, thẻ 106 |
| Màu nút trên thẻ | Compose UI test | `EditorSoundPacksSheetTest.watchButton_textColor`: đo trên ảnh vẽ `decorView` |
| Khung thấp: thẻ tự vào tầm nhìn, nút đáy tới được | Compose UI test | `EditorSoundPacksSheetTest.small_inviteComesIntoSight_buttonsReachable`; `EditorSoundPacksSheetTest.vietnamese_small_inviteNotCut` |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreenScreenshotTest.soundLocked_small` (`EditorScreen_sound-locked_small.png`) |
| Trạng thái lỗi | Screenshot test | `EditorScreenScreenshotTest.soundPacksError_light` (`EditorScreen_sound-packs-error_light.png`) |
| Đúng thiết kế (khi có `design/screens/`) | Screenshot test cùng tên với từng ảnh thiết kế, `scripts/design-compare.sh editor` | `EditorScreenScreenshotTest.soundLocked_light` (`EditorScreen_sound-locked_light.png`), `EditorScreenScreenshotTest.soundLocked_dark` (`EditorScreen_sound-locked_dark.png`). Ảnh thiết kế của ticket khác (T-018, T-022 đến T-033, T-035 đến T-041, T-060, T-062): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` |
| Trạng thái ổn định trên bản staging | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-034-goi-hieu-ung.txt`) | Mục 3.1: hai gói, không có thẻ tự hiện; chạm "Cartoon" thì có dòng lỗi (trước T-055) hay thẻ (sau T-055) |
| Xem quảng cáo thử, mở 24 giờ, gói thật | Kiểm tra thủ công (máy thật: quảng cáo thật, sau T-055) | Bản staging: chạm "Cartoon", "Watch ad", xem hết: danh sách "Cartoon" hiện, hết khóa. Log có `Rewarded editor_rw_sounds shown` (`RewardedTurns`), không phải `editor_rw_brushes`, rồi `Effect packs unlocked, ad watched: true` (`EditorViewModel.onSoundPacksGranted`) |
| KB-14, tiêu chí 4 trên máy | Kiểm tra thủ công (máy thật: quảng cáo thật, sau T-055) | Xóa dữ liệu app, xem lại từ đầu, đóng quảng cáo trước khi được thưởng: không có dòng `Effect packs unlocked`; đóng rồi mở lại bảng, hai gói vẫn khóa |
| Khóa Remote Config đúng vị trí | Kiểm tra thủ công (máy thật: Remote Config) | Tắt `is_show_editor_rw_sounds` trên Firebase staging (ghi đè được giá trị của `StagingRemoteValuesModule`), mở lại app: hai gói hết khóa, bốn cọ nâng cao vẫn khóa. Đây là bước duy nhất cùng dòng log ở trên bắt được lỗi nối nhầm vị trí |

**Đột biến.** Phiên thử ba đột biến sau khi code xanh, mỗi lần một, rồi trả lại: bỏ `current.soundBusy` trong `onEffectPicked` thì `effectOfPack_secondTapWhileReading_addsOnce` đỏ; bỏ phép so `it.packOffer == checking` và lệnh hủy `packOfferJob` thì `secondPackTappedWhileChecking_lastOneWins` đỏ; cho `packGate` luôn trả `null` thì `packList_titleIsThePack_tapPicks_untilTheEnd` đỏ. Kết quả trên nhánh thử ở mục 4.1.

**Ngoại lệ viết test trước:** tệp kịch bản emulator (chạy ở `device-session`), khối chú thích của `required-assets.txt`, chuỗi `values-vi`, vị trí mà `rememberSoundPackUnlock` truyền cho `:core:ads` (feature không dựng được `AdsController` giả, nên nối nhầm vị trí chỉ lộ ở bước máy thật).

### 4.1. Chạy thử

Không bắt buộc (E dưới 2), nhưng đã chạy thử.

- **Đã chạy thử:** 2026-12-22, nhánh cục bộ `trial/T-034-goi-hieu-ung`, tách từ `a28a7e8`.
- **Lệnh:** `./gradlew :feature:editor:testDebugUnitTest --tests '*EditorSoundPacks*' --tests '*DefaultSoundEffectLibraryTest' --tests '*EditorSoundRouteTest' --tests '*DefaultEditorRepositoryTest'`.
- **Kết quả trên khung rỗng:** 105 test, 35 đỏ, đúng 35 test mới của plan. Các test có sẵn đều qua.
- **Kết quả khi có code:** lần đầu 226 test, 1 đỏ: `soundPacksUnlockedAt_readsBackInNewRepository_apartFromBrushes` đọc kho cũ sau khi `newRepository()` đã đóng nó. Đã sửa test, đọc từ kho mới. Bản cuối: `./gradlew :feature:editor:ktlintCheck :feature:editor:testDebugUnitTest` qua, không test nào đỏ.
- **Ảnh:** `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun` qua. `git status` chỉ thấy năm ảnh đổi và bốn ảnh mới, đúng mục 3.2; ảnh `brush-locked` và `sound-effects` không đổi. Đã mở xem `sound-locked_light`, `sound-locked_small`, `sound_small`.
- **Số đo:** khung 411 × 891: dòng gói 58 dp, cách nhau 8 dp, thẻ 106 dp, đúng thiết kế; đáy nút "Music" ở 867 dp. Khung 360 × 640, bốn âm thanh: thẻ cao 122 dp và nằm trọn trong màn sau khi tự cuộn; nút "Music" cuộn tới thì đáy ở 616 dp. Khi mới mở bảng ở khung này, ba nút đáy nằm dưới mép màn, phải cuộn mới thấy (câu hỏi 8).
- **Đột biến:** bỏ `soundBusy` thì `effectOfPack_secondTapWhileReading_addsOnce` đỏ. `packGate` luôn `null` thì `packList_titleIsThePack_tapPicks_untilTheEnd`, `retryOfPackList_followsTheGate`, `tap_followsTheGate` và hai test của route đỏ. Hai đột biến này chạy chung một lượt. Bỏ lệnh hủy và phép so của lần hỏi: bản đầu của `secondPackTappedWhileChecking_lastOneWins` vẫn qua, vì hai lần hỏi được thả cùng lúc theo thứ tự. Đã sửa bản giả để thả ngược thứ tự; chạy lại thì đỏ.
- **Chưa chạy thử, thêm sau rà soát độc lập:** bốn test `grantAfterScreenLeft_isKept_nextScreenSeesPacksOpen`, `soundPackUnlock_getsPacksUnlocked_notBrushes`, `realUnlock_noController_opensWithoutAd`, `checking_circleOnTheTappedPackOnly`, và lệnh ghi mốc trên `workScope`. Code thử vẫn ghi trên `viewModelScope`: phiên chép code từ nhánh thử phải đổi chỗ này.
- **Kịch bản emulator:** `python3 scripts/device-scenario.py check` qua. Chưa chạy trên máy ảo.
- **`scripts/check.sh` cả repo** trên `5df5027` (cloud Linux, 2026-12-22, khoảng 13 phút): "Test JVM: 4475 test, 0 lỗi. Ảnh screenshot: 243", "Cổng chất lượng: QUA". Lần chạy này không gồm bốn test chưa chạy thử ở trên.
- Chạy thử: chưa chạy xong (hết giờ của phiên soạn plan): `scripts/design-compare.sh editor` và kịch bản trên emulator.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (lần đầu gọi vị trí `editor_rw_sounds`), 4 (sự kiện mới `sound_pack_unlock_rewarded`), 8 (hai thư mục mới trên R2). Mức Cao, cần duyệt chéo.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module feature, nhưng đổi giao diện công khai `SoundEffectLibrary`, `EditorRepository`, `EditorSheetActions`, `EditorUiState.Ready`. Ticket ghi S, phần thật cỡ M |
| B. Độ rõ của yêu cầu | 2 | Tiêu chí rõ; thiết kế không có trạng thái hỏi R2, lỗi, danh sách của gói (câu hỏi 1 tới 3) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM; quảng cáo thật và gói thật cần máy thật, sau T-055 |
| D. Ảnh hưởng chéo | 2 | Sửa các tệp chung của màn vẽ mà T-035 trở đi cũng sửa |
| E. Độ mới của kỹ thuật | 1 | Lặp mẫu T-023 và T-033; `BringIntoViewRequester` là API phổ biến |
| **Tổng** | 8 (tham khảo) | **Mức: Cao** (chạm điểm chặn 1, 4, 8) |

Điểm chặn không chạm: 7 (không sửa `:core:*`), 9 (khóa DataStore mới, không chuyển dữ liệu cũ), 2, 3, 5, 6.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `docs/ops/required-assets.txt` (chỉ chú thích); DataStore dùng chung thêm một khóa có tiền tố `editor_`.
- T-023: `proOpen` và thẻ mời đổi chỗ code, hành vi giữ nguyên. T-033: kho hiệu ứng tách theo bộ, hành vi bộ cơ bản giữ nguyên.
- Lỗi có sẵn của gói cọ (T-023) trên nhánh chính: `EditorViewModel.onProBrushesGranted` ghi mốc bằng `viewModelScope.launch` (dòng 1611 tới 1613 ở `a28a7e8`), nên rời màn trước khi có thưởng thì mất mốc, sự kiện vẫn ghi. Plan này không sửa (câu hỏi 9).
- T-035, T-041: đọc `sounds` loại `EFFECT` như mọi clip, không cần biết gói. Hai ticket đó kiểm phần "vẫn phát, vẫn có trong file xuất" của tiêu chí 5.
- T-055 (người làm): luật đưa gói lên, đề xuất ghi vào ticket T-055:
  - Đưa mọi tệp âm thanh trước, `index.json` sau cùng. App coi "có chỉ mục" là "gói dùng được" và mời xem quảng cáo.
  - Trước khi đưa `index.json`: mọi tệp nó liệt kê trả `200`, mỗi tệp không quá 1 MiB, cả gói dưới 5 MB.
  - Đưa đủ cả hai gói. Thiếu một gói thì app không mời.
  - "Cartoon" 24 âm, "Ambience" 16 âm, đúng số ghi trên dòng gói. Chỉ mục phải qua `BasicEffectsFormat`.
  - `RemoteAssets` giữ mãi tệp đã tải, nên chỉ mục sai luật thì gói hỏng trên máy đó tới khi có bản đọc `v2/`.
- Phát hành production trước khi có tệp: để `is_show_editor_rw_sounds` tắt không giấu được gói, vì khi đó chạm gói là mở thẳng và báo lỗi (câu hỏi 2).
- Đề xuất thứ tự chạy: sau T-033 (đã merge). Không xếp cạnh plan khác sửa `EditorSoundSheet.kt` hay `EditorViewModel.kt`.

## 7. Điều kiện dừng riêng

- Cần sửa `:core:ads`, `:core:assets` hay `AdPlacement` thì dừng.
- Cần đổi hợp đồng R2 của mục 3.1 thì dừng.
- Cần thêm dòng không chú thích vào `docs/ops/required-assets.txt` thì dừng.
- Ảnh `EditorScreen_brush-locked_*` hay `EditorScreen_sound-effects*` đổi khi ghi lại thì dừng: phần tách composable đã làm lệch giao diện có sẵn.

## 8. Câu hỏi cho người duyệt

1. **Mục "Effect packs" luôn hiện trong bảng "Sound"?** Spec KB-14 nói mở bảng là thấy, nhưng ảnh thiết kế `sound` không vẽ mục này.
   - Đề xuất của AI: theo spec, luôn hiện. Năm ảnh chuẩn `sound*` ghi lại, ảnh `sound` lệch thiết kế ở chỗ này.
2. **Tệp của gói chưa có trên R2 thì người dùng thấy gì?** Tới khi T-055 xong, chạm gói chỉ thấy dòng lỗi và "Try again".
   - Đề xuất của AI: giữ như vậy, không mời xem quảng cáo. Không phát hành production trước khi T-055 xong. Phương án khác là giấu cả mục khi chưa có chỉ mục, nhưng trái tiêu chí 1.
   - Rủi ro còn lại: chỉ mục đã giữ trên máy thì app không hỏi R2 nữa, nên vẫn có thể xem xong mà tệp âm thanh không tải được. Người dùng có "Try again" trong 24 giờ.
   - Lựa chọn chặt hơn: tải trước mọi tệp của gói vừa chạm (dưới 5 MB) rồi mới mời. Gói đó khi ấy chắc chắn dùng được sau quảng cáo; đổi lại phải chờ lâu hơn và tốn dữ liệu của cả người không xem. Đề xuất của AI: chưa làm, chỉ kiểm chỉ mục.
3. **Danh sách của gói không có trên thiết kế.**
   - Đề xuất của AI: dùng lại danh sách của "Basic effects" (T-033), tiêu đề là tên gói. Thưởng xong thì mở ngay danh sách của gói vừa chạm.
4. **Giới hạn mỗi hiệu ứng của gói: 10 giây, 1 MiB, như bộ cơ bản?** Âm nền như mưa, thành phố thường dài hơn.
   - Đề xuất của AI: giữ 10 giây cho bản đầu, dùng chung một bộ đọc chỉ mục. Muốn dài hơn thì nói trước khi T-055 chọn tệp.
5. **Ngân sách kịch bản emulator.** Tệp mới nâng tổng `timeout:` lên 1900 giây, còn thời gian chạy thật ước 1050 tới 1100 giây.
   - Đề xuất của AI: giữ `DEVICE_SCENARIOS_BUDGET` 1600.
6. **"DataStore riêng của module editor" trong ticket.** T-022 và T-023 giữ khóa của editor trong DataStore dùng chung với tiền tố `editor_`.
   - Đề xuất của AI: làm như T-023, không tạo tệp DataStore thứ hai.
7. **Nhánh thử `trial/T-034-goi-hieu-ung` không có trên GitHub.** `scripts/check.sh` đã qua trên nhánh đó, nhưng phiên tự chạy không được giao việc đẩy nhánh `trial/*`. Phiên gửi code thử thành tệp patch trong phiên RUN-20261221-01; máy cloud bị thu hồi thì bản cục bộ mất.
   - Đề xuất của AI: trong phiên có người theo dõi, áp patch lên `a28a7e8`, thêm phần chưa chạy thử ở mục 4.1, chạy lại `scripts/check.sh`, rồi đẩy nhánh trước khi duyệt.
8. **Màn thấp, dự án có bốn âm thanh: "Music", "Record", "Effects" bị đẩy xuống dưới mép màn khi mở bảng.** Trước đây chúng hiện ngay. Thiết kế đặt ba nút dưới mục "Effect packs", cả bảng cuộn.
   - Đề xuất của AI: theo thiết kế, giữ cuộn. Phương án khác là ghim ba nút ở đáy bảng, cần sửa thiết kế và mọi ảnh `sound*`.
9. **Gói cọ T-023 mất mốc mở khi rời màn vẽ trước lúc có thưởng** (mục 6). Người dùng xem hết quảng cáo mà cọ vẫn khóa.
   - Đề xuất của AI: một ticket sửa lỗi riêng, chuyển lệnh ghi sang `workScope` kèm test, không gộp vào T-034.
10. **Chạm gói khóa khi đang ghi âm thì không có phản hồi.** Quảng cáo sẽ dừng bản ghi nên app không mời.
    - Đề xuất của AI: làm mờ và tắt hai dòng gói khi đang ghi âm, cùng cách với nút "Music". Phần này chưa có trong mục 3.1 và code thử; người duyệt đồng ý thì thêm vào mục 3.1, mục 4 và ghi lại ảnh `sound-recording` trước khi duyệt.

**Rà soát độc lập (2026-12-22):** 0 chặn, 6 nên sửa, 7 ghi chú, chỉ sửa trong plan.

- Đã sửa: ghi mốc trên `workScope`; test bắt nối nhầm trạng thái và bước máy thật bắt nối nhầm vị trí; nguồn kiểm tiêu chí 4; test trạng thái `CHECKING`; giới hạn 5 MB và luật cho T-055; mô tả đúng việc kiểm R2.
- Ghi chú đã đưa vào mục 3.1, 3.5 và câu hỏi 9, 10.
- Còn mở: câu hỏi 9, 10; các test mới chưa chạy thử (mục 4.1).

## 9. Quyết định duyệt

- **Quyết định:**
- **Người duyệt:**
- **Ghi chú:**

## 10. Nhật ký thực hiện
