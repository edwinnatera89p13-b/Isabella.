# Isabella

Asistente personal de voz para tu teléfono Android. Incluye activación por palabra “Isabella/Isabela”, respuestas habladas, preguntas a Anthropic con búsqueda web, reglas personales, controles de volumen y linterna, llamadas, SMS con confirmación, apertura de apps y resumen/respuesta rápida a notificaciones.

## Crear e instalar el APK

La actividad principal está registrada como `MAIN`/`LAUNCHER` y usa el icono Isabella, por lo que aparece en el cajón de aplicaciones al instalar el APK. La compilación de GitHub Actions produce `app-debug.apk` como artefacto `Isabella-debug-apk`. Descárgalo desde Actions, extráelo y abre el APK en tu teléfono; Android puede pedir que permitas instalar aplicaciones de esa fuente. No puedo instalarlo directamente ni añadirlo a la pantalla de inicio de tu teléfono desde GitHub.

## Primer uso

1. Abre Isabella y toca **Dar permisos básicos**; acepta solo los permisos que quieras habilitar.
2. Para resúmenes/respuestas de notificaciones, activa **Acceso a notificaciones** en Ajustes de Android.
3. Escribe una clave de API de Anthropic y un modelo disponible en tu cuenta. La API puede tener costo por uso.
4. Añade reglas y toca **Guardar y activar a Isabella**. Android muestra una notificación persistente mientras el micrófono está activo; pulsa **Detener** en la app para apagarla.

La voz de salida usa el motor TTS instalado en el teléfono. El reconocimiento de voz lo proporciona el servicio de reconocimiento configurado en Android. Preguntas y texto de notificaciones enviados a Anthropic salen del dispositivo para generar respuestas/resúmenes. La clave y las reglas quedan guardadas en el almacenamiento privado de la app; la clave no se incluye en el repositorio.

## Comandos de ejemplo

- “Isabella, ¿qué tiempo hará mañana?”
- “Isabella, sube el volumen” / “volumen al 40 por ciento”
- “Isabella, enciende la linterna”
- “Isabella, llama a mamá”
- “Isabella, manda un mensaje a Ana que diga voy en camino” (solicita confirmación)
- “Isabella, abre WhatsApp”
- “Isabella, contesta la llamada” / “cuelga”
- “Isabella, resume mis notificaciones”
- “Isabella, responde que ya voy” (usa la acción de respuesta disponible en la notificación)

El acceso a llamadas/SMS depende de permisos y del fabricante/operador; responder o colgar puede estar restringido por Android. No puede hablar por ti durante una llamada ni leer chats que una red social no exponga en sus notificaciones. El micrófono siempre activo requiere que actives el servicio en primer plano y aceptes la notificación persistente; el sistema o el fabricante puede detenerlo. La app no controla todos los ajustes rápidos.
