package com.jiangood.mytube.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jiangood.mytube.R

/**
 * Offers the two ways to share a video: its YouTube link or the downloaded
 * local file when one is available.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareVideoSheet(
    title: String,
    onShareLink: () -> Unit,
    onShareLocal: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.share),
                modifier = Modifier.padding(horizontal = 20.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = title,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.share_link)) },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                    )
                },
                modifier = Modifier.clickable(role = Role.Button, onClick = onShareLink),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.share_local_video)) },
                supportingContent = { Text(stringResource(R.string.share_local_video_hint)) },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                    )
                },
                modifier = Modifier.clickable(role = Role.Button, onClick = onShareLocal),
            )
        }
    }
}
