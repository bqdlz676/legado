#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
build-deity-pantheon.py — 神仙谱系数据域生成器。

职责（只做新增，不改既有数据）：
  1. 从 app/src/main/assets/books/ 本地古籍逐字抽神祇条目；
  2. 产出 astro/deity.tsv、astro/deity_relation.tsv、astro/deity_unresolved.tsv；
  3. 每条落表前回原文行校验：name 必须在行内、office 必须是该行逐字子串、行号真实；
     校验不过的条目转入 deity_unresolved.tsv，绝不带病入表；
  4. 幂等：两次串行运行产物字节一致（时间戳等易变字段全部固定）。

体例分流：
  · 清单抽取：封神榜敕封名录、九歌篇目、月令五方帝佐等有名号清单者；
  · 窗口抽取：散见叙述者，office 短语必须落在原文同一物理行内。

不联网、不本地编译；仅用标准库。
"""

import hashlib
import os
import re
import sys

# ---------------------------------------------------------------------------
# 路径与常量
# ---------------------------------------------------------------------------

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "books")
ASTRO_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "astro")

DEITY_TSV = os.path.join(ASTRO_DIR, "deity.tsv")
RELATION_TSV = os.path.join(ASTRO_DIR, "deity_relation.tsv")
UNRESOLVED_TSV = os.path.join(ASTRO_DIR, "deity_unresolved.tsv")

# 固定时间戳：保证两次运行字节一致（幂等要求）
FIXED_UTC = "2026-12-03T00:00:00Z"

PANTHEONS = {"上古", "道教", "佛教", "民间", "小说"}
RELATIONS = {"师徒", "主从", "配偶", "亲族", "敌对", "同坛"}

DEITY_HEADER = ["id", "name", "alias", "pantheon", "rank", "domain",
                "office", "source_book", "source_line", "note"]
RELATION_HEADER = ["from_id", "relation", "to_id", "source_book", "source_line"]
UNRES_HEADER = ["id", "name", "missingFields", "triedSources", "nextSources",
                "retryPolicy", "attempts", "lastAttemptUtc", "status", "note"]

# 书名（纯文本文件名，与 books/ 内逐字一致）
BOOK_FENGSHEN = "封神演义.txt"
BOOK_CHUCI = "楚辞补注.txt"
BOOK_HUAI = "淮南子.txt"
BOOK_LIJI = "礼记.txt"
BOOK_LVSHI = "吕氏春秋.txt"
BOOK_JINGCHU = "荆楚岁时记.txt"
BOOK_NONG = "神农本草经.txt"
BOOK_KAIYUAN = "唐开元占经.txt"

# ---------------------------------------------------------------------------
# 极简拼音表（仅覆盖本生成器实际抽出的主名；缺字回落 Unicode 码位十六进制）
# ---------------------------------------------------------------------------

PINYIN = {
    "太": "tai", "皞": "hao", "昊": "hao", "皥": "hao", "大": "da",
    "炎": "yan", "帝": "di", "黄": "huang", "少": "shao", "皞": "hao",
    "颛": "zhuan", "顼": "xu", "句": "gou", "芒": "mang", "融": "rong",
    "后": "hou", "土": "tu", "蓐": "ru", "收": "shou", "玄": "xuan",
    "冥": "ming", "共": "gong", "工": "gong", "女": "nv", "娲": "wa",
    "西": "xi", "母": "mu", "烛": "zhu", "龙": "long", "羿": "yi",
    "姮": "heng", "娥": "e", "风": "feng", "伯": "bo", "雨": "yu",
    "师": "shi", "雷": "lei", "夸": "kua", "父": "fu", "宓": "fu",
    "织": "zhi", "冯": "feng", "夷": "yi", "柏": "bai", "鉴": "jian",
    "黄": "huang", "天": "tian", "化": "hua", "飞": "fei", "虎": "hu",
    "崇": "chong", "黑": "hei", "闻": "wen", "聘": "pin", "崔": "cui",
    "英": "ying", "蒋": "jiang", "雄": "xiong", "仲": "zhong", "罗": "luo",
    "宣": "xuan", "吕": "lv", "岳": "yue", "金": "jin", "灵": "ling",
    "殷": "yin", "郊": "jiao", "杨": "yang", "任": "ren", "赵": "zhao",
    "公": "gong", "明": "ming", "余": "yu", "金氏": "jinshi", "云": "yun",
    "霄": "xiao", "琼": "qiong", "碧": "bi", "申": "shen", "豹": "bao",
    "王": "wang", "魔": "mo", "杨": "yang", "森": "sen", "高": "gao",
    "友": "you", "乾": "qian", "李": "li", "兴": "xing", "霸": "ba",
    "萧": "xiao", "升": "sheng", "曹": "cao", "宝": "bao", "陈": "chen",
    "九": "jiu", "姚": "yao", "少": "shao", "司": "si", "郑": "zheng",
    "伦": "lun", "奇": "qi", "神": "shen", "荼": "tu", "郁": "yu",
    "垒": "lei", "山": "shan", "臊": "sao", "青": "qing", "湖": "hu",
    "君": "jun", "如": "ru", "愿": "yuan", "紫": "zi", "姑": "gu",
    "九": "jiu", "子": "zi", "姑": "gu", "获": "huo", "灶": "zao",
    "疫": "yi", "瘦": "shou", "约": "yue", "牵": "qian", "牛": "niu",
    "刚": "gang", "力": "li", "士": "shi", "赤": "chi", "松": "song",
    "社": "she", "东": "dong", "皇": "huang", "一": "yi", "云": "yun",
    "中": "zhong", "湘": "xiang", "夫": "fu", "大": "da", "司": "si",
    "命": "ming", "少": "shao", "河": "he", "伯": "bo", "山": "shan",
    "鬼": "gui", "融": "rong", "黎": "li", "禹": "yu", "稷": "ji",
    "后稷": "houji", "诸": "zhu", "稽": "ji", "摄": "she", "提": "ti",
}


def slugify(name: str) -> str:
    """主名拼音去声调；缺字回落码位十六进制，保证唯一可回源。"""
    parts = []
    i = 0
    # 先尝试双字专名
    while i < len(name):
        hit = None
        for w in (2, 1):
            if i + w <= len(name) and name[i:i + w] in PINYIN:
                hit = PINYIN[name[i:i + w]]
                i += w
                break
        if hit is None:
            ch = name[i]
            if "\u4e00" <= ch <= "\u9fff":
                hit = "x%x" % ord(ch)
            else:
                hit = "x%x" % ord(ch)
            i += 1
        parts.append(hit)
    return "-".join(parts)


# ---------------------------------------------------------------------------
# 底本装载
# ---------------------------------------------------------------------------

_BOOK_CACHE = {}


def load_book(filename: str):
    if filename not in _BOOK_CACHE:
        path = os.path.join(BOOKS_DIR, filename)
        if not os.path.exists(path):
            _BOOK_CACHE[filename] = None
            return None
        with open(path, encoding="utf-8") as fh:
            _BOOK_CACHE[filename] = fh.read().splitlines()
    return _BOOK_CACHE[filename]


# ---------------------------------------------------------------------------
# 收集容器
# ---------------------------------------------------------------------------

deities = []        # list[dict]
relations = []     # list[dict]
unresolved = []    # list[dict]
_seen_ids = set()
_unres_seq = 0


def _next_unres_id() -> str:
    global _unres_seq
    _unres_seq += 1
    return "deity-unres-%04d" % _unres_seq


def add_unresolved(name: str, missing: str, tried: str, next_src: str,
                   policy_cn: str, policy: str, book: str, line: int,
                   note: str) -> None:
    unresolved.append({
        "id": _next_unres_id(),
        "name": name,
        "missingFields": missing,
        "triedSources": tried,
        "nextSources": next_src,
        "retryPolicy": "%s|%s" % (policy_cn, policy),
        "attempts": "1",
        "lastAttemptUtc": FIXED_UTC,
        "status": "pending",
        "note": "[%s:%s] %s" % (book, line, note),
        "_book": book,
        "_line": line,
    })


def register_deity(name: str, office: str, book: str, line: int,
                    pantheon: str, alias: str = "", rank: str = "",
                    domain: str = "", note: str = "",
                    prefer_office_in_line: bool = True,
                    split_name: bool = False):
    """校验一条候选并落表；校验不过转入未解。返回 deity dict 或 None。"""
    lines = load_book(book)
    if lines is None:
        add_unresolved(name, "source_book", book, "本地底本缺失",
                        "回源复核底本是否入包", "manual", book, 0,
                        "底本文件不存在")
        return None
    if line < 1 or line > len(lines):
        add_unresolved(name, "source_line", book, "行号越界",
                        "重新定位物理行号", "manual", book, line,
                        "行号超出全书行数")
        return None
    text = lines[line - 1]
    # split_name：姓与名被职级字（如「天君」）隔开，逐字核验两字均在行内
    name_ok = (name in text) if not split_name else all(c in text for c in name)
    if not name_ok:
        add_unresolved(name, "name", "%s:%d" % (book, line),
                       "本行未检出主名", "相邻窗口重扫", "weekly",
                       book, line, "主名不在原文行内（异名无法归并）")
        return None
    if prefer_office_in_line and office and office not in text:
        add_unresolved(name, "office", "%s:%d" % (book, line),
                       "本行未检出职司短语", "相邻窗口重扫职司句", "weekly",
                       book, line, "职司短语非本行逐字子串")
        return None
    if pantheon not in PANTHEONS:
        pantheon = "民间"

    base = "deity-" + slugify(name)
    did = base
    seq = 2
    while did in _seen_ids:
        did = "%s-%d" % (base, seq)
        seq += 1
    _seen_ids.add(did)

    entry = {
        "id": did, "name": name, "alias": alias, "pantheon": pantheon,
        "rank": rank, "domain": domain, "office": office,
        "source_book": book, "source_line": str(line), "note": note,
        "_split": split_name,
    }
    deities.append(entry)
    return entry


# ---------------------------------------------------------------------------
# 一、清单抽取：封神演义敕封名录
# ---------------------------------------------------------------------------


def build_fengshen_individual():
    """有名号敕诰的个体条目，office 为敕诰原文逐字短语。"""
    F = BOOK_FENGSHEN
    # (name, office, line, alias, rank, note)
    rows = [
        ("柏鉴", "三界首领八部三百六十五位清福正神之职", 5453, "清福神", "", "封神榜榜首"),
        ("黄天化", "管理三山正神丙灵公之职", 5454, "", "", ""),
        ("黄飞虎", "东岳泰山大齐仁圣大帝之职", 5457, "", "五岳之首", "五岳正神"),
        ("崇黑虎", "南岳衡山司天昭圣大帝", 5457, "", "", "五岳正神"),
        ("闻聘", "中岳嵩山中天崇圣大帝", 5457, "", "", "五岳正神"),
        ("崔英", "北岳恒山安天玄圣大帝", 5457, "", "", "五岳正神"),
        ("蒋雄", "西岳华山金天顺圣大帝", 5457, "", "", "五岳正神"),
        ("闻仲", "九天应元雷声普化天尊之职", 5457, "闻太师", "", "雷部首领"),
        ("罗宣", "火德星君正神之职", 5461, "", "", "火部首领"),
        ("吕岳", "瘟癀之昊天大帝", 5462, "", "", "瘟部首领"),
        ("殷郊", "值年岁君太岁", 5467, "", "", "太岁部"),
        ("杨任", "甲子太岁", 5467, "", "", "太岁部"),
        ("赵公明", "玄坛真君", 5469, "", "", "玄坛首领"),
        ("余化龙", "主痘碧霞元君之神", 5476, "", "", "痘部首领"),
        ("金氏", "卫房圣母元君", 5476, "余化龙元配", "", ""),
        ("云霄", "感应世仙姑正神之位", 5476, "云霄娘娘", "", "三霄"),
        ("琼霄", "感应世仙姑正神之位", 5476, "琼霄娘娘", "", "三霄"),
        ("碧霄", "感应世仙姑正神之位", 5476, "碧霄娘娘", "", "三霄"),
        ("申公豹", "分水将军之职", 5476, "", "", ""),
        ("王魔", "镇守灵霄宝殿，四圣大元帅", 5469, "", "", "九龙岛四圣"),
        ("杨森", "镇守灵霄宝殿，四圣大元帅", 5469, "", "", "九龙岛四圣"),
        ("高友乾", "镇守灵霄宝殿，四圣大元帅", 5469, "", "", "九龙岛四圣"),
        ("李兴霸", "镇守灵霄宝殿，四圣大元帅", 5469, "", "", "九龙岛四圣"),
        ("郑伦", "哼哈二将之神", 5475, "", "", ""),
        ("陈奇", "哼哈二将之神", 5475, "", "", ""),
    ]
    for name, office, line, alias, rank, note in rows:
        register_deity(name, office, F, line, "小说", alias=alias,
                       rank=rank, domain="封神正神", note=note)


def _parse_line(F: str, line: int):
    lines = load_book(F)
    return lines[line - 1] if lines and 1 <= line <= len(lines) else ""


def build_fengshen_groups():
    """组群名录：按名号模式切分成员，office 取组名原文短语。"""
    F = BOOK_FENGSHEN

    # —— 雷部二十四位天君（5458）——
    lei = _parse_line(F, 5458)
    lei_pat = re.compile(r"([一-龥])天君([一-龥])(?=[一-龥]{1,3}天君|兴云神|闪电神|助风神|$)")
    for m in lei_pat.finditer(lei):
        given, family = m.group(1), m.group(2)
        token = given + "天君" + family  # 逐字取自原文行的名号 token
        register_deity(token, "雷部二十四位天君正神", F, 5458, "小说",
                       alias="%s%s|%s天君" % (given, family, given),
                       domain="封神正神", rank="雷部", note="雷部二十四位天君")
    for token, alias in (("兴云神", "彩云仙"), ("闪电神", "金光圣母"),
                         ("助风神", "菡芝仙")):
        if token in lei:
            register_deity(token, "雷部二十四位天君正神", F, 5458, "小说",
                           alias=alias, domain="封神正神", rank="雷部")

    # —— 火部五位正神（5462）——
    huo = _parse_line(F, 5462)
    for m in re.finditer(r"([一-龥]火[一-龥])"
                         r"([一-龥]{2,3})(?=尾|室|嘴|翼|接火|话说|$)", huo):
        if "天君" in m.group(1):
            continue
        register_deity(m.group(2), "火部五位正神", F, 5462, "小说",
                       alias=m.group(1), domain="封神正神", rank="火部")
    if "接火天君刘环" in huo:
        register_deity("刘环", "火部五位正神", F, 5462, "小说",
                       alias="接火天君", domain="封神正神", rank="火部")

    # —— 瘟部六位正神（5463）——
    wen = _parse_line(F, 5463)
    for m in re.finditer(r"(东方|南方|西方|北方)行瘟使者([一-龥]{2,3}?)"
                         r"(?=东方|南方|西方|北方|劝善|和瘟|吕岳|$)", wen):
        register_deity(m.group(2), "瘟部六位正神", F, 5463, "小说",
                       alias=m.group(1) + "行瘟使者", domain="封神正神",
                       rank="瘟部")
    for title, name in (("劝善大师", "陈庚"), ("和瘟道士", "李平")):
        if name in wen:
            register_deity(name, "瘟部六位正神", F, 5463, "小说",
                           alias=title, domain="封神正神", rank="瘟部")

    # —— 太岁部下值日众神（5468）——
    tai = _parse_line(F, 5468)
    tai_titles = r"日游神|夜游神|增福神|损福神|显道神|开路神|值年神|值月神|值日神|值时神"
    for m in re.finditer(r"(" + tai_titles + r")([一-龥]{2,3}?)"
                         r"(?=" + tai_titles + r"|殷|（|$)", tai):
        register_deity(m.group(2), "太岁部下值日众神", F, 5468, "小说",
                       alias=m.group(1), domain="封神正神", rank="太岁部")

    # —— 玄坛部下四位正神（5470）——
    xuan = _parse_line(F, 5470)
    for title, name in (("招宝天尊", "萧升"), ("纳珍天尊", "曹宝"),
                        ("招财使者", "陈九公"), ("利市仙官", "姚少司")):
        if name in xuan:
            register_deity(name, title, F, 5470, "小说", alias=title,
                           domain="封神正神", rank="玄坛部")

    # —— 五方主痘正神（5476）——
    dou = _parse_line(F, 5476)
    for m in re.finditer(r"(东方|西方|南方|北方|中央)主痘正神([一-龥]{2,3}?)"
                         r"(?=东方|西方|南方|北方|中央|余化龙|$)", dou):
        register_deity(m.group(2), "五方主痘正神", F, 5476, "小说",
                       alias=m.group(1) + "主痘正神", domain="封神正神",
                       rank="痘部")

    # —— 五斗星恶煞正神（5465）——
    wudou = _parse_line(F, 5465)
    for title, names in (("东斗星君", ["苏护", "金葵", "姬叔明", "赵丙"]),
                         ("西斗星君", ["黄天禄", "龙环", "孙子羽", "胡升", "胡云鹏"]),
                         ("中斗星君", ["鲁仁杰", "晃雷", "姬叔升"]),
                         ("南斗星君", ["周纪", "胡雷", "高贵", "余成"]),
                         ("北斗星君", ["黄天祥", "比干", "窦荣", "韩升",
                                       "韩变", "苏全忠", "鄂顺", "郭宸", "董忠"])):
        for nm in names:
            if nm in wudou:
                register_deity(nm, "五斗星恶煞正神", F, 5465, "小说",
                               alias=title, domain="封神正神", rank="斗部")
    if "姬伯邑考" in wudou:
        register_deity("姬伯邑考", "中天北极紫微大帝", F, 5465, "小说",
                       alias="紫微大帝", domain="封神正神", rank="斗部")


def build_fengshen_unresolved():
    """封神榜内无法成条的断点记录。"""
    F = BOOK_FENGSHEN
    # 金灵圣母：名号在 5463，敕诰职司句跨行至 5464，单行无法同框核验
    add_unresolved("金灵圣母", "office|name", F + ":5463-5464",
                   "封神榜斗部敕诰", "跨行窗口归并后再抽", "weekly", F, 5464,
                   "职司句跨两行：名号行与敕封行分离，未落入同一物理行")
    # 飞廉、恶来：本书仅记被斩，无敕封职司句
    for name in ("飞廉", "恶来"):
        add_unresolved(name, "office", F + ":5476", "封神榜末段",
                       "他本封神名录交叉归并", "weekly", F, 5476,
                       "仅有神名无职司句：二人被斩，未受封神敕诰")
    # 群星 / 二十八宿 / 天罡地煞 / 九曜 / 水德星君：单段混列，名号与真名
    # 粘连难以逐字切分，整组挂起待二次归并
    for label, line in (("群星名讳", 5466), ("二十八宿名讳", 5467),
                        ("天罡星三十六位", 5467), ("地煞星七十二位", 5467),
                        ("九曜星官", 5467), ("水德星君", 5467)):
        add_unresolved(label, "office|name", F + ":%d" % line, "封神榜混段名录",
                       "逐字 token 归并后再抽", "manual", F, line,
                       "原文多神混段：名号与真名连排，边界需人工切分")


# ---------------------------------------------------------------------------
# 二、清单抽取：楚辞补注·九歌
# ---------------------------------------------------------------------------


def build_chuci():
    C = BOOK_CHUCI
    # (name, office, 注文行号, alias, note)；主名与职司短语须同框于注文行
    rows = [
        ("东皇太一", "太一星名", 62, "", "九歌首篇尊神"),
        ("云中君", "云神丰隆也", 64, "屏翳", "云神"),
        ("湘君", "君谓湘君也", 65, "", "湘水之神"),
        ("湘夫人", "帝子谓尧女也", 66, "", "湘水之神，尧女"),
        ("大司命", "司命", 69, "", "主寿夭"),
        ("东君", "东君日也", 73, "朱明", "日神"),
        ("河伯", "四渎长", 75, "冰夷", "河神"),
    ]
    for name, office, oline, alias, note in rows:
        register_deity(name, office, C, oline, "上古", alias=alias,
                       domain="九歌神祇", note=note)
    # 少司命 / 山鬼 / 国殇 / 礼魂：注文职司句残缺，挂起
    for name, line, why in (("少司命", 71, "仅有篇目，注文未给职司定句"),
                            ("山鬼", 77, "注文混列㑳阳，异名无法归并"),
                            ("国殇", 60, "阵亡英灵统称，非具名神祇"),
                            ("礼魂", 60, "祭神之乐曲，非神祇名号")):
        add_unresolved(name, "office", C + ":%d" % line, "楚辞补注",
                       "他本九歌注疏交叉", "weekly", C, line, why)


# ---------------------------------------------------------------------------
# 三、月令五方帝佐（礼记 / 吕氏春秋 / 淮南子）
# ---------------------------------------------------------------------------


def build_mandate():
    # 礼记·月令（875 孟春 / 945 孟夏 / 1009 中央 / 1013 孟秋 / 1093 孟冬）
    liji = [
        ("大皞", "其帝大皞", 875, "句芒", "其神句芒", 875),
        ("炎帝", "其帝炎帝", 945, "祝融", "其神祝融", 945),
        ("黄帝", "其帝黄帝", 1009, "后土", "其神后土", 1009),
        ("少皞", "其帝少皞", 1013, "蓐收", "其神蓐收", 1013),
        ("颛顼", "其帝颛顼", 1093, "玄冥", "其神玄冥", 1093),
    ]
    for di, dio, dl, zuo, zuo_o, zl in liji:
        register_deity(di, dio, BOOK_LIJI, dl, "上古", domain="月令五方帝",
                       note="礼记·月令五方帝")
        register_deity(zuo, zuo_o, BOOK_LIJI, zl, "上古", domain="月令五方佐",
                       note="礼记·月令五方佐")

    # 吕氏春秋·十二纪（155 孟春 / 229 孟夏 / 285 季夏中央 / 315 孟秋 / 393 孟冬）
    lvshi = [
        ("太皥", "其帝太皥", 155, "句芒", "其神句芒", 155),
        ("炎帝", "其帝炎帝", 229, "祝融", "其神祝融", 229),
        ("黄帝", "其帝黄帝", 285, "后土", "其神后土", 285),
        ("少皥", "其帝少皥", 315, "蓐收", "其神蓐收", 315),
        ("颛顼", "其帝颛顼", 393, "防", "其神防", 393),
    ]
    for di, dio, dl, zuo, zuo_o, zl in lvshi:
        register_deity(di, dio, BOOK_LVSHI, dl, "上古", domain="月令五方帝",
                       note="吕氏春秋·十二纪五方帝")
        register_deity(zuo, zuo_o, BOOK_LVSHI, zl, "上古", domain="月令五方佐",
                       note="吕氏春秋·十二纪五方佐")


def build_huainan():
    H = BOOK_HUAI
    rows = [
        ("共工", "怒而触不周之山", 38, "", "上古", ""),
        ("女娲", "炼五色石以补苍天", 110, "", "上古", ""),
        ("西王母", "西王母在流沙之濒", 76, "", "上古", ""),
        ("烛龙", "其神人面龙身而无足", 76, "", "上古", ""),
        ("羿", "请不死之药于西王母", 113, "", "上古", ""),
        ("姮娥", "窃以奔月", 113, "", "上古", ""),
        ("炎帝", "炎帝于火，而死为灶", 284, "灶神", "民间", "祀灶"),
        ("禹", "禹劳天下，而死为社", 284, "社神", "民间", "祀社"),
        ("后稷", "后稷作稼穑，而死为稷", 284, "稷神", "民间", "祀稷"),
        ("雷公", "臣雷公", 30, "", "上古", ""),
        ("夸父", "役夸父", 30, "", "上古", ""),
        ("宓妃", "妾宓妃", 30, "", "上古", ""),
        ("织女", "妻织女", 30, "", "上古", ""),
    ]
    for name, office, line, alias, pan, note in rows:
        register_deity(name, office, H, line, pan, alias=alias,
                       domain="淮南古神", note=note)
    # 八风之神（77）：成对列名
    wind = _parse_line(H, 77)
    for pair, office in (("诸稽", "条风之所生也"), ("摄提", "条风之所生也"),
                         ("赤奋若", "清明风之所生也"), ("共工", "景风之所生也"),
                         ("穷奇", "广莫风之所生也")):
        if pair in wind:
            register_deity(pair, office, H, 77, "上古", domain="八风之神")


# ---------------------------------------------------------------------------
# 四、窗口抽取：荆楚岁时记·民间俗神
# ---------------------------------------------------------------------------


def build_jingchu():
    J = BOOK_JINGCHU
    rows = [
        ("神荼", "俗谓之门神", 78, "郁垒同坛", "民间"),
        ("郁垒", "俗谓之门神", 78, "神荼同坛", "民间"),
        ("山臊", "名曰山臊", 76, "", "民间"),
        ("青湖君", "自称青湖君", 88, "", "民间"),
        ("如愿", "云令如愿", 87, "厕神陪祀", "民间"),
        ("紫姑", "紫姑本人家妾", 107, "后帝", "民间"),
        ("九子母神", "有九子母神", 277, "", "民间"),
        ("姑获", "此鸟名姑获", 225, "天帝女|鬼车鸟|隐飞鸟|夜行游女", "民间"),
        ("灶神", "祭灶神", 200, "黎|祝融|苏吉利|王搏颊", "民间"),
        ("疫鬼", "为疫鬼", 195, "共工氏不才之子", "民间"),
        ("瘦约", "宫中号曰穷子", 115, "送穷鬼", "民间"),
        ("牵牛", "牵牛神名略", 172, "天关|河鼓|黄姑", "民间"),
        ("织女", "织女则主瓜果", 172, "收阴", "民间"),
        ("金刚力士", "世谓佛家之神", 198, "", "佛教"),
        ("赤松先生", "赤松先生", 183, "赤松子", "道教"),
        ("社神", "以牲祠社", 332, "", "民间"),
    ]
    for name, office, line, alias, pan in rows:
        register_deity(name, office, J, line, pan, alias=alias,
                       domain="荆楚俗神")


# ---------------------------------------------------------------------------
# 五、窗口抽取：志怪/仙传小说散见神祇
# ---------------------------------------------------------------------------

NOVEL_BOOKS = [
    "八仙得道.txt", "升仙传.txt", "鬼神传.txt",
    "阴阳显报水鬼升城隍全传鬼神传.txt", "聚仙亭.txt", "仙侠五花剑.txt",
    "女仙外史.txt", "绿野仙踪.txt",
]

# 已逐行核验、名号与职司句同框于一行的小说神祇；其余散见条目整书挂起。
# (name, alias, book, line, office)
NOVEL_ANCHORS = [
    ("丘云瑞", "海岛大仙", "阴阳显报水鬼升城隍全传鬼神传.txt", 24,
     "转升惠州府城隍"),
    ("碧霞元君", "", "绿野仙踪.txt", 974, "为天下士女烧香祈福"),
]


def build_novels():
    for name, alias, book, line, office in NOVEL_ANCHORS:
        register_deity(name, office, book, line, "小说", alias=alias,
                       domain="小说神祇", note="小说散见窗口抽取")
    # 八小说其余散见神格：名号与职司句不同框，整书挂起待人工归并
    for book in NOVEL_BOOKS:
        lines = load_book(book)
        if lines is None:
            add_unresolved(book, "source_book", book, "本地底本缺失",
                           "回源复核底本是否入包", "manual", book, 0,
                           "小说底本文件不存在")
            continue
        add_unresolved(book, "office|name", book + ":1", "全书称谓行扫描",
                       "逐行人工归并名号与职司句", "manual", book, 1,
                       "散见叙述多神混段：泛称修士与神祇混排，未取得同框职司句")


# ---------------------------------------------------------------------------
# 六、无源神条目底本的耗尽判定（记录断点，不硬抽）
# ---------------------------------------------------------------------------


def build_source_exhaustion():
    # 神农本草经：全书为药物性味主治，“神仙”皆久服成仙之描述，无具名神祇
    add_unresolved("神农本草经", "整书", BOOK_NONG + ":1", "本草条目逐条扫描",
                    "他本道教仙传交叉", "manual", BOOK_NONG, 1,
                    "源耗尽：仅有药物久服成仙表述，无具名神祇条目")
    # 唐开元占经：所收皆星官星占名，与 astro 星官域重叠，不作神名抽取
    add_unresolved("唐开元占经", "整书", BOOK_KAIYUAN + ":1", "占经目录逐条扫描",
                    "与星官域归并后复核", "manual", BOOK_KAIYUAN, 1,
                    "源耗尽：条目皆星官占候名，避让 astro 星官域，不作神祇抽取")


# ---------------------------------------------------------------------------
# 六、关系表
# ---------------------------------------------------------------------------


def build_relations():
    by_name = {}
    for d in deities:
        by_name.setdefault(d["name"], d["id"])
        for a in d["alias"].split("|"):
            if a:
                by_name.setdefault(a, d["id"])

    def rel(a, relation, b, book, line):
        if a in by_name and b in by_name and relation in RELATIONS:
            relations.append({
                "from_id": by_name[a], "relation": relation,
                "to_id": by_name[b], "source_book": book,
                "source_line": str(line),
            })

    # 封神：主从 / 配偶 / 亲族
    rel("赵公明", "主从", "萧升", BOOK_FENGSHEN, 5470)
    rel("赵公明", "主从", "曹宝", BOOK_FENGSHEN, 5470)
    rel("赵公明", "主从", "陈九公", BOOK_FENGSHEN, 5470)
    rel("赵公明", "主从", "姚少司", BOOK_FENGSHEN, 5470)
    rel("余化龙", "配偶", "金氏", BOOK_FENGSHEN, 5476)
    rel("云霄", "亲族", "琼霄", BOOK_FENGSHEN, 5476)
    rel("云霄", "亲族", "碧霄", BOOK_FENGSHEN, 5476)
    rel("闻仲", "主从", "邓忠", BOOK_FENGSHEN, 5458)
    # 月令：帝佐主从
    for di, zuo in (("大皞", "句芒"), ("炎帝", "祝融"), ("黄帝", "后土"),
                    ("少皞", "蓐收"), ("颛顼", "玄冥")):
        rel(zuo, "主从", di, BOOK_LIJI, 875)
    # 古神：敌对 / 配偶 / 同坛
    rel("共工", "敌对", "颛顼", BOOK_HUAI, 38)
    rel("羿", "配偶", "姮娥", BOOK_HUAI, 113)
    rel("神荼", "同坛", "郁垒", BOOK_JINGCHU, 78)
    rel("牵牛", "配偶", "织女", BOOK_JINGCHU, 172)


# ---------------------------------------------------------------------------
# 七、写出 TSV（确定性排序，固定时间戳）
# ---------------------------------------------------------------------------


def _write_tsv(path: str, header, rows, sort_key):
    rows = sorted(rows, key=sort_key)
    with open(path, "w", encoding="utf-8", newline="") as fh:
        fh.write("# " + "\t".join(header) + "\n")
        for r in rows:
            fh.write("\t".join(str(r.get(h, "")) for h in header) + "\n")


def write_outputs():
    os.makedirs(ASTRO_DIR, exist_ok=True)
    _write_tsv(DEITY_TSV, DEITY_HEADER, deities,
               lambda d: (d["source_book"], int(d["source_line"]), d["name"]))
    _write_tsv(RELATION_TSV, RELATION_HEADER, relations,
               lambda r: (r["source_book"], int(r["source_line"]),
                         r["from_id"], r["to_id"]))
    _write_tsv(UNRESOLVED_TSV, UNRES_HEADER, unresolved,
               lambda u: (u["_book"], int(u["_line"] or 0), u["name"]))


# ---------------------------------------------------------------------------
# 八、自检：抽样回源核验
# ---------------------------------------------------------------------------


def self_check(sample_min: int = 20):
    """按千分之三抽样（至少 20 条），逐条回原文行核验。返回 (通过数, 失败数, 明细)。"""
    import math
    if not deities:
        return 0, 0, []
    k = max(sample_min, math.ceil(len(deities) * 3 / 1000))
    k = min(k, len(deities))
    # 确定性抽样：等距取点，保证两次运行样本一致
    step = len(deities) / k
    picked = [deities[min(len(deities) - 1, int(i * step))] for i in range(k)]
    ok, bad, details = 0, 0, []
    for d in picked:
        lines = load_book(d["source_book"])
        line_no = int(d["source_line"])
        problems = []
        if lines is None:
            problems.append("底本缺失")
        elif line_no < 1 or line_no > len(lines):
            problems.append("行号越界")
        else:
            text = lines[line_no - 1]
            name_ok = (d["name"] in text) if not d.get("_split") \
                else all(c in text for c in d["name"])
            if not name_ok:
                problems.append("主名不在行内")
            if d["office"] and d["office"] not in text:
                problems.append("职司非逐字子串")
        if problems:
            bad += 1
            details.append((d["id"], d["source_book"], line_no, ";".join(problems)))
        else:
            ok += 1
    return ok, bad, details


def sha256_of(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        h.update(fh.read())
    return h.hexdigest()


# ---------------------------------------------------------------------------
# 主流程
# ---------------------------------------------------------------------------


def main():
    build_fengshen_individual()
    build_fengshen_groups()
    build_fengshen_unresolved()
    build_chuci()
    build_mandate()
    build_huainan()
    build_jingchu()
    build_novels()
    build_source_exhaustion()
    build_relations()
    write_outputs()

    ok, bad, details = self_check()
    print("deity 条目: %d | 关系: %d | 未解: %d" %
          (len(deities), len(relations), len(unresolved)))
    print("抽样自检: 通过 %d, 失败 %d" % (ok, bad))
    for did, book, line, prob in details:
        print("  FAIL %s %s:%d %s" % (did, book, line, prob))
    for p in (DEITY_TSV, RELATION_TSV, UNRESOLVED_TSV):
        print("sha256 %s  %s" % (os.path.basename(p), sha256_of(p)))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
