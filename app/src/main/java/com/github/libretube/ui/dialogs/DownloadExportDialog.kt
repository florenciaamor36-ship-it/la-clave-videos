package com.github.libretube.ui.dialogs

import android.app.Dialog
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.media3.common.util.UnstableApi
import com.github.libretube.R
import com.github.libretube.constants.IntentData
import com.github.libretube.db.DatabaseHolder
import com.github.libretube.enums.FileType
import com.github.libretube.extensions.toAndroidUri
import com.github.libretube.extensions.toastFromMainThread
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
    private suspend fun exportDownload(
        activity: android.app.Activity,
        videoId: String,
        outputUri: Uri,
        onCompletion: () -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val download = DatabaseHolder.Database.downloadDao().getDownloadById(videoId)
            ?: throw IOException("Downloaded item could not be found")
        val video = download.downloadItems.firstOrNull { it.type == FileType.VIDEO }
        val audio = download.downloadItems.firstOrNull { it.type == FileType.AUDIO }
        if (audio == null && video == null) throw IOException("No audio or video file to export")

        if (audio != null && video != null) {
            // Keep the picker URI open because some document providers expire it after a delay.
            val outputStream = activity.contentResolver.openOutputStream(outputUri)
                ?: throw IOException("Could not open the selected destination")
            val tempFile = File.createTempFile("mux", ".mp4", activity.cacheDir)
            try {
                MediaExporter.muxMedia(
                    activity,
                    audio.path.toAndroidUri(),
                    video.path.toAndroidUri(),
                    tempFile.path,
                    onCompletion = {
                        CoroutineScope(Dispatchers.IO).launch {
                            try {
                                val inputStream = activity.contentResolver.openInputStream(tempFile.toUri())
                                    ?: throw IOException("Could not read the exported file")
                                MediaExporter.copyFileContents(inputStream, outputStream)
                                onCompletion()
                            } catch (error: Throwable) {
                                runCatching { outputStream.close() }
                                onError(error)
                            } finally {
                                tempFile.delete()
                            }
                        }
                    },
                    onError = { error ->
                        runCatching { outputStream.close() }
                        tempFile.delete()
                        onError(error)
                    }
                )
            } catch (error: Throwable) {
                runCatching { outputStream.close() }
                tempFile.delete()
                throw error
            }
        } else {
            val item = video ?: audio ?: throw IOException("No file to export")
            MediaExporter.copyFileContents(activity, item.path.toAndroidUri(), outputUri)
            onCompletion()
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val videoId = requireArguments().getString(IntentData.videoId)
            ?: throw IllegalArgumentException("Missing video id")
        val outputUri = requireArguments().getString(IntentData.outputUri)?.toUri()
            ?: throw IllegalArgumentException("Missing export destination")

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
        CoroutineScope(Dispatchers.IO).launch {
            try {
                exportDownload(
                    hostActivity,
                    videoId,
                    outputUri,
                    onCompletion = {
                        hostActivity.runOnUiThread {
                            if (!dialog.isShowing || hostActivity.isFinishing) return@runOnUiThread
                            dialog.setTitle(R.string.exportsuccess)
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
            activity.toastFromMainThread(error.localizedMessage ?: getString(R.string.unknown_error))
        }
    }

    private companion object {
        const val TAG = "DownloadExportDialog"
    }
}
