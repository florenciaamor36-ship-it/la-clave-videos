package com.github.libretube.helpers

import com.github.libretube.api.obj.PipedStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadStreamProfilesTest {
    @Test
    fun videoProfilesAreRealDistinctResolutionsCappedAtFour() {
        val streams = listOf(
            video("2160p", 2160, 8_000),
            video("1440p", 1440, 6_000),
            video("1080p", 1080, 4_000),
            video("1080p", 1080, 5_000),
            video("720p", 720, 2_000),
            video("480p", 480, 1_000),
            video("360p", 360, 700),
            video("720p", 720, 1_500, format = "HLS")
        )

        val profiles = DownloadStreamProfiles.videoWithAudioOptions(streams)

        assertEquals(listOf("2160p", "1440p", "1080p", "720p"), profiles.map { it.quality })
        assertEquals(5_000, profiles[2].bitrate)
        assertTrue(profiles.none { it.format == "HLS" })
    }

    @Test
    fun audioProfilesUsePreferredLanguageAndHighestFourAvailableQualities() {
        val streams = listOf(
            audio("64 kbps", "es", 64_000),
            audio("96 kbps", "es", 96_000),
            audio("128 kbps", "es", 128_000),
            audio("160 kbps", "es", 160_000),
            audio("192 kbps", "es", 192_000),
            audio("320 kbps", "en", 320_000)
        )

        val profiles = DownloadStreamProfiles.audioOnlyOptions(streams, "es")

        assertEquals(listOf("192 kbps", "160 kbps", "128 kbps", "96 kbps"), profiles.map { it.quality })
        assertTrue(profiles.all { it.audioTrackLocale == "es" })
    }

    @Test
    fun defaultVideoSelectionPrefers144pAndFallsBackToLowestRealResolution() {
        val choices = listOf(video("1080p", 1080, 5_000), video("480p", 480, 1_000), video("144p", 144, 250))
        assertEquals(2, DownloadStreamProfiles.defaultVideoProfileIndex(choices))
        assertEquals(1, DownloadStreamProfiles.defaultVideoProfileIndex(choices.take(2)))
        assertEquals(null, DownloadStreamProfiles.defaultVideoProfileIndex(emptyList()))
    }

    @Test
    fun defaultAudioOnlySelectionUsesLowestAvailableQuality() {
        val choices = listOf(audio("192 kbps", "es", 192_000), audio("96 kbps", "es", 96_000))
        assertEquals(1, DownloadStreamProfiles.defaultAudioOnlyProfileIndex(choices))
        assertEquals(null, DownloadStreamProfiles.defaultAudioOnlyProfileIndex(emptyList()))
    }

    @Test
    fun defaultVideoAudioUsesSavedLanguageOrFallsBackToAvailableTrack() {
        val streams = listOf(audio("128 kbps", "en", 128_000), audio("128 kbps", "es", 128_000))

        assertEquals("es", DownloadStreamProfiles.defaultAudioForVideo(streams, "es")?.audioTrackLocale)
        assertEquals("en", DownloadStreamProfiles.defaultAudioForVideo(streams, "fr")?.audioTrackLocale)
        assertEquals(null, DownloadStreamProfiles.defaultAudioForVideo(emptyList(), null))
    }

    private fun video(quality: String, height: Int, bitrate: Int, format: String = "MPEG-4") =
        PipedStream(
            url = "https://example.invalid/video/$quality/$bitrate",
            format = format,
            quality = quality,
            codec = "avc1",
            videoOnly = true,
            bitrate = bitrate,
            height = height,
            contentLength = bitrate.toLong()
        )

    private fun audio(quality: String, language: String, bitrate: Int) =
        PipedStream(
            url = "https://example.invalid/audio/$language/$quality",
            format = "webm",
            quality = quality,
            codec = "opus",
            bitrate = bitrate,
            audioTrackLocale = language,
            contentLength = bitrate.toLong()
        )
}
