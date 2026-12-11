package com.example.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AppLanguage
import com.example.core.model.DistanceUnit
import com.example.core.model.SupportedCurrency
import com.example.core.model.ThemeMode
import com.example.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.prefsDataStore by preferencesDataStore(name = "what_around_me_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CURRENCY = stringPreferencesKey("currency")
        val DISTANCE_UNIT = stringPreferencesKey("distance_unit")
        val ALLOW_LOCATION = booleanPreferencesKey("allow_foreground_location")
        val DEFAULT_DEST = stringPreferencesKey("default_destination_id")
    }

    val preferences: Flow<UserPreferences> = context.prefsDataStore.data.map { prefs ->
        UserPreferences(
            language = prefs[Keys.LANGUAGE]?.let { code ->
                AppLanguage.entries.firstOrNull { it.code == code }
            } ?: AppLanguage.ENGLISH,
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                runCatching { ThemeMode.valueOf(name) }.getOrNull()
            } ?: ThemeMode.DARK,
            currency = prefs[Keys.CURRENCY]?.let { code ->
                SupportedCurrency.entries.firstOrNull { it.code == code }
            } ?: SupportedCurrency.EGP,
            distanceUnit = prefs[Keys.DISTANCE_UNIT]?.let { name ->
                runCatching { DistanceUnit.valueOf(name) }.getOrNull()
            } ?: DistanceUnit.KILOMETERS,
            allowForegroundLocation = prefs[Keys.ALLOW_LOCATION] ?: true,
            defaultDestinationId = prefs[Keys.DEFAULT_DEST] ?: "hurghada"
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.prefsDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.prefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setCurrency(currency: SupportedCurrency) {
        context.prefsDataStore.edit { it[Keys.CURRENCY] = currency.code }
    }

    suspend fun setDistanceUnit(unit: DistanceUnit) {
        context.prefsDataStore.edit { it[Keys.DISTANCE_UNIT] = unit.name }
    }

    suspend fun setAllowForegroundLocation(allowed: Boolean) {
        context.prefsDataStore.edit { it[Keys.ALLOW_LOCATION] = allowed }
    }

    suspend fun setDefaultDestination(destinationId: String) {
        context.prefsDataStore.edit { it[Keys.DEFAULT_DEST] = destinationId }
    }
}
