package dev.halim.shelfdroid.download.offline

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * MediaStore-backed access to podcast episode downloads stored in shared storage under
 * `Download/ShelfDroid/podcasts/<podcast-title>/<server-filename>` (ADR 0001).
 *
 * Files live in the shared Downloads collection so they survive app-data clear, which also means
 * after a clear we can rediscover them by exact relative path ([find]) or by a best-effort scan of
 * the whole `ShelfDroid` tree ([scanAll]).
 */
@Singleton
class PodcastDownloadStore @Inject constructor(@ApplicationContext private val context: Context) {

  private val resolver: ContentResolver
    get() = context.contentResolver

  private val collection: Uri
    get() = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

  /** A completed episode file present in shared storage. */
  data class Stored(val uri: Uri, val relativePath: String, val displayName: String)

  /**
   * MediaStore stores `RELATIVE_PATH` rooted at the primary directory (e.g. `Download/`) and with a
   * trailing slash, e.g. `Download/ShelfDroid/podcasts/My Podcast/`.
   */
  private fun storeRelativeDir(podcastTitle: String): String =
    "${Environment.DIRECTORY_DOWNLOADS}/${ReadableOfflineStorage.podcastRelativeDir(podcastTitle)}/"

  private fun storeTreePrefix(): String =
    "${Environment.DIRECTORY_DOWNLOADS}/${ReadableOfflineStorage.ROOT}/${ReadableOfflineStorage.PODCASTS}/%"

  /** Exact expected-path lookup for a completed episode download. */
  fun find(podcastTitle: String, serverFilename: String): Uri? {
    val displayName = ReadableOfflineStorage.sanitizeFileName(serverFilename)
    val relativeDir = storeRelativeDir(podcastTitle)
    val projection = arrayOf(MediaStore.Downloads._ID)
    val selection =
      "${MediaStore.Downloads.RELATIVE_PATH}=? AND ${MediaStore.Downloads.DISPLAY_NAME}=? AND " +
        "${MediaStore.Downloads.IS_PENDING}=0"
    val args = arrayOf(relativeDir, displayName)
    resolver.query(collection, projection, selection, args, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID))
        return ContentUris.withAppendedId(collection, id)
      }
    }
    return null
  }

  /** Best-effort scan of the whole `ShelfDroid/podcasts` tree for rediscovery after app-data clear. */
  fun scanAll(): List<Stored> {
    val projection =
      arrayOf(
        MediaStore.Downloads._ID,
        MediaStore.Downloads.RELATIVE_PATH,
        MediaStore.Downloads.DISPLAY_NAME,
      )
    val selection = "${MediaStore.Downloads.RELATIVE_PATH} LIKE ? AND ${MediaStore.Downloads.IS_PENDING}=0"
    val args = arrayOf(storeTreePrefix())
    val result = mutableListOf<Stored>()
    resolver.query(collection, projection, selection, args, null)?.use { cursor ->
      val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
      val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads.RELATIVE_PATH)
      val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
      while (cursor.moveToNext()) {
        val id = cursor.getLong(idColumn)
        val path = cursor.getString(pathColumn) ?: continue
        val name = cursor.getString(nameColumn) ?: continue
        result.add(Stored(ContentUris.withAppendedId(collection, id), path, name))
      }
    }
    return result
  }

  /** Creates a pending MediaStore entry to download into and returns its content URI. */
  fun createPending(podcastTitle: String, serverFilename: String, mimeType: String?): Uri? {
    val values =
      ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, ReadableOfflineStorage.sanitizeFileName(serverFilename))
        put(
          MediaStore.Downloads.RELATIVE_PATH,
          "${Environment.DIRECTORY_DOWNLOADS}/${ReadableOfflineStorage.podcastRelativeDir(podcastTitle)}",
        )
        if (!mimeType.isNullOrBlank()) put(MediaStore.Downloads.MIME_TYPE, mimeType)
        put(MediaStore.Downloads.IS_PENDING, 1)
      }
    return resolver.insert(collection, values)
  }

  fun openOutputStream(uri: Uri): OutputStream? = resolver.openOutputStream(uri)

  /** Publishes a previously pending entry so it becomes visible as a completed download. */
  fun markComplete(uri: Uri) {
    val values = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
    resolver.update(uri, values, null, null)
  }

  fun deleteUri(uri: Uri) {
    runCatching { resolver.delete(uri, null, null) }
  }

  /** Deletes the completed episode file (if any). Returns true when something was removed. */
  fun delete(podcastTitle: String, serverFilename: String): Boolean {
    val uri = find(podcastTitle, serverFilename) ?: return false
    deleteUri(uri)
    return true
  }
}
