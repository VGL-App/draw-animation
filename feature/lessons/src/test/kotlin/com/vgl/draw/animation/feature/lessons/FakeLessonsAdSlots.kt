package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.BottomAdBarDefaults
import com.vgl.draw.animation.core.ads.BottomAdBarLayout
import com.vgl.draw.animation.core.ads.NativeAdAssets
import com.vgl.draw.animation.core.ads.NativeAdCard
import com.vgl.draw.animation.core.ads.NativeAdSize
import com.vgl.draw.animation.core.ads.inListAdPositions

/** Tag of the fake native ad in the bottom bar's slot. */
const val FAKE_BOTTOM_BAR_TAG = "fake_bottom_bar"

/**
 * Ad slots with fixed ads (tests have no ads controller): the bottom bar with a small card and a card after every 4
 * lessons. The ad cells come [lateFrames] frames after the screen, as the real ones do once ads are allowed;
 * [adsOn] false holds them back until the test sets it. The space of the bottom bar comes [lateBarFrames] frames after
 * the screen: the real one comes even later than the cells. [barOn] false takes the bar away.
 */
class FakeLessonsAdSlots(private val lateFrames: Int = 0, private val lateBarFrames: Int = 0) : LessonsAdSlots {
    var adsOn by mutableStateOf(true)
    var barOn by mutableStateOf(true)

    /** How often the grid was built without its ad cells. */
    var builtWithoutAds = 0
        private set

    @Composable
    override fun BottomBar(content: @Composable (PaddingValues) -> Unit) {
        val here = hereAfter(lateBarFrames) && barOn
        val bar: @Composable (Modifier) -> Unit = {
            NativeAdCard(barAssets, NativeAdSize.SMALL, it.testTag(FAKE_BOTTOM_BAR_TAG))
        }
        BottomAdBarLayout(
            reservation = if (here) BottomAdBarDefaults.nativeReservation() else 0.dp,
            slot = if (here) bar else null,
            layer = null,
            content = content,
        )
    }

    @Composable
    override fun rememberGridAds(): LessonsGridAds {
        val here by rememberUpdatedState(hereAfter(lateFrames))
        return remember {
            object : LessonsGridAds {
                override fun positions(cardCount: Int): List<Int> {
                    if (here && adsOn) return inListAdPositions(cardCount, AdPlacement.LESSONS_GRID.nativeEvery!!)
                    builtWithoutAds++
                    return emptyList()
                }

                @Composable
                override fun Cell(modifier: Modifier) {
                    NativeAdCard(gridAssets, NativeAdSize.CARD, modifier, cardHeight = LESSONS_GRID_AD_HEIGHT)
                }
            }
        }
    }

    @Composable
    private fun hereAfter(frames: Int): Boolean {
        var here by remember { mutableStateOf(frames == 0) }
        LaunchedEffect(Unit) {
            repeat(frames) { withFrameNanos {} }
            here = true
        }
        return here
    }

    private companion object {
        val barAssets = NativeAdAssets(
            headline = "Sponsored app name",
            advertiser = null,
            body = "Native ad, bottom bar",
            callToAction = "Install",
            icon = null,
            hasMedia = true,
        )
        val gridAssets = NativeAdAssets(
            headline = "Sponsored app name",
            advertiser = "Advertiser",
            body = null,
            callToAction = "Install",
            icon = null,
            hasMedia = true,
        )
    }
}
