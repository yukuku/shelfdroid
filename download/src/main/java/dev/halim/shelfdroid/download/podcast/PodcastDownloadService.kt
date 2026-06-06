package dev.halim.shelfdroid.download.podcast

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Foreground service that performs durable podcast episode downloads into shared storage. It keeps
 * the same `download_channel` foreground notification and posts terminal notifications with text
 * identical to the previous managed-download implementation (PRD #188 constraint).
 */
@AndroidEntryPoint
class PodcastDownloadService : Service() {

  @Inject lateinit var downloader: PodcastEpisodeDownloader

  @Inject lateinit var notifications: PodcastDownloadNotifications

  private val job = SupervisorJob()
  private val scope = CoroutineScope(Dispatchers.IO + job)
  private val active = AtomicInteger(0)

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val request = intent?.let { PodcastDownloadRequest.fromIntent(it) }
    if (request == null) {
      if (active.get() <= 0) stopSelf(startId)
      return START_NOT_STICKY
    }

    val payload = downloader.payloadFor(request)
    startForegroundCompat(notifications.progress(payload, request.downloadId))
    active.incrementAndGet()

    scope.launch {
      try {
        when (downloader.download(request)) {
          PodcastDownloadResult.COMPLETED -> notifications.completed(payload, request.downloadId)
          PodcastDownloadResult.FAILED -> notifications.failed(payload, request.downloadId)
          PodcastDownloadResult.REFUSED -> Unit
        }
      } catch (cancellation: CancellationException) {
        // Service is being torn down; do not surface a failure notification.
      } catch (error: Throwable) {
        notifications.failed(payload, request.downloadId)
      } finally {
        if (active.decrementAndGet() <= 0) {
          ServiceCompat.stopForeground(
            this@PodcastDownloadService,
            ServiceCompat.STOP_FOREGROUND_REMOVE,
          )
          stopSelf()
        }
      }
    }
    return START_NOT_STICKY
  }

  private fun startForegroundCompat(notification: Notification) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ServiceCompat.startForeground(
        this,
        FOREGROUND_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
      )
    } else {
      ServiceCompat.startForeground(this, FOREGROUND_ID, notification, 0)
    }
  }

  override fun onDestroy() {
    job.cancel()
    super.onDestroy()
  }

  companion object {
    private const val FOREGROUND_ID = 4100

    fun start(context: Context, request: PodcastDownloadRequest) {
      val intent = request.putInto(Intent(context, PodcastDownloadService::class.java))
      ContextCompat.startForegroundService(context, intent)
    }
  }
}
