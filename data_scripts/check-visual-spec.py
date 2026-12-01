#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""g83 视觉设计规格包自检（VISUAL-SPEC）。

为什么要有这道闸：用户口径是「先把功能做出来，然后视觉全部重新整理规范规格，设计规格重新自检之后再贴上去」。
「自检」如果只是人读一遍，就必然出现「规格写得很漂亮、贴上去尺寸对不上」；所以规格包必须有机器判据，
规格自检不过不许进入贴装阶段。

规格包位置：docs/视觉规格包/
  00-总则.md            视觉语言与栅格（人读）
  tokens.json           机器可读 token 表（颜色/间距/字阶/圆角/阴影/时长）
  02-屏规格/*.md        每屏规格（栅格/层级/三态/槽位清单）
  90-槽位对照表.json    槽 id → 规格条目 → 替换文件 → 缺失降级
  99-自检记录.md        每次自检的末行记录

判据：
  C1 token 完整性：每项必须 name/value/usage/user_overridable 齐备；spacing 为 4 的倍数；字阶 ≥12sp；触控 ≥48dp。
  C2 屏规格完整性：每份屏规格必须含「空态」「加载态」「错误态」「槽位清单」四块标记。
  C3 槽位闭合：tokens 与屏规格引用到的槽，必须都在 90-槽位对照表.json 里，且每槽有 fallback。
  C4 覆盖度：模块表里的每个编号必须在「屏规格」或「无视觉项清单」里有落点。
  C5 命名唯一：token 名不得与既有代码 token 重名（除非在 tokens.json 的 replaces 里声明映射）。

草稿豁免：tokens.json 里 "status": "draft" 时全部判据降为 WARN，末行给 PASS(draft)，允许骨架期落地。

用法：
  python3 data_scripts/check-visual-spec.py            # 自检规格包
  python3 data_scripts/check-visual-spec.py --selftest # 双向自测
退出码：0 PASS；1 FAIL；2 用法错。
"""
# 只读判定不得抢 .git/index.lock：满槽并发下主控提交会被判据的 git status 撞锁。
# 为什么在脚本顶部设：GIT_OPTIONAL_LOCKS=0 让 git 放弃刷新索引（只读足够）。
import os as _os; _os.environ.setdefault('GIT_OPTIONAL_LOCKS', '0')
import argparse
import io
import json
import os
import re
import sys
import tempfile

SPEC_DIR = os.path.join("docs", "视觉规格包")
MODULE_INDEX = os.path.join("docs", "落文-模块契约索引.md")
CODE_ROOT = os.path.join("app", "src", "main", "java", "io", "legado", "app")

SPACING_OK = lambda v: isinstance(v, (int, float)) and v > 0 and float(v) % 4 == 0
SCREEN_MARKERS = ("空态", "加载态", "错误态")
SLOT_MARK = re.compile(r"槽位|槽[:：]")


def load_json(p):
    with io.open(p, encoding="utf-8") as f:
        return json.load(f)


def check_tokens(spec_dir):
    fails, warns = [], []
    p = os.path.join(spec_dir, "tokens.json")
    if not os.path.isfile(p):
        return ["C1 tokens.json 缺失"], [], "missing"
    d = load_json(p)
    status = d.get("status", "")
    groups = d.get("tokens", {})
    if not isinstance(groups, dict) or not groups:
        return ["C1 tokens.json 无 tokens 分组"], [], status
    total = 0
    for gname, items in groups.items():
        if not isinstance(items, list):
            fails.append("C1 分组 %s 不是数组" % gname)
            continue
        for it in items:
            total += 1
            nm = it.get("name", "")
            for k in ("name", "value", "usage", "user_overridable"):
                if k not in it:
                    fails.append("C1 token %s 缺字段 %s" % (nm or "?", k))
            if gname == "spacing" and not SPACING_OK(it.get("value")):
                fails.append("C1 spacing %s 值 %r 不是 4 的倍数" % (nm, it.get("value")))
            if gname == "type" and isinstance(it.get("value"), (int, float)) and it["value"] < 12:
                fails.append("C1 字阶 %s 值 %r < 12sp" % (nm, it.get("value")))
            if gname == "touch" and isinstance(it.get("value"), (int, float)) and it["value"] < 48:
                fails.append("C1 触控 %s 值 %r < 48dp" % (nm, it.get("value")))
    if total == 0:
        fails.append("C1 tokens 为空")
    return fails, warns, status


def check_screens(spec_dir):
    fails = []
    d = os.path.join(spec_dir, "02-屏规格")
    if not os.path.isdir(d):
        return ["C2 缺 02-屏规格/ 目录"], [], 0
    files = sorted(f for f in os.listdir(d) if f.endswith(".md"))
    names = []
    for f in files:
        body = io.open(os.path.join(d, f), encoding="utf-8").read()
        miss = [m for m in SCREEN_MARKERS if m not in body]
        if not SLOT_MARK.search(body):
            miss.append("槽位清单")
        if miss:
            fails.append("C2 %s 缺块：%s" % (f, "/".join(miss)))
        names.append(f)
    if not files:
        fails.append("C2 屏规格为空")
    return fails, names, len(files)


def check_slots(spec_dir, screen_names):
    fails = []
    p = os.path.join(spec_dir, "90-槽位对照表.json")
    if not os.path.isfile(p):
        return ["C3 90-槽位对照表.json 缺失"], {}
    d = load_json(p)
    slots = d.get("slots", [])
    if not slots:
        return ["C3 槽位表为空"], {}
    ids = {}
    for s in slots:
        sid = s.get("id", "")
        if not sid:
            fails.append("C3 存在无 id 的槽")
            continue
        if sid in ids:
            fails.append("C3 槽 id 重复：%s" % sid)
        ids[sid] = s
        for k in ("file", "fallback", "spec_ref"):
            if not s.get(k):
                fails.append("C3 槽 %s 缺字段 %s" % (sid, k))
    # 屏规格里点名的 `槽：xxx` 必须在表内
    d2 = os.path.join(spec_dir, "02-屏规格")
    if os.path.isdir(d2):
        for f in screen_names:
            body = io.open(os.path.join(d2, f), encoding="utf-8").read()
            for m in re.findall(r"槽[:：]\s*`?([A-Za-z0-9_./-]+)`?", body):
                if m not in ids:
                    fails.append("C3 %s 引用未登记槽 %s" % (f, m))
    return fails, ids


def check_coverage(spec_dir):
    fails = []
    if not os.path.isfile(MODULE_INDEX):
        return ["C4 模块表缺失，无法判覆盖度"]
    lines = io.open(MODULE_INDEX, encoding="utf-8").read().splitlines()
    ids = set()
    for l in lines[180:240]:
        t = l.strip()
        if not t.startswith("|") or t.count("|") < 2:
            continue
        cell = t.split("|")[1]
        ids |= set(re.findall(r"(?:U|D|B)\d+|M-\d+", cell))
    if not ids:
        return ["C4 模块表解析到 0 个编号——判据失效，不许 PASS"]
    covered = set()
    base = os.path.join(spec_dir, "02-屏规格")
    if os.path.isdir(base):
        for f in os.listdir(base):
            if f.endswith(".md"):
                # 文件名本身即落点（U1.md 就是 U1 的屏规格），正文里再出现的编号也算
                covered |= set(re.findall(r"\b(U\d+|D\d+|B\d+|M-\d+)\b", f))
                body = io.open(os.path.join(base, f), encoding="utf-8").read()
                covered |= set(re.findall(r"\b(U\d+|D\d+|B\d+|M-\d+)\b", body))
    novis = os.path.join(spec_dir, "10-无视觉项清单.md")
    if os.path.isfile(novis):
        covered |= set(re.findall(r"\b(U\d+|D\d+|B\d+|M-\d+)\b", io.open(novis, encoding="utf-8").read()))
    miss = sorted(ids - covered)
    if miss:
        fails.append("C4 未覆盖模块编号 %d 个：%s" % (len(miss), ",".join(miss)))
    return fails


def check_naming(spec_dir):
    fails = []
    p = os.path.join(spec_dir, "tokens.json")
    d = load_json(p) if os.path.isfile(p) else {}
    replaces = set(map(str, d.get("replaces", [])))
    names = set()
    for items in d.get("tokens", {}).values():
        for it in items if isinstance(items, list) else []:
            if it.get("name"):
                names.add(it["name"])
    existing = set()
    if os.path.isdir(CODE_ROOT):
        pat = re.compile(r"\b(?:val|object)\s+(?:const\s+)?([A-Z][A-Za-z0-9]{2,})\s*[:=]")
        for dp, _, fn in os.walk(CODE_ROOT):
            for f in fn:
                if f.endswith(".kt") and ("Token" in f or "theme" in dp):
                    txt = io.open(os.path.join(dp, f), encoding="utf-8", errors="ignore").read()
                    existing |= set(pat.findall(txt))
    clash = sorted(n for n in names if n in existing and n not in replaces)
    if clash:
        fails.append("C5 token 名与既有代码重名且未声明 replaces：%s" % ",".join(clash[:10]))
    return fails


LEGACY_MARKS = ("规格设计-", "规格候选-", "视觉基准")


def check_legacy_refs(spec_dir):
    """C6：规格包不许把已作废的旧视觉规格当依据。

    为什么：用户已判旧视觉规格全部作废、只作参考。规格包若引用旧文件名（色号/构图/基准图），
    等于把作废件偷偷复活。允许出现的前提是同处标注「作废」或「参考」。
    """
    fails = []
    for dp, _, fn in os.walk(spec_dir):
        for f in fn:
            if not f.endswith((".md", ".json")):
                continue
            path = os.path.join(dp, f)
            for i, l in enumerate(io.open(path, encoding="utf-8", errors="ignore").read().splitlines(), 1):
                if any(k in l for k in LEGACY_MARKS) and not ("作废" in l or "参考" in l or "legacy" in l.lower()):
                    fails.append("C6 %s:%d 引用旧视觉规格且未标注作废/参考" % (os.path.relpath(path, spec_dir), i))
    return fails


def run(spec_dir):
    fails, warns = [], []
    f1, _, status = check_tokens(spec_dir)
    f2, names, nscreen = check_screens(spec_dir)
    f3, slots = check_slots(spec_dir, names)
    f4 = check_coverage(spec_dir)
    f5 = check_naming(spec_dir)
    f6 = check_legacy_refs(spec_dir)
    fails = f1 + f2 + f3 + f4 + f5 + f6
    fatal = any("判据失效" in x for x in fails)
    draft = (status == "draft") and not fatal
    if draft:
        warns = ["DRAFT 降级：" + x for x in fails]
        fails = []
    for w in warns[:10]:
        print("WARN " + w)
    if len(warns) > 10:
        print("WARN …共 %d 条 DRAFT 降级" % len(warns))
    if fails:
        for x in fails[:15]:
            print("FAIL " + x)
        print("VISUAL-SPEC: FAIL（屏规格 %d 份 / 槽 %d / 判红 %d 条）" % (nscreen, len(slots), len(fails)))
        return 1
    print("VISUAL-SPEC: PASS（屏规格 %d 份 / 槽 %d / 判红 0 条%s）"
          % (nscreen, len(slots), "/ DRAFT 降级 %d 条" % len(warns) if draft else ""))
    return 0


def selftest():
    ok = True
    with tempfile.TemporaryDirectory() as td:
        spec = os.path.join(td, "spec")
        os.makedirs(os.path.join(spec, "02-屏规格"))
        good_tokens = {
            "status": "final",
            "tokens": {
                "spacing": [{"name": "sp4", "value": 4, "usage": "最小间距", "user_overridable": False}],
                "type": [{"name": "body", "value": 16, "usage": "正文", "user_overridable": True}],
                "touch": [{"name": "tap", "value": 48, "usage": "触控目标", "user_overridable": False}],
            },
        }
        io.open(os.path.join(spec, "tokens.json"), "w", encoding="utf-8").write(json.dumps(good_tokens))
        io.open(os.path.join(spec, "90-槽位对照表.json"), "w", encoding="utf-8").write(json.dumps(
            {"slots": [{"id": "app_icon", "file": "user_skin/app_icon.png", "fallback": "res 兜底图标",
                        "spec_ref": "00-总则#图标"}]}))
        screen_body = "空态：无\n加载态：骨架\n错误态：重试\n槽：app_icon\n"
        io.open(os.path.join(spec, "02-屏规格", "U1.md"), "w", encoding="utf-8").write(screen_body)
        io.open(os.path.join(spec, "10-无视觉项清单.md"), "w", encoding="utf-8").write("D1 D2 D3 D4\n")

        global SPEC_DIR, MODULE_INDEX, CODE_ROOT
        old = (SPEC_DIR, MODULE_INDEX, CODE_ROOT)
        SPEC_DIR, MODULE_INDEX, CODE_ROOT = spec, os.path.join(td, "none.md"), os.path.join(td, "none")
        try:
            # C4 需要模块表；没有模块表时必须 FAIL 而不是静默 PASS
            r = run(spec)
            ok &= (r == 1)
            print("[selftest] 模块表缺失必须判红 → %s" % ("PASS" if r == 1 else "FAIL"))

            # 造一个最小模块表：U1/D1 两行
            with io.open(MODULE_INDEX, "w", encoding="utf-8") as f:
                f.write("\n" * 185 + "| U1 | 组件库 | x |\n| D1 | 字典 | y |\n")
            r = run(spec)
            ok &= (r == 0)
            print("[selftest] 好样本必须 PASS → %s" % ("PASS" if r == 0 else "FAIL"))

            # 负样本：spacing 非 4 倍数
            bad = json.loads(json.dumps(good_tokens))
            bad["tokens"]["spacing"][0]["value"] = 5
            io.open(os.path.join(spec, "tokens.json"), "w", encoding="utf-8").write(json.dumps(bad))
            r = run(spec)
            ok &= (r == 1)
            print("[selftest] spacing 非 4 倍数判红 → %s" % ("PASS" if r == 1 else "FAIL"))

            # 负样本：草稿降级
            bad["status"] = "draft"
            io.open(os.path.join(spec, "tokens.json"), "w", encoding="utf-8").write(json.dumps(bad))
            r = run(spec)
            ok &= (r == 0)
            print("[selftest] draft 降级为 WARN → %s" % ("PASS" if r == 0 else "FAIL"))
            bad["status"] = "final"

            # 负样本：屏规格缺三态
            io.open(os.path.join(spec, "02-屏规格", "U1.md"), "w", encoding="utf-8").write("空态：无\n槽：app_icon\n")
            io.open(os.path.join(spec, "tokens.json"), "w", encoding="utf-8").write(json.dumps(good_tokens))
            r = run(spec)
            ok &= (r == 1)
            print("[selftest] 屏规格缺三态判红 → %s" % ("PASS" if r == 1 else "FAIL"))
            io.open(os.path.join(spec, "02-屏规格", "U1.md"), "w", encoding="utf-8").write(screen_body)

            # 负样本：引用未登记槽
            io.open(os.path.join(spec, "02-屏规格", "U1.md"), "w", encoding="utf-8").write(screen_body + "槽：ghost\n")
            r = run(spec)
            ok &= (r == 1)
            print("[selftest] 未登记槽判红 → %s" % ("PASS" if r == 1 else "FAIL"))
            io.open(os.path.join(spec, "02-屏规格", "U1.md"), "w", encoding="utf-8").write(screen_body)

            # 负样本：覆盖度缺口（模块表新增 U2，但无 U2 屏规格也无清单落点）
            io.open(os.path.join(spec, "10-无视觉项清单.md"), "w", encoding="utf-8").write("D1\n")
            with io.open(MODULE_INDEX, "w", encoding="utf-8") as f:
                f.write("\n" * 185 + "| U1 | 组件库 | x |\n| U2 | 未落点 | x |\n| D1 | 字典 | y |\n")
            r = run(spec)
            ok &= (r == 1)
            print("[selftest] 覆盖度缺口判红 → %s" % ("PASS" if r == 1 else "FAIL"))
            with io.open(MODULE_INDEX, "w", encoding="utf-8") as f:
                f.write("\n" * 185 + "| U1 | 组件库 | x |\n| D1 | 字典 | y |\n")

            # 负样本：槽缺 fallback
            io.open(os.path.join(spec, "90-槽位对照表.json"), "w", encoding="utf-8").write(json.dumps(
                {"slots": [{"id": "app_icon", "file": "x.png", "fallback": "", "spec_ref": "s"}]}))
            r = run(spec)
            ok &= (r == 1)
            print("[selftest] 槽缺 fallback 判红 → %s" % ("PASS" if r == 1 else "FAIL"))

            # 恢复槽表（上一条夹具把它改坏了）
            io.open(os.path.join(spec, "90-槽位对照表.json"), "w", encoding="utf-8").write(json.dumps(
                {"slots": [{"id": "app_icon", "file": "filesDir/user_skin/app_icon", "fallback": "res 兜底图标",
                            "spec_ref": "00-总则#图标"}]}))
            # 负样本 C6：引用旧视觉规格未标注
            io.open(os.path.join(spec, "02-屏规格", "U1.md"), "w", encoding="utf-8").write(
                screen_body + "配色照 docs/视觉基准-名著沙盘.md\n")
            r = run(spec)
            ok &= (r == 1)
            print("[selftest] 引用旧视觉规格未标注判红 → %s" % ("PASS" if r == 1 else "FAIL"))

            # 好样本 C6：标注作废后允许出现
            io.open(os.path.join(spec, "02-屏规格", "U1.md"), "w", encoding="utf-8").write(
                screen_body + "旧件 docs/视觉基准-名著沙盘.md 已作废，仅参考\n")
            r = run(spec)
            ok &= (r == 0)
            print("[selftest] 标注作废后允许参考 → %s" % ("PASS" if r == 0 else "FAIL"))
            io.open(os.path.join(spec, "02-屏规格", "U1.md"), "w", encoding="utf-8").write(screen_body)
        finally:
            SPEC_DIR, MODULE_INDEX, CODE_ROOT = old
    print("SELFTEST: %s" % ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--spec-dir", default=SPEC_DIR)
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    return run(a.spec_dir)


if __name__ == "__main__":
    sys.exit(main())
