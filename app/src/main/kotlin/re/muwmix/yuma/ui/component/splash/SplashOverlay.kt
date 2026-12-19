/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.splash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import kotlin.random.Random
import kotlinx.coroutines.isActive
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.constants.SplashOverlayEnabledKey
import re.muwmix.yuma.constants.SplashShapePreference
import re.muwmix.yuma.constants.SplashShapePreferenceKey
import re.muwmix.yuma.utils.isInternetAvailable
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference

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
) {
    val splashOverlayEnabled by rememberPreference(SplashOverlayEnabledKey, defaultValue = true)
    if (splashOverlayEnabled) {
        val colorScheme = MaterialTheme.colorScheme
        val resolvedContentColor = remember(isDark, contentColor, colorScheme) {
            contentColor ?: if (isDark) Color.White else colorScheme.onSurface
        }
        val resolvedPrimaryColor = remember(isDark, primaryColor, colorScheme) {
            primaryColor ?: if (isDark) Color.White else colorScheme.primary
        }
        val vv = SplashSlots.vectorVersion
        val animationsDisabled = LocalAnimationsDisabled.current
        var showSplash by remember { mutableStateOf(!animationsDisabled) }
        val currentOnBurstStart by rememberUpdatedState(onBurstStart)
        val currentOnPrewarmStart by rememberUpdatedState(onPrewarmStart)
        val currentOnDismiss by rememberUpdatedState(onDismiss)
        var isInitialized by remember { mutableStateOf(false) }
        var canvasSize by remember { mutableStateOf(IntSize.Zero) }
        var burstTriggered by remember { mutableStateOf(false) }
        var prewarmTriggered by remember { mutableStateOf(false) }

        val density = LocalDensity.current.density
        val engine = remember { SplashEngine() }
        val renderer = remember { SplashRenderer() }
        var frameTick by remember { mutableLongStateOf(0L) }

        val context = LocalContext.current
        val isOffline = remember { !isInternetAvailable(context) }
        val splashShapePreference by rememberEnumPreference(
            SplashShapePreferenceKey,
            defaultValue = SplashShapePreference.LOGO,
        )
        val initialShape = remember(isOffline, splashShapePreference) {
            if (isOffline) {
                SplashSlots.SHAPE_CROSS
            } else {
                when (splashShapePreference) {
                    SplashShapePreference.LOGO -> SplashSlots.SHAPE_LOGO
                    SplashShapePreference.BOLT -> SplashSlots.SHAPE_BOLT
                    SplashShapePreference.RANDOM -> if (Random.nextBoolean()) SplashSlots.SHAPE_LOGO else SplashSlots.SHAPE_BOLT
                }
            }
        }

        LaunchedEffect(vv) {
            if (vv > 0 && isInitialized) engine.rebuildSlots()
        }

        LaunchedEffect(isReady, canvasSize) {
            if (isReady && engine.width > 0f && engine.height > 0f && !isInitialized) {
                engine.density = density
                engine.shape = initialShape
                engine.init(engine.width, engine.height, density)
                renderer.prewarm(
                    isDark = isDark,
                    contentColor = resolvedContentColor,
                    primaryColor = resolvedPrimaryColor,
                    isCross = initialShape == SplashSlots.SHAPE_CROSS,
                )
                isInitialized = true
            }
        }

        LaunchedEffect(showSplash, isReady) {
            if (!showSplash || !isReady) return@LaunchedEffect
            val animScale = try {
                android.provider.Settings.Global.getFloat(
                    context.contentResolver,
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                )
            } catch (_: Exception) {
                1f
            }
            if (animScale <= 0f) {
                showSplash = false
                currentOnPrewarmStart()
                currentOnBurstStart()
                currentOnDismiss()
                return@LaunchedEffect
            }
            while (isActive && !isInitialized) {
                withFrameNanos { }
            }
            repeat(2) { withFrameNanos { } }
            var lastTime = 0L
            while (isActive) {
                val now = withFrameNanos { it }
                if (lastTime == 0L) {
                    lastTime = now
                    continue
                }
                val dt = ((now - lastTime) / 1_000_000_000f).coerceIn(0f, 0.033f)
                lastTime = now

                engine.update(dt, now / 1_000_000)
                frameTick = now

                if (engine.currentPhase == SplashPhase.Ignite && !prewarmTriggered) {
                    prewarmTriggered = true
                    currentOnPrewarmStart()
                }

                val burstLimit = if (engine.isShort) SplashConfig.Timings.BURST_SHORT_MS else SplashConfig.Timings.BURST_FULL_MS
                if (engine.currentPhase == SplashPhase.Burst && !burstTriggered && engine.phaseElapsedMs >= burstLimit * SplashConfig.Reveal.START_FRACTION) {
                    if (!prewarmTriggered) {
                        prewarmTriggered = true
                        currentOnPrewarmStart()
                    }
                    burstTriggered = true
                    currentOnBurstStart()
                }

                if (engine.currentPhase == SplashPhase.Idle && engine.shockwave == null && showSplash) {
                    showSplash = false
                    currentOnDismiss()
                }
            }
        }

        AnimatedVisibility(
            visible = showSplash,
            enter = EnterTransition.None,
            exit = fadeOut(animationSpec = tween(durationMillis = SplashConfig.Reveal.FADE_MS)),
            modifier = modifier
                .fillMaxSize()
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { size ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        if (w > 0f && h > 0f && (engine.width != w || engine.height != h)) {
                            engine.width = w
                            engine.height = h
                            engine.density = density
                            if (isInitialized) {
                                engine.rebuildSlots()
                            } else {
                                canvasSize = size
                            }
                        }
                    }
                    .drawWithContent {
                        frameTick
                        if (!isInitialized) return@drawWithContent
                        with(renderer) {
                            render(
                                engine = engine,
                                isDark = isDark,
                                contentColor = resolvedContentColor,
                                primaryColor = resolvedPrimaryColor,
                            )
                        }
                    },
            )
        }
    }
}
