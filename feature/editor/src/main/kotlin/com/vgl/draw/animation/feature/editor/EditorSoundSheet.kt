package com.vgl.draw.animation.feature.editor

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.model.SoundType
import com.vgl.draw.animation.feature.editor.drawing.SoundPlacement

private val SoundRowHeight = 58.dp
private val SoundRowCorner = 14.dp
private val SoundRowVerticalPadding = 10.dp
private val SoundRowHorizontalPadding = 12.dp
private val SoundRowGap = 12.dp
private val SoundIconSize = 24.dp
private val SoundTextGap = 2.dp
private val WaveBarWidth = 3.dp
private val WaveBarGap = 2.dp
private val WaveBarCorner = 2.dp
private val WaveHeight = 20.dp
private val ButtonHeight = 48.dp
private val ButtonCorner = 14.dp
private val ButtonIconSize = 20.dp
private val CardCorner = 14.dp
private val CardPadding = 12.dp
private val SettingsCorner = 14.dp
private val SettingsPadding = PaddingValues(start = 20.dp, top = 12.dp, end = 24.dp, bottom = 12.dp)
private const val DISABLED_ALPHA = 0.38f

/** The bars of the static waveform of the design, in dp: decoration, not read from the sound. */
private val WaveBars = listOf(6, 14, 10, 20, 8, 16, 12, 6, 18, 10)

/**
 * The body of the "Sound" sheet (design/context/EditorScreen_sound_light.md; spec editor, KB-13): the sounds of the
 * project in the order they were added, the line of the recording while one runs, the card that leads to the settings
 * once the microphone was refused for good, and "Music", "Record" ("Stop" while recording) and "Effects". The whole
 * body scrolls with the sheet when it is higher than the room it has.
 */
@Composable
internal fun SoundSheetBody(state: EditorUiState.Ready, actions: EditorSheetActions) {
    state.project.sounds.forEachIndexed { index, sound -> SoundRow(state.project, sound, index) }
    state.recording?.let { recording ->
        KeepScreenOn()
        Text(
            text = stringResource(R.string.editor_sound_recording, SoundPlacement.clock(recording.elapsedMillis)),
            modifier = Modifier.testTag(EditorTestTags.SOUND_TIMER),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelLarge,
        )
    }
    if (state.showMicSettings) MicSettingsCard(actions.onOpenMicSettings)
    val nextName = stringResource(
        R.string.editor_sound_voice_name,
        SoundPlacement.nextVoiceNumber(state.project.sounds),
    )
    val recording = state.recording != null
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SoundButton(
            icon = R.drawable.ic_editor_library_music,
            label = stringResource(R.string.editor_sound_music),
            tag = EditorTestTags.SOUND_MUSIC,
            enabled = !recording && !state.soundBusy,
            onClick = actions.onMusicClick,
        )
        SoundButton(
            icon = if (recording) R.drawable.ic_editor_stop else R.drawable.ic_editor_mic,
            label = stringResource(if (recording) R.string.editor_sound_stop else R.string.editor_sound_record),
            tag = EditorTestTags.SOUND_RECORD,
            enabled = !state.soundBusy,
            onClick = { if (recording) actions.onStopRecording() else actions.onRecordClick(nextName) },
        )
        SoundButton(
            icon = R.drawable.ic_editor_graphic_eq,
            label = stringResource(R.string.editor_sound_effects),
            tag = EditorTestTags.SOUND_EFFECTS,
            enabled = true,
            onClick = actions.onEffectsClick,
        )
    }
}

/**
 * Keeps the screen on while in the composition: a screen that turns itself off stops the activity, which would end a
 * recording long before its limit. Needs no permission.
 */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** One sound: its icon, its name over where it sits, and the static waveform. */
@Composable
private fun SoundRow(project: Project, sound: SoundClip, index: Int) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SoundRowHeight)
            .testTag(EditorTestTags.soundRow(index))
            .clip(RoundedCornerShape(SoundRowCorner))
            .background(colors.surfaceContainer)
            .padding(horizontal = SoundRowHorizontalPadding, vertical = SoundRowVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(SoundRowGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(sound.type.icon),
            contentDescription = null,
            modifier = Modifier.size(SoundIconSize),
            tint = colors.secondary,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SoundTextGap)) {
            Text(
                text = sound.title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = placement(project, sound),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Waveform()
    }
}

/** "Music · from 0:00 · 4.0 s", "Recorded · frames 8 to 20" or "Sound effect · frame 12": where [sound] sits. */
@Composable
private fun placement(project: Project, sound: SoundClip): String {
    val start = project.frames.indexOfFirst { it.id == sound.startFrameId }.coerceAtLeast(0)
    return when (sound.type) {
        SoundType.MUSIC -> stringResource(
            R.string.editor_sound_row_music,
            SoundPlacement.clock(SoundPlacement.startMillis(project.frames, start, project.frameRate)),
            SoundPlacement.seconds(sound.durationMillis),
        )
        SoundType.VOICE -> {
            val last = SoundPlacement.lastFrameIndex(project.frames, start, sound.durationMillis, project.frameRate)
            if (last == start) {
                stringResource(R.string.editor_sound_row_voice_one, start + 1)
            } else {
                stringResource(R.string.editor_sound_row_voice, start + 1, last + 1)
            }
        }
        SoundType.EFFECT -> stringResource(R.string.editor_sound_row_effect, start + 1)
    }
}

private val SoundType.icon: Int
    @DrawableRes get() = when (this) {
        SoundType.MUSIC -> R.drawable.ic_editor_music_note
        SoundType.VOICE -> R.drawable.ic_editor_mic
        SoundType.EFFECT -> R.drawable.ic_editor_graphic_eq
    }

/** The ten bars of the design, 3 dp wide, 2 dp apart, centered on a 20 dp line. */
@Composable
private fun Waveform() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val width = WaveBarWidth * WaveBars.size + WaveBarGap * (WaveBars.size - 1)
    Canvas(Modifier.size(width, WaveHeight)) {
        val bar = WaveBarWidth.toPx()
        val step = bar + WaveBarGap.toPx()
        val corner = CornerRadius(WaveBarCorner.toPx())
        WaveBars.forEachIndexed { index, heightDp ->
            val height = heightDp.dp.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(index * step, (size.height - height) / 2f),
                size = Size(bar, height),
                cornerRadius = corner,
            )
        }
    }
}

/** A button of the bottom row (design "Add sound"): its icon and its name, 48 dp high, a third of the row. */
@Composable
private fun RowScope.SoundButton(
    @DrawableRes icon: Int,
    label: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = ButtonHeight)
            .testTag(tag)
            // Before the background: a button turned off fades whole, not only its icon and name.
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clip(RoundedCornerShape(ButtonCorner))
            .background(colors.surfaceContainerHigh)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(ButtonIconSize),
            tint = colors.onSurface,
        )
        Spacer(Modifier.width(Spacing.sm))
        // Two lines when a third of the row is too narrow (large text, Vietnamese "Hiệu ứng"): never cut.
        Text(
            text = label,
            color = colors.onSurface,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

/**
 * The microphone was refused for good: a short line on why, and "Open settings" (spec editor, KB-13, question 13).
 * The colors of the invite card of the "Brush" sheet; the button has its colors set, as a button on a colored card
 * would not take them from the card.
 */
@Composable
private fun MicSettingsCard(onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(EditorTestTags.MIC_SETTINGS_CARD)
            .clip(RoundedCornerShape(CardCorner))
            .background(colors.primaryContainer)
            .padding(CardPadding),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(SoundRowGap), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_editor_mic),
                contentDescription = null,
                modifier = Modifier.size(SoundIconSize),
                tint = colors.onPrimaryContainer,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SoundTextGap)) {
                Text(
                    text = stringResource(R.string.editor_mic_blocked_title),
                    color = colors.onPrimaryContainer,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.editor_mic_blocked_body),
                    color = colors.onPrimaryContainer,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Button(
            onClick = onOpen,
            modifier = Modifier
                .align(Alignment.End)
                .heightIn(min = ButtonHeight)
                .testTag(EditorTestTags.MIC_SETTINGS_OPEN),
            shape = RoundedCornerShape(SettingsCorner),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
            contentPadding = SettingsPadding,
        ) {
            Text(text = stringResource(R.string.editor_mic_open_settings), style = MaterialTheme.typography.labelLarge)
        }
    }
}
