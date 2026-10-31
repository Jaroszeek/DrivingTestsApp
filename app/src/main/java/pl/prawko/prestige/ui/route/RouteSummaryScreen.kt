package pl.prawko.prestige.ui.route

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.prawko.prestige.R
import pl.prawko.prestige.ui.Screen
import pl.prawko.prestige.ui.components.GoldCard
import pl.prawko.prestige.ui.components.PrimaryButton
import pl.prawko.prestige.ui.components.SecondaryButton
import pl.prawko.prestige.ui.theme.Gap
import pl.prawko.prestige.ui.theme.Gold
import pl.prawko.prestige.ui.theme.GoldLight
import pl.prawko.prestige.ui.theme.ScreenPadding
import pl.prawko.prestige.ui.theme.TextPrimary
import pl.prawko.prestige.ui.theme.TextSecondary

@Composable
fun RouteSummaryScreen(summary: Screen.RouteSummary, onAgain: () -> Unit, onHome: () -> Unit) {
    BackHandler(onBack = onHome)
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Gap),
    ) {
        Text(stringResource(R.string.route_summary_title), style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                summary.km.toString(),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 96.sp, lineHeight = 100.sp),
                color = GoldLight,
            )
            Text(
                stringResource(R.string.km_unit),
                style = MaterialTheme.typography.headlineMedium,
                color = Gold,
                modifier = Modifier.padding(start = 8.dp, bottom = 16.dp),
            )
        }
        if (summary.newRecord) NewRecordBadge()
        GoldCard(Modifier.fillMaxWidth()) {
            SummaryRow(stringResource(R.string.route_summary_accuracy), stringResource(R.string.percent_value, summary.accuracy))
            SummaryRow(stringResource(R.string.route_summary_streak), summary.bestStreak.toString())
            SummaryRow(stringResource(R.string.route_summary_record), stringResource(R.string.km_value, summary.record))
        }
        Spacer(Modifier.height(8.dp))
        PrimaryButton(stringResource(R.string.route_again), onAgain)
        SecondaryButton(stringResource(R.string.go_home), onHome)
    }
}

/** Delikatnie pulsujący złoty napis przy nowym rekordzie. */
@Composable
private fun NewRecordBadge() {
    val t by rememberInfiniteTransition(label = "record").animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "recordPulse",
    )
    Text(
        stringResource(R.string.route_new_record),
        style = MaterialTheme.typography.headlineSmall,
        color = Gold,
        modifier = Modifier.graphicsLayer {
            alpha = t
            scaleX = 0.95f + t * 0.05f
            scaleY = 0.95f + t * 0.05f
        },
    )
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
    }
}
