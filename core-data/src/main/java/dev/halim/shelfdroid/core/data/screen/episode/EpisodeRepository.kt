package dev.halim.shelfdroid.core.data.screen.episode

import dev.halim.core.network.response.libraryitem.Podcast
import dev.halim.shelfdroid.core.data.GenericState
import dev.halim.shelfdroid.core.data.response.LibraryItemRepo
import dev.halim.shelfdroid.core.data.response.ProgressRepo
import dev.halim.shelfdroid.core.extensions.toBoolean
import dev.halim.shelfdroid.download.offline.PodcastOfflineRepo
import dev.halim.shelfdroid.helper.Helper
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.Json

class EpisodeRepository
@Inject
constructor(
  private val libraryItemRepo: LibraryItemRepo,
  private val progressRepo: ProgressRepo,
  private val podcastOfflineRepo: PodcastOfflineRepo,
  private val helper: Helper,
) {
  fun item(itemId: String, episodeId: String): Flow<EpisodeUiState> {
    val podcastFlow = libraryItemRepo.flowById(itemId)
    val progressFlow = progressRepo.flowEpisodeById(episodeId)

    return combine(podcastFlow, progressFlow, podcastOfflineRepo.changes) { podcast, progress, _ ->
      podcast
        ?.takeIf { it.isBook.toBoolean().not() }
        ?.let {
          val media = Json.decodeFromString<Podcast>(podcast.media)

          val episode =
            media.episodes.find { it.id == episodeId }
              ?: return@combine EpisodeUiState(
                state = GenericState.Failure("Failed to find episode")
              )

          val description = episode.description ?: ""

          val progress = progress?.progress?.toFloat() ?: 0f
          val formattedProgress = String.format(Locale.getDefault(), "%.0f", progress * 100)
          val publishedAt = episode.publishedAt?.let { helper.toReadableDate(it) } ?: ""

          val downloadId = helper.generateDownloadId(itemId, episodeId)
          val url = helper.generateContentUrl(episode.audioTrack.contentUrl)
          val downloadUiState =
            podcastOfflineRepo.episodeDownloadUiState(
              downloadId = downloadId,
              url = url,
              episodeTitle = episode.title,
              podcastTitle = podcast.title,
              serverFilename = episode.audioFile.metadata.filename,
            )

          EpisodeUiState(
            state = GenericState.Success,
            title = episode.title,
            podcast = podcast.title,
            publishedAt = publishedAt,
            cover = podcast.cover,
            description = description,
            progress = formattedProgress,
            download = downloadUiState,
          )
        } ?: EpisodeUiState(state = GenericState.Failure("Failed to fetch Podcast"))
    }
  }
}
