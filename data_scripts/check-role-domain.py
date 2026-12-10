#!/usr/bin/env python3
"""单主干机制 · 机器闸：提交域归属 + 提交信息三段校验。

与既有 g75（`data_scripts/check-commit-scope.py`）的分工，不重复判：
  - g75 判「提交自己声明的范围 vs 实际改动」——声明 docs-only 却带了生产码，抓的是**声明撒谎**；
  - 本闸判「实际改动 vs 角色域」——改动本身合法，但落进了别人域，抓的是**越界与归属**；
  - 两者互补：g75 挡「多人共用 .git/index 造成的串味」，本闸挡「按目录划域之后的误写」。

判据：
  D1 每条改动路径按 `data_scripts/domain-ownership.tsv` 的最长前缀落域；
  D2 该域必须属于提交者角色（A/C/V），`SHARED` 只允许 C；
  D3 提交信息首行 `<前缀>-<号> 主题`，且含 `域:` 与 `未验证:` 两段。
     前缀三线各占一套号段，互不抢号：W=写码单（A）、G=闸与机制单（C）、R=验收单（V）。

用法：
    python3 data_scripts/check-role-domain.py --role C HEAD
    python3 data_scripts/check-role-domain.py --role A origin/trunk..HEAD
退出码：0 全过；1 违规（逐条点名）；2 参数/配置错。

只读 git 对象，不联网、不编译。
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

CONFIG = Path("data_scripts/domain-ownership.tsv")
MSG_RE = re.compile(r"^((W|G|R)-?\d+)\s+\S")
ROLES = ("A", "C", "V")


def git(*args: str) -> str:
    # core.quotepath=false：否则中文路径被转义成 \345\215... 前缀匹配永远失败
    out = subprocess.run(["git", "-c", "core.quotepath=false", *args], capture_output=True, text=True)
    if out.returncode != 0:
        raise SystemExit(f"git {' '.join(args)} failed: {out.stderr.strip()}")
    return out.stdout


def load_rules() -> list[tuple[str, str]]:
    rules: list[tuple[str, str]] = []
    for line in CONFIG.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("role\t"):
            continue
        parts = line.split("\t")
        if len(parts) >= 2:
            rules.append((parts[0].strip(), parts[1].strip()))
    return rules


def owner_of(path: str, rules: list[tuple[str, str]]) -> str | None:
    best_role, best_len = None, -1
    for role, prefix in rules:
        if path == prefix or path.startswith(prefix):
            if len(prefix) > best_len:
                best_role, best_len = role, len(prefix)
    return best_role


def check(sha: str, role: str, rules: list[tuple[str, str]]) -> tuple[list[str], list[str]]:
    problems: list[str] = []
    infos: list[str] = []
    msg = git("log", "-1", "--format=%B", sha).strip()
    first = msg.splitlines()[0] if msg else ""
    if not MSG_RE.match(first):
        problems.append(f"{sha[:9]}: 首行不是 `<前缀>-<号> 主题`（现为「{first[:40]}」）")
    if "域:" not in msg:
        problems.append(f"{sha[:9]}: 缺 `域:` 段")
    if "未验证:" not in msg:
        problems.append(f"{sha[:9]}: 缺 `未验证:` 段")

    paths = [p for p in git("show", "--pretty=format:", "--name-only", sha).splitlines() if p.strip()]
    if not paths:
        infos.append(f"{sha[:9]} 空提交")
        return problems, infos

    foreign: dict[str, str] = {}
    for p in paths:
        owner = owner_of(p, rules)
        if owner is None:
            foreign.setdefault("<无归属前缀>", p)
        elif owner == "SHARED":
            if role != "C":
                foreign.setdefault("SHARED(仅C)", p)
        elif owner != role:
            foreign.setdefault(owner, p)
    for owner, sample in foreign.items():
        problems.append(f"{sha[:9]}: 越界（应归 {owner}）→ {sample}")

    # D4 批量删除闸：一次删 >20 个文件且没有 `批量删除:` 尾注 → 判红。
    # 立这条的原因见 docs/协作/事故九-索引损坏删库.md：索引损坏会把「整棵树都不见了」写进提交，
    # 而且删掉的路径可能全在自己域内，域归属判不出来——但「这个形状」本身异常。
    dels = [p for p in git("show", "--diff-filter=D", "--pretty=format:", "--name-only", sha).splitlines() if p.strip()]
    if len(dels) > 20 and "批量删除:" not in msg:
        problems.append(
            f"{sha[:9]}: 批量删除 {len(dels)} 个文件（样例 {dels[0]}），未见 `批量删除:` 尾注"
            + "——若是索引损坏，请重建索引后重做提交"
        )
    return problems, infos


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--role", required=True, choices=ROLES)
    ap.add_argument("rev", help="sha 或 `a..b` 或 HEAD")
    ns = ap.parse_args(argv)

    rules = load_rules()
    if not rules:
        print("ROLE-DOMAIN: ERROR 所有权表为空", file=sys.stderr)
        return 2
    shas = [s for s in git("rev-list", ns.rev).splitlines() if s.strip()] if ".." in ns.rev else [ns.rev]
    if not shas:
        print("ROLE-DOMAIN: NONE（区间为空）")
        return 0

    problems: list[str] = []
    infos: list[str] = []
    for sha in shas:
        p, i = check(sha, ns.role, rules)
        problems += p
        infos += i
    if problems:
        for p in problems:
            print(f"ROLE-DOMAIN: FAIL {p}")
        print(f"ROLE-DOMAIN: FAIL（{len(problems)} 条 / 检查 {len(shas)} 个提交，角色 {ns.role}）")
        return 1
    print(f"ROLE-DOMAIN: PASS（{len(shas)} 个提交全部在 {ns.role} 域内且信息三段齐备）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
