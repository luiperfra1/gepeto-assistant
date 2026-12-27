# Auditoría inicial — bloqueo Play Protect de v0.1.0 (27/12/2026)

## Evidencia
La Xiaomi Pad 6 mostró «Aplicación bloqueada para proteger tu dispositivo», advirtiendo que Gepeto Assistant puede solicitar acceso a datos sensibles. El APK no llegó a instalarse por Chrome. No se dispone aún de una reproducción ADB ni de la clasificación interna del motor.

## Hallazgos a partir del código fuente
- El manifiesto declara `RECORD_AUDIO`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS`, `WAKE_LOCK`. Están vinculados a la escucha local y su persistencia.
- El servicio de accesibilidad declara `canRetrieveWindowContent=true`, `canPerformGestures=true`, con `packageNames=com.openai.chatgpt`. Permite observar textos y pulsar controles dentro de ChatGPT. Es el componente de riesgo más relevante, aunque la app filtre el paquete.
- El permiso `BIND_ACCESSIBILITY_SERVICE` protege la vinculación del servicio; no es un permiso general concedido a la app.
- En `WakeService.java` y `OfflineCommands.java`, el audio se procesa con AudioRecord/Vosk sin evidencia de guardado de grabaciones ni llamadas a Internet. El APK carece de `INTERNET` según el manifiesto y un control del script de compilación. Los binarios nativos Vosk/JNA **no** han sido auditados independientemente.
- `scripts/prepare-speech.sh` descarga dependencias y modelo **durante compilación** y comprueba su SHA-256. No hay descarga de modelo en tiempo de ejecución.
- La firma y comprobación criptográfica del APK no constituyen una aprobación de Play Protect. Una lectura estática del repositorio tampoco certifica ausencia de malware.

## Diagnóstico
Hipótesis principal: combinación de una APK distribuida fuera de Google Play, un certificado no reconocido y funciones de accesibilidad sensibles. Google documenta bloqueos para apps no verificadas que solicitan permisos sensibles. **La causa exacta de esta detección sigue sin probarse**, por lo que tampoco se puede afirmar que sea un falso positivo.

Quitar accesibilidad rompe actualmente la navegación automatizada al Dot y la llamada; eliminarla solo para evitar una alerta sin solución alternativa no es una corrección. No se aconseja cambiar identificadores, rebajar el SDK objetivo ni intentar evadir Play Protect.

## Prueba necesaria con la tablet (sin desactivar protecciones)
1. Instalar Android SDK Platform Tools en Windows y habilitar Depuración USB temporalmente en Xiaomi Pad 6.
2. Conectar por USB de datos; aceptar el diálogo de autorización RSA y comprobar con `adb devices`.
3. Descargar el APK de la release firmada, verificar su SHA-256.
4. Desde el repositorio ejecutar:
   `python scripts/check-play-protect.py --apk RUTA/AL/gepeto-assistant.apk --sha256 1eb8774c71f9a4d2a0ea829462376eafcb9c0e2ccb608f1d4de10f8e49bd216d`
5. Solo si se ha auditado el APK, añadir `--install`. Se utiliza `adb install -r` **normal**, sin opciones para saltarse verificaciones. Puede ser igualmente bloqueado; documentar error exacto.
6. Si persiste la clasificación, reunir versión del sistema, SHA-256, resultado del intento y presentar una [apelación de Play Protect](https://support.google.com/googleplay/android-developer/answer/2992033) si se considera errónea.
7. Tras las pruebas, desactivar Depuración USB y revocar autorizaciones no necesarias.

## Referencias oficiales
- [Play Protect y permisos sensibles](https://support.google.com/googleplay/answer/2812853)
- [Ajustes restringidos y accesibilidad](https://support.google.com/android/answer/12623953)
- [Apelación de verificación de aplicaciones](https://support.google.com/googleplay/android-developer/answer/2992033)
- [Android Debug Bridge](https://developer.android.com/tools/adb)

## Criterio de resolución
No cerrar este bloqueo hasta que una Xiaomi Pad 6 permita instalar con protecciones activas y se compruebe el acceso a Gepeto en un dispositivo real. Una compilación correcta **no** demuestra instalación segura.
