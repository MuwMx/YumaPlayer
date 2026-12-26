/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings.account.header

import android.graphics.Bitmap
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.navigation.ContainerBoundsTransform
import re.muwmix.yuma.ui.navigation.LocalNavAnimatedContentScope
import re.muwmix.yuma.ui.navigation.LocalSharedTransitionScope
import re.muwmix.yuma.ui.navigation.UnclippedOverlayClip
import re.muwmix.yuma.ui.navigation.rememberContainerTargetScopedKey
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.utils.LocalPlayerIsExpanded

private object HeroHeaderDefaults {
    const val OverlayZIndex = 2f
    val ContentTopPadding = 40.dp
    val ContentBottomPadding = 20.dp
    val AvatarContainerSize = 140.dp
    val NameTopPadding = 0.dp
    val HandleTopPadding = 2.dp
    const val ActionCornerPercent = 50
    val ActionTopPadding = 12.dp
    val ActionHeight = 36.dp
    const val ActionPressedScale = 0.95f
    val ActionBorderWidth = 1.dp
    const val ActionBorderAlpha = 0.20f
    val ActionHorizontalPadding = 16.dp
    val ActionIconSpacing = 6.dp
    val ActionIconSize = 16.dp
}

@Composable
fun ProfileHeroHeader(
    avatarUrl: String?,
    displayName: String,
    handle: String?,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    isLoggedIn: Boolean = true,
    actionLabel: String? = null,
    isEffectActive: Boolean = true,
    isViewportVisible: Boolean = true,
    onAvatarPixelsReady: ((IntArray) -> Unit)? = null,
    onAccountActionClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPlayerExpanded = LocalPlayerIsExpanded.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isLifecycleResumed = event.targetState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val shouldPauseAnimation = !isEffectActive || !isLifecycleResumed || isPlayerExpanded || !isViewportVisible

    val sharedTransitionScope = LocalSharedTransitionScope.current
    val navAnimatedContentScope = LocalNavAnimatedContentScope.current
    val avatarKey = rememberContainerTargetScopedKey("account-avatar", "settings-account")
    val nameKey = rememberContainerTargetScopedKey("account-name", "settings-account")
    val handleKey = rememberContainerTargetScopedKey("account-handle", "settings-account")
    val avatarSharedModifier =
        if (sharedTransitionScope != null && navAnimatedContentScope != null) {
            with(sharedTransitionScope) {
                Modifier.sharedElement(
                    sharedContentState = rememberSharedContentState(key = avatarKey),
                    animatedVisibilityScope = navAnimatedContentScope,
                    boundsTransform = ContainerBoundsTransform,
                    zIndexInOverlay = HeroHeaderDefaults.OverlayZIndex,
                    clipInOverlayDuringTransition = UnclippedOverlayClip,
                )
            }
        } else {
            Modifier
        }
    val nameSharedModifier =
        if (sharedTransitionScope != null && navAnimatedContentScope != null) {
            with(sharedTransitionScope) {
                Modifier.sharedBounds(
                    sharedContentState = rememberSharedContentState(key = nameKey),
                    animatedVisibilityScope = navAnimatedContentScope,
                    boundsTransform = ContainerBoundsTransform,
                    zIndexInOverlay = HeroHeaderDefaults.OverlayZIndex,
                )
            }
        } else {
            Modifier
        }
    val handleSharedModifier =
        if (sharedTransitionScope != null && navAnimatedContentScope != null) {
            with(sharedTransitionScope) {
                Modifier.sharedBounds(
                    sharedContentState = rememberSharedContentState(key = handleKey),
                    animatedVisibilityScope = navAnimatedContentScope,
                    boundsTransform = ContainerBoundsTransform,
                    zIndexInOverlay = HeroHeaderDefaults.OverlayZIndex,
                )
            }
        } else {
            Modifier
        }

    val resolvedActionLabel = actionLabel ?: if (isLoggedIn) {
        stringResource(R.string.settings)
    } else {
        stringResource(R.string.login)
    }
    val actionIcon = if (isLoggedIn) R.drawable.settings else R.drawable.login

    var blurredAvatar by remember { mutableStateOf<Bitmap?>(null) }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        AvatarBackdropGlow(
            accentColor = accentColor,
            avatarBitmap = blurredAvatar,
            isPaused = shouldPauseAnimation,
            modifier = Modifier.fillMaxWidth()
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = HeroHeaderDefaults.ContentTopPadding, bottom = HeroHeaderDefaults.ContentBottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(HeroHeaderDefaults.AvatarContainerSize).then(avatarSharedModifier),
                contentAlignment = Alignment.Center
            ) {
                ActiveBackOrbitRing(isPaused = shouldPauseAnimation)

                ProfileHeroAvatar(
                    avatarUrl = avatarUrl,
                    onAvatarBlurred = { blurredAvatar = it },
                    onAvatarPixelsReady = onAvatarPixelsReady,
                )

                ActiveFrontOrbitRing(isPaused = shouldPauseAnimation)
            }

            Text(
                text = displayName.ifBlank { stringResource(R.string.account) },
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                fontFamily = LocalAccentFontFamily.current,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = HeroHeaderDefaults.NameTopPadding).then(nameSharedModifier)
            )

            if (!handle.isNullOrBlank()) {
                Text(
                    text = if (handle.startsWith("@")) handle else "@$handle",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = HeroHeaderDefaults.HandleTopPadding).then(handleSharedModifier)
                )
            }

            val tokens = LocalYumaDesignTokens.current
            if (tokens.pixelCornersEnabled) {
                val actionShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = 12f)
                Box(
                    modifier = Modifier
                        .padding(top = HeroHeaderDefaults.ActionTopPadding)
                        .height(HeroHeaderDefaults.ActionHeight)
                        .yumaClickable(pressedScale = HeroHeaderDefaults.ActionPressedScale, onClick = onAccountActionClick)
                        .yumaHardShadow(shape = actionShape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                        .yumaPixelSurface(
                            backgroundColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                            ),
                            borderWidth = tokens.borderWidthDp.dp,
                            cornerRadiusDp = 12f,
                            tokens = tokens,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = HeroHeaderDefaults.ActionHorizontalPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(HeroHeaderDefaults.ActionIconSpacing)
                    ) {
                        Icon(
                            painter = painterResource(actionIcon),
                            contentDescription = null,
                            modifier = Modifier.size(HeroHeaderDefaults.ActionIconSize),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = resolvedActionLabel,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(HeroHeaderDefaults.ActionCornerPercent),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(top = HeroHeaderDefaults.ActionTopPadding)
                        .height(HeroHeaderDefaults.ActionHeight)
                        .yumaClickable(pressedScale = HeroHeaderDefaults.ActionPressedScale, onClick = onAccountActionClick)
                        .border(
                            width = HeroHeaderDefaults.ActionBorderWidth,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = HeroHeaderDefaults.ActionBorderAlpha),
                            shape = RoundedCornerShape(HeroHeaderDefaults.ActionCornerPercent)
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = HeroHeaderDefaults.ActionHorizontalPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(HeroHeaderDefaults.ActionIconSpacing)
                    ) {
                        Icon(
                            painter = painterResource(actionIcon),
                            contentDescription = null,
                            modifier = Modifier.size(HeroHeaderDefaults.ActionIconSize),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = resolvedActionLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        }
    }
}
