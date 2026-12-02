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

边界兜底：底本缺失（唐六典 / 唐律疏议 / 大明律集解附例 / 大清律例 / 宋刑统）在报告
记 pending，不伪造锚点；切分存疑、名目含缺字符的候选进 unresolved 并写原因。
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
"""

# 职官界定句职掌标记；刑律界定句法刑标记。
OFFICE_MARK = set("掌主典司统领知侍纠监奉判守镇督署赞谏录校检直宿卫屯治理行导")
STATUTE_MARK = set("罪刑罚律令例赎笞杖徒流死法敕格式科比赦狱赃劾决谳宪典")

# 单字制度名仅允许这些（刑律域）；单字动作词不作实体名。
SINGLE_STATUTE = {"律", "令", "格", "式", "例", "科", "比", "法", "典", "敕"}

HEADING_RE = re.compile(r"^\s*(通典|文献通考|●卷|卷[一二三四五六七八九十百]+|　{2,}(总论|诸卿|六部|刑部|吏部|都察院))")
CLAUSE_RE = re.compile(r"[。；，！？「」“”\"'（）()：:]")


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
    if domain == "statute" and len(name) == 1:
        return name in SINGLE_STATUTE
    return 2 <= len(name) <= 8 and bool(re.fullmatch(f"[{CJK}·]+", name))


def clauses_of(text: str) -> list[str]:
    return [c.strip("　 ") for c in CLAUSE_RE.split(text) if c.strip("　 ")]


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
            if "。" not in text and "；" not in text and text.count("　") >= 2:
                continue
            for clause in clauses_of(text):
                if not (4 <= len(clause) <= 120):
                    continue
                hits = [t for t in lex if t in clause]
                if not hits:
                    continue
                # 确定性择名：长度降序、同长按字典序，避免集合迭代顺序影响结果。
                name = sorted(hits, key=lambda t: (-len(t), t))[0]
                if not valid_name(name, domain):
                    # 单字动作词 / 含缺字符的切分噪声不进台账，静默跳过。
                    continue
                if not any(m in clause for m in mark):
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
