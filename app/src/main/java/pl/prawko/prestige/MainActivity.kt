package pl.prawko.prestige

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pl.prawko.prestige.data.media.MediaCache
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.ui.AppNavHost
import pl.prawko.prestige.ui.Screen
import pl.prawko.prestige.ui.components.AuroraBackground
import pl.prawko.prestige.ui.components.LocalMediaCache
import pl.prawko.prestige.ui.theme.PrestigeTheme
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var mediaCache: MediaCache
    @Inject lateinit var questions: QuestionRepository

    // Aplikacja jest tylko po polsku. Bez tego na telefonie po angielsku byłoby „1748 pytania”
    // zamiast „1748 pytań” (odmiana liczebników zależy od języka systemu).
    override fun attachBaseContext(newBase: Context) {
        val config = Configuration(newBase.resources.configuration).apply { setLocale(Locale.forLanguageTag("pl")) }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        // Ekran startowy trzyma się, dopóki nie wiemy, czy są już dane lokalne.
        var start: Any? by mutableStateOf(null)
        lifecycleScope.launch {
            start = if (questions.hasData().first()) Screen.Home else Screen.Onboarding
        }
        splash.setKeepOnScreenCondition { start == null }

        setContent {
            PrestigeTheme {
                CompositionLocalProvider(LocalMediaCache provides mediaCache) {
                    // Zorza leży pod wszystkimi ekranami, więc przejścia między nimi jej nie przerywają.
                    Box(Modifier.fillMaxSize()) {
                        AuroraBackground(Modifier.fillMaxSize())
                        start?.let { AppNavHost(it) }
                    }
                }
            }
        }
    }
}
