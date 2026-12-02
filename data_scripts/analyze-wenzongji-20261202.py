#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""集藏·文总集 剖数（第二交付，只读语料，纯标准库，幂等）。

在本单新入库的 75 部总集上统计四类可抽取候选，供典故库 / 人物出场 / 名物 / 地理补底：
  ① 「《书名》曰/云」式引文条目；
  ② 人名出现频次前 50（说话人 heuristic，候选非定论）；
  ③ 器物 / 服饰 / 建筑名候选（后缀命中）；
  ④ 地名候选（后缀命中）。

每类给实测条数、正则与 5 条样证（书名 + 行号 + 原句）。候选均为后缀/句式启发式，
不做同名消歧与实体定论；结果写 ``_cache/wenzongji-profile-20261202.json``。
"""
import json
import os
import re
from collections import Counter

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
MANIFEST = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                        "wenzongji-import-20261202.json")
PROFILE = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                       "wenzongji-profile-20261202.json")

CJK = r"一-鿿"

# 目录/提要/馆臣署名行不计入样证（这些行不是散文正文，后缀命中失真）。
NONPROSE = ("谨案", "提要", "总纂", "总校", "目录", "集部", "钦定四库",
            "卷一", "巻一", "书名页")


def _prose(line: str) -> bool:
    return not any(k in line for k in NONPROSE)

# ① 引文：《书名》后接 曰/云/言/谓/称/记/传 等引述动词。
RE_QUOTE = re.compile(r"《[^》]{1,12}》(?:曰|云|言|谓|称|记|传)")

# ② 人名：说话人 heuristic —— 2~3 个汉字紧接 曰/云/谓/问/答/叹/谏/对曰。
RE_PERSON = re.compile(r"([%s]{2,3})(?:对曰|曰|云|谓|问|答|叹|谏|对言)" % CJK)
# 非人名的泛称/角色/虚字，命中即剔除（启发式兜底，不做穷尽）。
PERSON_STOP = {
    "寡人", "臣等", "左右", "君子", "先生", "弟子", "门人", "使者", "大夫",
    "将军", "丞相", "尚书", "侍郎", "刺史", "太守", "县令", "百姓", "人民",
    "天下", "国家", "朝廷", "皇帝", "此曰", "彼曰", "人曰", "人云", "或曰",
    "或云", "客曰", "客云", "公曰", "夫曰", "若曰", "盖曰", "皆曰", "俱曰",
    "乃曰", "遂曰", "则曰", "故曰",
    # 经典/注疏/篇赋名，被「某曰/云」句式带出，非说话人。
    "毛诗", "汉书", "说文", "楚辞", "尔雅", "广雅", "淮南子", "左氏传", "周易",
    "礼记", "史记", "庄子", "苌诗传", "氏春秋", "尚书传", "周礼", "孟子",
    "后汉书", "论语", "老子", "山海经", "方言", "古诗", "尚书", "春秋", "左传",
    "国语", "诗经", "易经", "仪礼", "公羊传", "谷梁传", "说文解", "其词", "其辞",
    "曰毛诗", "曰汉书", "毛诗笺", "礼记注", "汉书注", "氏传注", "楚辞注",
    "周礼注", "国语注", "西京赋", "苍颉篇", "毛诗注", "尔雅注", "方言注",
}
# 尾字为注疏/文体/典籍通名者，判为书名或注疏条，非人名。
PERSON_TAIL_DROP = set("注传笺疏篇赋志书记论说义音例名物文选粹鉴衡海林苑英华类聚编纂辑诂训故字集钞")
PERSON_HEAD_DROP = set("曰云谓问答其夫彼此或公客")


def is_person(name: str) -> bool:
    if name in PERSON_STOP:
        return False
    if name[0] in PERSON_HEAD_DROP or name[-1] in PERSON_TAIL_DROP:
        return False
    return True

# ③ 器物 / 服饰 / 建筑名候选：后缀命中，前接 1~3 个汉字。
OBJ_SUFFIX = (r"剑|刀|戈|戟|弓|矢|鼎|彝|壶|杯|觞|盘|盏|灯|镜|簪|佩|璧|璋|"
              r"帛|锦|绫|罗|袍|衫|冠|履|屐|钗|绶|楼|阁|台|殿|堂|亭|轩|斋|"
              r"榭|门|墙|桥|栏|窗|榻|床|几|案|屏|舟|车|马|鼓|钟|磬|砚|笔|"
              r"纸|琴|瑟|笙|箫|印章|圭|琥|璜|琮|爵|卣|罍|匜|鉴")
RE_OBJECT = re.compile(r"([%s]{1,3})(?:%s)" % (CJK, OBJ_SUFFIX))

# ④ 地名候选：后缀命中，前接 1~3 个汉字。
PLACE_SUFFIX = (r"州|郡|县|府|国|山|水|江|河|湖|海|关|塞|城|邑|乡|里|路|"
                r"道|津|渡|陵|原|浦|湾|池|泽|洲|村|镇|都|京|畿|阙|峤|岭|"
                r"川|溪|涧|滩|渚|甸|郊|鄙|墟|戍|堡|砦")
RE_PLACE = re.compile(r"([%s]{1,3})(?:%s)" % (CJK, PLACE_SUFFIX))


def load_targets():
    man = json.load(open(MANIFEST, encoding="utf-8"))
    return [(e["file"], e["title"]) for e in man["entries"]]


def sample_evidences(matches, title, line_no, line, n=5):
    """追加样证；matches 为 list，满 5 即停（外层控制遍历）。"""
    if len(matches) >= n:
        return
    for m in line:
        if len(matches) >= n:
            break
        matches.append({"book": title, "line": line_no,
                        "text": line.strip()[:60]})


def main():
    targets = load_targets()
    quote_n = 0
    place_n = 0
    object_n = 0
    person_counter = Counter()
    quote_samples, object_samples, place_samples = [], [], []
    person_samples = []

    for fname, title in targets:
        path = os.path.join(BOOKS, fname)
        sampled_books = {"quote": set(), "object": set(),
                         "place": set(), "person": set()}
        with open(path, encoding="utf-8", errors="replace") as f:
            for i, raw in enumerate(f.read().splitlines(), start=1):
                line = raw.strip()
                if not line:
                    continue
                prose = _prose(line)

                if len(quote_samples) < 5 and prose and title not in sampled_books["quote"] and RE_QUOTE.search(line):
                    quote_samples.append({"book": title, "line": i,
                                          "text": line[:60]})
                    sampled_books["quote"].add(title)
                quote_n += len(RE_QUOTE.findall(line))

                if len(object_samples) < 5 and prose and title not in sampled_books["object"]:
                    mo = RE_OBJECT.search(line)
                    if mo:
                        object_samples.append({"book": title, "line": i,
                                               "hit": mo.group(1),
                                               "text": line[:60]})
                        sampled_books["object"].add(title)
                object_n += len(RE_OBJECT.findall(line))

                if len(place_samples) < 5 and prose and title not in sampled_books["place"]:
                    mp = RE_PLACE.search(line)
                    if mp:
                        place_samples.append({"book": title, "line": i,
                                              "hit": mp.group(1),
                                              "text": line[:60]})
                        sampled_books["place"].add(title)
                place_n += len(RE_PLACE.findall(line))

                for name in RE_PERSON.findall(line):
                    if is_person(name):
                        person_counter[name] += 1
                if len(person_samples) < 5 and prose and title not in sampled_books["person"]:
                    m = RE_PERSON.search(line)
                    if m and is_person(m.group(1)):
                        person_samples.append({"book": title, "line": i,
                                               "text": line[:60],
                                               "hit": m.group(1)})
                        sampled_books["person"].add(title)

    profile = {
        "scope": "集藏/文总集 新入库 %d 部" % len(targets),
        "quote": {
            "count": quote_n,
            "regex": RE_QUOTE.pattern,
            "samples": quote_samples,
        },
        "person": {
            "top50": person_counter.most_common(50),
            "regex": RE_PERSON.pattern,
            "note": "说话人启发式候选，未做同名消歧；泛称已按停用表剔除。",
            "samples": person_samples,
        },
        "object": {
            "count": object_n,
            "regex": RE_OBJECT.pattern,
            "samples": object_samples,
        },
        "place": {
            "count": place_n,
            "regex": RE_PLACE.pattern,
            "samples": place_samples,
        },
    }
    with open(PROFILE, "w", encoding="utf-8") as f:
        json.dump(profile, f, ensure_ascii=False, indent=2, sort_keys=True)

    print("PROFILE: 引文 %d / 人物候选词目 %d / 名物候选 %d / 地名候选 %d"
          % (quote_n, len(person_counter), object_n, place_n))
    print("TOP5: %s" % person_counter.most_common(5))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
