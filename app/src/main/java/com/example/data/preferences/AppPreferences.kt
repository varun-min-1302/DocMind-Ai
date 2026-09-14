package com.example.data.preferences

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class AppColorTheme {
    DOCMIND,
    OCEAN,
    LAVENDER,
    FOREST,
    SUNSET,
    MONOCHROME
}

enum class DocumentSortOption {
    RECENTLY_ADDED,
    NAME,
    SIZE
}

data class DocumentPreferences(
    val defaultGridView: Boolean = false,
    val defaultSort: DocumentSortOption = DocumentSortOption.RECENTLY_ADDED,
    val showThumbnails: Boolean = true,
    val showFileSize: Boolean = true,
    val showRelativeDate: Boolean = true
)

data class NotificationPreferences(
    val documentProcessing: Boolean = true,
    val expiryReminders: Boolean = true,
    val securityAlerts: Boolean = true,
    val indexingCompleted: Boolean = false
)

class AppPreferences(context: Context) {
    private val docPrefs = context.getSharedPreferences("docmind_doc_prefs", Context.MODE_PRIVATE)
    private val appPrefs = context.getSharedPreferences("docmind_appearance_prefs", Context.MODE_PRIVATE)
    private val notifPrefs = context.getSharedPreferences("docmind_notification_prefs", Context.MODE_PRIVATE)
    private val updatePrefs = context.getSharedPreferences("docmind_update_prefs", Context.MODE_PRIVATE)

    // Appearance
    private val _themeMode = MutableStateFlow(
        runCatching {
            ThemeMode.valueOf(appPrefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(appPrefs.getBoolean(KEY_DYNAMIC_COLOR, true))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _colorTheme = MutableStateFlow(
        runCatching {
            AppColorTheme.valueOf(appPrefs.getString(KEY_COLOR_THEME, AppColorTheme.DOCMIND.name) ?: AppColorTheme.DOCMIND.name)
        }.getOrDefault(AppColorTheme.DOCMIND)
    )
    val colorTheme: StateFlow<AppColorTheme> = _colorTheme.asStateFlow()

    // Documents
    private val _documentPreferences = MutableStateFlow(
        DocumentPreferences(
            defaultGridView = docPrefs.getBoolean(KEY_DEFAULT_GRID_VIEW, false),
            defaultSort = runCatching {
                DocumentSortOption.valueOf(docPrefs.getString(KEY_DEFAULT_SORT, DocumentSortOption.RECENTLY_ADDED.name) ?: DocumentSortOption.RECENTLY_ADDED.name)
            }.getOrDefault(DocumentSortOption.RECENTLY_ADDED),
            showThumbnails = docPrefs.getBoolean(KEY_SHOW_THUMBNAILS, true),
            showFileSize = docPrefs.getBoolean(KEY_SHOW_FILE_SIZE, true),
            showRelativeDate = docPrefs.getBoolean(KEY_SHOW_RELATIVE_DATE, true)
        )
    )
    val documentPreferences: StateFlow<DocumentPreferences> = _documentPreferences.asStateFlow()

    // Notifications
    private val _notificationPreferences = MutableStateFlow(
        NotificationPreferences(
            documentProcessing = notifPrefs.getBoolean(KEY_NOTIF_DOC_PROCESSING, true),
            expiryReminders = notifPrefs.getBoolean(KEY_NOTIF_EXPIRY, true),
            securityAlerts = notifPrefs.getBoolean(KEY_NOTIF_SECURITY, true),
            indexingCompleted = notifPrefs.getBoolean(KEY_NOTIF_INDEXING, false)
        )
    )
    val notificationPreferences: StateFlow<NotificationPreferences> = _notificationPreferences.asStateFlow()

    private val prefListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        when (key) {
            KEY_THEME_MODE -> {
                _themeMode.value = runCatching {
                    ThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
                }.getOrDefault(ThemeMode.SYSTEM)
            }
            KEY_COLOR_THEME -> {
                _colorTheme.value = runCatching {
                    AppColorTheme.valueOf(prefs.getString(KEY_COLOR_THEME, AppColorTheme.DOCMIND.name) ?: AppColorTheme.DOCMIND.name)
                }.getOrDefault(AppColorTheme.DOCMIND)
            }
            KEY_DYNAMIC_COLOR -> {
                _dynamicColor.value = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)
            }
        }
    }

    init {
        appPrefs.registerOnSharedPreferenceChangeListener(prefListener)
    }

    fun setThemeMode(mode: ThemeMode) {
        appPrefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun setDynamicColor(enabled: Boolean) {
        appPrefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        _dynamicColor.value = enabled
    }

    fun setColorTheme(theme: AppColorTheme) {
        appPrefs.edit()
            .putString(KEY_COLOR_THEME, theme.name)
            .putBoolean(KEY_DYNAMIC_COLOR, false)
            .apply()
        _colorTheme.value = theme
        _dynamicColor.value = false
    }

    fun updateDocumentPreferences(preferences: DocumentPreferences) {
        docPrefs.edit()
            .putBoolean(KEY_DEFAULT_GRID_VIEW, preferences.defaultGridView)
            .putString(KEY_DEFAULT_SORT, preferences.defaultSort.name)
            .putBoolean(KEY_SHOW_THUMBNAILS, preferences.showThumbnails)
            .putBoolean(KEY_SHOW_FILE_SIZE, preferences.showFileSize)
            .putBoolean(KEY_SHOW_RELATIVE_DATE, preferences.showRelativeDate)
            .apply()
        _documentPreferences.value = preferences
    }

    fun updateNotificationPreferences(preferences: NotificationPreferences) {
        notifPrefs.edit()
            .putBoolean(KEY_NOTIF_DOC_PROCESSING, preferences.documentProcessing)
            .putBoolean(KEY_NOTIF_EXPIRY, preferences.expiryReminders)
            .putBoolean(KEY_NOTIF_SECURITY, preferences.securityAlerts)
            .putBoolean(KEY_NOTIF_INDEXING, preferences.indexingCompleted)
            .apply()
        _notificationPreferences.value = preferences
    }

    // Updates
    private val _dismissedReleaseTag = MutableStateFlow(updatePrefs.getString(KEY_DISMISSED_RELEASE_TAG, null))
    val dismissedReleaseTag: StateFlow<String?> = _dismissedReleaseTag.asStateFlow()

    fun getLastUpdateCheckTimestamp(): Long = updatePrefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)

    fun setLastUpdateCheckTimestamp(timestamp: Long) {
        updatePrefs.edit().putLong(KEY_LAST_UPDATE_CHECK, timestamp).apply()
    }

    fun getDismissedReleaseTag(): String? = _dismissedReleaseTag.value

    fun setDismissedReleaseTag(tag: String?) {
        updatePrefs.edit().putString(KEY_DISMISSED_RELEASE_TAG, tag).apply()
        _dismissedReleaseTag.value = tag
    }

    companion object {
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_COLOR_THEME = "color_theme"
        private const val KEY_DEFAULT_GRID_VIEW = "default_grid_view"
        private const val KEY_DEFAULT_SORT = "default_sort"
        private const val KEY_SHOW_THUMBNAILS = "show_thumbnails"
        private const val KEY_SHOW_FILE_SIZE = "show_file_size"
        private const val KEY_SHOW_RELATIVE_DATE = "show_relative_date"
        private const val KEY_NOTIF_DOC_PROCESSING = "notif_doc_processing"
        private const val KEY_NOTIF_EXPIRY = "notif_expiry"
        private const val KEY_NOTIF_SECURITY = "notif_security"
        private const val KEY_NOTIF_INDEXING = "notif_indexing"
        private const val KEY_LAST_UPDATE_CHECK = "last_update_check"
        private const val KEY_DISMISSED_RELEASE_TAG = "dismissed_release_tag"

        @Volatile
        private var instance: AppPreferences? = null

        fun getInstance(context: Context): AppPreferences {
            return instance ?: synchronized(this) {
                instance ?: AppPreferences(context.applicationContext).also { instance = it }
            }
        }
    }
}
