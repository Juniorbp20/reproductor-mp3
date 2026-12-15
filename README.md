# Reproductor

Reproductor de música local para Android (pensado para Google Pixel), escrito en Kotlin con Jetpack Compose y Media3 (ExoPlayer).

## Funciones

- Lista todas las canciones guardadas en el teléfono (MP3, M4A, FLAC, OGG, WAV…), con carátula, artista y duración.
- Búsqueda por título, artista o álbum.
- Reproducción en segundo plano, con controles en la notificación y en la pantalla de bloqueo.
- Anterior / siguiente, barra de progreso, modo aleatorio y repetición (todas / una).
- Pausa automática al desconectar los auriculares.
- Colores dinámicos de Material You según el fondo de pantalla del Pixel.
- Filtro por carpetas, menú lateral y menú de tres puntos.
- La pantalla principal es Carpetas; el filtro de carpetas se recuerda al cerrar la app.
- Selección múltiple, velocidad de reproducción, deslizar para cambiar de canción y temporizador de apagado.
- Ajustes: tema, colores dinámicos, orden, ocultar audios cortos, pausar al desconectar auriculares, saltar silencios, pantalla encendida y actualizaciones.
- Listas de reproducción propias (crear, renombrar, reordenar arrastrando, quitar canciones) y listas automáticas: Favoritas, Recientes y Más escuchadas.
- Cola de reproducción: ver lo que viene, reordenar arrastrando, quitar, «Reproducir a continuación» y «Añadir a la cola».
- Ecualizador con preajustes del teléfono, bandas ajustables y refuerzo de graves.
- Vistas por Artistas y por Álbumes (con carátulas).
- Continuar donde lo dejó: al abrir la app queda preparada la última canción en el mismo punto.
- Letras guardadas en el archivo (MP3, FLAC, OGG, M4A), con resaltado línea a línea si son sincronizadas (LRC).
- Widget para la pantalla de inicio con carátula y controles.
- Editar etiquetas (título, artista y álbum) dentro del archivo.
- Android Auto: navegar por carpetas, listas, artistas y álbumes desde el coche.
- Importar música: copia a la carpeta Música los archivos de audio elegidos (Descargas, Google Drive, USB…).
- Gestión de archivos: cambiar nombre, mover y eliminar canciones; crear, renombrar y eliminar carpetas (Android pide confirmación).
- Actualización automática: al abrirse, la app busca una versión nueva publicada desde la rama principal y ofrece instalarla.

## Descargar e instalar el APK

1. Desde el Pixel, abra la página de [Releases](../../releases/latest) y descargue `Reproductor.apk`.
2. Ábralo. Si Android lo pide, permita "Instalar aplicaciones desconocidas" para el navegador o la app de Archivos.
3. Al abrir la app, conceda el permiso de **Música y audio**.

Cada cambio enviado al repositorio compila un APK nuevo automáticamente (GitHub Actions). Solo las compilaciones de la rama principal (`main`) se publican como versión estable y las ofrece el actualizador de la app. Como todas las versiones se firman con la misma clave (`keystore/`), las actualizaciones se instalan encima sin perder nada.

## Compilar en su equipo

Abra la carpeta en Android Studio, o ejecute:

```bash
./gradlew assembleRelease
```

El APK queda en `app/build/outputs/apk/release/app-release.apk`.
