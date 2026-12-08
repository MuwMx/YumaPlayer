package com.example.ipod // adapte au package de ton fork de Yuma

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

private object Ipod {
    val bodyTop = Color(0xFFF4F4F1)
    val bodyBottom = Color(0xFFD6D6D1)
    val bezel = Color(0xFF3A3A38)
    val lcd = Color(0xFFC8D3D6)
    val ink = Color(0xFF16252C)
    val wheel = Color(0xFFE9E9E5)
    val wheelEdge = Color(0xFFBDBDB7)
    val label = Color(0xFF7C7C77)
}

/** État du titre en cours, à remplir depuis le player de Yuma. */
data class NowPlaying(
    val title: String,
    val artist: String,
    val album: String,
    val positionMs: Long,
    val durationMs: Long,
    val isPlaying: Boolean,
)

/**
 * UI iPod Classic sans logique : tout est hissé (state hoisting).
 * Si [nowPlaying] != null, l'écran affiche "Lecture en cours", sinon la liste [items].
 */
@Composable
fun IpodClassic(
    screenTitle: String,
    items: List<String>,
    selectedIndex: Int,
    nowPlaying: NowPlaying?,
    onRotate: (steps: Int) -> Unit,
    onCenter: () -> Unit,
    onMenu: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .widthIn(max = 360.dp)
            .shadow(12.dp, RoundedCornerShape(28.dp))
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(Ipod.bodyTop, Ipod.bodyBottom)))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(10.dp))
                .background(Ipod.bezel)
                .padding(5.dp)
        ) {
            Lcd(screenTitle, items, selectedIndex, nowPlaying)
        }
        Spacer(Modifier.height(28.dp))
        ClickWheel(
            Modifier.fillMaxWidth(0.88f).aspectRatio(1f),
            onRotate, onCenter, onMenu, onPrev, onNext, onPlayPause,
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Lcd(title: String, items: List<String>, selected: Int, np: NowPlaying?) {
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(5.dp)).background(Ipod.lcd)) {
        Box(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xFFE3EBED), Color(0xFFAFBFC4))))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            if (np?.isPlaying == true) {
                Text("▶", Modifier.align(Alignment.CenterStart), color = Ipod.ink, fontSize = 11.sp)
            }
            Text(
                if (np != null) "Lecture en cours" else title,
                Modifier.fillMaxWidth(),
                color = Ipod.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = 1,
            )
        }
        if (np == null) MenuList(items, selected) else NowPlayingView(np)
    }
}

@Composable
private fun MenuList(items: List<String>, selected: Int) {
    val state = rememberLazyListState()
    LaunchedEffect(selected) { state.animateScrollToItem((selected - 2).coerceAtLeast(0)) }
    LazyColumn(state = state) {
        itemsIndexed(items) { i, label ->
            val on = i == selected
            Row(
                Modifier.fillMaxWidth().height(26.dp)
                    .background(if (on) Ipod.ink else Color.Transparent)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label, Modifier.weight(1f),
                    color = if (on) Ipod.lcd else Ipod.ink,
                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text("›", color = if (on) Ipod.lcd else Ipod.ink, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun NowPlayingView(np: NowPlaying) {
    val progress = if (np.durationMs > 0) (np.positionMs.toFloat() / np.durationMs).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text(np.title, color = Ipod.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(np.artist, color = Ipod.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(np.album, color = Ipod.ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().height(9.dp).border(1.dp, Ipod.ink)) {
            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Ipod.ink))
        }
        Spacer(Modifier.height(3.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(fmt(np.positionMs), color = Ipod.ink, fontSize = 11.sp)
            Spacer(Modifier.weight(1f))
            Text("-" + fmt((np.durationMs - np.positionMs).coerceAtLeast(0)), color = Ipod.ink, fontSize = 11.sp)
        }
    }
}

private fun fmt(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

private const val STEP_DEGREES = 22f

private fun angleDeg(p: Offset, c: Offset): Float =
    (atan2(p.y - c.y, p.x - c.x) * 180f / PI.toFloat())

/**
 * Click wheel : glisser en cercle = rotation (+1 = sens horaire),
 * toucher le haut / bas / gauche / droite = MENU / play-pause / précédent / suivant,
 * toucher le centre = valider.
 */
@Composable
fun ClickWheel(
    modifier: Modifier,
    onRotate: (Int) -> Unit,
    onCenter: () -> Unit,
    onMenu: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPlayPause: () -> Unit,
) {
    val rotate by rememberUpdatedState(onRotate)
    val center by rememberUpdatedState(onCenter)
    val menu by rememberUpdatedState(onMenu)
    val prev by rememberUpdatedState(onPrev)
    val next by rememberUpdatedState(onNext)
    val playPause by rememberUpdatedState(onPlayPause)
    val haptic = LocalHapticFeedback.current
    val centerRatio = 0.36f // rayon du bouton central / rayon de la roue

    Box(
        modifier
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(Ipod.wheel)
            .border(1.dp, Ipod.wheelEdge, CircleShape)
            .pointerInput(Unit) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val radius = size.width / 2f
                detectTapGestures { p ->
                    val dist = hypot(p.x - c.x, p.y - c.y)
                    if (dist < radius * centerRatio) { center(); return@detectTapGestures }
                    val a = angleDeg(p, c)
                    when {
                        a in -135f..-45f -> menu()
                        a in -45f..45f -> next()
                        a in 45f..135f -> playPause()
                        else -> prev()
                    }
                }
            }
            .pointerInput(Unit) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val radius = size.width / 2f
                var last = 0f
                var acc = 0f
                var active = false
                detectDragGestures(
                    onDragStart = { p ->
                        active = hypot(p.x - c.x, p.y - c.y) > radius * centerRatio
                        last = angleDeg(p, c); acc = 0f
                    },
                    onDrag = { change, _ ->
                        if (!active) return@detectDragGestures
                        val a = angleDeg(change.position, c)
                        var d = a - last
                        if (d > 180f) d -= 360f
                        if (d < -180f) d += 360f
                        last = a; acc += d
                        while (acc >= STEP_DEGREES) { acc -= STEP_DEGREES; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); rotate(1) }
                        while (acc <= -STEP_DEGREES) { acc += STEP_DEGREES; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); rotate(-1) }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        WheelLabel("MENU", Modifier.align(Alignment.TopCenter).padding(top = 18.dp))
        WheelLabel("▶❙❙", Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))
        WheelLabel("◀◀", Modifier.align(Alignment.CenterStart).padding(start = 18.dp))
        WheelLabel("▶▶", Modifier.align(Alignment.CenterEnd).padding(end = 18.dp))
        Box(
            Modifier.fillMaxSize(centerRatio)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFFFAFAF8), Color(0xFFDCDCD7))))
                .border(1.dp, Ipod.wheelEdge, CircleShape)
        )
    }
}

@Composable
private fun WheelLabel(text: String, modifier: Modifier) {
    Text(text, modifier, color = Ipod.label, fontSize = 12.sp, fontWeight = FontWeight.Bold)
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1E1E)
@Composable
private fun IpodPreview() {
    val items = listOf("Musique", "Artistes", "Albums", "Playlists", "Titres likés", "Réglages")
    var sel by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    IpodClassic(
        screenTitle = "iPod",
        items = items,
        selectedIndex = sel,
        nowPlaying = if (playing) NowPlaying("Titre démo", "Artiste", "Album", 62_000, 215_000, true) else null,
        onRotate = { sel = (sel + it).coerceIn(0, items.lastIndex) },
        onCenter = { playing = true },
        onMenu = { playing = false },
        onPrev = {}, onNext = {}, onPlayPause = {},
        modifier = Modifier.padding(16.dp),
    )
}
