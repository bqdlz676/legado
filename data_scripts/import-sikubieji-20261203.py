#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""集藏/四库别集 第一批入库（2026-12-03 单，对应 docs/数据-四库别集入库一-20261202.md）。

职责：
- 从殆知阁 sparse 克隆 git 对象树逐字取 blob（``git cat-file blob HEAD:<路径>``），
  落盘 ``app/src/main/assets/books/``；取件后用 ``git hash-object -t blob --stdin``
  复算 blob id 与树记录比对。
- 硬闸：本单落盘总量 ≤250MB；候选先按字节从大到小排，逐部累加凑到约 240MB 即停，
  余量部数与字节写入 manifest ``next_batch`` 与报告「下一批起头清单」。
- 体检：UTF-8 严格解码（坏码部数必须 0）、非空行数、字节/字/行、sha256。
- 去重：与既有库按 basename 差集；同名同内容跳过不覆盖，同名异本消歧双存。
- 登记：幂等重建 ``_catalog.tsv``（剥除本单上一轮行后重追，11 列）；续 ``SOURCES.md``
  新节「十九、四库别集」；``build-books.py`` 的 ``EXPECTED_TOTAL`` 只升不降。

幂等：连跑两次，catalog 本单切片 / SOURCES 本节 / 批次 manifest 字节不变
（取件时刻写死，不取当前时刻）。
只读约束：不跑 ``data-manifest.py --update``；不改既有书目、不改 .kt、不碰
map/entity/people/lexicon 目录；不做 git 写；禁本地编译。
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
                        "sikubieji-import-20261203.json")

SOURCE_URL = "https://github.com/garychowcmu/daizhigev20"
EDITION = "殆知阁古代文献库快照 20261202·公版古籍整理本"
LICENSE = "公版（汉文古籍别集，作者与注家卒年超期）"
FETCH_TS = "2026-12-03 CST"  # 写死取件时刻，保证两次跑产物字节一致
DIR = "集藏/四库别集/"
BATCH_MARKER = DIR
SECTION = "## 十九、四库别集"
# 硬闸：单批落盘字节上限 250MB；累加目标约 240MB 即停（余出安全边际）。
HARD_CAP = 250 * 1024 * 1024
TARGET_BYTES = 240 * 1024 * 1024

COLUMNS = ["file", "bytes", "chars", "lines", "sha256", "title",
           "author", "底本(版本)", "许可", "来源", "status"]

DYN = "汉魏晋宋辽金元明清国朝民国"
# 文首书名页两类署名行：「集名 （清）金朝觐 撰」「集名 明 郑纪」。
AUTHOR_PAREN_RE = re.compile(
    r"[（(]([%s]+)[)）]\s*([一-龥·]{2,10})\s*(?:撰|著|着|辑|编|集|注)?\s*$" % DYN)
AUTHOR_PLAIN_RE = re.compile(
    r"^\s*\S+\s+([%s])\s+([一-龥·]{2,10})\s*$" % DYN)
# 四库提要行：「东堂集十巻宋毛滂撰」「不系舟渔集十六卷元陈髙撰」。
AUTHOR_TIP_RE = re.compile(r"([%s])([一-龥·]{2,10})撰" % DYN)
# 集名行朝代标签：「别集类四【元】」。
DYN_TAG_RE = re.compile(r"别集类[一二三四五六七八九十]+【([^】]+)】")
AUTHOR_BY_RE = re.compile(r"作者[：:]\s*([一-龥·]{2,10})")


def git(*args, input_bytes=None):
    p = subprocess.run(["git", "-C", CACHE, "-c", "gc.auto=0", *args],
                       input=input_bytes, capture_output=True, check=True)
    return p.stdout


def tree_entries(prefix):
    out = git("ls-tree", "HEAD:" + prefix.rstrip("/") + "/").decode("utf-8")
    rows = []
    for ln in out.splitlines():
        meta, path = ln.split("\t", 1)
        rows.append((meta.split()[2], prefix + os.path.basename(path)))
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
    return header, [ln.split("\t") for ln in raw[1:]]


def is_batch_row(cols) -> bool:
    return BATCH_MARKER in cols[9]


def extract_author(head):
    """从文首书名页 / 提要行机械抽朝代与作者；抽不到记「旧题佚名」，status 一律待核。"""
    for line in head[:12]:
        m = AUTHOR_PAREN_RE.search(line)
        if m:
            return "%s%s" % (m.group(1), m.group(2))
    for line in head[:12]:
        m = AUTHOR_PLAIN_RE.match(line)
        if m:
            return "%s%s" % (m.group(1), m.group(2))
    for line in head[:12]:
        m = AUTHOR_TIP_RE.search(line)
        if m:
            return "%s%s" % (m.group(1), m.group(2))
    for line in head[:12]:
        m = AUTHOR_BY_RE.search(line)
        if m:
            return m.group(1)
    return "旧题佚名"


def main():
    existing_on_disk = {n for n in os.listdir(BOOKS) if n.endswith(".txt")}
    header, old_rows = load_catalog()
    old_batch_files = {r[0] for r in old_rows if is_batch_row(r)}
    catalog_files = {r[0] for r in old_rows}

    fetched, skipped, pending = [], [], []

    for tree_sha, path in tree_entries(DIR):
        name = os.path.basename(path)
        try:
            raw = git("cat-file", "blob", "HEAD:" + path)
        except subprocess.CalledProcessError as e:
            pending.append({"path": path, "reason": "cat-file 取件失败: %s"
                            % e.stderr.decode("utf-8", "replace").strip()})
            continue
        # 复算 git blob 对象 id（与树记录比对）。
        try:
            obj_id = git("hash-object", "-t", "blob", "--stdin",
                         input_bytes=raw).decode().strip()
        except subprocess.CalledProcessError as e:
            pending.append({"path": path, "reason": "hash-object 失败: %s"
                            % e.stderr.decode("utf-8", "replace").strip()})
            continue
        if obj_id != tree_sha:
            pending.append({"path": path, "reason": "sha1 不符 树=%s 实=%s"
                            % (tree_sha, obj_id)})
            continue
        try:
            text = raw.decode("utf-8")  # 严格解码；坏码入 pending，必须为 0
        except UnicodeDecodeError as e:
            pending.append({"path": path, "reason": "UTF-8 解码失败: %s" % e})
            continue
        nonempty = [ln.strip() for ln in text.splitlines() if ln.strip()]
        if not nonempty:
            pending.append({"path": path, "reason": "空文本"})
            continue

        fetched.append({
            "path": path, "name": name, "raw": raw,
            "bytes": len(raw),
            "chars": sum(1 for c in text if not c.isspace()),
            "lines": len(nonempty),
            "sha256": sha256_bytes(raw),
            "title": os.path.splitext(name)[0],
            "author": extract_author(nonempty),
            "head": nonempty[0][:60], "tail": nonempty[-1][:60],
        })

    # 体量闸门：字节从大到小逐部累加，到约 240MB 即停；硬顶 250MB。
    fetched.sort(key=lambda e: (-e["bytes"], e["path"]))
    acc, picked = 0, []
    for e in fetched:
        if picked and acc + e["bytes"] > TARGET_BYTES:
            break
        if acc + e["bytes"] > HARD_CAP:
            break
        acc += e["bytes"]
        picked.append(e)
    remainder = fetched[len(picked):]

    entries = []
    for e in picked:
        name = e["name"]
        if name in existing_on_disk:
            with open(os.path.join(BOOKS, name), "rb") as f:
                disk_raw = f.read()
            if disk_raw == e["raw"]:
                # 同名同内容：已在既有库登记（非本单）则跳过不覆盖。
                if name in catalog_files and name not in old_batch_files:
                    skipped.append({"path": e["path"], "file": name,
                                    "reason": "既有书目已在库，内容相同，跳过不覆盖"})
                    continue
                out_name = name
            else:
                # 同名异本：消歧双存；避开非本单已占用名。
                stem = os.path.splitext(name)[0]
                out_name = stem + "（集藏别本）.txt"
                idx = 2
                while out_name in existing_on_disk and out_name not in old_batch_files:
                    out_name = "%s（集藏别本%d）.txt" % (stem, idx)
                    idx += 1
        else:
            out_name = name

        with open(os.path.join(BOOKS, out_name), "wb") as f:
            f.write(e["raw"])
        source = "殆知阁 sparse 克隆 · %s · %s" % (e["path"], SOURCE_URL)
        entries.append({
            "file": out_name, "bytes": e["bytes"], "chars": e["chars"],
            "lines": e["lines"], "sha256": e["sha256"], "title": e["title"],
            "author": e["author"], "底本(版本)": EDITION, "许可": LICENSE,
            "来源": source, "status": "待核", "git_path": e["path"],
            "head": e["head"], "tail": e["tail"],
        })

    # 清理上一轮本单落盘、本轮已不纳入的孤儿 txt（只删批次标记名下文件）。
    new_files = {e["file"] for e in entries}
    for orphan in old_batch_files - new_files:
        op = os.path.join(BOOKS, orphan)
        if os.path.isfile(op):
            os.remove(op)

    # 幂等重建 catalog：保留非本单旧行，追入本单新行；逐行 11 列断言。
    kept = [r for r in old_rows if not is_batch_row(r)]
    for r in kept:
        assert len(r) == len(COLUMNS), "既有行列数不符: %r" % r
    new_rows = [[e[c] for c in COLUMNS] for e in entries]
    all_rows = sorted(kept + new_rows, key=lambda r: r[0])
    with open(CATALOG, "w", encoding="utf-8") as f:
        f.write("\t".join(COLUMNS) + "\n")
        for r in all_rows:
            assert len(r) == len(COLUMNS), "写入行列数不符: %r" % r
            f.write("\t".join(tsv_escape(x) for x in r) + "\n")

    # 续 SOURCES.md 新节：先剥掉上一轮本单写出的同节，再重写（幂等）。
    with open(SOURCES, encoding="utf-8") as f:
        md = f.read()
    sec_start = md.find(SECTION)
    if sec_start >= 0:
        md = md[:sec_start].rstrip() + "\n"
    md += "\n%s\n\n" % SECTION
    md += ("底本均出自殆知阁 sparse 克隆 git 对象树（`git cat-file blob HEAD:<路径>` 直取），"
           "源仓 %s ，公版古籍整理本，整理层无现代版权声明。本单为四库别集第一批："
           "历代个人诗文集、合集与奏议随笔，备人物名、名物、典故与地名抽证，"
           "为人物/典故层铺底。\n\n" % SOURCE_URL)
    for e in sorted(entries, key=lambda x: x["file"]):
        md += "- %s — %s — %s — PD（古籍原文，整理本无版权声明） — %s ｜ 取件 %s ｜ sha256 %s\n" % (
            e["title"], e["author"], EDITION, e["git_path"], FETCH_TS,
            e["sha256"][:12])
    md += "\n"
    with open(SOURCES, "w", encoding="utf-8") as f:
        f.write(md)

    # EXPECTED_TOTAL 只升不降：取现行常量与磁盘实测总数的大者。
    total_on_disk = len([n for n in os.listdir(BOOKS) if n.endswith(".txt")])
    with open(BUILD_PY, encoding="utf-8") as f:
        bp = f.read()
    m = re.search(r"^EXPECTED_TOTAL = (\d+)", bp, flags=re.M)
    live_total = int(m.group(1)) if m else total_on_disk
    kept_total = max(live_total, total_on_disk)
    bp = re.sub(r"^# 2026-12-03：集藏四库别集.*\n", "", bp, flags=re.M)
    bp = re.sub(
        r"EXPECTED_TOTAL = \d+",
        "# 2026-12-03：集藏/四库别集 第一批入库（与既有书目按 basename 差集；同名异本消歧双存），"
        "%d → %d；实时总数以门禁 --check 口径为准。\nEXPECTED_TOTAL = %d"
        % (live_total, total_on_disk, kept_total),
        bp, count=1)
    with open(BUILD_PY, "w", encoding="utf-8") as f:
        f.write(bp)

    manifest = {
        "total_on_disk": total_on_disk,
        "candidate_count": len(fetched) + len(pending),
        "fetched_count": len(fetched),
        "new_count": len(entries),
        "skipped": skipped,
        "pending": pending,
        "hard_cap_bytes": HARD_CAP,
        "target_bytes": TARGET_BYTES,
        "sum_bytes": sum(e["bytes"] for e in entries),
        "sum_chars": sum(e["chars"] for e in entries),
        "sum_lines": sum(e["lines"] for e in entries),
        "next_batch": [{"path": e["path"], "file": e["name"],
                        "bytes": e["bytes"]} for e in remainder],
        "entries": [{k: e[k] for k in
                     ("file", "title", "author", "status", "git_path",
                      "bytes", "chars", "lines", "sha256", "head", "tail")}
                    for e in entries],
    }
    with open(MANIFEST, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2, sort_keys=True)

    print("IMPORT: 取件 %d / 新增 %d / 跳过 %d / pending %d / 余量下一单 %d / 磁盘总数 %d"
          % (len(fetched), len(entries), len(skipped), len(pending),
             len(remainder), total_on_disk))
    print("BYTES: 本单落盘字节 %d / 目标 %d / 硬顶 %d"
          % (manifest["sum_bytes"], TARGET_BYTES, HARD_CAP))
    return 0


if __name__ == "__main__":
    sys.exit(main())
