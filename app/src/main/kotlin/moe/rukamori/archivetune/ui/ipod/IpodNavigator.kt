package com.example.ipod // même package que IpodClassic.kt

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Un élément de menu : soit un sous-menu, soit un titre à jouer. */
sealed interface IpodNode { val label: String }

class IpodMenu(
    override val label: String,
    /** Appelé à l'ouverture du menu : branche-le sur la bibliothèque de Yuma. */
    val children: () -> List<IpodNode>,
) : IpodNode

class IpodTrack(override val label: String, val id: String) : IpodNode

private class Frame(val menu: IpodMenu) {
    val children: List<IpodNode> = menu.children()
    var index by mutableIntStateOf(0)
}

/**
 * Pile de menus façon iPod. Se branche directement sur IpodClassic :
 *
 *   val nav = remember { IpodNavigator(root) { id -> player.play(id) } }
 *   IpodClassic(
 *       screenTitle = nav.title, items = nav.labels, selectedIndex = nav.selectedIndex,
 *       nowPlaying = if (nav.showNowPlaying) playerState.toNowPlaying() else null,
 *       onRotate = nav::rotate, onCenter = nav::select, onMenu = { nav.back() },
 *       onPrev = player::previous, onNext = player::next, onPlayPause = player::togglePlay,
 *   )
 */
class IpodNavigator(
    root: IpodMenu,
    private val onPlayTrack: (trackId: String) -> Unit,
) {
    private val stack = mutableStateListOf(Frame(root))

    var showNowPlaying by mutableStateOf(false)
        private set

    private val current get() = stack.last()

    val title: String get() = current.menu.label
    val labels: List<String> get() = current.children.map { it.label }
    val selectedIndex: Int get() = current.index

    /** Molette : +1 vers le bas, -1 vers le haut, sans boucler. */
    fun rotate(steps: Int) {
        if (showNowPlaying) return // plus tard : volume
        val last = current.children.lastIndex
        if (last < 0) return
        current.index = (current.index + steps).coerceIn(0, last)
    }

    /** Bouton central. */
    fun select() {
        if (showNowPlaying) return
        when (val node = current.children.getOrNull(current.index) ?: return) {
            is IpodMenu -> stack.add(Frame(node))
            is IpodTrack -> {
                onPlayTrack(node.id)
                showNowPlaying = true
            }
        }
    }

    /** Bouton MENU. Retourne false si on est déjà à la racine. */
    fun back(): Boolean = when {
        showNowPlaying -> { showNowPlaying = false; true }
        stack.size > 1 -> { stack.removeAt(stack.lastIndex); true }
        else -> false
    }

    /** À appeler si le player démarre un titre sans passer par la roue (ex. notification). */
    fun openNowPlaying() { showNowPlaying = true }
}
