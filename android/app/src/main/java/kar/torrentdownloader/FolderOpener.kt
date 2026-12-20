package kar.torrentdownloader

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast

private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
private const val DIRECTORY_MIME = "vnd.android.document/directory"

/** True when the download has a saved file whose folder can be shown. */
fun DownloadEntry.hasSavedFolder(): Boolean = downloadFolderUri() != null

/**
 * The download's own folder (Downloads/TorrentDownloader/<name>-<id>) as a document URI
 * the system Files app can open. Null for Direct Play and other downloads with no saved file.
 */
fun DownloadEntry.downloadFolderUri(): Uri? {
    val file = files.firstOrNull { it.index in selected && !it.uri.isNullOrBlank() } ?: return null
    // How many folders inside the torrent sit between its root folder and the file.
    val innerDirs = file.path.split('/').count { it.isNotEmpty() }.coerceAtLeast(1) - 1
    val rel = file.relativePath
    if (!rel.isNullOrBlank()) {
        // MediaStore save: relativePath = Download/TorrentDownloader/<group>/<inner dirs>/
        val parts = rel.split('/').filter { it.isNotEmpty() }
        val folder = parts.dropLast(innerDirs).takeIf { it.isNotEmpty() } ?: return null
        return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, "primary:" + folder.joinToString("/"))
    }
    // Chosen-folder save: the file is a tree document; drop the file name and inner folders.
    val uri = runCatching { Uri.parse(file.uri) }.getOrNull() ?: return null
    val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
    val colon = docId.indexOf(':')
    if (colon < 0) return null
    val segments = docId.substring(colon + 1).split('/').filter { it.isNotEmpty() }
    val folder = segments.dropLast(innerDirs + 1).takeIf { it.isNotEmpty() } ?: return null
    return DocumentsContract.buildDocumentUri(uri.authority, docId.substring(0, colon + 1) + folder.joinToString("/"))
}

/** Opens the download's folder in the Files app; falls back to the system Downloads screen. */
fun openDownloadFolder(context: Context, entry: DownloadEntry) {
    val folder = entry.downloadFolderUri()
    if (folder != null) {
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(folder, DIRECTORY_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(view)
            return
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
    try {
        context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Toast.makeText(context, "Look in Downloads › TorrentDownloader", Toast.LENGTH_LONG).show()
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No file manager found. Files are in ${entry.destination}", Toast.LENGTH_LONG).show()
    }
}
