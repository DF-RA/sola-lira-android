package io.github.dfra.reproductor.data

/** Una pista de audio del teléfono, tal como la entrega el índice del sistema. */
data class Song(
  val id: Long,
  val title: String,
  val artist: String?,
  val album: String?,
  val albumId: Long,
  val durationMs: Long,
  /** Posición en el álbum; MediaStore la entrega como disco × 1000 + pista. 0 si no se sabe. */
  val track: Int = 0,
  /** Carpeta que contiene el archivo, sin barra final. Vacía si no se sabe. */
  val folder: String = "",
  /** Nombre del archivo con su extensión. */
  val fileName: String = "",
  /** Género según el archivo o lo guardado en la app; null si no se sabe. */
  val genre: String? = null,
  val sizeBytes: Long = 0,
  val mimeType: String? = null,
  /** Nombre de la carátula elegida por el usuario para su álbum; null si usa la del archivo. */
  val customCover: String? = null,
) {
  /** Carpeta y nombre de archivo: identifica la canción aunque el sistema le cambie el id. */
  val path: String
    get() = if (folder.isEmpty()) fileName else "$folder/$fileName"
}

/** Convierte milisegundos a `m:ss`, o `h:mm:ss` si pasa de una hora. */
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
