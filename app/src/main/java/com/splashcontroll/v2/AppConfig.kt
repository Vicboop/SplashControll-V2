package com.splashcontroll.v2

object AppConfig {
    val apiBaseUrl: String get() = BuildConfig.API_BASE_URL
    val teamShareBaseUrl: String get() = BuildConfig.TEAM_SHARE_BASE_URL
    val showDemoCodes: Boolean get() = BuildConfig.SHOW_DEMO_CODES
    val appEnv: String get() = BuildConfig.APP_ENV
    val appName: String get() = BuildConfig.APP_NAME
    val isProduction: Boolean get() = appEnv == "production"
    val githubUpdateRepo: String get() = BuildConfig.GITHUB_UPDATE_REPO.trim()
    val versionName: String get() = BuildConfig.VERSION_NAME
    val versionCode: Int get() = BuildConfig.VERSION_CODE
}
