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

## Sesión de verificación del APK publicado — 27/12/2026

Se sincronizó main en la revisión d19fb6d y se verificó el APK original de la [release v0.1.0](https://github.com/luiperfra1/gepeto-assistant/releases/tag/v0.1.0), cuyo origen es el commit 20e5087.

- SHA-256 del APK: `1eb8774c71f9a4d2a0ea829462376eafcb9c0e2ccb608f1d4de10f8e49bd216d`. Coincide con SHA256SUMS.txt y el digest de GitHub Releases (80.697.128 bytes).
- Certificado SHA-256: `2967f9186fea8f52401ba9c346f03b3116f658f74bd0db6b38b32e8e9a360566`. Coincide con la firma original de lanzamiento. `apksigner verify --verbose --print-certs` con Android SDK Build Tools 36.1.0 confirmó firmas v2 y v3, un único firmante y clave RSA de 3072 bits.
- `aapt dump permissions` sobre el APK real confirmó exclusivamente RECORD_AUDIO, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MICROPHONE, POST_NOTIFICATIONS y WAKE_LOCK. No se declaró INTERNET. Se confirmó también el servicio de accesibilidad protegido por BIND_ACCESSIBILITY_SERVICE, limitado en su configuración a com.openai.chatgpt, con lectura de nodos y gestos.
- Los ocho binarios nativos Vosk y JNA coincidieron byte por byte con los AAR fijados por SHA-256 en el script de compilación. El modelo integrado coincidió con su hash fijado. Esto verifica procedencia e integridad, no clasifica el comportamiento de los binarios como seguro.

Diagnóstico preliminar con Android SDK Platform Tools 37.0.4:

```text
ERROR: tablet not connected/authorized; run adb devices and accept RSA authorization
Diagnostic exit code: 3
```

Inicialmente Windows no veía la tablet. Después la reconoció como Xiaomi Pad 6, clase WPD, controlador MTP, hardware ID `USB\VID_2717&PID_FF40` (configuración MTP sin ADB según [USB IDs](https://usb-ids.gowdy.us/read/UD/2717)). ADB no enumeró ningún dispositivo incluso tras reiniciar su servidor y volver a activar la depuración USB. Este bloqueo de transporte anterior a cualquier instalación no reproduce ni explica el mensaje de Play Protect.

### Conexión e instalación posteriormente observadas

Finalmente la tablet presentó la interfaz USB ADB (VID 2717, PID FF48) y apareció autorizada en ADB. El diagnóstico preliminar terminó con código 0, en el modelo 23043RP34G, Android 14, HyperOS OS2.0.16.0.UMZMIXM.

- La tablet tenía instalado local.gepetoassistant v0.1.0, versionCode 1. El SHA-256 de su base.apk leído mediante ADB coincidió con el APK publicado. Android mostraba micrófono y notificaciones concedidos con flag USER_SET y accesibilidad activada. No se asignaron permisos desde el ordenador.
- Los ajustes globales `package_verifier_enable` y `verifier_verify_adb_installs` devolvieron `null` (sin valor explícito). Esto no determina por sí solo el estado interno de Play Protect.
- Se generó una compilación temporal local de diagnóstico de la navegación, versión 0.1.1-probe, versionCode 2, con las mismas declaraciones de permisos y el mismo certificado. Su APK SHA-256 fue `7f25a74bc9d7e907b5a2c202735b461dc72870fc06ac24957691d1d7f0d94301`. El comando estándar `adb install -r` devolvió `Success` y Android confirmó la versión instalada. No se publicó este artefacto.
- La instalación ADB de esta compilación temporal confirma que esa actualización fue aceptada por Android. No demuestra qué clasificación realizó Play Protect ni que el bloqueo inicial de v0.1.0 desde Chrome se haya resuelto.
