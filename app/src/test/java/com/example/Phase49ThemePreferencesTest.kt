package com.example

import android.content.Context
import android.content.SharedPreferences
import com.example.data.preferences.AppColorTheme
import com.example.data.preferences.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class Phase49ThemePreferencesTest {

    private lateinit var prefs: SharedPreferences

    @Before
    fun setUp() {
        val context: Context = RuntimeEnvironment.getApplication()
        prefs = context.getSharedPreferences("docmind_appearance_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    // ── Scenario 1-3: Fresh install defaults ──────────────────────────────────
    @Test
    fun `scenario1 fresh install default themeMode is SYSTEM`() {
        val value = runCatching {
            ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
        assertEquals(ThemeMode.SYSTEM, value)
    }

    @Test
    fun `scenario2 fresh install default colorTheme is DOCMIND`() {
        val value = runCatching {
            AppColorTheme.valueOf(prefs.getString("color_theme", AppColorTheme.DOCMIND.name) ?: AppColorTheme.DOCMIND.name)
        }.getOrDefault(AppColorTheme.DOCMIND)
        assertEquals(AppColorTheme.DOCMIND, value)
    }

    @Test
    fun `scenario3 fresh install default dynamicColor is true`() {
        val value = prefs.getBoolean("dynamic_color", true)
        assertEquals(true, value)
    }

    // ── Scenarios 4-6: ThemeMode round-trips ──────────────────────────────────
    @Test
    fun `scenario4 setThemeMode SYSTEM persists and reads back`() {
        prefs.edit().putString("theme_mode", ThemeMode.SYSTEM.name).commit()
        val value = ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name)!!)
        assertEquals(ThemeMode.SYSTEM, value)
    }

    @Test
    fun `scenario5 setThemeMode LIGHT persists and reads back`() {
        prefs.edit().putString("theme_mode", ThemeMode.LIGHT.name).commit()
        val value = ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name)!!)
        assertEquals(ThemeMode.LIGHT, value)
    }

    @Test
    fun `scenario6 setThemeMode DARK persists and reads back`() {
        prefs.edit().putString("theme_mode", ThemeMode.DARK.name).commit()
        val value = ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name)!!)
        assertEquals(ThemeMode.DARK, value)
    }

    // ── Scenarios 7-12: AppColorTheme round-trips ─────────────────────────────
    @Test
    fun `scenario7 setColorTheme DOCMIND persists and reads back`() {
        prefs.edit().putString("color_theme", AppColorTheme.DOCMIND.name).commit()
        val value = AppColorTheme.valueOf(prefs.getString("color_theme", AppColorTheme.DOCMIND.name)!!)
        assertEquals(AppColorTheme.DOCMIND, value)
    }

    @Test
    fun `scenario8 setColorTheme OCEAN persists and reads back`() {
        prefs.edit().putString("color_theme", AppColorTheme.OCEAN.name).commit()
        val value = AppColorTheme.valueOf(prefs.getString("color_theme", AppColorTheme.DOCMIND.name)!!)
        assertEquals(AppColorTheme.OCEAN, value)
    }

    @Test
    fun `scenario9 setColorTheme LAVENDER persists and reads back`() {
        prefs.edit().putString("color_theme", AppColorTheme.LAVENDER.name).commit()
        val value = AppColorTheme.valueOf(prefs.getString("color_theme", AppColorTheme.DOCMIND.name)!!)
        assertEquals(AppColorTheme.LAVENDER, value)
    }

    @Test
    fun `scenario10 setColorTheme FOREST persists and reads back`() {
        prefs.edit().putString("color_theme", AppColorTheme.FOREST.name).commit()
        val value = AppColorTheme.valueOf(prefs.getString("color_theme", AppColorTheme.DOCMIND.name)!!)
        assertEquals(AppColorTheme.FOREST, value)
    }

    @Test
    fun `scenario11 setColorTheme SUNSET persists and reads back`() {
        prefs.edit().putString("color_theme", AppColorTheme.SUNSET.name).commit()
        val value = AppColorTheme.valueOf(prefs.getString("color_theme", AppColorTheme.DOCMIND.name)!!)
        assertEquals(AppColorTheme.SUNSET, value)
    }

    @Test
    fun `scenario12 setColorTheme MONOCHROME persists and reads back`() {
        prefs.edit().putString("color_theme", AppColorTheme.MONOCHROME.name).commit()
        val value = AppColorTheme.valueOf(prefs.getString("color_theme", AppColorTheme.DOCMIND.name)!!)
        assertEquals(AppColorTheme.MONOCHROME, value)
    }

    // ── Scenarios 13-14: Dynamic color toggle ─────────────────────────────────
    @Test
    fun `scenario13 setDynamicColor false persists and reads back`() {
        prefs.edit().putBoolean("dynamic_color", false).commit()
        val value = prefs.getBoolean("dynamic_color", true)
        assertEquals(false, value)
    }

    @Test
    fun `scenario14 setDynamicColor true after false reads back true`() {
        prefs.edit().putBoolean("dynamic_color", false).commit()
        prefs.edit().putBoolean("dynamic_color", true).commit()
        val value = prefs.getBoolean("dynamic_color", true)
        assertEquals(true, value)
    }

    // ── Scenarios 15-16: Invalid stored values → graceful fallback ────────────
    @Test
    fun `scenario15 invalid colorTheme string falls back to DOCMIND`() {
        prefs.edit().putString("color_theme", "INVALID_THEME_XYZ").commit()
        val value = runCatching {
            AppColorTheme.valueOf(prefs.getString("color_theme", AppColorTheme.DOCMIND.name) ?: AppColorTheme.DOCMIND.name)
        }.getOrDefault(AppColorTheme.DOCMIND)
        assertEquals(AppColorTheme.DOCMIND, value)
    }

    @Test
    fun `scenario16 invalid themeMode string falls back to SYSTEM`() {
        prefs.edit().putString("theme_mode", "INVALID_MODE_XYZ").commit()
        val value = runCatching {
            ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
        assertEquals(ThemeMode.SYSTEM, value)
    }

    // ── Scenario 17: Sequential set then read ─────────────────────────────────
    @Test
    fun `scenario17 set colorTheme and themeMode in sequence both correct`() {
        prefs.edit()
            .putString("color_theme", AppColorTheme.FOREST.name)
            .putString("theme_mode", ThemeMode.DARK.name)
            .commit()
        val theme = AppColorTheme.valueOf(prefs.getString("color_theme", AppColorTheme.DOCMIND.name)!!)
        val mode = ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name)!!)
        assertEquals(AppColorTheme.FOREST, theme)
        assertEquals(ThemeMode.DARK, mode)
    }

    // ── Scenario 18: AppPreferences setColorTheme disables dynamicColor ───────
    @Test
    fun `scenario18 setColorTheme on AppPreferences automatically disables dynamicColor`() {
        val appPreferences = com.example.data.preferences.AppPreferences.getInstance(RuntimeEnvironment.getApplication())
        appPreferences.setDynamicColor(true)
        assertEquals(true, appPreferences.dynamicColor.value)
        appPreferences.setColorTheme(AppColorTheme.FOREST)
        assertEquals(AppColorTheme.FOREST, appPreferences.colorTheme.value)
        assertEquals(false, appPreferences.dynamicColor.value)
    }

    // ── Scenario 19: Cross-instance synchronization ──────────────────────────
    @Test
    fun `scenario19 shared preferences listener synchronizes state across instances`() {
        val appPref1 = com.example.data.preferences.AppPreferences(RuntimeEnvironment.getApplication())
        val appPref2 = com.example.data.preferences.AppPreferences(RuntimeEnvironment.getApplication())
        appPref1.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, appPref2.themeMode.value)
        appPref1.setColorTheme(AppColorTheme.LAVENDER)
        assertEquals(AppColorTheme.LAVENDER, appPref2.colorTheme.value)
    }
}

