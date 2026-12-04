package com.vgl.draw.animation.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.R
import com.vgl.draw.animation.feature.lessons.navigation.LessonsDestination
import com.vgl.draw.animation.feature.projects.navigation.ProjectsDestination

/** The top-level tabs of the app shell (design projects, BottomNav). */
enum class TopLevelTab { Projects, Lessons }

/** Tag of the bottom navigation bar, for tests and scenario files. */
const val APP_NAVIGATION_BAR_TAG = "app_navigation_bar"

/**
 * The bottom navigation bar shared by the top-level screens: Projects and Lessons. It adds the system navigation bar
 * inset itself, so the content above it must not add that inset again.
 */
@Composable
fun AppNavigationBar(selected: TopLevelTab, onSelect: (TopLevelTab) -> Unit, modifier: Modifier = Modifier) {
    val colors = NavigationBarItemDefaults.colors(
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.onSurface,
        unselectedIconColor = MaterialTheme.colorScheme.onSurface,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    NavigationBar(
        modifier = modifier.testTag(APP_NAVIGATION_BAR_TAG),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        TopLevelTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = { Icon(painter = painterResource(tab.icon), contentDescription = null) },
                label = { Text(text = stringResource(tab.label), style = MaterialTheme.typography.labelMedium) },
                colors = colors,
            )
        }
    }
}

/** Tag of the navigation rail, for tests and scenario files. */
const val APP_NAVIGATION_RAIL_TAG = "app_navigation_rail"

// Numbers of design/context/ProjectsScreen_list_*_unfolded.md (NavRail).
private val RailItemWidth = 96.dp
private val RailItemMinHeight = 72.dp
private val RailDot = 16.dp
private val RailDotTop = 20.dp

/**
 * The navigation rail of a wide window ([com.vgl.draw.animation.feature.projects.isWideWindow], plan T-014): the
 * same tabs, icons, texts and colours as [AppNavigationBar], with the wordmark's dot on top. It adds the top, bottom
 * and start safe drawing insets itself, so the content beside it must not add the start inset again.
 */
@Composable
fun AppNavigationRail(selected: TopLevelTab, onSelect: (TopLevelTab) -> Unit, modifier: Modifier = Modifier) {
    val colors = NavigationRailItemDefaults.colors(
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.onSurface,
        unselectedIconColor = MaterialTheme.colorScheme.onSurface,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    NavigationRail(
        modifier = modifier.testTag(APP_NAVIGATION_RAIL_TAG),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        header = {
            Box(
                Modifier
                    .padding(top = RailDotTop)
                    .size(RailDot)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
        },
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
    ) {
        TopLevelTab.entries.forEach { tab ->
            NavigationRailItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = { Icon(painter = painterResource(tab.icon), contentDescription = null) },
                label = { Text(text = stringResource(tab.label), style = MaterialTheme.typography.labelMedium) },
                colors = colors,
                modifier = Modifier.width(RailItemWidth).heightIn(min = RailItemMinHeight),
            )
        }
    }
}

private val TopLevelTab.icon: Int
    get() = when (this) {
        TopLevelTab.Projects -> R.drawable.ic_nav_projects
        TopLevelTab.Lessons -> R.drawable.ic_nav_lessons
    }

private val TopLevelTab.label: Int
    get() = when (this) {
        TopLevelTab.Projects -> R.string.app_nav_projects
        TopLevelTab.Lessons -> R.string.app_nav_lessons
    }

/** Whether [route] is the Lessons screen, the second top-level screen. */
internal fun isLessonsRoute(route: String?): Boolean = route != null && route == LessonsDestination::class.qualifiedName

/**
 * Whether the bottom bar shows on [route]: only on a top-level screen. On the project list, only with the Lessons flag
 * on: the bar has two tabs; without Lessons one would be left, so the whole bar hides (spec projects, KB-1). On the
 * Lessons screen always, also when the flag goes off while the user is there, so the way out stays until they leave
 * (spec lessons, KB-10; plan T-050).
 */
internal fun showsNavigationBar(route: String?, lessonsEnabled: Boolean): Boolean =
    isLessonsRoute(route) || (lessonsEnabled && route != null && route == ProjectsDestination::class.qualifiedName)
