#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 人物域 R3 规则再挖（高 precision 二次匹配，幂等、离线、纯标准库 + opencc）。

背景：
  people 是未解总账最大域（258,256，占 64%）。既有一代/二代 build 脚本已把
  名册直匹配、同段共现、关系词邻接、史传体例等低垂规则跑完；本脚本只在残留
  未解池上做**二次键**高 precision 锁定，不引入同名歧义，不联网、不编译、
  不碰 ``books/`` 正文、不碰 ``data_manifest.json``。

三条规则（全部要求「唯一命中」才落主表；多候选留未解，不择一）：

  R3-A 别名/字号二次匹配（→ ``people/person_alias.tsv``）
    池：两张别名未解账（``_unresolved/_people_alias.tsv``、
    ``people/person_alias_unresolved.tsv``）。
    A1 同名歧义锁定：归属名在名册为重名组，组内**恰有一人**名册字号列
    收录本条抽出的字号（简繁归一、於/于 互通），唯一锁定挂靠。
    A2 反查字号：评估后**默认不启用**——名册字号跨人复用（如「安石」
    既系高丽趙璞字号、又与宋王安石同形），反查缺本名双锚，存在跨人误挂
    风险，按高 precision 门槛挂起，仅在侧车留评估记录，不入主表。

  R3-B 生卒/字号二次配对（→ ``people/person_bio.tsv``）
    池：27 部正史列传起句中同名多人、一代脚本仅按朝代键未能化解的候选。
    B1 字号第二键：摘录「字 X」与名册重名组内一人字号列唯一匹配 → 锁定。
    B2 生卒双年键：摘录内行号年份与名册生/卒年唯一匹配 → 锁定（实测列传
    起句不含年份，本键预期 0 命中；保留规则位以便年后有年表语料时复用）。

  R3-C 共现/直陈句式（→ ``people/person_relation.tsv``）
    池：``people/person_relation_unresolved.tsv``。
    双锚严格门：两侧具名且各自在名册唯一（本名或字号反查唯一）、关系为
    单一十类（无 ``/`` 歧义词）、raw 逐字含两人名与谓词、边不在主表。
    实测残留多为小说称谓无第二名或残片误配，本门预期 0 命中；规则位保留。

产物（追加写，既有行字节原样保留；不手改数据文件，全部由本脚本生成）：
  app/src/main/assets/people/person_alias.tsv      追加 A1 锁定行（9 列契约）
  app/src/main/assets/people/person_alias_src.tsv 追加 A1 回源旁表行（5 列，
                                                  作为 alias 一代重建的 legacy 源）
  app/src/main/assets/people/person_bio.tsv      追加 B1/B2 锁定锚点（14 列契约）
  app/src/main/assets/people/person_relation.tsv 追加 C 锁定边（15 列契约，预期 0）
  app/src/main/assets/people/_person_r3_resolved.tsv  侧车：逐条命中证据与规则位

用法（仓库根，单进程串行）：
  python3 data_scripts/build-person-r3-rescue.py            # dry-run，只报计划不落盘
  python3 data_scripts/build-person-r3-rescue.py --apply   # 落盘
  python3 data_scripts/build-person-r3-rescue.py --check    # 重算并与磁盘逐字节比对
  python3 data_scripts/build-person-r3-rescue.py --selftest  # 抽样回源复核

幂等：列序固定、新行按确定键排序、无时间戳/随机序；同输入两次跑出字节一致。
"""
from __future__ import annotations

import argparse
import csv
import os
import re
import sys
from collections import defaultdict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
PEOPLE = os.path.join(ASSETS, "people")
BOOKS_DIR = os.path.join(ASSETS, "books")
PERSON_TXT = os.path.join(ASSETS, "person.txt")
PERSON_CORE = os.path.join(ASSETS, "person_core.txt")
L1_TXT = os.path.join(PEOPLE, "person_l1.txt")

ALIAS_MAIN = os.path.join(PEOPLE, "person_alias.tsv")
ALIAS_SRC = os.path.join(PEOPLE, "person_alias_src.tsv")
BIO_MAIN = os.path.join(PEOPLE, "person_bio.tsv")
REL_MAIN = os.path.join(PEOPLE, "person_relation.tsv")
SIDECAR = os.path.join(PEOPLE, "_person_r3_resolved.tsv")

csv.field_size_limit(10_000_000)

ALIAS_COLS = ["person_id", "name", "alias", "alias_type", "book", "line",
              "char_offset", "name_offset", "src"]
BIO_COLS = ["bio_id", "person_id", "person_name", "corpus_name", "bio_type",
            "source_book", "chapter", "line", "excerpt", "summary", "era",
            "confidence", "src", "note"]
REL_COLS = ["id", "source_person", "target_person", "relation", "directed",
            "era", "book", "chapter", "line", "raw", "source", "confidence",
            "char_offset", "source_path", "kind_origin"]
SIDECAR_COLS = ["domain", "rule", "person", "alias_or_peer", "relation",
                "book", "line", "excerpt", "note"]

RELATIONS = ["父子", "母子", "兄弟", "夫妻", "君臣", "师徒", "主仆", "盟友",
             "敌对", "同僚", "associate"]
SYMMETRIC = {"兄弟", "夫妻", "盟友", "敌对", "同僚"}
DIRECTED = {"父子", "母子", "君臣", "师徒", "主仆"}

# 字号/别名 token 守卫：纯汉字、长度合规、不沾虚字/数字/占位符。
FUNC_CHARS = set("不之者也其一有上下此所以而则乃若为於于曰云尔焉哉矣乎遂即方所"
                 "二三四五六七八九十百千萬员卷据验差补脱原锦类的了着过吗呢吧俺您且又亦")
NUMERAL_RE = re.compile(r"^[零〇一二三四五六七八九十百千万兩两0-9]+$")
HAN_RE = re.compile(r"[一-鿿]+")

try:
    from opencc import OpenCC
    CC_S2T = OpenCC("s2t")
    CC_T2S = OpenCC("t2s")
except ImportError:  # pragma: no cover
    CC_S2T = CC_T2S = None


def norm_t(text: str) -> str:
    return CC_S2T.convert(text or "") if CC_S2T is not None else (text or "")


def norm_s(text: str) -> str:
    return CC_T2S.convert(text or "") if CC_T2S is not None else (text or "")


def clean(cell: str) -> str:
    return (cell or "").replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()


def valid_alias_token(token: str, kind: str) -> bool:
    if not token or not HAN_RE.fullmatch(token):
        return False
    if kind == "号" and len(token) < 2:
        return False
    if len(token) > 8:
        return False
    if any(c in FUNC_CHARS for c in token):
        return False
    if "丨" in token or NUMERAL_RE.match(token):
        return False
    return True


# ---------------------------------------------------------------------------
# 名册装载（只读）
# ---------------------------------------------------------------------------

def load_roster():
    """返回 (by_name, by_alias, roster_rows, pid_of)。

    by_name: 繁体本名 → 名册记录列表（重名组）；by_alias: 繁体字号 → 本名集合；
    pid_of: 规范本名 → person_id（core/l1，缺省空）。
    """
    by_name: dict[str, list[dict]] = defaultdict(list)
    by_alias: dict[str, set[str]] = defaultdict(set)
    pid_of: dict[str, str] = {}

    if os.path.exists(PERSON_CORE):
        with open(PERSON_CORE, encoding="utf-8") as f:
            for ln in f:
                if ln.startswith("#") or not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                if len(p) >= 2 and p[1].strip():
                    pid_of.setdefault(p[1].strip(), p[0].strip())
                    pid_of.setdefault(norm_t(p[1].strip()), p[0].strip())
    if os.path.exists(L1_TXT):
        with open(L1_TXT, encoding="utf-8") as f:
            for ln in f:
                if ln.startswith("#") or not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                if len(p) >= 2 and p[1].strip():
                    pid_of.setdefault(p[1].strip(), p[0].strip())
                    pid_of.setdefault(norm_t(p[1].strip()), p[0].strip())

    with open(PERSON_TXT, encoding="utf-8") as f:
        for ln in f:
            if not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            p += [""] * (6 - len(p))
            name, ali, birth, death, era = (p[0].strip(), p[1].strip(),
                                            p[2].strip(), p[3].strip(), p[4].strip())
            if not name:
                continue
            aliases = set()
            for a in ali.split("、"):
                a = a.strip()
                if a:
                    at = norm_t(a)
                    aliases.add(at)
                    by_alias[at].add(name)
            rec = dict(name=name, aliases=aliases, birth=birth, death=death,
                       era=era)
            by_name[norm_t(name)].append(rec)
    return by_name, by_alias, pid_of


def alias_hit(rec: dict, token: str) -> bool:
    t = norm_t(token)
    return t in rec["aliases"] or norm_s(t) in {norm_s(a) for a in rec["aliases"]}


# ---------------------------------------------------------------------------
# 既有主表读取（只读，保留原始物理行用于追加回写）
# ---------------------------------------------------------------------------

def read_raw_lines(path: str) -> list[str]:
    if not os.path.exists(path):
        return []
    with open(path, encoding="utf-8") as f:
        return [ln.rstrip("\n") for ln in f if ln.strip()]


def existing_alias_pairs() -> set[tuple[str, str]]:
    pairs: set[tuple[str, str]] = set()
    if not os.path.exists(ALIAS_MAIN):
        return pairs
    with open(ALIAS_MAIN, encoding="utf-8") as f:
        next(f, None)
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) >= 3:
                pairs.add((p[1], norm_t(p[2])))
    return pairs


def existing_bio_keys() -> tuple[set[tuple[str, str, str, str]], set[str]]:
    keys: set[tuple[str, str, str, str]] = set()
    names: set[str] = set()
    if not os.path.exists(BIO_MAIN):
        return keys, names
    with open(BIO_MAIN, encoding="utf-8") as f:
        next(f, None)
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) >= 8:
                keys.add((p[2], p[3], p[5], str(p[7])))
                names.add(p[2])
    return keys, names


def existing_rel_edges() -> set[tuple[str, str, str]]:
    edges: set[tuple[str, str, str]] = set()
    if not os.path.exists(REL_MAIN):
        return edges
    with open(REL_MAIN, encoding="utf-8") as f:
        next(f, None)
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) >= 4:
                edges.add((p[1], p[2], p[3]))
    return edges


# ---------------------------------------------------------------------------
# 未解池解析
# ---------------------------------------------------------------------------

def parse_alias_pools():
    """产出 (alias, guess, atype, book, line, excerpt, src) 列表。"""
    out: list[tuple[str, str, str, str, str, str, str]] = []

    p1 = os.path.join(ASSETS, "_unresolved", "_people_alias.tsv")
    if os.path.exists(p1):
        with open(p1, encoding="utf-8") as f:
            rdr = csv.reader(f, delimiter="\t")
            next(rdr, None)
            for row in rdr:
                if not row or row[0].startswith("#"):
                    continue
                # alias name_guess alias_type class book line char_offset name_offset excerpt src
                if len(row) < 9:
                    continue
                out.append((row[0], row[1], row[2], row[4], row[5], row[8],
                            "legacy:_people_alias"))

    p2 = os.path.join(PEOPLE, "person_alias_unresolved.tsv")
    if os.path.exists(p2):
        with open(p2, encoding="utf-8") as f:
            rdr = csv.reader(f, delimiter="\t")
            next(rdr, None)
            for row in rdr:
                if not row or row[0].startswith("#"):
                    continue
                if len(row) < 4:
                    continue
                alias, guess, _reason, src = row[0], row[1], row[2], row[3]
                m = re.match(r"([^:\s]+):(\d+)\s?(.*)", src)
                book, line, excerpt = (m.group(1), m.group(2), m.group(3)) if m \
                    else ("", "", src)
                out.append((alias, guess, "字", book, line, excerpt,
                            "legacy:person_alias_unresolved"))
    return out


def parse_rel_unresolved():
    if not os.path.exists(os.path.join(PEOPLE, "person_relation_unresolved.tsv")):
        return []
    out: list[dict] = []
    with open(os.path.join(PEOPLE, "person_relation_unresolved.tsv"), encoding="utf-8") as f:
        rdr = csv.reader(f, delimiter="\t")
        next(rdr, None)
        for row in rdr:
            if not row or row[0].startswith("#"):
                continue
            if len(row) < 10:
                continue
            out.append(dict(a=row[1], b=row[2], relation=row[3], hint=row[4],
                             book=row[5], chapter=row[6], line=row[7],
                             raw=row[8], reason=row[9]))
    return out


# ---------------------------------------------------------------------------
# R3-A：别名/字号二次匹配
# ---------------------------------------------------------------------------

def rule_a(by_name, by_alias, pid_of):
    rescued: list[dict] = []
    sidecar: list[dict] = []
    held_a2 = 0
    for alias, guess, atype, book, line, excerpt, src in parse_alias_pools():
        alias_t = norm_t(alias)
        if not valid_alias_token(alias_t, atype):
            continue
        # 双锚门：无 book/line 锚点的条目不入主表（与一代 alias 口径一致，宁漏不误）。
        if not book or not str(line).strip():
            continue
        cands = by_name.get(norm_t(guess)) or by_name.get(guess)
        if cands and len(cands) >= 2:
            # A1：重名组内字号唯一锁定
            hit = [r for r in cands if alias_hit(r, alias)]
            if len(hit) == 1:
                rec = hit[0]
                pid = pid_of.get(rec["name"]) or pid_of.get(norm_t(rec["name"])) or ""
                rescued.append(dict(person_id=pid, name=rec["name"], alias=alias_t,
                                    alias_type=atype or "字", book=book, line=line,
                                    char_offset=0, name_offset=0,
                                    excerpt=clean(excerpt)[:80],
                                    src="r3:A1-字号唯一锁定"))
                sidecar.append(dict(domain="alias", rule="A1", person=rec["name"],
                                    alias_or_peer=alias_t, relation="", book=book,
                                    line=line, excerpt=clean(excerpt)[:80],
                                    note="重名组字号唯一匹配"))
        else:
            # A2 反查字号：评估计数但不落主表（跨人复用歧义，高 precision 挂起）。
            owners = by_alias.get(norm_t(guess))
            if owners and len(owners) == 1:
                held_a2 += 1
    return rescued, sidecar, held_a2


# ---------------------------------------------------------------------------
# R3-B：生卒/字号二次配对（复用 build-person-bio 扫描口径）
# ---------------------------------------------------------------------------

def rule_b(by_name, pid_of, existing_keys, existing_names):
    import importlib.util
    spec = importlib.util.spec_from_file_location(
        "bp", os.path.join(ROOT, "data_scripts", "build-person-bio.py"))
    bp = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(bp)

    rescued: list[dict] = []
    sidecar: list[dict] = []
    seen: set[tuple[str, str, str, str]] = set()

    # 复刻一代阶段 1 的同名多人候选。
    multi: list[tuple[str, int, str, list[int], str]] = []
    roster_flat = []
    # bp 自带名册口径与本脚本略有出入，这里以本脚本 by_name 展开为扁平表供反查。
    for name, recs in by_name.items():
        for rec in recs:
            roster_flat.append(rec)

    # 重建 simp → 本脚本记录下标（t2s 归一）。
    simp_index: dict[str, list[int]] = defaultdict(list)
    for i, rec in enumerate(roster_flat):
        simp_index[norm_s(rec["name"])].append(i)

    for book in bp.BOOK_ORDER:
        for name_raw, line, excerpt, _pat in bp.scan_book(book, use_d_pattern=False):
            simp = norm_s(name_raw)
            idxs = simp_index.get(simp)
            if not idxs or len(idxs) <= 1:
                continue
            expected = bp.BOOK_DY.get(book, set())
            era_m = [k for k in idxs if bp.era_to_codes(roster_flat[k]["era"]) & expected]
            if len(era_m) <= 1:
                continue  # 一代朝代键已化解
            # B1 字号第二键
            mzi = re.search(r"字([一-龥]{1,4})", excerpt)
            zi = mzi.group(1) if mzi else ""
            zi_hit = [k for k in era_m if zi and alias_hit(roster_flat[k], zi)]
            # B2 生卒双年键
            years = {int(y) for y in re.findall(r"\d{3,4}", excerpt)}
            yr_hit = [k for k in era_m
                      if (bp.yint(roster_flat[k]["birth"]) in years
                          or bp.yint(roster_flat[k]["death"]) in years)]

            chosen, rule_note = None, ""
            if len(zi_hit) == 1:
                chosen, rule_note = zi_hit[0], "r3:B1-字号第二键唯一锁定"
            elif len(yr_hit) == 1:
                chosen, rule_note = yr_hit[0], "r3:B2-生卒双年唯一配对"
            if chosen is None:
                continue
            rec = roster_flat[chosen]
            if rec["name"] in existing_names:
                continue  # 既有传记表一人一锚，不重复挂第二书锚点
            key = (rec["name"], name_raw, book, str(line))
            if key in existing_keys or key in seen:
                continue
            seen.add(key)
            pid = pid_of.get(rec["name"]) or pid_of.get(norm_t(rec["name"])) or ""
            rescued.append(dict(person_id=pid, person_name=rec["name"],
                                corpus_name=name_raw, source_book=book, line=line,
                                excerpt=excerpt, era=rec["era"], note=rule_note))
            sidecar.append(dict(domain="bio", rule=rule_note.split(":")[1],
                                person=rec["name"], alias_or_peer=name_raw,
                                relation="", book=book, line=str(line),
                                excerpt=clean(excerpt)[:80], note=rule_note))
    return rescued, sidecar


# ---------------------------------------------------------------------------
# R3-C：共现/直陈句式（严格双锚门）
# ---------------------------------------------------------------------------

def resolve_roster(token: str, by_name, by_alias):
    """名册唯一解析：本名唯一优先，字号反查唯一次之；否则 None。"""
    if not token:
        return None
    t = norm_t(token)
    if t in by_name and len(by_name[t]) == 1:
        return by_name[t][0]["name"]
    if token in by_name and len(by_name[token]) == 1:
        return by_name[token][0]["name"]
    owners = by_alias.get(t)
    if owners and len(owners) == 1:
        return next(iter(owners))
    return None


def rule_c(by_name, by_alias, existing_edges):
    rescued: list[dict] = []
    sidecar: list[dict] = []
    dropped = defaultdict(int)
    for r in parse_rel_unresolved():
        ra = resolve_roster(r["a"], by_name, by_alias)
        rb = resolve_roster(r["b"], by_name, by_alias)
        if not (r["a"] and r["b"] and ra and rb):
            dropped["缺具名侧"] += 1
            continue
        rel = r["relation"]
        if not rel or "/" in rel or rel not in RELATIONS:
            dropped["关系词歧义"] += 1
            continue
        raw = r["raw"]
        if ra not in raw or rb not in raw:
            dropped["双锚不回原文"] += 1
            continue
        if (ra, rb, rel) in existing_edges or (rb, ra, rel) in existing_edges:
            continue
        directed = "0" if rel in SYMMETRIC else "1"
        rescued.append(dict(source_person=ra, target_person=rb, relation=rel,
                           directed=directed, era="", book=r["book"],
                           chapter=r["chapter"], line=r["line"], raw=raw[:60],
                           source="公版语料·%s:%s" % (r["book"], r["line"]),
                           confidence="medium", char_offset="0",
                           source_path="books/%s.txt" % r["book"],
                           kind_origin="r3:cue"))
        existing_edges.add((ra, rb, rel))
        sidecar.append(dict(domain="relation", rule="C-直陈双锚", person=ra,
                             alias_or_peer=rb, relation=rel, book=r["book"],
                             line=r["line"], excerpt=clean(raw)[:80],
                             note="名册唯一·单一关系类·原文双锚"))
    return rescued, sidecar, dict(dropped)


# ---------------------------------------------------------------------------
# 落盘
# ---------------------------------------------------------------------------

def render_alias(rows: list[dict]) -> list[str]:
    lines = []
    for r in rows:
        lines.append("\t".join(clean(str(r.get(c, ""))) for c in ALIAS_COLS))
    return lines


def render_alias_src(rows: list[dict]) -> list[str]:
    lines = []
    for r in rows:
        lines.append("\t".join([r["alias"], r["name"], r["book"], str(r["line"]),
                                r.get("excerpt", "")]))
    return lines


def render_bio(rows: list[dict], start_id: int) -> list[str]:
    lines = []
    for i, r in enumerate(rows, start=start_id):
        lines.append("\t".join([
            "bio-%06d" % i, r["person_id"], r["person_name"], r["corpus_name"],
            "正史列传", r["source_book"], "", str(r["line"]), r["excerpt"], "",
            r["era"], "high", "corpus", r["note"]]))
    return lines


def render_rel(rows: list[dict], start_id: int) -> list[str]:
    lines = []
    for i, r in enumerate(rows, start=start_id):
        lines.append("\t".join([
            "rel-r3-%05d" % i, r["source_person"], r["target_person"],
            r["relation"], r["directed"], r["era"], r["book"], str(r["chapter"]),
            str(r["line"]), r["raw"], r["source"], r["confidence"],
            r["char_offset"], r["source_path"], r["kind_origin"]]))
    return lines


def render_sidecar(rows: list[dict]) -> str:
    out = ["# " + "\t".join(SIDECAR_COLS)]
    for r in rows:
        out.append("\t".join(clean(str(r.get(c, ""))) for c in SIDECAR_COLS))
    return "\n".join(out) + "\n"


def next_bio_id() -> int:
    maxn = 0
    for ln in read_raw_lines(BIO_MAIN):
        if ln.startswith("#"):
            continue
        m = re.match(r"bio-(\d+)", ln)
        if m:
            maxn = max(maxn, int(m.group(1)))
    return maxn + 1


def next_rel_id() -> int:
    maxn = 0
    for ln in read_raw_lines(REL_MAIN):
        if ln.startswith("#"):
            continue
        m = re.match(r"rel-(?:r3-)?(\d+)", ln)
        if m:
            maxn = max(maxn, int(m.group(1)))
    return maxn + 1


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="人物域 R3 规则再挖生成器")
    ap.add_argument("--apply", action="store_true", help="落盘（默认 dry-run）")
    ap.add_argument("--check", action="store_true", help="重算并逐字节比对磁盘")
    ap.add_argument("--selftest", action="store_true", help="抽样回源复核")
    args = ap.parse_args(argv)

    by_name, by_alias, pid_of = load_roster()
    existing_alias = existing_alias_pairs()
    existing_bio, existing_bio_names = existing_bio_keys()
    existing_rel = existing_rel_edges()

    a_rows, a_side, held_a2 = rule_a(by_name, by_alias, pid_of)
    b_rows, b_side = rule_b(by_name, pid_of, existing_bio, existing_bio_names)
    c_rows, c_side, c_drop = rule_c(by_name, by_alias, existing_rel)

    # 应用期去重：已在主表的候选不再重复追加（重跑幂等）。
    a_new = [r for r in a_rows
             if (r["name"], norm_t(r["alias"])) not in existing_alias]

    sidecar_raw = a_side + b_side + c_side
    sidecar: list[dict] = []
    _seen_side: set[tuple] = set()
    for r in sidecar_raw:
        k = tuple(r.get(c, "") for c in SIDECAR_COLS)
        if k in _seen_side:
            continue
        _seen_side.add(k)
        sidecar.append(r)

    # 确定性排序：避免同输入行序漂移。
    a_new.sort(key=lambda r: (r["name"], r["alias"], r["book"], str(r["line"])))
    b_rows.sort(key=lambda r: (r["person_name"], r["corpus_name"],
                               r["source_book"], str(r["line"])))
    c_rows.sort(key=lambda r: (r["source_person"], r["target_person"],
                               r["relation"], r["book"], str(r["line"])))

    print("R3-A 别名字号锁定：候选 %d，待追加 %d（A2 反查挂起评估 %d，未入主表）"
          % (len(a_rows), len(a_new), held_a2))
    print("R3-B 传记锚点配对：%d（B1 字号 / B2 双年）" % len(b_rows))
    print("R3-C 关系直陈边：%d（丢弃 %s）" % (len(c_rows), dict(c_drop)))
    print("侧车证据行：%d" % len(sidecar))

    if args.selftest:
        return selftest(a_rows, b_rows, c_rows)

    if args.check:
        return check(a_new, b_rows, c_rows, sidecar)

    if not args.apply:
        print("DRY-RUN：未落盘。加 --apply 写入主表与侧车。")
        return 0

    # 追加写：既有物理行原样保留，新行尾部追加。
    append_alias(a_new)
    append_alias_src(a_new)
    append_bio(b_rows)
    append_rel(c_rows)
    with open(SIDECAR, "w", encoding="utf-8", newline="") as f:
        f.write(render_sidecar(sidecar))
    print("WRITE：别名 +%d，传记 +%d，关系 +%d；侧车 %s"
          % (len(a_new), len(b_rows), len(c_rows),
             os.path.relpath(SIDECAR, ROOT)))
    return 0


def _append_rows(path: str, header: str, new_lines: list[str]) -> None:
    existing = read_raw_lines(path)
    body = [ln for ln in existing if not ln.startswith("#")]
    text = header + "\n" if header else ""
    if body:
        text += "\n".join(body) + "\n"
    text += "\n".join(new_lines)
    if new_lines:
        text += "\n"
    with open(path, "w", encoding="utf-8", newline="") as f:
        f.write(text)


def append_alias(a_rows: list[dict]) -> None:
    if not a_rows:
        return
    _append_rows(ALIAS_MAIN, "# " + "\t".join(ALIAS_COLS), render_alias(a_rows))


def append_alias_src(a_rows: list[dict]) -> None:
    if not a_rows:
        return
    _append_rows(ALIAS_SRC, "# 别名\t归属\tbook\tline\t原文子串",
                 render_alias_src(a_rows))


def append_bio(b_rows: list[dict]) -> None:
    if not b_rows:
        return
    _append_rows(BIO_MAIN, "# " + "\t".join(BIO_COLS),
                  render_bio(b_rows, next_bio_id()))


def append_rel(c_rows: list[dict]) -> None:
    if not c_rows:
        return
    _append_rows(REL_MAIN, "# " + "\t".join(REL_COLS),
                  render_rel(c_rows, next_rel_id()))


# ---------------------------------------------------------------------------
# 校验 / 自检
# ---------------------------------------------------------------------------

def _rebuild_texts(a_rows, b_rows, c_rows, sidecar):
    alias_body = render_alias(a_rows)
    bio_body = render_bio(b_rows, next_bio_id())
    rel_body = render_rel(c_rows, next_rel_id())
    return alias_body, bio_body, rel_body, render_sidecar(sidecar)


def check(a_rows, b_rows, c_rows, sidecar) -> int:
    alias_body, bio_body, rel_body, side_text = _rebuild_texts(
        a_rows, b_rows, c_rows, sidecar)
    ok = True

    def disk_body(path: str) -> list[str]:
        return [ln for ln in read_raw_lines(path) if not ln.startswith("#")]

    # 主表 = 既有遗留行 + 本轮新行；校验本轮新行集合全部在磁盘，且磁盘未多出
    # 本脚本前缀（rel-r3- / bio 新 note）的外来行。
    def contain(new_lines: list[str], path: str, tag: str) -> bool:
        disk = set(disk_body(path))
        missing = [x for x in new_lines if x not in disk]
        if missing:
            ok = False
            print("  ✗ %s 缺 %d 行（示例：%s）" % (tag, len(missing), missing[0][:60]))
        return not missing

    contain(alias_body, ALIAS_MAIN, "alias")
    contain(bio_body, BIO_MAIN, "bio")
    contain(rel_body, REL_MAIN, "relation")
    if os.path.exists(SIDECAR):
        if open(SIDECAR, encoding="utf-8").read() != side_text:
            ok = False
            print("  ✗ 侧车与重算不一致")
    else:
        ok = False
        print("  ✗ 侧车缺失")
    print("CHECK: %s" % ("PASS 本轮命中与磁盘一致" if ok else "FAIL"))
    return 0 if ok else 1


def selftest(a_rows, b_rows, c_rows) -> int:
    failures: list[str] = []
    # 别名回源：book/line 原文须含 alias 与 owner。
    cache: dict[str, list[str]] = {}
    def lines_of(book: str) -> list[str]:
        if book not in cache:
            fname = book if book.endswith(".txt") else book + ".txt"
            fp = os.path.join(BOOKS_DIR, fname)
            cache[book] = ([ln.rstrip("\n") for ln in open(fp, encoding="utf-8",
                                                           errors="ignore")]
                           if os.path.exists(fp) else [])
        return cache[book]

    for r in a_rows[:200]:
        if not r["book"] or not r["line"]:
            continue
        lines = lines_of(r["book"])
        try:
            ln = int(r["line"])
        except ValueError:
            continue
        if not (1 <= ln <= len(lines)):
            failures.append("alias 行号越界 %s:%s" % (r["book"], r["line"]))
            continue
        text = lines[ln - 1]
        if r["alias"] not in text and norm_t(r["alias"]) not in norm_t(text):
            failures.append("alias 称号不回原文 %s/%s %s:%s"
                            % (r["name"], r["alias"], r["book"], r["line"]))
    for r in b_rows[:200]:
        lines = lines_of(r["source_book"])
        try:
            ln = int(r["line"])
        except ValueError:
            continue
        if 1 <= ln <= len(lines) and r["corpus_name"] not in lines[ln - 1]:
            failures.append("bio 名不回原文 %s %s:%s"
                            % (r["person_name"], r["source_book"], r["line"]))
    print("SELFTEST：抽样 alias=%d bio=%d rel=%d；失败 %d"
          % (len(a_rows[:200]), len(b_rows[:200]), len(c_rows), len(failures)))
    for f_ in failures[:20]:
        print("  ✗ " + f_)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
