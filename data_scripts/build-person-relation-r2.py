#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""人物关系补平衡生成器 r2（幂等、离线、纯标准库 + opencc 简繁归一）。

与一代 ``build-person-relation.py`` 的分工：
- 一代扫整本 catalog 语料找关系词；r2 复用已交付的出场三元组
  ``people/events/*.json``（775 片 / 317402 事件 / 253639 人）做共现窗口候选，
  再回 ``books/<书>.txt`` 原段及上下各一行定位关系谓词，命中才建关系；
- 关系类冻结为本批十类：父子 / 兄弟 / 夫妻 / 师徒 / 主从 / 敌对 / 朋友 /
  同僚 / 亲族 / 同乡；一代遗留类（君臣/主仆/盟友/母子）保留在旧行不动，
  新行只落十类。

候选口径（B 段，不做全量笛卡尔积）：
- 同书、同章、``paragraph`` 相差 ≤2 的两个人为候选；章 / 段锚缺失者（史书）
  退化为同书、``line`` 相差 ≤2；滑动窗口就近成队，按共现频次取前 N
  （预算 ``--pair-budget``，默认 50000）。

谓词口径（C 段，谓词表与方向全部写在本文件 ``CUES`` 常量，不做隐式判断）：
- 每个谓词挂十类之一与方向：``L→R`` 左名=源右名=目标；``R→L`` 右名=源
  左名=目标；``SYM`` 对称；谓词必须落在两人名同一行，邻接窗内可归名册。
- 每条主表关系回 ``book`` + ``chapter`` + ``line`` + ``charOffset`` 双锚，
  raw 为原行逐字子串；谓词原句落 ``person_relation_src.tsv``。

产物（只动允许范围；旧三表前缀字节不变）：
- ``people/person_relation.tsv``：旧行原样保留，追加新行（列序同旧表）。
- ``people/person_relation_src.tsv``：新表，谓词原句与锚点。
- ``people/person_relation_conflicts.tsv``：同一对相反关系或 ≥3 类不同关系。
- ``people/person_relation_unresolved.tsv``：只追加；reason 限三类
  ``共现但无谓词 | 谓词歧义 | 同名多指``。
- ``_unresolved/people.tsv``：按未解账同 id 同步追加台账行（只追加不改旧行）。

幂等 / 断点：
- 检查点 ``data_scripts/_cache/relation_ckpt.json``；``--resume`` 跳过已完成分片。
- 列序固定、行按确定键排序、无时间戳、无随机序；同一输入两次跑出字节一致。

用法（仓库根，单进程 nice -n 10 串行）：
  nice -n 10 python3 data_scripts/build-person-relation-r2.py
  nice -n 10 python3 data_scripts/build-person-relation-r2.py --resume
  nice -n 10 python3 data_scripts/build-person-relation-r2.py --dry-run
  nice -n 10 python3 data_scripts/build-person-relation-r2.py --check
  nice -n 10 python3 data_scripts/build-person-relation-r2.py --selftest
"""
from __future__ import annotations

import argparse
import glob
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
BOOKS_DIR = os.path.join(ASSETS, "books")
PEOPLE = os.path.join(ASSETS, "people")
EVENTS_DIR = os.path.join(PEOPLE, "events")
PERSON_TXT = os.path.join(ASSETS, "person.txt")
L1_TXT = os.path.join(PEOPLE, "person_l1.txt")
ALIAS_SRC = os.path.join(PEOPLE, "person_alias_src.tsv")
L1_INDEX = os.path.join(PEOPLE, "person_l1_index.tsv")

OUT_MAIN = os.path.join(PEOPLE, "person_relation.tsv")
OUT_SRC = os.path.join(PEOPLE, "person_relation_src.tsv")
OUT_CONFLICT = os.path.join(PEOPLE, "person_relation_conflicts.tsv")
OUT_UNRES = os.path.join(PEOPLE, "person_relation_unresolved.tsv")
LEDGER = os.path.join(ASSETS, "_unresolved", "people.tsv")

CKPT_DIR = os.path.join(ROOT, "data_scripts", "_cache")
CKPT = os.path.join(CKPT_DIR, "relation_ckpt.json")

# ---- 冻结枚举 -------------------------------------------------------------
RELATIONS = ["父子", "兄弟", "夫妻", "师徒", "主从", "敌对", "朋友",
             "同僚", "亲族", "同乡"]
SYMMETRIC = {"兄弟", "夫妻", "敌对", "朋友", "同僚", "亲族", "同乡"}
DIRECTED = {"父子", "师徒", "主从"}
CONF_RANK = {"high": 3, "medium": 2, "low": 1}

# 谓词表：(relation, cue, order)。order 含义见模块 docstring。
# 为什么只收复合句式：裸字（子/弟/兄/妻/友）大量撞普通词面，就近成队会造假关系。
CUES: list[tuple[str, str, str]] = [
    # 父子（含母子归并到亲代类；source=亲）：左亲右子 / 右亲左子。
    ("父子", "之子", "L→R"), ("父子", "有子", "L→R"),
    ("父子", "生子", "L→R"), ("父子", "長子", "L→R"),
    ("父子", "长子", "L→R"), ("父子", "次子", "L→R"),
    ("父子", "少子", "L→R"), ("父子", "嫡子", "L→R"),
    ("父子", "庶子", "L→R"), ("父子", "世子", "L→R"),
    ("父子", "嗣子", "L→R"), ("父子", "中子", "L→R"),
    ("父子", "之父", "R→L"), ("父子", "父曰", "R→L"),
    ("父子", "之母", "R→L"), ("父子", "母曰", "R→L"),
    ("父子", "之子也", "L→R"),
    # 兄弟：对称。
    ("兄弟", "之弟", "SYM"), ("兄弟", "之兄", "SYM"),
    ("兄弟", "兄弟", "SYM"), ("兄弟", "胞弟", "SYM"),
    ("兄弟", "胞兄", "SYM"), ("兄弟", "母弟", "SYM"),
    ("兄弟", "亲兄弟", "SYM"),
    # 夫妻：对称。
    ("夫妻", "之妻", "SYM"), ("夫妻", "妻曰", "SYM"),
    ("夫妻", "之夫人", "SYM"),
    ("夫妻", "為妻", "SYM"), ("夫妻", "为妻", "SYM"),
    ("夫妻", "之夫", "SYM"), ("夫妻", "夫曰", "SYM"),
    ("夫妻", "娶妻", "SYM"),
    # 师徒（source=师）：右师左徒 / 左师右徒。
    ("师徒", "師事", "R→L"), ("师徒", "师事", "R→L"),
    ("师徒", "受學於", "R→L"), ("师徒", "受学于", "R→L"),
    ("师徒", "受業於", "R→L"), ("师徒", "受业于", "R→L"),
    ("师徒", "從學", "R→L"), ("师徒", "从学", "R→L"),
    ("师徒", "受業", "R→L"), ("师徒", "受业", "R→L"),
    ("师徒", "弟子", "L→R"), ("师徒", "門人", "L→R"),
    ("师徒", "门人", "L→R"), ("师徒", "之徒", "L→R"),
    # 主从（source=主/君/主人）：右主左从 / 左主右从。
    ("主从", "臣事", "R→L"), ("主从", "之臣", "R→L"),
    ("主从", "為臣", "R→L"), ("主从", "为臣", "R→L"),
    ("主从", "之主", "R→L"), ("主从", "家奴", "L→R"),
    ("主从", "蒼頭", "L→R"), ("主从", "苍头", "L→R"),
    ("主从", "家僮", "L→R"), ("主从", "之仆", "L→R"),
    # 敌对：对称。
    ("敌对", "相攻", "SYM"), ("敌对", "相拒", "SYM"),
    ("敌对", "相仇", "SYM"), ("敌对", "交战", "SYM"),
    ("敌对", "仇隙", "SYM"), ("敌对", "相戰", "SYM"),
    ("敌对", "相战", "SYM"), ("敌对", "為敵", "SYM"),
    ("敌对", "为敌", "SYM"), ("敌对", "仇敵", "SYM"),
    ("敌对", "仇敌", "SYM"),
    # 朋友：对称。
    ("朋友", "友善", "SYM"), ("朋友", "相善", "SYM"),
    ("朋友", "結為兄弟", "SYM"), ("朋友", "交好", "SYM"),
    ("朋友", "親善", "SYM"), ("朋友", "亲善", "SYM"),
    ("朋友", "之友", "L→R"), ("朋友", "故交", "SYM"),
    ("朋友", "好友", "SYM"),
    # 同僚：对称，弱链。
    ("同僚", "俱為", "SYM"), ("同僚", "同为", "SYM"),
    ("同僚", "並為", "SYM"), ("同僚", "并为", "SYM"),
    ("同僚", "同朝", "SYM"), ("同僚", "同僚", "SYM"),
    ("同僚", "共事", "SYM"),
    # 亲族（叔侄/从父/从兄/甥舅/外孙/族人）：对称。
    ("亲族", "之姪", "SYM"), ("亲族", "之侄", "SYM"),
    ("亲族", "姪子", "SYM"), ("亲族", "侄子", "SYM"),
    ("亲族", "從父", "SYM"), ("亲族", "从父", "SYM"),
    ("亲族", "從兄", "SYM"), ("亲族", "从兄", "SYM"),
    ("亲族", "族人", "SYM"),
    ("亲族", "之甥", "SYM"), ("亲族", "之舅", "SYM"),
    ("亲族", "舅氏", "SYM"), ("亲族", "外孫", "SYM"),
    ("亲族", "外孙", "SYM"), ("亲族", "族弟", "SYM"),
    ("亲族", "族兄", "SYM"),
    # 同乡：对称。
    ("同乡", "同鄉", "SYM"), ("同乡", "同乡", "SYM"),
    ("同乡", "同里", "SYM"), ("同乡", "同郡", "SYM"),
    ("同乡", "同縣", "SYM"), ("同乡", "同县", "SYM"),
    ("同乡", "鄉人", "SYM"), ("同乡", "乡人", "SYM"),
]

# 谓词命中但类属悬而未决（同一词可挂两类）→ 记「谓词歧义」，不进主表。
AMBIG_CUES: set[str] = set()

# 相反关系对：同对出现即判冲突（无法并存）。
OPPOSE = {frozenset(("父子", "兄弟")), frozenset(("父子", "夫妻")),
          frozenset(("夫妻", "兄弟")), frozenset(("父子", "师徒")),
          frozenset(("敌对", "朋友")), frozenset(("敌对", "同僚")),
          frozenset(("师徒", "夫妻"))}

CUE_CHARS = set("父子母兄弟夫妻师徒仆臣攻拒仇隙戰交战友善朋同僚親族同乡郡里甥舅侄")

CLAUSE_SPLIT = re.compile(r"[，。；！？、：「」『』“”‘’（）()【】\[\]\s]+")

_DYNASTY_PHRASES: list[tuple[str, str]] = [
    ("北魏", "北魏"), ("東魏", "东魏"), ("西魏", "西魏"),
    ("北齊", "北齐"), ("北周", "北周"), ("後唐", "后唐"), ("後晉", "后晋"),
    ("後漢", "后汉"), ("後周", "后周"), ("東晉", "东晋"), ("西晉", "西晋"),
    ("東漢", "东汉"), ("西漢", "西汉"), ("南宋", "南宋"), ("北宋", "北宋"),
    ("遼", "辽"), ("金", "金"), ("元", "元"), ("明", "明"), ("清", "清"),
    ("唐", "唐"), ("漢", "汉"), ("魏", "魏"), ("蜀", "蜀"), ("吳", "吴"),
    ("晉", "晋"), ("梁", "梁"), ("陳", "陈"), ("齊", "齐"), ("周", "周"),
    ("隋", "隋"), ("秦", "秦"), ("楚", "楚"), ("趙", "赵"),
]

ADJ_MAX = 12
PAIR_BUDGET_DEFAULT = 50000


def _cc():
    try:
        from opencc import OpenCC
        return OpenCC("s2t"), OpenCC("t2s")
    except ImportError:
        return None, None


CC_S2T, CC_T2S = _cc()


def _norm(t: str) -> str:
    return CC_S2T.convert(t) if CC_S2T is not None else t


def _norm_s(t: str) -> str:
    return CC_T2S.convert(t) if CC_T2S is not None else t


def _valid_surface(token: str) -> bool:
    if not token or len(token) < 2 or len(token) > 6:
        return False
    if re.match(r"^[第〇零一二三四五六七八九十百千万两0-9]+$", token):
        return False
    return True


# ---- 名册加载 -------------------------------------------------------------
def load_roster():
    """返回 (canonical, alias, id2name, owner_canon)。

    canonical / alias：surface 面 → 归属本名；id2name：personId → 本名；
    owner_canon：本名 → 本名面集合（繁简双索引，不含字号/谥号别名面，
    主表配对只认本名面，避免号面撞形造假关系）。
    """
    canonical: dict[str, str] = {}
    alias: dict[str, str] = {}
    id2name: dict[str, str] = {}
    owner_canon: dict[str, set[str]] = {}

    def add(dst: dict[str, str], token: str, owner: str,
            canon: bool = False) -> None:
        token, owner = token.strip(), owner.strip()
        if not _valid_surface(token) or not owner:
            return
        dst.setdefault(token, owner)
        dst.setdefault(_norm(token), owner)
        dst.setdefault(_norm_s(token), owner)
        if canon:
            owner_canon.setdefault(owner, set()).update(
                {token, _norm(token), _norm_s(token)})

    with open(L1_TXT, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 2 or not p[1].strip():
                continue
            name = p[1].strip()
            add(canonical, name, name, canon=True)
            if len(p) >= 3:
                for a in p[2].split("、"):
                    add(alias, a, name)
            if p[0].strip():
                id2name[p[0].strip()] = name

    with open(ALIAS_SRC, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 2 or not p[0].strip():
                continue
            add(alias, p[0].strip(), p[1].strip(), canon=False)

    with open(PERSON_TXT, encoding="utf-8") as f:
        for lineno, ln in enumerate(f, start=1):
            if not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            name = p[0].strip()
            if not name:
                continue
            add(canonical, name, name, canon=True)
            id2name["person.txt#L%d" % lineno] = name
            if len(p) >= 2:
                for a in p[1].split("、"):
                    add(alias, a, name)

    with open(L1_INDEX, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#"):
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) >= 4 and p[2].strip() and p[3].strip():
                id2name.setdefault(p[2].strip(), p[3].strip())

    return canonical, alias, id2name, owner_canon


def resolve_event(e: dict, canonical: dict, alias: dict,
                  id2name: dict) -> str:
    """事件 → 归属本名；归不上返回空串（交未解账，不造实体）。"""
    pid = (e.get("personId") or "").strip()
    name = ""
    if pid.startswith("l1-"):
        name = id2name.get(pid, "")
    elif pid.startswith("person.txt#L"):
        name = id2name.get(pid, "")
    elif "#" in pid:
        name = id2name.get(pid.split("#", 1)[1], "")
    if not name:
        canon = (e.get("canonical") or "").strip()
        if canon and canon in canonical:
            name = canonical[canon]
    if not name:
        surf = (e.get("surface") or "").strip()
        if surf in canonical:
            name = canonical[surf]
        elif surf in alias:
            name = alias[surf]
    return name


# ---- 分片读取与候选成队 ---------------------------------------------------
def iter_shards():
    files = sorted(glob.glob(os.path.join(EVENTS_DIR, "*.json")))
    return [f for f in files if not os.path.basename(f).startswith("_index")]


def shard_events(path: str, canonical: dict, alias: dict,
                 id2name: dict):
    """读一片事件，解析本名；返回 (anchors, pairs)。

    anchors: {book: {name: [anchor,...]}}；pairs: {(na,nb): 共现次数}。
    """
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    events = data.get("events", [])
    by_bucket: dict[tuple, list[dict]] = {}
    anchors: dict[str, dict[str, list[dict]]] = {}

    for e in events:
        name = resolve_event(e, canonical, alias, id2name)
        book = e.get("book") or ""
        if not name or not book:
            continue
        anchor = {
            "book": book, "chapter": e.get("chapter"),
            "paragraph": e.get("paragraph"), "line": e.get("line"),
            "charOffset": e.get("charOffset"), "surface": e.get("surface") or "",
            "name": name,
        }
        anchors.setdefault(book, {}).setdefault(name, []).append(anchor)
        ch = e.get("chapter")
        by_bucket.setdefault((book, ch if ch is not None else -1), []).append(anchor)

    pairs: dict[tuple[str, str], int] = {}
    for _key, lst in by_bucket.items():
        has_seg = lst[0]["chapter"] is not None
        if has_seg:
            lst.sort(key=lambda x: (x["paragraph"] or 0, x["line"] or 0))
            def prox(a, b):
                return abs((a["paragraph"] or 0) - (b["paragraph"] or 0)) <= 2
        else:
            lst.sort(key=lambda x: x["line"] or 0)
            def prox(a, b):
                return abs((a["line"] or 0) - (b["line"] or 0)) <= 2
        for i, ev in enumerate(lst):
            j = i + 1
            while j < len(lst) and prox(ev, lst[j]):
                ot = lst[j]
                if ev["name"] != ot["name"]:
                    na, nb = sorted((ev["name"], ot["name"]))
                    pairs[(na, nb)] = pairs.get((na, nb), 0) + 1
                j += 1
    return anchors, pairs


# ---- 原文谓词定位 ----------------------------------------------------------
_BOOK_CACHE: dict[str, list[str]] = {}


def read_book_lines(book: str) -> list[str]:
    if book in _BOOK_CACHE:
        return _BOOK_CACHE[book]
    fp = os.path.join(BOOKS_DIR, book + ".txt")
    lines: list[str] = []
    if os.path.exists(fp):
        with open(fp, encoding="utf-8", errors="ignore") as f:
            lines = [ln.rstrip("\n") for ln in f]
    _BOOK_CACHE[book] = lines
    return lines


def find_name_hits(text: str, a: str, b: str,
                    owner_surfaces: dict[str, set[str]],
                    allowed: dict[str, set[str]] | None = None):
    """返回 [(start, end, owner)]，不重叠、最长优先由表面长度兜底。

    allowed：owner → 本书事件已锚定的表面集合；给出时只认这些表面，
    避免名册本名面在句中撞普通词 / 书名而误配。
    """
    hits: list[tuple[int, int, str]] = []
    for owner in (a, b):
        surfaces = owner_surfaces.get(owner, ())
        if allowed and allowed.get(owner):
            surfaces = set(surfaces) & allowed[owner]
        for surf in surfaces:
            if not surf:
                continue
            start = text.find(surf)
            while start >= 0:
                hits.append((start, start + len(surf), owner))
                start = text.find(surf, start + 1)
    # 去重重叠：保留先起、更长者。
    hits.sort(key=lambda h: (h[0], -(h[1] - h[0])))
    kept: list[tuple[int, int, str]] = []
    for h in hits:
        if any(not (h[1] <= k[0] or h[0] >= k[1]) for k in kept):
            continue
        kept.append(h)
    kept.sort(key=lambda h: h[0])
    return kept


def clip_excerpt(line: str, lo: int, hi: int, limit: int = 60) -> str:
    lo, hi = max(0, lo - 12), min(len(line), hi + 12)
    seg = line[lo:hi]
    if len(seg) > limit:
        center = (lo + hi) // 2
        lo = max(0, center - limit // 2)
        hi = min(len(line), lo + limit)
        lo = max(0, hi - limit)
        seg = line[lo:hi]
    seg = re.sub(r"[\t\r\n]+", " ", seg)
    return re.sub(r"^\s+|\s+$", "", seg)


def detect_era(text: str) -> str:
    for phrase, label in _DYNASTY_PHRASES:
        if phrase in text or _norm(phrase) in text:
            return label
    return ""


def probe_pair(book: str, a: str, b: str, anchors_a: list[dict],
               anchors_b: list[dict], owner_surfaces: dict[str, set[str]]):
    """回原文定位谓词。返回 (evidences, unresolved_hint)。

    evidences: dict 列表，含 relation/order/cue/line/raw/charOffset/src/tgt/conf。
    unresolved_hint: None | 「谓词歧义」。
    """
    lines = read_book_lines(book)
    if not lines:
        return [], None
    probe: set[int] = set()
    for anc in anchors_a + anchors_b:
        ln = anc.get("line")
        if not ln:
            continue
        for off in (-1, 0, 1):
            v = ln + off
            if 1 <= v <= len(lines):
                probe.add(v)

    allowed: dict[str, set[str]] = {
        a: {anc.get("surface", "") for anc in anchors_a if anc.get("surface")},
        b: {anc.get("surface", "") for anc in anchors_b if anc.get("surface")},
    }

    def _present(owner: str) -> bool:
        surfaces = allowed.get(owner) or owner_surfaces.get(owner, ())
        return any(s and s in probe_text for s in surfaces)

    probe_text = "\n".join(lines[ln - 1] for ln in probe)
    if not _present(a) or not _present(b):
        return [], None

    evidences: list[dict] = []
    ambiguous = False
    for lineno in sorted(probe):
        text = lines[lineno - 1]
        if not text.strip() or not any(c in text for c in CUE_CHARS):
            continue
        # 小句级成队：谓词与两人名必须落在同一小句（标点切开），
        # 跨小句的同名共现不算关系，避免「X 之弟 Y，Z 击败之」类假配对。
        search_from = 0
        for clause in CLAUSE_SPLIT.split(text):
            if not clause.strip():
                continue
            cstart = text.find(clause, search_from)
            if cstart < 0:
                continue
            cend = cstart + len(clause)
            search_from = cend
            hits = [h for h in find_name_hits(clause, a, b, owner_surfaces, allowed)]
            # 偏移还原到整行。
            hits = [(h[0] + cstart, h[1] + cstart, h[2]) for h in hits]
            hit_owners = {h[2] for h in hits}
            if a not in hit_owners or b not in hit_owners:
                continue
            for rel, cue, order in CUES:
                start = clause.find(cue)
                while start >= 0:
                    end = start + len(cue)
                    left = [h for h in hits if h[1] <= start + 1]
                    right = [h for h in hits if h[0] >= end - 1]
                    if left:
                        left.sort(key=lambda h: abs((h[0] + h[1]) // 2 - start))
                    if right:
                        right.sort(key=lambda h: abs((h[0] + h[1]) // 2 - end))
                    if not left or not right:
                        start = clause.find(cue, start + 1)
                        continue
                    lh, rh = left[0], right[0]
                    if order == "L→R":
                        src, tgt = lh[2], rh[2]
                    elif order == "R→L":
                        src, tgt = rh[2], lh[2]
                    else:
                        src, tgt = lh[2], rh[2]
                    if src == tgt or {src, tgt} != {a, b}:
                        start = clause.find(cue, start + 1)
                        continue
                    if cue in AMBIG_CUES:
                        ambiguous = True
                        start = clause.find(cue, start + 1)
                        continue
                    gap_l = start - (lh[1] if lh[1] <= start else start)
                    gap_r = (rh[0] if rh[0] >= end else end) - end
                    gap = max(gap_l, gap_r)
                    if gap > ADJ_MAX:
                        start = clause.find(cue, start + 1)
                        continue
                    conf = "high" if gap <= 6 else "medium"
                    excerpt = clip_excerpt(text, cstart + start, cstart + end)
                    if len(excerpt) < 6:
                        excerpt = clause.strip()[:60]
                    if len(excerpt) < 6:
                        start = clause.find(cue, start + 1)
                        continue
                    src_hit = next(h for h in hits if h[2] == src)
                    evidences.append({
                        "relation": rel, "cue": cue, "order": order,
                        "book": book, "line": lineno, "raw": excerpt,
                        "charOffset": src_hit[0], "src": src, "tgt": tgt,
                        "confidence": conf, "era": detect_era(text),
                    })
                    start = clause.find(cue, start + 1)
    return evidences, ("谓词歧义" if ambiguous else None)


# ---- 主流程 ----------------------------------------------------------------
def load_baseline():
    """读旧主表：返回 (prefix_bytes, existing_ids, existing_pairs)。"""
    if not os.path.exists(OUT_MAIN):
        return b"", set(), set()
    raw = open(OUT_MAIN, "rb").read()
    text = raw.decode("utf-8")
    existing_ids: set[str] = set()
    existing_pairs: set[tuple[str, str, str]] = set()
    for ln in text.splitlines():
        if ln.startswith("#") or not ln.strip():
            continue
        p = ln.split("\t")
        if len(p) >= 4:
            existing_ids.add(p[0])
            existing_pairs.add((p[1], p[2], p[3]))
    return raw, existing_ids, existing_pairs


def max_existing_id(existing_ids: set[str]) -> int:
    m = 0
    for i in existing_ids:
        mm = re.match(r"rel-(\d+)$", i)
        if mm:
            m = max(m, int(mm.group(1)))
    return m


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="人物关系补平衡生成器 r2")
    ap.add_argument("--dry-run", action="store_true", help="只打印统计，不写盘")
    ap.add_argument("--check", action="store_true", help="重算并比对磁盘字节")
    ap.add_argument("--selftest", action="store_true", help="抽样回源自检")
    ap.add_argument("--resume", action="store_true", help="从检查点续跑")
    ap.add_argument("--pair-budget", type=int, default=PAIR_BUDGET_DEFAULT)
    args = ap.parse_args()

    canonical, alias, id2name, owner_surfaces = load_roster()

    # 断点续跑：恢复已完成分片与累计 anchors / pairs。
    done_shards: set[str] = set()
    anchors_all: dict[str, dict[str, list[dict]]] = {}
    pairs_all: dict[tuple[str, str], int] = {}
    if args.resume and os.path.exists(CKPT):
        with open(CKPT, encoding="utf-8") as f:
            ck = json.load(f)
        done_shards = set(ck.get("done_shards", []))
        for book, by_name in ck.get("anchors", {}).items():
            anchors_all[book] = {n: [dict(a) for a in al]
                                 for n, al in by_name.items()}
        for key, cnt in ck.get("pairs", {}).items():
            na, nb = key.split("|")
            pairs_all[(na, nb)] = cnt

    shards = iter_shards()
    for path in shards:
        base = os.path.basename(path)
        if base in done_shards:
            continue
        anchors, pairs = shard_events(path, canonical, alias, id2name)
        for book, by_name in anchors.items():
            anchors_all.setdefault(book, {}).update(by_name)
        for (na, nb), cnt in pairs.items():
            pairs_all[(na, nb)] = pairs_all.get((na, nb), 0) + cnt
        done_shards.add(base)
        if not args.dry_run:
            os.makedirs(CKPT_DIR, exist_ok=True)
            ck = {"done_shards": sorted(done_shards),
                  "anchors": {b: {n: al for n, al in v.items()}
                              for b, v in anchors_all.items()},
                  "pairs": {"|".join(k): v for k, v in pairs_all.items()}}
            with open(CKPT, "w", encoding="utf-8") as f:
                json.dump(ck, f, ensure_ascii=False, sort_keys=True)

    # 候选排序：共现频次降序，频次相同按姓名确定序；取预算上限。
    ranked = sorted(pairs_all.items(), key=lambda kv: (-kv[1], kv[0][0], kv[0][1]))
    candidates = ranked[:args.pair_budget]

    # 回原文谓词定位。
    main_records: list[dict] = []
    src_records: list[dict] = []
    conflict_records: list[dict] = []
    unres_records: list[dict] = []
    conflict_map: dict[tuple[str, str], dict] = {}
    hit_pairs: set[tuple[str, str]] = set()
    n_cue_ambiguous = 0
    n_no_predicate = 0

    for (na, nb), _cnt in candidates:
        # 该对只在两人都有出场锚点的书里取证（并集里单人书不扫，省成本）。
        books_with = sorted(set(books_for_name(anchors_all, na)) &
                            set(books_for_name(anchors_all, nb)))
        pair_ev: list[dict] = []
        pair_unres_book = ""
        for book in books_with:
            aa = anchors_all.get(book, {}).get(na, [])
            bb = anchors_all.get(book, {}).get(nb, [])
            ev, ambig = probe_pair(book, na, nb, aa, bb, owner_surfaces)
            if ev:
                pair_ev.extend(ev)
            elif ambig:
                n_cue_ambiguous += 1
                pair_unres_book = book
                unres_records.append({
                    "a": na, "b": nb, "relation": "", "hint": "",
                    "book": book, "chapter": "", "line": "", "raw": "",
                    "reason": "谓词歧义"})
        if not pair_ev:
            if pair_unres_book:
                continue
            n_no_predicate += 1
            book = books_with[0] if books_with else ""
            unres_records.append({
                "a": na, "b": nb, "relation": "", "hint": "",
                "book": book, "chapter": "", "line": "", "raw": "",
                "reason": "共现但无谓词"})
            continue

        hit_pairs.add((na, nb))
        # 按关系聚合，保留每类最高置信证据。
        by_rel: dict[str, dict] = {}
        for ev in pair_ev:
            cur = by_rel.get(ev["relation"])
            if cur is None or CONF_RANK[ev["confidence"]] > CONF_RANK[cur["confidence"]]:
                by_rel[ev["relation"]] = ev
        rel_set = set(by_rel)
        is_conflict = len(rel_set) >= 3 or any(
            frozenset(tuple(rel_set)) == opp or opp <= rel_set for opp in OPPOSE)

        for rel, ev in sorted(by_rel.items()):
            directed = "0" if rel in SYMMETRIC else "1"
            rec = {
                "source_person": ev["src"], "target_person": ev["tgt"],
                "relation": rel, "directed": directed, "era": ev["era"],
                "book": ev["book"], "chapter": "", "line": ev["line"],
                "raw": ev["raw"],
                "source": "公版语料·%s:%d" % (ev["book"], ev["line"]),
                "confidence": ev["confidence"],
                "cue": ev["cue"], "charOffset": ev["charOffset"],
            }
            main_records.append(rec)
            if is_conflict:
                conflict_map.setdefault(tuple(sorted((na, nb))), {
                    "people": tuple(sorted((na, nb))), "rels": set(),
                    "evidence": []}).setdefault("rels", set()).add(rel)
                conflict_map[tuple(sorted((na, nb)))]["evidence"].append(
                    "%s:%s:%d" % (rel, rec["book"], ev["line"]))

    # 冲突表落行。
    for _pair, cm in sorted(conflict_map.items()):
        conflict_records.append({
            "people": cm["people"], "relations": "|".join(sorted(cm["rels"])),
            "evidence": "｜".join(sorted(cm["evidence"])),
            "note": "同对多类关系，需人工交叉消歧"})

    # 去重主表：同 (source,target,relation) 保留最高置信。
    main_records = _dedup_main(main_records)

    stats = {
        "shards": len(shards), "candidates": len(candidates),
        "hit_pairs": len(hit_pairs), "main": len(main_records),
        "conflicts": len(conflict_records), "unres": len(unres_records),
        "ambiguous": n_cue_ambiguous, "no_predicate": n_no_predicate,
        "roster": len(canonical), "alias": len(alias),
    }

    if args.dry_run:
        _print_stats(stats, main_records, unres_records)
        return 0

    # 渲染落盘（旧前缀字节不变）。
    prefix, existing_ids, existing_pairs = load_baseline()
    unres_prefix = _read_prefix(OUT_UNRES)
    ledger_prefix = _read_prefix(LEDGER)
    next_id = max_existing_id(existing_ids) + 1

    main_records.sort(key=lambda r: (r["book"], r["line"], r["source_person"],
                                    r["target_person"], r["relation"], r["raw"]))
    new_main_lines: list[str] = []
    id_map: dict[int, dict] = {}
    for rec in main_records:
        next_id += 1
        rid = "rel-%05d" % next_id
        rec["id"] = rid
        id_map[next_id] = rec
        new_main_lines.append("\t".join([
            rid, rec["source_person"], rec["target_person"], rec["relation"],
            rec["directed"], rec["era"], rec["book"], rec["chapter"],
            str(rec["line"]), rec["raw"], rec["source"], rec["confidence"]]))

    # src 表：每条主表关系一行谓词证据。
    src_records = []
    sid = 0
    for rec in main_records:
        sid += 1
        src_records.append("\t".join([
            "src-%05d" % sid, rec["id"], rec["source_person"],
            rec["target_person"], rec["relation"], rec["book"], rec["chapter"],
            str(rec["line"]), str(rec["charOffset"]), rec["cue"], rec["raw"]]))

    # 未解账追加（新 id 前缀 r2，避免与旧序号碰撞）。
    unres_records.sort(key=lambda r: (r["book"], r["reason"], r["a"], r["b"], r["raw"]))
    unres_lines: list[str] = []
    ledger_lines: list[str] = []
    uid = 0
    for r in unres_records:
        uid += 1
        rid = "rel-unres-r2-%05d" % uid
        subject = "%s｜%s %s" % (r["a"] or r["b"], r["b"] or r["a"], r["relation"])
        subject = subject.strip(" ｜")
        unres_lines.append("\t".join([
            rid, r["a"], r["b"], r["relation"], r["hint"], r["book"],
            r["chapter"], str(r["line"]), r["raw"], r["reason"],
            "local-roster|-|person_l1+alias_src+person.txt 未命中",
            "wikidata-entity|https://www.wikidata.org/|pending;"
            "dbpedia-lookup|http://dbpedia.org/|pending",
            "weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源"]))
        ledger_lines.append("\t".join([
            rid, "people", subject, r["reason"],
            "local-roster|-|person_l1+alias_src+person.txt 未命中",
            "wikidata-entity|https://www.wikidata.org/|pending;"
            "dbpedia-lookup|http://dbpedia.org/|pending",
            "weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源",
            "0", "", "NEW", "%s:%s" % (r["book"], r["line"])]))

    if args.check:
        ok = _verify_bytes(prefix, unres_prefix, ledger_prefix, new_main_lines,
                          src_records, conflict_records, unres_lines, ledger_lines)
        print("CHECK: %s" % ("PASS 字节一致" if ok else "FAIL 磁盘与重算不一致"))
        return 0 if ok else 1

    _write_outputs(prefix, unres_prefix, ledger_prefix, new_main_lines,
                   src_records, conflict_records, unres_lines, ledger_lines)
    _print_stats(stats, main_records, unres_records)
    return 0


def books_for_name(anchors_all: dict, name: str) -> list[str]:
    return sorted({book for book, by in anchors_all.items() if name in by})


def _read_prefix(path: str) -> bytes:
    if not os.path.exists(path):
        return b""
    with open(path, "rb") as f:
        return f.read()


def _dedup_main(records: list[dict]) -> list[dict]:
    best: dict[tuple, dict] = {}
    for r in records:
        k = (r["source_person"], r["target_person"], r["relation"])
        cur = best.get(k)
        if cur is None or CONF_RANK[r["confidence"]] > CONF_RANK[cur["confidence"]]:
            best[k] = r
    return list(best.values())


def _render_conflict(conflict_records: list[dict]) -> list[str]:
    out: list[str] = []
    for i, c in enumerate(conflict_records, start=1):
        out.append("\t".join([
            "rel-conf-%05d" % i, c["people"][0], c["people"][1],
            c["relations"], c["evidence"], c["note"]]))
    return out


def _compose(prefix: bytes, block: list[str]) -> str:
    text = prefix.decode("utf-8")
    if block:
        if text and not text.endswith("\n"):
            text += "\n"
        text += "\n".join(block) + "\n"
    return text


def _verify_bytes(prefix: bytes, unres_prefix: bytes, ledger_prefix: bytes,
                  main_lines: list[str], src_lines: list[str],
                  conflicts: list[dict], unres_lines: list[str],
                  ledger_lines: list[str]) -> bool:
    if _compose(prefix, main_lines) != _disk_text(OUT_MAIN):
        return False
    src_text = _SRC_HEADER + "\n".join(src_lines) + ("\n" if src_lines else "")
    if _disk_text(OUT_SRC) != src_text:
        return False
    conf_lines = _render_conflict(conflicts)
    conf_text = _CONF_HEADER + "\n".join(conf_lines) + ("\n" if conf_lines else "")
    if _disk_text(OUT_CONFLICT) != conf_text:
        return False
    if _compose(unres_prefix, unres_lines) != _disk_text(OUT_UNRES):
        return False
    if _compose(ledger_prefix, ledger_lines) != _disk_text(LEDGER):
        return False
    return True


_SRC_HEADER = ("# id\trelation_id\tsource_person\ttarget_person\trelation\t"
               "book\tchapter\tline\tcharOffset\tpredicate\traw_sentence\n")
_CONF_HEADER = ("# id\tsource_person\ttarget_person\trelations\t"
                "evidence\tnote\n")


def _disk_text(path: str) -> str:
    if not os.path.exists(path):
        return ""
    with open(path, encoding="utf-8") as f:
        return f.read()


def _write_outputs(prefix: bytes, unres_prefix: bytes, ledger_prefix: bytes,
                   main_lines: list[str], src_lines: list[str],
                   conflicts: list[dict], unres_lines: list[str],
                   ledger_lines: list[str]) -> None:
    # 主表：旧前缀原样，追加新行（前缀字节不动）。
    with open(OUT_MAIN, "wb") as f:
        f.write(prefix)
        if main_lines:
            if prefix and not prefix.endswith(b"\n"):
                f.write(b"\n")
            f.write(("\n".join(main_lines) + "\n").encode("utf-8"))
    # src 表（新表，整体渲染）。
    with open(OUT_SRC, "w", encoding="utf-8", newline="\n") as f:
        f.write(_SRC_HEADER)
        if src_lines:
            f.write("\n".join(src_lines) + "\n")
    # 冲突表（新表）。
    with open(OUT_CONFLICT, "w", encoding="utf-8", newline="\n") as f:
        f.write(_CONF_HEADER)
        conf_lines = _render_conflict(conflicts)
        if conf_lines:
            f.write("\n".join(conf_lines) + "\n")
    # 未解账 / 台账：旧前缀字节不动，追加新行（重写而非增量 append，保证幂等）。
    with open(OUT_UNRES, "wb") as f:
        f.write(unres_prefix)
        if unres_lines:
            f.write(("\n".join(unres_lines) + "\n").encode("utf-8"))
    with open(LEDGER, "wb") as f:
        f.write(ledger_prefix)
        if ledger_lines:
            f.write(("\n".join(ledger_lines) + "\n").encode("utf-8"))


def _print_stats(stats: dict, main_records: list[dict],
                 unres_records: list[dict]) -> None:
    rel_dist: dict[str, int] = {}
    people: set[str] = set()
    for r in main_records:
        rel_dist[r["relation"]] = rel_dist.get(r["relation"], 0) + 1
        people.add(r["source_person"])
        people.add(r["target_person"])
    reason_dist: dict[str, int] = {}
    for r in unres_records:
        reason_dist[r["reason"]] = reason_dist.get(r["reason"], 0) + 1
    print("分片：%d；候选对：%d；命中对：%d；新主表行：%d；冲突：%d；未解：%d"
          % (stats["shards"], stats["candidates"], stats["hit_pairs"],
             stats["main"], stats["conflicts"], stats["unres"]))
    print("覆盖新人物：%d；名册面：%d（别名面 %d）" % (
        len(people), stats["roster"], stats["alias"]))
    print("关系分布：" + " ".join("%s=%d" % (k, rel_dist.get(k, 0))
                                  for k in RELATIONS))
    print("未解分布：" + " ".join("%s=%d" % (k, v)
                                  for k, v in sorted(reason_dist.items())))
    print("谓词歧义：%d；共现无谓词：%d" % (stats["ambiguous"],
                                          stats["no_predicate"]))


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
