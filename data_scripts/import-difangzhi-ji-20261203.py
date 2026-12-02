#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""史藏/地理 第二批：记类杂记入书（2026-12-03 单）。

职责（对应 docs/数据-村落层底表-20261202.md）：
- 取 ``史藏/地理/`` 下文件名带「记」且不带「志」的杂记 51 部；与既有书目按
  basename 差集，已入库者跳过（大唐西域记属域外八部，保留原文件不覆盖）。
- 取件 / 体检 / 登记口径与第一批次一致：``git cat-file blob`` 直取，
  ``git hash-object`` 复算 sha1；UTF-8 严格解码；非空行数、字节/字/行、sha256。
- 登记：幂等重建 catalog（剥除本单上一轮行后重追），SOURCES.md 追加
  「十八、地理杂记（记类）」一节；``EXPECTED_TOTAL`` 只升不降。

幂等：连跑两次，catalog 本单行 / SOURCES 本节 / 批次 manifest 字节不变
（取件时刻写死，不取当前时刻）。
只读约束：不跑 ``data-manifest.py --update``；不改既有书目、不改 .kt、不碰 lexicon。
"""
import hashlib
import json
import os
import re
import subprocess
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(REPO_ROOT, "data_scripts", "_cache", "dz-sparse")
BOOKS = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
CATALOG = os.path.join(BOOKS, "_catalog.tsv")
SOURCES = os.path.join(BOOKS, "SOURCES.md")
BUILD_PY = os.path.join(REPO_ROOT, "data_scripts", "build-books.py")
MANIFEST = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                        "difangzhi-ji-import-20261203.json")

SOURCE_URL = "https://github.com/garychowcmu/daizhigev20"
EDITION = "殆知阁古代文献库快照 20261202·公版古籍整理本"
LICENSE = "公版（汉文古籍/古典小说，作者与注家卒年超期）"
FETCH_TS = "2026-12-03 CST"  # 写死取件时刻，保证两次跑产物字节一致
PREFIX = "史藏/地理/"
BATCH_MARKER = "史藏/地理/"
SOURCES_SEC = "## 十八、地理杂记（记类）"

COLUMNS = ["file", "bytes", "chars", "lines", "sha256", "title",
           "author", "底本(版本)", "许可", "来源", "status"]

# 文首可见题署抽定；其余走兜底正则，再不明记「旧题佚名」。
AUTHOR_OVERRIDE = {
    "佛国记.txt": "东晋法显撰",
    "丹阳记.txt": "南朝宋山谦之撰",
    "云南风土记.txt": "清张咏撰",
    "台湾外记.txt": "清江日升撰",
    "光福诸山记.txt": "张郁文撰",
    "洛阳伽蓝记.txt": "北魏杨衒之撰",
    "真腊风土记.txt": "元周达观撰",
    "吴郡图经续记.txt": "宋朱长文撰",
    "岳阳风土记.txt": "宋范致明撰",
    "桂林风土记.txt": "唐莫休符撰",
    "益部方物略记.txt": "宋宋祁撰",
    "河朔访古记.txt": "元纳新撰",
    "昌平山水记.txt": "清顾炎武撰",
    "安平縣雜記.txt": "郑鹏云、曾逢辰纂",
}

DYN = "唐五代宋辽金元明清民国金晋汉魏南朝刘宋后秦东晋北魏"
AUTHOR_PATTERNS = [
    re.compile(r"[（(\[〔]([%s]+)[)）\]〕]\s*([一-龥·、]{2,14})\s*"
               r"(纂修|纂|主修|主纂|修|辑|撰|编次|编撰|纂辑|辑佚|著|编|重订)"),
    re.compile(r"([%s])\s+([一-龥·、]{2,14})\s*"
               r"(纂修|纂|主修|主纂|修|辑|撰|编次|编撰|纂辑|著|编)"),
    re.compile(r"([%s])[·・]([一-龥]{2,14})" % DYN),
]


def git(*args, input_bytes=None):
    p = subprocess.run(["git", "-C", CACHE, *args], input=input_bytes,
                       capture_output=True, check=True)
    return p.stdout


def tree_entries(prefix):
    out = git("ls-tree", "-r", "HEAD").decode("utf-8")
    rows = []
    for ln in out.splitlines():
        meta, path = ln.split("\t", 1)
        if path.startswith(prefix):
            rows.append((meta.split()[2], path))
    return rows


def sha256_bytes(raw: bytes) -> str:
    return hashlib.sha256(raw).hexdigest()


def tsv_escape(v) -> str:
    return str(v).replace("\t", " ").replace("\n", " ").strip()


def load_catalog():
    with open(CATALOG, encoding="utf-8") as f:
        raw = [ln.rstrip("\n") for ln in f if ln.strip()]
    header = raw[0].split("\t")
    assert header == COLUMNS, "catalog 表头漂移：%s" % header
    rows = [ln.split("\t") for ln in raw[1:]]
    return header, rows


def is_batch_row(row_cols) -> bool:
    """本单（记类）行：地理标记且文件名带「记」不带「志」。

    第一批次志类行虽同属 ``史藏/地理/`` 标记，但由入库脚本一维护，
    本单重建 catalog 时必须保留，不可误剥。
    """
    name = row_cols[0]
    return BATCH_MARKER in row_cols[9] and "记" in name and "志" not in name


def fallback_author(name, head):
    if name in AUTHOR_OVERRIDE:
        return AUTHOR_OVERRIDE[name]
    for line in head[:12]:
        if len(line) > 30 or any(k in line for k in
                                ("提要", "目录", "凡例", "御题", "钦定", "臣", "名录")):
            continue
        for pat in AUTHOR_PATTERNS:
            m = pat.search(line)
            if m:
                dynasty = m.group(1)
                person = m.group(2).strip("·、 ")
                if person:
                    return "%s%s" % (dynasty, person)
    return "旧题佚名"


def main():
    header, old_rows = load_catalog()
    old_batch_files = {r[0] for r in old_rows if is_batch_row(r)}
    registered = {r[0]: r for r in old_rows}

    candidates, skipped, pending = [], [], []
    for tree_sha, path in tree_entries(PREFIX):
        name = os.path.basename(path)
        if "记" not in name or "志" in name:
            continue
        # 已在他批 catalog 登记 → 跳过；本单上一轮残文件（磁盘有、目录无）
        # 视为自有遗留，重新登记并以 blob 覆写，不跳过。
        if name in registered and name not in old_batch_files:
            skipped.append({"path": path, "file": name,
                             "reason": "既有书目已在库，保留原文件不覆盖"})
            continue
        try:
            raw = git("cat-file", "blob", "HEAD:" + path)
        except subprocess.CalledProcessError as e:
            pending.append({"path": path,
                            "reason": "cat-file 取件失败: %s"
                                       % e.stderr.decode("utf-8", "replace").strip()})
            continue
        obj_id = git("hash-object", "-t", "blob", "--stdin",
                     input_bytes=raw).decode().strip()
        if obj_id != tree_sha:
            pending.append({"path": path,
                            "reason": "sha1 不符 树=%s 实=%s" % (tree_sha, obj_id)})
            continue
        try:
            text = raw.decode("utf-8")
        except UnicodeDecodeError as e:
            pending.append({"path": path, "reason": "UTF-8 解码失败: %s" % e})
            continue
        nonempty = [ln for ln in text.splitlines() if ln.strip()]
        if not nonempty:
            pending.append({"path": path, "reason": "空文本"})
            continue
        candidates.append({
            "path": path, "file": name, "raw": raw, "text": text,
            "lines": len(nonempty),
            "chars": sum(1 for c in text if not c.isspace()),
            "head": nonempty[:12],
        })

    candidates.sort(key=lambda r: (len(r["raw"]), r["file"]))
    pool_total = sum(len(r["raw"]) for r in candidates)
    picked = candidates
    remainder = []

    entries = []
    for r in picked:
        name = r["file"]
        title = os.path.splitext(name)[0]
        author = fallback_author(name, r["head"])
        full = os.path.join(BOOKS, name)
        if not os.path.exists(full) or open(full, "rb").read() != r["raw"]:
            with open(full, "wb") as f:
                f.write(r["raw"])
        source = "殆知阁 sparse 克隆 · %s · %s" % (r["path"], SOURCE_URL)
        entries.append({
            "file": name, "bytes": len(r["raw"]), "chars": r["chars"],
            "lines": r["lines"], "sha256": sha256_bytes(r["raw"]),
            "title": title, "author": author, "底本(版本)": EDITION,
            "许可": LICENSE, "来源": source, "status": "已核",
            "git_path": r["path"],
            "head": r["head"][0].strip()[:60],
            "tail": r["head"][-1].strip()[:60],
        })

    # 清理上一轮本单（记类）落盘、本轮已不纳入的孤儿 txt；志类行不碰。
    new_files = {e["file"] for e in entries}
    for orphan in old_batch_files - new_files:
        op = os.path.join(BOOKS, orphan)
        if os.path.isfile(op):
            os.remove(op)

    # 幂等重建 catalog：保留非本单旧行，追入本单新行。
    kept = [r for r in old_rows if not is_batch_row(r)]
    new_rows = [[e[c] for c in COLUMNS] for e in entries]
    all_rows = sorted(kept + new_rows, key=lambda r: r[0])
    with open(CATALOG, "w", encoding="utf-8") as f:
        f.write("\t".join(COLUMNS) + "\n")
        for r in all_rows:
            f.write("\t".join(tsv_escape(x) for x in r) + "\n")

    # 追加 SOURCES 本节：先剥上一轮本节，再重写；不碰其他批次章节。
    with open(SOURCES, encoding="utf-8") as f:
        md = f.read()
    sec_start = md.find(SOURCES_SEC)
    if sec_start >= 0:
        md = md[:sec_start].rstrip() + "\n"
    md += "\n%s\n\n" % SOURCES_SEC
    md += ("底本均出自殆知阁 sparse 克隆 git 对象树，源仓 %s ，公版古籍整理本，"
           "整理层无现代版权声明。本单为山川风土、寺观园亭、行旅见闻、边地杂记等"
           "地理杂记，备村落级古地名与方位里程抽证。\n\n" % SOURCE_URL)
    for e in sorted(entries, key=lambda x: x["file"]):
        md += "- %s — %s — %s — PD（古籍原文，整理本无版权声明） — %s ｜ 取件 %s ｜ sha256 %s\n" % (
            e["title"], e["author"], EDITION, e["git_path"], FETCH_TS,
            e["sha256"][:12])
    with open(SOURCES, "w", encoding="utf-8") as f:
        f.write(md)

    # EXPECTED_TOTAL 只升不降：本单口径基线 + 本单新增，不压并行批次实数。
    BASELINE_BOOKS = 506
    total_expected = BASELINE_BOOKS + 191 + len(entries)
    with open(BUILD_PY, encoding="utf-8") as f:
        bp = f.read()
    existing = re.search(r"^EXPECTED_TOTAL = (\d+)", bp, flags=re.M)
    live_total = int(existing.group(1)) if existing else total_expected
    kept_total = max(live_total, total_expected)
    bp = re.sub(r"^# 2026-12-03：史藏/地理记类.*\n", "", bp, flags=re.M)
    bp = re.sub(
        r"EXPECTED_TOTAL = \d+",
        "# 2026-12-03：史藏/地理 记类杂记第二批入库（与既有书目按 basename 差集），"
        "%d → %d；实时总数以门禁 --check 口径为准。\n"
        "EXPECTED_TOTAL = %d" % (BASELINE_BOOKS + 191, total_expected, kept_total),
        bp, count=1)
    with open(BUILD_PY, "w", encoding="utf-8") as f:
        f.write(bp)

    manifest = {
        "pool_total_candidates": len(candidates),
        "pool_total_bytes": pool_total,
        "new_count": len(entries),
        "picked_bytes": sum(len(r["raw"]) for r in picked),
        "remainder_count": len(remainder),
        "skipped": skipped,
        "pending": pending,
        "baseline_books": BASELINE_BOOKS,
        "total_expected": total_expected,
        "entries": [{k: e[k] for k in
                     ("file", "title", "author", "git_path", "bytes", "chars",
                      "lines", "sha256", "head", "tail")}
                    for e in entries],
    }
    with open(MANIFEST, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2, sort_keys=True)

    print("IMPORT-JI: 新增 %d / 跳过已在库 %d / pending %d / 池总量 %d 字节 / 预期总数 %d" % (
        len(entries), len(skipped), len(pending), pool_total, total_expected))
    return 0


if __name__ == "__main__":
    sys.exit(main())
