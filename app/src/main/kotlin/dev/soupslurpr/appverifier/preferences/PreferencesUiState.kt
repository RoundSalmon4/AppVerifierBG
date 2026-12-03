package dev.soupslurpr.appverifier.preferences

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

data class PreferencesUiState(
    val showHasMultipleSigners: Boolean = false,
    val databaseStatusDisplayMode: String = "BOTH",
    val showClipboardCheckmark: Boolean = false,
    val showUnverifiedOnly: Boolean = false,
    val unverifiedExcludeUserDb: Boolean = false,
    val defaultSortMode: String = "NAME_ASC",
    val themeMode: String = "SYSTEM",
    val useAmoledTheme: Boolean = false,
    val colorSchemeMode: String = "STANDARD",
    val primaryColor: Int = 0xFF1A237E.toInt(),
    val secondaryColor: Int = 0xFFFFD54F.toInt(),
    val showUnknownInstallSource: Boolean = false,
    val pinApkShareTarget: Boolean = false,
    val showApkInstallButton: Boolean = false,
) {
    object Keys {
        val SHOW_HAS_MULTIPLE_SIGNERS = booleanPreferencesKey("SHOW_HAS_MULTIPLE_SIGNERS")
        val DATABASE_STATUS_DISPLAY_MODE = stringPreferencesKey("DATABASE_STATUS_DISPLAY_MODE")
        val SHOW_CLIPBOARD_CHECKMARK = booleanPreferencesKey("SHOW_CLIPBOARD_CHECKMARK")
        val SHOW_UNVERIFIED_ONLY = booleanPreferencesKey("SHOW_UNVERIFIED_ONLY")
        val UNVERIFIED_EXCLUDE_USER_DB = booleanPreferencesKey("UNVERIFIED_EXCLUDE_USER_DB")
        val DEFAULT_SORT_MODE = stringPreferencesKey("DEFAULT_SORT_MODE")
        val THEME_MODE = stringPreferencesKey("THEME_MODE")
        val USE_AMOLED_THEME = booleanPreferencesKey("USE_AMOLED_THEME")
        val COLOR_SCHEME_MODE = stringPreferencesKey("COLOR_SCHEME_MODE")
        val PRIMARY_COLOR = intPreferencesKey("PRIMARY_COLOR")
        val SECONDARY_COLOR = intPreferencesKey("SECONDARY_COLOR")
        val SHOW_UNKNOWN_INSTALL_SOURCE = booleanPreferencesKey("SHOW_UNKNOWN_INSTALL_SOURCE")
        val PIN_APK_SHARE_TARGET = booleanPreferencesKey("PIN_APK_SHARE_TARGET")
        val SHOW_APK_INSTALL_BUTTON = booleanPreferencesKey("SHOW_APK_INSTALL_BUTTON")
    }
}
