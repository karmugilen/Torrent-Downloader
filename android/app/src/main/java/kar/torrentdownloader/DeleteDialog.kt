package kar.torrentdownloader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val DialogShape = RoundedCornerShape(28.dp)
private val DialogButtonShape = RoundedCornerShape(24.dp)

@Composable
fun DeleteDialog(
    title: String,
    onKeepFiles: () -> Unit,
    onEraseFiles: () -> Unit,
    onDismiss: () -> Unit,
) {
    val clipped = if (title.length > 80) title.take(80) + "…" else title
    ConfirmDeleteDialog(
        title = "Remove this download?",
        message = "“$clipped” leaves the library. Keep its files on this device, or delete them too.",
        eraseLabel = "Delete files",
        keepLabel = "Keep files",
        onEraseFiles = onEraseFiles,
        onKeepFiles = onKeepFiles,
        onDismiss = onDismiss,
    )
}

@Composable
fun BatchDeleteDialog(
    count: Int,
    onKeepFiles: () -> Unit,
    onEraseFiles: () -> Unit,
    onDismiss: () -> Unit,
) {
    val noun = if (count == 1) "download" else "downloads"
    ConfirmDeleteDialog(
        title = "Delete $count $noun?",
        message = if (count == 1) {
            "Remove this download from your list and keep its files, or erase the files from this device too."
        } else {
            "Remove these $count downloads from your list and keep their files, or erase the files from this device too."
        },
        eraseLabel = "Delete files",
        keepLabel = "Keep files",
        onEraseFiles = onEraseFiles,
        onKeepFiles = onKeepFiles,
        onDismiss = onDismiss,
    )
}

@Composable
fun ClearAllDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmDeleteDialog(
        title = "Delete downloaded files?",
        message = "Removes files Torrent Downloader saved in Downloads/TorrentDownloader. Library rows stay.",
        eraseLabel = "Delete files",
        keepLabel = null,
        onEraseFiles = onConfirm,
        onKeepFiles = null,
        onDismiss = onDismiss,
    )
}

@Composable
private fun ConfirmDeleteDialog(
    title: String,
    message: String,
    eraseLabel: String,
    keepLabel: String?,
    onEraseFiles: () -> Unit,
    onKeepFiles: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            shape = DialogShape,
            color = colors.surfaceContainerHigh,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(colors.errorContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = colors.onErrorContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(22.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onEraseFiles,
                        shape = DialogButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.errorContainer,
                            contentColor = colors.onErrorContainer,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .tvFocusRing(shape = DialogButtonShape),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(eraseLabel, fontWeight = FontWeight.SemiBold)
                    }
                    if (keepLabel != null && onKeepFiles != null) {
                        FilledTonalButton(
                            onClick = onKeepFiles,
                            shape = DialogButtonShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .tvFocusRing(shape = DialogButtonShape),
                        ) {
                            Text(keepLabel, fontWeight = FontWeight.Medium)
                        }
                    }
                    TextButton(
                        onClick = onDismiss,
                        shape = DialogButtonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .tvFocusRing(shape = DialogButtonShape),
                    ) {
                        Text("Cancel", color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
