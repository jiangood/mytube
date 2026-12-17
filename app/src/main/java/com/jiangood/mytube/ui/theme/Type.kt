package com.jiangood.mytube.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.unit.sp

private val DefaultTypography = Typography()

val MyTubeTypography = DefaultTypography.copy(
    // Keep the system CJK font for proper Chinese glyph coverage, while making
    // the smallest labels readable for metadata, actions and badges.
    labelSmall = DefaultTypography.labelSmall.copy(
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)
