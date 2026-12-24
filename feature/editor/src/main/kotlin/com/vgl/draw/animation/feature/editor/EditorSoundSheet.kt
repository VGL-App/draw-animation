package com.vgl.draw.animation.feature.editor

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.model.SoundType
import com.vgl.draw.animation.feature.editor.data.BasicEffect
import com.vgl.draw.animation.feature.editor.data.EffectPack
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
private val LockSize = 20.dp
private val CheckingStroke = 2.dp

/**
 * The list of the basic set shows three rows and a half, then scrolls by itself (plan T-033): the sheet stays low
 * enough that "Music" and "Record" are on the screen, the half row says there is more.
 */
private val EffectsListMaxHeight = 232.dp

/** The bars of the static waveform of the design, in dp: decoration, not read from the sound. */
private val WaveBars = listOf(6, 14, 10, 20, 8, 16, 12, 6, 18, 10)

/**
 * The body of the "Sound" sheet (design/context/EditorScreen_sound_light.md; spec editor, KB-13): the sounds of the
 * project in the order they were added, the line of the recording while one runs, the card that leads to the settings
 * once the microphone was refused for good, and "Music", "Record" ("Stop" while recording) and "Effects". The whole
 * body scrolls with the sheet when it is higher than the room it has. After "Effects" the basic set of effects shows
 * in place of the project's sounds (plan T-033). Under the sounds, "Effect packs" (design `sound-locked`, plan T-034);
 * the list of a pack shows in place of the sounds as the basic set does.
 */
@Composable
internal fun SoundSheetBody(state: EditorUiState.Ready, actions: EditorSheetActions, packUnlock: SoundPackUnlock) {
    val effects = state.effects
    if (effects != null) {
        EffectsPanelBody(state, effects, actions, packUnlock)
    } else {
        state.project.sounds.forEachIndexed { index, sound -> SoundRow(state.project, sound, index) }
        EffectPacks(state, actions, packUnlock)
    }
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
 * recording long before its limit, and an animation being watched (plan T-068). Needs no permission.
 */
@Composable
internal fun KeepScreenOn() {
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

/**
 * The basic set of effects in place of the project's sounds (plan T-033, question 1): a line with the button back to
 * the sounds and "Basic effects" (titleSmall, as "Effect packs" of the design `sound-locked`), then the circle while
 * the set loads, its rows once ready, or the line of the error and "Try again".
 */
@Composable
private fun EffectsPanelBody(
    state: EditorUiState.Ready,
    panel: EffectsPanel,
    actions: EditorSheetActions,
    unlock: SoundPackUnlock,
) {
    val colors = MaterialTheme.colorScheme
    val pack = state.openPack
    // A tap in the list of a pack, or its "Try again", goes through the gate of the pack (plan T-034).
    val gate = pack?.let { packGate(it, state, actions, unlock) }
    Column(
        modifier = Modifier.fillMaxWidth().testTag(EditorTestTags.EFFECTS_PANEL),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 48 dp itself, not only a touch area widened around 40 dp: the whole button shows where it can be tapped.
            IconButton(
                onClick = actions.onEffectsBack,
                modifier = Modifier.size(ButtonHeight).testTag(EditorTestTags.EFFECTS_BACK),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_editor_arrow_back),
                    contentDescription = stringResource(R.string.editor_effects_back),
                    tint = colors.onSurface,
                )
            }
            Text(
                text = stringResource(pack?.title ?: R.string.editor_effects_title),
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
            )
        }
        when (panel) {
            EffectsPanel.Loading -> Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = SoundRowHeight),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(Modifier.testTag(EditorTestTags.EFFECTS_LOADING))
            }
            is EffectsPanel.Ready -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = EffectsListMaxHeight)
                    .testTag(EditorTestTags.EFFECTS_LIST)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                panel.effects.forEach { effect ->
                    EffectRow(effect, gate ?: { actions.onEffectPicked(effect.id) })
                }
            }
            EffectsPanel.Failed -> LoadError(
                text = stringResource(R.string.editor_effects_error),
                tag = EditorTestTags.EFFECTS_ERROR,
                retryTag = EditorTestTags.EFFECTS_RETRY,
                onRetry = gate ?: actions.onEffectsRetry,
            )
        }
    }
}

/**
 * A set could not be loaded: one line and "Try again", its colors set as on the card of the settings. The basic set
 * and the packs (plan T-034) say it the same way; [tag] is the line's, [retryTag] the button's.
 */
@Composable
private fun LoadError(
    text: String,
    tag: String,
    retryTag: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = text,
            modifier = Modifier.testTag(tag),
            color = colors.onSurface,
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(
            onClick = onRetry,
            modifier = Modifier.heightIn(min = ButtonHeight).testTag(retryTag),
            shape = RoundedCornerShape(ButtonCorner),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
        ) {
            Text(text = stringResource(R.string.editor_effects_retry), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** One effect of the set: the icon of effects, its name over its length; a tap on the row adds it. */
@Composable
private fun EffectRow(effect: BasicEffect, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SoundRowHeight)
            .testTag(EditorTestTags.effectRow(effect.id))
            .clip(RoundedCornerShape(SoundRowCorner))
            .background(colors.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = SoundRowHorizontalPadding, vertical = SoundRowVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(SoundRowGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_editor_graphic_eq),
            contentDescription = null,
            modifier = Modifier.size(SoundIconSize),
            tint = colors.secondary,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SoundTextGap)) {
            Text(
                text = effect.title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.editor_effect_length, SoundPlacement.seconds(effect.durationMillis)),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
            )
        }
    }
}

/**
 * What a tap on the way into [pack] does (plan T-034, section 3.1): null when the packs are open or the placement is
 * off (the caller goes on), [EditorSheetActions.onLockedPackClick] when a tap asks for the ad, and nothing while the
 * gate is not known yet (R-08: never free by guess). Every way into a pack goes through here: its row, an effect of
 * its list and "Try again" of that list, so the end of the 24 hours while the list shows leads to the invite.
 */
internal fun packGate(
    pack: EffectPack,
    state: EditorUiState.Ready,
    actions: EditorSheetActions,
    unlock: SoundPackUnlock,
): (() -> Unit)? = when {
    state.packsUnlocked || unlock.adRequired == false -> null
    unlock.adRequired == true -> {
        { actions.onLockedPackClick(pack) }
    }
    else -> {
        {}
    }
}

/**
 * "Effect packs" under the project's sounds (design/context/EditorScreen_sound-locked_light.md): the two packs, a lock
 * on each while a tap asks for the ad, and under them the invite or the line of the error of the latest tap. While
 * recording or copying a sound the rows fade and take no tap (plan T-034, question 10): an ad would stop the
 * recording. The card and the line come into sight by themselves: on a low screen they open under its edge.
 */
@Composable
private fun EffectPacks(state: EditorUiState.Ready, actions: EditorSheetActions, unlock: SoundPackUnlock) {
    val colors = MaterialTheme.colorScheme
    val busy = state.recording != null || state.soundBusy
    val locked = !state.packsUnlocked && unlock.adRequired == true
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = stringResource(R.string.editor_packs_title),
            color = colors.onSurface,
            style = MaterialTheme.typography.titleSmall,
        )
        EffectPack.entries.forEach { pack ->
            PackRow(
                pack = pack,
                locked = locked,
                checking = state.packOffer == PackOffer(pack, PackOfferStep.CHECKING),
                enabled = !busy,
                onClick = packGate(pack, state, actions, unlock) ?: { actions.onPackClick(pack) },
            )
        }
        val offer = state.packOffer
        if (offer != null && locked && !busy) {
            when (offer.step) {
                PackOfferStep.INVITE -> RewardedInvite(
                    title = stringResource(R.string.editor_packs_invite_title),
                    body = stringResource(R.string.editor_packs_invite_body),
                    tag = EditorTestTags.PACKS_INVITE,
                    watchTag = EditorTestTags.PACKS_WATCH,
                    onWatch = unlock.start,
                    modifier = Modifier.comesIntoSight(),
                )
                PackOfferStep.UNAVAILABLE -> LoadError(
                    text = stringResource(R.string.editor_packs_error),
                    tag = EditorTestTags.PACKS_ERROR,
                    retryTag = EditorTestTags.PACKS_RETRY,
                    onRetry = { actions.onLockedPackClick(offer.pack) },
                    modifier = Modifier.comesIntoSight(),
                )
                PackOfferStep.CHECKING -> Unit
            }
        }
    }
}

/**
 * One pack: the icon of music, its name over what it holds, and the lock while [locked]; the small circle in place of
 * the lock while [checking]. Read "Locked" while locked; faded and off unless [enabled].
 */
@Composable
private fun PackRow(pack: EffectPack, locked: Boolean, checking: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val lockedText = stringResource(R.string.editor_brush_locked)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SoundRowHeight)
            .testTag(EditorTestTags.packRow(pack.id))
            // Before the background: a row turned off fades whole, as the buttons of the sheet.
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clip(RoundedCornerShape(SoundRowCorner))
            .background(colors.surfaceContainer)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (locked) Modifier.semantics { stateDescription = lockedText } else Modifier)
            .padding(horizontal = SoundRowHorizontalPadding, vertical = SoundRowVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(SoundRowGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_editor_library_music),
            contentDescription = null,
            modifier = Modifier.size(SoundIconSize),
            tint = colors.onSurfaceVariant,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SoundTextGap)) {
            Text(
                text = stringResource(pack.title),
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(pack.about),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            checking -> CircularProgressIndicator(
                modifier = Modifier.size(LockSize).testTag(EditorTestTags.PACKS_CHECKING),
                color = colors.onSurfaceVariant,
                strokeWidth = CheckingStroke,
            )
            locked -> Icon(
                painter = painterResource(R.drawable.ic_editor_lock),
                contentDescription = null,
                modifier = Modifier.size(LockSize).testTag(EditorTestTags.packLock(pack.id)),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

/** Scrolls the sheet once, when this first shows, so it is wholly on the screen. */
@Composable
private fun Modifier.comesIntoSight(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(requester) { requester.bringIntoView() }
    return bringIntoViewRequester(requester)
}

@get:StringRes
private val EffectPack.title: Int
    get() = when (this) {
        EffectPack.CARTOON -> R.string.editor_pack_cartoon
        EffectPack.AMBIENCE -> R.string.editor_pack_ambience
    }

@get:StringRes
private val EffectPack.about: Int
    get() = when (this) {
        EffectPack.CARTOON -> R.string.editor_pack_cartoon_about
        EffectPack.AMBIENCE -> R.string.editor_pack_ambience_about
    }
