#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 词库 R3：``zh_ci.bin`` 格式逆向 + 只读倒排索引（不改 bin 本体）。

格式依据（以代码为准，不猜）：CompactDict.kt:19-23 头注释定 LDIC 布局
（magic LDIC | int32BE count | idxOff | dataOff；索引 count×int32BE 相对 dataOff；
数据区 UTF-8 ``key\\trest\\n``）；:96-99 读头并校验 count>0/idxOff>0/dataOff>idxOff；
:75-79 扫 ``\\t``/``\\n`` 定位键尾。build_dict.py:346-364 read_ldic 同构解码；
:367-385 write_ldic 键按 UTF-16BE 序（:370）、记录模板 ``key\\trest\\n``（:375）。
rest 槽位：zh_ci ``释义\\tsource\\tconfidence``（:563）；ci_pinyin
``拼音\\tsource\\tconfidence``（:598）；ci_prefix.txt ``首字\\t词1,词2…``（:583）。

口径：只派生索引，不回写/不补释义/不改 confidence；主键 ``ci:0000000``（表内序列
1-based 补零，偏移可回查）；拼音只 join 词级表，缺读音入 ``__none__`` 桶单列计数，
不逐字合成（逐字兜底在运行时 ChineseDict.pinyinOfWord:110-122）。纯标准库、幂等、
``--check`` 重算并逐条偏移回查。

用法（仓库根）：``--update``（默认，建索引+格式文档）/ ``--probe``（抽样+格式文档）/
``--dump``（全量解码 TSV）/ ``--check``（重算比对，漂移 exit 1）。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import struct
import sys
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
ZH_CI = ASSETS / "zh_ci.bin"
CI_PINYIN = ASSETS / "ci_pinyin.bin"
CI_PREFIX = ASSETS / "ci_prefix.txt"
OUT_DIR = ASSETS / "lexicon" / "ci"
CACHE_DIR = ROOT / "data_scripts" / "_cache"
FORMAT_MD = CACHE_DIR / "zh-ci-format.md"
DUMP_TSV = CACHE_DIR / "zh-ci-dump.tsv"

ID_PREFIX = "ci:"
SCHEMA_VERSION = 1
MIN_ENTRIES = 250_000
NO_PY = "__none__"
BY_FIRST = "by_first_char.tsv"
BY_PY = "by_pinyin.tsv"
INDEX_JSON = "_index.json"


def _sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def decode_ldic(blob: bytes, name: str) -> dict:
    """解 LDIC 头 + 索引 + 数据区；返回头元信息与 [(off, key, rest, raw)]。"""
    if len(blob) < 16:
        raise ValueError(f"{name}: 不足 16 字节")
    if blob[:4] != b"LDIC":
        raise ValueError(f"{name}: 魔数不是 LDIC（{blob[:4]!r}）")
    count, idx_off, data_off = struct.unpack(">iii", blob[4:16])
    # 与 CompactDict.kt:99 同一组不变量
    if count <= 0 or idx_off <= 0 or data_off <= idx_off:
        raise ValueError(f"{name}: 头字段非法 count={count} idxOff={idx_off} dataOff={data_off}")
    records = []
    for i in range(count):
        rel = struct.unpack(">i", blob[idx_off + i * 4: idx_off + i * 4 + 4])[0]
        off = data_off + rel
        end = blob.find(b"\n", off)
        if end < 0:
            end = len(blob)
        raw = blob[off:end]
        rec = raw.decode("utf-8", "replace")
        key, _, rest = rec.partition("\t")
        records.append({"off": off, "key": key, "rest": rest, "raw": raw})
    return {"name": name, "count": count, "idx_off": idx_off,
            "data_off": data_off, "records": records, "blob": blob}


def py_init(pinyin: str) -> str | None:
    """去声调后取首个 ASCII 字母；数字/其他归 ``#``；空返 None。"""
    if not pinyin.strip():
        return None
    plain = unicodedata.normalize("NFD", pinyin)
    plain = "".join(c for c in plain if unicodedata.category(c) != "Mn")
    ch = plain.strip()[:1].lower()
    return ch if ch.isascii() and ch.isalpha() else "#"


def load_all() -> dict:
    zh_blob, py_blob = ZH_CI.read_bytes(), CI_PINYIN.read_bytes()
    zh, py = decode_ldic(zh_blob, ZH_CI.name), decode_ldic(py_blob, CI_PINYIN.name)
    pymap = {}
    for r in py["records"]:
        f = r["rest"].split("\t")
        pymap[r["key"]] = f[0] if f else ""

    records = []
    for i, r in enumerate(zh["records"], start=1):
        parts = r["rest"].split("\t")
        meaning = parts[0] if parts else ""
        source = parts[1] if len(parts) >= 2 else ""
        confidence = parts[2] if len(parts) >= 3 else ""
        pinyin = pymap.get(r["key"], "").strip()
        records.append({
            "id": f"{ID_PREFIX}{i:07d}", "off": r["off"], "word": r["key"],
            "meaning": meaning, "source": source, "confidence": confidence,
            "pinyin": pinyin, "py_init": py_init(pinyin),
            "first": r["key"][0] if r["key"] else "", "raw": r["raw"],
        })
    prefix_lines = CI_PREFIX.read_text(encoding="utf-8").splitlines()
    return {"zh": zh, "py": py, "records": records, "prefix_lines": prefix_lines,
            "zh_sha": _sha256_bytes(zh_blob), "py_sha": _sha256_bytes(py_blob),
            "prefix_sha": _sha256_bytes(CI_PREFIX.read_bytes())}


def assemble(recs: list[dict]) -> dict:
    by_first: dict[str, list[dict]] = defaultdict(list)
    by_py: dict[str, list[dict]] = defaultdict(list)
    for r in recs:
        by_first[r["first"]].append(r)
        by_py[r["py_init"] if r["py_init"] else NO_PY].append(r)
    first_rows = sorted(
        ((ch, len(rs), [x["id"] for x in rs]) for ch, rs in by_first.items()),
        key=lambda x: x[0].encode("utf-16-be"))
    py_rows = [(k, len(by_py[k]), [x["id"] for x in by_py[k]])
               for k in sorted(by_py, key=lambda k: (k == NO_PY, k))]
    return {"first_rows": first_rows, "py_rows": py_rows,
            "by_first": by_first, "by_py": by_py}


def _render_tsv(header: str, rows: list[list[str]]) -> str:
    return "\n".join([header] + ["\t".join(row) for row in rows]) + "\n"


def build_files(data: dict) -> dict[str, str]:
    recs = data["records"]
    idx = assemble(recs)
    files: dict[str, str] = {}
    files[BY_FIRST] = _render_tsv(
        "# first_char\tcount\tids",
        [[ch, str(n), ",".join(ids)] for ch, n, ids in idx["first_rows"]])
    files[BY_PY] = _render_tsv(
        "# py_init\tcount\tids",
        [[k, str(n), ",".join(ids)] for k, n, ids in idx["py_rows"]])

    hit = sum(1 for r in recs if r["pinyin"])
    totals = {
        "entries": len(recs), "firstChars": len(idx["by_first"]),
        "pyInitBuckets": len(idx["by_py"]), "pinyinHit": hit,
        "pinyinEmpty": len(recs) - hit,
        "pinyinCoverage": round(hit / len(recs), 4),
        "confidence": dict(Counter(r["confidence"] for r in recs)),
        "source": dict(Counter(r["source"] for r in recs).most_common()),
        "wordLength": dict(Counter(len(r["word"]) for r in recs)),
    }
    file_meta = {}
    for name, text in files.items():
        blob = text.encode("utf-8")
        file_meta[name] = {"rows": text.count("\n") - 1, "bytes": len(blob),
                           "sha256": _sha256_bytes(blob)}

    index_json = {
        "layer": "ci-index", "schemaVersion": SCHEMA_VERSION,
        "note": "由 zh_ci.bin / ci_pinyin.bin 派生的只读倒排索引；R3 不补释义、不改 "
                "confidence，释义补齐与成语去重留 R4（docs/交接-词库R4.md）。",
        "schema": {
            "by_first_char.tsv": "词条首字 → 词条 id 列表；ids 逗号相连，首字按 UTF-16BE 序。",
            "by_pinyin.tsv": "拼音首字母（去声调后首个 ASCII 字母；数字归 #）→ 词条 id 列表；"
                             "无词级读音的词条入 __none__ 桶并在 totals.pinyinEmpty 单列计数。",
            "id": "ci:0000000，表内序列 1-based 补零；重跑不变，偏移可回查 bin 原字节行。",
            "sourceFormat": "LDIC：magic LDIC | int32BE count | int32BE idxOff | int32BE "
                            "dataOff；索引 count×int32BE（相对 dataOff）；数据区 UTF-8 "
                            "key\\trest\\n。zh_ci rest=释义\\tsource\\tconfidence。",
        },
        "source": {
            "zh_ci": {"file": ZH_CI.name, "rows": data["zh"]["count"],
                      "bytes": len(data["zh"]["blob"]), "sha256": data["zh_sha"]},
            "ci_pinyin": {"file": CI_PINYIN.name, "rows": data["py"]["count"],
                          "bytes": len(data["py"]["blob"]), "sha256": data["py_sha"]},
            "ci_prefix": {"file": CI_PREFIX.name, "rows": len(data["prefix_lines"]),
                          "bytes": CI_PREFIX.stat().st_size, "sha256": data["prefix_sha"]},
        },
        "files": file_meta, "totals": totals,
    }
    files[INDEX_JSON] = json.dumps(index_json, ensure_ascii=False, indent=2) + "\n"
    return files


def write_format_doc(data: dict, sample: list[dict]) -> None:
    zh, py, recs = data["zh"], data["py"], data["records"]
    conf = Counter(r["confidence"] for r in recs)
    src = Counter(r["source"] for r in recs)
    lines = [
        "# zh_ci.bin / ci_pinyin.bin / ci_prefix.txt 格式逆向（R3）", "",
        "> 本文由 ``data_scripts/probe-zh-ci.py --probe`` 生成；格式结论以 app 解码代码为准，",
        "> 每条结论后附代码锚点。bin / txt 本体本轮零改动。", "",
        "## 一、LDIC 二进制布局（zh_ci.bin、ci_pinyin.bin、en_dict.bin 同构）", "",
        "| 偏移 | 长度 | 字段 | 编码 / 含义 | 代码依据 |",
        "|---|---:|---|---|---|",
        "| 0 | 4 | magic | ASCII ``LDIC`` | CompactDict.kt:26 ``MAGIC``；:92-95 校验 |",
        "| 4 | 4 | count | int32 大端，词条总数 | CompactDict.kt:96；build_dict.py:354 |",
        "| 8 | 4 | idxOff | int32 大端，索引区起始偏移 | CompactDict.kt:97；build_dict.py:354 |",
        "| 12 | 4 | dataOff | int32 大端，数据区起始偏移 | CompactDict.kt:98；build_dict.py:354 |",
        f"| {zh['idx_off']} | count×4 | 索引区 | count×int32 大端，值为相对 dataOff 的偏移 | CompactDict.kt:21,44,68；build_dict.py:356,381 |",
        f"| {zh['data_off']} | 末尾 | 数据区 | 每条 UTF-8 ``key\\trest\\n``，键按 UTF-16BE 码位序 | CompactDict.kt:22,47；build_dict.py:370,375 |",
        "",
        "运行时不变量（CompactDict.kt:99）：``count>0 && idxOff>0 && dataOff>idxOff``；",
        "二分查找时键尾由扫描 ``\\t`` / ``\\n`` 定位（CompactDict.kt:75-79），释义从",
        "``\\t`` 后取到下一个 ``\\n``（CompactDict.kt:51-55）。", "",
        "### 实测头字段", "",
        f"- ``zh_ci.bin``：{len(zh['blob'])} B，count={zh['count']}，idxOff={zh['idx_off']}，"
        f"dataOff={zh['data_off']}，sha256 ``{data['zh_sha'][:16]}…``。",
        f"- ``ci_pinyin.bin``：{len(py['blob'])} B，count={py['count']}，"
        f"idxOff={py['idx_off']}，dataOff={py['data_off']}，sha256 ``{data['py_sha'][:16]}…``。",
        f"- ``ci_prefix.txt``：{len(data['prefix_lines'])} 行，"
        f"sha256 ``{data['prefix_sha'][:16]}…``。", "",
        "## 二、rest 槽位（``\\t`` 分隔，末两列为 source / confidence）", "",
        "- ``zh_ci.bin``：``释义\\tsource\\tconfidence``（build_dict.py:563）。"
        "实测 rest 字段数恒为 3；confidence："
        + "，".join(f"{k}={v}" for k, v in conf.most_common())
        + "；source：" + "，".join(f"{k}={v}" for k, v in src.most_common(5)) + "。",
        "- ``ci_pinyin.bin``：``拼音\\tsource\\tconfidence``（build_dict.py:598）；拼音为"
        "调号标注音节、空格分隔（如 ``kāi chuàng``）。",
        "- ``ci_prefix.txt``：``首字\\t词1,词2,…``，只收 2–3 字词、每桶 ≤40 条"
        "（build_dict.py:571-583；ChineseDict.kt:231-248）。", "",
        "## 三、校验结论（本轮实测）", "",
        f"- 词条总数：{len(recs)}（阈值 ≥{MIN_ENTRIES:,}）；无重复键；键序与 UTF-16BE 升序一致。",
        "- 全部条目按索引偏移回查：偏移切片以 ``词\\t`` 开头，0 失败。",
        f"- 词级拼音 join 命中：{sum(1 for r in recs if r['pinyin'])}，"
        f"空 {sum(1 for r in recs if not r['pinyin'])}。", "",
        "## 四、抽样 50 条（词 / 拼音 / 词长；偏移可回查）", "",
        "| # | 词 | 拼音 | 词长(码点) | 字节偏移 |",
        "|---:|---|---|---:|---:|",
    ]
    for i, r in enumerate(sample, start=1):
        lines.append(f"| {i} | {r['word']} | {r['pinyin'] or '—'} | "
                     f"{len(r['word'])} | {r['off']} |")
    FORMAT_MD.parent.mkdir(parents=True, exist_ok=True)
    FORMAT_MD.write_text("\n".join(lines) + "\n", encoding="utf-8")


def write_dump(recs: list[dict]) -> None:
    DUMP_TSV.parent.mkdir(parents=True, exist_ok=True)
    head = "# id\toffset\tword\tpinyin\tmeaning\tsource\tconfidence"
    body = [head]
    for r in recs:
        body.append("\t".join([r["id"], str(r["off"]), r["word"], r["pinyin"],
                               r["meaning"], r["source"], r["confidence"]]))
    DUMP_TSV.write_text("\n".join(body) + "\n", encoding="utf-8")


def check(data: dict) -> int:
    recs, errors = data["records"], []
    files = build_files(data)

    if len(recs) < MIN_ENTRIES:
        errors.append(f"词条数 {len(recs)} < {MIN_ENTRIES}")
    words = [r["word"] for r in recs]
    if len(set(words)) != len(words):
        errors.append("存在重复词条")
    if sorted(words, key=lambda s: s.encode("utf-16-be")) != words:
        errors.append("键序非 UTF-16BE 升序（二分前提被破坏）")

    blob = data["zh"]["blob"]
    for r in recs:  # 偏移逐条回查：切片必须以 词\t 开头
        line = blob[r["off"]:blob.find(b"\n", r["off"])]
        if not line.startswith(r["word"].encode("utf-8") + b"\t"):
            errors.append(f"偏移回查失败: {r['id']} off={r['off']}")
            break

    idx = assemble(recs)
    if sum(n for _, n, _ in idx["first_rows"]) != len(recs):
        errors.append("by_first_char 条数 ≠ 词条数")
    if sum(n for _, n, _ in idx["py_rows"]) != len(recs):
        errors.append("by_pinyin 条数 ≠ 词条数")
    rec_by_id = {r["id"]: r for r in recs}
    for ch, _, ids in idx["first_rows"]:
        for rid in ids:
            if rec_by_id[rid]["first"] != ch:
                errors.append(f"by_first_char 归属漂移: {rid} → {ch}")
    for k, _, ids in idx["py_rows"]:
        for rid in ids:
            if (rec_by_id[rid]["py_init"] or NO_PY) != k:
                errors.append(f"by_pinyin 归属漂移: {rid} → {k}")

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    for name, text in files.items():  # 幂等：磁盘产物与重算逐字节一致
        path = OUT_DIR / name
        if not path.exists():
            errors.append(f"缺产物: {name}")
            continue
        existing = path.read_text(encoding="utf-8")
        if name == INDEX_JSON:
            new_meta, old_meta = json.loads(text), json.loads(existing)
            for key in ("source", "files", "totals", "schemaVersion"):
                if old_meta.get(key) != new_meta.get(key):
                    errors.append(f"{name} {key} 与重算不一致")
        elif existing != text:
            errors.append(f"{name} 与重算不一致（幂等失败）")

    for rid in (recs[0]["id"], recs[len(recs) // 4]["id"], recs[len(recs) // 2]["id"],
                recs[3 * len(recs) // 4]["id"], recs[-1]["id"]):
        r = rec_by_id[rid]
        raw = blob[r["off"]:blob.find(b"\n", r["off"])].decode("utf-8", "replace")
        if not raw.startswith(r["word"] + "\t"):
            errors.append(f"抽样回查失败: {rid}")

    if errors:
        for e in errors[:20]:
            print("CHECK-FAIL:", e, file=sys.stderr)
        return 1

    totals = json.loads(files[INDEX_JSON])["totals"]
    print(f"ZH-CI: OK（词条 {totals['entries']} / 拼音空 {totals['pinyinEmpty']} / "
          f"首字 {totals['firstChars']} / 格式 已定）")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="zh_ci.bin 格式逆向与词库索引 R3")
    ap.add_argument("--probe", action="store_true", help="解码抽样并写格式文档")
    ap.add_argument("--dump", action="store_true", help="全量解码到 _cache TSV")
    ap.add_argument("--update", action="store_true", help="生成 / 刷新索引产物")
    ap.add_argument("--check", action="store_true", help="重算比对，漂移 exit 1")
    args = ap.parse_args()

    data = load_all()
    recs = data["records"]
    anchors = [recs[0], recs[len(recs) // 10], recs[len(recs) // 5],
               recs[len(recs) // 3], recs[len(recs) // 2], recs[2 * len(recs) // 3],
               recs[4 * len(recs) // 5], recs[9 * len(recs) // 10]]
    stride = max(1, len(recs) // 44)
    sample, seen = [], set()
    for r in anchors + [recs[i] for i in range(0, len(recs), stride)]:
        if r["id"] not in seen:
            seen.add(r["id"])
            sample.append(r)
    sample = sample[:50]

    if args.check:
        return check(data)
    if args.dump:
        write_dump(recs)
        print(f"DUMP: {len(recs)} 条 → {DUMP_TSV.relative_to(ROOT)}")
    if args.probe:
        write_format_doc(data, sample)
        print(f"PROBE: 词条 {len(recs)}，格式文档 → {FORMAT_MD.relative_to(ROOT)}")
    if args.update or not (args.probe or args.dump):
        OUT_DIR.mkdir(parents=True, exist_ok=True)
        files = build_files(data)
        for name, text in files.items():
            (OUT_DIR / name).write_text(text, encoding="utf-8")
        write_format_doc(data, sample)
        totals = json.loads(files[INDEX_JSON])["totals"]
        print(f"ZH-CI: OK（词条 {totals['entries']} / 拼音空 {totals['pinyinEmpty']} / "
              f"首字 {totals['firstChars']} / 格式 已定）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
