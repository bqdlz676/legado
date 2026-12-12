# -*- coding: utf-8 -*-
"""
X139 · 单字字典（char_dict.txt）按真实七字段结构重解析与并入。

〔背景〕
X114 一轮把 47,862 行只挑出 10,515 条并入。复核发现其甄别口径有两处结构性误判：
  1. 可选字段（读音/部首/笔画）留空本应记 null，X114 却整行拒收（missingField）；
  2. 来源标签是分号复合串，X114 只取首段 token 比对 kangxi，把后段带
     「康熙字典 / 说文解字 / 玉篇 / 集韻 / 廣韻 …」公版锚点的行一并误判为非公版（nonKangxi）。
本脚本按实测真实七字段结构重解析全量：
  列0 字头 · 列1 读音 · 列2 部首 · 列3 笔画 · 列4 释义 · 列5 来源标签 · 列6 可靠度等级。

〔合规口径（互斥，首因优先）〕
  accepted          字头单字、有真实中文义项、来源带公版字书锚点、等级 high/medium；
  duplicate         字头已在既有种子字典（DictSeedData.CHAR_TSV）；
  headwordEmpty     字头为空；
  headwordMulti     字头非单字；
  incomplete        释义为空或标「待考」；
  unresolved        释义仅标「义未详/未详」，无训释；
  glossEcho         释义仅回声字头 / 单字 / 问号，拆不出中文义项；
  englishGloss      释义为英文译释，无中文义项；
  sourceUnanchored  有中文义项，但来源复合串无公版字书锚点（裸 unihan / ctext-freq）；
  lowTrust          有中文义项与公版锚点，但等级为 low（低可信，不进浏览页）。

〔纪律〕
- 只读取真实资产已有内容，不生成、不补全释义；锚点沿用原表来源列，不臆造出处。
- 不跑 gradle / javac / kotlinc；本脚本为纯 Python 离线脚本。
- 用法：
  python3 data_scripts/build-char-dict-x139.py --check   # 幂等复核，只打印分桶与样例，不写盘
  python3 data_scripts/build-char-dict-x139.py           # 重写 char_dict.txt（accepted 子集，保序七列）并出未并入台账

- 注意：build 以全量母表为输入；台账记录被剔行。若在已裁剪的子集上重复 build，被剔行不再
  出现，台账会相应变短——复核既有产物请用 `--check`，不要在子集上重跑 build 来回流拒收项。
"""
import argparse
import collections
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DICT_REL = os.path.join("app", "src", "main", "assets", "char_dict.txt")
SEED_KT_REL = os.path.join("app", "src", "main", "java", "io", "legado", "app",
                           "help", "dict", "DictSeedData.kt")
LEDGER_REL = os.path.join("docs", "研究", "接线", "未并入-X139.tsv")

DICT_PATH = os.path.join(REPO_ROOT, DICT_REL)
SEED_KT_PATH = os.path.join(REPO_ROOT, SEED_KT_REL)
LEDGER_PATH = os.path.join(REPO_ROOT, LEDGER_REL)

COL_CHAR, COL_PINYIN, COL_RADICAL, COL_STROKES, COL_GLOSS, COL_SOURCE, COL_GRADE = range(7)

HAN_RE = re.compile(r"[一-鿿]")
LATIN_RE = re.compile(r"[A-Za-z]")
# 拼音字母 / 数字 / 标点 / 空白 / 方框 / 引号，拆义项时先剥掉再数汉字
NOISE_RE = re.compile(
    r"[A-Za-z0-9āáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜüê̄ếểêì'’.,，。、；:：·?？!！\-\s□「」『』“”\"（）()\[\]{}]"
)
# 公版字书锚点：来源复合串任一段命中即视为有可回源出处
ANCHOR_RE = re.compile(
    r"康熙|kangxi|說文|说文|说文解字|集韻|集韵|玉篇|字彙|字汇|篇海|類篇|类篇|"
    r"廣韻|广韵|唐韻|川篇|广雅|legacy-seed|長箋|正字通|篇韻"
)
UNRESOLVED_RE = re.compile(r"^(待考|义未详|義未詳|未详|未詳)[。.\s]*$")
# 日本汉字 / 韩文吏读等非汉语字头标记：不入汉语字典子集
FOREIGN_RE = re.compile(r"日本汉字|日本和字|日本語|和字|吏读|吏讀|韩文吏读|韩文|朝鮮|朝鲜|韩语")
GRADE_LOW = "low"

BUCKETS = [
    "accepted", "duplicate", "headwordEmpty", "headwordMulti", "incomplete",
    "unresolved", "glossEcho", "englishGloss", "foreignVariant",
    "sourceUnanchored", "lowTrust",
]

REASON = {
    "duplicate": "字头已在既有种子字典内，重复键不二次收录",
    "headwordEmpty": "字头列为空",
    "headwordMulti": "字头非单字（长度≠1）",
    "incomplete": "释义为空或标注「待考」，无训释可映射",
    "unresolved": "释义仅标「义未详/未详」，无真实训释",
    "glossEcho": "释义仅回声字头/单字/问号，拆不出中文义项",
    "englishGloss": "释义为英文译释，无中文白话义项",
    "foreignVariant": "日本汉字/韩文吏读等非汉语字头变体，不入汉语字典子集",
    "sourceUnanchored": "有中文义项，但来源复合串无公版字书锚点",
    "lowTrust": "有中文义项与公版锚点，但可靠度等级为 low",
    "accepted": "合规子集：单字 + 中文义项 + 公版锚点 + high/medium",
}


def load_seeds():
    """从 DictSeedData.kt 的 CHAR_TSV 块抽既有种子字头（首列）。"""
    seeds = set()
    if not os.path.exists(SEED_KT_PATH):
        return seeds
    in_char = False
    with open(SEED_KT_PATH, encoding="utf-8") as f:
        for line in f:
            if "CHAR_TSV" in line:
                in_char = True
                continue
            if "WORD_TSV" in line:
                in_char = False
            if in_char and "\t" in line and not line.strip().startswith("*"):
                seeds.add(line.split("\t")[0].strip())
    return seeds


def chinese_senses(gloss, head):
    """拆义项；返回剥噪后仍含≥2 个汉字（去字头）的义项列表。"""
    out = []
    for clause in re.split(r"[；;/]", gloss):
        rest = NOISE_RE.sub("", clause).replace(head, "")
        if len(HAN_RE.findall(rest)) >= 2:
            out.append(clause.strip())
    return out


def has_anchor(source):
    for seg in source.split(";"):
        seg = seg.strip()
        if seg and seg != "待考" and ANCHOR_RE.search(seg):
            return True
    return False


def classify(parts, seeds):
    """返回 (桶, 理由)。parts 为七列原始拆分。"""
    char = parts[COL_CHAR].strip()
    pinyin = parts[COL_PINYIN].strip()
    radical = parts[COL_RADICAL].strip()
    strokes = parts[COL_STROKES].strip()
    gloss = parts[COL_GLOSS].strip()
    source = parts[COL_SOURCE].strip()
    grade = parts[COL_GRADE].strip()

    if not char:
        return "headwordEmpty", REASON["headwordEmpty"]
    if len(char) != 1:
        return "headwordMulti", REASON["headwordMulti"]
    if char in seeds:
        return "duplicate", REASON["duplicate"]
    if not gloss or "待考" in gloss:
        return "incomplete", REASON["incomplete"]
    if UNRESOLVED_RE.match(gloss):
        return "unresolved", REASON["unresolved"]
    senses = chinese_senses(gloss, char)
    if not senses:
        han = len(HAN_RE.findall(gloss))
        echo = NOISE_RE.sub("", gloss).replace(char, "").strip()
        if han == 0 or (len(LATIN_RE.findall(gloss)) >= han and echo):
            return "englishGloss", REASON["englishGloss"]
        return "glossEcho", REASON["glossEcho"]
    if FOREIGN_RE.search(gloss):
        return "foreignVariant", REASON["foreignVariant"]
    if not has_anchor(source):
        return "sourceUnanchored", REASON["sourceUnanchored"]
    if grade == GRADE_LOW:
        return "lowTrust", REASON["lowTrust"]
    return "accepted", REASON["accepted"]


def x114_bucket(parts, seeds):
    """复刻 X114 旧口径，供交叉对账（不改产物）。"""
    char = parts[COL_CHAR].strip()
    pinyin = parts[COL_PINYIN].strip()
    radical = parts[COL_RADICAL].strip()
    strokes = parts[COL_STROKES].strip()
    gloss = parts[COL_GLOSS].strip()
    source = parts[COL_SOURCE].strip()
    grade = parts[COL_GRADE].strip()
    if char in seeds:
        return "duplicate"
    if not gloss or "待考" in gloss:
        return "incomplete"
    if LATIN_RE.search(gloss):
        return "english"
    if not pinyin or not radical or not strokes:
        return "missingField"
    if source.split(";")[0].strip() != "kangxi":
        return "nonKangxi"
    if grade == "low":
        return "lowTrust"
    return "accepted"


def parse_rows():
    seeds = load_seeds()
    rows = []
    with open(DICT_PATH, encoding="utf-8") as f:
        for idx, raw in enumerate(f.read().splitlines(), 1):
            if not raw.strip() or raw.startswith("#"):
                continue
            parts = raw.split("\t")
            rows.append((idx, parts, raw))
    return seeds, rows


def bucketize(rows, seeds):
    buckets = collections.defaultdict(list)
    cross = collections.Counter()
    for idx, parts, raw in rows:
        b, reason = classify(parts, seeds)
        buckets[b].append((idx, parts, raw, reason))
        cross[(x114_bucket(parts, seeds), b)] += 1
    return buckets, cross


def cmd_check():
    seeds, rows = parse_rows()
    buckets, cross = bucketize(rows, seeds)
    print(f"种子字头数: {len(seeds)}")
    print(f"总行数: {len(rows)}")
    nf = collections.Counter(len(p) for _, p, _ in rows)
    print(f"字段数分布: {dict(nf)}")
    print("\n=== X139 分桶 ===")
    total = 0
    for b in BUCKETS:
        print(f"  {b}: {len(buckets[b])}")
        total += len(buckets[b])
    print(f"  合计: {total}")

    print("\n=== 交叉对账 X114 → X139 ===")
    for a in ["duplicate", "incomplete", "english", "missingField", "nonKangxi",
              "lowTrust", "accepted"]:
        row = {b: c for (aa, b), c in cross.items() if aa == a}
        print(f"  {a}: " + " ".join(f"{b}={c}" for b, c in sorted(row.items())))

    # accepted 自检：每条必须有中文义项 + 非空公版锚点
    bad = []
    for idx, parts, raw, _ in buckets["accepted"]:
        if not chinese_senses(parts[COL_GLOSS], parts[COL_CHAR].strip()) \
                or not has_anchor(parts[COL_SOURCE]):
            bad.append(idx)
    print(f"\naccepted 自检违规: {len(bad)} {bad[:10]}")

    for b in BUCKETS:
        if b == "accepted":
            continue
        print(f"\n--- {b} 样例 ---")
        for idx, parts, raw, reason in buckets[b][:6]:
            print(f"  行{idx}: {parts[COL_CHAR]} | {parts[COL_GLOSS][:30]} | "
                  f"{parts[COL_SOURCE][:28]} | {parts[COL_GRADE]}")
    return 0 if not bad else 1


def _esc(text):
    """台账 TSV 转义：把字段内制表符/换行写成字面量，避免破坏列结构。"""
    return text.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")


def cmd_build():
    seeds, rows = parse_rows()
    buckets, _ = bucketize(rows, seeds)

    accepted = buckets["accepted"]
    # 保序写回七列原格式；字段值沿用原表，不补不造
    with open(DICT_PATH, "w", encoding="utf-8", newline="\n") as f:
        for idx, parts, raw, _ in accepted:
            f.write("\t".join(parts) + "\n")

    # 未并入台账：原行号 / 字头 / 桶 / 理由 / 来源 / 原始行（字段内制表符已转义）
    os.makedirs(os.path.dirname(LEDGER_PATH), exist_ok=True)
    reject = [b for b in BUCKETS if b != "accepted"]
    with open(LEDGER_PATH, "w", encoding="utf-8", newline="\n") as f:
        f.write("原行号\t字头\t桶\t理由\t来源\t原始行\n")
        for b in reject:
            for idx, parts, raw, reason in buckets[b]:
                f.write(f"{idx}\t{_esc(parts[COL_CHAR])}\t{b}\t{_esc(reason)}\t"
                        f"{_esc(parts[COL_SOURCE])}\t{_esc(raw)}\n")

    print(f"并入写回: {len(accepted)} 条 → {DICT_REL}")
    print(f"未并入台账: {sum(len(buckets[b]) for b in reject)} 条 → {LEDGER_REL}")
    for b in reject:
        print(f"  {b}: {len(buckets[b])}")
    return 0


def main():
    ap = argparse.ArgumentParser(description="X139 单字字典重解析并入")
    ap.add_argument("--check", action="store_true", help="幂等复核，不写盘")
    args = ap.parse_args()
    if args.check:
        sys.exit(cmd_check())
    sys.exit(cmd_build())


if __name__ == "__main__":
    main()
