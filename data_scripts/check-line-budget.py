#!/usr/bin/env python3
"""check-line-budget.py — 行数预算量尺（W20b，只报不拦）。

用法：
  python3 data_scripts/check-line-budget.py <file.kt> [file.kt ...]
  python3 data_scripts/check-line-budget.py --tier heavy <file.kt>

# 为什么只报不拦：行数是规模指标不是质量指标。
# 一旦做机械闸，子代理就会去拆行、压注释、塞长表达式来凑数字（W286/W287 已发生过两次），
# 结果是结构变差、可读性变差，而代码一行没少。这里只给出事实与档位建议，判断留给派单与主控。

# 口径（W20b）：预算按「有效代码行」= 物理行 − 空行 − 纯注释行 − KDoc 块行；
# 物理行同时报出，供存档与报告对账（历史报告引用的都是物理行）。

# 档位（W20b）：
#   轻件 R<=3   主件 180-320
#   标准件 4-7  主件 300-520 / 单测 200-420
#   重件 R>=8   主件 450-700 / 单测 300-550
# R = 公开入口数 + sealed 分支数 + 关键私有不变量数；本脚本估 R = public fun/val 计数
#   + sealed class 子类计数，仅作建议，法律档位仍由派单写明的 R 为准。

# 适用条件：A 段新建件。改既有件按最小改动，不看本脚本。
#
# 性质声明（体检闸退出码豁免通道）：本脚本只统计、不做机械闸、不阻断门禁，
# 属信息汇总型量尺——行数是规模指标不是质量指标，故刻意不设 FAIL 出口；
# 判红与否留给派单与主控，不参与写码前阻断。
"""

import re
import sys
from pathlib import Path

HARD_TOP = 900  # 有效行硬顶（W20b 保留）
BAND = {"light": (180, 320), "standard": (300, 520), "heavy": (450, 700)}
TEST_BAND = {"light": (120, 260), "standard": (200, 420), "heavy": (300, 550)}

KDOC_OPEN = re.compile(r"^\s*/\*\*")
KDOC_CLOSE = re.compile(r"\*/")
BLOCK_COMMENT_OPEN = re.compile(r"^\s*/\*")
LINE_COMMENT = re.compile(r"^\s*//")
PUBLIC_DECL = re.compile(r"^    (?:public\s+|internal\s+)?(?:override\s+|suspend\s+|inline\s+|operator\s+)*fun\s+\w+")
PRIVATE_DECL = re.compile(r"^    private\s+")
SEALED_SUB = re.compile(r"^\s*(?:data\s+)?(?:class|object)\s+\w+.*:\s*\w*Sealed|^\s*(?:data\s+)?(?:class|object)\s+\w+\s*\(.*\)\s*:\s*\w+\(")


def count_lines(path: Path) -> dict:
    physical = blank = comment = 0
    in_kdoc = False
    in_block = False
    for raw in path.read_text(encoding="utf-8", errors="replace").splitlines():
        physical += 1
        line = raw.strip()
        if not line:
            blank += 1
            continue
        if in_kdoc:
            comment += 1
            if KDOC_CLOSE.search(line):
                in_kdoc = False
            continue
        if in_block:
            comment += 1
            if KDOC_CLOSE.search(line):
                in_block = False
            continue
        if KDOC_OPEN.match(raw):
            comment += 1
            in_kdoc = not KDOC_CLOSE.search(line)
            continue
        if BLOCK_COMMENT_OPEN.match(raw):
            comment += 1
            in_block = not KDOC_CLOSE.search(line)
            continue
        if LINE_COMMENT.match(raw):
            comment += 1
            continue
        pass
    code = physical - blank - comment
    return {"physical": physical, "blank": blank, "comment": comment, "code": code}


def estimate_r(path: Path) -> int:
    """粗估职责数 R：公开成员函数 + sealed 分支，私有不计；只用于给建议档。"""
    text = path.read_text(encoding="utf-8", errors="replace")
    public = sum(1 for ln in text.splitlines()
                 if PUBLIC_DECL.match(ln) and not PRIVATE_DECL.match(ln))
    sealed = len(re.findall(r"^\s{4,8}(?:data\s+|sealed\s+)?(?:class|object)\s+\w+", text, re.M))
    return max(1, public + sealed)


def tier_of(r: int) -> str:
    if r <= 3:
        return "light"
    if r <= 7:
        return "standard"
    return "heavy"


def judge(path: Path, forced_tier: str | None) -> dict:
    m = count_lines(path)
    is_test = path.name.endswith("Test.kt") or "/test/" in str(path)
    r = estimate_r(path)
    tier = "test" if is_test else (forced_tier or tier_of(r))
    lo, hi = TEST_BAND["standard"] if is_test else BAND[tier]
    code = m["code"]
    over = code / hi if hi else 0.0
    if code > HARD_TOP:
        verdict = "OVER-HARD"
    elif code > hi * 1.10:
        verdict = "OVER（需写为何拆不开）"
    elif code > hi:
        verdict = "SOFT（免申辩）"
    else:
        verdict = "IN-BAND"
    return {"path": str(path), "tier": tier, "r": r, "lo": lo, "hi": hi,
            "code": code, "physical": m["physical"], "comment": m["comment"],
            "density": (m["comment"] / code) if code else 0.0, "over": over, "verdict": verdict}


def main(argv: list[str]) -> int:
    forced = None
    files = []
    it = iter(argv)
    for a in it:
        if a == "--tier":
            forced = next(it, None)
            if forced not in BAND:
                print("BAD-TIER: %s（light/standard/heavy）" % forced)
                return 0
        elif a.startswith("--"):
            print("忽略未知参数 %s" % a)
        else:
            files.append(a)
    if not files:
        print(__doc__)
        return 0
    bad = 0
    for f in files:
        p = Path(f)
        if not p.is_file():
            print("SKIP: %s 不存在" % f)
            continue
        res = judge(p, forced)
        if res["verdict"] in ("OVER-HARD", "OVER（需写为何拆不开）"):
            bad += 1
        print("%-58s %-8s R=%-3d 有效=%-4d 物理=%-4d 注释密度=%.0f%% 溢出=%.2f×  %s"
              % (Path(f).name, res["tier"], res["r"], res["code"], res["physical"],
                 res["density"] * 100, res["over"], res["verdict"]))
    print("LINE-BUDGET: DONE（%d 件，超档 %d；只报不拦，档位以派单 R 为准）" % (len(files), bad))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
