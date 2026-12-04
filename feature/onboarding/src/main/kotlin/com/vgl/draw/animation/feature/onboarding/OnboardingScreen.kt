package com.vgl.draw.animation.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.InContentAds
import com.vgl.draw.animation.core.ads.NativeStepAd
import com.vgl.draw.animation.core.ads.NativeStepAdDefaults
import com.vgl.draw.animation.core.ads.rememberNativeStepAdAllowed
import com.vgl.draw.animation.core.designsystem.component.PrimaryButton
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first

/** Test tags of the onboarding screen; the device scenarios read the same ids. */
object OnboardingTestTags {
    const val SCREEN = "onboarding_screen"
    const val CONTENT = "onboarding_content"
    const val PAGER = "onboarding_pager"
    const val PAGE_INDICATOR = "onboarding_page_indicator"
    const val SCROLL_HINT = "onboarding_scroll_hint"
    const val AD_FRAME = "onboarding_ad_frame"
    const val BUTTON = "onboarding_button"

    fun title(page: Int): String = "onboarding_title_$page"

    fun illustration(page: Int): String = "onboarding_illustration_$page"
}

/** The icon before the label of the bottom button. */
internal enum class OnboardingButtonIcon { Arrow, Brush }

/** An arrow with "Next" on the first three pages, a brush with "Start drawing" on the last one. */
internal fun onboardingButtonIcon(page: Int): OnboardingButtonIcon =
    if (page == LAST_PAGE) OnboardingButtonIcon.Brush else OnboardingButtonIcon.Arrow

// Numbers of the design (docs/features/onboarding/design/context/) that the design system has no token for.
private val MaxColumnWidth = 411.dp
private val TopBarHeight = 48.dp
private val PageTopPadding = 4.dp
private val PageItemSpacing = 12.dp
private val ButtonBottomPadding = 20.dp
private val DotSize = 8.dp
private val CurrentDotWidth = 20.dp
private val DotSpacing = 6.dp
private val IllustrationMaxHeight = 190.dp

/** A lower drawing says nothing: it gives its place to the texts (plan T-058). */
private val IllustrationMinHeight = 48.dp

/** Height of the fade that tells there is more to scroll to. */
private val ScrollHintHeight = 32.dp

/** Top bar 48, smallest content 96, gap 24, button 52 and bottom padding 20: what the screen needs besides the card. */
private val HeightWithoutAd = 240.dp

/** The pager counts as resting on a page below this offset from it. */
private const val SETTLED_OFFSET = 0.001f

/**
 * Onboarding on its own entry of the back stack. [onFinished] is called at most once: when onboarding is skipped
 * (flag off, already completed) or when "Start drawing" was handled; both may come for the same finish, because the
 * stored mark turns the state into a skip.
 */
@Composable
fun OnboardingRoute(onFinished: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnFinished by rememberUpdatedState(onFinished)
    var finished by rememberSaveable { mutableStateOf(false) }
    val finish = remember {
        {
            if (!finished) {
                finished = true
                currentOnFinished()
            }
        }
    }
    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                OnboardingEffect.Finished -> finish()
            }
        }
    }
    val adAllowed = rememberNativeStepAdAllowed(AdPlacement.NATIVE_ONBOARDING)
    when (val state = uiState) {
        is OnboardingUiState.Pages -> OnboardingScreen(
            page = state.page,
            adAllowed = adAllowed,
            onNext = viewModel::onNext,
            onBack = viewModel::onBack,
            onPageSettled = viewModel::onPageSettled,
            onStartDrawing = viewModel::onStartDrawing,
        )

        OnboardingUiState.Skip -> {
            LaunchedEffect(Unit) { finish() }
            EmptyScreen()
        }

        // Usually one or two frames: no spinner.
        OnboardingUiState.Loading -> EmptyScreen()
    }
}

@Composable
private fun EmptyScreen() {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
}

/**
 * The four pages in a pager, the step ad card in a frame of fixed height outside the pager, and the button pinned to
 * the bottom at the same place on every page, with or without the card (spec onboarding, KB-4). [page] is the page
 * the view model holds; the pager follows it and reports through [onPageSettled] where a swipe came to rest.
 * [adAllowed] false leaves no frame for the card; so does a window too low for the card, the content and the button
 * (landscape phone, split screen). [stepAd] is replaced by tests, which have no ads controller.
 */
@Composable
fun OnboardingScreen(
    page: Int,
    adAllowed: Boolean,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onPageSettled: (Int) -> Unit,
    onStartDrawing: () -> Unit,
    modifier: Modifier = Modifier,
    stepAd: @Composable (step: Int, modifier: Modifier) -> Unit = { step, m ->
        NativeStepAd(AdPlacement.NATIVE_ONBOARDING, step = step, modifier = m)
    },
) {
    // Not saveable: the page that counts is the one the caller holds.
    val pagerState = remember { PagerState(currentPage = page) { PAGE_COUNT } }
    val currentOnPageSettled by rememberUpdatedState(onPageSettled)
    LaunchedEffect(page) {
        try {
            pagerState.animateScrollToPage(page)
        } catch (e: CancellationException) {
            // A drag stopped this scroll: keep watching. A new page cancels the effect itself.
            coroutineContext.ensureActive()
        }
        // From here only the user moves the pager.
        val settled = snapshotFlow {
            val still = !pagerState.isScrollInProgress && abs(pagerState.currentPageOffsetFraction) < SETTLED_OFFSET
            if (still) pagerState.currentPage else page
        }.first { it != page }
        currentOnPageSettled(settled)
    }
    BackHandler(enabled = page > 0, onBack = onBack)

    // The step card is an in-content ad: no floating ad layer next to it (MC-13).
    InContentAds(listOf(AdPlacement.NATIVE_ONBOARDING)) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .testTag(OnboardingTestTags.SCREEN),
        ) {
            val adHeight = NativeStepAdDefaults.height()
            val showAd = adAllowed && maxHeight >= adHeight + HeightWithoutAd
            Column(modifier = Modifier.align(Alignment.TopCenter).widthIn(max = MaxColumnWidth).fillMaxSize()) {
                PageCounter(page)
                PagesArea(
                    pagerState = pagerState,
                    page = page,
                    centered = !showAd,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                if (showAd) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = Spacing.md)
                            .fillMaxWidth()
                            .height(adHeight)
                            .testTag(OnboardingTestTags.AD_FRAME),
                    ) {
                        // The card changes when the new page has come to rest, not halfway through a swipe.
                        stepAd(pagerState.settledPage, Modifier.fillMaxSize())
                    }
                }
                Spacer(Modifier.height(Spacing.lg))
                PrimaryButton(
                    text = stringResource(
                        if (page ==
                            LAST_PAGE
                        ) {
                            R.string.onboarding_start
                        } else {
                            R.string.onboarding_next
                        },
                    ),
                    onClick = {
                        when {
                            page < LAST_PAGE -> onNext()

                            // Fast taps: "Start drawing" counts only once the last page shows.
                            pagerState.currentPage == LAST_PAGE -> onStartDrawing()
                        }
                    },
                    modifier = Modifier
                        .padding(horizontal = Spacing.md)
                        .fillMaxWidth()
                        .testTag(OnboardingTestTags.BUTTON),
                    icon = when (onboardingButtonIcon(page)) {
                        OnboardingButtonIcon.Arrow -> rememberVectorPainter(Icons.AutoMirrored.Rounded.ArrowForward)
                        OnboardingButtonIcon.Brush -> painterResource(R.drawable.ic_brush)
                    },
                )
                Spacer(Modifier.height(ButtonBottomPadding))
            }
        }
    }
}

@Composable
private fun PageCounter(page: Int) {
    Box(
        modifier = Modifier.fillMaxWidth().height(TopBarHeight).padding(start = Spacing.lg, end = Spacing.sm),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = stringResource(R.string.onboarding_page_counter, page + 1, PAGE_COUNT),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The pager and, under it, the dots, as one block that scrolls when it does not fit. The block sits at the top above
 * the ad card and in the middle of the free space without it ([centered]), as in the design.
 */
@Composable
private fun PagesArea(pagerState: PagerState, page: Int, centered: Boolean, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        // The texts come first: the illustration gets the space they leave, keeping its ratio (spec onboarding, KB-6).
        // The tallest page counts, so the four illustrations have one size.
        val aroundIllustration = PageTopPadding + PageItemSpacing * 3 + DotSize + Spacing.sm
        val left = maxHeight - tallestTexts(maxWidth - Spacing.lg * 2) - aroundIllustration
        val illustrationHeight = if (left < IllustrationMinHeight) 0.dp else min(left, IllustrationMaxHeight)
        val illustrationWidth = min(
            illustrationHeight * (ILLUSTRATION_DESIGN_WIDTH / ILLUSTRATION_DESIGN_HEIGHT),
            (maxWidth - Spacing.lg * 2).coerceAtLeast(0.dp),
        )
        val scrollState = rememberScrollState()
        // The four pages share one scroll position: a new page starts at its top.
        LaunchedEffect(pagerState.currentPage) { scrollState.scrollTo(0) }
        Column(
            modifier = Modifier
                .align(if (centered) Alignment.Center else Alignment.TopCenter)
                .verticalScroll(scrollState)
                .testTag(OnboardingTestTags.CONTENT),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().testTag(OnboardingTestTags.PAGER),
                verticalAlignment = Alignment.Top,
            ) { index ->
                OnboardingPageContent(index = index, illustrationWidth = illustrationWidth)
            }
            Spacer(Modifier.height(PageItemSpacing))
            PageDots(current = page)
        }
        // Before the first measure the end of the scroll is not known yet: no hint, or it would flash.
        if (scrollState.canScrollForward && scrollState.maxValue != Int.MAX_VALUE) {
            val background = MaterialTheme.colorScheme.background
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(ScrollHintHeight)
                    .background(Brush.verticalGradient(listOf(background.copy(alpha = 0f), background)))
                    .testTag(OnboardingTestTags.SCROLL_HINT),
            )
        }
    }
}

/** The height of title and description of the page that needs most, laid out in [width]. */
@Composable
private fun tallestTexts(width: Dp): Dp {
    val measurer = rememberTextMeasurer()
    val titleStyle = MaterialTheme.typography.headlineSmall
    val descriptionStyle = MaterialTheme.typography.bodyLarge
    val texts = OnboardingPages.map { stringResource(it.title) to stringResource(it.description) }
    val density = LocalDensity.current
    return remember(measurer, texts, width, density, titleStyle, descriptionStyle) {
        with(density) {
            val constraints = Constraints(maxWidth = width.roundToPx().coerceAtLeast(0))
            texts.maxOf { (title, description) ->
                measurer.measure(title, titleStyle, constraints = constraints).size.height +
                    measurer.measure(description, descriptionStyle, constraints = constraints).size.height
            }.toDp()
        }
    }
}

@Composable
private fun OnboardingPageContent(index: Int, illustrationWidth: Dp) {
    val content = OnboardingPages[index]
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = Spacing.lg, top = PageTopPadding, end = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(PageItemSpacing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (illustrationWidth > 0.dp) {
            OnboardingIllustration(
                kind = content.illustration,
                modifier = Modifier
                    .size(
                        width = illustrationWidth,
                        height = illustrationWidth * (ILLUSTRATION_DESIGN_HEIGHT / ILLUSTRATION_DESIGN_WIDTH),
                    )
                    .testTag(OnboardingTestTags.illustration(index)),
            )
        }
        // No line limit: at the largest font scale the texts wrap and the block scrolls.
        Text(
            text = stringResource(content.title),
            modifier = Modifier.fillMaxWidth().testTag(OnboardingTestTags.title(index)),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(content.description),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** One dot per page, the current one wider and in the primary color. It stays in place while the pages slide. */
@Composable
private fun PageDots(current: Int) {
    Row(
        modifier = Modifier.testTag(OnboardingTestTags.PAGE_INDICATOR),
        horizontalArrangement = Arrangement.spacedBy(DotSpacing),
    ) {
        repeat(PAGE_COUNT) { index ->
            val selected = index == current
            Box(
                Modifier
                    .size(width = if (selected) CurrentDotWidth else DotSize, height = DotSize)
                    .background(
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        shape = RoundedCornerShape(DotSize / 2),
                    ),
            )
        }
    }
}
