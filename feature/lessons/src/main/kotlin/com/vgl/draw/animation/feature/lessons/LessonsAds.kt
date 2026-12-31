package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.ads.AdPlacement

/** The ads of the lesson list (plan T-051). Empty for now: the tests come first. */
interface LessonsAdSlots {
    @Composable
    fun BottomBar(content: @Composable (PaddingValues) -> Unit)

    @Composable
    fun rememberGridAds(): LessonsGridAds
}

interface LessonsGridAds {
    fun positions(cardCount: Int): List<Int>

    @Composable
    fun Cell(modifier: Modifier)
}

object DefaultLessonsAdSlots : LessonsAdSlots {
    @Composable
    override fun BottomBar(content: @Composable (PaddingValues) -> Unit) = content(PaddingValues())

    @Composable
    override fun rememberGridAds(): LessonsGridAds = NoGridAds
}

private object NoGridAds : LessonsGridAds {
    override fun positions(cardCount: Int): List<Int> = emptyList()

    @Composable
    override fun Cell(modifier: Modifier) = Unit
}

internal val LESSONS_GRID_AD_HEIGHT = 0.dp

fun lessonsInContentAds(): List<AdPlacement> = emptyList()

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

@Suppress("UNUSED_PARAMETER")
internal fun lessonsGridEntries(sections: List<LessonSectionUi>, adPositions: List<Int>): List<LessonsGridEntry> =
    emptyList()
