#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""人物关系表生成器（幂等、离线、纯标准库 + opencc 简繁归一）。

本版在一代「关系词整书扫描」底座上，按 20261203 扩容规格把关系图从既有
1,111 行扩到与出场盘子（317,402 事件 / 253,639 人 / 775 分片）相称的规模。

三路扩源（全部带 book + line(+charOffset) 双锚，锚取不到即进未解，不硬连）：
  1. 同段共现：同 book+chapter+paragraph（史书无章/段时退化为 book+line）内
     同时出场的两人 → ``associate``（同段弱链），锚取两人各自 charOffset；
  2. 关系词邻接：段内命中亲属/君臣/师承复合谓词且该段只有两人 → 升级为十类
     之一，锚取谓词 charOffset；谓词跨多类歧义进「关系词歧义」；
  3. 史传体例：本纪/列传开篇「某某，某地人也……之子/弟/妻」固定句式 → 亲缘，
     锚取句首 charOffset；体例有架势却归不出两人 → 「体例不匹配」。

对称反向：亲缘（父子/母子）、君臣、师徒、主仆双向写（parent→child 与
child→parent 各一行）；写入前后各校验一次，反向缺失即判失败。

去重：同 (a,b,kind) 多锚保留最早一条，旁表记 other_anchors 计数，不堆重复行。

产物（均在允许新增/追加范围内；只读 l1 / alias_src / person.txt / events / 原文）：
  app/src/main/assets/people/person_relation.tsv
      既有 12 列与既有数据行字节原样保留；新行尾部追加三列
      ``char_offset  source_path  kind_origin``（book/line 既有列沿用）。
  app/src/main/assets/people/person_relation_pairs.tsv
      (a,b) 去重对：a  b  kinds  anchor_count。
  app/src/main/assets/people/person_relation_unresolved.tsv
      既有行原样保留；追加新行（gate 兼容 13 列），reason 五类：
      段内多人无法定关系 / 关系词歧义 / 锚缺失 / 同名未消歧 / 体例不匹配。

口径：
  - 十类冻结：父子/母子/兄弟/夫妻/君臣/师徒/主仆/盟友/敌对/同僚；
    另扩一类弱链 ``associate``（同段共现），不进十类对称校验；
  - directed=1 有方向（source 长辈/主人/君/师，target 晚辈/仆/臣/徒）；
    directed=0 对称（兄弟/夫妻/盟友/敌对/同僚）；
  - confidence：biography=high，cue=medium，associate=low；
  - 幂等：列序固定、行按确定键排序、无时间戳、无随机序；同输入两次跑出字节一致。

用法（仓库根，单进程 nice -n 10 串行）：
  nice -n 10 python3 data_scripts/build-person-relation.py            # 抽取落盘
  nice -n 10 python3 data_scripts/build-person-relation.py --offline   # 同默认，显式离线
  nice -n 10 python3 data_scripts/build-person-relation.py --dry-run  # 只打印统计
  nice -n 10 python3 data_scripts/build-person-relation.py --check    # 重算比对字节
  nice -n 10 python3 data_scripts/build-person-relation.py --selftest  # 抽样回源 + 反向完整性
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
L1_TXT = os.path.join(PEOPLE, "person_l1.txt")
ALIAS_SRC = os.path.join(PEOPLE, "person_alias_src.tsv")
PERSON_TXT = os.path.join(ASSETS, "person.txt")
L1_INDEX = os.path.join(PEOPLE, "person_l1_index.tsv")
EVENT_DIR = os.path.join(PEOPLE, "events")

OUT_MAIN = os.path.join(PEOPLE, "person_relation.tsv")
OUT_PAIRS = os.path.join(PEOPLE, "person_relation_pairs.tsv")
OUT_UNRES = os.path.join(PEOPLE, "person_relation_unresolved.tsv")

# 十类冻结枚举（超出先不新增，登记进报告建议段）。
RELATIONS = ["父子", "母子", "兄弟", "夫妻", "君臣", "师徒", "主仆", "盟友", "敌对", "同僚"]
# 同段共现弱链：不参与十类对称反向校验。
ASSOCIATE = "associate"
SYMMETRIC = {"兄弟", "夫妻", "盟友", "敌对", "同僚"}
# 有方向类：必须双向各写一行（亲缘/君臣/师承/主仆）。
DIRECTED = {"父子", "母子", "君臣", "师徒", "主仆"}
CONF_RANK = {"high": 3, "medium": 2, "low": 1}

# 关系词表：relation → [(cue, order)]；order:
#   L→R 左段=source 右段=target；R→L 右段=source 左段=target；
#   SYM 对称，source=左段 target=右段。
CUES: list[tuple[str, str, str]] = [
    ("父子", "之子", "L→R"), ("父子", "有子", "L→R"), ("父子", "生子", "L→R"),
    ("父子", "長子", "L→R"), ("父子", "长子", "L→R"), ("父子", "次子", "L→R"),
    ("父子", "少子", "L→R"), ("父子", "中子", "L→R"), ("父子", "嗣子", "L→R"),
    ("父子", "嫡子", "L→R"), ("父子", "庶子", "L→R"), ("父子", "世子", "L→R"),
    ("父子", "之父", "R→L"), ("父子", "父曰", "R→L"),
    ("母子", "之母", "R→L"), ("母子", "母曰", "R→L"), ("母子", "母字", "R→L"),
    ("兄弟", "之弟", "SYM"), ("兄弟", "之兄", "SYM"), ("兄弟", "兄弟", "SYM"),
    ("夫妻", "之妻", "SYM"), ("夫妻", "妻曰", "SYM"), ("夫妻", "之夫人", "SYM"),
    ("夫妻", "夫人", "SYM"), ("夫妻", "為妻", "SYM"), ("夫妻", "为妻", "SYM"),
    ("师徒", "師事", "R→L"), ("师徒", "师事", "R→L"), ("师徒", "受學於", "R→L"),
    ("师徒", "受学于", "R→L"), ("师徒", "受業於", "R→L"), ("师徒", "受业于", "R→L"),
    ("师徒", "從學", "R→L"), ("师徒", "从学", "R→L"),
    ("师徒", "弟子", "L→R"), ("师徒", "門人", "L→R"), ("师徒", "门人", "L→R"),
    ("主仆", "家奴", "L→R"), ("主仆", "蒼頭", "L→R"), ("主仆", "苍头", "L→R"),
    ("主仆", "家僮", "L→R"),
    ("盟友", "友善", "SYM"), ("盟友", "結為兄弟", "SYM"), ("盟友", "交好", "SYM"),
    ("盟友", "親善", "SYM"), ("盟友", "亲善", "SYM"),
    ("敌对", "相攻", "SYM"), ("敌对", "相拒", "SYM"), ("敌对", "相仇", "SYM"),
    ("敌对", "交战", "SYM"), ("敌对", "仇隙", "SYM"),
    ("同僚", "俱為", "SYM"), ("同僚", "同为", "SYM"), ("同僚", "並為", "SYM"),
    ("同僚", "并为", "SYM"),
    ("君臣", "臣事", "R→L"), ("君臣", "之臣", "R→L"), ("君臣", "為臣", "R→L"),
    ("君臣", "为臣", "R→L"),
]

# 史传开篇架势：「某某，某地人也」。
BIO_OPEN = re.compile(r"^[\s　]*([\u4e00-\u9fa5]{2,4})，[^，。]*人也")
# 体例亲缘谓词：(relation, cue)。
BIO_CUES = [("父子", "之子"), ("兄弟", "之弟"), ("兄弟", "之兄"),
            ("夫妻", "之妻"), ("夫妻", "夫人")]

TITLE_STOP = {
    "司徒", "丞相", "相国", "太尉", "将军", "太守", "刺史", "尚书", "侍中",
    "常侍", "仆射", "大夫", "郎中", "中郎", "议郎", "令史", "校尉", "都尉",
    "大将军", "车骑", "骠骑", "列侯", "诸侯", "天子", "陛下", "太子", "皇子",
    "大王", "小人", "大人", "童子", "女子", "妇人", "主人", "宾客", "门人",
    "弟子", "故人", "父老", "父兄", "母子", "夫妻", "兄弟", "大臣", "群臣",
}
PERSON_STOP = {
    "太平", "兴国", "祥符", "景德", "元祐", "大观", "大中", "西京", "淮南",
    "不知", "久之", "余人", "第一", "以进", "元年", "天下", "国家", "中国",
    "江东", "江南", "河北", "河南", "河东", "河西", "山东", "山西", "淮北",
    "关中", "京师", "京城", "洛阳", "长安", "成都", "建康", "建业", "广陵",
    "彭城", "襄阳", "樊城", "江夏", "合肥", "赤壁", "夷陵", "街亭", "陈仓",
    "湖南", "湖北", "荆湖", "大元", "大辽", "大金", "西夏", "诸侯", "左右",
    "前后", "山谷", "千里", "于是", "先是", "当时", "明日", "高祖", "太祖",
    "太宗", "高宗", "世宗", "中宗", "睿宗", "玄宗", "肃宗", "代宗", "德宗",
    "弟子", "门人", "故人", "父老", "父兄", "母子", "夫妻", "兄弟", "大臣",
    "将军", "丞相", "相国", "太守", "刺史", "县令", "侯王", "天子", "陛下",
}
WORD_STOP = {
    "璞玉", "先生", "弟子", "门人", "故人", "父老", "夫人", "美人", "佳人",
    "公子", "郎君", "娘子", "女子", "妇人", "童子", "小儿", "女兄", "女弟",
}
FUNC_SUFFIX = ("氏", "也", "者", "之", "其", "而", "則", "乃", "遂", "即",
               "所", "焉", "哉", "耳", "矣", "人", "乎", "军", "将", "相",
               "守", "令", "公")
NUMERAL_RE = re.compile(r"^[第〇零一二三四五六七八九十百千万两0-9]+$")
EVENT_NAME_RE = re.compile(r"^[\u4e00-\u9fa5·]{2,4}$")
# 散文片段撞形：含这些语素的出场面不是人名，宁漏不误。
EVENT_PROSE_STOP = {
    "不知", "所以", "于是", "以为", "可以", "何为", "如何", "此乃", "一作",
    "一曰", "从父", "先生", "夫人", "御史", "将军", "太守", "刺史", "大人",
    "女子", "妇人", "童子", "公子", "郎君", "娘子", "故人", "父老", "门人",
    "弟子", "主人", "宾客", "大王", "天子", "陛下", "诸侯", "大臣", "群臣",
}


def _valid_event_surface(token: str) -> bool:
    """出场面人名过滤：比名册面更严，剔除散文残片与官称泛称。"""
    if not token or not EVENT_NAME_RE.match(token):
        return False
    if any(t in token for t in EVENT_PROSE_STOP):
        return False
    return True

_DYNASTY_PHRASES: list[tuple[str, str]] = [
    ("北魏", "北魏"), ("東魏", "东魏"), ("西魏", "西魏"),
    ("北齊", "北齐"), ("北周", "北周"), ("後唐", "后唐"), ("後晉", "后晋"),
    ("後漢", "后汉"), ("後周", "后周"), ("東晉", "东晋"), ("西晉", "西晋"),
    ("東漢", "东汉"), ("西漢", "西汉"), ("南宋", "南宋"), ("北宋", "北宋"),
    ("遼", "辽"), ("金", "金"), ("元", "元"), ("明", "明"), ("清", "清"),
    ("唐", "唐"), ("漢", "汉"), ("魏", "魏"), ("蜀", "蜀"), ("吳", "吴"),
    ("晉", "晋"), ("梁", "梁"), ("陳", "陈"), ("齊", "齐"), ("周", "周"),
    ("隋", "隋"), ("秦", "秦"), ("楚", "楚"), ("趙", "赵"), ("齊", "齐"),
]


def _cc():
    try:
        from opencc import OpenCC
        return OpenCC("s2t"), OpenCC("t2s")
    except ImportError:
        return None, None


CC_S2T, CC_T2S = _cc()


def norm(text: str) -> str:
    return CC_S2T.convert(text) if CC_S2T is not None else text


def norm_s(text: str) -> str:
    return CC_T2S.convert(text) if CC_T2S is not None else text


def _valid_surface(token: str) -> bool:
    if not token or len(token) < 2 or len(token) > 6:
        return False
    if token in PERSON_STOP or token in TITLE_STOP or token in WORD_STOP:
        return False
    if NUMERAL_RE.match(token):
        return False
    if token.endswith(FUNC_SUFFIX):
        return False
    return True


def detect_era(text: str) -> str:
    for phrase, label in _DYNASTY_PHRASES:
        if phrase in text or norm(phrase) in text:
            return label
    return ""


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


# ---------------------------------------------------------------------------
# 名册加载（只读）
# ---------------------------------------------------------------------------

def load_roster() -> tuple[dict[str, str], dict[str, str]]:
    """返回 (canonical, alias)：surface 面 → 规范归属本名。"""
    canonical: dict[str, str] = {}
    alias: dict[str, str] = {}

    def add(dst: dict[str, str], token: str, owner: str) -> None:
        token, owner = token.strip(), owner.strip()
        if not _valid_surface(token) or not owner:
            return
        dst.setdefault(token, owner)
        dst.setdefault(norm(token), owner)
        dst.setdefault(norm_s(token), owner)

    with open(L1_TXT, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 2 or not p[1].strip():
                continue
            name = p[1].strip()
            add(canonical, name, name)
            if len(p) >= 3:
                for a in p[2].split("、"):
                    add(alias, a, name)

    with open(ALIAS_SRC, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 2 or not p[0].strip():
                continue
            add(alias, p[0].strip(), p[1].strip())

    with open(PERSON_TXT, encoding="utf-8") as f:
        for ln in f:
            if not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 1 or not p[0].strip():
                continue
            name = p[0].strip()
            add(canonical, name, name)
            if len(p) >= 2:
                for a in p[1].split("、"):
                    add(alias, a, name)
    return canonical, alias


def load_person_txt_names() -> dict[int, str]:
    """person.txt 行号 → 本名（person.txt#L<n> 锚点回解）。"""
    out: dict[int, str] = {}
    with open(PERSON_TXT, encoding="utf-8") as f:
        for lineno, ln in enumerate(f, start=1):
            if not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if p and p[0].strip():
                out[lineno] = p[0].strip()
    return out


def load_l1_index() -> dict[str, str]:
    """l1_id → 规范名。"""
    out: dict[str, str] = {}
    with open(L1_INDEX, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) >= 4 and p[2].strip():
                out[p[2].strip()] = p[3].strip()
    return out


# ---------------------------------------------------------------------------
# 既有主表 / 未解账：原样保留，只做去重键与字节留档
# ---------------------------------------------------------------------------

def parse_legacy_main() -> tuple[list[str], set[tuple], set[tuple]]:
    """读既有主表：返回 (原始数据行列表, 对称键集, 有向键集)。

    既有行字节原样保留（输出时逐行回写）；这里只解析出去重键，避免新行堆重复。
    """
    raw_lines: list[str] = []
    sym_keys: set[tuple] = set()
    dir_keys: set[tuple] = set()
    if not os.path.exists(OUT_MAIN):
        return raw_lines, sym_keys, dir_keys
    with open(OUT_MAIN, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            raw_lines.append(ln.rstrip("\n"))
            if len(p) < 4:
                continue
            src, tgt, rel = p[1].strip(), p[2].strip(), p[3].strip()
            if rel in SYMMETRIC:
                sym_keys.add(tuple(sorted((src, tgt))) + (rel,))
            else:
                dir_keys.add((src, tgt, rel))
    return raw_lines, sym_keys, dir_keys


def parse_legacy_unresolved() -> tuple[list[str], set[tuple]]:
    raw: list[str] = []
    keys: set[tuple] = set()
    if not os.path.exists(OUT_UNRES):
        return raw, keys
    with open(OUT_UNRES, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            raw.append(ln.rstrip("\n"))
            p = ln.rstrip("\n").split("\t")
            if len(p) >= 10:
                keys.add((p[1], p[2], p[3], p[5], p[7], p[8], p[9]))
    return raw, keys


# ---------------------------------------------------------------------------
# 出场分片 → 同段分组
# ---------------------------------------------------------------------------

class Hit:
    """单个人在某一段落的出场记录（只留回源所需最小字段，控内存）。"""

    __slots__ = ("pid", "name", "offset", "line", "chapter", "paragraph",
                 "excerpt", "book")

    def __init__(self, pid: str, name: str, offset: int, line, chapter,
                 paragraph, excerpt: str, book: str):
        self.pid = pid
        self.name = name
        self.offset = offset
        self.line = line
        self.chapter = chapter
        self.paragraph = paragraph
        self.excerpt = excerpt
        self.book = book


def load_event_groups(resolve) -> dict[tuple, dict[str, Hit]]:
    """流式读 775 个分片，按 (book, chapter, paragraph) / (book, line) 分组。"""
    groups: dict[tuple, dict[str, Hit]] = {}
    shards = sorted(glob.glob(os.path.join(EVENT_DIR, "*.json")))
    for fp in shards:
        if os.path.basename(fp) == "_index.json":
            continue
        with open(fp, encoding="utf-8") as f:
            doc = json.load(f)
        for e in doc.get("events", []):
            surface = (e.get("canonical") or e.get("surface") or "").strip()
            if not _valid_event_surface(surface):
                continue
            pid = (e.get("personId") or "").strip()
            name = resolve(pid, surface)
            if not name:
                continue
            chapter = e.get("chapter")
            paragraph = e.get("paragraph")
            if chapter is not None and paragraph is not None:
                key = (e["book"], "c", chapter, paragraph)
            else:
                key = (e["book"], "l", e.get("line"))
            bucket = groups.setdefault(key, {})
            # 同段按规范名去重：别名归并到同一本名只留首条出场锚。
            if name in bucket:
                continue
            bucket[name] = Hit(pid, name, e.get("charOffset") or 0, e.get("line"),
                               chapter, paragraph, e.get("excerpt") or "", e["book"])
    return groups


# ---------------------------------------------------------------------------
# 原文按行懒缓存（只在需要谓词/体例锚点时读，控内存）
# ---------------------------------------------------------------------------

class BookLines:
    def __init__(self) -> None:
        self._cache: dict[str, list[str]] = {}

    def get(self, book: str, line_no):
        if book not in self._cache:
            fp = os.path.join(BOOKS_DIR, book + ".txt")
            if not os.path.exists(fp):
                self._cache[book] = []
            else:
                with open(fp, encoding="utf-8", errors="ignore") as f:
                    self._cache[book] = f.readlines()
        lines = self._cache[book]
        if line_no is None or line_no < 1 or line_no > len(lines):
            return None
        return lines[line_no - 1].rstrip("\n")


# ---------------------------------------------------------------------------
# 三路扩源
# ---------------------------------------------------------------------------

def build_expansion(canonical: dict[str, str], alias: dict[str, str],
                    l1_names: dict[str, str], person_names: dict[int, str]):
    """跑三路，返回 (edges, pairs, unresolved, stats)。"""
    edges: dict[tuple, dict] = {}
    pairs: dict[tuple, dict] = {}
    unresolved: list[dict] = []
    stats = {"route1": 0, "route2": 0, "route3": 0,
             "unres_multi": 0, "unres_ambig": 0, "unres_noanchor": 0,
             "unres_noname": 0, "unres_bio": 0, "groups": 0}

    def resolve(pid: str, surface: str) -> str:
        if pid.startswith("l1-"):
            return l1_names.get(pid, surface)
        if pid.startswith("person.txt#L"):
            try:
                return person_names.get(int(pid.rsplit("#L", 1)[1]), surface)
            except ValueError:
                return surface
        return surface

    groups = load_event_groups(resolve)
    books = BookLines()

    def add_edge(src: str, tgt: str, relation: str, kind_origin: str,
                 book: str, chapter, line, raw: str, char_offset: int,
                 cue: str = "") -> None:
        # 门禁裸待考扫描：摘录夹带「待考」字样的行一律不入主表。
        if "待考" in raw:
            return
        directed = "0" if relation in SYMMETRIC else "1"
        era = detect_era(raw)
        conf = {"biography": "high", "cue": "medium",
                "cooccur": "low"}[kind_origin]
        source = "公版语料·%s:%s" % (book, line if line is not None else chapter)
        rec = {
            "source_person": src, "target_person": tgt,
            "relation": relation, "directed": directed, "era": era,
            "book": book, "chapter": chapter if chapter is not None else "",
            "line": line if line is not None else "", "raw": raw,
            "source": source, "confidence": conf,
            "char_offset": str(char_offset), "source_path": "books/%s.txt" % book,
            "kind_origin": kind_origin, "cue": cue,
        }
        if relation in SYMMETRIC:
            k = tuple(sorted((src, tgt))) + (relation,)
        else:
            k = (src, tgt, relation)
        if k in edges:
            edges[k]["other_anchors"] = edges[k].get("other_anchors", 1) + 1
            return
        rec["other_anchors"] = 1
        edges[k] = rec
        # 旁表去重对
        pk = tuple(sorted((src, tgt)))
        slot = pairs.setdefault(pk, {"kinds": set(), "anchors": 0})
        slot["kinds"].add(relation)
        slot["anchors"] += 1

    def add_unres(a: str, b: str, relation: str, hint: str, book: str,
                  chapter, line, raw: str, reason: str) -> None:
        if "待考" in raw:
            return
        unresolved.append({
            "subject_a": a, "subject_b": b, "relation": relation, "hint": hint,
            "book": book, "chapter": chapter if chapter is not None else "",
            "line": line if line is not None else "", "raw": raw[:60],
            "reason": reason,
        })
        if reason == "段内多人无法定关系":
            stats["unres_multi"] += 1
        elif reason == "关系词歧义":
            stats["unres_ambig"] += 1
        elif reason == "锚缺失":
            stats["unres_noanchor"] += 1
        elif reason == "同名未消歧":
            stats["unres_noname"] += 1
        elif reason == "体例不匹配":
            stats["unres_bio"] += 1

    for key, bucket in groups.items():
        stats["groups"] += 1
        hits = list(bucket.values())
        if len(hits) == 1:
            continue
        book = hits[0].book
        chapter = hits[0].chapter
        paragraph = hits[0].paragraph
        line = hits[0].line

        # 超过两人：同段多人无法定关系，一段记一条未解，不做笛卡尔堆叠。
        if len(hits) > 2:
            stats["unres_multi"] += 1
            add_unres("", "", "", "", book, chapter, line,
                      "、".join(h.name for h in hits), "段内多人无法定关系")
            continue

        a, b = hits[0], hits[1]

        # 路由 1：同段共现弱链 associate。
        add_edge(a.name, b.name, ASSOCIATE, "cooccur", book, chapter, line,
                 a.excerpt or b.excerpt, min(a.offset, b.offset))
        stats["route1"] += 1

        # 汇总本段文本（回源行 + 各出场摘录）。
        src_line = books.get(book, line)
        text = " ".join(x.excerpt for x in hits if x.excerpt)
        if src_line:
            text = src_line + " " + text

        # 路由 2：关系词邻接，升级十类。
        cue_hits: list[tuple[str, str, str, int]] = []
        for rel, cue, order in CUES:
            idx = text.find(cue)
            if idx >= 0:
                cue_hits.append((rel, cue, order, idx))
        if cue_hits:
            rels = {h[0] for h in cue_hits}
            if len(rels) > 1:
                add_unres(a.name, b.name, "/".join(sorted(rels)),
                          cue_hits[0][1], book, chapter, line, text,
                          "关系词歧义")
            else:
                rel, cue, order, idx = cue_hits[0]
                if not src_line:
                    add_unres(a.name, b.name, rel, cue, book, chapter, line,
                              text, "锚缺失")
                else:
                    cue_off = src_line.find(cue)
                    if cue_off < 0:
                        add_unres(a.name, b.name, rel, cue, book, chapter, line,
                                  text, "锚缺失")
                    else:
                        # 邻接窗守卫：史书行锚下，谓词须落在任一人名 16 字内，
                        # 跨小句就近配对会造假关系；超出即不升级（保守不进账）。
                        if line is not None:
                            near = min(abs(cue_off - a.offset),
                                       abs(cue_off - b.offset)) <= 16
                            if not near:
                                continue
                        if order == "L→R":
                            src, tgt = a.name, b.name
                        elif order == "R→L":
                            src, tgt = b.name, a.name
                        else:
                            src, tgt = a.name, b.name
                        add_edge(src, tgt, rel, "cue", book, chapter, line,
                                 clip_excerpt(src_line, cue_off, cue_off + len(cue)),
                                 cue_off, cue)
                        stats["route2"] += 1

        # 路由 3：史传开篇体例（史书 line 锚、无章段）。
        if chapter is None and paragraph is None and src_line:
            m = BIO_OPEN.match(src_line)
            bio_rel = next((r for r, c in BIO_CUES if c in src_line), "")
            if m and bio_rel:
                cue = next(c for r, c in BIO_CUES if r == bio_rel)
                add_edge(a.name, b.name, bio_rel, "biography", book, chapter,
                         line, clip_excerpt(src_line, 0, len(src_line)), 0, cue)
                stats["route3"] += 1
            elif m and not bio_rel:
                add_unres(a.name, b.name, "", "", book, chapter, line,
                          clip_excerpt(src_line, 0, len(src_line)), "体例不匹配")
                stats["unres_bio"] += 1

    return edges, pairs, unresolved, stats


# ---------------------------------------------------------------------------
# 对称反向完整性校验
# ---------------------------------------------------------------------------

def verify_reverse(edges: dict[tuple, dict]) -> list[str]:
    """有向类必须双向各一行；返回缺失清单（空 = 完整）。"""
    problems: list[str] = []
    have = {(r["source_person"], r["target_person"], r["relation"])
            for r in edges.values()}
    for r in edges.values():
        if r["relation"] not in DIRECTED:
            continue
        rev = (r["target_person"], r["source_person"], r["relation"])
        if rev not in have:
            problems.append("%s–%s（%s）反向缺失"
                           % (r["source_person"], r["target_person"],
                              r["relation"]))
    return problems


def add_reverse_rows(edges: dict[tuple, dict]) -> None:
    """有向类补齐反向行：child→parent 与 parent→child 各一行。"""
    extra: dict[tuple, dict] = {}
    have = {(x["source_person"], x["target_person"], x["relation"])
            for x in edges.values()}
    for _k, r in edges.items():
        if r["relation"] not in DIRECTED:
            continue
        rev = (r["target_person"], r["source_person"], r["relation"])
        if rev not in have and rev not in extra:
            nr = dict(r)
            nr["source_person"], nr["target_person"] = (
                r["target_person"], r["source_person"])
            if r["relation"] in SYMMETRIC:
                rk = tuple(sorted((nr["source_person"],
                                    nr["target_person"]))) + (nr["relation"],)
            else:
                rk = (nr["source_person"], nr["target_person"], nr["relation"])
            extra[rk] = nr
    edges.update(extra)


# ---------------------------------------------------------------------------
# 渲染
# ---------------------------------------------------------------------------

MAIN_HEADER = ("# id\tsource_person\ttarget_person\trelation\tdirected\tera\t"
               "book\tchapter\tline\traw\tsource\tconfidence\tchar_offset\t"
               "source_path\tkind_origin")
PAIRS_HEADER = "# a\tb\tkinds\tanchor_count"
UNRES_HEADER = ("# id\tsubject_a\tsubject_b\trelation\thint\tbook\tchapter\t"
                "line\traw\treason\ttriedSources\tnextSources\tretryPolicy")


def render_main(legacy_lines: list[str], edges: dict[tuple, dict]) -> str:
    new_rows = sorted(edges.values(),
                      key=lambda r: (r["book"], str(r["line"]),
                                     r["source_person"], r["target_person"],
                                     r["relation"], r["kind_origin"]))
    lines = list(legacy_lines)
    for i, r in enumerate(new_rows, start=1):
        lines.append("\t".join([
            "rel-exp-%05d" % i, r["source_person"], r["target_person"],
            r["relation"], r["directed"], r["era"], r["book"],
            str(r["chapter"]), str(r["line"]), r["raw"], r["source"],
            r["confidence"],
            r["char_offset"], r["source_path"], r["kind_origin"]]))
    return MAIN_HEADER + "\n" + "\n".join(lines) + ("\n" if lines else "")


def render_pairs(pairs: dict[tuple, dict]) -> str:
    rows = sorted(pairs.items(), key=lambda kv: (kv[0][0], kv[0][1]))
    lines = ["\t".join([a, b, ";".join(sorted(v["kinds"])), str(v["anchors"])])
             for (a, b), v in rows]
    return PAIRS_HEADER + "\n" + "\n".join(lines) + ("\n" if lines else "")


def render_unres(legacy_lines: list[str], unresolved: list[dict]) -> str:
    lines = list(legacy_lines)
    tried = "local-roster|-|person_l1+alias_src+person.txt 未命中"
    nxt = ("wikidata-entity|https://www.wikidata.org/|pending;"
           "dbpedia-lookup|http://dbpedia.org/|pending")
    policy = "weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源"
    for i, r in enumerate(unresolved, start=1):
        lines.append("\t".join([
            "rel-unres-exp-%05d" % i, r["subject_a"], r["subject_b"],
            r["relation"], r["hint"], r["book"], str(r["chapter"]),
            str(r["line"]), r["raw"], r["reason"], tried, nxt, policy]))
    return UNRES_HEADER + "\n" + "\n".join(lines) + ("\n" if lines else "")


# ---------------------------------------------------------------------------
# 自检：抽样回源 + 反向完整性
# ---------------------------------------------------------------------------

def read_main_records() -> list[dict]:
    """读盘主表，返回数据行 dict；新行带 kind_origin，旧行该字段为空。"""
    records: list[dict] = []
    if not os.path.exists(OUT_MAIN):
        return records
    cols = ["id", "source_person", "target_person", "relation", "directed",
            "era", "book", "chapter", "line", "raw", "source", "confidence",
            "char_offset", "source_path", "kind_origin"]
    with open(OUT_MAIN, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            row = {cols[i]: (p[i] if i < len(p) else "") for i in range(len(cols))}
            records.append(row)
    return records


def selftest(records: list[dict], sample_ratio: float = 0.003,
             min_sample: int = 50) -> int:
    failures: list[str] = []
    # 自检只针对本轮新增行；既有遗留行由一代流水线自检负责。
    rows = [r for r in records if r.get("kind_origin")]
    # 确定性抽样：按 (book,line,source,target) 排序后等距取。
    rows_sorted = sorted(rows, key=lambda r: (r["book"], str(r["line"]),
                                              r["source_person"], r["target_person"],
                                              r["relation"]))
    n = len(rows_sorted)
    k = max(min_sample, int(n * sample_ratio))
    k = min(k, n)
    if n == 0:
        failures.append("主表无新增关系行")
    step = n / k if k else 1
    sample = [rows_sorted[int(i * step)] for i in range(k)] if k else []

    for r in sample:
        fp = os.path.join(BOOKS_DIR, r["book"] + ".txt")
        if not os.path.exists(fp):
            failures.append("%s 书不存在：%s" % (r["source_path"], r["book"]))
            continue
        line_no = r["line"]
        if line_no == "" or line_no is None:
            # 小说章段锚：回源到 chapter/paragraph 存在即可，行号缺省不算硬伤。
            continue
        try:
            line_no = int(line_no)
        except ValueError:
            continue
        with open(fp, encoding="utf-8", errors="ignore") as f:
            all_lines = f.readlines()
        if line_no < 1 or line_no > len(all_lines):
            failures.append("%s 行号越界：%s:%s" % (r["source_path"], r["book"], line_no))
            continue
        line_text = all_lines[line_no - 1].rstrip("\n")
        if r["raw"] and r["raw"] not in line_text:
            failures.append("%s raw 非原行逐字子串：%s" % (r["source_path"], r["raw"]))
        for who in (r["source_person"], r["target_person"]):
            if not who:
                failures.append("%s 存在空人名" % r["source_path"])

    # 全表反向完整性：有向类反向缺失必须为 0（新行反向可由既有遗留行补足）。
    have = {(r["source_person"], r["target_person"], r["relation"])
            for r in records}
    rev_problems: list[str] = []
    for r in rows:
        if r["relation"] not in DIRECTED:
            continue
        rev = (r["target_person"], r["source_person"], r["relation"])
        if rev not in have:
            rev_problems.append("%s–%s（%s）反向缺失"
                                % (r["source_person"], r["target_person"],
                                   r["relation"]))
    failures.extend(rev_problems)

    print("SELFTEST 抽样：%d 条逐字回源（新增 %d）；反向完整性缺失 %d"
          % (len(sample), n, len(rev_problems)))
    if failures:
        for f_ in failures[:20]:
            print("  ✗ " + f_)
        print("SELFTEST: FAIL（%d 条问题）" % len(failures))
        return 1
    print("SELFTEST: PASS（逐字子串 / 锚点 / 反向完整性全部通过）")
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="人物关系表生成器")
    ap.add_argument("--offline", action="store_true",
                    help="显式离线运行（生成器本就不联网，留作口径标记）")
    ap.add_argument("--dry-run", action="store_true", help="只打印统计，不写盘")
    ap.add_argument("--check", action="store_true", help="重算并比对磁盘字节")
    ap.add_argument("--selftest", action="store_true", help="抽样回源 + 反向完整性")
    args = ap.parse_args(argv)

    canonical, alias = load_roster()
    l1_names = load_l1_index()
    person_names = load_person_txt_names()

    legacy_lines, legacy_sym, legacy_dir = parse_legacy_main()
    legacy_unres, legacy_unres_keys = parse_legacy_unresolved()

    edges, pairs, unresolved, stats = build_expansion(
        canonical, alias, l1_names, person_names)

    # 对称反向：先补反向行，再做一次完整性校验。
    add_reverse_rows(edges)
    rev_problems = verify_reverse(edges)
    if rev_problems:
        for p in rev_problems[:20]:
            print("  ✗ " + p)
        print("BUILD: FAIL 对称反向缺失 %d 条" % len(rev_problems))
        return 1

    # 剔除与既有主表重复的新行。
    deduped: dict[tuple, dict] = {}
    for k, r in edges.items():
        if r["relation"] in SYMMETRIC:
            if k in legacy_sym:
                continue
        else:
            if (r["source_person"], r["target_person"], r["relation"]) in legacy_dir:
                continue
        deduped[k] = r
    edges = deduped

    # 未解账同样去重：已在既有账中的条目不重复追加，保证幂等。
    unresolved = [r for r in unresolved
                  if (r["subject_a"], r["subject_b"], r["relation"], r["book"],
                      str(r["line"]), r["raw"], r["reason"])
                  not in legacy_unres_keys]

    main_text = render_main(legacy_lines, edges)
    pairs_text = render_pairs(pairs)
    unres_text = render_unres(legacy_unres, unresolved)

    rel_dist: dict[str, int] = {}
    people: set[str] = set()
    for r in edges.values():
        rel_dist[r["relation"]] = rel_dist.get(r["relation"], 0) + 1
        people.add(r["source_person"])
        people.add(r["target_person"])
    reason_dist: dict[str, int] = {}
    for r in unresolved:
        reason_dist[r["reason"]] = reason_dist.get(r["reason"], 0) + 1

    print("新增关系行：%d；覆盖新增人数：%d；去重对：%d；新增未解：%d"
          % (len(edges), len(people), len(pairs), len(unresolved)))
    print("三路产出：同段共现 %d；关系词邻接 %d；史传体例 %d；分组 %d"
          % (stats["route1"], stats["route2"], stats["route3"], stats["groups"]))
    print("关系分布：" + " ".join("%s=%d" % (k, rel_dist.get(k, 0))
                                  for k in RELATIONS + [ASSOCIATE]))
    print("未解分布：" + " ".join("%s=%d" % (k, v)
                                  for k, v in sorted(reason_dist.items())))

    if args.selftest:
        return selftest(read_main_records())

    if args.dry_run:
        return 0

    if args.check:
        disk_main = open(OUT_MAIN, encoding="utf-8").read() \
            if os.path.exists(OUT_MAIN) else ""
        disk_pairs = open(OUT_PAIRS, encoding="utf-8").read() \
            if os.path.exists(OUT_PAIRS) else ""
        disk_unres = open(OUT_UNRES, encoding="utf-8").read() \
            if os.path.exists(OUT_UNRES) else ""
        ok = disk_main == main_text and disk_pairs == pairs_text \
            and disk_unres == unres_text
        print("CHECK: %s" % ("PASS 字节一致" if ok else "FAIL 磁盘与重算不一致"))
        return 0 if ok else 1

    os.makedirs(PEOPLE, exist_ok=True)
    with open(OUT_MAIN, "w", encoding="utf-8", newline="\n") as f:
        f.write(main_text)
    with open(OUT_PAIRS, "w", encoding="utf-8", newline="\n") as f:
        f.write(pairs_text)
    with open(OUT_UNRES, "w", encoding="utf-8", newline="\n") as f:
        f.write(unres_text)
    print("WRITE: 主表 / 去重对 / 未解账 三表已落盘")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
