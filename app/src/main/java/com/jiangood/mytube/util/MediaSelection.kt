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
 * only contains meaningful choices. The language matching the "Audio language"
 * setting (or the device language when set to automatic) is shown first.
 */
object MediaSelection {

    const val MIN_QUALITY_HEIGHT = 720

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
     * Audio track indices to show, ordered by language. Only the best stream
     * per language and track kind is kept, so duplicate bitrates or codecs of
     * the same track do not clutter the list.
     *
     * The returned values are indices into [tracks], not sorted copies, so
     * callers can keep using them against the original list.
     */
    fun visibleAudioIndices(tracks: List<AudioTrack>, preference: String): List<Int> {
        val best = bestAudioIndices(tracks)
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
     * The audio track to select by default: the preferred language, then the
     * original track, then the first track in display order. Tracks without a
     * language are only used when nothing better is available.
     */
    fun defaultAudioIndex(tracks: List<AudioTrack>, preference: String): Int {
        if (tracks.isEmpty()) return 0
        val visible = visibleAudioIndices(tracks, preference)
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
    private fun bestAudioIndices(tracks: List<AudioTrack>): List<Int> {
        val best = LinkedHashMap<String, Int>()
        tracks.forEachIndexed { index, track ->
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
