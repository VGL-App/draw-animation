---
ticket: T-074
title: Danh sách dự án giữ đúng chỗ khi màn dựng lại
status: approved
version: 2
risk_score: 7
risk_level: medium
token_estimate: 5.9M         # trung vị cỡ S của scripts/token-usage.py estimate (21 task)
blocking_points: []
run_order:
reviewer: Nhật
cross_reviewer:
approved_at: 2027-01-02
lane:
---

# PLAN T-074: DANH SÁCH DỰ ÁN GIỮ ĐÚNG CHỖ KHI MÀN DỰNG LẠI

## 1. Tóm tắt

Lỗi có thật: dựng lại màn thì danh sách dự án lệch một tới vài hàng, từ khoảng dự án thứ 12 trở đi khi có ô quảng cáo, và bị kéo lên ở cuối danh sách khi có thanh quảng cáo ở đáy. Sửa theo hướng của màn Bài học: nhớ chỗ người dùng để danh sách, và áp lại mỗi khi ô quảng cáo hay lề đáy đến. Cách nhớ khác bài học một chút, vì dự án vừa vẽ xong nhảy lên đầu danh sách. Code thử đã chạy và nằm trong plan.

**Bản 2 (2027-01-02)** sửa một lỗi còn sót của bản 1: cuộn khi quảng cáo chưa đến, rồi mở nhiều dự án mà không cuộn lại, thì danh sách trôi dần sau mỗi lần mở, hoặc nhảy một lần khi quảng cáo đến. So với bản 1 chỉ đổi `ProjectsGridPlace.kt`, `ProjectsGridPlaceTest.kt` (thêm năm test) và chữ của plan. Phạm vi, danh sách file, câu spec và ba câu trả lời ở mục 8 giữ nguyên.

## 2. Hiểu yêu cầu

Ticket xử lý kịch bản sau trong `features/projects/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-2 (câu đã thêm vào spec theo câu hỏi 1) | Khi màn dựng lại (xoay máy, quay về từ màn vẽ) thì danh sách ở đúng chỗ người dùng đang xem | Hàng đầu đang thấy và độ cuộn lệch của nó y nguyên. Dự án vừa vẽ nhảy lên đầu thì mọi thẻ khác đang thấy trọn vẫn ở trên màn. Gập hay mở máy khi đang ở đầu danh sách thì vẫn ở đầu, thấy nút "New animation" |
| KB-2, tiêu chí 6 | Khi từ màn vẽ quay về danh sách thì thẻ của dự án đó đứng đầu, ảnh thu nhỏ và số khung đúng với nội dung vừa vẽ | Không đổi. Thẻ đứng đầu danh sách, còn chỗ đang xem không chạy theo nó (câu hỏi 2) |

Thiết kế tham chiếu: Không có thiết kế riêng. Giao diện không đổi.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0031 (mục 3.5), ADR-0045 (quảng cáo).

## 3. Giải pháp

### 3.1. Cách làm

Chỉ sửa `:feature:projects`. Không đổi cơ chế của `:core:ads`, vị trí hay nhịp quảng cáo.

**Nguyên nhân.** Lưới lưu chỗ cuộn bằng số thứ tự, tính cả ô quảng cáo. Khung hình đầu của màn dựng lại chưa có ô quảng cáo, nên số đó trỏ vào thẻ ở dưới; lề của thanh đáy còn đến muộn hơn, nên ở cuối danh sách lưới bị kéo lên.

**Cách sửa**, theo `LessonsGridPlace.kt` của T-051:

1. `projectsGridEntries` liệt kê mục của lưới theo đúng thứ tự: hai mục cố định (`new`, `header`; màn rộng thì `header`, `new`), thẻ, ô quảng cáo. Chỗ của ô lấy từ hàm mới `ProjectsGridAds.positions(cardCount)`; bản thật gọi `InListAds.positions`. Lưới vẫn vẽ bằng `itemsWithInListAds` như cũ.
2. `ProjectsGridPlace`, giữ bằng `rememberSaveable` ở `ProjectsScreen`, ngoài mọi nhánh, nhớ: số thứ tự của mục đầu, độ lệch cuộn, lúc đó lưới có ô quảng cáo không, và khóa của 12 mục từ đó trở đi. Chỉ ghi khi người dùng cuộn, không ghi khi lưới tự xếp lại, trừ hai trường hợp ở phần bản 2 bên dưới.
3. `KeepProjectsGridPlace` áp lại chỗ đó ngay trong khung hình mà danh sách mục, số cột hay lề đáy đổi. Đang kéo hay danh sách còn trôi thì không áp.

Áp lại theo hai cách:

| Khi | Áp theo | Vì sao |
| --- | --- | --- |
| Lưới có (hay không có) ô quảng cáo như lúc ghi, hoặc đang ở đầu danh sách | Số thứ tự | Dự án vừa vẽ nhảy lên đầu, hay một thẻ bị xóa, chỉ đổi thẻ trong các hàng chứ không đổi hàng. Dự án mới chèn lên đầu cũng vậy: hàng đứng yên, các thẻ dồn đi một chỗ. Hai và ba cột dùng chung số thứ tự của dự án (đã có từ T-014) |
| Ô quảng cáo chưa đến, hay đã mất | Khóa đầu tiên còn trong lưới, bỏ qua dự án vừa lên đầu hay đã xóa | Số thứ tự lúc đó trỏ sai thẻ |

Màn Bài học chỉ đi theo khóa, vì thứ tự bài không đổi. Ở đây làm vậy thì danh sách chạy theo thẻ vừa vẽ về đầu, hoặc trôi một hàng sau mỗi lần mở dự án; bản code thử đầu tiên mắc cả hai lỗi này (mục 8, phần rà soát).

**Chỗ ghi lúc chưa có ô quảng cáo (bản 2).**

- Khi ô chưa đến, chỗ được áp theo số thứ tự, và các khóa đã nhớ được lấy lại theo hàng đang thấy. Bản 1 giữ khóa cũ, nên mỗi dự án vừa vẽ nhảy lên đầu làm khóa tụt xa hàng đó, và danh sách nhảy khi ô đến.
- Khi ô đến, chỗ được áp theo khóa đúng một lần, rồi đổi ngay sang cách đếm có ô; từ đó áp theo số thứ tự. Bản 1 không đổi, nên lần nào cũng đi theo khóa và trôi dần.
- Chỗ mới lấy từ chỗ định áp, không lấy từ lưới đã xếp: lúc đó lề của thanh đáy có thể chưa đến, lưới ở cuối danh sách bị kéo lên và sẽ ghi sai.
- Chiều ngược lại (ô mất đi) không đổi chỗ đã nhớ, vì ô thường quay lại.

Khóa của ô quảng cáo trong lưới là kiểu `internal` của `:core:ads`, nên ô được nhận ra bằng vị trí, không bằng khóa. Điều này đúng vì `PROJECTS_GRID` giữ chỗ cho ô trống (`keepSpaceWhenPoolEmpty`): số ô trong lưới luôn bằng số ô mà `positions` trả.

**Không làm:** chuyển `LessonsGridPlace` và bản mới thành một phần chung (câu hỏi 3); sửa hai ca lệch rất hiếm mà T-051 đã chấp nhận (chiều cao đổi giữa lúc kéo, bề rộng đổi khi ở cuối danh sách). Khóa `native_every_projects_grid` đổi từ xa giữa lúc đang xem thì danh sách cũng có thể lệch một, hai hàng. Ô quảng cáo đã hiện rồi bị tắt hẳn (tắt khóa từ xa, hay không còn được phép xin quảng cáo) thì mở nhiều dự án liên tiếp mà không cuộn, danh sách có thể trôi dần; lần cuộn sau là hết.

**Code thử** (bản 2, trên `b44e56d`; chép khối dưới ra một tệp tạm rồi `git apply`). Bước 3 lấy mọi tệp, nhưng trong `KeepProjectsGridPlace` thay dòng `place.restore(state, entries)` bằng `Unit` thì có khung rỗng. Bước 4 trả lại dòng đó.

```diff
diff --git a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectCard.kt b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectCard.kt
index 88806d0..57ed536 100644
--- a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectCard.kt
+++ b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectCard.kt
@@ -23,6 +23,7 @@ import androidx.compose.material3.Text
 import androidx.compose.runtime.Composable
 import androidx.compose.runtime.LaunchedEffect
 import androidx.compose.runtime.getValue
+import androidx.compose.runtime.remember
 import androidx.compose.runtime.rememberUpdatedState
 import androidx.compose.ui.Alignment
 import androidx.compose.ui.Modifier
@@ -73,12 +74,19 @@ internal fun ProjectGrid(
     onProjectLongClick: (ProjectCardUi) -> Unit,
     onThumbnailNeeded: (ProjectCardUi, Int) -> Unit,
     gridAds: ProjectsGridAds,
+    gridPlace: ProjectsGridPlace,
     bottomPadding: Dp,
     modifier: Modifier = Modifier,
     wide: Boolean = false,
 ) {
     val columns = if (wide) PROJECT_GRID_WIDE_COLUMNS else PROJECT_GRID_COLUMNS
     val sidePadding = if (wide) Spacing.lg else Spacing.md
+    val end = Spacing.md + bottomPadding
+    val adPositions = gridAds.positions(cards.size)
+    val entries = remember(cards, adPositions, wide) {
+        projectsGridEntries(if (wide) listOf("header", "new") else listOf("new", "header"), cards, adPositions)
+    }
+    KeepProjectsGridPlace(gridState, entries, columns, end, gridPlace)
     LazyVerticalGrid(
         columns = GridCells.Fixed(columns),
         state = gridState,
@@ -87,7 +95,7 @@ internal fun ProjectGrid(
             start = sidePadding,
             end = sidePadding,
             top = Spacing.sm,
-            bottom = Spacing.md + bottomPadding,
+            bottom = end,
         ),
         horizontalArrangement = Arrangement.spacedBy(GridGap),
         verticalArrangement = Arrangement.spacedBy(GridGap),
diff --git a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsAds.kt b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsAds.kt
index 1621ebb..f16a007 100644
--- a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsAds.kt
+++ b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsAds.kt
@@ -39,6 +39,9 @@ interface ProjectsAdSlots {
 
 /** Adds the project cards to the grid of [columns] columns, with the grid's ads between them. */
 interface ProjectsGridAds {
+    /** Places of the ad cells in the list of [cardCount] cards with the cells already in it; empty while ads are off. */
+    fun positions(cardCount: Int): List<Int>
+
     fun cards(
         scope: LazyGridScope,
         cards: List<ProjectCardUi>,
@@ -73,6 +76,8 @@ object DefaultProjectsAdSlots : ProjectsAdSlots {
 }
 
 private class InListProjectsGridAds(private val ads: InListAds) : ProjectsGridAds {
+    override fun positions(cardCount: Int): List<Int> = ads.positions(cardCount)
+
     override fun cards(
         scope: LazyGridScope,
         cards: List<ProjectCardUi>,
diff --git a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsGridPlace.kt b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsGridPlace.kt
new file mode 100644
index 0000000..d7332ae
--- /dev/null
+++ b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsGridPlace.kt
@@ -0,0 +1,169 @@
+package com.vgl.draw.animation.feature.projects
+
+import androidx.compose.foundation.lazy.grid.LazyGridState
+import androidx.compose.runtime.Composable
+import androidx.compose.runtime.LaunchedEffect
+import androidx.compose.runtime.remember
+import androidx.compose.runtime.saveable.Saver
+import androidx.compose.runtime.saveable.listSaver
+import androidx.compose.runtime.snapshotFlow
+import androidx.compose.ui.platform.LocalDensity
+import androidx.compose.ui.unit.Dp
+import com.vgl.draw.animation.core.project.model.ProjectId
+import kotlinx.coroutines.flow.filterNotNull
+
+/** What one item of the project grid is, in the order of the grid. The ad cells have keys of their own in the grid. */
+internal sealed interface ProjectsGridEntry {
+    val key: String
+
+    data class Fixed(override val key: String) : ProjectsGridEntry
+
+    data class Card(val id: ProjectId) : ProjectsGridEntry {
+        override val key get() = id.value
+    }
+
+    data class Ad(val slot: Int) : ProjectsGridEntry {
+        override val key get() = "$AD_KEY$slot"
+    }
+}
+
+private const val AD_KEY = "ad_"
+
+private fun isAdKey(key: String): Boolean = key.startsWith(AD_KEY)
+
+/** The items of the grid: [fixed] ones, then the [cards] with an ad cell at each of [adPositions] among them. */
+internal fun projectsGridEntries(
+    fixed: List<String>,
+    cards: List<ProjectCardUi>,
+    adPositions: List<Int>,
+): List<ProjectsGridEntry> = buildList {
+    fixed.forEach { add(ProjectsGridEntry.Fixed(it)) }
+    val ads = adPositions.toSet()
+    var slot = 0
+    cards.forEach { card ->
+        if (size - fixed.size in ads) add(ProjectsGridEntry.Ad(slot++))
+        add(ProjectsGridEntry.Card(card.id))
+    }
+}
+
+/**
+ * Where the user left the project grid. It changes only when the grid moves without being laid out anew, as in a
+ * scroll: a screen built again has no ad cells and no space for the bottom bar in its first frames, so its cards form
+ * other rows and its end is higher (plan T-074). A place without ad cells is counted anew with them once they come.
+ */
+internal class ProjectsGridPlace(
+    /** The first item on screen, in a grid with ad cells or not ([withAds]). */
+    var index: Int = 0,
+    /** How far that item is scrolled off. */
+    var offset: Int = 0,
+    var withAds: Boolean = false,
+    /** The first project of the list. */
+    var firstCard: String? = null,
+    /** The item at [index] and some after it, for a grid without the ad cells; empty before the first layout. */
+    var keys: List<String> = emptyList(),
+) {
+    fun record(entries: List<ProjectsGridEntry>, index: Int, offset: Int) {
+        this.index = index
+        this.offset = offset
+        withAds = entries.hasAds()
+        firstCard = entries.firstCard()
+        keys = entries.subList(index, minOf(index + KEPT_KEYS, entries.size)).map { it.key }
+    }
+
+    /** Takes [state] back to this place among [entries]. */
+    fun restore(state: LazyGridState, entries: List<ProjectsGridEntry>) {
+        // Under the user's finger the grid follows its first item by itself.
+        if (keys.isEmpty() || state.isScrollInProgress) return
+        // A project drawn in goes to the top of the list, a deleted one is gone: the place is at the items after it.
+        val first = entries.firstCard()
+        val here = entries.mapTo(mutableSetOf()) { it.key }
+        keys = keys.filter { key -> isAdKey(key) || (key in here && (key != first || first == firstCard)) }
+        firstCard = first
+        if (index == 0 || entries.hasAds() == withAds) {
+            // A project that goes to the top changes the cards of the rows, not the rows. With two or three columns a
+            // project has the same index.
+            // Without ad cells the keys follow the row, for the time the ad cells come.
+            if (!withAds && index in 1 until entries.size) record(entries, index, offset)
+            state.requestScrollToItem(index, offset)
+            return
+        }
+        val target = keys.firstOrNull { it in here } ?: return
+        val targetIndex = entries.indexOfFirst { it.key == target }
+        val targetOffset = if (target == keys.first()) offset else 0
+        // Counted with the ad cells from now on, or each project drawn in later would push the grid a row further. Not
+        // as laid out: the space of the bottom bar may not be there yet. Without ad cells the old place stays: they
+        // come back.
+        if (entries.hasAds()) record(entries, targetIndex, targetOffset)
+        state.requestScrollToItem(targetIndex, targetOffset)
+    }
+
+    private fun List<ProjectsGridEntry>.firstCard(): String? = firstOrNull { it is ProjectsGridEntry.Card }?.key
+
+    private fun List<ProjectsGridEntry>.hasAds(): Boolean = any { it is ProjectsGridEntry.Ad }
+
+    companion object {
+        private const val KEPT_KEYS = 12
+
+        val Saver: Saver<ProjectsGridPlace, Any> = listSaver(
+            save = { listOf(it.index, it.offset, it.withAds, it.firstCard) + it.keys },
+            restore = {
+                ProjectsGridPlace(
+                    index = it[0] as Int,
+                    offset = it[1] as Int,
+                    withAds = it[2] as Boolean,
+                    firstCard = it[3] as String?,
+                    keys = it.drop(4).map { key -> key as String },
+                )
+            },
+        )
+    }
+}
+
+/** [height] is the height of the grid itself. */
+internal data class GridPosition(val index: Int, val offset: Int, val height: Int)
+
+/** The position of the grid once it is laid out with [entries], [columns] and [endPx] after them; null before. */
+private fun LazyGridState.positionIn(entries: List<ProjectsGridEntry>, columns: Int, endPx: Int): GridPosition? {
+    val index = firstVisibleItemIndex
+    val info = layoutInfo
+    val first = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return null
+    if (info.totalItemsCount != entries.size || info.maxSpan != columns) return null
+    if (info.afterContentPadding != endPx) return null
+    val entry = entries.getOrNull(index) ?: return null
+    if (entry !is ProjectsGridEntry.Ad && first.key != entry.key) return null
+    return GridPosition(index, firstVisibleItemScrollOffset, info.viewportSize.height)
+}
+
+/**
+ * Keeps [state] at [place] each time the items, the columns or the padding [end] after the items change, and records in
+ * [place] where the user scrolls.
+ */
+@Composable
+internal fun KeepProjectsGridPlace(
+    state: LazyGridState,
+    entries: List<ProjectsGridEntry>,
+    columns: Int,
+    end: Dp,
+    place: ProjectsGridPlace,
+) {
+    val endPx = with(LocalDensity.current) { end.roundToPx() }
+    // In composition: the grid is measured at the place in this same frame.
+    remember(state, entries, columns, endPx) {
+        place.restore(state, entries)
+        place
+    }
+    LaunchedEffect(state, entries, columns, endPx) {
+        var start: GridPosition? = null
+        var moved = false
+        snapshotFlow { state.positionIn(entries, columns, endPx) }.filterNotNull().collect { now ->
+            // Another height of the grid, as when the app's navigation bar goes, moves its end: no scroll either.
+            if (start == null || (now.height != start?.height && !state.isScrollInProgress)) {
+                start = now
+                moved = false
+            }
+            // The first position is the layout's own answer to the place asked for, not a scroll.
+            if (now != start || state.isScrollInProgress) moved = true
+            if (moved || place.keys.isEmpty()) place.record(entries, now.index, now.offset)
+        }
+    }
+}
diff --git a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreen.kt b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreen.kt
index 1844d1d..8ab328f 100644
--- a/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreen.kt
+++ b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreen.kt
@@ -289,6 +289,7 @@ fun ProjectsScreen(
     val duplicatingHostState = remember { SnackbarHostState() }
     val backupHostState = remember { SnackbarHostState() }
     val wide = isWideWindow()
+    val gridPlace = rememberSaveable(saver = ProjectsGridPlace.Saver) { ProjectsGridPlace() }
     InContentAds(projectsInContentAds()) {
         Box(
             modifier = modifier
@@ -337,6 +338,7 @@ fun ProjectsScreen(
                                 onProjectLongClick = onProjectLongClick,
                                 onThumbnailNeeded = onThumbnailNeeded,
                                 gridAds = gridAds,
+                                gridPlace = gridPlace,
                                 bottomPadding = padding.calculateBottomPadding(),
                                 wide = wide,
                             )
diff --git a/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/FakeProjectsAdSlots.kt b/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/FakeProjectsAdSlots.kt
index 34939d7..0b42234 100644
--- a/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/FakeProjectsAdSlots.kt
+++ b/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/FakeProjectsAdSlots.kt
@@ -6,10 +6,17 @@ import androidx.compose.foundation.layout.PaddingValues
 import androidx.compose.foundation.layout.size
 import androidx.compose.foundation.lazy.grid.LazyGridItemScope
 import androidx.compose.foundation.lazy.grid.LazyGridScope
+import androidx.compose.foundation.lazy.grid.items
 import androidx.compose.material3.MaterialTheme
 import androidx.compose.material3.Text
 import androidx.compose.runtime.Composable
+import androidx.compose.runtime.LaunchedEffect
+import androidx.compose.runtime.getValue
+import androidx.compose.runtime.mutableStateOf
 import androidx.compose.runtime.remember
+import androidx.compose.runtime.rememberUpdatedState
+import androidx.compose.runtime.setValue
+import androidx.compose.runtime.withFrameNanos
 import androidx.compose.ui.Alignment
 import androidx.compose.ui.Modifier
 import androidx.compose.ui.platform.testTag
@@ -21,6 +28,7 @@ import com.vgl.draw.animation.core.ads.BottomAdBarLayout
 import com.vgl.draw.animation.core.ads.NativeAdAssets
 import com.vgl.draw.animation.core.ads.NativeAdCard
 import com.vgl.draw.animation.core.ads.NativeAdSize
+import com.vgl.draw.animation.core.ads.inListAdPositions
 import com.vgl.draw.animation.core.ads.itemsWithFixedAds
 
 /** Tag of the fake native ad in the bottom bar's slot. */
@@ -55,12 +63,25 @@ val fakeBottomBarAssets = NativeAdAssets(
  * Ad slots with fixed ads (tests have no ads controller): a medium card under the empty state's buttons, the bottom
  * bar with a small card and no collapsible layer (MC-13: the screen has in-content ads), and a card after every 6
  * projects in the grid, [PROJECT_GRID_AD_HEIGHT] high, and a 300 x 250 dp box in the restoring dialog, drawn as the
- * design's MREC slot. [receivedColumns] is the column count the grid passed.
+ * design's MREC slot. [receivedColumns] is the column count the grid passed. The grid's cards come [lateFrames] frames
+ * after the screen and the space of the bottom bar [lateBarFrames] frames after it, as the real ones do; [adsOn] and
+ * [barOn] take them away.
  */
-class FakeProjectsAdSlots : ProjectsAdSlots {
+class FakeProjectsAdSlots(private val lateFrames: Int = 0, private val lateBarFrames: Int = 0) : ProjectsAdSlots {
+    var adsOn by mutableStateOf(true)
+    var barOn by mutableStateOf(true)
+
+    /** How often the grid was built without its ad cells. */
+    var builtWithoutAds = 0
+        private set
+
     var receivedColumns: Int? = null
         private set
 
+    /** The cards of the grid built last. */
+    var receivedCards: List<ProjectCardUi> = emptyList()
+        private set
+
     @Composable
     override fun EmptyAd(modifier: Modifier) {
         NativeAdCard(fakeEmptyAdAssets, NativeAdSize.MEDIUM, modifier)
@@ -68,42 +89,68 @@ class FakeProjectsAdSlots : ProjectsAdSlots {
 
     @Composable
     override fun BottomBar(content: @Composable (PaddingValues) -> Unit) {
+        val here = hereAfter(lateBarFrames) && barOn
+        val bar: @Composable (Modifier) -> Unit = {
+            NativeAdCard(fakeBottomBarAssets, NativeAdSize.SMALL, it.testTag(FAKE_BOTTOM_BAR_TAG))
+        }
         BottomAdBarLayout(
-            reservation = BottomAdBarDefaults.nativeReservation(),
-            slot = { NativeAdCard(fakeBottomBarAssets, NativeAdSize.SMALL, it.testTag(FAKE_BOTTOM_BAR_TAG)) },
+            reservation = if (here) BottomAdBarDefaults.nativeReservation() else 0.dp,
+            slot = if (here) bar else null,
             layer = null,
             content = content,
         )
     }
 
     @Composable
-    override fun rememberGridAds(): ProjectsGridAds = remember {
-        object : ProjectsGridAds {
-            override fun cards(
-                scope: LazyGridScope,
-                cards: List<ProjectCardUi>,
-                columns: Int,
-                itemContent: @Composable LazyGridItemScope.(ProjectCardUi) -> Unit,
-            ) {
-                receivedColumns = columns
-                scope.itemsWithFixedAds(
-                    items = cards,
-                    format = AdFormat.NATIVE_IN_COLLECTION,
-                    every = AdPlacement.PROJECTS_GRID.nativeEvery!!,
-                    columns = columns,
-                    key = { it.id.value },
-                    adContent = { slot ->
-                        NativeAdCard(
-                            fakeEmptyAdAssets,
-                            NativeAdSize.CARD,
-                            Modifier.testTag(fakeGridAdTag(slot)),
-                            cardHeight = PROJECT_GRID_AD_HEIGHT,
-                        )
-                    },
-                    itemContent = itemContent,
-                )
+    override fun rememberGridAds(): ProjectsGridAds {
+        val here by rememberUpdatedState(hereAfter(lateFrames))
+        return remember { gridAds { here && adsOn } }
+    }
+
+    private fun gridAds(shown: () -> Boolean): ProjectsGridAds = object : ProjectsGridAds {
+        override fun positions(cardCount: Int): List<Int> =
+            if (shown()) inListAdPositions(cardCount, AdPlacement.PROJECTS_GRID.nativeEvery!!) else emptyList()
+
+        override fun cards(
+            scope: LazyGridScope,
+            cards: List<ProjectCardUi>,
+            columns: Int,
+            itemContent: @Composable LazyGridItemScope.(ProjectCardUi) -> Unit,
+        ) {
+            receivedColumns = columns
+            receivedCards = cards
+            if (!shown()) {
+                builtWithoutAds++
+                scope.items(cards, key = { it.id.value }, itemContent = itemContent)
+                return
             }
+            scope.itemsWithFixedAds(
+                items = cards,
+                format = AdFormat.NATIVE_IN_COLLECTION,
+                every = AdPlacement.PROJECTS_GRID.nativeEvery!!,
+                columns = columns,
+                key = { it.id.value },
+                adContent = { slot ->
+                    NativeAdCard(
+                        fakeEmptyAdAssets,
+                        NativeAdSize.CARD,
+                        Modifier.testTag(fakeGridAdTag(slot)),
+                        cardHeight = PROJECT_GRID_AD_HEIGHT,
+                    )
+                },
+                itemContent = itemContent,
+            )
+        }
+    }
+
+    @Composable
+    private fun hereAfter(frames: Int): Boolean {
+        var here by remember { mutableStateOf(frames == 0) }
+        LaunchedEffect(Unit) {
+            repeat(frames) { withFrameNanos {} }
+            here = true
         }
+        return here
     }
 
     @Composable
diff --git a/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectsGridPlaceTest.kt b/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectsGridPlaceTest.kt
new file mode 100644
index 0000000..f0c77ed
--- /dev/null
+++ b/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectsGridPlaceTest.kt
@@ -0,0 +1,558 @@
+package com.vgl.draw.animation.feature.projects
+
+import android.content.res.Configuration
+import androidx.compose.foundation.layout.Box
+import androidx.compose.foundation.layout.fillMaxSize
+import androidx.compose.foundation.layout.size
+import androidx.compose.foundation.lazy.grid.LazyGridState
+import androidx.compose.foundation.lazy.grid.rememberLazyGridState
+import androidx.compose.material3.SnackbarHostState
+import androidx.compose.runtime.Composable
+import androidx.compose.runtime.CompositionLocalProvider
+import androidx.compose.runtime.getValue
+import androidx.compose.runtime.mutableStateOf
+import androidx.compose.runtime.referentialEqualityPolicy
+import androidx.compose.runtime.remember
+import androidx.compose.runtime.setValue
+import androidx.compose.ui.Modifier
+import androidx.compose.ui.geometry.Offset
+import androidx.compose.ui.platform.LocalConfiguration
+import androidx.compose.ui.semantics.SemanticsActions
+import androidx.compose.ui.test.junit4.StateRestorationTester
+import androidx.compose.ui.test.junit4.createComposeRule
+import androidx.compose.ui.test.onNodeWithTag
+import androidx.compose.ui.test.performScrollToIndex
+import androidx.compose.ui.test.performSemanticsAction
+import androidx.compose.ui.test.performTouchInput
+import androidx.compose.ui.test.swipeUp
+import androidx.compose.ui.unit.DpSize
+import androidx.compose.ui.unit.dp
+import androidx.test.ext.junit.runners.AndroidJUnit4
+import com.vgl.draw.animation.core.designsystem.theme.AppTheme
+import org.junit.Assert.assertEquals
+import org.junit.Assert.assertFalse
+import org.junit.Assert.assertNotEquals
+import org.junit.Assert.assertTrue
+import org.junit.Rule
+import org.junit.Test
+import org.junit.runner.RunWith
+import org.robolectric.annotation.Config
+import org.robolectric.annotation.GraphicsMode
+
+/** The project grid stays where the user left it, while its ad cells come later than the screen (plan T-074). */
+@RunWith(AndroidJUnit4::class)
+@GraphicsMode(GraphicsMode.Mode.NATIVE)
+@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
+class ProjectsGridPlaceTest {
+    @get:Rule
+    val composeRule = createComposeRule()
+
+    private val restoration = StateRestorationTester(composeRule)
+
+    /** The list of the next screen built; the one on screen keeps its own. */
+    private var nextCards: List<ProjectCardUi>? = null
+    private var cards by mutableStateOf((1..COUNT).map { readableCard(it) }, referentialEqualityPolicy())
+    private var area by mutableStateOf(DpSize(411.dp, 700.dp))
+    private var shownCards = cards
+    private lateinit var grid: LazyGridState
+
+    /** Overrides the width of the window: an unfolded phone or not; null is the window of the test. */
+    private var wide by mutableStateOf<Boolean?>(null)
+
+    @Composable
+    private fun Content(slots: ProjectsAdSlots) {
+        val window = Configuration(LocalConfiguration.current)
+        wide?.let {
+            window.screenWidthDp = if (it) 673 else 411
+            window.screenHeightDp = 841
+        }
+        CompositionLocalProvider(LocalConfiguration provides window) {
+            Screen(slots)
+        }
+    }
+
+    @Composable
+    private fun Screen(slots: ProjectsAdSlots) {
+        AppTheme(darkTheme = false) {
+            Box(Modifier.fillMaxSize()) {
+                Box(Modifier.size(area.width, area.height)) {
+                    ProjectsScreen(
+                        uiState = ProjectsUiState.List(
+                            remember(cards) {
+                                nextCards ?: cards
+                            },
+                            showSettingsButton = true,
+                        ),
+                        thumbnails = emptyMap(),
+                        snackbarHostState = remember { SnackbarHostState() },
+                        onNewProject = {},
+                        onProjectClick = {},
+                        onOpenLessons = {},
+                        onOpenSettings = {},
+                        onImport = {},
+                        gridState = rememberLazyGridState().also { grid = it },
+                        adSlots = slots,
+                    )
+                }
+            }
+        }
+    }
+
+    private fun show(slots: FakeProjectsAdSlots) {
+        restoration.setContent { Content(slots) }
+        composeRule.waitForIdle()
+    }
+
+    /** Key of the first item on screen, and how far it is scrolled off, in px. */
+    private fun place(): Pair<Any, Int> = composeRule.runOnIdle {
+        val first = grid.layoutInfo.visibleItemsInfo.first { it.index == grid.firstVisibleItemIndex }
+        first.key to grid.firstVisibleItemScrollOffset
+    }
+
+    private fun scrollTo(index: Int) {
+        composeRule.onNodeWithTag(ProjectsTestTags.GRID).performScrollToIndex(index)
+        composeRule.waitForIdle()
+    }
+
+    private fun scrollBy(dp: Float) {
+        composeRule.onNodeWithTag(ProjectsTestTags.GRID).performSemanticsAction(SemanticsActions.ScrollBy) {
+            it(0f, dp * composeRule.density.density)
+        }
+        composeRule.waitForIdle()
+    }
+
+    private fun assertEveryPlaceKept(extraDp: Float) {
+        val slots = FakeProjectsAdSlots(lateFrames = 2, lateBarFrames = 4)
+        show(slots)
+        val places = mutableSetOf<Any>()
+        val lost = mutableListOf<String>()
+        repeat(ENTRIES) { index ->
+            scrollTo(index)
+            if (extraDp != 0f) scrollBy(extraDp)
+            val before = place()
+            places += before
+            repeat(2) {
+                val without = slots.builtWithoutAds
+                restoration.emulateSavedInstanceStateRestore()
+                composeRule.waitForIdle()
+                assertTrue("the ads came late", slots.builtWithoutAds > without)
+                val after = place()
+                if (after != before) lost += "item $index: $before, now $after"
+            }
+        }
+        assertTrue("several places tried: $places", places.size >= MIN_PLACES)
+        assertTrue("${lost.size} lost:\n" + lost.joinToString("\n"), lost.isEmpty())
+    }
+
+    @Test
+    fun builtAgain_everyRow_twoColumns() = assertEveryPlaceKept(extraDp = 0f)
+
+    @Test
+    fun builtAgain_partOfARowOff_twoColumns() = assertEveryPlaceKept(extraDp = 205f)
+
+    @Test
+    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
+    fun builtAgain_partOfARowOff_threeColumns() {
+        area = DpSize(577.dp, 700.dp)
+        assertEveryPlaceKept(extraDp = 205f)
+    }
+
+    @Test
+    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
+    fun builtAgain_everyRow_threeColumns() {
+        area = DpSize(577.dp, 700.dp)
+        assertEveryPlaceKept(extraDp = 0f)
+    }
+
+    @Test
+    fun builtAgain_atTheEnd_barOnly() {
+        val slots = FakeProjectsAdSlots(lateBarFrames = 4)
+        slots.adsOn = false
+        show(slots)
+        scrollBy(END)
+        val before = place()
+        repeat(2) {
+            restoration.emulateSavedInstanceStateRestore()
+            composeRule.waitForIdle()
+            assertEquals(before, place())
+        }
+    }
+
+    /** Drawn in, a project is the first of the list; the screen was built again meanwhile. */
+    private fun backFromDrawing(id: String) {
+        val card = shownCards.first { it.id.value == id }
+        val before = shownCards
+        shownCards = listOf(card.copy(updatedAtMillis = 9_999L)) + (before - card)
+        nextCards = shownCards
+        restoration.emulateSavedInstanceStateRestore()
+        composeRule.waitForIdle()
+    }
+
+    /** The row the grid starts with, and how far it is scrolled off: the cards of a row change, the row does not. */
+    private fun row(): Pair<Int, Int> =
+        composeRule.runOnIdle { grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset }
+
+    private fun assertBackFromDrawing(atLeast: Int) {
+        val original = cards
+        show(FakeProjectsAdSlots(lateFrames = 2, lateBarFrames = 4))
+        var opened = 0
+        for (index in listOf(6, 9, 12, 14, 16)) {
+            var place = 0
+            do {
+                nextCards = null
+                cards = original.toList()
+                shownCards = cards
+                composeRule.waitForIdle()
+                scrollTo(index)
+                val before = row()
+                val seen = wholeCards()
+                backFromDrawing(seen[place])
+                opened++
+                val message = "item $index, opened card $place"
+                assertEquals(message, before, row())
+                val now = wholeCards()
+                assertTrue("$message: $seen, now $now", now.containsAll(seen - seen[place]))
+                place++
+            } while (place < seen.size)
+        }
+        assertTrue("cards opened: $opened", opened >= atLeast)
+    }
+
+    /** Whichever card was opened, the grid stays on its row and every other whole card is still on screen. */
+    @Test
+    fun backFromDrawing_twoColumns_sameRow() = assertBackFromDrawing(atLeast = 15)
+
+    @Test
+    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
+    fun backFromDrawing_threeColumns_sameRow() {
+        area = DpSize(577.dp, 700.dp)
+        assertBackFromDrawing(atLeast = 20)
+    }
+
+    /** One after the other without a scroll: the first card on screen, then others, then the first one again. */
+    @Test
+    fun backFromDrawing_manyInARow_sameRow() = assertManyInARow(FakeProjectsAdSlots(lateFrames = 2, lateBarFrames = 4))
+
+    /** As the app is without ads in the grid. */
+    @Test
+    fun backFromDrawing_manyInARow_noAds_sameRow() = assertManyInARow(FakeProjectsAdSlots().apply { adsOn = false })
+
+    /** At the end of a list without ads, the ads come before the space of the bottom bar: no card moves. */
+    @Test
+    fun adsComeBeforeTheBar_atTheEnd_sameCardsShow() {
+        val slots = FakeProjectsAdSlots()
+        slots.adsOn = false
+        // With 2 ad cells the last rows hold the same cards as without them.
+        cards = cards.take(18)
+        show(slots)
+        scrollBy(END)
+        val first = wholeCards().first()
+        val top = topOf(first)
+        slots.barOn = false
+        slots.adsOn = true
+        composeRule.waitForIdle()
+        assertNotEquals("control: the grid ends lower without the bar", top, topOf(first))
+        slots.barOn = true
+        composeRule.waitForIdle()
+        assertEquals("control: the ads are there", 2 + 18 + 2, grid.layoutInfo.totalItemsCount)
+        assertEquals(top, topOf(first))
+    }
+
+    /** The user scrolls before the ads are there and not after them: the place is counted with the ads all the same. */
+    @Test
+    fun scrolledBeforeTheAds_manyInARow_sameRow() = assertManyInARowAfterLateAds(index = 12)
+
+    @Test
+    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
+    fun scrolledBeforeTheAds_manyInARow_threeColumns_sameRow() {
+        area = DpSize(577.dp, 700.dp)
+        assertManyInARowAfterLateAds(index = 14)
+    }
+
+    /** Several projects drawn in before the ads are there: the cards on screen then stay when the ads come. */
+    @Test
+    fun manyInARowBeforeTheAds_sameCardOnTheFirstRow() = assertManyInARowBeforeTheAds(index = 12)
+
+    @Test
+    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
+    fun manyInARowBeforeTheAds_threeColumns_sameCardOnTheFirstRow() {
+        area = DpSize(577.dp, 700.dp)
+        assertManyInARowBeforeTheAds(index = 11)
+    }
+
+    private fun assertManyInARowBeforeTheAds(index: Int) {
+        val slots = FakeProjectsAdSlots(lateBarFrames = 4)
+        slots.adsOn = false
+        assertManyInARow(slots, index)
+        val (key, _) = place()
+        slots.adsOn = true
+        composeRule.waitForIdle()
+        assertEquals("control: the ads are there", ENTRIES, grid.layoutInfo.totalItemsCount)
+        assertOnFirstRow(key)
+    }
+
+    private fun assertManyInARowAfterLateAds(index: Int) {
+        val slots = FakeProjectsAdSlots(lateFrames = 2, lateBarFrames = 4)
+        slots.adsOn = false
+        assertManyInARow(slots, index) {
+            assertEquals("control: no ads yet", COUNT + 2, grid.layoutInfo.totalItemsCount)
+            slots.adsOn = true
+            composeRule.waitForIdle()
+            assertEquals("control: the ads are there", ENTRIES, grid.layoutInfo.totalItemsCount)
+        }
+    }
+
+    private fun assertManyInARow(slots: FakeProjectsAdSlots, index: Int = 12, afterScroll: () -> Unit = {}) {
+        show(slots)
+        scrollTo(index)
+        afterScroll()
+        val before = row()
+        for (place in listOf(0, 2, 0, 1, 0)) {
+            val last = shownCards.first()
+            val id = wholeCards()[place]
+            backFromDrawing(id)
+            assertEquals("control: the list on screen", listOf(id, last.id.value), firstCards(slots))
+            assertEquals("opened card $place", before, row())
+        }
+    }
+
+    /** The first two projects of the list the grid was built with. */
+    private fun firstCards(slots: FakeProjectsAdSlots): List<String> = slots.receivedCards.take(2).map { it.id.value }
+
+    /** The ad cell on the first row does not come back: the grid stays at the cards after it, not at the top. */
+    @Test
+    fun backFromDrawing_cardAfterTheAd_adsGone() {
+        val slots = FakeProjectsAdSlots()
+        show(slots)
+        scrollTo(FIRST_AD)
+        assertFalse("an ad cell is first", place().first is String)
+        slots.adsOn = false
+        val other = wholeCards()[1]
+        backFromDrawing(wholeCards()[0])
+        assertTrue("$other in ${wholeCards()}", other in wholeCards())
+    }
+
+    /** The first card on screen is deleted: the place is at the card after it, also in a screen built again. */
+    @Test
+    fun firstCardDeleted_thenBuiltAgain_nextCardFirst() {
+        show(FakeProjectsAdSlots(lateFrames = 2, lateBarFrames = 4))
+        scrollTo(14)
+        val (gone, next) = wholeCards()
+        cards = cards.filter { it.id.value != gone }
+        shownCards = cards
+        composeRule.waitForIdle()
+        val before = place()
+        restoration.emulateSavedInstanceStateRestore()
+        composeRule.waitForIdle()
+        assertEquals(before, place())
+        assertTrue("$next in ${wholeCards()}", next in wholeCards())
+    }
+
+    /** Fewer projects than the place counts: the grid shows its end, and the next screen too. */
+    @Test
+    fun manyDeleted_atTheEnd_endShows() {
+        show(FakeProjectsAdSlots(lateFrames = 2, lateBarFrames = 4))
+        scrollBy(END)
+        cards = cards.take(10)
+        composeRule.waitForIdle()
+        scrollBy(END)
+        val end = place()
+        restoration.emulateSavedInstanceStateRestore()
+        composeRule.waitForIdle()
+        assertEquals(end, place())
+        assertEquals(testProjectId(10).value, wholeCards().last())
+    }
+
+    /** Folded and unfolded at the top of the list: the top still shows, with the "New animation" button of a phone. */
+    @Test
+    fun fold_atTheTop_staysAtTheTop() {
+        wide = true
+        val slots = FakeProjectsAdSlots(lateFrames = 2, lateBarFrames = 4)
+        show(slots)
+        for (now in listOf(false, true, false)) {
+            wide = now
+            // Ads gone for good the last times: the place is not waiting for them.
+            slots.adsOn = slots.adsOn && !now
+            restoration.emulateSavedInstanceStateRestore()
+            composeRule.waitForIdle()
+            assertEquals("wide $now", 0 to 0, row())
+        }
+    }
+
+    @Test
+    fun fold_inTheMiddle_sameCardOnTheFirstRow() {
+        show(FakeProjectsAdSlots(lateFrames = 2, lateBarFrames = 4))
+        scrollTo(12)
+        val (key, _) = place()
+        wide = true
+        restoration.emulateSavedInstanceStateRestore()
+        composeRule.waitForIdle()
+        assertOnFirstRow(key)
+    }
+
+    /** Unfolded and folded again without a scroll: the same place. */
+    @Test
+    fun foldAndBack_samePlace() {
+        show(FakeProjectsAdSlots(lateFrames = 2, lateBarFrames = 4))
+        for (index in listOf(6, 9, 12, 14, 16)) {
+            scrollTo(index)
+            val before = place()
+            for (now in listOf(true, false)) {
+                wide = now
+                restoration.emulateSavedInstanceStateRestore()
+                composeRule.waitForIdle()
+            }
+            assertEquals("scrolled to item $index", before, place())
+        }
+    }
+
+    private fun assertOnFirstRow(key: Any) {
+        val visible = composeRule.runOnIdle { grid.layoutInfo.visibleItemsInfo }
+        val top = visible.first { it.index == grid.firstVisibleItemIndex }.offset.y
+        assertEquals("$key is on the first row", top, visible.first { it.key == key }.offset.y)
+    }
+
+    /** The ads come under the user's finger: the drag goes on from where it is. */
+    @Test
+    fun adsComeDuringADrag_dragGoesOn() {
+        val slots = FakeProjectsAdSlots()
+        slots.adsOn = false
+        show(slots)
+        scrollTo(6)
+        val gridNode = composeRule.onNodeWithTag(ProjectsTestTags.GRID)
+        gridNode.performTouchInput {
+            down(center)
+            moveBy(Offset(0f, -DRAG_PX))
+            moveBy(Offset(0f, -DRAG_PX))
+        }
+        composeRule.waitForIdle()
+        slots.adsOn = true
+        composeRule.waitForIdle()
+        val card = wholeCards().first()
+        val top = topOf(card)
+        gridNode.performTouchInput { moveBy(Offset(0f, -DRAG_PX)) }
+        composeRule.waitForIdle()
+        assertEquals(top - DRAG_PX, topOf(card).toFloat(), 2f)
+        gridNode.performTouchInput { up() }
+    }
+
+    private fun topOf(key: String): Int =
+        composeRule.runOnIdle { grid.layoutInfo.visibleItemsInfo.first { it.key == key }.offset.y }
+
+    @Test
+    fun barGoesAndComesBack_atTheEnd_samePlace() {
+        val slots = FakeProjectsAdSlots()
+        show(slots)
+        scrollBy(END)
+        val before = place()
+        slots.barOn = false
+        composeRule.waitForIdle()
+        assertNotEquals("the grid ends lower without the bar", before, place())
+        slots.barOn = true
+        composeRule.waitForIdle()
+        assertEquals(before, place())
+    }
+
+    /** The app's navigation bar goes while the drawing screen opens over the list: no scroll of the user. */
+    @Test
+    fun higherWhileLeaving_atTheEnd_samePlaceBack() {
+        show(FakeProjectsAdSlots(lateFrames = 2, lateBarFrames = 4))
+        scrollBy(END)
+        val before = place()
+        val whole = area
+        area = DpSize(whole.width, whole.height + 80.dp)
+        composeRule.waitForIdle()
+        assertNotEquals("the higher grid ends elsewhere", before, place())
+        area = whole
+        restoration.emulateSavedInstanceStateRestore()
+        composeRule.waitForIdle()
+        assertEquals(before, place())
+    }
+
+    /** An ad cell is the first item and goes: the card after it is first; the cell comes back: the cell again. */
+    @Test
+    fun adCellFirst_goesAndComesBack() {
+        val slots = FakeProjectsAdSlots()
+        show(slots)
+        scrollTo(FIRST_AD)
+        scrollBy(30f)
+        val before = place()
+        assertFalse("an ad cell is first: $before", before.first is String)
+        slots.adsOn = false
+        composeRule.waitForIdle()
+        assertEquals(testProjectId(7).value to 0, place())
+        slots.adsOn = true
+        composeRule.waitForIdle()
+        assertEquals(before, place())
+    }
+
+    /** The user scrolls before the ads are there: the ads do not pull the list back to the old place. */
+    @Test
+    fun scrolledBeforeTheAds_notPulledBack() {
+        val slots = FakeProjectsAdSlots()
+        show(slots)
+        scrollTo(16)
+        slots.adsOn = false
+        restoration.emulateSavedInstanceStateRestore()
+        composeRule.waitForIdle()
+        scrollTo(6)
+        val (key, _) = place()
+        slots.adsOn = true
+        composeRule.waitForIdle()
+        assertOnFirstRow(key)
+    }
+
+    /** The ads come while the list still rolls after a swipe: it is not stopped. */
+    @Test
+    fun adsComeDuringAFling_flingGoesOn() {
+        val slots = FakeProjectsAdSlots()
+        slots.adsOn = false
+        show(slots)
+        composeRule.mainClock.autoAdvance = false
+        composeRule.onNodeWithTag(ProjectsTestTags.GRID).performTouchInput { swipeUp(durationMillis = 80) }
+        composeRule.mainClock.advanceTimeByFrame()
+        assertTrue("the list rolls", grid.isScrollInProgress)
+        slots.adsOn = true
+        repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
+        assertTrue("the ads are in the grid", grid.layoutInfo.totalItemsCount == ENTRIES)
+        assertTrue("the list still rolls", grid.isScrollInProgress)
+    }
+
+    /** A copy comes first in the list while the user looks at its top: the top still shows. */
+    @Test
+    fun newProject_atTheTop_staysAtTheTop() {
+        show(FakeProjectsAdSlots())
+        assertEquals("new" to 0, place())
+        cards = listOf(readableCard(COUNT + 1)) + cards
+        composeRule.waitForIdle()
+        assertEquals("new" to 0, place())
+        // Control: further down, the same card stays first on screen.
+        scrollTo(6)
+        val before = place()
+        cards = listOf(readableCard(COUNT + 2)) + cards
+        composeRule.waitForIdle()
+        assertOnFirstRow(before.first)
+    }
+
+    /** Ids of the cards wholly on screen, above the bottom bar, in the order of the grid. */
+    private fun wholeCards(): List<String> = composeRule.runOnIdle {
+        val info = grid.layoutInfo
+        val end = info.viewportEndOffset - info.afterContentPadding
+        info.visibleItemsInfo
+            .filter { it.offset.y >= 0 && it.offset.y + it.size.height <= end }
+            .mapNotNull { it.key as? String }
+            .filter { it != "new" && it != "header" }
+    }
+
+    private companion object {
+        /** "New animation", the header, 20 cards, 3 ad cells. */
+        const val COUNT = 20
+        const val ENTRIES = 25
+        const val MIN_PLACES = 5
+
+        /** Place of the first ad cell in the grid: after the two fixed items and six cards. */
+        const val FIRST_AD = 8
+        const val END = 10_000f
+        const val DRAG_PX = 90f
+    }
+}
```

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Tạo | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsGridPlace.kt` | Nhớ và áp lại chỗ đang xem |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsAds.kt` | `ProjectsGridAds.positions` |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectCard.kt` | `ProjectGrid` gọi `KeepProjectsGridPlace` |
| Sửa | `feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsScreen.kt` | Giữ `ProjectsGridPlace` qua lần dựng lại |
| Sửa | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/FakeProjectsAdSlots.kt` | Ô và thanh đáy giả đến muộn, tắt bật được |
| Tạo | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectsGridPlaceTest.kt` | 27 test |

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không có
- Quảng cáo: Không thêm, bớt hay di chuyển vị trí; chỉ đọc chỗ của ô `projects_grid` đã có
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có. Đã chạy thử (mục 4.1).

### 3.5. Hành vi đã có bị đổi

`scripts/existing-tests.py` đã chạy: 380 test dùng tên hay tag của các file, 3 test nhóm "Cần xem trước", 4 test nhóm "Nên xem". Cả bảy không khẳng định điều gì về chỗ cuộn sau khi dựng lại; chúng đo chiều cao ô quảng cáo, menu, hộp thoại, màu và chữ.

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Vị trí cuộn còn sau khi dựng lại, không có quảng cáo | Không đổi | `ProjectsScreenTest.scrollPosition_survivesRestore` | Giữ |
| Nhân bản xong thì cuộn về đầu | Không đổi: "Đang kéo hay danh sách còn trôi thì không áp" | `ProjectMenuTest.scrollToTop_scrollsGridToFirstCard` | Giữ |
| Gập và mở máy thì danh sách ở cùng dự án, ở đầu thì vẫn ở đầu | Không đổi: "đang ở đầu danh sách" | `ProjectsUnfoldedTest`, `AppNavHostFoldTest` | Giữ |
| Chỗ và số ô quảng cáo trong lưới | Không đổi: "Lưới vẫn vẽ bằng `itemsWithInListAds`" | `ProjectsAdsTest` | Giữ |

Mọi test có sẵn của `:feature:projects` qua với code thử, không sửa câu nào. `FakeProjectsAdSlots` có tham số mặc định nên các test đang dùng nó không đổi.

## 4. Kiểm thử

Khung `w411dp-h891dp-xxhdpi`, lưới trong vùng 411 × 700 dp, 20 dự án và 3 ô quảng cáo. Ô giả đến sau hai khung hình, thanh đáy giả sau bốn. `StateRestorationTester` dựng lại màn.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-2, giữ chỗ: mọi hàng, hai cột | Compose UI test | `ProjectsGridPlaceTest.builtAgain_everyRow_twoColumns`: cuộn tới lần lượt 25 mục, mỗi chỗ dựng lại hai lần; mục đầu và độ lệch y nguyên; đối chứng: lưới có dựng lúc chưa có ô. Trên code hiện tại 22 lần lệch |
| KB-2, giữ chỗ: hàng đầu cuộn dở | Compose UI test | `ProjectsGridPlaceTest.builtAgain_partOfARowOff_twoColumns`, `builtAgain_partOfARowOff_threeColumns`: như trên, cuộn thêm 205 dp. Trên code hiện tại 30 và 34 lần lệch |
| KB-2, giữ chỗ: ba cột | Compose UI test | `ProjectsGridPlaceTest.builtAgain_everyRow_threeColumns`, khung `w673dp-h841dp-xxhdpi`. Trên code hiện tại 22 lần lệch |
| KB-2, giữ chỗ: gập, mở máy | Compose UI test | `ProjectsGridPlaceTest.fold_atTheTop_staysAtTheTop` (cả khi quảng cáo mất hẳn), `fold_inTheMiddle_sameCardOnTheFirstRow`, `foldAndBack_samePlace` |
| KB-2, giữ chỗ: cuối danh sách, lề đáy đến muộn hay mất rồi có lại | Compose UI test | `ProjectsGridPlaceTest.builtAgain_atTheEnd_barOnly`, `barGoesAndComesBack_atTheEnd_samePlace` |
| Như trên: thanh điều hướng của app biến mất khi mở màn vẽ | Compose UI test | `ProjectsGridPlaceTest.higherWhileLeaving_atTheEnd_samePlaceBack` |
| KB-2, quay về từ màn vẽ, dự án vừa vẽ lên đầu | Compose UI test | `ProjectsGridPlaceTest.backFromDrawing_twoColumns_sameRow`, `backFromDrawing_threeColumns_sameRow`: ở năm chỗ cuộn, mở lần lượt mọi thẻ thấy trọn; hàng đầu và độ lệch không đổi, mọi thẻ khác thấy trọn lúc trước vẫn thấy trọn |
| Như trên: mở nhiều dự án liên tiếp, không cuộn | Compose UI test | `ProjectsGridPlaceTest.backFromDrawing_manyInARow_sameRow`, `backFromDrawing_manyInARow_noAds_sameRow`: năm lần, gồm thẻ đầu ba lần; đối chứng: thẻ vừa mở đứng đầu danh sách, thẻ mở trước đó đứng thứ hai. Với bản code thử đầu tiên thì nhảy về đầu |
| Như trên, người dùng cuộn trước khi quảng cáo đến (bản 2) | Compose UI test | `ProjectsGridPlaceTest.scrolledBeforeTheAds_manyInARow_sameRow`, `scrolledBeforeTheAds_manyInARow_threeColumns_sameRow`: như trên, ô quảng cáo đến sau lần cuộn; đối chứng: số mục của lưới trước và sau khi ô đến. Với code của bản 1: hàng đầu nhảy từ 12 sang 14 (hai cột), từ 14 sang 17 (ba cột) |
| Mở nhiều dự án khi quảng cáo chưa đến, rồi quảng cáo đến (bản 2) | Compose UI test | `ProjectsGridPlaceTest.manyInARowBeforeTheAds_sameCardOnTheFirstRow`, `manyInARowBeforeTheAds_threeColumns_sameCardOnTheFirstRow`: thẻ ở hàng đầu vẫn ở hàng đầu. Cả hai đỏ với code của bản 1 |
| Ở cuối danh sách, quảng cáo đến trước lề của thanh đáy (bản 2) | Compose UI test | `ProjectsGridPlaceTest.adsComeBeforeTheBar_atTheEnd_sameCardsShow`: 18 dự án, thẻ trọn đầu tiên không xê dịch |
| Như trên: ô quảng cáo đứng đầu không quay lại | Compose UI test | `ProjectsGridPlaceTest.backFromDrawing_cardAfterTheAd_adsGone` |
| Xóa thẻ đầu đang thấy rồi dựng lại | Compose UI test | `ProjectsGridPlaceTest.firstCardDeleted_thenBuiltAgain_nextCardFirst` |
| Ở cuối danh sách, xóa nhiều dự án rồi dựng lại | Compose UI test | `ProjectsGridPlaceTest.manyDeleted_atTheEnd_endShows` |
| Ô quảng cáo đang đứng đầu thì tắt, rồi bật lại | Compose UI test | `ProjectsGridPlaceTest.adCellFirst_goesAndComesBack` |
| Người dùng cuộn trước khi quảng cáo đến | Compose UI test | `ProjectsGridPlaceTest.scrolledBeforeTheAds_notPulledBack` |
| Quảng cáo đến khi đang kéo hay danh sách còn trôi | Compose UI test | `ProjectsGridPlaceTest.adsComeDuringADrag_dragGoesOn`, `adsComeDuringAFling_flingGoesOn` |
| Dự án mới lên đầu: đang ở đầu thì vẫn ở đầu, đang ở dưới thì thẻ đang thấy không đổi hàng | Compose UI test | `ProjectsGridPlaceTest.newProject_atTheTop_staysAtTheTop` |
| KB-2, giữ chỗ với quảng cáo thật | Kiểm tra thủ công (máy thật: quảng cáo thật) | Bản staging, ít nhất 15 dự án, bật `is_show_projects_grid` và `is_show_projects_bottom`. Cuộn tới giữa và tới cuối danh sách; mỗi chỗ: xoay máy rồi xoay lại; mở một dự án, vẽ một nét, Back. Các thẻ đang xem vẫn trên màn |

**Ngoại lệ viết test trước:** Mười test qua ngay trên khung rỗng, vì chúng chặn lỗi mà cách sửa có thể gây ra chứ không kiểm lỗi cũ. Chín test đã đỏ với một đột biến của code thật:

- `backFromDrawing_manyInARow_sameRow`, `backFromDrawing_manyInARow_noAds_sameRow`: chỉ đi theo khóa;
- `scrolledBeforeTheAds_manyInARow_sameRow`, `manyInARowBeforeTheAds_sameCardOnTheFirstRow`, `manyInARowBeforeTheAds_threeColumns_sameCardOnTheFirstRow`: code của bản 1;
- `backFromDrawing_cardAfterTheAd_adsGone`: không bỏ qua dự án vừa lên đầu;
- `scrolledBeforeTheAds_notPulledBack`, `newProject_atTheTop_staysAtTheTop`: chỉ ghi chỗ lần đầu;
- `adsComeDuringAFling_flingGoesOn`: áp cả khi danh sách còn trôi.

Test thứ mười, `adsComeDuringADrag_dragGoesOn`, không đỏ với đột biến nào đã thử (ở T-051 cũng vậy).

### 4.1. Chạy thử

Không bắt buộc (E dưới 2), nhưng đã chạy ngày 2027-01-02 trên `fe22fa5`, phiên cloud Linux, không commit lên GitHub.

- **Trên code hiện tại:** lỗi tái hiện được: bốn test `builtAgain_*` đỏ, số lần lệch ghi ở mục 4. Ví dụ hai cột: đang xem từ dự án 12, dựng lại thì mục đầu là dự án 13, lệch 260 px.
- **Trên khung rỗng:** 22 test, 15 đỏ đúng lý do, 7 qua (ngoại lệ ở trên).
- **Code thử:** mọi test của `:feature:projects` qua, không test cũ nào đỏ hay phải sửa.
- **Bản code thử đầu tiên** (chỉ đi theo khóa, có luật "dự án lên đầu"): 7 trong 22 test đỏ, đúng các lỗi mà rà soát nêu.
- **Đột biến:** bảy đột biến, mỗi đột biến làm đỏ ít nhất một test: bốn cái của bản 1 ở mục 4, khung rỗng, bỏ luật "đang ở đầu" (`fold_atTheTop_staysAtTheTop` đỏ), chỉ dùng số thứ tự (`adCellFirst_goesAndComesBack` đỏ).
- **`scripts/check.sh`** trên code thử: chạy thành hai phần cùng lúc trong hai worktree của cùng commit. Phần Gradle: QUA, "Test JVM: 5251 test, 0 lỗi. Ảnh screenshot: 290". Phần test của script: lần đầu đỏ một test chập chờn đã biết, không liên quan (bài học L-038); chạy lại cả phần đó thì qua.

**Bản 2**, chạy ngày 2027-01-02 trên `b44e56d`, máy dev macOS, không commit lên GitHub:

- **Code của bản 1:** 27 test, 4 đỏ: hai test `scrolledBeforeTheAds_manyInARow_*` (hàng đầu từ 12 sang 14 ở hai cột, từ 14 sang 17 ở ba cột, khi mở thẻ thứ ba đang thấy) và hai test `manyInARowBeforeTheAds_*`.
- **Khung rỗng:** 27 test, 17 đỏ, 10 qua (ngoại lệ ở mục 4).
- **Code thử bản 2:** 27 test qua.
- **Đột biến** "ghi chỗ theo lưới đã xếp, thay cho chỗ định áp": `adsComeBeforeTheBar_atTheEnd_sameCardsShow` đỏ, thẻ lệch 366 px. Các đột biến của bản 1 không chạy lại.
- **`scripts/check.sh`:** chạy thành hai phần cùng lúc trong hai worktree. Phần Gradle: QUA, "Test JVM: 5256 test, 0 lỗi. Ảnh screenshot: 290". Phần test của script: QUA, chạy trên commit ngay trước lần sửa code cuối, lần sửa đó chỉ chạm hai file của `:feature:projects`.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không đổi vị trí, định dạng hay nhịp quảng cáo.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Bốn file code của một module, thêm một hàm vào interface `ProjectsGridAds` |
| B. Độ rõ của yêu cầu | 2 | Spec đã có tiêu chí (câu hỏi 1), nhưng chưa nói tới lúc quảng cáo đến muộn hay bị tắt; giữ điểm của bản 1 |
| C. Khả năng kiểm chứng tự động | 1 | Mọi ca có test JVM với ô quảng cáo giả; quảng cáo thật phải xem trên máy |
| D. Ảnh hưởng chéo | 1 | Dựa vào `InListAds.positions` và `keepSpaceWhenPoolEmpty` của `:core:ads`, không sửa |
| E. Độ mới của kỹ thuật | 1 | Biến thể của `LessonsGridPlace` |
| **Tổng** | 7 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có.
- Task khác trong sprint có thể xung đột: không thấy ticket nào đang chờ sửa các file này.
- Đề xuất thứ tự chạy: độc lập, xếp đâu cũng được.

## 7. Điều kiện dừng riêng

Phải đổi chỗ, số ô hay khóa của ô quảng cáo, hoặc phải sửa `:core:ads` để test qua thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Thêm câu này vào spec dự án, KB-2, tiêu chí chấp nhận?** "Khi màn dựng lại (xoay máy, quay về từ màn vẽ) thì danh sách ở đúng chỗ người dùng đang xem." Spec đang `confirmed` và chưa nói gì về vị trí cuộn; mới chỉ có câu cho lúc quay về từ Cài đặt (KB-11).
   - Đề xuất của AI: thêm. Anh đồng ý thì AI ghi vào spec cùng lúc ghi duyệt plan này.
   - Trả lời: Thêm (anh Nhật, 2027-01-02).
2. **Vẽ xong một dự án ở giữa danh sách rồi quay về: đứng yên ở chỗ đang xem, hay về đầu danh sách để thấy thẻ vừa vẽ?** KB-2 chỉ nói thẻ đó đứng đầu danh sách, không nói danh sách có cuộn lên không.
   - Đề xuất của AI: đứng yên, như hiện nay. Về đầu thì mất chỗ đang tìm khi có nhiều dự án. Nhược điểm: người dùng không thấy ngay thẻ vừa vẽ, phải cuộn lên. Nếu chọn về đầu danh sách thì plan phải đổi: cuộn về đầu khi quay lại từ màn vẽ, bỏ các test mở dự án rồi quay về, và câu ở câu hỏi 1 chỉ còn nói về xoay máy.
   - Trả lời: Đứng yên (anh Nhật, 2027-01-02).
3. **Gộp phần giữ chỗ của màn Bài học và danh sách dự án thành một phần chung không?** Phần theo dõi cuộn (khoảng 50 dòng) giống nhau; cách nhớ và áp lại chỗ thì khác, vì thứ tự bài học không đổi còn thứ tự dự án thì có. Nơi hợp lý là `:core:designsystem`, vì feature không được phụ thuộc nhau.
   - Đề xuất của AI: chưa, giữ hai bản. Gộp thì phải sửa lại màn Bài học đang chạy tốt và chạm module dùng chung (rủi ro Cao, cần duyệt chéo). Có màn thứ ba cần thì mở ticket gộp.
   - Trả lời: Chưa, giữ hai bản (anh Nhật, 2027-01-02).

**Rà soát độc lập (2027-01-02, agent mới, chỉ đọc, cả code thử):** 2 chặn, 5 nên sửa, 6 ghi chú trên bản đầu.

- Hai điểm chặn: mở hai dự án liên tiếp mà không cuộn thì danh sách nhảy về đầu; gập máy khi đang ở đầu danh sách thì nút "New animation" bị khuất. Đã sửa bằng cách nhớ số thứ tự hàng, mỗi lỗi có test.
- Năm điểm nên sửa: plan nói sai rằng đổi tên đưa dự án lên đầu; xóa thẻ đầu rồi dựng lại vẫn lệch; nháy về đầu khi ô quảng cáo đứng trước thẻ vừa vẽ; thiếu test ba cột cuộn dở, đổi số cột, kéo tay; test quay về từ màn vẽ còn yếu. Đã sửa cả năm.

**Rà soát lại phần sửa (2027-01-02, cùng agent):** 0 chặn, 1 nên sửa, 5 ghi chú. Điểm nên sửa: test mở nhiều dự án liên tiếp không dồn thay đổi. Đã sửa và thử với bản code đầu tiên: test đỏ. Hai ca lệch hiếm ở các ghi chú đã ghi vào mục 3.1.

**Rà soát độc lập trước khi merge bản 1 (2027-01-02, agent mới, chỉ đọc):** 0 chặn, 1 nên sửa, 4 ghi chú. Lần sửa test cuối đạt. Điểm nên sửa là lỗi trôi dần khi cuộn trước lúc quảng cáo đến; bản 2 sửa nó.

**Rà soát độc lập bản 2 (2027-01-02, agent mới, chỉ đọc, cả code thử):** 0 chặn, 2 nên sửa, 7 ghi chú. Mở nhiều dự án trước khi quảng cáo đến thì danh sách vẫn nhảy: đã sửa code, thêm hai test. Ô quảng cáo bị tắt hẳn thì danh sách trôi dần: ghi vào mục 3.1, không sửa vì hiếm. Các ghi chú về chữ và về đối chứng của test đã sửa.

**Rà soát lại bản 2 (2027-01-02, cùng agent):** 0 chặn, 0 nên sửa, 3 ghi chú. Một ghi chú về chữ ở mục 3.1 đã sửa; hai ghi chú kia không cần sửa.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

Phiên bản 1:

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật
- **Ghi chú:** Duyệt ngày 2027-01-02, trong phiên, AI ghi theo lời anh Nhật: "Đồng ý duyệt toàn bộ.", trả lời câu hỏi: "Anh có duyệt plan T-074 (#212) theo ba đề xuất trên không?"

Phiên bản 2:

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật
- **Ghi chú:** Duyệt ngày 2027-01-02, trong phiên, AI ghi theo lời anh Nhật: "Duyệt toàn bộ theo đề xuất của AI, không cần hỏi thêm.", trả lời câu hỏi: "Anh có duyệt plan T-074 bản 2 (#214), gồm cả giới hạn trên, và cho tôi merge PR này khi CI xanh không?"

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối, trên nhánh báo cáo của phiên (auto-run.md, bước 10). -->
