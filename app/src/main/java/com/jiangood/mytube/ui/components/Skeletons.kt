package com.jiangood.mytube.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Static placeholder shown while a video list is loading. It mirrors the
 * compact horizontal card layout so the content does not jump when the videos
 * arrive, and it is hidden from screen readers.
 */
@Composable
fun VideoListSkeleton(
    modifier: Modifier = Modifier,
    itemCount: Int = 8,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics { },
        contentPadding = PaddingValues(vertical = 4.dp),
        userScrollEnabled = false,
    ) {
        items(itemCount) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val thumbnailWidth = compactThumbnailWidth(maxWidth)
                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    SkeletonBlock(
                        modifier = Modifier
                            .width(thumbnailWidth)
                            .aspectRatio(16f / 9f),
                        corner = 10.dp,
                    )
                    Column(
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .weight(1f),
                    ) {
                        Spacer(modifier = Modifier.height(2.dp))
                        SkeletonBlock(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .height(16.dp),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        SkeletonBlock(
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .height(16.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        SkeletonBlock(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(12.dp),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        SkeletonBlock(
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .height(12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkeletonBlock(
    modifier: Modifier,
    corner: Dp = 4.dp,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    )
}
