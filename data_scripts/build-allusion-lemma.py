#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 典故 ↔ 词库双向交叉表（D-11 后半）。

为什么是这段
  总册 §11 B4：把 ``allusion.txt`` 典故键与 ``zh_ci.bin`` 词条按键交叉，出
  「典故 → 词条」「词条 → 典故」两张双向表；exact 之外按 简繁 / 别称 / 同音 /
  前缀 四路补收，仍解不出的按三要素追加进 ``_unresolved/allusion.tsv``。

口径（只派生，不改冻结源）
  - 只读：``allusion.txt``、``zh_ci.bin``、``ci_pinyin.bin``、``char_pinyin.txt``、
    ``st.txt``、``ts.txt``、人物 / 地名 / 名物别称表；源表与 bin 本体零回写。
  - 主键沿用既有：典故 ``al:#####``（源表物理行号 1-based 补零），
    词条 ``ci:0000000``（bin 内序列 1-based 补零，偏移可回查）。
  - 匹配按序：exact → 简繁 → 别称 → 同音 → 前缀；同一对典故/词条只记先命中的
    那一类，不重复落多类型；一条典故可对多词条，按 confidence 降序保留全部候选。
  - 简繁只做单字级双向映射（st.txt 简→繁、ts.txt 繁→简），不做词组级臆测，
    不接 char-variants 的 semantic 异体（方向不可靠，硬并会把常用字映到生僻码位）。
  - 别称候选键取自 ``people/person_alias_src.tsv``、``map/ancient/ancient_alias.tsv``、
    ``entity/*`` 各表 header 里的 name/alias 列；双向都试（典故是异称查正名，
    典故是正名查异称）。
  - 同音：归一化拼音（去声调、去空格、小写）相同且字数相同；词级读音缺时按
    ``char_pinyin.txt`` 逐字拼，逐字也缺则该条不进同音桶。
  - 前缀：典故键是词条前缀或反之，长度差 ≤2；按首两字桶取候选，不做 O(n×m) 朴素
    两两比对。
  - 纯标准库、确定性幂等：排序后落盘，行内无时间戳、无随机序；台账只回写本脚本
    自有的 ``allusion-lemma-`` 段，既有遗留行原样保留。

用法（仓库根）
  python3 data_scripts/build-allusion-lemma.py            # = --update
  python3 data_scripts/build-allusion-lemma.py --update
  python3 data_scripts/build-allusion-lemma.py --check
  python3 data_scripts/build-allusion-lemma.py --selftest

产物（app/src/main/assets/lexicon/allusion/）
  allusion_lemma.tsv   典故 → 词条：allusion_id allusion lemma lemma_id
                       match_type confidence source
  lemma_allusion.tsv   词条 → 典故：lemma_id lemma allusion_id allusion
                       match_type confidence
台账：app/src/main/assets/_unresolved/allusion.tsv（仅追加本脚本段）。
"""

from __future__ import annotations

import argparse
import collections
import hashlib
import struct
import unicodedata
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"

ALLUSION_TXT = ASSETS / "allusion.txt"
ZH_CI_BIN = ASSETS / "zh_ci.bin"
CI_PINYIN_BIN = ASSETS / "ci_pinyin.bin"
CHAR_PINYIN_TXT = ASSETS / "char_pinyin.txt"
ST_TXT = ASSETS / "st.txt"
TS_TXT = ASSETS / "ts.txt"

PEOPLE_ALIAS = ASSETS / "people" / "person_alias_src.tsv"
ANCIENT_ALIAS = ASSETS / "map" / "ancient" / "ancient_alias.tsv"
ENTITY_DIR = ASSETS / "entity"

OUT_DIR = ASSETS / "lexicon" / "allusion"
FWD_TSV = OUT_DIR / "allusion_lemma.tsv"
REV_TSV = OUT_DIR / "lemma_allusion.tsv"
LEDGER = ASSETS / "_unresolved" / "allusion.tsv"

AL_ID_PREFIX = "al:"
CI_ID_PREFIX = "ci:"
LEDGER_PREFIX = "allusion-lemma-"

# match_type 固定枚举；confidence 与类型一一对应（自检据此核对一致性）。
TYPE_EXACT = "exact"
TYPE_FAN = "简繁"
TYPE_ALIAS = "别称"
TYPE_HOMO = "同音"
TYPE_PREFIX = "前缀"
MATCH_TYPES = (TYPE_EXACT, TYPE_FAN, TYPE_ALIAS, TYPE_HOMO, TYPE_PREFIX)

CONF_BY_TYPE = {
    TYPE_EXACT: "high",
    TYPE_FAN: "high",
    TYPE_ALIAS: "medium",
    TYPE_HOMO: "low",
    TYPE_PREFIX: "low",
}
CONF_RANK = {"high": 0, "medium": 1, "low": 2}

# 台账三要素口径（与 _unresolved/README.md 统一 11 列一致）。
LEDGER_COLS = ["id", "domain", "subject", "missingFields", "triedSources",
               "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
               "status", "note"]


# ---------------------------------------------------------------------------
# 基础装载
# ---------------------------------------------------------------------------

def _sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def decode_ldic(blob: bytes, name: str) -> list[dict]:
    """解 LDIC：magic LDIC | int32BE count | idxOff | dataOff；索引相对 dataOff。"""
    if len(blob) < 16 or blob[:4] != b"LDIC":
        raise ValueError(f"{name}: 魔数 / 头非法")
    count, idx_off, data_off = struct.unpack(">iii", blob[4:16])
    if count <= 0 or idx_off <= 0 or data_off <= idx_off:
        raise ValueError(f"{name}: 头字段非法 count={count}")
    records = []
    for i in range(count):
        rel = struct.unpack(">i", blob[idx_off + i * 4: idx_off + i * 4 + 4])[0]
        off = data_off + rel
        end = blob.find(b"\n", off)
        if end < 0:
            end = len(blob)
        raw = blob[off:end].decode("utf-8", "replace")
        key, _, rest = raw.partition("\t")
        records.append({"id": f"{CI_ID_PREFIX}{i + 1:07d}", "key": key,
                        "rest": rest, "off": off})
    return records


def load_allusions() -> list[dict]:
    """逐行装载 allusion.txt（五列：词条 拼音 释义 source confidence）。"""
    records: list[dict] = []
    for i, raw in enumerate(ALLUSION_TXT.read_text(encoding="utf-8").splitlines(),
                            start=1):
        if not raw.strip():
            continue
        fields = raw.split("\t")
        if len(fields) != 5:
            raise ValueError(f"allusion.txt:{i} 列数={len(fields)}（应为 5）")
        word, pinyin, _defn, _source, _conf = (f.strip() for f in fields)
        if not word:
            raise ValueError(f"allusion.txt:{i} 词条为空")
        records.append({"id": f"{AL_ID_PREFIX}{i:05d}", "line": i,
                        "word": word, "pinyin": pinyin})
    if not records:
        raise ValueError("allusion.txt 无有效条目")
    return records


def load_opencc() -> tuple[dict[str, set[str]], dict[str, set[str]]]:
    """单字级简繁映射：s2t 简→繁，t2s 繁→简；词组级规则一律不接。"""
    s2t: dict[str, set[str]] = collections.defaultdict(set)
    t2s: dict[str, set[str]] = collections.defaultdict(set)
    for line in ST_TXT.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        key, _, vals = line.partition("\t")
        for v in vals.split():
            s2t[key].add(v)
    for line in TS_TXT.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        key, _, vals = line.partition("\t")
        for v in vals.split():
            t2s[key].add(v)
    return dict(s2t), dict(t2s)


def _char_pinyin() -> dict[str, str]:
    chpy: dict[str, str] = {}
    for line in CHAR_PINYIN_TXT.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        cols = line.split("\t")
        if len(cols) >= 2 and cols[0].strip():
            chpy[cols[0].strip()] = cols[1].strip()
    return chpy


def load_aliases() -> tuple[dict[str, str], dict[str, set[str]], dict[str, str]]:
    """别称表 → (alias→canonical, canonical→{alias}, alias→源文件名)。

    entity 表按 header 名取 name / alias 列，列序随表而异；unresolved 台账不进别称层。
    """
    alias_to_canon: dict[str, str] = {}
    canon_to_alias: dict[str, set[str]] = collections.defaultdict(set)
    alias_src: dict[str, str] = {}

    def add(alias: str, canonical: str, src: str) -> None:
        alias, canonical = alias.strip(), canonical.strip()
        if not alias or not canonical or alias == canonical:
            return
        alias_to_canon.setdefault(alias, canonical)
        canon_to_alias[canonical].add(alias)
        alias_src.setdefault(alias, src)

    for line in PEOPLE_ALIAS.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        cols = line.split("\t")
        if len(cols) >= 2:
            add(cols[0], cols[1], PEOPLE_ALIAS.name)

    for line in ANCIENT_ALIAS.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        cols = line.split("\t")
        if len(cols) >= 2:
            add(cols[0], cols[1], ANCIENT_ALIAS.name)

    for ent in sorted(ENTITY_DIR.glob("*.tsv")):
        if "unresolved" in ent.name:
            continue
        lines = ent.read_text(encoding="utf-8").splitlines()
        if not lines or not lines[0].startswith("#"):
            continue
        header = lines[0].lstrip("#").strip().split("\t")
        if "alias" not in header or "name" not in header:
            continue
        ai, ni = header.index("alias"), header.index("name")
        for line in lines[1:]:
            if not line.strip():
                continue
            cols = line.split("\t")
            if len(cols) > max(ai, ni):
                add(cols[ai], cols[ni], ent.name)

    return alias_to_canon, dict(canon_to_alias), alias_src


def normalize_py(pinyin: str) -> str:
    """拼音签名：NFD 去声调符、去空白、小写；空串返空。"""
    if not pinyin:
        return ""
    n = unicodedata.normalize("NFD", pinyin)
    n = "".join(c for c in n if unicodedata.category(c) != "Mn")
    return "".join(n.split()).lower()


# ---------------------------------------------------------------------------
# 交叉装配
# ---------------------------------------------------------------------------

def build_corpus() -> dict:
    zh_records = decode_ldic(ZH_CI_BIN.read_bytes(), ZH_CI_BIN.name)
    py_records = decode_ldic(CI_PINYIN_BIN.read_bytes(), CI_PINYIN_BIN.name)
    lemma_by_key: dict[str, dict] = {r["key"]: r for r in zh_records}
    if len(lemma_by_key) != len(zh_records):
        raise ValueError("zh_ci.bin 存在重复键")

    pymap: dict[str, str] = {}
    for r in py_records:
        rest_parts = r["rest"].split("\t")
        pymap[r["key"]] = rest_parts[0] if rest_parts else ""

    chpy = _char_pinyin()
    s2t, t2s = load_opencc()
    alias_to_canon, canon_to_alias, alias_src = load_aliases()

    def word_pinyin(word: str) -> str:
        if pymap.get(word, "").strip():
            return normalize_py(pymap[word])
        parts: list[str] = []
        for ch in word:
            if ch not in chpy:
                return ""
            parts.append(normalize_py(chpy[ch]))
        return "".join(parts)

    # 同音桶：(拼音签名, 字数) → lemma 记录列表；前缀桶：首两字（单字取首字）→ 列表。
    homo_buckets: dict[tuple[str, int], list[dict]] = collections.defaultdict(list)
    prefix_buckets: dict[str, list[dict]] = collections.defaultdict(list)
    for r in zh_records:
        sig = word_pinyin(r["key"])
        if sig:
            homo_buckets[(sig, len(r["key"]))].append(r)
        head = r["key"][:2] if len(r["key"]) >= 2 else r["key"][:1]
        prefix_buckets[head].append(r)

    return {
        "allusions": load_allusions(),
        "lemma_by_key": lemma_by_key,
        "word_pinyin": word_pinyin,
        "s2t": s2t, "t2s": t2s,
        "alias_to_canon": alias_to_canon,
        "canon_to_alias": canon_to_alias,
        "alias_src": alias_src,
        "homo_buckets": homo_buckets,
        "prefix_buckets": prefix_buckets,
    }


def _transform(word: str, mp: dict[str, set[str]]) -> str:
    """单字级映射合成整词：未映射的字原样保留；变体按码位排序取首个，
    避免集合迭代顺序受哈希随机化影响而跨进程漂移（幂等前提）。"""
    out: list[str] = []
    for ch in word:
        out.append(sorted(mp[ch])[0] if ch in mp else ch)
    return "".join(out)


def cross_match(corpus: dict) -> tuple[list[dict], list[dict], list[dict]]:
    """逐典故五路匹配；返回 (forward_rows, unresolved_rows, stats)。"""
    lemma_by_key = corpus["lemma_by_key"]
    fwd: list[dict] = []
    unresolved: list[dict] = []
    type_pairs = collections.Counter()
    matched_allusions: set[str] = set()
    exact_miss = 0

    for al in corpus["allusions"]:
        word = al["word"]
        cands: dict[str, dict] = {}  # lemma_id -> row
        steps: list[str] = []

        # 1) exact：键逐字相同。
        hit = lemma_by_key.get(word)
        if hit is not None:
            cands[hit["id"]] = {"lemma_id": hit["id"], "lemma": hit["key"],
                                "type": TYPE_EXACT, "source": ZH_CI_BIN.name}
        else:
            exact_miss += 1
            steps.append("无同形词条")

        # 2) 简繁：单字级双向互转后再查键表；已成对的 lemma_id 不重复落类型。
        for mp in (corpus["s2t"], corpus["t2s"]):
            variant = _transform(word, mp)
            hit = lemma_by_key.get(variant)
            if hit is not None and hit["id"] not in cands:
                cands[hit["id"]] = {"lemma_id": hit["id"], "lemma": hit["key"],
                                     "type": TYPE_FAN, "source": "st.txt+ts.txt"}
        if not any(c["type"] == TYPE_FAN for c in cands.values()):
            steps.append("简繁后仍无")

        # 3) 别称：典故是异称查正名；典故是正名查异称。
        if word in corpus["alias_to_canon"]:
            canon = corpus["alias_to_canon"][word]
            hit = lemma_by_key.get(canon)
            if hit is not None and hit["id"] not in cands:
                cands[hit["id"]] = {"lemma_id": hit["id"], "lemma": hit["key"],
                                    "type": TYPE_ALIAS,
                                    "source": corpus["alias_src"].get(word, "alias")}
        if word in corpus["canon_to_alias"]:
            for alias in sorted(corpus["canon_to_alias"][word]):
                hit = lemma_by_key.get(alias)
                if hit is not None and hit["id"] not in cands:
                    cands[hit["id"]] = {"lemma_id": hit["id"], "lemma": hit["key"],
                                        "type": TYPE_ALIAS,
                                        "source": corpus["alias_src"].get(alias, "alias")}
        if not any(c["type"] == TYPE_ALIAS for c in cands.values()):
            steps.append("别称表无对应异称")

        # 4) 同音：签名相同、字数相同。
        al_sig = normalize_py(al["pinyin"]) or corpus["word_pinyin"](word)
        homo_steps: list[dict] = []
        if al_sig:
            for hit in corpus["homo_buckets"].get((al_sig, len(word)), []):
                if hit["key"] != word and hit["id"] not in cands:
                    homo_steps.append(hit)
        for hit in homo_steps:
            cands[hit["id"]] = {"lemma_id": hit["id"], "lemma": hit["key"],
                                "type": TYPE_HOMO, "source": CI_PINYIN_BIN.name}
        if not any(c["type"] == TYPE_HOMO for c in cands.values()):
            steps.append("同音候选为空")

        # 5) 前缀：互为前缀且长度差 ≤2；首两字桶内比对，不做全量两两扫描。
        head = word[:2] if len(word) >= 2 else word[:1]
        prefix_hits: list[dict] = []
        for hit in corpus["prefix_buckets"].get(head, []):
            L = hit["key"]
            if L == word or hit["id"] in cands:
                continue
            if abs(len(L) - len(word)) > 2:
                continue
            if L.startswith(word) or word.startswith(L):
                prefix_hits.append(hit)
        for hit in prefix_hits:
            cands[hit["id"]] = {"lemma_id": hit["id"], "lemma": hit["key"],
                                "type": TYPE_PREFIX, "source": "prefix-bucket"}
        if not any(c["type"] == TYPE_PREFIX for c in cands.values()):
            steps.append("前缀无长度差≤2候选")

        if not cands:
            unresolved.append({"al": al, "steps": steps})
            continue

        matched_allusions.add(al["id"])
        for cand in cands.values():
            cand["allusion_id"] = al["id"]
            cand["allusion"] = word
            cand["confidence"] = CONF_BY_TYPE[cand["type"]]
            type_pairs[cand["type"]] += 1
            fwd.append(cand)

    fwd.sort(key=lambda r: (r["allusion_id"], CONF_RANK[r["confidence"]],
                            r["lemma_id"]))

    stats = {
        "allusions": len(corpus["allusions"]),
        "exact_miss": exact_miss,
        "matched": len(matched_allusions),
        "unresolved": len(unresolved),
        "type_pairs": dict(type_pairs),
    }
    return fwd, unresolved, stats


# ---------------------------------------------------------------------------
# 渲染
# ---------------------------------------------------------------------------

def render_forward(rows: list[dict]) -> str:
    header = "# allusion_id\tallusion\tlemma\tlemma_id\tmatch_type\tconfidence\tsource"
    body = [header]
    for r in rows:
        body.append("\t".join([r["allusion_id"], r["allusion"], r["lemma"],
                               r["lemma_id"], r["type"], r["confidence"], r["source"]]))
    return "\n".join(body) + "\n"


def render_reverse(rows: list[dict]) -> str:
    header = "# lemma_id\tlemma\tallusion_id\tallusion\tmatch_type\tconfidence"
    rev = sorted(rows, key=lambda r: (r["lemma_id"], r["allusion_id"]))
    body = [header]
    for r in rev:
        body.append("\t".join([r["lemma_id"], r["lemma"], r["allusion_id"],
                               r["allusion"], r["type"], r["confidence"]]))
    return "\n".join(body) + "\n"


def ledger_row(al: dict, steps: list[str]) -> dict:
    reason = "；".join(steps)
    tried = ("zh_ci.bin|-|exact-miss; st.txt+ts.txt|-|variant-miss; "
             "people/person_alias_src.tsv+ancient_alias.tsv+entity-alias|-|alias-miss; "
             "ci_pinyin.bin|-|homophone-miss; prefix-bucket|-|prefix-miss")
    nxt = "外部典故语料|-|pending; 异体字逐字复核|-|pending; 别称表扩容|-|pending"
    return {
        "id": f"{LEDGER_PREFIX}{al['id']}",
        "domain": "allusion",
        "subject": al["word"],
        "missingFields": f"词库交叉未命中词条：断在{steps[-1] if steps else '五路全空'}",
        "triedSources": tried,
        "nextSources": nxt,
        "retryPolicy": "weekly: 周更重跑 build-allusion-lemma.py；异体/别称表扩容后复核",
        "attempts": "0",
        "lastAttemptUtc": "",
        "status": "NEW",
        "note": f"{al['id']}；拼音 {al['pinyin'] or '缺'}；断在哪一步：{reason}",
    }


def render_ledger(unresolved: list[dict]) -> tuple[str, list[dict]]:
    """读既有台账：保留非本脚本段原样行；本脚本段确定性重排追加。"""
    existing_lines = LEDGER.read_text(encoding="utf-8").splitlines()
    kept: list[str] = []
    for line in existing_lines:
        if line.startswith("#") or line.startswith("id\t"):
            kept.append(line)
            continue
        cols = line.split("\t")
        if cols and cols[0].startswith(LEDGER_PREFIX):
            continue  # 旧自有段回写时整体替换
        kept.append(line)

    rows = [ledger_row(u["al"], u["steps"]) for u in unresolved]
    rows.sort(key=lambda r: r["id"])
    body = list(kept)
    for r in rows:
        body.append("\t".join(r[c] for c in LEDGER_COLS))
    return "\n".join(body) + "\n", rows


# ---------------------------------------------------------------------------
# 写盘 / 校验 / 自检
# ---------------------------------------------------------------------------

def write_outputs(fwd_text: str, rev_text: str, ledger_text: str) -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    FWD_TSV.write_text(fwd_text, encoding="utf-8")
    REV_TSV.write_text(rev_text, encoding="utf-8")
    LEDGER.write_text(ledger_text, encoding="utf-8")


def _read_rows(path: Path, header_cols: int) -> list[dict]:
    out: list[dict] = []
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        cols = line.split("\t")
        out.append(dict(zip(LEDGER_COLS if header_cols == 11 else
                            ["lemma_id", "lemma", "allusion_id", "allusion",
                             "match_type", "confidence"], cols)))
    return out


def check(corpus: dict, fwd: list[dict], unresolved: list[dict]) -> int:
    """重算并与磁盘产物逐字节比对；台账只比对自有段。"""
    errors: list[str] = []
    fwd_text = render_forward(fwd)
    rev_text = render_reverse(fwd)
    ledger_text, _ = render_ledger(unresolved)

    for path, text in ((FWD_TSV, fwd_text), (REV_TSV, rev_text), (LEDGER, ledger_text)):
        if not path.exists():
            errors.append(f"缺产物: {path.name}")
            continue
        if path.read_text(encoding="utf-8") != text:
            errors.append(f"{path.name} 与重算不一致（幂等失败）")

    # 覆盖：典故数 = 匹配数 + 未解数；forward 成对可反查。
    if len({r["allusion_id"] for r in fwd}) + len(unresolved) != len(corpus["allusions"]):
        errors.append("匹配典故数 + 未解数 ≠ 典故总数")
    pair_set = {(r["allusion_id"], r["lemma_id"]) for r in fwd}
    if len(pair_set) != len(fwd):
        errors.append("forward 存在重复成对")

    if errors:
        for e in errors[:20]:
            print("CHECK-FAIL:", e, file=sys.stderr)
        return 1
    print("ALLUSION-LEMMA: OK（幂等逐字节一致）")
    return 0


def selftest(corpus: dict, fwd: list[dict], unresolved: list[dict]) -> int:
    """抽 40 条（每类 8）核对匹配关系成立 + confidence 一致；抽 10 条反向核双向一致。"""
    errors: list[str] = []
    by_type: dict[str, list[dict]] = collections.defaultdict(list)
    for r in fwd:
        by_type[r["type"]].append(r)

    lemma_by_key = corpus["lemma_by_key"]
    alias_to_canon = corpus["alias_to_canon"]
    canon_to_alias = corpus["canon_to_alias"]
    al_by_id = {a["id"]: a for a in corpus["allusions"]}

    def homo_sig_allusion(al_id: str, w: str) -> str:
        # 与匹配步骤同口径：优先源表拼音列，缺读音再逐字拼。
        rec = al_by_id.get(al_id)
        if rec and rec["pinyin"].strip():
            return normalize_py(rec["pinyin"])
        return corpus["word_pinyin"](w)

    def check_relation(r: dict) -> bool:
        w, L = r["allusion"], r["lemma"]
        if r["type"] == TYPE_EXACT:
            return w == L
        if r["type"] == TYPE_FAN:
            return (_transform(w, corpus["s2t"]) == L
                    or _transform(w, corpus["t2s"]) == L)
        if r["type"] == TYPE_ALIAS:
            return (alias_to_canon.get(w) == L or w in canon_to_alias
                    and L in canon_to_alias[w])
        if r["type"] == TYPE_HOMO:
            return (homo_sig_allusion(r["allusion_id"], w) ==
                    normalize_py(corpus["word_pinyin"](L)) and len(w) == len(L))
        if r["type"] == TYPE_PREFIX:
            return abs(len(w) - len(L)) <= 2 and (L.startswith(w) or w.startswith(L))
        return False

    sampled: list[dict] = []
    for t in MATCH_TYPES:
        bucket = by_type.get(t, [])
        if not bucket:
            errors.append(f"match_type {t} 无候选可抽样")
            continue
        stride = max(1, len(bucket) // 8)
        picked = bucket[::stride][:8]
        sampled.extend(picked)

    for r in sampled:
        if r["confidence"] != CONF_BY_TYPE[r["type"]]:
            errors.append(f"confidence 与类型不符: {r['allusion_id']}/{r['lemma_id']}")
        if not check_relation(r):
            errors.append(f"匹配关系不成立: {r['allusion']} → {r['lemma']} ({r['type']})")
        if r["lemma_id"] != lemma_by_key[r["lemma"]]["id"]:
            errors.append(f"lemma_id 漂移: {r['lemma']}")

    # 反向表 10 条：双向成对必须同时在 forward 出现。
    rev_rows = _read_rows(REV_TSV, 6) if REV_TSV.exists() else []
    if len(rev_rows) < 10:
        errors.append(f"反向表条数 {len(rev_rows)} < 10")
    else:
        pair_set = {(r["allusion_id"], r["lemma_id"]) for r in fwd}
        for r in rev_rows[::max(1, len(rev_rows) // 10)][:10]:
            if (r["allusion_id"], r["lemma_id"]) not in pair_set:
                errors.append(f"反向成对在正向表缺失: {r['allusion_id']}/{r['lemma_id']}")

    if errors:
        for e in errors[:20]:
            print("SELFTEST-FAIL:", e, file=sys.stderr)
        return 1
    print(f"SELFTEST: OK（正向抽样 {len(sampled)} / 反向抽样 10 / 未解 {len(unresolved)}）")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="典故 ↔ 词库双向交叉表生成 / 校验")
    ap.add_argument("--update", action="store_true", help="生成并刷新两表 + 台账段")
    ap.add_argument("--check", action="store_true", help="重算比对，漂移退出 1")
    ap.add_argument("--selftest", action="store_true", help="40+10 抽样核对")
    args = ap.parse_args()

    corpus = build_corpus()
    fwd, unresolved, stats = cross_match(corpus)

    if args.check:
        return check(corpus, fwd, unresolved)
    if args.selftest:
        return selftest(corpus, fwd, unresolved)

    fwd_text = render_forward(fwd)
    rev_text = render_reverse(fwd)
    ledger_text, _ = render_ledger(unresolved)
    write_outputs(fwd_text, rev_text, ledger_text)

    type_desc = "，".join(f"{t} {stats['type_pairs'].get(t, 0)}"
                          for t in MATCH_TYPES)
    print(f"ALLUSION-LEMMA: OK（典故 {stats['allusions']} / exact 未同形 {stats['exact_miss']} / "
          f"匹配典故 {stats['matched']} / 未解 {stats['unresolved']} / 成对 "
          f"{len(fwd)}；{type_desc}）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
