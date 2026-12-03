package com.vgl.draw.animation.feature.projects

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration

private const val WIDE_MIN_WIDTH_DP = 600
private const val WIDE_MIN_HEIGHT_DP = 480

/**
 * Whether the window is wide, like an unfolded phone (spec projects, KB-12; plan T-014): the list then has three
 * columns and "New animation" in the top bar, and the app shell a navigation rail instead of the bottom bar. One
 * place decides, so the rail and the grid always change together. It reads the size of the window, not the space
 * left to the screen (577 dp beside the rail).
 */
@Composable
@ReadOnlyComposable
fun isWideWindow(): Boolean =
    // 600 and 480. A landscape phone is wide but low; on a small one, three columns push the ad media under 120 dp.
    LocalConfiguration.current.run { screenWidthDp >= WIDE_MIN_WIDTH_DP && screenHeightDp >= WIDE_MIN_HEIGHT_DP }
