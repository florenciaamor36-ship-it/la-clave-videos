package com.github.libretube.helpers

import com.github.libretube.api.obj.PipedStream
import com.github.libretube.extensions.getWhileDigit

/**
 * Builds a short list of real streams for the download dialog. Never invents a
 * resolution/bitrate that the selected source does not offer.
 */
internal object DownloadStreamProfiles {
    private const val MAX_OPTIONS = 4

    fun videoWithAudioOptions(streams: List<PipedStream>): List<PipedStream> =
        streams.asSequence()
            .filter { !it.url.isNullOrBlank() && !it.format.isNullOrBlank() }
            .filter { !it.format.orEmpty().contains("HLS", ignoreCase = true) }
            .groupBy { it.height ?: it.quality.getWhileDigit() ?: -1 }
            .values
            .mapNotNull { sameResolution ->
                sameResolution.maxWithOrNull(
                    compareBy<PipedStream> { it.bitrate ?: 0 }
                        .thenBy { it.contentLength.coerceAtLeast(0) }
                )
            }
            .sortedByDescending { it.height ?: it.quality.getWhileDigit() ?: 0 }
            .take(MAX_OPTIONS)

    /**
     * Offers up to four distinct audio quality levels for the preferred/main
     * language, sorted from highest to lowest. An alternate language is used
     * only when the preferred one is not available.
     */
    fun audioOnlyOptions(
        streams: List<PipedStream>,
        preferredLanguage: String?
    ): List<PipedStream> {
        val available = streams.filter { !it.url.isNullOrBlank() && !it.format.isNullOrBlank() }
        if (available.isEmpty()) return emptyList()

        val language = preferredLanguage
            ?.takeIf { preferred -> available.any { it.audioTrackLocale == preferred } }
            ?: available.firstOrNull()?.audioTrackLocale

        return available.asSequence()
            .filter { language == null || it.audioTrackLocale == language }
            .sortedWith(
                compareByDescending<PipedStream> {
                    it.quality.getWhileDigit() ?: it.bitrate ?: 0
                }.thenByDescending { it.bitrate ?: 0 }
            )
            .distinctBy { "${it.quality.orEmpty()}|${it.format.orEmpty()}" }
            .take(MAX_OPTIONS)
            .toList()
    }

    fun defaultAudioForVideo(
        streams: List<PipedStream>,
        preferredLanguage: String?
    ): PipedStream? {
        val available = streams.filter { !it.url.isNullOrBlank() && !it.format.isNullOrBlank() }
        if (available.isEmpty()) return null

        val preferred = preferredLanguage
            ?.let { language -> available.firstOrNull { it.audioTrackLocale == language } }
        return preferred ?: available.first()
    }
}
