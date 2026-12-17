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
- Control opcional de canciones con una pulsación de 600 ms de Vol+ o Vol−; requiere activar manualmente el servicio de accesibilidad de Android.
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

## Control de canciones con los botones de volumen

En Ajustes › Reproducción active «Controlar canciones con botones de volumen» y, desde el enlace de esa pantalla, habilite «Control de canciones con botones de volumen» en los ajustes de Accesibilidad de Android. Android exige que el usuario autorice este servicio; puede desactivarlo allí o apagar la opción de la aplicación. El servicio no consulta el contenido de la pantalla ni procesa eventos de accesibilidad: solo solicita filtrar las teclas físicas de volumen. La función viene desactivada.

Si Android 13 o posterior muestra «A la app se le negó el acceso» al intentar habilitar el servicio, abra la ficha de la app desde «Permitir ajustes restringidos» en Ajustes de Reproducción. En la pantalla de información de la app, abra el menú ⋮ y elija «Permitir ajustes restringidos», confirme si Android lo solicita y vuelva a Accesibilidad para activar el servicio. Esto es una protección de Android para aplicaciones descargadas; el reproductor no puede concederse ese permiso automáticamente.

Con música reproduciéndose, mantener Vol+ o Vol− 600 ms solicita la pista siguiente o anterior. Una pulsación breve ajusta el volumen de música. Con el reproductor pausado o detenido las teclas no se interceptan. En Android 10 o superior se dejan pasar las teclas identificadas por el sistema como procedentes de un dispositivo de entrada externo; los controles Bluetooth que no se entreguen como teclas de volumen siguen su ruta habitual.

Android no garantiza que las teclas de volumen se entreguen a un servicio de accesibilidad en todos los estados de energía, dispositivos o versiones; la documentación de `AccessibilityService.onKeyEvent` solo garantiza filtrado antes de que Android distribuya los eventos que sí llegan al servicio. `MediaSessionService` por sí solo no proporciona captura global de teclas. Por eso el funcionamiento con pantalla bloqueada/apagada, en Pixel y con accesorios debe verificarse en dispositivos físicos; no se afirma como garantizado. Sin autorización del servicio, en pausa o detenido, se conserva el comportamiento normal del volumen.

El proyecto mantiene `minSdk 26` (Android 8.0) y `targetSdk 35`; en versiones y capas de fabricante compatibles con ese nivel sigue aplicando la limitación anterior. La compatibilidad con la API no equivale a garantía de entrega de teclas con la pantalla apagada.

## Verificación manual en un dispositivo Android

Las pruebas de pulsación física, bloqueo, pantalla apagada, bolsillo, auriculares y Bluetooth requieren dispositivos reales. Verifique Vol+/Vol− breve y largo, que cada pulsación larga cambie una sola pista y no altere el volumen, y que en pausa/detenido el volumen funcione normalmente. No se consideran pruebas realizadas por compilar el APK; consulte los resultados de CI para las validaciones automatizadas disponibles.

## Compilar en su equipo

Abra la carpeta en Android Studio, o ejecute:

```bash
./gradlew assembleRelease
```

El APK queda en `app/build/outputs/apk/release/app-release.apk`.
