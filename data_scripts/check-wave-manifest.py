#!/usr/bin/env python3
"""三线交叉协议 · 机器闸一：wave tag 清单校验。

协议要求每个交接 tag 的消息里必须带四项，缺一项即不可被下游消费。
本脚本只读 git 本地对象，不联网、不编译。

用法：
    python3 data_scripts/check-wave-manifest.py wave/3 [wave/4 ...]
    python3 data_scripts/check-wave-manifest.py --all            # 校验全部 wave/* 与 gate/*
退出码：0 全过；1 有缺项；2 参数/对象错误。

六项字段（写在 tag message 里，一行一项，大小写与冒号固定）。前四项验闸线要，
后两项验收线要；缺任一项下游都不许消费：
    head:        40 位 commit sha
    branch:      打 tag 的分支名（不许写 SHA、不许写 HEAD）
    compile_e:   整数（该 tag 上主源编译错条数）；可写成 `62 / 21 文件`
    tests_exec:  整数（该 tag 上实际执行用例数；未跑写 0）
    state:       完 | 半      （这批是否写完；半 = 还有在研未补符号）
    debt_rows:   本批新增质量债行区间与行数，如 `W309-W352 / 44`；无新增写 `无`
"""
import re
import subprocess
import sys

REQUIRED = ("head", "branch", "compile_e", "tests_exec", "state", "debt_rows")
HEAD_RE = re.compile(r"^[0-9a-f]{40}$")


def git(*args: str) -> str:
    out = subprocess.run(["git", *args], capture_output=True, text=True)
    if out.returncode != 0:
        raise SystemExit(f"git {' '.join(args)} failed: {out.stderr.strip()}")
    return out.stdout


def tag_message(tag: str) -> str | None:
    try:
        return git("for-each-ref", f"refs/tags/{tag}", "--format=%(contents)")
    except SystemExit:
        return None


def check_one(tag: str) -> list[str]:
    raw = tag_message(tag)
    if raw is None or not raw.strip():
        return [f"{tag}: 标签不存在或无消息（轻量 tag 无清单，不许交接）"]

    fields: dict[str, str] = {}
    for line in raw.splitlines():
        m = re.match(
            r"^(head|branch|compile_e|tests_exec|state|debt_rows)\s*:\s*(.*)$",
            line.strip(),
        )
        if m:
            fields.setdefault(m.group(1), m.group(2).strip())

    problems: list[str] = []
    for key in REQUIRED:
        if key not in fields or not fields[key]:
            problems.append(f"{tag}: 缺字段 {key}:")
    if problems:
        return problems

    if not HEAD_RE.match(fields["head"]):
        problems.append(f"{tag}: head 不是 40 位 sha（{fields['head']}）")
    if fields["branch"] in ("HEAD", "head") or HEAD_RE.match(fields["branch"]):
        problems.append(f"{tag}: branch 必须写分支名，不许写 HEAD 或 sha（{fields['branch']}）")
    # compile_e 允许 `62` 或 `62 / 21 文件`
    first_tok = fields["compile_e"].split("/")[0].strip()
    if not first_tok.isdigit():
        problems.append(f"{tag}: compile_e 首段不是非负整数（{fields['compile_e']}）")
    if not fields["tests_exec"].isdigit():
        problems.append(f"{tag}: tests_exec 不是非负整数（{fields['tests_exec']}）")
    if fields["state"] not in ("完", "半"):
        problems.append(f"{tag}: state 只能是「完」或「半」（{fields['state']}）")
    if fields["debt_rows"] != "无" and not re.search(r"\d", fields["debt_rows"]):
        problems.append(f"{tag}: debt_rows 要写区间与行数（如 W309-W352 / 44），无新增写「无」（{fields['debt_rows']}）")
    return problems


def main(argv: list[str]) -> int:
    if not argv:
        print("用法: check-wave-manifest.py <tag> [...] | --all", file=sys.stderr)
        return 2
    if argv == ["--all"]:
        tags = [t for t in git("tag", "--list").splitlines() if t.startswith(("wave/", "gate/"))]
        if not tags:
            print("WAVE-MANIFEST: NONE（无 wave/gate 标签，跳过）")
            return 0
    else:
        tags = argv

    all_problems: list[str] = []
    for t in tags:
        all_problems += check_one(t)

    if all_problems:
        for p in all_problems:
            print(f"WAVE-MANIFEST: FAIL {p}")
        return 1
    print(f"WAVE-MANIFEST: PASS（{len(tags)} 个标签六项齐备）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
