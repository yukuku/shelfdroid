package dev.halim.shelfdroid.download.podcast

/** Outcome of the destructive-replacement decision for a podcast re-download. */
enum class ReplacementDecision {
  /** No existing readable file; download straight into the destination. */
  PROCEED,

  /** An existing readable file must be deleted before the new download starts. */
  REPLACE,

  /** Refuse: the episode is actively playing from its readable file, so do not replace it. */
  REFUSE,
}

/**
 * Pure replacement policy (ADR 0001 / PRD #188).
 *
 * Re-downloading a podcast episode deletes the existing readable file before starting the new
 * download, except while that episode is actively playing — destructive replacement is refused
 * during playback. A fresh download (no existing file) always proceeds. No Android dependencies so
 * the decision can be unit tested in isolation.
 */
object PodcastReplacementPolicy {
  fun decide(existsLocally: Boolean, isActivelyPlaying: Boolean): ReplacementDecision =
    when {
      existsLocally && isActivelyPlaying -> ReplacementDecision.REFUSE
      existsLocally -> ReplacementDecision.REPLACE
      else -> ReplacementDecision.PROCEED
    }
}
