---
ticket: T-074
title: Danh sách dự án giữ đúng chỗ khi màn dựng lại
status: draft
version: 1
risk_score: 5
risk_level: medium
token_estimate: 5.9M         # trung vị cỡ S của scripts/token-usage.py estimate (21 task)
blocking_points: []
run_order:
reviewer:
cross_reviewer:
approved_at:
lane:
---

# PLAN T-074: DANH SÁCH DỰ ÁN GIỮ ĐÚNG CHỖ KHI MÀN DỰNG LẠI

## 1. Tóm tắt

Lỗi có thật: dựng lại màn thì danh sách dự án trôi lên một tới vài hàng, từ khoảng dự án thứ 12 trở đi khi có ô quảng cáo, và ở cuối danh sách khi có thanh quảng cáo ở đáy. Sửa theo cách màn Bài học đã làm: nhớ dự án đầu tiên đang thấy thay cho số thứ tự, và áp lại mỗi khi ô quảng cáo hay lề đáy đến. Có thêm một luật riêng cho danh sách dự án, vì dự án vừa vẽ xong nhảy lên đầu. Code thử đã chạy và nằm trong plan.

## 2. Hiểu yêu cầu

Ticket xử lý kịch bản sau trong `features/projects/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-2 (câu đề xuất thêm vào spec, câu hỏi 1) | Khi màn dựng lại (xoay máy, quay về từ màn vẽ) thì danh sách ở đúng chỗ người dùng đang xem | Mục đầu đang thấy và độ cuộn lệch của nó y nguyên. Dự án vừa vẽ nhảy lên đầu thì các thẻ khác đang thấy vẫn ở trên màn |
| KB-2, tiêu chí 6 | Khi từ màn vẽ quay về danh sách thì thẻ của dự án đó đứng đầu, ảnh thu nhỏ và số khung đúng với nội dung vừa vẽ | Không đổi. Thẻ đứng đầu danh sách, còn chỗ đang xem không chạy theo nó (câu hỏi 2) |

Thiết kế tham chiếu: Không có thiết kế riêng. Giao diện không đổi.

ADR liên quan: ADR-0001 (phụ thuộc module), ADR-0031 (mục 3.5), ADR-0045 (quảng cáo).

## 3. Giải pháp

### 3.1. Cách làm

Chỉ sửa `:feature:projects`. Không đổi cơ chế của `:core:ads`, vị trí hay nhịp quảng cáo.

**Nguyên nhân.** Lưới lưu chỗ cuộn bằng số thứ tự, tính cả ô quảng cáo. Khung hình đầu của màn dựng lại chưa có ô quảng cáo, nên số đó trỏ vào thẻ ở dưới; lề của thanh đáy còn đến muộn hơn, nên ở cuối danh sách lưới bị kéo lên.

**Cách sửa**, theo `LessonsGridPlace.kt` của T-051:

1. `projectsGridEntries` liệt kê mục của lưới theo đúng thứ tự: hai mục cố định (`new`, `header`; màn rộng thì `header`, `new`), thẻ, ô quảng cáo. Chỗ của ô lấy từ hàm mới `ProjectsGridAds.positions(cardCount)`; bản thật gọi `InListAds.positions`. Lưới vẫn vẽ bằng `itemsWithInListAds` như cũ.
2. `ProjectsGridPlace`, giữ bằng `rememberSaveable` ở `ProjectsScreen`, ngoài mọi nhánh, nhớ khóa của mục đầu, độ lệch cuộn, dự án đầu tiên và dự án kế tiếp. Chỉ ghi khi người dùng cuộn, không ghi khi lưới tự xếp lại.
3. `KeepProjectsGridPlace` áp lại chỗ đó ngay trong khung hình mà danh sách mục, số cột hay lề đáy đổi. Đang kéo hay danh sách còn trôi thì không áp.

Khóa của ô quảng cáo trong lưới là kiểu `internal` của `:core:ads`, nên ô được nhận ra bằng vị trí, không bằng khóa. Điều này đúng vì `PROJECTS_GRID` giữ chỗ cho ô trống (`keepSpaceWhenPoolEmpty`): số ô trong lưới luôn bằng số ô mà `positions` trả.

**Luật riêng của danh sách dự án.** Dự án được vẽ hay đổi tên thì nhảy lên đầu. Nếu đó chính là thẻ đầu đang thấy, đi theo khóa của nó sẽ kéo danh sách về đầu. Khi đó chỗ đang xem tính theo dự án kế tiếp. Thẻ đang xem vốn đã là dự án đầu thì không áp dụng.

**Không làm:** chuyển `LessonsGridPlace` và bản mới thành một phần chung (câu hỏi 3); sửa hai ca lệch rất hiếm mà T-051 đã chấp nhận (chiều cao đổi giữa lúc kéo, bề rộng đổi khi ở cuối danh sách).

**Code thử** (trên `fe22fa5`; chép khối dưới ra một tệp tạm rồi `git apply`). Bước 3 lấy mọi tệp, trừ thân của `restore` trong `KeepProjectsGridPlace`: thay dòng `place.restore(state, entries)` bằng `Unit` thì có khung rỗng. Bước 4 trả lại dòng đó.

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
index 0000000..f2f8417
--- /dev/null
+++ b/feature/projects/src/main/kotlin/com/vgl/draw/animation/feature/projects/ProjectsGridPlace.kt
@@ -0,0 +1,141 @@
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
+        override val key get() = "ad_$slot"
+    }
+}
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
+ * Where the user left the project grid: the key of the first item and how far it is scrolled off. It changes only when
+ * the grid moves without being laid out anew, as in a scroll: a screen built again has no ad cells and no space for the
+ * bottom bar in its first frames, so its cards form other rows and its end is higher (plan T-074, as in the lessons).
+ */
+internal class ProjectsGridPlace(
+    var key: String? = null,
+    var offset: Int = 0,
+    /** The first project from [key] on, for a grid without the ad cell of [key]. */
+    var cardKey: String? = null,
+    /** The project after [cardKey]. */
+    var nextCardKey: String? = null,
+    /** [cardKey] was the first project of the list. */
+    var atFirstCard: Boolean = false,
+) {
+    fun record(entries: List<ProjectsGridEntry>, position: GridPosition) {
+        key = entries[position.index].key
+        offset = position.offset
+        val cards = entries.drop(position.index).filterIsInstance<ProjectsGridEntry.Card>()
+        cardKey = cards.firstOrNull()?.key
+        nextCardKey = cards.getOrNull(1)?.key
+        atFirstCard = cardKey == firstCard(entries)
+    }
+
+    /** Takes [state] back to this place among [entries]. */
+    fun restore(state: LazyGridState, entries: List<ProjectsGridEntry>) {
+        // Under the user's finger the grid follows its first item by itself.
+        if (key == null || state.isScrollInProgress) return
+        // Drawn in or renamed, a project goes to the top of the list: the user's place is where it was.
+        val wentToTop = key == cardKey && !atFirstCard && cardKey == firstCard(entries)
+        val wanted = if (wentToTop) nextCardKey else key
+        val exact = entries.indexOfFirst { it.key == wanted }
+        val index = if (exact >= 0) exact else entries.indexOfFirst { it.key == cardKey }
+        if (index >= 0) state.requestScrollToItem(index, if (exact >= 0) offset else 0)
+    }
+
+    private fun firstCard(entries: List<ProjectsGridEntry>): String? =
+        entries.firstOrNull { it is ProjectsGridEntry.Card }?.key
+
+    companion object {
+        val Saver: Saver<ProjectsGridPlace, Any> = listSaver(
+            save = { listOf(it.key, it.offset, it.cardKey, it.nextCardKey, it.atFirstCard) },
+            restore = {
+                ProjectsGridPlace(it[0] as String?, it[1] as Int, it[2] as String?, it[3] as String?, it[4] as Boolean)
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
+            if (moved || place.key == null) place.record(entries, now)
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
index 34939d7..72f127c 100644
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
@@ -55,9 +63,18 @@ val fakeBottomBarAssets = NativeAdAssets(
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
 
@@ -68,42 +85,67 @@ class FakeProjectsAdSlots : ProjectsAdSlots {
 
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
index 0000000..ad96502
--- /dev/null
+++ b/feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectsGridPlaceTest.kt
@@ -0,0 +1,294 @@
+package com.vgl.draw.animation.feature.projects
+
+import androidx.compose.foundation.layout.Box
+import androidx.compose.foundation.layout.fillMaxSize
+import androidx.compose.foundation.layout.size
+import androidx.compose.foundation.lazy.grid.LazyGridState
+import androidx.compose.foundation.lazy.grid.rememberLazyGridState
+import androidx.compose.material3.SnackbarHostState
+import androidx.compose.runtime.Composable
+import androidx.compose.runtime.getValue
+import androidx.compose.runtime.mutableStateOf
+import androidx.compose.runtime.remember
+import androidx.compose.runtime.setValue
+import androidx.compose.ui.Modifier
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
+    private var cards by mutableStateOf((1..COUNT).map { readableCard(it) })
+    private var area by mutableStateOf(DpSize(411.dp, 700.dp))
+    private lateinit var grid: LazyGridState
+
+    @Composable
+    private fun Content(slots: ProjectsAdSlots) {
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
+    /**
+     * Opened from the list, drawn in, then Back: the list is built again with that project first. Every other card that
+     * was on screen still is, whichever card was opened.
+     */
+    @Test
+    fun backFromDrawing_sameCardsOnScreen() {
+        val original = cards
+        show(FakeProjectsAdSlots(lateFrames = 2, lateBarFrames = 4))
+        for (index in listOf(6, 9, 12, 16)) {
+            for (opened in 0..3) {
+                nextCards = null
+                cards = original.toList()
+                composeRule.waitForIdle()
+                scrollTo(index)
+                val seen = cardsOnScreen()
+                val card = cards.first { it.id.value == seen[opened] }
+                nextCards = listOf(card.copy(updatedAtMillis = 9_999L)) + (cards - card)
+                restoration.emulateSavedInstanceStateRestore()
+                composeRule.waitForIdle()
+                val rest = seen.take(WHOLE_CARDS) - card.id.value
+                val now = cardsOnScreen()
+                assertTrue("item $index, opened $opened: $rest in $now", now.containsAll(rest))
+            }
+        }
+    }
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
+        val visible = composeRule.runOnIdle { grid.layoutInfo.visibleItemsInfo }
+        val top = visible.first { it.index == grid.firstVisibleItemIndex }.offset.y
+        assertEquals("$key is on the first row", top, visible.first { it.key == key }.offset.y)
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
+        val visible = composeRule.runOnIdle { grid.layoutInfo.visibleItemsInfo }
+        assertEquals("on the first row", 0, visible.first { it.key == before.first }.offset.y)
+    }
+
+    private fun cardsOnScreen(): List<String> = composeRule.runOnIdle {
+        grid.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }.filter { it != "new" && it != "header" }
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
+
+        /** Cards of the first two rows, whole on screen. */
+        const val WHOLE_CARDS = 3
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
| Tạo | `feature/projects/src/test/kotlin/com/vgl/draw/animation/feature/projects/ProjectsGridPlaceTest.kt` | 11 test |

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
| Gập và mở máy thì danh sách ở cùng dự án | Không đổi | `ProjectsUnfoldedTest`, `AppNavHostFoldTest` | Giữ |
| Chỗ và số ô quảng cáo trong lưới | Không đổi: "Lưới vẫn vẽ bằng `itemsWithInListAds`" | `ProjectsAdsTest` | Giữ |

Mọi test có sẵn của `:feature:projects` qua với code thử, không sửa câu nào. `FakeProjectsAdSlots` có tham số mặc định nên các test đang dùng nó không đổi.

## 4. Kiểm thử

Khung `w411dp-h891dp-xxhdpi`, lưới trong vùng 411 × 700 dp, 20 dự án và 3 ô quảng cáo. Ô giả đến sau hai khung hình, thanh đáy giả sau bốn. `StateRestorationTester` dựng lại màn.

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-2, giữ chỗ: mọi hàng, hai cột | Compose UI test | `ProjectsGridPlaceTest.builtAgain_everyRow_twoColumns`: cuộn tới lần lượt 25 mục, mỗi chỗ dựng lại hai lần; mục đầu và độ lệch y nguyên; đối chứng: lưới có dựng lúc chưa có ô. Trên code hiện tại 22 lần lệch |
| KB-2, giữ chỗ: hàng đầu cuộn dở | Compose UI test | `ProjectsGridPlaceTest.builtAgain_partOfARowOff_twoColumns`: như trên, cuộn thêm 205 dp. Trên code hiện tại 30 lần lệch |
| KB-2, giữ chỗ: ba cột | Compose UI test | `ProjectsGridPlaceTest.builtAgain_everyRow_threeColumns`, khung `w673dp-h841dp-xxhdpi`. Trên code hiện tại 22 lần lệch |
| KB-2, giữ chỗ: cuối danh sách, lề đáy đến muộn hay mất rồi có lại | Compose UI test | `ProjectsGridPlaceTest.builtAgain_atTheEnd_barOnly`, `barGoesAndComesBack_atTheEnd_samePlace` |
| Như trên: thanh điều hướng của app biến mất khi mở màn vẽ | Compose UI test | `ProjectsGridPlaceTest.higherWhileLeaving_atTheEnd_samePlaceBack` |
| KB-2, quay về từ màn vẽ, dự án vừa vẽ lên đầu | Compose UI test | `ProjectsGridPlaceTest.backFromDrawing_sameCardsOnScreen`: mở lần lượt bốn thẻ đầu đang thấy ở bốn chỗ cuộn; các thẻ khác của hai hàng đầu vẫn trên màn |
| Ô quảng cáo đang đứng đầu thì tắt, rồi bật lại | Compose UI test | `ProjectsGridPlaceTest.adCellFirst_goesAndComesBack` |
| Người dùng cuộn trước khi quảng cáo đến | Compose UI test | `ProjectsGridPlaceTest.scrolledBeforeTheAds_notPulledBack` |
| Quảng cáo đến khi danh sách còn trôi | Compose UI test | `ProjectsGridPlaceTest.adsComeDuringAFling_flingGoesOn` |
| Dự án mới lên đầu: đang ở đầu thì vẫn ở đầu, đang ở dưới thì thẻ đang thấy không đổi hàng | Compose UI test | `ProjectsGridPlaceTest.newProject_atTheTop_staysAtTheTop` |
| KB-2, giữ chỗ với quảng cáo thật | Kiểm tra thủ công (máy thật: quảng cáo thật) | Bản staging, ít nhất 15 dự án, bật `is_show_projects_grid` và `is_show_projects_bottom`. Cuộn tới giữa và tới cuối danh sách; mỗi chỗ: xoay máy rồi xoay lại; mở một dự án, vẽ một nét, Back. Các thẻ đang xem vẫn trên màn |

**Ngoại lệ viết test trước:** Ba test qua ngay trên khung rỗng, vì chúng chặn lỗi mà cách sửa có thể gây ra chứ không kiểm lỗi cũ: `scrolledBeforeTheAds_notPulledBack`, `adsComeDuringAFling_flingGoesOn`, `newProject_atTheTop_staysAtTheTop`. Đột biến: xem mục 4.1.

### 4.1. Chạy thử

Không bắt buộc (E dưới 2), nhưng đã chạy ngày 2027-01-02 trên `fe22fa5`, phiên cloud Linux, không commit lên GitHub.

- **Trên code hiện tại:** lỗi tái hiện được: bốn test `builtAgain_*` đỏ, số lần lệch ghi ở mục 4. Ví dụ hai cột: đang xem từ dự án 12, dựng lại thì mục đầu là dự án 13, lệch 260 px.
- **Trên khung rỗng:** 11 test, 8 đỏ đúng lý do, 3 qua (ngoại lệ ở trên).
- **Code thử:** `./gradlew :feature:projects:testDebugUnitTest`: qua, không test cũ nào đỏ.
- **Đột biến:** bỏ luật "dự án lên đầu" thì `backFromDrawing_sameCardsOnScreen` đỏ; bỏ điều kiện "đang trôi" thì `adsComeDuringAFling_flingGoesOn` đỏ.
- **`scripts/check.sh`** trên code thử: chưa chạy xong.

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có. Không đổi vị trí, định dạng hay nhịp quảng cáo.

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 2 | Bốn file code của một module, thêm một hàm vào interface `ProjectsGridAds` |
| B. Độ rõ của yêu cầu | 2 | Spec chưa có tiêu chí này (câu hỏi 1); chỗ của dự án vừa vẽ do AI đề xuất (câu hỏi 2) |
| C. Khả năng kiểm chứng tự động | 0 | Mọi ca có test JVM; bước tay chỉ kiểm lại với quảng cáo thật |
| D. Ảnh hưởng chéo | 0 | Chỉ `:feature:projects` |
| E. Độ mới của kỹ thuật | 1 | Biến thể của `LessonsGridPlace` |
| **Tổng** | 5 | **Mức: Trung bình** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: không có.
- Task khác trong sprint có thể xung đột: không thấy ticket nào đang chờ sửa các file này.
- Đề xuất thứ tự chạy: độc lập, xếp đâu cũng được.

## 7. Điều kiện dừng riêng

Phải đổi chỗ, số ô hay khóa của ô quảng cáo, hoặc phải sửa `:core:ads` để test qua thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Thêm câu này vào spec dự án, KB-2, tiêu chí chấp nhận?** "Khi màn dựng lại (xoay máy, quay về từ màn vẽ) thì danh sách ở đúng chỗ người dùng đang xem." Spec đang `confirmed` và chưa nói gì về vị trí cuộn; mới chỉ có câu cho lúc quay về từ Cài đặt (KB-11).
   - Đề xuất của AI: thêm. Anh đồng ý thì AI ghi vào spec cùng lúc ghi duyệt plan này.
   - Trả lời:
2. **Vẽ xong một dự án ở giữa danh sách rồi quay về: đứng yên ở chỗ đang xem, hay về đầu danh sách để thấy thẻ vừa vẽ?** KB-2 chỉ nói thẻ đó đứng đầu danh sách, không nói danh sách có cuộn lên không.
   - Đề xuất của AI: đứng yên, như hiện nay. Về đầu thì mất chỗ đang tìm khi có nhiều dự án. Nhược điểm: người dùng không thấy ngay thẻ vừa vẽ, phải cuộn lên.
   - Trả lời:
3. **Gộp phần giữ chỗ của màn Bài học và danh sách dự án thành một phần chung không?** Hai bản giống nhau khoảng 80 dòng; khác ở bộ lọc nhóm (bài học) và luật dự án lên đầu. Nơi hợp lý là `:core:designsystem`, vì feature không được phụ thuộc nhau.
   - Đề xuất của AI: chưa, giữ hai bản. Gộp thì phải sửa lại màn Bài học đang chạy tốt và chạm module dùng chung (rủi ro Cao, cần duyệt chéo). Có màn thứ ba cần thì mở ticket gộp.
   - Trả lời:

**Rà soát độc lập:** chưa rà soát.

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). -->

- **Quyết định:**
- **Người duyệt:**
- **Ghi chú:**

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối, trên nhánh báo cáo của phiên (auto-run.md, bước 10). -->
