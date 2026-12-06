#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · D-02 人物注疏/传记锚点表重建（幂等，离线，可重跑）

输入（只读）：
  app/src/main/assets/person.txt            名册（本名/字号/生/卒/朝代/身份）
  app/src/main/assets/books/ 正史底本        27 部纪传/编年正传底本

输出（本单独占）：
  app/src/main/assets/people/person_bio.tsv  正史列传起句锚点表（14 列契约）
    bio_id  person_id  person_name  corpus_name  bio_type  source_book  chapter
    line  excerpt  summary  era  confidence  src  note

锚点口径：
  - 行正传起句三式：A「名，字 X」/ B「名字 X 也/人」（无标点本）/ C「名者，字 X」；
    D「名者，…人也」仅用于《史记》无「字」句式。
  - 亲属/排行前缀、谱系句「X 生 Y，字…」剔除；前置注家/目录区按首条卷/纪/传标记截断。
  - 名册唯一命中直接锚定；同名多人进入第二键：书→期望朝代（CBDB DYNASTIES 代码集），
    名册候选朝代落入期望集且库内存在同朝记录者唯一命中；多名再以生卒年同年匹配。
  - summary 留空（只落锚点 book:line + excerpt，不抽生平摘要）。

CBDB（可选外部第二键）：
  通过环境变量 CBDB_SQLITE 或 --cbdb 指定 sqlite3 路径；缺省时退化为「名册朝代 × 史书
  朝代」单键判定，不阻断重建。

用法：
  python3 data_scripts/build-person-bio.py            # 重建并写盘
  python3 data_scripts/build-person-bio.py --check    # 只比对磁盘，一致则 0 退出
  python3 data_scripts/build-person-bio.py --cbdb /path/cbdb.sqlite3
"""
import csv
import json
import os
import re
import sqlite3
import sys
from collections import OrderedDict

try:
    from opencc import OpenCC
except ImportError:  # pragma: no cover
    OpenCC = None

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
BOOKS_DIR = os.path.join(ASSETS, "books")
PEOPLE = os.path.join(ASSETS, "people")
OUT_TSV = os.path.join(PEOPLE, "person_bio.tsv")

HEADER = ["bio_id", "person_id", "person_name", "corpus_name", "bio_type", "source_book",
          "chapter", "line", "excerpt", "summary", "era", "confidence", "src", "note"]

# 正传纪传底本（已剔四库副本、表、辑录、逸周书、三国史记），按优先级排序
BOOK_ORDER = [
    "史记.txt", "汉书.txt", "前汉书.txt", "后汉书.txt", "三国志.txt", "晋书.txt",
    "宋书.txt", "南齐书.txt", "梁书.txt", "陈书.txt", "魏书.txt", "北齐书.txt",
    "周书.txt", "隋书.txt", "南史.txt", "北史.txt", "旧唐书.txt", "新唐书.txt",
    "旧五代史.txt", "新五代史.txt", "宋史.txt", "辽史.txt", "金史.txt", "元史.txt",
    "明史.txt", "新元史.txt", "清史稿.txt",
]

# 书 -> CBDB 期望朝代码集（DYNASTIES）
BOOK_DY = {
    "史记.txt": {29, 2, 25}, "汉书.txt": {29, 2, 25}, "前汉书.txt": {29, 2, 25},
    "后汉书.txt": {25}, "三国志.txt": {3, 26, 8}, "晋书.txt": {23, 27},
    "宋书.txt": {28, 4}, "南齐书.txt": {4}, "梁书.txt": {4}, "陈书.txt": {24, 4},
    "魏书.txt": {4}, "北齐书.txt": {4}, "周书.txt": {4}, "隋书.txt": {5},
    "南史.txt": {4}, "北史.txt": {4}, "旧唐书.txt": {6}, "新唐书.txt": {6},
    "旧五代史.txt": {7}, "新五代史.txt": {7}, "宋史.txt": {15}, "辽史.txt": {16},
    "金史.txt": {17}, "元史.txt": {18}, "明史.txt": {19}, "新元史.txt": {18}, "清史稿.txt": {20},
}

# 名册朝代关键字 -> CBDB 代码集
ERA_MAP = [
    (("西漢", "西汉", "漢", "汉"), {29, 2, 25}),
    (("蜀漢", "蜀汉", "三國", "三国", "魏", "吳", "吴"), {3, 26, 8}),
    (("西晉", "西晋", "東晉", "东晋", "晉", "晋"), {23, 27}),
    (("南朝", "南北朝", "南齊", "南齐", "梁", "陳", "陈", "北魏", "北齊", "北齐",
      "北周", "周", "宋(劉)"), {4, 28, 24}),
    (("隋",), {5}),
    (("唐",), {6}),
    (("五代",), {7}),
    (("宋",), {15}),
    (("遼", "辽"), {16}), (("金",), {17}), (("元",), {18}), (("明",), {19}),
    (("清",), {20}), (("朝鮮", "朝鲜", "高麗", "高丽"), {14}),
]

REL_PREFIX = ["长子", "次子", "中子", "少子", "小子", "从子", "从孙", "侄子", "弟子",
              "养子", "假子", "庶子", "嫡子", "曾孙", "玄孙", "子", "孙", "弟", "兄",
              "侄", "女", "甥", "婿", "妹", "姊", "祖", "父", "母", "妻", "男"]

# A「名，字 X」 B「名字 X 也/人」 C「名者，字 X」
RE_A = re.compile(r"^\s*([一-龥·]{2,4})[，,]\s*字([一-龥]{1,4})(?=[，,。]|人|也)")
RE_B = re.compile(r"^\s*([一-龥]{2,4})字([一-龥]{1,4}?)(?=[，,][一-龥]{0,10}也|[一-龥]{0,10}也|[一-龥]{0,6}人)")
RE_C = re.compile(r"^\s*([一-龥·]{2,4})者[，,]\s*字([一-龥]{1,4})(?=[，,。]|人|也)")
# D「名者，…人也」（史记，无「字」）
RE_D = re.compile(r"^\s*([一-龥·]{2,4})者[，,](.{0,16})")
BIO_TAIL = re.compile(r"人也|人。|子也|妃也|孙也|中子也|字|父曰|母曰|名曰|生於|生于|母")
GENERIC_TAIL = re.compile(r"^(所以|生|本|情|禮|礼|樂|乐|音|歌|舞|酒|天地|先祖|君師|君师|凡|故|也者|人之)")
MARKER = re.compile(r"卷[一二三四五六七八九十百0-9]|本纪|列傳|列传")


def rel_reject(name):
    if any(name.startswith(p) for p in REL_PREFIX) and name != "子房":
        return True
    if "生" in name:  # 谱系句「X 生 Y，字…」
        return True
    return False


def era_to_codes(era):
    for keys, codes in ERA_MAP:
        if any(k in era for k in keys):
            return codes
    return set()


def yint(s):
    try:
        return int(s)
    except (TypeError, ValueError):
        return None


def load_roster(cc):
    roster = []
    simp_index = {}
    roster_path = os.path.join(ROOT, "app", "src", "main", "assets", "person.txt")
    with open(roster_path, encoding="utf-8") as f:
        for line in f:
            if not line.strip():
                continue
            r = line.rstrip("\n").split("\t")
            r += [""] * (6 - len(r))
            trad, courtesy, birth, death, era, _ident = r[:6]
            trad = trad.strip()
            if not trad:
                continue
            simp = cc.convert(trad)
            roster.append(dict(trad=trad, simp=simp, era=era.strip(),
                               birth=birth.strip(), death=death.strip()))
            simp_index.setdefault(simp, []).append(len(roster) - 1)
    return roster, simp_index


def book_marker_line(path):
    """前置注家/目录区截断：首条卷/纪/传标记行号。"""
    with open(path, encoding="utf-8", errors="replace") as f:
        for i, line in enumerate(f, 1):
            if MARKER.search(line):
                return i
    return 1


def scan_book(book, use_d_pattern):
    """产出 (name_raw, line, excerpt, pattern) 起句候选。"""
    path = os.path.join(BOOKS_DIR, book)
    if not os.path.exists(path):
        return []
    marker = book_marker_line(path)
    hits = []
    with open(path, encoding="utf-8", errors="replace") as f:
        for i, line in enumerate(f, 1):
            if i < marker:
                continue
            m = RE_A.match(line) or RE_B.match(line) or RE_C.match(line)
            pattern = "ABC"
            if not m and use_d_pattern:
                m = RE_D.match(line)
                pattern = "D"
            if not m:
                continue
            name_raw = m.group(1)
            if rel_reject(name_raw) or len(name_raw) < 2:
                continue
            if pattern == "D":
                tail = m.group(2)
                if not BIO_TAIL.search(tail) or GENERIC_TAIL.match(tail):
                    continue
            hits.append((name_raw, i, line.strip()[:120], pattern))
    return hits


def open_cbdb(path):
    if not path or not os.path.exists(path):
        return None
    return sqlite3.connect(path)


def resolve_multi(candidates, roster, simp_index, cc, cbdb):
    """同名多人第二键化解；返回 (resolved_list, kept_list)。"""
    resolved, kept = [], []
    seen = set()
    for book, line, name, idxs in candidates:
        key = (book, line, name)
        if key in seen:
            continue
        seen.add(key)
        simp = cc.convert(name)
        expected = BOOK_DY.get(book, set())
        rows_db = []
        if cbdb is not None:
            cur = cbdb.execute(
                "SELECT c_birthyear,c_deathyear,c_dy FROM BIOG_MAIN WHERE c_name_chn=?",
                (simp,))
            rows_db = cur.fetchall()
        db_expected = [x for x in rows_db if x[2] in expected] if rows_db else []

        era_matched, era_other = [], []
        for k in idxs:
            if era_to_codes(roster[k]["era"]) & expected:
                era_matched.append(k)
            else:
                era_other.append(k)

        resolved_idx = None
        db_ok = (cbdb is None) or bool(db_expected)
        if len(era_matched) == 1 and db_ok:
            resolved_idx = era_matched[0]
        elif len(era_matched) > 1 and db_expected:
            year_hit = []
            for k in era_matched:
                b, d = yint(roster[k]["birth"]), yint(roster[k]["death"])
                for db in db_expected:
                    db_b = yint(db[0]) if db[0] else None
                    db_d = yint(db[1]) if db[1] else None
                    if (b and db_b and b == db_b) or (d and db_d and d == db_d):
                        year_hit.append(k)
                        break
            if len(set(year_hit)) == 1:
                resolved_idx = year_hit[0]

        if resolved_idx is None:
            reason = ("朝代不唯一" if len(era_matched) > 1 else
                      ("名册无同时代候选" if not era_matched else "CBDB无期望朝代记录"))
            kept.append((book, line, name, reason))
            continue
        resolved.append((resolved_idx, book, line, name))
    return resolved, kept


def build(cc, cbdb_path):
    roster, simp_index = load_roster(cc)
    cbdb = open_cbdb(cbdb_path)

    anchors = []          # 唯一命中锚点
    multi_candidates = []  # 同名多人
    unmatched = []
    anchored_simp = set()

    # 阶段 1：A/B/C 唯一命中
    for book in BOOK_ORDER:
        for name_raw, line, excerpt, _pat in scan_book(book, use_d_pattern=False):
            simp = cc.convert(name_raw)
            idxs = simp_index.get(simp)
            if not idxs:
                unmatched.append((book, line, name_raw))
                continue
            if len(idxs) > 1:
                multi_candidates.append((book, line, name_raw, idxs))
                continue
            if simp in anchored_simp:
                continue
            anchored_simp.add(simp)
            r = roster[idxs[0]]
            anchors.append(dict(person_id=r["trad"], person_name=r["trad"],
                                corpus_name=name_raw, source_book=book, line=line,
                                excerpt=excerpt, era=r["era"], note=""))

    # 阶段 2：史记 D 句式（唯一命中；同名交 multi 轨）
    for name_raw, line, excerpt, _pat in scan_book("史记.txt", use_d_pattern=True):
        simp = cc.convert(name_raw)
        idxs = simp_index.get(simp)
        if not idxs or len(idxs) > 1 or simp in anchored_simp:
            continue
        anchored_simp.add(simp)
        r = roster[idxs[0]]
        anchors.append(dict(person_id=r["trad"], person_name=r["trad"],
                            corpus_name=name_raw, source_book="史记.txt", line=line,
                            excerpt=excerpt, era=r["era"], note="史记「者」字句"))

    # 阶段 3：同名多人第二键化解
    resolved, kept = resolve_multi(multi_candidates, roster, simp_index, cc, cbdb)
    multi_rows = []
    for idx, book, line, name in resolved:
        r = roster[idx]
        if r["simp"] in anchored_simp:
            continue
        anchored_simp.add(r["simp"])
        excerpt = ""
        path = os.path.join(BOOKS_DIR, book)
        if os.path.exists(path):
            with open(path, encoding="utf-8", errors="replace") as f:
                lines = f.readlines()
            if 0 < line <= len(lines):
                excerpt = lines[line - 1].strip()[:120]
        multi_rows.append(dict(person_id=r["trad"], person_name=r["trad"],
                               corpus_name=name, source_book=book, line=line,
                               excerpt=excerpt, era=r["era"],
                               note="CBDB朝代/年份第二键"))

    rows = anchors + multi_rows
    side = dict(anchors=len(anchors), multi_resolved=len(multi_rows),
                multi_kept=len(kept), unmatched=len(unmatched))
    if cbdb is not None:
        cbdb.close()
    return rows, side


def render(rows):
    out = [HEADER]
    for n, r in enumerate(rows, 1):
        out.append([f"bio-{n:06d}", r["person_id"], r["person_name"], r["corpus_name"],
                    "正史列传", r["source_book"], "", r["line"], r["excerpt"], "",
                    r["era"], "high", "corpus", r["note"]])
    return out


def read_disk():
    if not os.path.exists(OUT_TSV):
        return []
    with open(OUT_TSV, encoding="utf-8") as f:
        return list(csv.reader(f, delimiter="\t"))[1:]


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    check = "--check" in sys.argv
    cbdb_path = os.environ.get("CBDB_SQLITE", "")
    if "--cbdb" in sys.argv:
        cbdb_path = sys.argv[sys.argv.index("--cbdb") + 1]

    if OpenCC is None:
        print("ERROR: 缺少 opencc（pip install opencc-python-reimplemented）", file=sys.stderr)
        return 2

    cc = OpenCC("t2s")
    rows, side = build(cc, cbdb_path)
    rendered = render(rows)

    if check:
        disk = read_disk()
        def key(r):
            return (r[2], r[3], r[5], str(r[7]), r[8], r[10], r[13])
        new_map = OrderedDict((key(r), r) for r in rendered[1:])
        disk_map = OrderedDict((key(r), r) for r in disk)
        missing = [k for k in disk_map if k not in new_map]
        extra = [k for k in new_map if k not in disk_map]
        print("重建数据行: %d | 磁盘数据行: %d" % (len(rendered) - 1, len(disk)))
        print("侧路统计:", json.dumps(side, ensure_ascii=False))
        if missing or extra:
            print("不一致：磁盘缺 %d，重建多 %d" % (len(missing), len(extra)))
            for k in missing[:10]:
                print("  缺:", k)
            for k in extra[:10]:
                print("  多:", k)
            return 1
        print("OK：重建产物与磁盘一致（行序外字段全匹配）")
        return 0

    with open(OUT_TSV, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerows(rendered)
    print("已写入 %s（数据行 %d）" % (OUT_TSV, len(rows)))
    print("侧路统计:", json.dumps(side, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())
