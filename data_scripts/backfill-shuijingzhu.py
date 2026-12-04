#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""《水经注》表公版底本回填器（纯标准库、离线、幂等）。

为什么:
  map/water/shuijingzhu.tsv 200 行的 note 原带「待公版底本回填」占位，
  当时无底本、置信档实质注入 0。本器直取缓存公版底本
  （``data_scripts/_cache/shuijingzhu-20261202/``：水经.txt 经文 +
  水经注.txt 郦注，水经注疏.txt 仅作阙卷对照），逐条按河名/水名定位
  经文句与郦注段，回填真实文献依据并重定置信档。

口径:
  经文锚点  优先水经.txt 同名篇 body 句；缺失时退水经注.txt 的 △ 经文行。
  郦注锚点  水经注.txt 非 △ 注段（卷内优先，全书兜底）。
  置信档    high  经 + 注双锚定（卷内/同名篇）；
            medium 仅经或仅注一侧锚定；
            low     仅地名/县名沾边或跨卷弱相关，里程方位有歧义；
            unmatched 两底本均未检得，不硬凑。
  新增两列追加到表末（底本 / line），不重排既有七列；line 为锚点底本物理行号（1-based）。

幂等:
  每轮均从底本重新解析、确定性生成，不读上一轮 note；连跑两次 tsv 字节不变。

用法（仓库根）:
  python3 data_scripts/backfill-shuijingzhu.py            # 回填写盘
  python3 data_scripts/backfill-shuijingzhu.py --check     # 只统计不写盘
  python3 data_scripts/backfill-shuijingzhu.py --diagnose  # 逐条打印判定
  python3 data_scripts/backfill-shuijingzhu.py --report   # 四档计数 + 残留实证

红线:
  只写 map/water/shuijingzhu.tsv；不动 huanghe/、paleo_lakes/、books/、
  .kt、总纲契约；不跑 data-manifest.py --update；不联网；不本地编译；不做 git 写。
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                         "shuijingzhu-20261202")
TSV_PATH = os.path.join(REPO_ROOT, "app", "src", "main", "assets",
                        "map", "water", "shuijingzhu.tsv")
JINGWEN_FILE = "水经.txt"
ZHU_FILE = "水经注.txt"
SHU_FILE = "水经注疏.txt"

# 1.1MB 注本阙段的疏本兜底锚点（条目名 → 疏本行号/检索词/摘录提示）。
# 为什么单列：注本渐江水篇脱长湖（镜湖）一段，依任务规则取疏本对照补齐；
# 运行时仍回缓存行校验词在句中，校验不过回落 unmatched，不硬凑。
SHU_OVERRIDES: dict[str, dict] = {
    "鉴湖": {"line": 7402, "term": "镜湖"},
}

# 注本确无专段、且书级泛称不能充当名篇锚点的条目（reach 定位）。
# 为什么单列：如「江水四」注本只存江水一/二/三，泛称「江水」散见他篇，
# 摘他篇泛句充当江水四注锚点属硬凑，故强制注侧落空，降为经侧单锚或 unmatched。
MISSING_ZHU: set[tuple[str, str]] = {
    ("江水", "江水四"),
    ("扬水", "沔水支流"),   # 注本「扬水」仅动词用例，无水名实锚
    ("沱水", "江水支流"),   # 强词嵌在「滹沱水」内，非沱水名篇锚点
}

# 异体字/传写讹写对照：TSV 写法 → 底本候选写法（按命中率优先排序）。
# 为什么显式登记：坊刻/排印本把 邱/丘、涡/过、谷/穀、余/馀 等互讹，
# 不归一就会把同一条水误判成 unmatched；对照只用于检索，引文仍照底本逐字摘录。
VARIANTS: dict[str, list[str]] = {
    "鲍丘水": ["鲍邱水", "鲍丘水"],
    "㶟水": ["漯馀水", "㶟水"],
    "洞过水": ["洞涡水", "洞过水"],
    "穀水": ["谷水", "穀水"],
    "潛水": ["潜水", "潛水"],
    "巨马水": ["巨马河", "巨马水"],
    "庐水": ["庐江水", "庐水"],
    "汨罗水": ["汨水", "汨罗"],
    "浙江水": ["浙江"],
    "涂水": ["滁水", "涂水"],
    "淯水": ["淯水", "氵育水"],
    "滱水": ["滱水", "氵寇水"],
    "沘水": ["沘水", "渒水"],
    "湿余水": ["湿余水", "湿馀水", "湿馀水"],
    "伊水": ["伊水"],
}

# 湖泽津峡汭渠等非水体条目：条目名 → 底本检索词（剥掉类别后缀）。
FEATURE_TERMS: dict[str, list[str]] = {
    "雷夏泽": ["雷夏", "雷泽"],
    "荥泽": ["荥泽", "荥渎"],
    "荥波": ["荥波", "荥播"],
    "菏泽": ["菏泽"],
    "大野泽": ["大野泽", "巨野泽", "钜野泽"],
    "圃田泽": ["圃田泽"],
    "孟津": ["孟津", "盟津"],
    "砥柱": ["砥柱"],
    "洛汭": ["洛汭"],
    "大伾": ["大伾", "大邳"],
    "九河": ["九河"],
    "芍陂": ["芍陂"],
    "洞庭陂": ["洞庭之陂", "洞庭陂", "洞庭湖"],
    "鉴湖": ["鉴湖", "镜湖"],
    "广溪峡": ["广溪峡"],
    "巫峡": ["巫峡"],
    "西陵峡": ["西陵峡"],
    "泉州渠": ["泉州渠"],
    "新河": ["新河"],
    "瓠子河": ["瓠子河", "瓠子"],
    "夏水": ["夏水"],
    "扬水": ["扬水"],
    "襄水": ["襄水"],
    "沙水": ["沙水"],
    "涡水": ["涡水"],
    "涣水": ["涣水"],
    "蕲水": ["蕲水"],
    "泄水": ["泄水"],
    "漻水": ["漻水"],
    "滠水": ["滠水"],
    "零水": ["零水"],
    "仆水": ["仆水", "布仆水"],
    "漯水": ["漯水"],
}

PLACE_SUFFIX = ("水", "泽", "津", "峡", "汭", "陂", "渠", "河", "湖")
VOL_RE = re.compile(r"卷([一二三四五六七八九十]+)")
CN_NUM = {"一": 1, "二": 2, "三": 3, "四": 4, "五": 5, "六": 6, "七": 7,
          "八": 8, "九": 9, "十": 10}


def cn2int(s: str) -> int:
    if s == "十":
        return 10
    if s.startswith("十"):
        return 10 + CN_NUM[s[1]]
    if "十" in s:
        a, b = s.split("十")
        return CN_NUM[a] * 10 + (CN_NUM[b] if b else 0)
    return CN_NUM[s]


def load_lines(fn: str) -> list[str]:
    path = os.path.join(CACHE_DIR, fn)
    with open(path, encoding="utf-8") as fh:
        return fh.read().splitlines()


# ---------------------------------------------------------------------------
# 底本解析
# ---------------------------------------------------------------------------

def _header_tokens(header: str) -> list[str]:
    """名篇头分词：合署篇如「青衣水 桓水若水 沫水 …」按空白/顿号拆开。"""
    parts = re.split(r"[\s、]+", header)
    toks: list[str] = []
    for p in parts:
        if p:
            toks.append(p)
    return toks


def parse_zhu(lines: list[str]) -> list[dict]:
    """解析水经注.txt：卷 / ○水名篇 / △经文行 / 注段。

    section: {vol, header, tokens, hline,
              blocks:[{line,jing,zhu:[{line,text}]}], zhu:[{line,text}]}
    注意：坊刻排印本卷头行可能夹带网页杂质前缀（如「新闻 网页 … 卷三十七」），
    卷号按行内检索而非行首锚定。
    """
    sections: list[dict] = []
    cur_vol = 0
    cur_sec: dict | None = None
    cur_block: dict | None = None
    for i, raw in enumerate(lines, start=1):
        line = raw.strip()
        if not line:
            continue
        m = VOL_RE.search(line)
        if m and (line.startswith("卷") or re.search(r"卷[一二三四五六七八九十]+$", line)):
            cur_vol = cn2int(m.group(1))
            cur_sec, cur_block = None, None
            continue
        if line.startswith("○"):
            raw_header = line[1:].strip()
            # 个别名篇头后被后世补注长段贴在同一行，截到首个标点为止。
            header = re.split(r"[，。《（；、]", raw_header, maxsplit=1)[0].strip()
            cur_sec = {"vol": cur_vol, "header": header,
                       "tokens": _header_tokens(header),
                       "hline": i, "blocks": [], "zhu": []}
            sections.append(cur_sec)
            cur_block = None
            continue
        if line.startswith("△"):
            cur_block = {"line": i, "jing": line[1:].strip(), "zhu": []}
            if cur_sec is None:
                cur_sec = {"vol": cur_vol, "header": "", "tokens": [],
                           "hline": i, "blocks": [], "zhu": []}
                sections.append(cur_sec)
            cur_sec["blocks"].append(cur_block)
            continue
        if cur_sec is not None:
            cur_sec["zhu"].append({"line": i, "text": line})
            if cur_block is not None:
                cur_block["zhu"].append({"line": i, "text": line})
    return sections


def parse_jing(lines: list[str]) -> list[dict]:
    """解析水经.txt：独立成行的水名头 + body 句。"""
    sections: list[dict] = []
    cur: dict | None = None
    for i, raw in enumerate(lines, start=1):
        line = raw.strip()
        if not line:
            continue
        if line in ("卷上", "卷下"):
            continue
        if len(line) <= 5 and not re.search(r"[，。、：]", line):
            cur = {"name": line, "hline": i, "body": []}
            sections.append(cur)
            continue
        if cur is not None:
            cur["body"].append({"line": i, "text": line})
    return sections


def search_terms(name: str) -> tuple[list[str], list[str]]:
    """返回 (强词, 弱词干)。

    强词：异体对照 / 全名 / 特征条目词，可参与全书兜底；
    弱词：去「水」词干，只允许在卷内名篇段内沾边，禁止书级兜底
    （否则「洛」「漳」这类单字词干会在无关篇章误命中）。
    """
    strong: list[str] = []
    for v in VARIANTS.get(name, []):
        if v not in strong:
            strong.append(v)
    if name not in strong:
        strong.append(name)
    if name in FEATURE_TERMS:
        for t in FEATURE_TERMS[name]:
            if t not in strong:
                strong.append(t)
    stem = name[:-1] if name.endswith("水") else name
    weak = [stem] if stem and stem not in strong else []
    return strong, weak


def hit_term(text: str, terms: list[str]) -> str | None:
    for t in terms:
        if t and t in text:
            return t
    return None


# 底本名篇名 + 表内水名用字，用于嵌套名边界守卫：
# 如「涡水」出现在「洞涡水」内部、「渠水」出现在「白渠水」内部，
# 这种内嵌出现不算该水名的独立锚点。
# 地名/地形通用后缀字：不是水名专名成分，不参与「嵌在他名内」的边界拦截。
# 否则「益州沱水」会因前缀「州」被误判为嵌名。
STOP_NAME_CHARS = set(
    "州县城山川口泽陂渠河戍渊阳亭乡关津渚滩石谷泉源派渎沟塘湖野原"
    "陆丘陵冈岸滨洲矶洪潦流波涛澜涧溪峪都邑郭镇堡寨村里聚落阜坂崖"
    "湄涘汀沚皋岩濑湍泷浍洫堰埭堨薮"
)


def _collect_name_chars(sections_zhu: list[dict],
                        sections_jing: list[dict],
                        rows: list[dict]) -> set[str]:
    """收集水名专名用字（仅汉字），供嵌套名边界守卫；标点/地名后缀不入集。"""
    chars: set[str] = set()
    ideograph = re.compile(r"[一-鿿]")
    for s in sections_zhu:
        for tok in s["tokens"]:
            chars.update(c for c in tok if ideograph.match(c))
    for s in sections_jing:
        chars.update(c for c in s["name"] if ideograph.match(c))
    for r in rows:
        chars.update(c for c in r.get("ancientName", "") if ideograph.match(c))
    chars.discard("水")
    chars -= STOP_NAME_CHARS
    return chars


def valid_occurrence(text: str, term: str, name_chars: set[str]) -> int:
    """返回首个独立出现的下标；内嵌于他名则跳过，找不到返回 -1。"""
    start = 0
    while True:
        idx = text.find(term, start)
        if idx < 0:
            return -1
        if idx == 0 or text[idx - 1] not in name_chars:
            return idx
        start = idx + 1


def slice_window(text: str, term: str, before: int, after: int,
                 idx: int = -1) -> str:
    if idx < 0:
        idx = text.find(term)
    if idx < 0:
        return text[: after + len(term)]
    start = max(0, idx - before)
    end = min(len(text), idx + len(term) + after)
    return text[start:end].strip("，。、：； ")


def find_term(text: str, terms: list[str],
              name_chars: set[str]) -> tuple[str, int] | None:
    """返回首个独立命中 (词, 下标)；内嵌他名的出现跳过。"""
    for t in terms:
        if t:
            idx = valid_occurrence(text, t, name_chars)
            if idx >= 0:
                return t, idx
    return None


# ---------------------------------------------------------------------------
# 锚定
# ---------------------------------------------------------------------------

def _sentence(text: str, term: str) -> str:
    return next((s for s in text.split("。") if term in s), text)


def _section_open_anchor(s: dict, term: str,
                         name_chars: set[str]) -> dict:
    """名篇段锚点：段内先检索该水名所在 △ 经文行/注段；
    合署名篇（如「青衣水 桓水若水 沫水 …」）开场经文只提首水名，
    不能拿首水名经文充当他水锚点；段内检不到再回段头行。
    """
    for blk in s["blocks"]:
        hit = find_term(blk["jing"], [term], name_chars)
        if hit:
            t, idx = hit
            return {"file": ZHU_FILE, "line": blk["line"],
                    "snippet": slice_window(blk["jing"], t, 10, 40, idx),
                    "scope": "sec", "term": t, "header": s["header"]}
    for z in s["zhu"]:
        hit = find_term(z["text"], [term], name_chars)
        if hit:
            t, idx = hit
            return {"file": ZHU_FILE, "line": z["line"],
                    "snippet": slice_window(z["text"], t, 12, 50, idx),
                    "scope": "sec", "term": t, "header": s["header"]}
    # 段内检不到：回段头行（表头含水名，属名篇级弱锚）。
    if s["blocks"]:
        blk = s["blocks"][0]
        return {"file": ZHU_FILE, "line": blk["line"],
                "snippet": slice_window(blk["jing"], term, 6, 40),
                "scope": "sec", "term": term, "header": s["header"]}
    return {"file": ZHU_FILE, "line": s["hline"], "snippet": s["header"],
            "scope": "sec", "term": term, "header": s["header"]}


def find_jingwen(name: str, vol: int, sections_jing: list[dict],
                 sections_zhu: list[dict], name_chars: set[str]) -> dict | None:
    """经文锚点：先水经.txt 句内强词命中，再同名篇，再注本 △ 经文行。

    篇名同名但 body 句内未提水名，不算经文锚点（父河开场不等于支流经文）；
    弱词干不产生经文锚点；内嵌他名的出现跳过。
    """
    strong, _weak = search_terms(name)
    # 1) 水经.txt body 句内强词命中（同名篇或父河篇附见）。
    for sec in sections_jing:
        for b in sec["body"]:
            hit = find_term(b["text"], strong, name_chars)
            if hit:
                t, idx = hit
                sent = _sentence(b["text"], t)
                sidx = sent.find(t)
                return {"file": JINGWEN_FILE, "line": b["line"],
                        "snippet": slice_window(sent, t, 10, 40, sidx),
                        "scope": "body", "term": t}
    # 2) 水经.txt 篇名直接相等（弱锚，标 sec）。
    for sec in sections_jing:
        if hit_term(sec["name"], strong) and sec["body"]:
            return {"file": JINGWEN_FILE, "line": sec["body"][0]["line"],
                    "snippet": slice_window(sec["body"][0]["text"],
                                            strong[0], 10, 40),
                    "scope": "sec", "term": strong[0]}
    # 3) 水经注.txt △ 经文行（卷内优先，书级兜底仅收强词）。
    # 注：坊刻本 △ 行常把经文首句与后随郦注散文并在同一行；经文锚点只认
    # 首句（首个句号前），散文段里出现水名不算该水经文（如襄水见沔水注散文）。
    for scope in ("vol", "book"):
        for s in sections_zhu:
            if scope == "vol" and vol and s["vol"] != vol:
                continue
            for blk in s["blocks"]:
                clause = blk["jing"].split("。", 1)[0]
                hit = find_term(clause, strong, name_chars)
                if hit:
                    t, idx = hit
                    return {"file": ZHU_FILE, "line": blk["line"],
                            "snippet": slice_window(clause, t, 10, 40, idx),
                            "scope": scope, "term": t}
    return None


def find_zhu(name: str, vol: int, sections_zhu: list[dict],
             name_chars: set[str]) -> dict | None:
    """郦注锚点：卷内名篇段 → 卷内注段 → 书级名篇段 → 书级注段 → 卷内弱词干。

    名篇段命中（表头含水名）取段开场行；注段命中取所在段；
    书级兜底仅收强词，标 book 供降档；内嵌他名的出现跳过。
    """
    strong, weak = search_terms(name)

    def section_entries(s: dict):
        """段内可检索条目：注段 + 各 △ 经文块（块内 trailing 注一并收）。"""
        for z in s["zhu"]:
            yield z["line"], z["text"]
        for blk in s["blocks"]:
            yield blk["line"], blk["jing"]
            for z in blk["zhu"]:
                yield z["line"], z["text"]

    def header_match(s: dict, terms: list[str]) -> str | None:
        for t in terms:
            for tok in s["tokens"]:
                if t == tok:
                    return t
                # 同名干嵌在他名内（涡水⊂洞涡水、漳水⊂浊漳水）不算名篇命中。
                j = tok.find(t)
                if j > 0 and tok[j - 1] not in name_chars:
                    return t
        return None

    def header_search(scope: str) -> dict | None:
        # 先单名专篇，后合署名篇：合署篇开场经文只提首水名，
        # 专篇（如独立 ○夷水）优先于合署总目篇；合署篇还须段内
        # 确实检到该水名条目，否则视为总目沾边，放行给段内检索。
        dedicated = [s for s in sections_zhu if len(s["tokens"]) == 1]
        combined = [s for s in sections_zhu if len(s["tokens"]) > 1]
        for pool in (dedicated, combined):
            for s in pool:
                if scope == "vol" and vol and s["vol"] != vol:
                    continue
                t = header_match(s, strong)
                if not t:
                    continue
                if pool is combined and not any(
                        find_term(text, [t], name_chars)
                        for _, text in section_entries(s)):
                    continue
                anc = _section_open_anchor(s, t, name_chars)
                anc["scope"] = scope
                return anc
        return None

    # 1) 卷内名篇段
    anc = header_search("vol")
    if anc:
        return anc
    # 2) 卷内注段/经文块强词全名。
    for s in sections_zhu:
        if vol and s["vol"] != vol:
            continue
        for ln, text in section_entries(s):
            hit = find_term(text, strong, name_chars)
            if hit:
                t, idx = hit
                return {"file": ZHU_FILE, "line": ln,
                        "snippet": slice_window(text, t, 12, 50, idx),
                        "scope": "vol", "term": t, "header": s["header"]}
    # 3) 书级名篇段（强词）：卷号与底本卷次歧出时，跨卷同名篇兜底。
    anc = header_search("book")
    if anc:
        return anc
    # 4) 书级注段/经文块（仅强词）。
    for s in sections_zhu:
        for ln, text in section_entries(s):
            hit = find_term(text, strong, name_chars)
            if hit:
                t, idx = hit
                return {"file": ZHU_FILE, "line": ln,
                        "snippet": slice_window(text, t, 12, 50, idx),
                        "scope": "book", "term": t, "header": s["header"]}
    # 5) 卷内注段弱词干（末位兜底；县名/地名沾边由 decide 降 low）。
    if weak:
        for s in sections_zhu:
            if vol and s["vol"] != vol:
                continue
            for ln, text in section_entries(s):
                hit = find_term(text, weak, name_chars)
                if hit:
                    t, idx = hit
                    return {"file": ZHU_FILE, "line": ln,
                            "snippet": slice_window(text, t, 12, 50, idx),
                            "scope": "vol", "term": t, "header": s["header"]}
    return None


def decide(jing: dict | None, zhu: dict | None,
           name: str, reach: str) -> str:
    """按双锚定情况落四档。

    high   经 + 注双锚，且卷内名篇段命中（非书级兜底）。
    medium 仅单侧锚定；或双锚但一侧来自书级跨卷兜底。
    low    仅词干在县名/地名中沾边，里程方位有歧义。
    unmatched 两底本均未检得。
    """
    strong, weak = search_terms(name)

    def stem_only(side: dict) -> bool:
        return bool(weak) and side.get("term") == weak[0]

    if jing and zhu:
        if jing["scope"] == "book" or zhu["scope"] == "book":
            return "medium"
        if stem_only(zhu):
            return "low"
        return "high"
    if jing or zhu:
        side = jing or zhu
        if side["scope"] == "book" or stem_only(side):
            return "low"
        return "medium"
    return "unmatched"


PLACEHOLDER_PATTERNS = [
    "经文出/径县名待公版底本回填。",
    "经文所出所径与今河连接待公版底本回填核验。",
    "古今河名对照待底本核验。",
    "待公版底本回填",
]


def clean_preamble(note: str) -> str:
    for p in PLACEHOLDER_PATTERNS:
        note = note.replace(p, "")
    # 幂等：重跑时上一轮已写入的证据段（经文：…｜注：…）整段截除，
    # 只保留原始语境前缀，避免证据重复拼接。
    note = re.split(r"[；;]\s*经文：", note, maxsplit=1)[0]
    note = re.split(r"经文：", note, maxsplit=1)[0]
    return note.strip("；;。 ")


def build_note(preamble: str, jing: dict | None, zhu: dict | None) -> str:
    parts: list[str] = []
    if jing:
        parts.append("经文：%s" % jing["snippet"])
    else:
        parts.append("经文：底本未见该水名经文锚点")
    if zhu:
        parts.append("注：%s" % zhu["snippet"])
    else:
        parts.append("注：底本郦注未见该水名锚点")
    evidence = "｜".join(parts)
    return ("%s；%s" % (preamble, evidence)) if preamble else evidence


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[1])
    ap.add_argument("--check", action="store_true", help="只统计不写盘")
    ap.add_argument("--diagnose", action="store_true", help="逐条打印判定")
    ap.add_argument("--report", action="store_true", help="打印四档计数")
    args = ap.parse_args(argv)

    jing_lines = load_lines(JINGWEN_FILE)
    zhu_lines = load_lines(ZHU_FILE)
    shu_lines = load_lines(SHU_FILE)
    sections_jing = parse_jing(jing_lines)
    sections_zhu = parse_zhu(zhu_lines)

    with open(TSV_PATH, encoding="utf-8", newline="") as fh:
        reader = csv.reader(fh, delimiter="\t")
        rows = [r for r in reader if any(c.strip() for c in r)]
    header, body = rows[0], rows[1:]
    dict_rows = [dict(zip(header, r)) for r in body]
    name_chars = _collect_name_chars(sections_zhu, sections_jing, dict_rows)

    # 既有列不许重排；底本 / line 追加到末尾。
    if "底本" not in header:
        header = header + ["底本", "line"]

    out_rows: list[list[str]] = [header]
    counts = {"high": 0, "medium": 0, "low": 0, "unmatched": 0}
    residual = 0
    failed = 0
    diagnostics: list[dict] = []

    for row in body:
        row = row + [""] * (len(header) - len(row))
        river, reach, name, modern, note, source, confidence = row[:7]
        m = VOL_RE.search(source or "")
        vol = cn2int(m.group(1)) if m else 0

        jing = find_jingwen(name, vol, sections_jing, sections_zhu, name_chars)
        zhu = find_zhu(name, vol, sections_zhu, name_chars)
        # 注本阙段：疏本兜底锚点，运行时回缓存行校验词在句中。
        if zhu is None and name in SHU_OVERRIDES:
            ov = SHU_OVERRIDES[name]
            if 0 < ov["line"] <= len(shu_lines):
                shu_text = shu_lines[ov["line"] - 1]
                if ov["term"] in shu_text:
                    zhu = {"file": SHU_FILE, "line": ov["line"],
                           "snippet": slice_window(shu_text, ov["term"], 8, 48),
                           "scope": "book", "term": ov["term"],
                           "header": "疏本补阙"}
        if (name, reach) in MISSING_ZHU:
            zhu = None
        level = decide(jing, zhu, name, reach)

        preamble = clean_preamble(note)
        new_note = build_note(preamble, jing, zhu)
        anchor = zhu or jing
        diaben = anchor["file"] if anchor else ""
        line_no = str(anchor["line"]) if anchor else ""

        counts[level] += 1
        if "待公版底本回填" in new_note:
            residual += 1
        if level == "unmatched":
            failed += 1

        # 前四列（河名/河段/古名/今名）原样保留；note、source、confidence
        # 原位更新；底本、line 追加表末。
        out = row[:4] + [new_note, source, level, diaben, line_no]
        out_rows.append(out)
        diagnostics.append({"name": name, "reach": reach, "vol": vol,
                             "level": level, "jing": jing, "zhu": zhu,
                             "diaben": diaben, "line": line_no})

    if args.diagnose:
        for d in diagnostics:
            j = "" if not d["jing"] else "%s#L%s" % (
                d["jing"]["file"], d["jing"]["line"])
            z = "" if not d["zhu"] else "%s#L%s" % (
                d["zhu"]["file"], d["zhu"]["line"])
            print("%-4s %-6s %-8s 经=%-18s 注=%-18s %s" % (
                d["level"], d["vol"], d["name"], j, z, d["reach"]))

    if args.report or args.diagnose:
        total = sum(counts.values())
        print("四档: high=%d medium=%d low=%d unmatched=%d 合计=%d"
              % (counts["high"], counts["medium"], counts["low"],
                 counts["unmatched"], total))
        print("残留「待公版底本回填」=%d  回源失败(unmatched)=%d"
              % (residual, failed))

    if not args.check:
        with open(TSV_PATH, "w", encoding="utf-8", newline="") as fh:
            w = csv.writer(fh, delimiter="\t", lineterminator="\n")
            w.writerows(out_rows)
        if args.report:
            print("已写盘: %s" % os.path.relpath(TSV_PATH, REPO_ROOT))

    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
