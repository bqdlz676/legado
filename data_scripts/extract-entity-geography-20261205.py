#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""寺观楼阁底本条目抽取与交叉剔重（20261205 轮，纯标准库、离线、幂等）。

为什么:
  配合 ``fetch-entity-geography-20261205.py`` 落盘的地理/寺观快照，从底本原文抽
  专名入主表：temple（佛寺/古刹）、taoist_temple（宫观）、tower（台/楼/阁）。
  只抽带书名·卷次与原文片段的专名；跨表先按正名/别名互查，同一实体不重复入两表。

口径:
  主表十二列：id name alias kind gloss place era book line confidence source verify。
  本轮锚点在缓存快照（非 books/ 库），book/line 留空；出处写 source（书名·卷次），
  verify 列回写 ``cache:<快照文件>:<行号>``。置信档 medium（单底本著录，未做
  现代方志/考古交叉核对）。

来源:
  A. 洛陽伽藍記：经逐行复核的寺/尼寺标题（人工清单，条目名必出现在该快照行）。
  B. 方輿勝覽 / 明一統志 / 大清一統志：行首或节标（︹…︺/寺觀/宮室）后紧接
     器名、后接「在」字的目录式条目；官署太常寺/大理寺一类不入寺观表。

幂等:
  重跑先读现盘三张主表与未解表，按正名/别名去重；已存在的不重复追加。
  连跑两次三张主表与未解表字节不变。

用法（仓库根）:
  python3 data_scripts/extract-entity-geography-20261205.py
"""
from __future__ import annotations

import glob
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ENTITY_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "entity")
UNRES_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "_unresolved")
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache")

MAIN_HEADER = ["id", "name", "alias", "kind", "gloss", "place", "era", "book",
                "line", "confidence", "source", "verify"]
UNRES_HEADER = ["name", "alias", "kind", "missingFields", "triedSources",
                "nextSources", "reason"]

# 官署称「寺」，不是佛寺；避免把太常寺/大理寺一类收入寺观表。
OFFICE_SI = {"太常寺", "大理寺", "光禄寺", "太僕寺", "鴻臚寺", "宗正寺",
             "衛尉寺", "司農寺", "太府寺", "詹事寺"}
OFFICE_SUFFIX = ("太僕寺",)

# 目录节标前缀：成文条目常以「寺觀」「宮室」「公署」「山川」等节标起首，
# 抽取前先剥掉这些标签，避免把「宫室鼓樓」「公署太僕寺」误当器名。
SECTION_PREFIX = ("︹", "寺觀", "宮室", "宫室", "佛寺", "道觀", "寺院", "樓榭",
                  "臺榭", "祠廟", "名宦", "人物", "古蹟", "公署", "山川", "廢")

# 器名里出现这些虚字/动宾字，多半是散文句被误拆，不是专名。
PHRASE_CHARS = set("之詩故云名者焉矣矣乃則")

# ── A. 洛陽伽藍記经复核标题（name / 快照文件 / 行号）──────────────────────
GALANJI_CURATED = [
    ("永寧寺", "KR2k0090_001.txt", 11), ("馮王寺", "KR2k0090_001.txt", 148),
    ("建中寺", "KR2k0090_001.txt", 201), ("長秋寺", "KR2k0090_001.txt", 221),
    ("瑶光寺", "KR2k0090_001.txt", 230), ("景樂寺", "KR2k0090_001.txt", 257),
    ("昭儀尼寺", "KR2k0090_001.txt", 273), ("胡統寺", "KR2k0090_001.txt", 302),
    ("修梵寺", "KR2k0090_001.txt", 308), ("明懸尼寺", "KR2k0090_002.txt", 11),
    ("龍華寺", "KR2k0090_002.txt", 22), ("瓔珞寺", "KR2k0090_002.txt", 44),
    ("宗聖寺", "KR2k0090_002.txt", 48), ("崇真寺", "KR2k0090_002.txt", 53),
    ("魏昌尼寺", "KR2k0090_002.txt", 86), ("莊嚴寺", "KR2k0090_002.txt", 134),
    ("秦太上君寺", "KR2k0090_002.txt", 137), ("平等寺", "KR2k0090_002.txt", 222),
    ("景寧寺", "KR2k0090_002.txt", 312), ("景眀寺", "KR2k0090_003.txt", 11),
    ("大統寺", "KR2k0090_003.txt", 53), ("報徳寺", "KR2k0090_003.txt", 87),
    ("追聖寺", "KR2k0090_003.txt", 138), ("菩提寺", "KR2k0090_003.txt", 198),
    ("髙陽王寺", "KR2k0090_003.txt", 225), ("冲覺寺", "KR2k0090_004.txt", 11),
    ("宣忠寺", "KR2k0090_004.txt", 33), ("東王典御寺", "KR2k0090_004.txt", 69),
    ("白馬寺", "KR2k0090_004.txt", 74), ("寳光寺", "KR2k0090_004.txt", 94),
    ("法雲寺", "KR2k0090_004.txt", 109), ("開善寺", "KR2k0090_004.txt", 181),
    ("追光寺", "KR2k0090_004.txt", 243), ("融覺寺", "KR2k0090_004.txt", 276),
    ("大覺寺", "KR2k0090_004.txt", 287), ("永明寺", "KR2k0090_004.txt", 294),
    ("禪虛寺", "KR2k0090_005.txt", 11), ("凝圓寺", "KR2k0090_005.txt", 17),
]

GAZETTEER_BOOKS = [
    ("方輿勝覽-20261205", "方輿勝覽"),
    ("明一統志-20261205", "明一統志"),
    ("大清一統志-20261205", "大清一統志"),
]

# 后缀 → (目标表, 类别)
SUFFIX_KIND = {
    "寺": ("temple", "佛寺"),
    "觀": ("taoist_temple", "宫观"),
    "閣": ("tower", "阁"),
    "樓": ("tower", "楼"),
    "臺": ("tower", "台"),
}
SUFFIX_FIRST = set(SUFFIX_KIND)  # 首字若为后缀字，说明是节标前缀误拆

ENTRY_RE = re.compile(
    r"^[　\s]*(?:︹[^︺]*︺|寺觀|宮室)?([一-龥]{2,6}(?:寺|觀|閣|樓|臺))"
    r"\s*[（(]?在")

# 未解台账登记项（cross-domain 底本缺口，统一挂佛寺源表，reason 注明通供三类）。
UNRESOLVED_ITEMS = [
    {
        "subject": "輿地紀勝",
        "kind": "佛寺",
        "missing": "源不可达：本轮未取得合规可抓取的公版全文快照",
        "tried": "probe-kanripo-catalog|https://github.com/kanripo/KR-Catalog|no-entry;"
                  "probe-ctext|https://ctext.org/|blocked-by-cloudflare-tos;"
                  "probe-zh-wikisource|https://zh.wikisource.org/|unreachable-000",
        "next": "ctext-institutional-api|https://ctext.org/tools/subscribe|pending;"
                "local-sibu-congkan-edition|-|pending;"
                "kanripo-future-repo|-|pending",
        "reason": "地理总志《輿地紀勝》（宋王象之撰）：Kanripo 目录无著录；ctext 站点条款"
                  "禁止抓取且有 Cloudflare 验证，本轮未绕过；中文维基文库连接不可达。"
                  "通供佛寺/宫观/楼阁三类回锚。下次条件：机构订阅 ctext JSON API 后取录，"
                  "或入本地四部丛刊/四库辑本，或 Kanripo 转录发布后按 fetch 脚本同口径拉取。",
    },
    {
        "subject": "天台山記",
        "kind": "佛寺",
        "missing": "源不可达：本轮未取得合规可抓取的公版全文快照",
        "tried": "probe-kanripo-catalog|https://github.com/kanripo/KR-Catalog|no-entry;"
                  "probe-ctext|https://ctext.org/|blocked-by-cloudflare-tos;"
                  "probe-zh-wikisource|https://zh.wikisource.org/|unreachable-000",
        "next": "ctext-institutional-api|https://ctext.org/tools/subscribe|pending;"
                "local-daozang-edition|-|pending;"
                "kanripo-future-repo|-|pending",
        "reason": "《天台山記》（道藏/山记类）：Kanripo 目录无著录；ctext 受站点条款与验证页"
                  "限制未抓取；中文维基文库不可达。通供佛寺/宫观/楼阁三类回锚。下次条件："
                  "机构订阅 ctext API，或入本地道藏/方志辑本，或 Kanripo 发布后拉取。",
    },
    {
        "subject": "洛陽伽藍記",
        "kind": "宫观",
        "missing": "已核该书无此条：快照五卷全文未检得宫观/楼阁专名",
        "tried": "cache-galaji|data_scripts/_cache/洛陽伽藍記-20261205/|scanned-no-vessel-name",
        "next": "recheck-with-yuesheng-fangsheng|-|pending",
        "reason": "已抓《洛陽伽藍記》（後魏楊衒之）快照五卷，逐卷检得佛寺/尼寺/浮圖记事，"
                  "未检得作为专名的道观（觀/宮）与楼阁（閣/樓/臺）条目。本轮不据记事反推专名。",
    },
]


def read_lines(path: str) -> list[str]:
    with open(path, encoding="utf-8") as f:
        return f.read().splitlines()


def clean(raw: str) -> str:
    return re.sub(r"[\s　]+", " ", raw.strip().rstrip("¶").strip())


def juan_of(path: str) -> str:
    for line in read_lines(path)[:12]:
        m = re.match(r"#\+PROPERTY:\s*JUAN\s+(\S.*)", line)
        if m:
            return m.group(1).strip()
    return ""


def load_main(name: str) -> tuple[list[str], dict[str, set[str]], int]:
    path = os.path.join(ENTITY_DIR, name + ".tsv")
    rows = read_lines(path) if os.path.isfile(path) else ["\t".join(MAIN_HEADER)]
    names: set[str] = set()
    aliases: set[str] = set()
    max_no = 0
    for raw in rows[1:]:
        if not raw.strip():
            continue
        cols = raw.split("\t")
        if len(cols) < 2:
            continue
        names.add(cols[1].strip())
        if len(cols) > 2 and cols[2].strip():
            for a in cols[2].replace("、", "|").split("|"):
                aliases.add(a.strip())
        m = re.search(r"-(\d+)$", cols[0])
        if m:
            max_no = max(max_no, int(m.group(1)))
    return rows, {"names": names, "aliases": aliases}, max_no


def append_main(name: str, prefix: str, candidates: list[dict]) -> int:
    rows, existing, max_no = load_main(name)
    added = 0
    for cand in candidates:
        if cand["name"] in existing["names"] or cand["name"] in existing["aliases"]:
            continue
        max_no += 1
        new_id = f"{prefix}-{max_no:03d}"
        rows.append("\t".join([
            new_id, cand["name"], cand["alias"], cand["kind"],
            cand["gloss"], "", "", "", "", "medium",
            cand["source"], f"cache:{cand['file']}:{cand['line']}",
        ]))
        existing["names"].add(cand["name"])
        added += 1
    if added:
        with open(os.path.join(ENTITY_DIR, name + ".tsv"), "w", encoding="utf-8") as f:
            f.write("\n".join(rows) + "\n")
    return added


def load_unresolved_source(name: str) -> tuple[list[str], set[str]]:
    path = os.path.join(ENTITY_DIR, name + "_unresolved.tsv")
    rows = read_lines(path) if os.path.isfile(path) else ["\t".join(UNRES_HEADER)]
    subjects = {r.split("\t", 1)[0].strip() for r in rows[1:] if r.strip()}
    return rows, subjects


def append_unresolved_source(name: str, item: dict) -> bool:
    rows, subjects = load_unresolved_source(name)
    if item["subject"] in subjects:
        return False
    rows.append("\t".join([
        item["subject"], "", item["kind"], item["missing"],
        item["tried"], item["next"], item["reason"],
    ]))
    with open(os.path.join(ENTITY_DIR, name + "_unresolved.tsv"), "w", encoding="utf-8") as f:
        f.write("\n".join(rows) + "\n")
    return True


def load_ledger() -> tuple[list[str], set[str]]:
    path = os.path.join(UNRES_DIR, "entity.tsv")
    rows = read_lines(path) if os.path.isfile(path) else []
    ids = {r.split("\t", 1)[0].strip() for r in rows[2:] if r.strip()}
    return rows, ids


def append_ledger(item: dict) -> bool:
    path = os.path.join(UNRES_DIR, "entity.tsv")
    rows, ids = load_ledger()
    ledger_id = f"entity-{item['subject']}"
    if ledger_id in ids:
        return False
    rows.append("\t".join([
        ledger_id, "entity", item["subject"], item["missing"],
        item["tried"], item["next"],
        "weekly: 周更 CI 重试；底本可达后逐字核对回填",
        "0", "", "NEW", item["reason"],
    ]))
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(rows) + "\n")
    return True


def scan_gazetteer() -> list[dict]:
    """规则 B：地理总志行首/节标后的目录式器名条目。"""
    out: list[dict] = []
    for cache_dir, title in GAZETTEER_BOOKS:
        base = os.path.join(CACHE_DIR, cache_dir)
        if not os.path.isdir(base):
            continue
        for path in sorted(glob.glob(os.path.join(base, "*.txt"))):
            juan = juan_of(path)
            source = f"{title}·{juan}" if juan else title
            for lineno, raw in enumerate(read_lines(path), start=1):
                s = clean(raw)
                if not s:
                    continue
                stripped = s
                #  iterative 剥节标前缀（︹…︺ / 寺觀 / 宮室 / 公署 等）
                changed = True
                while changed:
                    changed = False
                    for label in SECTION_PREFIX:
                        if stripped.startswith(label):
                            stripped = stripped[len(label):].strip()
                            changed = True
                m = ENTRY_RE.match(stripped)
                if not m:
                    continue
                vessel = m.group(1)
                suffix = vessel[-1]
                if vessel in OFFICE_SI or vessel.endswith(OFFICE_SUFFIX):
                    continue
                if vessel[0] in SUFFIX_FIRST:
                    continue
                if any(c in vessel for c in PHRASE_CHARS):
                    continue
                table, kind = SUFFIX_KIND[suffix]
                out.append({
                    "name": vessel, "alias": "", "kind": kind, "table": table,
                    "source": source, "gloss": s,
                    "file": os.path.basename(path), "line": lineno,
                })
    return out


def main() -> int:
    # A. 伽藍記复核标题 → temple
    galaji: list[dict] = []
    galaji_base = os.path.join(CACHE_DIR, "洛陽伽藍記-20261205")
    for name, fname, lineno in GALANJI_CURATED:
        fpath = os.path.join(galaji_base, fname)
        if not os.path.isfile(fpath):
            continue
        line = clean(read_lines(fpath)[lineno - 1])
        galaji.append({"name": name, "alias": "", "kind": "佛寺",
                       "source": "洛陽伽藍記·卷次", "gloss": line,
                       "file": fname, "line": lineno})
    # 卷次取该文件头 JUAN 标注
    for cand in galaji:
        juan = juan_of(os.path.join(galaji_base, cand["file"]))
        cand["source"] = f"洛陽伽藍記·{juan}" if juan else "洛陽伽藍記"

    # B. 地理总志扫描，按表分流
    gaz = scan_gazetteer()
    by_table: dict[str, list[dict]] = {"temple": [], "taoist_temple": [], "tower": []}
    for cand in gaz:
        by_table[cand["table"]].append(cand)

    added_temple = append_main("temple", "temple", galaji + by_table["temple"])
    added_taoist = append_main("taoist_temple", "taoist_temple", by_table["taoist_temple"])
    added_tower = append_main("tower", "tower", by_table["tower"])

    ledger_added = 0
    for item in UNRESOLVED_ITEMS:
        append_unresolved_source("temple", item)
        if append_ledger(item):
            ledger_added += 1

    print(f"temple 新增：{added_temple}（伽藍記 {len(galaji)} + 总志 {len(by_table['temple'])}）")
    print(f"taoist_temple 新增：{added_taoist}（总志 {len(by_table['taoist_temple'])}）")
    print(f"tower 新增：{added_tower}（总志 {len(by_table['tower'])}）")
    print(f"未解台账新增登记：{ledger_added}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
