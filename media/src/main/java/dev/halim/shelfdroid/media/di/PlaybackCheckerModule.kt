package dev.halim.shelfdroid.media.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.halim.shelfdroid.download.podcast.ActivePlaybackChecker
import dev.halim.shelfdroid.media.download.PodcastPlaybackChecker
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackCheckerModule {

  @Binds
  @Singleton
  abstract fun bindActivePlaybackChecker(impl: PodcastPlaybackChecker): ActivePlaybackChecker
}
