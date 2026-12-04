#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# 词牌回源补牌 · 终轮判定（产物只落 scratch；不写台账）。
# 口径复核：
#  - 轮1 原字前缀 grep；轮2 去标点归一 grep；轮3 后半句 grep。
#  - 定位正文行 → 向上最近 `## ` 头行取前 40 字窗口。
#  - 词表候选做最长匹配嵌套折叠；唯一候选采信；≥2 真候选记 multiHit；三轮无果记 exhausted。
import os, re, json

REPO = "/home/user/Doubao/chats/38454122521460994/legado"
LEDGER = os.path.join(REPO, "app/src/main/assets/_unresolved/poetry.tsv")
BOOKS = os.path.join(REPO, "app/src/main/assets/books")
SCRATCH = os.path.join(REPO, "scratch/poetry-cipai-20261204")

# 常见词牌常量表（下限 120；标准宋词常见调名；源地补充调名在运行时并入候选集）。
COMMON_CIPAI = [
    "菩萨蛮","蝶恋花","临江仙","水调歌头","满江红","念奴娇","浣溪沙","鹧鸪天",
    "清平乐","虞美人","鹊桥仙","西江月","沁园春","摸鱼儿","贺新郎","永遇乐",
    "声声慢","醉花阴","一剪梅","如梦令","长相思","忆江南","渔家傲","苏幕遮",
    "青玉案","点绛唇","采桑子","玉楼春","踏莎行","少年游","定风波","江城子",
    "南乡子","破阵子","相见欢","乌夜啼","阮郎归","诉衷情","生查子","木兰花",
    "八声甘州","雨霖铃","扬州慢","暗香","疏影","六州歌头","兰陵王","瑞鹤仙",
    "齐天乐","解语花","琐窗寒","法曲献仙音","卜算子","减字木兰花","好事近",
    "水龙吟","满庭芳","朝中措","谒金门","南歌子","柳梢青","蓦山溪","望江南",
    "忆秦娥","忆王孙","调笑令","更漏子","酒泉子","望梅花","望湘人","一丛花",
    "洞仙歌","风入松","高阳台","汉宫春","早梅芳","迷神引","迷仙引",
    "华胥引","意难忘","双双燕","夜飞鹊","东风第一枝","锦堂春","归朝欢",
    "二郎神","曲游春","庆春宫","雪梅香","秋蕊香","夏云峰","瑞鹧鸪",
    "瑞龙吟","瑞香慢","瑶花","瑶华","瑶台月","醉太平","醉桃源","醉花间",
    "醉落魄","醉蓬莱","醉春风","醉垂鞭","醉妆词","霜天晓角","青门引","青杏儿",
    "倦寻芳","三姝媚","一枝春","上林春","上行杯","万年欢","夜半乐","夜合花",
    "夜行船","夜游宫","思佳客","思越人","思归乐","思远人","思帝乡","惜分飞",
    "惜春令","惜黄花","惜秋华","惜红衣","惜琼花","摘得新","桂殿秋","桂华明",
    "桂枝香","桃源忆故人","昭君怨","河渎神","河满子","武陵春","清商怨",
    "渔歌子","渔父引","洞庭春色","潇湘逢故人慢","湘月","湘春夜月","满路花",
    "满宫花","燕归梁","踏春阳","踏云行","摸鱼子","摘红英","双蕖怨","望南云慢",
    "望远行","望秦川","望汉月","扫地游","扫花游","梅花引","江城梅花引",
    "御街行","尉迟杯","隔浦莲","一萼红","祝英台近","玉漏迟","玉京秋",
    "金缕曲","钗头凤","唐多令","南柯子","女冠子","捣练子","解佩令","酷相思",
    "小重山","小桃红","连理枝","醉春风","三字令","山花子","望明河","拨棹子",
    "拨不断","摊破浣溪沙","摊破南乡子","促拍满路花","垂丝钓",
    "蓬莱阁","惜春郎","惜双双","探春令","探春慢","梅梢月","巫山一段云",
    "横塘路","贺圣朝","雪花飞","雪狮儿","梧桐影","楚宫春","汉宫春慢","春草碧",
    "霜叶飞","霜花腴","黄鹂绕碧树","黄河清","黄金缕","鼓笛令","鼓笛慢",
    "龙吟曲","龙山会","饮马歌","马家春慢","驻马听","高山流水","鬓边华",
    "鱼游春水","鸣梭","风光好","风蝶令","飞雪满群山","飞龙宴","凤箫吟",
    "凤栖梧","凤归云","凤衔杯","凤凰阁","凤来朝","凤孤飞","杏花天","杏花天影",
    "江梅引","玉梅令","金人捧露盘","上阳春","瑶台聚八仙","月下笛","露华",
    "天香","南浦","渡江云","忆旧游","忆少年","忆故人","薄幸","山亭柳",
    "应天长","庆佳节","庆清朝","山渐青","司花令","玉团儿",
]

PUNCT = "，。、；：？！「」『』（）《》〈〉·…—～.,;:!?()[]{}\"'’‘“”-— "

def norm(s: str) -> str:
    return "".join(ch for ch in s if ch not in PUNCT and not ch.isspace())

def header_above(lines, idx):
    i = idx
    while i >= 0:
        if lines[i].startswith("## "):
            return i + 1, lines[i]
        i -= 1
    return None, ""

def collapse(cands):
    """最长匹配折叠：c 是另一候选 d 的子串且不等，则丢弃 c（避免 雨中花/雨中花令 并列）。"""
    return sorted({c for c in cands
                   if not any(c != d and c in d for d in cands)})

def main():
    rows = []
    with open(LEDGER, encoding="utf-8") as f:
        next(f); next(f)
        for raw in f:
            cols = raw.rstrip("\n").split("\t")
            if len(cols) < 11 or cols[3] != "词牌缺失":
                continue
            rows.append(cols)

    book = "全宋词.txt"
    lines = open(os.path.join(BOOKS, book), encoding="utf-8", errors="ignore").read().splitlines()
    norm_lines = [norm(x) for x in lines]

    src_cipai = set()
    for ln in lines:
        if ln.startswith("## "):
            tok = ln[3:].split("·")[0].strip()
            if tok:
                src_cipai.add(tok)
    vocab = {v for v in (set(COMMON_CIPAI) | src_cipai) if len(v) >= 2}

    decisions = []
    stats = {"unique": 0, "multiHit": 0, "exhausted": 0}
    for cols in rows:
        rid, subject, note = cols[0], cols[2], cols[10]
        m = re.search(r"-(.+?\.txt):(\d+)-(\d+):", rid)
        start = int(m.group(2))
        tm = re.search(r"^(.+?)（", subject)
        title = tm.group(1) if tm else ""
        fl = note.split("首行：", 1)[1].strip() if "首行：" in note else ""

        verdict, anchor, cands, excerpt, rnd = "exhausted", "", [], "", 0
        probe = norm(fl)
        prefix = probe[:16] if len(probe) >= 10 else probe
        hits = [i for i, ln in enumerate(lines) if prefix and prefix in ln]
        rnd = 1
        if not hits:
            hits = [i for i, ln in enumerate(norm_lines) if prefix and prefix in ln]
            rnd = 2
        if not hits:
            half = probe[len(probe)//2:]
            hits = [i for i, ln in enumerate(lines) if half and half in ln]
            rnd = 3
        if hits:
            pick = min(hits, key=lambda i: abs((i + 1) - start))
            hno, header = header_above(lines, pick)
            if hno:
                win = header[:40]
                raw_cands = sorted({v for v in vocab if v in win})
                cands = collapse(raw_cands)
                if len(cands) >= 2:
                    verdict, anchor, excerpt = "multiHit", f"{book}:{hno}", header
                elif len(cands) == 1:
                    verdict, anchor, excerpt = "unique", f"{book}:{hno}", header
        stats[verdict] += 1
        decisions.append({"id": rid, "title": title, "first": fl, "verdict": verdict,
                          "anchor": anchor, "cands": cands, "excerpt": excerpt, "round": rnd})

    os.makedirs(SCRATCH, exist_ok=True)
    json.dump({"stats": stats, "decisions": decisions},
              open(os.path.join(SCRATCH, "decisions.json"), "w", encoding="utf-8"),
              ensure_ascii=False, indent=1)
    # 词表留痕：常见调名清单（≥120）
    with open(os.path.join(SCRATCH, "cipai_vocab.txt"), "w", encoding="utf-8") as f:
        f.write("# 常见词牌常量表（内置常量；源地补充调名运行时并入，不进仓）\n")
        for v in sorted(set(COMMON_CIPAI)):
            f.write(v + "\n")
    print("stats:", stats, "common:", len(set(COMMON_CIPAI)),
          "vocab:", len(vocab), "sum:", sum(stats.values()))

if __name__ == "__main__":
    main()
