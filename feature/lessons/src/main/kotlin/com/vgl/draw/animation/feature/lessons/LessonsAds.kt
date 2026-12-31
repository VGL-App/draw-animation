package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.BottomAdBarScaffold
import com.vgl.draw.animation.core.ads.InListAds
import com.vgl.draw.animation.core.ads.NativeAdCell
import com.vgl.draw.animation.core.ads.rememberInListAds

/**
 * The ads of the lesson list (lessons spec, section 5; plan T-051). The screen takes them as a parameter, so tests
 * pass fixed ads (they have no ads controller); the app uses [DefaultLessonsAdSlots].
 */
interface LessonsAdSlots {
    /** The bottom bar around the grid; [content] gets the bar's space as bottom padding. */
    @Composable
    fun BottomBar(content: @Composable (PaddingValues) -> Unit)

    /** The grid's ads, remembered outside the grid. */
    @Composable
    fun rememberGridAds(): LessonsGridAds
}

/** The ad cells between the lesson cards. */
interface LessonsGridAds {
    /** Places of the ad cells in the list of [cardCount] cards with the cells already in it; empty while ads are off. */
    fun positions(cardCount: Int): List<Int>

    /** One ad cell, [LESSONS_GRID_AD_HEIGHT] high. */
    @Composable
    fun Cell(modifier: Modifier)
}

/** The real ads, through :core:ads: each placement shows only while its `is_show_<code>` key is on. */
object DefaultLessonsAdSlots : LessonsAdSlots {
    @Composable
    override fun BottomBar(content: @Composable (PaddingValues) -> Unit) {
        BottomAdBarScaffold(AdPlacement.LESSONS_BOTTOM, content = content)
    }

    @Composable
    override fun rememberGridAds(): LessonsGridAds {
        val ads = rememberInListAds(AdPlacement.LESSONS_GRID)
        return remember(ads) { InListLessonsGridAds(ads) }
    }
}

private class InListLessonsGridAds(private val ads: InListAds) : LessonsGridAds {
    override fun positions(cardCount: Int): List<Int> = ads.positions(cardCount)

    @Composable
    override fun Cell(modifier: Modifier) {
        // The cell itself is 0 dp high in its first frame.
        Box(modifier.fillMaxWidth().height(LESSONS_GRID_AD_HEIGHT)) {
            NativeAdCell(AdPlacement.LESSONS_GRID, cardHeight = LESSONS_GRID_AD_HEIGHT)
        }
    }
}

/**
 * Height of an ad cell: keeps the media of the card at 120 dp or more at the default font scale (ads-business-rules,
 * 5.7), as in the projects.
 */
internal val LESSONS_GRID_AD_HEIGHT = 228.dp

/** The in-content placements of the lesson list (MC-13): while one is on, the bottom bar has no floating layer. */
fun lessonsInContentAds(): List<AdPlacement> = listOf(AdPlacement.LESSONS_GRID)

/** One item of the grid. [key] is unique in the grid. */
internal sealed interface LessonsGridEntry {
    val key: String

    data class Header(val section: LessonSectionUi) : LessonsGridEntry {
        override val key = "header_${section.id}"
    }

    data class Card(val card: LessonCardUi) : LessonsGridEntry {
        override val key = "lesson_${card.lessonId}"
    }

    data class Ad(val slot: Int) : LessonsGridEntry {
        override val key = "ad_$slot"
    }
}

/** The items of the grid: the ad cells go by [adPositions], which count cards and ad cells but no headers. */
internal fun lessonsGridEntries(sections: List<LessonSectionUi>, adPositions: List<Int>): List<LessonsGridEntry> =
    buildList {
        val ads = adPositions.toSet()
        var place = 0
        var slot = 0
        sections.forEach { section ->
            add(LessonsGridEntry.Header(section))
            section.cards.forEach { card ->
                add(LessonsGridEntry.Card(card))
                place++
                if (place in ads) {
                    add(LessonsGridEntry.Ad(slot++))
                    place++
                }
            }
        }
    }
