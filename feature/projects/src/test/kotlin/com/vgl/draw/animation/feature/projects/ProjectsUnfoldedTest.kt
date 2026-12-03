package com.vgl.draw.animation.feature.projects

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The list on a wide window, like an unfolded phone (spec projects, KB-12; plan T-014). The navigation rail belongs to
 * :app, so the screen sits in a box with the rail's 96 dp at the start, on the rail's colour: the content is where
 * the design has it (design/context/ProjectsScreen_list_*_unfolded.md, whose vertical axis has a 28 dp status bar
 * that the test window does not have). Fold and unfold change the window size, then build the activity again, as the
 * system does without `configChanges`.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
class ProjectsUnfoldedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val fake = FakeProjectsAdSlots()
    private var newProjectCalls = 0
    private lateinit var gridState: LazyGridState

    private fun list(count: Int) = ProjectsUiState.List((1..count).map { readableCard(it) }, showSettingsButton = true)

    private val empty = ProjectsUiState.Empty(showLessonButton = true, showSettingsButton = true)

    /** The six projects of the design's text table: the four of [designCards], then "Rain loop" and "Jump". */
    private fun sixDesignCards(): List<ProjectCardUi> = designCards() + listOf(
        readableCard(5, "Rain loop", frames = 32, fps = 12),
        readableCard(6, "Jump", frames = 20, fps = 12),
    )

    private fun show(uiState: ProjectsUiState) {
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                gridState = rememberLazyGridState()
                RailSpace {
                    ProjectsScreen(
                        uiState = uiState,
                        thumbnails = emptyMap(),
                        snackbarHostState = remember { SnackbarHostState() },
                        onNewProject = { newProjectCalls++ },
                        onProjectClick = {},
                        onOpenLessons = {},
                        onOpenSettings = {},
                        onImport = {},
                        gridState = gridState,
                        adSlots = fake,
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun list_threeColumnsLikeDesign() {
        show(list(8))
        val cards = (1..4).map { cardRect(it) }
        listOf(120f, 300f, 481f).forEachIndexed { i, left ->
            assertNear("card ${i + 1} left", left, toDp(cards[i].left))
            assertNear("card ${i + 1} top", 116f, toDp(cards[i].top))
            assertNear("card ${i + 1} width", 168f, toDp(cards[i].width))
            assertNear("card ${i + 1} height", 166f, toDp(cards[i].height))
        }
        assertTrue("card 4 ${cards[3]} under card 1 ${cards[0]}", cards[3].top >= cards[0].bottom)
        assertNear("card 4 left", 120f, toDp(cards[3].left))
    }

    @Test
    fun newButton_inTopBar() {
        // 20 projects: with 8 the whole list fits on the unfolded window, so scrolling to the end would not move it.
        show(list(20))
        composeRule.onAllNodesWithTag(ProjectsTestTags.NEW).assertCountEquals(1)
        val newButton = rectOf(composeRule.onNodeWithTag(ProjectsTestTags.NEW))
        val grid = rectOf(composeRule.onNodeWithTag(ProjectsTestTags.GRID))
        val import = rectOf(composeRule.onNodeWithTag(ProjectsTestTags.IMPORT))
        val settings = rectOf(composeRule.onNodeWithTag(ProjectsTestTags.SETTINGS))
        assertTrue("new $newButton above the grid $grid", newButton.bottom <= grid.top)
        assertTrue("new $newButton before import $import", newButton.right <= import.left)
        assertTrue("import $import before settings $settings", import.right <= settings.left)
        assertEquals(0, composeRule.onAllNodesWithText("Recent").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag(ProjectsTestTags.NEW).performClick()
        composeRule.waitForIdle()
        assertEquals(1, newProjectCalls)

        composeRule.onNodeWithTag(ProjectsTestTags.GRID).performScrollToIndex(gridState.layoutInfo.totalItemsCount - 1)
        composeRule.waitForIdle()
        // Control: the grid did scroll.
        assertTrue("scrolled: ${gridState.firstVisibleItemIndex}", gridState.firstVisibleItemIndex > 0)
        composeRule.onNodeWithTag(ProjectsTestTags.NEW).assertIsDisplayed()
    }

    @Test
    fun list_showsDesignTexts() {
        show(ProjectsUiState.List(sixDesignCards(), showSettingsButton = true))
        val texts = listOf("Frameloop", "New animation", "Your projects") +
            listOf("Bouncing ball", "Walk cycle", "Logo sting", "Blink test", "Rain loop", "Jump") +
            listOf(
                "48 frames · 12 fps",
                "24 frames · 12 fps",
                "90 frames · 24 fps",
                "16 frames · 8 fps",
                "32 frames · 12 fps",
                "20 frames · 12 fps",
            )
        for (text in texts) {
            assertEquals(
                text,
                1,
                composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size,
            )
        }
        assertEquals(0, composeRule.onAllNodesWithText("Recent").fetchSemanticsNodes().size)
    }

    @Test
    @Config(qualifiers = "en-w600dp-h841dp-xxhdpi", fontScale = 2.0f)
    fun largeFont_buttonsKeepSize() {
        show(list(8))
        val text = composeRule.onNode(
            hasText("New animation") and hasAnyAncestor(hasTestTag(ProjectsTestTags.NEW)),
            useUnmergedTree = true,
        ).fetchSemanticsNode()
        val layout = textLayout(text)
        assertEquals("lines of New animation", 1, layout.lineCount)
        assertFalse("New animation ellipsized", layout.isLineEllipsized(0))
        val settings = rectOf(composeRule.onNodeWithTag(ProjectsTestTags.SETTINGS))
        val rootWidth = composeRule.onRoot().fetchSemanticsNode().size.width.toFloat()
        assertNear("settings width", 40f, toDp(settings.width))
        assertTrue("settings $settings inside the window $rootWidth", settings.right <= rootWidth)
        val newButton = rectOf(composeRule.onNodeWithTag(ProjectsTestTags.NEW))
        val grid = rectOf(composeRule.onNodeWithTag(ProjectsTestTags.GRID))
        assertTrue("new $newButton above the grid $grid", newButton.bottom <= grid.top)
    }

    @Test
    fun gridAd_afterSixthProject_threeColumns() {
        show(list(8))
        assertEquals(3, fake.receivedColumns)
        composeRule.onAllNodesWithTag(fakeGridAdTag(0)).assertCountEquals(1)
        composeRule.onAllNodesWithTag(fakeGridAdTag(1)).assertCountEquals(0)
        val ad = rectOf(composeRule.onNodeWithTag(fakeGridAdTag(0)))
        assertNear("ad left at card 1", toDp(cardRect(1).left), toDp(ad.left))
        assertNear("ad top at card 7", toDp(cardRect(7).top), toDp(ad.top))
        assertTrue("ad $ad under card 6 ${cardRect(6)}", ad.top > cardRect(6).bottom)
        assertMediaFloor()
    }

    @Test
    @Config(qualifiers = "en-w600dp-h841dp-xxhdpi")
    fun gridAd_mediaFloor_at600dp() {
        show(list(8))
        assertEquals(3, fake.receivedColumns)
        assertMediaFloor()
    }

    @Test
    @Config(qualifiers = "en-w673dp-h500dp-xxhdpi")
    fun lastCardScrollsAboveBottomBar() {
        show(list(8))
        assertNear("cards 1 and 3 on one row", toDp(cardRect(1).top), toDp(cardRect(3).top))
        composeRule.onNodeWithTag(ProjectsTestTags.GRID).performScrollToIndex(gridState.layoutInfo.totalItemsCount - 1)
        composeRule.waitForIdle()
        val lastCard = cardRect(8)
        val bar = rectOf(composeRule.onNodeWithTag(FAKE_BOTTOM_BAR_TAG))
        assertTrue("card 8 $lastCard above the bar $bar", lastCard.bottom <= bar.top + px(1.dp))
    }

    @Test
    fun empty_oneColumnCentered() {
        show(empty)
        composeRule.onAllNodesWithTag(ProjectsTestTags.NEW).assertCountEquals(1)
        val rootWidth = toDp(composeRule.onRoot().fetchSemanticsNode().size.width.toFloat())
        for (tag in listOf(ProjectsTestTags.NEW, ProjectsTestTags.LESSON, ProjectsTestTags.EMPTY_AD)) {
            val rect = rectOf(composeRule.onNodeWithTag(tag))
            assertNear("$tag width", 363f, toDp(rect.width))
            val start = toDp(rect.left) - RAIL_WIDTH.value
            val end = rootWidth - toDp(rect.right)
            assertNear("$tag start margin", 107f, start)
            assertNear("$tag end margin", 107f, end)
        }
    }

    /** Control of [empty_oneColumnCentered]: a landscape phone is not a wide window and keeps the full width. */
    @Test
    @Config(qualifiers = "en-w891dp-h411dp-land-xxhdpi")
    fun empty_landscapePhone_keepsFullWidth() {
        show(empty)
        val newButton = rectOf(composeRule.onNodeWithTag(ProjectsTestTags.NEW))
        assertTrue("new button ${toDp(newButton.width)} wider than 411 dp", toDp(newButton.width) > 411f)
    }

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
    fun fold_keepsMenuAndDialog() {
        val repository = FakeProjectsRepository()
        repository.projects.value = (1..8).map { readableItem(it) }
        viewModel = ProjectsViewModel(
            repository = repository,
            featureFlags = FakeFeatureFlags(),
            analytics = NoAnalytics(),
            logger = RecordingAppLogger(),
        )
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ProjectsTestTags.card(testProjectId(1))).performTouchInput { longClick() }
        waitForMenu()

        // Control before unfolding: the menu is open.
        assertTrue(menuNodes().isNotEmpty())
        resize("en-w673dp-h841dp-xxhdpi")
        waitForMenu()
        composeRule.onNodeWithTag(ProjectsTestTags.MENU_DELETE, useUnmergedTree = true).performClick()
        composeRule.waitUntil(WAIT_MILLIS) { exists(ProjectsTestTags.DELETE_DIALOG) }

        // Control before folding: the dialog is open.
        assertTrue(exists(ProjectsTestTags.DELETE_DIALOG))
        resize("en-w411dp-h891dp-xxhdpi")
        composeRule.waitUntil(WAIT_MILLIS) { exists(ProjectsTestTags.DELETE_DIALOG) }
        assertTrue(menuNodes().isEmpty())
    }

    private lateinit var viewModel: ProjectsViewModel

    @Composable
    private fun FoldContent() {
        val uiState by viewModel.uiState.collectAsState()
        val thumbnails by viewModel.thumbnails.collectAsState()
        val menuState by viewModel.menuState.collectAsState()
        AppTheme(darkTheme = false) {
            ProjectsScreen(
                uiState = uiState,
                thumbnails = thumbnails,
                snackbarHostState = remember { SnackbarHostState() },
                onNewProject = {},
                onProjectClick = viewModel::onProjectClick,
                onOpenLessons = {},
                onOpenSettings = {},
                onImport = {},
                menuState = menuState,
                onProjectLongClick = viewModel::onProjectLongClick,
                onMenuOpen = viewModel::onMenuOpen,
                onMenuRename = viewModel::onMenuRename,
                onMenuDuplicate = viewModel::onMenuDuplicate,
                onMenuBackUp = viewModel::onMenuBackUp,
                onMenuDelete = viewModel::onMenuDelete,
                onRenameConfirm = viewModel::onRenameConfirm,
                onDeleteConfirm = viewModel::onDeleteConfirm,
                onDismissOverlay = viewModel::dismissOverlay,
                adSlots = fake,
            )
        }
    }

    /**
     * The one content lambda of [fold_keepsMenuAndDialog], set at start and after each recreation, as the app sets one
     * content in `onCreate` (like NewProjectRouteTest).
     */
    private val content: @Composable () -> Unit = { FoldContent() }

    /** Folds or unfolds: the window takes [qualifiers], then the activity is built again with the same content. */
    private fun resize(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
    }

    private fun waitForMenu() {
        composeRule.waitUntil(WAIT_MILLIS) { menuNodes().isNotEmpty() }
    }

    private fun menuNodes(): List<SemanticsNode> =
        composeRule.onAllNodesWithTag(ProjectsTestTags.MENU, useUnmergedTree = true).fetchSemanticsNodes()

    private fun exists(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun assertMediaFloor() {
        val media = rectOf(
            composeRule.onNode(hasTestTag(MEDIA_TAG) and hasAnyAncestor(hasTestTag(fakeGridAdTag(0))), true),
        )
        assertTrue("media width ${toDp(media.width)} under 120 dp", toDp(media.width) >= 119.5f)
        assertTrue("media height ${toDp(media.height)} under 120 dp", toDp(media.height) >= 119.5f)
    }

    @Composable
    private fun RailSpace(content: @Composable () -> Unit) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(start = RAIL_WIDTH),
        ) { content() }
    }

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.single()
    }

    private fun cardRect(n: Int): Rect = rectOf(composeRule.onNodeWithTag(ProjectsTestTags.card(testProjectId(n))))

    /** Bounds in the root, not clipped by the scrolling parent. */
    private fun rectOf(node: SemanticsNodeInteraction): Rect {
        val semantics = node.fetchSemanticsNode()
        return Rect(semantics.positionInRoot, semantics.size.toSize())
    }

    private fun px(dp: Dp): Float = with(composeRule.density) { dp.toPx() }

    private fun toDp(px: Float): Float = with(composeRule.density) { px.toDp().value }

    /** Within 1 dp, the tolerance of the plan. */
    private fun assertNear(message: String, expectedDp: Float, actualDp: Float) {
        assertTrue("$message: expected $expectedDp dp, was $actualDp dp", abs(expectedDp - actualDp) <= 1f)
    }

    private companion object {
        val RAIL_WIDTH = 96.dp
        const val WAIT_MILLIS = 5_000L

        // NativeAdTestTags.MEDIA of :core:ads, internal there.
        const val MEDIA_TAG = "native_ad_media"
    }
}
