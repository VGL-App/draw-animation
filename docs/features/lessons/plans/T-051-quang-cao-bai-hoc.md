---
ticket: T-051
title: Quảng cáo ở màn Bài học
status: draft                # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score:                  # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: high             # low | medium | high
token_estimate: 5.9M         # trung vị cỡ S của scripts/token-usage.py estimate (15 task)
blocking_points: [ads, core] # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order:                   # AI điền khi lập danh sách chạy
reviewer:                    # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at:
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-051: QUẢNG CÁO Ở MÀN BÀI HỌC

## 1. Tóm tắt

Đặt hai vị trí đã khai báo (T-007) vào trạng thái danh sách của màn Bài học: ô `lessons_grid` sau mỗi 4 thẻ bài, không đếm tiêu đề nhóm, và thanh đáy `lessons_bottom`. Làm theo mẫu của danh sách dự án (T-010). Lưới bài học có tiêu đề nhóm nên `:core:ads` cần thêm một tham số `isHeader` cho hàm chèn quảng cáo vào lưới. Code thử đã chạy; kiểm chứng bằng test giao diện đo vị trí, unit test và ảnh chuẩn.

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

**`:core:ads`, lưới có tiêu đề nhóm.** `itemsWithInListAds` của lưới đếm mọi mục của danh sách và mỗi mục chiếm một ô, nên chưa dùng được cho lưới chia nhóm. Gọi hàm này riêng cho từng nhóm thì sai: số thứ tự ô bắt đầu lại từ 0, khóa bị trùng, và nhịp 4 thẻ đếm lại ở mỗi nhóm. Vì vậy:

- `itemsWithInListAds` (lưới, có `InListAds`), `itemsWithFixedAds` và hàm `internal` mà hai hàm đó gọi nhận thêm `isHeader: ((item: T) -> Boolean)? = null`. Mục là tiêu đề thì chiếm cả hàng và không được đếm. Không truyền thì hành vi như cũ, kể cả `span` của lưới (`null`).
- Vị trí tính qua hai hàm mới. Hàm đầu ở `InListAdPositions.kt`, hàm sau là hàm `private` ở `InListAds.kt`, dùng ở hai chỗ đang gọi `gridInListPositions`:

```kotlin
internal fun inListAdPositionsWithHeaders(positions: List<Int>, isHeader: List<Boolean>): List<Int> {
    val items = isHeader.indices.filterNot { isHeader[it] }
    // The slot-th ad follows (position - slot) items: the ads before it are in the position.
    return positions.mapIndexed { slot, position -> items[position - slot - 1] + 1 + slot }
}

private fun <T> gridPositions(
    items: List<T>,
    isHeader: ((item: T) -> Boolean)?,
    format: AdFormat,
    every: Int,
    columns: Int,
): List<Int> {
    if (isHeader == null) return gridInListPositions(format, items.size, every, columns)
    val headers = items.map(isHeader)
    return inListAdPositionsWithHeaders(gridInListPositions(format, headers.count { !it }, every, columns), headers)
}
```

- Trong hàm `internal`, nhánh `InListRun.Items` truyền `span = isHeader?.let { header -> { index -> GridItemSpan(if (header(items[run.start + index])) maxLineSpan else 1) } }`.
- KDoc của ba hàm ghi thêm: ô quảng cáo đứng ngay sau thẻ nó theo, nên trước tiêu đề của nhóm kế. Định dạng chiếm cả hàng (small, medium) làm tròn N theo số cột mà không biết chỗ xuống hàng của từng nhóm, nên `isHeader` dành cho thẻ một ô.

**`AdPlacement.LESSONS_GRID`** thêm `keepSpaceWhenPoolEmpty = true`, vẫn trên một dòng (câu hỏi 2). `docs/remote-config-keys.md` không đổi, vì thuộc tính không sinh khóa.

**Tệp mới `LessonsAds.kt`**, theo `ProjectsAds.kt`:

- `sealed interface LessonsGridEntry` với `Header(section)` và `Card(card)`, `key` là `header_<id>` và `lesson_<id>` như khóa hiện nay của lưới;
- `interface LessonsAdSlots`: `BottomBar(content: @Composable (PaddingValues) -> Unit)` và `rememberGridAds(): LessonsGridAds`;
- `interface LessonsGridAds`: `entries(scope, entries, columns, itemContent)`;
- `object DefaultLessonsAdSlots`: `BottomAdBarScaffold(AdPlacement.LESSONS_BOTTOM, ...)` và `rememberInListAds(AdPlacement.LESSONS_GRID)`, chèn bằng `itemsWithInListAds(..., isHeader = { it is LessonsGridEntry.Header })`;
- `internal val LESSONS_GRID_AD_HEIGHT = 228.dp`, như lưới dự án: media đo được 122 dp ở mọi bề rộng đã thử, sàn là 120 dp;
- `fun lessonsInContentAds() = listOf(AdPlacement.LESSONS_GRID)`: danh sách cho `InContentAds` (MC-13).

**`LessonsGrid.kt`:** nhận `ads: LessonsGridAds`, `bottomPadding: Dp`; dựng một danh sách phẳng `entries` bằng `remember(sections)` rồi gọi `ads.entries(...)` thay cho vòng lặp từng nhóm. Lề dưới của lưới cộng thêm `bottomPadding`.

**`LessonsScreen.kt`:**

- Tham số mới cuối cùng `adSlots: LessonsAdSlots = DefaultLessonsAdSlots`; `LessonsRoute`, `AppNavHost` không đổi.
- Gốc màn bọc `InContentAds(lessonsInContentAds())`.
- Nhánh `Ready` gọi `adSlots.rememberGridAds()` rồi dựng lưới trong `adSlots.BottomBar`. Rời trạng thái `Ready` thì quảng cáo của lưới bị hủy.
- Cửa sổ thấp (`low`, dưới 360 dp) thì dựng lưới không có thanh đáy (câu hỏi 1). `gridState` đã ở ngoài mọi nhánh nên vị trí cuộn còn khi xoay máy.
- Thẻ, tiêu đề, ảnh nhỏ, hộp thoại mở bài không đổi. KDoc bỏ câu nhắc T-051.

Hệ thống tắt app rồi mở lại: lưới dựng trước khi biết quảng cáo có được phép không, nên vị trí cuộn lưu theo số mục có thể lệch vài thẻ. Chấp nhận.

Không đổi ViewModel, chữ, `:app`. Log và số liệu quảng cáo do `:core:ads` ghi.

Thông báo "Coming soon" của vỏ app (khi cờ màn vẽ tắt) hiện ngay trên thanh điều hướng, nên che thanh quảng cáo vài giây. Chấp nhận, vì chỉ gặp khi màn vẽ bị tắt từ xa.

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `core/ads/src/main/kotlin/com/vgl/draw/animation/core/ads/InListAdPositions.kt` | `inListAdPositionsWithHeaders` |
| Sửa | `core/ads/src/main/kotlin/com/vgl/draw/animation/core/ads/InListAds.kt` | `isHeader` cho lưới, `gridPositions` |
| Sửa | `core/ads/src/main/kotlin/com/vgl/draw/animation/core/ads/AdPlacement.kt` | `LESSONS_GRID` thêm `keepSpaceWhenPoolEmpty = true`, một câu KDoc |
| Sửa | `core/ads/src/test/kotlin/com/vgl/draw/animation/core/ads/InListAdPositionsTest.kt` | Test vị trí khi có tiêu đề |
| Sửa | `core/ads/src/test/kotlin/com/vgl/draw/animation/core/ads/InListAdsTest.kt` | Test lưới thật có tiêu đề |
| Tạo | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsAds.kt` | Khe quảng cáo, mục của lưới, danh sách vị trí trong nội dung |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsGrid.kt` | Danh sách phẳng, lề dưới |
| Sửa | `feature/lessons/src/main/kotlin/com/vgl/draw/animation/feature/lessons/LessonsScreen.kt` | `adSlots`, `InContentAds`, thanh đáy |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/FakeLessonsAdSlots.kt` | Khe giả vẽ `NativeAdCard` |
| Tạo | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsAdsTest.kt` | Test vị trí, chiều cao, trạng thái |
| Sửa | `feature/lessons/src/test/kotlin/com/vgl/draw/animation/feature/lessons/LessonsScreenScreenshotTest.kt` | Khung truyền khe giả |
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

`LessonsScreen_list_landscape.png`, `_loading_*`, `_error_*` không đổi: các trạng thái này không có quảng cáo. `summary.md` của feature khác không bị ảnh hưởng.

Nơi đọc `AdPlacement.kt`: `scripts/ads-plan.py`, `scripts/status.py`, `scripts/release.sh` đọc khai báo một dòng, nên giữ một dòng.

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
| Lưới chèn tiêu đề và thẻ theo từng nhóm | Chèn một danh sách phẳng qua khe quảng cáo, khóa của từng mục như cũ | `LessonsScreenTest.small_oneRowVisible`, `LessonsScreenTest.columns_followWidth`, `LessonsScreenTest.restored_afterLoading_keepsScroll`, `LessonsScreenTest.cardClick_reportsLesson`, `LessonsScreenTest.low_titleAndFiltersShareRow` | Giữ, đã chạy và qua với code thử |
| Ảnh danh sách và hộp thoại mở bài không có quảng cáo (plan T-050, T-052) | Có thanh đáy giả, thêm ô trong lưới ở khung gập | `LessonsScreenScreenshotTest.list_light`, `list_dark`, `list_small`, `list_light_unfolded`, `opening_light`, `opening_dark`, `openFailed_light`, `openFailed_dark`, `openFailed_small` | Ghi lại chín ảnh của mục 3.2 |
| Ảnh xoay ngang | Không đổi, vì màn thấp không có thanh và ô đầu nằm dưới phần nhìn thấy | `LessonsScreenScreenshotTest.list_landscape` | Giữ |
| `LESSONS_GRID` biến mất khỏi lưới khi pool cạn | Giữ khung chờ | `FrameloopPlacementsTest.grids_nativeEvery`, `AdPlacementTest.keepSpaceWhenPoolEmpty_onlyPooledFormats` (không câu nào kiểm giá trị của `LESSONS_GRID`) | Giữ; câu mới ở `LessonsAdsTest.placements_matchSpec` |
| Lưới của `:core:ads` đếm mọi mục, mỗi mục một ô | Như cũ khi không truyền `isHeader` | `InListAdsTest.fixedAds_gridPositions_oneCellAndFullWidth`, `InListAdsTest.grid_inCollection_adTakesOneCell_everyNItems`, `InListAdsTest.lazyGrid_twoColumnsEveryThree_adSpansFullWidthAfterItem4`, `InListAdsTest.grid_fullWidthRow_poolExhausted_keepsZeroHeightRow` | Giữ, đã chạy và qua với code thử |

`scripts/existing-tests.py` (2026-12-28): 1433 test dùng tên hay tag của các file này. 16 test ở "Cần xem trước" đều của `:core:ads`: bốn test lưới ở bảng trên, ba test của danh sách dọc (`InListAdsTest.alternatingPlacements_takeTurns`, `lazyColumn_sevenItemsEveryThree_adRowsAfterItems3And6`, `positions_followEvery`, không qua hàm của lưới), còn lại chỉ trùng tên `AdPlacement`, `AdFormat`. Nhóm "Nên xem" (413 test) là test của `:core:ads`, `:core:config` và `:feature:loading` dùng chung các tên đó; không đọc từng test, mà dựa vào lượt `scripts/check.sh` của code thử (mục 4.1).

## 4. Kiểm thử

`LessonsAdsTest` dựng `LessonsScreen` với `FakeLessonsAdSlots` trong cửa sổ `en-w900dp-h3000dp-xxhdpi`, màn đặt trong một `Box` có kích thước do test chọn, để cả 18 thẻ và 4 ô cùng có trong cây. Dữ liệu là `readyState()` có sẵn: nhóm 5, 4, 5, 4 bài. Khe giả dùng `itemsWithFixedAds`, cùng phép tính vị trí với khe thật.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-9: sau mỗi 4 thẻ, không đếm tiêu đề | Unit test | `InListAdPositionsTest.withHeaders_countItemsOnly`: nhóm 5, 4, 5, 4, mỗi 4 mục: vị trí 5, 11, 17, 23; ô sau thẻ cuối của nhóm đứng trước tiêu đề kế; không có tiêu đề thì như cũ |
| KB-9: ô ở đúng chỗ trong lưới | Compose UI test | `LessonsAdsTest.gridAd_afterEveryFourthCard_headersNotCounted`: ở 411 dp (2 cột) và 577 dp (3 cột), thứ tự đọc của 22 ô có quảng cáo ở chỗ 4, 9, 14, 19; tiêu đề nhóm vẫn rộng hết hàng |
| KB-9: lưới thật (có `InListAds`) cũng bỏ qua tiêu đề | Compose UI test | `InListAdsTest.grid_inCollection_headersSpanRow_notCounted`: dựng như các test `grid_inCollection_*` có sẵn, mục 0 và mục 5 là tiêu đề, N là 4: `inlist_ad_0` đứng sau mục thường thứ tư, tiêu đề rộng bằng lưới; đối chứng: không truyền `isHeader` thì ô đứng sớm hơn một mục |
| KB-9: lọc thì đếm lại, nhóm 4 bài không có ô | Compose UI test | `LessonsAdsTest.gridAd_countsTheFilteredList`: "Basics" (5 bài) có một ô ở chỗ 4; "Motion" (4 bài) không có ô nào |
| Media của thẻ quảng cáo ít nhất 120 dp | Compose UI test | `LessonsAdsTest.gridAd_mediaFloor` ở bề rộng 360, 411, 504, 577 dp (số đo thử: 122 dp ở cả bốn); đối chứng: cùng thẻ cao bằng thẻ bài thì media dưới 120 dp |
| KB-9: thanh đáy chỉ ở trạng thái danh sách, thẻ cuối cuộn lên trên thanh | Compose UI test | `LessonsAdsTest.bottomBar_onlyInList_lastCardAbove` ở 360 × 488 dp (chỗ mà vỏ app để lại ở khung 360 × 640): đang ở danh sách có một thanh; cuộn hết thì đáy thẻ "Fireworks" không thấp hơn đỉnh thanh; `Loading`, `Error`, `Starting` không có thanh, không có ô |
| KB-1: màn thấp 360 × 640 vẫn thấy một hàng thẻ | Compose UI test | Cùng test: trước khi cuộn, đáy hàng thẻ đầu ở trên đỉnh thanh (số đo thử: 317 và @BAR@ dp) |
| Xoay ngang: không có thanh, vị trí cuộn còn | Compose UI test | `LessonsAdsTest.low_noBottomBar_scrollKept`: 411 × 700 cuộn tới "Rain" rồi đổi sang 640 × 232: không có thanh, mục đầu đang thấy lệch tối đa 2; đối chứng: trước khi đổi có một thanh |
| KB-9: vị trí tắt thì không để khoảng trống | Compose UI test | `LessonsAdsTest.placementsOff_nothingKept`: khe mặc định không có `AdsController`: không có ô, lưới cao hết phần còn lại; đối chứng: với khe giả, cuộn hết thì có khoảng chừa 122 dp dưới thẻ cuối |
| Khai báo vị trí, MC-13 | Unit test | `LessonsAdsTest.placements_matchSpec`: `LESSONS_GRID` là `NATIVE_IN_COLLECTION`, N là 4, `keepSpaceWhenPoolEmpty` là đúng (câu đỏ trước); `LESSONS_BOTTOM` là `NATIVE_SMALL`; `lessonsInContentAds()` đúng một phần tử `LESSONS_GRID` |
| Pool hết quảng cáo thì ô giữ khung chờ | Test có sẵn | `InListAdsTest.grid_inCollection_keepSpace_keepsStaticPlaceholder`; plan chỉ khai báo thuộc tính |
| Đúng thiết kế | Screenshot test, ảnh so sánh `scripts/design-compare.sh lessons` | `LessonsScreen_list_light`, `LessonsScreen_list_dark`, `LessonsScreen_opening_light`, `LessonsScreen_opening_dark`, `LessonsScreen_open-failed_light`, `LessonsScreen_open-failed_dark` |
| Ảnh có sẵn, không đổi | Screenshot test | `LessonsScreen_loading_light`, `LessonsScreen_loading_dark`, `LessonsScreen_error_light`, `LessonsScreen_error_dark` |
| Màn thấp, máy gập, ô trong lưới | Screenshot test | `LessonsScreen_list_small.png`, `LessonsScreen_listGridAd_small.png` (khung `w360dp-h640dp-xxhdpi`), `LessonsScreen_list_light_unfolded.png` (khung `w673dp-h841dp-xxhdpi`) |
| Quảng cáo thật trên màn Bài học | Kiểm tra thủ công (máy thật: quảng cáo thật) | Sau T-054 (cờ Bài học bật trên staging): bật `is_show_lessons_grid`, `is_show_lessons_bottom`, mở "Lessons", cuộn hết danh sách, lọc từng nhóm, xoay máy |

Ảnh thiết kế của ticket khác (T-053): `LessonDoneScreen_default_light`, `LessonDoneScreen_default_dark`, `LessonDoneScreen_last-lesson_light`, `LessonDoneScreen_last-lesson_dark`.

Không có kịch bản emulator: màn Bài học đang tắt trên staging.

**Ngoại lệ viết test trước:** Không có.

### 4.1. Chạy thử

- **Đã chạy thử:** 2026-12-28, phiên cloud, code và test tạm của cả plan (không commit) trên `origin/main` `f0e4dd7`. Chưa viết: `InListAdsTest.grid_inCollection_headersSpanRow_notCounted`, `placements_matchSpec`, ảnh `LessonsScreen_listGridAd_small`, và các câu đối chứng của `gridAd_mediaFloor`, `placementsOff_nothingKept`.
- **Lệnh:** `./gradlew :feature:lessons:recordRoborazziDebug :feature:lessons:testDebugUnitTest`, `:core:ads:testDebugUnitTest --tests '*InListAd*'`, rồi `scripts/check.sh`.
- **Kết quả:**
@TRIAL@
- **Chưa chứng minh được:** quảng cáo thật trong lưới, vì JVM không có `AdsController` thật và màn này chưa bật trên staging.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** 1 (đặt hai vị trí quảng cáo vào màn), 7 (sửa `:core:ads`).

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 3 | `:feature:lessons` và `:core:ads` |
| B. Độ rõ của yêu cầu | 1 | Spec đã trả lời cách đếm; ba câu hỏi ở mục 8 |
| C. Khả năng kiểm chứng tự động | 1 | Vị trí và trạng thái có test; quảng cáo thật xem trên máy sau T-054 |
| D. Ảnh hưởng chéo | 2 | Hàm chèn quảng cáo vào lưới dùng chung với danh sách dự án và màn xem thử quảng cáo |
| E. Độ mới của kỹ thuật | 1 | Theo mẫu T-010, thêm phần tiêu đề nhóm |
| **Tổng** | 8 | **Mức: Cao** vì chạm điểm chặn |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: `InListAds.kt`, `InListAdPositions.kt` thuộc `:core:ads`. Tham số mới có mặc định, nên `ProjectsAds.kt` và màn xem thử quảng cáo không phải đổi. Phần này có ích cho mọi app: đề xuất về dự án mẫu (`docs/ops/from-app.md`), ghi vào mô tả PR.
- Task khác trong sprint có thể xung đột: T-053 sửa `:feature:lessons` (màn mới) nhưng không sửa ba tệp của màn danh sách; T-008 (PR #32) sửa dải native của màn vẽ, có thể cùng sửa `AdPlacement.kt`.
- Đề xuất thứ tự chạy: độc lập, trước hay sau T-053 đều được.

## 7. Điều kiện dừng riêng

- Phải đổi hành vi của lưới không có tiêu đề (danh sách dự án, màn xem thử) thì dừng.
- Một ảnh chuẩn ngoài mục 3.2 đổi thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Xoay ngang thì có thanh đáy không?** Trên điện thoại xoay ngang (640 × 360 dp), lưới chỉ còn cao 184 dp; thanh đáy chiếm 122 dp thì còn khoảng 62 dp để xem bài. Spec chưa nói trường hợp này.
   - Đề xuất của AI: bỏ thanh đáy khi phần màn dành cho Bài học thấp dưới 360 dp; ô trong lưới vẫn có. Câu thêm vào spec (KB-9) khi duyệt: "Khi phần màn dành cho Bài học thấp dưới 360 dp (điện thoại xoay ngang) thì không có thanh quảng cáo đáy."
   - Phương án khác: giữ thanh ở mọi cỡ màn, như danh sách dự án.
   - Trả lời:
2. **Hết quảng cáo thì ô trong lưới giữ khung chờ hay biến mất?** Mặc định của `:core:ads` là biến mất rồi hiện lại khi có quảng cáo, làm các thẻ bài dời chỗ ngay dưới ngón tay người dùng.
   - Đề xuất của AI: giữ khung chờ, như danh sách dự án (T-010, câu hỏi 6). Khóa tắt từ xa thì vẫn không để lại khoảng trống nào, đúng KB-9.
   - Trả lời:
3. **Thanh đáy nổi trên lưới có đúng ý "không che thẻ bài nào" không?** Khi chưa cuộn hết, phần thẻ ở cuối màn nằm sau thanh; cuộn thì mọi thẻ đều lên trên thanh.
   - Đề xuất của AI: đúng, vì spec ghi trong ngoặc "danh sách cuộn được tới thẻ cuối", và danh sách dự án đang làm như vậy.
   - Trả lời:

@REVIEW@

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:**
- **Người duyệt:**
- **Ghi chú:**

## 10. Nhật ký thực hiện
