package de.hstre.korrekturspiegel.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import de.hstre.korrekturspiegel.ui.correction.CorrectionScreen
import de.hstre.korrekturspiegel.ui.home.HomeScreen
import de.hstre.korrekturspiegel.ui.printpreview.PrintPreviewScreen
import de.hstre.korrekturspiegel.ui.review.ReviewScreen
import de.hstre.korrekturspiegel.ui.scan.ScanScreen
import de.hstre.korrekturspiegel.ui.settings.SettingsScreen

/** Ziele der Navigation. */
object Routes {
    const val HOME = "home"
    const val SCAN = "scan"
    const val REVIEW = "review"
    const val CORRECTION = "correction"
    const val PRINT_PREVIEW = "printpreview"
    const val SETTINGS = "settings"
}

@Composable
fun KorrekturspiegelNavHost(
    navController: NavHostController = rememberNavController(),
) {
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onNewWork = { navController.navigate(Routes.SCAN) },
                onContinueSession = { navController.navigate(Routes.SCAN) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.SCAN) {
            ScanScreen(
                onBack = { navController.popBackStack() },
                onOcrFinished = {
                    navController.navigate(Routes.REVIEW) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(Routes.REVIEW) {
            ReviewScreen(
                onBack = { navController.popBackStack() },
                onFinished = {
                    navController.popBackStack(Routes.HOME, inclusive = false)
                },
                onOpenCorrection = {
                    navController.navigate(Routes.CORRECTION) { launchSingleTop = true }
                },
                onOpenPrintPreview = {
                    navController.navigate(Routes.PRINT_PREVIEW) { launchSingleTop = true }
                },
            )
        }
        composable(Routes.CORRECTION) {
            CorrectionScreen(
                onBack = { navController.popBackStack() },
                onOpenPrintPreview = {
                    navController.navigate(Routes.PRINT_PREVIEW) { launchSingleTop = true }
                },
            )
        }
        composable(Routes.PRINT_PREVIEW) {
            PrintPreviewScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
