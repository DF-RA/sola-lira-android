package io.github.df_ra.solalira.data

/** An audio track on the phone, as delivered by the system index. */
data class Song(
  val id: Long,
  val title: String,
  val artist: String?,
  val album: String?,
  val albumId: Long,
  val durationMs: Long,
  /** Position in the album; MediaStore delivers it as disc × 1000 + track. 0 if unknown. */
  val track: Int = 0,
  /** Folder that contains the file, without a trailing slash. Empty if unknown. */
  val folder: String = "",
  /** File name with its extension. */
  val fileName: String = "",
  /** Genre according to the file or what the app stored; null if unknown. */
  val genre: String? = null,
  val sizeBytes: Long = 0,
  val mimeType: String? = null,
  /** Name of the cover chosen by the user for its album; null if it uses the one in the file. */
  val customCover: String? = null,
) {
  /** Folder and file name: identifies the song even if the system changes its id. */
  val path: String
    get() = if (folder.isEmpty()) fileName else "$folder/$fileName"

  /** The MIME type, or else the extension of the file; null if neither is known. */
  val format: String?
    get() = mimeType ?: if ('.' in fileName) fileName.substringAfterLast('.') else null

  /** The size as shown, such as "3.5 MB"; null if it is not known. */
  val sizeText: String?
    get() = if (sizeBytes > 0) formatSize(sizeBytes) else null

  /** Approximate quality in kbps from the size and the duration; null if either is missing. */
  val bitrateKbps: Long?
    get() = if (sizeBytes <= 0 || durationMs <= 0) null else sizeBytes * 8 / durationMs
}

private fun formatSize(bytes: Long): String =
  if (bytes >= 1024 * 1024) "%.1f MB".format(bytes / (1024.0 * 1024.0)) else "%d KB".format(bytes / 1024)

/** Converts milliseconds to `m:ss`, or `h:mm:ss` beyond one hour. */
fun formatDuration(durationMs: Long): String {
  val totalSeconds = (durationMs.coerceAtLeast(0) + 500) / 1000
  val hours = totalSeconds / 3600
  val minutes = (totalSeconds % 3600) / 60
  val seconds = totalSeconds % 60
  return if (hours > 0) {
    "%d:%02d:%02d".format(hours, minutes, seconds)
  } else {
    "%d:%02d".format(minutes, seconds)
  }
}
