package com.vgl.draw.animation.feature.editor

import android.graphics.PointF
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Layer
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.OnionSkinSettings
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.editor.data.EffectPack
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.CameraLimits
import com.vgl.draw.animation.feature.editor.drawing.HoldRange
import com.vgl.draw.animation.feature.editor.drawing.Ruler
import com.vgl.draw.animation.feature.editor.drawing.SelectionGrip
import com.vgl.draw.animation.feature.editor.drawing.SelectionMode
import com.vgl.draw.animation.feature.editor.drawing.ShapeDrag
import com.vgl.draw.animation.feature.editor.drawing.ShapeKind
import com.vgl.draw.animation.feature.editor.drawing.TextFont
import com.vgl.draw.animation.feature.editor.drawing.afterColor
import com.vgl.draw.animation.feature.editor.drawing.beforeColor
import com.vgl.draw.animation.feature.editor.drawing.commonHold
import com.vgl.draw.animation.feature.editor.drawing.playSeconds
import com.vgl.draw.animation.feature.editor.drawing.pro
import kotlin.math.roundToInt

// Numbers of design/context/EditorScreen_tool-brush_*.md that have no Spacing token.
private val SheetGap = 12.dp
private val HandleHeight = 24.dp
private val HandleBarWidth = 32.dp
private val HandleBarHeight = 4.dp
private val HandleBarCorner = 2.dp
private val HeaderHeight = 48.dp
private val HeaderEndPadding = 12.dp
private val TileHeight = 62.dp
private val TileCorner = 14.dp
private val TileTopPadding = 10.dp
private val TileBorder = 2.dp
private val TileIconSize = 24.dp
private val SliderHeight = 48.dp
private val SliderRowHeight = 20.dp
private val TrackHeight = 4.dp
private val ThumbSize = 20.dp
private val SwitchGap = 12.dp
private const val BRUSHES_PER_ROW = 4

// Numbers of design/context/EditorScreen_tool-shape_*.md and EditorScreen_tool-text_*.md that have no Spacing token.
private val ChipHeight = 28.dp
private val ChipCorner = 8.dp
private val ChipHorizontalPadding = 12.dp
private val FieldBorder = 2.dp
private val FieldCorner = 8.dp

// The design's 10 and 16 dp inside its 2 dp border; a Compose border is drawn inside the padding.
private val FieldVerticalPadding = 12.dp
private val FieldHorizontalPadding = 18.dp
private val DoneCorner = 14.dp
private val DoneStartPadding = 20.dp
private const val TEXT_FIELD_MAX_LINES = 3

// Numbers of design/context/EditorScreen_brush-locked_*.md that have no Spacing token.
private val LockSize = 12.dp
private val LockGap = 2.dp
private val InviteCorner = 14.dp
private val InviteHorizontalPadding = 12.dp
private val InviteVerticalPadding = 10.dp
private val InviteGap = 12.dp
private val InviteTextGap = 2.dp
private val WatchCorner = 14.dp
private val WatchStartPadding = 20.dp
private val WatchVerticalPadding = 12.dp
private val WatchIconSize = 20.dp

// Numbers of design/context/EditorScreen_tool-eraser_*.md, EditorScreen_color-picker_*.md and
// EditorScreen_more-menu_*.md that have no Spacing token.
private val SupportingGap = 2.dp
private val SwatchSize = 36.dp
private val SwatchDisc = 32.dp
private val SwatchChosenDisc = 28.dp
private val SwatchRingWidth = 2.dp
private val SwatchOutlineWidth = 1.dp

// Numbers of design/context/EditorScreen_layers_*.md that have no Spacing token.
private val LayerRowHeight = 56.dp
private val LayerRowCorner = 8.dp
private val LayerRowStartPadding = 12.dp
private val LayerRowGap = 12.dp
private val LayerThumbSize = 40.dp
private val LayerThumbCorner = 8.dp
private val DragIconSize = 20.dp
private val VisibilityIconSize = 22.dp
private const val HIDDEN_LAYER_ALPHA = 0.4f

// Numbers of design/context/EditorScreen_onion-settings_*.md that have no Spacing token.
private val OnionColorGap = 12.dp

// Numbers of design/context/EditorScreen_reference_*.md that have no Spacing token.
private val ReferenceButtonCorner = 14.dp
private val ReferenceButtonBorder = 1.dp
private val ReferenceButtonStart = 20.dp

/** Half of what the 48 dp touch target of a swatch adds to its 36 dp. */
private val SwatchInset = 6.dp
private val MenuWidth = 296.dp
private val MenuCorner = 16.dp
private val MenuRowHeight = 58.dp
private val MenuRowCorner = 14.dp
private val MenuRowVerticalPadding = 10.dp

/**
 * What the sheets, the cells of the options column, the menu of "more" and the eyedropper report; every action has a
 * default that does nothing, as the tests of other screens need. [onColorPick] gets where the finger of the
 * eyedropper left the canvas, in pixels of the canvas of the frame.
 */
class EditorSheetActions(
    val onDismiss: () -> Unit = {},
    val onBrushClick: (BrushKind) -> Unit = {},
    val onBrushSizeChange: (Int) -> Unit = {},
    val onOpacityChange: (Int) -> Unit = {},
    val onStabilizerChange: (Int) -> Unit = {},
    val onPressureChange: (Boolean) -> Unit = {},
    val onSheetOpen: (EditorSheet) -> Unit = {},
    val onEraserSizeChange: (Int) -> Unit = {},
    val onSoftnessChange: (Int) -> Unit = {},
    val onEraseAllChange: (Boolean) -> Unit = {},
    val onColorClick: (Int) -> Unit = {},
    val onEyedropperClick: () -> Unit = {},
    val onEyedropperCancel: () -> Unit = {},
    val onColorPick: (FrameId, Float, Float) -> Unit = { _, _, _ -> },
    val onLockedBrushClick: (BrushKind) -> Unit = {},
    val onProBrushesGranted: (Boolean) -> Unit = {},
    val onGapsChange: (GapLevel) -> Unit = {},
    val onToleranceChange: (Int) -> Unit = {},
    val onUnderLinesChange: (Boolean) -> Unit = {},
    val onFill: (FrameId, Float, Float) -> Unit = { _, _, _ -> },
    val onShapeKindChange: (ShapeKind) -> Unit = {},
    val onShapeStrokeChange: (Int) -> Unit = {},
    val onShapeFilledChange: (Boolean) -> Unit = {},
    val onShape: (FrameId, ShapeDrag) -> Unit = { _, _ -> },
    val onTextChange: (String) -> Unit = {},
    val onTextFontChange: (TextFont) -> Unit = {},
    val onTextSizeChange: (Int) -> Unit = {},
    val onTextColorChange: (Int) -> Unit = {},
    val onTextMove: (Float, Float) -> Unit = { _, _ -> },
    val onTextDone: () -> Unit = {},
    val onRulerToggle: (Boolean) -> Unit = {},
    val onSymmetryToggle: (Boolean) -> Unit = {},
    val onRulerChange: (Ruler) -> Unit = {},
    val onReplayTour: () -> Unit = {},
    val onTourNext: () -> Unit = {},
    val onTourSkip: () -> Unit = {},
    val onLayerAdd: (String) -> Unit = {},
    val onLayerSelect: (LayerId) -> Unit = {},
    val onLayerMove: (LayerId, Int) -> Unit = { _, _ -> },
    val onLayerVisibilityToggle: (LayerId) -> Unit = {},
    val onExtraLayersGranted: (String, Boolean) -> Unit = { _, _ -> },
    val onLasso: (FrameId, List<PointF>) -> Unit = { _, _ -> },
    val onSelectionDrag: (FrameId, SelectionGrip, PointF, PointF) -> Unit = { _, _, _, _ -> },
    val onSelectionModeChange: (SelectionMode) -> Unit = {},
    val onSelectionFlip: () -> Unit = {},
    val onSelectionCopy: () -> Unit = {},
    val onSelectionDelete: () -> Unit = {},
    val onSelectionEnd: () -> Unit = {},
    val onOnionChange: (OnionSkinSettings) -> Unit = {},
    val onFrameRateChange: (FrameRate) -> Unit = {},
    val onHoldChange: (Int) -> Unit = {},
    val onSoundOpen: () -> Unit = {},
    val onMusicClick: () -> Unit = {},
    val onRecordClick: (name: String) -> Unit = {},
    val onStopRecording: () -> Unit = {},
    val onEffectsClick: () -> Unit = {},
    val onOpenMicSettings: () -> Unit = {},
    val onEffectsRetry: () -> Unit = {},
    val onEffectsBack: () -> Unit = {},
    val onEffectPicked: (id: String) -> Unit = {},
    val onLockedPackClick: (EffectPack) -> Unit = {},
    val onPackClick: (EffectPack) -> Unit = {},
    val onSoundPacksGranted: (Boolean) -> Unit = {},
    val onImportClick: () -> Unit = {},
    val onReferenceChange: (opacityPercent: Int, visible: Boolean) -> Unit = { _, _ -> },
    val onReferenceRemove: () -> Unit = {},
    val onReferenceCancel: () -> Unit = {},
    val onCameraEdit: (FrameId, CameraKey) -> Unit = { _, _ -> },
    val onCameraEditEnd: () -> Unit = {},
    val onCameraEditCancel: () -> Unit = {},
    val onCameraToggle: (Boolean) -> Unit = {},
    val onCameraReset: () -> Unit = {},
    val onCanvasTouch: () -> Unit = {},
    val onLessonNext: () -> Unit = {},
    val onLessonDemo: () -> Unit = {},
    val onLessonRetry: () -> Unit = {},
)

@get:StringRes
internal val ShapeKind.label: Int
    get() = when (this) {
        ShapeKind.LINE -> R.string.editor_shape_line
        ShapeKind.RECTANGLE -> R.string.editor_shape_rectangle
        ShapeKind.ELLIPSE -> R.string.editor_shape_ellipse
        ShapeKind.ARROW -> R.string.editor_shape_arrow
    }

@get:StringRes
internal val TextFont.label: Int
    get() = when (this) {
        TextFont.SPACE_GROTESK -> R.string.editor_font_space_grotesk
        TextFont.INTER -> R.string.editor_font_inter
        TextFont.MARKER -> R.string.editor_font_marker
    }

/** The icon and the name of each brush on the "Brush" sheet; "Soft" has the brush of the toolbar. */
@get:DrawableRes
internal val BrushKind.icon: Int
    get() = when (this) {
        BrushKind.PENCIL -> R.drawable.ic_editor_edit
        BrushKind.INK -> R.drawable.ic_editor_ink_pen
        BrushKind.MARKER -> R.drawable.ic_editor_ink_marker
        BrushKind.AIRBRUSH -> R.drawable.ic_editor_blur_on
        BrushKind.SOFT -> R.drawable.ic_editor_brush
        BrushKind.PIXEL -> R.drawable.ic_editor_grid_on
        BrushKind.CALLIGRAPHY -> R.drawable.ic_editor_history_edu
        BrushKind.CHALK -> R.drawable.ic_editor_gesture
        BrushKind.WATERCOLOR -> R.drawable.ic_editor_water_drop
        BrushKind.GLOW -> R.drawable.ic_editor_flare
        BrushKind.GRAIN -> R.drawable.ic_editor_texture
        BrushKind.SPRAY -> R.drawable.ic_editor_format_paint
    }

@get:StringRes
internal val BrushKind.label: Int
    get() = when (this) {
        BrushKind.PENCIL -> R.string.editor_brush_pencil
        BrushKind.INK -> R.string.editor_brush_ink
        BrushKind.MARKER -> R.string.editor_brush_marker
        BrushKind.AIRBRUSH -> R.string.editor_brush_airbrush
        BrushKind.SOFT -> R.string.editor_brush_soft
        BrushKind.PIXEL -> R.string.editor_brush_pixel
        BrushKind.CALLIGRAPHY -> R.string.editor_brush_calligraphy
        BrushKind.CHALK -> R.string.editor_brush_chalk
        BrushKind.WATERCOLOR -> R.string.editor_brush_watercolor
        BrushKind.GLOW -> R.string.editor_brush_glow
        BrushKind.GRAIN -> R.string.editor_brush_grain
        BrushKind.SPRAY -> R.string.editor_brush_spray
    }

/**
 * The sheet of [EditorUiState.Ready.sheet], at the bottom of the space it is given, as wide as it, over the timeline
 * and the bottom of the work area; nothing when no sheet is open. No scrim: the canvas above it still draws. The sheet
 * takes the touches that land on it, so they do not draw on the canvas under it. Taller than the space, its body
 * scrolls and the close button stays. The menu of "more" is not a sheet at the bottom: the work area shows it beside
 * the toolbar ([MoreMenu]).
 */
@Composable
internal fun EditorSheetHost(
    state: EditorUiState.Ready,
    actions: EditorSheetActions,
    unlock: ProBrushUnlock,
    modifier: Modifier = Modifier,
    layerUnlock: LayerUnlock = LayerUnlock {},
    packUnlock: SoundPackUnlock = SoundPackUnlock(adRequired = null, start = {}),
) {
    when (state.sheet) {
        EditorSheet.BRUSH -> SheetFrame(stringResource(R.string.editor_sheet_brush), actions.onDismiss, modifier) {
            BrushSheetBody(state, actions, unlock)
        }
        EditorSheet.ERASER -> SheetFrame(stringResource(R.string.editor_sheet_eraser), actions.onDismiss, modifier) {
            EraserSheetBody(state.eraser, actions)
        }
        EditorSheet.COLOR -> SheetFrame(stringResource(R.string.editor_sheet_color), actions.onDismiss, modifier) {
            ColorSheetBody(state.brush, actions)
        }
        EditorSheet.FILL -> SheetFrame(stringResource(R.string.editor_sheet_fill), actions.onDismiss, modifier) {
            FillSheetBody(state.fill, actions)
        }
        EditorSheet.SHAPE -> SheetFrame(stringResource(R.string.editor_sheet_shape), actions.onDismiss, modifier) {
            ShapeSheetBody(state.shape, actions)
        }
        // Above the keyboard: the field and "Done" stay in sight while the user types.
        EditorSheet.TEXT -> {
            val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            SheetFrame(
                title = stringResource(R.string.editor_sheet_text),
                onDismiss = actions.onDismiss,
                modifier = modifier.imePadding(),
                trailing = { DoneButton(actions.onTextDone) },
            ) {
                TextSheetBody(state, actions, keyboardOpen)
            }
        }
        // No close button in the design: Back, or the layers cell again, closes it (plan T-027, question 2).
        EditorSheet.LAYERS -> SheetFrame(
            title = stringResource(R.string.editor_layers),
            onDismiss = actions.onDismiss,
            modifier = modifier,
            trailing = { LayersHeaderEnd(state, actions, layerUnlock) },
        ) {
            LayersSheetBody(state, actions, layerUnlock)
        }
        EditorSheet.ONION -> SheetFrame(stringResource(R.string.editor_sheet_onion), actions.onDismiss, modifier) {
            OnionSheetBody(state.project.onionSkin, actions)
        }
        EditorSheet.FRAME_RATE -> SheetFrame(
            stringResource(R.string.editor_sheet_frame_rate),
            actions.onDismiss,
            modifier,
        ) {
            FrameRateSheetBody(state.project, actions)
        }
        // Only while frames are selected: the holds are theirs (plan T-031).
        EditorSheet.HOLD -> state.frameSelection?.let { selection ->
            SheetFrame(stringResource(R.string.editor_sheet_hold), actions.onDismiss, modifier) {
                HoldSheetBody(state.project, selection, actions)
            }
        }
        // The list of the project's sounds and the three buttons (plan T-032).
        EditorSheet.SOUND -> SheetFrame(stringResource(R.string.editor_sound), actions.onDismiss, modifier) {
            SoundSheetBody(state, actions, packUnlock)
        }
        EditorSheet.REFERENCE -> SheetFrame(
            stringResource(R.string.editor_sheet_reference),
            actions.onDismiss,
            modifier,
        ) {
            ReferenceSheetBody(state, actions)
        }
        EditorSheet.CAMERA -> SheetFrame(stringResource(R.string.editor_tool_camera), actions.onDismiss, modifier) {
            CameraSheetBody(state, actions)
        }
        EditorSheet.MORE, null -> Unit
    }
}

/**
 * How many frames are selected, the four holds and the hint (design/context/EditorScreen_hold-frame_light.md; spec
 * editor, KB-9). The hold the selected frames share is chosen; none is when they differ (plan T-031, question 3).
 */
@Composable
private fun HoldSheetBody(project: Project, selection: FrameSelection, actions: EditorSheetActions) {
    val colors = MaterialTheme.colorScheme
    val count = selection.ids.size
    val shared = commonHold(project.frames, selection.ids)
    Text(
        text = pluralStringResource(R.plurals.editor_hold_selected, count, count),
        modifier = Modifier.testTag(EditorTestTags.HOLD_SELECTED),
        color = colors.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        HoldRange.forEach { hold ->
            ChoiceChip(
                text = stringResource(R.string.editor_hold_value, hold),
                selected = hold == shared,
                onClick = { actions.onHoldChange(hold) },
                tag = EditorTestTags.hold(hold),
            )
        }
    }
    Text(
        text = stringResource(R.string.editor_hold_hint),
        color = colors.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

/**
 * The six rates, then how long the frames play at the rate chosen (design/context/EditorScreen_frame-rate_light.md;
 * spec editor, KB-9). A rate chosen is reported at once; the sheet stays open (plan T-031).
 */
@Composable
private fun FrameRateSheetBody(project: Project, actions: EditorSheetActions) {
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        FrameRate.entries.forEach { rate ->
            ChoiceChip(
                text = rate.fps.toString(),
                selected = rate == project.frameRate,
                onClick = { actions.onFrameRateChange(rate) },
                tag = EditorTestTags.frameRate(rate),
            )
        }
    }
    Text(
        text = pluralStringResource(
            R.plurals.editor_frame_rate_duration,
            project.frames.size,
            project.frameRate.fps,
            project.frames.size,
            playSeconds(project.frames, project.frameRate),
        ),
        modifier = Modifier.testTag(EditorTestTags.FRAME_RATE_DURATION),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

/**
 * "Show onion skin", "Frames before", "Frames after", "Opacity", the two colors and "Loop at the ends"
 * (design/context/EditorScreen_onion-settings_light.md; spec editor, KB-8). Each control reports the settings with
 * its own value changed. The colors only show: they cannot be changed in this version (plan T-029, question 2).
 */
@Composable
private fun OnionSheetBody(onion: OnionSkinSettings, actions: EditorSheetActions) {
    val colors = MaterialTheme.colorScheme
    SwitchRow(
        text = stringResource(R.string.editor_onion_show),
        checked = onion.enabled,
        onChange = { actions.onOnionChange(onion.copy(enabled = it)) },
        tag = EditorTestTags.ONION_SHOW,
    )
    EditorSlider(
        label = stringResource(R.string.editor_onion_before_frames),
        valueText = onion.framesBefore.toString(),
        value = onion.framesBefore.coerceIn(ToolLimits.onionFrameCounts),
        range = ToolLimits.onionFrameCounts,
        onChange = { actions.onOnionChange(onion.copy(framesBefore = it)) },
        tag = EditorTestTags.ONION_BEFORE,
    )
    EditorSlider(
        label = stringResource(R.string.editor_onion_after_frames),
        valueText = onion.framesAfter.toString(),
        value = onion.framesAfter.coerceIn(ToolLimits.onionFrameCounts),
        range = ToolLimits.onionFrameCounts,
        onChange = { actions.onOnionChange(onion.copy(framesAfter = it)) },
        tag = EditorTestTags.ONION_AFTER,
    )
    EditorSlider(
        label = stringResource(R.string.editor_slider_opacity),
        valueText = stringResource(R.string.editor_percent, onion.opacityPercent),
        value = onion.opacityPercent.coerceIn(ToolLimits.onionOpacities),
        range = ToolLimits.onionOpacities,
        onChange = { actions.onOnionChange(onion.copy(opacityPercent = it)) },
        tag = EditorTestTags.ONION_OPACITY,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(OnionColorGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.editor_onion_before_color),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        OnionSwatch(onion.beforeColor(AppTheme.colors.onionPrevious.toArgb()), EditorTestTags.ONION_BEFORE_COLOR)
        Spacer(Modifier.weight(1f))
        Text(
            text = stringResource(R.string.editor_onion_after_color),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        OnionSwatch(onion.afterColor(AppTheme.colors.onionNext.toArgb()), EditorTestTags.ONION_AFTER_COLOR)
    }
    SwitchRow(
        text = stringResource(R.string.editor_onion_loop),
        checked = onion.loop,
        onChange = { actions.onOnionChange(onion.copy(loop = it)) },
        tag = EditorTestTags.ONION_LOOP,
    )
}

/**
 * "Opacity", "Show reference" and "Remove reference" (design/context/EditorScreen_reference_light.md; spec editor,
 * KB-12). While a photo or video is being copied, how far it is and "Cancel import" show instead (plan T-036, question
 * 4).
 */
@Composable
private fun ReferenceSheetBody(state: EditorUiState.Ready, actions: EditorSheetActions) {
    val colors = MaterialTheme.colorScheme
    val progress = state.referenceImport
    val reference = state.project.reference
    if (progress != null) {
        val text = if (progress.total > 1) {
            stringResource(R.string.editor_reference_importing_count, progress.done, progress.total)
        } else {
            stringResource(R.string.editor_reference_importing)
        }
        Text(
            text = text,
            modifier = Modifier
                .testTag(EditorTestTags.REFERENCE_PROGRESS)
                .semantics { liveRegion = LiveRegionMode.Polite },
            color = colors.onSurface,
            style = MaterialTheme.typography.bodyLarge,
        )
        ReferenceButton(
            stringResource(R.string.editor_reference_cancel),
            actions.onReferenceCancel,
            EditorTestTags.REFERENCE_CANCEL,
        )
    } else if (reference != null) {
        EditorSlider(
            label = stringResource(R.string.editor_slider_opacity),
            valueText = stringResource(R.string.editor_percent, reference.opacityPercent),
            value = reference.opacityPercent.coerceIn(ToolLimits.percents),
            range = ToolLimits.percents,
            onChange = { actions.onReferenceChange(it, reference.visible) },
            tag = EditorTestTags.REFERENCE_OPACITY,
        )
        SwitchRow(
            text = stringResource(R.string.editor_reference_show),
            checked = reference.visible,
            onChange = { actions.onReferenceChange(reference.opacityPercent, it) },
            tag = EditorTestTags.REFERENCE_SHOW,
            supporting = stringResource(R.string.editor_reference_hint),
        )
        ReferenceButton(
            stringResource(R.string.editor_reference_remove),
            actions.onReferenceRemove,
            EditorTestTags.REFERENCE_REMOVE,
        )
    }
}

@Composable
private fun ReferenceButton(text: String, onClick: () -> Unit, tag: String) {
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.height(TouchTarget).testTag(tag),
        shape = RoundedCornerShape(ReferenceButtonCorner),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
        border = BorderStroke(ReferenceButtonBorder, colors.outline),
        contentPadding = PaddingValues(start = ReferenceButtonStart, end = Spacing.lg),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/**
 * "Zoom", "Rotate", "Camera on" and "Reset camera" of the open frame (design/context/EditorScreen_camera_light.md;
 * spec editor, KB-15). A slider shows the scene move under the finger and sets the camera once the finger leaves it.
 */
@Composable
private fun CameraSheetBody(state: EditorUiState.Ready, actions: EditorSheetActions) {
    val colors = MaterialTheme.colorScheme
    val key = state.cameraKey
    val frameId = state.project.frames[state.frameIndex].id
    // Where a drag of a slider began: zoomed out and in again in one drag, the scene is back where it was, although a
    // smaller scene may not go as far.
    var dragStart by remember(frameId) { mutableStateOf<CameraKey?>(null) }
    val slide: ((CameraKey) -> CameraKey) -> Unit = { change ->
        val start = dragStart ?: key.also { dragStart = it }
        actions.onCameraEdit(frameId, change(start))
    }
    val slideEnd = {
        dragStart = null
        actions.onCameraEditEnd()
    }
    Text(
        text = stringResource(R.string.editor_camera_hint, state.frameIndex + 1),
        modifier = Modifier.testTag(EditorTestTags.CAMERA_HINT),
        color = colors.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
    val zoomPercent = (key.zoom * CameraLimits.PERCENT).roundToInt()
    EditorSlider(
        label = stringResource(R.string.editor_camera_zoom),
        valueText = stringResource(R.string.editor_percent, zoomPercent),
        value = zoomPercent.coerceIn(CameraLimits.zoomPercents),
        range = CameraLimits.zoomPercents,
        onChange = { percent -> slide { it.copy(zoom = percent / CameraLimits.PERCENT) } },
        tag = EditorTestTags.CAMERA_ZOOM,
        onFinished = slideEnd,
    )
    val degrees = key.rotationDegrees.roundToInt()
    EditorSlider(
        label = stringResource(R.string.editor_camera_rotate),
        valueText = stringResource(R.string.editor_degrees, degrees),
        value = degrees.coerceIn(CameraLimits.degrees),
        range = CameraLimits.degrees,
        onChange = { turn -> slide { it.copy(rotationDegrees = turn.toFloat()) } },
        tag = EditorTestTags.CAMERA_ROTATE,
        onFinished = slideEnd,
    )
    SwitchRow(
        text = stringResource(R.string.editor_camera_on),
        checked = state.project.camera.enabled,
        onChange = actions.onCameraToggle,
        tag = EditorTestTags.CAMERA_ON,
        supporting = stringResource(R.string.editor_camera_on_hint),
    )
    TextButton(
        onClick = actions.onCameraReset,
        modifier = Modifier.height(TouchTarget).testTag(EditorTestTags.CAMERA_RESET),
        shape = RoundedCornerShape(ReferenceButtonCorner),
        colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface),
        contentPadding = PaddingValues(start = ReferenceButtonStart, end = Spacing.lg),
    ) {
        Text(
            text = stringResource(R.string.editor_camera_reset),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

/** A color of the onion skin as the design draws it: a 28 dp disc in a 36 dp ring. It only shows; the text says it. */
@Composable
private fun OnionSwatch(argb: Int, tag: String) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(SwatchSize).testTag(tag), contentAlignment = Alignment.Center) {
        Box(Modifier.size(SwatchSize).border(SwatchRingWidth, colors.onSurface, CircleShape))
        Box(
            Modifier
                .size(SwatchChosenDisc)
                .clip(CircleShape)
                .background(Color(argb))
                .border(SwatchOutlineWidth, colors.outlineVariant, CircleShape),
        )
    }
}

/**
 * The count of layers over the limit, then "Add layer"; the name of the layer it adds comes from the strings. At the
 * five free layers of a project not opened yet, "Add layer" asks for the ad of layers 6 to 10 ([layerUnlock], KB-7).
 */
@Composable
private fun LayersHeaderEnd(state: EditorUiState.Ready, actions: EditorSheetActions, layerUnlock: LayerUnlock) {
    val colors = MaterialTheme.colorScheme
    val count = state.project.layers.size
    val nextName = stringResource(R.string.editor_layer_default_name, count + 1)
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.editor_layers_count, count, state.layerLimit),
            modifier = Modifier.testTag(EditorTestTags.LAYERS_COUNT),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
        IconButton(
            onClick = { if (state.layerUnlockNeeded) layerUnlock.start() else actions.onLayerAdd(nextName) },
            modifier = Modifier.size(TouchTarget).testTag(EditorTestTags.LAYER_ADD),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_editor_add),
                contentDescription = stringResource(R.string.editor_layer_add),
                tint = colors.onSurface,
            )
        }
    }
}

/**
 * The layers, top one first, then the line on the free layers (spec editor, KB-6). A row dragged by its handle
 * follows the finger and, once let go, reports where it lands; a drag the system cancels puts it back.
 */
@Composable
private fun LayersSheetBody(state: EditorUiState.Ready, actions: EditorSheetActions, layerUnlock: LayerUnlock) {
    val layers = state.project.layers
    val pitchPx = with(LocalDensity.current) { (LayerRowHeight + Spacing.xs).toPx() }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        layers.asReversed().forEachIndexed { display, layer ->
            key(layer.id) {
                LayerRow(
                    state = state,
                    layer = layer,
                    display = display,
                    onDragEnd = { dy ->
                        val to = layerDropIndex(display, dy, pitchPx, layers.size)
                        if (to != display) actions.onLayerMove(layer.id, layers.size - 1 - to)
                    },
                    actions = actions,
                )
            }
        }
        // Once layers 6 to 10 are open, the line inviting to open them would be wrong; it promises an ad only while
        // "Add layer" would ask for one, never guessed (R-08, as the locks of the pro brushes; plan T-028, question 10).
        if (!state.project.extraLayersUnlocked) {
            val adAsked = layerUnlock.adRequired == true
            val line = if (adAsked) R.string.editor_layers_free else R.string.editor_layers_free_short
            Text(
                text = stringResource(line),
                modifier = Modifier.testTag(EditorTestTags.LAYERS_FREE),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/**
 * One layer: handle, thumbnail of its cell in the open frame, name, eye. The handle's touch area is 48 dp wide from
 * the row's start, over the handle and the first 4 dp of the thumbnail, so the row looks as the design draws it.
 */
@Composable
private fun LayerRow(
    state: EditorUiState.Ready,
    layer: Layer,
    display: Int,
    onDragEnd: (Float) -> Unit,
    actions: EditorSheetActions,
) {
    val colors = MaterialTheme.colorScheme
    val selected = layer.id == state.activeLayerId
    var dy by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    Box(
        modifier = Modifier
            .zIndex(if (dragging) 1f else 0f)
            .offset { IntOffset(0, dy.roundToInt()) }
            .fillMaxWidth()
            .height(LayerRowHeight)
            .clip(RoundedCornerShape(LayerRowCorner))
            .background(if (selected) colors.primaryContainer else Color.Transparent)
            .testTag(EditorTestTags.layerRow(display))
            .clickable { actions.onLayerSelect(layer.id) },
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(start = LayerRowStartPadding, end = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(LayerRowGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_editor_drag_indicator),
                contentDescription = null,
                modifier = Modifier.size(DragIconSize),
                tint = colors.onSurfaceVariant,
            )
            LayerThumbnail(state, layer, Modifier.testTag(EditorTestTags.layerThumb(display)))
            Text(
                text = layer.name,
                modifier = Modifier.weight(1f),
                color = when {
                    selected -> colors.onPrimaryContainer
                    layer.visible -> colors.onSurface
                    else -> colors.onSurfaceVariant
                },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(
                onClick = { actions.onLayerVisibilityToggle(layer.id) },
                modifier = Modifier.size(TouchTarget).testTag(EditorTestTags.layerVisibility(display)),
            ) {
                Icon(
                    painter = painterResource(
                        if (layer.visible) R.drawable.ic_editor_visibility else R.drawable.ic_editor_visibility_off,
                    ),
                    contentDescription = stringResource(
                        if (layer.visible) R.string.editor_layer_hide else R.string.editor_layer_show,
                    ),
                    modifier = Modifier.size(VisibilityIconSize),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
        val dragLabel = stringResource(R.string.editor_layer_drag)
        Box(
            modifier = Modifier
                .width(TouchTarget)
                .fillMaxHeight()
                .testTag(EditorTestTags.layerHandle(display))
                .semantics { contentDescription = dragLabel }
                .pointerInput(layer.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // Taken at once: the column of the sheet must not scroll, nor the row take it as a tap.
                        down.consume()
                        dragging = true
                        var moved = 0f
                        val ended = drag(down.id) { change ->
                            moved += change.position.y - change.previousPosition.y
                            dy = moved
                            change.consume()
                        }
                        dragging = false
                        dy = 0f
                        if (ended) currentOnDragEnd(moved)
                    }
                },
        )
    }
}

/** The cell of [layer] in the open frame, fitted into 40 dp on the paper color; 40% opaque while the layer is hidden. */
@Composable
private fun LayerThumbnail(state: EditorUiState.Ready, layer: Layer, modifier: Modifier = Modifier) {
    val paper = AppTheme.colors.canvas
    val image = state.frame?.layers?.firstOrNull { it.layerId == layer.id }?.bitmap
    val revision = state.revision
    Canvas(
        modifier
            .size(LayerThumbSize)
            .graphicsLayer { alpha = if (layer.visible) 1f else HIDDEN_LAYER_ALPHA }
            .clip(RoundedCornerShape(LayerThumbCorner))
            .background(paper),
    ) {
        // Read so the thumbnail draws again when a stroke changed the image in place.
        if (image == null || revision < 0) return@Canvas
        val scale = minOf(size.width / image.width, size.height / image.height)
        val w = image.width * scale
        val h = image.height * scale
        val left = (size.width - w) / 2f
        val top = (size.height - h) / 2f
        drawIntoCanvas {
            it.nativeCanvas.drawBitmap(
                image,
                null,
                android.graphics.RectF(left, top, left + w, top + h),
                android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG),
            )
        }
    }
}

/**
 * Where a row dragged from place [fromDisplay] (0 is the top row) lands after moving [dyPx] down, rows [pitchPx]
 * apart: the nearest place, kept inside the [size] rows.
 */
internal fun layerDropIndex(fromDisplay: Int, dyPx: Float, pitchPx: Float, size: Int): Int =
    (fromDisplay + (dyPx / pitchPx).roundToInt()).coerceIn(0, size - 1)

/**
 * Handle, title with the close button (or [trailing] in its place), then [body] in a column that scrolls.
 */
@Composable
private fun SheetFrame(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier,
    trailing: (@Composable () -> Unit)? = null,
    body: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(EditorTestTags.SHEET)
            .background(colors.surfaceContainerHigh)
            // Touches on the sheet stay on it: none reaches the canvas under it.
            .pointerInput(Unit) { detectTapGestures {} }
            .padding(bottom = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(SheetGap),
    ) {
        Box(Modifier.fillMaxWidth().height(HandleHeight), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(HandleBarWidth, HandleBarHeight)
                    .clip(RoundedCornerShape(HandleBarCorner))
                    .background(colors.outline),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HeaderHeight)
                .padding(start = Spacing.lg, end = HeaderEndPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                color = colors.onSurface,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
            )
            if (trailing != null) {
                trailing()
            } else {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(TouchTarget).testTag(EditorTestTags.SHEET_CLOSE),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_editor_close),
                        contentDescription = stringResource(R.string.editor_sheet_close),
                        tint = colors.onSurface,
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            body()
        }
    }
}

/**
 * The brushes, then the sliders and the switch. A pro brush is locked while the pack is not open and a tap would ask
 * for an ad ([ProBrushUnlock.adRequired] true): it carries a lock, and a tap reports [EditorSheetActions.onLockedBrushClick].
 * While the gate is not known yet, a pro brush not open does nothing (R-08: never free by guess). The invite to watch
 * the ad shows above the brushes after a tap on a locked one (spec editor, KB-3).
 */
@Composable
private fun BrushSheetBody(state: EditorUiState.Ready, actions: EditorSheetActions, unlock: ProBrushUnlock) {
    val brush = state.brush
    if (state.proInvite && !state.proUnlocked && unlock.adRequired == true) {
        ProBrushInvite(onWatch = unlock.start)
    }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        BrushKind.entries.chunked(BRUSHES_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                row.forEach { kind ->
                    val closed = kind.pro && !state.proUnlocked
                    val locked = closed && unlock.adRequired == true
                    BrushTile(
                        kind,
                        selected = kind == brush.kind,
                        locked = locked,
                        onClick = {
                            when {
                                locked -> actions.onLockedBrushClick(kind)
                                closed && unlock.adRequired == null -> Unit
                                else -> actions.onBrushClick(kind)
                            }
                        },
                    )
                }
            }
        }
    }
    EditorSlider(
        label = stringResource(R.string.editor_slider_size),
        valueText = stringResource(R.string.editor_size_px, brush.sizePx),
        value = brush.sizePx,
        range = ToolLimits.sizes,
        onChange = actions.onBrushSizeChange,
        tag = EditorTestTags.SLIDER_SIZE,
    )
    EditorSlider(
        label = stringResource(R.string.editor_slider_opacity),
        valueText = stringResource(R.string.editor_percent, brush.opacityPercent),
        value = brush.opacityPercent,
        range = ToolLimits.opacities,
        onChange = actions.onOpacityChange,
        tag = EditorTestTags.SLIDER_OPACITY,
    )
    EditorSlider(
        label = stringResource(R.string.editor_slider_stabilizer),
        valueText = stringResource(R.string.editor_percent, brush.stabilizerPercent),
        value = brush.stabilizerPercent,
        range = ToolLimits.percents,
        onChange = actions.onStabilizerChange,
        tag = EditorTestTags.SLIDER_STABILIZER,
    )
    SwitchRow(
        text = stringResource(R.string.editor_pressure),
        checked = state.pressureOn,
        onChange = actions.onPressureChange,
        tag = EditorTestTags.PRESSURE,
    )
}

/**
 * One brush: its icon over its name, 62 dp high, a quarter of the row; the chosen one framed in primary. A [locked]
 * one has a small lock beside its icon and is read "locked".
 */
@Composable
private fun RowScope.BrushTile(kind: BrushKind, selected: Boolean, locked: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(TileCorner)
    val content = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
    val lockedText = stringResource(R.string.editor_brush_locked)
    Column(
        modifier = Modifier
            .weight(1f)
            .height(TileHeight)
            .testTag(EditorTestTags.brush(kind))
            .clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
            .then(if (selected) Modifier.border(TileBorder, colors.primary, shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .then(if (locked) Modifier.semantics { stateDescription = lockedText } else Modifier)
            .padding(top = TileTopPadding, bottom = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(LockGap), verticalAlignment = Alignment.Bottom) {
            Icon(
                painter = painterResource(kind.icon),
                contentDescription = null,
                modifier = Modifier.size(TileIconSize),
                tint = when {
                    selected -> colors.onPrimaryContainer
                    locked -> colors.onSurfaceVariant
                    else -> colors.onSurface
                },
            )
            if (locked) {
                Icon(
                    painter = painterResource(R.drawable.ic_editor_lock),
                    contentDescription = null,
                    modifier = Modifier.size(LockSize).testTag(EditorTestTags.brushLock(kind)),
                    tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                )
            }
        }
        Text(
            text = stringResource(kind.label),
            color = content,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}

/**
 * The invite to open the pro brushes (design/context/EditorScreen_brush-locked_light.md): its icon, "Pro brushes"
 * over the offer, and "Watch ad", which [onWatch]. The button has its colors set: on a colored card a button would
 * not take them from the card.
 */
@Composable
private fun ProBrushInvite(onWatch: () -> Unit) {
    RewardedInvite(
        title = stringResource(R.string.editor_pro_title),
        body = stringResource(R.string.editor_pro_body),
        tag = EditorTestTags.PRO_INVITE,
        watchTag = EditorTestTags.PRO_WATCH,
        onWatch = onWatch,
    )
}

/**
 * The card of a rewarded offer (component `RewardedInvite` of the designs `brush-locked` and `sound-locked`): the
 * open lock, [title] over [body], and "Watch ad", which [onWatch].
 */
@Composable
internal fun RewardedInvite(
    title: String,
    body: String,
    tag: String,
    watchTag: String,
    onWatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag(tag)
            .clip(RoundedCornerShape(InviteCorner))
            .background(colors.primaryContainer)
            .padding(horizontal = InviteHorizontalPadding, vertical = InviteVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(InviteGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_editor_lock_open),
            contentDescription = null,
            modifier = Modifier.size(TileIconSize),
            tint = colors.onPrimaryContainer,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(InviteTextGap)) {
            Text(
                text = title,
                color = colors.onPrimaryContainer,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = body,
                color = colors.onPrimaryContainer,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Button(
            onClick = onWatch,
            modifier = Modifier.heightIn(min = TouchTarget).testTag(watchTag),
            shape = RoundedCornerShape(WatchCorner),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
            contentPadding = PaddingValues(
                start = WatchStartPadding,
                top = WatchVerticalPadding,
                end = Spacing.lg,
                bottom = WatchVerticalPadding,
            ),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_editor_smart_display),
                contentDescription = null,
                modifier = Modifier.size(WatchIconSize),
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(text = stringResource(R.string.editor_pro_watch), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * A slider drawn as the design draws it (Material's has another shape): the label and the value over a 4 dp rail,
 * the part chosen and a 20 dp thumb in primary. The whole 48 dp block takes taps and horizontal drags; screen readers
 * and tests set it through [setProgress].
 */
@Composable
internal fun EditorSlider(
    label: String,
    valueText: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    tag: String,
    onFinished: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnFinished by rememberUpdatedState(onFinished)
    val currentValue by rememberUpdatedState(value)
    val span = (range.last - range.first).coerceAtLeast(1)
    val fraction = (value - range.first).toFloat() / span
    val change: (Int) -> Unit = { target ->
        val clamped = target.coerceIn(range)
        if (clamped != currentValue) currentOnChange(clamped)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(SliderHeight)
            .testTag(tag)
            // The label is read from the text below, once; no description repeats it.
            .semantics(mergeDescendants = true) {
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value.toFloat(),
                    range = range.first.toFloat()..range.last.toFloat(),
                )
                setProgress { target ->
                    change(target.roundToInt())
                    currentOnFinished()
                    true
                }
            }
            .pointerInput(range) {
                val thumb = ThumbSize.toPx()
                detectTapGestures {
                    change(valueAt(it.x, size.width.toFloat(), thumb, range))
                    currentOnFinished()
                }
            }
            .pointerInput(range) {
                val thumb = ThumbSize.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { change(valueAt(it.x, size.width.toFloat(), thumb, range)) },
                    onDragEnd = { currentOnFinished() },
                    onDragCancel = { currentOnFinished() },
                ) { pointer, _ ->
                    pointer.consume()
                    change(valueAt(pointer.position.x, size.width.toFloat(), thumb, range))
                }
            },
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(Modifier.fillMaxWidth().height(SliderRowHeight), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                color = colors.onSurface,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
            Text(
                text = valueText,
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(ThumbSize)
                .drawBehind {
                    val thumb = ThumbSize.toPx()
                    val track = TrackHeight.toPx()
                    val corner = CornerRadius(track / 2f)
                    val top = (size.height - track) / 2f
                    val center = thumb / 2f + fraction * (size.width - thumb)
                    drawRoundRect(colors.surfaceContainerHighest, Offset(0f, top), Size(size.width, track), corner)
                    drawRoundRect(colors.primary, Offset(0f, top), Size(center, track), corner)
                    drawCircle(colors.primary, radius = thumb / 2f, center = Offset(center, size.height / 2f))
                },
        )
    }
}

/** The value under [x] on a block [width] wide: the thumb's center goes from half the thumb to the other end. */
private fun valueAt(x: Float, width: Float, thumb: Float, range: IntRange): Int {
    val travel = (width - thumb).coerceAtLeast(1f)
    val fraction = ((x - thumb / 2f) / travel).coerceIn(0f, 1f)
    return range.first + (fraction * (range.last - range.first)).roundToInt()
}

/**
 * A line of text, maybe a smaller line under it ([supporting]), and a switch; the whole row, at least 48 dp high,
 * turns it.
 */
@Composable
private fun SwitchRow(
    text: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    tag: String,
    supporting: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget)
            .testTag(tag)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(SwitchGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SupportingGap)) {
            Text(text = text, color = colors.onSurface, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) {
                Text(text = supporting, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** "Size", "Softness" and "Erase on all layers" (design/context/EditorScreen_tool-eraser_light.md). */
@Composable
private fun EraserSheetBody(eraser: EraserSettings, actions: EditorSheetActions) {
    EditorSlider(
        label = stringResource(R.string.editor_slider_size),
        valueText = stringResource(R.string.editor_size_px, eraser.sizePx),
        value = eraser.sizePx,
        range = ToolLimits.sizes,
        onChange = actions.onEraserSizeChange,
        tag = EditorTestTags.SLIDER_SIZE,
    )
    EditorSlider(
        label = stringResource(R.string.editor_slider_softness),
        valueText = stringResource(R.string.editor_percent, eraser.softnessPercent),
        value = eraser.softnessPercent,
        range = ToolLimits.percents,
        onChange = actions.onSoftnessChange,
        tag = EditorTestTags.SLIDER_SOFTNESS,
    )
    SwitchRow(
        text = stringResource(R.string.editor_erase_all),
        checked = eraser.allLayers,
        onChange = actions.onEraseAllChange,
        tag = EditorTestTags.ERASE_ALL,
        supporting = stringResource(R.string.editor_erase_all_off),
    )
}

/**
 * "Close gaps" in four steps, the line that explains it, "Tolerance" and "Fill under lines" with its line
 * (design/context/EditorScreen_tool-fill_light.md; spec editor, KB-4).
 */
@Composable
private fun FillSheetBody(fill: FillSettings, actions: EditorSheetActions) {
    EditorSlider(
        label = stringResource(R.string.editor_slider_gaps),
        valueText = stringResource(fill.gaps.label),
        value = fill.gaps.ordinal,
        range = GapLevel.entries.indices,
        onChange = { actions.onGapsChange(GapLevel.entries[it]) },
        tag = EditorTestTags.SLIDER_GAPS,
    )
    Text(
        text = stringResource(R.string.editor_gaps_hint),
        modifier = Modifier.testTag(EditorTestTags.GAPS_HINT),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
    EditorSlider(
        label = stringResource(R.string.editor_slider_tolerance),
        valueText = stringResource(R.string.editor_percent, fill.tolerancePercent),
        value = fill.tolerancePercent,
        range = ToolLimits.percents,
        onChange = actions.onToleranceChange,
        tag = EditorTestTags.SLIDER_TOLERANCE,
    )
    SwitchRow(
        text = stringResource(R.string.editor_under_lines),
        checked = fill.underLines,
        onChange = actions.onUnderLinesChange,
        tag = EditorTestTags.UNDER_LINES,
        supporting = stringResource(R.string.editor_under_lines_hint),
    )
}

/**
 * The 12 colors, "Opacity" (the opacity of the brush) and the tip (design/context/EditorScreen_color-picker_light.md).
 * The color of the brush is chosen: its swatch has the ring; none has before the user chooses a color.
 */
@Composable
private fun ColorSheetBody(brush: BrushSettings, actions: EditorSheetActions) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Each swatch shows 36 dp inside a 48 dp touch target, so two swatches side by side are 12 dp apart as on the
        // design; the row starts 6 dp to the left, so the first swatch lines up with the text below.
        val perRow = ((maxWidth + SwatchInset * 2) / TouchTarget).toInt().coerceAtLeast(1)
        Column(Modifier.offset(x = -SwatchInset).selectableGroup()) {
            EditorPalette.colors.chunked(perRow).forEachIndexed { row, colors ->
                Row {
                    colors.forEachIndexed { column, argb ->
                        val index = row * perRow + column
                        Swatch(index, argb, selected = argb == brush.argb, onClick = { actions.onColorClick(argb) })
                    }
                }
            }
        }
    }
    EditorSlider(
        label = stringResource(R.string.editor_slider_opacity),
        valueText = stringResource(R.string.editor_percent, brush.opacityPercent),
        value = brush.opacityPercent,
        range = ToolLimits.opacities,
        onChange = actions.onOpacityChange,
        tag = EditorTestTags.SLIDER_OPACITY,
    )
    Text(
        text = stringResource(R.string.editor_color_tip),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

/**
 * The four shapes, "Stroke" and "Fill shape" with its line (design/context/EditorScreen_tool-shape_light.md; spec
 * editor, KB-5).
 */
@Composable
private fun ShapeSheetBody(shape: ShapeSettings, actions: EditorSheetActions) {
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        ShapeKind.entries.forEach { kind ->
            ChoiceChip(
                text = stringResource(kind.label),
                selected = kind == shape.kind,
                onClick = { actions.onShapeKindChange(kind) },
                tag = EditorTestTags.shapeKind(kind),
            )
        }
    }
    EditorSlider(
        label = stringResource(R.string.editor_slider_stroke),
        valueText = stringResource(R.string.editor_size_px, shape.strokePx),
        value = shape.strokePx,
        range = ToolLimits.strokes,
        onChange = actions.onShapeStrokeChange,
        tag = EditorTestTags.SLIDER_STROKE,
    )
    SwitchRow(
        text = stringResource(R.string.editor_fill_shape),
        checked = shape.filled,
        onChange = actions.onShapeFilledChange,
        tag = EditorTestTags.FILL_SHAPE,
        supporting = stringResource(R.string.editor_fill_shape_hint),
    )
}

/**
 * The field of the text, the three fonts, "Size" and the five colors (design/context/EditorScreen_tool-text_light.md;
 * spec editor, KB-5). The field takes the focus when the sheet opens, so the keyboard comes up at once; while
 * [keyboardOpen] only the field shows (the sheet above a keyboard would cover most of the canvas otherwise).
 */
@Composable
private fun TextSheetBody(state: EditorUiState.Ready, actions: EditorSheetActions, keyboardOpen: Boolean) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    BasicTextField(
        value = state.draft?.text.orEmpty(),
        onValueChange = actions.onTextChange,
        modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag(EditorTestTags.TEXT_FIELD),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        maxLines = TEXT_FIELD_MAX_LINES,
        decorationBox = { field ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .border(FieldBorder, colors.primary, RoundedCornerShape(FieldCorner))
                    .padding(horizontal = FieldHorizontalPadding, vertical = FieldVerticalPadding),
                verticalArrangement = Arrangement.spacedBy(SupportingGap),
            ) {
                Text(
                    text = stringResource(R.string.editor_text_field),
                    color = colors.primary,
                    style = MaterialTheme.typography.labelSmall,
                )
                field()
            }
        },
    )
    // While the keyboard is open the sheet keeps the field only, so the canvas above it still shows the text typed.
    if (keyboardOpen) return
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        TextFont.entries.forEach { font ->
            ChoiceChip(
                text = stringResource(font.label),
                selected = font == state.text.font,
                onClick = { actions.onTextFontChange(font) },
                tag = EditorTestTags.textFont(font),
            )
        }
    }
    EditorSlider(
        label = stringResource(R.string.editor_slider_size),
        valueText = stringResource(R.string.editor_size_pt, state.text.sizePt),
        value = state.text.sizePt,
        range = ToolLimits.textSizes,
        onChange = actions.onTextSizeChange,
        tag = EditorTestTags.SLIDER_TEXT_SIZE,
    )
    // As on the "Color" sheet: 48 dp touch targets, the first swatch in line with the text above.
    Row(Modifier.offset(x = -SwatchInset).selectableGroup()) {
        TextPalette.colors.forEachIndexed { index, argb ->
            Swatch(
                index = index,
                argb = argb,
                selected = index == state.text.colorIndex,
                onClick = { actions.onTextColorChange(index) },
                tag = EditorTestTags.textColor(index),
                description = stringResource(R.string.editor_text_color, index + 1),
            )
        }
    }
}

/** "Done" of the "Text" sheet, in primary as the design draws it; its color is set here, not left to the button. */
@Composable
private fun DoneButton(onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = TouchTarget).testTag(EditorTestTags.TEXT_DONE),
        shape = RoundedCornerShape(DoneCorner),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
        contentPadding = PaddingValues(start = DoneStartPadding, end = Spacing.lg),
    ) {
        Text(text = stringResource(R.string.editor_text_done), style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * A choice of a row (a shape, a font): a 28 dp chip, in primaryContainer when chosen. Its touch area reaches 48 dp
 * high, as Compose widens a small target; the row keeps the design's height.
 */
@Composable
private fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, tag: String) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .height(ChipHeight)
            .clip(RoundedCornerShape(ChipCorner))
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = ChipHorizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) colors.onPrimaryContainer else colors.onSurface,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}

/**
 * A color of the palette: a 32 dp disc with a thin outline, or, chosen, a 28 dp disc in a 36 dp ring. [tag] and
 * [description] are those of the "Color" sheet unless told otherwise.
 */
@Composable
private fun Swatch(
    index: Int,
    argb: Int,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String = EditorTestTags.swatch(index),
    description: String = stringResource(R.string.editor_swatch, index + 1),
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(TouchTarget)
            .testTag(tag)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(Modifier.size(SwatchSize).border(SwatchRingWidth, colors.onSurface, CircleShape))
        }
        Box(
            Modifier
                .size(if (selected) SwatchChosenDisc else SwatchDisc)
                .clip(CircleShape)
                .background(Color(argb))
                .border(SwatchOutlineWidth, colors.outlineVariant, CircleShape),
        )
    }
}

/**
 * The menu of "more", beside the toolbar (design/context/EditorScreen_more-menu_light.md): a card 296 dp wide with
 * six rows. "Ruler" and "Symmetry" have a switch; "Sound" opens its sheet (plan T-032), "Import" the photo picker
 * (plan T-036), "Replay tour" the tour (plan T-038). The card scrolls when it is higher than the room it is given.
 */
@Composable
internal fun MoreMenu(state: EditorUiState.Ready, actions: EditorSheetActions, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .width(MenuWidth)
            .testTag(EditorTestTags.MORE_MENU)
            .clip(RoundedCornerShape(MenuCorner))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .verticalScroll(rememberScrollState())
            .padding(vertical = Spacing.sm),
    ) {
        MenuRow(
            icon = R.drawable.ic_editor_colorize,
            title = stringResource(R.string.editor_eyedropper),
            subtitle = stringResource(R.string.editor_eyedropper_hint),
            tag = EditorTestTags.EYEDROPPER,
            onClick = actions.onEyedropperClick,
        )
        MenuRow(
            icon = R.drawable.ic_editor_straighten,
            title = stringResource(R.string.editor_ruler),
            subtitle = stringResource(R.string.editor_ruler_hint),
            tag = EditorTestTags.RULER,
            checked = state.ruler != null,
            onToggle = actions.onRulerToggle,
        )
        MenuRow(
            icon = R.drawable.ic_editor_flip,
            title = stringResource(R.string.editor_symmetry),
            subtitle = stringResource(R.string.editor_symmetry_hint),
            tag = EditorTestTags.SYMMETRY,
            checked = state.symmetry,
            onToggle = actions.onSymmetryToggle,
        )
        MenuRow(
            icon = R.drawable.ic_editor_add_photo_alternate,
            title = stringResource(R.string.editor_import),
            subtitle = stringResource(R.string.editor_import_hint),
            tag = EditorTestTags.IMPORT,
            onClick = actions.onImportClick,
        )
        MenuRow(
            icon = R.drawable.ic_editor_music_note,
            title = stringResource(R.string.editor_sound),
            subtitle = stringResource(R.string.editor_sound_hint),
            tag = EditorTestTags.SOUND,
            onClick = actions.onSoundOpen,
        )
        MenuRow(
            icon = R.drawable.ic_editor_replay,
            title = stringResource(R.string.editor_replay_tour),
            subtitle = stringResource(R.string.editor_replay_tour_hint),
            tag = EditorTestTags.REPLAY_TOUR,
            onClick = actions.onReplayTour,
        )
    }
}

/**
 * One row of the menu of "more": its icon, its name and a line about it. With [checked] the row is a switch that
 * reports to [onToggle]; without, a button that calls [onClick].
 */
@Composable
private fun MenuRow(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit = {},
    checked: Boolean? = null,
    onToggle: (Boolean) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MenuRowHeight)
            .testTag(tag)
            .clip(RoundedCornerShape(MenuRowCorner))
            .background(colors.surfaceContainer)
            .then(
                if (checked != null) {
                    Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onToggle)
                } else {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                },
            )
            .padding(horizontal = HeaderEndPadding, vertical = MenuRowVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(SwitchGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(TileIconSize),
            tint = colors.secondary,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SupportingGap)) {
            Text(text = title, color = colors.onSurface, style = MaterialTheme.typography.titleSmall)
            Text(text = subtitle, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (checked != null) Switch(checked = checked, onCheckedChange = null)
    }
}
