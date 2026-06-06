package dev.halim.shelfdroid.download.podcast

import org.junit.Assert.assertEquals
import org.junit.Test

class PodcastReplacementPolicyTest {

  @Test
  fun freshDownloadProceeds() {
    assertEquals(
      ReplacementDecision.PROCEED,
      PodcastReplacementPolicy.decide(existsLocally = false, isActivelyPlaying = false),
    )
  }

  @Test
  fun freshDownloadProceedsEvenWhilePlayingBecauseNothingIsDestroyed() {
    assertEquals(
      ReplacementDecision.PROCEED,
      PodcastReplacementPolicy.decide(existsLocally = false, isActivelyPlaying = true),
    )
  }

  @Test
  fun reDownloadReplacesExistingFile() {
    assertEquals(
      ReplacementDecision.REPLACE,
      PodcastReplacementPolicy.decide(existsLocally = true, isActivelyPlaying = false),
    )
  }

  @Test
  fun reDownloadRefusedWhileActivelyPlaying() {
    assertEquals(
      ReplacementDecision.REFUSE,
      PodcastReplacementPolicy.decide(existsLocally = true, isActivelyPlaying = true),
    )
  }
}
