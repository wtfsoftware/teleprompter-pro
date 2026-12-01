package com.teleprompterpro.feature.nav

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.teleprompterpro.feature.editor.EditorScreen
import com.teleprompterpro.feature.editor.EditorViewModel
import com.teleprompterpro.feature.list.ScriptListScreen
import com.teleprompterpro.feature.settings.SettingsScreen

object Routes {
    const val LIST = "list"
    const val SETTINGS = "settings"
    const val EDITOR = "editor/{${EditorViewModel.ARG_ID}}"

    fun editor(id: Long) = "editor/$id"
}

@Composable
fun AppNav() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.LIST) {
        composable(Routes.LIST) {
            ScriptListScreen(
                onOpenScript = { id -> navController.navigate(Routes.editor(id)) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(
            route = Routes.EDITOR,
            arguments = listOf(
                navArgument(EditorViewModel.ARG_ID) {
                    type = NavType.LongType
                    defaultValue = 0L
                },
            ),
        ) {
            EditorScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
