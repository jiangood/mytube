package com.jiangood.mytube.ui.player

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jiangood.mytube.data.model.SubtitleCue

@Composable
fun SubtitleArticleContent(
    cues: List<SubtitleCue>,
    modifier: Modifier = Modifier,
) {
    val article = remember(cues) { SubtitleArticleFormatter.format(cues) }
    SelectionContainer {
        Text(
            text = article,
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
        )
    }
}
