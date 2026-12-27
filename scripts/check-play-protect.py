#!/usr/bin/env python3
"""Diagnose Play Protect blocks without turning off Android security protections."""
import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import sys

PACKAGE = "local.gepetoassistant"

def adb(*args, serial=None):
    command = ["adb"] + (["-s", serial] if serial else []) + list(args)
    return subprocess.run(command, capture_output=True, text=True,
                          encoding="utf-8", errors="replace", timeout=120)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", required=True, type=Path, help="Local path of GitHub release APK")
    parser.add_argument("--sha256", help="Expected SHA-256 from the release checksum")
    parser.add_argument("--serial", help="ADB serial, if more than one device")
    parser.add_argument("--install", action="store_true", help="Test ordinary adb install, without bypass flags")
    args = parser.parse_args()
    if shutil.which("adb") is None:
        parser.error("ADB unavailable. Install official Android SDK Platform Tools.")
    if not args.apk.is_file():
        parser.error("APK file does not exist")
    with args.apk.open("rb") as file:
        digest = hashlib.file_digest(file, "sha256").hexdigest()
    print("APK:", args.apk)
    print("SHA-256:", digest)
    if args.sha256 and digest.lower() != args.sha256.lower().replace("sha256:", ""):
        print("ERROR: APK SHA-256 mismatch; refusing to install")
        return 2
    state = adb("get-state", serial=args.serial)
    if state.returncode or state.stdout.strip() != "device":
        print("ERROR: tablet not connected/authorized; run adb devices and accept RSA authorization")
        return 3
    for label, prop in (("Modelo", "ro.product.model"), ("Android", "ro.build.version.release"),
                        ("Compilación", "ro.build.version.incremental")):
        result = adb("shell", "getprop", prop, serial=args.serial)
        print(label + ":", result.stdout.strip())
    print("Protección: NO se desactiva Play Protect ni se conceden permisos automáticamente.")
    if not args.install:
        print("Diagnóstico preliminar terminado. Añade --install para probar ADB normal.")
        return 0
    result = adb("install", "-r", str(args.apk.resolve()), serial=args.serial)
    print("Resultado de adb install:")
    print((result.stdout + "\n" + result.stderr).strip() or "(sin salida)")
    if result.returncode:
        print("INSTALACIÓN NO VERIFICADA. Conserva el error para el diagnóstico.")
        return result.returncode or 4
    check = adb("shell", "pm", "path", PACKAGE, serial=args.serial)
    if check.returncode or "package:" not in check.stdout:
        print("ADVERTENCIA: ADB informó éxito pero no se localizó el paquete")
        return 5
    print("INSTALACIÓN CONFIRMADA por Android. No implica certificación de seguridad.")
    return 0

if __name__ == "__main__":
    try:
        sys.exit(main())
    except subprocess.TimeoutExpired:
        print("Error: ADB agotó el tiempo de respuesta")
        sys.exit(6)
