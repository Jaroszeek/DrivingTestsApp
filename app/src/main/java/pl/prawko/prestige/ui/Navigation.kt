package pl.prawko.prestige.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable
import pl.prawko.prestige.domain.model.ExamVariant
import pl.prawko.prestige.ui.exam.ExamResultScreen
import pl.prawko.prestige.ui.exam.ExamReviewScreen
import pl.prawko.prestige.ui.exam.ExamScreen
import pl.prawko.prestige.ui.exam.ExamSetupScreen
import pl.prawko.prestige.ui.home.HomeScreen
import pl.prawko.prestige.ui.onboarding.OnboardingScreen
import pl.prawko.prestige.ui.route.RouteScreen
import pl.prawko.prestige.ui.route.RouteSetupScreen
import pl.prawko.prestige.ui.route.RouteSummaryScreen
import pl.prawko.prestige.ui.settings.SettingsScreen

/** Bezpieczne typy tras (kotlinx.serialization). */
object Screen {
    @Serializable data object Onboarding
    @Serializable data object Home
    @Serializable data object ExamSetup
    @Serializable data class Exam(val variant: ExamVariant)
    @Serializable data class ExamResult(val resultId: Long)
    @Serializable data class ExamReview(val resultId: Long)
    @Serializable data object RouteSetup
    @Serializable data class Route(val pool: String, val timer: Boolean)
    @Serializable data class RouteSummary(
        val km: Int,
        val accuracy: Int,
        val bestStreak: Int,
        val record: Int,
        val newRecord: Boolean,
    )
    @Serializable data object Settings
}

private const val ANIM = 300

@Composable
fun AppNavHost(start: Any, nav: NavHostController = rememberNavController()) {
    NavHost(
        navController = nav,
        startDestination = start,
        enterTransition = { fadeIn(tween(ANIM)) + slideInHorizontally(tween(ANIM)) { it / 8 } },
        exitTransition = { fadeOut(tween(ANIM)) },
        popEnterTransition = { fadeIn(tween(ANIM)) },
        popExitTransition = { fadeOut(tween(ANIM)) + slideOutHorizontally(tween(ANIM)) { it / 8 } },
    ) {
        composable<Screen.Onboarding> {
            OnboardingScreen(onDone = { nav.navigate(Screen.Home) { popUpTo(Screen.Onboarding) { inclusive = true } } })
        }
        composable<Screen.Home> {
            HomeScreen(
                onExam = { nav.navigate(Screen.Exam(it)) },
                onExamSetup = { nav.navigate(Screen.ExamSetup) },
                onRoute = { nav.navigate(Screen.RouteSetup) },
                onSettings = { nav.navigate(Screen.Settings) },
            )
        }
        composable<Screen.ExamSetup> {
            ExamSetupScreen(onBack = nav::popBackStack, onStart = { nav.navigate(Screen.Exam(it)) })
        }
        composable<Screen.Exam> {
            ExamScreen(
                // Wynik zastępuje egzamin, żeby „wstecz” nie wracało do zakończonego egzaminu.
                onFinished = { id -> nav.navigate(Screen.ExamResult(id)) { popUpTo<Screen.Exam> { inclusive = true } } },
                onExit = { nav.popBackStack() },
            )
        }
        composable<Screen.ExamResult> { entry ->
            val id = entry.toRoute<Screen.ExamResult>().resultId
            ExamResultScreen(
                onReview = { nav.navigate(Screen.ExamReview(id)) },
                onNewExam = { nav.navigate(Screen.ExamSetup) { popUpTo(Screen.Home) } },
                onHome = { nav.popBackStack(Screen.Home, inclusive = false) },
            )
        }
        composable<Screen.ExamReview> { ExamReviewScreen(onBack = nav::popBackStack) }
        composable<Screen.RouteSetup> {
            RouteSetupScreen(onBack = nav::popBackStack, onStart = { pool, timer -> nav.navigate(Screen.Route(pool.name, timer)) })
        }
        composable<Screen.Route> {
            RouteScreen(onEnd = { summary -> nav.navigate(summary) { popUpTo(Screen.RouteSetup) } })
        }
        composable<Screen.RouteSummary> { entry ->
            RouteSummaryScreen(
                summary = entry.toRoute(),
                onAgain = { nav.popBackStack(Screen.RouteSetup, inclusive = false) },
                onHome = { nav.popBackStack(Screen.Home, inclusive = false) },
            )
        }
        composable<Screen.Settings> { SettingsScreen(onBack = nav::popBackStack) }
    }
}
