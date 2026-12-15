#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 英文字库：``en_dict.bin`` 全量解码落地为 ``archive/assets-held-20261215/dict/en_dict.tsv``。

格式依据（以 app 解码代码为准，不猜）：CompactDict.kt:19-23 头注释定 LDIC 布局
（magic ``LDIC`` | int32BE count | idxOff | dataOff；索引 count×int32BE 相对
dataOff；数据区 UTF-8 ``key\\trest\\n``）；:96-99 读头并校验；:75-79 扫
``\\t``/``\\n`` 定位键尾。build_dict.py:347-365 ``read_ldic`` 同构解码；
:629-641 en_dict rest = ``音标\\t释义\\tsource\\tconfidence``。

口径：
- 只派生落表，不回写 bin、不补释义、不造词形；bin 里没有的字段留空，留空率在
  报告里逐个字段报实数。
- 纯标准库、离线、确定性、幂等；``--check`` 重算并逐条偏移回查，漂移 exit 1。
- 单进程串行；容器 2 核 3G，不并行、不把 32MB 反复解（一次读入字节数组）。

用法（仓库根）：
  python3 data_scripts/build-en-dict.py            # 解码落表
  python3 data_scripts/build-en-dict.py --check    # 重算比对 + 偏移回查 + 抽样自检

2026-12-15 SLIMGATE 口径：运行期只读 assets/en_dict.bin；en_dict.tsv 是 bin 的全量
解码派生件，已移出随包目录（archive/assets-held-20261215/dict/），本脚本落表仅作审计 /
回填参考，不进 APK；默认产出即落在 held 目录，刷新链重跑不会回写 assets/dict/。
"""

from __future__ import annotations

import argparse
import hashlib
import random
import re
import struct
import sys
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
# 已移出随包目录的派生 tsv 落位（SLIMGATE 口径）：刷新链重跑也只写 held，不回写 assets。
HELD = ROOT / "archive" / "assets-held-20261215"
BIN_PATH = ASSETS / "en_dict.bin"
OUT_TSV = HELD / "dict" / "en_dict.tsv"

ID_PREFIX = "en:"
HEADER = "# id\tword\tphonetic\tpos\tgloss_zh\tgloss_en\tfreq\tsource\tconfidence"

# 释义开头的词性缩写串：白名单内的词性缩写，可无空格相连（vt.vi.）或逗号/斜杠
# 分隔（v.n., vi.）。白名单外的「缩写」（如 C.G.S / HIMEM.SYS / U.N. / St.）
# 是释义原文的一部分，留在 gloss 里不搬进 pos；方括号域标签（[医]/[人名]…）与
# 尖括号标签（<美>…）同理。
POS_TOKENS = {
    "n", "v", "vt", "vi", "a", "adj", "adv", "ad", "abbr", "prep", "conj",
    "pron", "pn", "num", "int", "interj", "pl", "na", "un", "pref", "suff",
    "suf", "comb", "aux", "art", "pp", "phr", "ind", "quant", "pren", "adl",
    "col", "ing", "vbl", "tim", "pla",
}
POS_TOKEN_ALT = "|".join(sorted(POS_TOKENS, key=len, reverse=True))
POS_RE = re.compile(
    rf"^((?:{POS_TOKEN_ALT})\.)(?:\s*[,/]?\s*(?:{POS_TOKEN_ALT})\.)*",
    re.IGNORECASE)
# CJK 表意文字（含扩展区）：释义含 CJK 归 gloss_zh，纯 ASCII/符号归 gloss_en。
CJK_RE = re.compile(r"[㐀-䶿一-鿿豈-﫿𠀀-𪛖𪜀-𫜿𫝀-𬯀𰀀-𱅒]")

CONF_HIGH = "high"      # 音标 + 释义都在
CONF_MEDIUM = "medium"  # 缺其一
CONF_LOW = "low"        # 仅词形（音标、释义皆空）


def _sha256_12(blob: bytes) -> str:
    return hashlib.sha256(blob).hexdigest()[:12]


def decode_ldic(blob: bytes, name: str) -> dict:
    """解 LDIC 头 + 索引 + 数据区；返回头元信息与 [(off, key, rest_parts, raw)]。"""
    if len(blob) < 16:
        raise ValueError(f"{name}: 不足 16 字节")
    if blob[:4] != b"LDIC":
        raise ValueError(f"{name}: 魔数不是 LDIC（{blob[:4]!r}）")
    count, idx_off, data_off = struct.unpack(">iii", blob[4:16])
    # 与 CompactDict.kt:99 同一组不变量
    if count <= 0 or idx_off <= 0 or data_off <= idx_off:
        raise ValueError(f"{name}: 头字段非法 count={count} idxOff={idx_off} dataOff={data_off}")
    if 16 + count * 4 != data_off:
        raise ValueError(f"{name}: 索引区尾 {16 + count * 4} ≠ dataOff {data_off}")
    records = []
    for i in range(count):
        rel = struct.unpack(">i", blob[idx_off + i * 4: idx_off + i * 4 + 4])[0]
        off = data_off + rel
        end = blob.find(b"\n", off)
        if end < 0:
            end = len(blob)
        raw = blob[off:end]
        rec = raw.decode("utf-8", "strict")  # 非 UTF-8 直接报错，不 replace 蒙混
        key, _, rest = rec.partition("\t")
        records.append({"off": off, "key": key, "parts": rest.split("\t"), "raw": raw})
    return {"name": name, "count": count, "idx_off": idx_off,
            "data_off": data_off, "records": records, "blob": blob}


def split_pos(gloss: str) -> tuple[str, str]:
    """剥开头词性缩写串；返回 (pos, 剩余释义)。剥不动则 pos 空、释义原样。"""
    if not gloss:
        return "", ""
    m = POS_RE.match(gloss)
    if not m:
        return "", gloss
    pos = m.group(0).strip().rstrip(",/").strip().lower()
    rest = gloss[m.end():].lstrip(" ,/")
    return pos, rest


def classify(phonetic: str, gloss: str) -> str:
    has_ph = bool(phonetic.strip())
    has_gl = bool(gloss.strip())
    if has_ph and has_gl:
        return CONF_HIGH
    if has_ph or has_gl:
        return CONF_MEDIUM
    return CONF_LOW


def build_rows(data: dict, source_tag: str) -> tuple[list[list[str]], dict]:
    """解码记录 → TSV 行；同时汇总逐字段填充统计。"""
    rows: list[list[str]] = []
    stats = Counter()
    for i, r in enumerate(data["records"], start=1):
        parts = r["parts"]
        phonetic = parts[0] if parts else ""
        translation = parts[1] if len(parts) >= 2 else ""
        # bin 自带的 source / confidence 只作回源参考；落表 confidence 按本单
        # 字段完整度重分档，source 统一锚到 bin 本体 sha256。
        _legacy_source = parts[2] if len(parts) >= 3 else ""
        _legacy_conf = parts[3] if len(parts) >= 4 else ""

        pos, gloss_body = split_pos(translation)
        if gloss_body:
            if CJK_RE.search(gloss_body):
                gloss_zh, gloss_en = gloss_body, ""
            else:
                gloss_zh, gloss_en = "", gloss_body
        else:
            gloss_zh, gloss_en = "", ""
        gloss = gloss_zh or gloss_en
        confidence = classify(phonetic, gloss)

        rows.append([
            f"{ID_PREFIX}{i:07d}", r["key"], phonetic, pos,
            gloss_zh, gloss_en, "", source_tag, confidence,
        ])

        stats["total"] += 1
        stats["phonetic"] += bool(phonetic.strip())
        stats["pos"] += bool(pos.strip())
        stats["gloss_zh"] += bool(gloss_zh.strip())
        stats["gloss_en"] += bool(gloss_en.strip())
        stats["gloss_any"] += bool(gloss.strip())
        stats["freq"] += 0  # bin 无词频字段，恒空
        stats[f"conf_{confidence}"] += 1
    return rows, dict(stats)


def render(rows: list[list[str]]) -> str:
    return HEADER + "\n" + "\n".join("\t".join(row) for row in rows) + "\n"


def self_check(data: dict, rows: list[list[str]], source_tag: str) -> list[str]:
    """偏移回查 + 千分之一抽样核对；返回失败清单（空 = 全过）。"""
    errors: list[str] = []
    blob = data["blob"]
    recs = data["records"]

    # 1) 全量偏移回查：切片必须以 ``word\t`` 开头，且 rest 与表内字段对牢。
    for r, row in zip(recs, rows):
        line = blob[r["off"]:blob.find(b"\n", r["off"])]
        raw = line.decode("utf-8", "strict")
        key, _, rest = raw.partition("\t")
        if row[1] != key:
            errors.append(f"偏移回查键错位: {row[0]} off={r['off']}")
            break
        parts = rest.split("\t")
        ph = parts[0] if parts else ""
        tr = parts[1] if len(parts) >= 2 else ""
        if row[2] != ph:
            errors.append(f"音标错位: {row[0]}")
            break
        # 释义回查：表内 gloss_zh/gloss_en 拼回后必须是原释义去词性前缀后的子串等价
        _, gloss_body = split_pos(tr)
        if (row[4] or row[5]) != gloss_body:
            errors.append(f"释义错位: {row[0]} off={r['off']}")
            break
        if row[7] != source_tag:
            errors.append(f"source 锚点漂移: {row[0]}")
            break

    # 2) 抽样：总条目数千分之一（不少于 50），头/中/尾三段按比例分层。
    n = len(rows)
    sample_n = max(50, n // 1000)
    rng = random.Random(20261202)
    third = n // 3
    picks = (
        rng.sample(range(0, third), sample_n // 3)
        + rng.sample(range(third, 2 * third), sample_n // 3)
        + rng.sample(range(2 * third, n), sample_n - 2 * (sample_n // 3))
    )
    for idx in picks:
        r, row = recs[idx], rows[idx]
        raw = blob[r["off"]:blob.find(b"\n", r["off"])].decode("utf-8", "strict")
        key, _, rest = raw.partition("\t")
        if row[1] != key:
            errors.append(f"抽样键不符: {row[0]}")
        parts = rest.split("\t")
        if row[2] != (parts[0] if parts else ""):
            errors.append(f"抽样音标不符: {row[0]}")
        _, gb = split_pos(parts[1] if len(parts) >= 2 else "")
        if (row[4] or row[5]) != gb:
            errors.append(f"抽样释义不符: {row[0]}")
        if len(row) != 9:
            errors.append(f"抽样列数错位: {row[0]} 列数={len(row)}")

    # 3) 10 条原始字节段对照：直接按字节切片核对词形字节与音标槽位。
    byte_picks = [0, n // 10, n // 4, n // 3, n // 2, 2 * n // 3,
                  3 * n // 4, 9 * n // 10, n - 2, n - 1]
    for idx in byte_picks:
        r, row = recs[idx], rows[idx]
        line = blob[r["off"]:blob.find(b"\n", r["off"])]
        raw = line.decode("utf-8", "strict")
        key, _, rest = raw.partition("\t")
        if row[1].encode("utf-8") != key.encode("utf-8"):
            errors.append(f"字节段对照失败: {row[0]} off={r['off']}")
        parts = rest.split("\t")
        if row[2] != (parts[0] if parts else ""):
            errors.append(f"字节段音标不符: {row[0]}")
    return errors


def main() -> int:
    ap = argparse.ArgumentParser(description="en_dict.bin 解码落地 en_dict.tsv")
    ap.add_argument("--check", action="store_true", help="重算比对 + 偏移回查 + 抽样自检")
    args = ap.parse_args()

    blob = BIN_PATH.read_bytes()
    source_tag = f"en_dict.bin@{_sha256_12(blob)}"
    data = decode_ldic(blob, BIN_PATH.name)
    rows, stats = build_rows(data, source_tag)
    text = render(rows)
    new_blob = text.encode("utf-8")

    OUT_TSV.parent.mkdir(parents=True, exist_ok=True)

    if args.check:
        errors = self_check(data, rows, source_tag)
        if OUT_TSV.exists():
            old = OUT_TSV.read_bytes()
            if old != new_blob:
                errors.append("产物与重算逐字节不一致（幂等失败）")
        else:
            errors.append("缺产物 en_dict.tsv")
        if errors:
            for e in errors[:20]:
                print("EN-DICT-CHECK-FAIL:", e, file=sys.stderr)
            return 1
        sha = hashlib.sha256(new_blob).hexdigest()
        print(f"EN-DICT-CHECK: OK（条目 {stats['total']} / 抽样 {max(50, stats['total'] // 1000)} "
              f"/ 回源全通过 / 幂等一致 / sha256 {sha[:16]}…）")
        return 0

    OUT_TSV.write_bytes(new_blob)
    sha = hashlib.sha256(new_blob).hexdigest()
    print(f"EN-DICT: 落表 {stats['total']} 条 → {OUT_TSV.relative_to(ROOT)} "
          f"（sha256 {sha[:16]}…）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
