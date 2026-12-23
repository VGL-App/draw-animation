---
ticket: T-034
title: Gói hiệu ứng âm thanh mở bằng quảng cáo có thưởng
status: done  # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 16.4M        # trung vị cỡ M của scripts/token-usage.py estimate (29 task); ticket ghi S nhưng phạm vi thật cỡ M (câu hỏi 11)
blocking_points: [ads, analytics, r2]   # điểm chặn 1, 4, 8
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật  # người duyệt
cross_reviewer: Nhật  # bắt buộc khi risk_level là high
approved_at: 2026-12-23
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-034: GÓI HIỆU ỨNG ÂM THANH MỞ BẰNG QUẢNG CÁO CÓ THƯỞNG

## 1. Tóm tắt

Bảng "Sound" có thêm mục "Effect packs" với hai gói "Cartoon" và "Ambience". Gói khóa thì chạm vào hiện thẻ mời, nút "Watch ad" gọi hành động có thưởng `editor_rw_sounds` của `:core:ads`, theo mẫu gói cọ của T-023. Một lượt xem mở mọi gói trong 24 giờ. Danh sách hiệu ứng của gói dùng lại panel và kho của T-033. Khác T-023 ở ba điểm: app chỉ hiện "Watch ad" khi đã có chỉ mục của cả hai gói (trên máy, hay vừa tải từ R2); mốc mở ghi trên `workScope`, nên rời màn vẽ trong lúc chờ quảng cáo vẫn giữ được thưởng; hai dòng gói mờ và không nhận chạm khi đang ghi âm. Toàn bộ plan đã chạy thử trên nhánh `trial/T-034-goi-hieu-ung` (mục 4.1): 43 test mới đỏ trên khung rỗng, qua khi có code, năm đột biến đều làm test tương ứng đỏ.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/editor/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-14, tiêu chí 1 | Khi mở bảng "Sound" mà gói chưa mở thì mục "Effect packs" hiện các gói có dấu khóa ("Cartoon", "24 sounds · boing, pop, swoosh"; "Ambience", "16 sounds · rain, city, forest") | Mục nằm ngay dưới danh sách âm thanh của dự án, luôn hiện khi bảng đang ở danh sách âm thanh. Dấu khóa chỉ hiện khi gói chưa mở **và** lần chạm sẽ hỏi quảng cáo (`rememberRewardedAdRequired(EDITOR_RW_SOUNDS) == true`, R-08). Khóa Remote Config tắt thì không có dấu, chạm là mở thẳng gói (MC-05). Số "24", "16" là chữ của thiết kế, không đếm từ tệp |
| KB-14, tiêu chí 2 | Khi chạm một gói có khóa thì trong bảng hiện thẻ mời "All effect packs", "Watch one ad to use every effect pack for 24 hours. Your music and voice stay free.", nút "Watch ad"; không có màn toàn màn hình nào tự mở | Chạm gói khóa: app lấy chỉ mục của mọi gói qua `RemoteAssets`: đã giữ trên máy thì dùng ngay, chưa có mới tải từ R2 (dấu khóa thành vòng chờ nhỏ trong lúc đó). Có đủ thì hiện thẻ. Không có thì hiện "Effect packs could not be loaded." và "Try again", không có "Watch ad" (câu hỏi 2). Không gọi gì của quảng cáo cho tới khi bấm "Watch ad" |
| KB-14, tiêu chí 3 | Khi xem hết quảng cáo thì mọi gói hiệu ứng mở trong 24 giờ | `onSoundPacksGranted(adWatched)` ghi mốc `nowMillis()` một lần cho cả hai gói, rồi mở danh sách của gói vừa chạm. Sự kiện `sound_pack_unlock_rewarded` chỉ ghi khi `adWatched`, như T-023. Mốc được giữ cả khi người dùng đã rời màn vẽ trước lúc có thưởng |
| KB-14, tiêu chí 4 | Khi đóng quảng cáo trước khi được thưởng thì các gói vẫn khóa | `:core:ads` không gọi `onGranted` (R-04). Không có đường nào khác ghi mốc |
| KB-14, tiêu chí 5 | Khi hết 24 giờ thì các hiệu ứng từ gói đã đặt vào dự án vẫn phát và có trong file xuất; chỉ không đặt thêm được hiệu ứng mới từ gói | Hiệu ứng đã đặt là tệp chép trong thư mục dự án (T-033), không phụ thuộc gói. Hết hạn khi danh sách của gói đang mở: chạm một hiệu ứng thì về danh sách âm thanh và mời, không thêm gì. Phát và xuất chưa có (T-035, T-041): phần kiểm được ở đây là `project.sounds` và tệp không đổi |
| KB-14, tiêu chí 6 | Khi gói hiệu ứng chưa mở hay đã hết hạn thì nhập nhạc, ghi âm và bộ hiệu ứng cơ bản vẫn dùng được, không có dấu khóa | "Music", "Record", "Effects" không đi qua cổng của gói. Gói đang tải không giữ khóa của bộ cơ bản trong kho |
| Spec mục 7 | Gói tải khi người dùng dùng gói đã mở; lỗi thì báo và có nút thử lại; quyền mở 24 giờ vẫn giữ | Trước quảng cáo chỉ tải chỉ mục (vài KB). Tệp âm thanh tải sau khi gói mở. Lỗi thì panel hiện "Try again" như T-033, gói vẫn mở |

Thiết kế tham chiếu: `features/editor/design/README.md`; ảnh `EditorScreen_sound-locked_light`, `EditorScreen_sound-locked_dark` trong `design/screens/`. Số liệu lấy từ `design/context/EditorScreen_sound-locked_light.md`: tiêu đề mục `titleSmall`; dòng gói 363 × 58 dp, nền `surfaceContainer`, bo 14, lề 10/12/10/12, cách 12; biểu tượng `library_music` 24 dp và `lock` 20 dp màu `onSurfaceVariant`; tiêu đề, các dòng và thẻ cách nhau 8; mục cách dòng âm thanh trên nó 16 (khoảng cách của thân bảng); thẻ `RewardedInvite` 363 × 106 dp, cùng kiểu thẻ của T-023. Thiết kế không có trạng thái hỏi R2, trạng thái lỗi, danh sách của gói và dòng gói mờ khi ghi âm (câu hỏi 2, 3, 10).

ADR liên quan: ADR-0045 (MC-05, R-01 tới R-08, F-08), ADR-0015 và ADR-0006 (tệp tĩnh chỉ qua `RemoteAssets`, đường dẫn có phiên bản), ADR-0012 (sự kiện), ADR-0046 (khóa `is_show_editor_rw_sounds` đã có), ADR-0019 (log), ADR-0020 (ảnh thiết kế), ADR-0024 (mất mạng do vỏ app báo), ADR-0029, ADR-0031 (mục 3.5).

## 3. Giải pháp

### 3.1. Cách làm

**Cách lấy code từ nhánh thử.** Plan đã chạy thử trên nhánh `trial/T-034-goi-hieu-ung`, tách từ `origin/main` ở `558b84d`, đã đẩy lên GitHub (mục 4.1). Nhánh có sáu commit: test và khung rỗng (`89dd949`), đối chứng của một test (`b45382c`), code (`0c55f25`), ảnh so sánh thiết kế (`badd81b`), hai test thêm sau rà soát độc lập và câu `criterion:` của kịch bản (`e3099a6`), sửa test theo rà soát lại và một dòng `expect` của kịch bản (`94da8d6`). Test của hai commit sau cũng là test viết trước: phiên lấy chúng cùng các tệp test ở bước 3. Phiên lấy tệp theo cách chung (L-024):

1. `git fetch origin +refs/heads/trial/T-034-goi-hieu-ung:refs/remotes/origin/trial/T-034-goi-hieu-ung` (ghi rõ đích, vì bản clone một nhánh của phiên cloud có thể không có refspec phủ nhánh này), rồi `git rev-parse origin/trial/T-034-goi-hieu-ung`: phải là `94da8d6f492f1e0c1ebe589ee50a0541aca22dd7` (`94da8d6`). Khác thì dừng và báo, không chép. Kiểm thêm `git rev-parse b45382c^{commit}` (commit khung rỗng có trên nhánh thử). Mọi lệnh dưới đây đọc `origin/trial/T-034-goi-hieu-ung` và `b45382c`, không đọc `FETCH_HEAD`, vì lần fetch khác của phiên ghi đè `FETCH_HEAD`. "Tệp chưa task nào của đợt đổi" nghĩa là `git diff --quiet 558b84d HEAD -- <tệp>` đúng, xét trên `HEAD` của nhánh task lúc chạy lệnh.
2. **Commit test** (bước 3 của `auto-run.md`):
   - Tệp test Kotlin, gồm `Fakes.kt` (`git diff --name-only 558b84d origin/trial/T-034-goi-hieu-ung -- feature/editor/src/test/kotlin`): lấy bản ở đầu nhánh thử. Tệp chưa task nào của đợt đổi: `git show origin/trial/T-034-goi-hieu-ung:<tệp> > <tệp>`. Tệp đã đổi: `git diff 558b84d origin/trial/T-034-goi-hieu-ung -- <tệp> | git apply --3way`. Không lấy ảnh trong `src/test/screenshots`.
   - Tệp main và `strings.xml` (`git diff --name-only 558b84d b45382c -- feature/editor/src/main`): lấy khung rỗng. Tệp chưa task nào của đợt đổi: `git show b45382c:<tệp> > <tệp>`. Tệp đã đổi: `git diff 558b84d b45382c -- <tệp> | git apply --3way`.
   - Xung đột thì giữ cả hai phần, phần của T-067, T-035 trước (mục 6), bỏ dấu xung đột.
   - Phần nối khi T-035 chạy trước: biên dịch báo `No value passed for parameter 'soundPlayer'.` ở `EditorSoundPacksTest.kt` (`newViewModel()`); thêm `FakeSoundPlayer()` theo mục 6.
   - Chạy lệnh đỏ của mục 4.1; điều phải thấy là 43 đỏ, đều là test mới, mọi test có sẵn qua. Tổng là 113 test trên `558b84d`, 120 khi T-067 và T-035 đã chạy trước (mục 4.1); số đỏ vẫn 43. Commit test và khung rỗng ngay sau lần đỏ (L-028).
3. **Commit code:** với mỗi tệp có diff khác rỗng trong `git diff --name-only b45382c origin/trial/T-034-goi-hieu-ung -- . ':!feature/editor/src/test' ':!docs/features/editor/design/review'` (tệp main, kịch bản `app/src/deviceScenarios/T-024-to-mau.txt`, `docs/ops/required-assets.txt`): `git diff b45382c origin/trial/T-034-goi-hieu-ung -- <tệp> | git apply --3way`. Diff tính từ khung rỗng, nên thân rỗng của khung được thay bằng thân thật, không có xung đột giữa hai bản của T-034. Xung đột chỉ có thể là với phần của T-067, T-035: giữ cả hai phần đó (mục 6); không bao giờ giữ thân rỗng của khung. Tệp test đã ở bản cuối từ bước 2, không áp lại. Ảnh chuẩn và `design/review/` phiên tự sinh (mục 4).
4. Không `git checkout <rev> -- <thư mục>`. Không chép ảnh chuẩn hay `_compare.png` từ nhánh thử: chúng vẽ trên macOS, phiên tự ghi trên máy của phiên (lệnh ở mục 4). Tệp nhị phân nào cần đối chiếu thì so SHA-256. Không xóa nhánh `trial/*` trước khi phiên xong.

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
- `SoundEffectLibrary` thêm `suspend fun packSet(pack: EffectPack): EffectSetResult` và `suspend fun packsFailure(): EffectSetFailure?`. Hàm sau chỉ tải và đọc chỉ mục của mọi gói (không tệp âm thanh nào), trả `null` khi đủ, trả lý do của gói lỗi đầu tiên khi thiếu, log `warn` "Effect packs not offered: <lý do> (<đường dẫn hay luật>)".
- `DefaultSoundEffectLibrary` tách phần tải thành lớp trong `EffectSet` cho mỗi bộ, mỗi bộ một `Mutex`: gói 5 MB đang tải không chặn bộ cơ bản miễn phí. Phần đọc chỉ mục (`readIndex`) dùng chung cho `EffectSet` và `packsFailure`. `basicSet()`, `bytesOf()` giữ hành vi và chữ log cũ ("Basic effects ready: 10", "Basic effects not loaded: ..."). Log của gói: "Effect pack cartoon ready: 2", "Effect pack cartoon not loaded: ...". `bytesOf` chọn bộ theo `effect.packId`.
- `SoundSource` không đổi: nó đã kế thừa `SoundEffectLibrary` (T-033), `AndroidSoundSource` ủy quyền cho `DefaultSoundEffectLibrary`.

**Kho mốc mở** (`EditorRepository`, `DefaultEditorRepository`): `soundPacksUnlockedAt: Flow<Long?>`, `setSoundPacksUnlockedAt(epochMillis)`, khóa `editor_sound_packs_unlocked_at` trong DataStore dùng chung, cùng cách của `editor_brush_pack_unlocked_at` (T-023). Phần đọc có thử lại tách thành hàm riêng `unlockedAt(key, name)` cho cả hai khóa; log của gói cọ giữ chữ "Brush pack not read". Khóa mới, không chuyển dữ liệu cũ, nên không chạm điểm chặn 9 (câu hỏi 6 về câu "DataStore riêng" của ticket).

**ViewModel** (`EditorViewModel.kt`, hàm dựng không đổi):

- Vòng hẹn giờ của `proOpen` tách thành `openFor24Hours(kept, inSession)`, dùng cho cọ và cho gói. `proBrushesOpen`, `proMark`, `PRO_UNLOCK_MILLIS` dùng lại. `uiState` gộp ba luồng bằng `Triple`, điền `Ready.packsUnlocked`. Trường mới: `packsUnlockedInSession`, `packsKeptAt`, `packsOpen`, `packOfferJob`.
- `EditorUiState.Ready` thêm `openPack: EffectPack?` (bộ mà `effects` đang hiện, `null` là bộ cơ bản), `packsUnlocked: Boolean`, `packOffer: PackOffer?`. `PackOffer(pack, step)` với `PackOfferStep` là `CHECKING`, `INVITE` hay `UNAVAILABLE`.
- `onLockedPackClick(pack)`: chỉ khi bảng là `SOUND`, không đang ghi âm, không `soundBusy`. Hủy lần tải danh sách và lần hỏi trước, đóng danh sách đang mở, đặt `CHECKING`, gọi `packsFailure()` trên `viewModelScope`, rồi `INVITE` hay `UNAVAILABLE` (log `warn` "Sound: effect packs <lý do>"). Kết quả chỉ được đặt khi `packOffer` vẫn là lần hỏi đó. "Try again" của dòng lỗi cũng gọi hàm này.
- `onPackClick(pack)`: gói đang mở hay cổng tắt. Cùng điều kiện như trên; xóa `packOffer`, tải bằng `loadEffects(pack)`.
- `loadEffects(pack: EffectPack? = null)`: đặt `effects = Loading`, `openPack = pack`, gọi `basicSet()` hay `packSet(pack)`; kết quả chỉ được đặt khi bảng vẫn mở, vẫn `Loading` và `openPack` vẫn là bộ đó.
- `onSoundPacksGranted(adWatched)`: như `onProBrushesGranted`. Gói đang mở thì không ghi mốc, không ghi sự kiện ("Effect packs already unlocked"). Không thì đặt mốc trong phiên, ghi sự kiện nếu `adWatched`, log "Effect packs unlocked, ad watched: <true|false>", ghi DataStore; lỗi `IOException` thì `SettingNotSaved` và gói vẫn mở tới khi rời màn. Còn `packOffer` (bảng vẫn mở) thì xóa nó và tải ngay gói vừa chạm.
- **Ghi mốc chạy trên `workScope`, không trên `viewModelScope`.** Người dùng có thể bấm "Watch ad", đóng hộp thoại và rời màn vẽ trong lúc chờ quảng cáo. Quảng cáo vẫn hiện và thưởng vẫn gọi vào ViewModel đã hủy (`RewardedActionTest.compositionDisposedBeforeReward_actionStillRuns` của `:core:ads`). Trên `viewModelScope` lệnh ghi không chạy: người dùng xem hết mà không nhận gì, sự kiện vẫn được ghi. Đây chính là lỗi của gói cọ mà T-067 sửa; T-034 không mắc lại nó. `workScope` không bị hủy khi rời màn, như lúc chép âm thanh (T-032, T-033).
- Giờ hệ thống bị chỉnh: theo câu hỏi 2 của plan T-023. Lùi về trước mốc thì gói coi như hết hạn, tiến quá 24 giờ thì hết hạn sớm.
- `onEffectsClick()` khi đang hiện danh sách của một gói thì chuyển sang bộ cơ bản (và xóa `packOffer`); khi đang hiện hay đang tải bộ cơ bản thì không làm gì, như cũ. `onEffectsRetry()` tải lại đúng bộ đang hiện. `onEffectsBack()` xóa cả `openPack`. `onEffectPicked` ghi `EffectSource(effect.packId, effect.id)`; thêm xong thì xóa `effects` và `openPack`.
- `setSheet` rời `SOUND` thì xóa `packOffer`, `openPack` và hủy lần hỏi. Thưởng tới sau khi bảng đã đóng vẫn mở gói, không tự mở bảng.
- `packOffer` không lưu vào `SavedStateHandle`: hệ thống dừng app thì người dùng chạm lại gói. Dựng lại activity thì ViewModel còn, thẻ còn. Đây là chỗ khác mẫu T-023 có chủ ý: T-023 lưu cọ đang chờ (`KEY_PRO_PENDING`) và thẻ mời (`KEY_PRO_INVITE`), vì thưởng tới sau khi app bị hệ thống dừng phải chọn đúng cọ đã chạm. Với gói, thưởng không cần biết gói nào đã chạm để mở (một lượt mở cả hai gói, mốc ghi trên `workScope`); thứ duy nhất mất là việc tự mở danh sách của gói vừa chạm, và một thẻ "đang hỏi R2" khôi phục từ trạng thái đã lưu sẽ là thẻ cũ không có lần hỏi nào chạy.

**Cổng.** Trong `EditorSoundSheet.kt` có hàm `packGate(pack, state, actions, unlock)`. Nó trả `null` khi gói mở hay cổng tắt, trả `onLockedPackClick(pack)` khi cần quảng cáo, trả hàm rỗng khi chưa biết cổng (R-08, không cho miễn phí vì đoán). Mọi đường vào nội dung của gói qua hàm này: (a) chạm dòng gói, (b) chạm một hiệu ứng trong danh sách của gói, (c) "Try again" của danh sách đó. Nhờ vậy hết 24 giờ giữa lúc danh sách đang mở thì lần chạm sau dẫn tới lời mời. Cổng nằm ở giao diện, vì ViewModel không biết trạng thái quảng cáo: ticket sau không gọi thẳng `onPackClick` hay `onEffectPicked` mà bỏ qua `packGate`.

**Quảng cáo.** Tạo `EditorSoundPacks.kt`: `SoundPackUnlock(adRequired, start)` và `rememberSoundPackUnlock(unlocked, onGranted)`, theo `EditorProBrushes.kt`, vị trí `AdPlacement.EDITOR_RW_SOUNDS`, dùng lại `ProBrushDialogGate`; hộp thoại của `:core:ads` mang tiêu đề và lời mời của thẻ ("All effect packs"). `EditorRoute` và `EditorScreen` thêm tham số `soundPackUnlock` với mặc định là bản thật; `EditorScreen` gọi một lần ở mức màn khi có dự án, để thưởng tới sau khi bảng đóng vẫn tới ViewModel; `EditorSheetHost` nhận `packUnlock` (mặc định cổng chưa biết, không có quảng cáo). `:core:ads` giữ phần chờ và ra nền giữa lúc chờ (F-08): không có thưởng thì không gì đổi.

- Người dùng thấy "Watch ad" hai lần: ở thẻ mời, rồi ở hộp thoại của `:core:ads`, như gói cọ (T-023). Quảng cáo chỉ chạy sau lần thứ hai.
- `allow_after_2`: sau hai lần thử liên tiếp không có quảng cáo thì gói mở 24 giờ, `adWatched` là `false`, không ghi sự kiện.
- Đóng hộp thoại trong lúc chờ rồi bấm "Record": quảng cáo hiện lên đưa màn vẽ ra nền, bản ghi dừng ở đó và được giữ (`onBackground`, T-032). Chấp nhận, vì chỉ xảy ra trong vài giây chờ.

**Giao diện.** `EffectPacks` ngay dưới danh sách âm thanh, trên dòng ghi âm và ba nút đáy, đúng thứ tự thiết kế; ẩn khi bảng đang hiện một danh sách hiệu ứng. Dòng gói (`PackRow`): biểu tượng `library_music` 24 dp màu `onSurfaceVariant`, tên `titleSmall` trên dòng mô tả `bodySmall`, rồi khóa 20 dp (đọc "Locked", dùng lại chuỗi `editor_brush_locked`) hay vòng chờ 20 dp khi gói đó đang `CHECKING`. Thẻ mời dùng chung composable `RewardedInvite(title, body, tag, watchTag, onWatch, modifier)` tách từ `ProBrushInvite` (nay chỉ gọi nó). Dòng lỗi dùng chung `LoadError(text, tag, retryTag, onRetry, modifier)` tách từ `EffectsError`. Thẻ và dòng lỗi chỉ hiện khi gói chưa mở, cổng hỏi quảng cáo và không đang ghi âm hay chép âm thanh. Khi chúng hiện, bảng tự cuộn tới (`Modifier.comesIntoSight()`, `BringIntoViewRequester` của `androidx.compose.foundation.relocation`), vì ở khung thấp chúng nằm dưới mép màn. Panel của gói mang tên gói thay cho "Basic effects".

**Khi đang ghi âm (câu hỏi 10, đề xuất đưa vào plan).** Hai dòng gói mờ (alpha 0,38, như nút "Music") và không nhận chạm khi `recording != null` hay `soundBusy`, cả khi gói đã mở. Trước đây chạm gói khóa lúc đang ghi không có phản hồi nào; nay người dùng thấy ngay là phải dừng ghi. Ảnh `sound-recording` ghi lại có hai dòng mờ.

**Chuỗi** (`values`, `values-vi`), tám chuỗi: `editor_packs_title` ("Effect packs", "Gói hiệu ứng"), `editor_pack_cartoon` ("Cartoon", "Hoạt hình"), `editor_pack_cartoon_about` ("24 sounds · boing, pop, swoosh", "24 âm thanh · boing, pop, swoosh"), `editor_pack_ambience` ("Ambience", "Không gian"), `editor_pack_ambience_about` ("16 sounds · rain, city, forest", "16 âm thanh · mưa, phố, rừng"), `editor_packs_invite_title` ("All effect packs", "Mọi gói hiệu ứng"), `editor_packs_invite_body` (chữ thiết kế; "Xem một quảng cáo để dùng mọi gói hiệu ứng trong 24 giờ. Nhạc và giọng ghi âm của bạn vẫn miễn phí."), `editor_packs_error` ("Effect packs could not be loaded.", "Chưa tải được gói hiệu ứng."). Dùng lại `editor_pro_watch` ("Watch ad"), `editor_effects_retry` ("Try again"), `editor_brush_locked` ("Locked"). Số "24", "16" là số âm thanh, không phải phần trăm hay mức.

**Kịch bản emulator.** Không tạo tệp mới. Nối 25 dòng vào cuối `app/src/deviceScenarios/T-024-to-mau.txt` (đang dùng khoảng 153 trong 290 giây, `timeout:` giữ 290). Lúc đó tệp đang ở màn vẽ của một dự án mới (3 khung, chưa có âm thanh). Staging bật mọi vị trí quảng cáo (`StagingRemoteValuesModule`), nên gói có khóa trên máy ảo. Bước:

```text
# T-034: the "Sound" sheet shows "Effect packs" with two packs and no card of its own. Staging turns every placement
# on, so the packs are locked; a tap checks R2 first: until T-055 puts the packs there the line of the error shows,
# afterwards the invite. No ad is started here: "Watch ad" and the reward are checked by hand on a device.
tap id=editor_more
wait id=editor_more_menu 10
scroll id=editor_more_menu 1
wait id=editor_sound 10
tap id=editor_sound
wait id=editor_sheet 10
wait str=editor_packs_title 10
count idp=editor_pack_row_ 2
expect_no id=editor_packs_invite
expect_no id=editor_packs_error
expect id=editor_sound_music
expect id=editor_sound_record
expect id=editor_sound_effects
shot packs-locked
# The rows' tags are built in code (EditorTestTags.packRow): the first is "Cartoon".
tap idp=editor_pack_row_ index=1
wait id=editor_packs_error | id=editor_packs_invite 30
expect_no text="Coming soon"
shot packs-tapped
back
wait id=editor_canvas 10
expect_no id=editor_sheet
```

Ước thêm khoảng 40 tới 70 giây (mở menu và bảng, một lần hỏi R2 tối đa 30 giây, hai ảnh), tệp thành khoảng 195 tới 225 giây, dưới `timeout: 290`. Tổng `timeout:` của tám tệp giữ 1720 giây; lượt chạy thật gần nhất 919 giây, cộng phần thêm vẫn dưới `DEVICE_SCENARIOS_BUDGET` 1600. Đoạn của T-034 nằm cuối tệp, nên lỗi ở đây không che bước nào của T-024, T-026, T-030 (L-026). `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-024-to-mau.txt` qua trên nhánh thử; chưa chạy trên máy ảo (mục 4.1).

Mẫu làm theo: `EditorProBrushes.kt` và `onProBrushesGranted` (T-023), `EffectsPanelBody` và `DefaultSoundEffectLibrary` (T-033).

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundPacks.kt` | `SoundPackUnlock`, `rememberSoundPackUnlock` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/SoundEffectLibrary.kt` | `EffectPack`, `BasicEffect.packId`, `packSet`, `packsFailure` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultSoundEffectLibrary.kt` | Mỗi bộ một `EffectSet` có `Mutex` riêng; `readIndex` dùng chung; hai hàm mới |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/EditorRepository.kt` | `soundPacksUnlockedAt`, `setSoundPacksUnlockedAt` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultEditorRepository.kt` | Khóa `editor_sound_packs_unlocked_at`; hàm đọc mốc dùng chung `unlockedAt` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorUiState.kt` | `Ready.openPack`, `packsUnlocked`, `packOffer`; `PackOffer`, `PackOfferStep` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorViewModel.kt` | Mục 3.1, ViewModel; hằng `EVENT_SOUND_PACK_UNLOCK_REWARDED` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSheets.kt` | Ba hành động mới của `EditorSheetActions`; `packUnlock` của `EditorSheetHost`; `RewardedInvite` tách từ `ProBrushInvite` |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundSheet.kt` | `EffectPacks`, `PackRow`, `packGate`, `LoadError` (tách từ `EffectsError`), `comesIntoSight`; tên gói ở panel; dòng gói mờ khi ghi âm |
| Sửa | `feature/editor/src/main/kotlin/com/vgl/draw/animation/feature/editor/EditorScreen.kt` | Tham số `soundPackUnlock` của `EditorRoute`, `EditorScreen`; nối ba hành động; tag `PACKS_INVITE`, `PACKS_WATCH`, `PACKS_CHECKING`, `PACKS_ERROR`, `PACKS_RETRY`, `packRow(id)`, `packLock(id)` |
| Sửa | `feature/editor/src/main/res/values/strings.xml` | Tám chuỗi của mục 3.1 |
| Sửa | `feature/editor/src/main/res/values-vi/strings.xml` | Bản Việt |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/Fakes.kt` | `FakeEditorRepository`: `packsUnlockedAt`, `packUnlockWrites`, `failPackUnlockWrite`; `FakeSoundEffectLibrary`: `packAnswers`, `packLoads`, `packsProblem`, `packChecks`, `holdCheck()` (trả chốt riêng của lần hỏi sau), `releaseCheck()`, `packBytes`; `bytesOf` chọn theo `packId`; `samplePackEffects` |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundPacksTest.kt` | Unit test ViewModel, 18 test (mục 4) |
| Tạo | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundPacksSheetTest.kt` | Test giao diện Robolectric, 16 test, không chụp ảnh |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorSoundRouteTest.kt` | `soundPackUnlock` giả (`packGate`, `packUnlockedSeen`, `packGrant`, `packStarts`); bốn test của gói |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/data/DefaultSoundEffectLibraryTest.kt` | Bốn test của gói; `servePacks`, `packIndex` |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/DefaultEditorRepositoryTest.kt` | Đọc, ghi, đọc lại mốc |
| Sửa | `feature/editor/src/test/kotlin/com/vgl/draw/animation/feature/editor/EditorScreenScreenshotTest.kt` | Bốn ảnh mới; `soundPackUnlock` giả `adRequired = true` trong `Screen`; tham số `packOffer` của `SoundScreen`, `OnionScreen`, `Screen` |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-locked_light.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-locked_dark.png` | Ảnh chuẩn mới, cùng tên thiết kế |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-locked_small.png` | Khung thấp, bốn âm thanh, thẻ mời |
| Tạo | `feature/editor/src/test/screenshots/EditorScreen_sound-packs-error_light.png` | Tệp chưa có trên R2 |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_sound_light.png` | Ghi lại: thêm mục "Effect packs" (mục 3.5) |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_sound_dark.png` | Như trên |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_sound_small.png` | Như trên |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_sound-recording_light.png` | Như trên, hai dòng gói mờ |
| Sửa | `feature/editor/src/test/screenshots/EditorScreen_sound-mic-blocked_light.png` | Như trên |
| Tạo | `docs/features/editor/design/review/EditorScreen_sound-locked_light_compare.png` | `scripts/design-compare.sh editor` ghi |
| Tạo | `docs/features/editor/design/review/EditorScreen_sound-locked_dark_compare.png` | Như trên |
| Sửa | `docs/features/editor/design/review/EditorScreen_sound_light_compare.png` | Như trên |
| Sửa | `docs/features/editor/design/review/EditorScreen_sound_dark_compare.png` | Như trên |
| Sửa | `docs/features/editor/design/review/summary.md` | Như trên |
| Sửa | `app/src/deviceScenarios/T-024-to-mau.txt` | Nối 25 dòng của mục 3.1 vào cuối tệp, `timeout:` giữ 290; thêm câu của T-034 vào dòng `criterion:` |
| Sửa | `docs/ops/required-assets.txt` | Khối chú thích cho `sounds/cartoon/v1/index.json`, `sounds/ambience/v1/index.json` |

Nơi khác đọc các tệp này: `required-assets.txt` chỉ có `scripts/setup-check.sh` đọc, và nó bỏ phần sau `#`. `docs/features/editor/design/review/summary.md` do `scripts/design-compare/DesignCompare.java` ghi; plan chỉ chạy, không sửa chương trình đó. Ba nơi khác có chữ `summary.md` nói tới một tệp khác cùng tên nên không bị ảnh hưởng: `scripts/device-session.sh` và `.github/workflows/device-session.yml` (thư mục phiên thử), `scripts/tests/run.sh` (dữ liệu tạm của test script). `T-024-to-mau.txt` do `scripts/device-scenario.py` đọc ở `device-session`; tệp vẫn qua `check`. Dòng `criterion:` của tệp thêm câu của T-034, như T-026, T-030. `app/src/deviceScenarios/T-025-hinh-va-chu.txt` (khoảng dòng 121 tới 150) cũng mở bảng "Sound" của dự án mới và đọc `editor_sound_music`, `editor_sound_record`, `editor_sound_effects`, `editor_effects_*`. Bảng cao thêm mục "Effect packs", nhưng trong vùng màn vẽ của emulator CI (320 × 640 dp trừ thanh trạng thái 24 và thanh điều hướng 48 mà `AppNavHost` đệm, còn 320 × 568 dp) ba nút vẫn ở 496 tới 544 dp, hai dòng gói ở 356 tới 480 dp, trọn và không bị khung cuộn cắt (`ciEmulatorWindow_newProject_buttonsAndPacksInWindow`); panel bộ cơ bản ẩn mục gói. Nên tệp đó không cần sửa và không có trong danh sách. Hai tệp chỉ đọc ba nút khi chưa chạm gói (T-025, và T-024 trước lần chạm); sau lần chạm, `T-024-to-mau.txt` chỉ chờ dòng lỗi hay thẻ.

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới; đi chung `feature_editor_enabled`. Bật tắt lời mời bằng `is_show_editor_rw_sounds`.
- Quảng cáo: vị trí `editor_rw_sounds` (rewarded, `allow_after_2`, không qua `ads_interval`), đã có trong spec mục 5 và `AdPlacement` (T-007). Không thêm vị trí, không gọi SDK.
- Sự kiện phân tích: `sound_pack_unlock_rewarded`, không tham số, có trong spec mục 6. Chỉ ghi khi đã xem quảng cáo.
- File R2: `sounds/cartoon/v1/` và `sounds/ambience/v1/`, hợp đồng ở mục 3.1. Chỉ đọc qua `RemoteAssets`. Phiên không cần R2: test dùng bản giả.
- Dữ liệu trên máy: khóa DataStore mới `editor_sound_packs_unlocked_at`, không chuyển dữ liệu cũ. `EffectSource` đã có trong định dạng dự án v1.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `BringIntoViewRequester` thuộc `androidx.compose.foundation` (`androidx.compose.foundation.relocation`), đã có trên classpath biên dịch của `:feature:editor` qua plugin feature; nhánh thử biên dịch và chạy với nó.

### 3.4. Phương án dự phòng

Không có. Phần quảng cáo và kho đã có mẫu trong dự án. `BringIntoViewRequester` (chưa có trong dự án) đã chạy thử bằng `scripts/check.sh` trên nhánh thử và có test (`small_inviteComesIntoSight_buttonsReachable`), nên không cần đường thay (mục 4.1).

### 3.5. Hành vi đã có bị đổi

`python3 scripts/existing-tests.py` cho plan này, trên `558b84d`, với bản plan cuối: 1489 test dùng tên hay tag của các file plan sửa; "Cần xem trước" 43, "Nên xem" 244 (script không đếm test mà plan đã nhắc tên; chạy 2026-12-23 hai lần liền nhau sau lần sửa cuối, cùng số). Số đổi qua các lần chạy (12 và 91 ở bản đầu, 36 và 232, 44 và 246) vì plan nhắc thêm tên chung (`Loading`, `Ready`, `Unavailable`, `Failed`, `onBackground`, `bytesOf`, `onEffectsClick`), còn các test plan đã nêu tên thì rời danh sách. Mọi test editor từng xuất hiện ở hai nhóm qua các lần chạy được nêu dưới đây kèm kết luận.

Lần chạy cuối, "Cần xem trước": cả 43 là test của module khác, chỉ trùng tên chung, không dùng gì plan sửa. Giữ hết:

- `:core:ads` 30: `InListAdsTest` 9, `NativeAdSlotTest` 8, `NativeAdCellTest` 4, `BottomAdBarTest` 3, `NativeFlowStepTest` 3, `NativeEligibleReportTest` 2, `CollapsibleNativeAdTest` 1. Trùng `Loading`, `Unavailable`, `Ready` của trạng thái quảng cáo native.
- `:feature:loading` 7 (`LoadingScreenTest` 6, `LoadingScreenLanguageTest` 1; trùng `Failed`), `:feature:sample` 6 (`SampleScreenTest`; trùng `Ready`). (`LessonsScreenTest.restored_afterLoading_keepsScroll` của `:feature:lessons`, trùng `Loading`, có ở lần chạy trước, nay đã nêu tên ở đây nên rời danh sách; giữ.)

Lần chạy cuối, "Nên xem": 201 test của module khác, chỉ trùng tên chung (`Loading`, `Ready`, `Failed`, `Unavailable`): `:core:ads` 110, `:feature:sample` 17, `:core:lessons` 15, `:feature:lessons` 15, `:feature:loading` 15, `:core:assets` 13, `:feature:projects` 7, `:feature:settings` 3, `:feature:export` 2, `:core:logging` 2, `:core:designsystem` 1, `:app` 1 (`AdGalleryViewModelTest`). Giữ. Phần editor, 43 test:

- `EditorEffectsTest` 20 (trùng `onEffectsClick`, `onEffectPicked`, `Ready`, `Failed`): bộ cơ bản; `onEffectsClick` chỉ khác khi đang hiện danh sách một gói, `onEffectPicked` ghi `packId` mặc định `"basic"`. Giữ.
- `DefaultSoundEffectLibraryTest` 11 (trùng `bytesOf`, `Ready`, `Unavailable`): cả 11 test có sẵn của bộ cơ bản (8 `basicSet_*`, 3 `bytesOf_*`) giữ (mục 3.5, bảng); `bytesOf` chọn bộ theo `packId`, bộ cơ bản như cũ. Giữ.
- `EditorAutosaveTest` 12 (trùng `onBackground`, `Failed`): phần tự lưu, plan không đổi. Giữ.

Các lần chạy trước còn nêu những test editor sau; plan đã nhắc tên nên chúng rời danh sách:

- `EditorSoundRouteTest.effects_unavailable_showsErrorAndRetry_musicStillWorks` (lần chạy 44 và 246): panel lỗi của bộ cơ bản nay vẽ qua `LoadError`, cùng chữ "Sound effects could not be loaded." và cùng tag `EFFECTS_ERROR`, `EFFECTS_RETRY`; "Try again" vẫn tải lại bộ cơ bản vì `openPack` là `null`. Giữ.
- `DefaultEditorRepositoryTest.brushPackUnlockedAt_readError_nullThenRetries` (lần chạy 44 và 246): đọc mốc cọ nay qua hàm chung `unlockedAt(BRUSH_PACK_KEY, "Brush pack")`; vẫn trả `null` rồi thử lại, log vẫn "Brush pack not read: IOException". Giữ.
- `EditorFramesTest.addFrame_insertsAfterCurrent_andOpensIt`, `.deleteOther_keepsOpenFrame`, `EditorLayerUnlockTest.grantWhileNotCollected_unlocksOnReturn`, `EditorProBrushesTest.expiredWhileNotCollected_relocksOnReturn`, `EditorSelectionTest.selectionEnds_withoutChangingPixels`, `.timerSave_whileLifted_writesWhatIsSeen_selectionStays`, `EditorSoundTest.onCleared_whileRecording_cancels`, `.screenLeftWhileCopyingMusic_stillAddsIt` (lần chạy 43 và 252, trùng `EditorViewModel` vì mục 3.1 và mục 6 nêu hàm dựng): chúng dựng `EditorViewModel` thẳng, T-034 không đổi hàm dựng (T-035 thêm `soundPlayer` và tự nối các test có sẵn). Giữ.
- `EditorEffectsSheetTest.back_returnsToSounds_touchTargetIs48dp`, `.ready_showsTheSetInPlaceOfSounds_rowsWithNameAndLength`, `.tenEffects_smallScreen_buttonsStayOnScreen_listScrolls`: panel bộ cơ bản. Khi panel hiện, mục "Effect packs" ẩn, nên chiều cao bảng và vị trí ba nút không đổi; nút quay lại không đổi. Giữ.
- `EditorMoreMenuTest.moreMenu_ciEmulatorWindow_soundRowReachable`, `.moreMenu_sixRows_inDesignOrder_withText`: menu "thêm", plan không sửa. Giữ.
- `EditorScreenScreenshotTest.guides_small`, `.soundEffects_small`: đi qua `Screen(...)` có thêm `packOffer` (mặc định `null`) và `soundPackUnlock` giả; `guides_small` không mở bảng "Sound", `soundEffects_small` hiện panel nên không có mục gói. Hai ảnh qua `verifyRoborazziDebug` với ảnh cũ. Giữ.
- `EditorEffectsSheetTest` 3 (`loading_showsCircle_noRows`, `ready_tapARow_picksThatEffect`, `ready_vietnamese_lengthUsesDecimalComma`), `BasicEffectsFormatTest.decode_sample_readsTenEffectsInOrder`, `EditorScreenScreenshotTest.soundEffects_light`, `.soundEffects_dark`, `.soundEffectsError_light`: bộ cơ bản, hành vi giữ (mục 3.5, bảng). Giữ.
- `EditorSoundTest.background_whileRecording_savesVoice`, `.configurationChange_whileRecording_keepsRecording`, `.effects_click_opensBasicSet_notComingSoon`, `.musicPicked_whileProjectOpens_isAddedOnceReady`: ghi âm, nhạc và "Effects" lần đầu, plan không đổi (`onEffectsClick` chỉ khác khi đang hiện gói). Giữ.
- `EditorToolsTest.pressureWriteFails_keepsValueAndReports`: `SettingNotSaved` của công tắc áp lực; plan chỉ gửi thêm cùng hiệu ứng khi ghi mốc gói lỗi. Giữ.
- `EditorUndoTest` 3 (`strokeWithoutMemoryForUndo_drawnNotUndoable`, `undoFirstStroke_afterFrameLeft_writesClearedCell`, `undoFirstStroke_cellWithoutFile_nothingWritten`): trùng `onBackground`, phần hoàn tác plan không đổi. Giữ.
- `EditorViewModelTest.failedThenRetry_logsOnce`, `.missingProject_failed_retryOpens`, `.retry_flagOffMeanwhile_disabled`, `EditorScreenTest.failed_showsMessageAndRetry`: trạng thái `Failed` của màn, không đổi. Giữ.
- `EditorProBrushesTest` 3 (`grantWhileNotCollected_opensOnReturn`, `granted_unlocksAll_selectsTapped_writesTime`, `oneGrant_opensAllFour`), `DefaultEditorRepositoryTest.brushPackUnlockedAt_readsBackInNewRepository`, `.addSound_otherRepositoryConcurrentWithSaveFrames_keepsClip`, `.pngNotMade_throwsIOException_neverPartBytes`: gói cọ và kho; vòng hẹn giờ và hàm đọc mốc đổi chỗ code, hành vi và log "Brush pack not read" giữ. Giữ.
- `EditorMoreMenuTest.moreMenu_soundRow_callsSoundOpen`, `.moreMenu_unbuiltRows_callComingSoon`, `EditorFrameRateSheetTest.chip_throughViewModel_opensSheet_choiceChangesChip`, `EditorTimelineSelectionTest.title_showsRangeSubtitle`: chỉ trùng `Ready` hay tag menu. Giữ.

Trên nhánh thử cả 1040 test của `:feature:editor` qua, không test có sẵn nào phải sửa. Các hành vi đổi thật:

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Bảng "Sound" chỉ có danh sách âm thanh và ba nút đáy | Thêm mục "Effect packs" ở giữa, bảng cao hơn | `EditorSoundSheetTest.sheet_showsRowsInOrder_andThreeButtons`, `EditorSoundSheetTest.smallScreen_fourRows_buttonsReachable`, `EditorSoundSheetTest.micBlocked_showsCard_andOpenSettingsButton` | Giữ |
| Ảnh năm trạng thái của bảng "Sound" không có gói | Có hai gói với dấu khóa; `sound-recording` có hai dòng mờ | `EditorScreenScreenshotTest.sound_light`, `EditorScreenScreenshotTest.sound_dark`, `EditorScreenScreenshotTest.sound_small`, `EditorScreenScreenshotTest.soundRecording_light`, `EditorScreenScreenshotTest.soundMicBlocked_light` | Ghi lại năm ảnh (mục 3.2, câu hỏi 1) |
| Bộ cơ bản tải theo một `Mutex` chung của kho | Mỗi bộ một `Mutex`, cùng thứ tự tải, cùng chữ log | 11 test có sẵn của `DefaultSoundEffectLibraryTest` (8 `basicSet_*`, 3 `bytesOf_*`) | Giữ |
| "Effects" khi danh sách đang hiện thì không làm gì | Chỉ khi đang hiện bộ cơ bản; đang hiện gói thì chuyển sang bộ cơ bản | `EditorEffectsTest.effectsClick_again_whenFailed_retries_whenReady_doesNothing` | Giữ (bộ cơ bản) |
| `EffectSource` của hiệu ứng luôn là `"basic"` | Lấy từ `effect.packId`, mặc định `"basic"` | `EditorEffectsTest.effectPicked_addsEffectAtOpenFrame_backToSounds` | Giữ |
| `proOpen` có vòng hẹn giờ riêng | Dùng chung `openFor24Hours` | Mọi test của `EditorProBrushesTest` | Giữ |
| Thẻ mời của gói cọ là `ProBrushInvite` | Vẽ qua `RewardedInvite`, cùng số liệu | `EditorProBrushSheetTest.inviteShown_textsAndWatch`, `EditorProBrushSheetTest.watchButton_colors`, ảnh `brush-locked` | Giữ; ảnh không đổi (`verifyRoborazziDebug` qua với ảnh cũ) |
| Dòng lỗi của panel là `EffectsError` | Vẽ qua `LoadError`, cùng chữ và tag | `EditorEffectsSheetTest.failed_showsLineAndTryAgain_musicAndRecordStillWork`, `EditorEffectsSheetTest.failed_tryAgain_textColor`, ảnh `sound-effects-error` | Giữ; ảnh không đổi |

## 4. Kiểm thử

Đồng hồ giả là `FakeEditorRepository.now`. Mọi test của `EditorSoundPacksTest` chạy qua `packTest { ... }`, cuối test dời đồng hồ qua mọi hạn để vòng hẹn giờ dừng (như `proTest` của T-023). Không gọi `advanceUntilIdle()` khi gói đang mở. Test giao diện đặt nội dung một lần rồi đổi trạng thái qua `mutableStateOf` (Robolectric không cho `setContent` hai lần).

Mọi đường tới nội dung của gói: chạm dòng gói, chạm hiệu ứng trong danh sách, "Try again" của danh sách, thưởng. Mọi đường tới lời mời: chạm dòng gói khóa, "Try again" của lỗi, chạm trong danh sách đã hết hạn. Mỗi đường có test dưới đây.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-14, tiêu chí 1 | Compose UI test | `EditorSoundPacksSheetTest.locked_packsWithLocks_textsOfTheDesign`: bốn chữ của thiết kế hiện, không bị cắt, chữ thứ năm hiện; hai node `packLock`; `stateDescription` "Locked"; không có thẻ, không có dòng lỗi; thứ tự âm thanh, gói, nút. Đối chứng: `packsUnlocked = true` thì không còn khóa, không còn "Locked" |
| KB-14, tiêu chí 1 và R-08: cổng bật, chưa biết, tắt, gói mở | Compose UI test | `EditorSoundPacksSheetTest.tap_followsTheGate`: `true` gọi `onLockedPackClick`; `null` không khóa, không gọi gì; `false` không khóa, gọi `onPackClick`; gói mở thì `onPackClick` dù cổng bật; `starts == 0` |
| KB-14, tiêu chí 2 | Compose UI test | `EditorSoundPacksSheetTest.invite_texts_watchStartsOnce`: ba chữ của thẻ; chưa chạm thì `starts == 0`, chạm "Watch ad" thì `starts == 1` |
| KB-14, tiêu chí 2: hỏi R2 trước, rồi mới mời | Unit test | `EditorSoundPacksTest.lockedPack_checksR2First_thenInvites`: chốt `holdCheck()` thì `CHECKING`; mở chốt thì `INVITE`; `packChecks == 1`; chưa tải tệp nào của gói, chưa tải bộ cơ bản |
| Tệp chưa có trên R2: không có đường tới quảng cáo | Unit test | `EditorSoundPacksTest.packsNotOnR2_noInvite_retryInvites`: `MISSING` thì `UNAVAILABLE`, log `warn` có "MISSING"; có tệp rồi chạm lại thì `INVITE` |
| Tệp chưa có trên R2, trên màn | Compose UI test | `EditorSoundPacksSheetTest.packsUnavailable_errorAndRetry_noWatchAd` (dòng lỗi, "Try again" cao ít nhất 48 dp gọi `onLockedPackClick(AMBIENCE)`, không có "Watch ad"); `EditorSoundRouteTest.lockedPack_filesMissing_errorNoAd_retryInvites` (ViewModel thật, `packStarts == 0`, `packUnlockWrites` rỗng) |
| Hai lần chạm chồng nhau | Unit test | `EditorSoundPacksTest.secondPackTappedWhileChecking_lastOneWins`: mỗi lần hỏi một chốt riêng (`holdCheck()` trả về chốt), lần đầu sẽ trả "có", lần sau trả `NETWORK`; mở chốt lần sau trước rồi mới mở chốt lần đầu: vẫn là `UNAVAILABLE` của "Ambience" |
| Bảng đóng giữa lúc hỏi | Unit test | `EditorSoundPacksTest.sheetClosedWhileChecking_offerDropped`: đối chứng `CHECKING` trước khi đóng; sau khi đóng và mở chốt, `packOffer` rỗng; mở lại bảng không có thẻ |
| Đang ghi âm thì không mời | Unit test và Compose UI test | `EditorSoundPacksTest.lockedPack_whileRecording_offersNothing` (`packChecks == 0`; đối chứng: dừng ghi thì mời); `EditorSoundPacksSheetTest.invite_goesWithTheGate_theUnlock_andARecording` (thẻ ẩn khi cổng tắt, chưa biết, gói mở, đang ghi; dòng lỗi ẩn khi đang ghi) |
| Đang ghi âm hay chép âm thanh: dòng gói mờ, không nhận chạm (câu hỏi 10) | Compose UI test | `EditorSoundPacksSheetTest.recordingOrBusy_packRowsDimmedAndOff`: đang ghi thì hai dòng `assertIsNotEnabled`, chạm không gọi gì; `soundBusy` với gói mở cũng vậy; đối chứng: hết ghi thì dòng nhận chạm. `EditorSoundPacksSheetTest.recording_packRowFaded`: điểm ảnh của dòng khi ghi khác khi không ghi (vẽ `decorView`) |
| KB-14, tiêu chí 3 | Unit test | `EditorSoundPacksTest.granted_opensEveryPack24Hours_showsTheOneTapped`: mốc ghi một lần `5_000_000`, danh sách "Ambience" hiện, `packLoads == [AMBIENCE]`, "Cartoon" cũng mở, cọ vẫn khóa, log "Effect packs unlocked, ad watched: true", còn mở 1 ms trước hạn, đóng ở hạn |
| KB-14, tiêu chí 3, trên màn | Compose UI test | `EditorSoundRouteTest.lockedPack_watchAd_opensThePack_addsItsEffect`: khóa, thẻ, "Watch ad" (`packStarts == 1`), thưởng, danh sách, chạm "Honk" thì dự án có hiệu ứng `packId == "cartoon"` |
| Sự kiện chỉ khi xem quảng cáo | Unit test | `EditorSoundPacksTest.event_onlyWhenAdWatched`: `false` mở và ghi mốc nhưng không ghi sự kiện; qua hạn, `true` ghi đúng một `sound_pack_unlock_rewarded` không tham số |
| Thưởng thứ hai khi gói đang mở | Unit test | `EditorSoundPacksTest.grantWhileOpen_noSecondWriteOrEvent` (log "Effect packs already unlocked"; đối chứng: qua hạn thì ghi lần hai) |
| Thưởng tới khi bảng đã đóng | Unit test | `EditorSoundPacksTest.grantAfterSheetClosed_unlocks_opensNothing` |
| Rời màn vẽ trước khi có thưởng | Unit test | `EditorSoundPacksTest.grantAfterScreenLeft_isKept_nextScreenSeesPacksOpen`: ViewModel trong `ViewModelStore`, `onLockedPackClick(CARTOON)`, ngừng thu, `store.clear()`, rồi `onSoundPacksGranted(true)`: `packUnlockWrites == [3000]`, một sự kiện; ViewModel mới trên cùng kho có `packsUnlocked == true`. Đỏ khi lệnh ghi ở `viewModelScope` (đột biến, mục 4.1) |
| App ra nền giữa lúc chờ quảng cáo, không có thưởng | Compose UI test | `EditorSoundRouteTest.packWatch_background_noGrant_nothingChanges` (mẫu `EditorRouteTest.proWatch_background_noGrant_nothingChanges` của T-023): chạm "Cartoon", "Watch ad" (`packStarts == 1`), `moveToState(CREATED)` rồi `RESUMED`, không gọi thưởng: thẻ còn, khóa "Cartoon" còn, không có panel, `packUnlockWrites` rỗng, `unlocked` đưa cho `soundPackUnlock` vẫn `false`. Phần chờ quảng cáo khi ra nền do `:core:ads` giữ (F-08) |
| Đúng gói được nối: `unlocked` là của gói, không phải của cọ | Compose UI test | `EditorSoundRouteTest.soundPackUnlock_getsPacksUnlocked_notBrushes`: `soundPackUnlock` giả ghi lại tham số `unlocked`. Trước thưởng là `false`; `onProBrushesGranted(true)` vẫn `false`; `packGrant(true)` thì `true` |
| `rememberSoundPackUnlock` thật, không có `AdsController` | Compose UI test | `EditorSoundPacksSheetTest.realUnlock_noController_opensWithoutAd`: `adRequired == false`; `start()` gọi `onGranted(false)` một lần. Test này không phân biệt được vị trí, xem bước máy thật |
| Đang hỏi R2 (`CHECKING`) | Compose UI test | `EditorSoundPacksSheetTest.checking_circleOnTheTappedPackOnly`: `packOffer` là "Ambience", `CHECKING`, `mainClock.autoAdvance = false`, dời 500 ms: đúng một `PACKS_CHECKING`, tâm nằm trong khung `packRow("ambience")`; "Ambience" không có dấu khóa, "Cartoon" còn; không có `PACKS_INVITE`. Không chụp ảnh |
| Ghi mốc lỗi | Unit test | `EditorSoundPacksTest.writeFails_staysUnlockedInSession_reports`: gói vẫn mở, `SettingNotSaved`, log `warn` có "IOException" |
| Xem xong mà tệp lỗi: giữ quyền, thử lại được | Unit test | `EditorSoundPacksTest.grantedWithFileMissing_showsRetry_staysUnlocked`: `Failed` nhưng `packsUnlocked`; "Try again" tải lại đúng gói (`packLoads == [CARTOON, CARTOON]`), không tải bộ cơ bản |
| KB-14, tiêu chí 4 | Test có sẵn của `:core:ads`, và kiểm tay ở dòng máy thật bên dưới | Test của feature không mô phỏng được việc đóng quảng cáo. Phần "đóng sớm thì không thưởng" do `RewardedTurnsTest.dismissedBeforeReward_noGrant_anyPolicy` và `AdsControllerMaxRewardedTest.maxClosedBeforeReward_noGrant_reloadsAfterTwoSeconds` giữ. Feature chỉ kiểm: chưa có thưởng thì thẻ còn và `packUnlockWrites` rỗng (`EditorSoundRouteTest.lockedPack_watchAd_opensThePack_addsItsEffect`) |
| KB-14, tiêu chí 5: hết 24 giờ khi đang mở màn | Unit test | `EditorSoundPacksTest.expiresWhileOpen_locksAgain_soundsAlreadyAddedStay`: "Honk" đã thêm còn nguyên, `EffectSource("cartoon", "honk")` |
| KB-14, tiêu chí 5: hết 24 giờ khi danh sách của gói đang mở | Compose UI test và unit test | `EditorSoundPacksSheetTest.packList_titleIsThePack_tapPicks_untilTheEnd` (tiêu đề "Cartoon", dòng gói ẩn sau danh sách; đối chứng: bộ cơ bản vẫn chọn được khi gói khóa); `EditorSoundPacksSheetTest.retryOfPackList_followsTheGate` (mở: `onEffectsRetry`; khóa: `onLockedPackClick`; chưa biết: không gì); `EditorSoundPacksTest.lockedPackFromItsOwnList_backToSounds_offers` |
| Hết hạn khi app ở nền | Unit test | `EditorSoundPacksTest.expiredWhileNotCollected_locksOnReturn` (đối chứng: về sớm 2 ms thì còn mở) |
| KB-14, tiêu chí 6 | Unit test | `EditorSoundPacksTest.effectsAfterPack_showsBasicSet` ("Effects" từ danh sách gói hiện bộ cơ bản; bấm lại không tải lần hai); `DefaultSoundEffectLibraryTest.packLoading_basicSetDoesNotWait` |
| Chạm hai lần khi đang đọc tệp | Unit test | `EditorSoundPacksTest.effectOfPack_secondTapWhileReading_addsOnce`: `holdBytes()`, chạm "boing" hai lần, `releaseBytes()`: thêm một lần, tên "Big boing", `EffectSource("cartoon", "boing")`, đúng byte của gói, không phải của bộ cơ bản |
| Cọ và gói mở riêng | Unit test | `EditorSoundPacksTest.brushesAndPacks_openApart` |
| Tải gói từ thư mục riêng, trùng mã | Unit test | `DefaultSoundEffectLibraryTest.packSet_loadsItsOwnFolder_sameIdKeepsItsOwnBytes` (thứ tự tải, `packId`, byte riêng, log "Effect pack cartoon ready: 2"); `DefaultSoundEffectLibraryTest.packSet_missing_isUnavailable_thenLoads`; `DefaultSoundEffectLibraryTest.packsFailure_needsEveryIndex_loadsNoSound` (thiếu cả hai, thiếu một, chỉ mục sai luật thì `BROKEN`, đủ thì `null` và chỉ hỏi hai chỉ mục) |
| Mốc giữ trên máy | Unit test Robolectric | `DefaultEditorRepositoryTest.soundPacksUnlockedAt_readsBackInNewRepository_apartFromBrushes` (đối chứng: chưa ghi thì `null`; ghi rồi đọc lại ở kho mới; ghi mốc cọ không đổi mốc gói) |
| Số liệu thiết kế | Compose UI test | `EditorSoundPacksSheetTest.invite_matchesDesignNumbers`: dòng 58 dp, rộng 363, tiêu đề tới dòng 8, dòng cách 8, dòng tới thẻ 8, thẻ 106, khóa 20 dp cách mép phải 12 |
| Màu nút trên thẻ | Compose UI test | `EditorSoundPacksSheetTest.watchButton_textColor`: vẽ `decorView`, nền thẻ `primaryContainer`, nền nút `primary`, chữ "Watch ad" gần `onPrimary` (lệch tối đa 12) |
| Khung thấp: thẻ tự vào tầm nhìn, nút đáy tới được | Compose UI test | `EditorSoundPacksSheetTest.small_inviteComesIntoSight_buttonsReachable` (bốn âm thanh, thẻ hiện sau lần chạm: phần thấy được của thẻ cao đúng bằng cả thẻ, 122 dp ở bề rộng 360, tức không bị khung cuộn cắt, nằm giữa đầu bảng và đáy màn; "Music" cuộn tới thì thấy trọn, đáy trong màn, cao 48 dp); `EditorSoundPacksSheetTest.vietnamese_small_inviteNotCut` (`vi`, 360 × 640: chữ lời mời không bị cắt, nút nằm trong thẻ, bên phải dòng chữ dài nhất, cao 48 dp) |
| Cửa sổ của emulator CI: kịch bản đọc được ba nút và hai dòng gói | Compose UI test | `EditorSoundPacksSheetTest.ciEmulatorWindow_newProject_buttonsAndPacksInWindow` (`en-w320dp-h568dp-mdpi`: khung 320 × 640 dp của `EditorMoreMenuTest.moreMenu_ciEmulatorWindow_soundRowReachable` trừ thanh trạng thái 24 dp và thanh điều hướng 48 dp mà `AppNavHost` đệm cho màn vẽ; dự án chưa có âm thanh như dự án mới của kịch bản). Vị trí lấy trước khi khung cuộn cắt (`positionInRoot` và `size`), và phần thấy được (`boundsInRoot`) phải cao bằng cả node. Khi chưa chạm và khi có dòng lỗi: ba nút và hai dòng gói nằm trọn trong cửa sổ, không cuộn. Khi có thẻ: bảng cuộn tới thẻ, thẻ thấy trọn; ba nút khi đó dưới mép (550 tới 598 dp), và không kịch bản nào đọc chúng ở trạng thái này. `uiautomator dump` bỏ node không hiển thị, nên phần nằm dưới mép thì `expect`, `tap` của kịch bản không thấy. Đối chứng (L-030): cùng test với bốn âm thanh thì đỏ (JUnit: "null: editor_sound_music not cut expected:<48.0> but was:<0.0>") |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi`, trạng thái nhiều nội dung nhất | `EditorScreenScreenshotTest.soundLocked_small` (`EditorScreen_sound-locked_small.png`) |
| Trạng thái lỗi | Screenshot test | `EditorScreenScreenshotTest.soundPacksError_light` (`EditorScreen_sound-packs-error_light.png`) |
| Đúng thiết kế (khi có `design/screens/`) | Screenshot test cùng tên với từng ảnh thiết kế, `scripts/design-compare.sh editor` | `EditorScreenScreenshotTest.soundLocked_light` (`EditorScreen_sound-locked_light.png`), `EditorScreenScreenshotTest.soundLocked_dark` (`EditorScreen_sound-locked_dark.png`). Ảnh thiết kế của ticket khác (T-018, T-022 đến T-033, T-035 đến T-041, T-060, T-062): `EditorScreen_brush-locked_dark`, `EditorScreen_brush-locked_light`, `EditorScreen_camera_dark`, `EditorScreen_camera_light`, `EditorScreen_color-picker_dark`, `EditorScreen_color-picker_light`, `EditorScreen_drawing-no-ad_dark`, `EditorScreen_drawing-no-ad_light`, `EditorScreen_drawing_dark`, `EditorScreen_drawing_dark_unfolded`, `EditorScreen_drawing_light`, `EditorScreen_drawing_light_unfolded`, `EditorScreen_frame-rate_dark`, `EditorScreen_frame-rate_light`, `EditorScreen_hold-frame_dark`, `EditorScreen_hold-frame_light`, `EditorScreen_layer-locked_dark`, `EditorScreen_layer-locked_light`, `EditorScreen_layers_dark`, `EditorScreen_layers_light`, `EditorScreen_lesson-step_dark`, `EditorScreen_lesson-step_light`, `EditorScreen_more-menu_dark`, `EditorScreen_more-menu_light`, `EditorScreen_onion-settings_dark`, `EditorScreen_onion-settings_light`, `EditorScreen_playing_dark`, `EditorScreen_playing_light`, `EditorScreen_reference_dark`, `EditorScreen_reference_light`, `EditorScreen_ruler_dark`, `EditorScreen_ruler_light`, `EditorScreen_sound_dark`, `EditorScreen_sound_light`, `EditorScreen_symmetry_dark`, `EditorScreen_symmetry_light`, `EditorScreen_timeline-multiselect_dark`, `EditorScreen_timeline-multiselect_light`, `EditorScreen_tool-brush_dark`, `EditorScreen_tool-brush_light`, `EditorScreen_tool-eraser_dark`, `EditorScreen_tool-eraser_light`, `EditorScreen_tool-fill_dark`, `EditorScreen_tool-fill_light`, `EditorScreen_tool-select_dark`, `EditorScreen_tool-select_light`, `EditorScreen_tool-shape_dark`, `EditorScreen_tool-shape_light`, `EditorScreen_tool-text_dark`, `EditorScreen_tool-text_light`, `EditorScreen_tour_dark`, `EditorScreen_tour_light` |
| Trạng thái ổn định trên bản staging | Kiểm tra thủ công (emulator: `app/src/deviceScenarios/T-024-to-mau.txt`) | Đoạn T-034 ở cuối tệp (mục 3.1): hai gói, không có thẻ hay dòng lỗi tự hiện; chạm "Cartoon" thì có dòng lỗi (trước T-055) hay thẻ (sau T-055) |
| Xem quảng cáo thử, mở 24 giờ, gói thật | Kiểm tra thủ công (máy thật: quảng cáo thật, sau T-055) | Bản staging: chạm "Cartoon", "Watch ad", xem hết: danh sách "Cartoon" hiện, hết khóa. Log có `Rewarded editor_rw_sounds shown` (`RewardedTurns`), không phải `editor_rw_brushes`, rồi `Effect packs unlocked, ad watched: true` (`EditorViewModel.onSoundPacksGranted`) |
| KB-14, tiêu chí 4 trên máy | Kiểm tra thủ công (máy thật: quảng cáo thật, sau T-055) | Xóa dữ liệu app, xem lại từ đầu, đóng quảng cáo trước khi được thưởng: không có dòng `Effect packs unlocked`; đóng rồi mở lại bảng, hai gói vẫn khóa |
| Khóa Remote Config đúng vị trí | Kiểm tra thủ công (máy thật: Remote Config) | Tắt `is_show_editor_rw_sounds` trên Firebase staging (ghi đè được giá trị của `StagingRemoteValuesModule`), mở lại app: hai gói hết khóa, bốn cọ nâng cao vẫn khóa. Đây là bước duy nhất cùng dòng log ở trên bắt được lỗi nối nhầm vị trí |

Ghi ảnh chuẩn: `./gradlew :feature:editor:recordRoborazziDebug :feature:editor:testDebugUnitTest --rerun`, rồi `git status --short -- '*/src/test/screenshots/*'`. Chỉ giữ chín ảnh của mục 3.2; mọi ảnh khác đổi vì nhiễu vẽ thì trả bằng `git checkout -- <ảnh>` (trên nhánh thử, macOS: 14 ảnh khác đổi vì nhiễu, gồm `sound-effects*`, `frame-rate*`, `hold-frame*`, `layers*`, `onion-settings*`; trả hết thì `verifyRoborazziDebug` vẫn qua). Ảnh `brush-locked*` và `sound-effects*` phải qua `verifyRoborazziDebug` với ảnh cũ (mục 7). Sau khi ghi ảnh, chạy `scripts/design-compare.sh editor` để sinh các `_compare.png` và cập nhật `summary.md` của mục 3.2.

**Đột biến.** Phiên chạy năm đột biến sau khi code xanh, mỗi lần một, rồi trả lại bằng `git checkout -- <tệp>` (sửa tạm theo `docs/CLAUDE.md`, mục Khi viết plan: `perl -pi -e`, rồi `git diff --stat`):

1. Bỏ `current.soundBusy ||` trong `onEffectPicked`: `effectOfPack_secondTapWhileReading_addsOnce` đỏ.
2. Bỏ `packOfferJob?.cancel()` đầu `onLockedPackClick` và phép so `it.packOffer == checking`: `secondPackTappedWhileChecking_lastOneWins` đỏ.
3. Cho `packGate` luôn trả `null`: `packList_titleIsThePack_tapPicks_untilTheEnd`, `retryOfPackList_followsTheGate`, `tap_followsTheGate`, `recordingOrBusy_packRowsDimmedAndOff` và hai test của route đỏ.
4. Đổi `workScope.launch` trong `onSoundPacksGranted` thành `viewModelScope.launch`: `grantAfterScreenLeft_isKept_nextScreenSeesPacksOpen` đỏ.
5. Cho `PackRow` luôn `enabled = true`: `recordingOrBusy_packRowsDimmedAndOff` và `recording_packRowFaded` đỏ.

Kết quả trên nhánh thử ở mục 4.1.

**Ngoại lệ viết test trước:** đoạn kịch bản emulator (chạy ở `device-session`), khối chú thích của `required-assets.txt`, chuỗi `values-vi` (trừ những chuỗi test tiếng Việt đọc), vị trí mà `rememberSoundPackUnlock` truyền cho `:core:ads` (feature không dựng được `AdsController` giả, nên nối nhầm vị trí chỉ lộ ở bước máy thật).

### 4.1. Chạy thử

- **Đã chạy thử:** 2026-12-22, nhánh `trial/T-034-goi-hieu-ung` (đã đẩy lên `origin`), tách từ `origin/main` ở `558b84d`. Code của phiên soạn plan trước (RUN-20261221-01) không có trên GitHub nên được dựng lại toàn bộ theo plan này, gồm cả bốn test thêm sau rà soát lần trước, phần ghi mốc trên `workScope` và phần dòng gói mờ khi ghi âm. Máy macOS, JDK của Android Studio.
- **Đỏ trên khung rỗng** (commit `89dd949`: test, bản giả và khung rỗng: kiểu, hàm rỗng, chuỗi, tag, tham số đã nối): `./gradlew :feature:editor:testDebugUnitTest --tests '*EditorSoundPacks*' --tests '*DefaultSoundEffectLibraryTest' --tests '*EditorSoundRouteTest' --tests '*DefaultEditorRepositoryTest'`: 111 test, 40 đỏ, đều là test mới, đúng lý do (thiếu trạng thái, thiếu node, `packUnlockWrites` rỗng, kho trả `OTHER`); test có sẵn của bốn lớp đều qua. Test mới thứ 41, `sheetClosedWhileChecking_offerDropped`, qua trên khung rỗng vì không có thẻ nào: thêm câu đối chứng `CHECKING` trước khi đóng bảng (commit `b45382c`), chạy lại thì đỏ. Hai test thêm sau rà soát độc lập (`packWatch_background_noGrant_nothingChanges`, `ciEmulatorWindow_newProject_buttonsAndPacksInWindow`) chạy trên một worktree tách ở `b45382c`: cả hai đỏ đúng lý do (không có dòng gói để chạm, không có node `editor_pack_row_cartoon`), rồi qua với code; commit `e3099a6`. Sau rà soát lại, hai test của khung thấp và cửa sổ emulator đổi cách đo (commit `94da8d6`), chạy lại trên khung rỗng vẫn đỏ đúng lý do, qua với code. Lần chạy gộp cuối trên khung rỗng `b45382c` với mọi tệp test của nhánh thử (lệnh đỏ ở trên): 113 test, 43 đỏ, đều là test mới. Tổng: 43/43 test mới đỏ trên khung rỗng.
- **Khi có code** (commit `0c55f25`): cùng lệnh, 111 test qua ngay lần đầu. `./gradlew :feature:editor:ktlintCheck :feature:editor:testDebugUnitTest :feature:editor:verifyRoborazziDebug`: 1038 test, 0 lỗi; ktlint báo ba chỗ xuống dòng, đã sửa. `verifyRoborazziDebug` qua với ảnh cũ của `brush-locked*`, `sound-effects*`.
- **Ảnh:** `recordRoborazziDebug ... --rerun`: chín ảnh của mục 3.2 đổi hay mới; 14 ảnh khác đổi vì nhiễu vẽ của macOS, đã trả. Đã mở xem `sound-locked_light` (khớp thiết kế: bảng bắt đầu ở 293 dp, các dòng và thẻ thẳng hàng), `sound-locked_small` (bảng tự cuộn, thẻ trọn trong màn, ba nút đáy cũng hiện), `sound-recording_light` (hai dòng gói mờ như "Music").
- **Số đo** (câu khẳng định của `invite_matchesDesignNumbers`, qua): khung 411 × 891, dòng gói 58 dp, rộng 363, tiêu đề tới dòng 8, dòng cách 8, dòng tới thẻ 8, thẻ 106 dp, khóa 20 dp cách mép phải 12, đúng thiết kế. Khung 360 × 640, bốn âm thanh: thẻ nằm trọn giữa đầu bảng và đáy màn sau khi tự cuộn; "Music" cuộn tới thì đáy trong màn. Vùng màn vẽ của emulator CI, 320 × 568 dp (mdpi), dự án chưa có âm thanh, vị trí chưa cắt: khi chưa chạm và khi có dòng lỗi ba nút ở 496 tới 544 dp; hai dòng gói ở 356 tới 480 dp khi chưa chạm, 272 tới 396 dp khi có dòng lỗi. Khi có thẻ bảng chạm đỉnh vùng và cuộn tới thẻ: thẻ ở 312 tới 534 dp, thấy trọn; ba nút ở 550 tới 598 dp, dưới mép. Đối chứng: bốn âm thanh thì "Music" ở 616 tới 664 dp, phần thấy được cao 0, test đỏ. (Bản đầu của test đo ở 320 × 640 và dùng `boundsInRoot` đã cắt; rà soát lại chỉ ra, đã sửa ở commit `94da8d6`.) Khung thấp 360 × 640 xxhdpi, bốn âm thanh: thẻ 122 dp, thấy trọn.
- **`scripts/design-compare.sh editor`** (commit `badd81b`): `sound-locked_light` lệch 3.1%, `sound-locked_dark` 6.0%; `sound_light` 5.6% (trước 4.1%), `sound_dark` 20.5% (trước 7.0%), vì ảnh thiết kế `sound` không có mục "Effect packs" (câu hỏi 1). Bản tối lệch nhiều hơn bản sáng vì bảng có thêm mục gói nên bắt đầu cao hơn khoảng 100 dp (khoảng 300 px của ảnh xxhdpi): ở vùng đó thiết kế còn là canvas trắng và nền sáng của vùng vẽ, còn screenshot đã là bảng tối, nên gần như mọi điểm ảnh của dải đó lệch; ở bản sáng canvas trắng và bảng sáng gần màu nhau. Ảnh so sánh `sound-locked_light` cho thấy bảng, dòng gói, thẻ và nút trùng thiết kế; phần khác là dải quảng cáo native trên đầu (thiết kế có, screenshot test không vẽ quảng cáo) và thanh công cụ.
- **Đột biến** (năm đột biến của mục 4, chạy lần lượt, trả lại sau mỗi lần): (1) `effectOfPack_secondTapWhileReading_addsOnce` đỏ; (2) `secondPackTappedWhileChecking_lastOneWins` đỏ; (3) trước `e3099a6`, 6 trong 28 test của `EditorSoundPacksSheetTest` và `EditorSoundRouteTest` đỏ: `retryOfPackList_followsTheGate`, `tap_followsTheGate`, `packList_titleIsThePack_tapPicks_untilTheEnd`, `recordingOrBusy_packRowsDimmedAndOff`, `lockedPack_filesMissing_errorNoAd_retryInvites`, `lockedPack_watchAd_opensThePack_addsItsEffect`; (4) `grantAfterScreenLeft_isKept_nextScreenSeesPacksOpen` đỏ; (5) `recordingOrBusy_packRowsDimmedAndOff` và `recording_packRowFaded` đỏ. Sau mỗi lần trả lại, cây làm việc sạch.
- **Kịch bản emulator:** `python3 scripts/device-scenario.py check app/src/deviceScenarios/T-024-to-mau.txt` qua (lần đầu báo `id=editor_pack_row_cartoon` không có trong mã nguồn vì tag dựng trong code; đổi sang `idp=editor_pack_row_ index=1`). Chưa chạy trên máy ảo: máy soạn plan không có emulator CI; `device-session` cuối phiên chạy nó.
- **`scripts/check.sh` cả repo** trên nhánh thử (`94da8d6`, 2026-12-23, macOS): "Test JVM: 4483 test, 0 lỗi. Ảnh screenshot: 243", `:feature:editor` 1040 test, "Cổng chất lượng: QUA" (các lần trước trên `badd81b`: 4481 test, và trên `e3099a6`: 4483 test, cũng qua). Lần chạy đầu dừng ở test script "pr-check: the filter output check fails on a copy reading an undefined output", vì test đó dùng `sed '0,/.../'` chỉ GNU sed hiểu; chạy lại với GNU sed đứng trước trong `PATH` (như máy Linux của CI và phiên cloud) thì mọi test script qua. Lỗi của máy macOS, không do plan; phiên cloud không gặp.
- **`./gradlew :app:assembleStagingRelease`:** không chạy, vì không thêm thư viện hay module.
- **Kiểm cách lấy tệp của mục 3.1** (2026-12-23), theo đúng bước 1 tới 3, trên hai worktree tạm (đã xóa), khóa Gradle chung và giới hạn thời gian:
  - Từ `558b84d` (không task nào chạy trước): bước test lấy cả 19 tệp bằng `git show`, không xung đột; biên dịch được; lệnh đỏ: 113 test, 43 đỏ, đều là test mới (`EditorSoundPacksTest` 18, `EditorSoundPacksSheetTest` 16, `EditorSoundRouteTest` 4, `DefaultSoundEffectLibraryTest` 4, `DefaultEditorRepositoryTest` 1). Bước code áp sạch 9 tệp (7 tệp main, kịch bản, `required-assets.txt`); biên dịch được, cùng lệnh qua hết. Cây `feature/`, `app/`, `docs/ops/` trùng `94da8d6`, ngoài ảnh.
  - Từ `b4e975b` của `trial/stack-20261222` (T-067 rồi T-035 đã áp): bước test xung đột ở 5 tệp (mục 6), giữ cả hai phần; biên dịch báo `EditorSoundPacksTest.kt:61:96 No value passed for parameter 'soundPlayer'.`, thêm `FakeSoundPlayer()` vào `newViewModel()` như mục 6; lệnh đỏ: 120 test, 43 đỏ, đều là test mới (cùng phân bố). Bước code xung đột ở 2 tệp (`EditorViewModel.kt` chỉ ở trường, `T-024-to-mau.txt`), không có xung đột thân rỗng với thân thật; biên dịch được, lệnh đỏ qua hết. Cây `feature/`, `app/`, `docs/ops/` trùng `0d8d241` của nhánh chồng, ngoài ảnh.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (lần đầu gọi vị trí `editor_rw_sounds`), 4 (sự kiện mới `sound_pack_unlock_rewarded`), 8 (hai thư mục mới trên R2). Mức Cao, cần duyệt chéo.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Một module feature, 35 tệp, nhưng đổi giao diện công khai `SoundEffectLibrary`, `EditorRepository`, `EditorSheetActions`, `EditorUiState.Ready`. Ticket ghi S, phần thật cỡ M (câu hỏi 11) |
| B. Độ rõ của yêu cầu | 2 | Tiêu chí rõ; thiết kế không có trạng thái hỏi R2, lỗi, danh sách của gói, dòng gói khi ghi âm (câu hỏi 1 tới 3, 10) |
| C. Khả năng kiểm chứng tự động | 1 | Mọi tiêu chí có test JVM; quảng cáo thật và gói thật cần máy thật, sau T-055 |
| D. Ảnh hưởng chéo | 2 | Sửa các tệp chung của màn vẽ mà T-067 và T-035 cùng đợt cũng sửa (`EditorViewModel.kt`, `Fakes.kt`, có thể `EditorScreen.kt`, `strings.xml`, mục 6) |
| E. Độ mới của kỹ thuật | 2 | Phần quảng cáo và kho lặp mẫu T-023, T-033; nhưng `BringIntoViewRequester` và `bringIntoView` chưa có ở đâu trong dự án (`558b84d`): chưa có trong dự án nhưng phổ biến (API của `androidx.compose.foundation`). Đã chạy thử bằng `scripts/check.sh` trên nhánh thử (mục 4.1) |
| **Tổng** | 9 (tham khảo) | **Mức: Cao** (chạm điểm chặn 1, 4, 8) |

Điểm chặn không chạm: 7 (không sửa `:core:*`), 9 (khóa DataStore mới, không chuyển dữ liệu cũ), 2, 3, 5, 6.

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `docs/ops/required-assets.txt` (chỉ chú thích); `app/src/deviceScenarios/T-024-to-mau.txt` (đoạn mới ở cuối); DataStore dùng chung thêm một khóa có tiền tố `editor_`.
- T-023: `proOpen` và thẻ mời đổi chỗ code, hành vi giữ nguyên. T-033: kho hiệu ứng tách theo bộ, panel lỗi tách thành `LoadError`, hành vi bộ cơ bản giữ nguyên.
- **T-067** (sửa lỗi gói cọ mất mốc khi rời màn, plan `docs/features/editor/plans/T-067-goi-co-mat-moc.md`, nhánh thử `origin/trial/T-067-goi-co-mat-moc`) là lỗi mà câu hỏi 9 của plan này nêu. T-067 chuyển `repository.setBrushPackUnlockedAt(now)` trong `onProBrushesGranted` từ `viewModelScope.launch` sang `workScope.launch` và thêm `holdUnlockWrite`, `releaseUnlockWrite`, `unlockWritesStarted` vào `FakeEditorRepository` trong `Fakes.kt`. T-067 không thêm hàm ghi mốc dùng chung. Plan này không sửa `onProBrushesGranted`; phần gói hiệu ứng tự ghi mốc trên `workScope` và có test riêng (`grantAfterScreenLeft_isKept_nextScreenSeesPacksOpen`).
  - Thứ tự đề xuất: T-067 chạy trước T-034. Hai plan cùng sửa `EditorViewModel.kt` (T-067 chỉ trong `onProBrushesGranted` và KDoc của `workScope`; T-034 ở `proOpen`, `uiState`, phần âm thanh và hằng) và `Fakes.kt` (phần của T-034 nằm ngay sau `setBrushPackUnlockedAt`, cạnh các trường `unlockedAt`, `unlockWrites` mà T-067 sửa). Phiên lấy phần của T-034 theo mục 3.1, bước 1 tới 3 (so SHA trước; commit test áp diff `558b84d` tới đầu nhánh thử cho tệp test, tới `b45382c` cho tệp main; commit code áp diff `b45382c` tới đầu nhánh thử), xung đột thì giữ cả trường của T-067 lẫn khối `packsUnlockedAt` của T-034.
  - T-067 dừng hay chưa chạy: T-034 làm như trên `558b84d`, không phụ thuộc gì của T-067; `onProBrushesGranted` vẫn ghi trên `viewModelScope` như nhánh chính, lỗi gói cọ còn đó tới khi T-067 chạy. Không gộp sửa của T-067 vào T-034.
  - Nếu sau này có hàm ghi mốc dùng chung cho cả hai gói, hàm đó phải chạy trên `workScope`, và test của cả hai plan phải vẫn qua.
- Kịch bản emulator đọc bảng "Sound": `T-024-to-mau.txt` (đoạn mới của T-034) và `T-025-hinh-va-chu.txt` (đoạn T-032, T-033, khoảng dòng 121 tới 150). Bảng cao thêm mục gói, nhưng trong vùng màn vẽ của emulator CI (320 × 568 dp sau khi trừ thanh hệ thống) ba nút và hai dòng gói vẫn nằm trọn khi chưa chạm và khi có dòng lỗi, không cần cuộn (`ciEmulatorWindow_newProject_buttonsAndPacksInWindow`, số đo ở mục 4.1), nên `T-025-hinh-va-chu.txt` không đổi. Khi có thẻ (sau T-055) ba nút xuống dưới mép; không kịch bản nào đọc chúng lúc đó. Task sau thêm bước đọc ba nút sau khi chạm gói thì phải cuộn trước.
- **T-035** (phát thử, cùng đợt) cũng sửa `EditorViewModel.kt`, có thể `EditorScreen.kt`, `EditorUiState.kt`, `strings.xml` và bảng "Sound". Chạy trước T-034 thì phiên áp phần của T-034 theo mục 3.1, bước 2 và 3; xung đột ở trường của `Ready`, tham số của `EditorScreen` hay cuối `strings.xml` thì giữ cả hai phần. T-035 dừng thì T-034 không đổi gì. T-035 và T-041 đọc `sounds` loại `EFFECT` như mọi clip, không cần biết gói; hai ticket đó kiểm phần "vẫn phát, vẫn có trong file xuất" của tiêu chí 5. Nếu T-035 tắt hay ẩn bảng "Sound" khi đang phát thì nó cũng tắt mục "Effect packs" theo, không cần đổi gì ở T-034.
- T-035 (plan ở nhánh `claude/plan-T-035-phat-thu`, nhánh thử `origin/trial/T-035-phat-thu`) thêm tham số `soundPlayer` vào hàm dựng `EditorViewModel` (`FakeSoundPlayer()` trong test). T-035 chạy trước thì phiên của T-034 thêm `FakeSoundPlayer()` vào chỗ dựng `EditorViewModel` trong test mới của T-034, coi là phần nối theo ADR-0029, không phải sửa test cho qua. Chạy thử chồng (nhánh `trial/stack-20261222`, commit `0d8d241`, thứ tự T-067, T-035, T-034, `scripts/check.sh` qua 4557 test) cho thấy chỉ cần nối một chỗ: `EditorSoundPacksTest.newViewModel()`, viết `private fun newViewModel() = EditorViewModel(` trên cùng dòng chữ ký để qua ktlint (`function-signature`); `EditorSoundRouteTest.kt` không cần nối. Đoạn kịch bản của T-035 cũng nối vào `T-024-to-mau.txt` và kết thúc bằng `back` rồi `wait id=editor_toolbar`: app đã dừng phát trước đoạn của T-034, nên đoạn T-034 nối ngay sau nó, không đổi bước nào.
- Xung đột khi T-034 chạy sau T-035 (và T-067): bảy tệp, giữ cả hai phần, phần của T-035, T-067 trước. Tham khảo cách gộp ở `trial/stack-20261222`, commit `0d8d241`. Đã kiểm theo đúng mục 3.1 trên worktree tạm từ `b4e975b` của nhánh đó (T-067 rồi T-035 đã áp; mục 4.1):
  - Ở commit test (bước 2), năm tệp:
    - `EditorUiState.kt`: cuối `Ready`, trường `playback` rồi `openPack`, `packsUnlocked`, `packOffer`.
    - `values/strings.xml` và `values-vi/strings.xml`: cuối tệp, chuỗi phát thử rồi chuỗi gói.
    - `EditorScreenScreenshotTest.kt`: `Screen(...)` có `playback` trước `packOffer`, ở cả tham số lẫn chỗ truyền vào `copy(...)`.
    - `Fakes.kt`: `holdUnlockWrite`, `releaseUnlockWrite` của T-067 rồi khối `packsUnlockedAt` của T-034; phần xung đột cắt mất `}` đóng `releaseUnlockWrite`, phiên phải tự thêm.
  - Ở commit code (bước 3), hai tệp:
    - `EditorViewModel.kt`: một chỗ, trường `playback`, `playJob` của T-035 rồi `packOfferJob`. Các thân hàm của T-034 áp sạch lên khung rỗng.
    - `app/src/deviceScenarios/T-024-to-mau.txt`: dòng `criterion:` là câu T-035 rồi câu T-034 trên một dòng; đoạn T-035 trước đoạn T-034 ở cuối tệp.
  - `docs/features/editor/design/review/summary.md` không áp từ nhánh thử; phiên sinh lại theo dòng dưới.
- Sau khi ghi ảnh chuẩn trên máy của phiên, chạy `scripts/design-compare.sh editor` để sinh các `_compare.png` và `summary.md` của mục 3.2 (không chép từ nhánh thử).
- T-055 (người làm): luật đưa gói lên, đề xuất ghi vào ticket T-055:
  - Đưa mọi tệp âm thanh trước, `index.json` sau cùng. App coi "có chỉ mục" là "gói dùng được" và mời xem quảng cáo.
  - Trước khi đưa `index.json`: mọi tệp nó liệt kê trả `200`, mỗi tệp không quá 1 MiB, cả gói dưới 5 MB.
  - Đưa đủ cả hai gói. Thiếu một gói thì app không mời.
  - "Cartoon" 24 âm, "Ambience" 16 âm, đúng số ghi trên dòng gói. Chỉ mục phải qua `BasicEffectsFormat`.
  - `RemoteAssets` giữ mãi tệp đã tải, nên chỉ mục sai luật thì gói hỏng trên máy đó tới khi có bản đọc `v2/`.
  - Bỏ chú thích hai dòng của `docs/ops/required-assets.txt`.
- Phát hành production trước khi có tệp: để `is_show_editor_rw_sounds` tắt không giấu được gói, vì khi đó chạm gói là mở thẳng và báo lỗi (câu hỏi 2).

## 7. Điều kiện dừng riêng

- Cần sửa `:core:ads`, `:core:assets` hay `AdPlacement` thì dừng.
- Cần đổi hợp đồng R2 của mục 3.1 thì dừng.
- Cần thêm dòng không chú thích vào `docs/ops/required-assets.txt` thì dừng.
- Ảnh `EditorScreen_brush-locked_*` hay `EditorScreen_sound-effects*` không qua `verifyRoborazziDebug` với ảnh cũ thì dừng: phần tách composable đã làm lệch giao diện có sẵn. Ảnh đó chỉ đổi trong `git status` sau lệnh ghi (nhiễu vẽ) mà vẫn qua thì trả lại, không dừng.

## 8. Câu hỏi cho người duyệt

1. **Mục "Effect packs" luôn hiện trong bảng "Sound"?** Spec KB-14 nói mở bảng là thấy, nhưng ảnh thiết kế `sound` không vẽ mục này.
   - Đề xuất của AI: theo spec, luôn hiện. Năm ảnh chuẩn `sound*` ghi lại; ảnh `sound` lệch thiết kế ở chỗ này (`design-compare.sh`: `sound_dark` 20.5%, trước 7.0%).
2. **Tệp của gói chưa có trên R2 thì người dùng thấy gì?** Tới khi T-055 xong, chạm gói chỉ thấy dòng lỗi và "Try again".
   - Đề xuất của AI: giữ như vậy, không mời xem quảng cáo. Không phát hành production trước khi T-055 xong. Phương án khác là giấu cả mục khi chưa có chỉ mục, nhưng trái tiêu chí 1.
   - Rủi ro còn lại: chỉ mục đã giữ trên máy thì app không hỏi R2 nữa, nên vẫn có thể xem xong mà tệp âm thanh không tải được. Người dùng có "Try again" trong 24 giờ.
   - Lựa chọn chặt hơn: tải trước mọi tệp của gói vừa chạm (dưới 5 MB) rồi mới mời. Gói đó khi ấy chắc chắn dùng được sau quảng cáo; đổi lại phải chờ lâu hơn và tốn dữ liệu của cả người không xem. Đề xuất của AI: chưa làm, chỉ kiểm chỉ mục.
3. **Danh sách của gói không có trên thiết kế.**
   - Đề xuất của AI: dùng lại danh sách của "Basic effects" (T-033), tiêu đề là tên gói. Thưởng xong thì mở ngay danh sách của gói vừa chạm.
4. **Giới hạn mỗi hiệu ứng của gói: 10 giây, 1 MiB, như bộ cơ bản?** Âm nền như mưa, thành phố thường dài hơn.
   - Đề xuất của AI: giữ 10 giây cho bản đầu, dùng chung một bộ đọc chỉ mục. Muốn dài hơn thì nói trước khi T-055 chọn tệp.
5. **Kịch bản emulator nối vào `T-024-to-mau.txt`, không tạo tệp mới.** Tệp đó còn chỗ (khoảng 153 trong 290 giây); đoạn mới khoảng 40 tới 70 giây. Tổng `timeout:` giữ 1720 giây, không tăng.
   - Đề xuất của AI: giữ như vậy. Tên tệp thuộc T-024 nhưng đã chứa đoạn của T-026, T-030; thứ tự đặt đoạn T-034 ở cuối để lỗi không che bước trước.
6. **"DataStore riêng của module editor" trong ticket.** T-022 và T-023 giữ khóa của editor trong DataStore dùng chung với tiền tố `editor_`.
   - Đề xuất của AI: làm như T-023, không tạo tệp DataStore thứ hai.
7. **Code thử có trên GitHub chưa?** Đã có: nhánh `trial/T-034-goi-hieu-ung` (mục 3.1, 4.1), dựng lại toàn bộ trên `558b84d` trong phiên có người theo dõi, gồm cả phần còn thiếu của lần trước, `scripts/check.sh` và `design-compare.sh`.
   - Đề xuất của AI: phiên chép code từ nhánh này theo mục 3.1; không xóa nhánh trước khi phiên xong. Còn chưa chạy: kịch bản trên máy ảo (cuối phiên).
8. **Màn thấp, dự án có bốn âm thanh: "Music", "Record", "Effects" bị đẩy xuống dưới mép màn khi mở bảng.** Trước đây chúng hiện ngay. Thiết kế đặt ba nút dưới mục "Effect packs", cả bảng cuộn.
   - Đề xuất của AI: theo thiết kế, giữ cuộn. Phương án khác là ghim ba nút ở đáy bảng, cần sửa thiết kế và mọi ảnh `sound*`.
9. **Gói cọ T-023 mất mốc mở khi rời màn vẽ trước lúc có thưởng.** Người dùng xem hết quảng cáo mà cọ vẫn khóa.
   - Đã tách thành ticket T-067 (plan `T-067-goi-co-mat-moc.md`, đề xuất chạy trước T-034). T-034 không sửa lỗi đó nhưng không mắc lại: mốc gói hiệu ứng ghi trên `workScope`, có test `grantAfterScreenLeft_isKept_nextScreenSeesPacksOpen` và đột biến về `viewModelScope` làm test đỏ. Cách làm chung và khi T-067 dừng ở mục 6.
10. **Chạm gói khóa khi đang ghi âm không có phản hồi.** Quảng cáo sẽ dừng bản ghi nên app không mời.
    - Đề xuất của AI, nay đã nằm trong plan (mục 3.1, Khi đang ghi âm; test `recordingOrBusy_packRowsDimmedAndOff`, `recording_packRowFaded`; ảnh `sound-recording_light` ghi lại): làm mờ và tắt hai dòng gói khi đang ghi âm hay đang chép âm thanh, cùng cách với nút "Music". Người duyệt không đồng ý thì bỏ hai test đó, phần `enabled` của `PackRow` và giữ ảnh `sound-recording` như ghi lại mà không mờ.
11. **Cỡ ticket.** Ticket ghi S, nhưng phạm vi thật là 35 tệp, đổi bốn giao diện công khai, 43 test mới.
    - Đề xuất của AI: đổi cỡ ticket sang M khi duyệt; `token_estimate` đã lấy trung vị cỡ M (16.4M).

**Rà soát độc lập lần trước (2026-12-22, bản draft của phiên RUN-20261221-01):** 0 chặn, 6 nên sửa, 7 ghi chú, chỉ sửa trong plan. Đã sửa: ghi mốc trên `workScope`; test bắt nối nhầm trạng thái và bước máy thật bắt nối nhầm vị trí; nguồn kiểm tiêu chí 4; test trạng thái `CHECKING`; giới hạn 5 MB và luật cho T-055; mô tả đúng việc kiểm R2. Bản này cần một lần rà soát độc lập mới (người điều phối của đợt lo).

**Rà soát độc lập bản này (2026-12-22, `aa58f72`):** 0 chặn, 4 nên sửa, 6 ghi chú. Đã sửa: mục 3.5 theo lần chạy lại `existing-tests.py` (36 và 232); tiêu chí E thành 2, tổng 9; test ra nền giữa lúc chờ quảng cáo (`packWatch_background_noGrant_nothingChanges`); test cửa sổ emulator CI và kết luận về `T-025-hinh-va-chu.txt`, câu `criterion:` của `T-024-to-mau.txt`; lý do bản tối của `design-compare.sh` lệch nhiều hơn; lý do `packOffer` không lưu `SavedStateHandle` (mục 3.1).

## 9. Quyết định duyệt

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt cả đợt 20261222-01 ngày 2026-12-23, trong phiên. AI ghi theo lời Nhật, nguyên văn: "Duyệt.", trả lời câu hỏi của AI: "Anh có duyệt đợt 20261222-01 (T-067, T-035 cỡ L rủi ro cao, T-034 cỡ M, duyệt chéo T-035 và T-034) không, hay muốn em tóm tắt các câu hỏi ở mục 8 của ba plan trước?" Trước câu hỏi đó AI đã nói danh sách để `start: auto`, merge là phiên chạy ngay. Người duyệt không trả lời riêng từng câu ở mục 8 và không yêu cầu đổi gì, nên plan được duyệt như đã viết: mọi câu theo đề xuất của AI, gồm mục "Effect packs" luôn hiện theo spec (câu 1), chỉ kiểm chỉ mục trước khi mời xem quảng cáo và không phát hành production trước khi T-055 xong (câu 2). Ticket đổi sang cỡ M.

## 10. Nhật ký thực hiện

### RUN-20261222-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #138, commit merge `81b2457`, 2026-12-23 07:00 UTC).
- **Nhánh, PR:** `claude/T-034-goi-hieu-ung-am-thanh`, PR #138. Script merge không xóa được nhánh: người xóa tay.
- **Đã làm:**
  - Phiên con làm bước 3 tới 5 trong worktree riêng, lấy code từ nhánh thử `94da8d6` theo mục 3.1: test và khung rỗng `b14d27c`; code, chín ảnh chuẩn, ảnh so sánh, kịch bản, chú thích `required-assets.txt` `fa79532`.
  - Xung đột với T-067, T-035 gộp theo mục 6. Thêm một chỗ ngoài dự kiến: `DefaultSoundEffectLibrary.kt`, vì `ktlintFormat` đã ngắt dòng thân rỗng của `packSet` ở commit test; bỏ thân rỗng, lấy thân thật. Phần T-035 sửa sau rà soát còn nguyên.
  - Chín ảnh của mục 3.2 tự ghi trên Linux; không ảnh nào khác đổi, `brush-locked*` và `sound-effects*` qua với ảnh cũ. `design-compare.sh` trùng số của plan.
  - `device-scenario.py check` trên `T-024-to-mau.txt` qua; giữ `timeout: 290`.
- **Test viết trước:** 43 test mới, 43 đỏ đúng lý do trên khung rỗng. Test JVM mọi module lúc đó: chỉ 43 test này đỏ. Bốn screenshot test mới không so ảnh ở lần đó.
- **Đột biến:** cả năm của mục 4 đều làm đúng các test nêu tên đỏ.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 5 ghi chú, chưa sửa: xem báo cáo phiên, mục Cần người kiểm tra.
- **Kết quả CI:**
  - `scripts/check.sh` trên `fa79532`: "Test JVM: 4560 test, 0 lỗi. Ảnh screenshot: 246", "Cổng chất lượng: QUA".
  - `pr-check` 51267802896 xanh, một vòng.
  - `main-guard`: 51271419668 xanh (guard, ui-test).
- **Lệch so với plan:**
  - Không có tệp ngoài mục 3.2. `EditorSoundPacksTest.newViewModel()` thêm `FakeSoundPlayer()` (mục 6).
  - Tệp test đổi sau commit test: không có, chỉ thêm và ghi lại ảnh chuẩn.
- **Việc còn lại:** T-055 đưa hai gói lên R2 theo luật ở mục 6. Không phát hành production trước đó.
- **Cần người xem:** chín ảnh chuẩn; ba bước máy thật của mục 4, sau T-055.
