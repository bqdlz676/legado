#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""X119 · 典故条目锚点核验离线构建脚本（data_scripts 域内，禁本地编译）。

为什么是这段
  旧扁平典故表 ``app/src/main/assets/allusion.txt``（31,725 行，五字段 Tab 分隔）：
  词目 / 注音 / 释义(本事叙述) / 出处 / 可靠度档位。X114 甄别时按 5/7 字段口径
  解析，误判合规子集恒为空。本脚本按真实五列口径逐条核验，不造释义、不编出处：
    ① 出处列非空且非「待考」→ 归一化书名，在准入古籍目录（``books/_catalog.tsv``
       status=已核）解析到磁盘文件（``books/`` 优先，``books_bundled/`` 兜底）；
    ② 在线扫描该文件，词目字面子串首命中即记录行号与该行截句（引句不跨段、不跨行
       拼接；一书多命中取书内最早行）；
    ③ 核验通过：把锚点（书名 / 文件 / 行号 / 引句 / 层级）回填为旧栈行第 6~10 列，
       供 ``AllusionLegacyBridge`` 组装合法 ``AllusionEntry``；
    ④ 命不中、字段残缺、书名号不配对、书内对不上的条目分桶计数，写回
       ``_unresolved/allusion.tsv`` 既有回填链，不静默丢弃。

铁律（验收口径）
  - 所有 source 必须真能在内置古籍正文里逐字命中；引句必须可在该书该行找到；
    核不上的剔出，不猜、不补疑似项。
  - 只扩充条目数，不改 ``AllusionEntry`` 契约字段名；不动测试断言。
  - 结论全部回原文实数计算；种子词表从同包 ``AllusionSeed*.kt`` 正则抽取挡重复键。

用法
  python3 data_scripts/build-allusion-reverse-lookup.py            # 构建并回填
  python3 data_scripts/build-allusion-reverse-lookup.py --check   # 幂等复核：字节一致
"""

from __future__ import annotations

import csv
import json
import os
import re
import sys
from collections import deque

# ── 路径（相对仓库根；本脚本只读写授权域内资产）──────────────────────────────
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
ALLUSION_TSV = os.path.join(ASSETS, "allusion.txt")
CATALOG_TSV = os.path.join(ASSETS, "books", "_catalog.tsv")
BOOKS_DIRS = [
    os.path.join(ASSETS, "books"),
    os.path.join(ASSETS, "books_bundled"),
]
LEDGER_TSV = os.path.join(ASSETS, "_unresolved", "allusion.tsv")
SEED_GLOB = os.path.join(
    REPO_ROOT, "app", "src", "main", "java", "io", "legado", "app", "help", "allusion"
)

# ── 甄别分桶键（与 AllusionLegacyBridge 对账口径一致）────────────────────────
BUCKET_DUPLICATE = "duplicate"        # 词目已在既有 79 条种子内
BUCKET_WORD_LENGTH = "wordLength"     # 词长不在 2~4 字
BUCKET_BODY_MISSING = "bodyMissing"   # 释义（本事叙述）为空
BUCKET_MARK_UNPAIRED = "markUnpaired"  # 出处书名号截断不配对
BUCKET_NO_SOURCE = "noSource"         # 出处为空或「待考」
BUCKET_NO_BOOK_FILE = "noBookFile"    # 书名目录解析失败 / 磁盘文件缺失
BUCKET_NO_HIT = "noHit"               # 书内未逐字命中词目
BUCKET_WEAK_QUOTE = "weakQuote"       # 截句为空 / 过短 / 不含词目（防御桶）
BUCKET_ACCEPTED = "accepted"

ALL_BUCKETS = [
    BUCKET_DUPLICATE, BUCKET_WORD_LENGTH, BUCKET_BODY_MISSING,
    BUCKET_MARK_UNPAIRED, BUCKET_NO_SOURCE, BUCKET_NO_BOOK_FILE,
    BUCKET_NO_HIT, BUCKET_WEAK_QUOTE, BUCKET_ACCEPTED,
]

QUOTE_MIN = 4          # 引句有效长度下限（含词目）
QUOTE_CAP = 80         # 单行截句字数上限，超出按词目居中截取


# ── 工具函数 ────────────────────────────────────────────────────────────────

def norm_title(raw: str) -> str:
    """书名归一化：剥书名号 / 空白，取篇卷分隔号前的书名首段。"""
    s = raw.strip().strip("《》").strip()
    return re.split(r"[·:：]", s, maxsplit=1)[0].strip()


def mark_unpaired(source: str) -> bool:
    """出处含《但书名号不配对（数量不等 / 开闭顺序颠倒）→ True。"""
    if "《" not in source:
        return False
    if source.count("《") != source.count("》"):
        return True
    return source.index("《") > source.index("》")


def clean_field(text: str) -> str:
    """字段消毒：剥除内嵌制表符 / 换行，避免破坏 TSV 列结构。"""
    return re.sub(r"[\t\r\n]+", " ", text).strip()


def excerpt(line: str, word: str) -> str:
    """命中行截句：不跨段拼接；超长按词目居中开窗，逐字保留原文。"""
    if len(line) <= QUOTE_CAP:
        return clean_field(line)
    i = line.find(word)
    if i < 0:
        return clean_field(line[:QUOTE_CAP])
    lo = max(0, i - 30)
    hi = min(len(line), i + len(word) + 30)
    seg = clean_field(line[lo:hi])
    if lo > 0:
        seg = "…" + seg
    if hi < len(line):
        seg = seg + "…"
    return seg


def load_seed_words() -> set[str]:
    """从种子 Kotlin 源正则抽取词目，挡重复注册键。"""
    words: set[str] = set()
    seed_re = re.compile(r'word\s*=\s*"([^"]+)"')
    for name in os.listdir(SEED_GLOB):
        if not name.startswith("AllusionSeed") or not name.endswith(".kt"):
            continue
        with open(os.path.join(SEED_GLOB, name), encoding="utf-8") as f:
            for m in seed_re.finditer(f.read()):
                words.add(m.group(1))
    return words


def load_catalog() -> dict[str, str]:
    """准入目录：归一化书名 → 磁盘文件名（目录顺序先到先得）。"""
    title_to_file: dict[str, str] = {}
    with open(CATALOG_TSV, encoding="utf-8") as f:
        reader = csv.reader(f, delimiter="\t")
        next(reader, None)  # 表头
        for row in reader:
            if len(row) < 11 or row[10].strip() != "已核":
                continue
            file_name = row[0].strip()
            title = norm_title(row[5])
            if title and file_name and title not in title_to_file:
                title_to_file[title] = file_name
    return title_to_file


def resolve_disk_file(file_name: str) -> str | None:
    """按 books/ → books_bundled/ 顺序定位磁盘文件，返回存在路径；都无 → None。"""
    for directory in BOOKS_DIRS:
        path = os.path.join(directory, file_name)
        if os.path.isfile(path):
            return path
    return None


class AhoCorasick:
    """多词字面子串扫描；按书内逐行首命中记录词目。"""

    def __init__(self, words: list[str]):
        self.goto: list[dict[str, int]] = [{}]
        self.fail = [0]
        self.out: list[set[str]] = [set()]
        for w in words:
            node = 0
            for ch in w:
                nxt = self.goto[node].get(ch)
                if nxt is None:
                    nxt = len(self.goto)
                    self.goto[node][ch] = nxt
                    self.goto.append({})
                    self.fail.append(0)
                    self.out.append(set())
                node = nxt
            self.out[node].add(w)
        queue: deque[int] = deque()
        for _, nxt in self.goto[0].items():
            queue.append(nxt)
        while queue:
            u = queue.popleft()
            for ch, v in self.goto[u].items():
                f = self.fail[u]
                while f and ch not in self.goto[f]:
                    f = self.fail[f]
                self.fail[v] = self.goto[f].get(ch, 0)
                self.out[v] |= self.out[self.fail[v]]
                queue.append(v)

    def scan(self, line: str) -> set[str]:
        node = 0
        hits: set[str] = set()
        for ch in line:
            while node and ch not in self.goto[node]:
                node = self.fail[node]
            node = self.goto[node].get(ch, 0)
            hits |= self.out[node]
        return hits


# ── 主流程 ──────────────────────────────────────────────────────────────────

def classify(rows: list[list[str]], seeds: set[str],
             title_to_file: dict[str, str]):
    """首因分桶（互斥）；返回分桶行与待扫描锚点行。"""
    buckets: dict[str, list[dict]] = {b: [] for b in ALL_BUCKETS}
    pending: list[dict] = []

    for idx, cols in enumerate(rows):
        word = clean_field(cols[0]) if len(cols) > 0 else ""
        pinyin = clean_field(cols[1]) if len(cols) > 1 else ""
        mean = clean_field(cols[2]) if len(cols) > 2 else ""
        source = clean_field(cols[3]) if len(cols) > 3 else ""
        tier = clean_field(cols[4]) if len(cols) > 4 else ""

        if not word:
            buckets[BUCKET_BODY_MISSING].append(dict(
                idx=idx, word=word, pinyin=pinyin, mean=mean,
                source=source, tier=tier, reason="词目为空行",
            ))
            continue
        if word in seeds:
            buckets[BUCKET_DUPLICATE].append(dict(
                idx=idx, word=word, pinyin=pinyin, mean=mean,
                source=source, tier=tier, reason="既有种子已收，挡重复键",
            ))
            continue
        if len(word) not in (2, 3, 4):
            buckets[BUCKET_WORD_LENGTH].append(dict(
                idx=idx, word=word, pinyin=pinyin, mean=mean,
                source=source, tier=tier,
                reason=f"词长 {len(word)} 字，契约限 2~4 字",
            ))
            continue
        if not mean:
            buckets[BUCKET_BODY_MISSING].append(dict(
                idx=idx, word=word, pinyin=pinyin, mean=mean,
                source=source, tier=tier, reason="释义（本事叙述）为空",
            ))
            continue
        if not source or source == "待考":
            buckets[BUCKET_NO_SOURCE].append(dict(
                idx=idx, word=word, pinyin=pinyin, mean=mean,
                source=source, tier=tier, reason="出处为空或待考，无可核书目",
            ))
            continue
        if mark_unpaired(source):
            buckets[BUCKET_MARK_UNPAIRED].append(dict(
                idx=idx, word=word, pinyin=pinyin, mean=mean,
                source=source, tier=tier, reason="出处书名号截断不配对",
            ))
            continue

        title = norm_title(source)
        file_name = title_to_file.get(title)
        disk_path = resolve_disk_file(file_name) if file_name else None
        if not file_name or disk_path is None:
            buckets[BUCKET_NO_BOOK_FILE].append(dict(
                idx=idx, word=word, pinyin=pinyin, mean=mean,
                source=source, tier=tier, title=title,
                reason="归一化书名在准入目录无匹配 / 磁盘文件缺失",
            ))
            continue

        pending.append(dict(
            idx=idx, word=word, pinyin=pinyin, mean=mean,
            source=source, tier=tier, title=title,
            file_name=file_name, disk_path=disk_path,
        ))

    return buckets, pending


def scan_pending(pending: list[dict]):
    """按文件分组单遍扫描；首命中记录行号与截句，回填到待扫描行。"""
    by_file: dict[str, list[dict]] = {}
    for row in pending:
        by_file.setdefault(row["disk_path"], []).append(row)

    words = sorted({r["word"] for r in pending})
    ac = AhoCorasick(words)

    for disk_path, group in by_file.items():
        first_hit: dict[str, tuple[int, str]] = {}
        with open(disk_path, encoding="utf-8", errors="ignore") as f:
            for line_no, raw in enumerate(f, 1):
                line = raw.strip()
                if not line:
                    continue
                for w in ac.scan(line):
                    if w not in first_hit:
                        first_hit[w] = (line_no, excerpt(line, w))
        for row in group:
            hit = first_hit.get(row["word"])
            if hit is None:
                row["bucket"] = BUCKET_NO_HIT
                row["reason"] = "书内未逐字命中词目"
                continue
            line_no, quote = hit
            if len(quote) < QUOTE_MIN or row["word"] not in quote:
                row["bucket"] = BUCKET_WEAK_QUOTE
                row["reason"] = "引句过短或不含词目"
                continue
            row["bucket"] = BUCKET_ACCEPTED
            row["line_no"] = line_no
            row["quote"] = quote


def build_output_rows(rows: list[list[str]], buckets: dict[str, list[dict]],
                     pending: list[dict]) -> list[list[str]]:
    """组装回填后的旧栈行：accepted 带第 6~10 锚点列，其余保留五列。"""
    anchor_by_idx: dict[int, dict] = {}
    for row in pending:
        anchor_by_idx[row["idx"]] = row

    out: list[list[str]] = []
    for idx, cols in enumerate(rows):
        base = (cols + ["", "", "", "", ""])[:5]
        anchor = anchor_by_idx.get(idx)
        if anchor and anchor.get("bucket") == BUCKET_ACCEPTED:
            out.append(base + [
                anchor["title"], anchor["file_name"], str(anchor["line_no"]),
                anchor["quote"], anchor["tier"],
            ])
        else:
            out.append(base)
    return out


def sync_ledger(buckets: dict[str, list[dict]], pending: list[dict]) -> dict:
    """未过条目回流既有台账；已过条目对应旧台账行销账为 RESOLVED-MERGED。"""
    ledger_rows: list[dict] = []
    header_lines: list[str] = []
    existing: dict[str, dict] = {}
    by_subject: dict[str, dict] = {}

    with open(LEDGER_TSV, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if line.lstrip().startswith("#") or not line.strip():
                header_lines.append(line)
                continue
            cols = line.split("\t")
            if cols and cols[0] == "id":
                header_lines.append(line)
                continue
            row = {
                "id": cols[0] if len(cols) > 0 else "",
                "domain": cols[1] if len(cols) > 1 else "allusion",
                "subject": cols[2] if len(cols) > 2 else "",
                "missingFields": cols[3] if len(cols) > 3 else "",
                "triedSources": cols[4] if len(cols) > 4 else "",
                "nextSources": cols[5] if len(cols) > 5 else "",
                "retryPolicy": cols[6] if len(cols) > 6 else "",
                "attempts": cols[7] if len(cols) > 7 else "0",
                "lastAttemptUtc": cols[8] if len(cols) > 8 else "",
                "status": cols[9] if len(cols) > 9 else "NEW",
                "note": cols[10] if len(cols) > 10 else "",
            }
            ledger_rows.append(row)
            existing[row["id"]] = row
            if row["subject"]:
                by_subject.setdefault(row["subject"], row)

    accepted_words = {r["word"] for r in pending if r.get("bucket") == BUCKET_ACCEPTED}
    rejected: list[dict] = []
    for bkey, group in buckets.items():
        if bkey == BUCKET_ACCEPTED:
            continue  # 已过条目不进未解析台账；旧台账同行销账即可
        for r in group:
            item = dict(r)
            item.setdefault("bucket", bkey)
            rejected.append(item)
    rejected += [r for r in pending if r.get("bucket") != BUCKET_ACCEPTED]

    # 已过条目：旧台账同词行销账
    for row in ledger_rows:
        if row["subject"] in accepted_words and row["status"] != "RESOLVED-MERGED":
            row["status"] = "RESOLVED-MERGED"
            row["note"] = (row["note"] + "；" if row["note"] else "") + \
                "X119 锚定并入：书内逐字核验通过"

    # 未过条目：回流新台账行（待考旧行已由 collect-unresolved 登记，不重复）
    added = 0
    for row in rejected:
        word = row["word"]
        if not word:
            continue
        if row["bucket"] == BUCKET_NO_SOURCE:
            continue  # 待考 / 空出处已在 LEGACY-BACKLOG 链上跟踪
        ledger_id = f"allusion-x119-{word}"
        if ledger_id in existing or word in by_subject:
            continue
        reason = row.get("reason") or row["bucket"]
        missing = f"锚点核验未过·{row['bucket']}：{reason}"
        new_row = {
            "id": ledger_id,
            "domain": "allusion",
            "subject": word,
            "missingFields": missing,
            "triedSources": "legacy-allusion.txt|-|declared-source",
            "nextSources": "allusion-index|-|pending",
            "retryPolicy": "weekly: 随典故回填流水线复核；锚点补齐后销账",
            "attempts": "0",
            "lastAttemptUtc": "",
            "status": "NEW",
            "note": f"X119 核验分桶 {row['bucket']}；{reason}",
        }
        ledger_rows.append(new_row)
        existing[ledger_id] = new_row
        by_subject[word] = new_row
        added += 1

    # 落盘：保留原注释头与表头，数据行按 id 稳定排序
    data_rows = sorted(ledger_rows, key=lambda r: r["id"])
    with open(LEDGER_TSV, "w", encoding="utf-8", newline="\n") as f:
        for line in header_lines:
            f.write(line + "\n")
        for row in data_rows:
            f.write("\t".join([
                row["id"], row["domain"], row["subject"], row["missingFields"],
                row["triedSources"], row["nextSources"], row["retryPolicy"],
                row["attempts"], row["lastAttemptUtc"], row["status"], row["note"],
            ]) + "\n")

    return {"ledger_rows": len(data_rows), "ledger_added": added}


def load_allusion_rows() -> list[list[str]]:
    rows: list[list[str]] = []
    with open(ALLUSION_TSV, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            rows.append(line.split("\t"))
    return rows


def main() -> int:
    check_mode = "--check" in sys.argv

    seeds = load_seed_words()
    title_to_file = load_catalog()
    rows = load_allusion_rows()
    buckets, pending = classify(rows, seeds, title_to_file)
    scan_pending(pending)
    for row in pending:
        buckets.setdefault(row["bucket"], []).append(row)

    out_rows = build_output_rows(rows, buckets, pending)

    # 统计实数
    counts = {b: len(buckets.get(b, [])) for b in ALL_BUCKETS}
    accepted = [r for r in pending if r.get("bucket") == BUCKET_ACCEPTED]
    samples = [
        dict(word=r["word"], title=r["title"], file=r["file_name"],
             line=r["line_no"], quote=r["quote"])
        for r in sorted(accepted, key=lambda x: x["word"])[:10]
    ]

    if not check_mode:
        with open(ALLUSION_TSV, "w", encoding="utf-8", newline="\n") as f:
            for cols in out_rows:
                f.write("\t".join(cols) + "\n")
        ledger_stat = sync_ledger(buckets, pending)
    else:
        # 幂等复核：与磁盘现有字节逐字比对
        disk_rows = load_allusion_rows()
        if disk_rows != out_rows:
            print("CHECK FAIL: allusion.txt 重跑结果与磁盘不一致", file=sys.stderr)
            return 1
        ledger_stat = {"ledger_rows": len(disk_rows), "ledger_added": 0}

    summary = {
        "total": len(rows),
        "counts": counts,
        "accepted": len(accepted),
        "seeds": len(seeds),
        "ledger": ledger_stat,
        "samples": samples,
    }
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
