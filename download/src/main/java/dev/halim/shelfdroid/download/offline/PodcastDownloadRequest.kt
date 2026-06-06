package dev.halim.shelfdroid.download.offline

import android.content.Intent

/** Everything [PodcastDownloadService] needs to download a single podcast episode. */
data class PodcastDownloadRequest(
  val downloadId: String,
  val podcastTitle: String,
  val episodeTitle: String,
  val serverFilename: String,
  val url: String,
  val secondaryLabel: String = "",
  val mimeType: String? = null,
) {
  val relativePath: String
    get() = ReadableOfflineStorage.podcastRelativePath(podcastTitle, serverFilename)

  fun putInto(intent: Intent) {
    intent.putExtra(EXTRA_DOWNLOAD_ID, downloadId)
    intent.putExtra(EXTRA_PODCAST_TITLE, podcastTitle)
    intent.putExtra(EXTRA_EPISODE_TITLE, episodeTitle)
    intent.putExtra(EXTRA_FILENAME, serverFilename)
    intent.putExtra(EXTRA_URL, url)
    intent.putExtra(EXTRA_SECONDARY_LABEL, secondaryLabel)
    intent.putExtra(EXTRA_MIME_TYPE, mimeType)
  }

  companion object {
    private const val EXTRA_DOWNLOAD_ID = "extra_download_id"
    private const val EXTRA_PODCAST_TITLE = "extra_podcast_title"
    private const val EXTRA_EPISODE_TITLE = "extra_episode_title"
    private const val EXTRA_FILENAME = "extra_filename"
    private const val EXTRA_URL = "extra_url"
    private const val EXTRA_SECONDARY_LABEL = "extra_secondary_label"
    private const val EXTRA_MIME_TYPE = "extra_mime_type"

    fun fromIntent(intent: Intent): PodcastDownloadRequest? {
      val downloadId = intent.getStringExtra(EXTRA_DOWNLOAD_ID) ?: return null
      val url = intent.getStringExtra(EXTRA_URL) ?: return null
      val filename = intent.getStringExtra(EXTRA_FILENAME) ?: return null
      return PodcastDownloadRequest(
        downloadId = downloadId,
        podcastTitle = intent.getStringExtra(EXTRA_PODCAST_TITLE) ?: "",
        episodeTitle = intent.getStringExtra(EXTRA_EPISODE_TITLE) ?: "",
        serverFilename = filename,
        url = url,
        secondaryLabel = intent.getStringExtra(EXTRA_SECONDARY_LABEL) ?: "",
        mimeType = intent.getStringExtra(EXTRA_MIME_TYPE),
      )
    }
  }
}
