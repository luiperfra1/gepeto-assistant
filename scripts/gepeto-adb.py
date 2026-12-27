#!/usr/bin/env python3
"""Checks user-driven scenarios without collecting chat contents or audio."""
import argparse
import os
import re
import subprocess
import time

PACKAGE = "local.gepetoassistant"
TAG = "GepetoAssistant"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("scenario", choices=["probe", "manual-call", "wake-off", "hangup", "bluetooth", "energy"])
parser.add_argument("--serial", default=os.environ.get("ANDROID_SERIAL"))
parser.add_argument("--minutes", type=int, default=30)
args = parser.parse_args()


def adb(*command):
    prefix = ["adb"] + (["-s", args.serial] if args.serial else [])
    process = subprocess.run(prefix + list(command), capture_output=True, text=True,
                             encoding="utf-8", errors="replace", timeout=30)
    if process.returncode:
        raise RuntimeError(process.stderr.strip() or "ADB command failed")
    return process.stdout


def verify_device():
    if adb("get-state").strip() != "device":
        raise RuntimeError("Connect and authorize the tablet over ADB first.")


def start_timestamp():
    return int(adb("shell", "date", "+%s").strip())


def logs(since):
    result = []
    for line in adb("logcat", "-d", "-v", "epoch", "-s", TAG + ":I", "*:S").splitlines():
        match = re.match(r"\s*(\d+(?:\.\d+)?)", line)
        if match and float(match.group(1)) >= since:
            result.append(line)
    return result


def wait_event(since, expected, timeout=60):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        for line in logs(since):
            if expected in line:
                print("OBSERVADO:", line, flush=True)
                return float(re.match(r"\s*(\d+(?:\.\d+)?)", line).group(1))
        time.sleep(1)
    raise RuntimeError("No se observó en el tiempo previsto: " + expected)


def power():
    output = adb("shell", "dumpsys", "power")
    lines = [line.strip() for line in output.splitlines()
             if "mWakefulness=" in line or "Display Power: state=" in line]
    print("Pantalla:", "; ".join(lines))
    return "\n".join(lines)


def probe():
    print("Modelo:", adb("shell", "getprop", "ro.product.model").strip())
    print("Android:", adb("shell", "getprop", "ro.build.version.release").strip())
    print("HyperOS/MIUI:", adb("shell", "getprop", "ro.mi.os.version.name").strip())
    for package in (PACKAGE, "com.openai.chatgpt"):
        result = adb("shell", "dumpsys", "package", package)
        for line in result.splitlines():
            if "versionName=" in line or "versionCode=" in line:
                print(package, line.strip())
    print("Resolución nativa /dots:")
    print(adb("shell", "cmd", "package", "resolve-activity", "--brief", "-a",
              "android.intent.action.VIEW", "-d", "https://chatgpt.com/dots", "-p", "com.openai.chatgpt").strip())
    print("Accesibilidad de Gepeto:", PACKAGE in adb("shell", "settings", "get", "secure", "enabled_accessibility_services"))
    power()


def app():
    adb("shell", "am", "start", "-n", PACKAGE + "/.LauncherActivity")


def active_call(wake_off=False, experimental=False):
    app()
    if experimental:
        input("Activa el cuelgue experimental y pulsar Intro. ")
    start = start_timestamp()
    if wake_off:
        print("Pulsa Activar escucha y espera que el estado cambie.", flush=True)
        wait_event(start, "Escuchando: Hola, Gepeto", 120)
        adb("shell", "input", "keyevent", "KEYCODE_SLEEP")
        time.sleep(3)
        state = power()
        if "Asleep" not in state and "state=OFF" not in state and "Dozing" not in state:
            raise RuntimeError("No se confirmó pantalla apagada")
        print("Di Hola, Gepeto con pantalla apagada. No desbloquees de forma automatizada.", flush=True)
        spoken = wait_event(start, "Frase de activación detectada", 60)
        released = wait_event(start, "Captura local liberada", 60)
    else:
        print("Pulsa Llamar a mi Dot (y concede permisos si se solicitan).", flush=True)
    launched = wait_event(start, "Navegación a Dot iniciada", 90)
    clicked = wait_event(start, "Botón de llamada solicitado", 45)
    confirmed = wait_event(start, "Interfaz de llamada confirmada", 30)
    if not launched <= clicked <= confirmed:
        raise RuntimeError("Secuencia de navegación incorrecta")
    if wake_off and (released > launched or spoken > launched):
        raise RuntimeError("La captura no consta como liberada antes de abrir ChatGPT")
    print("Verifica físicamente que oyes al Dot y que te escucha. ADB solo confirma controles de UI.")


def end_call(experimental=False):
    since = start_timestamp()
    if experimental:
        print("Di Gepeto, cuelga y espera.")
        wait_event(since, "Frase de cuelgue detectada", 30)
        wait_event(since, "Botón de cuelgue solicitado", 15)
    else:
        print("Cuelga con el botón oficial de ChatGPT.")
    ended = wait_event(since, "Fin de llamada confirmado", 30)
    time.sleep(4)
    power()
    print("Si tenías escucha continua, comprueba recuperación:")
    for line in logs(ended):
        if "Escuchando: Hola, Gepeto" in line:
            print("OBSERVADO:", line)
            break
    else:
        print("Reanudación no observada; puede no estar activada la escucha continua.")


def energy():
    if args.minutes < 1:
        raise RuntimeError("Duración mínima: un minuto")
    print("Configura el estado que quieres medir (escucha desactivada o activa), apaga la pantalla y desconecta el cargador.")
    input("Pulsa Intro para tomar la muestra inicial. ")
    for sample in ("INICIO", "FIN"):
        print(sample, time.strftime("%Y-%m-%d %H:%M:%S"))
        data = adb("shell", "dumpsys", "battery")
        print("\n".join(line.strip() for line in data.splitlines()
                        if any(label in line for label in ("level:", "voltage:", "temperature:", "Charge counter:"))))
        cpu = adb("shell", "dumpsys", "cpuinfo")
        print("\n".join(line for line in cpu.splitlines() if PACKAGE in line) or "Proceso sin muestra de CPU")
        power()
        if sample == "INICIO":
            time.sleep(args.minutes * 60)
    print("Compara dos ejecuciones de igual duración en condiciones equivalentes; estas muestras no calculan por sí solas autonomía.")


try:
    verify_device()
    if args.scenario == "probe":
        probe()
    elif args.scenario == "energy":
        energy()
    else:
        experimental = args.scenario == "hangup"
        if args.scenario == "bluetooth":
            input("Empareja el Echo Dot y comprueba la salida multimedia. Pulsa Intro. ")
        active_call(args.scenario == "wake-off", experimental)
        if args.scenario == "bluetooth":
            input("Confirma manualmente que la voz sale del Echo y que el Dot recibe tu voz. Pulsa Intro. ")
        end_call(experimental)
        print("Secuencia observada. Las comprobaciones físicas deben registrarse aparte.")
except (RuntimeError, subprocess.SubprocessError) as error:
    print("NO VERIFICADO:", error)
    raise SystemExit(1)
