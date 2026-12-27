# Licencias de terceros

Gepeto Assistant deriva de [Talk to Dot](https://github.com/looizao/talk-to-dot), Copyright (c) 2026 looizao, MIT. Se conserva LICENSE y la historia Git.

El APK incorpora dependencias distribuidas bajo Apache License 2.0 (texto íntegro en Apache-2.0.txt).

- [Vosk Android 0.3.75](https://github.com/alphacep/vosk-api), Alpha Cephei Inc., Apache-2.0.
- [Modelo vosk-model-small-es-0.42](https://alphacephei.com/vosk/models), Alpha Cephei, Apache-2.0.
- [Java Native Access 5.18.1](https://github.com/java-native-access/jna/tree/5.18.1), JNA contributors. El proyecto permite distribuir JNA bajo Apache-2.0 o LGPL; se utiliza Apache-2.0.
- Vosk utiliza Kaldi y OpenFst, proyectos de reconocimiento e interfaces de transductores finitos bajo Apache-2.0.

Las versiones y las huellas SHA-256 de los artefactos descargados están fijadas en scripts/prepare-speech.sh. Las dependencias y el modelo se distribuyen dentro del APK y no se descargan desde Android.