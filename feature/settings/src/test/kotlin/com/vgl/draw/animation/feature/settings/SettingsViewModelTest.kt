package com.vgl.draw.animation.feature.settings

import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDeviceSettingsRepository()
    private val flags = FakeFeatureFlags()
    private val logger = RecordingAppLogger()

    private fun TestScope.newViewModel(
        featureFlags: FakeFeatureFlags = flags,
    ): Pair<SettingsViewModel, List<SettingsEffect>> {
        val viewModel =
            SettingsViewModel(repository, FakeSettingsBackupRepository(), featureFlags, RecordingAnalytics(), logger)
        val effects = mutableListOf<SettingsEffect>()
        // The state is shared while collected (WhileSubscribed), as the screen does.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return viewModel to effects
    }

    private fun SettingsViewModel.ready(): SettingsUiState.Ready = uiState.value as SettingsUiState.Ready

    @Test
    fun nothingStored_showsDefaults() = runTest {
        val (viewModel, _) = newViewModel()
        assertEquals(SettingsUiState.Ready(12, "9:16", stylusPressure = true, picker = null), viewModel.uiState.value)

        // Control: a stored value reaches the state.
        repository.frameRate.value = 24
        assertEquals(24, viewModel.ready().frameRate)
    }

    @Test
    fun frameRateSelected_savesAndCloses() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onFrameRateClick()
        assertEquals(SettingsPicker.FRAME_RATE, viewModel.ready().picker)

        viewModel.onFrameRateSelected(24)
        assertEquals(null, viewModel.ready().picker)
        assertEquals(24, viewModel.ready().frameRate)
        assertEquals(listOf("frameRate=24"), repository.writes)
        assertEquals(24, repository.frameRate.value)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun aspectRatioSelected_savesAndCloses() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onCanvasClick()
        assertEquals(SettingsPicker.CANVAS, viewModel.ready().picker)

        viewModel.onAspectRatioSelected("16:9")
        assertEquals(null, viewModel.ready().picker)
        assertEquals("16:9", viewModel.ready().aspectRatio)
        assertEquals(listOf("aspectRatio=16:9"), repository.writes)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun pickerDismissed_writesNothing() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onFrameRateClick()
        viewModel.onPickerDismiss()
        assertEquals(null, viewModel.ready().picker)
        assertEquals(12, viewModel.ready().frameRate)
        assertEquals(emptyList<String>(), repository.writes)

        // Control: choosing writes once.
        viewModel.onFrameRateClick()
        viewModel.onFrameRateSelected(8)
        assertEquals(listOf("frameRate=8"), repository.writes)
    }

    @Test
    fun writeFails_keepsValueAndReports() = runTest {
        val (viewModel, effects) = newViewModel()
        // Control: a write that works changes the value and reports nothing.
        viewModel.onStylusPressureChange(false)
        assertEquals(false, viewModel.ready().stylusPressure)
        viewModel.onStylusPressureChange(true)
        assertTrue(effects.isEmpty())

        repository.failWrites = true
        viewModel.onFrameRateClick()
        viewModel.onFrameRateSelected(24)
        assertEquals(12, viewModel.ready().frameRate)
        assertEquals(null, viewModel.ready().picker)
        assertEquals(listOf(SettingsEffect.SaveFailed), effects)

        viewModel.onCanvasClick()
        viewModel.onAspectRatioSelected("1:1")
        assertEquals("9:16", viewModel.ready().aspectRatio)
        assertEquals(null, viewModel.ready().picker)
        assertEquals(2, effects.size)

        viewModel.onStylusPressureChange(false)
        assertEquals(true, viewModel.ready().stylusPressure)
        assertEquals(List(3) { SettingsEffect.SaveFailed }, effects)

        val warnings = logger.entries.filter { it.level == LogLevel.WARN && it.tag == "Settings" }
        assertEquals(3, warnings.size)
    }

    @Test
    fun flagTurnsOff_closes() = runTest {
        val (_, effects) = newViewModel()
        assertTrue(effects.isEmpty())

        flags[FeatureFlag.SETTINGS] = false
        assertEquals(listOf(SettingsEffect.Close), effects)
    }

    @Test
    fun flagFlowEnds_staysOpen() = runTest {
        // Staging turns the flag on locally: a flow that completes after one value.
        val (viewModel, effects) = newViewModel(FakeFeatureFlags(finished = true))
        assertTrue(effects.isEmpty())
        assertEquals(12, viewModel.ready().frameRate)

        // Control: a flow that completes after an "off" value closes.
        val (_, offEffects) = newViewModel(FakeFeatureFlags(FeatureFlag.SETTINGS, finished = true))
        assertEquals(listOf(SettingsEffect.Close), offEffects)
    }
}
