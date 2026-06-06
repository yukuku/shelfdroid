package dev.halim.shelfdroid.download.offline

/**
 * Pure path policy for readable shared-storage offline downloads (ADR 0001).
 *
 * Podcast episodes are stored at `ShelfDroid/podcasts/<podcast-title>/<server-filename>` inside the
 * shared Downloads collection so they survive Android app-data clear. This object only computes the
 * sanitized, human-readable relative paths; the Android-specific MediaStore plumbing lives in
 * [PodcastDownloadStore]. Keeping it pure makes the path rules unit-testable on the JVM.
 */
object ReadableOfflineStorage {

  const val ROOT = "ShelfDroid"
  const val PODCASTS = "podcasts"
  const val BOOKS = "books"

  /** Characters that are illegal in path segments on the supported file systems. */
  private val ILLEGAL_SEGMENT = Regex("""[\\/:*?"<>|\x00-\x1f]""")

  /** Characters that must not appear inside a file name (path separators and control chars). */
  private val ILLEGAL_FILENAME = Regex("""[\\/\x00-\x1f]""")

  private const val FALLBACK = "unknown"

  /**
   * Sanitizes a single path segment such as a podcast title. Illegal characters are replaced with
   * `_`, surrounding whitespace and trailing dots/spaces are trimmed, and a blank result falls back
   * to [FALLBACK] so we never produce an empty directory name.
   */
  fun sanitizeSegment(raw: String): String {
    val replaced = ILLEGAL_SEGMENT.replace(raw, "_")
    val trimmed = replaced.trim().trimEnd('.', ' ')
    return trimmed.ifBlank { FALLBACK }
  }

  /**
   * Sanitizes a server file name while preserving it as faithfully as possible (ADR 0001). Only
   * path separators and control characters are replaced; the extension and the rest of the name are
   * kept intact.
   */
  fun sanitizeFileName(raw: String): String {
    val replaced = ILLEGAL_FILENAME.replace(raw, "_")
    val trimmed = replaced.trim()
    return trimmed.ifBlank { FALLBACK }
  }

  /** Relative directory for a podcast, e.g. `ShelfDroid/podcasts/My Podcast`. */
  fun podcastRelativeDir(podcastTitle: String): String =
    "$ROOT/$PODCASTS/${sanitizeSegment(podcastTitle)}"

  /** Relative file path for an episode, e.g. `ShelfDroid/podcasts/My Podcast/episode-01.mp3`. */
  fun podcastRelativePath(podcastTitle: String, serverFilename: String): String =
    "${podcastRelativeDir(podcastTitle)}/${sanitizeFileName(serverFilename)}"
}
