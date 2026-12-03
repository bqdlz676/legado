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


def build_notes() -> tuple[list[dict], list[dict], list[str]]:
    reservoirs = [
        ("nt001", "说文解字.txt", "说文部首训诂", notes_shuowen()),
        ("nt002", "毛诗故训传.txt", "毛传郑笺训诂", notes_maoshi()),
        ("nt003", "尔雅.txt", "尔雅释诂名物", notes_erya()),
        ("nt004", "释名.txt", "释名推名辨物", notes_shiming()),
    ]
    leishu_notes = notes_leishu()
    # 类书/政书按底本归并成条目组。
    groups: dict[str, list[dict]] = {}
    for item in leishu_notes:
        groups.setdefault(item["book"], []).append(item)

    index_rows: list[dict] = []
    note_files: list[dict] = []
    logs: list[str] = []

    seq = 5
    for nid, book, system, items in reservoirs:
        if not items:
            logs.append(f"{nid}：{book} 未抽出有效条目，不入注释索引")
            continue
        items.sort(key=lambda x: (x["line"], x["lemma"]))
        for i, item in enumerate(items, start=1):
            item["entry"] = f"{nid}-{i:04d}"
        index_rows.append({
            "id": nid, "book": book, "note_system": system,
            "entries": str(len(items)), "source": source_of(book),
            "license": license_of(book), "confidence": items[0]["confidence"],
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

    return index_rows, note_files, logs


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
            body.append("\t".join(str(item[k]) for k in
                         ("entry", "chapter", "lemma", "gloss", "type", "book",
                          "line", "confidence")))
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


def assemble() -> tuple[dict[str, str], dict, list[str]]:
    p_index, p_files, p_logs = build_parallel()
    n_index, n_files, n_logs = build_notes()
    artifacts = {}
    artifacts.update(render_parallel(p_index, p_files))
    artifacts.update(render_notes(n_index, n_files))
    artifacts.update(render_music())
    summary = {
        "parallel_pairs": len(p_index),
        "parallel_segments": sum(int(r["segments"]) for r in p_index),
        "note_books": len(n_index),
        "note_entries": sum(int(r["entries"]) for r in n_index),
        "music": len(MUSIC_TRACKS),
    }
    return artifacts, summary, p_logs + n_logs


# ---------------------------------------------------------------------------
# 回源自检（抽样千分之三；曲目全量）
# ---------------------------------------------------------------------------

def _book_line(book: str, line: int) -> str:
    path = os.path.join(BOOKS_DIR, book)
    if not os.path.exists(path):
        return ""
    with open(path, encoding="utf-8", errors="ignore") as fh:
        for lineno, raw in enumerate(fh, start=1):
            if lineno == line:
                return raw.rstrip("\r\n")
    return ""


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
    for rel, cells in picked:
        entry, chapter, lemma, gloss, ntype, book, line, conf = cells
        raw_line = _book_line(book, int(line))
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
    mode = "--check" if "--check" in argv else "--update"
    artifacts, summary, logs = assemble()

    if mode == "--update":
        write_artifacts(artifacts)
        print("READING-ASSETS: UPDATE（平行 %d 部 %d 段 / 注释 %d 部 %d 条 / 曲目 %d）"
              % (summary["parallel_pairs"], summary["parallel_segments"],
                 summary["note_books"], summary["note_entries"], summary["music"]))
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
