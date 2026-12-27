# Gepeto Assistant

Tu asistente de voz para una tablet Android con un Dot personal de ChatGPT. Di «Hola, Gepeto» para intentar iniciar una llamada con tu Dot desde la aplicación oficial.

[![Build APK](https://github.com/luiperfra1/gepeto-assistant/actions/workflows/build.yml/badge.svg)](https://github.com/luiperfra1/gepeto-assistant/actions/workflows/build.yml)
[![MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

**Versión publicada 0.1.0 experimental.** El código de la versión de desarrollo 0.1.2 incorpora correcciones verificadas en la Xiaomi Pad 6 mediante ADB de la navegación y la frase de activación. Consulta los [resultados físicos](docs/pruebas-adb.md). El APK incluye el motor de voz y el modelo de español. No requiere instalar complementos de voz ni usar un PC después de configurarlo.

## 1. Instalar en tu tablet

1. Descarga [gepeto-assistant.apk](https://github.com/luiperfra1/gepeto-assistant/releases/tag/v0.1.0) en la sección Assets de la versión.
2. Abre el APK y, si Android lo pide, permite temporalmente instalar aplicaciones de la fuente utilizada (por ejemplo tu navegador).
3. Abre **ChatGPT** oficial e inicia sesión. Comprueba que tienes un Dot llamado Gepeto y que puedes llamarlo manualmente. Si ChatGPT ofrece abrir directamente tu Dot, habilita esa opción.
4. Abre **Gepeto Assistant**. Pulsa **Configurar Dot e icono** si el nombre real en ChatGPT es distinto. La frase de activación siempre es «Hola, Gepeto».
5. Pulsa **Permitir accesibilidad** y activa Gepeto Assistant. Si el interruptor está bloqueado, ve a Ajustes → Aplicaciones → Gepeto Assistant → menú ⋮ → Permitir ajustes restringidos, si aparece. Revisa el permiso y vuelve a Accesibilidad.
6. Pulsa **Llamar a mi Dot** para comprobar la navegación. Concede acceso al micrófono y notificaciones durante el uso inicial.
7. Regresa a Gepeto Assistant, pulsa **Activar escucha** y espera el estado «Escuchando: Hola, Gepeto» (la primera vez extrae el modelo local y tarda más).

La notificación muestra el estado y permite detener la escucha. El indicador de micrófono de Android puede permanecer visible.

## 2. Configurar Xiaomi / HyperOS

En Ajustes → Aplicaciones → Gestionar aplicaciones → Gepeto Assistant, revisa:

- Ahorro de batería → Sin restricciones.
- Autoinicio en segundo plano → Permitir, si aparece.
- Mostrar ventanas emergentes o abrir aplicaciones en segundo plano → Permitir, si existe el ajuste y la apertura falla con pantalla apagada.
- Permisos → Micrófono y Notificaciones. Comprueba que Accesibilidad sigue activa.
- Si HyperOS cierra la app al limpiar recientes, mantenla fijada en recientes mediante el candado si tu versión ofrece esa opción.

Tras reiniciar la tablet, abre la aplicación y activa la escucha. Android restringe el arranque autónomo del micrófono desde segundo plano.

## 3. Utilizar

- Di **Hola, Gepeto** y deja una pausa al final. El servicio libera su micrófono antes de pedir la apertura de ChatGPT.
- Desde v0.1.2, **Diagnóstico de voz** muestra el estado efectivo del micrófono, el modelo, la última frase reconocida, la detección y los errores. El switch de detalle de Logcat es para pruebas temporales y está desactivado por defecto.
- Cuando termine la llamada desde ChatGPT, Gepeto Assistant intenta confirmar el regreso al chat, apagar la pantalla si la opción está habilitada y volver a escuchar.
- **Gepeto, cuelga** es experimental y opcional. Activa el interruptor correspondiente antes de la llamada. Solo se intenta en Android 10+ si detecta un modo de audio de comunicación. Si Android silencia la captura o ChatGPT no usa una ruta compatible, cuelga con el botón oficial de ChatGPT.
- Si tienes bloqueo seguro, desbloquea la tablet manualmente. Apagar la pantalla con accesibilidad puede activar el bloqueo seguro; puedes desactivar esa función cuando lo prefieras. En Android 8 se omite el apagado automático.
- El modo escucha se desactiva desde la app o la notificación. Si ya hay una llamada, rige la pantalla oficial de ChatGPT.

## 4. Echo Dot de segunda generación

1. Configura el Echo con Alexa si aún no lo tienes.
2. Di «Alexa, empareja Bluetooth» y selecciona el Echo en los ajustes Bluetooth de la tablet.
3. Reproduce sonido para confirmar la conexión. Después prueba una llamada al Dot y revisa que sale por el Echo.

Gepeto Assistant no modifica la ruta de audio; depende de las capacidades Bluetooth del dispositivo y de la app oficial. Si la llamada conmuta al altavoz de la tablet, comprueba la salida multimedia y las opciones de audio de Android. La entrada de micrófono esperada es la tablet. Compatibilidad con el Echo pendiente de prueba.

## 5. Solución de problemas

| Síntoma | Qué revisar |
|---|---|
| No reacciona al saludo | El estado debe indicar escucha, el micrófono global debe estar activo y la notificación presente. Habla con una pequeña pausa final. |
| No abre ChatGPT | Accesibilidad, permisos de ejecución HyperOS, pantalla y bloqueo. |
| Abre ChatGPT pero no llega al Dot o no llama | Comprueba nombre y que la llamada manual funciona. El diseño de ChatGPT puede cambiar. Prueba su ajuste de abrir directamente en el Dot y, si hace falta, cambia temporalmente el idioma a inglés. |
| No cuelga por voz | La opción es experimental, Android puede impedir compartir el micro; utiliza el botón oficial. |
| No vuelve a escuchar | Si no se confirmó el fin de llamada, vuelve a Gepeto Assistant y activa la escucha tras verificar que ChatGPT ya no tiene una llamada activa. |
| Se detiene con pantalla apagada | Revisa la optimización de batería, notificación, permisos y autoinicio de HyperOS. |
| Consume mucha batería | Desactiva la escucha cuando no la necesites. La duración real depende de la tablet; se debe medir. |

## Privacidad y permisos

- Micrófono para reconocer las dos frases únicamente, con detección offline y audio temporal en RAM.
- Servicio en primer plano y wake lock parcial mientras escucha para mantener la ejecución con pantalla apagada.
- Accesibilidad limitada al paquete ChatGPT; actúa durante navegación/llamada iniciada y para bloqueo opcional. Examina etiquetas visibles y no almacena grabaciones, historial de chat ni credenciales.
- Sin permiso INTERNET, API de OpenAI, servicios de pago propios, servidores externos ni root. La aplicación oficial de ChatGPT necesita su conexión habitual y acceso a Dots de tu suscripción.
- No se solicita acceso a la clave de bloqueo del dispositivo.

## Estado de desarrollo

| Función | Estado de v0.1.0 |
|---|---|
| Modelo español incluido, servicio, interfaz y ajustes | Implementados. Ver compilación en Actions. |
| Frase de activación y pantalla apagada | Implementación inicial. Pendiente prueba física y de precisión. |
| Navegación y llamada | Navegación heredada y adaptada; selectores de llamada candidatos. Pendiente prueba en ChatGPT instalado. |
| Cuelgue por voz | Experimental opcional, pendiente prueba de micrófono compartido. |
| Detección de fin, apagado y reanudación | Implementados con comprobaciones y límites. Pendiente prueba física. |
| Eco Dot e HyperOS | Enrutado estándar del sistema y configuración documentada. Pendiente prueba física. |
| Firma y compilación | Automatizadas mediante GitHub Actions. La publicación y sus huellas verifican el artefacto, no las funciones físicas. |

## Para desarrollo

Ver [arquitectura y fuentes técnicas](docs/arquitectura.md), [pruebas ADB](docs/pruebas-adb.md), [publicaciones y firma](RELEASING.md) y [licencias de terceros](docs/THIRD_PARTY.md).

Con Java 17+, SDK Android 36 y build-tools 36.1.0, utiliza Linux/WSL o GitHub Actions:

```bash
export ANDROID_HOME=/ruta/al/sdk
./scripts/build.sh
```

El script verifica las dependencias, incluye el modelo y genera dist/gepeto-assistant.apk y SHA256SUMS.txt. En ejecución, no se descarga el modelo. Las compilaciones locales de desarrollo usan una clave diferente de la versión publicada.

## Licencia y atribución

Derivado de [Talk to Dot](https://github.com/looizao/talk-to-dot), Copyright © 2026 looizao, [MIT](LICENSE). Se conserva la historia original, la arquitectura de navegación y los iconos MIT. Reconocimiento Vosk y JNA bajo Apache 2.0. Gepeto Assistant es una utilidad independiente sin afiliación oficial con OpenAI.
