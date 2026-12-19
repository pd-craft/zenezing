package com.pdcraft.zenezing.ui.settings

/** App metadata supplied by the platform shell (`androidApp`: launcher `app_name`, `BuildConfig.VERSION_NAME` / `VERSION_CODE`). */
data class AppInfo(
    val appName: String,
    val versionName: String,
    val versionCode: Int,
)
