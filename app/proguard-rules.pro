# Las bibliotecas (Media3, Compose, Coil) incluyen sus propias reglas.
-dontwarn org.jetbrains.annotations.**

# jaudiotagger crea los marcos de las etiquetas por reflexión y menciona clases de escritorio.
-keep class org.jaudiotagger.** { *; }
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**
-dontwarn java.beans.**
-dontwarn javax.annotation.**
-dontwarn org.jaudiotagger.**
