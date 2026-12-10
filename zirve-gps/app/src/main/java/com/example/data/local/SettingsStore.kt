package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UnitSystem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.zirveDataStore by preferencesDataStore(name = "zirve_settings")

class SettingsStore(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val UNIT_SYSTEM = stringPreferencesKey("unit_system")
        val QNH_HPA = floatPreferencesKey("qnh_hpa")
        val USE_TILE_LAYER = booleanPreferencesKey("use_tile_layer")
    }

    val unitSystemFlow: Flow<UnitSystem> = appContext.zirveDataStore.data.map { prefs ->
        val raw = prefs[Keys.UNIT_SYSTEM]
        UnitSystem.entries.firstOrNull { it.name == raw } ?: UnitSystem.METRIC
    }

    val qnhHpaFlow: Flow<Float> = appContext.zirveDataStore.data.map { prefs ->
        prefs[Keys.QNH_HPA] ?: 1013.25f
    }

    val useTileLayerFlow: Flow<Boolean> = appContext.zirveDataStore.data.map { prefs ->
        prefs[Keys.USE_TILE_LAYER] ?: false
    }

    suspend fun setUnitSystem(unit: UnitSystem) {
        appContext.zirveDataStore.edit { it[Keys.UNIT_SYSTEM] = unit.name }
    }

    suspend fun setQnhHpa(hpa: Float) {
        appContext.zirveDataStore.edit { it[Keys.QNH_HPA] = hpa.coerceIn(900f, 1080f) }
    }

    suspend fun setUseTileLayer(enabled: Boolean) {
        appContext.zirveDataStore.edit { it[Keys.USE_TILE_LAYER] = enabled }
    }
}
