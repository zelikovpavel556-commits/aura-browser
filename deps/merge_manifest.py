#!/usr/bin/env python3
"""Слить манифест GeckoView с манифестом Ауры в build/merged_manifest.xml."""
import os
import re
import sys

ROOT = "/storage/emulated/0/Aura"
BASE = os.path.join(ROOT, "app/AndroidManifest.xml")
GECKO = os.path.join(ROOT, "deps/gecko/AndroidManifest.xml")
OUT = os.path.join(ROOT, "build/merged_manifest.xml")

base = open(BASE, encoding="utf-8").read()
gecko = open(GECKO, encoding="utf-8").read()

# Всё внутри <application> Gecko: сервисы дочерних процессов, медиа, краш-хелпер.
m = re.search(r"<application[^>]*>(.*?)</application>", gecko, re.S)
if not m:
    sys.exit("не нашли <application> в манифесте GeckoView")
children = m.group(1)
children = re.sub(r"\s+tools:\w+=\"[^\"]*\"", "", children)

# Разрешения, которых нет в Ауре.
gperms = re.findall(r'<uses-permission\s+android:name="([^"]+)"\s*/>', gecko)
add_perms = []
for perm in gperms:
    if ('android:name="%s"' % perm) not in base:
        add_perms.append('    <uses-permission android:name="%s" />' % perm)

# queries нужны Gecko, чтобы видеть обработчики ACTION_VIEW.
q = re.search(r"<queries>.*?</queries>", gecko, re.S)
queries = q.group(0) if q else ""

# Открывающий тег <application> Ауры.
a = re.search(r"<application\b[^>]*>", base, re.S)
if not a:
    sys.exit("не нашли <application> в манифесте Ауры")
open_tag = a.group(0)

insert_at = a.end()
base = base[:insert_at] + "\n" + children + base[insert_at:]

if add_perms:
    p_at = base.find("<uses-permission")
    if p_at < 0:
        p_at = base.find("<application")
    base = base[:p_at] + "\n".join(add_perms) + "\n" + base[p_at:]

if queries and "<queries>" not in base:
    base = base.replace("<application", queries + "\n\n    <application", 1)

os.makedirs(os.path.dirname(OUT), exist_ok=True)
open(OUT, "w", encoding="utf-8").write(base)
print("manifest:", OUT, len(base), "bytes; permissions:", len(add_perms))
