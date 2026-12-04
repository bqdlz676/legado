#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""药名本草条目回源构建器（D-08 药名表扩充，纯标准库，可复跑）。

职责：
- 从殆知阁 sparse 缓存的 staging 目录（``data_scripts/_cache/herb-staging/``）逐部
  取公版本草底本，按「药名 + 性味 + 主治」三段体例抽取条目；
- 每条落 ``app/src/main/assets/entity/medicine.tsv`` 一行 7 列
  ``name alias kind gloss book line confidence``；gloss 必须逐字是所引底本
  对应行的子串，行号即回源锚；抽不出的进 ``medicine_unresolved.tsv`` 并写原因；
- 同名异书按成书先后留最早出处，其余记 alias；底本原样字节复制到
  ``app/src/main/assets/books/``，行序不重排，行号与 staging 一致。

为什么 staging 而不是直接读 dz-sparse：sparse 清单会被并行任务改写，blob 可能被
回收；取到一部先复制到稳定 staging，构建器只认 staging，重跑不依赖网络。

口径边界：
- kind ∈ herb / mineral / animal / processed；判不出落 herb。
- 金石（玉石/金/石/水/火/土部）= mineral；兽/禽/虫鱼/鳞/介/人部 = animal；
  草/木/果/菜/谷/米部 = herb；炮制/合成专名 = processed。
- confidence：gloss 含「主/治/补/泻/利/止/通/解/除/益/养/安/破/杀/温中」
  等主治语为 high，仅有性味为 medium，其余 low。

用法：
  python3 data_scripts/build-medicine-herb.py          # 抽取 + 落盘
  python3 data_scripts/build-medicine-herb.py --dry     # 只统计不写盘
"""
import os
import re
import shutil
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
STAGING = os.path.join(REPO, "data_scripts", "_cache", "herb-staging")
BOOKS_DIR = os.path.join(REPO, "app", "src", "main", "assets", "books")
ENTITY_DIR = os.path.join(REPO, "app", "src", "main", "assets", "entity")
MAIN_TSV = os.path.join(ENTITY_DIR, "medicine.tsv")
UNRES_TSV = os.path.join(ENTITY_DIR, "medicine_unresolved.tsv")

# 底本登记：file 落盘书名；rank 成书先后（越小越早，同名留最早）；
# start 正文起始行号（序例/目录区不参与抽取）；style 抽取体例。
BOOKS = [
    dict(file="神农本草经.txt", src="神农本草经.txt", rank=0, dynasty="汉",
         start=29, style="shennong"),
    dict(file="吴普本草.txt", src="吴普本草.txt", rank=1, dynasty="魏",
         start=0, style="wupu"),
    dict(file="新修本草.txt", src="新修本草.txt", rank=2, dynasty="唐",
         start=2703, style="xinxiu"),
    dict(file="证类本草.txt", src="证类本草.txt", rank=3, dynasty="宋",
         start=4477, style="zhenglei"),
    dict(file="本草图经.txt", src="本草图经.txt", rank=4, dynasty="宋",
         start=0, style="prose"),
    dict(file="本草品汇精要.txt", src="本草品汇精要.txt", rank=5, dynasty="明",
         start=0, style="osplit"),
    dict(file="本草备要.txt", src="本草备要.txt", rank=6, dynasty="清",
         start=0, style="block"),
    dict(file="得配本草.txt", src="得配本草.txt", rank=7, dynasty="清",
         start=0, style="block"),
]

# 证类卷次 → 部类（卷三~五玉石，十五~廿二兽禽虫鱼，其余草木果菜米谷）。
ZH_NUM = {"三": 3, "四": 4, "五": 5, "六": 6, "七": 7, "八": 8, "九": 9,
          "十": 10, "十一": 11, "十二": 12, "十三": 13, "十四": 14,
          "十五": 15, "十六": 16, "十七": 17, "十八": 18, "十九": 19,
          "二十": 20, "二十一": 21, "二十二": 22, "二十三": 23, "二十四": 24,
          "二十五": 25, "二十六": 26, "二十七": 27, "二十八": 28, "二十九": 29,
          "三十": 30}
VOL_MINERAL = {3, 4, 5}
VOL_ANIMAL = {15, 16, 17, 18, 19, 20, 21, 22}

# 条目首行需要排除的注疏/方书前缀（防止把陶隐居、图经、雷公等注文当药条）。
COMMENT_PREFIX = (
    "陶隐居", "陶云", "图经", "雷公", "唐本", "今注", "今按", "臣禹锡", "药性论",
    "日华子", "陈藏器", "海药", "衍义", "别说", "谨按", "谨案", "〔谨案〕", "按",
    "又方", "又云", "又", "一名", "久服", "千金", "肘后", "圣惠",
    "外台", "子母", "食疗", "孟诜", "萧炳", "拾遗", "千金翼", "兵部", "刘禹锡",
    "传信", "梅师", "经验", "斗门", "集验", "广济", "葛氏", "玉函", "鬼遗", "崔氏",
    "姚氏", "深师", "救急", "徐文伯", "张文仲", "食医", "杨氏", "孙用和", "高供奉",
    "杨尧夫", "秦运", "家传", "十全", "广利", "产宝", "胜金", "短剧", "必效",
    "张咏", "姚和", "小儿宫气", "谭氏", "古今录验", "养生", "服炼", "凡", "以",
    "所在", "取", "三月", "二月", "八月", "其", "此", "先", "作", "藤生", "蔓生",
    "树生", "草生", "叶似", "今", "古方", "又方", "服饵", "治病", "方云",
    "上药", "中药", "下药",
)

# 药名停用整词（注疏/方书残句误入时按整词剔除；不按单字剔除，
# 否则黄连、黄精、玉屑、石脂、马勃、牛膝等正名会被误伤）。
NAME_STOP = {
    "云", "曰", "按", "谨", "臣", "陶", "雷", "图", "衍", "藏器", "唐本", "今注",
    "今按", "日华", "药性论", "陈藏器", "海药", "衍义", "别说", "谨按", "谨案",
    "又方", "又云", "一名", "生", "主", "治", "久服", "千金", "肘后", "圣惠",
    "外台", "食疗", "孟诜", "萧炳", "拾遗", "其", "此", "先", "作", "古方",
    "凡", "以", "所在", "取", "三月", "二月", "八月", "藤生", "蔓生", "树生",
    "草生", "叶似", "今", "又", "按", "云", "一名", "无毒", "有毒", "有小毒",
    "阳山谷中", "一种", "下上", "其味", "方解", "神农本草经", "上药", "中药", "下药",
    "经云", "又云", "方书",
}
# 单字/残字停用集：body 部位、排泄物、句读残片、被截断的双名首字；
# 这些不是独立药名，整词剔除（不按单字黑名单，避免误伤黄连/玉屑/石脂）。
FRAGMENT_STOP = {
    "毛", "皮", "瓤", "核", "根", "枝", "茎", "花", "荚", "叶", "实", "肉", "肚",
    "肝", "肠", "肪", "肺", "肾", "胆", "脑", "膏", "血", "骨", "髓", "角", "目",
    "眼", "爪", "齿", "头", "心", "脂", "粪", "屎", "尿", "溺", "乳", "汁",
    "五", "内", "别", "华", "发", "委", "子", "庆", "能", "言", "载", "然", "熟",
    "补", "本", "药", "草", "木", "地", "虫", "斑", "脍", "沙", "黄", "本", "萆",
    "菝", "茹", "苦", "蒴", "蓄", "菌", "菜", "米", "蓬", "青", "石", "砂",
}
NAME_RE = re.compile(r"^[一-鿿]{1,8}$")
# 性味起首标记：味X / 性X / 有毒 / 无毒 / 有小毒 / 单味配气候。
FLAVOR_RE = re.compile(r"(味[甘辛酸苦咸涩淡]|性[寒温热凉平]|有小毒|有毒|无毒)")
CLIMATE_RE = re.compile(r"[甘辛酸苦咸涩淡][、，]?[性]?[寒温热凉平]")
CLIMATE_HEAD_RE = re.compile(r"^(大寒|微寒|小寒|大热|微温|平|寒|温|热|凉)[，、]?")
MAIN_HEAD_RE = re.compile(r"^(主|治)")
BARE_TASTE_RE = re.compile(r"[甘辛酸苦咸涩淡][。，：]")
MAIN_RE = re.compile(r"(主|治|补|泻|利|止|通|解|除|益|养|安|破|杀|温中|散寒|清热|下气|补中|止痛|止咳|明目|止血)")

# 炮制/合成专名（其余判不出落 herb）。
PROCESSED_NAMES = {"神曲", "建曲", "红曲", "饴糖", "酒", "醋", "酱", "酒曲", "半夏曲"}

MINERAL_HINT = ("玉", "石", "砂", "汞", "水银", "盐", "矾", "丹", "铁", "铜", "金",
                "银", "锡", "铅", "硝", "滑石", "磁石", "石灰", "云母", "石英", "脂",
                "曾青", "空青", "绿青", "扁青", "白垩", "胡粉", "铅丹", "密陀僧",
                "玛瑙", "珊瑚", "石膏", "戎盐", "硼砂", "硫黄", "雌黄", "雄黄")
ANIMAL_HINT = ("虫", "鱼", "龙", "蛇", "兽", "禽", "鸟", "兔", "马", "牛", "羊",
               "鸡", "犬", "狗", "豕", "猪", "蚕", "蜂", "蟾", "蛤", "蟹", "龟",
               "鳖", "猬", "鼠", "鹿", "犀", "象", "狐", "狸", "蝙蝠", "鹰", "雀",
               "雁", "鸠", "鹊", "蝉", "蝇", "蛾", "蛛", "蛙", "螺", "蚌", "蛎",
               "鲤", "鲫", "鲛", "虾", "蟆", "麝", "熊", "虎", "狼", "猿", "猴",
               "驴", "骡", "驼", "鸭", "鹅", "鹤", "蛴螬", "蜈蚣", "蜥蜴", "斑蝥",
               "芫青", "地胆", "虻", "蜚蠊", "蝼蛄", "马刀", "蜗牛", "伏翼", "鼠妇",
               "樗鸡", "萤火", "僵蚕", "蜜蜡", "石蜜", "獭", "貂", "貉", "海豚",
               "乌贼", "贝齿", "紫贝", "珂", "蛤蚧", "蚯蚓", "蝉花", "露蜂房")


def is_cjk_name(name):
    if not NAME_RE.match(name):
        return False
    if name in NAME_STOP or name in FRAGMENT_STOP:
        return False
    if name[0] in "卷部类品第上下中":
        return False
    return True


def section_for(label):
    """按部类标签归 kind；label 为空时返回 None（走名物字典兜底）。"""
    if not label:
        return None
    if any(k in label for k in ("玉石", "金石", "金部", "石部")):
        return "mineral"
    if any(k in label for k in ("兽", "禽", "虫", "鳞", "介", "人部", "虫鱼", "虫兽")):
        return "animal"
    if any(k in label for k in ("草", "木", "果", "菜", "谷", "米", "竹", "服帛")):
        return "herb"
    return None


def kind_by_name(name, section):
    if name in PROCESSED_NAMES:
        return "processed"
    if section:
        return section
    if any(h in name for h in ANIMAL_HINT):
        return "animal"
    if any(name.endswith(h) or name == h or h in name for h in MINERAL_HINT):
        # 石斛、石韦、石楠等草名不以石为质，仅后缀石/砂/丹/盐/矾 才归矿物。
        if name.endswith(("石", "砂", "丹", "盐", "矾", "汞", "玉", "银", "铜",
                          "铁", "锡", "铅", "膏", "脂", "英", "青", "垩", "粉")):
            return "mineral"
    return "herb"


def has_flavor(line):
    body = line.strip("　 ")
    return bool(FLAVOR_RE.search(line) or CLIMATE_RE.search(line)
                or CLIMATE_HEAD_RE.match(body) or MAIN_HEAD_RE.match(body)
                or BARE_TASTE_RE.search(line)
                or re.search(r"[甘辛酸苦咸涩淡][、，。]?(平|寒|温|热|凉|无毒|有毒)", line))


def slice_gloss(line):
    """从性味（或主治）标记起切出回源子串；返回 gloss 或 None。"""
    body = line.strip("　 ")
    m = FLAVOR_RE.search(line)
    if not m:
        m = CLIMATE_RE.search(line)
    if not m:
        m = CLIMATE_HEAD_RE.match(body)
        if m:
            m = re.match(r"^(大寒|微寒|小寒|大热|微温|平|寒|温|热|凉)[，、]?", body)
    if not m:
        m = re.search(r"[甘辛酸苦咸涩淡][、，。]?(平|寒|温|热|凉|无毒|有毒)", line)
    if not m:
        m = MAIN_HEAD_RE.match(body)
    if not m:
        m = BARE_TASTE_RE.search(line)
    if not m:
        return None
    start = m.start()
    rest = line[start:]
    z = rest.find("主")
    if z < 0:
        z = rest.find("治")
    if z >= 0:
        e = rest.find("。", z)
    else:
        e = rest.find("。")
    if e >= 0:
        gloss = rest[:e + 1]
    else:
        # 无句号底本（品汇/吴普）：在久服/生某地/一名/采/按/云 等结构词前截断。
        cut = len(rest)
        for kw in ("久服", "久食", "生泰山", "生蓝田", "生符陵", "生上党", "一名",
                   "采无时", "二月", "三月", "八月", "按", "云", "谨按", "陶隐居",
                   "图经", "雷公", "唐本", "生雍州", "生蜀郡", "生泰山"):
            k = rest.find(kw)
            if 0 < k < cut:
                cut = k
        gloss = rest[:cut]
    gloss = gloss.strip("　 ，、；：")
    return gloss if gloss else None


def confidence_of(gloss):
    if MAIN_RE.search(gloss):
        return "high"
    if FLAVOR_RE.search(gloss) or CLIMATE_RE.search(gloss):
        return "medium"
    return "low"


def read_lines(path):
    with open(path, encoding="utf-8") as f:
        return f.read().splitlines()


def section_label(line):
    s = line.strip()
    m = re.search(r"(玉石上部|玉石中部|玉石下部|玉石|金石|草药上部|草药中部|草药下部|"
                  r"草部|木部|木药上部|木药中部|木药下部|兽上部|兽中部|兽下部|"
                  r"虫鱼上部|虫鱼中部|虫鱼下部|虫部|兽部|鳞部|介部|禽部|人部|"
                  r"果上部|果下部|果部|菜上部|菜中部|菜下部|菜部|米上部|米中部|"
                  r"谷部|米谷|水部|火部|土部|金部|石部|山草|芳草|隰草|毒草|"
                  r"蔓草|水草|石草|苔草|谷类|菜类|果类|木类|竹类|服帛类|"
                  r"虫兽类|玉石类|草类|木类|虫鱼类)", s)
    return m.group(1) if m else None


def extract(book):
    """返回 (entries, unresolved)；entry: dict(name, line, gloss, kind, confidence)。"""
    path = os.path.join(STAGING, book["src"])
    lines = read_lines(path)
    entries, unresolved = [], []
    section = "herb"
    prev_head = None
    prev_head_line = None
    pending_count = 0

    def make(name, line_no, line, sec):
        gloss = slice_gloss(line)
        if not gloss:
            return None
        # 既有性味、又有主治方可成条；两者皆无（仅有毒/无毒）转未决。
        has_flavor = re.search(r"味[甘辛酸苦咸涩淡]|性[寒温热凉平]|[甘辛酸苦咸涩淡][、，]?(平|寒|温|热|凉)|^(平|寒|温|热|凉)|[甘辛酸苦咸涩淡][。，：]", gloss)
        if not has_flavor and not MAIN_RE.search(gloss):
            return None
        if book["style"] == "prose" and not MAIN_RE.search(gloss):
            return None
        return dict(name=name, line=line_no, gloss=gloss,
                    kind=kind_by_name(name, sec),
                    confidence=confidence_of(gloss), book=book["file"])

    def flush_unresolved():
        nonlocal prev_head, pending_count
        if prev_head and book["style"] in ("block", "wupu"):
            unresolved.append(dict(name=prev_head, kind=section,
                                   reason="条目无性味/主治明载，待他本回源",
                                   book=book["file"], line=prev_head_line))
        prev_head = None
        pending_count = 0

    for i, l in enumerate(lines):
        if i < book["start"]:
            continue
        s = l.strip()
        if not s:
            continue

        lab = section_label(l)
        if not lab:
            # 新修本草卷首用【兽下】【果上】【木部】等方括号部类标签。
            mb = re.search(r"【([^】]{1,5})】", l)
            if mb:
                lab = mb.group(1)
        if lab:
            sec = section_for(lab)
            if sec:
                section = sec
            flush_unresolved()
            continue

        # 证类卷次追踪（中文数字卷号）。
        if book["style"] == "zhenglei":
            mv = re.match(r"^　　卷第([^\s　]*)", l)
            if mv:
                num = ZH_NUM.get(mv.group(1).strip())
                if num in VOL_MINERAL:
                    section = "mineral"
                elif num in VOL_ANIMAL:
                    section = "animal"
                else:
                    section = "herb"
                flush_unresolved()
                continue

        # 卷次/部类标题行不是药名，直接跳过（各书通用）。
        if re.match(r"^　　卷第", l) or re.match(r"^　　[一二三四五六七八九十]+[部类品]", s):
            flush_unresolved()
            continue

        # 裸药名标题行（块体例的名）。
        mh = re.match(r"^　　([一-鿿]{1,10})(（.*）)?$", l)
        if mh and is_cjk_name(mh.group(1)) and not any(
                s.startswith(p) for p in COMMENT_PREFIX):
            flush_unresolved()
            prev_head = mh.group(1)
            prev_head_line = i + 1
            pending_count = 0
            continue

        if any(s.startswith(p) for p in COMMENT_PREFIX):
            flush_unresolved()
            continue

        name = None
        # A：名　味X（证类/新修 inline）。
        m = re.match(r"^　　([一-鿿]{1,10})　(味|性|有小毒|有毒|无毒|主|治)", l)
        if m and is_cjk_name(m.group(1)):
            name = m.group(1)
        else:
            # C：名直连味X/主治。
            m = re.match(r"^　　([一-鿿]{1,8})(味|性|主|治)", l)
            if m and is_cjk_name(m.group(1)):
                name = m.group(1)
            # D：名味X（神农本草经， 为私用区隔符）。
            if not name:
                m = re.match(r"^　　([一-鿿]{1,10})(味|性|主|治)", l)
                if m and is_cjk_name(m.group(1)):
                    name = m.group(1)

        if book["style"] == "prose":
            # 图经散文段：段首即药名，后接生/出/味/性/主/治。
            mp = re.match(r"^　　([一-鿿]{1,8})(生|出|味|性|主|治)", l)
            if mp and is_cjk_name(mp.group(1)):
                name = mp.group(1)

        # B：上一行为裸名标题，本行（往后数行内）任一处含性味标记即锚定本行。
        if not name and prev_head:
            pending_count += 1
            if has_flavor(l):
                name = prev_head
            elif pending_count >= 4:
                flush_unresolved()
                continue

        if not name:
            continue

        e = make(name, i + 1, l, section)
        if e is None:
            continue
        entries.append(e)
        prev_head = None
        pending_count = 0

    # 品汇精要：○ 分隔的密排条目，逐段切。
    if book["style"] == "osplit":
        entries, unresolved = [], []
        section = "herb"
        for i, l in enumerate(lines):
            if i < book["start"]:
                continue
            for seg in l.split("○"):
                seg = seg.strip("　 ")
                m = re.match(r"^([一-鿿]{1,4}?)(味[甘辛酸苦咸涩淡]|性[寒温热凉平]|主|治)", seg)
                if not m or not is_cjk_name(m.group(1)):
                    continue
                name = m.group(1)
                if name[-1] in "味性毒平寒温甘苦辛咸酸淡涩主治":
                    continue
                # 段内【名】【地】【时】等小标题前截断，不把后续著录文字带进 gloss。
                cut = len(seg)
                for kw in ("【名】", "【地】", "【时】", "【用】", "【质】", "【色】",
                           "【味】", "【性】", "【疗】", "【治】", "（名医所录）"):
                    k = seg.find(kw)
                    if 0 < k < cut:
                        cut = k
                seg = seg[:cut]
                gloss = slice_gloss(seg)
                if not gloss:
                    continue
                entries.append(dict(name=name, line=i + 1, gloss=gloss,
                                    kind=kind_by_name(name, section),
                                    confidence=confidence_of(gloss),
                                    book=book["file"]))
    return entries, unresolved


def main():
    dry = "--dry" in sys.argv
    all_entries, all_unres = [], []
    copied = []

    for book in BOOKS:
        src = os.path.join(STAGING, book["src"])
        if not os.path.isfile(src):
            print("缺 staging 底本：%s（跳过）" % book["src"])
            continue
        entries, unres = extract(book)
        all_entries.extend(entries)
        all_unres.extend(unres)
        print("%s：抽取 %d 条 / 未决 %d 条" % (book["file"], len(entries), len(unres)))
        if not dry:
            dst = os.path.join(BOOKS_DIR, book["file"])
            shutil.copyfile(src, dst)
            copied.append(book["file"])

    # 同名去重：留成书最早（rank 最小），其余记 alias。
    best = {}
    for e in all_entries:
        old = best.get(e["name"])
        if old is None:
            best[e["name"]] = dict(e, aliases=[])
        else:
            if e["book"] != old["book"]:
                old["aliases"].append("重出：" + e["book"].replace(".txt", ""))

    # 只保留非本批底本的既有锚点行（如西游记三条）；本批生成的行重跑时整体重建，
    # 避免把上一轮产物当既有行回读、导致增量为零。
    herb_books = {b["file"] for b in BOOKS}
    existing_rows = []
    if os.path.isfile(MAIN_TSV):
        with open(MAIN_TSV, encoding="utf-8") as f:
            header = f.readline()
            for raw in f:
                raw = raw.rstrip("\n")
                if not raw.strip():
                    continue
                cols = raw.split("\t")
                if len(cols) == 7 and cols[4] in herb_books:
                    continue
                existing_rows.append(cols)
    existing_names = {r[0] for r in existing_rows if r}

    final = []
    existing_by_name = {r[0]: r for r in existing_rows if len(r) == 7}
    for r in existing_rows:
        if len(r) != 7:
            continue
        dup = best.get(r[0])
        if dup and dup["aliases"]:
            merged = []
            for a in (r[1].split("、") if r[1] else []):
                if a and a not in merged:
                    merged.append(a)
            for a in dup["aliases"]:
                if a not in merged:
                    merged.append(a)
            r[1] = "、".join(merged)
        final.append(r)
    for name, e in best.items():
        if name in existing_by_name:
            continue
        alias = "、".join(e["aliases"])
        final.append([name, alias, e["kind"], e["gloss"], e["book"],
                      str(e["line"]), e["confidence"]])

    # 未解表：保留既有四列行，追加新未决。
    unres_rows = []
    if os.path.isfile(UNRES_TSV):
        with open(UNRES_TSV, encoding="utf-8") as f:
            f.readline()
            for raw in f:
                raw = raw.rstrip("\n")
                if raw.strip():
                    unres_rows.append(raw.split("\t"))
    seen_unres = {(r[0], r[3] if len(r) > 3 else "") for r in unres_rows}
    for u in all_unres:
        key = (u["name"], "%s:%d" % (u["book"], u["line"]))
        if key in seen_unres:
            continue
        unres_rows.append([u["name"], u["kind"], u["reason"],
                            "%s:%d" % (u["book"], u["line"])])

    if not dry:
        with open(MAIN_TSV, "w", encoding="utf-8") as f:
            f.write("# name\talias\tkind\tgloss\tbook\tline\tconfidence\n")
            for r in final:
                f.write("\t".join(x.replace("\t", " ") for x in r) + "\n")
        with open(UNRES_TSV, "w", encoding="utf-8") as f:
            f.write("# name\tkind\treason\tbooks_seen\n")
            for r in unres_rows:
                f.write("\t".join(x.replace("\t", " ") for x in r) + "\n")

    from collections import Counter
    kdist = Counter(r[2] for r in final if len(r) == 7)
    print("主表最终条数：%d（既有 %d + 新增 %d）" % (
        len(final), len(existing_rows), len(final) - len(existing_rows)))
    print("kind 分布：" + ", ".join("%s=%d" % (k, kdist[k]) for k in sorted(kdist)))
    print("未决条数：%d" % len(unres_rows))
    if copied:
        print("落盘底本：" + "、".join(copied))
    return 0


if __name__ == "__main__":
    sys.exit(main())
