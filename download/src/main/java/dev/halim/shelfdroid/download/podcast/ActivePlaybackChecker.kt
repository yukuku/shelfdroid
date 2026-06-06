package dev.halim.shelfdroid.download.podcast

/**
 * Seam that lets the downloader ask whether a podcast episode is currently playing, so destructive
 * replacement can be refused during playback (ADR 0001 / AC #2). The real implementation lives in
 * the media module, which owns playback state.
 */
fun interface ActivePlaybackChecker {
  /** @param downloadId the `itemId|episodeId` identifier for the episode. */
  fun isActivelyPlaying(downloadId: String): Boolean
}
