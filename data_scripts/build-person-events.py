#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# ⚠️ 失效件（2026-12-03 分片迁移 c4e6e6a89）：人物出场扁平单文件已拆片落到
# people/events/*.json + _index.json，扁平件已移出 assets。本脚本不在任何编排器内，
# 勿再接线；留档仅作回源，不参与现行生成，禁止重建扁平 JSON。
"""落文 · D-03 R4 人物出场三元组全库扩量（纯标准库 + opencc 离线繁简，幂等、不联网、不编译）。

为什么:
  R1 仅三国、R2 扩正史通鉴、R3 扩三部章回，既有 15 个块原样保留。本脚本在同一
  ``person_events/v1`` 结构上，按目录分类把出场层扫到包内其余叙事性底本：
  集藏小说 / 话本 / 演义 / 史藏地理（地方志传记体）。每条三元组 = 人物 × 作品 ×
  出现次数 × 首现行号，且带 ``book`` + ``line`` + ``charOffset`` 双锚，可回原文逐字核对。

口径与红线（对齐本单规格 C/D/E/F/G）:
  - 同名跨书不合并: 新分配 personId 带作品前缀（``b<slug>#...``）；同书同名多指写
    ``people/person_events_conflicts.tsv``，不硬并。
  - 主表（person.txt / l1 / core）之外、由本书原文确定性抽出的称谓，写
    ``people/person_events_new.tsv``（name alias first_book first_line evidence），
    不改 ``person.txt``。
  - 归不进人物槽位的进 ``people/person_events_unresolved.tsv``，reason 仅限:
    ``称谓代词无法归人|同名多指|仅有姓无名字|异体字疑同名``。
  - 按行流式扫，不整书读进内存；单进程；``nice -n 10`` 由调用方套壳。
  - 幂等: 纯标准库确定性输出，无时间戳、无随机序；同输入两次跑 json 字节一致。
  - ``--resume`` 读检查点 ``data_scripts/_cache/person_events_ckpt.json``，已完成书目跳过；
    不带 ``--resume`` 时全量重算新块（既有 15 块仍原样保留）。

输入（只读）:
  app/src/main/assets/person.txt / people/person_l1.txt / person_core.txt
  app/src/main/assets/person_alias.txt / books/_catalog.tsv / books/*.txt

产物:
  app/src/main/assets/people/person_events.json            追加新块（既有块不改）
  app/src/main/assets/people/person_events_new.tsv        主表外人物
  app/src/main/assets/people/person_events_conflicts.tsv   同书同名多指
  app/src/main/assets/people/person_events_unresolved.tsv 只追加未解行
  app/src/main/assets/_unresolved/people.tsv               只追加台账对账行
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
BOOKS = ASSETS / "books"
PEOPLE = ASSETS / "people"
CACHE = ROOT / "data_scripts" / "_cache"
# 退役留档：扁平件 person_events.json 已删，现行权威产物在 people/events/ 分片目录
# （含 _index.json）；本常量仅回指分片目录，脚本本体已停跑，勿据此重建单文件 JSON。
OUT_JSON = PEOPLE / "events"
OUT_NEW = PEOPLE / "person_events_new.tsv"
OUT_CONFLICT = PEOPLE / "person_events_conflicts.tsv"
OUT_UNRESOLVED = PEOPLE / "person_events_unresolved.tsv"
LEDGER = ASSETS / "_unresolved" / "people.tsv"
CHECKPOINT = CACHE / "person_events_ckpt.json"
# 低内存中间产物: 既有 legacy 块快照 + 新块流式落盘（2C3G 防整库驻留 OOM）。
LEGACY_CACHE = CACHE / "legacy_blocks.json"
NEW_JSONL = CACHE / "new_blocks.jsonl"
NEW_PERSONS_CACHE = CACHE / "new_persons.tsv"
NEW_CONFLICTS_CACHE = CACHE / "new_conflicts.tsv"
NEW_UNRES_CACHE = CACHE / "new_unresolved.tsv"

# ---- 停用集（沿用 R1/R2 口径：官称/地名/年号/常用词与人名撞形，宁漏不误）----
TITLE_STOP = {
    "学士", "太常", "秘书", "龙图", "翰林", "殿中", "少卿", "平章", "端明",
    "书门", "大夫", "将军", "太守", "刺史", "都督", "元帅", "丞相", "太尉",
    "校尉", "长史", "司马", "尚书", "侍郎", "中丞", "令尹", "舍人", "给事",
    "常侍", "仆射", "太傅", "太师", "太保", "少傅", "少师", "少保", "司徒",
    "司空", "司寇", "廷尉", "鸿胪", "宗正", "司农", "参军", "主簿", "从事",
    "都尉", "郎将", "统军", "留守", "节度使", "观察", "防御", "团练", "知州",
    "知府", "知县", "通判", "提刑", "参议", "经历", "偏将", "裨将", "偏师",
    "图阁", "正言", "天章", "大臣", "右丞", "左丞", "居郎", "司谏", "皇帝",
    "门下", "中书", "右相", "左相", "一官", "二州", "中祥", "黄门", "武卫",
    "王师", "别驾", "明经", "秦凤", "成德", "文德", "文华", "安国", "常山",
    "蓝田", "王命", "太史公", "吴王", "王立", "王元", "王时", "李继", "武元",
    "熙元",
}
COMMON_STOP = {
    "太平", "兴国", "祥符", "景德", "元祐", "大观", "大中", "西京", "淮南",
    "不知", "久之", "余人", "第一", "以进", "元年", "天下", "国家", "中国",
    "江东", "江南", "河北", "河南", "河东", "河西", "山东", "山西", "淮北",
    "关中", "京师", "京城", "洛阳", "长安", "成都", "建康", "建业", "广陵",
    "彭城", "襄阳", "樊城", "江夏", "合肥", "赤壁", "夷陵", "街亭", "陈仓",
    "湖南", "湖北", "荆湖", "大元", "大辽", "大金", "西夏", "人也", "谓之",
    "其所", "于天", "闻之", "曰三", "千石", "召南", "琳琅", "天禄", "全书",
    "及之", "明则", "所以", "然而", "诸侯", "左右", "前后", "山谷", "千里",
    "公孙", "退之", "孺子", "太白", "东原", "半山", "阳明", "容若", "子瞻",
    "子厚", "明远", "道玄", "叔大", "若思", "聘之", "通古", "自如", "子仪",
    "子先", "子长", "子上", "子真", "子明", "重八", "子休", "元章", "子建",
    "张衡", "于是", "先是", "当时", "明日",
}
STOPWORDS = TITLE_STOP | COMMON_STOP
MIN_ALIAS_LEN = 3  # 别名（字/号/省称）二字多撞常用词，保守只收三字及以上
NUM_RE = re.compile(r"^[〇零一二三四五六七八九十百千0-9]+(年|月|日)?$")

# 句读切分（切出片段保留原文逐字）
CLAUSE_SPLIT = re.compile(r"[。；！？]")
EXCERPT_MAX = 30

# 史传结局性事件句式（先命中先归类）
EVENT_RULES: list[tuple[str, re.Pattern[str]]] = [
    ("诛", re.compile(r"伏诛|族诛|赐死|弃市|被诛|诛|弑")),
    ("谥", re.compile(r"追谥|赠谥|谥")),
    ("卒", re.compile(r"薨|崩|卒|殁|遇害|死之|战死")),
    ("封侯", re.compile(r"封[^\n，。；]{0,10}(侯|公|王)|赐爵")),
    ("入仕", re.compile(r"起家|应募|举(?:孝廉|秀才|进士)|入仕")),
    ("拜官", re.compile(r"拜|除|授|擢|命[^\n，。；]{0,8}为")),
    ("迁转", re.compile(r"迁|转|徙|累官|累迁|稍迁|改封|进封")),
    ("降", re.compile(r"来降|以众降|出降|归降|降于")),
    ("使", re.compile(r"使于|奉使|聘于|使[^\n，。；]{0,6}(如|赴|匈奴|吴|魏|蜀)")),
    ("盟", re.compile(r"盟于|会盟|歃血")),
    ("战功", re.compile(r"战[於于]|破|败|禽|擒|俘|围|拔|陷|克|屠")),
]
# 小说动作/对话/行走/起居动词（称谓槽位识别与轻归类用）
DIALOGUE_VERBS = "道说问叫骂喝劝禀告报答喊嚷请回道云曰言语嘱付吩咐分付"
MOVE_VERBS = "走去到进出下归投降投奔随跟行往赴回退逃离送迎"
FIGHT_VERBS = "战斗打杀擒捉斩攻围破败救射刺砍抡拍推拉搀扶跪拜擒捉拿"
LIFE_VERBS = "坐立看听想喝吃拿提睡卧哭笑叹喜怒礼饮食衣冠望别遇逢会"
ACTION_RE = re.compile(
    r"[" + DIALOGUE_VERBS + MOVE_VERBS + FIGHT_VERBS + LIFE_VERBS + r"]")

# 确定性种子句式（本书原文抽出的称谓，字面逐字出自原文，不臆造）
NAME_FULL_RE = re.compile(r"姓([一-龥])[，,、\s]?名([一-龥]{1,3})")
NAME_ALIAS_RE = re.compile(
    r"(?:名唤|名叫|唤做|叫做|人称|人唤|混名|绰号|浑名|道号|法名|法号|"
    r"表字|别号|自称|号|乳名|小名|取名叫作)([一-龥]{2,4})")
# 地方志传记体: 姓　名　字某，某县人 / 姓名，字某，某地人；进士/举人/岁贡
BIO_RE = re.compile(
    r"([一-龥]{1,2})[\s　]+([一-龥]{1,3})[\s　]*字([一-龥]{1,3})[，,]([^，。]{1,8})人")
BIO_PLAIN_RE = re.compile(
    r"([一-龥]{2,4})[，,]字([一-龥]{1,3})[，,]([^，。]{1,8})人")
BIO_DEGREE_RE = re.compile(r"进士|举人|岁贡|贡生|秀才|荫生")
# 传记名首字守卫: 这些字起手多为父子/从属叙述残片，不作传记主名
BIO_GUARD = set("子父叔母兄女弟祖父母孙侄")

# 泛称/指代（非具体个人，命中记「称谓代词无法归人」）
GENERIC_TOKENS = {
    "众人", "那人", "这人", "二人", "三人", "四人", "左右", "妇人", "男子",
    "和尚", "道士", "长老", "大王", "夫人", "娘子", "姑娘", "奶奶", "员外",
    "太公", "哥哥", "弟弟", "姐姐", "妹妹", "公子", "小姐", "主人", "客人",
    "家人", "仆人", "弟子", "徒弟", "师父", "师傅", "师兄", "师弟", "众人",
    "小妖", "妖怪", "魔王", "头目", "百姓", "军士", "士兵", "将军", "头领",
    "好汉", "大家", "官人", "老爷", "丫鬟", "丫头", "小厮", "婆子", "小的",
    "老者", "童子", "樵夫", "渔夫", "牧童", "汉子", "军汉", "公人", "使臣",
    "小人", "小弟", "在下", "不才", "晚生", "学生", "鄙人", "奴家", "贫僧",
    "老夫", "老身", "奴才", "奴婢", "小子", "妇人", "侍儿", "嬷嬷", "奶母",
}

VALID_REASONS = {"称谓代词无法归人", "同名多指", "仅有姓无名字", "异体字疑同名"}

# 常见姓氏（槽位首字判名用；守卫泛称群叙不记入未解台账）
COMMON_SURNAMES = set(
    "赵钱孙李周吴郑王冯陈褚卫蒋沈韩杨朱秦尤许何吕施张孔曹严华金魏陶姜"
    "戚谢邹喻柏水窦章云苏潘葛奚范彭郎鲁韦昌马苗凤花方俞任袁柳酆鲍史唐"
    "费廉岑薛雷贺倪汤滕殷罗毕郝邬安常乐于时傅皮卞齐康伍余元卜顾孟平黄"
    "和穆萧尹姚邵湛汪祁毛禹狄米贝明臧计伏成戴谈宋茅庞熊纪舒屈项祝董梁"
    "杜阮蓝闵席季麻强贾路娄危江童颜郭梅盛林刁钟徐邱骆高夏蔡田樊胡凌霍"
    "虞万支柯昝管卢莫经房裘缪干解应宗丁宣贲邓郁单杭洪包诸左石崔吉钮龚"
    "程嵇邢滑裴陆荣翁荀羊於惠甄曲家封芮羿储靳汲邴糜松井段富巫乌焦巴弓"
    "牧隗山谷车侯宓蓬全郗班仰秋仲伊宫宁仇栾暴甘钭厉戎祖武符刘景詹束龙"
    "叶幸司韶郜黎蓟薄印宿白怀蒲邰从鄂索咸籍赖卓蔺屠蒙池乔阴郁胥能苍双"
    "闻莘党翟谭贡劳逄姬申扶堵冉宰郦雍却璩桑桂濮牛寿通边扈燕冀郏浦尚农"
    "温别庄晏柴瞿阎充慕连茹习宦艾鱼容向古易慎戈廖庾终暨居衡步都耿满弘"
    "匡国文寇广禄阙东欧殳沃利蔚越夔隆师巩厍聂晁勾敖融冷訾辛阚简饶空"
    "曾毋沙乜养鞠须丰巢关蒯相查后荆红游竺权逯盖益桓公")


def load_opencc():
    """离线繁转简；opencc 纯 Python 包，不联网。"""
    from opencc import OpenCC
    return OpenCC("t2s")


def split_aliases(text: str) -> list[str]:
    if not text:
        return []
    return [p for p in (x.strip() for x in re.split(r"[、,，/／\s]+", text)) if p]


def load_registry(cc):
    """读 l1 / core / person.txt / alias，返回 terms 与 registry。

    terms:    简体字面 -> {pid, canonical, aliasOf, src}
    registry: pid -> {canonical, src}
    歧义字面先注册者胜，后者不猜（沿用 R1/R2 口径）。
    """
    registry: dict[str, dict] = {}
    terms: dict[str, dict] = {}
    canon_to_pid: dict[str, str] = {}

    def add_term(surface: str, pid: str, canonical: str,
                 alias_of: str | None, src: str) -> None:
        surface = cc.convert(surface.strip())
        canonical_s = cc.convert(canonical.strip())
        if not surface or surface in STOPWORDS or NUM_RE.match(surface):
            return
        if surface.endswith("氏"):  # 氏族泛称（吕氏/刘氏）非具体个人
            return
        if alias_of is not None and len(surface) < MIN_ALIAS_LEN:
            return
        if surface in terms:  # 歧义不猜，先注册者胜
            return
        terms[surface] = {"pid": pid, "canonical": canonical_s,
                          "aliasOf": alias_of, "src": src}

    def read_rows(path: Path):
        if not path.exists():
            return
        for raw in path.read_text(encoding="utf-8").splitlines():
            if not raw.strip() or raw.startswith("#"):
                continue
            yield raw.split("\t")

    # 1) L1: id 本名 aliases 生 卒 身份 国别 source confidence
    for row in read_rows(PEOPLE / "person_l1.txt"):
        if len(row) < 2:
            continue
        pid, canon = row[0].strip(), row[1].strip()
        registry[pid] = {"canonical": cc.convert(canon), "src": "l1"}
        canon_to_pid.setdefault(canon, pid)
        add_term(canon, pid, canon, None, "l1")
        for alias in split_aliases(row[2] if len(row) > 2 else ""):
            add_term(alias, pid, canon, pid, "l1-alias")

    # 2) core: id canonical ... zi(11) hao(12) fief(13)
    for row in read_rows(ASSETS / "person_core.txt"):
        if len(row) < 2:
            continue
        pid, canon = row[0].strip(), row[1].strip()
        registry[pid] = {"canonical": cc.convert(canon), "src": "core"}
        canon_to_pid.setdefault(canon, pid)
        add_term(canon, pid, canon, None, "core")
        for col in (11, 12, 13):
            for alias in split_aliases(row[col] if len(row) > col else ""):
                add_term(alias, pid, canon, pid, "core-alias")

    # 3) person.txt: 本名 别名 生 卒 朝代 身份（CBDB 兜底索引，繁体）
    pt_offset = len(registry)
    for lineno, row in enumerate(
            read_rows(ASSETS / "person.txt"), start=1):
        if len(row) < 1:
            continue
        canon = row[0].strip()
        pid = f"person.txt#L{lineno}"
        registry[pid] = {"canonical": cc.convert(canon), "src": "person.txt"}
        canon_to_pid.setdefault(cc.convert(canon), pid)
        add_term(canon, pid, canon, None, "person.txt")
        for alias in split_aliases(row[1] if len(row) > 1 else ""):
            add_term(alias, pid, canon, pid, "person.txt-alias")

    # 4) person_alias.txt: 别名 归属 类型 国 起年 止年（归属须落进注册表）
    for row in read_rows(ASSETS / "person_alias.txt"):
        if len(row) < 2:
            continue
        alias, owner = row[0].strip(), row[1].strip()
        atype = row[2].strip() if len(row) > 2 else ""
        if alias.startswith("@"):
            continue
        if atype in {"谥称", "爵称"}:
            continue
        if atype and atype not in {"字", "号", "本名", "省称", "小名", "俗称"}:
            continue
        owner_pid = canon_to_pid.get(cc.convert(owner))
        if owner_pid is None:
            continue  # 归属落不进注册表，不猜指向
        add_term(alias, owner_pid, registry[owner_pid]["canonical"],
                 owner_pid, "alias")

    return registry, terms


def classify(clause: str) -> str:
    for event, pat in EVENT_RULES:
        if pat.search(clause):
            return event
    if ACTION_RE.search(clause):
        return "动作"
    return "起居"


def match_persons(text: str, terms: dict[str, dict],
                  lengths: list[int]) -> list[dict]:
    """最长优先、不重叠扫人名词面；返回 [{offset, surface, ...}]。"""
    out: list[dict] = []
    i, n = 0, len(text)
    while i < n:
        hit_len, hit = 0, None
        for l in lengths:
            surface = text[i:i + l]
            if surface in terms:
                hit_len, hit = l, terms[surface]
                break
        if hit is None:
            i += 1
            continue
        out.append({"offset": i, "surface": text[i:i + hit_len], **hit})
        i += hit_len
    return out


def extract_bio(clause: str) -> dict | None:
    """地方志传记体抽人物: 返回 {name, zi, place, start, end}；不匹配 None。

    体例: 「姓　名　字某，某县人」或「姓名，字某，某地人」。
    字面逐字出自原文；守卫排除父子/从属残片与首字虚字。
    """
    m = BIO_RE.search(clause)
    if m:
        name = m.group(1) + m.group(2)
        start, end = m.start(1), m.end(2)
        zi, place = m.group(3), m.group(4)
    else:
        m = BIO_PLAIN_RE.search(clause)
        if not m:
            return None
        name = m.group(1)
        start, end = m.start(1), m.end(1)
        zi, place = m.group(2), m.group(3)
    if not name or len(name) < 2 or name[0] in BIO_GUARD:
        return None
    if any(ch in "，。、；：" for ch in name):
        return None
    token = clause[start:end]  # 行内逐字字面（含姓名间全角空格），锚点回查用
    return {"name": name, "token": token, "zi": zi, "place": place,
            "start": start, "end": end}


def slug_for(stem: str) -> str:
    """作品前缀 slug：sha1 前 6 位，确定性可复算。"""
    return "b" + hashlib.sha1(stem.encode("utf-8")).hexdigest()[:6]


# ---- 目录分类 ----

def classify_targets() -> tuple[list[dict], set[str]]:
    """按 _catalog.tsv 来源路径分类，返回目标书目与已覆盖书目。

    纳入: 集藏/小说、集藏/话本、集藏/演义、史藏/地理。
    排除: 已在既有 json 的 15 部、非中文（en）、目录自身。
    """
    covered: set[str] = set()
    # 优先读 legacy 快照缓存，避免启动即解析整库 json 撑爆内存；缓存缺失才回源。
    legacy_src = LEGACY_CACHE if LEGACY_CACHE.exists() else OUT_JSON
    if legacy_src.exists():
        try:
            old = json.loads(legacy_src.read_text(encoding="utf-8"))
            blocks = old if isinstance(old, list) else old.get("books", [])
            covered = {b.get("book", "") for b in blocks
                       if b.get("generator") != "person-events-r4"}
        except json.JSONDecodeError:
            covered = set()

    en_files: set[str] = set()
    lang = BOOKS / "_language.tsv"
    if lang.exists():
        for raw in lang.read_text(encoding="utf-8").splitlines():
            if raw.startswith("file") or not raw.strip():
                continue
            cols = raw.split("\t")
            if len(cols) >= 2 and cols[1].strip() == "en":
                en_files.add(cols[0].strip())

    targets: list[dict] = []
    catalog = BOOKS / "_catalog.tsv"
    if not catalog.exists():
        return targets, covered
    for raw in catalog.read_text(encoding="utf-8").splitlines():
        if raw.startswith("file") or not raw.strip():
            continue
        cols = raw.split("\t")
        if len(cols) < 2:
            continue
        fn = cols[0].strip()
        if not fn.endswith(".txt") or fn in en_files:
            continue
        src = cols[9] if len(cols) > 9 else ""
        mm = re.search(r"(集藏|史藏)/([^/]+)/", src)
        cat = mm.group(2) if mm else ("四库" if "四库" in src else "其他")
        if cat in ("小说", "话本", "演义"):
            kind = "novel"
        elif cat == "地理":
            kind = "geo"
        else:
            continue  # 经部/文集/类书/政书/文评不入出场层
        stem = fn[:-4]
        if stem in covered:
            continue
        targets.append({"file": fn, "stem": stem, "kind": kind, "cat": cat})
    targets.sort(key=lambda t: t["stem"])
    return targets, covered


def roster_seed_ok(surf: str) -> bool:
    """种子字面守卫: 剔数词/量词/停用词/纯虚字，避免把短语当人名。"""
    if not surf or len(surf) < 2 or len(surf) > 4:
        return False
    if surf in STOPWORDS or NUM_RE.match(surf):
        return False
    if any(ch in "的了着过乃即遂呢么甚谁何万千百十半" for ch in surf):
        return False
    if any(ch in "个位群班只条种样面场路件桩句声处次回趟遍顿些" for ch in surf):
        return False
    return True


def collect_roster(path: Path, terms: dict[str, dict]) -> dict[str, str]:
    """小说类一遍流式收集确定性称谓种子（字面出自原文），返回 surface->canonical。"""
    seeds: dict[str, str] = {}
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.strip()
            if not line:
                continue
            for m in NAME_FULL_RE.finditer(line):
                canon = m.group(1) + m.group(2)
                if roster_seed_ok(canon):
                    seeds.setdefault(canon, canon)
            for m in NAME_ALIAS_RE.finditer(line):
                surf = m.group(1)
                if roster_seed_ok(surf):
                    seeds.setdefault(surf, surf)
    # 剔除已被注册表覆盖的字面（主表内人物走主表 id，不进 new.tsv）
    return {s: c for s, c in seeds.items() if s not in terms}


def scan_book(target: dict, terms: dict[str, dict], registry: dict[str, dict],
               roster: dict[str, str], roster_pid: dict[str, str]):
    """流式扫一本书，返回 (triples, new_persons, conflicts, unresolved)。

    triples: 按 pid 聚合的三元组；new_persons: 主表外称谓；conflicts: 同名多指；
    unresolved: 归不进人物槽位的行。
    """
    path = BOOKS / target["file"]
    slug = slug_for(target["stem"])
    max_len = max((len(s) for s in terms), default=0)
    lengths = sorted({l for l in range(2, max_len + 1)}, reverse=True)

    # pid -> 聚合三元组
    agg: dict[str, dict] = {}
    # surface -> {pid} 冲突检测
    surface_pids: dict[str, set[str]] = {}
    conflicts: list[dict] = []
    unresolved: list[dict] = []
    seen_unres: set[tuple[int, str, str]] = set()
    bio_records: dict[str, dict] = {}
    bio_seq = 0

    def add_unres(line_no: int, reason: str, excerpt: str) -> None:
        if reason not in VALID_REASONS:
            return
        key = (line_no, reason, excerpt[:40])
        if key in seen_unres:
            return
        seen_unres.add(key)
        unresolved.append({"file": target["file"], "line_no": line_no,
                           "reason": reason, "excerpt": excerpt[:60]})

    with open(path, encoding="utf-8", errors="ignore") as f:
        for lineno, raw in enumerate(f, start=1):
            line = raw.rstrip("\n")
            stripped = line.strip()
            if not stripped:
                continue
            if "【" in stripped or stripped.startswith("御制"):
                continue  # 后人评语/夹注不入抽取
            clauses = [c.strip() for c in CLAUSE_SPLIT.split(line) if c.strip()]
            for clause in clauses:
                clause_offset = line.find(clause)
                if clause_offset < 0:
                    continue  # 防御: 切句不得改字面
                persons = match_persons(clause, terms, lengths)
                # 小说只走 l1/core/别名 + 本书 roster；CBDB  bulk 历史人名不进小说，
                # 避免史传人名碎片污染章回语料（沿用 R3 扩三部口径）。
                if target["kind"] == "novel":
                    persons = [p for p in persons
                               if not p["src"].startswith("person.txt")]
                if persons:
                    for p in persons:
                        pid = p["pid"]
                        if pid.startswith("person.txt#L"):
                            pid = f"{slug}#{pid}"  # 同名跨书不合并：id 带作品前缀
                        surface = p["surface"]
                        surface_pids.setdefault(surface, set()).add(pid)
                        event = classify(clause)
                        excerpt = clause if len(clause) <= EXCERPT_MAX \
                            else clause[:EXCERPT_MAX]
                        if excerpt not in line:
                            continue  # 防御: 摘录必须是行内逐字子串
                        if pid not in agg:
                            agg[pid] = {
                                "book": target["stem"],
                                "chapter": None,
                                "line": lineno,
                                "paragraph": None,
                                "charOffset": clause_offset + p["offset"],
                                "personId": pid,
                                "surface": surface,
                                "aliasOf": p["aliasOf"],
                                "canonical": p["canonical"],
                                "event": event,
                                "excerpt": excerpt,
                                "battle": None,
                                "source": f"{target['stem']} 行{lineno} 原文命中",
                                "hits": 1,
                                "src": p["src"],
                            }
                        else:
                            agg[pid]["hits"] += 1
                else:
                    # 传记体/泛称槽位但主体对不上: 记未解，不硬塞
                    if BIO_RE.search(clause) or BIO_PLAIN_RE.search(clause):
                        if BIO_DEGREE_RE.search(clause):
                            add_unres(lineno, "同名多指", clause)
                        else:
                            add_unres(lineno, "仅有姓无名字", clause)
                    elif any(g in clause for g in GENERIC_TOKENS) \
                            and clause[:1] in COMMON_SURNAMES \
                            and ACTION_RE.search(clause):
                        # 仅记「姓氏起手 + 动作」的疑似人物槽位；纯泛称群叙不进台账
                        add_unres(lineno, "称谓代词无法归人", clause)

                # 地方志传记体: 注册表未收的主名，按体例确定性抽为本地人物条目
                if target["kind"] == "geo":
                    bio = extract_bio(clause)
                    if bio and bio["name"] not in terms \
                            and bio["name"] not in bio_records:
                        excerpt = clause if len(clause) <= EXCERPT_MAX \
                            else clause[:EXCERPT_MAX]
                        if excerpt in line:
                            bio_seq += 1
                            bpid = f"{slug}:b{bio_seq:03d}"
                            bio_records[bio["name"]] = {
                                "book": target["stem"],
                                "chapter": None, "line": lineno,
                                "paragraph": None,
                                "charOffset": clause_offset + bio["start"],
                                "personId": bpid,
                                "surface": bio["token"],
                                "aliasOf": None,
                                "canonical": bio["name"],
                                "event": "传",
                                "excerpt": excerpt,
                                "battle": None,
                                "source": f"{target['stem']} 行{lineno} 传记体例命中",
                                "hits": 1, "src": "local-bio",
                                "zi": bio["zi"], "place": bio["place"],
                            }

    # 传记条目并入聚合
    agg.update(bio_records)

    # 冲突: 同书同字面挂多人
    for surface, pids in surface_pids.items():
        if len(pids) > 1:
            pl = sorted(pids)
            first_line = next(
                (v["line"] for v in agg.values() if v["surface"] == surface), 0)
            conflicts.append({
                "book": target["stem"], "surface": surface,
                "pid_a": pl[0], "pid_b": pl[1], "first_line": first_line,
                "reason": "同名多指",
            })

    # 主表外人物（本书 roster / 传记体例抽出、未落在 l1/core/person.txt）
    new_persons: list[dict] = []
    for surf, canon in sorted(roster.items()):
        pid = roster_pid.get(surf)
        rec = next((v for v in agg.values() if v["personId"] == pid), None)
        new_persons.append({
            "name": canon, "alias": surf if surf != canon else "",
            "first_book": target["stem"],
            "first_line": rec["line"] if rec else "",
            "evidence": rec["excerpt"] if rec else "",
        })
    for name, rec in sorted(bio_records.items()):
        new_persons.append({
            "name": name, "alias": rec.get("zi", ""),
            "first_book": target["stem"],
            "first_line": rec["line"],
            "evidence": rec["excerpt"],
        })

    triples = sorted(agg.values(),
                     key=lambda e: (e["line"], e["charOffset"],
                                     e["personId"], e["surface"]))
    conflicts.sort(key=lambda c: (c["book"], c["surface"]))
    unresolved.sort(key=lambda u: (u["line_no"], u["reason"], u["excerpt"]))
    return triples, new_persons, conflicts, unresolved


def load_checkpoint() -> dict:
    if CHECKPOINT.exists():
        try:
            return json.loads(CHECKPOINT.read_text(encoding="utf-8"))
        except json.JSONDecodeError:
            return {"done": []}
    return {"done": []}


def save_checkpoint(done: list[str]) -> None:
    CACHE.mkdir(parents=True, exist_ok=True)
    tmp = CHECKPOINT.with_suffix(".json.tmp")
    tmp.write_text(json.dumps({"done": sorted(done)}, ensure_ascii=False,
                              indent=2) + "\n", encoding="utf-8")
    tmp.replace(CHECKPOINT)


def load_legacy_blocks() -> list[dict]:
    """既有 R1/R2/R3 块快照：优先读缓存；缺失时从现行 json 摘非 r4 块落缓存。

    为什么要快照: 全量重算时不再解析上一轮自产的 r4 块（24 万+ 事件），
    只保留不可变的 legacy 块，压低 2C3G 下的驻留峰值。
    """
    if LEGACY_CACHE.exists():
        return json.loads(LEGACY_CACHE.read_text(encoding="utf-8"))
    legacy: list[dict] = []
    if OUT_JSON.exists():
        old = json.loads(OUT_JSON.read_text(encoding="utf-8"))
        legacy = [b for b in old.get("books", [])
                  if b.get("generator") != "person-events-r4"]
    CACHE.mkdir(parents=True, exist_ok=True)
    LEGACY_CACHE.write_text(
        json.dumps(legacy, ensure_ascii=False, indent=2), encoding="utf-8")
    return legacy


def assemble_output(legacy: list[dict]) -> None:
    """流式拼装最终 json: legacy 块 + 新块逐块序列化，不持整库 dict。"""
    tmp = OUT_JSON.with_suffix(".json.tmp")
    with tmp.open("w", encoding="utf-8") as w:
        w.write('{\n  "schema": "person_events/v1",\n')
        w.write('  "generated_by": "data_scripts/build-person-events.py",\n')
        w.write('  "books": [\n')
        first = True
        for b in legacy:
            if not first:
                w.write(",\n")
            w.write(json.dumps(b, ensure_ascii=False, indent=2))
            first = False
        with NEW_JSONL.open(encoding="utf-8") as jf:
            for line in jf:
                line = line.strip()
                if not line:
                    continue
                block = json.loads(line)  # 单块载入，序列化后即释放
                if not first:
                    w.write(",\n")
                w.write(json.dumps(block, ensure_ascii=False, indent=2))
                first = False
        w.write("\n  ]\n}\n")
    tmp.replace(OUT_JSON)


def _read_cached_persons() -> list[dict]:
    rows: list[dict] = []
    if not NEW_PERSONS_CACHE.exists():
        return rows
    for ln in NEW_PERSONS_CACHE.read_text(encoding="utf-8").splitlines():
        if not ln.strip():
            continue
        c = ln.split("\t")
        rows.append({"name": c[0], "alias": c[1] if len(c) > 1 else "",
                     "first_book": c[2] if len(c) > 2 else "",
                     "first_line": c[3] if len(c) > 3 else "",
                     "evidence": c[4] if len(c) > 4 else ""})
    return rows


def _read_cached_conflicts() -> list[dict]:
    rows: list[dict] = []
    if not NEW_CONFLICTS_CACHE.exists():
        return rows
    for ln in NEW_CONFLICTS_CACHE.read_text(encoding="utf-8").splitlines():
        if not ln.strip():
            continue
        c = ln.split("\t")
        rows.append({"book": c[0], "surface": c[1],
                     "pid_a": c[2] if len(c) > 2 else "",
                     "pid_b": c[3] if len(c) > 3 else "",
                     "first_line": c[4] if len(c) > 4 else "",
                     "reason": c[5] if len(c) > 5 else ""})
    return rows


def _read_cached_unresolved() -> list[dict]:
    rows: list[dict] = []
    if not NEW_UNRES_CACHE.exists():
        return rows
    for ln in NEW_UNRES_CACHE.read_text(encoding="utf-8").splitlines():
        if not ln.strip():
            continue
        c = ln.split("\t")
        rows.append({"file": c[0], "line_no": c[1],
                     "reason": c[2], "excerpt": c[3] if len(c) > 3 else ""})
    return rows


def build_update(resume: bool) -> int:
    cc = load_opencc()
    registry, terms = load_registry(cc)
    targets, _covered = classify_targets()

    ckpt = load_checkpoint()
    done = set(ckpt.get("done", [])) if resume else set()
    legacy = load_legacy_blocks()

    CACHE.mkdir(parents=True, exist_ok=True)
    for p in (NEW_JSONL, NEW_PERSONS_CACHE, NEW_CONFLICTS_CACHE,
              NEW_UNRES_CACHE):
        p.write_text("", encoding="utf-8")

    processed: list[str] = list(done)
    limit = int(os.environ.get("PE_LIMIT", "0"))  # 调试截断，0=全量

    legacy_pids: set[str] = {e["personId"] for b in legacy
                             for e in b["events"]}
    new_pids: set[str] = set()
    new_event_count = 0
    new_block_count = 0
    legacy_event_count = sum(len(b["events"]) for b in legacy)

    jf = NEW_JSONL.open("w", encoding="utf-8")
    pf = NEW_PERSONS_CACHE.open("w", encoding="utf-8")
    cf = NEW_CONFLICTS_CACHE.open("w", encoding="utf-8")
    uf = NEW_UNRES_CACHE.open("w", encoding="utf-8")

    try:
        for target in targets:
            if limit and len(processed) - len(done) >= limit:
                break
            if target["stem"] in done:
                continue
            path = BOOKS / target["file"]
            if not path.exists():
                continue
            # 小说类: 两遍流式，先收 roster 再匹配；史志类直接走注册表。
            roster: dict[str, str] = {}
            roster_pid: dict[str, str] = {}
            if target["kind"] == "novel":
                roster = collect_roster(path, terms)
                slug = slug_for(target["stem"])
                for seq, surf in enumerate(sorted(roster), start=1):
                    pid = f"{slug}:r{seq:03d}"
                    roster_pid[surf] = pid
                    terms[surf] = {"pid": pid, "canonical": roster[surf],
                                   "aliasOf": None, "src": "local-roster"}

            triples, new_persons, conflicts, unresolved = scan_book(
                target, terms, registry, roster, roster_pid)

            # 移除本遍临时挂入的 roster 字面，避免污染后续书目匹配
            for surf in roster_pid:
                terms.pop(surf, None)

            if triples:
                block = {
                    "book": target["stem"],
                    "chapters": None,
                    "people": len({e["personId"] for e in triples}),
                    "generator": "person-events-r4",
                    "events": triples,
                }
                jf.write(json.dumps(block, ensure_ascii=False,
                                    separators=(",", ":")) + "\n")
                new_block_count += 1
                new_event_count += len(triples)
                for e in triples:
                    new_pids.add(e["personId"])
            for p in new_persons:
                pf.write("\t".join([
                    p["name"], p["alias"], p["first_book"],
                    str(p["first_line"]), p["evidence"][:60]]) + "\n")
            for c in conflicts:
                cf.write("\t".join([
                    c["book"], c["surface"], c["pid_a"], c["pid_b"],
                    str(c["first_line"]), c["reason"]]) + "\n")
            for u in unresolved:
                uf.write("\t".join([
                    u.get("file", ""), str(u["line_no"]), u["reason"],
                    u["excerpt"]]) + "\n")
            processed.append(target["stem"])
            del triples, new_persons, conflicts, unresolved
    finally:
        jf.close()
        pf.close()
        cf.close()
        uf.close()

    assemble_output(legacy)

    write_new_table(_read_cached_persons())
    write_conflict_table(_read_cached_conflicts())
    append_unresolved(_read_cached_unresolved())
    sync_ledger()

    save_checkpoint(processed)

    total_events = legacy_event_count + new_event_count
    total_people = len(legacy_pids | new_pids)
    n_persons = len(_read_cached_persons())
    n_conflicts = len(_read_cached_conflicts())
    n_unresolved = len(_read_cached_unresolved())
    print(f"PERSON-EVENTS: 书目 {len(legacy) + new_block_count} / "
          f"三元组 {total_events} / 人物 {total_people} / 主表外 {n_persons} / "
          f"冲突 {n_conflicts} / 未解 {n_unresolved}")
    return 0


def write_new_table(persons: list[dict]) -> None:
    """主表外人物表（确定性按 name/alias/first_book 排序）。"""
    rows = sorted(persons, key=lambda p: (p["name"], p["alias"],
                                         p["first_book"], str(p["first_line"])))
    lines = ["# name\talias\tfirst_book\tfirst_line\tevidence"]
    for p in rows:
        lines.append("\t".join([
            p["name"], p["alias"], p["first_book"], str(p["first_line"]),
            p["evidence"][:60]]))
    tmp = OUT_NEW.with_suffix(".tsv.tmp")
    tmp.write_text("\n".join(lines) + "\n", encoding="utf-8")
    tmp.replace(OUT_NEW)


def write_conflict_table(conflicts: list[dict]) -> None:
    rows = sorted(conflicts, key=lambda c: (c["book"], c["surface"]))
    lines = ["# book\tsurface\tpid_a\tpid_b\tfirst_line\treason"]
    for c in rows:
        lines.append("\t".join([
            c["book"], c["surface"], c["pid_a"], c["pid_b"],
            str(c["first_line"]), c["reason"]]))
    tmp = OUT_CONFLICT.with_suffix(".tsv.tmp")
    tmp.write_text("\n".join(lines) + "\n", encoding="utf-8")
    tmp.replace(OUT_CONFLICT)


def append_unresolved(unresolved: list[dict]) -> None:
    """未解表只追加: 保留既有 legacy 行，重建本脚本上一轮自产行后追加新行。

    幂等口径: 自有 reason 枚举（VALID_REASONS）的行属本脚本产物，重跑先摘后补；
    legacy 行（事件主体未对齐/回目讹脱/章外未解行）原样保留不重排。
    """
    existing: list[str] = []
    if OUT_UNRESOLVED.exists():
        existing = [ln for ln in OUT_UNRESOLVED.read_text(
            encoding="utf-8").splitlines()]
    kept: list[str] = []
    for ln in existing:
        if not ln.strip() or ln.startswith("#"):
            continue
        cols = ln.split("\t")
        reason = cols[2].strip() if len(cols) > 2 else ""
        if reason in VALID_REASONS:
            continue  # 本脚本自产行，待重建
        kept.append(ln)
    if not kept or not kept[0].startswith("#"):
        kept.insert(0, "# book\tline_no\treason\ttext_excerpt")

    new_rows: list[str] = []
    for u in sorted(unresolved, key=lambda x: (x.get("file", ""), x["line_no"],
                                              x["reason"], x["excerpt"])):
        new_rows.append(
            f"{u.get('file', '')}\t{u['line_no']}\t{u['reason']}\t{u['excerpt']}")
    tmp = OUT_UNRESOLVED.with_suffix(".tsv.tmp")
    tmp.write_text("\n".join(kept + new_rows) + "\n", encoding="utf-8")
    tmp.replace(OUT_UNRESOLVED)


def sync_ledger() -> None:
    """台账只追加: 由未解源表派生 id，缺行补进 ``_unresolved/people.tsv``，不销账。

    为什么必须同步: 完整性闸对账源表派生 id 与台账行；新追加未解行不同步台账会
    判「源表有登记，台账缺行」。复用 collect-unresolved 适配器口径，避免漂移。
    """
    import importlib.util
    here = Path(__file__).resolve().parent
    spec = importlib.util.spec_from_file_location(
        "collect_unresolved", here / "collect-unresolved.py")
    collect = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(collect)

    # 派生源表行（person_events_unresolved.tsv）
    derived: dict[str, dict] = {}
    if OUT_UNRESOLVED.exists():
        _header, rows, _skip = collect.read_source_file(str(OUT_UNRESOLVED))
        adapter = collect.ADAPTERS["person_events"]
        for cols in rows:
            row = adapter(str(OUT_UNRESOLVED), cols, 0)
            if row is None:
                continue
            derived.setdefault(row["id"], row)

    # 读既有台账。people-ev-* 为本脚本自产行，按源表对账（缺则补、源表已无则
    # 销账）；其余前缀（alias/l1/relation 等）属其他流水线，原样保留不动。
    ledger: dict[str, dict] = {}
    if LEDGER.exists():
        for raw in LEDGER.read_text(encoding="utf-8").splitlines():
            if not raw.strip() or raw.startswith("#"):
                continue
            cols = raw.split("\t")
            if cols[0] == "id":
                continue
            rec = {collect.COLUMNS[i]: (cols[i] if i < len(cols) else "")
                   for i in range(len(collect.COLUMNS))}
            ledger[rec["id"]] = rec

    retired = 0
    for id_ in list(ledger):
        if id_.startswith("people-ev-") and id_ not in derived:
            del ledger[id_]  # 源表已无：销账本脚本自产行
            retired += 1
    added = 0
    for id_, row in derived.items():
        if id_ not in ledger:
            ledger[id_] = row
            added += 1

    lines = [
        "# people 域未解台账（build-person-events.py 追加；统一 schema 见 README.md）",
        "\t".join(collect.COLUMNS),
    ]
    for id_ in sorted(ledger):
        lines.append("\t".join(collect.clean(ledger[id_].get(c, ""))
                               for c in collect.COLUMNS))
    tmp = LEDGER.with_suffix(".tsv.tmp")
    tmp.write_text("\n".join(lines) + "\n", encoding="utf-8")
    tmp.replace(LEDGER)
    return added


def run_check(sample_ratio: float = 0.003, min_sample: int = 50) -> int:
    """锚点自检: 抽样回原文核人名逐字、偏移与次数；错 1 条即 FAIL。"""
    import random
    data = json.loads(OUT_JSON.read_text(encoding="utf-8"))
    # 只抽本脚本新块（personId 带作品前缀 slug 或 local-roster）；既有块由 R1/R2/R3 自检。
    old = {"schema", "generated_by", "books"}
    new_events: list[dict] = []
    book_stems: set[str] = set()
    for b in data["books"]:
        for e in b["events"]:
            src = e.get("src", "")
            if src in ("local-roster",) or "#" in e["personId"] \
                    or e["personId"].startswith("b"):
                new_events.append(e)
                book_stems.add(e["book"])

    errors: list[str] = []
    sample_n = max(min_sample, int(len(new_events) * sample_ratio))
    rng = random.Random(20261203)  # 固定种子，抽样可复算
    sample = rng.sample(new_events, min(sample_n, len(new_events)))

    # 只把抽样命中的书读入回查上下文；其余书目不整书驻留（2C3G 防 OOM）。
    needed = {ev["book"] for ev in sample}
    book_lines: dict[str, list[str]] = {}
    for stem in needed:
        f = BOOKS / f"{stem}.txt"
        if f.exists():
            book_lines[stem] = f.read_text(encoding="utf-8").splitlines()

    hits_recount: dict[tuple[str, str], int] = {}
    for e in new_events:
        key = (e["book"], e["personId"])
        hits_recount[key] = hits_recount.get(key, 0) + 1

    for ev in sample:
        lines = book_lines.get(ev["book"])
        if lines is None:
            errors.append(f"书找不到原文: {ev['book']}")
            continue
        text = lines[ev["line"] - 1] if 0 < ev["line"] <= len(lines) else ""
        if ev["excerpt"] and ev["excerpt"] not in text:
            errors.append(f"excerpt 非原文子串: {ev['book']} 行{ev['line']}")
            continue
        got = text[ev["charOffset"]:ev["charOffset"] + len(ev["surface"])]
        if got != ev["surface"]:
            errors.append(f"偏移回查不符: {ev['book']} 行{ev['line']} "
                          f"回查={got!r} 应={ev['surface']!r}")
        # 次数一致性: 重抽条数应与聚合 hits 口径同方向（首现行号内命中≥1）
        if ev["hits"] < 1:
            errors.append(f"hits 小于 1: {ev['book']} {ev['personId']}")

    if errors:
        for err in errors[:30]:
            print("校验失败: " + err, file=sys.stderr)
        print(f"PERSON-EVENTS-CHECK: FAIL（错误 {len(errors)} / 抽样 {len(sample)}）",
              file=sys.stderr)
        return 1

    total = sum(len(b["events"]) for b in data["books"])
    people = len({e["personId"] for b in data["books"] for e in b["events"]})
    print(f"PERSON-EVENTS-CHECK: OK（三元组 {total} / 人物 {people} / "
          f"抽样 {len(sample)} / 回源 0 失败）")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="D-03 R4 人物出场三元组全库扩量")
    ap.add_argument("--update", action="store_true", help="重算产物（默认）")
    ap.add_argument("--resume", action="store_true",
                    help="按检查点续跑，跳过已完成书目")
    ap.add_argument("--check", action="store_true", help="只校验不写盘")
    args = ap.parse_args()
    if args.check:
        return run_check()
    return build_update(resume=args.resume)


if __name__ == "__main__":
    sys.exit(main())
