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

  /** Exact readable-path recovery: the local content URI for a downloaded episode, or null. */
  fun localUri(podcastTitle: String, serverFileName: String): String? {
    if (podcastTitle.isBlank() || serverFileName.isBlank()) return null
    return store.find(ReadablePodcastPath.locationFor(podcastTitle, serverFileName))?.uri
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
    _version.update { it + 1 }
  }
}
