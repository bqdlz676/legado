#!/usr/bin/env python3
"""三线交叉协议 · 机器闸二：合并丢失审计。

合并提交最容易犯的错不是冲突没解决，是「冲突解决时整文件取了一侧」——
另一侧多出来的内容被静默吞掉，编译当场报 Unresolved，事后无人能回溯。

本脚本对每个合并提交做三项判定（全部只读 git 对象，不联网、不编译）：
  L1 整侧覆盖：结果 blob 与某一父完全相同，而另一父的 blob 不同且更大 → 记「疑似吞并」
  L2 三路合并后反而变小：结果 blob 与两父都不同，但字节数 < 两父较大者的 50%
  L3 结果缺失：路径在某一父存在、在结果里消失（按父 vs 结果求差）

用法：
    python3 data_scripts/check-merge-loss.py <merge-sha> [--min-bytes 4096] [--tsv out.tsv]
    python3 data_scripts/check-merge-loss.py --recent 10          # 最近 10 个合并提交
退出码：0 无嫌疑；1 有嫌疑（明细在 stdout 与 TSV）；2 参数/对象错误。

为什么用字节而不是行数：`git ls-tree -r -l` 一次就能拿到全树 sha 与 size，
三次调用即可比对三方；逐文件 `git show | wc -l` 在上千文件时不可用。
"""
import argparse
import subprocess
import sys

MIN_BYTES_DEFAULT = 4096
SHRINK_RATIO = 0.5
SKIP_PREFIX = ("docs/", "_unresolved/")  # 文档与台账被合并吞掉不致命，单列不阻断


def git(*args: str) -> str:
    out = subprocess.run(["git", *args], capture_output=True, text=True)
    if out.returncode != 0:
        raise SystemExit(f"git {' '.join(args)} failed: {out.stderr.strip()}")
    return out.stdout


def tree_index(rev: str) -> dict[str, tuple[str, int]]:
    idx: dict[str, tuple[str, int]] = {}
    for line in git("ls-tree", "-r", "-l", rev).splitlines():
        meta, path = line.split("\t", 1)
        parts = meta.split()
        if len(parts) < 4:
            continue
        sha, size = parts[2], parts[3]
        idx[path] = (sha, int(size) if size.isdigit() else 0)
    return idx


def parents(rev: str) -> list[str]:
    return git("rev-list", "--parents", "-n", "1", rev).split()[1:]


def audit(merge: str, min_bytes: int) -> list[dict[str, str]]:
    ps = parents(merge)
    if len(ps) < 2:
        raise SystemExit(f"{merge} 不是合并提交（父 {len(ps)} 个）")
    p1, p2 = ps[0], ps[1]
    m_idx, a_idx, b_idx = tree_index(merge), tree_index(p1), tree_index(p2)

    rows: list[dict[str, str]] = []
    for path in sorted(set(m_idx) | set(a_idx) | set(b_idx)):
        m = m_idx.get(path)
        a = a_idx.get(path)
        b = b_idx.get(path)
        m_sha, m_size = m if m else ("-", -1)
        a_sha, a_size = a if a else ("-", -1)
        b_sha, b_size = b if b else ("-", -1)

        rule = ""
        detail = ""
        if m is None and (a or b):
            rule = "L3-结果缺失"
            detail = f"结果无此文件（左 {a_size}B / 右 {b_size}B）"
        elif m and a and b:
            # L1：结果等于一侧，另一侧更大
            if m_sha == a_sha and m_sha != b_sha and b_size - m_size >= min_bytes:
                rule = "L1-整侧取左"
                detail = f"结果=左 {m_size}B，右侧 {b_size}B 多 {b_size - m_size}B 被吞"
            elif m_sha == b_sha and m_sha != a_sha and a_size - m_size >= min_bytes:
                rule = "L1-整侧取右"
                detail = f"结果=右 {m_size}B，左侧 {a_size}B 多 {a_size - m_size}B 被吞"
            # L2：三路合并后反而大幅缩小
            elif m_sha != a_sha and m_sha != b_sha and m_size < SHRINK_RATIO * max(a_size, b_size) \
                    and max(a_size, b_size) - m_size >= min_bytes:
                rule = "L2-合并后缩小"
                detail = f"结果 {m_size}B，两父较大者 {max(a_size, b_size)}B"

        if rule:
            rows.append({
                "merge": merge[:12], "path": path, "rule": rule,
                "result_bytes": str(m_size), "p1_bytes": str(a_size), "p2_bytes": str(b_size),
                "detail": detail,
                "scope": "文档/台账" if path.startswith(SKIP_PREFIX) else "源码/配置",
            })
    return rows


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("rev", nargs="?", help="合并提交 sha")
    ap.add_argument("--recent", type=int, default=0, help="改为审计最近 N 个合并提交")
    ap.add_argument("--min-bytes", type=int, default=MIN_BYTES_DEFAULT)
    ap.add_argument("--tsv", default="")
    ns = ap.parse_args(argv)

    targets = []
    if ns.recent:
        for line in git("rev-list", "--merges", f"-n{ns.recent}", "HEAD").splitlines():
            targets.append(line.strip())
    elif ns.rev:
        targets.append(ns.rev)
    else:
        print("用法: check-merge-loss.py <merge-sha> | --recent N", file=sys.stderr)
        return 2

    all_rows: list[dict[str, str]] = []
    for t in targets:
        try:
            all_rows += audit(t, ns.min_bytes)
        except SystemExit as exc:
            print(f"MERGE-LOSS: ERROR {exc}", file=sys.stderr)
            return 2

    hard = [r for r in all_rows if r["scope"] == "源码/配置"]
    if ns.tsv:
        cols = ["merge", "path", "rule", "result_bytes", "p1_bytes", "p2_bytes", "detail", "scope"]
        with open(ns.tsv, "w", encoding="utf-8") as f:
            f.write("\t".join(cols) + "\n")
            for r in all_rows:
                f.write("\t".join(r[c] for c in cols) + "\n")

    for r in all_rows:
        print(f"MERGE-LOSS: {r['rule']} | {r['path']} | {r['detail']}")

    if hard:
        print(f"MERGE-LOSS: FAIL（源码/配置嫌疑 {len(hard)} 条 / 全量 {len(all_rows)} 条）")
        return 1
    print(f"MERGE-LOSS: PASS（源码/配置 0 条，文档侧 {len(all_rows)} 条仅登记）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
