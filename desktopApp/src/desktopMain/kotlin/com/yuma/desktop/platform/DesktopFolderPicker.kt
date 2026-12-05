package com.yuma.desktop.platform

import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileSystemView

/**
 * Desktop Folder Picker using Swing JFileChooser
 */
class DesktopFolderPicker {

    fun pickFolder(title: String = "Escolher pasta", initialFolder: File? = null): File? {
        val chooser = JFileChooser()
        chooser.dialogTitle = title
        chooser.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        chooser.acceptAllFileFilterUsed = false

        initialFolder?.let { chooser.currentDirectory = it }

        // Add "Create New Folder" button
        chooser.setFileView(object : javax.swing.filechooser.FileView() {
            override fun isTraversable(f: File): Boolean = f.isDirectory
        })

        val result = chooser.showOpenDialog(null)
        return if (result == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile
        } else null
    }

    fun pickSaveFile(title: String = "Salvar arquivo", initialFolder: File? = null, defaultName: String = ""): File? {
        val chooser = JFileChooser()
        chooser.dialogTitle = title
        chooser.fileSelectionMode = JFileChooser.FILES_ONLY
        chooser.acceptAllFileFilterUsed = true

        initialFolder?.let { chooser.currentDirectory = it }
        if (defaultName.isNotBlank()) {
            chooser.selectedFile = File(initialFolder ?: File(System.getProperty("user.home")), defaultName)
        }

        val result = chooser.showSaveDialog(null)
        return if (result == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile
        } else null
    }
}

/**
 * Desktop file opener - opens files/folders in system default app
 */
object DesktopFileOpener {
    fun openFile(file: File): Boolean {
        return try {
            if (Desktop.isDesktopSupported()) {
                Desktop.desktop.open(file)
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun openFolder(folder: File): Boolean {
        return try {
            if (Desktop.isDesktopSupported()) {
                Desktop.desktop.open(folder)
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun openUrl(url: String): Boolean {
        return try {
            if (Desktop.isDesktopSupported() && Desktop.desktop.isSupported(Desktop.Action.BROWSE)) {
                Desktop.desktop.browse(java.net.URI(url))
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }
}