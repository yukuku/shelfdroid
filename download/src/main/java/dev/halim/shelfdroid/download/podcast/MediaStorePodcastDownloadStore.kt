package dev.halim.shelfdroid.download.podcast

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [PodcastDownloadStore] backed by MediaStore Downloads. Files live under
 * `Download/ShelfDroid/podcasts/<podcast-title>/<server-filename>`, survive an app-data clear, and
 * are rediscovered through exact `RELATIVE_PATH` + `DISPLAY_NAME` queries (ADR 0001). Requires
 * API 29+, which matches the app's minSdk.
 */
@Singleton
class MediaStorePodcastDownloadStore
@Inject
constructor(@ApplicationContext private val context: Context) : PodcastDownloadStore {

  private val resolver: ContentResolver
    get() = context.contentResolver

  private val collection: Uri = MediaStore.Downloads.EXTERNAL_CONTENT_URI

  override fun find(location: PodcastFileLocation): ReadablePodcastEntry? {
    val selection =
      "${MediaStore.Downloads.RELATIVE_PATH}=? AND ${MediaStore.Downloads.DISPLAY_NAME}=?"
    val args = arrayOf(ensureTrailingSlash(location.relativePath), location.displayName)
    return query(selection, args).firstOrNull()
  }

  override fun listAll(): List<ReadablePodcastEntry> {
    val prefix =
      "${ReadablePodcastPath.DOWNLOADS_COLLECTION}/" +
        "${ReadablePodcastPath.SHARED_ROOT}/${ReadablePodcastPath.PODCASTS_DIR}/"
    val selection = "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?"
    return query(selection, arrayOf("$prefix%"))
  }

  override fun delete(location: PodcastFileLocation): Boolean {
    val entry = find(location) ?: return false
    return runCatching { resolver.delete(Uri.parse(entry.uri), null, null) > 0 }.getOrDefault(false)
  }

  override fun create(location: PodcastFileLocation, mimeType: String): PendingPodcastFile? {
    // Drop any stale row so a re-download starts from a clean readable file.
    delete(location)
    val values =
      ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, location.displayName)
        put(MediaStore.Downloads.MIME_TYPE, mimeType)
        put(MediaStore.Downloads.RELATIVE_PATH, ensureTrailingSlash(location.relativePath))
        put(MediaStore.Downloads.IS_PENDING, 1)
      }
    val uri = runCatching { resolver.insert(collection, values) }.getOrNull() ?: return null
    return MediaStorePendingFile(resolver, uri)
  }

  private fun query(selection: String, args: Array<String>): List<ReadablePodcastEntry> {
    val projection =
      arrayOf(
        MediaStore.Downloads._ID,
        MediaStore.Downloads.RELATIVE_PATH,
        MediaStore.Downloads.DISPLAY_NAME,
      )
    val result = mutableListOf<ReadablePodcastEntry>()
    runCatching {
        resolver.query(collection, projection, selection, args, null)?.use { cursor ->
          val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
          val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.RELATIVE_PATH)
          val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
          while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            result.add(
              ReadablePodcastEntry(
                relativePath = cursor.getString(pathCol) ?: "",
                displayName = cursor.getString(nameCol) ?: "",
                uri = ContentUris.withAppendedId(collection, id).toString(),
              )
            )
          }
        }
      }
      .onFailure { return emptyList() }
    return result
  }

  private fun ensureTrailingSlash(path: String): String = if (path.endsWith('/')) path else "$path/"
}

private class MediaStorePendingFile(
  private val resolver: ContentResolver,
  override val uri: Uri,
) : PendingPodcastFile {

  override fun openOutputStream(): OutputStream =
    resolver.openOutputStream(uri) ?: error("Unable to open output stream for $uri")

  override fun publish() {
    val values = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
    resolver.update(uri, values, null, null)
  }

  override fun discard() {
    runCatching { resolver.delete(uri, null, null) }
  }
}
