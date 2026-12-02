#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""人物别名扩表抽取器（幂等、离线、纯标准库 + opencc 简繁归一）。

职责：
- 从廿五史 + 资治通鉴 / 续资治通鉴 / 续资治通鉴长编 按固定句式抽别名；
- 归属必须能对上 ``person.txt`` 本名列（含其字号别名列反查），对不上进未解账；
- 同一别名指向两个不同人物 → 冲突账，主表不落该别名；
- 每条主表行在旁表 ``people/person_alias_src.tsv`` 留 book / line / 原文子串，逐字回源。

产物（均在允许改动范围内）：
  app/src/main/assets/person_alias.txt                    主表（既有行原样保留，追加新行）
  app/src/main/assets/people/person_alias_src.tsv        回源旁表
  app/src/main/assets/people/person_alias_unresolved.tsv 未解账
  app/src/main/assets/people/person_alias_conflicts.tsv    冲突账（既有 5 行保留，追加新判）

用法：
  python3 data_scripts/build-person-alias-expand.py          # 抽取并落盘
  python3 data_scripts/build-person-alias-expand.py --dry-run  # 只打印统计，不写盘
  python3 data_scripts/build-person-alias-expand.py --check    # 重算并比对磁盘，字节一致才 0

幂等保证：列序固定、行按确定键排序、无时间戳、无随机序；同一输入两次跑出字节一致。
"""
from __future__ import annotations

import argparse
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
MAIN = os.path.join(ASSETS, "person_alias.txt")
PEOPLE = os.path.join(ASSETS, "people")
SRC_TSV = os.path.join(PEOPLE, "person_alias_src.tsv")
UNRES_TSV = os.path.join(PEOPLE, "person_alias_unresolved.tsv")
CONF_TSV = os.path.join(PEOPLE, "person_alias_conflicts.tsv")
PERSON_TXT = os.path.join(ASSETS, "person.txt")

# 语料口径：廿五史 + 通鉴系（行号即回源锚，与 books/ 目录文件名一致）。
BOOKS = [
    "史记.txt", "汉书.txt", "后汉书.txt", "三国志.txt", "晋书.txt",
    "宋书.txt", "南齐书.txt", "梁书.txt", "陈书.txt", "魏书.txt",
    "北齐书.txt", "周书.txt", "隋书.txt", "南史.txt", "北史.txt",
    "旧唐书.txt", "新唐书.txt", "旧五代史.txt", "新五代史.txt", "宋史.txt",
    "辽史.txt", "金史.txt", "元史.txt", "明史.txt", "清史稿.txt",
    "资治通鉴.txt", "续资治通鉴.txt", "续资治通鉴长编.txt",
]

# 句式正则（owner 为归属人物，alias 为被抽别名）。
RE_ZI = re.compile(r"([一-鿿]{2,4})[，,、\s]*字([一-鿿]{1,3})")
RE_YIZI = re.compile(r"一字([一-鿿]{1,3})")
RE_XIAO = re.compile(r"(?:小字|小名|乳名)([一-鿿]{1,3})")
RE_HAO = re.compile(r"(?:自号|号)[「“\"']?([一-鿿]{2,8})")
RE_SHICHENG = re.compile(r"(?:世称|时人号|时人谓|别称)[曰稱]?[「“\"']?([一-鿿]{2,6})")

# 号的收尾词：自号/绰号多带这类后缀；缺后缀的裸号易混入书名/国号，不收。
HAO_SUFFIX = ("先生", "居士", "山人", "道人", "散人", "老人", "处士", "逸人",
              "野人", "主人", "樵客", "衲子", "叟", "翁", "子", "斋", "居",
              "园", "堂", "庵", "客", "道人", "高士")
# 号前一字属这类则是国号/谥号/号令等，不是人物自号。
HAO_BAD_PREV = set("国謚谥称号令大呼名封封殿宫")
# 字第三字若沾地名/官制字头，截断到前两字（史传字号多为一至二字）。
ZI_TRIM = set("人河郡縣東西南北官將軍封侍尚丞史騎都守令侯公卿尉校督護白亦臨淮海")
# 归属侧停用词：字面像人名但史传里是普通词，命中也不解析。
OWNER_STOP = {"名字", "文字", "字典", "字母", "字数", "人名", "氏人"}
# 名/字号里不该出现的文言虚字、数字、校勘字（沾边即判误捕，不收主表、不记未解）。
# 注意：元/文/成/本/事 等常入名，不收进停用字表，避免误杀真人。
FUNC_CHARS = set("不之者也其一有上下此所以而则乃若为於于曰云尔焉哉矣乎遂即方所"
                 "二三四五六七八九十百千萬员卷据验差补脱原锦类")

CLAUSE_SPLIT = re.compile(r"[，。；！？、：「」『』“”‘’（）()\s]+")


def _cc():
    """简繁归一：book 文本有简有繁，person.txt 为繁体；归一到繁体再对上。"""
    try:
        from opencc import OpenCC
        return OpenCC("s2t")
    except ImportError:
        return None


CC = _cc()


def norm(text: str) -> str:
    if CC is not None:
        return CC.convert(text)
    return text


def load_person():
    """读 person.txt：本名 → 记录；字号别名列 → 本名反查。"""
    by_name: dict[str, dict] = {}
    by_alias: dict[str, str] = {}
    with open(PERSON_TXT, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 6 or not p[0].strip():
                continue
            name = p[0].strip()
            rec = {"name": name, "aliases": p[1].strip(), "birth": p[2].strip(),
                   "death": p[3].strip(), "state": p[4].strip()}
            by_name.setdefault(name, rec)
            by_name.setdefault(norm(name), rec)
            for a in p[1].split("、"):
                a = a.strip()
                if a and len(a) >= 2:
                    by_alias.setdefault(a, name)
                    by_alias.setdefault(norm(a), name)
    return by_name, by_alias


def valid_token(token: str) -> bool:
    """归属/别名 token 合法性：纯汉字、长度合规、不沾文言虚字。"""
    if not token or not (1 <= len(token) <= 5):
        return False
    if token in OWNER_STOP:
        return False
    return not any(c in FUNC_CHARS for c in token)


def resolve(token: str, by_name: dict, by_alias: dict) -> dict | None:
    """归属只对 person.txt 本名列（col0）；不走字号别名列反查，避免跨人误挂。"""
    if not valid_token(token):
        return None
    t = norm(token)
    if t in by_name:
        return by_name[t]
    if token in by_name:
        return by_name[token]
    return None


def clause_region(line: str, pos: int) -> str:
    """取 pos 所在小句（标点切开），归属人名在小句内就近取。"""
    start = 0
    for m in CLAUSE_SPLIT.finditer(line):
        if m.start() <= pos < m.end():
            return line[start:m.start()]
        if m.end() > pos:
            return line[start:m.start()]
        start = m.end()
    return line[start:pos]


def nearest_owner(region: str, by_name: dict, by_alias: dict):
    """小句内就近取能对上 person.txt 本名列的归属名；返回 (rec, raw_token) 或 None。"""
    best = None
    for n in by_name:
        if len(n) < 2:
            continue
        i = region.rfind(n)
        if i >= 0 and (best is None or i > best[1]):
            best = (n, i)
    if best is not None:
        return by_name[best[0]], best[0]
    return None


def clean_alias(token: str) -> str:
    token = token.strip("「\"'」『』\"'")
    return token


def anchor_sub(line: str, pos: int, end: int) -> str:
    lo = max(0, pos - 12)
    hi = min(len(line), end + 12)
    return re.sub(r"\s+", " ", line[lo:hi]).strip()


def extract(by_name: dict, by_alias: dict):
    """跑全部语料，返回 (main, src, unresolved) 三组结构化结果。

    main: list[(alias, owner, type, state, birth, death)]
    src:  list[(alias, owner, book, line_no, excerpt)]
    unresolved: list[(alias, guess, reason, source)]
    """
    main: dict[tuple, dict] = {}
    src: dict[tuple, tuple] = {}
    unresolved: list[tuple] = []
    seen_unres: set[tuple] = set()

    for book in BOOKS:
        fp = os.path.join(ASSETS, "books", book)
        if not os.path.exists(fp):
            continue
        with open(fp, encoding="utf-8", errors="ignore") as f:
            for lineno, raw in enumerate(f, start=1):
                line = raw.rstrip("\n")
                if not line.strip():
                    continue
                last_zi_owner = None

                # 句式一：「X 字 Y」
                for m in RE_ZI.finditer(line):
                    owner_raw, zi = m.group(1), clean_alias(m.group(2))
                    if not valid_token(owner_raw) or not valid_token(zi):
                        continue
                    rec = resolve(owner_raw, by_name, by_alias)
                    if rec is not None:
                        last_zi_owner = rec
                        if len(zi) == 3 and zi[2] in ZI_TRIM:
                            zi = zi[:2]
                        if zi == rec["name"]:
                            continue
                        key = (zi, rec["name"], "字")
                        if key not in main:
                            main[key] = {"state": rec["state"],
                                         "birth": rec["birth"], "death": rec["death"]}
                            src[key] = (zi, rec["name"], book, lineno,
                                        anchor_sub(line, m.start(), m.end()))
                    elif 2 <= len(owner_raw) <= 3 and len(zi) <= 2:
                        ukey = (zi, owner_raw)
                        if ukey not in seen_unres:
                            seen_unres.add(ukey)
                            unresolved.append(
                                (zi, owner_raw, "person.txt 本名列未收录该归属 token",
                                 "%s:%d %s" % (book, lineno,
                                                anchor_sub(line, m.start(), m.end()))))

                # 句式二：「一字 Z」——归属承本句上一条字叙
                for m in RE_YIZI.finditer(line):
                    if last_zi_owner is None:
                        continue
                    rec = last_zi_owner
                    yz = clean_alias(m.group(1))
                    if not valid_token(yz) or yz == rec["name"]:
                        continue
                    key = (yz, rec["name"], "一字")
                    if key not in main:
                        main[key] = {"state": rec["state"],
                                     "birth": rec["birth"], "death": rec["death"]}
                        src[key] = (yz, rec["name"], book, lineno,
                                   anchor_sub(line, m.start(), m.end()))

                # 句式三：「小字 / 小名 / 乳名 Z」
                for m in RE_XIAO.finditer(line):
                    region = clause_region(line, m.start())
                    hit = nearest_owner(region, by_name, by_alias)
                    xz = clean_alias(m.group(1))
                    if hit is None or not valid_token(xz):
                        continue
                    rec, _ = hit
                    if xz == rec["name"]:
                        continue
                    key = (xz, rec["name"], "小字")
                    if key not in main:
                        main[key] = {"state": rec["state"],
                                     "birth": rec["birth"], "death": rec["death"]}
                        src[key] = (xz, rec["name"], book, lineno,
                                    anchor_sub(line, m.start(), m.end()))

                # 句式四：「自号 / 号 Z」——只收带号类后缀的，避开书名/国号/叛军号
                for m in RE_HAO.finditer(line):
                    prev = line[m.start() - 1] if m.start() > 0 else ""
                    if prev in HAO_BAD_PREV:
                        continue
                    hao = clean_alias(m.group(1))
                    if not hao.endswith(HAO_SUFFIX) or len(hao) < 2:
                        continue
                    region = clause_region(line, m.start())
                    hit = nearest_owner(region, by_name, by_alias)
                    if hit is None:
                        continue
                    rec, _ = hit
                    if hao == rec["name"]:
                        continue
                    key = (hao, rec["name"], "号")
                    if key not in main:
                        main[key] = {"state": rec["state"],
                                     "birth": rec["birth"], "death": rec["death"]}
                        src[key] = (hao, rec["name"], book, lineno,
                                    anchor_sub(line, m.start(), m.end()))

                # 句式五：「世称 / 时人号 / 时人谓 / 别称 Z」
                for m in RE_SHICHENG.finditer(line):
                    sc = clean_alias(m.group(1))
                    if len(sc) < 2 or not valid_token(sc):
                        continue
                    region = clause_region(line, m.start())
                    hit = nearest_owner(region, by_name, by_alias)
                    if hit is None:
                        continue
                    rec, _ = hit
                    if sc == rec["name"]:
                        continue
                    typ = "别称" if "别称" in m.group(0) else "世称"
                    key = (sc, rec["name"], typ)
                    if key not in main:
                        main[key] = {"state": rec["state"],
                                     "birth": rec["birth"], "death": rec["death"]}
                        src[key] = (sc, rec["name"], book, lineno,
                                    anchor_sub(line, m.start(), m.end()))

    return main, src, unresolved


# 生成段分界标记：标记以上为既有保留行（原样不动），标记以下为本脚本重算覆盖段。
# 为什么用标记而不是整表覆写：既有 256 行手校别名必须逐字保留；重跑只刷新标记以下。
GEN_MARKER = "# === 以下由 build-person-alias-expand.py 生成（重算覆盖；上方为既有保留行）==="


def read_legacy(path: str):
    """读既有段（标记以上）：返回 (行列表, 别名→归属集合)。标记以下为上轮生成段，弃用重算。"""
    lines: list[str] = []
    alias_owners: dict[str, set[str]] = {}
    if not os.path.exists(path):
        return lines, alias_owners
    with open(path, encoding="utf-8") as f:
        for ln in f:
            ln = ln.rstrip("\n")
            if ln.strip() == GEN_MARKER:
                break
            lines.append(ln)
            if not ln.strip() or ln.startswith("#"):
                continue
            p = ln.split("\t")
            if len(p) >= 2 and p[0].strip() and p[1].strip():
                alias_owners.setdefault(p[0].strip(), set()).add(p[1].strip())
    return lines, alias_owners


def read_legacy_conflict_lines() -> list[str]:
    """冲突账既有段（标记以上，含表头注释）原样保留。"""
    lines: list[str] = []
    if not os.path.exists(CONF_TSV):
        return lines
    with open(CONF_TSV, encoding="utf-8") as f:
        for ln in f:
            ln = ln.rstrip("\n")
            if ln.strip() == GEN_MARKER:
                break
            lines.append(ln)
    return lines


def build(main, src, unresolved, existing_alias_owners):
    """冲突判定：同一别名 ≥2 个不同归属 → 冲突账，主表剔除该别名。"""
    alias_owners: dict[str, set[str]] = {a: set(o) for a, o in existing_alias_owners.items()}
    for (alias, owner, _typ) in main:
        alias_owners.setdefault(alias, set()).add(owner)

    conflict_aliases = {a for a, owns in alias_owners.items() if len(owns) >= 2}

    main_rows = []
    src_rows = []
    for key in sorted(main, key=lambda k: (k[1], k[2], k[0])):
        alias, owner, typ = key
        if alias in conflict_aliases:
            continue
        meta = main[key]
        main_rows.append("\t".join([alias, owner, typ, meta["state"],
                                    meta["birth"], meta["death"]]))
        s = src[key]
        src_rows.append("\t".join([s[0], s[1], s[2], str(s[3]), s[4]]))

    conf_rows = []
    for alias in sorted(conflict_aliases):
        owns = sorted(alias_owners[alias])
        if len(owns) < 2:
            continue
        refs = ["person.txt#%s" % o for o in owns]
        reason = "同别名分属 %s，国别/身份互斥，判不同人，禁止合并" % "、".join(owns)
        conf_rows.append("\t".join([alias, refs[0], refs[1], "distinct", reason]))

    unres_rows = ["\t".join(u) for u in sorted(unresolved, key=lambda x: (x[0], x[1]))]
    return main_rows, src_rows, conf_rows, unres_rows, conflict_aliases


def render_generated(legacy_lines: list[str], rows: list[str]) -> str:
    """既有段原样 + 标记 + 重算生成段；无生成行时不留空标记段。"""
    out = [ln for ln in legacy_lines if ln.strip()]
    if rows:
        out.append(GEN_MARKER)
        out.extend(rows)
    return "\n".join(out) + "\n"


def render_tsv(header: str, rows: list[str]) -> str:
    return header + "\n" + "\n".join(rows) + ("\n" if rows else "")


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="人物别名扩表抽取器")
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()

    by_name, by_alias = load_person()
    main, src, unresolved = extract(by_name, by_alias)
    legacy_main_lines, legacy_owners = read_legacy(MAIN)
    legacy_conf_lines = read_legacy_conflict_lines()
    main_rows, src_rows, conf_rows, unres_rows, conflicts = build(
        main, src, unresolved, legacy_owners)

    # 既有冲突账数据行原样保留，新判追加去重。
    legacy_conf_data = [ln for ln in legacy_conf_lines
                        if ln.strip() and not ln.startswith("#")]
    conf_all = legacy_conf_data + [r for r in conf_rows if r not in set(legacy_conf_data)]

    new_main = len(main_rows)
    legacy_count = sum(1 for ln in legacy_main_lines
                       if ln.strip() and not ln.startswith("#"))
    total_main = legacy_count + new_main
    type_dist: dict[str, int] = {}
    for r in main_rows:
        type_dist[r.split("\t")[2]] = type_dist.get(r.split("\t")[2], 0) + 1

    print("抽取主表新行：%d（既有 %d，合计 %d）" % (new_main, legacy_count, total_main))
    print("类型分布：%s" % " ".join("%s=%d" % (k, v) for k, v in sorted(type_dist.items())))
    print("回源旁表行：%d；未解账：%d；冲突账：%d（新判 %d）" %
          (len(src_rows), len(unres_rows), len(conf_all), len(conf_rows)))

    if args.dry_run:
        return 0

    main_text = render_generated(legacy_main_lines, main_rows)
    src_text = render_tsv("# 别名\t归属\tbook\tline\t原文子串", src_rows)
    unres_text = render_tsv("# 别名\t推定人物\t为什么对不上\t出处", unres_rows)
    conf_text = render_generated(legacy_conf_lines, conf_rows)

    if args.check:
        disk_main = open(MAIN, encoding="utf-8").read() if os.path.exists(MAIN) else ""
        disk_src = open(SRC_TSV, encoding="utf-8").read() if os.path.exists(SRC_TSV) else ""
        disk_unres = open(UNRES_TSV, encoding="utf-8").read() if os.path.exists(UNRES_TSV) else ""
        disk_conf = open(CONF_TSV, encoding="utf-8").read() if os.path.exists(CONF_TSV) else ""
        ok = (disk_main == main_text and disk_src == src_text
              and disk_unres == unres_text and disk_conf == conf_text)
        print("CHECK: %s" % ("PASS 字节一致" if ok else "FAIL 磁盘与重算不一致"))
        return 0 if ok else 1

    os.makedirs(PEOPLE, exist_ok=True)
    with open(MAIN, "w", encoding="utf-8", newline="\n") as f:
        f.write(main_text)
    with open(SRC_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write(src_text)
    with open(UNRES_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write(unres_text)
    with open(CONF_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write(conf_text)
    print("WRITE: 主表 / 回源 / 未解 / 冲突 四表已落盘")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
