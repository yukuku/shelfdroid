package dev.halim.shelfdroid.download.podcast

/** A readable file discovered in shared storage during rediscovery. */
data class ReadablePodcastEntry(
  val relativePath: String,
  val displayName: String,
  val uri: String,
)

/**
 * Pure rediscovery logic. After an Android app-data clear, ShelfDroid recovers a podcast download
 * by exact readable-path lookup first (ADR 0001). Best-effort scanning of the shared `ShelfDroid`
 * tree is performed by the Android store; this object owns only the deterministic matching rules so
 * they can be unit tested in isolation.
 */
object PodcastRecovery {
  private fun normalizeDir(path: String): String =
    path.trim().let { if (it.endsWith('/')) it else "$it/" }

  /**
   * Exact match on the readable destination (directory + file name). Returns the matching entry, or
   * null when no readable file exists at the expected path.
   */
  fun findExact(
    entries: List<ReadablePodcastEntry>,
    target: PodcastFileLocation,
  ): ReadablePodcastEntry? {
    val dir = normalizeDir(target.relativePath)
    return entries.firstOrNull {
      normalizeDir(it.relativePath) == dir && it.displayName == target.displayName
    }
  }

  /** Whether a readable file exists at the expected path for [target]. */
  fun exists(entries: List<ReadablePodcastEntry>, target: PodcastFileLocation): Boolean =
    findExact(entries, target) != null
}
