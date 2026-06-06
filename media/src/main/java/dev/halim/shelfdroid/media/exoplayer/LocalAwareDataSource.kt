package dev.halim.shelfdroid.media.exoplayer

import android.content.ContentResolver
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Routes playback to the right [DataSource] by URI scheme: downloaded podcast episodes live in
 * shared storage and are played from their `content://`/`file://` URIs, while everything else streams
 * (and is cached) over HTTP. This lets durable shared-storage downloads (ADR 0001) be the source of
 * truth for offline podcast playback without caching the local copy a second time.
 */
@OptIn(UnstableApi::class)
class LocalAwareDataSource(
  private val httpDataSourceFactory: DataSource.Factory,
  private val localDataSourceFactory: DataSource.Factory,
) : DataSource {

  private val transferListeners = CopyOnWriteArrayList<TransferListener>()
  private var delegate: DataSource? = null

  override fun addTransferListener(transferListener: TransferListener) {
    transferListeners.add(transferListener)
  }

  override fun open(dataSpec: DataSpec): Long {
    val scheme = dataSpec.uri.scheme
    val isLocal =
      scheme == ContentResolver.SCHEME_CONTENT || scheme == ContentResolver.SCHEME_FILE
    val source =
      (if (isLocal) localDataSourceFactory else httpDataSourceFactory).createDataSource()
    transferListeners.forEach { source.addTransferListener(it) }
    delegate = source
    return source.open(dataSpec)
  }

  override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
    requireDelegate().read(buffer, offset, length)

  override fun getUri(): Uri? = delegate?.uri

  override fun getResponseHeaders(): Map<String, List<String>> =
    delegate?.responseHeaders ?: emptyMap()

  override fun close() {
    delegate?.close()
    delegate = null
  }

  private fun requireDelegate(): DataSource =
    delegate ?: throw IllegalStateException("LocalAwareDataSource.read() called before open()")

  class Factory(
    private val httpDataSourceFactory: DataSource.Factory,
    private val localDataSourceFactory: DataSource.Factory,
  ) : DataSource.Factory {
    override fun createDataSource(): DataSource =
      LocalAwareDataSource(httpDataSourceFactory, localDataSourceFactory)
  }
}
