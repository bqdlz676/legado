#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""职官迁转「未解五类」收敛引擎（build-person-office.py --converge 子命令底座）。

职责：把首轮生成器落下划线前缀的未解账 ``_unresolved/_person_office_unresolved.tsv``
逐条回源重判——能挂上双锚的写回主表 ``people/person_office.tsv`` 并同步
``office_index.json`` / ``office_holders.tsv``；挂不掉的按「五类 × 子原因」重记回
未解账，行数与收敛前总额守恒（收敛入表 + 留存未解 == 收敛前未解总数）。

五类分头策略（与任务书口径一致，双锚可回源，禁编造偏移）：
  迁转语歧义：收紧动作词表（除/遷/貶/領/兼/判/知/守/罷/卒于官/授/拜/行），
    歧义词回原文 ±40 字窗口找主语与官名共现再判；判不出细分
    前后文无主语 / 动作词多义 / 跨句指代。
  人名无归属：person_alias.tsv（字/号/谥/封/官称）与 person_l1_map.tsv 交叉，
    同名多解按朝代区间与共现官名消歧；仍多解细分 同名>2解 / 无朝代 / 无共现。
  官名不可判：office_name.tsv 的 name/aliases 列回挂；回挂不到细分
    异名表缺 / 品级缺 / 机构缺。
  锚缺失：回原文按「官名 + 动作词」重扫补偏移；补不到细分
    原文该行无官名 / 该行被分包 / 行号漂移。
  时间缺失：从上下文年号/干支抽；抽不到保留为未知且不编造，细分
    上下文无年号 / 年号跨朝歧义 / 干支不可折算。

只读输入：主表、索引、持有人聚合、未解账、名册/别名/消歧/官名表/era.json、
books/ 底本。写出口径见 build-person-office.py 各 OUT_* 常量；本模块不覆写
office_name.tsv 与 person_alias.tsv。

纯标准库 + opencc（经 build 模块）；离线；不跑编译；不做 git 写操作。
"""
from __future__ import annotations

import hashlib
import json
import os
import re
import sys
import importlib.util

HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location(
    "build_person_office", os.path.join(HERE, "build-person-office.py"))
b = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(b)

ASSETS = b.ASSETS
PEOPLE = b.PEOPLE
BOOKS_DIR = b.BOOKS_DIR
OUT_MAIN = b.OUT_MAIN
OUT_HOLDERS = b.OUT_HOLDERS
OUT_UNRES = b.OUT_UNRES
OUT_INDEX = b.OUT_INDEX
OUT_OFFICE_NAME = b.OUT_OFFICE_NAME
STATE_FILE = os.path.join(ASSETS, "_unresolved", "_person_office_converge_state.json")

PERSON_L1_TXT = os.path.join(PEOPLE, "person_l1.txt")
PERSON_L1_MAP = os.path.join(PEOPLE, "person_l1_map.tsv")

# ---- 五类 × 子原因枚举（契约口径，勿随意增删）---------------------------------
SUBREASONS: dict[str, list[str]] = {
    b.R_AMBIG: ["前后文无主语", "动作词多义", "跨句指代"],
    b.R_PERSON: ["同名>2解", "无朝代", "无共现"],
    b.R_OFFICE: ["异名表缺", "品级缺", "机构缺"],
    b.R_ANCHOR: ["原文该行无官名", "该行被分包", "行号漂移"],
    b.R_TIME: ["上下文无年号", "年号跨朝歧义", "干支不可折算"],
}

# 收紧后的动作词表（任务书口径）；同义词 → 规范动作值沿用 build.SYN_ACT。
STRICT_ACTS = ["除", "遷", "迁", "貶", "贬", "領", "领", "兼", "判", "知",
               "守", "罷", "罢", "授", "拜", "行"]
STRICT_CANON = {"除": "除", "遷": "迁", "迁": "迁", "貶": "贬", "贬": "贬",
                 "領": "领", "领": "领", "兼": "兼", "判": "判", "知": "知",
                 "守": "行", "罷": "免", "罢": "免", "授": "授", "拜": "拜",
                 "行": "行"}

# 第二道收敛只认强任命动词：拜/除/授/迁/贬/兼/领/卒官；知/判/守/行/罢 等
# 多义动词首轮已判不稳，二筛不放宽，留在未解待人工。
CLEAR_ACTS = {"拜", "除", "授", "迁", "貶", "贬", "兼", "領", "领", b.ACT_ZUGUAN}

# 干支须成组（天干+地支），单字（子/辰/郎…）不算干支锚。
RE_GANZHI = re.compile(r"[甲乙丙丁戊己庚辛壬癸][子丑寅卯辰巳午未申酉戌亥]")

# ±40 字回源窗口（任务书口径）。
WINDOW = 40


# ---- 底本行缓存：按书只读一次，同书多行复用，避免 1.1GB 底本重复开文件 -------
class BookLines:
    def __init__(self) -> None:
        self._cache: dict[str, list[str] | None] = {}

    def get(self, book: str) -> list[str] | None:
        if book not in self._cache:
            path = os.path.join(BOOKS_DIR, book)
            if not os.path.isfile(path):
                self._cache[book] = None
            else:
                with open(path, encoding="utf-8", errors="ignore") as f:
                    self._cache[book] = f.read().split("\n")
        return self._cache[book]


def _sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def load_person_meta() -> dict[str, dict[str, str]]:
    """person.txt 本名 → 生/卒/国别；同名消歧的朝代区间过滤用。"""
    meta: dict[str, dict[str, str]] = {}
    if not os.path.exists(b.PERSON_TXT):
        return meta
    with open(b.PERSON_TXT, encoding="utf-8", errors="ignore") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if p and p[0].strip():
                meta[p[0].strip()] = {
                    "birth": p[2].strip() if len(p) > 2 else "",
                    "death": p[3].strip() if len(p) > 3 else "",
                    "country": p[4].strip() if len(p) > 4 else "",
                }
    return meta


def attach_l1_bridge(person_surf: dict[str, str], meta: dict[str, dict[str, str]]) -> None:
    """person_l1_map.tsv（l1_id → person.txt#L行）交叉 person_l1.txt 本名/别名并入名册。

    为什么并入：首轮 roster 只吃 person.txt / person_alias.txt / person_alias.tsv；
    l1 层另有一批字号面，补齐后人名无归属类可多挂一路候选。未命中映射行跳过。
    """
    if not os.path.exists(PERSON_L1_MAP) or not os.path.exists(PERSON_L1_TXT):
        return
    target: dict[str, str] = {}
    with open(PERSON_L1_MAP, encoding="utf-8", errors="ignore") as f:
        f.readline()
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 2 or not p[1].strip():
                continue
            ref = p[1].strip()
            m = re.match(r"person\.txt#L(\d+)$", ref)
            if not m:
                continue
            lineno = int(m.group(1))
            pt = os.path.join(b.ASSETS, "person.txt")
            if not os.path.isfile(pt):
                continue
            with open(pt, encoding="utf-8", errors="ignore") as pf:
                for i, pl in enumerate(pf, start=1):
                    if i == lineno:
                        q = pl.rstrip("\n").split("\t")
                        if q and q[0].strip():
                            target[p[0].strip()] = q[0].strip()
                        break
    l1_names: dict[str, tuple[str, list[str]]] = {}
    with open(PERSON_L1_TXT, encoding="utf-8", errors="ignore") as f:
        f.readline()
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) >= 2 and p[0].strip():
                aliases = [a for a in p[2].split("、") if a] if len(p) > 2 else []
                l1_names[p[0].strip()] = (p[1].strip(), aliases)
    for l1_id, owner in target.items():
        if l1_id not in l1_names:
            continue
        name, aliases = l1_names[l1_id]
        for surf in [name] + aliases:
            if surf and b._valid_person_surface(surf):
                person_surf.setdefault(surf, owner)
                person_surf.setdefault(b.norm(surf), owner)


def load_office_name_table() -> tuple[dict[str, dict], dict[str, str]]:
    """读 office_name.tsv → (name→row dict, alias→canonical name)。只读不覆写。"""
    by_name: dict[str, dict] = {}
    alias_to_name: dict[str, str] = {}
    if not os.path.exists(OUT_OFFICE_NAME):
        return by_name, alias_to_name
    with open(OUT_OFFICE_NAME, encoding="utf-8", errors="ignore") as f:
        f.readline()
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if not p or not p[0].strip():
                continue
            row = {"name": p[0].strip(),
                   "aliases": p[1].strip() if len(p) > 1 else "",
                   "agency": p[2].strip() if len(p) > 2 else "",
                   "rank": p[3].strip() if len(p) > 3 else "",
                   "class": p[4].strip() if len(p) > 4 else "",
                   "new_office": p[5].strip() if len(p) > 5 else "0",
                   "source_book": p[6].strip() if len(p) > 6 else ""}
            by_name[row["name"]] = row
            for a in row["aliases"].split("、"):
                if a:
                    alias_to_name[a] = row["name"]
    return by_name, alias_to_name


def parse_unres_row(p: list[str]) -> dict:
    return {"person": p[0].strip(), "office": p[1].strip(), "act": p[2].strip(),
            "year": p[3].strip(), "book": p[4].strip(), "line": int(p[5]),
            "reason": p[6].strip(), "excerpt": p[7].strip() if len(p) > 7 else ""}


def _norm_ws(s: str) -> str:
    return re.sub(r"\s", "", s)


def excerpt_in_line(line: str, excerpt: str) -> bool:
    if not excerpt:
        return True
    return _norm_ws(excerpt) in _norm_ws(line)


def split_clauses(line: str) -> list[tuple[str, int]]:
    out: list[tuple[str, int]] = []
    last = 0
    for m in b.CLAUSE_SPLIT.finditer(line):
        if m.start() > last:
            out.append((line[last:m.start()], last))
        last = m.end()
    if last < len(line):
        out.append((line[last:], last))
    return out


class Converger:
    def __init__(self) -> None:
        self.person_surf, self.canonical, _alias = b.load_person_roster()
        self.meta = load_person_meta()
        attach_l1_bridge(self.person_surf, self.meta)
        self.ambiguous = b.load_ambiguous_names()
        self.office_names = b.load_office()
        self.office_lengths = sorted({len(s) for s in self.office_names if len(s) >= 2},
                                     reverse=True)
        self.person_lengths = sorted({len(s) for s in self.person_surf if len(s) >= 2},
                                     reverse=True)
        self.eras = b.load_eras()
        self.office_by_name, self.alias_to_name = load_office_name_table()
        self.books = BookLines()
        # 行级分析缓存：(book, line) → {persons, offices, clauses, pairs}
        self.line_analysis: dict[tuple[str, int], dict] = {}
        self.stats = {"converged": 0, "retained": 0,
                      "by_reason": {}, "by_subreason": {}}

    # ---- 行级分析（同书同行只算一次）----
    def analyze_line(self, book: str, lineno: int) -> dict | None:
        key = (book, lineno)
        if key in self.line_analysis:
            return self.line_analysis[key]
        lines = self.books.get(book)
        if lines is None or not (1 <= lineno <= len(lines)):
            self.line_analysis[key] = None
            return None
        line = lines[lineno - 1]
        clauses = split_clauses(line)
        persons = b.match_terms(line, self.person_surf, self.person_lengths)
        offices = b.match_terms(line, self.office_names, self.office_lengths)
        pairs = self._detect_pairs(clauses)
        analysis = {"line": line, "clauses": clauses, "persons": persons,
                    "offices": offices, "pairs": pairs}
        self.line_analysis[key] = analysis
        return analysis

    def _detect_pairs(self, clauses: list[tuple[str, int]]) -> list[dict]:
        pairs: list[dict] = []
        for clause, cstart in clauses:
            for act_ch in STRICT_ACTS:
                start = 0
                while True:
                    i = clause.find(act_ch, start)
                    if i < 0:
                        break
                    start = i + 1
                    oh = None
                    skip = 1
                    while skip <= 2:
                        oh = b.office_at(clause, i + skip, self.office_names,
                                         self.office_lengths)
                        if oh:
                            break
                        skip += 1
                    if oh:
                        pairs.append({"act": STRICT_CANON[act_ch],
                                      "vstart": i + cstart, "vend": oh[1] + cstart,
                                      "office": oh[2],
                                      "ospan": (oh[0] + cstart, oh[1] + cstart),
                                      "adjacent": skip == 1, "synonym": False})
            zg = b.RE_ZUGUAN.search(clause)
            if zg:
                off = next((o for o in b.match_terms(clause, self.office_names,
                                                      self.office_lengths)), None)
                ospan = (off[0] + cstart, off[1] + cstart) if off else (-1, -1)
                pairs.append({"act": b.ACT_ZUGUAN, "vstart": zg.start() + cstart,
                              "vend": zg.end() + cstart,
                              "office": off[2] if off else "", "ospan": ospan,
                              "adjacent": True, "synonym": False})
        return pairs

    def _clause_cooccur(self, an: dict) -> list[dict]:
        """同小句「动作—官名」相邻对 + 官前主语（与 builder 配对同口径）。

        为什么必须同小句且动作邻官：史传/回目一行内多人多官，跨小句就近取人
        会把别句主语配到本句官名；知/守/行/领 等多义字小句内出现不等于任免义，
        须紧邻官名才算动作线索。
        """
        out: list[dict] = []
        for clause, cstart in an["clauses"]:
            ps = b.match_terms(clause, self.person_surf, self.person_lengths)
            os_ = b.match_terms(clause, self.office_names, self.office_lengths)
            if not ps or not os_:
                continue
            pairs: list[tuple[str, str, tuple[int, int]]] = []
            for act_ch in STRICT_ACTS:
                start = 0
                while True:
                    i = clause.find(act_ch, start)
                    if i < 0:
                        break
                    start = i + 1
                    oh = None
                    for skip in (1, 2):
                        oh = b.office_at(clause, i + skip, self.office_names,
                                         self.office_lengths)
                        if oh:
                            break
                    if oh:
                        pairs.append((oh[2], STRICT_CANON[act_ch],
                                      (oh[0] + cstart, oh[1] + cstart),
                                      i + cstart))
            if b.RE_ZUGUAN.search(clause):
                pairs.append((os_[0][2], b.ACT_ZUGUAN,
                              (os_[0][0] + cstart, os_[0][1] + cstart), -1))
            # 只保留强任命动词对；多义动词对不进二筛候选。
            pairs = [t for t in pairs if t[1] in CLEAR_ACTS]
            if not pairs:
                continue
            for office_name, act, ospan, vstart in pairs:
                o = next((x for x in os_ if x[2] == office_name), None)
                if o is None:
                    continue
                p = next((x for x in ps if x[1] <= o[0] + 1), None)
                if p is None:
                    continue
                # 人名须先于（或紧邻）任命动词；动词之后出现的人不做主语。
                if vstart >= 0 and p[0] > vstart + 1:
                    continue
                out.append({"person": p, "office": o, "act": act,
                            "vstart": vstart, "cstart": cstart, "clause": clause})
        return out

    @staticmethod
    def _locate_surface(line: str, surf: str) -> tuple[int, int]:
        """在原文行定位人名字面区间；找不到返回 (-1,-1)，不编造偏移。"""
        i = line.find(surf)
        if i >= 0:
            return i, i + len(surf)
        i = line.find(b.norm(surf))
        if i >= 0:
            return i, i + len(b.norm(surf))
        return -1, -1

    # ---- 候选主语选取 ----
    @staticmethod
    def _nearest_before(persons: list[tuple], vstart: int) -> tuple | None:
        before = [p for p in persons if p[1] <= vstart + 1]
        return before[-1] if before else None

    def _owner_valid(self, surf: str, owner: str) -> bool:
        if not surf or not b._valid_person_surface(surf):
            return False
        if owner in self.ambiguous:
            return False
        return True

    def _person_ok(self, surf: str, owner: str, line: str) -> bool:
        """人名二筛闸门：名册本名，或三字以上字面；二字面须有段内佐证。"""
        if not self._owner_valid(surf, owner):
            return False
        if owner in self.canonical:
            return True
        if len(surf) >= 3:
            return True
        return bool(b.KIN_RE.search(line) or b.PLACE_RE.search(line)
                    or b.STYLE_RE.search(line))

    def _dynasty_compatible(self, owner: str, dynasty: set[str]) -> bool:
        if not dynasty:
            return True
        meta = self.meta.get(owner)
        if not meta or not meta["country"]:
            return True  # 缺国别不过滤，避免误杀
        return any(d in meta["country"] for d in dynasty)

    # ---- 主表记录装配 ----
    def _make_main(self, surf: str, owner: str, pspan: tuple[int, int],
                   office: str, ospan: tuple[int, int], act: str, year,
                   book: str, lineno: int, line: str, vstart: int, vend: int,
                   adjacent: bool) -> dict:
        excerpt = b.clip_excerpt(line, vstart, vend)
        char_off = line.find(excerpt) if excerpt else -1
        conf = "high" if adjacent and act in b.ACTS else "medium"
        return {"person": surf, "person_id": owner, "person_span": list(pspan),
                "office": office, "office_span": list(ospan), "act": act,
                "year": year if year not in (None, "") else "", "book": book,
                "line": lineno, "excerpt": excerpt, "confidence": conf,
                "char_off": char_off}

    def _gate_ok(self, rec: dict) -> bool:
        """主表硬闸：人挂名册、官挂 entity/office.tsv、动作合法、年份可整。"""
        if not rec["person"] or not rec["act"]:
            return False
        if not rec["office"] and rec["act"] != b.ACT_ZUGUAN:
            return False
        if rec["act"] not in (set(b.ACTS) | {b.ACT_ZUGUAN}):
            return False
        if rec["person_id"] in self.ambiguous:
            return False
        if rec["office"] and rec["office"] not in self.office_names:
            return False
        if rec["year"]:
            try:
                int(rec["year"])
            except ValueError:
                return False
        return True

    # ---- 五类分头判定 ----
    def converge_row(self, row: dict) -> tuple[dict | None, str | None]:
        """返回 (主表记录|None, 留存子原因|None)；二者必有其一。"""
        book, lineno = row["book"], row["line"]
        analysis = self.analyze_line(book, lineno)
        # 锚点不可解析：分包 / 行号漂移。
        if analysis is None:
            lines = self.books.get(book)
            sub = "该行被分包" if lines is None else "行号漂移"
            return None, sub
        line = analysis["line"]
        if not excerpt_in_line(line, row["excerpt"]):
            return None, "行号漂移"

        reason = row["reason"]
        # 兼容旧账：reason 已带子原因前缀时剥出主类。
        main_reason = reason.split("·", 1)[0]
        if main_reason not in SUBREASONS:
            main_reason = reason

        if main_reason == b.R_AMBIG:
            return self._converge_ambig(row, analysis)
        if main_reason == b.R_PERSON:
            return self._converge_person(row, analysis)
        if main_reason == b.R_OFFICE:
            return self._converge_office(row, analysis)
        if main_reason == b.R_ANCHOR:
            return self._converge_anchor(row, analysis)
        if main_reason == b.R_TIME:
            return self._converge_time(row, analysis)
        return None, "异名表缺"

    def _window(self, line: str, excerpt: str) -> str:
        pos = line.find(excerpt)
        if pos < 0:
            pos = _norm_ws(line).find(_norm_ws(excerpt))
        if pos < 0:
            return line
        return line[max(0, pos - WINDOW):pos + len(excerpt) + WINDOW]

    def _converge_ambig(self, row: dict, an: dict) -> tuple[dict | None, str | None]:
        line, clauses, persons, pairs = an["line"], an["clauses"], an["persons"], an["pairs"]
        dynasty = b.detect_dynasty(line)
        year, _ = b.parse_year(line, self.eras, dynasty)

        if pairs:
            for pair in pairs:
                if pair["act"] not in CLEAR_ACTS:
                    continue
                owner_hit = self._nearest_before(persons, pair["vstart"])
                if owner_hit is None:
                    # 承前一小句找人（跨小句回指，仍在本行内可取锚）。
                    ci = next((i for i, (c, cs) in enumerate(clauses)
                               if cs <= pair["vstart"] < cs + len(c)), 0)
                    if ci > 0:
                        prev_text, prev_start = clauses[ci - 1]
                        prev_persons = b.match_terms(prev_text, self.person_surf,
                                                     self.person_lengths)
                        if len(prev_persons) == 1:
                            owner_hit = (prev_persons[0][0] + prev_start,
                                         prev_persons[0][1] + prev_start,
                                         prev_persons[0][2], prev_persons[0][3])
                if owner_hit is None:
                    continue
                surf, owner = owner_hit[2], owner_hit[3]
                if not self._person_ok(surf, owner, line):
                    continue
                rec = self._make_main(surf, owner, (owner_hit[0], owner_hit[1]),
                                      pair["office"], pair["ospan"], pair["act"], year,
                                      row["book"], row["line"], line,
                                      pair["vstart"], pair["vend"], pair["adjacent"])
                if self._gate_ok(rec):
                    return rec, None
            # 有动作+官名对，但本行取不到合法主语。
            if persons:
                return None, "跨句指代"
            return None, "前后文无主语"

        # 无动作-官名对：动作词多义（有提示字但搭不上官名）/ 跨句指代（本行无动作线索）。
        if any(ch in line for ch in STRICT_ACTS):
            return None, "动作词多义"
        return None, "跨句指代"

    def _converge_person(self, row: dict, an: dict) -> tuple[dict | None, str | None]:
        line = an["line"]
        dynasty = b.detect_dynasty(line)
        year, _ = b.parse_year(line, self.eras, dynasty)
        # 同小句强任命动词 + 官名共现；纯称谓提及（王元帅/老将军）不算任免记录。
        co = self._clause_cooccur(an)

        owner_hit = None
        office = ""
        act = row["act"] if row["act"] in CLEAR_ACTS else ""
        if row["person"]:
            owner = self.person_surf.get(row["person"]) or \
                self.person_surf.get(b.norm(row["person"]))
            if owner:
                # 必须在本行强任命小句的人官共现对里命中；行内无共现不接受定位回补。
                hit = next((c for c in co
                            if c["person"][2] == row["person"]
                            or c["person"][2] == b.norm(row["person"])), None)
                if hit is None:
                    return None, "无共现"
                owner_hit = hit["person"]
                office = hit["office"][2]
                act = hit["act"]

        if owner_hit is None:
            if len(co) == 1:
                owner_hit, office, act = co[0]["person"], co[0]["office"][2], co[0]["act"]
            elif len(co) > 1:
                owners: dict[str, dict] = {}
                for e in co:
                    if self._owner_valid(e["person"][2], e["person"][3]):
                        owners.setdefault(e["person"][3], e)
                if dynasty:
                    dyn = {o: e for o, e in owners.items()
                           if self._dynasty_compatible(o, dynasty)}
                    if dyn:
                        owners = dyn
                if len(owners) == 1:
                    e = next(iter(owners.values()))
                    owner_hit, office, act = e["person"], e["office"][2], e["act"]
                elif len(owners) > 1:
                    if not dynasty:
                        return None, "无朝代"
                    if not row["office"]:
                        return None, "无共现"
                    return None, "同名>2解"

        if owner_hit is None:
            return None, "无共现"

        surf, owner = owner_hit[2], owner_hit[3]
        if owner in self.ambiguous:
            return None, "同名>2解"
        if not self._person_ok(surf, owner, line):
            return None, "无共现"
        if not act:
            return None, "无共现"

        if not office:
            return None, "无共现"

        pspan = (owner_hit[0], owner_hit[1]) if owner_hit[0] >= 0 else (-1, -1)
        ospan = next(((o[0], o[1]) for o in an["offices"] if o[2] == office),
                      (-1, -1))
        vstart = pspan[0] if pspan[0] >= 0 else 0
        vend = ospan[1] if ospan[1] >= 0 else len(line)
        rec = self._make_main(surf, owner, pspan, office, ospan, act,
                              year, row["book"], row["line"], line, vstart, vend, True)
        if self._gate_ok(rec):
            return rec, None
        return None, "同名>2解"

    def _converge_office(self, row: dict, an: dict) -> tuple[dict | None, str | None]:
        line, offices = an["line"], an["offices"]
        tok = row["office"]
        canon = None
        if tok in self.office_names or b.norm(tok) in self.office_names:
            canon = tok
        elif tok in self.office_by_name:
            canon = self.office_by_name[tok]["name"]
        elif tok in self.alias_to_name:
            canon = self.alias_to_name[tok]

        if canon and (canon in self.office_names or b.norm(canon) in self.office_names):
            # 人名侧须与官名同小句共现、有任命动词线索且挂名册，否则主表闸过不了。
            co = [c for c in self._clause_cooccur(an) if c["act"]]
            entry = next((c for c in co if c["office"][2] == canon), None)
            if entry is None:
                return None, "异名表缺"
            owner_hit = entry["person"]
            if not self._person_ok(owner_hit[2], owner_hit[3], line):
                return None, "异名表缺"
            dynasty = b.detect_dynasty(line)
            year, _ = b.parse_year(line, self.eras, dynasty)
            ospan = (entry["office"][0], entry["office"][1])
            rec = self._make_main(owner_hit[2], owner_hit[3],
                                  (owner_hit[0], owner_hit[1]), canon, ospan,
                                  entry["act"], year,
                                  row["book"], row["line"], line,
                                  owner_hit[0], ospan[1], True)
            if self._gate_ok(rec):
                return rec, None
            return None, "异名表缺"

        # 回挂不到：按官名表缺口细分。
        info = self.office_by_name.get(tok)
        if info:
            if not info["rank"]:
                return None, "品级缺"
            if not info["agency"]:
                return None, "机构缺"
        return None, "异名表缺"

    def _converge_anchor(self, row: dict, an: dict) -> tuple[dict | None, str | None]:
        line, offices = an["line"], an["offices"]
        if not offices:
            return None, "原文该行无官名"
        co = [c for c in self._clause_cooccur(an) if c["act"]]
        if not co:
            return None, "行号漂移"
        # 取离摘录位置最近的同小句共现对，避免回目/长传跨句误配。
        pos = line.find(row["excerpt"])
        pos = pos if pos >= 0 else 0
        entry = min(co, key=lambda c: abs(c["cstart"] - pos))
        owner_hit = entry["person"]
        if not self._person_ok(owner_hit[2], owner_hit[3], line):
            return None, "行号漂移"
        dynasty = b.detect_dynasty(line)
        year, _ = b.parse_year(line, self.eras, dynasty)
        off = entry["office"]
        rec = self._make_main(owner_hit[2], owner_hit[3],
                              (owner_hit[0], owner_hit[1]), off[2], (off[0], off[1]),
                              entry["act"], year,
                              row["book"], row["line"], line,
                              owner_hit[0], off[1], True)
        if self._gate_ok(rec):
            return rec, None
        return None, "行号漂移"

    def _converge_time(self, row: dict, an: dict) -> tuple[dict | None, str | None]:
        line = an["line"]
        dynasty = b.detect_dynasty(line)
        year, reason = b.parse_year(line, self.eras, dynasty)
        if year is None:
            if RE_GANZHI.search(line):
                return None, "干支不可折算"
            if reason:
                return None, "年号跨朝歧义"
            return None, "上下文无年号"

        # 年份抽到了：人/官/动作仍须同小句共现并过硬闸，过不了按对应缺口留存。
        co = self._clause_cooccur(an)
        surf = row["person"]
        owner = self.person_surf.get(surf) or self.person_surf.get(b.norm(surf)) if surf else None
        office = row["office"] if row["office"] in self.office_names else ""
        act = row["act"] if row["act"] in CLEAR_ACTS else ""
        entry = next((c for c in co if not surf or c["person"][2] == surf), None)
        if entry is not None:
            owner_hit = entry["person"]
            office = entry["office"][2]
            act = entry["act"] or act
        else:
            owner_hit = None
        if not owner or not office or not act:
            return None, "上下文无年号" if not reason else "年号跨朝歧义"
        if owner_hit is None:
            ps, pe = self._locate_surface(line, surf)
            owner_hit = (ps, pe, surf, owner)
        if not self._person_ok(surf, owner, line):
            return None, "年号跨朝歧义"
        ospan = next(((o[0], o[1]) for o in an["offices"] if o[2] == office),
                      (-1, -1))
        rec = self._make_main(surf, owner, (owner_hit[0], owner_hit[1]), office, ospan,
                              act, year, row["book"], row["line"], line,
                              owner_hit[0], ospan[1] if ospan[1] >= 0 else len(line), True)
        if self._gate_ok(rec):
            return rec, None
        return None, "年号跨朝歧义"


# ---- 落盘装配 -----------------------------------------------------------------

def _main_key(r: dict) -> tuple:
    return (r["book"], r["line"], r["person"], r["office"], r["act"], r["excerpt"])


def load_existing() -> tuple[list[dict], list[dict], dict]:
    """读既有主表 + 索引（1:1 对齐，首轮已校验）；返回 (主表行, 索引条目, offices)。"""
    rows: list[dict] = []
    entries: list[dict] = []
    offices: dict = {}
    if os.path.exists(OUT_INDEX):
        with open(OUT_INDEX, encoding="utf-8") as f:
            idx = json.load(f)
        entries = idx.get("entries", [])
        offices = idx.get("offices", {})
    if os.path.exists(OUT_MAIN):
        with open(OUT_MAIN, encoding="utf-8") as f:
            for ln in f:
                if not ln.strip() or ln.startswith("#"):
                    continue
                p = ln.rstrip("\n").split("\t")
                rows.append({"person": p[0], "office": p[1], "act": p[2],
                             "year": p[3], "book": p[4], "line": int(p[5]),
                             "excerpt": p[6], "confidence": p[7]})
    for r, e in zip(rows, entries):
        r["_entry"] = e
    return rows, entries, offices


def load_unresolved() -> list[dict]:
    rows: list[dict] = []
    if not os.path.exists(OUT_UNRES):
        return rows
    with open(OUT_UNRES, encoding="utf-8") as f:
        f.readline()
        for ln in f:
            if not ln.strip() or ln.startswith("#"):
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 8:
                continue
            rows.append(parse_unres_row(p))
    return rows


def run(write: bool = True) -> dict:
    conv = Converger()
    existing, _entries, offices = load_existing()
    unres = load_unresolved()
    pre_main = len(existing)
    pre_unres = len(unres)

    seen_keys = {_main_key(r) for r in existing}
    new_main: list[dict] = []
    retained: list[dict] = []

    for row in unres:
        rec, sub = conv.converge_row(row)
        if rec is not None:
            key = _main_key(rec)
            if key in seen_keys:
                continue  # 与既有主表重复，不重复入账
            seen_keys.add(key)
            new_main.append(rec)
            conv.stats["converged"] += 1
        else:
            main_reason = row["reason"].split("·", 1)[0]
            if main_reason not in SUBREASONS:
                main_reason = row["reason"]
            reason_tag = "%s·%s" % (main_reason, sub)
            retained.append({**row, "reason": reason_tag})
            conv.stats["retained"] += 1
            conv.stats["by_reason"][main_reason] = \
                conv.stats["by_reason"].get(main_reason, 0) + 1
            conv.stats["by_subreason"][reason_tag] = \
                conv.stats["by_subreason"].get(reason_tag, 0) + 1

    # 守恒自检：收敛入表 + 留存未解 == 收敛前未解总数。
    total = pre_unres
    assert conv.stats["converged"] + conv.stats["retained"] == total, \
        "守恒失败：入表 %d + 留存 %d ≠ 收敛前 %d" % (
            conv.stats["converged"], conv.stats["retained"], total)

    merged = existing + new_main
    merged.sort(key=lambda r: (r["book"], r["line"], r["person"],
                               r["office"], r["act"]))
    retained.sort(key=lambda r: (r["book"], r["line"], r["reason"],
                                 r["person"], r["office"], r["excerpt"]))

    holders = b.build_holders(merged)

    # 索引条目：既有条目随既有主表保留；新条目按装配记录生成。
    def _idx_key(r: dict) -> tuple:
        return (r["book"], r["line"], r["person"], r["office"], r["act"])

    existing_entry_map = {_idx_key(r): r["_entry"] for r in existing
                          if "_entry" in r}
    new_entries = [{
        "book": r["book"], "line": r["line"], "person": r["person"],
        "person_id": r["person_id"], "person_offset": r["person_span"],
        "office": r["office"], "office_offset": r["office_span"],
        "char_offset": r["char_off"], "act": r["act"],
        "year": r["year"] if r["year"] not in (None, "") else "",
    } for r in new_main]
    new_entry_map = {_idx_key(r): e for r, e in zip(new_main, new_entries)}
    # 主表与索引同序：按主表排序键重排既有条目。
    index_entries: list[dict] = []
    for r in merged:
        e = existing_entry_map.get(_idx_key(r)) or new_entry_map.get(_idx_key(r))
        if e is not None:
            index_entries.append(e)
    index = {"schemaVersion": 1, "generator": "build-person-office.py",
             "entryCount": len(index_entries), "entries": index_entries,
             "offices": offices}

    main_text = b.render_main(merged)
    holder_text = b.render_holders(holders)
    unres_text = b.render_unres(retained)
    index_text = json.dumps(index, ensure_ascii=False, indent=1) + "\n"

    stats = {"preMainRows": pre_main, "preUnresolvedRows": pre_unres,
             "converged": conv.stats["converged"], "retained": conv.stats["retained"],
             "bySubreason": dict(sorted(conv.stats["by_subreason"].items()))}

    print("收敛：入表 %d / 留存 %d / 守恒 %d == %d"
          % (stats["converged"], stats["retained"],
             stats["converged"] + stats["retained"], pre_unres))
    for tag, n in sorted(stats["bySubreason"].items()):
        print("  · %s：%d" % (tag, n))

    if not write:
        return stats

    b._write_text(OUT_MAIN, main_text)
    b._write_text(OUT_HOLDERS, holder_text)
    b._write_text(OUT_UNRES, unres_text)
    b._write_text(OUT_INDEX, index_text)

    artifacts = {
        "people/person_office.tsv": _sha256_file(OUT_MAIN),
        "people/office_holders.tsv": _sha256_file(OUT_HOLDERS),
        "people/office_index.json": _sha256_file(OUT_INDEX),
        "_unresolved/_person_office_unresolved.tsv": _sha256_file(OUT_UNRES),
    }
    state = {"schemaVersion": 1, "generator": "converge-person-office.py",
             **stats, "artifacts": artifacts}
    tmp = STATE_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(state, f, ensure_ascii=False, indent=1)
        f.write("\n")
    os.replace(tmp, STATE_FILE)
    print("WRITE: 主表 / 持有人聚合 / 未解账(下划线前缀) / 双锚索引 / 收敛状态 已落盘")
    return stats


if __name__ == "__main__":
    sys.exit(0 if run(write="--dry-run" not in sys.argv) else 0)
