package dev.halim.shelfdroid.download.podcast

/**
 * Pure path policy for durable podcast downloads in readable shared storage.
 *
 * Implements ADR 0001: a downloaded episode lives under the readable path
 * `ShelfDroid/podcasts/<podcast-title>/<server-filename>` inside the shared `Download/`
 * collection. Server filenames are preserved as faithfully as possible; only characters that are
 * illegal in file/directory names are sanitized. This object holds no Android dependencies so the
 * policy can be unit tested in isolation.
 */
object ReadablePodcastPath {
  const val SHARED_ROOT = "ShelfDroid"
  const val PODCASTS_DIR = "podcasts"

  /** MediaStore Downloads collection root (mirrors existing shared-storage usage in the app). */
  const val DOWNLOADS_COLLECTION = "Download"

  private const val FALLBACK_SEGMENT = "unknown"

  // Characters that are illegal in file/directory names on Android shared storage (path
  // separators, reserved punctuation and control characters). Spaces and other readable
  // characters are intentionally preserved so the server filename survives intact (ADR 0001).
  private val ILLEGAL = Regex("[\\\\/:*?\"<>|\\x00-\\x1F]")

  /** Sanitize a single readable directory segment such as a podcast title. */
  fun directorySegment(raw: String): String {
    val sanitized = ILLEGAL.replace(raw, "_").trim().trimEnd('.', ' ')
    return sanitized.ifBlank { FALLBACK_SEGMENT }
  }

  /** Sanitize a server filename while preserving it as faithfully as possible. */
  fun fileName(raw: String): String {
    // Drop any directory components a server might include and keep the leaf name.
    val leaf = raw.substringAfterLast('/').substringAfterLast('\\')
    val sanitized = ILLEGAL.replace(leaf, "_").trim()
    return sanitized.ifBlank { FALLBACK_SEGMENT }
  }

  /**
   * MediaStore RELATIVE_PATH (a directory, with trailing slash) for a podcast's episodes:
   * `Download/ShelfDroid/podcasts/<podcast-title>/`.
   */
  fun relativeDirectory(podcastTitle: String): String =
    "$DOWNLOADS_COLLECTION/$SHARED_ROOT/$PODCASTS_DIR/${directorySegment(podcastTitle)}/"

  /** Resolve the readable destination for a single episode file. */
  fun locationFor(podcastTitle: String, serverFileName: String): PodcastFileLocation =
    PodcastFileLocation(
      relativePath = relativeDirectory(podcastTitle),
      displayName = fileName(serverFileName),
    )

  /** Best-effort audio MIME type from a file extension, used when publishing to MediaStore. */
  fun mimeTypeFor(serverFileName: String): String =
    when (serverFileName.substringAfterLast('.', "").lowercase()) {
      "mp3" -> "audio/mpeg"
      "m4a",
      "m4b",
      "mp4",
      "aac" -> "audio/mp4"
      "ogg",
      "oga",
      "opus" -> "audio/ogg"
      "flac" -> "audio/flac"
      "wav" -> "audio/wav"
      "" -> "application/octet-stream"
      else -> "application/octet-stream"
    }
}

/**
 * A readable destination inside shared storage. [relativePath] is the directory (MediaStore
 * RELATIVE_PATH, trailing slash); [displayName] is the file name.
 */
data class PodcastFileLocation(val relativePath: String, val displayName: String) {
  /** Human-readable path used for logging and exact-path recovery comparison. */
  val readablePath: String
    get() = relativePath + displayName
}
