// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generateStartupProfile() {
        val packageName = targetPackageName()

        rule.collect(
            packageName = packageName,
            includeInStartupProfile = true,
            maxIterations = 3,
            stableIterations = 2,
        ) {
            try {
                coldStart(packageName)
            } finally {
                pressHome()
            }
        }
    }

    @Test
    fun generateBaselineProfile() {
        val packageName = targetPackageName()

        rule.collect(
            packageName = packageName,
            includeInStartupProfile = false,
            maxIterations = 3,
            stableIterations = 2,
        ) {
            try {
                coldStart(packageName)
                dismissOptionalPermissionDialogs()
                scrollHomeFeed()
                openAndDismissPlayerIfPresent()
            } finally {
                pressHome()
            }
        }
    }

    private fun MacrobenchmarkScope.coldStart(packageName: String) {
        pressHome()
        killProcess()
        startActivityAndWait()
        device.wait(Until.hasObject(By.pkg(packageName).depth(0)), APP_START_TIMEOUT_MS)
        device.waitForIdle(UI_IDLE_TIMEOUT_MS)
    }

    private fun MacrobenchmarkScope.dismissOptionalPermissionDialogs() {
        val allowPattern = Pattern.compile(
            "Allow|While using the app|Разрешить|При использовании",
            Pattern.CASE_INSENSITIVE,
        )
        repeat(3) {
            val allowButton = device.wait(Until.findObject(By.text(allowPattern)), SHORT_WAIT_MS)
                ?: return@repeat
            allowButton.click()
            device.waitForIdle(UI_IDLE_TIMEOUT_MS)
        }
    }

    private fun MacrobenchmarkScope.scrollHomeFeed() {
        val width = device.displayWidth
        val height = device.displayHeight
        val centerX = width / 2

        // Swipe up twice to scroll down the home feed, then return near the top.
        repeat(2) {
            device.swipe(centerX, (height * 0.75).toInt(), centerX, (height * 0.25).toInt(), SWIPE_STEPS)
            device.waitForIdle(UI_IDLE_TIMEOUT_MS)
        }
        repeat(2) {
            device.swipe(centerX, (height * 0.30).toInt(), centerX, (height * 0.78).toInt(), SWIPE_STEPS)
            device.waitForIdle(UI_IDLE_TIMEOUT_MS)
        }
    }

    private fun MacrobenchmarkScope.openAndDismissPlayerIfPresent() {
        val width = device.displayWidth
        val height = device.displayHeight
        val centerX = width / 2

        // Attempt to open the mini-player by tapping above the bottom navigation area if present.
        val playPauseDesc = Pattern.compile("Play|Pause|Воспроизвести|Пауза", Pattern.CASE_INSENSITIVE)
        val miniPlayerAnchor = device.findObject(By.desc(playPauseDesc))
        if (miniPlayerAnchor != null) {
            val bounds = miniPlayerAnchor.visibleBounds
            // Tap slightly to the left of the play/pause button to expand the full player sheet.
            val tapX = (bounds.left - width * 0.25f).toInt().coerceAtLeast((width * 0.15f).toInt())
            device.click(tapX, bounds.centerY())
            device.waitForIdle(UI_IDLE_TIMEOUT_MS)

            // Swipe across the player surface lightly, then collapse back.
            device.swipe(centerX, (height * 0.25).toInt(), centerX, (height * 0.80).toInt(), SWIPE_STEPS)
            device.waitForIdle(UI_IDLE_TIMEOUT_MS)
        }
    }

    private fun targetPackageName(): String =
        InstrumentationRegistry.getArguments()
            .getString("targetAppId")
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_TARGET_APP_ID

    private companion object {
        const val DEFAULT_TARGET_APP_ID = "re.muwmix.yumaplayer"
        const val APP_START_TIMEOUT_MS = 10_000L
        const val UI_IDLE_TIMEOUT_MS = 3_000L
        const val SHORT_WAIT_MS = 1_500L
        const val SWIPE_STEPS = 20
    }
}
