// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.ui.screens.recap

import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.AccountNameKey
import moe.rukamori.archivetune.constants.SpotifyAccountAvatarUrlKey
import moe.rukamori.archivetune.constants.SpotifyAccountNameKey
import moe.rukamori.archivetune.home.HomeViewModel
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.player.resolveCanvasArtworkForPlayback
import moe.rukamori.archivetune.ui.system.setStatusBarsHidden
import moe.rukamori.archivetune.utils.rememberPreference
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

@Composable
fun RecapRoute(
    navController: NavController,
    initialYear: Int?,
) {
    val homeViewModel: HomeViewModel = hiltViewModel()
    val ytmAvatarUrl by homeViewModel.accountImageUrl.collectAsStateWithLifecycle()
    val (spotifyAvatarUrl) = rememberPreference(SpotifyAccountAvatarUrlKey, "")
    val resolvedPhoto = ytmAvatarUrl?.takeIf { it.isNotBlank() } ?: spotifyAvatarUrl.takeIf { it.isNotBlank() }
    val (ytmAccountName) = rememberPreference(AccountNameKey, "")
    val (spotifyAccountName) = rememberPreference(SpotifyAccountNameKey, "")
    val accountName = ytmAccountName.takeIf { it.isNotBlank() } ?: spotifyAccountName
    val today = remember { LocalDate.now() }
    val targetYear = remember(initialYear, today) {
        initialYear?.takeIf { it > 0 } ?: today.year
    }

    RecapStoryLoader(
        targetYear = targetYear,
        originBounds = Rect.Zero,
        avatarBounds = Rect.Zero,
        accountName = accountName,
        resolvedPhoto = resolvedPhoto,
        showLoadingScrim = true,
        onClose = { navController.popBackStack() },
    )
}

@Composable
internal fun RecapStoryOverlay(
    targetYear: Int,
    originBounds: Rect,
    avatarBounds: Rect = Rect.Zero,
    accountName: String,
    accountImageUrl: String?,
    onClose: () -> Unit,
) {
    val (spotifyAvatarUrl) = rememberPreference(SpotifyAccountAvatarUrlKey, "")
    val resolvedPhoto = accountImageUrl?.takeIf { it.isNotBlank() } ?: spotifyAvatarUrl.takeIf { it.isNotBlank() }

    RecapStoryLoader(
        targetYear = targetYear,
        originBounds = originBounds,
        avatarBounds = avatarBounds,
        accountName = accountName,
        resolvedPhoto = resolvedPhoto,
        showLoadingScrim = false,
        onClose = onClose,
    )
}

@Composable
private fun RecapStoryLoader(
    targetYear: Int,
    originBounds: Rect,
    avatarBounds: Rect,
    accountName: String,
    resolvedPhoto: String?,
    showLoadingScrim: Boolean,
    onClose: () -> Unit,
) {
    val view = LocalView.current
    val window = remember(view) {
        generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
            ?.window
    }
    DisposableEffect(window) {
        if (window != null) {
            setStatusBarsHidden(window, true)
        }
        onDispose {
            if (window != null) {
                setStatusBarsHidden(window, false)
            }
        }
    }
    SideEffect {
        if (window != null) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.statusBars())
            }
        }
    }
    val db = LocalDatabase.current
    val today = remember { LocalDate.now() }
    val range = remember(targetYear) { StatsRange(StatsRange.Kind.Year, targetYear) }

    var stats by remember(targetYear) { mutableStateOf<ListeningStats?>(null) }
    var firstPlayDate by remember(targetYear) { mutableStateOf<LocalDate?>(null) }
    var allTimeMs by remember(targetYear) { mutableLongStateOf(0L) }
    var canvasUrls by remember(targetYear) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var genres by remember(targetYear) { mutableStateOf<List<GenreShare>>(emptyList()) }
    var coverPalettes by remember(targetYear) { mutableStateOf<Map<String, RecapPalette>>(emptyMap()) }
    val context = LocalContext.current
    val snippetScope = rememberCoroutineScope()
    val snippet = remember(targetYear) { RecapSnippetPlayer(context, snippetScope) }
    DisposableEffect(snippet) {
        onDispose { snippet.release() }
    }

    LaunchedEffect(db, range) {
        val loadedStats = RecapRepository.load(db, range)
        val firstDate = RecapRepository.firstPlayDate(db)
        val total = withContext(Dispatchers.IO) { db.listeningTotal(0L, Long.MAX_VALUE) }
        stats = loadedStats
        firstPlayDate = firstDate
        allTimeMs = total
    }

    LaunchedEffect(stats) {
        val loaded = stats ?: return@LaunchedEffect
        if (loaded.isEmpty) return@LaunchedEffect
        val prewarmIds = buildList {
            loaded.firstSong?.song?.id?.let(::add)
            loaded.backgroundRotationSongs().forEach { add(it.id) }
            loaded.topSongs.take(3).forEach { add(it.id) }
            loaded.topArtists.firstOrNull()?.topSong?.id?.let(::add)
            loaded.topAlbums.take(5).mapNotNull { it.previewSong?.id }.forEach(::add)
            loaded.repeat?.song?.id?.let(::add)
        }.distinct()
        snippet.prewarm(prewarmIds)
        val initialPrebufferIds = buildList {
            loaded.backgroundRotationSongFor(0)?.id?.let(::add)
            loaded.backgroundRotationSongFor(1)?.id?.let(::add)
            loaded.topArtists.firstOrNull()?.topSong?.id?.let(::add)
            loaded.topSongs.firstOrNull()?.id?.let(::add)
            loaded.firstSong?.song?.id?.let(::add)
            loaded.topSongs.take(3).forEach { add(it.id) }
            loaded.topAlbums.take(5).mapNotNull { it.previewSong?.id }.forEach(::add)
        }.distinct()
        snippet.prebuffer(initialPrebufferIds)

        launch(Dispatchers.IO) {
            val resolvedGenres = RecapGenres.shares(loaded.topArtists)
            if (resolvedGenres.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    genres = resolvedGenres
                }
            }
        }

        val paletteUrls = buildList {
            loaded.topSongs.take(3).mapNotNullTo(this) { it.thumbnailUrl }
            loaded.topAlbums.take(5).mapNotNullTo(this) { it.thumbnailUrl }
        }.distinct()
        paletteUrls.forEach { url ->
            launch(Dispatchers.IO) {
                val extracted = RecapPalettes.extract(context, url)
                withContext(Dispatchers.Main) {
                    coverPalettes = coverPalettes + (url to extracted)
                }
            }
        }

        val candidates = buildList {
            addAll(loaded.topSongs.take(3))
            loaded.topArtists.firstOrNull()?.topSong?.let { add(it) }
        }.distinctBy { it.id }
        if (candidates.isEmpty()) return@LaunchedEffect

        candidates.forEach { song ->
            launch(Dispatchers.IO) {
                val artwork = try {
                    resolveCanvasArtworkForPlayback(
                        mediaId = song.id,
                        songTitleRaw = song.title,
                        artistNameRaw = song.artistName,
                        storefront = "us",
                        requireVertical = false,
                        allowNetwork = true,
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
                val url = artwork?.preferredVerticalAnimationUrl ?: artwork?.preferredAnimationUrl
                if (!url.isNullOrBlank()) {
                    withContext(Dispatchers.Main) {
                        canvasUrls = canvasUrls + (song.id to url)
                    }
                }
            }
        }
    }

    val currentStats = stats
    if (currentStats == null) {
        if (showLoadingScrim) {
            Box(modifier = Modifier.fillMaxSize().background(StoryDark))
        }
        return
    }

    if (currentStats.isEmpty) {
        if (!showLoadingScrim) {
            LaunchedEffect(Unit) { onClose() }
            return
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(StoryDark)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                )
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.year_in_music_empty_title),
                    style = recapBold(28f),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.year_in_music_empty_subtitle, targetYear),
                    style = recapBold(16f).copy(color = Color.White.copy(alpha = 0.7f)),
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    val joinedDate = firstPlayDate ?: LocalDate.of(targetYear, 1, 1)
    val joinedText = remember(joinedDate) {
        joinedDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }
    val cardNumber = remember(targetYear) { "0000 0000 0000 $targetYear" }
    val yearProgress = remember(targetYear, today) {
        if (targetYear == today.year) {
            (today.dayOfYear * 100f / today.lengthOfYear()).roundToInt().coerceIn(1, 100)
        } else {
            100
        }
    }
    val storyData = remember(
        currentStats,
        yearProgress,
        accountName,
        resolvedPhoto,
        cardNumber,
        joinedText,
        joinedDate,
        allTimeMs,
        canvasUrls,
        genres,
        coverPalettes,
    ) {
        RecapStoryData(
            stats = currentStats,
            monthProgress = yearProgress,
            username = accountName,
            photo = resolvedPhoto,
            cardNumber = cardNumber,
            joinedText = joinedText,
            joinedDate = joinedDate,
            allTimeMs = allTimeMs.coerceAtLeast(currentStats.totalMs),
            canvasUrls = canvasUrls,
            genres = genres,
            coverPalettes = coverPalettes,
        )
    }
    val payload = remember(range) { recapBarcodePayload(range) }
    val caption = remember(payload, cardNumber) { recapBarcodeCaption(payload, cardNumber) }

    val density = LocalDensity.current
    val topInsetPx = WindowInsets.statusBars.getTop(density).toFloat()
    val anchors = remember(originBounds, avatarBounds, topInsetPx) {
        RecapAnchors(
            expandedCard = originBounds,
            avatarBounds = avatarBounds,
            topInset = topInsetPx,
        )
    }

    RecapStoryHost(
        data = storyData,
        anchors = anchors,
        payload = payload,
        caption = caption,
        snippet = snippet,
        onCovered = {},
        onReturned = {},
        onClosed = onClose,
    )
}
