package io.github.dfra.reproductor.data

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
}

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
