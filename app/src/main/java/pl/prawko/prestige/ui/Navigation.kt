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
import pl.prawko.prestige.ui.base.QuestionDetailScreen
import pl.prawko.prestige.ui.exam.ExamResultScreen
import pl.prawko.prestige.ui.exam.ExamReviewScreen
import pl.prawko.prestige.ui.exam.ExamScreen
import pl.prawko.prestige.ui.home.HomeScreen
import pl.prawko.prestige.ui.onboarding.OnboardingScreen
import pl.prawko.prestige.ui.route.RouteScreen
import pl.prawko.prestige.ui.route.RouteSummaryScreen
import pl.prawko.prestige.ui.settings.SettingsScreen

/** Bezpieczne typy tras (kotlinx.serialization). */
object Screen {
    @Serializable data object Onboarding
    /** Zakładki Egzamin, Trasa, Statystyki i Baza z paskiem nawigacji. */
    @Serializable data object Home
    @Serializable data class Exam(val variant: ExamVariant)
    @Serializable data class ExamResult(val resultId: Long)
    @Serializable data class ExamReview(val resultId: Long)
    @Serializable data class Route(val pool: String, val timer: Boolean)
    @Serializable data class RouteSummary(
        // Pula i licznik, żeby „Nowa trasa” ruszyła od razu z tymi samymi ustawieniami.
        val pool: String,
        val timer: Boolean,
        val km: Int,
        val accuracy: Int,
        val bestStreak: Int,
        val record: Int,
        val newRecord: Boolean,
    )
    @Serializable data object Settings
    @Serializable data class QuestionDetail(val id: Int)
}

private const val ANIM = 300

@Composable
fun AppNavHost(start: Any, nav: NavHostController = rememberNavController()) {
    val home = { nav.popBackStack(Screen.Home, inclusive = false) }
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
                onRoute = { pool, timer -> nav.navigate(Screen.Route(pool.name, timer)) },
                onSettings = { nav.navigate(Screen.Settings) },
                onQuestion = { nav.navigate(Screen.QuestionDetail(it)) },
            )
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
            // Zakładka Egzamin z wyborem wariantu jest ekranem głównym, więc „Nowy egzamin” po prostu do niej wraca.
            ExamResultScreen(onReview = { nav.navigate(Screen.ExamReview(id)) }, onDone = { home() })
        }
        composable<Screen.ExamReview> { ExamReviewScreen(onBack = nav::popBackStack) }
        composable<Screen.Route> {
            RouteScreen(onEnd = { summary -> nav.navigate(summary) { popUpTo(Screen.Home) } })
        }
        composable<Screen.RouteSummary> { entry ->
            val summary = entry.toRoute<Screen.RouteSummary>()
            RouteSummaryScreen(
                summary = summary,
                onAgain = { nav.navigate(Screen.Route(summary.pool, summary.timer)) { popUpTo(Screen.Home) } },
                onHome = { home() },
            )
        }
        composable<Screen.Settings> { SettingsScreen(onBack = nav::popBackStack) }
        composable<Screen.QuestionDetail> { QuestionDetailScreen(onBack = nav::popBackStack) }
    }
}
