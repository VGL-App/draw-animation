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
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.data.settings.DeviceSettingsRepository
import com.vgl.draw.animation.core.data.settings.DeviceSettingsValues
import com.vgl.draw.animation.core.project.backup.BackupExportResult
import com.vgl.draw.animation.feature.settings.data.SettingsBackupRepository
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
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

/**
 * [SettingsBackupRepository] in memory, on 2026-11-21. [projectsExist] is what `hasProjects` emits. Each write adds
 * its target to [targets] and returns [result]; while [gate] is set it first waits until the test completes the gate
 * ([writing] counts the writes waiting or running, [cancelled] those stopped by a cancellation).
 * [replaysToLaterCollectors] false: only the first collection of `hasProjects` gets values, as when the project list
 * is still read again after the screen came back.
 */
class FakeSettingsBackupRepository(hasProjects: Boolean = true) : SettingsBackupRepository {
    val projectsExist = MutableStateFlow(hasProjects)
    var result: BackupExportResult = BackupExportResult.Success(4)
    var gate: CompletableDeferred<Unit>? = null
    val targets = mutableListOf<String>()
    var writing = 0
        private set
    var cancelled = 0
        private set
    var replaysToLaterCollectors = true
    private var collections = 0

    override val hasProjects: Flow<Boolean> = flow {
        collections++
        if (collections == 1 || replaysToLaterCollectors) emitAll(projectsExist) else awaitCancellation()
    }

    override fun suggestedFileName(): String = "Frameloop-backup-2026-11-21.frameloop"

    override suspend fun backUpAll(target: String): BackupExportResult {
        targets += target
        writing++
        try {
            gate?.await()
        } catch (e: CancellationException) {
            cancelled++
            throw e
        } finally {
            writing--
        }
        return result
    }

    /** Makes the next writes wait until [finishWrite]. */
    fun holdWrites() {
        gate = CompletableDeferred()
    }

    /** Lets the waiting write finish and later writes run at once. */
    fun finishWrite() {
        val current = gate
        gate = null
        current?.complete(Unit)
    }
}

/** Records every analytics event. */
class RecordingAnalytics : Analytics {
    private val recorded = mutableListOf<AnalyticsEvent>()

    val events: List<AnalyticsEvent> get() = synchronized(recorded) { recorded.toList() }

    override fun log(event: AnalyticsEvent) {
        synchronized(recorded) { recorded += event }
    }
}

/**
 * [SettingsFilePickers] answered by hand. [created] holds the suggested name of each create picker opened, [opened]
 * counts the open pickers. [completeCreate] and [completeOpen] answer the last picker as the system would (null:
 * closed without a file). [unavailable] true: opening a picker reports that no picker exists, as the real one does on
 * `ActivityNotFoundException`.
 */
class FakeSettingsFilePickers {
    val created = mutableListOf<String>()
    var opened = 0
        private set
    var unavailable = false

    private var onCreated: (String?) -> Unit = {}
    private var onOpened: (String?) -> Unit = {}
    private var onUnavailable: () -> Unit = {}

    private val pickers = object : SettingsFilePickers {
        override fun createBackupFile(suggestedName: String) {
            if (unavailable) {
                onUnavailable()
                return
            }
            created += suggestedName
        }

        override fun openBackupFile() {
            if (unavailable) {
                onUnavailable()
                return
            }
            opened++
        }
    }

    /** What the route takes as its `filePickers` parameter. Keeps the callbacks of the latest composition. */
    val factory: @Composable ((String?) -> Unit, (String?) -> Unit, () -> Unit) -> SettingsFilePickers =
        { created, opened, unavailable ->
            onCreated = created
            onOpened = opened
            onUnavailable = unavailable
            pickers
        }

    fun completeCreate(uri: String?) = onCreated(uri)

    fun completeOpen(uri: String?) = onOpened(uri)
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
