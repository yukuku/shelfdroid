package dev.halim.shelfdroid.media.download

import dev.halim.shelfdroid.core.ExoState
import dev.halim.shelfdroid.download.podcast.ActivePlaybackChecker
import dev.halim.shelfdroid.media.service.PlayerStore
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real [ActivePlaybackChecker] backed by the player's current state. Reports a podcast episode as
 * actively playing when it is the current media item and playback is ongoing, so the downloader can
 * refuse destructive replacement during playback (ADR 0001 / AC #2).
 */
@Singleton
class PodcastPlaybackChecker @Inject constructor(private val playerStore: PlayerStore) :
  ActivePlaybackChecker {

  override fun isActivelyPlaying(downloadId: String): Boolean {
    val itemId = downloadId.substringBefore("|")
    val episodeId = downloadId.substringAfter("|", "")
    if (episodeId.isBlank()) return false
    val state = playerStore.uiState.value
    return state.exoState == ExoState.Playing &&
      state.id == itemId &&
      state.episodeId == episodeId
  }
}
