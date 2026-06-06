package dev.halim.shelfdroid.core.data.screen.podcast

import dev.halim.core.network.response.libraryitem.PodcastEpisode
import dev.halim.shelfdroid.core.database.ProgressEntity
import dev.halim.shelfdroid.core.extensions.toBoolean
import dev.halim.shelfdroid.download.offline.PodcastOfflineRepo
import dev.halim.shelfdroid.helper.Helper
import javax.inject.Inject

class PodcastMapper
@Inject
constructor(private val helper: Helper, private val podcastOfflineRepo: PodcastOfflineRepo) {

  suspend fun mapEpisodes(
    episodes: List<PodcastEpisode>,
    progresses: List<ProgressEntity>,
    podcastTitle: String,
  ): List<Episode> =
    episodes
      .sortedByDescending { it.publishedAt }
      .map { podcastEpisode ->
        val progress = progresses.find { it.episodeId == podcastEpisode.id }

        val downloadId =
          helper.generateDownloadId(podcastEpisode.libraryItemId, podcastEpisode.id)
        val url = helper.generateContentUrl(podcastEpisode.audioTrack.contentUrl)
        val downloadUiState =
          podcastOfflineRepo.episodeDownloadUiState(
            downloadId = downloadId,
            url = url,
            episodeTitle = podcastEpisode.title,
            podcastTitle = podcastTitle,
            serverFilename = podcastEpisode.audioFile.metadata.filename,
          )
        Episode(
          episodeId = podcastEpisode.id,
          title = podcastEpisode.title,
          publishedAt = podcastEpisode.publishedAt?.let { helper.toReadableDate(it) } ?: "",
          progress = progress?.progress?.toFloat() ?: 0f,
          isFinished = progress?.isFinished?.toBoolean() == true,
          download = downloadUiState,
        )
      }
}
