package com.jiangood.mytube

import com.jiangood.mytube.data.model.AudioTrack
import com.jiangood.mytube.data.model.AudioTrackKind
import com.jiangood.mytube.data.model.VideoQuality
import com.jiangood.mytube.util.MediaSelection
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaSelectionTest {

    @Test
    fun hidesQualitiesBelow720() {
        val qualities = listOf(
            quality(2160),
            quality(1080),
            quality(720),
            quality(480),
            quality(360),
        )
        assertEquals(listOf(0, 1, 2), MediaSelection.visibleQualityIndices(qualities))
    }

    @Test
    fun keepsLowQualitiesWhenNothingIsHd() {
        val qualities = listOf(quality(480), quality(360))
        assertEquals(listOf(0, 1), MediaSelection.visibleQualityIndices(qualities))
    }

    @Test
    fun picksTheBestQuality() {
        val qualities = listOf(
            quality(1080, fps = 60),
            quality(2160, fps = 30),
            quality(1080, fps = 30, bitrate = 9_000),
        )
        val visible = MediaSelection.visibleQualityIndices(qualities)
        assertEquals(1, MediaSelection.bestQualityIndex(qualities, visible))
    }

    @Test
    fun defaultsDownloadsToTheBest720pStream() {
        val qualities = listOf(
            quality(2160),
            quality(1080),
            quality(720, fps = 30),
            quality(720, fps = 60),
            quality(480),
        )
        val visible = MediaSelection.visibleQualityIndices(qualities)
        assertEquals(3, MediaSelection.defaultQualityIndex(qualities, visible))
    }

    @Test
    fun fallsBackToTheNextResolutionAbove720() {
        val qualities = listOf(quality(2160), quality(1440), quality(1080))
        val visible = MediaSelection.visibleQualityIndices(qualities)
        assertEquals(2, MediaSelection.defaultQualityIndex(qualities, visible))
    }

    @Test
    fun fallsBackToTheBestStreamWhenNothingReaches720() {
        val qualities = listOf(quality(480), quality(360))
        val visible = MediaSelection.visibleQualityIndices(qualities)
        assertEquals(0, MediaSelection.defaultQualityIndex(qualities, visible))
    }

    @Test
    fun offersEveryResolutionOnThePlayer() {
        val qualities = listOf(
            quality(1080),
            quality(720),
            quality(480),
            quality(360),
            quality(144),
        )
        assertEquals(listOf(0, 1, 2, 3, 4), MediaSelection.playerQualityIndices(qualities))
    }

    @Test
    fun autoQualityUpgradesWhenThereIsEnoughBandwidth() {
        val qualities = listOf(
            quality(1080, bitrate = 5_000_000),
            quality(720, bitrate = 3_000_000),
            quality(480, bitrate = 1_500_000),
            quality(360, bitrate = 800_000),
        )
        assertEquals(
            0,
            MediaSelection.autoQualityIndex(qualities, 10_000_000, currentIndex = 2),
        )
    }

    @Test
    fun autoQualityKeepsTheCurrentStreamWhileItStillFits() {
        val qualities = listOf(
            quality(1080, bitrate = 5_000_000),
            quality(720, bitrate = 3_000_000),
            quality(480, bitrate = 1_500_000),
        )
        assertEquals(
            1,
            MediaSelection.autoQualityIndex(qualities, 4_000_000, currentIndex = 1),
        )
    }

    @Test
    fun autoQualityDowngradesWhenTheCurrentStreamNoLongerFits() {
        val qualities = listOf(
            quality(1080, bitrate = 5_000_000),
            quality(720, bitrate = 3_000_000),
            quality(480, bitrate = 1_500_000),
            quality(360, bitrate = 800_000),
        )
        assertEquals(
            3,
            MediaSelection.autoQualityIndex(qualities, 2_000_000, currentIndex = 1),
        )
        // Nothing fits: use the lowest resolution instead of stalling.
        assertEquals(
            3,
            MediaSelection.autoQualityIndex(qualities, 500_000, currentIndex = 1),
        )
    }

    @Test
    fun autoQualityKeepsManualChoiceUntilBandwidthIsKnown() {
        val qualities = listOf(quality(1080), quality(720), quality(480))
        assertEquals(
            2,
            MediaSelection.autoQualityIndex(qualities, 0, currentIndex = 2),
        )
    }

    @Test
    fun keepsOnlyTheBestAudioStreamPerLanguageAndKind() {
        val tracks = listOf(
            track("English original", "en", AudioTrackKind.ORIGINAL, 64),
            track("English original HQ", "en", AudioTrackKind.ORIGINAL, 128),
            track("Chinese dub", "zh", AudioTrackKind.DUBBED, 64),
            track("Chinese dub HQ", "zh", AudioTrackKind.DUBBED, 128),
            track("English descriptive", "en", AudioTrackKind.DESCRIPTIVE, 64),
        )

        assertEquals(
            listOf(3, 1, 4),
            MediaSelection.visibleAudioIndices(tracks, "zh"),
        )
        assertEquals(3, MediaSelection.defaultAudioIndex(tracks, "zh"))
    }

    @Test
    fun sortsAudioByLanguageWithTheSelectedLanguageFirst() {
        val tracks = listOf(
            track("English original", "en-US", AudioTrackKind.ORIGINAL, 128),
            track("Chinese dub", "zh-CN", AudioTrackKind.DUBBED, 128),
            track("Japanese dub", "ja", AudioTrackKind.DUBBED, 128),
        )

        assertEquals(
            listOf(1, 0, 2),
            MediaSelection.visibleAudioIndices(tracks, "zh"),
        )
        assertEquals(
            listOf(0, 2, 1),
            MediaSelection.visibleAudioIndices(tracks, "en"),
        )
    }

    @Test
    fun limitsAudioToTheVideoContainer() {
        val tracks = listOf(
            track("Opus original", "en", AudioTrackKind.ORIGINAL, 160, "opus", "https://x/a?mime=audio%2Fwebm"),
            track("AAC original", "en", AudioTrackKind.ORIGINAL, 128, "mp4a", "https://x/a?mime=audio%2Fmp4"),
            track("Opus dub", "zh", AudioTrackKind.DUBBED, 160, "opus", "https://x/a?mime=audio%2Fwebm"),
            track("AAC dub", "zh", AudioTrackKind.DUBBED, 128, "mp4a", "https://x/a?mime=audio%2Fmp4"),
        )

        val mp4 = MediaSelection.visibleAudioIndices(tracks, "en", "mp4")
        val webm = MediaSelection.visibleAudioIndices(tracks, "en", "webm")
        assertEquals(listOf(1, 3), mp4)
        assertEquals(listOf(0, 2), webm)

        // The stream belonging to the selected quality wins over the
        // highest-bitrate track of a different codec.
        assertEquals(
            1,
            MediaSelection.defaultAudioIndex(tracks, "en", mp4, tracks[1].url),
        )
        assertEquals(
            0,
            MediaSelection.defaultAudioIndex(tracks, "en", webm, tracks[0].url),
        )
    }

    @Test
    fun selectsTheOriginalTrackWhenNoLanguageMatches() {
        val tracks = listOf(
            track("Chinese dub", "zh", AudioTrackKind.DUBBED, 128),
            track("Original", null, AudioTrackKind.ORIGINAL, 64),
        )

        assertEquals(1, MediaSelection.defaultAudioIndex(tracks, "en"))
        assertEquals(1, MediaSelection.defaultAudioIndex(tracks, "original"))
    }

    private fun quality(
        height: Int,
        fps: Int = 30,
        bitrate: Int = height * 1_000,
    ) = VideoQuality(
        label = "${height}p",
        videoUrl = "https://example.com/video-$height",
        audioUrl = null,
        height = height,
        width = height * 16 / 9,
        fps = fps,
        bitrate = bitrate,
        codec = "avc1",
        itag = height,
        isVideoOnly = true,
    )

    private fun track(
        label: String,
        language: String?,
        kind: AudioTrackKind,
        bitrate: Int,
        codec: String = "mp4a",
        url: String = "https://example.com/audio-$label",
    ) = AudioTrack(
        label = label,
        url = url,
        bitrate = bitrate,
        codec = codec,
        language = language,
        trackId = null,
        kind = kind,
    )
}
