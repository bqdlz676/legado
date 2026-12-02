#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 典故倒排索引 R1（只派生索引，不改 ``allusion.txt`` 本体）。

为什么是这段
  规格 §典故反查：阅读页点典故要能按「出处 / 朝代 / 主题」反查；工作分组 G06
  要求词表典故索引。R1 只做从冻结源表 ``allusion.txt`` 派生的三张倒排索引 +
  一张按书名的统计表；朝代、主题分类与「典故 → 书中出现位置」正排索引留 R2
  （见 ``docs/交接-典故R2.md``），本段不留半成品分类字段。

口径
  - 源表五列（词条 / 拼音 / 释义 / source / confidence），逐行只读；本脚本不回写、
    不补释义、不调整 confidence。``AllusionDict.kt`` 按列下标取前 3 列，追加索引文件
    对原表零干扰。
  - 条目主键 ``al:#####``：物理行号 1-based 补零，重跑不变；id 区间与首字偏移都能
    回查源表原行。
  - 书名解析：source 取首个 ``·`` 之前部分；source 为空或 ``待考`` 归 ``待考``；
    无 ``·`` 的整条出处视为书名（如 ``红楼梦``、``老子``），不擅自改判待考。
  - 解析率 = 解析到实书的条数 / 总条数（``待考`` 桶计入未解析），由实数计算，不写死。
  - 纯标准库；幂等（排序后落盘，TSV 行内无时间戳、无随机序）；``--check`` 重算并
    逐字节比对，偏移逐条 seek 回查；``--update`` 生成 / 刷新产物。

用法（仓库根）
  python3 data_scripts/build-allusion-index.py            # = --update
  python3 data_scripts/build-allusion-index.py --update
  python3 data_scripts/build-allusion-index.py --check

产物（app/src/main/assets/lexicon/allusion/）
  by_source.tsv      书名 → 词条 id 列表（count + ids）
  by_confidence.tsv  三档 confidence → 条数 + id 区间（id_min / id_max）
  by_term.tsv        词条首字 → 条目偏移（line 1-based / byte_offset 0-based，可回查）
  allusion_stats.tsv 按书名：条数 / high / medium / low / 平均释义长度
  _index.json        条数 / 字节 / 生成时间 / 源表 sha256 / schema 字段说明
"""

from __future__ import annotations

import argparse
import datetime
import hashlib
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC_PATH = ROOT / "app" / "src" / "main" / "assets" / "allusion.txt"
OUT_DIR = ROOT / "app" / "src" / "main" / "assets" / "lexicon" / "allusion"

# confidence 三档固定枚举（与源表第 5 列一致；新增档位必须先改源表口径）。
CONFIDENCE = ("high", "medium", "low")
UNRESOLVED = "待考"
ID_PREFIX = "al:"
SCHEMA_VERSION = 1

BY_SOURCE = "by_source.tsv"
BY_CONF = "by_confidence.tsv"
BY_TERM = "by_term.tsv"
STATS = "allusion_stats.tsv"
INDEX_JSON = "_index.json"


# ---------------------------------------------------------------------------
# 源表装载与解析
# ---------------------------------------------------------------------------

def _sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def split_book(source: str) -> tuple[str, bool]:
    """出处 → (书名, 是否解析到实书)。

    书名只取首个 ``·`` 之前；空串 / ``待考`` 归未解析。无 ``·`` 的整条出处原样作为
    书名键（这类条目本身就是单书名或篇名直引），不在此处二次推断。
    """
    s = source.strip()
    if not s or s == UNRESOLVED:
        return UNRESOLVED, False
    if "·" in s:
        book = s.split("·", 1)[0].strip()
        return (book or UNRESOLVED), bool(book)
    return s, True


def load_records() -> tuple[list[dict], bytes]:
    """逐行装载源表，记录物理行号与字节偏移；列数 / 空字段 / 非法 confidence 即拒收。"""
    data = SRC_PATH.read_bytes()
    records: list[dict] = []
    cursor = 0
    chunks = data.split(b"\n")
    for i, raw in enumerate(chunks, start=1):
        # 末尾换行产生的空尾块不算条目；源表若末行无换行，最后一块照常装载。
        if i == len(chunks) and raw == b"":
            break
        offset = cursor
        fields = raw.decode("utf-8").split("\t")
        if len(fields) != 5:
            raise ValueError(f"{SRC_PATH.name}:{i} 列数={len(fields)}（应为 5）")
        word, pinyin, defn, source, conf = (f.strip() for f in fields)
        if not word or not defn:
            raise ValueError(f"{SRC_PATH.name}:{i} 词条或释义为空，拒收")
        if conf not in CONFIDENCE:
            raise ValueError(f"{SRC_PATH.name}:{i} confidence 非法: {conf!r}")
        book, resolved = split_book(source)
        records.append({
            "id": f"{ID_PREFIX}{i:05d}",
            "line": i,
            "offset": offset,
            "word": word,
            "pinyin": pinyin,
            "def": defn,
            "source": source,
            "book": book,
            "resolved": resolved,
            "confidence": conf,
        })
        cursor += len(raw) + 1
    if not records:
        raise ValueError(f"{SRC_PATH.name} 无有效条目")
    return records, data


# ---------------------------------------------------------------------------
# 索引装配
# ---------------------------------------------------------------------------

def assemble(records: list[dict]) -> dict:
    """把记录分组为三张倒排视图；分组键排序固定，保证两次落盘字节一致。"""
    by_source: dict[str, list[dict]] = {}
    by_conf: dict[str, list[dict]] = {c: [] for c in CONFIDENCE}
    by_term: list[tuple[str, dict]] = []
    for rec in records:
        by_source.setdefault(rec["book"], []).append(rec)
        by_conf[rec["confidence"]].append(rec)
        by_term.append((rec["word"][0], rec))

    # by_source：条数降序，书名升序（同条数时书名排序稳定）。
    source_rows = []
    for book, recs in by_source.items():
        source_rows.append((book, len(recs), [r["id"] for r in recs]))
    source_rows.sort(key=lambda x: (-x[1], x[0]))

    # by_confidence：档位固定顺序；id 区间按行号取 min / max。
    conf_rows = []
    for conf in CONFIDENCE:
        recs = by_conf[conf]
        ids = [r["id"] for r in recs]
        lo = min(ids) if ids else ""
        hi = max(ids) if ids else ""
        conf_rows.append((conf, len(recs), lo, hi))

    # by_term：首字升序，同字内行号升序。
    by_term.sort(key=lambda x: (x[0], x[1]["line"]))

    # 统计表：与 by_source 同序；释义长度按 Unicode 码点计，均值保留 1 位小数。
    stats_rows = []
    for book, recs in by_source.items():
        counts = {c: 0 for c in CONFIDENCE}
        total_len = 0
        for r in recs:
            counts[r["confidence"]] += 1
            total_len += len(r["def"])
        avg = round(total_len / len(recs), 1)
        stats_rows.append((book, len(recs), counts["high"], counts["medium"],
                           counts["low"], f"{avg:.1f}"))
    stats_rows.sort(key=lambda x: (-x[1], x[0]))

    return {
        "source_rows": source_rows,
        "conf_rows": conf_rows,
        "term_rows": by_term,
        "stats_rows": stats_rows,
        "by_conf": by_conf,
        "by_source": by_source,
    }


def _render_tsv(header: str, rows: list[list[str]]) -> str:
    body = [header] + ["\t".join(row) for row in rows]
    return "\n".join(body) + "\n"


def render_files(records: list[dict], data: bytes) -> dict[str, str]:
    """装配三张 TSV + 统计表，返回 {文件名: 文本}。"""
    idx = assemble(records)

    by_source_text = _render_tsv(
        "# book\tcount\tids",
        [[book, str(n), ",".join(ids)] for book, n, ids in idx["source_rows"]],
    )
    by_conf_text = _render_tsv(
        "# confidence\tcount\tid_min\tid_max",
        [[c, str(n), lo, hi] for c, n, lo, hi in idx["conf_rows"]],
    )
    by_term_text = _render_tsv(
        "# first_char\tid\tline\tbyte_offset",
        [[ch, r["id"], str(r["line"]), str(r["offset"])]
         for ch, r in idx["term_rows"]],
    )
    stats_text = _render_tsv(
        "# book\tcount\thigh\tmedium\tlow\tavg_def_len",
        [[book, str(n), str(h), str(m), str(l), avg]
         for book, n, h, m, l, avg in idx["stats_rows"]],
    )

    files = {
        BY_SOURCE: by_source_text,
        BY_CONF: by_conf_text,
        BY_TERM: by_term_text,
        STATS: stats_text,
    }

    resolved = sum(1 for r in records if r["resolved"])
    totals = {
        "entries": len(records),
        "books": len(idx["by_source"]),
        "firstChars": len({r["word"][0] for r in records}),
        "resolved": resolved,
        "unresolved": len(records) - resolved,
        "parseRate": round(resolved / len(records), 4),
        "confidence": {c: len(idx["by_conf"][c]) for c in CONFIDENCE},
    }

    file_meta: dict[str, dict] = {}
    for name, text in files.items():
        blob = text.encode("utf-8")
        file_meta[name] = {
            "rows": text.count("\n") - 1,
            "bytes": len(blob),
            "sha256": _sha256_bytes(blob),
        }

    index_json = {
        "layer": "allusion-index",
        "schemaVersion": SCHEMA_VERSION,
        "note": "由 allusion.txt 派生的只读倒排索引；R1 不含朝代 / 主题分类与出场位置正排索引（见交接-典故R2）。",
        "schema": {
            "by_source.tsv": "书名 → 条目 id 列表；书名取 source 首个 · 之前，解析不出归 待考；ids 逗号相连。",
            "by_confidence.tsv": "high/medium/low 三档 → 条数 + id 区间（id_min / id_max，行号序）。",
            "by_term.tsv": "词条首字 → 条目定位；line 为源表 1-based 物理行号，byte_offset 为源表 0-based 字节偏移，seek 后 readline 即原行。",
            "allusion_stats.tsv": "按书名统计条数、三档分布、平均释义长度（码点均值，1 位小数）。",
            "id": "al:#####，源表物理行号补零；重跑不变，不引入源表之外的新主键。",
        },
        "source": {
            "file": "allusion.txt",
            "rows": len(records),
            "bytes": len(data),
            "sha256": _sha256_bytes(data),
        },
        "files": file_meta,
        "totals": totals,
        "generatedAt": datetime.datetime.now().astimezone().isoformat(timespec="seconds"),
    }
    files[INDEX_JSON] = json.dumps(index_json, ensure_ascii=False, indent=2) + "\n"
    return files


# ---------------------------------------------------------------------------
# 写盘 / 校验
# ---------------------------------------------------------------------------

def write_files(files: dict[str, str]) -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    for name, text in files.items():
        (OUT_DIR / name).write_text(text, encoding="utf-8")


def check(records: list[dict], data: bytes) -> int:
    """重算并与磁盘产物逐项比对；偏移逐条 seek 回查；任一不符 exit 1。"""
    files = render_files(records, data)
    errors: list[str] = []

    # 1. TSV 逐字节一致（幂等性）；_index.json 除 generatedAt 外逐字段比对。
    for name, text in files.items():
        path = OUT_DIR / name
        if not path.exists():
            errors.append(f"缺产物: {name}")
            continue
        existing = path.read_text(encoding="utf-8")
        if name == INDEX_JSON:
            new_meta = json.loads(text)
            old_meta = json.loads(existing)
            for key in ("source", "files", "totals", "schemaVersion"):
                if old_meta.get(key) != new_meta.get(key):
                    errors.append(f"{name} {key} 与重算不一致")
        elif existing != text:
            errors.append(f"{name} 内容与重算不一致（幂等失败）")

    # 2. 无重复 id；三张索引覆盖条数与源表一致。
    ids = [r["id"] for r in records]
    if len(set(ids)) != len(ids):
        errors.append("存在重复条目 id")

    idx = assemble(records)
    source_id_total = sum(n for _, n, _ in idx["source_rows"])
    conf_total = sum(n for _, n, _, _ in idx["conf_rows"])
    if source_id_total != len(records):
        errors.append(f"by_source 条目数 {source_id_total} ≠ 源表 {len(records)}")
    if conf_total != len(records):
        errors.append(f"by_confidence 条数 {conf_total} ≠ 源表 {len(records)}")
    if len(idx["term_rows"]) != len(records):
        errors.append(f"by_term 条数 {len(idx['term_rows'])} ≠ 源表 {len(records)}")

    # 3. by_term 偏移逐条回查：按偏移切出原行，首列去空格后必须等于该词条。
    rec_by_id = {r["id"]: r for r in records}
    for ch, rec in idx["term_rows"]:
        line_bytes = data[rec["offset"]:].split(b"\n", 1)[0]
        fields = line_bytes.decode("utf-8").split("\t")
        if fields[0].strip() != rec["word"]:
            errors.append(f"偏移回查失败: {rec['id']} offset={rec['offset']}")
        if rec["word"][0] != ch:
            errors.append(f"首字不符: {rec['id']} {ch}")

    # 4. by_source / by_confidence 的归属一致性（id 必须落在对应桶）。
    for book, _, id_list in idx["source_rows"]:
        for rid in id_list:
            if rec_by_id[rid]["book"] != book:
                errors.append(f"by_source 归属漂移: {rid} → {book}")
    for conf, _, _lo, _hi in idx["conf_rows"]:
        for rid in (r["id"] for r in idx["by_conf"][conf]):
            if rec_by_id[rid]["confidence"] != conf:
                errors.append(f"by_confidence 归属漂移: {rid} → {conf}")

    # 5. 解析率必须是 [0,1] 实数；待考桶计入未解析。
    meta = json.loads(files[INDEX_JSON])["totals"]
    if not (0.0 <= meta["parseRate"] <= 1.0):
        errors.append("解析率越界")
    if meta["resolved"] + meta["unresolved"] != meta["entries"]:
        errors.append("resolved + unresolved ≠ entries")

    if errors:
        for e in errors[:20]:
            print("CHECK-FAIL:", e, file=sys.stderr)
        return 1

    rate = f"{meta['parseRate'] * 100:.2f}%"
    print(f"ALLUSION-INDEX: OK（条目 {meta['entries']} / 出处书 {meta['books']} / "
          f"首字 {meta['firstChars']} / 解析率 {rate}）")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="典故倒排索引 R1 生成 / 校验")
    parser.add_argument("--update", action="store_true", help="生成并刷新索引产物")
    parser.add_argument("--check", action="store_true", help="重算比对，漂移则退出 1")
    args = parser.parse_args()

    records, data = load_records()

    if args.check:
        return check(records, data)

    # 默认动作即 --update（与现有数据脚本口径一致）。
    files = render_files(records, data)
    write_files(files)
    totals = json.loads(files[INDEX_JSON])["totals"]
    rate = f"{totals['parseRate'] * 100:.2f}%"
    print(f"ALLUSION-INDEX: OK（条目 {totals['entries']} / 出处书 {totals['books']} / "
          f"首字 {totals['firstChars']} / 解析率 {rate}）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
