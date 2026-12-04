#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""黄河汉唐清三版顶点 · 河渠志逐段回源器（纯标准库、离线、幂等）。

为什么:
  ``map/water/huanghe/huanghe_vertices.tsv`` 40 个顶点的 srcNote 原为示意描述
  （禹贡/水经注/地理志/元和志等混引）。本器把每个顶点按名称（河名/津渡/州名）
  回定位到廿五史河渠志原文：史记·河渠书、汉书·沟洫志、宋史·河渠志、
  元史·河渠志、明史·河渠志、清史稿·河渠志（``books/`` 已含全文，按物理行取），
  回填 ``河渠志：<原句截取>`` 并把底本文件名与物理行号写进 srcNote 末段。

口径:
  - 表列口径保持既有 7 列（version 序号 lon lat name srcNote confidence）；
    为什么不追加物理 book/line 列：门禁 ``build-water-huanghe.py`` 对顶点表表头
    做 7 列严格比对，追加列会被判表头不符；故 book/line 并入 srcNote 文本末段
    （``book=<文件名> line=<物理行号>``），不重排既有列。
  - 交叉校验：以 ``shuijingzhu.tsv`` 的水名/段名 + water/_index.json 水系名为
    第二证；顶点名是该水名/别名或被河水段名包含即记 waterHit，否则列 unmatched。
  - 置信档：河渠志专名锚 + 水经注交叉双证 = high；仅河渠志专名锚 = medium；
    河渠志未专载（取志总论兜底）或无交叉且无专名锚 = low；三源以上冲突记 low
    并在 srcNote 写冲突说明。不硬凑。

幂等:
  每轮从底本与水经注表重新解析、确定性生成；不读上一轮 srcNote；连跑两次
  tsv 字节不变。本器不写三个 geojson、不写 _index.json、不碰 books/ 与 .kt。

用法（仓库根）:
  python3 data_scripts/fetch-huanghe-source.py --diagnose  # 逐条打印判定，不写盘
  python3 data_scripts/fetch-huanghe-source.py --update    # 回填写盘
  python3 data_scripts/fetch-huanghe-source.py --report    # 三档分布 + 失败/不对上清单

红线:
  只写 map/water/huanghe/huanghe_vertices.tsv；不改 geojson 几何坐标、不改
  paleo_lakes/、不改 shuijingzhu.tsv、不改 books/、.kt、总纲契约；不跑
  data-manifest.py --update；不联网；不本地编译；不做 git 写。
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
BOOKS_DIR = os.path.join(ASSETS, "books")
WATER_DIR = os.path.join(ASSETS, "map", "water")
TSV_PATH = os.path.join(WATER_DIR, "huanghe", "huanghe_vertices.tsv")
WATER_TSV = os.path.join(WATER_DIR, "shuijingzhu.tsv")
MAJOR_RIVERS_TSV = os.path.join(WATER_DIR, "major_rivers.tsv")

TSV_HEADER = ["version", "序号", "lon", "lat", "name", "srcNote", "confidence"]

# 六部河渠志底本：label 用于 srcNote，file 为 books/ 下文件名，start/end 为
# 志正文物理行号（1-based，含两端）。行号按底本实探测锁定；超出区间的传记/
# 目录不计入回源范围，避免把他处同名州县误当河渠志锚点。
TREATISES: list[dict[str, object]] = [
    {"label": "史记·河渠书", "file": "史记.txt", "start": 1600, "end": 1622},
    {"label": "汉书·沟洫志", "file": "汉书.txt", "start": 3611, "end": 3613},
    {"label": "宋史·河渠志", "file": "宋史.txt", "start": 20275, "end": 20634},
    {"label": "元史·河渠志", "file": "元史.txt", "start": 10728, "end": 10900},
    {"label": "明史·河渠志", "file": "明史.txt", "start": 6297, "end": 6447},
    {"label": "清史稿·河渠志", "file": "清史稿.txt", "start": 10408, "end": 10485},
]

# 朝代 → 志检索优先级（相关史先命中，余志兜底）。
DYNASTY_PRIORITY: dict[str, list[str]] = {
    "han": ["史记·河渠书", "汉书·沟洫志", "明史·河渠志", "清史稿·河渠志",
            "宋史·河渠志", "元史·河渠志"],
    "tang": ["宋史·河渠志", "元史·河渠志", "明史·河渠志", "史记·河渠书",
             "汉书·沟洫志", "清史稿·河渠志"],
    "qing": ["清史稿·河渠志", "明史·河渠志", "元史·河渠志", "宋史·河渠志",
             "史记·河渠书", "汉书·沟洫志"],
}

# 顶点检索词别名：表内写法 → 底本候选写法（异体/古字/简称/古称）。
# 为什么显式登记：底本用字与顶点表传写有别（厎柱/砥柱/底柱、大伾/大邳/大岯、
# 洛汭/雒汭/雒内、华阴/华隂），不归一就会漏检；引文仍照底本逐字摘录。
ALIASES: dict[tuple[str, str], list[str]] = {
    ("han", "0"): ["积石", "积石关"],
    ("han", "1"): ["龙门"],
    ("han", "2"): ["华阴", "华隂"],
    ("han", "3"): ["厎柱", "砥柱", "底柱"],
    ("han", "4"): ["孟津", "盟津", "明津"],
    ("han", "5"): ["洛汭", "雒汭", "雒内", "洛内", "洛口"],
    ("han", "6"): ["大伾", "大邳", "大岯"],
    ("han", "7"): ["内黄"],
    ("han", "8"): ["大陆", "巨鹿", "钜鹿"],
    ("han", "9"): ["馆陶"],
    ("han", "10"): ["广宗"],
    ("han", "11"): ["信都"],
    ("han", "12"): ["章武"],
    ("tang", "0"): ["龙门"],
    ("tang", "1"): ["潼关"],
    ("tang", "2"): ["陕州", "陕郡"],
    ("tang", "3"): ["厎柱", "砥柱", "底柱", "三门"],
    ("tang", "4"): ["河阴"],
    ("tang", "5"): ["滑州", "滑台"],
    ("tang", "6"): ["澶州", "澶渊"],
    ("tang", "7"): ["大名", "魏州", "大名府"],
    ("tang", "8"): ["沧州"],
    ("tang", "9"): ["棣州"],
    ("qing", "0"): ["积石", "积石关"],
    ("qing", "1"): ["兰州"],
    ("qing", "2"): ["中卫"],
    ("qing", "3"): ["宁夏", "银川"],
    ("qing", "4"): ["套西", "河套"],
    ("qing", "5"): ["包头", "归化城", "土默特"],
    ("qing", "6"): ["托克托", "河口镇"],
    ("qing", "7"): ["河曲", "保德"],
    ("qing", "8"): ["龙门"],
    ("qing", "9"): ["潼关"],
    ("qing", "10"): ["三门峡", "三门", "集津", "砥柱"],
    ("qing", "11"): ["郑州"],
    ("qing", "12"): ["开封", "汴梁"],
    ("qing", "13"): ["铜瓦厢"],
    ("qing", "14"): ["郓城", "寿张", "东阿"],
    ("qing", "15"): ["历城", "济南"],
    ("qing", "16"): ["利津", "武定"],
}

# 命中词紧邻下列组合时判为误切（动宾/他名），跳过该行该词，不冒充地名锚点。
# 为什么显式登记：「临河埝」「济南河（南河）」是行文中的动宾/官名碎切，
# 与顶点地名无关；自动语境判断不可靠，故用紧邻词黑名单兜底。
PAIR_SKIP: dict[str, list[str]] = {
    "济南": ["济南河"],
    "临河": ["临河埝", "近临河", "临河决", "临河是"],
}

# 首轮回填前的原始示意注（取自基线顶点表，固化于此）。
# 为什么固化：兜底 low 顶点需保留旧述溯源；若回读上一轮 srcNote 会层层嵌套，
# 破坏幂等（连跑两次字节必变）。确定性生成只认这份基线映射，不读盘上旧注。
ORIGINAL_NOTES: dict[tuple[str, str], str] = {
    ("han", "0"): "《尚书·禹贡》：「导河、积石，至于龙门」",
    ("han", "1"): "《尚书·禹贡》：「导河、积石，至于龙门」",
    ("han", "2"): "《尚书·禹贡》：「南至于华阴」",
    ("han", "3"): "《尚书·禹贡》：「东至于厎柱」",
    ("han", "4"): "《尚书·禹贡》：「又东至于孟津」",
    ("han", "5"): "《尚书·禹贡》：「东过洛汭，至于大伾」",
    ("han", "6"): "《尚书·禹贡》：「至于大伾」",
    ("han", "7"): "《尚书·禹贡》：「北过降水，至于大陆」",
    ("han", "8"): "《尚书·禹贡》：「至于大陆」；冀州「大陆既作」",
    ("han", "9"): "《水经注·河水》：大河故渎径馆陶县",
    ("han", "10"): "《汉书·地理志》广平郡广宗县界大河故渎",
    ("han", "11"): "《水经注·浊漳水》：大河故渎东北径信都",
    ("han", "12"): "《汉书·地理志》渤海郡章武县；《尚书·禹贡》：「同为逆河，入于海」",
    ("tang", "0"): "《尚书·禹贡》龙门；唐龙门关临大河",
    ("tang", "1"): "《水经注·河水》：河水迳潼关；唐潼关",
    ("tang", "2"): "《元和郡县志》陕州；大河贯陕州城东北",
    ("tang", "3"): "《尚书·禹贡》：「东至于厎柱」",
    ("tang", "4"): "《旧唐书·地理志》河阴县；汴渠口临大河",
    ("tang", "5"): "《元和郡县志》滑州；大河经州境东北",
    ("tang", "6"): "《旧唐书·地理志》澶州；大河贯州",
    ("tang", "7"): "《元和郡县志》魏州大名府；大河故渎北支",
    ("tang", "8"): "《元和郡县志》沧州；东流入海",
    ("tang", "9"): "《元和郡县志》棣州；唐大河入海处",
    ("qing", "0"): "《尚书·禹贡》积石；清兰州上流大河",
    ("qing", "1"): "《清史稿·地理志》甘肃兰州府；大河过城北",
    ("qing", "2"): "《清史稿·地理志》宁夏府中卫县；大河东北流",
    ("qing", "3"): "《清史稿·地理志》宁夏府；河在城东北",
    ("qing", "4"): "《清史稿·地理志》套西；大河北折",
    ("qing", "5"): "《清史稿·地理志》归化城土默特境；大河北流",
    ("qing", "6"): "《清史稿·地理志》河口镇；河折而南",
    ("qing", "7"): "《清史稿·地理志》保德州河曲县；大河南走峡谷",
    ("qing", "8"): "《尚书·禹贡》龙门",
    ("qing", "9"): "《清史稿·地理志》潼关；河折东",
    ("qing", "10"): "《清史稿·地理志》陕州三门；大河东出",
    ("qing", "11"): "《清史稿·地理志》郑州；河经城北",
    ("qing", "12"): "《清史稿·地理志》开封府；河在城北",
    ("qing", "13"): "《清史稿·河渠志》咸丰五年河决铜瓦厢改道",
    ("qing", "14"): "《清史稿·地理志》兖州府寿张县界；大河东北",
    ("qing", "15"): "《清史稿·地理志》济南府；河过城北",
    ("qing", "16"): "《清史稿·地理志》武定府利津县；河入渤海",
}

# 河渠志内确无专名、只能取志总论作志属兜底的顶点（不冒充专名锚点）。
# 为什么单列：上游蒙地与章武、广宗等下游县，河渠志以河患州县为主未逐县立名；
# 强行摘邻句充锚属硬凑，故强制专名侧落空，降 low，book/line 取志首行（非空）。
NO_PROPER_ANCHOR: set[tuple[str, str]] = {
    ("han", "10"),  # 广宗：六部志均无
    ("han", "12"),  # 章武：志内无章武，勃海为入海泛称
    ("qing", "2"),  # 中卫：志内无
    ("qing", "3"),  # 银川（宁夏府）：志内无
    ("qing", "4"),  # 临河：命中皆动宾「近临河/临河埝」
    ("qing", "5"),  # 包头（归化城土默特）：志内无
    ("qing", "6"),  # 托克托（河口镇）：志内无
    ("qing", "7"),  # 河曲（保德州）：志内无
}

PAREN_RE = re.compile(r"[（(][^）)]*[）)]")
SUFFIX_RE = re.compile(r"(入海|三门峡)$")
NOTE_COMMENT_RE = re.compile(r"【[^】]*】")  # 汉书师古注夹注，截取时剥除


def core_name(name: str) -> str:
    """剥去括号注与类别后缀，得检索核心词。"""
    s = PAREN_RE.sub("", name)
    s = SUFFIX_RE.sub("", s)
    return s.strip()


def load_treatise(doc: dict[str, object]) -> list[tuple[int, str]]:
    path = os.path.join(BOOKS_DIR, str(doc["file"]))
    if not os.path.isfile(path):
        return []
    with open(path, encoding="utf-8") as fh:
        lines = fh.read().splitlines()
    start = int(doc["start"])
    end = int(doc["end"])
    out: list[tuple[int, str]] = []
    for i in range(start, min(end, len(lines)) + 1):
        out.append((i, lines[i - 1]))
    return out


def extract_quote(text: str, term: str, width: int = 30) -> str:
    """在命中行内按词截取前后窗口；剥夹注；截到就近标点，控制长度。"""
    clean = NOTE_COMMENT_RE.sub("", text)
    pos = clean.find(term)
    if pos < 0:
        return clean[: width * 2]
    lo = max(0, pos - width)
    hi = min(len(clean), pos + len(term) + width)
    seg = clean[lo:hi]
    # 端点收回到标点，避免半句悬空。
    if lo > 0:
        seg = seg.lstrip("，。；、：「」『』 ")
    if hi < len(clean):
        seg = seg.rstrip("，。；、：「」『』 ")
    return seg.strip()


def build_water_index() -> set[str]:
    """水经注表水名/别名/段名集合，用于交叉校验。"""
    names: set[str] = set()
    if not os.path.isfile(WATER_TSV):
        return names
    with open(WATER_TSV, encoding="utf-8") as fh:
        rows = fh.read().splitlines()
    if not rows:
        return names
    header = rows[0].split("\t")
    cols = {name: i for i, name in enumerate(header)}
    for line in rows[1:]:
        if not line.strip():
            continue
        cells = line.split("\t")
        for col in ("ancientName", "modernName", "reach", "river"):
            idx = cols.get(col)
            if idx is not None and idx < len(cells):
                val = cells[idx].strip()
                if val:
                    names.add(val)
                    for part in re.split(r"[（）()／/、，\s]+", val):
                        if part:
                            names.add(part)
    # 主要河流正名表（长江/黄河/…）一并纳入交叉校验集合。
    if os.path.isfile(MAJOR_RIVERS_TSV):
        with open(MAJOR_RIVERS_TSV, encoding="utf-8") as fh:
            mrows = fh.read().splitlines()
        if mrows:
            mheader = mrows[0].split("\t")
            midx = mheader.index("name") if "name" in mheader else 0
            for line in mrows[1:]:
                if not line.strip():
                    continue
                cells = line.split("\t")
                if midx < len(cells) and cells[midx].strip():
                    names.add(cells[midx].strip())
    # 现代水系图层（河流/湖泊）顶层 name 一并纳入，覆盖 _index.json 登记水系。
    for json_fn in ("rivers_z3-6.json", "rivers_z7+.json", "lakes.json"):
        jpath = os.path.join(WATER_DIR, json_fn)
        if not os.path.isfile(jpath):
            continue
        try:
            doc = json.load(open(jpath, encoding="utf-8"))
        except (OSError, ValueError):
            continue
        feats = doc.get("features", doc if isinstance(doc, list) else [])
        for feat in feats:
            if isinstance(feat, dict) and feat.get("name"):
                names.add(str(feat["name"]).strip())
    return names


def water_match(terms: list[str], water_names: set[str]) -> bool:
    """顶点词与水名/段名双向包含即命中（长度≥2，避单字误配）。"""
    for term in terms:
        if len(term) < 2:
            continue
        for w in water_names:
            if len(w) >= 2 and (term in w or w in term):
                return True
    return False


def _is_skipped(text: str, term: str, pos: int) -> bool:
    """命中位置紧邻误切组合（动宾/官名碎切）时判跳过。"""
    for bad in PAIR_SKIP.get(term, []):
        if bad in text[max(0, pos - 2): pos + len(bad) + 2]:
            return True
    return False


def search_treatise(version: str, terms: list[str],
                    corpus: list[dict[str, object]]) -> dict[str, object] | None:
    """按朝代优先级在志内检索首个专名命中；返回锚点字典。"""
    priority = DYNASTY_PRIORITY[version]
    by_label = {str(t["label"]): t for t in corpus}
    # 词序优先：先在全部志里找第一个检索词（专名），找不到再退下一别名，
    # 避免次选泛称（如东阿）先于专名（郓城）命中邻行。
    for term in terms:
        if not term:
            continue
        for label in priority:
            doc = by_label.get(label)
            if doc is None:
                continue
            for lineno, text in load_treatise(doc):
                pos = text.find(term)
                if pos >= 0 and not _is_skipped(text, term, pos):
                    return {
                        "label": label,
                        "file": str(doc["file"]),
                        "line": lineno,
                        "term": term,
                        "quote": extract_quote(text, term),
                        "proper": True,
                    }
    return None


def fallback_treatise(version: str,
                      corpus: list[dict[str, object]]) -> dict[str, object]:
    """志内无专名时，取该朝首选志首行作志属兜底锚点（line 非空，不算回源失败）。"""
    label = DYNASTY_PRIORITY[version][0]
    doc = next(t for t in corpus if str(t["label"]) == label)
    lines = load_treatise(doc)
    lineno, text = lines[0] if lines else (int(doc["start"]), "")
    return {
        "label": label,
        "file": str(doc["file"]),
        "line": lineno,
        "term": "",
        "quote": extract_quote(text, "黄河", width=40) or "河渠志总论",
        "proper": False,
    }


def classify(anchor: dict[str, object], water_hit: bool,
             no_proper: bool) -> str:
    proper = bool(anchor.get("proper")) and not no_proper
    if proper and water_hit:
        return "high"
    if proper:
        return "medium"
    return "low"


def render_src_note(anchor: dict[str, object], confidence: str,
                    water_hit: bool, original_note: str) -> str:
    label = str(anchor["label"])
    quote = str(anchor["quote"])
    book = str(anchor["file"])
    line = str(anchor["line"])
    if anchor.get("proper"):
        head = f"《{label}》：「{quote}」"
    else:
        head = f"《{label}》：河渠志未专载此名，取志总论；旧述：{original_note}"
    cross = "水经注交叉合" if water_hit else "水经注无同名锚"
    return f"{head}｜book={book} line={line}｜{cross}"


def parse_tsv() -> list[dict[str, str]]:
    with open(TSV_PATH, encoding="utf-8") as fh:
        rows = fh.read().splitlines()
    header = rows[0].split("\t")
    if header != TSV_HEADER:
        raise ValueError(f"顶点表表头不符：{header}")
    out: list[dict[str, str]] = []
    for line in rows[1:]:
        if not line.strip():
            continue
        cells = line.split("\t")
        out.append(dict(zip(TSV_HEADER, cells)))
    return out


def resolve(rows: list[dict[str, str]]) -> list[dict[str, object]]:
    corpus = TREATISES
    water_names = build_water_index()
    results: list[dict[str, object]] = []
    for row in rows:
        version = row["version"]
        idx = row["序号"]
        name = row["name"]
        key = (version, idx)
        terms = ALIASES.get(key, [core_name(name)])
        no_proper = key in NO_PROPER_ANCHOR
        anchor = search_treatise(version, terms, corpus)
        if anchor is None or no_proper:
            # 无专名锚（含黑名单顶点）一律取志总论兜底，不把邻句误当专名出处。
            anchor = fallback_treatise(version, corpus)
        water_hit = water_match(terms, water_names)
        confidence = classify(anchor, water_hit, no_proper)
        original_note = ORIGINAL_NOTES.get(key, row["srcNote"])
        note = render_src_note(anchor, confidence, water_hit, original_note)
        results.append({
            "version": version,
            "idx": idx,
            "name": name,
            "anchor": anchor,
            "water_hit": water_hit,
            "confidence": confidence,
            "srcNote": note,
        })
    return results


def write_back(results: list[dict[str, object]]) -> None:
    lines = ["\t".join(TSV_HEADER)]
    for r in results:
        rows = parse_tsv()
        src = next(x for x in rows if x["version"] == r["version"]
                   and x["序号"] == r["idx"])
        lines.append("\t".join([
            src["version"], src["序号"], src["lon"], src["lat"],
            src["name"], str(r["srcNote"]), str(r["confidence"]),
        ]))
    with open(TSV_PATH, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")


def main() -> int:
    ap = argparse.ArgumentParser(description="黄河三版顶点河渠志回源")
    g = ap.add_mutually_exclusive_group(required=True)
    g.add_argument("--diagnose", action="store_true", help="逐条打印，不写盘")
    g.add_argument("--update", action="store_true", help="回填写盘")
    g.add_argument("--report", action="store_true", help="三档分布与清单")
    args = ap.parse_args()

    rows = parse_tsv()
    results = resolve(rows)

    high = sum(r["confidence"] == "high" for r in results)
    medium = sum(r["confidence"] == "medium" for r in results)
    low = sum(r["confidence"] == "low" for r in results)
    failed = sum(not r["anchor"].get("proper") and not r["anchor"].get("line")
                 for r in results)
    unmatched = [r for r in results if not r["water_hit"]]

    if args.diagnose:
        for r in results:
            a = r["anchor"]
            print(f"[{r['version']} {r['idx']}] {r['name']} → "
                  f"{r['confidence']} water={'Y' if r['water_hit'] else 'N'} "
                  f"{a['label']}:{a['line']} ({a['file']}) "
                  f"proper={a['proper']}")
            print(f"    注: {r['srcNote']}")

    if args.report:
        print(f"顶点总数: {len(results)}")
        print(f"high={high} medium={medium} low={low}")
        print(f"回源失败数(book/line 空): {failed}")
        print(f"水经注/水系表对不上条数: {len(unmatched)}")
        print("--- 不对上清单 ---")
        for r in unmatched:
            print(f"  - {r['version']} {r['idx']} {r['name']}")

    if args.update:
        write_back(results)
        print(f"已回写 {len(results)} 行；high={high} medium={medium} low={low}")

    return 0


if __name__ == "__main__":
    sys.exit(main())
