#!/usr/bin/env python3
"""Сканирует все jar-ы GeckoView: находит отсутствующие классы и поля R-классов."""
import os
import re
import struct
import zipfile

ROOT = "/storage/emulated/0/Aura"
JARS = [os.path.join(ROOT, "deps/gecko/classes.jar")]
JD = os.path.join(ROOT, "deps/jars")
JARS += [os.path.join(JD, f) for f in sorted(os.listdir(JD)) if f.endswith(".jar")]

SYS_PREFIX = ("java/", "javax/", "android/", "org/w3c/", "org/xml/", "org/json/",
              "org/apache/http/", "dalvik/", "kotlin/", "sun/")


def parse_class(data):
    """Вернуть (описания классов, поля, к которым обращается класс)."""
    if len(data) < 10 or data[:4] != b"\xca\xfe\xba\xbe":
        return set(), set()
    n = struct.unpack_from(">H", data, 8)[0]
    pool = [None] * n
    i = 10
    k = 1
    while k < n:
        tag = data[i]
        i += 1
        if tag == 1:  # UTF8
            ln = struct.unpack_from(">H", data, i)[0]
            i += 2
            pool[k] = data[i:i + ln].decode("utf-8", "replace")
            i += ln
        elif tag in (3, 4):  # int, float
            i += 4
        elif tag in (5, 6):  # long, double
            i += 8
            k += 1
        elif tag in (7, 8, 16, 19, 20):  # Class, String, MethodType, ...
            pool[k] = ("ref", struct.unpack_from(">H", data, i)[0])
            i += 2
        elif tag == 9:  # Fieldref
            pool[k] = ("field",) + struct.unpack_from(">HH", data, i)
            i += 4
        elif tag == 10:  # Methodref
            pool[k] = ("method",) + struct.unpack_from(">HH", data, i)
            i += 4
        elif tag in (11, 12):  # InterfaceMethodref, NameAndType
            pool[k] = ("nt",) + struct.unpack_from(">HH", data, i)
            i += 4
        elif tag == 15:  # MethodHandle
            i += 3
        elif tag == 18:  # InvokeDynamic
            i += 4
        else:
            return set(), set()
        k += 1

    def utf(idx):
        v = pool[idx] if 0 <= idx < n else None
        return v if isinstance(v, str) else None

    def cls(idx):
        v = pool[idx] if 0 <= idx < n else None
        if isinstance(v, tuple) and v[0] == "ref":
            return utf(v[1])
        return None

    refs = set()
    fields = set()
    for v in pool:
        if not isinstance(v, tuple):
            continue
        if v[0] in ("field", "method"):
            c = cls(v[1])
            if c and c.startswith("L") and c.endswith(";"):
                refs.add(c[1:-1])
                if v[0] == "field":
                    nt = pool[v[2]] if v[2] < n else None
                    if isinstance(nt, tuple) and nt[0] == "nt":
                        fname = utf(nt[1])
                        if fname:
                            fields.add((c[1:-1], fname))
        elif v[0] == "ref":
            c = utf(v[1])
            if c and c.startswith("L") and c.endswith(";"):
                refs.add(c[1:-1])
    return refs, fields


defined = set()
all_refs = set()
all_fields = set()

for jar in JARS:
    with zipfile.ZipFile(jar) as z:
        for name in z.namelist():
            if not name.endswith(".class"):
                continue
            defined.add(name[:-6])
            refs, fields = parse_class(z.read(name))
            all_refs |= refs
            all_fields |= fields

missing = sorted(r for r in all_refs - defined
                 if not r.startswith(SYS_PREFIX))

rclasses = {}
missing_real = []
for m in missing:
    mm = re.match(r"^(.*?)(\$R)?(\$([A-Za-z0-9_]+))?$", m)
    if "$R" in m or re.search(r"(^|/)R(\$[A-Za-z0-9_]+)?$", m):
        rclasses[m] = sorted(f for c, f in all_fields if c == m)
    else:
        missing_real.append(m)

print("== missing real classes:", len(missing_real))
for m in missing_real:
    print("  ", m)
print("== missing R classes:", len(rclasses))
for c, fs in sorted(rclasses.items()):
    print("  ", c, "fields:", len(fs), fs[:12])

#更多地: может быть R без '$' и без '/R' — проверяем по префиксу
print("== всего классов:", len(defined), "ссылок:", len(all_refs))
