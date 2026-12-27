# Publicaciones y firma

Gepeto Assistant mantiene una identidad Android y una clave de firma independientes del proyecto original.

1. Actualiza versionCode y versionName en app/AndroidManifest.xml. Añade docs/releases/vX.Y.Z.md y actualiza el enlace de descarga del README si procede.
2. Push a main y comprueba la compilación automatizada.
3. Crea y sube una etiqueta que coincida con versionName, por ejemplo v0.1.0. El workflow de etiquetas comprueba el nombre, firma, verifica y publica APK y SHA256SUMS.txt. Las versiones preliminares se marcan así hasta completar las pruebas físicas.
4. Verifica los activos y el flujo ADB en la tablet. Para corregir una versión publicada, incrementa versionCode y versión.

## Firma

Los secretos del fork son ANDROID_KEYSTORE_BASE64 (PKCS12 en base64) y ANDROID_KEYSTORE_PASSWORD. El alias es local. GitHub Actions los descifra temporalmente en el runner; no se suben al repositorio, ni al APK ni a artefactos. Las compilaciones de main y pull requests son de desarrollo y no pueden actualizar una versión firmada con la clave de lanzamiento.

Se ha creado una clave RSA independiente. Conserva su copia protegida y su contraseña fuera del repositorio. La contraseña local se conserva cifrada con DPAPI de Windows y está ligada al usuario de Windows actual. En caso de cambiar ordenador, exporta la contraseña de manera segura mientras aún tengas acceso a ese usuario, y conserva copia del PKCS12 bajo control del propietario. No publiques los archivos ni valores. La pérdida de la clave impediría instalar actualizaciones sobre el APK existente.

Verifica una descarga:

```bash
sha256sum -c SHA256SUMS.txt
apksigner verify --verbose --print-certs gepeto-assistant.apk
```

El APK se publica con esquema de firma Android. Comprueba que la huella del certificado se mantiene entre actualizaciones.