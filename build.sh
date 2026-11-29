#!/bin/sh
# Сборка APK на телефоне: aapt2 (arm64) + javac + d8 + apksigner.
set -e
cd "$(dirname "$0")"

SDK=/data/data/cat.narezany.margycode/files/sdk
BT=$SDK/bt/android-16
JAR=$SDK/android-35/android.jar

# aapt2, собранный под Android arm64: ему нужны библиотеки из Termux-набора.
AAPT2=/root/adt/aapt2
AAPT2_LIBS=/root/adt/root/data/data/com.termux/files/usr/lib
if [ ! -x "$AAPT2" ]; then
  AAPT2=$BT/aapt2
  AAPT2_LIBS=
fi

# Библиотеки Termux нужны только aapt2: javac и java — обычные Alpine.
aapt2() {
  if [ -n "$AAPT2_LIBS" ]; then
    LD_LIBRARY_PATH=$AAPT2_LIBS "$AAPT2" "$@"
  else
    "$AAPT2" "$@"
  fi
}

if ! aapt2 version >/dev/null 2>&1; then
  echo "aapt2 не запускается: $AAPT2" >&2
  exit 1
fi

rm -rf build
mkdir -p build/gen build/classes build/dex build/assets

echo "== GeckoView: манифест, ресурсы и аксеты"
python3 deps/merge_manifest.py
cp -a app/assets/. build/assets/
cp deps/gecko/assets/omni.ja build/assets/omni.ja
aapt2 compile --dir deps/gecko/res -o build/gecko_res.zip

echo "== aapt2 compile"
aapt2 compile --dir app/res -o build/res.zip

echo "== aapt2 link"
aapt2 link -o build/base.apk \
  -I "$JAR" \
  --manifest build/merged_manifest.xml \
  -R build/res.zip \
  -R build/gecko_res.zip \
  --java build/gen \
  -A build/assets \
  --min-sdk-version 26 \
  --target-sdk-version 35 \
  --auto-add-overlay

# aapt2 не генерирует R.java для сторонних пакетов — делаем сами.
python3 deps/dedupe.py
python3 deps/dedupe_classes.py
python3 deps/gen_r.py

echo "== javac"
DEPS_CP=$(ls deps/jars/*.jar | tr '\n' ':' | sed 's/:$//')
LIBS_CP="$JAR:libs/okhttp.jar:libs/okio.jar:deps/gecko/classes.jar:$DEPS_CP"
javac -source 8 -target 8 -nowarn -bootclasspath "$JAR" -classpath "$LIBS_CP" \
  -d build/classes \
  $(find app/src build/gen build/gen_r -name '*.java')

echo "== d8"
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 \
  --lib "$JAR" --min-api 26 --release \
  --output build/dex \
  $(find build/classes -name '*.class') \
  libs/okhttp.jar libs/okio.jar deps/gecko/classes.jar $(ls deps/jars/*.jar)

echo "== упаковка"
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -X ../unsigned.apk classes*.dex)
(cd deps/gecko && zip -q -X /storage/emulated/0/Aura/build/unsigned.apk lib/arm64-v8a/*.so)

echo "== подпись"
if [ ! -f keystore.jks ]; then
  keytool -genkeypair -keystore keystore.jks -alias aura \
    -keyalg RSA -keysize 2048 -validity 12000 \
    -storepass aura12345 -keypass aura12345 \
    -dname "CN=Aura, O=Margy, C=RU" >/dev/null 2>&1
fi
java -jar "$BT/lib/apksigner.jar" sign \
  --ks keystore.jks --ks-pass pass:aura12345 --key-pass pass:aura12345 \
  --min-sdk-version 26 \
  --out Aura.apk build/unsigned.apk

mkdir -p /storage/emulated/0/Download
cp Aura.apk /storage/emulated/0/Download/Aura.apk

ls -la Aura.apk
echo "== проверка"
aapt2 dump badging Aura.apk | head -5
