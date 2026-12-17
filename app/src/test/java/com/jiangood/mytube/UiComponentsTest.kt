package com.jiangood.mytube

import androidx.compose.ui.unit.dp
import com.jiangood.mytube.ui.components.compactThumbnailWidth
import com.jiangood.mytube.ui.components.responsiveColumns
import com.jiangood.mytube.ui.components.watchedFractionOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UiComponentsTest {

    @Test
    fun watchedFractionClampsAndIgnoresUnknownDuration() {
        assertEquals(0.5f, watchedFractionOf(30_000L, 60L) ?: 0f, 0.0001f)
        assertEquals(1f, watchedFractionOf(120_000L, 60L) ?: 0f, 0.0001f)
        assertNull(watchedFractionOf(30_000L, 0L))
        assertNull(watchedFractionOf(null, 60L))
    }

    @Test
    fun compactThumbnailWidthScalesAndClamps() {
        assertEquals(112f, compactThumbnailWidth(200.dp).value, 0.01f)
        assertEquals(136.8f, compactThumbnailWidth(360.dp).value, 0.01f)
        assertEquals(176f, compactThumbnailWidth(800.dp).value, 0.01f)
    }

    @Test
    fun responsiveColumnsFollowsBreakpoints() {
        assertEquals(1, responsiveColumns(599.dp))
        assertEquals(2, responsiveColumns(600.dp))
        assertEquals(3, responsiveColumns(1000.dp))
    }
}
