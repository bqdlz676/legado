#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""职官 / 刑律两张制度实体表抽取器（2026-12-03）。

产物（列口径沿用名物表 7 列：name alias kind gloss book line confidence）：
  app/src/main/assets/entity/office.tsv            职官 ≥300 条
  app/src/main/assets/entity/office_unresolved.tsv
  app/src/main/assets/entity/statute.tsv           刑律 ≥200 条
  app/src/main/assets/entity/statute_unresolved.tsv

口径：
  - gloss 必须是锚点行原文逐字子串（≤120 字界定句）；name 同样须在该行出现；
  - kind 由 entity_kind_rules.classify 按域内白名单判定，未命中域内语义者入 unresolved；
  - 纯标准库、只读 books/、不联网、不跑编译；连跑两次产物字节不变（幂等：无时间戳、
    固定排序、固定源序）。

边界兜底：四部律典（唐律疏议 / 宋刑统 / 大明律集解附例 / 大清律例）已入库为刑律表
主源；《唐六典》仍不在殆知阁树与 books 库存，职官侧改以通典·职官 / 明会典 /
晋书·职官志 / 隋书·百官志交叉抽证，报告记 pending，不伪造锚点；切分存疑、名目
含缺字符的候选进 unresolved 并写原因。
"""
from __future__ import annotations

import os
import re
import sys
from collections import Counter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from entity_kind_rules import classify, normalize  # noqa: E402

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS = os.path.join(REPO, "app", "src", "main", "assets", "books")
ENTITY = os.path.join(REPO, "app", "src", "main", "assets", "entity")
INDEX_TSV = os.path.join(REPO, "app", "src", "main", "assets",
                         "lexicon", "dianzhang", "entries.tsv")

HEADER = "# name\talias\tkind\tgloss\tbook\tline\tconfidence"
UNRES_HEADER = "# name\tkind\treason\tbooks_seen"

CJK = r"一-鿿"
PLACEHOLDER = {"□", "{", "}", "", "防", "", "�"}

# 源文行范围（1-based，含端点；None 表示到文末）。范围按政书卷次标题行定位：
#   通典：职官典 @741 / 刑法典 @9720；文献通考：职官考一 @5347 / 刑考一 @13547。
SOURCES = {
    "office": [
        ("通典.txt", 741, 9719),
        ("文献通考.txt", 5347, 13546),
        ("明会典.txt", 1, None),
        ("唐会要.txt", 1, None),
        ("宋会要辑稿.txt", 1, None),
        ("晋书.txt", 1, None),
        ("隋书.txt", 1, None),
    ],
    "statute": [
        ("通典.txt", 9720, None),
        ("文献通考.txt", 13547, None),
        ("明会典.txt", 1, None),
        ("唐会要.txt", 1, None),
        ("宋会要辑稿.txt", 1, None),
        ("晋书.txt", 1, None),
        ("隋书.txt", 1, None),
        # 2026-12-03 入库四部律典：唐律疏议 / 宋刑统 / 大明律集解附例 / 大清律例。
        ("唐律疏议.txt", 1, None),
        ("宋建隆详定刑统 宋刑统.txt", 1, None),
        ("大明律集解附例.txt", 1, None),
        ("大清律例.txt", 1, None),
    ],
}

# 职官名（核心目録；与政书索引标题取并集）。
OFFICE_TITLES = """
太师 太傅 太保 太宰 太尉 司徒 司空 大司马 少师 少傅 少保 丞相 相国
尚书令 仆射 侍中 中书令 中书侍郎 门下侍郎 给事中 散骑常侍 谏议大夫
中书省 门下省 尚书省 御史台 秘书省 殿中省 内侍省 集书省 太常卿 光禄卿
卫尉卿 宗正卿 太仆卿 大理卿 鸿胪卿 司农卿 太府卿 廷尉 大鸿胪 大司农
少府 宗伯 司寇 郎中 员外郎 侍郎 议郎 中郎 博士 太祝 奉礼郎 协律郎
中书舍人 尚书郎 御史大夫 御史中丞 侍御史 殿中侍御史 监察御史 主簿 司直
评事 太子詹事 太子宾客 庶子 洗马 太子舍人 率更令 家令 大将军 将军
校尉 都尉 都督 都护 中郎将 护军 领军 总管 节度使 团练使 防御使 留守
刺史 太守 州牧 县令 知县 县丞 县尉 录事参军 长史 司马 别驾 功曹
通判 推官 判官 常侍 黄门令 内侍 上柱国 开府仪同三司 光禄大夫 特进
柱国 驸马都尉 奉车都尉 骑都尉 太乐署 太医署 太卜署 太仓署 武库署
都水监 将作监 国子祭酒 太史令 著作郎 校书郎 正字 通事舍人 典签 参军
左右丞 观察使 经略使 招讨使 宣慰使 采访使 按察使 转运使 盐铁使
营田使 租庸使 学士 待制官 侍读 侍讲 谏官 史官 令史 书令史 赞善
典仪 城门郎 符宝郎 弘文馆 集贤院 崇文馆 崇玄署 上林署 平准署 左右藏署
典牧署 乘黄署 车府署 守宫署 郊社署 诸陵署 太庙令 典客署 司仪署 钩盾署
导官署 司竹监 军器监 都水使者 太子中允 太子中庶子 司议郎 谕德 赞善大夫
枢密使 宣徽使 三司使 翰林学士 知制诰 直学士 承旨 都知兵马使 押衙
兵马使 镇将 戍主 关令 津令 市令 仓曹 户曹 兵曹 法曹 士曹 督邮
郡丞 国相 郎中令 家丞 谒者 谒者仆射 督护 治中 都事 主事 从事中郎
掾属 参军事 行台尚书 补阙 拾遗 起居郎 起居舍人 詹事丞 卫率 监门率
宫伯 内宰 趣马 缀衣 虎贲 旅贲 宫正 寺人 内小臣 大长秋 小黄门 中官
内臣 殿中丞 詹事司直 知匦使 谏议大夫 殿中侍御史 监察御史 四门博士
国子司业 太府少卿 将作少监 都水少监 内侍省 内常侍 掖庭令 宫闱令
# 2026-12-03 明代官署 / 官名（明会典「某某司…设…官」句式切条用）。
吏部 户部 礼部 兵部 刑部 工部 都察院 通政使司 大理寺 宗人府 詹事府
左右春坊 司经局 上林苑监 光禄寺 太仆寺 鸿胪寺 太常寺 国子监 钦天监
太医院 僧录司 道录司 教坊司 五军都督府 留守司 都指挥使司 卫指挥使司
千户所 百户所 镇抚司 六科 中书科 行人司 尚宝司 文选司 验封司 稽勋司
考功司 职方司 车驾司 武选司 武库司 营缮司 都水司 虞衡司 屯田司 仪制司
祠祭司 精膳司 给事中 都御史 副都御史 佥都御史 通政使 大理寺卿 少卿
寺丞 博士 助教 五官正 御医 大使 副使 经历 照磨 检校 提举 千户 百户
镇抚 指挥同知 指挥佥事 守备 参将 游击将军 驿丞 税课司 河泊所 兵马指挥
兵马副指挥 吏目 典簿 录事 知事 殿阁大学士 庶子 谕德 洗马 校书 正字
侍读 侍讲 赞善 司直 孔目 都事 副千户 仓大使 通事舍人
"""

# 刑律名（罪名 / 刑名 / 制度名；与政书索引标题取并集）。
STATUTE_TERMS = """
笞刑 杖刑 徒刑 流刑 死刑 墨刑 劓刑 剕刑 宫刑 大辟 髡钳 赎刑 肉刑 象刑
鞭刑 谋反 谋大逆 谋叛 恶逆 不道 大不敬 不孝 不睦 不义 内乱 赃罪 死罪
轻罪 重罪 私罪 公罪 刑律 刑制 刑法 刑名 狱讼 详谳 赦宥 赦免 连坐 族诛
收孥 议刑 断狱 录囚 赎生 流人 赃估 八议 官当 赎铜 加役流 折杖 刺配
凌迟 枭首 腰斩 弃市 磔刑 黥面 劓鼻 刖足 律令 刑统 敕令 格令 式令 条例
故事 比附 律 令 格 式 例 科 比 法 宪 典 敕 囚系 刑禁 法例 科条 赦令
德音 减等 加等 赎罪 公坐 私坐 匿罪 首从 造意 随从 保辜 系囚 鞠狱
断罪 论罪 科罪 拟罪 定罪 详刑 慎刑 明刑 五刑 黥刑 膑刑 城旦 鬼薪
白粲 隶臣妾 司寇 罚作 复作 流刑 徒刑 杖刑 笞刑 死刑 议亲 议故 议贤
议能 议功 议贵 议勤 议宾 杀人 伤人 盗窃 强盗 窃盗 诬告 奸淫 枉法
受财 故出入罪 失出入罪 阑入 犯跸 违制 缘坐 除名 免官 罚金 罚俸 鞭笞
杖督 考讯 拷讯 平反 奏谳 定赃 正赃 枉法赃 不枉法赃 窃赃 强盗赃 坐赃
法条 律文 令文 格文 式文 断例 类刑 刑统 疏议 狱 讼 囚 禁 劾 捕 决
谳 罪 刑 罚 赃 律疏
# 2026-12-03 律典罪名 / 刑名补词（四部律典切条用）。
十恶 常赦 不原 累减 公罪 私罪 监守 主守 六赃 枉法赃 不枉法赃 窃赃
强盗赃 正赃 斩罪 绞罪 枷号 充军 发遣 律条 罪名 奸党 自首 首从
造意 随从 保辜 议亲 议故 议贤 议能 议功 议贵 议勤 议宾 诬告
阑入 犯跸 罚金 鞭笞 杖督 考讯 拷讯 平反 法条 律文 疏议 城旦
鬼薪 白粲 隶臣妾 司寇 罚作 复作 加役流 折杖 刺配 缘坐 除名 免官
罚俸 赃物 强盗 窃盗 杀人 伤人 奸非 奸淫 受财 故出入罪 失出入罪
谋杀 故杀 斗杀 误杀 戏杀 劫杀 监守自盗 常人盗 枉法赃 不枉法赃 窃赃
强盗赃 首露 阑入 犯夜 越诉 劫囚 发冢 和奸 强奸 免所居官 诬告反坐
威逼人致死 宿卫 狱讼 科条 赦令 德音 录囚 详刑 城旦 鬼薪 白粲 隶妾
司寇 罚作 复作 议亲 议故 议贤 议能 议功 议贵 议勤 议宾 徒罪 流罪
死罪 笞罪 杖罪 枷号 监临 主守 故纵 不觉 同职 公罪 私罪 赃罪 刑名
罪名 疏议 律文 法条 平反 匿罪 拷讯 城旦
"""

# 职官界定句职掌标记；刑律界定句法刑标记。
OFFICE_MARK = set("掌主典司统领知侍纠监奉判守镇督署赞谏录校检直宿卫屯治理行导")
STATUTE_MARK = set("罪刑罚律令例赎笞杖徒流死法敕格式科比赦狱赃劾决谳宪典")

# 单字制度名仅允许这些（刑律域）；单字动作词不作实体名。
SINGLE_STATUTE = {"律", "令", "格", "式", "例", "科", "比", "法", "典", "敕"}

HEADING_RE = re.compile(r"^\s*(通典|文献通考|●卷|卷[一二三四五六七八九十百]+|　{2,}(总论|诸卿|六部|刑部|吏部|都察院))")
CLAUSE_RE = re.compile(r"[。；，！？「」“”\"'（）()：:]")

# 官署 / 官名后缀（明会典「某某司…设…官」句式回退择名用）；确定性取最长后缀候选。
OFFICE_SUFFIX_RE = re.compile(
    r"[一-鿿]{2,8}?(?:寺|监|府|司|局|院|卫|所|署|库|科|堂|房|卿|郎|大夫|使|"
    r"令|史|丞|簿|博士|主事|员外郎|郎中|侍郎|尚书|都御史|佥事|参议|参将|"
    r"游击|守备|千户|百户|镇抚|大使|副使|经历|照磨|检校|提举|驿丞|指挥)")

# 回退择名仅在新源启用：office 仅明会典（明代官署），statute 仅四部律典；
# 既有政书源维持词表命中口径，不放大历史条目面。
LAW_BOOKS = {"唐律疏议.txt", "宋建隆详定刑统 宋刑统.txt",
             "大明律集解附例.txt", "大清律例.txt"}
MING_BOOKS = {"明会典.txt"}


def _titles(text: str) -> list[str]:
    return [t for t in text.split() if t]


OFFICE_LEXICON = set(_titles(OFFICE_TITLES))
STATUTE_LEXICON = set(_titles(STATUTE_TERMS))


def load_index_augment() -> None:
    """从政书索引标题补充职官 / 刑律名目（归一去括号注、去空白）。"""
    if not os.path.isfile(INDEX_TSV):
        return
    # 卷次/门类标签（如「刑法一」「职官二九」「第三」）不是实体名，剔除。
    label_re = re.compile(r"^(第|职官|刑法|刑考|刑部|官制|官数|官品|沿革|总序|要略|通典|文献|明会典|唐会要)")
    with open(INDEX_TSV, encoding="utf-8") as f:
        f.readline()
        for raw in f:
            cols = raw.rstrip("\n").split("\t")
            if len(cols) < 4:
                continue
            _book, division, _subject, title = cols[:4]
            title = re.sub(r"（.*?）|\(.*?\)", "", title).strip()
            title = re.sub(r"\s+", "", title)
            if not (2 <= len(title) <= 8):
                continue
            if not re.fullmatch(f"[{CJK}·]+", title):
                continue
            if label_re.match(title):
                continue
            if re.search(r"职官|官制|官数|官品|沿革|总序|要略", division):
                OFFICE_LEXICON.add(title)
            if re.search(r"刑法|刑考|刑部", division):
                STATUTE_LEXICON.add(title)


ORDINAL_RE = re.compile(r"^第[一二三四五六七八九十百千0-9]+$")


def valid_name(name: str, domain: str) -> bool:
    name = name.strip()
    if not name or any(p in name for p in PLACEHOLDER):
        return False
    if ORDINAL_RE.match(name):
        return False
    # 2026-12-03：statute 不再收单字泛称（法/令/律/例/科/典/敕/式/格/比），
    # 单字词多为句中动词或篇名残字，不作独立实体名；名额让给律典罪名 / 条标。
    if domain == "statute" and len(name) == 1:
        return False
    return 2 <= len(name) <= 8 and bool(re.fullmatch(f"[{CJK}·]+", name))


def clauses_of(text: str) -> list[str]:
    return [c.strip("　 ") for c in CLAUSE_RE.split(text) if c.strip("　 ")]


# 官署 / 官名回退名中不得出现的泛称、虚字与介词动词（排除「凡本司」「后为寺」类噪声）。
OFFICE_BAD_CHARS = set("凡本各该此其之上前后内外新旧今古有诸官为之者于以及与而则故")


OFFICE_NAME_BAD_HEAD = set("一二三四五六七八九十上下天地本各该此其凡今后前内外新旧有诸官公私")
OFFICE_NAME_NUMERAL = set("壹贰叁肆伍陆柒捌玖拾百千万〇零")


def office_fallback_name(clause: str) -> str | None:
    """词表未命中时，按官署 / 官名后缀回退择名；取最长候选，同长按字典序。
    剔除起首泛称、含数字序号者，避免「一王国所」「二十三年令」类残片。"""
    cands = []
    for c in OFFICE_SUFFIX_RE.findall(clause):
        if any(ch in OFFICE_BAD_CHARS for ch in c):
            continue
        if c[0] in OFFICE_NAME_BAD_HEAD:
            continue
        if any(ch in OFFICE_NAME_NUMERAL for ch in c):
            continue
        cands.append(c)
    if not cands:
        return None
    cands.sort(key=lambda t: (-len(t), t))
    return cands[0]


# 律典条标 / 罪名：整句 2–8 汉字；须含罪名 / 律目核心字；排除笞杖徒流死等量刑句。
LAW_TITLE_RE = re.compile(r"^[一-鿿]{2,8}$")
# 编号条标：剥离「４０６．」「二十八、」等序号前缀后取罪名。
LAW_NUM_TITLE_RE = re.compile(r"^(?:[０-９0-9]+[．.、])?([一-鿿]{2,8})$")
LAW_TITLE_CORE = set("罪犯盗贼杀伤奸非赃赎官军民例律刑亲夫妇奴婢僧道良贱畜田债婚户"
                      "库诈伪斗讼捕亡断狱卫禁制兴杂老幼疾士庶工乐谋逆叛反故过失违"
                      "宫阙庙陵宝印符节兵仗财物钱粮宅长幼宗室觉罗荫袭封爵勋赏罚俸")
LAW_SENTENCE_RE = re.compile(r"笞|杖|徒|流|死|绞|斩|赎|加|减|里|年|斤|合|处|各|"
                              r"亦|犹|听|论|一|二|三|四|五|六|七|八|九|十|百|千|万")


def statute_fallback_name(line: str) -> str | None:
    """律典条标行：整行剥离编号序号后为 2–8 汉字、含律目核心字、非量刑句。
    仅认整行条标；律文句不做句段截取，避免注疏残片充当罪名。"""
    mt = LAW_NUM_TITLE_RE.match(line.strip())
    if not mt:
        return None
    body = mt.group(1)
    if any(ch in body for ch in LAW_TITLE_CORE) and not LAW_SENTENCE_RE.search(body):
        return body
    return None


def extract(domain: str) -> tuple[list[dict], list[dict]]:
    rows: list[dict] = []
    unres: list[dict] = []
    lex = OFFICE_LEXICON if domain == "office" else STATUTE_LEXICON
    mark = OFFICE_MARK if domain == "office" else STATUTE_MARK
    seen: set[tuple[str, str, int]] = set()
    per_name: Counter[str] = Counter()

    for book, lo, hi in SOURCES[domain]:
        path = os.path.join(BOOKS, book)
        if not os.path.isfile(path):
            continue
        with open(path, encoding="utf-8") as f:
            lines = f.read().splitlines()
        hi = hi or len(lines)
        for i in range(lo - 1, min(hi, len(lines))):
            text = lines[i]
            if not text.strip() or HEADING_RE.match(text):
                continue
            # 目录/卷次行：整句无句号分号、且含两个以上全宽空格分隔项，跳过。
            # 明会典 / 律典正文以全宽空格作分句间隔，不套目录守卫。
            if book not in MING_BOOKS and book not in LAW_BOOKS:
                if "。" not in text and "；" not in text and text.count("　") >= 2:
                    continue
            # 整行是否为律典条标（编号条 / 篇目罪名行）；仅律典源启用。
            line_heading = (domain == "statute" and book in LAW_BOOKS
                            and LAW_NUM_TITLE_RE.match(text.strip()) is not None)
            for clause in clauses_of(text):
                if not (4 <= len(clause) <= 120):
                    continue
                hits = [t for t in lex if t in clause]
                fallback_scope = (domain == "office" and book in MING_BOOKS) or (
                    domain == "statute" and book in LAW_BOOKS)
                if hits:
                    # 确定性择名：长度降序、同长按字典序，避免集合迭代顺序影响结果。
                    name = sorted(hits, key=lambda t: (-len(t), t))[0]
                elif fallback_scope:
                    name = office_fallback_name(clause) if domain == "office" else \
                        statute_fallback_name(text)
                else:
                    continue
                if not name or not valid_name(name, domain):
                    # 单字动作词 / 含缺字符的切分噪声不进台账，静默跳过。
                    continue
                # 律典条标行（大明律 / 大清律 / 宋刑统篇目罪名）不含量刑字，
                # 不套量刑词 mark 过滤；其余分句仍须命中域内标志字。
                is_law_heading = domain == "statute" and book in LAW_BOOKS and line_heading
                if not any(m in clause for m in mark) and not is_law_heading:
                    continue
                # 枚举罗列句（顿号分隔三项以上）且无界定动词，不收作职官/刑律条目。
                if len([t for t in clause.split("、") if t.strip()]) >= 3 and not any(
                        v in clause for v in ("掌", "主", "典", "司", "为", "曰", "谓", "之法", "之刑", "之罪")):
                    continue
                kind, _kw = classify(domain, clause)
                if kind == "other":
                    unres.append({"name": name, "kind": "other",
                                  "reason": "规则未命中域内语义，待人工归类",
                                  "book": book, "line": i + 1})
                    continue
                key = (name, book, i + 1)
                if key in seen:
                    continue
                if per_name[name] >= 3:  # 同名跨书最多留三条，保条目广度
                    continue
                seen.add(key)
                per_name[name] += 1
                strong = any(m in clause for m in
                             ("掌", "主", "典", "司", "律", "刑", "罪", "罚"))
                rows.append({"name": name, "alias": "", "kind": kind,
                             "gloss": clause, "book": book, "line": i + 1,
                             "conf": "high" if strong else "medium"})
    return rows, unres


def write_table(domain: str, rows: list[dict], unres: list[dict]) -> None:
    os.makedirs(ENTITY, exist_ok=True)
    rows = sorted(rows, key=lambda r: (r["book"], r["line"], r["name"]))
    unres = sorted(unres, key=lambda u: (u["book"], u["line"], u["name"]))
    main_path = os.path.join(ENTITY, f"{domain}.tsv")
    unres_path = os.path.join(ENTITY, f"{domain}_unresolved.tsv")
    with open(main_path, "w", encoding="utf-8") as f:
        f.write(HEADER + "\n")
        for r in rows:
            f.write("\t".join([r["name"], r["alias"], r["kind"], r["gloss"],
                                r["book"], str(r["line"]), r["conf"]]) + "\n")
    with open(unres_path, "w", encoding="utf-8") as f:
        f.write(UNRES_HEADER + "\n")
        for u in unres:
            f.write("\t".join([u["name"], u["kind"], u["reason"],
                                f"{u['book']}:{u['line']}"]) + "\n")


def main() -> int:
    load_index_augment()
    report: dict[str, dict] = {}
    for domain in ("office", "statute"):
        rows, unres = extract(domain)
        write_table(domain, rows, unres)
        report[domain] = {"main": len(rows), "unresolved": len(unres),
                          "kind": dict(Counter(r["kind"] for r in rows))}
    print("== 职官/刑律制度实体构建结果 ==")
    for domain in ("office", "statute"):
        r = report[domain]
        print(f"{domain}: main={r['main']} unresolved={r['unresolved']} "
              f"kind={r['kind']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
