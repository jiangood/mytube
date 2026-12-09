package com.jiangood.mytube

import com.jiangood.mytube.update.UpdateChecker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun detectsNewerVersions() {
        assertTrue(UpdateChecker.isNewer("1.8.0", "1.7.0"))
        assertTrue(UpdateChecker.isNewer("2.0.0", "1.9.9"))
        assertTrue(UpdateChecker.isNewer("1.7.1", "1.7.0"))
    }

    @Test
    fun ignoresSameOrOlderVersions() {
        assertFalse(UpdateChecker.isNewer("1.7.0", "1.7.0"))
        assertFalse(UpdateChecker.isNewer("1.6.9", "1.7.0"))
        assertFalse(UpdateChecker.isNewer("1.7.0-dev", "1.7.0"))
    }
}
