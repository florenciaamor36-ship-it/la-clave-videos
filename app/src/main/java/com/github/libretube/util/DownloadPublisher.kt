package com.github.libretube.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.github.libretube.enums.FileType
import java.io.File
import java.io.IOException
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Publishes completed offline files into Downloads/Clave Video for access outside the app. */
object DownloadPublisher {
    private const val FOLDER_NAME = "Clave Video"

    fun safeMp4Name(title: String): String {
        val base = title.replace(Regex("[\\/:*?\"<>|\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ").trim().trim('.')
            .take(120).ifBlank { "video" }
        return "$base.mp4"
    }

    suspend fun publish(context: Context, source: Path, fileName: String, type: FileType): Uri? =
        withContext(Dispatchers.IO) {
            val safeName = File(fileName).name.takeIf { it.isNotBlank() }
                ?: throw IOException("Invalid download filename")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                publishWithMediaStore(context, source.toFile(), safeName, type)
            } else {
                // Android 8/9 fallback: public Downloads isn't writable under scoped storage rules.
                val downloadRoot = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: throw IOException("App download storage is unavailable")
                val directory = File(downloadRoot, FOLDER_NAME)
                if (!directory.exists() && !directory.mkdirs()) {
                    throw IOException("Could not create download folder")
                }
                val destination = File(directory, safeName)
                source.toFile().inputStream().use { input ->
                    destination.outputStream().use { output -> input.copyTo(output) }
                }
                Uri.fromFile(destination)
            }
        }

    private fun publishWithMediaStore(
        context: Context,
        source: File,
        fileName: String,
        type: FileType
    ): Uri {
        val resolver = context.contentResolver
        val mimeType = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(fileName.substringAfterLast('.', "").lowercase())
            ?: when (type) {
                FileType.VIDEO -> "video/mp4"
                FileType.AUDIO -> "audio/mp4"
                FileType.SUBTITLE -> "text/vtt"
            }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER_NAME/"
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Could not create a file in Downloads")
        try {
            val output = resolver.openOutputStream(uri, "w")
                ?: throw IOException("Could not open the destination file")
            source.inputStream().use { input -> output.use { input.copyTo(it) } }
            val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            if (resolver.update(uri, ready, null, null) <= 0) {
                throw IOException("Could not finish publishing the download")
            }
            return uri
        } catch (error: Throwable) {
            resolver.delete(uri, null, null)
            throw error
        }
    }
}
