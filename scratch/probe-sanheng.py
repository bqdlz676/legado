#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""探针：估算三书条例级切分候选量（只读，不落产物）。"""
import os, re, collections

ROOT = "/home/user/Doubao/chats/38454122521460994/legado"
BOOKS = os.path.join(ROOT, "app/src/main/assets/books")

def load(name):
    with open(os.path.join(BOOKS, name), encoding="utf-8") as f:
        return f.read().splitlines()

# ---------- 唐会要 ----------
def probe_tang():
    lines = load("唐会要.txt")
    body_start = next(i for i, l in enumerate(lines) if l.strip() == "唐会要卷一")
    era = ("武德|贞观|永徽|显庆|龙朔|麟德|干封|总章|咸亨|上元|仪凤|调露|永隆|开耀|永淳|"
           "宏道|嗣圣|神龙|景龙|唐隆|景云|太极|延和|先天|开元|天宝|至德|乾元|宝应|广德|"
           "永泰|大历|建中|兴元|贞元|永贞|元和|长庆|宝历|大和|开成|会昌|大中|咸通|乾符|"
           "广明|中和|光启|文德|龙纪|大顺|景福|乾宁|光化|天复|天祐")
    emper = ("献祖|懿祖|太祖|世祖|高祖|太宗|高宗|中宗|睿宗|玄宗|肃宗|代宗|德宗|顺宗|宪宗|"
             "穆宗|文宗|武宗|宣宗|懿宗|僖宗|昭宗|哀帝")
    sig = re.compile(r"^[　\s]*(?:" + era + r"|" + emper + r"|国初|旧制|凡|右|故事)")
    vol = re.compile(r"^唐会要卷(.+)$")
    short = re.compile(r"^[　\s]*([^\s，。、：；！？「」『』（）《》【】…—]{1,12})$")
    n_sig = n_short = n_other = 0
    other_samples = []
    for i in range(body_start, len(lines)):
        s = lines[i].strip()
        if not s:
            continue
        if vol.match(s):
            continue
        if short.match(s):
            n_short += 1
            continue
        if sig.match(lines[i]):
            n_sig += 1
        else:
            n_other += 1
            if len(other_samples) < 25:
                other_samples.append((i + 1, s[:60]))
    print("== 唐会要 body 起", body_start + 1)
    print("信号行", n_sig, "短行(类目)", n_short, "其他正文行", n_other)
    for ln, t in other_samples:
        print("  其他", ln, t)

# ---------- 开元礼 ----------
KY_STEPS = ["斋戒", "陈设", "省牲器", "奠玉帛", "荐玉帛", "奠玉币", "进熟", "銮驾出宫",
            "銮驾还宫", "初献", "亚献", "终献", "彻豆", "晨祼", "盥洗", "祝文", "盥手",
            "沃盥", "省牲", "酌献", "送神", "迎神", "朝觐", "荐馔", "彻馔", "还宫", "出宫"]

def probe_kai():
    lines = load("大唐开元礼.txt")
    body_start = next(i for i, l in enumerate(lines) if "大唐开元礼卷一" in l and "撰" in l)
    freq = collections.Counter()
    n_step = 0
    for i in range(body_start, len(lines)):
        s = lines[i].strip()
        if not s:
            continue
        if len(s) <= 8 and not re.search(r"[，。、：；！？「」『』（）《》【】…—]", s):
            toks = [t for t in re.split(r"[　\s]+", s) if t]
            if len(toks) == 1:
                freq[toks[0]] += 1
                if toks[0] in KY_STEPS:
                    n_step += 1
    print("== 开元礼 body 起", body_start + 1, "白名单仪节行", n_step)
    for t, c in freq.most_common(60):
        mark = "*" if t in KY_STEPS else " "
        print(f"  {mark} {c:4d} {t}")

# ---------- 宋会要辑稿 ----------
def probe_song():
    lines = load("宋会要辑稿.txt")
    emper = ("太祖|太宗|真宗|仁宗|英宗|神宗|哲宗|徽宗|钦宗|高宗|孝宗|光宗|宁宗|理宗|度宗|僖祖|顺祖|翼祖|宣祖")
    era = ("建隆|干德|开宝|太平兴国|雍熙|端拱|淳化|至道|咸平|景德|大中祥符|天禧|干兴|天圣|明道|"
           "景佑|宝元|庆历|皇佑|至和|嘉佑|治平|熙宁|元丰|元佑|绍圣|元符|崇宁|大观|政和|重和|宣和|"
           "建炎|绍兴|隆兴|乾道|淳熙|绍熙|庆元|嘉泰|开禧|嘉定|宝庆|绍定|端平|嘉熙|淳佑|宝佑|开庆|景定|咸淳")
    sig = re.compile(r"^[　\s]*(?:" + emper + r"|" + era + r")")
    bare_year = re.compile(r"^[　\s]*[一二三四五六七八九十百]+年[一二三四五六七八九十]+月")
    n_sig = n_bare = n_other = 0
    other = []
    for i, raw in enumerate(lines):
        s = raw.strip()
        if not s:
            continue
        if sig.match(raw):
            n_sig += 1
        elif bare_year.match(raw):
            n_bare += 1
        elif re.match(r"^[　\s]*[一二三四五六七八九十]+月", raw):
            n_bare += 1
        else:
            n_other += 1
            if len(other) < 25:
                other.append((i + 1, s[:60]))
    print("== 宋会要辑稿 帝号/年号行", n_sig, "裸年月行", n_bare, "其他", n_other)
    for ln, t in other:
        print("  其他", ln, t)

probe_tang()
probe_kai()
probe_song()
