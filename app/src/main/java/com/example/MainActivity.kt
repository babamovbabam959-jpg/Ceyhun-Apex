package com.example

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.ControlMode
import com.example.game.GamePreferences
import com.example.game.GameScreen
import com.example.game.GameSimulation
import com.example.game.SoundEngine
import com.example.gl.ApexGlRenderer
import com.example.ui.ApexGameOverlay
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity(), SensorEventListener {

    private lateinit var prefs: GamePreferences
    private lateinit var soundEngine: SoundEngine
    private lateinit var sim: GameSimulation
    private var glSurfaceView: GLSurfaceView? = null
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Hide system bars cleanly with swipe-to-reveal immersive mode for full-bleed 3D gameplay
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())

        prefs = GamePreferences(applicationContext)
        soundEngine = SoundEngine(applicationContext)
        sim = GameSimulation(prefs, soundEngine)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        setContent {
            MyApplicationTheme {
                val hud by sim.hudState.collectAsStateWithLifecycle()
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            GLSurfaceView(ctx).apply {
                                setEGLContextClientVersion(2)
                                preserveEGLContextOnPause = true
                                setRenderer(ApexGlRenderer(sim))
                                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                                glSurfaceView = this
                            }
                        }
                    )

                    ApexGameOverlay(
                        hud = hud,
                        sim = sim,
                        onExitApp = { finish() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        glSurfaceView?.onResume()
        soundEngine.start()
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
        if (sim.screen == GameScreen.PLAYING) {
            sim.pauseGame()
        }
        soundEngine.setEngineState(false, 0f, false, false)
        soundEngine.stop()
        glSurfaceView?.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        soundEngine.stop()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || sim.controlMode != ControlMode.TILT || sim.screen != GameScreen.PLAYING) {
            return
        }
        val dm = getSystemService(DisplayManager::class.java)
        val rotation = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        val rawX = event.values[0]
        val rawY = event.values[1]
        // Remap horizontal tilt relative to current display rotation
        val tilt = when (rotation) {
            Surface.ROTATION_90 -> rawY
            Surface.ROTATION_270 -> -rawY
            Surface.ROTATION_180 -> rawX
            else -> -rawX
        }
        // Deadzone + responsive curve
        val dead = 0.45f
        val norm = if (kotlin.math.abs(tilt) < dead) 0f else ((tilt - kotlin.math.sign(tilt) * dead) / 4.2f)
        sim.tiltSteerValue = norm.coerceIn(-1f, 1f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
