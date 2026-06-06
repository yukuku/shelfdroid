package dev.halim.shelfdroid.download.podcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadablePodcastPathTest {

  @Test
  fun relativeDirectory_buildsReadableSharedStoragePath() {
    assertEquals(
      "Download/ShelfDroid/podcasts/The Daily/",
      ReadablePodcastPath.relativeDirectory("The Daily"),
    )
  }

  @Test
  fun locationFor_preservesServerFilename() {
    val location = ReadablePodcastPath.locationFor("The Daily", "2026-06-06-episode.mp3")

    assertEquals("Download/ShelfDroid/podcasts/The Daily/", location.relativePath)
    assertEquals("2026-06-06-episode.mp3", location.displayName)
    assertEquals(
      "Download/ShelfDroid/podcasts/The Daily/2026-06-06-episode.mp3",
      location.readablePath,
    )
  }

  @Test
  fun directorySegment_replacesIllegalCharactersButKeepsReadableOnes() {
    // Path separators and reserved punctuation become underscores; spaces and hyphens survive.
    assertEquals("a_b_c - d", ReadablePodcastPath.directorySegment("a/b:c - d"))
  }

  @Test
  fun directorySegment_blankFallsBackToUnknown() {
    assertEquals("unknown", ReadablePodcastPath.directorySegment("   "))
    assertEquals("unknown", ReadablePodcastPath.directorySegment(""))
  }

  @Test
  fun directorySegment_illegalOnlyTitleSanitizesDeterministically() {
    assertEquals("___", ReadablePodcastPath.directorySegment("///"))
  }

  @Test
  fun mimeType_guessedFromExtension() {
    assertEquals("audio/mpeg", ReadablePodcastPath.mimeTypeFor("ep.mp3"))
    assertEquals("audio/mp4", ReadablePodcastPath.mimeTypeFor("ep.m4a"))
    assertEquals("audio/ogg", ReadablePodcastPath.mimeTypeFor("ep.opus"))
    assertEquals("application/octet-stream", ReadablePodcastPath.mimeTypeFor("ep"))
  }

  @Test
  fun fileName_dropsServerPathComponents() {
    assertEquals("episode.mp3", ReadablePodcastPath.fileName("nested/dir/episode.mp3"))
    assertEquals("episode.mp3", ReadablePodcastPath.fileName("nested\\dir\\episode.mp3"))
  }

  @Test
  fun recovery_findsExactPathMatch() {
    val target = ReadablePodcastPath.locationFor("The Daily", "ep1.mp3")
    val entries =
      listOf(
        ReadablePodcastEntry(
          relativePath = "Download/ShelfDroid/podcasts/Other/",
          displayName = "ep1.mp3",
          uri = "content://other",
        ),
        ReadablePodcastEntry(
          relativePath = "Download/ShelfDroid/podcasts/The Daily/",
          displayName = "ep1.mp3",
          uri = "content://match",
        ),
      )

    assertEquals("content://match", PodcastRecovery.findExact(entries, target)?.uri)
    assertTrue(PodcastRecovery.exists(entries, target))
  }

  @Test
  fun recovery_missingFileReturnsNull() {
    val target = ReadablePodcastPath.locationFor("The Daily", "missing.mp3")
    val entries =
      listOf(
        ReadablePodcastEntry(
          relativePath = "Download/ShelfDroid/podcasts/The Daily/",
          displayName = "ep1.mp3",
          uri = "content://other",
        )
      )

    assertNull(PodcastRecovery.findExact(entries, target))
    assertFalse(PodcastRecovery.exists(entries, target))
  }
}
