#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""续跑卡机器闸：十条字段缺一即 FAIL；令牌明文 = 高危 FAIL。

为什么：组织者代理撞上下文上限会直接死，状态只活在聊天里就等于随时丢。
续跑卡是唯一跨棒记忆，所以它必须可机器校验，而不能靠「写的人记得写全」。

用法：
    python3 data_scripts/check-resume-card.py                 # 扫 docs/续跑/*.md（除模板与当前指针）
    python3 data_scripts/check-resume-card.py <file.md>
退出码：0 全过；1 有 FAIL；2 用法/路径错。
"""
import re
import sys
from pathlib import Path

ROOT = Path("docs/续跑")
REQUIRED = ["线", "棒号", "状态", "取头时间", "头sha", "分支", "工作树",
            "闸读数", "在飞单", "下一步", "死路与边界", "裁定口径", "令牌"]
SHA_RE = re.compile(r"^[0-9a-f]{7,40}$")
PAT_RE = re.compile(r"github_pat_[A-Za-z0-9_]+")
ISO_RE = re.compile(r"^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}")
SKIP_NAMES = {"模板.md"}


def field_map(text: str) -> dict[str, str]:
    got: dict[str, str] = {}
    for line in text.splitlines():
        m = re.match(r"^(线|棒号|状态|取头时间|头sha|分支|工作树|闸读数|在飞单|下一步|死路与边界|裁定口径|令牌)\s*[:：]\s*(.*)$", line)
        if m:
            got[m.group(1)] = m.group(2).strip()
    return got


def check_file(p: Path) -> list[str]:
    problems: list[str] = []
    try:
        text = p.read_text(encoding="utf-8")
    except OSError as e:
        return [f"{p}: 读不出（{e}）"]

    for m in PAT_RE.finditer(text):
        problems.append(f"{p}: 高危 — 续跑卡里出现令牌明文（{m.group(0)[:16]}…），令牌只许写「见 ~/.git-credentials」")

    if "模板" in p.name:
        return problems

    f = field_map(text)
    for key in REQUIRED:
        if key not in f:
            problems.append(f"{p}: 缺字段「{key}」")
        elif not f[key]:
            problems.append(f"{p}: 字段「{key}」为空")

    if "头sha" in f and f["头sha"]:
        v = f["头sha"].strip().strip("`")
        if not SHA_RE.match(v):
            problems.append(f"{p}: 头sha 不是 7–40 位十六进制（「{v}」）")
    if "状态" in f and f["状态"] and f["状态"].strip().strip("`") not in ("活", "封棒"):
        problems.append(f"{p}: 状态只能是 活|封棒（「{f['状态']}」）")
    if "取头时间" in f and f["取头时间"]:
        if not ISO_RE.match(f["取头时间"].strip().strip("`")):
            problems.append(f"{p}: 取头时间不是 ISO（「{f['取头时间']}」）")
    if "下一步" in f and f["下一步"]:
        n = len([x for x in re.split(r"[；;]", f["下一步"]) if x.strip()])
        if n < 1 or f["下一步"].strip() in ("无", "空"):
            problems.append(f"{p}: 下一步 至少写 1 件能立刻动手的")
    return problems


def main(argv: list[str]) -> int:
    if argv:
        files = [Path(a) for a in argv]
    else:
        if not ROOT.exists():
            print("RESUME-CARD: NONE（docs/续跑/ 不存在，尚未启用续跑卡）")
            return 0
        # 指针文件（`<线>-当前.md`）只有一行 `见 X.md`，不按卡判
        files = [p for p in sorted(ROOT.glob("*.md"))
                 if p.name not in SKIP_NAMES and not p.name.endswith("-当前.md")]

    if not files:
        print("RESUME-CARD: NONE（没有续跑卡）")
        return 0

    problems: list[str] = []
    for p in files:
        problems += check_file(p)

    if problems:
        for x in problems:
            print(f"RESUME-CARD: FAIL {x}")
        print(f"RESUME-CARD: FAIL（{len(problems)} 条 / {len(files)} 张卡）")
        return 1
    print(f"RESUME-CARD: PASS（{len(files)} 张卡，字段齐、无令牌明文）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
