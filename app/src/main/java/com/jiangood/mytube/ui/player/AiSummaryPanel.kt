package com.jiangood.mytube.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jiangood.mytube.R
import com.jiangood.mytube.ai.SummaryFailure
import com.jiangood.mytube.ai.SummaryStage

@Composable
fun AiSummaryPanel(
    summary: String?,
    loading: Boolean,
    error: SummaryFailure?,
    configured: Boolean,
    requested: Boolean,
    stage: SummaryStage?,
    partial: String,
    onGenerate: (force: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.ai_summary),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (summary != null && !loading) {
                TextButton(onClick = { onGenerate(true) }) {
                    Text(stringResource(R.string.ai_summary_regenerate))
                }
            }
        }

        when {
            !configured -> {
                Text(
                    text = stringResource(R.string.ai_summary_not_configured),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            loading -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                        Text(
                            text = stringResource(summaryStageText(stage)),
                            modifier = Modifier.padding(start = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (partial.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SelectionContainer {
                                Text(
                                    text = partial,
                                    modifier = Modifier.padding(16.dp),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }

            summary != null -> {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SelectionContainer {
                        Text(
                            text = summary,
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            error != null -> {
                Text(
                    text = summaryErrorMessage(error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = { onGenerate(true) }) {
                    Text(stringResource(R.string.retry))
                }
            }

            requested -> {
                // The request finished without a summary and without an error
                // (for example after cancellation); offer another attempt.
                Text(
                    text = stringResource(R.string.ai_summary_error_unknown),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = { onGenerate(true) }) {
                    Text(stringResource(R.string.retry))
                }
            }

            else -> {
                Text(
                    text = stringResource(R.string.ai_summary_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Box {
                    Button(onClick = { onGenerate(false) }) {
                        Text(stringResource(R.string.ai_summary_generate))
                    }
                }
            }
        }
    }
}

@Composable
private fun summaryStageText(stage: SummaryStage?): Int = when (stage) {
    SummaryStage.FETCHING_TRANSCRIPT -> R.string.ai_summary_stage_transcript
    SummaryStage.GENERATING -> R.string.ai_summary_stage_request
    SummaryStage.STREAMING -> R.string.ai_summary_stage_streaming
    null -> R.string.ai_summary_loading
}

@Composable
private fun summaryErrorMessage(failure: SummaryFailure): String = stringResource(
    when (failure) {
        SummaryFailure.NOT_CONFIGURED -> R.string.ai_summary_error_not_configured
        SummaryFailure.UNAUTHORIZED -> R.string.ai_summary_error_auth
        SummaryFailure.FORBIDDEN -> R.string.ai_summary_error_forbidden
        SummaryFailure.RATE_LIMITED -> R.string.ai_summary_error_rate_limited
        SummaryFailure.NETWORK -> R.string.ai_summary_error_network
        SummaryFailure.SERVICE -> R.string.ai_summary_error_service
        SummaryFailure.EMPTY -> R.string.ai_summary_error_empty
        SummaryFailure.NO_TRANSCRIPT -> R.string.ai_summary_error_no_transcript
        SummaryFailure.UNKNOWN -> R.string.ai_summary_error_unknown
    },
)
