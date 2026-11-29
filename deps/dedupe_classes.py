#!/usr/bin/env python3
"""Убрать одинаковые классы из разных jar-ов — d8 не терпит дубликатов."""
import os
import zipfile

ROOT = "/storage/emulated/0/Aura"
JARS = [os.path.join(ROOT, "deps/gecko/classes.jar")]
JD = os.path.join(ROOT, "deps/jars")
JARS += [os.path.join(JD, f) for f in sorted(os.listdir(JD)) if f.endswith(".jar")]

seen = set()
for jar in JARS:
    with zipfile.ZipFile(jar) as z:
        infos = z.infolist()
    keep, drop = [], []
    for info in infos:
        if info.filename.endswith(".class"):
            name = info.filename[:-6]
            if name in seen:
                drop.append(info.filename)
                continue
            seen.add(name)
        keep.append(info)
    if not drop:
        continue
    tmp = jar + ".new"
    with zipfile.ZipFile(jar) as src, zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as dst:
        for info in keep:
            dst.writestr(info, src.read(info.filename))
    os.replace(tmp, jar)
    print(os.path.basename(jar), "dropped", len(drop), "duplicates")
print("unique classes:", len(seen))
