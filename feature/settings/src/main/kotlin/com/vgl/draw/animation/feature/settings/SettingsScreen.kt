package com.vgl.draw.animation.feature.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.BottomAdBarScaffold
import com.vgl.draw.animation.core.ads.rememberMarkLeavingApp
import com.vgl.draw.animation.core.ads.rememberPrivacyOptions
import com.vgl.draw.animation.core.data.settings.DeviceSettingsValues
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import kotlinx.coroutines.launch

// Numbers of design/context/SettingsScreen_default_*.md that have no Spacing token.
private val TopBarHeight = 64.dp
private val HeaderMinHeight = 40.dp
private val RowMinHeight = 56.dp
private val IconSize = 24.dp
private val IconButtonSize = 48.dp

// The widest value at twice the font size still leaves "Version" on one line (plan T-016, section 4.1).
private val ValueMaxWidth = 132.dp

/**
 * Stateful entry point used by navigation (spec settings, KB-1 to KB-10). [onBack] leaves the screen: the top bar's
 * back button and the Settings flag turned off. [privacyOptions] gives the action of "Ad privacy choices", null where
 * the form is not required (no row then); [bottomBar] draws `settings_bottom`; [onLeftApp] is called after a link
 * opened another app, so coming back shows no resume ad. Tests pass fakes for the three.
 */
@Composable
internal fun SettingsRoute(
    onBack: () -> Unit,
    onRestoreFile: (String) -> Boolean,
    viewModel: SettingsViewModel = hiltViewModel(),
    privacyOptions: @Composable () -> (() -> Unit)? = { rememberPrivacyOptions() },
    bottomBar: @Composable (content: @Composable (PaddingValues) -> Unit) -> Unit = {
        BottomAdBarScaffold(AdPlacement.SETTINGS_BOTTOM, content = it)
    },
    onLeftApp: () -> Unit = rememberMarkLeavingApp(),
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    filePickers: @Composable (
        onCreated: (String?) -> Unit,
        onOpened: (String?) -> Unit,
        onUnavailable: () -> Unit,
    ) -> SettingsFilePickers = { a, b, c -> rememberSettingsFilePickers(a, b, c) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val versionName = remember(context) { appVersionName(context) }
    val scope = rememberCoroutineScope()
    // A new message replaces the one on screen, as on the project list.
    val show: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }
    val comingSoon = stringResource(R.string.settings_coming_soon)
    val saveFailed = stringResource(R.string.settings_save_failed)
    val linkFailed = stringResource(R.string.settings_link_failed)
    val currentOnBack by rememberUpdatedState(onBack)
    val currentShow by rememberUpdatedState(show)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                SettingsEffect.SaveFailed -> currentShow(saveFailed)
                SettingsEffect.Close -> currentOnBack()
                // Skeleton of plan T-017, step 3: handled with the code commit.
                else -> Unit
            }
        }
    }
    val openLinkOrReport: (Boolean) -> Unit = { opened -> if (opened) onLeftApp() else show(linkFailed) }
    SettingsScreen(
        uiState = uiState,
        versionName = versionName,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onFrameRateClick = viewModel::onFrameRateClick,
        onCanvasClick = viewModel::onCanvasClick,
        onStylusPressureChange = viewModel::onStylusPressureChange,
        // Back up and restore come with T-017.
        onBackupClick = { show(comingSoon) },
        onRestoreClick = { show(comingSoon) },
        onAdPrivacyClick = privacyOptions(),
        onPrivacyPolicyClick = { openLinkOrReport(openLink(context, PRIVACY_POLICY_URL)) },
        onRateClick = { openLinkOrReport(openRatePage(context)) },
        onFrameRateSelected = viewModel::onFrameRateSelected,
        onAspectRatioSelected = viewModel::onAspectRatioSelected,
        onPickerDismiss = viewModel::onPickerDismiss,
        bottomBar = bottomBar,
    )
}

/**
 * Stateless screen (design SettingsScreen_default_*): a fixed top bar, then the three groups in a scrolling column
 * above [bottomBar]. The column ends where the bar starts, so no row is ever under the bar; it keeps at its end the
 * largest space the bar has taken, so the rows do not move when the ad fails and the bar shrinks (spec KB-9).
 * "Ad privacy choices" shows only when [onAdPrivacyClick] is not null. [scrollState] is a parameter for tests.
 */
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    versionName: String,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onFrameRateClick: () -> Unit,
    onCanvasClick: () -> Unit,
    onStylusPressureChange: (Boolean) -> Unit,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onAdPrivacyClick: (() -> Unit)?,
    onPrivacyPolicyClick: () -> Unit,
    onRateClick: () -> Unit,
    onFrameRateSelected: (Int) -> Unit,
    onAspectRatioSelected: (String) -> Unit,
    onPickerDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    bottomBar: @Composable (content: @Composable (PaddingValues) -> Unit) -> Unit = {
        BottomAdBarScaffold(AdPlacement.SETTINGS_BOTTOM, content = it)
    },
    scrollState: ScrollState = rememberScrollState(),
) {
    val ready = uiState as? SettingsUiState.Ready
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag(SettingsTestTags.SCREEN),
    ) {
        TopBar(onBack)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (ready != null) {
                bottomBar { padding ->
                    val bar = padding.calculateBottomPadding()
                    val kept = remember { KeptSpace() }
                    if (bar > kept.value) kept.value = bar
                    Box(Modifier.fillMaxSize()) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                // Before the scroll: the scrolling area itself ends at the bar.
                                .padding(bottom = bar)
                                .testTag(SettingsTestTags.CONTENT)
                                .verticalScroll(scrollState),
                        ) {
                            Rows(
                                state = ready,
                                versionName = versionName,
                                onFrameRateClick = onFrameRateClick,
                                onCanvasClick = onCanvasClick,
                                onStylusPressureChange = onStylusPressureChange,
                                onBackupClick = onBackupClick,
                                onRestoreClick = onRestoreClick,
                                onAdPrivacyClick = onAdPrivacyClick,
                                onPrivacyPolicyClick = onPrivacyPolicyClick,
                                onRateClick = onRateClick,
                            )
                            Spacer(Modifier.height(kept.value - bar))
                        }
                        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).padding(bottom = bar))
                    }
                }
            }
        }
    }
    when (ready?.picker) {
        SettingsPicker.FRAME_RATE -> SettingsPickerDialog(
            title = stringResource(R.string.settings_frame_rate),
            options = DeviceSettingsValues.FRAME_RATES.map {
                PickerOption("$it", stringResource(R.string.settings_frame_rate_value, it), it == ready.frameRate)
            },
            onSelect = { onFrameRateSelected(it.toInt()) },
            onDismiss = onPickerDismiss,
        )
        SettingsPicker.CANVAS -> SettingsPickerDialog(
            title = stringResource(R.string.settings_canvas),
            options = DeviceSettingsValues.ASPECT_RATIOS.map { PickerOption(it, it, it == ready.aspectRatio) },
            onSelect = onAspectRatioSelected,
            onDismiss = onPickerDismiss,
        )
        null -> Unit
    }
}

/** The largest bottom space the bar has taken on this screen. Not a state: it is read where it is written. */
private class KeptSpace {
    var value: Dp = 0.dp
}

@Composable
private fun TopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TopBarHeight)
            .padding(start = Spacing.xs, end = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(IconButtonSize).testTag(SettingsTestTags.BACK)) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = stringResource(R.string.settings_back),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Rows(
    state: SettingsUiState.Ready,
    versionName: String,
    onFrameRateClick: () -> Unit,
    onCanvasClick: () -> Unit,
    onStylusPressureChange: (Boolean) -> Unit,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onAdPrivacyClick: (() -> Unit)?,
    onPrivacyPolicyClick: () -> Unit,
    onRateClick: () -> Unit,
) {
    SectionHeader(stringResource(R.string.settings_section_drawing))
    SettingRow(
        icon = R.drawable.ic_speed,
        title = stringResource(R.string.settings_frame_rate),
        value = stringResource(R.string.settings_frame_rate_value, state.frameRate),
        tag = SettingsTestTags.FRAME_RATE,
        action = Modifier.clickable(role = Role.Button, onClick = onFrameRateClick),
    )
    SettingRow(
        icon = R.drawable.ic_aspect_ratio,
        title = stringResource(R.string.settings_canvas),
        value = state.aspectRatio,
        tag = SettingsTestTags.CANVAS,
        action = Modifier.clickable(role = Role.Button, onClick = onCanvasClick),
    )
    SettingRow(
        icon = R.drawable.ic_stylus,
        title = stringResource(R.string.settings_stylus),
        value = stringResource(if (state.stylusPressure) R.string.settings_on else R.string.settings_off),
        tag = SettingsTestTags.STYLUS,
        action = Modifier.toggleable(
            value = state.stylusPressure,
            role = Role.Switch,
            onValueChange = onStylusPressureChange,
        ),
    )
    SectionHeader(stringResource(R.string.settings_section_projects))
    SettingRow(
        icon = R.drawable.ic_save_alt,
        title = stringResource(R.string.settings_backup),
        value = stringResource(R.string.settings_backup_value),
        tag = SettingsTestTags.BACKUP,
        action = Modifier.clickable(role = Role.Button, onClick = onBackupClick),
    )
    SettingRow(
        icon = R.drawable.ic_settings_upload_file,
        title = stringResource(R.string.settings_restore),
        value = null,
        tag = SettingsTestTags.RESTORE,
        action = Modifier.clickable(role = Role.Button, onClick = onRestoreClick),
    )
    SettingRow(
        icon = R.drawable.ic_history,
        title = stringResource(R.string.settings_autosave),
        value = stringResource(R.string.settings_autosave_value),
        tag = SettingsTestTags.AUTOSAVE,
        action = ViewOnly,
    )
    SectionHeader(stringResource(R.string.settings_section_about))
    if (onAdPrivacyClick != null) {
        SettingRow(
            icon = R.drawable.ic_shield_person,
            title = stringResource(R.string.settings_ad_privacy),
            value = null,
            tag = SettingsTestTags.AD_PRIVACY,
            action = Modifier.clickable(role = Role.Button, onClick = onAdPrivacyClick),
        )
    }
    SettingRow(
        icon = R.drawable.ic_policy,
        title = stringResource(R.string.settings_privacy_policy),
        value = null,
        tag = SettingsTestTags.PRIVACY_POLICY,
        action = Modifier.clickable(role = Role.Button, onClick = onPrivacyPolicyClick),
    )
    SettingRow(
        icon = R.drawable.ic_star,
        title = stringResource(R.string.settings_rate),
        value = null,
        tag = SettingsTestTags.RATE,
        action = Modifier.clickable(role = Role.Button, onClick = onRateClick),
    )
    SettingRow(
        icon = R.drawable.ic_info,
        title = stringResource(R.string.settings_version),
        value = versionName.ifEmpty { null },
        tag = SettingsTestTags.VERSION,
        action = ViewOnly,
    )
}

// A row that is only read: its texts are read together, and it takes no tap.
private val ViewOnly = Modifier.semantics(mergeDescendants = true) {}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = HeaderMinHeight)
            .padding(start = Spacing.md, top = Spacing.md, end = Spacing.md, bottom = Spacing.xs)
            .semantics { heading() },
    )
}

/**
 * A row of the list: 24 dp icon, title taking the rest, value on the right ([ValueMaxWidth] at most), at least
 * [RowMinHeight] high and taller with large text. [action] makes it a button, a switch, or a view-only row.
 */
@Composable
private fun SettingRow(@DrawableRes icon: Int, title: String, value: String?, tag: String, action: Modifier) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .then(action)
            .testTag(tag)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(IconSize),
            tint = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = ValueMaxWidth),
            )
        }
    }
}

/** Tags of the Settings screen, also resource ids for UI Automator. */
object SettingsTestTags {
    const val SCREEN = "settings_screen"
    const val BACK = "settings_back"
    const val CONTENT = "settings_content"
    const val FRAME_RATE = "settings_frame_rate"
    const val CANVAS = "settings_canvas"
    const val STYLUS = "settings_stylus"
    const val BACKUP = "settings_backup"
    const val BACKUP_PROGRESS = "settings_backup_progress"
    const val RESTORE = "settings_restore"
    const val AUTOSAVE = "settings_autosave"
    const val AD_PRIVACY = "settings_ad_privacy"
    const val PRIVACY_POLICY = "settings_privacy_policy"
    const val RATE = "settings_rate"
    const val VERSION = "settings_version"
    const val PICKER = "settings_picker"
    const val PICKER_CANCEL = "settings_picker_cancel"
    const val OPTION_PREFIX = "settings_option_"

    /** The tag of the picker choice [value] ("24", "16:9"). */
    fun option(value: String): String = OPTION_PREFIX + value
}
