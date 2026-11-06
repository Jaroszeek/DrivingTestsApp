package pl.prawko.prestige.ui.exam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import pl.prawko.prestige.BuildConfig
import pl.prawko.prestige.R
import pl.prawko.prestige.domain.model.ExamConfig
import pl.prawko.prestige.domain.model.ExamVariant
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.ui.components.BadgeTone
import pl.prawko.prestige.ui.components.CardHeader
import pl.prawko.prestige.ui.components.GlassBadge
import pl.prawko.prestige.ui.components.GlassCard
import pl.prawko.prestige.ui.components.ScreenColumn
import pl.prawko.prestige.ui.components.ScreenTitle
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.Sizes
import pl.prawko.prestige.ui.theme.Spacing
import javax.inject.Inject

@HiltViewModel
class ExamSetupViewModel @Inject constructor(questions: QuestionRepository) : ViewModel() {
    val config = questions.examConfig().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExamConfig.DEFAULT)
    val updateRequired = questions.dataInfo().map { it.minAppVersion > BuildConfig.VERSION_CODE }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
}

@Composable
fun ExamSetupScreen(onStart: (ExamVariant) -> Unit, vm: ExamSetupViewModel = hiltViewModel()) {
    val config by vm.config.collectAsStateWithLifecycle()
    val updateRequired by vm.updateRequired.collectAsStateWithLifecycle()
    ExamSetupContent(config, updateRequired, onStart)
}

@Composable
fun ExamSetupContent(config: ExamConfig, updateRequired: Boolean, onStart: (ExamVariant) -> Unit) {
    ScreenColumn {
        ScreenTitle(stringResource(R.string.exam_setup_title), Modifier.padding(top = Spacing.xl), small = true)
        // Zakładka Egzamin otwiera się pierwsza, więc tu stoi baner o nowej wersji.
        if (updateRequired) {
            GlassCard(Modifier.fillMaxWidth()) {
                CardHeader(R.drawable.ic_sync, stringResource(R.string.update_title))
                Text(stringResource(R.string.update_banner), color = Palette.TextSecondary, style = AppType.bodySmall)
            }
        }
        for (variant in ExamVariant.entries) {
            val v = config.variant(variant)
            GlassCard(Modifier.fillMaxWidth(), onClick = { onStart(variant) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        if (variant == ExamVariant.FULL) GlassBadge(stringResource(R.string.variant_official), tone = BadgeTone.Accent)
                        Text(stringResource(variant.title), style = AppType.headline)
                        Text(
                            stringResource(
                                R.string.variant_details,
                                pluralStringResource(R.plurals.questions, v.questionCount, v.questionCount),
                                v.maxPoints,
                                v.passPoints,
                                config.totalTimeSeconds / 60,
                            ),
                            color = Palette.TextSecondary,
                            style = AppType.label,
                        )
                    }
                    Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(Sizes.Icon), tint = Palette.TextTertiary)
                }
            }
        }
        Text(
            stringResource(R.string.exam_setup_hint),
            Modifier.padding(horizontal = Spacing.xs),
            color = Palette.TextSecondary,
            style = AppType.bodySmall,
        )
    }
}

/** Nazwa wariantu do wyświetlenia. */
val ExamVariant.title
    get() = when (this) {
        ExamVariant.FULL -> R.string.variant_full
        ExamVariant.BASIC_ONLY -> R.string.variant_basic
        ExamVariant.SPEC_ONLY -> R.string.variant_spec
    }
