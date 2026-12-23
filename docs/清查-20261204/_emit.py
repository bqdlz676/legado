# 由 _rows.json 生成「代码清查标准表」（CSV + MD），全局连续编号，数据源=GitHub 远端快照
import json, os, csv

D = "/home/user/Doubao/chats/38454122521460994/legado/docs/清查-20261204"
rows = json.load(open(os.path.join(D, "_rows.json")))

SN = "origin/wip/q549-q553-20261129 @ 5958efb4b"
SNAP = "/home/user/Doubao/chats/38454122521460994/legado-origin-5958efb4b"

ZONE_CN = {"C1": "core·一段", "C2": "core·二段", "C3": "core·三段", "C4": "core·补段",
           "C5": "core·根", "A1": "app·顶层", "A2": "app·help/lib/model",
           "A3": "app·根", "A4": "app·ui", "A5": "app·ui根"}


def kt_lines(p):
    n = 0
    for dp, dns, fns in os.walk(p):
        for f in fns:
            if f.endswith(".kt"):
                n += open(os.path.join(dp, f), encoding="utf-8", errors="replace").read().count("\n")
    return n


# 未映射测试量：总测试行 - 已映射测试行
def total_tests(sub):
    root = os.path.join(SNAP, sub)
    files = 0
    lines = 0
    for dp, dns, fns in os.walk(root):
        for f in fns:
            if f.endswith(".kt"):
                files += 1
                lines += open(os.path.join(dp, f), encoding="utf-8", errors="replace").read().count("\n")
    return files, lines

c_tot = total_tests("core/src/test")
a_tot = total_tests("app/src/test")
x_tot = total_tests("app/src/androidTest")
c_map = sum(r["tfiles"] for r in rows if r["zone"].startswith("C")), sum(r["tlines"] for r in rows if r["zone"].startswith("C"))
a_map = sum(r["tfiles"] for r in rows if r["zone"].startswith("A")), sum(r["tlines"] for r in rows if r["zone"].startswith("A"))

extra = []
def addx(zone, module, tf, tl, anchor):
    if tf or tl:
        extra.append(dict(zone=zone, module=module, path=anchor, files=0, lines=0, nonblank=0,
                          decls=0, todos=0, tfiles=tf, tlines=tl, agg=True))
addx("T1", "core测试·未映射到同名包", c_tot[0] - c_map[0], c_tot[1] - c_map[1], "core/src/test")
addx("T2", "app测试·未映射到同名包", a_tot[0] - a_map[0], a_tot[1] - a_map[1], "app/src/test")
addx("T3", "app·androidTest", x_tot[0], x_tot[1], "app/src/androidTest")
rows = rows + extra

def status(r):
    if r["files"] == 0 and r["tfiles"] == 0:
        return "空"
    if r["files"] == 0:
        return "仅测试"
    if r["tfiles"] == 0:
        return "无测试"
    return "有码有测"

# 编号
for i, r in enumerate(rows, 1):
    r["no"] = "R-%03d" % i
    r["ratio"] = ("%.0f%%" % (100.0 * r["tlines"] / r["lines"])) if r["lines"] else "-"
    r["st"] = status(r)

HEAD = ["编号", "段", "模块", "包路径（相对仓库根）", "主代码文件", "主代码行", "非空行",
        "顶层声明", "TODO标记", "测试文件", "测试行", "测试行/主行", "状态", "证据锚"]

with open(os.path.join(D, "代码清查标准表.csv"), "w", newline="", encoding="utf-8") as f:
    w = csv.writer(f)
    w.writerow(HEAD)
    for r in rows:
        w.writerow([r["no"], r["zone"], r["module"], r["path"], r["files"], r["lines"],
                    r["nonblank"], r["decls"], r["todos"], r["tfiles"], r["tlines"],
                    r["ratio"], r["st"], r["path"]])

# ---------- 汇总 ----------
def agg_zone(zs):
    sel = [r for r in rows if r["zone"] in zs]
    return (len(sel), sum(r["files"] for r in sel), sum(r["lines"] for r in sel),
            sum(r["nonblank"] for r in sel), sum(r["decls"] for r in sel), sum(r["todos"] for r in sel),
            sum(r["tfiles"] for r in sel), sum(r["tlines"] for r in sel))

groups = [
    ("core 主代码", ["C1", "C2", "C3", "C4", "C5"]),
    ("core·一段(C1)", ["C1"]), ("core·二段(C2)", ["C2"]), ("core·三段(C3)", ["C3"]),
    ("core·补段(C4)", ["C4"]), ("core·根(C5)", ["C5"]),
    ("app 主代码", ["A1", "A2", "A3", "A4", "A5"]),
    ("app·顶层(A1)", ["A1"]), ("app·help/lib/model(A2)", ["A2"]), ("app·根(A3)", ["A3"]),
    ("app·ui(A4)", ["A4"]), ("app·ui根(A5)", ["A5"]),
    ("测试·core", ["C1", "C2", "C3", "C4", "C5", "T1"]),
    ("测试·app", ["A1", "A2", "A3", "A4", "A5", "T2"]),
    ("测试·androidTest", ["T3"]),
]
SUM = []
for i, (name, zs) in enumerate(groups, 1):
    n, f, l, nb, d, td, tf, tl = agg_zone(zs)
    SUM.append(dict(no="S-%02d" % i, name=name, rows=n, files=f, lines=l, nonblank=nb,
                    decls=d, todos=td, tfiles=tf, tlines=tl))

main_f = sum(r["files"] for r in rows)
main_l = sum(r["lines"] for r in rows)
test_f = sum(r["tfiles"] for r in rows)
test_l = sum(r["tlines"] for r in rows)

# 缺口清单（只按代码事实，不做功能判断）
gaps = []
g = 0
for r in rows:
    if r["zone"].startswith("T"):
        continue
    if r["files"] and r["tfiles"] == 0:
        g += 1
        gaps.append(("G-%03d" % g, r["module"], r["zone"], "无测试", r["lines"], r["path"]))
for r in rows:
    if r["zone"].startswith("T"):
        continue
    if r["files"] == 0 and r["tfiles"] > 0:
        g += 1
        gaps.append(("G-%03d" % g, r["module"], r["zone"], "根目录无主码(有测试)", r["tlines"], r["path"]))

# ---------- MD ----------
L = []
L.append("# 代码清查标准表（v1，2026-12-04）")
L.append("")
L.append("数据源：GitHub 远端 %s，由 git archive 导出干净快照后逐包实测；不含本地 542 项未提交改动。" % SN)
L.append("")
L.append("计数口径：只算 `*.kt`，排除 build/ 与 generated/；主代码行=文件内换行符计数（等同 `wc -l`）；非空行=去掉纯空白行；顶层声明=行首 class/object/interface/fun/val/var/typealias；TODO 标记=全文匹配 TODO|FIXME|未实现|NotImplemented。")
L.append("")
L.append("## 一、总账（编号 S-01 起）")
L.append("")
L.append("| 编号 | 项目 | 行数条目 | 主代码文件 | 主代码行 | 非空行 | 顶层声明 | TODO | 测试文件 | 测试行 |")
L.append("|---|---|---|---|---|---|---|---|---|---|")
for s in SUM:
    L.append("| %s | %s | %d | %d | %d | %d | %d | %d | %d | %d |" % (
        s["no"], s["name"], s["rows"], s["files"], s["lines"], s["nonblank"], s["decls"],
        s["todos"], s["tfiles"], s["tlines"]))
L.append("| S-16 | 全仓 .kt 合计（含 core/src、app/src 以外的 34 个） | - | 5020 | 798698 | - | - | - | - | - |")
L.append("| S-17 | app 主代码含 9 个 .java（4143 行） | - | 1548 | 281207 | - | - | - | - | - |")
L.append("| S-18 | 全仓 .java（99 文件 / 24119 行） | - | 99 | 24119 | - | - | - | - | - |")
L.append("| S-19 | 全仓 .py（data_scripts 等 315 文件 / 117705 行） | - | 315 | 117705 | - | - | - | - | - |")
L.append("| S-20 | 全仓 .xml（593 文件 / 34878 行） | - | 593 | 34878 | - | - | - | - | - |")
L.append("")
L.append("| S-99 | 全仓主代码合计 | %d | %d | %d | %d | %d | %d | %d | %d |" % (
    len(rows), main_f, main_l, sum(r["nonblank"] for r in rows), sum(r["decls"] for r in rows),
    sum(r["todos"] for r in rows), test_f, test_l))
L.append("")
L.append("测试/主代码行数比：%.1f%%（%d / %d）。" % (100.0 * test_l / main_l, test_l, main_l))
L.append("")
L.append("## 二、逐包明细（编号 R-001 起，共 %d 条）" % len(rows))
L.append("")
L.append("| " + " | ".join(HEAD) + " |")
L.append("|" + "---|" * len(HEAD))
for r in rows:
    L.append("| %s | %s | %s | %s | %d | %d | %d | %d | %d | %d | %d | %s | %s | %s |" % (
        r["no"], r["zone"], r["module"], r["path"], r["files"], r["lines"], r["nonblank"],
        r["decls"], r["todos"], r["tfiles"], r["tlines"], r["ratio"], r["st"], r["path"]))
L.append("")
L.append("## 三、代码侧缺口清单（编号 G-001 起，共 %d 条）" % len(gaps))
L.append("")
L.append("| 编号 | 模块 | 段 | 缺口类型 | 涉及行数 | 证据锚 |")
L.append("|---|---|---|---|---|---|")
for gp in gaps:
    L.append("| %s | %s | %s | %s | %d | %s |" % gp)
L.append("")
import subprocess
todo_lines = []
for sub in ("core/src/main", "app/src/main"):
    out = subprocess.run(["grep", "-rnE", "TODO|FIXME|未实现|NotImplemented", "--include=*.kt", sub],
                         cwd=SNAP, capture_output=True, text=True).stdout.strip().splitlines()
    todo_lines += out
L.append("## 四、代码侧待办标记逐条登记（编号 H-001 起，共 %d 处）" % len(todo_lines))
L.append("")
L.append("| 编号 | 锚点（文件::行） | 标记原文（截 90 字） |")
L.append("|---|---|---|")
for i, ln in enumerate(todo_lines, 1):
    f, line_no, txt = ln.split(":", 2)
    L.append("| H-%03d | %s::%s | %s |" % (i, f, line_no, txt.strip()[:90].replace("|", "/")))
L.append("")
open(os.path.join(D, "代码清查标准表.md"), "w", encoding="utf-8").write("\n".join(L))
print("rows", len(rows), "main", main_f, main_l, "tests", test_f, test_l, "gaps", len(gaps))
for s in SUM[:3]:
    print(s)
