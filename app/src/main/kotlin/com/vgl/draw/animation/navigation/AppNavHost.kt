package com.vgl.draw.animation.navigation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vgl.draw.animation.R
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.editor.navigation.EditorDestination
import com.vgl.draw.animation.feature.editor.navigation.editorScreen
import com.vgl.draw.animation.feature.export.navigation.ExportDestination
import com.vgl.draw.animation.feature.export.navigation.exportScreen
import com.vgl.draw.animation.feature.lessons.navigation.LessonDoneDestination
import com.vgl.draw.animation.feature.lessons.navigation.LessonsDestination
import com.vgl.draw.animation.feature.lessons.navigation.lessonDoneScreen
import com.vgl.draw.animation.feature.lessons.navigation.lessonsScreen
import com.vgl.draw.animation.feature.loading.navigation.LoadingDestination
import com.vgl.draw.animation.feature.loading.navigation.loadingScreen
import com.vgl.draw.animation.feature.onboarding.navigation.OnboardingDestination
import com.vgl.draw.animation.feature.onboarding.navigation.onboardingScreen
import com.vgl.draw.animation.feature.projects.isWideWindow
import com.vgl.draw.animation.feature.projects.navigation.NewProjectDestination
import com.vgl.draw.animation.feature.projects.navigation.ProjectsDestination
import com.vgl.draw.animation.feature.projects.navigation.newProjectScreen
import com.vgl.draw.animation.feature.projects.navigation.projectsScreen
import com.vgl.draw.animation.feature.projects.navigation.restoreBackupInProjects
import com.vgl.draw.animation.feature.sample.navigation.SampleDestination
import com.vgl.draw.animation.feature.sample.navigation.sampleScreen
import com.vgl.draw.animation.feature.settings.navigation.SettingsDestination
import com.vgl.draw.animation.feature.settings.navigation.settingsScreen
import com.vgl.draw.animation.network.reportedScreenOf
import com.vgl.draw.animation.network.reportsScreen
import kotlinx.coroutines.launch

/**
 * Wires every feature's destinations together. Features never navigate to each other directly.
 * [onScreenChanged] receives the current screen for the network dialog: `null` on the loading screen (spec network,
 * KB-1), also after the system recreates the activity and restores the back stack. Nothing is reported while the
 * back stack has no entry yet, so a recreation never looks like a passage through loading ([reportsScreen]).
 *
 * Loading leads to onboarding, which hands over to the project list at once when its flag is off or it was completed
 * before, and after "Start drawing" otherwise (spec onboarding, KB-1, KB-5, KB-7). With the projects flag off, the
 * list hands over to the sample screen once (spec projects, KB-13). "New animation" on the list opens the Create screen, which goes back to the list when
 * closed. A project card, "Open" in its menu and "Create" open the drawing screen on that project; Back there goes to
 * the list, also after creating (spec editor, KB-1). "Export" on the drawing screen opens the Export screen on the
 * project being drawn, only from the drawing screen itself; its close button and Back go back to the drawing screen
 * (spec export, KB-1). The settings button on the list opens the
 * Settings screen, which goes back to the list (spec settings, KB-1); a backup file chosen there with "Restore from a
 * file" is handed to the list, which restores it (spec settings, KB-6). The bottom bar shows on the list when [lessonsEnabled]; it takes the system navigation bar
 * inset itself, so the content consumes the bar's padding before its own safe drawing padding. Its "Lessons" tab and
 * "Try a free lesson" on the empty list open the Lessons screen, only from the list and only when [lessonsEnabled]
 * (spec lessons, KB-1, KB-8, KB-10); Back and the "Projects" tab go back to the list. The bar stays on the Lessons
 * screen when the flag goes off there, so the user keeps the way out. A lesson opens the drawing screen
 * over the Lessons screen, which Back then shows again (KB-3, KB-4); with the drawing screen off, a card shows "Coming
 * soon" (KB-10). After its last step the "Lesson complete" screen takes the place of the drawing screen (KB-5): its
 * close button and Back go to the Lessons screen, "Next lesson" puts the drawing screen of the next lesson in its place
 * (KB-6), and "Export my animation" opens the Export screen over it, which comes back to it (KB-7). On a wide window
 * ([isWideWindow], plan T-014) a navigation rail at the start replaces the bar; it takes the start inset, which the
 * content then consumes.
 * [screens] is replaced by tests with fake destinations; the default is the real feature screens.
 */
@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    lessonsEnabled: Boolean = false,
    onScreenChanged: (String?) -> Unit = {},
    screens: AppScreens = AppScreens(),
) {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val currentOnScreenChanged by rememberUpdatedState(onScreenChanged)
    LaunchedEffect(route) {
        if (reportsScreen(route)) currentOnScreenChanged(reportedScreenOf(route))
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val comingSoon = stringResource(R.string.app_coming_soon)
    val showComingSoon: () -> Unit = {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(comingSoon)
        }
    }
    // Read when called: the NavHost keeps one graph when the flag changes.
    val currentLessonsEnabled by rememberUpdatedState(lessonsEnabled)
    // Every way to the Lessons screen: only from the list, so two quick taps open it once, and never with the flag off.
    val openLessons: () -> Unit = {
        if (currentLessonsEnabled && navController.currentDestination?.hasRoute<ProjectsDestination>() == true) {
            navController.navigate(LessonsDestination)
        }
    }
    val onSelectTab: (TopLevelTab) -> Unit = { tab ->
        when (tab) {
            TopLevelTab.Lessons -> openLessons()
            // Does nothing on the list itself: the Lessons screen is not on the back stack.
            TopLevelTab.Projects -> navController.popBackStack(LessonsDestination, inclusive = true)
        }
    }
    // The first project wins: the list still receives taps while it animates away. Create leaves the back stack.
    val openProject: (ProjectId) -> Unit = { id ->
        if (navController.currentDestination?.hasRoute<EditorDestination>() != true) {
            navController.navigate(EditorDestination(id.value)) { popUpTo<ProjectsDestination>() }
        }
    }
    // The Lessons screen stays on the back stack. Only from it: a lesson ready twice opens one drawing screen.
    val openLesson: (ProjectId) -> Boolean = { id ->
        val onLessons = navController.currentDestination?.hasRoute<LessonsDestination>() == true
        if (onLessons) navController.navigate(EditorDestination(id.value))
        onLessons
    }
    val onLessonDoneScreen: () -> Boolean = {
        navController.currentDestination?.hasRoute<LessonDoneDestination>() == true
    }
    val showsNavigation = showsNavigationBar(route, lessonsEnabled)
    // The bar and the rail show on the list and on the Lessons screen only: the tab selected follows the screen.
    val selectedTab = if (isLessonsRoute(route)) TopLevelTab.Lessons else TopLevelTab.Projects
    val wide = isWideWindow()
    val showsRail = showsNavigation && wide
    // One Row in both layouts, so the NavHost keeps its place in the composition when the phone folds or unfolds.
    Row(modifier) {
        if (showsRail) AppNavigationRail(selected = selectedTab, onSelect = onSelectTab)
        Scaffold(
            // The rail already takes the start inset.
            modifier = Modifier.weight(1f).then(
                if (showsRail) {
                    Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                } else {
                    Modifier
                },
            ),
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                if (showsNavigation && !wide) AppNavigationBar(selected = selectedTab, onSelect = onSelectTab)
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            // The drawing screen keeps its whole height when the keyboard opens, so its canvas stays where it is;
            // its "Text" sheet pads itself above the keyboard (plan T-025). Every other screen ends above it. Not
            // safeDrawing minus the keyboard: the keyboard's inset holds the navigation bar, so that would lose it.
            val insets = if (entry?.destination?.hasRoute<EditorDestination>() == true) {
                WindowInsets.systemBars.union(WindowInsets.displayCutout)
            } else {
                WindowInsets.safeDrawing
            }
            NavHost(
                navController = navController,
                startDestination = LoadingDestination,
                modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding).windowInsetsPadding(insets),
            ) {
                screens.loading(this) {
                    // Loading leaves the back stack: Back on the start screen closes the app (spec loading, KB-1).
                    navController.navigate(OnboardingDestination) {
                        popUpTo<LoadingDestination> { inclusive = true }
                    }
                }
                screens.onboarding(
                    this,
                    OnboardingCallbacks(
                        onFinished = {
                            // Called from the route's LaunchedEffect, on the main thread. Onboarding leaves the back
                            // stack: Back on the list closes the app (spec onboarding, KB-1). A second call opens
                            // no second list.
                            navController.navigate(ProjectsDestination) {
                                popUpTo<OnboardingDestination> { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                    ),
                )
                screens.projects(
                    this,
                    ProjectsCallbacks(
                        onFeatureDisabled = {
                            // Called once from the list's LaunchedEffect, on the main thread. The sample screen does not
                            // watch the flag: the user stays there until the next start (plan T-009, question 7).
                            navController.navigate(SampleDestination) {
                                popUpTo<ProjectsDestination> { inclusive = true }
                            }
                        },
                        // Two quick taps open one Create screen.
                        onNewProject = { navController.navigate(NewProjectDestination) { launchSingleTop = true } },
                        // Two quick taps open one Settings screen.
                        onOpenSettings = { navController.navigate(SettingsDestination) { launchSingleTop = true } },
                        onOpenProject = openProject,
                        // "Try a free lesson" on the empty list (spec lessons, KB-8).
                        onOpenLessons = openLessons,
                    ),
                )
                screens.lessons(
                    this,
                    LessonsCallbacks(onOpenLesson = openLesson, onComingSoon = { showComingSoon() }),
                )
                screens.lessonDone(
                    this,
                    // Everything only from the screen itself: it still takes taps while another screen opens over it.
                    LessonDoneCallbacks(
                        onClose = {
                            if (onLessonDoneScreen()) {
                                navController.popBackStack<LessonDoneDestination>(
                                    inclusive = true,
                                )
                            }
                        },
                        onOpenLesson = { id ->
                            val here = onLessonDoneScreen()
                            if (here) {
                                navController.navigate(EditorDestination(id.value)) {
                                    popUpTo<LessonDoneDestination> { inclusive = true }
                                }
                            }
                            here
                        },
                        onExport = { id ->
                            if (onLessonDoneScreen()) {
                                navController.navigate(ExportDestination(id.value, fromLesson = true))
                            }
                        },
                        onComingSoon = { showComingSoon() },
                    ),
                )
                screens.newProject(
                    this,
                    NewProjectCallbacks(
                        onClose = { navController.popBackStack(NewProjectDestination, inclusive = true) },
                        onOpenProject = openProject,
                    ),
                )
                screens.editor(
                    this,
                    // Popping the drawing screen's entry itself: a second call never leaves more than one screen.
                    EditorCallbacks(
                        onBack = { navController.popBackStack<EditorDestination>(inclusive = true) },
                        // Called once from the route's LaunchedEffect, on the main thread: the editor flag went off
                        // after the tap that opened the screen (spec editor, KB-22).
                        onDisabled = {
                            if (navController.popBackStack<EditorDestination>(inclusive = true)) showComingSoon()
                        },
                        // Only from the drawing screen itself: not a second time, not while it animates away.
                        onExport = { id ->
                            if (navController.currentDestination?.hasRoute<EditorDestination>() == true) {
                                navController.navigate(ExportDestination(id.value))
                            }
                        },
                        // The drawing screen leaves the back stack: Back on the "Lesson complete" screen goes to the
                        // screen that opened the lesson. Only from the drawing screen itself, as "Export".
                        onLessonDone = { lessonId, id ->
                            if (navController.currentDestination?.hasRoute<EditorDestination>() == true) {
                                navController.navigate(LessonDoneDestination(lessonId, id.value)) {
                                    popUpTo<EditorDestination> { inclusive = true }
                                }
                            }
                        },
                    ),
                )
                screens.export(
                    this,
                    // Popping the Export entry itself: a second call never leaves more than one screen.
                    ExportCallbacks(onClose = { navController.popBackStack<ExportDestination>(inclusive = true) }),
                )
                screens.settings(
                    this,
                    // Popping the Settings entry itself: a second call never leaves more than one screen.
                    SettingsCallbacks(
                        onBack = { navController.popBackStack(SettingsDestination, inclusive = true) },
                        // Called from the result of the system file picker, on the main thread: back to the list,
                        // which restores the file with its own dialog (spec settings, KB-6).
                        onRestoreFile = { navController.restoreBackupInProjects(it) },
                    ),
                )
                screens.sample(this)
            }
        }
    }
}

/** What onboarding asks of the shell: [onFinished] once it is skipped or completed. */
data class OnboardingCallbacks(val onFinished: () -> Unit)

/** What the project list asks of the shell. Later tickets add fields here, not parameters to [AppScreens.projects]. */
data class ProjectsCallbacks(
    val onFeatureDisabled: () -> Unit,
    val onNewProject: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenProject: (ProjectId) -> Unit,
    val onOpenLessons: () -> Unit,
)

/**
 * What the Lessons screen asks of the shell. [onOpenLesson] opens the drawing screen on the project of a lesson
 * and returns false when the Lessons screen is no longer the current one; [onComingSoon] shows "Coming soon", when a card is tapped with the editor flag off.
 */
data class LessonsCallbacks(val onOpenLesson: (ProjectId) -> Boolean, val onComingSoon: () -> Unit)

/**
 * What the "Lesson complete" screen asks of the shell. [onClose] goes back to the Lessons screen; [onOpenLesson] opens
 * the drawing screen on the project of the next lesson and returns false when this screen is no longer the current
 * one; [onExport] opens the Export screen on the project just made, which comes back here; [onComingSoon] shows "Coming soon", when "Next lesson" is tapped with the editor flag off.
 */
data class LessonDoneCallbacks(
    val onClose: () -> Unit,
    val onOpenLesson: (ProjectId) -> Boolean,
    val onExport: (ProjectId) -> Unit,
    val onComingSoon: () -> Unit,
)

/**
 * What the Settings screen asks of the shell. [onRestoreFile] takes the uri of a backup file chosen there: the shell
 * goes back to the project list, which restores it; false when the list is not on the back stack.
 */
data class SettingsCallbacks(val onBack: () -> Unit, val onRestoreFile: (String) -> Boolean)

/** What the Create screen asks of the shell. [onOpenProject] opens the drawing screen on the project just created. */
data class NewProjectCallbacks(val onClose: () -> Unit, val onOpenProject: (ProjectId) -> Unit)

/**
 * What the drawing screen asks of the shell: [onBack] goes back to the project list; [onDisabled] does the same and
 * shows "Coming soon", when the editor flag was off as the screen opened; [onExport] opens the Export screen on the
 * project being drawn; [onLessonDone] opens the "Lesson complete" screen in its place, after the last step of a lesson.
 */
data class EditorCallbacks(
    val onBack: () -> Unit,
    val onDisabled: () -> Unit,
    val onExport: (ProjectId) -> Unit,
    val onLessonDone: (lessonId: String, projectId: ProjectId) -> Unit,
)

/** What the Export screen asks of the shell: [onClose] goes back to the screen that opened it. */
data class ExportCallbacks(val onClose: () -> Unit)

/** The destinations [AppNavHost] wires. Tests pass fakes, because the real routes need Hilt ViewModels. */
data class AppScreens(
    val loading: NavGraphBuilder.(onFinished: () -> Unit) -> Unit = { loadingScreen(it) },
    val onboarding: NavGraphBuilder.(OnboardingCallbacks) -> Unit = { onboardingScreen(onFinished = it.onFinished) },
    val projects: NavGraphBuilder.(ProjectsCallbacks) -> Unit = {
        projectsScreen(
            onNewProject = it.onNewProject,
            onOpenProject = it.onOpenProject,
            onOpenLessons = it.onOpenLessons,
            onOpenSettings = it.onOpenSettings,
            onFeatureDisabled = it.onFeatureDisabled,
        )
    },
    val newProject: NavGraphBuilder.(NewProjectCallbacks) -> Unit = {
        newProjectScreen(onClose = it.onClose, onOpenProject = it.onOpenProject)
    },
    val settings: NavGraphBuilder.(SettingsCallbacks) -> Unit = {
        settingsScreen(onBack = it.onBack, onRestoreFile = it.onRestoreFile)
    },
    val editor: NavGraphBuilder.(EditorCallbacks) -> Unit = {
        editorScreen(
            onBack = it.onBack,
            onDisabled = it.onDisabled,
            onExport = it.onExport,
            onLessonDone = it.onLessonDone,
        )
    },
    val sample: NavGraphBuilder.() -> Unit = { sampleScreen() },
    val lessons: NavGraphBuilder.(LessonsCallbacks) -> Unit = {
        lessonsScreen(onOpenLesson = it.onOpenLesson, onComingSoon = it.onComingSoon)
    },
    val lessonDone: NavGraphBuilder.(LessonDoneCallbacks) -> Unit = {
        lessonDoneScreen(
            onClose = it.onClose,
            onOpenLesson = it.onOpenLesson,
            onExport = it.onExport,
            onComingSoon = it.onComingSoon,
        )
    },
    val export: NavGraphBuilder.(ExportCallbacks) -> Unit = { exportScreen(onClose = it.onClose) },
)
