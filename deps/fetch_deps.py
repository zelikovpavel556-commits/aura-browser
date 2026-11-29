#!/usr/bin/env python3
"""Скачать jar-ы зависимостей GeckoView для сборки на телефоне."""
import os
import subprocess
import urllib.request

OUT = "/storage/emulated/0/Aura/deps/jars"
os.makedirs(OUT, exist_ok=True)

COORDS = [
    "org.jetbrains.kotlin:kotlin-stdlib:2.4.21",
    "org.jetbrains.kotlin:kotlin-stdlib-common:2.4.21",
    "org.jetbrains:annotations:13.0",
    "androidx.annotation:annotation:1.11.0",
    "androidx.annotation:annotation-experimental:1.6.0",
    "androidx.collection:collection:1.7.0",
    "androidx.core:core:1.19.1",
    "androidx.lifecycle:lifecycle-common:2.11.0",
    "androidx.lifecycle:lifecycle-process:2.11.0",
    "androidx.lifecycle:lifecycle-runtime:2.11.0",
    "androidx.lifecycle:lifecycle-livedata:2.11.0",
    "androidx.lifecycle:lifecycle-livedata-core:2.11.0",
    "androidx.lifecycle:lifecycle-viewmodel:2.11.0",
    "androidx.startup:startup-runtime:1.2.0",
    "androidx.arch.core:core-common:2.2.0",
    "androidx.arch.core:core-runtime:2.2.0",
    "androidx.versionedparcelable:versionedparcelable:1.1.1",
    "com.google.android.gms:play-services-fido:21.3.1",
    "org.yaml:snakeyaml:2.2",
    "androidx.media3:media3-common:1.11.1",
    "androidx.media3:media3-datasource:1.11.1",
    "androidx.media3:media3-decoder:1.11.1",
    "androidx.media3:media3-exoplayer:1.11.1",
    "androidx.media3:media3-exoplayer-hls:1.11.1",
]

REPOS = [
    "https://dl.google.com/dl/android/maven2/",
    "https://repo1.maven.org/maven2/",
]


def url_for(coord, ext):
    g, a, v = coord.split(":")
    path = "%s/%s/%s/%s-%s.%s" % (g.replace(".", "/"), a, v, a, v, ext)
    return [r + path for r in REPOS]


def fetch(url, dest):
    try:
        urllib.request.urlretrieve(url, dest)
        return os.path.getsize(dest) > 100
    except Exception:
        if os.path.exists(dest):
            os.remove(dest)
        return False


for coord in COORDS:
    g, a, v = coord.split(":")
    name = a + "-" + v
    target = os.path.join(OUT, name + ".jar")
    if os.path.exists(target) and os.path.getsize(target) > 100:
        print("skip", name)
        continue
    got = False
    for ext in ("jar", "aar"):
        for url in url_for(coord, ext):
            tmp = os.path.join(OUT, "_tmp." + ext)
            if not fetch(url, tmp):
                continue
            if ext == "jar":
                os.rename(tmp, target)
            else:
                subprocess.run(["unzip", "-p", tmp, "classes.jar"],
                               stdout=open(target, "wb"),
                               stderr=subprocess.DEVNULL)
                os.remove(tmp)
            got = os.path.exists(target) and os.path.getsize(target) > 100
            print(("ok  " if got else "fail"), name, os.path.getsize(target) if got else 0)
            break
        if got:
            break
    if not got:
        print("MISSING", coord)

print(" jars:", len([f for f in os.listdir(OUT) if f.endswith(".jar")]))
