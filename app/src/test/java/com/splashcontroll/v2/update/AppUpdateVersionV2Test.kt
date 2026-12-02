package com.splashcontroll.v2.update

import org.junit.Assert.*
import org.junit.Test

class AppUpdateVersionV2Test {
    @Test
    fun versionComparisonWorksForV2SemanticVersions() {
        assertTrue(isNewerVersion("v2.1.0", "2.0.0"))
        assertTrue(isNewerVersion("2.0.1", "2.0.0"))
        assertFalse(isNewerVersion("2.0.0", "2.0.0"))
        assertFalse(isNewerVersion("1.9.9", "2.0.0"))
    }

    @Test
    fun apkDownloadHostAllowListIsStrict() {
        assertTrue(isAllowedApkDownloadUrl("https://github.com/user/repo/releases/download/v2.1.0/app-v2-release.apk"))
        assertFalse(isAllowedApkDownloadUrl("http://github.com/user/repo/releases/download/v2.1.0/app.apk"))
        assertFalse(isAllowedApkDownloadUrl("https://attacker.test/app.apk"))
    }
}
