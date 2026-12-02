#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""子藏三类（农家/法家/诸子）实体候选剖数（2026-12-02 单，第二交付）。

口径：正则命中即算（match 出现次数，不去重）；命中样证含书名 / 物理行号 / 原句。
只读本单落盘 txt 与批次 manifest，写出机读 JSON 到 _cache；纯标准库，幂等可重跑。

实体候选分组：
- 农家：作物名 / 农器名 / 农法名
- 法家：刑名 / 律条名 / 官职名
- 诸子：学派人物名 / 概念名
"""
import json
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
MANIFEST = os.path.join(REPO_ROOT, "data_scripts", "_cache", "zibu-import-20261202.json")
PROFILE = os.path.join(REPO_ROOT, "data_scripts", "_cache", "zibu-entity-profile-20261202.json")

# 正则即契约：词表为种子候选，命中字面即计一条；宽口径捞候选，后续实体表再人工/交叉验证收窄。
PATTERNS = {
    "农家": {
        "作物名": r"粟|黍|稷|稻|禾|麦|菽|豆|麻|桑|柘|瓜|瓠|芋|葵|韭|葱|蒜|薤|枣|桃|李|梨|柿|楂|茗|茶|棉|荏|苎|粱|秫|菰|荠|藿|蓼|芥|菘|萝卜|蔓菁|苜蓿|葡萄|杏|梅|桐|漆|竹",
        "农器名": r"耒耜|犁镵|犁壁|犁|锄|镢|锸|锹|铲|镰|耨|耙|碌碡|翻车|筒车|龙骨车|戽斗|水车|水磨|碾|碨|杵|臼|箔|筐|筥|箕|耰|铚|杷|杴|耒|耜",
        "农法名": r"耕田|耕种|播种|下种|插莳|育秧|移栽|耘田|锄草|粪田|壅根|灌溉|浇灌|区田|代田|堆肥|沤肥|嫁接|压条|保墒|壅|粪|莳|耘",
    },
    "法家": {
        "刑名": r"大辟|死刑|枭首|车裂|族诛|夷族|肉刑|宫刑|酷刑|刑罚|黥|劓|剕|笞|杖|徒刑|流刑|戮|斩|磔|烹|醢|杀|刑|死罪",
        "律条名": r"刑律|法律|法令|律条|律|令|格|式|科|条|例|宪|禁约|罪名|法条",
        "官职名": r"丞相|相国|宰相|御史大夫|御史|廷尉|司寇|士师|尚书|刺史|太守|郡守|县令|县丞|都尉|司徒|司马|司空|太宰|太师|太傅|太保|宗伯|司农|仆射|常侍|大夫|卿|侯|令|长|守|尉|尹|将军",
    },
    "诸子": {
        "学派人物名": r"孔子|孟子|老子|庄子|荀子|墨子|韩子|韩非|商鞅|慎到|申不害|申子|尹文|公孙龙|惠施|邓析|尸子|鬼谷子|孙武|吴起|杨朱|墨翟|许行|告子|列子|亢仓子|鹖冠子|管子|管仲|晏婴|鲍叔|子华子|尸佼|慎子|吕不韦|孔丘|颜回|子贡|子路|曾参|子思|庄周|惠子|程本|傅玄|刘昼|谭峭|林慎思|刘敞|崔敦礼|周生烈|王通|阮逸|刘智|张弧|胡直|范子计然|计然|王充|刘基|萧绎|赵蕤|颜之推|鬻熊|陶弘景|皮日休|方以智|叶适|罗隐|谭嗣同|宋濂|汤鹏|高拱|湛若水|晁逈|杨泉|僧肇|刘卲|刘盼遂|岑仲勉|孙诒让",
        "概念名": r"兼爱|非攻|尚贤|尚同|无为|自然|太极|无极|名实|阴阳|虚实|中庸|性命|道德|仁义|礼法|刑名|法术|道|德|仁|义|礼|智|信|性|命|心|气|理|本|末|体|用|静|诚|敬|名|实|物|化|通|变|一",
    },
}

SAMPLES_PER_GROUP = 5
MAX_SENT = 80
# 章节题 / 提要 / 目录 / 撰署行不进样证，只取正文句，避免回目充数。
_CHAPTER = re.compile(r"^\s*(卷|第[一二三四五六七八九十百0-9]+|●|【|提要|目录|序|跋|目録)")


def _is_body(line: str, title: str) -> bool:
    s = line.strip()
    if len(s) < 12 or s == title:
        return False
    if _CHAPTER.match(s):
        return False
    if re.search(r"(撰|编|注|辑)\s*$", s):
        return False
    # 四库提要/馆臣案语段落不作正文样证。
    if ("谨案" in s or "臣】" in s or "事迹具" in s or "臣等" in s):
        return False
    return True


def main():
    manifest = json.load(open(MANIFEST, encoding="utf-8"))
    by_cat = {"农家": [], "法家": [], "诸子": []}
    for e in manifest["entries"]:
        by_cat[e["category"]].append(e)

    report = {"patterns": {c: dict(v) for c, v in PATTERNS.items()}, "groups": {}}

    for cat, subs in PATTERNS.items():
        files = by_cat[cat]
        texts = []
        for e in files:
            full = os.path.join(BOOKS, e["file"])
            with open(full, encoding="utf-8") as f:
                texts.append((e, f.read().splitlines()))
        group = {"files": len(files), "subcategories": {}}
        # 样证：子类内按 文件+行号+词 去重；大类层跨子类轮转各取一条，避免同句重复占满。
        sub_samples = {}
        for sub, pat in subs.items():
            rx = re.compile(pat)
            hits = 0
            samples, seen = [], set()
            for e, lines in texts:
                used_file = False
                for idx, line in enumerate(lines, start=1):
                    for m in rx.finditer(line):
                        hits += 1
                        key = (e["file"], idx, m.group(0))
                        if (len(samples) < SAMPLES_PER_GROUP and key not in seen
                                and not used_file and _is_body(line, e["title"])):
                            seen.add(key)
                            used_file = True
                            samples.append({
                                "subcategory": sub, "title": e["title"],
                                "file": e["file"], "line": idx,
                                "term": m.group(0),
                                "sentence": line.strip()[:MAX_SENT],
                            })
            group["subcategories"][sub] = {"regex": pat, "hits": hits, "samples": samples}
            sub_samples[sub] = samples
        group_names = list(subs.keys())
        group_samples = []
        used_files = set()
        i = 0
        while len(group_samples) < SAMPLES_PER_GROUP and any(sub_samples.values()):
            sub = group_names[i % len(group_names)]
            if sub_samples[sub]:
                # 优先取尚未在大类样证里出现过的书，保证 5 条尽量分散到不同篇目。
                pick_idx = next((j for j, s in enumerate(sub_samples[sub])
                                  if s["file"] not in used_files), 0)
                picked = sub_samples[sub].pop(pick_idx)
                used_files.add(picked["file"])
                group_samples.append(picked)
            i += 1
            if i > SAMPLES_PER_GROUP * len(group_names) * 4:
                break
        group["group_samples"] = group_samples
        report["groups"][cat] = group

    with open(PROFILE, "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2, sort_keys=True)
        f.write("\n")

    for cat, g in report["groups"].items():
        parts = ["%s=%d" % (s, v["hits"]) for s, v in g["subcategories"].items()]
        print("%s：%d 部 | %s" % (cat, g["files"], " / ".join(parts)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
