package com.vibemusic.app.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {
    @Test
    fun comparesNumericSemverWithOptionalPrefix() {
        assertTrue(AppUpdateManager.compareSemver("1.4.2", "1.4.1"))
        assertTrue(AppUpdateManager.compareSemver("v1.4.10", "1.4.2"))
        assertTrue(AppUpdateManager.compareSemver("V1.5", "1.4.9"))
        assertFalse(AppUpdateManager.compareSemver("1.4.1", "1.4.1"))
        assertFalse(AppUpdateManager.compareSemver("1.4.0", "1.4.1"))
    }

    @Test
    fun rejectsPrereleaseAndMalformedStrings() {
        assertFalse(AppUpdateManager.compareSemver("1.4.2-beta.1", "1.4.2"))
        assertFalse(AppUpdateManager.compareSemver("1.4.2-rc1", "1.4.1"))
        assertFalse(AppUpdateManager.compareSemver("v1.4.2foo", "1.4.1"))
        assertFalse(AppUpdateManager.compareSemver("", "1.4.1"))
        assertFalse(AppUpdateManager.compareSemver("1", "1.0.0"))
    }
}
