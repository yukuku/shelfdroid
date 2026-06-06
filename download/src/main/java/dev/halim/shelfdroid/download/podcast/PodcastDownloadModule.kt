package dev.halim.shelfdroid.download.podcast

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PodcastDownloadModule {

  @Binds
  @Singleton
  abstract fun bindPodcastDownloadStore(
    impl: MediaStorePodcastDownloadStore
  ): PodcastDownloadStore
}
