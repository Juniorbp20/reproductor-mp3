# Las bibliotecas (Media3, Compose, Coil) incluyen sus propias reglas.
-dontwarn org.jetbrains.annotations.**

# youtubedl-android usa reflexión (Jackson) para leer la información de yt-dlp.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn java.beans.**
-dontwarn org.apache.commons.compress.**
