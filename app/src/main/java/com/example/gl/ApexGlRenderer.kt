package com.example.gl

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.AVAILABLE_CARS
import com.example.game.AVAILABLE_PAINTS
import com.example.game.CameraMode
import com.example.game.GameScreen
import com.example.game.GameSimulation
import com.example.game.TrackBiome
import com.example.game.TrackMath
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * High-speed OpenGL ES 2.0 3D racing renderer:
 * - Gradient sky dome + glowing horizon sun halo
 * - Dynamic curving & undulating road ribbon with alternating asphalt, rumble curbs, lanes & terrain
 * - Biome-specific scenery (palms, neon skyscrapers, snow pines, mountain peaks, gantry arches, lamps)
 * - Articulated 3D player sports car (body roll, steering front wheels, spinning rims, brake glow, nitro flames)
 * - AI traffic vehicles, spinning 3D coins, nitro canisters, speed boost chevron pads, spark particles & speed lines
 */
class ApexGlRenderer(private val sim: GameSimulation) : GLSurfaceView.Renderer {

    private lateinit var litProg: GlShaders.LitProgram
    private lateinit var unlitProg: GlShaders.UnlitProgram

    // Shared static meshes
    private lateinit var playerCarMeshes: Array<GameMeshes.PlayerCarMeshes>
    private lateinit var wheelMesh: LitMesh
    private lateinit var trafficMeshes: Array<GameMeshes.TrafficMesh>
    private lateinit var palmMesh: LitMesh
    private lateinit var pineMesh: LitMesh
    private lateinit var towerMesh: LitMesh
    private lateinit var rockMountainMesh: LitMesh
    private lateinit var snowMountainMesh: LitMesh
    private lateinit var gantryMesh: LitMesh
    private lateinit var lampMesh: LitMesh
    private lateinit var coinMesh: LitMesh
    private lateinit var nitroMesh: LitMesh
    private lateinit var flameMesh: LitMesh
    private lateinit var cubeMesh: LitMesh

    private lateinit var shadowMesh: UnlitMesh
    private lateinit var sunDiscMesh: UnlitMesh
    private lateinit var sunHaloMesh: UnlitMesh

    // Dynamic road ribbon buffer (pre-allocated, zero GC per frame)
    private val roadSegCount = 56
    private val roadSegLen = 4.0f
    // Per segment: terrainL + terrainR + ocean/shoulder + road + curbL + curbR + lane1 + lane2 + edgeL + edgeR = up to 10 quads = 60 verts
    private val maxRoadVerts = roadSegCount * 66
    private val roadData = FloatArray(maxRoadVerts * LitMesh.STRIDE_FLOATS)
    private val roadBuffer: FloatBuffer =
        ByteBuffer.allocateDirect(roadData.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var roadVertCount = 0

    // Dynamic unlit buffer for sky dome + speed lines + boost pads
    private val maxUnlitVerts = 256
    private val unlitData = FloatArray(maxUnlitVerts * UnlitMesh.STRIDE_FLOATS)
    private val unlitBuffer: FloatBuffer =
        ByteBuffer.allocateDirect(unlitData.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var unlitVertCount = 0

    // Pre-allocated matrices
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val tempMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val identityMatrix = FloatArray(16)

    private var lastFrameNs = 0L
    private var aspectRatio = 1f
    private var curFov = 58f
    private var camX = 0f
    private var camY = 3.2f
    private var camZ = 7.4f
    private var lookX = 0f
    private var lookY = 1.1f
    private var lookZ = -18f

    private val neutralTint = floatArrayOf(1f, 1f, 1f)
    private val brakeGlowTint = floatArrayOf(1f, 0.14f, 0.18f)
    private val flameCoreTint = floatArrayOf(1f, 0.92f, 0.45f)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        // Disable back-face culling so thin road strips & fronds render crisply from every angle
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glClearColor(0.05f, 0.08f, 0.14f, 1f)

        litProg = GlShaders.createLitProgram()
        unlitProg = GlShaders.createUnlitProgram()

        playerCarMeshes = Array(3) { GameMeshes.buildPlayerCar(it) }
        wheelMesh = GameMeshes.buildWheel()
        trafficMeshes = Array(4) { GameMeshes.buildTrafficCar(it) }
        palmMesh = GameMeshes.buildPalmTree()
        pineMesh = GameMeshes.buildPineTree()
        towerMesh = GameMeshes.buildSkyscraper()
        rockMountainMesh = GameMeshes.buildMountainPeak(false)
        snowMountainMesh = GameMeshes.buildMountainPeak(true)
        gantryMesh = GameMeshes.buildGantryArch()
        lampMesh = GameMeshes.buildStreetLamp()
        coinMesh = GameMeshes.buildCoin()
        nitroMesh = GameMeshes.buildNitroCanister()
        flameMesh = GameMeshes.buildFlameCone()
        cubeMesh = GameMeshes.buildUnitCube()

        shadowMesh = GameMeshes.buildContactShadow()
        sunDiscMesh = GameMeshes.buildGlowDisc(1f, 0.96f, 0.80f, 0.96f)
        sunHaloMesh = GameMeshes.buildGlowDisc(1f, 0.56f, 0.25f, 0.34f)

        Matrix.setIdentityM(identityMatrix, 0)
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        aspectRatio = width.toFloat() / height.coerceAtLeast(1).toFloat()
        updateProjection(curFov)
    }

    private fun updateProjection(fovDeg: Float) {
        val adjFov = if (aspectRatio < 0.7f) fovDeg + 8f else fovDeg // extra sightline in tall portrait
        Matrix.perspectiveM(projMatrix, 0, adjFov, aspectRatio, 0.5f, 360f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
        lastFrameNs = nowNs

        // Step simulation
        sim.update(dt)

        // Snapshot render state under lock quickly
        val screen: GameScreen
        val biome: TrackBiome
        val camMode: CameraMode
        val worldDist: Float
        val playerX: Float
        val speed: Float
        val wheelSpin: Float
        val frontSteer: Float
        val rollDeg: Float
        val yawDeg: Float
        val pitchDeg: Float
        val isBoosting: Boolean
        val isBraking: Boolean
        val invuln: Float
        val shakeT: Float
        val shakeInt: Float
        val carIdx: Int
        val paintIdx: Int
        val idleT: Float
        val garageYaw: Float

        synchronized(sim.stateLock) {
            screen = sim.screen
            biome = sim.biome
            camMode = sim.cameraMode
            worldDist = sim.worldDistance
            playerX = sim.playerX
            speed = sim.speed
            wheelSpin = sim.wheelSpinDeg
            frontSteer = sim.frontSteerDeg
            rollDeg = sim.carRollDeg
            yawDeg = sim.carYawDeg
            pitchDeg = sim.carPitchDeg
            isBoosting = sim.isBoosting
            isBraking = sim.brakeHeld
            invuln = sim.invulnTimer
            shakeT = sim.shakeTimer
            shakeInt = sim.shakeIntensity
            carIdx = sim.selectedCarIndex.coerceIn(0, AVAILABLE_CARS.lastIndex)
            paintIdx = sim.selectedPaintIndex.coerceIn(0, AVAILABLE_PAINTS.lastIndex)
            idleT = sim.idleTime
            garageYaw = sim.garageYawOffset
        }

        // Dynamic FOV kick with speed / Nitro
        val targetFov = when {
            screen == GameScreen.GARAGE -> 46f
            screen == GameScreen.TITLE -> 54f
            isBoosting -> 72f
            else -> 56f + ((speed - 25f) / 60f).coerceIn(0f, 1f) * 9f
        }
        curFov += (targetFov - curFov) * (dt * 7f).coerceAtMost(1f)
        updateProjection(curFov)

        // Compute dynamic camera placement
        updateCamera(screen, camMode, playerX, idleT, garageYaw, shakeT, shakeInt, dt)
        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glClearColor(biome.fogColor[0], biome.fogColor[1], biome.fogColor[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // 1. Sky gradient + glowing sun (drawn without depth write behind everything)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        drawSkyGradient(biome)
        drawSunAndHalo(biome, worldDist, screen)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)

        // 2. Setup lit shader uniforms for world geometry
        GLES20.glUseProgram(litProg.program)
        GLES20.glUniform3f(litProg.uLightDir, biome.lightDir[0], biome.lightDir[1], biome.lightDir[2])
        GLES20.glUniform3f(litProg.uFogColor, biome.fogColor[0], biome.fogColor[1], biome.fogColor[2])
        GLES20.glUniform3f(litProg.uCamPos, camX, camY, camZ)
        GLES20.glUniform1f(litProg.uFogStart, 58f)
        GLES20.glUniform1f(litProg.uFogEnd, 212f)
        GLES20.glUniform1f(litProg.uAmbientBoost, if (biome.isNight) 0.78f else 1.05f)

        // 3. Curving & undulating 3D road, rumble curbs, lane dashes, terrain skirt
        buildRoadRibbon(worldDist, biome)
        drawDynamicLitMesh(roadBuffer, roadVertCount, identityMatrix, specular = 0.08f, neutralTint, 0f)

        // 4. Scenery props along both sides of the curving road + overhead checkpoint gantries
        drawScenery(worldDist, biome)

        // 5. Boost pads on road surface + ground contact shadows (blended above road)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        drawBoostPads(worldDist, biome)
        if (screen != GameScreen.PLAYING || camMode != CameraMode.HOOD) {
            drawContactShadow(playerX, 0f, 0f, 1.08f)
        }
        drawTrafficShadows(worldDist, biome)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)

        // 6. Traffic cars, coins, nitro canisters
        GLES20.glUseProgram(litProg.program)
        drawTrafficCars(worldDist, biome)
        drawPickups(worldDist, biome, idleT)

        // 7. Detailed Player 3D Sports Car (hide in Hood cam)
        val blinkHidden = invuln > 0f && ((idleT * 18f).toInt() % 2 == 0)
        if ((screen != GameScreen.PLAYING || camMode != CameraMode.HOOD) && !blinkHidden) {
            val paint = AVAILABLE_PAINTS[paintIdx]
            drawPlayerCar(
                carStyle = AVAILABLE_CARS[carIdx].bodyStyle,
                paintRgb = paint.rgb,
                stripeRgb = paint.stripeRgb,
                x = playerX,
                rollDeg = rollDeg,
                yawDeg = yawDeg,
                pitchDeg = pitchDeg,
                wheelSpinDeg = wheelSpin,
                frontSteerDeg = frontSteer,
                isBoosting = isBoosting,
                isBraking = isBraking,
                idleT = idleT
            )
        }

        // 8. Spark particles
        drawSparks()

        // 9. Speed lines HUD overlay in 3D screen-space during high speed / Nitro!
        if (screen == GameScreen.PLAYING && (isBoosting || speed > 58f)) {
            drawSpeedLines(isBoosting, speed, idleT)
        }
    }

    private fun updateCamera(
        screen: GameScreen,
        camMode: CameraMode,
        playerX: Float,
        idleT: Float,
        garageYaw: Float,
        shakeT: Float,
        shakeInt: Float,
        dt: Float
    ) {
        val sx = if (shakeT > 0f) (Random.nextFloat() - 0.5f) * shakeInt else 0f
        val sy = if (shakeT > 0f) (Random.nextFloat() - 0.5f) * shakeInt * 0.7f else 0f

        when (screen) {
            GameScreen.TITLE -> {
                // Hero low 3/4 rear-side showcase cruising down the highway
                val sway = sin(idleT * 0.42f) * 2.1f
                val targetX = playerX + 2.8f + sway
                val targetY = 2.45f
                val targetZ = 6.9f
                camX += (targetX - camX) * (dt * 4f).coerceAtMost(1f)
                camY += (targetY - camY) * (dt * 4f).coerceAtMost(1f)
                camZ += (targetZ - camZ) * (dt * 4f).coerceAtMost(1f)
                lookX = playerX * 0.5f
                lookY = 0.95f
                lookZ = -9.5f
            }
            GameScreen.GARAGE -> {
                // Smooth turntable orbit around car (draggable!)
                val angle = Math.toRadians((34f + garageYaw + sin(idleT * 0.3f) * 8f).toDouble()).toFloat()
                val radius = 6.2f
                camX = playerX + sin(angle) * radius
                camY = 2.05f
                camZ = cos(angle) * radius
                lookX = playerX
                lookY = 0.72f
                lookZ = 0f
            }
            else -> {
                when (camMode) {
                    CameraMode.CHASE -> {
                        val tx = playerX * 0.78f
                        camX += (tx - camX) * (dt * 9.5f).coerceAtMost(1f)
                        camY += (2.85f - camY) * (dt * 8f).coerceAtMost(1f)
                        camZ += (7.15f - camZ) * (dt * 8f).coerceAtMost(1f)
                        lookX = playerX * 0.92f
                        lookY = 1.05f
                        lookZ = -18f
                    }
                    CameraMode.HIGH -> {
                        val tx = playerX * 0.72f
                        camX += (tx - camX) * (dt * 9f).coerceAtMost(1f)
                        camY += (4.85f - camY) * (dt * 8f).coerceAtMost(1f)
                        camZ += (9.6f - camZ) * (dt * 8f).coerceAtMost(1f)
                        lookX = playerX * 0.85f
                        lookY = 0.8f
                        lookZ = -22f
                    }
                    CameraMode.HOOD -> {
                        camX = playerX
                        camY = 1.18f
                        camZ = -0.35f
                        lookX = playerX
                        lookY = 1.05f
                        lookZ = -28f
                    }
                }
                camX += sx
                camY += sy
            }
        }
    }

    private fun drawSkyGradient(biome: TrackBiome) {
        val top = biome.skyTop
        val hor = biome.skyHorizon
        unlitVertCount = 0
        // Fullscreen NDC quad (z = 0.999)
        pushUnlitQuad(
            -1f, 1f, 0.999f, top[0], top[1], top[2], 1f,
            1f, 1f, 0.999f, top[0], top[1], top[2], 1f,
            1f, -0.18f, 0.999f, hor[0], hor[1], hor[2], 1f,
            -1f, -0.18f, 0.999f, hor[0], hor[1], hor[2], 1f
        )
        // Lower horizon fill below horizon line
        pushUnlitQuad(
            -1f, -0.18f, 0.999f, hor[0], hor[1], hor[2], 1f,
            1f, -0.18f, 0.999f, hor[0], hor[1], hor[2], 1f,
            1f, -1f, 0.999f, biome.fogColor[0], biome.fogColor[1], biome.fogColor[2], 1f,
            -1f, -1f, 0.999f, biome.fogColor[0], biome.fogColor[1], biome.fogColor[2], 1f
        )
        flushUnlit(identityMatrix, 1f)
    }

    private fun drawSunAndHalo(biome: TrackBiome, worldDist: Float, screen: GameScreen) {
        if (screen == GameScreen.GARAGE) return
        val curveShift = -TrackMath.slopeX(worldDist, biome) * 28f
        val sunX = curveShift.coerceIn(-48f, 48f)
        val sunY = if (biome.isNight) 28f else 22f
        val sunZ = -195f

        GLES20.glUseProgram(unlitProg.program)
        // Soft wide outer halo
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, sunX, sunY, sunZ)
        Matrix.scaleM(modelMatrix, 0, 56f, 56f, 1f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawStaticUnlit(sunHaloMesh, mvpMatrix, if (biome.isNight) 0.55f else 0.72f)

        // Bright sun / neon moon core
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, sunX, sunY, sunZ + 0.5f)
        Matrix.scaleM(modelMatrix, 0, 17f, 17f, 1f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawStaticUnlit(sunDiscMesh, mvpMatrix, 0.92f)
    }

    private fun buildRoadRibbon(worldDist: Float, biome: TrackBiome) {
        roadVertCount = 0
        val startOffset = -(worldDist % roadSegLen) - roadSegLen * 2f
        val segIndexBase = floor(worldDist / roadSegLen).toInt()
        val roadHW = TrackMath.ROAD_HALF_WIDTH
        val curbW = 0.68f
        val terrainOuter = 82f

        for (i in 0 until roadSegCount) {
            val z0 = startOffset + i * roadSegLen
            val z1 = z0 + roadSegLen
            val x0 = TrackMath.relX(z0, worldDist, biome)
            val y0 = TrackMath.relY(z0, worldDist, biome)
            val x1 = TrackMath.relX(z1, worldDist, biome)
            val y1 = TrackMath.relY(z1, worldDist, biome)
            val absIdx = segIndexBase + i - 2
            val alt = (absIdx and 1) == 0

            val rCol = if (alt) biome.roadColor else biome.roadAltColor
            val tCol = if (alt) biome.terrainA else biome.terrainB
            val cCol = if (alt) biome.curbA else biome.curbB

            val oz0 = -z0
            val oz1 = -z1

            // Left & right wide horizon terrain skirts
            pushRoadQuad(
                x0 - terrainOuter, y0 - 0.08f, oz0,
                x0 - roadHW, y0 - 0.04f, oz0,
                x1 - roadHW, y1 - 0.04f, oz1,
                x1 - terrainOuter, y1 - 0.08f, oz1,
                tCol[0], tCol[1], tCol[2]
            )
            pushRoadQuad(
                x0 + roadHW, y0 - 0.04f, oz0,
                x0 + terrainOuter, y0 - 0.08f, oz0,
                x1 + terrainOuter, y1 - 0.08f, oz1,
                x1 + roadHW, y1 - 0.04f, oz1,
                tCol[0], tCol[1], tCol[2]
            )

            // Ocean strip (Coastal) / snowy bank (Alpine) / reflective harbor (Tokyo)
            pushRoadQuad(
                x0 - terrainOuter, y0 - 0.02f, oz0,
                x0 - roadHW - 11.5f, y0 - 0.02f, oz0,
                x1 - roadHW - 11.5f, y1 - 0.02f, oz1,
                x1 - terrainOuter, y1 - 0.02f, oz1,
                biome.shoulderColor[0], biome.shoulderColor[1], biome.shoulderColor[2]
            )

            // Main asphalt roadway
            pushRoadQuad(
                x0 - roadHW, y0, oz0,
                x0 + roadHW, y0, oz0,
                x1 + roadHW, y1, oz1,
                x1 - roadHW, y1, oz1,
                rCol[0], rCol[1], rCol[2]
            )

            // Rumble curbs (alternating vivid motorsport colors!)
            pushRoadQuad(
                x0 - roadHW - curbW, y0 + 0.02f, oz0,
                x0 - roadHW, y0 + 0.02f, oz0,
                x1 - roadHW, y1 + 0.02f, oz1,
                x1 - roadHW - curbW, y1 + 0.02f, oz1,
                cCol[0], cCol[1], cCol[2]
            )
            pushRoadQuad(
                x0 + roadHW, y0 + 0.02f, oz0,
                x0 + roadHW + curbW, y0 + 0.02f, oz0,
                x1 + roadHW + curbW, y1 + 0.02f, oz1,
                x1 + roadHW, y1 + 0.02f, oz1,
                cCol[0], cCol[1], cCol[2]
            )

            // Dashed lane dividers between the 3 lanes
            if ((absIdx % 3) == 0) {
                val laneDiv = TrackMath.LANE_WIDTH * 0.5f
                val lw = 0.13f
                pushRoadQuad(
                    x0 - laneDiv - lw, y0 + 0.025f, oz0,
                    x0 - laneDiv + lw, y0 + 0.025f, oz0,
                    x1 - laneDiv + lw, y1 + 0.025f, oz1,
                    x1 - laneDiv - lw, y1 + 0.025f, oz1,
                    biome.laneColor[0], biome.laneColor[1], biome.laneColor[2]
                )
                pushRoadQuad(
                    x0 + laneDiv - lw, y0 + 0.025f, oz0,
                    x0 + laneDiv + lw, y0 + 0.025f, oz0,
                    x1 + laneDiv + lw, y1 + 0.025f, oz1,
                    x1 + laneDiv - lw, y1 + 0.025f, oz1,
                    biome.laneColor[0], biome.laneColor[1], biome.laneColor[2]
                )
            }

            // Crisp continuous edge lines
            val edgeX = roadHW - 0.25f
            val ew = 0.11f
            pushRoadQuad(
                x0 - edgeX - ew, y0 + 0.025f, oz0,
                x0 - edgeX + ew, y0 + 0.025f, oz0,
                x1 - edgeX + ew, y1 + 0.025f, oz1,
                x1 - edgeX - ew, y1 + 0.025f, oz1,
                0.95f, 0.96f, 0.98f
            )
            pushRoadQuad(
                x0 + edgeX - ew, y0 + 0.025f, oz0,
                x0 + edgeX + ew, y0 + 0.025f, oz0,
                x1 + edgeX + ew, y1 + 0.025f, oz1,
                x1 + edgeX - ew, y1 + 0.025f, oz1,
                0.95f, 0.96f, 0.98f
            )
        }

        roadBuffer.position(0)
        roadBuffer.put(roadData, 0, roadVertCount * LitMesh.STRIDE_FLOATS)
        roadBuffer.position(0)
    }

    private fun drawScenery(worldDist: Float, biome: TrackBiome) {
        val spacing = 18f
        val firstProp = floor(worldDist / spacing).toInt()
        val numSteps = 12

        for (i in 0..numSteps) {
            val idx = firstProp + i
            val propWorldZ = idx * spacing
            val dz = propWorldZ - worldDist
            if (dz < -6f || dz > TrackMath.VISIBLE_DISTANCE - 4f) continue

            val rx = TrackMath.relX(dz, worldDist, biome)
            val ry = TrackMath.relY(dz, worldDist, biome)
            val oz = -dz

            // Left & right primary roadside props
            when (biome) {
                TrackBiome.COASTAL -> {
                    drawLitAt(palmMesh, rx - 9.2f, ry, oz, 0f, (idx * 47 % 360).toFloat(), 0f, 1.05f, 0.04f)
                    drawLitAt(palmMesh, rx + 9.4f, ry, oz, 0f, (idx * 83 % 360).toFloat(), 0f, 1.05f, 0.04f)
                    if (idx % 3 == 0) {
                        drawLitAt(rockMountainMesh, rx + 34f, ry - 0.5f, oz, 0f, (idx * 29 % 360).toFloat(), 0f, 1.15f, 0.02f)
                    }
                }
                TrackBiome.TOKYO -> {
                    drawLitAt(lampMesh, rx - 7.3f, ry, oz, 0f, 0f, 0f, 1.0f, 0.25f)
                    drawLitAt(lampMesh, rx + 7.3f, ry, oz, 0f, 180f, 0f, 1.0f, 0.25f)
                    if (idx % 2 == 0) {
                        val hScale = 0.75f + ((idx * 17) and 7) * 0.14f
                        drawLitAtScaled(towerMesh, rx - 16.5f, ry, oz, 1.0f, hScale, 1.0f, 0.45f)
                        drawLitAtScaled(towerMesh, rx + 16.5f, ry, oz, 1.0f, hScale * 1.12f, 1.0f, 0.45f)
                    }
                }
                TrackBiome.ALPINE -> {
                    drawLitAt(pineMesh, rx - 9.5f, ry, oz, 0f, (idx * 53 % 360).toFloat(), 0f, 1.1f, 0.05f)
                    drawLitAt(pineMesh, rx + 9.8f, ry, oz, 0f, (idx * 91 % 360).toFloat(), 0f, 1.1f, 0.05f)
                    if (idx % 3 == 0) {
                        drawLitAt(snowMountainMesh, rx - 38f, ry - 1f, oz, 0f, 22f, 0f, 1.25f, 0.12f)
                        drawLitAt(snowMountainMesh, rx + 40f, ry - 1f, oz, 0f, 110f, 0f, 1.35f, 0.12f)
                    }
                }
            }

            // Overhead Highway Gantry Arch every ~90m
            if (idx % 5 == 0) {
                drawLitAt(gantryMesh, rx, ry, oz, 0f, 0f, 0f, 1.0f, 0.35f)
            }
        }
    }

    private fun drawBoostPads(worldDist: Float, biome: TrackBiome) {
        unlitVertCount = 0
        synchronized(sim.stateLock) {
            for (p in sim.pickupPool) {
                if (!p.active || p.kind != 2) continue
                val dz = p.dz
                if (dz < -4f || dz > TrackMath.VISIBLE_DISTANCE - 8f) continue
                val rx = TrackMath.relX(dz, worldDist, biome) + p.x
                val ry = TrackMath.relY(dz, worldDist, biome) + 0.05f
                val oz = -dz
                pushUnlitQuad(
                    rx - 1.25f, ry, oz + 2.4f, 0.0f, 0.92f, 1.0f, 0.85f,
                    rx + 1.25f, ry, oz + 2.4f, 0.0f, 0.92f, 1.0f, 0.85f,
                    rx + 1.25f, ry, oz - 2.4f, 0.25f, 1.0f, 0.65f, 0.95f,
                    rx - 1.25f, ry, oz - 2.4f, 0.25f, 1.0f, 0.65f, 0.95f
                )
            }
        }
        if (unlitVertCount > 0) flushUnlit(vpMatrix, 1f)
    }

    private fun drawTrafficShadows(worldDist: Float, biome: TrackBiome) {
        synchronized(sim.stateLock) {
            for (t in sim.trafficPool) {
                if (!t.active || t.dz < -8f || t.dz > TrackMath.VISIBLE_DISTANCE - 10f) continue
                val rx = TrackMath.relX(t.dz, worldDist, biome) + t.laneX
                val ry = TrackMath.relY(t.dz, worldDist, biome)
                drawContactShadow(rx, ry, -t.dz, 1.0f)
            }
        }
    }

    private fun drawTrafficCars(worldDist: Float, biome: TrackBiome) {
        synchronized(sim.stateLock) {
            for (t in sim.trafficPool) {
                if (!t.active || t.dz < -10f || t.dz > TrackMath.VISIBLE_DISTANCE - 6f) continue
                val rx = TrackMath.relX(t.dz, worldDist, biome) + t.laneX
                val ry = TrackMath.relY(t.dz, worldDist, biome)
                val oz = -t.dz
                val mesh = trafficMeshes[t.type.coerceIn(0, trafficMeshes.lastIndex)]

                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, rx, ry, oz)
                if (t.hit) {
                    Matrix.rotateM(modelMatrix, 0, t.hitTimer * 180f, 0f, 1f, 0f)
                }
                val tint = floatArrayOf(t.r, t.g, t.b)
                drawStaticLit(mesh.body, modelMatrix, 0.55f, tint, 1.0f)
                drawStaticLit(mesh.trim, modelMatrix, 0.35f, neutralTint, 0.0f)
            }
        }
    }

    private fun drawPickups(worldDist: Float, biome: TrackBiome, idleT: Float) {
        val spin = (idleT * 195f) % 360f
        val bob = sin(idleT * 4.5f) * 0.16f
        synchronized(sim.stateLock) {
            for (p in sim.pickupPool) {
                if (!p.active || p.kind == 2 || p.dz < -4f || p.dz > TrackMath.VISIBLE_DISTANCE - 8f) continue
                val rx = TrackMath.relX(p.dz, worldDist, biome) + p.x
                val ry = TrackMath.relY(p.dz, worldDist, biome) + 0.95f + bob
                val oz = -p.dz

                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, rx, ry, oz)
                Matrix.rotateM(modelMatrix, 0, spin, 0f, 1f, 0f)
                if (p.kind == 0) {
                    drawStaticLit(coinMesh, modelMatrix, 0.95f, neutralTint, 0f)
                } else {
                    drawStaticLit(nitroMesh, modelMatrix, 0.85f, neutralTint, 0f)
                }
            }
        }
    }

    private fun drawPlayerCar(
        carStyle: Int,
        paintRgb: FloatArray,
        stripeRgb: FloatArray,
        x: Float,
        rollDeg: Float,
        yawDeg: Float,
        pitchDeg: Float,
        wheelSpinDeg: Float,
        frontSteerDeg: Float,
        isBoosting: Boolean,
        isBraking: Boolean,
        idleT: Float
    ) {
        val car = playerCarMeshes[carStyle.coerceIn(0, playerCarMeshes.lastIndex)]

        // Base body matrix
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)
        Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)

        drawStaticLit(car.bodyMesh, modelMatrix, 0.85f, paintRgb, 1.0f)
        drawStaticLit(car.stripeMesh, modelMatrix, 0.70f, stripeRgb, 1.0f)
        drawStaticLit(car.trimMesh, modelMatrix, 0.45f, neutralTint, 0f)

        // Glowing brake / taillight bar
        Matrix.setIdentityM(tempMatrix, 0)
        Matrix.translateM(tempMatrix, 0, 0f, 0.62f, 2.20f)
        Matrix.scaleM(tempMatrix, 0, 1.66f, if (isBraking) 0.14f else 0.09f, 0.07f)
        Matrix.multiplyMM(tempMatrix, 0, modelMatrix, 0, tempMatrix, 0)
        drawStaticLit(cubeMesh, tempMatrix, if (isBraking) 1.0f else 0.65f, brakeGlowTint, 1.0f)

        // Four spinning 3D wheels (front pair also steers!)
        val halfW = if (carStyle == 2) 1.02f else 0.96f
        val wheelPositions = arrayOf(
            floatArrayOf(-halfW, 0.36f, -1.28f, 1f),
            floatArrayOf(halfW, 0.36f, -1.28f, 1f),
            floatArrayOf(-halfW, 0.36f, 1.32f, 0f),
            floatArrayOf(halfW, 0.36f, 1.32f, 0f)
        )
        for (wp in wheelPositions) {
            Matrix.setIdentityM(tempMatrix, 0)
            Matrix.translateM(tempMatrix, 0, wp[0], wp[1], wp[2])
            if (wp[3] > 0.5f) {
                Matrix.rotateM(tempMatrix, 0, frontSteerDeg, 0f, 1f, 0f)
            }
            Matrix.rotateM(tempMatrix, 0, -wheelSpinDeg, 1f, 0f, 0f)
            Matrix.multiplyMM(tempMatrix, 0, modelMatrix, 0, tempMatrix, 0)
            drawStaticLit(wheelMesh, tempMatrix, 0.55f, neutralTint, 0f)
        }

        // Dynamic Nitro twin exhaust flames!
        if (isBoosting) {
            val flicker = 0.85f + 0.40f * sin(idleT * 52f)
            for (ex in floatArrayOf(-0.42f, 0.42f)) {
                Matrix.setIdentityM(tempMatrix, 0)
                Matrix.translateM(tempMatrix, 0, ex, 0.29f, 2.28f)
                Matrix.rotateM(tempMatrix, 0, 90f, 1f, 0f, 0f)
                Matrix.scaleM(tempMatrix, 0, 1.15f, 1.4f * flicker, 1.15f)
                Matrix.multiplyMM(tempMatrix, 0, modelMatrix, 0, tempMatrix, 0)
                drawStaticLit(flameMesh, tempMatrix, 0.9f, flameCoreTint, 0.25f)
            }
        }
    }

    private fun drawSparks() {
        synchronized(sim.stateLock) {
            for (p in sim.sparkPool) {
                if (!p.active) continue
                val scale = 0.14f * (p.life / p.maxLife).coerceIn(0.2f, 1f)
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
                Matrix.scaleM(modelMatrix, 0, scale, scale, scale)
                drawStaticLit(cubeMesh, modelMatrix, 0.9f, floatArrayOf(p.r, p.g, p.b), 1.0f)
            }
        }
    }

    private fun drawSpeedLines(isBoosting: Boolean, speed: Float, idleT: Float) {
        val intensity = if (isBoosting) 0.58f else ((speed - 58f) / 30f).coerceIn(0f, 0.35f)
        if (intensity <= 0.02f) return

        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        unlitVertCount = 0

        val lines = if (isBoosting) 14 else 8
        for (i in 0 until lines) {
            val phase = (idleT * 6.5f + i * 0.73f) % 1.0f
            val angle = (i.toFloat() / lines) * TrackMath.TWO_PI + 0.15f
            val r0 = 0.55f + phase * 0.45f
            val r1 = r0 + 0.22f
            val ca = cos(angle); val sa = sin(angle)
            val px = -sa * 0.008f; val py = ca * 0.008f
            val cr = if (isBoosting) 0.12f else 1f
            val cg = if (isBoosting) 0.92f else 1f
            val cb = 1f
            pushUnlitQuad(
                ca * r0 - px, sa * r0 - py, 0.1f, cr, cg, cb, 0f,
                ca * r0 + px, sa * r0 + py, 0.1f, cr, cg, cb, 0f,
                ca * r1 + px, sa * r1 + py, 0.1f, cr, cg, cb, intensity * (1f - phase),
                ca * r1 - px, sa * r1 - py, 0.1f, cr, cg, cb, intensity * (1f - phase)
            )
        }
        flushUnlit(identityMatrix, 1f)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawContactShadow(x: Float, y: Float, z: Float, scale: Float) {
        GLES20.glUseProgram(unlitProg.program)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y + 0.045f, z)
        Matrix.scaleM(modelMatrix, 0, scale, 1f, scale)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        drawStaticUnlit(shadowMesh, mvpMatrix, 1f)
    }

    private fun drawLitAt(mesh: LitMesh, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, scale: Float, spec: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (ry != 0f) Matrix.rotateM(modelMatrix, 0, ry, 0f, 1f, 0f)
        if (rx != 0f) Matrix.rotateM(modelMatrix, 0, rx, 1f, 0f, 0f)
        if (rz != 0f) Matrix.rotateM(modelMatrix, 0, rz, 0f, 0f, 1f)
        if (scale != 1f) Matrix.scaleM(modelMatrix, 0, scale, scale, scale)
        drawStaticLit(mesh, modelMatrix, spec, neutralTint, 0f)
    }

    private fun drawLitAtScaled(mesh: LitMesh, x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, spec: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawStaticLit(mesh, modelMatrix, spec, neutralTint, 0f)
    }

    private fun drawStaticLit(mesh: LitMesh, model: FloatArray, specular: Float, tint: FloatArray, tintAmount: Float) {
        drawLitBuffer(mesh.buffer, mesh.vertexCount, model, specular, tint, tintAmount)
    }

    private fun drawDynamicLitMesh(buffer: FloatBuffer, vertCount: Int, model: FloatArray, specular: Float, tint: FloatArray, tintAmount: Float) {
        drawLitBuffer(buffer, vertCount, model, specular, tint, tintAmount)
    }

    private fun drawLitBuffer(buffer: FloatBuffer, vertCount: Int, model: FloatArray, specular: Float, tint: FloatArray, tintAmount: Float) {
        if (vertCount <= 0) return
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(litProg.uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(litProg.uModel, 1, false, model, 0)
        GLES20.glUniform1f(litProg.uSpecular, specular)
        GLES20.glUniform3f(litProg.uTintColor, tint[0], tint[1], tint[2])
        GLES20.glUniform1f(litProg.uTintAmount, tintAmount)

        buffer.position(0)
        GLES20.glEnableVertexAttribArray(litProg.aPos)
        GLES20.glVertexAttribPointer(litProg.aPos, 3, GLES20.GL_FLOAT, false, LitMesh.STRIDE_BYTES, buffer)

        buffer.position(3)
        GLES20.glEnableVertexAttribArray(litProg.aNormal)
        GLES20.glVertexAttribPointer(litProg.aNormal, 3, GLES20.GL_FLOAT, false, LitMesh.STRIDE_BYTES, buffer)

        buffer.position(6)
        GLES20.glEnableVertexAttribArray(litProg.aColor)
        GLES20.glVertexAttribPointer(litProg.aColor, 3, GLES20.GL_FLOAT, false, LitMesh.STRIDE_BYTES, buffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertCount)
    }

    private fun drawStaticUnlit(mesh: UnlitMesh, mvp: FloatArray, alphaScale: Float) {
        GLES20.glUseProgram(unlitProg.program)
        GLES20.glUniformMatrix4fv(unlitProg.uMvp, 1, false, mvp, 0)
        GLES20.glUniform1f(unlitProg.uAlphaScale, alphaScale)

        mesh.buffer.position(0)
        GLES20.glEnableVertexAttribArray(unlitProg.aPos)
        GLES20.glVertexAttribPointer(unlitProg.aPos, 3, GLES20.GL_FLOAT, false, UnlitMesh.STRIDE_BYTES, mesh.buffer)

        mesh.buffer.position(3)
        GLES20.glEnableVertexAttribArray(unlitProg.aColor)
        GLES20.glVertexAttribPointer(unlitProg.aColor, 4, GLES20.GL_FLOAT, false, UnlitMesh.STRIDE_BYTES, mesh.buffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    }

    private fun flushUnlit(mvp: FloatArray, alphaScale: Float) {
        if (unlitVertCount <= 0) return
        unlitBuffer.position(0)
        unlitBuffer.put(unlitData, 0, unlitVertCount * UnlitMesh.STRIDE_FLOATS)
        unlitBuffer.position(0)

        GLES20.glUseProgram(unlitProg.program)
        GLES20.glUniformMatrix4fv(unlitProg.uMvp, 1, false, mvp, 0)
        GLES20.glUniform1f(unlitProg.uAlphaScale, alphaScale)

        unlitBuffer.position(0)
        GLES20.glEnableVertexAttribArray(unlitProg.aPos)
        GLES20.glVertexAttribPointer(unlitProg.aPos, 3, GLES20.GL_FLOAT, false, UnlitMesh.STRIDE_BYTES, unlitBuffer)

        unlitBuffer.position(3)
        GLES20.glEnableVertexAttribArray(unlitProg.aColor)
        GLES20.glVertexAttribPointer(unlitProg.aColor, 4, GLES20.GL_FLOAT, false, UnlitMesh.STRIDE_BYTES, unlitBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, unlitVertCount)
    }

    private fun pushRoadQuad(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        x4: Float, y4: Float, z4: Float,
        r: Float, g: Float, b: Float
    ) {
        if (roadVertCount + 6 > maxRoadVerts) return
        pushRoadVert(x1, y1, z1, r, g, b)
        pushRoadVert(x2, y2, z2, r, g, b)
        pushRoadVert(x3, y3, z3, r, g, b)
        pushRoadVert(x1, y1, z1, r, g, b)
        pushRoadVert(x3, y3, z3, r, g, b)
        pushRoadVert(x4, y4, z4, r, g, b)
    }

    private fun pushRoadVert(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float) {
        val base = roadVertCount * LitMesh.STRIDE_FLOATS
        roadData[base] = x
        roadData[base + 1] = y
        roadData[base + 2] = z
        roadData[base + 3] = 0f
        roadData[base + 4] = 1f
        roadData[base + 5] = 0f
        roadData[base + 6] = r
        roadData[base + 7] = g
        roadData[base + 8] = b
        roadVertCount++
    }

    private fun pushUnlitQuad(
        x1: Float, y1: Float, z1: Float, r1: Float, g1: Float, b1: Float, a1: Float,
        x2: Float, y2: Float, z2: Float, r2: Float, g2: Float, b2: Float, a2: Float,
        x3: Float, y3: Float, z3: Float, r3: Float, g3: Float, b3: Float, a3: Float,
        x4: Float, y4: Float, z4: Float, r4: Float, g4: Float, b4: Float, a4: Float
    ) {
        if (unlitVertCount + 6 > maxUnlitVerts) return
        pushUnlitVert(x1, y1, z1, r1, g1, b1, a1)
        pushUnlitVert(x2, y2, z2, r2, g2, b2, a2)
        pushUnlitVert(x3, y3, z3, r3, g3, b3, a3)
        pushUnlitVert(x1, y1, z1, r1, g1, b1, a1)
        pushUnlitVert(x3, y3, z3, r3, g3, b3, a3)
        pushUnlitVert(x4, y4, z4, r4, g4, b4, a4)
    }

    private fun pushUnlitVert(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, a: Float) {
        val base = unlitVertCount * UnlitMesh.STRIDE_FLOATS
        unlitData[base] = x
        unlitData[base + 1] = y
        unlitData[base + 2] = z
        unlitData[base + 3] = r
        unlitData[base + 4] = g
        unlitData[base + 5] = b
        unlitData[base + 6] = a
        unlitVertCount++
    }
}
