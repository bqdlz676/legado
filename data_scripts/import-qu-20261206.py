#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""诗藏·剧曲 六部公版杂剧/散曲落库（2026-12-06 单），并对账既有磁盘孤儿外文 etext。

职责（沿用 import-wenzongji-20261202.py 幂等口径）：
- 从殆知阁 sparse 克隆 git 对象树逐字取 blob（``git cat-file blob HEAD:<路径>``），
  落盘 ``app/src/main/assets/books/``；``git hash-object`` 复算 sha1 比对树记录。
- 体检：UTF-8 严格解码、非空、字节/字/行、sha256；作者按传统署名，题署不明记待核。
- 登记：幂等重建 ``_catalog.tsv``（剔除本单上一轮写入的行后重追）；
  对磁盘已有但目录未登记的外文 etext 孤儿，复用 build-books.measure 补登记。
- 更新 ``build-books.py`` 的 ``EXPECTED_TOTAL`` 为磁盘实测总数；续 SOURCES.md 本节。

许可口径：只在「许可/来源」字段如实登记，不据此阻断拉取；汉文古籍按公版登记，
外文 etext 整理/译本层权利记待核。

只读约束：不跑 ``data-manifest.py --update``；不改既有在册行的来源/底本字段；
不碰 .kt、不碰 lexicon 目录。
"""
import hashlib
import importlib.util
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

SOURCE_URL = "https://github.com/garychowcmu/daizhigev20"
EDITION = "殆知阁古代文献库快照 20261202·公版古籍整理本"
LICENSE = "公版（汉文古籍/古典小说，作者与注家卒年超期）"
FETCH_TS = "2026-12-06 CST"
DIR = "诗藏/剧曲"
BATCH_MARKER = DIR + "/"
COLUMNS = ["file", "bytes", "chars", "lines", "sha256", "title",
           "author", "底本(版本)", "许可", "来源", "status"]

# 传统署名；题署存疑/现代辑本标待核。key = 仓内路径。
AUTHOR_MAP = {
    "诗藏/剧曲/全元散曲.txt": ("元·无名氏辑（现代辑本）", "待核"),
    "诗藏/剧曲/元曲选.txt": ("明·臧懋循编", "已核"),
    "诗藏/剧曲/全元曲杂剧.txt": ("元·无名氏辑（现代辑本）", "待核"),
    "诗藏/剧曲/全元曲.txt": ("元·无名氏辑（现代辑本）", "待核"),
    "诗藏/剧曲/类聚名贤乐府群玉.txt": ("元·胡存善编（题署存疑）", "待核"),
    "诗藏/剧曲/白朴元曲集.txt": ("元·白朴撰", "已核"),
}


def git(*args, input_bytes=None):
    p = subprocess.run(["git", "-C", CACHE, "-c", "core.quotePath=false", *args],
                       input=input_bytes, capture_output=True, check=True)
    return p.stdout


def tree_entries(prefix):
    out = git("ls-tree", "HEAD", prefix.rstrip("/") + "/").decode("utf-8")
    rows = []
    for ln in out.splitlines():
        meta, path = ln.split("\t", 1)
        _, _, sha = meta.split()
        rows.append((sha, path))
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


def is_batch_row(cols) -> bool:
    return BATCH_MARKER in cols[9]


def load_build_books():
    spec = importlib.util.spec_from_file_location("build_books", BUILD_PY)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


def main():
    existing_on_disk = {n for n in os.listdir(BOOKS) if n.endswith(".txt")}
    header, old_rows = load_catalog()
    old_batch_files = {r[0] for r in old_rows if is_batch_row(r)}

    entries, pending = [], []

    for tree_sha, path in tree_entries(DIR):
        name = os.path.basename(path)
        if path not in AUTHOR_MAP:
            continue  # 本单只收选定六部；其余传奇/单本留待后续批次。
        try:
            raw = git("cat-file", "blob", "HEAD:" + path)
        except subprocess.CalledProcessError as e:
            pending.append({"path": path, "reason": "cat-file 取件失败: %s"
                            % e.stderr.decode("utf-8", "replace").strip()})
            continue
        obj_id = git("hash-object", "-t", "blob", "--stdin",
                     input_bytes=raw).decode().strip()
        if obj_id != tree_sha:
            pending.append({"path": path, "reason": "sha1 不符 树=%s 实=%s"
                            % (tree_sha, obj_id)})
            continue
        try:
            text = raw.decode("utf-8")
        except UnicodeDecodeError as e:
            pending.append({"path": path, "reason": "UTF-8 解码失败: %s" % e})
            continue

        nonempty = [ln.strip() for ln in text.splitlines() if ln.strip()]
        if not nonempty:
            pending.append({"path": path, "reason": "空文本"})
            continue

        stem = os.path.splitext(name)[0]
        chars = sum(1 for c in text if not c.isspace())
        author, status = AUTHOR_MAP[path]
        full = os.path.join(BOOKS, name)
        if not os.path.exists(full) or open(full, "rb").read() != raw:
            with open(full, "wb") as f:
                f.write(raw)

        source = "殆知阁 sparse 克隆 · %s · %s" % (path, SOURCE_URL)
        entries.append({
            "file": name, "bytes": len(raw), "chars": chars,
            "lines": len(nonempty), "sha256": sha256_bytes(raw),
            "title": stem, "author": author, "底本(版本)": EDITION,
            "许可": LICENSE, "来源": source, "status": status,
            "git_path": path,
        })

    entries.sort(key=lambda e: e["file"])

    # 对账：磁盘已有但目录未登记的孤儿（外文 etext），复用 build-books 测量补登记。
    bb = load_build_books()
    registered = {r[0] for r in old_rows}
    orphans = sorted(existing_on_disk - registered - {e["file"] for e in entries})
    orphan_rows = []
    for name in orphans:
        m = bb.measure(os.path.join(BOOKS, name), name)
        orphan_rows.append({c: m[c] for c in COLUMNS})

    # 幂等重建 catalog：保留非本单旧行，追入本单新行 + 孤儿补登记行。
    kept = [r for r in old_rows if not is_batch_row(r)]
    new_rows = [[e[c] for c in COLUMNS] for e in entries]
    orphan_rows = [[o[c] for c in COLUMNS] for o in orphan_rows]
    all_rows = sorted(kept + new_rows + orphan_rows, key=lambda r: r[0])
    with open(CATALOG, "w", encoding="utf-8") as f:
        f.write("\t".join(COLUMNS) + "\n")
        for r in all_rows:
            f.write("\t".join(tsv_escape(x) for x in r) + "\n")

    # 续 SOURCES.md 本节：先剥上一轮同节再重写（幂等）。
    with open(SOURCES, encoding="utf-8") as f:
        md = f.read()
    sec_start = md.find("## 十四、剧曲")
    if sec_start >= 0:
        md = md[:sec_start].rstrip() + "\n"
    md += "\n## 十四、剧曲（元杂剧 / 散曲）\n\n"
    md += ("底本出自殆知阁 sparse 克隆 git 对象树（`git cat-file blob HEAD:<路径>` 直取），"
           "源仓 %s ，公版古籍整理本，整理层无现代版权声明。本部为元杂剧与散曲，"
           "备曲牌、小令、套数与戏曲用典语料。\n\n" % SOURCE_URL)
    for e in entries:
        md += "- %s — %s — %s — PD（古籍原文，整理本无版权声明） — %s ｜ 取件 %s ｜ sha256 %s\n" % (
            e["title"], e["author"], EDITION, e["git_path"], FETCH_TS,
            e["sha256"][:12])
    if orphan_rows:
        md += "\n既有磁盘孤儿外文 etext 补登记 %d 部（整理/译本层权利待核）。\n" % len(orphan_rows)
    md += "\n"
    with open(SOURCES, "w", encoding="utf-8") as f:
        f.write(md)

    # 更新 EXPECTED_TOTAL 为磁盘实测总数。
    total_on_disk = len([n for n in os.listdir(BOOKS) if n.endswith(".txt")])
    with open(BUILD_PY, encoding="utf-8") as f:
        bp = f.read()
    bp = re.sub(r"EXPECTED_TOTAL = \d+",
                "EXPECTED_TOTAL = %d" % total_on_disk, bp, count=1)
    with open(BUILD_PY, "w", encoding="utf-8") as f:
        f.write(bp)

    print("QU-IMPORT: 新入 %d 部 / 孤儿补登记 %d 部 / 磁盘总数 %d / 待核 %d"
          % (len(entries), len(orphan_rows), total_on_disk, len(pending)))
    for p in pending:
        print("  ✗ %s：%s" % (p["path"], p["reason"]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
