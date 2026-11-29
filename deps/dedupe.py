#!/usr/bin/env python3
"""Оставить по одной версии каждой библиотеки: убрать дубли классов для d8."""
import os
import re
import zipfile

D = "/storage/emulated/0/Aura/deps/jars"
groups = {}
for f in os.listdir(D):
    if not f.endswith(".jar"):
        continue
    # annotation-jvm-1.11.0.jar -> annotation; kotlinx-coroutines-core-1.7.3 -> kotlinx-coroutines-core
    name = re.sub(r"-\d.*$", "", f[:-4])
    name = re.sub(r"-jvm$", "", name)
    groups.setdefault(name, []).append(f)

removed = 0
for name, files in groups.items():
    if len(files) < 2:
        continue
    scored = []
    for f in files:
        try:
            with zipfile.ZipFile(os.path.join(D, f)) as z:
                n = sum(1 for x in z.namelist() if x.endswith(".class"))
        except Exception:
            n = 0
        scored.append((n, f))
    scored.sort(reverse=True)
    print(name, "->", scored[0][1], "(", scored[0][0], "classes ); dropped:",
          ", ".join(x[1] for x in scored[1:]))
    for _, f in scored[1:]:
        os.remove(os.path.join(D, f))
        removed += 1
print("removed", removed)
