package com.github.libretube.ui.dialogs

import android.app.Dialog
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.media3.common.util.UnstableApi
import com.github.libretube.R
import com.github.libretube.constants.IntentData
import com.github.libretube.db.DatabaseHolder
import com.github.libretube.enums.FileType
import com.github.libretube.extensions.toAndroidUri
import com.github.libretube.util.DownloadPublisher
import com.github.libretube.util.MediaExporter
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.loadingindicator.LoadingIndicator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

class DownloadExportDialog : DialogFragment() {
    @OptIn(UnstableApi::class)
    private suspend fun exportDownload(context: android.content.Context, videoId: String, onCompletion: (String) -> Unit, onError: (Throwable) -> Unit) {
        val download = DatabaseHolder.Database.downloadDao().getDownloadById(videoId)
            ?: throw IOException("Downloaded item could not be found")
        val video = download.downloadItems.firstOrNull { it.type == FileType.VIDEO }
        val audio = download.downloadItems.firstOrNull { it.type == FileType.AUDIO }
        if (audio == null && video == null) throw IOException("No audio or video file to export")

        when {
            audio != null && video != null -> {
                val outputName = DownloadPublisher.safeMp4Name(download.download.title)
                val tempFile = File.createTempFile("clave-export-", ".mp4", context.cacheDir)
                MediaExporter.muxMedia(
                    context,
                    audio.path.toAndroidUri(),
                    video.path.toAndroidUri(),
                    tempFile.path,
                    onCompletion = {
                        CoroutineScope(Dispatchers.IO).launch {
                            try {
                                DownloadPublisher.publish(
                                    context, tempFile.toPath(), outputName, FileType.VIDEO
                                )
                                onCompletion("Descargas/Clave Video/$outputName")
                            } catch (error: Throwable) {
                                onError(error)
                            } finally {
                                tempFile.delete()
                            }
                        }
                    },
                    onError = { error ->
                        tempFile.delete()
                        onError(error)
                    }
                )
            }
            video != null -> {
                val name = video.fileName
                DownloadPublisher.publish(context, video.path, name, FileType.VIDEO)
                onCompletion("Descargas/Clave Video/$name")
            }
            audio != null -> {
                val name = audio.fileName
                DownloadPublisher.publish(context, audio.path, name, FileType.AUDIO)
                onCompletion("Descargas/Clave Video/$name")
            }
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val videoId = requireArguments().getString(IntentData.videoId)
            ?: throw IllegalArgumentException("Missing video id")

        isCancelable = false
        val loadingIndicator = LoadingIndicator(requireContext())
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.exporting)
            .setView(loadingIndicator)
            .setPositiveButton(R.string.okay, null)
            .setCancelable(false)
            .show()
            .also { it.getButton(Dialog.BUTTON_POSITIVE)?.isGone = true }
        val hostActivity = requireActivity()

        val appContext = requireContext().applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                exportDownload(
                    appContext,
                    videoId,
                    onCompletion = { destination ->
                        hostActivity.runOnUiThread {
                            if (!dialog.isShowing || hostActivity.isFinishing) return@runOnUiThread
                            dialog.setTitle("Exportado a $destination")
                            loadingIndicator.isGone = true
                            dialog.getButton(Dialog.BUTTON_POSITIVE)?.isVisible = true
                        }
                    },
                    onError = { error -> showExportError(hostActivity, dialog, error) }
                )
            } catch (error: Throwable) {
                showExportError(hostActivity, dialog, error)
            }
        }
        return dialog
    }

    private fun showExportError(activity: android.app.Activity, dialog: Dialog, error: Throwable) {
        Log.e(TAG, "Could not export download", error)
        activity.runOnUiThread {
            if (dialog.isShowing) dialog.dismiss()
            android.widget.Toast.makeText(
                activity,
                error.localizedMessage ?: activity.getString(R.string.unknown_error),
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    private companion object {
        const val TAG = "DownloadExportDialog"
    }
}
