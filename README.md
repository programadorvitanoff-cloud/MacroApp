# MacroApp v2

Aplicación Android para crear y reproducir macros con un panel flotante. Desarrollada con Kotlin, Jetpack Compose y un servicio de accesibilidad.

## Requisitos

- Android 8.0 (API 26) o posterior.
- Para compilar: JDK 17, Android SDK y Gradle 8.10.2.

## Compilar

```sh
gradle assembleDebug
```

El APK de depuración se genera en `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions también compila el proyecto y publica el APK en la sección **Releases** del repositorio después de cada push a `main` o `master`.

## Permiso de accesibilidad

Para registrar y reproducir acciones, Android pide habilitar el servicio de accesibilidad de MacroApp. El servicio recibe eventos de clic y clic prolongado de otras apps, y usa el nombre accesible del elemento, el paquete de la app y sus coordenadas para preparar las macros. El panel flotante se usa para controlar la reproducción.

## Colaborar

¡Las contribuciones son bienvenidas! Puedes hacer un fork, crear una rama con tus cambios y abrir un Pull Request para proponerlos:

1. Haz clic en **Fork** en GitHub.
2. Crea una rama para tu cambio.
3. Sube tus commits a esa rama.
4. Abre un **Pull Request** hacia `main` y describe qué cambiaste.

También puedes abrir un issue para reportar un error o proponer una mejora.
