package pl.prawko.prestige.ui.exam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import pl.prawko.prestige.R
import pl.prawko.prestige.domain.model.ExamConfig
import pl.prawko.prestige.domain.model.ExamVariant
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.ui.components.GoldCard
import pl.prawko.prestige.ui.components.ScreenHeader
import pl.prawko.prestige.ui.theme.Gap
import pl.prawko.prestige.ui.theme.Gold
import pl.prawko.prestige.ui.theme.ScreenPadding
import pl.prawko.prestige.ui.theme.TextPrimary
import pl.prawko.prestige.ui.theme.TextSecondary
import javax.inject.Inject

@HiltViewModel
class ExamSetupViewModel @Inject constructor(questions: QuestionRepository) : ViewModel() {
    val config = questions.examConfig().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExamConfig.DEFAULT)
}

@Composable
fun ExamSetupScreen(onBack: () -> Unit, onStart: (ExamVariant) -> Unit, vm: ExamSetupViewModel = hiltViewModel()) {
    val config by vm.config.collectAsStateWithLifecycle()
    ExamSetupContent(config, onBack, onStart)
}

@Composable
fun ExamSetupContent(config: ExamConfig, onBack: () -> Unit, onStart: (ExamVariant) -> Unit) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(Gap),
    ) {
        ScreenHeader(stringResource(R.string.exam_setup_title), onBack)
        for (variant in ExamVariant.entries) {
            val v = config.variant(variant)
            val name = when (variant) {
                ExamVariant.FULL -> R.string.variant_full
                ExamVariant.BASIC_ONLY -> R.string.variant_basic
                ExamVariant.SPEC_ONLY -> R.string.variant_spec
            }
            GoldCard(
                Modifier.fillMaxWidth(),
                onClick = { onStart(variant) },
                borderColor = Gold.copy(alpha = if (variant == ExamVariant.FULL) 0.6f else 0.25f),
            ) {
                Text(stringResource(name), style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Text(
                    stringResource(R.string.variant_details, v.questionCount, v.maxPoints, v.passPoints, config.totalTimeSeconds / 60),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Text(
            stringResource(R.string.exam_setup_hint),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
    }
}
