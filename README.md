# MacroApp para Android

Aplicación de macros táctiles con un panel flotante. Permite crear puntos de toque manualmente o grabar toques y gestos para reproducirlos, con intervalos y bucle opcional.

## Crear el APK

1. Abre la pestaña **Actions** del repositorio.
2. Selecciona **Build APK** y pulsa **Run workflow**.
3. Cuando termine, abre la ejecución y descarga el artefacto **macro-apk**. Dentro está `app-debug.apk`.

El flujo también se inicia automáticamente al subir cambios. La compilación usa Java 17 y Gradle 8.9.

## Instalación y permiso

Instala `app-debug.apk` en Android. Para usar las macros, abre la aplicación, activa su servicio en **Accesibilidad** y luego muestra el panel flotante.

El servicio observa eventos de toque/click de otras aplicaciones, lee la etiqueta accesible del elemento y el nombre del paquete, y puede ejecutar gestos en pantalla. Android requiere el permiso de accesibilidad para estas funciones. Actívalo solo si confías en esta aplicación.

## Colabora

¡Las contribuciones son bienvenidas! Abre un *issue* con ideas o problemas, o crea un *fork* y envía un *pull request* con tus cambios.
