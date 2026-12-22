/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.splash

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.constants.SplashOverlayEnabledKey
import re.muwmix.yuma.constants.SplashParticleTierCeilingKey
import re.muwmix.yuma.constants.SplashParticleTierKey
import re.muwmix.yuma.constants.SplashShapePreference
import re.muwmix.yuma.constants.SplashShapePreferenceKey
import re.muwmix.yuma.utils.isInternetAvailable
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference

const val SplashRevealDurationMs: Int = 450
const val SplashRevealRiseDp: Float = 24f
private const val SplashUiRevealDelayMs: Long = 175L

private val CrossAccentColor = Color(255, 120, 110)
private val CrossCoreColor = Color(0xFFFFDEDB)

/**
 * Non-consuming tap observer: triggers particle ripples without intercepting UI clicks.
 */
fun Modifier.particleRipples(
    engine: ParticleEngine,
    strength: Float = 1f,
): Modifier = composed {
    val density = LocalDensity.current.density
    pointerInput(engine, density, strength) {
        awaitEachGesture {
            val down = awaitFirstDown(
                requireUnconsumed = false,
                pass = PointerEventPass.Initial,
            )
            engine.ripple(
                xDp = down.position.x / density,
                yDp = down.position.y / density,
                strength = strength,
            )
        }
    }
}

/**
 * Standalone drifting particle backdrop sharing the same engine architecture.
 */
@Composable
fun ParticleBackdrop(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    coreColor: Color = Color.White,
    engine: ParticleEngine = remember { ParticleEngine() },
    isVisible: Boolean = true,
    brightness: Float = 1f,
) {
    val animationsDisabled = LocalAnimationsDisabled.current
    val density = LocalDensity.current.density
    val currentVisible = rememberUpdatedState(isVisible)
    var frameTick by remember { mutableLongStateOf(0L) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(accentColor, coreColor) {
        engine.setColors(accentColor = accentColor, coreColor = coreColor, flashColor = coreColor)
    }

    LaunchedEffect(engine, brightness) {
        engine.setBackgroundBrightness(brightness)
    }

    LaunchedEffect(canvasSize, density) {
        if (canvasSize.width > 0 && canvasSize.height > 0) {
            engine.start(canvasSize.width / density, canvasSize.height / density)
        }
    }

    LaunchedEffect(engine, animationsDisabled) {
        if (animationsDisabled) {
            val size = if (canvasSize.width > 0 && canvasSize.height > 0) {
                canvasSize
            } else {
                snapshotFlow { canvasSize }.first { it.width > 0 && it.height > 0 }
            }
            engine.start(size.width / density, size.height / density)
            if (engine.globalOpacity <= 0f) {
                engine.globalOpacity = ParticleEngine.IDLE_OPACITY
            }
            engine.update(16f, System.nanoTime() / 1_000_000.0)
            frameTick++
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (isActive) {
            if (!currentVisible.value) {
                snapshotFlow { currentVisible.value }.first { it }
                lastNanos = 0L
                continue
            }
            val now = withFrameNanos { it }
            if (lastNanos == 0L) {
                lastNanos = now
                continue
            }
            val dtMs = ((now - lastNanos) / 1_000_000f).coerceIn(1f, 50f)
            lastNanos = now
            if (engine.update(dtMs, now / 1_000_000.0)) {
                frameTick = now
            }
        }
    }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.width > 0 && size.height > 0) {
                    canvasSize = size
                    engine.resize(size.width / density, size.height / density)
                }
            }
            .drawWithContent {
                frameTick
                if (engine.isStarted) {
                    engine.render(
                        canvas = drawContext.canvas.nativeCanvas,
                        density = density,
                        drawFlashOverlay = true,
                    )
                }
            },
    )
}

@Composable
fun SplashOverlay(
    modifier: Modifier = Modifier,
    isReady: Boolean = true,
    isDark: Boolean = true,
    contentColor: Color? = null,
    primaryColor: Color? = null,
    onBurstStart: () -> Unit = {},
    onPrewarmStart: () -> Unit = {},
    onDismiss: () -> Unit = {},
    shapeOverride: ParticleShape? = null,
    persistAsBackground: Boolean = false,
    externalEngine: ParticleEngine? = null,
    includeFloaters: Boolean = true,
    onFlashAlpha: ((Float) -> Unit)? = null,
    playIntro: Boolean = true,
    isBackgroundVisible: Boolean = true,
    backgroundBrightness: Float = 1f,
    replayTrigger: Int = 0,
) {
    val splashOverlayEnabled by rememberPreference(SplashOverlayEnabledKey, defaultValue = true)
    if (!splashOverlayEnabled && !persistAsBackground) return

    val colorScheme = MaterialTheme.colorScheme
    val resolvedCoreColor = remember(isDark, contentColor, colorScheme) {
        contentColor ?: if (isDark) Color.White else colorScheme.onSurface
    }
    val resolvedAccentColor = remember(primaryColor, colorScheme) {
        primaryColor ?: colorScheme.primary
    }
    val resolvedFlashColor = if (isDark) Color.White else resolvedAccentColor

    val animationsDisabled = LocalAnimationsDisabled.current
    var showSplash by remember { mutableStateOf(!animationsDisabled) }
    var introCompleted by remember { mutableStateOf(false) }

    val currentOnBurstStart by rememberUpdatedState(onBurstStart)
    val currentOnPrewarmStart by rememberUpdatedState(onPrewarmStart)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentBgVisible = rememberUpdatedState(isBackgroundVisible)

    val density = LocalDensity.current.density
    var savedTier by rememberEnumPreference(SplashParticleTierKey, defaultValue = ParticleTier.MEDIUM)
    var savedCeiling by rememberEnumPreference(SplashParticleTierCeilingKey, defaultValue = ParticleTier.HIGH)
    val engine = externalEngine ?: remember(onFlashAlpha) {
        ParticleEngine(
            initialTier = savedTier,
            savedCeiling = savedCeiling,
            onSaveTier = { tier, ceiling ->
                savedTier = tier
                if (ceiling != null) {
                    savedCeiling = ceiling
                }
            },
            includeFloaters = includeFloaters,
            onFlash = onFlashAlpha,
        )
    }
    var frameTick by remember { mutableLongStateOf(0L) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var startedIntro by remember { mutableStateOf(false) }
    var prewarmTriggered by remember { mutableStateOf(false) }
    var burstTriggered by remember { mutableStateOf(false) }
    val revealScope = rememberCoroutineScope()

    val context = LocalContext.current
    val isOffline = remember { !isInternetAvailable(context) }
    val splashShapePreference by rememberEnumPreference(
        SplashShapePreferenceKey,
        defaultValue = SplashShapePreference.LOGO,
    )
    val initialShape = remember(shapeOverride, isOffline, splashShapePreference) {
        shapeOverride ?: if (isOffline) {
            ParticleShape.CROSS
        } else {
            when (splashShapePreference) {
                SplashShapePreference.LOGO -> ParticleShape.LOGO
                SplashShapePreference.BOLT -> ParticleShape.BOLT
                SplashShapePreference.RING -> ParticleShape.RING
                SplashShapePreference.RANDOM -> when (Random.nextInt(3)) {
                    0 -> ParticleShape.LOGO
                    1 -> ParticleShape.BOLT
                    else -> ParticleShape.RING
                }
            }
        }
    }

    val isCrossShape = initialShape == ParticleShape.CROSS
    val effectiveAccentColor = if (isCrossShape) CrossAccentColor else resolvedAccentColor
    val effectiveCoreColor = if (isCrossShape && isDark) CrossCoreColor else resolvedCoreColor
    val effectiveFlashColor = if (isCrossShape) CrossAccentColor else resolvedFlashColor

    LaunchedEffect(effectiveAccentColor, effectiveCoreColor, effectiveFlashColor) {
        engine.setColors(
            accentColor = effectiveAccentColor,
            coreColor = effectiveCoreColor,
            flashColor = effectiveFlashColor,
        )
    }

    LaunchedEffect(engine, backgroundBrightness) {
        engine.setBackgroundBrightness(backgroundBrightness)
    }

    var lastHandledReplay by remember { mutableIntStateOf(replayTrigger) }
    LaunchedEffect(replayTrigger) {
        if (persistAsBackground && replayTrigger > lastHandledReplay && canvasSize != IntSize.Zero) {
            lastHandledReplay = replayTrigger
            engine.playShape(shape = initialShape, fadeOutOnTail = false)
        } else {
            lastHandledReplay = replayTrigger
        }
    }

    LaunchedEffect(showSplash, isReady, persistAsBackground, animationsDisabled) {
        if ((!showSplash && !persistAsBackground) || !isReady) return@LaunchedEffect
        val animScale = try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        } catch (_: Exception) {
            1f
        }
        if (animScale <= 0f || animationsDisabled) {
            if (!introCompleted) {
                showSplash = false
                introCompleted = true
                startedIntro = true
                if (!prewarmTriggered) {
                    prewarmTriggered = true
                    currentOnPrewarmStart()
                }
                if (!burstTriggered) {
                    burstTriggered = true
                    currentOnBurstStart()
                }
                currentOnDismiss()
            }
            if (!persistAsBackground) return@LaunchedEffect

            val size = if (canvasSize.width > 0 && canvasSize.height > 0) {
                canvasSize
            } else {
                snapshotFlow { canvasSize }.first { it.width > 0 && it.height > 0 }
            }
            engine.start(size.width / density, size.height / density)
            if (engine.globalOpacity <= 0f) {
                engine.globalOpacity = ParticleEngine.IDLE_OPACITY
            }
            engine.update(16f, System.nanoTime() / 1_000_000.0)
            frameTick++
            return@LaunchedEffect
        }

        while (isActive && (canvasSize.width <= 0 || canvasSize.height <= 0)) {
            withFrameNanos { }
        }
        engine.start(canvasSize.width / density, canvasSize.height / density)

        if (!startedIntro) {
            startedIntro = true
            if (!playIntro) {
                introCompleted = true
            } else {
                repeat(2) { withFrameNanos { } }
                val onBurst = {
                    if (!prewarmTriggered) {
                        prewarmTriggered = true
                        currentOnPrewarmStart()
                    }
                    if (!burstTriggered) {
                        burstTriggered = true
                        revealScope.launch {
                            delay(SplashUiRevealDelayMs)
                            currentOnBurstStart()
                        }
                    }
                }
                val onDone = {
                    introCompleted = true
                    if (!persistAsBackground) {
                        showSplash = false
                    }
                    currentOnDismiss()
                }
                engine.playShape(
                    shape = initialShape,
                    fadeOutOnTail = !persistAsBackground,
                    onBurst = onBurst,
                    onDone = onDone,
                )
            }
        }

        var lastNanos = 0L
        while (isActive && (persistAsBackground || !introCompleted)) {
            if (persistAsBackground && introCompleted && !currentBgVisible.value) {
                snapshotFlow { currentBgVisible.value }.first { it }
                lastNanos = 0L
                continue
            }
            val now = withFrameNanos { it }
            if (lastNanos == 0L) {
                lastNanos = now
                continue
            }
            val dtMs = ((now - lastNanos) / 1_000_000f).coerceIn(1f, 50f)
            lastNanos = now

            if (engine.update(dtMs, now / 1_000_000.0)) {
                frameTick = now
            }

            if (!prewarmTriggered && engine.isPrewarmReady) {
                prewarmTriggered = true
                currentOnPrewarmStart()
            }
        }
    }

    val canvasContent: @Composable () -> Unit = {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    if (size.width > 0 && size.height > 0) {
                        canvasSize = size
                        engine.resize(size.width / density, size.height / density)
                    }
                }
                .drawWithContent {
                    frameTick
                    if (!engine.isStarted) return@drawWithContent
                    engine.render(
                        canvas = drawContext.canvas.nativeCanvas,
                        density = density,
                        drawFlashOverlay = onFlashAlpha == null,
                    )
                },
        )
    }

    if (persistAsBackground) {
        Box(modifier = modifier.fillMaxSize()) {
            canvasContent()
        }
    } else {
        AnimatedVisibility(
            visible = showSplash,
            enter = EnterTransition.None,
            exit = fadeOut(animationSpec = tween(durationMillis = 120)),
            modifier = modifier.fillMaxSize(),
        ) {
            canvasContent()
        }
    }
}