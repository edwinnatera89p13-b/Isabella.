# Isabella

Primera versión Android instalable del asistente Isabella. Interfaz en español con tonos blancos y grises, dictado por voz iniciado por el usuario, respuestas habladas mediante el motor TTS del teléfono, consultas a un endpoint compatible con OpenAI, búsqueda web, reglas configurables, controles de volumen y acceso al selector del sistema para preparar un mensaje a un contacto.

## Obtener el APK

Cada cambio en `main` y cada ejecución manual de **Actions → Android APK → Run workflow** compila `app-debug.apk`. Descarga el artefacto **Isabella-debug-apk** de la ejecución terminada e instálalo en Android. El APK de depuración no está firmado para distribución en Play Store.

## Configurar IA

Abre Isabella, toca ⚙ y proporciona un endpoint HTTPS compatible con `POST /chat/completions` y una clave de API. La configuración inicial apunta a OpenAI y usa `gpt-4o-mini`; el endpoint y las reglas se guardan en la app, pero la clave se mantiene únicamente en memoria y hay que volver a introducirla tras cerrar la app. Para uso público, usa un backend propio en vez de incluir claves de proveedor en una app cliente. La búsqueda web se abre en el navegador; las respuestas con información web dependen de las capacidades del proveedor elegido.

La voz de salida usa el motor de texto a voz y la voz instalados en Android; no copia ni garantiza una voz específica. El reconocimiento se inicia solo cuando se toca **Hablar**.

## Límites de Android

Esta versión no escucha continuamente ni funciona como asistente con el teléfono bloqueado. Android limita los procesos permanentes en segundo plano y exige permisos/servicios especiales para notificaciones, llamadas y accesibilidad. No lee notificaciones o SMS, no concede control del centro de control, no responde ni realiza llamadas automáticamente, no controla otras redes sociales y no genera imágenes o videos. El selector de contactos solo entrega el contacto elegido al sistema; el mensaje se abre en la app SMS para que el usuario lo revise y lo envíe. No se piden permisos de cámara, micrófono permanente, contactos completos ni SMS.

## Compilar localmente

Requiere JDK 17, Gradle 8.9 y Android SDK Platform 35:

```sh
gradle assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.
