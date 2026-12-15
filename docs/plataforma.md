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
| Vista | Funciones `@Composable`, `MainActivity` | El estado y las acciones del ViewModel | Leer o guardar datos: ni preferencias, ni `contentResolver`, ni archivos, ni base de datos |
| ViewModel | `*ViewModel.kt` | Interfaces de `data/` y `playback/` | Compose, `Context`, `Activity` ni nada de la vista |
| Modelo | `data/`, `playback/` | Android y sus bibliotecas | Importar `ui/` |

- El ViewModel recibe sus dependencias por el constructor, como interfaces, para probarlo con dobles.
- Lo que se calcula a partir de los datos (búsqueda, grupo abierto, favoritas) es estado del ViewModel.
- **Se queda en la vista:** lo que abre una ventana del sistema (compartir, abrir un enlace, elegir una foto, confirmar un borrado, pedir un permiso) y el estado solo visual (qué diálogo o menú está abierto).
- **Consultas aceptadas:** la posición de la canción y la cola se preguntan a través del ViewModel en vez de llegar como estado.
- `PlaybackService` nombra `MainActivity` solo para abrir la app desde la notificación. `PlaybackController` manda órdenes al reproductor; no es el controlador de MVC.

## Pruebas

Estándar del perfil `android` del kit:

- **Lógica:** pruebas locales con JUnit en `src/test`. Son la mayoría.
- **Funcionamiento:** Compose Test en `src/androidTest`, sobre la app real en emuladores. Las clases heredan de `AppTest`, que deja la app como recién instalada antes de cada prueba.
- **Sin pausas fijas:** cada paso espera a lo que debe aparecer en pantalla (`waitFor`, `waitGone`), nunca un tiempo elegido a mano.
- **Textos cortados e idiomas:** `ScreenTourTest` guarda una captura de cada pantalla, y las capturas se miran a ojo. Se repite en cada idioma.
- **Matriz:** versiones de Android × pantallas (pequeña, mediana, grande, tableta) × idiomas, con `tools/ui-tests.sh`.
- **Emuladores:** uno por versión, todos a la vez. Se quedan encendidos entre corridas y se apagan al acabar de trabajar.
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

## Errores reales que ya ocurrieron

- **La carátula reemplazada no se veía hasta salir y volver:** al cambiar la clave, el estado conservaba la imagen anterior. Al tocar carátulas se prueba poner, quitar y reemplazar.
- **Un guion se subió lleno de bytes nulos** tras una sesión cortada: antes de cada commit se mira que lo cambiado sea lo esperado.
