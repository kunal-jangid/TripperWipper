package com.tripperwipper.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tripperwipper.app.ble.BikeProfile
import com.tripperwipper.app.ui.theme.DesignSystemPreset
import com.tripperwipper.app.protocol.BottomLineMode
import com.tripperwipper.app.protocol.DayNightMode
import com.tripperwipper.app.protocol.IdleScreenMode
import com.tripperwipper.app.protocol.TrafficHandedness
import com.tripperwipper.app.protocol.TripperDisplayPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "tripperwipper_prefs")

data class PairingPrefs(
    val isPaired: Boolean = false,
    val pairedMacAddress: String? = null
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val IS_PAIRED = booleanPreferencesKey("is_paired")
        val PAIRED_MAC = stringPreferencesKey("paired_mac")
        val IDLE_MODE = stringPreferencesKey("idle_mode")
        val BOTTOM_LINE_MODE = stringPreferencesKey("bottom_line_mode")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val DAY_NIGHT_MODE = stringPreferencesKey("day_night_mode")
        val TRAFFIC_HANDEDNESS = stringPreferencesKey("traffic_handedness")
        val MIN_RIDE_DISTANCE_METERS = intPreferencesKey("min_ride_distance_meters")
        val BIKE_PROFILE = stringPreferencesKey("bike_profile")
        val DIAGNOSTIC_LOGGING_ENABLED = booleanPreferencesKey("diagnostic_logging_enabled")
        val DESIGN_PRESET = stringPreferencesKey("design_preset")
    }

    val designPresetFlow: Flow<DesignSystemPreset> = context.dataStore.data.map { prefs ->
        DesignSystemPreset.fromId(prefs[Keys.DESIGN_PRESET])
    }

    suspend fun setDesignPreset(preset: DesignSystemPreset) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DESIGN_PRESET] = preset.id
        }
    }

    val bikeProfileFlow: Flow<BikeProfile> = context.dataStore.data.map { prefs ->
        BikeProfile.fromId(prefs[Keys.BIKE_PROFILE])
    }

    suspend fun setBikeProfile(profile: BikeProfile) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BIKE_PROFILE] = profile.id
        }
    }

    val diagnosticLoggingEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.DIAGNOSTIC_LOGGING_ENABLED] ?: false
    }

    suspend fun setDiagnosticLoggingEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DIAGNOSTIC_LOGGING_ENABLED] = enabled
        }
    }

    val minRideDistanceMetersFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[Keys.MIN_RIDE_DISTANCE_METERS] ?: 1000
    }

    suspend fun setMinRideDistanceMeters(meters: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MIN_RIDE_DISTANCE_METERS] = meters.coerceAtLeast(0)
        }
    }

    val displayPrefsFlow: Flow<TripperDisplayPrefs> = context.dataStore.data.map { prefs ->
        TripperDisplayPrefs(
            idleScreenMode = prefs[Keys.IDLE_MODE]?.let {
                runCatching { IdleScreenMode.valueOf(it) }.getOrNull()
            } ?: IdleScreenMode.NATIVE_CLOCK,
            bottomLineMode = prefs[Keys.BOTTOM_LINE_MODE]?.let {
                runCatching { BottomLineMode.valueOf(it) }.getOrNull()
            } ?: BottomLineMode.ETA,
            use24Hour = prefs[Keys.USE_24_HOUR] ?: false,
            dayNightMode = prefs[Keys.DAY_NIGHT_MODE]?.let {
                runCatching { DayNightMode.valueOf(it) }.getOrNull()
            } ?: DayNightMode.AUTO_SYSTEM,
            trafficHandedness = prefs[Keys.TRAFFIC_HANDEDNESS]?.let {
                runCatching { TrafficHandedness.valueOf(it) }.getOrNull()
            } ?: TrafficHandedness.LEFT_HAND
        )
    }

    val pairingPrefsFlow: Flow<PairingPrefs> = context.dataStore.data.map { prefs ->
        PairingPrefs(
            isPaired = prefs[Keys.IS_PAIRED] ?: false,
            pairedMacAddress = prefs[Keys.PAIRED_MAC]
        )
    }

    suspend fun setPaired(isPaired: Boolean, macAddress: String?) {
        context.dataStore.edit { prefs ->
            prefs[Keys.IS_PAIRED] = isPaired
            if (macAddress != null) {
                prefs[Keys.PAIRED_MAC] = macAddress
            } else {
                prefs.remove(Keys.PAIRED_MAC)
            }
        }
    }

    suspend fun updateDisplayPrefs(newPrefs: TripperDisplayPrefs) {
        context.dataStore.edit { prefs ->
            prefs[Keys.IDLE_MODE] = newPrefs.idleScreenMode.name
            prefs[Keys.BOTTOM_LINE_MODE] = newPrefs.bottomLineMode.name
            prefs[Keys.USE_24_HOUR] = newPrefs.use24Hour
            prefs[Keys.DAY_NIGHT_MODE] = newPrefs.dayNightMode.name
            prefs[Keys.TRAFFIC_HANDEDNESS] = newPrefs.trafficHandedness.name
        }
    }
}
