# Plataforma

## Perfiles del kit que aplican

`android`

## Lenguaje

- Kotlin, Jetpack Compose (Material 3), Navigation 3 y Media3. `minSdk` 26, `targetSdk` 36.
- Una función de Android más nueva que la API 26 se usa solo tras comprobar `Build.VERSION.SDK_INT`.
- La ausencia de una etiqueta es `null`; el texto «desconocido» lo pone la pantalla.

## Arquitectura

MVVM con los datos en un solo sentido: el estado baja a la pantalla y los toques suben al ViewModel.

| Parte | Dónde | Puede usar | No puede |
|---|---|---|---|
| Vista | Funciones `@Composable`, `MainActivity` | El estado y las acciones del ViewModel | Leer o guardar datos: ni preferencias, ni `contentResolver` (salvo para pedir al sistema la confirmación de borrado), ni archivos, ni base de datos. Buscar, filtrar, agrupar o transformar datos de la biblioteca o de las listas |
| ViewModel | `*ViewModel.kt` | Interfaces de `data/` y `playback/` | Compose, `Context`, `Activity` ni nada de la vista |
| Modelo | `data/`, `playback/` | Android y sus bibliotecas | Importar `ui/` |

- El ViewModel recibe sus dependencias por el constructor, como interfaces, para probarlo con dobles.
- **La vista no calcula.** Ninguna función de la vista busca, filtra, agrupa ni transforma datos de la biblioteca o de las listas: cada dato llega hecho, como estado del ViewModel.
  - Los estados son la búsqueda, el grupo abierto con su lista, las favoritas, las listas con sus canciones, y la canción actual con su marca de favorita.
  - La búsqueda, las favoritas, las listas y la canción actual combinan solo lo que necesitan: un cambio del reproductor no repite la búsqueda y marcar una favorita no rehace las listas. El grupo abierto también sigue a todas las listas, porque puede ser una.
  - Los modelos de `data/` ofrecen lo ya calculado (`Library.genreNames`, `SongGroup.sharedGenre`, `Song.bitrateKbps`, `Song.sizeText`); la vista solo lo lee, y el texto «desconocido» lo pone ella.
- **Tipo de grupo.**
  - `SongGroup.kind` (`GroupKind`: álbum, artista, género, carpeta, lista, favoritas, ocultas y duplicadas) es un parámetro obligatorio que pone quien construye el grupo: `data/`, y el ViewModel para las favoritas de antes de cargar la biblioteca (`NO_FAVORITES`).
  - La vista decide por el tipo qué mostrar: el nombre «desconocido», el mensaje de lista vacía y las opciones de los menús. Donde elige entre varios tipos usa un `when` completo sin `else`, que no compila hasta tratar un tipo nuevo. Nunca lee el texto de la clave.
  - La clave es lo que se guarda y con lo que se navega (`onGroupClick`, `SavedStateHandle`), y no cambia. Los menús que abren «Duplicadas» y «Ocultas» pasan su clave.
  - `resolveGroup` no devuelve las favoritas: se muestran como sección, nunca como grupo abierto por clave.
- **Quién monta las dependencias:** `ViewModelFactories.kt`. La vista y `MainActivity` piden el ViewModel a esa fábrica y no construyen repositorios.
- **Ajustes (tema y vista): un solo estado por proceso.**
  - `PreferencesSettingsRepository.shared` devuelve siempre el mismo objeto, que se crea la primera vez que se pide.
  - Puede haber dos `MainActivity` vivas a la vez; con una copia por actividad, la vieja guardaba sus valores encima de lo que había elegido la nueva.
  - Un cambio de vista se pide como función sobre las opciones vigentes (`updateView`), nunca como las opciones completas.
- **Álbum que espera la foto elegida.**
  - Se guarda en el estado guardado del ViewModel (`SavedStateHandle`) y solo con su clave (`album:…`), nunca con sus canciones: ese estado viaja por Binder, con un límite de alrededor de 1 MB. Medido con 10.000 canciones: guardar sus rutas ocupaba 1,44 MB, y la clave sola, 84 bytes. Nadie vio que la app se cerrara por eso.
  - Así la foto se aplica aunque Android destruya la actividad o el proceso con el selector abierto.
  - La imagen se copia en cuanto llega, salvo que otro cambio de carátula esté en curso, porque el permiso para leerla dura poco. Se aplica al álbum cuando la biblioteca está cargada.
  - Si la carga falla o el álbum ya no existe, no cambia nada y se borran las copias sin uso.
  - Cuando un cambio se aplica, la cola se refresca antes de borrar imágenes, porque puede seguir apuntando a la que se reemplazó o se quitó. Si la biblioteca no carga, faltan las canciones con que refrescar la cola: no se borra nada y las imágenes quedan para el siguiente cambio.
  - Los cambios de carátula van de uno en uno dentro de cada ViewModel.
  - Límite aceptado: si la clave del álbum cambia con el selector abierto (un álbum partido en dos que gana una canción al reindexar), la foto se descarta.
- **Se queda en la vista:** lo que abre una ventana del sistema (compartir, abrir un enlace, elegir una foto, confirmar un borrado, pedir un permiso) y el estado solo visual (qué diálogo o menú está abierto).
- **Consultas aceptadas:**
  - La posición de la canción y la cola se preguntan a través del ViewModel en vez de llegar como estado.
  - Las carátulas, igual: se piden por tamaño y según se desplaza la lista, y una imagen no es estado que se comparta; por eso `ScreenActions` tiene `cachedArtwork` y `loadArtwork`, y el ViewModel puede nombrar `Bitmap`.
  - La vista pide una carátula con `ArtworkRequest`: la canción, el tamaño, de quién es (`CoverOwner.Album` o `CoverOwner.Song`) y el nombre de la elegida, si hay. La clave de memoria la forma `ArtworkRepository` con eso: dueño y tamaño, o nombre y tamaño si es una elegida.
  - Una petición sin dueño se lee siempre y no se guarda: es la carátula grande de «Reproduciendo». Las filas y la cuadrícula piden la carátula de su álbum; el reproductor pequeño, la de su canción.
  - El corazón de cada fila (`song.path in rows.favorites`) es una consulta a un conjunto ya hecho (`PlaylistData.favoritePaths`): pasarlo hecho a cada fila obligaría a rehacer las listas con cada favorita.
  - La marca de «sonando» de cada fila (`song.id == rows.currentSongId`) es del mismo tipo: una comparación con un dato ya hecho.
  - Consecuencia aceptada: los estados calculados pueden llegar un fotograma después que `uiState`.
- **Notificación del reproductor.**
  - `PlaybackService` nombra `MainActivity` solo para abrir la app desde la notificación, con el mismo intent que el lanzador (`openAppIntent`): vuelve a la app abierta tal como estaba y, si está cerrada, la abre.
  - `MainActivity` es `singleTop`: con ella arriba de su tarea, tocar la notificación no apila otra copia, se abriera la app como se abriera.
  - Medido y sin arreglo: en Android 8 y 10, si la app se abrió con el intent del instalador (lleva `package`) y encima está el selector de archivos, tocar la notificación abre una segunda copia; en Android 16 no. Ninguna prueba automática lo cubre.
  - `PlaybackController` manda órdenes al reproductor; no es el controlador de MVC.

## Pruebas

Estándar del perfil `android` del kit:

- **Lógica:** pruebas locales con JUnit en `src/test`. Son la mayoría.
- **Funcionamiento:** Compose Test en `src/androidTest`, sobre la app real en emuladores. Las clases heredan de `AppTest`, que deja la app como recién instalada antes de cada prueba.
- **Sin pausas fijas:** cada paso espera a lo que debe aparecer en pantalla (`waitFor`, `waitGone`), nunca un tiempo elegido a mano.
- **Textos cortados e idiomas:** `ScreenTourTest` guarda una captura de cada pantalla, y las capturas se miran a ojo. Se repite en cada idioma.
- **Matriz:** versiones de Android × pantallas (pequeña, mediana, grande, tableta) × idiomas, con `tools/ui-tests.sh`.
- **Emuladores:** uno por versión e idioma (8), todos a la vez, abiertos en solo lectura: lo que escriben dura hasta apagarlos. Se quedan encendidos entre corridas y se apagan al acabar de trabajar.
- **Avance:** lo muestra la ventana que abre el propio programa. No se sustituye por avisos en el chat ni se desactiva.
- **Una prueba nueva** lleva su nombre en español en `tools/ui-tests-labels.es.json`.
- **Cuándo:** una parte de la matriz mientras se desarrolla; completa antes de entregar una versión.

- **Nombres:** `qué_hace_enQuéCaso`, en inglés. Los dobles se escriben a mano; no hay biblioteca de mocks.
- Las pruebas de pantalla usan la música de prueba que copia `tools/ui-tests.sh`.

## Estilo y estructura del código

- Código, comentarios, nombres de archivo y commits en inglés. Esta documentación, en español.
- Sangría de dos espacios. Un comentario explica el porqué, no lo que ya dice el código.

## Datos que no se renombran

Preferencias `settings` (`theme`, `view_nav`, `view_density`, `view_albums`, `view_labels`, `view_music_menu`), `queue`, `equalizer` y `playback`; base de datos `playlists.db`; carpeta `covers`.

## Fallos conocidos

- **En Android 8, «Actualizar biblioteca» no muestra música copiada a una carpeta nueva.** Es anterior al cambio a MVVM: se midió igual en la 1.2.0. `AppFlowTest.newMusic_appearsAfterUpdatingTheLibrary` lo salta antes de Android 10. En Android 9 no se midió (no hay emulador de esa versión).

## Errores reales que ya ocurrieron

- **La carátula reemplazada no se veía hasta salir y volver:** al cambiar la clave, el estado conservaba la imagen anterior. Al tocar carátulas se prueba poner, quitar y reemplazar.
- **Los ajustes se pisaban entre dos copias de la app:** la notificación abría una segunda `MainActivity` y cada una tenía su copia de los ajustes; la vieja borraba lo que la nueva guardó (COMPACT volvía a COMFORTABLE). Al tocar ajustes o lo que abre la app, se prueba con dos actividades vivas.
- **Un guion se subió lleno de bytes nulos** tras una sesión cortada: antes de cada commit se mira que lo cambiado sea lo esperado.
