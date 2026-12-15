# Reproductor

Reproductor de música local para Android (pensado para Google Pixel), escrito en Kotlin con Jetpack Compose y Media3 (ExoPlayer).

## Funciones

- Lista todas las canciones guardadas en el teléfono (MP3, M4A, FLAC, OGG, WAV…), con carátula, artista y duración.
- Búsqueda por título, artista o álbum.
- Reproducción en segundo plano, con controles en la notificación y en la pantalla de bloqueo.
- Anterior / siguiente, barra de progreso, modo aleatorio y repetición (todas / una).
- Pausa automática al desconectar los auriculares.
- Colores dinámicos de Material You según el fondo de pantalla del Pixel.

## Descargar e instalar el APK

1. Desde el Pixel, abra la página de [Releases](../../releases/latest) y descargue `Reproductor.apk`.
2. Ábralo. Si Android lo pide, permita "Instalar aplicaciones desconocidas" para el navegador o la app de Archivos.
3. Al abrir la app, conceda el permiso de **Música y audio**.

Cada cambio enviado al repositorio compila un APK nuevo automáticamente (GitHub Actions). Como todas las versiones se firman con la misma clave (`keystore/`), las actualizaciones se instalan encima sin perder nada.

## Compilar en su equipo

Abra la carpeta en Android Studio, o ejecute:

```bash
./gradlew assembleRelease
```

El APK queda en `app/build/outputs/apk/release/app-release.apk`.
