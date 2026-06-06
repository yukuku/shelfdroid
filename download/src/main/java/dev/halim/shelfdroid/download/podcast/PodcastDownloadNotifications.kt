package dev.halim.shelfdroid.download.podcast

import android.annotation.SuppressLint
import android.app.Notification
import android.content.Context
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.NotificationUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.halim.shelfdroid.download.DownloadNotificationPayload
import dev.halim.shelfdroid.download.R
import dev.halim.shelfdroid.download.ShelfDownloadService.Companion.DOWNLOAD_NOTIFICATION_CHANNEL_ID
import dev.halim.shelfdroid.helper.Helper
import javax.inject.Inject

/**
 * Builds podcast download notifications. Terminal notifications reuse Media3's
 * [DownloadNotificationHelper] and the in-progress notification mirrors the existing progress
 * builder, both driven by [DownloadNotificationPayload] text on the same `download_channel`. This
 * keeps the user-visible in-progress, terminal and channel text identical to the pre-migration
 * managed-download implementation (PRD #188 constraint).
 */
@SuppressLint("UnsafeOptInUsageError")
@OptIn(UnstableApi::class)
class PodcastDownloadNotifications
@Inject
constructor(
  @ApplicationContext private val context: Context,
  private val notificationHelper: DownloadNotificationHelper,
  private val helper: Helper,
) {

  init {
    // Media3's DownloadService normally owns this channel; create it defensively so podcast
    // downloads keep the same "Downloads" channel name even if that service has not started yet.
    NotificationUtil.createNotificationChannel(
      context,
      DOWNLOAD_NOTIFICATION_CHANNEL_ID,
      R.string.downloads,
      0,
      NotificationUtil.IMPORTANCE_LOW,
    )
  }

  fun progress(payload: DownloadNotificationPayload, downloadId: String): Notification =
    NotificationCompat.Builder(context, DOWNLOAD_NOTIFICATION_CHANNEL_ID)
      .setSmallIcon(R.drawable.download)
      .setContentText(payload.displayTitle())
      .setStyle(NotificationCompat.BigTextStyle().bigText(payload.displayTitle()))
      .setContentIntent(
        helper.createOpenDetailIntent(payload.openDetailTargetId(downloadId), context)
      )
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setShowWhen(false)
      .setProgress(0, 0, true)
      .build()

  fun completed(payload: DownloadNotificationPayload, downloadId: String) {
    val notification =
      notificationHelper.buildDownloadCompletedNotification(
        context,
        R.drawable.download_done,
        helper.createOpenDetailIntent(payload.openDetailTargetId(downloadId), context),
        payload.terminalDisplayText(),
      )
    NotificationUtil.setNotification(context, notificationId(downloadId), notification)
  }

  fun failed(payload: DownloadNotificationPayload, downloadId: String) {
    val notification =
      notificationHelper.buildDownloadFailedNotification(
        context,
        R.drawable.download_failed,
        helper.createOpenDetailIntent(payload.openDetailTargetId(downloadId), context),
        payload.terminalDisplayText(),
      )
    NotificationUtil.setNotification(context, notificationId(downloadId), notification)
  }

  private fun notificationId(downloadId: String): Int =
    BASE_TERMINAL_NOTIFICATION_ID + (downloadId.hashCode() and 0x7FFFFF)

  companion object {
    private const val BASE_TERMINAL_NOTIFICATION_ID = 2000
  }
}
