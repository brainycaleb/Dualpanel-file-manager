package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.FileCategory
import com.example.ui.theme.LocalPaneVaultColors

@Composable
fun iconForCategory(category: FileCategory): ImageVector = when (category) {
    FileCategory.FOLDER -> Icons.Rounded.Folder
    FileCategory.IMAGE -> Icons.Rounded.Image
    FileCategory.VIDEO -> Icons.Rounded.VideoFile
    FileCategory.AUDIO -> Icons.Rounded.AudioFile
    FileCategory.PDF -> Icons.Rounded.PictureAsPdf
    FileCategory.TEXT_CODE -> Icons.Rounded.Code
    FileCategory.ARCHIVE -> Icons.Rounded.FolderZip
    FileCategory.APK -> Icons.Rounded.Android
    FileCategory.BINARY -> Icons.Rounded.InsertDriveFile
}

@Composable
fun colorForCategory(category: FileCategory): Color {
    val ext = LocalPaneVaultColors.current
    return when (category) {
        FileCategory.FOLDER -> ext.folderColor
        FileCategory.IMAGE -> ext.imageColor
        FileCategory.VIDEO -> ext.videoColor
        FileCategory.AUDIO -> ext.audioColor
        FileCategory.PDF -> ext.pdfColor
        FileCategory.TEXT_CODE -> ext.codeColor
        FileCategory.ARCHIVE -> ext.archiveColor
        FileCategory.APK -> ext.codeColor
        FileCategory.BINARY -> ext.systemColor
    }
}
