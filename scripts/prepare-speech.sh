#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/speech/{downloads,vosk,jna,assets}

fetch() {
  local url="$1" file="$2" digest="$3"
  if ! printf '%s  %s\n' "$digest" "$file" | sha256sum --check --status; then
    curl --fail --location --retry 3 --connect-timeout 20 --max-time 240 "$url" -o "$file"
  fi
  printf '%s  %s\n' "$digest" "$file" | sha256sum --check
}

fetch 'https://repo.maven.apache.org/maven2/com/alphacephei/vosk-android/0.3.75/vosk-android-0.3.75.aar' \
  build/speech/downloads/vosk.aar ab2f8b91ac8051561aa325546b35fed9a68b36b8121bac5c6fb927525c4adfad
fetch 'https://repo.maven.apache.org/maven2/net/java/dev/jna/jna/5.18.1/jna-5.18.1.aar' \
  build/speech/downloads/jna.aar 7f053e3ec99e14dd71259c82c1c8a02738d64a13c31226b2acc170f3060951e0
fetch 'https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip' \
  build/speech/assets/model.zip 09b239888f633ef2f0b4e09736e3d9936acfd810bc65d53fad45261762c6511f

unzip -oq build/speech/downloads/vosk.aar -d build/speech/vosk
unzip -oq build/speech/downloads/jna.aar -d build/speech/jna
cp LICENSE docs/THIRD_PARTY.md docs/Apache-2.0.txt build/speech/assets/
