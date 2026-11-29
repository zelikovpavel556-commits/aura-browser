#!/usr/bin/env python3
"""Некоторые AndroidX-артефакты 2.11/1.7 — Kotlin Multiplatform:
в обычном .jar лежит только метаданная, реальные классы в -jvm/.aar."""
import os
import subprocess
import urllib.request

OUT = "/storage/emulated/0/Aura/deps/jars"
REPO = "https://dl.google.com/dl/android/maven2/"

JOBS = [
    ("androidx/annotation/annotation-jvm/1.11.0/annotation-jvm-1.11.0.jar", "annotation-1.11.0.jar", "jar"),
    ("androidx/collection/collection-jvm/1.7.0/collection-jvm-1.7.0.jar", "collection-1.7.0.jar", "jar"),
    ("androidx/lifecycle/lifecycle-common-jvm/2.11.0/lifecycle-common-jvm-2.11.0.jar", "lifecycle-common-2.11.0.jar", "jar"),
    ("androidx/lifecycle/lifecycle-runtime-android/2.11.0/lifecycle-runtime-android-2.11.0.aar", "lifecycle-runtime-2.11.0.jar", "aar"),
    ("androidx/lifecycle/lifecycle-viewmodel-android/2.11.0/lifecycle-viewmodel-android-2.11.0.aar", "lifecycle-viewmodel-2.11.0.jar", "aar"),
]

for path, target, kind in JOBS:
    tmp = os.path.join(OUT, "_fix." + kind)
    urllib.request.urlretrieve(REPO + path, tmp)
    dest = os.path.join(OUT, target)
    if kind == "jar":
        os.rename(tmp, dest)
    else:
        with open(dest, "wb") as f:
            subprocess.run(["unzip", "-p", tmp, "classes.jar"], stdout=f, check=True)
        os.remove(tmp)
    n = 0
    with os.popen("unzip -l '%s' 2>/dev/null | grep -c '\.class$'" % dest) as p:
        n = int(p.read().strip() or 0)
    print(target, "classes:", n)
