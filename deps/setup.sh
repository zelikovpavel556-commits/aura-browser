#!/bin/sh
# Подготовить зависимости GeckoView для сборки на телефоне.
set -e
cd "$(dirname "$0")/.."

V=161.0.20261118180411
AAR=geckoview-arm64-v8a-$V.aar
BASE=https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview-arm64-v8a/$V

mkdir -p deps/gecko/res/drawable deps/gecko/assets deps/gecko/lib/arm64-v8a
if [ ! -f deps/$AAR ]; then
  echo "Скачиваю GeckoView AAR (~93 МБ)"
  curl -sL -o deps/$AAR "$BASE/$AAR"
fi
unzip -qo deps/$AAR AndroidManifest.xml R.txt classes.jar assets/omni.ja \
  res/drawable/ic_generic_file.xml 'jni/arm64-v8a/*' -d deps/gecko
mv deps/gecko/jni/arm64-v8a/*.so deps/gecko/lib/arm64-v8a/

echo "Собираю зависимости"
python3 deps/resolve_all.py
python3 deps/fetch_deps.py || true
python3 deps/fix_jvm.py || true
python3 deps/dedupe.py
python3 deps/dedupe_classes.py
echo "Готово. Теперь: sh build.sh"
