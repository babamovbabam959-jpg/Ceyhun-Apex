package com.example.game

import android.content.Context
import android.content.SharedPreferences

class GamePreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("apex3d_prefs", Context.MODE_PRIVATE)

    var totalCoins: Int
        get() = prefs.getInt(KEY_COINS, 120) // friendly starter balance
        set(value) = prefs.edit().putInt(KEY_COINS, value.coerceAtLeast(0)).apply()

    var bestScoreEndless: Int
        get() = prefs.getInt(KEY_BEST_ENDLESS, 0)
        set(value) = prefs.edit().putInt(KEY_BEST_ENDLESS, value).apply()

    var bestScoreTimeAttack: Int
        get() = prefs.getInt(KEY_BEST_TIME_ATTACK, 0)
        set(value) = prefs.edit().putInt(KEY_BEST_TIME_ATTACK, value).apply()

    var selectedCarIndex: Int
        get() = prefs.getInt(KEY_CAR_INDEX, 0).coerceIn(0, AVAILABLE_CARS.lastIndex)
        set(value) = prefs.edit().putInt(KEY_CAR_INDEX, value).apply()

    var selectedPaintIndex: Int
        get() = prefs.getInt(KEY_PAINT_INDEX, 0).coerceIn(0, AVAILABLE_PAINTS.lastIndex)
        set(value) = prefs.edit().putInt(KEY_PAINT_INDEX, value).apply()

    var selectedBiomeId: String
        get() = prefs.getString(KEY_BIOME_ID, TrackBiome.COASTAL.id) ?: TrackBiome.COASTAL.id
        set(value) = prefs.edit().putString(KEY_BIOME_ID, value).apply()

    var audioEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUDIO_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_AUDIO_ENABLED, value).apply()

    var controlMode: ControlMode
        get() {
            val raw = prefs.getString(KEY_CONTROL_MODE, ControlMode.BUTTONS.name)
            return runCatching { ControlMode.valueOf(raw ?: ControlMode.BUTTONS.name) }
                .getOrDefault(ControlMode.BUTTONS)
        }
        set(value) = prefs.edit().putString(KEY_CONTROL_MODE, value.name).apply()

    var cameraMode: CameraMode
        get() {
            val raw = prefs.getString(KEY_CAMERA_MODE, CameraMode.CHASE.name)
            return runCatching { CameraMode.valueOf(raw ?: CameraMode.CHASE.name) }
                .getOrDefault(CameraMode.CHASE)
        }
        set(value) = prefs.edit().putString(KEY_CAMERA_MODE, value.name).apply()

    var unlockedCarIds: Set<String>
        get() = prefs.getStringSet(KEY_UNLOCKED_CARS, setOf("veloce_gt"))?.toSet()
            ?: setOf("veloce_gt")
        set(value) = prefs.edit().putStringSet(KEY_UNLOCKED_CARS, value).apply()

    companion object {
        private const val KEY_COINS = "total_coins"
        private const val KEY_BEST_ENDLESS = "best_endless"
        private const val KEY_BEST_TIME_ATTACK = "best_time_attack"
        private const val KEY_CAR_INDEX = "car_index"
        private const val KEY_PAINT_INDEX = "paint_index"
        private const val KEY_BIOME_ID = "biome_id"
        private const val KEY_AUDIO_ENABLED = "audio_enabled"
        private const val KEY_CONTROL_MODE = "control_mode"
        private const val KEY_CAMERA_MODE = "camera_mode"
        private const val KEY_UNLOCKED_CARS = "unlocked_cars"
    }
}
