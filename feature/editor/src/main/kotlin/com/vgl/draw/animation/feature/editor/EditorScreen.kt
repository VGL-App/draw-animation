package com.vgl.draw.animation.feature.editor

import android.app.Activity
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.editor.data.ReferenceFailure
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.drawing.AndroidTextRasterizer
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.ShapeKind
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.TextFont
import java.util.Locale
import kotlinx.coroutines.launch

// Numbers of design/context/EditorScreen_drawing-no-ad_*.md that have no Spacing token.
private val TopBarMinHeight = 56.dp
private val TopBarEndPadding = 12.dp
private val TopBarGap = 2.dp
private val ExportCorner = 14.dp
private val ExportStartPadding = 12.dp
private val ExportEndPadding = 14.dp
private val ExportIconSize = 20.dp

/** Size of every button of the screen: the touch target the spec asks for (KB-1). */
internal val TouchTarget = 48.dp

/** Narrower than this, "Export" is an icon only (plan T-018, question 3). */
private val ExportTextMinWidth = 400.dp

/** From this width, a window lower than [OneRowTimelineMaxHeight] is a phone on its side: the timeline is one row. */
private val OneRowTimelineMinWidth = 560.dp
private val OneRowTimelineMaxHeight = 480.dp

/**
 * Stateful entry point used by navigation (spec editor, KB-1, KB-16, KB-20, KB-22). [onBack] leaves the screen: it is
 * called after Back, from the top bar or the device, once the strokes not saved yet are written; when they cannot be
 * written the screen stays with a message, and the next Back leaves without saving. [onDisabled] is called once when
 * the editor flag was off as the screen opened. [onExport] is called after "Export", with the project being drawn,
 * once the strokes are written (spec export, KB-1); not when they cannot be. [onLessonDone] is called the same way after
 * "Finish" on the last step of a lesson (KB-18). When the app goes to the background
 * (the activity stops) the strokes are written at once. Messages ("Coming soon", a frame that could not be shown, a
 * write that failed) replace each other at the bottom of the work area.
 */
@Composable
internal fun EditorRoute(
    onBack: () -> Unit,
    onDisabled: () -> Unit,
    onExport: (ProjectId) -> Unit,
    onLessonDone: (lessonId: String, projectId: ProjectId) -> Unit = { _, _ -> },
    viewModel: EditorViewModel = hiltViewModel(),
    proBrushUnlock: @Composable (unlocked: Boolean, onGranted: (Boolean) -> Unit) -> ProBrushUnlock =
        { unlocked, onGranted -> rememberProBrushUnlock(unlocked, onGranted) },
    layerUnlock: @Composable (unlocked: Boolean, onGranted: (Boolean) -> Unit) -> LayerUnlock =
        { unlocked, onGranted -> rememberLayerUnlock(unlocked, onGranted) },
    soundPackUnlock: @Composable (unlocked: Boolean, onGranted: (Boolean) -> Unit) -> SoundPackUnlock =
        { unlocked, onGranted -> rememberSoundPackUnlock(unlocked, onGranted) },
    soundLaunchers: @Composable (EditorSoundCallbacks) -> EditorSoundLaunchers =
        { callbacks -> rememberEditorSoundLaunchers(callbacks) },
    referencePicker: @Composable (onPicked: (String?) -> Unit, onUnavailable: () -> Unit) -> () -> Unit =
        { onPicked, onUnavailable -> rememberReferencePicker(onPicked, onUnavailable) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Read only where a thumbnail is drawn (plan T-059): a new image does not build the screen again.
    val images = viewModel.thumbnails.collectAsStateWithLifecycle()
    val thumbnails = remember(viewModel, images) {
        TimelineThumbnails(of = { images.value[it] }, onShown = viewModel::onFramesShown)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val show: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }
    val comingSoon = stringResource(R.string.editor_coming_soon)
    val frameFailed by rememberUpdatedState(stringResource(R.string.editor_frame_failed))
    val saveFailed by rememberUpdatedState(stringResource(R.string.editor_save_failed))
    val saveNoSpace by rememberUpdatedState(stringResource(R.string.editor_save_no_space))
    val saveLeaveAgain by rememberUpdatedState(stringResource(R.string.editor_save_leave_again))
    val saveGone by rememberUpdatedState(stringResource(R.string.editor_save_gone))
    val settingNotSaved by rememberUpdatedState(stringResource(R.string.editor_setting_not_saved))
    val framesCopyFailed by rememberUpdatedState(stringResource(R.string.editor_frames_copy_failed))
    val playbackFailed by rememberUpdatedState(stringResource(R.string.editor_playback_failed))
    val currentOnDisabled by rememberUpdatedState(onDisabled)
    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnExport by rememberUpdatedState(onExport)
    val currentOnLessonDone by rememberUpdatedState(onLessonDone)
    val lessonDemoFailed by rememberUpdatedState(stringResource(R.string.editor_lesson_demo_failed))
    // The "Sound" sheet (plan T-032): the screens of the system it opens, and what it says.
    val micNeeded by rememberUpdatedState(stringResource(R.string.editor_mic_needed))
    val noPicker by rememberUpdatedState(stringResource(R.string.editor_sound_no_picker))
    val noSettings by rememberUpdatedState(stringResource(R.string.editor_mic_settings_unavailable))
    val noMicrophone by rememberUpdatedState(stringResource(R.string.editor_sound_no_microphone))
    val soundMessages by rememberUpdatedState(
        mapOf(
            SoundFailure.TOO_LARGE to stringResource(R.string.editor_sound_too_large),
            SoundFailure.NOT_AUDIO to stringResource(R.string.editor_sound_not_audio),
            SoundFailure.UNREADABLE to stringResource(R.string.editor_sound_unreadable),
            SoundFailure.RECORD_FAILED to stringResource(R.string.editor_sound_record_failed),
            SoundFailure.NO_SPACE to stringResource(R.string.editor_sound_no_space),
            SoundFailure.SAVE_FAILED to stringResource(R.string.editor_sound_save_failed),
        ),
    )
    val currentSound = soundLaunchers(
        EditorSoundCallbacks(
            onMusicPicked = viewModel::onMusicPicked,
            onMicResult = viewModel::onMicPermissionResult,
            onSettingsReturn = viewModel::onMicSettingsReturn,
            onUnavailable = { show(noPicker) },
            onSettingsUnavailable = { show(noSettings) },
        ),
    )
    val sound by rememberUpdatedState(currentSound)
    // The reference layer (plan T-036): the photo picker, and what an import that failed says.
    val noPhotoPicker by rememberUpdatedState(stringResource(R.string.editor_reference_no_picker))
    val referenceNotRemoved by rememberUpdatedState(stringResource(R.string.editor_reference_not_removed))
    val referenceMessages by rememberUpdatedState(
        mapOf(
            ReferenceFailure.NOT_USABLE to stringResource(R.string.editor_reference_not_usable),
            ReferenceFailure.NO_SPACE to stringResource(R.string.editor_reference_no_space),
            ReferenceFailure.SAVE_FAILED to stringResource(R.string.editor_reference_failed),
        ),
    )
    val pickReference by rememberUpdatedState(
        referencePicker(viewModel::onReferencePicked) { show(noPhotoPicker) },
    )
    ResizeForKeyboardWhileShown()
    // Reads the fonts for "Done" of the "Text" sheet: the view model holds no Context.
    val context = LocalContext.current
    val textRasterizer = remember(context) { AndroidTextRasterizer(context) }

    if (uiState is EditorUiState.Disabled) {
        // On the main thread, with no suspension before it: the shell navigates from here.
        LaunchedEffect(Unit) { currentOnDisabled() }
    }
    // A rotation or a fold stops the activity too: the recording goes on through it (plan T-032, review, point 4).
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onBackground(changingConfigurations = context.findActivity()?.isChangingConfigurations == true)
    }
    BackHandler(enabled = uiState is EditorUiState.Ready) { viewModel.onBackClick() }
    // A selection ends before the screen is left, drawn where it is (plan T-062); a sheet open closes before it.
    BackHandler(enabled = (uiState as? EditorUiState.Ready)?.selection != null) { viewModel.onSelectionEnd() }
    // So does the selection of frames on the timeline (plan T-030).
    BackHandler(enabled = (uiState as? EditorUiState.Ready)?.frameSelection != null) {
        viewModel.onFrameSelectionClose()
    }
    // Registered after the one above, so it wins: an open sheet closes before the screen is left.
    BackHandler(enabled = (uiState as? EditorUiState.Ready)?.sheet != null) { viewModel.onSheetDismiss() }
    // On the list of effects Back goes back to the project's sounds first, as the arrow of the list (plan T-033).
    BackHandler(enabled = (uiState as? EditorUiState.Ready)?.effects != null) { viewModel.onEffectsBack() }
    // So does the eyedropper: Back turns it off first.
    BackHandler(enabled = (uiState as? EditorUiState.Ready)?.eyedropper == true) { viewModel.onEyedropperCancel() }
    // Last, so it wins: Back while the animation plays stops it, the screen stays (plan T-035).
    BackHandler(enabled = (uiState as? EditorUiState.Ready)?.playback != null) { viewModel.onPlayStop() }
    // The tour covers everything under the top bar: Back closes it, as "Skip tour" (plan T-038).
    BackHandler(enabled = (uiState as? EditorUiState.Ready)?.tour != null) { viewModel.onTourSkip() }
    // Playback stops as soon as the screen is left: ON_STOP comes only after the animation to the home screen, and the
    // sound would go on until then (plan T-068).
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.onPlayStop() }
    // An animation that loops, or the example of a lesson, is watched without a touch (plans T-068, T-071).
    val watched = (uiState as? EditorUiState.Ready)?.let { it.playback != null || it.lesson?.demoRunning == true }
    if (watched == true) KeepScreenOn()
    // The example of a lesson covers the canvas: Back stops it, the screen stays (plan T-039).
    BackHandler(enabled = (uiState as? EditorUiState.Ready)?.lesson?.demoRunning == true) { viewModel.onPlayStop() }
    // On the main thread: Leave and Export navigate from here, after a write that suspended.
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                EditorEffect.FrameFailed -> show(frameFailed)
                is EditorEffect.SaveFailed -> show(
                    when {
                        effect.outcome == SaveOutcome.GONE -> saveGone
                        effect.leaving -> saveLeaveAgain
                        effect.outcome == SaveOutcome.NO_SPACE -> saveNoSpace
                        else -> saveFailed
                    },
                )
                EditorEffect.Leave -> currentOnBack()
                is EditorEffect.Export -> currentOnExport(effect.projectId)
                is EditorEffect.LessonDone -> currentOnLessonDone(effect.lessonId, effect.projectId)
                EditorEffect.LessonDemoFailed -> show(lessonDemoFailed)
                EditorEffect.ComingSoon -> show(comingSoon)
                EditorEffect.SettingNotSaved -> show(settingNotSaved)
                EditorEffect.FramesCopyFailed -> show(framesCopyFailed)
                EditorEffect.PickMusic -> sound.pickMusic()
                EditorEffect.RequestMicPermission -> sound.requestMicPermission()
                EditorEffect.OpenAppSettings -> sound.openAppSettings()
                EditorEffect.MicNeeded -> show(micNeeded)
                is EditorEffect.SoundFailed -> show(soundMessages.getValue(effect.reason))
                EditorEffect.PlaybackFailed -> show(playbackFailed)
                EditorEffect.PickReference -> pickReference()
                is EditorEffect.ReferenceFailed -> show(referenceMessages.getValue(effect.reason))
                EditorEffect.ReferenceNotRemoved -> show(referenceNotRemoved)
            }
        }
    }
    EditorScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = viewModel::onBackClick,
        onRetry = viewModel::open,
        onToolClick = viewModel::onToolClick,
        onFrameClick = viewModel::onFrameClick,
        onStroke = viewModel::onStroke,
        onComingSoon = { show(comingSoon) },
        onExport = viewModel::onExportClick,
        onUndo = viewModel::onUndoClick,
        onRedo = viewModel::onRedoClick,
        onToolAgain = viewModel::onToolAgain,
        sheetActions = EditorSheetActions(
            onDismiss = viewModel::onSheetDismiss,
            onBrushClick = viewModel::onBrushClick,
            onBrushSizeChange = viewModel::onBrushSizeChange,
            onOpacityChange = viewModel::onOpacityChange,
            onStabilizerChange = viewModel::onStabilizerChange,
            onPressureChange = viewModel::onPressureChange,
            onSheetOpen = viewModel::onSheetOpen,
            onEraserSizeChange = viewModel::onEraserSizeChange,
            onSoftnessChange = viewModel::onSoftnessChange,
            onEraseAllChange = viewModel::onEraseAllChange,
            onColorClick = viewModel::onColorClick,
            onEyedropperClick = viewModel::onEyedropperClick,
            onEyedropperCancel = viewModel::onEyedropperCancel,
            onColorPick = viewModel::onColorPick,
            onLockedBrushClick = viewModel::onLockedBrushClick,
            onProBrushesGranted = viewModel::onProBrushesGranted,
            onGapsChange = viewModel::onGapsChange,
            onToleranceChange = viewModel::onToleranceChange,
            onUnderLinesChange = viewModel::onUnderLinesChange,
            onFill = viewModel::onFill,
            onShapeKindChange = viewModel::onShapeKindChange,
            onShapeStrokeChange = viewModel::onShapeStrokeChange,
            onShapeFilledChange = viewModel::onShapeFilledChange,
            onShape = viewModel::onShape,
            onTextChange = viewModel::onTextChange,
            onTextFontChange = viewModel::onTextFontChange,
            onTextSizeChange = viewModel::onTextSizeChange,
            onTextColorChange = viewModel::onTextColorChange,
            onTextMove = viewModel::onTextMove,
            onTextDone = { viewModel.onTextDone(textRasterizer) },
            onRulerToggle = viewModel::onRulerToggle,
            onSymmetryToggle = viewModel::onSymmetryToggle,
            onRulerChange = viewModel::onRulerChange,
            onReplayTour = viewModel::onReplayTour,
            onTourNext = viewModel::onTourNext,
            onTourSkip = viewModel::onTourSkip,
            onLayerAdd = viewModel::onLayerAdd,
            onLayerSelect = viewModel::onLayerSelect,
            onLayerMove = viewModel::onLayerMove,
            onLayerVisibilityToggle = viewModel::onLayerVisibilityToggle,
            onExtraLayersGranted = viewModel::onExtraLayersGranted,
            onLasso = viewModel::onLasso,
            onSelectionDrag = viewModel::onSelectionDrag,
            onSelectionModeChange = viewModel::onSelectionModeChange,
            onSelectionFlip = viewModel::onSelectionFlip,
            onSelectionCopy = viewModel::onSelectionCopy,
            onSelectionDelete = viewModel::onSelectionDelete,
            onSelectionEnd = viewModel::onSelectionEnd,
            onOnionChange = viewModel::onOnionChange,
            onFrameRateChange = viewModel::onFrameRateChange,
            onSoundOpen = viewModel::onSoundOpen,
            onMusicClick = viewModel::onMusicClick,
            // The permission is read at each tap: it may have been taken back meanwhile.
            // A device without a microphone (the manifest does not require one) says so, asks nothing.
            onRecordClick = { name ->
                if (sound.hasMicrophone()) {
                    viewModel.onRecordClick(
                        sound.hasMicPermission(),
                        name,
                    )
                } else {
                    show(noMicrophone)
                }
            },
            onStopRecording = viewModel::onStopRecording,
            onEffectsClick = viewModel::onEffectsClick,
            onOpenMicSettings = viewModel::onOpenMicSettings,
            onEffectsRetry = viewModel::onEffectsRetry,
            onEffectsBack = viewModel::onEffectsBack,
            onEffectPicked = viewModel::onEffectPicked,
            onLockedPackClick = viewModel::onLockedPackClick,
            onPackClick = viewModel::onPackClick,
            onSoundPacksGranted = viewModel::onSoundPacksGranted,
            onImportClick = viewModel::onImportClick,
            onReferenceChange = viewModel::onReferenceChange,
            onReferenceRemove = viewModel::onReferenceRemove,
            onReferenceCancel = viewModel::onReferenceCancel,
            onCameraEdit = viewModel::onCameraEdit,
            onCameraEditEnd = viewModel::onCameraEditEnd,
            onCameraEditCancel = viewModel::onCameraEditCancel,
            onCameraToggle = viewModel::onCameraToggle,
            onCameraReset = viewModel::onCameraReset,
            onLessonNext = viewModel::onLessonNext,
            onLessonDemo = viewModel::onLessonDemo,
            onLessonRetry = viewModel::onLessonRetry,
            onCanvasTouch = viewModel::onCanvasTouch,
        ),
        proBrushUnlock = proBrushUnlock,
        layerUnlock = layerUnlock,
        soundPackUnlock = soundPackUnlock,
        timelineActions = EditorTimelineActions(
            onPlay = viewModel::onPlayClick,
            onLoopToggle = viewModel::onLoopToggle,
            onAddFrame = viewModel::onAddFrame,
            onDuplicateFrame = viewModel::onDuplicateFrame,
            onFramesPaste = viewModel::onFramesPaste,
            onFrameLongPress = viewModel::onFrameLongPress,
            onFrameRangeSelect = viewModel::onFrameRangeSelect,
            onFrameToggle = viewModel::onFrameToggle,
            onFrameSelectionClose = viewModel::onFrameSelectionClose,
            onFramesCopy = viewModel::onFramesCopy,
            onFramesDuplicate = viewModel::onFramesDuplicate,
            onFramesDelete = viewModel::onFramesDelete,
        ),
        thumbnails = thumbnails,
    )
}

/**
 * While this screen is shown, the window resizes for the keyboard, so the keyboard's height reaches Compose
 * (`WindowInsets.ime`) also on Android 8 to 10 and the "Text" sheet sits above it; the mode the window had before
 * comes back when the screen leaves, so no other screen of the app changes (plan T-025).
 */
@Composable
private fun ResizeForKeyboardWhileShown() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
            ?.window
        val before = window?.attributes?.softInputMode
        if (window != null && before != null) {
            val adjust = WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
            window.setSoftInputMode((before and adjust.inv()) or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        onDispose { if (window != null && before != null) window.setSoftInputMode(before) }
    }
}

/**
 * The drawing screen without state: top bar, work area (canvas, toolbar, options column) and timeline, laid out from
 * the space it is given. [onComingSoon] is for a control whose ticket is not built yet: since play works (plan T-035),
 * no control of this screen calls it, the ones of the menu of "more" go through the view model; [onToolClick] by a
 * tap on another tool; [onStroke] when a stroke is done, with the frame it was
 * drawn on; [onExport] by "Export". [onUndo] and [onRedo] are called by the two buttons of the top bar, which are
 * dimmed and take no tap while there is nothing to undo or redo (spec editor, KB-11). [onToolAgain] is called by a
 * tap on the tool already chosen; the open sheet ([EditorUiState.Ready.sheet]) reports through [sheetActions].
 * [proBrushUnlock] gives the rewarded ad of the pro brushes, called once while a project is open (spec editor, KB-3);
 * [layerUnlock] the one of layers 6 to 10, the same way (KB-7); [soundPackUnlock] the one of the effect packs (KB-14).
 *
 * [thumbnails] gives the drawings of the frames to the timeline, also while the tour covers it (plan T-059).
 *
 * The open sheet covers the timeline and the bottom of the work area, never the top bar. Messages show at the bottom
 * of the work area, or above the top of the area under the top bar while a sheet is open, so the sheet does not hide
 * them.
 *
 * The root is a [Surface]: it gives the icons and the project name their color in the dark theme.
 */
@Composable
internal fun EditorScreen(
    uiState: EditorUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToolClick: (EditorTool) -> Unit,
    onFrameClick: (Int) -> Unit,
    onStroke: (FrameId, Stroke) -> Unit,
    onComingSoon: () -> Unit,
    modifier: Modifier = Modifier,
    onExport: () -> Unit = {},
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onToolAgain: (EditorTool) -> Unit = {},
    sheetActions: EditorSheetActions = EditorSheetActions(),
    proBrushUnlock: @Composable (unlocked: Boolean, onGranted: (Boolean) -> Unit) -> ProBrushUnlock =
        { unlocked, onGranted -> rememberProBrushUnlock(unlocked, onGranted) },
    layerUnlock: @Composable (unlocked: Boolean, onGranted: (Boolean) -> Unit) -> LayerUnlock =
        { unlocked, onGranted -> rememberLayerUnlock(unlocked, onGranted) },
    timelineActions: EditorTimelineActions = EditorTimelineActions(),
    soundPackUnlock: @Composable (unlocked: Boolean, onGranted: (Boolean) -> Unit) -> SoundPackUnlock =
        { unlocked, onGranted -> rememberSoundPackUnlock(unlocked, onGranted) },
    thumbnails: TimelineThumbnails = TimelineThumbnails(),
) {
    // In the tree as long as the project is open, sheet or not, so a reward that comes after its dialog closed still
    // reaches the view model.
    val ready = uiState as? EditorUiState.Ready
    val proUnlock = if (ready != null) proBrushUnlock(ready.proUnlocked, sheetActions.onProBrushesGranted) else null
    // The same for the effect packs (plan T-034): a reward after the "Sound" sheet closed still opens them.
    val packUnlock = if (ready != null) {
        soundPackUnlock(ready.packsUnlocked, sheetActions.onSoundPacksGranted)
    } else {
        null
    }
    // The same for layers 6 to 10: the reward adds the layer "Add layer" was tapped for (plan T-028).
    val layerUnlocker = if (ready != null) {
        val nextName = stringResource(R.string.editor_layer_default_name, ready.project.layers.size + 1)
        layerUnlock(ready.project.extraLayersUnlocked) { watched ->
            sheetActions.onExtraLayersGranted(nextName, watched)
        }
    } else {
        null
    }
    // A sheet at the bottom would hide the messages; the menu of "more" does not.
    val sheetOpen = (uiState as? EditorUiState.Ready)?.sheet?.atBottom == true
    // The part of the screen the step of the tour points at tells where it is through this (plan T-038).
    val tour = ready?.tour
    val focus = remember(tour) { tour?.let { TourFocus(it.target) } }
    // How high the card of a lesson is: the tools and the messages stay above it (plan T-039).
    var lessonCardHeight by remember { mutableStateOf(0.dp) }
    val lessonSpace = if (ready?.lessonCardShown == true) lessonCardHeight + Spacing.sm else 0.dp
    // Everything under the tour does nothing, also for a screen reader or a keyboard, which no layer over it stops.
    val covered = tour != null
    val areaActions = if (covered) EditorSheetActions() else sheetActions
    val areaTimelineActions = if (covered) EditorTimelineActions() else timelineActions
    Surface(
        modifier = modifier.fillMaxSize().testTag(EditorTestTags.SCREEN),
        color = MaterialTheme.colorScheme.surface,
    ) {
        CompositionLocalProvider(LocalTourFocus provides focus) {
            BoxWithConstraints {
                val exportWithText = maxWidth >= ExportTextMinWidth
                val oneRowTimeline = maxWidth >= OneRowTimelineMinWidth && maxHeight < OneRowTimelineMaxHeight
                Column(Modifier.fillMaxSize()) {
                    EditorTopBar(uiState, exportWithText, onBack, onUndo, onRedo, onExport)
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                when (uiState) {
                                    is EditorUiState.Ready -> EditorWorkspace(
                                        state = uiState,
                                        onToolClick = if (covered) ({}) else onToolClick,
                                        onStroke = if (covered) ({ _, _ -> }) else onStroke,
                                        modifier = Modifier.fillMaxSize(),
                                        onToolAgain = if (covered) ({}) else onToolAgain,
                                        actions = areaActions,
                                        lessonSpace = lessonSpace,
                                        onLessonCardHeight = { lessonCardHeight = it },
                                    )
                                    EditorUiState.Failed -> OpenFailed(onRetry, Modifier.align(Alignment.Center))
                                    EditorUiState.Loading, EditorUiState.Disabled -> Unit
                                }
                                if (!sheetOpen) {
                                    SnackbarHost(
                                        snackbarHostState,
                                        Modifier.align(Alignment.BottomCenter).padding(bottom = lessonSpace),
                                    )
                                }
                            }
                            if (uiState is EditorUiState.Ready) {
                                EditorTimeline(
                                    state = uiState,
                                    oneRow = oneRowTimeline,
                                    onFrameClick = if (covered) ({}) else onFrameClick,
                                    onOnionClick = { areaActions.onSheetOpen(EditorSheet.ONION) },
                                    // The frame rate chip and the hold button open their sheet (plan T-031).
                                    actions = areaTimelineActions.copy(
                                        onFpsClick = { areaActions.onSheetOpen(EditorSheet.FRAME_RATE) },
                                        onHoldClick = { areaActions.onSheetOpen(EditorSheet.HOLD) },
                                    ),
                                    thumbnails = thumbnails,
                                )
                            }
                        }
                        if (uiState is EditorUiState.Ready && proUnlock != null) {
                            EditorSheetHost(
                                state = uiState,
                                actions = areaActions,
                                unlock = proUnlock,
                                modifier = Modifier.align(Alignment.BottomCenter),
                                layerUnlock = layerUnlocker ?: LayerUnlock {},
                                packUnlock = packUnlock ?: SoundPackUnlock(adRequired = null, start = {}),
                            )
                        }
                        if (sheetOpen) SnackbarHost(snackbarHostState, Modifier.align(Alignment.TopCenter))
                        if (tour != null && focus != null) {
                            EditorTour(
                                step = tour,
                                focus = focus,
                                onNext = sheetActions.onTourNext,
                                onSkip = sheetActions.onTourSkip,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Back, then for an open project: its name over the status line, undo, redo and "Export". At least 56 dp high, so
 * the status line is not cut at a large font size.
 */
@Composable
private fun EditorTopBar(
    uiState: EditorUiState,
    exportWithText: Boolean,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onExport: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TopBarMinHeight)
            .padding(start = Spacing.xs, end = TopBarEndPadding),
        horizontalArrangement = Arrangement.spacedBy(TopBarGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(TouchTarget).testTag(EditorTestTags.BACK)) {
            // A lesson is closed, a project is gone back from (spec editor, KB-18).
            if ((uiState as? EditorUiState.Ready)?.project?.isUserProject == false) {
                Icon(painterResource(R.drawable.ic_editor_close), stringResource(R.string.editor_lesson_close))
            } else {
                Icon(painterResource(R.drawable.ic_editor_arrow_back), stringResource(R.string.editor_back))
            }
        }
        if (uiState is EditorUiState.Ready) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = uiState.project.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val playback = uiState.playback
                val lesson = uiState.lesson
                Text(
                    // While it plays, at which rate (plan T-035); while frames are selected, which ones (plan T-030);
                    // the step in a lesson (plan T-039), the save status otherwise.
                    text = if (playback != null) {
                        stringResource(R.string.editor_status_playing, uiState.project.frameRate.fps)
                    } else {
                        frameSelectionTitle(uiState) ?: lesson?.let {
                            stringResource(R.string.editor_lesson_step, it.step + 1, it.stepCount)
                        }
                    } ?: stringResource(
                        when (uiState.saveStatus) {
                            SaveStatus.SAVED -> R.string.editor_status_saved
                            SaveStatus.UNSAVED -> R.string.editor_status_unsaved
                            SaveStatus.FAILED -> R.string.editor_status_failed
                        },
                        uiState.frameIndex + 1,
                        uiState.project.frames.size,
                    ),
                    modifier = Modifier.testTag(EditorTestTags.STATUS),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onUndo,
                modifier = Modifier.size(TouchTarget).testTag(EditorTestTags.UNDO),
                enabled = uiState.canUndo,
            ) {
                Icon(painterResource(R.drawable.ic_editor_undo), stringResource(R.string.editor_undo))
            }
            IconButton(
                onClick = onRedo,
                modifier = Modifier.size(TouchTarget).testTag(EditorTestTags.REDO),
                enabled = uiState.canRedo,
            ) {
                Icon(painterResource(R.drawable.ic_editor_redo), stringResource(R.string.editor_redo))
            }
            if (uiState.exportEnabled) {
                ExportButton(exportWithText, onExport, Modifier.tourTarget(TourTarget.EXPORT))
            }
        }
    }
}

/** "Export" with its icon; the icon alone, described for screen readers, when [withText] is false. */
@Composable
private fun ExportButton(withText: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.editor_export)
    Row(
        modifier = modifier
            .testTag(EditorTestTags.EXPORT)
            .height(TouchTarget)
            .then(if (withText) Modifier else Modifier.size(TouchTarget))
            .clip(RoundedCornerShape(ExportCorner))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(role = Role.Button, onClick = onClick)
            .then(
                if (withText) Modifier.padding(start = ExportStartPadding, end = ExportEndPadding) else Modifier,
            ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_editor_ios_share),
            contentDescription = if (withText) null else label,
            modifier = Modifier.size(ExportIconSize),
            tint = MaterialTheme.colorScheme.onPrimary,
        )
        if (withText) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun OpenFailed(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.editor_open_failed), style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onRetry, modifier = Modifier.testTag(EditorTestTags.RETRY)) {
            Text(stringResource(R.string.editor_retry))
        }
    }
}

/** Test tags of the drawing screen, also read by the emulator scenarios. */
object EditorTestTags {
    const val SCREEN = "editor_screen"
    const val BACK = "editor_back"
    const val STATUS = "editor_status"
    const val UNDO = "editor_undo"
    const val REDO = "editor_redo"
    const val EXPORT = "editor_export"
    const val CANVAS = "editor_canvas"

    /** The whole work area behind the two bars, where the fingers draw and move the canvas. */
    const val CANVAS_AREA = "editor_canvas_area"
    const val TOOLBAR = "editor_toolbar"
    const val MORE = "editor_more"
    const val OPTIONS = "editor_options"
    const val COLOR = "editor_color"
    const val SIZE = "editor_size"
    const val OPACITY = "editor_opacity"
    const val LAYERS = "editor_layers"
    const val TIMELINE = "editor_timeline"
    const val ONION = "editor_onion"
    const val PLAY = "editor_play"

    /** The "Loop" chip, in place of the onion chip while the animation plays (plan T-035). */
    const val LOOP = "editor_loop"
    const val FPS = "editor_fps"
    const val DUPLICATE = "editor_duplicate"
    const val FRAMES = "editor_frames"
    const val ADD_FRAME = "editor_add_frame"
    const val RETRY = "editor_retry"

    /** "Paste frames" of the row of buttons, once frames were copied (plan T-030). */
    const val PASTE_FRAMES = "editor_paste_frames"

    /** The bar that replaces the row of buttons while frames are selected, and its buttons (plan T-030). */
    const val FRAME_SELECTION_BAR = "editor_frames_bar"
    const val FRAMES_CLOSE = "editor_frames_close"
    const val FRAMES_COUNT = "editor_frames_count"
    const val FRAMES_COPY = "editor_frames_copy"
    const val FRAMES_DUPLICATE = "editor_frames_duplicate"
    const val FRAMES_HOLD = "editor_frames_hold"
    const val FRAMES_DELETE = "editor_frames_delete"

    /** The check of a selected frame; [index] from 0. Not `editor_frame_`, which counts the frames. */
    fun frameCheck(index: Int): String = "editor_frames_check_$index"

    /** The sheet open at the bottom, and its close button. */
    const val SHEET = "editor_sheet"
    const val SHEET_CLOSE = "editor_sheet_close"
    const val SLIDER_SIZE = "editor_slider_size"
    const val SLIDER_OPACITY = "editor_slider_opacity"
    const val SLIDER_STABILIZER = "editor_slider_stabilizer"
    const val PRESSURE = "editor_pressure"
    const val SLIDER_SOFTNESS = "editor_slider_softness"
    const val ERASE_ALL = "editor_erase_all"

    /** "Close gaps", its line, "Tolerance" and "Fill under lines" of the "Fill" sheet. */
    const val SLIDER_GAPS = "editor_slider_gaps"
    const val GAPS_HINT = "editor_gaps_hint"
    const val SLIDER_TOLERANCE = "editor_slider_tolerance"
    const val UNDER_LINES = "editor_under_lines"

    /** The menu of "more", its row "Eyedropper", and what lies under it over the work area. */
    const val MORE_MENU = "editor_more_menu"
    const val EYEDROPPER = "editor_eyedropper"
    const val MORE_SCRIM = "editor_more_scrim"

    /** The other rows of the menu of "more", and the chips under the canvas that turn the ruler and symmetry off. */
    const val RULER = "editor_ruler"
    const val SYMMETRY = "editor_symmetry"
    const val IMPORT = "editor_import"
    const val SOUND = "editor_sound"
    const val REPLAY_TOUR = "editor_replay_tour"
    const val TOUR = "editor_tour"
    const val TOUR_CARD = "editor_tour_card"
    const val TOUR_COUNT = "editor_tour_count"
    const val TOUR_SKIP = "editor_tour_skip"
    const val TOUR_NEXT = "editor_tour_next"
    const val RULER_CHIP = "editor_ruler_chip"

    /** The card of the lesson and its buttons (plan T-039). */
    const val LESSON_CARD = "editor_lesson_card"
    const val LESSON_DEMO = "editor_lesson_demo"
    const val LESSON_NEXT = "editor_lesson_next"
    const val LESSON_RETRY = "editor_lesson_retry"
    const val SYMMETRY_CHIP = "editor_symmetry_chip"

    /** The "Sound" sheet (plan T-032): its three buttons, the line of the recording and the card of the settings. */
    const val SOUND_MUSIC = "editor_sound_music"
    const val SOUND_RECORD = "editor_sound_record"
    const val SOUND_EFFECTS = "editor_sound_effects"
    const val SOUND_TIMER = "editor_sound_timer"
    const val MIC_SETTINGS_CARD = "editor_mic_settings_card"
    const val MIC_SETTINGS_OPEN = "editor_mic_settings_open"

    /** A row of the "Sound" sheet; [index] from 0, in the order the sounds were added. */
    fun soundRow(index: Int): String = "editor_sound_row_$index"

    /** The basic set of effects in the "Sound" sheet (plan T-033). */
    const val EFFECTS_PANEL = "editor_effects_panel"
    const val EFFECTS_LIST = "editor_effects_list"
    const val EFFECTS_LOADING = "editor_effects_loading"
    const val EFFECTS_ERROR = "editor_effects_error"
    const val EFFECTS_RETRY = "editor_effects_retry"
    const val EFFECTS_BACK = "editor_effects_back"

    /** A row of the basic set; [id] is the id of the effect in the index. */
    fun effectRow(id: String): String = "editor_effect_row_$id"

    /** The effect packs of the "Sound" sheet (plan T-034): the invite, its "Watch ad", the circle and the error. */
    const val PACKS_INVITE = "editor_packs_invite"
    const val PACKS_WATCH = "editor_packs_watch"
    const val PACKS_CHECKING = "editor_packs_checking"
    const val PACKS_ERROR = "editor_packs_error"
    const val PACKS_RETRY = "editor_packs_retry"

    /** The row of a pack, `editor_pack_row_cartoon`; [id] is [com.vgl.draw.animation.feature.editor.data.EffectPack.id]. */
    fun packRow(id: String): String = "editor_pack_row_$id"

    /** The lock on the row of a pack; not `editor_pack_row_`, which counts the rows. */
    fun packLock(id: String): String = "editor_pack_lock_$id"

    /** The count, "Add layer" and the line on the free layers of the "Layers" sheet. */
    const val LAYERS_COUNT = "editor_layers_count"
    const val LAYER_ADD = "editor_layer_add"
    const val LAYERS_FREE = "editor_layers_free"

    /** A row of the "Layers" sheet and its parts; [display] 0 is the top row, the top layer. */
    fun layerRow(display: Int): String = "editor_layer_row_$display"

    fun layerHandle(display: Int): String = "editor_layer_handle_$display"

    fun layerVisibility(display: Int): String = "editor_layer_visibility_$display"

    fun layerThumb(display: Int): String = "editor_layer_thumb_$display"

    /** `editor_swatch_0` to `editor_swatch_11`: the colors of the "Color" sheet, in their order. */
    fun swatch(index: Int): String = "editor_swatch_$index"

    /** `editor_tool_brush`, `editor_tool_eraser`, and so on. */
    fun tool(tool: EditorTool): String = "editor_tool_" + tool.name.lowercase(Locale.ROOT)

    /** `editor_brush_pencil`, `editor_brush_ink`, and so on: the brushes of the "Brush" sheet. */
    fun brush(kind: BrushKind): String = "editor_brush_" + kind.name.lowercase(Locale.ROOT)

    /** `editor_lock_watercolor`, and so on: the lock on a pro brush; not `editor_brush_`, which counts the brushes. */
    fun brushLock(kind: BrushKind): String = "editor_lock_" + kind.name.lowercase(Locale.ROOT)

    /** The card that invites to watch an ad for the pro brushes, and its "Watch ad". */
    const val PRO_INVITE = "editor_pro_invite"
    const val PRO_WATCH = "editor_pro_watch"

    /** [index] from 0. */
    fun frame(index: Int): String = "editor_frame_$index"

    /** "Stroke" and "Fill shape" of the "Shape" sheet. */
    const val SLIDER_STROKE = "editor_slider_stroke"
    const val FILL_SHAPE = "editor_fill_shape"

    /** `editor_shape_line`, and so on: the shapes of the "Shape" sheet. */
    fun shapeKind(kind: ShapeKind): String = "editor_shape_" + kind.name.lowercase(Locale.ROOT)

    /** The field, "Size" and "Done" of the "Text" sheet, and the box of the text on the canvas. */
    const val TEXT_FIELD = "editor_text_field"
    const val SLIDER_TEXT_SIZE = "editor_slider_text_size"
    const val TEXT_DONE = "editor_text_done"

    /** `editor_font_space_grotesk`, and so on: the fonts of the "Text" sheet. */
    fun textFont(font: TextFont): String = "editor_font_" + font.name.lowercase(Locale.ROOT)

    /** `editor_text_color_0` to `editor_text_color_4`: the five colors of the "Text" sheet. */
    fun textColor(index: Int): String = "editor_text_color_$index"

    /** The rows of the "Onion skin" sheet, and its two colors (plan T-029). */
    const val ONION_SHOW = "editor_onion_show"
    const val ONION_BEFORE = "editor_onion_before"
    const val ONION_AFTER = "editor_onion_after"
    const val ONION_OPACITY = "editor_onion_opacity"
    const val ONION_BEFORE_COLOR = "editor_onion_before_color"
    const val ONION_AFTER_COLOR = "editor_onion_after_color"
    const val ONION_LOOP = "editor_onion_loop"

    /** The "Reference" sheet, and its two parts while a photo or video is copied (plan T-036). */
    const val REFERENCE_OPACITY = "editor_reference_opacity"
    const val REFERENCE_SHOW = "editor_reference_show"
    const val REFERENCE_REMOVE = "editor_reference_remove"
    const val REFERENCE_PROGRESS = "editor_reference_progress"
    const val REFERENCE_CANCEL = "editor_reference_cancel"

    /** The "Camera" sheet (plan T-037). */
    const val CAMERA_HINT = "editor_camera_hint"
    const val CAMERA_ZOOM = "editor_camera_zoom"
    const val CAMERA_ROTATE = "editor_camera_rotate"
    const val CAMERA_ON = "editor_camera_on"
    const val CAMERA_RESET = "editor_camera_reset"

    /** The line under the rates of the "Frame rate" sheet (plan T-031). */
    const val FRAME_RATE_DURATION = "editor_fps_duration"

    /** `editor_fps_6` to `editor_fps_30`: the rates of the "Frame rate" sheet (plan T-031). */
    fun frameRate(rate: FrameRate): String = "editor_fps_${rate.fps}"

    /** The line over the holds of the "Hold frame" sheet (plan T-031). */
    const val HOLD_SELECTED = "editor_hold_selected"

    /** `editor_hold_1` to `editor_hold_4`: the holds of the "Hold frame" sheet (plan T-031). */
    fun hold(times: Int): String = "editor_hold_$times"

    /** The bar of the selection, under the canvas while something is selected (plan T-062). */
    const val SELECTION_BAR = "editor_selection_bar"

    /** `editor_selection_move`, and so on: the six buttons of the selection bar. */
    fun selectionAction(action: SelectionAction): String = "editor_selection_" + action.name.lowercase(Locale.ROOT)
}
