package io.github.eggplants.findap.core

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class AppSettings(
    /** Metres per step, for dead reckoning. */
    val stepLength: Float = DEFAULT_STEP_LENGTH,
    val keepScreenOn: Boolean = true,
) {
    companion object {
        const val DEFAULT_STEP_LENGTH = 0.7f
        val STEP_LENGTHS = 0.4f..1.0f
    }
}

private val Context.dataStore by preferencesDataStore("settings")

class SettingsRepository(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val state: StateFlow<AppSettings> =
        context.dataStore.data.map(::read).stateIn(scope, SharingStarted.Eagerly, AppSettings())

    suspend fun setStepLength(value: Float) =
        context.dataStore.edit {
            it[STEP_LENGTH] = value.coerceIn(AppSettings.STEP_LENGTHS)
        }

    suspend fun setKeepScreenOn(value: Boolean) =
        context.dataStore.edit { it[KEEP_SCREEN_ON] = value }

    private fun read(p: Preferences) =
        AppSettings(
            stepLength = p[STEP_LENGTH] ?: AppSettings.DEFAULT_STEP_LENGTH,
            keepScreenOn = p[KEEP_SCREEN_ON] ?: true,
        )

    private companion object {
        val STEP_LENGTH = floatPreferencesKey("step_length")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    }
}
