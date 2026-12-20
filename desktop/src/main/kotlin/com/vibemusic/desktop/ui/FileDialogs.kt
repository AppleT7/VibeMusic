package com.vibemusic.desktop.ui

import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import java.io.File

fun chooseDirectoryDialog(): String? {
    val chooser = JFileChooser()
    chooser.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    chooser.dialogTitle = "Выберите папку с музыкой"
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        chooser.selectedFile?.absolutePath
    } else null
}

fun chooseFileDialog(title: String, extensions: List<String>): File? {
    val chooser = JFileChooser()
    chooser.dialogTitle = title
    chooser.fileSelectionMode = JFileChooser.FILES_ONLY
    if (extensions.isNotEmpty()) {
        chooser.fileFilter = FileNameExtensionFilter(extensions.joinToString(", ") { ".$it" }, *extensions.toTypedArray())
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

fun chooseAudioFilesDialog(): List<File> {
    val extensions = listOf("mp3", "wav", "flac", "m4a", "aac", "ogg", "opus", "webm", "wma", "aiff", "aif")
    val chooser = JFileChooser().apply {
        dialogTitle = "Импортировать аудиофайлы в VibeMusic"
        fileSelectionMode = JFileChooser.FILES_ONLY
        isMultiSelectionEnabled = true
        fileFilter = FileNameExtensionFilter(
            "Аудио (${extensions.joinToString(", ") { ".$it" }})",
            *extensions.toTypedArray()
        )
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        (chooser.selectedFiles?.toList().orEmpty().ifEmpty { listOfNotNull(chooser.selectedFile) })
            .filter { it.isFile && it.extension.lowercase() in extensions }
    } else emptyList()
}
