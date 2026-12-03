package com.vgl.draw.animation.feature.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.ads.BottomAdBarDefaults
import com.vgl.draw.animation.core.ads.BottomAdBarLayout
import com.vgl.draw.animation.core.ads.NativeAdAssets
import com.vgl.draw.animation.core.ads.NativeAdCard
import com.vgl.draw.animation.core.ads.NativeAdSize
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.data.settings.DeviceSettingsRepository
import com.vgl.draw.animation.core.data.settings.DeviceSettingsValues
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * [DeviceSettingsRepository] in memory. Each write is recorded in [writes] ("frameRate=24"), then throws an
 * [IOException] without changing the value while [failWrites] is true.
 */
class FakeDeviceSettingsRepository : DeviceSettingsRepository {
    val frameRate = MutableStateFlow(DeviceSettingsValues.DEFAULT_FRAME_RATE)
    val aspectRatio = MutableStateFlow(DeviceSettingsValues.DEFAULT_ASPECT_RATIO)
    val stylus = MutableStateFlow(DeviceSettingsValues.DEFAULT_STYLUS_PRESSURE)
    val writes = mutableListOf<String>()
    var failWrites = false

    override val defaultFrameRate: Flow<Int> = frameRate
    override val defaultAspectRatio: Flow<String> = aspectRatio
    override val stylusPressure: Flow<Boolean> = stylus
    override val firstStrokeDrawn: Flow<Boolean> = MutableStateFlow(false)

    override suspend fun setDefaultFrameRate(frameRate: Int) {
        write("frameRate=$frameRate")
        this.frameRate.value = frameRate
    }

    override suspend fun setDefaultAspectRatio(aspectRatio: String) {
        write("aspectRatio=$aspectRatio")
        this.aspectRatio.value = aspectRatio
    }

    override suspend fun setStylusPressure(enabled: Boolean) {
        write("stylus=$enabled")
        stylus.value = enabled
    }

    override suspend fun markFirstStrokeDrawn(): Boolean = true

    private fun write(entry: String) {
        writes += entry
        if (failWrites) throw IOException("disk full")
    }
}

/** Every flag on, except [off]; [finished]: each flag is a flow that completes after one value, as on staging. */
class FakeFeatureFlags(vararg off: FeatureFlag, private val finished: Boolean = false) : FeatureFlags {
    private val values: Map<FeatureFlag, MutableStateFlow<Boolean>> =
        FeatureFlag.entries.associateWith { MutableStateFlow(it !in off) }

    operator fun set(flag: FeatureFlag, enabled: Boolean) {
        values.getValue(flag).value = enabled
    }

    override fun enabled(flag: FeatureFlag): Flow<Boolean> =
        if (finished) flowOf(values.getValue(flag).value) else values.getValue(flag)
}

/** Tag of the fake native ad in the bottom bar's slot. */
const val FAKE_BOTTOM_BAR_TAG = "fake_bottom_bar"

/** Texts of the design's ad (design/context/SettingsScreen_default_*.md). */
val fakeBottomBarAssets = NativeAdAssets(
    headline = "Sponsored app name",
    advertiser = null,
    body = "Native ad, bottom bar",
    callToAction = "Install",
    icon = null,
    hasMedia = true,
)

/**
 * A bottom bar with a fixed small native ad (tests have no ads controller). [reservation] is the space the slot takes:
 * null (or no state) keeps [BottomAdBarDefaults.nativeReservation], 0 dp draws no slot, as after a failed load.
 */
fun fakeBottomBar(reservation: State<Dp?>? = null): @Composable (@Composable (PaddingValues) -> Unit) -> Unit =
    { content ->
        val space = reservation?.value ?: BottomAdBarDefaults.nativeReservation()
        BottomAdBarLayout(
            reservation = space,
            slot = if (space > 0.dp) {
                { NativeAdCard(fakeBottomBarAssets, NativeAdSize.SMALL, it.testTag(FAKE_BOTTOM_BAR_TAG)) }
            } else {
                null
            },
            layer = null,
            content = content,
        )
    }

/** No bottom bar: the placement is off. */
val noBottomBar: @Composable (@Composable (PaddingValues) -> Unit) -> Unit = { content -> content(PaddingValues()) }
