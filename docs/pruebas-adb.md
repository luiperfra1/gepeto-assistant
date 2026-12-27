# Pruebas físicas en Xiaomi Pad 6

Estas pruebas se ejecutan voluntariamente desde un PC durante el desarrollo. Tras instalar y configurar la aplicación, su funcionamiento habitual es autónomo.

## Preparación

Instala ADB y Python 3; en la tablet habilita Opciones de desarrollador → Depuración USB (o ADB inalámbrico). Conecta y autoriza el ordenador. Mantén ChatGPT instalado, tu Dot creado y Gepeto Assistant con accesibilidad activa. No desactives la seguridad para superar un bloqueo; las pruebas con pantalla segura deben comprobar que espera al desbloqueo.

```bash
adb devices -l
adb install -r gepeto-assistant.apk
python scripts/gepeto-adb.py probe
python scripts/gepeto-adb.py manual-call
python scripts/gepeto-adb.py wake-off
python scripts/gepeto-adb.py hangup
python scripts/gepeto-adb.py bluetooth
```

Si hay más de un dispositivo, añade --serial ID. En Windows, usa py en lugar de python si hiciera falta.

Las secuencias esperan eventos reales del servicio, no inyectan una frase ni pulsan botones de ChatGPT. El log de Gépetto contiene estados, no audio ni conversaciones. El sondeo de enlace inspecciona el resolvedor Android sin lanzar el sitio. Si faltan eventos se informa NO VERIFICADO y se termina con código distinto de cero.

## Matriz de aceptación (pendiente)

- Con pantalla encendida, ejecutar diez activaciones habladas a diferentes distancias, y registrar éxito y falso positivo. Repetir con televisión y conversación ambiental. Confirmar que «Hola» sin Gepeto no dispara.
- Con pantalla apagada 1, 15 y 60 min, comprobar la notificación de escucha, decir la frase, observar encendido y llamada correcta. Incluir restablecimiento tras cierre de HyperOS. Con bloqueo seguro, verificar que no abre ChatGPT hasta que se desbloquee manualmente.
- Desde un chat normal, desde Tasks y desde otra app, verificar destino correcto. Con nombre inexistente, comprobar límite temporal sin llamar a otro Dot. Comprobar cierre de la llamada, apagado y reanudación; repetir tras cortar Wi-Fi.
- Confirmar micrófono liberado antes de llamada. En modo cuelgue experimental, comprobar que el Dot sigue oyendo, decir «Gepeto, cuelga», y comprobar que la interfaz muestra fin. Si no funciona, registrar modo de audio y estado de silencio; utilizar cuelgue manual.
- Emparejar Echo Dot 2 y comprobar voz de salida, micrófono de entrada, reconexión Bluetooth y que el asistente no cambia esos perfiles por sí solo.
- Mantener escucha desactivada y luego activa durante dos periodos iguales, pantalla apagada, sin cargador, mismo Wi-Fi y Bluetooth. El script captura batería y CPU al principio y al final. Para mediciones de energía usar ADB inalámbrico y no conectar alimentación USB.

```bash
python scripts/gepeto-adb.py energy --minutes 60
adb shell dumpsys batterystats local.gepetoassistant
adb shell dumpsys audio
adb shell dumpsys media.audio_policy
adb shell dumpsys activity services local.gepetoassistant
```

Los últimos comandos son herramientas de diagnóstico del sistema. Sus resultados pueden incluir información de otros procesos; revisar antes de compartir. No usar volcados de chats ni grabaciones.

## Resultado de esta fase

Al preparar v0.1.0, adb devices -l no devolvió dispositivos conectados. Todas las pruebas físicas se quedan pendientes, incluidos los selectores de llamada en la versión real y cualquier medición de autonomía. La compilación y la firma se registran en GitHub Actions.

## Resultados posteriores en la Xiaomi Pad 6

Dispositivo 23043RP34G, Android 14, HyperOS OS2.0.16.0.UMZMIXM y ChatGPT 1.2026.349.

- La inspección ADB de la interfaz real identificó las etiquetas `Envíale un mensaje a Gepeto`, `Llamar`, `Menú de navegación` y `Finalizar`. La barra lateral presenta Inicio, Gepeto y Más.
- El enlace HTTPS /dots se resolvió dentro de ChatGPT y abrió la conversación del Dot desde Inicio. Se incorporó como ruta preferente. El usuario confirmó que el botón manual funciona en la versión 0.1.1 instalada por ADB.
- En el diagnóstico de voz, Android confirmó micrófono activo y no silenciado, AudioRecord PCM a 16 kHz y modelo Vosk cargado. Dos pronunciaciones reales produjeron `hola je peto` y fueron rechazadas con confianza mínima del 50%, frente al requisito del 75%. Se corrigió la gramática para usar una sola grafía fonética y aceptar las cuatro variantes de transcripción.
- El APK local 0.1.2, firmado con el certificado original, se instaló mediante ADB estándar. El hash del APK instalado fue `3da3661c5230e413fb68aa8da419b66f5dfa03216cdbc985f237c354af5ff3d1`.
- En una prueba real de voz de la versión corregida, Logcat registró activación con confianza del 100%, apertura mediante el enlace nativo, solicitud del botón de llamada, confirmación de la interfaz de llamada, detección del fin, solicitud de apagado y reanudación de la captura. El usuario confirmó el funcionamiento con la tablet desbloqueada.
- Dos activaciones posteriores con bloqueo seguro se detectaron, pero se rechazó abrir ChatGPT hasta que se desbloquee manualmente la tablet. También se observó un límite de tiempo de navegación en otro intento, por lo que la fiabilidad de todas las rutas todavía requiere repetición.

El diagnóstico de voz muestra el nivel de entrada, muestras, estado del micrófono y modelo, transcripción parcial, última frase definitiva, decisión de activación y errores. Los datos se mantienen en memoria y la opción de mostrar transcripciones en Logcat es temporal y está desactivada por defecto. No se almacenaron grabaciones ni se concedieron permisos automáticamente.

Se restauró el valor original de mantener pantalla encendida por USB tras las pruebas. Pendientes: evaluación sistemática de falsos positivos, precisión a distintas distancias, autonomía, cuelgue por voz compartida, apagado prolongado y Echo Dot.
