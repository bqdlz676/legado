#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""g82 视觉与运作代码分离（VISUAL-SEP）。

为什么要有这道闸：用户口径是「视觉 = 所有能看到的东西（都不合格），必须与运作代码彻底分开」。
落到代码面就一句判据：**「看到的」只能写在界面域，「运作的」不许出现任何视觉符号**。
没有机械判据时，dp/sp/颜色会以「就调一下间距」的名义不断渗回运作代码，分离永远是口号。

四道判据：
  C1 运作域（help/data/service/model/api/utils/lib/base 等非 ui 包）每文件视觉符号数不得超过基线（新增即红）。
  C2 运作域视觉符号总数只许降（棘轮，W-08）。
  C3 界面域（ui/**）视觉符号总数只许降（棘轮，W-08）。
  C4 （audit）`R.drawable/mipmap/anim/raw` 与 `assets/fonts` 只许出现在槽读取器允许目录，其余处只登记不判红。
     —— 槽读取器尚未落地（见 docs/规范-视觉与运作代码分离.md 迁移批次 B1），故 C4 先 audit。

视觉符号 = Color(0x…) / Color.Named / 数字.dp / 数字.sp / R.drawable|mipmap|anim|raw / painterResource / BitmapFactory.decode / FontFamily( / assets/fonts。

域定义（唯一，不允许各单自定义）：
  界面域 = 相对路径以 `ui/` 开头（"看到的"）。
  运作域 = 其余全部（"运作的"）。

用法：
  python3 data_scripts/check-visual-separation.py                     # 全量，对基线
  python3 data_scripts/check-visual-separation.py --changed           # 只看 git 改动文件
  python3 data_scripts/check-visual-separation.py <单文件 | 目录>      # 指定范围
  python3 data_scripts/check-visual-separation.py --baseline-update   # 收窄/重记基线（只许收紧，见下）
  python3 data_scripts/check-visual-separation.py --selftest          # 双向自测
  python3 data_scripts/check-visual-separation.py --stats             # 只打统计，不判红

退出码：0 全绿；1 有 FAIL；2 用法错；3 基线缺失。
"""
import argparse
import io
import json
import os
import re
import subprocess
import sys
import tempfile

ROOT_DEFAULT = os.path.join("app", "src", "main", "java", "io", "legado", "app")
BASELINE_DEFAULT = os.path.join("docs", "基线-视觉分离.json")
UI_PREFIX = "ui/"
# 槽读取器允许目录（C4 audit 用）：只有这些地方可以直接引用 R.drawable / assets/fonts
SLOT_READER_DIRS = ("ui/components", "ui/card", "ui/font", "ui/theme", "lib/theme", "ui/skin")

PATTERNS = {
    "color": re.compile(r"Color\(\s*0x[0-9A-Fa-f]{6,8}|\bColor\.(White|Black|Red|Green|Blue|Gray|Grey|Yellow|Cyan|Magenta|Transparent)\b"),
    "size": re.compile(r"\b\d+(?:\.\d+)?\.(?:dp|sp)\b"),
    "res": re.compile(r"\bR\.(?:drawable|mipmap|anim|raw)\."),
    "img": re.compile(r"\b(?:painterResource|BitmapFactory\.decode)"),
    "font": re.compile(r"\bFontFamily\(|assets/fonts"),
}


def strip_comments(text):
    """剥掉 // 与 /* */ 注释面：判据对象是代码面，注释里写 12.dp 不算违规。"""
    out = []
    i, n = 0, len(text)
    in_str = False
    while i < n:
        c = text[i]
        if in_str:
            out.append(c)
            if c == "\\" and i + 1 < n:
                out.append(text[i + 1])
                i += 2
                continue
            if c == '"':
                in_str = False
            i += 1
            continue
        if c == '"':
            in_str = True
            out.append(c)
            i += 1
            continue
        if c == "/" and i + 1 < n and text[i + 1] == "/":
            while i < n and text[i] != "\n":
                i += 1
            continue
        if c == "/" and i + 1 < n and text[i + 1] == "*":
            i += 2
            while i + 1 < n and not (text[i] == "*" and text[i + 1] == "/"):
                i += 1
            i += 2
            continue
        out.append(c)
        i += 1
    return "".join(out)


def count_hits(path):
    with io.open(path, encoding="utf-8", errors="ignore") as f:
        code = strip_comments(f.read())
    c = {k: len(p.findall(code)) for k, p in PATTERNS.items()}
    c["total"] = sum(c.values())
    return c


def collect(root, targets=None):
    files = []
    if targets:
        for t in targets:
            if os.path.isdir(t):
                for dp, _, fn in os.walk(t):
                    files += [os.path.join(dp, f) for f in fn if f.endswith(".kt")]
            elif os.path.isfile(t) and t.endswith(".kt"):
                files.append(t)
            else:
                # ENV(rc=3)：显式传入的范围不存在或非 .kt，属输入错误，验不了。
                print("VISUAL-SEP: ENV（范围不存在或非 .kt：%s）" % t)
                sys.exit(3)
    else:
        for dp, _, fn in os.walk(root):
            files += [os.path.join(dp, f) for f in fn if f.endswith(".kt")]
    return sorted(set(files))


def rel_of(p, root):
    try:
        r = os.path.relpath(os.path.abspath(p), os.path.abspath(root))
    except ValueError:
        return p
    return r.replace(os.sep, "/")


def summarize(root, files):
    op_total = ui_total = 0
    op_files, ui_files, c4 = {}, {}, []
    for p in files:
        rel = rel_of(p, root)
        c = count_hits(p)
        if c["total"] == 0:
            continue
        if rel.startswith(UI_PREFIX):
            ui_total += c["total"]
            ui_files[rel] = c["total"]
        else:
            op_total += c["total"]
            op_files[rel] = c["total"]
        if (c["res"] or "font" in c and c["font"]):
            if not rel.startswith(SLOT_READER_DIRS):
                c4.append((rel, c["res"], c["font"]))
    return op_total, op_files, ui_total, ui_files, c4


def load_baseline(path):
    if not os.path.isfile(path):
        return None
    with io.open(path, encoding="utf-8") as f:
        return json.load(f)


def run(args):
    root = args.root
    if not os.path.isdir(root):
        # ENV（rc=3）：源码根不存在属环境/输入错误——验不了，不是空集，必须记失败。
        print("VISUAL-SEP: FAIL（源码根不存在：%s）" % root)
        return 3
    targets = args.paths or None
    if args.changed:
        try:
            out = subprocess.check_output(
                ["git", "diff", "--name-only", "HEAD"], text=True, stderr=subprocess.DEVNULL
            )
        except Exception:
            # ENV（rc=3）：git 执行失败属环境/输入错误——拿不到改动范围，验不了；
            # 异常空集不许吞成"无改动"判 PASS，也不许按 EMPTY 放行。
            print("VISUAL-SEP: FAIL（--changed：git diff 执行失败，无法判定改动范围）")
            return 3
        targets = [l.strip() for l in out.splitlines() if l.strip().endswith(".kt") and os.path.isfile(l)]
        if not targets:
            # EMPTY（rc=2）：git diff 成功、改动面 0 个 .kt＝本轮无可验对象；
            # 空集不判 PASS（假绿），也不判红。git 断裂已在上方 rc=3。
            print("VISUAL-SEP: EMPTY（无可验对象：--changed 口径无 .kt 改动，0 处判据对象）")
            return 2
    files = collect(root, targets)
    if not files:
        print("VISUAL-SEP: FAIL（扫描 0 个 .kt 文件——空扫描不许判 PASS）")
        return 1

    op_total, op_files, ui_total, ui_files, c4 = summarize(root, files)
    if args.stats:
        print("操作域 %d 处 / %d 文件；界面域 %d 处 / %d 文件" % (op_total, len(op_files), ui_total, len(ui_files)))
        for rel, v in sorted(op_files.items(), key=lambda x: -x[1])[:20]:
            print("  OP %5d %s" % (v, rel))
        for rel, v in sorted(ui_files.items(), key=lambda x: -x[1])[:20]:
            print("  UI %5d %s" % (v, rel))
        return 0

    base = load_baseline(args.baseline)
    if base is None and not args.baseline_update:
        print("VISUAL-SEP: FAIL（基线缺失：%s；先跑 --baseline-update 记录当前实测）" % args.baseline)
        return 3

    fails, warns = [], []
    if args.baseline_update:
        # 基线只许收紧：任何一项比旧基线变松就拒绝写，防止「重跑基线洗绿」
        if base:
            if op_total > base.get("operation_total", 0) or ui_total > base.get("ui_total", 0):
                print(
                    "VISUAL-SEP: FAIL（基线更新被拒：本次 操作域 %d / 界面域 %d 大于旧基线 %d / %d，棘轮只许收紧）"
                    % (op_total, ui_total, base.get("operation_total", 0), base.get("ui_total", 0))
                )
                return 1
        new = {
            "measured_at": "g82 基线",
            "operation_total": op_total,
            "ui_total": ui_total,
            "operation_files": dict(sorted(op_files.items())),
        }
        with io.open(args.baseline, "w", encoding="utf-8") as f:
            json.dump(new, f, ensure_ascii=False, indent=1)
            f.write("\n")
        print("VISUAL-SEP: PASS（基线已写入 %s：操作域 %d 处 / 界面域 %d 处）" % (args.baseline, op_total, ui_total))
        return 0

    # C1：运作域逐文件不得超基线（新增即红）
    base_files = base.get("operation_files", {})
    c1_new = []
    for rel, v in op_files.items():
        allowed = base_files.get(rel, 0)
        if v > allowed:
            c1_new.append((rel, v, allowed))
            fails.append("C1 运作域新增视觉符号 %s：%d 处（基线 %d）" % (rel, v, allowed))
    # 只在「动到该文件」时才判：全量模式下基线内文件保持原数即可通过，超出上限即红
    # C2 / C3：棘轮
    if op_total > base.get("operation_total", 0):
        fails.append("C2 运作域总数上升：%d > 基线 %d" % (op_total, base.get("operation_total", 0)))
    if ui_total > base.get("ui_total", 0):
        fails.append("C3 界面域总数上升：%d > 基线 %d" % (ui_total, base.get("ui_total", 0)))
    if ui_total < base.get("ui_total", 0):
        warns.append("界面域已下降 %d 处（基线 %d → 现 %d），可跑 --baseline-update 收紧"
                     % (base.get("ui_total", 0) - ui_total, base.get("ui_total", 0), ui_total))
    if op_total < base.get("operation_total", 0):
        warns.append("运作域已下降 %d 处（基线 %d → 现 %d），可跑 --baseline-update 收紧"
                     % (base.get("operation_total", 0) - op_total, base.get("operation_total", 0), op_total))
    # C4 audit
    if c4:
        warns.append("C4 audit：槽读取器之外的资源直引 %d 文件（只登记不判红）：%s"
                     % (len(c4), ", ".join(r for r, _, _ in c4[:5]) + ("…" if len(c4) > 5 else "")))

    for w in warns:
        print("WARN " + w)
    if fails:
        for f in fails[:20]:
            print("FAIL " + f)
        if len(fails) > 20:
            print("FAIL …共 %d 条" % len(fails))
        print("VISUAL-SEP: FAIL（扫描 %d 个 .kt；操作域 %d 处 / %d 文件；界面域 %d 处 / %d 文件；C1 新增 %d 文件；判红 %d 条）"
              % (len(files), op_total, len(op_files), ui_total, len(ui_files), len(c1_new), len(fails)))
        return 1
    print("VISUAL-SEP: PASS（扫描 %d 个 .kt；操作域 %d 处 / %d 文件；界面域 %d 处 / %d 文件；C1 新增 0 文件；判红 0 条）"
          % (len(files), op_total, len(op_files), ui_total, len(ui_files)))
    return 0


def selftest():
    """双向自测：每个判据都要有能打中的负样本，且好样本必须 PASS（W-05）。"""
    ok = True
    with tempfile.TemporaryDirectory() as td:
        root = os.path.join(td, "app")
        os.makedirs(os.path.join(root, "ui", "main"))
        os.makedirs(os.path.join(root, "service"))
        base = os.path.join(td, "base.json")

        def write(rel, body):
            p = os.path.join(root, rel)
            os.makedirs(os.path.dirname(p), exist_ok=True)
            io.open(p, "w", encoding="utf-8").write(body)

        # 好样本：运作域干净，界面域一处尺寸
        write("service/A.kt", 'class A { fun f() = "ok" }\n')
        write("ui/main/B.kt", "val x = 8.dp\n")
        args = argparse.Namespace(root=root, baseline=base, paths=None, changed=False,
                                  baseline_update=True, stats=False)
        r = run(args)
        ok &= (r == 0)
        print("[selftest] 好样本记录基线 → %s" % ("PASS" if r == 0 else "FAIL"))

        args.baseline_update = False
        r = run(args)
        ok &= (r == 0)
        print("[selftest] 好样本对基线 → %s" % ("PASS" if r == 0 else "FAIL"))

        # 负样本 C1：运作域新增一个 dp
        write("service/A.kt", 'class A { val p = 12.dp }\n')
        r = run(args)
        ok &= (r == 1)
        print("[selftest] 运作域新增 dp 必须判红 → %s" % ("PASS" if r == 1 else "FAIL"))

        # 负样本 C1b：运作域新增颜色
        write("service/A.kt", "class A { val c = Color(0xFF112233) }\n")
        r = run(args)
        ok &= (r == 1)
        print("[selftest] 运作域新增颜色必须判红 → %s" % ("PASS" if r == 1 else "FAIL"))

        # 负样本 C3：界面域总数上升
        write("service/A.kt", 'class A { fun f() = "ok" }\n')
        write("ui/main/B.kt", "val x = 8.dp\nval y = 9.dp\nval z = 10.sp\n")
        r = run(args)
        ok &= (r == 1)
        print("[selftest] 界面域上升必须判红 → %s" % ("PASS" if r == 1 else "FAIL"))

        # 好样本：注释里的尺寸不算违规
        write("ui/main/B.kt", "// 这里原来是 12.dp\nval x = 8.dp\n")
        write("service/A.kt", 'class A { /* 12.sp */ fun f() = "ok" }\n')
        r = run(args)
        ok &= (r == 0)
        print("[selftest] 注释面尺寸不计 → %s" % ("PASS" if r == 0 else "FAIL"))

        # 负样本：源码根不存在判 3（ENV，验不了；与生产 :159 return 3 一致）
        r = run(argparse.Namespace(root=os.path.join(td, "nope"), baseline=base, paths=None,
                                   changed=False, baseline_update=False, stats=False))
        ok &= (r == 3)
        print("[selftest] 源码根不存在判 3 → %s" % ("PASS" if r == 3 else "FAIL"))

        # EMPTY 通路：--changed 口径 git diff 成功但改动面 0 个 .kt → EMPTY rc=2。
        # git diff 断裂走上方 rc=3（既有 ENV 口径）；此处注入空输出锁空集出口码值。
        saved_co = subprocess.check_output
        subprocess.check_output = lambda *a, **k: ''
        try:
            r = run(argparse.Namespace(root=root, baseline=base, paths=None, changed=True,
                                        baseline_update=False, stats=False))
            ok &= (r == 2)
            print("[selftest] --changed 改动面空集判 EMPTY rc=2 → %s" % ("PASS" if r == 2 else "FAIL"))
        finally:
            subprocess.check_output = saved_co

        # 负样本：基线收紧被拒（放宽即红）
        write("ui/main/B.kt", "val x = 8.dp\nval y = 30.dp\n")
        r = run(argparse.Namespace(root=root, baseline=base, paths=None, changed=False,
                                   baseline_update=True, stats=False))
        ok &= (r == 1)
        print("[selftest] 基线放宽被拒 → %s" % ("PASS" if r == 1 else "FAIL"))

        # 负样本：基线缺失判 3
        r = run(argparse.Namespace(root=root, baseline=os.path.join(td, "missing.json"), paths=None,
                                   changed=False, baseline_update=False, stats=False))
        ok &= (r == 3)
        print("[selftest] 基线缺失判 3 → %s" % ("PASS" if r == 3 else "FAIL"))

    print("SELFTEST: %s" % ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser(add_help=True)
    ap.add_argument("paths", nargs="*", help="限定范围（单文件或目录）；缺省全仓")
    ap.add_argument("--root", default=ROOT_DEFAULT)
    ap.add_argument("--baseline", default=BASELINE_DEFAULT)
    ap.add_argument("--changed", action="store_true")
    ap.add_argument("--baseline-update", action="store_true")
    ap.add_argument("--stats", action="store_true")
    ap.add_argument("--selftest", action="store_true")
    args = ap.parse_args()
    if args.selftest:
        return selftest()
    return run(args)


if __name__ == "__main__":
    sys.exit(main())
