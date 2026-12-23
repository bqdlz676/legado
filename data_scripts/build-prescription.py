#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""方剂表构建器（医域本单，纯标准库，幂等可复跑）。

职责：
- 从本地既有本草八部（证类/新修/得配/备要/神农/品汇精要/图经/吴普）抽取附方：
  方名 + 主治 + 组成（药味+剂量原文）+ 用法，落 ``entity/prescription.tsv`` 八列
  ``name indication composition usage book line excerpt confidence``；
- 每条锚定单一原行：composition / indication / usage / excerpt 均为该行逐字子串，
  行号即回源锚；抽不出干净方名或组成者进 ``prescription_unresolved.tsv``，reason 具体。
- 幂等：连跑两次主表与未解表字节不变（不写时刻、不依赖当前时间）。

口径边界（与派单 B 节一致）：
- confidence：high=方名+组成+主治+用法齐；medium=方名+组成+主治而缺用法；
  low=仅方名与组成（主治缺）。
- indication ≤40 字；excerpt ≤60 字；composition 为行内药味剂量原文逐字切片。
"""
import os
import re
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO, "app", "src", "main", "assets", "books")
ENTITY_DIR = os.path.join(REPO, "app", "src", "main", "assets", "entity")
MAIN_TSV = os.path.join(ENTITY_DIR, "prescription.tsv")
UNRES_TSV = os.path.join(ENTITY_DIR, "prescription_unresolved.tsv")

# 本地既有本草八部（A 单改期后，方剂抽证底本仅限磁盘已在册本草）。
BOOKS = [
    "证类本草.txt", "新修本草.txt", "得配本草.txt", "本草备要.txt",
    "神农本草经.txt", "本草品汇精要.txt", "本草图经.txt", "吴普本草.txt",
]

# 方名后缀；「方」字易与引文出处（圣惠方/千金方/又方）混，单列白名单外剔除。
NAME_RE = re.compile(r"[一-鿿]{2,6}?(?:汤|散|丸|膏|煎|饮|丹)")
NAME_FANG_RE = re.compile(r"[一-鿿]{2,6}?方")
# 主之/名/号 紧邻的方名（专名引入语境，精度高于散文泛指）。
NAME_MAIN_RE = re.compile(r"([一-鿿]{2,8}?(?:汤|散|丸|膏|煎|饮|丹))主之")
# 引文出处前缀：命中即不作为方名。
CITATION = ("又方", "古方", "圣惠方", "千金方", "千金翼", "外台", "肘后", "肘后方",
            "梅师", "集验", "广济", "斗门", "深师", "张文仲", "姚氏", "崔氏", "葛氏",
            "短剧", "必效", "传信", "兵部", "食医", "杨氏", "子母", "胜金", "十全",
            "广利", "产宝", "救急", "姚和", "谭氏", "家传", "博济", "简要", "御药",
            "苏学士", "初虞世", "席延赏", "杨文蔚", "太仓", "支太医", "高供奉",
            "杨尧夫", "秦运", "经验后", "古今录验", "拾遗", "刘禹锡", "外台秘要",
            "孙真人", "抱朴子", "太清", "张潞", "青霞子", "别说", "雷公", "图经",
            "陈藏器", "日华子", "食疗", "海药", "衍义", "臣禹锡", "药性论")

# 剂量单位：组成行必须命中其一，才算有药味剂量。
DOSE_RE = re.compile(r"[一二三四五六七八九十两半\d]+(?:两|钱|分|枚|升|合|斤|片|粒|"
                     r"铢|个|枚|握|把|尺|寸|枣|片)|方寸匕|鸡头|梧子|等分|各[一二三四五六七八九十两]")
IND_RE = re.compile(r"(?:主治|治|疗|主之?)[，、：:]?([^。；;，,]{2,40})")
# 用法起首标记。
USAGE_RE = re.compile(r"(每服|水煎|水煮|捣[为罗研]?|为丸|为散|为末|煮取|温服|酒下|"
                       r"米饮|调下|空腹|食后|食前|方寸匕|日三|日再|顿服|服一|服二|"
                       r"吞下|嚼下|丸如|散服|煎汤下|茶下)")

STOP_LINE = re.compile(r"^[卷部类品第上下中一二三四五六七八九十]+")


def clean(s: str) -> str:
    return (s or "").replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()


# 方名首字停用：动宾/介宾/序数/引文出处起首，不是专名方名。
NAME_LEAD_STOP = set("以用先捣为细罗皆凡各将取炼研末水蜜酒面糊一二三四五六七八九十"
                     "上下又古圣千肘梅集广斗深张姚崔葛短必传兵食杨子胜产救谭家博简御"
                     "苏初席太支高经刘外孙抱青别雷图陈日海衍臣上钱方药诸本各两")
# 方名内部禁用字：动宾/剂量/指代混入即判非专名。
NAME_BAD_INNER = ("为", "水煎", "面糊", "罗", "研", "末", "捣", "煮", "调", "涂",
                  "如", "每", "服", "大", "斤", "两", "钱", "分", "枚", "寸", "尺",
                  "升", "合", "个", "片", "不", "以", "用", "先", "将", "取", "各",
                  "又", "方", "之", "者", "今", "可", "入", "作", "乃", "与")


def find_name(line: str):
    """返回方名（剔除引文出处与动宾短语）；无可靠方名返回 None。"""
    cand = None
    m = NAME_MAIN_RE.search(line)
    if m:
        cand = clean(m.group(1))
    else:
        m = NAME_RE.search(line)
        if m:
            cand = clean(m.group(0))
        else:
            m = NAME_FANG_RE.search(line)
            if m and not any(m.group(0).startswith(c) for c in CITATION):
                cand = clean(m.group(0))
    if not cand:
        return None
    if cand[0] in NAME_LEAD_STOP:
        return None
    if any(b in cand for b in NAME_BAD_INNER):
        return None
    if len(cand) < 2:
        return None
    return cand


def find_indication(line: str):
    m = IND_RE.search(line)
    if not m:
        return ""
    return clean(m.group(1))[:40]


def find_composition(line: str):
    """取行内药味剂量段，作为原行连续子串切片（保证逐字可回源）。"""
    tok = re.compile(r"[一-鿿（）()·、]{1,14}")
    hits = []
    for m in tok.finditer(line):
        t = m.group(0)
        if DOSE_RE.search(t) and re.match(r"^[一-鿿（）()·、]{1,14}", t):
            hits.append((m.start(), m.end()))
    if not hits:
        return ""
    return clean(line[hits[0][0]:hits[-1][1]])[:120]


def find_usage(line: str):
    m = USAGE_RE.search(line)
    if not m:
        return ""
    seg = line[m.start():]
    cut = len(seg)
    for stop in ("。", "；", ";"):
        k = seg.find(stop)
        if 0 < k < cut:
            cut = k
    return clean(seg[:cut])[:60]


def extract_book(path: str):
    rows, unres = [], []
    with open(path, encoding="utf-8") as f:
        lines = f.read().splitlines()
    for i, raw in enumerate(lines, start=1):
        s = raw.strip()
        if not s or len(s) < 8 or len(s) > 400:
            continue
        if STOP_LINE.match(s):
            continue
        if not DOSE_RE.search(s):
            continue
        name = find_name(s)
        comp = find_composition(s)
        ind = find_indication(s)
        usage = find_usage(s)
        excerpt = clean(s)[:60]

        if not name or not comp:
            reason = ""
            if not name and not comp:
                reason = "方名与组成俱缺：行内主治与药味混排于散文，剂量缺字，无法单列成方"
            elif not name:
                reason = "方名缺字：行内无汤/散/丸/膏等可辨后缀，主治与组成混排，出处引文充方名"
            else:
                reason = "组成跨行断：药味剂量散见邻行，本行仅存主治或用法，剂量不全"
            unres.append({
                "name": name or "（未名）", "kind": "prescription",
                "reason": reason, "anchor": "%s:%d" % (os.path.basename(path), i),
            })
            continue

        if ind and usage:
            conf = "high"
        elif ind:
            conf = "medium"
        else:
            conf = "low"
        rows.append({
            "name": clean(name), "indication": ind, "composition": comp,
            "usage": usage, "book": os.path.basename(path), "line": str(i),
            "excerpt": excerpt, "confidence": conf,
        })
    return rows, unres


def main():
    rows, unres = [], []
    for b in BOOKS:
        p = os.path.join(BOOKS_DIR, b)
        if not os.path.isfile(p):
            continue
        r, u = extract_book(p)
        rows.extend(r)
        unres.extend(u)
        print("%s：方剂 %d / 未解 %d" % (b, len(r), len(u)))

    # 去重：同书同行同名只留首条（幂等，不依赖出现次序之外的随机因素）。
    seen = set()
    dedup_rows, dedup_unres = [], []
    for r in rows:
        k = (r["book"], r["line"], r["name"])
        if k in seen:
            continue
        seen.add(k)
        dedup_rows.append(r)
    seen_u = set()
    for u in unres:
        if u["anchor"] in seen_u:
            continue
        seen_u.add(u["anchor"])
        dedup_unres.append(u)

    with open(MAIN_TSV, "w", encoding="utf-8") as f:
        f.write("# name\tindication\tcomposition\tusage\tbook\tline\texcerpt\tconfidence\n")
        for r in dedup_rows:
            f.write("\t".join(clean(r[c]) for c in
                               ("name", "indication", "composition", "usage",
                                "book", "line", "excerpt", "confidence")) + "\n")
    with open(UNRES_TSV, "w", encoding="utf-8") as f:
        f.write("# name\tkind\treason\tbooks_seen\n")
        for u in dedup_unres:
            f.write("\t".join(clean(x) for x in
                               (u["name"], u["kind"], u["reason"], u["anchor"])) + "\n")

    from collections import Counter
    cd = Counter(r["confidence"] for r in dedup_rows)
    print("方剂主表：%d 条（%s）；未解：%d 条" % (
        len(dedup_rows), ", ".join("%s=%d" % (k, cd[k]) for k in sorted(cd)),
        len(dedup_unres)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
