package dev.halim.shelfdroid.download.podcast

import dev.halim.shelfdroid.download.DownloadNotificationPayload
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Outcome of a podcast episode download attempt. */
enum class PodcastDownloadResult {
  COMPLETED,
  FAILED,
  REFUSED,
}

/**
 * Streams a podcast episode from the server straight into readable shared storage, applying the
 * replacement policy and refusing destructive replacement during active playback (ADR 0001).
 */
@Singleton
class PodcastEpisodeDownloader
@Inject
constructor(
  private val okHttpClient: OkHttpClient,
  private val store: PodcastDownloadStore,
  private val catalog: PodcastDownloadCatalog,
  private val playbackChecker: ActivePlaybackChecker,
) {

  suspend fun download(request: PodcastDownloadRequest): PodcastDownloadResult =
    withContext(Dispatchers.IO) {
      val location = ReadablePodcastPath.locationFor(request.podcastTitle, request.serverFileName)

      val decision =
        PodcastReplacementPolicy.decide(
          existsLocally = store.find(location) != null,
          isActivelyPlaying = playbackChecker.isActivelyPlaying(request.downloadId),
        )
      when (decision) {
        ReplacementDecision.REFUSE -> return@withContext PodcastDownloadResult.REFUSED
        ReplacementDecision.REPLACE -> store.delete(location)
        ReplacementDecision.PROCEED -> Unit
      }

      val pending =
        store.create(location, request.mimeType) ?: return@withContext PodcastDownloadResult.FAILED

      val streamed =
        try {
          val httpRequest = Request.Builder().url(request.url).build()
          okHttpClient.newCall(httpRequest).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val body = checkNotNull(response.body) { "Empty response body" }
            pending.openOutputStream().use { output ->
              body.byteStream().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var read = input.read(buffer)
                while (read != -1) {
                  // Cooperate with coroutine cancellation: blocking copyTo() would not.
                  currentCoroutineContext().ensureActive()
                  output.write(buffer, 0, read)
                  read = input.read(buffer)
                }
              }
            }
          }
          pending.publish()
          true
        } catch (cancellation: CancellationException) {
          pending.discard()
          throw cancellation
        } catch (error: Throwable) {
          pending.discard()
          false
        }

      if (streamed) {
        catalog.invalidate()
        PodcastDownloadResult.COMPLETED
      } else {
        PodcastDownloadResult.FAILED
      }
    }

  fun payloadFor(request: PodcastDownloadRequest): DownloadNotificationPayload =
    DownloadNotificationPayload.single(
      title = request.episodeTitle,
      openDetailId = request.downloadId,
      secondaryLabel = request.podcastTitle,
    )
}
