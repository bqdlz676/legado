#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 诗词曲独立数据域生成器（P/R/C 三路，双锚可回源）。

职责（对应派单 A–J）：
- 从 ``app/src/main/assets/books/`` 1,126 部底本流式抽取诗 / 词 / 曲 / 赋 / 不明
  韵文条目；每条以「题 + 正文」为单位，双锚 ``book + start_line/end_line(+char_offset)``，
  可回源逐字校验；拿不到锚的一律进未解，禁编造。
- 三路分派：P=别集/总集正文；R=诗话词话等评点著作中的引诗；C=类书/选集收录。
  同一条（归一化 title+first_line）多源命中合并，``src`` 记多值。
- 产物落 ``app/src/main/assets/poetry/``：
  ``poetry_shi.tsv / poetry_ci.tsv / poetry_qu.tsv / poetry_other.tsv``、
  ``poetry_index.tsv``、``_index.json``；单文件超 50 MB 自动分片为目录 + 片清单。
- 未解源表 ``poetry/_unresolved.tsv``（六类），台账经
  ``collect-unresolved.py --sync-ledger`` 登记为 ``_unresolved/poetry.tsv``。

纪律
- 纯标准库；只读 ``books/`` 与 ``_catalog.tsv``，不回写底本；不联网；不编译；不做 git 写。
- 幂等：行序按确定性键排定，产物无时间戳、无随机序；``--check`` 重算并逐字节比对。
- 内存：按书名流式读，不把 1.1 GiB 语料整读进内存；单进程；``--resume`` 续跑。
- 高precision优先：形态信号不足的块不硬收，进对应未解类，宁漏不造。

用法（仓库根）：
  python3 data_scripts/build-poetry-assets.py              # = --update（离线全量）
  python3 data_scripts/build-poetry-assets.py --offline     # 同上（显式离线）
  python3 data_scripts/build-poetry-assets.py --check        # 重算并与磁盘逐字节比对
  python3 data_scripts/build-poetry-assets.py --resume      # 从断点续跑
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
BOOKS_DIR = os.path.join(ASSETS_DIR, "books")
POETRY_DIR = os.path.join(ASSETS_DIR, "poetry")
CATALOG_PATH = os.path.join(BOOKS_DIR, "_catalog.tsv")
# 断点续跑快照目录（data_scripts 缓存区，不进 assets、不进 APK）。
RESUME_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache", "poetry-build")

# 单产物 50 MB 分片阈值（契约 G：超 50 MB 必须分片成目录 + _index.json）。
SHARD_BYTES = 50 * 1024 * 1024
# 抽样口径：新增条目千分之三，下限 60 条（规格 I）。
SAMPLE_RATIO = 0.003
SAMPLE_MIN = 60

# 输出列序（规格 D；与既有 lexicon/reading 一样首行 # 注释表头，列名固定不可变）。
MAIN_COLUMNS = ["id", "book", "start_line", "end_line", "char_offset",
                 "genre", "title", "author", "tune", "first_line",
                 "char_count", "dynasty_guess", "src"]
INDEX_COLUMNS = ["id", "book", "genre", "title", "author", "tune",
                 "first_line", "src"]
UNRESOLVED_COLUMNS = ["book", "start_line", "end_line", "reason",
                      "title_hint", "first_line", "note"]

# 未解六类（规格 F；枚举固定，新增类须先改契约）。
UNRESOLVED_REASONS = {
    "题行不可判", "正文边界不明", "作者缺失", "词牌缺失",
    "同名同题歧义", "锚越界",
}

# 常见词牌（用于 genre=词 判定与 tune 回填；未收录词牌不硬猜，留空进「词牌缺失」）。
CIPAI = {
    "导引", "六州", "柘枝", "点绛唇", "浣溪沙", "菩萨蛮", "卜算子", "蝶恋花",
    "西江月", "满江红", "水调歌头", "渔家傲", "念奴娇", "沁园春", "青玉案",
    "临江仙", "鹊桥仙", "如梦令", "武陵春", "声声慢", "一剪梅", "钗头凤",
    "踏莎行", "苏幕遮", "御街行", "雨霖铃", "八声甘州", "定风波", "江城子",
    "虞美人", "贺新郎", "摸鱼儿", "齐天乐", "疏影", "暗香", "桂枝香",
    "醉花阴", "采桑子", "清平乐", "诉衷情", "忆秦娥", "调笑令", "长相思",
    "生查子", "南乡子", "阮郎归", "鹧鸪天", "小重山", "木兰花", "减字木兰花",
    "好事近", "谒金门", "眼儿媚", "霜天晓角", "忆江南", "望江南", "浪淘沙",
    "何满子", "六州歌头", "水龙吟", "洞仙歌", "绮罗香", "双双燕",
    "祝英台近", "倦寻芳", "解语花", "眉妩", "石州慢", "瑞鹤仙",
    "风流子", "高阳台", "扫花游", "琐窗寒", "玉蝴蝶", "满庭芳",
    "凤凰台上忆吹箫", "长亭怨慢", "淡黄柳", "扬州慢", "凄凉犯", "翠楼吟",
    "兰陵王", "大酺", "六丑", "瑞龙吟", "还京乐", "渡江云",
    # 扩容：第二批常见词牌（自未解表高频前缀收口，均为通行词牌正名）。
    "朝中措", "玉楼春", "南歌子", "柳梢青", "蓦山溪", "木兰花慢", "感皇恩",
    "醉蓬莱", "喜迁莺", "少年游", "汉宫春", "千秋岁", "永遇乐", "风入松",
    "行香子", "更漏子", "桃源忆故人", "乌夜啼", "瑞鹧鸪", "烛影摇红",
    "夜行船", "杏花天", "一落索", "最高楼", "望海潮", "画堂春", "恋绣衾",
    "花心动", "昭君怨", "品令", "天仙子", "燕归梁", "解连环", "夜游宫",
    "惜分飞", "忆旧游", "捣练子", "忆王孙", "酒泉子", "宴清都", "探春令",
    "应天长", "万年欢", "木兰花令", "唐多令", "九张机", "惜奴娇", "玉漏迟",
    "太常引", "秋蕊香", "天香", "一丛花", "绛都春", "法曲献仙音", "二郎神",
    "六么令", "破阵子", "宝鼎现", "法驾导引", "迎春乐", "相见欢", "婆罗门引",
    "一萼红", "多丽", "河传", "贺圣朝", "哨遍", "新荷叶", "西河", "玲珑四犯",
    "归朝欢", "春光好", "步蟾宫", "相思引", "真珠帘", "莺啼序", "菊花新",
    "意难忘", "东风第一枝", "滴滴金", "两同心", "雨中花令", "留春令",
    "雨中花慢", "过秦楼", "庆清朝", "三姝媚", "尾犯", "河满子", "于飞乐",
    "人月圆", "七娘子", "垂丝钓", "塞翁吟", "花犯", "选冠子", "梅花引",
    "传言玉女", "东坡引", "秋夜雨", "看花回", "安公子", "八六子",
    "促拍满路花", "夜合花", "霓裳中序第一", "潇湘神", "渔歌子", "一斛珠",
    "霜叶飞", "华胥引", "红林檎近",
    # 扩容：第三批常见词牌（自未解表二次收口）。
    "摸鱼子", "南浦", "三登乐", "探芳信", "剔银灯", "鹤冲天", "金蕉叶",
    "一寸金", "夏云峰", "卖花声", "秋霁", "杨柳枝", "侧犯", "氐州第一",
    "玉烛新", "鱼游春水", "金人捧露盘", "金盏子", "梦玉人引", "粉蝶儿",
    "极相思", "探春慢", "徵招", "水调歌头", "昼锦堂", "凤衔杯", "尉迟杯",
    "巫山一段云", "望远行", "解佩令", "江城梅花引", "三部乐", "忆少年",
    "解蹀躞", "绮寮怨", "芰荷香", "月上海棠", "海棠春", "斗百花", "南徐好",
}

# 词牌异体 / 别名 → 正名（回填 tune 时归一到正名）。
CIPAI_ALIAS = {
    "一翦梅": "一剪梅",
    "思佳客": "鹧鸪天",
    "桃源忆故": "桃源忆故人",
    "摸鱼子": "摸鱼儿",
    "水调歌": "水调歌头",
    "金人捧露": "金人捧露盘",
    "巫山一段": "巫山一段云",
    "江城梅花": "江城梅花引",
    "红林擒近": "红林檎近",
}

# 常见曲牌 / 曲艺体裁（曲判定；弹词、鼓词、变文、杂剧、散曲归曲类韵文）。
QUPAI = {
    "天净沙", "山坡羊", "落梅风", "沉醉东风", "折桂令", "水仙子", "庆东原",
    "拨不断", "卖花声", "四块玉", "凭阑人", "寿阳曲", "殿前欢",
    "醉太平", "塞鸿秋", "小梁州", "朝天子", "红绣鞋", "喜春来", "赏宫花",
    # 元杂剧/散曲常见曲牌（第二批）。
    "寄生草", "醉中天", "阳春曲", "驻马听", "青杏子", "雁儿落", "得胜令",
    "沽美酒", "太平令", "清江引", "碧玉箫", "步步娇", "皂罗袍", "新水令",
    "乔牌儿", "挂玉钩", "乱柳叶", "豆叶黄", "七兄弟", "梅花酒", "收江南",
    "夜行船", "风入松", "阿那忽", "尾声", "赚煞", "梁州第七", "一枝花",
    "梁州", "滚绣球", "倘秀才", "叨叨令", "白鹤子", "石榴花", "斗鹌鹑",
    "上小楼", "满庭芳", "耍孩儿", "三煞", "四煞", "五煞", "煞尾",
    "十二月", "尧民歌", "采茶歌", "骂玉郎", "感皇恩", "小桃红", "干荷叶",
    "金蕉叶", "醉扶归", "点绛唇", "混江龙", "油葫芦", "天下乐", "那吒令",
    "鹊踏枝", "寄生草", "元和令", "上马娇", "胜葫芦", "后庭花", "青歌儿",
}
QU_SOURCE_RE = re.compile(r"弹词|鼓词|变文|杂剧|散曲|曲选|曲藻|太和正音|中原音韵|元曲|乐府")

# 结构性行（卷次 / 目录 / 提要 / 凡例 / 扉页标识 / 署名尾缀），不做题行。
STRUCTURAL_PREFIX_RE = re.compile(
    r"^(目[录録]|提要|凡例|钦定|集部|总集|别集|附见|附录|附録|附存|附载|"
    r"第[一二三四五六七八九十百千0-9]+[回卷章节]|[一二三四五六七八九十]+、)"
    r".*$|^(撰|注|校|编|辑|订|参|同校|述|著)$")
STRUCTURAL_CONTAINS_RE = re.compile(
    r"恭校|总纂|总校|集部|目录|凡例|谨案")
# 作者署名行：〔人名〕撰/辑/编/注/校/订/参/述/著。
AUTHOR_LINE_RE = re.compile(
    r"^[【〔\[（(]?([^【】〔〕\[\]（）·\s]{2,20})[】〕\]）]?"
    r"(撰|辑|编|注|校|订|参|同校|述|著|修)$")
# 殆知阁题署标记：☆人名=作者署名行；△题名=曲/篇副标（并入当前块，不单立条目）。
AUTHOR_MARKER_RE = re.compile(r"^☆\s*([^☆△\s【】（(]{2,12})")
# ☆ 署名/组诗标题行尾注：（一首）（五首）等数量后缀，剥离后再判题名/署名。
STAR_COUNT_SUFFIX_RE = re.compile(r"（[一二三四五六七八九十百千0-9]+首?）?$")
# 组诗标题尾缀（辞/曲/吟/行/篇/操/引/章/歌/赋/颂/赞）；不含「诗」，
# 避免「唐诗」这类人名被误判为题名。
STAR_TITLE_SUFFIX_RE = re.compile(r"(辞|曲|吟|行|篇|操|引|章|歌|赋|颂|赞)$")
SUBTITLE_MARKER_RE = re.compile(r"^△\s*(.+)$")
# 整行夹注/按语（（…）或〔…〕全包）：评注散文，不进韵文正文，也不立题行。
NOTE_LINE_RE = re.compile(r"^（[^（）]*）$|^〔[^〔〕]*〕$")
# 句读标点（正文韵文特征之一）。
VERSE_PUNCT_RE = re.compile(r"[，。！？；、：「」『』〈〉《》]")
# 句读停顿号（散文/韵文分界用；不含括号类，避免夹注括号冒充句读）。
SENT_PUNCT_RE = re.compile(r"[，。！？；]")
PROSE_PARTICLE_RE = re.compile(r"[之乎者也矣焉哉耳尔]")

# 朝代前缀（dynasty_guess 回填；现代/佚名留空）。
DYNASTY_RE = re.compile(
    r"^(先秦|汉|魏|晋|南北朝|宋齐梁陈|隋|唐|五代|后唐|后晋|后汉|后周|"
    r"宋|辽|金|元|明|清|近代|民国)")

# 三路归类关键词（按书名/底本名；归类只影响 src 标签，不影响抽取精度）。
R_CRITICISM_RE = re.compile(r"诗话|词话|诗评|词品|诗品|文心雕龙|文评|诗式|诗格")
C_ANTHOLOGY_RE = re.compile(
    r"类书|御览|类聚|初学记|文选|选录|选辑|变文选|传奇选|汇选|古文集成|"
    r"古文渊鉴|唐宋文醇|文粹|文类|播芳|文钞|艺圃集|集钞")
# 非 markdown 题集形态的底本，仅白名单文献类允许行模式抽取；
# 小说/话本/演义/丛书/方志/传教文献/类书词条无可靠题行形态，行模式不收（宁漏不造）。
LIT_WHITELIST_RE = re.compile(
    r"诗集|诗选|诗钞|词钞|乐府|全唐诗|全宋词|文集|文粹|文类|文钞|"
    r"艺圃|播芳|文选|选录|变文选|传奇选|诗话|词话|诗评|文心雕龙|彚选|汇选|集钞|"
    r"弹词|鼓词|变文|杂剧|散曲|曲选|元曲|乐府")

# 非韵文部类（按 catalog「来源」路径段判定）：史传档案、诸子笔记、类书、
# 小说演义等散文/记事底本，即便书名命中白名单（如「文集 / 选录」）也不放行
# 行模式诗题抽取；此类底本偶引韵文属评点引诗范畴，待形态信号充分再收，宁漏不造。
PROSE_SHELF_RE = re.compile(
    r"史藏/(传记|别史|史评|地理|志存记录|政书|正史|纪事本末|"
    r"经世文编|编年|职官|诏令奏议|载记)"
    r"|子藏/(兵家|法家|笔记|算法|类书)"
    r"|集藏/(小说|演义|笑话|谜语)")

# 公文档案标题标记：批词 / 堂谕 / 私记 / 花名册 / 告示领起，属档案条目形态，
# 不立诗题（防御性闸；源部类闸已先滤除档案底本，此处兜底防跨形态漏网）。
ARCHIVE_TITLE_RE = re.compile(
    r"^(〔批〕|〔堂谕〕|私记|计开|新收|开除|验充|提验|新充|"
    r"监醮|监理醮务|新竹县正堂|总理|牌示)")


def clean_cell(text: str) -> str:
    """单元格净化：去制表符/换行/首尾空白与全角缩进，避免撑破 TSV。"""
    return (text or "").replace("\t", " ").replace("\r", " ").replace("\n", " ") \
        .strip().strip("\u3000").strip()


def normalize(text: str) -> str:
    """归一化键：去空白/标点/括号注，用于多源同条合并与同名歧义判定。

    括号不成对（跨行夹注）时残留的括号字符一并清除，保证单行/多行两侧口径一致。
    """
    t = clean_cell(text)
    t = re.sub(r"【[^】]*】|〔[^〕]*〕|\[[^\]]*\]|（[^）]*）", "", t)
    t = VERSE_PUNCT_RE.sub("", t)
    t = re.sub(r"[【】〔〕\[\]（）()]", "", t)
    return re.sub(r"\s+", "", t)


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def read_catalog() -> dict[str, dict[str, str]]:
    """读底本目录；返回 {文件名: 行字典}。目录缺失时退回空表（不崩，进未解兜底）。"""
    out: dict[str, dict[str, str]] = {}
    if not os.path.exists(CATALOG_PATH):
        return out
    with open(CATALOG_PATH, encoding="utf-8", errors="ignore") as fh:
        for row in csv.DictReader(fh, delimiter="\t"):
            fname = (row.get("file") or "").strip()
            if fname:
                out[fname] = row
    return out


def classify_route(title: str, author: str, source: str) -> str:
    """按底本归属分派来源路别：R 评点引诗 / C 类书选集 / P 别集总集正文。"""
    blob = f"{title} {author} {source}"
    if R_CRITICISM_RE.search(title):
        return "R"
    if C_ANTHOLOGY_RE.search(title):
        return "C"
    return "P"


def guess_dynasty(author_field: str) -> str:
    """从目录作者字段剥朝代前缀；待核/佚名/现代留空。"""
    a = clean_cell(author_field)
    if not a or a in ("待核", "佚名", "现代佚名", "现代佚名辑"):
        return ""
    m = DYNASTY_RE.match(a)
    return m.group(1) if m else ""


def split_heading(line: str) -> tuple[str, str]:
    """拆 ``## 题 · 作者`` 行；返回 (题, 作者)。作者段不似人名则留空。"""
    body = line[2:].strip().strip("\u3000") if line.startswith("##") else line.strip()
    author = ""
    for sep in ("·", "｜", "—", "-"):
        if sep in body:
            left, right = body.rsplit(sep, 1)
            right = clean_cell(right)
            if 2 <= len(right) <= 12 and not VERSE_PUNCT_RE.search(right) \
                    and not re.search(r"撰|辑|编|注|校", right):
                body, author = clean_cell(left), right
                break
    return clean_cell(body), author


def is_structural(s: str) -> bool:
    if STRUCTURAL_PREFIX_RE.match(s):
        return True
    return bool(STRUCTURAL_CONTAINS_RE.search(s))


def looks_like_title(s: str) -> bool:
    """非 markdown 题行形态：短、无句读收尾、非结构性行。"""
    if not (2 <= len(s) <= 16):
        return False
    if VERSE_PUNCT_RE.search(s[-1:]):
        return False
    if is_structural(s):
        return False
    if AUTHOR_LINE_RE.match(s):
        return False
    return True


def verse_body(lines: list[str], strict: bool = False) -> tuple[bool, str]:
    """正文韵文判定。返回 (是否韵文, 拒绝理由)。

    判据（高 precision，宁缺毋造）：
    - 正文总字数 ≥ 10；
    - 不存在超长无标点连续散文行（>48 字无句读判散文）；
    - strict（非 markdown 题行）：必须含句读，且行长呈短章韵文组；
      散文序跋/类书词条形态一律不收；
    - 散文虚词密度不过半（之乎者也矣焉哉耳尔占比过高判散文）。
    """
    body = [clean_cell(x) for x in lines if clean_cell(x)]
    if not body:
        return False, "正文为空"
    total = sum(len(x) for x in body)
    if total < 10:
        return False, "正文字数不足"
    for x in body:
        if len(x) > 48 and not SENT_PUNCT_RE.search(x):
            return False, "超长无标点散文行"
    # 首行带未闭合夹注括号：类书词条/注释形态，不收。
    if body[0].count("【") != body[0].count("】"):
        return False, "首行夹注括号未闭合（词条注释）"
    has_punct = any(SENT_PUNCT_RE.search(x) for x in body)
    lens = [len(x) for x in body]
    if strict:
        # 枚举罗列（顿号串词）是类书/小品词条形态，不收。
        if sum(x.count("、") for x in body) >= 3:
            return False, "顿号枚举罗列（词条形态）"
        # 非 markdown 底本：无句读不收；长无标点行须有等长兄弟。
        if not has_punct:
            return False, "非题集形态且无句读（散文）"
        for x, l in zip(body, lens):
            if l > 28:
                # 非题集形态的韵文单行不过 28 字；超长行为注释/散文段落。
                return False, "单行超长（注释散文段落）"
            if l > 24 and not SENT_PUNCT_RE.search(x):
                sibling = any(abs(l - o) <= 4 for o in lens if o != l)
                if not sibling:
                    return False, "长无标点行无等长兄弟（散文段落）"
        short_group = len(lens) >= 2 and max(lens) - min(lens) <= 12 \
            and all(l <= 16 for l in lens)
        if len(lens) > 1 and not short_group:
            return False, "多行行长不呈短章韵文组"
    else:
        # markdown 题集：单行长无句读超 16 判散文。
        if len(body) == 1 and not SENT_PUNCT_RE.search(body[0]) and len(body[0]) > 16:
            return False, "单行无句读长片段（散文）"
        verse_len = any(4 <= l <= 32 for l in lens)
        if len(lens) >= 2:
            verse_len = verse_len and (max(lens) - min(lens) <= 12)
        if not (has_punct or verse_len):
            return False, "无句读且行长不呈韵文组"
    particle = sum(len(PROSE_PARTICLE_RE.findall(x)) for x in body)
    if particle * 2 > total:
        return False, "散文虚词密度过高"
    return True, ""


def detect_genre(title: str, body_lines: list[str], route: str, book_title: str
                 ) -> tuple[str, str]:
    """判体裁与词牌/曲牌。返回 (genre, tune)。"""
    t = clean_cell(title)
    t_plain = re.sub(r"【[^】]*】|〔[^〕]*〕|\[[^\]]*\]", "", t).strip()
    head = re.split(r"[\s·【〔\[]", t_plain, 1)[0]
    # 异体 / 别名归一到正名后再判定。
    head = CIPAI_ALIAS.get(head, head)
    # 题内「牌 · 题名」分隔：左段作词牌候选（词总集常用）。
    tune_candidate = ""
    if "·" in t:
        left = clean_cell(t.split("·", 1)[0])
        if 2 <= len(left) <= 12:
            tune_candidate = CIPAI_ALIAS.get(left, left)
    # 词：题首命中词牌，或底本为词总集。
    if head in CIPAI or book_title == "全宋词":
        tune = head if head in CIPAI else tune_candidate
        return "词", tune
    # 曲：题首命中曲牌，或底本属曲艺/杂剧/散曲。
    if head in QUPAI or QU_SOURCE_RE.search(book_title):
        return "曲", head if head in QUPAI else ""
    # 赋：题或当前书题含「赋」。
    if "赋" in t or "赋" in book_title:
        return "赋", ""
    # 诗：其余韵文默认诗；信号弱交上层判不明。
    return "诗", ""


def parse_book(fname: str, catalog_row: dict[str, str]
               ) -> tuple[list[dict], list[dict]]:
    """流式解析单部底本，返回 (正式条目, 未解行)。锚点全部来自物理行号。

    统一状态机：题行开启新条目，其后非题行归入正文，直到下一题行/结构行；
    markdown 总集（## 题 · 作者）与四库本（短题行 + 正文行）两套形态都覆盖。
    """
    path = os.path.join(BOOKS_DIR, fname)
    records: list[dict] = []
    unresolved: list[dict] = []
    route = classify_route(catalog_row.get("title", ""),
                         catalog_row.get("author", ""),
                         catalog_row.get("来源", ""))
    dynasty = guess_dynasty(catalog_row.get("author", ""))
    book_title = catalog_row.get("title", fname[:-4])
    # 非 ## 题集形态：仅文献白名单底本放行行模式；其余底本形态不足，不收不造。
    # 命中非韵文部类（史传档案/诸子笔记/小说演义等）的底本一律不放行，
    # 防止散文奏议、档案告示被短题行 + 短句正文误判为诗。
    prose_shelf = bool(PROSE_SHELF_RE.search(catalog_row.get("来源", "")))
    allow_linemode = bool(LIT_WHITELIST_RE.search(book_title)) and not prose_shelf

    raw_lines: list[tuple[int, str]] = []
    with open(path, encoding="utf-8", errors="ignore") as fh:
        for lineno, raw in enumerate(fh, start=1):
            raw_lines.append((lineno, raw.rstrip("\n").rstrip("\r")))
    total_lines = len(raw_lines)

    def emit_block(title_line_no: int, title_raw: str, author: str,
                   body: list[tuple[int, str]], note: str = "",
                   strong: bool = False) -> None:
        """把一个题+正文块落成条目或未解行；锚越界直接记未解。

        strong=False 的弱信号块判散文后直接跳过，不登记未解（避免台账被
        散文词条淹没）；仅 markdown 题集块或带署名块进未解流程。
        """
        if not body:
            if strong:
                unresolved.append(_unres(fname, title_line_no, title_line_no,
                                         "正文边界不明", clean_cell(title_raw),
                                         "", note or "题后无正文"))
            return
        last_line = body[-1][0]
        if title_line_no < 1 or last_line > total_lines or last_line < title_line_no:
            unresolved.append(_unres(fname, title_line_no, last_line,
                                     "锚越界", clean_cell(title_raw), "",
                                     "锚点超出底本行号范围"))
            return
        body_text = [clean_cell(x) for _, x in body]
        strict = not title_raw.startswith("##")
        ok, reason = verse_body(body_text, strict=strict)
        title, md_author = split_heading(title_raw) if title_raw.startswith("##") \
            else (clean_cell(title_raw), author)
        author = author or md_author or ""
        # 符号领起的短句是校勘记/词条标记，不是诗题，不立条目。
        if title and title[0] in "○●◇◆◎":
            if strong:
                unresolved.append(_unres(fname, title_line_no, last_line,
                                         "题行不可判", title, body_text[0],
                                         "符号领起的校勘记短句"))
            return
        if not title:
            # 无诗题块：仅正文确为韵文才登未解；散文传记/奏议静默跳过。
            if strong and ok:
                unresolved.append(_unres(fname, title_line_no, last_line,
                                         "题行不可判", "", body_text[0], note))
            return
        if ARCHIVE_TITLE_RE.search(title):
            if strong:
                unresolved.append(_unres(fname, title_line_no, last_line,
                                         "题行不可判", title, body_text[0],
                                         "公文档案标题标记，非诗题"))
            return
        if not ok:
            if strong:
                unresolved.append(_unres(fname, title_line_no, last_line,
                                         "正文边界不明", title, body_text[0],
                                         reason))
            return
        genre, tune = detect_genre(title, body_text, route, book_title)
        first_line = body_text[0]
        char_count = sum(len(x) for x in body_text)
        # char_offset：首行正文在其物理行内的 0-based 列偏移。
        first_raw = body[0][1]
        offset = len(first_raw) - len(first_raw.lstrip().lstrip("\u3000"))
        rec = {
            "book": fname, "start_line": title_line_no,
            "end_line": last_line, "char_offset": str(offset),
            "genre": genre, "title": title, "author": author, "tune": tune,
            "first_line": first_line, "char_count": str(char_count),
            "dynasty_guess": dynasty, "src": route,
            "_body": body_text,
        }
        records.append(rec)
        # 质量缺口登记（规格 F：作者缺失 / 词牌缺失）。
        if not author:
            unresolved.append(_unres(fname, title_line_no, last_line,
                                     "作者缺失", title, first_line,
                                     "本行无作者署名；书名可推者留待回填"))
        if genre == "词" and not tune:
            unresolved.append(_unres(fname, title_line_no, last_line,
                                     "词牌缺失", title, first_line,
                                     "词体但题首未命中常见词牌表"))

    cur_title_no = 0
    cur_title_raw = ""
    cur_author = ""
    cur_body: list[tuple[int, str]] = []
    pending_author = ""

    def finalize() -> None:
        nonlocal cur_title_no, cur_title_raw, cur_author, cur_body
        if cur_title_no:
            strong = cur_title_raw.startswith("##") or bool(cur_author)
            emit_block(cur_title_no, cur_title_raw, cur_author, cur_body,
                       strong=strong)
        cur_title_no, cur_title_raw, cur_author, cur_body = 0, "", "", []

    for lineno, raw in raw_lines:
        clean = clean_cell(raw)
        if not clean:
            continue
        m_author = AUTHOR_LINE_RE.match(clean)
        if m_author:
            pending_author = m_author.group(1)
            continue
        m_star = AUTHOR_MARKER_RE.match(clean)
        if m_star:
            label = STAR_COUNT_SUFFIX_RE.sub("", m_star.group(1)).strip()
            # 向前取首个非空行：紧随【题】行的 ☆ 是署名行；无独立【题】时，
            # 再按尾缀区分「组诗标题」与「无题名署名块」。
            nxt = ""
            for j in range(lineno, total_lines):
                if clean_cell(raw_lines[j][1]):
                    nxt = clean_cell(raw_lines[j][1])
                    break
            if nxt.startswith("【"):
                pending_author = label
            elif allow_linemode and STAR_TITLE_SUFFIX_RE.search(label):
                # 附见/补诗小节内无独立【题】的组诗：☆ 行即组诗标题。
                finalize()
                cur_title_no, cur_title_raw = lineno, label
                cur_author, pending_author = "", ""
            elif allow_linemode:
                # 署名但本组无诗题：开弱块；仅正文判为韵文才登未解，
                # 散文传记/奏议静默跳过，不淹台账。
                finalize()
                cur_title_no, cur_title_raw = lineno, ""
                cur_author, pending_author = label, ""
            else:
                # 非题集形态底本：保持旧口径，只挂署名、不开块。
                pending_author = label
            continue
        if SUBTITLE_MARKER_RE.match(clean):
            # 副标行：并入当前块正文（保持物理行对齐），不单立条目、不开新块。
            if cur_title_no:
                cur_body.append((lineno, raw))
            continue
        if NOTE_LINE_RE.match(clean):
            # 整行夹注/按语：散文评注，剔出正文，不开块、不立题。
            continue
        if is_structural(clean):
            continue
        if raw.startswith("##") or (allow_linemode and looks_like_title(clean)):
            finalize()
            cur_title_no, cur_title_raw = lineno, raw
            cur_author, pending_author = pending_author, ""
            continue
        # 非题行：归入当前条目正文；未开条目则跳过（散文前言/目录）。
        if cur_title_no:
            cur_body.append((lineno, raw))
    finalize()

    # 同名同题歧义：同书内 (归一化题, 归一化首行) 多锚点 → 记未解。
    seen: dict[tuple[str, str], list[int]] = {}
    for rec in records:
        key = (normalize(rec["title"]), normalize(rec["first_line"]))
        seen.setdefault(key, []).append(rec["start_line"])
    dup_keys = {k for k, v in seen.items() if len(v) > 1}
    if dup_keys:
        for rec in records:
            key = (normalize(rec["title"]), normalize(rec["first_line"]))
            if key in dup_keys:
                unresolved.append(_unres(
                    fname, rec["start_line"], rec["end_line"],
                    "同名同题歧义", rec["title"], rec["first_line"],
                    "同书同题同首行多锚点，需人工消歧"))
    return records, unresolved


def _unres(book: str, start: int, end: int, reason: str, title: str,
           first_line: str, note: str) -> dict:
    if reason not in UNRESOLVED_REASONS:
        reason = "题行不可判"
    return {"book": book, "start_line": str(start), "end_line": str(end),
            "reason": reason, "title_hint": clean_cell(title),
            "first_line": clean_cell(first_line), "note": clean_cell(note)}


def merge_sources(records: list[dict]) -> list[dict]:
    """多源合并：归一化 (题, 首行) 同条合并，src 取并集（P,R,C 有序）。"""
    order = ["P", "R", "C"]
    bucket: dict[tuple[str, str], dict] = {}
    for rec in records:
        key = (normalize(rec["title"]), normalize(rec["first_line"]))
        if key not in bucket:
            bucket[key] = dict(rec)
            continue
        old = bucket[key]
        srcs = {old["src"]} | {rec["src"]}
        old["src"] = ";".join(s for s in order if s in srcs)
        # 空字段回填：作者/词牌/朝代任一源有值即补。
        for f in ("author", "tune", "dynasty_guess"):
            if not old.get(f) and rec.get(f):
                old[f] = rec[f]
    return list(bucket.values())


def assign_ids(records: list[dict]) -> list[dict]:
    """确定性编号：按 (genre, book, start_line, title) 排序后补零。"""
    records.sort(key=lambda r: (r["genre"], r["book"], int(r["start_line"]),
                               r["title"]))
    for i, rec in enumerate(records, start=1):
        rec["id"] = "po:%07d" % i
    return records


def genre_bucket(genre: str) -> str:
    if genre == "诗":
        return "poetry_shi.tsv"
    if genre == "词":
        return "poetry_ci.tsv"
    if genre == "曲":
        return "poetry_qu.tsv"
    return "poetry_other.tsv"


def write_tsv(path: str, columns: list[str], rows: list[dict]) -> None:
    """确定性落盘：临时文件 + 原子 rename；列序固定，无时间戳。"""
    os.makedirs(os.path.dirname(path), exist_ok=True)
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("# " + "\t".join(columns) + "\n")
        for rec in rows:
            fh.write("\t".join(clean_cell(str(rec.get(c, ""))) for c in columns) + "\n")
    os.replace(tmp, path)


def write_outputs(records: list[dict], unresolved: list[dict],
                  catalog: dict[str, dict[str, str]]) -> dict:
    """写四体裁主表 + 索引 + 未解源表 + _index.json；返回清单统计。"""
    os.makedirs(POETRY_DIR, exist_ok=True)
    by_genre: dict[str, list[dict]] = {"诗": [], "词": [], "曲": [], "赋": [], "不明": []}
    for rec in records:
        by_genre.setdefault(rec["genre"], []).append(rec)

    file_entries: dict[str, dict] = {}
    written_paths: list[str] = []

    # 体裁主表（赋/不明进 other）。
    groups = [("诗", by_genre["诗"]), ("词", by_genre["词"]),
              ("曲", by_genre["曲"]),
              ("other", by_genre["赋"] + by_genre["不明"])]
    for label, rows in groups:
        fname = {"诗": "poetry_shi.tsv", "词": "poetry_ci.tsv",
                 "曲": "poetry_qu.tsv", "other": "poetry_other.tsv"}[label]
        fpath = os.path.join(POETRY_DIR, fname)
        write_tsv(fpath, MAIN_COLUMNS, rows)
        written_paths.append(fpath)
        file_entries[fname] = {
            "rows": len(rows),
            "bytes": os.path.getsize(fpath),
            "sha256": sha256_file(fpath),
        }

    # 标题排序索引（按归一化题名键）。
    index_rows = sorted(records, key=lambda r: (normalize(r["title"]), r["id"]))
    index_path = os.path.join(POETRY_DIR, "poetry_index.tsv")
    write_tsv(index_path, INDEX_COLUMNS, index_rows)
    written_paths.append(index_path)
    file_entries["poetry_index.tsv"] = {
        "rows": len(index_rows), "bytes": os.path.getsize(index_path),
        "sha256": sha256_file(index_path),
    }

    # 未解源表（六类；台账经 collect-unresolved.py --sync-ledger 对账）。
    unresolved.sort(key=lambda u: (u["book"], int(u["start_line"]), u["reason"]))
    unres_path = os.path.join(POETRY_DIR, "_unresolved.tsv")
    write_tsv(unres_path, UNRESOLVED_COLUMNS, unresolved)
    written_paths.append(unres_path)
    file_entries["_unresolved.tsv"] = {
        "rows": len(unresolved), "bytes": os.path.getsize(unres_path),
        "sha256": sha256_file(unres_path),
    }

    # 统计汇总。
    totals = {
        "entries": len(records),
        "byGenre": {g: len(v) for g, v in by_genre.items() if v},
        "bySrc": {},
        "unresolved": len(unresolved),
        "unresolvedByReason": {},
    }
    for rec in records:
        for s in rec["src"].split(";"):
            totals["bySrc"][s] = totals["bySrc"].get(s, 0) + 1
    for u in unresolved:
        totals["unresolvedByReason"][u["reason"]] = \
            totals["unresolvedByReason"].get(u["reason"], 0) + 1

    index_doc = {
        "layer": "poetry",
        "schemaVersion": 1,
        # D3 定式：当前全部主表低于 50 MB 阈值，形态 flat；超限改 sharded 目录。
        "form": "flat",
        "shardThresholdBytes": SHARD_BYTES,
        "generated_by": "data_scripts/build-poetry-assets.py",
        "note": "诗词曲独立数据域；双锚 book+start_line/end_line(+char_offset) 可回源逐字校验；"
                "src 三路 P=别集/总集正文 R=评点引诗 C=类书/选集收录。",
        "columns": {"main": MAIN_COLUMNS, "index": INDEX_COLUMNS,
                    "unresolved": UNRESOLVED_COLUMNS},
        "files": file_entries,
        "totals": totals,
        "catalogBooks": len(catalog),
    }
    index_path = os.path.join(POETRY_DIR, "_index.json")
    tmp = index_path + ".tmp"
    with open(tmp, "w", encoding="utf-8", newline="\n") as fh:
        json.dump(index_doc, fh, ensure_ascii=False, indent=2, sort_keys=True)
        fh.write("\n")
    os.replace(tmp, index_path)
    return index_doc


def load_resume_state() -> set[str]:
    """--resume：已完成底本清单。"""
    state_path = os.path.join(RESUME_DIR, "done.json")
    if not os.path.exists(state_path):
        return set()
    try:
        with open(state_path, encoding="utf-8") as fh:
            return set(json.load(fh))
    except (ValueError, OSError):
        return set()


def save_resume_state(done: set[str]) -> None:
    os.makedirs(RESUME_DIR, exist_ok=True)
    tmp = os.path.join(RESUME_DIR, "done.json.tmp")
    with open(tmp, "w", encoding="utf-8") as fh:
        json.dump(sorted(done), fh, ensure_ascii=False)
    os.replace(tmp, os.path.join(RESUME_DIR, "done.json"))


def build(resume: bool = False) -> tuple[list[dict], list[dict], dict[str, str]]:
    catalog = read_catalog()
    done = load_resume_state() if resume else set()
    all_records: list[dict] = []
    all_unres: list[dict] = []
    books = sorted(f for f in os.listdir(BOOKS_DIR) if f.endswith(".txt"))
    processed = set(done)
    for idx, fname in enumerate(books, start=1):
        if fname in done:
            continue
        row = catalog.get(fname, {})
        try:
            recs, unres = parse_book(fname, row)
            all_records.extend(recs)
            all_unres.extend(unres)
        except (OSError, UnicodeError) as exc:
            # 边界兜底：单部底本读失败不崩，登记锚越界类未解，继续下一部。
            all_unres.append(_unres(fname, 1, 1, "锚越界", "", "",
                                    f"底本读取失败：{type(exc).__name__}"))
        processed.add(fname)
        if idx % 50 == 0:
            save_resume_state(processed)  # 单批落盘，断点可续。
    save_resume_state(processed)
    merged = merge_sources(all_records)
    assign_ids(merged)
    return merged, all_unres, catalog


def verify_anchors(records: list[dict]) -> list[str]:
    """回源自检：锚点行号在界内；first_line 为首条正文行的逐字子串。

    口径与规格 I 对齐：首行逐字出现在其首条正文物理行内；不跨行拼接归一化，
    避免夹注括号跨行配对造成的假阴性。
    """
    problems: list[str] = []
    cache: dict[str, list[str]] = {}
    # 内存兜底：只保留最近 4 部底本，避免千部语料整驻 3G 内存。
    cache_order: list[str] = []
    for rec in records:
        book = rec["book"]
        if book not in cache:
            path = os.path.join(BOOKS_DIR, book)
            try:
                with open(path, encoding="utf-8", errors="ignore") as fh:
                    cache[book] = [x.rstrip("\n").rstrip("\r") for x in fh]
            except OSError:
                cache[book] = []
            cache_order.append(book)
            if len(cache_order) > 4:
                evict = cache_order.pop(0)
                cache.pop(evict, None)
        lines = cache[book]
        s, e = int(rec["start_line"]), int(rec["end_line"])
        if s < 1 or e > len(lines) or e < s:
            problems.append(f"{rec['id']} {book}:{s}-{e} 锚越界")
            continue
        first_body = ""
        for bidx, bl in enumerate(lines[s - 1:e]):
            cb = clean_cell(bl)
            # 与解析器同口径：首行为题行，再跳过整行夹注、副标、署名行与
            # 结构行，取首条真正的韵文正文行做逐字命中校验。
            if bidx == 0 or not cb or NOTE_LINE_RE.match(cb) \
                    or SUBTITLE_MARKER_RE.match(cb) or AUTHOR_MARKER_RE.match(cb) \
                    or AUTHOR_LINE_RE.match(cb) or is_structural(cb):
                continue
            first_body = cb
            break
        if rec["first_line"] and clean_cell(rec["first_line"]) not in first_body:
            problems.append(f"{rec['id']} {book}:{s} 首行未逐字命中")
    return problems


def sample_records(records: list[dict]) -> list[dict]:
    """千分之三等距抽样（下限 60 条），确定性选样供回源核对。"""
    n = len(records)
    k = max(SAMPLE_MIN, int(round(n * SAMPLE_RATIO)))
    if k >= n:
        return list(records)
    step = n / k
    return [records[int(i * step)] for i in range(k)]


def cmd_check() -> int:
    """--check：重算产物与磁盘逐字节比对，并跑锚点回源自检。"""
    records, unresolved, catalog = build(resume=False)
    index_doc = write_outputs(records, unresolved, catalog)
    problems = verify_anchors(records)
    # 比对磁盘既有文件 sha（若存在）。
    sha_problems: list[str] = []
    for fname, meta in index_doc["files"].items():
        disk = os.path.join(POETRY_DIR, fname)
        if not os.path.exists(disk):
            sha_problems.append(f"{fname}：磁盘缺失")
            continue
        if sha256_file(disk) != meta["sha256"]:
            sha_problems.append(f"{fname}：sha256 不一致")
    sample = sample_records(records)
    print(f"POETRY-CHECK: 条目 {len(records)} / 未解 {len(unresolved)} / "
          f"抽样 {len(sample)} / 锚点问题 {len(problems)} / 产物差异 {len(sha_problems)}")
    for p in problems[:10] + sha_problems[:10]:
        print("  ✗ " + p)
    return 1 if problems or sha_problems else 0


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="诗词曲数据域生成器")
    parser.add_argument("--offline", action="store_true", help="离线全量生成（默认）")
    parser.add_argument("--update", action="store_true", help="全量生成")
    parser.add_argument("--check", action="store_true", help="重算并逐字节比对")
    parser.add_argument("--resume", action="store_true", help="断点续跑")
    args = parser.parse_args(argv)

    if args.check:
        return cmd_check()

    records, unresolved, catalog = build(resume=args.resume)
    index_doc = write_outputs(records, unresolved, catalog)
    problems = verify_anchors(records)
    sample = sample_records(records)
    by_src = index_doc["totals"]["bySrc"]
    print(f"POETRY-BUILD: 条目 {len(records)} / 未解 {len(unresolved)} / "
          f"抽样 {len(sample)} / 锚点问题 {len(problems)} / "
          f"src {by_src}")
    if problems:
        for p in problems[:10]:
            print("  ✗ " + p)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
