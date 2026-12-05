package com.yuma.desktop.platform

import androidx.compose.ui.window.singleWindowApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import java.awt.*
import java.awt.event.*
import javax.swing.*

/**
 * Desktop System Tray with Media Keys Support
 * Provides minimize to tray, media key handling, context menu
 */
class DesktopSystemTray(
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main + Job()),
    private val onPlayPause: () -> Unit = {},
    private val onNext: () -> Unit = {},
    private val onPrevious: () -> Unit = {},
    private val onShowWindow: () -> Unit = {},
    private val onQuit: () -> Unit = {},
) {

    private var trayIcon: TrayIcon? = null
    private var mediaKeyListener: GlobalMediaKeyListener? = null

    init {
        if (SystemTray.isSupported()) {
            setupTray()
            setupMediaKeys()
        }
    }

    private fun setupTray() {
        val image = createTrayImage()
        val popup = createPopupMenu()

        trayIcon = TrayIcon(image, "Yuma Player", popup)
        trayIcon?.imageAutoSize = true
        trayIcon?.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount == 2) {
                    onShowWindow()
                }
            }
        })

        try {
            SystemTray.systemTray.add(trayIcon!!)
        } catch (e: AWTException) {
            e.printStackTrace()
        }
    }

    private fun createTrayImage(): Image {
        // Try to load from resources
        val iconUrl = this::class.java.getResource("/icon.png")
        return if (iconUrl != null) {
            Toolkit.getDefaultToolkit().getImage(iconUrl)
        } else {
            // Fallback: create a simple icon
            createDefaultIcon()
        }
    }

    private fun createDefaultIcon(): Image {
        val size = 16
        val image = java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val g2d = image.createGraphics()
        g2d.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
        g2d.color = Color(0x00, 0xE5, 0xFF)
        g2d.fillOval(2, 2, size - 4, size - 4)
        g2d.color = Color.WHITE
        g2d.drawString("♪", 3, 13)
        g2d.dispose()
        return image
    }

    private fun createPopupMenu(): PopupMenu {
        val popup = PopupMenu()

        val showItem = JMenuItem("Mostrar Yuma Player")
        showItem.addActionListener { onShowWindow() }
        popup.add(showItem)

        popup.addSeparator()

        val playPauseItem = JMenuItem("Play / Pausar")
        playPauseItem.addActionListener { onPlayPause() }
        popup.add(playPauseItem)

        val nextItem = JMenuItem("Próxima")
        nextItem.addActionListener { onNext() }
        popup.add(nextItem)

        val prevItem = JMenuItem("Anterior")
        prevItem.addActionListener { onPrevious() }
        popup.add(prevItem)

        popup.addSeparator()

        val quitItem = JMenuItem("Sair")
        quitItem.addActionListener { onQuit() }
        popup.add(quitItem)

        return popup
    }

    private fun setupMediaKeys() {
        // Use JIntellitype or JNA for global media keys
        // This is a simplified implementation using Swing's key bindings
        // For production, use JIntellitype (Windows) or JNA

        try {
            mediaKeyListener = GlobalMediaKeyListener()
            mediaKeyListener?.register()
        } catch (e: Exception) {
            // Media keys not available on this platform
        }
    }

    fun showNotification(title: String, message: String, type: TrayIcon.MessageType = TrayIcon.MessageType.INFO) {
        trayIcon?.displayMessage(title, message, type)
    }

    fun updateTooltip(text: String) {
        trayIcon?.toolTip = text
    }

    fun shutdown() {
        trayIcon?.let { SystemTray.systemTray.remove(it) }
        mediaKeyListener?.unregister()
        trayIcon = null
    }

    // Media key listener using JNA (simplified)
    private class GlobalMediaKeyListener {
        private var registered = false

        fun register() {
            // In production, use:
            // Windows: JIntellitype or JNA with RegisterHotKey
            // Linux: DBus MPRIS
            // macOS: NSEvent addGlobalMonitorForEventsMatchingMask
            registered = true
        }

        fun unregister() {
            registered = false
        }
    }
}

/**
 * Windows-specific media key handling using JNA
 */
class WindowsMediaKeys(
    private val onPlayPause: () -> Unit,
    private val onNext: () -> Unit,
    private val onPrevious: () -> Unit,
) {

    companion object {
        @JvmStatic
        fun isAvailable(): Boolean {
            return System.getProperty("os.name").lowercase().contains("windows")
        }
    }

    init {
        if (isAvailable()) {
            registerHotkeys()
        }
    }

    private fun registerHotkeys() {
        // VK_MEDIA_PLAY_PAUSE = 0xB3
        // VK_MEDIA_NEXT_TRACK = 0xB0
        // VK_MEDIA_PREV_TRACK = 0xB1

        // Use JNA to call RegisterHotKey
        // This requires jna-platform dependency
        try {
            val user32 = com.sun.jna.Native.load("user32", com.sun.jna.platform.win32.User32::class.java)
            val kernel32 = com.sun.jna.Native.load("kernel32", com.sun.jna.platform.win32.Kernel32::class.java)

            val hwnd = createMessageWindow()

            // Register hotkeys
            val MOD_NONE = 0x0000
            val VK_MEDIA_PLAY_PAUSE = 0xB3
            val VK_MEDIA_NEXT_TRACK = 0xB0
            val VK_MEDIA_PREV_TRACK = 0xB1

            user32.RegisterHotKey(hwnd, 1, MOD_NONE, VK_MEDIA_PLAY_PAUSE)
            user32.RegisterHotKey(hwnd, 2, MOD_NONE, VK_MEDIA_NEXT_TRACK)
            user32.RegisterHotKey(hwnd, 3, MOD_NONE, VK_MEDIA_PREV_TRACK)

            // Message loop
            val msg = com.sun.jna.platform.win32.WinUser.MSG.allocate()
            while (user32.GetMessage(msg, null, 0, 0)) {
                if (msg.message == com.sun.jna.platform.win32.WinUser.WM_HOTKEY) {
                    when (msg.wParam.intValue()) {
                        1 -> onPlayPause()
                        2 -> onNext()
                        3 -> onPrevious()
                    }
                }
                user32.TranslateMessage(msg)
                user32.DispatchMessage(msg)
            }
        } catch (e: Exception) {
            // JNA not available or failed
        }
    }

    private fun createMessageWindow(): com.sun.jna.platform.win32.WinDef.HWND {
        val user32 = com.sun.jna.Native.load("user32", com.sun.jna.platform.win32.User32::class.java)
        val className = "YumaMediaKeyWindow"

        val wc = com.sun.jna.platform.win32.WinUser.WNDCLASSEX()
        wc.cbSize = com.sun.jna.platform.win32.WinUser.WNDCLASSEX.size()
        wc.lpfnWndProc = object : com.sun.jna.platform.win32.WinUser.WNDPROC {
            override fun callback(hWnd: com.sun.jna.platform.win32.WinDef.HWND, uMsg: Int, wParam: com.sun.jna.platform.win32.WinDef.WPARAM, lParam: com.sun.jna.platform.win32.WinDef.LPARAM): com.sun.jna.platform.win32.WinDef.LRESULT {
                return user32.DefWindowProc(hWnd, uMsg, wParam, lParam)
            }
        }
        wc.hInstance = com.sun.jna.platform.win32.Kernel32.INSTANCE.GetModuleHandle(null)
        wc.lpszClassName = className

        user32.RegisterClassEx(wc)

        return user32.CreateWindowEx(
            0, className, "YumaMediaKeys",
            0, 0, 0, 0, 0,
            null, null, wc.hInstance, null
        )
    }
}