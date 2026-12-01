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
import com.teleprompterpro.feature.prompter.PrompterScreen
import com.teleprompterpro.feature.prompter.PrompterViewModel
import com.teleprompterpro.feature.settings.SettingsScreen

object Routes {
    const val LIST = "list"
    const val SETTINGS = "settings"
    const val EDITOR = "editor/{${EditorViewModel.ARG_ID}}"
    const val PROMPTER = "prompter/{${PrompterViewModel.ARG_ID}}?queue={${PrompterViewModel.ARG_QUEUE}}"

    fun editor(id: Long) = "editor/$id"
    fun prompter(id: Long, queue: List<Long> = emptyList()) =
        "prompter/$id?queue=${queue.joinToString(",")}"
}

@Composable
fun AppNav() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.LIST) {
        composable(Routes.LIST) {
            ScriptListScreen(
                onOpenScript = { id -> navController.navigate(Routes.editor(id)) },
                onPlayScript = { id, queue -> navController.navigate(Routes.prompter(id, queue)) },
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
        composable(
            route = Routes.PROMPTER,
            arguments = listOf(
                navArgument(PrompterViewModel.ARG_ID) {
                    type = NavType.LongType
                    defaultValue = 0L
                },
                navArgument(PrompterViewModel.ARG_QUEUE) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            PrompterScreen(
                onExit = { navController.popBackStack() },
                // Очередь: конец сценария заменяет этот экран следующим, стек не растёт.
                onPlayNext = { ids ->
                    navController.navigate(Routes.prompter(ids.first(), ids.drop(1))) {
                        popUpTo(entry.id) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
