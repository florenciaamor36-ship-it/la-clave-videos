package com.github.libretube.ui.dialogs

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import android.text.format.Formatter
import android.util.Log
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.lifecycleScope
import com.github.libretube.R
import com.github.libretube.api.MediaServiceRepository
import com.github.libretube.api.obj.PipedStream
import com.github.libretube.api.obj.Streams
import com.github.libretube.api.obj.Subtitle
import com.github.libretube.constants.IntentData
import com.github.libretube.databinding.DialogDownloadBinding
import com.github.libretube.db.DatabaseHolder
import com.github.libretube.extensions.TAG
import com.github.libretube.extensions.getWhileDigit
import com.github.libretube.extensions.toastFromMainDispatcher
import com.github.libretube.helpers.DownloadHelper
import com.github.libretube.helpers.DownloadStreamProfiles
import com.github.libretube.helpers.PlayerHelper
import com.github.libretube.helpers.PreferenceHelper
import com.github.libretube.parcelable.DownloadData
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DownloadDialog : DialogFragment() {
    private lateinit var videoId: String
    private var onDownloadConfirm = {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        videoId = arguments?.getString(IntentData.videoId)!!
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val binding = DialogDownloadBinding.inflate(layoutInflater)

        fetchAvailableSources(binding)
        showVideoAlreadyDownloadedWarning(binding)

        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.download)
            .setView(binding.root)
            .setPositiveButton(R.string.download, null)
            .setNegativeButton(R.string.cancel, null)
            .show()
            .apply {
                getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                    onDownloadConfirm.invoke()
                }
            }
    }

    private fun showVideoAlreadyDownloadedWarning(binding: DialogDownloadBinding) {
        lifecycleScope.launch {
            val alreadyDownloaded = withContext(Dispatchers.IO) {
                DatabaseHolder.Database.downloadDao().getDownloadById(videoId)
            } != null

            binding.alreadyDownloadedCard.isVisible = alreadyDownloaded
        }
    }

    private fun fetchAvailableSources(binding: DialogDownloadBinding) {
        lifecycleScope.launch {
            val response = try {
                withContext(Dispatchers.IO) {
                    MediaServiceRepository.instance.getStreams(videoId)
                }
            } catch (e: Exception) {
                Log.e(TAG(), e.stackTraceToString())
                context?.toastFromMainDispatcher(e.localizedMessage.orEmpty())
                return@launch
            }
            initDownloadOptions(binding, response)
        }
    }

    private fun initDownloadOptions(binding: DialogDownloadBinding, streams: Streams) {
        binding.videoTitle.text = streams.title

        val preferredAudioLanguage = getSel(AUDIO_DOWNLOAD_LANGUAGE)
        val audioStreams = streams.audioStreams
            .filter { !it.url.isNullOrBlank() && !it.format.isNullOrBlank() }
            .sortedWith(
                compareBy<PipedStream> {
                    PlayerHelper.getFullAudioRoleFlags(0, it.audioTrackType.orEmpty())
                }.thenByDescending {
                    it.quality.getWhileDigit() ?: it.bitrate ?: 0
                }.thenByDescending { it.bitrate ?: 0 }
            )

        // These are actual source formats, capped at four choices. A video option is
        // offered only when a separate audio track is available to pair with it.
        val videoProfiles = if (audioStreams.isEmpty()) {
            emptyList()
        } else {
            DownloadStreamProfiles.videoWithAudioOptions(streams.videoStreams)
        }
        val audioOnlyProfiles = DownloadStreamProfiles.audioOnlyOptions(
            audioStreams,
            preferredAudioLanguage
        )
        val subtitles = streams.subtitles
            .filter { !it.url.isNullOrBlank() && !it.name.isNullOrBlank() }
            .sortedBy { it.name }

        binding.videoSpinner.items = if (videoProfiles.isEmpty()) {
            listOf(getString(R.string.download_video_audio_unavailable))
        } else {
            listOf(getString(R.string.download_no_selection)) + videoProfiles.map { video ->
                val pairedAudio = DownloadStreamProfiles.defaultAudioForVideo(
                    audioStreams,
                    preferredAudioLanguage
                )
                val videoAndAudioSize = pairedAudio?.let { audio ->
                    if (video.contentLength > 0 && audio.contentLength > 0) {
                        Formatter.formatShortFileSize(
                            requireContext(),
                            video.contentLength + audio.contentLength
                        )
                    } else {
                        video.contentLength.takeIf { it > 0 }?.let {
                            Formatter.formatShortFileSize(requireContext(), it)
                        }
                    }
                }
                getString(
                    R.string.download_video_audio_option,
                    listOfNotNull(video.quality, video.codec)
                        .filter { it.isNotBlank() }
                        .joinToString(" "),
                    pairedAudio?.let { listOfNotNull(it.quality, it.format).joinToString(" ") }
                        ?: getString(R.string.unknown),
                    videoAndAudioSize ?: getString(R.string.unknown)
                )
            }
        }
        binding.videoSpinner.isEnabled = videoProfiles.isNotEmpty()

        binding.audioSpinner.items = if (audioOnlyProfiles.isEmpty()) {
            listOf(getString(R.string.download_audio_unavailable))
        } else {
            listOf(getString(R.string.download_no_selection)) + audioOnlyProfiles.map { audio ->
                val size = audio.contentLength.takeIf { it > 0 }
                    ?.let { Formatter.formatShortFileSize(requireContext(), it) }
                    ?: getString(R.string.unknown)
                getString(
                    R.string.download_audio_option,
                    listOfNotNull(audio.quality, audio.format).joinToString(" "),
                    audio.audioTrackLocale.orEmpty(),
                    size
                )
            }
        }
        binding.audioSpinner.isEnabled = audioOnlyProfiles.isNotEmpty()

        binding.subtitleSpinner.items = listOf(getString(R.string.download_no_selection)) +
            subtitles.map { it.name.orEmpty() }
        if (subtitles.isEmpty()) binding.subtitleSpinner.isGone = true

        // The choices are alternatives: a video profile always gets its matching
        // audio track automatically; a separate audio-only choice clears the video.
        binding.videoSpinner.setOnSelectionChangeListener { position ->
            if (position > 0) binding.audioSpinner.selectedItemPosition = 0
        }
        binding.audioSpinner.setOnSelectionChangeListener { position ->
            if (position > 0) binding.videoSpinner.selectedItemPosition = 0
        }

        restorePreviousSelections(binding, videoProfiles, audioOnlyProfiles, subtitles)

        onDownloadConfirm = onDownloadConfirm@{
            val videoPosition = (binding.videoSpinner.selectedItemPosition - 1)
                .takeIf { it >= 0 && videoProfiles.isNotEmpty() }
            val audioPosition = (binding.audioSpinner.selectedItemPosition - 1)
                .takeIf { it >= 0 && audioOnlyProfiles.isNotEmpty() }
            val subtitlePosition = binding.subtitleSpinner.selectedItemPosition - 1

            if (videoPosition == null && audioPosition == null && subtitlePosition < 0) {
                Toast.makeText(context, R.string.nothing_selected, Toast.LENGTH_SHORT).show()
                return@onDownloadConfirm
            }

            val videoStream = videoPosition?.let(videoProfiles::getOrNull)
            val audioStream = if (videoStream != null) {
                DownloadStreamProfiles.defaultAudioForVideo(audioStreams, preferredAudioLanguage)
            } else {
                audioPosition?.let(audioOnlyProfiles::getOrNull)
            }
            val subtitle = subtitles.getOrNull(subtitlePosition)

            // Never enqueue a video-only stream by itself. Its paired audio is
            // selected here and the existing export flow muxes both into one file.
            if (videoStream != null && audioStream == null) {
                Toast.makeText(context, R.string.download_video_audio_unavailable, Toast.LENGTH_SHORT).show()
                return@onDownloadConfirm
            }

            saveSelections(videoStream, audioStream, subtitle)

            val downloadData = DownloadData(
                videoId = videoId,
                videoFormat = videoStream?.format,
                videoQuality = videoStream?.quality,
                audioFormat = audioStream?.format,
                audioQuality = audioStream?.quality,
                audioLanguage = audioStream?.audioTrackLocale,
                subtitleCode = subtitle?.code
            )
            DownloadHelper.startDownloadService(requireContext(), downloadData)

            dismiss()
        }
    }

    /** Save the selected profile and its automatically paired audio track. */
    private fun saveSelections(
        videoStream: PipedStream?,
        audioStream: PipedStream?,
        subtitle: Subtitle?
    ) {
        PreferenceHelper.putString(SUBTITLE_LANGUAGE, subtitle?.code.orEmpty())
        PreferenceHelper.putString(VIDEO_DOWNLOAD_FORMAT, videoStream?.format.orEmpty())
        PreferenceHelper.putString(VIDEO_DOWNLOAD_QUALITY, videoStream?.quality.orEmpty())
        PreferenceHelper.putString(AUDIO_DOWNLOAD_FORMAT, audioStream?.format.orEmpty())
        PreferenceHelper.putString(AUDIO_DOWNLOAD_QUALITY, audioStream?.quality.orEmpty())
        PreferenceHelper.putString(AUDIO_DOWNLOAD_LANGUAGE, audioStream?.audioTrackLocale.orEmpty())
    }

    private fun getSel(key: String) = PreferenceHelper.getString(key, "")

    private fun restorePreviousSelections(
        binding: DialogDownloadBinding,
        videoProfiles: List<PipedStream>,
        audioOnlyProfiles: List<PipedStream>,
        subtitles: List<Subtitle>
    ) {
        val previousVideo = getStreamSelection(
            videoProfiles,
            getSel(VIDEO_DOWNLOAD_QUALITY),
            getSel(VIDEO_DOWNLOAD_FORMAT)
        )
        if (previousVideo != null) {
            binding.videoSpinner.selectedItemPosition = previousVideo + 1
            binding.audioSpinner.selectedItemPosition = 0
        } else {
            val previousAudio = getStreamSelection(
                audioOnlyProfiles,
                getSel(AUDIO_DOWNLOAD_QUALITY),
                getSel(AUDIO_DOWNLOAD_FORMAT)
            )
            if (previousAudio != null) {
                binding.audioSpinner.selectedItemPosition = previousAudio + 1
            } else {
                // First-use default: 144p video+paired audio, or the lowest real
                // video resolution available. Audio-only also starts at its lowest
                // real quality; no quality is fabricated when the source lacks it.
                val defaultVideo = DownloadStreamProfiles.defaultVideoProfileIndex(videoProfiles)
                if (defaultVideo != null) {
                    binding.videoSpinner.selectedItemPosition = defaultVideo + 1
                } else {
                    DownloadStreamProfiles.defaultAudioOnlyProfileIndex(audioOnlyProfiles)?.let {
                        binding.audioSpinner.selectedItemPosition = it + 1
                    }
                }
            }
        }

        subtitles.indexOfFirst { it.code == getSel(SUBTITLE_LANGUAGE) }
            .takeIf { it != -1 }
            ?.let { binding.subtitleSpinner.selectedItemPosition = it + 1 }
    }

    private fun getStreamSelection(
        streams: List<PipedStream>,
        quality: String,
        format: String
    ): Int? {
        if (quality.isBlank()) return null

        streams.forEachIndexed { index, pipedStream ->
            if (quality == pipedStream.quality && format == pipedStream.format) return index
        }

        streams.forEachIndexed { index, pipedStream ->
            if (quality == pipedStream.quality) return index
        }

        val qualityInt = quality.getWhileDigit() ?: return null
        streams.forEachIndexed { index, pipedStream ->
            if ((pipedStream.quality.getWhileDigit() ?: Int.MAX_VALUE) < qualityInt) return index
        }

        return null
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        setFragmentResult(DOWNLOAD_DIALOG_DISMISSED_KEY, bundleOf())
    }

    companion object {
        private const val VIDEO_DOWNLOAD_QUALITY = "video_download_quality"
        private const val VIDEO_DOWNLOAD_FORMAT = "video_download_format"
        private const val AUDIO_DOWNLOAD_QUALITY = "audio_download_quality"
        private const val AUDIO_DOWNLOAD_FORMAT = "audio_download_format"
        private const val AUDIO_DOWNLOAD_LANGUAGE = "audio_download_language"
        private const val SUBTITLE_LANGUAGE = "subtitle_download_language"

        const val DOWNLOAD_DIALOG_DISMISSED_KEY = "download_dialog_dismissed_key"
    }
}
