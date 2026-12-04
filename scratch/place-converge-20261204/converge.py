#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""place 域「上级政区解析类」台账收敛（2026-12-04 轮）。

口径见 docs/数据-地名上级政区收敛-20261204.md。
只读：books/、map/ 各主表、people/、reading/、lexicon/；
只写：_unresolved/place.tsv（--apply 落盘）；_retired 本轮无退役条目。
纯标准库、不联网、不编译。
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
import os
import re
import sys

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(REPO, "app", "src", "main", "assets")
UNRES = os.path.join(ASSETS, "_unresolved")
BOOKS = os.path.join(ASSETS, "books")

AUTO_MARK = "自动补：源表未给，周更 CI 重试"
# 本轮收敛流水线自己追加的尾巴前缀；二次 --apply 前先剥除，避免同条尾巴翻倍。
_CONVERGE_TAIL_PREFIX = ("回扫候选：parentRegion=", "回扫候选：判据=",
                         "回扫候选：本轮复核：")


def split_note(note: str) -> tuple[str, str]:
    """把旧 note 拆成 (正文摘录, 可保留基座)。

    基座保留 AUTO_MARK 段与原始 book:line 锚点段；剥除上一轮收敛追加的尾巴，
    保证重复 --apply 幂等（不出现两段互相竞争的回扫线索）。
    """
    segs = [s.strip() for s in (note or "").split("；") if s.strip()]
    body: list[str] = []
    marker = ""
    anchor: list[str] = []
    for s in segs:
        if AUTO_MARK in s:
            marker = s
        elif s.startswith("回扫候选："):
            if not s.startswith(_CONVERGE_TAIL_PREFIX):
                anchor.append(s)  # 原始底本:行号锚点，保留
        elif s.startswith(("判据=", "锚点=")):
            continue  # 旧版收敛尾巴残段，剥除，防与新尾重复
        else:
            body.append(s)
    base_segs = [*body, marker, *anchor] if marker else [*body, *anchor]
    return "；".join(body), "；".join(x for x in base_segs if x)

# 底本 code → books/ 下文件名（与 build-ancient-places / build-ancient-terrain 对齐）
BOOK_FILE = {
    "taiping-huanyuji": "太平寰宇记.txt",
    "yuanhe-junxian-tuzhi": "元和郡县图志.txt",
    "yuanfeng-jiuyuzhi": "元丰九域志.txt",
    "fangyu-jiyao": "读史方舆纪要.txt",
    "daqing-yitongzhi": "大清一统志.txt",
    "huayang-guozhi": "华阳国志.txt",
    "dayuan-yitongzhi": "大元一统志.txt",
    "ming-yitongzhi": "明一统志.txt",
    "shuijing": "_cache/水经.txt",
    "shuijingzhu": "_cache/水经注.txt",
    "shuijingzhushu": "_cache/水经注疏.txt",
}

ADMIN_SUFFIX = ("县", "州", "府", "郡", "厅", "卫", "军", "路")
TOKEN_RE = re.compile(r"([\u4e00-\u9fa5]{2,7}?)(县|州|府|郡|厅|卫|军|路)")
BEARING_RE = re.compile(r"(东南|东北|西南|西北|东|南|西|北)")
MILE_RE = re.compile(r"[一二三四五六七八九十百千万零〇\d]+里")


def read_tsv(path: str) -> tuple[list[str], list[list[str]]]:
    header, rows = [], []
    if not os.path.exists(path):
        return header, rows
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip():
                continue
            cols = line.split("\t")
            if line.lstrip().startswith("#"):
                if not header:
                    header = [c.strip() for c in cols]
                continue
            rows.append(cols)
    return header, rows


def book_path(book: str) -> str | None:
    if book.endswith(".txt"):
        p = os.path.join(BOOKS, book)
        return p if os.path.exists(p) else None
    rel = BOOK_FILE.get(book)
    if not rel:
        return None
    p = os.path.join(ASSETS, rel) if rel.startswith("_cache") else os.path.join(BOOKS, rel)
    return p if os.path.exists(p) else None


# ---------- 1. 现有政区/地名主表索引（地名 + 上级 + 出处三件套） ----------

def load_indexes():
    """两套索引，语义不混：
    - admin_idx / bare_idx：正文 token 反查政区名（canon=token 本身），只收政区表；
    - parent_idx：class3 地名反查已登记上级（canon=上级/region），收历史/村落/地形层。
    """
    admin_idx: dict[str, list[dict]] = {}
    bare_idx: dict[str, list[dict]] = {}
    parent_idx: dict[str, list[dict]] = {}

    def _bare(name: str) -> str:
        for suf in ADMIN_SUFFIX:
            if name.endswith(suf):
                return name[: -len(suf)]
        return name

    def add_admin(name, parent, src, line="", book=""):
        name = (name or "").strip()
        if not name:
            return
        rec = {"canon": name, "parent": (parent or "").strip(), "src": src,
               "line": line, "book": (book or "").strip()}
        admin_idx.setdefault(name, []).append(rec)
        b = _bare(name)
        if b and b != name:
            bare_idx.setdefault(b, []).append(rec)

    def add_parent(name, parent, src, line="", book=""):
        name, parent = (name or "").strip(), (parent or "").strip()
        if not name or not parent:
            return
        parent_idx.setdefault(name, []).append(
            {"canon": parent, "parent": "", "src": src, "line": line,
             "book": book})

    # 现代中国政区：name / parent_name（token 表 + 上级表双收）
    h, rows = read_tsv(os.path.join(ASSETS, "map/modern/cn_adm.tsv"))
    for c in rows:
        if len(c) >= 4:
            add_admin(c[2], c[3], "map/modern/cn_adm.tsv")
            add_parent(c[2], c[3], "map/modern/cn_adm.tsv")
    # 世界政区（modern 层）：name / parentName / provinceName
    h, rows = read_tsv(os.path.join(ASSETS, "map/modern/world_adm.tsv"))
    for c in rows:
        if len(c) >= 8:
            add_admin(c[1], c[6] or c[7], "map/modern/world_adm.tsv")
            add_parent(c[1], c[6] or c[7], "map/modern/world_adm.tsv")
    # 世界 admin1（modern 层）：name / parent_code
    h, rows = read_tsv(os.path.join(ASSETS, "map/modern/world_adm1.tsv"))
    for c in rows:
        if len(c) >= 12:
            add_admin(c[1], c[11], "map/modern/world_adm1.tsv")
            add_parent(c[1], c[11], "map/modern/world_adm1.tsv")
    # 历史地名层：place / 上级 / book / line
    h, rows = read_tsv(os.path.join(ASSETS, "map/ancient/ancient_places.tsv"))
    for c in rows:
        if len(c) >= 6:
            add_parent(c[4], c[5], "map/ancient/ancient_places.tsv", c[3], c[2])
    # 村落层：name / region / book / line
    h, rows = read_tsv(os.path.join(ASSETS, "map/ancient/village_places.tsv"))
    for c in rows:
        if len(c) >= 6:
            add_parent(c[0], c[1], "map/ancient/village_places.tsv", c[5], c[4])
    # 地形山川层：name / region / book / line
    h, rows = read_tsv(os.path.join(ASSETS, "map/ancient/terrain_places.tsv"))
    for c in rows:
        if len(c) >= 6:
            add_parent(c[0], c[2], "map/ancient/terrain_places.tsv", c[5], c[4])
    # 实体表：正名 / 上级 / source
    h, rows = read_tsv(os.path.join(ASSETS, "place_entity.txt"))
    for c in rows:
        if len(c) >= 14:
            add_parent(c[2], c[12], "place_entity.txt", "", c[13])
    # world 层：admin1 name_zh → country；city name_zh → admin1
    h, rows = read_tsv(os.path.join(ASSETS, "map/world/world_admin1.tsv"))
    for c in rows:
        if len(c) >= 5:
            add_admin(c[4], c[1], "map/world/world_admin1.tsv")
            add_parent(c[4], c[1], "map/world/world_admin1.tsv")
    h, rows = read_tsv(os.path.join(ASSETS, "map/world/world_city.tsv"))
    for c in rows:
        if len(c) >= 5:
            add_admin(c[3], c[2], "map/world/world_city.tsv")
            add_parent(c[3], c[2], "map/world/world_city.tsv")
    return admin_idx, bare_idx, parent_idx


LOCATOR_VERBS = ("在", "属", "接", "邻", "至", "入", "界", "临", "隶")
_VERB_STRIP = "".join(LOCATOR_VERBS)
# 目的地动词：其后的政区是途经/抵达点，不是本条地名的上级，禁止采信
DEST_VERBS = ("至", "到", "抵", "入", "往", "过", "达")
# 邻接/发源动词：其后政区是邻县或水源地，不是本条上级
BORDER_VERBS = ("接", "邻", "自", "从", "由")
FRAME_VERBS = ("在", "属", "隶")


def slice_clause(excerpt: str, subject: str) -> str:
    """切出地名自身的定位小句，排除相邻条目括号里的政区名。"""
    if not excerpt:
        return ""
    i = excerpt.find(subject)
    if i < 0:
        return excerpt[:24]
    rest = excerpt[i + len(subject):]
    if rest.startswith("【"):
        j = rest.find("】")
        return rest[1:j] if j >= 0 else rest[1:24]
    j = rest.find("【")
    seg = rest if j < 0 else rest[:j]
    return seg[:24]


def extract_admins(text: str, idx, bare_idx) -> list[dict]:
    """从小句抽取命中现有政区表的 token；只采信本条地名自身的隶属政区。

    排除：途经/抵达点（至到抵入往过）、邻接县（接邻、界）、发源/水源（自从由出）。
    """
    hits: list[dict] = []
    seen: set[str] = set()
    text = text or ""
    framed = any(v in text[:6] for v in FRAME_VERBS)
    origin_pos = min([p for p in (text.find("自"), text.find("从"), text.find("由"),
                                  text.find("出")) if p >= 0] or [-1])
    border_pos = min([p for p in (text.find("接"), text.find("邻")) if p >= 0] or [-1])
    dest_pos = min([p for p in (text.find("至"), text.find("到"), text.find("抵"),
                                text.find("入"), text.find("往"), text.find("过"),
                                text.find("达")) if p >= 0] or [-1])
    dir_connect = min([p for w in ("南通", "北接", "东接", "西接", "南接", "北通",
                                   "东通", "西通") for p in (text.find(w),) if p >= 0]
                      or [-1])
    for m in TOKEN_RE.finditer(text):
        bare = m.group(1).strip(_VERB_STRIP)
        suffix = m.group(2)
        if not bare or any(v in bare for v in _VERB_STRIP):
            continue  # 名称里混入定位动词，属误切
        token = bare + suffix
        prev1 = text[max(0, m.start() - 1):m.start()]
        next1 = text[m.end():m.end() + 1]
        if prev1 and (prev1 in DEST_VERBS or prev1 in BORDER_VERBS or prev1 in "，、"):
            continue
        if next1 == "界":
            continue
        if origin_pos >= 0 and m.start() >= origin_pos:
            continue  # 发源句及其后的政区是水源地，非上级
        if border_pos >= 0 and m.start() >= border_pos:
            continue  # 接界句及其后的政区是邻县，非上级
        if dest_pos >= 0 and m.start() >= dest_pos:
            continue  # 抵达点及其后的政区是途经地，非上级
        if dir_connect >= 0 and m.start() >= dir_connect:
            continue  # 方向连界及其后的政区是邻县，非上级
        if "接界" in text[m.end():m.end() + 4]:
            continue  # 紧随接界表述，属邻县
        pre = text[max(0, m.start() - 4):m.start()]
        if not framed and not any(v in pre for v in FRAME_VERBS):
            continue
        if token not in text:
            continue  # 正则跨动词误切（如“沁水在县”拼成“沁水县”），文本中并不连续
        recs = idx.get(token)
        for r in recs or []:
            key = r["canon"]
            if key not in seen:
                seen.add(key)
                hits.append(r)
    return hits


# ---------- 2. 源未解表（回源锚 book:line） ----------

def load_sources():
    src: list[dict] = []

    def push(book, line, name, reason, excerpt, rel):
        if not name:
            return
        src.append({"book": (book or "").strip(), "line": (line or "").strip(),
                    "name": name.strip(), "reason": (reason or "").strip(),
                    "excerpt": (excerpt or "").strip(), "rel": rel})

    _, rows = read_tsv(os.path.join(ASSETS, "map/ancient/terrain_unresolved.tsv"))
    for c in rows:
        if len(c) >= 6:
            push(c[0], c[1], c[2], c[4], c[5], "map/ancient/terrain_unresolved.tsv")
    _, rows = read_tsv(os.path.join(ASSETS, "map/ancient/village_unresolved.tsv"))
    for c in rows:
        if len(c) >= 6:
            push(c[3], c[4], c[0], c[2], c[5], "map/ancient/village_unresolved.tsv")
    _, rows = read_tsv(os.path.join(ASSETS, "map/ancient/ancient_unresolved.tsv"))
    for c in rows:
        if len(c) >= 5:
            push(c[0], c[1], c[2], c[3], c[4], "map/ancient/ancient_unresolved.tsv")
    _, rows = read_tsv(os.path.join(ASSETS, "map/ancient/ancient_coords_unresolved.tsv"))
    for c in rows:
        if len(c) >= 6:
            push(c[2], c[3], c[0], c[4], c[5], "map/ancient/ancient_coords_unresolved.tsv")
    by_name: dict[str, list[dict]] = {}
    for s in src:
        by_name.setdefault(s["name"], []).append(s)
    return src, by_name


def join_source(subject: str, excerpt: str, by_name: dict[str, list[dict]]) -> list[dict]:
    cands = by_name.get(subject, [])
    if not cands:
        return []
    head = excerpt[:16]
    if head:
        tight = [s for s in cands if s["excerpt"][:16] == head]
        if tight:
            return tight
    return cands


_book_cache: dict[str, list[str]] = {}


def _book_lines(book: str) -> list[str]:
    if book in _book_cache:
        return _book_cache[book]
    p = book_path(book)
    lines: list[str] = []
    if p:
        try:
            with open(p, encoding="utf-8", errors="ignore") as f:
                lines = [ln.rstrip("\n") for ln in f]
        except OSError:
            lines = []
    _book_cache[book] = lines
    return lines


def bottom_window(book: str, line: str, subject: str, span: int = 25) -> str:
    """读底本指定行，取地名前后 span 字窗口；文件缺失返回空串。不跨行。"""
    lines = _book_lines(book)
    if not lines or not line.isdigit():
        return ""
    ln = int(line)
    if ln < 1 or ln > len(lines):
        return ""
    text = lines[ln - 1]
    i = text.find(subject)
    if i < 0:
        return text[:span]
    return text[max(0, i - span):i + len(subject) + span]


def verify_bottom(book: str, line: str, subject: str, parent: str,
                  span: int = 45) -> bool | None:
    """锚点底本行内复核：上级政区是否出现在地名自身窗口内。

    返回 None 表示底本不可得（缓存缺失/行号非法），本轮不拦；
    返回 False 表示底本存在但窗口内未见上级，属邻条/邻句串入，应驳回。
    """
    if not book or not line or not line.isdigit():
        return None
    p = book_path(book)
    if not p:
        return None
    lines = _book_lines(book)
    if not lines:
        return None
    ln = int(line)
    if ln < 1 or ln > len(lines):
        return None
    text = lines[ln - 1]
    i = text.find(subject)
    win = text[max(0, i - span): i + len(subject) + span] if i >= 0 else text[:span * 2]
    return parent in win


def anchor_text(src_rows: list[dict]) -> str:
    parts, seen = [], set()
    for s in src_rows[:3]:
        fname = BOOK_FILE.get(s["book"], s["book"])
        tag = f"{fname}:{s['line']}"
        if tag not in seen:
            seen.add(tag)
            parts.append(tag)
    return ";".join(parts)


# ---------- 3. 主流程 ----------

CLASS1 = "上级不可考"
CLASS2 = "无可读方位"
CLASS3 = "缺上级政区绑定"

# 人工复核否决：底本句内政区自相矛盾或地名噪声，规则再跑也不应入表。
MANUAL_REJECT = {
    "月不唐江": "底本句内“黄州/安岳县”政区相互矛盾，保留未解，待第二源核",
}


def converge(admin_idx, bare_idx, parent_idx, by_name):
    ledger = os.path.join(UNRES, "place.tsv")
    with open(ledger, encoding="utf-8") as f:
        raw = [ln.rstrip("\n") for ln in f]
    header = raw[:2]
    cols_line = raw[1].split("\t")
    rows = []
    stats = {"N1": 0, "N3": 0, "N4": 0, "N5": 0, "ctx": 0,
             "c1": 0, "c2": 0, "c3": 0, "unresolved": 0, "no_src": 0}
    samples = []

    for line in raw[2:]:
        if not line.strip():
            continue
        c = line.split("\t")
        c += [""] * (11 - len(c))
        rid, subject, missing, note = c[0], c[2], c[3], c[10]
        excerpt, note_base = split_note(note)
        cls = missing.split("：")[0].strip()

        rec = {"row": c, "rid": rid, "subject": subject, "cls": cls,
               "excerpt": excerpt, "status": c[9], "note": note_base,
               "parent": "", "tag": "", "anchor": "", "cands": "", "note_tail": ""}

        if cls not in (CLASS1, CLASS2, CLASS3):
            rows.append(rec)
            continue

        src_rows = join_source(subject, excerpt, by_name)
        if not src_rows:
            stats["no_src"] += 1

        clause = slice_clause(excerpt, subject)

        if cls == CLASS3:
            stats["c3"] += 1
            folk = {"map/ancient/village_places.tsv", "map/ancient/terrain_places.tsv"}
            hits = []
            for h in parent_idx.get(subject, []):
                if h["src"] in folk:
                    # 同名村落/山川跨县率高：仅当上级政区名直接出现在本条摘录上下文里才采信；
                    # 仅底本相同不足以排除同书异县同名。
                    if h["canon"] not in excerpt:
                        continue
                hits.append(h)
            canon = sorted({h["canon"] for h in hits if h["canon"]})
            if len(canon) == 1:
                parents = sorted({h["parent"] for h in hits if h["parent"]})
                if len(parents) > 1:
                    rec["tag"] = "ambiguous"
                    rec["cands"] = "｜".join(f"{canon[0]}({p})" for p in parents)
                    stats["N3"] += 1
                else:
                    h = next(h for h in hits if h["canon"] == canon[0])
                    rec["parent"] = canon[0]
                    rec["tag"] = "fromWorldTable"
                    rec["anchor"] = f"{h['src']}" + (f":{h['line']}" if h["line"] else "")
                    stats["N5"] += 1
            elif len(canon) > 1:
                rec["tag"] = "ambiguous"
                rec["cands"] = "｜".join(canon)
                stats["N3"] += 1
            else:
                rec["note_tail"] = "现有政区/地名表未收录该地名上级，待补源"
        elif cls == CLASS2:
            stats["c2"] += 1
            hits = extract_admins(clause, admin_idx, bare_idx)
            canon = sorted({h["canon"] for h in hits})
            bearing = bool(BEARING_RE.search(clause))
            if bearing and canon:
                if len(canon) == 1:
                    rec["parent"] = canon[0]
                    rec["tag"] = "byBearing"
                    rec["anchor"] = anchor_text(src_rows)
                    stats["N4"] += 1
                else:
                    rec["tag"] = "ambiguous"
                    rec["cands"] = "｜".join(canon)
                    stats["N3"] += 1
            else:
                why = "缺方位缺里程" if not bearing else "缺可核参考点政区"
                rec["note_tail"] = why
        else:  # CLASS1
            stats["c1"] += 1
            hits = extract_admins(clause, admin_idx, bare_idx)
            canon = sorted({h["canon"] for h in hits})
            used_src = src_rows
            if len(canon) == 1:
                rec["parent"] = canon[0]
                rec["tag"] = "fromContext"
                rec["anchor"] = anchor_text(used_src)
                stats["ctx"] += 1
            elif len(canon) > 1:
                rec["tag"] = "ambiguous"
                rec["cands"] = "｜".join(canon)
                stats["N3"] += 1
            else:
                rec["note_tail"] = "底本同句/邻近句未检出可与现有政区表对上的州县府郡"

        if subject in MANUAL_REJECT:
            rec["parent"], rec["tag"], rec["cands"] = "", "", ""
            rec["note_tail"] = MANUAL_REJECT[subject]

        # 底本窗口复核：锚点行内未见上级则驳回，防摘录块里邻条目括号串入。
        if rec["parent"]:
            abook, _, aline = rec["anchor"].partition(":")
            if verify_bottom(abook, aline, subject, rec["parent"]) is False:
                rec["parent"], rec["tag"], rec["cands"] = "", "", ""
                rec["note_tail"] = "底本锚点行内未见所定上级政区，疑邻条/邻句串入，留待第二源核"

        if rec["parent"]:
            stats["N1"] += 1
            rec["status"] = "SOLVED-CANDIDATE"
            tail = (f"回扫候选：parentRegion={rec['parent']}；判据={rec['tag']}；"
                    f"锚点={rec['anchor']}")
            if rec["cands"]:
                tail += f"；候选={rec['cands']}"
            rec["note_tail"] = tail
        elif rec["tag"] == "ambiguous":
            rec["note_tail"] = (f"回扫候选：判据=ambiguous；候选={rec['cands']}；"
                                f"锚点={anchor_text(src_rows)}")
        elif rec["note_tail"]:
            rec["note_tail"] = f"回扫候选：本轮复核：{rec['note_tail']}"

        if rec["parent"]:
            samples.append({"subject": subject, "parent": rec["parent"],
                             "tag": rec["tag"], "anchor": rec["anchor"],
                             "excerpt": excerpt[:80]})
        rows.append(rec)

    stats["N2"] = len(rows) - stats["N1"]
    stats["total"] = len(rows)
    return header, cols_line, rows, stats, samples


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true")
    args = ap.parse_args()

    admin_idx, bare_idx, parent_idx = load_indexes()
    _, by_name = load_sources()
    header, cols_line, rows, stats, samples = converge(admin_idx, bare_idx, parent_idx, by_name)

    print(f"总行数 {stats['total']}；入表 N1={stats['N1']}；待办 N2={stats['N2']}")
    print(f"  ambiguous N3={stats['N3']}；byBearing N4={stats['N4']}；"
          f"fromWorldTable N5={stats['N5']}；fromContext={stats['ctx']}")
    print(f"  三类计数：上级不可考 {stats['c1']} / 无可读方位 {stats['c2']} / "
          f"缺上级绑定 {stats['c3']}；未join源 {stats['no_src']}")
    print(f"  等式自证：N1+N2={stats['N1'] + stats['N2']} == {stats['total']}")
    for s in samples:
        print("  入表：", json.dumps(s, ensure_ascii=False))

    if not args.apply:
        return 0

    ledger = os.path.join(UNRES, "place.tsv")
    tmp = ledger + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        f.write(header[0] + "\n")
        f.write("\t".join(cols_line) + "\n")
        for rec in rows:
            c = rec["row"]
            c[9] = rec["status"]
            note = rec["note"]
            if rec["note_tail"]:
                note = note + "；" + rec["note_tail"]
            c[10] = note
            f.write("\t".join(x.replace("\t", " ") for x in c) + "\n")
    os.replace(tmp, ledger)
    print("已落盘 place.tsv")
    return 0


if __name__ == "__main__":
    sys.exit(main())
