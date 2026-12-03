#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · D-12 阅读资产生成器（平行文本层 / 注释层 / 曲包元数据）。

职责（对应 ``docs/原文摘取-数据源段-20261202.md`` L122「D-12 阅读资产，
平行文本、注释、曲包十二首」）：
- ``parallel/``：本地同书异本的分段对校层。中文原文与公版英译原文成对者优先；
  本地语料没有成对译本时，退而取同一著作的两个本地整理本做异本对校，
  不自行翻译充当译文。每段 ``zh`` / ``other`` 必须是各自底本物理行的逐字子串，
  锚点写 ``书名::行号``（1-based），可逐字回查。
- ``notes/``：注疏底本与类书/政书引文派生的注释条目。``lemma`` 为底本原文词，
  ``gloss`` 为底本（books/）或类书索引（lexicon/leishu、lexicon/dianzhang）
  行内逐字子串；``type`` 取 训诂 / 名物 / 地理 / 音注 / 异文。
- ``music/``：十二首公版古曲元数据。曲包**不含音频文件**，只登记元数据；
  ``score_ref`` 指向本地记谱文字出处，本地无减字谱底本时写 ``null``。

纪律
- 纯标准库；只读 ``books/`` 与 ``lexicon/``，不回写；不联网；不碰 .kt 与契约闸。
- 幂等：行序按（id、段号、行号）排定，产物无时间戳、无随机序；``--check``
  重算产物并与磁盘逐字节比对，同时跑抽样回源自检，末行门禁行。
- 内存：按书名分文件流式读，不把 1.1G 语料整读进内存；单进程，无 O(n²) 比对。
- 抽样口径：平行文本与注释按总数千分之三抽（下限每对 2 段 / 注释 8 条），
  曲目十二首全量核对，不写死条数。

用法（仓库根）：
  python3 data_scripts/build-reading-assets.py            # = --update
  python3 data_scripts/build-reading-assets.py --update
  python3 data_scripts/build-reading-assets.py --check
"""
from __future__ import annotations

import hashlib
import json
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
LEX_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "lexicon")
READING_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "reading")
PARALLEL_DIR = os.path.join(READING_DIR, "parallel")
NOTES_DIR = os.path.join(READING_DIR, "notes")
MUSIC_DIR = os.path.join(READING_DIR, "music")
CATALOG_PATH = os.path.join(BOOKS_DIR, "_catalog.tsv")
# 字典快照缓存（D-01c 登记；只读，不回写、不联网）。
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache", "dict-20261202")
DUANZHU_DIR = os.path.join(CACHE_DIR, "shuowen-duanzhu", "Codes", "data")
HDIC_DIR = os.path.join(CACHE_DIR, "pr-hdic")

# 每对异本最多落多少段（源耗尽为止；超出则按行号等距抽样，保证确定性）。
MAX_SEG_PER_PAIR = 200
# 类书/政书候选源每个底本最多落多少条（源文件大，先收可回源的一截）。
MAX_PER_LEISHU_BOOK = 300
# 释义片段截取长度（仍是原行逐字子串，不补字、不改字）。
GLOSS_MAX = 48
SEG_MAX = 48

def read_lines(fname: str) -> list[tuple[int, str]]:
    """流式读底本，返回 (1-based 行号, 原文行)；行末换行已剥离。"""
    path = os.path.join(BOOKS_DIR, fname)
    out: list[tuple[int, str]] = []
    with open(path, encoding="utf-8", errors="ignore") as fh:
        for lineno, raw in enumerate(fh, start=1):
            out.append((lineno, raw.rstrip("\r\n")))
    return out


def strip_ws(text: str) -> str:
    return text.strip().strip("　").strip()


# ---------------------------------------------------------------------------
# 底本登记缓存（来源 / 许可；只从 _catalog.tsv 读，不凭印象补）
# ---------------------------------------------------------------------------

def load_catalog() -> dict[str, dict[str, str]]:
    catalog: dict[str, dict[str, str]] = {}
    if not os.path.exists(CATALOG_PATH):
        return catalog
    with open(CATALOG_PATH, encoding="utf-8", errors="ignore") as fh:
        header = fh.readline().rstrip("\n").split("\t")
        for raw in fh:
            cells = raw.rstrip("\n").split("\t")
            if len(cells) < len(header):
                continue
            row = dict(zip(header, cells))
            catalog[row["file"]] = row
    return catalog


CATALOG = load_catalog()


def source_of(fname: str) -> str:
    row = CATALOG.get(fname)
    if row and row.get("来源"):
        return row["来源"]
    return "殆知阁古代文献库快照 20261202·公版古籍整理本"


def license_of(fname: str) -> str:
    row = CATALOG.get(fname)
    if row and row.get("许可"):
        return row["许可"]
    return "公版（汉文古籍，作者与注家卒年超期）"


# ---------------------------------------------------------------------------
# 平行文本层
# ---------------------------------------------------------------------------

CHAPTER_RE = re.compile(r"第\s*([一二三四五六七八九十百零〇0]+)\s*回")

# 配对配置：同书异本两个本地整理本，按段落内容（5-gram 倒排索引）一对一匹配。
# other_lang=zh 表示同书异本对校；中文原文 ↔ 公版英译的成对组合本地语料中不存在，
# 清扫结论见报告「未做/还缺什么」节。注疏本（孟子集注 / 论语集释）把经文本与
# 注文捆在同一段，段落切分不可比，内容匹配噪声过大，不收入平行层。
PAIRS = [
    {"id": "py001", "zh": "西游记.txt", "other": "吴承恩·西游记.txt",
     "note": "《西游记》两个本地整理本对校"},
    {"id": "py002", "zh": "红楼梦.txt", "other": "曹雪芹·红楼梦.txt",
     "note": "《红楼梦》两个本地整理本对校"},
    {"id": "py003", "zh": "曹雪芹·红楼梦.txt", "other": "脂砚斋全评石头记.txt",
     "note": "《石头记》整理本系与脂评本对校"},
    {"id": "py004", "zh": "水浒传.txt", "other": "施耐庵·水浒传.txt",
     "note": "《水浒传》两个本地整理本对校"},
    {"id": "py005", "zh": "罗贯中·三国演义.txt", "other": "三国演义（集藏别本）.txt",
     "note": "《三国演义》两个本地整理本对校"},
    {"id": "py006", "zh": "金瓶梅.txt", "other": "金瓶梅词话万历本.txt",
     "note": "《金瓶梅》两个本地整理本对校"},
]

# 匹配阈值：共享 5-gram 数下限 + 重合率下限 + 至少一段 8 字逐字连串；
# 低于阈值视为不可靠对校，宁可舍弃，不把同场景异段落硬配成对校段。
MATCH_MIN_GRAMS = 10
MATCH_MIN_RATIO = 0.55
CLOSE_FORMULA = re.compile(r"且听下回分解|下回分解|且看下回")


def _paragraphs(fname: str) -> list[tuple[int, str]]:
    """抽正文段落：跳过回目行、过短行与章回套语收尾行。"""
    out: list[tuple[int, str]] = []
    for lineno, raw in read_lines(fname):
        s = strip_ws(raw)
        if len(s) < 10:
            continue
        if CHAPTER_RE.search(s):
            continue
        if CLOSE_FORMULA.search(s) and len(s) < 24:
            continue
        out.append((lineno, raw))
    return out


def _ngrams(text: str, k: int = 5) -> set[str]:
    t = re.sub(r"[\s，。、：；“”‘’？！《》（）()…—·「」『』□]", "", text)
    return {t[j:j + k] for j in range(max(0, len(t) - k + 1))}


def build_pair(pair: dict) -> tuple[list[dict], list[str]]:
    """内容匹配一对异本，返回 (段落实例清单, 日志)。"""
    logs: list[str] = []
    zh_paras = _paragraphs(pair["zh"])
    ot_paras = _paragraphs(pair["other"])

    # 倒排索引：5-gram 定候选与重合率；8-gram 证逐字连串，排除只共享零散词的误配。
    inv5: dict[str, set[int]] = {}
    inv8: dict[str, set[int]] = {}
    for bi, (_ln, text) in enumerate(ot_paras):
        for gram in _ngrams(text, 5):
            inv5.setdefault(gram, set()).add(bi)
        for gram in _ngrams(text, 8):
            inv8.setdefault(gram, set()).add(bi)

    segments: list[dict] = []
    used: set[int] = set()
    for zh_lineno, zh_raw in zh_paras:
        zh_grams = _ngrams(zh_raw, 5)
        if not zh_grams:
            continue
        scores: dict[int, int] = {}
        for gram in zh_grams:
            for bi in inv5.get(gram, ()):
                scores[bi] = scores.get(bi, 0) + 1
        if not scores:
            continue
        # 候选排序固定为（分数降序，下标升序），避免字典/集合遍历序造成跨进程漂移。
        bi, score = sorted(scores.items(), key=lambda x: (-x[1], x[0]))[0]
        ot_lineno, ot_raw = ot_paras[bi]
        ot_grams = _ngrams(ot_raw, 5)
        ratio = score / min(len(zh_grams), len(ot_grams)) if ot_grams else 0
        zh8 = _ngrams(zh_raw, 8)
        shared8 = sum(1 for g in zh8 if bi in inv8.get(g, ()))
        if (score < MATCH_MIN_GRAMS or ratio < MATCH_MIN_RATIO
                or shared8 < 1 or bi in used):
            continue
        used.add(bi)
        zh_seg = strip_ws(zh_raw)[:SEG_MAX]
        ot_seg = strip_ws(ot_raw)[:SEG_MAX]
        if zh_seg not in zh_raw or ot_seg not in ot_raw:
            continue
        segments.append({
            "seg": len(segments) + 1,
            "zh": zh_seg,
            "other": ot_seg,
            "anchor_zh": f"{pair['zh']}::{zh_lineno}",
            "anchor_other": f"{pair['other']}::{ot_lineno}",
        })

    if len(segments) > MAX_SEG_PER_PAIR:
        step = len(segments) / MAX_SEG_PER_PAIR
        segments = [segments[int(i * step)] for i in range(MAX_SEG_PER_PAIR)]
        logs.append(f"{pair['id']}：可靠对校段超上限，按行号等距收 {len(segments)} 段")
    for i, seg in enumerate(segments, start=1):
        seg["seg"] = i
    return segments, logs


# ---------------------------------------------------------------------------
# 注释层
# ---------------------------------------------------------------------------

NOTES_TYPE_XUNGU = "训诂"
NOTES_TYPE_MINGWU = "名物"
NOTES_TYPE_DILI = "地理"
NOTES_TYPE_YINZHU = "音注"
NOTES_TYPE_YIWEN = "异文"
NOTES_TYPE_TILI = "体例"
# 注释层 type 合法值：五类训诂/名物/地理/音注/异文，外加体例（序跋凡例提炼条目）。
NOTES_TYPES = {NOTES_TYPE_XUNGU, NOTES_TYPE_MINGWU, NOTES_TYPE_DILI,
                NOTES_TYPE_YINZHU, NOTES_TYPE_YIWEN, NOTES_TYPE_TILI}

# ---- 未解六类规范原因前缀（任务 E；新登记未解只取这六类，冒号后补定位细节）----
UR_NO_MARK = "无注文标记"        # 底本白文/目录/题记，找不到注文标记
UR_ANCHOR_FAIL = "被注句定位失败"  # 注文可见，但被注句区间无法唯一切出
UR_CROSS_PARA = "注文跨段"      # 注文夹句下/与经文连排，跨段无干净边界
UR_MISSING_PAGE = "版本缺页"     # 底本缺页/□□ 残泐，锚点行不完整
UR_ANCHOR_MISSING = "锚缺失"     # 有注文片段但回源锚点（行号/字头）缺失
UR_AMBIG = "同名书歧义"         # 同书多名/多版本，归属消歧失败

ERYA_SECTION_TYPE = {
    "释诂": NOTES_TYPE_XUNGU, "释言": NOTES_TYPE_XUNGU, "释训": NOTES_TYPE_XUNGU,
    "释亲": NOTES_TYPE_XUNGU,
    "释宫": NOTES_TYPE_MINGWU, "释器": NOTES_TYPE_MINGWU, "释乐": NOTES_TYPE_MINGWU,
    "释草": NOTES_TYPE_MINGWU, "释木": NOTES_TYPE_MINGWU, "释虫": NOTES_TYPE_MINGWU,
    "释鱼": NOTES_TYPE_MINGWU, "释鸟": NOTES_TYPE_MINGWU, "释兽": NOTES_TYPE_MINGWU,
    "释畜": NOTES_TYPE_MINGWU,
    "释天": NOTES_TYPE_DILI, "释地": NOTES_TYPE_DILI, "释丘": NOTES_TYPE_DILI,
    "释山": NOTES_TYPE_DILI, "释水": NOTES_TYPE_DILI,
}

SHIMING_SECTION_TYPE = {
    "释天": NOTES_TYPE_DILI, "释地": NOTES_TYPE_DILI, "释山": NOTES_TYPE_DILI,
    "释水": NOTES_TYPE_DILI, "释丘": NOTES_TYPE_DILI, "释道": NOTES_TYPE_DILI,
    "释州国": NOTES_TYPE_DILI,
    "释形体": NOTES_TYPE_MINGWU, "释姿容": NOTES_TYPE_MINGWU, "释长幼": NOTES_TYPE_MINGWU,
    "释亲属": NOTES_TYPE_MINGWU, "释言语": NOTES_TYPE_MINGWU, "释饮食": NOTES_TYPE_MINGWU,
    "释彩帛": NOTES_TYPE_MINGWU, "释首饰": NOTES_TYPE_MINGWU, "释衣服": NOTES_TYPE_MINGWU,
    "释用器": NOTES_TYPE_MINGWU, "释乐器": NOTES_TYPE_MINGWU, "释兵": NOTES_TYPE_MINGWU,
    "释车": NOTES_TYPE_MINGWU, "释船": NOTES_TYPE_MINGWU, "释疾病": NOTES_TYPE_MINGWU,
    "释丧制": NOTES_TYPE_MINGWU,
}


def _gloss(raw: str, start: int) -> str:
    g = strip_ws(raw[start:])[:GLOSS_MAX]
    return g


def notes_shuowen() -> list[dict]:
    """《说文解字》底本：字段为 编号 / 部首 / 字头 / 拼音 / 释义 / 切韵。"""
    out: list[dict] = []
    for lineno, raw in read_lines("说文解字.txt"):
        s = strip_ws(raw)
        if not s.startswith("编号:"):
            continue
        fields = re.split(r"\s{2,}|\t+", s)
        if len(fields) < 5:
            continue
        lemma, gloss, radical = fields[2], fields[4], fields[1]
        if not lemma or not gloss or lemma not in raw or gloss not in raw:
            continue
        out.append({
            "chapter": radical, "lemma": lemma, "gloss": gloss,
            "type": NOTES_TYPE_XUNGU, "book": "说文解字.txt", "line": lineno,
            "confidence": "high",
        })
    return out


def notes_maoshi() -> list[dict]:
    """《毛诗故训传》：抽【传】【笺】内 ``X，Y`` 式训诂条目。"""
    out: list[dict] = []
    chapter = ""
    bracket_re = re.compile(r"【(传|笺)】([^【]*)")
    # 词目限定 1–4 个汉字，避免把注疏整句前缀误当词目。
    clause_re = re.compile(r"^\s*([\u4e00-\u9fff]{1,4})[，,](.+)")
    for lineno, raw in read_lines("毛诗故训传.txt"):
        m_title = re.search(r"《([^》]+)》", raw)
        if m_title:
            chapter = m_title.group(1)
        for m in bracket_re.finditer(raw):
            for clause in re.split(r"[。；;]", m.group(2)):
                cm = clause_re.match(clause)
                if not cm:
                    continue
                lemma, gloss = cm.group(1).strip(), cm.group(2).strip()[:GLOSS_MAX]
                if lemma not in raw or gloss not in raw or len(lemma) < 1:
                    continue
                out.append({
                    "chapter": chapter, "lemma": lemma, "gloss": gloss,
                    "type": NOTES_TYPE_XUNGU, "book": "毛诗故训传.txt",
                    "line": lineno, "confidence": "medium",
                })
    return out


def notes_erya() -> list[dict]:
    """《尔雅》：同义词列 + 尾部训释；门类决定名物/地理/训诂。"""
    out: list[dict] = []
    section = ""
    head_re = re.compile(r"(释[诂言训亲宫器乐草木虫鱼鸟兽畜天地丘山水]+)第?[一二三四五六七八九十]*")
    body_re = re.compile(r"^(.+)，(.+)。?$")
    for lineno, raw in read_lines("尔雅.txt"):
        s = strip_ws(raw)
        mh = head_re.search(s)
        if mh and "，" not in s:
            section = mh.group(1)
            continue
        mb = body_re.match(s)
        if not mb:
            continue
        synonyms = [x for x in re.split(r"[、，,]", mb.group(1)) if x.strip()]
        if not synonyms:
            continue
        lemma = synonyms[0].strip()
        gloss = mb.group(2).strip()[:GLOSS_MAX]
        if lemma not in raw or gloss not in raw:
            continue
        out.append({
            "chapter": section, "lemma": lemma, "gloss": gloss,
            "type": ERYA_SECTION_TYPE.get(section, NOTES_TYPE_XUNGU),
            "book": "尔雅.txt", "line": lineno, "confidence": "medium",
        })
    return out


def notes_shiming() -> list[dict]:
    """《释名》：首字为被训词，余文为名物/地理训释；门类由篇题追踪。"""
    out: list[dict] = []
    section = ""
    section_re = re.compile(r"释(天地山水中丘道州国形体姿容长幼亲属言语饮食彩帛首饰衣服用器乐器兵车船疾病丧制)[^\n]*")
    for lineno, raw in read_lines("释名.txt"):
        s = strip_ws(raw)
        ms = section_re.search(s)
        if ms and len(s) < 24:
            section = "释" + ms.group(1)
            continue
        # 跳过书名/作者题记与目录行（含撰、卷次题名的短行）。
        if "撰" in s or len(s) < 4 or re.match(r"^[叙序卷]", s):
            continue
        if re.search(r"第[一二三四五六七八九十]+", s) and len(s) < 16:
            continue
        if "卷" in s and len(s) < 10:
            continue
        lemma = s[0]
        gloss = s[1:][:GLOSS_MAX]
        if len(gloss) < 4 or lemma not in raw or gloss not in raw:
            continue
        out.append({
            "chapter": section, "lemma": lemma, "gloss": gloss,
            "type": SHIMING_SECTION_TYPE.get(section, NOTES_TYPE_XUNGU),
            "book": "释名.txt", "line": lineno, "confidence": "medium",
        })
    return out


def _load_index_entries(index_file: str) -> list[dict]:
    rows: list[dict] = []
    path = os.path.join(LEX_DIR, index_file)
    if not os.path.exists(path):
        return rows
    with open(path, encoding="utf-8", errors="ignore") as fh:
        header = [h.strip() for h in
                  fh.readline().lstrip("#").rstrip("\n").split("\t")]
        for raw in fh:
            cells = raw.rstrip("\n").split("\t")
            if len(cells) < len(header):
                continue
            rows.append(dict(zip(header, cells)))
    return rows


def notes_leishu() -> list[dict]:
    """类书/政书索引候选源：title 为词目，head 为行内逐字片段。

    回源核验：词目必须出现在本地底本对应行；对不上的条目丢弃，不硬挂锚点。
    """
    out: list[dict] = []
    candidates: list[dict] = []
    for index_file, system in (("leishu/entries.tsv", "类书引文"),
                               ("dianzhang/entries.tsv", "政书典章")):
        for row in _load_index_entries(index_file):
            book_title = row.get("book", "")
            title = row.get("title", "").strip()
            head = row.get("head", "").strip()
            line = row.get("line", "")
            division = row.get("division", "") or row.get("section", "")
            subject = row.get("subject", "")
            if not title or not head or not line.isdigit():
                continue
            # 词目与门类/细目同名的是类目行，不是被释词，跳过。
            if title == division.strip() or title == subject.strip():
                continue
            candidates.append({
                "system": system, "book_title": book_title, "title": title,
                "head": head[:GLOSS_MAX], "line": int(line),
                "subject": division.strip() or subject.strip(),
            })

    # 按底本归组，流式各读一遍，只保留词目命中目标行的条目（无 O(n²)）。
    by_book: dict[str, list[dict]] = {}
    for c in candidates:
        by_book.setdefault(c["book_title"], []).append(c)

    for book_title, items in by_book.items():
        fname = book_title + ".txt"
        if not os.path.exists(os.path.join(BOOKS_DIR, fname)):
            continue
        wanted = {item["line"]: item for item in items}
        kept: list[dict] = []
        with open(os.path.join(BOOKS_DIR, fname), encoding="utf-8", errors="ignore") as fh:
            for lineno, raw in enumerate(fh, start=1):
                if lineno not in wanted:
                    continue
                item = wanted[lineno]
                # 锚点核验：词目须出现在本地底本该行；释义片段来自类书/政书索引行，
                # 允许回源到 lexicon 索引，不要求与本地底本同句。
                if item["title"] in raw:
                    kept.append(item)
                if len(kept) >= MAX_PER_LEISHU_BOOK:
                    break
        for item in kept:
            out.append({
                "chapter": item.get("subject", ""),
                "lemma": item["title"], "gloss": item["head"],
                "type": NOTES_TYPE_MINGWU, "book": fname, "line": item["line"],
                "confidence": "medium", "_system": item["system"],
            })
    return out


# ---------------------------------------------------------------------------
# 二轮注疏层：字典快照缓存抽取（说文段注 / HDIC 古字书）
# ---------------------------------------------------------------------------

def _read_cache_tsv(relpath: str) -> list[tuple[int, list[str]]]:
    """读缓存 TSV，返回 (1-based 物理行号, 列 cells)；跳过注释行与表头。"""
    path = os.path.join(HDIC_DIR, relpath)
    out: list[tuple[int, list[str]]] = []
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8", errors="ignore") as fh:
        for lineno, raw in enumerate(fh, start=1):
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            cells = line.split("\t")
            if cells[0] in ("TBID", "KRID_no"):
                continue
            out.append((lineno, cells))
    return out


def notes_duanzhu() -> tuple[list[dict], list[dict]]:
    """《說文解字注》一字一 JSON：训诂取释义，音注取反切，异文取篆文异体。

    锚点 book 写 ``cache:<相对 json 路径>``，line 取 JSON 字目 id；自检回源时
    直接读该 JSON 原文，gloss 必须是 JSON 原文逐字子串。
    """
    out: list[dict] = []
    unresolved: list[dict] = []
    if not os.path.isdir(DUANZHU_DIR):
        return out, unresolved
    for fname in sorted(os.listdir(DUANZHU_DIR)):
        if not fname.endswith(".json"):
            continue
        path = os.path.join(DUANZHU_DIR, fname)
        try:
            with open(path, encoding="utf-8", errors="ignore") as fh:
                d = json.load(fh)
        except (ValueError, OSError):
            continue
        wid = str(d.get("id", "")).strip()
        head = str(d.get("wordhead", "")).strip()
        # 释义内混入制表符/换行时只取首段，保证 gloss 仍是 JSON 原文连续子串。
        expl = re.split(r"[\t\n]", str(d.get("explanation", "")))[0].strip()
        pron = str(d.get("pronunciation", "")).strip()
        radical = str(d.get("radical", "")).strip()
        seal = str(d.get("seal_character", "")).strip()
        anchor_book = "cache:shuowen-duanzhu/Codes/data/" + fname
        if not head:
            continue
        if expl:
            out.append({
                "chapter": radical, "lemma": head, "gloss": expl[:GLOSS_MAX],
                "type": NOTES_TYPE_XUNGU, "book": anchor_book,
                "line": int(wid) if wid.isdigit() else 0, "confidence": "high",
            })
        # 音注：反切/切韵目；缺上下字的登记未解，不硬凑。
        if pron and re.search(r"[切反]$", pron):
            out.append({
                "chapter": radical, "lemma": head, "gloss": pron[:GLOSS_MAX],
                "type": NOTES_TYPE_YINZHU, "book": anchor_book,
                "line": int(wid) if wid.isdigit() else 0, "confidence": "medium",
            })
        elif not pron:
            unresolved.append({
                "book": anchor_book, "anchor": wid, "lemma": head,
                "reason": "反切缺上下字：字目无反切/直音字段", "stage": "音注抽取",
            })
        # 异文：篆文/古文异体与字头不同者收录。
        if seal and seal != head:
            out.append({
                "chapter": radical, "lemma": head, "gloss": seal[:GLOSS_MAX],
                "type": NOTES_TYPE_YIWEN, "book": anchor_book,
                "line": int(wid) if wid.isdigit() else 0, "confidence": "low",
            })
    return out, unresolved


def notes_hdic_ktb() -> list[dict]:
    """篆隸萬象名義（KTB）：反切入音注，训释入训诂，古文/异文入异文。"""
    out: list[dict] = []
    fanqie_re = re.compile(r"^[一-龥]{1,2}(?:反|切)")
    guwen_re = re.compile(r"〔([^〕]{1,8})〕")
    for lineno, cells in _read_cache_tsv("KTB.tsv"):
        if len(cells) < 7:
            continue
        entry, etype, ediff, defn, remarks = cells[3], cells[4], cells[5], cells[6], (cells[9] if len(cells) > 9 else "")
        radical = cells[2]
        if not entry or not defn:
            continue
        # 音注：句首反切。
        mf = fanqie_re.match(defn)
        if mf:
            out.append({
                "chapter": radical, "lemma": entry, "gloss": mf.group(0),
                "type": NOTES_TYPE_YINZHU, "book": "cache:pr-hdic/KTB.tsv",
                "line": lineno, "confidence": "medium",
            })
        # 训诂：去掉句首反切与古文括注后的训释片段；纯古文条目不混进训诂。
        gloss = fanqie_re.sub("", defn, count=1).strip("。，、 ")
        gloss = guwen_re.sub("", gloss).strip("。，、 ")
        # 拼接片段必须仍是原行逐字连续子串；括号打断处不得把前后文并成一条 gloss。
        if (len(gloss) >= 2 and not re.search(r"古文", gloss)
                and gloss in defn):
            out.append({
                "chapter": radical, "lemma": entry, "gloss": gloss[:GLOSS_MAX],
                "type": NOTES_TYPE_XUNGU, "book": "cache:pr-hdic/KTB.tsv",
                "line": lineno, "confidence": "medium",
            })
        # 异文：定义内古文括注、Entry_diff、校勘记「原作某」。
        for mg in guwen_re.finditer(defn):
            out.append({
                "chapter": radical, "lemma": entry, "gloss": mg.group(1)[:GLOSS_MAX],
                "type": NOTES_TYPE_YIWEN, "book": "cache:pr-hdic/KTB.tsv",
                "line": lineno, "confidence": "low",
            })
        if ediff.strip():
            out.append({
                "chapter": radical, "lemma": entry, "gloss": ediff.strip()[:GLOSS_MAX],
                "type": NOTES_TYPE_YIWEN, "book": "cache:pr-hdic/KTB.tsv",
                "line": lineno, "confidence": "low",
            })
        mo = re.search(r"(原作|本作|讹作)([一-龥])", remarks)
        if mo:
            out.append({
                "chapter": radical, "lemma": entry, "gloss": mo.group(0)[:GLOSS_MAX],
                "type": NOTES_TYPE_YIWEN, "book": "cache:pr-hdic/KTB.tsv",
                "line": lineno, "confidence": "low",
            })
    return out


def notes_hdic_krm() -> list[dict]:
    """類聚名義抄（KRM 定义表）：音注类入音注，和训/義注/字体注入训诂。"""
    out: list[dict] = []
    XUNGU_NAMES = {"和訓", "和訓声点有", "義注", "字体注"}
    for lineno, cells in _read_cache_tsv("KRM_definitions.tsv"):
        if len(cells) < 6:
            continue
        entry, defn, def_name = cells[2], cells[3], cells[5]
        if not entry or not defn:
            continue
        if def_name.startswith("音注"):
            ntype = NOTES_TYPE_YINZHU
        elif def_name in XUNGU_NAMES:
            ntype = NOTES_TYPE_XUNGU
        else:
            continue
        out.append({
            "chapter": "類聚名義抄", "lemma": entry, "gloss": defn[:GLOSS_MAX],
            "type": ntype, "book": "cache:pr-hdic/KRM_definitions.tsv",
            "line": lineno, "confidence": "low",
        })
    return out


# ---------------------------------------------------------------------------
# 二轮注疏层：books/ 注疏本抽取
# ---------------------------------------------------------------------------

# 章节追踪：卷次/章次/论语篇名三种题署行（卷前可带 ●· 等圈点符）。
_BOOK_CHAPTER_RES = [
    re.compile(r"^\s*[●·]?卷[一二三四五六七八九十百0-9]+[^\s　]{0,14}"),
    re.compile(r"^\s*[一二三四五六七八九十]+章"),
    re.compile(r"^[学为政里公冶长雍也述而泰伯子罕乡党先进颜渊子路宪问卫灵季氏阳货微子子张]+第[一二三四五六七八九十]+$"),
    re.compile(r"^\s*〈[^〉]+〉第[一二三四五六七八九十]+"),
    re.compile(r"^\s*◎[^\s　]{2,16}"),
]
# 反切（直戀反 / 疾亮切）、直音（音洛）、叶韵（叶音某）、声调注（去声）。
_YINZHU_RES = [
    (re.compile(r"[一-龥]{1,2}反"), NOTES_TYPE_YINZHU),
    (re.compile(r"音[一-龥]"), NOTES_TYPE_YINZHU),
    (re.compile(r"叶音?[一-龥]"), NOTES_TYPE_YINZHU),
    (re.compile(r"去声|上声|平声|入声"), NOTES_TYPE_YINZHU),
]
# 异文：一本作某 / 或作 / 亦作 / 原作 / 讹作 / 本作。
_YIWEN_RE = re.compile(r"(一本作|或作|亦作|原作|讹作|本作)[一-龥]")
# 括号注文：〔…〕或【…】。
_BRACKET_RE = {"〔": "〕", "【": "】"}

# 三轮新增注本专用正则：独立于既有 _YINZHU_RES / _YIWEN_RE，避免改动 nt018–033
# 的抽取结果（既有编号已被索引引用，产物字节必须保持不变）。
# 直音（直追）补入音注；异文补石本/薛本/郑本/通作等校勘语。
_YINZHU_RES_V2 = _YINZHU_RES + [
    # 直音（直追）：排除「直学士/大夫」等职官名误命中。
    (re.compile(r"直(?!学士|大夫|舍人|阁学)[一-龥]{1,2}"), NOTES_TYPE_YINZHU),
]
# 卷前提要 / 四库校官题记行：整行不挖注，避免把馆臣按语当集注。
_FRONT_MATTER_RE = re.compile(
    r"谨案|总纂|总校|纪昀|陆锡熊|孙士毅|费墀|四库全书|御制读|提要")
# 括注内出现训释标记才按注文处理；纯篇名/人名目录括注不收训诂。
_NOTE_PARTICLE_RE = re.compile(r"也|曰|反|音|注|云|谓|言|者|如|犹|貌|焉|矣|哉|此")
_YIWEN_RE_V2 = re.compile(
    r"(一本作|或作|亦作|原作|讹作|本作|石本|薛本|郑本|通作)[一-龥□]")
# 提要 / 校官 / 目录类括注不是注文，整段跳过，不硬造词目。
_BRACKET_SKIP_RE = re.compile(
    r"谨案|总纂|总校|纪昀|陆锡熊|孙士毅|费墀|四库|目録|目录|御制|提要")


def _preceding_lemma(text: str, pos: int) -> str:
    """取匹配位置之前最近的 1–2 个汉字作词目（词目必须回得出现在本行）。"""
    head = re.findall(r"[一-龥]", text[:pos])
    return head[-1] if head else ""


def _clause_items(annotation: str, raw: str, chapter: str, book: str,
                  line: int, confidence: str) -> list[dict]:
    """注文块内按句切分，抽 `X，Y` 式训诂条目；lemma/gloss 均须回得出现在本行。"""
    items: list[dict] = []
    # 词目限 1–2 个汉字，避免把疏文句首的代词/数词前缀误当词目。
    clause_re = re.compile(r"^\s*([一-龥]{1,2})[，,](.+)")
    for clause in re.split(r"[。；;]", annotation):
        cm = clause_re.match(clause)
        if not cm:
            continue
        lemma, gloss = cm.group(1).strip(), cm.group(2).strip()[:GLOSS_MAX]
        # 句末虚词前缀（者/也/之/乎/又/其…）不是被释词，剔除噪声条目。
        if lemma and lemma[-1] in "者也之乎矣焉而又其此彼乃则":
            continue
        if not lemma or len(gloss) < 3 or lemma not in raw or gloss not in raw:
            continue
        items.append({
            "chapter": chapter, "lemma": lemma, "gloss": gloss,
            "type": NOTES_TYPE_XUNGU, "book": book, "line": line,
            "confidence": confidence,
        })
    return items


def _mine_inline(raw: str, chapter: str, book: str, line: int,
                 yin_res=_YINZHU_RES, yiwen_re=_YIWEN_RE) -> list[dict]:
    """经注捆段行内挖音注与异文（章节级锚定 + 词条级命中）。

    正则列表可替换：既有注本沿用旧正则（产物字节不变），三轮新注本走 V2。
    """
    items: list[dict] = []
    seen: set[tuple[str, str, str]] = set()

    def push(ntype: str, lemma: str, gloss: str) -> None:
        if not lemma or not gloss or lemma not in raw or gloss not in raw:
            return
        key = (ntype, lemma, gloss)
        if key in seen:
            return
        seen.add(key)
        items.append({
            "chapter": chapter, "lemma": lemma, "gloss": gloss,
            "type": ntype, "book": book, "line": line, "confidence": "medium",
        })

    for regex, ntype in yin_res:
        for m in regex.finditer(raw):
            push(ntype, _preceding_lemma(raw, m.start()), m.group(0))
    for m in yiwen_re.finditer(raw):
        push(NOTES_TYPE_YIWEN, _preceding_lemma(raw, m.start()), m.group(0))
    return items


def _bracket_note_items(annotation: str, raw: str, bracket_start: int,
                        chapter: str, book: str, line: int) -> list[dict]:
    """三轮括注本：【…】/〔…〕内为注文。

    - 音注 / 异文按 V2 正则命中；训诂先抽 `X，Y` 逗号子句，再取整段括注；
    - lemma 锚定括注前最近汉字，gloss 必须是本行逐字连续子串，不补字不改字；
    - 提要、校官、目录类括注整段丢弃。
    """
    items: list[dict] = []
    seen: set[tuple[str, str, str]] = set()
    ann = annotation.strip()
    if len(ann) < 2 or _BRACKET_SKIP_RE.search(ann):
        return items

    def push(ntype: str, lemma: str, gloss: str, pos: int) -> None:
        if not gloss or gloss not in raw:
            return
        if not lemma:
            lemma = _preceding_lemma(raw, pos)
        if not lemma or lemma not in raw:
            return
        key = (ntype, lemma, gloss)
        if key in seen:
            return
        seen.add(key)
        items.append({
            "chapter": chapter, "lemma": lemma, "gloss": gloss[:GLOSS_MAX],
            "type": ntype, "book": book, "line": line, "confidence": "medium",
        })

    for regex, ntype in _YINZHU_RES_V2:
        for m in regex.finditer(ann):
            pos = bracket_start + m.start()
            push(ntype, _preceding_lemma(raw, pos), m.group(0), pos)
    for m in _YIWEN_RE_V2.finditer(ann):
        pos = bracket_start + m.start()
        push(NOTES_TYPE_YIWEN, _preceding_lemma(raw, pos), m.group(0), pos)
    # 逗号子句训诂（沿用既有 `X，Y` 口径）。
    items.extend(_clause_items(ann, raw, chapter, book, line, "medium"))
    # 无逗号整段括注：注文本身即训释片段，lemma 锚定括注前字。
    # 纯篇名/人名目录括注（无训释标记且短）不收，避免目录噪声。
    if len(ann) >= 3 and (_NOTE_PARTICLE_RE.search(ann) or len(ann) >= 12):
        push(NOTES_TYPE_XUNGU, _preceding_lemma(raw, bracket_start),
             ann, bracket_start)
    return items


# 注疏本配置：marker=标记后疏文；bracket=括号内注文；inline=捆段行内挖音注/异文。
BOOK_NOTE_CONFIGS = [
    {"book": "唐律疏议.txt", "mode": "marker", "markers": ("【疏】",),
     "system": "唐律疏议疏义"},
    {"book": "鬼谷子注.txt", "mode": "bracket", "brackets": ("〔", "〕"),
     "system": "鬼谷子陶弘景注"},
    {"book": "毛诗正义.txt", "mode": "marker", "markers": ("[疏]",),
     "system": "毛诗正义疏"},
    {"book": "孟子集注.txt", "mode": "inline", "system": "孟子集注章句"},
    {"book": "论语集注.txt", "mode": "inline", "system": "论语集注章句"},
    {"book": "老子道德经王弼注.txt", "mode": "inline", "system": "老子王弼注"},
]

# 三轮新增注本：编号从 nt034 起顺延，不重排既有 nt001–033。
# bracket2：【…】括注内为注文（颜注/裴注/高注/旧注/集传/林解/章樵注）；
# inline2：注文与经文捆段，仅按 V2 正则挖音注与异文，章节级锚定 + 词条级命中。
NEW_BOOK_NOTE_CONFIGS = [
    {"book": "汉书.txt", "mode": "bracket2", "brackets": ("【", "】"),
     "system": "汉书颜注臣瓒等注"},
    {"book": "三国志.txt", "mode": "bracket2", "brackets": ("【", "】"),
     "system": "三国志裴松之注"},
    {"book": "吕氏春秋.txt", "mode": "bracket2", "brackets": ("【", "】"),
     "system": "吕氏春秋高诱注"},
    {"book": "管子.txt", "mode": "bracket2", "brackets": ("【", "】"),
     "system": "管子旧注"},
    {"book": "韩非子（法家）.txt", "mode": "bracket2", "brackets": ("【", "】"),
     "system": "韩非子旧注"},
    {"book": "书经集传.txt", "mode": "bracket2", "brackets": ("【", "】"),
     "system": "书经蔡沈集传"},
    {"book": "淮南鸿烈解.txt", "mode": "bracket2", "brackets": ("【", "】"),
     "system": "淮南子高诱注"},
    {"book": "考工记解.txt", "mode": "bracket2", "brackets": ("【", "】"),
     "system": "考工记林希逸解"},
    {"book": "古文苑.txt", "mode": "bracket2", "brackets": ("【", "】"),
     "system": "古文苑章樵注"},
    {"book": "后汉书.txt", "mode": "inline2", "system": "后汉书李贤注"},
    {"book": "文选昭明文选.txt", "mode": "inline2", "system": "文选李善注"},
    {"book": "文选.txt", "mode": "inline2", "system": "文选音注"},
]

# 四轮扩注新注本：编号顺延 nt046+，既有 nt001–045 不重排。
# marker2：疏议/答问标记后疏文；bracket3：方言郭璞注括注（案语/引文剔除）。
NEW2_BOOK_NOTE_CONFIGS = [
    {"book": "宋建隆详定刑统 宋刑统.txt", "mode": "marker2",
     "markers": ("【疏议曰】", "【议曰】", "【答曰】", "【疏】"),
     "system": "宋刑统疏议答问"},
    {"book": "方言.txt", "mode": "bracket3", "brackets": ("【", "】"),
     "system": "方言郭璞注"},
]

# 经文注文捆段、暂不入注释层的注疏本：逐条登记未解台账，注明断在哪一步。
DEFERRED_COMMENTARY_BOOKS: list[tuple[str, str]] = [
    ("论语集释.txt", "注文不可分离：集释按段附于经文之下，段落切分不可比"),
    ("四书章句集注.txt", "注文不可分离：章句序说与集注捆段，无干净配对边界"),
    ("大学章句集注.txt", "注文不可分离：序说与章句捆段"),
    ("中庸章句集注.txt", "注文不可分离：序说与章句捆段"),
    ("诗集传.txt", "注文不可分离：苏氏传文与经文连排"),
    ("左传杜林合注.txt", "注文不可分离：杜注林疏夹注于经文之下"),
    ("楚辞补注.txt", "注文不可分离：王逸章句与洪兴祖补注连排"),
    ("文心雕龙辑注.txt", "注文不可分离：黄叔琳注夹句之下"),
    ("文选注.txt", "注文不可分离：李善注夹句之下"),
    ("六臣注文选.txt", "注文不可分离：六臣注夹句之下"),
    ("文选详注.txt", "注文不可分离：详注夹句之下"),
    ("公孙龙子注.txt", "注文不可分离：陈氏注与辩文捆段"),
    ("大明律集解附例.txt", "注文不可分离：集解附例夹于律文"),
    ("孙子集注.txt", "注文不可分离：诸家注附于篇次之后"),
    ("庄子集释.txt", "注文不可分离：郭注、成疏、释文连排"),
    ("墨子城守各篇简注.txt", "注文不可分离：简注与经文连排"),
    ("管子补注.txt", "注文不可分离：补注夹句下，括号注无独立训诂句读边界"),
    ("石柱记笺释.txt", "注文不可分离：笺释夹于记文"),
    ("西游记百回详注.txt", "注文不可分离：详注夹于回目之下"),
    # 三轮扩注判不过的候选：白文无注 / 本地未收注本 / 圈评不可分离。
    ("周易（王弼注）", "注本无注文：本地未收周易及王弼注底本"),
    ("尚书.txt", "注本无注文：白文底本，未收孔安国传"),
    ("周礼.txt", "注本无注文：白文底本，未收郑玄注"),
    ("仪礼.txt", "注本无注文：白文底本，未收郑玄注"),
    ("礼记.txt", "注本无注文：白文底本，未收郑玄注"),
    ("春秋左传.txt", "注本无注文：经传白文，未收杜预注"),
    ("公羊传（何休注）", "注本无注文：本地未收公羊传及何休注底本"),
    ("谷梁传（范宁注）", "注本无注文：本地未收谷梁传及范宁注底本"),
    ("孝经（注本）", "注本无注文：本地未收孝经及注本底本"),
    ("孟子.txt", "注本无注文：白文底本，未收赵岐注"),
    ("诗经.txt", "注本无注文：白文底本，毛传郑笺已由 nt002/nt020 覆盖"),
    ("史记.txt", "注本无注文：白文底本，未收集解/索隐/正义三家注"),
    ("水经注（郦道元注）", "注本无注文：本地未收水经注及郦注底本"),
    ("资治通鉴.txt", "注本无注文：白文底本，未收胡三省注（臣光曰为论赞非注）"),
    ("续资治通鉴.txt", "注本无注文：白文底本，无注"),
    ("续资治通鉴长编.txt", "注本无注文：白文底本，无注"),
    ("老子河上公章句", "注本无注文：本地未收河上公章句底本（王弼注已 nt023）"),
    ("庄子郭象注", "注本无注文：本地未收庄子郭象注单注本（庄子集释已登记不可分离）"),
    ("荀子.txt", "注本无注文：白文底本，未收杨倞注"),
    ("淮南子.txt", "注本无注文：白文底本，未收高诱注（高注本见淮南鸿烈解）"),
    ("墨子.txt", "注本无注文：白文底本，无注"),
    ("墨子闲诂.txt", "注本无注文：白文底本，未收孙诒让闲诂注文"),
    ("韩非子（诸子）.txt", "注本无注文：白文底本，未收旧注（注本见韩非子（法家）.txt）"),
    ("楚辞王逸注", "注本无注文：本地未收王逸章句单注本（楚辞补注已登记连排不可分离）"),
    ("陶渊明集注", "注本无注文：本地未收陶渊明集及注本底本"),
    ("文选补遗.txt", "注文不可分离：圈评夹句之下，评语非训诂条目"),
]

# 四轮扩注新判未解：reason 取六类规范前缀，detail 写清切不准在哪一步。
# 仅登记本轮实读底本核过的书；未核过的白文/捆段不凭空入台账。
DEFERRED_ROUND4: list[tuple[str, str, str]] = [
    # 注文跨段：注/校/评与正文连排，无干净配对边界。
    ("文心雕龙义证.txt", UR_CROSS_PARA, "〔一〕编号注与释文分行夹排，被注句与注文跨段配对不出"),
    ("文心雕龙集校.txt", UR_CROSS_PARA, "集校按段附于正文之下，校语与经文连排不可切分"),
    ("论衡校释.txt", UR_CROSS_PARA, "刘盼遂集解与正文连排，案语夹句下无独立边界"),
    ("华阳国志.txt", UR_CROSS_PARA, "正文引《洛书》等典籍，引文与注文混排，被注句区间无法唯一定位"),
    ("长短经.txt", UR_CROSS_PARA, "御题提要、章评与正文捆段，评语非可分离训诂条目"),
    ("鹖冠子.txt", UR_CROSS_PARA, "御制题跋、韩愈读后评与正文捆段，注文夹句下"),
    ("太平寰宇记.txt", UR_CROSS_PARA, "地理志注夹于地名条目之下，条目与注文跨段"),
    ("农政全书.txt", UR_CROSS_PARA, "农书夹注与正文连排，注文跨段无干净边界"),
    ("证类本草.txt", UR_CROSS_PARA, "本草注文夹于药名条目下，注与条文连排"),
    ("本草品汇精要.txt", UR_CROSS_PARA, "精要注夹于药目条目下，条目与注文跨段"),
    ("脂砚斋全评石头记.txt", UR_CROSS_PARA, "脂评夹句之下，评语与回目正文捆段不可分离"),
    # 被注句定位失败：圈评/考异/批点，被注句切不出唯一区间。
    ("文心雕龙张立斋考异.txt", UR_ANCHOR_FAIL, "考异按字校勘，异文所系被注句无法唯一切出"),
    ("金圣叹批评本水浒传.txt", UR_ANCHOR_FAIL, "金圣叹圈评为文学批评，非训诂条目，被注句定位失败"),
    # 无注文标记：白文底本，本地未收配套注本。
    ("史记.txt", UR_NO_MARK, "白文底本，未收集解/索隐/正义三家注"),
    ("荀子.txt", UR_NO_MARK, "白文底本，未收杨倞注"),
    ("墨子.txt", UR_NO_MARK, "白文底本，无注文标记"),
    ("墨子闲诂.txt", UR_NO_MARK, "白文底本，未收孙诒让闲诂注文"),
    ("春秋繁露.txt", UR_NO_MARK, "白文底本，无注文标记"),
    ("颜氏家训.txt", UR_NO_MARK, "四库提要后为白文正文，无注文标记"),
    ("人物志.txt", UR_NO_MARK, "白文底本，无注文标记"),
    ("唐开元占经.txt", UR_NO_MARK, "占文白文，无注文标记"),
    ("营造法式.txt", UR_NO_MARK, "制式条文白文，无注文标记"),
    ("农桑辑要.txt", UR_NO_MARK, "农书白文，无注文标记"),
    ("本草图经.txt", UR_NO_MARK, "图经白文，无注文标记"),
    ("宋史.txt", UR_NO_MARK, "正史白文，未收旧注"),
    ("明史.txt", UR_NO_MARK, "正史白文，未收旧注"),
    ("晋书.txt", UR_NO_MARK, "正史白文，未收旧注"),
    ("旧唐书.txt", UR_NO_MARK, "正史白文，未收旧注"),
    # 版本缺页：底本残泐 □□ 占位，锚点行不完整。
    ("宋建隆详定刑统 宋刑统.txt", UR_MISSING_PAGE, "部分杖制条文 □□□□ 残泐，残段锚点行不完整，不挖注"),
    # 同名书歧义：同书多名/多版本，归属消歧留待交叉核对。
    ("韩非子（诸子）.txt", UR_AMBIG, "与韩非子（法家）.txt 同名异本，注本归属消歧未定"),
    ("淮南子.txt", UR_AMBIG, "与淮南鸿烈解.txt 同名异本，白文本与高注本归属消歧未定"),
]


def notes_book_commentary(cfg: dict) -> list[dict]:
    """按配置抽取一部注疏本；不可分离者只做章节锚定 + 词条命中，不逐段配对。"""
    book = cfg["book"]
    path = os.path.join(BOOKS_DIR, book)
    if not os.path.exists(path):
        return []
    out: list[dict] = []
    chapter = ""
    with open(path, encoding="utf-8", errors="ignore") as fh:
        for lineno, raw in enumerate(fh, start=1):
            s = strip_ws(raw)
            if not s:
                continue
            s_head = s.lstrip("〔《》〕〈〉 ")
            if any(rx.match(s_head) for rx in _BOOK_CHAPTER_RES):
                if cfg["mode"] in ("bracket2", "inline2"):
                    chapter = re.sub(r"【[^】]*】", "", s)[:20].strip()
                else:
                    chapter = s[:20]
                continue
            # 卷前提要 / 馆臣题记行：整行不挖注（仅三轮新注本适用，不影响既有抽取）。
            if cfg["mode"] in ("bracket2", "inline2") and _FRONT_MATTER_RE.search(s):
                continue
            if cfg["mode"] == "inline":
                # 过短的题名/序跋行不挖音注异文，避免把题记里的「音义」等词误收。
                if len(s) >= 8:
                    out.extend(_mine_inline(raw, chapter, book, lineno))
                continue
            if cfg["mode"] == "marker":
                for marker in cfg["markers"]:
                    pos = raw.find(marker)
                    if pos >= 0:
                        annotation = raw[pos + len(marker):]
                        out.extend(_clause_items(annotation, raw, chapter, book,
                                                 lineno, "medium"))
                continue
            if cfg["mode"] == "bracket":
                op, cl = cfg["brackets"]
                for m in re.finditer(re.escape(op) + r"([^" + re.escape(cl) + r"]+)" + re.escape(cl), raw):
                    out.extend(_clause_items(m.group(1), raw, chapter, book,
                                             lineno, "medium"))
                continue
            if cfg["mode"] == "inline2":
                # 三轮注本：V2 正则挖音注 / 异文（含直音、石本异文）。
                if len(s) >= 8:
                    out.extend(_mine_inline(raw, chapter, book, lineno,
                                            _YINZHU_RES_V2, _YIWEN_RE_V2))
                continue
            if cfg["mode"] == "bracket2":
                op, cl = cfg["brackets"]
                for m in re.finditer(re.escape(op) + r"([^" + re.escape(cl) + r"]+)" + re.escape(cl), raw):
                    out.extend(_bracket_note_items(m.group(1), raw, m.start(),
                                                   chapter, book, lineno))
            if cfg["mode"] == "marker2":
                # 新注本二：疏议/答问标记后疏文；先抽 `X，Y` 逗号子句，
                # 无逗号整段回退为一条训诂（lemma 锚定标记前最近汉字，均须回得到本行）。
                for marker in cfg["markers"]:
                    for mm in re.finditer(re.escape(marker), raw):
                        annotation = raw[mm.end():]
                        items = _clause_items(annotation, raw, chapter, book,
                                              lineno, "medium")
                        if not items:
                            lemma = _preceding_lemma(raw, mm.start())
                            gloss = strip_ws(annotation)[:GLOSS_MAX]
                            if (lemma and gloss and lemma in raw
                                    and gloss in raw and len(gloss) >= 4):
                                items.append({
                                    "chapter": chapter, "lemma": lemma,
                                    "gloss": gloss, "type": NOTES_TYPE_XUNGU,
                                    "book": book, "line": lineno,
                                    "confidence": "medium",
                                })
                        out.extend(items)
            if cfg["mode"] == "bracket3":
                if _FRONT_MATTER_RE.search(s):
                    continue
                op, cl = cfg["brackets"]
                for m in re.finditer(re.escape(op) + r"([^" + re.escape(cl) + r"]+)" + re.escape(cl), raw):
                    out.extend(_bracket3_items(m.group(1), raw, m.start(),
                                              chapter, book, lineno))
    return out


# 三轮二批新注本：方言郭璞注括注。案语/引文出处括注不收；只收音注与训诂括注。
_B3_CITATION_RE = re.compile(
    r"^(案|各本|讹|订正|案语|臣|传曰|广雅|尔雅|说文|毛传|郑注|李善注|张湛注|"
    r"郭注|何休注|宋玉|李陵|潘岳|曹植|陆机|列子|庄子|淮南|楚辞|毛诗|周礼|"
    r"礼记|春秋|左传|国语|史记|汉书|广韵|集韵|韵会|字林|诗|礼|易|书)")
_B3_YIN_RE = re.compile(r"反|切|^音|叶音|二音|一音")
_B3_XUNGU_RE = re.compile(r"也|矣|焉|貌|谓|犹|如|然|训|言|释")


def _bracket3_items(annotation: str, raw: str, bracket_start: int,
                    chapter: str, book: str, line: int) -> list[dict]:
    """方言类括注：区分音注/训诂；引文与案语整段跳过，不硬造词目。"""
    items: list[dict] = []
    seen: set[tuple[str, str, str]] = set()
    ann = annotation.strip()
    if len(ann) < 2 or _B3_CITATION_RE.search(ann):
        return items

    def push(ntype: str, lemma: str, gloss: str, pos: int) -> None:
        if not gloss or gloss not in raw:
            return
        if not lemma:
            lemma = _preceding_lemma(raw, pos)
        if not lemma or lemma not in raw:
            return
        key = (ntype, lemma, gloss)
        if key in seen:
            return
        seen.add(key)
        items.append({
            "chapter": chapter, "lemma": lemma, "gloss": gloss[:GLOSS_MAX],
            "type": ntype, "book": book, "line": line,
            "confidence": "medium",
        })

    if _B3_YIN_RE.search(ann):
        push(NOTES_TYPE_YINZHU, _preceding_lemma(raw, bracket_start), ann,
             bracket_start)
    elif _B3_XUNGU_RE.search(ann) and len(ann) >= 3:
        push(NOTES_TYPE_XUNGU, _preceding_lemma(raw, bracket_start), ann,
             bracket_start)
    return items


# ---------------------------------------------------------------------------
# 四路之二：序跋/凡例体例条目（kind=体例）
# ---------------------------------------------------------------------------

TILI_HEADING_RE = re.compile(
    r"^\s*(自序|序|后序|跋|后跋|凡例|例言|例略|发凡|发例|解题|注例|"
    r"释例|体例|述|叙|题记|例)\s*$")
TILI_HEADING_HINT = re.compile(r"凡例|例言|例略|发凡|体例|注例|释例")
TILI_CLAUSE_RE = re.compile(
    r"凡例|例言|例略|发凡|体例|注例|释例|校例|章句|集解|笺注|疏义|"
    r"训诂|校勘|音义|注疏|传注|释义|注释凡例")
# 集藏小说/话本/演义/文评：序跋只立标题目，不收正文章句作体例条目。
TILI_NOVEL_RE = re.compile(r"集藏/(小说|话本|演义|文评)")
TILI_MAX_PER_BOOK = 12


def notes_tili() -> list[dict]:
    """从各书序跋/凡例/例略提炼体例条目。

    回源口径：lemma/gloss 均须为所在底本行的逐字子串；标题行立目，
    标题后含体例信号词的句子补条目。每书封顶 TILI_MAX_PER_BOOK，确定性抽取。
    """
    out: list[dict] = []
    seen: set[tuple[str, int, str]] = set()
    for fname in sorted(CATALOG):
        if not fname.endswith(".txt"):
            continue
        path = os.path.join(BOOKS_DIR, fname)
        if not os.path.exists(path):
            continue
        novel = bool(TILI_NOVEL_RE.search(CATALOG[fname].get("来源", "")))
        heading = ""
        kept = 0
        with open(path, encoding="utf-8", errors="ignore") as fh:
            for lineno, raw in enumerate(fh, start=1):
                s = strip_ws(raw)
                if not s:
                    continue
                if TILI_HEADING_RE.match(s) or (len(s) < 16
                                               and TILI_HEADING_HINT.search(s)):
                    heading = s[:20]
                    gloss = s[:GLOSS_MAX]
                    if gloss in raw:
                        key = (fname, lineno, gloss)
                        if key not in seen and kept < TILI_MAX_PER_BOOK:
                            seen.add(key)
                            kept += 1
                            out.append({
                                "chapter": heading, "lemma": heading or s[:2],
                                "gloss": gloss, "type": NOTES_TYPE_TILI,
                                "book": fname, "line": lineno,
                                "confidence": "medium",
                            })
                    continue
                if heading and not novel and TILI_CLAUSE_RE.search(s) and len(s) >= 6:
                    for clause in re.split(r"[。；;]", s):
                        c = strip_ws(clause)
                        if len(c) < 4 or not TILI_CLAUSE_RE.search(c):
                            continue
                        gloss = c[:GLOSS_MAX]
                        lemma = c[:2]
                        if gloss not in raw or lemma not in raw:
                            continue
                        key = (fname, lineno, gloss)
                        if key in seen or kept >= TILI_MAX_PER_BOOK:
                            continue
                        seen.add(key)
                        kept += 1
                        out.append({
                            "chapter": heading, "lemma": lemma, "gloss": gloss,
                            "type": NOTES_TYPE_TILI, "book": fname,
                            "line": lineno, "confidence": "medium",
                        })
                    if kept >= TILI_MAX_PER_BOOK:
                        break
    return out


# ---------------------------------------------------------------------------
# 四路之三：同书异本逐行对校异文（平行匹配段内短差异）
# ---------------------------------------------------------------------------

_YW_PUNCT_RE = re.compile(
    r"[\s，。、：；“”‘’？！《》（）()…—·「」『』□【】〔〕〈〉《》]")


def _variant_diff(zh: str, other: str) -> tuple[str, str] | None:
    """对齐两异本段，返回 (底本异文, 异本异文)；差异过长/为空不录。"""
    a = _YW_PUNCT_RE.sub("", zh)
    b = _YW_PUNCT_RE.sub("", other)
    if not a or not b:
        return None
    lcp = 0
    while lcp < min(len(a), len(b)) and a[lcp] == b[lcp]:
        lcp += 1
    lcs = 0
    while (lcs < min(len(a), len(b)) - lcp
           and a[-1 - lcs] == b[-1 - lcs]):
        lcs += 1
    ma = a[lcp:len(a) - lcs]
    mb = b[lcp:len(b) - lcs]
    # 只收单字替字（异体/通假/讹字）：平行段按五字法匹配，整词对齐不可靠，
    # 多字短语差异一律判为错位，进未解而不硬造。
    if len(ma) != 1 or len(mb) != 1 or ma == mb:
        return None
    return ma, mb


def notes_yowen(segments: list[dict]) -> list[dict]:
    """从已匹配的同书异本段内抽短异文；双锚点随平行段保留供自检回源。"""
    out: list[dict] = []
    seen: set[tuple[str, str, str]] = set()
    for seg in segments:
        diff = _variant_diff(seg["zh"], seg["other"])
        if not diff:
            continue
        ma, mb = diff
        zh_book, zh_ln = seg["anchor_zh"].split("::")
        ot_book, ot_ln = seg["anchor_other"].split("::")
        key = (seg["anchor_zh"], ma, mb)
        if key in seen:
            continue
        seen.add(key)
        out.append({
            "chapter": "", "lemma": ma, "gloss": mb,
            "type": NOTES_TYPE_YIWEN, "book": zh_book, "line": int(zh_ln),
            "confidence": "low", "_anchor_other": seg["anchor_other"],
        })
    return out


# ---------------------------------------------------------------------------
# 曲包元数据（十二首公版古曲；无音频文件，仅元数据）
# ---------------------------------------------------------------------------

MUSIC_TRACKS = [
    {"id": "yq001", "title": "高山流水", "composer": "传先秦·伯牙", "era": "先秦",
     "tuning": "琴曲·宫调", "sections": "四段", "confidence": "high", "score_ref": "null"},
    {"id": "yq002", "title": "广陵散", "composer": "传魏晋·嵇康", "era": "魏晋",
     "tuning": "琴曲·慢调", "sections": "四十五拍（存目）", "confidence": "medium", "score_ref": "null"},
    {"id": "yq003", "title": "阳关三叠", "composer": "唐·王维（诗）入曲", "era": "唐",
     "tuning": "琴曲·商调", "sections": "三段（三叠）", "confidence": "high", "score_ref": "null"},
    {"id": "yq004", "title": "梅花三弄", "composer": "传晋·桓伊", "era": "晋",
     "tuning": "琴曲（笛曲改编）", "sections": "三段（三弄）", "confidence": "medium", "score_ref": "null"},
    {"id": "yq005", "title": "平沙落雁", "composer": "明·佚名", "era": "明",
     "tuning": "琴曲·宫调", "sections": "六段", "confidence": "medium", "score_ref": "null"},
    {"id": "yq006", "title": "潇湘水云", "composer": "宋·郭沔", "era": "宋",
     "tuning": "琴曲·无射调", "sections": "十八段", "confidence": "high", "score_ref": "null"},
    {"id": "yq007", "title": "渔樵问答", "composer": "明·佚名", "era": "明",
     "tuning": "琴曲·商调", "sections": "十段", "confidence": "medium", "score_ref": "null"},
    {"id": "yq008", "title": "胡笳十八拍", "composer": "传汉·蔡琰", "era": "汉",
     "tuning": "琴曲", "sections": "十八拍", "confidence": "medium", "score_ref": "null"},
    {"id": "yq009", "title": "碣石调幽兰", "composer": "传南北朝·丘明", "era": "南北朝",
     "tuning": "琴曲·碣石调", "sections": "四段", "confidence": "high", "score_ref": "null"},
    {"id": "yq010", "title": "酒狂", "composer": "晋·阮籍", "era": "晋",
     "tuning": "琴曲·阮籍调", "sections": "一段", "confidence": "high", "score_ref": "null"},
    {"id": "yq011", "title": "长门怨", "composer": "传汉·司马相如", "era": "汉",
     "tuning": "琴曲", "sections": "片断传世", "confidence": "low", "score_ref": "null"},
    {"id": "yq012", "title": "醉渔唱晚", "composer": "传唐·皮日休、陆龟蒙", "era": "唐",
     "tuning": "琴曲·楚调", "sections": "七段", "confidence": "medium", "score_ref": "null"},
]

MUSIC_SOURCE = "传统公版琴曲，作者多属传说署名；无在世权利人"
MUSIC_LICENSE = "公版（传统古曲，词曲均超版权保护期）"


# ---------------------------------------------------------------------------
# 产物组装
# ---------------------------------------------------------------------------

def build_parallel() -> tuple[list[dict], list[dict], list[str]]:
    index_rows: list[dict] = []
    pair_files: list[dict] = []
    logs: list[str] = []
    for pair in PAIRS:
        segments, plogs = build_pair(pair)
        logs.extend(plogs)
        if len(segments) < 40:
            logs.append(f"{pair['id']}：有效段 {len(segments)} 不足 40，不入平行索引")
            continue
        index_rows.append({
            "id": pair["id"],
            "book_zh": pair["zh"],
            "book_other": pair["other"],
            "other_lang": "zh",
            "segments": str(len(segments)),
            "source_zh": source_of(pair["zh"]),
            "source_other": source_of(pair["other"]),
            "license": license_of(pair["zh"]),
            "confidence": "medium",
        })
        pair_files.append({"id": pair["id"], "segments": segments})
    return index_rows, pair_files, logs


CACHE_SOURCE = "字典快照 20261202·公版字书汇编"
CACHE_LICENSE = "公版（底本公版；汇编包装条款二次分发前待复核）"


RESUME_DIR = os.path.join(CACHE_DIR, "reading-resume")


def _snapshot_path(key: str) -> str:
    safe = re.sub(r"[^0-9A-Za-z一-龥]+", "_", key)
    return os.path.join(RESUME_DIR, safe + ".json")


def _snapshot_load(key: str, resume: bool) -> list[dict] | None:
    if not resume:
        return None
    path = _snapshot_path(key)
    if not os.path.exists(path):
        return None
    try:
        with open(path, encoding="utf-8") as fh:
            return json.load(fh)
    except (ValueError, OSError):
        return None


def _snapshot_save(key: str, items: list[dict]) -> None:
    os.makedirs(RESUME_DIR, exist_ok=True)
    with open(_snapshot_path(key), "w", encoding="utf-8") as fh:
        json.dump(items, fh, ensure_ascii=False)


def build_notes(parallel_segments: list[dict] | None = None,
                resume: bool = False
                ) -> tuple[list[dict], list[dict], list[str], list[dict]]:
    reservoirs = [
        ("nt001", "说文解字.txt", "说文部首训诂", notes_shuowen(), False),
        ("nt002", "毛诗故训传.txt", "毛传郑笺训诂", notes_maoshi(), False),
        ("nt003", "尔雅.txt", "尔雅释诂名物", notes_erya(), False),
        ("nt004", "释名.txt", "释名推名辨物", notes_shiming(), False),
    ]
    # 二轮新增：字典快照缓存（说文段注 / HDIC 古字书）。
    duanzhu_items, duanzhu_unresolved = notes_duanzhu()
    reservoirs.append(("nt015", "cache:shuowen-duanzhu/Codes/data", "说文段注训诂音义",
                       duanzhu_items, True))
    reservoirs.append(("nt016", "cache:pr-hdic/KTB.tsv", "篆隶万象名义",
                       notes_hdic_ktb(), True))
    reservoirs.append(("nt017", "cache:pr-hdic/KRM_definitions.tsv", "类聚名义抄",
                       notes_hdic_krm(), True))
    # 二轮新增：books/ 注疏本（可分离走标记/括号配对；不可分离走章节锚定 + 词条命中）。
    for cfg in BOOK_NOTE_CONFIGS:
        reservoirs.append((None, cfg["book"], cfg["system"],
                           notes_book_commentary(cfg), False))

    leishu_notes = notes_leishu()
    # 类书/政书按底本归并成条目组。
    groups: dict[str, list[dict]] = {}
    for item in leishu_notes:
        groups.setdefault(item["book"], []).append(item)

    index_rows: list[dict] = []
    note_files: list[dict] = []
    logs: list[str] = []

    # 固定 nt001–004；缓存底本占 nt015–017；动态底本与类书从 nt018 顺延，避免撞号。
    seq = 18
    for nid, book, system, items, is_cache in reservoirs:
        if not items:
            logs.append(f"{nid or book}：未抽出有效条目，不入注释索引")
            continue
        if nid is None:
            nid = f"nt{seq:03d}"
            seq += 1
        items.sort(key=lambda x: (x["line"], x["lemma"]))
        for i, item in enumerate(items, start=1):
            item["entry"] = f"{nid}-{i:04d}"
        source = CACHE_SOURCE if is_cache else source_of(book)
        license_ = CACHE_LICENSE if is_cache else license_of(book)
        index_rows.append({
            "id": nid, "book": book, "note_system": system,
            "entries": str(len(items)), "source": source,
            "license": license_, "confidence": items[0]["confidence"],
        })
        note_files.append({"id": nid, "items": items})

    for book, items in sorted(groups.items()):
        nid = f"nt{seq:03d}"
        seq += 1
        items.sort(key=lambda x: (x["line"], x["lemma"]))
        for i, item in enumerate(items, start=1):
            item["entry"] = f"{nid}-{i:04d}"
        index_rows.append({
            "id": nid, "book": book, "note_system": items[0].get("_system", "类书引文"),
            "entries": str(len(items)), "source": source_of(book),
            "license": license_of(book), "confidence": "medium",
        })
        note_files.append({"id": nid, "items": items})

    # 三轮新增注本：排在类书组之后，编号从 nt034 起顺延，既有 nt001–033 不重排。
    for cfg in NEW_BOOK_NOTE_CONFIGS:
        items = notes_book_commentary(cfg)
        if not items:
            logs.append(f"{cfg['book']}：未抽出有效条目，不入注释索引")
            continue
        nid = f"nt{seq:03d}"
        seq += 1
        items.sort(key=lambda x: (x["line"], x["lemma"]))
        for i, item in enumerate(items, start=1):
            item["entry"] = f"{nid}-{i:04d}"
        index_rows.append({
            "id": nid, "book": cfg["book"], "note_system": cfg["system"],
            "entries": str(len(items)), "source": source_of(cfg["book"]),
            "license": license_of(cfg["book"]), "confidence": items[0]["confidence"],
        })
        note_files.append({"id": nid, "items": items})

    # 四轮扩注新注本：宋刑统疏议答问、方言郭璞注；编号顺延，既有注本不重排。
    for cfg in NEW2_BOOK_NOTE_CONFIGS:
        items = _snapshot_load(cfg["book"], resume)
        if items is None:
            items = notes_book_commentary(cfg)
            _snapshot_save(cfg["book"], items)
        if not items:
            logs.append(f"{cfg['book']}：未抽出有效条目，不入注释索引")
            continue
        nid = f"nt{seq:03d}"
        seq += 1
        items.sort(key=lambda x: (x["line"], x["lemma"]))
        for i, item in enumerate(items, start=1):
            item["entry"] = f"{nid}-{i:04d}"
        index_rows.append({
            "id": nid, "book": cfg["book"], "note_system": cfg["system"],
            "entries": str(len(items)), "source": source_of(cfg["book"]),
            "license": license_of(cfg["book"]),
            "confidence": items[0]["confidence"],
        })
        note_files.append({"id": nid, "items": items})

    # 体例条目：序跋/凡例/例略提炼（kind=体例），跨书归并为一个体例注本。
    tili_items = _snapshot_load("tili", resume)
    if tili_items is None:
        tili_items = notes_tili()
        _snapshot_save("tili", tili_items)
    if tili_items:
        nid = f"nt{seq:03d}"
        seq += 1
        tili_items.sort(key=lambda x: (x["book"], x["line"], x["lemma"]))
        for i, item in enumerate(tili_items, start=1):
            item["entry"] = f"{nid}-{i:04d}"
        index_rows.append({
            "id": nid, "book": "（各书序跋凡例）", "note_system": "序跋凡例体例",
            "entries": str(len(tili_items)),
            "source": "本地底本序跋/凡例/例略逐字子串",
            "license": "公版（汉文古籍，作者与注家卒年超期）",
            "confidence": "medium",
        })
        note_files.append({"id": nid, "items": tili_items})

    # 异文对校：同书异本匹配段内短差异；双锚点随条目留供自检回源。
    yowen_items = notes_yowen(parallel_segments or [])
    if yowen_items:
        nid = f"nt{seq:03d}"
        seq += 1
        yowen_items.sort(key=lambda x: (x["book"], x["line"], x["lemma"]))
        for i, item in enumerate(yowen_items, start=1):
            item["entry"] = f"{nid}-{i:04d}"
        index_rows.append({
            "id": nid, "book": "（同书异本对校）", "note_system": "异本异文对校",
            "entries": str(len(yowen_items)),
            "source": "本地同书异本逐行对校",
            "license": "公版（汉文古籍，作者与注家卒年超期）",
            "confidence": "low",
        })
        note_files.append({"id": nid, "items": yowen_items})

    # 未解台账：反切缺上下字（字目级）+ 注文不可分离（底本级）+ 六类新判。
    unresolved: list[dict] = list(duanzhu_unresolved)
    for book, reason in DEFERRED_COMMENTARY_BOOKS:
        unresolved.append({
            "book": book, "anchor": "-", "lemma": "-",
            "reason": reason, "stage": "注疏底本清扫",
        })
    for book, reason, detail in DEFERRED_ROUND4:
        unresolved.append({
            "book": book, "anchor": "-", "lemma": "-",
            "reason": f"{reason}：{detail}", "stage": "四轮扩注清扫",
        })
    return index_rows, note_files, logs, unresolved


def render_parallel(index_rows: list[dict], pair_files: list[dict]) -> dict[str, str]:
    artifacts: dict[str, str] = {}
    header = "# id\tbook_zh\tbook_other\tother_lang\tsegments\tsource_zh\tsource_other\tlicense\tconfidence\n"
    lines = [header.rstrip("\n")]
    for row in index_rows:
        lines.append("\t".join(row[k] for k in
                     ("id", "book_zh", "book_other", "other_lang", "segments",
                      "source_zh", "source_other", "license", "confidence")))
    artifacts["parallel/parallel_index.tsv"] = "\n".join(lines) + "\n"

    for pf in pair_files:
        body = ["# seg\tzh\tother\tanchor_zh\tanchor_other"]
        for seg in pf["segments"]:
            body.append("\t".join(str(seg[k]) for k in
                         ("seg", "zh", "other", "anchor_zh", "anchor_other")))
        artifacts[f"parallel/{pf['id']}.tsv"] = "\n".join(body) + "\n"
    return artifacts


def render_notes(index_rows: list[dict], note_files: list[dict]) -> dict[str, str]:
    artifacts: dict[str, str] = {}
    lines = ["# id\tbook\tnote_system\tentries\tsource\tlicense\tconfidence"]
    for row in index_rows:
        lines.append("\t".join(row[k] for k in
                     ("id", "book", "note_system", "entries", "source",
                      "license", "confidence")))
    artifacts["notes/notes_index.tsv"] = "\n".join(lines) + "\n"

    for nf in note_files:
        body = ["# entry\tchapter\tlemma\tgloss\ttype\tbook\tline\tconfidence"]
        for item in nf["items"]:
            cells = [str(item[k]) for k in
                     ("entry", "chapter", "lemma", "gloss", "type", "book",
                      "line", "confidence")]
            # 单元格内制表符/换行一律压成空格，避免脏字符撑破 TSV 列。
            body.append("\t".join(c.replace("\t", " ").replace("\r", " ")
                                  .replace("\n", " ") for c in cells))
        artifacts[f"notes/{nf['id']}.tsv"] = "\n".join(body) + "\n"
    return artifacts


def render_music() -> dict[str, str]:
    body = ["# id\ttitle\tcomposer\tera\ttuning\tsections\tsource\tlicense\tconfidence\tscore_ref"]
    for t in MUSIC_TRACKS:
        body.append("\t".join((
            t["id"], t["title"], t["composer"], t["era"], t["tuning"],
            t["sections"], MUSIC_SOURCE, MUSIC_LICENSE, t["confidence"],
            t["score_ref"])))
    return {"music/playlist.tsv": "\n".join(body) + "\n"}


def render_unresolved(unresolved: list[dict]) -> dict[str, str]:
    body = ["# book\tanchor\tlemma\treason\tstage"]
    for row in sorted(unresolved, key=lambda r: (r["book"], r["lemma"], r["reason"])):
        body.append("\t".join(str(row[k]) for k in
                     ("book", "anchor", "lemma", "reason", "stage")))
    return {"notes/notes_unresolved.tsv": "\n".join(body) + "\n"}


def assemble(resume: bool = False) -> tuple[dict[str, str], dict, list[str]]:
    p_index, p_files, p_logs = build_parallel()
    all_segments = [seg for pf in p_files for seg in pf["segments"]]
    n_index, n_files, n_logs, unresolved = build_notes(all_segments, resume=resume)
    artifacts = {}
    artifacts.update(render_parallel(p_index, p_files))
    artifacts.update(render_notes(n_index, n_files))
    artifacts.update(render_unresolved(unresolved))
    artifacts.update(render_music())
    summary = {
        "parallel_pairs": len(p_index),
        "parallel_segments": sum(int(r["segments"]) for r in p_index),
        "note_books": len(n_index),
        "note_entries": sum(int(r["entries"]) for r in n_index),
        "note_unresolved": len(unresolved),
        "music": len(MUSIC_TRACKS),
    }
    return artifacts, summary, p_logs + n_logs


# ---------------------------------------------------------------------------
# 回源自检（抽样千分之三；曲目全量）
# ---------------------------------------------------------------------------

def _book_line(book: str, line: int) -> str:
    """回源取原文行；``cache:`` 前缀指向字典快照缓存（JSON 取整篇原文，TSV 取物理行）。"""
    if book.startswith("cache:"):
        rel = book[len("cache:"):]
        path = os.path.join(CACHE_DIR, rel)
        if not os.path.exists(path):
            return ""
        if rel.endswith(".json"):
            with open(path, encoding="utf-8", errors="ignore") as fh:
                return fh.read()
        with open(path, encoding="utf-8", errors="ignore") as fh:
            for lineno, raw in enumerate(fh, start=1):
                if lineno == line:
                    return raw.rstrip("\r\n")
        return ""
    path = os.path.join(BOOKS_DIR, book)
    if not os.path.exists(path):
        return ""
    with open(path, encoding="utf-8", errors="ignore") as fh:
        for lineno, raw in enumerate(fh, start=1):
            if lineno == line:
                return raw.rstrip("\r\n")
    return ""


_BOOK_TEXT_CACHE: dict[str, str] = {}


def _chapter_in_book(book: str, chapter: str) -> bool:
    """chapter 题署须能在该书原文中找到（缓存全书文本，避免逐条重读）。"""
    if book.startswith("cache:"):
        return True
    if book not in _BOOK_TEXT_CACHE:
        path = os.path.join(BOOKS_DIR, book)
        if not os.path.exists(path):
            _BOOK_TEXT_CACHE[book] = ""
        else:
            with open(path, encoding="utf-8", errors="ignore") as fh:
                _BOOK_TEXT_CACHE[book] = fh.read()
    return chapter in _BOOK_TEXT_CACHE[book]


def sample_indices(total: int, ratio: float, floor: int) -> list[int]:
    n = max(floor, int(round(total * ratio)))
    if total <= n:
        return list(range(total))
    step = total / n
    return sorted({int(i * step) for i in range(n)})


def selfcheck(artifacts: dict[str, str], summary: dict) -> list[str]:
    problems: list[str] = []

    # 平行文本：每对至少抽 2 段，总抽样千分之三。
    for rel, text in artifacts.items():
        if not rel.startswith("parallel/") or rel.endswith("parallel_index.tsv"):
            continue
        rows = [r for r in text.splitlines()[1:] if r.strip()]
        for i in sample_indices(len(rows), 0.003, 2):
            cells = rows[i].split("\t")
            seg, zh, other, azh, aot = cells
            zh_book, zh_ln = azh.split("::")
            ot_book, ot_ln = aot.split("::")
            zh_line = _book_line(zh_book, int(zh_ln))
            ot_line = _book_line(ot_book, int(ot_ln))
            if zh not in zh_line:
                problems.append(f"平行 {rel} 段{seg}：zh 非 {zh_book}::{zh_ln} 逐字子串")
            if other not in ot_line:
                problems.append(f"平行 {rel} 段{seg}：other 非 {ot_book}::{ot_ln} 逐字子串")

    # 注释：抽千分之三（下限 8 条）；gloss 须在底本行或类书索引行内。
    note_rows: list[tuple[str, list[str]]] = []
    for rel, text in artifacts.items():
        if not rel.startswith("notes/") or rel.endswith("notes_index.tsv"):
            continue
        if rel.endswith("notes_unresolved.tsv"):
            continue
        rows = [r.split("\t") for r in text.splitlines()[1:] if r.strip()]
        note_rows.append((rel, rows))
    total_notes = sum(len(r) for _, r in note_rows)
    picked: list[tuple[str, list[str]]] = []
    for rel, rows in note_rows:
        for i in sample_indices(len(rows), 0.003, 1):
            picked.append((rel, rows[i]))
    if len(picked) < 8:
        # 补足下限 8 条（按确定性顺序取）。
        all_rows = [(rel, r) for rel, rows in note_rows for r in rows]
        picked = [(rel, r) for rel, r in all_rows[:8]]

    # 平行段双锚点表：anchor_zh → anchor_other，供异文对校条目双侧回源。
    anchor_map: dict[str, str] = {}
    for rel, text in artifacts.items():
        if not rel.startswith("parallel/") or rel.endswith("parallel_index.tsv"):
            continue
        for r in text.splitlines()[1:]:
            if not r.strip():
                continue
            cells = r.split("\t")
            if len(cells) >= 5:
                anchor_map[cells[3]] = cells[4]

    for rel, cells in picked:
        entry, chapter, lemma, gloss, ntype, book, line, conf = cells
        # 契约自检：type 落合法值内；chapter 若有值须在该书章目内；line 为整数；confidence 合法。
        if ntype not in NOTES_TYPES:
            problems.append(f"注释 {rel} {entry}：type 非法 {ntype}")
        if chapter.strip() and not _chapter_in_book(book, chapter):
            problems.append(f"注释 {rel} {entry}：chapter「{chapter}」不在 {book} 章目内")
        if not line.isdigit():
            problems.append(f"注释 {rel} {entry}：line 非整数 {line}")
        if conf not in ("high", "medium", "low"):
            problems.append(f"注释 {rel} {entry}：confidence 非法 {conf}")
        raw_line = _book_line(book, int(line) if line.isdigit() else 0)
        anchor = f"{book}::{line}"
        other_anchor = anchor_map.get(anchor)
        in_book = gloss in raw_line
        in_lex = False
        if not in_book:
            for index_file in ("leishu/entries.tsv", "dianzhang/entries.tsv"):
                path = os.path.join(LEX_DIR, index_file)
                if not os.path.exists(path):
                    continue
                with open(path, encoding="utf-8", errors="ignore") as fh:
                    for lex_raw in fh:
                        if gloss in lex_raw:
                            in_lex = True
                            break
                if in_lex:
                    break
        # 异文对校条目：gloss 须在异本行，lemma 须在底本行；双侧均可回源。
        if other_anchor and ntype == NOTES_TYPE_YIWEN:
            ot_book, ot_ln = other_anchor.split("::")
            ot_line = _book_line(ot_book, int(ot_ln))
            if lemma not in raw_line:
                problems.append(f"注释 {rel} {entry}：异文 lemma 未回到底本行 {anchor}")
            if gloss not in ot_line:
                problems.append(f"注释 {rel} {entry}：异文 gloss 未回到异本行 {other_anchor}")
            continue
        if not (in_book or in_lex):
            problems.append(f"注释 {rel} {entry}：gloss 既非 books/ 也非类书索引逐字子串")
        if lemma not in raw_line and not in_book:
            problems.append(f"注释 {rel} {entry}：lemma 未回到底本行 {book}::{line}")

    # 曲目十二首全量核对：曲名/朝代/来源自洽，score_ref 为 null 或本地底本。
    music_text = artifacts["music/playlist.tsv"]
    mrows = [r.split("\t") for r in music_text.splitlines()[1:] if r.strip()]
    if len(mrows) != 12:
        problems.append(f"曲目数 {len(mrows)} ≠ 12")
    for cells in mrows:
        tid, title, composer, era, tuning, sections, source, license_, conf, score_ref = cells
        if not title or not era or not source or not license_:
            problems.append(f"曲目 {tid}：曲名/朝代/来源/许可有空值")
        if score_ref != "null" and not os.path.exists(os.path.join(BOOKS_DIR, score_ref)):
            problems.append(f"曲目 {tid}：score_ref {score_ref} 本地不存在")
        if conf not in ("high", "medium", "low"):
            problems.append(f"曲目 {tid}：confidence 枚举非法 {conf}")
    return problems


# ---------------------------------------------------------------------------
# 落盘 / 校验
# ---------------------------------------------------------------------------

def write_artifacts(artifacts: dict[str, str]) -> None:
    for directory in (PARALLEL_DIR, NOTES_DIR, MUSIC_DIR):
        os.makedirs(directory, exist_ok=True)
        # 清掉上一轮遗留的 tsv，保证不再入选的旧对/旧条目不残留（幂等闭环）。
        for old in os.listdir(directory):
            if old.endswith(".tsv"):
                os.remove(os.path.join(directory, old))
    for rel, content in artifacts.items():
        path = os.path.join(READING_DIR, rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8", newline="\n") as fh:
            fh.write(content)


def sha256_of(content: str) -> str:
    return hashlib.sha256(content.encode("utf-8")).hexdigest()


def main(argv: list[str]) -> int:
    do_check = "--check" in argv
    do_resume = "--resume" in argv
    do_offline = "--offline" in argv
    # --offline：纯本地模式，不读任何远程源；本生成器只读 books/ 与本地缓存，
    # 显式挂此旗即锁定离线口径（留作将来接入抓取时的断网闸口）。
    if do_offline:
        os.environ["READING_ASSETS_OFFLINE"] = "1"
    artifacts, summary, logs = assemble(resume=do_resume)

    if not do_check:
        write_artifacts(artifacts)
        print("READING-ASSETS: UPDATE（平行 %d 部 %d 段 / 注释 %d 部 %d 条 / 未解 %d / 曲目 %d）"
              % (summary["parallel_pairs"], summary["parallel_segments"],
                 summary["note_books"], summary["note_entries"],
                 summary["note_unresolved"], summary["music"]))
        for log in logs:
            print("  · " + log)
        return 0

    # --check：先重算内存产物，再与磁盘逐字节比对；然后跑回源自检。
    problems: list[str] = []
    for rel, content in artifacts.items():
        path = os.path.join(READING_DIR, rel)
        if not os.path.exists(path):
            problems.append(f"缺产物 {rel}")
            continue
        with open(path, encoding="utf-8") as fh:
            on_disk = fh.read()
        if on_disk != content:
            problems.append(f"产物漂移 {rel}（磁盘与重算不一致）")

    problems.extend(selfcheck(artifacts, summary))

    # 幂等指纹：列出本次产物 sha256，供两次连跑比对。
    for rel in sorted(artifacts):
        print(f"  sha256 {sha256_of(artifacts[rel])}  {rel}")

    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("READING-ASSETS: FAIL（平行 %d 部 %d 段 / 注释 %d 部 %d 条 / 曲目 %d / 问题 %d）"
              % (summary["parallel_pairs"], summary["parallel_segments"],
                 summary["note_books"], summary["note_entries"], summary["music"],
                 len(problems)))
        return 1

    print("READING-ASSETS: OK（平行 %d 部 %d 段 / 注释 %d 部 %d 条 / 曲目 %d）"
          % (summary["parallel_pairs"], summary["parallel_segments"],
             summary["note_books"], summary["note_entries"], summary["music"]))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
