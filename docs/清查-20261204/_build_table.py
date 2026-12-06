# 生成「代码清查标准表」：数据源为 GitHub 远端快照，逐包实测，逐行编号
import os, re, subprocess, csv, json

SNAP = "/home/user/Doubao/chats/38454122521460994/legado-origin-5958efb4b"
CORE = os.path.join(SNAP, "core/src/main/java/io/legado/app/core")
APP = os.path.join(SNAP, "app/src/main/java/io/legado/app")
CORET = os.path.join(SNAP, "core/src/test/java/io/legado/app/core")
APPT = os.path.join(SNAP, "app/src/test/java/io/legado/app")
ANDROIDT = os.path.join(SNAP, "app/src/androidTest/java/io/legado/app")

DECL = re.compile(r'^(?:internal |private |public |abstract |open |sealed |data |enum |value |annotation |inline |suspend |operator |tailrec )*(?:class|object|interface|fun|val|var|typealias)\b')
TODO = re.compile(r'TODO|FIXME|未实现|NotImplemented')

def kt_files(root):
    out = []
    for dp, dns, fns in os.walk(root):
        dns[:] = [d for d in dns if d not in ("build", ".gradle", "generated")]
        for f in fns:
            if f.endswith(".kt"):
                out.append(os.path.join(dp, f))
    return out

def stat(root, direct_only=False):
    if direct_only:
        files = sorted(os.path.join(root, f) for f in os.listdir(root)
                       if f.endswith(".kt")) if os.path.isdir(root) else []
    else:
        files = kt_files(root) if os.path.isdir(root) else []
    lines = nonblank = decls = todos = 0
    for p in files:
        try:
            txt = open(p, encoding="utf-8", errors="replace").read()
        except Exception:
            continue
        lines += txt.count("\n")
        for ln in txt.splitlines():
            if ln.strip():
                nonblank += 1
                if DECL.match(ln.strip()):
                    decls += 1
            if TODO.search(ln):
                todos += 1
    return dict(files=len(files), lines=lines, nonblank=nonblank, decls=decls, todos=todos)

def subpkgs(root):
    if not os.path.isdir(root):
        return []
    return sorted(d for d in os.listdir(root) if os.path.isdir(os.path.join(root, d)))

rows = []
def add(zone, module, path, tests_path, direct=False):
    s = stat(path, direct)
    t = stat(tests_path, direct) if tests_path else dict(files=0, lines=0)
    rows.append(dict(zone=zone, module=module,
                     path=path.replace(SNAP + "/", ""),
                     files=s["files"], lines=s["lines"], nonblank=s["nonblank"],
                     decls=s["decls"], todos=s["todos"],
                     tfiles=t["files"], tlines=t["lines"]))

# C1/C2/C3 三段 core（保持与派单一致的三段划分，便于和旧账对账）
C1 = "a11y a2 annotate anomaly astro audio backup badge batch book bootstrap bubble cache campaign caption card charset chronicle component compute cover data dedupe dict export font gesture globe habit".split()
C2 = "health host i18n importer index ink lang layers lexicon link lock meta motion note notify observer pack perf person port preset provider quote rate reading recommend relation relativity".split()
C3 = "render rule sandbox schedule search select session settings share sheet shelf sky sort stats sync tag tagcloud terrain text theme thumb timeline topic topics voice wire zip zoom".split()
rest = [p for p in subpkgs(CORE) if p not in set(C1) | set(C2) | set(C3)]

for zone, names in (("C1", C1), ("C2", C2), ("C3", C3)):
    for n in names:
        add(zone, n, os.path.join(CORE, n), os.path.join(CORET, n))
for n in rest:
    add("C4", n, os.path.join(CORE, n), os.path.join(CORET, n))
# core 根散装
add("C5", "core根", CORE, CORET, direct=True)

# app：顶层包（help/lib/model 展开一层）
APP_TOP = "a api audio base constant data exception receiver service utils web".split()
for n in APP_TOP:
    add("A1", n, os.path.join(APP, n), os.path.join(APPT, n))
for n in ("help", "lib", "model"):
    add("A2", n + "(本级)", os.path.join(APP, n), os.path.join(APPT, n), direct=True)
    for sub in subpkgs(os.path.join(APP, n)):
        add("A2", n + "/" + sub, os.path.join(APP, n, sub), os.path.join(APPT, n, sub))
add("A3", "app根", APP, APPT, direct=True)
for n in subpkgs(os.path.join(APP, "ui")):
    add("A4", "ui/" + n, os.path.join(APP, "ui", n), os.path.join(APPT, "ui", n))
add("A5", "ui根", os.path.join(APP, "ui"), os.path.join(APPT, "ui"), direct=True)

for r in rows:
    r["agg"] = False
json.dump(rows, open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "_rows.json"), "w"), ensure_ascii=False, indent=1)
print("rows", len(rows))
m=[r for r in rows if not r["agg"]]
print("parts files", sum(r["files"] for r in m), "lines", sum(r["lines"] for r in m))
print("parts tests files", sum(r["tfiles"] for r in m), "lines", sum(r["tlines"] for r in m))
