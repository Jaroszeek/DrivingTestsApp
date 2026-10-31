package pl.prawko.prestige

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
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
import pl.prawko.prestige.ui.components.LocalMediaCache
import pl.prawko.prestige.ui.theme.Background
import pl.prawko.prestige.ui.theme.PrestigeTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var mediaCache: MediaCache
    @Inject lateinit var questions: QuestionRepository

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
                    Surface(color = Background, modifier = Modifier.fillMaxSize()) {
                        start?.let { AppNavHost(it) }
                    }
                }
            }
        }
    }
}
