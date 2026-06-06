package dev.halim.shelfdroid.download.offline

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.NotificationUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import dev.halim.shelfdroid.download.DownloadNotificationPayload
import dev.halim.shelfdroid.download.R
import dev.halim.shelfdroid.download.ShelfDownloadService.Companion.DOWNLOAD_NOTIFICATION_CHANNEL_ID
import dev.halim.shelfdroid.helper.Helper
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service that downloads a podcast episode into readable shared storage (ADR 0001).
 *
 * It replaces the Media3 download path for podcasts but deliberately reuses the same notification
 * channel, icons and [DownloadNotificationHelper] terminal notifications so the user-visible text
 * stays identical to the pre-migration implementation.
 */
@UnstableApi
@AndroidEntryPoint
class PodcastDownloadService : Service() {

  @Inject lateinit var repo: PodcastOfflineRepo

  @Inject lateinit var store: PodcastDownloadStore

  @Inject lateinit var notificationHelper: DownloadNotificationHelper

  @Inject lateinit var helper: Helper

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val activeTitles = ConcurrentHashMap<String, String>()
  private val jobs = ConcurrentHashMap<String, Job>()
  private val activeCount = AtomicInteger(0)
  private var terminalNotificationId = TERMINAL_NOTIFICATION_BASE_ID

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val request = intent?.let { PodcastDownloadRequest.fromIntent(it) }
    if (request == null) {
      stopIfIdle()
      return START_NOT_STICKY
    }

    NotificationUtil.createNotificationChannel(
      this,
      DOWNLOAD_NOTIFICATION_CHANNEL_ID,
      R.string.downloads,
      0,
      NotificationUtil.IMPORTANCE_LOW,
    )

    val relative = request.relativePath
    activeTitles[relative] = request.episodeTitle
    activeCount.incrementAndGet()
    startForegroundCompat(buildProgressNotification())

    jobs[relative] = serviceScope.launch { runDownload(request) }
    return START_NOT_STICKY
  }

  private suspend fun runDownload(request: PodcastDownloadRequest) {
    val relative = request.relativePath
    try {
      repo.onProgress(relative)

      // Destructive replacement before re-download, unless the file is being played (ADR 0001).
      if (!repo.isPlaying(request.podcastTitle, request.serverFilename)) {
        store.delete(request.podcastTitle, request.serverFilename)
      }

      val uri = store.createPending(request.podcastTitle, request.serverFilename, request.mimeType)
      val success = if (uri != null) downloadTo(uri, request.url) else false

      if (success && uri != null) {
        store.markComplete(uri)
        repo.onCompleted(relative)
        showTerminalNotification(request, completed = true)
      } else {
        if (uri != null) store.deleteUri(uri)
        repo.onFailed(relative)
        showTerminalNotification(request, completed = false)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      repo.onFailed(relative)
      showTerminalNotification(request, completed = false)
    } finally {
      activeTitles.remove(relative)
      jobs.remove(relative)
      if (activeCount.decrementAndGet() <= 0) {
        stopIfIdle()
      } else {
        NotificationUtil.setNotification(
          this,
          FOREGROUND_NOTIFICATION_ID,
          buildProgressNotification(),
        )
      }
    }
  }

  private suspend fun downloadTo(uri: Uri, url: String): Boolean =
    withContext(Dispatchers.IO) {
      var connection: HttpURLConnection? = null
      try {
        connection =
          (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            connect()
          }

        if (connection.responseCode !in 200..299) {
          return@withContext false
        }

        val output = store.openOutputStream(uri) ?: return@withContext false

        connection.inputStream.use { input ->
          output.use { sink ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
              if (!isActive) throw CancellationException("Download cancelled")
              val read = input.read(buffer)
              if (read == -1) break
              sink.write(buffer, 0, read)
            }
            sink.flush()
          }
        }
        true
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        false
      } finally {
        connection?.disconnect()
      }
    }

  private fun buildProgressNotification(): Notification {
    val message = activeTitles.values.joinToString(separator = "\n")
    val title = getString(androidx.media3.exoplayer.R.string.exo_download_downloading)
    return NotificationCompat.Builder(this, DOWNLOAD_NOTIFICATION_CHANNEL_ID)
      .setSmallIcon(R.drawable.download)
      .setContentTitle(title)
      .setContentText(message)
      .setStyle(NotificationCompat.BigTextStyle().bigText(message))
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setShowWhen(false)
      .setProgress(0, 0, true)
      .build()
  }

  private fun showTerminalNotification(request: PodcastDownloadRequest, completed: Boolean) {
    val payload =
      DownloadNotificationPayload.single(
        title = request.episodeTitle,
        openDetailId = request.downloadId,
        secondaryLabel = request.secondaryLabel.ifBlank { null },
      )
    val pendingIntent = helper.createOpenDetailIntent(request.downloadId, this)
    val notification =
      if (completed) {
        notificationHelper.buildDownloadCompletedNotification(
          this,
          R.drawable.download_done,
          pendingIntent,
          payload.terminalDisplayText(),
        )
      } else {
        notificationHelper.buildDownloadFailedNotification(
          this,
          R.drawable.download_failed,
          pendingIntent,
          payload.terminalDisplayText(),
        )
      }
    NotificationUtil.setNotification(this, terminalNotificationId++, notification)
  }

  private fun startForegroundCompat(notification: Notification) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        FOREGROUND_NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
      )
    } else {
      startForeground(FOREGROUND_NOTIFICATION_ID, notification)
    }
  }

  private fun stopIfIdle() {
    if (activeCount.get() <= 0) {
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
    }
  }

  override fun onDestroy() {
    serviceScope.cancel()
    // Downloads in flight are cancelled with the scope; surface that to the UI so it does not
    // stay stuck in the "downloading" state.
    activeTitles.keys.forEach { relative -> repo.onFailed(relative) }
    super.onDestroy()
  }

  companion object {
    const val FOREGROUND_NOTIFICATION_ID = 1001
    private const val TERMINAL_NOTIFICATION_BASE_ID = 2000
    private const val CONNECT_TIMEOUT_MS = 30_000
    private const val READ_TIMEOUT_MS = 30_000

    fun start(context: Context, request: PodcastDownloadRequest) {
      val intent = Intent(context, PodcastDownloadService::class.java)
      request.putInto(intent)
      context.startForegroundService(intent)
    }
  }
}
