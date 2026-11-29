#!/usr/bin/env python3
"""Генерирует R-классы для сторонних библиотек из их R.txt.

Без этого возникает NoClassDefFoundError: androidx/core/R$id и т.п.
"""
import os
import re
import subprocess
import urllib.request

ROOT = "/storage/emulated/0/Aura"
OUT = os.path.join(ROOT, "build/gen_r")
REPO = "https://dl.google.com/dl/android/maven2/"

# (группа:артефакт:версия, пакет R)
AARS = [
    ("androidx.core:core:1.19.1", "androidx.core"),
    ("androidx.lifecycle:lifecycle-runtime-android:2.11.0", "androidx.lifecycle.runtime"),
    ("androidx.lifecycle:lifecycle-viewmodel-android:2.11.0", "androidx.lifecycle.viewmodel"),
    ("androidx.media3:media3-exoplayer:1.11.1", "androidx.media3.exoplayer"),
]

os.makedirs(OUT, exist_ok=True)

# id из сгенерированного aapt2 R.java приложения: (тип, имя) -> id
app_ids = {}
app_r = os.path.join(ROOT, "build/gen/com/zerkinl/aura/R.java")
if os.path.exists(app_r):
    cur_type = None
    for line in open(app_r, encoding="utf-8", errors="replace"):
        m = re.search(r"class (\w+) \{", line)
        if m:
            cur_type = m.group(1)
        m = re.search(r"int (\w+)=(0x[0-9a-fA-F]+);", line)
        if m and cur_type:
            app_ids[(cur_type, m.group(1))] = m.group(2)

sources = []

# R.txt Gecko уже лежит в распакованном AAR
sources.append(("org.mozilla.geckoview",
                os.path.join(ROOT, "deps/gecko/R.txt")))

for coord, pkg in AARS:
    g, a, v = coord.split(":")
    url = "%s%s/%s/%s/%s-%s.aar" % (REPO, g.replace(".", "/"), a, v, a, v)
    aar = os.path.join(ROOT, "deps", "_rtxt_%s.aar" % a)
    try:
        urllib.request.urlretrieve(url, aar)
        txt = subprocess.run(["unzip", "-p", aar, "R.txt"],
                             capture_output=True, text=True, check=True).stdout
        open(os.path.join(ROOT, "deps", "rtxt_%s.txt" % a), "w").write(txt)
        sources.append((pkg, os.path.join(ROOT, "deps", "rtxt_%s.txt" % a)))
    except Exception as e:
        print("no R.txt for", coord, e)
    finally:
        if os.path.exists(aar):
            os.remove(aar)

for pkg, path in sources:
    if not os.path.exists(path):
        continue
    groups = {}
    for line in open(path, encoding="utf-8", errors="replace"):
        parts = line.split()
        if len(parts) < 3 or parts[0] not in ("int", "int[]"):
            continue
        typ, name = parts[1], parts[2]
        if parts[0] == "int[]":
            groups.setdefault(typ, []).append((name, None))
        else:
            groups.setdefault(typ, []).append((name, app_ids.get((typ, name), "0")))
    if not groups:
        continue
    d = os.path.join(OUT, *pkg.split("."))
    os.makedirs(d, exist_ok=True)
    sb = ["package %s;\n" % pkg, "public final class R {\n"]
    for typ, fields in groups.items():
        sb.append("    public static final class %s {\n" % typ)
        for name, val in fields:
            sb.append("        public static final int %s = %s;\n"
                      % (name, val if val else "0"))
        sb.append("    }\n")
    sb.append("}\n")
    open(os.path.join(d, "R.java"), "w").write("".join(sb))
    print("generated", pkg, sum(len(x) for x in groups.values()), "fields")
