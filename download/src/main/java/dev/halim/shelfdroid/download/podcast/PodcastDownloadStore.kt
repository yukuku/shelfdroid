package dev.halim.shelfdroid.download.podcast

import android.net.Uri
import java.io.OutputStream

/**
 * Shared-storage gateway for durable podcast downloads. Implementations write readable files into
 * the shared `Download/ShelfDroid/podcasts/...` tree (ADR 0001) and answer rediscovery questions
 * after an Android app-data clear.
 */
interface PodcastDownloadStore {
  /** Exact readable-path lookup for [location]; null when no readable file exists there. */
  fun find(location: PodcastFileLocation): ReadablePodcastEntry?

  /** Best-effort scan of the shared `ShelfDroid/podcasts` tree. */
  fun listAll(): List<ReadablePodcastEntry>

  /** Delete the readable file at [location]. Returns true when a file was removed. */
  fun delete(location: PodcastFileLocation): Boolean

  /** Create a pending readable file and return a writable handle, or null on failure. */
  fun create(location: PodcastFileLocation, mimeType: String): PendingPodcastFile?
}

/** A readable file that has been created but not yet published (MediaStore `IS_PENDING`). */
interface PendingPodcastFile {
  val uri: Uri

  fun openOutputStream(): OutputStream

  /** Publish the file (clear pending) so it is visible to other apps and to recovery. */
  fun publish()

  /** Discard a partially written file. */
  fun discard()
}
