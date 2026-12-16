/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.main

import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import re.muwmix.yuma.ui.system.SystemBarController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AppLanguageKey
import re.muwmix.yuma.constants.DisableScreenshotKey
import re.muwmix.yuma.constants.OnboardingCompletedKey
import re.muwmix.yuma.constants.SYSTEM_DEFAULT
import re.muwmix.yuma.constants.ScreenOrientation
import re.muwmix.yuma.constants.ScreenOrientationKey
import re.muwmix.yuma.ui.component.splash.SplashSlots
import re.muwmix.yuma.ui.component.splash.SplashVectorLoader
import re.muwmix.yuma.utils.PreferenceStore
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.setAppLocale
import java.util.Locale

fun setupMainActivity(
    activity: ComponentActivity,
    splashScreen: SplashScreen,
    isReady: () -> Boolean,
    isOnboardingCompleted: () -> Boolean?,
    onOnboardingCompleted: (Boolean) -> Unit,
) {
    splashScreen.setKeepOnScreenCondition {
        isOnboardingCompleted() == null || !isReady()
    }
    activity.lifecycleScope.launch {
        activity.dataStore.data
            .map { it[OnboardingCompletedKey] ?: false }
            .distinctUntilChanged()
            .collectLatest { completed ->
                onOnboardingCompleted(completed)
            }
    }
    activity.window.decorView.layoutDirection = View.LAYOUT_DIRECTION_LTR
    WindowCompat.setDecorFitsSystemWindows(activity.window, false)

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        val initialLocale =
            PreferenceStore
                .get(AppLanguageKey)
                ?.takeUnless { it == SYSTEM_DEFAULT }
                ?.let { Locale.forLanguageTag(it) }
                ?: Locale.getDefault()
        setAppLocale(activity, initialLocale)

        activity.lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                activity.dataStore.data.first()[AppLanguageKey]
            }.onSuccess { lang ->
                val targetLocale =
                    lang
                        ?.takeUnless { it == SYSTEM_DEFAULT }
                        ?.let { Locale.forLanguageTag(it) }
                        ?: Locale.getDefault()
                if (targetLocale != initialLocale) {
                    withContext(Dispatchers.Main) {
                        setAppLocale(activity, targetLocale)
                        activity.recreate()
                    }
                }
            }
        }
    }

    activity.lifecycleScope.launch(Dispatchers.IO) {
        activity.dataStore.data
            .map { it[DisableScreenshotKey] ?: false }
            .distinctUntilChanged()
            .collectLatest {
                withContext(Dispatchers.Main) {
                    if (it) {
                        activity.window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE,
                        )
                    } else {
                        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }
    }

    activity.lifecycleScope.launch(Dispatchers.IO) {
        activity.dataStore.data
            .map { it[ScreenOrientationKey] ?: ScreenOrientation.AUTO.name }
            .distinctUntilChanged()
            .collectLatest { orientation ->
                val targetOrientation =
                    when (orientation) {
                        ScreenOrientation.PORTRAIT.name -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        ScreenOrientation.LANDSCAPE.name -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                withContext(Dispatchers.Main) {
                    if (activity.requestedOrientation != targetOrientation) {
                        activity.requestedOrientation = targetOrientation
                    }
                }
            }
    }

    activity.lifecycleScope.launch(Dispatchers.Default) {
        val path = SplashVectorLoader.loadPath(activity, R.drawable.about_splash)
        withContext(Dispatchers.Main) {
            SplashSlots.customVectorPath = path
            SplashSlots.vectorVersion++
        }
    }
}

@Composable
fun VideoModeOrientationEffect(
    isVideoModeFullscreen: Boolean,
    systemBarController: SystemBarController?,
) {
    val context = LocalContext.current
    val activity = remember(context) {
        var ctx = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return@remember ctx
            ctx = ctx.baseContext
        }
        null
    } ?: return
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(isVideoModeFullscreen, activity, systemBarController, lifecycleOwner) {
        if (!isVideoModeFullscreen) {
            return@DisposableEffect onDispose {}
        }

        val previousOrientation = activity.requestedOrientation
        fun applyFullscreen() {
            if (activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            systemBarController?.setVideoBarsHidden(true)
        }

        fun restoreDefault() {
            if (activity.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
                activity.requestedOrientation = previousOrientation
            }
            systemBarController?.setVideoBarsHidden(false)
        }

        applyFullscreen()

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> restoreDefault()
                Lifecycle.Event.ON_START -> applyFullscreen()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            restoreDefault()
        }
    }
}
