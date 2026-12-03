package com.vgl.draw.animation.feature.projects

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests of the restore dialogs (Roborazzi), named like the design images `ProjectsScreen_restoring_*` and
 * `ProjectsScreen_restore-error_*`: the list of the design's four projects with the real dialog window over it. With
 * more than one window, the lambda capture draws every window (plan T-013, section 4.1), so the dim behind the
 * dialog is the system's. Fake ads ([FakeProjectsAdSlots]): tests have no ads controller.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class RestoreScreenshotTest {
    private val restoring = RestoreUi.Restoring("Walk cycle", 1, 72, 120, true)
    private val error = RestoreUi.Error(RestoreErrorKind.NOT_A_BACKUP, RestoreSource.PROJECTS)

    @Test
    fun restoring_light() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_restoring_light.png") {
            Screen(restoring, darkTheme = false)
        }
    }

    @Test
    fun restoring_dark() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_restoring_dark.png") {
            Screen(restoring, darkTheme = true)
        }
    }

    @Test
    fun restoreError_light() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_restore-error_light.png") {
            Screen(error, darkTheme = false)
        }
    }

    @Test
    fun restoreError_dark() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_restore-error_dark.png") {
            Screen(error, darkTheme = true)
        }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun restoring_small() {
        captureRoboImage("src/test/screenshots/ProjectsScreen_restoring_small.png") {
            Screen(restoring.copy(projectName = "W".repeat(40)), darkTheme = false)
        }
    }

    @Composable
    private fun Screen(restoreState: RestoreUi, darkTheme: Boolean) {
        AppTheme(darkTheme = darkTheme) {
            ProjectsScreen(
                uiState = ProjectsUiState.List(designCards(), showSettingsButton = true),
                thumbnails = remember { designCards().associate { it.id to fakeThumbnail() } },
                snackbarHostState = remember { SnackbarHostState() },
                onNewProject = {},
                onProjectClick = {},
                onOpenLessons = {},
                onOpenSettings = {},
                onImport = {},
                adSlots = FakeProjectsAdSlots(),
                restoreState = restoreState,
            )
        }
    }

    /** The thumbnail of ProjectsScreenScreenshotTest: white paper, a ground line and a ball. */
    private fun fakeThumbnail(): ImageBitmap {
        val image = ImageBitmap(336, 188)
        val canvas = Canvas(image)
        canvas.drawRect(Rect(0f, 0f, 336f, 188f), Paint().apply { color = Color.White })
        canvas.drawRect(Rect(34f, 146f, 302f, 150f), Paint().apply { color = Color(0xFF1A1C22) })
        canvas.drawCircle(Offset(205f, 127f), 21f, Paint().apply { color = Color(0xFF2F6FE0) })
        return image
    }
}
