---
ticket: T-051
title: Quảng cáo ở màn Bài học
status: done                    # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 5.9M         # trung vị cỡ S của scripts/token-usage.py estimate (15 task)
blocking_points: [ads, core] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer: Nhật               # người duyệt
cross_reviewer: Nhật         # bắt buộc khi risk_level là high
approved_at: 2026-12-31
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-051: QUẢNG CÁO Ở MÀN BÀI HỌC

## 1. Tóm tắt

Đặt hai vị trí đã khai báo (T-007) vào trạng thái danh sách của màn Bài học: ô `lessons_grid` sau mỗi 4 thẻ bài, không đếm tiêu đề nhóm, và thanh đáy `lessons_bottom`. Làm theo mẫu của danh sách dự án (T-010). Lưới bài học có tiêu đề nhóm, nên feature tự chèn ô theo vị trí mà `:core:ads` cho, không sửa cơ chế của `:core:ads`. Code thử đã chạy; kiểm chứng bằng test giao diện đo vị trí, unit test và ảnh chuẩn.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/lessons/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-9 | Thanh đáy bật thì nằm ngay trên thanh điều hướng ở trạng thái danh sách, không che thẻ nào (cuộn được tới thẻ cuối) | Như danh sách dự án: thanh nổi trên phần cuối của lưới, lưới chừa chỗ ở cuối để thẻ cuối cuộn lên trên thanh. Màn thấp dưới 360 dp thì không có thanh (câu hỏi 1) |
| KB-9 | Ô trong lưới sau mỗi 4 thẻ, tách bạch với thẻ bài | Đếm theo thứ tự thẻ đang hiện, bỏ qua tiêu đề nhóm; lọc thì đếm lại (spec câu hỏi 11). Không có ô sau thẻ cuối cùng, như luật chung của `:core:ads` |
| KB-9 | Vị trí tắt từ xa thì không để khoảng trống | Khóa tắt thì không có ô, không chừa chỗ. Khóa bật mà hết quảng cáo thì ô giữ khung chờ để thẻ không nhảy (câu hỏi 2) |
| KB-9 | Trạng thái đang tải, lỗi không có quảng cáo | Hai vị trí chỉ dựng trong nhánh `Ready` |

Tiêu chí về màn Hoàn thành bài học của KB-9 (`lesson_done_native`) thuộc T-053.

Thiết kế tham chiếu: `features/lessons/design/README.md`, ảnh `LessonsScreen_list_*`, `LessonsScreen_opening_*`, `LessonsScreen_open-failed_*` (có thanh đáy). Thiết kế không vẽ ô trong lưới.

ADR liên quan: ADR-0001 (feature chỉ phụ thuộc core), ADR-0020 (thiết kế), ADR-0045 (quảng cáo).

## 3. Giải pháp

### 3.1. Cách làm

**Chèn ô vào lưới có tiêu đề nhóm.** `itemsWithInListAds` đếm mọi mục và mỗi mục chiếm một ô, nên không dùng được cho lưới chia nhóm. Gọi hàm này riêng cho từng nhóm thì nhịp 4 thẻ đếm lại ở mỗi nhóm và khóa của ô bị trùng. `:core:ads` có sẵn lối cho trường hợp này: `InListAds.positions(số mục)` dành cho feature tự đặt quảng cáo, và `NativeAdCell` vẽ một ô lấy từ pool. Feature hỏi vị trí theo **số thẻ**, rồi tự dựng danh sách gồm tiêu đề, thẻ và ô. Không sửa cơ chế của `:core:ads`, vì phần đó thuộc dự án mẫu (`docs/ops/to-app.md`, mục 2).

**`AdPlacement.LESSONS_GRID`** (tệp riêng của app trong `:core:ads`) thêm `keepSpaceWhenPoolEmpty = true`, vẫn trên một dòng (câu hỏi 2). `docs/remote-config-keys.md` không đổi, vì thuộc tính không sinh khóa.

**Tệp mới `LessonsAds.kt`:**

- `internal sealed interface LessonsGridEntry`: `Header(section)`, `Card(card)`, `Ad(slot)`; khóa `header_<id>`, `lesson_<id>` như hiện nay, và `ad_<slot>`;
- hàm thuần dựng danh sách:

```kotlin
internal fun lessonsGridEntries(sections: List<LessonSectionUi>, adPositions: List<Int>): List<LessonsGridEntry> =
    buildList {
        val ads = adPositions.toSet()
        var place = 0
        var slot = 0
        sections.forEach { section ->
            add(LessonsGridEntry.Header(section))
            section.cards.forEach { card ->
                add(LessonsGridEntry.Card(card))
                place++
                if (place in ads) {
                    add(LessonsGridEntry.Ad(slot++))
                    place++
                }
            }
        }
    }
```

- `interface LessonsAdSlots`: `BottomBar(content: @Composable (PaddingValues) -> Unit)` và `rememberGridAds(): LessonsGridAds`;
- `interface LessonsGridAds`: `positions(cardCount): List<Int>` và `Cell(modifier)`;
- `object DefaultLessonsAdSlots`: `BottomAdBarScaffold(AdPlacement.LESSONS_BOTTOM, ...)`; `rememberInListAds(AdPlacement.LESSONS_GRID)` cho vị trí. `Cell` là `NativeAdCell(AdPlacement.LESSONS_GRID, cardHeight = LESSONS_GRID_AD_HEIGHT)` trong một `Box` cao đúng 228 dp, vì `NativeAdCell` cao 0 ở khung hình đầu;
- `internal val LESSONS_GRID_AD_HEIGHT = 228.dp`, như lưới dự án: media đo được 122 dp ở mọi bề rộng đã thử, sàn là 120 dp;
- `fun lessonsInContentAds() = listOf(AdPlacement.LESSONS_GRID)`: danh sách cho `InContentAds` (MC-13).

**`LessonsGrid.kt`:** nhận `ads: LessonsGridAds`, `bottomPadding: Dp`, `selectedGroup`, `place: LessonsGridPlace`. Một lời gọi `items(entries, key, span, contentType)` thay cho vòng lặp từng nhóm; tiêu đề có `span` hết hàng. Ô quảng cáo gọi `ads.Cell` với thẻ kiểm thử `LessonsTestTags.gridAd(slot)`, là `"lessons_grid_ad_$slot"`. Lề dưới của lưới cộng thêm `bottomPadding`.

**`LessonsGridPlace.kt`: giữ vị trí cuộn khi màn dựng lại.** Lưới lưu vị trí bằng số thứ tự, tính cả ô quảng cáo. Khi xoay máy hay từ màn vẽ quay về, khung hình đầu chưa biết quảng cáo có được phép không nên chưa có ô nào. Lề của thanh đáy còn đến muộn hơn ô. Ba lỗi xảy ra, đều tái hiện được bằng test (mục 4.1):

- cùng số thứ tự đó trỏ vào thẻ ở dưới, nên danh sách trôi xuống mỗi lần;
- các thẻ chia hàng khác, nên thẻ đang đứng đầu hàng có thể thành thẻ thứ hai của hàng. Lưới khi đó nhận thẻ đứng trước làm mốc và lùi một hàng khi quảng cáo đến;
- ở cuối danh sách, lưới bị kẹp lùi tới 122 dp vì chưa có lề của thanh đáy.

Cách sửa: `LessonsGridPlace` nhớ chỗ người dùng để danh sách, gồm nhóm đang lọc, khóa của mục đầu, độ lệch cuộn, và khóa của mục đầu không phải quảng cáo. `LessonsScreen` giữ nó bằng `rememberSaveable`, đặt ngoài mọi nhánh như `gridState`. `KeepLessonsGridPlace(state, entries, columns, end, group, place)`, với `end` là lề dưới của lưới:

- **Chỉ ghi lại khi vị trí đổi mà lưới không dàn lại**, tức là khi người dùng cuộn. Vị trí đầu tiên sau mỗi lần danh sách mục, số cột hay lề dưới đổi là do lưới tự chọn nên không ghi. Lần đầu mở màn (chưa có chỗ nào được nhớ) thì ghi.
- **Áp lại mỗi khi danh sách mục, số cột hay lề dưới đổi**, bằng `requestScrollToItem` ngay trong lúc dựng giao diện, nên không có khung hình nào vẽ sai chỗ vì lần áp lại này. Ô quảng cáo và thanh đáy đến chậm bao lâu cũng được, miễn người dùng chưa cuộn.
- Người dùng đã cuộn thì chỗ mới là chỗ được nhớ, nên quảng cáo đến không kéo về chỗ cũ. Đang cuộn dở thì không áp, lưới tự bám theo mục đầu.
- Mục đầu là ô quảng cáo mà ô chưa có thì dùng mục không phải quảng cáo kế tiếp, độ lệch 0.
- Đổi nhóm lọc thì về đầu danh sách, như hiện nay.

Code thử của phần này nằm ở nhánh `trial/T-051-quang-cao-bai-hoc` (mục 4.1).

**`LessonsScreen.kt`:**

- Tham số mới cuối cùng `adSlots: LessonsAdSlots = DefaultLessonsAdSlots`; `LessonsRoute`, `AppNavHost` không đổi.
- Gốc màn bọc `InContentAds(lessonsInContentAds())`.
- Nhánh `Ready` gọi `adSlots.rememberGridAds()` rồi dựng lưới trong `adSlots.BottomBar`. Ở trong thanh, lưới dùng `Modifier.fillMaxSize()`; ở cửa sổ thấp thì giữ `Modifier.weight(1f)`. Rời trạng thái `Ready` thì quảng cáo của lưới bị hủy.
- Cửa sổ thấp (`low`, dưới 360 dp) thì dựng lưới không có thanh đáy (câu hỏi 1). `gridState` đã ở ngoài mọi nhánh nên vị trí cuộn còn khi xoay máy.
- Thẻ, tiêu đề, ảnh nhỏ, hộp thoại mở bài không đổi. KDoc bỏ câu nhắc T-051.

Không đổi ViewModel, chữ, `:app`. Log và số liệu quảng cáo do `:core:ads` ghi.

Thanh đáy cao 106 dp theo `:core:ads`, cao hơn khung trên thiết kế, như ở danh sách dự án; đây là khác biệt đã biết khi so ảnh.

Thông báo "Coming soon" của vỏ app (khi cờ màn vẽ tắt) hiện ngay trên thanh điều hướng, nên che thanh quảng cáo vài giây. Chấp nhận, vì chỉ gặp khi màn vẽ bị tắt từ xa.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `core/ads/src/main/kotlin/com/vgl/draw/animation/core/ads/AdPlacement.kt` | `LESSONS_GRID` thêm `keepSpaceWhenPoolEmpty = true`, một câu KDoc |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsAds.kt` | Khe quảng cáo, mục của lưới, danh sách vị trí trong nội dung |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsGrid.kt` | Danh sách phẳng có ô quảng cáo, lề dưới |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsGridPlace.kt` | Giữ vị trí cuộn |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsScreen.kt` | `adSlots`, `InContentAds`, thanh đáy, `gridPlace`, tag `gridAd` |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/FakeLessonsAdSlots.kt` | Khe giả vẽ `NativeAdCard` |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsAdsTest.kt` | Test vị trí, chiều cao, trạng thái |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsGridPlaceTest.kt` | Test giữ vị trí cuộn |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsScreenScreenshotTest.kt` | Khung truyền khe giả; sửa câu KDoc còn nói thanh đáy là của T-051 |
| Sửa | `feature/lessons/src/test/screenshots/LessonsScreen_list_light.png` | Ghi lại: có thanh đáy |
| Sửa | `feature/lessons/src/test/screenshots/LessonsScreen_list_dark.png` | Ghi lại: có thanh đáy |
| Sửa | `feature/lessons/src/test/screenshots/LessonsScreen_list_small.png` | Ghi lại: có thanh đáy |
| Sửa | `feature/lessons/src/test/screenshots/LessonsScreen_list_light_unfolded.png` | Ghi lại: có ô trong lưới và thanh đáy |
| Sửa | `feature/lessons/src/test/screenshots/LessonsScreen_opening_light.png` | Ghi lại: thanh đáy dưới lớp nền tối |
| Sửa | `feature/lessons/src/test/screenshots/LessonsScreen_opening_dark.png` | Ghi lại: thanh đáy dưới lớp nền tối |
| Sửa | `feature/lessons/src/test/screenshots/LessonsScreen_open-failed_light.png` | Ghi lại: thanh đáy dưới lớp nền tối |
| Sửa | `feature/lessons/src/test/screenshots/LessonsScreen_open-failed_dark.png` | Ghi lại: thanh đáy dưới lớp nền tối |
| Sửa | `feature/lessons/src/test/screenshots/LessonsScreen_open-failed_small.png` | Ghi lại: thanh đáy dưới lớp nền tối |
| Tạo | `feature/lessons/src/test/screenshots/LessonsScreen_listGridAd_small.png` | Ảnh mới: khung thấp, cuộn tới ô quảng cáo đầu |
| Sửa | `docs/features/lessons/design/review/summary.md` | `scripts/design-compare.sh lessons` sinh |
| Sửa | `docs/features/lessons/design/review/LessonsScreen_list_light_compare.png` | Ảnh so sánh, script sinh |
| Sửa | `docs/features/lessons/design/review/LessonsScreen_list_dark_compare.png` | Ảnh so sánh, script sinh |
| Sửa | `docs/features/lessons/design/review/LessonsScreen_opening_light_compare.png` | Ảnh so sánh, script sinh |
| Sửa | `docs/features/lessons/design/review/LessonsScreen_opening_dark_compare.png` | Ảnh so sánh, script sinh |
| Sửa | `docs/features/lessons/design/review/LessonsScreen_open-failed_light_compare.png` | Ảnh so sánh, script sinh |
| Sửa | `docs/features/lessons/design/review/LessonsScreen_open-failed_dark_compare.png` | Ảnh so sánh, script sinh |

`LessonsScreen_list_landscape.png`, `_loading_*`, `_error_*` không đổi: các trạng thái này không có quảng cáo. Các file khác chỉ nhắc tên `summary.md` (`.github/workflows/device-session.yml`, `scripts/design-compare/DesignCompare.java`, `scripts/device-session.sh`, `scripts/tests/run.sh`) không bị ảnh hưởng: plan chỉ đổi số đo trong bản của `lessons`.

Nơi đọc `AdPlacement.kt`: `scripts/ads-plan.py`, `scripts/status.py`, `scripts/release.sh` đọc khai báo một dòng, nên giữ một dòng. `scripts/tests/run.sh` có nhắc tệp này nhưng không kiểm thuộc tính đang thêm, nên không bị ảnh hưởng (đã chạy với code thử).

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có cờ mới. Màn vẫn sau `feature_lessons_enabled`, đang tắt trên staging (T-054).
- Quảng cáo: `lessons_grid`, `lessons_bottom`, đã có trong spec mục 5 và `AdPlacement`; mặc định tắt. Không thêm vị trí hay khóa.
- Sự kiện phân tích: Không chạm.
- File R2: Không chạm.
- **Quyền truy cập:** Không thêm.
- **Thư viện và SDK:** Không thêm. `:core:ads` đã có trong plugin `template.android.feature`.

### 3.4. Phương án dự phòng

Không có. Code thử đã chạy (mục 4.1).

### 3.5. Hành vi đã có bị đổi

Test JVM không có `AdsController`, nên khe mặc định không vẽ quảng cáo và không chừa chỗ: mọi test có sẵn dựng màn với khe mặc định thấy bố cục như cũ.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Lưới chèn tiêu đề và thẻ theo từng nhóm | Một danh sách phẳng, khóa của tiêu đề và thẻ như cũ; có thêm phần giữ vị trí cuộn | `LessonsScreenTest.small_oneRowVisible`, `LessonsScreenTest.columns_followWidth`, `LessonsScreenTest.restored_afterLoading_keepsScroll`, `LessonsScreenTest.cardClick_reportsLesson`, `LessonsScreenTest.low_titleAndFiltersShareRow` | Giữ, đã chạy và qua với code thử |
| Ảnh danh sách và hộp thoại mở bài không có quảng cáo (plan T-050, T-052) | Có thanh đáy giả, thêm ô trong lưới ở khung gập | `LessonsScreenScreenshotTest.list_light`, `list_dark`, `list_small`, `list_light_unfolded`, `opening_light`, `opening_dark`, `openFailed_light`, `openFailed_dark`, `openFailed_small` | Ghi lại chín ảnh của mục 3.2 |
| Ảnh xoay ngang | Không đổi, vì màn thấp không có thanh và ô đầu nằm dưới phần nhìn thấy | `LessonsScreenScreenshotTest.list_landscape` | Giữ |
| `LESSONS_GRID` biến mất khỏi lưới khi pool cạn | Giữ khung chờ | `FrameloopPlacementsTest.grids_nativeEvery`, `AdPlacementTest.keepSpaceWhenPoolEmpty_onlyPooledFormats` (không câu nào kiểm giá trị của `LESSONS_GRID`) | Giữ; câu mới ở `LessonsAdsTest.placements_matchSpec` |

`scripts/existing-tests.py` (2026-12-28): 1110 test dùng tên hay tag của các file này. 12 test ở "Cần xem trước" đều của `:core:ads` và chỉ khớp vì tên `AdPlacement`, `AdFormat`; plan chỉ đổi dòng `LESSONS_GRID`, nên giữ. Nhóm "Nên xem" (408 test) khớp cùng các tên đó; không đọc từng test, mà dựa vào lượt `scripts/check.sh` của code thử (mục 4.1).

## 4. Kiểm thử

`LessonsAdsTest` dựng `LessonsScreen` với `FakeLessonsAdSlots` trong cửa sổ `en-w900dp-h3000dp-xxhdpi`, màn đặt trong một `Box` có kích thước do test chọn, để cả 18 thẻ và 4 ô cùng có trong cây. Dữ liệu là `readyState()` có sẵn: nhóm 5, 4, 5, 4 bài. Khe giả tính vị trí bằng `inListAdPositions` công khai, cùng phép tính mà `InListAds.positions` dùng; `lessonsGridEntries` là code thật.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-9: sau mỗi 4 thẻ, không đếm tiêu đề | Unit test | `LessonsAdsTest.entries_headersNotCounted`: hai nhóm 2 và 1 thẻ, vị trí `[2]`: H, thẻ, thẻ, ô, H, thẻ (ô đứng trước tiêu đề kế); một nhóm 9 thẻ, vị trí `[4, 9]`: hai ô, sau thẻ 4 và thẻ 8; vị trí rỗng thì không có ô; mọi khóa khác nhau |
| KB-9: ô ở đúng chỗ trong lưới | Compose UI test | `LessonsAdsTest.gridAd_afterEveryFourthCard_headersNotCounted`: ở 411 dp (2 cột) và 577 dp (3 cột), thứ tự đọc của 22 ô có quảng cáo ở chỗ 4, 9, 14, 19; tiêu đề nhóm vẫn rộng hết hàng |
| KB-1, KB-3: xoay máy, quay lại từ màn vẽ thì danh sách không trôi | Compose UI test | `LessonsGridPlaceTest.builtAgain_everyRow_twoColumns`, `builtAgain_everyRow_threeColumns`: `StateRestorationTester`, ô quảng cáo giả hiện sau hai khung hình, thanh đáy giả sau bốn; cuộn tới lần lượt cả 26 mục, mỗi chỗ dựng lại hai lần: mục đầu và độ lệch y nguyên. `builtAgain_partOfARowOff_twoColumns`, `_threeColumns`: như trên, cuộn thêm 205 dp để độ lệch lớn hơn một hàng thẻ |
| Ở cuối danh sách, thanh đáy đến muộn hay mất rồi có lại | Compose UI test | `LessonsGridPlaceTest.builtAgain_atTheEnd_barOnly`, `barGoesAndComesBack_atTheEnd_samePlace` |
| KB-1: đang lọc một nhóm rồi dựng lại | Compose UI test | `LessonsGridPlaceTest.builtAgain_filteredGroup_keepsPlace` |
| Ô quảng cáo đang đứng đầu thì tắt, rồi bật lại | Compose UI test | `LessonsGridPlaceTest.adCellFirst_goesAndComesBack` |
| Quảng cáo đến khi đang kéo hay danh sách còn trôi | Compose UI test | `LessonsGridPlaceTest.adsComeDuringADrag_dragGoesOn`, `adsComeDuringAFling_flingGoesOn` |
| Thẻ đổi trạng thái sau khi học xong bài | Compose UI test | `LessonsGridPlaceTest.cardChanges_samePlace` |
| Người dùng cuộn trước khi quảng cáo đến | Compose UI test | `LessonsGridPlaceTest.scrolledBeforeTheAds_notPulledBack` |
| Đổi số cột rồi đổi lại (gập, mở máy) | Compose UI test | `LessonsGridPlaceTest.columnsChangeAndBack_samePlace` ở cả 26 mục |
| Lọc nhóm vẫn về đầu danh sách | Compose UI test | `LessonsGridPlaceTest.filter_startsAtTheTop`: cuộn giữa danh sách, chọn "Characters", rồi "All" |
| KB-9: lọc thì đếm lại, nhóm 4 bài không có ô | Compose UI test | `LessonsAdsTest.gridAd_countsTheFilteredList`: "Basics" (5 bài) có một ô ở chỗ 4; "Motion" (4 bài) không có ô nào |
| Media của thẻ quảng cáo ít nhất 120 dp | Compose UI test | `LessonsAdsTest.gridAd_mediaFloor` ở bề rộng 360, 411, 504, 577 dp (số đo thử: 122 dp ở cả bốn); đối chứng: cùng thẻ cao bằng thẻ bài thì media dưới 120 dp |
| KB-9: thanh đáy chỉ ở trạng thái danh sách, thẻ cuối cuộn lên trên thanh | Compose UI test | `LessonsAdsTest.bottomBar_onlyInList_lastCardAbove` ở 360 × 488 dp (chỗ mà vỏ app để lại ở khung 360 × 640): đang ở danh sách có một thanh; cuộn hết thì đáy thẻ "Fireworks" không thấp hơn đỉnh thanh; `Loading`, `Error`, `Starting` không có thanh, không có ô |
| KB-1: màn thấp 360 × 640 vẫn thấy một hàng thẻ | Compose UI test | Cùng test: trước khi cuộn, đáy hàng thẻ đầu ở trên đỉnh thanh (số đo thử: 317 và 366 dp) |
| Xoay ngang: không có thanh, vị trí cuộn còn | Compose UI test | `LessonsAdsTest.low_noBottomBar_scrollKept`: 411 × 700 cuộn tới "Rain" rồi đổi sang 640 × 232: không có thanh, mục đầu đang thấy lệch tối đa 2; đối chứng: trước khi đổi có một thanh. `bottomBar_fromHeight360`: 360 × 359 không có thanh, 360 × 360 có một thanh |
| KB-9: vị trí tắt thì không để khoảng trống | Compose UI test | `LessonsAdsTest.placementsOff_nothingKept`: khe mặc định không có `AdsController`: không có ô, cuộn hết thì thẻ cuối cách đáy lưới đúng 16 dp; đối chứng: với khe giả thì cách 138 dp (16 + 122). Khóa tắt giữa chừng: `InListAds.positions` trả rỗng, đã có `InListAdsTest.loadedSlots_destroyedWhenEveryBecomesNull_andLoadAgainWhenBack` |
| Khai báo vị trí, MC-13 | Unit test | `LessonsAdsTest.placements_matchSpec`: `LESSONS_GRID` là `NATIVE_IN_COLLECTION`, N là 4, `keepSpaceWhenPoolEmpty` là đúng (câu đỏ trước); `LESSONS_BOTTOM` là `NATIVE_SMALL`; `lessonsInContentAds()` đúng một phần tử `LESSONS_GRID` |
| Pool hết quảng cáo thì ô giữ khung chờ | Test có sẵn | `InListAdsTest.grid_inCollection_keepSpace_keepsStaticPlaceholder`; plan chỉ khai báo thuộc tính |
| Đúng thiết kế | Screenshot test, ảnh so sánh `scripts/design-compare.sh lessons` | `LessonsScreen_list_light`, `LessonsScreen_list_dark`, `LessonsScreen_opening_light`, `LessonsScreen_opening_dark`, `LessonsScreen_open-failed_light`, `LessonsScreen_open-failed_dark` |
| Ảnh thiết kế của ticket khác (T-050): `LessonsScreen_loading_light`, `LessonsScreen_loading_dark`, `LessonsScreen_error_light`, `LessonsScreen_error_dark` | Screenshot test | Đã có, không đổi |
| Màn thấp, máy gập, ô trong lưới | Screenshot test | `LessonsScreen_list_small.png`, `LessonsScreen_listGridAd_small.png` (khung `w360dp-h640dp-xxhdpi`), `LessonsScreen_list_light_unfolded.png` (khung `w673dp-h841dp-xxhdpi`) |
| Quảng cáo thật trên màn Bài học | Kiểm tra thủ công (máy thật: quảng cáo thật) | Sau T-054 (cờ Bài học bật trên staging): bật `is_show_lessons_grid`, `is_show_lessons_bottom`, mở "Lessons", cuộn hết danh sách, lọc từng nhóm, xoay máy, mở một bài rồi quay lại, tắt khóa khi màn đang mở |

Ảnh thiết kế của ticket khác (T-053): `LessonDoneScreen_default_light`, `LessonDoneScreen_default_dark`, `LessonDoneScreen_last-lesson_light`, `LessonDoneScreen_last-lesson_dark`.

Không có kịch bản emulator: màn Bài học đang tắt trên staging.

**Ngoại lệ viết test trước:** Không có.

### 4.1. Chạy thử

- **Đã chạy thử:** 2026-12-28, phiên cloud, code và test tạm của cả plan (không commit) trên `origin/main` `f0e4dd7`. Chưa viết: `entries_headersNotCounted`, `placements_matchSpec` (hai câu của nó đang nằm trong test khác), ảnh `LessonsScreen_listGridAd_small`, câu "tiêu đề rộng hết hàng", câu "đáy hàng thẻ đầu ở trên đỉnh thanh" và đối chứng của `gridAd_mediaFloor`.
- **Lệnh:** `./gradlew :feature:lessons:recordRoborazziDebug :feature:lessons:testDebugUnitTest`, rồi `scripts/check.sh`.
- **Kết quả:**
  - `scripts/check.sh`: "Test JVM: 5029 test, 0 lỗi. Ảnh screenshot: 278", "Cổng chất lượng: QUA". Mọi test có sẵn qua mà không sửa;
  - ô quảng cáo đứng sau thẻ 4, 8, 12, 16 ở cả hai và ba cột; "Basics" một ô, "Motion" không có ô;
  - media của thẻ quảng cáo 122 dp ở bề rộng 360, 411, 504, 577 dp; thẻ bài cao 165 tới 184 dp, thẻ quảng cáo 228 dp, nên hàng có ô cao hơn hàng thường;
  - ở 360 × 488 dp: đáy hàng thẻ đầu ở 317 dp, đỉnh thanh đáy ở 366 dp. Ở 640 × 232 dp: lưới cao 184 dp;
  - khoảng dưới thẻ cuối: 16 dp khi không có quảng cáo, 138 dp khi có thanh;
  - đột biến đếm cả tiêu đề nhóm: bốn test của `LessonsAdsTest` đỏ;
  - `scripts/design-compare.sh lessons`: `list` 2.9% (sáng), 7.4% (tối); `opening` 2.4%, 2.8%; `open-failed` 3.4%, 3.4%. Phần tăng so với trước là thẻ quảng cáo giả.
- **Chạy thử lại phần giữ vị trí cuộn (2026-12-30, máy dev, macOS):** code và test ở nhánh `trial/T-051-quang-cao-bai-hoc`, tách từ `69e2e9a`; có cả khe quảng cáo và thanh đáy, chưa có `LessonsAdsTest` và ảnh.
  - `LessonsGridPlaceTest`: 14 test qua, gồm mọi test nêu ở mục 4.
  - Cách của bản trước của plan (áp lại một lần, ghi ở mọi thay đổi): 5 trên 7 test đầu tiên đỏ. Không theo dõi lề dưới: 6 test đỏ.
  - Đột biến bỏ từng phần (áp lại, mục thay cho ô quảng cáo, nhóm trong phần lưu, không áp khi đang cuộn): mỗi lần đều có test đỏ.
  - `scripts/check.sh` trên commit `a8b497e`: chưa có lượt nào xanh trọn vẹn, nhưng mỗi phần đều đã xanh ở một lượt. Không sửa test có sẵn nào.
    - Lượt 1: test script qua; phần Gradle chỉ đỏ hai test mockk đã biết ở T-072 (`LessonsViewModelTest.thumbnail_loadsOnce`, `thumbnail_failureTriedAgain`).
    - Lượt 2: dừng ở ba test script phụ thuộc thời gian (một của `wait-run`, hai của `device-scenario`), lúc máy đang tải nặng.
    - Chạy lại riêng phần Gradle với cùng các task: "Test JVM: 5036 test, 0 lỗi. Ảnh screenshot: 278".
- **Chưa chứng minh được:** quảng cáo thật trong lưới, và phần nối của `DefaultLessonsAdSlots` (đúng mã vị trí, chiều cao), vì JVM không có `AdsController` thật và màn này chưa bật trên staging. Bước 6 rà soát phần nối bằng mắt.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (đặt hai vị trí quảng cáo vào màn), 7 (một dòng khai báo ở `:core:ads`).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | `:feature:lessons`, một dòng ở `:core:ads` |
| B. Độ rõ của yêu cầu | 1 | Spec đã trả lời cách đếm; bốn câu hỏi ở mục 8 đã trả lời |
| C. Khả năng kiểm chứng tự động | 1 | Vị trí và trạng thái có test; quảng cáo thật xem trên máy sau T-054 |
| D. Ảnh hưởng chéo | 1 | Dùng hàm chung của `:core:ads`, không đổi hành vi của chúng |
| E. Độ mới của kỹ thuật | 1 | Theo mẫu T-010; tự chèn ô và giữ mục đầu là phần mới |
| **Tổng** | 6 | **Mức: Cao** vì chạm điểm chặn |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `AdPlacement.kt`, chỉ dòng `LESSONS_GRID`.
- Không có mã đơn vị quảng cáo cho `lessons_grid` (cấu hình sai) thì ô là khoảng trống 228 dp. Chấp nhận, vì chỉ gặp khi cấu hình sai.
- Danh sách dự án (T-010) cũng lưu vị trí cuộn bằng số thứ tự có tính ô quảng cáo, nên nhiều khả năng cũng trôi khi dựng lại (suy từ code, chưa thử). Không sửa ở đây; ticket T-074 (câu hỏi 4).
- Task khác trong sprint có thể xung đột: T-053 sửa `:feature:lessons` (màn mới) nhưng không sửa ba tệp của màn danh sách; T-008 (PR #32) sửa dải native của màn vẽ, có thể cùng sửa `AdPlacement.kt`.
- Đề xuất thứ tự chạy: độc lập, trước hay sau T-053 đều được.

## 7. Điều kiện dừng riêng

- Phải sửa `:core:ads` ngoài dòng `LESSONS_GRID` thì dừng.
- Một ảnh chuẩn ngoài mục 3.2 đổi thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Xoay ngang thì có thanh đáy không?** Trên điện thoại xoay ngang (640 × 360 dp), lưới chỉ còn cao 184 dp; thanh đáy chiếm 122 dp thì còn khoảng 62 dp để xem bài. Spec chưa nói trường hợp này.
   - Đề xuất của AI: bỏ thanh đáy khi phần màn dành cho Bài học thấp dưới 360 dp; ô trong lưới vẫn có. Câu thêm vào spec (KB-9) khi duyệt: "Khi phần màn dành cho Bài học thấp dưới 360 dp (điện thoại xoay ngang) thì không có thanh quảng cáo đáy."
   - Lưu ý: chia đôi màn hình, phần màn cao khoảng 360 tới 439 dp thì có thanh nhưng không thấy trọn một hàng thẻ. Muốn tránh thì nâng ngưỡng lên 440 dp.
   - Phương án khác: giữ thanh ở mọi cỡ màn, như danh sách dự án.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-30, trong phiên). Câu đã thêm vào KB-9 của spec, câu hỏi 18.
2. **Hết quảng cáo thì ô trong lưới giữ khung chờ hay biến mất?** Mặc định của `:core:ads` là biến mất rồi hiện lại khi có quảng cáo, làm các thẻ bài dời chỗ ngay dưới ngón tay người dùng.
   - Đề xuất của AI: giữ khung chờ, như danh sách dự án (T-010, câu hỏi 6). Khóa tắt từ xa thì vẫn không để lại khoảng trống nào, đúng KB-9.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-30, trong phiên).
3. **Thanh đáy nổi trên lưới có đúng ý "không che thẻ bài nào" không?** Khi chưa cuộn hết, phần thẻ ở cuối màn nằm sau thanh; cuộn thì mọi thẻ đều lên trên thanh.
   - Đề xuất của AI: đúng, vì spec ghi trong ngoặc "danh sách cuộn được tới thẻ cuối", và danh sách dự án đang làm như vậy.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-30, trong phiên).

4. **Có mở ticket để kiểm việc trôi vị trí cuộn ở danh sách dự án không?** Màn đó dùng cùng cách lưu vị trí.
   - Đề xuất của AI: có, một ticket nhỏ, tách khỏi plan này.
   - Trả lời: Đồng ý đề xuất của AI (anh Nhật, 2026-12-30, trong phiên): ticket T-074.

**Rà soát độc lập (2026-12-28, agent mới, chỉ đọc, trên bản đầu của plan và code thử):** 0 chặn, 3 nên sửa, 6 ghi chú.

- Đã sửa cả ba điểm nên sửa:
  - vị trí cuộn trôi khi dựng lại màn: tái hiện bằng test, thêm phần giữ mục đầu;
  - bản đầu sửa cơ chế của `:core:ads`, phần thuộc dự án mẫu: chuyển sang tự chèn ô trong feature;
  - `placementsOff_nothingKept` không bắt được khoảng trống còn sót: đo khoảng cách dưới thẻ cuối.
- Đã sửa theo các ghi chú: khung đo 360 × 488, số liệu mục 3.5, ngưỡng ở câu hỏi 1, chiều cao thanh so với thiết kế, câu KDoc cũ, phần nối chưa có test.

**Rà soát lại phần sửa (2026-12-30, agent mới, chỉ đọc):** 0 chặn, 3 nên sửa, 7 ghi chú.

- Đã sửa cả ba điểm nên sửa:
  - phần giữ mục đầu vẫn để danh sách nhảy một hàng ở vài vị trí: tái hiện bằng test, viết lại thành `LessonsGridPlace.kt`;
  - T-074 dẫn theo cách sửa còn thiếu, và spec dự án chưa có tiêu chí về vị trí cuộn: đã sửa ticket;
  - ngưỡng 360 dp chưa có test ở biên: thêm `bottomBar_fromHeight360`.
- Đã sửa theo các ghi chú: mục 5 và tiêu chí thanh đáy của spec nêu ngoại lệ màn thấp, `Modifier` của lưới, chữ ký của tag `gridAd`, ca hai ô của `entries_headersNotCounted`.

**Rà soát lại lần hai (2026-12-30, agent mới, chỉ đọc, trên plan và code thử):** 0 chặn, 2 nên sửa, 5 ghi chú. Đã sửa cả hai điểm nên sửa: vị trí lệch ở cuối danh sách vì lề của thanh đáy đến muộn, và bảy test mới cho các ca chưa kiểm. Phần sửa này đã có test và thử đột biến, chưa được rà soát lần nữa vì đã hết hai vòng rà soát lại.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật, **duyệt chéo:** Nhật (nhóm chỉ có một dev)
- **Ghi chú:** Duyệt trong phiên ngày 2026-12-31, AI ghi theo lời đồng ý nguyên văn: "Duyệt toàn bộ. Tiếp tục theo đề xuất của AI." Đó là trả lời câu hỏi: "Anh có duyệt plan T-051 và plan T-053, nhận luôn phần duyệt chéo cho cả hai, đồng ý ba đề xuất của T-053 (gồm hai câu thêm vào spec bài học), và cho tôi merge PR #186 và PR #188 vào nhánh chính khi CI xanh không?"

## 10. Nhật ký thực hiện

### RUN-20261231-01, phiên bản plan 1

- **Kết quả:** đã merge (PR #190, commit merge `8e47fed`, 2026-12-31 03:44 UTC).
- **Nhánh, PR:** `claude/T-051-quang-cao-bai-hoc`, PR #190.
- **Đã làm:** phiên chính làm bước 3 tới 5 trong worktree riêng. Test và khung rỗng `4d35ff8`, code `7ad2308` (lấy từ nhánh thử `a8b497e`, cộng phần sửa theo rà soát), ảnh so sánh `bef0884`.
- **Test viết trước:** 18 test đỏ trên khung rỗng vì chưa có ô quảng cáo, thanh đáy và phần giữ vị trí cuộn; không test cũ nào đỏ. Riêng `listGridAd_small` lúc đó đỏ vì hết giờ chờ, không phải vì thiếu ô (xem Lệch so với plan). Sáu test của `LessonsGridPlaceTest` xanh ngay trên khung rỗng, mỗi test đã đỏ với một đột biến của code thật:
  - `builtAgain_atTheEnd_barOnly`: không theo dõi lề dưới;
  - `builtAgain_filteredGroup_keepsPlace`: không lưu nhóm;
  - `scrolledBeforeTheAds_notPulledBack`: chỉ ghi vị trí lần đầu;
  - `cardChanges_samePlace`: áp lại thì về đầu danh sách;
  - `filter_startsAtTheTop`: bỏ cả hai chỗ về đầu khi lọc;
  - `adsComeDuringADrag_dragGoesOn`: áp cả khi đang kéo và về đầu. Chỉ bỏ điều kiện "đang kéo" thì test này vẫn xanh, vì chỗ được nhớ trùng chỗ đang kéo; `adsComeDuringAFling_flingGoesOn` đỏ ở đột biến đó.
- **Rà soát độc lập:** rà soát sớm trên nhánh thử: 0 chặn, 1 nên sửa, 6 ghi chú. Đã sửa điểm nên sửa: chiều cao lưới đổi (thanh điều hướng biến mất khi mở bài) bị ghi thành lần cuộn; test `higherWhileLeaving_atTheEnd_samePlaceBack` đỏ trước, xanh sau. Rà soát bản cuối, gồm cả phần sửa: 0 chặn, 0 nên sửa, 6 ghi chú.
- **Kết quả CI:**
  - `scripts/check.sh`: "Test JVM: 5047 test, 0 lỗi. Ảnh screenshot: 279", "Cổng chất lượng: QUA".
  - `pr-check` 52893119886 xanh, một vòng. `main-guard` 52896039349 xanh.
- **Lệch so với plan:** không có file ngoài mục 3.2. Sau commit test, `listGridAd_small` đổi cách cuộn (lệnh cuộn treo khi đồng hồ test dừng, cả với code thật) và thêm khẳng định ô quảng cáo hiển thị; thêm một test theo điểm nên sửa. `gridAd_mediaFloor` dùng ngưỡng 119,5 dp để chừa sai số làm tròn.
- **Việc còn lại:** hai ca lệch vị trí rất hiếm: chiều cao đổi giữa lúc kéo rồi trở lại; bề rộng cửa sổ đổi khi ở cuối danh sách.
- **Cần người xem:** chín ảnh chuẩn ghi lại, ảnh mới `LessonsScreen_listGridAd_small.png`, sáu ảnh so sánh; quảng cáo thật trên máy thật sau T-054.
