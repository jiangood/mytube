package com.jiangood.mytube.playback

/**
 * Tracks an ordered list of videos the user started from a playlist, so the
 * player can advance in playlist order instead of falling back to the
 * recommendation feed.
 *
 * The queue only stores ids: stream URLs expire, so each item is resolved by
 * the player when it is opened. It is intentionally process-wide (like
 * [NowPlaying]) and is cleared as soon as the user opens a video from anywhere
 * other than the playlist.
 */
object PlaybackQueue {

    private var videoIds: List<String> = emptyList()
    private var currentIndex: Int = -1

    /** Starts a queue at [startIndex], e.g. when the user taps an item. */
    fun start(ids: List<String>, startIndex: Int) {
        videoIds = ids.distinct()
        currentIndex = if (videoIds.isEmpty()) {
            -1
        } else {
            startIndex.coerceIn(0, videoIds.lastIndex)
        }
    }

    /** Starts a queue from the first item, used by "Play all". */
    fun start(ids: List<String>) = start(ids, 0)

    fun clear() {
        videoIds = emptyList()
        currentIndex = -1
    }

    fun isActive(): Boolean = currentIndex in videoIds.indices

    /**
     * Returns the id that follows [videoId] in the queue, or null when the
     * video is not part of the queue or it is the last one.
     */
    fun next(videoId: String): String? {
        val index = videoIds.indexOf(videoId)
        if (index < 0) return null
        currentIndex = index
        return videoIds.getOrNull(index + 1)
    }
}
