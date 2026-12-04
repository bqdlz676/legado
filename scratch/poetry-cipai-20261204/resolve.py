#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# 词牌缺失回源补牌 · 干跑解析器（不写台账；产物只落 scratch）。
# 三轮回扫：轮1 原字前缀；轮2 去标点归一；轮3 后半句。
# 采信口径：定位到底本正文行 → 向上取最近 `## ` 头行为前窗；窗内词牌表候选唯一、
# 且与题目名同现才采信；≥2 候选记 multiHit；三轮均无命中记 exhausted。
import os, re, json, hashlib

REPO = "/home/user/Doubao/chats/38454122521460994/legado"
LEDGER = os.path.join(REPO, "app/src/main/assets/_unresolved/poetry.tsv")
BOOKS = os.path.join(REPO, "app/src/main/assets/books")

# ---- 常见词牌常量表（下限 120；标准宋词常见调名）----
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
    "洞仙歌","风入松","高阳台","汉宫春","早梅芳","迷神引","迷仙引","好事近",
    "华胥引","意难忘","双双燕","夜飞鹊","东风第一枝","锦堂春","归朝欢",
    "二郎神","曲游春","庆春宫","雪梅香","秋蕊香","夏云峰","雪梅香","瑞鹧鸪",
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
    "拨不断","摘木兰花","摊破浣溪沙","摊破南乡子","促拍满路花","垂丝钓",
    "蓬莱阁","惜春郎","惜双双","探春令","探春慢","梅梢月","巫山一段云",
    "横塘路","贺圣朝","雪花飞","雪狮儿","梧桐影","楚宫春","汉宫春慢","春草碧",
    "霜叶飞","霜花腴","黄鹂绕碧树","黄河清","黄金缕","鼓笛令","鼓笛慢",
    "龙吟曲","龙山会","饮马歌","马家春慢","驻马听","高山流水","鬓边华",
    "鱼游春水","鸣梭","风光好","风蝶令","飞雪满群山","飞龙宴","凤箫吟",
    "凤栖梧","凤归云","凤衔杯","凤凰阁","凤来朝","凤孤飞","杏花天","杏花天影",
    "江梅引","玉梅令","金人捧露盘","上阳春","瑶台聚八仙","月下笛","露华",
    "天香","南浦","渡江云","忆旧游","忆少年","忆故人","薄幸","薄媚摘遍",
    "山亭柳","川拨棹","广寒秋","广平堂","广寒枝","广谪仙怨","行云辞","庆佳节",
    "庆春时","庆金枝","庆清朝","庆春宫","应天长","应天长慢","应景乐",
    "思清曲","怎说","趁春晴","拥鼻","探芳新","探芳信","梅花曲","梅梢雪",
    "梳楼","恨春迟","恨来迟","怨三三","怨王孙","怨回纥","思佳客","思越人",
]

PUNCT = "，。、；：？！「」『』（）《》〈〉·…—～·.,;:!?()[]{}\"'’‘“”～～-—· "

def norm(s: str) -> str:
    return "".join(ch for ch in s if ch not in PUNCT and not ch.isspace())

def load_lines(book):
    with open(os.path.join(BOOKS, book), encoding="utf-8", errors="ignore") as f:
        return f.read().splitlines()

def header_above(lines, idx):
    """向上找最近的 ## 头行；返回 (行号 1-based, 头行文本)。"""
    i = idx
    while i >= 0:
        if lines[i].startswith("## "):
            return i + 1, lines[i]
        i -= 1
    return None, ""

def main():
    rows = []
    with open(LEDGER, encoding="utf-8") as f:
        next(f); next(f)
        for raw in f:
            cols = raw.rstrip("\n").split("\t")
            if len(cols) < 11 or cols[3] != "词牌缺失":
                continue
            rows.append(cols)
    print("入口词牌缺失行:", len(rows))

    # 源书全部在 全宋词.txt
    book = "全宋词.txt"
    lines = load_lines(book)
    norm_lines = [norm(x) for x in lines]

    # 源头行里出现的全部调名（源地依据，作为候选补充词表，避免漏判源有调名）
    src_cipai = set()
    for ln in lines:
        if ln.startswith("## "):
            tok = ln[3:].split("·")[0].strip()
            if tok:
                src_cipai.add(tok)
    vocab = set(COMMON_CIPAI) | src_cipai
    print("词表：常见", len(set(COMMON_CIPAI)), "源地补充后", len(vocab))

    stats = {"unique": 0, "multiHit": 0, "no_hit": 0}
    out = []
    for cols in rows:
        rid, subject, note = cols[0], cols[2], cols[10]
        m = re.search(r"-(.+?\.txt):(\d+)-(\d+):", rid)
        start, end = int(m.group(2)), int(m.group(3))
        tm = re.search(r"^(.+?)（", subject)
        title = tm.group(1) if tm else ""
        fl = note.split("首行：", 1)[1].strip() if "首行：" in note else ""

        verdict, anchor, cand, excerpt, rounds = "no_hit", "", [], "", ""
        # 轮1 原字前缀 10–16 字
        probe = norm(fl)  # 先归一去标点取连续字
        prefix = probe[:16] if len(probe) >= 10 else probe
        hits = [i for i, ln in enumerate(lines) if prefix and prefix in ln]
        rnd = 1
        if not hits:
            # 轮2 归一匹配
            hits = [i for i, ln in enumerate(norm_lines) if prefix and prefix in ln]
            rnd = 2
        if not hits:
            # 轮3 后半句
            half = probe[len(probe)//2:]
            hits = [i for i, ln in enumerate(lines) if half and half in ln]
            rnd = 3
        if hits:
            # 多命中：优先锚点行号最近者
            pick = min(hits, key=lambda i: abs((i+1) - start))
            hno, header = header_above(lines, pick)
            if hno:
                win = header[:40]
                cands = sorted({v for v in vocab if v and v in win})
                if len(cands) >= 2:
                    verdict, anchor, cand, excerpt = "multiHit", f"{book}:{hno}", cands, header
                elif len(cands) == 1:
                    c = cands[0]
                    if title in header or title == c:  # 调名与题目同现
                        verdict, anchor, cand, excerpt = "unique", f"{book}:{hno}", [c], header
                    else:
                        verdict = "no_hit"
                else:
                    verdict = "no_hit"
        stats[verdict] = stats.get(verdict, 0) + 1
        out.append({"id": rid, "title": title, "first": fl, "verdict": verdict,
                    "anchor": anchor, "cand": cand, "excerpt": excerpt, "round": rnd})

    print("统计:", stats)
    # 抽样：unique / multiHit / no_hit 各 5 条
    for v in ("unique", "multiHit", "no_hit"):
        print(f"\n=== {v} 抽样 ===")
        n = 0
        for o in out:
            if o["verdict"] == v:
                print(f"  id={o['id']}")
                print(f"    题目={o['title']} 首行={o['first']}")
                print(f"    锚={o['anchor']} 候选={o['cand']} 轮={o['round']}")
                print(f"    头行={o['excerpt']}")
                n += 1
                if n >= 5:
                    break

    os.makedirs(os.path.join(REPO, "scratch/poetry-cipai-20261204"), exist_ok=True)
    with open(os.path.join(REPO, "scratch/poetry-cipai-20261204/dryrun_out.json"), "w", encoding="utf-8") as f:
        json.dump({"stats": stats, "rows": out}, f, ensure_ascii=False, indent=1)

if __name__ == "__main__":
    main()
