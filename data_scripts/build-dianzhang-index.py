#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 政书典章条目索引（只读底本，派生 ``lexicon/dianzhang/`` 索引产物）。

为什么是这段
  六部政书（通典 / 文献通考 / 唐会要 / 明会典 / 大唐开元礼 / 宋会要辑稿）
  是官制、礼制、兵制、刑律等制度域的一级原始文献；本单只入底本与条目
  索引，不改消费侧代码。索引按「门类—细目—小题」回源：``line`` 为底本
  1-based 物理行号，``head`` 为条目首句前 24 个非空白字符，锚点可逐字
  回查原行。

口径（六书体例不一，分级口径在下方逐书写明，不在索引内强行拉平）
  - 通典：九门（食货/选举/职官/礼/乐/兵/刑法/州郡/边防）。division 为
    门，subject 为卷次类名（如 食货二），title 为卷内细目（空格分列的
    短名逐一切分；单名细目一并收录）。
  - 文献通考：二十四考。division 为考名（如 田赋考），subject 为卷次，
    title 为 ``○`` 小题；无标记的独立短行亦按小题收录。
  - 唐会要：门类级（phase1）按目分门，body 自 ``唐会要卷一`` 起；division
    为卷目，subject 为卷次，title 为独立短行的子目；目录区不收入。条目级
    （phase2，专用体例 A）每个事类段落成目：起于年号/帝号+事由，止于下一条
    年月或卷末；title 取段首句事由短语（≤20 字，逐字子串），父级取卷次与类名。
  - 明会典：六部 + 宗人府/院寺司厅。division 为部，subject 为卷次，
    title 为衙门/条目短名；正文长句、「凡」字条例行不作小题。
  - 大唐开元礼：门类级（phase1）五礼（吉/宾/嘉/军/凶）。division 为礼名
    （OCR「防礼」归并为凶礼），subject 为卷次，title 为仪名。条目级
    （phase2，专用体例 B）每个仪节步骤成目：斋戒/陈设/省牲器/奠玉帛/进熟/
    初献之类；title=仪节名，父级取卷次与仪名，head 留该节首句片段。
  - 宋会要辑稿：门类级（phase1）徐松自《永乐大典》辑佚残本。division 为门类，
    subject 为卷次，title 为小题（含辑者拟题，照录不改）；``〔…今拟加〕``
    等校勘说明随题保留。条目级（phase2，专用体例 C）每个「帝号/门类·事目」
    小节记事成目：起于门类下的「XX年」条，止于下一条；题名断简时以门类+年号
    补位，置信降 medium（计入 index 的 fallback_medium）。

纪律
  - 纯标准库；幂等：行序按（书序、行号、标题）排定，产物无时间戳、无随机
    序，连跑两次字节不变。
  - 底本只读：本脚本不回写 books/*.txt；``--check`` 重算产物并逐字节比对。
  - 无法定位到原行 / 无法归目的候选进 ``_unresolved.tsv``，reason 写明
    具体原因，不写「待人工」；可回源条目一律带 book+line 锚点。

用法（仓库根）
  python3 data_scripts/build-dianzhang-index.py            # = --update
  python3 data_scripts/build-dianzhang-index.py --update
  python3 data_scripts/build-dianzhang-index.py --check

产物（app/src/main/assets/lexicon/dianzhang/）
  entries.tsv     列：book division subject title line head
  _unresolved.tsv 列：book line title reason
  _index.json     六书实测条数 / 散条行数 / 空小题 / 回源失败 / 制度域抽样 / sha256
"""
import hashlib
import json
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
LEX_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "lexicon", "dianzhang")
ENTRIES_TSV = os.path.join(LEX_DIR, "entries.tsv")
UNRESOLVED_TSV = os.path.join(LEX_DIR, "_unresolved.tsv")
INDEX_JSON = os.path.join(LEX_DIR, "_index.json")

HEAD_LEN = 24  # head 列截取的非空白字符数

# 六书配置：file 底本文件名；title 书名；kind 解析体例
BOOKS = [
    {"file": "通典.txt", "title": "通典", "kind": "tongdian"},
    {"file": "文献通考.txt", "title": "文献通考", "kind": "tongkao"},
    {"file": "唐会要.txt", "title": "唐会要", "kind": "tanghuiyao"},
    {"file": "明会典.txt", "title": "明会典", "kind": "minghuidian"},
    {"file": "大唐开元礼.txt", "title": "大唐开元礼", "kind": "kaiyuanli"},
    {"file": "宋会要辑稿.txt", "title": "宋会要辑稿", "kind": "songhuiyao"},
]

# 制度域行级启发式抽样（互不排斥，仅给量级，不作实体抽取结论）
DOMAIN_PATTERNS = {
    "guanzhi": re.compile(r"[官爵禄品级阶阶朝仪封爵大夫卿监省寺台卫府尚书侍郎郎中员外御史]"),
    "lizhi": re.compile(r"[礼制祭祀宗庙庙冕服婚丧冠笾豆礼乐钟鼓玉帛斋祝]"),
    "bingzhi": re.compile(r"[兵军将卒卫戍屯镇戍甲胄马舟师战阵弩弓箭营卫府勋爵]"),
    "xinglv": re.compile(r"[刑律律令罪罚狱徒流笞杖徒杀赃赎囚宪典]"),
}

PUNCT = re.compile(r"[，。、：；！？「」『』（）《》【】…—·【】〔〕]")
BODY_START = re.compile(r"[，。；：]")

# 通典
TD_BANNER = re.compile(r"^通典(食货|选举|职官|礼|乐|兵|刑法|州郡|边防)典$")
TD_VOL = re.compile(r"^通典卷第([一二三四五六七八九十百]+)[　\s]*(.*)$")
# 文献通考
TK_VOL = re.compile(r"^●卷([0-9一二三四五六七八九十百]+)[　\s]+(.+)$")
# 通考小题标记因传刻异体分四种：○ 正文小题、◎ 子目、△ 附目、▲ 别目。
TK_SUB = re.compile(r"^[○◎△▲]\s*(.+)$")
# 唐会要
TH_VOL = re.compile(r"^唐会要卷(.+)$")
# 明会典
MD_VOL = re.compile(r"^明防典卷(.+)$")
MD_BU = re.compile(r"^(吏部|户部|礼部|兵部|刑部|工部|宗人府|都察院|通政使司|大理寺)")
# 开元礼
KY_VOL = re.compile(r"^[　\s]*卷([0-9一二三四五六七八九十百]+)$")
KY_LI = re.compile(r"^[　\s]*(吉礼|宾礼|嘉礼|军礼|凶礼|防礼)[　\s]*$")
# 宋会要辑稿
SH_HEADER = re.compile(r"^宋会要辑稿[　\s]+(\S+)$")
SH_INLINE = re.compile(r"^\s*(\S+)\s+宋会要辑稿\s+(\S+)\s+(.+?)\s*(?:[一-龥\ue000-\uf8ff]{1,3}《.*)?$")

# 短行判为小题的上限；超出多为正文长句
SHORT_MAX = 12
# 正文起手词（条例/叙论），不作小题
BODY_PREFIX = ("凡", "一", "国初", "洪武", "永乐", "宣德", "正统", "景泰", "天顺",
               "成化", "弘治", "正德", "嘉靖", "隆庆", "万历", "皇明祖训", "诸司职掌")

# 通典细目行里的朝代/部族名（续行标记，非细目），拒收
DYNASTY_TOKENS = {
    "周", "秦", "汉", "北齐", "后周", "隋", "大唐", "唐", "晋", "东晋", "宋",
    "后魏", "北魏", "后汉", "梁", "陈", "魏", "前秦", "后秦", "南齐", "南梁",
    "后晋", "后唐", "曹魏", "匈奴", "突厥", "回纥", "吐蕃", "回鹘", "渤海",
    "南诏", "高丽", "百济", "新罗", "日本", "波斯", "大食", "天竺", "林邑",
    "真腊", "党项", "契丹", "女真", "蒙古", "元", "明", "清", "后齐", "高齐",
    "氐", "羌", "鲜卑", "柔然", "吐谷浑",
}

# 明会典衙门名官署后缀
MD_SUFFIX = re.compile(r"(司|府|寺|监|院|省|部|卫|所|局|库|厂|厅|东宫|王府|公|侯|伯|校尉|都督|留守|提举|亭|驿|仓|场|寨|关|堡|镇)$")
# 明会典条目类名白名单（重复出现的制度小标题）
MD_SECTION_WORDS = {
    "官制", "事例", "诸司职掌", "恩典", "贡物", "乐章", "正官", "首领官", "司吏",
    "杂例", "田土", "粮储", "俸给", "朝觐", "考察", "选举", "封赠", "承袭", "优给",
    "优养", "婚礼", "丧礼", "服色", "车驾", "仪仗", "钱币", "钞法", "课程", "茶课",
    "盐课", "屯种", "营造", "物料", "工匠", "官军", "旗军", "驿站", "递运所", "马政",
    "军械", "盔甲", "战船", "刑律", "罪名", "囚狱", "给没", "优免", "朝仪", "谥法",
    "印信", "公文", "勘合", "廪禄", "吏役", "经费", "赈济", "田赋", "户口",
}
MD_WATERMARK = {"钦定四库全书", "四库全书", "明会典序", "校正明会典官员职名",
                "总裁", "副总裁", "纂修", "誊録", "誊录"}

# 条目级（条例/记事）起手信号：可独立引用的一条，不是整卷或整段铺陈。
# 三类起手：引文/注疏家说、按语、编年（朝代帝王年号）与则例「凡/事例/则例」。
REC_CIT = re.compile(r"(《[^》]{1,12}》[曰云]|又曰|又云|又引)")
REC_COMMENT = re.compile(r"^[一-龥]{1,4}氏[曰云]|^按：|^臣谨按|^右，")
REC_CHRON = re.compile(
    r"^(周|秦|汉|后汉|东汉|晋|东晋|西晋|宋|后魏|北魏|后周|北齐|隋|大唐|唐|魏|"
    r"梁|陈|后晋|后唐|前秦|后秦|南齐|南梁|夏|商|周制|皇帝|皇太子|太上|"
    r"高祖|太宗|高宗|中宗|睿宗|玄宗|肃宗|代宗|德宗|顺宗|宪宗|穆宗|文宗|"
    r"武宗|宣宗|懿宗|僖宗|昭宗|太祖|武帝|文帝|宣帝|明帝|洪武|永乐|宣德|"
    r"正统|景泰|天顺|成化|弘治|正德|嘉靖|隆庆|万历|凡|事例|则例)")


def _is_record_line(s: str) -> bool:
    return bool(REC_CIT.search(s) or REC_COMMENT.match(s) or REC_CHRON.match(s))


def _sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def _snippet(text: str) -> str:
    compact = "".join(text.split())
    return compact[:HEAD_LEN].replace("\t", " ").replace("\n", " ")


def _esc(value: str) -> str:
    return str(value).replace("\t", " ").replace("\n", " ").strip()


def _next_nonblank(lines, i):
    for j in range(i + 1, len(lines)):
        if lines[j].strip():
            return lines[j]
    return ""


def _tongdian_head(lines, i):
    """细目行下一行常是「细目+朝代」续行标记，跳过它取真正正文首句。"""
    nxt = _next_nonblank(lines, i)
    toks = [t for t in re.split(r"[　\s]+", nxt.strip()) if t]
    dyn = sum(1 for t in toks if t in DYNASTY_TOKENS)
    if toks and dyn >= max(1, len(toks) - 1):
        for j in range(i + 2, len(lines)):
            if lines[j].strip():
                return lines[j]
    return nxt


def _is_short_title(s: str) -> bool:
    if not s or len(s) > SHORT_MAX:
        return False
    if BODY_START.search(s):
        return False
    if any(s.startswith(p) for p in BODY_PREFIX):
        return False
    if PUNCT.search(s):
        return False
    return True


def parse_tongdian(lines, book_title):
    """通典：门—卷类—细目。"""
    rows, unresolved, untitled = [], [], 0
    division, subject = "", ""
    for i, raw in enumerate(lines):
        s = raw.strip()
        if not s:
            continue
        bm = TD_BANNER.match(s)
        if bm:
            division = bm.group(1) + "典"
            continue
        vm = TD_VOL.match(s)
        if vm:
            subject = vm.group(2).strip() or ("卷" + vm.group(1))
            if not division:
                division = subject[:2]
            continue
        # 卷内细目行：空格分列的短名；朝代/部族续行标记拒收。
        # 为什么要求 ≥2 个短名：单短名多为 inline 地名/物名/续行残片，非卷内细目。
        tokens = [t for t in re.split(r"[　\s]+", s) if t]
        tokens = [t for t in tokens if t not in DYNASTY_TOKENS and len(t) > 1]
        if len(tokens) >= 2 and all(len(t) <= 6 and not PUNCT.search(t) for t in tokens):
            head = _snippet(_tongdian_head(lines, i))
            for ord_, t in enumerate(tokens):
                rows.append({"book": book_title, "division": division,
                             "subject": subject, "title": t,
                             "line": i + 1, "head": head, "_ord": ord_})
            continue
        untitled += 1
    return rows, unresolved, untitled


def parse_tongkao(lines, book_title):
    """文献通考：考—卷—○小题；无标记独立短行一并按小题收录。"""
    rows, unresolved, untitled = [], [], 0
    division, subject, in_body = "", "", False
    for i, raw in enumerate(lines):
        s = raw.strip()
        if not s:
            continue
        vm = TK_VOL.match(s)
        if vm:
            in_body = True
            subject = "卷" + vm.group(1)
            kao = vm.group(2).strip()
            division = re.sub(r"[一二三四五六七八九十]+$", "", kao)
            continue
        if not in_body:
            continue
        sm = TK_SUB.match(s)
        if sm:
            title = sm.group(1).strip()
            head = _snippet(_next_nonblank(lines, i))
            rows.append({"book": book_title, "division": division,
                         "subject": subject, "title": title,
                         "line": i + 1, "head": head, "_ord": 0})
            continue
        untitled += 1
    return rows, unresolved, untitled


def parse_tanghuiyao(lines, book_title):
    """唐会要：目—卷—子目短行。目录区（首见 卷一）之后才入正文。"""
    rows, unresolved, untitled = [], [], 0
    division, subject, in_body = "", "", False
    for i, raw in enumerate(lines):
        s = raw.strip()
        if not s:
            continue
        vm = TH_VOL.match(s)
        if vm:
            in_body = True
            subject = "卷" + vm.group(1).strip()
            division = ""  # 每卷首目重置，卷内后续短行作子目继承
            continue
        if not in_body:
            continue
        if s in ("宋王溥撰", "王溥撰"):
            continue
        if _is_short_title(s):
            head = _snippet(_next_nonblank(lines, i))
            title = s
            if not division:
                division = title
            rows.append({"book": book_title, "division": division,
                         "subject": subject, "title": title,
                         "line": i + 1, "head": head, "_ord": 0})
            continue
        untitled += 1
    return rows, unresolved, untitled


def parse_minghuidian(lines, book_title):
    """明会典：部—卷—衙门/条目短名。序与职名在首卷之前，不收。"""
    rows, unresolved, untitled = [], [], 0
    division, subject, in_body = "", "", False
    for i, raw in enumerate(lines):
        s = raw.strip()
        if not s:
            continue
        vm = MD_VOL.match(s)
        if vm:
            in_body = True
            subject = "卷" + vm.group(1).strip()
            continue
        if not in_body:
            continue
        if s in MD_WATERMARK:
            continue
        bm = MD_BU.match(s)
        if bm and len(s) <= 6:
            division = bm.group(1)
            continue
        is_office = bool(MD_SUFFIX.search(s)) and len(s) <= 10
        is_section = s in MD_SECTION_WORDS
        if _is_short_title(s) and (is_office or is_section):
            head = _snippet(_next_nonblank(lines, i))
            rows.append({"book": book_title, "division": division,
                         "subject": subject, "title": s,
                         "line": i + 1, "head": head, "_ord": 0})
            continue
        untitled += 1
    return rows, unresolved, untitled


def parse_kaiyuanli(lines, book_title):
    """大唐开元礼：五礼—卷—仪名。礼名下首条短行为仪名，其后为仪内步骤，不再立目。"""
    rows, unresolved, untitled = [], [], 0
    division, subject, pending_title = "", "", False
    for i, raw in enumerate(lines):
        s = raw.strip()
        if not s:
            continue
        vm = KY_VOL.match(s)
        if vm:
            subject = "卷" + vm.group(1)
            pending_title = False
            continue
        lm = KY_LI.match(s)
        if lm:
            li = lm.group(1)
            division = "凶礼" if li == "防礼" else li
            pending_title = True
            continue
        if pending_title and _is_short_title(s):
            nxt = _next_nonblank(lines, i)
            head = "" if (KY_VOL.match(nxt) or KY_LI.match(nxt)) else _snippet(nxt)
            rows.append({"book": book_title, "division": division,
                         "subject": subject, "title": s,
                         "line": i + 1, "head": head, "_ord": 0})
            pending_title = False
            continue
        untitled += 1
    return rows, unresolved, untitled


def _clean_song_title(title: str) -> str:
    # 去尾部来源书名与眉批；保留辑者拟题标记〔…〕；题内 CJK 间空格归并
    title = re.split(r"《", title, maxsplit=1)[0].strip()
    title = re.sub(r"(?<=[一-龥])[　\s]+(?=[一-龥])", "", title)
    return title


def _song_head(lines, i):
    nxt = _next_nonblank(lines, i)
    # 来源书目注（含《》且短）不作首句；续找下一条正文
    if "《" in nxt and len("".join(nxt.split())) <= 20:
        return ""
    return _snippet(nxt)


def parse_songhuiyao(lines, book_title):
    """宋会要辑稿：门类—卷次—小题。头部卷次锚 + 行内小题 + 独立短行小题。"""
    rows, unresolved, untitled = [], [], 0
    division, subject = "", ""
    for i, raw in enumerate(lines):
        s = raw.strip()
        if not s:
            continue
        hm = SH_HEADER.match(s)
        if hm:
            subject = hm.group(1).strip()
            division = re.sub(r"[一二三四五六七八九十百]+○?$", "", subject)
            head = _song_head(lines, i)
            rows.append({"book": book_title, "division": division,
                         "subject": subject, "title": subject,
                         "line": i + 1, "head": head, "_ord": 0})
            continue
        im = SH_INLINE.match(s)
        if im:
            division, subject, title = im.group(1), im.group(2), _clean_song_title(im.group(3))
            if title:
                head = _song_head(lines, i)
                rows.append({"book": book_title, "division": division,
                             "subject": subject, "title": title,
                             "line": i + 1, "head": head, "_ord": 1})
                continue
            unresolved.append({"book": book_title, "line": i + 1, "title": im.group(3),
                               "reason": "行内锚点剥离来源书名后题名为空，无法立目"})
            continue
        untitled += 1
    return rows, unresolved, untitled


# ===========================================================================
# 第三棒：三书专用条例级体例（事类连段 / 仪节步骤 / 辑佚残目）
# 既有 phase1 门类行口径不动；以下采集器只产出追加在后的条目级新行。
# 纪律同全脚本：line 回源 1-based 物理行号，head 为首句 24 字非空白片段；
# 取不到干净题名的候选进 _unresolved.tsv，reason 写明具体原因。
# ===========================================================================

# 唐会要体例 A：事类段落起手信号——唐年号、帝号庙号、皇族称谓、案语驳议、旧制故事。
TANG_ERAS = ("武德", "贞观", "永徽", "显庆", "龙朔", "麟德", "干封", "总章", "咸亨",
             "上元", "仪凤", "调露", "永隆", "开耀", "永淳", "宏道", "嗣圣", "神龙",
             "景龙", "唐隆", "景云", "太极", "延和", "先天", "开元", "天宝", "至德",
             "乾元", "宝应", "广德", "永泰", "大历", "建中", "兴元", "贞元", "永贞",
             "元和", "长庆", "宝历", "大和", "开成", "会昌", "大中", "咸通", "乾符",
             "广明", "中和", "光启", "文德", "龙纪", "大顺", "景福", "乾宁", "光化",
             "天复", "天祐", "天佑")
TANG_EMPER = ("献祖", "懿祖", "太祖", "世祖", "高祖", "太宗", "高宗", "中宗", "睿宗",
              "元宗", "玄宗", "肃宗", "代宗", "德宗", "顺宗", "宪宗", "穆宗", "文宗",
              "武宗", "宣宗", "懿宗", "僖宗", "昭宗", "哀帝", "殇皇帝", "让皇帝",
              "奉天皇帝", "承天皇帝")
TANG_SIG = re.compile(
    r"^[　\s]*(?:" + "|".join(TANG_ERAS + TANG_EMPER) +
    r"|国初|旧制|旧例|凡|右|故事|按：|谨按|驳曰|议曰|其年)")
TANG_BIO = re.compile(r"^[　\s]*[一-龥]{2,12}皇帝讳")
TANG_ROSTER = re.compile(r"^[　\s]*(宰相|使相|丞相)[一二三四五六七八九十百]+人")
TANG_VOL = re.compile(r"^唐会要卷(.+)$")

# 开元礼体例 B：body 区内独立短行（单 token、≤8 字、无句读）判为仪节步骤名。
KY_STEP_BLACKLIST = {"钦定四库全书"}
KY_HEADER = re.compile(r"^[　\s]*大唐开元礼卷([0-9一二三四五六七八九十百]+)")
KY_LI_TAIL = re.compile(r"(吉礼|宾礼|嘉礼|军礼|凶礼|防礼)\s*$")

# 宋会要辑稿体例 C：帝号+年号起手，或裸「X年X月」续纪起手。
SONG_EMPER = ("太祖", "太宗", "真宗", "仁宗", "英宗", "神宗", "哲宗", "徽宗", "钦宗",
              "高宗", "孝宗", "光宗", "宁宗", "理宗", "度宗", "僖祖", "顺祖", "翼祖", "宣祖")
SONG_ERAS = ("建隆", "干德", "开宝", "太平兴国", "雍熙", "端拱", "淳化", "至道", "咸平",
             "景德", "大中祥符", "天禧", "干兴", "天圣", "明道", "景佑", "宝元", "庆历",
             "皇佑", "至和", "嘉佑", "治平", "熙宁", "元丰", "元佑", "绍圣", "元符",
             "崇宁", "大观", "政和", "重和", "宣和", "建炎", "绍兴", "隆兴", "乾道",
             "淳熙", "绍熙", "庆元", "嘉泰", "开禧", "嘉定", "宝庆", "绍定", "端平",
             "嘉熙", "淳佑", "宝佑", "开庆", "景定", "咸淳")
SONG_SIG = re.compile(r"^[　\s]*(?:" + "|".join(SONG_EMPER + SONG_ERAS) + r")")
SONG_BARE = re.compile(r"^[　\s]*[一二三四五六七八九十百]+年[一二三四五六七八九十]+月")
SONG_MARK = re.compile(r"^【[^】]*】$")
SONG_SRC_NOTE = re.compile(r"^《[^》]+》")
SONG_SRC_TAIL = re.compile(r"^以上《")
SONG_TITLE_SHORT = re.compile(r"^[^\s，。；！？、]{1,16}$")

def _strip_date_prefix(text: str, emperors, eras) -> str:
    """剥掉段首帝号、年号、年月前缀（含「元年」「九载」、闰月、无月款）；返回剩余事由短语。"""
    pat = re.compile(
        r"^(?:(?:" + "|".join(emperors + eras) + r")?)[一二三四五六七八九十百千万元]+"
        r"[年载](?:闰)?(?:[一二三四五六七八九十正]+月(?:[一二三四五六七八九十]+日)?)?[，,、]?")
    return pat.sub("", text).strip("，。：；、 ")


_BARE_MONTH = re.compile(r"^[一二三四五六七八九十正]+月(?:[一二三四五六七八九十]+日)?$")
# 剥掉年月后仅剩的发语/文书字，不成立目事由，继续退取次句。
WEAK_REASON = {"敕", "诏", "奏", "表", "议", "按", "令", "制", "诰", "疏"}


def _clause_title(line: str, emperors, eras, weak_prefix=(), max_len: int = 20) -> str:
    """取段首句事由短语：逐句剥掉帝号/年号/年月前缀与发语词，首句剥完非空即用；
    纯月份残句继续退取次句。返回逐字取自原行的短语；全句剥空返回空串，交调用方补位。"""
    compact = "".join(line.split())
    clauses = [c for c in re.split(r"[。！？]", compact) if c]
    for clause in clauses:
        reason = clause
        for w in weak_prefix:
            if reason.startswith(w):
                reason = reason[len(w):].strip("，。：；、")
                break
        reason = _strip_date_prefix(reason, emperors, eras)
        if reason and not _BARE_MONTH.fullmatch(reason) and reason not in WEAK_REASON:
            return reason[:max_len]
    return ""


# 唐会要段首的发语/承接词；作题名时需剥掉，取其后事由短语。
TANG_WEAK_PREFIX = ("旧制", "旧例", "国初", "凡", "右", "故事", "按", "谨按",
                    "驳曰", "议曰", "其年")


def _tang_title(raw: str) -> str:
    return _clause_title(raw, TANG_EMPER, TANG_ERAS, weak_prefix=TANG_WEAK_PREFIX)


def collect_tang_records(lines, book_title):
    """唐会要体例 A：卷X·类名 之下，每个事类段落成一条目。

    起于年号/帝号+事由，止于下一条年月或卷末；title 取段首句事由短语（≤20 字，
    逐字子串），division=类名，subject=卷次。宰相/使相名单是前一帝纪的续行，
    不独立成目；无起手信号的正文续行散条不强切。返回 (rows, unresolved, fallback)。
    """
    rows, unres = [], []
    division = subject = ""
    body_started = False
    for i, raw in enumerate(lines):
        s = raw.strip()
        if not s:
            continue
        vm = TANG_VOL.match(s)
        if vm:
            body_started = True
            subject = "卷" + vm.group(1).strip()
            continue
        if not body_started:
            continue
        if s in ("宋王溥撰", "王溥撰"):
            continue
        if TANG_ROSTER.match(raw):
            continue  # 帝纪续行（宰相/使相名单），不独立成目
        if TANG_SIG.match(raw) or TANG_BIO.match(raw):
            title = _tang_title(raw)
            compact = "".join(raw.split())
            if not title or title not in compact:
                unres.append({"book": book_title, "line": i + 1, "title": "",
                              "reason": "事类段落起手可辨，但首句无干净事由短语可立目"})
                continue
            rows.append({"book": book_title, "division": division, "subject": subject,
                         "title": title, "line": i + 1, "head": _snippet(raw),
                         "_ord": len(rows)})
            continue
        if _is_short_title(s):
            division = s  # 卷内类目短行，继承给后续事类段
    return rows, unres, 0


def collect_kai_records(lines, book_title):
    """大唐开元礼体例 B：卷X·仪名 之下，每个仪节步骤成一条目。

    body 区内独立短行（单 token、≤8 字、无句读）判为仪节；title=仪节名，
    subject=卷次+仪名，head=次行首句片段。目录双列步骤名（多 token）与水印
    「钦定四库全书」不立目。返回 (rows, unresolved, fallback)。
    """
    rows, unres = [], []
    division = subject = yi_name = ""
    body_started = False
    expect_yiming = False
    for i, raw in enumerate(lines):
        s = raw.strip()
        if not s:
            continue
        hm = KY_HEADER.match(s)
        if hm:
            subject = "卷" + hm.group(1)
            if "撰" in s:
                body_started = True
                lm = KY_LI_TAIL.search(s)
                if lm:
                    division = "凶礼" if lm.group(1) == "防礼" else lm.group(1)
                yi_name = ""
                expect_yiming = True
            continue
        if not body_started:
            continue
        toks = [t for t in re.split(r"[　\s]+", s) if t]
        lm = KY_LI.match(s)
        if lm:
            division = "凶礼" if lm.group(1) == "防礼" else lm.group(1)
            continue  # 独立礼名行只更新五礼归属，不作仪名
        if expect_yiming:
            # 卷首题下第一条短行记为仪名（父级），不立条目
            yi_name = s
            expect_yiming = False
            continue
        if len(toks) >= 2:
            continue  # 目录双列步骤名，非正文仪节
        tok = toks[0]
        if tok in KY_STEP_BLACKLIST:
            continue
        if len(tok) < 2 or len(tok) > 8 or PUNCT.search(tok) or tok.startswith("右"):
            continue  # 长句正文 / OCR 残片 / 「右…」案语，非仪节短名
        nxt = _next_nonblank(lines, i)
        head = "" if (KY_HEADER.match(nxt) or KY_LI_TAIL.match(nxt)) else _snippet(nxt)
        rows.append({"book": book_title, "division": division,
                     "subject": (subject + " " + yi_name).strip(),
                     "title": tok, "line": i + 1, "head": head, "_ord": len(rows)})
    return rows, unres, 0


def collect_song_records(lines, book_title):
    """宋会要辑稿体例 C：门类·事目 之下，每个「XX年」记事成一条目。

    起于门类下的帝号/年号或裸「X年X月」条，止于下一条；题名断简时以门类+年号
    补位，置信降 medium（计入 fallback）。源注《…》、辑佚尾注「以上《…》」、
    【宋会要】标记不独立成目。返回 (rows, unresolved, fallback)。
    """
    rows, unres = [], []
    division = subject = parent = ""
    fallback = 0
    for i, raw in enumerate(lines):
        s = raw.strip()
        if not s:
            continue
        hm = SH_HEADER.match(s)
        if hm:
            subject = hm.group(1).strip()
            division = re.sub(r"[一二三四五六七八九十百]+○?$", "", subject)
            continue
        im = SH_INLINE.match(s)
        if im:
            division, subject, parent = im.group(1), im.group(2), _clean_song_title(im.group(3))
            continue
        if SONG_MARK.match(s) or SONG_SRC_NOTE.match(s) or SONG_SRC_TAIL.match(s):
            continue
        if SONG_TITLE_SHORT.match(s):
            parent = s  # 卷内事目短行，继承给后续记事条
            continue
        if not (SONG_SIG.match(raw) or SONG_BARE.match(raw)):
            continue
        title = _clause_title(raw, SONG_EMPER, SONG_ERAS)
        compact = "".join(raw.split())
        if not title or title not in compact:
            # 题名断简：门类+年号补位，置信降 medium
            era_m = re.search(r"(?:" + "|".join(SONG_ERAS) + r")[^，。：；]*", compact)
            title = (division or subject) + ("·" + era_m.group(0) if era_m else "")
            fallback += 1
        rows.append({"book": book_title, "division": division, "subject": subject,
                     "title": title, "line": i + 1, "head": _snippet(raw),
                     "_ord": len(rows)})
    return rows, unres, fallback


DEDICATED_COLLECTORS = {
    "tanghuiyao": collect_tang_records,
    "kaiyuanli": collect_kai_records,
    "songhuiyao": collect_song_records,
}


def collect_records(kind, lines, book_title):
    """条目级二次切分：在既有门类/细目父级之下，把可独立引用的条例/记事逐条成目。

    只覆盖通典、文献通考、明会典三部；其余政书体例无清晰条例起手，不强切。
    返回 (record_rows, unresolved)。父级类目或卷次取不到的候选进 unresolved。
    """
    rows, unres = [], []
    division = subject = parent = ""

    def emit(i, s):
        title = parent or subject or division
        if not title:
            unres.append({"book": book_title, "line": i + 1, "title": "",
                          "reason": "条例行位于首个门类/细目之前，父级类目与卷次均缺失"})
            return
        rows.append({"book": book_title, "division": division, "subject": subject,
                     "title": title, "line": i + 1, "head": _snippet(s), "_ord": len(rows)})

    if kind == "tongkao":
        for i, raw in enumerate(lines):
            s = raw.strip()
            if not s:
                continue
            vm = TK_VOL.match(s)
            if vm:
                subject = "卷" + vm.group(1)
                division = re.sub(r"[一二三四五六七八九十]+$", "", vm.group(2).strip())
                parent = ""
                continue
            sm = TK_SUB.match(s)
            if sm:
                parent = sm.group(1).strip()
                continue
            if _is_record_line(s):
                emit(i, s)
    elif kind == "tongdian":
        for i, raw in enumerate(lines):
            s = raw.strip()
            if not s:
                continue
            bm = TD_BANNER.match(s)
            if bm:
                division = bm.group(1) + "典"
                continue
            vm = TD_VOL.match(s)
            if vm:
                subject = vm.group(2).strip() or ("卷" + vm.group(1))
                if not division:
                    division = subject[:2]
                continue
            tokens = [t for t in re.split(r"[　\s]+", s) if t]
            tokens = [t for t in tokens if t not in DYNASTY_TOKENS and len(t) > 1]
            clean = [t for t in tokens if len(t) <= 6 and not PUNCT.search(t)]
            if clean:
                parent = " ".join(clean)
                continue
            if _is_record_line(s):
                emit(i, s)
    elif kind == "minghuidian":
        for i, raw in enumerate(lines):
            s = raw.strip()
            if not s:
                continue
            vm = MD_VOL.match(s)
            if vm:
                subject = "卷" + vm.group(1).strip()
                continue
            if s in MD_WATERMARK:
                continue
            bm = MD_BU.match(s)
            if bm and len(s) <= 6:
                division = bm.group(1)
                continue
            is_office = bool(MD_SUFFIX.search(s)) and len(s) <= 10
            is_section = s in MD_SECTION_WORDS
            if _is_short_title(s) and (is_office or is_section):
                parent = s
                continue
            if _is_record_line(s):
                emit(i, s)
    return rows, unres


PARSERS = {
    "tongdian": parse_tongdian,
    "tongkao": parse_tongkao,
    "tanghuiyao": parse_tanghuiyao,
    "minghuidian": parse_minghuidian,
    "kaiyuanli": parse_kaiyuanli,
    "songhuiyao": parse_songhuiyao,
}


def collect():
    """重算全部索引产物；返回 (entries_rows, unresolved, meta)。纯函数，不落盘。

    phase1＝既有门类/细目行（前缀保持不变）；phase2＝条目级条例/记事行，追加在后。
    """
    phase1, phase2, phase3, all_unres = [], [], [], []
    per_book = {}
    sources = {}
    for cfg in BOOKS:
        path = os.path.join(BOOKS_DIR, cfg["file"])
        raw = open(path, "rb").read()
        text = raw.decode("utf-8")
        lines = text.splitlines()
        rows, unres, untitled = PARSERS[cfg["kind"]](lines, cfg["title"])
        rec_rows, rec_unres = collect_records(cfg["kind"], lines, cfg["title"])
        # 三书专用体例采集器（事类段落 / 仪节步骤 / 辑佚残目），追加在条例级之后。
        ded_rows, ded_unres, ded_fallback = [], [], 0
        if cfg["kind"] in DEDICATED_COLLECTORS:
            ded_rows, ded_unres, ded_fallback = DEDICATED_COLLECTORS[cfg["kind"]](
                lines, cfg["title"])

        # 回源校验：line 必须落在底本行号区间且原行非空；失配登记 unresolved。
        anchor_bad = 0
        anchored = []
        for r in rows:
            ln = r["line"]
            if ln < 1 or ln > len(lines) or not lines[ln - 1].strip():
                anchor_bad += 1
                all_unres.append({"book": cfg["title"], "line": ln, "title": r["title"],
                                  "reason": "锚点行号越界或原行为空，无法回查原句"})
                continue
            anchored.append(r)
        anchored_rec = []
        for r in rec_rows:
            ln = r["line"]
            if ln < 1 or ln > len(lines) or not lines[ln - 1].strip():
                anchor_bad += 1
                all_unres.append({"book": cfg["title"], "line": ln, "title": r["title"],
                                  "reason": "条目级锚点行号越界或原行为空，无法回查原句"})
                continue
            anchored_rec.append(r)
        anchored_ded = []
        for r in ded_rows:
            ln = r["line"]
            if ln < 1 or ln > len(lines) or not lines[ln - 1].strip():
                anchor_bad += 1
                all_unres.append({"book": cfg["title"], "line": ln, "title": r["title"],
                                  "reason": "条目级锚点行号越界或原行为空，无法回查原句"})
                continue
            anchored_ded.append(r)

        phase1.extend(anchored)
        phase2.extend(anchored_rec)
        phase3.extend(anchored_ded)
        all_unres.extend(unres)
        all_unres.extend(rec_unres)
        all_unres.extend(ded_unres)

        domain_hits = {k: 0 for k in DOMAIN_PATTERNS}
        nonempty = 0
        for ln in lines:
            if not ln.strip():
                continue
            nonempty += 1
            for k, pat in DOMAIN_PATTERNS.items():
                if pat.search(ln):
                    domain_hits[k] += 1
        per_book[cfg["title"]] = {
            "file": cfg["file"],
            "indexed": len(anchored) + len(anchored_rec) + len(anchored_ded),
            "header_level": len(anchored),
            "record_level": len(anchored_rec),
            "dedicated_level": len(anchored_ded),
            "untitled_lines": untitled,
            "unresolved": sum(1 for u in unres if u["book"] == cfg["title"]) + len(ded_unres),
            "anchor_bad": anchor_bad,
            "fallback_medium": ded_fallback,
            "nonempty_lines": nonempty,
            "domains": domain_hits,
            "source_sha256": _sha256_bytes(raw),
        }
        sources[cfg["file"]] = {
            "bytes": len(raw),
            "chars": sum(1 for c in text if not c.isspace()),
            "lines": nonempty,
            "sha256": _sha256_bytes(raw),
        }
    order = {cfg["title"]: idx for idx, cfg in enumerate(BOOKS)}
    phase1.sort(key=lambda r: (order[r["book"]], r["line"], r["_ord"]))
    phase2.sort(key=lambda r: (order[r["book"]], r["line"], r["_ord"]))
    phase3.sort(key=lambda r: (order[r["book"]], r["line"], r["_ord"]))
    # 追加式保全：既有 phase1/phase2 行相对顺序不动，专用体例新行统一追加在末尾。
    all_rows = phase1 + phase2 + phase3
    all_unres.sort(key=lambda u: (u["book"], u["line"], u["title"]))
    meta = {"per_book": per_book, "sources": sources, "total": len(all_rows)}
    return all_rows, all_unres, meta


def render_entries(rows):
    header = "book\tdivision\tsubject\ttitle\tline\thead\n"
    body = "".join(
        "\t".join(_esc(r[c]) for c in ("book", "division", "subject", "title", "line", "head")) + "\n"
        for r in rows
    )
    return (header + body).encode("utf-8")


def render_unresolved(unres):
    header = "# book\tline\ttitle\treason\n"
    body = "".join(
        "\t".join([_esc(u["book"]), str(u["line"]), _esc(u["title"]), _esc(u["reason"])]) + "\n"
        for u in unres
    )
    return (header + body).encode("utf-8")


def render_index(meta, entries_bytes, unresolved_bytes):
    files = {
        "entries.tsv": {
            "rows": meta["total"],
            "bytes": len(entries_bytes),
            "sha256": _sha256_bytes(entries_bytes),
        },
        "_unresolved.tsv": {
            "rows": len(meta["per_book"]) and sum(
                meta["per_book"][b]["unresolved"] for b in meta["per_book"]),
            "bytes": len(unresolved_bytes),
            "sha256": _sha256_bytes(unresolved_bytes),
        },
    }
    doc = {
        "layer": "dianzhang-index",
        "schemaVersion": 1,
        "note": "由六部政书底本派生的只读典章条目索引；只收有明确门类或小题的条目，无标题散条不入索引（见 untitled_lines）。line 为底本 1-based 物理行号，head 为条目首句前 24 个非空白字符，可回查原行。",
        "schema": {
            "entries.tsv": "book 书名；division 门类（通典九门/通考二十四考/会要目/明会典六部/开元礼五礼/辑稿门类）；subject 细目（卷次或类名）；title 条目小题；line 回源行号；head 条目首句片段。",
            "granularity": "通典收卷内细目；文献通考收○小题与独立短行；唐会要/明会典收目与衙门短名；开元礼收仪名；宋会要辑稿收卷次锚与小题（含辑者拟题）。条目级：唐会要按事类段落、开元礼按仪节步骤、辑稿按帝号/门类·事目记事切片；辑稿题名断简以门类+年号补位，置信 medium（fallback_medium 计数）。六书体例不一，分级口径见 build-dianzhang-index.py docstring。",
            "unresolved.tsv": "book 书名；line 底本行号；title 候选题名；reason 未立目的具体原因（不含「待人工」）。",
            "domains": "guanzhi 官制 / lizhi 礼制 / bingzhi 兵制 / xinglv 刑律，均为行级启发式抽样，互不排斥，仅给量级。",
        },
        "sources": meta["sources"],
        "files": files,
        "totals": {
            "books": len(BOOKS),
            "entries": meta["total"],
            "by_book": {b: meta["per_book"][b]["indexed"] for b in meta["per_book"]},
            "record_level": {b: meta["per_book"][b]["record_level"] for b in meta["per_book"]},
            "untitled_lines": {b: meta["per_book"][b]["untitled_lines"] for b in meta["per_book"]},
            "anchor_bad": {b: meta["per_book"][b]["anchor_bad"] for b in meta["per_book"]},
            "unresolved": {b: meta["per_book"][b]["unresolved"] for b in meta["per_book"]},
            "fallback_medium": {b: meta["per_book"][b]["fallback_medium"] for b in meta["per_book"]},
            "domains": {b: meta["per_book"][b]["domains"] for b in meta["per_book"]},
        },
    }
    return (json.dumps(doc, ensure_ascii=False, indent=1, sort_keys=False) + "\n").encode("utf-8")


def _existing_sha(path):
    if not os.path.exists(path):
        return None, 0
    raw = open(path, "rb").read()
    return _sha256_bytes(raw), len(raw)


def cmd_update():
    rows, unres, meta = collect()
    entries_bytes = render_entries(rows)
    unresolved_bytes = render_unresolved(unres)
    index_bytes = render_index(meta, entries_bytes, unresolved_bytes)
    os.makedirs(LEX_DIR, exist_ok=True)
    with open(ENTRIES_TSV, "wb") as f:
        f.write(entries_bytes)
    with open(UNRESOLVED_TSV, "wb") as f:
        f.write(unresolved_bytes)
    with open(INDEX_JSON, "wb") as f:
        f.write(index_bytes)
    print("DIANZHANG-INDEX: UPDATE（条目 %d / 六部 %s）" % (
        meta["total"],
        " / ".join("%s %d" % (b, meta["per_book"][b]["indexed"]) for b in meta["per_book"])))
    return 0


def cmd_check():
    rows, unres, meta = collect()
    entries_bytes = render_entries(rows)
    unresolved_bytes = render_unresolved(unres)
    index_bytes = render_index(meta, entries_bytes, unresolved_bytes)
    problems = []
    for path, fresh in ((ENTRIES_TSV, entries_bytes), (UNRESOLVED_TSV, unresolved_bytes),
                        (INDEX_JSON, index_bytes)):
        old_sha, old_len = _existing_sha(path)
        if old_sha is None:
            problems.append("%s：产物缺失" % os.path.basename(path))
        elif old_sha != _sha256_bytes(fresh):
            problems.append("%s：产物与重算不一致（%d B）" % (os.path.basename(path), old_len))
    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("DIANZHANG-INDEX: FAIL（条目 %d）" % meta["total"])
        return 1
    print("DIANZHANG-INDEX: OK（条目 %d / 六部 %s）" % (
        meta["total"],
        " / ".join("%s %d" % (b, meta["per_book"][b]["indexed"]) for b in meta["per_book"])))
    return 0


if __name__ == "__main__":
    mode = sys.argv[1] if len(sys.argv) > 1 else "--update"
    if mode == "--check":
        sys.exit(cmd_check())
    sys.exit(cmd_update())
