package pl.prawko.prestige.ui.route

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import pl.prawko.prestige.R
import pl.prawko.prestige.ui.Screen
import pl.prawko.prestige.ui.components.BadgeTone
import pl.prawko.prestige.ui.components.GlassBadge
import pl.prawko.prestige.ui.components.GlassButton
import pl.prawko.prestige.ui.components.GlassButtonStyle
import pl.prawko.prestige.ui.components.GlassCard
import pl.prawko.prestige.ui.components.ScreenColumn
import pl.prawko.prestige.ui.components.StatCell
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.Spacing

@Composable
fun RouteSummaryScreen(summary: Screen.RouteSummary, onAgain: () -> Unit, onHome: () -> Unit) {
    BackHandler(onBack = onHome)
    ScreenColumn(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.route_summary_title), Modifier.padding(top = Spacing.xl), style = AppType.display)
        Row(Modifier.padding(top = Spacing.l), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(
                summary.km.toString(),
                Modifier.alignByBaseline(),
                color = Palette.Accent,
                style = AppType.numberXL.copy(fontSize = AppType.numberXL.fontSize * 1.5f, lineHeight = AppType.numberXL.lineHeight * 1.5f),
            )
            Text(stringResource(R.string.km_unit), Modifier.alignByBaseline(), style = AppType.headline)
        }
        if (summary.newRecord) GlassBadge(stringResource(R.string.route_new_record), tone = BadgeTone.Accent)
        GlassCard(Modifier.fillMaxWidth().padding(top = Spacing.l)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                StatCell(stringResource(R.string.percent_value, summary.accuracy), stringResource(R.string.route_summary_accuracy), Modifier.weight(1f))
                StatCell(summary.bestStreak.toString(), stringResource(R.string.route_summary_streak), Modifier.weight(1f))
                StatCell(stringResource(R.string.km_value, summary.record), stringResource(R.string.stat_record), Modifier.weight(1f))
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            GlassButton(stringResource(R.string.route_again), onAgain, Modifier.fillMaxWidth())
            GlassButton(stringResource(R.string.go_home), onHome, Modifier.fillMaxWidth(), GlassButtonStyle.Secondary)
        }
    }
}
