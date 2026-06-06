package dev.halim.shelfdroid.download.podcast

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Catalog of durable podcast downloads in shared storage. Recovery is exact readable-path lookup
 * (ADR 0001). A [version] counter bumps whenever the catalog changes so reactive UI/state flows can
 * recompute downloaded state without holding their own copy of the file system.
 */
@Singleton
class PodcastDownloadCatalog @Inject constructor(private val store: PodcastDownloadStore) {

  private val _version = MutableStateFlow(0)

  /** Increments on every download/delete so observers can recompute downloaded state. */
  val version: StateFlow<Int> = _version.asStateFlow()

  // In-memory index (readable path -> content URI) built from a single bulk query, so the
  // per-episode lookups done in mappers/flows are O(1) instead of one blocking ContentResolver
  // query each. Rebuilt lazily and dropped on invalidate().
  @Volatile private var index: Map<String, String>? = null

  private fun index(): Map<String, String> =
    index
      ?: synchronized(this) {
        index
          ?: store.listAll().associate { entry -> key(entry.relativePath, entry.displayName) to entry.uri }
            .also { index = it }
      }

  /** Exact readable-path recovery: the local content URI for a downloaded episode, or null. */
  fun localUri(podcastTitle: String, serverFileName: String): String? {
    if (podcastTitle.isBlank() || serverFileName.isBlank()) return null
    val location = ReadablePodcastPath.locationFor(podcastTitle, serverFileName)
    return index()[key(location.relativePath, location.displayName)]
  }

  fun isDownloaded(podcastTitle: String, serverFileName: String): Boolean =
    localUri(podcastTitle, serverFileName) != null

  fun delete(podcastTitle: String, serverFileName: String): Boolean {
    if (podcastTitle.isBlank() || serverFileName.isBlank()) return false
    val removed = store.delete(ReadablePodcastPath.locationFor(podcastTitle, serverFileName))
    if (removed) invalidate()
    return removed
  }

  /** Signal that the underlying shared-storage state changed. */
  fun invalidate() {
    synchronized(this) { index = null }
    _version.update { it + 1 }
  }

  private fun key(relativePath: String, displayName: String): String {
    val dir = if (relativePath.endsWith('/')) relativePath else "$relativePath/"
    return dir + displayName
  }
}
