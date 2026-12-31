package com.vgl.draw.animation.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.editor.navigation.EditorDestination
import com.vgl.draw.animation.feature.export.navigation.ExportDestination
import com.vgl.draw.animation.feature.lessons.navigation.LessonDoneDestination
import com.vgl.draw.animation.feature.lessons.navigation.LessonsDestination
import com.vgl.draw.animation.feature.loading.navigation.LoadingDestination
import com.vgl.draw.animation.feature.onboarding.navigation.OnboardingDestination
import com.vgl.draw.animation.feature.projects.navigation.NewProjectDestination
import com.vgl.draw.animation.feature.projects.navigation.ProjectsDestination
import com.vgl.draw.animation.feature.sample.navigation.SampleDestination
import com.vgl.draw.animation.feature.settings.navigation.SettingsDestination
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * How [AppNavHost] wires its destinations, with fake screens passed through [AppScreens]: the real routes call
 * `hiltViewModel()`, which the shell test does not set up. Only tags, texts and the counters of the test are read;
 * the content of each feature screen has its own tests in its module.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class AppNavHostTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var loadingRuns = 0
    private var disabledCalls = 0
    private val projectsOff = mutableStateOf(false)
    private val lessonsEnabled = mutableStateOf(false)
    private var onNewProject: (() -> Unit)? = null
    private var onOpenSettings: (() -> Unit)? = null
    private var onOpenProject: ((ProjectId) -> Unit)? = null
    private var onEditorBack: (() -> Unit)? = null
    private var onEditorExport: ((ProjectId) -> Unit)? = null
    private var onEditorLessonDone: ((String, ProjectId) -> Unit)? = null
    private var onExportClose: (() -> Unit)? = null
    private var onOpenLesson: ((ProjectId) -> Boolean)? = null
    private var onOpenLessons: (() -> Unit)? = null
    private var lessonDoneCallbacks: LessonDoneCallbacks? = null

    /** True: the fake onboarding hands over at once, as the real one does with its flag off or once completed. */
    private val onboardingSkips = mutableStateOf(true)
    private var onboardingFinishes = 0
    private var onOnboardingFinished: (() -> Unit)? = null

    /** What the fake Settings screen got back from `onRestoreFile`, one entry per tap on its restore button. */
    private val restoreResults = mutableListOf<Boolean>()

    /** The restore request the fake list read from its entry's saved state, one entry per composition. */
    private val seenRestoreRequests = mutableListOf<String?>()

    private val fakeScreens = AppScreens(
        loading = { onFinished ->
            composable<LoadingDestination> {
                LaunchedEffect(Unit) {
                    loadingRuns++
                    onFinished()
                }
            }
        },
        onboarding = { callbacks ->
            composable<OnboardingDestination> {
                Box(Modifier.fillMaxSize().testTag(ONBOARDING)) {
                    Box(Modifier.size(48.dp).testTag(FAKE_START).clickable { callbacks.onFinished() })
                }
                onOnboardingFinished = callbacks.onFinished
                if (onboardingSkips.value) {
                    LaunchedEffect(Unit) {
                        onboardingFinishes++
                        callbacks.onFinished()
                    }
                }
            }
        },
        projects = { callbacks ->
            composable<ProjectsDestination> { entry ->
                // What the real list reads through its entry's saved state (key of `restoreBackupInProjects`).
                seenRestoreRequests += entry.savedStateHandle.get<String>(RESTORE_REQUEST_KEY)
                Box(Modifier.fillMaxSize().testTag(PROJECTS)) {
                    Box(Modifier.size(48.dp).testTag(FAKE_NEW).clickable { callbacks.onNewProject() })
                    Box(
                        Modifier.padding(start = 64.dp).size(48.dp).testTag(FAKE_SETTINGS)
                            .clickable { callbacks.onOpenSettings() },
                    )
                    Box(
                        Modifier.padding(start = 128.dp).size(48.dp).testTag(FAKE_OPEN)
                            .clickable { callbacks.onOpenProject(PROJECT_A) },
                    )
                }
                onNewProject = callbacks.onNewProject
                onOpenSettings = callbacks.onOpenSettings
                onOpenProject = callbacks.onOpenProject
                onOpenLessons = callbacks.onOpenLessons
                if (projectsOff.value) {
                    LaunchedEffect(Unit) {
                        disabledCalls++
                        callbacks.onFeatureDisabled()
                    }
                }
            }
        },
        newProject = { callbacks ->
            composable<NewProjectDestination> {
                Box(Modifier.fillMaxSize().testTag(NEW_PROJECT)) {
                    Box(Modifier.size(48.dp).testTag(FAKE_CLOSE).clickable { callbacks.onClose() })
                    Box(
                        Modifier.padding(start = 64.dp).size(48.dp).testTag(FAKE_CREATE)
                            .clickable { callbacks.onOpenProject(PROJECT_B) },
                    )
                }
            }
        },
        editor = { callbacks ->
            composable<EditorDestination> { entry ->
                Box(Modifier.fillMaxSize().testTag(EDITOR)) {
                    // The project the real screen would open.
                    BasicText(entry.toRoute<EditorDestination>().projectId)
                    Box(
                        Modifier.padding(top = 64.dp).size(48.dp).testTag(FAKE_EDITOR_BACK)
                            .clickable { callbacks.onBack() },
                    )
                    Box(
                        Modifier.padding(top = 64.dp, start = 64.dp).size(48.dp).testTag(FAKE_EDITOR_DISABLED)
                            .clickable { callbacks.onDisabled() },
                    )
                    // "Export" of the real screen: the project it draws.
                    Box(
                        Modifier.padding(top = 64.dp, start = 128.dp).size(48.dp).testTag(FAKE_EDITOR_EXPORT)
                            .clickable { callbacks.onExport(ProjectId(entry.toRoute<EditorDestination>().projectId)) },
                    )
                }
                onEditorBack = callbacks.onBack
                onEditorExport = callbacks.onExport
                onEditorLessonDone = callbacks.onLessonDone
            }
        },
        export = { callbacks ->
            composable<ExportDestination> { entry ->
                Box(Modifier.fillMaxSize().testTag(EXPORT)) {
                    // The project the real screen would export.
                    BasicText(EXPORT_OF + entry.toRoute<ExportDestination>().projectId)
                    BasicText(FROM_LESSON + entry.toRoute<ExportDestination>().fromLesson)
                    Box(
                        Modifier.padding(top = 64.dp).size(48.dp).testTag(FAKE_EXPORT_CLOSE)
                            .clickable { callbacks.onClose() },
                    )
                }
                onExportClose = callbacks.onClose
            }
        },
        settings = { callbacks ->
            composable<SettingsDestination> {
                Box(Modifier.fillMaxSize().testTag(SETTINGS)) {
                    Box(Modifier.size(48.dp).testTag(FAKE_SETTINGS_BACK).clickable { callbacks.onBack() })
                    Box(
                        Modifier.padding(start = 64.dp).size(48.dp).testTag(FAKE_SETTINGS_RESTORE)
                            .clickable { restoreResults += callbacks.onRestoreFile(RESTORE_URI) },
                    )
                }
            }
        },
        sample = {
            composable<SampleDestination> { Box(Modifier.fillMaxSize().testTag(SAMPLE)) }
        },
        lessons = { callbacks ->
            composable<LessonsDestination> {
                Box(Modifier.fillMaxSize().testTag(LESSONS)) {
                    Box(Modifier.size(48.dp).testTag(FAKE_LESSON).clickable { callbacks.onComingSoon() })
                }
                onOpenLesson = callbacks.onOpenLesson
            }
        },
        lessonDone = { callbacks ->
            composable<LessonDoneDestination> { entry ->
                val destination = entry.toRoute<LessonDoneDestination>()
                Box(Modifier.fillMaxSize().testTag(LESSON_DONE)) {
                    // The lesson done and the project made in it.
                    BasicText("${destination.lessonId} in ${destination.projectId}")
                    Box(
                        Modifier.padding(top = 64.dp).size(48.dp).testTag(FAKE_DONE_CLOSE)
                            .clickable { callbacks.onClose() },
                    )
                }
                lessonDoneCallbacks = callbacks
            }
        },
    )

    private fun back() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    /** Turns the Lessons flag on, shows the app and opens the Lessons screen from the bar. */
    private fun showLessons() {
        lessonsEnabled.value = true
        show()
        composeRule.onNodeWithText("Lessons").performClick()
        composeRule.waitForIdle()
        assertTrue("the Lessons screen is open", exists(LESSONS))
    }

    private fun show() {
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                AppNavHost(lessonsEnabled = lessonsEnabled.value, screens = fakeScreens)
            }
        }
        composeRule.waitForIdle()
    }

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun bounds(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow

    private fun windowBottom(): Float = composeRule.onRoot().fetchSemanticsNode().boundsInWindow.bottom

    private fun assertNear(message: String, expected: Float, actual: Float) {
        assertTrue("$message: expected $expected, was $actual", abs(expected - actual) <= 1f)
    }

    @Test
    fun loadingFinished_opensProjects() {
        show()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(SAMPLE))
        assertEquals(1, loadingRuns)
    }

    @Test
    fun backOnProjects_finishesActivity() {
        show()
        // Control: the list is on screen before Back.
        assertTrue(exists(PROJECTS))
        assertFalse(composeRule.activity.isFinishing)
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(composeRule.activity.isFinishing)
    }

    @Test
    fun recreate_keepsProjectsScreen() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            AppTheme(darkTheme = false) { AppNavHost(screens = fakeScreens) }
        }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertEquals(1, loadingRuns)

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertEquals(1, loadingRuns)
    }

    @Test
    fun projectsFlagOff_opensSample() {
        projectsOff.value = true
        show()
        assertTrue(exists(SAMPLE))
        assertFalse(exists(PROJECTS))
        assertEquals(1, disabledCalls)
    }

    @Test
    fun projectsFlagOnAfterDisabled_staysOnSample() {
        projectsOff.value = true
        show()
        assertEquals(1, disabledCalls)
        assertTrue(exists(SAMPLE))

        // The flag turns on later: the user stays on the sample screen until the next start (plan T-009, question 7).
        projectsOff.value = false
        composeRule.waitForIdle()
        assertTrue(exists(SAMPLE))
        assertFalse(exists(PROJECTS))
    }

    @Test
    fun lessonsEnabled_showsBarOnProjects() {
        lessonsEnabled.value = true
        show()
        assertTrue(exists(PROJECTS))
        assertTrue(exists(APP_NAVIGATION_BAR_TAG))

        lessonsEnabled.value = false
        composeRule.waitForIdle()
        assertFalse(exists(APP_NAVIGATION_BAR_TAG))

        // On the sample screen, no bar even with lessons on.
        lessonsEnabled.value = true
        projectsOff.value = true
        composeRule.waitForIdle()
        assertTrue(exists(SAMPLE))
        assertFalse(exists(APP_NAVIGATION_BAR_TAG))
    }

    @Test
    fun lessonsTab_opensLessons_backReturnsToProjects() {
        lessonsEnabled.value = true
        show()
        // Control: the list is on screen, with its tab selected.
        assertTrue(exists(PROJECTS))
        assertFalse(exists(LESSONS))
        composeRule.onNodeWithText("Projects").assertIsSelected()
        composeRule.onNodeWithText("Lessons").assertIsNotSelected()

        composeRule.onNodeWithText("Lessons").performClick()
        composeRule.waitForIdle()
        assertTrue(exists(LESSONS))
        assertFalse(exists(PROJECTS))
        assertTrue(exists(APP_NAVIGATION_BAR_TAG))
        composeRule.onNodeWithText("Lessons").assertIsSelected()
        composeRule.onNodeWithText("Projects").assertIsNotSelected()

        back()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(LESSONS))
        composeRule.onNodeWithText("Projects").assertIsSelected()
        composeRule.onNodeWithText("Lessons").assertIsNotSelected()
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun projectsTab_onLessons_returnsToProjects() {
        showLessons()
        composeRule.onNodeWithText("Projects").performClick()
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(LESSONS))
        composeRule.onNodeWithText("Projects").assertIsSelected()
        composeRule.onNodeWithText("Lessons").assertIsNotSelected()
        assertFalse(composeRule.activity.isFinishing)

        // The Lessons screen left the back stack and no second list was added: Back closes the app.
        back()
        assertTrue(composeRule.activity.isFinishing)
    }

    @Test
    fun lessonsTab_onLessons_staysOnLessons() {
        showLessons()
        // The tab of the screen already open, tapped twice more: still one Lessons entry over the list.
        composeRule.onNodeWithText("Lessons").performClick()
        composeRule.onNodeWithText("Lessons").performClick()
        composeRule.waitForIdle()
        assertTrue(exists(LESSONS))
        back()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(LESSONS))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun openLessons_twiceFast_oneEntry() {
        lessonsEnabled.value = true
        show()
        assertFalse(exists(LESSONS))
        // "Try a free lesson" tapped twice before the first navigation shows: one entry in the back stack.
        composeRule.runOnUiThread {
            onOpenLessons!!.invoke()
            onOpenLessons!!.invoke()
        }
        composeRule.waitForIdle()
        assertTrue(exists(LESSONS))
        composeRule.onNodeWithText("Lessons").assertIsSelected()
        back()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(LESSONS))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun openLessons_flagOff_staysOnProjects() {
        lessonsEnabled.value = true
        show()
        // Control: with the flag on the bar is there.
        assertTrue(exists(APP_NAVIGATION_BAR_TAG))

        // The flag goes off while the list is open: the callback the list already holds opens nothing.
        lessonsEnabled.value = false
        composeRule.waitForIdle()
        composeRule.runOnUiThread { onOpenLessons!!.invoke() }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(LESSONS))

        // Control: the same callback opens the screen once the flag is on again.
        lessonsEnabled.value = true
        composeRule.waitForIdle()
        composeRule.runOnUiThread { onOpenLessons!!.invoke() }
        composeRule.waitForIdle()
        assertTrue(exists(LESSONS))
        assertFalse(exists(PROJECTS))
    }

    @Test
    fun lessonsFlagTurnsOff_onLessons_staysWithBar() {
        showLessons()
        lessonsEnabled.value = false
        composeRule.waitForIdle()
        // The user stays on the screen and keeps the way out (spec lessons, KB-10).
        assertTrue(exists(LESSONS))
        assertTrue(exists(APP_NAVIGATION_BAR_TAG))
        composeRule.onNodeWithText("Lessons").assertIsSelected()

        composeRule.onNodeWithText("Projects").performClick()
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(LESSONS))
        assertFalse(exists(APP_NAVIGATION_BAR_TAG))
        assertTrue(composeRule.onAllNodesWithText("Lessons").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun lesson_comingSoon() {
        showLessons()
        composeRule.mainClock.autoAdvance = false
        // Control: nothing shows before the tap.
        composeRule.onAllNodesWithText(COMING_SOON).assertCountEquals(0)
        composeRule.onNodeWithTag(FAKE_LESSON).performClick()
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        composeRule.onNodeWithText(COMING_SOON).assertExists()
        assertTrue(exists(LESSONS))
    }

    @Test
    fun lesson_opensEditor_backToLessons() {
        showLessons()
        composeRule.runOnUiThread { onOpenLesson!!.invoke(PROJECT_A) }
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        assertFalse(exists(LESSONS))
        composeRule.onNodeWithText(PROJECT_A.value).assertExists()

        back()
        assertFalse(exists(EDITOR))
        assertTrue("back on the Lessons screen", exists(LESSONS))
        back()
        assertTrue(exists(PROJECTS))
    }

    @Test
    fun lesson_openedTwice_oneEditor() {
        showLessons()
        composeRule.runOnUiThread {
            assertTrue(onOpenLesson!!.invoke(PROJECT_A))
            assertFalse(onOpenLesson!!.invoke(PROJECT_B))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(PROJECT_A.value).assertExists()
        back()
        assertFalse(exists(EDITOR))
        assertTrue(exists(LESSONS))
    }

    @Test
    fun recreate_keepsLessonsScreen() {
        lessonsEnabled.value = true
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            AppTheme(darkTheme = false) {
                AppNavHost(lessonsEnabled = lessonsEnabled.value, screens = fakeScreens)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Lessons").performClick()
        composeRule.waitForIdle()
        assertTrue(exists(LESSONS))

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        assertTrue(exists(LESSONS))
        assertEquals(1, loadingRuns)
        composeRule.onNodeWithText("Lessons").assertIsSelected()
        composeRule.onNodeWithText("Projects").assertIsNotSelected()
        back()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(LESSONS))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun barShown_contentEndsAtBarTop() {
        lessonsEnabled.value = true
        show()
        dispatchNavigationBarInsets(composeRule, TEST_NAVIGATION_BAR_PX)
        val content = bounds(PROJECTS)
        val bar = bounds(APP_NAVIGATION_BAR_TAG)
        assertNear("content bottom at bar top", bar.top, content.bottom)
        assertNear("bar bottom at window bottom", windowBottom(), bar.bottom)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun barHidden_contentEndsAboveSystemBar() {
        // Control of barShown_contentEndsAtBarTop: without the bar the content keeps the system bar inset.
        lessonsEnabled.value = false
        show()
        dispatchNavigationBarInsets(composeRule, TEST_NAVIGATION_BAR_PX)
        assertFalse(exists(APP_NAVIGATION_BAR_TAG))
        assertNear("content bottom", windowBottom() - TEST_NAVIGATION_BAR_PX, bounds(PROJECTS).bottom)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun lessonsFlagTurnsOff_barDisappearsAndContentExtends() {
        lessonsEnabled.value = true
        show()
        dispatchNavigationBarInsets(composeRule, TEST_NAVIGATION_BAR_PX)
        // Control: before the change, the content ends at the bar.
        assertNear("content bottom at bar top", bounds(APP_NAVIGATION_BAR_TAG).top, bounds(PROJECTS).bottom)

        lessonsEnabled.value = false
        composeRule.waitForIdle()
        assertFalse(exists(APP_NAVIGATION_BAR_TAG))
        assertNear("content bottom", windowBottom() - TEST_NAVIGATION_BAR_PX, bounds(PROJECTS).bottom)
    }

    @Test
    fun newAnimation_opensNewProject() {
        show()
        assertFalse(exists(NEW_PROJECT))
        composeRule.onNodeWithTag(FAKE_NEW).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(NEW_PROJECT))
        assertFalse(exists(PROJECTS))
    }

    @Test
    fun newAnimation_twiceFast_oneEntry() {
        show()
        // Two taps before the first navigation shows: one entry in the back stack.
        composeRule.runOnUiThread {
            onNewProject!!.invoke()
            onNewProject!!.invoke()
        }
        composeRule.waitForIdle()
        assertTrue(exists(NEW_PROJECT))
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(NEW_PROJECT))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun newProject_closeReturnsToProjects() {
        show()
        composeRule.onNodeWithTag(FAKE_NEW).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(NEW_PROJECT))
        composeRule.onNodeWithTag(FAKE_CLOSE).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(NEW_PROJECT))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun newProject_backReturnsToProjects() {
        show()
        composeRule.onNodeWithTag(FAKE_NEW).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(NEW_PROJECT))
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(NEW_PROJECT))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun newProject_hasNoNavigationBar() {
        lessonsEnabled.value = true
        show()
        // Control: the list has the bar.
        assertTrue(exists(APP_NAVIGATION_BAR_TAG))
        composeRule.onNodeWithTag(FAKE_NEW).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(NEW_PROJECT))
        assertFalse(exists(APP_NAVIGATION_BAR_TAG))
        assertTrue(composeRule.onAllNodesWithText("Lessons").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun recreate_keepsNewProjectScreen() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            AppTheme(darkTheme = false) { AppNavHost(screens = fakeScreens) }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FAKE_NEW).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(NEW_PROJECT))

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        assertTrue(exists(NEW_PROJECT))
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
    }

    @Test
    fun loadingFinished_opensOnboarding() {
        onboardingSkips.value = false
        show()
        assertTrue(exists(ONBOARDING))
        assertFalse(exists(PROJECTS))
        assertEquals(1, loadingRuns)
    }

    @Test
    fun onboardingFinished_opensProjects_backFinishes() {
        onboardingSkips.value = false
        show()
        // Control: onboarding is on screen before the tap.
        assertTrue(exists(ONBOARDING))
        composeRule.onNodeWithTag(FAKE_START).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(ONBOARDING))
        assertFalse(composeRule.activity.isFinishing)

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(composeRule.activity.isFinishing)
    }

    @Test
    fun onboardingFinishedTwice_oneProjectsEntry() {
        onboardingSkips.value = false
        show()
        // Two calls before the first navigation shows: one list entry, so one Back closes the app.
        composeRule.runOnUiThread {
            onOnboardingFinished!!.invoke()
            onOnboardingFinished!!.invoke()
        }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(ONBOARDING))
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(composeRule.activity.isFinishing)
    }

    @Test
    fun onboarding_hasNoNavigationBar() {
        onboardingSkips.value = false
        lessonsEnabled.value = true
        show()
        assertTrue(exists(ONBOARDING))
        assertFalse(exists(APP_NAVIGATION_BAR_TAG))
        assertTrue(composeRule.onAllNodesWithText("Lessons").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun onboardingFinished_projectsOff_opensSample() {
        onboardingSkips.value = false
        projectsOff.value = true
        show()
        composeRule.onNodeWithTag(FAKE_START).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(SAMPLE))
        assertFalse(exists(PROJECTS))
        assertFalse(exists(ONBOARDING))
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(composeRule.activity.isFinishing)
    }

    @Test
    fun settings_opensFromProjects() {
        show()
        assertFalse(exists(SETTINGS))
        composeRule.onNodeWithTag(FAKE_SETTINGS).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(SETTINGS))
        assertFalse(exists(PROJECTS))
    }

    @Test
    fun settings_twiceFast_oneEntry() {
        show()
        // Two taps before the first navigation shows: one entry in the back stack.
        composeRule.runOnUiThread {
            onOpenSettings!!.invoke()
            onOpenSettings!!.invoke()
        }
        composeRule.waitForIdle()
        assertTrue(exists(SETTINGS))
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(SETTINGS))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun settings_closeReturnsToProjects() {
        show()
        composeRule.onNodeWithTag(FAKE_SETTINGS).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(SETTINGS))
        composeRule.onNodeWithTag(FAKE_SETTINGS_BACK).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(SETTINGS))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun settings_backReturnsToProjects() {
        show()
        composeRule.onNodeWithTag(FAKE_SETTINGS).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(SETTINGS))
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(SETTINGS))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun settings_hasNoNavigationBar() {
        lessonsEnabled.value = true
        show()
        // Control: the list has the bar.
        assertTrue(exists(APP_NAVIGATION_BAR_TAG))
        composeRule.onNodeWithTag(FAKE_SETTINGS).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(SETTINGS))
        assertFalse(exists(APP_NAVIGATION_BAR_TAG))
        assertTrue(composeRule.onAllNodesWithText("Lessons").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun recreate_keepsSettingsScreen() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            AppTheme(darkTheme = false) { AppNavHost(screens = fakeScreens) }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FAKE_SETTINGS).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(SETTINGS))

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        assertTrue(exists(SETTINGS))
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
    }

    @Test
    fun settings_restoreFile_returnsToProjectsWithRequest() {
        show()
        composeRule.onNodeWithTag(FAKE_SETTINGS).performClick()
        composeRule.waitForIdle()
        // Control: Settings is on screen and the list has seen no request.
        assertTrue(exists(SETTINGS))
        assertTrue(seenRestoreRequests.isNotEmpty())
        assertTrue("no request before: $seenRestoreRequests", seenRestoreRequests.all { it == null })

        composeRule.onNodeWithTag(FAKE_SETTINGS_RESTORE).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(true), restoreResults)
        assertTrue(exists(PROJECTS))
        assertFalse(exists(SETTINGS))
        assertEquals(RESTORE_URI, seenRestoreRequests.last())
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun editor_opensFromProjects() {
        show()
        assertFalse(exists(EDITOR))
        composeRule.onNodeWithTag(FAKE_OPEN).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        assertFalse(exists(PROJECTS))
        composeRule.onNodeWithText(PROJECT_A.value).assertExists()
    }

    @Test
    fun editor_twoQuickOpens_firstWins() {
        show()
        // Two cards tapped before the first navigation shows: the first project opens, in one entry.
        composeRule.runOnUiThread {
            onOpenProject!!.invoke(PROJECT_A)
            onOpenProject!!.invoke(PROJECT_B)
        }
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        composeRule.onNodeWithText(PROJECT_A.value).assertExists()
        composeRule.onAllNodesWithText(PROJECT_B.value).assertCountEquals(0)
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(EDITOR))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun editor_fromNewProject_backReturnsToProjects() {
        show()
        composeRule.onNodeWithTag(FAKE_NEW).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(NEW_PROJECT))
        composeRule.onNodeWithTag(FAKE_CREATE).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        assertFalse(exists(NEW_PROJECT))
        composeRule.onNodeWithText(PROJECT_B.value).assertExists()

        // The Create screen left the back stack: Back goes to the list.
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(EDITOR))
        assertFalse(exists(NEW_PROJECT))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun editor_backTwice_staysInApp() {
        show()
        composeRule.onNodeWithTag(FAKE_OPEN).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        // Two taps on the back button before the first one shows: only the drawing screen leaves.
        composeRule.runOnUiThread {
            onEditorBack!!.invoke()
            onEditorBack!!.invoke()
        }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(EDITOR))
        assertFalse(composeRule.activity.isFinishing)
    }

    /**
     * The keyboard open (plan T-025): the drawing screen keeps its whole height, so its canvas does not shrink; its
     * "Text" sheet pads itself above the keyboard. Every other screen still ends above the keyboard, as before.
     */
    @Test
    fun keyboard_editorKeepsHeight_newProjectEndsAboveKeyboard() {
        show()
        // The keyboard's inset is counted from the bottom of the window, so it holds the navigation bar too.
        val navigationPx = 63
        val keyboardPx = 900
        // The drawing screen without the keyboard first, then with it: the same place and height.
        composeRule.onNodeWithTag(FAKE_OPEN).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        sendBottomInsets(navigationPx, keyboardPx = 0)
        val before = bounds(EDITOR)
        assertNear("the drawing screen ends above the navigation bar", windowBottom() - navigationPx, before.bottom)
        sendBottomInsets(navigationPx, keyboardPx)
        assertEquals("the drawing screen keeps its place and height with the keyboard open", before, bounds(EDITOR))
        // Back on the list, then the Create screen, the same insets given again (Robolectric gives the window its own
        // empty insets after a change of screen): without the keyboard above the navigation bar, with it above it.
        back()
        composeRule.onNodeWithTag(FAKE_NEW).performClick()
        composeRule.waitForIdle()
        sendBottomInsets(navigationPx, keyboardPx = 0)
        assertNear(
            "control: new project ends above the navigation bar",
            windowBottom() - navigationPx,
            bounds(NEW_PROJECT).bottom,
        )
        sendBottomInsets(navigationPx, keyboardPx)
        assertNear("new project ends above the keyboard", windowBottom() - keyboardPx, bounds(NEW_PROJECT).bottom)
    }

    /** A navigation bar of [navigationPx] at the bottom and, when [keyboardPx] is not 0, a keyboard that tall. */
    private fun sendBottomInsets(navigationPx: Int, keyboardPx: Int) {
        val activity = composeRule.activity
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navigationPx))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboardPx))
            .setVisible(WindowInsetsCompat.Type.ime(), keyboardPx > 0)
            .build()
        composeRule.runOnUiThread {
            WindowCompat.setDecorFitsSystemWindows(activity.window, false)
            ViewCompat.dispatchApplyWindowInsets(activity.window.decorView, insets)
        }
        composeRule.waitForIdle()
    }

    @Test
    fun editor_hasNoNavigationBar() {
        lessonsEnabled.value = true
        show()
        // Control: the list has the bar.
        assertTrue(exists(APP_NAVIGATION_BAR_TAG))
        composeRule.onNodeWithTag(FAKE_OPEN).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        assertFalse(exists(APP_NAVIGATION_BAR_TAG))
        assertTrue(composeRule.onAllNodesWithText("Lessons").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun recreate_keepsEditorScreen() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            AppTheme(darkTheme = false) { AppNavHost(screens = fakeScreens) }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FAKE_OPEN).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        composeRule.onNodeWithText(PROJECT_A.value).assertExists()
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
    }

    @Test
    fun editorDisabled_backToListWithMessage() {
        show()
        composeRule.onNodeWithTag(FAKE_OPEN).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        composeRule.mainClock.autoAdvance = false
        // Control: nothing shows before the drawing screen reports its flag off.
        composeRule.onAllNodesWithText(COMING_SOON).assertCountEquals(0)
        composeRule.onNodeWithTag(FAKE_EDITOR_DISABLED).performClick()
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        composeRule.onNodeWithText(COMING_SOON).assertExists()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(EDITOR))
        assertFalse(composeRule.activity.isFinishing)
    }

    /** Shows the app, opens the drawing screen on [PROJECT_A] and, from its "Export", the Export screen. */
    private fun showExport() {
        show()
        composeRule.onNodeWithTag(FAKE_OPEN).performClick()
        composeRule.waitForIdle()
        assertTrue("the drawing screen is open", exists(EDITOR))
        assertFalse(exists(EXPORT))
        composeRule.onNodeWithTag(FAKE_EDITOR_EXPORT).performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun export_opensFromEditor() {
        showExport()
        assertTrue(exists(EXPORT))
        assertFalse(exists(EDITOR))
        composeRule.onNodeWithText(EXPORT_OF + PROJECT_A.value).assertExists()
        composeRule.onNodeWithText(FROM_LESSON + false).assertExists()
        assertFalse(exists(APP_NAVIGATION_BAR_TAG))
    }

    /** The "Lesson complete" screen takes the place of the drawing screen (spec lessons, KB-5). */
    @Test
    fun lessonDone_replacesTheEditor() {
        lessonsEnabled.value = true
        show()
        composeRule.onNodeWithTag(FAKE_OPEN).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        // Twice before the first navigation shows: one screen, for the first lesson and project.
        composeRule.runOnUiThread {
            onEditorLessonDone!!.invoke(LESSON_ID, PROJECT_A)
            onEditorLessonDone!!.invoke(LESSON_ID, PROJECT_B)
        }
        composeRule.waitForIdle()
        assertFalse(exists(EDITOR))
        composeRule.onNodeWithText("$LESSON_ID in ${PROJECT_A.value}").assertExists()
        assertFalse("no bar here", exists(APP_NAVIGATION_BAR_TAG))
        back()
        assertFalse(exists(LESSON_DONE))
        assertFalse(exists(EDITOR))
        composeRule.onNodeWithTag(FAKE_OPEN).assertExists()
        // Not over a screen opened from the drawing screen.
        composeRule.onNodeWithTag(FAKE_OPEN).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FAKE_EDITOR_EXPORT).performClick()
        composeRule.waitForIdle()
        composeRule.runOnUiThread { onEditorLessonDone!!.invoke(LESSON_ID, PROJECT_A) }
        composeRule.waitForIdle()
        assertTrue(exists(EXPORT))
    }

    /** From the Lessons screen: opens a lesson on [PROJECT_A] and finishes it. */
    private fun showLessonDone() {
        showLessons()
        composeRule.runOnUiThread { onOpenLesson!!.invoke(PROJECT_A) }
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        finishLesson(PROJECT_A)
    }

    private fun finishLesson(project: ProjectId) {
        composeRule.runOnUiThread { onEditorLessonDone!!.invoke(LESSON_ID, project) }
        composeRule.waitForIdle()
        assertTrue("the Lesson complete screen is open", exists(LESSON_DONE))
    }

    private fun assertOnLessonsOnly() {
        assertTrue("on the Lessons screen", exists(LESSONS))
        assertFalse(exists(LESSON_DONE))
        assertFalse(exists(EDITOR))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun lessonDone_close_backToLessons() {
        showLessonDone()
        composeRule.onNodeWithTag(FAKE_DONE_CLOSE).performClick()
        composeRule.waitForIdle()
        assertOnLessonsOnly()

        composeRule.runOnUiThread { onOpenLesson!!.invoke(PROJECT_A) }
        composeRule.waitForIdle()
        finishLesson(PROJECT_A)
        back()
        assertOnLessonsOnly()
        // The drawing screen is not under it.
        back()
        assertTrue(exists(PROJECTS))
    }

    @Test
    fun lessonDone_closeTwice_staysOnLessons() {
        showLessonDone()
        composeRule.runOnUiThread {
            lessonDoneCallbacks!!.onClose()
            lessonDoneCallbacks!!.onClose()
        }
        composeRule.waitForIdle()
        assertOnLessonsOnly()
    }

    @Test
    fun lessonDone_comingSoon() {
        showLessonDone()
        composeRule.mainClock.autoAdvance = false
        composeRule.onAllNodesWithText(COMING_SOON).assertCountEquals(0)
        composeRule.runOnUiThread { lessonDoneCallbacks!!.onComingSoon() }
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        composeRule.onNodeWithText(COMING_SOON).assertExists()
        assertTrue(exists(LESSON_DONE))
    }

    @Test
    fun nextLesson_replacesLessonDone() {
        showLessonDone()
        composeRule.runOnUiThread {
            assertTrue(lessonDoneCallbacks!!.onOpenLesson(PROJECT_B))
            assertFalse("only once", lessonDoneCallbacks!!.onOpenLesson(PROJECT_A))
        }
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        composeRule.onNodeWithText(PROJECT_B.value).assertExists()
        back()
        assertOnLessonsOnly()
    }

    @Test
    fun lessonDone_export_backToLessonDone() {
        showLessonDone()
        // Two taps: one Export screen.
        composeRule.runOnUiThread {
            lessonDoneCallbacks!!.onExport(PROJECT_A)
            lessonDoneCallbacks!!.onExport(PROJECT_A)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(EXPORT_OF + PROJECT_A.value).assertExists()
        composeRule.onNodeWithText(FROM_LESSON + true).assertExists()
        composeRule.onNodeWithTag(FAKE_EXPORT_CLOSE).performClick()
        composeRule.waitForIdle()
        assertFalse(exists(EXPORT))
        composeRule.onNodeWithText("$LESSON_ID in ${PROJECT_A.value}").assertExists()
        back()
        assertOnLessonsOnly()
    }

    /** "Export", then the close button on the screen that still takes taps while it animates away. */
    @Test
    fun lessonDone_exportThenClose_exportStays() {
        showLessonDone()
        composeRule.runOnUiThread {
            lessonDoneCallbacks!!.onExport(PROJECT_A)
            lessonDoneCallbacks!!.onClose()
            assertFalse(lessonDoneCallbacks!!.onOpenLesson(PROJECT_B))
        }
        composeRule.waitForIdle()
        assertTrue(exists(EXPORT))
        composeRule.onNodeWithTag(FAKE_EXPORT_CLOSE).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(LESSON_DONE))
    }

    @Test
    fun export_twiceFast_oneEntry() {
        show()
        composeRule.onNodeWithTag(FAKE_OPEN).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        // Two taps on "Export" before the first navigation shows: one entry in the back stack.
        composeRule.runOnUiThread {
            onEditorExport!!.invoke(PROJECT_A)
            onEditorExport!!.invoke(PROJECT_A)
        }
        composeRule.waitForIdle()
        assertTrue(exists(EXPORT))
        composeRule.onNodeWithTag(FAKE_EXPORT_CLOSE).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        assertFalse(exists(EXPORT))
        composeRule.onNodeWithText(PROJECT_A.value).assertExists()
    }

    @Test
    fun export_whileEditorLeaves_staysOnList() {
        showExport()
        // Control: from the drawing screen itself the callback opens the Export screen.
        assertTrue(exists(EXPORT))
        composeRule.onNodeWithTag(FAKE_EXPORT_CLOSE).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        assertFalse(exists(EXPORT))

        // Back, then "Export" on the drawing screen that still receives taps while it animates away.
        composeRule.runOnUiThread {
            onEditorBack!!.invoke()
            onEditorExport!!.invoke(PROJECT_A)
        }
        composeRule.waitForIdle()
        assertTrue(exists(PROJECTS))
        assertFalse(exists(EXPORT))
        assertFalse(exists(EDITOR))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun export_closeTwice_backToEditor() {
        showExport()
        assertTrue(exists(EXPORT))
        // Two taps on the close button before the first one shows: only the Export screen leaves.
        composeRule.runOnUiThread {
            onExportClose!!.invoke()
            onExportClose!!.invoke()
        }
        composeRule.waitForIdle()
        assertTrue(exists(EDITOR))
        assertFalse(exists(EXPORT))
        assertFalse(exists(PROJECTS))
        composeRule.onNodeWithText(PROJECT_A.value).assertExists()
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun export_backReturnsToEditor() {
        showExport()
        assertTrue(exists(EXPORT))
        back()
        assertTrue(exists(EDITOR))
        assertFalse(exists(EXPORT))
        composeRule.onNodeWithText(PROJECT_A.value).assertExists()
        assertFalse(composeRule.activity.isFinishing)

        // The drawing screen is still over the list.
        back()
        assertTrue(exists(PROJECTS))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun recreate_keepsExportScreen() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            AppTheme(darkTheme = false) { AppNavHost(screens = fakeScreens) }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FAKE_OPEN).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(FAKE_EDITOR_EXPORT).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(EXPORT))

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        assertTrue(exists(EXPORT))
        composeRule.onNodeWithText(EXPORT_OF + PROJECT_A.value).assertExists()
        assertEquals(1, loadingRuns)
        back()
        assertTrue(exists(EDITOR))
        assertFalse(exists(EXPORT))
        composeRule.onNodeWithText(PROJECT_A.value).assertExists()
    }

    private companion object {
        const val LESSONS = "lessons_screen"
        const val FAKE_LESSON = "fake_lesson_card"
        const val LESSON_ID = "bouncing-ball"
        const val EDITOR = "editor_screen"
        const val FAKE_OPEN = "fake_projects_open"
        const val FAKE_CREATE = "fake_new_project_create"
        const val FAKE_EDITOR_BACK = "fake_editor_back"
        const val FAKE_EDITOR_DISABLED = "fake_editor_disabled"
        const val FAKE_EDITOR_EXPORT = "fake_editor_export"
        const val EXPORT = "export_screen"
        const val FAKE_EXPORT_CLOSE = "fake_export_close"

        /** Before the project id on the fake Export screen, so its text differs from the fake drawing screen's. */
        const val EXPORT_OF = "export of "

        /** Before `fromLesson` on the fake Export screen. */
        const val FROM_LESSON = "from a lesson: "
        const val LESSON_DONE = "lesson_done_screen"
        const val FAKE_DONE_CLOSE = "fake_lesson_done_close"
        val PROJECT_A = ProjectId("00000000-0000-0000-0000-00000000000a")
        val PROJECT_B = ProjectId("00000000-0000-0000-0000-00000000000b")
        const val PROJECTS = "projects_screen"
        const val SAMPLE = "sample_screen"
        const val NEW_PROJECT = "new_project_screen"
        const val FAKE_NEW = "fake_new_animation"
        const val FAKE_CLOSE = "fake_new_project_close"
        const val ONBOARDING = "onboarding_screen"
        const val FAKE_START = "fake_onboarding_start"
        const val SETTINGS = "settings_screen"
        const val FAKE_SETTINGS = "fake_projects_settings"
        const val FAKE_SETTINGS_BACK = "fake_settings_back"
        const val FAKE_SETTINGS_RESTORE = "fake_settings_restore"
        const val RESTORE_URI = "content://t/9"

        // Written out: the constant is internal to :feature:projects.
        const val RESTORE_REQUEST_KEY = "projects_restore_request"
        const val COMING_SOON = "Coming soon"
        const val SNACKBAR_WAIT_MILLIS = 500L
    }
}
