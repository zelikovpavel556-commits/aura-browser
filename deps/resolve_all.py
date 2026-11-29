#!/usr/bin/env python3
"""Рекурсивно скачать ВСЕ зависимости GeckoView и положить классы в deps/jars."""
import os
import re
import subprocess
import urllib.request
import xml.etree.ElementTree as ET

ROOT = "/storage/emulated/0/Aura"
OUT = os.path.join(ROOT, "deps/jars")
TMP = os.path.join(ROOT, "deps/_resolve")
os.makedirs(OUT, exist_ok=True)
os.makedirs(TMP, exist_ok=True)

REPOS = [
    "https://dl.google.com/dl/android/maven2/",
    "https://repo1.maven.org/maven2/",
    "https://maven.mozilla.org/maven2/",
]

seen = set()


def download(url, dest):
    try:
        urllib.request.urlretrieve(url, dest)
        return os.path.getsize(dest) > 100
    except Exception:
        if os.path.exists(dest):
            os.remove(dest)
        return False


def fetch(coord):
    """Вернуть список jar-файлов с классами для координаты."""
    g, a, v = coord.split(":")
    base = "%s/%s/%s/%s-%s" % (g.replace(".", "/"), a, v, a, v)
    urls = [r + base for r in REPOS]
    dest = os.path.join(OUT, a + "-" + v + ".jar")
    if os.path.exists(dest):
        try:
            with __import__("zipfile").ZipFile(dest) as z:
                if any(n.endswith(".class") for n in z.namelist()):
                    return [dest]
        except Exception:
            pass

    for url in urls:
        tmp = os.path.join(TMP, "artifact.jar")
        if download(url + ".jar", tmp):
            try:
                import zipfile
                with zipfile.ZipFile(tmp) as z:
                    names = z.namelist()
                if any(n.endswith(".class") for n in names):
                    os.rename(tmp, dest)
                    return [dest]
            except Exception:
                pass
            os.remove(tmp)

        # KMP-артефакт: реальные классы в -jvm / -android
        for suffix, ext in (("-jvm", ".jar"), ("-android", ".aar")):
            new_a = a + suffix
            new_base = "%s/%s/%s/%s-%s" % (g.replace(".", "/"), new_a, v, new_a, v)
            candidates = [r + new_base + ext for r in REPOS]
            ok = False
            for u in candidates:
                if download(u, tmp):
                    ok = True
                    break
            if not ok:
                continue
            if True:
                if ext == ".aar":
                    try:
                        subprocess.run(["unzip", "-p", tmp, "classes.jar"],
                                       stdout=open(dest, "wb"), check=True,
                                       stderr=subprocess.DEVNULL)
                    except Exception:
                        os.remove(tmp)
                        continue
                else:
                    os.rename(tmp, dest)
                if os.path.exists(dest) and os.path.getsize(dest) > 100:
                    import zipfile
                    try:
                        with zipfile.ZipFile(dest) as z:
                            if any(n.endswith(".class") for n in z.namelist()):
                                return [dest]
                    except Exception:
                        pass
                os.remove(tmp)

        # AAR с classes.jar
        if download(url + ".aar", tmp):
            try:
                subprocess.run(["unzip", "-p", tmp, "classes.jar"],
                               stdout=open(dest, "wb"), check=True,
                               stderr=subprocess.DEVNULL)
            except Exception:
                os.remove(tmp)
                continue
            os.remove(tmp)
            if os.path.getsize(dest) > 100:
                return [dest]
    print("NO CLASSES", coord)
    return []


def deps_from_pom(coord):
    g, a, v = coord.split(":")
    base = "%s/%s/%s/%s-%s.pom" % (g.replace(".", "/"), a, v, a, v)
    for r in REPOS:
        data = None
        try:
            data = urllib.request.urlopen(r + base, timeout=30).read()
        except Exception:
            continue
        if not data or data.lstrip()[:1] != b"<":
            continue
        try:
            root = ET.fromstring(data)
        except Exception:
            return []
        out = []
        ns = "{http://maven.apache.org/POM/4.0.0}"
        for d in root.iter(ns + "dependency"):
            scope = d.find(ns + "scope")
            if scope is not None and scope.text not in (None, "compile", "runtime"):
                continue
            opt = d.find(ns + "optional")
            if opt is not None and opt.text == "true":
                continue
            gid = d.find(ns + "groupId")
            aid = d.find(ns + "artifactId")
            ver = d.find(ns + "version")
            if gid is None or aid is None or ver is None:
                continue
            if not all(x.text for x in (gid, aid, ver)):
                continue
            if "$" in (ver.text or ""):
                continue
            out.append("%s:%s:%s" % (gid.text, aid.text, ver.text))
        return out
    return []


queue = ["org.mozilla.geckoview:geckoview-arm64-v8a:161.0.20261118180411"]
added = 0
while queue:
    coord = queue.pop(0)
    if coord in seen:
        continue
    seen.add(coord)
    jars = fetch(coord)
    added += len(jars)
    for dep in deps_from_pom(coord):
        if dep not in seen:
            queue.append(dep)

print("processed", len(seen), "artifacts, jars:", added)
