package com.vgl.draw.animation.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgl.draw.animation.core.ads.InContentAds
import com.vgl.draw.animation.core.ads.PrivacyOptionsButton
import com.vgl.draw.animation.core.designsystem.component.PrimaryButton
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.backup.BackupFileNames
import com.vgl.draw.animation.core.project.model.ProjectId
import java.time.ZoneId
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// Numbers of design/context/ProjectsScreen_*.md that have no Spacing token.
private val TopBarHeight = 64.dp
private val TopBarStartPadding = 20.dp
private val WordmarkDot = 14.dp
private val EmptyTopPadding = 28.dp
private val EmptyGap = 12.dp
private val ButtonMinHeight = 52.dp
private val ButtonCorner = 16.dp
private val ButtonIcon = 18.dp
private val EmptyAdTopPadding = 24.dp

// The phone frame of the design: on a wide window the empty state keeps one column this wide (spec question 21).
private val EmptyMaxWidth = 411.dp

/**
 * Stateful entry point used by navigation. A null callback means its destination does not exist yet: the screen
 * shows "Coming soon" instead. [onFeatureDisabled] is called once, also across recreations, when the flag is off.
 * [privacyOptionsButton] goes to [ProjectsScreen].
 *
 * Backing up and restoring (plan T-013) open the system pickers of [filePickers] (tests pass fakes). The project
 * waiting for its backup file, and the source of the open picker, are saved, so a result that comes back after the
 * activity was built again still goes to the right project. [restoreRequest] is a file to restore asked by Settings
 * (T-017): [onRestoreRequestConsumed] is called before the restore starts, so a recreated screen does not start it
 * again.
 */
@Composable
internal fun ProjectsRoute(
    viewModel: ProjectsViewModel = hiltViewModel(),
    onNewProject: (() -> Unit)?,
    onOpenProject: ((ProjectId) -> Unit)?,
    onOpenLessons: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onFeatureDisabled: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    gridState: LazyGridState = rememberLazyGridState(),
    privacyOptionsButton: @Composable (Modifier) -> Unit = { PrivacyOptionsButton(it) },
    filePickers: @Composable (
        onBackupFileCreated: (String?) -> Unit,
        onBackupFileOpened: (String?) -> Unit,
        onPickerUnavailable: () -> Unit,
    ) -> ProjectsFilePickers = { created, opened, unavailable ->
        rememberSystemFilePickers(created, opened, unavailable)
    },
    restoreRequest: String? = null,
    onRestoreRequestConsumed: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val thumbnails by viewModel.thumbnails.collectAsStateWithLifecycle()
    val menuState by viewModel.menuState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val comingSoon = stringResource(R.string.projects_coming_soon)
    val cannotOpen = stringResource(R.string.projects_cannot_open)
    val messages = ProjectsMessage.entries.associateWith { stringResource(it.textRes) }
    // Each message shows at once: the one showing is dismissed. This host only has short messages that hide by
    // themselves; "Duplicating…" has a host of its own (ProjectsScreen) and steps aside while this host shows one.
    val show: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }
    val currentOpenProject by rememberUpdatedState(onOpenProject)
    val currentGridState by rememberUpdatedState(gridState)
    val currentMessages by rememberUpdatedState(messages)
    // The project whose backup file is being chosen (ProjectId.value and name: a Bundle holds both without a Saver).
    var pendingBackupId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingBackupName by rememberSaveable { mutableStateOf<String?>(null) }
    var restorePickSource by rememberSaveable { mutableStateOf(RestoreSource.PROJECTS) }
    val pickers = filePickers(
        { uri ->
            val id = pendingBackupId
            val name = pendingBackupName
            pendingBackupId = null
            pendingBackupName = null
            if (uri != null && id != null && name != null) viewModel.onBackupFileChosen(ProjectId(id), name, uri)
        },
        { uri -> if (uri != null) viewModel.startRestore(uri, restorePickSource) },
        {
            pendingBackupId = null
            pendingBackupName = null
            viewModel.onPickerUnavailable()
        },
    )
    val currentPickers by rememberUpdatedState(pickers)
    val openRestorePicker: (RestoreSource) -> Unit = { source ->
        restorePickSource = source
        currentPickers.openBackupFile()
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ProjectsEffect.OpenProject -> currentOpenProject?.invoke(effect.id) ?: show(comingSoon)
                ProjectsEffect.ShowCannotOpen -> show(cannotOpen)
                ProjectsEffect.ShowComingSoon -> show(comingSoon)
                is ProjectsEffect.ShowMessage -> show(currentMessages.getValue(effect.message))
                // A second request while a picker is open is dropped: one backup at a time.
                is ProjectsEffect.BackUpProject -> if (pendingBackupId == null) {
                    pendingBackupId = effect.id.value
                    pendingBackupName = effect.name
                    currentPickers.createBackupFile(BackupFileNames.forProject(effect.name))
                }
                is ProjectsEffect.PickRestoreFile -> openRestorePicker(effect.source)
                ProjectsEffect.ScrollToTop -> scope.launch { currentGridState.animateScrollToItem(0) }
            }
        }
    }
    val currentRestoreRequestConsumed by rememberUpdatedState(onRestoreRequestConsumed)
    LaunchedEffect(restoreRequest) {
        val uri = restoreRequest ?: return@LaunchedEffect
        currentRestoreRequestConsumed()
        viewModel.startRestore(uri, RestoreSource.SETTINGS)
    }
    val restoreState by viewModel.restoreState.collectAsStateWithLifecycle()
    var disabledHandled by rememberSaveable { mutableStateOf(false) }
    val currentOnFeatureDisabled by rememberUpdatedState(onFeatureDisabled)
    if (uiState is ProjectsUiState.Disabled && !disabledHandled) {
        LaunchedEffect(Unit) {
            disabledHandled = true
            currentOnFeatureDisabled()
        }
    }
    // Read once when a menu or dialog opens, for its "edited <when>".
    val nowMillis = remember(menuState.overlay) { System.currentTimeMillis() }
    ProjectsScreen(
        uiState = uiState,
        thumbnails = thumbnails,
        snackbarHostState = snackbarHostState,
        onNewProject = { onNewProject?.invoke() ?: show(comingSoon) },
        onProjectClick = viewModel::onProjectClick,
        onOpenLessons = { onOpenLessons?.invoke() ?: show(comingSoon) },
        onOpenSettings = { onOpenSettings?.invoke() ?: show(comingSoon) },
        onImport = { openRestorePicker(RestoreSource.PROJECTS) },
        onThumbnailNeeded = viewModel::onThumbnailNeeded,
        gridState = gridState,
        menuState = menuState,
        nowMillis = nowMillis,
        onProjectLongClick = viewModel::onProjectLongClick,
        onMenuOpen = viewModel::onMenuOpen,
        onMenuRename = viewModel::onMenuRename,
        onMenuDuplicate = viewModel::onMenuDuplicate,
        onMenuBackUp = viewModel::onMenuBackUp,
        onMenuDelete = viewModel::onMenuDelete,
        onRenameConfirm = viewModel::onRenameConfirm,
        onDeleteConfirm = viewModel::onDeleteConfirm,
        onDismissOverlay = viewModel::dismissOverlay,
        privacyOptionsButton = privacyOptionsButton,
        onBackupRetry = viewModel::onBackupRetry,
        onBackupErrorDismissed = viewModel::onBackupErrorDismissed,
        restoreState = restoreState,
        onRestoreCancel = viewModel::onRestoreCancel,
        onRestoreErrorClose = viewModel::onRestoreErrorClose,
        onRestoreChooseAnother = viewModel::onRestoreChooseAnother,
    )
}

private val ProjectsMessage.textRes: Int
    get() = when (this) {
        ProjectsMessage.RENAME_FAILED -> R.string.projects_message_rename_failed
        ProjectsMessage.DELETE_FAILED -> R.string.projects_message_delete_failed
        ProjectsMessage.DUPLICATE_FAILED -> R.string.projects_message_duplicate_failed
        ProjectsMessage.NO_SPACE -> R.string.projects_message_no_space
        ProjectsMessage.BACKUP_SAVED -> R.string.projects_backup_saved
        ProjectsMessage.BACKUP_NOT_SAVED -> R.string.projects_backup_failed
        ProjectsMessage.BACKUP_RUNNING -> R.string.projects_backup_running
        ProjectsMessage.PICKER_UNAVAILABLE -> R.string.projects_picker_unavailable
    }

/**
 * Stateless screen. The top bar (wordmark, import, settings) is outside the scrolling content, so it stays in place.
 * [adSlots] draws the ads (plan T-010): a native medium card under the empty state's buttons, the bottom bar and the
 * grid's cards in the list state; in the list state the messages sit over the bottom bar.
 * [gridState] is remembered above the state switch, so the scroll position is saved with the back stack entry even
 * when the state passes through Loading (KB-11). [menuState] draws the project menu or one of its dialogs over the
 * list, and the "Duplicating…" message while a copy runs. "Duplicating…" has a host of its own, shown only while
 * [snackbarHostState] has no message, so other messages show at once over it. [nowMillis] and [zone] give the menu's
 * "edited <when>". [privacyOptionsButton] is shown in place of the settings button when the Settings flag is off. The
 * default renders only where the consent law requires the privacy options entry; tests pass a fake (plan T-056).
 * On a wide window ([isWideWindow], plan T-014) the list has three columns and "New animation" in the top bar, and
 * the empty state keeps one centred column.
 * [menuState]'s backup shows "Backing up “<name>”…" while written, then a failure that stays until answered with
 * [onBackupRetry] or its close button ([onBackupErrorDismissed]); both have a host of their own, like "Duplicating…".
 * [restoreState] draws the restore dialogs over everything (plan T-013), with `restore_mrec` from [adSlots].
 */
@Composable
fun ProjectsScreen(
    uiState: ProjectsUiState,
    thumbnails: Map<ProjectId, ImageBitmap?>,
    snackbarHostState: SnackbarHostState,
    onNewProject: () -> Unit,
    onProjectClick: (ProjectCardUi) -> Unit,
    onOpenLessons: () -> Unit,
    onOpenSettings: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    onThumbnailNeeded: (ProjectCardUi, Int) -> Unit = { _, _ -> },
    menuState: ProjectsMenuState = ProjectsMenuState(),
    nowMillis: Long = 0L,
    zone: ZoneId = ZoneId.systemDefault(),
    onProjectLongClick: (ProjectCardUi) -> Unit = {},
    onMenuOpen: () -> Unit = {},
    onMenuRename: () -> Unit = {},
    onMenuDuplicate: () -> Unit = {},
    onMenuBackUp: () -> Unit = {},
    onMenuDelete: () -> Unit = {},
    onRenameConfirm: (String) -> Unit = {},
    onDeleteConfirm: () -> Unit = {},
    onDismissOverlay: () -> Unit = {},
    adSlots: ProjectsAdSlots = DefaultProjectsAdSlots,
    privacyOptionsButton: @Composable (Modifier) -> Unit = { PrivacyOptionsButton(it) },
    onBackupRetry: () -> Unit = {},
    onBackupErrorDismissed: () -> Unit = {},
    restoreState: RestoreUi = RestoreUi.None,
    onRestoreCancel: () -> Unit = {},
    onRestoreErrorClose: () -> Unit = {},
    onRestoreChooseAnother: () -> Unit = {},
) {
    // Outside the state switch, so a running "Duplicating…" is kept when the screen moves between List and Empty.
    val duplicatingHostState = remember { SnackbarHostState() }
    val backupHostState = remember { SnackbarHostState() }
    val wide = isWideWindow()
    InContentAds(projectsInContentAds()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .testTag(ProjectsTestTags.SCREEN),
        ) {
            when (uiState) {
                ProjectsUiState.Loading, ProjectsUiState.Disabled -> Unit
                is ProjectsUiState.Empty -> Column(Modifier.fillMaxSize()) {
                    ProjectsTopBar(
                        wide = wide,
                        showSettingsButton = uiState.showSettingsButton,
                        onImport = onImport,
                        onOpenSettings = onOpenSettings,
                        privacyOptionsButton = privacyOptionsButton,
                    )
                    EmptyContent(
                        wide = wide,
                        showLessonButton = uiState.showLessonButton,
                        onNewProject = onNewProject,
                        onOpenLessons = onOpenLessons,
                        emptyAd = { adModifier -> adSlots.EmptyAd(adModifier) },
                        modifier = Modifier.weight(1f),
                    )
                }
                is ProjectsUiState.List -> Column(Modifier.fillMaxSize()) {
                    ProjectsTopBar(
                        wide = wide,
                        showSettingsButton = uiState.showSettingsButton,
                        onImport = onImport,
                        onOpenSettings = onOpenSettings,
                        privacyOptionsButton = privacyOptionsButton,
                        onNewProject = if (wide) onNewProject else null,
                    )
                    // Inside the List branch: leaving it (last project deleted) destroys the grid's ads.
                    val gridAds = adSlots.rememberGridAds()
                    adSlots.BottomBar { padding ->
                        Box(Modifier.fillMaxSize()) {
                            ProjectGrid(
                                cards = uiState.cards,
                                thumbnails = thumbnails,
                                gridState = gridState,
                                onNewProject = onNewProject,
                                onProjectClick = onProjectClick,
                                onProjectLongClick = onProjectLongClick,
                                onThumbnailNeeded = onThumbnailNeeded,
                                gridAds = gridAds,
                                bottomPadding = padding.calculateBottomPadding(),
                                wide = wide,
                            )
                            // Over the bar, never over the ad.
                            ProjectsSnackbars(
                                snackbarHostState = snackbarHostState,
                                duplicatingHostState = duplicatingHostState,
                                backupHostState = backupHostState,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = padding.calculateBottomPadding()),
                            )
                        }
                    }
                }
            }
            if (uiState !is ProjectsUiState.List) {
                ProjectsSnackbars(
                    snackbarHostState = snackbarHostState,
                    duplicatingHostState = duplicatingHostState,
                    backupHostState = backupHostState,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
    ProjectOverlay(
        menuState = menuState,
        thumbnails = thumbnails,
        nowMillis = nowMillis,
        zone = zone,
        onMenuOpen = onMenuOpen,
        onMenuRename = onMenuRename,
        onMenuDuplicate = onMenuDuplicate,
        onMenuBackUp = onMenuBackUp,
        onMenuDelete = onMenuDelete,
        onRenameConfirm = onRenameConfirm,
        onDeleteConfirm = onDeleteConfirm,
        onDismissOverlay = onDismissOverlay,
    )
    when (restoreState) {
        RestoreUi.None -> Unit
        is RestoreUi.Restoring -> RestoreProgressDialog(
            state = restoreState,
            ad = { adModifier -> adSlots.RestoreAd(adModifier) },
            onCancel = onRestoreCancel,
        )
        is RestoreUi.Error -> RestoreErrorDialog(
            kind = restoreState.kind,
            onClose = onRestoreErrorClose,
            onChooseAnother = onRestoreChooseAnother,
        )
    }
    BackupMessage(menuState.backup, backupHostState, onBackupRetry, onBackupErrorDismissed)
    val duplicatingName = menuState.duplicatingName
    if (duplicatingName != null) {
        val text = stringResource(R.string.projects_duplicating, duplicatingName)
        // Never hides by itself and has its host to itself; dismissed with TalkBack, the loop shows it again since
        // the copy still runs. Leaving the composition (the copy ended) cancels it and the message goes away, also
        // while another message covers it.
        LaunchedEffect(text) {
            while (isActive) duplicatingHostState.showSnackbar(text, duration = SnackbarDuration.Indefinite)
        }
    }
}

/**
 * The message hosts at one place. The host of "Duplicating…" is in the composition only while [snackbarHostState]
 * has no message: another message shows at once, and "Duplicating…" comes back after it, since its showSnackbar is
 * still waiting. The backup's host also waits while "Duplicating…" shows.
 */
@Composable
private fun ProjectsSnackbars(
    snackbarHostState: SnackbarHostState,
    duplicatingHostState: SnackbarHostState,
    backupHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        if (snackbarHostState.currentSnackbarData == null) {
            if (duplicatingHostState.currentSnackbarData == null) SnackbarHost(backupHostState)
            SnackbarHost(duplicatingHostState)
        }
        SnackbarHost(snackbarHostState)
    }
}

/**
 * The message of the screen's backup (KB-8): "Backing up “<name>”…" while written, shown again if hidden; then a
 * failure that never hides by itself (a menu or dialog may cover it when it comes), with "Retry" when writing again
 * can help, and a close button. A new failure ([BackupUi.Failed.attempt]) shows again even right after "Retry".
 */
@Composable
private fun BackupMessage(
    backup: BackupUi,
    hostState: SnackbarHostState,
    onRetry: () -> Unit,
    onDismissed: () -> Unit,
) {
    when (backup) {
        BackupUi.None -> Unit
        is BackupUi.Writing -> {
            val text = stringResource(R.string.projects_backing_up, backup.name)
            LaunchedEffect(backup, text) {
                while (isActive) hostState.showSnackbar(text, duration = SnackbarDuration.Indefinite)
            }
        }
        is BackupUi.Failed -> {
            val text = stringResource(
                when (backup.kind) {
                    BackupErrorKind.WRITE_FAILED -> R.string.projects_backup_failed
                    BackupErrorKind.TOO_LARGE -> R.string.projects_backup_too_large
                    BackupErrorKind.UNREADABLE -> R.string.projects_cannot_open
                },
            )
            val retry = if (backup.kind == BackupErrorKind.WRITE_FAILED) {
                stringResource(R.string.projects_backup_retry)
            } else {
                null
            }
            val currentRetry by rememberUpdatedState(onRetry)
            val currentDismissed by rememberUpdatedState(onDismissed)
            LaunchedEffect(backup, text) {
                val result = hostState.showSnackbar(
                    message = text,
                    actionLabel = retry,
                    withDismissAction = true,
                    duration = SnackbarDuration.Indefinite,
                )
                when (result) {
                    SnackbarResult.ActionPerformed -> currentRetry()
                    SnackbarResult.Dismissed -> currentDismissed()
                }
            }
        }
    }
}

/** The project menu or one of its dialogs, each in a window of its own over the screen. */
@Composable
private fun ProjectOverlay(
    menuState: ProjectsMenuState,
    thumbnails: Map<ProjectId, ImageBitmap?>,
    nowMillis: Long,
    zone: ZoneId,
    onMenuOpen: () -> Unit,
    onMenuRename: () -> Unit,
    onMenuDuplicate: () -> Unit,
    onMenuBackUp: () -> Unit,
    onMenuDelete: () -> Unit,
    onRenameConfirm: (String) -> Unit,
    onDeleteConfirm: () -> Unit,
    onDismissOverlay: () -> Unit,
) {
    when (val overlay = menuState.overlay) {
        ProjectsOverlay.None -> Unit
        is ProjectsOverlay.Menu -> ProjectMenuSheet(
            card = overlay.card,
            thumbnail = if (overlay.card.readable) thumbnails[overlay.card.id] else null,
            nowMillis = nowMillis,
            zone = zone,
            duplicateEnabled = menuState.duplicatingName == null,
            backUpEnabled = menuState.backup == BackupUi.None,
            deleteEnabled = !menuState.backup.holds(overlay.card.id) && menuState.duplicatingId != overlay.card.id,
            // Read on the activity window: the sheet's window adds no inset (contentWindowInsets is zero).
            bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            onDismissRequest = onDismissOverlay,
            onOpen = onMenuOpen,
            onRename = onMenuRename,
            onDuplicate = onMenuDuplicate,
            onBackUp = onMenuBackUp,
            onDelete = onMenuDelete,
        )
        is ProjectsOverlay.Rename -> RenameProjectDialog(
            initialName = overlay.card.name.orEmpty(),
            busy = menuState.busy,
            onConfirm = onRenameConfirm,
            onDismiss = onDismissOverlay,
        )
        is ProjectsOverlay.ConfirmDelete -> DeleteProjectDialog(
            name = overlay.card.name ?: stringResource(R.string.projects_card_unnamed),
            busy = menuState.busy,
            onConfirm = onDeleteConfirm,
            onDismiss = onDismissOverlay,
        )
    }
}

/**
 * Wordmark, import, then settings or the privacy button. When [wide] (design ProjectsScreen_list_*_unfolded): no dot
 * (the navigation rail has it), "New animation" before import when [onNewProject] is given, and the wordmark takes
 * the space left on one line, cut with "…": with large fonts the wordmark gives way, the buttons keep their size.
 */
@Composable
private fun ProjectsTopBar(
    wide: Boolean,
    showSettingsButton: Boolean,
    onImport: () -> Unit,
    onOpenSettings: () -> Unit,
    privacyOptionsButton: @Composable (Modifier) -> Unit,
    onNewProject: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // At least the design's height; taller with large fonts, so the privacy button's text is never cut.
            .heightIn(min = TopBarHeight)
            .padding(
                start = if (wide) Spacing.lg else TopBarStartPadding,
                end = if (wide) Spacing.sm else Spacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (wide) {
            Text(
                text = stringResource(R.string.projects_wordmark),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = Spacing.sm),
            )
            if (onNewProject != null) NewAnimationButton(onClick = onNewProject)
        } else {
            Box(Modifier.size(WordmarkDot).background(MaterialTheme.colorScheme.primary, CircleShape))
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = stringResource(R.string.projects_wordmark),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.weight(1f))
        }
        IconButton(onClick = onImport, modifier = Modifier.testTag(ProjectsTestTags.IMPORT)) {
            Icon(
                painter = painterResource(R.drawable.ic_upload_file),
                contentDescription = stringResource(R.string.projects_import),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        if (showSettingsButton) {
            IconButton(onClick = onOpenSettings, modifier = Modifier.testTag(ProjectsTestTags.SETTINGS)) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.projects_settings),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        } else {
            privacyOptionsButton(Modifier.testTag(ProjectsTestTags.PRIVACY))
        }
    }
}

/**
 * No project yet: picture, title, text, "New animation", "Try a free lesson", then [emptyAd] under the last button.
 * Scrolls on short screens. When [wide], one centred column no wider than the phone frame (spec question 21).
 */
@Composable
private fun EmptyContent(
    wide: Boolean,
    showLessonButton: Boolean,
    onNewProject: () -> Unit,
    onOpenLessons: () -> Unit,
    emptyAd: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .then(if (wide) Modifier.wrapContentWidth().widthIn(max = EmptyMaxWidth) else Modifier)
            .testTag(ProjectsTestTags.EMPTY)
            .padding(start = Spacing.lg, end = Spacing.lg, top = EmptyTopPadding, bottom = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(EmptyGap),
    ) {
        EmptyIllustration()
        Text(
            text = stringResource(R.string.projects_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.projects_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        NewAnimationButton(onClick = onNewProject, modifier = Modifier.fillMaxWidth())
        if (showLessonButton) {
            FilledTonalButton(
                onClick = onOpenLessons,
                shape = RoundedCornerShape(ButtonCorner),
                // Explicit colors: the design's tonal button is surfaceContainerHigh with onSurface text.
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = ButtonMinHeight).testTag(ProjectsTestTags.LESSON),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_school),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonIcon),
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    text = stringResource(R.string.projects_try_lesson),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
        // 24 dp plus the column's 12 dp gap: 36 dp under the last button, as in the design.
        emptyAd(Modifier.fillMaxWidth().padding(top = EmptyAdTopPadding).testTag(ProjectsTestTags.EMPTY_AD))
    }
}

@Composable
internal fun NewAnimationButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    PrimaryButton(
        text = stringResource(R.string.projects_new),
        onClick = onClick,
        icon = rememberVectorPainter(Icons.Rounded.Add),
        modifier = modifier.testTag(ProjectsTestTags.NEW),
    )
}

/** Tags for UI tests and for the scenario files of the plans (uiautomator resource-id). */
object ProjectsTestTags {
    const val SCREEN = "projects_screen"
    const val EMPTY = "projects_empty"
    const val GRID = "projects_grid"
    const val NEW = "projects_new"
    const val LESSON = "projects_lesson"
    const val EMPTY_AD = "projects_empty_ad"
    const val SETTINGS = "projects_settings"
    const val IMPORT = "projects_import"
    const val PRIVACY = "projects_privacy"
    const val MENU = "project_menu"
    const val MENU_OPEN = "project_menu_open"
    const val MENU_RENAME = "project_menu_rename"
    const val MENU_DUPLICATE = "project_menu_duplicate"
    const val MENU_BACKUP = "project_menu_backup"
    const val MENU_DELETE = "project_menu_delete"
    const val RENAME_DIALOG = "rename_dialog"
    const val RENAME_FIELD = "rename_field"
    const val RENAME_SAVE = "rename_save"
    const val RENAME_CANCEL = "rename_cancel"
    const val DELETE_DIALOG = "delete_dialog"
    const val DELETE_CONFIRM = "delete_confirm"
    const val DELETE_CANCEL = "delete_cancel"

    // ProjectId is a value class: its toString() is "ProjectId(value=…)", so the tag uses the raw value.
    fun card(id: ProjectId): String = "project_card_${id.value}"

    fun thumbnail(id: ProjectId): String = "project_thumbnail_${id.value}"
}

/** True when this backup is open (written or failed and not answered) for project [id]. */
private fun BackupUi.holds(id: ProjectId): Boolean = when (this) {
    BackupUi.None -> false
    is BackupUi.Writing -> this.id == id
    is BackupUi.Failed -> this.id == id
}
