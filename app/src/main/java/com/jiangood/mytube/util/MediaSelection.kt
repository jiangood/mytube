package com.jiangood.mytube.util

import com.jiangood.mytube.data.model.AudioTrack
import com.jiangood.mytube.data.model.AudioTrackKind
import com.jiangood.mytube.data.model.VideoQuality
import java.util.Locale

/**
 * Shared defaults for picking a download quality and sorting audio tracks.
 *
 * Video qualities below 720p are hidden when a higher resolution exists, and
 * audio tracks are reduced to the best stream per language/track so the list
 * only contains meaningful choices. Tracks in the device language are shown
 * first.
 */
object MediaSelection {

    const val MIN_QUALITY_HEIGHT = 720

    /** Resolution downloads select by default. */
    const val DEFAULT_QUALITY_HEIGHT = 720

    /** Fraction of the measured bandwidth a stream may occupy when upgrading. */
    private const val AUTO_QUALITY_HEADROOM = 0.7

    /** The current stream is kept until it exceeds this fraction of bandwidth. */
    private const val AUTO_QUALITY_KEEP_FACTOR = 0.9

    /**
     * The language that should be shown first, or `null` when no language can
     * be determined. "original" resolves to the original track's language so
     * that it still sorts ahead of other tracks.
     */
    fun preferredLanguage(
        preference: String,
        tracks: List<AudioTrack> = emptyList(),
    ): String? = when (preference.lowercase(Locale.ROOT)) {
        "auto", "" -> Locale.getDefault().language
        "original" -> tracks.firstOrNull {
            it.kind == AudioTrackKind.ORIGINAL || it.kind == AudioTrackKind.UNKNOWN
        }?.language
        else -> preference
    }?.takeIf { it.isNotBlank() }

    /**
     * Quality indices to show. Resolutions below [MIN_QUALITY_HEIGHT] are
     * hidden, unless the video has nothing higher, in which case they are kept
     * so it can still be downloaded.
     *
     * The returned values are indices into [qualities], not sorted copies.
     */
    fun visibleQualityIndices(qualities: List<VideoQuality>): List<Int> {
        val hd = qualities.indices.filter { qualities[it].height >= MIN_QUALITY_HEIGHT }
        return hd.ifEmpty { qualities.indices.toList() }
    }

    /**
     * The best quality index, preferring a higher resolution and then more
     * frames and a higher bitrate when two streams share the same height.
     */
    fun bestQualityIndex(
        qualities: List<VideoQuality>,
        indices: List<Int> = qualities.indices.toList(),
    ): Int {
        return indices.maxWithOrNull(
            compareBy<Int> { qualities[it].height }
                .thenBy { qualities[it].fps }
                .thenBy { qualities[it].bitrate },
        ) ?: -1
    }

    /**
     * The quality index downloads should start on: the best 720p stream when
     * available, otherwise the smallest resolution above 720p, and finally the
     * best available stream. Returns -1 when there are no qualities.
     */
    fun defaultQualityIndex(
        qualities: List<VideoQuality>,
        indices: List<Int> = visibleQualityIndices(qualities),
    ): Int {
        val visible = indices.filter { it in qualities.indices }
        if (visible.isEmpty()) return -1
        val aboveDefault = visible.filter {
            qualities[it].height >= DEFAULT_QUALITY_HEIGHT
        }
        val targetHeight = aboveDefault.minOfOrNull { qualities[it].height }
        val candidates = if (targetHeight != null) {
            aboveDefault.filter { qualities[it].height == targetHeight }
        } else {
            visible
        }
        return candidates.maxWithOrNull(
            compareBy<Int> { qualities[it].fps }
                .thenBy { qualities[it].bitrate },
        ) ?: -1
    }

    /**
     * Quality indices to show on the player. Unlike downloads, every
     * resolution is offered so viewers can pick a lower quality on a slow
     * connection.
     */
    fun playerQualityIndices(qualities: List<VideoQuality>): List<Int> =
        qualities.indices.toList()

    /**
     * The quality to use while auto-adjusting to the current bandwidth.
     *
     * Upgrades only happen when the next stream fits with headroom, and the
     * current stream is kept while it still fits, which prevents the player
     * from oscillating between two qualities. When nothing fits, the lowest
     * stream is returned. A non-positive [bandwidthBps] leaves the choice
     * unchanged.
     */
    fun autoQualityIndex(
        qualities: List<VideoQuality>,
        bandwidthBps: Int,
        currentIndex: Int = -1,
        indices: List<Int> = playerQualityIndices(qualities),
    ): Int {
        val visible = indices.filter { it in qualities.indices }
        if (visible.isEmpty()) return -1
        val current = currentIndex.takeIf { it in visible }
        if (bandwidthBps <= 0) return current ?: visible.first()

        val affordable = visible.filter {
            qualityBitrate(qualities[it]) <= bandwidthBps * AUTO_QUALITY_HEADROOM
        }
        val target = affordable.maxWithOrNull(
            compareBy<Int> { qualities[it].height }
                .thenBy { qualities[it].fps }
                .thenBy { qualityBitrate(qualities[it]) },
        ) ?: visible.minByOrNull { qualityBitrate(qualities[it]) }
            ?: return current ?: -1
        if (current == null) return target

        val currentBitrate = qualityBitrate(qualities[current])
        if (currentBitrate > bandwidthBps * AUTO_QUALITY_KEEP_FACTOR) return target
        return if (isBetterQuality(qualities[target], qualities[current])) target else current
    }

    private fun isBetterQuality(candidate: VideoQuality, current: VideoQuality): Boolean =
        compareBy<VideoQuality> { it.height }
            .thenBy { it.fps }
            .thenBy { qualityBitrate(it) }
            .compare(candidate, current) > 0

    /** Falls back to a pixel-rate estimate when the extractor omits a bitrate. */
    private fun qualityBitrate(quality: VideoQuality): Int {
        if (quality.bitrate > 0) return quality.bitrate
        val pixels = quality.width.toLong() * quality.height * quality.fps.coerceAtLeast(1)
        return (pixels * 0.1).toInt().coerceAtLeast(1)
    }

    /** The container a video stream will be saved in. */
    fun containerFor(videoUrl: String): String =
        if (videoUrl.contains("webm", ignoreCase = true)) "webm" else "mp4"

    /**
     * Audio track indices to show, ordered by language. Only the best stream
     * per language and track kind is kept, so duplicate bitrates or codecs of
     * the same track do not clutter the list.
     *
     * When [container] is set, streams that cannot be muxed into that container
     * are hidden (for example Opus audio for an MP4 video). If no stream is
     * compatible, the complete list is returned so the user can still try.
     *
     * The returned values are indices into [tracks], not sorted copies, so
     * callers can keep using them against the original list.
     */
    fun visibleAudioIndices(
        tracks: List<AudioTrack>,
        preference: String,
        container: String? = null,
    ): List<Int> {
        val compatible = if (container == null) {
            tracks.indices.toList()
        } else {
            tracks.indices.filter { isCompatibleAudio(tracks[it], container) }
        }
        val candidates = compatible.ifEmpty { tracks.indices.toList() }
        val best = bestAudioIndices(tracks, candidates)
        val language = preferredLanguage(
            preference,
            best.map { tracks[it] },
        )
        return best.sortedWith(
            compareBy<Int> { index ->
                if (language != null && matchesLanguage(tracks[index].language, language)) 0 else 1
            }
                .thenBy { tracks[it].language.orEmpty().lowercase(Locale.ROOT) }
                .thenBy { kindRank(tracks[it].kind) }
                .thenBy { tracks[it].label.lowercase(Locale.ROOT) },
        )
    }

    /**
     * The audio track to select by default: [preferredUrl] when it points at
     * one of [indices], then the preferred language, the original track and
     * finally the first track in display order. Tracks without a language are
     * only used when nothing better is available.
     */
    fun defaultAudioIndex(
        tracks: List<AudioTrack>,
        preference: String,
        indices: List<Int> = visibleAudioIndices(tracks, preference),
        preferredUrl: String? = null,
    ): Int {
        if (tracks.isEmpty()) return 0
        val visible = indices.filter { it in tracks.indices }
        if (visible.isEmpty()) return 0
        if (preferredUrl != null) {
            visible.firstOrNull { tracks[it].url == preferredUrl }?.let { return it }
        }
        if (preference.equals("original", ignoreCase = true)) {
            visible.firstOrNull { isOriginal(tracks[it].kind) }?.let { return it }
        }
        val language = preferredLanguage(preference, visible.map { tracks[it] })
        if (language != null) {
            visible.firstOrNull { index ->
                tracks[index].kind != AudioTrackKind.DESCRIPTIVE &&
                    matchesLanguage(tracks[index].language, language)
            }?.let { return it }
        }
        visible.firstOrNull { isOriginal(tracks[it].kind) }?.let { return it }
        return visible.firstOrNull() ?: 0
    }

    /**
     * Keeps the highest-bitrate stream for each language/kind pair. This is
     * what removes the multiple audio formats YouTube exposes for the same
     * track. Descriptive tracks stay separate from the original audio.
     */
    private fun bestAudioIndices(
        tracks: List<AudioTrack>,
        indices: List<Int> = tracks.indices.toList(),
    ): List<Int> {
        val best = LinkedHashMap<String, Int>()
        indices.forEach { index ->
            val track = tracks[index]
            val key = buildString {
                append(track.language.orEmpty().lowercase(Locale.ROOT))
                append('|')
                append(track.kind.name)
            }
            val current = best[key]
            if (current == null || isBetterAudio(track, tracks[current])) {
                best[key] = index
            }
        }
        return best.values.toList()
    }

    private fun isCompatibleAudio(track: AudioTrack, container: String): Boolean {
        val codec = track.codec.orEmpty().lowercase(Locale.ROOT)
        val url = track.url.lowercase(Locale.ROOT)
        return if (container == "webm") {
            codec.contains("opus") ||
                codec.contains("vorbis") ||
                url.contains("mime=audio%2fwebm") ||
                url.contains("mime=audio/webm")
        } else {
            codec.contains("mp4a") ||
                codec.contains("aac") ||
                url.contains("mime=audio%2fmp4") ||
                url.contains("mime=audio/mp4")
        }
    }

    private fun isBetterAudio(candidate: AudioTrack, current: AudioTrack): Boolean {
        if (candidate.bitrate != current.bitrate) return candidate.bitrate > current.bitrate
        return candidate.label < current.label
    }

    private fun matchesLanguage(trackLanguage: String?, language: String): Boolean {
        val track = trackLanguage?.replace('_', '-')?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotBlank() } ?: return false
        val preferred = language.replace('_', '-').lowercase(Locale.ROOT)
        return track == preferred ||
            track.startsWith("$preferred-") ||
            preferred.startsWith("$track-")
    }

    private fun isOriginal(kind: AudioTrackKind): Boolean =
        kind == AudioTrackKind.ORIGINAL || kind == AudioTrackKind.UNKNOWN

    private fun kindRank(kind: AudioTrackKind): Int = when (kind) {
        AudioTrackKind.ORIGINAL -> 0
        AudioTrackKind.UNKNOWN -> 1
        AudioTrackKind.DUBBED -> 2
        AudioTrackKind.SECONDARY -> 3
        AudioTrackKind.DESCRIPTIVE -> 4
    }
}
