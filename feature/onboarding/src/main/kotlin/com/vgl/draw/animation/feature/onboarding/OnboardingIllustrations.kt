package com.vgl.draw.animation.feature.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import com.vgl.draw.animation.core.designsystem.theme.AppTheme

/** Size of the illustration frame in the design, in dp; every number below is a dp of that frame. */
internal const val ILLUSTRATION_DESIGN_WIDTH = 300f
internal const val ILLUSTRATION_DESIGN_HEIGHT = 190f

private const val FRAME_CORNER = 20f
private const val PAPER_CORNER = 8f
private const val DOT_SIZE = 30f
private const val RING_STROKE = 3f
private const val ONION_ALPHA = 0.6f
private const val BAR_WIDTH = 6f
private const val BAR_CORNER = 3f

/** Left edge, top edge and height of each bar of the sound wave on page 3. */
private val SoundBars = listOf(
    Triple(180f, 90f, 10f),
    Triple(188f, 80f, 30f),
    Triple(198f, 85f, 20f),
    Triple(206f, 73f, 44f),
    Triple(216f, 87f, 16f),
    Triple(224f, 77f, 36f),
    Triple(234f, 83f, 24f),
    Triple(242f, 89f, 12f),
    Triple(252f, 75f, 40f),
    Triple(260f, 86f, 18f),
    Triple(270f, 81f, 28f),
    Triple(278f, 88f, 14f),
)

/**
 * The drawing of one page, after the numbers of docs/features/onboarding/design/context/. It is drawn in the app,
 * not downloaded (spec onboarding, section 7), and scales with the height it is given: the design frame is
 * [ILLUSTRATION_DESIGN_WIDTH] x [ILLUSTRATION_DESIGN_HEIGHT] dp. The paper keeps the canvas color of the app, light
 * in both themes.
 */
@Composable
internal fun OnboardingIllustration(kind: OnboardingIllustrationKind, modifier: Modifier = Modifier) {
    val frame = MaterialTheme.colorScheme.surfaceContainer
    val paper = AppTheme.colors.canvas
    val ink = AppTheme.colors.onCanvas
    val onionPrevious = AppTheme.colors.onionPrevious
    val onionNext = AppTheme.colors.onionNext
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val cloudDone = painterResource(R.drawable.ic_cloud_done)
    val save = painterResource(R.drawable.ic_save)
    Canvas(modifier) {
        // One dp of the design frame, in pixels of this canvas.
        val unit = size.height / ILLUSTRATION_DESIGN_HEIGHT
        drawRoundRect(color = frame, cornerRadius = CornerRadius(FRAME_CORNER * unit))
        when (kind) {
            OnboardingIllustrationKind.Frames -> {
                paper(paper, unit, x = 40f, y = 30f, width = 70f, height = 124f, alpha = 0.5f)
                paper(paper, unit, x = 114f, y = 30f, width = 70f, height = 124f, alpha = 0.75f)
                paper(paper, unit, x = 190f, y = 30f, width = 70f, height = 124f)
                dot(secondary, unit, x = 60f, y = 60f)
                dot(secondary, unit, x = 134f, y = 90f)
                dot(secondary, unit, x = 210f, y = 120f)
            }

            OnboardingIllustrationKind.OnionSkin -> {
                paper(paper, unit, x = 80f, y = 20f, width = 140f, height = 150f)
                ring(onionNext.copy(alpha = ONION_ALPHA), unit, x = 134f, y = 50f)
                ring(ink, unit, x = 134f, y = 85f)
                ring(onionPrevious.copy(alpha = ONION_ALPHA), unit, x = 134f, y = 120f)
            }

            OnboardingIllustrationKind.SoundAndVideo -> {
                paper(paper, unit, x = 40f, y = 35f, width = 120f, height = 120f)
                dot(secondary, unit, x = 84f, y = 85f)
                for ((x, y, height) in SoundBars) {
                    drawRoundRect(
                        color = primary,
                        topLeft = Offset(x * unit, y * unit),
                        size = Size(BAR_WIDTH * unit, height * unit),
                        cornerRadius = CornerRadius(BAR_CORNER * unit),
                    )
                }
            }

            OnboardingIllustrationKind.SavedWork -> {
                paper(paper, unit, x = 70f, y = 30f, width = 160f, height = 110f)
                icon(cloudDone, primary, unit, x = 126f, y = 60f, side = 48f)
                icon(save, onSurfaceVariant, unit, x = 136f, y = 150f, side = 28f)
            }
        }
    }
}

private fun DrawScope.paper(
    color: Color,
    unit: Float,
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    alpha: Float = 1f,
) {
    drawRoundRect(
        color = color,
        topLeft = Offset(x * unit, y * unit),
        size = Size(width * unit, height * unit),
        cornerRadius = CornerRadius(PAPER_CORNER * unit),
        alpha = alpha,
    )
}

private fun DrawScope.dot(color: Color, unit: Float, x: Float, y: Float) {
    val radius = DOT_SIZE / 2f
    drawCircle(color = color, radius = radius * unit, center = Offset((x + radius) * unit, (y + radius) * unit))
}

/** A circle outline whose stroke lies inside the [DOT_SIZE] square, as the design draws it. */
private fun DrawScope.ring(color: Color, unit: Float, x: Float, y: Float) {
    val radius = DOT_SIZE / 2f
    drawCircle(
        color = color,
        radius = (radius - RING_STROKE / 2f) * unit,
        center = Offset((x + radius) * unit, (y + radius) * unit),
        style = Stroke(width = RING_STROKE * unit),
    )
}

private fun DrawScope.icon(painter: Painter, tint: Color, unit: Float, x: Float, y: Float, side: Float) {
    translate(left = x * unit, top = y * unit) {
        with(painter) { draw(size = Size(side * unit, side * unit), colorFilter = ColorFilter.tint(tint)) }
    }
}
