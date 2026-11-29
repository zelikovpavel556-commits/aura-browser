# Аура

Браузер для Android со встроенным движком **GeckoView** (Firefox), собственным
многопоточным загрузчиком и офлайн-чтением. Systematic WebView для навигации не
используется.

## Сборка

Сборка идёт прямо на телефоне (Alpine/proot), без Gradle и без компиляции
нативной части — готовые библиотеки GeckoView распаковываются из AAR.

Требования: `aapt2` (arm64), JDK 17, `android.jar` (API 35), OkHttp/Okio.

```sh
sh deps/setup.sh     # один раз: скачать GeckoView AAR и все зависимости
sh build.sh          # собрать подписанный Aura.apk
```

Готовый APK: `Aura.apk`, копия — `/storage/emulated/0/Download/Aura.apk`.

## Структура

- `app/src/com/zerkinl/aura/` — исходники (Java 8).
- `app/res/`, `app/assets/` — ресурсы и ассеты.
- `app/AndroidManifest.xml` — манифест (сливается с манифестом Gecko при сборке).
- `deps/` — скрипты подготовки зависимостей (сами jar/AAR не лежат в репозитории).
- `build.sh` — конвейер aapt2 → javac → d8 → упаковка → подпись.

Версия в `AndroidManifest.xml` и в `SettingsScreen.java` должна совпадать.

## Релизы

Готовые APK выкладываются в разделе Releases. Текущая версия — **1.5** (бета).
