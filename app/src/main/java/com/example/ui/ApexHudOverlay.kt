package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.AVAILABLE_CARS
import com.example.game.AVAILABLE_PAINTS
import com.example.game.CameraMode
import com.example.game.ControlMode
import com.example.game.GameEventKind
import com.example.game.GameMode
import com.example.game.GameScreen
import com.example.game.GameSimulation
import com.example.game.HudSnapshot
import com.example.game.TrackBiome
import com.example.ui.theme.ApexCrimson
import com.example.ui.theme.AsphaltWhite
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.GlassDark
import com.example.ui.theme.GlassLight
import com.example.ui.theme.HudMuted
import com.example.ui.theme.HudOutline
import com.example.ui.theme.NitroCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.ShieldGreen
import com.example.ui.theme.SolarGold
import com.example.ui.theme.WarningAmber

@Composable
fun ApexGameOverlay(
    hud: HudSnapshot,
    sim: GameSimulation,
    onExitApp: () -> Unit
) {
    when (hud.screen) {
        GameScreen.TITLE -> TitleOverlay(hud = hud, sim = sim)
        GameScreen.GARAGE -> {
            BackHandler { sim.returnToTitle() }
            GarageOverlay(hud = hud, sim = sim)
        }
        GameScreen.PLAYING -> {
            BackHandler { sim.pauseGame() }
            PlayingHud(hud = hud, sim = sim)
        }
        GameScreen.PAUSED -> {
            BackHandler { sim.resumeGame() }
            PlayingHud(hud = hud, sim = sim, controlsInteractive = false)
            PauseModal(hud = hud, sim = sim)
        }
        GameScreen.GAME_OVER -> {
            BackHandler { sim.returnToTitle() }
            GameOverModal(hud = hud, sim = sim)
        }
    }
}

@Composable
private fun TitleOverlay(hud: HudSnapshot, sim: GameSimulation) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color(0x88091219),
                    0.32f to Color.Transparent,
                    0.60f to Color.Transparent,
                    1f to Color(0xD9091219)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Top header bar: Wordmark + Coins + Audio
        Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "APEX 3D",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontStyle = FontStyle.Italic,
                        fontSize = 32.sp,
                        letterSpacing = 2.5.sp
                    ),
                    color = AsphaltWhite
                )
                val best = if (hud.mode == GameMode.ENDLESS) hud.bestScoreEndless else hud.bestScoreTimeAttack
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = stringResource(R.string.label_best),
                        tint = SolarGold,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${stringResource(R.string.label_best)} $best",
                        style = MaterialTheme.typography.labelMedium,
                        color = SolarGold
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CoinPill(amount = hud.totalCoins)
                GlassIconButton(
                    icon = if (hud.audioEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = stringResource(R.string.hud_sound_toggle),
                    testTag = "title_sound_button",
                    onClick = { sim.toggleAudio() }
                )
            }
        }

        // Bottom control dock (tracks, mode, Play + Garage)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Track / Biome selector pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                TrackBiome.entries.forEach { biome ->
                    val selected = hud.biome == biome
                    val label = when (biome) {
                        TrackBiome.COASTAL -> stringResource(R.string.track_coastal)
                        TrackBiome.TOKYO -> stringResource(R.string.track_tokyo)
                        TrackBiome.ALPINE -> stringResource(R.string.track_alpine)
                    }
                    Surface(
                        onClick = { sim.setBiome(biome) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) biome.chipColor.copy(alpha = 0.28f) else GlassDark,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) biome.chipColor else HudOutline,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .testTag("track_chip_${biome.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .background(biome.chipColor, CircleShape)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = label.uppercase(),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                color = if (selected) AsphaltWhite else HudMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Mode toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GlassDark, RoundedCornerShape(14.dp))
                    .border(1.dp, HudOutline, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ModeSegment(
                    label = stringResource(R.string.mode_endless),
                    selected = hud.mode == GameMode.ENDLESS,
                    modifier = Modifier.weight(1f),
                    testTag = "mode_endless_button",
                    onClick = { sim.setMode(GameMode.ENDLESS) }
                )
                ModeSegment(
                    label = stringResource(R.string.mode_time_attack),
                    selected = hud.mode == GameMode.TIME_ATTACK,
                    modifier = Modifier.weight(1f),
                    testTag = "mode_time_attack_button",
                    onClick = { sim.setMode(GameMode.TIME_ATTACK) }
                )
            }

            // Primary Play + Garage buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { sim.openGarage() },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .height(58.dp)
                        .weight(0.42f)
                        .border(1.5.dp, NitroCyan.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                        .background(GlassDark, RoundedCornerShape(16.dp))
                        .testTag("garage_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DirectionsCar,
                        contentDescription = null,
                        tint = NitroCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.title_garage),
                        style = MaterialTheme.typography.labelLarge,
                        color = AsphaltWhite
                    )
                }

                Button(
                    onClick = { sim.startRace() },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ApexCrimson),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .height(58.dp)
                        .weight(0.58f)
                        .testTag("play_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = AsphaltWhite,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.title_play),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontStyle = FontStyle.Italic,
                            letterSpacing = 2.sp
                        ),
                        color = AsphaltWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun GarageOverlay(hud: HudSnapshot, sim: GameSimulation) {
    val car = AVAILABLE_CARS[hud.selectedCarIndex]
    val unlocked = hud.unlockedCarIds.contains(car.id)
    var browsingIndex by remember(hud.selectedCarIndex) { mutableStateOf(hud.selectedCarIndex) }
    val previewCar = AVAILABLE_CARS[browsingIndex]
    val isPreviewUnlocked = hud.unlockedCarIds.contains(previewCar.id)
    val isEquipped = browsingIndex == hud.selectedCarIndex && isPreviewUnlocked
    var notEnoughHint by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Transparent drag zone over upper 3D car viewport to orbit around car
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { _, dragAmount ->
                        sim.addGarageDrag(dragAmount)
                    }
                }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.garage_back),
                        testTag = "garage_back_button",
                        onClick = { sim.returnToTitle() }
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.garage_title),
                            style = MaterialTheme.typography.headlineMedium.copy(fontStyle = FontStyle.Italic),
                            color = AsphaltWhite
                        )
                        Text(
                            text = stringResource(R.string.garage_drag_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = HudMuted
                        )
                    }
                }
                CoinPill(amount = hud.totalCoins)
            }

            // Bottom Garage Sheet
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .align(Alignment.CenterHorizontally)
                    .background(GlassDark, RoundedCornerShape(22.dp))
                    .border(1.dp, HudOutline, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Car selector row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AVAILABLE_CARS.forEachIndexed { idx, spec ->
                        val active = idx == browsingIndex
                        val owned = hud.unlockedCarIds.contains(spec.id)
                        Surface(
                            onClick = {
                                browsingIndex = idx
                                notEnoughHint = false
                                if (owned) sim.selectOrBuyCar(idx)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) NitroCyan.copy(alpha = 0.22f) else GlassLight,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) NitroCyan else HudOutline,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .testTag("garage_car_$idx")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                if (!owned) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = SolarGold,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    text = spec.name.substringBefore(" "),
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                    color = if (active) AsphaltWhite else HudMuted,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Spec title + stats
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = previewCar.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic),
                            color = AsphaltWhite
                        )
                        if (!isPreviewUnlocked) {
                            Text(
                                text = "${previewCar.price} COINS",
                                style = MaterialTheme.typography.labelLarge,
                                color = SolarGold
                            )
                        } else if (unlocked) {
                            Text(
                                text = if (isEquipped) stringResource(R.string.garage_selected) else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = ShieldGreen
                            )
                        }
                    }
                    StatBar(stringResource(R.string.stat_speed), previewCar.speedStat, ApexCrimson)
                    StatBar(stringResource(R.string.stat_handling), previewCar.handlingStat, NitroCyan)
                    StatBar(stringResource(R.string.stat_nitro), previewCar.nitroStat, SolarGold)
                }

                // Paint Livery swatches
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.garage_paint),
                        style = MaterialTheme.typography.labelSmall,
                        color = HudMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        AVAILABLE_PAINTS.forEachIndexed { idx, paint ->
                            val selected = idx == hud.selectedPaintIndex
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { sim.selectPaint(idx) }
                                    .testTag("garage_paint_${paint.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(paint.composeColor, CircleShape)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) AsphaltWhite else HudOutline,
                                            shape = CircleShape
                                        )
                                )
                            }
                        }
                    }
                }

                if (notEnoughHint) {
                    Text(
                        text = stringResource(R.string.not_enough_coins),
                        style = MaterialTheme.typography.labelMedium,
                        color = WarningAmber,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Action button (Equip / Buy / Race)
                Button(
                    onClick = {
                        if (isEquipped) {
                            sim.startRace()
                        } else {
                            val ok = sim.selectOrBuyCar(browsingIndex)
                            notEnoughHint = !ok
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isEquipped) ApexCrimson else if (isPreviewUnlocked) NitroCyan else SolarGold
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("garage_action_button")
                ) {
                    val label = when {
                        isEquipped -> stringResource(R.string.title_play)
                        isPreviewUnlocked -> stringResource(R.string.garage_select)
                        else -> "${stringResource(R.string.garage_unlock)} (${previewCar.price})"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic),
                        color = if (isEquipped) AsphaltWhite else ObsidianVoid
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayingHud(
    hud: HudSnapshot,
    sim: GameSimulation,
    controlsInteractive: Boolean = true
) {
    var leftPressed by remember { mutableStateOf(false) }
    var rightPressed by remember { mutableStateOf(false) }
    var brakePressed by remember { mutableStateOf(false) }
    var nitroPressed by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // TOP LEFT: Score, Distance, Combo, Shields / Timer
        Column(
            modifier = Modifier.align(Alignment.TopStart),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GlassDark,
                    modifier = Modifier.border(1.dp, HudOutline, RoundedCornerShape(12.dp))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(
                            text = stringResource(R.string.hud_score),
                            style = MaterialTheme.typography.labelSmall,
                            color = HudMuted
                        )
                        Text(
                            text = hud.score.toString(),
                            style = MaterialTheme.typography.headlineMedium.copy(fontStyle = FontStyle.Italic),
                            color = AsphaltWhite
                        )
                    }
                }

                AnimatedVisibility(
                    visible = hud.combo > 1,
                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SolarGold
                    ) {
                        Text(
                            text = "x${hud.combo}",
                            style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic),
                            color = ObsidianVoid,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Distance & Shields/Timer row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = GlassDark,
                    modifier = Modifier.border(1.dp, HudOutline, RoundedCornerShape(10.dp))
                ) {
                    Text(
                        text = if (hud.mode == GameMode.TIME_ATTACK) {
                            "${hud.distanceMeters}/${hud.targetDistanceMeters}m"
                        } else {
                            "${hud.distanceMeters}m"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = NitroCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (hud.mode == GameMode.ENDLESS) {
                    Row(
                        modifier = Modifier
                            .background(GlassDark, RoundedCornerShape(10.dp))
                            .border(1.dp, HudOutline, RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        repeat(hud.maxShields) { i ->
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = if (i < hud.shields) ShieldGreen else Color(0x44FFFFFF),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    val lowTime = hud.timeRemaining < 10f
                    Row(
                        modifier = Modifier
                            .background(GlassDark, RoundedCornerShape(10.dp))
                            .border(1.dp, if (lowTime) ApexCrimson else HudOutline, RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = null,
                            tint = if (lowTime) ApexCrimson else SolarGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = String.format("%.1fs", hud.timeRemaining),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (lowTime) ApexCrimson else AsphaltWhite
                        )
                    }
                }
            }
        }

        // TOP RIGHT: Coins + Camera + Pause
        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CoinPill(amount = hud.runCoins)
            GlassIconButton(
                icon = Icons.Filled.Videocam,
                contentDescription = stringResource(R.string.hud_camera),
                testTag = "camera_button",
                onClick = { sim.cycleCameraMode() }
            )
            GlassIconButton(
                icon = Icons.Filled.Pause,
                contentDescription = stringResource(R.string.hud_pause),
                testTag = "pause_button",
                onClick = { sim.pauseGame() }
            )
        }

        // CENTER: Countdown or Floating Action Event Banner
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 72.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(
                visible = hud.countdownValue > 0,
                enter = scaleIn(spring(dampingRatio = Spring.DampingRatioLowBouncy)),
                exit = fadeOut()
            ) {
                Text(
                    text = hud.countdownValue.toString(),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 72.sp,
                        fontStyle = FontStyle.Italic
                    ),
                    color = SolarGold
                )
            }

            val ev = hud.activeEvent
            AnimatedVisibility(
                visible = ev != null && hud.countdownValue == 0,
                enter = slideInVertically { -it / 2 } + fadeIn(),
                exit = fadeOut()
            ) {
                if (ev != null) {
                    val accent = when (ev.kind) {
                        GameEventKind.NEAR_MISS -> SolarGold
                        GameEventKind.CHECKPOINT -> ShieldGreen
                        GameEventKind.BOOST -> NitroCyan
                        GameEventKind.HIT -> ApexCrimson
                        GameEventKind.NEW_BEST -> SolarGold
                    }
                    val title = when (ev.kind) {
                        GameEventKind.NEAR_MISS -> stringResource(R.string.event_near_miss)
                        GameEventKind.CHECKPOINT -> stringResource(R.string.event_checkpoint)
                        GameEventKind.BOOST -> stringResource(R.string.event_boost)
                        GameEventKind.HIT -> stringResource(R.string.event_hit)
                        GameEventKind.NEW_BEST -> stringResource(R.string.gameover_new_best)
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = GlassDark,
                        modifier = Modifier.border(1.5.dp, accent, RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge.copy(fontStyle = FontStyle.Italic),
                                color = accent
                            )
                            Text(
                                text = ev.valueText,
                                style = MaterialTheme.typography.titleMedium,
                                color = AsphaltWhite
                            )
                        }
                    }
                }
            }
        }

        // BOTTOM LEFT: Multi-touch Left/Right steer pads (or Tilt indicator)
        if (controlsInteractive) {
            if (hud.controlMode == ControlMode.BUTTONS) {
                Row(
                    modifier = Modifier.align(Alignment.BottomStart),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    HoldControlPad(
                        pressed = leftPressed,
                        accent = AsphaltWhite,
                        size = 74.dp,
                        testTag = "steer_left_button",
                        onPressChange = {
                            leftPressed = it
                            sim.steerLeftHeld = it
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.hud_left_steer),
                            tint = if (leftPressed) ObsidianVoid else AsphaltWhite,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    HoldControlPad(
                        pressed = rightPressed,
                        accent = AsphaltWhite,
                        size = 74.dp,
                        testTag = "steer_right_button",
                        onPressChange = {
                            rightPressed = it
                            sim.steerRightHeld = it
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.hud_right_steer),
                            tint = if (rightPressed) ObsidianVoid else AsphaltWhite,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GlassDark,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .border(1.dp, NitroCyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ScreenRotation,
                            contentDescription = null,
                            tint = NitroCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.hud_tilt_on).uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            color = AsphaltWhite
                        )
                    }
                }
            }

            // BOTTOM RIGHT: Speedometer arc + Nitro Gauge + BRAKE & NITRO pedals
            Column(
                modifier = Modifier.align(Alignment.BottomEnd),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpeedNitroGauge(
                    speedKmh = hud.speedKmh,
                    nitro = hud.nitro,
                    isBoosting = hud.isBoosting
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HoldControlPad(
                        pressed = brakePressed,
                        accent = ApexCrimson,
                        size = 62.dp,
                        testTag = "brake_button",
                        onPressChange = {
                            brakePressed = it
                            sim.brakeHeld = it
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.hud_brake),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (brakePressed) AsphaltWhite else ApexCrimson
                        )
                    }
                    HoldControlPad(
                        pressed = nitroPressed || hud.isBoosting,
                        accent = NitroCyan,
                        size = 76.dp,
                        testTag = "nitro_button",
                        onPressChange = {
                            nitroPressed = it
                            sim.nitroHeld = it
                        }
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = stringResource(R.string.hud_nitro),
                                tint = if (nitroPressed || hud.isBoosting) ObsidianVoid else NitroCyan,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = stringResource(R.string.hud_nitro),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (nitroPressed || hud.isBoosting) ObsidianVoid else NitroCyan
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedNitroGauge(
    speedKmh: Int,
    nitro: Float,
    isBoosting: Boolean
) {
    val animNitro by animateFloatAsState(
        targetValue = nitro.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "nitro_arc"
    )
    Box(
        modifier = Modifier
            .size(width = 112.dp, height = 74.dp)
            .background(GlassDark, RoundedCornerShape(16.dp))
            .border(
                width = if (isBoosting) 2.dp else 1.dp,
                color = if (isBoosting) NitroCyan else HudOutline,
                shape = RoundedCornerShape(16.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val arcW = size.width
            val arcH = size.height * 1.45f
            val topLeft = Offset(0f, 2f)
            // Nitro background track
            drawArc(
                color = Color(0x33FFFFFF),
                startAngle = 190f,
                sweepAngle = 160f,
                useCenter = false,
                topLeft = topLeft,
                size = Size(arcW, arcH),
                style = Stroke(width = 7f, cap = StrokeCap.Round)
            )
            // Nitro fill arc
            drawArc(
                color = if (isBoosting) SolarGold else NitroCyan,
                startAngle = 190f,
                sweepAngle = 160f * animNitro,
                useCenter = false,
                topLeft = topLeft,
                size = Size(arcW, arcH),
                style = Stroke(width = 7f, cap = StrokeCap.Round)
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Text(
                text = speedKmh.toString(),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontStyle = FontStyle.Italic,
                    fontSize = 26.sp
                ),
                color = if (isBoosting) NitroCyan else AsphaltWhite
            )
            Text(
                text = stringResource(R.string.hud_kmh),
                style = MaterialTheme.typography.labelSmall,
                color = HudMuted
            )
        }
    }
}

@Composable
private fun PauseModal(hud: HudSnapshot, sim: GameSimulation) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA6091219))
            .navigationBarsPadding()
            .statusBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .background(ObsidianVoid.copy(alpha = 0.94f), RoundedCornerShape(24.dp))
                .border(1.5.dp, HudOutline, RoundedCornerShape(24.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.pause_title),
                style = MaterialTheme.typography.headlineLarge.copy(fontStyle = FontStyle.Italic),
                color = AsphaltWhite
            )

            // Quick toggles: Controls & Audio & Camera
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { sim.toggleControlMode() },
                    shape = RoundedCornerShape(12.dp),
                    color = CarbonElevated,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .border(1.dp, HudOutline, RoundedCornerShape(12.dp))
                        .testTag("pause_controls_toggle")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (hud.controlMode == ControlMode.TILT) Icons.Filled.ScreenRotation else Icons.Filled.TouchApp,
                            contentDescription = null,
                            tint = NitroCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (hud.controlMode == ControlMode.TILT) stringResource(R.string.hud_tilt_on) else stringResource(R.string.hud_buttons_on),
                            style = MaterialTheme.typography.labelLarge,
                            color = AsphaltWhite
                        )
                    }
                }
                Surface(
                    onClick = { sim.toggleAudio() },
                    shape = RoundedCornerShape(12.dp),
                    color = CarbonElevated,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .border(1.dp, HudOutline, RoundedCornerShape(12.dp))
                        .testTag("pause_audio_toggle")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (hud.audioEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = null,
                            tint = if (hud.audioEnabled) ShieldGreen else HudMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (hud.audioEnabled) stringResource(R.string.gameover_on) else stringResource(R.string.gameover_off),
                            style = MaterialTheme.typography.labelLarge,
                            color = AsphaltWhite
                        )
                    }
                }
            }

            Button(
                onClick = { sim.resumeGame() },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ApexCrimson),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("resume_button")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = AsphaltWhite)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.pause_resume), style = MaterialTheme.typography.titleLarge, color = AsphaltWhite)
            }

            OutlinedButton(
                onClick = { sim.startRace() },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("restart_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = NitroCyan)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.pause_restart), style = MaterialTheme.typography.labelLarge, color = AsphaltWhite)
            }

            OutlinedButton(
                onClick = { sim.returnToTitle() },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("menu_button")
            ) {
                Text(stringResource(R.string.pause_menu), style = MaterialTheme.typography.labelLarge, color = HudMuted)
            }
        }
    }
}

@Composable
private fun GameOverModal(hud: HudSnapshot, sim: GameSimulation) {
    val best = if (hud.mode == GameMode.ENDLESS) hud.bestScoreEndless else hud.bestScoreTimeAttack
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB8091219))
            .navigationBarsPadding()
            .statusBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .background(ObsidianVoid.copy(alpha = 0.95f), RoundedCornerShape(24.dp))
                .border(
                    width = 2.dp,
                    color = if (hud.isFinishWin || hud.isNewBest) SolarGold else ApexCrimson,
                    shape = RoundedCornerShape(24.dp)
                )
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (hud.isFinishWin) stringResource(R.string.finish_title) else stringResource(R.string.gameover_title),
                style = MaterialTheme.typography.displayMedium.copy(fontStyle = FontStyle.Italic),
                color = if (hud.isFinishWin) SolarGold else ApexCrimson
            )

            if (hud.isNewBest) {
                Surface(shape = RoundedCornerShape(10.dp), color = SolarGold) {
                    Text(
                        text = stringResource(R.string.gameover_new_best),
                        style = MaterialTheme.typography.labelLarge,
                        color = ObsidianVoid,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CarbonElevated, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryRow(stringResource(R.string.hud_score), hud.score.toString(), AsphaltWhite)
                SummaryRow(stringResource(R.string.label_best), best.toString(), SolarGold)
                SummaryRow(stringResource(R.string.hud_dist), "${hud.distanceMeters}m", NitroCyan)
                SummaryRow(stringResource(R.string.gameover_near_misses), hud.nearMissCount.toString(), ShieldGreen)
                SummaryRow(stringResource(R.string.gameover_earned), "+${hud.runCoins}", SolarGold)
            }

            Button(
                onClick = { sim.startRace() },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ApexCrimson),
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("race_again_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = AsphaltWhite)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.gameover_race_again),
                    style = MaterialTheme.typography.titleLarge.copy(fontStyle = FontStyle.Italic),
                    color = AsphaltWhite
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { sim.openGarage() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("gameover_garage_button")
                ) {
                    Text(stringResource(R.string.title_garage), style = MaterialTheme.typography.labelLarge, color = NitroCyan)
                }
                OutlinedButton(
                    onClick = { sim.returnToTitle() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("gameover_menu_button")
                ) {
                    Text(stringResource(R.string.pause_menu), style = MaterialTheme.typography.labelLarge, color = HudMuted)
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, valueColor: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = HudMuted)
        Text(text = value, style = MaterialTheme.typography.titleLarge, color = valueColor)
    }
}

@Composable
private fun StatBar(label: String, fraction: Float, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = HudMuted,
            modifier = Modifier.width(72.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .background(Color(0x28FFFFFF), RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.05f, 1f))
                    .height(8.dp)
                    .background(color, RoundedCornerShape(4.dp))
            )
        }
    }
}

@Composable
private fun CoinPill(amount: Int) {
    Row(
        modifier = Modifier
            .background(GlassDark, RoundedCornerShape(16.dp))
            .border(1.dp, SolarGold.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Toll,
            contentDescription = stringResource(R.string.label_coins),
            tint = SolarGold,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = amount.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = AsphaltWhite
        )
    }
}

@Composable
private fun GlassIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = GlassDark,
        modifier = Modifier
            .size(48.dp)
            .border(1.dp, HudOutline, CircleShape)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = AsphaltWhite,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) NitroCyan else Color.Transparent,
        modifier = modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) ObsidianVoid else HudMuted,
                maxLines = 1
            )
        }
    }
}

/**
 * Multi-touch friendly hold button using raw pointer events so steering + nitro can be
 * pressed simultaneously with zero gesture-competition delay.
 */
@Composable
private fun HoldControlPad(
    pressed: Boolean,
    accent: Color,
    size: androidx.compose.ui.unit.Dp,
    testTag: String,
    onPressChange: (Boolean) -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (pressed) accent.copy(alpha = 0.92f) else GlassDark)
            .border(
                width = if (pressed) 2.5.dp else 1.5.dp,
                color = if (pressed) accent else accent.copy(alpha = 0.5f),
                shape = CircleShape
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyDown = event.changes.any { it.pressed }
                        onPressChange(anyDown)
                    }
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
