package com.vgl.draw.animation.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vgl.draw.animation.core.ads.PrivacyOptionsButton
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.project.model.ProjectId
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests (Roborazzi). Images named like a design image (docs/features/projects/design/screens/) use the
 * English texts of the design and the four projects of its text table, with fake ads where the design has them
 * ([FakeProjectsAdSlots], plan T-010; tests have no ads controller), and no navigation bar (it belongs to :app, which
 * has its own AppNavigationBar images).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class ProjectsScreenScreenshotTest {
    private val empty = ProjectsUiState.Empty(showLessonButton = true, showSettingsButton = true)

    @Test
    fun empty_light() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_empty_light.png") {
            Screen(empty, darkTheme = false, adSlots = FakeProjectsAdSlots())
        }
    }

    @Test
    fun empty_dark() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_empty_dark.png") {
            Screen(empty, darkTheme = true, adSlots = FakeProjectsAdSlots())
        }
    }

    @Test
    fun list_light() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_list_light.png") {
            Screen(
                ProjectsUiState.List(designCards(), showSettingsButton = true),
                darkTheme = false,
                adSlots = FakeProjectsAdSlots(),
            )
        }
    }

    @Test
    fun list_dark() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_list_dark.png") {
            Screen(
                ProjectsUiState.List(designCards(), showSettingsButton = true),
                darkTheme = true,
                adSlots = FakeProjectsAdSlots(),
            )
        }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun empty_small() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_empty_small.png") {
            Screen(empty, darkTheme = false, adSlots = FakeProjectsAdSlots())
        }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun list_small() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_list_small.png") {
            Screen(
                ProjectsUiState.List(eightCards(), showSettingsButton = true),
                darkTheme = false,
                adSlots = FakeProjectsAdSlots(),
            )
        }
    }

    /** No design frame has a grid ad: 8 projects, opened at the ad (item 8: button, header, projects 1 to 6). */
    @Test
    fun listGridAd_light() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_listGridAd_light.png") {
            Screen(
                ProjectsUiState.List(eightCards(), showSettingsButton = true),
                darkTheme = false,
                adSlots = FakeProjectsAdSlots(),
                firstVisibleItem = GRID_AD_ITEM,
            )
        }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun listGridAd_small() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_listGridAd_small.png") {
            Screen(
                ProjectsUiState.List(eightCards(), showSettingsButton = true),
                darkTheme = false,
                adSlots = FakeProjectsAdSlots(),
                firstVisibleItem = GRID_AD_ITEM,
            )
        }
    }

    @Test
    fun list_unreadable() {
        val cards = designCards().toMutableList().apply {
            add(1, unreadableCard(9, name = "Old backup"))
            add(3, unreadableCard(10, name = null))
        }
        captureRoboImage("src/test/screenshots/ProjectsScreen_list_unreadable.png") {
            Screen(ProjectsUiState.List(cards, showSettingsButton = true), darkTheme = false)
        }
    }

    /** Settings flag off where the privacy options entry is required (plan T-056): the button replaces settings. */
    @Test
    fun privacy_light() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_privacy_light.png") {
            Screen(
                ProjectsUiState.List(designCards(), showSettingsButton = false),
                darkTheme = false,
                adSlots = FakeProjectsAdSlots(),
                privacyOptionsButton = { FakePrivacyButton(modifier = it) },
            )
        }
    }

    @Test
    fun privacy_dark() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_privacy_dark.png") {
            Screen(
                ProjectsUiState.List(designCards(), showSettingsButton = false),
                darkTheme = true,
                adSlots = FakeProjectsAdSlots(),
                privacyOptionsButton = { FakePrivacyButton(modifier = it) },
            )
        }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun privacy_small() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_privacy_small.png") {
            Screen(
                ProjectsUiState.List(eightCards(), showSettingsButton = false),
                darkTheme = false,
                adSlots = FakeProjectsAdSlots(),
                privacyOptionsButton = { FakePrivacyButton(modifier = it) },
            )
        }
    }

    /** Settings flag off where the privacy options entry is not required: the slot draws nothing. */
    @Test
    fun noSettings_light() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_noSettings_light.png") {
            Screen(
                ProjectsUiState.List(designCards(), showSettingsButton = false),
                darkTheme = false,
                adSlots = FakeProjectsAdSlots(),
                privacyOptionsButton = {},
            )
        }
    }

    /**
     * Unfolded phone (plan T-014): the design's six projects (the four of [designCards], "Rain loop" and "Jump"), in
     * the box that stands for the navigation rail of :app ([railSpace]).
     */
    @Test
    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
    fun list_light_unfolded() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_list_light_unfolded.png") {
            Screen(
                ProjectsUiState.List(sixDesignCards(), showSettingsButton = true),
                darkTheme = false,
                adSlots = FakeProjectsAdSlots(),
                railSpace = true,
            )
        }
    }

    @Test
    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
    fun list_dark_unfolded() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_list_dark_unfolded.png") {
            Screen(
                ProjectsUiState.List(sixDesignCards(), showSettingsButton = true),
                darkTheme = true,
                adSlots = FakeProjectsAdSlots(),
                railSpace = true,
            )
        }
    }

    /** 8 projects on three columns: the grid ad after the sixth. */
    @Test
    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
    fun listGridAd_unfolded() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_listGridAd_unfolded.png") {
            Screen(
                ProjectsUiState.List(eightCards(), showSettingsButton = true),
                darkTheme = false,
                adSlots = FakeProjectsAdSlots(),
                railSpace = true,
            )
        }
    }

    private fun sixDesignCards(): List<ProjectCardUi> = designCards() + listOf(
        readableCard(5, "Rain loop", frames = 32, fps = 12),
        readableCard(6, "Jump", frames = 20, fps = 12),
    )

    private fun eightCards(): List<ProjectCardUi> = designCards() + listOf(
        readableCard(5, "A very long project name that never fits on one card", frames = 120, fps = 24),
        readableCard(6, "Run cycle", frames = 12, fps = 12),
        readableCard(7, "Flip book", frames = 30, fps = 15),
        readableCard(8, "Title card", frames = 1, fps = 6),
    )

    @Composable
    private fun Screen(
        uiState: ProjectsUiState,
        darkTheme: Boolean,
        adSlots: ProjectsAdSlots = DefaultProjectsAdSlots,
        firstVisibleItem: Int = 0,
        privacyOptionsButton: @Composable (Modifier) -> Unit = { PrivacyOptionsButton(it) },
        railSpace: Boolean = false,
    ) {
        val cards = (uiState as? ProjectsUiState.List)?.cards.orEmpty()
        // Every id gets an image, also unreadable ones: the screen must not draw it for them.
        val thumbnails: Map<ProjectId, ImageBitmap?> = remember { cards.associate { it.id to fakeThumbnail() } }
        AppTheme(darkTheme = darkTheme) {
            val screen = @Composable {
                ProjectsScreen(
                    uiState = uiState,
                    thumbnails = thumbnails,
                    snackbarHostState = remember { SnackbarHostState() },
                    onNewProject = {},
                    onProjectClick = {},
                    onOpenLessons = {},
                    onOpenSettings = {},
                    onImport = {},
                    gridState = rememberLazyGridState(initialFirstVisibleItemIndex = firstVisibleItem),
                    adSlots = adSlots,
                    privacyOptionsButton = privacyOptionsButton,
                )
            }
            if (railSpace) {
                // The navigation rail's 96 dp on its colour (the rail itself has AppNavigationRail images in :app).
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(start = 96.dp),
                ) { screen() }
            } else {
                screen()
            }
        }
    }

    /** A 16:9 thumbnail like the design's: white paper, a ground line and a ball (context/ProjectsScreen_list_*). */
    private fun fakeThumbnail(): ImageBitmap {
        val image = ImageBitmap(336, 188)
        val canvas = Canvas(image)
        canvas.drawRect(Rect(0f, 0f, 336f, 188f), Paint().apply { color = Color.White })
        canvas.drawRect(Rect(34f, 146f, 302f, 150f), Paint().apply { color = Color(0xFF1A1C22) })
        canvas.drawCircle(Offset(205f, 127f), 21f, Paint().apply { color = Color(0xFF2F6FE0) })
        return image
    }

    private companion object {
        const val GRID_AD_ITEM = 8
    }
}
