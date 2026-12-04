---
ticket: T-058
title: Onboarding đọc hết chữ trên màn nhỏ
status: done                 # draft | approved | stopped | done
version: 1                   # tăng khi plan được sửa lại sau phản hồi hoặc sau khi dừng
risk_score: 4                # tổng điểm theo risk-scoring.md, để trống nếu chạm điểm chặn
risk_level: low              # low | medium | high
token_estimate: 8.5M         # tổng token dự kiến, ví dụ 20M; số gợi ý: scripts/token-usage.py estimate (docs/ops/token-usage.md)
blocking_points: []          # các điểm chặn bị chạm, ví dụ [ads, sdk]
run_order: 1 # AI điền khi lập danh sách chạy
reviewer: Nhật # người duyệt
cross_reviewer:              # bắt buộc khi risk_level là high
approved_at: 2026-12-04
lane:                        # để trống: phiên tự chạy; quick: đường làm nhanh có người theo dõi (ADR-0048)
---

# PLAN T-058: ONBOARDING ĐỌC HẾT CHỮ TRÊN MÀN NHỎ

## 1. Tóm tắt

Trên màn 360 × 640 dp, câu mô tả bị cắt ngay trên thẻ quảng cáo. Nguyên nhân: hình minh họa được tính theo tiêu đề một dòng, còn màn hẹp thì tiêu đề xuống hai dòng và mô tả xuống ba. Plan đo chữ thật và cho hình minh họa phần còn lại. Code và test đã chạy thử, dán sẵn dưới dạng `diff`.

## 2. Hiểu yêu cầu

Ticket xử lý các kịch bản sau trong `features/onboarding/spec.md`:

| Kịch bản | Tiêu chí chấp nhận | Cách hiểu của AI |
| --- | --- | --- |
| KB-6 | Khi màn hình thấp 360 × 640 dp thì tiêu đề, câu mô tả và nút đáy không bị cắt hay chồng lên nhau; đọc được hết tiêu đề và mô tả mà không phải cuộn | Hình minh họa co lại theo chỗ chữ để lại, dưới 48 dp thì ẩn. Đúng cả khi trừ thanh hệ thống (360 × 568) |
| KB-6 | Khi cỡ chữ lớn làm nội dung không vừa thì cuộn được, và có dấu hiệu cuộn được | Dải mờ 32 dp ở đáy vùng nội dung, mất khi đã cuộn tới cuối |

Thiết kế tham chiếu: Không có thiết kế riêng cho khung thấp (spec mục 4; docs/ops/design-workflow.md). Khung chuẩn 411 × 891 không đổi.

ADR liên quan: ADR-0020.

## 3. Giải pháp

### 3.1. Cách làm

Đổi `PagesArea` và `OnboardingPageContent` trong `OnboardingScreen.kt`:

- `tallestTexts(width)` đo tiêu đề và mô tả của cả bốn trang bằng `rememberTextMeasurer()`, lấy trang cao nhất để hình minh họa cùng cỡ ở mọi trang.
- Chiều cao hình bằng vùng nội dung trừ chữ, các khoảng cách và 8 dp chừa trên thẻ. Dưới 48 dp thì ẩn hình, tối đa 190 dp như thiết kế.
- Còn cuộn được thì vẽ dải mờ ở đáy (tag `onboarding_scroll_hint`).

Áp nguyên `diff` sau (viết bằng công cụ sửa tệp):

```diff
diff --git a/feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreen.kt b/feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreen.kt
index 8bdf685..18ed65b 100644
--- a/feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreen.kt
+++ b/feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreen.kt
@@ -34,11 +34,15 @@ import androidx.compose.runtime.setValue
 import androidx.compose.runtime.snapshotFlow
 import androidx.compose.ui.Alignment
 import androidx.compose.ui.Modifier
+import androidx.compose.ui.graphics.Brush
 import androidx.compose.ui.graphics.vector.rememberVectorPainter
+import androidx.compose.ui.platform.LocalDensity
 import androidx.compose.ui.platform.testTag
 import androidx.compose.ui.res.painterResource
 import androidx.compose.ui.res.stringResource
+import androidx.compose.ui.text.rememberTextMeasurer
 import androidx.compose.ui.text.style.TextAlign
+import androidx.compose.ui.unit.Constraints
 import androidx.compose.ui.unit.Dp
 import androidx.compose.ui.unit.dp
 import androidx.compose.ui.unit.min
@@ -62,6 +66,7 @@ object OnboardingTestTags {
     const val CONTENT = "onboarding_content"
     const val PAGER = "onboarding_pager"
     const val PAGE_INDICATOR = "onboarding_page_indicator"
+    const val SCROLL_HINT = "onboarding_scroll_hint"
     const val AD_FRAME = "onboarding_ad_frame"
     const val BUTTON = "onboarding_button"
 
@@ -87,10 +92,12 @@ private val DotSize = 8.dp
 private val CurrentDotWidth = 20.dp
 private val DotSpacing = 6.dp
 private val IllustrationMaxHeight = 190.dp
-private val IllustrationMinHeight = 96.dp
 
-/** Texts, dots and spacings of a design page around its illustration: 318 dp of page minus the 190 dp drawing. */
-private val PageHeightWithoutIllustration = 128.dp
+/** A lower drawing says nothing: it gives its place to the texts (plan T-058). */
+private val IllustrationMinHeight = 48.dp
+
+/** Height of the fade that tells there is more to scroll to. */
+private val ScrollHintHeight = 32.dp
 
 /** Top bar 48, smallest content 96, gap 24, button 52 and bottom padding 20: what the screen needs besides the card. */
 private val HeightWithoutAd = 240.dp
@@ -273,9 +280,11 @@ private fun PageCounter(page: Int) {
 @Composable
 private fun PagesArea(pagerState: PagerState, page: Int, centered: Boolean, modifier: Modifier = Modifier) {
     BoxWithConstraints(modifier) {
-        // The illustration shrinks with the space left, keeping its ratio (spec onboarding, KB-6).
-        val illustrationHeight =
-            (maxHeight - PageHeightWithoutIllustration).coerceIn(IllustrationMinHeight, IllustrationMaxHeight)
+        // The texts come first: the illustration gets the space they leave, keeping its ratio (spec onboarding, KB-6).
+        // The tallest page counts, so the four illustrations have one size.
+        val aroundIllustration = PageTopPadding + PageItemSpacing * 3 + DotSize + Spacing.sm
+        val left = maxHeight - tallestTexts(maxWidth - Spacing.lg * 2) - aroundIllustration
+        val illustrationHeight = if (left < IllustrationMinHeight) 0.dp else min(left, IllustrationMaxHeight)
         val illustrationWidth = min(
             illustrationHeight * (ILLUSTRATION_DESIGN_WIDTH / ILLUSTRATION_DESIGN_HEIGHT),
             (maxWidth - Spacing.lg * 2).coerceAtLeast(0.dp),
@@ -300,6 +309,37 @@ private fun PagesArea(pagerState: PagerState, page: Int, centered: Boolean, modi
             Spacer(Modifier.height(PageItemSpacing))
             PageDots(current = page)
         }
+        // Before the first measure the end of the scroll is not known yet: no hint, or it would flash.
+        if (scrollState.canScrollForward && scrollState.maxValue != Int.MAX_VALUE) {
+            val background = MaterialTheme.colorScheme.background
+            Box(
+                Modifier
+                    .align(Alignment.BottomCenter)
+                    .fillMaxWidth()
+                    .height(ScrollHintHeight)
+                    .background(Brush.verticalGradient(listOf(background.copy(alpha = 0f), background)))
+                    .testTag(OnboardingTestTags.SCROLL_HINT),
+            )
+        }
+    }
+}
+
+/** The height of title and description of the page that needs most, laid out in [width]. */
+@Composable
+private fun tallestTexts(width: Dp): Dp {
+    val measurer = rememberTextMeasurer()
+    val titleStyle = MaterialTheme.typography.headlineSmall
+    val descriptionStyle = MaterialTheme.typography.bodyLarge
+    val texts = OnboardingPages.map { stringResource(it.title) to stringResource(it.description) }
+    val density = LocalDensity.current
+    return remember(measurer, texts, width, density, titleStyle, descriptionStyle) {
+        with(density) {
+            val constraints = Constraints(maxWidth = width.roundToPx().coerceAtLeast(0))
+            texts.maxOf { (title, description) ->
+                measurer.measure(title, titleStyle, constraints = constraints).size.height +
+                    measurer.measure(description, descriptionStyle, constraints = constraints).size.height
+            }.toDp()
+        }
     }
 }
 
@@ -311,15 +351,17 @@ private fun OnboardingPageContent(index: Int, illustrationWidth: Dp) {
         verticalArrangement = Arrangement.spacedBy(PageItemSpacing),
         horizontalAlignment = Alignment.CenterHorizontally,
     ) {
-        OnboardingIllustration(
-            kind = content.illustration,
-            modifier = Modifier
-                .size(
-                    width = illustrationWidth,
-                    height = illustrationWidth * (ILLUSTRATION_DESIGN_HEIGHT / ILLUSTRATION_DESIGN_WIDTH),
-                )
-                .testTag(OnboardingTestTags.illustration(index)),
-        )
+        if (illustrationWidth > 0.dp) {
+            OnboardingIllustration(
+                kind = content.illustration,
+                modifier = Modifier
+                    .size(
+                        width = illustrationWidth,
+                        height = illustrationWidth * (ILLUSTRATION_DESIGN_HEIGHT / ILLUSTRATION_DESIGN_WIDTH),
+                    )
+                    .testTag(OnboardingTestTags.illustration(index)),
+            )
+        }
         // No line limit: at the largest font scale the texts wrap and the block scrolls.
         Text(
             text = stringResource(content.title),
```

### 3.2. Danh sách file

| Thao tác | Đường dẫn | Nội dung thay đổi |
| --- | --- | --- |
| Sửa | `feature/onboarding/src/main/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreen.kt` | `diff` ở mục 3.1 |
| Sửa | `feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreenTest.kt` | `diff` ở mục 4 |
| Sửa | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-2_small.png` | Ghi lại: hình nhỏ hơn, đọc hết mô tả |
| Sửa | `feature/onboarding/src/test/screenshots/OnboardingScreen_page-4_fontscale2_small.png` | Ghi lại: không có hình, có dải mờ |

### 3.3. Cờ tính năng, quảng cáo, dữ liệu, quyền, thư viện

- Cờ tính năng: Không đổi
- Quảng cáo: Không chạm (thẻ, chỗ giữ và ngưỡng ẩn thẻ giữ nguyên)
- Sự kiện phân tích: Không chạm
- File R2: Không chạm
- **Quyền truy cập:** Không thêm
- **Thư viện và SDK:** Không thêm

### 3.4. Phương án dự phòng

Không có. Code đã chạy thử.

### 3.5. Hành vi đã có bị đổi

| Hành vi cũ | Hành vi mới (câu của mục 3.1) | Test có sẵn khẳng định hành vi cũ | Giữ, hay câu khẳng định mới |
| --- | --- | --- | --- |
| Ở 360 × 640, hình cao ít nhất 96 dp và phải cuộn mới đọc hết | Đọc hết không phải cuộn; hình cao ít nhất 48 dp | `OnboardingScreenTest.small_contentScrolls_noOverlap` | Viết lại tại chỗ thành `small_everyPageReadableWithoutScroll` (mục 4), chặt hơn: kiểm cả bốn trang |
| Cỡ chữ gấp đôi ở 360 × 640 vẫn có hình | Không có hình | `OnboardingScreenTest.nextPage_startsAtTop` | Cùng ý định (trang mới bắt đầu từ đầu), đo theo tiêu đề thay cho hình |

Kết quả `python3 scripts/existing-tests.py`: 42 test dùng tên hay tag của file plan sửa; 8 ở nhóm "Cần xem trước", 8 ở nhóm "Nên xem". Cả 16 test đều nằm trong lần chạy thử ở mục 4.1 và qua, không phải sửa.

## 4. Kiểm thử

| Tiêu chí chấp nhận | Loại test | Tên test hoặc cách kiểm tra |
| --- | --- | --- |
| KB-6, đọc hết ở 360 × 640 | Compose UI test | `OnboardingScreenTest.small_everyPageReadableWithoutScroll`. Trên code cũ: "page 1 dots 1050.0 above the frame 882.0" |
| KB-6, trừ thanh hệ thống (360 × 568) | Compose UI test | `OnboardingScreenTest.smallWithBars_everyPageReadableWithoutScroll`. Trên code cũ: "page 0 dots 816.0 above the frame 666.0" |
| KB-6, dấu hiệu cuộn được | Compose UI test | `OnboardingScreenTest.fontScale2_hintUntilScrolledToEnd`. Trên code cũ: "hint before scrolling" |
| Dải mờ không nháy khi mở màn | Compose UI test | `OnboardingScreenTest.firstFrame_noScrollHint`, khung hình đầu với đồng hồ dừng. Qua ngay trên khung rỗng vì chưa có dải mờ; đối chứng đã chạy: bỏ điều kiện `maxValue` thì đỏ |
| Màn hình thấp | Screenshot test khung `w360dp-h640dp-xxhdpi` | `OnboardingScreen_page-2_small.png`, `OnboardingScreen_page-4_fontscale2_small.png` ghi lại |
| Đúng thiết kế | Screenshot test | 11 ảnh `OnboardingScreen_*` còn lại giữ nguyên; ảnh nào lệch thì dừng |

Khung của bước 3: chỉ thêm hằng `SCROLL_HINT` vào `OnboardingTestTags`. Ba test đầu bảng đỏ, các test còn lại của `OnboardingScreenTest` qua. Test, áp nguyên:

```diff
diff --git a/feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreenTest.kt b/feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreenTest.kt
index 187e944..652074b 100644
--- a/feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreenTest.kt
+++ b/feature/onboarding/src/test/kotlin/com/vgl/draw/animation/feature/onboarding/OnboardingScreenTest.kt
@@ -472,27 +472,57 @@ class OnboardingScreenTest {
     @Test
     @GraphicsMode(GraphicsMode.Mode.NATIVE)
     @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
-    fun small_contentScrolls_noOverlap() {
-        page.intValue = 1
+    fun small_everyPageReadableWithoutScroll() {
         show()
-        val frame = bounds(OnboardingTestTags.AD_FRAME)
-        val button = bounds(OnboardingTestTags.BUTTON)
-        val titleTag = OnboardingTestTags.title(1)
-        assertFalse("title and description overlap", fullRect(titleTag).overlaps(fullRectOfText(DESCRIPTIONS[1])))
-        val visibleTitle = bounds(titleTag)
-        val visibleDescription =
-            composeRule.onNodeWithText(DESCRIPTIONS[1], useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
-        for ((name, rect) in listOf("title" to visibleTitle, "description" to visibleDescription)) {
-            assertFalse("$name over the ad frame", rect.overlaps(frame))
-            assertFalse("$name over the button", rect.overlaps(button))
+        assertEveryPageReadable()
+        // Control: at this size the illustration is still there, smaller and with its ratio.
+        val illustration = fullRect(OnboardingTestTags.illustration(LAST_PAGE))
+        assertTrue("illustration height ${illustration.height}", illustration.height >= px(48.dp) - 0.5f)
+        assertNear("ratio", illustration.height * 300f / 190f, illustration.width)
+    }
+
+    /** 360 x 640 less the system bars: the texts take the place of the illustration. */
+    @Test
+    @GraphicsMode(GraphicsMode.Mode.NATIVE)
+    @Config(qualifiers = "en-w360dp-h568dp-xxhdpi")
+    fun smallWithBars_everyPageReadableWithoutScroll() {
+        show()
+        assertEveryPageReadable()
+        assertFalse("illustration", exists(OnboardingTestTags.illustration(LAST_PAGE)))
+    }
+
+    private fun assertEveryPageReadable() {
+        val frameTop = fullRect(OnboardingTestTags.AD_FRAME).top
+        for (p in 0 until PAGE_COUNT) {
+            page.intValue = p
+            composeRule.waitForIdle()
+            val title = fullRect(OnboardingTestTags.title(p))
+            val description = fullRectOfText(DESCRIPTIONS[p])
+            val dots = fullRect(OnboardingTestTags.PAGE_INDICATOR)
+            assertTrue("page $p title ${title.top}", title.top >= px(48.dp) - 1f)
+            assertFalse("page $p title and description overlap", title.overlaps(description))
+            assertTrue(
+                "page $p description ${description.bottom} above dots ${dots.top}",
+                description.bottom <= dots.top,
+            )
+            assertTrue("page $p dots ${dots.bottom} above the frame $frameTop", dots.bottom <= frameTop + 1f)
+            assertFalse("page $p scroll hint", exists(OnboardingTestTags.SCROLL_HINT))
         }
-        val illustration = fullRect(OnboardingTestTags.illustration(1))
-        assertTrue("illustration height ${illustration.height}", illustration.height >= px(96.dp) - 0.5f)
+    }
 
-        repeat(2) {
+    @Test
+    @GraphicsMode(GraphicsMode.Mode.NATIVE)
+    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
+    fun fontScale2_hintUntilScrolledToEnd() {
+        fontScale.floatValue = 2f
+        page.intValue = 1
+        show()
+        assertTrue("hint before scrolling", exists(OnboardingTestTags.SCROLL_HINT))
+        repeat(4) {
             composeRule.onNodeWithTag(OnboardingTestTags.CONTENT).performTouchInput { swipeUp() }
             composeRule.waitForIdle()
         }
+        assertFalse("hint at the end", exists(OnboardingTestTags.SCROLL_HINT))
         val frameTop = fullRect(OnboardingTestTags.AD_FRAME).top
         assertTrue("description above the frame", fullRectOfText(DESCRIPTIONS[1]).bottom <= frameTop + 1f)
         assertTrue("dots above the frame", fullRect(OnboardingTestTags.PAGE_INDICATOR).bottom <= frameTop + 1f)
@@ -509,13 +539,22 @@ class OnboardingScreenTest {
             composeRule.onNodeWithTag(OnboardingTestTags.CONTENT).performTouchInput { swipeUp() }
             composeRule.waitForIdle()
         }
-        // Control: the content was scrolled, the illustration of page 1 went under the top bar.
-        assertTrue(fullRect(OnboardingTestTags.illustration(0)).top < topBarBottom - 1f)
+        // Control: the content was scrolled, the title of page 1 went under the top bar.
+        assertTrue(fullRect(OnboardingTestTags.title(0)).top < topBarBottom - 1f)
 
         tap()
         composeRule.waitForIdle()
-        val top = fullRect(OnboardingTestTags.illustration(1)).top
-        assertTrue("illustration top $top under the top bar $topBarBottom", top >= topBarBottom - 1f)
+        val top = fullRect(OnboardingTestTags.title(1)).top
+        assertTrue("title top $top under the top bar $topBarBottom", top >= topBarBottom - 1f)
+    }
+
+    @Test
+    @GraphicsMode(GraphicsMode.Mode.NATIVE)
+    fun firstFrame_noScrollHint() {
+        composeRule.mainClock.autoAdvance = false
+        show()
+        assertTrue(exists(OnboardingTestTags.CONTENT))
+        assertFalse(exists(OnboardingTestTags.SCROLL_HINT))
     }
 
     @Test
```

**Ngoại lệ viết test trước:** hai ảnh chuẩn ghi lại sau khi có code.

### 4.1. Chạy thử

- **Đã chạy thử:** code và test ở trên, trong worktree từ `a0be238`, 2026-12-04, không commit.
- **Lệnh:** `./gradlew :feature:onboarding:verifyRoborazziDebug :feature:onboarding:testDebugUnitTest --continue`. Không chạy `scripts/check.sh` (E dưới 2).
- **Kết quả:** 67 test, chỉ hai ảnh chuẩn của mục 3.2 lệch. Đã mở ảnh ở 360 × 640, 360 × 568, 360 × 720, 320 × 592, 640 × 312, cỡ chữ gấp đôi và tiếng Việt: chữ không bị cắt, trừ cỡ chữ gấp đôi (cuộn được, có dải mờ).

## 5. Chấm rủi ro

**Điểm chặn bị chạm:** Không có

| Tiêu chí | Điểm (0 đến 3) | Lý do |
| --- | --- | --- |
| A. Phạm vi thay đổi | 1 | Một file code của một feature |
| B. Độ rõ của yêu cầu | 1 | Đổi một số của spec (96 dp), chờ xác nhận |
| C. Khả năng kiểm chứng tự động | 1 | Test đo vị trí và ảnh chuẩn |
| D. Ảnh hưởng chéo | 0 | Không file dùng chung |
| E. Độ mới của kỹ thuật | 1 | `rememberTextMeasurer` là API Compose có sẵn, đã chạy thử |
| **Tổng** | 4 | **Mức: Thấp** |

## 6. Ảnh hưởng chéo

- File hoặc thành phần dùng chung bị chạm: Không có.
- Task khác trong sprint có thể xung đột: Không có.
- Đề xuất thứ tự chạy: chạy đầu danh sách, vì nhỏ và độc lập.

## 7. Điều kiện dừng riêng

- Một ảnh chuẩn ngoài mục 3.2 đổi thì dừng.

## 8. Câu hỏi cho người duyệt

1. **Ẩn hình minh họa trên màn nhỏ nhất.** Đề xuất: khi chỗ còn lại dưới 48 dp thì ẩn hình để đọc hết chữ. Hệ quả: điện thoại 360 × 640 thật (trừ thanh hệ thống) không có hình ở cả bốn trang khi có thẻ quảng cáo; ảnh chuẩn `page-2_small` có hình vì test không trừ thanh hệ thống. Từ khoảng 360 × 700 trở lên thì có hình. Phương án khác: giữ hình và ẩn thẻ quảng cáo ở các máy đó (mất một phần doanh thu ở lần mở đầu).

## 9. Quyết định duyệt

<!-- Người duyệt điền, hoặc AI ghi theo lời đồng ý trong phiên của người duyệt, nguyên văn (ADR-0048, phần C). Plan `lane: quick`: ghi "Duyệt trong phiên làm nhanh" kèm lời đồng ý. -->

- **Quyết định:** Duyệt
- **Người duyệt:** Nhật
- **Ghi chú:** Duyệt cả đợt 20261204-01 ngày 2026-12-04, trong phiên, AI ghi theo lời đồng ý nguyên văn: "Duyệt đợt 20261204-01: plan T-058, T-019, T-050, T-042 và danh sách RUN-20261204-01, bắt đầu phiên khi merge; xác nhận spec onboarding; đồng ý mọi đề xuất ở mục 8 của các plan; đóng PR #69. Tôi vừa duyệt vừa duyệt chéo vì nhóm chỉ có một dev." Mọi câu hỏi ở mục 8 theo đề xuất.

## 10. Nhật ký thực hiện

<!-- AI ghi khi task đã có kết quả cuối (đã merge hoặc đã dừng), trên nhánh báo cáo của phiên (auto-run.md, bước 10). -->

### RUN-20261204-01, phiên bản plan 1

- **Kết quả:** đã merge (commit 4e07de3 trên nhánh chính, 2026-12-04 07:19 UTC).
- **Nhánh, PR:** `claude/T-058-chu-doc-het`, PR #73.
- **Đã làm:** bốn file của mục 3.2. Code và test áp nguyên `diff` của mục 3.1 và mục 4 bằng công cụ sửa tệp; đối chiếu bằng `git apply -R --check` với hai `diff` của plan: khớp. Phiên chính tự làm bước 3 đến 5 trong worktree (task nhỏ, không giao phiên con).
- **Test viết trước:** commit e6193f9, khung rỗng chỉ thêm hằng `SCROLL_HINT`. 3 test đỏ đúng lý do plan ghi: `small_everyPageReadableWithoutScroll` ("page 1 dots 1050.0 above the frame 882.0"), `smallWithBars_everyPageReadableWithoutScroll` ("page 0 dots 816.0 above the frame 666.0"), `fontScale2_hintUntilScrolledToEnd` ("hint before scrolling"). `firstFrame_noScrollHint` qua ngay như plan nêu; đối chứng sau code: bỏ điều kiện `maxValue != Int.MAX_VALUE` thì test đỏ, trả lại thì qua. Test JVM mọi module trên khung rỗng: 3379 test, chỉ đỏ đúng 3 test mới. 0 test viết chặt thêm. Không file test nào đổi sau commit test.
- **Rà soát độc lập:** 0 chặn, 0 nên sửa, 3 ghi chú (mô tả PR #73 và báo cáo phiên). Không sửa gì sau rà soát.
- **Kết quả CI:** `scripts/check.sh` trên 4e548db: QUA. `pr-check` của 4e548db xanh ở vòng đầu (lần chạy 47285678440). `main-guard` của commit merge: ghi ở báo cáo phiên.
- **Lệch so với plan:** Không có. Không có file ngoài mục 3.2. Test cũ viết lại đúng hai dòng của mục 3.5 (`small_contentScrolls_noOverlap` thành `small_everyPageReadableWithoutScroll`; `nextPage_startsAtTop` đo theo tiêu đề).
- **Việc còn lại:** không có.
- **Cần người xem:** hai ảnh chuẩn ghi lại (`OnboardingScreen_page-2_small.png`, `OnboardingScreen_page-4_fontscale2_small.png`); ba ghi chú của rà soát: dư địa ở 360 × 568 chỉ khoảng 2 dp, test đo vị trí chỉ chạy tiếng Anh, dải mờ chỉ được kiểm có hay không.
