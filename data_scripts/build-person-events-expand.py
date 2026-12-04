#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · D-03 R3 章回小说「人物—回目—事件」出场层扩三部（水浒 / 西游 / 红楼）。

为什么:
  R1 ``build-person-events.py`` 只出三国演义 120 回 / 224 人；R2 正史块由
  ``build-person-history-events.py`` 出。本脚本在同一 ``person_events/v1`` 结构上，
  把出场层扩到《水浒传》《西游记》《红楼梦》：逐回扫描正文，只登记「人名 +
  动作/对话 + 地点」三要素齐的小句；每条事件带 ``book`` + ``chapter`` + ``line``
  + 逐字 ``excerpt``（原文子串，≥8 字，可回源）。

口径与红线:
  - 章号按阅读顺序定（1..N），不照搬回目里的数字；回目编号与位置序不符、散文
    句误触回目格式的，落未解台账并写进核验报告，不静默放过。
  - 人名两层识别: ① ``people/person_l1.txt`` 本名/别名；② 本书回内称谓表
    （由原文「姓X名Y / 名唤 / 唤做 / 绰号 / 道号 / 法名 / 称谓后缀 / 高频
    主语槽位」确定性抽取，字面逐字出自原文，不臆造）。指代不明的泛称
    （众人 / 那人 / 妇人 / 小人 / 师父 等）进停用集，宁漏不误。
  - 对不上人名主表、但动作 + 地点齐全的小句，追加进
    ``people/person_events_unresolved.tsv``（4 列沿用既有口径），不硬塞。
  - 既有三国块与正史块原样保留；既有未解台账只追加，不重排、不删旧行。
  - 纯标准库、确定性输出: 无时间戳、无随机序；同输入两次跑字节一致（幂等）。
  - 不联网、不编译、不跑 git 写。

适用三档:
  python3 data_scripts/build-person-events-expand.py            重算产物
  python3 data_scripts/build-person-events-expand.py --update   同上（显式）
  python3 data_scripts/build-person-events-expand.py --check     只校验不写盘

输入（只读）:
  app/src/main/assets/people/person_l1.txt              L1 手校人物
  app/src/main/assets/books/施耐庵·水浒传.txt
  app/src/main/assets/books/吴承恩·西游记.txt
  app/src/main/assets/books/曹雪芹·红楼梦.txt
  app/src/main/assets/people/person_events.json        既有块原样保留
  app/src/main/assets/people/person_events_unresolved.tsv 既有行原样保留

产物:
  app/src/main/assets/people/person_events.json         追加三部小说块
  app/src/main/assets/people/person_events_unresolved.tsv 追加三部未解行
  app/src/main/assets/_unresolved/people.tsv           按源表重算台账（台账同步）
"""

from __future__ import annotations

import argparse
import importlib.util
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
BOOKS = ASSETS / "books"
PEOPLE = ASSETS / "people"

L1 = PEOPLE / "person_l1.txt"
OUT_JSON = PEOPLE / "person_events.json"
OUT_UNRESOLVED = PEOPLE / "person_events_unresolved.tsv"
LEDGER = ASSETS / "_unresolved" / "people.tsv"

# 本次纳入的三部小说: 产物书名 / 原文文件名 / 衍生 personId 前缀。
NOVELS: list[dict[str, str]] = [
    {"stem": "施耐庵·水浒传", "file": "施耐庵·水浒传.txt", "prefix": "sh"},
    {"stem": "吴承恩·西游记", "file": "吴承恩·西游记.txt", "prefix": "xy"},
    {"stem": "曹雪芹·红楼梦", "file": "曹雪芹·红楼梦.txt", "prefix": "hl"},
]

CN_DIGIT = {"零": 0, "〇": 0, "一": 1, "二": 2, "三": 3, "四": 4, "五": 5,
            "六": 6, "七": 7, "八": 8, "九": 9}

# 章回标题: 第X回；X 为中文数字或阿拉伯数字。
HEAD_RE = re.compile(r"^\s*第\s*([一二三四五六七八九十百零〇0-9]+)\s*回")
# 真回目是对仗标题，不含句读；正文散文句若以「第X回中/后…」起手，据此剔除。
TITLE_BAD_PUNCT = re.compile(r"[。，！？；]")

# 人名槽位前导功能字 / 介词 / 代词 / 副词（剥离后才是称谓主体）。
LEAD_CHARS = set(
    "那这俺我你他她伊侬吾余予其彼人家个与向替在把被将跟同为给自从往对"
    "凭照连沿顺按据靠用拿上下之不莫休且未别再又也都就即便乃遂却尚犹已"
    "曾经正方才一同共相自本某每其此哪万")
# 量词: 称谓主体里出现即判非人名（数量短语残留）。
CLASSIFIERS = set("个位群班头只条种样面场路件桩句声处次回趟遍顿些")
# 数词: 仅当其后跟量词时才剥离（保护 一丈青 / 三姑娘 等数词起首名讳）。
NUMERALS = set("一二三四五六七八九十百千两零半0-9")
# 前导动词（多字优先）: 槽位窗口把上一动作动词一并裹进称谓，需先剥掉。
LEAD_VERBS = sorted({
    "请说", "求见", "参见", "呈上", "撺掇", "闻说", "拖住", "监著", "久闻",
    "说起", "送与", "要见", "参拜", "送到", "瞒你", "谢那", "扯住", "定寻",
    "保守", "拜问", "去请", "来与", "打听", "交与", "忙起", "来见", "去传",
    "听见", "看见", "想起", "问起", "知得", "认得", "拜辞", "辞别", "央恳",
    "托帮", "领引", "伴随", "追赶", "逃难", "投奔", "经过", "来到", "去到",
    "来到", "遇着", "迎着", "随着", "跟着", "陪奉", "护从", "接迎", "送迎",
    "请", "说", "求", "见", "知", "出", "去", "到", "来", "送", "拜", "问",
    "看", "听", "奉", "陪", "寻", "迎", "随", "跟", "引", "伴", "从", "追",
    "赶", "逃", "奔", "投", "往", "赴", "经", "过", "至", "在", "自", "向",
    "于", "对", "为", "给", "把", "被", "将", "同", "和", "与", "比", "照",
    "依", "据", "用", "拿", "凭", "靠", "连", "沿", "顺", "按", "助", "免",
    "由", "题", "吿", "告", "瞒", "谢", "扯", "要", "怕", "饶", "劝",
    "托", "帮", "领", "进", "以", "道", "走", "边", "娶", "瞧", "容", "咐",
    "起", "交", "等", "去", "是", "竟", "不", "想", "凡", "进", "奉", "听",
}, key=len, reverse=True)
LEAD_VERB_RE = re.compile(r"^(?:" + "|".join(LEAD_VERBS) + r")")
# 称谓主体里出现即判非人名的纯虚字（不含数字 / 大小 / 方位字，这些是名讳常用字；
# 「者」亦保留: 行者 / 老者 等称谓以者为尾缀，不能按虚字削掉）。
FUNC_CHARS = set("的了着过便也都就却又乃即遂呢么甚谁何")
# 槽位词尾部需剥除的谓语尾巴（对话动词 / 副词 / 方位缀；不含动作动词，避免削名讳）。
TRAIL_CHARS = set(
    "笑听看说道问叫骂喝拜辞告禀答喊嚷劝请便也都就却又乃即遂高暗中心"
    "前后里上下们都忙来去回闻因等")
# 泛称 / 指代 / 连接副词 / 环境词: 非具体个人，停用（与 R1/R2 同口径，按小说语料补）。
STOP_SURFACES: set[str] = {
    "小人", "小弟", "在下", "不才", "晚生", "学生", "鄙人", "奴家", "贫僧", "贫道",
    "本座", "本王", "老夫", "老身", "臣妾", "奴才", "奴婢", "小子", "众人", "那人",
    "这人", "二人", "三人", "四人", "左右", "妇人", "男子", "和尚", "道士",
    "长老", "大王", "夫人", "娘子", "姑娘", "奶奶", "员外", "太公", "哥哥", "弟弟",
    "姐姐", "妹妹", "公子", "小姐", "主人", "客人", "家人", "仆人", "弟子", "徒弟",
    "师父", "师傅", "师兄", "师弟", "僧人", "道人", "仙人", "菩萨", "佛祖", "玉帝",
    "天神", "天将", "神兵", "小妖", "妖怪", "魔王", "头目", "喽啰", "庄客", "百姓",
    "军民", "军士", "士兵", "将军", "头领", "好汉", "大家", "彼此", "官人", "老爷",
    "太太", "丫鬟", "丫头", "小厮", "婆子", "安人", "小的", "老僧", "老道", "老奴",
    "老者", "童子", "樵夫", "渔夫", "牧童", "尼姑", "道童", "仙童",
    "天王", "龙王", "山神", "土地", "城隍", "判官", "阎王", "小鬼", "牛头", "马面",
    "汉子", "那汉", "汉子们", "军汉", "公人", "使臣", "虞候", "差拨", "牢子", "节级",
    "婆子们", "丫鬟们", "小厮们", "媳妇", "侍儿", "嬷嬷", "奶母",
    "那边", "这里", "那里", "上面", "下面", "里面", "外面", "前面", "后面", "左边",
    "右边", "东首", "西首", "两个", "一个", "众人", "众头领", "众僧", "众官", "众将",
    "如何", "不曾", "不要", "不知", "如今", "只得", "只管", "不敢", "一面", "常言",
    "心中暗", "往那里", "往西天", "厉声高", "悄悄的", "众人都", "不在话", "且听",
    "等我", "不要", "可以", "不能", "不得", "连忙", "随即", "忽然", "不觉", "原来",
    "当时", "次日", "明日", "今日", "当夜", "路上", "途中", "一面", "因此", "所以",
    "但是", "若是", "若是", "原来", "话说", "且说", "却说", "单说", "分开", "按下",
    "话说", "上回", "下回", "诗曰", "词曰", "有诗", "毕竟", "毕竟不知", "未知",
    "妖精", "妖王", "老魔", "老妖", "二魔", "三魔", "和尙", "妖怪", "怪物", "怪物",
    "一般", "连忙", "随即", "登时", "立刻", "须臾", "少时", "霎时", "良久", "半日",
    "性命", "起来", "出来", "抽身", "收拾", "情愿", "愿意", "可巧", "越性", "并不",
    "还有", "只见", "昨日", "多少", "不是", "在我", "村口", "两路", "东京", "乌鸡国",
    "远远", "亲自", "仔细", "不许", "还不", "于是", "到底", "两个人", "童儿", "马来",
    "回来", "与我", "向他", "替我", "在这", "在那", "与沙僧", "童儿们", "众人都",
    "只是", "迤逦", "兄长", "下山", "东土", "先锋", "金箍棒", "一齐", "有人", "兄弟",
    "且不", "没有", "已经", "东西", "命人", "别人", "大王", "大王",
    "计议", "商议", "分付", "吩咐", "计较", "寻思", "思想", "议论", "请问", "回话",
}
# 常见姓氏（槽位词首字判名用；种子「姓X名Y」抽到的姓氏并入本表）。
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
    "匡国文寇广禄阙东欧殳沃利蔚越夔隆师巩厍聂晁勾敖融冷訾辛阚那简饶空"
    "曾毋沙乜养鞠须丰巢关蒯相查后荆红游竺权逯盖益桓公"
)
# 称谓后缀: 姓 / 名 + 后缀构成的人名称谓（种子抽取用）。
NAME_SUFFIXES = (
    "员外", "太公", "大王", "夫人", "娘子", "姑娘", "奶奶", "哥儿", "姐儿", "相公",
    "官人", "长老", "禅师", "和尚", "道士", "仙长", "都头", "教头", "提辖", "节级",
    "押司", "孔目", "知县", "知府", "太尉", "公子", "小姐", "丫鬟", "丫头", "小厮",
    "婆子", "安人", "孺人", "太子", "公主", "王爷", "侯爷", "将军", "头领", "师父",
    "师傅", "师兄", "师弟", "徒弟", "道人", "仙人", "菩萨", "头目", "庄客", "嬷嬷",
    "姨奶奶", "大娘子", "小娘子", "二爷", "三爷", "大爷", "二郎", "三郎", "四郎",
    "五郎", "六郎", "七郎", "八郎", "九郎", "十郎", "宝二爷", "琏二爷", "环三爷",
    "凤丫头", "中书", "学究", "社长", "都头", "社长", "家的", "嫂子", "哥哥",
)
# 地名后缀: 槽位词撞地名时剔除（地点要素不进人物表）。
PLACE_SUFFIX_SET = set(
    "府州县城寺观庵院庄村店铺家山洞林园阁楼堂斋馆驿渡桥河江海湖潭溪岭坡"
    "岗寨营阵关隘口门街巷市镇宅苑圃台亭轩榭庙祠殿宫房屋舍衙司牢狱堡垒壁崖"
    "沟涧滩洲岛窟穴龛")
SUF_RE = re.compile(r"([一-龥]{1,2})(" + "|".join(NAME_SUFFIXES) + r")")

# 定名句式: 姓X名Y / 名唤 / 名叫 / 唤做 / 叫做 / 人称 / 人唤 / 绰号 / 道号 / 法名 …
NAME_FULL_RE = re.compile(r"姓([一-龥])[，,、\s]?名([一-龥]{1,3})")
NAME_ALIAS_RE = re.compile(
    r"(?:名唤|名叫|唤做|叫做|人称|人唤|人都唤他做|人都称他做|混名|绰号|浑名|"
    r"道号|法名|法号|灋名|灋号|表字|别号|自称|号|乳名|小名|取名叫作)([一-龥]{2,4})")

# 动作 / 对话动词（三要素之「动作/对话」）。
DIALOGUE_VERBS = "道说问叫骂喝劝禀告报答喊嚷请回道云曰言语嘱付吩咐分付"
MOVE_VERBS = "走去到进出下归投降投奔随跟行往赴回退逃离送迎"
FIGHT_VERBS = "战斗打杀擒捉斩攻围破败救射刺砍抡拍推拉搀扶跪拜擒捉拿"
LIFE_VERBS = "坐立看听想喝吃拿提睡卧哭笑叹喜怒礼饮食衣冠望别遇逢会"
ACTION_RE = re.compile(
    r"[" + DIALOGUE_VERBS + MOVE_VERBS + FIGHT_VERBS + LIFE_VERBS + r"]")

# 地点要素: 介词 + 处所后缀 / 处所后置方位词。
PLACE_SUFFIX = (
    "府", "州", "县", "城", "寺", "观", "庵", "院", "庄", "村", "店", "铺", "家",
    "山", "洞", "林", "园", "阁", "楼", "堂", "斋", "馆", "驿", "渡", "桥", "河",
    "江", "海", "湖", "潭", "溪", "岭", "坡", "岗", "寨", "营", "阵", "关", "隘",
    "口", "门", "街", "巷", "市", "镇", "宅", "苑", "圃", "台", "亭", "轩", "榭",
    "庙", "祠", "殿", "宫", "房", "屋", "舍", "炕", "席", "衙", "司", "牢", "狱",
    "寨", "堡", "垒", "壁", "崖", "沟", "涧", "滩", "洲", "岛", "窟", "穴", "龛",
)
PLACE_PREP_RE = re.compile(
    r"(?:在|到|往|向|离|自|从|归|投|奔|进|出|上|下|过|入|去|来|回)"
    r"[一-龥]{1,6}?(?:" + "|".join(PLACE_SUFFIX) + r")")
PLACE_POST_RE = re.compile(
    r"[一-龥]{2,6}?(?:里|中|上|下|前|后|内|外|边|旁|跟前|面前|身边|身上|"
    r"房中|院内|园中|阁上|楼上|堂中|房里|园内|府中|寺里|观里|庄上|店里|"
    r"山上|洞里|林中|路上|途中|阶下|厅上|廊下|门前|门首)")

# 句读切分: 切出的片段保留原文逐字。
CLAUSE_SPLIT = re.compile(r"[。；！？]")
# 摘录窗口上限（与 R2 同口径）。
EXCERPT_MAX = 30
MIN_ALIAS_LEN = 2


def cn_to_int(token: str) -> int:
    """中文数字转整数，覆盖一..一百二十（章回上限）。"""
    if token.isdigit():
        return int(token)
    total, section, digit = 0, 0, 0
    for ch in token:
        if ch == "十":
            section += (digit or 1) * 10
            digit = 0
        elif ch == "百":
            section += digit * 100
            digit = 0
        elif ch in CN_DIGIT:
            digit = CN_DIGIT[ch]
    return total + section + digit


def clean_surface(s: str) -> str:
    """剥离前导动词 / 功能字 / 介词 / 数量短语与尾部谓语尾巴；过脏则空串。"""
    s = s.strip()
    changed = True
    while changed and s:
        changed = False
        new = LEAD_VERB_RE.sub("", s, count=1)
        if new != s:
            s, changed = new, True
            continue
        if len(s) >= 2 and s[0] in NUMERALS and s[1] in CLASSIFIERS:
            s = s[2:]
            changed = True
            continue
        if s[0] in LEAD_CHARS:
            s = s[1:]
            changed = True
    while s and s[-1] in TRAIL_CHARS:
        s = s[:-1]
    if len(s) < 2 or len(s) > 4:
        return ""
    if any(ch in FUNC_CHARS for ch in s):
        return ""
    if any(ch in CLASSIFIERS for ch in s):
        return ""
    if s in STOP_SURFACES:
        return ""
    return s


def load_l1_terms() -> tuple[dict[str, dict], dict[str, str]]:
    """读 person_l1.txt，返回 terms(字面→条目) 与 registry(pid→本名)。

    沿用 R1 口径: 歧义字面先注册者胜；单字别名不收；停用集过滤。
    """
    terms: dict[str, dict] = {}
    registry: dict[str, str] = {}

    def add(surface: str, pid: str, canonical: str, via_alias: bool) -> None:
        surface = surface.strip()
        if not surface or surface in STOP_SURFACES:
            return
        if via_alias and len(surface) < MIN_ALIAS_LEN:
            return
        if surface in terms:  # 歧义不猜，先注册者胜
            return
        terms[surface] = {"pid": pid, "canonical": canonical, "aliasOf": pid if via_alias else None}

    if not L1.exists():
        return terms, registry
    for lineno, raw in enumerate(L1.read_text(encoding="utf-8").splitlines(), start=1):
        if not raw.strip() or raw.startswith("#"):
            continue
        cols = raw.split("\t")
        if len(cols) < 2:
            continue
        pid, canon = cols[0].strip(), cols[1].strip()
        registry[pid] = canon
        add(canon, pid, canon, False)
        if len(cols) > 2 and cols[2].strip():
            for alias in re.split(r"[、,，/／\s]+", cols[2]):
                add(alias.strip(), pid, canon, True)
    return terms, registry


def split_chapters(lines: list[str]):
    """按真回目切章；返回 chapters、章外未解行、回目异文诊断清单。

    章号口径: 阅读顺序位置（1..N），不照搬回目数字（R1 同口径，防传抄讹脱）。
    散文句误触「第X回」格式（含句读）判为假回目，落诊断清单，不切章。
    """
    chapters: list[dict[str, object]] = []
    orphans: list[tuple[int, str]] = []
    heading_notes: list[tuple[int, str]] = []
    current: dict[str, object] | None = None
    for idx, line in enumerate(lines):
        raw = line.strip()
        m = HEAD_RE.match(line)
        if m and not TITLE_BAD_PUNCT.search(raw):
            num = len(chapters) + 1
            heading_num = cn_to_int(m.group(1))
            current = {"num": num, "headingNum": heading_num,
                       "title": raw, "head_line": idx + 1, "paras": []}
            chapters.append(current)
            if heading_num != num:
                heading_notes.append(
                    (idx + 1, f"回目编号讹脱: 位置 {num} 回 / 原文作「{raw}」"))
        elif m and TITLE_BAD_PUNCT.search(raw):
            # 散文句起手「第X回中…」: 非回目，记异文诊断，正文归入当前章。
            heading_notes.append(
                (idx + 1, f"假回目散文句: 位置 {len(chapters) + 1} 回区间 / "
                          f"原文作「{raw[:40]}」"))
            if current is not None:
                current["paras"].append(raw)
        elif raw:
            if current is None:
                orphans.append((idx + 1, raw))
            else:
                current["paras"].append(raw)
    return chapters, orphans, heading_notes


def build_book_roster(lines: list[str], prefix: str,
                      l1_terms: dict[str, dict]) -> dict[str, dict]:
    """从本书原文确定性抽取称谓表，叠加 L1 词面；返回 terms 字典。

    种子分层（精度自高向低）:
      A 姓X名Y 全名；B 定名句式（名唤 / 唤做 / 绰号 / 道号 / 法名 / 乳名…）；
      C 称谓后缀式（X员外 / X夫人 / X姑娘…）；
      D1 主语槽位高频词（≥10 次，过停用 / 地名 / 虚字过滤）；
      D2 中频槽位词（5–9 次）仅收姓氏首字或全名省称。
    别名链接: 同句内全名 ↔ 绰号 / 道号 挂同一 pid。
    """
    text = "\n".join(lines)
    seeds: dict[str, str] = {}
    alias_link: dict[str, str] = {}
    surnames: set[str] = set(COMMON_SURNAMES)
    given_forms: set[str] = set()  # 全名省称（去姓）

    # A: 姓X名Y 全名。
    for m in NAME_FULL_RE.finditer(text):
        canon = clean_surface(m.group(1) + m.group(2))
        if canon:
            seeds.setdefault(canon, canon)
            surnames.add(m.group(1))
            if len(canon) == 3:
                given_forms.add(canon[1:])

    # B: 定名句式别名 / 绰号 / 道号 / 法名 / 乳名。
    for m in NAME_ALIAS_RE.finditer(text):
        surf = clean_surface(m.group(1))
        if surf:
            seeds.setdefault(surf, surf)

    # C: 称谓后缀式。
    for m in SUF_RE.finditer(text):
        surf = clean_surface(m.group(1) + m.group(2))
        if surf:
            seeds.setdefault(surf, surf)

    # 同句内全名 ↔ 绰号 / 道号 链接。
    for clause in CLAUSE_SPLIT.split(text):
        full = NAME_FULL_RE.search(clause)
        if not full:
            continue
        canon = clean_surface(full.group(1) + full.group(2))
        if not canon:
            continue
        for am in NAME_ALIAS_RE.finditer(clause):
            nick = clean_surface(am.group(1))
            if nick and nick != canon:
                alias_link[nick] = canon

    # D: 主语槽位频次（动词前 2-3 字），分层收录。
    slot_verbs = sorted(set(
        DIALOGUE_VERBS + MOVE_VERBS + FIGHT_VERBS + LIFE_VERBS),
        key=len, reverse=True)
    slot_re = re.compile(r"([一-龥]{2,3})(?:" + "|".join(slot_verbs) + r")")
    freq: dict[str, int] = {}
    for m in slot_re.finditer(text):
        surf = clean_surface(m.group(1))
        if surf:
            freq[surf] = freq.get(surf, 0) + 1
    for surf, n in freq.items():
        if surf in seeds:
            continue
        if n >= 10:
            seeds.setdefault(surf, surf)
        elif n >= 5 and (surf[0] in surnames or surf in given_forms):
            seeds.setdefault(surf, surf)

    # 分配衍生 pid（按字面排序，确定性可复算）。
    terms: dict[str, dict] = dict(l1_terms)
    pid_of: dict[str, str] = {}
    canon_of: dict[str, str] = {}
    for surf in sorted(seeds):
        pid = f"{prefix}-{len(pid_of) + 1:03d}"
        pid_of[surf] = pid
        canon_of[surf] = seeds[surf]

    for surf, canon_surf in seeds.items():
        pid = pid_of[surf]
        canon_pid = pid_of.get(canon_surf, pid)
        alias_of = canon_pid if canon_pid != pid else None
        if surf in alias_link and alias_link[surf] in pid_of:
            alias_of = pid_of[alias_link[surf]]
        terms[surf] = {
            "pid": pid,
            "canonical": canon_of.get(canon_surf, surf),
            "aliasOf": alias_of,
        }
    return terms


def match_persons(clause: str, terms: dict[str, dict],
                  lengths: list[int]) -> list[dict]:
    """小句内最长优先、不重叠扫人名词面。"""
    out: list[dict] = []
    i, n = 0, len(clause)
    while i < n:
        hit_len, hit = 0, None
        for l in lengths:
            surface = clause[i:i + l]
            if surface in terms:
                hit_len, hit = l, terms[surface]
                break
        if hit is None:
            i += 1
            continue
        out.append({"offset": i, "surface": clause[i:i + hit_len], **hit})
        i += hit_len
    return out


def has_action(clause: str) -> bool:
    return bool(ACTION_RE.search(clause))


def has_place(clause: str) -> bool:
    return bool(PLACE_PREP_RE.search(clause) or PLACE_POST_RE.search(clause))


def classify_event(clause: str) -> str:
    """轻量事件归类（小说语料）；命中先长后短。"""
    if re.search(r"[" + FIGHT_VERBS + r"]", clause):
        return "战斗"
    if re.search(r"[" + DIALOGUE_VERBS + r"]", clause):
        return "对话"
    if re.search(r"[" + MOVE_VERBS + r"]", clause):
        return "行走"
    if re.search(r"[" + LIFE_VERBS + r"]", clause):
        return "起居"
    return "动作"


def make_excerpt(clause: str, line: str, surface: str, offset: int) -> str:
    """摘录窗口: 围绕人名取逐字子串；保证 ≥8 字且为行内原文子串。"""
    if len(clause) >= 8:
        win = clause if len(clause) <= EXCERPT_MAX else clause[:EXCERPT_MAX]
        if win in line:
            return win
    # 兜底: 人名前后各取若干字，仍为行内子串。
    start = max(0, offset - 6)
    end = min(len(line), offset + len(surface) + 8)
    win = line[start:end]
    if len(win) >= 8:
        return win
    return line[offset:offset + len(surface) + 8][:EXCERPT_MAX]


def scan_novel(novel: dict[str, str], l1_terms: dict[str, dict]):
    """扫一部小说，返回 (events, 章数, 人物数, 未解行)。"""
    path = BOOKS / novel["file"]
    lines = path.read_text(encoding="utf-8").splitlines()
    chapters, orphans, heading_notes = split_chapters(lines)
    terms = build_book_roster(lines, novel["prefix"], l1_terms)
    max_len = max((len(s) for s in terms), default=0)
    lengths = sorted({l for l in range(2, max_len + 1)}, reverse=True)

    events: list[dict] = []
    unresolved: list[dict] = []
    seen_event: set[tuple[str, int, str]] = set()
    seen_unres: set[tuple[int, str, str]] = set()

    def add_unres(line_no: int, reason: str, excerpt: str) -> None:
        key = (line_no, reason, excerpt[:40])
        if key in seen_unres:
            return
        seen_unres.add(key)
        unresolved.append({"line_no": line_no, "reason": reason,
                           "excerpt": excerpt[:60]})

    for line_no, raw in enumerate(lines, start=1):
        stripped = raw.strip()
        if not stripped:
            continue
        # 回目行本身不入事件抽取。
        if HEAD_RE.match(raw) and not TITLE_BAD_PUNCT.search(stripped):
            continue
        clauses = [c.strip() for c in CLAUSE_SPLIT.split(raw) if c.strip()]
        for clause in clauses:
            persons = match_persons(clause, terms, lengths)
            action = has_action(clause)
            place = has_place(clause)
            if not persons:
                # 动作 + 地点齐但主体对不上: 记未解，不硬塞。
                if action and place:
                    add_unres(line_no, "事件主体未对齐",
                              "缺已登记人名; 查过 person_l1.txt 与本书回内称谓表; "
                              "下一步 补录称谓后回填｜" + clause)
                continue
            if not (action and place):
                continue  # 三要素不齐: 不入事件，也不记台账（非主体缺失）
            clause_offset = raw.find(clause)
            if clause_offset < 0:  # 防御: 切句不得改字面
                continue
            for p in persons:
                key = (p["pid"], line_no, p["surface"])
                if key in seen_event:
                    continue
                seen_event.add(key)
                excerpt = make_excerpt(clause, raw, p["surface"],
                                       clause_offset + p["offset"])
                if excerpt not in raw:  # 防御: 摘录必须是行内逐字子串
                    continue
                events.append({
                    "book": novel["stem"],
                    "chapter": None,  # 按章回填
                    "line": line_no,
                    "paragraph": None,
                    "charOffset": clause_offset + p["offset"],
                    "personId": p["pid"],
                    "surface": p["surface"],
                    "aliasOf": p["aliasOf"],
                    "canonical": p["canonical"],
                    "event": classify_event(clause),
                    "excerpt": excerpt,
                    "battle": None,
                    "source": f"{novel['stem']} 原文命中",
                    "hits": 1,
                })

    # 回填 chapter / paragraph: 按回目首行区间落章；段号为章内非空行序号。
    headings: list[tuple[int, int]] = [
        (int(c["head_line"]), int(c["num"])) for c in chapters]  # type: ignore[arg-type]

    def chap_of(line_no: int) -> int | None:
        cur: int | None = None
        for head, num in headings:
            if head <= line_no:
                cur = num
            else:
                break
        return cur

    # 章内段号: 逐行累计，遇回目行重置。
    chap_para: dict[int, int] = {}
    cur_chap = 0
    pidx = 0
    for line_no, raw in enumerate(lines, start=1):
        stripped = raw.strip()
        if HEAD_RE.match(raw) and not TITLE_BAD_PUNCT.search(stripped):
            cur_chap += 1
            pidx = 0
            continue
        if stripped:
            chap_para[line_no] = pidx
            pidx += 1

    for ev in events:
        ev["chapter"] = chap_of(ev["line"])
        ev["paragraph"] = chap_para.get(ev["line"])

    # 章外未解行与回目异文。
    for line_no, excerpt in orphans:
        add_unres(line_no, "章外未解行",
                  "回目之前的章外残句; 查过本章回目切分; 下一步 核原文卷首题跋后归章｜"
                  + excerpt)
    for line_no, note in heading_notes:
        add_unres(line_no, "回目讹脱", note)

    people = {e["personId"] for e in events}
    events.sort(key=lambda e: (e["chapter"] or 0, e["line"],
                               e["charOffset"], e["personId"]))
    unresolved.sort(key=lambda u: (u["line_no"], u["reason"], u["excerpt"]))
    return events, len(chapters), len(people), unresolved


def load_existing_json() -> dict:
    if OUT_JSON.exists():
        return json.loads(OUT_JSON.read_text(encoding="utf-8"))
    return {"schema": "person_events/v1",
            "generated_by": "data_scripts/build-person-events-expand.py",
            "books": []}


def load_existing_unresolved() -> list[str]:
    if not OUT_UNRESOLVED.exists():
        return ["# book\tline_no\treason\ttext_excerpt"]
    return [ln for ln in OUT_UNRESOLVED.read_text(encoding="utf-8").splitlines()]


def resync_people_ledger() -> None:
    """台账同步: 按三张 people 源表重算 ``_unresolved/people.tsv``（与
    ``build-people-unresolved-ledger.py`` 同一适配器口径）。

    为什么必须做: 完整性闸对账源表派生 id 与台账行；新追加未解行不同步台账会
    判「源表有登记，台账缺行」。台账是源表的派生产物，重算不删旧源行。
    """
    here = Path(__file__).resolve().parent
    spec = importlib.util.spec_from_file_location(
        "collect_unresolved", here / "collect-unresolved.py")
    collect = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(collect)

    sources = [
        ("people/person_l1_unresolved.tsv", "person_l1"),
        ("people/person_events_unresolved.tsv", "person_events"),
        ("people/person_alias_unresolved.tsv", "person_alias"),
    ]
    rows: dict[str, dict] = {}
    for rel, adapter_name in sources:
        path = ASSETS / rel
        if not path.exists():
            continue
        adapter = collect.ADAPTERS[adapter_name]
        source_rows, _ = collect.read_source_rows(str(path))
        for cols in source_rows:
            row = adapter(rel, cols, 0)
            if row is None:
                continue
            if row["id"] not in rows:
                rows[row["id"]] = row

    lines = [
        "# people 域未解台账（build-people-unresolved-ledger.py 登记；"
        "统一 schema 见 README.md）",
        "\t".join(collect.COLUMNS),
    ]
    for id_ in sorted(rows):
        lines.append("\t".join(collect.clean(rows[id_].get(c, ""))
                               for c in collect.COLUMNS))
    LEDGER.parent.mkdir(parents=True, exist_ok=True)
    tmp = LEDGER.with_suffix(".tsv.tmp")
    tmp.write_text("\n".join(lines) + "\n", encoding="utf-8")
    tmp.replace(LEDGER)


def build_update() -> int:
    l1_terms, _ = load_l1_terms()
    existing = load_existing_json()
    novel_stems = {n["stem"] for n in NOVELS}
    novel_files = {n["file"] for n in NOVELS}

    kept_blocks = [b for b in existing.get("books", [])
                   if b.get("book") not in novel_stems]

    new_blocks: list[dict] = []
    all_unres: list[dict] = []
    totals: list[tuple[str, int, int, int]] = []

    for novel in NOVELS:
        events, nchap, npeople, unresolved = scan_novel(novel, l1_terms)
        new_blocks.append({
            "book": novel["stem"],
            "chapters": nchap,
            "people": npeople,
            "events": events,
        })
        for u in unresolved:
            all_unres.append({"file": novel["file"], **u})
        totals.append((novel["stem"], nchap, npeople, len(events)))

    payload = {
        "schema": "person_events/v1",
        "generated_by": "data_scripts/build-person-events-expand.py",
        "books": kept_blocks + new_blocks,
    }
    OUT_JSON.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8")

    # TSV: 保留既有非三部行；三部旧行（重跑幂等）剔除后追加新行。
    old_rows = load_existing_unresolved()
    kept_rows = [ln for ln in old_rows
                 if ln.startswith("#") or not any(
                     fn in ln for fn in novel_files)]
    kept_rows = [ln for ln in kept_rows if ln.strip()]
    if not kept_rows or not kept_rows[0].startswith("#"):
        kept_rows.insert(0, "# book\tline_no\treason\ttext_excerpt")
    out_lines = list(kept_rows)
    for u in sorted(all_unres, key=lambda x: (x["file"], x["line_no"],
                                              x["reason"], x["excerpt"])):
        out_lines.append(
            f"{u['file']}\t{u['line_no']}\t{u['reason']}\t{u['excerpt']}")
    OUT_UNRESOLVED.write_text("\n".join(out_lines) + "\n", encoding="utf-8")

    resync_people_ledger()

    for stem, nchap, npeople, nev in totals:
        print(f"  · {stem}: 回 {nchap} / 人 {npeople} / 三元组 {nev}")
    print(f"更新完成: 三部 / 章 {sum(t[1] for t in totals)} / "
          f"人 {sum(t[2] for t in totals)} / 三元组 {sum(t[3] for t in totals)} / "
          f"未解 {len(all_unres)}")
    return 0


def run_check() -> int:
    data = json.loads(OUT_JSON.read_text(encoding="utf-8"))
    novel_events = [e for b in data["books"] if b["book"] in
                    {n["stem"] for n in NOVELS} for e in b["events"]]
    book_lines: dict[str, list[str]] = {}
    for novel in NOVELS:
        f = BOOKS / novel["file"]
        if f.exists():
            book_lines[novel["stem"]] = f.read_text(encoding="utf-8").splitlines()

    errors: list[str] = []
    chapters_by_book: dict[str, set[int]] = {}
    people_by_book: dict[str, set[str]] = {}
    for ev in novel_events:
        book = ev["book"]
        lines = book_lines.get(book)
        if lines is None:
            errors.append(f"书找不到原文: {book}")
            continue
        text = lines[ev["line"] - 1] if 0 < ev["line"] <= len(lines) else ""
        if ev["excerpt"] not in text:
            errors.append(f"excerpt 非原文子串: {book} 行{ev['line']}")
            continue
        got = text[ev["charOffset"]:ev["charOffset"] + len(ev["surface"])]
        if got != ev["surface"]:
            errors.append(f"偏移回查不符: {book} 行{ev['line']} 回查={got!r}")
        if not ev["chapter"]:
            errors.append(f"缺章号: {book} 行{ev['line']}")
        chapters_by_book.setdefault(book, set()).add(ev["chapter"])
        people_by_book.setdefault(book, set()).add(ev["personId"])

    for book, chaps in chapters_by_book.items():
        expect = set(range(1, max(chaps) + 1))
        missing = expect - chaps
        if missing:
            errors.append(f"{book} 章号缺号: {sorted(missing)[:10]}")

    if errors:
        for err in errors[:30]:
            print("校验失败: " + err, file=sys.stderr)
        print(f"PERSON-EVENTS-EXPAND: FAIL（错误 {len(errors)}）", file=sys.stderr)
        return 1

    for novel in NOVELS:
        stem = novel["stem"]
        print(f"  · {stem}: 回 {len(chapters_by_book.get(stem, set()))} / "
              f"人 {len(people_by_book.get(stem, set()))} / "
              f"三元组 {sum(1 for e in novel_events if e['book'] == stem)}")
    print(f"PERSON-EVENTS-EXPAND: OK（三元组 {len(novel_events)} / "
          f"章号连续 / 回源 0 失败）")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="D-03 R3 章回小说出场层扩三部")
    ap.add_argument("--update", action="store_true", help="重算产物")
    ap.add_argument("--check", action="store_true", help="只校验不写盘")
    args = ap.parse_args()
    if args.check:
        return run_check()
    return build_update()


if __name__ == "__main__":
    sys.exit(main())
