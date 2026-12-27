# Arquitectura y viabilidad técnica

## Proyecto original

Base 6fbb5a3 (v1.3.0). El manifiesto declara Android 8 (API 26) y target 36. Java sin Gradle; el script original llama a aapt, javac, d8, zipalign y apksigner. GitHub Actions instala SDK 36 y publica tags firmados. LauncherActivity extiende MainActivity, que arranca la app oficial de ChatGPT. ZipService ejecuta navegación por nodos de accesibilidad durante 30 s, reconoce sidebar y composer exacto, resuelve Menu y Navigate up, usa watchdog de 120 ms, reintento de 700 ms y confirmación de composer de 150 ms. DotSettings e IconSettings guardan los ajustes locales y gestionan los alias del launcher. El original contiene tests ADB orientados a un Motorola, y arte original MIT. Sus mediciones no son aplicables a Gepeto Assistant ni HyperOS.

## Integración oficial

La documentación de [Dots](https://learn.chatgpt.com/docs/dots/channels?site_locale=en) indica abrir la conversación del Dot y tocar el botón de teléfono. La [app móvil](https://learn.chatgpt.com/docs/whats-new/dots-october-9-2026) puede configurarse para abrir directamente el Dot. El repositorio original no identificó un enlace nativo equivalente. Posteriormente, en ChatGPT 1.2026.349 instalada en la Xiaomi Pad 6, ADB confirmó que [https://chatgpt.com/dots](https://chatgpt.com/dots) se resuelve en ChatGptDeeplinkActivity y comprobó que abre la conversación de Gepeto desde Inicio. Desde v0.1.1 se solicita ese enlace mediante ACTION_VIEW, restringido al paquete oficial, con getLaunchIntentForPackage como alternativa. El servicio verifica el composer exacto del Dot antes de pulsar el teléfono. No se ha identificado un contrato público que inicie la llamada directamente; los selectores de accesibilidad podrían requerir ajustes con cambios de interfaz.

## Reconocimiento y recursos

Vosk y su [modelo ligero en español](https://alphacephei.com/vosk/models) se empaquetan localmente (modelo de 39 MB comprimido). Se limita el vocabulario a la frase completa, variantes fonéticas del nombre propio y desconocido, con confirmación final y confianza mínima 0,75 por palabra. Es una implementación inicial de palabra de activación mediante ASR restringido, no un motor DSP always-on; hay que medir sus falsos positivos, precisión y batería en Xiaomi. Picovoice necesita AccessKey y condiciones de licencia; motores especializados sin un modelo español entrenado no satisfacen directamente esta frase. Android SpeechRecognizer depende de disponibilidad OEM y no está pensado para reconocimiento continuo. Vosk permite una ejecución totalmente local sin esa dependencia.

WakeService es un foreground service de micrófono iniciado por el usuario desde la pantalla de la app. Mantiene un único AudioRecord PCM mono a 16 kHz, modelo reutilizado, wake lock parcial solo mientras captura y buffers en memoria. Tras detectar la frase cierra AudioRecord antes de abrir ChatGPT. Reintenta fallos hasta tres veces con pausas crecientes y detiene el servicio si persisten. No hay arranque automático al reiniciar, registro de audio o permiso INTERNET.

## Estado y navegación

1. Escucha local. El usuario activa/desactiva desde la app o detiene desde la notificación visible.
2. Transición: libera micrófono, comprueba bloqueo y permite encender pantalla con WakeActivity y API pública. Si hay bloqueo seguro, espera una nueva activación tras el desbloqueo manual.
3. ZipService lanza ChatGPT y reutiliza navegación del original (paquete, destino exacto, espera, límites). Reconoce etiquetas candidatas en inglés y español. Solo pulsa llamada después de confirmar el composer; no usa coordenadas para llamada o cuelgue ni repite la pulsación de inicio.
4. Si aparece control de cuelgue confirma interfaz de llamada. Pausa escucha de activación. Opción de cuelgue experimental solo con Android 10+ y modo comunicación/llamada. Si detecta micrófono silenciado o modo incompatible abandona la captura. El audio sigue en la app oficial por las rutas del sistema.
5. Con composer confirmado, control de fin ausente y audio fuera de comunicación, declara fin después de 1,2 s. Android 9+ permite GLOBAL_ACTION_LOCK_SCREEN si está habilitado. Espera 3 s y reanuda si escucha continua. El bloqueo seguro de Android se respeta.
6. Navegación con 30 s, confirmación de llamada con 15 s, llamada automática limitada a 30 min más un máximo de 15 s para confirmar el cuelgue. Si no puede verificar el cierre detiene escucha hasta intervención manual.

## Restricciones de Android

- [Servicios de primer plano](https://developer.android.com/develop/background-work/services/fgs/service-types), permisos de micrófono while-in-use y límites de arranque desde segundo plano.
- [Inicios de actividad desde segundo plano](https://developer.android.com/guide/components/activities/background-starts), excepción para AccessibilityService y posibles restricciones OEM.
- [Compartir entrada de audio](https://developer.android.com/media/platform/sharing-audio-input). Android anterior a 10 solo permite una captura; las aplicaciones ordinarias simultáneas pueden recibir silencio. Accesibilidad con llamada puede compartir si el sistema realmente identifica el modo de comunicación. No se puede prometer que ChatGPT entregue audio simultáneo con HyperOS. Desactivar la opción si falla o afecta a la conversación.
- [Bloqueo de pantalla](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#GLOBAL_ACTION_LOCK_SCREEN). Puede exigir PIN en la próxima activación.
- [Autoinicio en Xiaomi](https://www.mi.com/global/support/faq/details/KA-507611/) y [política de batería](https://www.mi.com/uk/support/faq/details/KA-538010/). Los nombres de menús dependen de HyperOS.
- [Echo y Bluetooth](https://digprjsurvey.amazon.co.uk/csad/help/node/GG8S76D3BYTGC424). No se fuerza AudioManager, audio focus, ruta SCO ni A2DP. El Echo debe estar configurado y emparejado como altavoz del sistema. ChatGPT decide su ruta durante la llamada; la tablet sigue siendo la entrada esperada hasta comprobar el perfil real del Echo.

## Validación

El script de CI compila y firma; una compilación correcta no comprueba cómo expone ChatGPT sus botones ni la captura física. ADB se incluye como herramienta de diagnóstico y prueba en dispositivo. El script original se conserva como histórico de Talk to Dot. La app tiene un identificador nuevo (local.gepetoassistant) para que su nueva firma no entre en conflicto con Talk to Dot.

Durante el desarrollo se cargó el modelo español en Vosk de escritorio 0.3.45. El nombre Gepeto no existe como palabra individual en ese vocabulario. La prueba física en Android mostró que usar simultáneamente las grafías homófonas `ge peto` y `je peto` producía una decisión correcta pero una confianza mínima del 50%. La versión corregida construye la gramática con una sola representación fonética (`ge peto`) y acepta las variantes escritas hola ge peto, hola je peto, hola gepeto y hola jepeto al evaluar el resultado. Una prueba de voz real obtuvo el 100% y activó una llamada.

VoiceDiagnostics proporciona un indicador en memoria del estado de captura, actividad de las muestras, modelo, hipótesis de reconocimiento y errores. El usuario puede habilitar temporalmente el detalle de Logcat, que incluye las transcripciones mientras se use esa opción; está desactivada por defecto. Si la accesibilidad se desconecta durante la escucha continua, el reconocimiento local puede seguir y la navegación requiere que el servicio vuelva a estar conectado.
