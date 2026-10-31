package pl.prawko.prestige.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pl.prawko.prestige.R
import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.ui.theme.Gap
import pl.prawko.prestige.ui.theme.TextPrimary

/** Treść pytania i karty odpowiedzi. [media] to gotowy MediaView albo nic. */
@Composable
fun QuestionBody(
    question: Question,
    stateOf: (String) -> AnswerState,
    onAnswer: (String) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    media: @Composable () -> Unit = {},
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Gap)) {
        if (question.mediaUrl != null) media()
        Text(question.text, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
        if (question.type == QuestionType.BASIC) {
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                for ((key, label) in listOf("T" to R.string.answer_yes, "N" to R.string.answer_no)) {
                    AnswerCard(
                        label = stringResource(label),
                        text = null,
                        state = stateOf(key),
                        onClick = { onAnswer(key) },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).height(88.dp),
                    )
                }
            }
        } else {
            question.answers.orEmpty().toSortedMap().forEach { (key, text) ->
                AnswerCard(key, text, stateOf(key), { onAnswer(key) }, Modifier.fillMaxWidth(), enabled)
            }
        }
    }
}

/** Pobiera z wyprzedzeniem media kolejnych pytań. */
@Composable
fun PrefetchEffect(upcoming: List<Question>) {
    val cache = LocalMediaCache.current ?: return
    LaunchedEffect(upcoming.map { it.id }) {
        upcoming.forEach { q ->
            val url = q.mediaUrl ?: return@forEach
            q.mediaType?.let { cache.prefetch(url, it) }
        }
    }
}
