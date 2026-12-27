package com.example.game

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class GameScreen {
    TITLE,
    PLAYING,
    PAUSED,
    GARAGE,
    GAME_OVER
}

enum class GameMode {
    ENDLESS,
    TIME_ATTACK
}

enum class TrackBiome(
    val id: String,
    val labelResName: String,
    val skyTop: FloatArray,
    val skyHorizon: FloatArray,
    val fogColor: FloatArray,
    val sunColor: FloatArray,
    val roadColor: FloatArray,
    val roadAltColor: FloatArray,
    val curbA: FloatArray,
    val curbB: FloatArray,
    val terrainA: FloatArray,
    val terrainB: FloatArray,
    val shoulderColor: FloatArray,
    val laneColor: FloatArray,
    val accentColor: FloatArray,
    val lightDir: FloatArray,
    val curveScale: Float,
    val hillScale: Float,
    val chipColor: Color,
    val isNight: Boolean
) {
    COASTAL(
        id = "coastal",
        labelResName = "track_coastal",
        skyTop = floatArrayOf(0.14f, 0.34f, 0.68f),
        skyHorizon = floatArrayOf(1.00f, 0.60f, 0.34f),
        fogColor = floatArrayOf(0.96f, 0.62f, 0.38f),
        sunColor = floatArrayOf(1.00f, 0.90f, 0.56f),
        roadColor = floatArrayOf(0.19f, 0.21f, 0.25f),
        roadAltColor = floatArrayOf(0.16f, 0.18f, 0.22f),
        curbA = floatArrayOf(0.95f, 0.20f, 0.24f),
        curbB = floatArrayOf(0.96f, 0.96f, 0.94f),
        terrainA = floatArrayOf(0.86f, 0.72f, 0.45f),
        terrainB = floatArrayOf(0.78f, 0.64f, 0.39f),
        shoulderColor = floatArrayOf(0.30f, 0.66f, 0.58f),
        laneColor = floatArrayOf(1.00f, 0.88f, 0.40f),
        accentColor = floatArrayOf(1.00f, 0.45f, 0.18f),
        lightDir = floatArrayOf(0.45f, 0.62f, 0.64f),
        curveScale = 1.0f,
        hillScale = 0.9f,
        chipColor = Color(0xFFFF7043),
        isNight = false
    ),
    TOKYO(
        id = "tokyo",
        labelResName = "track_tokyo",
        skyTop = floatArrayOf(0.03f, 0.05f, 0.16f),
        skyHorizon = floatArrayOf(0.32f, 0.10f, 0.46f),
        fogColor = floatArrayOf(0.18f, 0.08f, 0.32f),
        sunColor = floatArrayOf(1.00f, 0.25f, 0.72f),
        roadColor = floatArrayOf(0.10f, 0.12f, 0.18f),
        roadAltColor = floatArrayOf(0.08f, 0.10f, 0.15f),
        curbA = floatArrayOf(0.00f, 0.92f, 1.00f),
        curbB = floatArrayOf(0.98f, 0.18f, 0.66f),
        terrainA = floatArrayOf(0.06f, 0.07f, 0.16f),
        terrainB = floatArrayOf(0.09f, 0.09f, 0.22f),
        shoulderColor = floatArrayOf(0.04f, 0.18f, 0.28f),
        laneColor = floatArrayOf(0.10f, 0.95f, 1.00f),
        accentColor = floatArrayOf(0.00f, 0.90f, 1.00f),
        lightDir = floatArrayOf(-0.35f, 0.78f, 0.51f),
        curveScale = 1.25f,
        hillScale = 0.6f,
        chipColor = Color(0xFF00E5FF),
        isNight = true
    ),
    ALPINE(
        id = "alpine",
        labelResName = "track_alpine",
        skyTop = floatArrayOf(0.12f, 0.40f, 0.82f),
        skyHorizon = floatArrayOf(0.76f, 0.88f, 0.98f),
        fogColor = floatArrayOf(0.74f, 0.86f, 0.97f),
        sunColor = floatArrayOf(1.00f, 0.98f, 0.88f),
        roadColor = floatArrayOf(0.22f, 0.24f, 0.27f),
        roadAltColor = floatArrayOf(0.19f, 0.21f, 0.24f),
        curbA = floatArrayOf(0.98f, 0.72f, 0.10f),
        curbB = floatArrayOf(0.95f, 0.96f, 0.98f),
        terrainA = floatArrayOf(0.21f, 0.46f, 0.28f),
        terrainB = floatArrayOf(0.18f, 0.40f, 0.24f),
        shoulderColor = floatArrayOf(0.84f, 0.90f, 0.95f),
        laneColor = floatArrayOf(0.98f, 0.98f, 0.96f),
        accentColor = floatArrayOf(0.32f, 0.82f, 0.98f),
        lightDir = floatArrayOf(0.55f, 0.72f, 0.42f),
        curveScale = 1.35f,
        hillScale = 1.35f,
        chipColor = Color(0xFF64B5F6),
        isNight = false
    );

    companion object {
        fun fromId(id: String): TrackBiome = entries.firstOrNull { it.id == id } ?: COASTAL
    }
}

enum class CameraMode {
    CHASE,
    HIGH,
    HOOD
}

enum class ControlMode {
    BUTTONS,
    TILT
}

data class CarSpec(
    val id: String,
    val name: String,
    val price: Int,
    val maxSpeedMps: Float,     // ~ m/s -> *3.6 for km/h display
    val handling: Float,        // lateral responsiveness multiplier
    val nitroPower: Float,      // extra m/s & duration
    val speedStat: Float,       // 0..1 UI bar
    val handlingStat: Float,    // 0..1 UI bar
    val nitroStat: Float,       // 0..1 UI bar
    val bodyStyle: Int          // 0 = GT Coupe, 1 = Widebody RS, 2 = Hyper Wedge
)

val AVAILABLE_CARS = listOf(
    CarSpec(
        id = "veloce_gt",
        name = "VELOCE GT",
        price = 0,
        maxSpeedMps = 68f,
        handling = 1.0f,
        nitroPower = 1.0f,
        speedStat = 0.72f,
        handlingStat = 0.78f,
        nitroStat = 0.70f,
        bodyStyle = 0
    ),
    CarSpec(
        id = "strada_rs",
        name = "STRADA RS",
        price = 250,
        maxSpeedMps = 75f,
        handling = 1.24f,
        nitroPower = 1.15f,
        speedStat = 0.84f,
        handlingStat = 0.94f,
        nitroStat = 0.82f,
        bodyStyle = 1
    ),
    CarSpec(
        id = "apex_hyper",
        name = "APEX HYPER",
        price = 600,
        maxSpeedMps = 84f,
        handling = 1.18f,
        nitroPower = 1.38f,
        speedStat = 0.98f,
        handlingStat = 0.88f,
        nitroStat = 0.97f,
        bodyStyle = 2
    )
)

data class PaintLivery(
    val id: String,
    val name: String,
    val rgb: FloatArray,
    val stripeRgb: FloatArray,
    val composeColor: Color
)

val AVAILABLE_PAINTS = listOf(
    PaintLivery("crimson", "Crimson", floatArrayOf(0.95f, 0.14f, 0.22f), floatArrayOf(1.0f, 1.0f, 1.0f), Color(0xFFF22438)),
    PaintLivery("cyan", "Cyan Pulse", floatArrayOf(0.05f, 0.78f, 0.96f), floatArrayOf(0.08f, 0.12f, 0.18f), Color(0xFF0DC7F5)),
    PaintLivery("solar", "Solar Gold", floatArrayOf(0.98f, 0.74f, 0.10f), floatArrayOf(0.10f, 0.10f, 0.12f), Color(0xFFFABD1A)),
    PaintLivery("emerald", "Acid Mint", floatArrayOf(0.08f, 0.84f, 0.48f), floatArrayOf(0.08f, 0.14f, 0.12f), Color(0xFF14D67A)),
    PaintLivery("violet", "Hyper Violet", floatArrayOf(0.62f, 0.22f, 0.96f), floatArrayOf(0.00f, 0.95f, 1.0f), Color(0xFF9E38F5)),
    PaintLivery("glacier", "Arctic White", floatArrayOf(0.94f, 0.96f, 0.98f), floatArrayOf(0.96f, 0.18f, 0.26f), Color(0xFFF0F5FA))
)

class TrafficCar(
    var active: Boolean = false,
    var laneX: Float = 0f,
    var targetLaneX: Float = 0f,
    var dz: Float = 0f,          // distance ahead of player (>0 ahead)
    var speed: Float = 26f,
    var type: Int = 0,           // 0 = sedan, 1 = suv, 2 = coupe, 3 = van
    var r: Float = 0.8f,
    var g: Float = 0.8f,
    var b: Float = 0.8f,
    var nearMissed: Boolean = false,
    var hit: Boolean = false,
    var hitTimer: Float = 0f
)

class RoadPickup(
    var active: Boolean = false,
    var x: Float = 0f,
    var dz: Float = 0f,
    var kind: Int = 0 // 0 = coin, 1 = nitro canister, 2 = boost pad
)

class SparkParticle(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var life: Float = 0f,
    var maxLife: Float = 0.5f,
    var r: Float = 1f,
    var g: Float = 0.8f,
    var b: Float = 0.2f
)

enum class GameEventKind {
    NEAR_MISS,
    CHECKPOINT,
    BOOST,
    HIT,
    NEW_BEST
}

data class HudEvent(
    val id: Int,
    val kind: GameEventKind,
    val valueText: String
)

data class HudSnapshot(
    val screen: GameScreen = GameScreen.TITLE,
    val mode: GameMode = GameMode.ENDLESS,
    val biome: TrackBiome = TrackBiome.COASTAL,
    val cameraMode: CameraMode = CameraMode.CHASE,
    val controlMode: ControlMode = ControlMode.BUTTONS,
    val audioEnabled: Boolean = true,
    val selectedCarIndex: Int = 0,
    val selectedPaintIndex: Int = 0,
    val unlockedCarIds: Set<String> = setOf("veloce_gt"),
    val totalCoins: Int = 0,
    val bestScoreEndless: Int = 0,
    val bestScoreTimeAttack: Int = 0,
    // Live run stats
    val score: Int = 0,
    val distanceMeters: Int = 0,
    val speedKmh: Int = 0,
    val nitro: Float = 1f,         // 0..1
    val isBoosting: Boolean = false,
    val shields: Int = 3,
    val maxShields: Int = 3,
    val combo: Int = 1,
    val runCoins: Int = 0,
    val nearMissCount: Int = 0,
    val timeRemaining: Float = 45f,
    val targetDistanceMeters: Int = 2500,
    val isFinishWin: Boolean = false,
    val isNewBest: Boolean = false,
    val countdownValue: Int = 0,   // 3,2,1,0
    val activeEvent: HudEvent? = null
)

/**
 * Analytic continuous spline for sweeping horizontal curves and undulating vertical hills.
 * Evaluating offsets relative to the player's current worldDistance & tangent keeps the car
 * firmly planted at (x=playerX, y=0, z=0) while the road bends realistically ahead.
 */
object TrackMath {
    const val ROAD_HALF_WIDTH = 5.8f
    const val LANE_WIDTH = 3.45f
    const val MAX_CAR_X = 5.1f
    const val VISIBLE_DISTANCE = 215f

    private const val F1 = 0.0085f
    private const val F2 = 0.0175f
    private const val F3 = 0.0042f

    private const val H1 = 0.0110f
    private const val H2 = 0.0230f

    fun absX(s: Float, biome: TrackBiome): Float {
        val k = biome.curveScale
        return k * (
            18.5f * sin(s * F1) +
            8.2f * sin(s * F2 + 1.3f) +
            26.0f * sin(s * F3 + 0.7f)
        )
    }

    fun slopeX(s: Float, biome: TrackBiome): Float {
        val k = biome.curveScale
        return k * (
            18.5f * F1 * cos(s * F1) +
            8.2f * F2 * cos(s * F2 + 1.3f) +
            26.0f * F3 * cos(s * F3 + 0.7f)
        )
    }

    fun curvatureX(s: Float, biome: TrackBiome): Float {
        val k = biome.curveScale
        return k * (
            -18.5f * F1 * F1 * sin(s * F1) -
            8.2f * F2 * F2 * sin(s * F2 + 1.3f) -
            26.0f * F3 * F3 * sin(s * F3 + 0.7f)
        )
    }

    fun absY(s: Float, biome: TrackBiome): Float {
        val k = biome.hillScale
        return k * (
            5.8f * sin(s * H1) +
            2.4f * sin(s * H2 + 2.1f)
        )
    }

    fun slopeY(s: Float, biome: TrackBiome): Float {
        val k = biome.hillScale
        return k * (
            5.8f * H1 * cos(s * H1) +
            2.4f * H2 * cos(s * H2 + 2.1f)
        )
    }

    fun relX(dz: Float, worldDist: Float, biome: TrackBiome): Float {
        val s = worldDist + dz
        val base = absX(worldDist, biome)
        val slope = slopeX(worldDist, biome)
        // Damp extreme bending near very far horizon so sky props frame well
        return (absX(s, biome) - base - slope * dz).coerceIn(-68f, 68f)
    }

    fun relY(dz: Float, worldDist: Float, biome: TrackBiome): Float {
        val s = worldDist + dz
        val base = absY(worldDist, biome)
        val slope = slopeY(worldDist, biome)
        return (absY(s, biome) - base - slope * dz).coerceIn(-16f, 22f)
    }

    fun wrapAngle(angleDeg: Float): Float {
        var a = angleDeg % 360f
        if (a > 180f) a -= 360f
        if (a < -180f) a += 360f
        return a
    }

    fun laneCenter(index: Int): Float = when (index) {
        0 -> -LANE_WIDTH
        1 -> 0f
        else -> LANE_WIDTH
    }

    const val TWO_PI = (PI * 2.0).toFloat()
}
