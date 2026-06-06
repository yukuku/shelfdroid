package dev.halim.shelfdroid.download.offline

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.halim.shelfdroid.core.DownloadState
import dev.halim.shelfdroid.core.DownloadUiState
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Authority for podcast episode offline availability backed by readable shared storage (ADR 0001).
 *
 * Replaces the Media3 download cache as the source of truth for podcasts: an episode is "downloaded"
 * when its file exists at `ShelfDroid/podcasts/<title>/<server-filename>`. Episodes are identified by
 * their `(podcastTitle, serverFilename)` pair, which can be recomputed from re-fetched library data
 * after an app-data clear, giving us free exact-path recovery.
 */
@Singleton
class PodcastOfflineRepo
@Inject
constructor(
  @ApplicationContext private val context: Context,
  private val store: PodcastDownloadStore,
) {

  private val scope = CoroutineScope(Dispatchers.IO)

  /** Relative paths (`ShelfDroid/podcasts/...`) of completed downloads currently on disk. */
  private val presentPaths = MutableStateFlow<Set<String>>(emptySet())

  /** In-flight downloads keyed by relative path. */
  private val activeStates = ConcurrentHashMap<String, DownloadState>()

  private val _changes = MutableStateFlow(0)
  /** Emits whenever offline availability changes so downstream flows can recompute. */
  val changes: StateFlow<Int> = _changes.asStateFlow()

  /** Relative path of the episode currently being played, if any (re-download guard, ADR 0001). */
  @Volatile private var playingPath: String? = null

  init {
    scope.launch { recover() }
  }

  /** Best-effort rediscovery of downloads after an app-data clear. */
  private fun recover() {
    val paths =
      store
        .scanAll()
        .map { stored -> "${stored.relativePath.toRelative()}/${stored.displayName}" }
        .toSet()
    presentPaths.value = paths
    bump()
  }

  fun state(podcastTitle: String, serverFilename: String): DownloadState {
    if (serverFilename.isBlank()) return DownloadState.Unknown
    val relative = ReadableOfflineStorage.podcastRelativePath(podcastTitle, serverFilename)
    activeStates[relative]?.let {
      return it
    }
    return if (relative in presentPaths.value) DownloadState.Completed else DownloadState.Unknown
  }

  fun isDownloaded(podcastTitle: String, serverFilename: String): Boolean =
    state(podcastTitle, serverFilename).isDownloaded()

  /** Builds the UI state for an episode's download button/state. */
  fun episodeDownloadUiState(
    downloadId: String,
    url: String,
    episodeTitle: String,
    podcastTitle: String,
    serverFilename: String,
  ): DownloadUiState =
    DownloadUiState(
      state = state(podcastTitle, serverFilename),
      id = downloadId,
      url = url,
      title = episodeTitle,
      secondaryLabel = podcastTitle,
      podcastTitle = podcastTitle,
      fileName = serverFilename,
    )

  /** Resolves the local content URI for offline playback, or null when not downloaded. */
  fun localContentUri(podcastTitle: String, serverFilename: String): String? {
    if (serverFilename.isBlank()) return null
    return store.find(podcastTitle, serverFilename)?.toString()
  }

  fun download(request: PodcastDownloadRequest) {
    val relative =
      ReadableOfflineStorage.podcastRelativePath(request.podcastTitle, request.serverFilename)
    activeStates[relative] = DownloadState.Downloading
    bump()
    PodcastDownloadService.start(context, request)
  }

  fun delete(podcastTitle: String, serverFilename: String) {
    deleteMultiple(podcastTitle, listOf(serverFilename))
  }

  /** Deletes several episodes in a single coroutine with one reactive update (avoids UI churn). */
  fun deleteMultiple(podcastTitle: String, serverFilenames: List<String>) {
    if (serverFilenames.isEmpty()) return
    scope.launch {
      val relatives =
        serverFilenames.map { filename ->
          store.delete(podcastTitle, filename)
          ReadableOfflineStorage.podcastRelativePath(podcastTitle, filename)
        }
      relatives.forEach { activeStates.remove(it) }
      presentPaths.update { current -> current - relatives.toSet() }
      bump()
    }
  }

  /** Records the episode that is actively playing so a re-download does not delete it. */
  fun markPlaying(podcastTitle: String, serverFilename: String) {
    playingPath =
      if (serverFilename.isBlank()) null
      else ReadableOfflineStorage.podcastRelativePath(podcastTitle, serverFilename)
  }

  fun isPlaying(podcastTitle: String, serverFilename: String): Boolean {
    if (serverFilename.isBlank()) return false
    return playingPath == ReadableOfflineStorage.podcastRelativePath(podcastTitle, serverFilename)
  }

  // --- callbacks invoked by PodcastDownloadService ---

  internal fun onProgress(relative: String) {
    activeStates[relative] = DownloadState.Downloading
    bump()
  }

  internal fun onCompleted(relative: String) {
    activeStates.remove(relative)
    presentPaths.update { it + relative }
    bump()
  }

  internal fun onFailed(relative: String) {
    activeStates[relative] = DownloadState.Failed
    bump()
  }

  private fun bump() {
    _changes.update { it + 1 }
  }

  /** Drops the `Download/` MediaStore prefix to match [ReadableOfflineStorage] relative paths. */
  private fun String.toRelative(): String {
    val marker = "${ReadableOfflineStorage.ROOT}/"
    val index = indexOf(marker)
    val dir = if (index >= 0) substring(index) else this
    return dir.trimEnd('/')
  }
}
