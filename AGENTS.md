# Sola Lira

Reproductor de música para Android, sin publicidad y sin permiso de internet. Kotlin, Jetpack Compose (Material 3) y Media3. Android 8.0 (API 26) o superior.

## Comandos

En Windows, desde Git Bash y en la raíz del proyecto, con `JAVA_HOME` (el JDK de Android Studio) y `ANDROID_HOME` definidos. Al terminar, `./gradlew.bat --stop`: el proceso de Gradle bloquea la carpeta.

| Para | Comando |
|---|---|
| Compilar | `./gradlew.bat assembleDebug` |
| Pruebas locales | `./gradlew.bat testDebugUnitTest` (sin caché: `--rerun-tasks`) |
| Análisis estático | `./gradlew.bat lintDebug` |
| Compilar para las pruebas de pantalla | `./gradlew.bat assembleDebug assembleDebugAndroidTest` |
| Pruebas de pantalla: todas las versiones, pantallas e idiomas | `tools/ui-tests.sh` (abre su ventana de avance) |
| Pruebas de pantalla: solo una parte | `VERSIONS=36 SCREENS="small:480:800:240" LANGS=es tools/ui-tests.sh` |
| Apagar los emuladores, al acabar de trabajar | `tools/ui-tests.sh --stop` |
| APK firmado | `./gradlew.bat assembleRelease` (necesita `keystore.properties`, que no está en el repositorio) |

## Mapa

Código en `app/src/main/kotlin/io/github/df_ra/solalira/`:

- `data/`: canciones, biblioteca, listas, etiquetas, carátulas y los ajustes (tema y vista). Repositorios como interfaces, y las funciones que agrupan, buscan y ordenan.
- `playback/`: el servicio de música, su control desde la app, la cola guardada, el ecualizador y la velocidad.
- `ui/main/`: los dos ViewModel (`MainScreenViewModel` para la biblioteca y la reproducción, `SettingsViewModel` para el tema y la vista), sus fábricas y las pantallas: `MainScreen` y, una por pieza, `LibraryContent`, `LibraryNavigationBar`, `LibraryMenus`, `SongList`, `GroupList`, `PlaylistsTab`, `MiniPlayer`, `NowPlayingScreen`, `LibraryDialogs`, `ExtraScreens` y `Thumbnail`. `ui/theme/`: colores y tipografía.
- `MainActivity.kt` es la única entrada.

Textos en `res/values/` (inglés, base) y `res/values-es/` (español).

## Reglas que valen siempre

1. **MVVM con los datos en un solo sentido.** La pantalla muestra estado y avisa de los toques; no lee ni guarda datos. El detalle, en `docs/plataforma.md`, «Arquitectura».
2. **La app no pide permiso de internet** ni recoge datos.
3. **Todo texto visible va en los dos idiomas.** Vocabulario en español: «Agregar», «Cola», «Aleatorio», «sección», «íconos».
4. **Los nombres con los que se guardan los datos no se cambian** (preferencias, base de datos, carpeta de carátulas): quien actualice perdería lo suyo.
5. `keystore.properties` y la llave de firma no se leen, no se muestran y no se suben.
6. Con un teléfono conectado, toda orden de `adb` lleva `-s <dispositivo>`.

## Ramas y tareas

- Repositorio público en GitHub, sin PR. Rama principal: `master`.
- Cada cambio sale de `master` en una rama con el nombre del tema, se mezcla en local y se hace push. La mezcla la autoriza el usuario.
- Sin gestor de tareas. Mensajes de commit en inglés.
- Versiones `x.y.z`: `z` arreglos y cambios muy pequeños, `y` funciones nuevas, `x` cambios que rompen. Cada versión sube también `versionCode`.

## Documentación para agentes

| Documento | Qué contiene | Cuándo leerlo |
|---|---|---|
| `docs/plataforma.md` | Lenguaje, arquitectura, pruebas y estilo | Al planear, implementar o revisar un cambio |

`docs/` es también la carpeta prevista para la página pública de la política de privacidad (`privacy.html`, `index.html`).
