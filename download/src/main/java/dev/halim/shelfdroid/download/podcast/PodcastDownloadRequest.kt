package dev.halim.shelfdroid.download.podcast

import android.content.Intent

/**
 * Everything needed to download one podcast episode into readable shared storage and reproduce the
 * existing notification text. [url] is the fully-resolved (token-bearing) server URL.
 */
data class PodcastDownloadRequest(
  val downloadId: String,
  val url: String,
  val itemId: String,
  val episodeId: String,
  val episodeTitle: String,
  val podcastTitle: String,
  val serverFileName: String,
  val mimeType: String,
) {
  fun putInto(intent: Intent): Intent =
    intent.apply {
      putExtra(EXTRA_DOWNLOAD_ID, downloadId)
      putExtra(EXTRA_URL, url)
      putExtra(EXTRA_ITEM_ID, itemId)
      putExtra(EXTRA_EPISODE_ID, episodeId)
      putExtra(EXTRA_EPISODE_TITLE, episodeTitle)
      putExtra(EXTRA_PODCAST_TITLE, podcastTitle)
      putExtra(EXTRA_FILE_NAME, serverFileName)
      putExtra(EXTRA_MIME_TYPE, mimeType)
    }

  companion object {
    private const val EXTRA_DOWNLOAD_ID = "podcast_download_id"
    private const val EXTRA_URL = "podcast_download_url"
    private const val EXTRA_ITEM_ID = "podcast_download_item_id"
    private const val EXTRA_EPISODE_ID = "podcast_download_episode_id"
    private const val EXTRA_EPISODE_TITLE = "podcast_download_episode_title"
    private const val EXTRA_PODCAST_TITLE = "podcast_download_podcast_title"
    private const val EXTRA_FILE_NAME = "podcast_download_file_name"
    private const val EXTRA_MIME_TYPE = "podcast_download_mime_type"

    fun fromIntent(intent: Intent): PodcastDownloadRequest? {
      val downloadId = intent.getStringExtra(EXTRA_DOWNLOAD_ID) ?: return null
      val url = intent.getStringExtra(EXTRA_URL) ?: return null
      val fileName = intent.getStringExtra(EXTRA_FILE_NAME) ?: return null
      val podcastTitle = intent.getStringExtra(EXTRA_PODCAST_TITLE) ?: return null
      if (fileName.isBlank() || podcastTitle.isBlank()) return null
      return PodcastDownloadRequest(
        downloadId = downloadId,
        url = url,
        itemId = intent.getStringExtra(EXTRA_ITEM_ID).orEmpty(),
        episodeId = intent.getStringExtra(EXTRA_EPISODE_ID).orEmpty(),
        episodeTitle = intent.getStringExtra(EXTRA_EPISODE_TITLE).orEmpty(),
        podcastTitle = podcastTitle,
        serverFileName = fileName,
        mimeType =
          intent.getStringExtra(EXTRA_MIME_TYPE)?.takeIf { it.isNotBlank() }
            ?: ReadablePodcastPath.mimeTypeFor(fileName),
      )
    }
  }
}
