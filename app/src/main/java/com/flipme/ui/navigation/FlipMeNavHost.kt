package com.flipme.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.flipme.ui.browser.CardBrowserScreen
import com.flipme.ui.decks.DeckListScreen
import com.flipme.ui.editor.NoteEditorScreen
import com.flipme.ui.guide.GuideScreen
import com.flipme.ui.library.GitHubLibraryScreen
import com.flipme.ui.quiz.QuizScreen
import com.flipme.ui.reviewer.ReviewerScreen
import com.flipme.ui.settings.SettingsScreen
import com.flipme.ui.stats.StatsScreen

object Routes {
    const val DECKS = "decks"
    const val BROWSE = "browse"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val GUIDE = "guide"
    const val LIBRARY = "library"
    const val REVIEWER = "reviewer/{deckId}"
    const val QUIZ = "quiz/{deckId}"
    const val EDITOR = "editor?deckId={deckId}&noteId={noteId}"

    fun reviewer(deckId: Long) = "reviewer/$deckId"
    fun quiz(deckId: Long) = "quiz/$deckId"
    fun editor(deckId: Long = -1L, noteId: Long = -1L) = "editor?deckId=$deckId&noteId=$noteId"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomNavTab(Routes.DECKS, "Bộ thẻ", Icons.Outlined.Style),
    BottomNavTab(Routes.BROWSE, "Duyệt thẻ", Icons.Outlined.Search),
    BottomNavTab(Routes.STATS, "Thống kê", Icons.Outlined.BarChart),
    BottomNavTab(Routes.SETTINGS, "Cài đặt", Icons.Outlined.Settings)
)

@Composable
fun FlipMeAppScaffold() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = bottomTabs.any { tab ->
        currentDestination?.hierarchy?.any { it.route == tab.route } == true
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomTabs.forEach { tab ->
                        val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.DECKS,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable(Routes.DECKS) {
                DeckListScreen(
                    onOpenDeck = { deckId -> navController.navigate(Routes.reviewer(deckId)) },
                    onStartQuiz = { deckId -> navController.navigate(Routes.quiz(deckId)) },
                    onAddCard = { deckId -> navController.navigate(Routes.editor(deckId = deckId)) },
                    onOpenLibrary = { navController.navigate(Routes.LIBRARY) },
                    onOpenGuide = { navController.navigate(Routes.GUIDE) }
                )
            }
            composable(Routes.BROWSE) {
                CardBrowserScreen(
                    onEditNote = { noteId, deckId ->
                        navController.navigate(Routes.editor(deckId = deckId, noteId = noteId))
                    }
                )
            }
            composable(Routes.STATS) {
                StatsScreen()
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onOpenLibrary = { navController.navigate(Routes.LIBRARY) },
                    onOpenGuide = { navController.navigate(Routes.GUIDE) }
                )
            }
            composable(Routes.GUIDE) {
                GuideScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Routes.LIBRARY) {
                GitHubLibraryScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = Routes.REVIEWER,
                arguments = listOf(navArgument("deckId") { type = NavType.LongType })
            ) {
                ReviewerScreen(
                    onBack = { navController.popBackStack() },
                    onEditNote = { noteId, deckId ->
                        navController.navigate(Routes.editor(deckId = deckId, noteId = noteId))
                    }
                )
            }
            composable(
                route = Routes.QUIZ,
                arguments = listOf(navArgument("deckId") { type = NavType.LongType })
            ) {
                QuizScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = Routes.EDITOR,
                arguments = listOf(
                    navArgument("deckId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                    navArgument("noteId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    }
                )
            ) {
                NoteEditorScreen(
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
