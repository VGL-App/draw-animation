package com.vgl.draw.animation.feature.projects.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A stand-in for the Settings screen of T-017. */
@Serializable
internal data object TestSettingsDestination

/**
 * [restoreBackupInProjects] on a real [NavHost] (plan T-013, section 4): the list receives the request once, through
 * [restoreRequests] and [clearRestoreRequest], as `projectsScreen` passes them to the route.
 */
@RunWith(AndroidJUnit4::class)
class ProjectsNavigationTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var navController: NavHostController
    private val received = mutableListOf<String>()
    private var projectsEntry: NavBackStackEntry? = null

    private fun show(withList: Boolean) {
        composeRule.setContent {
            navController = rememberNavController()
            NavHost(
                navController = navController,
                startDestination = if (withList) ProjectsDestination else TestSettingsDestination,
            ) {
                if (withList) {
                    composable<ProjectsDestination> { entry ->
                        projectsEntry = entry
                        val request by entry.restoreRequests.collectAsState()
                        LaunchedEffect(request) {
                            val uri = request ?: return@LaunchedEffect
                            entry.clearRestoreRequest()
                            received += uri
                        }
                    }
                }
                composable<TestSettingsDestination> {}
            }
        }
        composeRule.waitForIdle()
    }

    private fun onSettings(): Boolean = navController.currentDestination?.hasRoute<TestSettingsDestination>() == true

    @Test
    fun restoreBackupInProjects_deliversOnce() {
        show(withList = true)
        composeRule.runOnIdle { navController.navigate(TestSettingsDestination) }
        composeRule.waitForIdle()
        assertTrue(onSettings())
        assertEquals(emptyList<String>(), received)

        var returned = false
        composeRule.runOnIdle { returned = navController.restoreBackupInProjects("content://t/9") }
        composeRule.waitForIdle()

        assertTrue(returned)
        assertTrue(navController.currentDestination?.hasRoute<ProjectsDestination>() == true)
        assertEquals(listOf("content://t/9"), received)
        assertNull(projectsEntry!!.savedStateHandle.get<String>(RESTORE_REQUEST_KEY))
        assertEquals(1, navController.currentBackStack.value.count { it.destination.hasRoute<ProjectsDestination>() })
    }

    @Test
    fun restoreBackupInProjects_listGone_returnsFalse() {
        show(withList = false)
        assertTrue(onSettings())
        var returned = true
        composeRule.runOnIdle { returned = navController.restoreBackupInProjects("content://t/9") }
        composeRule.waitForIdle()
        assertFalse(returned)
        assertTrue(onSettings())
        assertEquals(emptyList<String>(), received)
    }
}
