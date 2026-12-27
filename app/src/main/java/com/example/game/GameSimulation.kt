package com.example.game

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/**
 * Thread-safe game simulation driving both the OpenGL ES renderer (read every frame)
 * and the Jetpack Compose HUD overlay (throttled ~30Hz StateFlow snapshot).
 */
class GameSimulation(
    private val prefs: GamePreferences,
    private val soundEngine: SoundEngine
) {
    val stateLock = Any()

    // Persistent / menu state
    @Volatile var screen: GameScreen = GameScreen.TITLE
    @Volatile var mode: GameMode = GameMode.ENDLESS
        private set
    @Volatile var biome: TrackBiome = TrackBiome.fromId(prefs.selectedBiomeId)
        private set
    @Volatile var cameraMode: CameraMode = prefs.cameraMode
    @Volatile var controlMode: ControlMode = prefs.controlMode
    @Volatile var audioEnabled: Boolean = prefs.audioEnabled
    @Volatile var selectedCarIndex: Int = prefs.selectedCarIndex
    @Volatile var selectedPaintIndex: Int = prefs.selectedPaintIndex
    @Volatile var unlockedCarIds: Set<String> = prefs.unlockedCarIds
    @Volatile var totalCoins: Int = prefs.totalCoins
    @Volatile var bestScoreEndless: Int = prefs.bestScoreEndless
    @Volatile var bestScoreTimeAttack: Int = prefs.bestScoreTimeAttack

    // Live inputs (written by UI / sensor thread)
    @Volatile var steerLeftHeld: Boolean = false
    @Volatile var steerRightHeld: Boolean = false
    @Volatile var tiltSteerValue: Float = 0f   // -1..1
    @Volatile var brakeHeld: Boolean = false
    @Volatile var nitroHeld: Boolean = false

    // Garage orbit state
    @Volatile var garageYawOffset: Float = 0f

    // Player physics state (guarded by stateLock for renderer snapshot consistency)
    var worldDistance: Float = 0f
    var playerX: Float = 0f
    var playerVx: Float = 0f
    var speed: Float = 26f
    var wheelSpinDeg: Float = 0f
    var frontSteerDeg: Float = 0f
    var carRollDeg: Float = 0f
    var carYawDeg: Float = 0f
    var carPitchDeg: Float = 0f
    var nitroAmount: Float = 1f
    var isBoosting: Boolean = false
    var boostPadTimer: Float = 0f
    var shakeTimer: Float = 0f
    var shakeIntensity: Float = 0f
    var invulnTimer: Float = 0f
    var shields: Int = 3
    val maxShields: Int = 3
    var combo: Int = 1
    var comboTimer: Float = 0f
    var scoreFloat: Float = 0f
    var runCoins: Int = 0
    var nearMissCount: Int = 0
    var timeRemaining: Float = 45f
    val targetDistanceMeters: Int = 2500
    var isFinishWin: Boolean = false
    var isNewBest: Boolean = false
    var nextCheckpointMeters: Int = 500
    var countdownTimer: Float = 0f
    var lastCountdownInt: Int = 0
    var idleTime: Float = 0f

    // Active entity pools (zero GC during gameplay!)
    val trafficPool = Array(14) { TrafficCar() }
    val pickupPool = Array(28) { RoadPickup() }
    val sparkPool = Array(42) { SparkParticle() }

    private var trafficSpawnAccum = 0f
    private var pickupSpawnAccum = 0f
    private var lastSnapshotMs = 0L
    private var eventSeq = 0
    private var activeEvent: HudEvent? = null
    private var activeEventTimer = 0f

    private val trafficPalette = arrayOf(
        floatArrayOf(0.90f, 0.92f, 0.94f), // silver white
        floatArrayOf(0.22f, 0.45f, 0.88f), // cobalt blue
        floatArrayOf(0.94f, 0.62f, 0.14f), // amber taxi
        floatArrayOf(0.20f, 0.68f, 0.44f), // forest teal
        floatArrayOf(0.84f, 0.22f, 0.26f), // cherry red
        floatArrayOf(0.46f, 0.50f, 0.56f), // gunmetal
        floatArrayOf(0.56f, 0.26f, 0.82f)  // purple
    )

    private val _hudState = MutableStateFlow(buildSnapshot())
    val hudState: StateFlow<HudSnapshot> = _hudState.asStateFlow()

    init {
        soundEngine.setEnabled(audioEnabled)
        seedShowcaseTraffic()
    }

    private fun currentCar(): CarSpec = AVAILABLE_CARS[selectedCarIndex.coerceIn(0, AVAILABLE_CARS.lastIndex)]

    fun setBiome(newBiome: TrackBiome) {
        synchronized(stateLock) {
            biome = newBiome
            prefs.selectedBiomeId = newBiome.id
        }
        emitSnapshotNow()
    }

    fun setMode(newMode: GameMode) {
        synchronized(stateLock) {
            mode = newMode
        }
        emitSnapshotNow()
    }

    fun toggleAudio() {
        val next = !audioEnabled
        audioEnabled = next
        prefs.audioEnabled = next
        soundEngine.setEnabled(next)
        emitSnapshotNow()
    }

    fun toggleControlMode() {
        val next = if (controlMode == ControlMode.BUTTONS) ControlMode.TILT else ControlMode.BUTTONS
        controlMode = next
        prefs.controlMode = next
        tiltSteerValue = 0f
        emitSnapshotNow()
    }

    fun cycleCameraMode() {
        val values = CameraMode.entries
        val next = values[(cameraMode.ordinal + 1) % values.size]
        cameraMode = next
        prefs.cameraMode = next
        emitSnapshotNow()
    }

    fun openGarage() {
        synchronized(stateLock) {
            screen = GameScreen.GARAGE
            garageYawOffset = 0f
            brakeHeld = false
            nitroHeld = false
            soundEngine.setEngineState(false, 0f, false, false)
        }
        emitSnapshotNow()
    }

    fun returnToTitle() {
        synchronized(stateLock) {
            screen = GameScreen.TITLE
            steerLeftHeld = false
            steerRightHeld = false
            brakeHeld = false
            nitroHeld = false
            isBoosting = false
            boostPadTimer = 0f
            carRollDeg = 0f
            carYawDeg = 0f
            frontSteerDeg = 0f
            playerX = 0f
            playerVx = 0f
            speed = 26f
            clearEntities()
            seedShowcaseTraffic()
            soundEngine.setEngineState(false, 0f, false, false)
        }
        emitSnapshotNow()
    }

    fun selectOrBuyCar(index: Int): Boolean {
        if (index !in AVAILABLE_CARS.indices) return false
        val spec = AVAILABLE_CARS[index]
        synchronized(stateLock) {
            if (unlockedCarIds.contains(spec.id)) {
                selectedCarIndex = index
                prefs.selectedCarIndex = index
                emitSnapshotNow()
                return true
            }
            if (totalCoins >= spec.price) {
                totalCoins -= spec.price
                prefs.totalCoins = totalCoins
                unlockedCarIds = unlockedCarIds + spec.id
                prefs.unlockedCarIds = unlockedCarIds
                selectedCarIndex = index
                prefs.selectedCarIndex = index
                soundEngine.playCheckpoint()
                emitSnapshotNow()
                return true
            }
        }
        return false
    }

    fun selectPaint(index: Int) {
        if (index !in AVAILABLE_PAINTS.indices) return
        synchronized(stateLock) {
            selectedPaintIndex = index
            prefs.selectedPaintIndex = index
        }
        emitSnapshotNow()
    }

    fun addGarageDrag(deltaX: Float) {
        synchronized(stateLock) {
            garageYawOffset = TrackMath.wrapAngle(garageYawOffset + deltaX * 0.45f)
        }
    }

    fun startRace() {
        synchronized(stateLock) {
            screen = GameScreen.PLAYING
            worldDistance = 0f
            playerX = 0f
            playerVx = 0f
            speed = 24f
            frontSteerDeg = 0f
            carRollDeg = 0f
            carYawDeg = 0f
            carPitchDeg = 0f
            nitroAmount = 1f
            isBoosting = false
            boostPadTimer = 0f
            shakeTimer = 0f
            shakeIntensity = 0f
            invulnTimer = 0f
            shields = maxShields
            combo = 1
            comboTimer = 0f
            scoreFloat = 0f
            runCoins = 0
            nearMissCount = 0
            timeRemaining = 45f
            isFinishWin = false
            isNewBest = false
            nextCheckpointMeters = 500
            countdownTimer = 1.95f
            lastCountdownInt = 4
            trafficSpawnAccum = 0f
            pickupSpawnAccum = 0f
            activeEvent = null
            activeEventTimer = 0f
            steerLeftHeld = false
            steerRightHeld = false
            brakeHeld = false
            nitroHeld = false

            clearEntities()
            // Spawn welcoming starter coins + boost pad right ahead!
            spawnCoinArc(0f, 38f, 6)
            spawnPickup(2, TrackMath.laneCenter(2), 92f)
            spawnTrafficCar(TrackMath.laneCenter(0), 68f)
            spawnTrafficCar(TrackMath.laneCenter(2), 125f)
        }
        emitSnapshotNow()
    }

    fun pauseGame() {
        synchronized(stateLock) {
            if (screen == GameScreen.PLAYING) {
                screen = GameScreen.PAUSED
                steerLeftHeld = false
                steerRightHeld = false
                brakeHeld = false
                nitroHeld = false
                soundEngine.setEngineState(false, 0f, false, false)
            }
        }
        emitSnapshotNow()
    }

    fun resumeGame() {
        synchronized(stateLock) {
            if (screen == GameScreen.PAUSED) {
                screen = GameScreen.PLAYING
            }
        }
        emitSnapshotNow()
    }

    fun update(rawDt: Float) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        var shouldEmit = false

        synchronized(stateLock) {
            idleTime += dt
            if (activeEventTimer > 0f) {
                activeEventTimer -= dt
                if (activeEventTimer <= 0f) {
                    activeEvent = null
                    shouldEmit = true
                }
            }

            when (screen) {
                GameScreen.TITLE -> {
                    val cruise = 24f
                    worldDistance += cruise * dt
                    wheelSpinDeg = (wheelSpinDeg + cruise * dt * 165f) % 360f
                    playerX = kotlin.math.sin(idleTime * 0.55f) * 0.7f
                    carRollDeg = kotlin.math.cos(idleTime * 0.55f) * -2.2f
                    // Gentle traffic cruise on title screen
                    for (t in trafficPool) {
                        if (!t.active) continue
                        t.dz -= (cruise - t.speed * 0.7f) * dt
                        if (t.dz < -16f) {
                            t.dz = TrackMath.VISIBLE_DISTANCE - 10f
                            t.laneX = TrackMath.laneCenter(Random.nextInt(3))
                        }
                    }
                }
                GameScreen.GARAGE -> {
                    wheelSpinDeg = (wheelSpinDeg + 10f * dt) % 360f
                    carRollDeg *= 0.9f
                    carYawDeg *= 0.9f
                }
                GameScreen.PAUSED, GameScreen.GAME_OVER -> {
                    updateParticles(dt)
                    if (shakeTimer > 0f) shakeTimer = max(0f, shakeTimer - dt)
                }
                GameScreen.PLAYING -> {
                    updatePlaying(dt)
                }
            }
        }

        val now = System.currentTimeMillis()
        if (shouldEmit || now - lastSnapshotMs >= 33L) {
            lastSnapshotMs = now
            _hudState.value = buildSnapshot()
        }
    }

    private fun updatePlaying(dt: Float) {
        val car = currentCar()

        // Countdown phase before launch
        if (countdownTimer > 0f) {
            countdownTimer -= dt
            val ceilVal = kotlin.math.ceil(countdownTimer / 0.65f).toInt().coerceAtLeast(0)
            if (ceilVal != lastCountdownInt && ceilVal in 1..3) {
                lastCountdownInt = ceilVal
                soundEngine.playCountdown(false)
            } else if (countdownTimer <= 0f) {
                lastCountdownInt = 0
                soundEngine.playCountdown(true)
                speed = 32f
                pushEvent(GameEventKind.BOOST, "GO!")
            }
            // Gently rev car during countdown
            carPitchDeg = if (ceilVal == 1) -1.2f else 0f
            soundEngine.setEngineState(true, 0.25f + (1.95f - countdownTimer) * 0.12f, false, false)
            return
        }

        if (invulnTimer > 0f) invulnTimer = max(0f, invulnTimer - dt)
        if (shakeTimer > 0f) shakeTimer = max(0f, shakeTimer - dt)
        if (boostPadTimer > 0f) boostPadTimer = max(0f, boostPadTimer - dt)

        // Combo decay
        if (combo > 1) {
            comboTimer -= dt
            if (comboTimer <= 0f) combo = 1
        }

        // Steering input (-1 = left, +1 = right)
        val rawSteer = if (controlMode == ControlMode.TILT) {
            tiltSteerValue.coerceIn(-1f, 1f)
        } else {
            (if (steerRightHeld) 1f else 0f) - (if (steerLeftHeld) 1f else 0f)
        }

        // Nitro boost logic
        val wantNitro = (nitroHeld && nitroAmount > 0.04f) || boostPadTimer > 0f
        if (wantNitro && !isBoosting) {
            soundEngine.playBoostStart()
        }
        isBoosting = wantNitro
        if (nitroHeld && boostPadTimer <= 0f && isBoosting) {
            val drainRate = 0.26f / car.nitroPower
            nitroAmount = (nitroAmount - drainRate * dt).coerceAtLeast(0f)
        } else {
            // Passive trickle recharge + faster near misses
            nitroAmount = (nitroAmount + 0.045f * dt).coerceAtMost(1f)
        }

        // Target speed calculation (smooth progressive escalation by distance)
        val distBonus = (worldDistance / 1500f).coerceAtMost(1.0f) * 14f
        val baseMax = car.maxSpeedMps + distBonus
        val targetSpeed = when {
            isBoosting -> baseMax + 24f * car.nitroPower
            brakeHeld -> 22f
            else -> baseMax
        }
        val accelRate = when {
            isBoosting -> 38f
            brakeHeld -> 42f
            speed < targetSpeed -> 16.5f
            else -> 9.5f
        }
        speed += (targetSpeed - speed).coerceIn(-accelRate * dt, accelRate * dt)
        speed = speed.coerceIn(14f, 118f)

        // Lateral steering physics with gentle centrifugal curve force
        val steerPower = 14.5f * car.handling * (0.65f + 0.35f * (speed / 65f).coerceAtMost(1.2f))
        val targetVx = rawSteer * steerPower
        playerVx += (targetVx - playerVx) * (dt * 10.5f).coerceAtMost(1f)

        // Subtle outward curve pull so curves feel tactile!
        val curve = TrackMath.curvatureX(worldDistance, biome)
        val curvePull = -curve * speed * speed * 0.0085f
        playerX += (playerVx + curvePull) * dt

        // Soft rumble-curb bounce at road edges
        if (playerX < -TrackMath.MAX_CAR_X) {
            playerX = -TrackMath.MAX_CAR_X
            playerVx = max(0f, playerVx * -0.25f)
            if (speed > 34f) {
                shakeTimer = 0.06f
                shakeIntensity = 0.09f
            }
        } else if (playerX > TrackMath.MAX_CAR_X) {
            playerX = TrackMath.MAX_CAR_X
            playerVx = kotlin.math.min(0f, playerVx * -0.25f)
            if (speed > 34f) {
                shakeTimer = 0.06f
                shakeIntensity = 0.09f
            }
        }

        // Visual car dynamics
        frontSteerDeg += (rawSteer * -24f - frontSteerDeg) * (dt * 12f).coerceAtMost(1f)
        carRollDeg += (rawSteer * -6.5f - carRollDeg) * (dt * 9f).coerceAtMost(1f)
        carYawDeg += (rawSteer * -7.5f - carYawDeg) * (dt * 10f).coerceAtMost(1f)
        val targetPitch = when {
            isBoosting -> -2.8f
            brakeHeld -> 2.4f
            else -> 0f
        }
        carPitchDeg += (targetPitch - carPitchDeg) * (dt * 8f).coerceAtMost(1f)

        val stepDist = speed * dt
        worldDistance += stepDist
        wheelSpinDeg = (wheelSpinDeg + stepDist * 165f) % 360f

        // Score & Checkpoints
        scoreFloat += stepDist * 1.6f * combo * if (isBoosting) 1.4f else 1f

        val distM = worldDistance.toInt()
        if (distM >= nextCheckpointMeters) {
            nextCheckpointMeters += 500
            soundEngine.playCheckpoint()
            scoreFloat += 500f
            nitroAmount = (nitroAmount + 0.35f).coerceAtMost(1f)
            if (mode == GameMode.TIME_ATTACK) {
                timeRemaining += 10f
                pushEvent(GameEventKind.CHECKPOINT, "+10s")
            } else {
                pushEvent(GameEventKind.CHECKPOINT, "+500")
            }
        }

        // Time Attack countdown & finish line
        if (mode == GameMode.TIME_ATTACK) {
            timeRemaining -= dt
            if (distM >= targetDistanceMeters) {
                finishRace(win = true)
                return
            }
            if (timeRemaining <= 0f) {
                timeRemaining = 0f
                finishRace(win = false)
                return
            }
        }

        // Spawn traffic smoothly (scales slightly with distance)
        val trafficInterval = (1.15f - (worldDistance / 4500f) * 0.42f).coerceIn(0.55f, 1.15f)
        trafficSpawnAccum += dt
        if (trafficSpawnAccum >= trafficInterval) {
            trafficSpawnAccum = 0f
            spawnTrafficWave()
        }

        // Spawn coins & boost canisters/pads
        pickupSpawnAccum += dt
        if (pickupSpawnAccum >= 1.8f) {
            pickupSpawnAccum = 0f
            val lane = Random.nextInt(3)
            val roll = Random.nextFloat()
            when {
                roll < 0.56f -> spawnCoinArc(TrackMath.laneCenter(lane), TrackMath.VISIBLE_DISTANCE - 10f, 5)
                roll < 0.80f -> spawnPickup(2, TrackMath.laneCenter(lane), TrackMath.VISIBLE_DISTANCE - 12f)
                else -> spawnPickup(1, TrackMath.laneCenter(lane), TrackMath.VISIBLE_DISTANCE - 12f)
            }
        }

        // Update traffic & check near-misses / collisions
        for (t in trafficPool) {
            if (!t.active) continue
            val dzBefore = t.dz
            t.dz -= (speed - t.speed) * dt
            if (t.hit) {
                t.hitTimer += dt
                t.laneX += (if (t.laneX >= playerX) 7.5f else -7.5f) * dt
            }
            if (t.dz < -18f || t.dz > TrackMath.VISIBLE_DISTANCE + 25f) {
                t.active = false
                continue
            }

            if (t.hit) continue

            val dx = abs(playerX - t.laneX)
            val hitX = if (t.type == 3) 2.00f else 1.85f
            val hitZ = if (t.type == 3) 4.45f else 4.05f

            if (abs(t.dz) < hitZ && dx < hitX) {
                if (invulnTimer <= 0f) {
                    handleCollision(t)
                }
            } else if (!t.nearMissed && dzBefore > 0f && t.dz <= 0f && dx < 3.45f && speed > 36f) {
                // Satisfying near miss!
                t.nearMissed = true
                nearMissCount++
                combo = (combo + 1).coerceAtMost(8)
                comboTimer = 4.2f
                val bonus = 100 * combo
                scoreFloat += bonus
                nitroAmount = (nitroAmount + 0.22f).coerceAtMost(1f)
                soundEngine.playNearMiss(combo)
                pushEvent(GameEventKind.NEAR_MISS, "+$bonus")
            }
        }

        // Update pickups
        for (p in pickupPool) {
            if (!p.active) continue
            p.dz -= speed * dt
            if (p.dz < -10f) {
                p.active = false
                continue
            }
            val dx = abs(playerX - p.x)
            val dzAbs = abs(p.dz)
            val hitR = if (p.kind == 2) 1.95f else 1.55f
            if (dx < hitR && dzAbs < (if (p.kind == 2) 3.2f else 2.2f)) {
                p.active = false
                when (p.kind) {
                    0 -> { // Coin
                        runCoins += 1
                        scoreFloat += 25f * combo
                        soundEngine.playCoin()
                        emitSparks(p.x, 0.9f, -p.dz, 1.0f, 0.85f, 0.15f, 5)
                    }
                    1 -> { // Nitro canister
                        nitroAmount = (nitroAmount + 0.45f).coerceAtMost(1f)
                        scoreFloat += 75f
                        soundEngine.playBoostStart()
                        emitSparks(p.x, 0.9f, -p.dz, 0.05f, 0.95f, 1.0f, 7)
                        pushEvent(GameEventKind.BOOST, "NITRO +45%")
                    }
                    2 -> { // Road speed boost pad!
                        boostPadTimer = 1.65f
                        nitroAmount = (nitroAmount + 0.20f).coerceAtMost(1f)
                        scoreFloat += 120f
                        soundEngine.playBoostStart()
                        pushEvent(GameEventKind.BOOST, "OVERDRIVE!")
                    }
                }
            }
        }

        // Exhaust / nitro sparks
        if (isBoosting && Random.nextFloat() < 0.65f) {
            emitSparks(
                x = playerX + (if (Random.nextBoolean()) -0.42f else 0.42f),
                y = 0.32f,
                z = 2.4f,
                r = 0.10f, g = 0.92f, b = 1.0f,
                count = 1
            )
        }

        updateParticles(dt)

        soundEngine.setEngineState(
            active = true,
            speedRatio = (speed / car.maxSpeedMps).coerceIn(0f, 1.35f),
            isBoosting = isBoosting,
            isBraking = brakeHeld
        )
    }

    private fun handleCollision(t: TrafficCar) {
        t.hit = true
        invulnTimer = 1.45f
        shakeTimer = 0.34f
        shakeIntensity = 0.48f
        speed = (speed * 0.44f).coerceAtLeast(18f)
        combo = 1
        boostPadTimer = 0f
        soundEngine.playHit()
        emitSparks(playerX, 0.7f, -1.6f, 1.0f, 0.55f, 0.12f, 16)

        if (mode == GameMode.ENDLESS) {
            shields -= 1
            pushEvent(GameEventKind.HIT, if (shields > 0) "SHIELD -1" else "CRASH!")
            if (shields <= 0) {
                finishRace(win = false)
            }
        } else {
            // In Time Attack, collisions slow you down & shave 2s instead of instant crash
            timeRemaining = (timeRemaining - 2.0f).coerceAtLeast(0f)
            pushEvent(GameEventKind.HIT, "-2.0s")
        }
    }

    private fun finishRace(win: Boolean) {
        screen = GameScreen.GAME_OVER
        isFinishWin = win
        steerLeftHeld = false
        steerRightHeld = false
        brakeHeld = false
        nitroHeld = false
        isBoosting = false
        soundEngine.setEngineState(false, 0f, false, false)

        val finalScore = scoreFloat.toInt()
        if (win) scoreFloat += (timeRemaining * 120f)
        val totalFinalScore = scoreFloat.toInt()

        // Award distance coin bonus so progression always feels rewarding
        val bonusCoins = (worldDistance / 180f).toInt() + (if (win) 50 else 0)
        runCoins += bonusCoins
        totalCoins += runCoins
        prefs.totalCoins = totalCoins

        if (mode == GameMode.ENDLESS) {
            if (totalFinalScore > bestScoreEndless) {
                bestScoreEndless = totalFinalScore
                prefs.bestScoreEndless = totalFinalScore
                isNewBest = true
            }
        } else if (win || totalFinalScore > bestScoreTimeAttack) {
            if (totalFinalScore > bestScoreTimeAttack) {
                bestScoreTimeAttack = totalFinalScore
                prefs.bestScoreTimeAttack = totalFinalScore
                isNewBest = true
            }
        }
        emitSnapshotNow()
    }

    private fun spawnTrafficWave() {
        val blockedLane = Random.nextInt(3)
        val dz = TrackMath.VISIBLE_DISTANCE - 4f
        // Ensure we never spawn an impossible 3-lane solid wall
        val firstLane = blockedLane
        if (isLaneClearAt(firstLane, dz, 36f)) {
            spawnTrafficCar(TrackMath.laneCenter(firstLane), dz)
        }
        if (Random.nextFloat() < 0.48f) {
            val secondLane = (blockedLane + 1 + Random.nextInt(2)) % 3
            if (isLaneClearAt(secondLane, dz + 14f, 40f)) {
                spawnTrafficCar(TrackMath.laneCenter(secondLane), dz + 12f + Random.nextFloat() * 14f)
            }
        }
    }

    private fun isLaneClearAt(laneIndex: Int, dz: Float, minGap: Float): Boolean {
        val lx = TrackMath.laneCenter(laneIndex)
        for (t in trafficPool) {
            if (t.active && abs(t.laneX - lx) < 1.5f && abs(t.dz - dz) < minGap) return false
        }
        return true
    }

    private fun spawnTrafficCar(laneX: Float, dz: Float) {
        val slot = trafficPool.firstOrNull { !it.active } ?: return
        val pal = trafficPalette[Random.nextInt(trafficPalette.size)]
        slot.active = true
        slot.laneX = laneX
        slot.targetLaneX = laneX
        slot.dz = dz
        slot.speed = 21f + Random.nextFloat() * 14f
        slot.type = Random.nextInt(4)
        slot.r = pal[0]
        slot.g = pal[1]
        slot.b = pal[2]
        slot.nearMissed = false
        slot.hit = false
        slot.hitTimer = 0f
    }

    private fun spawnCoinArc(laneX: Float, startDz: Float, count: Int) {
        for (i in 0 until count) {
            spawnPickup(0, laneX, startDz + i * 5.8f)
        }
    }

    private fun spawnPickup(kind: Int, x: Float, dz: Float) {
        val slot = pickupPool.firstOrNull { !it.active } ?: return
        slot.active = true
        slot.kind = kind
        slot.x = x
        slot.dz = dz
    }

    private fun emitSparks(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, count: Int) {
        var spawned = 0
        for (p in sparkPool) {
            if (p.active) continue
            p.active = true
            p.x = x
            p.y = y
            p.z = z
            p.vx = (Random.nextFloat() - 0.5f) * 9f
            p.vy = 2.5f + Random.nextFloat() * 6.5f
            p.vz = (Random.nextFloat() - 0.5f) * 6f
            p.maxLife = 0.25f + Random.nextFloat() * 0.28f
            p.life = p.maxLife
            p.r = r
            p.g = g
            p.b = b
            spawned++
            if (spawned >= count) break
        }
    }

    private fun updateParticles(dt: Float) {
        for (p in sparkPool) {
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) {
                p.active = false
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            p.vy -= 14f * dt
            if (p.y < 0.08f) {
                p.y = 0.08f
                p.vy *= -0.4f
            }
        }
    }

    private fun clearEntities() {
        for (t in trafficPool) t.active = false
        for (p in pickupPool) p.active = false
        for (s in sparkPool) s.active = false
    }

    private fun seedShowcaseTraffic() {
        spawnTrafficCar(TrackMath.laneCenter(0), 62f)
        spawnTrafficCar(TrackMath.laneCenter(2), 118f)
        spawnTrafficCar(TrackMath.laneCenter(1), 165f)
    }

    private fun pushEvent(kind: GameEventKind, text: String) {
        eventSeq++
        activeEvent = HudEvent(eventSeq, kind, text)
        activeEventTimer = 1.15f
    }

    private fun buildSnapshot(): HudSnapshot = HudSnapshot(
        screen = screen,
        mode = mode,
        biome = biome,
        cameraMode = cameraMode,
        controlMode = controlMode,
        audioEnabled = audioEnabled,
        selectedCarIndex = selectedCarIndex,
        selectedPaintIndex = selectedPaintIndex,
        unlockedCarIds = unlockedCarIds,
        totalCoins = totalCoins,
        bestScoreEndless = bestScoreEndless,
        bestScoreTimeAttack = bestScoreTimeAttack,
        score = scoreFloat.toInt(),
        distanceMeters = worldDistance.toInt(),
        speedKmh = (speed * 3.6f).toInt(),
        nitro = nitroAmount,
        isBoosting = isBoosting,
        shields = shields,
        maxShields = maxShields,
        combo = combo,
        runCoins = runCoins,
        nearMissCount = nearMissCount,
        timeRemaining = timeRemaining,
        targetDistanceMeters = targetDistanceMeters,
        isFinishWin = isFinishWin,
        isNewBest = isNewBest,
        countdownValue = if (countdownTimer > 0f) kotlin.math.ceil(countdownTimer / 0.65f).toInt().coerceIn(1, 3) else 0,
        activeEvent = activeEvent
    )

    private fun emitSnapshotNow() {
        lastSnapshotMs = System.currentTimeMillis()
        _hudState.value = buildSnapshot()
    }
}
