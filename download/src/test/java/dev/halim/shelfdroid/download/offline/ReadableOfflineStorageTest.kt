package dev.halim.shelfdroid.download.offline

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadableOfflineStorageTest {

  @Test
  fun podcastRelativePath_buildsReadableTree() {
    val path = ReadableOfflineStorage.podcastRelativePath("My Podcast", "episode-01.mp3")
    assertEquals("ShelfDroid/podcasts/My Podcast/episode-01.mp3", path)
  }

  @Test
  fun sanitizeSegment_replacesIllegalCharacters() {
    assertEquals("a_b_c", ReadableOfflineStorage.sanitizeSegment("a/b:c"))
    assertEquals("Title _ Sub", ReadableOfflineStorage.sanitizeSegment("Title | Sub"))
  }

  @Test
  fun sanitizeSegment_trimsTrailingDotsAndSpaces() {
    assertEquals("Podcast", ReadableOfflineStorage.sanitizeSegment("  Podcast.  "))
  }

  @Test
  fun sanitizeSegment_blankFallsBackToUnknown() {
    assertEquals("unknown", ReadableOfflineStorage.sanitizeSegment("   "))
    assertEquals("unknown", ReadableOfflineStorage.sanitizeSegment(""))
  }

  @Test
  fun sanitizeSegment_illegalOnlyTitleKeepsReplacements() {
    assertEquals("___", ReadableOfflineStorage.sanitizeSegment("///"))
  }

  @Test
  fun sanitizeFileName_preservesNameAndExtension() {
    val name = "The Episode #1 (2026).mp3"
    assertEquals(name, ReadableOfflineStorage.sanitizeFileName(name))
  }

  @Test
  fun sanitizeFileName_replacesPathSeparators() {
    assertEquals("a_b.mp3", ReadableOfflineStorage.sanitizeFileName("a/b.mp3"))
    assertEquals("a_b.mp3", ReadableOfflineStorage.sanitizeFileName("a\\b.mp3"))
  }

  @Test
  fun podcastRelativeDir_usesRootAndPodcastsPrefix() {
    assertEquals(
      "ShelfDroid/podcasts/Daily News",
      ReadableOfflineStorage.podcastRelativeDir("Daily News"),
    )
  }
}
